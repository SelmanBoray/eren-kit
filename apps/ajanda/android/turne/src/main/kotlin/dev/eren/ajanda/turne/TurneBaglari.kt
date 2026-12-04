package dev.eren.ajanda.turne

import android.content.Context
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.concurrent.CopyOnWriteArrayList

/** Ajanda eşleşmesinin `/vestiyer` için gereken kısmı. `pcSpki`: PC'nin eşleşmedeki açık anahtarı (SPKI DER). */
class VestiyerEslesmesi(val deviceId: String, val host: String, val port: Int, pcSpki: ByteArray) {
    private val spki = pcSpki.copyOf()
    fun pcSpki(): ByteArray = spki.copyOf()
    override fun toString() = "VestiyerEslesmesi($deviceId)"
}

/**
 * Uygulamanın PC eşleşmesi (`:app`'te `kimlik/` ve `PcAnahtari` üstüne kurulur). [imzala] cihazın PC eşleşme
 * anahtarıyla (Keystore) DER imza verir; `/gozlem`'deki `PcKimligi` ile aynı iş.
 */
interface VestiyerPcBaglantisi {
    fun eslesme(): VestiyerEslesmesi?
    fun imzala(veri: ByteArray): ByteArray
}

enum class BagDurumu(val kod: String) {
    /** Tablet geçerli `tanisma` yolladı; kullanıcı güvenlik kodunu henüz onaylamadı (en çok 15 dk). Sayfa gitmez. */
    ONAY_BEKLIYOR("onay_bekliyor"),

    /** Kullanıcı kodu onayladı: sayfalar gider. */
    ONAYLI("onayli"),
}

/** "Bağlı cihazlar" ekranının bir satırı. */
class BagBilgisi internal constructor(
    val bagId: String,
    val etiket: String?,
    val platform: Platform,
    val durum: BagDurumu,
    /** Güvenlik kodu (§4): onay ekranında ve "Güvenlik kodu" menüsünde gösterilir. */
    val guvenlikKodu: GuvenlikKodu,
    /** Yalnız [BagDurumu.ONAY_BEKLIYOR]: onayın son anı (bu cihazın saatiyle). */
    val onaySonMs: Long?,
    /** Tabletin bildirdiği şemalar (§7 `yetenek`): sayfa bunların en yeni uygun olanıyla üretilir. */
    val semalar: List<String>,
    /** PC'nin bu tablete giden son zarfı kabul ettiği an (`sonuc ok`). Tabletin okuduğunu göstermez (alındı yoktur). */
    val sonTeslimMs: Long?,
    /** Bu tablete henüz PC'ye ulaşmamış zarf sayısı. */
    val bekleyenZarf: Int,
    /** Tablet `tazele_iste` yolladı: bir sonraki işte bütün görünümler ve bir `dizin` yollanmalı ([TurneBaglari.tazelemeYapildi]). */
    val tazeleIstendi: Boolean,
) {
    override fun toString() = "BagBilgisi($bagId, ${durum.kod})"
}

sealed class TurneOlayi {
    /** Bağ listesi ya da kuyruk değişti. */
    object Degisti : TurneOlayi()

    /** Geçerli bir `tanisma` geldi: kod ekranı açılmalı ([BagBilgisi.guvenlikKodu]). */
    class TanismaGeldi(val bagId: String) : TurneOlayi()

    /** Kullanıcı onayladı: bütün görünümler ve bir `dizin` yollanmalı (boş `dizin` zaten kuyrukta). */
    class Onaylandi(val bagId: String) : TurneOlayi()

    /** Bağ kalktı. `tabletKaldirdi`: karşı taraf `ayrilma` yolladı; değilse bu cihaz kaldırdı ya da onay süresi doldu. */
    class BagKalkti(val bagId: String, val tabletKaldirdi: Boolean) : TurneOlayi()

    class TazelemeIstendi(val bagId: String) : TurneOlayi()
}

sealed class TanismaBaslatma {
    /** QR'da gösterilecek metin; `tid` iptal için. */
    class Qr(val metin: String, val tid: String, val sonMs: Long) : TanismaBaslatma()

    /** PC ile eşleşme yok (ya da PC anahtarı henüz bilinmiyor): QR'ın `pc` parmak izi kurulamaz. */
    object EslesmeYok : TanismaBaslatma()
}

enum class OnaySonucu { ONAYLANDI, SURE_DOLDU, YOK }

sealed class EsitlemeSonucu {
    class Tamam(val yollanan: Int, val alinan: Int, val kalan: Int) : EsitlemeSonucu()
    object EslesmeYok : EsitlemeSonucu()
    object Ulasilamadi : EsitlemeSonucu()

    /** Servis `/vestiyer`'i tanımıyor (HTTP 404): "PC'deki servis bu özelliği henüz tanımıyor." */
    object ServisEski : EsitlemeSonucu()

    /** Servis `error{code}` ile kapattı (§11). */
    class ServisHatasi(val kod: String) : EsitlemeSonucu()

    /** Servisin imzası eşleşmedeki PC anahtarıyla tutmadı: hiçbir şey yollanmadı. */
    object PcDogrulanamadi : EsitlemeSonucu()

    /** Servis sözleşmeye uymayan bir şey yolladı (boy, şema, beklenmeyen çerçeve, yanlış kutu): bağlantı kesildi. */
    class ProtokolIhlali(val neden: String) : EsitlemeSonucu()

    /** Kutu anahtarı işlemi düştü (§6.7): zarf tüketilmedi, imleç önünde durdu. `kalici`: kimlik sıfırlanmalı. */
    class AnahtarArizasi(val kalici: Boolean) : EsitlemeSonucu()

    /** Yerel depo yazılamadı. */
    object YerelHata : EsitlemeSonucu()

    override fun toString(): String = javaClass.simpleName
}

/**
 * Turne'nin telefon tarafı: bağlı cihazlar deposu, kalıcı giden kuyruk ve `/vestiyer` istemcisi. Sonraki dilimlerin
 * tek girişi:
 *
 * - [baglar], [izle]: bağ listesi (durum, güvenlik kodu, son teslim) ve değişiklikler.
 * - [tanismaBaslat] → QR; tablet `tanisma` yollayınca [esitle] onu kabul eder ([TurneOlayi.TanismaGeldi]);
 *   [onayla] (kullanıcı "Evet") ya da [reddet]; [tanismayiIptal] QR'ı geçersiz kılar.
 * - [sayfaKoy]: bir sayfayı bütün onaylı bağlara ya da birine kapatıp kuyruğa koyar; [dizinKoy] dizini kuyruktaki
 *   son görünüm sıralarından kurar.
 * - [bagiKaldir]: kart, güvenlik kodu girdileri, kuyruk ve işlenmiş kayıtları siler; PC'deki bekleyen zarfları
 *   (`geri_al`) ve ardından `ayrilma`'yı kuyruğa koyar.
 * - [esitle]: tek bir bağlantı (kimlik, öncelikli gidenler, kutuyu çek, kalan gidenler). Arka plan işi yoktur;
 *   çağıran ne zaman çağıracağını [sonrakiDenemeMs] ile seçer.
 *
 * Bütün yazmalar tek kilit altında ve tek indeks yazmasıyla atomiktir ([BagDeposu]). Onay kapısı tiplerdedir:
 * sayfa yalnız mührü doğrulanmış [OnayliAlici]'ya kapatılır (kayıt her seferinde [OnayliAlici.yukle] ile açılır).
 */
class TurneBaglari internal constructor(
    private val kimlikDeposu: KimlikDeposu,
    dizin: File,
    private val pc: VestiyerPcBaglantisi,
    private val soketAcici: VestiyerSoketAcici,
    private val rastgele: SecureRandom,
    private val saat: () -> Long,
    private val etiket: String?,
    /** Yalnız test: adlandırılmış noktalarda süreç ölümünü taklit eder (atar). */
    internal val kanca: (String) -> Unit = {},
    /** Gönderen başına tutulan işlenmiş `zarf_id` sayısı (en eskisi düşer); yalnız test küçültür. */
    private val azamiIslenmis: Int = AZAMI_ISLENMIS,
) {
    private val kilit = Any()
    private val oturumKilidi = Any()
    private val depo = BagDeposu(dizin)
    private val dinleyiciler = CopyOnWriteArrayList<(TurneOlayi) -> Unit>()
    private val olaylar = ArrayList<TurneOlayi>()

    /** Kuyruktan çıkan zarfların dosyaları: indeks yazıldıktan sonra silinir ([kaydet]). */
    private val silinecek = ArrayList<String>()
    private val sayaclarM = linkedMapOf<String, Int>()
    private val koyZamanlari = ArrayDeque<Long>()
    private val tanimsizZamanlari = ArrayDeque<Long>()

    @Volatile
    internal var kimlik: BagKimligi = kimlikDeposu.ac(etiket)
        private set
    private var hal: DepoHali = depo.ac(kimlik.bagId)
    private var gonderici: TurneGonderici = kimlik.gonderici(rastgele, saat)

    init {
        islem { kayitlariDogrula() }
    }

    @Volatile
    private var ardisikHata = 0

    @Volatile
    private var sonSonuc: EsitlemeSonucu? = null

    /** Bu cihazın kartı (QR'da ve `auth_response`'ta giden). */
    val kendiKarti: Kart get() = kimlik.kart

    // ------------------------------------------------------------------------------------------------
    // Okuma
    // ------------------------------------------------------------------------------------------------

    fun baglar(): List<BagBilgisi> = synchronized(kilit) {
        hal.baglar.values.map { b ->
            BagBilgisi(
                b.kart.bagId, b.kart.etiket, b.kart.platform, b.durum, b.girdiler.kod(kimlik.bagId, b.kart.bagId),
                if (b.durum == BagDurumu.ONAY_BEKLIYOR) b.kabulMs + Turne.ONAY_BEKLEME_MS else null,
                b.semalar, b.sonTeslimMs, hal.kuyruk.count { it.alici == b.kart.bagId && it.tur == KuyrukOgesi.Tur.KOY }, b.tazele,
            )
        }
    }

    /** Dinleyici kilit dışında, değişikliği yapan iş parçacığında çağrılır. Kapatınca çıkar. */
    fun izle(dinleyici: (TurneOlayi) -> Unit): AutoCloseable {
        dinleyiciler += dinleyici
        return AutoCloseable { dinleyiciler -= dinleyici }
    }

    /** Ağa gitmeyen sayaçlar (zarf açma kodları, düşen gidenler): yalnız tanı için. */
    fun sayaclar(): Map<String, Int> = synchronized(kilit) { LinkedHashMap(sayaclarM) }

    // ------------------------------------------------------------------------------------------------
    // Tanışma (§5, telefon tanıtandır)
    // ------------------------------------------------------------------------------------------------

    /** Yeni QR: bekleyen tanışma kalıcı yazılır (öncekiler `son` + 5 dk'ya dek canlı kalır). */
    fun tanismaBaslat(): TanismaBaslatma {
        val es = pc.eslesme() ?: return TanismaBaslatma.EslesmeYok
        val spki = es.pcSpki()
        if (!TurneP256.spkiGecerliMi(spki)) return TanismaBaslatma.EslesmeYok
        return islem {
            val simdi = saat()
            val qr = Tanisma.qrUret(kimlik.kart, Tanisma.pcParmakIzi(spki), simdi, rastgele)
            budaTanismalar(simdi)
            while (hal.tanismalar.size >= AZAMI_TANISMA) hal.tanismalar.removeAt(0).sil()
            hal.tanismalar += TanismaKaydi(qr.bekleyen.tid, qr.bekleyen.sir(), qr.bekleyen.son)
            qr.bekleyen.sil()
            kaydet()
            TanismaBaslatma.Qr(qr.metin, qr.bekleyen.tid, qr.bekleyen.son)
        }
    }

    /** QR kapatıldı: o `tid` artık kabul edilmez, `sir` silinir. */
    fun tanismayiIptal(tid: String): Unit = islem {
        val t = hal.tanismalar.filter { it.tid == tid }
        if (t.isNotEmpty()) {
            hal.tanismalar.removeAll(t.toSet())
            t.forEach { it.sil() }
            kaydet()
        }
    }

    /**
     * Kullanıcı "Evet" dedi. Bekleyen onay mührüyle geri yüklenir ve [OnaysizKatilan.onayla]'dan geçer (tek geçit);
     * onay kaydı bağla yazılır, ardından boş bir `dizin` kuyruğa girer (tablet onayı ilk `dizin`'den anlar).
     * Süre dolmuşsa bağ reddedilmiş gibi kaldırılır (`ayrilma`).
     */
    fun onayla(bagId: String): OnaySonucu = islem {
        val b = hal.baglar[bagId]?.takeIf { it.durum == BagDurumu.ONAY_BEKLIYOR } ?: return@islem OnaySonucu.YOK
        val simdi = saat()
        val katilan = onaysizKatilan(b) ?: run {
            kaldirIc(b, ayrilmaYolla = false)
            kaydet()
            return@islem OnaySonucu.YOK
        }
        if (katilan.suresiDolduMu(simdi)) {
            kaldirIc(b, ayrilmaYolla = true)
            kaydet()
            olaylar += TurneOlayi.BagKalkti(bagId, false)
            return@islem OnaySonucu.SURE_DOLDU
        }
        val alici = katilan.onayla(kimlik, simdi) ?: return@islem OnaySonucu.YOK
        b.durum = BagDurumu.ONAYLI
        b.onay = alici.kayit.json()
        b.bekleyenMuhur = null
        kuyrugaKoy(gonderici.sayfa(alici, SayfaIcerigi.Dizin(emptyList())), ONCELIK_SAYFA, null)
        kaydet()
        olaylar += TurneOlayi.Onaylandi(bagId)
        OnaySonucu.ONAYLANDI
    }

    /** Kullanıcı "Hayır" dedi (ya da ekranı kapattı): `ayrilma` yollanır, kart ve girdiler silinir. */
    fun reddet(bagId: String): Boolean = bagiKaldir(bagId)

    // ------------------------------------------------------------------------------------------------
    // Bağ kaldırma, kimlik
    // ------------------------------------------------------------------------------------------------

    /**
     * Bağı kaldırır: kart, güvenlik kodu girdileri, onay kaydı, kuyruktaki zarfları ve işlenmiş kayıtları siler; PC'de
     * bu tablete bırakılmış teslim edilmemiş zarfları geri alır (`geri_al`) ve `ayrilma` yollar (ikisi de kalıcı
     * kuyrukta, en önde; PC'ye ulaşılamasa da niyet kaybolmaz).
     */
    fun bagiKaldir(bagId: String): Boolean = islem {
        val b = hal.baglar[bagId] ?: return@islem false
        kaldirIc(b, ayrilmaYolla = true)
        kaydet()
        olaylar += TurneOlayi.BagKalkti(bagId, false)
        true
    }

    /**
     * "Bağ kimliğini sıfırla" (ya da kutu anahtarı kalıcı kayıp, [EsitlemeSonucu.AnahtarArizasi]): yeni `bag_id`; bütün
     * bağlar, kuyruk (eski kimlikle imzalı zarflar PC'de `zarf_gecersiz` alırdı), bekleyen tanışmalar ve imleç silinir.
     * PC eski kimliğin kutusunu ve bıraktığı zarfları kendisi siler (§10).
     */
    fun kimligiSifirla(): Unit = islem {
        kimlik = kimlikDeposu.sifirla(etiket)
        gonderici = kimlik.gonderici(rastgele, saat)
        hal.tanismalar.forEach { it.sil() }
        silinecek.clear()
        hal = depo.ac(kimlik.bagId)
        ardisikHata = 0
    }

    // ------------------------------------------------------------------------------------------------
    // Sayfalar
    // ------------------------------------------------------------------------------------------------

    /**
     * Sayfayı (`hedef` null ise) bütün onaylı bağlara ya da yalnız `hedef`'e kapatıp kuyruğa koyar; kuyruğa giren
     * zarf sayısını döndürür. Aynı alıcıya aynı yuvada bekleyen eski zarf yenisiyle değiştirilir (vestiyer de öyle
     * yapar). Alıcı başına kuyruk sınırı ([AZAMI_KUYRUK_ADET], [AZAMI_KUYRUK_BAYT]) dolmuşsa o alıcı atlanır.
     */
    fun sayfaKoy(icerik: SayfaIcerigi, hedef: String? = null): Int = islem {
        var n = 0
        for (b in onaylilar(hedef)) {
            val alici = OnayliAlici.yukle(kimlik, b.kart, b.onay) ?: continue
            if (kuyrukDolu(b.kart.bagId)) {
                say("kuyruk_dolu")
                continue
            }
            if (icerik is SayfaIcerigi.GorunumSil) {
                // "Unut": silinen yuvaların henüz PC'ye gitmemiş görünümleri de gitmez (sira kuralı tablette onları
                // zaten yok sayardı, ama silinmesi istenen içerik silmeden sonra tablete varıp açılırdı).
                val y = icerik.yuvalar?.map { yuvaKimligi(kimlik.yuvaTuzu, b.kart.bagId, it) }?.toSet()
                hal.kuyruk.filter { it.tur == KuyrukOgesi.Tur.KOY && it.alici == b.kart.bagId && it.icerikTur == "gorunum" && (y == null || it.yuva in y) }
                    .forEach(::kuyruktanCikar)
            }
            val z = gonderici.sayfa(alici, icerik)
            kuyrugaKoy(z, if (icerik is SayfaIcerigi.GorunumSil) ONCELIK_ONDE else ONCELIK_SAYFA, null)
            when (icerik) {
                is SayfaIcerigi.Gorunum -> b.gorunumler[icerik.yuvaAdi] = z.sira
                is SayfaIcerigi.GorunumSil -> icerik.yuvalar?.forEach { b.gorunumler.remove(it) } ?: b.gorunumler.clear()
                else -> Unit
            }
            n++
        }
        if (n > 0) kaydet()
        n
    }

    /** Her hedef için dizini, ona kuyruğa konmuş son görünümlerin sıralarından kurup kuyruğa koyar (§7). */
    fun dizinKoy(hedef: String? = null): Int = islem {
        var n = 0
        for (b in onaylilar(hedef)) {
            val alici = OnayliAlici.yukle(kimlik, b.kart, b.onay) ?: continue
            if (kuyrukDolu(b.kart.bagId)) continue
            val dizin = SayfaIcerigi.Dizin(b.gorunumler.entries.toList().takeLast(Turne.DIZIN_ADET).map { it.key to it.value })
            kuyrugaKoy(gonderici.sayfa(alici, dizin), ONCELIK_SAYFA, null)
            n++
        }
        if (n > 0) kaydet()
        n
    }

    /** Tazeleme isteği karşılandı (bütün görünümler ve dizin kuyruğa kondu). */
    fun tazelemeYapildi(bagId: String): Unit = islem {
        hal.baglar[bagId]?.takeIf { it.tazele }?.let {
            it.tazele = false
            kaydet()
        }
        Unit
    }

    // ------------------------------------------------------------------------------------------------
    // Eşitleme
    // ------------------------------------------------------------------------------------------------

    /** Tek bir `/vestiyer` bağlantısı; aynı anda yalnız biri çalışır. Ağ beklerken depo kilidi tutulmaz. */
    fun esitle(): EsitlemeSonucu = synchronized(oturumKilidi) {
        val es = pc.eslesme()
        val sonuc = if (es == null || !Vestiyer.opakIdMi(es.deviceId) || !TurneP256.spkiGecerliMi(es.pcSpki())) {
            EsitlemeSonucu.EslesmeYok
        } else {
            try {
                islem { bakim(saat()) }
                VestiyerOturumu(this, kimlik, es, pc, soketAcici, rastgele).calistir()
            } catch (_: IOException) {
                EsitlemeSonucu.YerelHata
            }
        }
        ardisikHata = if (sonuc is EsitlemeSonucu.Tamam) 0 else ardisikHata + 1
        sonSonuc = sonuc
        sonuc
    }

    /**
     * Bir sonraki [esitle] için önerilen bekleme (ms) (§11): hata sonrası 1, 2, 4 ... en çok 60 s, ±%20; servis eski ya
     * da `protokol_uyumsuz` ise 30 dk; kimlik ya da kart reddedildiyse ve kalıcı anahtar kaybında [Long.MAX_VALUE]
     * (kullanıcıya gösterilir, kendiliğinden denenmez). Başarıdan sonra kuyrukta bekleyen varsa en yakın vadesi.
     */
    fun sonrakiDenemeMs(): Long {
        val s = sonSonuc
        return when {
            s is EsitlemeSonucu.ServisHatasi && s.kod in setOf("imza_gecersiz", "kart_gecersiz") -> Long.MAX_VALUE
            s is EsitlemeSonucu.AnahtarArizasi && s.kalici -> Long.MAX_VALUE
            s is EsitlemeSonucu.EslesmeYok -> Long.MAX_VALUE
            s is EsitlemeSonucu.ServisEski || (s is EsitlemeSonucu.ServisHatasi && s.kod == "protokol_uyumsuz") -> 30L * 60_000
            s is EsitlemeSonucu.ServisHatasi && s.kod in setOf("ip_uyusmuyor", "cihaz_bilinmiyor") -> 30L * 60_000
            s is EsitlemeSonucu.Tamam || s == null -> synchronized(kilit) { kuyrukVadesi(saat()) }
            else -> {
                val taban = minOf(60_000L, 1000L shl minOf(ardisikHata - 1, 6).coerceAtLeast(0))
                (taban * (0.8 + 0.4 * rastgele.nextDouble())).toLong()
            }
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Oturumun kullandığı iç işlemler (hepsi kilit altında)
    // ------------------------------------------------------------------------------------------------

    internal fun imlec(): Pair<String?, Long> = synchronized(kilit) { hal.kutuId to hal.imlec }

    internal fun imleciYaz(k: BagKimligi, kutuId: String, imlec: Long): Unit = islem {
        if (k !== kimlik) return@islem
        if (hal.kutuId != kutuId || hal.imlec != imlec) {
            hal.kutuId = kutuId
            hal.imlec = imlec
            kaydet()
        }
    }

    /** Vadesi gelmiş gidenler, sırayla (öncelik, konma sırası). */
    internal fun gidecekler(sadeceOnde: Boolean): List<KuyrukOgesi> = synchronized(kilit) {
        val simdi = saat()
        hal.kuyruk.filter { o ->
            (!sadeceOnde || o.oncelik == ONCELIK_ONDE) && vadeGeldi(hal.bekleme[o.alici], simdi, GUN_MS) &&
                (o.tur == KuyrukOgesi.Tur.GERI_AL || vadeGeldi(hal.koyBekleMs, simdi, DAKIKA_MS))
        }.sortedWith(compareBy({ it.oncelik }, { it.no }))
    }

    internal fun halaKuyrukta(o: KuyrukOgesi): Boolean = synchronized(kilit) { hal.kuyruk.any { it === o } }

    internal fun zarfMetni(o: KuyrukOgesi): String? = depo.zarfOku(o.zarfId!!)

    /** Cihaz başına kayan dakikada 60 `koy` (§10): istemci kendini sınırlar, `cok_sik`'e düşmez. */
    internal fun koyHakki(): Boolean = synchronized(kilit) {
        val simdi = System.nanoTime() / 1_000_000
        while (koyZamanlari.isNotEmpty() && simdi - koyZamanlari.first >= DAKIKA_MS) koyZamanlari.removeFirst()
        if (koyZamanlari.size >= Vestiyer.KOY_DAKIKA) return false
        koyZamanlari.addLast(simdi)
        true
    }

    internal fun koySonucu(o: KuyrukOgesi, s: VestiyerAsagi.Sonuc): Unit = islem {
        if (!hal.kuyruk.any { it === o }) return@islem
        val simdi = saat()
        when (s.code) {
            null -> {
                kuyruktanCikar(o)
                hal.baglar[o.alici]?.sonTeslimMs = simdi
                olaylar += TurneOlayi.Degisti
            }
            "alici_bilinmiyor" -> {
                // Saat geri gittiyse 7 gün yeniden başlar (eskiden hemen düşerdi: ör. kaldırılan bağın `ayrilma`'sı).
                val ilk = o.bilinmiyorMs?.takeIf { it <= simdi } ?: simdi.also { o.bilinmiyorMs = it }
                if (simdi - ilk >= 7 * GUN_MS) {
                    kuyruktanCikar(o)
                    say("dusen_alici_bilinmiyor")
                } else {
                    hal.bekleme[o.alici] = simdi + GUN_MS
                }
            }
            "kota_asildi" -> hal.bekleme[o.alici] = simdi + SAAT_MS
            "cok_sik" -> hal.koyBekleMs = simdi + DAKIKA_MS
            else -> {
                kuyruktanCikar(o)
                say("dusen_${s.code}")
            }
        }
        kaydet()
    }

    internal fun geriAlSonucu(o: KuyrukOgesi): Unit = islem {
        if (hal.kuyruk.remove(o)) kaydet()
    }

    internal fun guveniliyor(gonderen: String?): Boolean = synchronized(kilit) { gonderen != null && gonderen in hal.baglar }

    /**
     * §13 önerisi: tanınmayan gönderenin zarfı canlı tanışma varken kayan dakikada en çok 20 kez açılır; fazlası
     * açılmadan `gonderen_tanimsiz` sayılır (teslim alınmış sayılır).
     */
    internal fun tanimsizAcilabilir(): Boolean = synchronized(kilit) {
        val simdi = System.nanoTime() / 1_000_000
        while (tanimsizZamanlari.isNotEmpty() && simdi - tanimsizZamanlari.first >= DAKIKA_MS) tanimsizZamanlari.removeFirst()
        if (tanimsizZamanlari.size >= TANIMSIZ_DAKIKA) return false
        tanimsizZamanlari.addLast(simdi)
        true
    }

    internal fun acmaBaglami(k: BagKimligi): AcmaBaglami = synchronized(kilit) {
        val simdi = saat()
        val islenmis = hal.islenmis.mapValues { HashSet(it.value.keys) }
        k.acmaBaglami(
            hal.baglar.mapValues { it.value.kart },
            hal.tanismalar.map { it.bekleyen() },
            { g, z -> islenmis[g]?.contains(z) == true },
            simdi,
        )
    }

    internal fun say(kod: String): Unit = synchronized(kilit) { sayaclarM[kod] = (sayaclarM[kod] ?: 0) + 1 }

    /**
     * §6.7'den geçmiş zarfın işlenmesi (§5, §8): durum, işlenmiş `zarf_id` ve imleç (bu zarfın `sira`'sı) tek indeks
     * yazmasıyla. `tanisma` → `tid` tüketilir, katılan onaysız bağ olur, güvenlik kodu girdileri saklanır,
     * `tanisma_tamam` kuyruğa girer (zarf dosyası indeksten önce yazılır).
     */
    internal fun gelenIsle(k: BagKimligi, a: AcmaSonucu.Acildi, kutuId: String, sira: Long): Unit = islem {
        if (k !== kimlik) return@islem
        val simdi = saat()
        val tk = a.tanisma
        if (tk != null) {
            // Açma bağlamı kilit dışında alındı: o arada QR iptal edilmiş ya da süresi dolmuş olabilir (§5).
            val canli = hal.tanismalar.any { it.tid == tk.bekleyen.tid && it.bekleyen().canliMi(simdi) }
            hal.tanismalar.filter { it.tid == tk.bekleyen.tid }.forEach {
                hal.tanismalar.remove(it)
                it.sil()
            }
            tk.bekleyen.sil()
            val katilan = if (canli) Tanisma.kabulEt(a, k.bagId, simdi, rastgele) else null
            if (katilan == null) {
                say(AcmaHatasi.TANISMA_GECERSIZ.kod)
            } else {
                hal.baglar[katilan.kart.bagId]?.let { kaldirIc(it, ayrilmaYolla = false, geriAl = false) }
                kuyruktanAliciyiCikar(katilan.kart.bagId)
                val b = BagKaydi(
                    katilan.kart, BagDurumu.ONAY_BEKLIYOR, katilan.girdiler, simdi,
                    bekleyenMuhur(k, katilan.kart, katilan.tid, katilan.n, simdi), null,
                    taban = a.icerik.sira, semalarSira = a.icerik.sira, semalar = tk.semalar,
                )
                hal.baglar[katilan.kart.bagId] = b
                kuyrugaKoy(gonderici.tanismaTamam(katilan), ONCELIK_ONDE, null)
                olaylar += TurneOlayi.TanismaGeldi(katilan.kart.bagId)
            }
        } else {
            val b = hal.baglar[a.gonderen]
            val ic = a.icerik
            if (b == null) {
                say(AdimSonucu.GONDEREN_TANIMSIZ.kod)
            } else if (ic.sira > b.taban) {
                when (ic) {
                    is Icerik.Ayrilma -> {
                        kaldirIc(b, ayrilmaYolla = false)
                        olaylar += TurneOlayi.BagKalkti(b.kart.bagId, true)
                    }
                    is Icerik.Yetenek -> if (ic.sira > b.semalarSira) {
                        b.semalarSira = ic.sira
                        b.semalar = ic.semalar
                    }
                    is Icerik.TazeleIste -> if (b.durum == BagDurumu.ONAYLI && !b.tazele) {
                        b.tazele = true
                        olaylar += TurneOlayi.TazelemeIstendi(b.kart.bagId)
                    }
                    else -> Unit
                }
            }
        }
        // Yalnız hâlâ bağlı gönderen için (kaldırılan bağın kimliği işlenmiş kayıtta yeniden doğmaz); gönderen başına
        // sınırlı, en eskisi düşer.
        if (a.gonderen in hal.baglar) {
            val m = hal.islenmis.getOrPut(a.gonderen) { linkedMapOf() }
            m[a.zarfId] = a.olusmaMs
            while (m.size > azamiIslenmis) m.remove(m.entries.minBy { it.value }.key)
        }
        hal.kutuId = kutuId
        hal.imlec = sira
        kaydet()
        kanca("gelen-yazildi")
    }

    // ------------------------------------------------------------------------------------------------
    // İç yardımcılar
    // ------------------------------------------------------------------------------------------------

    private inline fun <T> islem(blok: () -> T): T {
        val (sonuc, giden) = synchronized(kilit) {
            depo.denetle()
            val s = try {
                blok()
            } catch (e: Throwable) {
                // Yarım işlem (disk dolu, G/Ç): bellekteki hâl diskteki son hâle döner; yoksa sonraki başarılı yazma
                // yarımı kalıcı yapardı (ör. `ayrilma`'sı kuyruğa giremeden silinmiş bağ).
                silinecek.clear()
                olaylar.clear()
                depo.sonYazilan()?.let { hal = it }
                throw e
            }
            s to ArrayList(olaylar).also { olaylar.clear() }
        }
        if (giden.isNotEmpty()) {
            for (d in dinleyiciler) {
                for (o in giden) d(o)
                d(TurneOlayi.Degisti)
            }
        }
        return sonuc
    }

    /** İndeks, sonra kuyruktan çıkan zarf dosyaları: arada ölen süreç dosyası olan bir öğeyi düşürmez (yetim silinir). */
    private fun kaydet() {
        depo.yaz(hal)
        silinecek.forEach(depo::zarfSil)
        silinecek.clear()
        olaylar += TurneOlayi.Degisti
    }

    /**
     * Açılışta diskten gelen bağları denetler (dosya düz metindir; uygulamanın başka bir yeri, geri yükleme ya da
     * hata onu bozmuş olabilir): onay bekleyen yerel mührünü, onaylı mührü doğrulanan onay kaydını taşımalı. Tutmayan
     * bağ kaldırılır (`ayrilma` gider); onaylı bağın gösterilen güvenlik kodu kayıttaki (mühürlü) girdilerden gelir.
     * Gönderme kapısı bundan bağımsızdır ([OnayliAlici.yukle] her sayfada); bu ekranın yalan söylememesi içindir.
     */
    private fun kayitlariDogrula() {
        var degisti = false
        for (b in hal.baglar.values.toList()) {
            val gecerli = when (b.durum) {
                BagDurumu.ONAY_BEKLIYOR -> b.onay == null && onaysizKatilan(b) != null
                BagDurumu.ONAYLI -> b.bekleyenMuhur == null && OnayliAlici.yukle(kimlik, b.kart, b.onay)?.girdiler?.let { g ->
                    if (b.girdiler.rol != g.rol || b.girdiler.tid != g.tid || b.girdiler.n != g.n) {
                        b.girdiler = g
                        degisti = true
                    }
                } != null
            }
            if (!gecerli) {
                kaldirIc(b, ayrilmaYolla = true)
                say("depo_bag_gecersiz")
                degisti = true
            }
        }
        if (degisti) kaydet()
    }

    private fun onaylilar(hedef: String?): List<BagKaydi> =
        hal.baglar.values.filter { it.durum == BagDurumu.ONAYLI && (hedef == null || it.kart.bagId == hedef) }

    private fun kuyrukDolu(alici: String): Boolean {
        val l = hal.kuyruk.filter { it.alici == alici }
        return l.size >= AZAMI_KUYRUK_ADET || l.sumOf { it.boy.toLong() } >= AZAMI_KUYRUK_BAYT
    }

    /** Zarf dosyası önce (fsync), indeks çağıranın [kaydet]'inde. Aynı (alıcı, yuva)'daki bekleyen eskisi çıkar. */
    private fun kuyrugaKoy(z: GidenZarf, oncelik: Int, ayrilmaKarti: JNesne?) {
        kanca("muhurlendi")
        depo.zarfYaz(z.zarfId, z.metin)
        hal.kuyruk.filter { it.tur == KuyrukOgesi.Tur.KOY && it.alici == z.alici && it.yuva == z.yuva }.forEach(::kuyruktanCikar)
        hal.kuyruk += KuyrukOgesi(
            hal.sonrakiNo++, KuyrukOgesi.Tur.KOY, z.alici, oncelik, saat(), z.zarfId, z.yuva, z.tur, z.sira, z.olusmaMs,
            Kodlama.utf8(z.metin).size, ayrilmaKarti = ayrilmaKarti,
        )
    }

    private fun kuyruktanCikar(o: KuyrukOgesi) {
        hal.kuyruk.remove(o)
        o.zarfId?.let(silinecek::add)
    }

    private fun kuyruktanAliciyiCikar(alici: String) {
        hal.kuyruk.filter { it.alici == alici }.forEach(::kuyruktanCikar)
        hal.bekleme.remove(alici)
    }

    private fun kaldirIc(b: BagKaydi, ayrilmaYolla: Boolean, geriAl: Boolean = true) {
        val id = b.kart.bagId
        hal.baglar.remove(id)
        hal.islenmis.remove(id)
        kuyruktanAliciyiCikar(id)
        if (geriAl) hal.kuyruk += KuyrukOgesi(hal.sonrakiNo++, KuyrukOgesi.Tur.GERI_AL, id, ONCELIK_ONDE, saat())
        if (ayrilmaYolla) kuyrugaKoy(gonderici.ayrilma(b.kart), ONCELIK_ONDE, b.kart.json())
    }

    private fun bekleyenMuhur(k: BagKimligi, kart: Kart, tid: String, n: String, kabulMs: Long): ByteArray =
        Kodlama.hmac(
            k.yuvaTuzu,
            Kodlama.utf8(Kodlama.satirlar("eren-turne-bekleyen-yerel-v1", k.bagId, kart.bagId, OnayKaydi.kartOzeti(kart), tid, n, kabulMs.toString())),
        )

    /** Bekleyen onayı geri yükler (modül içi; kurucu `internal`): mühür tutmazsa `null`. */
    private fun onaysizKatilan(b: BagKaydi): OnaysizKatilan? {
        val m = b.bekleyenMuhur ?: return null
        val g = b.girdiler
        if (g.rol != GuvenlikKoduGirdileri.Rol.TANITAN) return null
        if (!Kodlama.esit(m, bekleyenMuhur(kimlik, b.kart, g.tid, g.n, b.kabulMs))) return null
        return OnaysizKatilan(b.kart, g.tid, g.n, GuvenlikKodu.hesapla(kimlik.bagId, b.kart.bagId, g.tid, g.n), b.kabulMs, kimlik.bagId)
    }

    private fun budaTanismalar(simdi: Long) {
        hal.tanismalar.filter { !it.bekleyen().canliMi(simdi) }.forEach {
            hal.tanismalar.remove(it)
            it.sil()
        }
    }

    /**
     * Bekleyen onayların süresi (15 dk → `ayrilma`), süresi dolan tanışmalar, 30 güne yaklaşan gidenler (alıcı onları
     * `zaman_disi` ile atardı: `ayrilma` yeniden kapatılır, ötekiler düşer), eski işlenmiş kayıtları ve bekleme süreleri.
     */
    private fun bakim(simdi: Long) {
        val once = hal.tanismalar.size + hal.baglar.size + hal.kuyruk.size + hal.bekleme.size + hal.islenmis.values.sumOf { it.size }
        budaTanismalar(simdi)
        for (b in hal.baglar.values.toList()) {
            // Saat kabulden 15 dk'dan çok geri gittiyse de: onay penceresi bilinemez, bağ onaylanamazken asılı kalırdı.
            val disinda = simdi > b.kabulMs + Turne.ONAY_BEKLEME_MS || simdi < b.kabulMs - Turne.ONAY_BEKLEME_MS
            if (b.durum == BagDurumu.ONAY_BEKLIYOR && disinda) {
                kaldirIc(b, ayrilmaYolla = true)
                olaylar += TurneOlayi.BagKalkti(b.kart.bagId, false)
            }
        }
        var degisti = false
        for (o in hal.kuyruk.toList()) {
            val olusma = o.olusmaMs ?: continue
            if (simdi - olusma < Turne.GERI_MS - GUN_MS) continue
            kuyruktanCikar(o)
            degisti = true
            val kart = o.ayrilmaKarti?.let { Kart.coz(it) }
            if (kart != null && kart.bagId !in hal.baglar) kuyrugaKoy(gonderici.ayrilma(kart), ONCELIK_ONDE, o.ayrilmaKarti)
        }
        for (z in hal.islenmis.values) z.values.removeAll { it < simdi - Turne.GERI_MS - GUN_MS }
        hal.islenmis.values.removeAll { it.isEmpty() }
        hal.bekleme.values.removeAll { vadeGeldi(it, simdi, GUN_MS) }
        val sonra = hal.tanismalar.size + hal.baglar.size + hal.kuyruk.size + hal.bekleme.size + hal.islenmis.values.sumOf { it.size }
        if (degisti || once != sonra) kaydet()
    }

    private fun kuyrukVadesi(simdi: Long): Long {
        if (hal.kuyruk.isEmpty()) return Long.MAX_VALUE
        return hal.kuyruk.minOf { o ->
            maxOf(hal.bekleme[o.alici] ?: 0L, if (o.tur == KuyrukOgesi.Tur.KOY) hal.koyBekleMs else 0L).let { (it - simdi).coerceIn(0L, GUN_MS) }
        }
    }

    override fun toString() = "TurneBaglari(${kimlik.bagId})"

    companion object {
        internal const val ONCELIK_ONDE = 0
        internal const val ONCELIK_SAYFA = 1
        internal const val DAKIKA_MS = 60_000L
        internal const val SAAT_MS = 60 * DAKIKA_MS
        internal const val GUN_MS = 24 * SAAT_MS
        internal const val AZAMI_TANISMA = 8
        internal const val TANIMSIZ_DAKIKA = 20

        /**
         * Gönderen başına işlenmiş `zarf_id` sınırı. Tekrarlara karşı asıl koruma `sira`'dır (§6.7 son paragraf); bu
         * kayıt ikinci savunmadır. Dürüst bir tabletin telefona 31 günde yolladığı (`tazele_iste` saatte en çok bir,
         * `yetenek`) bunun altında kalır; sınırsız kayıt ele geçmiş bir tabletin indeksi şişirmesine (zarf başına tam
         * yazma, [BagDeposu.AZAMI_INDEKS]'te bütün deponun silinmesi) yol açardı.
         */
        internal const val AZAMI_ISLENMIS = 2048

        /** Alıcı başına yerel kuyruk sınırı: vestiyerin gönderen alt kotasıyla (1 000 zarf, 16 MiB) aynı. */
        const val AZAMI_KUYRUK_ADET = 1000
        const val AZAMI_KUYRUK_BAYT = 16L * 1024 * 1024

        /** Vadesi gelmiş mi; saat geri gittiyse bekleme `azami`'den uzun sürmez. */
        internal fun vadeGeldi(vade: Long?, simdi: Long, azami: Long): Boolean =
            vade == null || vade <= simdi || vade - simdi > azami

        /**
         * Cihazdaki tek giriş: kimlik `noBackupFilesDir/turne/kimlik.json` (Keystore), depo aynı dizinde. Arka planda
         * hiçbir şey başlatmaz.
         */
        fun ac(context: Context, pc: VestiyerPcBaglantisi, etiket: String?): TurneBaglari {
            val u = context.applicationContext ?: context
            return TurneBaglari(
                KeystoreKasasi.depo(u), File(u.noBackupFilesDir, "turne"), pc, OkHttpVestiyerSoketAcici(), SecureRandom(),
                System::currentTimeMillis, etiket,
            )
        }
    }
}
