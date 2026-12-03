package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Kulis renkleri (KULIS.md §3.1, §3.3) DEFTER.md §3.1 ile [DefterRenkleri]'ne genelleşti; değerler aynı. Bu ad Kulis
 * kodu değişmeden çalışsın diye kalır (D5 Kulis'i `Sahne.defter`'e bağlayınca kalkabilir).
 */
typealias KulisRenkleri = DefterRenkleri

/** Kulis renkleri: [Sahne.defter] ile aynı nesne. */
val Sahne.kulisRenk: DefterRenkleri
    @Composable @ReadOnlyComposable
    get() = defter
