package dev.eren.ajanda.turne

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * P-256 kodlamaları (§1, §2). Yalnız java.security: Keystore'a dokunmaz, JVM birim testinde de aynen çalışır.
 * Koordinatlar ve `dh` her zaman sabit 32 bayttır (BigInteger'ın işaret baytı ya da atılan baştaki sıfır tuzağı).
 */
internal object TurneP256 {
    val P = BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16)
    val N = BigInteger("ffffffff00000000ffffffffffffffffbce6faada7179e84f3b9cac2fc632551", 16)
    private val B = BigInteger("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b", 16)
    private val UC = BigInteger.valueOf(3)

    const val NOKTA_BAYT = 65
    const val SPKI_BAYT = 91
    val SPKI_ONEKI: ByteArray = Kodlama.hexCoz("3059301306072a8648ce3d020106082a8648ce3d030107034200")!!
    private val PKCS8_ONEKI: ByteArray =
        Kodlama.hexCoz("308141020100301306072a8648ce3d020106082a8648ce3d030107042730250201010420")!!

    /** 65 baytlık sıkıştırılmamış nokta eğri üstünde mi (sonsuz nokta bu biçimde yazılamaz; P-256'nın kofaktörü 1). */
    fun noktaGecerliMi(n: ByteArray): Boolean {
        if (n.size != NOKTA_BAYT || n[0] != 0x04.toByte()) return false
        val x = BigInteger(1, n.copyOfRange(1, 33))
        val y = BigInteger(1, n.copyOfRange(33, 65))
        if (x >= P || y >= P) return false
        val sol = y.multiply(y).mod(P)
        val sag = x.multiply(x).multiply(x).subtract(UC.multiply(x)).add(B).mod(P)
        return sol == sag
    }

    /** İmza açığı biçimi (§2): tam 91 bayt, sabit önek, `0x04` (eğri denetimi ayrı: [spkiGecerliMi]). */
    fun spkiBicimiMi(der: ByteArray): Boolean {
        if (der.size != SPKI_BAYT) return false
        for (i in SPKI_ONEKI.indices) if (der[i] != SPKI_ONEKI[i]) return false
        return der[SPKI_ONEKI.size] == 0x04.toByte()
    }

    fun spkiGecerliMi(der: ByteArray): Boolean = spkiBicimiMi(der) && noktaGecerliMi(spkiNoktasi(der))

    fun spkiNoktasi(der: ByteArray): ByteArray = der.copyOfRange(SPKI_ONEKI.size, SPKI_BAYT)
    fun noktadanSpki(nokta: ByteArray): ByteArray = SPKI_ONEKI + nokta

    /** Denetlenmiş noktadan JCA açık anahtarı. */
    fun acikAnahtar(nokta: ByteArray): PublicKey {
        require(noktaGecerliMi(nokta)) { "nokta eğri üstünde değil" }
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(noktadanSpki(nokta)))
    }

    /** Ham 32 baytlık skalerden yazılım özel anahtarı (vektörler ve sarılmış yazılım anahtarı). */
    fun ozelAnahtar(skaler: ByteArray): PrivateKey {
        require(skaler.size == 32) { "skaler 32 bayt değil" }
        val pkcs8 = PKCS8_ONEKI + skaler
        try {
            return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
        } finally {
            pkcs8.fill(0)
        }
    }

    /** Yeni yazılım anahtar çifti: (özel, 65 baytlık açık nokta). */
    fun yeniCift(): Pair<PrivateKey, ByteArray> {
        val u = KeyPairGenerator.getInstance("EC")
        u.initialize(ECGenParameterSpec("secp256r1"))
        val cift = u.generateKeyPair()
        return cift.private to acikNoktasi(cift.public)
    }

    /** JCA açık anahtarından 65 baytlık nokta (SPKI'nin sabit biçimde olduğu denetlenir). */
    fun acikNoktasi(acik: PublicKey): ByteArray {
        val der = acik.encoded
        check(spkiBicimiMi(der)) { "açık anahtar P-256 SPKI değil" }
        return spkiNoktasi(der)
    }

    /** ECDH çıktısını sabit 32 bayta getirir (sağlayıcı baştaki sıfırı atarsa ya da işaret baytı eklerse). */
    internal fun sabit32(b: ByteArray): ByteArray = when {
        b.size == 32 -> b
        b.size < 32 -> ByteArray(32 - b.size) + b
        b.size == 33 && b[0] == 0.toByte() -> b.copyOfRange(1, 33)
        else -> throw GeneralSecurityException("ECDH çıktısı beklenmeyen boyda")
    }

    /** Yazılım ya da Keystore özel anahtarıyla ECDH; `nokta` önceden denetlenmiş olmalı. */
    internal fun ecdh(ozel: PrivateKey, nokta: ByteArray, saglayici: String? = null): ByteArray {
        val ka = if (saglayici == null) KeyAgreement.getInstance("ECDH") else KeyAgreement.getInstance("ECDH", saglayici)
        ka.init(ozel)
        ka.doPhase(acikAnahtar(nokta), true)
        return sabit32(ka.generateSecret())
    }
}

/**
 * ECDSA P-256 + SHA-256, kesin DER (§1). Doğrulama önce DER'i kendisi çözer (kısa biçimli boylar, en kısa tam
 * sayılar, fazla bayt yok, 1 ≤ r, s ≤ n−1), sonra JCA'ya verir: sağlayıcının DER hoşgörüsüne bağlı kalınmaz
 * (JVM'deki SunEC ile Android'deki Conscrypt aynı sonucu verir).
 */
internal object Ecdsa {
    const val ALGORITMA = "SHA256withECDSA"

    /** Kesin DER'i çözer; uymazsa `null`. */
    fun derCoz(imza: ByteArray): Pair<BigInteger, BigInteger>? {
        if (imza.size < Turne.IMZA_DER_EN_AZ || imza.size > Turne.IMZA_DER_AZAMI) return null
        if (imza[0] != 0x30.toByte()) return null
        val boy = imza[1].toInt() and 0xff
        if (boy >= 0x80 || boy + 2 != imza.size) return null
        var i = 2
        fun tamsayi(): BigInteger? {
            if (i + 2 > imza.size || imza[i] != 0x02.toByte()) return null
            val l = imza[i + 1].toInt() and 0xff
            if (l == 0 || l >= 0x80 || i + 2 + l > imza.size) return null
            val ic = imza.copyOfRange(i + 2, i + 2 + l)
            if (ic[0].toInt() and 0x80 != 0) return null
            if (l > 1 && ic[0] == 0.toByte() && ic[1].toInt() and 0x80 == 0) return null
            i += 2 + l
            val v = BigInteger(1, ic)
            return if (v.signum() > 0 && v < TurneP256.N) v else null
        }
        val r = tamsayi() ?: return null
        val s = tamsayi() ?: return null
        return if (i == imza.size) r to s else null
    }

    /** `imza` (kesin DER) `veri` üzerine `spki` (91 bayt, eğri üstünde) ile tutuyor mu. Hiçbir durumda atmaz. */
    fun dogrula(spki: ByteArray, veri: ByteArray, imza: ByteArray): Boolean {
        if (derCoz(imza) == null || !TurneP256.spkiGecerliMi(spki)) return false
        return try {
            val acik = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
            val d = Signature.getInstance(ALGORITMA)
            d.initVerify(acik)
            d.update(veri)
            d.verify(imza)
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Anahtar arayüzleri: özel anahtar bunların dışına çıkmaz.
// ---------------------------------------------------------------------------------------------

/** Bağ imza anahtarı (§2): kartı ve zarfı imzalar. Anahtar anlaşması yapmaz. */
internal interface BagImzaAnahtari {
    /** 91 baytlık SPKI DER (kopya). */
    fun imzaAcik(): ByteArray

    /** ECDSA P-256 + SHA-256, kesin DER. */
    fun imzala(veri: ByteArray): ByteArray
}

/** Kutu anahtarı (§2): HPKE alıcı anahtarı. İmza atmaz. */
internal interface KutuAnahtari {
    /** 65 baytlık sıkıştırılmamış nokta (kopya). */
    fun kutuAcik(): ByteArray

    /** ECDH(sk, nokta)'nın X'i, 32 bayt. `nokta` çağıran tarafından eğri üstünde olduğu denetlenmiştir. */
    fun anlas(nokta: ByteArray): ByteArray
}

/** JCA özel anahtarıyla imza: Keystore anahtarı (cihaz) ya da yazılım anahtarı (vektörler). */
internal class JcaImzaAnahtari(private val ozel: PrivateKey, imzaAcik: ByteArray) : BagImzaAnahtari {
    private val acik = imzaAcik.copyOf()

    init {
        require(TurneP256.spkiGecerliMi(acik)) { "imza açığı P-256 SPKI değil" }
    }

    override fun imzaAcik(): ByteArray = acik.copyOf()

    override fun imzala(veri: ByteArray): ByteArray {
        val s = Signature.getInstance(Ecdsa.ALGORITMA)
        s.initSign(ozel)
        s.update(veri)
        val imza = s.sign()
        if (Ecdsa.derCoz(imza) == null) throw GeneralSecurityException("sağlayıcı kesin DER üretmedi")
        return imza
    }

    override fun toString() = "JcaImzaAnahtari(${Kodlama.bagId(acik)})"
}

/**
 * JCA özel anahtarıyla ECDH: API 31+ Keystore anahtarı (`PURPOSE_AGREE_KEY`, sağlayıcı `AndroidKeyStore`) ya da
 * yazılım anahtarı.
 */
internal class JcaKutuAnahtari(
    private val ozel: PrivateKey,
    kutuAcik: ByteArray,
    private val saglayici: String? = null,
) : KutuAnahtari {
    private val acik = kutuAcik.copyOf()

    init {
        require(TurneP256.noktaGecerliMi(acik)) { "kutu açığı eğri üstünde değil" }
    }

    override fun kutuAcik(): ByteArray = acik.copyOf()
    override fun anlas(nokta: ByteArray): ByteArray = TurneP256.ecdh(ozel, nokta, saglayici)
    override fun toString() = "JcaKutuAnahtari"
}

/** Sarma anahtarı: cihazda Keystore AES-GCM (anahtar Keystore'dan çıkmaz). */
internal interface Sarici {
    fun sar(acik: ByteArray): ByteArray
    fun ac(sarili: ByteArray): ByteArray
}

/**
 * API 31 altı kutu anahtarı: yazılım skaleri, Keystore AES anahtarıyla sarılı durur; her anlaşmada açılır, iş
 * bitince açık bayt sıfırlanır. (JCA `PrivateKey` nesnesinin içindeki kopya sıfırlanamaz; çöp toplayıcıya kalır.)
 */
internal class SarilmisKutuAnahtari(sarili: ByteArray, kutuAcik: ByteArray, private val sarici: Sarici) : KutuAnahtari {
    private val sarili = sarili.copyOf()
    private val acik = kutuAcik.copyOf()

    init {
        require(TurneP256.noktaGecerliMi(acik)) { "kutu açığı eğri üstünde değil" }
    }

    override fun kutuAcik(): ByteArray = acik.copyOf()

    override fun anlas(nokta: ByteArray): ByteArray {
        val skaler = sarici.ac(sarili)
        try {
            return TurneP256.ecdh(TurneP256.ozelAnahtar(skaler), nokta)
        } finally {
            skaler.fill(0)
        }
    }

    override fun toString() = "SarilmisKutuAnahtari"

    companion object {
        /** Yeni yazılım kutu anahtarı üretir ve sarar: (sarılı skaler, açık nokta). */
        fun uret(sarici: Sarici): Pair<ByteArray, ByteArray> {
            val (ozel, acik) = TurneP256.yeniCift()
            val skaler = skalerOf(ozel)
            try {
                return sarici.sar(skaler) to acik
            } finally {
                skaler.fill(0)
            }
        }

        private fun skalerOf(ozel: PrivateKey): ByteArray {
            val s = (ozel as java.security.interfaces.ECPrivateKey).s
            val b = s.toByteArray()
            return when {
                b.size == 32 -> b
                b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
                else -> ByteArray(32 - b.size) + b
            }.also { if (it !== b) b.fill(0) }
        }
    }
}

/** Her zarf için yeni geçici anahtar (§6.2). Bir kez kullanılır; ikinci kullanım hata verir. */
internal class GeciciAnahtar(private val ozel: PrivateKey, acik: ByteArray) {
    private val acik = acik.copyOf()
    private val kullanildi = AtomicBoolean(false)

    init {
        require(TurneP256.noktaGecerliMi(this.acik)) { "geçici açık eğri üstünde değil" }
    }

    internal fun tuket(): Pair<PrivateKey, ByteArray> {
        check(kullanildi.compareAndSet(false, true)) { "geçici anahtar yeniden kullanılamaz" }
        return ozel to acik.copyOf()
    }

    override fun toString() = "GeciciAnahtar"
}

internal fun interface GeciciAnahtarKaynagi {
    fun uret(): GeciciAnahtar

    companion object {
        val YAZILIM = GeciciAnahtarKaynagi { TurneP256.yeniCift().let { (o, a) -> GeciciAnahtar(o, a) } }
    }
}

// ---------------------------------------------------------------------------------------------
// HPKE (RFC 9180) temel kip, DHKEM(P-256, HKDF-SHA256), HKDF-SHA256, AES-256-GCM: §6.2 işlev işlev.
// ---------------------------------------------------------------------------------------------

/** Ara değerler (sınama için). İçinde gizli değerler var: `toString` hiçbirini yazmaz. */
internal class HpkeAra(
    val dh: ByteArray,
    val kemContext: ByteArray,
    val eaePrk: ByteArray,
    val sharedSecret: ByteArray,
    val pskIdHash: ByteArray,
    val infoHash: ByteArray,
    val keyScheduleContext: ByteArray,
    val secret: ByteArray,
    val key: ByteArray,
    val baseNonce: ByteArray,
    val exporterSecret: ByteArray,
) {
    override fun toString() = "HpkeAra(gizli)"
}

internal class HpkeKapali(val enc: ByteArray, val ct: ByteArray, val ara: HpkeAra) {
    override fun toString() = "HpkeKapali(${ct.size} bayt)"
}

internal object Hpke {
    val KEM_SUITE: ByteArray = "KEM".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x00, 0x10)
    val HPKE_SUITE: ByteArray = "HPKE".toByteArray(Charsets.US_ASCII) + byteArrayOf(0x00, 0x10, 0x00, 0x01, 0x00, 0x02)
    private val V1 = "HPKE-v1".toByteArray(Charsets.US_ASCII)
    private val BOS = ByteArray(0)
    private fun a(s: String) = s.toByteArray(Charsets.US_ASCII)

    fun etiketliCikar(suite: ByteArray, tuz: ByteArray, etiket: String, ikm: ByteArray): ByteArray =
        Kodlama.hmac(tuz, V1 + suite + a(etiket) + ikm)

    fun etiketliGenislet(suite: ByteArray, prk: ByteArray, etiket: String, bilgi: ByteArray, boy: Int): ByteArray {
        require(boy in 1..255 * 32)
        val etiketliBilgi = byteArrayOf((boy shr 8).toByte(), boy.toByte()) + V1 + suite + a(etiket) + bilgi
        val cikti = ByteArray(boy)
        var t = BOS
        var k = 0
        var sayac = 1
        while (k < boy) {
            t = Kodlama.hmac(prk, t + etiketliBilgi + byteArrayOf(sayac.toByte()))
            val n = minOf(t.size, boy - k)
            System.arraycopy(t, 0, cikti, k, n)
            k += n
            sayac++
        }
        return cikti
    }

    private class Kem(val kemContext: ByteArray, val eaePrk: ByteArray, val sharedSecret: ByteArray)

    private fun kem(dh: ByteArray, enc: ByteArray, pkR: ByteArray): Kem {
        val kemContext = enc + pkR
        val eaePrk = etiketliCikar(KEM_SUITE, BOS, "eae_prk", dh)
        return Kem(kemContext, eaePrk, etiketliGenislet(KEM_SUITE, eaePrk, "shared_secret", kemContext, 32))
    }

    private fun ara(dh: ByteArray, k: Kem, info: ByteArray): HpkeAra {
        val pskIdHash = etiketliCikar(HPKE_SUITE, BOS, "psk_id_hash", BOS)
        val infoHash = etiketliCikar(HPKE_SUITE, BOS, "info_hash", info)
        val ksc = byteArrayOf(0x00) + pskIdHash + infoHash
        val secret = etiketliCikar(HPKE_SUITE, k.sharedSecret, "secret", BOS)
        return HpkeAra(
            dh, k.kemContext, k.eaePrk, k.sharedSecret, pskIdHash, infoHash, ksc, secret,
            key = etiketliGenislet(HPKE_SUITE, secret, "key", ksc, 32),
            baseNonce = etiketliGenislet(HPKE_SUITE, secret, "base_nonce", ksc, 12),
            exporterSecret = etiketliGenislet(HPKE_SUITE, secret, "exp", ksc, 32),
        )
    }

    fun nonce(baseNonce: ByteArray, seq: Long): ByteArray {
        require(seq >= 0)
        val n = baseNonce.copyOf()
        for (i in 0 until 8) n[11 - i] = (n[11 - i].toInt() xor ((seq ushr (8 * i)).toInt() and 0xff)).toByte()
        return n
    }

    fun aesKapat(key: ByteArray, nonce: ByteArray, aad: ByteArray, pt: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad)
        return c.doFinal(pt)
    }

    /** Etiket tutmazsa `null`. */
    fun aesAc(key: ByteArray, nonce: ByteArray, aad: ByteArray, ct: ByteArray): ByteArray? {
        if (ct.size < Turne.ETIKET_BAYT) return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
            c.updateAAD(aad)
            c.doFinal(ct)
        } catch (_: AEADBadTagException) {
            null
        }
    }

    /** Encap + KeySchedule (+ isteğe bağlı sıra numaralı şifrelemeler için bağlam). Tek atımlık Seal: `seq` = 0. */
    fun kapat(pkR: ByteArray, info: ByteArray, aad: ByteArray, pt: ByteArray, gecici: GeciciAnahtar): HpkeKapali {
        require(TurneP256.noktaGecerliMi(pkR)) { "alıcının kutu açığı eğri üstünde değil" }
        val (skE, enc) = gecici.tuket()
        val dh = TurneP256.ecdh(skE, pkR)
        val ara = ara(dh, kem(dh, enc, pkR), info)
        return HpkeKapali(enc, aesKapat(ara.key, nonce(ara.baseNonce, 0), aad, pt), ara)
    }

    /**
     * Decap + KeySchedule + Open. `enc` eğri dışındaysa (özel anahtar hiç kullanılmaz) ya da etiket tutmazsa `null`.
     * Denetlenmiş bir noktayla anlaşmanın düşmesi zarfın değil cihazın sorunudur (Keystore): istisna yukarı gider,
     * zarf "açılamadı" sayılıp tüketilmez.
     */
    fun ac(kutu: KutuAnahtari, enc: ByteArray, info: ByteArray, aad: ByteArray, ct: ByteArray, seq: Long = 0): Pair<ByteArray, HpkeAra>? {
        if (!TurneP256.noktaGecerliMi(enc)) return null
        val dh = kutu.anlas(enc)
        val ara = ara(dh, kem(dh, enc, kutu.kutuAcik()), info)
        val pt = aesAc(ara.key, nonce(ara.baseNonce, seq), aad, ct) ?: return null
        return pt to ara
    }
}
