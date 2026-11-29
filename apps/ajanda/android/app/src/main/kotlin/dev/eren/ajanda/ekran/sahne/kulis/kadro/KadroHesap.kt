package dev.eren.ajanda.ekran.sahne.kulis.kadro

import androidx.compose.runtime.Immutable
import dev.eren.ajanda.ekran.sahne.kulis.KadroSatiri
import dev.eren.ajanda.ekran.sahne.kulis.KulisGrubu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGrubu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.gozlem.UygulamaTuru
import java.util.Locale

/**
 * Kadronun bir oyuncusu (KULIS.md §5.7): satırda çizilecek her şey hesaplanmış.
 * @property ad görünen ad; motor adı bulamadıysa ([adBilinmiyor]) paket adından okunmuş tahmin.
 * @property grup halkanın grubu ([HalkaEsleyici.grup]): kadro ile halka aynı rengi konuşsun diye.
 * @property oran günün en uzun uygulamasına göre süre (0..1; çubuğun boyu).
 * @property oturum uygulamanın ekran dilimi sayısı (öne geliş; 0: bilinmiyor, yazılmaz).
 */
@Immutable
data class KadroOyuncusu(
    val paket: String,
    val ad: String,
    val adBilinmiyor: Boolean,
    val grup: HalkaGrubu,
    val dk: Int,
    val oturum: Int,
    val oran: Float,
)

/** Kadronun saf hesapları: sıralama, kırpma, oran, ad tahmini, grup ve giriş çizelgesi. Birim testli. */
object KadroHesap {
    /** Gösterilen en çok satır: "günün en uzun 5 uygulaması" (§5.7). Belgede "diğerleri" satırı yok. */
    const val SINIR = 5

    /**
     * Modelin satırlarını kadroya dizer: aynı paket bir kez (süre ve oturum toplanır), bir dakikadan kısa olan
     * atılır, süreye göre büyükten küçüğe (eşitse oturumu çok olan, sonra ada göre), ilk [SINIR].
     * [tur] paketin motor türü (halka grubu için); bilinmiyorsa modelin [KulisGrubu]'ndan.
     */
    fun diz(kadro: List<KadroSatiri>, tur: (String) -> UygulamaTuru? = { null }): List<KadroOyuncusu> {
        val birlesik = kadro
            .groupBy { it.paket }
            .map { (_, l) -> l.first().copy(dk = l.sumOf { it.dk }, oturum = l.sumOf { it.oturum.coerceAtLeast(0) }) }
            .filter { it.dk >= 1 }
            .sortedWith(compareByDescending<KadroSatiri> { it.dk }.thenByDescending { it.oturum }.thenBy { it.ad })
            .take(SINIR)
        val enUzun = birlesik.maxOfOrNull { it.dk } ?: 0
        return birlesik.map { s ->
            val (ad, bilinmiyor) = gorunenAd(s.ad, s.paket)
            KadroOyuncusu(
                paket = s.paket,
                ad = ad,
                adBilinmiyor = bilinmiyor,
                grup = grup(s.grup, tur(s.paket)),
                dk = s.dk,
                oturum = s.oturum,
                oran = oran(s.dk, enUzun),
            )
        }
    }

    /** Çubuğun boyu: süre / en uzun (0..1). */
    fun oran(dk: Int, enUzun: Int): Float = if (enUzun <= 0) 0f else (dk.toFloat() / enUzun).coerceIn(0f, 1f)

    /**
     * Halka grubu. Motor türü biliniyorsa halkanın eşlemesi ([HalkaEsleyici.grup]; ör. tarayıcı "Oku ve üret"),
     * yoksa modelin grubu. İkisinin ayrıştığı tek yer tarayıcı: model onu "Diğer"e koyuyor, halka "Oku"ya.
     */
    fun grup(model: KulisGrubu, tur: UygulamaTuru?): HalkaGrubu = if (tur != null) HalkaEsleyici.grup(tur) else when (model) {
        KulisGrubu.SOSYAL -> HalkaGrubu.SOSYAL
        KulisGrubu.IZLE -> HalkaGrubu.IZLE
        KulisGrubu.OKU -> HalkaGrubu.OKU
        KulisGrubu.DIGER -> HalkaGrubu.DIGER
    }

    /**
     * Görünen ad ve adın bilinip bilinmediği. Motor adı bulamazsa (paket kaldırılmış ya da Android 11+ paket
     * görünürlüğü) ad olarak paket adını verir; o zaman paket adından okunur bir tahmin ([paketAdindan]).
     */
    fun gorunenAd(ad: String, paket: String): Pair<String, Boolean> {
        val temiz = ad.replace('\n', ' ').trim()
        return if (temiz.isEmpty() || temiz == paket) paketAdindan(paket) to true else temiz to false
    }

    private val ALAN = setOf(
        "com", "org", "net", "io", "co", "me", "tv", "de", "uk", "us", "fr", "tr", "ru", "cn", "jp", "kr", "in",
        "br", "info", "biz", "edu", "gov", "eu",
    )
    private val DOLGU = setOf(
        "android", "app", "apps", "mobile", "client", "droid", "main", "lite", "free", "full", "prod", "release",
        "phone", "launcher",
    )
    private val CATI = setOf(
        "google", "samsung", "sec", "microsoft", "huawei", "xiaomi", "miui", "oneplus", "oppo", "vivo", "motorola",
        "sony", "lge", "htc", "asus", "amazon", "apple", "meta",
    )

    /**
     * Paket adından okunur ad: alan öneki ("com") ve dolgu parçalar ("android", "app") atılır; kalan ilk parça
     * markadır ("com.instagram.android" → "Instagram"); ilk parça bir çatı şirketiyse son parça
     * ("com.google.android.youtube" → "Youtube"). Hiçbir şey kalmazsa paket adının kendisi.
     */
    fun paketAdindan(paket: String): String {
        var p = paket.split('.').map { it.trim() }.filter { it.isNotEmpty() }
        if (p.size > 1 && p.first().lowercase(Locale.ROOT) in ALAN) p = p.drop(1)
        val anlamli = p.filter { it.lowercase(Locale.ROOT) !in DOLGU && it.any(Char::isLetter) }
        if (anlamli.isEmpty()) return paket
        val secilen = if (anlamli.size > 1 && anlamli.first().lowercase(Locale.ROOT) in CATI) anlamli.last() else anlamli.first()
        return secilen.replace('_', ' ').replaceFirstChar { it.titlecase(Locale.ROOT) }
    }

    // ---- Giriş çizelgesi (§8.2 "görünür olunca"; koçan sayacıyla aynı dil) -----------------------------------------

    /** Sıralar arası kademe (koçanlar arası 60 ms ile aynı). */
    const val KADEME_MS = 60

    /** Satırın belirmesi: saydamlık 0 → 1 ve 8 dp yükselme (`yumusak` 360, başlık cümlesininki gibi). */
    const val SATIR_MS = 360

    /** Çubuk satırın belirmesinden bu kadar sonra mürekkeplenmeye başlar. */
    const val CUBUK_GECIKME_MS = 120

    /** Çubuğun 0'dan boyuna uzaması (`sayac` 700). */
    const val CUBUK_MS = 700

    /** Kâğıt yerine oturmadan (giriş çizelgesinde) kadro oynamaz. */
    const val KAGIT_OTURDU_MS = 600L

    /** [sira]'daki öğenin (0 özet, 1.. satırlar) belirme ilerlemesi, [t] girişin başından ms. */
    fun satirIlerlemesi(t: Float, sira: Int): Float =
        SahneHareket.YUMUSAK.transform(((t - sira * KADEME_MS) / SATIR_MS).coerceIn(0f, 1f))

    /** [sira]'daki satırın çubuğunun ilerlemesi (0..1). */
    fun cubukIlerlemesi(t: Float, sira: Int): Float =
        SahneHareket.YUMUSAK.transform(((t - sira * KADEME_MS - CUBUK_GECIKME_MS) / CUBUK_MS).coerceIn(0f, 1f))

    /** [satir] satırlı kadronun girişinin bütün süresi (ms). */
    fun girisSuresi(satir: Int): Int = maxOf(satir, 1) * KADEME_MS + CUBUK_GECIKME_MS + CUBUK_MS
}
