package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.Gozlemci
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.isik.gunIsigi
import dev.eren.ajanda.ekran.sahne.perde.GUNU_KAPAT
import dev.eren.ajanda.ekran.sahne.perde.INDIR
import dev.eren.ajanda.ekran.sahne.perde.PERDE_ADI
import dev.eren.ajanda.ekran.sahne.spot.SPOT_BUGUN
import dev.eren.ajanda.ekran.sahne.spot.SPOT_GEC
import dev.eren.ajanda.ekran.sahne.spot.SPOT_KABUL
import dev.eren.ajanda.ekran.sahne.spot.SpotMetinleri
import dev.eren.ajanda.ekran.sahne.spot.SpotModeli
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
import java.time.ZonedDateTime

/**
 * Işık, Spot ve Perde'nin gerçek Sahne ekranlarına bağlanışı (sahte çekirdek, sabit an; tek saat SahneKok'a,
 * Bugün deposuna ve Spot'a aynı yerden): ışık Bugün'de yanar, saatsiz sahne ışıksızdır; Spot yalnız gündüz, boş anda
 * ve yoğun olmayan günde kendiliğinden yanar, Tarihsizler'den çağrılır ve kabulü Bugün'e iner; Perde yalnız akşam
 * önerilir, açılır, geri tuşuyla ve gece yarısı kalkar; akşam Spot Bugün'de yanmaz (ikisi aynı anda görünmez).
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GunSahnesiTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
    private val c = BugunCekirdegi()
    private var simdi: ZonedDateTime = gununAni("14:20")
    private lateinit var sahne: BagliSahne
    private lateinit var gezgin: Gezgin

    private fun ac(saat: String, saatli: Boolean = true) {
        simdi = gununAni(saat)
        sahne = BagliSahne(c) { simdi }.basla()
        kural.setContent {
            SahneTema(hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(
                    bugun = GUN, gezgin = gezgin, bugunDeposu = sahne.depo,
                    saat = if (saatli) ({ simdi }) else null, spotDeposu = sahne.spot,
                )
            }
        }
        kural.waitForIdle()
    }

    private fun spotSorusu() = SpotMetinleri.soru(0, false)
    private fun spotYok() = kural.onAllNodesWithText(spotSorusu()).assertCountEquals(0)
    private fun spotGorunsun() = kural.onNode(DIKEY_LISTE).performScrollToNode(hasTestTag(SPOT_GEC))

    // --- Saat -------------------------------------------------------------------------------------

    @Test
    fun spotVaktiGunduzdur() {
        assertFalse(SahneSaati.spotVakti(LocalTime.of(6, 59)))
        assertTrue(SahneSaati.spotVakti(LocalTime.of(7, 0)))
        assertTrue(SahneSaati.spotVakti(LocalTime.of(18, 59)))
        assertFalse(SahneSaati.spotVakti(LocalTime.of(19, 0)))
        assertFalse(SahneSaati.spotVakti(LocalTime.of(23, 59)))
        assertFalse(SahneSaati.spotVakti(LocalTime.MIDNIGHT))
    }

    @Test
    fun tekGozlemciIkiDinleyiciyeBildirir() {
        val gelen = mutableListOf<String>()
        val bugun = object : Gozlemci {
            override fun degisti(degisim: Degisim) {
                gelen += "bugun"
                error("Bugün'ün hatası Spot'u durdurmaz")
            }
        }
        val ikisi = bugun.ileBirlikte { gelen += "spot:${it.kayitlar}" }
        runCatching { ikisi.degisti(Degisim(listOf("zil"), false, false, false, false, emptyList())) }
        assertEquals(listOf("bugun", "spot:[zil]"), gelen)
    }

    // --- Işık -------------------------------------------------------------------------------------

    @Test
    fun isikBugundeYanar() {
        c.gunuKur()
        ac("14:20")
        kural.onNodeWithContentDescription(gunIsigi(simdi).okunus).assertExists()
    }

    @Test
    fun saatsizSahneIsiksizdirVeSpotPerdeYoktur() {
        c.gunuKur()
        ac("20:30", saatli = false)
        kural.onAllNodes(hasContentDescription("Gün ışığı", substring = true)).assertCountEquals(0)
        kural.onAllNodesWithText(GUNU_KAPAT).assertCountEquals(0)
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI), sahne.spot.model.value)
    }

    // --- Spot -------------------------------------------------------------------------------------

    @Test
    fun spotBosAndaKendiligindenYanar() {
        c.gunuKur()
        ac("13:00")
        spotGorunsun()
        kural.onNodeWithText(spotSorusu()).assertExists()
        kural.onNodeWithText("Kapı zilini değiştir").assertExists()
        // Gündüz perde önerilmez.
        kural.onAllNodesWithText(GUNU_KAPAT).assertCountEquals(0)
    }

    @Test
    fun spotSiradakiIsYakinkenYanmaz() {
        c.gunuKur()
        ac("14:35") // 14:45'te araba: 10 dakika.
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.DOLU_AN), sahne.spot.model.value)
        spotYok()
    }

    @Test
    fun spotYogunGundeYanmaz() {
        val b = GUN.toString()
        for (i in 0 until 13) {
            c.ekle(kayit("y$i", "İş $i", an(b, String.format(java.util.Locale.ROOT, "%02d:%02d", 15 + i / 2, if (i % 2 == 0) 0 else 30))))
        }
        c.tarihsizler()
        ac("09:00")
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI), sahne.spot.model.value)
        spotYok()
    }

    @Test
    fun spotGeceYanmaz() {
        c.gunuKur()
        ac("06:30")
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI), sahne.spot.model.value)
    }

    @Test
    fun tarihsizlerdenCagrilirKabuluBugunuGosterir() {
        c.gunuKur()
        ac("20:30")
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.TARIHSIZ) }
        kural.waitForIdle()
        spotYok()
        kural.onNodeWithText(SpotMetinleri.CAGIR).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(spotSorusu()).assertExists()
        // Kart görününce çağırma düğmesi kalkar.
        kural.onAllNodesWithText(SpotMetinleri.CAGIR).assertCountEquals(0)

        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        // Yalnız v2 zamanı yazıldı: saatsiz bugün, düzenleme yolundan (temelli).
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, "Europe/Istanbul", null), c.sahte.kayitlar["zil"]!!.zaman)
        assertTrue("duzenle:zil:temelli" in c.cagrilar)

        kural.onNodeWithTag(SPOT_BUGUN).performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.sekme)
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasText("Kapı zilini değiştir"))
        kural.onNodeWithText("Kapı zilini değiştir").assertExists()
    }

    // --- Perde ------------------------------------------------------------------------------------

    @Test
    fun perdeGunduzOnerilmez() {
        c.gunuKur()
        ac("18:59")
        kural.onAllNodesWithText(GUNU_KAPAT).assertCountEquals(0)
    }

    @Test
    fun perdeAksamAcilirGeriTusuKaldirir() {
        c.gunuKur(aksam = true)
        ac("20:30")
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(INDIR).assertExists()
        kural.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, PERDE_ADI)).assertExists()

        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitForIdle()
        kural.onAllNodesWithText(INDIR).assertCountEquals(0)
        // Geri tuşu perdeyi kaldırdı, sekmeyi değil.
        assertEquals(Hedef.Sekme.BUGUN, gezgin.sekme)
        kural.onNodeWithText(GUNU_KAPAT).assertExists()
    }

    @Test
    fun geceYarisiPerdeKendiligindenKalkar() {
        c.gunuKur(aksam = true)
        ac("23:59")
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(INDIR).assertExists()
        simdi = gununAni("00:01").plusDays(1)
        kural.mainClock.advanceTimeBy(61_000)
        kural.waitForIdle()
        kural.onAllNodesWithText(INDIR).assertCountEquals(0)
        kural.onAllNodesWithText(GUNU_KAPAT).assertCountEquals(0)
    }

    @Test
    fun aksamSpotBugundeYanmazPerdeyleCakismaz() {
        c.gunuKur(aksam = true)
        ac("20:30")
        // Akşam Spot kendiliğinden yanmaz; Tarihsizler'de çağrılsa da Bugün'de kart çıkmaz, davet perdenindir.
        assertEquals(SpotModeli.Gizli(SpotModeli.Neden.UYANMADI), sahne.spot.model.value)
        kural.runOnIdle {
            sahne.spot.uyandir(zorla = true)
        }
        kural.waitForIdle()
        assertTrue(sahne.spot.model.value is SpotModeli.Isikta)
        spotYok()
        kural.onNodeWithText(GUNU_KAPAT).assertExists()
    }

    @Test
    fun gunduzSpotVarkenPerdeDavetiYok() {
        c.gunuKur()
        ac("11:00")
        spotGorunsun()
        kural.onNodeWithText(spotSorusu()).assertExists()
        kural.onAllNodesWithText(GUNU_KAPAT).assertCountEquals(0)
    }
}
