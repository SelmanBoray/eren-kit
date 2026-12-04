package dev.eren.ajanda.turne

import java.security.GeneralSecurityException
import java.security.ProviderException

/** Zarf açma hata kodları (§6.7, §11). Ağa gitmez; yalnız sayılır. */
enum class AcmaHatasi(val kod: String) {
    YAPI_BOZUK("yapi_bozuk"),
    SURUM_DESTEKLENMIYOR("surum_desteklenmiyor"),
    ALICI_DEGIL("alici_degil"),
    ZAMAN_DISI("zaman_disi"),
    IMZA_GECERSIZ("imza_gecersiz"),
    YINELENEN("yinelenen"),
    GONDEREN_TANIMSIZ("gonderen_tanimsiz"),
    COZULEMEDI("cozulemedi"),
    CERCEVE_BOZUK("cerceve_bozuk"),
    ICERIK_GECERSIZ("icerik_gecersiz"),
    KART_GECERSIZ("kart_gecersiz"),
    TANISMA_GECERSIZ("tanisma_gecersiz"),
}

/**
 * Bu cihazın tanıtan olarak beklediği tanışma (§5): QR'daki `tid`, `sir` ve `son`. `sir` gizlidir: `toString`
 * yazmaz; tanışma kabul edilince çağıran siler ([sil]). Yalnız [canliMi] iken vardır: süresi dolan tanışma her
 * denetimde hiç yokmuş gibidir ve `sir`'ı en geç sonraki zarf açılırken [ZarfAcici] siler.
 */
class BekleyenTanisma(val tid: String, sir: ByteArray, val son: Long) {
    private val sirB = sir.copyOf()

    init {
        require(Kodlama.hex16Mi(tid) && sirB.size == 16 && son in 0..Turne.AZAMI_SAYI)
    }

    internal fun sir(): ByteArray = sirB.copyOf()
    fun sil() = sirB.fill(0)

    /** §5: tanıtanın saatiyle şimdi ≤ `son` + 5 dk (sınır dahil). Ekran yeni QR gösterse de eskisi bu süre canlıdır. */
    fun canliMi(simdiMs: Long): Boolean = simdiMs <= son + Turne.QR_PAYI_MS
    override fun toString() = "BekleyenTanisma($tid, son=$son)"
}

/**
 * Zarfı açanın bağlamı (§6.7). `guvenilenler`: `bekliyor` ya da `bagli` gönderenlerin kartları; `islenmis`:
 * bu gönderenden bu `zarf_id` daha önce başarıyla işlendi mi.
 */
class AcmaBaglami internal constructor(
    val kendiBagId: String,
    internal val kutu: KutuAnahtari,
    val guvenilenler: Map<String, Kart>,
    val bekleyenTanismalar: List<BekleyenTanisma>,
    val islenmis: (gonderen: String, zarfId: String) -> Boolean,
    val simdiMs: Long,
) {
    override fun toString() = "AcmaBaglami($kendiBagId, ${guvenilenler.size} güvenilen, ${bekleyenTanismalar.size} bekleyen)"
}

sealed class AcmaSonucu {
    /**
     * 1-16 geçti. Çağıran içeriği durum makinesine verir ve `zarf_id`'yi aynı kalıcı işlemde "işlenmiş" yazar (§6.7);
     * başarısız sonuçta yazmaz. `tanisma` ise [tanisma] doludur (kart doğrulanmış, bekleyen tanışma eşleşmiş).
     */
    class Acildi internal constructor(
        val gonderen: String,
        val zarfId: String,
        val olusmaMs: Long,
        val icerik: Icerik,
        val tanisma: TanismaKaniti?,
    ) : AcmaSonucu() {
        override fun toString() = "Acildi($gonderen, $zarfId, $icerik)"
    }

    class Hata(val kod: AcmaHatasi) : AcmaSonucu() {
        override fun toString() = "Hata(${kod.kod})"
    }

    /**
     * Zarf hatası değil, bu cihazın arızası (§6.7 "Alıcının kendi anahtar işlemi başarısız olursa"): kutu özel
     * anahtarıyla ECDH (Keystore, sarma anahtarı) düştü. `enc`'in eğri denetimi ondan önce geçmiştir, bozuk nokta
     * buraya düşmez ([AcmaHatasi.COZULEMEDI]). Çağıran zarfı **tüketmez** ve işlenmiş yazmaz, hiçbir kod saymaz,
     * `kutu`'yu orada bırakır (imleç bu zarfın öncesinde durur) ve yeniden bağlanma beklemesiyle yeniden dener.
     * `kalici` ise anahtar kalıcı olarak kullanılamaz (Android `KeyPermanentlyInvalidatedException`, anahtar yok):
     * kimlik kaybolmuştur, [KimlikDeposu.sifirla] ile yeniden üretilir (yeni `bag_id`, bağlar yeniden kurulur).
     */
    class AnahtarArizasi internal constructor(val kalici: Boolean) : AcmaSonucu() {
        override fun toString() = "AnahtarArizasi(kalici=$kalici)"
    }
}

/**
 * Tanışma denetimlerinden (13-16) geçmiş `tanisma`: katılanın doğrulanmış kartı ve eşleşen bekleyen tanışma.
 * Gönderen zaten güvenilense (yeniden tanışma) [kart]'ın imza açığı güvenilen kartınkiyle bayt bayt aynıdır (adım 14);
 * çağıran güvenilen kartı [kart] ile **değiştirir** (`kutu_acik`, `etiket`, `olusma_ms`, `platform` yenisinden) ve
 * durum makinesi ([AliciDurumu]) gönderenin durumunu ilk tanışmadaki gibi kurar (§8).
 */
class TanismaKaniti internal constructor(val kart: Kart, val bekleyen: BekleyenTanisma, val semalar: List<String>) {
    override fun toString() = "TanismaKaniti(${kart.bagId})"
}

internal object ZarfMetinleri {
    fun info(gonderen: String, alici: String, zarfId: String, olusmaMs: Long): String =
        Kodlama.satirlar(Turne.ONEK_ZARF_INFO, gonderen, alici, zarfId, olusmaMs.toString())

    fun imza(gonderen: String, alici: String, zarfId: String, olusmaMs: Long, enc: String, sifreliOzetHex: String): String =
        Kodlama.satirlar(Turne.ONEK_ZARF_IMZA, gonderen, alici, zarfId, olusmaMs.toString(), enc, sifreliOzetHex)

    fun kanit(tid: String, tanitan: String, katilan: String): String = Kodlama.satirlar(Turne.ONEK_TANISMA, tid, tanitan, katilan)
    fun yuva(alici: String, yuvaAdi: String): String = Kodlama.satirlar(Turne.ONEK_YUVA, alici, yuvaAdi)
}

/** Yuva kimliği (§6.6): gönderenin gizli tuzuyla; aracı yuva adını göremez. */
internal fun yuvaKimligi(tuz: ByteArray, alici: String, yuvaAdi: String): String =
    Kodlama.hexYaz(Kodlama.hmac(tuz, Kodlama.utf8(ZarfMetinleri.yuva(alici, yuvaAdi)))).substring(0, 32)

/** Yuva adı kuralı: görünümde kendi alanı, `tanisma` ve `gorunum_sil`'de `tek/<zarf_id>`, ötekilerde `tur`. */
internal fun icerikYuvaAdi(tur: String, gorunumYuvasi: String?, zarfId: String): String = when {
    tur == "gorunum" && gorunumYuvasi != null -> gorunumYuvasi
    tur == "tanisma" || tur == "gorunum_sil" -> "tek/$zarfId"
    else -> tur
}

/** Tanışma kanıtı (§5): HMAC-SHA256(sir, "eren-turne-tanisma-v1\n" + tid + "\n" + tanitan + "\n" + katilan). */
internal fun kanitHesapla(sir: ByteArray, tid: String, tanitan: String, katilan: String): ByteArray =
    Kodlama.hmac(sir, Kodlama.utf8(ZarfMetinleri.kanit(tid, tanitan, katilan)))

/** Zarfın şemadan geçmiş hâli (§6.1, katı). */
internal class ZarfHam(
    val gonderen: String,
    val alici: String,
    val zarfId: String,
    val olusmaMs: Long,
    val encMetni: String,
    val enc: ByteArray,
    val sifreli: ByteArray,
    val imza: ByteArray,
) {
    fun imzaMetni(): ByteArray = Kodlama.utf8(
        ZarfMetinleri.imza(gonderen, alici, zarfId, olusmaMs, encMetni, Kodlama.hexYaz(Kodlama.sha256(sifreli))),
    )

    companion object {
        private val ALANLAR = setOf("v", "gonderen", "alici", "zarf_id", "olusma_ms", "enc", "sifreli", "imza")

        /** Adım 1-3: boy, JSON nesnesi, sürüm, katı şema. */
        fun coz(ham: String): Pair<ZarfHam?, AcmaHatasi?> {
            if (ham.length > Turne.ZARF_METIN_AZAMI) return null to AcmaHatasi.YAPI_BOZUK
            val n = TurneJson.oku(ham) as? JNesne ?: return null to AcmaHatasi.YAPI_BOZUK
            val v = n["v"]
            if (v is JSayi && v.yazim != "1") return null to AcmaHatasi.SURUM_DESTEKLENMIYOR
            val a = Alanlar(n)
            val bozuk = null to AcmaHatasi.YAPI_BOZUK
            if (!a.yalniz(ALANLAR) || !a.surumBir()) return bozuk
            val gonderen = a.bagId("gonderen") ?: return bozuk
            val alici = a.bagId("alici") ?: return bozuk
            val zarfId = a.bagId("zarf_id") ?: return bozuk
            val olusma = a.tam("olusma_ms") ?: return bozuk
            val enc = a.ikili("enc", 65, 65)?.takeIf { it[0] == 0x04.toByte() } ?: return bozuk
            val sifreli = a.ikili("sifreli", Turne.SIFRELI_EN_AZ, Turne.SIFRELI_AZAMI)
                ?.takeIf { (it.size - Turne.ETIKET_BAYT) % Turne.BLOK == 0 } ?: return bozuk
            val imza = a.ikili("imza", Turne.IMZA_DER_EN_AZ, Turne.IMZA_DER_AZAMI)?.takeIf { it[0] == 0x30.toByte() } ?: return bozuk
            if (gonderen == alici) return bozuk
            return ZarfHam(gonderen, alici, zarfId, olusma, a.metin("enc")!!, enc, sifreli, imza) to null
        }
    }
}

/**
 * Zarfı açma (§6.7), tablodaki sırayla; ilk tutmayan adım kodu verir. Sıra bir güvenlik özelliğidir: kutu anahtarı
 * (adım 9) yalnız 1-8 geçince kullanılır, böylece imzasız ya da yinelenen bir zarf şifre çözmeye ulaşıp bir kâhin
 * olamaz. Hiçbir hata zarfı "işlenmiş" yapmaz (çağıranın işi; [AcmaSonucu.Acildi]).
 *
 * Bağlamdaki bekleyen tanışmalardan yalnız canlı olanlar ([BekleyenTanisma.canliMi]) sayılır; süresi dolanların
 * `sir`'ı burada silinir. Kutu anahtarının kendisi düşerse [AcmaSonucu.AnahtarArizasi] döner (atmaz): o zarf
 * tüketilmemelidir.
 */
object ZarfAcici {
    fun ac(ham: String, b: AcmaBaglami): AcmaSonucu {
        // 1-3
        val (z, kod) = ZarfHam.coz(ham)
        if (z == null) return AcmaSonucu.Hata(kod!!)
        // 4
        if (z.alici != b.kendiBagId) return hata(AcmaHatasi.ALICI_DEGIL)
        // 5
        if (z.olusmaMs > b.simdiMs + Turne.ILERI_MS || z.olusmaMs < b.simdiMs - Turne.GERI_MS) return hata(AcmaHatasi.ZAMAN_DISI)
        val imzaMetni = z.imzaMetni()
        // §5: süresi dolan tanışma hiç yokmuş gibidir (adım 8 ve 16); sırrı en geç şimdi silinir.
        val canli = b.bekleyenTanismalar.filter { it.canliMi(b.simdiMs) }
        for (t in b.bekleyenTanismalar) if (!t.canliMi(b.simdiMs)) t.sil()
        val kart = b.guvenilenler[z.gonderen]?.takeIf { it.bagId == z.gonderen }
        if (kart != null) {
            // 6, 7
            if (!Ecdsa.dogrula(kart.imzaAcik(), imzaMetni, z.imza)) return hata(AcmaHatasi.IMZA_GECERSIZ)
            if (b.islenmis(z.gonderen, z.zarfId)) return hata(AcmaHatasi.YINELENEN)
        } else if (canli.isEmpty()) {
            // 8: açmadan, özel anahtara dokunmadan
            return hata(AcmaHatasi.GONDEREN_TANIMSIZ)
        }
        // 9
        val info = Kodlama.utf8(ZarfMetinleri.info(z.gonderen, z.alici, z.zarfId, z.olusmaMs))
        // Eğri dışı `enc` anahtar işleminden önce düşer (Hpke.ac); sonrasında atan her şey bu cihazın arızasıdır.
        val acik = try {
            Hpke.ac(b.kutu, z.enc, info, ByteArray(0), z.sifreli)
        } catch (e: GeneralSecurityException) {
            return AcmaSonucu.AnahtarArizasi(kutuArizasiKaliciMi(e))
        } catch (e: ProviderException) {
            return AcmaSonucu.AnahtarArizasi(kutuArizasiKaliciMi(e))
        }
        val pt = acik?.first ?: return hata(AcmaHatasi.COZULEMEDI)
        // 10
        val j = Cerceve.coz(pt) ?: return hata(AcmaHatasi.CERCEVE_BOZUK)
        pt.fill(0)
        // 11
        val icerik = Icerik.coz(j) ?: return hata(AcmaHatasi.ICERIK_GECERSIZ)
        // 12
        if (kart == null && icerik !is Icerik.Tanisma) return hata(AcmaHatasi.GONDEREN_TANIMSIZ)
        var kanit: TanismaKaniti? = null
        if (icerik is Icerik.Tanisma) {
            // 13
            val tk = icerik.kart.dogrula() ?: return hata(AcmaHatasi.KART_GECERSIZ)
            // 14: bag_id 128 bittir; güvenilen kimlik ancak aynı imza açığıyla yenilenir (çarpışma ~2^64 deneme).
            if (tk.bagId != z.gonderen) return hata(AcmaHatasi.TANISMA_GECERSIZ)
            if (kart != null && !Kodlama.esit(tk.imzaAcik(), kart.imzaAcik())) return hata(AcmaHatasi.TANISMA_GECERSIZ)
            // 15
            if (kart == null && !Ecdsa.dogrula(tk.imzaAcik(), imzaMetni, z.imza)) return hata(AcmaHatasi.IMZA_GECERSIZ)
            // 16
            val t = canli.firstOrNull { it.tid == icerik.tid } ?: return hata(AcmaHatasi.TANISMA_GECERSIZ)
            val sir = t.sir()
            val beklenen = kanitHesapla(sir, t.tid, b.kendiBagId, z.gonderen)
            sir.fill(0)
            if (!Kodlama.esit(beklenen, icerik.kanit)) return hata(AcmaHatasi.TANISMA_GECERSIZ)
            kanit = TanismaKaniti(tk, t, icerik.semalar)
        }
        return AcmaSonucu.Acildi(z.gonderen, z.zarfId, z.olusmaMs, icerik, kanit)
    }

    private fun hata(k: AcmaHatasi) = AcmaSonucu.Hata(k)
}

/** Kapatılmış, imzalı zarf: giden kuyruğa olduğu gibi yazılır; yeniden yollama aynı baytlardır (§6.2). */
class GidenZarf internal constructor(
    val zarfId: String,
    val alici: String,
    val sira: Long,
    val tur: String,
    /** Aracının gördüğü yuva kimliği (§6.6). */
    val yuva: String,
    val olusmaMs: Long,
    /** Zarfın JSON metni. */
    val metin: String,
) {
    override fun toString() = "GidenZarf($tur → $alici, sira=$sira, ${metin.length} karakter)"
}

/** Gönderenin kimliği (bağ imza anahtarı + bag_id). */
internal object ZarfKapatici {
    /**
     * §6.4 adım 2-4'ün saf kısmı: `j` çerçevelenir, alıcının kutu açığına HPKE ile kapatılır, imzalanır. Erişimi
     * `:turne` modülü içidir: dışarıdan zarf yalnız [TurneGonderici] ile, onay kapısından geçerek kapatılır.
     */
    fun kapat(
        gonderen: String,
        imza: BagImzaAnahtari,
        alici: Kart,
        j: ByteArray,
        zarfId: String,
        olusmaMs: Long,
        gecici: GeciciAnahtar,
    ): String {
        require(Kodlama.bagIdMi(zarfId) && gonderen != alici.bagId && olusmaMs in 0..Turne.AZAMI_SAYI)
        val p = requireNotNull(Cerceve.kur(j)) { "içerik çerçeveye sığmıyor" }
        val info = Kodlama.utf8(ZarfMetinleri.info(gonderen, alici.bagId, zarfId, olusmaMs))
        val k = Hpke.kapat(alici.kutuAcik(), info, ByteArray(0), p, gecici)
        p.fill(0)
        val enc = Kodlama.base64Yaz(k.enc)
        val imzaMetni = ZarfMetinleri.imza(gonderen, alici.bagId, zarfId, olusmaMs, enc, Kodlama.hexYaz(Kodlama.sha256(k.ct)))
        val s = imza.imzala(Kodlama.utf8(imzaMetni))
        return TurneJson.yaz(
            TurneJson.nesne(
                "v" to JSayi("1"),
                "gonderen" to JMetin(gonderen),
                "alici" to JMetin(alici.bagId),
                "zarf_id" to JMetin(zarfId),
                "olusma_ms" to TurneJson.sayi(olusmaMs),
                "enc" to JMetin(enc),
                "sifreli" to JMetin(Kodlama.base64Yaz(k.ct)),
                "imza" to JMetin(Kodlama.base64Yaz(s)),
            ),
        )
    }
}
