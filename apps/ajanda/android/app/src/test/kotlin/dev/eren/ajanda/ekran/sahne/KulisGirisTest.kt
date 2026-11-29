package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.kulis.KULIS_KOCANI
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.perde.GUNU_KAPAT
import dev.eren.ajanda.ekran.sahne.perde.INDIR
import dev.eren.ajanda.ekran.sahne.perde.PERDE_ADI
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime

/**
 * Kulis'in giriş noktaları bağlanmış Sahne'de (KULIS.md §4; sahte çekirdek, örnek gözlem motoru): G2 Bugün başındaki
 * koçan Kulis'i açar, geri Bugün'e (ve odağı koçana) döner; G1 akşam perdesi inince "Kulise geç" Kulis'i perdenin
 * üstünde açar, geri perdeye döner; G3 liste en üstteyken eşiği aşan aşağı çekme Kulis'i açar, kısa çekme açmaz; G4
 * Takvim'de günün başlığındaki koçan o günün Kulis'ini açar, geri Takvim'e döner.
 * Kulis bağlı değilken (kaynak yok) hiçbiri görünmez.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisGirisTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val c = BugunCekirdegi()
    private var simdi: ZonedDateTime = gununAni("14:20")
    private lateinit var gezgin: Gezgin
    private val kulisPenceresi = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, KulisMetin.KULIS)
    private val perdePenceresi = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, PERDE_ADI)
    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))

    private fun ac(saat: String, aksam: Boolean = false, kulis: KulisKaynagi? = MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) {
        c.gunuKur(aksam)
        simdi = gununAni(saat)
        val sahne = BagliSahne(c) { simdi }.basla()
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(
                    bugun = GUN, gezgin = gezgin, bugunDeposu = sahne.depo, saat = { simdi }, spotDeposu = sahne.spot,
                    kulisKaynagi = kulis,
                )
            }
        }
        kural.waitForIdle()
    }

    private fun kulisAcik() = kural.onAllNodes(kulisPenceresi).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun kulisBagliDegilkenGirisYok() {
        ac("20:30", aksam = true, kulis = null)
        kural.onAllNodesWithTag(KULIS_KOCANI).assertCountEquals(0)
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.onNodeWithText(INDIR).performClick()
        kural.mainClock.advanceTimeBy(5_000)
        kural.waitForIdle()
        kural.onAllNodesWithText(KulisMetin.KULISE_GEC).assertCountEquals(0)
    }

    /** G2: koçan Bugün başında; dokununca Kulis (bugün), geri Bugün'e ve odak koçana döner. */
    @Test
    fun kocanKulisiAcarGeriBugunDoner() {
        ac("14:20")
        kural.onNodeWithTag(KULIS_KOCANI).assertIsDisplayed().performClick()
        kural.waitUntil(10_000) { kulisAcik() }
        assertEquals(Hedef.Kulis(), gezgin.ust)
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { !kulisAcik() }
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        kural.onNodeWithTag(KULIS_KOCANI).assertIsDisplayed()
        val odakli = kural.onNodeWithTag(KULIS_KOCANI).fetchSemanticsNode().config.getOrElse(SemanticsProperties.Focused) { false }
        assertTrue("dönüşte odak koçanda", odakli)
    }

    /** G1: perde inince "Kulise geç"; Kulis perdenin üstünde açılır; geri yalnız Kulis'i kapatır, perde yerinde. */
    @Test
    fun perdedenKuliseGecilirGeriPerdeyeDoner() {
        ac("20:30", aksam = true)
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(INDIR).performClick()
        kural.waitUntil(10_000) { kural.onAllNodesWithText(KulisMetin.KULISE_GEC).fetchSemanticsNodes().isNotEmpty() }
        kural.onNodeWithText(KulisMetin.KULISE_GEC).performClick()
        kural.waitUntil(10_000) { kulisAcik() }
        // Perde arkada yerinde (çizili) ama ekran okuyucuya kapalı; gezinme yığını değişmedi.
        kural.onNode(perdePenceresi, useUnmergedTree = true).assertExists()
        kural.onAllNodes(perdePenceresi).assertCountEquals(0)
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)

        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { !kulisAcik() }
        kural.onNode(perdePenceresi).assertExists()
        kural.onNodeWithText(KulisMetin.KULISE_GEC).assertExists()
    }

    /**
     * Perde'den açılan Kulis okunurken perdenin vakti geçerse (gece yarısı) Kulis kendiliğinden kapanmaz: kullanıcı
     * kapatınca altında ne varsa (artık Bugün) ona döner.
     */
    @Test
    fun perdeVaktiGecinceAcikKulisKapanmaz() {
        ac("23:58", aksam = true)
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(INDIR).performClick()
        kural.waitUntil(10_000) { kural.onAllNodesWithText(KulisMetin.KULISE_GEC).fetchSemanticsNodes().isNotEmpty() }
        kural.onNodeWithText(KulisMetin.KULISE_GEC).performClick()
        kural.waitUntil(10_000) { kulisAcik() }
        // Gece yarısı geçti: sahnenin saati dakikada bir okunur.
        simdi = simdi.plusMinutes(5)
        repeat(3) {
            kural.mainClock.advanceTimeBy(61_000)
            kural.waitForIdle()
        }
        assertTrue("Kulis açık kalmalı", kulisAcik())
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { !kulisAcik() }
        // Perde kalkmış: Bugün.
        kural.onAllNodes(perdePenceresi, useUnmergedTree = true).assertCountEquals(0)
        kural.onNodeWithTag(KULIS_KOCANI).assertExists()
    }

    /** G3: kısa çekme kâğıdı geri çeker, eşiği aşan çekme Kulis'i açar. */
    @Test
    fun asagiCekmeEsiktenSonraAcar() {
        ac("14:20")
        kural.onNode(DIKEY_LISTE).performTouchInput { swipeDown(startY = top + 40f, endY = top + 40f + 60.dp2px(this@KulisGirisTest)) }
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        kural.onNode(DIKEY_LISTE).performTouchInput { swipeDown(startY = top + 40f, endY = top + 40f + 320.dp2px(this@KulisGirisTest), durationMillis = 600) }
        kural.waitUntil(10_000) { kulisAcik() }
        assertEquals(Hedef.Kulis(), gezgin.ust)
    }

    /**
     * G4: Takvim'de Kulis'te sayfası olan günün başlığında koçan durur ve o günün Kulis'ini açar (bugün için bugünün);
     * geri Takvim'e döner. Sayfası olmayan günde (gelecek) koçan yok.
     */
    @Test
    fun takvimdenGununKulisiAcilirGeriTakvimeDoner() {
        ac("14:20")
        fun hucre(okunusBasi: String) =
            kural.onNode(hasContentDescription(okunusBasi, substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)))
        fun kocanVar() = kural.onAllNodesWithTag(KULIS_KOCANI).fetchSemanticsNodes().isNotEmpty()
        kural.runOnUiThread { gezgin.sekmeSec(Hedef.Sekme.TAKVIM) }
        kural.waitUntil(10_000) { kocanVar() }
        kural.onNodeWithTag(KULIS_KOCANI).assertIsDisplayed().performClick()
        kural.waitUntil(10_000) { kulisAcik() }
        assertEquals(Hedef.Kulis(), gezgin.ust)
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { !kulisAcik() }
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)

        // Geçmiş gün (örnek veride sayfası var): o günün Kulis'i.
        hucre("Salı, 10 Mart").performClick()
        kural.waitUntil(10_000) { kocanVar() }
        kural.onNodeWithTag(KULIS_KOCANI).performClick()
        kural.waitUntil(10_000) { kulisAcik() }
        assertEquals(Hedef.Kulis(GUN.minusDays(2)), gezgin.ust)
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { !kulisAcik() }
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)

        // Yarın: Kulis'te sayfası yok, koçan da yok.
        hucre("Cuma, 13 Mart").performClick()
        kural.waitUntil(10_000) { !kocanVar() }
    }

    private fun Int.dp2px(t: KulisGirisTest): Float = this * t.kural.density.density
}
