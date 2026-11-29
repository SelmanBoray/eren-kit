package dev.eren.ajanda.ekran.sahne.kulis.kadro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import java.time.LocalDate

/**
 * Kadrodan seçilen uygulama, gün başına (KULIS.md §1.3 madde 2, §5.7, §7.1): satıra dokununca halkada yalnız o
 * uygulamanın dilimleri tam renkte kalır. Kadro ile halka iki ayrı yuvadır ve iskelet aralarında yol taşımaz
 * ([KulisYuvaBaglami]'nda seçim alanı yok); ikisi bu tutucuyu [LocalKadroVurgusu]'ndan okur.
 *
 * Ömür: seçim, kadro bölümü o günün sayfasında durdukça yaşar; bölüm bileşimden çıkınca (sayfa atılınca, Kulis
 * kapanınca) bırakılır. Halka yuvası bağlanırken:
 *
 * ```
 * halka = { b ->
 *     val secim = kadroSecimi(b)              // null: seçim yok
 *     KulisHalkasi(..., vurguluPaket = secim?.paket)
 *     // okuma alanında secim?.okuma ("Akış: bugün 1 sa 05 dk, 9 oturum"); halka dışına dokununca:
 *     // LocalKadroVurgusu.current.birak(b.gun.tarih)
 * }
 * ```
 */
@Stable
class KadroVurgusu {
    private val secim = mutableStateMapOf<LocalDate, String>()

    /** [tarih] gününde seçili paket. */
    fun paket(tarih: LocalDate): String? = secim[tarih]

    fun sec(tarih: LocalDate, paket: String) {
        secim[tarih] = paket
    }

    fun birak(tarih: LocalDate) {
        secim.remove(tarih)
    }

    /** Satıra dokunma: seçili satırsa bırakır, değilse seçer (§5.7 "aynı satıra dokununca geri döner"). */
    fun degistir(tarih: LocalDate, paket: String) {
        if (secim[tarih] == paket) birak(tarih) else sec(tarih, paket)
    }
}

private val ORTAK_VURGU = KadroVurgusu()

/** Kadro ile halkanın paylaştığı seçim. Varsayılan süreç boyunca tek tutucudur; testler kendi tutucusunu verir. */
val LocalKadroVurgusu = staticCompositionLocalOf { ORTAK_VURGU }

/**
 * Halkaya giden seçim. [paket] halkanın `vurguluPaket`'i; [okuma] halkanın okuma alanında gösterilecek satır.
 */
@Immutable
data class KadroSecimi(val paket: String, val okuma: String)

/** Bu sayfanın kadrosunda seçili uygulama; seçim yoksa ya da uygulama artık kadroda değilse `null`. */
@Composable
fun kadroSecimi(baglam: KulisYuvaBaglami): KadroSecimi? {
    val p = LocalKadroVurgusu.current.paket(baglam.gun.tarih) ?: return null
    val o = KadroHesap.diz(baglam.gun.kadro).firstOrNull { it.paket == p } ?: return null
    return KadroSecimi(p, KadroMetni.okuma(o, KadroMetni.gunSozu(baglam.gun.tarih, baglam.sayfalar.bugun.tarih)))
}
