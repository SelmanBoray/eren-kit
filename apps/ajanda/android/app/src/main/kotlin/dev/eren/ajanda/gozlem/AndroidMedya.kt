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
 * Akış: bağlanınca etkin oturumlar dinlenir; her denetleyicinin durum ve meta veri değişimi [MedyaIzleyici]'ye
 * verilir, çıkan olaylar gözlemin tek arka iş parçacığında motora yazılır ([GozlemMotoru.medyaOlaylari]). Bir şey
 * çalarken dakikada bir "hâlâ bağlıyım" yoklaması gider: süreç öldürülürse kapsam en çok bir dakika eksik kalır
 * (dinleyicinin ölümü kendi başına fark edilemez; kapsam yalnız yaşadığı kanıtlanan ana dek uzar).
 */
class MedyaDinleyici : NotificationListenerService() {
    private class Izlenen(val denetleyici: MediaController, val cagri: MediaController.Callback)

    private val ana = Handler(Looper.getMainLooper())
    private val izlenenler = HashMap<MediaSession.Token, Izlenen>()
    private var yonetici: MediaSessionManager? = null
    private var izleyici: MedyaIzleyici? = null
    private var bagliBeriMs = 0L

    private val etkinlerDinleyicisi = MediaSessionManager.OnActiveSessionsChangedListener { liste -> etkinler(liste.orEmpty()) }

    private val nabiz = object : Runnable {
        override fun run() {
            // Çalan kaldıysa [yaz] bir sonrakini kurar.
            if (izleyici?.calanVar == true) yaz(emptyList())
        }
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
        if (izleyici != null) return
        val simdi = System.currentTimeMillis()
        bagliBeriMs = simdi
        val sira = AtomicLong()
        izleyici = MedyaIzleyici { "$simdi-${sira.incrementAndGet()}" }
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
        yaz(emptyList())
    }

    private fun kop() {
        val i = izleyici ?: return
        val simdi = System.currentTimeMillis()
        ana.removeCallbacks(nabiz)
        try {
            yonetici?.removeOnActiveSessionsChangedListener(etkinlerDinleyicisi)
        } catch (e: Exception) {
            // zaten kopmuş
        }
        for (z in izlenenler.values) birak(z)
        izlenenler.clear()
        // Süren oturumlar kopma anında biter; kapsam da o ana uzar (son yoklama).
        yaz(i.hepsiBitti(simdi))
        izleyici = null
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

    /** Etkin oturum listesi değişti: gidenler biter, gelenler izlenir, kalanların hali yeniden okunur. */
    private fun etkinler(liste: List<MediaController>) {
        val i = izleyici ?: return
        val simdi = System.currentTimeMillis()
        val olaylar = ArrayList<MedyaOlayi>()
        val gelen = liste.filter { it.packageName != packageName }.associateBy { it.sessionToken }
        val giden = izlenenler.keys.filter { it !in gelen }
        for (t in giden) {
            izlenenler.remove(t)?.let { birak(it) }
            olaylar += i.yokOldu(simdi, t)
        }
        for ((t, d) in gelen) {
            if (t !in izlenenler) {
                val cagri = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) = degisti(t)
                    override fun onMetadataChanged(metadata: MediaMetadata?) = degisti(t)
                    override fun onSessionDestroyed() = yokOldu(t)
                }
                try {
                    d.registerCallback(cagri, ana)
                    izlenenler[t] = Izlenen(d, cagri)
                } catch (e: Exception) {
                    continue
                }
            }
            olaylar += i.gor(simdi, t, ani(izlenenler[t]?.denetleyici ?: d))
        }
        yaz(olaylar)
    }

    private fun degisti(t: MediaSession.Token) {
        val i = izleyici ?: return
        val z = izlenenler[t] ?: return
        yaz(i.gor(System.currentTimeMillis(), t, ani(z.denetleyici)))
    }

    private fun yokOldu(t: MediaSession.Token) {
        val i = izleyici ?: return
        izlenenler.remove(t)?.let { birak(it) }
        yaz(i.yokOldu(System.currentTimeMillis(), t))
    }

    /**
     * Bir kaynak açılıp kapandı: süren oturumlar kapatılıp baştan gösterilir. Kaynak kapalıyken yazılmayan
     * "başladı"lar böylece yeniden açılınca yazılır (kapalıyken gelen olayları motor zaten yazmaz).
     */
    private fun yenidenEsle() {
        val i = izleyici ?: return
        val simdi = System.currentTimeMillis()
        yaz(i.hepsiBitti(simdi) + izlenenler.entries.flatMap { (t, z) -> i.gor(simdi, t, ani(z.denetleyici)) })
    }

    /** Denetleyicinin o anki hali. Yalnız metin ve uzunluk okunur; görsel alanlarına dokunulmaz. */
    private fun ani(d: MediaController): MedyaAni {
        val durum = try {
            d.playbackState?.state
        } catch (e: Exception) {
            null
        }
        val m = try {
            d.metadata
        } catch (e: Exception) {
            null
        }
        fun metin(vararg anahtarlar: String): String? = anahtarlar.firstNotNullOfOrNull { a ->
            try {
                m?.getString(a)?.takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                null
            }
        }
        val sure = try {
            m?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 }
        } catch (e: Exception) {
            null
        }
        return MedyaAni(
            paket = d.packageName,
            caliyor = durum == PlaybackState.STATE_PLAYING,
            baslik = metin(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            sanatci = metin(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            icerikSureMs = sure,
        )
    }

    /** Olayları (boşsa yalnız yoklamayı) gözlemin arka iş parçacığında motora yazar; sıra korunur. */
    private fun yaz(olaylar: List<MedyaOlayi>) {
        val u = applicationContext
        val bagli = bagliBeriMs
        Gozlem.yurutucu.execute {
            try {
                Gozlem.motor(u).medyaOlaylari(olaylar, bagli)
            } catch (e: Exception) {
                Log.w(ETIKET, "medya yazılamadı (${e.javaClass.simpleName})")
            }
        }
        if (izleyici?.calanVar == true) {
            ana.removeCallbacks(nabiz)
            ana.postDelayed(nabiz, NABIZ_MS)
        }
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

    /** Kaynak açılıp kapandı: dinleyici bağlıysa süren oturumları baştan göstersin. */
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

    override fun uygulama(paket: String): UygulamaBilgisi? = uygulamalar.uygulama(paket)
}
