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

    fun etkinlik(duz: String): Etkinlik? {
        var enIyi: Etkinlik? = null
        var enIyiBas = Int.MAX_VALUE
        for (e in Etkinlik.entries) {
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
}
