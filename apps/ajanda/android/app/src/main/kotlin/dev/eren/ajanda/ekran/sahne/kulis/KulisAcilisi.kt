package dev.eren.ajanda.ekran.sahne.kulis

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

/**
 * Bir Kulis açılışının hakları (KULIS.md §5.4, §8.2).
 * @property oturum kaçıncı oturum (1'den): 10 dakikadan sık açılışlar aynı oturumdur.
 * @property girisOynasin oturumun ilk açılışı: yazılış ve halka süpürmesi oynar; 10 dk içindeki ikinci açılışta yalnız
 *   kâğıt girişi (§8.2 son satır).
 */
@Immutable
data class KulisAcilisi(val oturum: Int, val girisOynasin: Boolean) {
    /** Halkanın okuma alanında "Halkada parmağını gezdir…" ipucu: ilk üç oturumda (§5.4). */
    val ipucu: Boolean get() = oturum <= KulisAcilisKurali.IPUCU_OTURUMU
}

/**
 * Açılışları sayan defter. "İlk üç açılış" uygulama yeniden başlasa da sürmeli; bu yüzden uygulamada kalıcıdır
 * ([TercihliAcilisDefteri]). 10 dakika kuralı da aynı kayıttan okunur: süreç ölse bile 10 dakika içinde yeniden açılan
 * Kulis süpürmeyi tekrarlamaz.
 */
fun interface KulisAcilisDefteri {
    /** Bir açılışı kaydeder ve bu açılışın haklarını döndürür. */
    fun acildi(): KulisAcilisi
}

/**
 * Saf kural. Oturum, bir önceki açılıştan [OTURUM_ARASI_MS]'den uzun süre sonra (ya da cihaz yeniden başladıktan
 * sonra: `elapsedRealtime` geri gider) başlar. "İlk üç açılış"ı oturumla saymak bilinçli: art arda kapatıp açmak
 * ipucunu öğrenilmeden tüketmesin.
 */
internal object KulisAcilisKurali {
    const val OTURUM_ARASI_MS = 10 * 60_000L
    const val IPUCU_OTURUMU = 3

    /** Defterin tuttuğu: son oturumun sırası (0: hiç açılmadı) ve son açılışın `elapsedRealtime`'ı. */
    data class Kayit(val oturum: Int = 0, val sonMs: Long? = null)

    fun sonraki(onceki: Kayit, simdiMs: Long): Pair<Kayit, KulisAcilisi> {
        val son = onceki.sonMs
        val yeni = onceki.oturum == 0 || son == null || simdiMs < son || simdiMs - son > OTURUM_ARASI_MS
        val oturum = if (yeni) onceki.oturum + 1 else onceki.oturum
        return Kayit(oturum, simdiMs) to KulisAcilisi(oturum, girisOynasin = yeni)
    }
}

/** Uygulamanın defteri: [SharedPreferences]'ta (`ajanda_kulis`). */
class TercihliAcilisDefteri(
    private val tercih: SharedPreferences,
    private val saat: () -> Long = SystemClock::elapsedRealtime,
) : KulisAcilisDefteri {
    override fun acildi(): KulisAcilisi = synchronized(this) {
        val onceki = KulisAcilisKurali.Kayit(
            oturum = tercih.getInt(OTURUM, 0),
            sonMs = if (tercih.contains(SON_MS)) tercih.getLong(SON_MS, 0L) else null,
        )
        val (kayit, acilis) = KulisAcilisKurali.sonraki(onceki, saat())
        tercih.edit().putInt(OTURUM, kayit.oturum).putLong(SON_MS, kayit.sonMs ?: 0L).apply()
        acilis
    }

    companion object {
        const val DOSYA = "ajanda_kulis"
        private const val OTURUM = "acilis_oturumu"
        private const val SON_MS = "son_acilis_ms"

        fun ac(context: Context) = TercihliAcilisDefteri(context.applicationContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE))
    }
}

/** Bellekteki defter (önizleme, test): süreç ömrünce sayar. */
class BellekteAcilisDefteri(private val saat: () -> Long = SystemClock::elapsedRealtime) : KulisAcilisDefteri {
    private var kayit = KulisAcilisKurali.Kayit()

    override fun acildi(): KulisAcilisi = synchronized(this) {
        val (k, a) = KulisAcilisKurali.sonraki(kayit, saat())
        kayit = k
        a
    }
}

/** Uygulamada kalıcı defter; önizlemede bellekte. */
@Composable
fun rememberKulisAcilisDefteri(): KulisAcilisDefteri {
    val onizleme = LocalInspectionMode.current
    val baglam = LocalContext.current
    return remember(onizleme, baglam) { if (onizleme) BellekteAcilisDefteri() else TercihliAcilisDefteri.ac(baglam) }
}

/** Bu açılışta halkanın ipucu gösterilsin mi ([KulisSahnesi] verir; yuva sözleşmesine dokunmadan halkaya ulaşır). */
internal val LocalKulisIpucu = staticCompositionLocalOf { false }
