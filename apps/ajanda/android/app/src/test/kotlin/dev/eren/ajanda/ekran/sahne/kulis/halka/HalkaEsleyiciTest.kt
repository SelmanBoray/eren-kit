package dev.eren.ajanda.ekran.sahne.kulis.halka

import dev.eren.ajanda.gozlem.Anlati
import dev.eren.ajanda.gozlem.Aralik
import dev.eren.ajanda.gozlem.BitenIs
import dev.eren.ajanda.gozlem.EkranDilimi
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunHalkasi
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.Guven
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.IsTuru
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.PlanGercek
import dev.eren.ajanda.gozlem.PlanSatiri
import dev.eren.ajanda.gozlem.UygulamaTuru
import dev.eren.ajanda.gozlem.UykuTahmini
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Motorun gün çıktısından halka girdisine: grup eşlemesi, dakika dönüşümü, yaz saati, gece yarısı, bugün, izin yok. */
class HalkaEsleyiciTest {
    @Test
    fun grupEslemesiSabitVeEksiksiz() {
        val beklenen = mapOf(
            UygulamaTuru.SOSYAL to HalkaGrubu.SOSYAL, UygulamaTuru.MESAJ to HalkaGrubu.SOSYAL, UygulamaTuru.ARAMA to HalkaGrubu.SOSYAL,
            UygulamaTuru.VIDEO to HalkaGrubu.IZLE, UygulamaTuru.MUZIK to HalkaGrubu.IZLE, UygulamaTuru.OYUN to HalkaGrubu.IZLE,
            UygulamaTuru.FOTOGRAF to HalkaGrubu.IZLE,
            UygulamaTuru.OKUMA to HalkaGrubu.OKU, UygulamaTuru.URETKENLIK to HalkaGrubu.OKU, UygulamaTuru.HARITA to HalkaGrubu.OKU,
            UygulamaTuru.TARAYICI to HalkaGrubu.OKU,
            UygulamaTuru.ALISVERIS to HalkaGrubu.DIGER, UygulamaTuru.ANA_EKRAN to HalkaGrubu.DIGER, UygulamaTuru.SISTEM to HalkaGrubu.DIGER,
            UygulamaTuru.DIGER to HalkaGrubu.DIGER,
        )
        assertEquals(UygulamaTuru.entries.toSet(), beklenen.keys)
        beklenen.forEach { (t, g) -> assertEquals(t.name, g, HalkaEsleyici.grup(t)) }
        assertEquals(HalkaGrubu.DIGER, HalkaEsleyici.grup(null))
    }

    @Test
    fun ornekMotorBugun() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val g = HalkaEsleyici.esle(motor.gun())
        assertTrue(g.bugun)
        assertEquals(21 * 60 + 30.0, g.simdiDk!!, 0.01)
        assertTrue(g.ekranIzni)
        assertTrue(g.ekran.isNotEmpty())
        assertTrue(g.ekran.all { it.bitDk - it.basDk >= 0.5 && it.basDk >= 0.0 && it.bitDk <= g.simdiDk!! + 0.01 })
        assertEquals(g.ekran.sortedBy { it.basDk }, g.ekran)
        assertTrue(g.adimlar.isNotEmpty())
        // Halkada okuma motorun cevabıyla çelişmez: motor "Telefondaydın" diyorsa okuma "Ekran açık".
        val h = motor.gun().halka
        var denenen = 0
        g.ekran.filter { it.uygulama != null && it.bitDk - it.basDk >= 3 }.forEach { d ->
            val dk = ((d.basDk + d.bitDk) / 2).toInt()
            if (h.neYapiyordu(h.dakikadanAn(dk)).baslik == "Telefondaydın") {
                denenen++
                assertEquals("Ekran açık: ${d.uygulama}", HalkaMetni.okuma(g, dk).satir)
            }
        }
        assertTrue(denenen > 0)
    }

    @Test
    fun ornekMotorDunKapanmis() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val dun = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate().minusDays(1)
        val g = HalkaEsleyici.esle(motor.gun(dun))
        assertFalse(g.bugun)
        assertNull(g.simdiDk)
        assertNotNull(g.sonVeriDk)
        assertTrue(g.isler.any { it.bitti })
    }

    @Test
    fun ornekMotorIzinYok() {
        val g = HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.IZIN_YOK).gun())
        assertFalse(g.ekranIzni)
        assertTrue(g.ekran.isEmpty())
        assertTrue(g.uykular.isEmpty())
    }

    @Test
    fun yazSaatiGunuGeceYarisiVeIsler() {
        val berlin = ZoneId.of("Europe/Berlin")
        val tarih = LocalDate.of(2026, 3, 29)
        fun ms(gun: LocalDate, s: String) = ZonedDateTime.of(gun, LocalTime.parse(s), berlin).toInstant().toEpochMilli()
        val bas = ms(tarih, "00:00")
        val bit = ms(tarih.plusDays(1), "00:00")
        val halka = GunHalkasi(
            tarih = tarih, dilim = berlin, basMs = bas, bitMs = bit, simdiMs = bit + 3_600_000,
            ekranDilimleri = listOf(
                EkranDilimi(ms(tarih, "01:50"), ms(tarih, "03:10"), "ornek.akis", "Akış", UygulamaTuru.SOSYAL), // yaz saati boşluğunu aşar: 20 dk
                EkranDilimi(ms(tarih, "09:00"), ms(tarih, "09:00") + 20_000, "ornek.sohbet", "Sohbet", UygulamaTuru.MESAJ), // 20 sn: atılır
                EkranDilimi(ms(tarih, "10:00"), ms(tarih, "10:30"), null, null, null),
            ),
            elAlmalar = emptyList(), kilitAcmalar = emptyList(),
            bitenIsler = listOf(
                BitenIs("a", "Kargo teslimi", IsTuru.GOREV, ms(tarih, "14:40"), true, ms(tarih, "14:00"), saatli = true),
                BitenIs("b", "Çamaşır", IsTuru.GOREV, ms(tarih, "12:00"), false, ms(tarih, "00:00"), saatli = false),
            ),
            adimDilimleri = emptyList(),
            uykular = listOf(UykuTahmini(ms(tarih.minusDays(1), "23:10"), ms(tarih, "07:40"), Guven.YUKSEK, 0)),
            sarjDilimleri = emptyList(), odakBloklari = emptyList(),
            kapsam = mapOf(Kaynak.EKRAN to Aralik(bas, bit)),
        )
        val ozet = GunOzeti(
            tarih, true, emptyMap(), null, null, null, null, null, emptyList(), emptyList(), null, null, null, null, null, null,
            null, null, null, null, null, null, null, null,
        )
        val plan = PlanGercek(
            satirlar = listOf(PlanSatiri("c", "Diş randevusu", IsTuru.RANDEVU, IsDurumu.ACIK, LocalTime.of(16, 0), null, false, null, 0)),
            planli = 1, biten = 0, kalan = 1, iptal = 0, zamaninda = 0, gec = 0, ortalamaFarkDk = null, ertelemeler = emptyList(), ertelemeSayisi = 0,
        )
        val kaynaklar = listOf(KaynakDurumu(Kaynak.EKRAN, true, IzinDurumu.VAR, null, null))
        val g = HalkaEsleyici.esle(GunGorunumu(halka, ozet, plan, Anlati("", emptyList()), kaynaklar))

        assertEquals(1380, g.uzunlukDk)
        assertNull(g.simdiDk)
        assertEquals(2, g.ekran.size)
        assertEquals(110.0, g.ekran[0].basDk, 1e-6)
        assertEquals(130.0, g.ekran[0].bitDk, 1e-6)
        assertEquals(HalkaGrubu.DIGER, g.ekran[1].grup)
        // Önceki geceden gelen uyku kırpılmaz: eksi dakikayla başlar.
        assertEquals(-50.0, g.uykular.single().basDk, 1e-6)
        // Saatli plan dakikaya (yaz saati: 14:00 = 780. dk), saatsizin planı halkaya girmez, açık plan eklenir.
        val kargo = g.isler.single { it.kimlik == "a" }
        assertEquals(780.0, kargo.planDk!!, 1e-6)
        assertEquals(820.0, kargo.bitisDk!!, 1e-6)
        assertNull(g.isler.single { it.kimlik == "b" }.planDk)
        val dis = g.isler.single { it.kimlik == "c" }
        assertFalse(dis.bitti)
        assertEquals(900.0, dis.planDk!!, 1e-6)
        // Okuma duvar saatini yazar.
        assertEquals("14:40", HalkaMetni.okuma(g, 820).saat)
        assertEquals("Kargo teslimi bitti (plan 14:00)", HalkaMetni.okuma(g, 820).satir)
        assertEquals("Tahmini uyku", HalkaMetni.dokum(g).first().metin)
        assertEquals("23:10–07:40", HalkaMetni.dokum(g).first().saat)
    }
}
