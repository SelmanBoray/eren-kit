package dev.eren.ajanda.ekran.sahne.mezura

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.EYLEM_5_GERI
import dev.eren.ajanda.ekran.sahne.bilesen.EYLEM_5_ILERI
import dev.eren.ajanda.ekran.sahne.bilesen.EYLEM_SAAT_GERI
import dev.eren.ajanda.ekran.sahne.bilesen.EYLEM_SAAT_ILERI
import dev.eren.ajanda.ekran.sahne.bilesen.HATA_METNI
import dev.eren.ajanda.ekran.sahne.bilesen.MEZURA_ALAN
import dev.eren.ajanda.ekran.sahne.bilesen.MEZURA_OKUMA
import dev.eren.ajanda.ekran.sahne.bilesen.MEZURA_SERIT
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraHesap
import dev.eren.ajanda.ekran.sahne.bilesen.MezuraSaatSecici
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * Mezura saat seçicinin davranışı: "saat yok" başlangıcı, dokunma, sürükleme ve fırlatmanın adıma oturması,
 * sınırlar, TalkBack eylemleri, klavye, sayıyla yazma, dışarıdan değişim, titreşim ve "hareketi azalt".
 * Ekran 360 dp, xhdpi (yoğunluk 2): bir adım (5 dk) = 12 dp = 24 px.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class MezuraEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private class Durum(ilk: LocalTime?) {
        var deger by mutableStateOf(ilk)
        val gelen = mutableListOf<LocalTime>()
        var titresim = 0

        /** `kullaniciDokundu` kaç kez geldi (değer değişmese de gelen "kullanıcı dokundu" haberi). */
        var dokunus = 0
    }

    private fun kur(ilk: LocalTime?, hareket: SahneHareket = SahneHareket.Tam, bos: LocalTime = t("09:00")): Durum {
        val d = Durum(ilk)
        val sayac = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { d.titresim++ }
        }
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalHapticFeedback provides sayac) {
                    MezuraSaatSecici(
                        deger = d.deger,
                        degisti = { d.gelen += it; d.deger = it },
                        bosKonum = bos,
                        kullaniciDokundu = { d.dokunus++ },
                    )
                }
            }
        }
        kural.waitForIdle()
        return d
    }

    private fun t(s: String) = LocalTime.parse(s)
    private val serit: SemanticsNodeInteraction get() = kural.onNodeWithTag(MEZURA_SERIT)
    private fun durumMetni(): String = serit.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
    private fun ilerleme() = serit.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]

    /** Şeridi [adim] adım kadar sürükler (pozitif: sola, saat ileri) ve durup bırakır (hız sıfır). */
    private fun surukle(adim: Int) {
        serit.performTouchInput {
            val px = 12.dp.toPx() * adim + viewConfiguration.touchSlop * Integer.signum(adim)
            val bas = Offset(centerX, centerY)
            down(bas)
            val parca = 12
            repeat(parca) { moveBy(Offset(-px / parca, 0f), delayMillis = 16) }
            advanceEventTime(200)
            up()
        }
        kural.waitForIdle()
    }

    @Test
    fun bosBaslangictaSecimYok() {
        val d = kur(null)
        assertEquals("seçilmedi", durumMetni())
        assertEquals("Saat", serit.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single())
        // Şerit boşken 09:00'da bekler; TalkBack ilerlemesi oradan sayar.
        assertEquals(540f, ilerleme().current, 0f)
        assertEquals(0f..1425f, ilerleme().range)
        assertEquals(284, ilerleme().steps)
        assertEquals("seçilmedi", kural.onNodeWithTag(MEZURA_OKUMA).fetchSemanticsNode().config[SemanticsProperties.StateDescription])
        assertTrue(d.gelen.isEmpty())
    }

    @Test
    fun bosIkenIlkDokunusSecer() {
        val d = kur(null)
        serit.performTouchInput { click(center) }
        kural.waitForIdle()
        assertEquals(listOf(t("09:00")), d.gelen)
        assertEquals("09:00", durumMetni())
    }

    @Test
    fun bosIkenSuruklemeSecer() {
        val d = kur(null)
        surukle(3)
        assertEquals(t("09:15"), d.gelen.last())
        assertEquals(t("09:15"), d.deger)
        assertEquals("09:15", durumMetni())
    }

    @Test
    fun dokunulanCentikIbreyeGelir() {
        val d = kur(t("10:00"))
        serit.performTouchInput { click(Offset(centerX + 12.dp.toPx() * 5, centerY)) }
        kural.waitForIdle()
        assertEquals(t("10:25"), d.gelen.last())
        assertEquals("10:25", durumMetni())
    }

    @Test
    fun suruklemeAdimaOturur() {
        val d = kur(t("10:00"))
        surukle(6)
        assertEquals(t("10:30"), d.gelen.last())
        assertEquals("10:30", durumMetni())
        surukle(-9)
        assertEquals(t("09:45"), d.gelen.last())
        // Ara adımlar da canlı bildirildi, hepsi 5'in katı.
        assertTrue(d.gelen.size > 2)
        assertTrue(d.gelen.all { it.minute % 5 == 0 && it.second == 0 })
    }

    @Test
    fun yarimAdimdaBirakilincaEnYakinaOturur() {
        val d = kur(t("10:00"))
        serit.performTouchInput {
            // 2.4 adım (+ dokunma eşiği) sola, durup bırak: 10:10'a oturur.
            val px = 12.dp.toPx() * 2.4f + viewConfiguration.touchSlop
            down(center)
            repeat(8) { moveBy(Offset(-px / 8, 0f), delayMillis = 16) }
            advanceEventTime(200)
            up()
        }
        kural.waitForIdle()
        assertEquals(t("10:10"), d.gelen.last())
        assertEquals(610f, ilerleme().current, 0f)
    }

    @Test
    fun firlatmaIleriGiderVeAdimaOturur() {
        val d = kur(t("10:00"))
        val mesafe = serit.performTouchInputMesafe()
        // Hızlı sola fırlatma: parmağın götürdüğünden çok daha ileri gider.
        serit.performTouchInput { swipeLeft(startX = right - 20f, endX = left + 20f, durationMillis = 120) }
        kural.waitForIdle()
        val son = d.gelen.last()
        val parmakla = MezuraHesap.oturt(600f + mesafe.first / (mesafe.second / 5f))
        assertEquals(0, son.minute % 5)
        assertTrue("fırlatma ($son) parmağın bıraktığı yerden ($parmakla) ileride", MezuraHesap.dakika(son) > parmakla + 30)
        assertEquals(MezuraHesap.bicim(MezuraHesap.dakika(son)), durumMetni())
    }

    /** Hızlı kaydırmanın parmakla katettiği dakika ve bir adımın pikseli (dokunma eşiği düşülmüş). */
    private fun SemanticsNodeInteraction.performTouchInputMesafe(): Pair<Float, Float> {
        var mesafe = 0f
        var adimPx = 0f
        performTouchInput {
            mesafe = (right - 20f) - (left + 20f) - viewConfiguration.touchSlop
            adimPx = 12.dp.toPx()
        }
        return mesafe to adimPx
    }

    @Test
    fun sinirlardaDurur() {
        val d = kur(t("00:15"))
        surukle(-20)
        assertEquals(t("00:00"), d.gelen.last())
        assertEquals("00:00", durumMetni())
        d.deger = t("23:30")
        kural.waitForIdle()
        surukle(20)
        assertEquals(t("23:45"), d.gelen.last())
        assertEquals("23:45", durumMetni())
        // Uçta fırlatma da 23:45'i geçmez.
        serit.performTouchInput { swipeLeft(durationMillis = 80) }
        kural.waitForIdle()
        assertEquals("23:45", durumMetni())
        assertEquals(t("23:45"), d.deger)
    }

    @Test
    fun talkBackAyarlamasi() {
        val d = kur(t("14:00"))
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(870f) }
        kural.waitForIdle()
        assertEquals(t("14:30"), d.gelen.last())
        assertEquals("14:30", durumMetni())
        // Ara değer en yakın adıma.
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(872.4f) }
        kural.waitForIdle()
        assertEquals(t("14:30"), d.deger)
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_ILERI)
        kural.waitForIdle()
        assertEquals(t("14:35"), d.gelen.last())
        serit.performCustomAccessibilityActionWithLabel(EYLEM_SAAT_GERI)
        kural.waitForIdle()
        assertEquals(t("13:35"), d.gelen.last())
        serit.performCustomAccessibilityActionWithLabel(EYLEM_SAAT_ILERI)
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_GERI)
        kural.waitForIdle()
        // Art arda eylemler süren hareketin hedefinden sayılır.
        assertEquals(t("14:30"), d.gelen.last())
        assertEquals("14:30", durumMetni())
    }

    @Test
    fun talkBackSinirlardaVeBosta() {
        val d = kur(null)
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_ILERI)
        kural.waitForIdle()
        assertEquals(t("09:05"), d.gelen.single())
        d.deger = t("23:45")
        kural.waitForIdle()
        val once = d.gelen.size
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_ILERI)
        kural.waitForIdle()
        assertEquals("23:45'te ileri gidilmez, yeniden bildirilmez", once, d.gelen.size)
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(-50f) }
        kural.waitForIdle()
        assertEquals(t("00:00"), d.gelen.last())
    }

    /**
     * a: Eren servisinden 23:45'ten sonraki bir saat gelir (23:59; şeritte çentiği yok). İleri yön kilitlidir; "5 dk
     * ileri", "1 saat ileri", ibreye dokunma ve ileri sürükleme değeri korur (23:45'e geri almaz, bildirmez). Geri adım
     * şeride döner.
     */
    @Test
    fun ucDisindakiDegerKorunur() {
        val d = kur(t("23:59"))
        assertEquals("23:59", durumMetni())
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_ILERI)
        kural.waitForIdle()
        serit.performCustomAccessibilityActionWithLabel(EYLEM_SAAT_ILERI)
        kural.waitForIdle()
        serit.performTouchInput { click(center) }
        kural.waitForIdle()
        surukle(3)
        assertTrue(d.gelen.toString(), d.gelen.isEmpty())
        assertEquals(t("23:59"), d.deger)
        assertEquals("23:59", durumMetni())
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_GERI)
        kural.waitForIdle()
        assertEquals(listOf(t("23:45")), d.gelen)
        assertEquals("23:45", durumMetni())
    }

    @Test
    fun klavyeOklari() {
        val d = kur(t("08:00"))
        serit.performSemanticsAction(SemanticsActions.RequestFocus)
        serit.performKeyInput { pressKey(Key.DirectionRight); pressKey(Key.DirectionRight) }
        kural.waitForIdle()
        assertEquals(t("08:10"), d.gelen.last())
        serit.performKeyInput { pressKey(Key.PageDown) }
        kural.waitForIdle()
        assertEquals(t("07:10"), d.gelen.last())
        serit.performKeyInput { pressKey(Key.MoveEnd) }
        kural.waitForIdle()
        assertEquals(t("23:45"), d.gelen.last())
    }

    @Test
    fun sayiylaYazma() {
        val d = kur(t("10:00"))
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        val alan = kural.onNodeWithTag(MEZURA_ALAN)
        alan.assertIsDisplayed()
        alan.performTextReplacement("1430")
        alan.performImeAction()
        kural.waitForIdle()
        assertEquals(t("14:30"), d.gelen.last())
        assertEquals("14:30", durumMetni())
        assertTrue(kural.onAllNodesWithTagSayisi(MEZURA_ALAN) == 0)

        // İki noktasız kısa yazım ve 5'e yuvarlama.
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("932")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        assertEquals(t("09:30"), d.gelen.last())
    }

    @Test
    fun gecersizYazidaHataVeDegerKorunur() {
        val d = kur(t("10:00"))
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("2530")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        kural.onNodeWithText(HATA_METNI).assertIsDisplayed()
        kural.onNodeWithTag(MEZURA_ALAN).assertIsDisplayed()
        assertTrue(d.gelen.isEmpty())
        assertEquals(t("10:00"), d.deger)
    }

    /** Yazma alanını açar, metne dokunmadan [kapat] ile kapatır. */
    private fun dokunmadanYaz(kapat: () -> Unit) {
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).assertIsDisplayed()
        kapat()
        kural.waitForIdle()
        assertTrue(kural.onAllNodesWithTagSayisi(MEZURA_ALAN) == 0)
    }

    private fun alanOkuması(): String =
        kural.onNodeWithTag(MEZURA_OKUMA).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    /** Uç dışındaki 23:59 yazma alanında değiştirilmeden "Bitti" ile kapanınca 23:45'e inmez, bildirilmez. */
    @Test
    fun ucDisiDegerDegistirilmedenBittiIleKorunur() {
        val d = kur(t("23:59"))
        dokunmadanYaz { kural.onNodeWithTag(MEZURA_ALAN).performImeAction() }
        assertTrue(d.gelen.toString(), d.gelen.isEmpty())
        assertEquals(t("23:59"), d.deger)
        assertEquals("23:59", alanOkuması())
        assertEquals("23:59", durumMetni())
    }

    /** Aynısı odak başka yere gidince (alan kendiliğinden onaylanır). */
    @Test
    fun ucDisiDegerDegistirilmedenOdakKaybindaKorunur() {
        val d = kur(t("23:59"))
        dokunmadanYaz { serit.performSemanticsAction(SemanticsActions.RequestFocus) }
        assertTrue(d.gelen.toString(), d.gelen.isEmpty())
        assertEquals(t("23:59"), d.deger)
        assertEquals("23:59", alanOkuması())
        assertEquals("23:59", durumMetni())
    }

    /** Adım dışındaki her değer (10:03) için de: TalkBack'in "Yazarak gir"i ve "Bitti". */
    @Test
    fun adimDisiDegerYazarakGirdeDegistirilmedenKorunur() {
        val d = kur(t("10:03"))
        kural.onNodeWithTag(MEZURA_OKUMA).performSemanticsAction(SemanticsActions.OnClick)
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        assertTrue(d.gelen.toString(), d.gelen.isEmpty())
        assertEquals("10:03", alanOkuması())
        // Gerçekten yeni bir saat yazılırsa bugünkü davranış: yuvarlanır ve bildirilir.
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("2359")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        assertEquals(listOf(t("23:45")), d.gelen)
    }

    @Test
    fun bostaYazarakSecilir() {
        val d = kur(null)
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("7")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        assertEquals(listOf(t("07:00")), d.gelen)
        assertEquals("07:00", durumMetni())
    }

    @Test
    fun disaridanDegisimBildirilmez() {
        val d = kur(t("10:00"))
        d.deger = t("15:00")
        kural.waitForIdle()
        assertEquals("15:00", durumMetni())
        assertTrue(d.gelen.isEmpty())
        // 5'in katı olmayan değer olduğu gibi okunur (ör. asistanın yazdığı 10:03).
        d.deger = t("10:03")
        kural.waitForIdle()
        assertEquals("10:03", durumMetni())
        assertTrue(d.gelen.isEmpty())
        // Boşaltılınca "saat yok".
        d.deger = null
        kural.waitForIdle()
        assertEquals("seçilmedi", durumMetni())
    }

    /**
     * "Kullanıcı dokundu" haberi değerden ayrıdır: saat aynı kalan hareketlerde de gelir (form, önerdiği saatin görülüp
     * bırakıldığını buradan anlar), değer bildirimi ise gelmez.
     */
    @Test
    fun degerDegismedenDokunmakHaberVerir() {
        val d = kur(t("09:00"))
        assertEquals("ilk çizim haber vermez", 0, d.dokunus)
        // İbrenin altındaki çentiğe dokunma.
        serit.performTouchInput { click(center) }
        kural.waitForIdle()
        assertEquals(1, d.dokunus)
        // Yazma alanını açıp değiştirmeden "Bitti".
        dokunmadanYaz { kural.onNodeWithTag(MEZURA_ALAN).performImeAction() }
        assertEquals(2, d.dokunus)
        // Aynı saati yeniden yazıp "Bitti" ("9" → 09:00).
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("9")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        assertEquals(3, d.dokunus)
        // Alanı açıp başka yere geçmek (kendiliğinden onay).
        dokunmadanYaz { serit.performSemanticsAction(SemanticsActions.RequestFocus) }
        assertEquals(4, d.dokunus)
        assertTrue("değer değişmedi, bildirilmedi: ${d.gelen}", d.gelen.isEmpty())
        assertEquals("09:00", durumMetni())
    }

    /** Değer değişen her kullanıcı hareketi de haber verir: hareket başına bir kez (sürüklemenin ara adımlarında değil). */
    @Test
    fun kullaniciHareketiBirKezHaberVerir() {
        val d = kur(t("10:00"))
        surukle(6)
        assertEquals(t("10:30"), d.gelen.last())
        assertEquals(1, d.dokunus)
        serit.performTouchInput { click(Offset(centerX + 12.dp.toPx() * 5, centerY)) }
        kural.waitForIdle()
        assertEquals(2, d.dokunus)
        serit.performCustomAccessibilityActionWithLabel(EYLEM_5_ILERI)
        kural.waitForIdle()
        assertEquals(3, d.dokunus)
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(870f) }
        kural.waitForIdle()
        assertEquals(4, d.dokunus)
        serit.performSemanticsAction(SemanticsActions.RequestFocus)
        serit.performKeyInput { pressKey(Key.DirectionRight) }
        kural.waitForIdle()
        assertEquals(5, d.dokunus)
        assertEquals(t("14:35"), d.gelen.last())
    }

    /** Kullanıcının yapmadığı hiçbir şey haber vermez: dışarıdan değer, boşaltma, yazma alanından vazgeçme, geçersiz yazı. */
    @Test
    fun kullaniciDokunmadanHaberGelmez() {
        val d = kur(t("10:00"))
        d.deger = t("15:00")
        kural.waitForIdle()
        d.deger = null
        kural.waitForIdle()
        d.deger = t("09:00")
        kural.waitForIdle()
        assertEquals("09:00", durumMetni())
        // Alan açıldı, Esc ile vazgeçildi.
        dokunmadanYaz { kural.onNodeWithTag(MEZURA_ALAN).performKeyInput { pressKey(Key.Escape) } }
        // Geçersiz yazı onaylanmaz.
        kural.onNodeWithTag(MEZURA_OKUMA).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(MEZURA_ALAN).performTextReplacement("2530")
        kural.onNodeWithTag(MEZURA_ALAN).performImeAction()
        kural.waitForIdle()
        kural.onNodeWithText(HATA_METNI).assertIsDisplayed()
        assertEquals(0, d.dokunus)
        assertTrue(d.gelen.isEmpty())
    }

    @Test
    fun adimGecisindeTitrer() {
        val d = kur(t("10:00"))
        surukle(6)
        assertTrue("titreşim: ${d.titresim}", d.titresim >= 1)
        // Dışarıdan değişimde titreşmez.
        val once = d.titresim
        d.deger = t("18:00")
        kural.waitForIdle()
        assertEquals(once, d.titresim)
    }

    @Test
    fun tamHareketteYaylaKayar() {
        val d = kur(t("10:00"), SahneHareket.Tam)
        kural.mainClock.autoAdvance = false
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(1200f) }
        repeat(4) { kural.mainClock.advanceTimeByFrame() }
        assertEquals(t("20:00"), d.deger) // değer hemen bildirildi
        assertNotEquals("şerit henüz yolda", "20:00", durumMetni())
        kural.mainClock.advanceTimeBy(2000)
        assertEquals("20:00", durumMetni())
    }

    @Test
    fun hareketiAzaltAnindaOturur() {
        val d = kur(t("10:00"), SahneHareket.Azaltilmis)
        kural.mainClock.autoAdvance = false
        serit.performSemanticsAction(SemanticsActions.SetProgress) { it(1200f) }
        repeat(4) { kural.mainClock.advanceTimeByFrame() }
        assertEquals("20:00", durumMetni())
        // Dışarıdan değişim de anında.
        d.deger = t("06:30")
        Snapshot.sendApplyNotifications()
        repeat(4) { kural.mainClock.advanceTimeByFrame() }
        assertEquals("06:30", durumMetni())
    }

    @Test
    fun hareketiAzaltFirlatmadaMomentumYok() {
        val d = kur(t("10:00"), SahneHareket.Azaltilmis)
        val (mesafe, adimPx) = serit.performTouchInputMesafe()
        serit.performTouchInput { swipeLeft(startX = right - 20f, endX = left + 20f, durationMillis = 120) }
        kural.waitForIdle()
        // Parmağın bıraktığı yerin en yakın adımı; fırlatma ilerletmez.
        val beklenen = MezuraHesap.oturt(600f + mesafe / (adimPx / 5f))
        assertEquals(MezuraHesap.saat(beklenen), d.gelen.last())
        assertEquals(MezuraHesap.bicim(beklenen), durumMetni())
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTagSayisi(etiket: String): Int =
        onAllNodes(androidx.compose.ui.test.hasTestTag(etiket)).fetchSemanticsNodes().size
}
