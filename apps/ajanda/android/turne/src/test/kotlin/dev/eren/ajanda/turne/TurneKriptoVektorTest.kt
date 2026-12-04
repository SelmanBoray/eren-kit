package dev.eren.ajanda.turne

import dev.eren.ajanda.turne.TurneVektor.b64
import dev.eren.ajanda.turne.TurneVektor.hex
import dev.eren.ajanda.turne.TurneVektor.jdeger
import dev.eren.ajanda.turne.TurneVektor.liste
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

/** `turne-kripto.json` (vestiyer imza metinleri hariç: o taşıma dilimidir) ve CFRG HPKE kaydı. */
@Suppress("UNCHECKED_CAST")
class TurneKriptoVektorTest {
    private val v = TurneVektor.dosya("turne-kripto.json")
    private fun hx(b: ByteArray) = Kodlama.hexYaz(b)

    @Test
    fun base64() {
        val l = liste(v, "base64")
        for (o in l) {
            val c = Kodlama.base64Coz(o["metin"] as String)
            if (o["gecerli"] == true) {
                assertEquals(o["metin"] as String, o["hex"], hx(c!!))
                assertEquals(o["metin"], Kodlama.base64Yaz(c))
            } else {
                assertNull("${o["metin"]} reddedilmeli", c)
            }
        }
        assertEquals(11, l.size)
    }

    @Test
    fun noktalar() {
        val l = liste(v, "noktalar")
        for (o in l) assertEquals(o["ad"] as String, o["gecerli"], TurneP256.noktaGecerliMi(b64(o["nokta"])))
        assertEquals(4, l.size)
        assertTrue("hem geçerli hem geçersiz nokta", l.any { it["gecerli"] == true } && l.any { it["gecerli"] == false })
    }

    @Test
    fun bagIdVePc() {
        val l = liste(v, "bag_id")
        for (o in l) assertEquals(o["bag_id"], Kodlama.bagId(b64(o["imza_acik"])))
        assertEquals(5, l.size)
        val pc = v["pc"] as Map<String, Any?>
        assertEquals(pc["parmak_izi"], Kodlama.bagId(b64(pc["pc_spki"])))
    }

    @Test
    fun imzalar() {
        val l = liste(v, "imzalar")
        for (o in l) {
            val imza = Kodlama.base64Coz(o["imza"] as String)
            val sonuc = imza != null && Ecdsa.dogrula(b64(o["imza_acik"]), Kodlama.utf8(o["metin"] as String), imza)
            assertEquals(o["ad"] as String, o["gecerli"], sonuc)
            // Kodlama tuzakları (yuksek_s'siz geçersizler) DER çözücüsünde, imza denetiminden önce düşmeli.
            if (o["gecerli"] == false && !o.containsKey("yuksek_s") && imza != null) {
                assertNull("${o["ad"]}: kesin DER çözücüsü reddetmeli", Ecdsa.derCoz(imza))
            }
            if (o["gecerli"] == true) {
                val (_, s) = Ecdsa.derCoz(imza!!)!!
                assertEquals(o["ad"] as String, o["yuksek_s"], s > TurneP256.N.shiftRight(1))
            }
        }
        assertEquals(13, l.size)
    }

    @Test
    fun testKimlikleriVeKartKurma() {
        for (o in liste(v, "test_kimlikleri")) {
            val k = TurneVektor.Kimlik(o)
            assertEquals(k.ad, k.bagId, Kodlama.bagId(k.imza.imzaAcik()))
            // Özel ve açık anahtar çiftleri tutarlı: imza doğrulanıyor, ECDH iki yönden aynı.
            assertTrue(Ecdsa.dogrula(k.imza.imzaAcik(), byteArrayOf(1, 2, 3), k.imza.imzala(byteArrayOf(1, 2, 3))))
            val (eOzel, eAcik) = TurneP256.yeniCift()
            assertArrayEquals(TurneP256.ecdh(eOzel, k.kutu.kutuAcik()), k.kutu.anlas(eAcik))
            // Aynı alanlarla kendi kurduğumuz kart: imza dışında bayt bayt aynı, imzası geçerli.
            val vk = o["kart"] as Map<String, Any?>
            val kurulan = Kart.kur(k.imza, k.kutu.kutuAcik(), Platform.koddan(vk["platform"] as String)!!, vk["olusma_ms"] as Long, vk["etiket"] as String?)
            val duz = TurneVektor.duz(kurulan.json()) as Map<String, Any?>
            assertEquals(k.ad, vk - "imza", duz - "imza")
            assertNotNull(Kart.coz(kurulan.metin()))
            assertEquals(vk, TurneVektor.duz(k.kart.json()))
        }
    }

    @Test
    fun kartlar() {
        val l = liste(v, "kartlar")
        for (o in l) assertEquals(o["ad"] as String, o["gecerli"], Kart.coz(jdeger(o["kart"])) != null)
        assertEquals(25, l.size)
    }

    private fun hpkeKarsilastir(ad: String, o: Map<String, Any?>, ara: HpkeAra) {
        val beklenen = listOf(
            "dh" to ara.dh, "kem_context" to ara.kemContext, "eae_prk" to ara.eaePrk, "shared_secret" to ara.sharedSecret,
            "psk_id_hash" to ara.pskIdHash, "info_hash" to ara.infoHash, "key_schedule_context" to ara.keyScheduleContext,
            "secret" to ara.secret, "key" to ara.key, "base_nonce" to ara.baseNonce, "exporter_secret" to ara.exporterSecret,
        )
        for ((alan, deger) in beklenen) if (o.containsKey(alan)) assertEquals("$ad: $alan", o[alan], hx(deger))
    }

    @Test
    fun hpkeKapatmaVeAcma() {
        val l = liste(v, "hpke")
        for (o in l) {
            val ad = o["ad"] as String
            assertEquals(0L, o["mode"]); assertEquals(16L, o["kem_id"]); assertEquals(1L, o["kdf_id"]); assertEquals(2L, o["aead_id"])
            val k = Hpke.kapat(hex(o["pkRm"]), hex(o["info"]), hex(o["aad"]), hex(o["pt"]), TurneVektor.geciciVektorden(hex(o["skEm"]), hex(o["pkEm"])))
            assertEquals("$ad: enc", o["enc"], hx(k.enc))
            assertEquals("$ad: ct", o["ct"], hx(k.ct))
            assertEquals(65, k.enc.size)
            assertEquals(32, k.ara.dh.size)
            hpkeKarsilastir(ad, o, k.ara)
            val kutu = JcaKutuAnahtari(TurneP256.ozelAnahtar(hex(o["skRm"])), hex(o["pkRm"]))
            val (pt, ara) = Hpke.ac(kutu, hex(o["enc"]), hex(o["info"]), hex(o["aad"]), hex(o["ct"]))!!
            assertEquals(ad, o["pt"], hx(pt))
            hpkeKarsilastir("$ad (açma)", o, ara)
        }
        assertEquals(4, l.size)
        assertTrue("0x00 tuzakları", l.any { (it["enc"] as String).startsWith("0400") } && l.any { (it["dh"] as String).startsWith("00") })
    }

    /**
     * `hpke_acilmaz` (§12): her örnek `hpke`'deki `kaynak` örneğinden yalnız `degisen` alanlarıyla ayrılır ve `pkRm`
     * `skRm`'nin açığıdır (kem_context'e girer, verilen açıkla kurulur). Önce kaynak açılır, sonra örnek açılmaz:
     * açılmaması o değişikliktendir, yanlış kurulmuş bir Decap'ten değil.
     */
    @Test
    fun hpkeAcilmaz() {
        val alanlar = listOf("skRm", "pkRm", "enc", "info", "aad", "ct")
        val l = liste(v, "hpke_acilmaz")
        var gecen = 0
        for (o in l) {
            val ad = o["ad"] as String
            val kaynak = liste(v, "hpke").single { it["ad"] == o["kaynak"] }
            val degisen = o["degisen"] as List<String>
            assertTrue(ad, degisen.isNotEmpty())
            for (a in alanlar) assertEquals("$ad: $a değişti mi", a in degisen, o[a] != kaynak[a])
            assertEquals("$ad: pkRm skRm'nin açığı", o["pkRm"], hx(acikNokta(hex(o["skRm"]))))
            val kk = JcaKutuAnahtari(TurneP256.ozelAnahtar(hex(kaynak["skRm"])), hex(kaynak["pkRm"]))
            assertNotNull("$ad: kaynak açılır", Hpke.ac(kk, hex(kaynak["enc"]), hex(kaynak["info"]), hex(kaynak["aad"]), hex(kaynak["ct"])))
            val kutu = TurneVektor.SayanKutu(JcaKutuAnahtari(TurneP256.ozelAnahtar(hex(o["skRm"])), hex(o["pkRm"])))
            assertNull(ad, Hpke.ac(kutu, hex(o["enc"]), hex(o["info"]), hex(o["aad"]), hex(o["ct"])))
            // Eğri dışı nokta özel anahtara hiç ulaşmaz; öteki örneklerde anlaşma yapılır ve düşüş sonradandır.
            assertEquals(ad, if (TurneP256.noktaGecerliMi(hex(o["enc"]))) 1 else 0, kutu.cagri)
            gecen++
        }
        assertEquals(5, l.size)
        assertEquals(5, gecen)
    }

    /** sk·G (P-256, afin, çift-ve-topla): yalnız sınamada, vektördeki açığın özelden geldiğini görmek için. */
    private fun acikNokta(sk: ByteArray): ByteArray {
        val p = TurneP256.P
        val a = p - BigInteger.valueOf(3)
        fun topla(x: Pair<BigInteger, BigInteger>?, y: Pair<BigInteger, BigInteger>?): Pair<BigInteger, BigInteger>? {
            if (x == null) return y
            if (y == null) return x
            if (x.first == y.first && (x.second + y.second).mod(p).signum() == 0) return null
            val m = if (x == y) {
                (BigInteger.valueOf(3) * x.first * x.first + a) * (BigInteger.valueOf(2) * x.second).modInverse(p)
            } else {
                (y.second - x.second) * (y.first - x.first).modInverse(p)
            }.mod(p)
            val x3 = (m * m - x.first - y.first).mod(p)
            return x3 to (m * (x.first - x3) - x.second).mod(p)
        }
        var r: Pair<BigInteger, BigInteger>? = null
        var g: Pair<BigInteger, BigInteger>? = BigInteger("6b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296", 16) to
            BigInteger("4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5", 16)
        val k = BigInteger(1, sk)
        for (i in 0 until k.bitLength()) {
            if (k.testBit(i)) r = topla(r, g)
            g = topla(g, g)
        }
        fun b32(v: BigInteger) = v.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it }
        return byteArrayOf(0x04) + b32(r!!.first) + b32(r.second)
    }

    /** RFC 9180 §7.1.3 DeriveKeyPair (P-256): yalnız skaler (açık nokta için skaler çarpım gerekir; çift tutarlılığı Encap'te). */
    private fun anahtarTuret(ikm: ByteArray): ByteArray {
        val prk = Hpke.etiketliCikar(Hpke.KEM_SUITE, ByteArray(0), "dkp_prk", ikm)
        for (sayac in 0 until 256) {
            val aday = Hpke.etiketliGenislet(Hpke.KEM_SUITE, prk, "candidate", byteArrayOf(sayac.toByte()), 32)
            val sk = BigInteger(1, aday)
            if (sk.signum() != 0 && sk < TurneP256.N) return aday
        }
        error("DeriveKeyPairError")
    }

    @Test
    fun cfrg() {
        val c = TurneVektor.dosya("kaynak/cfrg-hpke-p256-sha256-aes256gcm.json")["vektor"] as Map<String, Any?>
        assertEquals(listOf(0L, 16L, 1L, 2L), listOf(c["mode"], c["kem_id"], c["kdf_id"], c["aead_id"]))
        assertEquals(c["skRm"], hx(anahtarTuret(hex(c["ikmR"]))))
        assertEquals(c["skEm"], hx(anahtarTuret(hex(c["ikmE"]))))
        val sifreler = c["encryptions"] as List<Map<String, Any?>>
        val ilk = sifreler[0]
        val k = Hpke.kapat(hex(c["pkRm"]), hex(c["info"]), hex(ilk["aad"]), hex(ilk["pt"]), TurneVektor.geciciVektorden(hex(c["skEm"]), hex(c["pkEm"])))
        assertEquals(c["enc"], hx(k.enc))
        hpkeKarsilastir("cfrg", c, k.ara)
        val kutu = JcaKutuAnahtari(TurneP256.ozelAnahtar(hex(c["skRm"])), hex(c["pkRm"]))
        sifreler.forEachIndexed { seq, e ->
            assertEquals("nonce $seq", e["nonce"], hx(Hpke.nonce(k.ara.baseNonce, seq.toLong())))
            assertEquals("ct $seq", e["ct"], hx(Hpke.aesKapat(k.ara.key, Hpke.nonce(k.ara.baseNonce, seq.toLong()), hex(e["aad"]), hex(e["pt"]))))
            val (pt, _) = Hpke.ac(kutu, hex(c["enc"]), hex(c["info"]), hex(e["aad"]), hex(e["ct"]), seq.toLong())!!
            assertEquals("pt $seq", e["pt"], hx(pt))
        }
        assertEquals(3, sifreler.size)
    }

    @Test
    fun cerceve() {
        val l = liste(v, "cerceve")
        for (o in l) {
            val p = hex(o["p"])
            val j = Cerceve.coz(p)
            if (o["gecerli"] == true) {
                assertEquals(o["ad"] as String, o["j"], hx(j!!))
                assertArrayEquals(o["ad"] as String, p, Cerceve.kur(j))
            } else {
                assertNull(o["ad"] as String, j)
            }
        }
        assertEquals(9, l.size)
        assertNull("256 KiB'ı aşan J", Cerceve.kur(ByteArray(Turne.ACIK_METIN_AZAMI - 3)))
        assertEquals(Turne.ACIK_METIN_AZAMI, Cerceve.kur(ByteArray(Turne.ACIK_METIN_AZAMI - 4))!!.size)
    }

    @Test
    fun kanitGuvenlikKoduYuva() {
        for (o in liste(v, "kanit")) {
            val args = listOf(o["tid"], o["tanitan_bag_id"], o["katilan_bag_id"]).map { it as String }
            assertEquals(o["ileti"], ZarfMetinleri.kanit(args[0], args[1], args[2]))
            assertEquals(o["kanit"], Kodlama.base64Yaz(kanitHesapla(b64(o["sir"]), args[0], args[1], args[2])))
        }
        for (o in liste(v, "guvenlik_kodu")) {
            val g = GuvenlikKodu.hesapla(o["tanitan"] as String, o["katilan"] as String, o["tid"] as String, o["n"] as String)
            assertEquals(o["ozet"], hx(Kodlama.sha256(Kodlama.utf8(o["ileti"] as String))))
            assertEquals(o["ad"] as String, o["kod"], g.kod)
            assertEquals(o["ad"] as String, o["gosterim"], g.gosterim)
        }
        for (o in liste(v, "yuva")) {
            assertEquals(o["ileti"], ZarfMetinleri.yuva(o["alici"] as String, o["yuva_adi"] as String))
            assertEquals(o["yuva"], yuvaKimligi(b64(o["tuz"]), o["alici"] as String, o["yuva_adi"] as String))
        }
        assertEquals(listOf(2, 4, 5), listOf("kanit", "guvenlik_kodu", "yuva").map { liste(v, it).size })
    }

    @Test
    fun imzaMetinleri() {
        val m = v["imza_metinleri"] as Map<String, Any?>
        for (o in m["kart"] as List<Map<String, Any?>>) {
            val g = o["girdi"] as Map<String, Any?>
            val metin = kartImzaMetni(
                g["bag_id"] as String, Platform.koddan(g["platform"] as String)!!, g["imza_acik"] as String,
                g["kutu_acik"] as String, g["olusma_ms"] as Long, g["etiket"] as String?,
            )
            assertEquals(o["metin"], metin)
        }
        for (o in m["zarf_info"] as List<Map<String, Any?>>) {
            val g = o["girdi"] as Map<String, Any?>
            val metin = ZarfMetinleri.info(g["gonderen"] as String, g["alici"] as String, g["zarf_id"] as String, g["olusma_ms"] as Long)
            assertEquals(o["metin"], metin)
            assertEquals(o["info"], hx(Kodlama.utf8(metin)))
        }
        for (o in m["zarf_imza"] as List<Map<String, Any?>>) {
            val g = o["girdi"] as Map<String, Any?>
            val metin = ZarfMetinleri.imza(
                g["gonderen"] as String, g["alici"] as String, g["zarf_id"] as String, g["olusma_ms"] as Long,
                g["enc"] as String, g["sifreli_sha256"] as String,
            )
            assertEquals(o["metin"], metin)
        }
        assertEquals(listOf(2, 1, 1), listOf("kart", "zarf_info", "zarf_imza").map { (m[it] as List<*>).size })
    }

    @Test
    fun gostermeVeGizlilik() {
        assertEquals("abc", gosterimIcin("a‮b⁦c‏"))
        assertFalse(Kodlama.metinMi("a\nb", 1, 40))
        assertFalse(Kodlama.metinMi("a\uD800", 1, 40))
        assertTrue(Kodlama.metinMi("a‮b", 1, 40)) // sözleşme yön karakterini yasaklamaz; yalnız gösterim temizler
        val o = liste(v, "hpke")[0]
        val k = Hpke.kapat(hex(o["pkRm"]), hex(o["info"]), ByteArray(0), byteArrayOf(1), TurneVektor.geciciVektorden(hex(o["skEm"]), hex(o["pkEm"])))
        for (s in listOf(k.ara.toString(), k.toString())) assertFalse(s, s.contains(hx(k.ara.key)) || s.contains(hx(k.ara.secret)))
    }
}
