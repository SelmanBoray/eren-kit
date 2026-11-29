package dev.eren.ajanda.ekran.sahne

import android.app.Application
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.kulis.KULIS_KOCANI
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.perde.GUNU_KAPAT
import dev.eren.ajanda.ekran.sahne.perde.INDIR
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kulis'in girişleri bağlanmış Sahne'de (KULIS.md §4): Bugün başındaki koçan (dar telefon: yalnız mini halka; geniş
 * telefon: "Kulis" yazılı; koyu; telefon kullanımı izni yok: boş oluk), perde inince "Kulise geç", perde üstünde açılan
 * Kulis, Bugün'de aşağı çekilen kâğıt (eşik geçildi), Takvim'de günün başlığındaki koçan.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.KulisGirisGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisGirisGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private lateinit var gezgin: Gezgin
    private val DIKEY_LISTE = hasScrollAction().and(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo))

    private fun ac(saat: String, aksam: Boolean = false, senaryo: OrnekSenaryo = OrnekSenaryo.DOLU, koyu: Boolean = false) {
        val c = BugunCekirdegi().apply { gunuKur(aksam) }
        val an = gununAni(saat)
        val sahne = BagliSahne(c) { an }.basla()
        val kulis = MotorKulisKaynagi(OrnekGozlem.motor(senaryo), toplasin = false)
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                gezgin = rememberGezgin()
                SahneKok(
                    bugun = GUN, gezgin = gezgin, bugunDeposu = sahne.depo, saat = { an }, spotDeposu = sahne.spot,
                    kulisKaynagi = kulis,
                )
            }
        }
        // Mini halkanın verisi arka planda gelir (gelince durumunu söyler), sonra süpürme biter.
        kural.waitUntil(10_000) {
            kural.onAllNodes(hasTestTag(KULIS_KOCANI).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        kural.mainClock.advanceTimeBy(1_500)
        kural.waitForIdle()
    }

    private fun kaydet(ad: String) {
        kural.waitForIdle()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/$ad.png")
    }

    @Test fun kocanDar() { ac("14:20"); kaydet("kulis_giris_kocan_dar") }

    @Config(qualifiers = "w412dp-h892dp-port-xhdpi")
    @Test fun kocanTam() { ac("14:20"); kaydet("kulis_giris_kocan_tam") }

    @Config(qualifiers = "w412dp-h892dp-port-night-xhdpi")
    @Test fun kocanTamKoyu() { ac("14:20", koyu = true); kaydet("kulis_giris_kocan_tam_koyu") }

    @Config(qualifiers = "w412dp-h892dp-port-xhdpi")
    @Test fun kocanIzinYok() { ac("14:20", senaryo = OrnekSenaryo.IZIN_YOK); kaydet("kulis_giris_kocan_izin_yok") }

    /** G1: perde indi; kapanış sözünün altında "Kulise geç". Sonra Kulis perdenin üstünde (giriş bitmiş). */
    @Test
    fun perde() {
        ac("20:30", aksam = true)
        kural.onNodeWithText(GUNU_KAPAT).performClick()
        kural.mainClock.advanceTimeBy(6_000)
        kural.onNodeWithText(INDIR).performClick()
        kural.mainClock.advanceTimeBy(4_000)
        kaydet("kulis_giris_perde")
        kural.onNodeWithText(KulisMetin.KULISE_GEC).performClick()
        kural.mainClock.autoAdvance = false
        kural.mainClock.advanceTimeBy(260)
        kaydet("kulis_giris_perde_kulis_aciliyor")
        kural.mainClock.autoAdvance = true
        kural.mainClock.advanceTimeBy(4_000)
        kaydet("kulis_giris_perde_kulis")
    }

    /** G4: Takvim'de seçili günün (bugün) başlığında koçan; mini halka o günün. */
    @Test
    fun takvim() {
        ac("14:20")
        kural.runOnUiThread { gezgin.sekmeSec(Hedef.Sekme.TAKVIM) }
        kural.waitUntil(10_000) {
            kural.onAllNodes(hasTestTag(KULIS_KOCANI).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        kural.mainClock.advanceTimeBy(1_500)
        kaydet("kulis_giris_takvim")
        // Geçmiş gün: başlıkta koçan ve "Bugün" birlikte (dar telefonda sığmalı).
        kural.onNode(hasContentDescription("Salı, 10 Mart", substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)))
            .performClick()
        kural.waitUntil(10_000) {
            kural.onAllNodes(hasTestTag(KULIS_KOCANI).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.StateDescription)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        kural.mainClock.advanceTimeBy(1_500)
        kaydet("kulis_giris_takvim_gecmis")
    }

    /** G3: liste en üstteyken parmak aşağı çekildi, eşik geçildi (parmak henüz kalkmadı). */
    @Test
    fun cekme() {
        ac("14:20")
        kural.onNode(DIKEY_LISTE).performTouchInput {
            down(center.copy(y = top + 60f))
            val adim = 24f * density
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, adim)) }
        }
        kaydet("kulis_giris_cekme")
        kural.onNode(DIKEY_LISTE).performTouchInput { cancel() }
    }
}
