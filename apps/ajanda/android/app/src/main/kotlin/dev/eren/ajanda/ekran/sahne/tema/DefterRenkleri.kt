package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * Kâğıt malzemesinin renkleri: Kulis ve Ezber sayfasının takımı (KULIS.md §1.1: kâğıt yalnız Kulis tarafındadır; Sahne
 * yüzleri `Sahne.renk` ile çizilir). Kâğıt ve kalemler; vurgu rengi yoktur. Rengi kalemler taşır ve her birinin tek
 * anlamı vardır: [murekkep] gerçek, [kursun] ikincil, [maviKalem] plan, [kirmiziKalem] plandan sapma (yargı değil,
 * olgu). Değerler KULIS.md §3.1'den; [cizgi] Ezber sayfası için eklendi. Grup renkleri ([sosyal],
 * [izle], [oku], [diger]) ve [uyku] Kulis halkasında ve kadrosunda.
 *
 * Ad, 2026-12-03'te geri alınan "Defter" programından kalır (DEFTER.md başındaki not); [KulisRenkleri] bu sınıfın
 * öteki adıdır. Koyu temada mürekkep tebeşir rengine döner; gravürler negatife çevrilmez, parlaklığı
 * [gravurParlakligi] ile iner.
 *
 * Erişim: `Sahne.defter` (Kulis kodunda `Sahne.kulisRenk`, aynı nesne).
 */
@Immutable
data class DefterRenkleri(
    /** Bütün ekran zeminleri (kâğıt dokusunun altında) ve yırtık kenarın boyası. */
    val kagit: Color,
    /** İş kartı, koçan, satır pulu, not kâğıdı, tost, mezura şeridi. */
    val kagitKart: Color,
    /** Ana yazı, tik, üstü çizgi, birincil düğme. */
    val murekkep: Color,
    /** İkincil yazı, taslak, öneri, ikincil kenar. */
    val kursun: Color,
    /** Plan işareti. */
    val maviKalem: Color,
    /** Plandan sapma çizgisi ve notu. */
    val kirmiziKalem: Color,
    /** Kulis halkasının boş izi; Sahne'de iskelet çizgileri. */
    val oluk: Color,
    /** Tahmini uyku bandı (Kulis; bilerek düşük karşıtlık, her zaman yazıyla etiketli). */
    val uyku: Color,
    /** Grup: Sosyal ve mesaj (yalnız Kulis). */
    val sosyal: Color,
    /** Grup: İzle ve dinle (yalnız Kulis). */
    val izle: Color,
    /** Grup: Oku ve üret (yalnız Kulis). */
    val oku: Color,
    /** Grup: Diğer, nötr (yalnız Kulis). */
    val diger: Color,
    /** Kâğıt gölgesinin rengi (açıkta #3A2E1A %35, koyuda siyah %35). */
    val golge: Color,
    /** Gravürlerin ve kâğıt dokusunun parlaklık çarpanı (açık 1, koyu 0.82). */
    val gravurParlakligi: Float,
    /** Kapak görselinin parlaklık çarpanı (açık 1, koyu 0.85). */
    val kapakParlakligi: Float,
    val koyu: Boolean,
    /** Çizgili sayfa çizgisi, kart kenarı (1 px). Süstür, anlam taşımaz. */
    val cizgi: Color = if (koyu) Color(0xFF3F3A30) else Color(0xFFCFC6B1),
) {

    companion object {
        /** Gravürlerin ikili tonu her temada açık temanın mürekkebi ve kâğıt kartı arasındadır (KULIS.md §11). */
        val GravurKoyu = Color(0xFF23201B)
        val GravurAcik = Color(0xFFE2DAC6)

        val Acik = DefterRenkleri(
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
            cizgi = Color(0xFFCFC6B1),
        )
        val Koyu = DefterRenkleri(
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
            cizgi = Color(0xFF3F3A30),
        )

        fun tema(koyu: Boolean): DefterRenkleri = if (koyu) Koyu else Acik
    }
}

/** Kâğıt renkleri; açık/koyu seçimi [LocalSahneRenkleri]'nden (bir alt ağaç açık temaya zorlanırsa bu da açılır). */
val Sahne.defter: DefterRenkleri
    @Composable @ReadOnlyComposable
    get() = DefterRenkleri.tema(LocalSahneRenkleri.current.koyu)
