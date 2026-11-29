package dev.eren.ajanda.ekran.sahne.kulis.kadro

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Kadronun davranışı (KULIS.md §5.7, §7.1, §8.2, §9, §12): satıra dokununca seçim ve halkaya giden okuma, aynı satır
 * ya da boş yer bırakır, satırdan satıra geçiş, bölüm çıkınca seçimin gitmesi, kadrodan düşen seçimin yok sayılması,
 * TalkBack okunuşu ve seçili durumu, girişin yalnız görünür olunca ve yalnız ilk sayfada oynaması.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KadroEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val vurgu = KadroVurgusu()
    private var secim: KadroSecimi? = null

    private fun kur(b: KulisYuvaBaglami, hareket: SahneHareket = SahneHareket.Tam, giris: ((KadroGirisi) -> Unit)? = null) {
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalKadroVurgusu provides vurgu) {
                    Column {
                        val g = rememberKadroGirisi(b)
                        giris?.invoke(g)
                        KadroBolumu(b, g)
                        secim = kadroSecimi(b)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun oyuncular(g: KulisGunu) = KadroHesap.diz(g.kadro)
    private fun satir(paket: String) = kural.onNodeWithTag(kadroSatiriEtiketi(paket))

    @Test
    fun satiraDokununcaSecilirVeHalkayaOkumaGider() {
        val b = KadroOrnekleri.baglam()
        val o = oyuncular(b.gun)[0]
        kur(b)
        satir(o.paket).assertIsNotSelected()
        assertNull(secim)

        satir(o.paket).performClick()
        kural.waitForIdle()
        satir(o.paket).assertIsSelected()
        assertEquals(o.paket, vurgu.paket(b.gun.tarih))
        assertEquals(KadroSecimi(o.paket, KadroMetni.okuma(o, "bugün")), secim)
        assertTrue(secim!!.okuma.startsWith("${o.ad}: bugün "))
    }

    @Test
    fun ayniSatiraYenidenDokununcaBirakilir() {
        val b = KadroOrnekleri.baglam()
        val p = oyuncular(b.gun)[1].paket
        kur(b)
        satir(p).performClick()
        kural.waitForIdle()
        satir(p).performClick()
        kural.waitForIdle()
        satir(p).assertIsNotSelected()
        assertNull(vurgu.paket(b.gun.tarih))
        assertNull(secim)
    }

    @Test
    fun baskaSatiraGecer() {
        val b = KadroOrnekleri.baglam()
        val (a, c) = oyuncular(b.gun).let { it[0].paket to it[2].paket }
        kur(b)
        satir(a).performClick()
        kural.waitForIdle()
        satir(c).performClick()
        kural.waitForIdle()
        satir(c).assertIsSelected()
        satir(a).assertIsNotSelected()
        assertEquals(c, secim?.paket)
    }

    @Test
    fun bolumunBosYerineDokununcaBirakilir() {
        val b = KadroOrnekleri.baglam()
        val p = oyuncular(b.gun)[0].paket
        kur(b)
        satir(p).performClick()
        kural.waitForIdle()
        kural.onNodeWithText("Kadro").performTouchInput { click() }
        kural.waitForIdle()
        assertNull(vurgu.paket(b.gun.tarih))
        satir(p).assertIsNotSelected()
    }

    @Test
    fun bolumCikincaSecimGider() {
        val b = KadroOrnekleri.baglam()
        val p = oyuncular(b.gun)[0].paket
        var goster by mutableStateOf(true)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalKadroVurgusu provides vurgu) {
                    if (goster) KadroBolumu(b)
                }
            }
        }
        kural.waitForIdle()
        satir(p).performClick()
        kural.waitForIdle()
        assertEquals(p, vurgu.paket(b.gun.tarih))
        goster = false
        kural.waitForIdle()
        assertNull(vurgu.paket(b.gun.tarih))
    }

    @Test
    fun kadrodaOlmayanSecimYokSayilir() {
        val b = KadroOrnekleri.baglam()
        vurgu.sec(b.gun.tarih, "kaldirilmis.paket")
        kur(b)
        assertNull(secim)
        oyuncular(b.gun).forEach { satir(it.paket).assertIsNotSelected() }
    }

    @Test
    fun guncellenenGundeSecimKalirVeSureYenilenir() {
        val ilk = KadroOrnekleri.bugun
        val o = oyuncular(ilk)[0]
        var gun by mutableStateOf(ilk)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalKadroVurgusu provides vurgu) {
                    val b = KadroOrnekleri.baglam(gun)
                    KadroBolumu(b)
                    secim = kadroSecimi(b)
                }
            }
        }
        kural.waitForIdle()
        satir(o.paket).performClick()
        kural.waitForIdle()
        // Dakika geçti: aynı uygulama bir dakika daha.
        gun = ilk.copy(kadro = ilk.kadro.map { if (it.paket == o.paket) it.copy(dk = it.dk + 1) else it })
        kural.waitForIdle()
        satir(o.paket).assertIsSelected()
        assertEquals(KadroMetni.sure(o.dk + 1), secim?.okuma?.substringAfter("bugün ")?.substringBefore(","))
    }

    @Test
    fun talkBackHerSatirTekDugum() {
        val b = KadroOrnekleri.baglam(KadroOrnekleri.uzunAdlar)
        kur(b)
        oyuncular(b.gun).forEach { o ->
            satir(o.paket).assertContentDescriptionEquals(KadroMetni.okunus(o))
            // Ad, süre ve baskı harfi ayrı ayrı okunmaz: satırın tek okunuşunda.
            val ayar = satir(o.paket).fetchSemanticsNode().config
            assertNull(ayar.getOrNull(SemanticsProperties.Text))
            assertTrue(ayar.contains(SemanticsProperties.Selected))
        }
        // Başlık TalkBack başlığıdır.
        assertTrue(kural.onNodeWithText("Kadro").fetchSemanticsNode().config.contains(SemanticsProperties.Heading))
    }

    @Test
    fun kalabalikGunBeseKirpilir() {
        val b = KadroOrnekleri.baglam(KadroOrnekleri.kalabalik)
        kur(b)
        assertTrue(b.gun.kadro.size > KadroHesap.SINIR)
        val gorunen = b.gun.kadro.map { it.paket }.distinct().filter {
            kural.onAllNodes(hasTestTag(kadroSatiriEtiketi(it))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(KadroHesap.SINIR, gorunen.size)
    }

    @Test
    fun bosKadroMetni() {
        kur(KadroOrnekleri.baglam(KadroOrnekleri.bos))
        kural.onNodeWithText(KadroMetni.bos(suruyor = true)).assertExists()
    }

    @Test
    fun girisGorunurOluncaOynar() {
        val b = KadroOrnekleri.baglam(girisOynasin = true, girisSaati = { 5_000L })
        lateinit var g: KadroGirisi
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalKadroVurgusu provides vurgu) {
                    Column(Modifier.verticalScroll(rememberScrollState()).testTag("kaydirma")) {
                        Spacer(Modifier.height(3_000.dp))
                        g = rememberKadroGirisi(b)
                        KadroBolumu(b, g)
                    }
                }
            }
        }
        kural.mainClock.advanceTimeBy(2_000)
        // Ekranın çok altında: oynamadı, bekliyor.
        assertTrue(g.oynasin)
        assertFalse(g.gorundu)
        assertEquals(0f, g.saat.value, 0f)

        // Kaydırma semantik eylemi canlandırmalıdır; saat dururken hiç bitmez. Saat yürüsün: kaydırma ve giriş biter.
        kural.mainClock.autoAdvance = true
        kural.onNodeWithTag("kaydirma").performScrollToNode(hasTestTag(KADRO_BOLUMU))
        kural.waitForIdle()
        assertTrue(g.gorundu)
        assertTrue(g.bitti)
    }

    @Test
    fun kagitOturmadanGirisBaslamaz() {
        var ms = 0L
        val b = KadroOrnekleri.baglam(girisOynasin = true, girisSaati = { ms })
        lateinit var g: KadroGirisi
        kural.mainClock.autoAdvance = false
        kur(b, giris = { g = it })
        kural.mainClock.advanceTimeBy(500)
        assertTrue(g.gorundu)
        assertEquals(0f, g.saat.value, 0f)
        ms = KadroHesap.KAGIT_OTURDU_MS
        kural.mainClock.advanceTimeBy(300)
        assertTrue(g.saat.value > 0f)
        kural.mainClock.autoAdvance = true
    }

    /** Gerçek simge yolu: uygulamanın kendi paketinin simgesi `PackageManager`'dan okunur; bilinmeyen paket `null`. */
    @Test
    fun simgePaketYoneticisindenOkunur() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val pm = ctx.packageManager
        UygulamaSimgeleri.temizle()
        KadroOrnekleri.ajandayiKur()
        val d = runCatching { pm.getApplicationIcon(KadroOrnekleri.AJANDA) }
        assertTrue("simge alınamadı: ${d.exceptionOrNull()}", d.isSuccess)
        val cizim = runCatching {
            val b = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
            d.getOrThrow().setBounds(0, 0, 64, 64)
            d.getOrThrow().draw(android.graphics.Canvas(b))
        }
        assertTrue("simge çizilemedi: ${cizim.exceptionOrNull()}", cizim.isSuccess)
        assertNotNull(UygulamaSimgeleri.oku(pm, KadroOrnekleri.AJANDA, 64))
        assertTrue(UygulamaSimgeleri.bak(KadroOrnekleri.AJANDA, 64) is androidx.compose.ui.graphics.ImageBitmap)
        assertNull(UygulamaSimgeleri.oku(pm, "com.kaldirilmis.oyun", 64))
        assertTrue(UygulamaSimgeleri.okunduMu("com.kaldirilmis.oyun"))
        assertNull(UygulamaSimgeleri.bak("com.kaldirilmis.oyun", 64))
    }

    @Test
    fun ilkSayfaDegilseSonHalinde() {
        lateinit var g: KadroGirisi
        kur(KadroOrnekleri.baglam(girisOynasin = false), giris = { g = it })
        assertFalse(g.oynasin)
        assertTrue(g.bitti)
    }

    @Test
    fun hareketAzaltildiysaSonHalinde() {
        lateinit var g: KadroGirisi
        kur(KadroOrnekleri.baglam(girisOynasin = true, girisSaati = { 5_000L }), hareket = SahneHareket(azalt = true), giris = { g = it })
        assertFalse(g.oynasin)
        assertTrue(g.bitti)
    }
}
