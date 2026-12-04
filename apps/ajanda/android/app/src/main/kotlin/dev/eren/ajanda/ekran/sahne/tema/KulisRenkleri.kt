package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Kulis renkleri (KULIS.md §3.1, §3.3): kâğıt malzemesinin takımı [DefterRenkleri] ile aynı sınıf. Kulis kodu bu adı,
 * Ezber sayfası `Sahne.defter`'i kullanır; Sahne yüzleri ikisini de kullanmaz (KULIS.md §1.1).
 */
typealias KulisRenkleri = DefterRenkleri

/** Kulis renkleri: [Sahne.defter] ile aynı nesne. */
val Sahne.kulisRenk: DefterRenkleri
    @Composable @ReadOnlyComposable
    get() = defter
