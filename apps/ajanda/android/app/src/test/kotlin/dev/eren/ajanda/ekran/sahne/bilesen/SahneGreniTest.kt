package dev.eren.ajanda.ekran.sahne.bilesen

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.sahteDepo
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneRenkleri
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Sahne zemininin kâğıt greni (KULIS.md §14.2), piksel ölçümüyle:
 * - Duvar dokunur ama rengi kaymaz: açık temada hiçbir piksel zeminden açık değil, en koyusu sınırlı, ortalama
 *   beyaza yakın (yüzey rengi #F1F1F3'ten belirgin açık); koyu temada hiçbir piksel zeminden koyu değil, en açığı
 *   sınırlı, ortalama zemine yakın.
 * - Üstündeki düz yüzey gren almaz (tek renk).
 * - Kökte: Bugün, Takvim ve Tarihsizler'in kenar payı (her zaman duvar) dokuludur.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneGreniTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun goruntu(): Bitmap {
        lateinit var b: Bitmap
        kural.runOnUiThread {
            val v = kural.activity.window.decorView
            b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
        }
        return b
    }

    private class Olcum(val enAz: Int, val enCok: Int, val ortalama: Double, val farkliRenk: Int)

    /** Bölgenin yeşil kanal ölçümü (zemin ve gren nötr gridir; koyu zeminde mavi 3 ton fazladır, yeşil temsil eder). */
    private fun olc(b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Olcum {
        var enAz = 255
        var enCok = 0
        var toplam = 0L
        val renkler = HashSet<Int>()
        for (y in y0 until y1) for (x in x0 until x1) {
            val p = b.getPixel(x, y)
            val g = Color.green(p)
            if (g < enAz) enAz = g
            if (g > enCok) enCok = g
            toplam += g
            renkler += p
        }
        return Olcum(enAz, enCok, toplam.toDouble() / ((x1 - x0) * (y1 - y0)), renkler.size)
    }

    private fun duvarVeYuzey(koyu: Boolean): Pair<Olcum, Olcum> {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin).sahneGreni()) {
                    Box(Modifier.fillMaxWidth().height(200.dp).background(Sahne.renk.yuz))
                }
            }
        }
        kural.waitForIdle()
        val b = goruntu()
        val d = kural.density.density
        val yuzeyAlti = (200 * d).toInt()
        return olc(b, 0, yuzeyAlti + 4, b.width, b.height) to olc(b, 0, 0, b.width, yuzeyAlti - 4)
    }

    @Test
    fun acikTemadaDuvarDokunurRengiKaymazYuzeyGrensiz() {
        val (duvar, yuzey) = duvarVeYuzey(koyu = false)
        assertEquals("gren yalnız koyulaştırır", 255, duvar.enCok)
        assertTrue("doku görünür (en koyu ${duvar.enAz}, ${duvar.farkliRenk} renk)", duvar.enAz <= 250 && duvar.farkliRenk >= 6)
        assertTrue("en koyu lif sınırlı: ${duvar.enAz}", duvar.enAz >= 232)
        assertTrue("duvar beyaz kalır: ortalama ${duvar.ortalama}", duvar.ortalama >= 251.5)
        val yuzeyRengi = SahneRenkleri.Acik.yuz.toArgb()
        assertTrue("duvar yüzeyden (${Color.green(yuzeyRengi)}) belirgin açık", duvar.ortalama - Color.green(yuzeyRengi) >= 9)
        assertEquals("yüzey gren almaz", 1, yuzey.farkliRenk)
        assertEquals(Color.green(yuzeyRengi), yuzey.enAz)
    }

    @Config(qualifiers = "+night")
    @Test
    fun koyuTemadaDuvarDokunurRengiKaymazYuzeyGrensiz() {
        val (duvar, yuzey) = duvarVeYuzey(koyu = true)
        val zemin = Color.green(SahneRenkleri.Koyu.zemin.toArgb())
        val yuzeyRengi = Color.green(SahneRenkleri.Koyu.yuz.toArgb())
        assertEquals("gren yalnız aydınlatır", zemin, duvar.enAz)
        assertTrue("doku görünür (en açık ${duvar.enCok}, ${duvar.farkliRenk} renk)", duvar.enCok >= zemin + 4 && duvar.farkliRenk >= 5)
        assertTrue("en açık lif sınırlı: ${duvar.enCok}", duvar.enCok <= zemin + 20)
        assertTrue("duvar koyu kalır: ortalama ${duvar.ortalama}", duvar.ortalama <= zemin + 2.5)
        assertTrue("duvar yüzeyden ($yuzeyRengi) belirgin koyu", yuzeyRengi - duvar.ortalama >= 11)
        assertEquals("yüzey gren almaz", 1, yuzey.farkliRenk)
    }

    /** Sayfanın sol kenar payı (16 dp; içerik girmez) üç sekmede de dokulu duvardır. */
    private fun kenarPayi(sekme: Hedef.Sekme): Olcum {
        val depo = sahteDepo(BugunCekirdegi()).also { it.acilisOynadi = true; it.basla() }
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                SahneKok(bugun = GUN, gezgin = rememberGezgin(sekme), bugunDeposu = depo)
            }
        }
        kural.waitForIdle()
        val b = goruntu()
        val d = kural.density.density
        return olc(b, 1, (120 * d).toInt(), (6 * d).toInt(), (560 * d).toInt())
    }

    @Test fun bugunZeminiDokulu() = kenarPayi(Hedef.Sekme.BUGUN).let { assertTrue("${it.enAz}, ${it.farkliRenk}", it.enAz in 232..250 && it.enCok == 255) }
    @Test fun takvimZeminiDokulu() = kenarPayi(Hedef.Sekme.TAKVIM).let { assertTrue("${it.enAz}, ${it.farkliRenk}", it.enAz in 232..250 && it.enCok == 255) }
    @Test fun tarihsizlerZeminiDokulu() = kenarPayi(Hedef.Sekme.TARIHSIZ).let { assertTrue("${it.enAz}, ${it.farkliRenk}", it.enAz in 232..250 && it.enCok == 255) }
}
