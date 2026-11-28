package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Kulis renkleri (KULIS.md §3.1, §3.3). Sahne'nin "galeri duvarı"nın arkası: kâğıt ve kalemler. Vurgu rengi yoktur;
 * rengi kalemler taşır ve her birinin tek anlamı vardır: [maviKalem] plan, [murekkep] gerçek, [kirmiziKalem] plandan
 * sapma (yargı değil, olgu). Grup renkleri ([sosyal], [izle], [oku], [diger]) yalnız ekran izinde ve kadroda.
 *
 * Koyu temada mürekkep tebeşir rengine döner; gravürler negatife çevrilmez, açık kâğıt olarak kalır ve parlaklığı
 * [gravurParlakligi] ile iner (çalışma lambası altındaki kâğıt). Kâğıt kartlar belirteç tablosundaki koyu
 * [kagitKart]'ı alır (belgenin ölçülen kontrastları bu değerle; §3.1'in "kartlar açık kalır" cümlesi gravürlere
 * uygulanır).
 *
 * Erişim: `Sahne.kulisRenk`.
 */
@Immutable
data class KulisRenkleri(
    /** Kulis zemini (kâğıt dokusunun altında ve yırtık kenarın boyası). */
    val kagit: Color,
    /** Koçan, not kâğıdı, gün dökümü satır zemini. */
    val kagitKart: Color,
    /** Ana yazı, biten iş noktası, adım çubukları. */
    val murekkep: Color,
    /** İkincil yazı, farklar, eksen etiketleri. */
    val kursun: Color,
    /** Plan işareti. */
    val maviKalem: Color,
    /** Plandan sapma çizgisi ve notu. */
    val kirmiziKalem: Color,
    /** Halkanın boş izi. */
    val oluk: Color,
    /** Tahmini uyku bandı (bilerek düşük karşıtlık; her zaman yazıyla etiketli). */
    val uyku: Color,
    /** Grup: Sosyal ve mesaj. */
    val sosyal: Color,
    /** Grup: İzle ve dinle. */
    val izle: Color,
    /** Grup: Oku ve üret. */
    val oku: Color,
    /** Grup: Diğer (nötr). */
    val diger: Color,
    /** Kâğıt kart gölgesinin rengi (#3A2E1A, %35). */
    val golge: Color,
    /** Gravürlerin ve kâğıt dokusunun parlaklık çarpanı (açık 1, koyu 0.82). */
    val gravurParlakligi: Float,
    /** Kapak görselinin parlaklık çarpanı (açık 1, koyu 0.85). */
    val kapakParlakligi: Float,
    val koyu: Boolean,
) {
    companion object {
        /** Gravürlerin ikili tonu her temada açık temanın mürekkebi ve kâğıt kartı arasındadır (§11 "Kullanım"). */
        val GravurKoyu = Color(0xFF23201B)
        val GravurAcik = Color(0xFFE2DAC6)

        val Acik = KulisRenkleri(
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
            golge = Color(0x593A2E1A),
            gravurParlakligi = 1f,
            kapakParlakligi = 1f,
            koyu = false,
        )
        val Koyu = KulisRenkleri(
            kagit = Color(0xFF1C1A16),
            kagitKart = Color(0xFF26231D),
            murekkep = Color(0xFFECE4D2),
            kursun = Color(0xFFA39B8A),
            maviKalem = Color(0xFF93A9EE),
            kirmiziKalem = Color(0xFFF08A96),
            oluk = Color(0xFF2E2B24),
            uyku = Color(0xFF4A4538),
            sosyal = Color(0xFFA97BD6),
            izle = Color(0xFFD08F22),
            oku = Color(0xFF2FA88F),
            diger = Color(0xFF857E70),
            golge = Color(0x59000000),
            gravurParlakligi = 0.82f,
            kapakParlakligi = 0.85f,
            koyu = true,
        )
    }
}

/** Kulis renkleri, Sahne temasının açık/koyu seçimine göre. */
val Sahne.kulisRenk: KulisRenkleri
    @Composable @ReadOnlyComposable
    get() = if (LocalSahneRenkleri.current.koyu) KulisRenkleri.Koyu else KulisRenkleri.Acik
