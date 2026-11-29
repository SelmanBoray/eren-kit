package dev.eren.ajanda.ekran.sahne.kulis.rekor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bir kayıt damgası (§3.2, §5.9): K10 çift halkalı lastik damga izi, içinde elle oyulmuş bir damganın düzeni. Üst
 * yayda tür ("REKOR", "SERİ"; `damga` yazısı, Türkçe büyük harf), alt yayda tarih ya da hâl ("12 KASIM", "SÜRÜYOR"),
 * ortada değer (`kocanSayi`; birimler küçük) ve altında ad (`kucuk`). Hepsi birlikte K10b mürekkep dokusuyla
 * maskelenir (`DstIn`): mürekkep yer yer tutmaz.
 *
 * Neden [dev.eren.ajanda.ekran.sahne.kulis.Damga] değil: o düz satırlarla dizer; 112 dp halkanın iç dairesi (çapı
 * ~84 dp) dört satırı almıyor, "REKOR" halkaya değiyor. Gerçek damgalar yazıyı halka boyunca oyar; burada da öyle.
 *
 * Bütün ölçüler [boyut]'a oranlıdır (belgedeki 112 dp'lik damganın dp'leri): yazı ölçeği büyüyünce damga da büyür,
 * düzen bozulmaz. [olcek], [gorunurluk], [murekkep] çizim evresinde okunur (yeniden oluşturma yok): damganın inişi ve
 * mürekkebin yayılması (§8.6).
 */
@Composable
internal fun KayitDamgasi(
    damga: DamgaModeli,
    boyut: Dp,
    renk: Color,
    modifier: Modifier = Modifier,
    olcek: () -> Float = { 1f },
    gorunurluk: () -> Float = { 1f },
    murekkep: () -> Float = { 1f },
) {
    val cerceve = ImageBitmap.imageResource(KulisGorselleri.DAMGA_CERCEVE)
    val maskeResmi = ImageBitmap.imageResource(KulisGorselleri.MUREKKEP)
    val maske = remember(maskeResmi) { ShaderBrush(ImageShader(maskeResmi, TileMode.Repeated, TileMode.Repeated)) }
    val olcer = rememberTextMeasurer(cacheSize = 48)
    val y = Sahne.kulisYazi
    val opak = renk.copy(alpha = 1f)
    val boya = remember(opak) { ColorFilter.tint(opak, BlendMode.SrcIn) }
    // Elle basılan damga her seferinde biraz farklı bastırılır: %90–100 mürekkep.
    val baski = 0.9f + Math.floorMod(damga.anahtar.hashCode() ushr 5, 11) / 100f
    Box(
        modifier
            .size(boyut)
            .clearAndSetSemantics { contentDescription = damga.okuma }
            .graphicsLayer {
                rotationZ = damga.egim
                val s = olcek()
                scaleX = s
                scaleY = s
                alpha = renk.alpha * baski * gorunurluk()
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithCache {
                val r = size.minDimension / 2f
                // Damganın kendi dp'si: 112 dp'lik damgada 1, büyüdükçe orantılı.
                val b = r / YARICAP_DP
                fun boy(dp: Float) = (dp * b).toSp()
                val ustStil = y.damga.copy(color = opak, fontSize = boy(UST_DP), letterSpacing = 0.sp)
                val altStil = y.damga.copy(color = opak, fontSize = boy(ALT_DP), letterSpacing = 0.sp, fontWeight = FontWeight.W700)
                val ust = Yay.kur(olcer, damga.tur.soz.uppercase(TR), ustStil, aralik = 0.08f * UST_DP * b)
                val alt = Yay.kur(olcer, damga.alt.uppercase(TR), altStil, aralik = 0.08f * ALT_DP * b)
                val deger = degerYerlesimi(olcer, damga.deger, y.kocanSayi.copy(color = opak, textAlign = TextAlign.Center), b, ::boy)
                val ad = adYerlesimi(olcer, damga.ad, y.kucuk.copy(color = opak, textAlign = TextAlign.Center), b, ::boy)
                val merkez = Offset(size.width / 2f, size.height / 2f)
                // İç halkanın iç kenarı yarıçapın %75'i (K10 görselinden ölçüldü): yazılar onun 2 dp içinde.
                val ic = r * IC_HALKA
                // Besley büyük harf yüksekliği ~0.7 em; "İ"nin noktası için 1 dp daha.
                val ustYaricap = ic - 2.5f * b - UST_DP * b * 0.7f
                val altYaricap = ic - 2f * b
                val bosluk = 1f * b
                val blok = deger.size.height + bosluk + ad.size.height
                val ustY = merkez.y - blok / 2f + 1f * b
                val tohum = damga.anahtar.hashCode()
                val maskeKaymasi = Offset(Math.floorMod(tohum, 509).toFloat(), Math.floorMod(tohum ushr 11, 509).toFloat())
                val katman = Rect(Offset.Zero, size)
                onDrawWithContent {
                    // Mürekkep dokusu her damgada başka yerden (aynı benekler yan yana tekrarlanmasın) ve damga
                    // inerken merkezden hafifçe büyür: mürekkep yayılır.
                    val m = murekkep()
                    fun asindir(suzgec: ColorFilter) = scale(m, pivot = merkez) {
                        translate(maskeKaymasi.x, maskeKaymasi.y) {
                            drawRect(maske, topLeft = -maskeKaymasi, size = size, colorFilter = suzgec, blendMode = BlendMode.DstIn)
                        }
                    }
                    // Halka tam aşınır; yazılar ayrı katmanda, aşınmanın yalnız bir kısmıyla: içerik her zaman
                    // okunur, benekler harfi koparmaz (beyaz benek yazıda en çok %40 açar).
                    drawImage(cerceve, dstSize = IntSize(size.width.toInt(), size.height.toInt()), colorFilter = boya)
                    asindir(PARLAKLIK_SAYDAMLIGA)
                    drawContext.canvas.saveLayer(katman, Paint())
                    ust.ciz(this, merkez, ustYaricap, ustte = true)
                    alt.ciz(this, merkez, altYaricap, ustte = false)
                    drawText(deger, topLeft = Offset(merkez.x - deger.size.width / 2f, ustY))
                    drawText(ad, topLeft = Offset(merkez.x - ad.size.width / 2f, ustY + deger.size.height + bosluk))
                    asindir(YAZI_ASINMASI)
                    drawContext.canvas.restore()
                }
            },
    )
}

/** Değer satırı: sayılar `kocanSayi`, birimler yarı boyda; sığmazsa (en çok %55'e dek) küçülür. */
private fun degerYerlesimi(
    olcer: TextMeasurer,
    parcalar: List<DegerParcasi>,
    stil: TextStyle,
    b: Float,
    boy: (Float) -> androidx.compose.ui.unit.TextUnit,
): TextLayoutResult {
    val metin = buildAnnotatedString {
        for (p in parcalar) {
            if (p.birim) withStyle(SpanStyle(fontSize = 0.5.em, fontWeight = FontWeight.W600)) { append(p.metin) } else append(p.metin)
        }
    }
    val enGenis = (DEGER_GENISLIGI * b).toInt()
    fun olc(dp: Float) = olcer.measure(metin, stil.copy(fontSize = boy(dp), lineHeight = 1.em), softWrap = false, maxLines = 1)
    val ilk = olc(DEGER_DP)
    if (ilk.size.width <= enGenis) return ilk
    val oran = (enGenis.toFloat() / ilk.size.width).coerceAtLeast(0.55f)
    return olc(DEGER_DP * oran)
}

/** Ad: en çok iki satır, ortalı; sığmazsa %80'e dek küçülür. */
private fun adYerlesimi(
    olcer: TextMeasurer,
    ad: String,
    stil: TextStyle,
    b: Float,
    boy: (Float) -> androidx.compose.ui.unit.TextUnit,
): TextLayoutResult {
    val k = Constraints(maxWidth = (AD_GENISLIGI * b).toInt())
    fun olc(dp: Float) = olcer.measure(AnnotatedString(ad), stil.copy(fontSize = boy(dp), lineHeight = 1.12.em), constraints = k, maxLines = 2)
    for (dp in floatArrayOf(AD_DP, AD_DP * 0.9f, AD_DP * 0.8f)) {
        val l = olc(dp)
        if (!l.hasVisualOverflow) return l
    }
    return olc(AD_DP * 0.8f)
}

/**
 * Yay boyunca dizilen yazı: her harf ayrı ölçülür ve yayın teğetine döndürülür. Üst yayda harflerin ayağı içte
 * (dışa bakar), alt yayda ayağı dışta (içe bakar): ikisi de soldan sağa okunur.
 */
private class Yay(private val harfler: List<TextLayoutResult>, private val aralik: Float) {
    private val uzunluk = harfler.sumOf { it.size.width.toDouble() }.toFloat() + aralik * (harfler.size - 1).coerceAtLeast(0)

    fun ciz(ds: DrawScope, merkez: Offset, yaricap: Float, ustte: Boolean) {
        var s = -uzunluk / 2f
        for (h in harfler) {
            val w = h.size.width.toFloat()
            val aci = (s + w / 2f) / yaricap
            val teta = if (ustte) -PI / 2 + aci else PI / 2 - aci
            val p = Offset(merkez.x + (cos(teta) * yaricap).toFloat(), merkez.y + (sin(teta) * yaricap).toFloat())
            val donus = Math.toDegrees(if (ustte) teta + PI / 2 else teta - PI / 2).toFloat()
            ds.rotate(donus, pivot = p) { drawText(h, topLeft = Offset(p.x - w / 2f, p.y - h.firstBaseline)) }
            s += w + aralik
        }
    }

    companion object {
        fun kur(olcer: TextMeasurer, metin: String, stil: TextStyle, aralik: Float): Yay =
            Yay(metin.map { c -> olcer.measure(c.toString(), stil, softWrap = false, maxLines = 1) }, aralik)
    }
}

/** 112 dp'lik damganın yarıçapı (dp). */
private const val YARICAP_DP = 56f

/** K10'un iç halkasının iç kenarı / yarıçap (400 px görselde merkezden 150 px). */
private const val IC_HALKA = 0.75f
private const val UST_DP = 12f
private const val ALT_DP = 9.5f
private const val DEGER_DP = 20f
private const val DEGER_GENISLIGI = 66f
private const val AD_DP = 10f
private const val AD_GENISLIGI = 62f

private val TR = Locale.forLanguageTag("tr")

/** Görselin parlaklığını saydamlığa çevirir: beyaz saydam, siyah dolu (K10b; ortak Damga'nınkiyle aynı). */
private val PARLAKLIK_SAYDAMLIGA = asinma(1f)

/** Yazıların aşınması: mürekkep dokusunun %40'ı (beneğin altında harf yine %60 mürekkep tutar). */
private val YAZI_ASINMASI = asinma(0.4f)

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
