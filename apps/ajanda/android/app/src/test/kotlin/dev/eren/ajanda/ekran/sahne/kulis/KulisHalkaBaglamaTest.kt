package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_IZIN_NOTU
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_OKUMA
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaDokunusu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaOlcu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.halka.KulisHalkaDurumu
import dev.eren.ajanda.ekran.sahne.kulis.halka.LocalHalkaTitresimi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.TurkceMetin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.cos
import kotlin.math.sin

/**
 * Gün halkasının iskelete bağlanışı (KULIS.md §5.4, §7.1–7.2, §8.2, §8.4, §8.8–8.9, §9): uygulamanın varsayılan
 * yuvalarıyla gerçek halka; hikâyeden atlama, halka ile sayfalayıcının ayrımı, dakikada bir ilerleyen şimdi, izin
 * notu; açılış defteri (ilk üç oturumda ipucu, 10 dakika içinde ikinci açılışta giriş yok).
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisHalkaBaglamaTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    private val titresim = mutableListOf<HalkaDokunusu>()
    private fun kaynak(s: OrnekSenaryo = OrnekSenaryo.DOLU) = MotorKulisKaynagi(OrnekGozlem.motor(s), toplasin = false)

    private fun kur(s: OrnekSenaryo = OrnekSenaryo.DOLU, hareket: SahneHareket = SahneHareket.Tam) {
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalHalkaTitresimi provides HalkaTitresimi { titresim += it }) {
                    KulisEkrani(kaynak(s), bugun, onKapat = {}, girisHareketi = false, ipucu = false, arkaPlan = EmptyCoroutineContext)
                }
            }
        }
        kural.waitForIdle()
    }

    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))
    private val halka: SemanticsNodeInteraction get() = kural.onNode(hasTestTag(HALKA) and bugunde)
    private fun okuma(): String = halka.fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun ilerle(ms: Long) {
        var kalan = ms
        while (kalan > 0) {
            val adim = minOf(kalan, 500L)
            kural.mainClock.advanceTimeBy(adim)
            kalan -= adim
        }
        kural.mainClock.advanceTimeByFrame()
    }

    /** Hikâyedeki ilk biten işin saati ve onun bağlantı kutusu. */
    private fun hikayedekiSaat(): Triple<SemanticsNodeInteraction, String, androidx.compose.ui.geometry.Rect> {
        val g = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun
        val is_ = g.halka.bitenIsler.first { it.anMs != null }
        val saat = TurkceMetin.saat(g.halka.yerel(is_.anMs!!).toLocalTime())
        val metin = kural.onNode(hasText("“${is_.baslik}”", substring = true) and bugunde)
        val yerlesim = mutableListOf<TextLayoutResult>()
        metin.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(yerlesim)
        val l = yerlesim.single()
        val i = l.layoutInput.text.text.indexOf(saat)
        assertTrue(i >= 0)
        return Triple(metin, saat, l.getBoundingBox(i + 2))
    }

    /** §7.1, §8.4: hikâyedeki saate dokununca sayfa halkaya kayar, tutamak o dakikaya döner, sonra şimdiye. */
    @Test
    fun hikayedekiSaateDokununcaHalkaOAnaDoner() {
        kur()
        val simdi = okuma().substringBefore(",")
        val (metin, saat, kutu) = hikayedekiSaat()
        kural.mainClock.autoAdvance = false
        metin.performTouchInput { click(kutu.center) }
        ilerle(1_500)
        halka.assertIsDisplayed()
        assertTrue("okuma: ${okuma()}", okuma().startsWith("$saat,"))
        // Varışta o dakikada iş var: Confirm.
        assertTrue(HalkaDokunusu.IS in titresim)
        // Bir süre o anda kalır, sonra "şimdi"ye döner.
        ilerle(KulisHalkaDurumu.ATLAMA_BEKLEMESI_MS + 2_000)
        assertTrue("okuma: ${okuma()}", okuma().startsWith("$simdi,"))
    }

    /** §9: hareket azaltılınca kaydırma ve dönüş anlık (iki karede halka görünür ve hedefte). */
    @Test
    fun hareketAzaltilincaAtlamaAnlik() {
        kur(hareket = SahneHareket.Azaltilmis)
        val (metin, saat, kutu) = hikayedekiSaat()
        kural.mainClock.autoAdvance = false
        metin.performTouchInput { click(kutu.center) }
        repeat(3) { kural.mainClock.advanceTimeByFrame() }
        halka.assertIsDisplayed()
        assertTrue("okuma: ${okuma()}", okuma().startsWith("$saat,"))
    }

    /** Halkada gün dakikasının noktası (ekran izinin ortası), halka düğümünün içinde. */
    private fun TouchInjectionScope.nokta(dk: Double, r: Float = 114f): Offset {
        val b = width / HalkaOlcu.TUVAL
        val a = Math.toRadians(dk / 1440 * 360.0)
        return Offset(centerX + r * b * sin(a).toFloat(), centerY - r * b * cos(a).toFloat())
    }

    /** §5.1, §7.2: halkanın üstündeki yatay sürükleme halkaya aittir; halkanın dışında aynı hareket günü değiştirir. */
    @Test
    fun halkaUstundeSurukleGunuDegistirmez() {
        kur()
        val n = (KulisEsleyici.yukle(kaynak()) as KulisHali.Hazir).sayfalar.gunler.size
        halka.performScrollTo()
        kural.waitForIdle()
        // Halkanın sol yarısından (18:00 yöresi) sağa hızlı, yatay bir kaydırma: geçmiş güne geçirecek yön.
        fun TouchInjectionScope.yatay(bas: Offset) {
            down(bas)
            for (i in 1..12) moveTo(bas + Offset(i * 24f, 0f), delayMillis = 8)
            up()
        }
        halka.performTouchInput { yatay(nokta(18 * 60.0)) }
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Bugün, $n günden $n.").assertExists()
        assertTrue(HalkaDokunusu.BASLA in titresim)
        // Halkanın dışından (üstündeki okuma alanı) aynı hareket dünü açar.
        kural.onNode(hasTestTag(HALKA_OKUMA) and bugunde).performTouchInput { yatay(Offset(width * 0.2f, centerY)) }
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Dün, $n günden ${n - 1}.").assertExists()
    }

    /** §8.9: bugünde "şimdi" dakikada bir ilerler (veri yeniden okunmadan). */
    @Test
    fun simdiDakikadaBirIlerler() {
        kur()
        kural.mainClock.autoAdvance = false
        val once = LocalTime.parse(okuma().substringBefore(","))
        ilerle(61_000)
        ilerle(1_000)
        val sonra = LocalTime.parse(okuma().substringBefore(","))
        assertEquals(once.plusMinutes(1), sonra)
    }

    /** §6: izin yokken not halkanın kendisinde, bir kez (iskelet ikinci not bindirmez); "İzin ver" kaynaklara kaydırır. */
    @Test
    fun izinYokkenTekNotHalkada() {
        kur(OrnekSenaryo.IZIN_YOK)
        val notlar = kural.onAllNodes(hasText(KulisMetin.IZIN_NOTU) and bugunde).fetchSemanticsNodes()
        assertEquals(1, notlar.size)
        kural.onNode(hasTestTag(HALKA_IZIN_NOTU) and bugunde).assertExists()
    }

    // ---- açılış defteri ------------------------------------------------------------------------------------------

    private class Gorulen(val ipucu: Boolean, val giris: Boolean, val tarih: LocalDate)

    /**
     * §5.4 ve §8.2, iskelet üzerinden: açılış defterinin kararı halka yuvasına ulaşır (ipucu ilk üç oturum; 10 dk içinde
     * yeniden açılış girişsiz) ve yalnız açılan sayfada giriş oynar (gün değiştirmede süpürme yok, §8.8).
     */
    @Test
    fun acilisDefteriIpucuVeGirisiBelirler() {
        var saat = 1_000_000L
        val defter = BellekteAcilisDefteri { saat }
        val gorulen = mutableListOf<Gorulen>()
        var acik by mutableStateOf(true)
        val hal = KulisEsleyici.yukle(kaynak())
        val yuvalar = KulisYuvalari(
            halka = { b ->
                val ipucu = LocalKulisIpucu.current
                LaunchedEffect(Unit) { gorulen += Gorulen(ipucu, b.girisOynasin, b.gun.tarih) }
                Box(Modifier.fillMaxWidth().height(348.dp))
            },
        )
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                if (acik) KulisSahnesi(hal, bugun, onKapat = {}, yuvalar = yuvalar, acilisDefteri = defter)
            }
        }
        kural.waitForIdle()
        fun yenidenAc(sonraMs: Long): Gorulen {
            acik = false
            kural.waitForIdle()
            saat += sonraMs
            gorulen.clear()
            acik = true
            kural.waitForIdle()
            return gorulen.first { it.tarih == bugun }
        }

        val ilk = gorulen.first { it.tarih == bugun }
        assertTrue(ilk.ipucu)
        assertTrue(ilk.giris)
        // Komşu sayfa (dün) hazır tutulur ama girişi oynamaz.
        assertFalse(gorulen.first { it.tarih != bugun }.giris)
        // 2 dk sonra: aynı oturum, giriş yok, ipucu sürer.
        yenidenAc(2 * 60_000L).let { assertTrue(it.ipucu); assertFalse(it.giris) }
        // 11 dk sonra: ikinci oturum; sonra üçüncü.
        yenidenAc(11 * 60_000L).let { assertTrue(it.ipucu); assertTrue(it.giris) }
        yenidenAc(60 * 60_000L).let { assertTrue(it.ipucu); assertTrue(it.giris) }
        // Dördüncü oturumda ipucu yok.
        yenidenAc(60 * 60_000L).let { assertFalse(it.ipucu); assertTrue(it.giris) }
    }

    /** Hareketi azaltılmışta giriş hiç oynamaz (defter yeni oturum dese de). */
    @Test
    fun azaltilmistaGirisYok() {
        val gorulen = mutableListOf<Boolean>()
        val hal = KulisEsleyici.yukle(kaynak())
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                KulisSahnesi(
                    hal, bugun, onKapat = {},
                    yuvalar = KulisYuvalari(halka = { b -> LaunchedEffect(Unit) { gorulen += b.girisOynasin } }),
                    acilisDefteri = BellekteAcilisDefteri { 0L },
                )
            }
        }
        kural.waitForIdle()
        assertTrue(gorulen.isNotEmpty())
        assertTrue(gorulen.none { it })
    }

    /** Uygulamanın defteri kalıcıdır: yeni bir örnek (süreç yeniden başlamış gibi) sayımı sürdürür. */
    @Test
    fun tercihliDefterKalici() {
        val baglam = RuntimeEnvironment.getApplication()
        val tercih = baglam.getSharedPreferences(TercihliAcilisDefteri.DOSYA, Context.MODE_PRIVATE)
        var saat = 5_000_000L
        assertEquals(KulisAcilisi(1, true), TercihliAcilisDefteri(tercih) { saat }.acildi())
        saat += 3 * 60_000L
        assertEquals(KulisAcilisi(1, false), TercihliAcilisDefteri(tercih) { saat }.acildi())
        saat += 20 * 60_000L
        assertEquals(KulisAcilisi(2, true), TercihliAcilisDefteri(tercih) { saat }.acildi())
        // Cihaz yeniden başladı (elapsedRealtime geri gitti): yeni oturum.
        saat = 1_000L
        assertEquals(KulisAcilisi(3, true), TercihliAcilisDefteri(tercih) { saat }.acildi())
        assertEquals(KulisAcilisi(4, true), TercihliAcilisDefteri(tercih) { saat + 11 * 60_000L }.acildi())
        assertFalse(KulisAcilisi(4, true).ipucu)
    }
}
