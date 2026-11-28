package dev.eren.ajanda.gozlem

import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Gözlem metinlerinin Türkçe biçimleri (saf): sayı, süre, saat ve sayıya gelen ekler ("08:30'da", "07:00'de",
 * "09:40'ta"). Ek, sayının okunuşunun son sözcüğüne göre seçilir (ünlü uyumu ve sert ünsüz benzeşmesi).
 */
object TurkceMetin {
    private val BIRLER = arrayOf("", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    private val ONLAR = arrayOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
    private const val KALIN = "aıou"
    private const val INCE = "eiöü"
    private const val SERT = "çfhkpsşt"

    /** Sayının okunuşunun son sözcüğü (ekin seçimi için): 0 "sıfır", 30 "otuz", 1200 "yüz", 5000 "bin". */
    fun sonSozcuk(n: Long): String {
        val m = abs(n)
        if (m == 0L) return "sıfır"
        if (m % 10 != 0L) return BIRLER[(m % 10).toInt()]
        if ((m / 10) % 10 != 0L) return ONLAR[((m / 10) % 10).toInt()]
        if ((m / 100) % 10 != 0L) return "yüz"
        if ((m / 1000) % 1000 != 0L) return "bin"
        if ((m / 1_000_000) % 1000 != 0L) return "milyon"
        return "milyar"
    }

    private enum class Ek { BULUNMA, AYRILMA, YONELME, BELIRTME }

    private fun ek(sozcuk: String, ek: Ek): String {
        val s = sozcuk.lowercase(Locale.forLanguageTag("tr"))
        val sonUnlu = s.lastOrNull { it in KALIN || it in INCE } ?: 'e'
        val kalin = sonUnlu in KALIN
        val sonHarf = s.lastOrNull() ?: 'e'
        val unluyleBiter = sonHarf in KALIN || sonHarf in INCE
        val sert = sonHarf in SERT
        return when (ek) {
            Ek.BULUNMA -> (if (sert) "t" else "d") + (if (kalin) "a" else "e")
            Ek.AYRILMA -> (if (sert) "t" else "d") + (if (kalin) "an" else "en")
            Ek.YONELME -> (if (unluyleBiter) "y" else "") + (if (kalin) "a" else "e")
            Ek.BELIRTME -> (if (unluyleBiter) "y" else "") + when (sonUnlu) {
                'a', 'ı' -> "ı"
                'o', 'u' -> "u"
                'e', 'i' -> "i"
                else -> "ü"
            }
        }
    }

    private fun saatSozcugu(t: LocalTime): String = if (t.minute != 0) sonSozcuk(t.minute.toLong()) else sonSozcuk(t.hour.toLong())

    /** "08:30". */
    fun saat(t: LocalTime): String = String.format(Locale.ROOT, "%02d:%02d", t.hour, t.minute)

    /** "08:30'da", "07:00'de", "09:40'ta". */
    fun saatte(t: LocalTime): String = saat(t) + "'" + ek(saatSozcugu(t), Ek.BULUNMA)

    /** "08:30'dan", "07:00'den", "09:40'tan". */
    fun saatten(t: LocalTime): String = saat(t) + "'" + ek(saatSozcugu(t), Ek.AYRILMA)

    /** "08:30'a", "07:00'ye" ("yedi"), "09:40'a". */
    fun saate(t: LocalTime): String = saat(t) + "'" + ek(saatSozcugu(t), Ek.YONELME)

    /** "3'te", "6'da", "10'da", "2.500'de". */
    fun sayida(n: Long): String = sayi(n) + "'" + ek(sonSozcuk(n), Ek.BULUNMA)

    /** "3'ten", "6'dan". */
    fun sayidan(n: Long): String = sayi(n) + "'" + ek(sonSozcuk(n), Ek.AYRILMA)

    /** "3'ü", "6'yı", "2'yi", "10'u". */
    fun sayiyi(n: Long): String = sayi(n) + "'" + ek(sonSozcuk(n), Ek.BELIRTME)

    /** "8.432" (Türkçe binlik ayırıcı nokta). */
    fun sayi(n: Long): String {
        val s = abs(n).toString()
        val parcali = s.reversed().chunked(3).joinToString(".").reversed()
        return if (n < 0) "-$parcali" else parcali
    }

    fun sayi(n: Int): String = sayi(n.toLong())

    /** Tek basamak ondalık, virgülle: 2.46 -> "2,5"; tam sayıysa ondalık yazılmaz ("3"). */
    fun ondalik(x: Double): String {
        val onda = (x * 10).roundToLong()
        return if (onda % 10 == 0L) sayi(onda / 10) else "${sayi(onda / 10)},${abs(onda % 10)}"
    }

    /** "45 dakika", "1 saat", "2 saat 15 dakika"; bir dakikadan azsa "1 dakikadan az". */
    fun sure(dakika: Int): String {
        if (dakika < 1) return "1 dakikadan az"
        val s = dakika / 60
        val d = dakika % 60
        return when {
            s == 0 -> "$d dakika"
            d == 0 -> "$s saat"
            else -> "$s saat $d dakika"
        }
    }

    /** Kısa süre: "45 dk", "2 sa 15 dk", "3 sa". */
    fun kisaSure(dakika: Int): String {
        val s = dakika / 60
        val d = dakika % 60
        return when {
            s == 0 -> "$d dk"
            d == 0 -> "$s sa"
            else -> "$s sa $d dk"
        }
    }

    /** "08:30–10:15" (en kısa çizgi). */
    fun aralik(bas: LocalTime, bit: LocalTime): String = "${saat(bas)}–${saat(bit)}"

    /** Cümlenin ilk harfi büyük (Türkçe: "i" -> "İ"). */
    fun buyukBasla(s: String): String =
        if (s.isEmpty()) s else s.substring(0, 1).uppercase(Locale.forLanguageTag("tr")) + s.substring(1)

    private val AYLAR = arrayOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")
    private val GUNLER = arrayOf("Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi", "Pazar")

    /** "12 Mart". */
    fun tarih(t: java.time.LocalDate): String = "${t.dayOfMonth} ${AYLAR[t.monthValue - 1]}"

    /** "Perşembe". */
    fun gunAdi(t: java.time.LocalDate): String = GUNLER[t.dayOfWeek.value - 1]

    /** "a", "a ve b", "a, b ve c". */
    fun liste(ogeler: List<String>): String = when (ogeler.size) {
        0 -> ""
        1 -> ogeler[0]
        else -> ogeler.dropLast(1).joinToString(", ") + " ve " + ogeler.last()
    }
}
