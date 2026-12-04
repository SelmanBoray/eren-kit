package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.gozlem.Aralik
import dev.eren.ajanda.gozlem.Cihaz
import dev.eren.ajanda.gozlem.CihazDilimi
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.PcAni
import dev.eren.ajanda.gozlem.PcHalTuru
import dev.eren.ajanda.gozlem.UygulamaTuru

/** Bilgisayar dilimlerinin ve kadro satırlarının anahtar öneki: telefon paket adıyla karışmaz, simge aranmaz. */
const val PC_PAKET_ONEKI = "pc:"

/** Bilgisayarın kanıtlanmış bir hâli (izlendi, kilitli, uyku, kapalı); gün dakikası. */
@Immutable
data class HalkaPcHali(val basDk: Double, val bitDk: Double, val hal: PcHalTuru) {
    fun icerir(dk: Double): Boolean = dk >= basDk && dk < bitDk
}

/**
 * Gün halkasının bilgisayar izi (KULIS-KAYNAKLAR.md §7.1; ekranda adı "bilgisayar", D6). Motorun `GunHalkasi.pcDilimleri`,
 * `pcHalleri`, `kapsamlar[Kaynak.PC]` ve `gozlenmeyenler(Kaynak.PC)`'sinden [HalkaPcEsleyici] kurar.
 *
 * Üç hâl ayrı çizilir ve ayrı okunur:
 * - [dilimler]: bilgisayarda öndeki uygulama (grup rengi; [HalkaDilimi.paket] süreç kimliği, [HalkaDilimi.uygulama] ad).
 * - [bilinen]: bilgisayarın bilindiği aralıklar (dilim olmayan yeri `oluk`: izlendi, kullanılmadı ya da kilitli,
 *   uykuda, kapalı; [haller]).
 * - [bilinmeyen]: gözlemin başından sonra hiçbir şeyin bilinmediği aralıklar. Halkada **hiçbir şey** çizilmez (kâğıt);
 *   "kapalı" ya da sıfır diye okunmaz, okumada ve dökümde "Bilgisayar bu aralıkta görünmüyor" denir.
 *
 * Bilgisayar kaynağı çalışmıyorsa ya da gün gözlemin başından önceyse halkanın [HalkaGunu.pc]'si `null`dur ve halka
 * bilgisayarsız hâliyle piksel piksel aynıdır.
 */
@Immutable
data class HalkaPc(
    val dilimler: List<HalkaDilimi> = emptyList(),
    val haller: List<HalkaPcHali> = emptyList(),
    val bilinen: List<HalkaAraligi> = emptyList(),
    val bilinmeyen: List<HalkaAraligi> = emptyList(),
    val saatUyusmuyor: Boolean = false,
) {
    /**
     * [dk] anında bilgisayar (motorun [PcAni]'si, metni motorun): öndeki uygulama, hâl ya da bilinmiyor. Gözlemin
     * başından önce ya da bugünde şimdiden sonra söylenecek bir şey yoksa `null`.
     */
    fun an(dk: Double): PcAni? {
        val d = dilimler.firstOrNull { dk >= it.basDk && dk < it.bitDk }
        val h = haller.firstOrNull { it.icerir(dk) }?.hal
        if (d == null && h == null) return if (bilinmeyen.any { it.icerir(dk) }) PcAni(null, null, saatUyusmuyor) else null
        // Motorun cümlesi yalnız adı okur; anın dilimi halkanın birimiyle (dakika) tutulduğu için ad taşıyan bir kopya.
        val dilim = d?.let { CihazDilimi(Cihaz.PC, 0L, 0L, it.paket.orEmpty(), it.uygulama.orEmpty(), UygulamaTuru.DIGER) }
        return PcAni(dilim, h, saatUyusmuyor)
    }

    /** Öndeki uygulamaların günlük toplamı (dakika; üst üste binen bir kez sayılır). */
    val toplamDk: Double
        get() {
            var t = 0.0
            var son = Double.NEGATIVE_INFINITY
            dilimler.sortedBy { it.basDk }.forEach { d ->
                val bas = maxOf(d.basDk, son)
                if (d.bitDk > bas) t += d.bitDk - bas
                son = maxOf(son, d.bitDk)
            }
            return t
        }

    /** [bas, bit) aralığında en uzun süren uygulamanın adı (dökümde yayın adı). */
    fun baskinAd(bas: Double, bit: Double): String? = dilimler
        .filter { it.bitDk > bas && it.basDk < bit && it.uygulama != null }
        .groupBy { it.uygulama!! }
        .maxByOrNull { (_, l) -> l.sumOf { minOf(it.bitDk, bit) - maxOf(it.basDk, bas) } }
        ?.key

    companion object {
        /** Dökümde ve okumada sayılan en kısa bilinmeyen aralık (dk): daha kısası satır doğurmaz. */
        const val EN_KISA_BILINMEYEN_MS = 60_000L

        /** Motorun "bilinmiyor" cümlesi (döküm satırı). */
        val BILINMIYOR: String get() = PcAni(null, null, false).metin
    }
}

/** Motorun gün çıktısından bilgisayar izine (saf; [HalkaEsleyici.esle] çağırır). */
object HalkaPcEsleyici {
    fun esle(g: GunGorunumu): HalkaPc? {
        val h = g.halka
        fun dk(ms: Long): Double = (ms - h.basMs) / 60_000.0
        fun aralik(a: Aralik) = HalkaAraligi(dk(a.basMs), dk(a.bitMs))
        val bilinen = (h.kapsamlar[Kaynak.PC] ?: listOfNotNull(h.kapsam[Kaynak.PC])).sortedBy { it.basMs }
        val bilinmeyen = h.gozlenmeyenler(Kaynak.PC, HalkaPc.EN_KISA_BILINMEYEN_MS)
        if (h.pcDilimleri.isEmpty() && h.pcHalleri.isEmpty() && bilinen.isEmpty() && bilinmeyen.isEmpty()) return null
        return HalkaPc(
            dilimler = h.pcDilimleri
                .filter { it.sureMs >= 30_000L }
                .sortedBy { it.basMs }
                .map { HalkaDilimi(dk(it.basMs), dk(it.bitMs), HalkaEsleyici.grup(it.tur), PC_PAKET_ONEKI + it.kimlik, it.ad) },
            haller = h.pcHalleri.sortedBy { it.basMs }.map { HalkaPcHali(dk(it.basMs), dk(it.bitMs), it.hal) },
            bilinen = bilinen.map(::aralik),
            bilinmeyen = bilinmeyen.map(::aralik),
            saatUyusmuyor = h.pcSaatUyusmuyor,
        )
    }
}
