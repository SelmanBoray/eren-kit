package dev.eren.ajanda.gozlem

import android.service.notification.NotificationListenerService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * "Bildirimlerin okunmaz" sözünü sabitler (KULIS-KAYNAKLAR.md §3.3, §3.4 c): çalan medyanın dinleyicisi bildirim
 * erişimi iznini taşır, ama bildirimlere dokunmaz.
 *
 * - Servis hiçbir bildirim geri çağrısını tanımlamaz: taban sınıftaki boş hâlleri çalışır.
 * - Servisin derlenmiş kodunda bildirim tiplerine ve bildirim okuyan çağrılara hiç başvuru yoktur.
 * - Manifest servise yalnız sistemin bağlanmasına izin verir ve bütün bildirim türlerini kapatır (Android 12+).
 *
 * Biri servise bildirim okuyan bir satır eklerse bu sınama kırılır; sınamayı gevşetmek, sözü geri almaktır.
 */
class MedyaDinleyiciTest {
    private val sinif = MedyaDinleyici::class.java

    /** Servisin ve iç sınıflarının derlenmiş hâli (ad -> bayt kodu). */
    private fun derlenmisler(): Map<String, ByteArray> {
        val on = sinif.name.replace('.', '/')
        val yukleyici = checkNotNull(sinif.classLoader)
        val adres = checkNotNull(yukleyici.getResource("$on.class")) { "$on.class bulunamadı" }
        fun bizim(yol: String) = yol == "$on.class" || (yol.startsWith("$on$") && yol.endsWith(".class"))
        // Sınıflar bir dizinde ya da (Android derlemesinde) bir jar içinde durur.
        val yollar: List<String> = if (adres.protocol == "jar") {
            (adres.openConnection() as java.net.JarURLConnection).jarFile.entries().asSequence().map { it.name }.filter(::bizim).toList()
        } else {
            val dizin = File(adres.toURI()).parentFile!!
            dizin.listFiles()!!.map { on.substringBeforeLast('/') + "/" + it.name }.filter(::bizim)
        }
        return yollar.associate { it.substringAfterLast('/') to yukleyici.getResourceAsStream(it)!!.use { a -> a.readBytes() } }
    }

    @Test
    fun bildirimGeriCagrilariTanimliDegil() {
        // Taban sınıfın bildirimle ilgili bütün geri çağrıları (adları sürümle büyüyebilir: taban sınıftan okunur).
        val bildirimCagrilari = NotificationListenerService::class.java.declaredMethods.map { it.name }
            .filter { it.startsWith("onNotification") || it == "onInterruptionFilterChanged" || it == "onListenerHintsChanged" || it == "onSilentStatusBarIconsVisibilityChanged" }
            .toSet()
        assertTrue("taban sınıfın geri çağrıları okunamadı", "onNotificationPosted" in bildirimCagrilari && "onNotificationRemoved" in bildirimCagrilari)

        val tanimli = (listOf(sinif) + sinif.declaredClasses).flatMap { c -> c.declaredMethods.map { it.name } }.toSet()
        assertEquals("dinleyici bildirim geri çağrısı tanımlamaz", emptySet<String>(), tanimli intersect bildirimCagrilari)
        // Tanımladığı yaşam döngüsü çağrıları yalnız bağlantıyla ilgilidir.
        val yasam = sinif.declaredMethods.map { it.name }.filter { it.startsWith("on") }.toSet()
        assertEquals(setOf("onListenerConnected", "onListenerDisconnected", "onDestroy"), yasam)
    }

    @Test
    fun derlenmisKoddaBildirimOkumasiYok() {
        val siniflar = derlenmisler()
        assertTrue("servisin sınıf dosyası okunmalı", "MedyaDinleyici.class" in siniflar)
        assertTrue("iç sınıflar da taranmalı: ${siniflar.keys}", siniflar.size > 1)
        // Sabit havuzunda geçen adlar: bildirimin kendisi, sıralaması, etkin ve ertelenen bildirimler, bildirim eylemleri.
        val yasak = listOf(
            "StatusBarNotification",
            "android/app/Notification",
            "RankingMap",
            "getActiveNotifications",
            "getSnoozedNotifications",
            "getCurrentRanking",
            "cancelNotification",
            "cancelAllNotifications",
            "snoozeNotification",
            "setNotificationsShown",
            "getNotificationChannels",
        )
        for ((ad, bayt) in siniflar) {
            val metin = String(bayt, Charsets.ISO_8859_1)
            for (y in yasak) assertTrue("$ad içinde $y geçiyor: dinleyici bildirim okuyamaz", y !in metin)
        }
    }

    @Test
    fun manifestBildirimTurleriniKapatirVeYalnizSistemBaglanir() {
        val kok = listOf(File("src/main"), File("app/src/main")).first { File(it, "AndroidManifest.xml").exists() }
        val android = "http://schemas.android.com/apk/res/android"
        val belge = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
            .parse(File(kok, "AndroidManifest.xml")).documentElement
        val servisler = belge.getElementsByTagName("service")
        val servis = (0 until servisler.length).map { servisler.item(it) as Element }
            .single { it.getAttributeNS(android, "name") == ".gozlem.MedyaDinleyici" }
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", servis.getAttributeNS(android, "permission"))

        val eylemler = servis.getElementsByTagName("action")
        assertEquals(1, eylemler.length)
        assertEquals("android.service.notification.NotificationListenerService", (eylemler.item(0) as Element).getAttributeNS(android, "name"))

        val meta = servis.getElementsByTagName("meta-data")
        val veriler = (0 until meta.length).map { meta.item(it) as Element }
            .associate { it.getAttributeNS(android, "name") to it.getAttributeNS(android, "value") }
        // Varsayılan: hiçbir tür; kapatılanlar: dördü de (kullanıcı ayar sayfasından da açamaz).
        assertEquals("", veriler[NotificationListenerService.META_DATA_DEFAULT_FILTER_TYPES])
        assertEquals(
            setOf("ongoing", "conversations", "alerting", "silent"),
            veriler.getValue(NotificationListenerService.META_DATA_DISABLED_FILTER_TYPES).split('|').toSet(),
        )

        // Bu iş için yeni bir izin istenmedi (bildirim erişimi kullanıcının ayardan verdiği özel erişimdir).
        val izinler = belge.getElementsByTagName("uses-permission")
        val adlar = (0 until izinler.length).map { (izinler.item(it) as Element).getAttributeNS(android, "name") }
        assertTrue(adlar.none { "NOTIFICATION_LISTENER" in it })
    }
}
