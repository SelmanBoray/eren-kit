package dev.eren.ajanda.ekran.sahne.cizim

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Gravür takımı ve belleği (DEFTER.md §8.2, §12.2 G2a, §14): anahtar eşleşmesi, çözüm, sınır kutusu, örneklem ve
 * belleğin sınırı.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class GravurBellegiTest {
    private val kaynaklar get() = ApplicationProvider.getApplicationContext<Application>().resources

    @After fun temizle() = GravurBellegi.bosalt()

    @Test
    fun yirmiDokuzAnahtarinHepsininGravuruVar() {
        assertEquals(29, CizimOnerisi.ANAHTARLAR.size)
        assertEquals(CizimOnerisi.ANAHTARLAR.toSet(), GravurTakimi.ANAHTARLAR)
        CizimOnerisi.ANAHTARLAR.forEach { assertEquals(it, GravurTakimi.gravurAnahtari(it)) }
        assertEquals("genel", GravurTakimi.gravurAnahtari(null))
        assertEquals("genel", GravurTakimi.gravurAnahtari("yok_boyle_bir_sey"))
    }

    @Test
    fun hepsiCozuluyorVeNesneOrtada() {
        CizimOnerisi.ANAHTARLAR.forEach { a ->
            val g = GravurBellegi.coz(kaynaklar, a, 4)
            assertEquals(a, GRAVUR_ENI / 4, g.resim.width)
            assertEquals(a, GRAVUR_BOYU / 4, g.resim.height)
            val k = g.kutu
            // §8.2: nesne ortada, uzun kenarı tuvalin %78'i kadar, kenarlara 48 px'ten (%5) yakın değil.
            assertTrue("$a kutu $k", k.left > 0.02f && k.top > 0.02f && k.right < 0.98f && k.bottom < 0.98f)
            assertTrue("$a kutu $k", k.width > 0.2f || k.height > 0.2f)
            assertTrue("$a merkez $k", kotlin.math.abs(k.center.x - 0.5f) < 0.08f && kotlin.math.abs(k.center.y - 0.5f) < 0.08f)
        }
    }

    @Test
    fun bellekEnCokOnIkiGorselTutar() {
        CizimOnerisi.ANAHTARLAR.forEach { GravurBellegi.coz(kaynaklar, it, 1) }
        assertEquals(GravurBellegi.EN_COK, GravurBellegi.sayi)
        // RGB_565: 960 × 640 × 2 bayt; on iki görsel ≈ 14,7 MB.
        assertEquals(12L * GRAVUR_ENI * GRAVUR_BOYU * 2, GravurBellegi.toplamBayt)
    }

    @Test
    fun keskinCozumVarkenIkinciKezCozulmez() {
        val once = GravurBellegi.cozumSayisi
        GravurBellegi.coz(kaynaklar, "kahve", 1)
        val pul = GravurBellegi.coz(kaynaklar, "kahve", 4)
        assertEquals(1, pul.orneklem)
        assertEquals(once + 1, GravurBellegi.cozumSayisi)
    }

    @Test
    fun orneklemCizilenBoyutaGore() {
        // 44 dp pul: xhdpi 88 px, xxhdpi 132 px → 1/4 (240 × 160; 76 KB).
        assertEquals(4, gravurOrneklemi(88, 88, pul = true))
        assertEquals(4, gravurOrneklemi(132, 132, pul = true))
        // Kare kartın plakası (~140 × 95 dp) xxhdpi: 420 × 285 px → 1/2.
        assertEquals(2, gravurOrneklemi(420, 285, pul = false))
        // Büyük kartın plakası (~300 × 150 dp) xxhdpi: 900 × 450 px → 1/1.
        assertEquals(1, gravurOrneklemi(900, 450, pul = false))
        val pul = GravurBellegi.coz(kaynaklar, "araba", gravurOrneklemi(132, 132, pul = true))
        assertEquals(240 * 160 * 2, pul.bayt)
    }
}
