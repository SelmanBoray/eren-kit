package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

// ---------------------------------------------------------------------------------------------------------------
// Kaynak arayüzleri: Android sarmalayıcıları (`AndroidGozlem.kt`) ve sahteleri bunları uygular
// ---------------------------------------------------------------------------------------------------------------

/** Telefon kullanımı (`UsageStatsManager`). */
interface KullanimOkuyucu {
    fun izin(): IzinDurumu

    /** `[basMs, bitMs]` aralığındaki olaylar (sıra şart değil). İzin yoksa ya da okunamazsa boş. */
    fun olaylar(basMs: Long, bitMs: Long): List<EkranOlayi>

    /** Paketin adı ve türü; paket artık yoksa `null`. */
    fun uygulama(paket: String): UygulamaBilgisi?
}

/** Adım sayacının anlık okuması (açılıştan beri kümülatif). */
data class AdimOkumasi(val sayac: Long, val acilistanBeriMs: Long, val acilisNo: Int?)

interface AdimOkuyucu {
    fun izin(): IzinDurumu

    /** Okunamazsa (izin yok, sensör susuyor) `null`. */
    fun oku(): AdimOkumasi?
}

data class SarjHali(val takili: Boolean, val yuzde: Int?)

interface SarjOkuyucu {
    fun oku(): SarjHali?
}

/** Ajandanın kendi kayıtları (çekirdek köprüsü: `takvim_gunu`, `liste`). */
interface AjandaOkuyucu {
    /** Günün öğeleri (tekrarın örnekleri dahil, kapalılar dahil); okunamazsa `null`. */
    fun gun(tarih: LocalDate): List<AjandaIsi>?

    /**
     * Bütün kayıtlar (tarihli ve tarihsiz, kapalılar dahil, silinenler hariç); tekrar eden seri [AjandaIsi.tekrarli]
     * işaretli ve örneksiz gelir. Okunamazsa `null`.
     */
    fun tumu(): List<AjandaIsi>?
}

/** Motorun kaynakları; `null` kaynak bu cihazda/yapıda yoktur ([IzinDurumu.CIHAZDA_YOK]). */
data class GozlemKaynaklari(
    val kullanim: KullanimOkuyucu? = null,
    val adim: AdimOkuyucu? = null,
    val sarj: SarjOkuyucu? = null,
    val ajanda: AjandaOkuyucu? = null,
    val medya: MedyaOkuyucu? = null,
    /** Bildirim sayıları (`Bildirim.kt`); `null`: bu yapıda yok. */
    val bildirim: BildirimOkuyucu? = null,
) {
    fun izin(k: Kaynak): IzinDurumu = when (k) {
        Kaynak.EKRAN -> kullanim?.izin() ?: IzinDurumu.CIHAZDA_YOK
        Kaynak.ADIM -> adim?.izin() ?: IzinDurumu.CIHAZDA_YOK
        Kaynak.SARJ -> if (sarj != null) IzinDurumu.VAR else IzinDurumu.CIHAZDA_YOK
        Kaynak.AJANDA -> if (ajanda != null) IzinDurumu.VAR else IzinDurumu.CIHAZDA_YOK
        Kaynak.MEDYA -> medya?.izin() ?: IzinDurumu.CIHAZDA_YOK
        Kaynak.BILDIRIM -> bildirim?.izin() ?: IzinDurumu.CIHAZDA_YOK
        // Telefonda izin gerektirmez; eşleşme ve anahtar kanalındır (`PcKanalDurumu`).
        Kaynak.PC -> IzinDurumu.VAR
    }
}

/** Bir toplamanın sonucu: kaynak başına yeni satır sayısı; hata veren kaynaklar ayrı. */
data class ToplamaSonucu(val yeniSatir: Map<Kaynak, Int>, val hatalilar: Set<Kaynak>)

/**
 * Bir değişimin hesaba etkisi: motor bununla önbellekten yalnız etkilenen günleri düşürür.
 * @property telefonBas telefon kaynaklarının (ekran, adım, şarj, medya) verisi ya da kapsamı bu andan sonrası için değişti;
 *   `null`: değişmedi. `Long.MIN_VALUE`: nereden değiştiği bilinmiyor (hepsi).
 * @property ajanda ajanda kayıtları ya da iş olayları değişti (ya da değişip değişmediği bilinmiyor).
 * @property budanan bu aralıktaki günlerin verisi budamayla değişti (ömrü dolan medya adları silindi); `null`: yok.
 */
internal data class ToplamaEtkisi(val telefonBas: Long? = null, val ajanda: Boolean = false, val budanan: Aralik? = null)

/**
 * Ham işaretleri kaynaklardan okuyup depoya yazar. Periyodik işten ([GozlemIsi]), uygulama açılışından ve
 * arayüz Kulis'i açınca çağrılır; sık çağrılması zararsızdır (satırlar tekilleşir). Eşzamanlı; ana iş parçacığından
 * çağırma.
 *
 * Depoyu değiştiren her şey (toplama, şarj ve ajanda bildirimi, kaynağı açma/kapatma ve **silme**) bu nesnenin
 * kilidinde sırayla yürür: silme süren bir toplamanın ortasına düşmez, toplama yarım silinmiş depoya yazmaz.
 *
 * Kurallar:
 * - Kapalı ya da izinsiz kaynak okunmaz (imleci de ilerlemez).
 * - Kullanım olayları imleçten (biraz örtüşerek) şimdiye okunur; ilk toplamada [GERI_DOLDURMA_MS] geriye gidilir
 *   (UsageStats birkaç günü saklar). Kullanıcının kapattığı ya da sildiği dönem geri doldurulmaz.
 * - Gözlenen dönem ([GozlemKayitlari.Imlec.donemler]) yalnız gerçekten okunan aralıkla uzar: kaynak kapatılıp
 *   açıldıysa, silindiyse ya da sistemin sakladığından uzun süre okunamadıysa yeni dönem başlar; aradaki boşluk
 *   "gözlendi, ekran kapalıydı" sayılmaz. Adımda yeni dönemin ilk okuması yalnız tabandır (kapalıyken atılan adımlar
 *   sayaç farkıyla geri gelmez).
 * - Saat geri alındıysa (imleç gelecekte) son bir gün yeniden okunur; tekrar eden satır yazılmaz.
 * - Ajanda: işlerin şimdiki hali son görülenle ([GozlemKayitlari.iz]) karşılaştırılır; bitiş, iptal, yeniden açılma
 *   ve erteleme olayı çıkarılır. İlk toplamada yalnız iz alınır (geçmişe olay uydurulmaz). Bitişi **görülmeyen** iş
 *   (izde yokken bitmiş gelen eski kayıt) için de olay uydurulmaz; iz, işin bitmiş görüldüğü andaki güncelleme
 *   anını saklar ve [GunHesabi] onu tahmini bitiş olarak kullanır. Tekrar örneğinin geç fark edilen bitişi
 *   [IsOlayTuru.BITTI_ANSIZ] olarak yazılır (görüldü, anı bilinmiyor).
 * - Medya: olaylar dinleyiciden anında gelir ([medyaOlaylariEtkili]); toplama yalnız yoklar: dinleyici bağlıysa
 *   kapsamı şimdiye uzatır, değilse sistemden yeniden bağlamasını ister. Kapsam dinleyicinin kesintisiz bağlı
 *   olduğu dönemlerdir; dışında "hiçbir şey çalmadı" denmez.
 */
class GozlemToplayici(
    private val kayit: GozlemKayitlari,
    private val kaynaklar: GozlemKaynaklari,
    private val saat: () -> ZonedDateTime,
) {
    fun calisiyor(k: Kaynak): Boolean =
        if (k == Kaynak.PC) PcKaynagi.calisiyor(kayit.depo) else kayit.acikMi(k) && kaynaklar.izin(k) == IzinDurumu.VAR

    /** Son ajanda okumasının parmak izi (bellekte): aynı kaldıkça ajandaya bağlı hesaplar yenilenmez. */
    private var ajandaParmagi: Int? = null

    private fun simdiMs(): Long = saat().toInstant().toEpochMilli()

    @Synchronized
    fun topla(): ToplamaSonucu = toplaEtkili().first

    @Synchronized
    internal fun toplaEtkili(): Pair<ToplamaSonucu, ToplamaEtkisi> {
        val simdi = saat()
        val ms = simdi.toInstant().toEpochMilli()
        val guvenilen = guvenilenSaat(ms)
        val yeni = LinkedHashMap<Kaynak, Int>()
        val hatali = LinkedHashSet<Kaynak>()
        var telefonBas: Long? = null
        var ajandaDegisti = false
        val dokun = { t: Long -> telefonBas = minOf(telefonBas ?: t, t) }
        for (k in Kaynak.entries) {
            // PC telefonda toplanmaz: kayıtlarını kanal çeker (`PcKanali`).
            if (k == Kaynak.PC || !calisiyor(k)) continue
            try {
                yeni[k] = when (k) {
                    Kaynak.EKRAN -> ekranTopla(ms, guvenilen, dokun)
                    Kaynak.ADIM -> adimTopla(ms, guvenilen, dokun)
                    Kaynak.SARJ -> sarjTopla(ms, guvenilen, dokun)
                    Kaynak.AJANDA -> {
                        val (n, degisti) = ajandaTopla(simdi, guvenilen)
                        if (degisti) ajandaDegisti = true
                        n
                    }
                    Kaynak.MEDYA -> medyaTopla(ms, guvenilen, dokun)
                    // Kulis'in gün hesabına girmez: dokunmaz (önbellek düşmez).
                    Kaynak.BILDIRIM -> bildirimTopla(ms, guvenilen)
                    Kaynak.PC -> 0
                }
            } catch (e: Exception) {
                hatali.add(k)
                // Yarım yazılmış olabilir: neyin değiştiği bilinmiyor.
                if (k == Kaynak.AJANDA) {
                    ajandaParmagi = null
                    ajandaDegisti = true
                } else dokun(Long.MIN_VALUE)
            }
        }
        val budanan = budaGerekirse(ms, guvenilen)
        return ToplamaSonucu(yeni, hatali) to ToplamaEtkisi(telefonBas, ajandaDegisti, budanan)
    }

    /**
     * Saat denetimi: [ms] anında **güvenilen saat**. Saklama sürelerinin hepsi (ham satırlar, medya adları, gözlem
     * dönemleri) yalnız bununla ölçülür.
     *
     * Saat ileri sıçramışsa (son yazımdan [SICRAMA_MS]'den uzun ara: telefon kapalı kalmış da olabilir, saat yanlış
     * ayarlanmış da) sıçramanın kendisine [BUDAMA_BEKLEME_MS] boyunca güvenilmez: o süre içinde güvenilen saat, son
     * yazımın anı artı sıçramadan beri geçen süredir. Budama beklemez, yalnız bu geride kalan saate göre yapılır:
     * sıçrama yüzünden tek satır ve tek dönem fazladan silinmez (yanlışlıkla yıllar ileri alınmış saat geçmişi
     * silemez), ama sıçramadan bağımsız olarak ömrü dolmuş olan da beklemeden gider. Bekleme dolunca saate yeniden
     * bütünüyle güvenilir; saat sıçrama anından geriye dönerse bekleme kalkar.
     *
     * Bekleme sürerken görülen yeni sıçrama beklemeyi **yenilemez** (o arayı da güvenilen saatten düşer): telefon sık
     * sık günlerce kapalı kalıyorsa bekleme sonsuza dek uzamaz ve video ve müzik adları [MEDYA_AD_SAKLAMA_GUN] sözünü
     * en çok kapalı geçen ara ve bir bekleme süresi kadar aşar. (Eskiden bekleme her sıçramada baştan başlıyor ve
     * beklerken hiç budanmıyordu: böyle bir telefonda adlar hiç silinmiyordu.)
     *
     * **Bir imleci ilerleten her yol** (saatlik toplama, dinleyicinin yoklaması ve olayları, şarj alıcısı, ajanda
     * gözlemcisi) hiçbir imleci yazmadan **önce** bunu çağırır: sıçrama "son yazım"la, yani bütün kaynakların
     * imleçlerinin en yenisiyle ölçülür ve onu ilk gören yol hangisiyse bekleme orada başlar. (Eskiden yalnız saatlik
     * toplama bakıyordu: sıçramayı ondan önce gören dinleyici yoklaması kendi imlecini yanlış saate çekiyor, sonraki
     * toplama sıçramayı göremiyor ve bütün geçmişi siliyordu.) Aynı anda yinelenen çağrı aynı değeri verir.
     *
     * Döner: güvenilen saat; `null`: bilinmiyor (eski sürümün başlattığı bekleme: güvenilen an yazılmamış), o bekleme
     * boyunca hiçbir şey budanmaz.
     */
    private fun guvenilenSaat(ms: Long): Long? {
        val oncekiSon = Kaynak.entries.mapNotNull { kayit.sonAn(it) }.maxOrNull()
        var bekle = kayit.ayar(BUDAMA_BEKLE)?.toLongOrNull()
        var guvenli = kayit.ayar(BUDAMA_GUVENLI)?.toLongOrNull()
        if (bekle == null || ms < bekle || ms - bekle >= BUDAMA_BEKLEME_MS) {
            bekle = null
            guvenli = null
        }
        if (oncekiSon != null && ms - oncekiSon > SICRAMA_MS) {
            if (bekle == null) {
                // Yeni bekleme: saate son toplamanın anına dek güvenilir.
                bekle = ms
                guvenli = oncekiSon
            } else {
                // Beklerken yeni sıçrama: bekleme uzamaz; bu ara da güvenilen saatten düşer.
                guvenli = guvenli?.minus(ms - oncekiSon)
            }
        }
        kayit.ayarYaz(BUDAMA_BEKLE, bekle?.toString())
        kayit.ayarYaz(BUDAMA_GUVENLI, guvenli?.toString())
        return if (bekle == null) ms else guvenli?.let { minOf(ms, it + (ms - bekle)) }
    }

    /**
     * İmlecin [ms] anındaki hâli ([GozlemKayitlari.Imlec.ilerle]); eski dönemlerin ömrü [guvenilen] saate göre ölçülür
     * ([guvenilenSaat]). Güvenilen saat bilinmiyorsa hiçbir dönem atılmaz.
     */
    private fun GozlemKayitlari.Imlec.ilerlet(ms: Long, guvenilen: Long?, okunanBas: Long? = null, ilkAday: Long = ms): GozlemKayitlari.Imlec =
        ilerle(ms, okunanBas, ilkAday, saklamaMs = if (guvenilen == null) Long.MAX_VALUE else DONEM_SAKLAMA_MS, guvenilenMs = guvenilen ?: ms)

    /**
     * Çok eski ham satırları siler; yaş [guvenilen] saate göre ölçülür ([guvenilenSaat]; `null`: budanmaz).
     *
     * Döner: medya adları silindiyse hesabı değişen günlerin aralığı (o günlerin oturumları artık adsızdır); yoksa
     * `null`. Ham satırların [HAM_SAKLAMA_GUN] budaması hesabın baktığı günlerin ([GozlemMotoru.GECMIS_GUN]) dışındadır.
     */
    private fun budaGerekirse(ms: Long, guvenilen: Long?): Aralik? {
        // Günde bir kez yeter (her toplamada bütün gün kovalarının adını taramaya gerek yok).
        val gun = Math.floorDiv(ms, GUN_MS)
        var budanan: Aralik? = null
        if (guvenilen != null && gun != sonBudamaGunu) {
            // Bildirim sayıları: biten günler sayıya çevrilir (kaynak kapalıyken de), sonra ham satırların ve konuşma
            // adlarının kısa ömrü (EZBER.md §3.2). Kulis'in gün hesabına girmez.
            BildirimDefteri(kayit.depo).bakim(saat().zone, guvenilen)
            kayit.depo.buda(guvenilen - HAM_SAKLAMA_GUN * GUN_MS)
            // Video ve müzik adlarının ömrü kısadır: ad gider, oturumun süresi ve uygulaması kalır.
            val adSiniri = guvenilen - MEDYA_AD_SAKLAMA_GUN * GUN_MS
            val once = kayit.depo.surum
            kayit.depo.buda(Defter.MEDYA_AD, adSiniri)
            if (kayit.depo.surum != once) {
                // Silinen kovalar: önceki budamanın sınırından bu sınıra (kova UTC günüdür: birer gün payla). Bu süreçte
                // ilk budamaysa önceki sınır bilinmez: sınırdan eski bütün günler.
                budanan = Aralik(sonAdSiniri?.minus(2 * GUN_MS) ?: Long.MIN_VALUE, adSiniri + GUN_MS)
            }
            sonAdSiniri = maxOf(sonAdSiniri ?: adSiniri, adSiniri)
            // PC'den gelen video ve müzik adları da aynı sözle (90 gün; `PcDefteri`).
            kayit.depo.buda(Defter.PC_AD, guvenilen - PcDefteri.AD_SAKLAMA_GUN * GUN_MS)
            sonBudamaGunu = gun
        }
        return budanan
    }

    private var sonBudamaGunu = Long.MIN_VALUE

    /** Bu süreçte medya adlarının son budandığı sınır. */
    private var sonAdSiniri: Long? = null

    /** Kaynağı açar ya da kapatır. Toplamayla aynı kilitte. */
    @Synchronized
    fun kaynagiAc(k: Kaynak, acik: Boolean) {
        kayit.acikYaz(k, acik, simdiMs())
        if (k == Kaynak.MEDYA) medyaSifirla()
        if (k == Kaynak.BILDIRIM) bildirimSonYazim = null
    }

    /**
     * Kaynağın bütün verisini siler. Toplamayla aynı kilittedir: süren toplama biter, sonra silinir (silinen satırlar
     * geri yazılmaz). Önce silinme anı yazılır, sonra veri silinir: arada süreç ölse de silinen dönem geri doldurulmaz.
     */
    @Synchronized
    fun kaynagiSil(k: Kaynak) {
        kayit.silindiYaz(k, simdiMs())
        kayit.depo.sil(k)
        if (k == Kaynak.AJANDA) ajandaParmagi = null
        if (k == Kaynak.MEDYA) medyaSifirla()
        if (k == Kaynak.BILDIRIM) bildirimSonYazim = null
    }

    /** Şarj alıcısından: an kesindir. */
    @Synchronized
    fun sarjDegisti(takili: Boolean, yuzde: Int?) {
        sarjDegistiEtkili(takili, yuzde)
    }

    @Synchronized
    internal fun sarjDegistiEtkili(takili: Boolean, yuzde: Int?): ToplamaEtkisi {
        if (!calisiyor(Kaynak.SARJ)) return ToplamaEtkisi()
        val ms = simdiMs()
        val guvenilen = guvenilenSaat(ms)
        val im = kayit.imlec(Kaynak.SARJ)
        kayit.sarjYaz(listOf(SarjOlayi(ms, takili, yuzde, kesin = true)))
        if (kayit.sonSarj() != takili) kayit.sonSarjYaz(takili)
        kayit.imlecYaz(Kaynak.SARJ, im.ilerlet(ms, guvenilen, kesikBasi(Kaynak.SARJ, im, ms)))
        return ToplamaEtkisi(telefonBas = minOf(im.sonMs ?: ms, ms))
    }

    /** Çekirdek gözlemcisinden (kayıt değişti): yalnız ajanda izini yeniler; an fark edildiği andır. */
    @Synchronized
    fun ajandaDegisti(): Int {
        if (!calisiyor(Kaynak.AJANDA)) return 0
        val simdi = saat()
        return ajandaTopla(simdi, guvenilenSaat(simdi.toInstant().toEpochMilli())).first
    }

    /**
     * Kullanıcı kaynağı son toplamadan sonra kapatıp açtıysa (ya da sildiyse) gözlem kesildi: yeni dönem şimdi başlar
     * (dönen değer). Kesinti yoksa `null` (süren dönem uzar).
     */
    private fun kesikBasi(k: Kaynak, im: GozlemKayitlari.Imlec, ms: Long): Long? {
        val son = im.sonMs ?: return null
        val sinir = kayit.geriDoldurmaSiniri(k) ?: return null
        return if (sinir > son) ms else null
    }

    // ---- ekran ---------------------------------------------------------------------------------------------------

    private fun ekranTopla(ms: Long, guvenilen: Long?, dokun: (Long) -> Unit): Int {
        val okuyucu = kaynaklar.kullanim ?: return 0
        val im = kayit.imlec(Kaynak.EKRAN)
        val son = im.sonMs
        var bas = when {
            son == null -> ms - GERI_DOLDURMA_MS
            son > ms -> ms - GUN_MS
            else -> son - ORTUSME_MS
        }
        val sinir = kayit.geriDoldurmaSiniri(Kaynak.EKRAN)
        sinir?.let { bas = maxOf(bas, it) }
        bas = minOf(maxOf(bas, ms - GERI_DOLDURMA_MS), ms)
        val olaylar = sikistir(okuyucu.olaylar(bas, ms).filter { it.anMs in bas..ms }.sortedBy { it.anMs })
        dokun(minOf(bas, son ?: bas))
        val yazilan = kayit.ekranYaz(olaylar)
        val bilinen = kayit.uygulamalar()
        val yeniPaketler = olaylar.mapNotNull { it.paket }.distinct().filter { it !in bilinen }
        kayit.uygulamaYaz(yeniPaketler.mapNotNull { runCatching { okuyucu.uygulama(it) }.getOrNull() })
        // Okunan aralık süren dönemin sonundan sonra başlıyorsa arası gözlenmedi ve yeni dönem başlar: kullanıcının
        // çizdiği sınırdan (kapatıp açma, silme) başlayan okumada o sınırdan; sistemin saklama süresine takılan okumada
        // (ne kadar geriye verdiği bilinmez) ilk olaydan.
        val ilkOlay = olaylar.firstOrNull()?.anMs ?: ms
        val saklamayaTakildi = son != null && son <= ms && bas > son && (sinir == null || sinir < bas)
        kayit.imlecYaz(
            Kaynak.EKRAN,
            im.ilerlet(ms, guvenilen, okunanBas = if (saklamayaTakildi) ilkOlay else bas, ilkAday = ilkOlay),
        )
        return yazilan
    }

    // ---- adım ve şarj --------------------------------------------------------------------------------------------

    private fun adimTopla(ms: Long, guvenilen: Long?, dokun: (Long) -> Unit): Int {
        val o = kaynaklar.adim?.oku() ?: return 0
        val im = kayit.imlec(Kaynak.ADIM)
        dokun(minOf(im.sonMs ?: ms, ms))
        val n = kayit.adimYaz(listOf(AdimOrnegi(ms, o.sayac, o.acilistanBeriMs, o.acilisNo)))
        kayit.imlecYaz(Kaynak.ADIM, im.ilerlet(ms, guvenilen, kesikBasi(Kaynak.ADIM, im, ms)))
        return n
    }

    private fun sarjTopla(ms: Long, guvenilen: Long?, dokun: (Long) -> Unit): Int {
        val h = kaynaklar.sarj?.oku() ?: return 0
        val im = kayit.imlec(Kaynak.SARJ)
        // Şarj örnekle izlenir: uzun süre örnek alınmadıysa (telefon kapalıydı, uygulama durdurulmuştu) arada takılı
        // mıydı bilinmez; gözlem kesilmiş sayılır.
        val kesik = kesikBasi(Kaynak.SARJ, im, ms) ?: im.sonMs?.let { if (ms - it > SARJ_KESINTI_MS) ms else null }
        dokun(minOf(im.sonMs ?: ms, ms))
        var n = 0
        val sonHal = kayit.sonSarj()
        // Yeni dönemin başında hal yeniden yazılır: önceki dönemin "takılı"sı kapalı aranın ötesine taşınmaz.
        if (kesik != null || sonHal != h.takili) {
            n = kayit.sarjYaz(listOf(SarjOlayi(ms, h.takili, h.yuzde, kesin = false)))
            if (sonHal != h.takili) kayit.sonSarjYaz(h.takili)
        }
        kayit.imlecYaz(Kaynak.SARJ, im.ilerlet(ms, guvenilen, kesik))
        return n
    }

    // ---- medya ---------------------------------------------------------------------------------------------------

    /** Saatlik yoklama: dinleyici bağlıysa kapsam şimdiye uzar; değilse sistemden yeniden bağlaması istenir. */
    private fun medyaTopla(ms: Long, guvenilen: Long?, dokun: (Long) -> Unit): Int {
        val okuyucu = kaynaklar.medya ?: return 0
        val bagli = okuyucu.bagliBeri()
        if (bagli == null) {
            // Kapsam uzamaz: dinleyicinin yaşadığı bilinen son anda kalır, sonrası bilinmez.
            okuyucu.yenidenBagla()
            return 0
        }
        dokun(medyaKapsami(ms, bagli, guvenilen, kayit.geriDoldurmaSiniri(Kaynak.MEDYA)))
        return 0
    }

    /**
     * Dinleyici [bagliBeriMs]'ten beri kesintisiz bağlı: kapsam [ms]'e uzar. Bağlantı süren dönemin sonundan sonra
     * başladıysa (süreç ölüp yeniden bağlandı) ya da kullanıcı kaynağı o arada kapatıp açtıysa yeni dönem başlar.
     * Döner: hesabı etkilenen en eski an.
     * @param sinir kullanıcının çizdiği sınır ([GozlemKayitlari.geriDoldurmaSiniri]): kapsam ondan önce başlamaz.
     */
    private fun medyaKapsami(ms: Long, bagliBeriMs: Long, guvenilen: Long?, sinir: Long?): Long {
        val im = kayit.imlec(Kaynak.MEDYA)
        val bas = minOf(maxOf(bagliBeriMs, sinir ?: Long.MIN_VALUE), ms)
        kayit.imlecYaz(Kaynak.MEDYA, im.ilerlet(ms, guvenilen, okunanBas = bas, ilkAday = bas))
        medyaSonYazim = bagliBeriMs to ms
        // Süren dönem uzadıysa yalnız eski ucundan sonrası değişti; yeni dönem başladıysa başından sonrası.
        val oncekiUc = im.kapsam.lastOrNull()?.bitMs ?: im.sonMs
        return minOf(if (oncekiUc != null && bas <= oncekiUc) oncekiUc else bas, ms)
    }

    /** Bu süreçte kapsamın son yazıldığı bağlantı ve an (olaysız yoklamaları seyreltmek için; depoya bakılmadan). */
    private var medyaSonYazim: Pair<Long, Long>? = null

    /**
     * Bu süreçte "başladı"sı yazılmış, "bitti"si henüz gelmemiş oturumlar. Dinleyici aynı süreçte yaşar: süreç ölünce
     * ikisi birlikte sıfırlanır. Kaynak silinince ya da açılıp kapanınca boşalır ([medyaSifirla]): o andan önce
     * başlamış oturumun sonradan gelen adı ya da bitişi artık hiçbir "başladı"ya ait değildir ve yazılmaz (silinen
     * içeriğin adı sahipsiz bir satır olarak geri gelmez).
     */
    private val medyaAciklar = HashSet<String>()

    private fun medyaSifirla() {
        medyaAciklar.clear()
        medyaSonYazim = null
    }

    /** Paket -> tür; bu süreçte paket başına bir kez sorulur. */
    private val medyaTurleri = HashMap<String, UygulamaTuru>()

    /**
     * Paketin medya oturumu kaynağa girmiyor mu ([MedyaHesabi.elenir]: mesajlaşma). Tür okuyucudan; paket görünmüyorsa
     * yerleşik listeden.
     */
    private fun medyaElenir(paket: String): Boolean = MedyaHesabi.elenir(
        medyaTurleri.getOrPut(paket) { runCatching { kaynaklar.medya?.uygulama(paket) }.getOrNull()?.tur ?: UygulamaTurleri.tur(paket, null) },
    )

    /**
     * Dinleyiciden: yeni olaylar ([olaylar] boşsa yalnız yoklama: "hâlâ bağlıyım"). Olaylar yazılır, yeni uygulamanın
     * adı öğrenilir ve kapsam şimdiye uzar. Kaynak çalışmıyorsa (kapalı ya da izinsiz) hiçbir şey yazılmaz.
     *
     * Olaysız yoklama, aynı bağlantının son yazımından [YOKLAMA_EN_SIK_MS] geçmeden gelirse hiçbir şey yapmaz (depo
     * okunmaz, yazılmaz; dönen etki boştur): dinleyici ne kadar sık çağırırsa çağırsın yazım dakikalık yoklamayla ve
     * gerçek olaylarla sınırlı kalır. "Başladı"sı bu süreçte görülmemiş oturumun adı ve bitişi yazılmaz
     * ([medyaAciklar]). Mesajlaşma uygulamasının oturumu hiç yazılmaz ([medyaElenir]); kapsam yine uzar.
     *
     * Kullanıcının çizdiği sınırdan ([GozlemKayitlari.geriDoldurmaSiniri]: "Kulis geçmişini sil", kaynağı yeniden açma)
     * **önce damgalanmış** olay yazılmaz: "başladı"sı açıklar arasına girmez, dolayısıyla adı ve bitişi de yazılmaz.
     * Silme anından önceye ait hiçbir ad ya da olay, silmeden sonra diske düşmez; o an süren içerik dinleyicinin yeniden
     * göstermesiyle ([MedyaOkuyucu.yenidenEsle]) sınırdan sonraki damgayla yeniden başlar.
     * @param bagliBeriMs olayları üreten bağlantının başladığı an (dinleyici koparken yolladığı son olaylarda da).
     */
    @Synchronized
    internal fun medyaOlaylariEtkili(olaylar: List<MedyaOlayi>, bagliBeriMs: Long): ToplamaEtkisi {
        val simdi = simdiMs()
        if (olaylar.isEmpty()) {
            val son = medyaSonYazim
            if (son != null && son.first == bagliBeriMs && simdi - son.second in 0 until YOKLAMA_EN_SIK_MS) return ToplamaEtkisi()
        }
        if (!calisiyor(Kaynak.MEDYA)) return ToplamaEtkisi()
        // Kullanıcının çizdiği sınır (silme, yeniden açma). Olayı dinleyici damgalar, yazım bu kilitte sırasını bekler:
        // silme ya da açma işi öndeyken damgalanan olay buraya sınırdan sonra, sınırdan önceki damgayla gelir.
        val sinir = kayit.geriDoldurmaSiniri(Kaynak.MEDYA)
        val sinirdanSonra = { o: MedyaOlayi -> sinir == null || o.anMs >= sinir }
        val gecerli = ArrayList<MedyaOlayi>(olaylar.size)
        for (o in olaylar) {
            val yazilir = when (o.tur) {
                // Mesajlaşma uygulamasının ve sınırdan önce damgalanmış "başladı" yazılmaz; açıklar arasına girmediği
                // için adı ve bitişi de yazılmaz.
                MedyaOlayTuru.BASLADI -> sinirdanSonra(o) && o.paket != null && !medyaElenir(o.paket) && medyaAciklar.add(o.oturum)
                MedyaOlayTuru.BITTI -> medyaAciklar.remove(o.oturum) && sinirdanSonra(o)
                MedyaOlayTuru.AD -> sinirdanSonra(o) && o.oturum in medyaAciklar
            }
            if (yazilir) gecerli.add(o)
        }
        val ms = maxOf(simdi, gecerli.maxOfOrNull { it.anMs } ?: Long.MIN_VALUE)
        // Hiçbir şey yazılmadan önce: saat sıçradıysa bunu ilk gören bu yoldur (dinleyici dakikada bir yoklar).
        val guvenilen = guvenilenSaat(ms)
        kayit.medyaYaz(gecerli, adlar = kayit.medyaAdlariAcik())
        val paketler = gecerli.mapNotNull { it.paket }.distinct()
        if (paketler.isNotEmpty()) {
            val bilinen = kayit.medyaUygulamalari()
            val okuyucu = kaynaklar.medya
            kayit.medyaUygulamaYaz(paketler.filter { it !in bilinen }.mapNotNull { p -> runCatching { okuyucu?.uygulama(p) }.getOrNull() })
        }
        val kapsamBas = medyaKapsami(ms, bagliBeriMs, guvenilen, sinir)
        return ToplamaEtkisi(telefonBas = minOf(kapsamBas, gecerli.minOfOrNull { it.anMs } ?: kapsamBas))
    }

    /** Ad saklamayı açar ya da kapatır (toplamayla aynı kilitte; kapatmak yazılmış adları silmez). */
    @Synchronized
    fun medyaAdlariniSakla(sakla: Boolean) = kayit.medyaAdlariYaz(sakla)

    // ---- bildirim (Bildirim.kt) -----------------------------------------------------------------------------------

    /**
     * Saatlik yoklama: dinleyici bağlıysa kapsam şimdiye uzar ve biten günler sayıya çevrilir; değilse sistemden
     * yeniden bağlaması istenir (kapsam uzamaz: sonrası bilinmez).
     */
    private fun bildirimTopla(ms: Long, guvenilen: Long?): Int {
        val okuyucu = kaynaklar.bildirim ?: return 0
        val bagli = okuyucu.bagliBeri()
        if (bagli == null) {
            okuyucu.yenidenBagla()
            return 0
        }
        bildirimKapsami(ms, bagli, guvenilen, kayit.geriDoldurmaSiniri(Kaynak.BILDIRIM))
        // Güvenilen saatle: yanlış ileri saat "biten günleri" ileri taşımasın (BildirimDefteri.ozetle).
        if (guvenilen != null) BildirimDefteri(kayit.depo).ozetle(guvenilen, saat().zone)
        return 0
    }

    /** Dinleyici [bagliBeriMs]'ten beri bağlı: kapsam [ms]'e uzar (yeni bağlantı yeni dönemdir; [medyaKapsami] gibi). */
    private fun bildirimKapsami(ms: Long, bagliBeriMs: Long, guvenilen: Long?, sinir: Long?) {
        val im = kayit.imlec(Kaynak.BILDIRIM)
        val bas = minOf(maxOf(bagliBeriMs, sinir ?: Long.MIN_VALUE), ms)
        kayit.imlecYaz(Kaynak.BILDIRIM, im.ilerlet(ms, guvenilen, okunanBas = bas, ilkAday = bas))
        bildirimSonYazim = bagliBeriMs to ms
    }

    /** Bu süreçte bildirim kapsamının son yazıldığı bağlantı ve an (boş yoklamaları seyreltmek için). */
    private var bildirimSonYazim: Pair<Long, Long>? = null

    /**
     * Dinleyiciden: sayılan bildirimler ([anlar] boşsa yalnız "bağlıyım" yoklaması). Kaynak çalışmıyorsa (kapalı ya da
     * izinsiz) **hiçbir şey yazılmaz**. Kullanıcının çizdiği sınırdan ([GozlemKayitlari.geriDoldurmaSiniri]) önce
     * damgalanmış bildirim yazılmaz. Boş yoklama aynı bağlantının son yazımından [YOKLAMA_EN_SIK_MS] geçmeden gelirse
     * hiçbir şey yapmaz. Kulis'in gün hesabına girmediği için etkisi boştur.
     */
    @Synchronized
    internal fun bildirimlerEtkili(anlar: List<BildirimAni>, bagliBeriMs: Long): ToplamaEtkisi {
        val simdi = simdiMs()
        if (anlar.isEmpty()) {
            val son = bildirimSonYazim
            if (son != null && son.first == bagliBeriMs && simdi - son.second in 0 until YOKLAMA_EN_SIK_MS) return ToplamaEtkisi()
        }
        if (!calisiyor(Kaynak.BILDIRIM)) return ToplamaEtkisi()
        val sinir = kayit.geriDoldurmaSiniri(Kaynak.BILDIRIM)
        val gecerli = anlar.filter { sinir == null || it.anMs >= sinir }
        val ms = maxOf(simdi, gecerli.maxOfOrNull { it.anMs } ?: Long.MIN_VALUE)
        // Hiçbir şey yazılmadan önce (saat sıçraması; bkz. guvenilenSaat).
        val guvenilen = guvenilenSaat(ms)
        // Konuşma adının son görülmesi güvenilen saatle: yanlış ileri saat adın 90 günlük ömrünü uzatmasın.
        BildirimDefteri(kayit.depo).yaz(gecerli, guvenilen ?: ms)
        bildirimKapsami(ms, bagliBeriMs, guvenilen, sinir)
        return ToplamaEtkisi()
    }

    // ---- ajanda --------------------------------------------------------------------------------------------------

    /** Döner: yazılan olay sayısı ve ajandanın (kayıtlar, örnekler, olaylar, iz) son okumadan beri değişip değişmediği. */
    private fun ajandaTopla(simdi: ZonedDateTime, guvenilen: Long?): Pair<Int, Boolean> {
        val okuyucu = kaynaklar.ajanda ?: return 0 to false
        val ms = simdi.toInstant().toEpochMilli()
        val dilim = simdi.zone
        val bugun = simdi.toLocalDate()
        val tumu = okuyucu.tumu() ?: throw IllegalStateException("ajanda okunamadı")
        val onceki = kayit.iz()
        val im = kayit.imlec(Kaynak.AJANDA)
        val ilkKez = im.sonMs == null

        val simdiki = LinkedHashMap<String, AjandaIsi>()
        for (i in tumu) if (i.ornekTarihi == null && !i.tekrarli) simdiki[i.kimlik] = i
        val ornekler = ArrayList<AjandaIsi>()
        val okunamayanGunler = HashSet<LocalDate>()
        var g = bugun.minusDays(IZ_GERI_GUN)
        while (!g.isAfter(bugun.plusDays(IZ_ILERI_GUN))) {
            val gunun = okuyucu.gun(g)
            if (gunun == null) okunamayanGunler.add(g)
            else for (i in gunun) if (i.ornekTarihi != null) {
                simdiki[i.kimlik] = i
                ornekler.add(i)
            }
            g = g.plusDays(1)
        }

        val olaylar = ArrayList<IsOlayi>()
        if (!ilkKez) {
            val sonMs = im.sonMs ?: ms
            for ((kimlik, i) in simdiki) {
                val o = onceki[kimlik]
                val planMs = planAni(i.gun, i.saat, dilim)
                // Tekrar örneği serinin güncelleme anını taşır: o an yalnız son toplamadan beri ise bu değişimindir.
                val ornek = i.ornekTarihi != null
                val kesin = i.guncellemeMs in (sonMs - ORTUSME_MS + 1)..ms
                if (o == null) {
                    // İzde yokken bitmiş gelen iş. Tekrarsız kayıt, motor ajandayı izlemeye başladıktan sonra
                    // değişmişse (başka cihazda açılıp bitirilmiş, eşitlemeyle gelmiş) bitişi izleme dönemindedir:
                    // kendi son değişimine yazılır. Daha eskisi (eşitlemeyle gelen geçmiş) ve tekrar örneği olaysız
                    // kalır: bitişini görmedik; tahmini bitişini izdeki bitmiş görülme anı verir.
                    val izlemedeDegisti = i.guncellemeMs in ((im.ilkMs ?: ms) + 1)..ms
                    if (i.durum == IsDurumu.TAMAM && !ornek && (kesin || izlemedeDegisti)) {
                        olaylar.add(IsOlayi(i.guncellemeMs, IsOlayTuru.BITTI, kimlik, planMs, null, kesin))
                    }
                    continue
                }
                val an = anTahmini(i.guncellemeMs, o.guncellemeMs, sonMs, ms)
                when {
                    // Geç fark edilen örnek bitişine an uydurulmaz: bitiş görüldü, anı yok (kendi gününde sayılır).
                    o.durum != IsDurumu.TAMAM && i.durum == IsDurumu.TAMAM ->
                        if (kesin || !ornek) olaylar.add(IsOlayi(an, IsOlayTuru.BITTI, kimlik, planMs, null, kesin))
                        else olaylar.add(IsOlayi(ms, IsOlayTuru.BITTI_ANSIZ, kimlik, planMs, null, false))
                    o.durum != IsDurumu.IPTAL && i.durum == IsDurumu.IPTAL ->
                        olaylar.add(IsOlayi(an, IsOlayTuru.IPTAL, kimlik, planMs, null, kesin))
                    o.durum != IsDurumu.ACIK && i.durum == IsDurumu.ACIK ->
                        olaylar.add(IsOlayi(an, IsOlayTuru.YENIDEN_ACILDI, kimlik, planMs, null, kesin))
                }
                if (o.durum == IsDurumu.ACIK && i.durum == IsDurumu.ACIK && ertelendiMi(o, i, planMs)) {
                    olaylar.add(IsOlayi(an, IsOlayTuru.ERTELENDI, kimlik, o.planMs, planMs, kesin))
                }
            }
        }

        // Yeni iz: şimdiki haller; okunamayan günlerin örnekleri eski haliyle kalır. Bitmiş kalan işin bitmiş görülme
        // anı korunur (sonradan düzenlenen eski bitmiş kayıt yeniden "bitti" sayılmasın).
        val yeniIz = LinkedHashMap<String, GozlemKayitlari.IzSatiri>()
        for ((kimlik, o) in onceki) if (o.gun != null && o.gun in okunamayanGunler && kimlik.contains('@')) yeniIz[kimlik] = o
        for ((kimlik, i) in simdiki) {
            val bitmis = if (i.durum != IsDurumu.TAMAM) null
            else onceki[kimlik]?.takeIf { it.durum == IsDurumu.TAMAM }?.bitmisMs?.takeIf { it > 0 } ?: i.guncellemeMs
            yeniIz[kimlik] = GozlemKayitlari.IzSatiri(i.durum, i.gun, i.saat, planAni(i.gun, i.saat, dilim), i.guncellemeMs, bitmis)
        }
        val izDegisti = yeniIz != onceki
        if (izDegisti) kayit.izYaz(yeniIz)
        val n = kayit.isYaz(olaylar)
        kayit.imlecYaz(Kaynak.AJANDA, im.ilerlet(ms, guvenilen, kesikBasi(Kaynak.AJANDA, im, ms)))
        val parmak = 31 * tumu.hashCode() + ornekler.hashCode()
        val degisti = izDegisti || n > 0 || ajandaParmagi != parmak
        ajandaParmagi = parmak
        return n to degisti
    }

    companion object {
        const val GUN_MS = 86_400_000L
        const val ORTUSME_MS = 10 * 60_000L
        const val GERI_DOLDURMA_MS = 10 * GUN_MS

        /** Ham satırların saklama süresi (günlük özetler bunlardan hesaplanır). */
        const val HAM_SAKLAMA_GUN = 400L

        /** Video ve müzik adlarının (`medya-ad` defteri) saklama süresi; süre ve uygulama [HAM_SAKLAMA_GUN] kalır. */
        const val MEDYA_AD_SAKLAMA_GUN = 90L

        /** Gözlenen dönem kayıtlarının saklama süresi (ham satırlardan biraz uzun). */
        const val DONEM_SAKLAMA_MS = (HAM_SAKLAMA_GUN + 3) * GUN_MS

        /** Şarjın iki örneği arası bundan uzunsa aradaki hal bilinmez (yeni gözlem dönemi başlar). */
        const val SARJ_KESINTI_MS = 12 * 3_600_000L

        /** Son toplamadan bu kadar uzun ara "saat sıçradı" şüphesidir: budama ertelenir. */
        const val SICRAMA_MS = 2 * GUN_MS

        /** Sıçramadan sonra budamanın bekleme süresi (kullanıcının yanlış saati düzeltmesi için pay). */
        const val BUDAMA_BEKLEME_MS = 7 * GUN_MS

        /** `gozlem-ayarlar`'daki budama beklemesi anahtarı (sıçramanın görüldüğü an). */
        const val BUDAMA_BEKLE = "buda.bekle"

        /** `gozlem-ayarlar`'da, bekleme sürerken: sıçrama anında saatin güvenilen değeri (sıçramadan önceki son toplama). */
        const val BUDAMA_GUVENLI = "buda.guvenli"

        /**
         * Olaysız medya yoklaması süren dönemi bundan az uzatacaksa yazılmaz (aynı bağlantıda). En kısa oturum kadardır
         * ([MedyaHesabi.EN_KISA_MS]): kapsamın ucunda bu kadar eksik, gösterilecek hiçbir oturumu etkilemez.
         */
        const val YOKLAMA_EN_SIK_MS = MedyaHesabi.EN_KISA_MS

        /** Ajanda izinin tekrar örneklerini kapsayan pencere (bugünden geri ve ileri gün). */
        const val IZ_GERI_GUN = 7L
        const val IZ_ILERI_GUN = 14L

        /** Art arda aynı paketin öne gelişi tek olaya iner (etkinlik değişimleri uygulama değişimi değildir). */
        fun sikistir(olaylar: List<EkranOlayi>): List<EkranOlayi> {
            val sonuc = ArrayList<EkranOlayi>(olaylar.size)
            var sonPaket: String? = null
            for (o in olaylar) {
                when (o.tur) {
                    EkranOlayTuru.UYGULAMA -> {
                        if (o.paket == sonPaket) continue
                        sonPaket = o.paket
                    }
                    EkranOlayTuru.UYGULAMA_ARKADA -> if (o.paket == sonPaket) sonPaket = null
                    EkranOlayTuru.EKRAN_KAPANDI, EkranOlayTuru.KAPANIS, EkranOlayTuru.ACILIS -> sonPaket = null
                    else -> {}
                }
                sonuc.add(o)
            }
            return sonuc
        }

        /** Saatsiz işte günün başı; tarihsizde `null`. */
        fun planAni(gun: LocalDate?, saat: LocalTime?, dilim: ZoneId): Long? =
            gun?.let { ZonedDateTime.of(it, saat ?: LocalTime.MIDNIGHT, dilim).toInstant().toEpochMilli() }

        /**
         * Değişimin anı: kaydın güncelleme anı son toplamadan bu yana ise o (kesin). Daha eskiyse ama izde görülenden
         * yeniyse yine o (değişim başka cihazda yapılmış, eşitlemeyle geç gelmiş: fark edildiği güne yazılmaz;
         * tahmini). Hiçbiri değilse fark edildiği an.
         */
        internal fun anTahmini(guncellemeMs: Long, izGuncellemeMs: Long, sonMs: Long, ms: Long): Long = when {
            guncellemeMs in (sonMs - ORTUSME_MS + 1)..ms -> guncellemeMs
            guncellemeMs > izGuncellemeMs && guncellemeMs in 1..ms -> guncellemeMs
            else -> ms
        }

        /**
         * İş ileri mi alındı: iki ucu saatliyse an karşılaştırılır (dilim değişse de doğru); biri saatsizse gün
         * (saatsiz işin gün başı dilime göre kayar). Tarihsize alınmak da ertelemedir; tarihsizken tarih almak değil.
         */
        internal fun ertelendiMi(o: GozlemKayitlari.IzSatiri, i: AjandaIsi, yeniPlanMs: Long?): Boolean {
            if (o.gun == null) return false
            if (i.gun == null) return true
            if (o.saat != null && i.saat != null && o.planMs != null && yeniPlanMs != null) return yeniPlanMs > o.planMs + 60_000
            return i.gun.isAfter(o.gun)
        }
    }
}
