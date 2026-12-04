package dev.eren.ajanda.gozlem

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/*
 * Yalnız test: `BildirimDinleyiciTest`'in bayt kodu denetleyicisinin yakalaması gereken sızıntı yolları. Hiçbiri
 * üretimde yoktur, hiçbiri çalıştırılmaz; derlenmiş hâlleri denetleyiciye verilir ve denetleyici her birinde en az bir
 * ihlal bulmalıdır. Denetleyici gevşerse (yalnız bildirim sınıflarının üyelerine bakan eski hâli gibi) bu örnekler
 * geçer ve test kırılır.
 */

/** Bildirimi dinleyicinin dışındaki bir yardımcıya `Any` olarak veren yol. */
internal object SizintiYardimcisi {
    fun oku(n: Any?): String = n.toString()
}

/** Dinleyicinin dışında tanımlı uzantı: sahibi bu dosyanın sınıfıdır, bildirim sınıfı değil. */
internal fun StatusBarNotification.sizintiMetni(): String = notification.toString()

/** Yardımcıya verir: bildirim sınıflarının yalnız izinli üyesi (`getNotification`) okunur. */
internal class SizintiYardimla : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        SizintiYardimcisi.oku(sbn?.notification)
    }
}

/** Yansıma: alanın adı derleyicide birleştirilmez, sabit havuzunda "extras" geçmez. */
internal class SizintiYansima : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        val n: Any = sbn?.notification ?: return
        val ad = StringBuilder("ext").append("ras").toString()
        n.javaClass.getField(ad).get(n)
    }
}

/** Dize kalıbı: bildirimin `toString`'i `Object` üzerinden (sahibi bildirim sınıfı değil). */
internal class SizintiDize : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        Log.w("ornek", "bildirim: ${sbn?.notification}")
    }
}

/** Taban sınıfın yöntemi `this` üzerinden: başvurunun sahibi dinleyicinin kendisidir. */
internal class SizintiTaban : NotificationListenerService() {
    override fun onListenerConnected() {
        currentRanking?.orderedKeys?.size
    }
}

/** Bildirimi yakalayan lambda; gövdesi yardımcıya verir. */
internal class SizintiLambda : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        Gozlem.yurutucu.execute { SizintiYardimcisi.oku(sbn) }
    }
}

/** Dinleyicinin dışındaki uzantıyı çağırır. */
internal class SizintiUzanti : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        sbn?.sizintiMetni()
    }
}
