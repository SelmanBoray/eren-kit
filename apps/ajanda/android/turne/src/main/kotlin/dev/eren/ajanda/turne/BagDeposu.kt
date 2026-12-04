package dev.eren.ajanda.turne

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Bağlı cihazlar deposunun disk biçimi (yerel; sözleşmede yeri yoktur). Hepsi `noBackupFilesDir/turne/` altında
 * (yedek ve cihaz aktarımı dışı, `kulis_veri_kurallari.xml`):
 *
 * - `baglar.json`: tek indeks. Bağlar (kart, onay durumu, güvenlik kodu girdileri, onay kaydı ya da bekleyen onayın
 *   mührü, `taban`, şemalar, son teslim, tazeleme isteği, yuva başına son görünüm sırası), bekleyen tanışmalar (`tid`,
 *   `sir`, `son`), vestiyer imleci (`kutu_id`, `imlec`), işlenmiş `zarf_id`'ler, giden kuyruğun üst bilgisi ve alıcı
 *   başına bekleme süreleri. Her yazma geçici dosya + fsync + atomik yer değiştirme + dizin fsync'idir.
 * - `kuyruk/<zarf_id>.json`: kapatılmış zarfın kendisi (HPKE ile alıcının kutu anahtarına şifreli, imzalı). Önce zarf
 *   dosyası yazılır, sonra indeks: indekste olmayan dosya açılışta silinir (yetim), dosyası olmayan öğe düşer.
 *
 * İndeks bu cihazın bağ kimliğine bağlıdır (`kimlik`): kimlik değişmişse (sıfırlama, kayıp anahtar) her şey silinir.
 * Okunamayan indeks de boş sayılır (bağlar yeniden kurulur); hiçbir yarım hâl kullanılmaz.
 */
internal class DepoHali(var kimlik: String) {
    var kutuId: String? = null
    var imlec: Long = 0
    val tanismalar = mutableListOf<TanismaKaydi>()
    val baglar = linkedMapOf<String, BagKaydi>()
    val islenmis = mutableMapOf<String, MutableMap<String, Long>>()
    val kuyruk = mutableListOf<KuyrukOgesi>()
    val bekleme = mutableMapOf<String, Long>()
    var koyBekleMs: Long = 0
    var sonrakiNo: Long = 1
}

/** Tanıtanın (bu cihazın) bekleyen tanışması (§5). `sir` gizlidir; yalnız bu dosyada ve QR'da durur. */
internal class TanismaKaydi(val tid: String, sir: ByteArray, val son: Long) {
    private val sirB = sir.copyOf()
    fun sir(): ByteArray = sirB.copyOf()
    fun bekleyen() = BekleyenTanisma(tid, sirB, son)
    fun sil() = sirB.fill(0)
}

internal class BagKaydi(
    val kart: Kart,
    var durum: BagDurumu,
    var girdiler: GuvenlikKoduGirdileri,
    val kabulMs: Long,
    /** Yalnız [BagDurumu.ONAY_BEKLIYOR]: bekleyen onayın yerel mührü (elle düzenlenmiş kayıt onaya gelemez). */
    var bekleyenMuhur: ByteArray?,
    /** Yalnız [BagDurumu.ONAYLI]: [OnayKaydi.json]; geri yükleme [OnayliAlici.yukle] ile mührü denetler. */
    var onay: JNesne?,
    var taban: Long,
    var semalarSira: Long,
    var semalar: List<String>,
    var sonTeslimMs: Long? = null,
    var tazele: Boolean = false,
    val gorunumler: MutableMap<String, Long> = linkedMapOf(),
)

internal class KuyrukOgesi(
    val no: Long,
    val tur: Tur,
    val alici: String,
    val oncelik: Int,
    val konmaMs: Long,
    val zarfId: String? = null,
    val yuva: String? = null,
    val icerikTur: String? = null,
    val sira: Long? = null,
    val olusmaMs: Long? = null,
    val boy: Int = 0,
    var bilinmiyorMs: Long? = null,
    /** `ayrilma` zarfı 30 güne yaklaşırsa yeniden kapatılabilsin diye alıcının kartı (yalnız ayrılmada). */
    val ayrilmaKarti: JNesne? = null,
) {
    enum class Tur(val kod: String) { KOY("koy"), GERI_AL("geri_al") }

    override fun toString() = "KuyrukOgesi($no, ${tur.kod}, $icerikTur → $alici)"
}

internal class BagDeposu(private val dizin: File) {
    private val indeks = File(dizin, "baglar.json")
    private val kuyrukDizini = File(dizin, "kuyruk")

    /** Bu örneğin son okuduğu ya da yazdığı indeks baytları ([denetle]). */
    private var bilinen: ByteArray? = null

    @Volatile
    private var catisti = false

    /** İndeksi bu örnekten başkası (ikinci örnek, ikinci süreç, uygulamanın başka bir yeri) değiştirdi. */
    class Catisma : IOException("bağ deposu başka bir yazıcıca değiştirildi") {
        override fun fillInStackTrace(): Throwable = this
    }

    fun zarfDosyasi(zarfId: String) = File(kuyrukDizini, "$zarfId.json")

    /**
     * İndeks bu örneğin bıraktığı gibi mi. Değilse bu örneğin bellekteki hâli eskimiştir (ör. başka bir örnek bir bağı
     * kaldırdı): yazması bağı diriltir, mühürlemesi kaldırılmış karta sayfa kapatır. Bir kez tutmazsa örnek kalıcı
     * olarak [Catisma] atar (yeniden açılmalı). Süreç içi tek örnek `:app`'tedir; bu denetim onun ikinci savunmasıdır
     * (denetim ile yazma arası süreçler arası kilit değildir).
     */
    fun denetle() {
        if (catisti) throw Catisma()
        val simdiki = if (indeks.exists()) indeks.readBytes() else null
        if (!(simdiki contentEquals bilinen)) {
            catisti = true
            throw Catisma()
        }
    }

    /**
     * Bu örneğin son okuduğu ya da yazdığı (diskteki) hâl, diske dokunmadan: yarıda atan bir işlemin bellekte bıraktığı
     * yarım değişiklikleri geri almak için. Yoksa `null`.
     */
    fun sonYazilan(): DepoHali? {
        val metin = bilinen?.let(Kodlama::utf8Coz) ?: return null
        return try {
            hal(TurneJson.oku(metin) as? JNesne ?: return null)
        } catch (_: Bozuk) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /** Okur; yoksa, bozuksa ya da başka kimliğinse her şeyi silip boş hâl döndürür. */
    fun ac(kimlik: String): DepoHali {
        catisti = false
        bilinen = null
        val h = try {
            oku()?.takeIf { it.kimlik == kimlik }
        } catch (_: IOException) {
            null
        }
        if (h == null) {
            sifirla()
            return DepoHali(kimlik).also { yaz(it) }
        }
        // Yetimler: indekste olmayan zarf dosyaları silinir; dosyası olmayan (ya da bozuk) öğe düşer.
        val bilinen = h.kuyruk.mapNotNull { it.zarfId }.toSet()
        kuyrukDizini.listFiles()?.forEach { f -> if (f.name.removeSuffix(".json") !in bilinen) f.delete() }
        val eksik = h.kuyruk.filter { it.tur == KuyrukOgesi.Tur.KOY && zarfOku(it.zarfId!!) == null }
        if (eksik.isNotEmpty()) {
            h.kuyruk.removeAll(eksik.toSet())
            yaz(h)
        }
        return h
    }

    fun sifirla() {
        kuyrukDizini.listFiles()?.forEach { it.delete() }
        indeks.delete()
        bilinen = null
    }

    fun zarfYaz(zarfId: String, metin: String) = atomikYaz(zarfDosyasi(zarfId), Kodlama.utf8(metin))

    fun zarfOku(zarfId: String): String? {
        val f = zarfDosyasi(zarfId)
        if (!f.isFile || f.length() > Turne.ZARF_METIN_AZAMI * 3L) return null
        return try {
            Kodlama.utf8Coz(f.readBytes())
        } catch (_: IOException) {
            null
        }
    }

    fun zarfSil(zarfId: String) {
        zarfDosyasi(zarfId).delete()
    }

    /** Önce [denetle]: eskimiş bir örnek indeksi ezmez. */
    fun yaz(h: DepoHali) {
        denetle()
        val bayt = Kodlama.utf8(TurneJson.yaz(json(h)))
        atomikYaz(indeks, bayt)
        bilinen = bayt
    }

    // ------------------------------------------------------------------------------------------------
    // Biçim
    // ------------------------------------------------------------------------------------------------

    private fun json(h: DepoHali): JNesne {
        val m = linkedMapOf<String, JDeger>("v" to JSayi("1"), "kimlik" to JMetin(h.kimlik))
        m["kutu_id"] = h.kutuId?.let(::JMetin) ?: JBos
        m["imlec"] = TurneJson.sayi(h.imlec)
        m["tanismalar"] = JDizi(h.tanismalar.map {
            TurneJson.nesne("tid" to JMetin(it.tid), "sir" to JMetin(Kodlama.base64Yaz(it.sir())), "son" to TurneJson.sayi(it.son))
        })
        m["baglar"] = JDizi(h.baglar.values.map(::bagJson))
        m["islenmis"] = JNesne(LinkedHashMap(h.islenmis.mapValues { (_, z) -> JNesne(LinkedHashMap(z.mapValues { TurneJson.sayi(it.value) })) }))
        m["kuyruk"] = JDizi(h.kuyruk.map(::ogeJson))
        m["bekleme"] = JNesne(LinkedHashMap(h.bekleme.mapValues { TurneJson.sayi(it.value) }))
        m["koy_bekle_ms"] = TurneJson.sayi(h.koyBekleMs)
        m["sonraki_no"] = TurneJson.sayi(h.sonrakiNo)
        return JNesne(m)
    }

    private fun bagJson(b: BagKaydi): JNesne {
        val m = linkedMapOf<String, JDeger>(
            "kart" to b.kart.json(),
            "durum" to JMetin(b.durum.kod),
            "girdiler" to b.girdiler.json(),
            "kabul_ms" to TurneJson.sayi(b.kabulMs),
        )
        b.bekleyenMuhur?.let { m["muhur"] = JMetin(Kodlama.base64Yaz(it)) }
        b.onay?.let { m["onay"] = it }
        m["taban"] = TurneJson.sayi(b.taban)
        m["semalar_sira"] = TurneJson.sayi(b.semalarSira)
        m["semalar"] = JDizi(b.semalar.map(::JMetin))
        m["son_teslim_ms"] = b.sonTeslimMs?.let(TurneJson::sayi) ?: JBos
        m["tazele"] = JMantik(b.tazele)
        m["gorunumler"] = JNesne(LinkedHashMap(b.gorunumler.mapValues { TurneJson.sayi(it.value) }))
        return JNesne(m)
    }

    private fun ogeJson(o: KuyrukOgesi): JNesne {
        val m = linkedMapOf<String, JDeger>(
            "no" to TurneJson.sayi(o.no), "tur" to JMetin(o.tur.kod), "alici" to JMetin(o.alici),
            "oncelik" to TurneJson.sayi(o.oncelik.toLong()), "konma_ms" to TurneJson.sayi(o.konmaMs),
        )
        if (o.tur == KuyrukOgesi.Tur.KOY) {
            m["zarf_id"] = JMetin(o.zarfId!!)
            m["yuva"] = JMetin(o.yuva!!)
            m["icerik"] = JMetin(o.icerikTur!!)
            m["sira"] = TurneJson.sayi(o.sira!!)
            m["olusma_ms"] = TurneJson.sayi(o.olusmaMs!!)
            m["boy"] = TurneJson.sayi(o.boy.toLong())
        }
        o.bilinmiyorMs?.let { m["bilinmiyor_ms"] = TurneJson.sayi(it) }
        o.ayrilmaKarti?.let { m["ayrilma_kart"] = it }
        return JNesne(m)
    }

    private class Bozuk : Exception() {
        override fun fillInStackTrace(): Throwable = this
    }

    private fun <T> T?.zorunlu(): T = this ?: throw Bozuk()

    private fun oku(): DepoHali? {
        if (!indeks.isFile || indeks.length() > AZAMI_INDEKS) return null
        val bayt = indeks.readBytes()
        bilinen = bayt
        val metin = Kodlama.utf8Coz(bayt) ?: return null
        return try {
            hal(TurneJson.oku(metin) as? JNesne ?: return null)
        } catch (_: Bozuk) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun hal(n: JNesne): DepoHali {
        val a = Alanlar(n)
        if (!a.surumBir()) throw Bozuk()
        val h = DepoHali(a.bagId("kimlik").zorunlu())
        h.kutuId = if (n["kutu_id"] == JBos) null else a.hex16("kutu_id").zorunlu()
        h.imlec = a.tam("imlec").zorunlu()
        for (t in (n["tanismalar"] as? JDizi).zorunlu().ogeler) {
            val ta = Alanlar((t as? JNesne).zorunlu())
            h.tanismalar += TanismaKaydi(ta.hex16("tid").zorunlu(), ta.ikili("sir", 16, 16).zorunlu(), ta.tam("son").zorunlu())
        }
        for (b in (n["baglar"] as? JDizi).zorunlu().ogeler) {
            val k = bag((b as? JNesne).zorunlu())
            h.baglar[k.kart.bagId] = k
        }
        for ((g, z) in (n["islenmis"] as? JNesne).zorunlu().alanlar) {
            if (!Kodlama.bagIdMi(g)) throw Bozuk()
            h.islenmis[g] = (z as? JNesne).zorunlu().alanlar.mapValuesTo(mutableMapOf()) { (it.value as? JSayi)?.tamSayi().zorunlu() }
        }
        for (o in (n["kuyruk"] as? JDizi).zorunlu().ogeler) h.kuyruk += oge((o as? JNesne).zorunlu())
        for ((al, ms) in (n["bekleme"] as? JNesne).zorunlu().alanlar) h.bekleme[al] = (ms as? JSayi)?.tamSayi().zorunlu()
        h.koyBekleMs = a.tam("koy_bekle_ms").zorunlu()
        h.sonrakiNo = a.tam("sonraki_no").zorunlu()
        return h
    }

    private fun bag(n: JNesne): BagKaydi {
        val a = Alanlar(n)
        val kart = Kart.coz(n["kart"]).zorunlu()
        val durum = BagDurumu.entries.firstOrNull { it.kod == a.metin("durum") }.zorunlu()
        val b = BagKaydi(
            kart = kart,
            durum = durum,
            girdiler = GuvenlikKoduGirdileri.coz(n["girdiler"]).zorunlu(),
            kabulMs = a.tam("kabul_ms").zorunlu(),
            bekleyenMuhur = if (a.var_("muhur")) a.ikili("muhur", 32, 32).zorunlu() else null,
            onay = if (a.var_("onay")) (n["onay"] as? JNesne).zorunlu() else null,
            taban = a.tam("taban").zorunlu(),
            semalarSira = a.tam("semalar_sira").zorunlu(),
            semalar = (n["semalar"] as? JDizi).zorunlu().ogeler.map { (it as? JMetin)?.deger?.takeIf(Kodlama::semaAdiMi).zorunlu() },
            sonTeslimMs = if (n["son_teslim_ms"] == JBos) null else a.tam("son_teslim_ms").zorunlu(),
            tazele = (n["tazele"] as? JMantik).zorunlu().deger,
        )
        for ((y, s) in (n["gorunumler"] as? JNesne).zorunlu().alanlar) {
            if (!Kodlama.yuvaAdiMi(y)) throw Bozuk()
            b.gorunumler[y] = (s as? JSayi)?.tamSayi().zorunlu()
        }
        return b
    }

    private fun oge(n: JNesne): KuyrukOgesi {
        val a = Alanlar(n)
        val tur = KuyrukOgesi.Tur.entries.firstOrNull { it.kod == a.metin("tur") }.zorunlu()
        val koy = tur == KuyrukOgesi.Tur.KOY
        return KuyrukOgesi(
            no = a.tam("no").zorunlu(),
            tur = tur,
            alici = a.bagId("alici").zorunlu(),
            oncelik = a.tam("oncelik").zorunlu().toInt(),
            konmaMs = a.tam("konma_ms").zorunlu(),
            zarfId = if (koy) a.bagId("zarf_id").zorunlu() else null,
            yuva = if (koy) a.bagId("yuva").zorunlu() else null,
            icerikTur = if (koy) a.metin("icerik")?.takeIf(Kodlama::kodMu).zorunlu() else null,
            sira = if (koy) a.tam("sira").zorunlu() else null,
            olusmaMs = if (koy) a.tam("olusma_ms").zorunlu() else null,
            boy = if (koy) a.tam("boy").zorunlu().toInt() else 0,
            bilinmiyorMs = if (a.var_("bilinmiyor_ms")) a.tam("bilinmiyor_ms").zorunlu() else null,
            ayrilmaKarti = if (a.var_("ayrilma_kart")) (n["ayrilma_kart"] as? JNesne).zorunlu() else null,
        )
    }

    companion object {
        const val AZAMI_INDEKS = 8L * 1024 * 1024

        /** `KimlikDeposu`'nun yazmasıyla aynı: geçici dosya + fsync + atomik yer değiştirme + dizin fsync'i. */
        fun atomikYaz(dosya: File, bayt: ByteArray) {
            dosya.parentFile?.mkdirs()
            val gecici = File(dosya.parentFile, dosya.name + ".yeni")
            FileOutputStream(gecici).use { o ->
                o.write(bayt)
                o.fd.sync()
            }
            Files.move(gecici.toPath(), dosya.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            try {
                FileChannel.open(dosya.absoluteFile.parentFile.toPath(), StandardOpenOption.READ).use { it.force(true) }
            } catch (_: IOException) {
            }
        }
    }
}
