package dev.eren.ajanda.gozlem

/**
 * Çalan medya kaynağı ([Kaynak.MEDYA]; KULIS-KAYNAKLAR.md §4.1): telefonda başka uygulamaların çaldığı içeriğin
 * oturumları. Saf; Android'e bağlı kısım `AndroidMedya.kt`'de (dinleyici servisi).
 *
 * Yol: dinleyici her medya denetleyicisinin o anki halini ([MedyaAni]) [MedyaIzleyici]'ye verir; izleyici bundan
 * olay ([MedyaOlayi]: başladı, bitti, ad) üretir; olaylar deftere yazılır ([GozlemToplayici.medyaOlaylariEtkili]);
 * gün hesabı olaylardan oturumları kurar ([MedyaHesabi]).
 *
 * İki defter vardır ve ömürleri ayrıdır: `medya` (ne zaman, hangi uygulama; [GozlemToplayici.HAM_SAKLAMA_GUN]) ve
 * `medya-ad` (içeriğin adı, sanatçı ya da kanal, içeriğin uzunluğu; [GozlemToplayici.MEDYA_AD_SAKLAMA_GUN]).
 * Ad saklama kapalıysa ([GozlemKayitlari.medyaAdlariAcik]) ikinci deftere hiçbir şey yazılmaz.
 *
 * Toplanmayanlar: kapak görseli, oynatma konumu, bildirim içeriği.
 */

/** Medya olayının türü. [kod] depodaki kısaltmadır (değişmez). */
enum class MedyaOlayTuru(val kod: String) {
    /** Oturum başladı ("çalıyor" durumuna geçti ya da çalarken içerik değişti). */
    BASLADI("b"),

    /** Oturum bitti (duraklama, durma, içerik değişimi, denetleyicinin yok olması, dinleyicinin kopması). */
    BITTI("s"),

    /** Süren oturumun adı sonradan geldi ya da değişti (başlık geç gelen uygulama, sonradan gelen kanal adı). */
    AD("a"),
    ;

    companion object {
        fun koddan(k: String): MedyaOlayTuru? = entries.firstOrNull { it.kod == k }
    }
}

/**
 * Medya olayı.
 * @property oturum oturumun kimliği: dinleyici bağlantısı ve sıra numarasından ([MedyaIzleyici]); süreç yeniden
 *   başlasa da yinelenmez (yarım kalmış bir "başladı" sonraki sürecin "bitti"siyle eşleşmez).
 * @property paket çalan uygulama (yalnız [MedyaOlayTuru.BASLADI]).
 * @property baslik içeriğin adı; uygulama vermiyorsa `null`.
 * @property sanatci sanatçı ya da kanal; yoksa `null`.
 * @property icerikSureMs içeriğin toplam uzunluğu; bilinmiyorsa `null`.
 */
data class MedyaOlayi(
    val anMs: Long,
    val tur: MedyaOlayTuru,
    val oturum: String,
    val paket: String? = null,
    val baslik: String? = null,
    val sanatci: String? = null,
    val icerikSureMs: Long? = null,
)

/** `medya-ad` defterinin satırı: [oturum]'un o anda bilinen adı (boş alan: bilinmiyor). */
data class MedyaAdi(val anMs: Long, val oturum: String, val baslik: String?, val sanatci: String?, val icerikSureMs: Long?)

/** Bir denetleyicinin o anki hali (dinleyicinin okuduğu kadarı). */
data class MedyaAni(
    val paket: String,
    val caliyor: Boolean,
    val baslik: String? = null,
    val sanatci: String? = null,
    val icerikSureMs: Long? = null,
)

/** Çalan medyanın okuyucusu (bildirim dinleyicisinin motora görünen yüzü). */
interface MedyaOkuyucu {
    /** Bildirim erişimi verilmiş mi. */
    fun izin(): IzinDurumu

    /**
     * Dinleyicinin süren bağlantısının başladığı an; bağlı değilse `null` (izin yok, sistem henüz bağlamadı ya da
     * süreç öldürüldükten sonra yeniden bağlanmadı).
     */
    fun bagliBeri(): Long?

    /** Bağlı değilken sistemden dinleyiciyi yeniden bağlamasını ister (saatlik işteki yoklama). */
    fun yenidenBagla() {}

    /**
     * Dinleyici bağlıysa süren oturumları kapatıp baştan göstermesini ister ([MedyaIzleyici.yenidenGoster]). Motor,
     * kaynak yeniden açılınca ve verisi silinince çağırır: o an çalan içerik yeni bir "başladı" ile yeniden yazılır
     * (yoksa silinen ya da kapalıyken başlayan oturumun kalanı "gözlendi, bir şey çalmadı" görünürdü).
     */
    fun yenidenEsle() {}

    /** Paketin adı ve türü; paket görünmüyorsa `null` (ham paket adı ad diye saklanmaz). */
    fun uygulama(paket: String): UygulamaBilgisi?
}

/**
 * Bir uygulamanın son [GozlemMotoru.MEDYA_TESHIS_MS] içindeki oturumlarının dökümü: hangi uygulama hangi meta veriyi
 * veriyor (cihazda denemek için; kaynak satırında okunur).
 */
data class MedyaUygulamaTeshisi(val ad: String, val oturum: Int, val baslikli: Int, val sanatcili: Int, val sureli: Int)

/**
 * Medya kaynağının anlık durumu ([KaynakDurumu.medya]).
 * @property bagli dinleyici şu an bağlı.
 * @property sonGorulmeMs dinleyicinin bağlı olduğu bilinen son an (kapsamın sonu); hiç bağlanmadıysa `null`.
 * @property adlarSaklaniyor video ve müzik adları saklanıyor mu.
 * @property uygulamalar son bir günün uygulama başına dökümü (ad saklama kapalıysa başlık sayıları sıfırdır).
 */
data class MedyaDurumu(
    val bagli: Boolean,
    val sonGorulmeMs: Long?,
    val adlarSaklaniyor: Boolean,
    val uygulamalar: List<MedyaUygulamaTeshisi> = emptyList(),
)

/**
 * Denetleyici hallerinden oturum olayı üretir (saf durum makinesi; tek iş parçacığından kullanılır).
 *
 * Kurallar:
 * - Oturum "çalıyor" haliyle başlar; çalmıyor haline geçince, denetleyici yok olunca ya da dinleyici kopunca biter.
 * - Çalarken **başlık değişirse** eski oturum biter, yenisi aynı anda başlar. Başlık sonradan gelirse (uygulama önce
 *   "çalıyor" der, adı sonra yollar) ya da kısa süre boş gelirse oturum bölünmez: ad süren oturuma yazılır.
 * - Sanatçı ve içerik uzunluğu sonradan gelebilir; süren oturuma [MedyaOlayTuru.AD] olarak eklenir.
 * - Metinler kırpılır ve [AZAMI_METIN] karakterde kesilir; boş metin bilinmiyor sayılır.
 * - Her denetleyicinin son hali akılda tutulur: dinleyici yalnız değişen yarıyı bildirir ([durum], [ad]); öteki yarı
 *   sistemden yeniden sorulmaz.
 *
 * @param oturumNo yeni oturumun kimliği (her çağrıda farklı; süreçler arasında da).
 */
class MedyaIzleyici(private val oturumNo: () -> String) {
    private class Acik(val no: String, var baslik: String?, var sanatci: String?, var icerikSureMs: Long?)

    private val aciklar = LinkedHashMap<Any, Acik>()

    /** Denetleyicilerin bilinen son halleri (çalmayanlar dahil). */
    private val haller = LinkedHashMap<Any, MedyaAni>()

    /** Şu an çalan en az bir oturum var (dinleyici bu sürerken kapsamı yoklar). */
    val calanVar: Boolean get() = aciklar.isNotEmpty()

    /**
     * Yalnız oynatma durumu değişti; meta veri son bilinen haliyle kalır. Hali hiç görülmemiş denetleyicide ([gor]
     * çağrılmamış) ve durum aynıysa olay çıkmaz.
     */
    fun durum(anMs: Long, denetleyici: Any, caliyor: Boolean): List<MedyaOlayi> {
        val h = haller[denetleyici] ?: return emptyList()
        return if (h.caliyor == caliyor) emptyList() else gor(anMs, denetleyici, h.copy(caliyor = caliyor))
    }

    /** Yalnız meta veri değişti; oynatma durumu son bilinen haliyle kalır. Hali hiç görülmemiş denetleyicide olay çıkmaz. */
    fun ad(anMs: Long, denetleyici: Any, baslik: String?, sanatci: String?, icerikSureMs: Long?): List<MedyaOlayi> {
        val h = haller[denetleyici] ?: return emptyList()
        return gor(anMs, denetleyici, h.copy(baslik = baslik, sanatci = sanatci, icerikSureMs = icerikSureMs))
    }

    /**
     * Süren bütün oturumlar biter ve denetleyicilerin bilinen son hallerinden baştan gösterilir: hâlâ çalan her içerik
     * yeni kimlikle yeni bir "başladı" alır (kaynak yeniden açıldı ya da verisi silindi).
     */
    fun yenidenGoster(anMs: Long): List<MedyaOlayi> =
        hepsiBitti(anMs) + haller.entries.toList().flatMap { (d, h) -> gor(anMs, d, h) }

    /** [denetleyici]'nin yeni hali. Döner: yazılacak olaylar (çoğu çağrıda boş). */
    fun gor(anMs: Long, denetleyici: Any, an: MedyaAni): List<MedyaOlayi> {
        haller[denetleyici] = an
        val acik = aciklar[denetleyici]
        if (!an.caliyor) {
            if (acik == null) return emptyList()
            aciklar.remove(denetleyici)
            return listOf(MedyaOlayi(anMs, MedyaOlayTuru.BITTI, acik.no))
        }
        val baslik = metin(an.baslik)
        val sanatci = metin(an.sanatci)
        val sure = an.icerikSureMs?.takeIf { it > 0 }
        if (acik != null && (baslik == null || acik.baslik == null || baslik == acik.baslik)) {
            // Aynı içerik: eksik ya da değişen ayrıntı süren oturuma eklenir.
            var degisti = false
            if (baslik != null && acik.baslik == null) {
                acik.baslik = baslik
                degisti = true
            }
            if (sanatci != null && sanatci != acik.sanatci) {
                acik.sanatci = sanatci
                degisti = true
            }
            if (sure != null && sure != acik.icerikSureMs) {
                acik.icerikSureMs = sure
                degisti = true
            }
            return if (degisti) listOf(MedyaOlayi(anMs, MedyaOlayTuru.AD, acik.no, null, acik.baslik, acik.sanatci, acik.icerikSureMs)) else emptyList()
        }
        val olaylar = ArrayList<MedyaOlayi>(2)
        if (acik != null) olaylar.add(MedyaOlayi(anMs, MedyaOlayTuru.BITTI, acik.no))
        val yeni = Acik(oturumNo(), baslik, sanatci, sure)
        aciklar[denetleyici] = yeni
        olaylar.add(MedyaOlayi(anMs, MedyaOlayTuru.BASLADI, yeni.no, an.paket, baslik, sanatci, sure))
        return olaylar
    }

    /** [denetleyici] yok oldu (uygulama oturumunu kapattı ya da etkin listeden düştü). */
    fun yokOldu(anMs: Long, denetleyici: Any): List<MedyaOlayi> {
        haller.remove(denetleyici)
        val acik = aciklar.remove(denetleyici) ?: return emptyList()
        return listOf(MedyaOlayi(anMs, MedyaOlayTuru.BITTI, acik.no))
    }

    /** Süren bütün oturumlar biter (dinleyici kopuyor, ya da oturumlar baştan gösterilecek). Haller unutulmaz. */
    fun hepsiBitti(anMs: Long): List<MedyaOlayi> {
        val olaylar = aciklar.values.map { MedyaOlayi(anMs, MedyaOlayTuru.BITTI, it.no) }
        aciklar.clear()
        return olaylar
    }

    companion object {
        /** Saklanan başlık ve sanatçı metninin en çok uzunluğu. */
        const val AZAMI_METIN = 200

        internal fun metin(s: String?): String? =
            s?.replace('\n', ' ')?.replace('\r', ' ')?.replace('\t', ' ')?.trim()?.take(AZAMI_METIN)?.trim()?.ifEmpty { null }
    }
}

/**
 * Dinleyicinin saf çekirdeği: denetleyici değişimlerini [MedyaIzleyici]'den geçirir ve **yalnız olay çıktıysa**
 * [gonder]'i çağırır. Oynatma durumunu saniyede birkaç kez yayınlayan uygulamanın olaysız çağrıları hiçbir şey
 * göndermez (her gönderim bir depo yazımıdır). Kapsamı uzatan olaysız yoklama ayrı ve seyrektir: [yokla] (bağlanınca
 * ve bir şey çalarken dakikada bir) ve [kop].
 *
 * @param gonder yazılacak olaylar; boş liste yalnız yoklamadır ("hâlâ bağlıyım").
 */
class MedyaAkisi(oturumNo: () -> String, private val gonder: (List<MedyaOlayi>) -> Unit) {
    private val izleyici = MedyaIzleyici(oturumNo)

    /** Şu an çalan en az bir oturum var. */
    val calanVar: Boolean get() = izleyici.calanVar

    private fun yaz(olaylar: List<MedyaOlayi>) {
        if (olaylar.isNotEmpty()) gonder(olaylar)
    }

    /** Denetleyicinin tam hali (ilk görülüşünde bir kez okunur). */
    fun gor(anMs: Long, denetleyici: Any, an: MedyaAni) = yaz(izleyici.gor(anMs, denetleyici, an))

    /** Oynatma durumu geri çağrısı. */
    fun durum(anMs: Long, denetleyici: Any, caliyor: Boolean) = yaz(izleyici.durum(anMs, denetleyici, caliyor))

    /** Meta veri geri çağrısı. */
    fun ad(anMs: Long, denetleyici: Any, baslik: String?, sanatci: String?, icerikSureMs: Long?) =
        yaz(izleyici.ad(anMs, denetleyici, baslik, sanatci, icerikSureMs))

    fun yokOldu(anMs: Long, denetleyici: Any) = yaz(izleyici.yokOldu(anMs, denetleyici))

    /** Kaynak yeniden açıldı ya da verisi silindi: süren oturumlar baştan gösterilir. */
    fun yenidenGoster(anMs: Long) = yaz(izleyici.yenidenGoster(anMs))

    /** "Hâlâ bağlıyım": kapsam şimdiye uzar. */
    fun yokla() = gonder(emptyList())

    /** Dinleyici kopuyor: süren oturumlar biter; hiçbiri sürmüyorsa da son yoklama gider (kapsam kopma anına uzar). */
    fun kop(anMs: Long) = gonder(izleyici.hepsiBitti(anMs))
}

/** Medya kaynağının günü kapsayan geniş aralıktaki satırları (motorun [GunGirdisi.medya]'sı). */
data class MedyaVerisi(
    val olaylar: KaynakVerisi<MedyaOlayi>,
    val adlar: List<MedyaAdi> = emptyList(),
    val uygulamalar: Map<String, UygulamaBilgisi> = emptyMap(),
)

/**
 * Olaylardan oturumlar (saf). Kurallar (halkanın dilim kuralıyla aynı, §4.1):
 * - Oturum "başladı"dan "bitti"ye. Bitişi yazılmamış oturum (süreç o sırada öldü, ya da oturum şu an sürüyor)
 *   kapsam döneminin sonunda biter: dinleyicinin yaşadığı bilinen son an. Ötesi bilinmez.
 * - Her kapsam dönemi kendi içinde hesaplanır; dönemler arası boşlukta köprü kurulmaz.
 * - Aynı uygulamanın aynı başlıklı parçaları, araları [BIRLESME_MS]'den kısaysa birleşir (duraklatıp sürdürme).
 * - Birleşmeden sonra [EN_KISA_MS]'den kısa kalan oturum atılır.
 * - Mesajlaşma uygulamasının oturumu hiç sayılmaz ([elenir]).
 */
object MedyaHesabi {
    const val EN_KISA_MS = 30_000L
    const val BIRLESME_MS = 3 * 60_000L

    /**
     * Bu türdeki uygulamanın medya oturumu kaynağa girmez: mesajlaşma. Sesli mesaj oynatıcısı da medya oturumu açar ve
     * başlığa kişi ya da sohbet adını koyar; o ad "video ve müzik adı" değildir, süresi de dinleme sayılmaz. Eleme iki
     * yerdedir: yazarken ([GozlemToplayici.medyaOlaylariEtkili]: ne olay ne ad ne uygulama satırı yazılır) ve okurken
     * ([oturumlar]: eleme yokken yazılmış eski satır hesaba ve ekrana girmez). Kapsamı değiştirmez: dinleyici o sırada
     * gözlüyordu, orada video ya da müzik çalmadı.
     *
     * Tür [UygulamaTurleri]'nden gelir; mesajlaşma yalnız oradaki yerleşik paket listesiyle tanınır (Android'in
     * kategorisi mesajlaşmayı "sosyal" bildirir). Listede olmayan mesajlaşma uygulaması elenmez.
     */
    fun elenir(tur: UygulamaTuru): Boolean = tur == UygulamaTuru.MESAJ

    private class Ham(val basMs: Long, var bitMs: Long, val paket: String, val baslik: String?, var sanatci: String?, var icerikSureMs: Long?)

    fun oturumlar(v: MedyaVerisi): List<MedyaOturumu> {
        // Oturumun adı: ad satırlarının son bilinenleri (başlık bir kez yazılır; sanatçı ve uzunluk sonradan gelebilir).
        class Ad(var baslik: String? = null, var sanatci: String? = null, var sure: Long? = null)
        val adlar = HashMap<String, Ad>()
        for (a in v.adlar.sortedBy { it.anMs }) {
            val o = adlar.getOrPut(a.oturum) { Ad() }
            if (o.baslik == null) a.baslik?.let { o.baslik = it }
            a.sanatci?.let { o.sanatci = it }
            a.icerikSureMs?.let { o.sure = it }
        }
        val adHaritasi = adlar.mapValues { (_, a) -> Triple(a.baslik, a.sanatci, a.sure) }
        val sonuc = v.olaylar.donemBasina({ it.anMs }) { satirlar, donem -> donemin(satirlar, donem, adHaritasi) }
        return sonuc.sortedBy { it.basMs }.mapNotNull { h ->
            val b = v.uygulamalar[h.paket]
            val tur = b?.tur ?: UygulamaTurleri.tur(h.paket, null)
            if (elenir(tur)) return@mapNotNull null
            MedyaOturumu(
                basMs = h.basMs,
                bitMs = h.bitMs,
                cihaz = Cihaz.TELEFON,
                paket = h.paket,
                kaynakAdi = b?.ad ?: UygulamaTurleri.BILINMEYEN_AD,
                baslik = h.baslik,
                sanatci = h.sanatci,
                tur = tur,
                icerikSureMs = h.icerikSureMs,
            )
        }
    }

    private fun donemin(olaylar: List<MedyaOlayi>, donem: Aralik?, adlar: Map<String, Triple<String?, String?, Long?>>): List<Ham> {
        val sirali = olaylar.sortedBy { it.anMs }
        val son = donem?.bitMs ?: sirali.lastOrNull()?.anMs ?: return emptyList()
        val acik = LinkedHashMap<String, MedyaOlayi>()
        val ham = ArrayList<Ham>()
        fun kapat(b: MedyaOlayi, bitMs: Long) {
            val paket = b.paket ?: return
            if (bitMs <= b.anMs) return
            val ad = adlar[b.oturum]
            ham.add(Ham(b.anMs, bitMs, paket, ad?.first, ad?.second, ad?.third))
        }
        for (o in sirali) when (o.tur) {
            MedyaOlayTuru.BASLADI -> acik[o.oturum] = o
            MedyaOlayTuru.BITTI -> acik.remove(o.oturum)?.let { kapat(it, o.anMs) }
            MedyaOlayTuru.AD -> {}
        }
        for (b in acik.values) kapat(b, son)

        // Birleştirme: aynı uygulama ve aynı başlık (başlıksızlar kendi aralarında), ara kısa.
        val birlesik = ArrayList<Ham>()
        val sonuncu = HashMap<Pair<String, String?>, Ham>()
        for (h in ham.sortedBy { it.basMs }) {
            val anahtar = h.paket to h.baslik
            val o = sonuncu[anahtar]
            if (o != null && h.basMs - o.bitMs < BIRLESME_MS) {
                o.bitMs = maxOf(o.bitMs, h.bitMs)
                h.sanatci?.let { o.sanatci = it }
                h.icerikSureMs?.let { o.icerikSureMs = it }
            } else {
                birlesik.add(h)
                sonuncu[anahtar] = h
            }
        }
        return birlesik.filter { it.bitMs - it.basMs >= EN_KISA_MS }
    }

    /** Oturumların [gun] içindeki birleşik süresi (üst üste çalanlar bir kez sayılır), ms. */
    fun toplamMs(oturumlar: List<MedyaOturumu>, gun: Aralik): Long {
        var toplam = 0L
        var uc = Long.MIN_VALUE
        for (o in oturumlar.sortedBy { it.basMs }) {
            val b = maxOf(o.basMs, gun.basMs, uc)
            val s = minOf(o.bitMs, gun.bitMs)
            if (s > b) {
                toplam += s - b
                uc = s
            }
        }
        return toplam
    }

    /** Son dönemin uygulama başına dökümü ([MedyaDurumu.uygulamalar]); çok oturumlu uygulama önce. */
    fun teshis(oturumlar: List<MedyaOturumu>): List<MedyaUygulamaTeshisi> =
        oturumlar.groupBy { it.paket }.values.map { l ->
            MedyaUygulamaTeshisi(
                ad = l.first().kaynakAdi,
                oturum = l.size,
                baslikli = l.count { it.baslik != null },
                sanatcili = l.count { it.sanatci != null },
                sureli = l.count { it.icerikSureMs != null },
            )
        }.sortedWith(compareByDescending<MedyaUygulamaTeshisi> { it.oturum }.thenBy { it.ad })
}
