package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.runtime.Immutable
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.floor

/**
 * Gün halkasının girdisi (KULIS.md §5.4, §13 `Halka`). Motorun çıktısından [HalkaEsleyici] ile kurulur; bileşen
 * motor sınıflarını tanımaz.
 *
 * Birim **gün dakikası**dır: günün başından (yerel gece yarısı) beri geçen gerçek dakika, kesirli. Yaz saati gününde
 * gün 1380 ya da 1500 dakikadır ([uzunlukDk]); duvar saatine çeviri [saat] ve [dakika] ile yapılır. Halkada açı
 * `dakika / uzunlukDk × 360°`'dir (motorun `GunHalkasi.oran`'ıyla aynı).
 *
 * @property simdiDk bugünse "şimdi"nin gün dakikası (gün bitmemiş: halka bu noktada biter); geçmiş günde `null`.
 * @property ekranIzni telefon kullanımı kaynağı çalışıyor mu; yanlışsa ekran izi boş oluk ve izin notu.
 * @property ekranKapsamlar ekranın gözlendiği dönemler, zaman sırasıyla (motorun `GunHalkasi.kapsamlar`'ı). Gün içinde
 *   kaynak kapatılıp açıldıysa birden çoktur. Dönemlerin dışı (kaynak kapalıydı, silindi, izinsizdi ya da gözlem henüz
 *   başlamamıştı) **bilinmiyor**dur: orada "ekran kapalı" denmez ve "ne zamandır kapalı" o aradan sayılmaz.
 * @property ekran ekranın açık olduğu dilimler (30 sn'den kısalar eşleyicide atılır), zaman sırasıyla.
 * @property uykular tahmini uykular, **kırpılmamış**: önceki geceden gelen uyku eksi dakikayla başlayabilir.
 * @property medya telefonda çalan medya oturumları (dinleme çizgisi; ekran kapalıyken de), zaman sırasıyla. Çalan medya
 *   kaynağı çalışmıyorsa boştur ve halkada, lejantta, okumada hiçbir izi olmaz.
 * @property medyaBosluklari çalan medya kaynağı çalışırken günün **gözlenmeyen** aralıkları (dinleyici bağlı değildi ya
 *   da kaynak bir süre kapalı kaldı), zaman sırasıyla. Buralarda "bir şey çalmadı" denmez: ne çaldığı **bilinmiyor**dur;
 *   halkada ayrı bir işaretle, okumada ve dökümde sözle söylenir. Kaynak çalışmıyorsa boştur; kaynağın ilk gözleminden
 *   (ve geçmişin silinmesinden) önceki zaman da buraya girmez (o günlerde medyanın hiçbir izi olmaz).
 */
@Immutable
data class HalkaGunu(
    val tarih: LocalDate,
    val dilim: ZoneId,
    val simdiDk: Double? = null,
    val ekranIzni: Boolean = true,
    val ekranKapsamlar: List<HalkaAraligi> = emptyList(),
    val ekran: List<HalkaDilimi> = emptyList(),
    val uykular: List<HalkaAraligi> = emptyList(),
    val sarj: List<HalkaAraligi> = emptyList(),
    val isler: List<HalkaIsi> = emptyList(),
    val adimlar: List<HalkaAdimi> = emptyList(),
    val medya: List<HalkaMedyasi> = emptyList(),
    val medyaBosluklari: List<HalkaAraligi> = emptyList(),
    /** Bilgisayar izi (KULIS-KAYNAKLAR.md §7.1, [HalkaPc]); bilgisayar kaynağı çalışmıyorsa `null`, halka eskisi gibi. */
    val pc: HalkaPc? = null,
) {
    /** Günün başı (yerel gece yarısı). */
    val basAn: ZonedDateTime = tarih.atStartOfDay(dilim)

    /** Günün uzunluğu (dakika): 1440, yaz saati gününde 1380 ya da 1500. */
    val uzunlukDk: Int = Duration.between(basAn, tarih.plusDays(1).atStartOfDay(dilim)).toMinutes().toInt()

    /** Gün bitmedi: halkada "şimdi" ucu var, sonrası boş. */
    val bugun: Boolean get() = simdiDk != null

    /** Tutamağın gidebileceği en son dakika: bugünde şimdi, geçmiş günde günün son dakikası (23:59). */
    val ustDk: Int get() = simdiDk?.let { floor(it).toInt().coerceIn(0, uzunlukDk - 1) } ?: (uzunlukDk - 1)

    /**
     * Son veri noktası: ekran, adım, şarj, iş ve uyku izlerinin en geç ucu (güne kırpılmış). Veri yoksa `null`.
     */
    val sonVeriDk: Int?
        get() {
            val uclar = buildList {
                ekran.forEach { add(it.bitDk) }
                adimlar.filter { it.adim > 0 }.forEach { add(it.bitDk) }
                sarj.forEach { add(it.bitDk) }
                uykular.forEach { add(it.bitDk) }
                isler.forEach { i -> i.bitisDk?.let { add(it) } }
                medya.forEach { add(it.bitDk) }
                pc?.dilimler?.forEach { add(it.bitDk) }
            }
            val son = uclar.maxOrNull() ?: return null
            return floor(son).toInt().coerceIn(0, ustDk)
        }

    /**
     * [dk] anında ekranın gözlendiği dönem; `null`: o an gözlenmedi (ya da telefon kullanımı kaynağı çalışmıyor), ekranın
     * açık mı kapalı mı olduğu bilinmiyor.
     */
    fun ekranDonemi(dk: Double): HalkaAraligi? = if (ekranIzni) ekranKapsamlar.firstOrNull { it.icerir(dk) } else null

    /** Tutamağın boştaki yeri: bugünde şimdi, geçmiş günde son veri noktası (yoksa 23:59). */
    val dinlenmeDk: Int get() = if (bugun) ustDk else sonVeriDk ?: ustDk

    /** Gün dakikasının duvar saati ("14:32"); yaz saati gününde geri ya da ileri atlanan saat doğru çıkar. */
    fun saat(dk: Int): LocalTime = basAn.toInstant().plusSeconds(dk * 60L).atZone(dilim).toLocalTime()

    /** Duvar saatinin gün dakikası (yaz saati boşluğundaki saat ileri kayar, çakışmada önceki). */
    fun dakika(saat: LocalTime): Int =
        Duration.between(basAn, ZonedDateTime.of(tarih, saat, dilim)).toMinutes().toInt().coerceIn(0, uzunlukDk - 1)
}

/**
 * Halkanın uygulama grupları (KULIS.md §3.3): sabit sıra, döngüsüz. Renkleri [HalkaRenkleri]'nde.
 * [ad] lejantta ve okumada görünen addır.
 */
enum class HalkaGrubu(val ad: String) {
    SOSYAL("Sosyal ve mesaj"),
    IZLE("İzle ve dinle"),
    OKU("Oku ve üret"),
    DIGER("Diğer"),
}

/** Ekranın açık olduğu bir dilim. [paket] ve [uygulama] `null`: kilit ekranına göz atma. */
@Immutable
data class HalkaDilimi(
    val basDk: Double,
    val bitDk: Double,
    val grup: HalkaGrubu,
    val paket: String? = null,
    val uygulama: String? = null,
)

/** `[basDk, bitDk)`; gün dakikası. */
@Immutable
data class HalkaAraligi(val basDk: Double, val bitDk: Double) {
    fun icerir(dk: Double): Boolean = dk >= basDk && dk < bitDk
}

/**
 * Halkadaki bir iş. [bitisDk] `null`: bitmedi (ya da bittiği an bilinmiyor). [planDk] yalnız saatli planda.
 * [kesin] yanlışsa bitiş anı tahminidir.
 */
@Immutable
data class HalkaIsi(
    val kimlik: String,
    val baslik: String,
    val bitisDk: Double? = null,
    val planDk: Double? = null,
    val kesin: Boolean = true,
    /** İş bitti mi (an bilinmese de). */
    val bitti: Boolean = bitisDk != null,
)

/** Çalan bir medya oturumu: hangi uygulamada çaldığı. İçeriğin adı halkaya taşınmaz (yalnız Repertuvar'da). */
@Immutable
data class HalkaMedyasi(val basDk: Double, val bitDk: Double, val uygulama: String)

/** Bir saatlik adım dilimi (yaz saati gününde 23 ya da 25 dilim). */
@Immutable
data class HalkaAdimi(val basDk: Double, val bitDk: Double, val adim: Int)

/**
 * Halkanın gösterdiği an (dışarıya bildirilen). [bosta] doğruysa tutamak dinleniyor (şimdi ya da son veri);
 * yanlışsa kullanıcı sürüklüyor, bir atlama sürüyor ya da tutamak bırakıldığı yerde bekliyor.
 */
@Immutable
data class HalkaAni(val dakika: Int, val saat: LocalTime, val okuma: HalkaOkuma, val bosta: Boolean)
