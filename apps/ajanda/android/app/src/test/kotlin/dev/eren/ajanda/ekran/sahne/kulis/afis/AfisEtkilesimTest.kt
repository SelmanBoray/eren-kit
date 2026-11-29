package dev.eren.ajanda.ekran.sahne.kulis.afis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisSahnesi
import dev.eren.ajanda.ekran.sahne.kulis.KulisSayfalari
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvalari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.rekor.DamgaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.LocalDamgaTitresimi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Afişin etkileşimleri (KULIS.md §5.10, §7.1, §7.3, §8.7, §9, §12). */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class AfisEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private var titresim = 0
    private var acilis = 0
    private var kapanis = 0

    /** Önce bekleyen durum yazımları (dokunma, geri tuşu, erişilebilirlik eylemi) yeniden çizime ulaşsın, sonra saat. */
    private fun ilerle(ms: Long) {
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun kur(hareket: SahneHareket = SahneHareket.Tam, icerik: @Composable () -> Unit) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalDamgaTitresimi provides DamgaTitresimi { titresim++ }) { icerik() }
            }
        }
        ilerle(1_000)
    }

    @Composable
    private fun Sahnecik(s: KulisSayfalari) {
        var acik by remember { mutableStateOf<String?>(null) }
        Box(Modifier.fillMaxSize().kagitDokusu()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                AfisKarti(AfisOrnekleri.baglam(s) { acilis++; acik = it })
            }
            AfisKatmani(AfisOrnekleri.ust(s, acik) { kapanis++; acik = null })
        }
    }

    private val katman get() = kural.onAllNodesWithTag(AFIS_KATMANI_ETIKETI)

    private fun ac(s: KulisSayfalari = AfisOrnekleri.sayfalar(), hareket: SahneHareket = SahneHareket.Tam) {
        kur(hareket) { Sahnecik(s) }
        kural.onNodeWithTag(AFIS_KARTI_ETIKETI).performClick()
        ilerle(2_500)
        assertEquals(1, acilis)
        kural.onNodeWithTag(AFIS_KAGIDI_ETIKETI).assertIsDisplayed()
    }

    @Test
    fun afisYoksaHicbirSeyCizilmez() {
        val s = AfisOrnekleri.afissiz()
        kur {
            Box {
                Column { AfisKarti(AfisOrnekleri.baglam(s)) }
                AfisKatmani(AfisOrnekleri.ust(s, AFIS_KATMANI))
            }
        }
        kural.onAllNodesWithTag(AFIS_KARTI_ETIKETI).assertCountEquals(0)
        katman.assertCountEquals(0)
    }

    @Test
    fun katmanKapaliykenYaDaBaskaKatmandaCizilmez() {
        val s = AfisOrnekleri.sayfalar()
        var acik by mutableStateOf<String?>(null)
        kur { AfisKatmani(AfisOrnekleri.ust(s, acik)) }
        katman.assertCountEquals(0)
        acik = "dokum"
        ilerle(500)
        katman.assertCountEquals(0)
        acik = AFIS_KATMANI
        ilerle(500)
        katman.assertCountEquals(1)
    }

    @Test
    fun kartaDokununcaAcilirKapatlaKapanir() {
        ac()
        kural.onNodeWithContentDescription(AfisMetni.KAPAT).performClick()
        ilerle(100)
        // Kapanış hareketi sürerken çizer, bitince hiçbir şey.
        katman.assertCountEquals(1)
        ilerle(1_000)
        katman.assertCountEquals(0)
    }

    @Test
    fun perdeyeDokununcaKapanirAfiseDokununcaKapanmaz() {
        ac()
        kural.onNodeWithTag(AFIS_KAGIDI_ETIKETI).performTouchInput { click(center) }
        ilerle(800)
        katman.assertCountEquals(1)
        assertEquals(0, kapanis)
        kural.onNodeWithTag(AFIS_KATMANI_ETIKETI).performTouchInput { click(Offset(width - 12f, height - 12f)) }
        ilerle(1_000)
        assertEquals(1, kapanis)
        assertEquals(1, acilis)
        katman.assertCountEquals(0)
    }

    @Test
    fun asagiCekinceKapanirAzCekinceYerineOturur() {
        ac()
        kural.onNodeWithTag(AFIS_KAGIDI_ETIKETI).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 30.dp.toPx(), durationMillis = 600)
        }
        ilerle(1_000)
        katman.assertCountEquals(1)
        kural.onNodeWithTag(AFIS_KAGIDI_ETIKETI).performTouchInput {
            swipeDown(startY = centerY - 100f, endY = centerY + 220.dp.toPx(), durationMillis = 250)
        }
        ilerle(1_500)
        katman.assertCountEquals(0)
    }

    @Test
    fun geriTusuKatmaniKapatir() {
        val s = AfisOrnekleri.sayfalar(ustte = true)
        kur {
            KulisSahnesi(
                KulisHali.Hazir(s),
                AfisOrnekleri.bugun,
                onKapat = {},
                yuvalar = KulisYuvalari(afisKarti = { AfisKarti(it) }, ustKatman = { AfisKatmani(it) }),
                girisHareketi = false,
            )
        }
        ilerle(1_000)
        // Komşu sayfalarda da kart var; bugünün kartı (son sayfa) ekranda olan.
        kural.onAllNodesWithTag(AFIS_KARTI_ETIKETI).let { kartlar ->
            val n = kartlar.fetchSemanticsNodes().size
            (0 until n).map { kartlar[it] }.first { runCatching { it.assertIsDisplayed() }.isSuccess }.performClick()
        }
        ilerle(2_500)
        katman.assertCountEquals(1)
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        ilerle(1_500)
        katman.assertCountEquals(0)
    }

    @Test
    fun talkBackKarti() {
        val s = AfisOrnekleri.sayfalar()
        kur { Sahnecik(s) }
        val i = AfisHesap.icerik(s)!!
        val kart = kural.onNodeWithContentDescription(AfisHesap.kartOkunusu(i))
        kart.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        kart.assert(SemanticsMatcher("Afişi aç eylemi") { it.config.getOrNull(SemanticsActions.OnClick)?.label == AfisMetni.AFISI_AC })
        // Küçük resim dekoratif: afişin yazıları kartta ayrıca okunmaz.
        kural.onAllNodes(hasText(AfisMetni.SUNAR)).assertCountEquals(0)
        assertEquals("Haftanın afişi. Bu haftanın oyunu: Ertelenenlerin Dönüşü. 9 ile 15 Mart arası.", AfisHesap.kartOkunusu(i))
    }

    @Test
    fun talkBackAfisi() {
        val s = AfisOrnekleri.sayfalar()
        ac(s)
        val i = AfisHesap.icerik(s)!!
        kural.onNode(hasText(i.ad) and isHeading()).assertExists()
        kural.onNode(hasContentDescription(AfisHesap.bolumOkunusu(AfisMetni.BASROLLERDE, i.roller))).assertExists()
        kural.onNode(hasContentDescription(AfisHesap.bolumOkunusu(AfisMetni.KADRODA, i.kadro))).assertExists()
        kural.onNode(hasContentDescription(AfisHesap.bolumOkunusu(AfisMetni.BU_HAFTA, i.olgular))).assertExists()
        kural.onNode(hasContentDescription(AfisHesap.ayakOkunusu(i))).assertExists()
        kural.onNode(hasContentDescription(AfisMetni.DAMGA_OKUNUSU)).assertExists()
        // Bölme başlığı ve "kapat" eylemi.
        val bolme = kural.onNodeWithTag(AFIS_KATMANI_ETIKETI)
        bolme.assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, AfisMetni.HAFTANIN_AFISI))
        bolme.performSemanticsAction(SemanticsActions.Dismiss)
        ilerle(1_500)
        katman.assertCountEquals(0)
    }

    @Test
    fun rekorHaftasindaDamgaBirKezTitrer() {
        ac()
        assertEquals(1, titresim)
    }

    @Test
    fun rekorsuzHaftadaDamgaYok() {
        ac(AfisOrnekleri.sayfalar(rekorlu = false))
        assertEquals(0, titresim)
        kural.onAllNodes(hasContentDescription(AfisMetni.DAMGA_OKUNUSU)).assertCountEquals(0)
    }

    @Test
    fun hareketiAzaltAnindaAcilirAnindaKapanir() {
        kur(SahneHareket.Azaltilmis) { Sahnecik(AfisOrnekleri.sayfalar()) }
        kural.onNodeWithTag(AFIS_KARTI_ETIKETI).performClick()
        ilerle(16)
        kural.onNodeWithTag(AFIS_KAGIDI_ETIKETI).assertIsDisplayed()
        // Damganın titreşimi azaltılmış kipte de kalır (§9).
        ilerle(300)
        assertEquals(1, titresim)
        kural.onNodeWithContentDescription(AfisMetni.KAPAT).performClick()
        ilerle(16)
        kural.onAllNodesWithTag(AFIS_KAGIDI_ETIKETI).assertCountEquals(0)
        ilerle(300)
        katman.assertCountEquals(0)
    }
}
