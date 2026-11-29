package dev.eren.ajanda.ekran.sahne.kulis.halka

import kotlin.math.abs
import kotlin.math.roundToInt

/** Halkanın dokunsal anları (KULIS.md §7.3). Türü ve eski sürüm yedeği [HalkaTitresimi]'nde. */
enum class HalkaDokunusu {
    /** Halkada sürükleme başladı. */
    BASLA,

    /** 15 dakikalık sınır geçildi. */
    CEYREK,

    /** Tam saat geçildi. */
    SAAT,

    /** Biten bir iş noktasının ±2 dk'sına girildi (ya da atlama o ana vardı). */
    IS,

    /** Ucuna gelindi (gece yarısı ya da bugünde şimdi); uçta kaldıkça bir kez. */
    UC,

    /** Sürükleme bitti. */
    BITIS,

    /** Gizli küçük sevinç: 2 saniyeden kısa sürede tam tur (§7.1). */
    SEVINC,
}

/**
 * Halkayı sürükleme (§7.2), saf. Parmağın açısı dakikaya çevrilir (1 dk çözünürlük) ve tutamak parmağı doğrudan izler.
 * Gece yarısından geçilmez: değer, parmağın açısının **şimdiki değere en yakın** karşılığına gider; bu karşılık
 * 0'ın altına ya da [ustDk]'nın üstüne düşerse uçta durur (parmak dönüp gelene ya da halkanın öbür yarısına geçene
 * dek). Sağ el, sol el fark etmez: yalnız açıya bakılır.
 *
 * Tur sayacı ayrıdır: parmağın işaretli toplam dönüşü; son 2 saniyede 360°'yi aşarsa [HalkaDokunusu.SEVINC] (bir kez).
 */
internal class HalkaSurucu(private val uzunlukDk: Int, var ustDk: Int, private val isDakikalari: List<Double>) {
    var deger: Int = 0
        private set

    /** Sevinç bu gün için verildi mi (dışarıdan da kurulur: gün başına bir kez). */
    var sevincVerildi: Boolean = false

    private var ucta = false
    private var isYakininda = false
    private var sonAci = 0f
    private var toplamAci = 0f
    private val ornekler = ArrayDeque<Pair<Long, Float>>()

    private fun isYakini(dk: Int): Boolean = isDakikalari.any { abs(it - dk) <=HalkaHesap.IS_YAKINI_DK }

    /** Parmak halkaya değdi: tutamak parmağın altına gelir. */
    fun basla(aci: Float, zamanMs: Long): List<HalkaDokunusu> {
        deger = HalkaHesap.dakika(aci, uzunlukDk).roundToInt().coerceIn(0, ustDk)
        ucta = false
        isYakininda = isYakini(deger)
        sonAci = aci
        toplamAci = 0f
        ornekler.clear()
        ornekler.addLast(zamanMs to 0f)
        return listOf(HalkaDokunusu.BASLA)
    }

    fun surukle(aci: Float, zamanMs: Long): List<HalkaDokunusu> {
        val olaylar = mutableListOf<HalkaDokunusu>()

        // Tur sayacı (parmağın kendi dönüşü; değerin uçta durmasından bağımsız).
        var fark = aci - sonAci
        if (fark > 180f) fark -= 360f
        if (fark < -180f) fark += 360f
        toplamAci += fark
        sonAci = aci
        ornekler.addLast(zamanMs to toplamAci)
        while (ornekler.size > 1 && ornekler.first().first < zamanMs - SEVINC_PENCERESI_MS) ornekler.removeFirst()
        if (!sevincVerildi && abs(toplamAci - ornekler.first().second) >= 360f) {
            sevincVerildi = true
            olaylar += HalkaDokunusu.SEVINC
        }

        // Değer: parmağın dakikasının şimdiki değere en yakın karşılığı.
        val ham = HalkaHesap.dakika(aci, uzunlukDk)
        var d = ham - deger
        val yari = uzunlukDk / 2.0
        while (d > yari) d -= uzunlukDk
        while (d <= -yari) d += uzunlukDk
        val aday = deger + d
        val tasti = aday < -0.5 || aday > ustDk + 0.5
        if (tasti && !ucta) olaylar += HalkaDokunusu.UC
        ucta = tasti
        val yeni = aday.roundToInt().coerceIn(0, ustDk)
        if (yeni != deger) {
            when (HalkaHesap.gecilenSinir(deger, yeni)) {
                HalkaHesap.Sinir.SAAT -> olaylar += HalkaDokunusu.SAAT
                HalkaHesap.Sinir.CEYREK -> olaylar += HalkaDokunusu.CEYREK
                HalkaHesap.Sinir.YOK -> Unit
            }
            val yakin = isYakini(yeni)
            if (yakin && !isYakininda) olaylar += HalkaDokunusu.IS
            isYakininda = yakin
            deger = yeni
        }
        return olaylar
    }

    fun birak(): List<HalkaDokunusu> = listOf(HalkaDokunusu.BITIS)

    companion object {
        const val SEVINC_PENCERESI_MS = 2_000L
    }
}
