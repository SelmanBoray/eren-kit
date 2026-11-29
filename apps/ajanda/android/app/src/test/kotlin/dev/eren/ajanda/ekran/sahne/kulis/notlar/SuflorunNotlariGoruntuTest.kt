package dev.eren.ajanda.ekran.sahne.kulis.notlar

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ADIM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.AKSAM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.GECE
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HAFTA_SONU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ILK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.KAPANIS
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ODAK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.SAPMA
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UYKU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UZUN
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.VERIMLI
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Suflörün notlarının görüntüleri (KULIS.md §5.8): üç not (açık, koyu), tek not, çok uzun ve çubuksuz not, büyük yazı
 * (1.5), hareketi azalt, 320 dp, düşüşün ortası, uçtuktan sonra geri al şeridi, motorun örnek verisi. Notların hepsi
 * motorun çıktısıdır ([NotOrnekleri]); motorun on türünün her biri bir görüntüde yer alır (üç not, türler 1 ve 2,
 * uzun metin). Zemin Kulis kâğıdı, yan boşluk 20 dp; başvuru ekranı 390 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.notlar.SuflorunNotlariGoruntuTest"
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = SuflorunNotlariGoruntuTest.BASVURU)
class SuflorunNotlariGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val gun = LocalDate.of(2026, 11, 26)

    private fun ciz(
        ad: String?,
        durum: IcgoruDurumu,
        koyu: Boolean = false,
        hareket: SahneHareket = SahneHareket.Tam,
        sonra: Long = 2_000,
    ) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                CompositionLocalProvider(LocalGizliNotlar provides GizliNotlar.bellekte()) {
                    Box(Modifier.fillMaxSize().kagitDokusu()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                            SuflorunNotlari(durum, gun)
                        }
                    }
                }
            }
        }
        ilerle(sonra)
        if (ad != null) yakala(ad)
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/notlar/$ad.png")

    private val uc = NotOrnekleri.durum(ILK, HAFTA_SONU, ADIM)

    @Test fun ucNot() = ciz("notlar_uc_not", uc)

    @Config(qualifiers = "+night")
    @Test fun ucNotKoyu() = ciz("notlar_uc_not_koyu", uc, koyu = true)

    @Test fun tekNot() = ciz("notlar_tek_not", NotOrnekleri.durum(HAFTA_SONU))

    /** Çok uzun, çubuksuz not ve kapanış saati (betimleme: çubuk yok). */
    @Test fun uzunMetin() = ciz("notlar_uzun_metin", NotOrnekleri.durum(UZUN, KAPANIS))

    /** Öteki iş karşılaştırmaları: uyku, telefonsuz ara, gecenin ertesi (uzun etiket). */
    @Test fun turlerIs() = ciz("notlar_turler_1", NotOrnekleri.durum(UYKU, ODAK, GECE))

    /** Üstteki çubuğun kısa olduğu karşılaştırma (akşam ekranı) ve çubuksuz iki betimleme (verimli saat, plan sapması). */
    @Test fun turlerBetimleme() = ciz("notlar_turler_2", NotOrnekleri.durum(AKSAM, VERIMLI, SAPMA))

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("notlar_buyuk_yazi", NotOrnekleri.durum(ILK, HAFTA_SONU))

    @Test fun azalt() = ciz("notlar_azalt", uc, hareket = SahneHareket.Azaltilmis, sonra = 0)

    @Config(qualifiers = DAR)
    @Test fun dar320() = ciz("notlar_dar_320", NotOrnekleri.durum(ILK, ADIM))

    /** İlk not düşmüş sallanıyor, ikincisi havada, üçüncüsü henüz yok; çubuklar uzuyor. */
    @Test fun dususOrtasi() = ciz("notlar_dusus_ortasi", uc, sonra = 200)

    @Test
    fun geriAlSeridi() {
        ciz(null, uc)
        kural.onNodeWithTag(notEtiketi(HAFTA_SONU.anahtar)).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(900)
        yakala("notlar_geri_al")
    }

    /** Şeridin süresi doldu: bölümün altında kalıcı "Bir not türü gizli. Geri getir" satırı. */
    @Test
    fun gizlenenlerSatiri() {
        ciz(null, uc)
        kural.onNodeWithTag(notEtiketi(HAFTA_SONU.anahtar)).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(900)
        ilerle(5_000)
        yakala("notlar_gizlenenler")
    }

    /** Bütün türler gizlenmiş: başlık ve geri getirme satırı (bölüm kaybolmaz). */
    @Test
    fun hepsiGizli() {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalGizliNotlar provides GizliNotlar.bellekte(setOf(ILK.anahtar, HAFTA_SONU.anahtar))) {
                    Box(Modifier.fillMaxSize().kagitDokusu()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                            SuflorunNotlari(NotOrnekleri.durum(ILK, HAFTA_SONU), gun)
                        }
                    }
                }
            }
        }
        ilerle(1_000)
        yakala("notlar_hepsi_gizli")
    }

    @Test
    fun motorunOrnegi() {
        val hal = KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false))
        val durum = (hal as KulisHali.Hazir).sayfalar.icgoruler
        // Örnek veride tek not çıkar: hafta sonu ekranı (motor ekran ve sosyal medyayı işle karşılaştırmıyor).
        assertEquals(listOf("hafta_sonu__ekran"), durum.icgoruler.map { it.anahtar })
        ciz("notlar_motor", durum)
        kural.onNodeWithTag(notEtiketi("hafta_sonu__ekran")).assertIsDisplayed()
    }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
    }
}
