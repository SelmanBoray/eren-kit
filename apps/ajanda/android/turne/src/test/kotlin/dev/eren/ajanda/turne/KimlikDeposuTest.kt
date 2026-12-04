package dev.eren.ajanda.turne

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.PrivateKey
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Bellek içi kasa: Keystore'un yerine. İki kutu yolu da gerçek kodla sınanır: "keystore" türü yazılım
 * [JcaKutuAnahtari], "sarili" türü [SarilmisKutuAnahtari] + yazılım AES-GCM sarıcı (cihazda Keystore AES).
 */
internal class BellekKasasi(private val sarili: Boolean) : AnahtarKasasi {
    val imzalar = HashMap<String, Pair<PrivateKey, ByteArray>>()
    val kutular = HashMap<String, Pair<PrivateKey, ByteArray>>()
    val saricilar = HashMap<String, Sarici>()

    class YazilimSarici : Sarici {
        private val anahtar: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        override fun sar(acik: ByteArray): ByteArray {
            val iv = ByteArray(12).also(SecureRandom()::nextBytes)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, anahtar, GCMParameterSpec(128, iv))
            return iv + c.doFinal(acik)
        }

        override fun ac(sarili: ByteArray): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, anahtar, GCMParameterSpec(128, sarili, 0, 12))
            return c.doFinal(sarili, 12, sarili.size - 12)
        }
    }

    override fun adlar() = (imzalar.keys + kutular.keys + saricilar.keys).toList()

    override fun imzaUret(ad: String): BagImzaAnahtari {
        val (o, a) = TurneP256.yeniCift()
        imzalar[ad] = o to TurneP256.noktadanSpki(a)
        return imzaAc(ad)!!
    }

    override fun imzaAc(ad: String) = imzalar[ad]?.let { JcaImzaAnahtari(it.first, it.second) }

    override fun kutuUret(ad: String): Pair<KutuAnahtari, KutuKaydi> {
        if (sarili) {
            val s = YazilimSarici().also { saricilar[ad] = it }
            val (sar, acik) = SarilmisKutuAnahtari.uret(s)
            return SarilmisKutuAnahtari(sar, acik, s) to KutuKaydi(KutuKaydi.Tur.SARILI, acik, sar)
        }
        val (o, a) = TurneP256.yeniCift()
        kutular[ad] = o to a
        return JcaKutuAnahtari(o, a) to KutuKaydi(KutuKaydi.Tur.KEYSTORE, a, null)
    }

    override fun kutuAc(ad: String, kayit: KutuKaydi): KutuAnahtari? = when (kayit.tur) {
        KutuKaydi.Tur.KEYSTORE -> kutular[ad]?.let { JcaKutuAnahtari(it.first, it.second) }
        KutuKaydi.Tur.SARILI -> saricilar[ad]?.let { SarilmisKutuAnahtari(kayit.sarili()!!, kayit.acik(), it) }
    }

    override fun sil(ad: String) {
        imzalar.remove(ad); kutular.remove(ad); saricilar.remove(ad)
    }
}

class KimlikDeposuTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private var saat = 1_796_288_400_000L

    private fun depo(kasa: AnahtarKasasi) =
        KimlikDeposu(KimlikDeposu.dosyasi(klasor.root), kasa, SecureRandom(), { saat })

    private fun ikiYol(blok: (BellekKasasi) -> Unit) {
        blok(BellekKasasi(sarili = false))
        klasor.root.listFiles()?.forEach { it.deleteRecursively() }
        blok(BellekKasasi(sarili = true))
    }

    @Test
    fun uretirAcarVeSayaciKaliciTutar() = ikiYol { kasa ->
        val k1 = depo(kasa).ac("Telefon")
        assertTrue(k1.yeniUretildi)
        assertEquals(Platform.ANDROID, k1.kart.platform)
        assertEquals(Kodlama.bagId(k1.kart.imzaAcik()), k1.bagId)
        val d = depo(kasa)
        val k2 = d.ac("başka")
        assertFalse(k2.yeniUretildi)
        assertEquals(k1.bagId, k2.bagId)
        assertEquals(k1.kart, k2.kart)
        assertEquals(1L, d.sonrakiSira())
        assertEquals(2L, d.sonrakiSira())
        val d3 = depo(kasa)
        d3.ac(null)
        assertEquals("sayaç yeniden açılışta geri gitmez", 3L, d3.sonrakiSira())
        // Kutu anahtarı (her iki yol) gerçekten anlaşıyor.
        val (eo, ea) = TurneP256.yeniCift()
        assertArrayEquals(TurneP256.ecdh(eo, k2.kutu.kutuAcik()), k2.kutu.anlas(ea))
    }

    @Test
    fun dosyaYoksaYenidenUretirVeEskiAnahtarlariSiler() = ikiYol { kasa ->
        val k1 = depo(kasa).ac(null)
        val eskiAdlar = kasa.adlar().toSet()
        assertTrue(KimlikDeposu.dosyasi(klasor.root).delete())
        val k2 = depo(kasa).ac(null)
        assertTrue(k2.yeniUretildi)
        assertNotEquals(k1.bagId, k2.bagId)
        assertTrue("yetim anahtarlar silindi", kasa.adlar().none { it in eskiAdlar })
    }

    @Test
    fun bozukDosyaYaDaKayipAnahtarYenidenUretir() = ikiYol { kasa ->
        val d = depo(kasa)
        val k1 = d.ac(null)
        d.sonrakiSira()
        KimlikDeposu.dosyasi(klasor.root).writeText("{\"v\":1,")
        val k2 = depo(kasa).ac(null)
        assertNotEquals(k1.bagId, k2.bagId)
        // Anahtar kasadan kaybolursa (ör. Keystore temizlendi) dosya tek başına kullanılmaz.
        for (ad in kasa.adlar()) kasa.sil(ad)
        val k3 = depo(kasa).ac(null)
        assertTrue(k3.yeniUretildi)
        assertNotEquals(k2.bagId, k3.bagId)
    }

    @Test
    fun sifirlaVeEtiket() = ikiYol { kasa ->
        val d = depo(kasa)
        val k1 = d.ac("Eski")
        saat += 1000
        val k2 = d.etiketiDegistir("Yeni")
        assertEquals(k1.bagId, k2.bagId)
        assertEquals("Yeni", k2.kart.etiket)
        assertEquals("Yeni", depo(kasa).ac(null).kart.etiket)
        val k3 = d.sifirla(null)
        assertNotEquals(k1.bagId, k3.bagId)
        assertNull(k3.kart.etiket)
        assertEquals(1L, d.sonrakiSira())
    }

    @Test
    fun gizliDegerlerYaziyaSizmaz() {
        val kasa = BellekKasasi(sarili = true)
        val d = depo(kasa)
        val k = d.ac(null)
        val dosya = KimlikDeposu.dosyasi(klasor.root).readText()
        val tuz = Regex("\"yuva_tuzu\":\"([^\"]+)\"").find(dosya)!!.groupValues[1]
        val sarili = Regex("\"kutu_sarili\":\"([^\"]+)\"").find(dosya)!!.groupValues[1]
        val metinler = listOf(k.toString(), d.toString(), k.kutu.toString(), k.imza.toString(), k.kart.toString()) +
            k.gonderici(SecureRandom(), { saat }).toString()
        for (s in metinler) assertFalse(s, s.contains(tuz) || s.contains(sarili))
        assertFalse(dosya.contains("\"kutu_ozel\"") || dosya.contains("\"imza_ozel\""))
    }

    @Test
    fun kimliktenGondericiVeAcmaBaglami() {
        val telefon = depo(BellekKasasi(false)).ac("Telefon")
        val ipad = TurneVektor.kimlik("ipad")
        // Modül içi kısa yol: onay akışı ve mühür TurneZarfVektorTest / TurneSertlestirmeTest'te sınanır.
        val ozet = OnayKaydi.kartOzeti(ipad.kart)
        val muhur = telefon.onayMuhru(ipad.bagId, ozet, "0123456789abcdef", "AAECAwQFBgcICQoLDA0ODw==", saat)
        val alici = OnayliAlici(ipad.kart, OnayKaydi(ipad.bagId, "0123456789abcdef", "AAECAwQFBgcICQoLDA0ODw==", saat, ozet, muhur))
        val z = telefon.gonderici(SecureRandom(), { saat }).sayfa(alici, SayfaIcerigi.Yetenek(listOf("kulis-gun-1")))
        assertEquals(1L, z.sira)
        val b = AcmaBaglami(ipad.bagId, ipad.kutu, mapOf(telefon.bagId to telefon.kart), emptyList(), { _, _ -> false }, saat)
        assertTrue(ZarfAcici.ac(z.metin, b) is AcmaSonucu.Acildi)
        // Telefonun kendi açma bağlamı kendi kutusuyla.
        val tb = telefon.acmaBaglami(mapOf(ipad.bagId to ipad.kart), emptyList(), { _, _ -> false }, saat)
        assertEquals(AcmaHatasi.ALICI_DEGIL, (ZarfAcici.ac(z.metin, tb) as AcmaSonucu.Hata).kod)
    }
}
