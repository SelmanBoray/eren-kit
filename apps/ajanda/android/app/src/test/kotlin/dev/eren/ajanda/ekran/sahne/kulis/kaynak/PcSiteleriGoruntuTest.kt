package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.halkaRenkleri
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.AramaMotoru
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Bilgisayarda siteler ve aramalar bölümü (Z10; uydurma veri, ayrılmış alan adları): dolu gün açık ve koyu (aramalar
 * kapalı), aramalar gösterilince, anahtar kapalıyken, servis siteleri tanımıyorken (koyu). Aramaların metni
 * dokunulmadan ekranda yoktur.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*kaynak.PcSiteleriGoruntuTest*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w390dp-h844dp-port-xhdpi")
class PcSiteleriGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val dilim = ZoneOffset.UTC
    private fun an(saat: Int, dk: Int) = LocalDateTime.of(2026, 11, 12, saat, dk).toInstant(dilim).toEpochMilli()

    private val dolu = PcSiteGunu(
        SiteDurumu.ACIK,
        listOf(
            SiteSatiri("example.com", 42), SiteSatiri("example.org", 17), SiteSatiri("haber.example", 9),
            SiteSatiri("xn--rnek-zoa.com.tr", 4), SiteSatiri("example.net", 2),
        ),
        listOf(
            AramaSatiri(an(9, 12), AramaMotoru.DUCKDUCKGO, "kek tarifi kolay"),
            AramaSatiri(an(14, 5), AramaMotoru.GOOGLE, "yağmur ‮yarın‬ saat kaçta"),
            AramaSatiri(an(21, 40), AramaMotoru.YOUTUBE, "gitar akort"),
        ),
    )

    private fun ciz(g: PcSiteGunu, koyu: Boolean = false) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().background(halkaRenkleri().kagit)) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
                        PcSiteleriIcerik(g, bugun = false, dilim = dilim, anahtar = {})
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/pc/siteler_$ad.png")

    @Test
    fun doluAcik() {
        ciz(dolu)
        kural.onAllNodesWithText("kek tarifi kolay", substring = true).assertCountEquals(0)
        yakala("dolu_acik")
    }

    @Test
    fun doluKoyu() {
        ciz(dolu, koyu = true)
        yakala("dolu_koyu")
    }

    @Test
    fun aramalarGosterilince() {
        ciz(dolu)
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText("kek tarifi kolay").assertCountEquals(1)
        // Yön işareti ekrana ham gitmez.
        kural.onAllNodesWithText("‮", substring = true).assertCountEquals(0)
        yakala("aramalar_acik")
        kural.onNodeWithTag(PC_ARAMALARI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText("kek tarifi kolay").assertCountEquals(0)
    }

    @Test
    fun kapaliAcik() {
        ciz(PcSiteGunu(SiteDurumu.KAPALI, emptyList(), emptyList()))
        yakala("kapali_acik")
    }

    @Test
    fun desteklenmiyorKoyu() {
        ciz(PcSiteGunu(SiteDurumu.DESTEKLENMIYOR, emptyList(), emptyList()), koyu = true)
        yakala("desteklenmiyor_koyu")
    }
}
