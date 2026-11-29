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
        val d = HikayeCozucu.paragraf("Telefon 23:01'den beri kenarda; sabah 07:40'ta yeniden dokundun.", null, setOf("23:01"))
            .filterIsInstance<HikayeParcasi.Deger>()
        assertNull(d[0].dakika)
        assertEquals(7 * 60 + 40, d[1].dakika)
    }

    /** Gece yarısını aşan uyku aralığı bu günün akşamında başlar: halka o saate döner, 00:00'a değil. */
    @Test
    fun geceYarisiniAsanAralikBasladigiSaateGider() {
        val a = degerler("Uyku, tahminen 22:21–06:27.").single()
        assertEquals("22:21–06:27", a.metin)
        assertEquals(22 * 60 + 21, a.dakika)
    }

    /** Ertesi güne ait saatler (kapanış paragrafı) halkaya bağlanmaz. */
    @Test
    fun ertesiGununAraligiVeSaatiBaglanmaz() {
        val ertesi = setOf("00:55", "07:30")
        val a = HikayeCozucu.paragraf("Uyku, tahminen 00:55–07:30.", null, ertesiGun = ertesi).filterIsInstance<HikayeParcasi.Deger>().single()
        assertNull(a.dakika)
        val s = HikayeCozucu.paragraf("Uyku, tahminen gece yarısından 07:30'a kadar.", null, ertesiGun = ertesi)
            .filterIsInstance<HikayeParcasi.Deger>().single()
        assertEquals("07:30", s.metin)
        assertNull(s.dakika)
    }

    /** Motor 1–9'u yazıyla söyler (§10.7); onlar da değerdir (§5.3), dokunulmaz ama vurgulu. */
    @Test
    fun yaziylaSayilarVurgulanir() {
        fun metinler(m: String) = degerler(m).map { it.metin }
        assertEquals(listOf("Dört işin üçü", "iki iş"), metinler("Dört işin üçü kapandı; iki iş de yarına kaydı."))
        assertEquals(listOf("iki iş"), metinler("Şu ana dek iki iş bitti."))
        assertEquals(listOf("Üç iş"), metinler("Üç iş açık kaldı; acelesi yok."))
        assertEquals(listOf("İki işin"), metinler("İki işin hepsi kapandı."))
        assertEquals(listOf("12 işin 10'u"), metinler("12 işin 10'u kapandı."))
        assertEquals(listOf("12 işin dokuzu"), metinler("12 işin dokuzu kapandı."))
        assertEquals(listOf("Rapor", "bir buçuk saate yakın"), metinler("“Rapor” planından bir buçuk saate yakın sonra bitti."))
        assertEquals(listOf("Rapor", "üç buçuk saat"), metinler("“Rapor” planından üç buçuk saat önce bitti."))
        assertEquals(listOf("bir saat"), metinler("Planından bir saat kadar sonra bitti."))
        assertTrue(degerler("Dört işin üçü kapandı; iki iş de yarına kaydı.").all { it.dakika == null })
        // Sayı olmayan "bir" değer değildir.
        assertEquals(emptyList<String>(), metinler("Sakin bir sabah, kalabalık bir öğleden sonra. Günün tek işi kapandı."))
    }

    /** Biten günlerde (örnek veri) kapanış paragrafının uyku aralığı o gecenin başladığı saate bağlanır. */
    @Test
    fun ornekVerideBitenGununUykusuAksamaBaglanir() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val bugun = motor.kulis().bugun.halka.tarih
        var gorulen = 0
        for (geri in 1L..10L) {
            val g = motor.gun(bugun.minusDays(geri))
            val h = HikayeCozucu.coz(g.anlati.paragraflar, g)
            val araliklar = h.paragraflar.last().filterIsInstance<HikayeParcasi.Deger>().filter { '–' in it.metin }
            for (a in araliklar) {
                val u = g.halka.uykular.first { dev.eren.ajanda.gozlem.TurkceMetin.saat(g.halka.yerel(it.basMs).toLocalTime()) == a.metin.substringBefore('–') }
                val bas = g.halka.yerel(u.basMs)
                if (bas.toLocalDate() == g.halka.tarih) assertEquals(bas.hour * 60 + bas.minute, a.dakika) else assertNull(a.dakika)
                gorulen++
            }
            // Hiçbir bağlantı gün dışına çıkmaz.
            h.degerler.mapNotNull { it.dakika }.forEach { assertTrue(it in 0 until 24 * 60) }
        }
        assertTrue("örnek veride kapanışında uyku aralığı olan gün var", gorulen > 0)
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
