package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Sahne renkleri, defterin kâğıt değerlerine **eşlenmiş** hâliyle (DEFTER.md §3.1 eşleme tablosu). Yalnız hâlâ
 * okunan adlar kalır; yeni kod `Sahne.defter` ([DefterRenkleri]) kullanır.
 *
 * Eşleme: [zemin] = `kagit`, [yuz] = `kagitKart`, [murekkep] = `murekkep`, [soluk] = `kursun`, [perde] = `murekkep` %50 (açık) / siyah
 * %60 (koyu).
 */
@Immutable
data class SahneRenkleri(
    /** Sayfa zemini (= `kagit`). */
    val zemin: Color,
    /** Zeminden bir ton ayrılan yüzey (= `kagitKart`). Yalnız `P/ek/EkGorseli.kt` okur (bu dilimin sahipliği dışında). */
    val yuz: Color,
    /** Ana yazı ve koyu dolgu (= `murekkep`). */
    val murekkep: Color,
    /** İkincil yazı (= `kursun`). */
    val soluk: Color,
    /** Kipli katmanın arkasındaki karartma. */
    val perde: Color,
    val koyu: Boolean,
) {
    companion object {
        private fun esle(d: DefterRenkleri, perde: Color) = SahneRenkleri(
            zemin = d.kagit,
            yuz = d.kagitKart,
            murekkep = d.murekkep,
            soluk = d.kursun,
            perde = perde,
            koyu = d.koyu,
        )

        val Acik = esle(DefterRenkleri.Acik, DefterRenkleri.Acik.murekkep.copy(alpha = 0.5f))
        val Koyu = esle(DefterRenkleri.Koyu, Color.Black.copy(alpha = 0.6f))
    }
}
