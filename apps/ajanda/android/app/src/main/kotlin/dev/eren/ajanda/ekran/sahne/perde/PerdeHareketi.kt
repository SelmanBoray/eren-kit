package dev.eren.ajanda.ekran.sahne.perde

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min

/** Perdenin evreleri: perde kalkıyor, sahne açık (selam, alkış), perde iniyor, perde indi. */
enum class PerdeEvresi { ACILIYOR, SAHNE, INIYOR, KAPALI }

/**
 * Perdenin zaman çizelgesi (ms). Bütün hareket birkaç saatten türer: perdenin konumu, girişin ve selamın saatleri
 * (değerleri milisaniyedir, doğrusal ilerler; her oyuncu kendi kademesiyle okur). Böylece test saati ilerletince
 * kare belirlenimli olur.
 */
object PerdeZamani {
    /** Perde kalkmadan önce kapalı perdenin üstünde gün adı okunur. */
    const val BEKLEME_MS = 450
    const val KALKIS_MS = 1100
    /** Girişler perde yarı kalkınca başlar. */
    const val GIRIS_GECIKME_MS = 520
    const val GIRIS_MS = 640
    const val GIRIS_KADEME_MS = 110
    const val SELAM_ARASI_MS = 220
    const val SELAM_MS = 1000
    const val SELAM_KADEME_MS = 120
    const val PROGRAM_GECIKME_MS = 700
    const val PROGRAM_MS = 620
    const val CICEK_MS = 780
    const val SON_GECIKME_MS = 620
    const val SON_MS = 700
    const val CICEK_SINIRI = 16

    fun girisSuresi(n: Int): Float = if (n <= 0) 0f else (GIRIS_MS + (n - 1) * GIRIS_KADEME_MS).toFloat()
    fun selamSuresi(n: Int): Float = if (n <= 0) 0f else (SELAM_MS + (n - 1) * SELAM_KADEME_MS).toFloat()

    /** [i]. oyuncunun girişi, 0..1 (giriş saatinden). */
    fun giris(i: Int, saatMs: Float): Float = ((saatMs - i * GIRIS_KADEME_MS) / GIRIS_MS).coerceIn(0f, 1f)

    /** [i]. dalga sırasındaki oyuncunun selam ilerlemesi (kırpılmaz; [selamEgrisi] dışını 0 sayar). */
    fun selam(i: Int, saatMs: Float): Float = (saatMs - i * SELAM_KADEME_MS) / SELAM_MS

    /** Perdenin kalkışı: ağır kumaş, yavaş başlar, yukarıda yavaşlar. */
    val KALKIS = CubicBezierEasing(0.55f, 0f, 0.25f, 1f)
}

/** Giriş: biraz aşıp oturan (geri esneyen) eğri, 0..1 (tepede ~1.08). */
fun girisEgrisi(p: Float): Float {
    val x = p.coerceIn(0f, 1f)
    val c1 = 1.9f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

/**
 * Selam: 0 dik, 1 tam eğilmiş. Hızlı eğilir (ilk %30), bir an durur, yavaşça doğrulur; sonunda hafif geriye
 * (dikleşerek, -0.08) gidip oturur: "teşekkürler" der gibi.
 */
fun selamEgrisi(p: Float): Float = when {
    p <= 0f || p >= 1f -> 0f
    p < 0.30f -> 1f - kup(1f - p / 0.30f)
    p < 0.50f -> 1f
    p < 0.86f -> {
        val t = (p - 0.50f) / 0.36f
        val e = if (t < 0.5f) 4f * t * t * t else 1f - kup(-2f * t + 2f) / 2f
        1f - 1.08f * e
    }
    else -> {
        val t = (p - 0.86f) / 0.14f
        -0.08f * (1f - t * t * (3f - 2f * t))
    }
}

/** Düşüp seken çiçeğin yolu (CSS `easeOutBounce`), 0..1. */
fun ziplama(p: Float): Float {
    val x = p.coerceIn(0f, 1f)
    val n = 7.5625f
    val d = 2.75f
    return when {
        x < 1f / d -> n * x * x
        x < 2f / d -> (x - 1.5f / d).let { n * it * it + 0.75f }
        x < 2.5f / d -> (x - 2.25f / d).let { n * it * it + 0.9375f }
        else -> (x - 2.625f / d).let { n * it * it + 0.984375f }
    }
}

private fun kup(x: Float) = x * x * x

/** Belirlenimli 0..1 karışım (çiçek yerleri, el yazısının eğimi: aynı sıra her zaman aynı yere düşer). */
internal fun karisik(i: Int, tuz: Int): Float {
    var h = i * 374761393 + tuz * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

/** Alkışta sahneye atılan çiçek: yeri sırasından gelir; [dusus] 0 → 1 düşüşü. */
@Stable
class Cicek internal constructor(val sira: Int, baslangic: Float) {
    val dusus = Animatable(baslangic)
    /** Sahne genişliğinde yatay yer (0..1, kenar perdelerinin içinde). */
    val x: Float = 0.14f + 0.72f * karisik(sira, 11)
    /** Zeminde derinlik (0 arka, 1 ön). */
    val derinlik: Float = 0.25f + 0.7f * karisik(sira, 23)
    val aci: Float = -70f + 140f * karisik(sira, 37)
    val pembe: Boolean = karisik(sira, 41) < 0.55f
}

/**
 * Perdenin hareket durumu. Hareket azaltılmışsa ([azalt]) perde baştan açık, herkes yerinde, selam yok; perde inişi
 * kısa bir solmadır (SAHNE.md §6: azaltılmış kipte yalnız kısa solma kalır).
 */
@Stable
class PerdeDurumu(private val azalt: Boolean, oyuncuSayisi: Int) {
    /** Sahnedeki oyuncu sayısı; perde açıkken değişebilir ([kadroDegisti]). */
    private var oyuncuSayisi = oyuncuSayisi
    /** Giriş bitti: bundan sonra gelen oyuncu yerinde belirir. */
    private var girisBitti = azalt
    /** 1 perde inik (sahneyi örter), 0 kalkık. */
    val perde = Animatable(if (azalt) 0f else 1f)
    val perdeAlfa = Animatable(1f)
    /** Giriş saati (ms). */
    val giris = Animatable(if (azalt) PerdeZamani.girisSuresi(oyuncuSayisi) else 0f)
    /** Selam saati (ms); dalga bitince [PerdeZamani.selamSuresi]'nde durur (herkes dik). */
    val selam = Animatable(if (azalt) PerdeZamani.selamSuresi(oyuncuSayisi) else 0f)
    /** Program yazılarının girişi, 0..1. */
    val program = Animatable(if (azalt) 1f else 0f)
    /** Perde indikten sonra kapanış sözü ve lamba, 0..1. */
    val son = Animatable(0f)
    var evre by mutableStateOf(if (azalt) PerdeEvresi.SAHNE else PerdeEvresi.ACILIYOR)
        private set
    val cicekler = mutableStateListOf<Cicek>()
    private var alkisSayisi = 0

    /** Açılış: perde kalkar, oyuncular sahneye çıkar, selam dalgası geçer. */
    suspend fun ac() {
        if (azalt || evre != PerdeEvresi.ACILIYOR) return
        coroutineScope {
            delay(PerdeZamani.BEKLEME_MS.toLong())
            // Beklerken perde indirildiyse açılış yok (yoksa inik perde ardından yeniden kalkardı).
            if (evre != PerdeEvresi.ACILIYOR) return@coroutineScope
            launch {
                delay(PerdeZamani.GIRIS_GECIKME_MS.toLong())
                // Giriş sürerken kadro büyürse yeni gelenler de sırayla girer.
                var g = PerdeZamani.girisSuresi(oyuncuSayisi)
                while (giris.value < g) {
                    giris.animateTo(g, tween((g - giris.value).toInt(), easing = LinearEasing))
                    g = PerdeZamani.girisSuresi(oyuncuSayisi)
                }
                girisBitti = true
                delay(PerdeZamani.SELAM_ARASI_MS.toLong())
                selamEt()
            }
            launch {
                delay(PerdeZamani.PROGRAM_GECIKME_MS.toLong())
                program.animateTo(1f, tween(PerdeZamani.PROGRAM_MS, easing = SahneHareket.YUMUSAK))
            }
            perde.animateTo(0f, tween(PerdeZamani.KALKIS_MS, easing = PerdeZamani.KALKIS))
            if (evre == PerdeEvresi.ACILIYOR) evre = PerdeEvresi.SAHNE
        }
    }

    private suspend fun selamEt() {
        if (azalt || oyuncuSayisi == 0) return
        val s = PerdeZamani.selamSuresi(oyuncuSayisi)
        selam.snapTo(0f)
        selam.animateTo(s, tween(s.toInt(), easing = LinearEasing))
        // Selam sürerken kadro değiştiyse dalganın sonu yeni sayıya oturur (herkes dik).
        val son = PerdeZamani.selamSuresi(oyuncuSayisi)
        if (selam.value != son) selam.snapTo(son)
    }

    /**
     * Sahnedeki oyuncu sayısı değişti (perde açıkken başka cihazdan bir iş bitti ya da yeniden açıldı). Perde baştan
     * oynamaz, inikse kalkmaz: giriş sürüyorsa yeni sayıyla sürer; bittiyse herkes yerinde ve dik durur.
     */
    suspend fun kadroDegisti(n: Int) {
        if (n == oyuncuSayisi) return
        oyuncuSayisi = n
        if (!girisBitti) return
        giris.snapTo(PerdeZamani.girisSuresi(n))
        if (!selam.isRunning) selam.snapTo(PerdeZamani.selamSuresi(n))
    }

    /** Alkış: sahneye bir çiçek düşer, oyuncular yeniden selam verir. Perde açıkken ve sahnede biri varken. */
    fun alkisla(kapsam: CoroutineScope) {
        if (evre != PerdeEvresi.SAHNE || oyuncuSayisi == 0) return
        val c = Cicek(alkisSayisi++, if (azalt) 1f else 0f)
        cicekler += c
        while (cicekler.size > PerdeZamani.CICEK_SINIRI) cicekler.removeAt(0)
        if (azalt) return
        kapsam.launch { c.dusus.animateTo(1f, tween(PerdeZamani.CICEK_MS, easing = LinearEasing)) }
        kapsam.launch { selamEt() }
    }

    /** Perdeyi indirir. Ağır perde yayla iner, yere değince bir kez seker; sonra kapanış sözü belirir. */
    fun indir(kapsam: CoroutineScope) {
        if (evre == PerdeEvresi.INIYOR || evre == PerdeEvresi.KAPALI) return
        evre = PerdeEvresi.INIYOR
        kapsam.launch {
            if (azalt) {
                perde.snapTo(1f)
                perdeAlfa.snapTo(0f)
                launch { son.animateTo(1f, tween(SahneHareket.AZ_SOLMA_MS)) }
                perdeAlfa.animateTo(1f, tween(SahneHareket.AZ_SOLMA_MS))
            } else {
                launch {
                    delay(PerdeZamani.SON_GECIKME_MS.toLong())
                    son.animateTo(1f, tween(PerdeZamani.SON_MS, easing = SahneHareket.YUMUSAK))
                }
                perde.animateTo(1f, spring(dampingRatio = INIS_SONUMU, stiffness = INIS_SERTLIGI))
            }
            evre = PerdeEvresi.KAPALI
        }
    }

    companion object {
        const val INIS_SONUMU = 0.58f
        const val INIS_SERTLIGI = 95f
    }
}

// -------------------------------------------------------------------------------------------------
// Sahne yerleşimi (saf, dp cinsinden): oyuncuların yeri ve boyu
// -------------------------------------------------------------------------------------------------

/** Bir oyuncunun sahnedeki yeri (dp): sol [x], tabanı [alt], genişlik [g], yükseklik [y]. [dalga]: selam sırası (soldan). */
data class OyuncuYeri(val sira: Int, val x: Float, val alt: Float, val g: Float, val y: Float, val arka: Boolean, val dalga: Int) {
    val ust: Float get() = alt - y
    val sag: Float get() = x + g
}

/** [yerler] çizim sırasıyla (önce arka sıra); [fazla] "+N" rozetinin yuvası. */
data class SahneYerlesimi(val zeminUst: Float, val yerler: List<OyuncuYeri>, val fazla: OyuncuYeri?)

object SahneOlcusu {
    /** Yan perdelerin sahneye girdiği genişlik (dp). */
    const val KENAR = 26f
    const val IC_PAY = 8f
    const val ARALIK = 10f
    const val ORAN = 0.86f
    const val EN_BUYUK = 150f
    /** Arka sıra ön sıranın bu oranında (uzaklık). */
    const val ARKA_OLCEK = 0.74f

    /**
     * [g] × [h] sahnede, [ust] saçağın altı. Oyuncular kenar perdelerinin içinde kalır, tepeleri saçağa değmez.
     */
    fun kur(g: Float, h: Float, ust: Float, d: Dizilis): SahneYerlesimi {
        val zeminUst = ust + (h - ust) * 0.62f
        val derinlik = h - zeminUst
        val genislik = g - 2f * (KENAR + IC_PAY)
        val tekSira = d.arka == 0 && d.fazla == 0
        val onAlt = if (tekSira) zeminUst + derinlik * 0.70f else h - derinlik * 0.12f
        val arkaAlt = zeminUst + derinlik * 0.34f
        fun sigdir(n: Int) = if (n <= 0) 0f else (genislik - (n - 1) * ARALIK) / n
        val onG = min(min(EN_BUYUK, sigdir(d.on)), (onAlt - ust - 30f) / ORAN).coerceAtLeast(0f)
        val arkaN = d.arka + if (d.fazla > 0) 1 else 0
        val arkaG = min(min(onG * ARKA_OLCEK, sigdir(arkaN)), (arkaAlt - ust - 22f) / ORAN).coerceAtLeast(0f)
        fun sira(n: Int, w: Float, alt: Float, bas: Int, arka: Boolean): List<OyuncuYeri> {
            val toplam = n * w + (n - 1).coerceAtLeast(0) * ARALIK
            val x0 = (g - toplam) / 2f
            return List(n) { OyuncuYeri(bas + it, x0 + it * (w + ARALIK), alt, w, w * ORAN, arka, 0) }
        }
        val on = sira(d.on, onG, onAlt, 0, false)
        val arkaTum = sira(arkaN, arkaG, arkaAlt, d.on, true)
        val arka = arkaTum.take(d.arka)
        val fazla = if (d.fazla > 0) arkaTum.last() else null
        val dalga = (arka + on).sortedBy { it.x + it.g / 2f }.withIndex().associate { (k, y) -> y.sira to k }
        val yerler = (arka + on).map { it.copy(dalga = dalga.getValue(it.sira)) }
        return SahneYerlesimi(zeminUst, yerler, fazla)
    }
}
