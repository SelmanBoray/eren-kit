package dev.eren.ajanda.ezber.plan

/**
 * İletinin bağlılık işaretleri (§4.2 adım 4). Listeler kapalıdır; her genişletme derlemle yeniden ölçülür.
 * Ret, koşul, geçmiş, aktarma ve şaka yalnız kesinliği düşürür; bu yüzden geniş tutulmuşlardır.
 */
internal enum class Isaret {
    /** Soru işareti ya da soru eki. */
    SORU,
    /** "-elim/-alım", "-sak/-sek", "-sene/-sana", "hadi": öneri. */
    ONERI,
    /** Ortak eyleme çağıran soru: "gelir misin", "var mısın", "müsait misin", "görüşebilir miyiz". */
    DAVET_SORUSU,
    /** Zamanı soran öneri: "olur mu", "uyar mı", "nasıl", "ne dersin". */
    ZAMAN_SORUSU,
    /** Yalnız müsaitlik soruluyor ("müsait misin", "boş musun"). */
    MUSAITLIK,
    /** Buluşma fiili: buluş-, görüş-, takıl-, uğra-, bekle-. */
    BULUSMA,
    /** Buluşmayı söyleyen onay: "görüşürüz", "bekliyorum", "oradayım", "geliyorum", "ofiste olurum". */
    ONAY_GUCLU,
    /** Yalnız kabul: "tamam", "olur", "ok", "anlaştık", 👍. */
    ONAY_ZAYIF,
    RET,
    KOSUL,
    GECMIS,
    AKTARMA,
    SAKA,
    GIZLI,
    /** Buluşma olmayan tekil eylem ya da varlık bildirimi: "gidiyorum", "kalkıyor", "var", "gelecek". */
    BASKA_EYLEM,
}

internal object BaglilikOkuyucu {
    private const val O = "(?<![a-z0-9])"
    private const val S = "(?![a-z0-9])"
    private fun rx(p: String) = Regex(p.replace(" ", "\\s+"))
    private fun ifadeler(vararg p: String) = rx("$O(?:" + p.joinToString("|") + ")$S")

    // --- Önce ifadeler (içlerindeki "yok", "değil", "var" tek başına sayılmasın) ---
    private val ONAY_ZAYIF_IFADE = ifadeler("sorun yok", "problem yok", "sorun degil", "problem degil", "dert degil",
        "bana uyar", "bana uygun", "olur tabi[i]?")
    private val ONAY_GUCLU_IFADE = ifadeler("orada olurum", "orda olurum", "orada oluruz", "orda oluruz",
        "orada olucam", "orda olcam", "orada olacagim", "burada olurum", "kapida olurum", "gorusmek uzere",
        "see you", "kapidayim")
    private val YERDE_OLURUM = rx("$O([a-z]+)'?(?:de|da|te|ta) (?:olurum|oluruz|olucam|olcam|olacagim|olacagiz)$S")
    private val RET_IFADE = ifadeler("baska zaman", "baska bir zaman", "kusura bakma", "isim var", "isim cikti",
        "musait degilim", "uygun degilim", "mumkun degil")
    private val KOSUL_IFADE = ifadeler("haber veririm", "haber ver[a-z]*", "duruma gore", "teyit ederim",
        "emin degilim", "bir bakayim", "bakip donerim", "yazarim sana", "sana yazarim")
    private val SAKA_IFADE = ifadeler("tabi canim", "tabii canim", "hadi oradan", "hadi ordan", "yok artik",
        "ruyanda", "ruyanda gor", "hayal et[a-z]*", "dalga geciyorum")
    private val AKTARMA_IFADE = ifadeler("dedi ki", "demis ki", "diyor ki")
    private val DAVET_IFADE = rx(
        "$O(?:gelir|gelebilir|gelmek ister|ister|musait|uygun|bos|katilir|katilabilir|var|cikar|cikabilir|ugrar|" +
            "ugrayabilir|gorusebilir|bulusabilir|gorusur|bulusur|gelecek|geliyor|takilir)\\s*" +
            "(?:misin|musun|misiniz|musunuz|miyiz|muyuz)$S|$O(?:gelcen|gelicen|gelecen) mi$S|" +
            "${O}kim (?:geliyor|gelir|gelecek|var)$S",
    )
    private val MUSAITLIK_IFADE = rx("$O(?:musait|bos|uygun) (?:misin|musun|misiniz|musunuz)$S|${O}vaktin var mi$S")
    private val ZAMAN_SORUSU_IFADE = ifadeler("olur mu", "olurmu", "uyar mi", "uyarmi", "uygun mu", "uygunmu",
        "nasil", "ne dersin", "ne dersiniz", "ne diyorsun", "ne diyosun", "ne dersin[a-z]*")

    // --- Sözcükler ---
    private val SORU_EKI = setOf("mi", "mu", "mii", "muu", "misin", "musun", "misiniz", "musunuz", "miyiz", "muyuz",
        "miydi", "muydu", "midir", "mudur", "miyim", "muyum")
    private val BITISIK_SORU = Regex("^[a-z]+(?:ur|ir|ar|er|in|un|an|en)(?:mi|mu|misin|musun|miyiz|muyuz)$")

    private val ONAY_GUCLU = setOf("gorusuruz", "gorusuruk", "gorusurz", "grsrz", "gorusuz", "bulusuruz",
        "bulusuruk", "bekliyorum", "bekliyoruz", "beklerim", "bekleriz", "oradayim", "oradayiz", "ordayim",
        "ordayiz", "geliyorum", "geliyoruz", "geliyom", "gelirim", "geliriz", "gelcem", "gelicem", "gelecegim",
        "gelecegiz", "gelcez", "gelicez", "ugrarim", "ugrariz", "ugruyorum", "ugrayacagim", "ugricam")
    private val ONAY_ZAYIF = setOf("tamam", "tamamdir", "tamamdr", "tmm", "tmmdir", "tmmdr", "ok", "okey", "okay",
        "oke", "oki", "okdir", "olur", "anlastik", "anlasildi", "anlastim", "super", "harika", "sahane", "mukemmel",
        "kesin", "kesinlikle", "tabii", "tabi", "tabiki", "tabiiki", "evet", "evt", "uyar", "uygun", "olsun", "deal",
        "sure", "yes", "yep", "yup", "aynen", "peki", "eyvallah")
    private val YER_ZARFI = setOf("ora", "orda", "orada", "bura", "burda", "burada", "kapi", "kapida", "ev", "evde")

    private val RET = setOf("olmaz", "olmuyor", "olmayacak", "olmicak", "olmucak", "olmaycak", "gelemem",
        "gelemiyorum", "gelemeyecegim", "gelemicem", "gelemiycem", "gelemeyiz", "gelemiyoruz", "yapamam",
        "yapamiyorum", "yetisemem", "yetisemiyorum", "katilamam", "gidemem", "cikamam", "hayir", "yok", "degil",
        "degilim", "degiliz", "maalesef", "malesef", "no", "nope")
    private val RET_KOKU = Regex("^(?:iptal|vazgec|ertele)[a-z]*$")
    private val RET_OLUMSUZ = Regex(
        "^[a-z]{2,}(?:(?:mi|mu)yor(?:um|uz|sun|lar|du)?|(?:me|ma)(?:z|m|yiz|yacak[a-z]*|yecek[a-z]*|" +
            "yacag[a-z]*|yeceg[a-z]*|ycak|ycek|ycam|ycem|cam|cem|di|dim|dik|din)|(?:ama|eme)(?:m|z|yiz|dim|dik))$",
    )
    private val RET_DEGIL = setOf("tamam", "tamamm", "hamam", "imam", "yemem", "aksam", "sinemam", "anlam")

    private val KOSUL = setOf("eger", "belki", "galiba", "sanirim", "herhalde", "muhtemelen", "bakariz", "bakalim",
        "bakarim", "ayarlariz", "ayarlarim", "acaba", "insallah", "insaallah", "inshallah", "nasip", "ihtimal",
        "olabilir", "olabilirim", "olabiliriz", "teyit", "kesinlesince", "netlesince", "bilmiyorum", "bilmem",
        "emin", "planliyoruz", "planliyorum", "dusunuyorum", "dusunuyoruz", "sanki", "umarim", "yoksa", "gibiyim")
    private val KOSUL_EKI = Regex(
        "^[a-z]{2,}(?:rsa|rse|rsam|rsem|rsan|rsen|rsak|rsek|rsaniz|rseniz|ysa|yse|ysam|ysem|ysan|ysen|msa|mse|" +
            "msam|msem|msan|msen|zsa|zse|zsam|zsem|zsan|zsen)$|^(?:musaits|uyguns|boss)[a-z]*$|" +
            "^[a-z]{2,}(?:ebil|abil)[a-z]*$|^[a-z]{2,}(?:ince|inca|unce|unca)$",
    )

    private val GECMIS = setOf("dun", "dunku", "dunden", "gecen", "gecenlerde", "demin", "deminki", "evvelsi",
        "geldi", "gitti", "oldu", "bitti", "basladi", "kaldi", "yapti", "aldi", "gordu", "buldu", "cikti", "girdi",
        "dondu", "kacti", "durdu", "aradi", "ugradi", "acti", "gecti", "dedi", "sordu", "yazdi", "kacirdi")
    private val GECMIS_EKI = Regex(
        "^[a-z]{3,}(?:dik|duk|tik|tuk|dim|dum|tim|tum|diniz|dunuz|tiniz|tunuz|din|dun|tin|tun)$|" +
            "^[a-z]{3,}(?:ildi|ndi|ndu|ldu|rdi|rdu|tti|ttu|ktu|kti|pti|ptu|sti|stu|cti|ctu)$|" +
            "^[a-z]{3,}(?:mis|mus|misti|musti|mistim|mustum|mistik|mustuk|mistin|mustun|misiz|musuz|missin|mussun)$|" +
            "^[a-z]{2,}(?:yordu|yorduk|yordum|yordun)$",
    )
    private val GECMIS_DEGIL = setOf("kadin", "yardim", "musaitim", "anlastik", "anlastim", "pratik", "estetik",
        "politik", "romantik", "plastik", "elastik", "otantik", "mantik", "antik", "kritik", "teknik", "elektrik",
        "lastik", "istatistik", "matematik", "ritmik", "simdi", "hadi", "haydi", "kendi", "yedi", "alti", "parti",
        "saati", "hayati", "gecmis", "yemis", "bugun", "gorusuruz", "tamamdir", "boyutu", "ortu", "kutu", "sanatsal",
        "kahvalti", "toplanti", "aksamustu", "aksamusti", "taktik", "dortu", "etudu", "hindi", "sahsen")

    private val AKTARMA = setOf("dedi", "demis", "diyor", "diyormus", "dediler", "demisler", "soyledi", "soylemis",
        "yazdi", "yazmis", "anlatti", "sordu", "sormus", "diye", "dedin", "demistin", "demisti", "dersin")
    private val SAKA_SOZ = Regex(
        "^(?:saka[a-z]*|haha[a-z]*|hah|ahah[a-z]*|jsjs[a-z]*|sjsj[a-z]*|asjd[a-z]*|asdf[a-z]*|lol|lmao|xd|xdd|" +
            "kdkd[a-z]*|skdj[a-z]*)$",
    )
    private val GIZLI = Regex("^(?:kod|kodu|kodun|kodunuz|otp|sifre[a-z]*|dogrulama[a-z]*|parola[a-z]*)$")

    private val BASKA_EYLEM = setOf("var", "vardi", "varmis", "olacak", "olcak", "olucak", "olacaktir", "lazim",
        "gerek", "gerekiyor", "zorundayim", "basliyor", "bitiyor")
    private val BASKA_EYLEM_EKI = Regex(
        "^[a-z]{2,}(?:iyor|uyor)(?:um|sun|lar)?$|^[a-z]{2,}(?:iyom|uyom)$|" +
            "^[a-z]{2,}(?:ecegim|acagim|icem|icam|ucam|ucem|ecekmis|acakmis)$|^[a-z]{3,}(?:ecek|acak)$|" +
            "^[a-z]{2,}(?:irim|urum|arim|erim)$",
    )
    private val BASKA_EYLEM_DEGIL = setOf("ederim", "tesekkurederim", "gercek")
    private val ONERI_EKI = Regex("^[a-z]{2,}(?:elim|alim)$|^[a-z]{3,}(?:sak|sek)$|^[a-z]{3,}(?:sene|sana)$")
    private val ONERI_DEGIL = setOf("yuksek", "basak", "insana", "kasana")
    private val ONERI = setOf("hadi", "haydi", "hade")
    private val BULUSMA_KOKU = Regex("^(?:bulus|gorus|takil|ugra|bekle)[a-z]*$")

    private val SOZCUK = Regex("[a-z0-9']+|\\?")

    /** Bildirimin tek yüklemi: varlık ya da gelecek ("iş var", "toplantı olacak"). Geçmiş ve duyulan ("varmış") yok. */
    private val BILDIRIM_YUKLEMI = setOf("var", "olacak", "olcak", "olucak", "olacaktir")
    /** Olayın kimin olduğunu söyleyen zamirler: konuşanın ("benim", "bende"), ortak ("bizim") ya da başkasının. */
    private val SAHIP_ZAMIRI = setOf("benim", "bende", "bizim", "bizde", "onun", "onda", "onlarin", "onlarda")

    /**
     * Bildirilen olay (§4.2 "bildirim"): iletide tek bir varlık ya da gelecek yüklemi var, hemen önündeki sözcük
     * bildirilen olay sözlüğünde ([Sozluk.bildirilen]: yalın ya da ikinci kişi iyeliği) ve iletide başka yüklem
     * (başka eylem) ya da sahiplik zamiri yok. Döner: olay; değilse `null`. Soru, ret, koşul, şaka, aktarma, geçmiş ve
     * gizli içerik karar adımında elenir; burada yalnız cümlenin biçimine bakılır.
     */
    fun bildirilen(m: HazirMetin): Etkinlik? {
        val sozcukler = SOZCUK.findAll(m.duz).map { it.value.replace("'", "") }.filter { it.isNotEmpty() && it != "?" }.toList()
        val yuklemler = sozcukler.indices.filter { sozcukler[it] in BILDIRIM_YUKLEMI }
        val y = yuklemler.singleOrNull() ?: return null
        if (y == 0) return null
        val olay = Sozluk.bildirilen(sozcukler[y - 1]) ?: return null
        for ((i, s) in sozcukler.withIndex()) {
            if (i == y || s.any { it.isDigit() }) continue
            if (s in SAHIP_ZAMIRI) return null
            val eylem = s in BASKA_EYLEM || BASKA_EYLEM_EKI.matches(s)
            if (eylem && s !in ONAY_GUCLU && s !in ONAY_ZAYIF && s !in BASKA_EYLEM_DEGIL) return null
        }
        return olay
    }

    /**
     * Grupta bildirimin ek koşulu (§4.2 "bildirim", grup): zaman ifadelerinin ([zaman]) dışındaki her sözcük kapalı bir
     * listeden: yüklem, bildirilen olay (yalın ya da çoğul ikinci kişi; tekil "nöbetin" grupta tek bir üyeye
     * söylenir, kime olduğu bilinmez), "saat", yer türü ve bütün gruba seslenen ya da duyuru sözleri ([GRUP_SOZU]).
     * Listede olmayan her sözcük (bir üyenin adı, "@" ile anılan kişi, "satış ekibi" gibi bir alt topluluk, "haftalık"
     * gibi bir niteleme) bildirimi düşürür: grupta kimin olayı olduğu belli değilse fiş yok. Kesinlik önce; bazı
     * gerçek duyurular kaçar (derlemde ölçülür).
     */
    fun grupSade(m: HazirMetin, zaman: List<Aralik>): Boolean {
        for (e in SOZCUK.findAll(m.duz)) {
            val a = Aralik(e.range.first, e.range.last + 1)
            if (zaman.any { it.kesisir(a) }) continue
            val s = e.value.replace("'", "")
            if (s.isEmpty() || s == "?") continue
            val olay = Sozluk.bildirilen(s) != null && !Sozluk.ikinciTekil(s)
            val yer = YerTuru.entries.any { it.desen.matches(s) }
            if (s !in BILDIRIM_YUKLEMI && s !in GRUP_SOZU && !olay && !yer) return false
        }
        return true
    }

    /** Bütün gruba seslenme, selam ve duyuru sözleri (kapalı). Tek kişiye seslenen ("hocam", "unutma") yoktur. */
    private val GRUP_SOZU = setOf("saat", "arkadaslar", "arkadaslarim", "millet", "ekip", "herkes", "herkese", "tum",
        "butun", "selam", "selamlar", "merhaba", "merhabalar", "hatirlatma", "duyuru", "bilginize", "bilgilerinize",
        "unutmayin", "haberiniz", "olsun")

    fun oku(m: HazirMetin): Set<Isaret> {
        val duz = m.duz
        val isaret = mutableSetOf<Isaret>()
        val dolu = mutableListOf<Aralik>()

        fun ifade(r: Regex, i: Isaret, tuket: Boolean = true) {
            for (e in r.findAll(duz)) {
                val a = Aralik(e.range.first, e.range.last + 1)
                if (dolu.any { it.kesisir(a) }) continue
                isaret += i
                if (tuket) dolu += a
            }
        }
        ifade(SAKA_IFADE, Isaret.SAKA)
        ifade(AKTARMA_IFADE, Isaret.AKTARMA)
        ifade(ONAY_ZAYIF_IFADE, Isaret.ONAY_ZAYIF)
        ifade(ONAY_GUCLU_IFADE, Isaret.ONAY_GUCLU)
        ifade(RET_IFADE, Isaret.RET)
        ifade(KOSUL_IFADE, Isaret.KOSUL)
        ifade(MUSAITLIK_IFADE, Isaret.MUSAITLIK, tuket = false)
        ifade(DAVET_IFADE, Isaret.DAVET_SORUSU)
        ifade(ZAMAN_SORUSU_IFADE, Isaret.ZAMAN_SORUSU)
        for (e in YERDE_OLURUM.findAll(duz)) {
            val a = Aralik(e.range.first, e.range.last + 1)
            if (dolu.any { it.kesisir(a) }) continue
            val yer = e.groupValues[1]
            val yerMi = yer in YER_ZARFI || YerTuru.entries.any { y -> y.desen.matches(yer + "de") || y.desen.matches(yer) }
            if (yerMi) {
                isaret += Isaret.ONAY_GUCLU; dolu += a
            }
        }
        if (Isaret.DAVET_SORUSU in isaret || Isaret.ZAMAN_SORUSU in isaret) isaret += Isaret.SORU

        for (e in SOZCUK.findAll(duz)) {
            val a = Aralik(e.range.first, e.range.last + 1)
            if (dolu.any { it.kesisir(a) }) continue
            val s = e.value.replace("'", "")
            if (s == "?") {
                isaret += Isaret.SORU; continue
            }
            if (s.isEmpty() || s.any { it.isDigit() }) continue
            when {
                s in ONAY_GUCLU -> isaret += Isaret.ONAY_GUCLU
                s in ONAY_ZAYIF -> isaret += Isaret.ONAY_ZAYIF
            }
            if (s in SORU_EKI || BITISIK_SORU.matches(s)) isaret += Isaret.SORU
            if (s in RET || RET_KOKU.matches(s) || (RET_OLUMSUZ.matches(s) && s !in RET_DEGIL)) isaret += Isaret.RET
            if (s in KOSUL || KOSUL_EKI.matches(s)) isaret += Isaret.KOSUL
            // "nöbetin", "toplantınız", "etüdün": iyelikli ad, geçmiş eki değil (bildirilen olay sözlüğü).
            val ad = Sozluk.bildirilen(s) != null
            if (s in GECMIS || (GECMIS_EKI.matches(s) && s !in GECMIS_DEGIL && s !in ONAY_GUCLU && s !in ONAY_ZAYIF && !ad)) {
                isaret += Isaret.GECMIS
            }
            if (s in AKTARMA) isaret += Isaret.AKTARMA
            if (SAKA_SOZ.matches(s)) isaret += Isaret.SAKA
            if (GIZLI.matches(s)) isaret += Isaret.GIZLI
            if (s !in ONAY_GUCLU && s !in ONAY_ZAYIF && s !in BASKA_EYLEM_DEGIL &&
                (s in BASKA_EYLEM || BASKA_EYLEM_EKI.matches(s))
            ) {
                isaret += Isaret.BASKA_EYLEM
            }
            if (s in ONERI || (ONERI_EKI.matches(s) && s !in ONERI_DEGIL)) isaret += Isaret.ONERI
            if (BULUSMA_KOKU.matches(s)) isaret += Isaret.BULUSMA
        }
        if (Simge.BEGENI in m.simgeler) isaret += Isaret.ONAY_ZAYIF
        if (Simge.GULME in m.simgeler) isaret += Isaret.SAKA
        return isaret
    }
}
