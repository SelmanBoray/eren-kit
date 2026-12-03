package dev.eren.ajanda.ek

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ek.EkGorselDurumu.Bozuk
import dev.eren.ajanda.ek.EkGorselDurumu.Hazir
import dev.eren.ajanda.ek.EkGorselDurumu.Yok
import dev.eren.ajanda.ek.EkGorselDurumu.Yukleniyor
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.Simge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Önizlemeler ve testler için depo. Verilmezse [EkDeposu.al] kullanılır.
 */
val LocalEkDeposu = staticCompositionLocalOf<EkDeposu?> { null }

/**
 * Bir ekin (fotoğrafın) görseli.
 *
 * - Görsel arka planda, kutunun piksel boyutuna göre alt örneklenerek çözülür ve bellek önbelleğine
 *   ([EkGorselOnbellegi]) girer; kaydırıp geri gelince önbellekten anında çizilir, yer tutucu görünmez.
 * - Yüklenirken sakin bir yer tutucu: düz `Sahne.defter.kagitKart` (yazı, simge, hareket yok). Yüklenince görsel
 *   240 ms'de belirir; hareket azaltılmışsa solma yok, görsel doğrudan gelir.
 * - Dosya bu cihazda yoksa gri yer tutucu: simge ve "Bu cihazda değil" (küçük kutuda yalnız simge). Dosya
 *   sonradan gelirse (eşitleme, yedekten geri yükleme) kendiliğinden yeniden bakar.
 * - Biçim yoktur: köşe yuvarlaklığını ve eğikliği çağıran verir (ör. `Modifier.clip(RoundedCornerShape(20.dp))`,
 *   SAHNE.md §3.7). Boyut da çağırandan gelmeli (ör. `fillMaxWidth().aspectRatio(4f / 3f)`): kutu 0 boyutluysa
 *   görsel çözülmez.
 *
 * @param kirp `true`: kutuyu kaplar ve taşanı kırpar (`ContentScale.Crop`, kapak ve levha); `false`: tamamı
 *   görünür (`ContentScale.Fit`, büyütme ekranı).
 */
@Composable
fun EkGorseli(ekId: String, contentDescription: String?, modifier: Modifier = Modifier, kirp: Boolean = true) {
    val context = LocalContext.current
    val depo = LocalEkDeposu.current ?: remember(context) { EkDeposu.al(context) }
    var kutu by remember { mutableStateOf(IntSize.Zero) }
    var durum by remember(ekId) {
        mutableStateOf(EkGorselOnbellegi.bul(ekId)?.let { Hazir(it.resim, anlik = true) } ?: Yukleniyor)
    }

    LaunchedEffect(ekId, kutu, kirp, depo) {
        if (kutu.width <= 0 || kutu.height <= 0) return@LaunchedEffect
        // Depo her değişince (ek silindi, eşitlemeyle geldi) yeniden bakılır; önbellekte yeterli boyda varsa iş yok.
        DosyaEkDeposu.surum.collectLatest {
            val onceki = durum
            val g = EkGorselOnbellegi.bul(ekId)
            if (g != null && g.yeterli(kutu, kirp)) {
                if (onceki !is Hazir || onceki.resim !== g.resim) durum = Hazir(g.resim, anlik = onceki !is Yukleniyor)
                return@collectLatest
            }
            val yeni = EkGorselCozucu.yukle(depo, ekId, kutu, kirp)
            // Görsel zaten görünüyorsa (çözünürlük yükseltme) solmadan yer değiştirir.
            durum = if (yeni is Hazir && onceki !is Yukleniyor) Hazir(yeni.resim, anlik = true) else yeni
        }
    }

    EkGorseliIcerik(durum, contentDescription, kirp, modifier.onSizeChanged { kutu = it })
}

/** Görselin durumu. Testler ve ekran görüntüleri her durumu doğrudan çizebilsin diye ayrı. */
internal sealed interface EkGorselDurumu {
    val ad: String

    data object Yukleniyor : EkGorselDurumu { override val ad = "yukleniyor" }

    /** Ek kayıtta var ama dosyası bu cihazda değil. */
    data object Yok : EkGorselDurumu { override val ad = "yok" }

    /** Dosya var ama çözülemedi. */
    data object Bozuk : EkGorselDurumu { override val ad = "bozuk" }

    /** [anlik]: önbellekten ya da çözünürlük yükseltmesi; solma oynamaz. */
    class Hazir(val resim: ImageBitmap, val anlik: Boolean) : EkGorselDurumu { override val ad = "hazir" }
}

/** Testlerin durumu okuduğu anlam anahtarı. */
internal val EkGorselDurumAnahtari = SemanticsPropertyKey<String>("EkGorselDurumu")

/** Yüklenen görselin belirişi: hareket azaltılmışsa yok (anında). */
internal fun belirmeEgrisi(hareket: SahneHareket): AnimationSpec<Float> =
    if (hareket.azalt) snap() else tween(SahneHareket.SOLMA_MS, easing = SahneHareket.YUMUSAK)

@Composable
internal fun EkGorseliIcerik(durum: EkGorselDurumu, contentDescription: String?, kirp: Boolean, modifier: Modifier = Modifier) {
    val okunan = when (durum) {
        Yok -> contentDescription?.let { "$it, bu cihazda değil" }
        Bozuk -> contentDescription?.let { "$it, açılamadı" }
        else -> contentDescription
    }
    val anlam = Modifier.clearAndSetSemantics {
        if (okunan != null) {
            this.contentDescription = okunan
            role = Role.Image
        }
        this[EkGorselDurumAnahtari] = durum.ad
    }
    when (durum) {
        Yukleniyor -> Box(modifier.then(anlam).background(Sahne.defter.kagitKart))
        Yok -> YerTutucu(EkSimgeleri.BuradaDegil, "Bu cihazda değil", modifier.then(anlam))
        Bozuk -> YerTutucu(EkSimgeleri.Bozuk, "Açılamadı", modifier.then(anlam))
        is Hazir -> {
            val hareket = Sahne.hareket
            val alfa = remember(durum.resim) { Animatable(if (durum.anlik || hareket.azalt) 1f else 0f) }
            LaunchedEffect(durum.resim) { if (alfa.value < 1f) alfa.animateTo(1f, belirmeEgrisi(hareket)) }
            Box(modifier.then(anlam)) {
                if (alfa.value < 1f) Box(Modifier.matchParentSize().background(Sahne.defter.kagitKart))
                Image(
                    bitmap = durum.resim,
                    contentDescription = null,
                    contentScale = if (kirp) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.matchParentSize().graphicsLayer { alpha = alfa.value },
                )
            }
        }
    }
}

/**
 * Gri yer tutucu: ortada simge ve (yer varsa) kısa yazı; `kagitKart` zemin, `kursun` mürekkep. Koyu temada mürekkep
 * kurşundan %30 açık: fotoğraf karesi koyuda ×0.85 karartılır (`KapakKarartmasi`), kurşun orada 4,48:1'e iner; bu ton
 * karartılmışken 5,67:1 (karartmasız 7,35:1). Açıkta kurşun/kart 4,76:1.
 */
@Composable
private fun YerTutucu(simge: ImageVector, yazi: String, modifier: Modifier) {
    val d = Sahne.defter
    val murekkep = if (d.koyu) lerp(d.kursun, d.murekkep, KOYU_YER_TUTUCU_ACIKLIGI) else d.kursun
    BoxWithConstraints(modifier.background(Sahne.defter.kagitKart), contentAlignment = Alignment.Center) {
        val yaziSigar = maxWidth >= 112.dp && maxHeight >= 76.dp
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(8.dp),
        ) {
            Simge(simge, aciklama = null, modifier = Modifier.size(if (yaziSigar) 26.dp else 20.dp), renk = murekkep)
            if (yaziSigar) {
                Metin(
                    yazi,
                    stil = Sahne.yazi.kucuk.copy(textAlign = TextAlign.Center),
                    renk = murekkep,
                    satirSiniri = 2,
                )
            }
        }
    }
}

/** Koyu temada yer tutucunun mürekkebinin kurşundan mürekkebe doğru açıklığı. */
private const val KOYU_YER_TUTUCU_ACIKLIGI = 0.3f

/** Yer tutucu simgeleri: `Simgeler` ile aynı dil (24 birim, yuvarlak uçlu 1,8 çizgi). */
internal object EkSimgeleri {
    private fun cizgi(ad: String, vararg yollar: String): ImageVector =
        ImageVector.Builder(name = ad, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .apply {
                for (y in yollar) {
                    addPath(
                        pathData = addPathNodes(y),
                        fill = null,
                        stroke = SolidColor(Color.Black),
                        strokeLineWidth = 1.8f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                }
            }.build()

    private const val CERCEVE = "M5.5 5.5h13a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z"
    private const val DAG = "M3.5 15.5l4.5-4.2 3.6 3.3 2.4-2.1 4.5 4"

    /** Çerçeve, dağ ve üstünden geçen çizgi: fotoğraf burada değil. */
    val BuradaDegil = cizgi("ek_burada_degil", CERCEVE, DAG, "M4 3.5l16 17")

    /** Çerçeve ve ünlem: dosya var ama açılamadı. */
    val Bozuk = cizgi("ek_bozuk", CERCEVE, "M12 8.8v3.8", "M12 15.4v.1")
}

/**
 * Çözülmüş görsellerin bellek önbelleği (`ek_id` → en son çözülen boy). Boyutu uygulama yığınının 1/8'i,
 * en çok 64 MB. Girdi, kutuyu karşılamıyorsa (daha büyük bir kutuda gösterilecekse) yeniden çözülür ve
 * büyüğüyle değiştirilir.
 */
internal object EkGorselOnbellegi {
    class Girdi(val resim: ImageBitmap, val genislik: Int, val yukseklik: Int, val tam: Boolean, val bayt: Int) {
        /** Bu girdi [kutu]'yu bulanıklaşmadan doldurur mu (%5 pay). */
        fun yeterli(kutu: IntSize, kirp: Boolean): Boolean {
            if (tam) return true
            val sx = kutu.width.toFloat() / genislik
            val sy = kutu.height.toFloat() / yukseklik
            return (if (kirp) max(sx, sy) else min(sx, sy)) <= 1.05f
        }
    }

    private val sigim: Int = min(Runtime.getRuntime().maxMemory() / 8, 64L * 1024 * 1024).toInt()

    private val lru = object : LruCache<String, Girdi>(sigim) {
        override fun sizeOf(key: String, value: Girdi) = value.bayt
    }

    fun bul(ekId: String): Girdi? = lru.get(ekId)

    fun koy(ekId: String, girdi: Girdi) {
        val eski = lru.get(ekId)
        // Daha küçüğü büyüğün yerine geçmesin (aynı ek iki ayrı boyda gösteriliyorsa).
        if (eski == null || girdi.tam || (!eski.tam && girdi.genislik >= eski.genislik)) lru.put(ekId, girdi)
    }

    fun cikar(ekId: String) {
        lru.remove(ekId)
    }

    fun temizle() = lru.evictAll()
}

/** Arka planda çözme: aynı anda en çok üç dosya (kaydırmada disk ve işlemciyi boğmasın). */
internal object EkGorselCozucu {
    private val sinir = Semaphore(3)

    suspend fun yukle(depo: EkDeposu, ekId: String, kutu: IntSize, kirp: Boolean): EkGorselDurumu =
        withContext(Dispatchers.IO) {
            sinir.withPermit {
                val dosya = depo.dosya(ekId) ?: return@withPermit Yok
                val girdi = try {
                    coz(dosya.path, kutu, kirp)
                } catch (_: OutOfMemoryError) {
                    EkGorselOnbellegi.temizle()
                    null
                } ?: return@withPermit if (depo.dosya(ekId) == null) Yok else Bozuk
                EkGorselOnbellegi.koy(ekId, girdi)
                // Bu kutu için çözüleni göster, önbellekteki (belki başka kutunun daha büyük) girdiyi değil: aynı ek
                // iki boyda aynı anda çözülürken hangisinin önce bittiğine göre küçük kutu farklı görsel çizerdi.
                Hazir(girdi.resim, anlik = false)
            }
        }

    private fun akistan(yol: String, o: BitmapFactory.Options): Bitmap? = try {
        FileInputStream(yol).use { BitmapFactory.decodeStream(BufferedInputStream(it, 64 * 1024), null, o) }
    } catch (_: IOException) {
        null
    }

    /**
     * Kutuyu karşılayan en küçük boyda çözer: önce alt örnekleme (2'nin katı), sonra hâlâ %25'ten fazla
     * büyükse tam kutu boyuna ölçekleme. Depodaki dosyalar zaten döndürülmüş ve EXIF'sizdir.
     */
    internal fun coz(yol: String, kutu: IntSize, kirp: Boolean): EkGorselOnbellegi.Girdi? {
        val sinirlar = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        akistan(yol, sinirlar)
        val w = sinirlar.outWidth
        val h = sinirlar.outHeight
        if (w <= 0 || h <= 0) return null
        val sx = kutu.width.toDouble() / w
        val sy = kutu.height.toDouble() / h
        val s = if (kirp) max(sx, sy) else min(sx, sy)
        val tam = s >= 1.0
        val tw = if (tam) w else max(1, ceil(w * s).toInt())
        val th = if (tam) h else max(1, ceil(h * s).toInt())
        var ornek = 1
        while (w / (ornek * 2) >= tw && h / (ornek * 2) >= th) ornek *= 2
        val secenek = BitmapFactory.Options().apply {
            inSampleSize = ornek
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var b = akistan(yol, secenek) ?: return null
        if (!tam && b.width > tw * 1.25f) {
            val k = Bitmap.createScaledBitmap(b, tw, th, true)
            if (k !== b) b.recycle()
            b = k
        }
        b.prepareToDraw()
        return EkGorselOnbellegi.Girdi(b.asImageBitmap(), b.width, b.height, tam, b.allocationByteCount)
    }
}
