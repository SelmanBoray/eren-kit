package dev.eren.ajanda.ekran.sahne.kulis.kadro

import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGrubu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class KadroMetniTest {
    private fun o(ad: String, dk: Int, oturum: Int, bilinmiyor: Boolean = false) =
        KadroOyuncusu("p.$ad", ad, bilinmiyor, HalkaGrubu.SOSYAL, dk, oturum, 1f)

    @Test
    fun sureKesinBicim() {
        assertEquals("45 dk", KadroMetni.sure(45))
        assertEquals("1 dk", KadroMetni.sure(1))
        assertEquals("1 sa 05 dk", KadroMetni.sure(65))
        assertEquals("2 sa 00 dk", KadroMetni.sure(120))
        assertEquals("12 sa 59 dk", KadroMetni.sure(779))
        assertEquals("1 dk'dan az", KadroMetni.sure(0))
    }

    @Test
    fun oturum() {
        assertEquals("9 oturum", KadroMetni.oturum(9))
        assertEquals("1 oturum", KadroMetni.oturum(1))
        assertNull(KadroMetni.oturum(0))
    }

    /** Özette "ilk"/"son" ile saat bölünmez boşlukla bağlı; karşılaştırma için düz boşluğa çevrilir. */
    private fun duz(s: String?) = s?.replace('\u00A0', ' ')

    @Test
    fun ilkVeSonSaatindenAyrilmaz() {
        val s = KadroMetni.ozet(46, 9 * 60 + 12, 23 * 60 + 5, suruyor = false)!!
        assertEquals(true, s.contains("ilk\u00A009:12") && s.contains("son\u00A023:05"))
    }

    @Test
    fun ozetKapanmisGun() {
        assertEquals("Ekran 46 kez açıldı; ilk 09:12, son 23:05.", duz(KadroMetni.ozet(46, 9 * 60 + 12, 23 * 60 + 5, suruyor = false)))
        // Son kullanım gece yarısını aşar.
        assertEquals("Ekran 46 kez açıldı; ilk 09:12, son 00:40.", duz(KadroMetni.ozet(46, 9 * 60 + 12, 1440 + 40, suruyor = false)))
        // 1–9 yazıyla (§10.1).
        assertEquals("Ekran üç kez açıldı; ilk 07:05.", duz(KadroMetni.ozet(3, 7 * 60 + 5, null, suruyor = false)))
        assertEquals("Ekran 12 kez açıldı.", duz(KadroMetni.ozet(12, null, null, suruyor = false)))
        assertEquals("Ekran hiç açılmadı.", duz(KadroMetni.ozet(0, null, null, suruyor = false)))
        assertNull(duz(KadroMetni.ozet(null, 500, 900, suruyor = false)))
    }

    @Test
    fun ozetSurenGun() {
        assertEquals("Ekran şimdilik 31 kez açıldı; ilk 08:40.", duz(KadroMetni.ozet(31, 8 * 60 + 40, null, suruyor = true)))
        assertEquals("Ekran şimdilik bir kez açıldı.", duz(KadroMetni.ozet(1, null, null, suruyor = true)))
        assertEquals("Ekran şimdilik hiç açılmadı.", duz(KadroMetni.ozet(0, null, null, suruyor = true)))
    }

    @Test
    fun bos() {
        assertEquals("Sahneye şimdilik kimse çıkmadı.", KadroMetni.bos(suruyor = true))
        assertEquals("O gün sahneye kimse çıkmadı.", KadroMetni.bos(suruyor = false))
    }

    @Test
    fun talkBackOkunusu() {
        assertEquals("Akış, 1 saat 5 dakika, 9 oturum.", KadroMetni.okunus(o("Akış", 65, 9)))
        assertEquals("Harita, 45 dakika, 1 oturum.", KadroMetni.okunus(o("Harita", 45, 1)))
        assertEquals("Gazete, 2 saat.", KadroMetni.okunus(o("Gazete", 120, 0)))
    }

    @Test
    fun halkaOkumasi() {
        assertEquals("Akış: bugün 1 sa 05 dk, 9 oturum", KadroMetni.okuma(o("Akış", 65, 9), "bugün"))
        assertEquals("Gazete: dün 2 sa 00 dk", KadroMetni.okuma(o("Gazete", 120, 0), "dün"))
        val b = LocalDate.of(2026, 3, 12)
        assertEquals("bugün", KadroMetni.gunSozu(b, b))
        assertEquals("dün", KadroMetni.gunSozu(b.minusDays(1), b))
        assertEquals("o gün", KadroMetni.gunSozu(b.minusDays(4), b))
    }

    @Test
    fun basHarf() {
        assertEquals("A", KadroMetni.basHarf(o("akış", 1, 1)))
        // Türkçe ad: i → İ; paket adından tahmin edilen Latin ad: i → I.
        assertEquals("İ", KadroMetni.basHarf(o("ilan", 1, 1)))
        assertEquals("I", KadroMetni.basHarf(o("instagram", 1, 1, bilinmiyor = true)))
        assertEquals("3", KadroMetni.basHarf(o("  3D Satranç", 1, 1)))
        assertEquals("·", KadroMetni.basHarf(o("…", 1, 1)))
    }
}
