package dev.eren.ajanda.ekran.sahne.cizim

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.eren.ajanda.R
import kotlin.math.max

/*
 * Gravür takımı (DEFTER.md §8): 29 anahtarın görseli ve çözülmüş hâllerinin belleği (§12.2 G2a, §14 "gravür belleği").
 */

/** Gravürlerin kaynak tuvali (DEFTER.md §8.2): 960 × 640, gri ton, beyaz zemin. */
const val GRAVUR_ENI = 960
const val GRAVUR_BOYU = 640

/**
 * Anahtardan gravür kaynağı. Anahtar önce kayıttaki karşılığına iner ([cizimAnahtari]: eski anahtarlar, boş, bilinmeyen
 * → `genel`); 29 anahtarın her biri `R.drawable.gravur_<anahtar>`'dır (açık başvuru: kaynak küçültme silmesin).
 */
object GravurTakimi {
    @DrawableRes
    fun kaynak(anahtar: String?): Int = KAYNAKLAR[gravurAnahtari(anahtar)] ?: R.drawable.gravur_genel

    /** Gravürü olan anahtar ([CizimOnerisi.ANAHTARLAR]'dan biri); yoksa `genel`. */
    fun gravurAnahtari(anahtar: String?): String = cizimAnahtari(anahtar).takeIf { it in KAYNAKLAR } ?: CizimOnerisi.GENEL

    /** Gravürü olan anahtarlar (sözleşmedeki 29). */
    val ANAHTARLAR: Set<String> get() = KAYNAKLAR.keys

    private val KAYNAKLAR: Map<String, Int> = mapOf(
        "genel" to R.drawable.gravur_genel,
        "araba" to R.drawable.gravur_araba,
        "banka" to R.drawable.gravur_banka,
        "dis" to R.drawable.gravur_dis,
        "dogum_gunu" to R.drawable.gravur_dogum_gunu,
        "doktor" to R.drawable.gravur_doktor,
        "ev" to R.drawable.gravur_ev,
        "fatura" to R.drawable.gravur_fatura,
        "ilac" to R.drawable.gravur_ilac,
        "is" to R.drawable.gravur_is,
        "kahve" to R.drawable.gravur_kahve,
        "kargo" to R.drawable.gravur_kargo,
        "kitap" to R.drawable.gravur_kitap,
        "market" to R.drawable.gravur_market,
        "okul" to R.drawable.gravur_okul,
        "sac" to R.drawable.gravur_sac,
        "seyahat" to R.drawable.gravur_seyahat,
        "spor" to R.drawable.gravur_spor,
        "telefon" to R.drawable.gravur_telefon,
        "temizlik" to R.drawable.gravur_temizlik,
        "toplanti" to R.drawable.gravur_toplanti,
        "yemek" to R.drawable.gravur_yemek,
        "kamp" to R.drawable.gravur_kamp,
        "evcil" to R.drawable.gravur_evcil,
        "bitki" to R.drawable.gravur_bitki,
        "tamir" to R.drawable.gravur_tamir,
        "camasir" to R.drawable.gravur_camasir,
        "eglence" to R.drawable.gravur_eglence,
        "mektup" to R.drawable.gravur_mektup,
    )
}

/**
 * Çözülmüş gravür: [resim] (kaynağın 1/[orneklem]'i, RGB_565) ve nesnenin sınır kutusu [kutu] (resmin oranıyla, 0..1;
 * pul kırpımı bunu kullanır).
 */
class GravurGirdisi(val resim: ImageBitmap, val orneklem: Int, val kutu: Rect, val bayt: Int)

/**
 * Gravürlerin süreç boyu belleği (DEFTER.md §12.2, §14): en son kullanılan en çok [EN_COK] çözülmüş görsel (LRU).
 * - Çözüm `inSampleSize` ile küçültülür ([gravurOrneklemi]): 44 dp pul 1/4 (240 × 160), kare kartın plakası 1/2, büyük
 *   kart 1/1. RGB_565: gri gravürde ARGB_8888'in yarısı (960 × 640 → 1,2 MB; en kötü durumda 12 × 1,2 = 14,7 MB).
 * - Aynı anahtarın daha keskin (küçük örneklemli) çözümü bellekteyse o kullanılır; ikinci kez çözülmez.
 * - Uygulamada arka planda çözülür (`GravurPlakasi`), önizleme ve testte yerinde.
 */
object GravurBellegi {
    const val EN_COK = 12

    private data class Anahtar(val ad: String, val orneklem: Int)

    private val bellek = object : LinkedHashMap<Anahtar, GravurGirdisi>(EN_COK + 4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Anahtar, GravurGirdisi>?): Boolean = size > EN_COK
    }

    /** Süreç başından beri yapılan çözüm sayısı (ölçüm ve test). */
    @Volatile
    var cozumSayisi: Int = 0
        private set

    /** Bellekteki çözülmüş görsel sayısı (en çok [EN_COK]). */
    val sayi: Int @Synchronized get() = bellek.size

    /** Bellekteki görsellerin toplam baytı. */
    val toplamBayt: Long @Synchronized get() = bellek.values.sumOf { it.bayt.toLong() }

    /** [ad]'ın en az [orneklem] keskinliğindeki çözümü (örneklemi ≤ [orneklem] olanların en küçüğü), yoksa `null`. */
    @Synchronized
    fun bul(ad: String, orneklem: Int): GravurGirdisi? {
        var en: Anahtar? = null
        for (k in bellek.keys) if (k.ad == ad && k.orneklem <= orneklem && (en == null || k.orneklem > en.orneklem)) en = k
        return en?.let { bellek[it] }
    }

    /** [ad]'ın bellekteki herhangi bir çözümü (keskini gelene dek yer tutucu). */
    @Synchronized
    fun herhangi(ad: String): GravurGirdisi? = bellek.entries.firstOrNull { it.key.ad == ad }?.value

    /** Bellekteyse onu, değilse çözüp belleğe koyarak verir (çağıranın iş parçacığında). */
    fun coz(kaynaklar: Resources, ad: String, orneklem: Int): GravurGirdisi {
        bul(ad, orneklem)?.let { return it }
        val girdi = cozBelleksiz(kaynaklar, ad, orneklem)
        synchronized(this) {
            cozumSayisi++
            return bellek.getOrPut(Anahtar(ad, orneklem)) { girdi }
        }
    }

    /**
     * Belleğe bakmadan ve koymadan çözer (önizleme ve testler: görüntü önceki testlerin bıraktığı çözüme göre
     * değişmesin; [coz] keskin çözümü yeniden kullandığından sıra görüntüyü değiştirirdi).
     */
    fun cozBelleksiz(kaynaklar: Resources, ad: String, orneklem: Int): GravurGirdisi {
        val secenek = BitmapFactory.Options().apply {
            inScaled = false
            inSampleSize = orneklem
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val b = BitmapFactory.decodeResource(kaynaklar, GravurTakimi.kaynak(ad), secenek)
        return GravurGirdisi(b.asImageBitmap(), orneklem, sinirKutusu(b), b.allocationByteCount)
    }

    @Synchronized
    fun bosalt() = bellek.clear()

    /** Nesnenin (zeminden koyu piksellerin) sınır kutusu, resmin oranıyla; boşsa tüm resim. */
    private fun sinirKutusu(b: Bitmap): Rect {
        val w = b.width
        val h = b.height
        val satir = IntArray(w)
        var x0 = w
        var x1 = -1
        var y0 = h
        var y1 = -1
        for (y in 0 until h) {
            b.getPixels(satir, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                // Gri: yeşil kanal parlaklıktır (565'te en ince kanal).
                if ((satir[x] shr 8 and 0xFF) < KUTU_ESIGI) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                    if (y < y0) y0 = y
                    y1 = y
                }
            }
        }
        if (x1 < 0) return Rect(0f, 0f, 1f, 1f)
        return Rect(x0.toFloat() / w, y0.toFloat() / h, (x1 + 1).toFloat() / w, (y1 + 1).toFloat() / h)
    }

    /** Sınır kutusuna sayılan pikselin üst parlaklığı (tarama gölgeleri dahil, WebP kenar gürültüsü hariç). */
    private const val KUTU_ESIGI = 200
}

/**
 * Çizilecek alanın piksel boyutundan örneklem (`inSampleSize`, 1/2/4/8): çözüm çizilen boyuttan küçük kalmasın diye
 * 2'nin kuvvetlerinden en büyüğü.
 * - Plaka (`ContentScale.Fit`): ölçek min(en / 960, boy / 640).
 * - Pul: nesnenin sınır kutusu pula sığdırılır; dik nesnenin kutusu kaynakta yaklaşık [PUL_KAYNAK_KENARI] pikseldir.
 */
fun gravurOrneklemi(enPx: Int, boyPx: Int, pul: Boolean): Int {
    if (enPx <= 0 || boyPx <= 0) return 1
    val olcek = if (pul) max(enPx, boyPx) / PUL_KAYNAK_KENARI else minOf(enPx / GRAVUR_ENI.toFloat(), boyPx / GRAVUR_BOYU.toFloat())
    var o = 1
    while (o < 8 && 1f / (o * 2) >= olcek) o *= 2
    return o
}

/** Pulda kaynağın kare kırpım kenarı (dik nesnenin sınır kutusu × pay, kaynak pikseli). */
private const val PUL_KAYNAK_KENARI = 560f
