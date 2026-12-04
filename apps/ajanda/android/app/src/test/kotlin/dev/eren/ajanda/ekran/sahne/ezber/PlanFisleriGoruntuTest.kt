package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ezber.plan.Etkinlik
import dev.eren.ajanda.ezber.plan.GunBolumu
import dev.eren.ajanda.gozlem.PlanFisi
import dev.eren.ajanda.gozlem.PlanOlcumu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Plan fişlerinin görüntüleri (EZBER.md §8.3, §8.9): kesin fiş, saati seçilecek fiş, "aynı ad başka saatte" notu ve ölçüm
 * satırı bir arada (açık, koyu, yazı ölçeği 2, 320 dp); yalnız ölçüm satırı; fiş de ölçüm de yokken bölüm hiç yok
 * (sayfanın kendisi çekilir). Konuşmalar ve uygulama adı uydurmadır; saat Perşembe 12 Mart 2026.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ezber.PlanFisleriGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PlanFisleriGoruntuTest.ORTA)
class PlanFisleriGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val dilim = ZoneId.of("Europe/Istanbul")
    private val iletiMs = LocalDateTime.of(2026, 3, 12, 14, 5).atZone(dilim).toInstant().toEpochMilli()
    private val sonMs = LocalDateTime.of(2026, 3, 16, 0, 0).atZone(dilim).toInstant().toEpochMilli()

    private fun fis(id: String, kesin: Boolean, ad: String, secenekler: List<LocalDateTime>, baslik: String, ifade: String, cakisan: LocalTime? = null) = PlanFisi(
        id = id, kesin = kesin, konusmaKimligi = "k_$id", konusmaAdi = ad, paket = "com.ornek.mesaj", grup = false,
        secenekler = secenekler, gun = secenekler.first().toLocalDate(), gunBolumu = null, dilim = dilim,
        etkinlik = Etkinlik.KAHVE, baslik = baslik, ifade = ifade, iletiAniMs = iletiMs, sonMs = sonMs,
        cakisanSaat = cakisan, uygulama = "Örnek Mesaj",
    )

    private val kesinFis = fis("a", true, "Kurgu Arkadaş", listOf(LocalDateTime.of(2026, 3, 13, 15, 0)), "Kurgu Arkadaş ile kahve", "yarın 15:00'te")
    private val saatliFis = fis(
        "b", false, "Örnek Komşu",
        listOf(LocalDateTime.of(2026, 3, 14, 8, 0), LocalDateTime.of(2026, 3, 14, 20, 0)),
        "Örnek Komşu ile buluşma", "cumartesi 8'de",
    )
    private val cakisanFis = fis(
        "c", false, "Deneme Ablası", listOf(LocalDateTime.of(2026, 3, 15, 19, 30)), "Deneme Ablası ile yemek", "pazar 19:30'da",
        cakisan = LocalTime.of(13, 0),
    )
    private val ucu = listOf(kesinFis, saatliFis, cakisanFis)
    private val olcum = PlanOlcumu(20, 12)

    private fun ciz(fisler: List<PlanFisi>, olcum: PlanOlcumu, koyu: Boolean = false, secimler: Map<String, LocalDateTime> = emptyMap()) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        PlanFisleriCizimi(fisler, olcum, secimler, hepsi = false, {}, { _, _ -> }, {}, {})
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/ezber/$ad.png")

    @Test
    fun ucFisVeOlcum() {
        ciz(ucu, olcum)
        kural.onNodeWithText(PlanFisMetni.BOLUM).assertExists()
        kural.onAllNodesWithTag(PLAN_FISI_ETIKETI).assertCountEquals(3)
        kural.onNodeWithText("Otomatik ekleme ölçülüyor: 20 plandan 12'si.").assertExists()
        kural.onNodeWithText("Ajandanda o gün 13:00 için bir Deneme Ablası kaydı var.").assertExists()
        kural.onNodeWithText("Örnek Mesaj · Kurgu Arkadaş · 14:05").assertExists()
        kural.onNodeWithText(PlanFisMetni.SAAT_SEC).assertExists()
        kural.onNodeWithContentDescription("Öneri, bildirimden: Kurgu Arkadaş ile kahve, Cum 13 Mar · 15:00.").assertExists()
        // Saat seçilmeden "Ekle" etkisiz (§8.3): ikinci fişin "Ekle"si.
        kural.onAllNodesWithText(PlanFisMetni.EKLE)[1].assertIsNotEnabled()
        yakala("ezber_fisler")
    }

    @Config(qualifiers = ORTA_KOYU)
    @Test
    fun ucFisVeOlcumKoyu() {
        ciz(ucu, olcum, koyu = true)
        yakala("ezber_fisler_koyu")
    }

    @Config(fontScale = 2f)
    @Test
    fun buyukYazi() {
        ciz(listOf(kesinFis, saatliFis), PlanOlcumu(0, 0))
        yakala("ezber_fisler_buyuk_yazi")
    }

    @Config(qualifiers = DAR)
    @Test
    fun dar320() {
        ciz(listOf(saatliFis), PlanOlcumu(0, 0), secimler = mapOf(saatliFis.id to saatliFis.secenekler[1]))
        yakala("ezber_fisler_dar_320")
    }

    /** Fiş kalmadı, ölçüm sürüyor: başlıksız tek satır. */
    @Test
    fun yalnizOlcum() {
        ciz(emptyList(), olcum)
        kural.onAllNodesWithText(PlanFisMetni.BOLUM).assertCountEquals(0)
        kural.onNodeWithText("Otomatik ekleme ölçülüyor: 20 plandan 12'si.").assertExists()
        yakala("ezber_fisler_yalniz_olcum")
    }

    @Config(qualifiers = ORTA_KOYU)
    @Test
    fun yalnizOlcumKoyu() {
        ciz(emptyList(), olcum, koyu = true)
        yakala("ezber_fisler_yalniz_olcum_koyu")
    }

    /** Fiş de ölçüm de yok: bölüm yok, sayfa yuvayı almaz (boş bölümün yeri de çizilmez). */
    @Test
    fun bosken() {
        assertFalse(planFisleriGorunur(emptyList(), PlanOlcumu(0, 0)))
        assertNull(PlanFisMetni.olcum(PlanOlcumu(0, 0)))
        val (k, d) = EzberSayfaOrnekleri.bos()
        kural.setContent {
            SahneTema(hareket = SahneHareket.Azaltilmis) {
                val yuva = if (planFisleriGorunur(emptyList(), PlanOlcumu(0, 0))) {
                    EzberSayfaYuvalari(fisler = { PlanFisleriCizimi(emptyList(), PlanOlcumu(0, 0), emptyMap(), false, {}, { _, _ -> }, {}, {}) })
                } else {
                    EzberSayfaYuvalari()
                }
                EzberSayfasi(EzberSayfaHali.Hazir(d), k.simdi, onKapat = {}, kaynaklar = EzberSayfaOrnekleri.KAYNAKLI, yuvalar = yuva)
            }
        }
        kural.waitForIdle()
        kural.onAllNodesWithText(PlanFisMetni.BOLUM).assertCountEquals(0)
        kural.onAllNodesWithTag(PLAN_FISI_ETIKETI).assertCountEquals(0)
        yakala("ezber_fisler_bos")
    }

    @Test
    fun metinler() {
        assertEquals("Cum 13 Mar · 15:00", PlanFisMetni.zaman(kesinFis))
        assertEquals("Cmt 14 Mar", PlanFisMetni.zaman(saatliFis))
        val gunlu = kesinFis.copy(secenekler = emptyList(), gun = LocalDate.of(2026, 3, 14), gunBolumu = GunBolumu.AKSAM)
        assertEquals("Cmt 14 Mar · akşam", PlanFisMetni.zaman(gunlu))
        assertNull(PlanFisMetni.cakisan(kesinFis))
        assertEquals("Kurgu Arkadaş · 14:05", PlanFisMetni.dayanak(kesinFis.copy(uygulama = null)))
    }

    companion object {
        const val ORTA = "w390dp-h1100dp-port-xhdpi"
        const val ORTA_KOYU = "w390dp-h1100dp-port-night-xhdpi"
        const val DAR = "w320dp-h900dp-port-xhdpi"
    }
}
