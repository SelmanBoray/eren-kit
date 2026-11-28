package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.text.AnnotatedString
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_LISTESI
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.Executor

/**
 * Katmanın kapanışı (G1) ve yeni kayıt formunun kimliği (b), bağlanmış Sahne'de, tam hareketle ve saat elle sürülerek:
 * kapanış hareketi sürerken gelen ikinci kapatma (gecikmeli "Bitti" kapanışı, geri tuşu, aşağı çekme, çift dokunuş,
 * kaydetmenin sonucu) alttaki katmanı kapatmaz; çıkan ekran dokunuş almaz; kapanmakta olan yeni kayıt formunun yerine
 * artı yeni (boş) bir form açar.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KatmanKapanisTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val c = SahneBaglamaTest.BildirenCekirdek()
    private val sahte get() = c.ic.sahte
    private lateinit var depo: BugunDeposu
    private lateinit var gezgin: Gezgin
    private val kaydedilenler = mutableListOf<FormSonucu.Kaydedildi>()

    /** Formun çekirdek işleri bu kuyrukta elle sürülebilir ([formKuyrugu] doğruysa). */
    private val kuyruk = ArrayDeque<Runnable>()

    private fun calistir() {
        while (kuyruk.isNotEmpty()) kuyruk.removeFirst().run()
    }

    private fun ac(vararg yigin: Hedef, formKuyrugu: Boolean = false) {
        sahte.kayitlar["kahve"] = kayit("kahve", "Kahve molası", an(GUN.toString(), "15:30"))
        depo = BugunDeposu(
            yuz = { c }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() },
            baglan = { g -> c.ic.ic.gozlemci = g; { c.ic.ic.gozlemci = null } },
        ).also { it.acilisOynadi = true; it.basla() }
        val formIsi: Executor = if (formKuyrugu) Executor { kuyruk.addLast(it) } else Hemen
        val form = FormDeposu({ c }, formIsi, { it() }, depo.tostKanali, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" })
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin(*yigin)
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = depo, formDeposu = form, onKaydedildi = { kaydedilenler += it })
            }
        }
        // Formun yüklemesi ilk karede kuyruğa girer.
        kural.waitForIdle()
        calistir()
        kural.waitForIdle()
    }

    /** Saat durur; [blok]'tan sonra hareketler biter ve saat yeniden kendiliğinden ilerler. */
    private fun saatDururken(blok: () -> Unit) {
        kural.mainClock.autoAdvance = false
        try {
            blok()
            kural.mainClock.advanceTimeBy(2_000)
        } finally {
            kural.mainClock.autoAdvance = true
        }
        kural.waitForIdle()
    }

    private fun kare() = kural.mainClock.advanceTimeByFrame()

    private fun baslikAlani() = kural.onNode(hasSetTextAction().and(hasContentDescription("Başlık")))

    private fun baslikMetni(): String =
        baslikAlani().fetchSemanticsNode().config.getOrElse(SemanticsProperties.EditableText) { AnnotatedString("") }.text

    /** Takvim'de ayrıntı: "Bitti"den sonra 520 ms dolmadan "Kapat". Gecikmeli kapanış Takvim'i de kapatıp Bugün'e düşürmez. */
    @Test
    fun bittidenHemenSonraKapatTakvimdeKalir() {
        ac(Hedef.Sekme.TAKVIM, Hedef.Ayrinti("kahve"))
        saatDururken {
            kural.onNodeWithText("Bitti").performClick()
            kare()
            kural.onNodeWithContentDescription("Kapat").performClick()
            kare()
        }
        assertEquals(KayitDurumu.TAMAM, sahte.kayitlar.getValue("kahve").durum)
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
    }

    /** Aynısı geri tuşuyla. */
    @Test
    fun bittidenHemenSonraGeriTusuTakvimdeKalir() {
        ac(Hedef.Sekme.TAKVIM, Hedef.Ayrinti("kahve"))
        saatDururken {
            kural.onNodeWithText("Bitti").performClick()
            kare()
            kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
            kural.waitForIdle()
            kare()
        }
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
    }

    /** Aynısı aşağı çekerek. */
    @Test
    fun bittidenHemenSonraAsagiCekmeTakvimdeKalir() {
        ac(Hedef.Sekme.TAKVIM, Hedef.Ayrinti("kahve"))
        saatDururken {
            kural.onNodeWithText("Bitti").performClick()
            kare()
            kural.onNode(hasTestTag(AYRINTI_LISTESI)).performTouchInput {
                swipeDown(startY = centerY * 0.4f, endY = centerY * 1.6f, durationMillis = 150)
            }
            kare()
        }
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
    }

    /** Ayrıntı -> Düzenle: "Vazgeç"e çift dokunma yalnız formu kapatır; çıkan formun düğmesi ikinci dokunuşu almaz. */
    @Test
    fun formdaVazgeceCiftDokunmaAyrintiyiKapatmaz() {
        ac(Hedef.Sekme.BUGUN, Hedef.Ayrinti("kahve"), Hedef.Duzenle("kahve"))
        saatDururken {
            kural.onNodeWithContentDescription("Vazgeç").performClick()
            kare()
            kural.onNodeWithContentDescription("Vazgeç").performClick()
            kare()
        }
        assertEquals(Hedef.Ayrinti("kahve"), gezgin.ust)
    }

    /** Ayrıntıda "Kapat"a çift dokunma: Takvim'de kalınır. */
    @Test
    fun ayrintidaKapataCiftDokunmaTakvimdeKalir() {
        ac(Hedef.Sekme.TAKVIM, Hedef.Ayrinti("kahve"))
        saatDururken {
            kural.onNodeWithContentDescription("Kapat").performClick()
            kare()
            kural.onNodeWithContentDescription("Kapat").performClick()
            kare()
        }
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
    }

    /**
     * Kaydet'ten hemen sonra Vazgeç: form kapanır; kaydetmenin sonucu (form hâlâ çıkarken gelir) "kaydedildi"yi bildirir
     * ama bir kez daha geri gitmez, ayrıntı açık kalır.
     */
    @Test
    fun kaydettenHemenSonraVazgecAyrintidaKalir() {
        ac(Hedef.Sekme.BUGUN, Hedef.Ayrinti("kahve"), Hedef.Duzenle("kahve"), formKuyrugu = true)
        assertEquals("Kahve molası", baslikMetni())
        baslikAlani().performTextReplacement("Kahve ve kek")
        kural.waitForIdle()
        saatDururken {
            kural.onNodeWithText("Kaydet").performClick()
            kare()
            assertTrue("kaydetme kuyrukta beklemeli", kuyruk.isNotEmpty())
            kural.onNodeWithContentDescription("Vazgeç").performClick()
            kare()
            assertEquals(Hedef.Ayrinti("kahve"), gezgin.ust)
            // Sonuç, form daha ekrandan çıkmadan gelir.
            calistir()
            kare()
        }
        assertEquals(1, kaydedilenler.size)
        assertEquals("Kahve ve kek", sahte.kayitlar.getValue("kahve").baslik)
        assertEquals(Hedef.Ayrinti("kahve"), gezgin.ust)
    }

    /**
     * b: "Ekle"den hemen sonra (yeni form kapanırken) artı. Kapanmakta olan form eski içeriğiyle geri gelmez: yeni, boş
     * bir form açılır (ayrı anahtar) ve kayıt bir kez yazılır.
     */
    @Test
    fun ekledenHemenSonraArtiYeniBosFormAcar() {
        ac(Hedef.Sekme.BUGUN)
        kural.onNodeWithContentDescription("Yeni kayıt").performClick()
        kural.waitForIdle()
        val ilk = gezgin.ust as Hedef.Duzenle
        baslikAlani().performTextReplacement("Kitap al")
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        try {
            kural.onNodeWithText("Ekle").performClick()
            // Sonuç (Hemen: kaydetme dokunuşun içinde biter) forma DisposableEffect ile, bir yeniden oluşturmada gelir. Saat
            // dururken dokunuşun durum yazısı yeniden oluşturucuya kendiliğinden bildirilmez (bildirim eşitlemede gider):
            // her kareden önce eşitlenir. Kapanış birkaç karede olmalı; dairenin kapanışı (380 ms) çok daha uzun sürer.
            var kareler = 0
            while (gezgin.ust != Hedef.Sekme.BUGUN && kareler < 3) {
                kural.waitForIdle()
                kare()
                kareler++
            }
            assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
            kural.mainClock.advanceTimeBy(100)
            // Eski form hâlâ kapanıyor (ekranda, eski içeriğiyle): artıya kapanış sürerken basılıyor.
            assertEquals("Kitap al", baslikMetni())
            kural.onNodeWithContentDescription("Yeni kayıt").performClick()
            kare()
        } finally {
            kural.mainClock.autoAdvance = true
        }
        kural.waitForIdle()
        val ikinci = gezgin.ust as Hedef.Duzenle
        assertEquals(Hedef.Duzenle(null), ikinci.numarasiz)
        assertNotEquals(ilk.anahtar, ikinci.anahtar)
        assertEquals("", baslikMetni())
        assertEquals(1, sahte.kayitlar.values.count { it.baslik == "Kitap al" })
        assertEquals(1, kaydedilenler.size)
    }
}
