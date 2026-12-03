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

    /**
     * Vektör dosyası birden çok sürüm taşır (`surumler`); bağlantının sürümü `hello.v`'dir ve sabittir (GOZLEM.md
     * "Sürümler", "Vektörler"). Bu istemci yalnız [GozlemKanali.SURUM]'u konuşur, örnekler ona göre ayrılır:
     * - `baglanti` başka bir sürümse: bu istemcide öyle bir bağlantı olamaz, örnek atlanır;
     * - `baglanti` bu sürümse ya da yoksa ve çerçevenin `v`'si bu sürüm / kabul edilmeyen bir sürüm / sayı değilse:
     *   örnek olduğu gibi sınanır (desteklenmeyen sürüm ve sürümsüz çerçeve ret örnekleri de buradadır);
     * - `baglanti` yoksa ve `v` servisin kabul ettiği başka bir sürümse: bağlantı bu sürüme sabit olduğundan
     *   geçerli ya da geçersiz fark etmez, `protokol_uyumsuz` beklenir (şemadan önce).
     */
    private enum class Secim { AYNEN, BASKA_SURUM, ATLA }

    private val surumler = (v["surumler"] as List<*>).map { it as Long }

    private fun secim(o: Map<String, Any?>): Secim {
        val baglanti = o["baglanti"] as Long?
        if (baglanti != null) return if (baglanti == GozlemKanali.SURUM) Secim.AYNEN else Secim.ATLA
        val cv = (runCatching { KanalJson.oku(o["ham"] as String) }.getOrNull() as? Map<*, *>)?.get("v")
        return if (cv is Long && cv != GozlemKanali.SURUM && cv in surumler) Secim.BASKA_SURUM else Secim.AYNEN
    }

    /** Grubu sürüme göre sınar; her seçimde koşan örnek sayısını döndürür. */
    private fun <T> sina(grup: String, coz: (String) -> Cozum<T>, gecerliMi: (Map<String, Any?>, Cozum<T>) -> Unit): Map<Secim, Int> {
        val sayi = Secim.entries.associateWith { 0 }.toMutableMap()
        for (o in liste(grup)) {
            val ad = o["ad"] as String
            val s = secim(o)
            sayi[s] = sayi[s]!! + 1
            if (s == Secim.ATLA) continue
            val r = coz(o["ham"] as String)
            when {
                s == Secim.BASKA_SURUM -> assertEquals("$ad: sürüm ${GozlemKanali.SURUM} bağlantısında", CozumHatasi.PROTOKOL_UYUMSUZ.kod, (r as? Cozum.Hatali)?.hata?.kod)
                o["gecerli"] == true -> gecerliMi(o, r)
                else -> assertEquals(ad, o["kod"], (r as? Cozum.Hatali)?.hata?.kod)
            }
        }
        println("$grup: $sayi")
        return sayi
    }

    @Test
    fun surumAlanlari() {
        assertTrue(GozlemKanali.SURUM in surumler)
        assertEquals(surumler.max(), v["surum"])
    }

    @Test
    fun asagiVektorleri() {
        val n = sina("asagi", GozlemCozucu::asagi) { o, r ->
            assertTrue("${o["ad"]}: geçerli olmalı ($r)", r is Cozum.Tamam)
            assertEquals(o["ad"] as String, o["tur"], turu((r as Cozum.Tamam).deger))
        }
        // Biçim değişip örnekler sessizce elenmesin: sürüm 1 örneklerinin hepsi koşmalı.
        assertTrue("asagi aynen: $n", n[Secim.AYNEN]!! >= 25)
        assertTrue("asagi başka sürüm: $n", n[Secim.BASKA_SURUM]!! >= 1)
    }

    @Test
    fun yukariVektorleri() {
        val n = sina("yukari", GozlemYukariDenetci::denetle) { o, r -> assertEquals(o["ad"] as String, Cozum.Tamam(o["tur"]), r) }
        assertTrue("yukari aynen: $n", n[Secim.AYNEN]!! >= 28)
        assertTrue("yukari başka sürüm: $n", n[Secim.BASKA_SURUM]!! >= 1)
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

    /**
     * Kayıt kimliği servisin `gozlemKaydiAnahtari`'yla aynı; defterdeki kimlikten kayıt geri kurulur. Bu sürümün
     * kayıt tipleri, bu sürüm bağlantısının geçerli `parca` örneklerinde geçen tiplerdir; başka tipler (sonraki
     * sürümlerin kayıtları) bu istemcide çözülmez (sözleşme: `v:1` `parca`'da `pc_ziyaret` `gecersiz_mesaj`).
     */
    @Test
    fun kayitAnahtari() {
        val tipler = liste("asagi").filter { it["gecerli"] == true && it["tur"] == "parca" && secim(it) == Secim.AYNEN }
            .flatMap { (KanalJson.oku(it["ham"] as String) as Map<String, Any?>)["kayitlar"] as List<Map<String, Any?>> }
            .map { it["tip"] as String }.toSet()
        var aynen = 0
        var baska = 0
        for (o in liste("kayit_anahtari")) {
            val m = o["kayit"] as Map<String, Any?>
            if (m["tip"] !in tipler) {
                baska++
                assertTrue("${m["tip"]}: bu sürümde çözülmemeli", runCatching { GozlemCozucu.kayit(m, siraVar = true) }.isFailure)
                continue
            }
            aynen++
            val k = GozlemCozucu.kayit(m, siraVar = true)
            assertEquals(m["sira"], k.sira)
            assertEquals(o["anahtar"], k.kayit.anahtar())
            assertEquals(k.kayit, GozlemCozucu.anahtardan(k.kayit.anahtar()))
        }
        println("kayit_anahtari: tipler=$tipler aynen=$aynen baska=$baska")
        assertTrue("kayit_anahtari aynen: $aynen", aynen >= 3)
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
