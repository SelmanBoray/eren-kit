package dev.eren.ajanda.ezber.plan

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTakipcisiTest {
    private val ist = ZoneId.of("Europe/Istanbul")
    private val t0: Instant = LocalDateTime.of(2026, 12, 3, 14, 0).atZone(ist).toInstant()
    private val deniz = Konusma("k1", "Deniz", grup = false)
    private val ekip = Konusma("g1", "Halı Saha Ekibi", grup = true)
    private val yarin15 = LocalDateTime.of(2026, 12, 4, 15, 0)

    private fun ileti(metin: String, dk: Long, kim: GonderenTuru) = Ileti(metin, t0.plusSeconds(dk * 60), kim)

    @Test
    fun yolA() {
        val b = PlanTakipcisi().isle(deniz, ileti("tamam yarın 3'te kahvede görüşürüz", 0, GonderenTuru.KARSI)).single()
        assertEquals(PlanSinifi.KESIN, b.sinif)
        assertEquals(OnayYolu.A, b.yol)
        assertEquals(listOf(yarin15), b.secenekler)
        assertEquals("Deniz ile kahve", b.baslik)
        assertEquals(Etkinlik.KAHVE, b.etkinlik)
        assertEquals("yarın 3'te", b.ifade)
        assertEquals("k1|${yarin15.atZone(ist).toEpochSecond()}", b.tekilAnahtari)
    }

    @Test
    fun yolBVeC() {
        val tB = PlanTakipcisi()
        assertEquals(PlanSinifi.FIS, tB.isle(deniz, ileti("yarın 3te kahve içelim mi?", 0, GonderenTuru.BEN)).single().sinif)
        val b = tB.isle(deniz, ileti("olur", 30, GonderenTuru.KARSI)).single()
        assertEquals(PlanSinifi.KESIN, b.sinif)
        assertEquals(OnayYolu.B, b.yol)
        assertEquals(yarin15, b.secenekler.single())
        assertEquals(t0, b.teklifAni)
        assertEquals("yarın 3te", b.ifade)

        val tC = PlanTakipcisi()
        tC.isle(deniz, ileti("yarın 3te kahve içelim mi?", 0, GonderenTuru.KARSI))
        val c = tC.isle(deniz, ileti("👍", 5, GonderenTuru.BEN)).single()
        assertEquals(OnayYolu.C, c.yol)
        assertEquals("Deniz ile kahve", c.baslik)
    }

    @Test
    fun ayniTarafBilinmeyenGecVeGrupKesinlesmez() {
        fun dene(konusma: Konusma, teklifEden: GonderenTuru, onaylayan: GonderenTuru, dk: Long): List<PlanBulgusu> {
            val t = PlanTakipcisi()
            t.isle(konusma, ileti("yarın 3te kahve?", 0, teklifEden))
            return t.isle(konusma, ileti("tamam", dk, onaylayan))
        }
        assertTrue(dene(deniz, GonderenTuru.KARSI, GonderenTuru.KARSI, 5).isEmpty())
        assertTrue(dene(deniz, GonderenTuru.BILINMIYOR, GonderenTuru.KARSI, 5).isEmpty())
        assertTrue(dene(deniz, GonderenTuru.BEN, GonderenTuru.KARSI, 13 * 60).isEmpty())
        assertTrue(dene(ekip, GonderenTuru.KARSI, GonderenTuru.BEN, 5).isEmpty())
        assertEquals(PlanSinifi.KESIN, dene(deniz, GonderenTuru.BEN, GonderenTuru.KARSI, 11 * 60).single().sinif)
        // Grup açıkça izin verirse kesinleşebilir (§11 soru 6).
        val t = PlanTakipcisi(grupKesinOlabilir = true)
        t.isle(ekip, ileti("yarın 3te halı saha?", 0, GonderenTuru.KARSI))
        val g = t.isle(ekip, ileti("tamam", 5, GonderenTuru.BEN)).single()
        assertEquals(OnayYolu.C, g.yol)
        assertEquals("Halı Saha Ekibi: halı saha", g.baslik)
    }

    @Test
    fun grupTekIletideFis() {
        val b = PlanTakipcisi().isle(ekip, ileti("tamam yarın 3te halı sahada görüşürüz", 0, GonderenTuru.KARSI)).single()
        assertEquals(PlanSinifi.FIS, b.sinif)
        assertTrue(Gerekce.GRUP in b.gerekceler)
    }

    @Test
    fun yeniZamanliOnayKarsiTekliftir() {
        val t = PlanTakipcisi()
        t.isle(deniz, ileti("yarın 3te kahve?", 0, GonderenTuru.KARSI))
        val b = t.isle(deniz, ileti("tamam ama 4te olur mu", 2, GonderenTuru.BEN))
        assertTrue(b.none { it.sinif == PlanSinifi.KESIN })
        // Aynı zamanı yineleyen onay kesinleştirir.
        val t2 = PlanTakipcisi()
        t2.isle(deniz, ileti("yarın 3te kahve?", 0, GonderenTuru.KARSI))
        assertEquals(yarin15, t2.isle(deniz, ileti("tamam 3te görüşürüz", 2, GonderenTuru.BEN)).single().secenekler.single())
    }

    @Test
    fun belirsizTeklifOnaylansaDaFisKalir() {
        val t = PlanTakipcisi()
        assertEquals(2, t.isle(deniz, ileti("cumartesi 8de yemek?", 0, GonderenTuru.KARSI)).single().secenekler.size)
        assertTrue(t.isle(deniz, ileti("olur", 3, GonderenTuru.BEN)).isEmpty())
        val t2 = PlanTakipcisi()
        t2.isle(deniz, ileti("yarın 3te müsait misin", 0, GonderenTuru.KARSI))
        assertTrue(t2.isle(deniz, ileti("evet", 3, GonderenTuru.BEN)).isEmpty())
    }

    @Test
    fun iptalVeKaymaIsaretleri() {
        val t = PlanTakipcisi()
        assertEquals(PlanSinifi.KESIN, t.isle(deniz, ileti("tamam yarın 3te görüşürüz", 0, GonderenTuru.KARSI)).single().sinif)
        // Aynı plan yinelenince ikinci kez önerilmez.
        assertTrue(t.isle(deniz, ileti("tamam yarın 3te görüşürüz", 5, GonderenTuru.KARSI)).isEmpty())
        val kayma = t.isle(deniz, ileti("tamam yarın 4te görüşürüz", 10, GonderenTuru.KARSI))
        assertEquals(setOf(PlanSinifi.KAYMA_ISARETI, PlanSinifi.KESIN), kayma.map { it.sinif }.toSet())
        val iptal = t.isle(deniz, ileti("kusura bakma yarın gelemiyorum", 20, GonderenTuru.KARSI))
        assertTrue(iptal.isNotEmpty() && iptal.all { it.sinif == PlanSinifi.IPTAL_ISARETI })

        val t2 = PlanTakipcisi()
        t2.isle(deniz, ileti("yarın 3te kahve?", 0, GonderenTuru.KARSI))
        assertEquals(PlanSinifi.IPTAL_ISARETI, t2.isle(deniz, ileti("olmaz", 3, GonderenTuru.BEN)).single().sinif)
        assertTrue(t2.isle(deniz, ileti("tamam", 4, GonderenTuru.BEN)).isEmpty())
    }

    @Test
    fun bekleyenTeklifSaklanirGeriYuklenirVeSuresiDolar() {
        val saat = Clock.fixed(t0.plusSeconds(60), ist)
        val t = PlanTakipcisi(saat = saat)
        t.isle(deniz, ileti("yarın 3te kahve içelim mi?", 0, GonderenTuru.KARSI))
        val kayit = t.bekleyenTeklifler()
        assertEquals(1, kayit.size)
        assertEquals(listOf(yarin15), kayit.single().secenekler)
        assertFalse(kayit.single().kesinlesemez)
        // Saklanan yapı metin taşımaz: yalnız zaman ifadesi.
        assertEquals("yarın 3te", kayit.single().ifade)
        val yeni = PlanTakipcisi(baslangic = kayit)
        assertEquals(OnayYolu.C, yeni.isle(deniz, ileti("olur", 60, GonderenTuru.BEN)).single().yol)
        assertTrue(t.bekleyenTeklifler(t0.plus(Duration.ofHours(25))).isEmpty())
        // Teklifin anı geçince de düşer.
        assertTrue(t.bekleyenTeklifler(yarin15.atZone(ist).toInstant()).isEmpty())
    }

    @Test
    fun ifadeKirkKarakteriAsmazVeBaskaSozcukTasimaz() {
        val b = PlanTakipcisi().isle(deniz,
            ileti("tamam yarın, yani şu bizim konuştuğumuz uzun mesele için, akşam 8de oradayım", 0, GonderenTuru.KARSI))
        val ifade = b.single().ifade
        assertTrue(ifade.length <= PlanTaniyici.IFADE_SINIRI)
        assertFalse(ifade.contains("mesele"))
        assertEquals("yarın 8de", ifade)
    }

    @Test
    fun gunFisiVeSonGecerlilik() {
        val b = PlanTakipcisi().isle(deniz, ileti("tamam yarın akşam görüşürüz", 0, GonderenTuru.KARSI)).single()
        assertEquals(PlanSinifi.GUN_FISI, b.sinif)
        assertEquals(GunBolumu.AKSAM, b.gunBolumu)
        assertEquals(yarin15.toLocalDate(), b.gun)
        assertNull(b.an)
        assertEquals(yarin15.toLocalDate().plusDays(1).atStartOfDay(ist).toInstant(), b.sonGecerlilik)
    }

    @Test
    fun parmakIzi() {
        val tuz1 = ByteArray(32) { it.toByte() }
        val tuz2 = ByteArray(32) { (it + 1).toByte() }
        val a = IletiParmakIzi.hesapla(tuz1, "k1", GonderenTuru.KARSI, t0, "tamam yarın 3te")
        assertEquals(a, IletiParmakIzi.hesapla(tuz1, "k1", GonderenTuru.KARSI, t0, "tamam yarın 3te"))
        assertNotEquals(a, IletiParmakIzi.hesapla(tuz2, "k1", GonderenTuru.KARSI, t0, "tamam yarın 3te"))
        assertNotEquals(a, IletiParmakIzi.hesapla(tuz1, "k1", GonderenTuru.KARSI, t0, "tamam yarın 4te"))
        assertEquals(64, a.length)
        assertFalse(a.contains("tamam"))
    }

    @Test
    fun hazirlikUzunluguKorurVeKatlar() {
        val ham = "İYİ akşamlar 👍 YARIN ÇARŞAMBA’ya"
        val h = Hazirlik.hazirla(ham)
        assertEquals(ham.length, h.duz.length)
        assertTrue(h.duz.startsWith("iyi aksamlar"))
        assertTrue(h.duz.contains("yarin carsamba'ya"))
        assertTrue(Simge.BEGENI in h.simgeler)
        assertTrue(Hazirlik.hazirla("tamamm yarinn").duz.startsWith("tamam  yarin"))
    }
}
