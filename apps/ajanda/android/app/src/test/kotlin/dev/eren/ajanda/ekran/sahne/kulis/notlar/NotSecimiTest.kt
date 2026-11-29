package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ADIM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.GECE
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HAFTA_SONU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ILK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UZUN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs

/** Notların seçimi (en çok üç, günde bir döner, gizlenen atlanır) ve kâğıt açıları. */
class NotSecimiTest {
    private val gun = LocalDate.of(2026, 11, 26)
    private val dort = listOf(ILK, HAFTA_SONU, ADIM, GECE)

    @Test fun bosListeBos() = assertEquals(emptyList<Any>(), NotSecimi.sec(emptyList(), emptySet(), gun))

    @Test
    fun ucVeAzi_hepsiMotorSirasiyla() {
        for (d in 0L..6L) {
            assertEquals(listOf(ILK, HAFTA_SONU, ADIM), NotSecimi.sec(listOf(ILK, HAFTA_SONU, ADIM), emptySet(), gun.plusDays(d)))
            assertEquals(listOf(ILK), NotSecimi.sec(listOf(ILK), emptySet(), gun.plusDays(d)))
        }
    }

    @Test
    fun ucten_fazlasi_gunde_bir_doner() {
        val gorulen = (0L..3L).map { NotSecimi.sec(dort, emptySet(), gun.plusDays(it)) }
        gorulen.forEach { s ->
            assertEquals(3, s.size)
            // Seçilenler motorun sırasında (en güçlü üstte).
            assertEquals(s.sortedBy { dort.indexOf(it) }, s)
        }
        // Dört ardışık günde her not en az bir kez dışarıda kalır; ardışık iki gün aynı değildir.
        dort.forEach { n -> assertTrue(gorulen.any { n !in it }) }
        gorulen.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        // Aynı gün hep aynı.
        assertEquals(gorulen[0], NotSecimi.sec(dort, emptySet(), gun))
    }

    @Test
    fun gizlenen_atlanir_yerine_siradaki_gelir() {
        val once = NotSecimi.sec(dort, emptySet(), gun)
        val gizlenen = once[1]
        val sonra = NotSecimi.sec(dort, setOf(gizlenen.anahtar), gun)
        assertEquals(3, sonra.size)
        assertFalse(gizlenen in sonra)
        // Ötekiler yerinde kalır, dışarıdaki dördüncü içeri girer.
        once.filter { it != gizlenen }.forEach { assertTrue(it in sonra) }
        assertTrue((dort - once.toSet()).single() in sonra)
    }

    @Test
    fun hepsi_gizliyse_bos() =
        assertEquals(emptyList<Any>(), NotSecimi.sec(listOf(ILK, UZUN), setOf(ILK.anahtar, UZUN.anahtar), gun))

    @Test
    fun eski_tarihte_de_calisir() =
        assertEquals(3, NotSecimi.sec(dort, emptySet(), LocalDate.of(1965, 3, 1)).size)

    @Test
    fun egim_sinirda_yonu_sirayla_degisir_ve_sabit() {
        for (d in 0L..30L) {
            val t = gun.plusDays(d)
            val e = (0..2).map { NotSecimi.egim(dort[it].anahtar, t, it) }
            e.forEach { assertTrue("$it", abs(it) in 0.6f..NotSecimi.EGIM_SINIRI) }
            assertTrue(e[0] * e[1] < 0f && e[1] * e[2] < 0f)
            assertEquals(e[0], NotSecimi.egim(dort[0].anahtar, t, 0))
        }
    }

    @Test
    fun dusus_son_acidan_dort_derece_uzakta_ve_ters_yonde() {
        assertEquals(-2.8f, NotSecimi.dusmeBasi(1.2f), 1e-4f)
        assertEquals(2.8f, NotSecimi.dusmeBasi(-1.2f), 1e-4f)
    }

    @Test
    fun ucma_karari() {
        val w = 1000f
        assertTrue(NotSecimi.ucsunMu(360f, w, 0f, 2000f))
        assertFalse(NotSecimi.ucsunMu(300f, w, 0f, 2000f))
        assertTrue(NotSecimi.ucsunMu(120f, w, 2500f, 2000f))
        assertFalse(NotSecimi.ucsunMu(50f, w, 2500f, 2000f))
        assertFalse(NotSecimi.ucsunMu(0f, w, 9000f, 2000f))
        assertEquals(0f, NotSecimi.kaydirmaOrani(100f, 0f))
        assertEquals(1f, NotSecimi.kaydirmaOrani(3000f, w))
    }
}
