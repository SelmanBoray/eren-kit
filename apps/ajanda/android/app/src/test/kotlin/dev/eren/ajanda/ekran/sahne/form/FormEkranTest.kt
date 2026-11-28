package dev.eren.ajanda.ekran.sahne.form

import android.app.Application
import android.os.Bundle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.cizim.varsayilanLevhaRengi
import dev.eren.ajanda.ekran.sahne.ekranlar.FormCizimiAnahtari
import dev.eren.ajanda.ekran.sahne.ekranlar.FormEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.GeciciEkGorseli
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormHaliKaydi
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * Formun etkileşimleri sahte çekirdekle: başlıktan çizim ve renk, hızlı yol (yaz + Ekle), doğrulama ve hata okunuşu
 * (TalkBack), tarihli açılış, döndürme ve süreç ölümünde içeriğin kalması, "hareketi azalt".
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class FormEkranTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val c = FormCekirdegi()
    private val depo: FormDeposu = sahteFormDeposu(c)
    private var kapandi = 0
    private var kaydedilen: FormSonucu.Kaydedildi? = null

    private fun ac(istek: FormIstegi = FormIstegi(), hareket: SahneHareket = SahneHareket.Tam, v3: Boolean = false, saatDursun: Boolean = false) {
        if (saatDursun) kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                FormEkrani(
                    istek, depo, GUN, onKapat = { kapandi++ }, onKaydedildi = { kaydedilen = it },
                    v3Acik = v3, ekGorseli = { id, a, m -> GeciciEkGorseli(id, a, m) },
                    fotografSecici = { _, _ -> {} }, simdi = { LocalTime.of(14, 20) }, cihazDilimi = "Europe/Istanbul",
                )
            }
        }
        if (!saatDursun) kural.waitForIdle()
    }

    private fun baslik() = kural.onNode(hasSetTextAction().and(hasContentDescription("Başlık")))

    /** Formun çizdiği çizim (sahnenin rengi bundan: `varsayilanLevhaRengi`). */
    private fun cizim(): String = kural.onNode(SemanticsMatcher.keyIsDefined(FormCizimiAnahtari)).fetchSemanticsNode().config[FormCizimiAnahtari]

    private fun zeminRengi(): Int = varsayilanLevhaRengi(cizim()).takim(false).zemin.toArgb()

    @Test
    fun hizliYolYazVeEkle() {
        ac()
        baslik().performTextInput("Kargoyu al")
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        val giden = c.eklenenler.single()
        assertEquals("Kargoyu al", giden.baslik)
        assertEquals(dev.eren.ajanda.cekirdek.AjandaZamani.Gun(GUN.toString(), null, "Europe/Istanbul", null), giden.zaman)
        assertEquals(1, kapandi)
        assertEquals(GUN, kaydedilen!!.tarih)
        assertTrue(kaydedilen!!.hatirlatmaVar)
    }

    @Test
    fun baslikYazilincaCizimVeRenkGelir() {
        ac(saatDursun = true)
        kural.mainClock.advanceTimeBy(1000)
        assertEquals("genel", cizim())
        assertEquals(dev.eren.ajanda.ekran.sahne.tema.LevhaRengi.KUM.takim(false).zemin.toArgb(), zeminRengi())
        baslik().performTextInput("Dişçiye git")
        // Öneri yazma 150 ms durunca: hemen değişmez (hızlı yazarken renk titremesin), sonra gelir.
        kural.mainClock.advanceTimeBy(64)
        assertEquals("genel", cizim())
        kural.mainClock.advanceTimeBy(200)
        assertEquals("dis", cizim())
        assertNotEquals(dev.eren.ajanda.ekran.sahne.tema.LevhaRengi.KUM.takim(false).zemin.toArgb(), zeminRengi())
        // Örnek hap: başlığı doldurur, çizim beklemeden gelir.
        baslik().performTextReplacement("")
        kural.mainClock.advanceTimeBy(1000)
        kural.onNodeWithText("Market").performClick()
        kural.mainClock.advanceTimeBy(32)
        baslik().assert(hasText("Market"))
        assertEquals("market", cizim())
    }

    @Test
    fun bosBaslikHatasiTalkBackteOkunurVeOdakAlanaDoner() {
        ac()
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        assertTrue(c.eklenenler.isEmpty())
        val alan = baslik().fetchSemanticsNode().config
        assertEquals("Başlık boş olamaz.", alan[SemanticsProperties.Error])
        assertTrue(alan[SemanticsProperties.Focused])
        // Sorun metni canlı bölge: ekranda göründüğü an okunur.
        val metin = kural.onNode(hasText("Başlık boş olamaz.", substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)))
        assertEquals(LiveRegionMode.Polite, metin.fetchSemanticsNode().config[SemanticsProperties.LiveRegion])
        // Yazınca hata kalkar.
        baslik().performTextInput("a")
        kural.waitForIdle()
        assertTrue(SemanticsProperties.Error !in baslik().fetchSemanticsNode().config)
    }

    @Test
    fun alanEtiketleriVeRolleri() {
        ac()
        kural.onNodeWithContentDescription("Vazgeç").assertExists()
        // Zaman türü radyo grubu; gün içinde seçili.
        val gunIcinde = kural.onNode(hasText("Gün içinde").and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)), useUnmergedTree = false)
        gunIcinde.assertIsSelected()
        kural.onNodeWithText("Saatli").performClick()
        kural.waitForIdle()
        val saat = kural.onNode(hasContentDescription("Başlangıç saati").and(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)))
        assertTrue(saat.fetchSemanticsNode().config[SemanticsProperties.StateDescription].contains("14:45"))
        // Kaydırıcının TalkBack eylemi değer verir: aralık dakika cinsinden (mezura) ya da çeyrek sırası (geçici seçici).
        val n = saat.fetchSemanticsNode().config
        val aralik = n[SemanticsProperties.ProgressBarRangeInfo].range
        val deger = if (aralik.endInclusive > 100f) 570f else 38f
        kural.runOnUiThread { n[androidx.compose.ui.semantics.SemanticsActions.SetProgress].action!!.invoke(deger) }
        kural.waitForIdle()
        assertTrue(saat.fetchSemanticsNode().config[SemanticsProperties.StateDescription].contains("09:30"))
        // Özet hap'ları ne olduklarını söyler.
        kural.onNodeWithContentDescription("Hatırlatma: 1 saat önce").assertExists()
        kural.onNodeWithContentDescription("Tekrar: Tekrar yok").performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNode(hasContentDescription("Tekrar: Her hafta").and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))).assertExists()
    }

    @Test
    fun tarihliAcilisOGunSeciliGelir() {
        ac(FormIstegi(tarih = GUN.plusDays(5)))
        // 12 Mart 2026 Perşembe + 5 = 17 Mart Salı.
        kural.onNode(hasContentDescription("Salı, 17 Mart").and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))).assertIsSelected()
        baslik().performTextInput("Veli toplantısı")
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        assertEquals(GUN.plusDays(5), kaydedilen!!.tarih)
    }

    @Test
    fun dondurmeVeSurecOlumundeIcerikKalir() {
        val geriYukleme = StateRestorationTester(kural)
        geriYukleme.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                FormEkrani(FormIstegi(), depo, GUN, onKapat = {}, simdi = { LocalTime.of(14, 20) }, cihazDilimi = "Europe/Istanbul",
                    ekGorseli = { id, a, m -> GeciciEkGorseli(id, a, m) }, fotografSecici = { _, _ -> {} })
            }
        }
        kural.waitForIdle()
        baslik().performTextInput("Sinema")
        kural.onNodeWithText("Saatli").performClick()
        kural.onNodeWithText("Bitiş ekle").performScrollTo().performClick()
        kural.waitForIdle()
        val yuklemeOncesi = c.cagrilar.size
        geriYukleme.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        baslik().assert(hasText("Sinema"))
        kural.onNode(hasText("Saatli").and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))).assertIsSelected()
        kural.onNodeWithContentDescription("Bitiş saati").assertExists()
        // Geri gelen form yeniden yüklenmez (kullanıcının yazdığı ezilmez).
        assertEquals(yuklemeOncesi, c.cagrilar.size)
    }

    @Test
    fun surecOlumuIcinDurumBundleaGirer() {
        val h = FormHali.yeni(GUN, "Europe/Istanbul", emptyList(), true).baslikVer("Doğum günü").zamanTuruVer(ZamanTuru.SAATLI, GUN, LocalTime.of(19, 0))
            .bitisVer(LocalTime.of(23, 30)).v3Degistir { it.copy(bolge = "Ev") }
        val b = Bundle()
        b.putStringArrayList("form", FormHaliKaydi.duz(h))
        val p = android.os.Parcel.obtain()
        try {
            b.writeToParcel(p, 0)
            p.setDataPosition(0)
            val geri = Bundle.CREATOR.createFromParcel(p)
            assertEquals(h, FormHaliKaydi.duzden(geri.getStringArrayList("form")!!))
        } finally {
            p.recycle()
        }
    }

    @Test
    fun hareketiAzaltSallanmaYokOdakVeHataVar() {
        fun kayma(hareket: SahneHareket): Float {
            ac(hareket = hareket, saatDursun = true)
            kural.mainClock.advanceTimeBy(2000)
            val once = baslik().fetchSemanticsNode().positionInRoot
            kural.onNodeWithText("Ekle").performClick()
            kural.mainClock.advanceTimeBy(80)
            val sonra = baslik().fetchSemanticsNode().positionInRoot
            assertEquals("Başlık boş olamaz.", baslik().fetchSemanticsNode().config[SemanticsProperties.Error])
            return (sonra - once).x
        }
        assertEquals(0f, kayma(SahneHareket.Azaltilmis))
    }

    @Test
    fun tamHareketteBasBosBaslikSallanir() {
        ac(saatDursun = true)
        kural.mainClock.advanceTimeBy(2000)
        val once = baslik().fetchSemanticsNode().positionInRoot
        kural.onNodeWithText("Ekle").performClick()
        kural.mainClock.advanceTimeBy(80)
        val sonra = baslik().fetchSemanticsNode().positionInRoot
        assertNotEquals(Offset.Zero, sonra - once)
        kural.mainClock.advanceTimeBy(400)
        assertEquals(once, baslik().fetchSemanticsNode().positionInRoot)
    }

    @Test
    fun hareketiAzaltAcilisAnindaSonHalinde() {
        // Tam harekette satırlar 30 dp aşağıdan kademeyle gelir; azaltılmışta ilk karede son yerinde.
        fun ilkKaredeKayma(hareket: SahneHareket): Float {
            ac(hareket = hareket, saatDursun = true)
            kural.mainClock.advanceTimeBy(48)
            val ilk = kural.onNodeWithText("Ne yapacaksın?").fetchSemanticsNode().positionInRoot
            kural.mainClock.advanceTimeBy(3000)
            return (kural.onNodeWithText("Ne yapacaksın?").fetchSemanticsNode().positionInRoot - ilk).y
        }
        assertEquals(0f, ilkKaredeKayma(SahneHareket.Azaltilmis))
        assertNull(kaydedilen)
    }

    @Test
    fun tamHareketteSatirlarKademeyleGelir() {
        ac(saatDursun = true)
        kural.mainClock.advanceTimeBy(48)
        val ilk = kural.onNodeWithText("Ne yapacaksın?").fetchSemanticsNode().positionInRoot
        kural.mainClock.advanceTimeBy(3000)
        assertTrue((kural.onNodeWithText("Ne yapacaksın?").fetchSemanticsNode().positionInRoot - ilk).y < -1f)
    }

    @Test
    fun v3BayragiAcikkenAlanlarGorunurKaydaGitmez() {
        ac(v3 = true)
        kural.onNodeWithContentDescription("Yer: Yer").performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNodeWithText("Bu sürümde kayda yazılmıyor; form kapanınca kaybolur.").assertExists()
        kural.onNode(hasSetTextAction().and(hasContentDescription("Yer"))).performTextInput("Migros")
        baslik().performTextInput("Süt al")
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        assertEquals("Süt al", c.eklenenler.single().baslik)
        assertEquals(dev.eren.ajanda.cekirdek.V3Alanlari(), c.sahte.kayitlar.getValue(kaydedilen!!.kayitId).v3)
    }

    private fun acikPencereler(): List<android.app.Dialog> = org.robolectric.shadows.ShadowDialog.getShownDialogs().filter { it.isShowing }

    /**
     * d: "Başka gün…" sistem tarih seçicisi kompozisyona bağlı: çift dokunuş tek pencere açar; döndürmede eski pencere
     * kapanır (sızmaz) ve yeni ekranda yeniden açılır; seçilen gün forma gelir.
     */
    @Test
    fun baskaGunPenceresiTekVeDondurmedeSizmaz() {
        val geriYukleme = StateRestorationTester(kural)
        geriYukleme.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                FormEkrani(FormIstegi(), depo, GUN, onKapat = {}, onKaydedildi = { kaydedilen = it }, simdi = { LocalTime.of(14, 20) },
                    cihazDilimi = "Europe/Istanbul", ekGorseli = { id, a, m -> GeciciEkGorseli(id, a, m) }, fotografSecici = { _, _ -> {} })
            }
        }
        kural.waitForIdle()
        baslik().performTextInput("Vize")
        // Gün şeridi "Yarın"ıyla bulunur, ama kaydırma onu ekrandan (ağaçtan) çıkarır: düğümü her adımda yeniden arayan
        // performScrollToNode o zaman şeridi kaybeder. performScrollToKey şeridi bir kez arar ve doğrudan son öğeye kayar.
        kural.onNode(hasScrollToIndexAction().and(hasAnyDescendant(hasText("Yarın")))).performScrollToKey("baska")
        val baskaGun = kural.onNodeWithText("Başka gün…").performScrollTo()
        baskaGun.performClick()
        baskaGun.performClick()
        kural.waitForIdle()
        assertEquals(1, acikPencereler().size)
        val ilk = acikPencereler().single()
        assertTrue(ilk is android.app.DatePickerDialog)

        geriYukleme.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        assertFalse("eski ekranın penceresi kapanmalı", ilk.isShowing)
        val yeni = acikPencereler().single() as android.app.DatePickerDialog
        assertTrue(yeni !== ilk)

        // 20 Mayıs seçilir (ay 0'dan).
        yeni.updateDate(2026, 4, 20)
        yeni.onClick(yeni, android.content.DialogInterface.BUTTON_POSITIVE)
        yeni.dismiss()
        // Kapanış dinleyicisi ana iş parçacığının kuyruğundan gelir.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        kural.waitForIdle()
        assertTrue(acikPencereler().isEmpty())
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        assertEquals(dev.eren.ajanda.cekirdek.AjandaZamani.Gun("2026-05-20", null, "Europe/Istanbul", null), c.eklenenler.single().zaman)
        // Kapanmış pencere döndürmeden sonra yeniden açılmaz.
        geriYukleme.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        assertTrue(acikPencereler().isEmpty())
    }

    @Test
    fun bayrakKapaliykenV3AlanlariGizli() {
        ac(v3 = false)
        for (ad in listOf("Çizim", "Fotoğraflar", "Bağlantılar", "Yer")) {
            assertTrue(kural.onAllNodes(hasContentDescription("$ad:", substring = true)).fetchSemanticsNodes().isEmpty())
        }
    }
}
