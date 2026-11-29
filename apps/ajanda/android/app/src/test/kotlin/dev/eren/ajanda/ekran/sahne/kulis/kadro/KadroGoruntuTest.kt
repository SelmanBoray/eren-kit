package dev.eren.ajanda.ekran.sahne.kulis.kadro

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * Kadronun görüntüleri (KULIS.md §5.7): bugün (gün sürüyor) açık ve koyu, kapanmış gün, kalabalık gün (beşe
 * kırpılır), tek uygulama, boş kadro, uzun ve bilinmeyen adlar (paket adından tahmin, simgesiz baskı harfi), seçili
 * satır (açık, koyu), seçimin satırdan satıra kayışı, büyük yazı (1.5), 320 dp ekran, girişin ortası, hareketi azalt.
 * Zemin Kulis kâğıdı, yan boşluk 20 dp; başvuru ekranı 390 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KadroGoruntuTest.BASVURU)
class KadroGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    /** Simgeleri önceden okur: görüntüde solma yarıda kalmasın. */
    private fun simgeleriIsit(b: KulisYuvaBaglami) {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val px = (32 * ctx.resources.displayMetrics.density).roundToInt()
        UygulamaSimgeleri.temizle()
        KadroOrnekleri.ajandayiKur()
        b.gun.kadro.forEach { UygulamaSimgeleri.oku(ctx.packageManager, it.paket, px) }
    }

    private fun kur(
        b: KulisYuvaBaglami,
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        vurgu: KadroVurgusu = KadroVurgusu(),
    ) {
        simgeleriIsit(b)
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                CompositionLocalProvider(LocalKadroVurgusu provides vurgu) {
                    Box(Modifier.fillMaxSize().kagitDokusu()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                            KadroBolumu(b)
                        }
                    }
                }
            }
        }
    }

    private fun kare(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/kadro/$ad.png")

    private fun ciz(ad: String, b: KulisYuvaBaglami, koyu: Boolean = false) {
        kur(b, koyu)
        kural.waitForIdle()
        kare(ad)
    }

    @Test fun bugunAcik() = ciz("kadro_bugun_acik", KadroOrnekleri.baglam())

    @Config(qualifiers = "+night")
    @Test fun bugunKoyu() = ciz("kadro_bugun_koyu", KadroOrnekleri.baglam(), koyu = true)

    @Test fun kapanmisGun() = ciz("kadro_kapanmis", KadroOrnekleri.baglam(KadroOrnekleri.dun))

    @Test fun kalabalik() = ciz("kadro_kalabalik", KadroOrnekleri.baglam(KadroOrnekleri.kalabalik))

    @Test fun tekUygulama() = ciz("kadro_tek", KadroOrnekleri.baglam(KadroOrnekleri.tek))

    @Test fun bosKadro() = ciz("kadro_bos", KadroOrnekleri.baglam(KadroOrnekleri.bos))

    @Test fun uzunVeBilinmeyenAdlar() = ciz("kadro_uzun_adlar", KadroOrnekleri.baglam(KadroOrnekleri.uzunAdlar))

    @Config(qualifiers = "+night")
    @Test fun uzunVeBilinmeyenAdlarKoyu() = ciz("kadro_uzun_adlar_koyu", KadroOrnekleri.baglam(KadroOrnekleri.uzunAdlar), koyu = true)

    private fun ikinciSatir(b: KulisYuvaBaglami) = KadroHesap.diz(b.gun.kadro)[1].paket

    @Test
    fun seciliSatir() {
        val b = KadroOrnekleri.baglam()
        kur(b)
        kural.onNodeWithTag(kadroSatiriEtiketi(ikinciSatir(b))).performClick()
        kural.waitForIdle()
        kare("kadro_secili")
    }

    @Config(qualifiers = "+night")
    @Test
    fun seciliSatirKoyu() {
        val b = KadroOrnekleri.baglam()
        kur(b, koyu = true)
        kural.onNodeWithTag(kadroSatiriEtiketi(ikinciSatir(b))).performClick()
        kural.waitForIdle()
        kare("kadro_secili_koyu")
    }

    /** Seçim ilk satırdan dördüncüye geçerken kâğıt kart yolun ortasında. */
    @Test
    fun secimKayiyor() {
        val b = KadroOrnekleri.baglam()
        val sira = KadroHesap.diz(b.gun.kadro)
        kur(b)
        kural.onNodeWithTag(kadroSatiriEtiketi(sira[0].paket)).performClick()
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithTag(kadroSatiriEtiketi(sira[3].paket)).performClick()
        kural.mainClock.advanceTimeBy(110)
        kural.mainClock.advanceTimeByFrame()
        kare("kadro_secim_kayiyor")
        kural.mainClock.autoAdvance = true
    }

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("kadro_buyuk_yazi", KadroOrnekleri.baglam(KadroOrnekleri.uzunAdlar))

    @Config(qualifiers = DAR)
    @Test fun dar320() = ciz("kadro_dar_320", KadroOrnekleri.baglam(KadroOrnekleri.dun))

    /** Giriş: bölüm görünür olduktan 420 ms sonra (özet yerinde, satırlar kademeli, çubuklar uzuyor). */
    @Test
    fun girisOrtasi() {
        val b = KadroOrnekleri.baglam(girisOynasin = true, girisSaati = { 5_000L })
        kural.mainClock.autoAdvance = false
        kur(b)
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeBy(420)
        kare("kadro_giris_ortasi")
        kural.mainClock.autoAdvance = true
    }

    /** Hareket azaltılmışken giriş istense de her şey ilk karede son hâlinde (§9). */
    @Test
    fun hareketiAzalt() {
        val b = KadroOrnekleri.baglam(girisOynasin = true, girisSaati = { 5_000L })
        kural.mainClock.autoAdvance = false
        kur(b, hareket = SahneHareket(azalt = true))
        kural.mainClock.advanceTimeByFrame()
        kare("kadro_azalt")
        kural.mainClock.autoAdvance = true
    }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
    }
}
