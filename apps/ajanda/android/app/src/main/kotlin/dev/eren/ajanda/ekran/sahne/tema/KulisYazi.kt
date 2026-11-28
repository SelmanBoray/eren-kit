package dev.eren.ajanda.ekran.sahne.tema

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Kulis rolleri (KULIS.md §2.5 "Kulis rolleri"). Sahne'nin [SahneYazi]'siyle aynı takım ve taban ([yaziStili]:
 * Türkçe yerel ayar, uydurma yok); adları Sahne rolleriyle çakışanlar (`satirAd`, `govde`, `kucuk`) Kulis'in
 * kendi ölçüsüdür. Rakam taşıyan roller Ysabeau Office ve `tnum`; Besley + `tnum` yok (§2.4).
 * Erişim: `Sahne.kulisYazi`.
 */
@Immutable
data class KulisYazi(
    /** Günün başlık cümlesi (Besley 800, 34 / 1.04). */
    val kulisGun: TextStyle,
    /** Bölüm başlıkları, "Plan ve gerçek" (Besley 700, 22 / 1.15). */
    val kulisBolum: TextStyle,
    /** Günün hikâyesi (Besley 400, 17 / 1.55); en çok 34 em genişlik çağıranın işi. */
    val hikaye: TextStyle,
    /** Hikâyede dokunulabilir değerler (Besley Italic 600, 17 / 1.55). */
    val hikayeVurgu: TextStyle,
    /** Halka okuması "14:32" (Ysabeau Office 700, 40 / 1.0, `tnum`). */
    val okumaSaat: TextStyle,
    /** Halka okumasının alt satırı (Ysabeau Office 500, 16 / 1.35). */
    val okumaSatiri: TextStyle,
    /** Koçandaki büyük sayı (Ysabeau Office 700, 30 / 1.0, `tnum`). */
    val kocanSayi: TextStyle,
    /** Koçan etiketi (Ysabeau Office 550, 13 / 1.3, +0.01). */
    val kocanAd: TextStyle,
    /** Kadro ve plan satırı adı (Ysabeau Office 600, 16 / 1.3). */
    val satirAd: TextStyle,
    /** Satır sonundaki süre/saat (Ysabeau Office 600, 15 / 1.3, `tnum`). */
    val deger: TextStyle,
    /** Açıklamalar, durum metinleri (Ysabeau Office 430, 16 / 1.45). */
    val govde: TextStyle,
    /** Lejant, kaynak satırı (Ysabeau Office 500, 13 / 1.35); halka saat etiketleri 12 sp ile `copy`. */
    val kucuk: TextStyle,
    /** Kenar notu, içgörü kartı başlığı (Kalam 400, 19 / 1.25). */
    val elNotu: TextStyle,
    /** Koçan farkı ("+40 dk"), gecikme notu (Kalam 400, 16 / 1.2). */
    val elNotuKucuk: TextStyle,
    /** Damga yazısı (Besley 800, 15 / 1.0, +0.08); metni çağıran Türkçe büyük harfe çevirir. */
    val damga: TextStyle,
    /** "Kulis Tiyatrosu sunar" (Besley Italic 400, 16 / 1.2). */
    val afisUst: TextStyle,
    /**
     * Haftanın adı, ortalı (Besley 900, 44 / 0.95, −0.015). Belge geçen tek tük sayının ("7 gün") Besley'de
     * kalmasına izin verir (`tnum` kapalı); [Metin] rakamı yine Ysabeau'ya çevirir, Besley'de kalsın
     * isteniyorsa `BasicText` ile çizilir.
     */
    val afisBaslik: TextStyle,
    /** Afiş kadrosu (Ysabeau Office 600, 15 / 1.35, `tnum`). */
    val afisRol: TextStyle,
    /** Düğmeler (Ysabeau Office 650, 16 / 1.0). */
    val dugme: TextStyle,
) {
    companion object {
        private fun besley(agirlik: Int, boy: Int, satir: Double, harf: Double = 0.0, italik: Boolean = false) =
            yaziStili(
                Yazi.Besley, FontWeight(agirlik), boy.sp, satir.em, harf.em,
                stil = if (italik) FontStyle.Italic else FontStyle.Normal,
            )

        private fun ysabeau(agirlik: Int, boy: Int, satir: Double, harf: Double = 0.0, tnum: Boolean = false) =
            yaziStili(Yazi.Ysabeau, FontWeight(agirlik), boy.sp, satir.em, harf.em, rakam = if (tnum) "tnum" else null)

        private fun kalam(boy: Int, satir: Double) = yaziStili(Yazi.Kalam, FontWeight.Normal, boy.sp, satir.em)

        val Varsayilan = KulisYazi(
            kulisGun = besley(800, 34, 1.04, -0.012).copy(lineBreak = LineBreak.Heading),
            kulisBolum = besley(700, 22, 1.15, -0.005).copy(lineBreak = LineBreak.Heading),
            hikaye = besley(400, 17, 1.55).copy(lineBreak = LineBreak.Paragraph),
            hikayeVurgu = besley(600, 17, 1.55, italik = true).copy(lineBreak = LineBreak.Paragraph),
            okumaSaat = ysabeau(700, 40, 1.0, -0.01, tnum = true),
            okumaSatiri = ysabeau(500, 16, 1.35),
            kocanSayi = ysabeau(700, 30, 1.0, -0.01, tnum = true),
            kocanAd = ysabeau(550, 13, 1.3, 0.01),
            satirAd = ysabeau(600, 16, 1.3),
            deger = ysabeau(600, 15, 1.3, tnum = true),
            govde = ysabeau(430, 16, 1.45),
            kucuk = ysabeau(500, 13, 1.35),
            elNotu = kalam(19, 1.25),
            elNotuKucuk = kalam(16, 1.2),
            damga = besley(800, 15, 1.0, 0.08),
            afisUst = besley(400, 16, 1.2, italik = true),
            afisBaslik = besley(900, 44, 0.95, -0.015).copy(lineBreak = LineBreak.Heading),
            afisRol = ysabeau(600, 15, 1.35, tnum = true),
            dugme = ysabeau(650, 16, 1.0),
        )
    }
}
