package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bilgisayar kaynağının denetleyici davranışı sahte kapıyla (KULIS-KAYNAKLAR.md §4.3, §7.7): açmak onaydan geçer
 * (başlık seçimiyle), vazgeçmek istek yollamaz, kapatmak hemen; ikinci anahtar; eşleşme yolu; çekme haberi satırı
 * tazeler; silme onayı bilgisayarı söyler; bilgisayarsız kapıda bölüm eskisi gibi.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class PcKaynakEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri
    private val p = PcOrnekleri

    private fun ciz(kapi: KaynakKapisi) {
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                    KulisinKaynaklari(o.hepsiAcik(), kapi, o.BUGUN, o.DILIM)
                }
            }
        }
        kural.waitForIdle()
    }

    private fun tikla(etiket: String) {
        kural.onNodeWithTag(etiket).performScrollTo().performClick()
        kural.waitForIdle()
    }

    private fun var_(etiket: String) = kural.onAllNodes(hasTestTag(etiket)).fetchSemanticsNodes().isNotEmpty()

    private fun durumu(s: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, s)

    @Test
    fun acmakOnaydanGecerVeBaslikSecimiGider() {
        val kapi = SahtePcKapisi(p.kapali)
        ciz(kapi)
        assertEquals(1, kapi.pcOkuma)
        tikla(kaynakDenetimiEtiketi(Kaynak.PC))
        assertTrue(var_(PC_ONAYI_ETIKETI))
        assertTrue(kapi.pcIstekleri.isEmpty())
        kural.onNodeWithText(PcMetni.ONAY_NE_TOPLANIR).assertIsDisplayed()
        // Başlıkları kapatıp açar.
        tikla(PC_ONAY_BASLIK_ETIKETI)
        tikla(PC_AC_ETIKETI)
        assertEquals(listOf(true to false), kapi.pcIstekleri)
        assertTrue(!var_(PC_ONAYI_ETIKETI))
        assertEquals(1, kapi.ic.yenileme)
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.PC)).assert(durumu(KaynakMetni.ACIK))
    }

    @Test
    fun vazgecIstekYollamaz() {
        val kapi = SahtePcKapisi(p.kapali)
        ciz(kapi)
        tikla(kaynakDenetimiEtiketi(Kaynak.PC))
        tikla(PC_VAZGEC_ETIKETI)
        assertTrue(kapi.pcIstekleri.isEmpty())
        assertEquals(0, kapi.ic.yenileme)
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.PC)).assert(durumu(KaynakMetni.KAPALI_DURUM))
    }

    @Test
    fun kapatmakHemenVeKulisiYeniler() {
        val kapi = SahtePcKapisi(p.calisiyor)
        ciz(kapi)
        tikla(kaynakDenetimiEtiketi(Kaynak.PC))
        assertTrue(!var_(PC_ONAYI_ETIKETI))
        assertEquals(listOf(false to null), kapi.pcIstekleri)
        assertEquals(1, kapi.ic.yenileme)
        kural.onNodeWithText(PcMetni.KAPAMA_BEKLIYOR).assertIsDisplayed()
    }

    @Test
    fun baslikAnahtari() {
        val kapi = SahtePcKapisi(p.calisiyor)
        ciz(kapi)
        tikla(kaynakAltAnahtarEtiketi(Kaynak.PC))
        assertEquals(listOf(true to false), kapi.pcIstekleri)
        kural.onNodeWithText(PcMetni.BASLIKLAR_KAPALI).assertIsDisplayed()
    }

    @Test
    fun eslesmeYoluSoylenir() {
        val kapi = SahtePcKapisi(p.eslesmedi)
        ciz(kapi)
        kural.onNodeWithText(PcMetni.ESLESMEDI).performScrollTo().assertIsDisplayed()
        tikla(kaynakDenetimiEtiketi(Kaynak.PC))
        assertEquals(1, kapi.eslestirme)
        kural.onNodeWithText(PcMetni.ESLESME_YOLU).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cekmeHaberiSatiriTazeler() {
        val kapi = SahtePcKapisi(p.henuzYok)
        ciz(kapi)
        kural.onNodeWithText(PcMetni.HENUZ_VERI_YOK).performScrollTo().assertIsDisplayed()
        kapi.pc = p.ulasilamadi
        kural.runOnUiThread { kapi.haberVer(false) }
        kural.waitForIdle()
        kural.onNodeWithText("Bilgisayara ulaşılamadı; son veri dün 18:40.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun silmeOnayiBilgisayariSoyler() {
        val kapi = SahtePcKapisi(p.calisiyor)
        ciz(kapi)
        tikla(GECMISI_SIL_ETIKETI)
        assertTrue(var_(PC_SILME_SATIRI_ETIKETI))
        kural.onNodeWithText(PcMetni.SILME_SATIRI).assertIsDisplayed()
        kural.onNodeWithTag(SIL_DUGMESI_ETIKETI).performClick()
        kural.waitForIdle()
        assertEquals(1, kapi.ic.silme)
        // Silmeden sonra bilgisayarın hâli yeniden okunur (bekleyen silme satırda görünsün).
        assertEquals(2, kapi.pcOkuma)
    }

    @Test
    fun eslesmemisteSilmeOnayiBilgisayariSoylemez() {
        ciz(SahtePcKapisi(p.eslesmedi))
        tikla(GECMISI_SIL_ETIKETI)
        assertTrue(!var_(PC_SILME_SATIRI_ETIKETI))
    }

    @Test
    fun bilgisayarsizKapidaBolumEskisiGibi() {
        ciz(SahteKaynakKapisi())
        assertTrue(!var_(KAYNAK_GRUBU_TELEFON))
        assertTrue(!var_(kaynakSatiriEtiketi(Kaynak.PC)))
        assertTrue(kural.onAllNodes(hasText(PcMetni.TELEFON_SOZU)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun gruplarVeSozler() {
        ciz(SahtePcKapisi(p.calisiyor))
        assertTrue(var_(KAYNAK_GRUBU_TELEFON))
        assertTrue(var_(KAYNAK_GRUBU_BILGISAYAR))
        kural.onNodeWithText(PcMetni.BILGISAYAR_SOZU).performScrollTo().assertIsDisplayed()
    }
}
