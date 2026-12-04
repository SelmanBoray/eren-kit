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
     * "Sürümler", "Vektörler"). Bu istemci [GozlemKanali.SURUMLER]'in hepsini konuşur, örnekler ona göre ayrılır:
     * - `baglanti` verilmişse ve istemci o sürümü konuşuyorsa: çözücü o sürüme sabitlenmiş bağlantıdaymış gibi çözer;
     *   konuşmuyorsa örnek atlanır (bugün hiçbiri: [ATLA] sayısı sıfır olmalı);
     * - `baglanti` yoksa: ilk çerçeve gibi (1 ya da 2) çözülür.
     */
    private enum class Secim { SABIT, ILK, ATLA }

    private val surumler = (v["surumler"] as List<*>).map { it as Long }

    private fun secim(o: Map<String, Any?>): Secim {
        val baglanti = o["baglanti"] as Long? ?: return Secim.ILK
        return if (baglanti in GozlemKanali.SURUMLER) Secim.SABIT else Secim.ATLA
    }

    /** Grubu sürüme göre sınar; her seçimde koşan örnek sayısını ve `v2 ` adlı örnek sayısını döndürür. */
    private fun <T> sina(grup: String, coz: (String, Long?) -> Cozum<T>, gecerliMi: (Map<String, Any?>, Cozum<T>) -> Unit): Map<Any, Int> {
        val sayi = HashMap<Any, Int>()
        for (o in liste(grup)) {
            val ad = o["ad"] as String
            val s = secim(o)
            sayi[s] = (sayi[s] ?: 0) + 1
            if (ad.startsWith("v2 ")) sayi["v2"] = (sayi["v2"] ?: 0) + 1
            if (s == Secim.ATLA) continue
            val r = coz(o["ham"] as String, o["baglanti"] as Long?)
            if (o["gecerli"] == true) gecerliMi(o, r) else assertEquals(ad, o["kod"], (r as? Cozum.Hatali)?.hata?.kod)
        }
        println("$grup: $sayi")
        return sayi
    }

    @Test
    fun surumAlanlari() {
        assertEquals(surumler, GozlemKanali.SURUMLER)
        assertEquals(GozlemKanali.SURUM, v["surum"])
        assertEquals(surumler.max(), v["surum"])
    }

    @Test
    fun asagiVektorleri() {
        val n = sina("asagi", GozlemCozucu::asagi) { o, r ->
            assertTrue("${o["ad"]}: geçerli olmalı ($r)", r is Cozum.Tamam)
            assertEquals(o["ad"] as String, o["tur"], turu((r as Cozum.Tamam).deger))
        }
        // Biçim değişip örnekler sessizce elenmesin: hiçbiri atlanmaz; sürüm 1 ve sürüm 2 örneklerinin hepsi koşar.
        assertEquals("asagi atlanan: $n", null, n[Secim.ATLA])
        assertTrue("asagi ilk: $n", n[Secim.ILK]!! >= 50)
        assertTrue("asagi sabit: $n", n[Secim.SABIT]!! >= 2)
        assertTrue("asagi v2: $n", n["v2"]!! >= 25)
    }

    @Test
    fun yukariVektorleri() {
        val n = sina("yukari", GozlemYukariDenetci::denetle) { o, r -> assertEquals(o["ad"] as String, Cozum.Tamam(o["tur"]), r) }
        assertEquals("yukari atlanan: $n", null, n[Secim.ATLA])
        assertTrue("yukari ilk: $n", n[Secim.ILK]!! >= 30)
        assertTrue("yukari sabit: $n", n[Secim.SABIT]!! >= 2)
        assertTrue("yukari v2: $n", n["v2"]!! >= 5)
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
        // Sürüm 2 bağlantısı.
        assertEquals(ham["v2 hello"], YukariCerceve.Hello("aj-1", "MDEyMzQ1Njc4OWFiY2RlZmdoaWprbG1ub3BxcnN0dXY=").yaz(2))
        assertEquals(ham["v2 ayar siteler aç"], YukariCerceve.Ayar(acik = true, siteler = true).yaz(2))
        assertEquals(ham["v2 ayar siteler kapat, başlıklar korunur"], YukariCerceve.Ayar(acik = true, siteler = false).yaz(2))
        assertEquals(ham["v2 iste"], YukariCerceve.Iste("0f1e2d3c4b5a6978", 51).yaz(2))
        // Sürüm 1 bağlantısında `siteler` yazılamaz; bilinmeyen sürüm de.
        assertTrue(runCatching { YukariCerceve.Ayar(acik = true, siteler = true).yaz(1) }.isFailure)
        assertTrue(runCatching { YukariCerceve.Iste(null, 0).yaz(3) }.isFailure)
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
        val tipler = liste("asagi").filter { it["gecerli"] == true && it["tur"] == "parca" && secim(it) != Secim.ATLA }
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
        assertTrue("kayit_anahtari aynen: $aynen", aynen >= 5)
        assertTrue("pc_ziyaret" in tipler && "pc_arama" in tipler)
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

        val z = (GozlemCozucu.asagi(ham["v2 parca ziyaret ve arama"]!!) as Cozum.Tamam).deger as AsagiCerceve.Parca
        assertEquals(listOf("pc_dilim", "pc_ziyaret", "pc_arama"), z.kayitlar.map { it.kayit.tip })
        for (s in z.kayitlar) assertEquals(s.kayit, GozlemCozucu.anahtardan(s.kayit.anahtar()))
        assertEquals(PcZiyareti(1790000000000, 1790000900000, "ornek.com", 4), z.kayitlar[1].kayit)
        assertEquals(AramaMotoru.GOOGLE, (z.kayitlar[2].kayit as PcAramasi).motorTuru)
        val m = (GozlemCozucu.asagi(ham["v2 parca bilinmeyen motor kodu (telefon diğer okur)"]!!) as Cozum.Tamam).deger as AsagiCerceve.Parca
        assertEquals(AramaMotoru.DIGER, (m.kayitlar.single().kayit as PcAramasi).motorTuru)
        // Aynı çerçeve sürüm 1'e sabit bağlantıda: önce sürüm reddi.
        assertEquals(Cozum.Hatali(CozumHatasi.PROTOKOL_UYUMSUZ), GozlemCozucu.asagi(ham["v2 parca ziyaret ve arama"]!!, 1))
        // Sorgu metni kaydın yazımında görünmez (günlüğe kaza ile düşmesin).
        assertFalse("{sorgu}" in z.kayitlar[2].kayit.toString())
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
