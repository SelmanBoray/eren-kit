package dev.eren.ajanda.gozlem

import dev.eren.ajanda.kimlik.P256
import dev.eren.ajanda.kimlik.Vektorler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * `apps/phone/protocol/vektorler/gozlem-mesaj.json` (tek kaynak, kopya yok): Kotlin çözücüsü, yukarı denetçisi,
 * çerçeve üreticisi, imza metni, gerçek P-256 imzası ve kayıt kimliği servisinkiyle aynı sonucu vermeli.
 */
@Suppress("UNCHECKED_CAST")
class PcKanalVektorTest {
    private val v = KanalJson.oku(Vektorler.dosya("gozlem-mesaj.json").readText(Charsets.UTF_8)) as Map<String, Any?>
    private fun liste(ad: String) = v[ad] as List<Map<String, Any?>>

    private fun turu(c: AsagiCerceve) = when (c) {
        is AsagiCerceve.AuthChallenge -> "auth_challenge"
        is AsagiCerceve.Welcome -> "welcome"
        is AsagiCerceve.Parca -> "parca"
        is AsagiCerceve.Tamam -> "tamam"
        is AsagiCerceve.Hata -> "error"
    }

    @Test
    fun asagiVektorleri() {
        assertEquals(1L, v["surum"])
        val l = liste("asagi")
        assertTrue(l.size >= 20)
        for (o in l) {
            val ad = o["ad"] as String
            val r = GozlemCozucu.asagi(o["ham"] as String)
            if (o["gecerli"] == true) {
                assertTrue("$ad: geçerli olmalı ($r)", r is Cozum.Tamam)
                assertEquals(ad, o["tur"], turu((r as Cozum.Tamam).deger))
            } else {
                assertEquals(ad, o["kod"], (r as? Cozum.Hatali)?.hata?.kod)
            }
        }
    }

    @Test
    fun yukariVektorleri() {
        for (o in liste("yukari")) {
            val ad = o["ad"] as String
            val r = GozlemYukariDenetci.denetle(o["ham"] as String)
            if (o["gecerli"] == true) assertEquals(ad, Cozum.Tamam(o["tur"]), r)
            else assertEquals(ad, o["kod"], (r as? Cozum.Hatali)?.hata?.kod)
        }
    }

    /** Telefonun ürettiği çerçeveler geçerli vektörlerle bayt bayt aynı. */
    @Test
    fun ureticiGecerliYukariVektorleriniUretir() {
        val ham = liste("yukari").associate { it["ad"] as String to it["ham"] as String }
        val nonce = "WllYV1ZVVFNSUVBPTk1MS0pJSEdGRURDQkEwMTIzNA=="
        assertEquals(ham["hello geçerli"], YukariCerceve.Hello("aj-1", nonce).yaz())
        assertEquals(ham["auth_response geçerli"], YukariCerceve.AuthResponse("MEUCIQDabc123+/defGHIjklMNOpqrSTUvwxYZ0123==").yaz())
        assertEquals(ham["iste imleçli"], YukariCerceve.Iste("0f1e2d3c4b5a6978", 41).yaz())
        assertEquals(ham["iste baştan (kimlik yok)"], YukariCerceve.Iste(null, 0).yaz())
        assertEquals(ham["iste azami"], YukariCerceve.Iste("a1b2c3d4e5f60718", 0, 100).yaz())
        assertEquals(ham["ayar pc aç başlıksız"], YukariCerceve.Ayar(acik = true, basliklar = false).yaz())
        assertEquals(ham["ayar pc kapat"], YukariCerceve.Ayar(acik = false).yaz())
        assertEquals(ham["sil pc"], YukariCerceve.Sil(yalnizPc = true).yaz())
        assertEquals(ham["sil hepsi"], YukariCerceve.Sil(yalnizPc = false).yaz())
    }

    @Test
    fun imzaMetinleri() {
        val imza = v["imza"] as Map<String, Any?>
        for (o in imza["metinler"] as List<Map<String, Any?>>) {
            val g = o["girdi"] as Map<String, String>
            val rol = GozlemKanali.Rol.entries.first { it.kod == g["rol"] }
            assertEquals(o["metin"], GozlemKanali.imzaMetni(rol, g["device_id"]!!, g["client_nonce"]!!, g["server_nonce"]!!))
        }
    }

    /** Gerçek imza doğrulanır; metin, rol ya da kanal değişince tutmaz (ajanda imzası burada geçmez). */
    @Test
    fun gercekP256Imzasi() {
        val o = (v["imza"] as Map<String, Any?>)["ornek"] as Map<String, String>
        val anahtar = Base64.getDecoder().decode(o["acik_anahtar"])
        val imza = Base64.getDecoder().decode(o["imza"])
        val metin = o["metin"]!!
        assertTrue(P256.dogrula(anahtar, metin.toByteArray(Charsets.UTF_8), imza))
        assertFalse(P256.dogrula(anahtar, metin.replace("\ntelefon\n", "\npc\n").toByteArray(Charsets.UTF_8), imza))
        assertFalse(P256.dogrula(anahtar, metin.replace("eren-gozlem-auth-v1", "eren-ajanda-auth-v1").replace("kanal:gozlem", "kanal:ajanda").toByteArray(Charsets.UTF_8), imza))
    }

    /** Kayıt kimliği servisin `gozlemKaydiAnahtari`'yla aynı; defterdeki kimlikten kayıt geri kurulur. */
    @Test
    fun kayitAnahtari() {
        for (o in liste("kayit_anahtari")) {
            val k = GozlemCozucu.kayit(o["kayit"] as Map<String, Any?>, siraVar = true)
            assertEquals((o["kayit"] as Map<String, Any?>)["sira"], k.sira)
            assertEquals(o["anahtar"], k.kayit.anahtar())
            assertEquals(k.kayit, GozlemCozucu.anahtardan(k.kayit.anahtar()))
        }
    }

    /** Her kayıt türü kimliğinden aynen geri kurulur; bilinmeyen tür kodu ham kalır, "diğer" okunur. */
    @Test
    fun herKayitTuruGidipGelir() {
        val ham = liste("asagi").associate { it["ad"] as String to it["ham"] as String }
        val p = (GozlemCozucu.asagi(ham["parca her kayıt türü"]!!) as Cozum.Tamam).deger as AsagiCerceve.Parca
        assertEquals(listOf("pc_dilim", "pc_dilim", "pc_hal", "commit", "sayac", "oturum", "kaynak_hali"), p.kayitlar.map { it.kayit.tip })
        for (s in p.kayitlar) assertEquals(s.kayit, GozlemCozucu.anahtardan(s.kayit.anahtar()))
        val y = (GozlemCozucu.asagi(ham["parca bilinmeyen tür kodu (telefon diğer okur)"]!!) as Cozum.Tamam).deger as AsagiCerceve.Parca
        val d = y.kayitlar.single().kayit as PcDilimi
        assertEquals("yeni_tur", d.tur)
        assertEquals(UygulamaTuru.DIGER, d.uygulamaTuru)
    }

    /** `JSON.stringify` kaçışı: kısa kaçışlar, denetim karakterleri, tek vekil küçük harf `\u`; gerisi ham. */
    @Test
    fun jsonYazimiStringifyIleAyni() {
        assertEquals("\"a\\\"b\\\\c\\n\\t\\u0001\\u001f 😀\\ud800/\"", KanalJson.yaz("a\"b\\c\n\t\u0001\u001f 😀\uD800/"))
        assertEquals(listOf(1L, 1L, 1.5, 9_007_199_254_740_991L), KanalJson.oku("[1,1.0,1.5,9007199254740991]"))
        assertTrue(KanalJson.oku("9007199254740992") is Double)
        for (bozuk in listOf("01", "1.", "-", "[1,]", "{\"a\":1,}", "\"a\u0001\"", "{a:1}", "NaN", "[1] x")) {
            assertTrue(bozuk, runCatching { KanalJson.oku(bozuk) }.isFailure)
        }
    }
}
