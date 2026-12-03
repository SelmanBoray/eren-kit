package dev.eren.ajanda.ekran.sahne.mezura

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.MEZURA_ALAN
import dev.eren.ajanda.ekran.sahne.bilesen.MEZURA_OKUMA
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraAralikSecici
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraSaatSecici
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import java.time.LocalTime

/**
 * Mezura saat seçicinin cihazsız ekran görüntüleri. Vitrin: sayfa zemininde (14:30), önerilen saat (kurşun okuma +
 * Kalam "öneri" notu), kart zemininde sabah, gece yarısı kıyısı (şeridin sol ucu) ve gün sonu, en altta "saat yok"
 * (null). Ayrıca yalnız boş durum, aralık (başlangıç + bitiş), sayı alanı açıkken ve 320 dp + yazı ölçeği 2'de öneri.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.mezura.MezuraGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class MezuraGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun t(s: String) = LocalTime.parse(s)

    private fun ciz(ad: String?, icerik: @Composable () -> Unit) {
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin)) { icerik() }
            }
        }
        kural.waitForIdle()
        if (ad != null) kural.onRoot().captureRoboImage("src/test/screenshots/sahne/$ad.png")
    }

    @Composable
    private fun Bolum(baslik: String, zemin: Boolean = true, icerik: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (zemin) Modifier.background(Sahne.defter.kagitKart) else Modifier)
                .padding(vertical = 12.dp),
        ) {
            Metin(baslik, stil = Sahne.yazi.kucuk, renk = if (zemin) Sahne.defter.murekkep else Sahne.renk.soluk, modifier = Modifier.padding(horizontal = 16.dp))
            icerik()
        }
    }

    @Composable
    private fun Vitrin() {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Bolum("Düz zemin", false) {
                MezuraSaatSecici(deger = t("14:30"), degisti = {}, bosKonum = t("09:00"))
            }
            Bolum("Önerilen saat") {
                MezuraSaatSecici(deger = t("15:30"), degisti = {}, oneri = true)
            }
            Bolum("Sabah") {
                MezuraSaatSecici(deger = t("07:45"), degisti = {})
            }
            Bolum("Gece yarısından sonra") {
                MezuraSaatSecici(deger = t("00:05"), degisti = {})
            }
            Bolum("Gün sonu") {
                MezuraSaatSecici(deger = t("23:45"), degisti = {})
            }
            Bolum("Saat yok", false) {
                MezuraSaatSecici(deger = null, degisti = {}, bosKonum = t("09:00"))
            }
        }
    }

    @Test fun acik() = ciz("mezura_acik") { Vitrin() }

    @Config(qualifiers = "+night") @Test fun koyu() = ciz("mezura_koyu") { Vitrin() }

    @Config(fontScale = 2f) @Test fun buyukYazi() = ciz("mezura_buyuk_yazi") { Vitrin() }

    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun kucukEkran() = ciz("mezura_kucuk_ekran") { Vitrin() }

    /** En dar durum: 320 dp ve yazı ölçeği 2'de "öneri" notu okumanın rakamlarına binmez (gerekirse altına iner). */
    @Config(qualifiers = KUCUK, fontScale = 2f) @Test fun oneriDarBuyukYazi() = ciz("mezura_oneri_320_buyuk_yazi") {
        Bolum("Önerilen saat") {
            MezuraSaatSecici(deger = t("15:30"), degisti = {}, oneri = true)
        }
    }

    @Test fun bos() = ciz("mezura_bos") {
        Bolum("Saat yok") {
            MezuraSaatSecici(deger = null, degisti = {}, bosKonum = t("09:00"))
        }
    }

    @Config(qualifiers = "+night") @Test fun bosKoyu() = ciz("mezura_bos_koyu") {
        Bolum("Saat yok", false) {
            MezuraSaatSecici(deger = null, degisti = {}, bosKonum = t("09:00"))
        }
    }

    @Test fun aralik() = ciz("mezura_aralik") {
        Bolum("Aralık") {
            MezuraAralikSecici(baslangic = t("09:30"), bitis = null, degisti = { _, _ -> })
        }
    }

    @Test
    fun yaziyor() {
        ciz(null) {
            Bolum("Sayıyla yazma") {
                MezuraSaatSecici(deger = t("10:00"), degisti = {})
            }
        }
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("143")
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/mezura_yaziyor.png")
    }

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
