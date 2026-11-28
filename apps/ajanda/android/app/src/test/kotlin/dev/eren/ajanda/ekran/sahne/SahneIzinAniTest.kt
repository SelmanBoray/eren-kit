package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.alarm.HatirlatmaDurumu
import dev.eren.ajanda.alarm.HatirlatmaSorunu
import dev.eren.ajanda.alarm.IzinPlani
import dev.eren.ajanda.ekran.HatirlatmaUyarilari
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Duration

/**
 * Sahne etkinliğinin izin anı (AYARLAR.md §7): karar eski arayüzle ortak `IzinPlani`'nın, yürütme `AnaEkran.izinKarari`
 * gibi. Etkinlik gerçekten kurulur (Android 15); kalıcı işaretler `IzinPlani`'nın tercih dosyasında (`ajanda_ekran`).
 *
 * - Açılışta istek yok, işaret de konmaz.
 * - Hatırlatmalı kayıt kaydedilince: hiç sorulmadıysa önce işaret, sonra sistem penceresi; hatırlatmasızsa ya da daha
 *   önce sorulduysa hiçbir şey.
 * - Uyarı şeridinin "İzin ver"i de plandan geçer: hiç sorulmadıysa ya da gerekçe gösterilebiliyorsa sistem penceresi;
 *   işaret güvenilmezse ayar kararı.
 * Ayara yönlendiren kararın penceresi ve düğmeleri: [SahneIzinPenceresiAkisTest] (Compose kuralıyla gerçek etkinlikte).
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneIzinAniTest {
    private val uygulama get() = ApplicationProvider.getApplicationContext<Application>()
    private val plan get() = uygulama.getSharedPreferences("ajanda_ekran", Context.MODE_PRIVATE)
    private var kurucu: ActivityController<SahneEtkinligi>? = null

    /** İşaretler etkinlikten önce: [guvenilir] kurulumun her isteği işaretleyen sürümle başlaması (`isaretGuvenilirMi`). */
    private fun ac(guvenilir: Boolean = true, soruldu: Boolean = false, kesinAlarm: Boolean = true): SahneEtkinligi {
        plan.edit().putBoolean(IzinPlani.ISARET_GUVENILIR, guvenilir).putBoolean(IzinPlani.BILDIRIM_SORULDU, soruldu).commit()
        ShadowAlarmManager.setCanScheduleExactAlarms(kesinAlarm)
        val k = Robolectric.buildActivity(SahneEtkinligi::class.java).setup()
        kurucu = k
        bekle()
        return k.get()
    }

    /** Ana iş parçacığı ve Compose kareleri (pencere açılsın ya da kapansın). */
    private fun bekle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))

    @After
    fun kapat() {
        kurucu?.pause()?.stop()?.destroy()
    }

    private fun veri(e: SahneEtkinligi) = ViewModelProvider(e)[SahneEtkinligi.Veri::class.java]

    private fun kayit(hatirlatma: Boolean) = FormSonucu.Kaydedildi("k1", FormIstegi.Kip.YENI, null, hatirlatma, "eklendi")

    private val izinUyarisi = HatirlatmaUyarilari.Uyari(
        HatirlatmaSorunu.BILDIRIM_IZNI_YOK, "Bildirim izni yok", "", "İzin ver", HatirlatmaUyarilari.Cozum.IZIN_ISTE, true,
    )

    private fun istenen(e: SahneEtkinligi): List<String>? = shadowOf(e).lastRequestedPermission?.requestedPermissions?.toList()

    private fun soruldu() = plan.getBoolean(IzinPlani.BILDIRIM_SORULDU, false)

    @Test
    fun acilistaIstekYokIsaretDeYok() {
        val e = ac()
        assertTrue(HatirlatmaDurumu.bildirimIzniIstenmeli(e))
        assertNull(istenen(e))
        assertFalse(soruldu())
        assertNull(veri(e).izinPenceresi)
    }

    /** İstek: hiç sorulmamış, izin yok, hatırlatmalı kayıt. İşaret istekle birlikte konur (`bildirimIzniIste`). */
    @Test
    fun hatirlatmaliKayittaHicSorulmadiysaIzinIstenir() {
        val e = ac()
        e.kaydedildi(kayit(hatirlatma = true))
        bekle()
        assertEquals(listOf(HatirlatmaDurumu.BILDIRIM_IZNI), istenen(e))
        assertTrue(soruldu())
        assertNull(veri(e).izinPenceresi)
    }

    /** Hiçbiri: hatırlatmasız kayıtta, ya da daha önce sorulduysa (kullanıcının seçimine saygı; şerit söylemeyi sürdürür). */
    @Test
    fun hatirlatmasizYaDaSorulmusKayittaHicbirSeyYok() {
        val e = ac()
        e.kaydedildi(kayit(hatirlatma = false))
        bekle()
        assertNull(istenen(e))
        assertFalse(soruldu())
        assertNull(veri(e).izinPenceresi)

        kurucu?.pause()?.stop()?.destroy()
        val ikinci = ac(soruldu = true)
        ikinci.kaydedildi(kayit(hatirlatma = true))
        bekle()
        assertNull(istenen(ikinci))
        assertNull(veri(ikinci).izinPenceresi)
    }

    /** Uyarı şeridi, hiç sorulmamışken: plandan geçen sistem penceresi (işaretli). */
    @Test
    fun uyaridaHicSorulmadiysaIzinIstenir() {
        val e = ac()
        e.uyariCoz(izinUyarisi)
        bekle()
        assertEquals(listOf(HatirlatmaDurumu.BILDIRIM_IZNI), istenen(e))
        assertTrue(soruldu())
    }

    /** İşaret güvenilmezse (eski sürümden güncellenen kurulum) dokunuş da ayar penceresine gider; gerekçe varsa istek. */
    @Test
    fun uyaridaIsaretGuvenilmezseAyarGerekceVarsaIstek() {
        val e = ac(guvenilir = false)
        e.uyariCoz(izinUyarisi)
        bekle()
        assertNull(istenen(e))
        assertEquals(HatirlatmaSorunu.BILDIRIM_IZNI_YOK, veri(e).izinPenceresi?.sorun)
        e.izinPenceresiKapat(veri(e).izinPenceresi!!)

        shadowOf(e.packageManager).setShouldShowRequestPermissionRationale(HatirlatmaDurumu.BILDIRIM_IZNI, true)
        e.uyariCoz(izinUyarisi)
        bekle()
        assertEquals(listOf(HatirlatmaDurumu.BILDIRIM_IZNI), istenen(e))
        assertNull(veri(e).izinPenceresi)
    }
}
