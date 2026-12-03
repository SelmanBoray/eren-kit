package dev.eren.ajanda.gozlem

import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate

/**
 * Zamanlı ham işaret defterleri. Telefon defterleri bir [Kaynak]'a aittir ([GozlemDeposu.sil] kaynağın bütün
 * defterlerini siler). Uzak defterlerin (`/gozlem`'den gelen PC kayıtları; `PcDefteri`) telefonda kaynağı yoktur
 * ([kaynak] `null`): onları [GozlemDeposu.defteriSil] siler. [esitlenir]: satır yazımı diske indirilir (imleç onu
 * izleyen yazımda ilerler; PC teslim alınan kaydı bir hafta sonra sildiği için kayıt kaybolursa geri gelmez).
 */
enum class Defter(val anahtar: String, val kaynak: Kaynak?, val esitlenir: Boolean = false) {
    EKRAN("ekran", Kaynak.EKRAN),
    ADIM("adim", Kaynak.ADIM),
    SARJ("sarj", Kaynak.SARJ),
    IS("is", Kaynak.AJANDA),

    /** Medya oturum olayları: ne zaman, hangi uygulama (ad taşımaz). */
    MEDYA("medya", Kaynak.MEDYA),

    /** Medya oturumlarının adları (başlık, sanatçı, içerik uzunluğu); ömrü kısadır ([GozlemDeposu.buda]). */
    MEDYA_AD("medya-ad", Kaynak.MEDYA),

    /** Sayılan bildirimler: an, paket, kategori, konuşma kimliği (metin ve ad taşımaz); ömrü 30 gün (`BildirimDefteri`). */
    BILDIRIM("bildirim", Kaynak.BILDIRIM),

    /** Biten günlerin bildirim sayıları (gün, paket, konuşma kimliği, sayı); ham satır gidince sayılar kalır. */
    BILDIRIM_GUN("bildirim-gun", Kaynak.BILDIRIM),

    /** PC kayıtları (dilim adsız, hâl, commit); satır gövdesi kaydın kimlik JSON'u. Ömür 400 gün. */
    PC("pc", null, esitlenir = true),

    /** Video ve müzik adı taşıyan PC dilimlerinin tam kimliği; ömrü 90 gündür (`PcDefteri.AD_SAKLAMA_GUN`). */
    PC_AD("pc-ad", null, esitlenir = true),

    /** Hesap kayıtları (sayaç, oturum, kaynak hâli; K7'den sonra gelir). */
    HESAP("hesap", null, esitlenir = true),
}

/** Defterin bir satırı: an ve gövde (gövde satır sonu içermez). */
data class HamSatir(val anMs: Long, val govde: String)

/**
 * Gözlemin kalıcı deposu. İki tür içerik:
 * - **Defterler** ([Defter]): zamanlı ham satırlar; aynı satır ikinci kez yazılmaz (toplamalar örtüşebilir).
 * - **Tablolar**: küçük anahtar-değer kümeleri (ayarlar, imleçler, uygulama adları, ajanda izi). Ad `"<kaynak>-..."`
 *   ile başlayan tablo o kaynağındır ve [sil] ile gider; `"gozlem-..."` motorun kendisinindir.
 *
 * Bütün yöntemler eşzamanlıdır ve iş parçacığı güvenlidir; ana iş parçacığından çağırma (dosya okur).
 */
interface GozlemDeposu {
    /** Döner: yeni yazılan satır sayısı (var olanlar atlanır). */
    fun ekle(defter: Defter, satirlar: List<HamSatir>): Int

    /** `[basMs, bitMs)` aralığındaki satırlar, an sırasıyla (aynı anda yazılış sırasıyla). */
    fun oku(defter: Defter, basMs: Long, bitMs: Long): List<HamSatir>

    /** Defterin en eski satırının anı; boşsa `null`. */
    fun ilkAn(defter: Defter): Long?

    fun tablo(ad: String): Map<String, String>

    /** Tabloyu bütünüyle değiştirir (boş harita tabloyu siler). */
    fun tabloYaz(ad: String, icerik: Map<String, String>)

    /**
     * Tablo ya hiç yazılmamış ya da bütünüyle okunabiliyor mu. Yanlış: dosya var ama yarım ya da boş (yazım sırasında
     * güç kesildi); [tablo] o zaman eksik döner ve içeriğine güvenilmez (ayarlarda "kapalı" bilgisi kaybolmuş
     * olabilir).
     */
    fun tabloSaglamMi(ad: String): Boolean = true

    /** Kaynağın bütün defterlerini ve `"<kaynak.anahtar>-"` ile başlayan tablolarını siler. */
    fun sil(kaynak: Kaynak)

    /** [oncesiMs]'den eski ham satırları siler (gün kovası bütünüyle eskiyse). */
    fun buda(oncesiMs: Long)

    /** Yalnız [defter]'in [oncesiMs]'den eski satırlarını siler (ömrü ötekilerden kısa defter için). */
    fun buda(defter: Defter, oncesiMs: Long)

    /** [defter]'in bütün satırlarını siler (kaynağı telefonda olmayan uzak defterler için). */
    fun defteriSil(defter: Defter) = buda(defter, Long.MAX_VALUE)

    /** Her yazımda artar; hesap önbellekleri bununla bayatlar. */
    val surum: Long

    /**
     * Yerel (telefonun) içeriğin sürümü: uzak defterlere ([Defter.kaynak] `null`) ve kanalın tablosuna
     * ([PcKanalKaydi.TABLO]) yazım bunu artırmaz; onları [uzakSurum] ve [uzakDegisimler] izler. Motor bütün önbelleğini
     * yalnız bu değişince atar; PC'den gelen veri yalnız etkilediği günleri düşürür.
     */
    val yerelSurum: Long get() = surum

    /** Uzak defterlerin değişim sayacı. */
    val uzakSurum: Long get() = 0L

    /**
     * [uzakSurum] [sonra] iken bu yana uzak defterlerde eklenen ya da silinen satırların anlarını (satır anı, PC saati)
     * kapsayan aralıklar. Satırı, anı okuduğu aralığa düşen hesap okur: aralıkla kesişmeyen okuma değişmemiştir.
     * `null`: bilinmiyor (günlük o kadar geriyi tutmuyor): hepsi değişmiş say.
     */
    fun uzakDegisimler(sonra: Long): List<Aralik>? = null

    /**
     * [at]'ın doğru döndüğü satırları siler (Ezber'in "Unut"u: bir nesnenin ham verisi). Döner: silinen satır sayısı.
     * Silme, öteki yazımlar gibi sürümleri ilerletir: telefon defterinde [yerelSurum], uzak defterde [uzakSurum] (silinen
     * satırların anlarını kapsayan aralıkla, [uzakDegisimler]).
     */
    fun ayikla(defter: Defter, at: (HamSatir) -> Boolean): Int
}

/** Uzak defter değişimlerinin kısa günlüğü (depo kilidinde kullanılır). */
internal class UzakDegisimGunlugu(private val azami: Int = 256) {
    private val kayitlar = ArrayDeque<Pair<Long, Aralik>>()

    @Volatile
    var surum = 0L
        private set

    fun ekle(a: Aralik) {
        surum++
        kayitlar.addLast(surum to a)
        while (kayitlar.size > azami) kayitlar.removeFirst()
    }

    fun sonra(s: Long): List<Aralik>? {
        if (s == surum) return emptyList()
        if (s > surum) return null
        val ilk = kayitlar.firstOrNull()?.first ?: return null
        if (s + 1 < ilk) return null
        return kayitlar.filter { it.first > s }.map { it.second }
    }
}

/** Kanalın tablosu mu (yazımı yerel sürümü artırmaz). */
internal fun uzakTablo(ad: String): Boolean = ad == PcKanalKaydi.TABLO

/** Tablo ve satır gövdelerinde sekme ve satır sonu kaçışı (saf). */
object TsvKacis {
    fun kac(s: String): String = buildString(s.length) {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '\t' -> append("\\t")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            else -> append(c)
        }
    }

    fun coz(s: String): String {
        if ('\\' !in s) return s
        val b = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> b.append('\t')
                    'n' -> b.append('\n')
                    'r' -> b.append('\r')
                    else -> b.append(s[i + 1])
                }
                i += 2
            } else {
                b.append(c)
                i++
            }
        }
        return b.toString()
    }
}

private const val GUN_MS = 86_400_000L

/** Satırın kovası: anın UTC günü (yerel gün okunurken komşu kovalar da okunur). */
internal fun kovaGunu(anMs: Long): LocalDate = LocalDate.ofEpochDay(Math.floorDiv(anMs, GUN_MS))

/**
 * Dosya deposu. Düzen: `<kok>/<defter>/<UTC gün>.tsv` (satır: `an \t gövde`), `<kok>/tablolar/<ad>.tsv` (satır:
 * kaçışlı `anahtar \t değer`). Üretimde kök `noBackupFilesDir/gozlem`: Android yedeğine ve cihazdan cihaza aktarıma
 * girmez; uygulamanın dışa aktarması ve eşitlemesi bu dizine hiç bakmaz.
 *
 * Yarım kalmış yazım (süreç ölümü) son satırı bozabilir: okurken ayrıştırılamayan satır atlanır, sonraki yazım yeni
 * satırdan başlar. Tablo geçici dosyaya yazılıp yerine taşınır.
 */
class DosyaGozlemDeposu(private val kok: File) : GozlemDeposu {
    @Volatile
    private var _surum = 0L
    override val surum: Long get() = _surum

    @Volatile
    private var _yerel = 0L
    override val yerelSurum: Long get() = _yerel
    private val uzak = UzakDegisimGunlugu()
    override val uzakSurum: Long get() = uzak.surum

    @Synchronized
    override fun uzakDegisimler(sonra: Long): List<Aralik>? = uzak.sonra(sonra)

    private companion object {
        /** İmleç tablolarının ad eki (`<kaynak>-imlec`). */
        const val IMLEC_EKI = "-imlec"
    }

    private fun defterDizini(d: Defter) = File(kok, d.anahtar)
    private fun tabloDizini() = File(kok, "tablolar")
    private fun kovaDosyasi(d: Defter, gun: LocalDate) = File(defterDizini(d), "$gun.tsv")

    @Synchronized
    override fun ekle(defter: Defter, satirlar: List<HamSatir>): Int {
        if (satirlar.isEmpty()) return 0
        var yeni = 0
        var enErken = Long.MAX_VALUE
        var enGec = Long.MIN_VALUE
        for ((gun, grup) in satirlar.groupBy { kovaGunu(it.anMs) }) {
            val f = kovaDosyasi(defter, gun)
            f.parentFile?.mkdirs()
            val mevcutMetin = if (f.isFile) f.readText(Charsets.UTF_8) else ""
            val mevcut = mevcutMetin.lineSequence().filter { it.isNotEmpty() }.toHashSet()
            val eklenecek = StringBuilder()
            if (mevcutMetin.isNotEmpty() && !mevcutMetin.endsWith("\n")) eklenecek.append('\n')
            var bu = 0
            for (s in grup) {
                val satir = "${s.anMs}\t${s.govde.replace('\n', ' ')}"
                if (mevcut.add(satir)) {
                    eklenecek.append(satir).append('\n')
                    bu++
                    enErken = minOf(enErken, s.anMs)
                    enGec = maxOf(enGec, s.anMs)
                }
            }
            if (bu > 0) {
                java.io.FileOutputStream(f, true).use { akis ->
                    akis.write(eklenecek.toString().toByteArray(Charsets.UTF_8))
                    if (defter.esitlenir) {
                        try {
                            akis.fd.sync()
                        } catch (e: java.io.IOException) {
                            // eşitlenemedi; yazım yine geçerli
                        }
                    }
                }
                yeni += bu
            }
        }
        if (yeni > 0) {
            _surum++
            if (defter.kaynak == null) uzak.ekle(Aralik(enErken, enGec + 1)) else _yerel++
        }
        return yeni
    }

    @Synchronized
    override fun oku(defter: Defter, basMs: Long, bitMs: Long): List<HamSatir> {
        if (bitMs <= basMs) return emptyList()
        val sonuc = ArrayList<HamSatir>()
        // Kısa aralıkta günler tek tek; uzun aralıkta (geçmişin tamamı) dizindeki dosyalar süzülür.
        val dosyalar: List<File> = if (bitMs - basMs <= 8 * GUN_MS) {
            val l = ArrayList<File>()
            var gun = kovaGunu(basMs)
            val son = kovaGunu(bitMs - 1)
            while (!gun.isAfter(son)) {
                l.add(kovaDosyasi(defter, gun))
                gun = gun.plusDays(1)
            }
            l
        } else {
            val ilk = basMs / GUN_MS - 1
            val son = bitMs / GUN_MS + 1
            defterDizini(defter).listFiles().orEmpty().filter { f ->
                val g = runCatching { LocalDate.parse(f.name.removeSuffix(".tsv")).toEpochDay() }.getOrNull()
                g != null && g in ilk..son
            }
        }
        for (f in dosyalar) {
            if (!f.isFile) continue
            f.forEachLine(Charsets.UTF_8) { satir ->
                val sekme = satir.indexOf('\t')
                if (sekme > 0) {
                    val an = satir.substring(0, sekme).toLongOrNull()
                    if (an != null && an >= basMs && an < bitMs) sonuc.add(HamSatir(an, satir.substring(sekme + 1)))
                }
            }
        }
        sonuc.sortBy { it.anMs }
        return sonuc
    }

    @Synchronized
    override fun ilkAn(defter: Defter): Long? {
        val dosyalar = defterDizini(defter).listFiles()?.filter { it.isFile && it.name.endsWith(".tsv") } ?: return null
        for (f in dosyalar.sortedBy { it.name }) {
            val enKucuk = f.readLines(Charsets.UTF_8).mapNotNull { it.substringBefore('\t').toLongOrNull() }.minOrNull()
            if (enKucuk != null) return enKucuk
        }
        return null
    }

    @Synchronized
    override fun tablo(ad: String): Map<String, String> {
        val f = File(tabloDizini(), "$ad.tsv")
        if (!f.isFile) return emptyMap()
        val m = LinkedHashMap<String, String>()
        f.forEachLine(Charsets.UTF_8) { satir ->
            val sekme = satir.indexOf('\t')
            if (sekme >= 0) m[TsvKacis.coz(satir.substring(0, sekme))] = TsvKacis.coz(satir.substring(sekme + 1))
        }
        return m
    }

    @Synchronized
    override fun tabloYaz(ad: String, icerik: Map<String, String>) {
        val dizin = tabloDizini()
        val f = File(dizin, "$ad.tsv")
        if (icerik.isEmpty()) {
            f.delete()
            _surum++
            if (!uzakTablo(ad)) _yerel++
            return
        }
        dizin.mkdirs()
        val gecici = File(dizin, "$ad.tsv.yeni")
        val metin = icerik.entries.joinToString("") { "${TsvKacis.kac(it.key)}\t${TsvKacis.kac(it.value)}\n" }
        // Veri diske inmeden yerine taşınırsa güç kesintisinde boş dosya kalabilir (ayar "kapalı"yı unutur): önce
        // eşitle, sonra taşı. Eşitleme desteklenmiyorsa (bazı dosya sistemleri) yazım yine de geçerlidir. İmleçler
        // her toplamada yazılır ve kaybı zararsızdır (boş imleç: kaynak yeni başlamış sayılır, kapatılan ve silinen
        // dönemin sınırı ayarlarda durur); onlar eşitlenmez.
        java.io.FileOutputStream(gecici).use { akis ->
            akis.write(metin.toByteArray(Charsets.UTF_8))
            akis.flush()
            if (!ad.endsWith(IMLEC_EKI)) {
                try {
                    akis.fd.sync()
                } catch (e: java.io.IOException) {
                    // eşitlenemedi; taşıma yine atomik
                }
            }
        }
        try {
            Files.move(gecici.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(gecici.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        _surum++
        if (!uzakTablo(ad)) _yerel++
    }

    @Synchronized
    override fun tabloSaglamMi(ad: String): Boolean {
        val f = File(tabloDizini(), "$ad.tsv")
        if (!f.isFile) return true
        // Sağlam tablo en az bir satırdır (boş tablo silinir), satır sonuyla biter ve her satırında sekme vardır.
        val metin = f.readText(Charsets.UTF_8)
        if (metin.isEmpty() || !metin.endsWith("\n")) return false
        return metin.lineSequence().filter { it.isNotEmpty() }.all { it.indexOf('\t') >= 0 }
    }

    @Synchronized
    override fun sil(kaynak: Kaynak) {
        for (d in Defter.entries) if (d.kaynak == kaynak) defterDizini(d).deleteRecursively()
        tabloDizini().listFiles()?.filter { it.name.startsWith("${kaynak.anahtar}-") }?.forEach { it.delete() }
        _surum++
        _yerel++
    }

    @Synchronized
    override fun buda(oncesiMs: Long) = budaIc(Defter.entries, oncesiMs)

    @Synchronized
    override fun buda(defter: Defter, oncesiMs: Long) = budaIc(listOf(defter), oncesiMs)

    private fun budaIc(defterler: List<Defter>, oncesiMs: Long) {
        val sinir = kovaGunu(oncesiMs)
        var silindi = false
        var yerelSilindi = false
        var uzakIlk: LocalDate? = null
        var uzakSon: LocalDate? = null
        for (d in defterler) {
            defterDizini(d).listFiles()?.forEach { f ->
                val gun = runCatching { LocalDate.parse(f.name.removeSuffix(".tsv")) }.getOrNull()
                if (gun != null && gun.isBefore(sinir) && f.delete()) {
                    silindi = true
                    if (d.kaynak != null) yerelSilindi = true
                    else {
                        if (uzakIlk == null || gun.isBefore(uzakIlk)) uzakIlk = gun
                        if (uzakSon == null || gun.isAfter(uzakSon)) uzakSon = gun
                    }
                }
            }
        }
        if (silindi) _surum++
        if (yerelSilindi) _yerel++
        val ilk = uzakIlk
        val son = uzakSon
        if (ilk != null && son != null) uzak.ekle(Aralik(ilk.toEpochDay() * GUN_MS, (son.toEpochDay() + 1) * GUN_MS))
    }

    /**
     * Kova kova: bozuk (ayrıştırılamayan) satır kalır; kalan satırlar geçici dosyaya yazılır, **diske eşitlenir**, sonra
     * yerine taşınır ([tabloYaz] ile aynı sıra: güç kesilirse kova ya eskidir ya yenidir, boş kalmaz). Kovanın kalan
     * satırları baştan yazıldığı için defterin kendi yazımı eşitleme bekliyorsa bu da onu karşılar.
     */
    @Synchronized
    override fun ayikla(defter: Defter, at: (HamSatir) -> Boolean): Int {
        var silinen = 0
        var enErken = Long.MAX_VALUE
        var enGec = Long.MIN_VALUE
        defterDizini(defter).listFiles()?.filter { it.isFile && it.name.endsWith(".tsv") }?.forEach { f ->
            val satirlar = f.readLines(Charsets.UTF_8).filter { it.isNotEmpty() }
            val kalan = satirlar.filterNot { satir ->
                val sekme = satir.indexOf('\t')
                val an = if (sekme > 0) satir.substring(0, sekme).toLongOrNull() else null
                val gider = an != null && at(HamSatir(an, satir.substring(sekme + 1)))
                if (gider && an != null) {
                    enErken = minOf(enErken, an)
                    enGec = maxOf(enGec, an)
                }
                gider
            }
            if (kalan.size == satirlar.size) return@forEach
            silinen += satirlar.size - kalan.size
            if (kalan.isEmpty()) {
                f.delete()
                return@forEach
            }
            val gecici = File(f.parentFile, f.name + ".yeni")
            java.io.FileOutputStream(gecici).use { akis ->
                akis.write(kalan.joinToString("") { "$it\n" }.toByteArray(Charsets.UTF_8))
                akis.flush()
                try {
                    akis.fd.sync()
                } catch (e: java.io.IOException) {
                    // eşitlenemedi; taşıma yine atomik
                }
            }
            try {
                Files.move(gecici.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(gecici.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
        if (silinen > 0) {
            _surum++
            if (defter.kaynak == null) uzak.ekle(Aralik(enErken, enGec + 1)) else _yerel++
        }
        return silinen
    }
}

/** Bellek deposu: testler, önizleme ve örnek veri ([OrnekGozlem]) için. Davranışı [DosyaGozlemDeposu] ile aynı. */
class BellekGozlemDeposu : GozlemDeposu {
    private val defterler = HashMap<Defter, MutableList<HamSatir>>()
    private val anahtarlar = HashMap<Defter, HashSet<String>>()
    private val tablolar = HashMap<String, Map<String, String>>()

    @Volatile
    private var _surum = 0L
    override val surum: Long get() = _surum

    @Volatile
    private var _yerel = 0L
    override val yerelSurum: Long get() = _yerel
    private val uzak = UzakDegisimGunlugu()
    override val uzakSurum: Long get() = uzak.surum

    @Synchronized
    override fun uzakDegisimler(sonra: Long): List<Aralik>? = uzak.sonra(sonra)

    @Synchronized
    override fun ekle(defter: Defter, satirlar: List<HamSatir>): Int {
        val liste = defterler.getOrPut(defter) { ArrayList() }
        val gorulen = anahtarlar.getOrPut(defter) { HashSet() }
        var yeni = 0
        var enErken = Long.MAX_VALUE
        var enGec = Long.MIN_VALUE
        for (s in satirlar) {
            val t = s.copy(govde = s.govde.replace('\n', ' '))
            if (gorulen.add("${t.anMs}\t${t.govde}")) {
                liste.add(t)
                yeni++
                enErken = minOf(enErken, t.anMs)
                enGec = maxOf(enGec, t.anMs)
            }
        }
        if (yeni > 0) {
            _surum++
            if (defter.kaynak == null) uzak.ekle(Aralik(enErken, enGec + 1)) else _yerel++
        }
        return yeni
    }

    @Synchronized
    override fun oku(defter: Defter, basMs: Long, bitMs: Long): List<HamSatir> =
        defterler[defter].orEmpty().filter { it.anMs >= basMs && it.anMs < bitMs }.sortedBy { it.anMs }

    @Synchronized
    override fun ilkAn(defter: Defter): Long? = defterler[defter]?.minOfOrNull { it.anMs }

    @Synchronized
    override fun tablo(ad: String): Map<String, String> = tablolar[ad].orEmpty()

    @Synchronized
    override fun tabloYaz(ad: String, icerik: Map<String, String>) {
        if (icerik.isEmpty()) tablolar.remove(ad) else tablolar[ad] = LinkedHashMap(icerik)
        _surum++
        if (!uzakTablo(ad)) _yerel++
    }

    @Synchronized
    override fun sil(kaynak: Kaynak) {
        for (d in Defter.entries) if (d.kaynak == kaynak) {
            defterler.remove(d)
            anahtarlar.remove(d)
        }
        tablolar.keys.removeAll { it.startsWith("${kaynak.anahtar}-") }
        _surum++
        _yerel++
    }

    @Synchronized
    override fun buda(oncesiMs: Long) = budaIc(null, oncesiMs)

    @Synchronized
    override fun buda(defter: Defter, oncesiMs: Long) = budaIc(defter, oncesiMs)

    private fun budaIc(yalniz: Defter?, oncesiMs: Long) {
        val sinir = kovaGunu(oncesiMs)
        var degisti = false
        var yerelDegisti = false
        var uzakBas = Long.MAX_VALUE
        var uzakSon = Long.MIN_VALUE
        for ((d, liste) in defterler) {
            if (yalniz != null && d != yalniz) continue
            val silinecek = liste.filter { kovaGunu(it.anMs).isBefore(sinir) }
            if (silinecek.isNotEmpty()) {
                liste.removeAll(silinecek.toSet())
                anahtarlar[d]?.removeAll(silinecek.map { "${it.anMs}\t${it.govde}" }.toSet())
                degisti = true
                if (d.kaynak != null) yerelDegisti = true
                else {
                    uzakBas = minOf(uzakBas, kovaGunu(silinecek.minOf { it.anMs }).toEpochDay() * GUN_MS)
                    uzakSon = maxOf(uzakSon, (kovaGunu(silinecek.maxOf { it.anMs }).toEpochDay() + 1) * GUN_MS)
                }
            }
        }
        if (degisti) _surum++
        if (yerelDegisti) _yerel++
        if (uzakSon > uzakBas) uzak.ekle(Aralik(uzakBas, uzakSon))
    }

    @Synchronized
    override fun ayikla(defter: Defter, at: (HamSatir) -> Boolean): Int {
        val liste = defterler[defter] ?: return 0
        val silinecek = liste.filter(at)
        if (silinecek.isEmpty()) return 0
        liste.removeAll(silinecek.toSet())
        anahtarlar[defter]?.removeAll(silinecek.map { "${it.anMs}\t${it.govde}" }.toSet())
        _surum++
        if (defter.kaynak == null) uzak.ekle(Aralik(silinecek.minOf { it.anMs }, silinecek.maxOf { it.anMs } + 1)) else _yerel++
        return silinecek.size
    }
}
