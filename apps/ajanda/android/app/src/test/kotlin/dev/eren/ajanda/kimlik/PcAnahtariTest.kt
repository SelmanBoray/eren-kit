package dev.eren.ajanda.kimlik

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * PC anahtarının kopyası: yalnız çekirdeğin doğrulaması tuttuğunda yazılır, eşleşme kaldırılınca silinir; kabuğun
 * sonucu (doğrula, sil) değişmez.
 */
class PcAnahtariTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private fun cift(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun imza(k: KeyPair, veri: ByteArray) = Signature.getInstance("SHA256withECDSA").run {
        initSign(k.private)
        update(veri)
        sign()
    }

    private val cihaz = object : CihazAnahtari {
        val k = cift()
        var silindi = false
        override fun acikAnahtar() = k.public.encoded
        override fun imzala(veri: ByteArray) = imza(k, veri)
        override fun sil() {
            silindi = true
        }
    }

    @Test
    fun yalnizTutanDogrulamaSaklanirKaldirilincaSilinir() {
        val f = File(klasor.root, "pc-anahtari.der")
        val pa = PcAnahtari.dosyada(f)
        val kabuk = KeystoreKimlik(cihaz, SecureRandom(), pa)
        val pc = cift()
        val veri = "eren-ajanda-auth-v1\npc".toByteArray()

        assertFalse(kabuk.dogrula(pc.public.encoded, veri, imza(cift(), veri)))
        assertNull(pa.oku())
        assertTrue(kabuk.dogrula(pc.public.encoded, veri, imza(pc, veri)))
        assertArrayEquals(pc.public.encoded, pa.oku())
        assertArrayEquals("yeni süreç dosyadan okur", pc.public.encoded, PcAnahtari.dosyada(f).oku())

        // Başka PC'ye eşleşince ilk tutan doğrulama kopyayı yeniler.
        val pc2 = cift()
        assertTrue(kabuk.dogrula(pc2.public.encoded, veri, imza(pc2, veri)))
        assertArrayEquals(pc2.public.encoded, PcAnahtari.dosyada(f).oku())

        kabuk.anahtariSil()
        assertTrue(cihaz.silindi)
        assertNull(pa.oku())
        assertFalse(f.exists())
    }

    /** İnceleme 6: cihaz anahtarının silinmesi düşse de PC anahtarının kopyası silinir; hata yine bildirilir. */
    @Test
    fun cihazAnahtariSilinemezseDePcKopyasiSilinir() {
        val f = File(klasor.root, "pc-anahtari.der")
        val pa = PcAnahtari.dosyada(f)
        val kabuk = KeystoreKimlik(object : CihazAnahtari by cihaz {
            override fun sil() = throw java.security.KeyStoreException("keystore")
        }, SecureRandom(), pa)
        val pc = cift()
        val veri = byteArrayOf(4, 5, 6)
        assertTrue(kabuk.dogrula(pc.public.encoded, veri, imza(pc, veri)))
        assertTrue(f.exists())
        assertThrows(dev.eren.ajanda.cekirdek.KabukHatasi::class.java) { kabuk.anahtariSil() }
        assertNull(pa.oku())
        assertFalse(f.exists())
    }

    @Test
    fun kopyasizKabukEskisiGibi() {
        val kabuk = KeystoreKimlik(cihaz, SecureRandom())
        val pc = cift()
        val veri = byteArrayOf(1, 2, 3)
        assertTrue(kabuk.dogrula(pc.public.encoded, veri, imza(pc, veri)))
        assertFalse(kabuk.dogrula(byteArrayOf(1), veri, imza(pc, veri)))
        kabuk.anahtariSil()
        assertTrue(cihaz.silindi)
    }
}
