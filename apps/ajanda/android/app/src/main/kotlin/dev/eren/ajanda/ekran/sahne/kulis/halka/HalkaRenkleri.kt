package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import dev.eren.ajanda.ekran.sahne.tema.DefterRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Halkanın renkleri. İki kısım:
 * - **Ortak belirteçler** (KULIS.md §3.1, DEFTER.md §3.1: `kagit`, `kagitKart`, `murekkep`, `kursun`, `maviKalem`,
 *   `kirmiziKalem`, `uyku` ve grup renkleri §3.3): [DefterRenkleri]'nden okunur (D5; kopya değer yok).
 * - **Halkaya özgü**: yalnız koyu temanın `oluk`'u (aşağıda gerekçesi).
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
    val gravurKoyu: Color = DefterRenkleri.GravurKoyu,
    val gravurAcik: Color = DefterRenkleri.GravurAcik,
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
        /** Ortak defter belirteçlerinden (DEFTER.md §3.1, §6.10); halka yalnız [oluk]'u kendine göre seçebilir. */
        private fun defterden(d: DefterRenkleri, oluk: Color = d.oluk) = HalkaRenkleri(
            koyu = d.koyu,
            kagit = d.kagit,
            kagitKart = d.kagitKart,
            murekkep = d.murekkep,
            kursun = d.kursun,
            maviKalem = d.maviKalem,
            kirmiziKalem = d.kirmiziKalem,
            oluk = oluk,
            uyku = d.uyku,
            sosyal = d.sosyal,
            izle = d.izle,
            oku = d.oku,
            diger = d.diger,
            gravurKoyu = DefterRenkleri.GravurKoyu,
            gravurAcik = DefterRenkleri.GravurAcik,
        )

        val Acik = defterden(DefterRenkleri.Acik)

        // Defterin koyu #2E2B24 oluğu koyu kâğıtta (doku Screen %6) 1.23:1 kalıyor, halkanın boş izi seçilmiyordu;
        // halka 1.47:1'lik #3B372F'yi kullanır. Uyku (#4A4538) ayrı izde, "Diğer" (#857E70) 2.9:1 uzakta kalır.
        val Koyu = defterden(DefterRenkleri.Koyu, oluk = Color(0xFF3B372F))

        private fun parlaklik(c: Color, k: Float) = Color(c.red * k, c.green * k, c.blue * k, c.alpha)
    }
}

/** Sahne temasının açık/koyu seçimine göre belgedeki varsayılanlar. */
@Composable
@ReadOnlyComposable
fun halkaRenkleri(): HalkaRenkleri = if (Sahne.renk.koyu) HalkaRenkleri.Koyu else HalkaRenkleri.Acik
