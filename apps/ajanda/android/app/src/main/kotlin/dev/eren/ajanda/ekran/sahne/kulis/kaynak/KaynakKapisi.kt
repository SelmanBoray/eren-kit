package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.gozlem.Kaynak

/**
 * Kulisin kaynakları bölümünün dış dünyaya açılan tek kapısı (KULIS.md §5.11): izin sorgusu, izin isteme, ayar ekranı,
 * kaynağı açıp kapama, geçmişi silme ve Kulis'i yeniden okutma. Bölüm yalnız bunu tanır; testte sahtesi
 * ([LocalKaynakKapisi]), uygulamada [rememberAndroidKaynakKapisi] verilir.
 *
 * Veri cihazdan çıkmaz: hiçbir yöntem ağa, eşitlemeye ya da dışa aktarmaya dokunmaz.
 */
@Stable
interface KaynakKapisi {
    /**
     * Kaynakların şimdiki hâli, cihaza yeniden sorularak (motorun `kaynaklar()`'ı; izin durumu dahil). Bölüm bunu
     * ayar ekranından ya da izin penceresinden dönünce (`ON_RESUME`, araya duraklama girdiyse) ve her eylemden sonra
     * çağırır; açılışta çağırmaz (o an modelin [KulisKaynaklari]'ı tazedir). Okunamazsa `null`: bölüm eldekini korur.
     */
    suspend fun oku(): KulisKaynaklari?

    /**
     * Çalışma zamanı izni (adım, `ACTIVITY_RECOGNITION`) daha önce reddedildi ve sistem penceresi bir daha
     * gösterilmeyecek ya da gösterilmesi beklenmiyor: bölüm "İzin ver" yerine "Ayarları aç" der. Ucuz ve eşzamanlı
     * olmalı (açılışta ve her dönüşte okunur).
     */
    fun izinReddedildi(kaynak: Kaynak): Boolean

    /**
     * Kaynağın çalışma zamanı iznini sistem penceresiyle ister; pencerenin sonucunu döner (`true`: verildi). İzin
     * gerekmiyorsa (Android 9 ve altı) hemen `true`.
     */
    suspend fun izinIste(kaynak: Kaynak): Boolean

    /**
     * Kaynağın sistem ayarını açar: telefon kullanımında "Kullanım erişimi" sayfası
     * (`Settings.ACTION_USAGE_ACCESS_SETTINGS`), çalan medyada "Bildirim erişimi" sayfası
     * (`Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`), adımda uygulamanın ayrıntı sayfası (izinler oradan verilir ve
     * geri alınır). Açılamadıysa `false`.
     */
    fun ayarlariAc(kaynak: Kaynak): Boolean

    /** Kaynağı açar ya da kapatır (motorun `kaynagiAc`'ı). Kapalı kaynak toplanmaz; verisi silinene dek durur. */
    suspend fun acKapat(kaynak: Kaynak, acik: Boolean)

    /**
     * Çalan medyanın ikinci anahtarı: video ve müzik adları saklansın mı (motorun `medyaAdlariniSakla`'sı). Kapatmak
     * saklanmış adları silmez.
     */
    suspend fun medyaAdlariniSakla(sakla: Boolean) {}

    /**
     * Bu kurulumda Android'in "kısıtlı ayar" engeli çıkabilir mi (Android 13+ ve uygulama mağaza dışından kurulmuş):
     * çalan medya satırı o zaman ikinci adımı da anlatır. Ucuz ve eşzamanlı olmalı.
     */
    fun kisitliAyarOlabilir(): Boolean = false

    /** Uygulamanın sistemdeki bilgi sayfasını açar ("Kısıtlı ayarlara izin ver" oradaki üç nokta menüsündedir). */
    fun uygulamaBilgisiniAc(): Boolean = false

    /**
     * Kulis'in topladığı bütün geçmişi siler, geri dönüşsüz: motorun bütün kaynaklarının verisi (`kaynagiSil`) ve
     * bölümlerin yerel tercihleri (`kulis_notlar`, `kulis_damgalar`, `ajanda_kulis`). Ajanda kayıtlarına dokunmaz.
     * Başarısızsa istisna atar.
     */
    suspend fun gecmisiSil()

    /**
     * Kulis'in geri kalanı yeniden okunsun (halka, koçanlar, hikâye): bir izin verildi ya da geri alındı, bir kaynak
     * açıldı/kapandı ya da geçmiş silindi. Ana iş parçacığından çağrılır, hemen döner.
     */
    fun kulisiYenile()

    /**
     * Bilgisayar kaynağının hâli (kanalın durumu; dosya okur, çağıran ana iş parçacığını bekletmez). `null`: bu
     * kapının bilgisayar kaynağı yok ya da okunamadı; bölüm o zaman bilgisayar satırını ve grupları çizmez.
     */
    suspend fun pcDurumu(): PcDurumu? = null

    /**
     * Bilgisayar kaynağını açar ya da kapatır; [basliklar] `null` değilse medya başlıklarının saklanmasını da (istek
     * kuyruğa girer, bilgisayara ilk bağlantıda gider; motorun önbelleği boşaltılır).
     */
    suspend fun pcAyarla(acik: Boolean, basliklar: Boolean? = null) {}

    /** Günün bilgisayar siteleri ve aramaları (`PcSiteleri.kt`); bölüm çizilmeyecekse `null`. */
    suspend fun pcSiteGunu(tarih: java.time.LocalDate): PcSiteGunu? = null

    /** "Siteler ve aramalar" anahtarı (istek kuyruğa girer, bilgisayara ilk bağlantıda gider). */
    suspend fun pcSitelerAyarla(acik: Boolean) {}

    /** Eşleştirme ekranını açar; açamadıysa `false` (bölüm yolu sözle söyler). */
    fun eslestirmeyiAc(): Boolean = false

    /**
     * Bilgisayardan her çekmenin sonucunu dinler (ana iş parçacığında): [dinle] `true` ise yeni kayıt geldi (Kulis
     * yeniden okunmalı), `false` ise yalnız kanalın hâli değişmiş olabilir. Dönen işlev dinlemeyi bırakır.
     */
    fun pcDinle(dinle: (yeniVeri: Boolean) -> Unit): () -> Unit = {}
}

/** Bölümün kapısı; `null` iken bölüm cihazdakini kurar ([rememberAndroidKaynakKapisi], Kulis yenilenmez). */
val LocalKaynakKapisi = staticCompositionLocalOf<KaynakKapisi?> { null }
