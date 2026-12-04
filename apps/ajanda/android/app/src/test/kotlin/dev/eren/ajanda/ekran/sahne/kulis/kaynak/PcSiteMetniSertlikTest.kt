package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Düşmanca girdiye karşı bölümün metinleri (saf): büyük sayılar ve birleşen işaret seli. */
class PcSiteMetniSertlikTest {
    @Test
    fun buyukZiyaretSayisiTasmaz() {
        // Kayıt başına en çok 100 000; bozuk ya da düşmanca bir PC bir günde Int'i aşan toplam yollayabilir.
        val g = PcSiteGunu(SiteDurumu.ACIK, List(30_000) { SiteSatiri("s$it.example", 100_000) }, emptyList())
        assertEquals(3_000_000_000L, g.ziyaret)
        assertEquals("30.000 site, 3.000.000.000 ziyaret.", PcSiteMetni.ozet(g.siteler.size, g.ziyaret))
        assertEquals("3.000.000.000 ziyaret", PcSiteMetni.ziyaret(3_000_000_000L))
    }

    @Test
    fun birlesenIsaretSeliKirpilir() {
        // Üst üste yığılan işaretler satırın dışına taşıp komşu satırların üstüne çizilir ("zalgo").
        val sel = "a" + "́".repeat(60) + "b" + "⃝".repeat(10) + "c"
        val s = PcSiteMetni.sorgu(sel)
        assertTrue(s, s.count { Character.getType(it) == Character.NON_SPACING_MARK.toInt() || Character.getType(it) == Character.ENCLOSING_MARK.toInt() } <= 2 * PcSiteMetni.AZAMI_ISARET)
        assertTrue(s.startsWith("á") && "b" in s && s.endsWith("c"))
        // Olağan yazı bozulmaz: ayrık yazılmış Türkçe harf (i + nokta) ve Hint yazısı işaretleri.
        assertEquals("i̇ş", PcSiteMetni.sorgu("i̇ş"))
        assertEquals("क्षि", PcSiteMetni.sorgu("क्षि"))
    }
}
