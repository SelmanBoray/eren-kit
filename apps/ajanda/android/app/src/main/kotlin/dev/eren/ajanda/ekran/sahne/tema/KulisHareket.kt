package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Kulis'in hareket belirteçleri (KULIS.md §8.1). Kâğıt hareketi: kayar, düşer, damgalanır; Sahne'nin yayından daha
 * ağır. [SahneHareket]'e uzantı olarak eklenir (Sahne'nin dosyası değişmez); hepsi "hareketi azalt"ta [snap] olur.
 * Kâğıt malzemesini kullanan Ezber sayfası da bunları kullanır; Sahne yüzleri kullanmaz (KULIS.md §1.1). Kullanım: `Sahne.hareket.kagit<Float>()`.
 */
object KulisHareket {
    const val KAGIT_SONUMU = 0.82f
    const val KAGIT_SERTLIGI = 240f
    const val KAGIT_HIZLI_SONUMU = 0.85f
    const val KAGIT_HIZLI_SERTLIGI = 320f
    const val KALEM_IZI_MS = 220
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

/**
 * Kâğıdın kısa yayı (sönüm 0.85, sertlik 320): Kulis'in koçan basması, halka tutamağı ve rekor kartının geri
 * yaylanması. Sahne'nin `yayHizli` yayından ayrıdır (malzeme ayrımı, KULIS.md §1.1).
 */
fun <T> SahneHareket.kagitHizli(): FiniteAnimationSpec<T> =
    if (azalt) snap() else spring(dampingRatio = KulisHareket.KAGIT_HIZLI_SONUMU, stiffness = KulisHareket.KAGIT_HIZLI_SERTLIGI)

/**
 * Kalem izinin çizilişi (el çizimi daire, tik, alt ve üstü çizgi; Ezber sayfası): 220 ms `ACILIS`. Azaltılmış kipte
 * iz anında tam çizilir ([snap]); rengin solması `solma` ile ayrıca verilir (bkz. `kagit/KalemIzleri.kt`).
 */
fun <T> SahneHareket.kalemIzi(gecikmeMs: Int = 0): FiniteAnimationSpec<T> =
    if (azalt) snap() else tween(KulisHareket.KALEM_IZI_MS, delayMillis = gecikmeMs, easing = SahneHareket.ACILIS)
