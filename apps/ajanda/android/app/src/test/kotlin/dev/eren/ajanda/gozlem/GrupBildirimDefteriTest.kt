package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ezber.plan.Etkinlik
import dev.eren.ajanda.ezber.plan.Gerekce
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Grupta bildirilen olayın saklanan yarısı: gerekçe alanı (eski satırlar boş küme okunur), aynı olayın tek fişi
 * (yineleme, daha belirli yineleme, düzeltme) ve grup başına üst sınır. Birebir konuşma bu korkuluklardan geçmez.
 * Uydurma konuşmalar; referans perşembe 12 Mart 2026 18:00 (Europe/Istanbul).
 */
class GrupBildirimDefteriTest {
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val simdi = Instant.parse("2026-03-12T15:00:00Z")
    private val ms = simdi.toEpochMilli()
    private val depo = BellekGozlemDeposu()
    private val d = MesajPlanDefteri(depo).also { it.ac(true) }
    private val ekip = Konusma("k_grup1", "Kurgu Proje Ekibi", grup = true)
    private val birebir = Konusma("k_ornek1", "Kurgu Arkadaş", grup = false)
    private var sira = 0L

    @org.junit.After
    fun kapat() = d.ac(false)

    private fun an(g: Int, s: Int, dk: Int = 0) = LocalDateTime.of(2026, 3, g, s, dk)

    /** Her çağrı ayrı bir bildirim (süreç yeniden açılmış gibi yeni bağlam); iletiler zaman sırasıyla. */
    private fun yaz(metin: String, konusma: Konusma = ekip, iletiAni: Instant = simdi.plusSeconds(60 * ++sira)) {
        val b = d.baglam(ms, dilim)
        val l = b.takipci.isle(konusma, Ileti(metin, iletiAni, GonderenTuru.KARSI))
        d.kaydet(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms)
    }

    private fun secenekler() = d.fisler(ms).map { it.secenekler }

    @Test
    fun gerekceSaklanirTurAyrilir() {
        yaz("yarın 10'da toplantı var")
        val f = d.fisler(ms).single()
        assertEquals(setOf(Gerekce.BILDIRIM, Gerekce.GRUP, Gerekce.BELIRSIZ_SAAT), f.gerekceler)
        assertTrue(f.bildirim && f.grup && !f.kesin)
        assertEquals("Toplantı (Kurgu Proje Ekibi grubunda)", f.baslik)
        yaz("yarın 15:00'te kahve içelim mi", birebir)
        val teklif = d.fisler(ms).single { !it.grup }
        assertFalse(teklif.bildirim)
        assertTrue(Gerekce.TEKLIF_ONAYSIZ in teklif.gerekceler)
    }

    /** Gerekçe sütunu olmayan (eski) satır boş küme okunur; tanınmayan kod yok sayılır. */
    @Test
    fun eskiSatirOkunur() {
        val ortak = listOf("k_ornek1|1773403200", "0", "k_ornek1", "Kurgu Arkadaş", "com.ornek.mesaj", "0", "2026-03-13T15:00",
            "2026-03-13", "-", "Europe/Istanbul", "KAHVE", "Kurgu Arkadaş ile kahve", "yarın 15:00'te", ms.toString(),
            LocalDateTime.of(2026, 3, 13, 15, 0).atZone(dilim).toInstant().toEpochMilli().toString())
        depo.tabloYaz(MesajPlanDefteri.FISLER, mapOf("a" to ortak.joinToString("\t")))
        val eski = d.fisler(ms).single()
        assertEquals(emptySet<Gerekce>(), eski.gerekceler)
        assertFalse(eski.bildirim)
        assertEquals("Kurgu Arkadaş ile kahve", eski.baslik)
        depo.tabloYaz(MesajPlanDefteri.FISLER, mapOf("a" to (ortak + "BILDIRIM,SONRAKI_SURUMUN_KODU").joinToString("\t")))
        assertEquals(setOf(Gerekce.BILDIRIM), d.fisler(ms).single().gerekceler)
    }

    /** Başka üyeler aynı olayı yineler: tek fiş; daha belirli yineleme (sabah) iki seçenekli fişin yerine geçer. */
    @Test
    fun yinelemeTekFis() {
        yaz("yarın 10'da toplantı var")
        yaz("yarın 10'da toplantı var") // aynı söz, başka üye
        assertEquals(listOf(listOf(an(13, 10), an(13, 22))), secenekler())
        yaz("arkadaşlar yarın sabah 10'da toplantı var")
        assertEquals(listOf(listOf(an(13, 10))), secenekler())
        yaz("yarın 10'da toplantı var") // daha belirsiz yineleme belirliyi ezmez
        yaz("Hatırlatma: yarın 10:00'da toplantı var")
        assertEquals(listOf(listOf(an(13, 10))), secenekler())
    }

    /** Saat farklı: düzeltme, sonra yazılan kalır; geç ulaşan eski ileti yenisini ezmez. Başka olay ayrı fiştir. */
    @Test
    fun duzeltmeSonrakiKalir() {
        yaz("yarın 14:00'te toplantı var")
        yaz("yarın 15:00'te toplantı var")
        assertEquals(listOf(listOf(an(13, 15))), secenekler())
        yaz("yarın 16:30'da toplantı var", iletiAni = simdi.minusSeconds(3600))
        assertEquals(listOf(listOf(an(13, 15))), secenekler())
        yaz("yarın 17:00'de sunum var")
        assertEquals(listOf(listOf(an(13, 15)), listOf(an(13, 17))), secenekler())
    }

    /** Grup başına en çok iki bekleyen bildirim fişi; fazlasında en yakın planlar kalır. Birebirde sınır yok. */
    @Test
    fun grupBasinaUstSinir() {
        yaz("yarın 14:00'te toplantı var")
        yaz("cumartesi 10:00'da prova var")
        yaz("pazartesi 09:00'da sınav var")
        assertEquals(listOf(Etkinlik.TOPLANTI, Etkinlik.PROVA), d.fisler(ms).map { it.etkinlik })
        yaz("yarın 16:00'da sunum var")
        assertEquals(listOf(Etkinlik.TOPLANTI, Etkinlik.SUNUM), d.fisler(ms).map { it.etkinlik })
        // Grubun ortak plan fişi (bildirim değil) sınıra girmez.
        yaz("cumartesi 20:00'de yemek yiyelim mi")
        assertEquals(3, d.fisler(ms).size)

        val ikinci = Konusma("k_grup2", "Kurgu Kulüp", grup = true)
        yaz("yarın 18:00'de antrenman var", ikinci)
        assertEquals(4, d.fisler(ms).size)

        for (m in listOf("yarın sabah 8'de nöbetin var", "cumartesi 10:00'da sınavın var", "pazartesi 09:00'da kursun var")) {
            yaz(m, birebir)
        }
        assertEquals(3, d.fisler(ms).count { it.konusmaKimligi == birebir.kimlik })
    }
}
