package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Sahne renkleri, defterin kâğıt değerlerine **eşlenmiş** hâliyle (DEFTER.md §3.1 eşleme tablosu). "Galeri duvarı"
 * ve levha takımları öldü; bu sınıf henüz dönüştürülmemiş çağrı yerleri ilk günden kâğıt tonunda görünsün diye
 * kalır ve dilimler ilerledikçe kaldırılır. Yeni kod `Sahne.defter` ([DefterRenkleri]) kullanır.
 *
 * Eşleme: [zemin] = `kagit`, [yuz] = `kagitKart`, [murekkep] = `murekkep`, [soluk] = `kursun`, [cizgi] = `cizgi`,
 * [vurgu] = `kagit` (artı etiketi), [vurguUstu] = `maviKalem`, [perde] = `murekkep` %50 (açık) / siyah %60 (koyu).
 */
@Immutable
data class SahneRenkleri(
    /** Sayfa zemini (= `kagit`). */
    val zemin: Color,
    /** Zeminden bir ton ayrılan yüzey (= `kagitKart`). */
    val yuz: Color,
    /** Ana yazı ve koyu dolgu (= `murekkep`). */
    val murekkep: Color,
    /** İkincil yazı (= `kursun`). */
    val soluk: Color,
    /** İnce ayırıcı (= `cizgi`). */
    val cizgi: Color,
    /** Eski vurgu; artık artı etiketinin kâğıdı (= `kagit`). */
    val vurgu: Color,
    /** Eski vurgunun üstü; artık artının mavi kalemi (= `maviKalem`). */
    val vurguUstu: Color,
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
            cizgi = d.cizgi,
            vurgu = d.kagit,
            vurguUstu = d.maviKalem,
            perde = perde,
            koyu = d.koyu,
        )

        val Acik = esle(DefterRenkleri.Acik, DefterRenkleri.Acik.murekkep.copy(alpha = 0.5f))
        val Koyu = esle(DefterRenkleri.Koyu, Color.Black.copy(alpha = 0.6f))
    }
}

/**
 * Bir levhanın renk takımı (eski). Aşama 1'de her levha aynı kâğıt takımını alır (DEFTER.md §3.1); sınıf
 * `LevhaRengi` ile birlikte G2b'de kalkar.
 */
@Immutable
data class LevhaTakimi(
    val zemin: Color,
    val figur: Color,
    val koyuAyrinti: Color,
    val acikAyrinti: Color,
    val yazi: Color,
)

/**
 * Levha renkleri (eski). Renkli levhalar öldü (DEFTER.md §3.1, "hepsi kâğıda dönsün"): sekiz değerin hepsi aynı kâğıt
 * takımını döndürür (`zemin = kagitKart`, `figur = murekkep`, `koyuAyrinti = murekkep`, `acikAyrinti = kagit`,
 * `yazi = murekkep`). Adlar kayıtlardaki anahtarlar ve 40'a yakın çağrı yeri derlensin diye kalır; enum G2b'de silinir.
 */
enum class LevhaRengi {
    KOBALT, CAM, HARDAL, PEMBE, DOMATES, GOK, KUM, GECE;

    fun takim(koyu: Boolean): LevhaTakimi = if (koyu) KAGIT_KOYU else KAGIT_ACIK

    private companion object {
        fun kagitTakimi(d: DefterRenkleri) = LevhaTakimi(
            zemin = d.kagitKart,
            figur = d.murekkep,
            koyuAyrinti = d.murekkep,
            acikAyrinti = d.kagit,
            yazi = d.murekkep,
        )

        val KAGIT_ACIK = kagitTakimi(DefterRenkleri.Acik)
        val KAGIT_KOYU = kagitTakimi(DefterRenkleri.Koyu)
    }
}
