package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.KokenNotu
import dev.eren.ajanda.ezber.plan.Etkinlik
import dev.eren.ajanda.gozlem.EklenenPlan
import dev.eren.ajanda.gozlem.GeriAlmaDurumu
import dev.eren.ajanda.gozlem.GeriAlmaSonucu
import dev.eren.ajanda.gozlem.OtomatikDurumu
import dev.eren.ajanda.gozlem.OtomatikHal
import dev.eren.ajanda.gozlem.OtomatikMetni
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Kendiliğinden eklemenin Ezber ekranı (EZBER.md §4.4, §4.6, §8.4, §8.2.7; Z7): "Son eklenenler" (açık ve geri alınmış
 * satırlar, özet satırı), "Otomatik ekleme" anahtarı üç kipte ve eski serviste, geri almanın sorusu ve sayfanın
 * tamamı; açık ve koyu, büyük yazı ve 320 dp. Davranış sahte kapıyla: geri alma (sorulu ve sorusuz), anahtar. Ölçüm
 * kapısı ve onun "açıldı" duyurusu 2026-12-04'te kalktı (kip baştan açık). Konuşma ve uygulama adları uydurmadır;
 * an Perşembe 12 Mart 2026.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ezber.SonEklenenlerGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PlanFisleriGoruntuTest.ORTA)
class SonEklenenlerGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val dilim = ZoneId.of("Europe/Istanbul")
    private fun ms(g: Int, s: Int, d: Int = 0) = LocalDateTime.of(2026, 3, g, s, d).atZone(dilim).toInstant().toEpochMilli()

    private fun plan(id: String, ad: String, an: LocalDateTime, baslik: String, ileti: Long, geri: Long? = null) = EklenenPlan(
        kayitId = id, id = "k_$id|1", konusmaKimligi = "k_$id", konusmaAdi = ad, paket = "com.ornek.mesaj", an = an, dilim = dilim,
        etkinlik = Etkinlik.KAHVE, baslik = baslik, iletiAniMs = ileti, eklenmeMs = ileti + 60_000, geriAlindiMs = geri,
    )

    private val yemek = SonEklenen(plan("r1", "Kurgu Arkadaş", LocalDateTime.of(2026, 3, 14, 20, 0), "Kurgu Arkadaş ile yemek", ms(12, 9, 41)), "Örnek Mesaj")
    private val kahve = SonEklenen(plan("r2", "Örnek Komşu", LocalDateTime.of(2026, 3, 13, 15, 30), "Örnek Komşu ile kahve", ms(11, 18, 2)), "Örnek Mesaj")
    private val sinema = SonEklenen(
        plan("r3", "Deneme Ablası", LocalDateTime.of(2026, 3, 10, 21, 0), "Deneme Ablası ile sinema", ms(9, 12, 15), geri = ms(9, 13, 0)),
        null,
    )
    private val uclu = listOf(yemek, kahve, sinema)

    private fun durum(hal: OtomatikHal, eski: Boolean = false, n: Int = 7, k: Int = 1) =
        OtomatikDurumu(hal = hal, durduMs = null, servisGuncelDegil = eski, son30GunEklenen = n, son30GunGeriAlinan = k)

    /** Kapı: çağrıları sayar; [degistirilmis]'teki kayıt zorlanmadan geri alınmaz. */
    private class SahteKapi(var d: OtomatikDurumu?, var l: List<SonEklenen>) : OtomatikKapisi {
        val secimler = mutableListOf<Boolean>()
        val geriAlmalar = mutableListOf<Pair<String, Boolean>>()
        var degistirilmis = emptySet<String>()
        var durdur = false

        override fun durum() = d
        override fun eklenenler() = l
        override fun geriAl(kayitId: String, zorla: Boolean): GeriAlmaSonucu {
            geriAlmalar += kayitId to zorla
            val b = l.first { it.plan.kayitId == kayitId }.plan.baslik
            if (!zorla && kayitId in degistirilmis) return GeriAlmaSonucu(GeriAlmaDurumu.DEGISTIRILMIS, baslik = b)
            l = l.map { if (it.plan.kayitId == kayitId) it.copy(plan = it.plan.copy(geriAlindiMs = 1L)) else it }
            if (durdur) d = d?.copy(hal = OtomatikHal.DURDU)
            return GeriAlmaSonucu(GeriAlmaDurumu.GERI_ALINDI, kendiniDurdurdu = durdur, baslik = b)
        }
        override fun sec(acik: Boolean) {
            secimler += acik
            d = d?.copy(hal = if (acik) OtomatikHal.ACIK else OtomatikHal.KAPATILDI)
        }
    }

    private lateinit var od: OtomatikDenetleyici
    private val tost = TostDurumu()

    /** Bölüm ve anahtar denetleyiciyle (Unconfined: eylem hemen biter). */
    private fun canli(kapi: SahteKapi, koyu: Boolean = false) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                val kapsam = rememberCoroutineScope()
                val d = remember { OtomatikDenetleyici(kapi, Dispatchers.Unconfined, kapsam, tost).also { od = it } }
                LaunchedEffect(d) { d.yukle() }
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        SonEklenenlerBolumu(d)
                        Spacer(Modifier.height(40.dp))
                        OtomatikAnahtarSatiri(d)
                    }
                }
                OtomatikSoruPenceresi(d)
            }
        }
        kural.waitForIdle()
    }

    /** Durumsuz çizim: anahtarın üç kipi ve eski servis alt alta. */
    private fun anahtarlar(koyu: Boolean) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                        for (h in OtomatikHal.entries) {
                            OtomatikAnahtarCizimi(durum(h), mesgul = false) {}
                            Spacer(Modifier.height(24.dp))
                        }
                        OtomatikAnahtarCizimi(durum(OtomatikHal.ACIK, eski = true), mesgul = false) {}
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/ezber/$ad.png")

    @Test
    fun listeAcikVeOzet() {
        canli(SahteKapi(durum(OtomatikHal.ACIK), uclu))
        kural.onNodeWithText(OtomatikEklemeMetni.BOLUM).assertExists()
        kural.onAllNodesWithTag(geriAlEtiketi("r3")).assertCountEquals(0)
        kural.onNodeWithTag(geriAlEtiketi("r1")).assertExists()
        kural.onNodeWithText("Otomatik ekleme açık · son 30 günde 7 plan, 1'i geri alındı").assertExists()
        kural.onAllNodesWithText("ölçül", substring = true).assertCountEquals(0)
        kural.onNodeWithText("Örnek Mesaj · Kurgu Arkadaş · 09:41").assertExists()
        kural.onNodeWithContentDescription("Deneme Ablası ile sinema, Sal 21:00, bildirimden: Deneme Ablası · 12:15, geri alındı").assertExists()
        kural.onNodeWithText("Cmt 20:00").assertExists()
        yakala("ezber_son_eklenenler")
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun listeAcikKoyu() {
        canli(SahteKapi(durum(OtomatikHal.ACIK), uclu), koyu = true)
        yakala("ezber_son_eklenenler_koyu")
    }

    @Config(fontScale = 2f)
    @Test
    fun listeBuyukYazi() {
        canli(SahteKapi(durum(OtomatikHal.ACIK), uclu))
        yakala("ezber_son_eklenenler_buyuk_yazi")
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.DAR)
    @Test
    fun listeDar320() {
        canli(SahteKapi(durum(OtomatikHal.ACIK), uclu))
        // Geri alınan satırın başlığı da kesilmez (üstü çizili ama okunur).
        val n = kural.onNodeWithText("Deneme Ablası ile sinema", useUnmergedTree = true).fetchSemanticsNode()
        val l = mutableListOf<TextLayoutResult>()
        n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(l)
        assertFalse("geri alınan başlık kesildi", l.single().hasVisualOverflow)
        yakala("ezber_son_eklenenler_dar_320")
    }

    /**
     * Kip açık, listede plan yok: bölüm başlıkla durur, özet satırı sıfırı doğal söyler. On dört günden eski eklenen
     * varsa başlığın altında listenin neden boş olduğu söylenir.
     */
    @Test
    fun bosListeBaslikli() {
        canli(SahteKapi(durum(OtomatikHal.ACIK, n = 0, k = 0), emptyList()))
        kural.onNodeWithText(OtomatikEklemeMetni.BOLUM).assertExists()
        kural.onNodeWithText("Otomatik ekleme açık · son 30 günde eklediğim plan yok").assertExists()
        kural.onAllNodesWithText(OtomatikEklemeMetni.BOS_LISTE).assertCountEquals(0)
        yakala("ezber_son_eklenenler_bos")
    }

    @Test
    fun bosListeEskiEklenenVar() {
        canli(SahteKapi(durum(OtomatikHal.ACIK, n = 3, k = 0), emptyList()))
        kural.onNodeWithText(OtomatikEklemeMetni.BOLUM).assertExists()
        kural.onNodeWithText(OtomatikEklemeMetni.BOS_LISTE).assertExists()
        kural.onNodeWithText("Otomatik ekleme açık · son 30 günde 3 plan, hiçbiri geri alınmadı").assertExists()
        yakala("ezber_son_eklenenler_bos_eski")
    }

    /** Kapatılmış: satır yok, özet satırı yok, anahtar kapalı; açmak açar, özet satırı döner; kapatmak kapatır. */
    @Test
    fun kapatilmisVeYenidenAc() {
        val kapi = SahteKapi(durum(OtomatikHal.KAPATILDI), emptyList())
        canli(kapi)
        kural.onAllNodesWithText(OtomatikEklemeMetni.BOLUM).assertCountEquals(0)
        kural.onNodeWithTag(OTOMATIK_OZET_ETIKETI).assertDoesNotExist()
        kural.onNodeWithText(OtomatikEklemeMetni.KAPATILDI_CUMLESI).assertExists()
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).assertIsOff()
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).performClick()
        kural.waitForIdle()
        assertEquals(listOf(true), kapi.secimler)
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).assertIsOn()
        kural.onNodeWithText(OtomatikEklemeMetni.ACIK_CUMLESI).assertExists()
        kural.onNodeWithText("Otomatik ekleme açık · son 30 günde 7 plan, 1'i geri alındı").assertExists()
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).performClick()
        kural.waitForIdle()
        assertEquals(listOf(true, false), kapi.secimler)
        kural.onNodeWithText(OtomatikEklemeMetni.KAPATILDI_CUMLESI).assertExists()
        kural.onNodeWithTag(OTOMATIK_OZET_ETIKETI).assertDoesNotExist()
    }

    /** Kendini durdurdu: cümle anahtarın altında; açmak yeniden açar. */
    @Test
    fun durduVeYenidenAc() {
        val kapi = SahteKapi(durum(OtomatikHal.DURDU), listOf(sinema, kahve.copy(plan = kahve.plan.copy(geriAlindiMs = 5L))))
        canli(kapi)
        kural.onNodeWithText(OtomatikMetni.DURDU + " " + OtomatikEklemeMetni.YENIDEN_AC).assertExists()
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).assertIsOff()
        kural.onNodeWithTag(OTOMATIK_OZET_ETIKETI).assertDoesNotExist()
        yakala("ezber_otomatik_durdu")
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).performClick()
        kural.waitForIdle()
        assertEquals(listOf(true), kapi.secimler)
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).assertIsOn()
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun durduKoyu() {
        canli(SahteKapi(durum(OtomatikHal.DURDU), listOf(sinema)), koyu = true)
        yakala("ezber_otomatik_durdu_koyu")
    }

    @Test
    fun anahtarKipleri() {
        anahtarlar(koyu = false)
        kural.onNodeWithText(OtomatikEklemeMetni.KAPATILDI_CUMLESI).assertExists()
        kural.onNodeWithText(OtomatikMetni.SERVIS_ESKI + ".").assertExists()
        kural.onNodeWithText(OtomatikMetni.DURDU + " " + OtomatikEklemeMetni.YENIDEN_AC).assertExists()
        kural.onNodeWithText(OtomatikEklemeMetni.ACIK_CUMLESI).assertExists()
        assertEquals(3, OtomatikHal.entries.size)
        yakala("ezber_otomatik_anahtar")
    }

    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun anahtarKipleriKoyu() {
        anahtarlar(koyu = true)
        yakala("ezber_otomatik_anahtar_koyu")
    }

    /** Değiştirilmemiş plan tek dokunuşla geri alınır: satır geri alınmış hâline döner, tost söyler. */
    @Test
    fun geriAlSorusuz() {
        val kapi = SahteKapi(durum(OtomatikHal.ACIK), uclu)
        canli(kapi)
        kural.onNodeWithTag(geriAlEtiketi("r1")).performClick()
        kural.waitForIdle()
        assertEquals(listOf("r1" to false), kapi.geriAlmalar)
        kural.onAllNodesWithTag(geriAlEtiketi("r1")).assertCountEquals(0)
        // Kalam "geri alındı" süstür; okunuşu satırın açıklamasındadır.
        kural.onNodeWithContentDescription("Kurgu Arkadaş ile yemek, Cmt 20:00, bildirimden: Örnek Mesaj · Kurgu Arkadaş · 09:41, geri alındı").assertExists()
        assertEquals(KokenNotu.geriAlindi("Kurgu Arkadaş ile yemek"), tost.gorunen?.mesaj)
    }

    /** Kullanıcı kaydı değiştirmişse önce sorar; "Vazgeç" bir şey yapmaz, "Kaldır" zorla geri alır. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun geriAlSorulu() {
        val kapi = SahteKapi(durum(OtomatikHal.ACIK), uclu).apply { degistirilmis = setOf("r2") }
        canli(kapi)
        kural.onNodeWithTag(geriAlEtiketi("r2")).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(OtomatikMetni.DEGISTIRMISTIN).assertExists()
        captureScreenRoboImage("src/test/screenshots/ezber/ezber_otomatik_soru.png")
        kural.onNodeWithTag(VAZGEC_DUGMESI).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText(OtomatikMetni.DEGISTIRMISTIN).assertCountEquals(0)
        assertEquals(listOf("r2" to false), kapi.geriAlmalar)
        kural.onNodeWithTag(geriAlEtiketi("r2")).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(ONAY_DUGMESI).performClick()
        kural.waitForIdle()
        assertEquals(listOf("r2" to false, "r2" to false, "r2" to true), kapi.geriAlmalar)
        kural.onAllNodesWithTag(geriAlEtiketi("r2")).assertCountEquals(0)
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Config(qualifiers = PlanFisleriGoruntuTest.ORTA_KOYU)
    @Test
    fun soruKoyu() {
        canli(SahteKapi(durum(OtomatikHal.ACIK), uclu).apply { degistirilmis = setOf("r2") }, koyu = true)
        kural.onNodeWithTag(geriAlEtiketi("r2")).performClick()
        kural.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/ezber/ezber_otomatik_soru_koyu.png")
    }

    /** Üçüncü geri alma kipi durdurur: tost kendini durdurmanın cümlesi, anahtar kapalı. */
    @Test
    fun geriAlmaKendiniDurdurur() {
        val kapi = SahteKapi(durum(OtomatikHal.ACIK), uclu).apply { durdur = true }
        canli(kapi)
        kural.onNodeWithTag(geriAlEtiketi("r2")).performClick()
        kural.waitForIdle()
        assertEquals(OtomatikMetni.DURDU, tost.gorunen?.mesaj)
        kural.onNodeWithTag(OTOMATIK_ANAHTARI).assertIsOff()
    }

    /** "Mesajlardaki planlar" kapalı: ne bölüm ne anahtar. */
    @Test
    fun kaynakKapaliykenHicbirSey() {
        canli(SahteKapi(null, emptyList()))
        kural.onAllNodesWithTag(OTOMATIK_ANAHTARI).assertCountEquals(0)
        kural.onAllNodesWithText(OtomatikEklemeMetni.BOLUM).assertCountEquals(0)
        assertFalse(sonEklenenlerGorunur(emptyList(), null))
        assertFalse(sonEklenenlerGorunur(emptyList(), durum(OtomatikHal.KAPATILDI)))
        assertFalse(sonEklenenlerGorunur(emptyList(), durum(OtomatikHal.DURDU)))
        assertTrue(sonEklenenlerGorunur(listOf(sinema), durum(OtomatikHal.DURDU)))
        assertTrue(sonEklenenlerGorunur(emptyList(), durum(OtomatikHal.ACIK)))
    }

    /** Sayfanın tamamında: fişlerden sonra bölüm, ayarlarda anahtar. */
    private fun sayfa(koyu: Boolean) {
        val (k, d) = EzberSayfaOrnekleri.bos()
        val kapi = SahteKapi(durum(OtomatikHal.ACIK), uclu)
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                val kapsam = rememberCoroutineScope()
                val o = remember { OtomatikDenetleyici(kapi, Dispatchers.Unconfined, kapsam, tost) }
                LaunchedEffect(o) { o.yukle() }
                EzberSayfasi(
                    EzberSayfaHali.Hazir(d), k.simdi, onKapat = {}, kaynaklar = EzberSayfaOrnekleri.KAYNAKLI, onKaynaklar = {},
                    yuvalar = EzberSayfaYuvalari(sonEklenenler = { SonEklenenlerBolumu(o) }, ayarlar = { OtomatikAnahtarSatiri(o) }),
                )
            }
        }
        kural.waitForIdle()
    }

    @Config(qualifiers = UZUN)
    @Test
    fun sayfaninTamami() {
        sayfa(koyu = false)
        kural.onNodeWithText(OtomatikEklemeMetni.ANAHTAR).assertExists()
        yakala("ezber_sayfa_otomatik")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun sayfaninTamamiKoyu() {
        sayfa(koyu = true)
        yakala("ezber_sayfa_otomatik_koyu")
    }

    @Test
    fun metinler() {
        assertEquals("Cmt 20:00", OtomatikEklemeMetni.zaman(yemek.plan))
        assertEquals("Deneme Ablası · 12:15", OtomatikEklemeMetni.koken(sinema))
        assertNull(OtomatikEklemeMetni.ozetSatiri(durum(OtomatikHal.DURDU)))
        assertNull(OtomatikEklemeMetni.ozetSatiri(durum(OtomatikHal.KAPATILDI)))
        // Sıfırlar doğal söylenir ("0 plan, 0'ı geri alındı" değil).
        assertEquals("Otomatik ekleme açık · son 30 günde eklediğim plan yok", OtomatikEklemeMetni.ozetSatiri(durum(OtomatikHal.ACIK, n = 0, k = 0)))
        assertEquals("Otomatik ekleme açık · son 30 günde 3 plan, hiçbiri geri alınmadı", OtomatikEklemeMetni.ozetSatiri(durum(OtomatikHal.ACIK, n = 3, k = 0)))
        assertEquals("Otomatik ekleme açık · son 30 günde 7 plan, 1'i geri alındı", OtomatikEklemeMetni.ozetSatiri(durum(OtomatikHal.ACIK)))
        // On dört günden eskisi listede yok.
        val simdi = ms(12, 12)
        val eski = yemek.plan.copy(eklenmeMs = simdi - 15 * 86_400_000L)
        assertEquals(listOf(kahve.plan), OtomatikEklemeMetni.son(listOf(eski, kahve.plan), simdi))
    }

    companion object {
        const val UZUN = "w390dp-h2000dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h2000dp-port-night-xhdpi"
    }
}
