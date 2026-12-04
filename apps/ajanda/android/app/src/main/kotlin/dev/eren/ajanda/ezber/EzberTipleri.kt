package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import java.time.LocalDate

/*
 * Ezber'in değer tipleri (saf; Android'e bağlı değil). Motorun nasıl kullanılacağı `package-info` yerine
 * [EzberMotoru]'nun belgesindedir.
 *
 * Dürüstlük kuralı Kulis'le aynı (`gozlem/GunTipleri.kt`): bilinmeyen değer `null`'dır ya da hiç yoktur; sıfır gerçekten
 * sıfırdır. Gözlenmeyen gün paydaya girmez.
 */

/** Ezber sayfasındaki bölüm (EZBER.md §8.5 "Öğrendiklerim" grupları). */
enum class MaddeGrubu(val ad: String) {
    RUTIN("Rutinler"),
    YER("Yerler"),
    ILGI("İlgiler"),
    KONUSMA("Konuşmalar"),
    RITIM("Ritim"),
    DEGISIM("Değişimler"),
}

/**
 * Madde türü (EZBER.md §2.2). Bütün türler baştan burada durur ki sonraki dilimler bu dosyaya dokunmadan yalnız
 * üretici eklesin; bir türün üreticisi yoksa o tür hiç madde üretmez. Z1'de üretilenler: [RUTIN_IS], [ILGI_MEDYA],
 * [RITIM_UYANMA], [RITIM_YATMA], [RITIM_ILK_DOKUNUS], [DEGISIM]. (`yer.ad_onerisi` madde değil fiştir: burada yok.)
 *
 * @property kod depodaki ve anahtardaki ad (değişmez).
 * @property duzeltilebilir "Düzelt" eylemi var mı (yalnız ad taşıyan maddeler: yer, konuşma).
 * @property hassas maddenin anahtarı ve cümlesi kullanıcının arama sorgusundan bir sözcük taşır (EZBER.md §3.4, §5.2):
 *   sayfada sözcük yalnız kullanıcı isteyince açılır ([Madde.ortuluCumle]); madde günlük özete, bildirime, pencere
 *   öğesine, gün anlatısına ve asistana hiçbir koşulda girmez; türetilen her şey sorgunun ömrüyle
 *   ([EzberHesabi.HASSAS_OMUR_GUN]) ve her silme yoluyla gider (`EzberMotoru` belgesi).
 */
enum class MaddeTuru(val kod: String, val grup: MaddeGrubu, val duzeltilebilir: Boolean = false, val hassas: Boolean = false) {
    RUTIN_YER("rutin.yer", MaddeGrubu.RUTIN, duzeltilebilir = true),
    RUTIN_IS("rutin.is", MaddeGrubu.RUTIN),
    YER_SURE("yer.sure", MaddeGrubu.YER, duzeltilebilir = true),
    ILGI_MEDYA("ilgi.medya", MaddeGrubu.ILGI),
    ILGI_SITE("ilgi.site", MaddeGrubu.ILGI),
    ILGI_ARAMA("ilgi.arama", MaddeGrubu.ILGI, hassas = true),
    ILGI_PROJE("ilgi.proje", MaddeGrubu.ILGI),
    ILGI_OYUN("ilgi.oyun", MaddeGrubu.ILGI),
    KONUSMA("konusma", MaddeGrubu.KONUSMA, duzeltilebilir = true),
    RITIM_UYANMA("ritim.uyanma", MaddeGrubu.RITIM),
    RITIM_YATMA("ritim.yatma", MaddeGrubu.RITIM),
    RITIM_ILK_DOKUNUS("ritim.ilk_dokunus", MaddeGrubu.RITIM),
    DEGISIM("degisim", MaddeGrubu.DEGISIM),
    ;

    companion object {
        fun koddan(k: String): MaddeTuru? = entries.firstOrNull { it.kod == k }
    }
}

/** EZBER.md §2.4. */
enum class MaddeHali(val kod: String) {
    /** Eşiği son üç haftanın bir hesabında geçti. */
    TAZE("t"),

    /** Son üç haftada geçmedi, son sekiz haftada geçmişti: cümle geçmiş zamanda, alt satır "Son üç haftada görülmedi." */
    SOLUYOR("s"),

    /** Sekiz haftadır geçmiyor: "Eskiler" bölümünde; [EzberHesabi.ESKI_GUN] gün sonra listeden düşer. */
    ESKI("e"),
    ;

    companion object {
        fun koddan(k: String): MaddeHali? = entries.firstOrNull { it.kod == k }
    }
}

/** Kullanıcının işareti (EZBER.md §2.5). İşaret hesabı değiştirmez; yalnız gösterimi. */
enum class Isaret(val kod: String) {
    YOK("-"),

    /** Kullanıcı "Doğru" dedi: madde mürekkeple bir tik alır. Madde soluyunca yine solar. */
    DOGRU("d"),

    /** "Yanlış": aynı anahtar [EzberMotoru.YANLIS_GUN] gün gösterilmez (listelerde hiç yoktur). */
    YANLIS("y"),

    /** "Düzelt": nesnenin adı kullanıcınındır ([Madde.nesneAdi]). */
    DUZELTILDI("z"),
    ;

    companion object {
        fun koddan(k: String): Isaret? = entries.firstOrNull { it.kod == k }
    }
}

/** Dayanağın birimi: haftalık örüntüde gözlenen hafta, ötekilerde gözlenen gün. */
enum class DayanakBirimi { GUN, HAFTA }

/**
 * Maddenin kanıtı: [gozlenen] birimin [tutan]'ında tuttu, [basGun]–[sonGun] aralığında. Değişim maddesinde [tutan]
 * [gozlenen]'e eşittir (bakılan gün sayısı; "tutma" yoktur).
 */
data class Dayanak(val gozlenen: Int, val tutan: Int, val birim: DayanakBirimi, val basGun: LocalDate, val sonGun: LocalDate)

/**
 * Ezber'in tek çıktı birimi (EZBER.md §2.1): kanıtıyla birlikte tek cümlelik bir olgu. Değişmez değerdir; sayfa
 * doğrudan çizer.
 *
 * @property anahtar kararlı kimlik: `tür:nesne:dilim` (ör. `rutin.is:spor:4:aksam`). Aynı örüntü yeniden hesaplanınca
 *   aynı anahtarı alır; işaretler buna bağlıdır. Eylemler ([EzberMotoru.dogru], [EzberMotoru.unut] …) bununla çağrılır.
 * @property cumle şablondan üretilmiş tek cümle (serbest metin yok); [hal] soluyorsa geçmiş zamanda.
 * @property dayanakMetni kısa kanıt satırı: "6 haftanın 5'inde · 3 Kasım'dan beri", değişimde "42 güne bakarak."
 * @property altSatir cümlenin altına yazılacak satır: soluyan maddede "Son üç haftada görülmedi.", yoksa [dayanakMetni].
 * @property cetele dayanak birimleri eskiden yeniye, tutan `true` (açılınca çizilen çentikler; §8.5). Değişimde boş.
 * @property nesneAdi maddenin andığı adlı nesne (kanal, iş başlığı; düzeltilmişse kullanıcının adı); yoksa `null`.
 * @property ilkGun eşiği ilk geçtiği gün (elde tutulan verinin içinde; bkz. [EzberHesabi]).
 * @property sonGecisGun eşiği en son geçtiği gün.
 * @property kaynak maddenin dayandığı gözlem kaynağı (kaynağın geçmişi silinince madde de gider).
 * @property ortuluCumle [MaddeTuru.hassas] türde [cumle]'nin sözcüğü taşımayan hâli: sayfa bunu çizer, [cumle]'yi yalnız
 *   kullanıcı "Sözcüğü göster" deyince; öteki türlerde `null`.
 */
data class Madde(
    val anahtar: String,
    val tur: MaddeTuru,
    val cumle: String,
    val dayanakMetni: String,
    val altSatir: String,
    val dayanak: Dayanak,
    val hal: MaddeHali,
    val isaret: Isaret,
    val ilkGun: LocalDate,
    val sonGecisGun: LocalDate,
    val cetele: List<Boolean>,
    val nesneAdi: String?,
    val kaynak: Kaynak,
    val ortuluCumle: String? = null,
) {
    /**
     * Ekranın satır kimliği (açık satır, test etiketi): hassas türde anahtarın özeti (anahtar sözcüğü taşır; ekranın
     * kaydedilen hâline ve erişilebilirlik ağacına girmesin), öteki türlerde anahtarın kendisi.
     */
    val satirKimligi: String get() = if (tur.hassas) "h:" + EzberMotoru.ozet(SATIR_TUZU + anahtar).take(16) else anahtar

    companion object {
        /**
         * Satır kimliğinin süreç başına rastgele tuzu: kimlik ekranın kaydedilen hâline (`rememberSaveable`, süreç
         * dışına çıkar) ve test etiketine girer; tuzsuz özet sözcüğü tahmin edene doğrulatırdı. Süreç ölünce açık
         * satır eşleşmez, kapalı açılır (istenen).
         */
        private val SATIR_TUZU: String = java.security.SecureRandom().let { r -> ByteArray(16).also(r::nextBytes) }
            .joinToString("") { "%02x".format(it) } + "\u0000"
    }

    /** Hassas maddede günlüğe ve hata iletisine sözcük düşmesin ([dev.eren.ajanda.gozlem.PcAramasi] gibi). */
    override fun toString(): String = if (!tur.hassas) {
        "Madde(anahtar=$anahtar, tur=$tur, cumle=$cumle, dayanakMetni=$dayanakMetni, altSatir=$altSatir, dayanak=$dayanak, " +
            "hal=$hal, isaret=$isaret, ilkGun=$ilkGun, sonGecisGun=$sonGecisGun, cetele=$cetele, nesneAdi=$nesneAdi, kaynak=$kaynak)"
    } else {
        "Madde(anahtar=<${tur.kod}>, tur=$tur, cumle=<gizli>, ortuluCumle=$ortuluCumle, dayanakMetni=$dayanakMetni, hal=$hal, isaret=$isaret)"
    }
}

/** Ezber'in "öğreniyor" durumu: hiçbir kaynak [gerekenGun] gözlenen güne ulaşmadı; madde iddia edilmez. */
data class EzberOgrenme(val eldekiGun: Int, val gerekenGun: Int) {
    val kalanGun: Int get() = maxOf(0, gerekenGun - eldekiGun)
}

/**
 * Sayfanın çizdiği her şey ([EzberMotoru.durum]).
 * @property hesapMs son hesabın anı; hiç hesaplanmadıysa `null` (sayfa boş durumu çizer ve [EzberMotoru.hesapla]'yı
 *   arka planda çağırır).
 * @property maddeler taze ve soluyan maddeler (önce taze), "Yanlış" denenler hariç.
 * @property eskiler "Eskiler" katlanmış bölümü.
 * @property gizliTurler kullanıcının "Bu tür maddeyi gösterme" dediği türler (üretilmez).
 */
data class EzberDurumu(
    val hesapMs: Long?,
    val maddeler: List<Madde>,
    val eskiler: List<Madde>,
    val gizliTurler: Set<MaddeTuru>,
    val ogreniyor: EzberOgrenme?,
) {
    fun grup(g: MaddeGrubu): List<Madde> = maddeler.filter { it.tur.grup == g }

    /**
     * Telefondan çıkabilecek maddeler (EZBER.md §5.2 günlük özetin "Ezber" satırı, asistan, bildirim, pencere öğesi,
     * gün anlatısı): taze maddeler, [MaddeTuru.hassas] türler **hiçbir koşulda** hariç. Sayfa dışındaki her okuyucu
     * maddeleri yalnız buradan almalıdır; "Yanlış" işaretleri (özet) de hassas türde dışarı çıkmaz.
     */
    fun telefondanCikabilir(): List<Madde> = maddeler.filter { it.hal == MaddeHali.TAZE && !it.tur.hassas }
}

/**
 * "Unut"un onay penceresi ve sonucu. [hamSatir]: maddenin nesnesine ait silinen (ya da silinecek) ham satır sayısı;
 * nesnenin ayrı ham verisi yoksa 0. [metin] pencerenin cümlesi (sayıyla). `toString` hassas anahtarı yazmaz.
 */
data class UnutOzeti(val anahtar: String, val hamSatir: Int, val metin: String) {
    override fun toString(): String {
        val tur = MaddeTuru.koddan(anahtar.substringBefore(':'))
        val a = if (tur?.hassas == true) "<${tur.kod}>" else anahtar
        return "UnutOzeti(anahtar=$a, hamSatir=$hamSatir, metin=$metin)"
    }
}

// ---------------------------------------------------------------------------------------------------------------
// Girdi: gözlem motorunun günlerinden süzülmüş, Ezber'in baktığı kadarı
// ---------------------------------------------------------------------------------------------------------------

/**
 * Bir gece. Dakikalar [EzberGunu.tarih]'in gece yarısından duvar saatiyle (önceki günün 23:30'u -30).
 * [saglik] doğruysa Health Connect'ten (ileride, K2), yanlışsa uyku tahmininden: cümle "(tahmini)" der.
 */
data class EzberUyku(val yatmaDk: Int, val uyanmaDk: Int, val saglik: Boolean = false)

/** Bitiş anı kesin bilinen ve motorun gördüğü bir iş: başlığı ve bitiş dakikası (o günün gece yarısından). */
data class EzberIsi(val baslik: String, val dakika: Int)

/** Günde bir kanalın ya da sanatçının çaldığı süre (yalnız adlar saklanıyorsa vardır). */
data class EzberMedya(val ad: String, val dakika: Int, val tur: UygulamaTuru)

/**
 * Ezber'in bir günü. `null` bilinmiyor demektir. Yeni bir kaynak (yer, bildirim, PC) buraya varsayılanlı yeni alan
 * ekler; değişim sinyali ekleyecek kaynak yalnız [olcumler]'e anahtar yazar ([DegisimUretici.SINYALLER]).
 *
 * @property kapsam kaynak başına günün gözlenen oranı (0..1). Gün, kaynak için [EzberHesabi.GOZLENEN_ORAN] ve üstüyse
 *   "gözlenmiş"tir; altındaysa o gün o kaynağın hiçbir hesabına girmez (sıfır sayılmaz).
 * @property olcumler değişim sinyallerinin günlük değeri; anahtar yoksa o gün bilinmiyor.
 * @property medyaAdsizDk adı bilinmeyen medya oturumlarının dakikası (ad saklama kapalı, yalnız başlık, "Unut"la adı
 *   silinmiş); `null` bilinmiyor. "En çok" bunu aşmadan söylenmez.
 */
data class EzberGunu(
    val tarih: LocalDate,
    val tamamlandi: Boolean,
    val kapsam: Map<Kaynak, Double>,
    val ilkDokunusDk: Int? = null,
    val uyku: EzberUyku? = null,
    val bitenIsler: List<EzberIsi> = emptyList(),
    val medya: List<EzberMedya> = emptyList(),
    val olcumler: Map<String, Double> = emptyMap(),
    val medyaAdsizDk: Int? = null,
    /** Günün konuşma başına bildirim sayıları (`KonusmaUretici.kt`); bildirim kaynağı o gün gözlenmediyse boş. */
    val konusmalar: List<EzberKonusma> = emptyList(),
    /**
     * Bilgisayarda o gün açılan alan adları ve ziyaret sayıları (`PcIlgiUreticileri.kt`). Ezber'de [Kaynak.PC]'nin
     * kapsamı "siteler ve aramalar okunuyordu" demektir (bilgisayar kullanımının kapsamı değil): okunmayan gün boş ve
     * kapsamsızdır, "hiç site açılmadı" sayılmaz.
     */
    val siteler: Map<String, Long> = emptyMap(),
    /** O günün aramalarındaki içerik sözcükleri; `null`: aramalar bilinmiyor (okunmuyordu ya da saklama süresi doldu). */
    val aramalar: EzberAramalari? = null,
) {
    /** Biten gün ve kaynağın kapsamı en az [EzberHesabi.GOZLENEN_ORAN]. */
    fun gozlendi(k: Kaynak): Boolean = tamamlandi && (kapsam[k] ?: 0.0) >= EzberHesabi.GOZLENEN_ORAN
}

/**
 * Hesabın bütün girdisi. [gunler] eskiden yeniye, bugün dahil (bugün [EzberGunu.tamamlandi] yanlış).
 * [kaynakBasi] kaynağın elde tutulan en eski verisinin günü; verisi yoksa anahtar yoktur.
 */
data class EzberGirdisi(val bugun: LocalDate, val gunler: List<EzberGunu>, val kaynakBasi: Map<Kaynak, LocalDate>)

/**
 * Bir günün aramalarından Ezber'e kalan: [sayi] arama, [sozcukler] içerik sözcüğü → geçtiği arama sayısı
 * ([AramaSozcukleri]). Sorgunun kendisi burada yoktur. `toString` sözcükleri yazmaz (günlüğe düşmesin).
 */
class EzberAramalari(val sayi: Int, val sozcukler: Map<String, Int>) {
    override fun equals(other: Any?) = other is EzberAramalari && other.sayi == sayi && other.sozcukler == sozcukler
    override fun hashCode() = sayi * 31 + sozcukler.hashCode()
    override fun toString() = "EzberAramalari(sayi=$sayi, sozcuk=<${sozcukler.size}>)"
}
