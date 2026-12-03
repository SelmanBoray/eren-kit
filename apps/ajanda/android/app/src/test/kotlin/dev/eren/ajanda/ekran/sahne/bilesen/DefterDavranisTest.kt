package dev.eren.ajanda.ekran.sahne.bilesen

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.cizim.GravurBellegi
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.cizim.gravurOrneklemi
import dev.eren.ajanda.ekran.sahne.kulis.LocalKapakArkaPlani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import kotlinx.coroutines.CoroutineDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs

/**
 * Defter bileşenlerinin hareket ve yükleme davranışı (gözden geçirme bulguları): tost değişirken fişin yerinde kalması,
 * plaka büyürken gravürün kaybolmaması.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class DefterDavranisTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    @After fun temizle() = GravurBellegi.bosalt()

    private fun ust(metin: String): Dp = kural.onNodeWithText(metin).getBoundsInRoot().top

    private fun kareler(n: Int) = repeat(n) { kural.mainClock.advanceTimeByFrame() }

    /**
     * Tost ekranda yokken 24 dp aşağıdan kayarak gelir; görünen tostun yerine yenisi gelince (iki işi art arda
     * tamamlamak) fiş bir kare bile aşağı sıçramaz, yerinde kalır (§6.12; `7e3c7e1`'deki davranış).
     */
    @Test
    fun yeniTostGelinceFisYerindeKalir() {
        val durum = TostDurumu()
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize()) {
                    TostAlani(durum, Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
                }
            }
        }
        kural.runOnUiThread { durum.goster("Birinci iş bitti", sure = 60_000) }
        kareler(3)
        val girerken = ust("Birinci iş bitti")
        kural.mainClock.advanceTimeBy(1_500)
        val yerinde = ust("Birinci iş bitti")
        // Duyarlılık: ölçüm kaymayı görüyor (ilk giriş aşağıdan).
        assertTrue("ilk tost aşağıdan kaymalı: $girerken / $yerinde", girerken - yerinde > 8.dp)

        kural.runOnUiThread { durum.goster("İkinci iş bitti", sure = 60_000) }
        var olculen = 0
        for (kare in 1..8) {
            kareler(1)
            // Yeni metin bir iki kare sonra çizilir; o ana dek eski fiş yerindedir.
            if (kural.onAllNodesWithText("İkinci iş bitti").fetchSemanticsNodes().isEmpty()) continue
            val simdi = ust("İkinci iş bitti")
            assertTrue("kare $kare: fiş sıçradı ($simdi, yerinde $yerinde)", abs((simdi - yerinde).value) < 1f)
            olculen++
        }
        assertTrue("yeni tost en az dört karede ölçülmeli: $olculen", olculen >= 4)
    }

    /** Arka plan çözümü elle yürütülür: [calistir] çağrılana dek sıradaki işler bekler. */
    private class BekleyenDagitici : CoroutineDispatcher() {
        private val isler = ArrayDeque<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            synchronized(isler) { isler.addLast(block) }
        }
        fun calistir(): Int {
            var n = 0
            while (true) {
                val r = synchronized(isler) { isler.removeFirstOrNull() } ?: return n
                r.run()
                n++
            }
        }
    }

    /** Pencerenin koyu (mürekkepli) piksel sayısı; zemin beyaz. */
    private fun murekkepli(): Int {
        var n = 0
        kural.runOnUiThread {
            val v = kural.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            n = px.count { p -> ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)) < 3 * 128 }
        }
        return n
    }

    /**
     * Bileşen yaşarken plaka büyür (bölünmüş ekranda pencere genişler): yeni (keskin) çözüm arka planda bitene dek
     * eldeki çözüm görünmeye devam eder; plaka bir an bile boş kâğıt kalmaz. Keskini gelince o çizilir.
     */
    @Test
    fun plakaBuyuyunceEldekiGravurGorunurKalir() {
        GravurBellegi.bosalt()
        val dagitici = BekleyenDagitici()
        var en by mutableStateOf(120.dp)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                CompositionLocalProvider(LocalKapakArkaPlani provides dagitici) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        Box(Modifier.size(en, en * 2 / 3)) {
                            GravurPlakasi("araba", PlakaDurumu(boyama = 1f, murekkep = Color.Black))
                        }
                    }
                }
            }
        }
        kural.waitForIdle()
        // xhdpi: 120 dp (240 × 160 px) → 1/4; 200 dp (400 × 266 px) → 1/2; 400 dp (ekrana sığan 720 × 533 px) → 1/1.
        assertEquals(4, gravurOrneklemi(240, 160, pul = false))
        assertEquals(2, gravurOrneklemi(400, 266, pul = false))
        assertEquals(1, gravurOrneklemi(720, 533, pul = false))
        assertEquals("çözülmeden önce boş kâğıt", 0, murekkepli())

        assertTrue(dagitici.calistir() > 0)
        kural.waitForIdle()
        val kucuk = murekkepli()
        assertTrue("küçük plaka çizilmeli: $kucuk", kucuk > 200)

        // Pencere büyür (1/2 çözülür), küçülür (bellekteki 1/2 hemen çizilir), yeniden ve daha çok büyür: 1/1 bellekte
        // yok, arka planda yeni bir çözüm başlar.
        en = 200.dp
        kural.waitForIdle()
        assertTrue(dagitici.calistir() > 0)
        kural.waitForIdle()
        en = 120.dp
        kural.waitForIdle()
        assertTrue("küçülünce bellekteki çözüm: $kucuk", murekkepli() > 200)
        en = 400.dp
        kural.waitForIdle()
        val beklerken = murekkepli()
        assertTrue("keskin çözüm beklenirken eldeki gravür görünmeli: $beklerken", beklerken > kucuk)

        assertTrue("büyük plakanın çözümü arka planda bekliyor olmalı", dagitici.calistir() > 0)
        kural.waitForIdle()
        val keskin = murekkepli()
        assertTrue("keskin gravür çizilmeli: $keskin", keskin > kucuk)
        assertNotEquals("keskin çözüm kaba çözümün yerini almalı", beklerken, keskin)
    }
}
