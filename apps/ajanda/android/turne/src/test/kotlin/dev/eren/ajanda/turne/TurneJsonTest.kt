package dev.eren.ajanda.turne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Sınırsız ya da gevşek ayrıştırmaya karşı: yinelenen anahtar, derinlik, sayı biçimi, ham denetim karakteri, boy. */
class TurneJsonTest {
    @Test
    fun katiDilbilgisi() {
        assertNull("yinelenen anahtar", TurneJson.oku("{\"a\":1,\"a\":1}"))
        assertNull("ham satır sonu metinde", TurneJson.oku("\"a\nb\""))
        assertNull("baştaki sıfır", TurneJson.oku("01"))
        assertNull("sonda virgül", TurneJson.oku("[1,]"))
        assertNull("ASCII olmayan onaltılık kaçış", TurneJson.oku("\"\\u００41\""))
        assertNull("sonda fazlalık", TurneJson.oku("{} {}"))
        assertNull("kesik", TurneJson.oku("{\"a\":"))
        assertNotNull(TurneJson.oku(" {\"a\":[true,false,null,-15,\"\\u00e7\\ud83d\\ude00\"]} "))
        assertNull("kesir ve üs (§1)", TurneJson.oku(" {\"a\":[true,false,null,-1.5e3]} "))
        assertNotNull(TurneJson.oku("[".repeat(TurneJson.AZAMI_DERINLIK) + "]".repeat(TurneJson.AZAMI_DERINLIK)))
        assertNull("derinlik", TurneJson.oku("[".repeat(TurneJson.AZAMI_DERINLIK + 1) + "]".repeat(TurneJson.AZAMI_DERINLIK + 1)))
        assertNull("çok derin (yığın taşmaz)", TurneJson.oku("[".repeat(200_000)))
    }

    @Test
    fun tamSayilar() {
        // Kesir, üs, -0 ve sınır dışı yazımı okuyucu zaten reddeder (§1); okunan sayıda alan aralığı 0..2^53−1.
        fun t(s: String) = (TurneJson.oku(s) as? JSayi)?.tamSayi()
        assertEquals(0L, t("0"))
        assertEquals(Turne.AZAMI_SAYI, t("9007199254740991"))
        assertNull(t("9007199254740992"))
        assertNull(t("1.0"))
        assertNull(t("1e3"))
        assertNull(t("-0"))
        assertNull(t("-1"))
        assertNull(t("9".repeat(5000)))
    }

    /** §1 "JSON metni kuralları" ve başvurudaki `turneJsonDenetle` örnekleri: geçerli mi (true) geçersiz mi (false). */
    @Test
    fun jsonMetniKurallari() {
        val ornekler = listOf(
            "{\"a\":0,\"b\":-1,\"c\":9007199254740991,\"d\":-9007199254740991}" to true,
            " \t\r\n{ \"a\" : [ 1 , 2 ] }\n" to true,
            "{\"a\":\"\\ud83d\\ude00\\u00e7\\n\\/\"}" to true,
            "{\"a\":1.0}" to false,
            "{\"a\":1e0}" to false,
            "{\"a\":1E+0}" to false,
            "{\"a\":-0}" to false,
            "{\"a\":9007199254740992}" to false,
            "{\"a\":-9007199254740992}" to false,
            "{\"a\":00000000000000001}" to false,
            "{\"a\":01}" to false,
            "{\"a\":\"\\ud800\"}" to false,
            "{\"\\udfff\":1}" to false,
            "{\"a\":\"\\ud800x\"}" to false,
            "{\"a\":\"\ud800\"}" to false,
            "{\"a\":1,\"a\":2}" to false,
            "{\"a\":1,\"\\u0061\":1}" to false,
            "{\"a\":{\"a\":1},\"b\":{\"a\":1}}" to true,
            "[".repeat(32) + "]".repeat(32) to true,
            "[".repeat(33) + "]".repeat(33) to false,
            "\uFEFF{}" to false,
            "{\"a\":1} {}" to false,
            "{\"a\":\"\u0001\"}" to false,
            "{\"a\":\"\\x41\"}" to false,
            "{'a':1}" to false,
        )
        for ((m, gecerli) in ornekler) assertEquals(m, gecerli, TurneJson.oku(m) != null)
        assertEquals(25, ornekler.size)
        assertEquals(32, TurneJson.AZAMI_DERINLIK)
    }

    @Test
    fun yaziciKacisVeEssizVekil() {
        val n = TurneJson.nesne("a" to JMetin("\"\\\u0001ç"))
        assertEquals("{\"a\":\"\\\"\\\\\\u0001ç\"}", TurneJson.yaz(n))
        assertEquals(n, TurneJson.oku(TurneJson.yaz(n)))
        assertNull(runCatching { TurneJson.yaz(JMetin("\uD800")) }.getOrNull())
    }

    @Test
    fun base64BoyuCozmedenDenetlenir() {
        assertNull(Kodlama.base64Coz("A".repeat(4 * 1000), 16))
        assertNotNull(Kodlama.base64Coz("AAAAAAAAAAAAAAAAAAAAAA==", 16))
        assertNull(Kodlama.base64Coz("AAAAAAAAAAAAAAAAAAAAAAAA", 16))
    }

    @Test
    fun icerikSinirlari() {
        fun ic(s: String) = Icerik.coz(Kodlama.utf8(s))
        assertNotNull(ic("{\"v\":1,\"tur\":\"ayrilma\",\"sira\":1}"))
        assertNull("BOM", ic("\uFEFF{\"v\":1,\"tur\":\"ayrilma\",\"sira\":1}"))
        assertNull("v 1.0", ic("{\"v\":1.0,\"tur\":\"ayrilma\",\"sira\":1}"))
        assertNull("sira 2^53", ic("{\"v\":1,\"tur\":\"ayrilma\",\"sira\":9007199254740992}"))
        assertNull("yinelenen", ic("{\"v\":1,\"tur\":\"ayrilma\",\"sira\":1,\"sira\":2}"))
        assertNull("gorunum_sil hepsi false", ic("{\"v\":1,\"tur\":\"gorunum_sil\",\"sira\":1,\"hepsi\":false}"))
        assertNull("geçersiz UTF-8", Icerik.coz(byteArrayOf(0x7b, 0xc0.toByte(), 0x80.toByte(), 0x7d)))
        assertNull("vekil kod noktası UTF-8'de", Icerik.coz(byteArrayOf(0x22, 0xed.toByte(), 0xa0.toByte(), 0x80.toByte(), 0x22)))
    }
}
