package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import dev.eren.ajanda.ezber.plan.PlanTakipcisi
import dev.eren.ajanda.ezber.plan.PlanTaniyici
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Fişlerin saklanması, tekilleştirme (EZBER.md §4.5), karar, ölçüm sayacı ve silme. Uydurma konuşmalar. */
class MesajPlanDefteriTest {
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val simdi = Instant.parse("2026-03-12T15:00:00Z") // Perşembe 18:00
    private val ms = simdi.toEpochMilli()
    private val depo = BellekGozlemDeposu()
    private val d = MesajPlanDefteri(depo).also { it.ac(true) }
    private val k = Konusma("k_ornek1", "Kurgu Arkadaş", grup = false)

    @org.junit.After
    fun kapat() = d.ac(false)

    private fun oku(vararg iletiler: Pair<String, GonderenTuru>, konusma: Konusma = k): PlanOkumasi {
        val b = d.baglam(ms, dilim)
        val l = iletiler.mapIndexed { i, (m, g) -> b.takipci.isle(konusma, Ileti(m, simdi.plusSeconds(i * 60L), g)) }.flatten()
        d.kaydet(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms)
        return PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) })
    }

    @Test
    fun kesinPlanFisOlurVeYinelenmez() {
        val o = oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        val f = d.fisler(ms).single()
        assertTrue(f.kesin)
        assertEquals("Kurgu Arkadaş", f.konusmaAdi)
        assertEquals(LocalDate.of(2026, 3, 13), f.gun)
        // Aynı okuma (bildirim güncellendi) ikinci fiş doğurmaz.
        d.kaydet(d.baglam(ms, dilim), o, ms)
        assertEquals(1, d.fisler(ms).size)
    }

    /**
     * Saatsiz teklif ("yarın kahve içelim mi?") bağlam yeniden kurulsa da (süreç yeniden başladı) hatırlanır: ardından
     * bildirilen olay kesinleşmez. Saklanan satır yalnız konuşmayı, teklif edeni ve anı taşır; ileti metni yok.
     */
    @Test
    fun saatsizTeklifSaklanirArdindakiBildirimKesinlesmez() {
        oku("yarın kahve içelim mi?" to GonderenTuru.BEN)
        val satir = depo.tablo(MesajPlanDefteri.ADAYLAR).entries.single()
        assertTrue(satir.key.startsWith(MesajPlanDefteri.SAATSIZ_ON_EKI))
        assertFalse("metin saklanmaz", "kahve" in satir.value || "içelim" in satir.value)
        oku("yarın 9da iş var" to GonderenTuru.KARSI)
        val f = d.fisler(ms).single { it.bildirim }
        assertFalse(f.kesin)
        assertFalse(f.otomatikUygun)
        assertTrue(dev.eren.ajanda.ezber.plan.Gerekce.TEKLIFE_CEVAP in f.gerekceler)
    }

    @Test
    fun degilDenenYenidenDogmazGeriAlinincaSayacDuzelir() {
        val o = oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        val f = d.fisler(ms).single()
        d.karar(f.id, kabul = false, simdiMs = ms)
        d.kaydet(d.baglam(ms, dilim), o, ms)
        assertTrue(d.fisler(ms).isEmpty())
        d.degiliGeriAl(f)
        assertEquals(listOf(f.id), d.fisler(ms).map { it.id })
    }

    /** Dışlamak ayardır: bağlama geçer, o uygulamanın bekleyen fişi kalkar; geri almak listeden çıkarır, kapatmak ayarı silmez. */
    @Test
    fun dislananUygulamaBaglamaGecerFisiKalkar() {
        oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        assertEquals(1, d.fisler(ms).size)
        d.disla("com.ornek.mesaj", true)
        d.disla("com.ornek.baska", true)
        assertEquals(setOf("com.ornek.mesaj", "com.ornek.baska"), d.dislanan())
        assertEquals(setOf("com.ornek.mesaj", "com.ornek.baska"), d.baglam(ms, dilim).dislanan)
        assertTrue(d.fisler(ms).isEmpty())
        d.disla("com.ornek.mesaj", false)
        assertEquals(setOf("com.ornek.baska"), d.dislanan())
        d.ac(false)
        assertEquals(setOf("com.ornek.baska"), d.dislanan())
    }

    @Test
    fun eklemeSayaciIlerletirZamaniGecenDuser() {
        oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        val f = d.fisler(ms).single()
        assertEquals(f, d.karar(f.id, kabul = true, simdiMs = ms))
        oku("cumartesi 20:00'de sinema, tamam görüşürüz" to GonderenTuru.KARSI)
        assertEquals(1, d.fisler(ms).size)
        assertTrue(d.fisler(ms + 10 * 86_400_000L).isEmpty())
        assertTrue(depo.tablo(MesajPlanDefteri.FISLER).isEmpty())
    }

    @Test
    fun teklifFisOlurIptalKaldirir() {
        oku("yarın 15:00'te kahve içelim mi?" to GonderenTuru.KARSI)
        val f = d.fisler(ms).single()
        assertFalse(f.kesin)
        oku("kusura bakma gelemem, iptal" to GonderenTuru.KARSI)
        assertTrue(d.fisler(ms).isEmpty())
    }

    @Test
    fun ajandadakiKayitlaTekillesir() {
        oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        val gun = LocalDate.of(2026, 3, 13)
        fun is_(baslik: String, saat: LocalTime?, durum: IsDurumu = IsDurumu.ACIK) =
            AjandaIsi("x", null, baslik, IsTuru.entries.first(), durum, gun, saat)
        // ±90 dakika içinde adı taşıyan açık kayıt: fiş görünmez.
        assertTrue(d.fisler(ms) { listOf(is_("Kurgu Arkadaş ile kahve", LocalTime.of(16, 0))) }.isEmpty())
        // Etkinlik sözcüğü de yeter.
        assertTrue(d.fisler(ms) { listOf(is_("Kahve", LocalTime.of(14, 0))) }.isEmpty())
        // Aynı ad, saat uzak: fiş durur, kayıttaki saat söylenir.
        assertEquals(LocalTime.of(19, 0), d.fisler(ms) { listOf(is_("Kurgu Arkadaş", LocalTime.of(19, 0))) }.single().cakisanSaat)
        // Aynı başlık ve an bitmiş kayıtta: yeniden önerilmez.
        val f = d.fisler(ms).single()
        assertTrue(d.fisler(ms) { listOf(is_(f.baslik, LocalTime.of(15, 0), IsDurumu.TAMAM)) }.isEmpty())
        // Ajanda okunamadı: fiş olduğu gibi.
        assertEquals(1, d.fisler(ms) { null }.size)
    }

    @Test
    fun kapatmakHepsiniSilerGecmisSilinceAyarKalir() {
        oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        assertTrue(MesajKapisi.acikMi())
        assertTrue(depo.tablo(MesajPlanDefteri.IZLER).isEmpty()) // izleri okuyucu yazar; burada takipçi doğrudan sürüldü
        d.ac(false)
        assertFalse(MesajKapisi.acikMi())
        for (t in MesajPlanDefteri.VERI_TABLOLARI) assertTrue(t, depo.tablo(t).isEmpty())
        // Kapalıyken yazım yok.
        assertEquals(0, d.kaydet(d.baglam(ms, dilim), oku(), ms))

        d.ac(true)
        oku("tamam yarın 15:00'te kahve, görüşürüz" to GonderenTuru.KARSI)
        assertTrue(depo.tablo(MesajPlanDefteri.FISLER).isNotEmpty())
        depo.sil(Kaynak.BILDIRIM)
        for (t in MesajPlanDefteri.VERI_TABLOLARI) assertTrue(t, depo.tablo(t).isEmpty())
        assertTrue("anahtar ayardır, geçmişle silinmez", d.acikMi())
        d.ac(false)
    }

    @Test
    fun takipciDurumuYenidenYuklenir() {
        // Teklif bekliyor; süreç ölür, bağlam tablodan kurulur, onay kesinleştirir.
        oku("yarın 15:00'te kahve içelim mi?" to GonderenTuru.KARSI)
        val b = d.baglam(ms, dilim)
        assertNull(b.takipci.bekleyenTeklifler(simdi).firstOrNull { it.konusmaKimligi != k.kimlik })
        assertEquals(1, b.takipci.bekleyenTeklifler(simdi).size)
        val l = b.takipci.isle(k, Ileti("tamam", simdi.plusSeconds(600), GonderenTuru.BEN))
        d.kaydet(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms)
        assertTrue(d.fisler(ms).single().kesin)
        d.ac(false)
    }

    @Test
    fun ifadeYalnizZamanParcalariniTasir() {
        val t = PlanTakipcisi(PlanTaniyici(dilim))
        val b = t.isle(k, Ileti("tamam yarın Kızılaydaki ZIRVELIMON evinde 15:00'te kahve görüşürüz", simdi, GonderenTuru.KARSI))
        val ifade = b.first().ifade
        assertFalse(ifade, ifade.contains("ZIRVELIMON") || ifade.contains("Kızılay"))
        assertTrue(ifade, ifade.startsWith("yarın") && ifade.contains("15:00"))
    }
}
