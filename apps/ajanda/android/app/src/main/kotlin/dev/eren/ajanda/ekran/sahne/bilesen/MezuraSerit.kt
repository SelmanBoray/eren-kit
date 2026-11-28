package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.tema.Bricolage
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Mezuranın renkleri. Takım verilirse SAHNE.md §8.4 [Ö]: şerit `l`, çentik ve rakamlar `d`, ibre ve okuma
 * `i` (yeni kayıt ekranı takımın `b` zemini üstündedir). İbrenin şerit içindeki kısmı `d` ile ve daha kalın
 * çizilir: `i` bazı takımlarda `l` üstünde okunmaz (kobalt: beyaz üstüne açık mavi).
 * Takım yoksa (düz zemin) Cetvel'in sarı şeridi: `vurgu` / `vurguUstu`, ibre ve okuma `murekkep`.
 */
@Immutable
internal data class MezuraRenkleri(val serit: Color, val isaret: Color, val ibre: Color, val okuma: Color)

@Composable
internal fun mezuraRenkleri(takim: LevhaTakimi?): MezuraRenkleri =
    if (takim != null) {
        MezuraRenkleri(serit = takim.acikAyrinti, isaret = takim.koyuAyrinti, ibre = takim.yazi, okuma = takim.yazi)
    } else {
        val r = Sahne.renk
        MezuraRenkleri(serit = r.vurgu, isaret = r.vurguUstu, ibre = r.murekkep, okuma = r.murekkep)
    }

/** Ölçüler (dp). Cetvel'de 15 dk = 18 dp idi; 5 dakikalık adımda bir saat 144 dp (parmakla seçilebilir aralık). */
internal object MezuraOlcu {
    val ADIM = 12.dp
    val TASMA = 6.dp
    val EN_AZ_SERIT = 58.dp
    val SAAT_CENTIK = 24.dp
    val YARIM_CENTIK = 16.dp
    val BES_CENTIK = 9.dp
    val RAKAM_PAYI = 4.dp
    val KENAR_SOLMASI = 28.dp
}

/** Okuma: 46 sp, 700, eşit genişlikli rakam (Bricolage'da `tnum` var; varsayılan rakamlar orantılı). */
internal val MezuraOkumaStili = TextStyle(
    fontFamily = Bricolage.Baslik,
    fontWeight = FontWeight.Bold,
    fontSize = 46.sp,
    lineHeight = 1.0.em,
    letterSpacing = (-0.01).em,
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** Şeritteki saat numaraları: 18 sp, 700, eşit genişlikli rakam. */
internal val MezuraRakamStili = TextStyle(
    fontFamily = Bricolage.Ara,
    fontWeight = FontWeight.Bold,
    fontSize = 18.sp,
    lineHeight = 1.0.em,
    fontFeatureSettings = "tnum",
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/**
 * Şeridi çizer. [konum] ibrenin altındaki dakika (kesirli); [pxDk] bir dakikanın piksel genişliği.
 * [rakamlar] 24 saat numarasının önceden ölçülmüş yerleşimi. Şerit [seritUst]'ten başlar; ibre şeridin
 * [tasma] kadar üstüne ve altına taşar. Aralığın dışı (00:00 öncesi, 23:45 sonrası) çentiksiz ve hafif
 * gölgeli: şeridin bittiği görülür.
 */
internal fun DrawScope.mezuraCiz(
    konum: Float,
    pxDk: Float,
    seritUst: Float,
    seritBoy: Float,
    tasma: Float,
    renk: MezuraRenkleri,
    rakamlar: List<TextLayoutResult>,
    ibreSaydamligi: Float,
    odakta: Boolean,
) {
    val en = size.width
    val cx = en / 2f
    val alt = seritUst + seritBoy
    drawRect(renk.serit, topLeft = Offset(0f, seritUst), size = Size(en, seritBoy))

    // Aralığın dışı: şeridin ucu.
    val bas = cx + (MezuraHesap.EN_AZ_DK - konum) * pxDk
    if (bas > 0f) drawRect(renk.isaret.copy(alpha = 0.10f), Offset(0f, seritUst), Size(bas, seritBoy))
    val son = cx + (MezuraHesap.EN_COK_DK - konum) * pxDk
    if (son < en) drawRect(renk.isaret.copy(alpha = 0.10f), Offset(son, seritUst), Size(en - son, seritBoy))

    val adim = MezuraHesap.ADIM_DK
    val yariGenislikDk = cx / pxDk + adim
    val ilk = (floor((konum - yariGenislikDk) / adim).toInt() * adim).coerceAtLeast(MezuraHesap.EN_AZ_DK)
    val sonDk = (ceil((konum + yariGenislikDk) / adim).toInt() * adim).coerceAtMost(MezuraHesap.EN_COK_DK)
    val saatBoy = MezuraOlcu.SAAT_CENTIK.toPx()
    val yarimBoy = MezuraOlcu.YARIM_CENTIK.toPx()
    val besBoy = MezuraOlcu.BES_CENTIK.toPx()
    val rakamUst = seritUst + saatBoy + MezuraOlcu.RAKAM_PAYI.toPx()
    var dk = ilk
    while (dk <= sonDk) {
        val x = cx + (dk - konum) * pxDk
        val (boy, kalinlik) = when {
            dk % 60 == 0 -> saatBoy to 2.dp.toPx()
            dk % 30 == 0 -> yarimBoy to 1.5.dp.toPx()
            else -> besBoy to 1.dp.toPx()
        }
        drawLine(renk.isaret, Offset(x, seritUst), Offset(x, seritUst + boy), strokeWidth = kalinlik)
        if (dk % 60 == 0) {
            val r = rakamlar[dk / 60]
            drawText(r, color = renk.isaret, topLeft = Offset(x - r.size.width / 2f, rakamUst))
        }
        dk += adim
    }

    // Kenarlar şeridin renginde solar: şerit bir makaraya sarılıyormuş gibi.
    val solma = MezuraOlcu.KENAR_SOLMASI.toPx().coerceAtMost(en / 4f)
    drawRect(
        Brush.horizontalGradient(listOf(renk.serit, renk.serit.copy(alpha = 0f)), startX = 0f, endX = solma),
        Offset(0f, seritUst), Size(solma, seritBoy),
    )
    drawRect(
        Brush.horizontalGradient(listOf(renk.serit.copy(alpha = 0f), renk.serit), startX = en - solma, endX = en),
        Offset(en - solma, seritUst), Size(solma, seritBoy),
    )

    // İbre: şeridin dışında `i` 2 dp, içinde `d` 3 dp.
    val dis = 2.dp.toPx()
    drawLine(renk.ibre.copy(alpha = renk.ibre.alpha * ibreSaydamligi), Offset(cx, seritUst - tasma), Offset(cx, seritUst), dis)
    drawLine(renk.ibre.copy(alpha = renk.ibre.alpha * ibreSaydamligi), Offset(cx, alt), Offset(cx, alt + tasma), dis)
    drawLine(renk.isaret.copy(alpha = renk.isaret.alpha * ibreSaydamligi), Offset(cx, seritUst), Offset(cx, alt), 3.dp.toPx())

    if (odakta) {
        val k = 3.dp.toPx()
        drawRoundRect(
            renk.ibre,
            topLeft = Offset(k / 2f, seritUst - tasma + k / 2f),
            size = Size(en - k, seritBoy + 2 * tasma - k),
            cornerRadius = CornerRadius(8.dp.toPx()),
            style = Stroke(k),
        )
    }
}
