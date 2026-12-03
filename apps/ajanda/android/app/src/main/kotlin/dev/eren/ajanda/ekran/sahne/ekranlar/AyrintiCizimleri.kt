package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.BaglantiTuru

/**
 * Ayrıntının küçük simgeleri: temanın simge takımıyla aynı dil (24 birim ızgara, yuvarlak uçlu tek kalınlık çizgi).
 * Tema dosyasına dokunmamak için burada; takıma alınırsa `Simgeler`'e taşınır.
 */
internal object AyrintiSimgeleri {
    private fun cizgi(ad: String, vararg yollar: String, kalinlik: Float = 1.8f): ImageVector =
        ImageVector.Builder(name = ad, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                for (y in yollar) {
                    addPath(
                        pathData = addPathNodes(y),
                        fill = null,
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = kalinlik,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
            }.build()

    val Kalem = cizgi("kalem", "M14.5 5.5l4 4L9 19H5v-4l9.5-9.5zM12.5 7.5l4 4")
    val Konum = cizgi("konum", "M12 21s-6.5-6-6.5-11a6.5 6.5 0 0 1 13 0c0 5-6.5 11-6.5 11z", "M14.4 10a2.4 2.4 0 1 1-4.8 0 2.4 2.4 0 0 1 4.8 0z")
    val Fotograf = cizgi("fotograf", "M4 7.5h3l1.5-2h7l1.5 2h3v11H4z", "M15.3 13a3.3 3.3 0 1 1-6.6 0 3.3 3.3 0 0 1 6.6 0z")
    val Esitle = cizgi("esitle", "M5 10a7 7 0 0 1 12.5-3.5M19 14a7 7 0 0 1-12.5 3.5", "M17.5 3.5v3h-3M6.5 20.5v-3h3")
    val Uyari = cizgi("uyari", "M12 4l9 16H3l9-16z", "M12 10v4.5M12 17.4v.1")
}

/**
 * Bölge kartının küçük harita resmi (SAHNE.md §3.7 varış kartı, §11: gerçek harita değil, çizim): kâğıt üstüne mürekkep
 * kipte (DEFTER.md §6.5; harita gravürü aşama 2'nin konu listesinde yok). Varış işaretinin halkası durağandır: döngüsel
 * hareketler gravürle birlikte kalktı (§3.5, §7.1).
 */
@Composable
internal fun HaritaResmi(modifier: Modifier = Modifier, halka: Boolean = true) {
    val t = murekkepTakimi()
    Canvas(modifier) {
        haritaCiz(t)
        val merkez = Offset(size.width * 0.52f, size.height * 0.5f)
        val r = size.minDimension * 0.16f
        if (halka) drawCircle(t.figur.copy(alpha = 0.55f), radius = r, center = merkez, style = Stroke(1.5.dp.toPx()))
        drawCircle(t.koyuAyrinti, radius = r * 0.55f, center = merkez)
        drawCircle(t.acikAyrinti, radius = r * 0.22f, center = merkez)
    }
}

/** Harita ve bağlantı çizimlerinin mürekkep takımı: zemin `kagitKart`, çizgi `murekkep`, açık yer `kagit`. */
private class MurekkepTakimi(val zemin: Color, val figur: Color, val koyuAyrinti: Color, val acikAyrinti: Color)

@Composable
private fun murekkepTakimi(): MurekkepTakimi {
    val d = Sahne.defter
    return remember(d) { MurekkepTakimi(d.kagitKart, d.murekkep, d.murekkep, d.kagit) }
}

private fun DrawScope.haritaCiz(takim: MurekkepTakimi) {
    val w = size.width
    val h = size.height
    drawRect(takim.acikAyrinti)
    val blok = takim.figur.copy(alpha = 0.22f)
    drawRoundRect(blok, Offset(w * 0.06f, h * 0.08f), Size(w * 0.30f, h * 0.30f), CornerRadius(w * 0.04f))
    drawRoundRect(blok, Offset(w * 0.64f, h * 0.62f), Size(w * 0.30f, h * 0.30f), CornerRadius(w * 0.04f))
    drawRoundRect(blok, Offset(w * 0.06f, h * 0.66f), Size(w * 0.22f, h * 0.26f), CornerRadius(w * 0.04f))
    val yol = takim.figur.copy(alpha = 0.55f)
    val k = (w * 0.07f).coerceAtLeast(2f)
    drawLine(yol, Offset(0f, h * 0.5f), Offset(w, h * 0.42f), k, StrokeCap.Butt)
    drawLine(yol, Offset(w * 0.46f, 0f), Offset(w * 0.58f, h), k, StrokeCap.Butt)
    drawLine(yol.copy(alpha = 0.35f), Offset(w * 0.0f, h * 0.05f), Offset(w * 0.9f, h * 0.98f), k * 0.6f, StrokeCap.Butt)
}

/** Bağlantı kartının küçük resmi: türüne göre harita, belge ya da sayfa çizimi; mürekkep kipte (DEFTER.md §6.5). */
@Composable
internal fun BaglantiResmi(tur: BaglantiTuru, modifier: Modifier = Modifier) {
    val takim = murekkepTakimi()
    when (tur) {
        BaglantiTuru.HARITA -> Canvas(modifier) {
            haritaCiz(takim)
            val m = Offset(size.width * 0.52f, size.height * 0.46f)
            val r = size.minDimension * 0.13f
            val p = Path().apply {
                moveTo(m.x, m.y + r * 2.1f)
                cubicTo(m.x - r * 1.6f, m.y + r * 0.4f, m.x - r, m.y - r * 1.2f, m.x, m.y - r * 1.2f)
                cubicTo(m.x + r, m.y - r * 1.2f, m.x + r * 1.6f, m.y + r * 0.4f, m.x, m.y + r * 2.1f)
                close()
            }
            drawPath(p, takim.koyuAyrinti)
            drawCircle(takim.acikAyrinti, radius = r * 0.42f, center = Offset(m.x, m.y - r * 0.1f))
        }
        BaglantiTuru.BELGE -> Canvas(modifier) {
            val w = size.width
            val h = size.height
            drawRect(takim.zemin)
            val sol = w * 0.30f
            val ust = h * 0.14f
            val en = w * 0.40f
            val boy = h * 0.72f
            val kat = en * 0.28f
            val sayfa = Path().apply {
                moveTo(sol, ust)
                lineTo(sol + en - kat, ust)
                lineTo(sol + en, ust + kat)
                lineTo(sol + en, ust + boy)
                lineTo(sol, ust + boy)
                close()
            }
            drawPath(sayfa, takim.acikAyrinti)
            drawPath(Path().apply { moveTo(sol + en - kat, ust); lineTo(sol + en - kat, ust + kat); lineTo(sol + en, ust + kat); close() }, takim.figur.copy(alpha = 0.5f))
            val k = (h * 0.035f).coerceAtLeast(1.5f)
            for (i in 0 until 4) {
                val y = ust + boy * (0.36f + i * 0.14f)
                drawLine(takim.koyuAyrinti.copy(alpha = 0.55f), Offset(sol + en * 0.16f, y), Offset(sol + en * (if (i == 3) 0.55f else 0.84f), y), k, StrokeCap.Round)
            }
        }
        BaglantiTuru.SAYFA -> Canvas(modifier) {
            val w = size.width
            val h = size.height
            drawRect(takim.zemin)
            val sol = w * 0.16f
            val ust = h * 0.16f
            val en = w * 0.68f
            val boy = h * 0.68f
            val r = CornerRadius(w * 0.04f)
            drawRoundRect(takim.acikAyrinti, Offset(sol, ust), Size(en, boy), r)
            drawRoundRect(takim.figur.copy(alpha = 0.55f), Offset(sol, ust), Size(en, boy * 0.2f), r)
            for (i in 0 until 3) drawCircle(takim.acikAyrinti, radius = boy * 0.04f, center = Offset(sol + en * (0.08f + i * 0.07f), ust + boy * 0.1f))
            drawRoundRect(takim.figur.copy(alpha = 0.35f), Offset(sol + en * 0.08f, ust + boy * 0.32f), Size(en * 0.38f, boy * 0.5f), CornerRadius(w * 0.02f))
            val k = (h * 0.035f).coerceAtLeast(1.5f)
            for (i in 0 until 3) {
                val y = ust + boy * (0.38f + i * 0.17f)
                drawLine(takim.koyuAyrinti.copy(alpha = 0.5f), Offset(sol + en * 0.54f, y), Offset(sol + en * 0.9f, y), k, StrokeCap.Round)
            }
        }
    }
}
