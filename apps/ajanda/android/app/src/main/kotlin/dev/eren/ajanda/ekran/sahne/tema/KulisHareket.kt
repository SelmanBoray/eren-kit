package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Kâğıt hareketi belirteçleri (KULIS.md §8.1; DEFTER.md §3.5 ile bütün uygulamaya genelleşti): kayar, düşer,
 * damgalanır, yazılır. [SahneHareket]'e uzantıdır; hepsi "hareketi azalt"ta [snap] olur. Defterde: kart girişi ve alt
 * çubuk çizgisi `kagit()`, Kalam notu `notDusme()`, tik ve üstü çizgi `yazilis()`. `SahneHareket.yay()` artık
 * `kagit()` ile aynı yaydır. Kullanım: `Sahne.hareket.kagit<Float>()`.
 */
object KulisHareket {
    const val KAGIT_SONUMU = 0.82f
    const val KAGIT_SERTLIGI = 240f
    const val NOT_SONUMU = 0.55f
    const val NOT_SERTLIGI = 260f
    const val HALKA_CIZ_MS = 900
    const val SAYAC_MS = 700
    const val YAZILIS_MS = 280

    /** Hikâye satırları arası kademe (ms). */
    const val YAZILIS_KADEME_MS = 70
    const val DAMGA_MS = 140
    val DAMGA_EGRISI = CubicBezierEasing(0.4f, 0f, 1f, 1f)
}

/** Kulis kâğıdının girişi ve gün sayfasının oturması. */
fun <T> SahneHareket.kagit(): FiniteAnimationSpec<T> =
    if (azalt) snap() else spring(dampingRatio = KulisHareket.KAGIT_SONUMU, stiffness = KulisHareket.KAGIT_SERTLIGI)

/** Kâğıt notların düşmesi. */
fun <T> SahneHareket.notDusme(): FiniteAnimationSpec<T> =
    if (azalt) snap() else spring(dampingRatio = KulisHareket.NOT_SONUMU, stiffness = KulisHareket.NOT_SERTLIGI)

/** Damganın kâğıda inişi (hızlanan, 140 ms). */
fun <T> SahneHareket.damgaIn(): FiniteAnimationSpec<T> =
    if (azalt) snap() else tween(KulisHareket.DAMGA_MS, easing = KulisHareket.DAMGA_EGRISI)

/** Halka izlerinin süpürülmesi. */
fun <T> SahneHareket.halkaCiz(): FiniteAnimationSpec<T> =
    if (azalt) snap() else tween(KulisHareket.HALKA_CIZ_MS, easing = SahneHareket.YUMUSAK)

/** Koçan sayılarının sayması. */
fun <T> SahneHareket.sayac(): FiniteAnimationSpec<T> =
    if (azalt) snap() else tween(KulisHareket.SAYAC_MS, easing = SahneHareket.YUMUSAK)

/** Hikâye satırının açılması (satır başına [KulisHareket.YAZILIS_KADEME_MS] kademe çağıranın işi). */
fun <T> SahneHareket.yazilis(gecikmeMs: Int = 0): FiniteAnimationSpec<T> =
    if (azalt) snap() else tween(KulisHareket.YAZILIS_MS, delayMillis = gecikmeMs, easing = SahneHareket.YUMUSAK)
