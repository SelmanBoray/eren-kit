package dev.eren.ajanda.ekran.sahne.perde

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.LocalKapakArkaPlani
import dev.eren.ajanda.ekran.sahne.kulis.gravurSuzgeci
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Perdenin gerçek malzemesi (KULIS.md §14.3): kadife fotoğrafı (K13) ve fon perdesi olarak haftanın gravürü (§11).
 * Kodla yalnız boyama, kırpma ve gölge yapılır; kumaşın kıvrımı ve gravürün çizgisi görselden gelir.
 *
 * - [kadife]: fotoğrafın sol yarısı; sağ yarı aynalanarak döşenir ([kadifeDose]). Rengi fotoğrafın kendisidir
 *   (DEFTER.md §2.3, §6.9: kadife malzemedir, renk belirteci değil; levha takımları kâğıda dönünce temadan boyamak
 *   onu griye çekiyordu). [kadifeSuzgeci] ([KADIFE_SUZGECI]) yalnız doygunluğu ve ışığı biraz kısar: kumaş kâğıdın
 *   soluk tonlarının yanında bağırmasın (yeni renk yok, oran).
 * - [gren]: K8 kâğıt greni, kadifenin üstünde `Overlay` ile hav dokusu (fotoğraf tek başına fazla pürüzsüz).
 * - [fon]: haftanın gri gravürü; arka planda çözülüyorsa gelene dek `null`, gelince [fonAlfa] ile belirir.
 */
@Stable
internal class PerdeMalzemesi(
    val kadife: ImageBitmap,
    val kadifeSuzgeci: ColorFilter,
    val gren: ShaderBrush,
    val fon: ImageBitmap?,
    val fonSuzgeci: ColorFilter,
    /** Yatay sahne penceresi için kırpma odağı, 0..1 ([perdeFonOdagi]). */
    val fonOdagi: Offset,
    private val fonBelirme: State<Float>,
) {
    /** Gravürün saydamlığı; çizimde okunur (belirirken yalnız fon yeniden çizilir). */
    val fonAlfa: Float get() = fonBelirme.value
}

internal object PerdeDokusu {
    /** Kadife fotoğrafının üstteki bölümü tam karanlık (540 × 1600'ün ilk ~200 satırı): perde oradan başlamaz. */
    const val KADIFE_UST = 0.16f
    /** İnen perdenin üst kenarının ötesine süren kumaş: perde boyunun oranı ve fotoğrafta başladığı satır. */
    const val UZANTI = 0.14f
    const val UZANTI_UST = 0.05f
    /** Yan perdeler ışığı alan bölümden kesilir (yukarıda da kumaş okunur). */
    const val YAN_UST = 0.36f
    /** Saçak, fotoğrafın en aydınlık bandından. */
    const val SACAK_UST = 0.66f
    const val SACAK_ALT = 0.97f
    /** Kadifenin üstündeki grenin gücü (`Overlay`; %50 gri nötrdür, ton kaymaz). */
    const val GREN = 0.6f
    /** Fon perdesinin karartması: sahnenin ortasında (ışığın düştüğü yer) ve kenarlarda. Ortalama ~%55 (§14.3). */
    const val KARARTMA_ORTA = 0.40f
    const val KARARTMA_KENAR = 0.72f
    /** İnen perdede yarım fotoğrafın hedef genişliği (dp); geniş ekranda çift sayıda yarım döşenir. */
    const val YARI_GENISLIK = 200f
    /** Kadife fotoğrafının doygunluğu ve ışığı (1: fotoğrafın kendisi). */
    const val KADIFE_DOYGUNLUK = 0.78f
    const val KADIFE_ISIGI = 0.86f
}

/**
 * Fon gravürünün yatay sahne penceresine göre kırpma odağı (kapak odakları dikey kırpım içindir; sahnenin penceresi
 * yataydır ve alt yarısını levhalar örter, bu yüzden yüzler ve hareket üst yarıya alınır).
 */
internal fun perdeFonOdagi(no: Int): Offset = when (no) {
    2 -> Offset(0.45f, 0.52f)
    3 -> Offset(0.6f, 0.5f)
    4 -> Offset(0.5f, 0.2f)
    else -> Offset(0.5f, 0.2f)
}

/** Kadifenin süzgeci: doygunluk ×[PerdeDokusu.KADIFE_DOYGUNLUK], ışık ×[PerdeDokusu.KADIFE_ISIGI]. */
private val KADIFE_SUZGECI: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply {
        setToSaturation(PerdeDokusu.KADIFE_DOYGUNLUK)
        val i = PerdeDokusu.KADIFE_ISIGI
        timesAssign(ColorMatrix().apply { setToScale(i, i, i, 1f) })
    },
)

@Composable
internal fun rememberPerdeMalzemesi(fonNo: Int, r: PerdeRenkleri): PerdeMalzemesi {
    val kadife = ImageBitmap.imageResource(KulisGorselleri.KADIFE)
    val grenResmi = ImageBitmap.imageResource(KulisGorselleri.GREN)
    val fon = fonGorseli(KulisGorselleri.kapak(fonNo))
    val parlaklik = Sahne.kulisRenk.gravurParlakligi
    // Baştan hazırsa (önizleme, test, bellekte) hemen; arka plandan geldiyse kısa bir solmayla (hareketi azalt: 150 ms).
    val belirme = animateFloatAsState(if (fon != null) 1f else 0f, Sahne.hareket.solma(180), label = "perdeFonu")
    return remember(kadife, grenResmi, fon, fonNo, parlaklik) {
        PerdeMalzemesi(
            kadife = kadife,
            kadifeSuzgeci = KADIFE_SUZGECI,
            gren = ShaderBrush(ImageShader(grenResmi, TileMode.Repeated, TileMode.Repeated)),
            fon = fon,
            fonSuzgeci = gravurSuzgeci(parlaklik),
            fonOdagi = perdeFonOdagi(fonNo),
            fonBelirme = belirme,
        )
    }
}

/**
 * Fon gravürü. Kulis kapaklarıyla aynı düzen: [LocalKapakArkaPlani] verilmişse (uygulama) arka planda çözülür ve o
 * ana dek `null` döner (kapalı perdenin ardında, açılış beklemesi içinde gelir); verilmemişse (önizleme, test)
 * yerinde çözülür. Kulis'in kapak belleğine dokunulmaz (oradaki üç kapaklık sırayı bozmasın).
 */
@Composable
private fun fonGorseli(@DrawableRes id: Int): ImageBitmap? {
    val arkaPlan = LocalKapakArkaPlani.current ?: return ImageBitmap.imageResource(id)
    val kaynaklar = LocalContext.current.resources
    return produceState<ImageBitmap?>(null, id, arkaPlan) {
        value = withContext(arkaPlan) {
            BitmapFactory.decodeResource(kaynaklar, id, BitmapFactory.Options().apply { inScaled = false }).asImageBitmap()
        }
    }.value
}

/**
 * Kadifeyi [sol], [ust]'ten başlayan [genislik] × [boy] alana döşer: fotoğrafın yarısı [yari] genişliğinde, biri düz
 * biri aynalanmış (dikiş görünmez). Fotoğrafın [kaynakUst]..[kaynakAlt] satırları (0..1) alanın boyuna gerilir;
 * kıvrımlar dikey olduğundan boyuna germe görünmez. Üstüne gren.
 */
internal fun DrawScope.kadifeDose(
    m: PerdeMalzemesi,
    sol: Float,
    ust: Float,
    genislik: Float,
    boy: Float,
    yari: Float,
    kaynakUst: Float,
    kaynakAlt: Float,
) {
    if (genislik <= 0f || boy <= 0f || yari <= 0f) return
    val k = m.kadife
    val sy = (k.height * kaynakUst).toInt().coerceIn(0, k.height - 1)
    val sh = (k.height * (kaynakAlt - kaynakUst)).toInt().coerceIn(1, k.height - sy)
    val kaynak = IntSize(k.width, sh)
    val dy = floor(ust).toInt()
    val dh = ceil(ust + boy).toInt() - dy
    clipRect(sol, ust, sol + genislik, ust + boy) {
        for (i in 0 until ceil(genislik / yari).toInt()) {
            val x0 = sol + i * yari
            val dx = floor(x0).toInt()
            val dw = ceil(x0 + yari).toInt() - dx
            if (i % 2 == 0) {
                drawImage(k, IntOffset(0, sy), kaynak, IntOffset(dx, dy), IntSize(dw, dh), colorFilter = m.kadifeSuzgeci)
            } else {
                scale(-1f, 1f, pivot = Offset(dx + dw / 2f, 0f)) {
                    drawImage(k, IntOffset(0, sy), kaynak, IntOffset(dx, dy), IntSize(dw, dh), colorFilter = m.kadifeSuzgeci)
                }
            }
        }
        drawRect(m.gren, topLeft = Offset(sol, ust), size = Size(genislik, boy), alpha = PerdeDokusu.GREN, blendMode = BlendMode.Overlay)
    }
}
