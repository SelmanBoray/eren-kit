package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gün anlatısı: Türkçe ekler, bilinmeyen sayı yok, belirlenimci ama günden güne çeşitli. */
class GunAnlatisiTest {
    private val ekran =
        oturum("2026-03-11T18:00", "2026-03-11T18:10", "ornek.akis") +
            oturum("2026-03-11T23:00", "2026-03-11T23:40", "ornek.video") +
            oturum("2026-03-12T07:10", "2026-03-12T07:30", "ornek.sohbet") +
            oturum("2026-03-12T10:00", "2026-03-12T10:20", "ornek.sohbet") +
            oturum("2026-03-12T13:00", "2026-03-12T13:40", "ornek.video") +
            oturum("2026-03-12T22:50", "2026-03-12T23:06", "ornek.akis") +
            oturum("2026-03-13T07:00", "2026-03-13T07:05", "ornek.sohbet")
    private val ajanda = AjandaVerisi(
        gunun = listOf(
            isi("a", saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Kargo teslimi"),
            isi("b", saat = "15:00", durum = IsDurumu.TAMAM, baslik = "Su faturası"),
            isi("c", saat = "17:00"),
        ),
        tumu = emptyList(),
        olaylar = listOf(
            IsOlayi(an("2026-03-12T09:10"), IsOlayTuru.BITTI, "a", kesin = true),
            IsOlayi(an("2026-03-12T15:40"), IsOlayTuru.BITTI, "b", kesin = true),
        ),
    )

    private fun anlati(g: GunGirdisi): Anlati {
        val s = GunHesabi.hesapla(g)
        return GunAnlatisi.kur(s.ozet, s.plan, s.halka)
    }

    @Test
    fun doluGununHikayesi() {
        val a = anlati(girdi(ekran = ekran, ajanda = ajanda))
        val m = a.metin
        assertTrue(m, m.contains("23:40") && m.contains("07:10"))
        assertTrue(m, m.contains("7 saat 30 dakika"))
        assertTrue(m, m.contains("Saatli işler plandan ortalama 25 dakika sonra bitti."))
        assertTrue(m, m.contains("Planlanan 3 işten 2 tanesi bitti.") || m.contains("3 planlı işin 2 tanesini bitirdin."))
        assertTrue(m, m.contains("1 iş başka güne kaldı."))
        assertTrue(m, m.contains("23:06'da"))
        assertTrue(m, m.contains("“Kargo teslimi”"))
        assertFalse(m, m.contains("null"))
        assertTrue(a.paragraflar.size >= 3)
        // Aynı gün hep aynı metni verir.
        assertEquals(a, anlati(girdi(ekran = ekran, ajanda = ajanda)))
    }

    @Test
    fun bilinmeyenSoylenmez() {
        val a = anlati(girdi(ajanda = ajanda))
        assertFalse(a.metin.contains("ekran", ignoreCase = true))
        assertFalse(a.metin.contains("adım"))
        assertFalse(a.metin.contains("uyu"))
        assertTrue(a.metin.contains("2 tane"))
    }

    @Test
    fun bosGun() {
        val a = anlati(girdi())
        assertTrue(a.baslik, a.baslik == "Bu gün için elimde veri yok." || a.baslik == "Bu günü göremedim.")
        assertEquals(1, a.paragraflar.size)
    }

    @Test
    fun sureGunHenuzBitmediyseAksamSoylenmez() {
        val simdi = an("2026-03-12T14:00")
        val a = anlati(girdi(simdi = simdi, ekran = ekran.filter { it.anMs <= simdi }, ekranKapsam = Aralik(an("2026-03-10T00:00"), simdi), ajanda = ajanda))
        assertFalse(a.metin.contains("bıraktın."))
        assertTrue(a.metin, a.metin.contains("iş daha bekliyor") || a.metin.contains("seni bekliyor"))
    }

    @Test
    fun gundenGuneCesitlenir() {
        val basliklar = (0L..13L).map { n ->
            val t = GUN.plusDays(n)
            anlati(girdi(tarih = t, simdi = an("2026-04-01T12:00"), ekran = emptyList())).baslik
        }.toSet()
        assertTrue(basliklar.toString(), basliklar.size >= 2)
    }
}
