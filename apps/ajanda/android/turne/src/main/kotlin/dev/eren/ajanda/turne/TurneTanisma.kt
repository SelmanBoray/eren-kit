package dev.eren.ajanda.turne

import java.security.SecureRandom

/** Güvenlik kodu (§4): 8 hane, "1234 5678" biçiminde gösterilir. */
class GuvenlikKodu internal constructor(val kod: String) {
    val gosterim: String get() = kod.substring(0, 4) + " " + kod.substring(4)
    override fun equals(other: Any?) = other is GuvenlikKodu && other.kod == kod
    override fun hashCode() = kod.hashCode()
    override fun toString() = "GuvenlikKodu($gosterim)"

    companion object {
        /** Roller sabit (önce tanıtan); `n` `tanisma_tamam`'daki base64 metni. */
        internal fun hesapla(tanitan: String, katilan: String, tid: String, n: String): GuvenlikKodu {
            val s = Kodlama.sha256(Kodlama.utf8(Kodlama.satirlar(Turne.ONEK_SAS, tanitan, katilan, tid, n)))
            val u = ((s[0].toLong() and 0xff) shl 24) or ((s[1].toLong() and 0xff) shl 16) or
                ((s[2].toLong() and 0xff) shl 8) or (s[3].toLong() and 0xff)
            return GuvenlikKodu((u % 100_000_000L).toString().padStart(8, '0'))
        }
    }
}

internal enum class QrHatasi(val kod: String) {
    QR_TANIMSIZ("qr_tanimsiz"),
    QR_SURUM("qr_surum"),
    QR_SURESI_DOLDU("qr_suresi_doldu"),
    QR_SAAT_UYUSMUYOR("qr_saat_uyusmuyor"),
    QR_BASKA_PC("qr_baska_pc"),
    KART_GECERSIZ("kart_gecersiz"),
    KENDI_KARTI("kendi_karti"),
}

internal sealed class QrSonucu {
    /** Geçerli QR: güvenlik kodu burada YOKTUR (tanıtanın `n`'iyle `tanisma_tamam` gelince hesaplanır). */
    class Gecerli internal constructor(val tanitan: Kart, val tid: String, internal val sir: ByteArray, val son: Long) : QrSonucu() {
        /**
         * §5: kullanıcı "bağlan"ı onayladığı anda 4. adım kendi saatiyle yeniden denetlenir (onay ekranında beklemiş
         * olabilir). Tutmazsa [QrHatasi.QR_SURESI_DOLDU]: hiçbir şey yazılmaz ve yollanmaz. Tutarsa `null`.
         */
        fun onayAnindaDenetle(simdiMs: Long): QrHatasi? = if (son < simdiMs - Turne.QR_PAYI_MS) QrHatasi.QR_SURESI_DOLDU else null

        override fun toString() = "Gecerli(${tanitan.bagId}, $tid)"
    }

    class Hata(val kod: QrHatasi) : QrSonucu() {
        override fun toString() = "Hata(${kod.kod})"
    }
}

/**
 * Güvenlik kodunun girdileri (§4 "Saklanır, sonradan yeniden gösterilir"): bu cihazın o bağdaki rolü, `tid` ve `n`.
 * Bağ kurulunca (tanıtanda `tanisma_tamam` yollanınca, katılanda uygulanınca) bağla birlikte saklanır; Turne durumunun
 * parçasıdır, **yedeğe girmez** (`noBackupFilesDir`). Gizli değildir. "Güvenlik kodu" menüsü kodu [kod] ile yeniden
 * hesaplar. Yeniden tanışma girdileri yenisiyle değiştirir; bağ silinince silinir.
 */
class GuvenlikKoduGirdileri internal constructor(val rol: Rol, val tid: String, val n: String) {
    enum class Rol(val kod: String) { TANITAN("tanitan"), KATILAN("katilan") }

    init {
        require(Kodlama.hex16Mi(tid) && Kodlama.base64Coz(n, 16)?.size == 16)
    }

    /** Kodu yeniden hesaplar: roller sabittir (önce tanıtan), `karsi` bağdaki öteki cihazın `bag_id`'si. */
    fun kod(kendiBagId: String, karsiBagId: String): GuvenlikKodu = when (rol) {
        Rol.TANITAN -> GuvenlikKodu.hesapla(kendiBagId, karsiBagId, tid, n)
        Rol.KATILAN -> GuvenlikKodu.hesapla(karsiBagId, kendiBagId, tid, n)
    }

    /** Kalıcı biçim (yerel; sözleşmede yeri yoktur). */
    fun json(): JNesne = TurneJson.nesne("rol" to JMetin(rol.kod), "tid" to JMetin(tid), "n" to JMetin(n))

    override fun equals(other: Any?) = other is GuvenlikKoduGirdileri && other.rol == rol && other.tid == tid && other.n == n
    override fun hashCode() = tid.hashCode()
    override fun toString() = "GuvenlikKoduGirdileri(${rol.kod}, $tid)"

    companion object {
        /** Katılan (iPad) rolü: uygulanan `tanisma_tamam`'dan. */
        fun katilan(tamam: Icerik.TanismaTamam): GuvenlikKoduGirdileri = GuvenlikKoduGirdileri(Rol.KATILAN, tamam.tid, tamam.n)

        /** Kalıcı biçimden; uymazsa `null`. */
        fun coz(d: JDeger?): GuvenlikKoduGirdileri? {
            val a = Alanlar(d as? JNesne ?: return null)
            if (!a.yalniz(setOf("rol", "tid", "n"))) return null
            val rol = Rol.entries.firstOrNull { it.kod == a.metin("rol") } ?: return null
            return GuvenlikKoduGirdileri(rol, a.hex16("tid") ?: return null, a.metin("n")?.takeIf { a.ikili("n", 16, 16) != null } ?: return null)
        }
    }
}

/** Tanıtanın (telefon) ürettiği QR: gösterilecek metin ve kalıcı tutulacak bekleyen tanışma. */
class QrTanitimi internal constructor(val metin: String, val bekleyen: BekleyenTanisma) {
    override fun toString() = "QrTanitimi(${bekleyen.tid})"
}

/** Tanışma (§5). Telefon tanıtandır: QR üretir, `tanisma`'yı kabul eder, kodu onaylatır. */
object Tanisma {
    private val QR_ALANLARI = setOf("t", "v", "tid", "sir", "son", "pc", "kart")

    /** Eşleşilen PC'nin parmak izi ([qrUret]'in `pcParmakIzi`'si): SPKI'sinin SHA-256'sının ilk 16 baytı, hex. */
    fun pcParmakIzi(spki: ByteArray): String = Kodlama.bagId(spki)

    /** Tanıtanın QR'ı. `pcParmakIzi`: eşleşilen PC'nin SPKI'sinden ([pcParmakIzi]). */
    fun qrUret(kendiKarti: Kart, pcParmakIzi: String, simdiMs: Long, rastgele: SecureRandom): QrTanitimi {
        require(Kodlama.bagIdMi(pcParmakIzi)) { "PC parmak izi 32 hex değil" }
        val tidB = ByteArray(8).also(rastgele::nextBytes)
        val sir = ByteArray(16).also(rastgele::nextBytes)
        val son = simdiMs + Turne.TANISMA_MS
        val metin = TurneJson.yaz(
            TurneJson.nesne(
                "t" to JMetin(Turne.QR_TURU),
                "v" to JSayi("1"),
                "tid" to JMetin(Kodlama.hexYaz(tidB)),
                "sir" to JMetin(Kodlama.base64Yaz(sir)),
                "son" to TurneJson.sayi(son),
                "pc" to JMetin(pcParmakIzi),
                "kart" to kendiKarti.json(),
            ),
        )
        check(Kodlama.utf8(metin).size <= Turne.QR_BAYT) { "QR 1 200 baytı aşıyor (etiket çok uzun)" }
        val bekleyen = BekleyenTanisma(Kodlama.hexYaz(tidB), sir, son)
        sir.fill(0)
        return QrTanitimi(metin, bekleyen)
    }

    /** Katılanın QR okuması (§5, bu sırayla). Telefonda kullanılmaz; sözleşmenin öbür yarısı ve vektörler için. */
    internal fun qrOku(ham: String, simdiMs: Long, kendiBagId: String, kendiPcParmakIzi: String): QrSonucu {
        fun h(k: QrHatasi) = QrSonucu.Hata(k)
        // 1
        if (ham.length > Turne.QR_BAYT || !Kodlama.iyiBicimliMi(ham) || Kodlama.utf8(ham).size > Turne.QR_BAYT) return h(QrHatasi.QR_TANIMSIZ)
        val n = TurneJson.oku(ham) as? JNesne ?: return h(QrHatasi.QR_TANIMSIZ)
        val a = Alanlar(n)
        if (a.metin("t") != Turne.QR_TURU) return h(QrHatasi.QR_TANIMSIZ)
        // 2
        val v = n["v"]
        if (v is JSayi && v.yazim != "1") return h(QrHatasi.QR_SURUM)
        // 3
        if (!a.var_("kart") || !a.yalniz(QR_ALANLARI) || !a.surumBir()) return h(QrHatasi.QR_TANIMSIZ)
        val tid = a.hex16("tid") ?: return h(QrHatasi.QR_TANIMSIZ)
        val sir = a.ikili("sir", 16, 16) ?: return h(QrHatasi.QR_TANIMSIZ)
        val son = a.tam("son") ?: return h(QrHatasi.QR_TANIMSIZ)
        val pc = a.bagId("pc") ?: return h(QrHatasi.QR_TANIMSIZ)
        // 4, 5
        if (son < simdiMs - Turne.QR_PAYI_MS) return h(QrHatasi.QR_SURESI_DOLDU)
        if (son > simdiMs + Turne.QR_ILERI_MS) return h(QrHatasi.QR_SAAT_UYUSMUYOR)
        // 6
        if (pc != kendiPcParmakIzi) return h(QrHatasi.QR_BASKA_PC)
        // 7
        val kart = Kart.coz(n["kart"]) ?: return h(QrHatasi.KART_GECERSIZ)
        // 8
        if (kart.bagId == kendiBagId) return h(QrHatasi.KENDI_KARTI)
        return QrSonucu.Gecerli(kart, tid, sir, son)
    }

    /**
     * Tanıtan, §6.7'den geçmiş bir `tanisma`'yı kabul eder (§5 telefon adım 1-2): `n`'yi seçer, kodu hesaplar.
     * Çağıran `tid`'i tüketir (bekleyenlerden siler), durum makinesine içeriği verir ve [TurneGonderici.tanismaTamam]
     * yollar. Dönen katılan **onaylanmamıştır**: ona sayfa kapatılamaz.
     */
    fun kabulEt(acilan: AcmaSonucu.Acildi, kendiBagId: String, simdiMs: Long, rastgele: SecureRandom): OnaysizKatilan? {
        val t = acilan.tanisma ?: return null
        val ic = acilan.icerik as? Icerik.Tanisma ?: return null
        val n = Kodlama.base64Yaz(ByteArray(16).also(rastgele::nextBytes))
        val kod = GuvenlikKodu.hesapla(kendiBagId, t.kart.bagId, ic.tid, n)
        return OnaysizKatilan(t.kart, ic.tid, n, kod, simdiMs, kendiBagId)
    }
}

/**
 * Geçerli `tanisma` yollamış ama kodu kullanıcı henüz onaylamamış katılan. Ona yalnız `tanisma_tamam` ve `ayrilma`
 * kapatılabilir (§5: "Onaylanmamış bir katılana `tanisma_tamam` ve `ayrilma` dışında hiçbir içerik yollanmaz").
 */
class OnaysizKatilan internal constructor(
    val kart: Kart,
    val tid: String,
    /** Tanıtanın payı (base64); `tanisma_tamam`'da gider. */
    val n: String,
    val kod: GuvenlikKodu,
    val kabulMs: Long,
    /** Kodu hesaplayan tanıtanın (bu cihazın) `bag_id`'si: onay yalnız o kimlikle mühürlenir. */
    internal val tanitan: String,
) {
    /** Güvenlik kodunun girdileri (§4): `tanisma_tamam` yollanınca bağla birlikte saklanır (yedek dışı). */
    val girdiler: GuvenlikKoduGirdileri get() = GuvenlikKoduGirdileri(GuvenlikKoduGirdileri.Rol.TANITAN, tid, n)

    /** Onay penceresi (15 dk) geçti mi; geçtiyse onaylanamaz, `ayrilma` yollanır. */
    fun suresiDolduMu(simdiMs: Long) = simdiMs > kabulMs + Turne.ONAY_BEKLEME_MS

    /**
     * Kullanıcı telefonda "Evet" dedi (kodu iPad'dekiyle karşılaştırdı). Tek geçit budur: modül dışında [OnayliAlici]
     * başka yoldan yalnız bu adımın mühürlü kaydından ([OnayKaydi], [OnayliAlici.yukle]) geri yüklenir. Bu, `:turne`
     * Gradle modülünün sınırında derleyiciyle zorlanır (kurucular `internal`; kanıt: SinirTest). Süre dolmuşsa `null`.
     * `kimlik` kodu hesaplayan tanıtan olmalıdır.
     */
    fun onayla(kimlik: BagKimligi, simdiMs: Long): OnayliAlici? {
        require(kimlik.bagId == tanitan) { "onay başka bir bağ kimliğiyle mühürlenemez" }
        if (suresiDolduMu(simdiMs) || simdiMs < kabulMs) return null
        val ozet = OnayKaydi.kartOzeti(kart)
        val muhur = kimlik.onayMuhru(kart.bagId, ozet, tid, n, simdiMs)
        return OnayliAlici(kart, OnayKaydi(kart.bagId, tid, n, simdiMs, ozet, muhur))
    }

    override fun toString() = "OnaysizKatilan(${kart.bagId}, $tid)"
}

/**
 * Kullanıcı onayının kalıcı kaydı (bağlı cihazlar deposu yazar). Gizli değer içermez; `muhur` bu cihazın bağ
 * kimliğine özgü yerel bir HMAC'tir ([BagKimligi.onayMuhru]): kayıt onaylanan kartın tamamına (kutu açığı dahil) ve o
 * kimliğe bağlıdır. Uydurulmuş ya da elle düzenlenmiş bir kayıt, aynı `bag_id`'li başka bir kart (yeniden tanışmada
 * değişen kutu açığı) ve kimlik sıfırlamasından önceki bir kayıt [OnayliAlici.yukle]'den geçmez. Yerel biçimdir;
 * sözleşmede (VESTIYER.md) yeri yoktur.
 *
 * Modül dışında bir [OnayKaydi] yalnız [OnaysizKatilan.onayla]'dan ya da mührü doğrulanmış bir geri yüklemeden
 * ([OnayliAlici.kayit]) elde edilir: kurucu ve biçim çözücüsü ([coz]) `internal`. Kalıcı depo [json]'u yazar,
 * geri yüklerken metni [OnayliAlici.yukle]'ye verir. Bu sınır yalnız Kotlin derleyicisinindir: yansıtma (reflection)
 * ve Java kaynakları `internal`'ı görmez. Mührün anahtarı (yuva tuzu) API'den açılmaz, ama kimlik dosyasında düz
 * durur: dosyayı okuyup mührü elle hesaplayan uygulama kodunu derleyici durduramaz.
 */
class OnayKaydi internal constructor(
    val katilan: String,
    val tid: String,
    val n: String,
    val onayMs: Long,
    /** hex(SHA-256(onaylanan kartın kablo metni)). */
    val kartOzeti: String,
    muhur: ByteArray,
) {
    private val muhurB = muhur.copyOf()
    internal fun muhur(): ByteArray = muhurB.copyOf()

    fun json(): JNesne = TurneJson.nesne(
        "katilan" to JMetin(katilan), "tid" to JMetin(tid), "n" to JMetin(n), "onay_ms" to TurneJson.sayi(onayMs),
        "kart_ozeti" to JMetin(kartOzeti), "muhur" to JMetin(Kodlama.base64Yaz(muhurB)),
    )

    override fun toString() = "OnayKaydi($katilan, $tid)"

    companion object {
        internal fun kartOzeti(kart: Kart): String = Kodlama.hexYaz(Kodlama.sha256(Kodlama.utf8(kart.metin())))

        /** Yalnız biçim denetimi (mühür denetlenmez), bu yüzden modül içi; mührü [OnayliAlici.yukle] denetler. */
        internal fun coz(d: JDeger?): OnayKaydi? {
            val a = Alanlar(d as? JNesne ?: return null)
            return OnayKaydi(
                a.bagId("katilan") ?: return null,
                a.hex16("tid") ?: return null,
                a.metin("n")?.takeIf { a.ikili("n", 16, 16) != null } ?: return null,
                a.tam("onay_ms") ?: return null,
                a.metin("kart_ozeti")?.takeIf { Kodlama.hexMi(it, 64) } ?: return null,
                a.ikili("muhur", 32, 32) ?: return null,
            )
        }
    }
}

/**
 * Kodu kullanıcı tarafından onaylanmış alıcı: sayfalar yalnız buna kapatılır ([TurneGonderici.sayfa]). Modül dışında
 * yalnız iki yoldan elde edilir: [OnaysizKatilan.onayla] ve mührü doğrulayan [yukle]. Kurucu `internal`, sınıf
 * `final`, `data class` değil (`copy` yok); `:turne` ayrı Gradle modülü olduğu için bu derleyicide zorlanır
 * (SinirTest dışarıdan yazılmış kodun derlenmediğini sınar).
 */
class OnayliAlici internal constructor(val kart: Kart, val kayit: OnayKaydi) {
    /** Güvenlik kodunun girdileri (§4): onaylayan tanıtandır; kod `girdiler.kod(kendiBagId, kart.bagId)`. */
    val girdiler: GuvenlikKoduGirdileri get() = GuvenlikKoduGirdileri(GuvenlikKoduGirdileri.Rol.TANITAN, kayit.tid, kayit.n)

    override fun toString() = "OnayliAlici(${kart.bagId})"

    companion object {
        /**
         * Kalıcı depodan geri yükleme: `kayit` depodaki [OnayKaydi.json] metni (ya da onun okunmuş hâli). Kart yeniden
         * doğrulanmış olarak gelir ([Kart.coz]); kayıt biçime uymalı, bu kimliğin mührünü taşımalı ve tam olarak bu
         * kartın onayı olmalı. Tutmazsa `null`: o karta sayfa kapatılmaz (yeniden tanışma).
         */
        fun yukle(kimlik: BagKimligi, kart: Kart, kayit: JDeger?): OnayliAlici? =
            OnayKaydi.coz(kayit)?.let { yukle(kimlik, kart, it) }

        /** Çözülmüş kayıtla geri yükleme (modül içi); mührü denetler. */
        internal fun yukle(kimlik: BagKimligi, kart: Kart, kayit: OnayKaydi): OnayliAlici? {
            if (kayit.katilan != kart.bagId || kayit.kartOzeti != OnayKaydi.kartOzeti(kart)) return null
            val beklenen = kimlik.onayMuhru(kayit.katilan, kayit.kartOzeti, kayit.tid, kayit.n, kayit.onayMs)
            return if (Kodlama.esit(beklenen, kayit.muhur())) OnayliAlici(kart, kayit) else null
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Gönderen
// ---------------------------------------------------------------------------------------------

/** Onaylı alıcıya giden içerikler (telefon → ekranlı cihaz). `sira` kapatırken sayaçtan gelir. */
sealed class SayfaIcerigi {
    internal abstract val tur: String
    internal abstract fun alanlar(): List<Pair<String, JDeger>>
    internal open val gorunumYuvasi: String? get() = null

    class Gorunum(val yuvaAdi: String, val sema: String, val uretimMs: Long, val veriSonMs: Long?, val govde: JNesne) : SayfaIcerigi() {
        init {
            require(Kodlama.yuvaAdiMi(yuvaAdi) && Kodlama.semaAdiMi(sema))
            require(uretimMs in 0..Turne.AZAMI_SAYI && (veriSonMs == null || veriSonMs in 0..Turne.AZAMI_SAYI))
        }

        override val tur = "gorunum"
        override val gorunumYuvasi get() = yuvaAdi
        override fun alanlar() = listOf(
            "yuva_adi" to JMetin(yuvaAdi), "sema" to JMetin(sema), "uretim_ms" to TurneJson.sayi(uretimMs),
            "veri_son_ms" to (veriSonMs?.let(TurneJson::sayi) ?: JBos), "govde" to govde,
        )
    }

    /** `yuvalar` `null` ise `hepsi: true`. */
    class GorunumSil(val yuvalar: List<String>?) : SayfaIcerigi() {
        init {
            require(yuvalar == null || (yuvalar.size in 1..Turne.SIL_YUVA_ADET && yuvalar.all(Kodlama::yuvaAdiMi)))
        }

        override val tur = "gorunum_sil"
        override fun alanlar() =
            if (yuvalar == null) listOf("hepsi" to JMantik(true)) else listOf("yuvalar" to JDizi(yuvalar.map(::JMetin)))
    }

    /** Her yuvanın sürümü (o yuvaya yollanan son `gorunum`'un `sira`'sı) dizinin kendi sırasından küçük olmalı. */
    class Dizin(val yuvalar: List<Pair<String, Long>>) : SayfaIcerigi() {
        init {
            require(yuvalar.size <= Turne.DIZIN_ADET && yuvalar.all { Kodlama.yuvaAdiMi(it.first) && it.second >= 1 })
            require(yuvalar.map { it.first }.toSet().size == yuvalar.size)
        }

        override val tur = "dizin"
        override fun alanlar() = listOf(
            "yuvalar" to JDizi(yuvalar.map { (y, s) -> TurneJson.nesne("yuva_adi" to JMetin(y), "sira" to TurneJson.sayi(s)) }),
        )
    }

    class Yetenek(val semalar: List<String>) : SayfaIcerigi() {
        init {
            require(semalar.size <= Turne.SEMA_ADET && semalar.all(Kodlama::semaAdiMi))
        }

        override val tur = "yetenek"
        override fun alanlar() = listOf("semalar" to JDizi(semalar.map(::JMetin)))
    }

    override fun toString() = "SayfaIcerigi($tur)"
}

/** Gönderen sayacı (§2): kalıcı, hiç geri gitmez; dönen değer kullanılmadan önce kalıcı yazılmıştır. */
internal fun interface SiraKaynagi {
    fun sonraki(): Long
}

/** Gönderenin kimliği: imza anahtarı, `bag_id`, yuva tuzu ve sayaç. [BagKimligi] bunu verir. */
internal class GondericiKimligi(
    val bagId: String,
    internal val imza: BagImzaAnahtari,
    yuvaTuzu: ByteArray,
    internal val sira: SiraKaynagi,
) {
    private val tuz = yuvaTuzu.copyOf()

    init {
        require(tuz.size == 32 && bagId == Kodlama.bagId(imza.imzaAcik()))
    }

    internal fun yuva(alici: String, yuvaAdi: String) = yuvaKimligi(tuz, alici, yuvaAdi)

    /**
     * Onayı bu kimlik mi mühürledi ([BagKimligi.onayMuhru]: aynı tuz ve `bag_id`). Kimlik sıfırlanınca tuz ve `bag_id`
     * yenilenir: bellekte kalmış eski bir [OnayliAlici] yeni kimliğin onayı sayılmaz.
     */
    internal fun onayladiMi(a: OnayliAlici): Boolean {
        val k = a.kayit
        if (k.katilan != a.kart.bagId || k.kartOzeti != OnayKaydi.kartOzeti(a.kart)) return false
        return Kodlama.esit(onayMuhruHesapla(tuz, bagId, k.katilan, k.kartOzeti, k.tid, k.n, k.onayMs), k.muhur())
    }

    override fun toString() = "GondericiKimligi($bagId)"
}

/**
 * Zarf kapatan (§6.4). Onay kapısı tiplerdedir: sayfa yalnız [OnayliAlici]'ya; onaysız katılana yalnız
 * `tanisma_tamam` ([tanismaTamam]) ve herkese `ayrilma` ([ayrilma]). Ham kart ile sayfa kapatan bir yol yoktur:
 * [ZarfKapatici] ve bu sınıfın kurucusu `internal`, modül dışından tek yol [BagKimligi.gonderici].
 */
class TurneGonderici internal constructor(
    private val kimlik: GondericiKimligi,
    private val rastgele: SecureRandom,
    private val saat: () -> Long,
    private val gecici: GeciciAnahtarKaynagi = GeciciAnahtarKaynagi.YAZILIM,
) {
    /**
     * Onaylı alıcıya sayfa. Onay bu gönderenin kimliğiyle mühürlenmiş olmalı: kimlik sıfırlamasından önce onaylanmış
     * (ya da başka bir kimliğin onayladığı) bir [OnayliAlici] `IllegalArgumentException` ile reddedilir, zarf kapanmaz
     * ve sayaç ilerlemez.
     */
    fun sayfa(alici: OnayliAlici, icerik: SayfaIcerigi): GidenZarf {
        require(kimlik.onayladiMi(alici)) { "alıcının onayı bu kimliğin değil (kimlik sıfırlanmış olabilir)" }
        return kapat(alici.kart, icerik.tur, icerik.gorunumYuvasi, icerik.alanlar())
    }

    fun tanismaTamam(katilan: OnaysizKatilan): GidenZarf =
        kapat(katilan.kart, "tanisma_tamam", null, listOf("tid" to JMetin(katilan.tid), "n" to JMetin(katilan.n)))

    /** Bağı kaldırma: içinde hiçbir veri yok; onaylı, onaysız ya da reddedilen her karta gidebilir. */
    fun ayrilma(alici: Kart): GidenZarf = kapat(alici, "ayrilma", null, emptyList())

    private fun kapat(alici: Kart, tur: String, gorunumYuvasi: String?, alanlar: List<Pair<String, JDeger>>): GidenZarf {
        require(alici.bagId != kimlik.bagId) { "kendine zarf kapatılmaz" }
        val sira = kimlik.sira.sonraki()
        require(sira in 1..Turne.AZAMI_SAYI)
        val icerik = JNesne(linkedMapOf("v" to JSayi("1"), "tur" to JMetin(tur), "sira" to TurneJson.sayi(sira)))
        for ((k, v) in alanlar) icerik.alanlar[k] = v
        val j = Kodlama.utf8(TurneJson.yaz(icerik))
        val zarfId = Kodlama.hexYaz(ByteArray(16).also(rastgele::nextBytes))
        val olusma = saat()
        val metin = ZarfKapatici.kapat(kimlik.bagId, kimlik.imza, alici, j, zarfId, olusma, gecici.uret())
        val yuva = kimlik.yuva(alici.bagId, icerikYuvaAdi(tur, gorunumYuvasi, zarfId))
        return GidenZarf(zarfId, alici.bagId, sira, tur, yuva, olusma, metin)
    }

    override fun toString() = "TurneGonderici(${kimlik.bagId})"
}
