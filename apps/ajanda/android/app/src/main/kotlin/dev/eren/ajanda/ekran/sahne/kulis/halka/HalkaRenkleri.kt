package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Halkanın renkleri. İki kısım:
 * - **Ortak Kulis belirteçleri** (KULIS.md §3.1: `kagit`, `kagitKart`, `murekkep`, `kursun`, `maviKalem`,
 *   `kirmiziKalem`): Kulis teması bunları kendi belirteçlerinden geçirmelidir (`HalkaRenkleri.Acik.copy(kagit = ...)`);
 *   buradaki değerler belgedeki varsayılanlardır.
 * - **Halkaya özgü** (`oluk`, `uyku`, grup renkleri §3.3): yalnız halka kullanır.
 *
 * Gravür ve kâğıt kart (izin notu, gravür çerçevesi) koyu temada da açık kâğıt kalır ve parlaklığı ×0.82'ye iner
 * (§3.1); bu yüzden [gravurKoyu], [gravurAcik] iki temada da açık temanın `murekkep` ve `kagitKart`'ıdır.
 *
 * Mavi ve kırmızı kalem grup rengi değildir; başka işaret biçimiyle (çentik, ince çizgi) başka izde çizilir.
 * "Diğer" nötrdür ve renk körlüğünde "Oku ve üret"ten ayrılmaz (doğrulayıcı: protan ΔE 1.5); bu yüzden Diğer
 * dilimleri ve lejant işareti ayrıca taranır ([HalkaCizimi]).
 */
@Immutable
data class HalkaRenkleri(
    val koyu: Boolean,
    // ortak
    val kagit: Color,
    val kagitKart: Color,
    val murekkep: Color,
    val kursun: Color,
    val maviKalem: Color,
    val kirmiziKalem: Color,
    // halkaya özgü
    val oluk: Color,
    val uyku: Color,
    val sosyal: Color,
    val izle: Color,
    val oku: Color,
    val diger: Color,
    val gravurKoyu: Color = Color(0xFF23201B),
    val gravurAcik: Color = Color(0xFFE2DAC6),
    val kartParlakligi: Float = if (koyu) 0.82f else 1f,
) {
    fun grup(g: HalkaGrubu): Color = when (g) {
        HalkaGrubu.SOSYAL -> sosyal
        HalkaGrubu.IZLE -> izle
        HalkaGrubu.OKU -> oku
        HalkaGrubu.DIGER -> diger
    }

    /** Koyu temada da açık kalan kâğıt kartın zemini (izin notu, gravür çerçevesi). */
    val kartZemini: Color get() = parlaklik(gravurAcik, kartParlakligi)

    /** Kâğıt kartın üstündeki yazı (açık kâğıt üstünde mürekkep). */
    val kartYazisi: Color get() = gravurKoyu

    /**
     * Gri gravürü ikili tona çeviren süzgeç (§11 "Kullanım"): siyah → [gravurKoyu], beyaz → [gravurAcik]; koyu temada
     * parlaklık ×0.82.
     */
    val gravurSuzgeci: ColorFilter
        get() {
            val k = kartParlakligi
            fun satir(siyah: Float, beyaz: Float): FloatArray {
                val c = (beyaz - siyah) / 3f * k
                return floatArrayOf(c, c, c, 0f, siyah * 255f * k)
            }
            val r = satir(gravurKoyu.red, gravurAcik.red)
            val g = satir(gravurKoyu.green, gravurAcik.green)
            val b = satir(gravurKoyu.blue, gravurAcik.blue)
            return ColorFilter.colorMatrix(ColorMatrix(r + g + b + floatArrayOf(0f, 0f, 0f, 1f, 0f)))
        }

    companion object {
        val Acik = HalkaRenkleri(
            koyu = false,
            kagit = Color(0xFFECE6D6),
            kagitKart = Color(0xFFE2DAC6),
            murekkep = Color(0xFF23201B),
            kursun = Color(0xFF625C51),
            maviKalem = Color(0xFF2D4FA0),
            kirmiziKalem = Color(0xFFB32638),
            oluk = Color(0xFFDDD5C3),
            uyku = Color(0xFFC9C1AE),
            sosyal = Color(0xFF7B3F94),
            izle = Color(0xFFA86A00),
            oku = Color(0xFF008A70),
            diger = Color(0xFF857C6B),
        )

        val Koyu = HalkaRenkleri(
            koyu = true,
            kagit = Color(0xFF1C1A16),
            kagitKart = Color(0xFF26231D),
            murekkep = Color(0xFFECE4D2),
            kursun = Color(0xFFA39B8A),
            maviKalem = Color(0xFF93A9EE),
            kirmiziKalem = Color(0xFFF08A96),
            // Belgenin #2E2B24'ü koyu kâğıtta (doku Screen %6) 1.23:1 kalıyor, boş iz seçilmiyordu; 1.47:1. Uyku
            // (#4A4538) ayrı izde, "Diğer" (#857E70) 2.9:1 uzakta kalır.
            oluk = Color(0xFF3B372F),
            uyku = Color(0xFF4A4538),
            sosyal = Color(0xFFA97BD6),
            izle = Color(0xFFD08F22),
            oku = Color(0xFF2FA88F),
            diger = Color(0xFF857E70),
        )

        private fun parlaklik(c: Color, k: Float) = Color(c.red * k, c.green * k, c.blue * k, c.alpha)
    }
}

/** Sahne temasının açık/koyu seçimine göre belgedeki varsayılanlar. */
@Composable
@ReadOnlyComposable
fun halkaRenkleri(): HalkaRenkleri = if (Sahne.renk.koyu) HalkaRenkleri.Koyu else HalkaRenkleri.Acik
