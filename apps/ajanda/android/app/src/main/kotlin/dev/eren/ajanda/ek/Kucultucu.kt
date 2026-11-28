package dev.eren.ajanda.ek

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Küçültmenin ayarları. Testler sınırları küçültüp kalite düşürmeyi küçük görsellerle sınar. */
internal data class KucultmeAyari(
    val azamiKenar: Int = EkSinirlari.HEDEF_KENAR,
    val azamiBayt: Int = EkSinirlari.EK_BAYT,
    val hedefBayt: Int = EkSinirlari.HEDEF_BAYT,
    /** Sırayla denenen JPEG kaliteleri. */
    val kaliteler: List<Int> = listOf(85, 80, 75, 70, 60, 50, 40),
    /** Bu kaliteye inildiyse [hedefBayt] aranmaz, [azamiBayt]'a sığması yeter. */
    val yumusakAltKalite: Int = 70,
    /**
     * Alt örneklemeyle çözülen ara görselin en çok piksel sayısı (ARGB_8888'de 4 bayt/piksel: 64 MiB).
     * Alt örnekleme 2'nin katıdır ve ara görselin uzun kenarı [azamiKenar]'ın iki katından küçük kalır,
     * yani varsayılan ayarda bu sınır zaten tutar; [azamiKenar] büyütülürse güvence olarak kalır.
     */
    val azamiCozumPiksel: Long = 4096L * 4096L,
    /** Kalite sırası bitince kenar bu oranla küçültülüp yeniden denenir; en çok [kenarDenemesi] kez. */
    val kenarOrani: Float = 0.75f,
    val kenarDenemesi: Int = 4,
)

internal class Kucultulmus(val veri: ByteArray, val genislik: Int, val yukseklik: Int, val kalite: Int)

/**
 * Görseli okur, EXIF yönünü uygular, en uzun kenarı [KucultmeAyari.azamiKenar]'a indirir ve JPEG olarak
 * yeniden kodlar. Yeniden kodlama EXIF'i (konum dahil) hiç yazmaz: çıktıda üstveri yoktur.
 *
 * Bellek: kaynak önce yalnız başlığıyla okunur, sonra `inSampleSize` (2'nin katı) ile çözülür; kaynağın
 * tamamı hiçbir zaman belleğe açılmaz. 50 MP (8160×6120) bir fotoğraf 2 ile örneklenir: ara görsel 4080×3060
 * (~50 MB), son görsel 2048×1536 (~12,6 MB). En kötü durum (kare, ara kenar 4095) ~64 MB + ~16 MB.
 */
internal object Kucultucu {

    fun kucult(kaynak: File, ayar: KucultmeAyari = KucultmeAyari()): Kucultulmus {
        val sinirlar = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        coz(kaynak, sinirlar)
        val w = sinirlar.outWidth
        val h = sinirlar.outHeight
        if (w <= 0 || h <= 0) throw EkHatasi.Desteklenmiyor("başlık okunamadı (${sinirlar.outMimeType ?: "bilinmeyen tür"})")

        val yon = yonuOku(kaynak)
        val ornek = ornekleme(w, h, ayar.azamiKenar, ayar.azamiCozumPiksel)
        val secenek = BitmapFactory.Options().apply {
            inSampleSize = ornek
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        val cozulen = coz(kaynak, secenek)
            ?: throw EkHatasi.Desteklenmiyor("çözülemedi (${sinirlar.outMimeType ?: "bilinmeyen tür"})")

        // Kenar küçültmesi gerçek boydan başlar (küçük görselde 2048'den değil).
        var kenar = minOf(ayar.azamiKenar, max(cozulen.width, cozulen.height))
        try {
            repeat(ayar.kenarDenemesi + 1) {
                val son = donusturVeKucult(cozulen, yon, kenar)
                try {
                    val kodlanan = sigdir(son, ayar)
                    if (kodlanan != null) return Kucultulmus(kodlanan.first, son.width, son.height, kodlanan.second)
                } finally {
                    if (son !== cozulen) son.recycle()
                }
                kenar = max(1, (kenar * ayar.kenarOrani).roundToInt())
            }
        } finally {
            cozulen.recycle()
        }
        throw EkHatasi.CokBuyuk("kenar $kenar px'e inildi, ${ayar.azamiBayt} bayta sığmadı")
    }

    /** Akışı kendimiz açıp kapatırız: dosya tutamacı çözücüde açık kalmasın (geçici dosya hemen silinir). */
    private fun coz(f: File, o: BitmapFactory.Options): Bitmap? =
        FileInputStream(f).use { BitmapFactory.decodeStream(BufferedInputStream(it, 64 * 1024), null, o) }

    /**
     * Alt örnekleme: ara görselin uzun kenarı [hedefKenar]'ın altına düşmeden en büyük 2 kuvveti; ayrıca
     * ara görsel [azamiPiksel]'i aşmasın. Sonuç ≥ 1.
     */
    fun ornekleme(w: Int, h: Int, hedefKenar: Int, azamiPiksel: Long = KucultmeAyari().azamiCozumPiksel): Int {
        val uzun = max(w, h)
        var s = 1
        while (uzun / (s * 2) >= hedefKenar) s *= 2
        while ((w.toLong() / s) * (h.toLong() / s) > azamiPiksel) s *= 2
        return s
    }

    /** Sonuç boyutu: uzun kenar [azamiKenar]'ı aşmaz, oran korunur, büyütülmez. (Döndürmeden önceki eksenler.) */
    fun hedefBoyut(w: Int, h: Int, azamiKenar: Int): Pair<Int, Int> {
        val uzun = max(w, h)
        if (uzun <= azamiKenar) return w to h
        val oran = azamiKenar.toDouble() / uzun
        return max(1, (w * oran).roundToInt()) to max(1, (h * oran).roundToInt())
    }

    private fun yonuOku(kaynak: File): Int = try {
        FileInputStream(kaynak).use { ExifInterface(it) }.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: Exception) {
        ExifInterface.ORIENTATION_NORMAL
    }

    /** EXIF yön değerinin dönüşümü (yalnız döndürme/aynalama; ölçek ve öteleme ayrı). */
    internal fun yonMatrisi(yon: Int): Matrix = Matrix().apply {
        when (yon) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
            else -> Unit
        }
    }

    /**
     * Ölçek + yön tek çizimde. Saydam pikseller beyaza oturur (JPEG'de saydamlık yok; yoksa siyah çıkar).
     * Yön normal ve ölçek 1 ise ve görsel saydam değilse kaynak olduğu gibi döner.
     */
    private fun donusturVeKucult(kaynak: Bitmap, yon: Int, azamiKenar: Int): Bitmap {
        val (tw, th) = hedefBoyut(kaynak.width, kaynak.height, azamiKenar)
        val yonVar = yon != ExifInterface.ORIENTATION_NORMAL && yon != ExifInterface.ORIENTATION_UNDEFINED
        if (!yonVar && tw == kaynak.width && th == kaynak.height && !kaynak.hasAlpha()) return kaynak

        val m = Matrix().apply { postScale(tw.toFloat() / kaynak.width, th.toFloat() / kaynak.height) }
        m.postConcat(yonMatrisi(yon))
        val kutu = RectF(0f, 0f, kaynak.width.toFloat(), kaynak.height.toFloat())
        m.mapRect(kutu)
        m.postTranslate(-kutu.left, -kutu.top)
        val ow = kutu.width().roundToInt().coerceAtLeast(1)
        val oh = kutu.height().roundToInt().coerceAtLeast(1)

        val cikti = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
        Canvas(cikti).apply {
            drawColor(Color.WHITE)
            drawBitmap(kaynak, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        }
        return cikti
    }

    /** Kaliteyi sırayla düşürür. Sığmazsa `null` (çağıran kenarı küçültür). */
    private fun sigdir(b: Bitmap, ayar: KucultmeAyari): Pair<ByteArray, Int>? {
        val tampon = ByteArrayOutputStream(256 * 1024)
        for (q in ayar.kaliteler) {
            tampon.reset()
            if (!b.compress(Bitmap.CompressFormat.JPEG, q, tampon)) throw EkHatasi.Desteklenmiyor("JPEG kodlanamadı")
            val n = tampon.size()
            if (n <= ayar.hedefBayt || (q <= ayar.yumusakAltKalite && n <= ayar.azamiBayt)) return tampon.toByteArray() to q
        }
        return null
    }
}
