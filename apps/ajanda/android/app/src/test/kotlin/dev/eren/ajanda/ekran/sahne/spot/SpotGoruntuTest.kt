package dev.eren.ajanda.ekran.sahne.spot

import android.app.Application
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * Spot'un cihazsız ekran görüntüleri (ışıkta, son öneri, alındı, dinleniyor × açık, koyu, büyük yazı, küçük ekran;
 * kabulün ortasından bir kare) ve sahte çekirdekle etkileşim (kabul, geri alma, geçme; TalkBack okunuşu).
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.spot.SpotGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SpotGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val dilim = ZoneId.of("Europe/Istanbul")
    private fun gunOnce(n: Long) = SIMDI.minusDays(n).toInstant().toEpochMilli()

    private val usta = SpotAdayi.kayittan(
        kayit("usta", "Ustayı ara", AjandaZamani.Belirsiz("haftaya bir ara"), olusturma = gunOnce(12)), GUN, dilim,
    )
    private val kargo = SpotAdayi.kayittan(kayit("kargo", "Kargoyu geri gönder", olusturma = gunOnce(23)), GUN, dilim)

    private fun isikta(a: SpotAdayi = usta, tur: Int = 0, kalan: Int = 3, not: String? = null) =
        SpotModeli.Isikta(a, tur, kalan, PAS_HAKKI, baskasiVar = true, bosAn = BosAn.Var(50), not = not)

    private fun ciz(ad: String, model: SpotModeli, hareket: SahneHareket = SahneHareket.Tam, onBugun: (() -> Unit)? = null) {
        kural.setContent {
            SahneTema(hareket = hareket) { Sayfa { SpotSahnesi(model, {}, {}, {}, {}, {}, onBugun = onBugun) } }
        }
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/$ad.png")
    }

    @Composable
    private fun Sayfa(icerik: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxSize()
                .kagitDokusu()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Sahne.olcu.kenar),
        ) {
            Spacer(Modifier.height(24.dp))
            Metin("Tarihsizler", stil = Sahne.yazi.gunBasligi)
            Spacer(Modifier.height(16.dp))
            icerik()
            Spacer(Modifier.height(16.dp))
            SpotDugmesi({})
        }
    }

    @Test fun isiktaAcik() = ciz("spot_isikta_acik", isikta())
    @Config(qualifiers = "+night") @Test fun isiktaKoyu() = ciz("spot_isikta_koyu", isikta())
    @Config(fontScale = 2f) @Test fun isiktaBuyukYazi() = ciz("spot_isikta_buyuk_yazi", isikta())
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun isiktaKucukEkran() = ciz("spot_isikta_kucuk_ekran", isikta())

    @Test fun sonOneri() = ciz("spot_son_oneri_acik", isikta(kargo, tur = 3, kalan = 0, not = "Önceki iş bu arada bitmiş."))

    @Test fun alindiAcik() = ciz("spot_alindi_acik", SpotModeli.Alindi(usta, kalanYigin = 4), onBugun = {})
    @Config(qualifiers = "+night") @Test fun alindiKoyu() = ciz("spot_alindi_koyu", SpotModeli.Alindi(kargo, kalanYigin = 0), onBugun = {})

    @Test fun dinleniyorAcik() = ciz("spot_dinleniyor_acik", SpotModeli.Dinleniyor(SpotMetinleri.HAK_BITTI))
    @Config(qualifiers = "+night") @Test fun dinleniyorKoyu() = ciz("spot_dinleniyor_koyu", SpotModeli.Dinleniyor(SpotMetinleri.HAK_BITTI))

    @Config(qualifiers = "+night") @Test fun sonOneriKoyu() = ciz("spot_son_oneri_koyu", isikta(kargo, tur = 3, kalan = 0, not = "Önceki iş bu arada bitmiş."))
    @Config(fontScale = 2f) @Test fun alindiBuyukYazi() = ciz("spot_alindi_buyuk_yazi", SpotModeli.Alindi(usta, kalanYigin = 4), onBugun = {})
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun alindiKucukEkran() = ciz("spot_alindi_kucuk_ekran", SpotModeli.Alindi(usta, kalanYigin = 4), onBugun = {})
    @Config(fontScale = 2f) @Test fun dinleniyorBuyukYazi() = ciz("spot_dinleniyor_buyuk_yazi", SpotModeli.Dinleniyor(SpotMetinleri.HAK_BITTI))
    @Config(qualifiers = KUCUK, fontScale = 1.3f) @Test fun dinleniyorKucukEkran() = ciz("spot_dinleniyor_kucuk_ekran", SpotModeli.Dinleniyor(SpotMetinleri.HAK_BITTI))

    /** Kabulün ortası: levha zıplamış, ışık tozu saçılıyor. */
    @Test
    fun alindiHareketOrtasi() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) { Sayfa { SpotSahnesi(SpotModeli.Alindi(kargo, 2), {}, {}, {}, {}, {}) } }
        }
        kural.mainClock.advanceTimeBy(260)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/spot_alindi_hareket.png")
    }

    /** Hareketi azalt: ilk karede her şey yerinde (koni yanık, levha görünür), savrulma yok. */
    @Test
    fun azaltilmisHareketteIlkKareTam() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(hareket = SahneHareket.Azaltilmis) { Sayfa { SpotSahnesi(isikta(), {}, {}, {}, {}, {}) } }
        }
        kural.mainClock.advanceTimeBy(16)
        kural.onNodeWithText("Ustayı ara").assertIsDisplayed()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/spot_isikta_azaltilmis.png")
    }

    @Test
    fun gizliHicbirSeyCizmez() {
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                SpotSahnesi(SpotModeli.Gizli(SpotModeli.Neden.BOS_YIGIN), {}, {}, {}, {}, {})
            }
        }
        kural.onNodeWithTag(SPOT_KABUL).assertDoesNotExist()
        kural.onNodeWithTag(SPOT_KAPAT).assertDoesNotExist()
    }

    /** El yazısı etiket düz metindir (eğim yalnız çizimde): TalkBack "spot sende" okur; büyük harfli etiket yok. */
    @Test
    fun etiketElYazisiDuzMetinOkunur() {
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) { Sayfa { SpotSahnesi(isikta(), {}, {}, {}, {}, {}) } }
        }
        kural.waitForIdle()
        assertEquals("spot sende", SpotMetinleri.ETIKET)
        kural.onNodeWithText(SpotMetinleri.ETIKET).assertIsDisplayed()
        kural.onAllNodesWithText("SPOT").assertCountEquals(0)
    }

    @Test
    fun depoylaKabulGeriAlmaVeGecme() {
        val c = SahteYuz()
        c.kayitlar["usta"] = kayit("usta", "Ustayı ara", AjandaZamani.Belirsiz("haftaya bir ara"), olusturma = gunOnce(12))
        c.kayitlar["zil"] = kayit("zil", "Kapı zilini değiştir", olusturma = gunOnce(4))
        c.kayitlar["kargo"] = kayit("kargo", "Kargoyu geri gönder", olusturma = gunOnce(2))
        val depo = SpotDeposu({ c }, Hemen, { it() }, { SIMDI }, IlkSecici, { "Europe/Istanbul" })
        kural.setContent { SahneTema(hareket = SahneHareket.Tam) { Sayfa { SpotAlani(depo) } } }
        kural.waitForIdle()

        // TalkBack: soru başlık, künye tek cümle, geçme düğmesi kalan hakkı söyler.
        kural.onNode(hasText("Şimdi şunu yapsan?").and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))).assertExists()
        kural.onNodeWithText("Ustayı ara", substring = true).assertIsDisplayed()
        kural.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "3 geçme hakkı kaldı")).assertExists()

        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        kural.onNodeWithText("“Ustayı ara” bugüne alındı.").assertIsDisplayed()
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, "Europe/Istanbul", null), c.kayitlar.getValue("usta").zaman)

        kural.onNodeWithTag(SPOT_GERI_AL).performClick()
        kural.waitForIdle()
        assertEquals(AjandaZamani.Belirsiz("haftaya bir ara"), c.kayitlar.getValue("usta").zaman)
        kural.onNodeWithText(SpotMetinleri.GERI_ALINDI).assertIsDisplayed()

        kural.onNodeWithTag(SPOT_GEC).performClick()
        kural.waitForIdle()
        kural.onNodeWithText("Kapı zilini değiştir").assertIsDisplayed()
        kural.onNodeWithText("Peki, buna ne dersin?").assertExists()

        kural.onNodeWithTag(SPOT_KAPAT).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SPOT_KABUL).assertDoesNotExist()
        assertTrue(depo.model.value is SpotModeli.Gizli)
    }

    companion object {
        const val KUCUK = "w320dp-h568dp-port-xhdpi"
    }
}
