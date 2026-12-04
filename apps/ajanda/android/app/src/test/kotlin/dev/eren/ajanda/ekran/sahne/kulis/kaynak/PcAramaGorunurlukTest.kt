package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import android.view.WindowManager
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.AramaMotoru
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneOffset

/**
 * "Aramaları göster" açıkta kalmaz ve ekran dışına çıkmaz: açıkken pencere ekran görüntüsüne ve son uygulamalar
 * önizlemesine kapalıdır (`FLAG_SECURE`), uygulama arka plana geçince ve bölüm kalkınca liste kapanır, bayrak kalkar.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class PcAramaGorunurlukTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val SORGU = "kek tarifi kolay"
    private val gun = PcSiteGunu(SiteDurumu.ACIK, listOf(SiteSatiri("example.com", 3)), listOf(AramaSatiri(1_790_000_000_000L, AramaMotoru.GOOGLE, SORGU)))

    private fun guvenli(): Boolean = kural.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
    private fun sorguSayisi() = kural.onAllNodesWithText(SORGU)

    @Test
    fun aciklikEkranGoruntusuneKapaliVeArkaPlandaKapanir() {
        var goster by mutableStateOf(true)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                Column { if (goster) PcSiteleriIcerik(gun, bugun = true, dilim = ZoneOffset.UTC, anahtar = null) }
            }
        }
        kural.waitForIdle()
        assertFalse(guvenli())
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        sorguSayisi().assertCountEquals(1)
        assertTrue("açıkken ekran görüntüsü alınamaz", guvenli())
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        assertFalse(guvenli())

        // Arka plana geçip dönünce kapalıdır.
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        kural.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        kural.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        kural.waitForIdle()
        sorguSayisi().assertCountEquals(0)
        assertFalse(guvenli())

        // Açıkken bölüm kalkarsa bayrak da kalkar.
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        assertTrue(guvenli())
        goster = false
        kural.waitForIdle()
        assertFalse(guvenli())
    }
}
