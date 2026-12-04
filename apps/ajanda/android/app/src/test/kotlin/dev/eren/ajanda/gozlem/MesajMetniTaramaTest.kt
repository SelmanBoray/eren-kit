package dev.eren.ajanda.gozlem

import android.app.Application
import android.app.Notification
import android.app.Person
import android.content.Context
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.ezber.PlanFisKaydi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.File

/**
 * Uçtan uca metin taraması (EZBER.md §6.4 d): sahte mesajlaşma bildirimleri gerçek dinleyiciden, gerçek okuyucudan ve
 * gerçek dosya deposundan geçer; iletilere konan ayırt edici sözcük ([IZ]) uygulamanın hiçbir dosyasında, günlükte ve
 * çekirdeğe giden kayıtta bulunmaz. Saklanmasına izin verilenler (konuşmanın adı, zaman ifadesi) bulunur: tarama gerçekten
 * dosyaları görüyor. Anahtar kapalıyken hiçbir şey okunmaz ve yazılmaz; kapatmak ve "Kulis geçmişini sil" siler.
 * Konuşmalar uydurmadır.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class MesajMetniTaramaTest {
    private val u: Context = ApplicationProvider.getApplicationContext()
    private val ad = "Kurgu Arkadaş"

    private fun bekle() {
        Gozlem.yurutucu.submit {}.get()
    }

    private fun defter() = MesajPlanDefteri(Gozlem.motor(u).depo)

    private fun bildirim(no: Int, vararg iletiler: Pair<String, Boolean>, anMs: Long = System.currentTimeMillis()): StatusBarNotification {
        val ben = Person.Builder().setName("Ben").setKey("ben").build()
        val karsi = Person.Builder().setName(ad).setKey("k1").build()
        val stil = Notification.MessagingStyle(ben)
        iletiler.forEachIndexed { i, (m, benden) ->
            stil.addMessage(Notification.MessagingStyle.Message(m, anMs - (iletiler.size - i) * 60_000L, if (benden) null else karsi))
        }
        val n = Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(ad)
            .setCategory(Notification.CATEGORY_MESSAGE).setStyle(stil).build()
        @Suppress("DEPRECATION")
        return StatusBarNotification("com.ornek.mesaj", "com.ornek.mesaj", no, null, Process.myUid(), 0, 0, n, Process.myUserHandle(), anMs)
    }

    private fun duzMetin(metin: String): StatusBarNotification {
        val n = Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(ad)
            .setContentText(metin).setCategory(Notification.CATEGORY_MESSAGE).build()
        @Suppress("DEPRECATION")
        return StatusBarNotification("com.ornek.sms", "com.ornek.sms", 9, null, Process.myUid(), 0, 0, n, Process.myUserHandle(), System.currentTimeMillis())
    }

    /** Uygulamanın bütün dosyaları (veri, yedeksiz, önbellek); [aranan] UTF-8 ya da UTF-16 olarak geçenler. */
    private fun bulunanlar(aranan: String): List<String> {
        val kokler = listOfNotNull(u.filesDir.parentFile, u.noBackupFilesDir, u.cacheDir, u.dataDir).distinct()
        val desenler = listOf(aranan, aranan.lowercase()).flatMap { listOf(it.toByteArray(Charsets.UTF_8), it.toByteArray(Charsets.UTF_16LE)) }
        return kokler.flatMap { k -> k.walkTopDown().filter(File::isFile).toList() }.distinct().filter { f ->
            val b = f.readBytes()
            desenler.any { d -> (0..b.size - d.size).any { i -> d.indices.all { j -> b[i + j] == d[j] } } }
        }.map { it.path }
    }

    private fun gunlukte(aranan: String) = ShadowLog.getLogs().filter { aranan in it.msg.orEmpty() || aranan in it.tag.orEmpty() || aranan in (it.throwable?.toString() ?: "") }

    /**
     * `Gozlem.motor` süreç başına tektir; Robolectric ise her sınamaya yeni bir veri dizini verir. Aynı kum havuzunda
     * daha önce koşan bir sınama motoru kurduysa motorun deposu o sınamanın (silinmiş) dizinine yazar ve tarama hiçbir
     * dosyayı görmeden geçerdi. Motor bu sınamanın bağlamıyla yeniden kurulsun diye tekil önce ve sonra boşaltılır.
     */
    private fun motoruBirak() {
        Gozlem.yurutucu.submit {}.get()
        Gozlem::class.java.getDeclaredField("ornek").apply { isAccessible = true }.set(null, null)
        MesajPlanlari.bellegiBirak()
    }

    @Before
    fun kur() {
        motoruBirak()
    }

    @After
    fun kapat() {
        runCatching { MesajPlanlari.ac(u, false) }
        motoruBirak()
    }

    @Test
    fun metinHicbirYerdeKalmazIzinliOlanlarKalir() {
        val d = Robolectric.buildService(BildirimDinleyici::class.java).create().get()
        d.onListenerConnected()
        bekle()

        // 1. Anahtar kapalı (varsayılan): bildirim sayılır ama hiçbir metin okunmaz, plan tablosu yok.
        assertFalse(MesajKapisi.acikMi())
        d.onNotificationPosted(bildirim(1, "tamam yarın 15:00'te $IZ kahve, görüşürüz" to false), null)
        bekle()
        assertTrue(MesajPlanDefteri.VERI_TABLOLARI.all { defter().let { _ -> Gozlem.motor(u).depo.tablo(it).isEmpty() } })
        assertNull("kapı kapalıyken okuyucu null döner", MesajOkuyucu.oku(bildirim(1, "x" to false).notification, "com.ornek.mesaj", 0L, null, null, defter().baglam(0L, java.time.ZoneId.systemDefault())))

        // 2. Anahtar açık: teklif ve kullanıcının kendi onayı, aynı bildirimin güncellemesi, düz metinli bildirim, kod iletisi.
        MesajPlanlari.ac(u, true)
        assertTrue(MesajKapisi.acikMi())
        d.onNotificationPosted(bildirim(2, "yarın 15:00'te kahve içelim mi? $IZ" to false), null)
        d.onNotificationPosted(bildirim(2, "yarın 15:00'te kahve içelim mi? $IZ" to false, "tamam $IZ" to true), null)
        d.onNotificationPosted(duzMetin("cumartesi 20:00'de sinema, tamam görüşürüz $IZ"), null)
        d.onNotificationPosted(duzMetin("doğrulama kodunuz 4821 $IZ yarın 10:30'da"), null)
        // Otomatik ekleme baştan açık (kullanıcı kararı 2026-12-04): kesin planlar kendiliğinden eklenir, fiş olmaz;
        // fiş yolu saati belirsiz bildirilen olayla sınanır. Eklenen kaydın gövdesi de taramaya girer (adım 4).
        d.onNotificationPosted(bildirim(5, "yarın 9da görüşme var $IZ" to false), null)
        bekle()
        assertTrue("kesin plan kendiliğinden eklendi", OtomatikEkleme.eklenenler(u).isNotEmpty())
        val fisler = defter().fisler(System.currentTimeMillis())
        assertTrue("fiş çıkmalı: $fisler", fisler.isNotEmpty())
        assertTrue(fisler.all { it.konusmaAdi == ad && IZ !in it.ifade && IZ !in it.baslik })
        assertTrue("kod iletisi tanıyıcıya verilmez", fisler.none { it.ifade.contains("10:30") })

        val dosyalar = listOfNotNull(u.filesDir.parentFile, u.noBackupFilesDir, u.cacheDir, u.dataDir).flatMap { it.walkTopDown().filter(File::isFile).toList() }
        assertTrue("tarama fiş tablosunun dosyasını görüyor: $dosyalar", dosyalar.any { it.name == "${MesajPlanDefteri.FISLER}.tsv" })
        assertTrue("tarama izinli adı buluyor", bulunanlar(ad).isNotEmpty())

        // 3. Fiş eklenir (yerel kip, sahte çekirdek): kayda giden gövdede de iz yok.
        val yuz = SahteYuz()
        val f = fisler.first()
        PlanFisKaydi.ekle(f, f.secenekler.firstOrNull(), yuz, defter(), System.currentTimeMillis())
        val kayit = yuz.kayitlar.values.single()
        assertEquals(f.baslik, kayit.baslik)
        assertFalse(kayit.toString().contains(IZ, ignoreCase = true))

        // 4. Tarama: iz hiçbir dosyada ve günlükte yok; konuşmanın adı (izinli) tablo dosyasında var.
        Gozlem.motor(u).depo.tablo(MesajPlanDefteri.FISLER)
        assertEquals(emptyList<String>(), bulunanlar(IZ))
        assertEquals(emptyList<Any>(), gunlukte(IZ))

        // 5. "Kulis geçmişini sil" bildirim kaynağını siler: plan tabloları gider, anahtar (ayar) kalır.
        Gozlem.motor(u).kaynagiSil(Kaynak.BILDIRIM)
        assertTrue(MesajPlanDefteri.VERI_TABLOLARI.all { Gozlem.motor(u).depo.tablo(it).isEmpty() })
        assertTrue(defter().acikMi())

        // 6. Kapatmak: kapı kapanır, saklanan her şey silinir; sonra gelen bildirim okunmaz.
        d.onNotificationPosted(bildirim(3, "tamam yarın 18:00'de yemek, görüşürüz $IZ" to false), null)
        bekle()
        MesajPlanlari.ac(u, false)
        assertFalse(MesajKapisi.acikMi())
        d.onNotificationPosted(bildirim(4, "tamam yarın 19:00'da maç, görüşürüz $IZ" to false), null)
        bekle()
        assertTrue(MesajPlanDefteri.VERI_TABLOLARI.all { Gozlem.motor(u).depo.tablo(it).isEmpty() })
        assertEquals(emptyList<String>(), bulunanlar(IZ))
    }

    /**
     * Grupta gönderenlerin adı ve kişi anahtarı saklanmaz (§4.8 "Gruptaki gönderenlerin adları: Hayır"); kod iletisinin
     * metni de izi de yazılmaz. Grubun adı (izinli) yazılır: tarama dosyayı görüyor.
     */
    @Test
    fun grupGonderenininAdiVeKodIletisiHicbirYerdeKalmaz() {
        val d = Robolectric.buildService(BildirimDinleyici::class.java).create().get()
        d.onListenerConnected()
        bekle()
        MesajPlanlari.ac(u, true)
        val simdi = System.currentTimeMillis()
        val ben = Person.Builder().setName("Ben").setKey("ben").build()
        val uye = Person.Builder().setName("$GONDEREN Kurgu").setKey("anahtar-$GONDEREN").build()
        val stil = Notification.MessagingStyle(ben).setGroupConversation(true).setConversationTitle("Kurgu Grup")
            .addMessage(Notification.MessagingStyle.Message("cumartesi 20:00'de sinema? $IZ", simdi - 120_000L, uye))
            .addMessage(Notification.MessagingStyle.Message("ŞİFRENİZ 482913 $IZ yarın 10:30'a kadar", simdi - 60_000L, uye))
        val n = Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Kurgu Grup")
            .setCategory(Notification.CATEGORY_MESSAGE).setStyle(stil).build()
        @Suppress("DEPRECATION")
        d.onNotificationPosted(StatusBarNotification("com.ornek.mesaj", "com.ornek.mesaj", 7, null, Process.myUid(), 0, 0, n, Process.myUserHandle(), simdi), null)
        bekle()
        val fisler = defter().fisler(System.currentTimeMillis())
        assertTrue("grup fişi çıkmalı: $fisler", fisler.any { it.konusmaAdi == "Kurgu Grup" && it.grup })
        assertTrue("kod iletisi tanıyıcıya verilmez", fisler.none { "10:30" in it.ifade })
        assertTrue("tarama grubun adını buluyor", bulunanlar("Kurgu Grup").isNotEmpty())
        assertEquals(emptyList<String>(), bulunanlar(GONDEREN))
        assertEquals(emptyList<String>(), bulunanlar(IZ))
        assertEquals(emptyList<Any>(), gunlukte(GONDEREN))
        assertEquals("izler yalnız kod olmayan ileti için", 1, Gozlem.motor(u).depo.tablo(MesajPlanDefteri.IZLER).size)
    }

    private companion object {
        /** İletilere konan ayırt edici sözcük (uydurma). */
        const val IZ = "ZIRVELIMON"

        /** Gruptaki gönderenin adına konan ayırt edici sözcük (uydurma). */
        const val GONDEREN = "KAYISIPESTIL"
    }
}
