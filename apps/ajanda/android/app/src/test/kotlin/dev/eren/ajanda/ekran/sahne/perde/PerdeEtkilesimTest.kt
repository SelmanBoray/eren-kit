package dev.eren.ajanda.ekran.sahne.perde

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Perdenin davranışı: hareketi azalt, TalkBack, alkış eylemi, perdeyi indirme, kapatma ve geri tuşu. */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class PerdeEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private var kapandi = 0

    private fun kur(gun: BugunModeli, hareket: SahneHareket) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) { GunPerdesi(gun, AKSAM, onKapat = { kapandi++ }) }
        }
        kural.mainClock.advanceTimeByFrame()
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    private val sahne = hasContentDescription("selam veriyor", substring = true)

    /** Hareket azaltılmışken ilk karede özet tam: başlık, kadro, emanet, afiş ve sahne okunuşu. */
    @Test
    fun azaltIlkKaredeOzetOkunur() {
        kur(Gunler.DOLU, SahneHareket.Azaltilmis)
        kural.onNodeWithText("Bugün 4 iş bitti.").assertIsDisplayed()
        kural.onNodeWithText("2 iş yarına emanet; acelesi yok.").assertIsDisplayed()
        kural.onNodeWithText("Kahve molası", substring = true, useUnmergedTree = true).assertExists()
        // Kadroda saat adın yanında el yazısıyla durur; TalkBack satırı tek düğüm okur ("Kahve molası, 10:30").
        kural.onNodeWithText("10:30", useUnmergedTree = true).assertExists()
        val satir = kural.onNodeWithText("Kahve molası", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text]
        assertEquals(listOf("Kahve molası", "10:30"), satir.map { it.text })
        kural.onNodeWithText("Market alışverişi ve Su faturası").assertExists()
        kural.onNodeWithText("Kitap iadesi · 11:00 ve 1 iş daha").assertExists()
        val okunus = kural.onNode(sahne).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        assertEquals("Sahnede bugün biten işler selam veriyor: Vitamin, Kahve molası, Kargo teslimi ve Akşam yürüyüşü.", okunus)
        // Başlık TalkBack'te başlık olarak gezilir.
        val basliklar = kural.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes()
        assertTrue(basliklar.size >= 3)
    }

    /** Azaltılmış kipte perde inişi yalnız kısa bir solmadır: 200 ms içinde kapanış sözü okunur. */
    @Test
    fun azaltPerdeKisaSolmaylaIner() {
        kur(Gunler.DOLU, SahneHareket.Azaltilmis)
        kural.onNodeWithText(INDIR).performClick()
        ilerle(200)
        kural.onNodeWithText("İyi geceler.", useUnmergedTree = true).assertExists()
        kural.onNodeWithText("Bugün 4 iş bitti.").assertDoesNotExist()
        kural.onNodeWithText(KAPAT).performClick()
        assertEquals(1, kapandi)
    }

    @Test
    fun alkisEylemiYalnizSahnedeBiriVarken() {
        kur(Gunler.DOLU, SahneHareket.Tam)
        ilerle(6_000)
        val dugum = kural.onNode(sahne)
        val eylemler = dugum.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(ALKISLA), eylemler.map { it.label })
        kural.runOnUiThread { eylemler.single().action() }
        ilerle(1_000)
        kural.onNode(sahne).assertExists()
    }

    @Test
    fun sakinGundeAlkisYokLambaOkunur() {
        kur(Gunler.SAKIN, SahneHareket.Tam)
        ilerle(6_000)
        val d = kural.onNode(hasContentDescription("Sahne boş; ortada tek bir lamba yanıyor.")).fetchSemanticsNode()
        assertTrue(SemanticsActions.CustomActions !in d.config)
        kural.onNodeWithText(ALKIS_IPUCU).assertDoesNotExist()
        kural.onNodeWithText("Bugün sahne sakindi.").assertExists()
    }

    /** Tam hareket: perde açılır, iner; perde inince alttakiler TalkBack'ten gizlenir, "Kapat" bir kez kapatır. */
    @Test
    fun perdeIninceKapanisVeKapat() {
        kur(Gunler.HEPSI, SahneHareket.Tam)
        ilerle(6_000)
        kural.onNodeWithText("Bugün 3 iş bitti.").assertIsDisplayed()
        kural.onNodeWithText(INDIR).performClick()
        ilerle(4_000)
        kural.onNodeWithText("Bugün 3 iş bitti.").assertDoesNotExist()
        kural.onNodeWithText("İyi geceler.", useUnmergedTree = true).assertExists()
        kural.onNodeWithText(PerdeOzeti.KAPANIS_ALT, useUnmergedTree = true).assertExists()
        assertEquals(0, kapandi)
        kural.onNodeWithText(KAPAT).performClick()
        assertEquals(1, kapandi)
    }

    @Test
    fun geriTusuKapatir() {
        kur(Gunler.DOLU, SahneHareket.Tam)
        ilerle(500)
        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        assertEquals(1, kapandi)
    }

    /** Büyük yazı ve küçük ekranda bile "Perdeyi indir" ekranın içinde (program kayar, düğme sabit). */
    @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 2f)
    @Test
    fun kalabalikBuyukYazidaDugmeEkranda() {
        kur(Gunler.KALABALIK, SahneHareket.Tam)
        ilerle(6_000)
        val kok = kural.onRoot().fetchSemanticsNode().boundsInRoot
        val d = kural.onNodeWithText(INDIR).fetchSemanticsNode().boundsInRoot
        assertTrue("$d / $kok", d.bottom <= kok.bottom + 0.5f && d.top >= kok.top && d.height >= 48f * kural.density.density - 0.5f)
    }
}
