package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.KANAL
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.SPOR
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.YATMA
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ezber.EzberKurgusu
import dev.eren.ajanda.ezber.EzberSesi
import dev.eren.ajanda.ezber.Isaret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Kart → katman → eylem yolu, gerçek motorla: kart katmanı açar, satır açılır ve eylemler (bağlantı ve ekran okuyucu
 * özel eylemi) motora ulaşır, "Yanlış"ın tostu geri alır, "Unut" onaysız silmez, geri ("Kulis'e dön") katmanı kapatır.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h1900dp-port-xhdpi")
class EzberKatmaniEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private lateinit var k: EzberKurgusu
    private var acik by mutableStateOf(false)

    private fun kur() {
        k = EzberSayfaOrnekleri.kurgu()
        val kapi = EzberSayfaOrnekleri.kapi(k)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                CompositionLocalProvider(LocalEzberKapisi provides kapi) {
                    Box(Modifier.fillMaxSize()) {
                        EzberKartCizimi(kapi.kartOzeti, k.bugun, onAc = { acik = true })
                        EzberKatmanCizimi(kapi, acik, onKapat = { acik = false }, kaynaklar = EzberSayfaOrnekleri.KAYNAKLI)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun madde(a: String) = k.motor.durum().let { d -> (d.maddeler + d.eskiler).firstOrNull { it.anahtar == a } }

    @Test
    fun kartKatmaniAcarGeriKapatir() {
        kur()
        kural.onNodeWithTag(EZBER_KARTI).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(EZBER_SAYFASI).assertIsDisplayed()
        kural.onNodeWithText(madde(SPOR)!!.cumle).assertIsDisplayed()
        kural.onNodeWithTag(EZBER_KATMANI_ETIKETI).let { n ->
            val kapat = n.fetchSemanticsNode().config.getOrNull(SemanticsActions.Dismiss)
            kapat!!.action!!.invoke()
        }
        kural.waitForIdle()
        assertFalse(acik)
        kural.onNodeWithTag(EZBER_SAYFASI).assertDoesNotExist()
    }

    @Test
    fun satirAcilirEylemlerMotoraUlasirYanlisGeriAlinir() {
        kur()
        acik = true
        kural.waitForIdle()
        val kanal = madde(KANAL)!!
        kural.onNodeWithText(kanal.cumle).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(eylemEtiketi(KANAL, EzberMetni.DOGRU)).performScrollTo().performClick()
        kural.waitForIdle()
        assertEquals(Isaret.DOGRU, madde(KANAL)!!.isaret)
        // Ekran okuyucu: durum "doğru dedin".
        val durum = kural.onNodeWithText(kanal.cumle).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        assertEquals(EzberMetni.DOGRU_DEDIN, durum)

        // Özel eylemle (satırı açmadan) "Yanlış"; tost ve "Geri al".
        val yatma = madde(YATMA)!!
        kural.onNodeWithText(yatma.cumle).performCustomAccessibilityActionWithLabel(EzberMetni.YANLIS)
        kural.waitForIdle()
        assertNull(madde(YATMA))
        kural.onNodeWithText(yatma.cumle).assertDoesNotExist()
        kural.onNodeWithText(EzberSesi.YANLIS_TOSTU).assertIsDisplayed()
        kural.onNodeWithText(EzberMetni.GERI_AL).performClick()
        kural.waitForIdle()
        assertEquals(Isaret.YOK, madde(YATMA)!!.isaret)
        kural.onNodeWithText(yatma.cumle).assertIsDisplayed()
    }

    @Test
    fun unutVeEzberiSilOnaysizSilmez() {
        kur()
        acik = true
        kural.waitForIdle()
        val spor = madde(SPOR)!!
        kural.onNodeWithText(spor.cumle).performCustomAccessibilityActionWithLabel(EzberMetni.UNUT)
        kural.waitForIdle()
        kural.onNode(hasText(k.motor.unutOnizle(SPOR).metin).and(hasAnyAncestor(isDialog()))).assertExists()
        kural.onNodeWithTag(VAZGEC_DUGMESI).performClick()
        kural.waitForIdle()
        assertTrue(madde(SPOR) != null)

        kural.onNodeWithText(spor.cumle).performCustomAccessibilityActionWithLabel(EzberMetni.UNUT)
        kural.waitForIdle()
        kural.onNodeWithTag(ONAY_DUGMESI).performClick()
        kural.waitForIdle()
        assertNull(madde(SPOR))
        kural.onNodeWithText(EzberSesi.unutuldu(0)).assertIsDisplayed()

        kural.onNodeWithTag(EZBERI_SIL_ETIKETI).performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNode(hasText(EzberMetni.SIL_KALANLAR).and(hasAnyAncestor(isDialog()))).assertExists()
        kural.onNodeWithTag(VAZGEC_DUGMESI).performClick()
        kural.waitForIdle()
        assertTrue(k.motor.durum().maddeler.isNotEmpty())
        kural.onNodeWithTag(EZBERI_SIL_ETIKETI).performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(ONAY_DUGMESI).performClick()
        kural.waitForIdle()
        assertTrue(k.motor.durum().maddeler.isEmpty())
        kural.onNodeWithText(EzberMetni.SILINDI).assertIsDisplayed()
    }
}
