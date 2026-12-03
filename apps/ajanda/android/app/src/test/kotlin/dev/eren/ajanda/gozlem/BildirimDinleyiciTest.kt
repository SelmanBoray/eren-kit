package dev.eren.ajanda.gozlem

import android.service.notification.NotificationListenerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * "Bildirim metni okunmaz" sözünü bildirim sayıları dinleyicisinde sabitler (EZBER.md §3.2, §6.4): dinleyicinin
 * derlenmiş kodunun sabit havuzu çözülür ve bildirime, sıralamaya ve konuşma kısayoluna dair **her** üye başvurusu bir
 * izin listesiyle karşılaştırılır. Listede olmayan bir alanı (başlık, metin, `extras`, ileti listesi, kişiler, simge,
 * eylemler, görünümler) okuyan bir satır bu sınamayı kırar; sınamayı gevşetmek sözü değiştirmektir ve kaynak satırının
 * metni ("Bildirim metni okunmaz.") onunla birlikte değişmelidir.
 *
 * `MedyaDinleyiciTest` ayrıdır ve değişmez: çalan medyanın dinleyicisi bildirimlere hiç dokunmaz.
 */
class BildirimDinleyiciTest {
    private val sinif = BildirimDinleyici::class.java

    /** Sabit havuzundan çözülenler: başvurulan üyeler (sahip, ad), sınıf adları, dize sabitleri, bütün Utf8 girdileri. */
    private class Havuz(val uyeler: Set<Pair<String, String>>, val siniflar: Set<String>, val dizeler: Set<String>, val utf8: Set<String>)

    private fun havuz(bayt: ByteArray): Havuz {
        val g = DataInputStream(ByteArrayInputStream(bayt))
        check(g.readInt() == 0xCAFEBABE.toInt()) { "sınıf dosyası değil" }
        g.readUnsignedShort()
        g.readUnsignedShort()
        val n = g.readUnsignedShort()
        val utf = HashMap<Int, String>()
        val sinifAdi = HashMap<Int, Int>()
        val dize = ArrayList<Int>()
        val ref = ArrayList<Pair<Int, Int>>()
        val ad = HashMap<Int, Int>()
        var i = 1
        while (i < n) {
            when (val etiket = g.readUnsignedByte()) {
                1 -> utf[i] = g.readUTF()
                3, 4 -> g.readInt()
                5, 6 -> {
                    g.readLong()
                    i++
                }
                7 -> sinifAdi[i] = g.readUnsignedShort()
                8 -> dize += g.readUnsignedShort()
                9, 10, 11 -> ref += g.readUnsignedShort() to g.readUnsignedShort()
                12 -> {
                    ad[i] = g.readUnsignedShort()
                    g.readUnsignedShort()
                }
                15 -> {
                    g.readUnsignedByte()
                    g.readUnsignedShort()
                }
                16, 19, 20 -> g.readUnsignedShort()
                17, 18 -> {
                    g.readUnsignedShort()
                    g.readUnsignedShort()
                }
                else -> error("bilinmeyen sabit etiketi $etiket")
            }
            i++
        }
        val uyeler = ref.map { (s, nt) -> utf.getValue(sinifAdi.getValue(s)) to utf.getValue(ad.getValue(nt)) }.toSet()
        return Havuz(uyeler, sinifAdi.values.map { utf.getValue(it) }.toSet(), dize.map { utf.getValue(it) }.toSet(), utf.values.toSet())
    }

    /** [c] ve iç sınıflarının derlenmiş hâli (ad -> bayt kodu). */
    private fun derlenmisler(c: Class<*>): Map<String, ByteArray> {
        val on = c.name.replace('.', '/')
        val yukleyici = checkNotNull(c.classLoader)
        val adres = checkNotNull(yukleyici.getResource("$on.class")) { "$on.class bulunamadı" }
        fun bizim(yol: String) = yol == "$on.class" || (yol.startsWith("$on$") && yol.endsWith(".class"))
        val yollar: List<String> = if (adres.protocol == "jar") {
            (adres.openConnection() as java.net.JarURLConnection).jarFile.entries().asSequence().map { it.name }.filter(::bizim).toList()
        } else {
            val dizin = File(adres.toURI()).parentFile!!
            dizin.listFiles()!!.map { on.substringBeforeLast('/') + "/" + it.name }.filter(::bizim)
        }
        return yollar.associate { it.substringAfterLast('/') to yukleyici.getResourceAsStream(it)!!.use { a -> a.readBytes() } }
    }

    private val notification = "android/app/Notification"
    private val sbn = "android/service/notification/StatusBarNotification"
    private val ranking = "android/service/notification/NotificationListenerService\$Ranking"
    private val rankingMap = "android/service/notification/NotificationListenerService\$RankingMap"
    private val kisayol = "android/content/pm/ShortcutInfo"

    /** Okunmasına izin verilen her şey. Bu listeye eklemek, kaynak satırının sözünü değiştirmektir. */
    private val izinli: Map<String, Set<String>> = mapOf(
        // Bildirimin kendisinden yalnız iki alan: kategori ve bayraklar.
        notification to setOf("category", "flags"),
        sbn to setOf("getNotification", "getPackageName", "getPostTime", "getKey", "getUser"),
        ranking to setOf("<init>", "getImportance", "isConversation", "getConversationShortcutInfo"),
        rankingMap to setOf("getRanking"),
        // Konuşma kısayolundan yalnız kimliği ve kısa adı (konuşmanın görünen adı).
        kisayol to setOf("getId", "getShortLabel"),
    )

    @Test
    fun bildirimUyeleriIzinListesinde() {
        val siniflar = derlenmisler(sinif)
        assertTrue("dinleyicinin sınıf dosyası okunmalı", "BildirimDinleyici.class" in siniflar)
        val hepsi = siniflar.values.flatMap { havuz(it).uyeler }.toSet()
        // Sınama gerçekten bir şey görüyor: dinleyici bayrakları ve kısayolun adını okur.
        assertTrue(hepsi.toString(), (notification to "flags") in hepsi && (kisayol to "getShortLabel") in hepsi)
        for ((sahip, ad) in hepsi) {
            val izin = izinli[sahip] ?: continue
            assertTrue("$sahip.$ad okunuyor: izin listesinde yok (bildirim metni okunmaz sözü)", ad in izin)
        }
    }

    @Test
    fun icerikTasiyanTiplereVeCagrilaraBasvuruYok() {
        val yasakTip = listOf(
            "android/os/Bundle", "android/app/Notification\$MessagingStyle", "android/app/Person",
            "android/app/Notification\$Action", "android/widget/RemoteViews", "android/graphics/drawable/Icon",
            "android/app/PendingIntent", "android/app/RemoteInput",
        )
        val yasakAd = setOf(
            "extras", "tickerText", "getText", "getCharSequence", "getString", "getParcelableArray", "getMessages",
            "getActiveNotifications", "getSnoozedNotifications", "cancelNotification", "cancelNotifications",
            "cancelAllNotifications", "snoozeNotification", "setNotificationsShown", "getNotificationChannels",
            "getNotificationChannelGroups", "getCurrentRanking", "getPersons", "getLongLabel", "getIntent", "getIntents",
            "getExtras", "getChannel", "getConversationTitle", "getLabel",
        )
        for ((ad, bayt) in derlenmisler(sinif)) {
            val h = havuz(bayt)
            for (u in h.utf8) for (y in yasakTip) assertTrue("$ad içinde $y geçiyor", y !in u)
            for ((sahip, uye) in h.uyeler) assertTrue("$ad içinde $sahip.$uye çağrılıyor", uye !in yasakAd)
            // Bildirim ek alanlarının anahtarları derleyicide dize sabitine dönüşür ("android.title", "android.text" …).
            assertTrue("$ad içinde android. ile başlayan dize: ${h.dizeler}", h.dizeler.none { it.startsWith("android.") })
        }
    }

    /** Bildirime dokunan tek sınıf dinleyicidir: kaynağın saf yardımcıları ve okuyucusu bildirim tipi görmez. */
    @Test
    fun yardimcilarBildirimeDokunmaz() {
        val tipler = listOf(notification, sbn, ranking, rankingMap, kisayol, "android/os/Bundle")
        val yardimcilar = listOf(
            BildirimAni::class.java, BildirimKaydi::class.java, BildirimSayisi::class.java, BildirimGunu::class.java,
            KonusmaAdi::class.java, BildirimOkuyucu::class.java, BildirimDurumu::class.java, BildirimSuzgeci::class.java,
            BildirimTekillestirici::class.java, KonusmaKimligi::class.java, BildirimDefteri::class.java,
            BildirimBaglantisi::class.java, AndroidBildirimOkuyucu::class.java,
        )
        for (c in yardimcilar) for ((ad, bayt) in derlenmisler(c)) {
            val h = havuz(bayt)
            for (t in tipler) assertTrue("$ad bildirim tipine başvuruyor: $t", h.siniflar.none { it == t } && h.uyeler.none { it.first == t })
        }
    }

    /** Dinleyiciden motora giden tip metin alanı taşımaz; diske yazılan satırın tipi adı da taşımaz. */
    @Test
    fun aktarilanTiplerMetinTasimaz() {
        fun alanlar(c: Class<*>) = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(setOf("anMs", "paket", "kategori", "kisayol", "konusmaAdi"), alanlar(BildirimAni::class.java))
        assertEquals(setOf("anMs", "paket", "kategori", "konusma"), alanlar(BildirimKaydi::class.java))
    }

    @Test
    fun yalnizBaglantiVeYeniBildirimGeriCagrisi() {
        val yasam = sinif.declaredMethods.map { it.name }.filter { it.startsWith("on") }.toSet()
        assertEquals(setOf("onListenerConnected", "onListenerDisconnected", "onDestroy", "onNotificationPosted"), yasam)
        // Yalnız sıralamalı biçim: tek bağımsız değişkenli biçim taban sınıfta kalır (o da bunu çağırır).
        assertEquals(listOf(2), sinif.declaredMethods.filter { it.name == "onNotificationPosted" }.map { it.parameterCount })
        val taban = NotificationListenerService::class.java.declaredMethods.map { it.name }.filter { it.startsWith("onNotification") }.toSet() - "onNotificationPosted"
        assertTrue("taban sınıfın geri çağrıları okunamadı", "onNotificationRemoved" in taban)
        assertEquals(emptySet<String>(), sinif.declaredMethods.map { it.name }.toSet() intersect taban)
    }

    @Test
    fun manifestAyriBilesenSurenleriKapatirYalnizSistemBaglanir() {
        val kok = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").exists() }
        val android = "http://schemas.android.com/apk/res/android"
        val belge = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File(kok, "AndroidManifest.xml")).documentElement
        val servisler = belge.getElementsByTagName("service")
        val hepsi = (0 until servisler.length).map { servisler.item(it) as Element }
        val servis = hepsi.single { it.getAttributeNS(android, "name") == ".gozlem.BildirimDinleyici" }
        // Medya dinleyicisi ayrı bileşen olarak durur.
        assertTrue(hepsi.any { it.getAttributeNS(android, "name") == ".gozlem.MedyaDinleyici" })
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", servis.getAttributeNS(android, "permission"))
        assertEquals("Ajanda: bildirim sayıları", servis.getAttributeNS(android, "label"))
        val eylemler = servis.getElementsByTagName("action")
        assertEquals(1, eylemler.length)
        assertEquals("android.service.notification.NotificationListenerService", (eylemler.item(0) as Element).getAttributeNS(android, "name"))
        val meta = servis.getElementsByTagName("meta-data")
        val veriler = (0 until meta.length).map { meta.item(it) as Element }
            .associate { it.getAttributeNS(android, "name") to it.getAttributeNS(android, "value") }
        assertEquals(setOf("ongoing"), veriler.getValue(NotificationListenerService.META_DATA_DISABLED_FILTER_TYPES).split('|').toSet())
        assertEquals(
            setOf("conversations", "alerting", "silent"),
            veriler.getValue(NotificationListenerService.META_DATA_DEFAULT_FILTER_TYPES).split('|').toSet(),
        )
    }
}
