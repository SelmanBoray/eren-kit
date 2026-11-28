package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.content.Context
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.alarm.HatirlatmaDurumu
import dev.eren.ajanda.alarm.HatirlatmaSorunu
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.alarm.IzinPlani
import dev.eren.ajanda.ekran.HatirlatmaUyarilari
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * İzin anının ayara yönlendiren penceresi gerçek Sahne etkinliğinde (Compose test kuralı; etkinlik kendi içeriğini
 * kurar): karar gelince pencere düğümü görünür (planın başlığı başlık olarak, açıklaması), ayar düğmesine dokunmak
 * `cozumNiyeti`'nin ayarını açar ve pencereyi kapatır; aynı kararla ikinci kez ayar açılmaz. "Vazgeç" yalnız kapatır.
 * Kalıcı işaretler etkinlik kurulduktan sonra, karardan önce yazılır (`IzinPlani.oku` her kararda okur).
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneIzinPenceresiAkisTest {
    @get:Rule
    val kural = createAndroidComposeRule<SahneEtkinligi>()

    private val uygulama get() = ApplicationProvider.getApplicationContext<Application>()
    private val plan get() = uygulama.getSharedPreferences("ajanda_ekran", Context.MODE_PRIVATE)
    private val e get() = kural.activity
    private val veri get() = ViewModelProvider(e)[SahneEtkinligi.Veri::class.java]

    private fun isaretler(soruldu: Boolean) {
        plan.edit().putBoolean(IzinPlani.ISARET_GUVENILIR, true).putBoolean(IzinPlani.BILDIRIM_SORULDU, soruldu).commit()
    }

    private fun kayit() = FormSonucu.Kaydedildi("k1", FormIstegi.Kip.YENI, null, true, "eklendi")

    private val izinUyarisi = HatirlatmaUyarilari.Uyari(
        HatirlatmaSorunu.BILDIRIM_IZNI_YOK, "Bildirim izni yok", "", "İzin ver", HatirlatmaUyarilari.Cozum.IZIN_ISTE, true,
    )

    private fun pencerede(metin: String) = kural.onNode(hasText(metin).and(hasAnyAncestor(isDialog())))

    private fun pencereYok() = kural.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty()

    /** Pencere açık ve kararın metinlerini gösteriyor; karar döner. */
    private fun pencereAcik(sorun: HatirlatmaSorunu): IzinKarari.AyaraYonlendir {
        kural.waitForIdle()
        val k = checkNotNull(veri.izinPenceresi) { "ayara yönlendiren karar yok" }
        assertEquals(sorun, k.sorun)
        kural.onNode(hasText(k.baslik).and(hasAnyAncestor(isDialog())).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))
            .assertIsDisplayed()
        pencerede(k.aciklama).assertIsDisplayed()
        pencerede("Vazgeç").assertIsDisplayed()
        return k
    }

    /** Ayar düğmesi gerçek dokunuşla: ayar açılır, pencere kapanır; aynı kararla ikinci kez ayar açılmaz. */
    private fun ayarDugmesiBirKez(k: IzinKarari.AyaraYonlendir, eylem: String) {
        assertNull("pencere açılırken ayar açılmamalı", shadowOf(e).nextStartedActivity)
        pencerede(k.dugme).performClick()
        kural.waitForIdle()
        assertEquals(eylem, shadowOf(e).nextStartedActivity?.action)
        assertNull(veri.izinPenceresi)
        assertTrue("pencere kapanmalı", pencereYok())
        kural.runOnUiThread { e.izinAyariAc(k) }
        kural.waitForIdle()
        assertNull("ikinci kez ayar açılmamalı", shadowOf(e).nextStartedActivity)
    }

    /** Kayıt anı: bildirim izni var, kesin alarm yok. Açıklama bir kez (işaret); sonraki kayıtta pencere yok. */
    @Test
    fun kayittaAyarPenceresiGorunurDugmeAyariBirKezAcar() {
        isaretler(soruldu = false)
        shadowOf(uygulama).grantPermissions(HatirlatmaDurumu.BILDIRIM_IZNI)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        kural.runOnUiThread { e.kaydedildi(kayit()) }
        val k = pencereAcik(HatirlatmaSorunu.KESIN_ALARM_IZNI_YOK)
        assertTrue(plan.getBoolean(IzinPlani.KESIN_ALARM_ACIKLANDI, false))
        assertNull(shadowOf(e).lastRequestedPermission)
        ayarDugmesiBirKez(k, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)

        kural.runOnUiThread { e.kaydedildi(kayit()) }
        kural.waitForIdle()
        assertNull(veri.izinPenceresi)
        assertTrue(pencereYok())
    }

    /**
     * Uyarı şeridi, iki retten sonra (işaret var, Android gerekçe göstermiyor): sessiz kalacak istek yerine bildirim
     * ayarına yönlendiren pencere; düğme ayarı bir kez açar. Eski Sahne kodunun kendi işaretiyle (ayrı dosya) bu ayrım yoktu.
     */
    @Test
    fun uyaridaKaliciRettenSonraAyarPenceresi() {
        isaretler(soruldu = true)
        kural.runOnUiThread { e.uyariCoz(izinUyarisi) }
        val k = pencereAcik(HatirlatmaSorunu.BILDIRIM_IZNI_YOK)
        assertNull("kalıcı retten sonra istek sessiz kalır", shadowOf(e).lastRequestedPermission)
        ayarDugmesiBirKez(k, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    }

    /** "Vazgeç": yalnız kapatır, ayar açılmaz. */
    @Test
    fun vazgecYalnizKapatir() {
        isaretler(soruldu = true)
        kural.runOnUiThread { e.uyariCoz(izinUyarisi) }
        pencereAcik(HatirlatmaSorunu.BILDIRIM_IZNI_YOK)
        pencerede("Vazgeç").performClick()
        kural.waitForIdle()
        assertNull(veri.izinPenceresi)
        assertTrue(pencereYok())
        assertNull(shadowOf(e).nextStartedActivity)
    }
}
