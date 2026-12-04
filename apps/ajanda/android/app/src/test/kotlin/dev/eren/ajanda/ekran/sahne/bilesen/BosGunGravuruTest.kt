package dev.eren.ajanda.ekran.sahne.bilesen

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Boş günün gravürü (KULIS.md §14.5): kâğıt kartta *On Stage I*, altında "Sahne bugün senin."
 *
 * Bugün ekranının başı ve Bitenler'i taklit eden bir sayfada çizilir (Bugün ekranına bağlanması ayrı iş): açık, koyu,
 * büyük yazı ve küçük ekran. Kart ekrana sığar, söz okunur, gravür çizilir (kartın içinde mürekkep ve kâğıt tonları),
 * koyu temada negatife dönmez.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.bilesen.BosGunGravuruTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class BosGunGravuruTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    @OptIn(ExperimentalLayoutApi::class)
    private fun ciz(koyu: Boolean, bitenli: Boolean) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Column(
                    Modifier.fillMaxSize().background(Sahne.renk.zemin).sahneGreni().padding(start = 16.dp, end = 16.dp, top = 40.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Metin("Perşembe, 12 Mart", stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                    Metin("Bugünlük bu kadar.", stil = Sahne.yazi.gunBasligi)
                    Metin(
                        if (bitenli) "4 iş bitti." else "Yeni bir şey eklemek için artıya dokun.",
                        stil = Sahne.yazi.govde, renk = Sahne.renk.soluk,
                    )
                    BosGunGravuru()
                    if (bitenli) {
                        Metin("Bitenler · 4", stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk, modifier = Modifier.padding(top = 12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            BitenHapi("Formu imzala", LevhaRengi.CAM, {}, saat = "09:12")
                            BitenHapi("Vitamin", LevhaRengi.GOK, {})
                            BitenHapi("Kahve molası", LevhaRengi.HARDAL, {}, saat = "10:41")
                            BitenHapi("Kargo teslimi", LevhaRengi.DOMATES, {}, saat = "14:28")
                        }
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun goruntu(): Bitmap {
        lateinit var b: Bitmap
        kural.runOnUiThread {
            val v = kural.activity.window.decorView
            b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
        }
        return b
    }

    /** Kartın ortasındaki (baskının içi) en koyu ve en açık parlaklık. */
    private fun baskiTonlari(): Pair<Int, Int> {
        val k = kural.onNodeWithTag(BOS_GUN_KARTI).fetchSemanticsNode().boundsInRoot
        val b = goruntu()
        var enAz = 255
        var enCok = 0
        val pay = k.width * 0.15f
        var y = (k.top + pay).toInt()
        while (y < (k.bottom - pay).toInt()) {
            var x = (k.left + pay).toInt()
            while (x < (k.right - pay).toInt()) {
                val p = b.getPixel(x, y)
                val l = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
                if (l < enAz) enAz = l
                if (l > enCok) enCok = l
                x += 2
            }
            y += 2
        }
        return enAz to enCok
    }

    private fun sigar() {
        val en = kural.onRoot().fetchSemanticsNode().size.width
        val kart = kural.onNodeWithTag(BOS_GUN_KARTI).assertIsDisplayed().fetchSemanticsNode()
        val d = kural.density.density
        assertEquals("kart eni 200 dp", 200f * d, kart.size.width.toFloat(), 1.5f)
        assertEquals("kart ortada", en / 2f, kart.boundsInRoot.center.x, 2f)
        val soz = kural.onNodeWithText(BOS_GUN_SOZU).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("söz kartın altında: $soz / ${kart.boundsInRoot}", soz.top >= kart.boundsInRoot.bottom)
        assertTrue("söz ekrana sığar: $soz", soz.left >= 0f && soz.right <= en)
    }

    @Test
    fun acik() {
        ciz(koyu = false, bitenli = false)
        sigar()
        val (enKoyu, enAcik) = baskiTonlari()
        assertTrue("mürekkep ($enKoyu) ve kâğıt ($enAcik) tonları", enKoyu < 80 && enAcik > 170)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_acik.png")
    }

    @Config(qualifiers = "+night")
    @Test
    fun koyu() {
        ciz(koyu = true, bitenli = false)
        sigar()
        // Negatife dönmez: mürekkep koyu, kâğıt açık kalır; parlaklık iner (×0.82).
        val (enKoyu, enAcik) = baskiTonlari()
        assertTrue("mürekkep ($enKoyu) ve kâğıt ($enAcik) tonları", enKoyu < 65 && enAcik in 130..185)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_koyu.png")
    }

    @Test
    fun bitenliAcik() {
        ciz(koyu = false, bitenli = true)
        sigar()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_bitenli_acik.png")
    }

    @Config(qualifiers = "+night")
    @Test
    fun bitenliKoyu() {
        ciz(koyu = true, bitenli = true)
        sigar()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_bitenli_koyu.png")
    }

    @Config(fontScale = 2f)
    @Test
    fun buyukYazi() {
        ciz(koyu = false, bitenli = false)
        sigar()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_buyuk_yazi.png")
    }

    @Config(qualifiers = KUCUK, fontScale = 1.3f)
    @Test
    fun kucukEkran() {
        ciz(koyu = false, bitenli = false)
        val en = kural.onRoot().fetchSemanticsNode().size.width
        val kart = kural.onNodeWithTag(BOS_GUN_KARTI).fetchSemanticsNode().boundsInRoot
        assertTrue("kart ekrana sığar: $kart", kart.left >= 0f && kart.right <= en)
        val soz = kural.onNodeWithText(BOS_GUN_SOZU).fetchSemanticsNode().boundsInRoot
        assertTrue("söz ekrana sığar: $soz", soz.left >= 0f && soz.right <= en)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/bos_gun_gravuru_kucuk_ekran.png")
    }

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
