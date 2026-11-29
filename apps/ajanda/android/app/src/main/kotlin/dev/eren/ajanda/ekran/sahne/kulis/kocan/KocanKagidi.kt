package dev.eren.ajanda.ekran.sahne.kulis.kocan

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlin.math.ceil
import kotlin.math.floor

/** Koçanın kenar payı (K11; §5.5): içerik yırtık kenardan bu kadar içeride başlar. */
internal val KENAR = 14.dp

/**
 * K11 şeridinin çizildiği genişlik. Görselin yırtık kısmı şeridin 4/64'ü ile 16/64'ü arasında dalgalanır; 14 dp'ye
 * sığdırınca dalga 1–3,5 dp kalıyor ve ekranda düz kenar gibi okunuyordu. 24 dp'de 1,5–6 dp: delik delik koparılmış
 * bilet kenarı. Görselin geri kalanı opak olduğundan içerik payı ([KENAR]) değişmez.
 */
private val SERIT_ENI = 24.dp

/** Gölge yırtığın en derin yerinden içeride başlar. */
private val YIRTIK_PAYI = 6.dp

/** Yırtığı izleyen temas gölgesinin kayması (kâğıt zemine değer: sağa-aşağı ince bir koyuluk). */
private val TEMAS_X = 0.6.dp
private val TEMAS_Y = 1.2.dp

/**
 * Bilet koçanının kâğıdı: kâğıt kart (§3.2: `kagitKart` + doku %50, 4 dp köşe, hafif gölge), bir kenarı K11
 * görselinin biçimiyle yırtık. Ortak [dev.eren.ajanda.ekran.sahne.kulis.KocanKenari] şeridi düz renge boyayıp kartın
 * yanına koyar; dokulu kartın yanında ayrı, daha koyu bir şerit gibi duruyordu. Burada görselin saydamlığı kâğıdın
 * kendisini keser (`DstIn`): doku ve renk yırtığa kadar aynı kâğıt. Belgenin gölgesi düz bir dikdörtgendir ve yırtığı
 * izlemez; altına aynı biçimde, gölge renginde ince bir temas izi konur (görselin boyanması, çizim değil). Ön yüzde
 * yırtık solda; arka yüzde (kâğıt çevrilince) sağda ve aynalı.
 */
@Composable
internal fun KocanKagidi(kenarSagda: Boolean, modifier: Modifier = Modifier, icerik: @Composable BoxScope.() -> Unit) {
    val r = Sahne.kulisRenk
    val serit = ImageBitmap.imageResource(KulisGorselleri.KOCAN_KENAR)
    val sekil = remember(kenarSagda) {
        if (kenarSagda) RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp) else RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)
    }
    val golge = remember(kenarSagda) { KocanGolgesi(kenarSagda) }
    val temas = r.golge.copy(alpha = if (r.koyu) 0.55f else 0.22f)
    Box(modifier, propagateMinConstraints = true) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    translationX = TEMAS_X.toPx()
                    translationY = TEMAS_Y.toPx()
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .clip(sekil)
                .drawBehind {
                    drawRect(temas)
                    yirtikKes(serit, kenarSagda)
                },
        )
        Box(
            Modifier
                .shadow(2.dp, golge, ambientColor = r.golge, spotColor = r.golge)
                .clip(sekil)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    yirtikKes(serit, kenarSagda)
                }
                .kagitDokusu(zemin = r.kagitKart, doku = 0.5f),
            content = icerik,
        )
    }
}

/** Şeridi kenar boyunca dikey döşeyip saydamlığıyla alttakini keser. */
private fun DrawScope.yirtikKes(serit: ImageBitmap, sagda: Boolean) {
    val w = SERIT_ENI.toPx()
    val h = serit.height * (w / serit.width)
    val x0 = if (sagda) size.width - w else 0f
    val kes: DrawScope.() -> Unit = {
        var y = 0f
        while (y < size.height) {
            drawImage(
                serit,
                dstOffset = IntOffset(floor(x0).toInt(), floor(y).toInt()),
                dstSize = IntSize(ceil(w).toInt(), ceil(h).toInt() + 1),
                blendMode = BlendMode.DstIn,
            )
            y += h
        }
    }
    if (sagda) scale(-1f, 1f, pivot = Offset(x0 + w / 2f, 0f)) { kes() } else kes()
}

/** Gölge yırtığın altına taşmasın: yırtık kenardan [YIRTIK_PAYI] içeriden, öteki köşeler 4 dp yuvarlak. */
private class KocanGolgesi(private val sagda: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val ic = with(density) { YIRTIK_PAYI.toPx() }
        val k = with(density) { 4.dp.toPx() }
        val sol = if (sagda) 0f else ic
        val sag = if (sagda) size.width - ic else size.width
        return Outline.Rounded(RoundRect(sol, 0f, sag, size.height, CornerRadius(k)))
    }

    override fun equals(other: Any?) = other is KocanGolgesi && other.sagda == sagda
    override fun hashCode() = sagda.hashCode()
}
