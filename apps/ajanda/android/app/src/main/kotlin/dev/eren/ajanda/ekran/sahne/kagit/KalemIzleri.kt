package dev.eren.ajanda.ekran.sahne.kagit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.kalemIzi
import dev.eren.ajanda.ekran.sahne.tema.yazilis

/*
 * Kalem izleri (Ezber sayfası; kâğıt malzemesi, KULIS.md §1.1): kodla çizilen el çizimi işaretler. Titreklik **sabit**
 * bir yoldan gelir: yol, [tohum]'dan (öğe kimliği) türeyen küçük sapmalarla bir kez kurulur ve boyut değişmedikçe
 * önbellekte kalır (`drawWithCache`). Her açılışta aynı.
 *
 * Çizilişi [KalemIzi] taşır ([rememberKalemIzi]): `ilerleme` yolun çizilmiş oranı, `saydamlik` rengin görünürlüğü.
 * İkisi de çizim evresinde okunur. Hareket azaltılmışsa iz anında tam çizilir ve silinir (SAHNE.md §6).
 *
 * | İz | Ölçü | Kullanım |
 * |---|---|---|
 * | [ElTiki] | 22 dp, 2.6 dp, yuvarlak uç | `yazilis` ile çizilen tik |
 * | [Centik] | 1.5 × 10 dp dikey | çetele |
 */

/** Bir kalem izinin anlık hâli. Değerler çizim evresinde okunmalıdır. */
@Stable
interface KalemIzi {
    /** Yolun çizilmiş oranı, 0..1. */
    val ilerleme: Float

    /** Rengin görünürlüğü, 0..1. */
    val saydamlik: Float

    /** Tam çizili, hareketsiz iz (durağan kullanım ve önizleme). */
    object Tam : KalemIzi {
        override val ilerleme = 1f
        override val saydamlik = 1f
    }
}

@Stable
private class CanliKalemIzi(cizili: Boolean) : KalemIzi {
    val yol = Animatable(if (cizili) 1f else 0f)
    val renk = Animatable(if (cizili) 1f else 0f)
    override val ilerleme get() = yol.value
    override val saydamlik get() = renk.value
}

/**
 * [cizili] olunca iz çizilir, değilse silinir (160 ms solarak). İlk bileşimde [cizili] ise hareketsiz tam çizili gelir
 * (geri dönülen ekran yeniden çizim yapmasın). [yazilis]: tik ve üstü çizgi Kulis'in `yazilis` (280 ms) hareketiyle,
 * ötekiler `kalemIzi` (220 ms). [gecikmeMs] kademeli çizim için.
 */
@Composable
fun rememberKalemIzi(cizili: Boolean, yazilis: Boolean = false, gecikmeMs: Int = 0): KalemIzi {
    val hareket = Sahne.hareket
    val iz = remember { CanliKalemIzi(cizili) }
    LaunchedEffect(cizili, hareket.azalt) { iz.yuru(cizili, hareket, yazilis, gecikmeMs) }
    return iz
}

private suspend fun CanliKalemIzi.yuru(cizili: Boolean, hareket: SahneHareket, yazilis: Boolean, gecikmeMs: Int) {
    if (cizili) {
        if (yol.value >= 1f && renk.value >= 1f) return
        if (hareket.azalt) {
            // Anında tam çizili (SAHNE.md §6 "her şey anında biter").
            yol.snapTo(1f)
            renk.snapTo(1f)
        } else {
            if (renk.value < 1f) yol.snapTo(0f)
            renk.snapTo(1f)
            yol.animateTo(1f, if (yazilis) hareket.yazilis(gecikmeMs) else hareket.kalemIzi(gecikmeMs))
        }
    } else {
        if (hareket.azalt) renk.snapTo(0f) else renk.animateTo(0f, hareket.solma(SILINME_MS))
        yol.snapTo(0f)
    }
}

private const val SILINME_MS = 160

/** Titreklik: en büyük sapma. */
private val TITREKLIK = 0.6.dp

/** [tohum]'dan [-1, 1] aralığında [adet] sabit sayı. */
internal fun titrekSayilar(tohum: Any?, adet: Int): FloatArray {
    var h = karistir(tohum.hashCode())
    return FloatArray(adet) {
        h = karistir(h + 0x632BE5AB)
        ((h ushr 8) and 0xFFFF) / 32767.5f - 1f
    }
}

/** Tik yolu ([boyut] kare içinde): kısa iniş, uzun çıkış; köşe noktaları tohumla ±[sapmaPx]. */
internal fun elTikiYolu(boyut: Float, tohum: Any?, sapmaPx: Float, sol: Float = 0f, ust: Float = 0f): Path {
    val n = titrekSayilar(tohum, 7)
    val s = boyut / 22f
    fun x(v: Float, i: Int) = sol + v * s + n[i] * sapmaPx
    fun y(v: Float, i: Int) = ust + v * s + n[i + 1] * sapmaPx
    return Path().apply {
        moveTo(x(4f, 0), y(11.5f, 1))
        quadraticTo(x(7f, 2), y(14.5f, 3), x(9f, 2), y(17f, 3))
        quadraticTo(x(12.5f, 4), y(10f, 5), x(18.5f, 4), y(4.5f, 5))
    }
}

/** [yol]'un [ilerleme] kadarını [renk] ile çizer (kalem ucu yuvarlak). */
internal fun DrawScope.izCiz(yol: Path, olcer: PathMeasure, parca: Path, uzunluk: Float, iz: KalemIzi, renk: Color, kalinlik: Float) {
    val p = iz.ilerleme.coerceIn(0f, 1f)
    val a = iz.saydamlik.coerceIn(0f, 1f)
    if (p <= 0f || a <= 0f) return
    val cizgi = Stroke(width = kalinlik, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val boya = renk.copy(alpha = renk.alpha * a)
    if (p >= 1f) {
        drawPath(yol, boya, style = cizgi)
    } else {
        parca.reset()
        olcer.getSegment(0f, uzunluk * p, parca, true)
        drawPath(parca, boya, style = cizgi)
    }
}

/** Yol önbelleği: boyut değişince [kur] yeniden çağrılır. */
private fun Modifier.izCizimi(
    kur: CacheDrawScope.() -> Path,
    iz: KalemIzi,
    renk: Color,
    kalinlik: Dp,
    ustte: Boolean,
): Modifier = drawWithCache {
    val yol = kur()
    val olcer = PathMeasure().apply { setPath(yol, false) }
    val uzunluk = olcer.length
    val parca = Path()
    val k = kalinlik.toPx()
    onDrawWithContent {
        if (ustte) {
            drawContent()
            izCiz(yol, olcer, parca, uzunluk, iz, renk, k)
        } else {
            izCiz(yol, olcer, parca, uzunluk, iz, renk, k)
            drawContent()
        }
    }
}

/** El çizimi tik ([boyut] 22 dp, çizgi 2.6 dp, yuvarlak uç).  */
@Composable
fun ElTiki(
    renk: Color,
    modifier: Modifier = Modifier,
    boyut: Dp = 22.dp,
    kalinlik: Dp = 2.6.dp,
    iz: KalemIzi = KalemIzi.Tam,
    tohum: Any? = null,
) {
    Spacer(
        modifier.size(boyut).izCizimi(
            kur = { elTikiYolu(size.minDimension, tohum, TITREKLIK.toPx() * 0.5f) },
            iz = iz, renk = renk, kalinlik = kalinlik, ustte = true,
        ),
    )
}

/** Dikey çentik: [kalinlik] 1.5 × [boy] 10 dp, uçları yuvarlak. Çetele. */
@Composable
fun Centik(renk: Color, modifier: Modifier = Modifier, kalinlik: Dp = 1.5.dp, boy: Dp = 10.dp) {
    Spacer(
        modifier.size(width = kalinlik, height = boy).drawWithCache {
            val k = size.width
            onDrawBehind {
                drawLine(renk, Offset(k / 2f, k / 2f), Offset(k / 2f, size.height - k / 2f), strokeWidth = k, cap = StrokeCap.Round)
            }
        },
    )
}
