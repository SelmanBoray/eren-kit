package dev.eren.ajanda.gozlem

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import java.util.concurrent.atomic.AtomicLong

/**
 * Çalan medyanın dinleyicisi (KULIS-KAYNAKLAR.md §4.1). Android, başka uygulamaların medya oturumlarını yalnız
 * bildirim erişimi verilmiş bir bileşene gösterir (`MediaSessionManager.getActiveSessions`); bu servis **yalnız bunun
 * için** vardır.
 *
 * Bildirimler okunmaz: bildirim geri çağrılarının (`onNotificationPosted`, `onNotificationRemoved`, sıralama ve kanal
 * çağrıları) hiçbiri burada tanımlı değildir (taban sınıftaki boş halleri çalışır), etkin bildirimler hiç sorulmaz ve
 * manifestte bütün bildirim türleri kapatılmıştır (Android 12+: sistem bu servise bildirim yollamaz). `MedyaDinleyiciTest`
 * bunu sabitler. Bu dosyaya bildirim okuyan tek satır eklenmez.
 *
 * Okunan: denetleyicinin paketi, oynatma durumu (çalıyor mu), başlık, sanatçı ya da kanal, içeriğin uzunluğu.
 * Okunmayan: kapak görseli, oynatma konumu, kuyruk, ek alanlar.
 *
 * Akış: bağlanınca etkin oturumlar dinlenir; her denetleyicinin durum ve meta veri değişimi [MedyaAkisi]'na
 * verilir, çıkan olaylar gözlemin tek arka iş parçacığında motora yazılır ([GozlemMotoru.medyaOlaylari]). Bir şey
 * çalarken dakikada bir "hâlâ bağlıyım" yoklaması gider: süreç öldürülürse kapsam en çok bir dakika eksik kalır
 * (dinleyicinin ölümü kendi başına fark edilemez; kapsam yalnız yaşadığı kanıtlanan ana dek uzar).
 *
 * Maliyet: geri çağrılar çok sık gelebilir (bazı uygulamalar oynatma durumunu saniyede bir yayınlar). Olay çıkarmayan
 * çağrı hiçbir şey yazmaz ve iş kuyruğuna girmez ([MedyaAkisi]); durum ve meta veri **geri çağrının verdiği nesneden**
 * okunur, sistemden yeniden sorulmaz (meta veri kapak görseliyle birlikte taşınır: her çağrıda yeniden çekmek ana iş
 * parçacığında pahalıdır). Bir denetleyicinin tam hali yalnız ilk görüldüğünde bir kez sorulur.
 */
class MedyaDinleyici : NotificationListenerService() {
    private class Izlenen(val denetleyici: MediaController, val cagri: MediaController.Callback)

    private val ana = Handler(Looper.getMainLooper())
    private val izlenenler = HashMap<MediaSession.Token, Izlenen>()
    private var yonetici: MediaSessionManager? = null
    private var akis: MedyaAkisi? = null
    private var bagliBeriMs = 0L

    private val etkinlerDinleyicisi = MediaSessionManager.OnActiveSessionsChangedListener { liste -> etkinler(liste.orEmpty()) }

    private val nabiz = Runnable {
        // Çalan kaldıysa [gonder] bir sonrakini kurar.
        val a = akis
        if (a != null && a.calanVar) a.yokla()
    }

    override fun onListenerConnected() {
        baglan()
    }

    override fun onListenerDisconnected() {
        kop()
    }

    override fun onDestroy() {
        kop()
        super.onDestroy()
    }

    private fun bilesen() = ComponentName(this, MedyaDinleyici::class.java)

    private fun baglan() {
        if (akis != null) return
        val simdi = System.currentTimeMillis()
        bagliBeriMs = simdi
        val sira = AtomicLong()
        val a = MedyaAkisi({ "$simdi-${sira.incrementAndGet()}" }, ::gonder)
        akis = a
        MedyaBaglantisi.baglandi(simdi) { ana.post { yenidenEsle() } }
        try {
            val y = getSystemService(MediaSessionManager::class.java)
            yonetici = y
            y?.addOnActiveSessionsChangedListener(etkinlerDinleyicisi, bilesen(), ana)
            etkinler(y?.getActiveSessions(bilesen()).orEmpty())
        } catch (e: Exception) {
            // İzin o an geri alınmış olabilir (SecurityException): bağlı ama kör; sistem birazdan koparır.
            Log.w(ETIKET, "medya oturumları okunamadı (${e.javaClass.simpleName})")
        }
        // İlk yoklama: kapsam bağlantı anından başlar (hiçbir şey çalmıyor olsa da).
        a.yokla()
    }

    private fun kop() {
        val a = akis ?: return
        val simdi = System.currentTimeMillis()
        try {
            yonetici?.removeOnActiveSessionsChangedListener(etkinlerDinleyicisi)
        } catch (e: Exception) {
            // zaten kopmuş
        }
        for (z in izlenenler.values) birak(z)
        izlenenler.clear()
        // Süren oturumlar kopma anında biter; kapsam da o ana uzar (son yoklama).
        a.kop(simdi)
        ana.removeCallbacks(nabiz)
        akis = null
        yonetici = null
        MedyaBaglantisi.koptu()
    }

    private fun birak(z: Izlenen) {
        try {
            z.denetleyici.unregisterCallback(z.cagri)
        } catch (e: Exception) {
            // denetleyici çoktan gitmiş
        }
    }

    /**
     * Etkin oturum listesi değişti: gidenler biter, gelenler izlenir. Yeni gelenin tam hali bir kez sorulur; zaten
     * izlenenin yalnız oynatma durumu yeniden sorulur (ucuz; kaçmış bir geri çağrıya karşı), meta verisi sorulmaz.
     */
    private fun etkinler(liste: List<MediaController>) {
        val a = akis ?: return
        val simdi = System.currentTimeMillis()
        val gelen = liste.filter { it.packageName != packageName }.associateBy { it.sessionToken }
        val giden = izlenenler.keys.filter { it !in gelen }
        for (t in giden) {
            izlenenler.remove(t)?.let { birak(it) }
            a.yokOldu(simdi, t)
        }
        for ((t, d) in gelen) {
            val izlenen = izlenenler[t]
            if (izlenen != null) {
                a.durum(simdi, t, caliyor(durumu(izlenen.denetleyici)))
                continue
            }
            val cagri = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = durumDegisti(t, state)
                override fun onMetadataChanged(metadata: MediaMetadata?) = metaDegisti(t, metadata)
                override fun onSessionDestroyed() = yokOldu(t)
            }
            try {
                d.registerCallback(cagri, ana)
                izlenenler[t] = Izlenen(d, cagri)
            } catch (e: Exception) {
                continue
            }
            val m = try {
                d.metadata
            } catch (e: Exception) {
                null
            }
            a.gor(simdi, t, MedyaAni(d.packageName, caliyor(durumu(d)), baslik(m), sanatci(m), sure(m)))
        }
    }

    /** Oynatma durumu değişti: [state] geri çağrının verdiği nesnedir; meta veri yeniden sorulmaz. */
    private fun durumDegisti(t: MediaSession.Token, state: PlaybackState?) {
        val a = akis ?: return
        if (t !in izlenenler) return
        a.durum(System.currentTimeMillis(), t, caliyor(state))
    }

    /** Meta veri değişti: [metadata] geri çağrının verdiği nesnedir; yalnız metin ve uzunluk okunur. */
    private fun metaDegisti(t: MediaSession.Token, metadata: MediaMetadata?) {
        val a = akis ?: return
        if (t !in izlenenler) return
        a.ad(System.currentTimeMillis(), t, baslik(metadata), sanatci(metadata), sure(metadata))
    }

    private fun yokOldu(t: MediaSession.Token) {
        val a = akis ?: return
        izlenenler.remove(t)?.let { birak(it) }
        a.yokOldu(System.currentTimeMillis(), t)
    }

    /**
     * Kaynak yeniden açıldı ya da verisi silindi ([MedyaOkuyucu.yenidenEsle]): süren oturumlar kapatılıp bilinen son
     * hallerinden baştan gösterilir. Kapalıyken yazılmayan ya da silinen "başladı"lar böylece yeniden yazılır.
     */
    private fun yenidenEsle() {
        akis?.yenidenGoster(System.currentTimeMillis())
    }

    private fun durumu(d: MediaController): PlaybackState? = try {
        d.playbackState
    } catch (e: Exception) {
        null
    }

    private fun caliyor(durum: PlaybackState?): Boolean = durum?.state == PlaybackState.STATE_PLAYING

    // Meta veriden yalnız metin ve uzunluk okunur; görsel alanlarına dokunulmaz.

    private fun metin(m: MediaMetadata?, vararg anahtarlar: String): String? = anahtarlar.firstNotNullOfOrNull { a ->
        try {
            m?.getString(a)?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private fun baslik(m: MediaMetadata?): String? = metin(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

    private fun sanatci(m: MediaMetadata?): String? =
        metin(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)

    private fun sure(m: MediaMetadata?): Long? = try {
        m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 }
    } catch (e: Exception) {
        null
    }

    /**
     * Olayları (boşsa yalnız yoklamayı) gözlemin arka iş parçacığında motora yazar; sıra korunur. Yalnız [MedyaAkisi]
     * çağırır: olaysız geri çağrı buraya hiç gelmez. Her gönderimden sonra, bir şey çalıyorsa, sonraki yoklama
     * [NABIZ_MS] sonraya kurulur.
     */
    private fun gonder(olaylar: List<MedyaOlayi>) {
        val u = applicationContext
        val bagli = bagliBeriMs
        Gozlem.yurutucu.execute {
            try {
                Gozlem.motor(u).medyaOlaylari(olaylar, bagli)
            } catch (e: Exception) {
                Log.w(ETIKET, "medya yazılamadı (${e.javaClass.simpleName})")
            }
        }
        ana.removeCallbacks(nabiz)
        if (akis?.calanVar == true) ana.postDelayed(nabiz, NABIZ_MS)
    }

    companion object {
        private const val ETIKET = "AjandaGozlem"

        /** Bir şey çalarken yoklama aralığı: süreç ölürse kapsam en çok bu kadar eksik kalır. */
        const val NABIZ_MS = 60_000L
    }
}

/**
 * Dinleyicinin süreç içindeki bağlantı durumu ([MedyaDinleyici] yazar, [AndroidMedyaOkuyucu] okur). Süreç ölünce
 * sıfırlanır: yeni süreçte dinleyici yeniden bağlanana dek "bağlı değil"dir.
 */
internal object MedyaBaglantisi {
    @Volatile
    private var bagliBeriMs: Long? = null

    @Volatile
    private var esle: (() -> Unit)? = null

    fun baglandi(ms: Long, yenidenEsle: () -> Unit) {
        esle = yenidenEsle
        bagliBeriMs = ms
    }

    fun koptu() {
        bagliBeriMs = null
        esle = null
    }

    fun bagliBeri(): Long? = bagliBeriMs

    /** Kaynak yeniden açıldı ya da verisi silindi: dinleyici bağlıysa süren oturumları baştan göstersin. */
    fun yenidenEsle() {
        esle?.invoke()
    }
}

/** [MedyaOkuyucu]'nun cihazdaki gerçeği: bildirim erişimi ayarı ve [MedyaDinleyici]'nin bağlantısı. */
internal class AndroidMedyaOkuyucu(private val context: Context) : MedyaOkuyucu {
    private val bilesen = ComponentName(context, MedyaDinleyici::class.java)
    private val uygulamalar = AndroidKullanimOkuyucu(context)

    override fun izin(): IzinDurumu {
        val verildi = try {
            if (Build.VERSION.SDK_INT >= 27) {
                context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(bilesen) == true
            } else {
                // Android 8.0: etkin dinleyiciler ayarda iki nokta ile ayrılmış bileşen adlarıdır.
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
                    .split(':').any { ComponentName.unflattenFromString(it) == bilesen }
            }
        } catch (e: Exception) {
            false
        }
        return if (verildi) IzinDurumu.VAR else IzinDurumu.YOK
    }

    override fun bagliBeri(): Long? = MedyaBaglantisi.bagliBeri()

    override fun yenidenBagla() {
        try {
            NotificationListenerService.requestRebind(bilesen)
        } catch (e: Exception) {
            // sistem reddetti; bir sonraki yoklama yeniden dener
        }
    }

    override fun yenidenEsle() = MedyaBaglantisi.yenidenEsle()

    override fun uygulama(paket: String): UygulamaBilgisi? = uygulamalar.uygulama(paket)
}
