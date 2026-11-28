package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bağlanmış Sahne'nin bir akışı, kare kare (tam hareket, saat elle sürülür): Bugün -> levhadan büyüyen ayrıntı ->
 * ayrıntı -> Düzenle (artıdan büyüyen daire) -> form -> Kaydet -> ayrıntı yeni başlıkla -> kapağın levhaya dönüşü ->
 * Bugün. Ara kareler geçişin ortasıdır (paylaşılan kapak, daire). Sahte çekirdek, 12 Mart 2026 14:20.
 *
 * Kaydet: gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.SahneAkisGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneAkisGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun kare(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/sahne/akis_$ad.png")

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    @Test
    fun levhadanAyrintiFormVeGeri() {
        val c = SahneBaglamaTest.BildirenCekirdek()
        c.ic.ekle(
            kayit("kahve", "Kahve molası", an(GUN.toString(), "15:30"), aciklama = "Kek de al; çikolatalı olsun."),
            kayit("dis", "Diş kontrolü", an(GUN.toString(), "17:00")),
            kayit("market", "Market", an(GUN.toString(), "18:30")),
        )
        val depo = BugunDeposu(
            yuz = { c }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() },
            baglan = { g -> c.ic.ic.gozlemci = g; { c.ic.ic.gozlemci = null } },
        ).also { it.acilisOynadi = true; it.basla() }
        val form = FormDeposu({ c }, Hemen, { it() }, depo.tostKanali, geriAl = { depo.geriAl(it) }, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" })
        lateinit var gezgin: Gezgin
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = depo, formDeposu = form)
            }
        }
        kural.waitForIdle()
        kural.mainClock.autoAdvance = false
        ilerle(2_000)
        kare("1_bugun")

        kural.onNode(
            hasContentDescription("Kahve molası", substring = true)
                .and(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
                .and(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)),
        ).performClick()
        ilerle(140)
        kare("2_levhadan_buyuyor")
        ilerle(2_000)
        kare("3_ayrinti")

        kural.onNodeWithContentDescription("Düzenle").performClick()
        ilerle(150)
        kare("4_form_aciliyor")
        ilerle(2_000)
        kare("5_form")

        kural.onNode(hasSetTextAction().and(hasContentDescription("Başlık"))).performTextReplacement("Kahve ve kek")
        ilerle(400)
        kural.onNodeWithText("Kaydet").performClick()
        ilerle(2_000)
        assertEquals(Hedef.Ayrinti("kahve"), gezgin.ust)
        kare("6_ayrinti_kaydedildi")

        kural.onNodeWithContentDescription("Kapat").performClick()
        ilerle(140)
        kare("7_levhaya_donuyor")
        ilerle(2_000)
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        kare("8_bugun_yeni_baslik")
        kural.mainClock.autoAdvance = true
    }
}
