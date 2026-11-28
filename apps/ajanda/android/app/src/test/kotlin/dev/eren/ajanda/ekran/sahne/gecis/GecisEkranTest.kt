package dev.eren.ajanda.ekran.sahne.gecis

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.performClick
import dev.eren.ajanda.cekirdek.GecisNedeni
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.GecisHareketi
import dev.eren.ajanda.ekran.sahne.bilesen.GecisOlcegi
import dev.eren.ajanda.ekran.sahne.bilesen.GecisSaydamligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEkrani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.GecisKaynagi
import dev.eren.ajanda.kimlik.GecisMetinleri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bugün'deki geçiş gösterimi (AYARLAR.md §6): koparma kartı ve `DEPO_DEGISTI` penceresi; işaret ancak çizildikten
 * sonra; döndürmede gösterilen yeniden açılmaz, gösterilmeyen kaybolmaz; TalkBack (pencere adı, başlığa odak, kart
 * tek odak); hareketi azalt.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GecisEkranTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val depoBasligi = "Başka bir Eren servisi"
    private val ayrildi = "Eren servisinden ayrıldı"

    private fun depo(k: SahteGecisKaynagi): BugunDeposu = gecisDeposu(k).also { it.acilisOynadi = true; it.basla() }

    private fun ciz(d: BugunDeposu, hareket: SahneHareket = SahneHareket.Tam) {
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) { BugunEkrani(d, GUN, onKayit = {}, onAyarlar = {}) }
        }
    }

    private fun pencerede(m: SemanticsMatcher) = kural.onNode(m.and(hasAnyAncestor(isDialog())))
    private fun pencereSayisi() = kural.onAllNodes(isDialog())

    @Test
    fun koparmaKartOlurCizilinceIsaretlenirTamamKapatir() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.KOPARMA, 1_000, koparma(kayit = 2, islem = 2)))
        val d = depo(k)
        assertEquals("ekran yokken işaret yok", 0, k.gosterildiSayisi())
        ciz(d)
        kural.waitForIdle()
        kural.onNode(hasText(ayrildi)).assertIsDisplayed()
        pencereSayisi().assertCountEquals(0)
        assertEquals(listOf("sonGecis", "gosterilmeli:1000", "gosterildi:1000"), k.cagrilar.toList())

        kural.onNode(hasContentDescription("Tamam: $ayrildi").and(hasClickAction())).performClick()
        kural.waitForIdle()
        kural.onNode(hasText(ayrildi)).assertDoesNotExist()
        assertNull(d.gecis.gecis.value)
        assertEquals(1, k.gosterildiSayisi())
    }

    @Test
    fun depoDegistiPencereOlarakAcilirAbaDonusuUyarisiyla() {
        val g = ozet(GecisNedeni.DEPO_DEGISTI, 7_000, koparma(kayit = 1, islem = 2, yanitsiz = 1))
        // Duraklama bildirimi aynı geçişi söylemiş: pencere yine açılır.
        val k = SahteGecisKaynagi(g).apply { bildirimde = 7_000 }
        ciz(depo(k))
        kural.waitForIdle()
        pencerede(hasText(depoBasligi)).assertIsDisplayed()
        for (s in GecisMetinleri.gecis(g).satirlar) pencerede(hasText(s)).assertExists()
        pencerede(hasText("Önceki Eren servisindeki kopya olduğu gibi duruyor", substring = true)).assertExists()
        // Kart olarak listede değil.
        assertTrue(kural.onAllNodes(hasText(depoBasligi).and(!hasAnyAncestor(isDialog()))).fetchSemanticsNodes().isEmpty())
        assertEquals(1, k.gosterildiSayisi())

        pencerede(hasText("Tamam").and(hasClickAction())).performClick()
        kural.waitForIdle()
        pencereSayisi().assertCountEquals(0)
        assertEquals(1, k.gosterildiSayisi())
    }

    /** Döndürme: depo yaşar, ekran yeniden kurulur, etkinlik `onStart`'ta yeniden okur. */
    @Test
    fun dondurmedeGosterilenYenidenAcilmazAcikOlanKaybolmaz() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.DEPO_DEGISTI, 7_000))
        val d = depo(k)
        val geri = StateRestorationTester(kural)
        geri.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) { BugunEkrani(d, GUN, onKayit = {}, onAyarlar = {}) }
        }
        kural.waitForIdle()
        pencerede(hasText(depoBasligi)).assertIsDisplayed()
        assertEquals(1, k.gosterildiSayisi())

        // Açıkken döndü: pencere yerinde, işaret yinelenmez.
        geri.emulateSavedInstanceStateRestore()
        d.basla()
        kural.waitForIdle()
        pencerede(hasText(depoBasligi)).assertIsDisplayed()
        assertEquals(1, k.gosterildiSayisi())

        // Kapatıldı, sonra döndü: yeniden açılmaz.
        pencerede(hasText("Tamam").and(hasClickAction())).performClick()
        kural.waitForIdle()
        geri.emulateSavedInstanceStateRestore()
        d.basla()
        kural.waitForIdle()
        pencereSayisi().assertCountEquals(0)
        assertEquals(1, k.gosterildiSayisi())
    }

    @Test
    fun cizilmedenDonenGecisKaybolmaz() {
        val k = SahteGecisKaynagi(ozet(GecisNedeni.ESLESME_KALDIRILDI, 2_000))
        val d = depo(k)
        // Ekran çizilmeden önce etkinlik yeniden kuruldu: yeniden okuma onu düşürmez, işaret de yazılmaz.
        d.basla()
        assertEquals(0, k.gosterildiSayisi())
        ciz(d)
        kural.waitForIdle()
        kural.onNode(hasText("Eşleşme kaldırıldı")).assertIsDisplayed()
        assertEquals(1, k.gosterildiSayisi())
    }

    @Test
    fun talkBackPencereAdiVeBaslikOdagi() {
        val g = ozet(GecisNedeni.DEPO_DEGISTI, 7_000)
        ciz(depo(SahteGecisKaynagi(g)))
        kural.waitForIdle()
        // Pencerenin adı başlık (açılınca okunur); odak başlıkta; başlık başlık olarak okunur.
        pencerede(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, depoBasligi)).assertExists()
        pencerede(
            hasText(depoBasligi)
                .and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .and(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true)),
        ).assertExists()
    }

    @Test
    fun talkBackKartTekOdak() {
        val kopar = ozet(GecisNedeni.KOPARMA, 8_000, koparma(kayit = 3, islem = 3))
        val satirlar = GecisMetinleri.gecis(kopar).satirlar
        ciz(depo(SahteGecisKaynagi(kopar)))
        kural.waitForIdle()
        var m = hasText(ayrildi).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        for (s in satirlar) m = m.and(hasText(s))
        kural.onNode(m).assertIsDisplayed()
        kural.onNode(hasContentDescription("Tamam: $ayrildi").and(hasClickAction())).assertIsDisplayed()
    }

    @Test
    fun hareketiAzaltOlcekYokSolmaKisa() {
        assertEquals(1f, GecisHareketi.ilkOlcek(SahneHareket.Azaltilmis))
        assertEquals(0.96f, GecisHareketi.ilkOlcek(SahneHareket.Tam))

        kural.mainClock.autoAdvance = false
        ciz(depo(SahteGecisKaynagi(ozet(GecisNedeni.DEPO_DEGISTI, 7_000))), SahneHareket.Azaltilmis)
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        val pencere = pencerede(SemanticsMatcher.keyIsDefined(GecisOlcegi))
        assertEquals("hiç büyümez", 1f, pencere.fetchSemanticsNode().config[GecisOlcegi])
        kural.mainClock.advanceTimeBy(SahneHareket.AZ_SOLMA_MS + 10L)
        assertEquals("kısa solma bitti", 1f, pencere.fetchSemanticsNode().config[GecisSaydamligi])
        kural.mainClock.autoAdvance = true
    }

    @Test
    fun tamHarekettePencereBuyuyerekGelir() {
        kural.mainClock.autoAdvance = false
        ciz(depo(SahteGecisKaynagi(ozet(GecisNedeni.DEPO_DEGISTI, 7_000))), SahneHareket.Tam)
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        val pencere = pencerede(SemanticsMatcher.keyIsDefined(GecisOlcegi))
        assertTrue("büyüme sürüyor", pencere.fetchSemanticsNode().config[GecisOlcegi] < 0.999f)
        // Azaltılmışta solma bu anda bitmişti; tam harekette (200 ms) sürüyor.
        kural.mainClock.advanceTimeBy(SahneHareket.AZ_SOLMA_MS + 10L)
        assertTrue("solma azaltılmıştakinden uzun", pencere.fetchSemanticsNode().config[GecisSaydamligi] < 1f)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        assertEquals(1f, pencere.fetchSemanticsNode().config[GecisOlcegi])
    }

    /** Üretim kaynağı yalnız Sahne etkinliğinde bağlanır: test etkinliğinde süreç çekirdeği açılmaz. */
    @Test
    fun uretimKaynagiTestEtkinligindeBaglanmaz() {
        val d = BugunDeposu(
            yuz = { dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi() },
            saat = { dev.eren.ajanda.ekran.sahne.bugun.SIMDI },
            calistirici = Hemen,
            anaya = { it() },
        )
        ciz(d)
        kural.waitForIdle()
        assertFalse(d.gecis.bagli)
        assertNull(GecisKaynagi.etkinliktenKur(kural.activity))
    }
}
