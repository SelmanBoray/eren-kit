package dev.eren.ajanda.ekran.sahne.perde

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/**
 * Perdenin cihazsız görüntüleri: dolu gün (açılış, selam ortası, oturmuş), hepsi bitti (alkış çiçekleriyle), hiçbir şeyin
 * bitmediği gün, boş gün, kalabalık gün (açık, büyük yazı, küçük ekran), koyu tema, hareketi azalt, perde inerken ve inmiş
 * (açık ve koyu), öteki haftaların fon gravürleri.
 * Saat sabit (21:40); çizimlerin sürekli canlanmaları durgun yaşam döngüsüyle dinlenme karesinde tutulur.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*perde*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class PerdeGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private class DurgunYasam : LifecycleOwner {
        private val kayit = LifecycleRegistry(this).apply { currentState = Lifecycle.State.STARTED }
        override val lifecycle: Lifecycle get() = kayit
    }

    private fun kur(
        gun: BugunModeli,
        saat: LocalTime = AKSAM,
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        /** Açılıştan bu kadar sonrası çekilir (saat elle ilerler; `null`: hiç ilerletme). */
        sonra: Long? = OTURMUS,
    ) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            val durgun = remember { DurgunYasam() }
            CompositionLocalProvider(LocalLifecycleOwner provides durgun) {
                SahneTema(koyu = koyu, hareket = hareket) { GunPerdesi(gun, saat, onKapat = {}) }
            }
        }
        sonra?.let { ilerle(it) }
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    private fun kare(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/sahne/perde_$ad.png")

    @Test
    fun doluAcilis() {
        kur(Gunler.DOLU, sonra = 200)
        kare("dolu_acilis")
        ilerle(900)
        kare("dolu_perde_kalkiyor")
    }

    /** Selam dalgasının ortası: soldaki tam eğilmiş, sağa doğru dalga yeni başlıyor. */
    @Test
    fun doluSelam() {
        kur(Gunler.DOLU, sonra = 2_560)
        kare("dolu_selam")
    }

    @Test fun dolu() { kur(Gunler.DOLU); kare("dolu") }

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() { kur(Gunler.DOLU, koyu = true); kare("dolu_koyu") }

    @Test
    fun hepsiBittiAlkis() {
        kur(Gunler.HEPSI)
        repeat(5) { i ->
            kural.onRoot().performTouchInput { click(centerLeft.copy(x = width * (0.2f + 0.15f * i), y = height * 0.3f)) }
            ilerle(140)
        }
        ilerle(OTURMUS)
        kare("hepsi_alkis")
    }

    @Test fun sakin() { kur(Gunler.SAKIN, saat = LocalTime.of(19, 20)); kare("sakin") }

    @Test fun bos() { kur(Gunler.BOS, saat = LocalTime.of(23, 50)); kare("bos") }

    @Test fun kalabalik() { kur(Gunler.KALABALIK); kare("kalabalik") }

    @Config(fontScale = 2f)
    @Test fun kalabalikBuyukYazi() { kur(Gunler.KALABALIK); kare("kalabalik_buyuk_yazi") }

    @Config(qualifiers = "w320dp-h568dp-port-xhdpi", fontScale = 1.3f)
    @Test fun kalabalikKucukEkran() { kur(Gunler.KALABALIK); kare("kalabalik_kucuk_ekran") }

    /** Hareketi azalt: ilk karede (saat ilerlemeden) her şey yerinde ve okunur. */
    @Test
    fun azalt() {
        kur(Gunler.DOLU, hareket = SahneHareket.Azaltilmis, sonra = 0)
        kare("azalt")
    }

    @Test
    fun perdeIniyorVeIndi() {
        kur(Gunler.DOLU)
        kural.onNodeWithText(INDIR).performClick()
        ilerle(330)
        kare("iniyor")
        ilerle(OTURMUS)
        kare("indi")
    }

    @Config(qualifiers = "+night")
    @Test
    fun perdeIndiKoyu() {
        kur(Gunler.DOLU, koyu = true)
        kural.onNodeWithText(INDIR).performClick()
        ilerle(OTURMUS)
        kare("indi_koyu")
    }

    /** Öteki haftaların fon gravürleri (sahte günün haftasında G4 asılı; burada G2, G3, G7). Hareket azaltılmış: tek kare. */
    @Test
    fun fonGravurleri() {
        var no by mutableIntStateOf(PerdeOzeti.GRI_GRAVURLER.first())
        val ozet = PerdeOzeti.kur(Gunler.KALABALIK, AKSAM)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            val durgun = remember { DurgunYasam() }
            CompositionLocalProvider(LocalLifecycleOwner provides durgun) {
                SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) { GunPerdesi(ozet.copy(fonNo = no), onKapat = {}) }
            }
        }
        for (g in PerdeOzeti.GRI_GRAVURLER.filter { it != ozet.fonNo }) {
            // Saat elle ilerlediği için durum değişikliğinin bildirimi de elle gönderilir (yoksa kare eski fonla çizilir).
            kural.runOnUiThread {
                no = g
                Snapshot.sendApplyNotifications()
            }
            kural.mainClock.advanceTimeByFrame()
            kare("fon_$g")
        }
    }

    /** Kulis girişi verilmişken kapanış: "Kulise geç" kadifenin üstünde okunur. */
    @Test
    fun perdeIndiKulisGirisiyle() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            val durgun = remember { DurgunYasam() }
            CompositionLocalProvider(LocalLifecycleOwner provides durgun) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) { GunPerdesi(Gunler.DOLU, AKSAM, onKapat = {}, onKulis = {}) }
            }
        }
        ilerle(OTURMUS)
        kural.onNodeWithText(INDIR).performClick()
        ilerle(OTURMUS)
        kare("indi_kulis")
    }

    @Test
    fun bosGunPerdeIndi() {
        kur(Gunler.BOS, saat = LocalTime.of(18, 10))
        kural.onNodeWithText(INDIR).performClick()
        ilerle(OTURMUS)
        kare("bos_indi")
    }

    companion object {
        /** Açılış, giriş ve selam dalgası bu sürede biter (7 oyuncuda ~4.3 s). */
        const val OTURMUS = 6_000L
    }
}
