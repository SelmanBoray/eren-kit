package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.Gozlemci
import dev.eren.ajanda.cekirdek.KayitDurumu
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
import dev.eren.ajanda.ekran.sahne.spot.SPOT_GERI_AL
import dev.eren.ajanda.ekran.sahne.spot.SPOT_KABUL
import dev.eren.ajanda.ekran.sahne.spot.SpotMetinleri
import dev.eren.ajanda.ekran.sahne.spot.SpotModeli
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    /** Spot'un düğme sırası listede yüzen alt çubuğun üstünde (gerçek dokunuş çubuğa gitmesin). */
    private fun spotGorunsun() = kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(SPOT_GEC))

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

        // Düğmeler yüzen alt çubuğun üstünde olsun (kart uzarsa dokunuş çubuğa gitmesin).
        kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(SPOT_KABUL))
        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        // Yalnız v2 zamanı yazıldı: saatsiz bugün, düzenleme yolundan (temelli).
        assertEquals(AjandaZamani.Gun(GUN.toString(), null, "Europe/Istanbul", null), c.sahte.kayitlar["zil"]!!.zaman)
        assertTrue("duzenle:zil:temelli" in c.cagrilar)

        kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(SPOT_BUGUN))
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

    // --- Bulgular: perde dokunuş geçirmez, kadro değişimi perdeyi baştan oynatmaz, kabul görünür kalır ------------

    private fun yazmalar() = c.cagrilar.filter { y ->
        listOf("durum", "duzenle", "ekle", "sil", "onayla", "geriYukle").any { y.startsWith("$it:") || y == it }
    }

    /** [m]'nin (ilk eşleşenin) ortası, kökün piksel koordinatında. */
    private fun ortasi(m: SemanticsMatcher): Offset =
        kural.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().first { it.boundsInRoot.height > 0f }.boundsInRoot.center

    /**
     * Ekranda görünen ilk levhanın üst kısmında bir nokta (perdenin boş sahnesinin altına düşsün diye üst kenara yakın):
     * tamamlanabilir levhalar "Tamamla" özel eylemini taşır.
     */
    private fun levhaNoktasi(): Offset {
        val tamamla = SemanticsMatcher("Tamamla eylemi") { n ->
            n.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == "Tamamla" } == true &&
                n.config.getOrNull(SemanticsActions.OnClick)?.label == "Aç"
        }
        val b = kural.onAllNodes(tamamla).fetchSemanticsNodes().filter { it.boundsInRoot.height > 0f }.minBy { it.boundsInRoot.top }.boundsInRoot
        return Offset(b.center.x, b.top + with(kural.density) { 24.dp.toPx() })
    }

    private fun altindakiDegismedi(evre: String) {
        assertEquals("$evre: gezinme değişmedi", Hedef.Sekme.BUGUN, gezgin.ust)
        assertEquals("$evre: katman açılmadı", 1, gezgin.derinlik)
        assertEquals("$evre: çekirdeğe hiçbir işlem gitmedi", emptyList<String>(), yazmalar())
        assertTrue("$evre: hiçbir iş tamamlanmadı", c.sahte.kayitlar.values.all { it.durum == KayitDurumu.ACIK })
    }

    /**
     * Alttaki her hedefe ayrı ayrı dokunur (biri geçerse ikincisi onun açtığını kapatmasın diye her birinden sonra
     * denetler) ve levhayı sağa çeker (tamamlama hareketi).
     */
    private fun alttakilereDokun(evre: String, hedefler: List<Pair<String, Offset>>, levha: Offset) {
        for ((ad, h) in hedefler) {
            kural.onRoot().performTouchInput { click(h) }
            kural.mainClock.advanceTimeBy(120)
            altindakiDegismedi("$evre, $ad")
        }
        kural.onRoot().performTouchInput {
            down(levha)
            repeat(10) { moveBy(Offset(25f, 0f), delayMillis = 16) }
            advanceEventTime(120)
            up()
        }
        kural.mainClock.advanceTimeBy(160)
        altindakiDegismedi("$evre, levhayı çekme")
    }

    @Test
    fun perdeAcikkenAltindakiHicbirSeyDokunusAlmaz() {
        // Akşam; hiçbir iş bitmemiş ama açık işler var: sahne boş (alkış yok), alttaki levhalar sağa çekilebilir.
        c.gunuKur()
        ac("20:30")
        val levha = levhaNoktasi()
        val sekmeler = kural.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab), useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.config.getOrNull(SemanticsProperties.Selected) == false }.map { it.boundsInRoot.center }
        val arti = ortasi(hasContentDescription("Yeni kayıt"))
        val ayarlar = ortasi(hasContentDescription("Ayarlar"))
        c.sahte.sifirla()

        kural.mainClock.autoAdvance = false
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        // Kalkış: perde kapalı, üstünde günün adı; sonra kalkar (bekleme 450 ms + kalkış 1100 ms).
        kural.mainClock.advanceTimeBy(100)
        kural.onNodeWithText(PERDE_ADI).assertExists()
        // Seçili olmayan sekmeler perdenin "Perdeyi indir" düğmesinin altına düşer (o dokunuş perdenindir, perdeyi
        // indirir); alt çubuğun düğme dışındaki hedefi artıdır.
        val dugme = kural.onNode(hasText(INDIR).and(hasClickAction())).fetchSemanticsNode().boundsInRoot
        assertTrue(sekmeler.isNotEmpty() && sekmeler.all { dugme.contains(it) })
        assertFalse(dugme.contains(arti))
        val hedefler = listOf("artı" to arti, "ayarlar" to ayarlar, "levha" to levha)
        alttakilereDokun("kalkış", hedefler, levha)

        // Sahne açık.
        kural.mainClock.advanceTimeBy(6_000)
        kural.onNodeWithText(INDIR).assertExists()
        alttakilereDokun("sahne", hedefler, levha)
        // TalkBack alttakilere ulaşamaz.
        kural.onAllNodes(hasContentDescription("Yeni kayıt")).assertCountEquals(0)
        kural.onAllNodes(hasContentDescription("Ayarlar")).assertCountEquals(0)
        kural.onAllNodes(hasText(GUNU_KAPAT)).assertCountEquals(0)

        // Perde iniyor, sonra inik.
        kural.onNodeWithText(INDIR).performClick()
        kural.mainClock.advanceTimeBy(100)
        alttakilereDokun("iniş", hedefler, levha)
        kural.mainClock.advanceTimeBy(4_000)
        alttakilereDokun("inik", hedefler, levha)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        altindakiDegismedi("son")
    }

    @Test
    fun perdeAcikkenBaskaCihazdanBitenIsPerdeyiBastanOynatmaz() {
        c.gunuKur(aksam = true)
        ac("20:30")
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.mainClock.advanceTimeBy(6_000)
        kural.waitForIdle()
        kural.onNodeWithText(INDIR).assertExists()
        // Kapalı perdenin üstündeki gün adı yalnız kalkışta görünür.
        kural.onAllNodesWithText(PERDE_ADI).assertCountEquals(0)

        // PC'den bir iş bitti: sahneye bir oyuncu daha çıkar, perde baştan inmez.
        kural.mainClock.autoAdvance = false
        kural.runOnUiThread { c.durumDegistir("dis", KayitDurumu.TAMAM, null) }
        repeat(3) { kural.mainClock.advanceTimeByFrame() }
        kural.onAllNodesWithText(PERDE_ADI).assertCountEquals(0)
        kural.onNodeWithText(INDIR).assertExists()
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()

        // İndirilmiş perde, başka bir iş bitince yeniden kalkmaz.
        kural.onNodeWithText(INDIR).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText(INDIR).assertCountEquals(0)
        kural.runOnUiThread { c.durumDegistir("market", KayitDurumu.TAMAM, null) }
        kural.waitForIdle()
        kural.onAllNodesWithText(INDIR).assertCountEquals(0)
        kural.onAllNodesWithText(PERDE_ADI).assertCountEquals(0)
    }

    @Test
    fun kabulGunuYogunYapsaDaBugundeGeriAlinabilir() {
        // Beş açık iş: altıncısı (Spot'un kabulü) günü yoğun yapar ve kendiliğinden yanma koşulu kalkar.
        c.gunuKur()
        ac("13:00")
        spotGorunsun()
        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        assertTrue(sahne.spot.model.value is SpotModeli.Alindi)
        kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(SPOT_GERI_AL))
        kural.onNodeWithTag(SPOT_GERI_AL).performClick()
        kural.waitForIdle()
        assertNull(c.sahte.kayitlar.getValue("zil").zaman)
    }

    @Test
    fun aksamTarihsizlerdenKabulBugundeGeriAlinabilir() {
        c.gunuKur()
        ac("20:30")
        kural.runOnIdle { gezgin.sekmeSec(Hedef.Sekme.TARIHSIZ) }
        kural.waitForIdle()
        kural.onNodeWithText(SpotMetinleri.CAGIR).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SPOT_BUGUN).performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.sekme)
        // Akşam Spot kendiliğinden yanmaz, ama az önceki kabulün onayı ve geri alması Bugün'de de durur.
        kural.cubukUstuneKaydir(DIKEY_LISTE, hasTestTag(SPOT_GERI_AL))
        kural.onNodeWithTag(SPOT_GERI_AL).performClick()
        kural.waitForIdle()
        assertNull(c.sahte.kayitlar.getValue("zil").zaman)
    }

    @Test
    fun dunkuKabulErtesiGunBugundeGorunmez() {
        c.gunuKur()
        ac("13:00")
        spotGorunsun()
        kural.onNodeWithTag(SPOT_KABUL).performClick()
        kural.waitForIdle()
        assertTrue(sahne.spot.model.value is SpotModeli.Alindi)

        simdi = gununAni("13:00").plusDays(1)
        kural.mainClock.advanceTimeBy(61_000)
        kural.waitForIdle()
        assertFalse(sahne.spot.model.value is SpotModeli.Alindi)
        kural.onAllNodes(hasText("bugüne alındı", substring = true)).assertCountEquals(0)
        kural.onAllNodesWithTag(SPOT_GERI_AL).assertCountEquals(0)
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
