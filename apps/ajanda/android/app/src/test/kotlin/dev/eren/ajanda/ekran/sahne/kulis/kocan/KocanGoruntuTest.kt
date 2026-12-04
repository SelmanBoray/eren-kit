package dev.eren.ajanda.ekran.sahne.kulis.kocan

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kagit.KagitEtkilesimi
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Koçanların ekran görüntüleri (KULIS.md §5.5): dolu gün açık ve koyu, dün (kapanmış gün), bugün sabah (süren gün),
 * izin yok, boş gün, yazı ölçeği 1.15 (iki sütun, sayı küçülür) ve 1.3 (tek sütun), 320 dp, arka yüz açık ve koyu,
 * dönerken, girişte sayarken. Zemin Kulis kâğıdı, yan boşluk 20 dp; başvuru ekranı 390 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KocanGoruntuTest.BASVURU)
class KocanGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun ciz(baglam: KulisYuvaBaglami, koyu: Boolean = false, hareket: SahneHareket = SahneHareket.Tam) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                Cerceve { KocanlarBolumu(baglam) }
            }
        }
        ilerle(1_000)
    }

    @Composable
    private fun Cerceve(icerik: @Composable () -> Unit) {
        // Kulis'in kökü gibi kâğıdın dokunma izini verir (bölüm tek başına çizilir; `donerken` basma yayını yakalar).
        KagitEtkilesimi {
            Box(Modifier.fillMaxSize().kagitDokusu()) {
                Column(Modifier.fillMaxWidth().testTag(CERCEVE).padding(horizontal = 20.dp, vertical = 24.dp)) { icerik() }
            }
        }
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    private fun yakala(ad: String) =
        kural.onNodeWithTag(CERCEVE).captureRoboImage("src/test/screenshots/kulis/kocan/kocan_$ad.png")

    private fun dolu() = KocanOrnekleri.sayfalar().let { KocanOrnekleri.baglam(it) }

    @Test fun doluAcik() { ciz(dolu()); yakala("dolu_acik") }

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() { ciz(dolu(), koyu = true); yakala("dolu_koyu") }

    @Test
    fun dun() {
        val s = KocanOrnekleri.sayfalar()
        ciz(KocanOrnekleri.baglam(s, gun = s.gunler[s.gunler.lastIndex - 1]))
        yakala("dun")
    }

    @Test fun surenGun() { ciz(KocanOrnekleri.baglam(KocanOrnekleri.sabah())); yakala("suren_gun") }

    @Test fun izinYok() { ciz(KocanOrnekleri.baglam(KocanOrnekleri.sayfalar(OrnekSenaryo.IZIN_YOK))); yakala("izin_yok") }

    @Config(qualifiers = "+night")
    @Test fun yeniKurulumKoyu() { ciz(KocanOrnekleri.baglam(KocanOrnekleri.sayfalar(OrnekSenaryo.YENI)), koyu = true); yakala("yeni_koyu") }

    @Test fun bosGun() { ciz(KocanOrnekleri.baglam(KocanOrnekleri.sayfalar(OrnekSenaryo.BOS_GUN))); yakala("bos_gun") }

    @Config(fontScale = 1.15f)
    @Test fun yazi115() { ciz(dolu()); yakala("yazi_115") }

    @Config(fontScale = 1.3f)
    @Test fun buyukYazi() { ciz(dolu()); yakala("buyuk_yazi") }

    @Config(qualifiers = DAR)
    @Test fun dar320() { ciz(dolu()); yakala("dar_320") }

    @Test
    fun arkaYuz() {
        ciz(dolu())
        kural.onNodeWithTag(kocanEtiketi(KocanTuru.EKRAN), useUnmergedTree = true).performTouchInput { longClick() }
        ilerle(1_500)
        yakala("arka_yuz")
    }

    @Config(qualifiers = "+night")
    @Test
    fun arkaYuzKoyu() {
        ciz(dolu(), koyu = true)
        kural.onNodeWithTag(kocanEtiketi(KocanTuru.ADIM), useUnmergedTree = true).performTouchInput { longClick() }
        ilerle(1_500)
        yakala("arka_yuz_koyu")
    }

    @Test
    fun donerken() {
        ciz(dolu())
        kural.onNodeWithTag(kocanEtiketi(KocanTuru.ACILIS), useUnmergedTree = true).performTouchInput { longClick() }
        ilerle(110)
        yakala("donerken")
    }

    @Test
    fun giristeSayarken() {
        val s = KocanOrnekleri.sayfalar()
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                Cerceve { KocanlarBolumu(KocanOrnekleri.baglam(s, giris = true, girisSaati = { 2_000L })) }
            }
        }
        ilerle(200)
        yakala("giris_sayarken")
    }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
        private const val CERCEVE = "kocan_cerceve"
    }
}
