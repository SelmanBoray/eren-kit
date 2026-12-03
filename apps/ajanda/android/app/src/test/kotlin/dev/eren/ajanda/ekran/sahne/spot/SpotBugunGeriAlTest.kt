package dev.eren.ajanda.ekran.sahne.spot

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dev.eren.ajanda.ekran.sahne.BagliSahne
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.cubukUstuneKaydir
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.gunuKur
import dev.eren.ajanda.ekran.sahne.gununAni
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime

/**
 * Bugün'de Spot'un kabul kartından "Geri al" (bağlanmış sahne, sahte çekirdek): kendiliğinden yanma koşulu yokken
 * de (kabulün yoğun yaptığı gün, akşam) geri almanın onayı görünür ve oradan sürdürülen tur ekranda kalır; kabulsüz
 * çağrılmış ışık ise akşam Bugün'e taşmaz.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SpotBugunGeriAlTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
    private val c = BugunCekirdegi()
    private var simdi: ZonedDateTime = gununAni("13:00")
    private lateinit var sahne: BagliSahne
    private lateinit var gezgin: Gezgin

    private fun ac(saat: String) {
        simdi = gununAni(saat)
        sahne = BagliSahne(c) { simdi }.basla()
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = sahne.depo, saat = { simdi }, spotDeposu = sahne.spot)
            }
        }
        kural.waitForIdle()
    }

    /** Düğmeyi listede yüzen alt çubuğun üstüne getirir (gerçek dokunuş çubuğa gitmesin). */
    private fun kaydir(etiket: String) = kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(etiket))

    private fun dokun(etiket: String) {
        kaydir(etiket)
        kural.onNodeWithTag(etiket).performClick()
        kural.waitForIdle()
    }

    /** Listede (ekran dışında kalan yerinde de) Spot kartı var mı. */
    private fun kartVar(): Boolean = runCatching { kaydir(SPOT_KAPAT) }.isSuccess

    private fun onayGorunur() {
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasText(SpotMetinleri.GERI_ALINDI))
        kural.onNodeWithText(SpotMetinleri.GERI_ALINDI).assertIsDisplayed()
    }

    /** Gündüz kendiliğinden yanan ışıktan kabul: beş açık işli günün altıncısı, gün yoğunlaşır. */
    private fun yogunGundeKabul() {
        c.gunuKur()
        ac("13:00")
        dokun(SPOT_KABUL)
        assertTrue(sahne.spot.model.value is SpotModeli.Alindi)
    }

    /** Akşam Tarihsizler'den çağrılan ışıktan kabul, sonra "Bugün’de gör". */
    private fun aksamKabul() {
        c.gunuKur()
        ac("20:30")
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.TARIHSIZ) }
        kural.waitForIdle()
        kural.onNodeWithText(SpotMetinleri.CAGIR).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SPOT_BUGUN).performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.sekme)
    }

    @Test
    fun yogunGundeGeriAlmaninOnayiGorunur() {
        yogunGundeKabul()
        dokun(SPOT_GERI_AL)
        assertNull(c.sahte.kayitlar.getValue("zil").zaman)
        onayGorunur()
    }

    @Test
    fun aksamGeriAlmaninOnayiGorunur() {
        aksamKabul()
        dokun(SPOT_GERI_AL)
        assertNull(c.sahte.kayitlar.getValue("zil").zaman)
        onayGorunur()
    }

    @Test
    fun geriAlmadanSonraTurBugundeSurerKapatincaKalkar() {
        yogunGundeKabul()
        dokun(SPOT_GERI_AL)
        onayGorunur()
        // Onayın altındaki düğmeler canlı: "Başkası" kartı yutmaz, ışık öbür işe döner.
        dokun(SPOT_GEC)
        assertEquals("iade", (sahne.spot.model.value as SpotModeli.Isikta).aday.kayitId)
        kaydir(SPOT_GEC)
        kural.onNodeWithText("Kargoyu geri gönder").assertExists()
        dokun(SPOT_KAPAT)
        assertFalse(kartVar())
    }

    @Test
    fun aksamKabulsuzCagrilanIsikBuguneTasmaz() {
        c.gunuKur()
        ac("20:30")
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.TARIHSIZ) }
        kural.waitForIdle()
        kural.onNodeWithText(SpotMetinleri.CAGIR).performClick()
        kural.waitForIdle()
        assertTrue(sahne.spot.model.value is SpotModeli.Isikta)
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.BUGUN) }
        kural.waitForIdle()
        assertFalse(kartVar())
    }
}
