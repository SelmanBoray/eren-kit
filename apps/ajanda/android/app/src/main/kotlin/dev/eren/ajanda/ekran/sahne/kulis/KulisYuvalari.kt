package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk

/**
 * Bir bölüm yuvası: iskeletin, henüz yazılmamış bölümler için açık bıraktığı yer. Bölüm kendi başlığını
 * ([KulisBolumBasligi]) ve içeriğini çizer; gösterecek bir şey yoksa (ör. hiç rekor yok, §5.9) hiçbir şey çizmez.
 * Bölümler arası 40 dp'yi (§5.1) iskelet koyar, yalnız yuva bir şey çizdiyse (yüksekliği sıfır değilse). Yan
 * boşluk (20 dp) iskeletindir; yuva kâğıdın iç genişliğini alır.
 */
typealias KulisYuvasi = @Composable (KulisYuvaBaglami) -> Unit

/**
 * Hikâyeden (ya da plan satırından) halkaya atlama isteği (§7.1, §8.4). [dakika] gece yarısından (duvar saati);
 * [sira] her istekte artar: aynı dakikaya ikinci dokunuş da yeni istektir (`LaunchedEffect(atlama)`).
 */
@Immutable
data class AnAtlama(val dakika: Int, val sira: Int)

/**
 * Yuvanın gördüğü her şey.
 * @property gun bu sayfanın günü; motorun ham görünümü [KulisGunu.gorunum]'de (halka girdisi buradan kurulur).
 * @property girisOynasin bu sayfa Kulis'in açıldığı sayfadır ve giriş hareketi oynuyor (§8.2): halka süpürülsün,
 *   koçanlar saysın. Gün değiştirince açılan sayfalarda, oturumda ikinci açılışta (10 dk) ve "hareketi azalt"ta
 *   yanlıştır: her şey son hâlinde çizilir (§8.8, §9).
 * @property girisSaati girişin başından bu yana geçen ms (§8.2 çizelgesi: halka 420'de, tutamak 1320'de); giriş
 *   oynamıyorsa çok büyük bir değer. Okunduğu yer (yerleşim ya da çizim) kare kare güncellenir.
 * @property atlama halkanın gitmesi istenen an (yalnız halka yuvası kullanır); iskelet önce sayfayı halkayı
 *   ortalayacak biçimde kaydırır, sonra bunu verir.
 * @property anaAtla bölümden halkaya atlama (plan satırına dokunma, §7.1): iskelet kaydırır ve [atlama]'yı yayar.
 * @property kaynaklaraGit sayfayı Kulisin kaynakları bölümüne kaydırır (izin yok koçanı, izin notu).
 * @property katmanAc tam ekran bir katmanı açar ([KulisYuvalari.ustKatman]; ör. "afis", "dokum").
 */
@Stable
class KulisYuvaBaglami(
    val gun: KulisGunu,
    val sayfalar: KulisSayfalari,
    val girisOynasin: Boolean,
    val girisSaati: () -> Long,
    val atlama: AnAtlama?,
    val anaAtla: (dakika: Int) -> Unit,
    val kaynaklaraGit: () -> Unit,
    val katmanAc: (anahtar: String) -> Unit,
)

/**
 * Üst katman yuvasının gördüğü: bütün Kulis'in (üst çubuk dahil) üstünde, tam ekran (tam ekran afiş §5.10, gün dökümü
 * alt sayfası §5.4). [acikKatman] `null` iken katman kapalıdır; geri tuşu açık katmanı kapatır.
 */
@Stable
class KulisUstBaglami(
    val gun: KulisGunu,
    val sayfalar: KulisSayfalari,
    val acikKatman: String?,
    val katmanKapat: () -> Unit,
    /** Katmanı kapatıp açık sayfayı kaynaklar bölümüne kaydırır (Ezber sayfasının "Kaynaklar"ı). */
    val kaynaklaraGit: () -> Unit = {},
)

/**
 * Bölümlerin yuvaları, iskeletteki sırasıyla (§5.1). Her biri `null` iken o bölüm yoktur. Bağlamak için yalnız kendi
 * dosyanı yaz ve uygulamanın yuvalarına ([varsayilanKulisYuvalari]) tek satır ekle:
 *
 * ```
 * kocanlar = { dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanlarBolumu(it) },
 * ```
 *
 * - [halka] (§5.4): okuma alanı, halka, lejant, "Gün dökümünü oku" ([GunHalkasiYuvasi]). Halkanın üstündeki yatay
 *   sürükleme halkaya aittir: `pointerInput` olayı tüketmezse pager kayar (§7.2). İzin yokken notu halkanın alt
 *   yarısına halka kendisi bindirir (halka yuvası yoksa iskelet yerine notu koyar). Hikâyeden gelen istek
 *   [KulisYuvaBaglami.atlama]'dadır.
 * - [kocanlar] (§5.5): 2 × 2 koçan ([KocanKenari] hazır). Sayılar [KulisGunu.kocanlar]'da.
 * - [planVeGercek] (§5.6): satıra dokununca [KulisYuvaBaglami.anaAtla]. Model [KulisGunu.plan].
 * - [kadro] (§5.7): izin yokken iskelet bu yuvayı çağırmaz, yerine izin notunu koyar. Model [KulisGunu.kadro].
 *   Seçili uygulama kadro ile halka arasında `kadro.LocalKadroVurgusu`'ndan geçer; iskelet her Kulis açılışına
 *   kendi tutucusunu verir.
 * - [suflorunNotlari] (§5.8): [KulisSayfalari.ogrenme] doluyken iskelet bu yuvayı çağırmaz, öğreniyor kartını
 *   (§6) kendisi çizer. Model [KulisSayfalari.icgoruler].
 * - [rekorlar] (§5.9): [Damga] hazır. Bugün kırılanlar [KulisGunu.rekorlar].
 * - [afisKarti] (§5.10): iskelet kartın yerini seçer ([AfisOzeti.ustte]: başın hemen altı ya da en alt); tam ekran
 *   afiş [ustKatman]'da, `katmanAc("afis")` ile.
 * - [kaynaklar] (§5.11): üst çubuğun "Kaynaklar" düğmesi buraya kaydırır. Dış dünyaya `kaynak.LocalKaynakKapisi`'ndan
 *   çıkar; [KulisEkrani] kapıyı verir ve kapının `kulisiYenile`'si Kulis'in tek yenileme yoluna bağlıdır. Bu yuva
 *   yokken "İzin ver" (halka notu, koçan) doğrudan telefon kullanımı iznini ister.
 * - [ustKatman]: tam ekran katmanlar ([KulisUstBaglami]).
 * - [repertuvar] (KULIS-KAYNAKLAR.md §7.4): Kadro'dan sonra çizilir; günün izlenenleri ve dinlenenleri. Model
 *   [KulisGunu.repertuvar]; boşken bölüm hiçbir şey çizmez (çalan medya kaynağı çalışmıyorken sayfa eskisiyle aynıdır).
 */
@Immutable
data class KulisYuvalari(
    val halka: KulisYuvasi? = null,
    val kocanlar: KulisYuvasi? = null,
    val planVeGercek: KulisYuvasi? = null,
    val kadro: KulisYuvasi? = null,
    val suflorunNotlari: KulisYuvasi? = null,
    val rekorlar: KulisYuvasi? = null,
    val afisKarti: KulisYuvasi? = null,
    val kaynaklar: KulisYuvasi? = null,
    val ustKatman: (@Composable (KulisUstBaglami) -> Unit)? = null,
    val repertuvar: KulisYuvasi? = null,
    /** Ezber kartı (EZBER.md §8.1): Suflörün notlarından (ya da öğreniyor kartından) sonra, Rekorlar'dan önce. */
    val ezber: KulisYuvasi? = null,
    /**
     * Bilgisayarda siteler ve aramalar (EZBER.md §3.4): Repertuvar'dan sonra, kendi yuvasında (bir yuvaya iki bölüm
     * konmaz). Gösterecek bir şey yoksa hiçbir şey çizmez.
     */
    val pcSiteleri: KulisYuvasi? = null,
)

/** Bölüm başlığı (`kulisBolum`, mürekkep, TalkBack başlığı) ve altında 12 dp (§5.1). Bölümler bununla başlar. */
@Composable
fun KulisBolumBasligi(metin: String, modifier: Modifier = Modifier) {
    Metin(
        metin,
        modifier.fillMaxWidth().semantics { heading() },
        stil = Sahne.kulisYazi.kulisBolum,
        renk = Sahne.kulisRenk.murekkep,
    )
    Spacer(Modifier.height(12.dp))
}

/** Başlıklı bölüm: başlık ve altında içerik. */
@Composable
fun KulisBolumu(baslik: String, modifier: Modifier = Modifier, icerik: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        KulisBolumBasligi(baslik)
        icerik()
    }
}
