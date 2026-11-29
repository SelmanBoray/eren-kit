package dev.eren.ajanda.ekran.sahne.kulis.halka

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gün halkasının ekran görüntüleri (KULIS.md §5.4): dolu gün açık ve koyu, bugün yarım gün, izin yok, seçili an
 * (sürüklerken), büyük yazı (1.5: 300 dp, etiketsiz), 320 dp ekran, kadro vurgusu, motorun örnek günü ve Gün dökümü.
 * Zemin Kulis kâğıdı (`kagit`), yan boşluk 20 dp; başvuru ekranı 390 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.halka.KulisHalkaGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KulisHalkaGoruntuTest.BASVURU)
class KulisHalkaGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun ciz(ad: String?, koyu: Boolean = false, icerik: @Composable () -> Unit) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                val r = halkaRenkleri()
                Box(Modifier.fillMaxSize().background(r.kagit)) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) { icerik() }
                }
            }
        }
        kural.waitForIdle()
        if (ad != null) yakala(ad)
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/halka/$ad.png")

    @Test fun doluAcik() = ciz("halka_dolu_acik") { KulisHalkasi(HalkaOrnekleri.dolu()) }

    @Test fun doluKoyu() = ciz("halka_dolu_koyu", koyu = true) { KulisHalkasi(HalkaOrnekleri.dolu()) }

    @Test fun bugunYarimGun() = ciz("halka_bugun_yarim") { KulisHalkasi(HalkaOrnekleri.bugun("14:32")) }

    @Test fun izinYok() = ciz("halka_izin_yok") { KulisHalkasi(HalkaOrnekleri.izinYok(), izinVer = {}) }

    @Config(qualifiers = "+night")
    @Test fun izinYokKoyu() = ciz("halka_izin_yok_koyu", koyu = true) { KulisHalkasi(HalkaOrnekleri.izinYok(), izinVer = {}) }

    @Test fun kadroVurgusu() = ciz("halka_vurgu") { KulisHalkasi(HalkaOrnekleri.dolu(), vurguluPaket = "ornek.akis") }

    @Test fun motorunOrnekGunu() = ciz("halka_motor_bugun") {
        KulisHalkasi(HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU).gun()), ipucu = false)
    }

    @Test
    fun seciliAn() {
        ciz(null) { KulisHalkasi(HalkaOrnekleri.dolu()) }
        kural.mainClock.autoAdvance = false
        kural.onNodeWithTag(HALKA).performTouchInput {
            val b = width / HalkaOlcu.TUVAL
            fun p(dk: Double): Offset {
                val a = Math.toRadians(dk / 1440.0 * 360.0)
                return Offset(centerX + 114f * b * sin(a).toFloat(), centerY - 114f * b * cos(a).toFloat())
            }
            down(p(14 * 60.0))
            for (i in 1..10) moveTo(p(14 * 60.0 + 4.0 * i), delayMillis = 16)
        }
        // Gravürün solması (240 ms) bitsin; tutamak bırakılmadığı için yerinde kalır.
        repeat(3) {
            kural.mainClock.advanceTimeBy(300)
            kural.waitForIdle()
        }
        yakala("halka_secili_an")
        kural.onNodeWithTag(HALKA).performTouchInput { up() }
        kural.mainClock.autoAdvance = true
    }

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("halka_buyuk_yazi") { KulisHalkasi(HalkaOrnekleri.bugun("14:32")) }

    @Config(qualifiers = DAR)
    @Test fun dar320() = ciz("halka_dar_320") { KulisHalkasi(HalkaOrnekleri.bugun("09:05"), ipucu = true) }

    @Test fun gunDokumu() = ciz("halka_gun_dokumu") { GunDokumu(HalkaOrnekleri.dolu()) }

    @Config(qualifiers = "+night", fontScale = 1.3f)
    @Test fun gunDokumuKoyuBuyuk() = ciz("halka_gun_dokumu_koyu_buyuk", koyu = true) { GunDokumu(HalkaOrnekleri.dolu()) }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
    }
}
