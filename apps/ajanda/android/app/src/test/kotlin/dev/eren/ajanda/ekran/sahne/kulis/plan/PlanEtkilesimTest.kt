package dev.eren.ajanda.ekran.sahne.kulis.plan

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.AnAtlama
import dev.eren.ajanda.ekran.sahne.kulis.KulisEkrani
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvalari
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.kagitEtiketi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Plan ve gerçeğin davranışı: satıra dokununca halkaya plan dakikası (yuva bağlamıyla ve bütün Kulis içinde),
 * "Hepsini göster", plan yokken hiçbir şey, saatli iş yokken tek satır, TalkBack karşılıkları (§12).
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class PlanEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun kaynak() = MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)
    private val sayfalar by lazy { (KulisEsleyici.yukle(kaynak()) as KulisHali.Hazir).sayfalar }

    private fun baglam(
        plan: List<dev.eren.ajanda.ekran.sahne.kulis.PlanSatiriModeli>?,
        atla: (Int) -> Unit = {},
    ): KulisYuvaBaglami {
        val g = sayfalar.bugun
        // Örnek günün başka güne alınan işleri bu testin satırlarına karışmasın.
        val gun = g.copy(plan = plan, gorunum = g.gorunum.copy(plan = g.gorunum.plan?.copy(ertelemeler = emptyList())))
        return KulisYuvaBaglami(gun, sayfalar, false, { Long.MAX_VALUE }, null, atla, {}, {})
    }

    private fun ciz(hareket: SahneHareket = SahneHareket.Tam, icerik: @Composable () -> Unit) {
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                Column(Modifier.padding(horizontal = 20.dp)) { icerik() }
            }
        }
        kural.waitForIdle()
    }

    /** Satıra dokunmak `anaAtla`'yı o işin plan dakikasıyla çağırır (§7.1), her dokunuşta yeniden. */
    @Test
    fun satiraDokununcaPlanDakikasi() {
        val atlanan = mutableListOf<Int>()
        ciz { PlanVeGercekBolumu(baglam(PlanOrnekleri.doluSatirlar()) { atlanan += it }) }
        kural.onNodeWithTag(planSatiriEtiketi("3")).performClick()
        kural.onNodeWithTag(planSatiriEtiketi("1")).performClick()
        kural.onNodeWithTag(planSatiriEtiketi("3")).performClick()
        assertEquals(listOf(14 * 60, 9 * 60, 14 * 60), atlanan)
    }

    /** Bütün Kulis içinde: satıra dokununca iskelet halka yuvasına aynı dakikayı iletir. */
    @Test
    fun kulisIcindeHalkayaAtar() {
        val atlamalar = mutableListOf<AnAtlama>()
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                KulisEkrani(
                    kaynak(), sayfalar.bugun.tarih, onKapat = {},
                    yuvalar = KulisYuvalari(
                        halka = { b ->
                            Box(Modifier.fillMaxWidth().height(348.dp).testTag("halka"))
                            LaunchedEffect(b.atlama) { b.atlama?.let { atlamalar += it } }
                        },
                        planVeGercek = { PlanVeGercekBolumu(it) },
                    ),
                    girisHareketi = false, arkaPlan = EmptyCoroutineContext,
                )
            }
        }
        kural.waitForIdle()
        val ilk = PlanHesap.defter(sayfalar.bugun, sayfalar.simdi)!!.kalemler.first { it.sonuc != PlanSonucu.TASINDI }
        val bugunde = hasAnyAncestor(hasTestTag(kagitEtiketi(sayfalar.bugun.tarih)))
        val satir = kural.onNode(hasTestTag(planSatiriEtiketi(ilk.kimlik)) and bugunde)
        satir.performScrollTo()
        kural.waitForIdle()
        satir.performClick()
        kural.waitForIdle()
        assertEquals(ilk.planDk, atlamalar.last().dakika)
        kural.onNode(hasTestTag("halka") and bugunde).assertIsDisplayed()
    }

    /** Altıdan fazla satırda ilk beşi ve "Hepsini göster (8)"; dokununca hepsi, düğme gider. */
    @Test
    fun hepsiniGoster() {
        ciz { PlanVeGercekIcerigi(PlanOrnekleri.cok(), onSatir = {}) }
        val satirlar = SemanticsMatcher("plan satırı") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("plan_satiri_") == true }
        kural.onAllNodes(satirlar).assertCountEquals(5)
        kural.onNodeWithText(KulisMetin.hepsiniGoster(8)).assertIsDisplayed()
        kural.onNodeWithTag(HEPSINI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onAllNodes(satirlar).assertCountEquals(8)
        kural.onAllNodesWithTag(HEPSINI_GOSTER_ETIKETI).assertCountEquals(0)
    }

    /** Altı satır kısaltılmaz. */
    @Test
    fun altiSatirKisaltilmaz() {
        ciz { PlanVeGercekIcerigi(PlanOrnekleri.dolu(), onSatir = {}) }
        kural.onAllNodesWithTag(HEPSINI_GOSTER_ETIKETI).assertCountEquals(0)
        kural.onNodeWithTag(planSatiriEtiketi("6")).assertExists()
    }

    /** Ajanda kaynağı kapalı (`plan == null`): bölüm hiç çizilmez (yüksekliği sıfır; iskelet 40 dp'yi koymaz). */
    @Test
    fun planYokkenHicbirSey() {
        ciz { Box(Modifier.testTag("yuva")) { PlanVeGercekBolumu(baglam(null)) } }
        kural.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit)).assertCountEquals(0)
        assertEquals(0, kural.onNodeWithTag("yuva").fetchSemanticsNode().size.height)
    }

    /** Boş liste (ajanda açık, o gün iş yok): başlık ve tek satır. */
    @Test
    fun bosListedeTekSatir() {
        ciz { PlanVeGercekBolumu(baglam(emptyList())) }
        kural.onNodeWithText(KulisMetin.PLAN_VE_GERCEK).assertIsDisplayed()
        kural.onNodeWithText(PlanMetni.bosSatir(bugunMu = true)).assertIsDisplayed()
    }

    /** Yalnız saatsiz işler: karşılaştırılacak saatli iş yok, tek satır. */
    @Test
    fun yalnizSaatsizIsler() {
        ciz { PlanVeGercekIcerigi(PlanOrnekleri.saatsiz(), onSatir = {}) }
        kural.onNodeWithText(PlanMetni.bosSatir(bugunMu = false)).assertIsDisplayed()
        kural.onAllNodes(SemanticsMatcher("satır") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("plan_satiri_") == true })
            .assertCountEquals(0)
    }

    /**
     * TalkBack (§12): başlık başlık olarak; satır tek düğüm, metni "Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika
     * geç. Pazartesiden taşındı.", düğme rolü ve "Halkada göster" eylemi; satırın iç yazıları ayrıca okunmaz; ölçek
     * başlığı dekoratif.
     */
    @Test
    fun talkBack() {
        ciz { PlanVeGercekIcerigi(PlanOrnekleri.dolu(), onSatir = {}) }
        kural.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit)).assertExists()
        val n = kural.onNodeWithTag(planSatiriEtiketi("3")).fetchSemanticsNode()
        assertEquals(listOf("Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika geç. Pazartesiden taşındı."), n.config[SemanticsProperties.ContentDescription])
        assertEquals(Role.Button, n.config[SemanticsProperties.Role])
        assertEquals(PlanMetni.HALKADA_GOSTER, n.config[SemanticsActions.OnClick].label)
        kural.onAllNodes(SemanticsMatcher("iç yazı") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == "Kargo teslimi" } == true })
            .assertCountEquals(0)
        kural.onAllNodes(SemanticsMatcher("ölçek") { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == PlanMetni.OLCEK_PLAN } == true })
            .assertCountEquals(0)
        // Özet cümlesi düz metin olarak okunur.
        kural.onNodeWithText(PlanMetni.ozet(PlanOrnekleri.dolu())).assertExists()
        // Başka güne alınan iş de tek düğüm.
        val t = kural.onNodeWithTag(planSatiriEtiketi("5")).fetchSemanticsNode()
        assertEquals(listOf("Kitap iadesi. Plan 17:00, cumartesiye alındı."), t.config[SemanticsProperties.ContentDescription])
    }

    /** Hareketi azalt: dokunma yine atlar (ilk karenin tam çizimi `PlanGoruntuTest.azaltIlkKare`'de). */
    @Test
    fun hareketiAzaltDokunma() {
        val atlanan = mutableListOf<Int>()
        ciz(SahneHareket.Azaltilmis) { PlanVeGercekIcerigi(PlanOrnekleri.dolu(), onSatir = { atlanan += it }) }
        kural.onNodeWithTag(planSatiriEtiketi("2")).performClick()
        assertEquals(listOf(11 * 60), atlanan)
    }
}
