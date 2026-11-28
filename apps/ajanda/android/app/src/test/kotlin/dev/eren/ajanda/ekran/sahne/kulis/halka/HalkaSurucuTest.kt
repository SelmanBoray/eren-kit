package dev.eren.ajanda.ekran.sahne.kulis.halka

import android.view.HapticFeedbackConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sürüklemenin saf kuralları (§7.2, §7.3): doğrudan izleme, gece yarısı ve şimdi ucu, çeyrek/saat, iş, sevinç. */
class HalkaSurucuTest {
    /** Dakikanın açısı (1440'lık gün). */
    private fun a(dk: Int) = dk / 4f

    @Test
    fun basaDokununcaTutamakParmaginAltina() {
        val s = HalkaSurucu(1440, 1439, emptyList())
        assertEquals(listOf(HalkaDokunusu.BASLA), s.basla(a(540), 0))
        assertEquals(540, s.deger)
    }

    @Test
    fun ceyrekVeSaatSinirlari() {
        val s = HalkaSurucu(1440, 1439, emptyList())
        s.basla(a(540), 0)
        val olaylar = (1..6).map { i -> s.surukle(a(540 + 10 * i), i * 16L) }
        assertEquals(600, s.deger)
        assertEquals(
            listOf(emptyList(), listOf(HalkaDokunusu.CEYREK), listOf(HalkaDokunusu.CEYREK), emptyList(), listOf(HalkaDokunusu.CEYREK), listOf(HalkaDokunusu.SAAT)),
            olaylar,
        )
        // Geri yönde de aynı sınırlar.
        assertEquals(listOf(HalkaDokunusu.SAAT), s.surukle(a(590), 200))
    }

    @Test
    fun geceYarisindanGecmezUctaDurur() {
        val s = HalkaSurucu(1440, 1439, emptyList())
        s.basla(a(1430), 0)
        s.surukle(a(1438), 16)
        assertEquals(listOf(HalkaDokunusu.UC), s.surukle(a(4), 32))
        assertEquals(1439, s.deger)
        // Uçta kaldıkça yeniden titremez.
        assertFalse(HalkaDokunusu.UC in s.surukle(a(12), 48))
        assertEquals(1439, s.deger)
        // Parmak dönünce değer yeniden izler.
        s.surukle(a(1436), 64)
        assertEquals(1436, s.deger)
        // Öbür uç: 00:00'dan geriye geçilmez.
        s.basla(a(5), 100)
        s.surukle(a(1), 116)
        assertEquals(listOf(HalkaDokunusu.UC), s.surukle(a(1430), 132))
        assertEquals(0, s.deger)
    }

    @Test
    fun bugundeSimdidenIleriGidilmez() {
        val s = HalkaSurucu(1440, 872, emptyList())
        s.basla(a(900), 0)
        assertEquals(872, s.deger)
        s.basla(a(860), 10)
        assertTrue(HalkaDokunusu.UC in s.surukle(a(880), 26))
        assertEquals(872, s.deger)
    }

    @Test
    fun isNoktasinaGirince() {
        val s = HalkaSurucu(1440, 1439, listOf(560.0))
        s.basla(a(540), 0)
        assertTrue(s.surukle(a(550), 16).isEmpty())
        // 555'i de geçer: çeyrek ve iş birlikte (titreşimde iş öne geçer).
        assertEquals(listOf(HalkaDokunusu.CEYREK, HalkaDokunusu.IS), s.surukle(a(558), 32))
        assertTrue(HalkaDokunusu.IS !in s.surukle(a(559), 48))
        assertTrue(HalkaDokunusu.IS !in s.surukle(a(570), 64))
        assertTrue(HalkaDokunusu.IS in s.surukle(a(561), 80))
    }

    @Test
    fun ikiSaniyedenKisaTamTurSevinc() {
        val s = HalkaSurucu(1440, 1439, emptyList())
        s.basla(0f, 0)
        val olaylar = (1..36).flatMap { i -> s.surukle((i * 10f) % 360f, i * 28L) }
        assertEquals(1, olaylar.count { it == HalkaDokunusu.SEVINC })
        assertTrue(s.sevincVerildi)
        // İkinci tur aynı günde yeniden vermez.
        val ikinci = (1..36).flatMap { i -> s.surukle((i * 10f) % 360f, 2000L + i * 28L) }
        assertFalse(HalkaDokunusu.SEVINC in ikinci)
    }

    @Test
    fun yavasTurSevincDegil() {
        val s = HalkaSurucu(1440, 1439, emptyList())
        s.basla(0f, 0)
        val olaylar = (1..36).flatMap { i -> s.surukle((i * 10f) % 360f, i * 100L) }
        assertFalse(HalkaDokunusu.SEVINC in olaylar)
    }

    @Test
    fun dokunsalTurleriVeYedekleri() {
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, sabitler(HalkaDokunusu.SAAT, 34))
        assertEquals(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK, sabitler(HalkaDokunusu.CEYREK, 35))
        assertEquals(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE, sabitler(HalkaDokunusu.BASLA, 34))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, sabitler(HalkaDokunusu.SAAT, 31))
        assertEquals(HapticFeedbackConstants.CONFIRM, sabitler(HalkaDokunusu.IS, 30))
        assertEquals(HapticFeedbackConstants.REJECT, sabitler(HalkaDokunusu.UC, 30))
        assertEquals(HapticFeedbackConstants.GESTURE_END, sabitler(HalkaDokunusu.BITIS, 30))
        // API < 30 yedekleri (§7.3).
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, sabitler(HalkaDokunusu.BASLA, 26))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, sabitler(HalkaDokunusu.CEYREK, 26))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, sabitler(HalkaDokunusu.IS, 29))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, sabitler(HalkaDokunusu.UC, 26))
        assertNull(sabitler(HalkaDokunusu.BITIS, 26))
    }
}
