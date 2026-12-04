package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kaynaklar bölümünün bilgisayarlı hâli (KULIS-KAYNAKLAR.md §4.3 tablosu, §7.7): iki grup ve sözleri; bilgisayar
 * satırının her hâli (eşleşmedi, eski servis, kapalı, açma bekliyor, henüz veri yok, ulaşılamadı, hata, durmuş,
 * çalışıyor, başlıksız, saat uyuşmuyor, silme bekliyor), koyu tema, büyük yazı, 320 dp; açma onayı ve bilgisayarlı
 * silme onayı (açık ve koyu). Bilgisayarın hâli sahte kapıdan okunur.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kaynak.PcKaynakGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KaynaklarGoruntuTest.UZUN)
class PcKaynakGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri
    private val p = PcOrnekleri

    private fun kur(pc: PcDurumu, koyu: Boolean) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        KulisinKaynaklari(o.hepsiAcik(), SahtePcKapisi(pc), o.BUGUN, o.DILIM)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    /** Bilgisayar grubu görünsün diye satırına kaydırılmış bölüm. */
    private fun ciz(ad: String, pc: PcDurumu, koyu: Boolean = false) {
        kur(pc, koyu)
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.PC)).performScrollTo()
        kural.waitForIdle()
        kural.onRoot().captureRoboImage(yol(ad))
    }

    private fun yol(ad: String) = "src/test/screenshots/kulis/kaynak/$ad.png"

    @Test fun eslesmedi() = ciz("pc_eslesmedi", p.eslesmedi)

    @Config(qualifiers = "+night")
    @Test fun eslesmediKoyu() = ciz("pc_eslesmedi_koyu", p.eslesmedi, koyu = true)

    @Test fun servisEski() = ciz("pc_servis_eski", p.servisEski)

    @Test fun kapali() = ciz("pc_kapali", p.kapali)

    @Test fun acmaBekliyor() = ciz("pc_acma_bekliyor", p.acmaBekliyor)

    @Test fun henuzYok() = ciz("pc_henuz_yok", p.henuzYok)

    @Test fun ulasilamadi() = ciz("pc_ulasilamadi", p.ulasilamadi)

    @Config(qualifiers = "+night")
    @Test fun ulasilamadiKoyu() = ciz("pc_ulasilamadi_koyu", p.ulasilamadi, koyu = true)

    @Test fun hata() = ciz("pc_hata", p.hata)

    @Test fun durmus() = ciz("pc_durmus", p.durmus)

    @Test fun calisiyor() = ciz("pc_calisiyor", p.calisiyor)

    @Config(qualifiers = "+night")
    @Test fun calisiyorKoyu() = ciz("pc_calisiyor_koyu", p.calisiyor, koyu = true)

    @Test fun basliksiz() = ciz("pc_basliksiz", p.basliksiz)

    @Test fun saatUyusmuyor() = ciz("pc_saat_uyusmuyor", p.saatUyusmuyor)

    @Config(qualifiers = "+night")
    @Test fun saatUyusmuyorKoyu() = ciz("pc_saat_uyusmuyor_koyu", p.saatUyusmuyor, koyu = true)

    @Test fun silmeBekliyor() = ciz("pc_silme_bekliyor", p.silmeBekliyor)

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("pc_buyuk_yazi", p.saatUyusmuyor)

    @Config(qualifiers = "w320dp-h1100dp-port-xhdpi")
    @Test fun kucukEkran() = ciz("pc_kucuk_ekran", p.ulasilamadi)

    @OptIn(ExperimentalRoborazziApi::class)
    private fun onay(ad: String, etiket: String, pc: PcDurumu, koyu: Boolean) {
        kur(pc, koyu)
        kural.onNodeWithTag(etiket).performScrollTo().performClick()
        kural.waitForIdle()
        captureScreenRoboImage(yol(ad))
    }

    @Test fun acmaOnayi() = onay("pc_acma_onayi", kaynakDenetimiEtiketi(Kaynak.PC), p.kapali, koyu = false)

    @Config(qualifiers = "+night")
    @Test fun acmaOnayiKoyu() = onay("pc_acma_onayi_koyu", kaynakDenetimiEtiketi(Kaynak.PC), p.kapali, koyu = true)

    @Config(fontScale = 1.5f)
    @Test fun acmaOnayiBuyukYazi() = onay("pc_acma_onayi_buyuk_yazi", kaynakDenetimiEtiketi(Kaynak.PC), p.kapali, koyu = false)

    @Test fun silmeOnayi() = onay("pc_sil_onayi", GECMISI_SIL_ETIKETI, p.calisiyor, koyu = false)

    @Config(qualifiers = "+night")
    @Test fun silmeOnayiKoyu() = onay("pc_sil_onayi_koyu", GECMISI_SIL_ETIKETI, p.calisiyor, koyu = true)
}
