package dev.eren.ajanda.ekran.sahne.kulis.halka

import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaOrnekleri.d
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Açı/dakika dönüşümü, dokunma bölgeleri, dilim kuralları, yaz saati günü ve günün türetilen yerleri. */
class HalkaHesapTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    @Test
    fun aciVeDakika() {
        assertEquals(0f, HalkaHesap.aci(0.0, 1440), 0f)
        assertEquals(90f, HalkaHesap.aci(360.0, 1440), 1e-4f)
        assertEquals(180f, HalkaHesap.aci(720.0, 1440), 1e-4f)
        assertEquals(270f, HalkaHesap.aci(1080.0, 1440), 1e-4f)
        // Geri dönüşüm; eksi ve 360 üstü açı sarılır.
        for (dk in listOf(0, 1, 59, 600, 872, 1439)) assertEquals(dk.toDouble(), HalkaHesap.dakika(HalkaHesap.aci(dk.toDouble(), 1440), 1440), 1e-3)
        assertEquals(1380.0, HalkaHesap.dakika(-15f, 1440), 1e-3)
        assertEquals(60.0, HalkaHesap.dakika(375f, 1440), 1e-3)
        // 23 saatlik günde 360° = 1380 dk.
        assertEquals(690.0, HalkaHesap.dakika(180f, 1380), 1e-3)
    }

    @Test
    fun noktaAcisiSaatYonundeVeTepeden() {
        assertEquals(0f, HalkaHesap.noktaAcisi(0f, -10f), 1e-3f)
        assertEquals(90f, HalkaHesap.noktaAcisi(10f, 0f), 1e-3f)
        assertEquals(180f, HalkaHesap.noktaAcisi(0f, 10f), 1e-3f)
        assertEquals(270f, HalkaHesap.noktaAcisi(-10f, 0f), 1e-3f)
        assertEquals(45f, HalkaHesap.noktaAcisi(5f, -5f), 1e-3f)
    }

    @Test
    fun dokunmaBolgeleri() {
        assertEquals(HalkaHesap.Bolge.MERKEZ, HalkaHesap.bolge(40f))
        assertEquals(HalkaHesap.Bolge.MERKEZ, HalkaHesap.bolge(87.9f))
        assertEquals(HalkaHesap.Bolge.HALKA, HalkaHesap.bolge(88f))
        assertEquals(HalkaHesap.Bolge.HALKA, HalkaHesap.bolge(170f))
        assertEquals(HalkaHesap.Bolge.DIS, HalkaHesap.bolge(171f))
    }

    @Test
    fun dilimKurallari() {
        val g = HalkaGrubu.SOSYAL
        val y = HalkaHesap.sadelestir(
            listOf(
                HalkaDilimi(100.0, 100.4, g, "a"), // 24 sn: atılır
                HalkaDilimi(200.0, 210.0, g, "a"),
                HalkaDilimi(212.5, 220.0, g, "b"), // 2.5 dk ara, aynı grup: birleşir
                HalkaDilimi(223.0, 230.0, g, "c"), // tam 3 dk ara: birleşmez
                HalkaDilimi(230.5, 240.0, HalkaGrubu.IZLE, "d"), // başka grup: birleşmez
            ),
        )
        assertEquals(3, y.size)
        assertEquals(200.0, y[0].basDk, 0.0)
        assertEquals(220.0, y[0].bitDk, 0.0)
        assertEquals(setOf("a", "b"), y[0].paketler)
        assertEquals(223.0, y[1].basDk, 0.0)
        assertEquals(HalkaGrubu.IZLE, y[2].grup)
    }

    @Test
    fun komsuYaylarArasindaBoslukVeEnKucukDilim() {
        val bosluk = 1f
        val yaylar = listOf(
            EkranYayi(0.0, 120.0, HalkaGrubu.SOSYAL, emptySet()),
            EkranYayi(120.0, 240.0, HalkaGrubu.OKU, emptySet()), // bitişik: arada boşluk açılır
            EkranYayi(600.0, 601.0, HalkaGrubu.IZLE, emptySet()), // 1 dk = 0.25°: 0.8°'ye büyür
        )
        val c = HalkaHesap.cizimAcilari(yaylar, 1440, bosluk)
        assertEquals(bosluk, c[1].bas - c[0].bit, 1e-4f)
        assertEquals(30f - bosluk / 2f, c[0].bit, 1e-4f)
        assertEquals(HalkaHesap.EN_KUCUK_DILIM_DERECE, c[2].bit - c[2].bas, 1e-4f)
        assertEquals(150.125f, (c[2].bas + c[2].bit) / 2f, 1e-3f)
    }

    @Test
    fun gecilenSinirlar() {
        assertEquals(HalkaHesap.Sinir.YOK, HalkaHesap.gecilenSinir(16, 29))
        assertEquals(HalkaHesap.Sinir.CEYREK, HalkaHesap.gecilenSinir(14, 15))
        assertEquals(HalkaHesap.Sinir.CEYREK, HalkaHesap.gecilenSinir(15, 14))
        assertEquals(HalkaHesap.Sinir.SAAT, HalkaHesap.gecilenSinir(59, 61))
        assertEquals(HalkaHesap.Sinir.SAAT, HalkaHesap.gecilenSinir(130, 100))
        assertEquals(HalkaHesap.Sinir.YOK, HalkaHesap.gecilenSinir(40, 40))
    }

    @Test
    fun gokAnlari() {
        assertEquals(GokAni.GECE, HalkaHesap.gokAni(4))
        assertEquals(GokAni.SABAH, HalkaHesap.gokAni(5))
        assertEquals(GokAni.OGLE, HalkaHesap.gokAni(11))
        assertEquals(GokAni.AKSAM, HalkaHesap.gokAni(16))
        assertEquals(GokAni.GECE, HalkaHesap.gokAni(22))
    }

    @Test
    fun geceYarisiniAsanUykuKirpilir() {
        val (bas, bit) = HalkaHesap.kirpikAci(-80.0, 470.0, 1440)!!
        assertEquals(0f, bas, 0f)
        assertEquals(117.5f, bit, 1e-3f)
        val (b2, s2) = HalkaHesap.kirpikAci(1410.0, 1855.0, 1440)!!
        assertEquals(352.5f, b2, 1e-3f)
        assertEquals(360f, s2, 0f)
        assertNull(HalkaHesap.kirpikAci(-200.0, -10.0, 1440))
    }

    @Test
    fun yazSaatiGunleri() {
        val ilkbahar = HalkaGunu(LocalDate.of(2026, 3, 29), berlin)
        assertEquals(1380, ilkbahar.uzunlukDk)
        // 02:00 → 03:00 atlanır: 150. dakika duvar saatinde 03:30.
        assertEquals(LocalTime.of(3, 30), ilkbahar.saat(150))
        assertEquals(LocalTime.of(1, 59), ilkbahar.saat(119))
        assertEquals(120, ilkbahar.dakika(LocalTime.of(3, 0)))
        // Saat etiketleri: 06 ve 12 bir saat önce gelir.
        assertEquals(listOf(0, 300, 660, 1020), HalkaMetni.etiketDakikalari(ilkbahar).map { it.second })

        val sonbahar = HalkaGunu(LocalDate.of(2026, 10, 25), berlin)
        assertEquals(1500, sonbahar.uzunlukDk)
        assertEquals(LocalTime.of(2, 30), sonbahar.saat(150))
        assertEquals(LocalTime.of(2, 30), sonbahar.saat(210))
        assertEquals(1499, sonbahar.ustDk)
    }

    @Test
    fun bugunVeGecmisGununDinlenmeYeri() {
        val bugun = HalkaOrnekleri.bugun("14:32")
        assertTrue(bugun.bugun)
        assertEquals(872, bugun.ustDk)
        assertEquals(872, bugun.dinlenmeDk)
        val dolu = HalkaOrnekleri.dolu()
        assertEquals(1439, dolu.ustDk)
        // Geçmiş günde tutamak 23:59'da değil, son veri noktasında (gece yarısını aşan uyku güne kırpılır: 23:59).
        assertEquals(1439, dolu.dinlenmeDk)
        val uykusuz = dolu.copy(uykular = emptyList(), adimlar = emptyList())
        assertEquals(d("23:10").toInt(), uykusuz.dinlenmeDk)
        assertEquals(1439, HalkaGunu(HalkaOrnekleri.GUN, HalkaOrnekleri.TR).dinlenmeDk)
    }

    @Test
    fun yakindakiIsVeAdimOranlari() {
        val g = HalkaOrnekleri.dolu()
        assertEquals("Su faturası", HalkaHesap.yakindakiIs(g.isler, d("09:22"))?.baslik)
        assertNull(HalkaHesap.yakindakiIs(g.isler, d("09:23")))
        // Biri 11:05, öbürü 11:12: 11:07'de en yakını.
        assertEquals("Bitki sulama", HalkaHesap.yakindakiIs(g.isler, d("11:07"))?.baslik)
        val o = HalkaHesap.adimOranlari(g.adimlar)
        assertEquals(1f, o[18], 0f)
        assertEquals(0f, o[0], 0f)
        assertEquals(1800f / 4210f, o[17], 1e-5f)
    }

    /** Bantta başlayan dokunuşun ilk hareketi: belirgin dikey sayfanın, yatay (ve tam çapraz) halkanın. */
    @Test
    fun ilkHareketDikeySayfaninYatayHalkanin() {
        assertEquals(HalkaHesap.IlkHareket.SAYFA, HalkaHesap.ilkHareket(2f, -20f))
        assertEquals(HalkaHesap.IlkHareket.SAYFA, HalkaHesap.ilkHareket(-9f, 12f))
        assertEquals(HalkaHesap.IlkHareket.HALKA, HalkaHesap.ilkHareket(20f, 3f))
        assertEquals(HalkaHesap.IlkHareket.HALKA, HalkaHesap.ilkHareket(-15f, -15f))
    }

    /** Tutamağın yakını yay boyunca ölçülür; gece yarısı sınırı sarılır. */
    @Test
    fun tutamagaYakinDokunus() {
        // 114 dp yarıçapta 30 dp yay ≈ 15°.
        assertTrue(HalkaHesap.tutamakta(100f, 110f, 114f))
        assertFalse(HalkaHesap.tutamakta(100f, 130f, 114f))
        assertTrue(HalkaHesap.tutamakta(2f, 358f, 114f))
        assertFalse(HalkaHesap.tutamakta(180f, 0f, 114f))
    }
}
