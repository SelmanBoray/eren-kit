package dev.eren.ajanda.ekran.sahne.kulis

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.R
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.CoroutineContext
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Kulis'in malzemesi (KULIS.md §3.2, §11): kâğıt, kâğıt kart, yırtık kenar, koçan kenarı, damga, gravür, kapak.
 * Süs ve doku her zaman gömülü görseldir (`res/drawable-nodpi/kulis_*`); kodla yalnız boyama, kırpma ve maskeleme
 * yapılır. Bant görselleri (belgedeki K9) yok: tutturma gereken yerde yırtık kenar, koçan kenarı ya da damga.
 */
object KulisGorselleri {
    /** Kapaklar haftanın gününe göre (Pzt = 1 … Paz = 7; §11 G1–G7). */
    @DrawableRes
    fun kapak(no: Int): Int = when (no) {
        1 -> R.drawable.kulis_kapak_1
        2 -> R.drawable.kulis_kapak_2
        3 -> R.drawable.kulis_kapak_3
        4 -> R.drawable.kulis_kapak_4
        5 -> R.drawable.kulis_kapak_5
        6 -> R.drawable.kulis_kapak_6
        else -> R.drawable.kulis_kapak_7
    }

    fun kapakNo(tarih: LocalDate): Int = tarih.dayOfWeek.value

    /** Renkli kapaklar (G1, G5, G6); ötekiler gri gravür, ikili tona çevrilir. */
    fun kapakRenkliMi(no: Int): Boolean = no == 1 || no == 5 || no == 6

    /** Kırpma odakları (§11 çizelgesi), 0..1. G3 ve G7'de güvenli alan dar. */
    fun kapakOdagi(no: Int): Offset = when (no) {
        1 -> Offset(0.55f, 0.45f)
        2 -> Offset(0.45f, 0.5f)
        3 -> Offset(0.6f, 0.55f)
        4 -> Offset(0.5f, 0.4f)
        5 -> Offset(0.7f, 0.5f)
        6 -> Offset(0.5f, 0.45f)
        else -> Offset(0.5f, 0.4f)
    }

    /** Halka merkezinin gök gravürü günün saatine göre (§11 K3–K6). */
    @DrawableRes
    fun gok(saat: Int): Int = when (saat) {
        in 5..10 -> R.drawable.kulis_gok_sabah
        in 11..15 -> R.drawable.kulis_gok_ogle
        in 16..21 -> R.drawable.kulis_gok_aksam
        else -> R.drawable.kulis_gok_gece
    }

    val SUFLER = R.drawable.kulis_sufler
    val KAGIT = R.drawable.kulis_kagit
    val GREN = R.drawable.kulis_gren
    val MUREKKEP = R.drawable.kulis_murekkep
    val YIRTIK = R.drawable.kulis_yirtik
    val KOCAN_KENAR = R.drawable.kulis_kocan_kenar
    val DAMGA_CERCEVE = R.drawable.kulis_damga_cerceve
    val KADIFE = R.drawable.kulis_kadife
    val KAYNAK_DEFTER = R.drawable.kulis_kaynak_defter
    val KAYNAK_SAAT = R.drawable.kulis_kaynak_saat
    val KAYNAK_ADIM = R.drawable.kulis_kaynak_adim
    val KAYNAK_PIL = R.drawable.kulis_kaynak_pil
}

/** Kulis köşesi: 4 dp (Sahne levhasının 26 dp'sinden bilerek uzak; §3.2). */
val KulisKose = RoundedCornerShape(4.dp)

/**
 * Gri gravürü ikili tona çevirir (§11 "Kullanım"): siyah → mürekkep, beyaz → kâğıt kart (ikisi de açık temanın
 * değeri; gravür koyu temada negatife dönmez), sonra [parlaklik] ile çarpar (koyu tema 0.82; kapak 0.85).
 */
fun gravurSuzgeci(parlaklik: Float, koyu: Color = KulisRenkleri.GravurKoyu, acik: Color = KulisRenkleri.GravurAcik): ColorFilter {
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

/** Görselin parlaklığını saydamlığa çevirir: beyaz saydam, siyah dolu (mürekkep maskesi, §3.2 damga). */
private val PARLAKLIK_SAYDAMLIGA = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            0f, 0f, 0f, 0f, 0f,
            -0.299f, -0.587f, -0.114f, 0f, 255f,
        ),
    ),
)

private val GRI = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
private fun dosemeFircasi(@DrawableRes id: Int): ShaderBrush {
    val resim = ImageBitmap.imageResource(id)
    return remember(resim) { ShaderBrush(ImageShader(resim, TileMode.Repeated, TileMode.Repeated)) }
}

/**
 * Kâğıt zemin (§3.2): [zemin] rengi ve K7 kâğıt dokusu döşenmiş. Açıkta doku [doku] saydamlığında üstte (dokunun
 * ortalaması kâğıt rengidir); koyuda gri tonlu doku `Screen` ile %6. Kart için `zemin = kagitKart, doku = 0.5f`.
 * [kayma]: dokunun başlangıcı (komşu yüzeyle desen dikişsiz eşlensin diye; yırtık kenar kullanır).
 */
@Composable
fun Modifier.kagitDokusu(zemin: Color = Sahne.kulisRenk.kagit, doku: Float = 1f, kayma: Offset = Offset.Zero): Modifier {
    val r = Sahne.kulisRenk
    val firca = dosemeFircasi(KulisGorselleri.KAGIT)
    return drawBehind { kagitCiz(zemin, firca, r.koyu, doku, kayma) }
}

private fun DrawScope.kagitCiz(zemin: Color, firca: ShaderBrush, koyu: Boolean, doku: Float, kayma: Offset) {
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
 * Sahne zemini için K8 greni (§14.2; Sahne dokunuşu için hazır): açıkta `Multiply` %4, koyuda `Screen` %5.
 * Levhalar gren almaz.
 */
@Composable
fun Modifier.kulisGreni(): Modifier {
    val koyu = Sahne.kulisRenk.koyu
    val firca = dosemeFircasi(KulisGorselleri.GREN)
    return drawBehind {
        drawRect(firca, alpha = if (koyu) 0.05f else 0.04f, blendMode = if (koyu) BlendMode.Screen else BlendMode.Multiply)
    }
}

/**
 * Kâğıt kart (§3.2): 4 dp köşe, `kagitKart` + doku %50, hafif gölge; [egim] derece (−3…+3, kayıt anahtarından
 * sabit tohumla verilir; her açılışta aynı).
 */
@Composable
fun KagitKart(
    modifier: Modifier = Modifier,
    egim: Float = 0f,
    icerik: @Composable BoxScope.() -> Unit,
) {
    val r = Sahne.kulisRenk
    Box(
        modifier
            .graphicsLayer { rotationZ = egim }
            .shadow(2.dp, KulisKose, ambientColor = r.golge, spotColor = r.golge)
            .clip(KulisKose)
            .kagitDokusu(zemin = r.kagitKart, doku = 0.5f),
        content = icerik,
    )
}

/**
 * Yırtık kâğıt kenarı (K16; §3.2, §5.1): kâğıdın kapağa bindiği üst kenar. Görselin biçimi (alfa) kâğıt rengi ve
 * dokusuyla boyanır; doku alttaki kâğıtla dikişsiz devam eder. Geniş ekranda yatay döşenir.
 */
@Composable
fun YirtikKenar(modifier: Modifier = Modifier, zemin: Color = Sahne.kulisRenk.kagit, doku: Float = 1f) {
    val r = Sahne.kulisRenk
    val kenar = ImageBitmap.imageResource(KulisGorselleri.YIRTIK)
    val firca = dosemeFircasi(KulisGorselleri.KAGIT)
    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                // Doku, kenarın altında başlayan kâğıdın deseniyle aynı yerden: kâğıdın başı bu kutunun altıdır.
                kagitCiz(zemin, firca, r.koyu, doku, Offset(0f, size.height))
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
 * Koçan kenarı (K11; §5.5): delikli dikey şerit, delikler solda; [zemin] ile boyanır, dikey döşenir. Koçanın sol
 * kenarına konur (genişlik 14 dp).
 */
@Composable
fun KocanKenari(modifier: Modifier = Modifier, zemin: Color = Sahne.kulisRenk.kagitKart) {
    val serit = ImageBitmap.imageResource(KulisGorselleri.KOCAN_KENAR)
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
 * Damga (§3.2, §5.9): K10 çerçeve + yazı, ikisi birlikte K10b mürekkep dokusuyla maskelenir; renk kırmızı kalem
 * %88, [egim] derece. [ust] Türkçe büyük harfe çevrilir (tek büyük harf yeri). [murekkepOlcegi]: damga inerken
 * mürekkebin hafif yayılması (§8.6, 1.0 → 1.03). TalkBack için [aciklama] (yoksa yazılar okunur).
 */
@Composable
fun Damga(
    ust: String,
    modifier: Modifier = Modifier,
    deger: String? = null,
    alt: String? = null,
    boyut: Dp = 112.dp,
    egim: Float = -8f,
    renk: Color = Sahne.kulisRenk.kirmiziKalem.copy(alpha = 0.88f),
    murekkepOlcegi: Float = 1f,
    aciklama: String? = null,
) {
    val cerceve = ImageBitmap.imageResource(KulisGorselleri.DAMGA_CERCEVE)
    val maske = dosemeFircasi(KulisGorselleri.MUREKKEP)
    val y = Sahne.kulisYazi
    val anlam = aciklama ?: listOfNotNull(ust, deger, alt).joinToString(", ")
    val opak = renk.copy(alpha = 1f)
    val boya = remember(opak) { ColorFilter.tint(opak, BlendMode.SrcIn) }
    Box(
        modifier
            .size(boyut)
            .clearAndSetSemantics { contentDescription = anlam }
            .graphicsLayer {
                rotationZ = egim
                alpha = renk.alpha
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawImage(cerceve, dstSize = IntSize(size.width.toInt(), size.height.toInt()), colorFilter = boya)
                drawContent()
                val m = murekkepOlcegi
                translate(size.width / 2f, size.height / 2f) {
                    drawRect(
                        maske,
                        topLeft = Offset(-size.width / 2f * m, -size.height / 2f * m),
                        size = Size(size.width * m, size.height * m),
                        colorFilter = PARLAKLIK_SAYDAMLIGA,
                        blendMode = BlendMode.DstIn,
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = boyut * 0.13f, vertical = boyut * 0.18f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Metin(ust.uppercase(Locale.forLanguageTag("tr")), stil = y.damga.copy(textAlign = TextAlign.Center), renk = opak, satirSiniri = 1, enKucukOran = 0.75f)
            if (deger != null) Metin(deger, stil = y.kocanSayi.copy(fontSize = 22.sp, textAlign = TextAlign.Center), renk = opak, satirSiniri = 1, enKucukOran = 0.7f)
            if (alt != null) Metin(alt, Modifier.padding(horizontal = boyut * 0.05f), stil = y.kucuk.copy(fontSize = 11.sp, textAlign = TextAlign.Center), renk = opak, satirSiniri = 2, enKucukOran = 0.8f)
        }
    }
}

/**
 * Gravür (gri görsel, ikili ton; §11 "Kullanım"). Dekoratiftir ([aciklama] `null`); yalnız anlam taşıyan gravüre
 * (öğreniyor durumundaki suflör) açıklama verilir.
 */
@Composable
fun Gravur(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    aciklama: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    parlaklik: Float = Sahne.kulisRenk.gravurParlakligi,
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

/**
 * Kapakların çözülmüş hâli, süreç boyu (en son kullanılan [EN_COK] kapak: açık gün ve iki komşusu). Kapaklar
 * 1200 × 1500'dür; her sayfa kurulurken yeniden çözmek (açılışta, yeni bir hafta gününe ilk geçişte) ana iş
 * parçacığını tutuyordu. Uygulamada ([LocalKapakArkaPlani] verilmişken) bellekteki kapak hemen çizilir, olmayan arka
 * planda çözülür; önizleme ve testlerde bellek kullanılmaz.
 */
internal object KapakBellegi {
    const val EN_COK = 3

    private val bellek = object : LinkedHashMap<Int, ImageBitmap>(EN_COK + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ImageBitmap>?): Boolean = size > EN_COK
    }

    @Synchronized
    fun bul(@DrawableRes id: Int): ImageBitmap? = bellek[id]

    /** Bellekteyse onu, değilse çözüp belleğe koyarak verir (çağıran hangi iş parçacığındaysa orada çözer). */
    fun coz(kaynaklar: Resources, @DrawableRes id: Int): ImageBitmap {
        bul(id)?.let { return it }
        val cozulen = BitmapFactory.decodeResource(kaynaklar, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()
        synchronized(this) { return bellek.getOrPut(id) { cozulen } }
    }

    @Synchronized
    fun bosalt() = bellek.clear()
}

/**
 * Kapakların arka planda çözüleceği bağlam; `null` (varsayılan: önizleme ve testler) ise kapak bileşim sırasında,
 * yerinde çözülür. Uygulama [kotlinx.coroutines.Dispatchers.Default] verir (`SahneEtkinligi`).
 */
val LocalKapakArkaPlani = staticCompositionLocalOf<CoroutineContext?> { null }

/**
 * [tarihler]'in kapaklarını arka planda önceden çözer (yalnız [LocalKapakArkaPlani] verilmişse): Kulis açılmadan
 * bugününki, gün değiştikçe komşu günlerinki; sayfa kurulurken kapak bellekte hazır olur.
 */
@Composable
fun KapaklariIsit(tarihler: List<LocalDate>) {
    val arkaPlan = LocalKapakArkaPlani.current ?: return
    val kaynaklar = LocalContext.current.resources
    LaunchedEffect(tarihler, arkaPlan) {
        withContext(arkaPlan) {
            tarihler.take(KapakBellegi.EN_COK).forEach { KapakBellegi.coz(kaynaklar, KulisGorselleri.kapak(KulisGorselleri.kapakNo(it))) }
        }
    }
}

/**
 * Günün kapak görseli (§5.1, §11): haftanın gününe göre, odak noktasına göre kırpılmış; gri olanlar ikili ton, renkli
 * olanlar olduğu gibi; koyu temada parlaklık ×0.85. Dekoratif.
 *
 * Görsel [KapakBellegi]'nden gelir. Bellekte yoksa ve [LocalKapakArkaPlani] verilmişse arka planda çözülür; o ana dek
 * yer boş kalır (altındaki kâğıt görünür), görsel gelince kısa bir solmayla belirir.
 */
@Composable
fun KapakGorseli(tarih: LocalDate, modifier: Modifier = Modifier) {
    val no = KulisGorselleri.kapakNo(tarih)
    val id = KulisGorselleri.kapak(no)
    val odak = KulisGorselleri.kapakOdagi(no)
    val p = Sahne.kulisRenk.kapakParlakligi
    val suzgec = remember(no, p) { if (KulisGorselleri.kapakRenkliMi(no)) parlaklikSuzgeci(p) else gravurSuzgeci(p) }
    val kaynaklar = LocalContext.current.resources
    val arkaPlan = LocalKapakArkaPlani.current
    val hazir = remember(id, arkaPlan) { if (arkaPlan == null) null else KapakBellegi.bul(id) }
    val gorsel: ImageBitmap? = when {
        // Önizleme ve testler: eskisi gibi yerinde (bellek kullanılmaz).
        arkaPlan == null -> ImageBitmap.imageResource(id)
        hazir != null -> hazir
        else -> produceState<ImageBitmap?>(null, id, arkaPlan) { value = withContext(arkaPlan) { KapakBellegi.coz(kaynaklar, id) } }.value
    }
    // Baştan hazırsa hemen; sonradan geldiyse solarak.
    val belirme = remember(id) { Animatable(if (hazir != null || arkaPlan == null) 1f else 0f) }
    val solma = Sahne.hareket.solma<Float>(180)
    LaunchedEffect(gorsel != null) { if (gorsel != null && belirme.value < 1f) belirme.animateTo(1f, solma) }
    if (gorsel == null) {
        Box(modifier.fillMaxSize())
        return
    }
    Image(
        bitmap = gorsel,
        contentDescription = null,
        modifier = modifier.fillMaxSize().graphicsLayer { alpha = belirme.value },
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(odak.x * 2f - 1f, odak.y * 2f - 1f),
        colorFilter = suzgec,
    )
}
