package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * G2: Sahne'nin "bugün"ü gün değişimini izler ([sahneBugunu]: Bugün deposunun modelindeki gün, öne gelişte ve dakika
 * sayacında saatten yeniden kurulur). Form açıkken gece yarısı geçer (ya da uygulama sabah öne gelir): gün şeridinde
 * "Bugün" yeni gündür, ona dokunan yeni günü seçer ve kayıt o güne yazılır; dün "Bugün" diye görünmez.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneBugunuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun gunHapi(ad: String) =
        kural.onNode(hasText(ad).and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)))

    @Test
    fun formdaBugunGunDegisinceYeniGundur() {
        val c = SahneBaglamaTest.BildirenCekirdek()
        var simdi = SIMDI
        val depo = BugunDeposu(
            yuz = { c }, saat = { simdi }, calistirici = Hemen, anaya = { it() },
            baglan = { g -> c.ic.ic.gozlemci = g; { c.ic.ic.gozlemci = null } },
        ).also { it.acilisOynadi = true; it.basla() }
        val form = FormDeposu({ c }, Hemen, { it() }, depo.tostKanali, saat = { simdi }, cihazDilimi = { "Europe/Istanbul" })
        val kaydedilenler = mutableListOf<FormSonucu.Kaydedildi>()
        val gunler = mutableListOf<LocalDate>()
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                val gezgin = rememberGezgin(Hedef.Sekme.BUGUN, Hedef.Duzenle.yeni(null))
                val bugun = sahneBugunu(depo)
                if (gunler.lastOrNull() != bugun) gunler += bugun
                SahneKok(bugun = bugun, gezgin = gezgin, bugunDeposu = depo, formDeposu = form, onKaydedildi = { kaydedilenler += it })
            }
        }
        kural.waitForIdle()
        assertEquals(listOf(GUN), gunler)
        // Form akşam açıldı: gün bugün (12 Mart) seçili.
        gunHapi("Bugün").assertIsSelected()

        // Gece arka planda kaldı; sabah dakika sayacı (ya da öne geliş) depoyu yeniden kurar.
        simdi = SIMDI.plusDays(1).withHour(8).withMinute(5)
        kural.runOnUiThread { depo.dakika() }
        kural.waitForIdle()
        val yarin = GUN.plusDays(1)
        assertEquals(listOf(GUN, yarin), gunler)
        // Dakika sayacı aynı gün içinde yeniden kurunca "bugün" yeniden yayılmaz.
        kural.runOnUiThread { depo.dakika() }
        kural.waitForIdle()
        assertEquals(listOf(GUN, yarin), gunler)

        // Şeritte "Bugün" artık 13 Mart; formun seçtiği 12 Mart "Bugün" değil.
        gunHapi("Bugün").performClick()
        kural.waitForIdle()
        gunHapi("Bugün").assertIsSelected()
        kural.onNode(hasSetTextAction().and(hasContentDescription("Başlık"))).performTextReplacement("Kitap al")
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        val s = kaydedilenler.single()
        assertEquals(yarin, s.tarih)
        assertEquals(yarin.toString(), (c.ic.sahte.kayitlar.getValue(s.kayitId).zaman as AjandaZamani.Gun).tarih)
    }
}
