package dev.eren.ajanda.gozlem

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Süreç içi sahte `/gozlem` servisi: GOZLEM.md'yi servis tarafından konuşur (kimlik, imleç ve teslim, günlük
 * kimliği, ayar, sil, hatalar). Her yukarı çerçeveyi [GozlemYukariDenetci]'den geçirir ve [gelenler]'e yazar;
 * uymayan çerçeve servisteki gibi `gecersiz_mesaj` + kapanış alır ve [gecersizler]'e düşer (test bunun boş
 * kaldığını sınar). [acici] istemcinin soketi olur; [isle] gerçek soket testinde de aynı mantıkla kullanılır.
 *
 * Sürümler (GOZLEM.md "Sürümler"): [surumler] servisin kabul ettikleri (`setOf(1L)`: siteleri bilmeyen eski servis).
 * Sürüm 1 bağlantısına `pc_ziyaret`/`pc_arama` yollanmaz, imleç onları geçer ama teslim onayı taşınamayan ilk kaydın
 * önünde durur; bütün tipleri taşıyan bağlantının ilk `iste`'si teslim noktasının ötesindeyse oradan okur, onaylamaz.
 */
class SahteGozlemServisi(private val cihazAcik: PublicKey, var cihazId: String = "aj-1") {
    val pcAnahtari: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val pcAcikDer: ByteArray get() = pcAnahtari.public.encoded

    // ---- günlük
    var gunlukId: String? = "0f1e2d3c4b5a6978"
    /** Sıralı kayıtlar (sıra, kayıt); sıra boşluklu verilebilir. */
    val kayitlar = ArrayList<Pair<Long, UzakKayit>>()
    var sonSira = 0L
    /** Teslim alınmış son sıra (telefonun onayladığı). */
    var teslim = 0L
    var pcAcik = false
    var basliklar = true
    var siteler = false
    var surumler: Set<Long> = setOf(1L, 2L)
    var saatMs = 1_790_001_500_000L

    /** Servisin şemaya uymadığı için atladığı kayıtların sıraları (yollanmaz, imleç geçer). */
    val atlanan = HashSet<Long>()

    // ---- arıza
    var erisilemez = false
    var yolYok = false
    /** `hello`'ya bu hatayla yanıt (kimlikten önceki retler). */
    var helloHatasi: GozlemKanalHatasi? = null
    /** `iste`'ye bu hatayla yanıt. */
    var isteHatasi: GozlemKanalHatasi? = null
    var bozukPcImzasi = false
    /** Bu kadar `parca` yolladıktan sonraki `iste`'de bağlantı kopar. */
    var kopmaParcadan: Int? = null
    /** `iste`'ye yanıt verilmez (zaman aşımı). */
    var susIste = false
    /** Aşağıya ham çerçeve (şemaya uymayan, sürüm 2...) yolla: `iste` yanıtı yerine. */
    var hamIsteYaniti: String? = null
    var kapanisKodu1002 = false
    /** Her `iste`'den önce çağrılır (sıra no 1'den). */
    var isteOncesi: ((Int) -> Unit)? = null

    // ---- gözlem
    val gelenler = ArrayList<String>()
    val gecersizler = ArrayList<String>()
    val adresler = ArrayList<String>()
    val kapanislar = ArrayList<Int>()
    var parcaSayisi = 0

    /** [kayit]'ı yeni sırayla yazar ([bosluk] kadar sıra atlanır). */
    fun yaz(kayit: UzakKayit, bosluk: Long = 0) {
        sonSira += 1 + bosluk
        kayitlar += sonSira to kayit
    }

    /** Teslim alınanları siler (PC'nin teslimden 7 gün sonraki silmesi). */
    fun teslimEdilenleriSil() {
        kayitlar.removeAll { it.first <= teslim }
    }

    /** Durum dosyası kayboldu: yeni kimlik, sıralar baştan; diskte duran kayıtlar kalır (GOZLEM.md). */
    fun kimlikDegistir(yeni: String) {
        gunlukId = yeni
        val eski = kayitlar.map { it.second }
        kayitlar.clear()
        sonSira = 0
        teslim = 0
        eski.forEach { yaz(it) }
    }

    private var bastan = false

    /**
     * PC'nin sayacı telefonun imlecinin gerisinde kaldı (durum dosyası yedekten geri yüklendi): sıradaki `iste`
     * kimliği tutsa da onaylanmaz, kayıtlar aynı sıralarıyla baştan gelir (GOZLEM.md "İmleç ve teslim"). Bir kez.
     */
    fun bastanYolla() {
        bastan = true
    }

    sealed interface Yanit {
        data class Metin(val m: String) : Yanit
        data class Kapat(val kod: Int) : Yanit
        data object Kop : Yanit
        data object Sus : Yanit
    }

    /** Bir bağlantının servis ucu. */
    inner class Oturum {
        private var asama = 0
        private var clientNonce = ""
        private var serverNonce = ""
        private var istenen = 0
        /** Bağlantının sürümü (`hello.v`); ondan önce servisin en yenisi. */
        var surum = surumler.max()
            private set

        fun isle(metin: String): List<Yanit> {
            gelenler += metin
            val d = GozlemYukariDenetci.denetle(metin, if (asama == 0) null else surum)
            if (d is Cozum.Hatali && d.hata == CozumHatasi.PROTOKOL_UYUMSUZ) return hata(GozlemKanalHatasi.PROTOKOL_UYUMSUZ, 1002)
            if (d !is Cozum.Tamam) {
                gecersizler += metin
                return hata(GozlemKanalHatasi.GECERSIZ_MESAJ)
            }
            @Suppress("UNCHECKED_CAST")
            val m = KanalJson.oku(metin) as Map<String, Any?>
            return when (m["type"]) {
                "hello" -> {
                    if (asama != 0) return hata(GozlemKanalHatasi.YETKISIZ)
                    // Kabul edilmeyen sürüm: ret servisin en yeni sürümüyle (hello'nun sürümünü bilmeyen eski servis).
                    if (m["v"] as Long !in surumler) return hata(GozlemKanalHatasi.PROTOKOL_UYUMSUZ, 1002)
                    surum = m["v"] as Long
                    helloHatasi?.let { return hata(it) }
                    if (m["device_id"] != cihazId) return hata(GozlemKanalHatasi.CIHAZ_BILINMIYOR)
                    clientNonce = m["client_nonce"] as String
                    serverNonce = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
                    val metinPc = GozlemKanali.imzaMetni(GozlemKanali.Rol.PC, cihazId, clientNonce, if (bozukPcImzasi) "baska" else serverNonce)
                    asama = 1
                    listOf(yolla(linkedMapOf("v" to surum, "type" to "auth_challenge", "server_nonce" to serverNonce, "server_signature" to imzala(metinPc))))
                }
                "auth_response" -> {
                    if (asama != 1) return hata(GozlemKanalHatasi.YETKISIZ)
                    val metinTel = GozlemKanali.imzaMetni(GozlemKanali.Rol.TELEFON, cihazId, clientNonce, serverNonce)
                    val dogru = Signature.getInstance("SHA256withECDSA").run {
                        initVerify(cihazAcik)
                        update(metinTel.toByteArray(Charsets.UTF_8))
                        verify(Base64.getDecoder().decode(m["signature"] as String))
                    }
                    if (!dogru) return hata(GozlemKanalHatasi.IMZA_GECERSIZ)
                    asama = 2
                    listOf(yolla(linkedMapOf("v" to surum, "type" to "welcome", "gunluk_id" to gunlukId, "son_sira" to sonSira, "server_time_ms" to saatMs, "kaynaklar" to kaynaklar())))
                }
                "iste" -> {
                    if (asama != 2) return hata(GozlemKanalHatasi.YETKISIZ)
                    istenen++
                    isteOncesi?.invoke(istenen)
                    if (kopmaParcadan != null && parcaSayisi >= kopmaParcadan!!) return listOf(Yanit.Kop)
                    if (susIste) return listOf(Yanit.Sus)
                    if (kapanisKodu1002) return listOf(Yanit.Kapat(1002))
                    hamIsteYaniti?.let { return listOf(Yanit.Metin(it)) }
                    isteHatasi?.let { return hata(it) }
                    val id = m["gunluk_id"] as String?
                    val sonra = m["sonra_sira"] as Long
                    val azami = (m["azami"] as Long?)?.toInt() ?: GozlemKanali.PARCA_ADET
                    // Kimlik tutmuyor ya da imleç PC'nin son sırasını aşıyor: onay yok, baştan (23aec49).
                    val gecerli = !bastan && id != null && id == gunlukId && sonra <= sonSira
                    bastan = false
                    val enYeni = surum >= 2
                    val etkin = when {
                        !gecerli -> 0L
                        // Bütün tipleri taşıyan bağlantının ilk iste'si teslim noktasının ötesinde: oradan, onaysız.
                        enYeni && istenen == 1 && sonra > teslim -> teslim
                        else -> sonra.also {
                            // Taşınamayan kayıt teslim alınmış sayılmaz: onay ilk taşınamayanın önünde durur.
                            val ilkTasinamayan = if (surum < 2) kayitlar.filter { k -> k.first > teslim && yalnizV2(k.second) }.minOfOrNull { k -> k.first } else null
                            teslim = maxOf(teslim, ilkTasinamayan?.let { t -> minOf(it, t - 1) } ?: it)
                        }
                    }
                    if (gunlukId == null) {
                        return listOf(parca(emptyList(), 0, false))
                    }
                    val kalan = kayitlar.filter { it.first > etkin }
                    val okunan = kalan.take(azami)
                    // Şemaya uymayan (atlanan) kayıt ve bu sürümün taşıyamadığı kayıt yollanmaz ama imleç onu da geçer.
                    val secilen = okunan.filter { it.first !in atlanan && (surum >= 2 || !yalnizV2(it.second)) }
                    parcaSayisi++
                    listOf(parca(secilen, maxOf(etkin, okunan.lastOrNull()?.first ?: etkin), kalan.size > okunan.size))
                }
                "ayar" -> {
                    if (asama != 2) return hata(GozlemKanalHatasi.YETKISIZ)
                    pcAcik = m["acik"] as Boolean
                    (m["basliklar"] as Boolean?)?.let { basliklar = it }
                    (m["siteler"] as Boolean?)?.let { siteler = it }
                    listOf(yolla(linkedMapOf("v" to surum, "type" to "tamam", "islem" to "ayar", "kaynaklar" to kaynaklar())))
                }
                "sil" -> {
                    if (asama != 2) return hata(GozlemKanalHatasi.YETKISIZ)
                    // `pc` site ve arama kayıtlarını da kapsar (GOZLEM.md "Silme").
                    if (m["kaynak"] == "pc") kayitlar.removeAll { PcDefteri.pcKaydiMi(it.second) || yalnizV2(it.second) } else kayitlar.clear()
                    listOf(yolla(linkedMapOf("v" to surum, "type" to "tamam", "islem" to "sil", "kaynaklar" to kaynaklar())))
                }
                else -> hata(GozlemKanalHatasi.GECERSIZ_MESAJ)
            }
        }

        private fun parca(l: List<Pair<Long, UzakKayit>>, son: Long, devami: Boolean): Yanit {
            val kayitlarJson = l.map { (sira, k) -> LinkedHashMap<String, Any?>(k.alanlar()).apply { put("sira", sira) } }
            return yolla(linkedMapOf("v" to surum, "type" to "parca", "gunluk_id" to gunlukId, "kayitlar" to kayitlarJson, "son_sira" to son, "devami" to devami))
        }

        private fun kaynaklar() = listOf(
            linkedMapOf<String, Any?>("kaynak" to "pc", "acik" to pcAcik, "basliklar" to basliklar).apply { if (surum >= 2) put("siteler", siteler) },
        )

        private fun hata(k: GozlemKanalHatasi, kapanis: Int = 1008) =
            listOf(yolla(linkedMapOf("v" to surum, "type" to "error", "code" to k.kod)), Yanit.Kapat(kapanis))

        private fun yolla(m: Map<String, Any?>): Yanit {
            val metin = KanalJson.yaz(m)
            // Servis de yollamadan önce aşağı şemayla (bağlantının sürümüyle) denetler.
            check(GozlemCozucu.asagi(metin, surum) is Cozum.Tamam) { "sahte servis şemaya uymayan çerçeve üretti: $metin" }
            return Yanit.Metin(metin)
        }
    }

    private fun yalnizV2(k: UzakKayit) = k is PcZiyareti || k is PcAramasi

    private fun imzala(metin: String): String = Signature.getInstance("SHA256withECDSA").run {
        initSign(pcAnahtari.private)
        update(metin.toByteArray(Charsets.UTF_8))
        Base64.getEncoder().encodeToString(sign())
    }

    /** İstemcinin soket açıcısı: yanıtlar eşzamanlı, [gonder]'in içinde gelir. */
    val acici = GozlemSoketAcici { adres, d ->
        adresler += adres
        val oturum = Oturum()
        var acik = true
        when {
            erisilemez -> d.kapandi(SoketKapanisi.Hata).also { acik = false }
            yolYok -> d.kapandi(SoketKapanisi.YolYok).also { acik = false }
            else -> d.acildi()
        }
        object : GozlemSoketi {
            override fun gonder(metin: String): Boolean {
                if (!acik) return false
                for (y in oturum.isle(metin)) {
                    when (y) {
                        is Yanit.Metin -> d.mesaj(y.m)
                        is Yanit.Kapat -> {
                            acik = false
                            d.kapandi(SoketKapanisi.Kapanis(y.kod))
                        }
                        Yanit.Kop -> {
                            acik = false
                            d.kapandi(SoketKapanisi.Hata)
                        }
                        Yanit.Sus -> Unit
                    }
                }
                return true
            }

            override fun kapat(kod: Int) {
                if (acik) kapanislar += kod
                acik = false
            }

            override fun iptal() {
                acik = false
            }
        }
    }
}

/** Testin cihazı: yazılım P-256 anahtarı, eşleşme ve PC anahtarı ayarlanabilir. */
class SahteKimlik(var deviceId: String = "aj-1") : PcKimligi {
    val anahtar: KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    var eslesti = true
    var pcAcik: ByteArray? = null
    var host = "100.64.0.7"
    var port = 8787

    override fun eslesme(): PcEslesmesi? = if (eslesti) PcEslesmesi(deviceId, host, port, pcAcik) else null

    override fun imzala(veri: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(anahtar.private)
        update(veri)
        sign()
    }

    override fun rastgele(uzunluk: Int): ByteArray = ByteArray(uzunluk).also { SecureRandom().nextBytes(it) }
}
