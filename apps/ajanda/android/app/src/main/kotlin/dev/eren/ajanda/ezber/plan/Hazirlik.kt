package dev.eren.ajanda.ezber.plan

/** İletide görülen, metne dönüştürülmeyen simgeler. */
internal enum class Simge { BEGENI, GULME }

/**
 * Hazırlanmış metin (§4.2 adım 1). [duz] [ham] ile aynı uzunluktadır: her karakter yerinde katlanır, böylece
 * [duz] üzerinde bulunan bir aralık [ham]'dan aynen kesilebilir (zaman ifadesi için).
 */
internal class HazirMetin(val ham: String, val duz: String, val simgeler: Set<Simge>)

internal object Hazirlik {
    private val BEGENI = setOf(0x1F44D, 0x1F44C, 0x1F91D, 0x2705, 0x2714, 0x1F64C)
    private val GULME = setOf(0x1F602, 0x1F923, 0x1F61C, 0x1F61D, 0x1F643, 0x1F606, 0x1F92A, 0x1F609)

    fun hazirla(ham: String): HazirMetin {
        val sb = StringBuilder(ham.length)
        val simgeler = mutableSetOf<Simge>()
        var i = 0
        while (i < ham.length) {
            val cp = ham.codePointAt(i)
            val n = Character.charCount(cp)
            if (cp in BEGENI) simgeler += Simge.BEGENI
            if (cp in GULME) simgeler += Simge.GULME
            if (n == 1) sb.append(katla(ham[i])) else repeat(n) { sb.append(' ') }
            i += n
        }
        sondakiTekrarlariSil(sb)
        return HazirMetin(ham, sb.toString(), simgeler)
    }

    /** Türkçe küçük harf (I ve İ ikisi de i'ye), aksan katlama, kesme işaretlerinin birliği. Uzunluk korunur. */
    fun katla(c: Char): Char = when (c) {
        'ç', 'Ç' -> 'c'
        'ğ', 'Ğ' -> 'g'
        'ı', 'I', 'İ', 'î', 'Î' -> 'i'
        'ö', 'Ö' -> 'o'
        'ş', 'Ş' -> 's'
        'ü', 'Ü', 'û', 'Û' -> 'u'
        'â', 'Â' -> 'a'
        '’', '‘', '`', '´', 'ʼ', '′' -> '\''
        '̇', '️', '‍' -> ' '
        else -> if (c.isWhitespace()) ' ' else c.lowercaseChar()
    }

    /** "tamamm", "yarinn", "gorusuruzz": sözcük sonundaki harf tekrarı tek harfe iner (fazlası boşluk olur). */
    private fun sondakiTekrarlariSil(sb: StringBuilder) {
        var i = 0
        while (i < sb.length) {
            if (sb[i] in 'a'..'z') {
                var j = i
                while (j < sb.length && sb[j] in 'a'..'z') j++
                // [i, j) bir sözcük; sondaki tekrar
                var k = j - 1
                while (k > i && sb[k] == sb[k - 1]) k--
                if (k < j - 1 && k - i >= 2) {
                    for (t in k + 1 until j) sb.setCharAt(t, ' ')
                }
                i = j
            } else {
                i++
            }
        }
    }
}
