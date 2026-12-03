package dev.eren.ajanda.ekran.sahne.bilesen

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
import dev.eren.ajanda.ekran.sahne.tema.yazilis
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Kalem izleri (DEFTER.md §4.1): kodla çizilen arayüz işaretleri. Hepsi el çizimi titrekliğini **sabit** bir yoldan
 * alır: yol, [tohum]'dan (kayıt ya da öğe kimliği) türeyen küçük sapmalarla (çevre boyunca 6 nokta, her biri ±0.6 dp)
 * bir kez kurulur ve boyut değişmedikçe önbellekte kalır (`drawWithCache`). Her açılışta aynı.
 *
 * Çizilişi [KalemIzi] taşır ([rememberKalemIzi]): `ilerleme` yolun çizilmiş oranı, `saydamlik` rengin görünürlüğü.
 * İkisi de çizim evresinde okunur (bileşimi yeniden kurmaz). Hareket azaltılmışsa iz anında tam çizilir ve silinir
 * (SAHNE.md §6; §7.4'ün 150 ms renk solması, ekran testlerinin "anında son hâlinde" sözleşmesiyle çeliştiği için yok).
 *
 * | İz | Ölçü | Kullanım |
 * |---|---|---|
 * | [ElDairesi] | çap 42 / 46 dp, 2 dp, uçlar 8° üst üste | tamamlama dairesi (`murekkep`) |
 * | [ElTiki] | 22 dp, 2.6 dp, yuvarlak uç | tamamlanınca dairenin içine `yazilis` ile |
 * | [elElipsi] | hedefin 10 dp dışından, 2 dp | seçili takvim günü (mavi), formda seçili seçenek (mürekkep), "Geçti" (kırmızı) |
 * | [elAltCizgisi] | 2 dp, orta 1 dp aşağıda | alt çubukta seçili sekme, Ayrıntı sekmeleri, bugünün takvim numarası |
 * | [elUstuCizgisi] | 1.5 dp, x-yüksekliğinin ortası, ±0.8 dp dalga | biten işin adı, ertelenen işin eski saati |
 * | [Centik] | 1.5 × 10 dp dikey | Işık şeridinde plan çentiği, takvimde çetele |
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
            // Anında tam çizili (SAHNE.md §6 "her şey anında biter"; DEFTER.md §7.4'teki 150 ms solma uygulanmadı).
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

/** Titreklik: çevre boyunca nokta sayısı ve en büyük sapma (DEFTER.md §4.1). */
private const val TITREK_NOKTA = 6
private val TITREKLIK = 0.6.dp

/**
 * Tamamlama dairesinin titrekliği (DEFTER.md §4.1'deki ±0.6 dp'den ayrılış): 42–46 dp'lik dairede 0.6 dp gözle
 * seçilmiyor; 1.3 dp el çizimi gibi okunuyor ama "bozuk daire" görünmüyor. Uçların üst üste binmesi de 8° yerine 14°.
 */
private val DAIRE_TITREKLIGI = 1.3.dp

/** Tamamlama dairesinin dikey basıklığı. */
private const val DAIRE_BASIKLIGI = 0.95f

/** [tohum]'dan [-1, 1] aralığında [adet] sabit sayı. */
internal fun titrekSayilar(tohum: Any?, adet: Int): FloatArray {
    var h = karistir(tohum.hashCode())
    return FloatArray(adet) {
        h = karistir(h + 0x632BE5AB)
        ((h ushr 8) and 0xFFFF) / 32767.5f - 1f
    }
}

/** 6 kontrol noktası arasında kosinüsle yumuşatılmış, 2π periyotlu sapma. */
private fun sapma(noktalar: FloatArray, aci: Float): Float {
    val t = ((aci / (2f * PI.toFloat())) % 1f + 1f) % 1f * noktalar.size
    val i = t.toInt() % noktalar.size
    val j = (i + 1) % noktalar.size
    val f = t - t.toInt()
    val w = (1f - cos(f * PI.toFloat())) / 2f
    return noktalar[i] * (1f - w) + noktalar[j] * w
}

/**
 * El çizimi elips yolu: [merkez] çevresinde [rx] × [ry], başlangıç açısı tohumdan (saat 11 civarı), 360° + [ustUste]°
 * dolanır (kalem kalkmamış görünür); yarıçap 6 noktalık sabit sapmayla ±[sapmaPx] oynar, son kısım sapmanın
 * yarısı kadar dışa kayar (kapanış başlangıcın üstüne tam oturmaz).
 */
internal fun elElipsiYolu(merkez: Offset, rx: Float, ry: Float, tohum: Any?, sapmaPx: Float, ustUste: Float = 8f): Path {
    val noktalar = titrekSayilar(tohum, TITREK_NOKTA + 1)
    val bas = (-118f + noktalar[TITREK_NOKTA] * 10f) * (PI.toFloat() / 180f)
    val toplam = (360f + ustUste) * (PI.toFloat() / 180f)
    val adim = 96
    val yol = Path()
    for (k in 0..adim) {
        val oran = k / adim.toFloat()
        val a = bas + toplam * oran
        val kayma = sapma(noktalar, a - bas) * sapmaPx + (if (oran > 0.9f) (oran - 0.9f) * 10f * sapmaPx * 0.5f else 0f)
        val x = merkez.x + (rx + kayma) * cos(a)
        val y = merkez.y + (ry + kayma) * sin(a)
        if (k == 0) yol.moveTo(x, y) else yol.lineTo(x, y)
    }
    return yol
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

/** Alt çizgi yolu: [x0]'dan [x1]'e, [y] hizasında, ortası [sarkma] aşağıda hafif yay; uçlar tohumla ±[sapmaPx]. */
internal fun elAltCizgisiYolu(x0: Float, x1: Float, y: Float, sarkma: Float, tohum: Any?, sapmaPx: Float): Path {
    val n = titrekSayilar(tohum, 3)
    return Path().apply {
        moveTo(x0, y + n[0] * sapmaPx)
        quadraticTo((x0 + x1) / 2f, y + 2f * sarkma, x1, y + n[1] * sapmaPx)
    }
}

/** Üstü çizgi yolu: [x0]..[x1], [y] hizasında ±[dalga] genlikli, yaklaşık [dalgaBoyu] boyunda dalga; evre tohumdan. */
internal fun elUstuCizgisiYolu(x0: Float, x1: Float, y: Float, dalga: Float, dalgaBoyu: Float, tohum: Any?): Path {
    val evre = titrekSayilar(tohum, 1)[0] * PI.toFloat()
    val adim = maxOf(8, ((x1 - x0) / 4f).toInt())
    return Path().apply {
        for (k in 0..adim) {
            val x = x0 + (x1 - x0) * k / adim
            val yy = y + dalga * sin(2f * PI.toFloat() * (x - x0) / dalgaBoyu + evre)
            if (k == 0) moveTo(x, yy) else lineTo(x, yy)
        }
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

/**
 * El çizimi daire ([cap] 42 ya da 46 dp; çizgi [kalinlik] 2 dp; uçlar 8° üst üste). Tamamlama dairesi; taslakta yoktur.
 * Dekoratiftir (anlamı onu taşıyan düğme verir).
 */
@Composable
fun ElDairesi(
    renk: Color,
    modifier: Modifier = Modifier,
    cap: Dp = 46.dp,
    kalinlik: Dp = 2.dp,
    iz: KalemIzi = KalemIzi.Tam,
    tohum: Any? = null,
) {
    Spacer(
        modifier.size(cap).izCizimi(
            kur = {
                // ±0.6 dp 46 dp'lik dairede seçilmiyordu (kusursuz daire gibi duruyordu): daire ±1.3 dp oynar ve
                // %5 basıktır (elle çizilen daire hiç tam yuvarlak olmaz). Bkz. DAIRE_TITREKLIGI.
                val s = DAIRE_TITREKLIGI.toPx()
                val r = size.minDimension / 2f - kalinlik.toPx() / 2f - s
                elElipsiYolu(Offset(size.width / 2f, size.height / 2f), r, r * DAIRE_BASIKLIGI, tohum, s, ustUste = 14f)
            },
            iz = iz, renk = renk, kalinlik = kalinlik, ustte = true,
        ),
    )
}

/** El çizimi tik ([boyut] 22 dp, çizgi 2.6 dp, yuvarlak uç). Tamamlanınca dairenin içine `yazilis` ile çizilir. */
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

/**
 * Hedefin çevresine el çizimi elips: hedef kutusunun [pay] (10 dp) dışından, [kalinlik] 2 dp. Kutunun dışına taşar;
 * üst öğe kırpıyorsa yer bırakmalıdır. Seçili takvim günü (`maviKalem`), formda seçili seçenek (`murekkep`),
 * "Geçti" (`kirmiziKalem`). İki satıra kayan seçenekte her satırın kendi elipsi olur (DEFTER.md §10.5).
 */
fun Modifier.elElipsi(
    renk: Color,
    iz: KalemIzi = KalemIzi.Tam,
    tohum: Any? = null,
    pay: Dp = 10.dp,
    kalinlik: Dp = 2.dp,
): Modifier = izCizimi(
    kur = {
        val p = pay.toPx()
        elElipsiYolu(Offset(size.width / 2f, size.height / 2f), size.width / 2f + p, size.height / 2f + p, tohum, TITREKLIK.toPx())
    },
    iz = iz, renk = renk, kalinlik = kalinlik, ustte = false,
)

/**
 * Kutunun altına el çizimi alt çizgi: [kalinlik] 2 dp, ortası 1 dp aşağıda hafif yay; çizgi kutunun alt kenarından
 * [asagi] kadar aşağıdadır (varsayılan kutunun içinde, alt kenara oturur). Seçili sekme, Ayrıntı sekmeleri, bugünün
 * takvim numarası.
 */
fun Modifier.elAltCizgisi(
    renk: Color,
    iz: KalemIzi = KalemIzi.Tam,
    tohum: Any? = null,
    kalinlik: Dp = 2.dp,
    asagi: Dp = (-2).dp,
    /**
     * Aynı kutuya [elElipsi] de bu payla çiziliyorsa: çizginin uçları elipsin içinde kalacak kadar kısalır (büyük
     * yazıda uzun-dar elipste uçlar elipsi kesmesin). Uçlar zaten içerideyse çizgi aynen kalır.
     */
    elipsIcinde: Dp? = null,
): Modifier = izCizimi(
    kur = {
        val k = kalinlik.toPx()
        val y = size.height + asagi.toPx() - 1.dp.toPx()
        var sol = k / 2f
        var sag = size.width - k / 2f
        if (elipsIcinde != null) {
            val rx = size.width / 2f + elipsIcinde.toPx()
            val ry = size.height / 2f + elipsIcinde.toPx()
            // Uç noktası elipsin dışındaysa uçlar, elipsin o yükseklikteki eninden bir kalınlık içeride biter.
            val ex = (size.width / 2f - k / 2f) / rx
            val ey = (y - size.height / 2f) / ry
            if (ex * ex + ey * ey > 1f) {
                val sigan = if (ey < 1f) (rx * sqrt(1f - ey * ey) - k).coerceAtLeast(0f) else 0f
                sol = size.width / 2f - sigan
                sag = size.width / 2f + sigan
            }
        }
        elAltCizgisiYolu(sol, sag, y, 1.dp.toPx(), tohum, TITREKLIK.toPx() * 0.5f)
    },
    iz = iz, renk = renk, kalinlik = kalinlik, ustte = true,
)

/**
 * Metnin üstünü çizer: [kalinlik] 1.5 dp, ±0.8 dp dalga, kutunun [yOrani] yüksekliğinde (tek satırlık Ysabeau/Besley
 * metinde x-yüksekliğinin ortası ≈ 0.58). Biten işin adı, ertelenen işin eski saati. Metnin rengi ayrıca kurşuna
 * dönmez; anlamı "tamamlandı" / "ertelendi" durum açıklaması taşır.
 */
fun Modifier.elUstuCizgisi(
    renk: Color,
    iz: KalemIzi = KalemIzi.Tam,
    tohum: Any? = null,
    kalinlik: Dp = 1.5.dp,
    yOrani: Float = 0.58f,
): Modifier = izCizimi(
    kur = { elUstuCizgisiYolu(-1.dp.toPx(), size.width + 1.dp.toPx(), size.height * yOrani, 0.8.dp.toPx(), 36.dp.toPx(), tohum) },
    iz = iz, renk = renk, kalinlik = kalinlik, ustte = true,
)

/** Dikey çentik: [kalinlik] 1.5 × [boy] 10 dp, uçları yuvarlak. Işık şeridinde plan çentiği, takvimde çetele. */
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
