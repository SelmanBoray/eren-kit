package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.perde.GUNU_KAPAT
import dev.eren.ajanda.ekran.sahne.spot.SPOT_GEC
import dev.eren.ajanda.ekran.sahne.spot.SpotMetinleri
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bağlanmış Bugün'ün görüntüleri: günün dört anı (sabah, öğle, sıradaki iş yakınken öğleden sonra, altın saat) ve
 * akşam (perde daveti; açık, koyu, küçük ekran), açılmış perde, Tarihsizler'de Spot (düğme ve kart). Aynı "normal" gün
 * (beş açık iş) ve Tarihsizler'de iki iş; sahte çekirdek, 12 Mart 2026, tek saat.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.GunSahnesiGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GunSahnesiGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
    private lateinit var gezgin: Gezgin

    private fun ac(saat: String, aksam: Boolean = false) {
        val c = BugunCekirdegi().apply { gunuKur(aksam) }
        val an = gununAni(saat)
        val sahne = BagliSahne(c) { an }.basla()
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = sahne.depo, saat = { an }, spotDeposu = sahne.spot)
            }
        }
        kural.waitForIdle()
    }

    private fun kaydet(ad: String) {
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/$ad.png")
    }

    /** Bugün'ün başı ve mozaiği; [spot] ise sonra Spot kartına kaydırılmış hâli de. */
    private fun bugun(saat: String, ad: String, spot: Boolean) {
        ac(saat)
        kaydet(ad)
        if (spot) {
            kural.onNode(DIKEY_LISTE).performScrollToNode(hasTestTag(SPOT_GEC))
            kaydet("${ad}_spot")
        }
    }

    @Test fun sabah() = bugun("08:30", "bagli_bugun_sabah_acik", spot = true)
    @Test fun ogle() = bugun("13:00", "bagli_bugun_ogle_acik", spot = true)

    /** Sıradaki iş on dakika sonra: Spot yanmaz. */
    @Test fun siradakiYakin() = bugun("14:35", "bagli_bugun_siradaki_yakin_acik", spot = false)
    @Test fun altinSaat() = bugun("18:15", "bagli_bugun_altin_saat_acik", spot = true)
    @Config(qualifiers = "+night") @Test fun ogleKoyu() = bugun("13:00", "bagli_bugun_ogle_koyu", spot = true)

    @Test fun aksam() {
        ac("20:30", aksam = true)
        kaydet("bagli_bugun_aksam_acik")
    }

    @Config(qualifiers = "+night") @Test fun aksamKoyu() {
        ac("20:30", aksam = true)
        kaydet("bagli_bugun_aksam_koyu")
    }

    @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 1.3f) @Test fun aksamKucukEkran() {
        ac("20:30", aksam = true)
        kaydet("bagli_bugun_aksam_kucuk_ekran")
    }

    @Config(fontScale = 2f) @Test fun aksamBuyukYazi() {
        ac("20:30", aksam = true)
        kaydet("bagli_bugun_aksam_buyuk_yazi")
    }

    @Test fun perdeAcik() {
        ac("20:30", aksam = true)
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        // Perde kalkar, kadro selam verir, program gelir (PerdeZamani; perde görüntülerinin "oturmuş" anı).
        kural.mainClock.advanceTimeBy(6_000)
        kaydet("bagli_perde_acik")
    }

    @Test fun tarihsizSpot() {
        ac("20:30")
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.TARIHSIZ) }
        kaydet("bagli_tarihsiz_spot_dugmesi_acik")
        kural.onNodeWithText(SpotMetinleri.CAGIR).performClick()
        kaydet("bagli_tarihsiz_spot_acik")
    }
}
