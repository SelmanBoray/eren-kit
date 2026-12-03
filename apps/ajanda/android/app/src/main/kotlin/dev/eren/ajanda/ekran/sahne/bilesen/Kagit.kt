package dev.eren.ajanda.ekran.sahne.bilesen

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.R
import dev.eren.ajanda.ekran.sahne.tema.DefterRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlin.math.ceil
import kotlin.math.floor

/*
 * Kâğıt malzemesi (DEFTER.md §3.3, §4; KULIS.md §3.2'den taşındı): kâğıt dokusu, kâğıt kart, gölge, yırtık kenar,
 * koçan kenarı, gravür. Süs ve doku her zaman gömülü görseldir (`res/drawable-nodpi/kulis_*`); kodla yalnız boyama,
 * kırpma ve maskeleme yapılır. Kulis bunları `kulis/KulisMalzeme.kt` üzerinden eski adlarıyla kullanır.
 */

/** Defterin köşesi: 4 dp (DEFTER.md §3.3; `Sahne.olcu.kose` ile aynı). */
val KagitKose = RoundedCornerShape(4.dp)

/**
 * Gri gravürü ikili tona çevirir (KULIS.md §11 "Kullanım"): siyah → mürekkep, beyaz → kâğıt kart (ikisi de açık
 * temanın değeri; gravür koyu temada negatife dönmez), sonra [parlaklik] ile çarpar (koyu tema 0.82; kapak 0.85).
 */
fun gravurSuzgeci(parlaklik: Float, koyu: Color = DefterRenkleri.GravurKoyu, acik: Color = DefterRenkleri.GravurAcik): ColorFilter {
    val w = floatArrayOf(0.299f, 0.587f, 0.114f)
    fun satir(k: Float, a: Float): FloatArray {
        val e = (a - k) * parlaklik
        return floatArrayOf(e * w[0], e * w[1], e * w[2], 0f, k * 255f * parlaklik)
    }
    return ColorFilter.colorMatrix(
        ColorMatrix(
            satir(koyu.red, acik.red) + satir(koyu.green, acik.green) + satir(koyu.blue, acik.blue) +
                floatArrayOf(0f, 0f, 0f, 1f, 0f),
        ),
    )
}

/** Renkli görselin parlaklığı (koyu temada kapak ×0.85); 1'de süzgeç yok. */
fun parlaklikSuzgeci(parlaklik: Float): ColorFilter? =
    if (parlaklik >= 0.999f) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(parlaklik, parlaklik, parlaklik, 1f) })

private val GRI = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/**
 * Döşeme dokularının süreç boyu belleği (DEFTER.md §14 "kâğıt dokusu bellek ve çizim maliyeti"): her doku bir kez
 * çözülür, bütün ekranlar ve kartlar aynı gölgelendiriciyi paylaşır; kart başına yeni bitmap yok. Dokular
 * `drawable-nodpi`'dedir (yoğunluk ve tema değiştirmez).
 */
internal object DokuBellegi {
    private val fircalar = HashMap<Int, ShaderBrush>()

    @Synchronized
    fun firca(kaynaklar: Resources, @DrawableRes id: Int): ShaderBrush = fircalar.getOrPut(id) {
        ShaderBrush(ImageShader(ImageBitmap.imageResource(kaynaklar, id), TileMode.Repeated, TileMode.Repeated))
    }
}

/** Döşenen dokunun fırçası (paylaşılan; bkz. [DokuBellegi]). */
@Composable
internal fun dosemeFircasi(@DrawableRes id: Int): ShaderBrush {
    val kaynaklar = LocalContext.current.resources
    return remember(kaynaklar, id) { DokuBellegi.firca(kaynaklar, id) }
}

/**
 * Kâğıt zemin: [zemin] rengi ve K7 kâğıt dokusu döşenmiş. Açıkta doku [doku] saydamlığında üstte (dokunun ortalaması
 * kâğıt rengidir); koyuda gri tonlu doku `Screen` ile %6. Sayfa için varsayılan (`kagit`, doku 1); kart için
 * `zemin = kagitKart, doku = 0.5f`. [kayma]: dokunun başlangıcı (px). Yan yana kartlar [kagitKaymasi] ile ayrı yerden
 * başlar (DEFTER.md §3.3); yırtık kenar komşu yüzeyle dikişsiz eşlensin diye kullanır.
 */
@Composable
fun Modifier.kagitDokusu(zemin: Color = Sahne.defter.kagit, doku: Float = 1f, kayma: Offset = Offset.Zero): Modifier {
    val koyu = Sahne.defter.koyu
    val firca = dosemeFircasi(R.drawable.kulis_kagit)
    return drawBehind { kagitCiz(zemin, firca, koyu, doku, kayma) }
}

internal fun DrawScope.kagitCiz(zemin: Color, firca: ShaderBrush, koyu: Boolean, doku: Float, kayma: Offset) {
    drawRect(zemin)
    translate(kayma.x, kayma.y) {
        val alan = Size(size.width, size.height)
        if (koyu) {
            drawRect(firca, topLeft = Offset(-kayma.x, -kayma.y), size = alan, alpha = 0.06f, colorFilter = GRI, blendMode = BlendMode.Screen)
        } else {
            drawRect(firca, topLeft = Offset(-kayma.x, -kayma.y), size = alan, alpha = doku)
        }
    }
}

/**
 * Kâğıt gölgesi (DEFTER.md §3.3): [yukseklik] `Sahne.olcu.golge1..4`, renk `Sahne.defter.golge`. Taslakta kullanılmaz.
 * 0 dp'de hiçbir şey yapmaz (geçişlerde gölge 2 → 0 dp inerken çağıran değeri verir).
 */
@Composable
fun Modifier.kagitGolgesi(yukseklik: Dp, sekil: Shape = KagitKose): Modifier {
    if (yukseklik <= 0.dp) return this
    val g = Sahne.defter.golge
    return shadow(yukseklik, sekil, ambientColor = g, spotColor = g)
}

/**
 * Bir kimlikten (kayıt anahtarı, öğe adı) sabit doku kayması (DEFTER.md §3.3 "kart dokusu"): `0..511` px, her açılışta
 * aynı. Yan yana kartların deseni aynı görünmesin diye.
 */
fun kagitKaymasi(anahtar: Any?): Offset {
    val h = karistir(anahtar.hashCode())
    return Offset((h and 511).toFloat(), ((h ushr 9) and 511).toFloat())
}

/**
 * Bir kimlikten sabit eğim (derece, [enAz]..[enCok]; DEFTER.md §3.3): büyük kart ±0.6°, Kalam notu −4…−2°, fotoğraf
 * baskısı ±1.3°. Her açılışta aynı.
 */
fun sabitEgim(anahtar: Any?, enAz: Float, enCok: Float): Float {
    val h = karistir(anahtar.hashCode() xor 0x5bd1e995)
    val oran = (h ushr 8 and 0xFFFF) / 65535f
    return enAz + (enCok - enAz) * oran
}

/** Küçük tamsayı karıştırıcı (murmur3 sonlandırıcısı): yakın anahtarlar uzak sonuç versin. */
internal fun karistir(x: Int): Int {
    var h = x
    h = h xor (h ushr 16)
    h *= -0x7a143595
    h = h xor (h ushr 13)
    h *= -0x3d4d51cb
    h = h xor (h ushr 16)
    return h
}

/**
 * Kâğıt kart (DEFTER.md §3.3, §4.3): 4 dp köşe, [zemin] (`kagitKart`) + doku [doku] (0.5), [golge] (`golge1`, 2 dp);
 * [egim] derece (kimlikten sabit tohumla, [sabitEgim]); [kayma] doku başlangıcı ([kagitKaymasi]). [kenar] verilirse
 * 1 px çerçeve (iş kartının `cizgi` kenarı: kart/kâğıt karşıtlığı 1.12, sınırı kenar ve gölge birlikte çizer).
 * Varsayılanlar Kulis'in kartıdır (kenarsız).
 */
@Composable
fun KagitKart(
    modifier: Modifier = Modifier,
    egim: Float = 0f,
    zemin: Color = Sahne.defter.kagitKart,
    doku: Float = 0.5f,
    kayma: Offset = Offset.Zero,
    golge: Dp = 2.dp,
    kenar: Color? = null,
    sekil: Shape = KagitKose,
    icerik: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .graphicsLayer { rotationZ = egim }
            .kagitGolgesi(golge, sekil)
            .clip(sekil)
            .kagitDokusu(zemin = zemin, doku = doku, kayma = kayma)
            .then(if (kenar != null) Modifier.border(KENAR_KALINLIGI, kenar, sekil) else Modifier),
        content = icerik,
    )
}

/** Kart kenarı: 1 px (xhdpi'de 0.5 dp); hairline yerine sabit dp ki her yoğunlukta seçilsin. */
private val KENAR_KALINLIGI = 1.dp

/**
 * Yırtık kâğıt kenarı (K16; KULIS.md §3.2, §5.1): kâğıdın kapağa ya da not kâğıdının üst kenarına bindiği yer. Görselin
 * biçimi (alfa) kâğıt rengi ve dokusuyla boyanır; doku alttaki kâğıtla dikişsiz devam eder. Geniş yüzeyde yatay döşenir.
 */
@Composable
fun YirtikKenar(modifier: Modifier = Modifier, zemin: Color = Sahne.defter.kagit, doku: Float = 1f) {
    val koyu = Sahne.defter.koyu
    val kenar = ImageBitmap.imageResource(R.drawable.kulis_yirtik)
    val firca = dosemeFircasi(R.drawable.kulis_kagit)
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                // Doku, kenarın altında başlayan kâğıdın deseniyle aynı yerden: kâğıdın başı bu kutunun altıdır.
                kagitCiz(zemin, firca, koyu, doku, Offset(0f, size.height))
                val olcek = size.height / kenar.height
                val g = kenar.width * olcek
                val adet = ceil(size.width / g).toInt().coerceAtLeast(1)
                val bas = (size.width - g * adet) / 2f
                for (i in 0 until adet) {
                    drawImage(
                        kenar,
                        dstOffset = IntOffset(floor(bas + i * g).toInt(), 0),
                        dstSize = IntSize(ceil(g).toInt() + 1, size.height.toInt() + 1),
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
    )
}

/**
 * Koçan kenarı (K11; KULIS.md §5.5): delikli dikey şerit, delikler solda; [zemin] ile boyanır, dikey döşenir. Koçanın
 * sol kenarına konur (genişlik 14 dp).
 */
@Composable
fun KocanKenari(modifier: Modifier = Modifier, zemin: Color = Sahne.defter.kagitKart) {
    val serit = ImageBitmap.imageResource(R.drawable.kulis_kocan_kenar)
    val boya = remember(zemin) { ColorFilter.tint(zemin, BlendMode.SrcIn) }
    Box(
        modifier.clipToBounds().drawBehind {
            val olcek = size.width / serit.width
            val h = serit.height * olcek
            var y = 0f
            while (y < size.height) {
                drawImage(
                    serit,
                    dstOffset = IntOffset(0, floor(y).toInt()),
                    dstSize = IntSize(size.width.toInt(), ceil(h).toInt() + 1),
                    colorFilter = boya,
                )
                y += h
            }
        },
    )
}

/**
 * Gravür (gri görsel, ikili ton; KULIS.md §11 "Kullanım"). Dekoratiftir ([aciklama] `null`); yalnız anlam taşıyan
 * gravüre açıklama verilir.
 */
@Composable
fun Gravur(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    aciklama: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    parlaklik: Float = Sahne.defter.gravurParlakligi,
) {
    val suzgec = remember(parlaklik) { gravurSuzgeci(parlaklik) }
    Image(
        bitmap = ImageBitmap.imageResource(id),
        contentDescription = aciklama,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        colorFilter = suzgec,
    )
}
