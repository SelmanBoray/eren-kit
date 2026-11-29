package dev.eren.ajanda.ekran.sahne.kulis.afis

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import java.util.Locale

/**
 * Afişin "Rekor haftası" damgası (içerik, süs değil: ilk bakışta okunmalı). 19. yüzyıl afişlerine yapıştırılan pul
 * gibi: gravürün köşesine önce yuvarlak bir kâğıt (K7 dokusu, hafif gölge) yapışır, damga onun üstüne basılır; kırmızı
 * koyu resmin üstünde kaybolmaz. K10 halkası mürekkep dokusuyla (K10b) tam aşınır; yazılar ayrı katmanda yalnız %35
 * aşınır (rekor damgalarındaki çözüm, `rekor/KayitDamgasi`): mürekkep hissi kalır, harf kopmaz. Ortada düz "REKOR",
 * altında "haftası"; ikisi de iç halkaya sığana dek küçülür. Dekoratif çizim yok; TalkBack [AfisMetni.DAMGA_OKUNUSU].
 */
@Composable
internal fun AfisDamgasi(boyut: Dp, renk: Color, modifier: Modifier = Modifier, egim: Float = -12f) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val cerceve = ImageBitmap.imageResource(KulisGorselleri.DAMGA_CERCEVE)
    val maskeResmi = ImageBitmap.imageResource(KulisGorselleri.MUREKKEP)
    val maske = remember(maskeResmi) { ShaderBrush(ImageShader(maskeResmi, TileMode.Repeated, TileMode.Repeated)) }
    val olcer = rememberTextMeasurer()
    val opak = renk.copy(alpha = 1f)
    val boya = remember(opak) { ColorFilter.tint(opak, BlendMode.SrcIn) }
    Box(modifier.size(boyut).clearAndSetSemantics { contentDescription = AfisMetni.DAMGA_OKUNUSU }) {
        // Yapıştırılan kâğıt pul: damganın iç halkasından biraz geniş.
        Box(
            Modifier
                .matchParentSize()
                .padding(boyut * 0.07f)
                .shadow(1.5.dp, CircleShape, ambientColor = r.golge, spotColor = r.golge)
                .clip(CircleShape)
                .kagitDokusu(zemin = r.kagitKart, doku = 0.7f),
        )
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    rotationZ = egim
                    alpha = renk.alpha
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithCache {
                    val yaricap = size.minDimension / 2f
                    val ic = yaricap * IC_HALKA
                    val sigma = ic * 1.7f
                    val merkez = Offset(size.width / 2f, size.height / 2f)
                    fun olc(metin: String, oran: Float, italik: Boolean) = run {
                        var boy = yaricap * oran
                        val temel = if (italik) {
                            y.afisUst.copy(color = opak, fontWeight = FontWeight.W700)
                        } else {
                            y.damga.copy(color = opak)
                        }
                        var l = olcer.measure(metin, temel.copy(fontSize = boy.toSp(), lineHeight = boy.toSp()), softWrap = false, maxLines = 1)
                        if (l.size.width > sigma) {
                            boy *= sigma / l.size.width
                            l = olcer.measure(metin, temel.copy(fontSize = boy.toSp(), lineHeight = boy.toSp()), softWrap = false, maxLines = 1)
                        }
                        l
                    }
                    val ust = olc(AfisMetni.DAMGA_UST.uppercase(TR), 0.34f, italik = false)
                    val alt = olc(AfisMetni.DAMGA_ALT, 0.27f, italik = true)
                    val bosluk = yaricap * 0.02f
                    val blok = ust.size.height + bosluk + alt.size.height
                    val ustY = merkez.y - blok / 2f
                    val kayma = Offset(137f, 211f)
                    val katman = Rect(Offset.Zero, size)
                    onDrawWithContent {
                        fun asindir(suzgec: ColorFilter) = translate(kayma.x, kayma.y) {
                            drawRect(maske, topLeft = -kayma, size = size, colorFilter = suzgec, blendMode = BlendMode.DstIn)
                        }
                        drawImage(cerceve, dstSize = IntSize(size.width.toInt(), size.height.toInt()), colorFilter = boya)
                        asindir(HALKA_ASINMASI)
                        drawContext.canvas.saveLayer(katman, Paint())
                        drawText(ust, topLeft = Offset(merkez.x - ust.size.width / 2f, ustY))
                        drawText(alt, topLeft = Offset(merkez.x - alt.size.width / 2f, ustY + ust.size.height + bosluk))
                        asindir(YAZI_ASINMASI)
                        drawContext.canvas.restore()
                    }
                },
        )
    }
}

private val TR = Locale.forLanguageTag("tr")

/** K10'un iç halkasının iç kenarı / yarıçap (rekor damgasıyla aynı ölçüm). */
private const val IC_HALKA = 0.75f

/** Parlaklık → saydamlık; [guc] 1'de beyaz tam saydam, küçükse beyaz da kısmen mürekkep tutar. */
private fun asinma(guc: Float) = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            -0.299f * guc, -0.587f * guc, -0.114f * guc, 0f, 255f,
        ),
    ),
)

private val HALKA_ASINMASI = asinma(1f)

/** Yazıların aşınması: dokunun %35'i (beneğin altında harf yine %65 mürekkep tutar). */
private val YAZI_ASINMASI = asinma(0.35f)
