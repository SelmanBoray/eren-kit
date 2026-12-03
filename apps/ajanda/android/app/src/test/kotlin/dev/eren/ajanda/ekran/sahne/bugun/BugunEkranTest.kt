package dev.eren.ajanda.ekran.sahne.bugun

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.onNodeWithTag
import dev.eren.ajanda.ekran.sahne.bilesen.BOS_GUN_KARTI
import dev.eren.ajanda.ekran.sahne.bilesen.BitisSaatleri
import dev.eren.ajanda.ekran.sahne.bilesen.LocalBitisSaatleri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.hasScrollAction
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEkrani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bugün ekranının etkileşimleri sahte çekirdekle: tamamlama (daire, sağa çekme, TalkBack eylemi), geri alma
 * tostu, taslak onayı ve vazgeç, hareket süreleri ve "hareketi azalt"ta her şeyin anında bitmesi.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class BugunEkranTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val c = BugunCekirdegi()
    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))
    private lateinit var depo: BugunDeposu
    private var acilan: String? = null

    private fun ornekGun() {
        c.ekle(
            kayit("kahve", "Kahve molası", an(GUN.toString(), "15:30")),
            kayit("dis", "Diş kontrolü", an(GUN.toString(), "17:00")),
            kayit("market", "Market", an(GUN.toString(), "18:00")),
            kayit("eczane", "Eczaneden ilaç al", gun(GUN.toString()), taslak = true),
            kayit("kitap", "Kitap iadesi", an(gunSonra(1), "11:00")),
        )
    }

    private fun ac(hareket: SahneHareket = SahneHareket.Tam, acilis: Boolean = false, saatDursun: Boolean = false) {
        depo = sahteDepo(c).also { it.acilisOynadi = !acilis; it.basla() }
        if (saatDursun) kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                BugunEkrani(depo, GUN, onKayit = { acilan = it.kayitId }, onAyarlar = {})
            }
        }
        if (!saatDursun) kural.waitForIdle()
    }

    private fun durumCagrilari() = c.cagrilar.filter { it.startsWith("durum:") || it.startsWith("onayla:") || it.startsWith("sil:") || it.startsWith("geriYukle:") }

    private fun ozelEylem(n: SemanticsNodeInteraction, ad: String) {
        val eylemler = n.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        kural.runOnUiThread { eylemler.single { it.label == ad }.action() }
    }

    private fun levha(baslangic: String) = kural.onNode(hasContentDescription(baslangic, substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).and(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)))

    @Test
    fun levhaTekAnlamliAciklamaVeOzelEylemTasir() {
        ornekGun()
        ac()
        val n = levha("Kahve molası, 15:30")
        val d = n.fetchSemanticsNode().config
        assertEquals(listOf("Kahve molası, 15:30, sıradaki iş"), d[SemanticsProperties.ContentDescription])
        assertEquals(listOf("Tamamla"), d[SemanticsActions.CustomActions].map { it.label })
        // Taslak: durum ve iki özel eylem.
        val t = levha("Eczaneden ilaç al").fetchSemanticsNode().config
        assertEquals("asistan önerisi, onay bekliyor", t[SemanticsProperties.StateDescription])
        assertEquals(listOf("Onayla", "Vazgeç"), t[SemanticsActions.CustomActions].map { it.label })
        // Daire ayrı hedef; levhaya dokunmak ayrıntıyı açar.
        kural.onNodeWithContentDescription("Tamamla: Diş kontrolü").assertIsDisplayed()
        n.performClick()
        assertEquals("kahve", acilan)
    }

    /**
     * G1: çekirdek çağrısı dokunuş anında gider; hareket (720 ms bant) yalnız görüntüdür. Hareket sürerken ekran
     * eski modeli gösterir (levha mozaikte, kilitli), hareket bitince iş Bitenler'e iner. Tost geri alır.
     */
    @Test
    fun daireyleTamamlamaCekirdegeHemenGiderEkran720msSonraDizilirTostlaGeriAlinir() {
        ornekGun()
        ac()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        assertEquals("kare saati hiç ilerlemeden çekirdeğe gidildi", listOf("durum:kahve:TAMAM"), durumCagrilari())
        assertTrue(depo.model.value.bitenler.any { it.kayitId == "kahve" })
        kural.mainClock.advanceTimeBy(500)
        // Hareket sürüyor: ekran hâlâ levhayı (sıradaki iş) gösterir.
        levha("Kahve molası, 15:30").assertIsDisplayed()
        kural.mainClock.advanceTimeBy(400)
        assertEquals(listOf("durum:kahve:TAMAM"), durumCagrilari())
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        kural.onNodeWithText("Bitti: Kahve molası").assertIsDisplayed()
        assertEquals("dis", depo.model.value.siradaki)
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertEquals(listOf("durum:kahve:TAMAM", "durum:kahve:ACIK"), durumCagrilari())
        assertEquals("kahve", depo.model.value.siradaki)
    }

    @Test
    fun talkBackOzelEylemiyleTamamlamaVeOnay() {
        ornekGun()
        ac()
        ozelEylem(levha("Market"), "Tamamla")
        kural.waitForIdle()
        assertTrue(durumCagrilari().contains("durum:market:TAMAM"))
        ozelEylem(levha("Eczaneden ilaç al"), "Onayla")
        // Test saati yalnız kare beklenirken kendiliğinden ilerler; hareketten sonraki bekleme elle geçilir.
        kural.mainClock.advanceTimeBy(1000)
        kural.waitForIdle()
        assertTrue(durumCagrilari().contains("onayla:eczane"))
        kural.onNodeWithText("Onaylandı").assertIsDisplayed()
        assertTrue(depo.model.value.taslaklar.isEmpty())
        assertTrue(depo.model.value.acikler.any { it.kayitId == "eczane" })
    }

    /** G1: onay çekirdeğe hemen gider; ekran 900 ms boyanır, sonra öneri günün işleri arasına dizilir. */
    @Test
    fun onayCekirdegeHemenGiderKarakalemdenBoyamaya900ms() {
        ornekGun()
        ac()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithText("Onayla").performClick()
        assertTrue(durumCagrilari().contains("onayla:eczane"))
        kural.mainClock.advanceTimeBy(600)
        // Boyanıyor: levha hâlâ öneri yerinde (onay eylemleri, kilitli).
        assertTrue(levha("Eczaneden ilaç al").fetchSemanticsNode().config[SemanticsActions.CustomActions].any { it.label == "Onayla" })
        kural.mainClock.advanceTimeBy(500)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        assertEquals(listOf("Tamamla"), levha("Eczaneden ilaç al").fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label })
    }

    /**
     * G1: ekran arka plana geçince Compose kare saatini durdurur; eylem hareketin bitmesini beklemez. Saat hiç
     * ilerlemeden tamamlama, onay ve vazgeç çekirdeğe gitmiş olmalı (telefon kilitlense de, süreç ölse de iş kaybolmaz).
     */
    @Test
    fun kareSaatiDururkenDeEylemlerCekirdegeGider() {
        ornekGun()
        ac()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithContentDescription("Tamamla: Diş kontrolü").performClick()
        kural.onNodeWithText("Onayla").performClick()
        assertEquals(listOf("durum:dis:TAMAM", "onayla:eczane"), durumCagrilari())
        assertEquals(KayitDurumu.TAMAM, c.sahte.kayitlar.getValue("dis").durum)
        assertFalse(c.sahte.kayitlar.getValue("eczane").taslak)
    }

    @Test
    fun kareSaatiDururkenVazgecCekirdegeGider() {
        ornekGun()
        ac()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithText("Vazgeç").performClick()
        assertEquals(listOf("sil:eczane"), durumCagrilari())
    }

    @Test
    fun vazgecSilerTostlaGeriYuklenir() {
        ornekGun()
        ac()
        kural.onNodeWithText("Vazgeç").performClick()
        kural.waitForIdle()
        assertEquals(listOf("sil:eczane"), durumCagrilari())
        kural.onNodeWithText("Öneriden vazgeçildi").assertIsDisplayed()
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertEquals(listOf("sil:eczane", "geriYukle:eczane"), durumCagrilari())
        assertEquals(listOf("eczane"), depo.model.value.taslaklar.map { it.kayitId })
    }

    /**
     * H2: art arda iki tamamlama (A'nın halkası, 300 ms içinde B'ninki). A'nın hareketi biter, B'ninki sürer; ekran
     * B yüzünden eski modelde kalır. A bitmiş görünmeli ve yeniden dokunulmamalı: ikinci dokunuş Geri al'sız bir
     * tost üretip B'nin geri alma tostunu silerdi.
     */
    @Test
    fun artArdaIkiTamamlamadaOnceBitenGeriDonmusGorunmez() {
        ornekGun()
        ac()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeBy(300)
        kural.onNodeWithContentDescription("Tamamla: Diş kontrolü").performClick()
        // A'nın 720 ms'lik hareketi bitti, B'ninki (1020 ms'de biter) sürüyor.
        kural.mainClock.advanceTimeBy(500)
        val a = kural.onNodeWithContentDescription("Tamamla: Kahve molası")
        assertEquals("A bitmiş görünür", "tamamlandı", a.fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        levha("Kahve molası").assertIsNotEnabled()
        a.performClick()
        ozelEylem(levha("Kahve molası"), "Tamamla")
        assertEquals("A'ya yeniden dokunmak çekirdeğe gitmez", listOf("durum:kahve:TAMAM", "durum:dis:TAMAM"), durumCagrilari())
        kural.mainClock.advanceTimeBy(600)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        // B'nin geri alma tostu yerinde; geri alma B'ye gider.
        kural.onNodeWithText("Bitti: Diş kontrolü").assertIsDisplayed()
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertEquals(listOf("durum:kahve:TAMAM", "durum:dis:TAMAM", "durum:dis:ACIK"), durumCagrilari())
    }

    /** H2, öneride: T1'den vazgeçip T2'yi onaylayınca T2 boyanırken T1 (düğmeleriyle) yeniden belirmez. */
    @Test
    fun vazgecilenOneriSonrakiOnayBitenedekGeriGelmez() {
        ornekGun()
        c.ekle(kayit("firin", "Fırından ekmek al", gun(GUN.toString()), taslak = true))
        ac()
        kural.mainClock.autoAdvance = false
        ozelEylem(levha("Eczaneden ilaç al"), "Vazgeç")
        kural.mainClock.advanceTimeBy(100)
        ozelEylem(levha("Fırından ekmek al"), "Onayla")
        // T1'in 260 ms'lik çıkışı bitti, T2'nin 900 ms'lik boyanması sürüyor; ekran T1'i hâlâ eski modelde çizer.
        kural.mainClock.advanceTimeBy(400)
        levha("Eczaneden ilaç al").assertIsNotEnabled()
        ozelEylem(levha("Eczaneden ilaç al"), "Vazgeç")
        ozelEylem(levha("Eczaneden ilaç al"), "Onayla")
        assertEquals("T1'in düğmeleri iş görmez", listOf("sil:eczane", "onayla:firin"), durumCagrilari())
        kural.mainClock.advanceTimeBy(800)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        assertTrue(kural.onAllNodes(hasContentDescription("Eczaneden ilaç al", substring = true)).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun yaklasanSatiriSagaCekerekTamamlanir() {
        ornekGun()
        ac()
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasContentDescription("Kitap iadesi", substring = true))
        levha("Kitap iadesi").performTouchInput { swipeRight(startX = left + 20f, endX = left + 20f + 260f, durationMillis = 250) }
        kural.mainClock.advanceTimeBy(400)
        kural.waitForIdle()
        assertEquals(listOf("durum:kitap:TAMAM"), durumCagrilari())
    }

    @Test
    fun bitenlerGizlenirVeGosterilir() {
        ornekGun()
        c.ekle(kayit("vitamin", "Vitamin", an(GUN.toString(), "09:00"), durum = dev.eren.ajanda.cekirdek.KayitDurumu.TAMAM))
        ac()
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasContentDescription("Vitamin", substring = true))
        kural.onNodeWithText("Gizle").performClick()
        kural.waitForIdle()
        assertTrue(depo.model.value.bitenleriGizle)
        assertTrue(kural.onAllNodes(hasContentDescription("Vitamin", substring = true)).fetchSemanticsNodes().isEmpty())
        kural.onNodeWithText("Göster").performClick()
        kural.waitForIdle()
        assertFalse(depo.model.value.bitenleriGizle)
    }

    // ---------------------------------------------------------------------------------------------
    // Hareketi azalt: her hareket anında biter (SAHNE.md §6)
    // ---------------------------------------------------------------------------------------------

    /** Pencerenin o anki çizimi. `captureToImage` boşta olmayı beklerdi; saat dururken doğrudan çizilir. */
    private fun goruntu(): Bitmap {
        lateinit var b: Bitmap
        kural.runOnUiThread {
            val v = kural.activity.window.decorView
            b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
        }
        return b
    }

    /** Bir kare sonraki görüntü ile [sonra] ms sonraki görüntü aynı mı (hareket sürmüyor mu). */
    private fun hemenSonHalinde(sonra: Long = 1500): Boolean {
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        val a = goruntu()
        kural.mainClock.advanceTimeBy(sonra)
        val b = goruntu()
        return a.sameAs(b)
    }

    @Test
    fun hareketiAzaltHerSeyAnindaBiter() {
        ornekGun()
        ac(SahneHareket.Azaltilmis, acilis = true, saatDursun = true)
        assertTrue("açılış (§5.1) anında son hâlinde", hemenSonHalinde())

        // Tamamlama: 720 ms bekleme yok; çekirdeğe aynı karede gidilir, kayıt hemen Bitenler'e geçer, tost belirir.
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(listOf("durum:kahve:TAMAM"), durumCagrilari())
        assertTrue("tamamlama (§5.2) anında", hemenSonHalinde(1000))
        kural.onNodeWithText("Bitti: Kahve molası").assertIsDisplayed()

        // Onay: daire yok, boyalı hâl ve yeniden diz anında.
        kural.onNodeWithText("Onayla").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertTrue(durumCagrilari().contains("onayla:eczane"))
        assertTrue("onay (§5.4) anında", hemenSonHalinde(1000))
    }

    @Test
    fun hareketiAzaltVazgecAninda() {
        ornekGun()
        ac(SahneHareket.Azaltilmis, saatDursun = true)
        kural.mainClock.advanceTimeByFrame()
        kural.onNodeWithText("Vazgeç").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(listOf("sil:eczane"), durumCagrilari())
        assertTrue("vazgeç (§5.5) anında", hemenSonHalinde(1000))
    }

    /**
     * Eskiden köpüklü vektör çizim (araba) büyük levhada süzülürdü (SAHNE.md §5.15). G2a'dan beri kartta gravür vardır
     * ve gravür durağandır (DEFTER.md §8): büyük kart da hemen son hâlindedir.
     */
    @Test
    fun canliParcalarYalnizBuyukLevhadaOynar() {
        c.ekle(
            kayit("araba", "Arabayı yıkat", an(GUN.toString(), "15:00")),
            kayit("kargo", "Kargo teslimi", an(GUN.toString(), "16:00")),
            kayit("kitap", "Kitap iadesi", an(GUN.toString(), "17:00")),
        )
        ac(SahneHareket.Tam, saatDursun = true)
        assertTrue("büyük kartta gravür durağan", hemenSonHalinde(800))
    }

    @Test
    fun kareLevhadaCizimDuragan() {
        c.ekle(
            kayit("kargo", "Kargo teslimi", an(GUN.toString(), "15:00")),
            kayit("araba", "Arabayı yıkat", an(GUN.toString(), "16:00")),
            kayit("kitap", "Kitap iadesi", an(GUN.toString(), "17:00")),
        )
        ac(SahneHareket.Tam, saatDursun = true)
        kural.mainClock.advanceTimeBy(100)
        assertTrue("kare levhada köpük oynamaz", hemenSonHalinde(800))
    }

    /** "Hareketi azalt": köpük durağan, tamamlamada patlama ve onayda boyama anında son hâlinde (§6). */
    @Test
    fun hareketiAzaltKopukluLevhadaPatlamaVeBoyamaAninda() {
        c.ekle(
            kayit("araba", "Arabayı yıkat", an(GUN.toString(), "15:00")),
            kayit("kitap", "Kitap iadesi", an(GUN.toString(), "17:00")),
            kayit("oto", "Oto yıkama randevusu", gun(GUN.toString()), taslak = true),
        )
        ac(SahneHareket.Azaltilmis, saatDursun = true)
        kural.mainClock.advanceTimeByFrame()
        assertTrue("köpük durağan", hemenSonHalinde())
        kural.onNodeWithContentDescription("Tamamla: Arabayı yıkat").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(listOf("durum:araba:TAMAM"), durumCagrilari())
        assertTrue("tamamlama ve köpük patlaması anında", hemenSonHalinde(1000))
        kural.onNodeWithText("Onayla").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertTrue(durumCagrilari().contains("onayla:oto"))
        assertTrue("karakalemden boyamaya anında", hemenSonHalinde(1000))
    }

    @Test
    fun tamHareketteAcilisZamanAlir() {
        // Karşılaştırma: aynı ölçüm tam harekette açılışın sürdüğünü görür (ölçümün kendisi doğru).
        ornekGun()
        ac(SahneHareket.Tam, acilis = true, saatDursun = true)
        assertFalse(hemenSonHalinde())
    }

    // ---------------------------------------------------------------------------------------------
    // Gözden geçirme düzeltmeleri
    // ---------------------------------------------------------------------------------------------

    /** Listeyi [i]. öğeye anında kaydırır (hareketsiz; saat dururken de). */
    private fun listeyiKaydir(i: Int) {
        val n = kural.onNode(DIKEY_LISTE).fetchSemanticsNode()
        kural.runOnUiThread { n.config[SemanticsActions.ScrollToIndex].action!!.invoke(i) }
    }

    private fun listeBoyu() = kural.onNode(DIKEY_LISTE).fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount

    /** §5.1: açılış ekran başına bir kez; mozaik ve baş kaydırınca ekrandan çıkıp dönünce yeniden oynamaz. */
    @Test
    fun acilisKaydirincaYenidenOynamaz() {
        c.ekle(
            kayit("kargo", "Kargo teslimi", an(GUN.toString(), "15:00")),
            kayit("kitap", "Kitap iadesi", an(GUN.toString(), "17:00")),
        )
        for (i in 1..20) c.ekle(kayit("y$i", "Fırın $i", an(gunSonra(1), String.format(java.util.Locale.ROOT, "%02d:00", 8 + i / 2))))
        ac(SahneHareket.Tam, acilis = true)
        listeyiKaydir(listeBoyu() - 1)
        kural.waitForIdle()
        assertTrue("mozaik ekrandan çıktı", kural.onAllNodes(hasContentDescription("Kargo teslimi", substring = true)).fetchSemanticsNodes().isEmpty())
        kural.mainClock.autoAdvance = false
        listeyiKaydir(0)
        assertTrue("açılış yeniden oynamaz", hemenSonHalinde())
        levha("Kargo teslimi").assertIsDisplayed()
    }

    /** §5.13: "Geri al" bir kez çalışır; sönen tosta ikinci dokunuş ikinci kez geri almaz. */
    @Test
    fun geriAlIkiKezCalismaz() {
        ornekGun()
        ac()
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeBy(1000)
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        val g = kural.onNodeWithText("Geri al")
        // İkinci dokunuş aynı karede (tost sönerken hâlâ çizili).
        g.performClick()
        g.performClick()
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        assertEquals(listOf("durum:kahve:TAMAM", "durum:kahve:ACIK"), durumCagrilari())
    }

    /** Tost, süresi dolana kadar ekrandan ayrılıp dönmekten (ayrıntı, döndürme) sağ çıkar; geri alma kaybolmaz. */
    @Test
    fun tostEkrandanAyrilipDonunceKalir() {
        ornekGun()
        depo = sahteDepo(c).also { it.acilisOynadi = true; it.basla() }
        var goster by mutableStateOf(true)
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                if (goster) BugunEkrani(depo, GUN, onKayit = {}, onAyarlar = {})
            }
        }
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeBy(1000)
        kural.waitForIdle()
        kural.onNodeWithText("Bitti: Kahve molası").assertIsDisplayed()
        kural.runOnUiThread { goster = false }
        kural.waitForIdle()
        kural.runOnUiThread { goster = true }
        kural.waitForIdle()
        kural.onNodeWithText("Bitti: Kahve molası").assertIsDisplayed()
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertEquals(listOf("durum:kahve:TAMAM", "durum:kahve:ACIK"), durumCagrilari())
        // Kullanılan ya da süresi dolan tost dönüşte yeniden çıkmaz.
        kural.mainClock.advanceTimeBy(5000)
        kural.runOnUiThread { goster = false }
        kural.waitForIdle()
        kural.runOnUiThread { goster = true }
        kural.waitForIdle()
        assertTrue(kural.onAllNodes(hasText("Geri al")).fetchSemanticsNodes().isEmpty())
    }

    /** Hareket ayarı hareket sürerken değişse de kilit korunur: ikinci dokunuş ikinci kez tamamlamaz. */
    @Test
    fun hareketAyariDegisinceKilitKorunur() {
        ornekGun()
        depo = sahteDepo(c).also { it.acilisOynadi = true; it.basla() }
        var hareket by mutableStateOf(SahneHareket.Tam)
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                BugunEkrani(depo, GUN, onKayit = {}, onAyarlar = {})
            }
        }
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeBy(100)
        kural.runOnUiThread { hareket = SahneHareket.Azaltilmis }
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        kural.onNodeWithContentDescription("Tamamla: Kahve molası").performClick()
        kural.mainClock.advanceTimeBy(1500)
        kural.mainClock.autoAdvance = true
        kural.waitForIdle()
        assertEquals(listOf("durum:kahve:TAMAM"), durumCagrilari())
    }

    /** İptal edilmiş iş Bitenler'de "iptal edildi" durumunu okutur, "tamamlandı"yı değil. */
    @Test
    fun iptalEdilenHapIptalOlarakOkunur() {
        ornekGun()
        c.ekle(kayit("toplanti", "Toplantı", an(GUN.toString(), "10:00"), durum = KayitDurumu.IPTAL))
        ac()
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasContentDescription("Toplantı", substring = true))
        val n = kural.onNode(hasContentDescription("Toplantı", substring = true).and(hasClickAction())).fetchSemanticsNode().config
        assertEquals("iptal edildi", n[SemanticsProperties.StateDescription])
    }

    /** Bugün boşken eski vektör levha değil, gravür kartı ve "Sahne bugün senin." sözü görünür. */
    @Test
    fun bugunBosken_gravurKartiVeSozGorunur() {
        ac()
        kural.onNodeWithText("Sahne bugün senin.").assertIsDisplayed()
        kural.onNodeWithTag(BOS_GUN_KARTI).assertIsDisplayed()
        assertTrue(kural.onAllNodes(hasText("Boş bir gün.")).fetchSemanticsNodes().isEmpty())
    }

    /** Saati bilinen biten işin hap'ında saat görünür; saati bilinmeyenin hap'ı saatsiz kalır. */
    @Test
    fun bitenHapindaBitisSaatiGorunur() {
        c.ekle(
            kayit("formu", "Formu imzala", an(GUN.toString(), "09:00"), durum = KayitDurumu.TAMAM),
            kayit("vitamin", "Vitamin", an(GUN.toString(), "10:00"), durum = KayitDurumu.TAMAM),
            kayit("market", "Market", an(GUN.toString(), "18:00")),
        )
        depo = sahteDepo(c).also { it.acilisOynadi = true; it.basla() }
        val formu = depo.model.value.bitenler.first { it.kayitId == "formu" }
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                CompositionLocalProvider(LocalBitisSaatleri provides BitisSaatleri(mapOf(formu.paylasimKimligi to "09:12"))) {
                    BugunEkrani(depo, GUN, onKayit = {}, onAyarlar = {})
                }
            }
        }
        kural.waitForIdle()
        kural.onNode(DIKEY_LISTE).performScrollToNode(hasContentDescription("Formu imzala", substring = true))
        kural.onNodeWithText("09:12").assertIsDisplayed()
        val saatli = kural.onNode(hasContentDescription("Formu imzala", substring = true).and(hasClickAction())).fetchSemanticsNode().config
        assertEquals("tamamlandı, saat 09:12", saatli[SemanticsProperties.StateDescription])
        val saatsiz = kural.onNode(hasContentDescription("Vitamin", substring = true).and(hasClickAction())).fetchSemanticsNode().config
        assertEquals("tamamlandı", saatsiz[SemanticsProperties.StateDescription])
    }

    /** Takvim okunamazsa boş gün sözü yerine hata görünür; yeniden denenince gün gelir. */
    @Test
    fun takvimOkunamazsaBosGunDegilHataGorunur() {
        ornekGun()
        c.sahte.takvimHatasi = IllegalStateException("okunamadı")
        ac()
        assertTrue(kural.onAllNodes(hasText("Sahne bugün senin.")).fetchSemanticsNodes().isEmpty())
        kural.onNodeWithText("Bugünün işleri okunamadı.").assertIsDisplayed()
        c.sahte.takvimHatasi = null
        kural.onNodeWithText("Yeniden dene").performClick()
        kural.waitForIdle()
        levha("Kahve molası").assertIsDisplayed()
    }

    /** Ayrıntı yer tutucusu gerçek kaydı gösterir (başlık, zaman, levhanın rengi); "Bitti" kaydı gerçekten tamamlar. */
    @Test
    fun ayrintiGercekKaydiGosterirVeGercektenTamamlar() {
        ornekGun()
        depo = sahteDepo(c).also { it.acilisOynadi = true; it.basla() }
        val k = depo.model.value.acikler.first { it.renk != LevhaRengi.KUM }
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                SahneKok(bugun = GUN, gezgin = rememberGezgin(Hedef.Sekme.BUGUN, Hedef.Ayrinti(k.kayitId)), bugunDeposu = depo)
            }
        }
        kural.waitForIdle()
        kural.onNode(hasText(k.baslik).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))).assertIsDisplayed()
        kural.onNodeWithText("Bugün, ${k.zaman}").assertIsDisplayed()
        // Kapağın sol kenarı (plakanın yan payı) levhanın takım zemini (`kagitKart`); kâğıt dokusu (DEFTER.md §6.5)
        // tonu birkaç basamak oynatır, bu yüzden kanal başına 16 basamak pay.
        val resim = goruntu()
        val beklenen = k.renk.takim(koyu = false).zemin.toArgb()
        val piksel = resim.getPixel((resim.width * 0.04f).toInt(), (resim.height * 0.2f).toInt())
        val fark = listOf(16, 8, 0).maxOf { kay -> kotlin.math.abs(((beklenen shr kay) and 0xFF) - ((piksel shr kay) and 0xFF)) }
        org.junit.Assert.assertTrue("kapak zemini ${Integer.toHexString(piksel)}, beklenen ~${Integer.toHexString(beklenen)}", fark <= 16)
        kural.onNodeWithText("Bitti").performClick()
        kural.waitForIdle()
        assertEquals(listOf("durum:${k.kayitId}:TAMAM"), durumCagrilari())
    }
}
