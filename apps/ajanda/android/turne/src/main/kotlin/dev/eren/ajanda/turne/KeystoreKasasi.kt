package dev.eren.ajanda.turne

import android.annotation.TargetApi
import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Uygulamanın bağ kimliğine tek girişi: cihazdaki kimlik deposu. Kasa ([KeystoreAnahtarKasasi]) ve
 * [KimlikDeposu]'nun kurucusu modül içidir; uygulama başka bir kasa ya da dosyayla kimlik kuramaz.
 */
object KeystoreKasasi {
    /** Cihazdaki depo: kimlik dosyası `noBackupFilesDir/turne/kimlik.json`. */
    fun depo(context: Context, rastgele: SecureRandom = SecureRandom(), saat: () -> Long = System::currentTimeMillis): KimlikDeposu =
        KimlikDeposu(KimlikDeposu.dosyasi(context.noBackupFilesDir), KeystoreAnahtarKasasi(), rastgele, saat)
}

/**
 * Kutu anahtarının kendisi yok (Keystore kaydı silinmiş): kalıcı arıza, kimlik kaybolmuştur (§6.7). Geçici bir Keystore
 * hatasından ayrılsın diye ayrı tür; [kutuArizasiKaliciMi] tanır.
 */
internal class KutuAnahtariKayip(mesaj: String) : GeneralSecurityException(mesaj)

/**
 * Zarf açarken kutu anahtarı işleminin düşmesi kalıcı mı (§6.7): anahtar kalıcı olarak geçersiz
 * (`KeyPermanentlyInvalidatedException`) ya da yok ([KutuAnahtariKayip]), neden zincirinin herhangi bir yerinde.
 * Değilse geçicidir (cihaz ilk kilit açılışından önce, Keystore meşgul): zarf tüketilmeden yeniden denenir.
 */
internal fun kutuArizasiKaliciMi(e: Throwable): Boolean {
    var t: Throwable? = e
    var adim = 0
    while (t != null && adim++ < 16) {
        if (t is KeyPermanentlyInvalidatedException || t is KutuAnahtariKayip) return true
        t = t.cause
    }
    return false
}

/**
 * Android Keystore kasası. Yalnız cihazda çalışır (JVM testinde Keystore yoktur); saf mantık [KimlikDeposu] ve
 * [SarilmisKutuAnahtari]'dadır.
 *
 * Kararlar:
 * - İmza anahtarı her API düzeyinde Keystore'da (`PURPOSE_SIGN`, API 23+).
 * - Kutu anahtarı API 31+'da Keystore ECDH (`PURPOSE_AGREE_KEY`). Üretimden hemen sonra bir deneme anlaşması
 *   yapılır; düşerse (KeyMint'i ECDH desteklemeyen cihaz) anahtar silinir ve sarılmış yola inilir. Kaydın türü
 *   dosyada durur: API 30'dan 31'e güncellenen cihazın sarılmış anahtarı olduğu gibi açılır.
 * - Sarılmış yol: yazılım skaleri, Keystore'daki AES-256-GCM anahtarıyla (takma ad + `.sarma`), takma ad AAD'ye
 *   bağlı; IV'yi Keystore seçer.
 * - Kullanıcı doğrulaması istenmez (saatlik iş ekran kilitliyken çalışır); StrongBox istenmez (bkz. cihaz listesi).
 * - Takma ad yoksa `null`; Keystore'un başka bir hatası istisnadır (kimlik habersizce yeniden üretilmesin).
 */
internal class KeystoreAnahtarKasasi : AnahtarKasasi {
    private fun ks(): KeyStore = KeyStore.getInstance(SAGLAYICI).apply { load(null) }

    override fun adlar(): List<String> = ks().aliases().toList().filter { it.startsWith(AnahtarKasasi.ONEK) }

    override fun imzaUret(ad: String): BagImzaAnahtari {
        val ozellik = KeyGenParameterSpec.Builder(ad, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setUserAuthenticationRequired(false)
            .build()
        val u = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, SAGLAYICI)
        u.initialize(ozellik)
        val cift = u.generateKeyPair()
        return JcaImzaAnahtari(cift.private, cift.public.encoded)
    }

    override fun imzaAc(ad: String): BagImzaAnahtari? {
        val k = ks()
        if (!k.containsAlias(ad)) return null
        val ozel = k.getKey(ad, null) as? PrivateKey ?: throw GeneralSecurityException("imza kaydı özel anahtar değil")
        val acik = k.getCertificate(ad)?.publicKey?.encoded ?: throw GeneralSecurityException("imza kaydının sertifikası yok")
        return JcaImzaAnahtari(ozel, acik)
    }

    override fun kutuUret(ad: String): Pair<KutuAnahtari, KutuKaydi> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val keystore = try {
                keystoreKutuUret(ad)
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: RuntimeException) {
                null
            }
            if (keystore != null) return keystore
            sil(ad)
        }
        val sarici = KeystoreSarici(ad, yeni = true)
        val (sarili, acik) = SarilmisKutuAnahtari.uret(sarici)
        return SarilmisKutuAnahtari(sarili, acik, sarici) to KutuKaydi(KutuKaydi.Tur.SARILI, acik, sarili)
    }

    @TargetApi(Build.VERSION_CODES.S)
    private fun keystoreKutuUret(ad: String): Pair<KutuAnahtari, KutuKaydi> {
        val ozellik = KeyGenParameterSpec.Builder(ad, KeyProperties.PURPOSE_AGREE_KEY)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setUserAuthenticationRequired(false)
            .build()
        val u = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, SAGLAYICI)
        u.initialize(ozellik)
        val cift = u.generateKeyPair()
        val acik = TurneP256.acikNoktasi(cift.public)
        val anahtar = JcaKutuAnahtari(cift.private, acik, SAGLAYICI)
        // Deneme anlaşması: bazı cihazlarda üretim geçer ama ECDH düşer.
        anahtar.anlas(TurneP256.yeniCift().second)
        return anahtar to KutuKaydi(KutuKaydi.Tur.KEYSTORE, acik, null)
    }

    override fun kutuAc(ad: String, kayit: KutuKaydi): KutuAnahtari? = when (kayit.tur) {
        KutuKaydi.Tur.KEYSTORE -> {
            val k = ks()
            if (!k.containsAlias(ad)) {
                null
            } else {
                val ozel = k.getKey(ad, null) as? PrivateKey ?: throw GeneralSecurityException("kutu kaydı özel anahtar değil")
                JcaKutuAnahtari(ozel, kayit.acik(), SAGLAYICI)
            }
        }
        KutuKaydi.Tur.SARILI -> {
            if (!ks().containsAlias(ad + SARMA_EKI)) null else SarilmisKutuAnahtari(kayit.sarili()!!, kayit.acik(), KeystoreSarici(ad, yeni = false))
        }
    }

    override fun sil(ad: String) {
        val k = ks()
        for (a in listOf(ad, ad + SARMA_EKI)) if (k.containsAlias(a)) k.deleteEntry(a)
    }

    override fun toString() = "KeystoreAnahtarKasasi"

    /** Keystore AES-256-GCM sarıcı: çıktı `iv (12) ‖ şifreli ‖ etiket`, takma ad AAD'dir. */
    private inner class KeystoreSarici(private val ad: String, yeni: Boolean) : Sarici {
        private val anahtarAdi = ad + SARMA_EKI

        init {
            if (yeni) {
                val ozellik = KeyGenParameterSpec.Builder(anahtarAdi, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .setUserAuthenticationRequired(false)
                    .build()
                val u = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, SAGLAYICI)
                u.init(ozellik)
                u.generateKey()
            }
        }

        private fun anahtar(): SecretKey =
            ks().getKey(anahtarAdi, null) as? SecretKey ?: throw KutuAnahtariKayip("sarma anahtarı yok")

        override fun sar(acik: ByteArray): ByteArray {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, anahtar())
            c.updateAAD(ad.toByteArray(Charsets.UTF_8))
            val sifreli = c.doFinal(acik)
            val iv = c.iv
            check(iv.size == 12) { "beklenmeyen IV boyu" }
            return iv + sifreli
        }

        override fun ac(sarili: ByteArray): ByteArray {
            if (sarili.size < 12 + 16) throw GeneralSecurityException("sarılı kayıt kısa")
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, anahtar(), GCMParameterSpec(128, sarili, 0, 12))
            c.updateAAD(ad.toByteArray(Charsets.UTF_8))
            return c.doFinal(sarili, 12, sarili.size - 12)
        }

        override fun toString() = "KeystoreSarici"
    }

    private companion object {
        const val SAGLAYICI = "AndroidKeyStore"
        const val SARMA_EKI = ".sarma"
    }
}
