package dev.eren.ajanda.ek

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

/**
 * [EkGorseli]'nin durumları ve görüntüsü.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ek.EkGorseliTest"
 * Doğrula: gradlew verifyRoborazziDebug --tests "dev.eren.ajanda.ek.EkGorseliTest"
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h780dp-port-xhdpi")
class EkGorseliTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var depo: DosyaEkDeposu

    @Before
    fun kur() {
        EkGorselOnbellegi.temizle()
        depo = DosyaEkDeposu(File(context.filesDir, "ekler").apply { deleteRecursively() }, context.contentResolver)
        val manzara = manzaraJpeg()
        depo.yerlestir(VAR, manzara, DosyaEkDeposu.sha256(manzara))
        val cop = Random(5).nextBytes(3000)
        depo.yerlestir(BOZUK, cop, DosyaEkDeposu.sha256(cop))
    }

    /** Elle çizilmiş, kişisel olmayan bir "fotoğraf": gökyüzü, güneş, iki tepe. */
    private fun manzaraJpeg(): ByteArray {
        val w = 1600
        val h = 1200
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.7f, 0xFF7FB7E6.toInt(), 0xFFF6D7A7.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = 0xFFFFC83D.toInt()
        c.drawCircle(w * 0.70f, h * 0.36f, h * 0.11f, p)
        p.color = 0xFF2F6B4F.toInt()
        c.drawPath(Path().apply { moveTo(0f, h * 0.72f); quadTo(w * 0.30f, h * 0.48f, w * 0.62f, h * 0.74f); lineTo(w.toFloat(), h.toFloat()); lineTo(0f, h.toFloat()); close() }, p)
        p.color = 0xFF1E4A37.toInt()
        c.drawPath(Path().apply { moveTo(w * 0.35f, h.toFloat()); quadTo(w * 0.75f, h * 0.58f, w.toFloat(), h * 0.70f); lineTo(w.toFloat(), h.toFloat()); close() }, p)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    private fun durumdaki(ad: String) =
        kural.onAllNodes(SemanticsMatcher.expectValue(EkGorselDurumAnahtari, ad), useUnmergedTree = true).fetchSemanticsNodes()

    private fun bekle(ad: String, adet: Int) = kural.waitUntil(timeoutMillis = 10_000) { durumdaki(ad).size == adet }

    @Composable
    private fun Pano() {
        val kose = RoundedCornerShape(20.dp)
        val kucukKose = RoundedCornerShape(16.dp)
        Column(
            Modifier.fillMaxSize().background(Sahne.renk.zemin).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            @Composable
            fun Satir(baslik: String, buyuk: @Composable (Modifier) -> Unit, kucuk: @Composable (Modifier) -> Unit) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Metin(baslik, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
                        buyuk(Modifier.width(208.dp).aspectRatio(4f / 3f).clip(kose))
                        kucuk(Modifier.size(64.dp).clip(kucukKose))
                    }
                }
            }
            Satir("Dosya var", { EkGorseli(VAR, "Fotoğraf 1", it) }, { EkGorseli(VAR, null, it) })
            Satir("Yükleniyor", { EkGorseliIcerik(EkGorselDurumu.Yukleniyor, "Fotoğraf 1", true, it) }, { EkGorseliIcerik(EkGorselDurumu.Yukleniyor, null, true, it) })
            Satir("Bu cihazda değil", { EkGorseli(YOK, "Fotoğraf 2", it) }, { EkGorseli(YOK, null, it) })
            Satir("Açılamadı", { EkGorseli(BOZUK, "Fotoğraf 3", it) }, { EkGorseli(BOZUK, null, it) })
        }
    }

    private fun goruntu(koyu: Boolean, ad: String) {
        kural.setContent {
            CompositionLocalProvider(LocalEkDeposu provides depo) {
                SahneTema(koyu = koyu, hareket = SahneHareket.Tam) { Pano() }
            }
        }
        bekle("hazir", 2)
        bekle("yok", 2)
        bekle("bozuk", 2)
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/ek/$ad.png")
    }

    @Test
    fun goruntuAcik() = goruntu(koyu = false, ad = "ek_gorseli_acik")

    @Test
    fun goruntuKoyu() = goruntu(koyu = true, ad = "ek_gorseli_koyu")

    /** Dosya yokken "bu cihazda değil"; sonradan gelince (eşitleme) kendiliğinden görünür; silinince geri döner. */
    @Test
    fun dosyaGelinceVeSilinceKendiligindenGuncellenir() {
        kural.setContent {
            CompositionLocalProvider(LocalEkDeposu provides depo) {
                SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                    EkGorseli(GELECEK, "Fotoğraf", Modifier.size(120.dp, 90.dp))
                }
            }
        }
        bekle("yok", 1)
        val okunan = durumdaki("yok").single().config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("Fotoğraf, bu cihazda değil"), okunan)

        val veri = manzaraJpeg()
        depo.yerlestir(GELECEK, veri, DosyaEkDeposu.sha256(veri))
        bekle("hazir", 1)

        depo.sil(GELECEK)
        bekle("yok", 1)
    }

    /** Önbellekteki görsel ilk karede çizilir: kaydırıp geri gelince yer tutucu görünmez, dosya yeniden okunmaz. */
    @Test
    fun onbellektekiIlkKaredeHazir() {
        var goster by mutableStateOf(true)
        kural.setContent {
            CompositionLocalProvider(LocalEkDeposu provides depo) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    if (goster) EkGorseli(VAR, null, Modifier.size(160.dp, 120.dp))
                }
            }
        }
        bekle("hazir", 1)
        val girdi = EkGorselOnbellegi.bul(VAR)!!
        // 160×120 dp, xhdpi (×2) = 320×240 px kutu; 1600×1200 dosya alt örnekleme + ölçekle kutu boyuna iner.
        assertTrue("önbellekte ${girdi.genislik}×${girdi.yukseklik}", girdi.genislik in 320..400 && girdi.yukseklik in 240..300)

        // Dosyayı depoyu atlayarak sil: görsel yeniden okunmaya kalkarsa "yok"a düşer.
        File(depo.dizin, VAR).delete()
        kural.runOnIdle { goster = false }
        kural.waitForIdle()
        assertEquals(0, durumdaki("hazir").size)
        kural.runOnIdle { goster = true }
        kural.waitForIdle()
        assertEquals(1, durumdaki("hazir").size)
        assertEquals(0, durumdaki("yukleniyor").size)
        Thread.sleep(300)
        kural.waitForIdle()
        assertEquals(1, durumdaki("hazir").size)
    }

    @Test
    fun hareketAzaltilincaSolmaYok() {
        assertTrue(belirmeEgrisi(SahneHareket.Azaltilmis) is SnapSpec)
        assertTrue(belirmeEgrisi(SahneHareket.Tam) is TweenSpec)
    }

    private companion object {
        const val VAR = "e_ornek_manzara"
        const val YOK = "e_baska_cihazda"
        const val BOZUK = "e_bozuk_dosya"
        const val GELECEK = "e_sonra_gelecek"
    }
}
