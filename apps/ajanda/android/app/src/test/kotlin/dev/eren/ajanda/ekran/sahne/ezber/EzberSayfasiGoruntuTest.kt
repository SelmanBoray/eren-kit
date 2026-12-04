package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.KANAL
import dev.eren.ajanda.ekran.sahne.ezber.EzberSayfaOrnekleri.SPOR
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberKurgusu
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZonedDateTime

/**
 * Ezber sayfasının görüntüleri (EZBER.md §8.2, §8.5, §8.8; DEFTER.md §13): dolu (açık, koyu, yazı ölçeği 2, 320 dp,
 * hareketi azalt), açılmış madde, Eskiler, öğreniyor (açık, koyu), kaynaksız, boş, hesaplanıyor, hata, silindi, "Unut"
 * ve "Ezberi sil" onayları, Kulis kartının üç hâli (açık, koyu). Maddelerin hepsi motorun çıktısıdır
 * ([EzberSayfaOrnekleri]). Dolu sayfa uzun bir ekranda (1400 dp) bütünüyle, öteki durumlar 844 dp ekranda çekilir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ezber.EzberSayfasiGoruntuTest"
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = EzberSayfasiGoruntuTest.KISA)
class EzberSayfasiGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun ciz(
        ad: String?,
        hal: EzberSayfaHali,
        simdi: ZonedDateTime,
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        kaynaklar: KulisKaynaklari? = EzberSayfaOrnekleri.KAYNAKLI,
        silindi: Boolean = false,
        sonra: Long = 1_500,
    ) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                EzberSayfasi(hal, simdi, onKapat = {}, kaynaklar = kaynaklar, silindi = silindi, onKaynaklar = {})
            }
        }
        ilerle(sonra)
        if (ad != null) yakala(ad)
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/ezber/$ad.png")

    private fun dolu(): Pair<EzberKurgusu, EzberSayfaHali> = EzberSayfaOrnekleri.dolu().let { (k, d) -> k to EzberSayfaHali.Hazir(d) }

    @Config(qualifiers = UZUN)
    @Test fun doluAcik() = dolu().let { (k, h) -> ciz("ezber_dolu", h, k.simdi) }

    @Config(qualifiers = UZUN_KOYU)
    @Test fun doluKoyu() = dolu().let { (k, h) -> ciz("ezber_dolu_koyu", h, k.simdi, koyu = true) }

    @Config(qualifiers = UZUN, fontScale = 2f)
    @Test fun doluBuyukYazi() = dolu().let { (k, h) -> ciz("ezber_dolu_buyuk_yazi", h, k.simdi) }

    @Config(qualifiers = DAR)
    @Test fun doluDar() = dolu().let { (k, h) -> ciz("ezber_dolu_dar_320", h, k.simdi) }

    @Config(qualifiers = UZUN)
    @Test fun doluAzalt() = dolu().let { (k, h) -> ciz("ezber_dolu_azalt", h, k.simdi, hareket = SahneHareket.Azaltilmis, sonra = 0) }

    /** Bilgisayarın siteleri ve aramaları: site açık yazılır, arama sözcüğü örtülü ("Sözcüğü göster"). */
    @Config(qualifiers = UZUN)
    @Test fun bilgisayarAcik() = EzberSayfaOrnekleri.bilgisayarli().let { (k, d) -> ciz("ezber_bilgisayar", EzberSayfaHali.Hazir(d), k.simdi) }

    @Config(qualifiers = UZUN_KOYU)
    @Test fun bilgisayarKoyu() = EzberSayfaOrnekleri.bilgisayarli().let { (k, d) -> ciz("ezber_bilgisayar_koyu", EzberSayfaHali.Hazir(d), k.simdi, koyu = true) }

    /** Madde açıldı: çetele (kurşunlar tutmayan haftalar) ve dört eylem; "Doğru" işaretli maddede "kaldır". */
    @Config(qualifiers = UZUN)
    @Test
    fun maddeAcik() {
        val (k, h) = dolu()
        ciz(null, h, k.simdi)
        val spor = ((h as EzberSayfaHali.Hazir).durum.maddeler).first { it.anahtar == SPOR }
        kural.onNodeWithText(spor.cumle).performClick()
        ilerle(600)
        yakala("ezber_madde_acik")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun maddeAcikKoyu() {
        val (k, h) = dolu()
        ciz(null, h, k.simdi, koyu = true)
        val m = ((h as EzberSayfaHali.Hazir).durum.maddeler).first { it.anahtar == EzberSayfaOrnekleri.YATMA }
        kural.onNodeWithText(m.cumle).performClick()
        ilerle(600)
        yakala("ezber_madde_acik_koyu")
    }

    @Config(qualifiers = UZUN)
    @Test
    fun eskilerAcik() {
        val (k, d) = EzberSayfaOrnekleri.eskili()
        ciz(null, EzberSayfaHali.Hazir(d), k.simdi)
        kural.onNodeWithTag(ESKILER_ETIKETI).performScrollTo().performClick()
        ilerle(600)
        yakala("ezber_eskiler")
    }

    @Test fun ogreniyor() = EzberSayfaOrnekleri.ogreniyor().let { (k, d) -> ciz("ezber_ogreniyor", EzberSayfaHali.Hazir(d), k.simdi) }

    @Config(qualifiers = "+night")
    @Test fun ogreniyorKoyu() = EzberSayfaOrnekleri.ogreniyor().let { (k, d) -> ciz("ezber_ogreniyor_koyu", EzberSayfaHali.Hazir(d), k.simdi, koyu = true) }

    @Config(fontScale = 2f)
    @Test fun ogreniyorBuyukYazi() = EzberSayfaOrnekleri.ogreniyor().let { (k, d) -> ciz("ezber_ogreniyor_buyuk_yazi", EzberSayfaHali.Hazir(d), k.simdi) }

    @Test
    fun kaynaksiz() {
        val (k, d) = EzberSayfaOrnekleri.bos()
        ciz("ezber_kaynaksiz", EzberSayfaHali.Hazir(d), k.simdi, kaynaklar = EzberSayfaOrnekleri.KAYNAKSIZ)
    }

    @Test fun bos() = EzberSayfaOrnekleri.bos().let { (k, d) -> ciz("ezber_bos", EzberSayfaHali.Hazir(d), k.simdi) }

    @Test
    fun hesaplaniyor() {
        val simdi = EzberSayfaOrnekleri.kurgu(sonGun = 0).simdi
        ciz("ezber_hesaplaniyor", EzberSayfaHali.Hazir(EzberSayfaOrnekleri.HIC_HESAPLANMADI, hesaplaniyor = true), simdi)
    }

    @Test fun hata() = ciz("ezber_hata", EzberSayfaHali.Hata, EzberSayfaOrnekleri.kurgu(sonGun = 0).simdi)

    @Config(qualifiers = "+night")
    @Test fun hataKoyu() = ciz("ezber_hata_koyu", EzberSayfaHali.Hata, EzberSayfaOrnekleri.kurgu(sonGun = 0).simdi, koyu = true)

    @Test
    fun silindi() {
        val simdi = EzberSayfaOrnekleri.kurgu(sonGun = 0).simdi
        ciz("ezber_silindi", EzberSayfaHali.Hazir(EzberSayfaOrnekleri.HIC_HESAPLANMADI), simdi, silindi = true)
    }

    /** Onay pencereleri gerçek denetleyiciyle: pencerenin cümlesi motorun "Unut" önizlemesidir. */
    @Composable
    private fun Denetlenen(k: EzberKurgusu, hazirla: (EzberDenetleyici) -> Unit) {
        val kapsam = rememberCoroutineScope()
        val d = remember {
            EzberDenetleyici(EzberSayfaOrnekleri.kapi(k), kapsam).also {
                it.ac()
                hazirla(it)
            }
        }
        EzberSayfasi(d.hal, k.simdi, onKapat = {}, eylemler = d, silindi = d.silindi, tost = d.tost)
        EzberPenceresiniCiz(d)
    }

    private fun pencere(ad: String, koyu: Boolean = false, hazirla: (EzberDenetleyici, EzberDurumu) -> Unit) {
        val (k, d) = EzberSayfaOrnekleri.dolu()
        kural.mainClock.autoAdvance = false
        kural.setContent { SahneTema(koyu = koyu) { Denetlenen(k) { hazirla(it, d) } } }
        ilerle(1_500)
        kural.onNode(hasText(EzberMetni.VAZGEC).and(hasAnyAncestor(isDialog()))).assertExists()
        captureScreenRoboImage("src/test/screenshots/ezber/$ad.png")
    }

    @Test fun unutOnayi() = pencere("ezber_unut_onayi") { d, s -> d.unutIste(s.maddeler.first { it.anahtar == KANAL }) }

    @Config(qualifiers = "+night")
    @Test fun silOnayiKoyu() = pencere("ezber_sil_onayi_koyu", koyu = true) { d, _ -> d.silIste() }

    @Test fun silOnayi() = pencere("ezber_sil_onayi") { d, _ -> d.silIste() }

    /** Kulis kartının üç hâli, Kulis kâğıdı üstünde: yeni madde, son bakış, öğreniyor. */
    private fun kartlar(ad: String, koyu: Boolean) {
        val bugun = EzberSayfaOrnekleri.kurgu(sonGun = 0).bugun
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.padding(20.dp)) {
                        EzberKartCizimi(EzberKartOzeti(2, 6, bugun.minusDays(3), null, true), bugun, onAc = {})
                        Spacer(Modifier.height(24.dp))
                        EzberKartCizimi(EzberKartOzeti(0, 6, bugun.minusDays(1), null, true), bugun, onAc = {})
                        Spacer(Modifier.height(24.dp))
                        EzberKartCizimi(EzberKartOzeti(0, 0, null, 9, true), bugun, onAc = {})
                    }
                }
            }
        }
        ilerle(500)
        yakala(ad)
    }

    @Test fun kart() = kartlar("ezber_kart", koyu = false)

    @Config(qualifiers = KISA_KOYU)
    @Test fun kartKoyu() = kartlar("ezber_kart_koyu", koyu = true)

    @Config(fontScale = 2f)
    @Test fun kartBuyukYazi() = kartlar("ezber_kart_buyuk_yazi", koyu = false)

    /** Kartın bekleyen öneri sayısı (EZBER.md §8.1, Z5): öneri ve yeni madde, yalnız öneri. */
    private fun fisliKartlar(ad: String, koyu: Boolean) {
        val bugun = EzberSayfaOrnekleri.kurgu(sonGun = 0).bugun
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.padding(20.dp)) {
                        EzberKartCizimi(EzberKartOzeti(2, 6, bugun.minusDays(3), null, true, fis = 3), bugun, onAc = {})
                        Spacer(Modifier.height(24.dp))
                        EzberKartCizimi(EzberKartOzeti(0, 6, bugun.minusDays(1), null, true, fis = 1), bugun, onAc = {})
                    }
                }
            }
        }
        ilerle(500)
        kural.onNodeWithText("3 öneri bekliyor · 2 yeni madde").assertExists()
        kural.onNodeWithText("1 öneri bekliyor").assertExists()
        yakala(ad)
    }

    @Test fun kartFisli() = fisliKartlar("ezber_kart_fisli", koyu = false)

    @Config(qualifiers = KISA_KOYU)
    @Test fun kartFisliKoyu() = fisliKartlar("ezber_kart_fisli_koyu", koyu = true)

    companion object {
        const val UZUN = "w390dp-h1400dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h1400dp-port-night-xhdpi"
        const val DAR = "w320dp-h1400dp-port-xhdpi"
        const val KISA = "w390dp-h844dp-port-xhdpi"
        const val KISA_KOYU = "w390dp-h844dp-port-night-xhdpi"
    }
}
