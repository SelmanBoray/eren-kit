package dev.eren.ajanda.turne

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/** Kutu anahtarının kimlik dosyasındaki kaydı: türü, açığı ve (sarılmış türde) sarılı skaleri. */
internal class KutuKaydi(val tur: Tur, acik: ByteArray, sarili: ByteArray?) {
    enum class Tur(val kod: String) {
        /** API 31+: Keystore'da ECDH (`PURPOSE_AGREE_KEY`); özel anahtar çıkmaz. */
        KEYSTORE("keystore"),

        /** API 31 altı (ya da Keystore ECDH'si çalışmayan cihaz): Keystore AES ile sarılmış yazılım skaleri. */
        SARILI("sarili"),
    }

    private val acikB = acik.copyOf()
    private val sariliB = sarili?.copyOf()
    fun acik(): ByteArray = acikB.copyOf()
    fun sarili(): ByteArray? = sariliB?.copyOf()
    override fun toString() = "KutuKaydi(${tur.kod})"
}

/**
 * Anahtar saklama arka ucu (modül içi). Cihazda [KeystoreAnahtarKasasi]; JVM testlerinde bellek içi yazılım kasası. İki kutu yolu da
 * (Keystore ECDH ve sarılmış yazılım) aynı [KutuAnahtari] arayüzünün arkasındadır.
 */
internal interface AnahtarKasasi {
    /** Kasadaki Turne takma adları (kimlik dosyası yokken yetim anahtarları silmek için). */
    fun adlar(): List<String>
    fun imzaUret(ad: String): BagImzaAnahtari
    fun imzaAc(ad: String): BagImzaAnahtari?
    fun kutuUret(ad: String): Pair<KutuAnahtari, KutuKaydi>
    fun kutuAc(ad: String, kayit: KutuKaydi): KutuAnahtari?
    fun sil(ad: String)

    companion object {
        const val ONEK = "dev.eren.ajanda.turne."
    }
}

/**
 * Bu cihazın bağ kimliği (§2): imza anahtarı, kutu anahtarı, kart ve yuva tuzu. Yalnız [KimlikDeposu] üretir
 * (kurucu `internal`; modül dışından tek yol `KeystoreKasasi.depo(context)`: cihazın kendi kimlik dosyası).
 * Anahtarlar ve yuva tuzu modül dışına açılmaz. `toString` yalnız `bag_id`'yi yazar.
 */
class BagKimligi internal constructor(
    val kart: Kart,
    internal val imza: BagImzaAnahtari,
    internal val kutu: KutuAnahtari,
    internal val yuvaTuzu: ByteArray,
    private val sira: SiraKaynagi,
    /** Bu açılışta kimlik yeniden üretildi mi (dosya yoktu ya da bozuktu): güvenilen kartlar ve bağ durumu silinmeli. */
    val yeniUretildi: Boolean,
) {
    val bagId: String get() = kart.bagId

    /** Bu kimlikle zarf kapatan; geçici HPKE anahtarı her zarfta yeni üretilir. */
    fun gonderici(rastgele: SecureRandom, saat: () -> Long): TurneGonderici =
        gonderici(rastgele, saat, GeciciAnahtarKaynagi.YAZILIM)

    /** Geçici anahtar kaynağı yalnız modül içindir (vektör testleri sabit `skE` verir); dışarıdan seçilemez. */
    internal fun gonderici(rastgele: SecureRandom, saat: () -> Long, gecici: GeciciAnahtarKaynagi): TurneGonderici =
        TurneGonderici(GondericiKimligi(bagId, imza, yuvaTuzu, sira), rastgele, saat, gecici)

    fun acmaBaglami(
        guvenilenler: Map<String, Kart>,
        bekleyenTanismalar: List<BekleyenTanisma>,
        islenmis: (String, String) -> Boolean,
        simdiMs: Long,
    ) = AcmaBaglami(bagId, kutu, guvenilenler, bekleyenTanismalar, islenmis, simdiMs)

    /**
     * Onay kaydının yerel mührü ([OnayKaydi]): HMAC-SHA256(yuva tuzu, "eren-turne-onay-yerel-v1\n" + kendi bag_id +
     * katılan + kart özeti + tid + n + onay_ms). Tuz paylaşılmaz ve kimlikle birlikte yenilenir; ilk satır yuva
     * kimliğinin önekinden (§6.6) farklı olduğu için iki kullanım karışmaz.
     */
    internal fun onayMuhru(katilan: String, kartOzeti: String, tid: String, n: String, onayMs: Long): ByteArray =
        onayMuhruHesapla(yuvaTuzu, bagId, katilan, kartOzeti, tid, n, onayMs)

    override fun toString() = "BagKimligi($bagId)"
}

/** [BagKimligi.onayMuhru]'nun kendisi: gönderen ([GondericiKimligi]) aynı tuz ve `bag_id` ile yeniden hesaplar. */
internal fun onayMuhruHesapla(yuvaTuzu: ByteArray, bagId: String, katilan: String, kartOzeti: String, tid: String, n: String, onayMs: Long): ByteArray =
    Kodlama.hmac(yuvaTuzu, Kodlama.utf8(Kodlama.satirlar("eren-turne-onay-yerel-v1", bagId, katilan, kartOzeti, tid, n, onayMs.toString())))

/**
 * Bağ kimliğinin kalıcı birimi (§2 "Saklama"): iki anahtarın takma adları, kutu kaydı, yuva tuzu, gönderen sayacı ve
 * kart tek dosyada, `noBackupFilesDir/turne/` altında (yedek ve cihaz aktarımı dışı). Dosya yoksa ya da bozuksa kimlik
 * yeniden üretilir ve kasadaki eski Turne anahtarları silinir: eski bir sayaç eski anahtarla hiç buluşmaz.
 *
 * Her yazma geçici dosya + fsync + atomik yer değiştirmedir; sayaç döndürülmeden önce kalıcıdır.
 */
class KimlikDeposu internal constructor(
    private val dosya: File,
    private val kasa: AnahtarKasasi,
    private val rastgele: SecureRandom,
    private val saat: () -> Long,
) {
    /**
     * Aynı dosyaya bakan bütün örnekler (ör. ekran ve saatlik iş ayrı `KeystoreKasasi.depo(...)` çağırırsa) tek kilidi
     * paylaşır ve her artırmada sayaç dosyadan yeniden okunur: bir örneğin bellekteki eski sayısı aynı `sira`'yı ikinci
     * kez veremez, dosyadaki sayacı geri yazamaz. (Süreç içidir; Turne tek süreçte çalışır.)
     */
    private val kilit: Any = KILITLER.computeIfAbsent(dosya.absoluteFile.normalize().path) { Any() }
    private var kayit: Kayit? = null

    private class Kayit(
        val imzaAd: String,
        val kutuAd: String,
        val kutu: KutuKaydi,
        val yuvaTuzu: ByteArray,
        var sira: Long,
        val kart: Kart,
    ) {
        override fun toString() = "Kayit(${kart.bagId})"
    }

    /** Kimliği açar; yoksa ya da açılamıyorsa üretir. `etiket` yalnız yeni kimliğin kartına girer. */
    fun ac(etiket: String?): BagKimligi = synchronized(kilit) {
        val okunan = oku()
        if (okunan != null) {
            val imza = kasa.imzaAc(okunan.imzaAd)
            val kutu = kasa.kutuAc(okunan.kutuAd, okunan.kutu)
            if (imza != null && kutu != null && tutarli(okunan, imza, kutu)) {
                kayit = okunan
                return BagKimligi(okunan.kart, imza, kutu, okunan.yuvaTuzu, ::sonrakiSira, yeniUretildi = false)
            }
        }
        uret(etiket)
    }

    /** "Bağ kimliğini sıfırla": eski anahtarlar ve dosya silinir, yeni kimlik üretilir (yeni `bag_id`). */
    fun sifirla(etiket: String?): BagKimligi = synchronized(kilit) { uret(etiket) }

    /** Kartın etiketini değiştirir (anahtarlar ve `bag_id` aynı; kart yeniden imzalanır). */
    fun etiketiDegistir(etiket: String?): BagKimligi = synchronized(kilit) {
        val k = guncel()
        val imza = checkNotNull(kasa.imzaAc(k.imzaAd)) { "imza anahtarı yok" }
        val kutu = checkNotNull(kasa.kutuAc(k.kutuAd, k.kutu)) { "kutu anahtarı yok" }
        val kart = Kart.kur(imza, kutu.kutuAcik(), Platform.ANDROID, saat(), etiket)
        val yeni = Kayit(k.imzaAd, k.kutuAd, k.kutu, k.yuvaTuzu, k.sira, kart)
        yaz(yeni)
        kayit = yeni
        BagKimligi(kart, imza, kutu, yeni.yuvaTuzu, ::sonrakiSira, yeniUretildi = false)
    }

    /** Gönderen sayacı (§2): bir artırır, kalıcı yazar, döndürür. Yazılamazsa atar (sayı kullanılmaz). */
    fun sonrakiSira(): Long = synchronized(kilit) {
        val k = guncel()
        check(k.sira < Turne.AZAMI_SAYI) { "sayaç tükendi; kimlik sıfırlanmalı" }
        val yeni = Kayit(k.imzaAd, k.kutuAd, k.kutu, k.yuvaTuzu, k.sira + 1, k.kart)
        yaz(yeni)
        kayit = yeni
        yeni.sira
    }

    /**
     * Bu örneğin açtığı kimliğin dosyadaki güncel hâli (sayaç = dosyadaki ile bellekteki büyüğü). Dosya okunamıyorsa
     * ya da başka bir örnek kimliği sıfırlamışsa atar: eski kimlik adına sayı verilmez, kimlik burada habersizce
     * yeniden üretilmez (o yalnız [ac]'ın işidir).
     */
    private fun guncel(): Kayit {
        val bellek = checkNotNull(kayit) { "kimlik açılmadı" }
        val disk = checkNotNull(oku()) { "kimlik dosyası okunamadı" }
        check(disk.imzaAd == bellek.imzaAd && disk.kutuAd == bellek.kutuAd) { "kimlik başka bir örnekte değişti; yeniden açılmalı" }
        return Kayit(disk.imzaAd, disk.kutuAd, disk.kutu, disk.yuvaTuzu, maxOf(disk.sira, bellek.sira), disk.kart)
    }

    private fun tutarli(k: Kayit, imza: BagImzaAnahtari, kutu: KutuAnahtari): Boolean =
        k.kart.imzaAcik().contentEquals(imza.imzaAcik()) && k.kart.kutuAcik().contentEquals(kutu.kutuAcik()) &&
            k.kutu.acik().contentEquals(kutu.kutuAcik()) && k.kart.platform == Platform.ANDROID

    private fun uret(etiket: String?): BagKimligi {
        // Önce eski her şey: yarım kalan bir üretim ya da geri yüklenmiş eski anahtar yeni kimlikle karışmasın.
        for (ad in kasa.adlar()) kasa.sil(ad)
        dosya.delete()
        kayit = null
        val ek = Kodlama.hexYaz(ByteArray(8).also(rastgele::nextBytes))
        val imzaAd = "${AnahtarKasasi.ONEK}imza.$ek"
        val kutuAd = "${AnahtarKasasi.ONEK}kutu.$ek"
        val imza = kasa.imzaUret(imzaAd)
        val (kutu, kutuKaydi) = kasa.kutuUret(kutuAd)
        val kart = Kart.kur(imza, kutu.kutuAcik(), Platform.ANDROID, saat(), etiket)
        val k = Kayit(imzaAd, kutuAd, kutuKaydi, ByteArray(32).also(rastgele::nextBytes), 0, kart)
        yaz(k)
        kayit = k
        return BagKimligi(kart, imza, kutu, k.yuvaTuzu, ::sonrakiSira, yeniUretildi = true)
    }

    private fun oku(): Kayit? {
        if (!dosya.isFile || dosya.length() > AZAMI_DOSYA) return null
        val metin = Kodlama.utf8Coz(dosya.readBytes()) ?: return null
        val a = Alanlar(TurneJson.oku(metin) as? JNesne ?: return null)
        if (!a.surumBir()) return null
        val imzaAd = a.metin("imza_ad")?.takeIf { it.startsWith(AnahtarKasasi.ONEK) } ?: return null
        val kutuAd = a.metin("kutu_ad")?.takeIf { it.startsWith(AnahtarKasasi.ONEK) } ?: return null
        val tur = KutuKaydi.Tur.entries.firstOrNull { it.kod == a.metin("kutu_tur") } ?: return null
        val kutuAcik = a.ikili("kutu_acik", 65, 65) ?: return null
        val sarili = if (a.var_("kutu_sarili")) a.ikili("kutu_sarili", 1, 4096) ?: return null else null
        if ((tur == KutuKaydi.Tur.SARILI) != (sarili != null)) return null
        val tuz = a.ikili("yuva_tuzu", 32, 32) ?: return null
        val sira = a.tam("sira") ?: return null
        val kart = Kart.coz(a.n["kart"]) ?: return null
        return Kayit(imzaAd, kutuAd, KutuKaydi(tur, kutuAcik, sarili), tuz, sira, kart)
    }

    private fun yaz(k: Kayit) {
        val m = linkedMapOf<String, JDeger>(
            "v" to JSayi("1"),
            "imza_ad" to JMetin(k.imzaAd),
            "kutu_ad" to JMetin(k.kutuAd),
            "kutu_tur" to JMetin(k.kutu.tur.kod),
            "kutu_acik" to JMetin(Kodlama.base64Yaz(k.kutu.acik())),
        )
        k.kutu.sarili()?.let { m["kutu_sarili"] = JMetin(Kodlama.base64Yaz(it)) }
        m["yuva_tuzu"] = JMetin(Kodlama.base64Yaz(k.yuvaTuzu))
        m["sira"] = TurneJson.sayi(k.sira)
        m["kart"] = k.kart.json()
        val bayt = Kodlama.utf8(TurneJson.yaz(JNesne(m)))
        dosya.parentFile?.mkdirs()
        val gecici = File(dosya.parentFile, dosya.name + ".yeni")
        FileOutputStream(gecici).use { o ->
            o.write(bayt)
            o.fd.sync()
        }
        Files.move(gecici.toPath(), dosya.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        // Yer değiştirmenin kendisi dizin girdisindedir: dizin fsync'lenmezse elektrik kesilince eski dosya (eski sayaç)
        // geri gelebilir. Linux/Android'de dizin okumak için açılıp zorlanır; desteklemeyen dosya sisteminde (Windows
        // JVM testi) sessizce geçilir.
        try {
            FileChannel.open(dosya.absoluteFile.parentFile.toPath(), StandardOpenOption.READ).use { it.force(true) }
        } catch (_: IOException) {
        }
    }

    override fun toString() = "KimlikDeposu"

    companion object {
        internal const val AZAMI_DOSYA = 16 * 1024L
        private val KILITLER = ConcurrentHashMap<String, Any>()

        /** Cihazdaki yer: `noBackupFilesDir/turne/kimlik.json` (yedek ve aktarım dışı; `kulis_veri_kurallari.xml`). */
        internal fun dosyasi(noBackupFilesDir: File): File = File(File(noBackupFilesDir, "turne"), "kimlik.json")
    }
}
