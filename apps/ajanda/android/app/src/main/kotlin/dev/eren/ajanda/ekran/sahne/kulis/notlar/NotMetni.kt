package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Icgoru
import dev.eren.ajanda.gozlem.TurkceMetin
import java.util.Locale
import kotlin.math.roundToInt

/** Karşılaştırmanın bir satırı: etiket, çubuğun boyu için ham değer ve yazılı değer ("4,8 iş", "7 sa 40 dk"). */
data class CubukSatiri(val etiket: String, val deger: Double, val yazi: String)

/** İki çubuklu karşılaştırma (§5.8): üstteki notun öne çıkardığı grup (mürekkep), alttaki öteki grup (kurşun). */
data class Karsilastirma(val ust: CubukSatiri, val alt: CubukSatiri) {
    /** Çubukların ortak ölçeği: büyük olan tam boy. */
    val enBuyuk: Double get() = maxOf(ust.deger, alt.deger)

    /** Satırın çubuk oranı (0…1). Sıfırdan büyük değer hep görünür bir uç alır (çağıran en az birkaç dp çizer). */
    fun oran(s: CubukSatiri): Float = if (enBuyuk <= 0.0) 0f else (s.deger / enBuyuk).toFloat().coerceIn(0f, 1f)
}

/**
 * Suflörün notlarının metinleri (KULIS.md §5.8, §10.3, §10.9, §12). Notun kendisi motorun cümlesidir
 * ([Icgoru.metin]); burada yalnız çerçeve metinleri, çubuk etiketleri ve TalkBack okuması kurulur.
 */
object NotMetni {
    /** §10.9; ortak metin dosyasındakiyle aynı. */
    val GIZLENDI: String get() = KulisMetin.NOT_GIZLENDI
    val GERI_AL: String get() = KulisMetin.GERI_AL

    /** §12: kaydırarak kaldırmanın TalkBack karşılığı. Ortak metin dosyasında yok; burada yerel. */
    const val GIZLE_EYLEMI = "Bu tür notu gizle"

    /** §10.3 alt satır: "18 güne bakarak. Bir ilişki, sebep değil." (1–9 yazıyla, §10.1). */
    fun alt(gun: Int): String =
        "${KulisMetin.sayiYaziyla(gun).replaceFirstChar { it.titlecase(TR) }} güne bakarak. Bir ilişki, sebep değil."

    private val TR = Locale.forLanguageTag("tr")

    /** §12: Kalam metni olduğu gibi + alt satır. Çubuklar okunmaz (sayılar zaten cümlede). */
    fun okunus(icgoru: Icgoru): String = "${icgoru.metin.trimEnd()} ${alt(icgoru.gunSayisi)}"

    private enum class Birim { IS, SURE }

    private class Etiketler(val yuksek: String, val dusuk: String, val birim: Birim)

    /**
     * Motorun aday anahtarlarına göre grup adları (motor yalnız cümleyi ve iki ortalamayı verir; grup adları
     * modelde yok). Bilinmeyen anahtarda karşılaştırma çizilmez, not yalnız cümlesiyle kalır.
     */
    private val ETIKETLER = mapOf(
        "ilk_el_alma__biten" to Etiketler("Geç açılan günler", "Erken açılan günler", Birim.IS),
        "uyku__biten" to Etiketler("Uzun uykulu günler", "Kısa uykulu günler", Birim.IS),
        "ekran__biten" to Etiketler("Uzun ekranlı günler", "Kısa ekranlı günler", Birim.IS),
        "sosyal__biten" to Etiketler("Uzun sosyal medya", "Kısa sosyal medya", Birim.IS),
        "odak__biten" to Etiketler("Uzun aralı günler", "Kısa aralı günler", Birim.IS),
        "adim__uyku" to Etiketler("Hareketli günler", "Sakin günler", Birim.SURE),
        "gece__ertesi_biten" to Etiketler("Geç biten geceler", "Erken biten geceler", Birim.IS),
        "hafta_sonu__ekran" to Etiketler("Hafta sonu", "Hafta içi", Birim.SURE),
    )

    /** Notun iki çubuklu karşılaştırması; anahtar tanınmıyorsa ya da değerler geçersizse `null`. */
    fun karsilastirma(icgoru: Icgoru): Karsilastirma? {
        val e = ETIKETLER[icgoru.anahtar] ?: return null
        val y = icgoru.yuksekOrtalama
        val d = icgoru.dusukOrtalama
        if (!y.isFinite() || !d.isFinite() || y < 0.0 || d < 0.0) return null
        fun yaz(x: Double) = if (e.birim == Birim.IS) "${TurkceMetin.ondalik(x)} iş" else kisaSure(x.roundToInt())
        return Karsilastirma(CubukSatiri(e.yuksek, y, yaz(y)), CubukSatiri(e.dusuk, d, yaz(d)))
    }

    /** Çubuk değeri için kısa süre: "45 dk", "3 sa", "7 sa 40 dk". */
    fun kisaSure(dk: Int): String {
        val d = dk.coerceAtLeast(0)
        val s = d / 60
        val k = d % 60
        return when {
            s == 0 -> "$k dk"
            k == 0 -> "$s sa"
            else -> "$s sa $k dk"
        }
    }
}
