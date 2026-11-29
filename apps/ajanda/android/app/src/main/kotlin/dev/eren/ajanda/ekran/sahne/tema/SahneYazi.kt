package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.R

/**
 * Yazı takımı (KULIS.md §2), üçü de SIL Open Font License 1.1, `res/font` altında değiştirilmeden gömülü;
 * lisans metinleri `res/raw/ofl_*.txt`:
 * - [Besley] (Owen Earl): başlıklar ve anlatı; değişken `wght` 400–900, düz `besley.ttf`, italik `besley_italic.ttf`.
 * - [Ysabeau] Office (Christian Thalmann): arayüz, gövde ve **bütün rakamlar**; değişken `wght` 1–1000.
 * - [Kalam] (Indian Type Foundry): el yazısı kenar notu; tek ağırlık 400.
 *
 * Optik boy ekseni yok: her dosya için tek aile, kullanılan her ağırlık için bir kesim. Besley'de `tnum`
 * açılınca 0 ve 1 ince biçime düşer (§2.4): Besley + `tnum` hiçbir yerde kullanılmaz; Besley'li bir başlıkta
 * geçen rakamlar [Metin] içinde Ysabeau'ya çevrilir ([rakamlariAyir]).
 */
@OptIn(ExperimentalTextApi::class)
object Yazi {
    private fun kes(dosya: Int, agirlik: Int, stil: FontStyle = FontStyle.Normal) = Font(
        resId = dosya,
        weight = FontWeight(agirlik),
        style = stil,
        variationSettings = FontVariation.Settings(FontVariation.weight(agirlik)),
    )

    /** Düz 400, 600, 700, 800, 900; italik 400, 600, 700. */
    val Besley: FontFamily = FontFamily(
        listOf(400, 600, 700, 800, 900).map { kes(R.font.besley, it) } +
            listOf(400, 600, 700).map { kes(R.font.besley_italic, it, FontStyle.Italic) },
    )

    /**
     * Gövde 430. Belgedeki 430–700'e ek olarak 400 (takvimde ay dışı gün, `FontWeight.Normal` kopyaları) ve
     * 800 (takvimde bugünün rakamı, Besley 800 başlıkta geçen rakam) da kesilir: eşleştirme yakın ağırlığa
     * kaymasın.
     */
    val Ysabeau: FontFamily = FontFamily(listOf(400, 430, 500, 550, 600, 650, 700, 800).map { kes(R.font.ysabeau_office, it) })

    val Kalam: FontFamily = FontFamily(Font(R.font.kalam, FontWeight.Normal))

    /** Bütün stillere: Türkçe `locl` ve büyük harf kuralları yerel ayara bağlı (§15). */
    val Turkce = LocaleList("tr")
}

/** Ara ağırlıklar. */
object Agirlik {
    /** Ysabeau Office gövde ağırlığı (KULIS.md §2.5). */
    val Govde430 = FontWeight(430)
    val Orta550 = FontWeight(550)
    val Kalin650 = FontWeight(650)
}

/** Ortak taban: Türkçe yerel ayar, uydurma kalın/italik yok, heceleme yok. */
internal fun yaziStili(
    aile: FontFamily,
    agirlik: FontWeight,
    boy: TextUnit,
    satir: TextUnit,
    harf: TextUnit = 0.em,
    stil: FontStyle = FontStyle.Normal,
    rakam: String? = null,
) = TextStyle(
    fontFamily = aile, fontWeight = agirlik, fontStyle = stil, fontSize = boy, lineHeight = satir,
    letterSpacing = harf, fontFeatureSettings = rakam, fontSynthesis = FontSynthesis.None,
    localeList = Yazi.Turkce, hyphens = Hyphens.None,
)

private val RAKAM_KUMESI = Regex("""\d+(?:[:.,]\d+)*""")

/**
 * Besley'li bir stilde metindeki rakam kümelerini ("29", "14:30", "6.480") Ysabeau Office'e çevirir
 * (KULIS.md §2.3 rakam kuralı). Başka ailede ya da rakamsız metinde düz metin döner.
 */
fun rakamlariAyir(metin: String, stil: TextStyle): AnnotatedString {
    if (stil.fontFamily !== Yazi.Besley || metin.none { it.isDigit() }) return AnnotatedString(metin)
    return buildAnnotatedString {
        var i = 0
        for (m in RAKAM_KUMESI.findAll(metin)) {
            append(metin.substring(i, m.range.first))
            pushStyle(SpanStyle(fontFamily = Yazi.Ysabeau, fontStyle = FontStyle.Normal))
            append(m.value)
            pop()
            i = m.range.last + 1
        }
        append(metin.substring(i))
    }
}

/**
 * Yazı ölçeği (SAHNE.md §2.2, KULIS.md §2.5 "Sahne rollerinin yeni karşılığı"). Boylar `sp`: kullanıcının yazı
 * ölçeğine uyar (Android 14+ doğrusal olmayan ölçek dahil). Satır değeri verilmeyenler prototipten miras 1.4.
 * Başlıklar Besley, `LineBreak.Heading` ile dengeli kırılır; geri kalan Ysabeau Office.
 */
@Immutable
data class SahneYazi(
    /** Takvimde ay adı (50). */
    val ayBasligi: TextStyle,
    /** Bugün ekranının cümlesi, "Sırada … var." (37). */
    val gunBasligi: TextStyle,
    /** Ayrıntıda kaydın adı; katman sayfalarının başlığı (36). */
    val ayrintiBasligi: TextStyle,
    /** Yeni kayıtta başlık alanı (29). */
    val yeniGiris: TextStyle,
    /** Büyük levhanın başlığı (27). */
    val levhaBuyuk: TextStyle,
    /** Takvimde seçili günün başlığı (23). */
    val takvimGun: TextStyle,
    /** Geniş levhanın (taslak) başlığı (22). */
    val levhaGenis: TextStyle,
    /** Kare levha ve takvim şeridi kartı (20). */
    val levhaKare: TextStyle,
    /** Varış kartının görevi (18). */
    val kartBaslik: TextStyle,
    /** "Ekle" (19) ve ayrıntıdaki "Bitti" (18): büyük düğme. */
    val dugmeBuyuk: TextStyle,
    /** Takvim günü rakamı (18; bugün 800; `tnum`). */
    val gunNo: TextStyle,
    /** Tarihsiz satırın adı (17). */
    val satirAd: TextStyle,
    /** Ayrıntıdaki not (17 / 1.5). */
    val govdeBuyuk: TextStyle,
    /** Ayrıntıda tarih ve saat (17; `tnum`). */
    val zaman: TextStyle,
    /** Taban (16 / 430); gün başlığının alt satırı. */
    val govde: TextStyle,
    /** Tarih satırı (15 / 550). Bölüm başlığı 600, hap ve alt çubuk 600, onay düğmeleri 650 ile `copy`. */
    val etiket: TextStyle,
    /** Levhanın zaman satırı (14 / 550, %88 saydam çizilir; `tnum`). */
    val levhaAlt: TextStyle,
    /** Hafta günü adları, bağlantı türü (13 / 500). */
    val kucuk: TextStyle,
    /** Mezura saat seçicinin okuması ("14:30"; Ysabeau Office 46 / 700, `tnum`; SAHNE.md §8.4, KULIS.md §2.4). */
    val mezuraOkuma: TextStyle,
) {
    companion object {
        private val sikiSatir = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
        private val miras = 1.4.em

        private fun baslik(boy: Int, agirlik: Int, satir: TextUnit, harf: Double) =
            yaziStili(Yazi.Besley, FontWeight(agirlik), boy.sp, satir, harf.em)
                .copy(lineHeightStyle = sikiSatir, lineBreak = LineBreak.Heading)

        private fun metin(boy: Int, agirlik: FontWeight, satir: TextUnit = miras, rakam: String? = null) =
            yaziStili(Yazi.Ysabeau, agirlik, boy.sp, satir, rakam = rakam)

        val Varsayilan = SahneYazi(
            ayBasligi = baslik(50, 800, 0.92.em, -0.015),
            gunBasligi = baslik(37, 800, 1.02.em, -0.012),
            ayrintiBasligi = baslik(36, 800, 1.02.em, -0.012),
            yeniGiris = baslik(29, 700, 1.3.em, -0.01).copy(lineBreak = LineBreak.Simple),
            levhaBuyuk = baslik(27, 700, 1.02.em, -0.01),
            takvimGun = baslik(23, 700, 1.3.em, -0.005),
            levhaGenis = baslik(22, 700, 1.05.em, -0.005),
            levhaKare = baslik(20, 700, 1.05.em, -0.005),
            kartBaslik = baslik(18, 700, 1.15.em, 0.0),
            dugmeBuyuk = metin(18, FontWeight.Bold),
            gunNo = metin(18, FontWeight.SemiBold, 1.0.em, rakam = "tnum"),
            satirAd = metin(17, FontWeight.SemiBold),
            govdeBuyuk = metin(17, Agirlik.Govde430, 1.5.em),
            zaman = metin(17, Agirlik.Orta550, rakam = "tnum"),
            govde = metin(16, Agirlik.Govde430),
            etiket = metin(15, Agirlik.Orta550),
            levhaAlt = metin(14, Agirlik.Orta550, rakam = "tnum"),
            kucuk = metin(13, FontWeight.Medium),
            // Besley değil (§2.4: Besley'de `tnum` 0 ve 1'i bozar); kayarken okuma titremesin diye eşit genişlik.
            mezuraOkuma = metin(46, FontWeight.Bold, 1.0.em, rakam = "tnum")
                .copy(letterSpacing = (-0.01).em, lineHeightStyle = sikiSatir),
        )
    }
}
