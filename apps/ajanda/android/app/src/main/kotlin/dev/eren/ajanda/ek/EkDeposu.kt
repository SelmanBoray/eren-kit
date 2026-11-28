package dev.eren.ajanda.ek

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Eklerin (fotoğrafların) telefondaki deposu. Dosyalar uygulamanın özel deposunda
 * (`filesDir/ekler/<ek_id>`), başka uygulama göremez; depolama izni gerekmez. Manifest `allowBackup=false`:
 * sistem yedeğine girmez (PC yedeği Kol C'nin işi).
 *
 * "Bu cihazda dosya var mı" yereldir, eşitlenmez: [dosya] `null` dönerse ek kayıtta vardır ama burada değildir.
 */
interface EkDeposu {
    /**
     * Seçilen görseli okur, EXIF yönünü düzeltir, en uzun kenarı 2048 px'e indirir, JPEG'e yeniden kodlar
     * (konum dahil bütün üstveri silinir), sha256'sını hesaplar ve özel depoya yazar.
     *
     * Engelleyici: ana iş parçacığında çağırma (ör. `withContext(Dispatchers.IO)`). Photo Picker'ın verdiği
     * okuma izni geçicidir; seçimden hemen sonra çağır.
     *
     * @throws EkHatasi başka istisna atmaz.
     */
    fun hazirla(kaynak: Uri): EkBilgisi

    /** Ekin bu cihazdaki dosyası; yoksa (ya da [ekId] biçimsizse) `null`. Yalnız dosya sistemine bakar. */
    fun dosya(ekId: String): File?

    /** Dosyayı siler (yoksa bir şey yapmaz) ve görsel önbelleğinden çıkarır. */
    fun sil(ekId: String)

    companion object {
        @Volatile private var ornek: DosyaEkDeposu? = null

        /** Uygulama boyu tek depo. */
        fun al(context: Context): DosyaEkDeposu {
            val uygulama = context.applicationContext ?: context
            val dizin = File(uygulama.filesDir, DosyaEkDeposu.DIZIN)
            ornek?.let { if (it.dizin == dizin) return it }
            return synchronized(this) {
                ornek?.takeIf { it.dizin == dizin } ?: DosyaEkDeposu(dizin, uygulama.contentResolver).also { ornek = it }
            }
        }
    }
}

/**
 * [EkDeposu]'nun dosya sistemi gerçeklemesi. Yazımlar atomiktir (geçici dosya + yeniden adlandırma):
 * yarım dosya hiçbir zaman `<ek_id>` adıyla görünmez. Geçici dosyalar nokta ile başlar.
 */
class DosyaEkDeposu internal constructor(
    internal val dizin: File,
    private val cozumleyici: ContentResolver,
    private val saat: () -> Long = System::currentTimeMillis,
    private val ayar: KucultmeAyari = KucultmeAyari(),
) : EkDeposu {

    private val rastgele = SecureRandom()

    override fun hazirla(kaynak: Uri): EkBilgisi {
        dizinHazirla()
        val gelen = File(dizin, ".gelen-${rastgeleParca()}")
        try {
            kopyala(kaynak, gelen)
            val k = try {
                Kucultucu.kucult(gelen, ayar)
            } catch (e: OutOfMemoryError) {
                throw EkHatasi.BellekYetmedi(e)
            }
            val ekId = yeniEkId()
            atomikYaz(ekId, k.veri)
            return EkBilgisi(
                ekId = ekId,
                mime = EkSinirlari.MIME_JPEG,
                bayt = k.veri.size.toLong(),
                genislik = k.genislik,
                yukseklik = k.yukseklik,
                ozet = sha256(k.veri),
                kapak = false,
                olusturmaMs = saat(),
            )
        } catch (e: EkHatasi) {
            throw e
        } catch (e: OutOfMemoryError) {
            throw EkHatasi.BellekYetmedi(e)
        } catch (e: Exception) {
            throw EkHatasi.Okunamadi(e)
        } finally {
            gelen.delete()
        }
    }

    override fun dosya(ekId: String): File? {
        if (!EkSinirlari.ekIdGecerli(ekId)) return null
        return File(dizin, ekId).takeIf { it.isFile }
    }

    override fun sil(ekId: String) {
        if (!EkSinirlari.ekIdGecerli(ekId)) return
        File(dizin, ekId).delete()
        EkGorselOnbellegi.cikar(ekId)
        degisti()
    }

    /**
     * Başka yoldan gelen ekin baytlarını yerleştirir (PC'den indirme, yedekten geri yükleme). Baytlar
     * [ozet]'le (sha256) ve boy sınırıyla denetlenir; aynı dosya zaten varsa yeniden yazılmaz.
     * @throws EkHatasi.Gecersiz tutmuyorsa; [EkHatasi.Yazilamadi] disk hatasında.
     */
    fun yerlestir(ekId: String, veri: ByteArray, ozet: String) {
        if (!EkSinirlari.ekIdGecerli(ekId)) throw EkHatasi.Gecersiz("ek_id biçimi")
        if (veri.isEmpty() || veri.size > EkSinirlari.EK_BAYT) throw EkHatasi.Gecersiz("boy ${veri.size}")
        if (sha256(veri) != ozet) throw EkHatasi.Gecersiz("özet tutmuyor")
        val mevcut = dosya(ekId)
        if (mevcut != null && mevcut.length() == veri.size.toLong() && sha256(mevcut.readBytes()) == ozet) return
        dizinHazirla()
        atomikYaz(ekId, veri)
    }

    /** Bu cihazda dosyası olan `ek_id`'ler (geçici dosyalar hariç). */
    fun mevcutlar(): Set<String> =
        dizin.listFiles()?.asSequence()?.filter { it.isFile && EkSinirlari.ekIdGecerli(it.name) }?.map { it.name }?.toSet()
            ?: emptySet()

    /**
     * Başvurusuz ek dosyalarını temizler; bugün hiçbir yere bağlı değildir (çağıran: uygulama açılışı ya da
     * günlük iş, arka planda).
     *
     * Bir dosya [basvurular]'dan birinde geçtiği sürece tutulur (kayıtlar, ret listesi, kuyruk; AJANDA.md:
     * "temizliği ret listesindeki `ekler`'i de başvuru saymalıdır"). Geçmeyen dosya ilk görüldüğü an
     * işaretlenir (`.basvurusuz`); yeniden başvurulursa işaret kalkar. Silinmesi için işaretten beri
     * [saklamaMs] (varsayılan 30 gün, servisin `EK_SAKLAMA_GUN`'ü) geçmiş olmalı: form açıkken hazırlanmış ama
     * kayda henüz yazılmamış ek, geri alınan silme, düzeltilip yeniden eklenecek ret silinmez. Geleceğe düşen
     * işaret anı (saat geri alındı) şimdiye kırpılır. Bir günden eski yarım geçici dosyalar da silinir.
     * @return silinen ek dosyası sayısı.
     */
    fun artiklariSil(basvurular: EkBasvurulari, saklamaMs: Long = SAKLAMA_MS): Int {
        val simdi = saat()
        val dosyalar = dizin.listFiles() ?: return 0
        val kullanimda = basvurular.hepsi
        val eskiIsaret = isaretleriOku()
        val yeniIsaret = LinkedHashMap<String, Long>()
        var n = 0
        for (f in dosyalar) {
            if (!f.isFile) continue
            val ad = f.name
            if (ad.startsWith(".")) {
                if (ad != ISARET_DOSYASI && f.lastModified() < simdi - GUN_MS) f.delete()
                continue
            }
            if (!EkSinirlari.ekIdGecerli(ad) || ad in kullanimda) continue
            val an = minOf(eskiIsaret[ad] ?: simdi, simdi)
            if (simdi - an >= saklamaMs && f.delete()) {
                n++
                EkGorselOnbellegi.cikar(ad)
            } else {
                yeniIsaret[ad] = an
            }
        }
        if (yeniIsaret != eskiIsaret) isaretleriYaz(yeniIsaret)
        if (n > 0) degisti()
        return n
    }

    /** `.basvurusuz`: her satır `<ek_id> <ilk görülme ms>`. Bozuk ya da yoksa boş (saklama uzar, kısalmaz). */
    private fun isaretleriOku(): Map<String, Long> = try {
        File(dizin, ISARET_DOSYASI).takeIf { it.isFile }?.readLines()?.mapNotNull { satir ->
            val p = satir.split(' ')
            val an = p.getOrNull(1)?.toLongOrNull()
            if (p.size == 2 && EkSinirlari.ekIdGecerli(p[0]) && an != null) p[0] to an else null
        }?.toMap() ?: emptyMap()
    } catch (_: IOException) {
        emptyMap()
    }

    private fun isaretleriYaz(isaret: Map<String, Long>) {
        val f = File(dizin, ISARET_DOSYASI)
        if (isaret.isEmpty()) { f.delete(); return }
        val gecici = File(dizin, "$ISARET_DOSYASI.yeni")
        try {
            gecici.writeText(isaret.entries.joinToString(separator = "\n", postfix = "\n") { "${it.key} ${it.value}" })
            if (!gecici.renameTo(f)) { f.delete(); gecici.renameTo(f) }
        } catch (_: IOException) {
            gecici.delete() // işaret yazılamazsa bir sonraki turda baştan işaretlenir: silme gecikir, öne alınmaz
        }
    }

    private fun dizinHazirla() {
        if (!dizin.isDirectory && !dizin.mkdirs() && !dizin.isDirectory) throw EkHatasi.Yazilamadi(IOException("dizin açılamadı"))
    }

    /** Kaynağı (en çok [KAYNAK_AZAMI] bayt) geçici dosyaya kopyalar: okuma hatası ile çözme hatası ayrışır. */
    private fun kopyala(kaynak: Uri, hedef: File) {
        val giris: InputStream = try {
            cozumleyici.openInputStream(kaynak)
        } catch (e: Exception) {
            throw EkHatasi.Okunamadi(e)
        } ?: throw EkHatasi.Okunamadi()
        try {
            giris.use { g ->
                FileOutputStream(hedef).use { c ->
                    val tampon = ByteArray(64 * 1024)
                    var toplam = 0L
                    while (true) {
                        val r = try { g.read(tampon) } catch (e: Exception) { throw EkHatasi.Okunamadi(e) }
                        if (r < 0) break
                        toplam += r
                        if (toplam > KAYNAK_AZAMI) throw EkHatasi.CokBuyuk("kaynak $KAYNAK_AZAMI bayttan büyük")
                        try { c.write(tampon, 0, r) } catch (e: IOException) { throw EkHatasi.Yazilamadi(e) }
                    }
                    if (toplam == 0L) throw EkHatasi.Desteklenmiyor("boş dosya")
                }
            }
        } catch (e: EkHatasi) {
            throw e
        } catch (e: IOException) {
            throw EkHatasi.Yazilamadi(e)
        }
    }

    private fun atomikYaz(ekId: String, veri: ByteArray) {
        val gecici = File(dizin, ".yazim-$ekId-${rastgeleParca()}")
        try {
            FileOutputStream(gecici).use { c ->
                c.write(veri)
                c.fd.sync()
            }
            val hedef = File(dizin, ekId)
            if (!gecici.renameTo(hedef)) {
                // Windows'ta (yalnız JVM testleri) var olanın üstüne adlandırma başarısız olabilir.
                hedef.delete()
                if (!gecici.renameTo(hedef)) throw IOException("yeniden adlandırılamadı")
            }
        } catch (e: IOException) {
            gecici.delete()
            throw EkHatasi.Yazilamadi(e)
        }
        EkGorselOnbellegi.cikar(ekId)
        degisti()
    }

    private fun yeniEkId(): String {
        while (true) {
            val id = EkSinirlari.EK_ONEKI + rastgeleParca(16)
            if (!File(dizin, id).exists()) return id
        }
    }

    /** base64url, dolgusuz: 16 bayt → 22 karakter (`[A-Za-z0-9_-]`). */
    private fun rastgeleParca(bayt: Int = 9): String {
        val b = ByteArray(bayt).also(rastgele::nextBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b)
    }

    companion object {
        internal const val DIZIN = "ekler"
        /** Seçilen kaynak dosyanın en büyük boyu (50 MP JPEG ~20 MB, RAW değil). */
        internal const val KAYNAK_AZAMI = 128L * 1024 * 1024
        internal const val GUN_MS = 24L * 60 * 60 * 1000
        /** Başvurusuz dosyanın silinmeden önce tutulduğu süre (servisin `EK_SAKLAMA_GUN`'ü: 30 gün). */
        const val SAKLAMA_MS = 30 * GUN_MS
        internal const val ISARET_DOSYASI = ".basvurusuz"

        private val _surum = MutableStateFlow(0L)

        /** Depo her değiştiğinde artar; [EkGorseli] "bu cihazda değil" durumundaysa yeniden bakar. */
        internal val surum: StateFlow<Long> get() = _surum

        private fun degisti() {
            _surum.update { it + 1 }
        }

        /** sha256, küçük harf onaltılık (64 karakter). */
        fun sha256(veri: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(veri).joinToString("") { "%02x".format(it) }
    }
}

/**
 * Temizlikte "kullanımda" sayılan `ek_id`'ler. Üçü ayrı parametre ki çağıran birini unutmasın.
 * - [kayitlar]: silinmemiş bütün kayıtların (iyimser uygulanmış yerel görünüm) `ekler`'i.
 * - [retListesi]: ret listesindeki her işlemin içeriğindeki `ekler` (kullanıcı düzeltip yeniden ekleyebilir).
 * - [kuyruk]: kuyruktaki ve ertelenmiş işlemlerin `ekler`'i (iyimser görünüm genelde bunları kapsar; ayrı
 *   verilmesi geri alınan iyimser değişiklikte açık bırakmaz).
 */
data class EkBasvurulari(
    val kayitlar: Set<String>,
    val retListesi: Set<String>,
    val kuyruk: Set<String>,
) {
    val hepsi: Set<String> get() = kayitlar + retListesi + kuyruk
}
