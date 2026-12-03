package dev.eren.ajanda.ezber.plan

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** [bas, son) karakter aralığı ([HazirMetin.duz] ve [HazirMetin.ham] için aynı). */
internal data class Aralik(val bas: Int, val son: Int) {
    fun kesisir(o: Aralik) = bas < o.son && o.bas < son
}

/** Bir gün ifadesi ve verdiği tarih(ler). İki tarih: ifade iki türlü okunabiliyor. */
internal class GunAdayi(val aralik: Aralik, val tarihler: List<LocalDate>, val belirsiz: Boolean)

/** Bir saat ifadesi; gün parçası henüz uygulanmamış ham saat. [yirmiDort]: "09:30", "15:00" gibi açık yazım. */
internal class SaatAdayi(val aralik: Aralik, val saat: Int, val dakika: Int, val yirmiDort: Boolean)

internal class BolumAdayi(val aralik: Aralik, val bolum: GunBolumu)

internal enum class ZamanBayragi {
    /** "dün", "geçen cumartesi": iletinin konusu geçmiş. */
    GECMIS,
    /** "ertesi gün", ya da iki türlü okunabilen gün. */
    BELIRSIZ_GUN,
    /** "hafta sonu", "bir ara", "cumartesileri", "her cuma": gün vermez. */
    BULANIK_GUN,
    /** Referans 00:00-05:00 arasında ve "bugün/yarın" gibi göreli gün var: konuşan hâlâ dünü yaşıyor olabilir. */
    GECE_YARISI,
    /** "3-5 arası", "3'ten sonra", "5'e kadar", "3 veya 4": tek an değil. */
    ARALIK,
    /** "15.12" gibi eksiz noktalı yazım: saat de tarih de olabilir (§4.2 adım 3: aday düşer). */
    NOKTA_BELIRSIZ,
    /** Takvime oturmayan ya da kendiyle çelişen zaman: "25:00", "32 aralık", "sabah 15:00". */
    CELISKI,
}

internal class ZamanOkumasi(
    val gunler: List<GunAdayi>,
    val saatler: List<SaatAdayi>,
    val bolumler: List<BolumAdayi>,
    val bayraklar: Set<ZamanBayragi>,
)

/**
 * Türkçe gün ve saat ifadelerini bulur (§4.2 adım 2-3). Yalnız bulur ve göreli günleri referans güne göre
 * tarihe çevirir; saat seçenekleri ve an [PlanTaniyici]'da çözülür.
 */
internal object ZamanOkuyucu {
    private const val O = "(?<![a-z0-9])"
    private const val S = "(?![a-z0-9])"

    /** Desendeki her boşluk "bir ya da çok boşluk" olur. İsteğe bağlı boşluk için açıkça \s* yazılır. */
    private fun rx(p: String) = Regex(p.replace(" ", "\\s+"))

    private val AYLAR = listOf(
        "ocak", "subat", "mart", "nisan", "mayis", "haziran", "temmuz", "agustos", "eylul", "ekim", "kasim", "aralik",
    )

    private val AY_TARIHI = rx("$O(\\d{1,2})\\s*'?\\s*(${AYLAR.joinToString("|")})[a-z']*$S(?: (\\d{4})$S)?")
    private val NOKTALI_TARIH = Regex("$O(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d{2})(?![0-9.])")
    private val EGIK_TARIH = Regex("$O(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?(?![0-9/])")

    private val OBUR_GUN = rx("$O(?:yarindan sonra|obur\\s*gun[a-z]*|obursu\\s*gun[a-z]*)$S")
    private val BU_BOLUM = rx("$O(?:bu (?:aksam|sabah|gece|ogleden sonra|oglen|ogle))(?:ki|leyin)?$S")
    private val BUGUN = rx("$O(?:bugun|bu gun)(?:ku|e|den|un|de)?$S")
    private val YARIN = rx("$O(?:yarin|yrn)(?:a|i|ki|dan|in|daki)?$S")
    private val ERTESI = rx("${O}ertesi gun[a-z]*$S")
    private val HAFTA_GUNU = rx(
        "$O(?:(bu|haftaya|gelecek hafta|onumuzdeki hafta|onumuzdeki|gelecek|bir sonraki|gecen hafta|gecen|her) )?" +
            "(pazartesi|sali|carsamba|persembe|cumartesi|cuma|pazar)('?[a-z]*)(?: (gunu[a-z]*))?$S",
    )
    private val BULANIK = rx(
        "$O(?:hafta\\s*sonu[a-z]*|hafta ici|bir\\s*ara|musait ol[a-z]*|uygun ol[a-z]*|ileride|yakinda|" +
            "bu hafta[a-z]*|haftaya|gelecek hafta[a-z]*|onumuzdeki hafta[a-z]*|bu ay|gelecek ay|seneye|" +
            "bugunlerde|her gun|hergun|bir gun)$S",
    )
    private val GECMIS = rx(
        "$O(?:dun|dunku|dunden|evvelsi gun|evvelki gun|onceki gun|gecen hafta[a-z]*|gecen gun|gecenlerde|" +
            "gecen sefer|gecen ay|az once|biraz once|demin|deminki)$S",
    )
    private val BOLUM = rx(
        "$O(?:(ogleden sonra)|(sabah)(?:leyin|ki|a|i|tan)?|(ogle)(?:n|yin|ye|den|ki|nleyin|ne)?|" +
            "(aksam)(?:leyin|ki|a|i|dan|ustu|usti)?|(gece)(?:leyin|ki|ye|si|den)?)$S",
    )

    private val CEYREK_GECE = Regex("(?<![0-9.:/a-z])(\\d{1,2})'?(?:i|u|yi|yu|si|su)?\\s+ceyrek\\s+gece(?![a-z])")
    private val CEYREK_KALA = Regex("(?<![0-9.:/a-z])(\\d{1,2})'?(?:e|a|ye|ya)?\\s+ceyrek\\s+kala(?![a-z])")
    private val KOLON = Regex(
        "(?<![0-9.:/])(\\d{1,2})([:.])(\\d{2})(?![0-9]|[.:/][0-9])" +
            "((?:'|\\s)?(?:den|dan|ten|tan|de|da|te|ta|ye|ya|e|a)(?![a-z]))?",
    )
    private val SAAT_RAKAM = Regex(
        "${O}saat\\s+(\\d{1,2})(?![0-9]|[:.][0-9])(\\s*bucuk)?(?:'?(?:de|da|te|ta)|\\s(?:de|da|te|ta))?$S",
    )
    private val BUCUK = Regex("(?<![0-9.:/a-z])(\\d{1,2})\\s*bucuk(ta|te|da|de|a|e)?$S")
    private const val SAYI_SOZ = "on bir|on iki|bir|iki|uc|dort|bes|alti|yedi|sekiz|dokuz|on"
    private val SOZ_SAAT = rx("$O($SAYI_SOZ)(?:( bucuk)(ta|te|da|de)?|'?(?:de|da|te|ta))$S")
    private val SAAT_SOZ = rx("${O}saat ($SAYI_SOZ)$S")
    private val SAAT_YARIM = rx("${O}saat yarim(?:da)?$S")
    private val YERDE = Regex("(?<![0-9.:/,%a-z])(\\d{1,2})'?(de|da|te|ta)$S")
    private val GIBI = Regex("(?<![0-9.:/,%a-z])(\\d{1,2})\\s+gibi$S")

    private val KADAR = Regex("(?<![0-9.:/a-z])\\d{1,2}(?:[:.]\\d{2})?'?\\s*(?:e|a|ye|ya)\\s+(?:kadar|dogru)(?![a-z])")
    private val ITIBAREN = Regex("(?<![0-9.:/a-z])\\d{1,2}(?:[:.]\\d{2})?'?(?:den|dan|ten|tan)(?![a-z])")
    private val ARALIK_DESENI =
        Regex("(?<![0-9.:/a-z])\\d{1,2}(?:[:.]\\d{2})?\\s*(?:-|–|ile|ila|veya|ya da|yada|ya)\\s*\\d{1,2}(?:[:.]\\d{2})?(?![0-9])")

    private val SAAT_ONCESI = Regex("saat\\s+$")
    private val BAGLAM_ONCESI = Regex("(?:saat|sabah[a-z]*|aksam[a-z]*|ogle[a-z]*|gece[a-z]*|ogleden sonra)\\s+$")
    private val SURE_SONRASI = Regex("^\\s+(?:saat|saatlik|dakika|dk|gun|yil|ay|kilo|kg|km|lira|tl|kisi|tane)(?![a-z])")
    private val KADAR_SONRASI = Regex("^'?\\s*(?:e|a|ye|ya)?\\s+(?:kadar|dogru)(?![a-z])|^'?(?:den|dan|ten|tan)(?![a-z])")

    private val SOZ_SAYI = mapOf(
        "on bir" to 11, "on iki" to 12, "bir" to 1, "iki" to 2, "uc" to 3, "dort" to 4, "bes" to 5,
        "alti" to 6, "yedi" to 7, "sekiz" to 8, "dokuz" to 9, "on" to 10,
    )
    private val BAGLAM_ISTEYEN = setOf("bir", "iki", "on")
    private val HAFTA_GUNU_SIRASI = listOf("pazartesi", "sali", "carsamba", "persembe", "cuma", "cumartesi", "pazar")
    private val HAFTA_GUNU_EKLERI = setOf(
        "", "a", "e", "ya", "ye", "yi", "yu", "i", "u", "ki", "si", "su", "da", "de", "ta", "te", "dan", "den",
        "ndan", "nden", "sina", "sine", "ya kadar",
    )

    private class Tarayici(val duz: String) {
        val dolu = mutableListOf<Aralik>()
        fun bos(a: Aralik) = dolu.none { it.kesisir(a) }
        fun oncesi(bas: Int, n: Int = 24) = duz.substring(maxOf(0, bas - n), bas)
        fun sonrasi(son: Int, n: Int = 24) = duz.substring(son, minOf(duz.length, son + n))
    }

    private fun MatchResult.aralik() = Aralik(range.first, range.last + 1)

    fun oku(m: HazirMetin, ref: ZonedDateTime): ZamanOkumasi {
        val t = Tarayici(m.duz)
        val duz = m.duz
        val bayrak = mutableSetOf<ZamanBayragi>()
        val gunler = mutableListOf<GunAdayi>()
        val saatler = mutableListOf<SaatAdayi>()
        val bugun = ref.toLocalDate()
        val geceYarisi = ref.hour < 5

        // --- Tarihler (önce: "1.1.2027" saat sanılmasın) ---
        fun tarihEkle(a: Aralik, gun: Int, ay: Int, yilYazisi: String?) {
            t.dolu += a
            val yil = yilYazisi?.let { if (it.length == 2) 2000 + it.toInt() else it.toInt() }
            val tarih = runCatching { LocalDate.of(yil ?: bugun.year, ay, gun) }.getOrNull()
            if (tarih == null) {
                bayrak += ZamanBayragi.CELISKI; return
            }
            val sonuc = if (yil == null && tarih.isBefore(bugun)) tarih.plusYears(1) else tarih
            gunler += GunAdayi(a, listOf(sonuc), belirsiz = false)
        }
        for (r in AY_TARIHI.findAll(duz)) {
            val a = r.aralik()
            if (!t.bos(a)) continue
            tarihEkle(a, r.groupValues[1].toInt(), AYLAR.indexOf(r.groupValues[2]) + 1, r.groups[3]?.value)
        }
        for (r in NOKTALI_TARIH.findAll(duz)) {
            val a = r.aralik()
            if (!t.bos(a)) continue
            tarihEkle(a, r.groupValues[1].toInt(), r.groupValues[2].toInt(), r.groupValues[3])
        }
        for (r in EGIK_TARIH.findAll(duz)) {
            val a = r.aralik()
            if (!t.bos(a)) continue
            tarihEkle(a, r.groupValues[1].toInt(), r.groupValues[2].toInt(), r.groups[3]?.value)
        }

        // --- Saatler ---
        fun saatEkle(a: Aralik, s: Int, d: Int, yirmiDort: Boolean) {
            t.dolu += a
            if (s !in 0..23 || d !in 0..59) {
                bayrak += ZamanBayragi.CELISKI; return
            }
            saatler += SaatAdayi(a, s, d, yirmiDort)
        }
        for (r in CEYREK_GECE.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            saatEkle(a, r.groupValues[1].toInt(), 15, false)
        }
        for (r in CEYREK_KALA.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            val s = r.groupValues[1].toInt()
            saatEkle(a, if (s == 1) 12 else s - 1, 45, false)
        }
        for (r in KOLON.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            val saatYazisi = r.groupValues[1]
            val s = saatYazisi.toInt()
            val d = r.groupValues[3].toInt()
            val ek = r.groupValues[4].trim().removePrefix("'")
            val noktali = r.groupValues[2] == "."
            if (ek in setOf("den", "dan", "ten", "tan") || KADAR_SONRASI.containsMatchIn(t.sonrasi(r.range.first + r.groupValues[1].length + 3))) {
                t.dolu += a; bayrak += ZamanBayragi.ARALIK; continue
            }
            if (noktali && ek.isEmpty() && !SAAT_ONCESI.containsMatchIn(t.oncesi(a.bas))) {
                val tarihOlabilir = s in 1..31 && d in 1..12
                if (tarihOlabilir) {
                    t.dolu += a; bayrak += ZamanBayragi.NOKTA_BELIRSIZ; continue
                }
            }
            saatEkle(a, s, d, (saatYazisi.length == 2 && saatYazisi[0] == '0') || s >= 13 || s == 0)
        }
        for (r in SAAT_RAKAM.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            if (KADAR_SONRASI.containsMatchIn(t.sonrasi(a.son))) {
                t.dolu += a; bayrak += ZamanBayragi.ARALIK; continue
            }
            if (r.groupValues[2].isNotEmpty() && SURE_SONRASI.containsMatchIn(t.sonrasi(a.son))) continue
            val s = r.groupValues[1].toInt()
            saatEkle(a, s, if (r.groupValues[2].isNotEmpty()) 30 else 0, s >= 13 || s == 0)
        }
        for (r in BUCUK.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            if (r.groupValues[2].isEmpty() && SURE_SONRASI.containsMatchIn(t.sonrasi(a.son))) continue
            val s = r.groupValues[1].toInt()
            saatEkle(a, s, 30, s >= 13)
        }
        for (r in SOZ_SAAT.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            val soz = r.groupValues[1].replace(Regex("\\s+"), " ")
            val bucuk = r.groupValues[2].isNotEmpty()
            val bucukEkli = r.groupValues[3].isNotEmpty()
            val baglamli = BAGLAM_ONCESI.containsMatchIn(t.oncesi(a.bas))
            if (Regex("^\\s+(?:bir|1)(?![a-z0-9])").containsMatchIn(t.sonrasi(a.son))) continue
            if ((soz in BAGLAM_ISTEYEN || (bucuk && !bucukEkli)) && !baglamli) continue
            if (bucuk && !bucukEkli && SURE_SONRASI.containsMatchIn(t.sonrasi(a.son))) continue
            saatEkle(a, SOZ_SAYI.getValue(soz), if (bucuk) 30 else 0, false)
        }
        for (r in SAAT_SOZ.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            saatEkle(a, SOZ_SAYI.getValue(r.groupValues[1].replace(Regex("\\s+"), " ")), 0, false)
        }
        for (r in SAAT_YARIM.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            saatEkle(a, 12, 30, true)
        }
        for (r in YERDE.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            if (Regex("^\\s+(?:bir|1)(?![a-z0-9])").containsMatchIn(t.sonrasi(a.son))) continue
            val s = r.groupValues[1].toInt()
            if (s == 0 || s > 24) continue
            saatEkle(a, s, 0, s >= 13)
        }
        for (r in GIBI.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            val s = r.groupValues[1].toInt()
            if (s !in 1..23) continue
            saatEkle(a, s, 0, s >= 13)
        }
        if (KADAR.containsMatchIn(duz) || ITIBAREN.containsMatchIn(duz) || ARALIK_DESENI.containsMatchIn(duz)) {
            bayrak += ZamanBayragi.ARALIK
        }

        // --- Günler ---
        fun goreliEkle(a: Aralik, tarih: LocalDate) {
            t.dolu += a
            if (geceYarisi) {
                bayrak += ZamanBayragi.GECE_YARISI
                gunler += GunAdayi(a, listOf(tarih, tarih.minusDays(1)), belirsiz = true)
            } else {
                gunler += GunAdayi(a, listOf(tarih), belirsiz = false)
            }
        }
        for (r in OBUR_GUN.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) goreliEkle(a, bugun.plusDays(2))
        }
        for (r in BU_BOLUM.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) goreliEkle(a, bugun)
        }
        for (r in BUGUN.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) goreliEkle(a, bugun)
        }
        for (r in YARIN.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) goreliEkle(a, bugun.plusDays(1))
        }
        for (r in HAFTA_GUNU.findAll(duz)) {
            val a = r.aralik(); if (!t.bos(a)) continue
            val niteleyen = r.groupValues[1].replace(Regex("\\s+"), " ")
            val ad = r.groupValues[2]
            val ek = r.groupValues[3].removePrefix("'")
            if (ek in setOf("leri", "lari")) {
                t.dolu += a; bayrak += ZamanBayragi.BULANIK_GUN; continue
            }
            if (ek !in HAFTA_GUNU_EKLERI) continue
            if (ad == "pazar" && ek.isNotEmpty()) continue // "pazara", "pazarda": çarşı pazar olabilir
            t.dolu += a
            val hedef = HAFTA_GUNU_SIRASI.indexOf(ad) + 1
            val simdi = bugun.dayOfWeek.value
            val ilkSonraki = bugun.plusDays((((hedef - simdi) + 7) % 7).toLong().let { if (it == 0L) 7L else it })
            when (niteleyen) {
                "her" -> bayrak += ZamanBayragi.BULANIK_GUN
                "gecen", "gecen hafta" -> bayrak += ZamanBayragi.GECMIS
                "bu" -> gunler += GunAdayi(a, listOf(bugun.plusDays((hedef - simdi).toLong())), belirsiz = false)
                "haftaya", "gelecek hafta", "onumuzdeki hafta" -> {
                    // Gelecek takvim haftasının o günü ile "ilk sonraki + 7" yalnız hedef bu hafta henüz gelmemişse örtüşür.
                    val gelecekHafta = bugun.with(DayOfWeek.MONDAY).plusWeeks(1).plusDays((hedef - 1).toLong())
                    val artiYedi = bugun.plusDays((((hedef - simdi) + 7) % 7).toLong() + 7)
                    if (gelecekHafta == artiYedi) {
                        gunler += GunAdayi(a, listOf(gelecekHafta), belirsiz = false)
                    } else {
                        gunler += GunAdayi(a, listOf(gelecekHafta, artiYedi), belirsiz = true)
                    }
                }
                "onumuzdeki", "gelecek", "bir sonraki" -> gunler += GunAdayi(a, listOf(ilkSonraki), belirsiz = false)
                else -> {
                    when {
                        hedef == simdi -> gunler += GunAdayi(a, listOf(bugun, bugun.plusDays(7)), belirsiz = true)
                        geceYarisi && hedef == bugun.minusDays(1).dayOfWeek.value -> {
                            bayrak += ZamanBayragi.GECE_YARISI
                            gunler += GunAdayi(a, listOf(ilkSonraki, bugun.minusDays(1)), belirsiz = true)
                        }
                        else -> gunler += GunAdayi(a, listOf(ilkSonraki), belirsiz = false)
                    }
                }
            }
        }
        for (r in ERTESI.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) {
                t.dolu += a; bayrak += ZamanBayragi.BELIRSIZ_GUN
            }
        }
        for (r in GECMIS.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) {
                t.dolu += a; bayrak += ZamanBayragi.GECMIS
            }
        }
        for (r in BULANIK.findAll(duz)) {
            val a = r.aralik(); if (t.bos(a)) {
                t.dolu += a; bayrak += ZamanBayragi.BULANIK_GUN
            }
        }

        // --- Gün parçaları (yalnız saat aralıklarıyla çakışmayanlar: "çeyrek geçe" gece değildir) ---
        val bolumler = BOLUM.findAll(duz).mapNotNull { r ->
            val a = r.aralik()
            if (saatler.any { it.aralik.kesisir(a) }) return@mapNotNull null
            val b = when {
                r.groups[1] != null -> GunBolumu.OGLEDEN_SONRA
                r.groups[2] != null -> GunBolumu.SABAH
                r.groups[3] != null -> GunBolumu.OGLE
                r.groups[4] != null -> GunBolumu.AKSAM
                else -> GunBolumu.GECE
            }
            BolumAdayi(a, b)
        }.toList()

        return ZamanOkumasi(gunler, saatler, bolumler, bayrak)
    }

    /** Bir saate en yakın gün parçası: önce gelen (20 karakter içinde), sonra gelen (10 içinde), tek parça. */
    fun bolumBul(s: SaatAdayi, bolumler: List<BolumAdayi>): GunBolumu? {
        bolumler.filter { it.aralik.son <= s.aralik.bas && s.aralik.bas - it.aralik.son <= 20 }
            .maxByOrNull { it.aralik.son }?.let { return it.bolum }
        bolumler.filter { it.aralik.bas >= s.aralik.son && it.aralik.bas - s.aralik.son <= 10 }
            .minByOrNull { it.aralik.bas }?.let { return it.bolum }
        return bolumler.map { it.bolum }.distinct().singleOrNull()
    }

    /**
     * Ham saat + gün parçası -> seçenekler (§4.2 adım 3). null: çelişki ("sabah 15", "gece 2" gibi gün sınırını
     * aşan ya da parçayla uyuşmayan saat). Parçasız 1-6 öğleden sonradır, 7-11 iki seçeneklidir.
     */
    fun saatSecenekleri(s: Int, d: Int, bolum: GunBolumu?, yirmiDort: Boolean): List<LocalTime>? {
        fun st(h: Int) = LocalTime.of(h, d)
        return when (bolum) {
            null -> when {
                yirmiDort || s >= 13 || s == 0 -> listOf(st(s))
                s == 12 -> listOf(st(12))
                s in 1..6 -> listOf(st(s + 12))
                else -> listOf(st(s), st(s + 12))
            }
            GunBolumu.SABAH -> if (s in 4..11) listOf(st(s)) else null
            GunBolumu.OGLE -> when (s) {
                11, 12, 13, 14 -> listOf(st(s))
                1, 2 -> listOf(st(s + 12))
                else -> null
            }
            GunBolumu.OGLEDEN_SONRA -> when (s) {
                in 1..7 -> listOf(st(s + 12))
                in 12..19 -> listOf(st(s))
                else -> null
            }
            GunBolumu.AKSAM -> when (s) {
                in 5..11 -> listOf(st(s + 12))
                in 17..23 -> listOf(st(s))
                else -> null
            }
            GunBolumu.GECE -> when (s) {
                in 8..11 -> listOf(st(s + 12))
                in 20..23 -> listOf(st(s))
                else -> null
            }
        }
    }
}
