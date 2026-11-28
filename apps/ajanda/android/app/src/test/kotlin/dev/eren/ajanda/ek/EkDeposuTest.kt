package dev.eren.ajanda.ek

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.random.Random

/**
 * Ek deposu ve küçültme: gerçek Android grafik kodu (Robolectric yerel grafik) ile JPEG kodlama/çözme,
 * EXIF okuma/yazma ve dosya sistemi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class EkDeposuTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var dizin: File
    private lateinit var kaynaklar: File
    private var simdi = 1_700_000_000_000L
    private lateinit var depo: DosyaEkDeposu
    private var uriSayaci = 0

    @Before
    fun kur() {
        dizin = File(context.filesDir, "ekler").apply { deleteRecursively() }
        kaynaklar = File(context.cacheDir, "kaynak").apply { deleteRecursively(); mkdirs() }
        depo = DosyaEkDeposu(dizin, context.contentResolver, saat = { simdi })
    }

    // ---- yardımcılar ----

    /** Dosyayı, seçicinin vereceği gibi bir `content://` adresiyle sunar. */
    private fun uri(dosya: File): Uri {
        val u = Uri.parse("content://dev.eren.ajanda.test/foto/${uriSayaci++}")
        shadowOf(context.contentResolver).registerInputStreamSupplier(u) { FileInputStream(dosya) }
        return u
    }

    private fun jpeg(b: Bitmap, ad: String = "k${uriSayaci}.jpg", kalite: Int = 95): File =
        File(kaynaklar, ad).also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, kalite, it) } }

    private fun duz(w: Int, h: Int, renk: Int = Color.rgb(40, 120, 200)): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(renk) }

    /** Dört çeyrek: sol-üst kırmızı, sağ-üst mavi, sol-alt yeşil, sağ-alt sarı. */
    private fun ceyrekler(w: Int = 400, h: Int = 200): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint()
        fun kutu(x: Int, y: Int, renk: Int) {
            p.color = renk
            c.drawRect(x.toFloat(), y.toFloat(), (x + w / 2).toFloat(), (y + h / 2).toFloat(), p)
        }
        kutu(0, 0, K); kutu(w / 2, 0, M); kutu(0, h / 2, Y); kutu(w / 2, h / 2, S)
        return b
    }

    private fun gurultu(w: Int, h: Int, tohum: Int = 42): Bitmap {
        val r = Random(tohum)
        val p = IntArray(w * h) { Color.rgb(r.nextInt(256), r.nextInt(256), r.nextInt(256)) }
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun cozulen(f: File): Bitmap = BitmapFactory.decodeFile(f.path) ?: error("çözülemedi: $f")

    private fun benzer(beklenen: Int, gercek: Int): Boolean =
        abs(Color.red(beklenen) - Color.red(gercek)) < 48 &&
            abs(Color.green(beklenen) - Color.green(gercek)) < 48 &&
            abs(Color.blue(beklenen) - Color.blue(gercek)) < 48

    /** Çıktının dört çeyreğinin merkezindeki renk, sırayla sol-üst, sağ-üst, sol-alt, sağ-alt. */
    private fun ceyrekRenkleri(b: Bitmap): List<Int> {
        val x1 = b.width / 4; val x2 = b.width * 3 / 4; val y1 = b.height / 4; val y2 = b.height * 3 / 4
        return listOf(b.getPixel(x1, y1), b.getPixel(x2, y1), b.getPixel(x1, y2), b.getPixel(x2, y2))
    }

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private inline fun <reified T : EkHatasi> reddedilir(blok: () -> Unit): T {
        try {
            blok()
        } catch (e: EkHatasi) {
            if (e is T) return e
            fail("beklenen ${T::class.simpleName}, gelen ${e::class.simpleName}: ${e.message}")
        }
        fail("hata bekleniyordu: ${T::class.simpleName}")
        error("erişilmez")
    }

    private fun ekDosyalari() = dizin.listFiles()?.map { it.name }?.sorted() ?: emptyList()

    // ---- küçültme ----

    @Test
    fun buyukGorselUzunKenari2048eIner_oranKorunur() {
        val yatay = depo.hazirla(uri(jpeg(duz(4000, 3000))))
        assertEquals(2048, yatay.genislik)
        assertEquals(1536, yatay.yukseklik)
        val f = depo.dosya(yatay.ekId)!!
        cozulen(f).let { assertEquals(2048, it.width); assertEquals(1536, it.height) }

        val dikey = depo.hazirla(uri(jpeg(duz(1500, 5000))))
        assertEquals(2048, dikey.yukseklik)
        assertEquals(614, dikey.genislik) // 1500 × 2048 / 5000 = 614,4
        assertEquals(1500.0 / 5000, dikey.genislik!!.toDouble() / dikey.yukseklik!!, 0.001)
    }

    @Test
    fun kucukGorselBuyutulmez() {
        val e = depo.hazirla(uri(jpeg(duz(800, 600))))
        assertEquals(800, e.genislik)
        assertEquals(600, e.yukseklik)
    }

    @Test
    fun altOrnekleme_50MPBellegiSinirli() {
        // 50 MP (8160×6120): 2 ile örneklenir, ara görsel 4080×3060 (~50 MB) olur, tamamı (~200 MB) değil.
        assertEquals(2, Kucultucu.ornekleme(8160, 6120, 2048))
        assertEquals(1, Kucultucu.ornekleme(4000, 3000, 2048))
        assertEquals(1, Kucultucu.ornekleme(4095, 3000, 2048))
        assertEquals(2, Kucultucu.ornekleme(4096, 3072, 2048))
        assertEquals(4, Kucultucu.ornekleme(12000, 9000, 2048))
        // Ara görsel hiçbir oranda 4096² pikseli (ARGB'de 64 MiB) aşmaz ve hedef kenarın altına düşmez
        // (son 2048'e ölçeklemeyle gelir).
        for ((w, h) in listOf(8160 to 6120, 50_000 to 50_000, 65_535 to 4, 4095 to 4095, 8190 to 8190, 20_000 to 15_000)) {
            val s = Kucultucu.ornekleme(w, h, 2048)
            assertTrue("$w×$h /$s", (w.toLong() / s) * (h.toLong() / s) <= 4096L * 4096L)
            assertTrue("$w×$h /$s", maxOf(w, h) / s >= 2048)
        }
    }

    // ---- EXIF ----

    @Test
    fun exifYonuUygulanir_sekizDegerin_hepsi() {
        // Değer → çıktının çeyrekleri (sol-üst, sağ-üst, sol-alt, sağ-alt) ve boyutu.
        val beklenen = mapOf(
            ExifInterface.ORIENTATION_NORMAL to (listOf(K, M, Y, S) to (400 to 200)),
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL to (listOf(M, K, S, Y) to (400 to 200)),
            ExifInterface.ORIENTATION_ROTATE_180 to (listOf(S, Y, M, K) to (400 to 200)),
            ExifInterface.ORIENTATION_FLIP_VERTICAL to (listOf(Y, S, K, M) to (400 to 200)),
            ExifInterface.ORIENTATION_TRANSPOSE to (listOf(K, Y, M, S) to (200 to 400)),
            ExifInterface.ORIENTATION_ROTATE_90 to (listOf(Y, K, S, M) to (200 to 400)),
            ExifInterface.ORIENTATION_TRANSVERSE to (listOf(S, M, Y, K) to (200 to 400)),
            ExifInterface.ORIENTATION_ROTATE_270 to (listOf(M, S, K, Y) to (200 to 400)),
        )
        for ((yon, b) in beklenen) {
            val (renkler, boyut) = b
            val kaynak = jpeg(ceyrekler(), "yon$yon.jpg")
            ExifInterface(kaynak.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, yon.toString())
                saveAttributes()
            }
            assertEquals(yon, ExifInterface(kaynak.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1))

            val e = depo.hazirla(uri(kaynak))
            assertEquals("yön $yon genişlik", boyut.first, e.genislik)
            assertEquals("yön $yon yükseklik", boyut.second, e.yukseklik)
            val cikti = cozulen(depo.dosya(e.ekId)!!)
            val gercek = ceyrekRenkleri(cikti)
            for (i in 0..3) assertTrue("yön $yon çeyrek $i: ${Integer.toHexString(gercek[i])}", benzer(renkler[i], gercek[i]))
            // Yön uygulandı; çıktıda yön etiketi yok (görüntüleyici ikinci kez döndürmesin).
            val y = ExifInterface(depo.dosya(e.ekId)!!.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
            assertTrue("yön $yon çıktıda $y", y == ExifInterface.ORIENTATION_UNDEFINED || y == ExifInterface.ORIENTATION_NORMAL)
        }
    }

    @Test
    fun konumVeButunExifSilinir() {
        val kaynak = jpeg(ceyrekler(), "konumlu.jpg")
        ExifInterface(kaynak.path).apply {
            // Uydurma koordinat; gerçek bir yer değil.
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "10/1,20/1,30/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "40/1,50/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "E")
            setAttribute(ExifInterface.TAG_MAKE, "OrnekMarka")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:01:02 03:04:05")
            saveAttributes()
        }
        // Ön koşul: kaynakta konum gerçekten var.
        assertTrue(ExifInterface(kaynak.path).getLatLong(FloatArray(2)))

        val e = depo.hazirla(uri(kaynak))
        val f = depo.dosya(e.ekId)!!
        val ex = ExifInterface(f.path)
        assertFalse(ex.getLatLong(FloatArray(2)))
        for (t in listOf(
            ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_MAKE, ExifInterface.TAG_DATETIME_ORIGINAL,
        )) assertNull(t, ex.getAttribute(t))
        // Dosyada EXIF (APP1 "Exif\0\0") bölümü hiç yok.
        val baytlar = f.readBytes()
        val imza = "Exif".toByteArray() + byteArrayOf(0, 0)
        assertFalse("çıktıda EXIF bölümü var", baytlar.indices.any { i -> i + imza.size <= baytlar.size && imza.indices.all { baytlar[i + it] == imza[it] } })
        // Kaynakta vardı (yani arama doğru çalışıyor).
        val kb = kaynak.readBytes()
        assertTrue(kb.indices.any { i -> i + imza.size <= kb.size && imza.indices.all { kb[i + it] == imza[it] } })
    }

    // ---- özet, bayt, ek_id ----

    @Test
    fun ozetVeBaytSaklananDosyaylaTutar() {
        val e = depo.hazirla(uri(jpeg(ceyrekler(1200, 900))))
        val f = depo.dosya(e.ekId)!!
        val b = f.readBytes()
        assertEquals(f.length(), e.bayt)
        assertEquals(b.size.toLong(), e.bayt)
        assertEquals(sha(b), e.ozet)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(e.ozet))
        assertEquals("image/jpeg", e.mime)
        assertFalse(e.kapak)
        assertEquals(simdi, e.olusturmaMs)
        assertTrue(e.bayt in 1..EkSinirlari.EK_BAYT.toLong())
        // Üstverideki boyut, dosyanın kendisininki.
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        assertEquals(o.outWidth, e.genislik)
        assertEquals(o.outHeight, e.yukseklik)
        assertEquals("image/jpeg", o.outMimeType)
        // Depoda yalnız ekin kendisi kaldı (geçici dosya yok).
        assertEquals(listOf(e.ekId), ekDosyalari())
    }

    @Test
    fun ekIdBicimi() {
        val desen = Regex("^[A-Za-z0-9_-]{1,64}$")
        val idler = (1..6).map { depo.hazirla(uri(jpeg(duz(64, 48, Color.rgb(it * 30, 80, 90))))).ekId }
        for (id in idler) {
            assertTrue(id, desen.matches(id))
            assertTrue(id, id.startsWith("e_"))
            assertEquals(id, 24, id.length) // "e_" + 16 baytın base64url'i (22)
            assertTrue(EkSinirlari.ekIdGecerli(id))
        }
        assertEquals(idler.size, idler.toSet().size)
        for (kotu in listOf("", "../x", "a/b", "e_ü", "x".repeat(65), "e_.", " e_a")) assertFalse(kotu, EkSinirlari.ekIdGecerli(kotu))
    }

    // ---- 4 MiB sınırı ----

    @Test
    fun dortMiBSiniri_gercekSinirlaGurultuSigar() {
        // Gürültü JPEG'in en kötü durumu: 2048² rastgele piksel.
        val g = gurultu(2048, 2048)
        val q85 = ByteArrayOutputStream().also { g.compress(Bitmap.CompressFormat.JPEG, 85, it) }.size()
        val e = depo.hazirla(uri(jpeg(g, kalite = 100)))
        assertTrue("q85=$q85, sonuç ${e.bayt}", e.bayt <= EkSinirlari.EK_BAYT)
        assertEquals(e.bayt, depo.dosya(e.ekId)!!.length())
        if (q85 > EkSinirlari.EK_BAYT) assertTrue("q85 sığmıyordu, küçülmeli", e.bayt < q85)
    }

    @Test
    fun sinirAsilincaKaliteDusurulerekSigdirilir() {
        val kaynak = jpeg(gurultu(600, 600, tohum = 7), kalite = 100)
        val g = cozulen(kaynak)
        fun boy(q: Int) = ByteArrayOutputStream().also { g.compress(Bitmap.CompressFormat.JPEG, q, it) }.size()
        val q60 = boy(60)
        assertTrue("ön koşul: q85 (${boy(85)}) > q60 ($q60)", boy(85) > q60 && boy(70) > q60)
        // Sınır tam q60'ın boyu: 85, 80, 75, 70 sığmaz; 60 sığar. Kenar değişmez.
        val ayar = KucultmeAyari(azamiBayt = q60, hedefBayt = 1_000)
        val k = Kucultucu.kucult(kaynak, ayar)
        assertEquals(60, k.kalite)
        assertTrue(k.veri.size <= q60)
        assertEquals(600, k.genislik)
        assertEquals(600, k.yukseklik)

        // En düşük kalite de sığmazsa kenar küçültülür.
        val siki = KucultmeAyari(azamiBayt = boy(40) / 3, hedefBayt = 1_000)
        val k2 = Kucultucu.kucult(kaynak, siki)
        assertTrue(k2.veri.size <= siki.azamiBayt)
        assertTrue("kenar küçülmeli: ${k2.genislik}", k2.genislik < 600)

        // Hiç sığmıyorsa anlamlı hata.
        reddedilir<EkHatasi.CokBuyuk> { Kucultucu.kucult(kaynak, KucultmeAyari(azamiBayt = 10, hedefBayt = 10)) }
    }

    @Test
    fun yumusakHedef_birMiBAltindaIyiKalite() {
        // Düz renkli büyük görsel q85'te zaten çok küçük: kalite düşürülmez.
        val k = Kucultucu.kucult(jpeg(ceyrekler(3000, 2000)))
        assertEquals(85, k.kalite)
        assertTrue(k.veri.size <= EkSinirlari.HEDEF_BAYT)
    }

    // ---- bozuk ve okunamayan ----

    @Test
    fun bozukYaDaDesteklenmeyenDosya() {
        val rastgele = File(kaynaklar, "rastgele.bin").apply { writeBytes(Random(3).nextBytes(5000)) }
        val metin = File(kaynaklar, "not.txt").apply { writeText("Bu bir görsel değil.") }
        val bos = File(kaynaklar, "bos.jpg").apply { writeBytes(ByteArray(0)) }
        // JPEG başlığı var, gövde çöp.
        val sahte = File(kaynaklar, "sahte.jpg").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + Random(4).nextBytes(300)) }
        for (f in listOf(rastgele, metin, bos, sahte)) {
            val h = reddedilir<EkHatasi.Desteklenmiyor> { depo.hazirla(uri(f)) }
            assertTrue(h.kullaniciMetni.isNotBlank())
        }
        // Yarım kalan hiçbir şey yok.
        assertEquals(emptyList<String>(), ekDosyalari())
    }

    @Test
    fun okunamayanKaynak() {
        reddedilir<EkHatasi.Okunamadi> { depo.hazirla(Uri.parse("content://dev.eren.ajanda.test/kayitsiz/1")) }
        reddedilir<EkHatasi.Okunamadi> { depo.hazirla(Uri.fromFile(File(kaynaklar, "olmayan.jpg"))) }
        assertEquals(emptyList<String>(), ekDosyalari())
    }

    @Test
    fun saydamPngBeyazaOturur() {
        val png = File(kaynaklar, "saydam.png").apply {
            outputStream().use { Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val e = depo.hazirla(uri(png))
        val b = cozulen(depo.dosya(e.ekId)!!)
        assertTrue(Integer.toHexString(b.getPixel(60, 40)), benzer(Color.WHITE, b.getPixel(60, 40)))
    }

    // ---- dosya, sil, yerleştir, temizlik ----

    @Test
    fun olmayanDosyaNullDoner() {
        assertNull(depo.dosya("e_hicyok"))
        assertNull(depo.dosya("../../shared_prefs"))
        assertNull(depo.dosya(""))
        val e = depo.hazirla(uri(jpeg(duz(100, 100))))
        assertNotNull(depo.dosya(e.ekId))
        // Başka yoldan silinmiş dosya (kullanıcı verileri temizledi vb.): null.
        File(dizin, e.ekId).delete()
        assertNull(depo.dosya(e.ekId))

        val e2 = depo.hazirla(uri(jpeg(duz(100, 100))))
        depo.sil(e2.ekId)
        assertNull(depo.dosya(e2.ekId))
        depo.sil(e2.ekId) // ikinci kez: sessiz
        depo.sil("../kacak") // biçimsiz: dokunmaz
    }

    @Test
    fun yerlestirOzetiDenetler() {
        val veri = Random(9).nextBytes(2000)
        reddedilir<EkHatasi.Gecersiz> { depo.yerlestir("e_gelen", veri, "0".repeat(64)) }
        reddedilir<EkHatasi.Gecersiz> { depo.yerlestir("../e", veri, sha(veri)) }
        reddedilir<EkHatasi.Gecersiz> { depo.yerlestir("e_bos", ByteArray(0), sha(ByteArray(0))) }
        assertNull(depo.dosya("e_gelen"))
        depo.yerlestir("e_gelen", veri, sha(veri))
        assertArrayEquals(veri, depo.dosya("e_gelen")!!.readBytes())
        depo.yerlestir("e_gelen", veri, sha(veri)) // aynısı: sessiz
        assertEquals(setOf("e_gelen"), depo.mevcutlar())
    }

    @Test
    fun artiklariSil_retListesiVeKuyrukKullanimdaSayilir_saklamadanSonraSiler() {
        val v = { n: Int -> Random(n).nextBytes(100) }
        val idler = listOf("e_kayitta", "e_rette", "e_kuyrukta", "e_artik")
        for ((i, id) in idler.withIndex()) depo.yerlestir(id, v(i), sha(v(i)))
        File(dizin, ".gelen-yarim").apply { writeBytes(ByteArray(10)); setLastModified(simdi - 2 * DosyaEkDeposu.GUN_MS) }
        val b = EkBasvurulari(kayitlar = setOf("e_kayitta"), retListesi = setOf("e_rette"), kuyruk = setOf("e_kuyrukta"))

        // İlk tur: başvurusuz olan yalnız işaretlenir, silinmez; yarım geçici dosya gider.
        assertEquals(0, depo.artiklariSil(b))
        assertEquals((idler + ".basvurusuz").toSet(), ekDosyalari().toSet())
        // 29 gün sonra hâlâ duruyor.
        simdi += 29 * DosyaEkDeposu.GUN_MS
        assertEquals(0, depo.artiklariSil(b))
        assertNotNull(depo.dosya("e_artik"))
        // 30. günde silinir; ret listesindeki ve kuyruktaki dokunulmaz.
        simdi += DosyaEkDeposu.GUN_MS
        assertEquals(1, depo.artiklariSil(b))
        assertNull(depo.dosya("e_artik"))
        for (id in listOf("e_kayitta", "e_rette", "e_kuyrukta")) assertNotNull(id, depo.dosya(id))

        // Ret listesinden atılan ek işaretlenir; yeniden başvurulursa işaret kalkar, süre baştan başlar.
        val b2 = b.copy(retListesi = emptySet())
        assertEquals(0, depo.artiklariSil(b2))
        simdi += 20 * DosyaEkDeposu.GUN_MS
        assertEquals(0, depo.artiklariSil(b)) // düzeltilip yeniden eklendi
        simdi += 20 * DosyaEkDeposu.GUN_MS
        assertEquals(0, depo.artiklariSil(b2)) // yeniden işaret: 0. gün
        assertNotNull(depo.dosya("e_rette"))
        simdi += 30 * DosyaEkDeposu.GUN_MS
        assertEquals(1, depo.artiklariSil(b2))
        assertNull(depo.dosya("e_rette"))

        // Bozuk işaret dosyası boş sayılır: saklama uzar, kısalmaz.
        depo.yerlestir("e_yeni", v(9), sha(v(9)))
        File(dizin, ".basvurusuz").writeText("çöp\n")
        assertEquals(0, depo.artiklariSil(b2.copy(kayitlar = emptySet(), kuyruk = emptySet())))
        assertNotNull(depo.dosya("e_yeni"))
    }

    @Test
    fun tekilDepo() {
        val a = EkDeposu.al(context)
        assertTrue(a === EkDeposu.al(context))
        assertEquals(File(context.filesDir, "ekler"), a.dizin)
    }

    @Test
    fun secimSinirlanir() {
        val u = (0..9).map { Uri.parse("content://t/$it") }
        assertEquals(u.take(3), secimiSinirla(u, 3))
        assertEquals(listOf(u[0], u[1]), secimiSinirla(listOf(u[0], u[0], u[1]), 8))
        assertEquals(emptyList<Uri>(), secimiSinirla(u, 0))
    }

    private companion object {
        val K = Color.rgb(220, 30, 30)
        val M = Color.rgb(30, 60, 220)
        val Y = Color.rgb(30, 170, 60)
        val S = Color.rgb(240, 210, 40)
    }
}
