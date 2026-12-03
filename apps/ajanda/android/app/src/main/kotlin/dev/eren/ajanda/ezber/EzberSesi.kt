package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/**
 * Ezber'in sesi (EZBER.md §2.2, `KULIS.md` §10.1): kısa kuralları ve yardımcı biçimleri. Ezber kimseyi, kullanıcıyı da,
 * nitelemez; sebep iddia etmez; bir maddeyi başka bir maddeyle ilişkilendirmez. Bütün cümleler şablondan gelir.
 */
object EzberSesi {
    private val TR = Locale.forLanguageTag("tr")

    /**
     * Hiçbir üretilmiş metinde geçmeyecek sözler: `KULIS.md` §10.1'in listesi ve EZBER.md §2.2'nin ekledikleri.
     * "yalnız" belgede kişi anlamında yasaktır; Ezber metinlerinde hiçbir anlamda kullanılmaz (ayırt etmek kural ister).
     * "çok" ayrıca [yasakliSozVar]'da: "en çok" ve "daha çok" dışında yasak. Konuşma maddesi ilişki yorumu yapmaz
     * ("konuştunuz", "en yakın").
     */
    val YASAK: List<String> = listOf(
        // KULIS.md §10.1: yargı ve sebep
        "fazla", "boşa", "verimsiz", "bağımlı", "çünkü", "bu yüzden", "sayesinde",
        // EZBER.md §2.2
        "sağlıksız", "yalnız", "asosyal", "tembel", "takıntı", "kaçış",
        // EZBER.md §2.2 ve §2.6: ilişki yorumu
        "konuştunuz", "en yakın",
    )

    private val COK = Regex("(?<!daha )(?<!en )(?<!\\p{L})çok(?!\\p{L})", RegexOption.IGNORE_CASE)

    /** Metinde yasak bir söz var mı (sözcük sınırıyla; büyük-küçük harf gözetmez). Döner: bulunan söz ya da `null`. */
    fun yasakliSozVar(metin: String): String? {
        val k = metin.lowercase(TR)
        for (y in YASAK) if (Regex("(?<!\\p{L})${Regex.escape(y)}").containsMatchIn(k)) return y
        return if (COK.containsMatchIn(k)) "çok" else null
    }

    /** Anahtar ve karşılaştırma için ad: kırpılmış, boşlukları teklenmiş, Türkçe küçük harf. */
    fun normal(s: String): String = s.trim().replace(Regex("\\s+"), " ").lowercase(TR)

    private val GUNLER = arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")
    fun gunAdi(g: DayOfWeek): String = GUNLER[g.value - 1]

    /** "07:30", gece yarısı "gece yarısı" (§10.7: 00:00 yazılmaz). Dakika günün içine katlanır. */
    fun saatSoz(dk: Int): String {
        val m = Math.floorMod(dk, 1440)
        return TurkceMetin.saatSoz(LocalTime.of(m / 60, m % 60))
    }

    /** "5'inde", "6'sında", "4'ünde", "10'unda" (iyelik ve bulunma). */
    fun iyelikte(n: Int): String {
        val i = TurkceMetin.iyelik(n.toLong())
        return i + if (i.last() == 'i' || i.last() == 'ü') "nde" else "nda"
    }

    private val AY_AYRILMA = arrayOf("tan", "tan", "tan", "dan", "tan", "dan", "dan", "tan", "den", "den", "dan", "tan")

    /** "3 Kasım'dan", "12 Eylül'den". */
    fun tarihten(t: LocalDate): String = "${TurkceMetin.tarih(t)}'${AY_AYRILMA[t.monthValue - 1]}"

    /** "3 Ekim–30 Ekim". */
    fun tarihAraligi(bas: LocalDate, son: LocalDate): String = "${TurkceMetin.tarih(bas)}–${TurkceMetin.tarih(son)}"

    /**
     * Kanıt satırı (EZBER.md §8.5): "6 haftanın 5'inde · 3 Kasım'dan beri", "28 günün 24'ünde · …"; değişimde
     * "42 güne bakarak." (yalnız o; "Bir ilişki, sebep değil." eklenmez: değişim ilişki iddia etmez).
     */
    fun dayanakMetni(tur: MaddeTuru, d: Dayanak, ilkGun: LocalDate): String {
        if (tur == MaddeTuru.DEGISIM) return "${TurkceMetin.sayi(d.gozlenen)} güne bakarak."
        val birim = if (d.birim == DayanakBirimi.HAFTA) "haftanın" else "günün"
        return "${TurkceMetin.sayi(d.gozlenen)} $birim ${iyelikte(d.tutan)} · ${tarihten(ilkGun)} beri"
    }

    const val SOLUYOR_ALT = "Son üç haftada görülmedi."
    const val ESKI_ALT = "Son sekiz haftada görülmedi."

    /** "Unut" onay penceresinin cümlesi. */
    fun unutOnayi(hamSatir: Int): String = if (hamSatir > 0) {
        "Bu madde ve dayandığı ${TurkceMetin.yaziyla(hamSatir)} kayıt silinecek."
    } else "Bu madde silinecek. Dayandığı gözlemler Kulis'te kalır; bu madde onlardan yeniden çıkarılmaz."

    /** "Unut"tan sonraki bilgi cümlesi. */
    fun unutuldu(hamSatir: Int): String = if (hamSatir > 0) {
        "Madde ve dayandığı ${TurkceMetin.yaziyla(hamSatir)} kayıt silindi."
    } else "Madde silindi; dayandığı gözlemlerden yeniden çıkarılmayacak."

    /** "Yanlış"ın tostu (EZBER.md §2.5). */
    const val YANLIS_TOSTU = "Bunu bir daha söylemeyeceğim."
}
