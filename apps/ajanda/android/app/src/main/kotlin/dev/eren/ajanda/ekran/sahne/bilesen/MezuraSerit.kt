package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Yazi
import dev.eren.ajanda.ekran.sahne.tema.yaziStili
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Mezuranın renkleri (DEFTER.md §6.7): şerit `kagitKart`, kenar `cizgi`, saat ve yarım saat çentikleri ile numaralar
 * `murekkep`, çeyrek çentikleri `kursun`; ibre ve okuma `maviKalem` (plan), saat dokunulmamış bir öneriyken `kursun`.
 */
@Immutable
internal data class MezuraRenkleri(
    val serit: Color,
    val isaret: Color,
    val kucukIsaret: Color,
    val kenar: Color,
    val ibre: Color,
    val okuma: Color,
)

@Composable
internal fun mezuraRenkleri(vurgu: Color): MezuraRenkleri {
    val d = Sahne.defter
    return MezuraRenkleri(serit = d.kagitKart, isaret = d.murekkep, kucukIsaret = d.kursun, kenar = d.cizgi, ibre = vurgu, okuma = vurgu)
}

/** Ölçüler (dp). Cetvel'de 15 dk = 18 dp idi; 5 dakikalık adımda bir saat 144 dp (parmakla seçilebilir aralık). */
internal object MezuraOlcu {
    val ADIM = 12.dp
    val TASMA = 6.dp
    val EN_AZ_SERIT = 58.dp
    val OLAGAN_SERIT = 72.dp
    val SAAT_CENTIK = 24.dp
    val YARIM_CENTIK = 16.dp
    val CEYREK_CENTIK = 10.dp
    val RAKAM_PAYI = 4.dp
    val KENAR_SOLMASI = 28.dp
}

/** Şeritteki saat numaraları: Ysabeau Office 18 sp, 600, eşit genişlikli rakam (DEFTER.md §6.7). */
internal val MezuraRakamStili = yaziStili(Yazi.Ysabeau, FontWeight.SemiBold, 18.sp, 1.0.em, rakam = "tnum")
    .copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both))

/**
 * Şeridin üstüne çentikleri ve ibreyi çizer (şeridin kâğıdını ve kenarını çağıran kutu çizer). [konum] ibrenin altındaki
 * dakika (kesirli); [pxDk] bir dakikanın piksel genişliği. [rakamlar] 24 saat numarasının önceden ölçülmüş yerleşimi.
 * Şerit [seritUst]'ten başlar; ibre şeridin [tasma] kadar üstüne ve altına taşar, üstünde 8 dp üçgen. Saat başı 2 × 24 dp
 * ve numarası, yarım saat 1.5 × 16 dp (`murekkep`), 15 dakika 1 × 10 dp (`kursun`); 5 dakikalar çizilmez. Aralığın dışı
 * (00:00 öncesi, 23:45 sonrası) çentiksiz ve hafif gölgeli. Çentikler şeridin uçlarında kâğıda doğru solar.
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
    val serit = Rect(0f, seritUst, en, alt)

    // Çentikler ayrı katmanda: uçlarda kâğıda doğru silinir (şerit bir makaraya sarılıyormuş gibi).
    drawContext.canvas.saveLayer(serit, Paint())
    clipRect(0f, seritUst, en, alt) {
        val bas = cx + (MezuraHesap.EN_AZ_DK - konum) * pxDk
        if (bas > 0f) drawRect(renk.isaret.copy(alpha = 0.07f), Offset(0f, seritUst), Size(bas, seritBoy))
        val son = cx + (MezuraHesap.EN_COK_DK - konum) * pxDk
        if (son < en) drawRect(renk.isaret.copy(alpha = 0.07f), Offset(son, seritUst), Size(en - son, seritBoy))

        val adim = 15
        val yariGenislikDk = cx / pxDk + adim
        val ilk = (floor((konum - yariGenislikDk) / adim).toInt() * adim).coerceAtLeast(MezuraHesap.EN_AZ_DK)
        val sonDk = (ceil((konum + yariGenislikDk) / adim).toInt() * adim).coerceAtMost(MezuraHesap.EN_COK_DK)
        val saatBoy = MezuraOlcu.SAAT_CENTIK.toPx()
        val rakamUst = seritUst + saatBoy + MezuraOlcu.RAKAM_PAYI.toPx()
        var dk = ilk
        while (dk <= sonDk) {
            val x = cx + (dk - konum) * pxDk
            val (boy, kalinlik, r) = when {
                dk % 60 == 0 -> Triple(saatBoy, 2.dp.toPx(), renk.isaret)
                dk % 30 == 0 -> Triple(MezuraOlcu.YARIM_CENTIK.toPx(), 1.5.dp.toPx(), renk.isaret)
                else -> Triple(MezuraOlcu.CEYREK_CENTIK.toPx(), 1.dp.toPx(), renk.kucukIsaret)
            }
            drawLine(r, Offset(x, seritUst), Offset(x, seritUst + boy), strokeWidth = kalinlik)
            if (dk % 60 == 0) {
                val t = rakamlar[dk / 60]
                drawText(t, color = renk.isaret, topLeft = Offset(x - t.size.width / 2f, rakamUst))
            }
            dk += adim
        }
        val solma = MezuraOlcu.KENAR_SOLMASI.toPx().coerceAtMost(en / 4f)
        drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = 0f, endX = solma), Offset(0f, seritUst), Size(solma, seritBoy), blendMode = BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = en - solma, endX = en), Offset(en - solma, seritUst), Size(solma, seritBoy), blendMode = BlendMode.DstOut)
    }
    drawContext.canvas.restore()

    // İbre (§6.7): `maviKalem` 2.5 dp tam boy, üstte 8 dp üçgen; öneride `kursun`.
    val ibre = renk.ibre.copy(alpha = renk.ibre.alpha * ibreSaydamligi)
    drawLine(ibre, Offset(cx, seritUst - tasma), Offset(cx, alt + tasma), 2.5.dp.toPx())
    val u = 8.dp.toPx()
    val ust = seritUst - tasma
    drawPath(
        Path().apply {
            moveTo(cx - u / 2f, ust - u * 0.3f)
            lineTo(cx + u / 2f, ust - u * 0.3f)
            lineTo(cx, ust + u * 0.6f)
            close()
        },
        ibre,
    )

    if (odakta) {
        val k = 2.dp.toPx()
        drawRoundRect(
            renk.ibre,
            topLeft = Offset(k / 2f, seritUst - tasma + k / 2f),
            size = Size(en - k, seritBoy + 2 * tasma - k),
            cornerRadius = CornerRadius(4.dp.toPx()),
            style = Stroke(k),
        )
    }
}
