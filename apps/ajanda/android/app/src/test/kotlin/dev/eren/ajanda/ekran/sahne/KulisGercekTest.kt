package dev.eren.ajanda.ekran.sahne

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.app.job.JobScheduler
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Process
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.kulis.KULIS_KOCANI
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_IZIN_NOTU
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KAYNAKLAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KOCANLAR
import dev.eren.ajanda.gozlem.GozlemIsi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUsageStatsManager

/**
 * Kulis gerçek uygulama yolunda (Sahne etkinliği, gerçek gözlem motoru `Gozlem.motor`, gerçek çekirdek, Robolectric'in
 * AppOps ve UsageStats gölgeleri): Bugün'deki koçandan açılır, kullanım erişimi yokken izin notunu gösterir (çökmeden);
 * izin verilip etkinlik öne dönünce veri yeniden okunur ve halka dolar; geri tuşu Bugün'e döner. Ayrıca birleşik
 * manifestte Kulis'in izinleri ve işi var.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisGercekTest {
    private val uygulama get() = ApplicationProvider.getApplicationContext<Application>()

    private fun kullanimIzni(mod: Int) {
        val ops = uygulama.getSystemService(AppOpsManager::class.java)
        shadowOf(ops).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), uygulama.packageName, mod)
    }

    private val compose = createAndroidComposeRule<SahneEtkinligi>()

    // Etkinlik kurulmadan önce: kullanım erişimi kapalı.
    @get:Rule
    val kurallar: RuleChain = RuleChain.outerRule(object : TestWatcher() {
        override fun starting(description: Description) = kullanimIzni(AppOpsManager.MODE_IGNORED)
    }).around(compose)

    private val kulis = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, KulisMetin.KULIS)
    private fun var_(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun kocandanAcilirIzinGelinceDolarGeriDoner() {
        compose.waitUntil(20_000) { var_(hasTestTag(KULIS_KOCANI)) }
        compose.onNodeWithTag(KULIS_KOCANI).performClick()
        compose.waitUntil(30_000) { var_(hasTestTag(HALKA_IZIN_NOTU)) }

        // Kullanıcı "Kullanım erişimi"ni açtı ve telefonu kullandı; uygulamaya döner.
        kullanimIzni(AppOpsManager.MODE_ALLOWED)
        val simdi = System.currentTimeMillis()
        val usm = shadowOf(uygulama.getSystemService(UsageStatsManager::class.java))
        fun olay(tur: Int, an: Long, paket: String? = null) = usm.addEvent(
            ShadowUsageStatsManager.EventBuilder.buildEvent().setEventType(tur).setTimeStamp(an).apply { if (paket != null) setPackage(paket) }.build(),
        )
        olay(15, simdi - 50 * 60_000) // SCREEN_INTERACTIVE
        olay(18, simdi - 50 * 60_000 + 2_000) // KEYGUARD_HIDDEN
        olay(UsageEvents.Event.ACTIVITY_RESUMED, simdi - 49 * 60_000, "com.ornek.okur")
        olay(UsageEvents.Event.ACTIVITY_PAUSED, simdi - 20 * 60_000, "com.ornek.okur")
        olay(16, simdi - 20 * 60_000 + 1_000) // SCREEN_NON_INTERACTIVE
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(30_000) { !var_(hasTestTag(HALKA_IZIN_NOTU)) }
        assertTrue(var_(hasTestTag(HALKA)))
        // Gerçek yuvalar: sayfanın sonundaki Kulisin kaynakları da kurulmuş (bölümler gerçek motorla çökmeden çizildi).
        assertTrue(var_(hasTestTag(KAYNAKLAR_ETIKETI)))
        assertTrue(var_(hasTestTag(KOCANLAR)))

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitUntil(10_000) { !var_(kulis) }
        assertTrue(var_(hasTestTag(KULIS_KOCANI)))
    }

    /** Birleşik manifest: kullanım ve adım izinleri, başlatıcı görünürlüğü ve JobScheduler izniyle gözlem işi. */
    @Test
    fun manifesteKulisinIzinleriVeIsiVar() {
        val pm = uygulama.packageManager
        @Suppress("DEPRECATION")
        val izinler = pm.getPackageInfo(uygulama.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toList()
        assertTrue(Manifest.permission.PACKAGE_USAGE_STATS in izinler)
        assertTrue(Manifest.permission.ACTIVITY_RECOGNITION in izinler)
        assertTrue(Manifest.permission.RECEIVE_BOOT_COMPLETED in izinler)
        @Suppress("DEPRECATION")
        val is_ = pm.getServiceInfo(ComponentName(uygulama, GozlemIsi::class.java), 0)
        assertEquals("android.permission.BIND_JOB_SERVICE", is_.permission)
    }
}

/** Uygulama açılışı gözlem motorunu kurar: saatlik, kalıcı örnekleme işi zamanlanır. */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = dev.eren.ajanda.AjandaUygulamasi::class, qualifiers = TELEFON)
class AjandaUygulamasiKulisTest {
    @Test
    fun acilistaGozlemIsiKurulur() {
        val u = ApplicationProvider.getApplicationContext<Application>()
        val is_ = u.getSystemService(JobScheduler::class.java).getPendingJob(GozlemIsi.IS_NO)
        assertNotNull(is_)
        assertEquals(GozlemIsi.PERIYOT_MS, is_!!.intervalMillis)
        assertTrue(is_.isPersisted)
    }
}
