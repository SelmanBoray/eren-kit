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
import dev.eren.ajanda.ezber.plan.Gerekce
import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.MesajOkuyucu
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.PlanFisi
import dev.eren.ajanda.gozlem.PlanOlcumu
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
 * Grupta bildirilen olay uçtan uca (kullanıcı kararı; EZBER.md §4.2 "bildirim", §4.8, §8.3): sahte bir grup mesajlaşma
 * bildirimi ("yarın 10'da toplantı var") gerçek okuyucudan, tanıyıcıdan, takipçiden ve fiş defterinden geçer; fiş
 * "Toplantı (Kurgu Proje Ekibi grubunda)" başlığı ve iki saat seçeneğiyle görünür. Gönderenin adı hiçbir yere girmez.
 * "Ekle" denince kayıt yalnız şablon başlığı, günü ve seçilen saati taşır. Görüntüler açık ve koyu. Grup, üye ve
 * uygulama adları uydurmadır; ileti perşembe 12 Mart 2026 14:05'te gelir.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ezber.GrupBildirimFisiGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PlanFisleriGoruntuTest.ORTA)
class GrupBildirimFisiGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val u: Context = ApplicationProvider.getApplicationContext()
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val iletiMs = LocalDateTime.of(2026, 3, 12, 14, 5).atZone(dilim).toInstant().toEpochMilli()
    private val grup = "Kurgu Proje Ekibi"
    private val baslik = "Toplantı (Kurgu Proje Ekibi grubunda)"
    private var defter = MesajPlanDefteri(BellekGozlemDeposu())

    @After
    fun kapat() = defter.ac(false)

    private fun an(g: Int, s: Int) = LocalDateTime.of(2026, 3, g, s, 0)

    private val ben = Person.Builder().setName("Ben").setKey("ben").build()
    private val uye1 = Person.Builder().setName("Kurgu Üye").setKey("u1").build()
    private val uye2 = Person.Builder().setName("Kurgu Öteki").setKey("u2").build()

    /** Grup bildirimi: iletiler (metin, gönderen; `null` kullanıcının kendisi), bir dakika arayla. */
    private fun bildirim(vararg iletiler: Pair<String, Person?>): Notification {
        val stil = Notification.MessagingStyle(ben).setConversationTitle(grup).setGroupConversation(true)
        iletiler.forEachIndexed { i, (m, p) -> stil.addMessage(Notification.MessagingStyle.Message(m, iletiMs - (iletiler.size - 1 - i) * 60_000L, p)) }
        return Notification.Builder(u, "kanal").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(grup)
            .setCategory(Notification.CATEGORY_MESSAGE).setStyle(stil).build()
    }

    private fun fisler(vararg iletiler: Pair<String, Person?>): List<PlanFisi> {
        defter.ac(false)
        defter = MesajPlanDefteri(BellekGozlemDeposu()).also { it.ac(true) }
        val b = defter.baglam(iletiMs, dilim)
        val o = MesajOkuyucu.oku(bildirim(*iletiler), "com.ornek.mesaj", iletiMs, null, null, b)
        defter.kaydet(b, o, iletiMs)
        return defter.fisler(iletiMs).map { it.copy(uygulama = "Örnek Mesaj") }
    }

    private fun ciz(f: PlanFisi, koyu: Boolean) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        PlanFisleriCizimi(listOf(f), PlanOlcumu(0, 0), emptyMap(), hepsi = false, {}, { _, _ -> }, {}, {})
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/ezber/$ad.png")

    @Test
    fun grupIletisiFisOlur() {
        val f = fisler("yarın 10'da toplantı var" to uye1).single()
        assertFalse("bildirilen olay kesin sayılmaz", f.kesin)
        assertTrue(f.grup && f.bildirim && Gerekce.GRUP in f.gerekceler)
        assertEquals(baslik, f.baslik)
        assertEquals(grup, f.konusmaAdi)
        assertEquals(Etkinlik.TOPLANTI, f.etkinlik)
        assertEquals(listOf(an(13, 10), an(13, 22)), f.secenekler)
        assertEquals("yarın 10'da", f.ifade)
        assertFalse("gönderenin adı saklanmaz", f.toString().contains("Kurgu Üye"))
        ciz(f, koyu = false)
        kural.onAllNodesWithTag(PLAN_FISI_ETIKETI).assertCountEquals(1)
        kural.onNodeWithText(baslik).assertExists()
        kural.onNodeWithText("Örnek Mesaj · Kurgu Proje Ekibi · 14:05").assertExists()
        kural.onNodeWithText(PlanFisMetni.SAAT_SEC).assertExists()
        kural.onNodeWithText("10:00").assertExists()
        kural.onNodeWithText("22:00").assertExists()
        kural.onNodeWithContentDescription("Öneri, bildirimden: $baslik, Cum 13 Mar.").assertExists()
        kural.onNodeWithText(PlanFisMetni.EKLE).assertIsNotEnabled()
        yakala("ezber_grup_bildirim_fisi")
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun grupIletisiFisOlurKoyu() {
        ciz(fisler("yarın 10'da toplantı var" to uye1).single(), koyu = true)
        yakala("ezber_grup_bildirim_fisi_koyu")
    }

    /** "Ekle": kayıt şablon başlığı, günü ve seçilen saati taşır; iletinin ve gönderenin sözleri kayda girmez. */
    @Test
    fun eklenenKayitYalnizSablonTasir() {
        val f = fisler("yarın 10'da toplantı var" to uye1).single()
        val yuz = SahteYuz()
        PlanFisKaydi.ekle(f, an(13, 10), yuz, defter, iletiMs)
        val kayit = yuz.kayitlar.values.single().toString()
        assertTrue(kayit, kayit.contains(baslik) && kayit.contains("2026-03-13") && kayit.contains("10:00"))
        assertFalse(kayit, kayit.contains("yarın") || kayit.contains("10'da") || kayit.contains("toplantı var") || kayit.contains("Kurgu Üye"))
        assertEquals("kesin olmayan fiş ölçüm kapısına girmez", PlanOlcumu(0, 0), defter.olcum())
        assertTrue(defter.fisler(iletiMs).isEmpty())
    }

    /** İki üye aynı olayı yazar: tek fiş. Bir üyeye adıyla söylenen, kullanıcının kendi iletisi: fiş yok. */
    @Test
    fun yinelemeVeOlmayanlar() {
        val tek = fisler("yarın 10'da toplantı var" to uye1, "arkadaşlar yarın sabah 10'da toplantı var" to uye2).single()
        assertEquals(listOf(an(13, 10)), tek.secenekler)
        assertEquals(baslik, tek.baslik)
        for (m in listOf("Ayşe yarın 9'da nöbetin var", "yarın 9da nöbetin var", "satış ekibi yarın 10da toplantınız var",
            "yarın 10'da toplantı var mı", "yarın 10da toplantım var")) {
            assertEquals(m, emptyList<PlanFisi>(), fisler(m to uye1))
        }
        assertEquals("kullanıcının kendi iletisi", emptyList<PlanFisi>(), fisler("yarın 10'da toplantı var" to null))
    }
}
