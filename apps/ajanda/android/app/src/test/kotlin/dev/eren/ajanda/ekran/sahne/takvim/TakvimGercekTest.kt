package dev.eren.ajanda.ekran.sahne.takvim

import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.HaftaGunu
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Takvim'in tekrar kuralları gerçek Rust çekirdeğine karşı (JVM, JNA; üretimdeki gibi tek arka iş parçacığı ve
 * gözlemci). Sahte çekirdek ([TakvimCekirdegi]) örnek günlerini elle verir; burada kuralı çekirdek uygular.
 *
 * - H1: her gün 22:00–02:00 süren iş seçili günde iki örnek verir (dünden süren ve o gün başlayan). Ayrıntı
 *   dokunulan kartın örneğini açar, "Bitti" yalnız onu kapatır; iki kartın paylaşılan öğe kimliği ayrıdır.
 * - H4: haftanın belirli günlerinde tekrar (çapa salı, seri pazartesi ve çarşamba): çapa günü örnek değildir,
 *   örnekler seçili günlerdedir; Takvim'den tamamlanan yalnız o gün kapanır.
 */
class TakvimGercekTest {
    @get:Rule
    val gecici = TemporaryFolder()

    private val dilim = ZoneId.systemDefault().id
    private val bugun = LocalDate.now()

    private fun cekirdekle(ad: String, f: (CekirdekYuzu, BugunDeposu, () -> Unit) -> Unit) {
        val arka = Executors.newSingleThreadExecutor()
        fun bekle() = repeat(4) { arka.submit {}.get(10, TimeUnit.SECONDS) }
        Cekirdek.ac(gecici.newFile("$ad.sqlite3").absolutePath, TestKimlik(), JavaZaman, TestAlarm()).use { c ->
            val yuz = CekirdekYuzu.Gercek(c)
            val depo = BugunDeposu(
                yuz = { yuz },
                saat = { ZonedDateTime.now() },
                calistirici = arka,
                anaya = { it() },
                baglan = { g -> val no = c.gozlemciEkle(g); { c.gozlemciCikar(no) } },
            )
            depo.basla()
            depo.takvim.goruldu()
            bekle()
            f(yuz, depo, ::bekle)
            depo.dur()
            bekle()
        }
        arka.shutdown()
    }

    private fun seri(yuz: CekirdekYuzu, ad: String, zaman: AjandaZamani, t: Tekrar) =
        yuz.ekle(yuz.govdeyiHazirla(KayitGovdesi(KayitTuru.GOREV, ad, null, zaman, emptyList(), t)))

    private fun ornekler(yuz: CekirdekYuzu, id: String) = yuz.kayit(id)!!.kayit.ornekler.map { it.tarih }

    @Test
    fun geceYarisiniAsanTekrardaAyrintiDokunulanOrnegiAcarVeKapatir() = cekirdekle("gece") { yuz, depo, bekle ->
        val id = seri(yuz, "Gece nöbeti", AjandaZamani.An(bugun.toString(), "22:00", 240, dilim, null), Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null))
        val d = bugun.plusDays(2)
        depo.takvim.gunSec(d)
        bekle()
        val m = depo.takvim.model.value
        val kartlar = m.gun!!.kayitlar!!.filter { it.kayitId == id }
        assertEquals("seçili gün aynı kimliğin iki örneğini taşır", setOf(d.minusDays(1).toString(), d.toString()), kartlar.map { it.ornekTarihi }.toSet())
        // Eski kodun seçtiği: aynı kimlikli ilk satır, sıralamada başta duran dünden süren örnek.
        assertEquals(d.minusDays(1).toString(), kartlar.first().ornekTarihi)
        // Kullanıcı "22:00–02:00" kartına dokunur: ekran ayrıntıya kimliği ve örneği verir (Hedef.Ayrinti(id, ornekGunu)).
        val dokunulan = kartlar.single { it.zaman!!.startsWith("22:00") }
        assertEquals(d, dokunulan.ornekGunu)
        val ozet = m.ayrintiOzeti(id, dokunulan.ornekGunu)!!
        assertEquals(d.toString(), ozet.kayit.ornekTarihi)
        assertEquals(dokunulan.zaman, ozet.kayit.zaman)
        // Öbür kart da kendi örneğini açar.
        val suren = kartlar.single { it !== dokunulan }
        assertEquals(suren.ornekTarihi, m.ayrintiOzeti(id, suren.ornekGunu)!!.kayit.ornekTarihi)
        // Paylaşılan öğe kimliği örneği içerir: iki kart iki ayrı levha.
        assertEquals(2, kartlar.map { it.paylasimKimligi }.toSet().size)

        // "Bitti": yalnız dokunulan örnek kapanır.
        depo.takvim.tamamla(ozet.kayit, true)
        bekle()
        assertEquals(listOf(d.toString()), ornekler(yuz, id))
        assertEquals(KayitDurumu.ACIK, yuz.kayit(id)!!.kayit.durum)
        val sonra = depo.takvim.model.value.gun!!.kayitlar!!.filter { it.kayitId == id }.associateBy { it.ornekTarihi }
        assertEquals(dev.eren.ajanda.ekran.sahne.veri.LevhaHali.BITTI, sonra.getValue(d.toString()).hal)
        assertEquals(dev.eren.ajanda.ekran.sahne.veri.LevhaHali.ACIK, sonra.getValue(d.minusDays(1).toString()).hal)
    }

    @Test
    fun haftaninBelirliGunlerindeTekrarCapaGunuOrnekDegil() = cekirdekle("hafta") { yuz, depo, bekle ->
        // Çapa bugünden sonraki ilk salı; seri pazartesi ve çarşamba.
        val sali = bugun.plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.TUESDAY))
        val carsamba = sali.plusDays(1)
        val pazartesi = sali.plusDays(6)
        val id = seri(
            yuz, "Yüzme", AjandaZamani.An(sali.toString(), "18:00", 60, dilim, null),
            Tekrar(TekrarSikligi.HAFTALIK, 1, listOf(HaftaGunu.PZT, HaftaGunu.CAR), null, null),
        )
        fun gunun(t: LocalDate): List<BugunKaydi> {
            depo.takvim.gunSec(t)
            bekle()
            return depo.takvim.model.value.gun!!.kayitlar!!.filter { it.kayitId == id }
        }
        assertTrue("çapa günü (salı) örnek değil", gunun(sali).isEmpty())
        val c = gunun(carsamba).single()
        assertEquals(carsamba.toString(), c.ornekTarihi)
        assertTrue(c.tamamlanabilir)
        assertEquals(pazartesi.toString(), gunun(pazartesi).single().ornekTarihi)
        // Çarşambanın örneği Takvim'den tamamlanır: yalnız o gün kapanır, seri ve pazartesi açık.
        depo.takvim.gunSec(carsamba)
        bekle()
        depo.takvim.tamamla(depo.takvim.model.value.gun!!.kayitlar!!.single { it.kayitId == id }, true)
        bekle()
        assertFalse(depo.tost.value!!.hata)
        assertEquals(listOf(carsamba.toString()), ornekler(yuz, id))
        assertEquals(KayitDurumu.ACIK, yuz.kayit(id)!!.kayit.durum)
        assertEquals(dev.eren.ajanda.ekran.sahne.veri.LevhaHali.ACIK, gunun(pazartesi).single().hal)
        assertNotNull(depo.takvim.model.value.ayrintiOzeti(id, pazartesi))
    }
}
