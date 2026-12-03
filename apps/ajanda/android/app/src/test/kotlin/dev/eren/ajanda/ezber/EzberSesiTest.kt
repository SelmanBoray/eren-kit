package dev.eren.ajanda.ezber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

/** Ezber'in sesi: yasak sözler sabit, her şablonun her kolu yasak sözsüz ve biçimi doğru (EZBER.md §2.2). */
class EzberSesiTest {

    @Test
    fun yasakListesiBelgeyleAyni() {
        // KULIS.md §10.1 ve EZBER.md §2.2'nin listesi; biri çıkarılırsa bu test düşer.
        val belge = listOf(
            "fazla", "boşa", "verimsiz", "bağımlı", "çünkü", "bu yüzden", "sayesinde",
            "sağlıksız", "yalnız", "asosyal", "tembel", "takıntı", "kaçış",
        )
        assertTrue(EzberSesi.YASAK.containsAll(belge))
        for (y in belge + "çok") assertEquals(y, EzberSesi.yasakliSozVar("Bunda $y var."))
        assertEquals("bağımlı", EzberSesi.yasakliSozVar("Bağımlısın."))
        assertNull(EzberSesi.yasakliSozVar("Son bir ayda en çok bunu izledin."))
        assertNull(EzberSesi.yasakliSozVar("Bu hafta daha çok yürüdün."))
        assertEquals("çok", EzberSesi.yasakliSozVar("Çok izledin."))
        assertNull(EzberSesi.yasakliSozVar("Çokgen")) // sözcük sınırı
    }

    private fun denetle(metin: String) {
        assertNull(metin, EzberSesi.yasakliSozVar(metin))
        assertFalse(metin, metin.contains("null"))
        assertFalse(metin, metin.contains("00:00"))
        assertFalse(metin, metin.contains("  "))
        assertTrue(metin, metin.endsWith("."))
        assertTrue(metin, metin.first().isUpperCase() || metin.first().isDigit())
    }

    private val dayanak = Dayanak(6, 5, DayanakBirimi.HAFTA, PZT, PZT.plusDays(35))

    @Test
    fun butunSablonlarYasakSozsuz() {
        var n = 0
        fun kontrol(u: EzberUretici, t: Tutan) {
            for (g in listOf(false, true)) {
                denetle(u.cumle(t, g))
                n++
            }
        }
        for (gun in DayOfWeek.entries) for (d in RutinIsUretici.Dilim.entries) {
            kontrol(RutinIsUretici, Tutan("a", MaddeTuru.RUTIN_IS, dev.eren.ajanda.gozlem.Kaynak.AJANDA, dayanak, mapOf("ad" to "Spor", "gun" to "${gun.value}", "dilim" to d.kod)))
        }
        for (fiil in listOf("izle", "dinle", "cal")) for (enCok in listOf("0", "1")) for (dk in listOf(120, 75, 601)) for (h in listOf(3, 4)) {
            kontrol(IlgiMedyaUretici, Tutan("a", MaddeTuru.ILGI_MEDYA, dev.eren.ajanda.gozlem.Kaynak.MEDYA, dayanak, mapOf("ad" to "Kanal A", "dk" to "$dk", "hafta" to "$h", "fiil" to fiil, "enCok" to enCok)))
        }
        val saatler = listOf(null, "-30", "0", "420", "1410", "45")
        for (tur in RitimUretici.turler) for (ici in saatler) for (sonu in saatler) for (tahmini in listOf(true, false)) {
            if (ici == null && sonu == null) continue
            val d = HashMap<String, String>()
            ici?.let { d["ici"] = it; d["saat"] = it }
            sonu?.let { d["sonu"] = it }
            if (tahmini) d["tahmini"] = "1"
            val t = Tutan(tur.kod, tur, dev.eren.ajanda.gozlem.Kaynak.EKRAN, dayanak, d)
            if (tur == MaddeTuru.RITIM_ILK_DOKUNUS && ici == null) continue
            kontrol(RitimUretici, t)
        }
        for (s in DegisimUretici.SINYALLER) for (yon in listOf("artti", "azaldi")) {
            kontrol(DegisimUretici, Tutan("a", MaddeTuru.DEGISIM, s.kaynak, dayanak, mapOf("ad" to s.ad, "yon" to yon, "oran" to "37", "sure" to if (s.sure) "1" else "0")))
        }
        // Motorun öteki metinleri.
        for (k in 0..15) {
            denetle(EzberSesi.unutOnayi(k))
            denetle(EzberSesi.unutuldu(k))
        }
        for (t in MaddeTuru.entries) for (b in DayanakBirimi.entries) for (tutan in 1..12) {
            val m = EzberSesi.dayanakMetni(t, Dayanak(12, tutan, b, PZT, PZT), PZT.plusDays(tutan * 30L))
            assertNull(m, EzberSesi.yasakliSozVar(m))
        }
        for (m in listOf(EzberSesi.SOLUYOR_ALT, EzberSesi.ESKI_ALT, EzberSesi.YANLIS_TOSTU)) denetle(m)
        assertTrue(n > 300)
    }

    @Test
    fun bicimler() {
        assertEquals("6 haftanın 5'inde · 5 Ocak'tan beri", EzberSesi.dayanakMetni(MaddeTuru.RUTIN_IS, dayanak, PZT))
        assertEquals(listOf("1'inde", "2'sinde", "3'ünde", "4'ünde", "5'inde", "6'sında", "9'unda", "10'unda", "40'ında", "100'ünde"), listOf(1, 2, 3, 4, 5, 6, 9, 10, 40, 100).map(EzberSesi::iyelikte))
        assertEquals("1 Eylül'den", EzberSesi.tarihten(java.time.LocalDate.of(2026, 9, 1)))
        assertEquals("3 Kasım'dan", EzberSesi.tarihten(java.time.LocalDate.of(2026, 11, 3)))
        assertEquals("gece yarısı", EzberSesi.saatSoz(1440))
        assertEquals("23:30", EzberSesi.saatSoz(-30))
        assertEquals("spor salonu", EzberSesi.normal("  Spor \t SALONU "))
        assertEquals("ılık iş", EzberSesi.normal("ILIK İŞ"))
    }
}
