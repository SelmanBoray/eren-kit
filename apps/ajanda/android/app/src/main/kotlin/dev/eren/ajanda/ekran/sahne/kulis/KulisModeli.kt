package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.gozlem.Cihaz
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.KaynakDurumu
import dev.eren.ajanda.gozlem.Ogrenme
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.UygulamaTuru
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Kulis'in arayüz modeli (KULIS.md §13 sonundaki öneri, motorun gerçek çıktısına uyarlanmış). Ekran motor
 * sınıflarına doğrudan bağlanmaz: [KulisEsleyici] motorun [dev.eren.ajanda.gozlem.KulisOzeti]'ni ve günlerin
 * [GunGorunumu]'nü bu modele çevirir. Ham görünüm ([KulisGunu.gorunum]) yine de taşınır: gün halkası kendi girdi
 * modelini (`kulis/halka`) ondan kurar.
 *
 * Belgeden sapma: belgede tek `durum` alanı `Ogreniyor`'u da sayar; oysa "öğreniyor" bütün Kulis'in (içgörüler son
 * 90 günden) hâlidir ve "izin yok" ya da "az veri" ile birlikte olabilir. Burada günün durumu [GunDurumu]'dur,
 * öğrenme [KulisSayfalari.ogrenme]'dedir; yükleniyor ve hata da sayfaların üstündeki [KulisHali]'dir.
 */
sealed interface KulisHali {
    /** Veri okunuyor (§6 "Yükleniyor"). */
    data object Yukleniyor : KulisHali

    /** Okuma başarısız (§6 "Hata"). İzin sonradan geri alındıysa hata değil, izinsiz hâl ([GunDurumu.IZIN_YOK]). */
    data class Hata(val tur: HataTuru) : KulisHali

    data class Hazir(val sayfalar: KulisSayfalari) : KulisHali
}

enum class HataTuru {
    /** Kayıtlar okunurken bir sorun çıktı. */
    OKUMA,

    /**
     * Telefon kullanımı verisine ulaşılamadı. [KulisEsleyici] bunu üretmez (izin geri alınınca Kulis izinsiz hâliyle
     * açılır); çizimi durur (§6 metni ve "Ayarları aç").
     */
    IZIN,
}

/** Bir günün Kulis'teki ana hâli (§6). */
enum class GunDurumu {
    /** Normal (§5). */
    DOLU,

    /** Günde 30 dakikadan az ekran verisi ve ikiden az ajanda olayı; ya da günde hiç veri yok. */
    AZ_VERI,

    /** Telefon kullanımı kaynağı çalışmıyor: yalnız ajanda (ve varsa adım, şarj). */
    IZIN_YOK,
}

/** Bir gözlem kaynağının arayüzdeki hâli (koçanda "—", kaynak satırında düğme ya da anahtar). */
enum class KaynakHali {
    /** Açık ve izinli: toplanıyor. */
    ACIK,

    /** Kullanıcının izin vermesi gerekiyor. */
    IZIN_YOK,

    /** İzin var ama kullanıcı kapattı. */
    KAPALI,

    /** Cihazda bu kaynak yok (adım sayacı sensörü gibi). */
    CIHAZDA_YOK,
    ;

    companion object {
        fun durumdan(d: KaynakDurumu?): KaynakHali = when {
            d == null -> IZIN_YOK
            d.izin == IzinDurumu.CIHAZDA_YOK -> CIHAZDA_YOK
            d.izin == IzinDurumu.YOK -> IZIN_YOK
            !d.acik -> KAPALI
            else -> ACIK
        }
    }
}

/**
 * Kulis'in kaynakları (§5.11; çalan medya KULIS-KAYNAKLAR.md §4.1). Ajanda her zaman açıktır; [ham] motorun durumları
 * (ilk veri anı vb.). [medya] [KaynakHali.CIHAZDA_YOK] iken bu yapıda çalan medya kaynağı yoktur: satırı, Repertuvar'ı
 * ve halkadaki izi hiç görünmez.
 */
@Immutable
data class KulisKaynaklari(
    val kullanim: KaynakHali,
    val adim: KaynakHali,
    val sarj: KaynakHali,
    val ham: List<KaynakDurumu>,
    val medya: KaynakHali = KaynakHali.CIHAZDA_YOK,
) {
    companion object {
        /** Motorun kaynak durumlarından ([dev.eren.ajanda.gozlem.GozlemMotoru.kaynaklar]). */
        fun durumlardan(ham: List<KaynakDurumu>): KulisKaynaklari {
            fun hal(k: dev.eren.ajanda.gozlem.Kaynak) = KaynakHali.durumdan(ham.firstOrNull { it.kaynak == k })
            return KulisKaynaklari(
                kullanim = hal(dev.eren.ajanda.gozlem.Kaynak.EKRAN),
                adim = hal(dev.eren.ajanda.gozlem.Kaynak.ADIM),
                sarj = hal(dev.eren.ajanda.gozlem.Kaynak.SARJ),
                ham = ham,
                // Durumu hiç bildirilmemiş medya kaynağı "izin yok" değil, "yok"tur (satırı çizilmez).
                medya = ham.firstOrNull { it.kaynak == dev.eren.ajanda.gozlem.Kaynak.MEDYA }?.let { KaynakHali.durumdan(it) } ?: KaynakHali.CIHAZDA_YOK,
            )
        }
    }
}

/**
 * Pager'ın bütün günleri ve günlerden bağımsız Kulis verisi.
 * @property gunler verisi olan son 14 gün, eskiden yeniye; son öğe her zaman bugündür (veri olmasa da).
 * @property simdi verinin hesaplandığı an (motorun saati).
 * @property ogrenme içgörüler için yeterli gün yoksa dolu (§6 "Öğreniyor"); doluysa Suflörün notları yerine
 *   öğreniyor kartı çizilir.
 * @property gecmis verinin başladığı günden bugüne günlük özetler (koçanın son 7 günü, karşılaştırmalar).
 */
@Immutable
data class KulisSayfalari(
    val simdi: ZonedDateTime,
    val gunler: List<KulisGunu>,
    val kaynaklar: KulisKaynaklari,
    val ogrenme: Ogrenme?,
    val icgoruler: IcgoruDurumu,
    val rekorlar: List<Rekor>,
    val seriler: List<Seri>,
    val hafta: HaftaGorunumu,
    val afis: AfisOzeti?,
    val gecmis: List<GunOzeti>,
) {
    init {
        require(gunler.isNotEmpty()) { "Kulis'te en az bugün olur" }
    }

    val bugun: KulisGunu get() = gunler.last()

    /** [tarih]'in sayfası; yoksa (verisi olmayan geçmiş gün) bugünün sayfası. */
    fun sayfa(tarih: LocalDate?): Int = gunler.indexOfFirst { it.tarih == tarih }.takeIf { it >= 0 } ?: gunler.lastIndex
}

/**
 * Bir günün sayfası.
 * @property baslik günün başlık cümlesi (motorun anlatısından; az veride §6'nın cümlesi).
 * @property gunSuruyor bugün ve saat 19:00'dan önce: başlığın altında "Gün sürüyor; …" (§5.2).
 * @property gorunum motorun ham görünümü (halka, sayılar, plan, anlatı).
 */
@Immutable
data class KulisGunu(
    val tarih: LocalDate,
    val bugunMu: Boolean,
    val durum: GunDurumu,
    val kapanmis: Boolean,
    val baslik: String,
    val gunSuruyor: Boolean,
    val hikaye: Hikaye,
    val kenarNotu: KenarNotu?,
    val gorunum: GunGorunumu,
    val kocanlar: Kocanlar,
    /** Ajanda kaynağı kapalıysa `null`. */
    val plan: List<PlanSatiriModeli>?,
    val kadro: List<KadroSatiri>,
    /** Bu gün kırılan rekorlar (ilk görüşte damgalanır, §5.9). */
    val rekorlar: List<Rekor>,
    /** Sabah telefonun ilk ele alındığı dakika (gece yarısından). */
    val ilkDokunusDk: Int?,
    /** Son ekranın dakikası; gece yarısını aşabilir (> 1440). */
    val sonEkranDk: Int?,
    /**
     * Günün izlenenleri ve dinlenenleri, süreye göre (KULIS-KAYNAKLAR.md §7.4). Çalan medya kaynağı çalışmıyorsa, ad
     * saklama kapalıysa ya da hiç oturum yoksa boş (bölüm görünmez).
     */
    val repertuvar: List<RepertuvarSatiri> = emptyList(),
    /**
     * Çalan medyanın bu gün bilinmediği aralıklar (dinleyici bağlı değildi, kaynak kapalıydı ya da gözlem henüz
     * başlamamıştı), zaman sırasıyla. Doluysa Repertuvar eksik olabilir ve bunu söyler; [repertuvar] boş olsa da bölüm
     * "bilinmiyor" notuyla görünür ("hiçbir şey çalmadı" sanılmasın). Repertuvar'ın görünmediği hâllerde boş.
     */
    val repertuvarBosluklari: List<RepertuvarBoslugu> = emptyList(),
)

/**
 * Repertuvar'ın bilinmeyen bir aralığı; [basDk] ve [bitDk] duvar saati dakikası (gece yarısından; gün sonu 1440).
 * [butunGun]: günün geçen kısmının tamamı bilinmiyor.
 */
@Immutable
data class RepertuvarBoslugu(val basDk: Int, val bitDk: Int, val butunGun: Boolean = false)

/**
 * Repertuvar satırı: gün içinde aynı içeriğin bütün çalınışları tek satırda.
 * @property baslik içeriğin adı; uygulama ad vermiyorsa `null` (satır uygulamanın adıyla görünür).
 * @property sanatci sanatçı ya da kanal; yoksa `null`.
 * @property dk toplam süre (dakika, en az 1).
 * @property kez kaç ayrı oturumda çaldı.
 * @property ilkDk ilk oturumun başladığı gün dakikası (satıra dokununca halka buraya döner).
 */
@Immutable
data class RepertuvarSatiri(
    val baslik: String?,
    val sanatci: String?,
    val uygulama: String,
    val dk: Int,
    val kez: Int,
    val ilkDk: Int,
)

/** Kenar notu (§5.3, §10.4): Kalam, günde en çok bir. [plan] doğruysa mavi kalem, değilse kırmızı. */
@Immutable
data class KenarNotu(val metin: String, val plan: Boolean)

/**
 * Koçanların ham sayıları (§5.5). `null` bilinmiyor (kaynak kapalı ya da izin yok; koçanda "—"). Farklar (haftalık
 * ortalama, dün) [KulisSayfalari.gecmis] ve [KulisSayfalari.hafta]'dan koçanların kendi işi.
 */
@Immutable
data class Kocanlar(
    val ekranDk: Int?,
    val acilis: Int?,
    val adim: Int?,
    val biten: Int?,
    /** Günün planlı işleri. */
    val planli: Int?,
    /** Bu günden başka güne alınan işler (taşınma olayları; gün içi saat kaydırması sayılmaz). */
    val ertelenen: Int?,
    /** Planlı işlerden bitenler ("5/7"nin 5'i; [biten] plan dışında bitenleri de sayar). */
    val planliBiten: Int? = null,
    /** Planlı işlerden açık kalanlar ("2'si yarına kaldı"). */
    val kalan: Int? = null,
    /**
     * [adim] yaklaşık: motorun belirsiz payı ([GunOzeti.adimBelirsiz]: komşu güne ait olabilecek adımlar) günün
     * adımının onda birini aşıyor, yani motor da bu sayıya güvenmiyor ([GunOzeti.adimGuvenilir] yok; gün rekora ve
     * içgörüye girmez). Koçan sayıyı yuvarlar ve "yaklaşık" der.
     */
    val adimYaklasik: Boolean = false,
)

/**
 * Plan ile gerçeğin bir satırı (§5.6). Dakikalar gece yarısından, duvar saatiyle (yaz saati gününde de; ertesi
 * güne taşan bitiş 1440'ı aşar).
 * @property ertelemeSayisi işin başka günlerden bu güne taşınma sayısı (gün içi saat kaydırması sayılmaz).
 * @property tasindigiGunler taşındığı eski günler, eskiden yeniye ("Pazartesi ve çarşambadan taşındı").
 */
@Immutable
data class PlanSatiriModeli(
    val kimlik: String,
    val baslik: String,
    val planDk: Int?,
    val bitisDk: Int?,
    val bitisKesin: Boolean,
    val farkDk: Int?,
    val durum: IsDurumu,
    val ertelemeSayisi: Int,
    val tasindigiGunler: List<LocalDate> = emptyList(),
)

/**
 * Kadro satırı (§5.7). [dk] uygulamanın günlük toplamı; [oturum] halkada çizilen dilimlerinin sayısı (30 sn ve
 * üstü; uygulama içi etkinlik geçişi dilimi bölmez), yani "9 oturum" halkada dokuz dilim demektir.
 */
@Immutable
data class KadroSatiri(
    val paket: String,
    val ad: String,
    val grup: KulisGrubu,
    val dk: Int,
    val oturum: Int,
    /** Satırın cihazı (KULIS-KAYNAKLAR.md §7.3); bilgisayar satırının [paket]'i `PC_PAKET_ONEKI` ile başlar. */
    val cihaz: Cihaz = Cihaz.TELEFON,
)

/**
 * Haftanın afişi kartının özeti (§5.10). Ad ve alt satır motorun hafta adından.
 * @property gorselNo afişin gravürü (`kulis_kapak_<no>`): ISO hafta numarası mod 7 + 1 (§11).
 * @property ustte pazar 19:00'dan pazartesi bitimine kadar kart baş bölümünün hemen altında; öteki günler en altta.
 */
@Immutable
data class AfisOzeti(
    val ad: String,
    val altSatir: String,
    val baslangic: LocalDate,
    val bitis: LocalDate,
    val gorselNo: Int,
    val ustte: Boolean,
)

/**
 * Halka ve kadro grubu (§3.3): sabit sıra, döngüsüz. Eşleme motorun [UygulamaTuru]'ndan (motor Android'in
 * kategorisini zaten kendi türüne çevirir). Halkanın eşlemesiyle (`halka/HalkaEsleyici.grup`) birebir aynıdır:
 * tarayıcı "Oku ve üret"tedir (belge tarayıcıyı anmaz; okuma ağırlıklıdır).
 */
enum class KulisGrubu(val ad: String) {
    SOSYAL("Sosyal ve mesaj"),
    IZLE("İzle ve dinle"),
    OKU("Oku ve üret"),
    DIGER("Diğer"),
    ;

    fun renk(r: KulisRenkleri): Color = when (this) {
        SOSYAL -> r.sosyal
        IZLE -> r.izle
        OKU -> r.oku
        DIGER -> r.diger
    }

    companion object {
        fun turden(t: UygulamaTuru?): KulisGrubu = when (t) {
            UygulamaTuru.SOSYAL, UygulamaTuru.MESAJ, UygulamaTuru.ARAMA -> SOSYAL
            UygulamaTuru.VIDEO, UygulamaTuru.MUZIK, UygulamaTuru.OYUN, UygulamaTuru.FOTOGRAF -> IZLE
            UygulamaTuru.OKUMA, UygulamaTuru.URETKENLIK, UygulamaTuru.HARITA, UygulamaTuru.TARAYICI -> OKU
            else -> DIGER
        }
    }
}
