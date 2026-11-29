package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Kulis'in davranışı: hedefin Sahne'den açılıp kapanması (düğme ve geri tuşu), hikâyedeki değerden halkaya atlama,
 * günler arası kaydırma, "Kaynaklar"ın kaydırması, hatadan yeniden deneme, TalkBack karşılıkları.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    private fun kaynak(s: OrnekSenaryo = OrnekSenaryo.DOLU) = MotorKulisKaynagi(OrnekGozlem.motor(s), toplasin = false)
    private val baslik = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun.anlati.baslik

    private fun kur(
        kaynak: KulisKaynagi = kaynak(),
        yuvalar: KulisYuvalari = KulisYuvalari(),
        hareket: SahneHareket = SahneHareket.Tam,
        onKapat: () -> Unit = {},
    ) {
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                KulisEkrani(kaynak, bugun, onKapat = onKapat, yuvalar = yuvalar, girisHareketi = false, arkaPlan = EmptyCoroutineContext)
            }
        }
        kural.waitForIdle()
    }

    /** `Hedef.Kulis` Sahne'den açılır; "Kapat" ve geri tuşu Bugün'e döndürür. */
    @Test
    fun hedefSahnedenAcilipKapanir() {
        lateinit var gezgin: Gezgin
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(bugun, gezgin = gezgin, kulisKaynagi = kaynak())
            }
        }
        kural.runOnIdle { gezgin.ac(Hedef.Kulis()) }
        kural.waitUntil(10_000) { kural.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit).and(hasTextMatcher(baslik))).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(Hedef.Kulis(), gezgin.ust)
        kural.onNodeWithText(baslik).assertIsDisplayed()
        kural.onNodeWithContentDescription(KulisMetin.KAPAT).performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        kural.onNodeWithText(baslik).assertDoesNotExist()

        // Geri tuşu da kapatır; geçmiş bir günle açılış o günün sayfasını gösterir.
        val dun = bugun.minusDays(1)
        kural.runOnIdle { gezgin.ac(Hedef.Kulis(dun)) }
        kural.waitUntil(10_000) { kural.onAllNodes(hasContentDescription("Dün, ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        kural.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
    }

    private fun hasTextMatcher(t: String) = hasText(t)

    /** Komşu sayfalar da ağaçta durur (pager bir yanındakini hazır tutar): bugünün kâğıdıyla sınırla. */
    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))

    /** Hikâyedeki saate dokununca halka yuvasına o dakika iletilir (§7.1); bağlantının yakınına dokunmak da sayılır. */
    @Test
    fun hikayedekiSaatHalkayaAtar() {
        val atlamalar = mutableListOf<AnAtlama>()
        kur(
            yuvalar = KulisYuvalari(
                halka = { b ->
                    Box(Modifier.fillMaxWidth().height(348.dp).testTag("halka"))
                    LaunchedEffect(b.atlama) { b.atlama?.let { atlamalar += it } }
                },
            ),
        )
        val g = OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun
        val vitamin = g.halka.bitenIsler.first { it.anMs != null }
        val saat = dev.eren.ajanda.gozlem.TurkceMetin.saat(g.halka.yerel(vitamin.anMs!!).toLocalTime())
        val dk = HikayeCozucu.gunDakikasi(vitamin.anMs!!, g.halka.dilim, g.halka.tarih)!!

        val metin = kural.onNode(hasText("“${vitamin.baslik}”", substring = true) and bugunde)
        val yerlesim = mutableListOf<TextLayoutResult>()
        metin.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(yerlesim)
        val l = yerlesim.single()
        val i = l.layoutInput.text.text.indexOf(saat)
        assertTrue(i >= 0)
        val kutu = l.getBoundingBox(i + 2)
        // Önce değerin 8 dp altına (görünür alanın dışı, 48 dp hedefin içi): sayfa henüz kaymadı.
        metin.performTouchInput { click(kutu.bottomCenter.copy(y = kutu.bottom + 8.dp.toPx())) }
        kural.waitForIdle()
        assertEquals(1, atlamalar.size)
        assertEquals(dk, atlamalar.last().dakika)

        // Sayfa halkayı ortalamak için kaydı; başa dönüp bağlantının kendisine dokun.
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -10_000f) }
        kural.waitForIdle()
        metin.performTouchInput { click(kutu.center) }
        kural.waitForIdle()
        assertEquals(2, atlamalar.size)
        assertEquals(dk, atlamalar.last().dakika)
        kural.onNode(hasTestTag("halka") and bugunde).assertIsDisplayed()
    }

    /** İlk okuma atar, toplamadan sonraki okuma başarır: hata sayfası kalmaz, Kulis kendiliğinden açılır. */
    @Test
    fun ilkOkumaAtsaDaToplamadanSonraAcilir() {
        var deneme = 0
        val ic = kaynak()
        kur(kaynak = object : KulisKaynagi by ic {
            override fun ozet(): KulisOzeti = if (deneme++ == 0) error("disk") else ic.ozet()
        })
        kural.onNodeWithText(baslik).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.HATA_BASLIGI).assertDoesNotExist()
    }

    /** Sağa kaydırma bir önceki güne geçer; üst çubuk TalkBack'e gün ve sırayı okur. */
    @Test
    fun gunlerArasiKaydirma() {
        kur()
        val n = (KulisEsleyici.yukle(kaynak()) as KulisHali.Hazir).sayfalar.gunler.size
        kural.onNodeWithContentDescription("Bugün, $n günden $n.").assertExists()
        kural.onRoot().performTouchInput { swipeRight(startX = width * 0.15f, endX = width * 0.95f) }
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Dün, $n günden ${n - 1}.").assertExists()
        kural.onNodeWithText(KulisMetin.tarihSatiri(bugun.minusDays(1))).assertIsDisplayed()
    }

    /** "Kaynaklar" sayfayı kaynaklar yuvasına kaydırır. */
    @Test
    fun kaynaklarDugmesiKaydirir() {
        kur(
            yuvalar = KulisYuvalari(
                halka = { Box(Modifier.fillMaxWidth().height(348.dp)) },
                kocanlar = { Box(Modifier.fillMaxWidth().height(218.dp)) },
                kaynaklar = { Box(Modifier.fillMaxWidth().height(200.dp).testTag("kaynaklar")) },
            ),
        )
        kural.onNode(hasTestTag("kaynaklar") and bugunde).assertIsNotDisplayed()
        kural.onNodeWithContentDescription(KulisMetin.KAYNAKLAR).performClick()
        kural.waitForIdle()
        kural.onNode(hasTestTag("kaynaklar") and bugunde).assertIsDisplayed()
    }

    /** Okuma hatasında "Yeniden dene" yeniden okur (açılış iki kez okur: eldeki veri, sonra toplanmış veri). */
    @Test
    fun hatadanYenidenDene() {
        var deneme = 0
        val ic = kaynak()
        val bozukSonraIyi = object : KulisKaynagi by ic {
            override fun ozet(): KulisOzeti = if (deneme++ < 2) error("disk") else ic.ozet()
        }
        kur(kaynak = bozukSonraIyi)
        kural.onNodeWithText(KulisMetin.HATA_BASLIGI).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.HATA_OKUMA).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.AYARLARI_AC).assertDoesNotExist()
        kural.onNodeWithText(KulisMetin.YENIDEN_DENE).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(baslik).assertIsDisplayed()
    }

    /** İzin yokken not ve "İzin ver" görünür; öğreniyor kartının gravürü anlamlıdır (TalkBack). */
    @Test
    fun durumlarinTalkBackKarsiliklari() {
        kur(kaynak(OrnekSenaryo.IZIN_YOK))
        kural.onNode(hasText(KulisMetin.IZIN_NOTU) and bugunde).assertIsDisplayed()
        kural.onNode(hasText(KulisMetin.IZIN_VER) and bugunde).assertExists()
        // Başlık TalkBack başlığıdır; Kapat ve Kaynaklar düğmedir.
        val basliklar = kural.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).fetchSemanticsNodes()
        assertTrue(basliklar.isNotEmpty())
        kural.onNodeWithContentDescription(KulisMetin.KAYNAKLAR).assertExists()
    }

    @Test
    fun ogreniyorGravuruAciklamali() {
        kur(kaynak(OrnekSenaryo.OGRENIYOR))
        kural.onNode(hasContentDescription(KulisMetin.SUFLER_GRAVURU) and bugunde).assertExists()
        kural.onNode(hasText(KulisMetin.SUFLOR_EZBERLIYOR) and bugunde).assertExists()
        kural.onNode(hasContentDescription("gündür izliyor", substring = true) and bugunde).assertExists()
    }

    /** Hareketi azalt: giriş istense de başlık ilk karede okunur, yazılış oynamaz. */
    @Test
    fun azaltIlkKaredeTam() {
        kural.mainClock.autoAdvance = false
        val hal = KulisEsleyici.yukle(kaynak())
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                KulisSahnesi(hal, bugun, onKapat = {}, girisHareketi = true)
            }
        }
        kural.mainClock.advanceTimeByFrame()
        kural.onNodeWithText(baslik).assertIsDisplayed()
    }
}
