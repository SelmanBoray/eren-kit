package dev.eren.ajanda.ekran.sahne.kulis.rekor

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri.dun
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bölümün davranışı: taze rekor ilk görüşte bir kez damgalanır (`Confirm`, §7.3, §8.6), bölüm yeniden açılınca
 * damgalanmaz, görünmezken beklenir, "hareketi azalt"ta titreşim kalır (§9), geçmiş günde damgalanmaz; hiç damga
 * yokken yükseklik sıfır; TalkBack okuması (§12); cihazdaki defter uygulama yeniden açılınca da hatırlar.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class RekorlarEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val tazeAnahtar = RekorHesap.anahtar(RekorOrnekleri.dununAdimi)

    private class Kayit {
        var titresim = 0
        val defter = BellekDamgaDefteri()
        var acik by mutableStateOf(true)
    }

    private fun kur(
        baglam: KulisYuvaBaglami = RekorOrnekleri.baglam(),
        hareket: SahneHareket = SahneHareket.Tam,
        ustBosluk: Int = 0,
    ): Kayit {
        val k = Kayit()
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(
                    LocalDamgaTitresimi provides DamgaTitresimi { k.titresim++ },
                    LocalDamgaDefteri provides k.defter,
                ) {
                    Column(Modifier.fillMaxSize().testTag(SAYFA).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(ustBosluk.dp))
                        Column(Modifier.testTag(KAP)) { if (k.acik) RekorlarBolumu(baglam) }
                    }
                }
            }
        }
        ilerle(16)
        return k
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.waitForIdle()
    }

    @Test
    fun tazeRekorIlkGoruste_birKezDamgalanir() {
        val k = kur()
        ilerle(ILK_GORUS_MS - 60)
        assertEquals("göz varmadan vurulmaz", 0, k.titresim)
        ilerle(60 + 200)
        assertEquals(1, k.titresim)
        assertTrue(k.defter.vurulduMu(tazeAnahtar))
        ilerle(2_000)
        assertEquals("tek vuruş", 1, k.titresim)
    }

    @Test
    fun bolumYenidenAcilinca_damgaDuragan() {
        val k = kur()
        ilerle(1_000)
        assertEquals(1, k.titresim)
        k.acik = false
        ilerle(100)
        k.acik = true
        ilerle(2_000)
        assertEquals("ikinci açılışta damga yeniden vurulmaz", 1, k.titresim)
    }

    @Test
    fun gorunmezkenBeklenir_gorununceVurulur() {
        val k = kur(ustBosluk = 2_000)
        ilerle(2_000)
        assertEquals("ekranın altındayken vurulmaz", 0, k.titresim)
        assertFalse(k.defter.vurulduMu(tazeAnahtar))
        val px = 1_900f * kural.density.density
        kural.onNodeWithTag(SAYFA).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(1_000)
        assertEquals(1, k.titresim)
    }

    @Test
    fun hareketiAzalt_titresimKalir() {
        val k = kur(hareket = SahneHareket.Azaltilmis)
        ilerle(ILK_GORUS_MS + 16)
        assertEquals(1, k.titresim)
        assertTrue(k.defter.vurulduMu(tazeAnahtar))
    }

    @Test
    fun gecmisGunde_damgaVurulmaz() {
        val k = kur(baglam = RekorOrnekleri.baglam(gun = dun))
        ilerle(2_000)
        assertEquals(0, k.titresim)
        assertFalse(k.defter.vurulduMu(tazeAnahtar))
        kural.onNodeWithContentDescription("Rekor: en çok adım, 14.210, 11 Mart.").assertExists()
    }

    @Test
    fun hicDamgaYoksa_bolumYok_yukseklikSifir() {
        kur(baglam = RekorOrnekleri.baglam(rekorlar = emptyList(), seriler = RekorOrnekleri.kisaSeriler()))
        kural.onNodeWithTag(REKORLAR_ETIKETI).assertDoesNotExist()
        kural.onNodeWithText(KulisMetin.REKORLAR_VE_SERILER).assertDoesNotExist()
        kural.onNodeWithTag(KAP).assertHeightIsEqualTo(0.dp)
    }

    @Test
    fun yalnizSeri_bolumCizilir() {
        kur(baglam = RekorOrnekleri.baglam(rekorlar = emptyList()))
        kural.onNodeWithTag(REKORLAR_ETIKETI).assertExists()
        kural.onNodeWithContentDescription("Seri: plan tuttu, 6 gün, sürüyor. En uzunu 11 gün.").assertExists()
    }

    @Test
    fun talkBack_baslikVeDamgaOkumalari() {
        kur()
        ilerle(1_000)
        kural.onNodeWithText(KulisMetin.REKORLAR_VE_SERILER).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        kural.onNodeWithContentDescription("Yeni rekor: en çok adım, 14.210, 11 Mart.").assertExists()
        kural.onNodeWithContentDescription("Seri: her gün bir iş, 14 gün, bugün de sürdü. En uzun serin bu.").assertExists()
        // Damganın içindeki yazılar ayrı düğüm değildir: tek düğüm, tek okuma.
        kural.onNodeWithText("REKOR").assertDoesNotExist()
        // Şerit yatay kaydırılır (TalkBack öteki damgalara kaydırarak ulaşır).
        kural.onNodeWithTag(SERIT_ETIKETI).assert(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy))
    }

    @Test
    fun cihazDefteri_yenidenAcilistaHatirlar() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val tercih = c.getSharedPreferences(TercihDamgaDefteri.DOSYA, Context.MODE_PRIVATE)
        TercihDamgaDefteri(tercih).isle(tazeAnahtar)
        val yeni = TercihDamgaDefteri(c.getSharedPreferences(TercihDamgaDefteri.DOSYA, Context.MODE_PRIVATE))
        assertTrue(yeni.vurulduMu(tazeAnahtar))
        assertFalse(yeni.vurulduMu("rekor|EN_COK_ADIM|2026-01-01|1"))
    }

    private companion object {
        const val SAYFA = "sayfa"
        const val KAP = "kap"
    }
}
