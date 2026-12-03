package dev.eren.ajanda.ekran.sahne.kulis.kocan

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali

/**
 * Koçanlar, ızgaradaki sırasıyla (§5.5): sol üst ekran, sağ üst açılış, sol alt adım, sağ alt iş; bilgisayar kaynağı
 * çalışıyorsa beşincisi bilgisayar (KULIS-KAYNAKLAR.md §7.2), tam genişlikte.
 */
enum class KocanTuru { EKRAN, ACILIS, ADIM, IS, PC }

/**
 * Bir koçanın çizilmeye hazır hâli ([KocanHesap.kocanlar] kurar; arayüz hesap yapmaz).
 * @property deger büyük sayı (ekranda dakika, işte biten); `null`: bilinmiyor, koçanda "—".
 * @property payda yalnız iş koçanında: günün planlı işleri ("5/7"nin 7'si); planlı iş yoksa `null`.
 * @property fark kurşun kalem satırı (§5.5; yargısız, ok ve işaret yok); yoksa `null`.
 * @property eksik değer yokken kaynağın hâli (izin yok, kapalı, cihazda yok); değer varsa ya da kaynak açıksa `null`.
 * @property gecmis arka yüz (son 7 gün); karşılaştıracak en az iki gün yoksa `null` ve koçan dönmez.
 * @property okunus TalkBack'in ön yüz cümlesi (§12).
 * @property yaklasik [deger] kesin değil (yalnız adımda; [KocanHesap]): yuvarlanmıştır, [ad] ve [okunus] "yaklaşık" der.
 */
@Immutable
data class KocanModeli(
    val tur: KocanTuru,
    val deger: Int?,
    val payda: Int?,
    val ad: String,
    val fark: String?,
    val eksik: KaynakHali?,
    val gecmis: KocanGecmisi?,
    val okunus: String,
    val yaklasik: Boolean = false,
) {
    /** Dokununca Kulisin kaynaklarına gidilir (izin verilebilir ya da açılabilir bir kaynak). */
    val kaynagaGider: Boolean get() = eksik == KaynakHali.IZIN_YOK || eksik == KaynakHali.KAPALI
}

/**
 * Koçanın arka yüzü (§5.5): son 7 günün çubukları ve ortalama.
 * @property degerler 7 gün, eskiden yeniye; son öğe koçanın günüdür (`null`: o gün veri yok).
 * @property ortalama bitmiş ve verili günlerin ortalaması ([gunSayisi] gün); çubuklarda kesikli çizgi.
 * @property ortalamaSatiri "7 günlük ortalama"; [ortalamaDegeri] "3 sa 52 dk".
 */
@Immutable
data class KocanGecmisi(
    val degerler: List<Int?>,
    val ortalama: Int,
    val gunSayisi: Int,
    val ortalamaSatiri: String,
    val ortalamaDegeri: String,
    val okunus: String,
)
