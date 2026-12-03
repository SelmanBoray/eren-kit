package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/*
 * PC kaynağının motor yarısı (KULIS-KAYNAKLAR.md §4.3, §5.3, §6, §7.5; dilim K5). Saf; Android'e bağlı değil.
 *
 * ## Ekranın (K5b) PC yüzü
 *
 * Hepsi `GozlemMotoru.kulis()` ve `gun(tarih)`'ın döndürdüğü değerlerdedir. Motor yalnız telefondaki `PC` defterini
 * okur, ağı hiç beklemez (çekme `PcKanali`'nın işidir; yeni veri gelince `PcKanali.dinleyiciEkle` ile yeniden
 * `kulis()` çağrılır, yalnız etkilenen günler yeniden hesaplanır). PC çalışmıyorsa (anahtar kapalı, eşleşme yok ya da
 * defter boş) aşağıdakilerin hepsi boş ya da `null`'dır ve bütün sonuçlar PC'siz Kulis'le aynıdır.
 *
 * - **PC izi (halka, 72–86 dp):** [GunHalkasi.pcDilimleri] (dilim; renk [CihazDilimi.tur]'ün `KULIS.md` §3.3 grubu),
 *   [GunHalkasi.pcHalleri] (`IZLENDI` olup dilim olmayan yer: `oluk`; kilitli, uyku, kapalı hâlleri), bilinmeyen
 *   aralık: `halka.gozlenmeyenler(Kaynak.PC)` (oluk yok, kâğıt). Bilinen her yer: `halka.kapsamlar[Kaynak.PC]`.
 * - **PC koçanı:** [GunOzeti.pc] → [PcGunOzeti.dk] ("PC başında"). `null`: PC çalışmıyor ya da günün hiçbir anı
 *   PC'den bilinmiyor ("—"). Fark satırının proje ve commit kısmı K6'dadır.
 * - **Kadro:** [PcGunOzeti.enCok] (cihaz etiketi "PC"; [UygulamaSuresi.paket] PC'deki süreç adı, simge yok), özetin
 *   ikinci cümlesi için [PcGunOzeti.ilk] ve [PcGunOzeti.son] ("PC'de ilk 10:02, son 19:40."). Tür dökümü
 *   [PcGunOzeti.turSureleri].
 * - **Repertuvar:** [GunHalkasi.pcMedya] (cihaz [Cihaz.PC]; adlar 90 gün sonra defterden düşer, o zaman dilim
 *   burada yoktur ama süresi [PcGunOzeti.dk]'da kalır).
 * - **Okuma satırı:** [AnCevabi.pc] (`motor.neYapiyordu(an)` ya da `halka.neYapiyordu(ms)`); tek satırın metni
 *   [PcAni.okumaSatiri] ("PC'de Editör; telefonda Sohbet."). PC'ye dair söylenecek bir şey yoksa `null`; telefon
 *   okuması ([AnCevabi.baslik], [AnCevabi.ayrinti]) PC'den hiç etkilenmez.
 * - **Hikâye:** [GunGorunumu.anlati] PC cümlelerini kendisi içerir (§7.5); ayrı çağrı yoktur.
 * - **Hafta:** [HaftaSayilari.pcDk].
 * - **Kaynak satırı:** motorun [GozlemMotoru.kaynaklar] listesinde PC **yoktur** (o liste bugünkü gibi kalır). Satırın
 *   durumu `PcKanali.durum(ctx)` ([PcKanalDurumu]: eşleşme, ulaşılamıyor, durmuş, saat uyuşmuyor, son veri; ana iş
 *   parçacığında çağırma). Anahtar `PcKanali.ayarIste` ya da `motor.kaynagiAc(Kaynak.PC, …)`; silme `PcKanali.sil`
 *   ya da `motor.kaynagiSil(Kaynak.PC)` (ikisi de aynı kuyruğa gider). PC'nin hesaba girip girmediği:
 *   [GozlemMotoru.pcCalisiyor].
 *
 * ## Kurallar
 *
 * - **Saat.** PC kayıtları defterde PC saatiyle durur; motor onları [PcSaati] ile telefon saatine çevirir: son ölçülen
 *   farkın 30 saniyeden küçüğü yok sayılır, büyüğü dakikaya yuvarlanır (önbellek her ölçümde düşmesin). Fark 5
 *   dakikayı aşıyorsa [PcSaati.uyusmuyor]: PC'nin kendi izi yine çizilir, ama iki cihazı karşılaştıran her hesap (uyku
 *   düzeltmesi, [PcGunOzeti.telefonKenardaDk], [PcGunOzeti.ikisiBirdenDk], okuma satırının telefon kısmı, hikâyenin
 *   "telefon kenardaydı; o sırada PC'de" cümlesi) yapılmaz. Kanal yalnız son farkı sakladığı için bu, o an bütün
 *   günler için geçerlidir.
 * - **Bilinmeyen bilinmiyordur.** PC'nin bilindiği yer `pc_hal` aralıkları ile dilimlerin birleşimidir (dilim
 *   yoklayıcının çalıştığını kanıtlar). Dışında "PC kapalıydı" denmez; okuma "PC bu aralıkta görünmüyor" der.
 * - **Çift sayım (§6.4).** PC süresi telefonun ekran süresine eklenmez ([GunOzeti.ekranDk] telefonundur); cihazlar
 *   arası tek "toplam ekran" yoktur. PC'de üst üste binen dilimler (bozuk günlük) bir kez sayılır. PC'deki video ve
 *   müzik telefonun dinleme çizgisine ([GunHalkasi.medya], [GunOzeti.medyaDk]) girmez; ayrı listededir.
 * - **Uyku (§6.5).** Telefonun gece kapalı kaldığı blokla kesişen PC kullanımı uyku sayılmaz ([PcHesabi.uykuDuzelt]).
 *   Video ve müzik dilimleri kullanım kanıtı sayılmaz (boşta kesmesi olmadığından PC'de açık kalan bir film ya da
 *   müzik bütün geceyi kaplayabilir). "İlk el alma" ve "son kullanım" telefonundur, düzeltilmemiş bloktan gelir.
 * - **Pencere.** Bir gün için PC defteri günün [GunHesabi.ONCE_MS] ve [PcHesabi.HAL_PAYI_MS] öncesinden
 *   [GunHesabi.SONRA_MS] sonrasına dek okunur (defter kaydı başlangıç anıyla tutar). Bundan uzun bir `pc_hal`
 *   aralığının ötesi o günlerde bilinmiyor görünür.
 */

/**
 * PC saatinin telefona göre etkin farkı (`PC − telefon`). [farkMs] düzeltmede kullanılandır: ham farkın 30 saniyenin
 * altı 0, üstü dakikaya yuvarlanmış. [uyusmuyor]: ham fark 5 dakikadan büyük.
 */
data class PcSaati(val farkMs: Long, val uyusmuyor: Boolean) {
    fun telefona(pcMs: Long): Long = pcMs - farkMs

    fun pcye(telefonMs: Long): Long = telefonMs + farkMs

    companion object {
        const val YOK_SAY_MS = 30_000L
        const val UYUSMUYOR_MS = 5 * 60_000L
        val ESIT = PcSaati(0, false)

        /** Kanalın sakladığı ham farktan ([PcKanalKaydi.saatFarkiMs]); hiç ölçülmediyse fark yok sayılır. */
        fun hamdan(hamMs: Long?): PcSaati {
            if (hamMs == null) return ESIT
            val etkin = if (abs(hamMs) < YOK_SAY_MS) 0L else Math.round(hamMs / 60_000.0) * 60_000L
            return PcSaati(etkin, abs(hamMs) > UYUSMUYOR_MS)
        }
    }
}

/**
 * Bir günün PC girdisi: defterden okunan kayıtlar, **PC saatinde ve ham**. [ilkMs]: telefondaki en eski PC kaydı (PC
 * saati); gözlemin başı. Commit kayıtları K6'da girer.
 */
data class PcVerisi(
    val dilimler: List<PcDilimi>,
    val haller: List<PcHali>,
    val saat: PcSaati = PcSaati.ESIT,
    val ilkMs: Long? = null,
)

/**
 * PC (ileride konsol) dilimi, telefon saatinde ve güne kırpılmış. [kimlik] PC'de süreç adı (`uyg`), [ad] görünen ad.
 * Telefonun [EkranDilimi]'si ayrı kalır.
 */
data class CihazDilimi(
    val cihaz: Cihaz,
    val basMs: Long,
    val bitMs: Long,
    val kimlik: String,
    val ad: String,
    val tur: UygulamaTuru,
    val site: String? = null,
    val proje: String? = null,
) {
    val sureMs: Long get() = bitMs - basMs
}

/** PC'nin kanıtlanmış hâli `[basMs, bitMs)`, telefon saatinde ve güne kırpılmış. */
data class CihazHali(val basMs: Long, val bitMs: Long, val hal: PcHalTuru)

/**
 * Günün PC sayıları. Dakikalar günün PC'den bilinen kısmındandır (kapsam [GunOzeti.kapsam]`[Kaynak.PC]`): kısmi
 * kapsamda alt sınırdır, telefondaki gibi.
 * @property dk öndeki uygulamaların toplamı (üst üste binen bir kez).
 * @property calismaDk üretkenlik türündeki dilimler.
 * @property enUzunBlok aralarında en çok [PcHesabi.BLOK_ARASI_MS] olan dilimlerin en uzun birleşimi.
 * @property telefonKenardaDk PC kullanılırken telefonun ekranı kapalıydı ve telefon gözleniyordu; ekran kaynağı
 *   çalışmıyorsa ya da saatler uyuşmuyorsa `null`.
 * @property ikisiBirdenDk PC kullanılırken telefonun ekranı da açıktı; koşulu [telefonKenardaDk] ile aynı.
 */
data class PcGunOzeti(
    val dk: Int,
    val calismaDk: Int,
    val turSureleri: List<TurSuresi>,
    val enCok: List<UygulamaSuresi>,
    val ilk: ZonedDateTime?,
    val son: ZonedDateTime?,
    val enUzunBlok: Aralik?,
    val telefonKenardaDk: Int?,
    val ikisiBirdenDk: Int?,
    val saatUyusmuyor: Boolean,
)

/**
 * Bir anda PC ([AnCevabi.pc]). [dilim] o an öndeki uygulama; [hal] o anı kapsayan `pc_hal`; ikisi de `null`'sa PC o
 * an bilinmiyor (gözlemin başından sonra, kapsam dışında).
 */
data class PcAni(val dilim: CihazDilimi?, val hal: PcHalTuru?, val saatUyusmuyor: Boolean) {
    val bilinmiyor: Boolean get() = dilim == null && hal == null

    /**
     * Cümle parçası, ekranda olduğu gibi gösterilir: "Bilgisayarda Editör", "Bilgisayar kilitliydi", "Bilgisayar bu
     * aralıkta görünmüyor". Kullanıcı metni kuralı (D6, `KullaniciMetniTest`): makine "bilgisayar"dır, "PC" yazılmaz.
     */
    val metin: String
        get() = when {
            dilim != null -> "Bilgisayarda ${dilim.ad}"
            hal == PcHalTuru.IZLENDI -> "Bilgisayar açıktı, kullanılmıyordu"
            hal == PcHalTuru.KILITLI -> "Bilgisayar kilitliydi"
            hal == PcHalTuru.UYKU -> "Bilgisayar uykudaydı"
            hal == PcHalTuru.KAPALI -> "Bilgisayar kapalıydı"
            else -> "Bilgisayar bu aralıkta görünmüyor"
        }

    /**
     * Halka okumasının tek satırı (§7.5, en çok iki cihaz): telefonda da bir uygulama öndeyse "Bilgisayarda
     * {uygulama}; telefonda {uygulama}.", yoksa "{[metin]}.". Saatler uyuşmuyorsa iki cihaz yan yana yazılmaz.
     */
    fun okumaSatiri(telefon: AnCevabi): String =
        okumaSatiri(telefon.uygulama?.ad?.takeIf { telefon.tur == AnTuru.TELEFON })

    /** [okumaSatiri]'nın telefonda öndeki uygulamanın adıyla biçimi (halka kendi okumasını kurar; `null`: telefon boşta). */
    fun okumaSatiri(telefonUygulamasi: String?): String {
        val tel = telefonUygulamasi?.takeIf { dilim != null && !saatUyusmuyor }
        return if (tel != null) "$metin; telefonda $tel." else "$metin."
    }
}

/** PC kaynağı açık mı ve hesaba girer mi (kanalın tablosundan ve defterden; dosya okur). */
internal object PcKaynagi {
    /** Kanalın etkin anahtarı: bekleyen istek, yoksa PC'nin son bildirdiği ([PcKanalDurumu.pcAcik] ile aynı kural). */
    fun acik(depo: GozlemDeposu): Boolean {
        val k = PcKanalKaydi.oku(depo)
        return (k.ayar?.acik ?: k.pcAcik) == true
    }

    /** Açık ve telefonda en az bir PC kaydı var. Boş defterli PC hesaba girmez: Kulis PC'siz hâliyle aynı kalır. */
    fun calisiyor(depo: GozlemDeposu): Boolean = acik(depo) && depo.ilkAn(Defter.PC) != null
}

object PcHesabi {
    private const val DK = 60_000L
    const val GUN_MS = 86_400_000L

    /** Günün öncesinden ek okuma payı: günü önceden kapsayan uzun `pc_hal` aralıkları için. */
    const val HAL_PAYI_MS = 2 * GUN_MS

    /** Bir PC bloğunu bölmeyen en uzun ara (§7.6 çalışma bloğuyla aynı). */
    const val BLOK_ARASI_MS = 5 * DK

    /** Uykuyu bölmeyen türler: boşta kesmesi olmayan, girdisiz sürebilen dilimler. */
    private val UYKUYU_BOZMAZ = setOf(UygulamaTuru.VIDEO, UygulamaTuru.MUZIK)

    /** Günün PC okuma penceresi (telefon saatinde). */
    fun pencere(gunBasi: Long, gunSonu: Long): Aralik = Aralik(gunBasi - GunHesabi.ONCE_MS - HAL_PAYI_MS, gunSonu + GunHesabi.SONRA_MS)

    /** Günün PC hesabı (telefon saatinde). */
    internal class Gun(
        val dilimler: List<CihazDilimi>,
        val haller: List<CihazHali>,
        /** Gözlenen kısımla ([GunHesabi] `gozlenen`) kesişen bilinen dönemler, eskiden yeniye. */
        val kapsamlar: List<Aralik>,
        val gozlemBasi: Long?,
        val medya: List<MedyaOturumu>,
        /** Pencerenin bütünündeki kullanım kanıtı (video ve müzik hariç), birleşik; uyku düzeltmesi için. */
        val uyaniklik: List<Aralik>,
        val saat: PcSaati,
    )

    internal fun gun(v: PcVerisi, gun: Aralik, gozlenen: Aralik): Gun {
        val s = v.saat
        // Telefon saatine çevir, sırala; üst üste binen dilimi öncekinin sonundan başlat (süre bir kez sayılır).
        val sirali = v.dilimler.map { it to Aralik(s.telefona(it.basMs), s.telefona(it.bitMs)) }
            .filter { it.second.sureMs > 0 }
            .sortedWith(compareBy({ it.second.basMs }, { it.second.bitMs }))
        val tum = ArrayList<Pair<PcDilimi, Aralik>>(sirali.size)
        var son = Long.MIN_VALUE
        for ((d, a) in sirali) {
            val b = maxOf(a.basMs, son)
            if (a.bitMs > b) {
                tum += d to Aralik(b, a.bitMs)
                son = a.bitMs
            }
        }
        val haller = v.haller.map { CihazHali(s.telefona(it.basMs), s.telefona(it.bitMs), it.hal) }
            .filter { it.bitMs > it.basMs }
            .sortedBy { it.basMs }
        val kanit = birlestir(haller.map { Aralik(it.basMs, it.bitMs) } + tum.map { it.second }, 0)
        val dilimler = tum.mapNotNull { (d, a) ->
            a.kesisim(gun)?.let { k -> CihazDilimi(Cihaz.PC, k.basMs, k.bitMs, d.uyg, d.ad, d.uygulamaTuru, d.site, d.proje) }
        }
        val gunHalleri = haller.mapNotNull { h -> Aralik(h.basMs, h.bitMs).kesisim(gun)?.let { k -> h.copy(basMs = k.basMs, bitMs = k.bitMs) } }
        val medya = tum.filter { it.first.adli }.mapNotNull { (d, a) ->
            a.kesisim(gun)?.let { k -> MedyaOturumu(k.basMs, k.bitMs, Cihaz.PC, d.uyg, d.site ?: d.ad, d.baslik, d.sanatci, d.uygulamaTuru) }
        }
        return Gun(
            dilimler = dilimler,
            haller = gunHalleri,
            kapsamlar = kanit.mapNotNull { it.kesisim(gozlenen) },
            gozlemBasi = v.ilkMs?.let(s::telefona),
            medya = medya,
            uyaniklik = birlestir(tum.filter { it.first.uygulamaTuru !in UYKUYU_BOZMAZ }.map { it.second }, 0),
            saat = s,
        )
    }

    /**
     * Günün PC özeti; gün PC'den hiç bilinmiyorsa `null`. [telefonAcik] telefonun ekran dilimleri, [telefonGozlendi]
     * ekranın gözlendiği dönemler (ekran kaynağı çalışmıyorsa ikisi de `null`).
     */
    internal fun ozet(p: Gun, dilim: ZoneId, telefonAcik: List<Aralik>?, telefonGozlendi: List<Aralik>?): PcGunOzeti? {
        if (p.kapsamlar.isEmpty()) return null
        val d = p.dilimler
        val turler = d.groupBy { it.tur }.map { (t, l) -> TurSuresi(t, dakika(l.sumOf { it.sureMs })) }
            .filter { it.dakika >= 1 }
            .sortedByDescending { it.dakika }
        val enCok = d.filter { it.tur.sayilir }.groupBy { it.kimlik }.map { (k, l) ->
            val enUzun = l.maxBy { it.sureMs }
            l.sumOf { it.sureMs } to UygulamaSuresi(k, enUzun.ad, enUzun.tur, dakika(l.sumOf { it.sureMs }))
        }.sortedByDescending { it.first }.map { it.second }.filter { it.dakika >= 1 }.take(GunHesabi.EN_COK_UYGULAMA)
        val araliklar = d.map { Aralik(it.basMs, it.bitMs) }
        val etkin = birlestir(araliklar, 0)
        var kenar: Int? = null
        var birlikte: Int? = null
        if (!p.saat.uyusmuyor && telefonAcik != null && telefonGozlendi != null) {
            val acikMs = kesisimMs(etkin, birlestir(telefonAcik, 0))
            val gozlenenMs = kesisimMs(etkin, birlestir(telefonGozlendi, 0))
            kenar = dakika((gozlenenMs - acikMs).coerceAtLeast(0))
            birlikte = dakika(acikMs)
        }
        fun yerel(ms: Long) = Instant.ofEpochMilli(ms).atZone(dilim)
        return PcGunOzeti(
            dk = dakika(d.sumOf { it.sureMs }),
            calismaDk = dakika(d.filter { it.tur == UygulamaTuru.URETKENLIK }.sumOf { it.sureMs }),
            turSureleri = turler,
            enCok = enCok,
            ilk = d.firstOrNull()?.let { yerel(it.basMs) },
            son = d.maxOfOrNull { it.bitMs }?.let { yerel(it) },
            enUzunBlok = birlestir(araliklar, BLOK_ARASI_MS).maxByOrNull { it.sureMs },
            telefonKenardaDk = kenar,
            ikisiBirdenDk = birlikte,
            saatUyusmuyor = p.saat.uyusmuyor,
        )
    }

    /**
     * Telefonun uyku bloğundan PC kullanımını çıkarır (§6.5): kalan parçalardan, aralarındaki kullanım
     * [GunHesabi.KISA_UYANIS_MS]'den kısa olanlar birleşir (kesinti sayılır); en uzun parça en az
     * [GunHesabi.UYKU_EN_AZ_MS] ise uykudur, değilse o gece uyku bulunmaz. Kesişme yoksa [u] aynen döner.
     */
    internal fun uykuDuzelt(u: UykuTahmini?, uyaniklik: List<Aralik>): UykuTahmini? {
        if (u == null || uyaniklik.isEmpty()) return u
        val a = Aralik(u.basMs, u.bitMs)
        val kesen = uyaniklik.mapNotNull { it.kesisim(a) }
        if (kesen.isEmpty()) return u
        val parcalar = ArrayList<Aralik>()
        var t = a.basMs
        for (k in kesen) {
            if (k.basMs > t) parcalar += Aralik(t, k.basMs)
            t = maxOf(t, k.bitMs)
        }
        if (t < a.bitMs) parcalar += Aralik(t, a.bitMs)
        var enIyi: Triple<Long, Long, Int>? = null
        var bas = 0L
        var bit = 0L
        var kesinti = 0
        fun kapat() {
            val e = enIyi
            if (bit > bas && (e == null || bit - bas > e.second - e.first)) enIyi = Triple(bas, bit, kesinti)
        }
        for ((i, p) in parcalar.withIndex()) {
            if (i > 0 && p.basMs - bit <= GunHesabi.KISA_UYANIS_MS) {
                bit = p.bitMs
                kesinti++
            } else {
                if (i > 0) kapat()
                bas = p.basMs
                bit = p.bitMs
                kesinti = 0
            }
        }
        if (parcalar.isNotEmpty()) kapat()
        val e = enIyi ?: return null
        if (e.second - e.first < GunHesabi.UYKU_EN_AZ_MS) return null
        return UykuTahmini(e.first, e.second, u.guven, u.kesintiSayisi + e.third, u.suruyor && e.second == u.bitMs)
    }

    /** Halkada bir an (okuma satırı); PC bu gün çalışmıyorsa ya da an PC gözleminin başından önceyse `null`. */
    internal fun an(h: GunHalkasi, ms: Long): PcAni? {
        val basi = h.gozlemBasi[Kaynak.PC] ?: return null
        if (ms < basi || ms > h.simdiMs) return null
        val dilim = h.pcDilimleri.firstOrNull { ms >= it.basMs && ms < it.bitMs }
        val hal = h.pcHalleri.firstOrNull { ms >= it.basMs && ms < it.bitMs }?.hal
        if (dilim == null && hal == null && h.gozlendi(Kaynak.PC, ms)) return PcAni(null, PcHalTuru.IZLENDI, h.pcSaatUyusmuyor)
        return PcAni(dilim, hal ?: dilim?.let { PcHalTuru.IZLENDI }, h.pcSaatUyusmuyor)
    }

    /** [dilimler]'in [a] içindeki süresinin en az yarısını tutan uygulamanın adı; yoksa `null`. */
    internal fun baskinAd(dilimler: List<CihazDilimi>, a: Aralik): String? {
        val sureler = LinkedHashMap<String, Long>()
        var toplam = 0L
        for (d in dilimler) {
            val k = Aralik(d.basMs, d.bitMs).kesisim(a)?.sureMs ?: continue
            sureler[d.ad] = (sureler[d.ad] ?: 0L) + k
            toplam += k
        }
        val en = sureler.maxByOrNull { it.value } ?: return null
        return en.key.takeIf { en.value * 2 >= toplam && toplam > 0 }
    }

    /** [dilimler]'in [a] ile kesişen toplam süresi. */
    internal fun sureIcinde(dilimler: List<CihazDilimi>, a: Aralik): Long = dilimler.sumOf { Aralik(it.basMs, it.bitMs).kesisim(a)?.sureMs ?: 0L }

    /** Sıralayıp birleştirir: aralarındaki boşluk [bosluk]'tan büyük olmayanlar tek aralık olur. */
    internal fun birlestir(l: List<Aralik>, bosluk: Long): List<Aralik> {
        if (l.isEmpty()) return emptyList()
        val s = l.filter { it.sureMs > 0 }.sortedBy { it.basMs }
        val sonuc = ArrayList<Aralik>()
        for (a in s) {
            val o = sonuc.lastOrNull()
            if (o != null && a.basMs - o.bitMs <= bosluk) sonuc[sonuc.size - 1] = Aralik(o.basMs, maxOf(o.bitMs, a.bitMs)) else sonuc += a
        }
        return sonuc
    }

    /** Birleşik iki listenin kesişim süresi. */
    private fun kesisimMs(a: List<Aralik>, b: List<Aralik>): Long {
        var i = 0
        var j = 0
        var t = 0L
        while (i < a.size && j < b.size) {
            val bas = maxOf(a[i].basMs, b[j].basMs)
            val bit = minOf(a[i].bitMs, b[j].bitMs)
            if (bit > bas) t += bit - bas
            if (a[i].bitMs < b[j].bitMs) i++ else j++
        }
        return t
    }

    private fun dakika(ms: Long): Int = ((ms + 30_000) / DK).toInt()
}
