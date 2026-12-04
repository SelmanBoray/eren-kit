package dev.eren.ajanda.ezber.plan

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bildirilen olay (EZBER.md §4.2 "bildirim"): karşı taraf kullanıcıya gün ve saatli bir olay bildirir ("yarın 9da iş
 * var"). En çok fiş, başlık "{Olay} ({konuşma} yazdı)", saat belirsizse iki seçenek; kesin hiçbir zaman. Uydurma iletiler;
 * referans perşembe 3 Aralık 2026 14:00.
 */
class BildirimKarariTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val t0: Instant = LocalDateTime.of(2026, 12, 3, 14, 0).atZone(ist).toInstant()
    private val deniz = Konusma("k1", "Deniz", grup = false)
    private val ekip = Konusma("g1", "Kurgu Ekip", grup = true)

    private fun an(g: Int, s: Int, d: Int = 0) = LocalDateTime.of(2026, 12, g, s, d)
    private fun isle(metin: String, kim: GonderenTuru = GonderenTuru.KARSI, konusma: Konusma = deniz, t: PlanTakipcisi = PlanTakipcisi()) =
        t.isle(konusma, Ileti(metin, t0, kim))

    private fun fis(metin: String): PlanBulgusu {
        val b = isle(metin).single()
        assertEquals(metin, PlanSinifi.FIS, b.sinif)
        assertTrue(metin, Gerekce.BILDIRIM in b.gerekceler)
        assertNull(metin, b.yol)
        return b
    }

    @Test
    fun kullanicininIletisiVeYakinBicimleri() {
        val iki = listOf(an(4, 9), an(4, 21))
        for (m in listOf("yarın 9da iş var", "yarın 9'da iş var", "yarin 9da is var", "YARIN 9DA İŞ VAR", "yarın saat 9da iş var",
            "Yarın saat 9'da iş var.", "yarın 9'da işin var", "yarın 9da iş var haberin olsun", "yarın 9da işin var, erken yat")) {
            val b = fis(m)
            assertEquals(m, iki, b.secenekler)
            assertEquals(m, "İş (Deniz yazdı)", b.baslik)
            assertEquals(m, Etkinlik.IS, b.etkinlik)
            assertEquals(m, setOf(Gerekce.BILDIRIM, Gerekce.BELIRSIZ_SAAT), b.gerekceler)
            assertEquals(m, null, b.tekilAnahtari) // iki seçenek: tek an yok
        }
        assertEquals("yarın 9da", fis("yarın 9da iş var").ifade)
        assertEquals("yarın saat 9'da", fis("Yarın saat 9'da iş var.").ifade.lowercase())
        assertEquals(listOf(an(4, 9)), fis("yarın sabah 9da iş var").secenekler)
        assertEquals(listOf(an(4, 21)), fis("yarın akşam 9'da iş var").secenekler)
        assertEquals(setOf(Gerekce.BILDIRIM), fis("yarın sabah 9da iş var").gerekceler)
    }

    @Test
    fun digerOlaylar() {
        fun kontrol(m: String, baslik: String, secenekler: List<LocalDateTime>) {
            val b = fis(m)
            assertEquals(m, baslik, b.baslik)
            assertEquals(m, secenekler, b.secenekler)
        }
        kontrol("yarın sabah 8'de nöbetin var", "Nöbet (Deniz yazdı)", listOf(an(4, 8)))
        kontrol("salı 3'te doktor randevun var", "Randevu (Deniz yazdı)", listOf(an(8, 15)))
        kontrol("pazartesi 14:00'te toplantı olacak", "Toplantı (Deniz yazdı)", listOf(an(7, 14)))
        kontrol("cumartesi 10'da sınav var", "Sınav (Deniz yazdı)", listOf(an(5, 10), an(5, 22)))
        kontrol("yarın 10'da iş görüşmen var", "Görüşme (Deniz yazdı)", listOf(an(4, 10), an(4, 22)))
        kontrol("yarın 9da toplantınız var", "Toplantı (Deniz yazdı)", listOf(an(4, 9), an(4, 21)))
        kontrol("çarşamba 16:00'da dişçi randevun var", "Randevu (Deniz yazdı)", listOf(an(9, 16)))
        kontrol("bugün 6da antrenman var", "Antrenman (Deniz yazdı)", listOf(an(3, 18)))
    }

    @Test
    fun fisDogmayanlar() {
        val yok = listOf(
            "yarın 9da maç var", "saat 5'te tren var", "akşam 8'de dizinin yeni bölümü var", "yarın 9'da işim var",
            "dün 9'da iş vardı", "9'da iş var mı", "yarın 9da iş var mı?", "patron yarın 9da iş var dedi",
            "yarın 9da iş var hahaha şaka", "Doğrulama kodunuz 4821. Yarın 9'da randevunuz var", "yarın 9da işi var",
            "yarın 9da iş yok", "yarın 9da iş var gelemem", "yarın 9da toplantım var", "belki yarın 9da iş var",
            "her pazartesi 9da toplantı var", "yarın 9da elektrik kesintisi var", "benim yarın 9da iş var",
            "yarın 9da çıkıyorum akşam toplantı var", "yarın 9da sınav var değil mi", "yarın 9 ile 11 arası sınav var",
            "yarın iş var", "9da iş var", "yarın 9da kardeşimin sınavı var", "yarın 9da iş var dedin ya",
        )
        for (m in yok) assertEquals(m, emptyList<PlanBulgusu>(), isle(m))
        assertEquals("kullanıcının kendi iletisi", emptyList<PlanBulgusu>(), isle("yarın 9da iş var", GonderenTuru.BEN))
        assertEquals("gönderen bilinmiyor", emptyList<PlanBulgusu>(), isle("yarın 9da iş var", GonderenTuru.BILINMIYOR))
        assertEquals("grup", emptyList<PlanBulgusu>(), isle("yarın 9da toplantı var", konusma = ekip))
    }

    /** Bildirim teklif değildir: ardından gelen "tamam" onu kesinleştiremez, bekleyen teklif kalmaz. */
    @Test
    fun kesinlesmez() {
        val t = PlanTakipcisi()
        assertEquals(PlanSinifi.FIS, isle("yarın sabah 9da iş var", t = t).single().sinif)
        assertTrue(t.bekleyenTeklifler(t0).isEmpty())
        assertEquals(emptyList<PlanBulgusu>(), t.isle(deniz, Ileti("tamam", t0.plusSeconds(60), GonderenTuru.BEN)))
        assertEquals(emptyList<PlanBulgusu>(), t.isle(deniz, Ileti("tamam", t0.plusSeconds(120), GonderenTuru.KARSI)))
    }

    /** Ortak plan yolu değişmez: bildirim biçimli ama davet, ya da sözlüğe yeni giren sözcük etkinlik sayılmaz. */
    @Test
    fun ortakPlanDegismez() {
        val davet = isle("yarın 3te toplantı var gelir misin").single()
        assertEquals("Deniz ile toplantı", davet.baslik)
        assertTrue(Gerekce.BILDIRIM !in davet.gerekceler)
        assertEquals("Deniz ile kahve", isle("yarın 3te iş çıkışı kahve içelim mi").single().baslik)
        assertNull(Sozluk.etkinlik("yarin 5te is cikisi"))
        assertNull(Sozluk.etkinlik("cumartesi sinav var"))
    }
}
