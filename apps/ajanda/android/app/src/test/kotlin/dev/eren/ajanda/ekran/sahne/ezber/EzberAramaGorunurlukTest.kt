package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import android.view.WindowManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ezber.MaddeTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Arama sözcüğü Ezber sayfasında bir bakışta okunmaz (EZBER.md §3.4; Kulis'in "Aramaları göster"iyle aynı düzen):
 * madde sözcüksüz çizilir, sözcük "Sözcüğü göster"le açılır; açıkken pencere ekran görüntüsüne kapalıdır
 * (`FLAG_SECURE`), uygulama arka plana geçince kapanır, bayrak kalkar. Satırın etiketi sözcüğü taşımaz; site maddesi
 * açık yazılır (Kulis'te de açık).
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = EzberSayfasiGoruntuTest.UZUN)
class EzberAramaGorunurlukTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun guvenli(): Boolean = kural.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    @Test
    fun sozcukIstenmedenOkunmazVeArkaPlandaKapanir() {
        val (k, d) = EzberSayfaOrnekleri.bilgisayarli()
        val m = d.maddeler.first { it.tur == MaddeTuru.ILGI_ARAMA && EzberSayfaOrnekleri.SOZCUK in it.cumle }
        val site = d.maddeler.first { it.tur == MaddeTuru.ILGI_SITE }
        kural.setContent { SahneTema(koyu = false) { EzberSayfasi(EzberSayfaHali.Hazir(d), k.simdi, onKapat = {}, kaynaklar = EzberSayfaOrnekleri.KAYNAKLI, onKaynaklar = {}) } }
        kural.waitForIdle()
        kural.onNodeWithText(site.cumle).assertExists()
        kural.onAllNodesWithText(EzberSayfaOrnekleri.SOZCUK, substring = true).assertCountEquals(0)
        kural.onNodeWithText(m.ortuluCumle!!).assertExists()
        kural.onAllNodesWithTag(maddeEtiketi(m.anahtar)).assertCountEquals(0)
        assertFalse(EzberSayfaOrnekleri.SOZCUK in m.satirKimligi)
        assertFalse(guvenli())

        kural.onNodeWithTag(sozcukEtiketi(m.satirKimligi)).performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNodeWithText(m.cumle).assertExists()
        assertTrue("açıkken ekran görüntüsü alınamaz", guvenli())

        // Arka plana geçip dönünce kapalıdır, bayrak kalkar.
        kural.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        kural.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        kural.waitForIdle()
        kural.onAllNodesWithText(EzberSayfaOrnekleri.SOZCUK, substring = true).assertCountEquals(0)
        assertFalse(guvenli())

        // Kendisi de kapanır.
        kural.onNodeWithTag(sozcukEtiketi(m.satirKimligi)).performScrollTo().performClick()
        kural.waitForIdle()
        assertTrue(guvenli())
        kural.onNodeWithText(EzberMetni.SOZCUGU_GIZLE).performClick()
        kural.waitForIdle()
        assertFalse(guvenli())
        assertEquals(0, kural.onAllNodesWithText(EzberSayfaOrnekleri.SOZCUK, substring = true).fetchSemanticsNodes().size)
    }
}
