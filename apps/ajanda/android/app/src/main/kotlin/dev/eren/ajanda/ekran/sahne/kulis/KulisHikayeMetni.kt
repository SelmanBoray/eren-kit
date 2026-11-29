package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.KulisHareket
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.rakamlariAyir

/** Hikâyenin yazılışının başladığı an (§8.2: girişin 320. ms'si). */
internal const val YAZILIS_BASI_MS = 320

/** Mürekkebin kuruması (mavi kalem → mürekkep, `solma` 600; satırın açılışı bitince). */
private const val KURUMA_MS = 600

/** Değerin vurgu aralığı (metindeki yeri). */
private data class DegerYeri(val bas: Int, val son: Int, val deger: HikayeParcasi.Deger)

/**
 * Günün hikâyesi (§5.3): `hikaye` stilinde tek metin düğümü; motorun paragrafları kitap düzeninde ayrılır (ikinciden
 * sonrakilerin ilk satırı içeriden başlar). Değerler `hikayeVurgu` ile yazılır. Saati bilinen değer bağlantıdır
 * (`LinkAnnotation`; TalkBack ayrı odaklar), altı 1,5 dp çizgilidir (planla ilgiliyse mavi kalem, değilse kurşun) ve
 * [onDeger] o dakikayı verir. Dokunma alanı görünür değerden büyüktür: 48 × 48 dp'ye genişletilir (§12).
 *
 * Belgeden sapma: belge her değerin altını çizer; motorun hikâyesi belgedekinden uzun ve sayı dolu olduğundan
 * çizgi yalnız dokunulabilir değerlerde (çizgi "dokun" demektir). Süre ve sayılar yalnız vurguludur.
 *
 * [girisSaati]: giriş hareketinin saati (ms; §8.2). Satırlar soldan sağa açılır ([KulisHareket.YAZILIS_MS],
 * satır başına [KulisHareket.YAZILIS_KADEME_MS] kademe), mürekkep maviden kurur. `null` ya da bitmişse durağan.
 */
@Composable
internal fun HikayeMetni(
    hikaye: Hikaye,
    onDeger: (dakika: Int) -> Unit,
    modifier: Modifier = Modifier,
    girisSaati: (() -> Float)? = null,
) {
    val y = Sahne.kulisYazi
    val r = Sahne.kulisRenk
    val stil = remember(y, r) { y.hikaye.copy(color = r.murekkep) }
    val son by rememberUpdatedState(onDeger)
    val (metin, yerler) = remember(hikaye, y) {
        kur(hikaye, stil) { dk -> son(dk) }
    }
    var yerlesim by remember { mutableStateOf<TextLayoutResult?>(null) }
    val yazilisSonu = remember(yerlesim) {
        val satir = yerlesim?.lineCount ?: 0
        YAZILIS_BASI_MS + satir * KulisHareket.YAZILIS_KADEME_MS + KulisHareket.YAZILIS_MS + KURUMA_MS
    }
    BasicText(
        text = metin,
        style = stil,
        onTextLayout = { yerlesim = it },
        modifier = modifier
            .pointerInput(yerler) {
                // Bağlantının kendisine dokunuş bağlantıda tüketilir; buraya yalnız yakınına düşenler gelir.
                detectTapGestures { p -> yerlesim?.let { yakinDeger(it, yerler, p) }?.let { son(it) } }
            }
            .graphicsLayer {
                val t = girisSaati?.invoke()
                compositingStrategy = if (t != null && t < yazilisSonu) CompositingStrategy.Offscreen else CompositingStrategy.Auto
            }
            .drawWithContent {
                val l = yerlesim
                val t = girisSaati?.invoke()
                if (l == null) {
                    drawContent()
                    return@drawWithContent
                }
                if (t == null || t >= yazilisSonu) {
                    drawContent()
                    altCizgiler(l, yerler, r.maviKalem, r.kursun, null)
                    return@drawWithContent
                }
                yazilis(l, yerler, t, r.maviKalem, r.kursun)
            },
    )
}

/** Satır satır açılış ve mürekkebin kuruması. */
private fun ContentDrawScope.yazilis(l: TextLayoutResult, yerler: List<DegerYeri>, t: Float, mavi: Color, kursun: Color) {
    for (satir in 0 until l.lineCount) {
        val bas = YAZILIS_BASI_MS + satir * KulisHareket.YAZILIS_KADEME_MS
        val p = SahneHareket.YUMUSAK.transform(((t - bas) / KulisHareket.YAZILIS_MS).coerceIn(0f, 1f))
        if (p <= 0f) continue
        val kuru = ((t - bas - KulisHareket.YAZILIS_MS) / KURUMA_MS).coerceIn(0f, 1f)
        val sol = l.getLineLeft(satir)
        val sag = sol + (l.getLineRight(satir) - sol) * p
        clipRect(left = 0f, top = l.getLineTop(satir), right = sag + 2f, bottom = l.getLineBottom(satir) + 4.dp.toPx()) {
            this@yazilis.drawContent()
            altCizgiler(l, yerler, mavi, kursun, satir)
            if (kuru < 1f) drawRect(mavi, alpha = 1f - kuru, blendMode = BlendMode.SrcAtop)
        }
    }
}

/** Değerlerin alt çizgileri (1,5 dp; satır tabanının 3 dp altı). [yalnizSatir] verilirse yalnız o satırdakiler. */
private fun DrawScope.altCizgiler(l: TextLayoutResult, yerler: List<DegerYeri>, mavi: Color, kursun: Color, yalnizSatir: Int?) {
    val kalinlik = 1.5.dp.toPx()
    val asagi = 3.dp.toPx()
    for (yer in yerler) {
        if (yer.deger.dakika == null) continue
        for ((satir, kutu) in kutular(l, yer)) {
            if (yalnizSatir != null && satir != yalnizSatir) continue
            val yy = l.getLineBaseline(satir) + asagi
            drawLine(
                if (yer.deger.plan) mavi else kursun,
                Offset(kutu.left, yy), Offset(kutu.right, yy),
                strokeWidth = kalinlik, cap = StrokeCap.Round,
            )
        }
    }
}

/** Değerin satır başına kutusu (çok satıra bölünebilir). */
private fun kutular(l: TextLayoutResult, yer: DegerYeri): List<Pair<Int, Rect>> {
    if (yer.son <= yer.bas || yer.son > l.layoutInput.text.length) return emptyList()
    val ilk = l.getLineForOffset(yer.bas)
    val sonSatir = l.getLineForOffset(yer.son - 1)
    return (ilk..sonSatir).map { s ->
        val x1 = if (s == ilk) l.getHorizontalPosition(yer.bas, true) else l.getLineLeft(s)
        val x2 = if (s == sonSatir) l.getHorizontalPosition(yer.son, true).let { if (it <= x1) l.getLineRight(s) else it } else l.getLineRight(s)
        s to Rect(minOf(x1, x2), l.getLineTop(s), maxOf(x1, x2), l.getLineBottom(s))
    }
}

/** Dokunulan noktaya en yakın, 48 × 48 dp'ye genişletilmiş alanında kalan dokunulabilir değerin dakikası. */
private fun Density.yakinDeger(l: TextLayoutResult, yerler: List<DegerYeri>, p: Offset): Int? {
    val enAz = 48.dp.toPx()
    var en: Pair<Float, Int>? = null
    for (yer in yerler) {
        val dk = yer.deger.dakika ?: continue
        for ((_, k) in kutular(l, yer)) {
            val gx = maxOf(0f, (enAz - k.width) / 2f)
            val gy = maxOf(0f, (enAz - k.height) / 2f)
            val alan = Rect(k.left - gx, k.top - gy, k.right + gx, k.bottom + gy)
            if (alan.contains(p)) {
                val u = (alan.center - p).getDistance()
                if (en == null || u < en.first) en = u to dk
            }
        }
    }
    return en?.second
}

/** Metni kurar: düz parçalar `hikaye`, değerler vurgulu; saatli değerler bağlantı. Rakamlar Ysabeau Office'e. */
private fun kur(hikaye: Hikaye, stil: androidx.compose.ui.text.TextStyle, onDeger: (Int) -> Unit): Pair<AnnotatedString, List<DegerYeri>> {
    val yerler = ArrayList<DegerYeri>()
    val vurgu = SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight(600), fontStyle = FontStyle.Italic)
    val metin = buildAnnotatedString {
        hikaye.paragraflar.forEachIndexed { i, paragraf ->
            // Kitap düzeni: ilk paragraf düz, sonrakilerin ilk satırı içeriden.
            withStyle(ParagraphStyle(textIndent = if (i > 0) TextIndent(firstLine = 1.4.em) else TextIndent.None)) {
                for (parca in paragraf) {
                    when (parca) {
                        is HikayeParcasi.Duz -> append(rakamlariAyir(parca.metin, stil))
                        is HikayeParcasi.Deger -> {
                            val bas = length
                            val dk = parca.dakika
                            if (dk != null) {
                                withLink(LinkAnnotation.Clickable("an:$dk") { onDeger(dk) }) {
                                    withStyle(vurgu) { append(rakamlariAyir(parca.metin, stil)) }
                                }
                            } else {
                                withStyle(vurgu) { append(rakamlariAyir(parca.metin, stil)) }
                            }
                            yerler += DegerYeri(bas, length, parca)
                        }
                    }
                }
                // Görünmez ayraç: TalkBack paragrafları bitişik okumasın.
                if (i < hikaye.paragraflar.lastIndex) append(" ")
            }
        }
    }
    return metin to yerler
}
