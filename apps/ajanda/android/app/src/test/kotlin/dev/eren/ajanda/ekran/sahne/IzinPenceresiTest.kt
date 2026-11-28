package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import dev.eren.ajanda.alarm.HatirlatmaSorunu
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.ekran.sahne.ekranlar.IzinPenceresi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** İzin anının ayar penceresi: planın metinleri (başlık başlık olarak okunur), "Vazgeç" ve ayar düğmesi. */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class IzinPenceresiTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val karar = IzinKarari.AyaraYonlendir(HatirlatmaSorunu.BILDIRIM_IZNI_YOK, "Bildirim izni kapalı", "Açılacak ayarda izin verin.", "Ayarı aç")

    private fun pencerede(metin: String) = kural.onNode(hasText(metin).and(hasAnyAncestor(isDialog())))

    @Test
    fun metinlerDugmelerVeGeriCagrilar() {
        val olanlar = mutableListOf<String>()
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                IzinPenceresi(karar, onAyar = { olanlar += "ayar" }, onVazgec = { olanlar += "vazgec" })
            }
        }
        kural.onNode(hasText("Bildirim izni kapalı").and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))).assertIsDisplayed()
        pencerede("Açılacak ayarda izin verin.").assertIsDisplayed()
        pencerede("Ayarı aç").performClick()
        pencerede("Vazgeç").performClick()
        kural.waitForIdle()
        assertEquals(listOf("ayar", "vazgec"), olanlar)
    }
}
