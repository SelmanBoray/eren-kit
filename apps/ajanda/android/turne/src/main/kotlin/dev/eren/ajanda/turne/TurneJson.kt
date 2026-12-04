package dev.eren.ajanda.turne

/**
 * Turne'nin JSON değeri. Sayı yazıldığı gibi ([JSayi.yazim]) tutulur: alanın tam sayı olup olmadığı ve sınırı alan
 * okunurken denetlenir; büyük bir sayı hiçbir zaman BigInteger ya da Double'a çevrilmez.
 */
sealed class JDeger

class JNesne(val alanlar: LinkedHashMap<String, JDeger>) : JDeger() {
    operator fun get(ad: String): JDeger? = alanlar[ad]
    override fun equals(other: Any?) = other is JNesne && other.alanlar == alanlar
    override fun hashCode() = alanlar.hashCode()
    override fun toString() = "JNesne(${alanlar.size} alan)"
}

class JDizi(val ogeler: List<JDeger>) : JDeger() {
    override fun equals(other: Any?) = other is JDizi && other.ogeler == ogeler
    override fun hashCode() = ogeler.hashCode()
    override fun toString() = "JDizi(${ogeler.size})"
}

class JMetin(val deger: String) : JDeger() {
    override fun equals(other: Any?) = other is JMetin && other.deger == deger
    override fun hashCode() = deger.hashCode()
    override fun toString() = "JMetin(${deger.length})"
}

/** Sayı, yazıldığı biçimde (§1 kural 2: `-?(0|[1-9][0-9]*)`, |x| ≤ 2^53−1; okuyucu denetler). */
class JSayi(val yazim: String) : JDeger() {
    /** Sözleşmenin tam sayısı (§1): kesir ve üs yok, işaret yok, baştaki sıfır yok, 0..2^53−1. Değilse `null`. */
    fun tamSayi(): Long? {
        if (yazim.isEmpty() || yazim.length > 16 || !yazim.all { it in '0'..'9' }) return null
        if (yazim.length > 1 && yazim[0] == '0') return null
        val v = yazim.toLong()
        return if (v <= Turne.AZAMI_SAYI) v else null
    }

    override fun equals(other: Any?) = other is JSayi && other.yazim == yazim
    override fun hashCode() = yazim.hashCode()
    override fun toString() = "JSayi"
}

class JMantik(val deger: Boolean) : JDeger() {
    override fun equals(other: Any?) = other is JMantik && other.deger == deger
    override fun hashCode() = deger.hashCode()
    override fun toString() = "JMantik($deger)"
}

object JBos : JDeger() {
    override fun toString() = "JBos"
}

/**
 * Katı JSON okuyucu/yazıcı (RFC 8259) ve §1'in "JSON metni kuralları"nın ham metin denetimi: Turne'nin her JSON metni
 * (QR, zarf, içerik `J`) yalnız bundan geçerek okunur; uymayan metin bütünüyle geçersizdir (`null`), bilinmeyen alanlar
 * ve hoşgörülü gövdeler dahil. Kurallar:
 * 1. RFC 8259 dilbilgisi, tek değer; belirteçler arasında yalnız ` `, `	`, `
`, `` boşluğu.
 * 2. Her sayı `-?(0|[1-9][0-9]*)`: kesir, üs ve `-0` yok; mutlak değer ≤ 2^53−1 ([Turne.AZAMI_SAYI]).
 * 3. Her metin (anahtarlar dahil) kaçışlar çözüldükten sonra iyi biçimli UTF-16: eşsiz vekil yok.
 * 4. En çok [AZAMI_DERINLIK] iç içe kap (en dıştaki 1).
 * 5. Bir nesnede aynı adlı iki üye yok; adlar kaçışlar çözüldükten sonra karşılaştırılır.
 * Hata kodu belge türüne göredir (zarf `yapi_bozuk`, içerik `icerik_gecersiz`, QR `qr_tanimsiz`): çağıranın işi.
 * Girdi boyu çağıranın sınırıdır; okuyucu doğrusal zamanda çalışır.
 */
object TurneJson {
    const val AZAMI_DERINLIK = 32

    /** Geçersizse `null`. */
    fun oku(metin: String): JDeger? = try {
        val o = Okuyucu(metin)
        val d = o.deger(0)
        o.bosluk()
        if (o.i == metin.length) d else null
    } catch (_: Gecersiz) {
        null
    } catch (_: IndexOutOfBoundsException) {
        null
    }

    fun yaz(d: JDeger): String = StringBuilder().also { yaz(d, it) }.toString()

    private fun yaz(d: JDeger, sb: StringBuilder) {
        when (d) {
            is JNesne -> {
                sb.append('{')
                var ilk = true
                for ((k, v) in d.alanlar) {
                    if (!ilk) sb.append(',')
                    ilk = false
                    metinYaz(k, sb)
                    sb.append(':')
                    yaz(v, sb)
                }
                sb.append('}')
            }
            is JDizi -> {
                sb.append('[')
                d.ogeler.forEachIndexed { i, v ->
                    if (i > 0) sb.append(',')
                    yaz(v, sb)
                }
                sb.append(']')
            }
            is JMetin -> metinYaz(d.deger, sb)
            is JSayi -> sb.append(d.yazim)
            is JMantik -> sb.append(d.deger)
            JBos -> sb.append("null")
        }
    }

    private fun metinYaz(s: String, sb: StringBuilder) {
        require(Kodlama.iyiBicimliMi(s)) { "eşsiz vekil yazılamaz" }
        sb.append('"')
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c.code < 0x20 -> sb.append("\\u").append(String.format("%04x", c.code))
                else -> sb.append(c)
            }
        }
        sb.append('"')
    }

    // Kurucu yardımcıları (gönderen tarafı).
    fun nesne(vararg alanlar: Pair<String, JDeger>): JNesne = JNesne(linkedMapOf(*alanlar))
    fun metin(s: String) = JMetin(s)
    fun sayi(n: Long): JSayi {
        require(n in 0..Turne.AZAMI_SAYI) { "sayı sınır dışı" }
        return JSayi(n.toString())
    }

    private class Gecersiz : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    private class Okuyucu(val s: String) {
        var i = 0

        fun bosluk() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        /** `derinlik`: bu değeri içeren kap sayısı; en çok [AZAMI_DERINLIK] kap iç içe açılır. */
        fun deger(derinlik: Int): JDeger {
            bosluk()
            if (i >= s.length) throw Gecersiz()
            val c = s[i]
            if ((c == '{' || c == '[') && derinlik >= AZAMI_DERINLIK) throw Gecersiz()
            return when (c) {
                '{' -> nesne(derinlik + 1)
                '[' -> dizi(derinlik + 1)
                '"' -> JMetin(metin())
                't' -> sabit("true", JMantik(true))
                'f' -> sabit("false", JMantik(false))
                'n' -> sabit("null", JBos)
                else -> if (c == '-' || c in '0'..'9') sayi() else throw Gecersiz()
            }
        }

        private fun sabit(ad: String, d: JDeger): JDeger {
            if (!s.startsWith(ad, i)) throw Gecersiz()
            i += ad.length
            return d
        }

        private fun nesne(derinlik: Int): JNesne {
            val m = LinkedHashMap<String, JDeger>()
            i++
            bosluk()
            if (s[i] == '}') return JNesne(m).also { i++ }
            while (true) {
                bosluk()
                if (s[i] != '"') throw Gecersiz()
                val k = metin()
                bosluk()
                if (s[i] != ':') throw Gecersiz()
                i++
                val v = deger(derinlik)
                if (m.put(k, v) != null) throw Gecersiz()
                bosluk()
                when (s[i++]) {
                    ',' -> continue
                    '}' -> return JNesne(m)
                    else -> throw Gecersiz()
                }
            }
        }

        private fun dizi(derinlik: Int): JDizi {
            val l = ArrayList<JDeger>()
            i++
            bosluk()
            if (s[i] == ']') return JDizi(l).also { i++ }
            while (true) {
                l.add(deger(derinlik))
                bosluk()
                when (s[i++]) {
                    ',' -> continue
                    ']' -> return JDizi(l)
                    else -> throw Gecersiz()
                }
            }
        }

        private fun metin(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                val c = s[i++]
                when {
                    // Eşsiz vekil (kaçışla ya da çiğ): okunan her değer [yaz] ile yeniden yazılabilsin ve UTF-8'e
                    // kayıpsız çevrilsin; yoksa geçerli sayılmış bir içerik kalıcı yazılırken istisna atar.
                    c == '"' -> return sb.toString().also { if (!Kodlama.iyiBicimliMi(it)) throw Gecersiz() }
                    c == '\\' -> when (s[i++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            var k = 0
                            for (j in 0 until 4) {
                                // Character.digit başka yazıların rakamlarını da kabul eder; yalnız ASCII.
                                val h = when (val x = s[i + j]) {
                                    in '0'..'9' -> x - '0'
                                    in 'a'..'f' -> x - 'a' + 10
                                    in 'A'..'F' -> x - 'A' + 10
                                    else -> -1
                                }
                                if (h < 0) throw Gecersiz()
                                k = k * 16 + h
                            }
                            i += 4
                            sb.append(k.toChar())
                        }
                        else -> throw Gecersiz()
                    }
                    c.code < 0x20 -> throw Gecersiz()
                    else -> sb.append(c)
                }
            }
        }

        /** §1 kural 2: `-?(0|[1-9][0-9]*)`, |x| ≤ 2^53−1; kesir, üs ve `-0` geçersiz (değeri tam sayı olsa da). */
        private fun sayi(): JSayi {
            val bas = i
            val eksi = s[i] == '-'
            if (eksi) i++
            val rakamBas = i
            if (i < s.length && s[i] == '0') {
                i++
            } else {
                if (i >= s.length || s[i] !in '1'..'9') throw Gecersiz()
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (i < s.length && (s[i] == '.' || s[i] == 'e' || s[i] == 'E')) throw Gecersiz()
            val rakamlar = i - rakamBas
            if (rakamlar > 16) throw Gecersiz()
            val mutlak = s.substring(rakamBas, i).toLong()
            if (mutlak > Turne.AZAMI_SAYI || (eksi && mutlak == 0L)) throw Gecersiz()
            return JSayi(s.substring(bas, i))
        }
    }
}
