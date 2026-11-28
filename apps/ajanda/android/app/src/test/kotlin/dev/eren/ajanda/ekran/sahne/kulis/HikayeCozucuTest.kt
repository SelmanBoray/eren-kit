package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hikâye değerlerinin ayıklanması (§5.3): saat, aralık, süre, sayı, iş adı; metin değişmez. */
class HikayeCozucuTest {
    private fun degerler(metin: String) = HikayeCozucu.paragraf(metin, null).filterIsInstance<HikayeParcasi.Deger>()

    @Test
    fun saatVeEkiAyrilir() {
        val p = HikayeCozucu.paragraf("Telefonu sabah ilk kez 09:12'de eline aldın.", null)
        assertEquals("Telefonu sabah ilk kez 09:12'de eline aldın.", p.joinToString("") { it.metin })
        val d = p.filterIsInstance<HikayeParcasi.Deger>().single()
        assertEquals("09:12", d.metin)
        assertEquals(9 * 60 + 12, d.dakika)
    }

    @Test
    fun aralikIlkSaateGider() {
        val d = degerler("En uzun telefonsuz aran 2 saat 5 dakika sürdü (13:10–15:15).")
        assertEquals(listOf("2 saat 5 dakika", "13:10–15:15"), d.map { it.metin })
        assertNull(d[0].dakika)
        assertEquals(13 * 60 + 10, d[1].dakika)
    }

    @Test
    fun sureVeSayilarDokunulmazAmaVurgulu() {
        val d = degerler("Gün boyu 8.432 adım attın. Telefonu 46 kez eline aldın, toplam 45 dakika ekran.")
        assertEquals(listOf("8.432 adım", "46 kez", "45 dakika"), d.map { it.metin })
        assertTrue(d.all { it.dakika == null })
    }

    @Test
    fun ertesiGununSaatiHalkayaGitmez() {
        val d = degerler("Telefonu gece yarısını geçe, 00:40'ta bıraktın.").single()
        assertEquals("00:40", d.metin)
        assertNull(d.dakika)
    }

    @Test
    fun dunkuGeceninSaatiBuGuneGitmez() {
        val d = HikayeCozucu.paragraf("Gece 23:01'de telefonu bıraktın, sabah 07:40'ta yeniden eline aldın.", null, setOf("23:01"))
            .filterIsInstance<HikayeParcasi.Deger>()
        assertNull(d[0].dakika)
        assertEquals(7 * 60 + 40, d[1].dakika)
        val a = degerler("Tahminime göre 8 saat uyudun: 22:21–06:27.").last()
        assertEquals("22:21–06:27", a.metin)
        assertEquals(0, a.dakika)
    }

    @Test
    fun ornekVerideSabahUykusuDunkuSaatiBaglamaz() {
        val g = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun
        val h = HikayeCozucu.coz(g.anlati.paragraflar, g)
        val gece = g.halka.uykular.map { g.halka.yerel(it.basMs) }.filter { it.toLocalDate().isBefore(g.halka.tarih) }
        for (z in gece) {
            val s = dev.eren.ajanda.gozlem.TurkceMetin.saat(z.toLocalTime())
            h.paragraflar.first().filterIsInstance<HikayeParcasi.Deger>().filter { it.metin == s }.forEach { assertNull(it.dakika) }
        }
    }

    @Test
    fun isAdiTirnakIcindenVeHalkadakiAniyla() {
        val g = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun
        val biten = g.halka.bitenIsler.first { it.anMs != null }
        val p = HikayeCozucu.paragraf("İlk biten “${biten.baslik}” oldu.", g)
        val d = p.filterIsInstance<HikayeParcasi.Deger>().single()
        assertEquals(biten.baslik, d.metin)
        assertEquals(HikayeCozucu.gunDakikasi(biten.anMs!!, g.halka.dilim, g.halka.tarih), d.dakika)
        assertEquals(biten.saatli && biten.planMs != null, d.plan)
        // Tırnaklar düz metinde kalır.
        assertEquals("İlk biten “${biten.baslik}” oldu.", p.joinToString("") { it.metin })
    }

    @Test
    fun motorunAnlatisiOlduguGibiKalir() {
        for (s in OrnekSenaryo.entries) {
            val g = OrnekGozlem.kulis(s).bugun
            val h = HikayeCozucu.coz(g.anlati.paragraflar, g)
            assertEquals(s.name, g.anlati.paragraflar.filter { it.isNotBlank() }.joinToString("\n\n"), h.metin)
        }
    }
}
