package dev.eren.ajanda.turne

/** Katı ya da hoşgörülü nesnenin alan okuyucusu: tür ya da sınır tutmazsa `null`. */
internal class Alanlar(val n: JNesne) {
    fun var_(ad: String) = n.alanlar.containsKey(ad)
    fun metin(ad: String): String? = (n[ad] as? JMetin)?.deger
    fun tam(ad: String): Long? = (n[ad] as? JSayi)?.tamSayi()
    fun sira(ad: String = "sira"): Long? = tam(ad)?.takeIf { it >= 1 }
    fun bagId(ad: String): String? = metin(ad)?.takeIf(Kodlama::bagIdMi)
    fun hex16(ad: String): String? = metin(ad)?.takeIf(Kodlama::hex16Mi)

    /** Kanonik base64, çözülmüş boy [en, boy]. */
    fun ikili(ad: String, en: Int, boy: Int): ByteArray? =
        metin(ad)?.let { Kodlama.base64Coz(it, boy) }?.takeIf { it.size in en..boy }

    /** `v` sayı ve tam olarak 1 mi (yazımı "1"). */
    fun surumBir(): Boolean = (n["v"] as? JSayi)?.yazim == "1"

    fun yalniz(izinli: Set<String>): Boolean = n.alanlar.keys.all { it in izinli }
}

enum class Platform(val kod: String) {
    ANDROID("android"), IOS("ios"), PC("pc");

    companion object {
        fun koddan(k: String): Platform? = entries.firstOrNull { it.kod == k }
    }
}

/**
 * Kartın şemadan geçmiş hâli (§3; katı, `bag_id` imza açığından türüyor). Noktaların eğri üstünde olması ve imza
 * henüz denetlenmemiştir: [dogrula]. `tanisma` içeriğinde şema 11. adımda (`icerik_gecersiz`), kripto 13. adımdadır.
 */
internal class KartHam(
    val bagId: String,
    val platform: Platform,
    internal val imzaAcikMetni: String,
    internal val kutuAcikMetni: String,
    val olusmaMs: Long,
    val etiket: String?,
    internal val imzaMetni: String,
) {
    internal fun imzalananMetin(): String = kartImzaMetni(bagId, platform, imzaAcikMetni, kutuAcikMetni, olusmaMs, etiket)

    /** İki nokta eğri üstünde ve imza tutuyorsa doğrulanmış kart. */
    fun dogrula(): Kart? {
        val imzaAcik = Kodlama.base64Coz(imzaAcikMetni)!!
        val kutuAcik = Kodlama.base64Coz(kutuAcikMetni)!!
        if (!TurneP256.spkiGecerliMi(imzaAcik) || !TurneP256.noktaGecerliMi(kutuAcik)) return null
        val imza = Kodlama.base64Coz(imzaMetni)!!
        if (!Ecdsa.dogrula(imzaAcik, Kodlama.utf8(imzalananMetin()), imza)) return null
        return Kart(this, imzaAcik, kutuAcik)
    }

    override fun toString() = "KartHam($bagId)"

    companion object {
        private val ALANLAR = setOf("v", "bag_id", "platform", "imza_acik", "kutu_acik", "olusma_ms", "etiket", "imza")

        fun coz(d: JDeger?): KartHam? {
            val n = d as? JNesne ?: return null
            val a = Alanlar(n)
            if (!a.yalniz(ALANLAR) || !a.surumBir()) return null
            val bagId = a.bagId("bag_id") ?: return null
            val platform = a.metin("platform")?.let(Platform::koddan) ?: return null
            val imzaAcik = a.ikili("imza_acik", TurneP256.SPKI_BAYT, TurneP256.SPKI_BAYT)?.takeIf(TurneP256::spkiBicimiMi) ?: return null
            a.ikili("kutu_acik", 65, 65)?.takeIf { it[0] == 0x04.toByte() } ?: return null
            val olusma = a.tam("olusma_ms") ?: return null
            val etiket = if (a.var_("etiket")) a.metin("etiket")?.takeIf { Kodlama.metinMi(it, 1, Turne.ETIKET) } ?: return null else null
            a.ikili("imza", Turne.IMZA_DER_EN_AZ, Turne.IMZA_DER_AZAMI)?.takeIf { it[0] == 0x30.toByte() } ?: return null
            if (Kodlama.bagId(imzaAcik) != bagId) return null
            return KartHam(bagId, platform, a.metin("imza_acik")!!, a.metin("kutu_acik")!!, olusma, etiket, a.metin("imza")!!)
        }
    }
}

/** Kartın imzalanan metni (§3); `etiket` yoksa son satır boş. */
internal fun kartImzaMetni(bagId: String, platform: Platform, imzaAcik: String, kutuAcik: String, olusmaMs: Long, etiket: String?): String =
    Kodlama.satirlar(Turne.ONEK_KART, bagId, platform.kod, imzaAcik, kutuAcik, olusmaMs.toString(), etiket ?: "")

/**
 * Doğrulanmış kart: şema, iki nokta, imza. Yalnız [KartHam.dogrula] ve [Kart.kur] üretir. Kutu açığına şifrelemek
 * için bu yetmez: sayfa ancak onaylı alıcıya kapatılır ([OnayliAlici]).
 */
class Kart internal constructor(private val ham: KartHam, imzaAcik: ByteArray, kutuAcik: ByteArray) {
    private val imzaAcikB = imzaAcik.copyOf()
    private val kutuAcikB = kutuAcik.copyOf()

    val bagId: String get() = ham.bagId
    val platform: Platform get() = ham.platform
    val olusmaMs: Long get() = ham.olusmaMs

    /** Ham etiket (imzalı). Ekranda [gosterimIcin] ile gösterilir. */
    val etiket: String? get() = ham.etiket
    fun imzaAcik(): ByteArray = imzaAcikB.copyOf()
    fun kutuAcik(): ByteArray = kutuAcikB.copyOf()

    /** Kablodaki biçim (alan sırası §3'teki gibi). */
    fun json(): JNesne {
        val m = linkedMapOf<String, JDeger>(
            "v" to JSayi("1"),
            "bag_id" to JMetin(ham.bagId),
            "platform" to JMetin(ham.platform.kod),
            "imza_acik" to JMetin(ham.imzaAcikMetni),
            "kutu_acik" to JMetin(ham.kutuAcikMetni),
            "olusma_ms" to TurneJson.sayi(ham.olusmaMs),
        )
        ham.etiket?.let { m["etiket"] = JMetin(it) }
        m["imza"] = JMetin(ham.imzaMetni)
        return JNesne(m)
    }

    fun metin(): String = TurneJson.yaz(json())

    override fun equals(other: Any?) = other is Kart && other.metin() == metin()
    override fun hashCode() = bagId.hashCode()
    override fun toString() = "Kart($bagId)"

    companion object {
        /** Şema + kripto; geçmezse `null` (`kart_gecersiz`). */
        fun coz(d: JDeger?): Kart? = KartHam.coz(d)?.dogrula()

        fun coz(metin: String): Kart? = if (metin.length > 4096) null else coz(TurneJson.oku(metin))

        /** Kendi kartını kurar ve imzalar. */
        internal fun kur(imza: BagImzaAnahtari, kutuAcik: ByteArray, platform: Platform, olusmaMs: Long, etiket: String?): Kart {
            require(etiket == null || Kodlama.metinMi(etiket, 1, Turne.ETIKET)) { "etiket sözleşme dışı" }
            require(olusmaMs in 0..Turne.AZAMI_SAYI)
            val imzaAcik = imza.imzaAcik()
            require(TurneP256.spkiGecerliMi(imzaAcik) && TurneP256.noktaGecerliMi(kutuAcik))
            val bagId = Kodlama.bagId(imzaAcik)
            val ia = Kodlama.base64Yaz(imzaAcik)
            val ka = Kodlama.base64Yaz(kutuAcik)
            val s = imza.imzala(Kodlama.utf8(kartImzaMetni(bagId, platform, ia, ka, olusmaMs, etiket)))
            val ham = KartHam(bagId, platform, ia, ka, olusmaMs, etiket, Kodlama.base64Yaz(s))
            return checkNotNull(ham.dogrula()) { "kendi kartı doğrulanmadı" }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Açık metin çerçevesi (§6.3)
// ---------------------------------------------------------------------------------------------

internal object Cerceve {
    fun boy(jBoyu: Int): Int = (4 + jBoyu + Turne.BLOK - 1) / Turne.BLOK * Turne.BLOK

    /** Sığmazsa `null` (gönderen içeriği küçültmelidir). */
    fun kur(j: ByteArray): ByteArray? {
        if (j.size > Turne.ACIK_METIN_AZAMI - 4) return null
        val p = ByteArray(boy(j.size))
        p[0] = (j.size ushr 24).toByte()
        p[1] = (j.size ushr 16).toByte()
        p[2] = (j.size ushr 8).toByte()
        p[3] = j.size.toByte()
        System.arraycopy(j, 0, p, 4, j.size)
        return p
    }

    fun coz(p: ByteArray): ByteArray? {
        if (p.size < Turne.BLOK || p.size > Turne.ACIK_METIN_AZAMI || p.size % Turne.BLOK != 0) return null
        val len = ((p[0].toLong() and 0xff) shl 24) or ((p[1].toLong() and 0xff) shl 16) or
            ((p[2].toLong() and 0xff) shl 8) or (p[3].toLong() and 0xff)
        if (4 + len > p.size || boy(len.toInt()) != p.size) return null
        for (i in 4 + len.toInt() until p.size) if (p[i] != 0.toByte()) return null
        return p.copyOfRange(4, 4 + len.toInt())
    }
}

// ---------------------------------------------------------------------------------------------
// İçerikler (§7, hoşgörülü: bilinen alanlar türüne ve sınırına uyar, bilinmeyen alan yok sayılır)
// ---------------------------------------------------------------------------------------------

sealed class Icerik {
    abstract val sira: Long
    abstract val tur: String

    /** Gelen nesnenin kendisi (bilinmeyen alanlarla). */
    abstract val ham: JNesne

    class Tanisma internal constructor(override val sira: Long, val tid: String, internal val kart: KartHam, internal val kanit: ByteArray, val semalar: List<String>, override val ham: JNesne) : Icerik() {
        override val tur = "tanisma"
    }

    class TanismaTamam internal constructor(override val sira: Long, val tid: String, val n: String, override val ham: JNesne) : Icerik() {
        override val tur = "tanisma_tamam"
    }

    class Yetenek internal constructor(override val sira: Long, val semalar: List<String>, override val ham: JNesne) : Icerik() {
        override val tur = "yetenek"
    }

    class Gorunum internal constructor(
        override val sira: Long,
        val yuvaAdi: String,
        val sema: String,
        val uretimMs: Long,
        val veriSonMs: Long?,
        val govde: JNesne,
        override val ham: JNesne,
    ) : Icerik() {
        override val tur = "gorunum"
    }

    /** `yuvalar` ya da `hepsi` (yalnız biri). */
    class GorunumSil internal constructor(override val sira: Long, val yuvalar: List<String>?, override val ham: JNesne) : Icerik() {
        override val tur = "gorunum_sil"
        val hepsi: Boolean get() = yuvalar == null
    }

    class Dizin internal constructor(override val sira: Long, val yuvalar: List<Pair<String, Long>>, override val ham: JNesne) : Icerik() {
        override val tur = "dizin"
    }

    class TazeleIste internal constructor(override val sira: Long, override val ham: JNesne) : Icerik() {
        override val tur = "tazele_iste"
    }

    class Ayrilma internal constructor(override val sira: Long, override val ham: JNesne) : Icerik() {
        override val tur = "ayrilma"
    }

    /** Bilinmeyen `tur`: geçerlidir, durum makinesi yok sayar. */
    class Bilinmeyen internal constructor(override val sira: Long, override val tur: String, override val ham: JNesne) : Icerik()

    override fun toString() = "Icerik($tur, $sira)"

    companion object {
        /** `J` baytları (§6.7 adım 11): katı UTF-8, BOM yok, JSON nesnesi, taban alanlar, bilinen türün alanları. */
        internal fun coz(j: ByteArray): Icerik? {
            val metin = Kodlama.utf8Coz(j) ?: return null
            if (metin.startsWith('﻿')) return null
            return coz(TurneJson.oku(metin))
        }

        internal fun coz(d: JDeger?): Icerik? {
            val n = d as? JNesne ?: return null
            val a = Alanlar(n)
            if (!a.surumBir()) return null
            val tur = a.metin("tur")?.takeIf(Kodlama::kodMu) ?: return null
            val sira = a.sira() ?: return null
            return when (tur) {
                "tanisma" -> Tanisma(
                    sira,
                    a.hex16("tid") ?: return null,
                    KartHam.coz(n["kart"]) ?: return null,
                    a.ikili("kanit", 32, 32) ?: return null,
                    semalar(n["semalar"]) ?: return null,
                    n,
                )
                "tanisma_tamam" -> TanismaTamam(
                    sira,
                    a.hex16("tid") ?: return null,
                    a.metin("n")?.takeIf { a.ikili("n", 16, 16) != null } ?: return null,
                    n,
                )
                "yetenek" -> Yetenek(sira, semalar(n["semalar"]) ?: return null, n)
                "gorunum" -> {
                    val vs = n["veri_son_ms"] ?: return null
                    Gorunum(
                        sira,
                        a.metin("yuva_adi")?.takeIf(Kodlama::yuvaAdiMi) ?: return null,
                        a.metin("sema")?.takeIf(Kodlama::semaAdiMi) ?: return null,
                        a.tam("uretim_ms") ?: return null,
                        if (vs == JBos) null else (vs as? JSayi)?.tamSayi() ?: return null,
                        n["govde"] as? JNesne ?: return null,
                        n,
                    )
                }
                "gorunum_sil" -> {
                    val y = n["yuvalar"]
                    val h = n["hepsi"]
                    if ((y == null) == (h == null)) return null
                    if (h != null && h != JMantik(true)) return null
                    val yuvalar = y?.let { yuvaListesi(it) ?: return null }
                    GorunumSil(sira, yuvalar, n)
                }
                "dizin" -> {
                    val l = (n["yuvalar"] as? JDizi)?.ogeler ?: return null
                    if (l.size > Turne.DIZIN_ADET) return null
                    val ogeler = l.map { o ->
                        val oa = Alanlar(o as? JNesne ?: return null)
                        val ad = oa.metin("yuva_adi")?.takeIf(Kodlama::yuvaAdiMi) ?: return null
                        val s = oa.sira() ?: return null
                        if (s >= sira) return null
                        ad to s
                    }
                    if (ogeler.map { it.first }.toSet().size != ogeler.size) return null
                    Dizin(sira, ogeler, n)
                }
                "tazele_iste" -> TazeleIste(sira, n)
                "ayrilma" -> Ayrilma(sira, n)
                else -> Bilinmeyen(sira, tur, n)
            }
        }

        private fun semalar(d: JDeger?): List<String>? {
            val l = (d as? JDizi)?.ogeler ?: return null
            if (l.size > Turne.SEMA_ADET) return null
            return l.map { (it as? JMetin)?.deger?.takeIf(Kodlama::semaAdiMi) ?: return null }
        }

        private fun yuvaListesi(d: JDeger): List<String>? {
            val l = (d as? JDizi)?.ogeler ?: return null
            if (l.isEmpty() || l.size > Turne.SIL_YUVA_ADET) return null
            return l.map { (it as? JMetin)?.deger?.takeIf(Kodlama::yuvaAdiMi) ?: return null }
        }
    }
}
