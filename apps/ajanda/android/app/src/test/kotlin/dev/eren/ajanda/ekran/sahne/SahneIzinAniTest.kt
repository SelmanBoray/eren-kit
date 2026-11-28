package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.content.Context
import android.os.Looper
import android.provider.Settings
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
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/**
 * Sahne etkinliğinin izin anı (AYARLAR.md §7): karar eski arayüzle ortak `IzinPlani`'nın, yürütme `AnaEkran.izinKarari`
 * gibi. Etkinlik gerçekten kurulur (Android 15); kalıcı işaretler `IzinPlani`'nın tercih dosyasında (`ajanda_ekran`).
 *
 * - Açılışta istek yok, işaret de konmaz.
 * - Hatırlatmalı kayıt kaydedilince: hiç sorulmadıysa önce işaret, sonra sistem penceresi; hatırlatmasızsa ya da daha
 *   önce sorulduysa hiçbir şey; ayara yönlendiren kararda Sahne penceresi açılır, düğmesi `cozumNiyeti`'nin ayarını
 *   bir kez açar.
 * - Uyarı şeridinin "İzin ver"i de plandan geçer: kalıcı retten (işaret var, gerekçe yok) sonra sessiz istek yerine
 *   bildirim ayarı (ölü düğme yok); gerekçe gösterilebiliyorsa sistem penceresi.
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

    private fun pencereAcik() = ShadowDialog.getLatestDialog()?.isShowing == true

    @Test
    fun acilistaIstekYokIsaretDeYok() {
        val e = ac()
        assertTrue(HatirlatmaDurumu.bildirimIzniIstenmeli(e))
        assertNull(istenen(e))
        assertFalse(soruldu())
        assertNull(veri(e).izinPenceresi)
        assertFalse(pencereAcik())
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
        assertFalse(pencereAcik())

        kurucu?.pause()?.stop()?.destroy()
        val ikinci = ac(soruldu = true)
        ikinci.kaydedildi(kayit(hatirlatma = true))
        bekle()
        assertNull(istenen(ikinci))
        assertNull(veri(ikinci).izinPenceresi)
        assertFalse(pencereAcik())
    }

    /**
     * Ayara yönlendirme (kayıt anı): bildirim izni var, kesin alarm yok. Sahne penceresi açılır, açıklama bir kez
     * (işaret); düğme kesin alarm ayarını açar ve pencereyi kapatır, ikinci dokunuş bir şey yapmaz.
     */
    @Test
    fun kayittaAyaraYonlendirmePencereAcarDugmeAyariBirKezAcar() {
        shadowOf(uygulama).grantPermissions(HatirlatmaDurumu.BILDIRIM_IZNI)
        val e = ac(kesinAlarm = false)
        e.kaydedildi(kayit(hatirlatma = true))
        bekle()
        val k = checkNotNull(veri(e).izinPenceresi) { "ayara yönlendiren pencere açılmalı" }
        assertEquals(HatirlatmaSorunu.KESIN_ALARM_IZNI_YOK, k.sorun)
        assertTrue(plan.getBoolean(IzinPlani.KESIN_ALARM_ACIKLANDI, false))
        assertTrue("Sahne penceresi açılmalı", pencereAcik())
        assertNull(istenen(e))

        e.izinAyariAc(k)
        bekle()
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, shadowOf(e).nextStartedActivity?.action)
        assertNull(veri(e).izinPenceresi)
        assertFalse(pencereAcik())
        e.izinAyariAc(k)
        assertNull(shadowOf(e).nextStartedActivity)

        // Açıklama bir kez: sonraki hatırlatmalı kayıtta pencere yok.
        e.kaydedildi(kayit(hatirlatma = true))
        bekle()
        assertNull(veri(e).izinPenceresi)
    }

    /** Pencerenin "Vazgeç"i: yalnız kapatır, ayar açılmaz. */
    @Test
    fun ayarPenceresindeVazgecYalnizKapatir() {
        shadowOf(uygulama).grantPermissions(HatirlatmaDurumu.BILDIRIM_IZNI)
        val e = ac(kesinAlarm = false)
        e.kaydedildi(kayit(hatirlatma = true))
        bekle()
        e.izinPenceresiKapat(veri(e).izinPenceresi!!)
        bekle()
        assertNull(veri(e).izinPenceresi)
        assertFalse(pencereAcik())
        assertNull(shadowOf(e).nextStartedActivity)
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

    /**
     * Uyarı şeridi, iki retten sonra (işaret var, Android gerekçe göstermiyor): sessiz kalacak istek yerine bildirim
     * ayarına yönlendiren pencere; düğme ayarı açar. Eski Sahne kodunun kendi işaretiyle (ayrı dosya) bu ayrım yoktu.
     */
    @Test
    fun uyaridaKaliciRettenSonraAyarPenceresi() {
        val e = ac(soruldu = true)
        e.uyariCoz(izinUyarisi)
        bekle()
        assertNull("kalıcı retten sonra istek sessiz kalır", istenen(e))
        val k = checkNotNull(veri(e).izinPenceresi) { "ayara yönlendiren pencere açılmalı" }
        assertEquals(HatirlatmaSorunu.BILDIRIM_IZNI_YOK, k.sorun)
        assertTrue(pencereAcik())
        e.izinAyariAc(k)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(e).nextStartedActivity?.action)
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

        shadowOf(e).setShouldShowRequestPermissionRationale(HatirlatmaDurumu.BILDIRIM_IZNI, true)
        e.uyariCoz(izinUyarisi)
        bekle()
        assertEquals(listOf(HatirlatmaDurumu.BILDIRIM_IZNI), istenen(e))
        assertNull(veri(e).izinPenceresi)
    }
}
