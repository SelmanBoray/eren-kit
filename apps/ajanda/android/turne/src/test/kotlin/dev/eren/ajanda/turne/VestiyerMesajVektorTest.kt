package dev.eren.ajanda.turne

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * `vestiyer-mesaj.json` (yukarı ve aşağı çerçeveler, imza metinleri ve örnekleri) ve `turne-kripto.json`'un
 * `imza_metinleri.vestiyer_kimlik` / `vestiyer_bag` bölümleri. Geçerli çerçeve çözülür, türü tutar ve kodlayıcının
 * yeniden yazdığı metin aynı JSON değeridir; geçersiz çerçeve sözleşmedeki kodu verir.
 */
@Suppress("UNCHECKED_CAST")
class VestiyerMesajVektorTest {
    private val d = TurneVektor.dosya("vestiyer-mesaj.json")

    @Test
    fun yukariCerceveler() {
        val l = TurneVektor.liste(d, "yukari")
        assertTrue(l.size >= 20)
        for (o in l) {
            val ad = o["ad"] as String
            val ham = o["ham"] as String
            when (val r = VestiyerYukari.coz(ham)) {
                is Cozum.Gecerli -> {
                    assertTrue("$ad geçersiz olmalıydı", o["gecerli"] == true)
                    assertEquals(ad, o["tur"], r.c.type)
                    assertEquals(ad, TurneJson.oku(ham), TurneJson.oku(r.c.yaz()))
                }
                is Cozum.Gecersiz -> {
                    assertTrue("$ad geçerli olmalıydı (${r.kod})", o["gecerli"] == false)
                    assertEquals(ad, o["kod"], r.kod)
                }
            }
        }
    }

    @Test
    fun asagiCerceveler() {
        val l = TurneVektor.liste(d, "asagi")
        assertTrue(l.size >= 20)
        for (o in l) {
            val ad = o["ad"] as String
            val ham = o["ham"] as String
            when (val r = VestiyerAsagi.coz(ham)) {
                is Cozum.Gecerli -> {
                    assertTrue("$ad geçersiz olmalıydı", o["gecerli"] == true)
                    assertEquals(ad, o["tur"], r.c.type)
                    assertEquals(ad, TurneJson.oku(ham), TurneJson.oku(r.c.yaz()))
                }
                is Cozum.Gecersiz -> {
                    assertTrue("$ad geçerli olmalıydı (${r.kod})", o["gecerli"] == false)
                    assertEquals(ad, o["kod"], r.kod)
                }
            }
        }
    }

    @Test
    fun boySiniriVeKatiOkuyucu() {
        val buyuk = "{\"v\":1,\"type\":\"haber\",\"son_sira\":1,\"x\":\"" + "a".repeat(Vestiyer.AZAMI_ASAGI) + "\"}"
        assertEquals("mesaj_cok_buyuk", (VestiyerAsagi.coz(buyuk) as Cozum.Gecersiz).kod)
        // 2^53 ve üstü sayı: BigInteger'a çevrilmeden geçersiz.
        assertEquals("gecersiz_mesaj", (VestiyerAsagi.coz("{\"v\":1,\"type\":\"haber\",\"son_sira\":9007199254740992}") as Cozum.Gecersiz).kod)
        assertEquals("gecersiz_mesaj", (VestiyerAsagi.coz("{\"v\":1,\"type\":\"haber\",\"son_sira\":" + "9".repeat(100_000) + "}") as Cozum.Gecersiz).kod)
        assertEquals("gecersiz_mesaj", (VestiyerAsagi.coz("{\"v\":1,\"type\":\"haber\",\"son_sira\":-1}") as Cozum.Gecersiz).kod)
        assertTrue(VestiyerAsagi.coz("{\"v\":1,\"type\":\"haber\",\"son_sira\":9007199254740991}") is Cozum.Gecerli)
    }

    @Test
    fun imzaMetinleri() {
        val imza = d["imza"] as Map<String, Any?>
        val metinler = imza["metinler"] as Map<String, Any?>
        val kripto = TurneVektor.dosya("turne-kripto.json")["imza_metinleri"] as Map<String, Any?>
        var n = 0
        for (l in listOf(metinler["kimlik"], kripto["vestiyer_kimlik"])) {
            for (o in l as List<Map<String, Any?>>) {
                val g = o["girdi"] as Map<String, Any?>
                assertEquals(o["metin"], Vestiyer.kimlikMetni(g["rol"] as String, g["device_id"] as String, g["client_nonce"] as String, g["server_nonce"] as String))
                n++
            }
        }
        for (l in listOf(metinler["bag"], kripto["vestiyer_bag"])) {
            for (o in l as List<Map<String, Any?>>) {
                val g = o["girdi"] as Map<String, Any?>
                assertEquals(o["metin"], Vestiyer.bagMetni(g["device_id"] as String, g["bag_id"] as String, g["client_nonce"] as String, g["server_nonce"] as String))
                n++
            }
        }
        assertEquals(6, n)
    }

    /** Her örnek imza kendi metniyle tutar, metin bizim kurduğumuz metinlerden biridir, bozulan metinle tutmaz. */
    @Test
    fun imzaOrnekleri() {
        val imza = d["imza"] as Map<String, Any?>
        val metinler = (imza["metinler"] as Map<String, Any?>).values.flatMap { it as List<Map<String, Any?>> }.map { it["metin"] }
        val ornekler = imza["ornekler"] as List<Map<String, Any?>>
        assertEquals(3, ornekler.size)
        for (o in ornekler) {
            val metin = o["metin"] as String
            assertTrue(o["ad"] as String, metin in metinler)
            val acik = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(TurneVektor.b64(o["acik_anahtar"])))
            fun tutar(m: String) = Signature.getInstance("SHA256withECDSA").run {
                initVerify(acik)
                update(Kodlama.utf8(m))
                verify(TurneVektor.b64(o["imza"]))
            }
            assertTrue(o["ad"] as String, tutar(metin))
            assertTrue(o["ad"] as String, !tutar(metin + "x"))
            if (metin.startsWith(Vestiyer.ONEK_BAG)) {
                // Bağ imzası bağ imza anahtarıyladır: modülün katı DER doğrulayıcısı da kabul eder.
                assertTrue(Ecdsa.dogrula(TurneVektor.b64(o["acik_anahtar"]), Kodlama.utf8(metin), TurneVektor.b64(o["imza"])))
            }
        }
    }
}
