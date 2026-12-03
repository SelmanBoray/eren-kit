package dev.eren.ajanda.ekran.sahne.cizim

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.eren.ajanda.ekran.sahne.bilesen.PlakaDurumu
import dev.eren.ajanda.ekran.sahne.kulis.LocalKapakArkaPlani
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Gravür plakası (DEFTER.md §5.1, §5.3, §8.2; G2a): anahtarın gravürü, kâğıda basılmış mürekkep olarak.
 *
 * - **İkili ton**: gravürün beyazı saydamdır (altındaki kâğıt ve dokusu görünür: "doğrudan karta basılmış"), siyahı
 *   [PlakaDurumu.murekkep]. Koyu temada açık baskı kâğıdını kart (ya da pul) çizer, gravür onun üstüne koyu mürekkeple
 *   basılır (×0.82 parlaklık [dev.eren.ajanda.ekran.sahne.bilesen.plakaRenkleri]'nden gelir). Negatif yok.
 * - **Kurşun kipi** ([PlakaDurumu.boyama] 0; taslak): mürekkep `kursun`, %80 opak. 1: mürekkep, tam. Arası (yalnız
 *   doğrudan çağıran görür, ör. Ayrıntı kapağı) iki kipin karışımı. Kartta mürekkeple geçmenin cephesini kart çizer
 *   (yuvayı 0 ve 1'de iki kez çağırıp kırpar; §7.3).
 * - **Soluk** ([PlakaDurumu.soluk]; tamamlanmış, iptal, silinen): mürekkep yarı opak (karşıtlık ×0.5).
 * - **Plaka**: görselin tamamı alana `Fit` ile oturur (görseller §8.2'deki gibi önceden ortalanmış ve paylıdır).
 * - **Pul** ([PlakaDurumu.pul]; 40–44 dp): görselin tamamı değil, nesnenin **sınır kutusu** pula sığdırılır (kare
 *   merkez kırpımı uzun nesneleri yarıda keser: at arabası). Kutu çözümde bir kez ölçülür ([GravurGirdisi.kutu]).
 * - **Bellek**: görsel [GravurBellegi]'nden, çizilen boyuta göre küçültülmüş çözümle gelir. Uygulamada
 *   ([LocalKapakArkaPlani] verilmişken) bellekte olmayan arka planda çözülür; o ana dek plakanın son çizdiği çözüm
 *   (boyut değişince), aynı gravürün bellekteki daha kaba çözümü ya da boş kâğıt görünür; ilk kez gelen görsel kısa
 *   bir solmayla belirir. Önizleme ve testte yerinde çözülür.
 *
 * Dekoratiftir; TalkBack okumaz. Verilen alanı doldurur (pay çağıranın işi).
 */
@Composable
fun GravurPlakasi(anahtar: String?, durum: PlakaDurumu, modifier: Modifier = Modifier) {
    val ad = remember(anahtar) { GravurTakimi.gravurAnahtari(anahtar) }
    val d = Sahne.defter
    var boyut by remember { mutableStateOf(IntSize.Zero) }
    val orneklem = if (boyut == IntSize.Zero) 0 else gravurOrneklemi(boyut.width, boyut.height, durum.pul)
    val arkaPlan = LocalKapakArkaPlani.current
    val kaynaklar = LocalContext.current.resources
    val hazir = if (orneklem == 0 || arkaPlan == null) null else remember(ad, orneklem) { GravurBellegi.bul(ad, orneklem) }
    val girdi: GravurGirdisi? = when {
        orneklem == 0 -> null
        hazir != null -> hazir
        // Önizleme ve testler: yerinde ve belleksiz (görüntü test sırasına bağlı kalmasın).
        arkaPlan == null -> remember(ad, orneklem) { GravurBellegi.cozBelleksiz(kaynaklar, ad, orneklem) }
        else -> produceState<GravurGirdisi?>(null, ad, orneklem, arkaPlan) {
            value = withContext(arkaPlan) { GravurBellegi.coz(kaynaklar, ad, orneklem) }
        }.value
    }
    // Keskini gelene dek: bu plakanın son çizdiği çözüm (boyut değişince eldeki görünmeye devam etsin), yoksa aynı
    // gravürün bellekteki herhangi bir çözümü (pul → plaka geçişinde boş kalmasın). Örneklem değişince yeniden bakılır.
    // (Düz dizi, durum değil: çizim kararı yalnız bu bileşimde okunur, yazmak yeniden bileşim istemez.)
    val son = remember(ad) { arrayOfNulls<GravurGirdisi>(1) }
    if (girdi != null) son[0] = girdi
    val bellekteki = if (arkaPlan == null) null else remember(ad, orneklem) { GravurBellegi.herhangi(ad) }
    val yedek = if (arkaPlan == null) null else son[0] ?: bellekteki
    val cizilen = girdi ?: yedek
    // Önceden hazırsa hemen; sonradan geldiyse solarak.
    val belirme = remember(ad) { Animatable(if (arkaPlan == null || yedek != null) 1f else 0f) }
    val solma = Sahne.hareket.solma<Float>(BELIRME_MS)
    LaunchedEffect(cizilen != null) { if (cizilen != null && belirme.value < 1f) belirme.animateTo(1f, solma) }

    val b = durum.boyama.coerceIn(0f, 1f)
    val murekkep = durum.murekkep.takeOrElse { lerp(d.kursun, d.murekkep, b) }
    val opaklik = (KURSUN_OPAKLIGI + (1f - KURSUN_OPAKLIGI) * b) * (if (durum.soluk) SOLUK_OPAKLIGI else 1f)
    val suzgec = remember(murekkep, opaklik) { murekkepSuzgeci(murekkep, opaklik) }
    val pul = durum.pul

    Spacer(
        modifier
            .fillMaxSize()
            .clearAndSetSemantics {}
            .onSizeChanged { boyut = it }
            .drawBehind {
                val g = cizilen ?: return@drawBehind
                if (pul) pulCiz(g, suzgec, belirme.value) else plakaCiz(g, suzgec, belirme.value)
            },
    )
}

/** Plaka: görselin tamamı alana sığar, ortalı. */
private fun DrawScope.plakaCiz(g: GravurGirdisi, suzgec: ColorFilter, alfa: Float) {
    val iw = g.resim.width
    val ih = g.resim.height
    val olcek = min(size.width / iw, size.height / ih)
    val w = (iw * olcek).roundToInt()
    val h = (ih * olcek).roundToInt()
    drawImage(
        g.resim,
        dstOffset = IntOffset(((size.width - w) / 2f).roundToInt(), ((size.height - h) / 2f).roundToInt()),
        dstSize = IntSize(w, h),
        alpha = alfa,
        colorFilter = suzgec,
    )
}

/** Pul: nesnenin sınır kutusu (×[PUL_PAYI]) pula sığar, kutunun ortası pulun ortasında; dışı kırpılır. */
private fun DrawScope.pulCiz(g: GravurGirdisi, suzgec: ColorFilter, alfa: Float) {
    val iw = g.resim.width.toFloat()
    val ih = g.resim.height.toFloat()
    val k = g.kutu
    val kenar = max(k.width * iw, k.height * ih) * PUL_PAYI
    val olcek = min(size.width, size.height) / kenar
    val cx = k.center.x * iw * olcek
    val cy = k.center.y * ih * olcek
    clipRect {
        drawImage(
            g.resim,
            dstOffset = IntOffset((size.width / 2f - cx).roundToInt(), (size.height / 2f - cy).roundToInt()),
            dstSize = IntSize((iw * olcek).roundToInt(), (ih * olcek).roundToInt()),
            alpha = alfa,
            colorFilter = suzgec,
        )
    }
}

/**
 * Gri gravürü mürekkep katmanına çevirir: renk [murekkep], saydamlık parlaklığın tersi (beyaz saydam, siyah
 * [opaklik]). [BEYAZ_ESIGI] ve üstü tam saydam (WebP'nin zemin gürültüsü kâğıtta leke bırakmasın).
 */
fun murekkepSuzgeci(murekkep: Color, opaklik: Float): ColorFilter {
    val a = opaklik.coerceIn(0f, 1f) * murekkep.alpha
    val s = a * 255f / BEYAZ_ESIGI
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0f, 0f, 0f, 0f, murekkep.red * 255f,
                0f, 0f, 0f, 0f, murekkep.green * 255f,
                0f, 0f, 0f, 0f, murekkep.blue * 255f,
                -0.299f * s, -0.587f * s, -0.114f * s, 0f, a * 255f,
            ),
        ),
    )
}

/** Taslağın kurşun kipinde gravürün opaklığı (DEFTER.md §5.3, §8.2). */
private const val KURSUN_OPAKLIGI = 0.8f

/** Soluk gravürün opaklığı ("karşıtlık ×0.5", §5.3). */
private const val SOLUK_OPAKLIGI = 0.5f

/** Bu parlaklık ve üstü kâğıttır (tam saydam). */
private const val BEYAZ_ESIGI = 240f

/** Pulda sınır kutusunun çevresindeki pay (kutu kenarının oranı). */
private const val PUL_PAYI = 1.1f

/** Arka planda çözülen gravürün belirme süresi. */
private const val BELIRME_MS = 180
