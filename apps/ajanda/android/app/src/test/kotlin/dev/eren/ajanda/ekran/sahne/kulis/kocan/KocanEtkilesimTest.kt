package dev.eren.ajanda.ekran.sahne.kulis.kocan

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Koçanların davranışı (KULIS.md §5.5, §7.1, §7.3, §8.2, §8.5, §9, §12): uzun basınca dönme ve 4 sn sonra ya da
 * ikinci uzun basmada geri dönme, `LongPress` titreşimi, TalkBack okuması ve özel eylemi, izin yok koçanına
 * dokununca kaynaklar, kısa dokunuşun çevirmemesi, girişte görünür olunca sayma (görünmeden saymama), hareketi
 * azaltta sayma yok, yazı ölçeği 1.3'te tek sütun.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KocanGoruntuTest.BASVURU)
class KocanEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private class Kayit : HapticFeedback {
        val titresim = mutableListOf<HapticFeedbackType>()
        var kaynaklar = 0
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            titresim += hapticFeedbackType
        }
    }

    private fun kur(
        sayfalar: KulisSayfalari = KocanOrnekleri.sayfalar(),
        hareket: SahneHareket = SahneHareket.Tam,
        uzakta: Boolean = false,
        baglam: (Kayit) -> KulisYuvaBaglami = { k -> KocanOrnekleri.baglam(sayfalar, kaynaklaraGit = { k.kaynaklar++ }) },
    ): Kayit {
        val k = Kayit()
        val b = baglam(k)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalHapticFeedback provides k) {
                    Column(Modifier.testTag(KAYDIRMA).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                        if (uzakta) Spacer(Modifier.height(2400.dp))
                        KocanlarBolumu(b)
                    }
                }
            }
        }
        ilerle(32)
        return k
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    private fun kocan(t: KocanTuru): SemanticsNodeInteraction = kural.onNodeWithTag(kocanEtiketi(t), useUnmergedTree = true)

    private fun SemanticsNodeInteraction.okunus(): String =
        fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()

    private fun SemanticsNodeInteraction.gosterilen(): Int? = fetchSemanticsNode().config.getOrNull(GosterilenDeger)

    private fun modeller(s: KulisSayfalari = KocanOrnekleri.sayfalar()) = KocanHesap.kocanlar(s.bugun, s)

    @Test
    fun uzunBasinca_doner_dortSaniyeSonraGeriDoner() {
        val m = modeller()[0]
        val k = kur()
        assertEquals(m.okunus, kocan(KocanTuru.EKRAN).okunus())
        kocan(KocanTuru.EKRAN).performTouchInput { longClick() }
        ilerle(1_200)
        assertEquals(m.gecmis!!.okunus, kocan(KocanTuru.EKRAN).okunus())
        assertEquals(listOf(HapticFeedbackType.LongPress), k.titresim)
        ilerle(GERI_DONME_MS)
        ilerle(1_200)
        assertEquals(m.okunus, kocan(KocanTuru.EKRAN).okunus())
        // Kendiliğinden dönüş titreşmez (kullanıcının işi değil).
        assertEquals(1, k.titresim.size)
    }

    @Test
    fun ikinciUzunBasma_geriCevirir_veSayaciSifirlar() {
        val m = modeller()[2]
        kur()
        kocan(KocanTuru.ADIM).performTouchInput { longClick() }
        ilerle(3_000)
        kocan(KocanTuru.ADIM).performTouchInput { longClick() }
        ilerle(1_200)
        assertEquals(m.okunus, kocan(KocanTuru.ADIM).okunus())
        // Yeniden çevirince 4 sn baştan sayılır: 3 sn sonra hâlâ arka yüz.
        kocan(KocanTuru.ADIM).performTouchInput { longClick() }
        ilerle(3_000)
        assertEquals(m.gecmis!!.okunus, kocan(KocanTuru.ADIM).okunus())
    }

    @Test
    fun kisaDokunus_cevirmez_titremez() {
        val m = modeller()[1]
        val k = kur()
        kocan(KocanTuru.ACILIS).performTouchInput { click() }
        ilerle(1_000)
        assertEquals(m.okunus, kocan(KocanTuru.ACILIS).okunus())
        assertTrue(k.titresim.isEmpty())
        assertEquals(0, k.kaynaklar)
    }

    @Test
    fun talkBack_okumaVeOzelEylem() {
        val m = modeller()
        kur()
        val ekran = kocan(KocanTuru.EKRAN)
        assertTrue(ekran.okunus(), ekran.okunus().startsWith("Ekran açık, ") && ekran.okunus().contains("saat"))
        // Değeri olan koçanda dokunma eylemi TalkBack'e açılmaz; yalnız özel eylem.
        assertNull(ekran.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        ekran.performCustomAccessibilityActionWithLabel(SON_YEDI_GUNU_GOSTER)
        ilerle(1_200)
        assertEquals(m[0].gecmis!!.okunus, ekran.okunus())
        ekran.performCustomAccessibilityActionWithLabel(ON_YUZU_GOSTER)
        ilerle(1_200)
        assertEquals(m[0].okunus, ekran.okunus())
    }

    @Test
    fun izinYok_dokununcaKaynaklar_uzunBasmaCevirmez() {
        val s = KocanOrnekleri.sayfalar(OrnekSenaryo.IZIN_YOK)
        val k = kur(sayfalar = s)
        val ekran = kocan(KocanTuru.EKRAN)
        assertEquals("Ekran açık: izin yok.", ekran.okunus())
        ekran.performTouchInput { click() }
        ilerle(300)
        assertEquals(1, k.kaynaklar)
        val eylem = ekran.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)
        assertNotNull(eylem)
        assertEquals("Kulisin kaynakları", eylem!!.label)
        ekran.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2, k.kaynaklar)
        ekran.performTouchInput { longClick() }
        ilerle(1_200)
        assertEquals("Ekran açık: izin yok.", ekran.okunus())
        assertTrue(k.titresim.isEmpty())
    }

    @Test
    fun giris_gorununceSayar_kademeli() {
        val s = KocanOrnekleri.sayfalar()
        val m = modeller(s)
        kur(baglam = { KocanOrnekleri.baglam(s, giris = true, girisSaati = { 2_000L }) })
        // Görünür olur olmaz başladı; 300 ms'de ekran yolda, son koçan 180 ms geriden.
        ilerle(300)
        val e = kocan(KocanTuru.EKRAN).gosterilen()!!
        val i = kocan(KocanTuru.IS).gosterilen()!!
        assertTrue("ekran $e", e in 1 until m[0].deger!!)
        assertTrue("iş $i <= ekranın oranı", i.toFloat() / m[3].deger!! <= e.toFloat() / m[0].deger!!)
        ilerle(1_200)
        KocanTuru.entries.forEachIndexed { n, t -> assertEquals(m[n].deger, kocan(t).gosterilen()) }
    }

    @Test
    fun giris_kagitOturmadanSaymaz() {
        val s = KocanOrnekleri.sayfalar()
        var saat = 0L
        kur(baglam = { KocanOrnekleri.baglam(s, giris = true, girisSaati = { saat }) })
        ilerle(500)
        assertEquals(0, kocan(KocanTuru.ADIM).gosterilen())
        saat = SAYMA_BASLANGICI_MS
        ilerle(1_500)
        assertEquals(modeller(s)[2].deger, kocan(KocanTuru.ADIM).gosterilen())
    }

    @Test
    fun giris_gorunmedenSaymaz_kaydirinca_sayar() {
        val s = KocanOrnekleri.sayfalar()
        kur(uzakta = true, baglam = { KocanOrnekleri.baglam(s, giris = true, girisSaati = { 5_000L }) })
        ilerle(2_000)
        assertEquals(0, kocan(KocanTuru.EKRAN).gosterilen())
        val px = 2400f * kural.density.density
        kural.onNodeWithTag(KAYDIRMA).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        ilerle(700)
        val yolda = kocan(KocanTuru.EKRAN).gosterilen()!!
        assertTrue("yolda $yolda", yolda > 0)
        ilerle(1_500)
        assertEquals(modeller(s)[0].deger, kocan(KocanTuru.EKRAN).gosterilen())
    }

    @Test
    fun girisYoksa_ya_daHareketAzsa_sonHalinde() {
        val s = KocanOrnekleri.sayfalar()
        kur(sayfalar = s)
        assertEquals(modeller(s)[0].deger, kocan(KocanTuru.EKRAN).gosterilen())
    }

    @Test
    fun hareketiAzalt_saymaYok_cevirmeSolmayla() {
        val s = KocanOrnekleri.sayfalar()
        val m = modeller(s)
        val k = kur(hareket = SahneHareket.Azaltilmis, baglam = { KocanOrnekleri.baglam(s, giris = true, girisSaati = { 0L }) })
        assertEquals(m[2].deger, kocan(KocanTuru.ADIM).gosterilen())
        kocan(KocanTuru.ADIM).performTouchInput { longClick() }
        ilerle(200)
        assertEquals(m[2].gecmis!!.okunus, kocan(KocanTuru.ADIM).okunus())
        assertEquals(listOf(HapticFeedbackType.LongPress), k.titresim)
    }

    @Config(fontScale = 1.3f)
    @Test
    fun buyukYazi_tekSutun() {
        kur()
        val a = kocan(KocanTuru.EKRAN).getBoundsInRoot()
        val b = kocan(KocanTuru.ACILIS).getBoundsInRoot()
        assertEquals(a.left, b.left)
        assertTrue(b.top > a.bottom)
        assertTrue((a.right - a.left).value > 340f)
        assertTrue((a.bottom - a.top).value >= 96f)
    }

    @Test
    fun ikiSutun_satirdakilerAyniBoyda() {
        kur()
        val a = kocan(KocanTuru.EKRAN).getBoundsInRoot()
        val b = kocan(KocanTuru.ACILIS).getBoundsInRoot()
        assertEquals(a.top, b.top)
        assertEquals(a.bottom, b.bottom)
        // 390 dp ekranda kâğıdın içi 350 dp: (350 − 10) / 2 = 170 (belgenin 154'ü 358'den hesaplanmış; raporda).
        assertEquals(170f, (a.right - a.left).value, 1f)
        assertTrue((a.bottom - a.top).value >= 104f)
    }
}

private const val KAYDIRMA = "kocan_kaydirma"
