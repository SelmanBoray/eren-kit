package dev.eren.ajanda.turne

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Turne sözleşmesinin sabitleri (`apps/phone/docs/VESTIYER.md`; başvuru şeması `protocol/src/turne.ts`).
 * Bayt sınırları çözülmüş ikili ya da UTF-8, metin sınırları UTF-16 birimidir.
 */
internal object Turne {
    const val SURUM = 1L

    const val ONEK_KART = "eren-turne-kart-v1"
    const val ONEK_ZARF_INFO = "eren-turne-zarf-v1"
    const val ONEK_ZARF_IMZA = "eren-turne-zarf-imza-v1"
    const val ONEK_TANISMA = "eren-turne-tanisma-v1"
    const val ONEK_SAS = "eren-turne-sas-v1"
    const val ONEK_YUVA = "eren-turne-yuva-v1"
    const val QR_TURU = "eren-turne"

    const val BLOK = 1024
    const val ACIK_METIN_AZAMI = 256 * 1024
    const val ETIKET_BAYT = 16
    const val SIFRELI_EN_AZ = BLOK + ETIKET_BAYT
    const val SIFRELI_AZAMI = ACIK_METIN_AZAMI + ETIKET_BAYT

    /** Zarf JSON'unun en çok uzunluğu (UTF-16 birimi). */
    const val ZARF_METIN_AZAMI = 350 * 1024
    const val QR_BAYT = 1200
    const val ETIKET = 40
    const val IMZA_DER_EN_AZ = 8
    const val IMZA_DER_AZAMI = 72
    const val SEMA_ADET = 16
    const val SIL_YUVA_ADET = 64
    const val DIZIN_ADET = 64

    /** 0 ≤ ms, sira ≤ 2^53 − 1. */
    const val AZAMI_SAYI = 9_007_199_254_740_991L

    const val ILERI_MS = 24L * 60 * 60 * 1000
    const val GERI_MS = 30L * 24 * 60 * 60 * 1000
    const val TANISMA_MS = 10L * 60 * 1000
    const val QR_PAYI_MS = 5L * 60 * 1000
    const val QR_ILERI_MS = 15L * 60 * 1000

    /** Tanıtanın kod onayını beklediği süre (§5, telefon adım 3). */
    const val ONAY_BEKLEME_MS = 15L * 60 * 1000
}

/** Katı kodlama yardımcıları (§1). Hiçbiri istisna atmaz: geçersiz girdi `null`/`false`'tur. */
internal object Kodlama {
    private const val ALFABE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DEGER = IntArray(128) { -1 }.also { d -> ALFABE.forEachIndexed { i, c -> d[c.code] = i } }

    fun base64Yaz(b: ByteArray): String {
        val sb = StringBuilder((b.size + 2) / 3 * 4)
        var i = 0
        while (i < b.size) {
            val a = b[i].toInt() and 0xff
            val c1 = if (i + 1 < b.size) b[i + 1].toInt() and 0xff else 0
            val c2 = if (i + 2 < b.size) b[i + 2].toInt() and 0xff else 0
            val n = (a shl 16) or (c1 shl 8) or c2
            sb.append(ALFABE[(n shr 18) and 63]).append(ALFABE[(n shr 12) and 63])
            sb.append(if (i + 1 < b.size) ALFABE[(n shr 6) and 63] else '=')
            sb.append(if (i + 2 < b.size) ALFABE[n and 63] else '=')
            i += 3
        }
        return sb.toString()
    }

    /**
     * Standart, dolgulu, kanonik base64 (RFC 4648 §4): çözülüp yeniden kodlanınca aynı metin. Çözülmüş boy
     * `azamiBayt`'ı aşacaksa çözmeden reddeder (büyük girdide bellek ayrılmaz).
     */
    fun base64Coz(metin: String, azamiBayt: Int = Int.MAX_VALUE): ByteArray? {
        if (metin.length % 4 != 0) return null
        val dolgu = when {
            metin.endsWith("==") -> 2
            metin.endsWith("=") -> 1
            else -> 0
        }
        if (metin.length.toLong() / 4 * 3 - dolgu > azamiBayt) return null
        val govde = metin.length - dolgu
        for (i in 0 until govde) {
            val c = metin[i]
            if (c.code >= 128 || DEGER[c.code] < 0) return null
        }
        val b = ByteArray(metin.length / 4 * 3 - dolgu)
        var k = 0
        var i = 0
        while (i < metin.length) {
            var n = 0
            for (j in 0 until 4) {
                val c = metin[i + j]
                n = (n shl 6) or (if (c == '=') 0 else DEGER[c.code])
            }
            for (kay in intArrayOf(16, 8, 0)) if (k < b.size) b[k++] = (n shr kay).toByte()
            i += 4
        }
        return if (base64Yaz(b) == metin) b else null
    }

    fun hexYaz(b: ByteArray): String {
        val sb = StringBuilder(b.size * 2)
        for (x in b) {
            val v = x.toInt() and 0xff
            sb.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 15])
        }
        return sb.toString()
    }

    /** Küçük harfli, çift uzunluklu onaltılık. */
    fun hexCoz(metin: String): ByteArray? {
        if (metin.length % 2 != 0 || !metin.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return ByteArray(metin.length / 2) { metin.substring(2 * it, 2 * it + 2).toInt(16).toByte() }
    }

    fun hexMi(s: String, boy: Int): Boolean = s.length == boy && s.all { it in '0'..'9' || it in 'a'..'f' }
    fun bagIdMi(s: String): Boolean = hexMi(s, 32)
    fun hex16Mi(s: String): Boolean = hexMi(s, 16)
    fun kodMu(s: String): Boolean = s.length in 1..32 && s.all { it in 'a'..'z' || it == '_' }
    fun yuvaAdiMi(s: String): Boolean =
        s.length in 1..64 && s.all { it in 'a'..'z' || it in '0'..'9' || it == '/' || it == '_' || it == '-' }
    fun semaAdiMi(s: String): Boolean = s.length in 1..32 && s.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }

    /** Metin alanı (§1): UTF-16 birimiyle [en, boy]; denetim karakteri ve eşsiz vekil yok. Normalleştirme yapılmaz. */
    fun metinMi(s: String, en: Int, boy: Int): Boolean {
        if (s.length < en || s.length > boy) return false
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c.code <= 0x1f || c.code in 0x7f..0x9f) return false
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= s.length || !Character.isLowSurrogate(s[i + 1])) return false
                i += 2
                continue
            }
            if (Character.isLowSurrogate(c)) return false
            i++
        }
        return true
    }

    /** Eşsiz vekil yok (UTF-8'e kayıpsız çevrilebilir). */
    fun iyiBicimliMi(s: String): Boolean {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= s.length || !Character.isLowSurrogate(s[i + 1])) return false
                i += 2
                continue
            }
            if (Character.isLowSurrogate(c)) return false
            i++
        }
        return true
    }

    /** UTF-8; eşsiz vekilli metin sessizce '?' olmasın diye reddedilir. */
    fun utf8(s: String): ByteArray {
        require(iyiBicimliMi(s)) { "eşsiz vekil" }
        return s.toByteArray(Charsets.UTF_8)
    }

    /** Katı UTF-8 çözücü: fazla uzun kodlama, vekil kod noktası, 0x10FFFF üstü, kesik dizi reddedilir. */
    fun utf8Coz(b: ByteArray): String? {
        val sb = StringBuilder(b.size)
        var i = 0
        while (i < b.size) {
            val x = b[i].toInt() and 0xff
            val n: Int
            var kod: Int
            when {
                x < 0x80 -> { kod = x; n = 0 }
                x in 0xc2..0xdf -> { kod = x and 0x1f; n = 1 }
                x in 0xe0..0xef -> { kod = x and 0x0f; n = 2 }
                x in 0xf0..0xf4 -> { kod = x and 0x07; n = 3 }
                else -> return null
            }
            for (j in 1..n) {
                if (i + j >= b.size) return null
                val y = b[i + j].toInt() and 0xff
                if (y and 0xc0 != 0x80) return null
                kod = (kod shl 6) or (y and 0x3f)
            }
            if ((n == 2 && kod < 0x800) || (n == 3 && (kod < 0x10000 || kod > 0x10ffff)) || kod in 0xd800..0xdfff) return null
            sb.appendCodePoint(kod)
            i += n + 1
        }
        return sb.toString()
    }

    fun sha256(b: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(b)

    /** HMAC-SHA256. Boş anahtar 32 sıfır bayta eşittir (HMAC tanımı; JCA boş anahtarı kabul etmez). */
    fun hmac(anahtar: ByteArray, ileti: ByteArray): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(if (anahtar.isEmpty()) ByteArray(32) else anahtar, "HmacSHA256"))
        return m.doFinal(ileti)
    }

    /** `bag_id` ve PC parmak izi: `hex(SHA-256(SPKI DER))`'in ilk 32 karakteri. */
    fun bagId(spki: ByteArray): String = hexYaz(sha256(spki)).substring(0, 32)

    /** Sabit zamanlı karşılaştırma. */
    fun esit(a: ByteArray, b: ByteArray): Boolean = MessageDigest.isEqual(a, b)

    /** İmzalı/özetlenen metin: satırlar tek `\n` ile, sonda satır sonu yok (§1). */
    fun satirlar(vararg s: String): String = s.joinToString("\n")
}

/**
 * Karşı cihazın seçtiği bir metni (kart etiketi) ekranda göstermek için. Sözleşme yön denetimi karakterlerini
 * yasaklamaz (imzalı değer olduğu gibi kabul edilir), ama ekranda çevresindeki metni ters çevirip kullanıcıyı
 * yanıltabilirler ("{etiket} bağlanmak istiyor"): gösterimde yön ve görünmez biçim karakterleri atılır ve metin
 * tek satıra indirilir. İmza, karşılaştırma ve saklama her zaman ham değerle yapılır.
 *
 * Kod noktası kod noktası: denetim (Cc), biçim (Cf: yön işaretleri ve yalıtıcıları, sıfır genişlikli karakterler,
 * U+00AD, U+FFF9-FFFB, U+E0000 etiketleri), satır ve paragraf ayırıcı (Zl, Zp: U+2028, U+2029) ve eşsiz vekil
 * atılır. Sonuç boş kalabilir; çağıran o zaman etiketsiz gösterir.
 */
fun gosterimIcin(metin: String): String {
    val sb = StringBuilder(metin.length)
    var i = 0
    while (i < metin.length) {
        val k = metin.codePointAt(i)
        val n = Character.charCount(k)
        val at = when (Character.getType(k).toByte()) {
            Character.CONTROL, Character.FORMAT, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR,
            Character.SURROGATE,
            -> true
            else -> k == 0x180e // Moğolca ünlü ayırıcı: Unicode 6.3'ten beri Cf; eski çalışma zamanlarında Zs.
        }
        if (!at) sb.appendCodePoint(k)
        i += n
    }
    return sb.toString()
}
