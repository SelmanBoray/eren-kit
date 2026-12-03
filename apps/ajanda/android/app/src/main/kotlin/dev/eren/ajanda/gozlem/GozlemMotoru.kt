package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.atomic.AtomicLong

/** Kulis'in ana ekranı için tek çağrıda gelen her şey ([GozlemMotoru.kulis]). */
data class KulisOzeti(
    val bugun: GunGorunumu,
    val hafta: HaftaGorunumu,
    val rekorlar: List<Rekor>,
    val seriler: List<Seri>,
    val icgoruler: IcgoruDurumu,
    val kaynaklar: List<KaynakDurumu>,
)

/**
 * Gözlem motorunun tek giriş noktası (arayüz yalnız bunu tanır). Üretimde `Gozlem.motor(context)`; önizleme ve
 * testte [OrnekGozlem] ya da sahte kaynaklarla doğrudan kurulur.
 *
 * Bütün yöntemler eşzamanlıdır (depo dosyası ve çekirdek okunur): ana iş parçacığından çağırma. İş parçacığı
 * güvenlidir: depoyu değiştiren çağrılar ([topla], [sarjDegisti], [ajandaDegisti], [kaynagiAc], [kaynagiSil]) hangi
 * iş parçacığından gelirse gelsin tek kilitte sırayla yürür (silme süren bir toplamanın ortasına düşmez); okuyan
 * çağrılar onları beklemez. Saat tek kaynaktan, [saat]'ten gelir (Sahne'nin `SahneEtkinligi.Veri.saat`'iyle aynı
 * biçim); gün sınırı saatin dilimindedir (cihazın şimdiki dilimi; takvimle aynı kural).
 *
 * Tipik akış: Kulis açılınca arka planda [topla] sonra [kulis]; halkaya dokunulunca [GunHalkasi.neYapiyordu];
 * izin kartı [kaynaklar]; ayar ekranı [kaynagiAc] ve [kaynagiSil].
 */
class GozlemMotoru(
    val depo: GozlemDeposu,
    private val kaynaklar: GozlemKaynaklari,
    private val saat: () -> ZonedDateTime,
) {
    private val kayit = GozlemKayitlari(depo)
    private val toplayici = GozlemToplayici(kayit, kaynaklar, saat)

    /**
     * Bir kaynak açılıp kapandıktan sonra çağrılır (Android kabuğu saatlik işi buna göre kurar ya da iptal eder).
     * Çağıranın iş parçacığında koşar; atarsa yutulur.
     */
    @Volatile
    var kaynakDegisince: (() -> Unit)? = null

    /** Bir günün ham satırlardan baştan hesaplanma sayısı (önbelleğin işe yaradığını sınamak ve ölçmek için). */
    internal val gunHesabiSayisi = AtomicLong()

    /** Önbellekteki bir günün yalnız ajanda kısmının yenilenme sayısı. */
    internal val ajandaYenilemeSayisi = AtomicLong()

    // ---- kaynaklar -----------------------------------------------------------------------------------------------

    /** Kaynakların açık/kapalı, izin ve veri durumu (izin kartı). */
    fun kaynaklar(): List<KaynakDurumu> = Kaynak.entries.map { k ->
        val im = kayit.imlec(k)
        val ilk = Defter.entries.filter { it.kaynak == k && it != Defter.IS }.mapNotNull { depo.ilkAn(it) }.minOrNull()
            ?: if (k == Kaynak.AJANDA) im.ilkMs else null
        val acik = kayit.acikMi(k)
        val izin = kaynaklar.izin(k)
        val medya = if (k == Kaynak.MEDYA && acik && izin == IzinDurumu.VAR) medyaDurumu(im) else null
        KaynakDurumu(k, acik, izin, ilk, im.sonMs, medya)
    }

    /** Dinleyicinin bağlantısı ve son günün uygulama başına dökümü (cihazda hangi meta verinin geldiğini okumak için). */
    private fun medyaDurumu(im: GozlemKayitlari.Imlec): MedyaDurumu {
        val simdiMs = saat().toInstant().toEpochMilli()
        val bas = simdiMs - MEDYA_TESHIS_MS
        val kapsam = im.kapsam
        val veri = MedyaVerisi(
            medyaPenceresi(kapsam, bas, simdiMs + 1),
            kayit.medyaAdlari(bas, simdiMs + 1),
            kayit.medyaUygulamalari(),
        )
        return MedyaDurumu(
            bagli = kaynaklar.medya?.bagliBeri() != null,
            sonGorulmeMs = kapsam.lastOrNull()?.bitMs,
            adlarSaklaniyor = kayit.medyaAdlariAcik(),
            uygulamalar = MedyaHesabi.teshis(MedyaHesabi.oturumlar(veri)),
        )
    }

    /**
     * `[basMs, bitMs)` penceresinin medya olayları ve yalnız o pencereye değen kapsam dönemleri. Dinleyicinin her
     * bağlanışı bir dönemdir ve yüzlercesi birikir; bir günün hesabına hepsi verilmez (her dönem ayrı hesaplanır).
     * Hiçbir dönemin içine düşmeyen satır (kapsamı kaybolmuş) hesaba girmez. Gözlemin başladığı an ([kapsam]'ın ilk
     * döneminin başı) ayrıca taşınır: pencere ondan önceyse gün "bilinmiyor" değildir, kaynak o gün henüz yoktu.
     */
    private fun medyaPenceresi(kapsam: List<Aralik>, basMs: Long, bitMs: Long): KaynakVerisi<MedyaOlayi> {
        val donemler = kapsam.filter { it.bitMs >= basMs && it.basMs <= bitMs }
        val satirlar = kayit.medya(basMs, bitMs).filter { o -> donemler.any { o.anMs >= it.basMs && o.anMs <= it.bitMs } }
        return KaynakVerisi(satirlar, donemler.lastOrNull(), donemler, ilkGozlemMs = kapsam.firstOrNull()?.basMs)
    }

    /** Video ve müzik adları saklanıyor mu (kaynak satırının ikinci anahtarı). */
    fun medyaAdlariSaklaniyor(): Boolean = kayit.medyaAdlariAcik()

    /**
     * Ad saklamayı açar ya da kapatır. Kapalıyken yalnız süre ve uygulama saklanır; kapatmak önceden saklanmış
     * adları silmez (silme ayrı eylemdir: [kaynagiSil]).
     */
    fun medyaAdlariniSakla(sakla: Boolean) {
        toplayici.medyaAdlariniSakla(sakla)
        etkile(ToplamaEtkisi())
    }

    /**
     * Dinleyiciden: yeni medya olayları; [olaylar] boşsa yalnız "hâlâ bağlıyım" yoklaması ([MedyaIzleyici],
     * [GozlemToplayici.medyaOlaylariEtkili]).
     */
    fun medyaOlaylari(olaylar: List<MedyaOlayi>, bagliBeriMs: Long) {
        etkile(toplayici.medyaOlaylariEtkili(olaylar, bagliBeriMs))
    }

    /**
     * Kaynağı açar ya da kapatır. Kapalı kaynak toplanmaz ve hesaplara girmez; verisi silinene dek durur. Kapalı
     * kalan dönem sonradan "gözlendi" sayılmaz: yeniden açılınca gözlem o andan başlar (kapalıyken atılan adımlar,
     * geçen ekran süresi geri gelmez; o günler bilinmez kalır).
     */
    fun kaynagiAc(k: Kaynak, acik: Boolean) {
        toplayici.kaynagiAc(k, acik)
        onbellegiBosalt()
        // Kapalıyken başlamış ve hâlâ çalan içerik, yeniden açılınca yeni bir "başladı" ile yazılsın.
        if (k == Kaynak.MEDYA && acik) medyayiYenidenEsle()
        try {
            kaynakDegisince?.invoke()
        } catch (e: Exception) {
            // Kabuk işi kuramadıysa bir sonraki uygulama açılışı kurar.
        }
    }

    /**
     * Kaynağın bütün verisini siler (ham işaretler, imleç, kaynağa ait tablolar). Silinen dönem geri doldurulmaz.
     * O sırada süren bir toplama varsa bitmesini bekler (toplama silinen veriyi geri yazamaz).
     *
     * Çalan medyada o an süren oturumun "başladı"sı da silinir; dinleyiciden süren oturumları baştan göstermesi
     * istenir ki silme anından sonrası, çalan içerik sürdükçe, "gözlendi ama bir şey çalmadı" görünmesin.
     */
    fun kaynagiSil(k: Kaynak) {
        toplayici.kaynagiSil(k)
        onbellegiBosalt()
        if (k == Kaynak.MEDYA) medyayiYenidenEsle()
        try {
            kaynakSilinince?.invoke(k)
        } catch (e: Exception) {
            // Ezber'in deposu bu sefer silinemediyse sonraki hesabında kaynağın maddeleri yine düşer.
        }
    }

    /**
     * Bir kaynağın verisi silindikten sonra ([kaynagiSil]; "Kulis geçmişini sil" dahil) çağrılır: Ezber kendi deposundan
     * o kaynağa dayananları siler (`EzberMotoru.kaynakSilindi`). Çağıranın iş parçacığında koşar; atarsa yutulur.
     */
    @Volatile
    var kaynakSilinince: ((Kaynak) -> Unit)? = null

    private fun medyayiYenidenEsle() {
        try {
            kaynaklar.medya?.yenidenEsle()
        } catch (e: Exception) {
            // Dinleyiciye ulaşılamadı: süren oturum, dinleyicinin sonraki olayına dek yazılmaz.
        }
    }

    // ---- toplama -------------------------------------------------------------------------------------------------

    fun topla(): ToplamaSonucu {
        val (sonuc, etki) = toplayici.toplaEtkili()
        etkile(etki)
        return sonuc
    }

    /** Şarj alıcısından (an kesin). */
    fun sarjDegisti(takili: Boolean, yuzde: Int?) {
        etkile(toplayici.sarjDegistiEtkili(takili, yuzde))
    }

    /** Çekirdek gözlemcisinden: ajanda izi hemen yenilenir (bitiş anı kesinleşir). */
    fun ajandaDegisti() {
        toplayici.ajandaDegisti()
        etkile(ToplamaEtkisi(ajanda = true))
    }

    // ---- günler --------------------------------------------------------------------------------------------------

    fun bugun(): LocalDate = saat().toLocalDate()

    /** Günün halkası, sayıları, planı ve anlatısı. */
    fun gun(tarih: LocalDate = bugun()): GunGorunumu = Toplu(saat()).gun(tarih)

    /** Halkada bir anın cevabı (o anın günü hesaplanır). */
    fun neYapiyordu(an: ZonedDateTime): AnCevabi {
        val simdi = saat()
        val tarih = an.withZoneSameInstant(simdi.zone).toLocalDate()
        return Toplu(simdi).sonuc(tarih).halka.neYapiyordu(an.toInstant().toEpochMilli())
    }

    /** [gun]'ün haftası (Pazartesi-Pazar), önceki haftayla ve haftanın adıyla. */
    fun hafta(gun: LocalDate = bugun()): HaftaGorunumu = Toplu(saat()).hafta(gun)

    fun rekorlar(): List<Rekor> = Toplu(saat()).let { Rekorlar.hesapla(it.gecmis(), it.bugun) }

    fun seriler(): List<Seri> = Toplu(saat()).let { Seriler.hesapla(it.gecmis(), it.bugun) }

    fun icgoruler(): IcgoruDurumu = Toplu(saat()).let { t -> Icgoruler.hesapla(t.gecmis().filter { !it.tarih.isBefore(t.bugun.minusDays(ICGORU_GUN)) }) }

    /**
     * [kulis] her çağrıldığında, hesaptan önce (Android kabuğu PC'nin günlüğünü bayatsa arka planda çeker; hemen
     * dönmeli). Atarsa yutulur.
     */
    @Volatile
    var kulisAcilinca: (() -> Unit)? = null

    /** Kulis'in ana ekranı: bugün, bu hafta, rekorlar, seriler, içgörüler ve kaynaklar tek geçişte. */
    fun kulis(): KulisOzeti {
        try {
            kulisAcilinca?.invoke()
        } catch (e: Exception) {
            // kanca hesabı bozamaz
        }
        val t = Toplu(saat())
        val gecmis = t.gecmis()
        return KulisOzeti(
            bugun = t.gun(t.bugun),
            hafta = t.hafta(t.bugun),
            rekorlar = Rekorlar.hesapla(gecmis, t.bugun),
            seriler = Seriler.hesapla(gecmis, t.bugun),
            icgoruler = Icgoruler.hesapla(gecmis.filter { !it.tarih.isBefore(t.bugun.minusDays(ICGORU_GUN)) }),
            kaynaklar = kaynaklar(),
        )
    }

    /** Verinin başladığı günden bugüne günlük özetler (en çok [GECMIS_GUN] gün). */
    fun gecmis(): List<GunOzeti> = Toplu(saat()).gecmis()

    /**
     * Ezber için (`dev.eren.ajanda.ezber`): son [enCokGun] günün (bugün dahil) bütün hesabı, halka ve özetle, eskiden
     * yeniye. Verinin başladığı günden önceki gün yoktur; biten günler önbellekten gelir.
     */
    fun gunSonuclari(enCokGun: Long = GECMIS_GUN): List<GunHesabi.Sonuc> {
        val t = Toplu(saat())
        val ilk = t.ilkVeriGunu() ?: return emptyList()
        val l = ArrayList<GunHesabi.Sonuc>()
        var g = maxOf(ilk, t.bugun.minusDays(enCokGun))
        while (!g.isAfter(t.bugun)) {
            l.add(t.sonuc(g))
            g = g.plusDays(1)
        }
        return l
    }

    /**
     * Ezber'in "Unut"u: [eslesir]'e uyan medya adının **oturumlarının** bütün ad satırları (`medya-ad`: başlık, sanatçı)
     * silinir; oturumun ne zaman çaldığı (`medya`, ad taşımaz) kalır. [yalnizSay] doğruysa silmez, silinecek satırları
     * sayar (onay penceresi). Toplamayla aynı kilitte. Döner: silinen (ya da silinecek) satır sayısı.
     */
    fun medyaAdlariniSil(yalnizSay: Boolean = false, eslesir: (MedyaAdi) -> Boolean): Int {
        val n = synchronized(toplayici) {
            val ilk = depo.ilkAn(Defter.MEDYA_AD) ?: return@synchronized 0
            val oturumlar = kayit.medyaAdlari(ilk, Long.MAX_VALUE).filter(eslesir).map { it.oturum }.toSet()
            // medya-ad satırının ilk sütunu oturumdur (GozlemKayitlari.medyaYaz).
            val at = { s: HamSatir -> TsvKacis.coz(s.govde.substringBefore('\t')) in oturumlar }
            when {
                oturumlar.isEmpty() -> 0
                yalnizSay -> depo.oku(Defter.MEDYA_AD, ilk, Long.MAX_VALUE).count(at)
                else -> depo.ayikla(Defter.MEDYA_AD, at)
            }
        }
        if (!yalnizSay && n > 0) onbellegiBosalt()
        return n
    }

    // ---- önbellek ------------------------------------------------------------------------------------------------

    /**
     * Biten günlerin hesabı önbellekte durur ve yalnız girdisi değişen gün düşer:
     * - **Telefon kısmı** (ham satırlardan; pahalı): her değişim nereden sonrasını etkilediğini söyler
     *   ([ToplamaEtkisi.telefonBas]); yalnız penceresi o ana uzanan günler düşer. Sıradan bir toplama (yeni satırlar
     *   son toplamadan bu yana) yalnız bugünü ve dünü yeniden hesaplatır; eski günler yerinde kalır.
     * - **Ajanda kısmı** (çekirdekten; ucuz): ajanda değişince ([ajandaNesli]) önbellekteki gün atılmaz, yalnız
     *   ajandaya bağlı alanları yenilenir ([GunHesabi.ajandaYenile]).
     * - Medya adlarının ömrü dolunca ([ToplamaEtkisi.budanan]) yalnız adı silinen günler düşer.
     * - Dilim, çalışan kaynaklar (ayar ya da izin) değişince, kaynak silinince ya da depo motorun dışından
     *   değiştirilince hepsi boşalır.
     *
     * [nesil] hesabı etkileyen her değişimde artar: değişim sırasında okunan veriyle yapılmış hesap önbelleğe yazılmaz.
     */
    private class GunKaydi(val sonuc: GunHesabi.Sonuc, val ajandaNesli: Long)

    private val onbellekKilidi = Any()
    private val gunOnbellegi = HashMap<LocalDate, GunKaydi>()
    private var onbellekAnahtari: Pair<ZoneId, Set<Kaynak>>? = null
    private var nesil = 0L
    private var ajandaNesli = 0L
    private var bilinenSurum = depo.surum

    /** İş olaylarının bütünü (her hesap geçişinde yüzlerce gün kovası yeniden okunmasın); ajanda değişince düşer. */
    private var olayOnbellegi: List<IsOlayi>? = null

    private fun gunSonu(tarih: LocalDate, dilim: ZoneId): Long = tarih.plusDays(1).atStartOfDay(dilim).toInstant().toEpochMilli()

    private fun etkile(e: ToplamaEtkisi) {
        synchronized(onbellekKilidi) {
            // Hiçbir şeyi değiştirmeyen çağrı (çalışmayan kaynağın olayı, seyreltilen medya yoklaması) nesli artırmaz:
            // yoksa sık gelen boş çağrılar, o sırada süren her hesabın önbelleğe yazılmasını engellerdi.
            if (e.telefonBas != null || e.ajanda || e.budanan != null) nesil++
            if (e.ajanda) {
                ajandaNesli++
                olayOnbellegi = null
            }
            val bas = e.telefonBas
            val dilim = onbellekAnahtari?.first
            if (bas != null) {
                if (bas == Long.MIN_VALUE || dilim == null) gunOnbellegi.clear()
                else gunOnbellegi.keys.removeAll { gunSonu(it, dilim) + ETKI_PAYI_MS > bas }
            }
            // Budanan aralıkla kesişen günler (ömrü dolan medya adları): o günlerin oturumları artık adsız.
            val budanan = e.budanan
            if (budanan != null) {
                if (dilim == null) gunOnbellegi.clear()
                else gunOnbellegi.keys.removeAll { gunSonu(it, dilim) > budanan.basMs && it.atStartOfDay(dilim).toInstant().toEpochMilli() < budanan.bitMs }
            }
            bilinenSurum = depo.surum
        }
    }

    private fun onbellegiBosalt() {
        synchronized(onbellekKilidi) {
            nesil++
            ajandaNesli++
            gunOnbellegi.clear()
            olayOnbellegi = null
            bilinenSurum = depo.surum
        }
    }

    private fun olaylariOku(simdiMs: Long, okunanNesil: Long): List<IsOlayi> {
        synchronized(onbellekKilidi) { olayOnbellegi }?.let { return it }
        val l = depo.ilkAn(Defter.IS)?.let { kayit.isOlaylari(it, maxOf(it, simdiMs) + 2 * GozlemToplayici.GUN_MS) }.orEmpty()
        synchronized(onbellekKilidi) { if (nesil == okunanNesil) olayOnbellegi = l }
        return l
    }

    /** Hesap geçişinin başında. Döner: (nesil, ajanda nesli). */
    private fun onbellegiAc(dilim: ZoneId, calisan: Set<Kaynak>, bugun: LocalDate): Pair<Long, Long> = synchronized(onbellekKilidi) {
        val anahtar = dilim to calisan
        if (onbellekAnahtari != anahtar || depo.surum != bilinenSurum) {
            nesil++
            gunOnbellegi.clear()
            olayOnbellegi = null
            onbellekAnahtari = anahtar
            bilinenSurum = depo.surum
        }
        val enEski = bugun.minusDays(GECMIS_GUN + 60)
        gunOnbellegi.keys.removeAll { it.isBefore(enEski) }
        nesil to ajandaNesli
    }

    private fun onbellekten(tarih: LocalDate): GunKaydi? = synchronized(onbellekKilidi) { gunOnbellegi[tarih] }

    private fun onbellegeYaz(tarih: LocalDate, k: GunKaydi, okunanNesil: Long) {
        synchronized(onbellekKilidi) {
            if (nesil == okunanNesil) gunOnbellegi[tarih] = k
        }
    }

    /** Tek bir hesap geçişi: aynı saat, aynı kaynak durumu, ajandanın bütün kayıtları ve iş olayları bir kez okunur. */
    private inner class Toplu(val simdi: ZonedDateTime) {
        val dilim: ZoneId = simdi.zone
        val simdiMs: Long = simdi.toInstant().toEpochMilli()
        val bugun: LocalDate = simdi.toLocalDate()
        private val calisan = Kaynak.entries.filter { toplayici.calisiyor(it) }.toSet()

        // Veri okunmadan önce alınır: okuma sırasında bir değişim olursa bu geçişin hesabı önbelleğe yazılmaz.
        private val nesiller = onbellegiAc(dilim, calisan, bugun)
        private val durumlar by lazy { kaynaklar() }
        private val uygulamalar by lazy { kayit.uygulamalar() }
        private val medyaUygulamalari by lazy { kayit.medyaUygulamalari() }
        private val medyaDonemleri by lazy { imlec(Kaynak.MEDYA).kapsam }
        private val tumIsler by lazy { kaynaklar.ajanda?.tumu().orEmpty() }
        private val isOlaylari by lazy { olaylariOku(simdiMs, nesiller.first) }
        private val bitmisGorulen by lazy { kayit.bitmisGorulenler() }
        private val ajandaDizini by lazy { AjandaDizini(tumIsler, isOlaylari) }
        private val imlecler = HashMap<Kaynak, GozlemKayitlari.Imlec>()
        private val buGecis = HashMap<LocalDate, GunHesabi.Sonuc>()

        private fun imlec(k: Kaynak): GozlemKayitlari.Imlec = imlecler.getOrPut(k) { kayit.imlec(k) }

        /** Kaynağın satırları ve gözlendiği dönemler (kapatılan, silinen dönem dışarıda). */
        private fun <T> veri(k: Kaynak, satirlar: List<T>): KaynakVerisi<T> {
            val d = imlec(k).kapsam
            return KaynakVerisi(satirlar, if (d.isEmpty()) null else Aralik(d.first().basMs, d.last().bitMs), d)
        }

        private fun ajandaVerisi(tarih: LocalDate): AjandaVerisi? = if (Kaynak.AJANDA in calisan) {
            AjandaVerisi(kaynaklar.ajanda?.gun(tarih).orEmpty(), tumIsler, isOlaylari, bitmisGorulen).also { it.dizin = ajandaDizini }
        } else null

        private fun bitti(tarih: LocalDate): Boolean = simdiMs >= gunSonu(tarih, dilim) + GunHesabi.SONRA_MS

        fun gun(tarih: LocalDate): GunGorunumu {
            val s = sonuc(tarih)
            val baglam = AnlatiBaglami.gunlerden((1L..7L).map { sonuc(tarih.minusDays(it)).ozet })
            return GunGorunumu(s.halka, s.ozet, s.plan, GunAnlatisi.kur(s.ozet, s.plan, s.halka, baglam), durumlar)
        }

        /** Günün sayıları (anlatısız). Biten gün önbellekten; her gün bir geçişte en çok bir kez hesaplanır. */
        fun sonuc(tarih: LocalDate): GunHesabi.Sonuc {
            buGecis[tarih]?.let { return it }
            val bitti = bitti(tarih)
            val onceki = if (bitti) onbellekten(tarih) else null
            val s = when {
                onceki == null -> hesapla(tarih)
                onceki.ajandaNesli == nesiller.second || Kaynak.AJANDA !in calisan -> onceki.sonuc
                else -> ajandaYenile(tarih, onceki.sonuc)
            }
            if (bitti && s !== onceki?.sonuc) onbellegeYaz(tarih, GunKaydi(s, nesiller.second), nesiller.first)
            buGecis[tarih] = s
            return s
        }

        private fun hesapla(tarih: LocalDate): GunHesabi.Sonuc {
            gunHesabiSayisi.incrementAndGet()
            val gunBasi = tarih.atStartOfDay(dilim).toInstant().toEpochMilli()
            val gunSonu = gunSonu(tarih, dilim)
            val genisBas = gunBasi - GunHesabi.ONCE_MS
            val genisSon = gunSonu + GunHesabi.SONRA_MS
            val uzunBas = gunBasi - ADIM_PENCERE_GUN * GozlemToplayici.GUN_MS
            // Adımda pencere ileriye de uzundur: günü kesen okuma aralığının öteki ucu günler sonra olabilir.
            val uzunSon = gunSonu + ADIM_PENCERE_GUN * GozlemToplayici.GUN_MS
            val girdi = GunGirdisi(
                tarih = tarih,
                dilim = dilim,
                simdiMs = simdiMs,
                ekran = if (Kaynak.EKRAN in calisan) veri(Kaynak.EKRAN, kayit.ekran(genisBas, genisSon)) else null,
                uygulamalar = uygulamalar,
                adim = if (Kaynak.ADIM in calisan) veri(Kaynak.ADIM, kayit.adim(uzunBas, uzunSon)) else null,
                sarj = if (Kaynak.SARJ in calisan) veri(Kaynak.SARJ, kayit.sarj(uzunBas, genisSon)) else null,
                ajanda = ajandaVerisi(tarih),
                medya = if (Kaynak.MEDYA in calisan) {
                    MedyaVerisi(medyaPenceresi(medyaDonemleri, genisBas, genisSon), kayit.medyaAdlari(genisBas, genisSon), medyaUygulamalari)
                } else null,
            )
            return GunHesabi.hesapla(girdi)
        }

        /** Önbellekteki günün yalnız ajanda kısmı (ham satırlar okunmaz). */
        private fun ajandaYenile(tarih: LocalDate, s: GunHesabi.Sonuc): GunHesabi.Sonuc {
            ajandaYenilemeSayisi.incrementAndGet()
            return GunHesabi.ajandaYenile(s, GunGirdisi(tarih, dilim, simdiMs, null, emptyMap(), null, null, ajandaVerisi(tarih)))
        }

        fun hafta(herhangi: LocalDate): HaftaGorunumu {
            val bas = Hafta.baslangic(herhangi)
            val haftaSonuclari = (0L..6L).map { sonuc(bas.plusDays(it)) }
            val gunler = haftaSonuclari.map { it.ozet }
            val gecmisler = gunler.filter { !it.tarih.isAfter(bugun) }
            val sayilar = Hafta.sayilar(gecmisler)
            val ilkVeri = ilkVeriGunu()
            val onceki = (1..ONCEKI_HAFTA).mapNotNull { n ->
                val b = bas.minusWeeks(n.toLong())
                if (ilkVeri == null || b.plusDays(6).isBefore(ilkVeri)) null
                else Hafta.sayilar((0L..6L).map { sonuc(b.plusDays(it)).ozet })
            }
            // §10.8 "Ertelenenlerin Dönüşü": bu hafta biten ve bu haftadan önce ertelenmiş işler.
            val haftaBasiMs = bas.atStartOfDay(dilim).toInstant().toEpochMilli()
            val oncedenErtelenen = isOlaylari.filter { it.tur == IsOlayTuru.ERTELENDI && it.anMs < haftaBasiMs }.map { it.kimlik }.toSet()
            val donen = haftaSonuclari.flatMap { s -> s.halka.bitenIsler.map { it.kimlik } }.distinct().count { it in oncedenErtelenen }
            return HaftaGorunumu(
                baslangic = bas,
                bitis = bas.plusDays(6),
                gunler = gunler,
                sayilar = sayilar,
                onceki = onceki.firstOrNull(),
                ad = Hafta.ad(sayilar, onceki, bas, donen),
                enVerimliGun = gecmisler.filter { (it.bitenIs ?: 0) > 0 }.maxByOrNull { it.bitenIs ?: 0 }?.tarih,
                enHareketliGun = gecmisler.filter { (it.adim ?: 0) > 0 }.maxByOrNull { it.adim ?: 0 }?.tarih,
            )
        }

        /** Çalışan kaynakların en eski verisinin günü. */
        fun ilkVeriGunu(): LocalDate? = calisan.mapNotNull { imlec(it).ilkMs }.minOrNull()
            ?.let { Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }

        fun gecmis(): List<GunOzeti> {
            val ilk = ilkVeriGunu() ?: return emptyList()
            val bas = maxOf(ilk, bugun.minusDays(GECMIS_GUN))
            val ozetler = ArrayList<GunOzeti>()
            var g = bas
            while (!g.isAfter(bugun)) {
                ozetler.add(sonuc(g).ozet)
                g = g.plusDays(1)
            }
            return ozetler
        }
    }

    companion object {
        /** Rekor ve seriler için geriye bakılan en çok gün. */
        const val GECMIS_GUN = 400L

        /** İçgörüler son bu kadar günden (alışkanlıklar değişir; eski günler bugünü anlatmaz). */
        const val ICGORU_GUN = 90L

        /** Haftanın adı için kişisel taban (önceki haftalar; §10.8 "4 haftalık ortalama"). */
        const val ONCEKI_HAFTA = Hafta.TABAN_HAFTA

        /** Kaynak satırındaki medya dökümünün baktığı süre (son bir gün). */
        const val MEDYA_TESHIS_MS = GozlemToplayici.GUN_MS

        /** Adım ve şarj satırlarının günün öncesinden (adımda sonrasından da) okunan payı, gün. */
        const val ADIM_PENCERE_GUN = 3L

        /**
         * Bir değişim, bitişi o andan bu kadar öncesine dek uzanan günleri etkiler: günün hesabı gün bitiminden
         * [GunHesabi.SONRA_MS] sonrasına dek satır okur ve açık kalan oturum [GunHesabi.AZAMI_OTURUM_MS] uzayabilir.
         */
        const val ETKI_PAYI_MS = GunHesabi.SONRA_MS + GunHesabi.AZAMI_OTURUM_MS
    }
}
