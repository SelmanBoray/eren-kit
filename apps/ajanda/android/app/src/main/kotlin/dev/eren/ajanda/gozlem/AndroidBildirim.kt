package dev.eren.ajanda.gozlem

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Bildirim sayılarının dinleyicisi ([Kaynak.BILDIRIM]; EZBER.md §3.2). Çalan medyanın dinleyicisinden
 * ([MedyaDinleyici]) ayrı bir bileşendir: kendi izin satırı, kendi testi ([BildirimDinleyiciTest]) vardır;
 * [MedyaDinleyici] bildirimlere bugün de dokunmaz.
 *
 * **Bildirim metni okunmaz.** Bir bildirimden okunanların tamamı:
 * - [StatusBarNotification]'dan: paket, gönderim anı, anahtar (yalnız bellekte, güncellemeyi ayıklamak için),
 *   kullanıcı (iş profili sayılmaz), bildirimin kendisi;
 * - bildirimden yalnız iki alan: `category` ve `flags` (süren, ön plan, grup özeti sayılmaz);
 * - sıralamadan: önem, "konuşma mı" ve sistemin konuşma kısayolu; kısayoldan yalnız kimliği ve kısa adı (konuşmanın
 *   sistemdeki görünen adı: birebirde karşıdakinin, grupta grubun adı).
 *
 * Başlık, metin, ek alanlar (`extras`), ileti listesi, gönderen kişiler, simge, eylemler, görünümler hiç okunmaz.
 * Etkin, ertelenmiş bildirimler sorulmaz; hiçbir bildirim kapatılmaz. `BildirimDinleyiciTest` bunu derlenmiş koddan
 * izin listesiyle sabitler: bu sınıfa yeni bir okuma eklemek o listeyi değiştirmeyi, yani sözü değiştirmeyi gerektirir.
 *
 * Konuşma yalnız sistem bildirimi konuşma saydığında (Android 11+, `Ranking.isConversation` ve kısayolu varsa) vardır;
 * öteki bildirimler yalnız uygulamaya sayılır.
 *
 * Akış: sayılan bildirim [BildirimAni] olarak gözlemin tek arka iş parçacığında motora gider
 * ([GozlemMotoru.bildirimler]); bağlanınca ve koparken boş bir yoklama gider (kapsam). Maliyet: süzülen bildirim hiçbir
 * şey yazmaz; sayılan bildirim bir satır ekler ve kapsamı uzatır.
 */
class BildirimDinleyici : NotificationListenerService() {
    private val tekil = BildirimTekillestirici()

    @Volatile
    private var bagliBeriMs = 0L

    @Volatile
    private var bagli = false

    override fun onListenerConnected() {
        val simdi = System.currentTimeMillis()
        bagliBeriMs = simdi
        bagli = true
        BildirimBaglantisi.baglandi(simdi)
        gonder(emptyList())
    }

    override fun onListenerDisconnected() {
        kop()
    }

    override fun onDestroy() {
        kop()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (!bagli || sbn == null) return
        val a = try {
            ani(sbn, rankingMap)
        } catch (e: Exception) {
            null
        } ?: return
        gonder(listOf(a))
    }

    private fun kop() {
        if (!bagli) return
        bagli = false
        // Kapsam kopma anına uzar (son yoklama).
        gonder(emptyList())
        BildirimBaglantisi.koptu()
    }

    /** Sayılacaksa bildirimin [BildirimAni]'si; sayılmayacaksa `null`. */
    private fun ani(sbn: StatusBarNotification, rankingMap: RankingMap?): BildirimAni? {
        val n = sbn.notification ?: return null
        val paket = sbn.packageName ?: return null
        val r = Ranking()
        val sirali = rankingMap?.getRanking(sbn.key, r) == true
        val onem = if (sirali) r.importance else null
        if (!BildirimSuzgeci.sayilir(paket, packageName, sbn.user == Process.myUserHandle(), n.flags, onem)) return null
        if (!tekil.yeniMi(sbn.key, sbn.postTime)) return null
        var kisayol: String? = null
        var ad: String? = null
        if (Build.VERSION.SDK_INT >= 30 && sirali && r.isConversation) {
            val k = r.conversationShortcutInfo
            if (k != null) {
                kisayol = k.id
                // `Object.toString` değil: bayt kodu testi `toString`'e giden genel yolu kapalı tutar.
                ad = k.shortLabel?.let { StringBuilder(it).toString() }
            }
        }
        return BildirimAni(sbn.postTime, paket, BildirimSuzgeci.kategori(n.category), kisayol, ad)
    }

    private fun gonder(anlar: List<BildirimAni>) {
        val u = applicationContext
        val bagliBeri = bagliBeriMs
        Gozlem.yurutucu.execute {
            try {
                Gozlem.motor(u).bildirimler(anlar, bagliBeri)
            } catch (e: Exception) {
                Log.w(ETIKET, "bildirim sayısı yazılamadı (${e.javaClass.simpleName})")
            }
        }
    }

    companion object {
        private const val ETIKET = "AjandaGozlem"
    }
}

/** [BildirimDinleyici]'nin süreç içindeki bağlantı durumu; süreç ölünce sıfırlanır. */
internal object BildirimBaglantisi {
    @Volatile
    private var bagliBeriMs: Long? = null

    fun baglandi(ms: Long) {
        bagliBeriMs = ms
    }

    fun koptu() {
        bagliBeriMs = null
    }

    fun bagliBeri(): Long? = bagliBeriMs
}

/** [BildirimOkuyucu]'nun cihazdaki gerçeği: [BildirimDinleyici]'nin bildirim erişimi ve bağlantısı. */
internal class AndroidBildirimOkuyucu(private val context: Context) : BildirimOkuyucu {
    private val bilesen = ComponentName(context, BildirimDinleyici::class.java)

    override fun izin(): IzinDurumu {
        val verildi = try {
            if (Build.VERSION.SDK_INT >= 27) {
                context.getSystemService(NotificationManager::class.java)?.isNotificationListenerAccessGranted(bilesen) == true
            } else {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
                    .split(':').any { ComponentName.unflattenFromString(it) == bilesen }
            }
        } catch (e: Exception) {
            false
        }
        return if (verildi) IzinDurumu.VAR else IzinDurumu.YOK
    }

    override fun bagliBeri(): Long? = BildirimBaglantisi.bagliBeri()

    override fun yenidenBagla() {
        try {
            NotificationListenerService.requestRebind(bilesen)
        } catch (e: Exception) {
            // sistem reddetti; bir sonraki yoklama yeniden dener
        }
    }
}
