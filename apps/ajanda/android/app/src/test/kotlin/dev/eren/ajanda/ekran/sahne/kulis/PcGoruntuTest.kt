package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.PcGunOrnekleri.Tur
import dev.eren.ajanda.ekran.sahne.kulis.halka.GunDokumu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.KulisHalkasi
import dev.eren.ajanda.ekran.sahne.kulis.halka.halkaRenkleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahtePcKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanlarBolumu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bilgisayarlı Kulis'in cihazsız görüntüleri (K5; uydurma veri, saat Perşembe 21:30): bütün sayfa açık ve koyu (halka,
 * koçan, kadro, hikâye, kaynaklar birlikte); halkada bilinmeyen gün (açık, koyu), saat uyuşmazlığı, 320 dp, büyük yazı;
 * gün dökümü; beş koçan büyük yazıda ve 320 dp'de.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*kulis.PcGoruntuTest*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PcGoruntuTest.BASVURU)
class PcGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/pc/pc_$ad.png")

    private fun tamSayfa(koyu: Boolean) {
        val hal = PcGunOrnekleri.hal(Tur.DOLU)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            CompositionLocalProvider(LocalKaynakKapisi provides remember { SahtePcKapisi(PcOrnekleri.calisiyor) }) {
                SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                    KulisSahnesi(hal, PcGunOrnekleri.bugun, onKapat = {}, yuvalar = varsayilanKulisYuvalari(), girisHareketi = false, ipucu = false)
                }
            }
        }
        kural.mainClock.advanceTimeBy(3_000)
        kural.mainClock.advanceTimeByFrame()
    }

    private fun ciz(koyu: Boolean = false, icerik: @Composable () -> Unit) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                val r = halkaRenkleri()
                Box(Modifier.fillMaxSize().background(r.kagit)) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) { icerik() }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun halka(tur: Tur) = HalkaEsleyici.esle(PcGunOrnekleri.motor(tur).gun())

    @Config(qualifiers = TAM_SAYFA)
    @Test fun tamSayfaAcik() { tamSayfa(koyu = false); yakala("tam_sayfa_acik") }

    @Config(qualifiers = TAM_SAYFA_KOYU)
    @Test fun tamSayfaKoyu() { tamSayfa(koyu = true); yakala("tam_sayfa_koyu") }

    @Test fun halkaDolu() { ciz { KulisHalkasi(halka(Tur.DOLU), ipucu = false) }; yakala("halka_dolu") }

    @Test fun halkaBilinmiyor() { ciz { KulisHalkasi(halka(Tur.BILINMIYOR), ipucu = false) }; yakala("halka_bilinmiyor") }

    @Config(qualifiers = "+night")
    @Test fun halkaBilinmiyorKoyu() { ciz(koyu = true) { KulisHalkasi(halka(Tur.BILINMIYOR), ipucu = false) }; yakala("halka_bilinmiyor_koyu") }

    @Test fun halkaSaatUyusmuyor() { ciz { KulisHalkasi(halka(Tur.SAAT_UYUSMUYOR), ipucu = false) }; yakala("halka_saat_uyusmuyor") }

    @Config(qualifiers = DAR)
    @Test fun halkaDar320() { ciz { KulisHalkasi(halka(Tur.DOLU), ipucu = false) }; yakala("halka_dar_320") }

    @Config(fontScale = 1.5f)
    @Test fun halkaBuyukYazi() { ciz { KulisHalkasi(halka(Tur.DOLU), ipucu = false) }; yakala("halka_buyuk_yazi") }

    @Test fun gunDokumu() { ciz { GunDokumu(halka(Tur.BILINMIYOR)) }; yakala("gun_dokumu") }

    @Config(qualifiers = "+night", fontScale = 1.5f)
    @Test fun kocanBuyukYaziKoyu() {
        ciz(koyu = true) { KocanlarBolumu(KocanOrnekleri.baglam(PcGunOrnekleri.sayfalar(Tur.DOLU))) }
        yakala("kocan_buyuk_yazi_koyu")
    }

    @Config(qualifiers = DAR)
    @Test fun kocanDar320() { ciz { KocanlarBolumu(KocanOrnekleri.baglam(PcGunOrnekleri.sayfalar(Tur.DOLU))) }; yakala("kocan_dar_320") }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
        const val TAM_SAYFA = "w360dp-h4600dp-port-mdpi"
        const val TAM_SAYFA_KOYU = "w360dp-h4600dp-port-night-mdpi"
    }
}
