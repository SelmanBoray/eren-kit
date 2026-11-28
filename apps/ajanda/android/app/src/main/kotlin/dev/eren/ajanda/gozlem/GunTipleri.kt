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
 * Biten bir ajanda işi. [anMs] bitişin anı; `null`: bittiği bilinir ama anı bilinmez. [kesin] yanlışsa an tahminidir
 * (kaydın son değişimi ya da fark edildiği an).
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
)

/** Saat dilimi başına adım (yaz saati gününde 23 ya da 25 dilim). Dağılım örnek aralığı içinde eşittir (yaklaşık). */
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
)

/**
 * 24 saatlik gün halkası. Konum için [oran] (0 gece yarısı, 1 ertesi gece yarısı; yaz saati gününde de doğru) ya da
 * [neYapiyordu]. Bütün dilimler gün sınırına kırpılmıştır.
 * @property uykular günle kesişen uykular, kırpılmadan: önceki gece (sabah biter) ve gelecek gece (akşam başlar).
 *   Gün dışına taşabilir; çizimde [oran] uçları 0..1'e kırpar.
 * @property kapsam kaynak başına gözlenen dönem (günle kesişimi); kaynak çalışmıyorsa ya da hiç veri yoksa yok.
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
) {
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
    val erteleme: Int?,
) {
    /** Gece yarısından beri dakika. */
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

    private fun dakika(z: ZonedDateTime): Int =
        (java.time.Duration.between(tarih.atStartOfDay(z.zone), z).toMinutes()).toInt()

    /** Bir türün süresi (dakika); tür yoksa 0, ekran bilinmiyorsa `null`. */
    fun turDk(vararg turler: UygulamaTuru): Int? = ekranDk?.let { turSureleri.filter { it.tur in turler }.sumOf { t -> t.dakika } }
}

/** Plan ile gerçeğin bir satırı (günün planlanmış işi). [farkDk]: bitiş eksi plan (eksi: erken); saatsizde `null`. */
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
    /** Bu günden başka güne alınan işler (gün içinde saati kaydırılanlar [PlanSatiri.ertelemeSayisi]'nda). */
    val ertelemeler: List<Erteleme>,
    /** Planı bu günde olan bütün erteleme olayları (gün içi kaydırmalar dahil). */
    val ertelemeSayisi: Int,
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
