package dev.eren.ajanda.ekran.sahne.kulis.halka

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * Halkanın davranışı: sürükleyerek geri sarma ve dokunsal geri bildirim, gece yarısı ve şimdi ucu, bırakınca bekleyip
 * dönme, merkeze dokununca şimdiye dönme, yatay sayfalayıcıya kaçmama, dışarıdan atlama (tam ve azaltılmış hareket),
 * TalkBack (kaydırıcı, özel eylemler, özet), gizli sevinç, Gün dökümü ve izin verilince dolma.
 * Ekran 360 dp, xhdpi; halka 320 dp (360 − 2 × 20).
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisHalkaEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private class Kayit {
        val titresim = mutableListOf<HalkaDokunusu>()
        val anlar = mutableListOf<HalkaAni>()
        lateinit var durum: KulisHalkaDurumu
        var gun by mutableStateOf<HalkaGunu?>(null)
        var sayfa: PagerState? = null
    }

    private fun kur(
        gun: HalkaGunu,
        hareket: SahneHareket = SahneHareket.Tam,
        sayfalayici: Boolean = false,
        saatiElle: Boolean = true,
    ): Kayit {
        val k = Kayit()
        k.gun = gun
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalHalkaTitresimi provides HalkaTitresimi { k.titresim += it }) {
                    k.durum = rememberKulisHalkaDurumu()
                    val icerik = @androidx.compose.runtime.Composable {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            KulisHalkasi(k.gun!!, durum = k.durum, anDegisti = { k.anlar += it }, izinVer = {})
                        }
                    }
                    if (sayfalayici) {
                        val s = rememberPagerState { 2 }
                        k.sayfa = s
                        HorizontalPager(s, Modifier.fillMaxSize()) { i -> if (i == 0) icerik() else Box(Modifier.fillMaxSize()) }
                    } else {
                        icerik()
                    }
                }
            }
        }
        kural.waitForIdle()
        if (saatiElle) kural.mainClock.autoAdvance = false
        return k
    }

    private val halka get() = kural.onNodeWithTag(HALKA)

    /** Halkada gün dakikasının noktası (ekran izinin ortası). */
    private fun TouchInjectionScope.nokta(dk: Double, uzunluk: Int = 1440, r: Float = 114f): Offset {
        val b = width / HalkaOlcu.TUVAL
        val a = Math.toRadians(dk / uzunluk * 360.0)
        return Offset(centerX + r * b * sin(a).toFloat(), centerY - r * b * cos(a).toFloat())
    }

    /**
     * [bas]'tan [bit]'e (dakika) yay boyunca sürükler; [birak] doğruysa parmak kalkar. Parmak önce bantta kısa bir an
     * durur (tutuş): bandın neresinde ve hangi yöne olursa olsun sürükleme halkanındır (§7.2; tutmadan başlayan dikey
     * hareket sayfaya kalır, bkz. [bantKarariIlkHarekete]).
     */
    private fun surukle(bas: Double, bit: Double, adim: Int = 24, birak: Boolean = true, araMs: Long = 16) {
        halka.performTouchInput {
            down(nokta(bas))
            moveTo(nokta(bas), delayMillis = HalkaOlcu.TUTMA_MS + 40)
            for (i in 1..adim) moveTo(nokta(bas + (bit - bas) * i / adim), delayMillis = araMs)
            if (birak) up()
        }
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
        kural.mainClock.advanceTimeByFrame()
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.waitForIdle()
        kural.mainClock.advanceTimeByFrame()
    }

    private fun Kayit.an() = durum.an!!

    @Test
    fun surukleyerekGeriSarmaVeDokunsal() {
        val k = kur(HalkaOrnekleri.dolu())
        assertTrue(k.an().bosta)
        assertEquals(1439, k.an().dakika)
        surukle(540.0, 560.0, adim = 8, birak = false)
        // Geri sarma okunur: 09:20'de iş noktası.
        assertEquals(560, k.an().dakika)
        assertTrue(k.an().okuma.satir.startsWith("Su faturası bitti"))
        halka.performTouchInput { for (i in 1..16) moveTo(nokta(560.0 + 2.5 * i), delayMillis = 16) }
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
        assertEquals(600, k.an().dakika)
        assertFalse(k.an().bosta)
        assertEquals("10:00", k.an().okuma.saat)
        assertEquals(HalkaDokunusu.BASLA, k.titresim.first())
        assertTrue(HalkaDokunusu.CEYREK in k.titresim)
        assertTrue(HalkaDokunusu.SAAT in k.titresim)
        // 09:20'deki iş noktası geçilirken Confirm.
        assertTrue(HalkaDokunusu.IS in k.titresim)
        halka.performTouchInput { up() }
        ilerle(100)
        assertEquals(HalkaDokunusu.BITIS, k.titresim.last())
        // 2.5 sn o dakikada kalır, sonra dinlenme yerine döner.
        ilerle(2_200)
        assertEquals(600, k.an().dakika)
        assertFalse(k.an().bosta)
        ilerle(2_000)
        assertTrue(k.an().bosta)
        assertEquals(1439, k.an().dakika)
    }

    /**
     * Bantta (tutamağın uzağında) başlayan dokunuşun sahibi ilk hareketle belli olur: hızlı dikey hareket halkayı
     * oynatmaz ve titretmez (sayfanın), yatay hareket ve kısa dokunuş halkanındır; tutamağın üstünden başlayan dikey
     * hareket de halkanındır.
     */
    @Test
    fun bantKarariIlkHarekete() {
        val k = kur(HalkaOrnekleri.dolu())
        // 06:00 (halkanın sağ yanı; tutamak 23:59'da, tepede): hızlı dikey çekiş.
        halka.performTouchInput {
            val bas = nokta(360.0)
            down(bas)
            for (i in 1..8) moveTo(bas - Offset(0f, i * 20f), delayMillis = 8)
            up()
        }
        ilerle(100)
        assertTrue("dikey çekiş halkayı oynatmamalı: ${k.titresim}", k.titresim.isEmpty())
        assertTrue(k.an().bosta)
        // Aynı yerden yatay çekiş halkanın.
        halka.performTouchInput {
            val bas = nokta(360.0)
            down(bas)
            for (i in 1..8) moveTo(bas - Offset(i * 20f, 0f), delayMillis = 8)
            up()
        }
        ilerle(100)
        assertEquals(HalkaDokunusu.BASLA, k.titresim.first())
        assertFalse(k.an().bosta)
        // Kısa dokunuş tutamağı o ana götürür.
        k.titresim.clear()
        halka.performTouchInput { click(nokta(600.0)) }
        ilerle(100)
        assertEquals(600, k.an().dakika)
        // Tutamağın üstünden (şimdi 10:00'da) dikey çekiş: beklemeden halkanın.
        k.titresim.clear()
        halka.performTouchInput {
            val bas = nokta(600.0)
            down(bas)
            for (i in 1..8) moveTo(bas - Offset(0f, i * 10f), delayMillis = 8)
            up()
        }
        ilerle(100)
        assertEquals(HalkaDokunusu.BASLA, k.titresim.first())
        assertTrue("tutamak yukarı (geriye) yürümeli: ${k.an().dakika}", k.an().dakika < 600)
    }

    @Test
    fun yenidenDokunmakBeklemeyiSifirlar() {
        val k = kur(HalkaOrnekleri.dolu())
        surukle(540.0, 560.0)
        ilerle(2_000)
        surukle(600.0, 620.0)
        ilerle(2_000)
        assertEquals(620, k.an().dakika)
        assertFalse(k.an().bosta)
    }

    @Test
    fun geceYarisiUcundaDurur() {
        val k = kur(HalkaOrnekleri.dolu())
        surukle(1425.0, 1450.0, birak = false)
        assertEquals(1439, k.an().dakika)
        assertEquals(1, k.titresim.count { it == HalkaDokunusu.UC })
        halka.performTouchInput { up() }
    }

    @Test
    fun bugundeSimdidenIleriGitmez() {
        val k = kur(HalkaOrnekleri.bugun("14:32"))
        assertEquals(872, k.an().dakika)
        surukle(840.0, 900.0, birak = false)
        assertEquals(872, k.an().dakika)
        assertTrue(HalkaDokunusu.UC in k.titresim)
        halka.performTouchInput { up() }
    }

    @Test
    fun merkezeDokununcaSimdiyeDoner() {
        val k = kur(HalkaOrnekleri.bugun("14:32"))
        surukle(600.0, 620.0)
        assertEquals(620, k.an().dakika)
        halka.performTouchInput { click(center) }
        ilerle(1_500)
        assertTrue(k.an().bosta)
        assertEquals(872, k.an().dakika)
    }

    @Test
    fun halkaUstundeYatayKaydirmaSayfayiCevirmez() {
        val k = kur(HalkaOrnekleri.dolu(), sayfalayici = true, saatiElle = false)
        // Halkanın sağ yarısından sola doğru yatay, hızlı bir kaydırma (ekran izinin üstünden).
        halka.performTouchInput {
            val bas = nokta(360.0)
            down(bas)
            for (i in 1..10) moveTo(bas - Offset(i * 20f, 0f), delayMillis = 8)
            up()
        }
        kural.waitForIdle()
        assertEquals(0, k.sayfa!!.currentPage)
        assertTrue(k.anlar.any { !it.bosta })
        // Halkanın dışında (lejant) aynı kaydırma sayfayı çevirir.
        kural.onNodeWithTag(HALKA_LEJANT).performTouchInput { swipeLeft() }
        kural.waitForIdle()
        assertEquals(1, k.sayfa!!.currentPage)
    }

    @Test
    fun disaridanAtlamaVeIsteConfirm() {
        val k = kur(HalkaOrnekleri.dolu())
        kural.runOnIdle { k.durum.atla(LocalTime.of(14, 40)) }
        kural.mainClock.advanceTimeByFrame()
        // Okuma hedefi hemen gösterir (ara dakikalar okunmaz).
        assertEquals(880, k.an().dakika)
        assertEquals("Kargo teslimi bitti (plan 14:00)", k.an().okuma.satir)
        ilerle(1_500)
        assertEquals(880, k.an().dakika)
        assertEquals(880f, k.durum.konum.value, 0.5f)
        assertTrue(HalkaDokunusu.IS in k.titresim)
        ilerle((KulisHalkaDurumu.ATLAMA_BEKLEMESI_MS + 1_500).toLong())
        assertTrue(k.an().bosta)
    }

    @Test
    fun hareketAzaltilinceAtlamaAnlik() {
        val k = kur(HalkaOrnekleri.dolu(), hareket = SahneHareket.Azaltilmis)
        kural.runOnIdle { k.durum.atla(LocalTime.of(9, 12)) }
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(552f, k.durum.konum.value, 0f)
    }

    @Test
    fun bugundeIleriyeAtlamaSimdiyeKirpilir() {
        val b = kur(HalkaOrnekleri.bugun("14:32"), hareket = SahneHareket.Azaltilmis)
        kural.runOnIdle { b.durum.atla(LocalTime.of(20, 0)) }
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(872f, b.durum.konum.value, 0f)
    }

    @Test
    fun talkBackKaydiriciVeEylemler() {
        val k = kur(HalkaOrnekleri.dolu())
        val dugum = halka.fetchSemanticsNode().config
        assertEquals(
            "Gün halkası. Perşembe ekran 6 saat 51 dakika açık; 5 iş bitti; tahmini uyku 00:40–07:50.",
            dugum[SemanticsProperties.ContentDescription].single(),
        )
        assertEquals("23:59, büyük olasılıkla uyuyordun", dugum[SemanticsProperties.StateDescription])
        val aralik = dugum[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f..1440f, aralik.range)
        assertEquals(95, aralik.steps)

        halka.performSemanticsAction(SemanticsActions.SetProgress) { it(570f) }
        ilerle(100)
        assertEquals(570, k.an().dakika)
        assertEquals("09:30, ekran açık: Akış, sosyal ve mesaj", halka.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        // Erişimle seçilen an kendiliğinden dönmez.
        ilerle(10_000)
        assertEquals(570, k.an().dakika)
        halka.performCustomAccessibilityActionWithLabel(HalkaMetni.EYLEM_SAAT_ILERI)
        ilerle(100)
        assertEquals(630, k.an().dakika)
        halka.performCustomAccessibilityActionWithLabel(HalkaMetni.EYLEM_SAAT_GERI)
        halka.performCustomAccessibilityActionWithLabel(HalkaMetni.EYLEM_SAAT_GERI)
        ilerle(100)
        assertEquals(510, k.an().dakika)
        halka.performCustomAccessibilityActionWithLabel(HalkaMetni.EYLEM_SIMDI)
        ilerle(2_000)
        assertTrue(k.an().bosta)
        assertEquals(1439, k.an().dakika)
        // Okuma alanı TalkBack'e kapalı (aynı bilgi halkada), lejant tek düğüm.
        kural.onAllNodesWithTag(HALKA_OKUMA).assertCountEquals(1)
        assertTrue(kural.onNodeWithTag(HALKA_OKUMA).fetchSemanticsNode().config.none { it.key == SemanticsProperties.Text })
        assertTrue(kural.onNodeWithTag(HALKA_LEJANT).fetchSemanticsNode().config.contains(SemanticsProperties.Text))
    }

    @Test
    fun ikiSaniyedeTamTurGizliSevinc() {
        val k = kur(HalkaOrnekleri.dolu())
        halka.performTouchInput {
            down(nokta(0.0))
            for (i in 1..48) moveTo(nokta(i * 30.0), delayMillis = 20)
        }
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        assertTrue(HalkaDokunusu.SEVINC in k.titresim)
        kural.onNodeWithTag(HALKA_SEVINC).assertExists()
        halka.performTouchInput { up() }
        ilerle(KulisHalkaDurumu.SEVINC_MS + 1_000)
        kural.onNodeWithTag(HALKA_SEVINC).assertDoesNotExist()
        // Aynı günde ikinci kez yok.
        k.titresim.clear()
        halka.performTouchInput {
            down(nokta(0.0))
            for (i in 1..48) moveTo(nokta(i * 30.0), delayMillis = 20)
            up()
        }
        ilerle(100)
        assertFalse(HalkaDokunusu.SEVINC in k.titresim)
    }

    @Test
    fun gunDokumuAcilirSatirHalkayiDondurur() {
        val k = kur(HalkaOrnekleri.dolu(), saatiElle = false)
        kural.onNodeWithTag(HALKA_DOKUM_DUGMESI).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(GUN_DOKUMU_PENCERESI, useUnmergedTree = true).assertExists()
        kural.onNodeWithContentDescription("09:20, iş bitti: Su faturası, plan 09:00").performClick()
        kural.mainClock.autoAdvance = false
        ilerle(1_500)
        kural.onNodeWithTag(GUN_DOKUMU_PENCERESI, useUnmergedTree = true).assertDoesNotExist()
        assertEquals(560, k.an().dakika)
        // TalkBack özel eylemi de açar.
        halka.performCustomAccessibilityActionWithLabel(HalkaMetni.DOKUM_DUGMESI)
        ilerle(100)
        kural.onNodeWithTag(GUN_DOKUMU_PENCERESI, useUnmergedTree = true).assertExists()
    }

    @Test
    fun izinVerilinceHalkaDolarNotDuser() {
        val k = kur(HalkaOrnekleri.izinYok())
        kural.onNodeWithTag(HALKA_IZIN_NOTU).assertExists()
        kural.runOnIdle { k.gun = HalkaOrnekleri.dolu() }
        repeat(3) { kural.mainClock.advanceTimeByFrame(); kural.waitForIdle() }
        // Süpürme başladı: ekran izi açılıyor.
        assertTrue(k.durum.ekranSupurme.value < 1f)
        ilerle(1_500)
        assertEquals(1f, k.durum.ekranSupurme.value, 0f)
        kural.onNodeWithTag(HALKA_IZIN_NOTU).assertDoesNotExist()
    }

    /** §8.2: girişte izler 420. ms'den sonra 900 ms'de süpürülür, tutamak ardından belirir; azaltılmışta süpürme yok. */
    @Test
    fun giristeSupurme() {
        kural.mainClock.autoAdvance = false
        lateinit var durum: KulisHalkaDurumu
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                durum = rememberKulisHalkaDurumu()
                KulisHalkasi(HalkaOrnekleri.dolu(), durum = durum, supur = true)
            }
        }
        fun kareler(n: Int) = repeat(n) { kural.mainClock.advanceTimeByFrame() }
        kareler(10) // ~160 ms
        assertEquals(0f, durum.supurme.value, 0f)
        assertEquals(0f, durum.tutamakGorunur.value, 0f)
        kareler(40) // ~800 ms: süpürmenin ortası
        val orta = durum.supurme.value
        assertTrue("süpürme $orta", orta > 0.1f && orta < 0.9f)
        kareler(60) // ~1760 ms
        assertEquals(1f, durum.supurme.value, 0f)
        assertEquals(1f, durum.tutamakGorunur.value, 0.01f)
    }
}
