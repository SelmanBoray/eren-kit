package dev.eren.ajanda.ekran.sahne.gecis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onRoot
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.cekirdek.GecisNedeni
import dev.eren.ajanda.cekirdek.GecisOzeti
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEkrani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Geçiş kartı (koparma, Bugün'ün başında) ve `DEPO_DEGISTI` penceresi: açık, koyu, büyük yazı (2.0) ve küçük ekran
 * (320 × 568 dp, yazı 1.3). Pencere ekranın tamamıyla (perdesiyle) çekilir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.gecis.GecisGoruntuTest"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GecisGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val kopar: GecisOzeti = ozet(GecisNedeni.KOPARMA, 1_000, koparma(kayit = 2, islem = 3, yanitsiz = 1, ret = 1))
    private val depoDegisti: GecisOzeti = ozet(GecisNedeni.DEPO_DEGISTI, 2_000, koparma(kayit = 2, islem = 2))

    private fun ciz(g: GecisOzeti) {
        val depo = gecisDeposu(SahteGecisKaynagi(g)).also { it.acilisOynadi = true; it.basla() }
        kural.setContent {
            // Uygulamadaki gibi sayfa kâğıdının üstünde (kökün dokusu; SahneKok).
            SahneTema(hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().kagitDokusu()) { BugunEkrani(depo, GUN, onKayit = {}, onAyarlar = {}) }
            }
        }
        kural.waitForIdle()
    }

    private fun kart(ad: String) {
        ciz(kopar)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/gecis_kart_$ad.png")
    }

    private fun pencere(ad: String) {
        ciz(depoDegisti)
        captureScreenRoboImage("src/test/screenshots/sahne/gecis_pencere_$ad.png")
    }

    @Test fun kartAcik() = kart("acik")
    @Test fun pencereAcik() = pencere("acik")

    @Config(qualifiers = "+night") @Test fun kartKoyu() = kart("koyu")
    @Config(qualifiers = "+night") @Test fun pencereKoyu() = pencere("koyu")

    @Config(fontScale = 2f) @Test fun kartBuyukYazi() = kart("buyuk_yazi")
    @Config(fontScale = 2f) @Test fun pencereBuyukYazi() = pencere("buyuk_yazi")

    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun kartKucukEkran() = kart("kucuk_ekran")
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun pencereKucukEkran() = pencere("kucuk_ekran")

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
