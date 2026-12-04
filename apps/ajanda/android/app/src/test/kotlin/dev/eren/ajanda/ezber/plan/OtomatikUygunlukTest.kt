package dev.eren.ajanda.ezber.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Kendiliğinden eklemeye uygunluğun bugünkü sınırı (EZBER.md §4.3; Z7). Bildirilen olay ve grup bu teslimde hiçbir
 * yoldan eklenmez; bunu genişletmek kullanıcının kararıdır ve yalnız [OtomatikUygunluk]'ta değişir: o gün bu sınama da
 * bilerek değişir.
 */
class OtomatikUygunlukTest {
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val an = LocalDateTime.of(2026, 3, 13, 15, 0)

    private fun bulgu(sinif: PlanSinifi = PlanSinifi.KESIN, yol: OnayYolu? = OnayYolu.A, grup: Boolean = false, gerekce: Set<Gerekce> = emptySet(), secenek: Int = 1) =
        PlanBulgusu(
            sinif, yol, Konusma("k", "Kurgu", grup), List(secenek) { an.plusHours(it.toLong()) }, an.toLocalDate(), null, dilim,
            null, null, "Kurgu ile buluşma", "yarın 15:00", Instant.EPOCH, null, gerekce,
        )

    @Test
    fun yalnizBirebirTekAnliKesinPlanUygun() {
        assertTrue(OtomatikUygunluk.uygun(bulgu()))
        for (y in OnayYolu.entries) assertTrue(OtomatikUygunluk.uygun(bulgu(yol = y)))
        assertFalse("onay yolu yok", OtomatikUygunluk.uygun(bulgu(yol = null)))
        assertFalse(OtomatikUygunluk.uygun(bulgu(sinif = PlanSinifi.FIS)))
        assertFalse(OtomatikUygunluk.uygun(bulgu(sinif = PlanSinifi.GUN_FISI, secenek = 0)))
        assertFalse("iki seçenek", OtomatikUygunluk.uygun(bulgu(secenek = 2)))
    }

    /**
     * Kullanıcı kararı 2026-12-04 ("otomatik ekleme olsun"): birebirde kesin bildirilen olay uygun; grup hiçbir zaman.
     * Onay yolu olmayan kesin bulgu ancak gerekçesi yalnız BILDIRIM ise uygun.
     */
    @Test
    fun bildirilenOlayBirebirdeUygunGrupHicUygunDegil() {
        assertTrue(OtomatikUygunluk.uygun(bulgu(yol = null, gerekce = setOf(Gerekce.BILDIRIM))))
        assertFalse("bildirim ama kuşkulu", OtomatikUygunluk.uygun(bulgu(yol = null, gerekce = setOf(Gerekce.BILDIRIM, Gerekce.BELIRSIZ_SAAT))))
        assertFalse("bildirim ama fiş", OtomatikUygunluk.uygun(bulgu(sinif = PlanSinifi.FIS, yol = null, gerekce = setOf(Gerekce.BILDIRIM))))
        assertFalse("bildirim ama iki seçenek", OtomatikUygunluk.uygun(bulgu(yol = null, gerekce = setOf(Gerekce.BILDIRIM), secenek = 2)))
        assertFalse(OtomatikUygunluk.uygun(bulgu(yol = null, gerekce = setOf(Gerekce.BILDIRIM), grup = true)))
        assertFalse(OtomatikUygunluk.uygun(bulgu(grup = true)))
        assertFalse(OtomatikUygunluk.uygun(bulgu(gerekce = setOf(Gerekce.GRUP))))
        assertEquals(setOf(Gerekce.GRUP), OtomatikUygunluk.DISLANAN_GEREKCELER)
        assertFalse(OtomatikUygunluk.GRUP_EKLENIR)
        // Fişin alanlarıyla da aynı karar.
        assertTrue(OtomatikUygunluk.uygun(kesin = true, grup = false, gerekceler = setOf(Gerekce.BILDIRIM), secenekSayisi = 1))
        assertFalse(OtomatikUygunluk.uygun(kesin = true, grup = true, gerekceler = setOf(Gerekce.BILDIRIM), secenekSayisi = 1))
        assertTrue(OtomatikUygunluk.uygun(kesin = true, grup = false, gerekceler = setOf(Gerekce.GEC_ONAY), secenekSayisi = 1))
    }

    /** Gerçek tanıyıcıyla: birebirde "yarın 9da iş var" uygun, "yarın 9da görüşme var" değil; grupta hiçbiri. */
    @Test
    fun tanıyicininBildirilenOlayVeGrupBulgusu() {
        val t = PlanTakipcisi(PlanTaniyici(dilim))
        val simdi = Instant.parse("2026-03-12T15:00:00Z")
        val olay = t.isle(Konusma("k1", "Kurgu", false), Ileti("yarın 9da iş var", simdi, GonderenTuru.KARSI))
        assertTrue(olay.single().let(OtomatikUygunluk::uygun))
        val belirsiz = t.isle(Konusma("k4", "Kurgu 4", false), Ileti("yarın 9da görüşme var", simdi, GonderenTuru.KARSI))
        assertTrue(belirsiz.isNotEmpty() && belirsiz.none(OtomatikUygunluk::uygun))
        val g = Konusma("k2", "Kurgu Grup", true)
        val grup = t.isle(g, Ileti("tamam yarın 15:00'te kahve, görüşürüz", simdi, GonderenTuru.KARSI)) +
            t.isle(g, Ileti("yarın sabah 9da iş var", simdi, GonderenTuru.KARSI))
        assertTrue(grup.size == 2 && grup.none(OtomatikUygunluk::uygun))
        val birebir = t.isle(Konusma("k3", "Kurgu Arkadaş", false), Ileti("tamam yarın 15:00'te kahve, görüşürüz", simdi, GonderenTuru.KARSI))
        assertTrue(birebir.any(OtomatikUygunluk::uygun))
    }
}
