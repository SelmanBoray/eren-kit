package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Icgoru
import dev.eren.ajanda.gozlem.IcgoruCubugu
import dev.eren.ajanda.gozlem.IcgoruKarsilastirmasi
import java.util.Locale

/**
 * Suflörün notlarının metinleri (KULIS.md §5.8, §10.3, §10.9, §12). Notun cümlesi ([Icgoru.metin]), çubukların
 * etiketi, değeri ve yazısı ([Icgoru.karsilastirma]) ve sayılı söyleyiş ([Icgoru.ayrinti]) motorundur; burada yalnız
 * çerçeve metinleri, çubuğun boy oranı ve TalkBack okuması kurulur. Bölüm not türlerini tanımaz: motorun yeni bir
 * türü kod değişmeden çizilir.
 */
object NotMetni {
    /** §10.9; ortak metin dosyasındakiyle aynı. */
    val GIZLENDI: String get() = KulisMetin.NOT_GIZLENDI
    val GERI_AL: String get() = KulisMetin.GERI_AL

    /** Notun altındaki "Gizle"nin ve TalkBack eyleminin adı. Ortak metin dosyasında yok; burada yerel. */
    const val GIZLE_EYLEMI = "Bu tür notu gizle"

    /** Notun altındaki bağlantı: o tür notu gizler (uçar, yerinde "Geri al" kalır). */
    const val GIZLE = "Gizle"

    /** Gizlenen türleri geri getiren bağlantı (bölümün altında, gizli tür oldukça durur). */
    const val GERI_GETIR = "Geri getir"

    /** "Bir not türü gizli." / "Üç not türü gizli." (1–9 yazıyla, §10.1). */
    fun gizlenenler(n: Int): String = "${KulisMetin.sayiYaziyla(n).replaceFirstChar { it.titlecase(TR) }} not türü gizli."

    /** §10.3 alt satır: "18 güne bakarak. Bir ilişki, sebep değil." (1–9 yazıyla, §10.1). */
    fun alt(gun: Int): String =
        "${KulisMetin.sayiYaziyla(gun).replaceFirstChar { it.titlecase(TR) }} güne bakarak. Bir ilişki, sebep değil."

    private val TR = Locale.forLanguageTag("tr")

    /**
     * Notun iki çubuklu karşılaştırması (§5.8), motorun verdiği gibi: üstteki cümlenin andığı grup (mürekkep),
     * alttaki öteki grup (kurşun). Motor vermediyse (betimleme notları: verimli saat, plan sapması, kapanış saati)
     * ya da bir değer çizilemezse (sonsuz, eksi) `null`: çubuk çizilmez, not cümlesiyle kalır.
     */
    fun karsilastirma(icgoru: Icgoru): IcgoruKarsilastirmasi? =
        icgoru.karsilastirma?.takeIf { cizilir(it.ust) && cizilir(it.alt) }

    private fun cizilir(c: IcgoruCubugu): Boolean = c.deger.isFinite() && c.deger >= 0.0

    /**
     * [cubuk]'un boy oranı (0…1): iki çubuğun büyüğü tam boy. Sıfırdan büyük değer hep görünür bir uç alır (çizen en
     * az birkaç dp çizer). Üstteki küçük olabilir ("Yürüdüğün günlerde akşam ekranı daha kısa").
     */
    fun oran(k: IcgoruKarsilastirmasi, cubuk: IcgoruCubugu): Float {
        val enBuyuk = maxOf(k.ust.deger, k.alt.deger)
        return if (enBuyuk <= 0.0) 0f else (cubuk.deger / enBuyuk).toFloat().coerceIn(0f, 1f)
    }

    /**
     * §12: Kalam metni olduğu gibi, ardından sayılar, ardından alt satır. Cümlede sayı yoktur (§10.3); gören çubukların
     * yanında okur, TalkBack motorun sayılı söyleyişinden ([Icgoru.ayrinti], birimler açılarak: [sesli]). Çubuk
     * çizildiği hâlde söyleyiş yoksa çubukların kendi yazısı okunur: görünen sayı okunmadan kalmaz.
     */
    fun okunus(icgoru: Icgoru): String {
        val sayilar = icgoru.ayrinti?.trim()?.takeIf { it.isNotEmpty() }
            ?: karsilastirma(icgoru)?.let { k -> "${k.ust.etiket} ${k.ust.yazi}; ${k.alt.etiket.replaceFirstChar { it.lowercase(TR) }} ${k.alt.yazi}." }
        return listOfNotNull(icgoru.metin.trim(), sayilar?.let(::sesli), alt(icgoru.gunSayisi)).joinToString(" ")
    }

    /**
     * Kısaltılmış süre birimlerini açar ("4 sa 56 dk" → "4 saat 56 dakika"): motorun söyleyişi çubukların kısa
     * yazısını taşır, TalkBack ise bütün Kulis'te süreyi sözcükle okur (§12). Yalnız rakamdan sonraki birim açılır.
     */
    fun sesli(metin: String): String = metin.replace(SA, " saat").replace(DK, " dakika")

    // Boşluk ya da bölünmez boşluk (U+00A0).
    private val SA = Regex("""(?<=\d)[  ]sa(?![\p{L}\d])""")
    private val DK = Regex("""(?<=\d)[  ]dk(?![\p{L}\d])""")
}
