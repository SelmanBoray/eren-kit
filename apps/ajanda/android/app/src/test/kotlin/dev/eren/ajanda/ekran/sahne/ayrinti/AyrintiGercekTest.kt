package dev.eren.ajanda.ekran.sahne.ayrinti

import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.GirdiYolu
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.OrnekDurumu
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDurumu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEylemi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiKurucu
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Ayrıntı deposu gerçek Rust çekirdeğine karşı (JVM, JNA), üretimdeki gibi tek arka iş parçacığında.
 * - Tekrarsız kayıt: okunur, ayrıntıdan tamamlanır ve tostla geri alınır; silinir ve geri yüklenir.
 * - Gece yarısını aşan tekrar (her gün 22:00–02:00): D günü iki örnek taşır (D−1'in kuyruğu ve D'nin kendisi).
 *   Ayrıntı D'nin örneğiyle açılınca D görünür ve "Bitti" yalnız D'yi kapatır; örneksiz seri kapatılamaz (G2).
 */
class AyrintiGercekTest {
    @get:Rule
    val gecici = TemporaryFolder()

    private inline fun cekirdekle(ad: String, f: (Cekirdek, CekirdekYuzu, () -> Unit, java.util.concurrent.ExecutorService) -> Unit) {
        val yol = gecici.newFile("$ad.sqlite3").absolutePath
        val arka = Executors.newSingleThreadExecutor()
        val bekle = { repeat(2) { arka.submit {}.get(10, TimeUnit.SECONDS) } }
        Cekirdek.ac(yol, TestKimlik(), JavaZaman, TestAlarm()).use { c -> f(c, CekirdekYuzu.Gercek(c), bekle, arka) }
        arka.shutdown()
    }

    @Test
    fun gercekCekirdektenOkurTamamlarSilerGeriAlir() = cekirdekle("ayrinti") { _, yuz, bekle, arka ->
        val bugun = LocalDate.now()
        val dilim = ZoneId.systemDefault().id
        val id = yuz.ekle(
            yuz.govdeyiHazirla(
                KayitGovdesi(KayitTuru.RANDEVU, "Diş kontrolü", "Dolgu kontrolü", AjandaZamani.An(bugun.toString(), "23:00", 30, dilim, null), emptyList(), null),
            ),
        )
        val (d, kanal) = ayrintiDeposu(yuz, saat = { ZonedDateTime.now() }, calistirici = arka)
        d.ac(id, null)
        d.goruldu()
        bekle()
        val m = d.model.value
        assertEquals(AyrintiDurumu.HAZIR, m.durum)
        assertEquals("Diş kontrolü", m.baslik)
        assertEquals("Bugün, 23:00–23:30", m.zaman)
        assertEquals("Dolgu kontrolü", m.not)
        assertTrue(AyrintiEylemi.TAMAMLA in m.eylemler)

        d.tamamla(m.kayit!!, true)
        bekle()
        assertEquals(KayitDurumu.TAMAM, yuz.kayit(id)!!.kayit.durum)
        assertEquals(LevhaHali.BITTI, d.model.value.hal)
        val t = kanal.tost.value!!
        kanal.tostSuresi(t.no) { 4200 }
        kanal.tostuGeriAl(t) { error("geri alıcı yok") }
        bekle()
        assertEquals(KayitDurumu.ACIK, yuz.kayit(id)!!.kayit.durum)

        d.sil(d.model.value.kayit!!)
        bekle()
        assertTrue(yuz.kayit(id)!!.kayit.silindi)
        val s = kanal.tost.value!!
        kanal.tostSuresi(s.no) { 4200 }
        kanal.tostuGeriAl(s) { error("geri alıcı yok") }
        bekle()
        assertFalse(yuz.kayit(id)!!.kayit.silindi)
    }

    @Test
    fun geceYarisiniAsanTekrardaYalnizAcilanGunKapanir() = cekirdekle("gece") { _, yuz, bekle, arka ->
        val d0 = LocalDate.now()
        val dilim = ZoneId.systemDefault().id
        val id = yuz.ekle(
            yuz.govdeyiHazirla(
                KayitGovdesi(
                    KayitTuru.GOREV, "Gece nöbeti", null,
                    AjandaZamani.An(d0.minusDays(2).toString(), "22:00", 240, dilim, null), emptyList(),
                    Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null),
                ),
            ),
        )
        // Senaryonun kendisi: D günü bu kaydın iki örneği var (dünkünün 00:00–02:00'si ve bugünkü 22:00).
        val ornekler = yuz.takvimGunu(d0.toString(), true).filter { it.gorunum.kayit.kayitId == id }.mapNotNull { it.ornekTarihi }.toSet()
        assertEquals(setOf(d0.minusDays(1).toString(), d0.toString()), ornekler)

        val (d, kanal) = ayrintiDeposu(yuz, saat = { ZonedDateTime.now() }, calistirici = arka)
        // Örneksiz (seri): kapatılamaz.
        d.ac(id, null)
        d.goruldu()
        bekle()
        assertFalse(AyrintiEylemi.TAMAMLA in d.model.value.eylemler)
        assertEquals(AyrintiKurucu.SERI_UYARISI, d.model.value.seriUyarisi)

        // D'nin örneği: D görünür, "Bitti" yalnız D'yi kapatır.
        d.ac(id, d0)
        bekle()
        val m = d.model.value
        assertEquals(d0.toString(), m.kayit!!.ornekTarihi)
        assertEquals("Bugün, 22:00–02:00", m.zaman)
        assertTrue(AyrintiEylemi.TAMAMLA in m.eylemler)
        d.tamamla(m.kayit!!, true)
        bekle()
        val k = yuz.kayit(id)!!.kayit
        assertEquals(KayitDurumu.ACIK, k.durum)
        assertEquals(listOf(d0.toString() to OrnekDurumu.TAMAM), k.ornekler.map { it.tarih to it.durum })
        assertEquals(LevhaHali.BITTI, d.model.value.hal)

        // Dünkü örnek (bugüne taşan kuyruğu) açık kalır.
        d.ac(id, d0.minusDays(1))
        bekle()
        assertEquals(LevhaHali.ACIK, d.model.value.hal)
        assertEquals("Dün, 22:00–02:00", d.model.value.zaman)

        // Geri alma yalnız D'yi açar.
        d.ac(id, d0)
        bekle()
        assertTrue(kanal.tost.value!!.mesaj.startsWith("Bitti: Gece nöbeti"))
        val t = kanal.tost.value!!
        kanal.tostSuresi(t.no) { 4200 }
        kanal.tostuGeriAl(t) { error("geri alıcı yok") }
        bekle()
        assertTrue(yuz.kayit(id)!!.kayit.ornekler.none { it.durum == OrnekDurumu.TAMAM })
        assertEquals(KayitDurumu.ACIK, yuz.kayit(id)!!.kayit.durum)
    }
}
