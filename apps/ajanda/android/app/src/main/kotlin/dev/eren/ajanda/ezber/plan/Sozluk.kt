package dev.eren.ajanda.ezber.plan

/*
 * Kapalı sözlükler (§4.2 adım 5). Başlığa yalnız buradaki görünen adlar girer; iletiden başka sözcük taşınmaz.
 * Kökler katlanmış (aksansız, küçük harf) yazılır; ekler kapalı bir listedir ki "mac" "macera"yı tutmasın.
 */

private const val ISIM_EKI =
    "(?:'?(?:a|e|ya|ye|da|de|ta|te|dan|den|tan|ten|i|u|yi|yu|in|un|nin|nun|si|su|sina|sine|sinda|sinde|" +
        "ler|lar|leri|lari|lere|lara|im|um|imiz|umuz|imize|umuza|in|ina|ine|ini|unu|ci|cu|ciye|cuya|ki|ya|ye|" +
        "sinden|sindan|ye|yi|imizde|umuzda|imizi|umuzu|ndan|nden|nda|nde|na|ne|ni|nu|lik))?"

private fun sozcukDeseni(vararg kokler: String): Regex =
    Regex("(?<![a-z0-9])(?:" + kokler.joinToString("|") { it.replace(" ", "\\s+") } + ")" + ISIM_EKI + "(?![a-z0-9])")

/** Etkinlik sözlüğü (~40). [ad] başlıkta görünen biçimdir. */
enum class Etkinlik(val ad: String, vararg kokler: String) {
    KAHVALTI("kahvaltı", "kahvalti"),
    KAHVE("kahve", "kahve"),
    CAY("çay", "cay"),
    OGLE_YEMEGI("öğle yemeği", "ogle yemeg", "ogle yemek"),
    AKSAM_YEMEGI("akşam yemeği", "aksam yemeg", "aksam yemek"),
    YEMEK("yemek", "yemek", "yemeg"),
    BRUNCH("brunch", "brunch"),
    MANGAL("mangal", "mangal"),
    PIKNIK("piknik", "piknik"),
    IFTAR("iftar", "iftar"),
    HALI_SAHA("halı saha", "hali saha", "halisaha"),
    MAC("maç", "mac", "macin", "maca"),
    ANTRENMAN("antrenman", "antrenman", "antreman", "idman"),
    SPOR("spor", "spor salonu", "spor"),
    BASKETBOL("basketbol", "basketbol", "basket"),
    VOLEYBOL("voleybol", "voleybol"),
    TENIS("tenis", "tenis"),
    YUZME("yüzme", "yuzme"),
    YURUYUS("yürüyüş", "yuruyus", "yuruyuse", "yuruyusu"),
    BOWLING("bowling", "bowling"),
    BILARDO("bilardo", "bilardo"),
    SINEMA("sinema", "sinema"),
    FILM("film", "film"),
    TIYATRO("tiyatro", "tiyatro"),
    KONSER("konser", "konser"),
    SERGI("sergi", "sergi"),
    MUZE("müze", "muze"),
    PARTI("parti", "parti"),
    DOGUM_GUNU("doğum günü", "dogum gunu", "dogumgunu"),
    TOPLANTI("toplantı", "toplanti"),
    GORUSME("görüşme", "gorusme"),
    SUNUM("sunum", "sunum"),
    PROVA("prova", "prova"),
    DERS("ders", "ders"),
    ETUT("etüt", "etut", "etud"),
    KUTUPHANE("kütüphane", "kutuphane"),
    PROJE("proje", "proje"),
    DOKTOR("doktor", "doktor"),
    DISCI("dişçi", "disci"),
    KUAFOR("kuaför", "kuafor", "berber"),
    ALISVERIS("alışveriş", "alisveris"),

    // Yalnız bildirilen olay (§4.2 "bildirim"): ortak plan sözlüğüne girmez ("yarın 5te iş çıkışı" teklif değildir).
    IS("iş", "is"),
    MESAI("mesai", "mesai"),
    VARDIYA("vardiya", "vardiya"),
    NOBET("nöbet", "nobet"),
    SINAV("sınav", "sinav"),
    RANDEVU("randevu", "randevu"),
    KURS("kurs", "kurs"),
    ;

    internal val desen: Regex = sozcukDeseni(*kokler)
}

/** Yer türü: yalnız kapalı listeden bir tür; iletideki yer adı ya da adres hiçbir zaman taşınmaz (§4.8). */
enum class YerTuru(val ad: String, vararg kokler: String) {
    EV("ev", "ev", "evim", "bizde", "bize", "bizim ev", "sizde", "sizin ev"),
    OKUL("okul", "okul"),
    KAMPUS("kampüs", "kampus"),
    KAFE("kafe", "kafe", "cafe", "kahveci"),
    AVM("AVM", "avm"),
    PARK("park", "park"),
    SAHIL("sahil", "sahil"),
    KUTUPHANE("kütüphane", "kutuphane"),
    OFIS("ofis", "ofis"),
    SALON("spor salonu", "spor salon"),
    ;

    internal val desen: Regex = sozcukDeseni(*kokler)
}

internal object Sozluk {
    /** "dersin" (ne dersin) ders değildir. */
    private val DERS_DEGIL = Regex("(?<![a-z0-9])(?:ne )?dersin(?:iz)?(?![a-z0-9])")

    /** Ortak plan sözlüğünde olmayan, yalnız bildirilen olay için açılan girdiler. */
    private val YALNIZ_BILDIRIM = setOf(Etkinlik.IS, Etkinlik.MESAI, Etkinlik.VARDIYA, Etkinlik.NOBET, Etkinlik.SINAV,
        Etkinlik.RANDEVU, Etkinlik.KURS)

    /**
     * Bildirilen olay sözlüğü (kapalı): kullanıcıyı ilgilendiren, saati başkasınca söylenebilen olaylar ve kabul edilen
     * yüzey biçimleri. Yalnız yalın ve ikinci kişi iyeliği ("işin", "toplantınız"): birinci kişi ("işim") konuşanın
     * kendi işidir (çoğu zaman ret), üçüncü kişi ("işi", "sınavı") başkasınındır. Maç, tren, dizi, konser ve yemek
     * yoktur: söylenmeleri kullanıcıyı ilgilendirdiklerini göstermez.
     */
    private val BILDIRILEN: Map<String, Etkinlik> = buildMap {
        fun ekle(e: Etkinlik, vararg bicimler: String) = bicimler.forEach { put(it, e) }
        ekle(Etkinlik.IS, "is", "isin", "isiniz")
        ekle(Etkinlik.MESAI, "mesai", "mesain", "mesainiz")
        ekle(Etkinlik.VARDIYA, "vardiya", "vardiyan", "vardiyaniz")
        ekle(Etkinlik.NOBET, "nobet", "nobetin", "nobetiniz")
        ekle(Etkinlik.SINAV, "sinav", "sinavin", "sinaviniz")
        ekle(Etkinlik.RANDEVU, "randevu", "randevun", "randevunuz")
        ekle(Etkinlik.KURS, "kurs", "kursun", "kursunuz")
        ekle(Etkinlik.TOPLANTI, "toplanti", "toplantin", "toplantiniz")
        ekle(Etkinlik.GORUSME, "gorusme", "gorusmen", "gorusmeniz")
        ekle(Etkinlik.SUNUM, "sunum", "sunumun", "sunumunuz")
        ekle(Etkinlik.PROVA, "prova", "provan", "provaniz")
        ekle(Etkinlik.DERS, "ders", "dersin", "dersiniz")
        ekle(Etkinlik.ETUT, "etut", "etudun", "etutun", "etudunuz", "etutunuz")
        ekle(Etkinlik.ANTRENMAN, "antrenman", "antrenmanin", "antrenmaniniz", "idman", "idmanin", "idmaniniz")
        ekle(Etkinlik.DOKTOR, "doktor", "doktorun", "doktorunuz")
        ekle(Etkinlik.DISCI, "disci", "discin", "disciniz")
    }

    /** Bildirilen olay sözlüğünün tekil ikinci kişi biçimleri ("nöbetin"): grupta tek bir üyeye söylenir. */
    private val IKINCI_TEKIL = setOf("isin", "mesain", "vardiyan", "nobetin", "sinavin", "randevun", "kursun",
        "toplantin", "gorusmen", "sunumun", "provan", "dersin", "etudun", "etutun", "antrenmanin", "idmanin",
        "doktorun", "discin")

    /** Katlanmış, kesmesiz tek sözcük bildirilen olay sözlüğündeyse girdisi. */
    fun bildirilen(sozcuk: String): Etkinlik? = BILDIRILEN[sozcuk]

    fun ikinciTekil(sozcuk: String): Boolean = sozcuk in IKINCI_TEKIL

    fun etkinlik(duz: String): Etkinlik? {
        var enIyi: Etkinlik? = null
        var enIyiBas = Int.MAX_VALUE
        for (e in Etkinlik.entries) {
            if (e in YALNIZ_BILDIRIM) continue
            for (m in e.desen.findAll(duz)) {
                if (e == Etkinlik.DERS && DERS_DEGIL.containsMatchIn(m.value)) continue
                // "öğle yemeği" / "akşam yemeği" daha uzun eşleşmedir; aynı başlangıçta uzun kazanır.
                if (m.range.first < enIyiBas) {
                    enIyi = e; enIyiBas = m.range.first
                }
                break
            }
        }
        return enIyi
    }

    fun yerTuru(duz: String): YerTuru? {
        var enIyi: YerTuru? = null
        var enIyiBas = Int.MAX_VALUE
        for (y in YerTuru.entries) {
            val m = y.desen.find(duz) ?: continue
            if (m.range.first < enIyiBas) {
                enIyi = y; enIyiBas = m.range.first
            }
        }
        return enIyi
    }

    /** §4.2 adım 5 başlık şablonu. */
    fun baslik(konusma: Konusma, etkinlik: Etkinlik?): String {
        val ne = etkinlik?.ad ?: "buluşma"
        return if (konusma.grup) "${konusma.ad}: $ne" else "${konusma.ad} ile $ne"
    }

    /**
     * Bildirilen olayın başlığı: birebirde "{Etkinlik} ({konuşma} yazdı)", grupta "{Etkinlik} ({grup} grubunda)".
     * "{konuşma} ile ..." yanlış olurdu (buluşma yok); nerede söylendiği başlıkta kalır, çünkü kayıt fişten ayrılınca
     * dayanağı taşımaz. Grupta yalnız grubun adı: gönderenin adı okunmaz ve saklanmaz (§4.8). Ad [gorunurAd] ile girer.
     */
    fun bildirimBasligi(konusma: Konusma, etkinlik: Etkinlik): String {
        val ne = etkinlik.ad.replaceFirstChar { it.titlecase(TR) }
        val ad = gorunurAd(konusma.ad)
        return if (konusma.grup) "$ne ($ad grubunda)" else "$ne ($ad yazdı)"
    }

    /** Görünen adın en çok uzunluğu (karakter); okuyucunun saklama sınırıyla aynı. */
    const val AD_EN_UZUN = 60

    /**
     * Başkasının seçtiği adın (grup adı, karşıdakinin adı) başlığa ve ekrana giren biçimi: tek satır, boşluklar
     * teklenmiş, denetim ve biçim karakterleri (yön denetimi, sıfır genişlikli boşluk) atılmış, en çok [AD_EN_UZUN].
     * Okuyucu adı zaten böyle verir; burada yeniden yapılır ki başka bir çağıran temizlenmemiş ad geçiremesin.
     * Emoji dizilerinin birleştiricileri (U+200C, U+200D) kalır.
     */
    fun gorunurAd(ham: String): String {
        val temiz = buildString(ham.length) {
            for (c in ham) when {
                Character.isWhitespace(c) || Character.isSpaceChar(c) -> append(' ')
                c == '‌' || c == '‍' -> append(c)
                Character.getType(c).let { t -> t == Character.CONTROL.toInt() || t == Character.FORMAT.toInt() } -> {}
                else -> append(c)
            }
        }
        val tek = temiz.replace(Regex(" +"), " ").trim()
        if (tek.length <= AD_EN_UZUN) return tek
        // Vekil çifti yarıda kesilmesin.
        val son = if (Character.isHighSurrogate(tek[AD_EN_UZUN - 1])) AD_EN_UZUN - 1 else AD_EN_UZUN
        return tek.substring(0, son).trim()
    }

    private val TR = java.util.Locale.forLanguageTag("tr")
}
