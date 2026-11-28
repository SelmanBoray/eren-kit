package dev.eren.ajanda.ekran.sahne.veri

import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Immutable
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.ag.DuraklamaBildirimi
import dev.eren.ajanda.cekirdek.GecisNedeni
import dev.eren.ajanda.cekirdek.GecisOzeti
import dev.eren.ajanda.ekran.sahne.SahneEtkinligi
import dev.eren.ajanda.kimlik.GecisMetinleri
import dev.eren.ajanda.kimlik.GecisMetni
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Bugün'de gösterilecek bağlantı geçişi (AYARLAR.md §6): `sonGecis()`'in metni ([GecisMetinleri.gecis]).
 *
 * - [pencere]: `DEPO_DEGISTI` mutlaka görülmeli; pencere olarak açılır (dışına dokununca kapanmaz). Öteki geçişler
 *   (koparma, eşleşmeyi kaldırma) Bugün'ün başında kart.
 * - [isaretlendi]: ekranda çizildi ve uygulamanın işareti yazıldı ([GecisKaynagi.gosterildi]); kart ya da pencere
 *   kullanıcı "Tamam" diyene dek yine de durur (döndürmede kaybolmaz, yeniden de "açılmaz": giriş hareketi oynamaz).
 */
@Immutable
data class GecisGosterimi(
    val tsMs: Long,
    val neden: GecisNedeni,
    val metin: GecisMetni,
    val pencere: Boolean,
    val isaretlendi: Boolean = false,
)

/**
 * Geçiş deposunun dış dünyası: çekirdeğin `sonGecis()`'i ve Kol B'nin iki işareti ([DuraklamaBildirimi]). Üçü de
 * yalnız arka iş parçacığında çağrılır (çekirdek çağrısı ve tercih yazımı).
 */
interface GecisKaynagi {
    /** `Cekirdek.sonGecis()`; atabilir. */
    fun sonGecis(): GecisOzeti?

    /** `DuraklamaBildirimi.uygulamadaGosterilmeli(ctx, g)`: uygulama bu geçişi göstermeli mi. */
    fun gosterilmeli(g: GecisOzeti): Boolean

    /** `DuraklamaBildirimi.gecisGosterildi(ctx, tsMs)`: gösterildi (uygulamanın işareti; duraklama bildirimi kalkar). */
    fun gosterildi(tsMs: Long)

    companion object {
        /** Üretim kaynağı: süreç çekirdeği ([CekirdekErisimi]) ve uygulamanın tercihleri. */
        fun uretim(context: Context): GecisKaynagi {
            val u = context.applicationContext
            return object : GecisKaynagi {
                override fun sonGecis(): GecisOzeti? = CekirdekErisimi.al(u).sonGecis()
                override fun gosterilmeli(g: GecisOzeti): Boolean = DuraklamaBildirimi.uygulamadaGosterilmeli(u, g)
                override fun gosterildi(tsMs: Long) = DuraklamaBildirimi.gecisGosterildi(u, tsMs)
            }
        }

        /**
         * Bugün ekranının bağlamından üretim kaynağı: yalnız gerçekten [SahneEtkinligi] içinde çizilirken (ekranın
         * `LocalContext`'i). Test etkinliğinde ve önizlemede `null`: sahte çekirdekli testler süreç çekirdeğini açmaz
         * (UniFFI geri çağrı tabloları süreç başına tektir; bkz. `SahneKosucusu`).
         */
        fun etkinliktenKur(context: Context): GecisKaynagi? {
            var c: Context? = context
            while (c != null) {
                if (c is SahneEtkinligi) return uretim(c)
                c = (c as? ContextWrapper)?.baseContext
            }
            return null
        }
    }
}

/**
 * Bağlantı geçişinin (servis değişti, ayrıldı, eşleşme kaldırıldı) Bugün'deki gösterimi. [BugunDeposu]'nun kardeşi:
 * onun tek arka iş parçacığını ([arkada]) kullanır ve okumayı onun yaşam döngüsünden alır.
 *
 * Kural (koordinatör; sıra önemli):
 * 1. `sonGecis()` arka iş parçacığında okunur ([okuArkada]): açılışta (`basla`), yenilemede ve `Degisim.tumu`'da.
 * 2. [GecisKaynagi.gosterilmeli] doğruysa [gecis] yayınlanır (`DEPO_DEGISTI` pencere, öteki kart).
 * 3. Kart ya da pencere ekranda çizilince ekran [ekrandaGosterildi]'yi çağırır; ancak o zaman arkada
 *    [GecisKaynagi.gosterildi] yazılır. Yazılmazsa pencere yeniden açılır ve bildirim aynı geçişi yineler.
 * 4. "Tamam" ([kapat]) gösterimi kaldırır; aynı geçiş bu süreçte bir daha yayınlanmaz.
 *
 * Döndürme: gösterim depoda (ViewModel) durur; işaretlenmişi yeniden okuma kaldırmaz, kapatılmışı geri getirmez,
 * henüz çizilmemiş olanı da düşürmez. Süreç ölümü: işaretlendiyse geri gelmez, işaretlenmeden öldüyse yeniden çıkar.
 *
 * Hata sessizdir: `sonGecis()` atarsa gösterim değişmez (gösterge bağlantı sorununu zaten söyler).
 *
 * Koparma ya da eşleşmeyi kaldırma sonucu başka bir ekranda (Ayarlar; sonraki dilim) gösterildiyse o ekran
 * [sonucGosterildi]'yi çağırır: aynı geçiş Bugün'de kart olarak yeniden çıkmaz.
 */
class GecisDeposu internal constructor(
    private val arkada: (() -> Unit) -> Unit,
    kaynak: GecisKaynagi? = null,
) {
    @Volatile private var kaynak: GecisKaynagi? = kaynak

    /** Kullanıcının bu süreçte kapattığı ya da başka ekranda gösterilen son geçiş: yeniden yayınlanmaz. */
    @Volatile private var kapatilan: Long? = null

    private val _gecis = MutableStateFlow<GecisGosterimi?>(null)
    val gecis: StateFlow<GecisGosterimi?> = _gecis.asStateFlow()

    /** Kaynak bağlı mı (üretimde ekran bağlar; testte kurucudan). */
    val bagli: Boolean get() = kaynak != null

    /**
     * Ekranın bağlamından kaynak (bir kez; ana iş parçacığında, çekirdeğe girmez). İlk bağlanışta [oku] (açılıştaki
     * `basla` kaynak yokken geçmiş olabilir). Kaynak varsa hiçbir şey yapmaz: döndürmede yeniden okunmaz.
     */
    fun kaynakBagla(k: GecisKaynagi, okusun: Boolean = true) {
        synchronized(this) {
            if (kaynak != null) return
            kaynak = k
        }
        if (okusun) oku()
    }

    /** Arka iş parçacığında [okuArkada]. */
    fun oku() = arkada { okuArkada() }

    /** Yalnız arka iş parçacığında: `sonGecis()` ve gösterilmeli mi; sonucu [gecis]'e yazar. */
    internal fun okuArkada() {
        val k = kaynak ?: return
        val g: GecisOzeti? = try {
            k.sonGecis()
        } catch (_: Exception) {
            return
        } catch (_: LinkageError) {
            return
        }
        val yeni = if (g != null && g.tsMs != kapatilan && gosterilmeli(k, g)) gosterim(g) else null
        _gecis.update { simdi ->
            when {
                simdi != null && g != null && simdi.tsMs == g.tsMs -> simdi
                yeni != null -> yeni
                // Ekranda çizilmiş olan, kullanıcı kapatana dek kalır (işaretlendiği için artık "gösterilmeli" değil).
                simdi != null && simdi.isaretlendi -> simdi
                else -> null
            }
        }
    }

    private fun gosterilmeli(k: GecisKaynagi, g: GecisOzeti): Boolean = try {
        k.gosterilmeli(g)
    } catch (_: Exception) {
        false
    }

    /**
     * Ekran gösterimi çizdi (kart ya da pencere ilk kez ekranda; ana iş parçacığından). Arkada uygulamanın işareti
     * yazılır, sonra gösterim [GecisGosterimi.isaretlendi] olur. İşaretlenmişte bir şey yapmaz.
     */
    fun ekrandaGosterildi(h: GecisGosterimi) {
        if (h.isaretlendi) return
        arkada {
            if (isaretle(h.tsMs)) _gecis.update { s -> if (s != null && s.tsMs == h.tsMs) s.copy(isaretlendi = true) else s }
        }
    }

    /**
     * "Tamam": gösterimi kaldırır (ana iş parçacığında). Kapatılan gösterilmiştir; işaretlenmediyse (çizildiği anda
     * kapatıldı, arka iş sırada) işaret de yazılır.
     */
    fun kapat(h: GecisGosterimi) {
        kapatilan = h.tsMs
        _gecis.update { s -> if (s != null && s.tsMs == h.tsMs) null else s }
        if (!h.isaretlendi) arkada { isaretle(h.tsMs) }
    }

    /**
     * Koparma (`baglantiyiKopar`) ya da eşleşmeyi kaldırma (`eslesmeyiKaldir`) sonucu kullanıcıya **başka bir
     * ekranda** gösterildi (AYARLAR.md §2.3 adım 5; sonuç penceresi çizildikten sonra çağrılır). Arkada `sonGecis()`
     * okunur ve uygulamanın işareti onun `tsMs`'ine yazılır; aynı geçiş Bugün'de kart olarak çıkmaz (açıksa kalkar).
     * [yedek]: depo henüz bağlanmadıysa kullanılacak kaynak (ör. `GecisKaynagi.etkinliktenKur(LocalContext.current)`).
     */
    fun sonucGosterildi(yedek: GecisKaynagi? = null) {
        if (yedek != null) kaynakBagla(yedek, okusun = false)
        arkada {
            val k = kaynak ?: return@arkada
            val okunan: GecisOzeti? = try {
                k.sonGecis()
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
            val g = okunan ?: return@arkada
            if (isaretle(g.tsMs)) {
                kapatilan = g.tsMs
                _gecis.update { s -> if (s != null && s.tsMs == g.tsMs) null else s }
            }
        }
    }

    /** Arka iş parçacığında uygulamanın işareti; yazılamazsa `false` (sessiz). */
    private fun isaretle(tsMs: Long): Boolean {
        val k = kaynak ?: return false
        return try {
            k.gosterildi(tsMs)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        /** Geçişin gösterimi: metin Kol B'nin ([GecisMetinleri.gecis]); `DEPO_DEGISTI` pencere. */
        fun gosterim(g: GecisOzeti): GecisGosterimi = GecisGosterimi(
            tsMs = g.tsMs,
            neden = g.neden,
            metin = GecisMetinleri.gecis(g),
            pencere = g.neden == GecisNedeni.DEPO_DEGISTI,
        )
    }
}
