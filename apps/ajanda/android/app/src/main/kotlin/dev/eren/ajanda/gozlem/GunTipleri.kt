package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Günün hesaplanmış görünümü: halka ([GunHalkasi]), sayılar ([GunOzeti]), plan ile gerçek ([PlanGercek]) ve anlatı
 * ([Anlati]). Hepsi değişmez değerdir; arayüz doğrudan çizer.
 *
 * Dürüstlük kuralı: bir sayı bilinmiyorsa (kaynak kapalı, izin yok, o dönem toplanmamış) alanı `null`'dır; sıfır
 * gerçekten sıfır demektir. [GunOzeti.kapsam] günün ne kadarının gözlendiğini söyler.
 */

/** `[basMs, bitMs)`. */
data class Aralik(val basMs: Long, val bitMs: Long) {
    val sureMs: Long get() = bitMs - basMs
    val sureDk: Int get() = (sureMs / 60_000).toInt()
    fun icerir(ms: Long): Boolean = ms >= basMs && ms < bitMs
    fun kesisim(o: Aralik): Aralik? {
        val b = maxOf(basMs, o.basMs)
        val s = minOf(bitMs, o.bitMs)
        return if (s > b) Aralik(b, s) else null
    }
}

/**
 * Ekranın açık olduğu bir dilim ve öndeki uygulama. [paket] `null`: kilit ekranı ya da uygulama açılmadan bakılan
 * ekran (bildirimlere göz atma).
 */
data class EkranDilimi(
    val basMs: Long,
    val bitMs: Long,
    val paket: String?,
    val uygulamaAdi: String?,
    val tur: UygulamaTuru?,
) {
    val sureMs: Long get() = bitMs - basMs
}

/**
 * Biten bir ajanda işi. [anMs] bitişin anı; `null`: bittiği bilinir ama anı bilinmez (motorun görmediği bir tekrar
 * örneği: yalnız kendi gününde, ansız sayılır). [kesin] yanlışsa an tahminidir (kaydın son değişimi ya da fark
 * edildiği an).
 */
data class BitenIs(
    val kimlik: String,
    val baslik: String,
    val tur: IsTuru,
    val anMs: Long?,
    val kesin: Boolean,
    /** Planlanan an (saatsiz işte günün başı); tarihsizde `null`. */
    val planMs: Long?,
    val saatli: Boolean,
    /**
     * Bitişi motor gördü (olay günlüğünde var). Yanlışsa bitiş kaydın şimdiki halinden kestirildi (motor izlemeye
     * başlamadan önce ya da görmeden bitmiş iş): gün sayısına girer, rekora girmez ([GunOzeti.gozlenenBiten]).
     */
    val gozlendi: Boolean = true,
)

/**
 * Saat dilimi başına adım (yaz saati gününde 23 ya da 25 dilim). Dağılım örnek aralığı içinde eşittir (yaklaşık);
 * [GunHesabi.ADIM_KABA_ARALIK_MS]'den uzun okuma aralıkları saatlere dağıtılmaz ([GunHalkasi.kabaAdimlar]).
 */
data class AdimDilimi(val basMs: Long, val bitMs: Long, val adim: Int)

enum class Guven { DUSUK, ORTA, YUKSEK }

/**
 * Tahmini uyku: gece ekranın uzun süre kapalı kaldığı blok (kısa göz atmalar [kesintiSayisi]'na girer).
 * [suruyor]: blok şu an sürüyor (telefon henüz eline alınmadı).
 */
data class UykuTahmini(val basMs: Long, val bitMs: Long, val guven: Guven, val kesintiSayisi: Int, val suruyor: Boolean = false) {
    val sureDk: Int get() = ((bitMs - basMs) / 60_000).toInt()
}

enum class OdakTuru {
    /** Telefon kenarda, hareket az: odak ya da dinlenme. */
    SESSIZ,

    /** Telefon kenarda ama adım çok: yürüyüş, yol. */
    HAREKETLI,
}

/** Telefona dokunulmayan uzun ara (uyku dışında, gündüz). */
data class OdakBlogu(val basMs: Long, val bitMs: Long, val tur: OdakTuru, val adim: Int?) {
    val sureDk: Int get() = ((bitMs - basMs) / 60_000).toInt()
}

/** Verinin geldiği cihaz (halkalar cihaza, renkler türe göredir; KULIS-KAYNAKLAR.md §6.1). */
enum class Cihaz { TELEFON, PC, KONSOL }

/**
 * Çalan bir medya oturumu ([MedyaHesabi]): bir uygulamada aynı içeriğin çaldığı aralık (kısa duraklamalar içinde).
 * Ekran süresine eklenmez; ekran kapalıyken de sürebilir ("dinleme").
 * @property kaynakAdi uygulamanın adı (bilinmiyorsa [UygulamaTurleri.BILINMEYEN_AD]).
 * @property baslik içeriğin adı; uygulama vermediyse ya da ad saklama kapalıyken toplandıysa `null`.
 * @property sanatci sanatçı ya da kanal; yoksa `null`.
 * @property tur uygulamanın türü (video, müzik, tarayıcı …).
 * @property icerikSureMs içeriğin toplam uzunluğu; bilinmiyorsa `null`.
 */
data class MedyaOturumu(
    val basMs: Long,
    val bitMs: Long,
    val cihaz: Cihaz,
    val paket: String,
    val kaynakAdi: String,
    val baslik: String?,
    val sanatci: String?,
    val tur: UygulamaTuru,
    val icerikSureMs: Long? = null,
) {
    val sureMs: Long get() = bitMs - basMs
}

data class UygulamaSuresi(val paket: String, val ad: String, val tur: UygulamaTuru, val dakika: Int)

data class TurSuresi(val tur: UygulamaTuru, val dakika: Int)

/** "O an ne yapıyordu" cevabının türü (öncelik sırasıyla). */
enum class AnTuru { GELECEK, IS_BITTI, UYKU, TELEFON, KILIT_EKRANI, HAREKET, ODAK, ARA, BILINMIYOR }

/**
 * Halkada bir anın cevabı. [baslik] kısa ("Telefondaydın"), [ayrinti] ikinci satır; [aralik] cevabın kapsadığı dilim
 * (halkada vurgulanacak yer).
 */
data class AnCevabi(
    val anMs: Long,
    val tur: AnTuru,
    val baslik: String,
    val ayrinti: String?,
    val aralik: Aralik?,
    val uygulama: UygulamaBilgisi? = null,
    val isler: List<BitenIs> = emptyList(),
    /** O an PC (okuma satırı: [PcAni.okumaSatiri]); PC çalışmıyorsa ya da söylenecek bir şey yoksa `null`. */
    val pc: PcAni? = null,
)

/**
 * 24 saatlik gün halkası. Konum için [oran] (0 gece yarısı, 1 ertesi gece yarısı; yaz saati gününde de doğru) ya da
 * [neYapiyordu]. Bütün dilimler gün sınırına kırpılmıştır.
 * @property uykular günle kesişen uykular, kırpılmadan: önceki gece (sabah biter) ve gelecek gece (akşam başlar).
 *   Gün dışına taşabilir; çizimde [oran] uçları 0..1'e kırpar.
 * @property kapsam kaynak başına gözlenen dönem (günle kesişimi); kaynak çalışmıyorsa ya da hiç veri yoksa yok.
 *   Gün içinde kaynak kapatılıp açıldıysa (gözlem kesintili) yalnız **en uzun** parçadır; hepsi [kapsamlar]'da.
 * @property kapsamlar kaynak başına gözlenen dönemlerin hepsi (günle kesişimleri, eskiden yeniye). Kaynağın kapalı
 *   kaldığı, silindiği ya da izinsiz olduğu aralar bunların dışındadır: orada "ekran kapalıydı" denmez, bilinmez.
 * @property kabaAdimlar saatlere dağıtılamayan adımlar: iki okuma arası [GunHesabi.ADIM_KABA_ARALIK_MS]'den uzun
 *   aralıkların günle kesişimi ve o kesişime düşen tahmini adım. Bu aralıkların içinde adımın hangi saatte atıldığı
 *   bilinmez; [adimDilimleri]'ne girmezler, günün toplamına ([GunOzeti.adim]) girerler.
 * @property medya günün çalan medya oturumları (güne kırpılmış, zaman sırasıyla); [Kaynak.MEDYA] çalışmıyorsa boş.
 *   Dinleyicinin bağlı olmadığı aralar [kapsamlar]'ın dışındadır: orada "hiçbir şey çalmadı" denmez.
 * @property gozlemBasi kaynak başına gözlemin başladığı an: kaynağın **bütün** dönemlerinin ilkinin başı (bu günden
 *   önce de sonra da olabilir; veri silindiyse silmeden sonraki ilk gözlem). Kaynak hiç gözlenmediyse yok. Bundan
 *   önceki zaman için kaynağın söyleyeceği bir şey yoktur: orası kopukluk ("bilinmiyor") değildir, kaynak henüz yoktu
 *   ([gozlenmeyenler]).
 */
data class GunHalkasi(
    val tarih: LocalDate,
    val dilim: ZoneId,
    val basMs: Long,
    val bitMs: Long,
    val simdiMs: Long,
    val ekranDilimleri: List<EkranDilimi>,
    val elAlmalar: List<Long>,
    val kilitAcmalar: List<Long>,
    val bitenIsler: List<BitenIs>,
    val adimDilimleri: List<AdimDilimi>,
    val uykular: List<UykuTahmini>,
    val sarjDilimleri: List<Aralik>,
    val odakBloklari: List<OdakBlogu>,
    val kapsam: Map<Kaynak, Aralik>,
    val kapsamlar: Map<Kaynak, List<Aralik>> = emptyMap(),
    val kabaAdimlar: List<AdimDilimi> = emptyList(),
    val medya: List<MedyaOturumu> = emptyList(),
    val gozlemBasi: Map<Kaynak, Long> = emptyMap(),
    /** PC'de öndeki uygulama dilimleri (telefon saatinde, güne kırpılmış; `PcHesabi.kt` başı); PC çalışmıyorsa boş. */
    val pcDilimleri: List<CihazDilimi> = emptyList(),
    /** PC'nin kanıtlanmış hâlleri (izlendi, kilitli, uyku, kapalı), güne kırpılmış. */
    val pcHalleri: List<CihazHali> = emptyList(),
    /** PC'de adı gelen video ve müzik ([Cihaz.PC]); telefonun [medya]'sından ayrı. */
    val pcMedya: List<MedyaOturumu> = emptyList(),
    /** PC saati telefonla 5 dakikadan çok ayrı: iki cihazı karşılaştıran okuma yapılmaz. */
    val pcSaatUyusmuyor: Boolean = false,
) {
    /** [ms] anında [k] gözleniyor muydu ([kapsamlar]; yoksa [kapsam]). */
    fun gozlendi(k: Kaynak, ms: Long): Boolean = (kapsamlar[k] ?: listOfNotNull(kapsam[k])).any { it.icerir(ms) }

    /**
     * [k]'nin günün geçen kısmında (bugünde şimdiye dek) gözlenmesi beklenirken **gözlenmediği** aralıklar: kaynağın
     * yaşadığı dönemin ([gozlemBasi]'ndan sonrası) içinde [kapsamlar]'ın tümleyeni, eskiden yeniye. Buralarda kaynağın
     * gösterdiği şey "yok" değil, bilinmiyordur (çalan medyada: dinleyici bağlı değildi ya da kaynak bir süre kapalı
     * kaldı). [enKisaMs]'den kısa aralık sayılmaz.
     *
     * Kaynağın ilk gözleminden **önceki** zaman bunlara girmez: kaynak bugün açıldıysa (ya da geçmişi bugün silindiyse)
     * önceki günler ve bugünün o ana kadarki kısmı kopukluk değildir; o günlerde kaynağın hiçbir izi olmaz. Gözlemin
     * başı verilmemişse (elle kurulmuş halka) günün bilinen ilk döneminin başı sayılır; hiç dönem yoksa boş döner.
     */
    fun gozlenmeyenler(k: Kaynak, enKisaMs: Long = 0): List<Aralik> {
        val donemler = (kapsamlar[k] ?: listOfNotNull(kapsam[k])).sortedBy { it.basMs }
        val ilk = gozlemBasi[k] ?: donemler.firstOrNull()?.basMs ?: return emptyList()
        val son = minOf(bitMs, maxOf(basMs, simdiMs))
        val sonuc = ArrayList<Aralik>()
        var t = maxOf(basMs, ilk)
        for (d in donemler) {
            if (t >= son) break
            if (d.basMs > t) sonuc.add(Aralik(t, minOf(d.basMs, son)))
            t = maxOf(t, d.bitMs)
        }
        if (t < son) sonuc.add(Aralik(t, son))
        return sonuc.filter { it.sureMs > 0 && it.sureMs >= enKisaMs }
    }

    /** Günün uzunluğu (yaz saati gününde 23 ya da 25 saat). */
    val uzunlukMs: Long get() = bitMs - basMs

    /** Anın halkadaki yeri, 0..1 (gün dışı kırpılır). */
    fun oran(ms: Long): Double = ((ms - basMs).toDouble() / uzunlukMs).coerceIn(0.0, 1.0)

    /** Halkadaki yerin anı (0..1). */
    fun an(oran: Double): Long = basMs + (oran.coerceIn(0.0, 1.0) * uzunlukMs).toLong()

    /** Gece yarısından beri geçen dakikanın anı (yaz saati gününde duvar saatinden bir saat sapar). */
    fun dakikadanAn(dakika: Int): Long = (basMs + dakika * 60_000L).coerceIn(basMs, bitMs - 1)

    /** Saatin anı (duvar saati; yaz saati boşluğundaki saat ileri kayar, çakışmada önceki). */
    fun saattenAn(saat: LocalTime): Long = ZonedDateTime.of(tarih, saat, dilim).toInstant().toEpochMilli()

    fun yerel(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(dilim)

    /** Halkada herhangi bir an sorulduğunda "o an ne yapıyordu" ([GunHesabi.neYapiyordu]). */
    fun neYapiyordu(ms: Long): AnCevabi = GunHesabi.neYapiyordu(this, ms)
}

/**
 * Günün sayıları. `null` alan bilinmiyor demektir (bkz. dosya başı). Dakikalar tam sayıdır.
 * @property tamamlandi gün bitti mi (bugün yanlış: sayılar şu ana dek).
 * @property kapsam kaynak başına günün gözlenen oranı (0..1; bugünde şu ana dek geçen kısma göre).
 * @property ilkElAlma sabah telefonun ilk ele alındığı an (uyanış sonrası ilk ekran açılışı).
 * @property sonKullanim yatmadan önceki son kullanımın bitişi (gece yarısını aşabilir: [sonKullanimDk] > 1440).
 * @property uyku bu sabah biten gecenin uykusu.
 */
data class GunOzeti(
    val tarih: LocalDate,
    val tamamlandi: Boolean,
    val kapsam: Map<Kaynak, Double>,
    // ekran
    val ekranDk: Int?,
    val elAlma: Int?,
    val kilitAcma: Int?,
    val ilkElAlma: ZonedDateTime?,
    val sonKullanim: ZonedDateTime?,
    val enCokUygulamalar: List<UygulamaSuresi>,
    val turSureleri: List<TurSuresi>,
    val odakDk: Int?,
    val enUzunOdakDk: Int?,
    val odakSayisi: Int?,
    // uyku
    val uyku: UykuTahmini?,
    // adım ve şarj
    val adim: Int?,
    val sarjDk: Int?,
    // ajanda
    val planliIs: Int?,
    val planliBiten: Int?,
    val kalanIs: Int?,
    val bitenIs: Int?,
    val zamanindaBiten: Int?,
    val gecBiten: Int?,
    val ortalamaFarkDk: Int?,
    /** Bu günden başka bir güne (ya da tarihsize) alınan iş olayları; gün içi saat kaydırmaları sayılmaz. */
    val erteleme: Int?,
    /** 18:00–24:00 arası ekran dakikası; ekran bilinmiyorsa ya da gün bitmediyse `null`. */
    val aksamEkranDk: Int? = null,
    /** Bitiş anı kesin bilinen işlerin bitiş dakikaları (gece yarısından, duvar saati); zaman sırasıyla. */
    val bitisDakikalari: List<Int> = emptyList(),
    /** Bitiş anı kesin bilinen saatli planlı işlerin plan saati ve sapması. */
    val saatliFarklar: List<SaatliFark> = emptyList(),
    /**
     * Günün saatli planlı işleri (iptal edilenler ve bitiş anı bilinmeyen bitmişler hariç: onlar plan tutma sayımına
     * ne tuttu ne kaçtı diye girer); ajanda kapalıysa `null`.
     */
    val saatliIs: Int? = null,
    /** Saatli işlerden planlanan saatin ±[GunHesabi.ZAMANINDA_PAYI_DK] dakikası içinde bitenler. */
    val vaktindeBiten: Int? = null,
    /** Bu gün biten tarihsiz işler. */
    val tarihsizBiten: Int? = null,
    /**
     * [bitenIs]'in motorun bitişini gördüğü kısmı ([BitenIs.gozlendi]). Kalanı kaydın halinden kestirilmiştir
     * (motor izlemeye başlamadan önceki günler); "en çok biten iş" rekoru yalnız bunu sayar. Ajanda kapalıysa `null`.
     */
    val gozlenenBiten: Int? = null,
    /**
     * [adim]'ın, gün sınırını aşan uzun okuma aralıklarından gelen kısmı: bu kadar adım komşu güne ait olabilir
     * (iki okuma arasında adımın ne zaman atıldığı bilinmez). Adım bilinmiyorsa `null`; hepsi kesinse 0.
     */
    val adimBelirsiz: Int? = null,
    /**
     * Günde medya çalan toplam dakika (üst üste çalanlar bir kez; ekran kapalıyken çalan dahil). Ekran süresine
     * eklenmez. [Kaynak.MEDYA] çalışmıyorsa ya da o gün hiç gözlenmediyse `null`.
     */
    val medyaDk: Int? = null,
    /**
     * PC'nin günü ([PcGunOzeti]); PC çalışmıyorsa ya da günün hiçbir anı PC'den bilinmiyorsa `null`. [ekranDk]'ya
     * eklenmez (cihazlar arası toplam yok).
     */
    val pc: PcGunOzeti? = null,
) {
    /**
     * Günlere güvenle yazılabilen adım: [adim], belirsiz payı ([adimBelirsiz]) onda biri aşmıyorsa; aşıyorsa `null`
     * (rekor ve içgörü bu günü saymaz).
     */
    val adimGuvenilir: Int? get() = adim?.takeIf { (adimBelirsiz ?: 0) * 10 <= it }

    /**
     * Gece yarısından dakika, **duvar saatiyle** (09:12 → 552; yaz saati gününde de). Ertesi güne taşan an 1440'a
     * eklenir (00:40 → 1480).
     */
    val ilkElAlmaDk: Int? get() = ilkElAlma?.let { dakika(it) }
    val sonKullanimDk: Int? get() = sonKullanim?.let { dakika(it) }
    val uykuDk: Int? get() = uyku?.sureDk

    /**
     * Anlatacak bir şey yok: telefon kaynaklarından (ekran, adım, şarj) bu güne veri yok ve ajandada bu güne ait
     * plan ya da bitiş yok (gözlem başlamadan önceki gün, gelecek gün, her şey kapalıyken).
     */
    val bos: Boolean
        get() = kapsam.filterKeys { it != Kaynak.AJANDA }.values.all { it <= 0.0 } &&
            (planliIs ?: 0) == 0 && (bitenIs ?: 0) == 0

    private fun dakika(z: ZonedDateTime): Int = duvarDakikasi(z, tarih)

    /** Bir türün süresi (dakika); tür yoksa 0, ekran bilinmiyorsa `null`. */
    fun turDk(vararg turler: UygulamaTuru): Int? = ekranDk?.let { turSureleri.filter { it.tur in turler }.sumOf { t -> t.dakika } }
}

/**
 * [z]'nin [gun]e göre duvar saati dakikası: `günFarkı × 1440 + saat × 60 + dakika` (yaz saati gününde de 09:12 → 552;
 * ertesi günün 00:40'ı → 1480; önceki günün 23:30'u → -30).
 */
fun duvarDakikasi(z: ZonedDateTime, gun: LocalDate): Int =
    (java.time.temporal.ChronoUnit.DAYS.between(gun, z.toLocalDate()) * 1440 + z.hour * 60 + z.minute).toInt()

/** Saatli planlı bir işin plan saati (gece yarısından dakika, duvar saati) ve bitişinin plandan sapması (dakika). */
data class SaatliFark(val planDk: Int, val farkDk: Int)

/**
 * Plan ile gerçeğin bir satırı (günün planlanmış işi). [farkDk]: bitiş eksi plan (eksi: erken); saatsizde `null`.
 * Bitmiş işte ([durum] `TAMAM`) [bitisMs] ve [farkDk] `null` olabilir: iş bitti ama ne zaman bittiği bilinmiyor
 * (motorun görmediği tekrar örneği, ya da kaydın son değişimi bu günün dışında). O iş ne vaktinde ne geç sayılır.
 * @property ertelemeSayisi işin **başka günden** bu yana taşınma sayısı (her gün değiştiren erteleme bir kez);
 *   gün içinde saati kaydırmak sayılmaz ([gunIciKaydirma]).
 * @property tasindigiGunler işin taşındığı eski plan günleri, eskiden yeniye, tekrarsız (bu gün hariç; tarihsizden
 *   gelen gün yazılmaz).
 */
data class PlanSatiri(
    val kimlik: String,
    val baslik: String,
    val tur: IsTuru,
    val durum: IsDurumu,
    val planSaati: LocalTime?,
    val bitisMs: Long?,
    val bitisKesin: Boolean,
    val farkDk: Int?,
    val ertelemeSayisi: Int,
    val tasindigiGunler: List<LocalDate> = emptyList(),
    /** Bu gün içinde saatinin ileri alınma sayısı. */
    val gunIciKaydirma: Int = 0,
)

/** Bu günden ileri alınmış bir iş. [yeniPlanMs] `null`: tarihsize alındı. */
data class Erteleme(val kimlik: String, val baslik: String, val eskiPlanMs: Long?, val yeniPlanMs: Long?, val anMs: Long)

/**
 * Günün planı ile gerçeği. [satirlar] saatliler saate göre, sonra saatsizler. Zamanında: bitiş plandan en çok
 * [GunHesabi.ZAMANINDA_PAYI_DK] sonra.
 */
data class PlanGercek(
    val satirlar: List<PlanSatiri>,
    val planli: Int,
    val biten: Int,
    val kalan: Int,
    val iptal: Int,
    val zamaninda: Int,
    val gec: Int,
    val ortalamaFarkDk: Int?,
    /** Bu günden başka güne (ya da tarihsize) alınan işler. */
    val ertelemeler: List<Erteleme>,
    /** Planı bu günde olan ve işi başka güne (ya da tarihsize) alan erteleme olayları; gün içi kaydırmalar hariç. */
    val ertelemeSayisi: Int,
    /** Planı bu günde olup saati yine bu gün içinde ileri alınan olaylar. */
    val gunIciKaydirma: Int = 0,
)

/** Türkçe gün anlatısı ([GunAnlatisi]). [baslik] tek cümle; [paragraflar] iki-dört kısa paragraf. */
data class Anlati(val baslik: String, val paragraflar: List<String>) {
    val metin: String get() = paragraflar.joinToString("\n\n")
}

/** Arayüzün bir günü çizmek için istediği her şey. */
data class GunGorunumu(
    val halka: GunHalkasi,
    val ozet: GunOzeti,
    /** Ajanda kaynağı kapalıysa `null`. */
    val plan: PlanGercek?,
    val anlati: Anlati,
    val kaynaklar: List<KaynakDurumu>,
)
