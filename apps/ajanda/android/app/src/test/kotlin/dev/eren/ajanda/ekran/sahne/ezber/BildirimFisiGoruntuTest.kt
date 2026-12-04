package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import android.app.Notification
import android.app.Person
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ezber.plan.Etkinlik
import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.MesajOkuyucu
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.PlanFisi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Bildirilen olayın fişi uçtan uca (EZBER.md §4.2 "bildirim", §4.3, §4.8, §8.3): sahte bir mesajlaşma bildirimi
 * ("yarın 9da görüşme var": parçasız saatin olağan okuması yok) gerçek okuyucudan, tanıyıcıdan, takipçiden ve fiş
 * defterinden geçer; fiş ekranda "Görüşme (Kurgu Arkadaş yazdı)" başlığı ve iki saat seçeneğiyle görünür; "Ekle" denince
 * kayıt yalnız şablon başlığı, günü ve seçilen saati taşır. Anı açık bildirim ("yarın 9da iş var") kesindir: otomatik
 * ekleme kapalıyken tek saatli kesin fiş olur (açıkken kendiliğinden eklenir, `KendiligindenEklemeTest`). Görüntüler
 * açık ve koyu. Konuşma ve uygulama adı uydurmadır; ileti perşembe 12 Mart 2026 14:05'te gelir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ezber.BildirimFisiGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PlanFisleriGoruntuTest.ORTA)
class BildirimFisiGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val u: Context = ApplicationProvider.getApplicationContext()
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val iletiMs = LocalDateTime.of(2026, 3, 12, 14, 5).atZone(dilim).toInstant().toEpochMilli()
    private val ad = "Kurgu Arkadaş"
    private var defter = MesajPlanDefteri(BellekGozlemDeposu())

    @After
    fun kapat() = defter.ac(false)

    private fun an(g: Int, s: Int) = LocalDateTime.of(2026, 3, g, s, 0)

    private fun bildirim(metin: String, benden: Boolean): Notification {
        val ben = Person.Builder().setName("Ben").setKey("ben").build()
        val karsi = Person.Builder().setName(ad).setKey("k1").build()
        val stil = Notification.MessagingStyle(ben).addMessage(Notification.MessagingStyle.Message(metin, iletiMs, if (benden) null else karsi))
        return Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(ad)
            .setCategory(Notification.CATEGORY_MESSAGE).setStyle(stil).build()
    }

    /** Bildirimin geçtiği yol: okuyucu (kapı açık), takipçi, defter; ekranın gördüğü fişler (uygulama adı kapının işi). */
    private fun fisler(metin: String, benden: Boolean = false): List<PlanFisi> {
        defter.ac(false)
        defter = MesajPlanDefteri(BellekGozlemDeposu()).also { it.ac(true) }
        val b = defter.baglam(iletiMs, dilim)
        val o = MesajOkuyucu.oku(bildirim(metin, benden), "com.ornek.mesaj", iletiMs, null, null, b)
        defter.kaydet(b, o, iletiMs)
        return defter.fisler(iletiMs).map { it.copy(uygulama = "Örnek Mesaj") }
    }

    private fun ciz(f: PlanFisi, koyu: Boolean) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        PlanFisleriCizimi(listOf(f), emptyMap(), hepsi = false, {}, { _, _ -> }, {}, {})
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/ezber/$ad.png")

    @Test
    fun belirsizSaatliBildirimFisOlur() {
        val f = fisler(BELIRSIZ).single()
        assertFalse("olağan okuması olmayan saat kesin sayılmaz", f.kesin || f.otomatikUygun)
        assertEquals("Görüşme (Kurgu Arkadaş yazdı)", f.baslik)
        assertEquals(Etkinlik.GORUSME, f.etkinlik)
        assertEquals(listOf(an(13, 9), an(13, 21)), f.secenekler)
        assertEquals("yarın 9da", f.ifade)
        ciz(f, koyu = false)
        kural.onAllNodesWithTag(PLAN_FISI_ETIKETI).assertCountEquals(1)
        kural.onNodeWithText("Görüşme (Kurgu Arkadaş yazdı)").assertExists()
        kural.onNodeWithText("Örnek Mesaj · Kurgu Arkadaş · 14:05").assertExists()
        kural.onNodeWithText(PlanFisMetni.SAAT_SEC).assertExists()
        kural.onNodeWithText("09:00").assertExists()
        kural.onNodeWithText("21:00").assertExists()
        kural.onNodeWithContentDescription("Öneri, bildirimden: Görüşme (Kurgu Arkadaş yazdı), Cum 13 Mar.").assertExists()
        // Saat seçilmeden "Ekle" etkisiz (§8.3).
        kural.onNodeWithText(PlanFisMetni.EKLE).assertIsNotEnabled()
        yakala("ezber_bildirim_fisi")
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun belirsizSaatliBildirimFisOlurKoyu() {
        ciz(fisler(BELIRSIZ).single(), koyu = true)
        yakala("ezber_bildirim_fisi_koyu")
    }

    /** "Ekle": kayıt şablon başlığı, günü ve seçilen saati taşır; iletinin sözleri kayda girmez. */
    @Test
    fun eklenenKayitYalnizSablonTasir() {
        val f = fisler(BELIRSIZ).single()
        val yuz = SahteYuz()
        PlanFisKaydi.ekle(f, an(13, 9), yuz, defter, iletiMs)
        val kayit = yuz.kayitlar.values.single().toString()
        assertTrue(kayit, kayit.contains("Görüşme (Kurgu Arkadaş yazdı)") && kayit.contains("2026-03-13") && kayit.contains("09:00"))
        assertFalse(kayit, kayit.contains("yarın") || kayit.contains("9da") || kayit.contains("görüşme var"))
        assertTrue(defter.fisler(iletiMs).isEmpty())
    }

    /**
     * Yakın biçimler aynı yoldan; günü, saati ve başlığı doğru. Anı açık olan kesin ve otomatik eklemeye uygun (defter
     * yolu: otomatik ekleme kapalıyken böyle fiş olur). Bildirim olmayanlar fiş doğurmaz.
     */
    @Test
    fun yakinBicimlerVeOlmayanlar() {
        val dokuz = listOf(an(13, 9))
        for ((m, beklenen) in listOf(
            "yarın 9da iş var" to dokuz, "yarın 9'da iş var" to dokuz, "yarın saat 9da iş var" to dokuz,
            "yarın 9'da işin var" to dokuz, "yarın sabah 9da iş var" to dokuz, "yarın akşam 9'da iş var" to listOf(an(13, 21)),
        )) {
            val f = fisler(m).single()
            assertEquals(m, beklenen, f.secenekler)
            assertEquals(m, "İş (Kurgu Arkadaş yazdı)", f.baslik)
            assertTrue(m, f.kesin && f.otomatikUygun && f.bildirim)
        }
        val nobet = fisler("yarın sabah 8'de nöbetin var").single()
        assertEquals("Nöbet (Kurgu Arkadaş yazdı)", nobet.baslik)
        assertEquals("Cum 13 Mar · 08:00", PlanFisMetni.zaman(nobet))
        val sinav = fisler("cumartesi 10'da sınav var").single()
        assertEquals("Sınav (Kurgu Arkadaş yazdı)", sinav.baslik)
        assertEquals(listOf(an(14, 10)), sinav.secenekler)
        val toplanti = fisler("cumartesi 10'da toplantı var").single()
        assertEquals(listOf(an(14, 10), an(14, 22)), toplanti.secenekler)
        assertFalse(toplanti.kesin)
        for (m in listOf("yarın 9da maç var", "yarın 9'da işim var", "9'da iş var mı", "dün 9'da iş vardı")) {
            assertEquals(m, emptyList<PlanFisi>(), fisler(m))
        }
        assertEquals("kullanıcının kendi iletisi", emptyList<PlanFisi>(), fisler("yarın 9da iş var", benden = true))
    }

    private companion object {
        /** Kabul örneği: parçasız 9'un görüşme için olağan okuması yok, iki seçenekli fiş. */
        const val BELIRSIZ = "yarın 9da görüşme var"
    }
}
