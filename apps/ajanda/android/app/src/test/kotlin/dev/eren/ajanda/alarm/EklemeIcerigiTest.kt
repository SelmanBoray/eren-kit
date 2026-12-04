package dev.eren.ajanda.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** "Plana ekledim" bildiriminin metni ve toplanması (EZBER.md §4.6 adım 2). */
class EklemeIcerigiTest {
    private val bugun = LocalDate.of(2026, 3, 12) // Perşembe

    @Test
    fun satirGunAdiSaatVeBaslik() {
        assertEquals("Cumartesi 20:00 · Ayşe ile yemek", EklemeIcerigi.satir(LocalDateTime.of(2026, 3, 14, 20, 0), "Ayşe ile yemek", bugun))
        assertEquals("Perşembe 09:05 · Kahve", EklemeIcerigi.satir(LocalDateTime.of(2026, 3, 12, 9, 5), "Kahve", bugun))
        assertEquals("19 Mart Perşembe 15:00 · Kahve", EklemeIcerigi.satir(LocalDateTime.of(2026, 3, 19, 15, 0), "Kahve", bugun))
    }

    @Test
    fun tekEklemeGeriAlVeAc() {
        val g = EklemeIcerigi.gorunum(listOf(EklemeIcerigi.Satir("k1", "Cumartesi 20:00 · Ayşe ile yemek")))
        assertEquals("Plana ekledim", g.baslik)
        assertEquals("Cumartesi 20:00 · Ayşe ile yemek", g.metin)
        assertEquals("Geri al", g.geriAlEtiketi)
        assertEquals("k1", g.acilacakKayit)
        assertFalse("kilit ekranında ad yok", "Ayşe" in g.gizliMetin)
    }

    @Test
    fun birdenCokEklemeTekBildirimdeToplanir() {
        var l = EklemeIcerigi.birlestir(emptyList(), EklemeIcerigi.Satir("k1", "A"))
        l = EklemeIcerigi.birlestir(l, EklemeIcerigi.Satir("k2", "B"))
        l = EklemeIcerigi.birlestir(l, EklemeIcerigi.Satir("k1", "A2"))
        assertEquals(listOf("k2", "k1"), l.map { it.kayitId })
        val g = EklemeIcerigi.gorunum(l)
        assertEquals("Plana ekledim", g.baslik)
        assertEquals("2 plan · A2", g.metin)
        assertEquals(listOf("A2", "B"), g.satirlar)
        assertEquals("Tümünü geri al", g.geriAlEtiketi)
        assertNull(g.acilacakKayit)
        val cok = (1..7).fold(emptyList<EklemeIcerigi.Satir>()) { a, i -> EklemeIcerigi.birlestir(a, EklemeIcerigi.Satir("k$i", "S$i")) }
        val gc = EklemeIcerigi.gorunum(cok)
        assertEquals(5, gc.satirlar.size)
        assertEquals(2, gc.tasan)
        assertEquals("+2 plan daha", EklemeIcerigi.tasan(gc.tasan))
    }

    @Test
    fun soruVeBilgiCumleleri() {
        assertEquals("Bu planı değiştirmiştin. Yine de kaldırayım mı?", EklemeIcerigi.SORU)
        assertTrue(EklemeIcerigi.soru(listOf("Ayşe ile yemek")).metin.endsWith(EklemeIcerigi.SORU))
        assertTrue(EklemeIcerigi.soru(listOf("A", "B")).metin.endsWith(EklemeIcerigi.SORU_COGUL))
        val b = EklemeIcerigi.geriAlindi(listOf("Ayşe ile yemek"))
        assertEquals("Geri aldım", b.baslik)
        assertTrue(b.sureli && b.metin.startsWith("Ayşe ile yemek"))
        assertFalse(EklemeIcerigi.durdu("x").sureli)
        assertEquals("Eklenen planlar", EklemeIcerigi.KANAL)
    }
}
