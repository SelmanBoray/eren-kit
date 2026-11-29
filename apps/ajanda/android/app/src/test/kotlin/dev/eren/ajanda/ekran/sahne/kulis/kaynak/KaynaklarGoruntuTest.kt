package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kulisin kaynaklarının ekran görüntüleri (KULIS.md §5.11, §6, §9, §12): bütün izinler açık (açık ve koyu), hiçbiri,
 * karışık (koyu dahil), adım sayacı olmayan telefon, kalıcı ret, öğrenme dönemi, büyük yazı (1.5 ve 1.3 koyu), 320 dp,
 * hareketi azalt (ilk kare), girişin ortası, izin dönüşü ("açıldı"), silme onayı (açık ve koyu) ve silindi bildirisi.
 * Zemin Kulis kâğıdı, yan boşluk 20 dp; bölüm bütünüyle görünsün diye pencere 390 × 1100 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynaklarGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KaynaklarGoruntuTest.UZUN)
class KaynaklarGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri

    private fun kur(model: KulisKaynaklari, kapi: SahteKaynakKapisi = SahteKaynakKapisi(), koyu: Boolean = false, hareket: SahneHareket = SahneHareket.Tam) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        KulisinKaynaklari(model, kapi, o.BUGUN, o.DILIM)
                    }
                }
            }
        }
    }

    private fun ciz(ad: String, model: KulisKaynaklari, kapi: SahteKaynakKapisi = SahteKaynakKapisi(), koyu: Boolean = false) {
        kur(model, kapi, koyu)
        kural.waitForIdle()
        yakala(ad)
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage(yol(ad))

    private fun yol(ad: String) = "src/test/screenshots/kulis/kaynak/$ad.png"

    @Test fun hepsiAcik() = ciz("kaynak_hepsi_acik", o.hepsiAcik())

    @Config(qualifiers = "+night")
    @Test fun hepsiAcikKoyu() = ciz("kaynak_hepsi_acik_koyu", o.hepsiAcik(), koyu = true)

    @Test fun hicbiri() = ciz("kaynak_hicbiri", o.hicbiri())

    @Test fun karisik() = ciz("kaynak_karisik", o.karisik())

    @Config(qualifiers = "+night")
    @Test fun karisikKoyu() = ciz("kaynak_karisik_koyu", o.karisik(), koyu = true)

    @Test fun adimSayaciYok() = ciz("kaynak_adim_yok", o.adimsiz())

    @Test fun kaliciRet() = ciz("kaynak_kalici_ret", o.karisik(), SahteKaynakKapisi(reddedildi = true))

    @Test fun ogrenmeDonemi() = ciz("kaynak_ogreniyor", o.ogreniyor())

    /** Verisi varken telefon kullanımı izni geri alınmış: satır bunu söyler, izin yeniden verilebilir, geçmiş silinebilir. */
    @Test
    fun izinGeriAlinmis() = ciz(
        "kaynak_izin_geri_alinmis",
        o.kaynaklar(KaynakHali.IZIN_YOK, KaynakHali.ACIK, KaynakHali.ACIK, ilk = mapOf(Kaynak.EKRAN to 10L, Kaynak.ADIM to 10L, Kaynak.SARJ to 10L, Kaynak.AJANDA to 30L)),
    )

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("kaynak_buyuk_yazi", o.hicbiri())

    @Config(qualifiers = "+night", fontScale = 1.3f)
    @Test fun buyukYaziKoyu() = ciz("kaynak_buyuk_yazi_koyu", o.karisik(), koyu = true)

    @Config(qualifiers = DAR)
    @Test fun dar320() = ciz("kaynak_dar_320", o.hicbiri())

    /** "Hareketi azalt": ilk karede her şey son hâlinde (§9). */
    @Test
    fun azaltIlkKare() {
        kural.mainClock.autoAdvance = false
        kur(o.karisik(), hareket = SahneHareket.Azaltilmis)
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        yakala("kaynak_azalt_ilk_kare")
        kural.mainClock.autoAdvance = true
    }

    /** Girişin ortası: kartlar kademeyle yerine oturuyor. */
    @Test
    fun girisOrtasi() {
        kural.mainClock.autoAdvance = false
        kur(o.karisik())
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeBy(150)
        yakala("kaynak_giris_ortasi")
        kural.mainClock.autoAdvance = true
    }

    /** Kullanım erişimi verilip dönüldü: satır anahtara döner, gravür mürekkeplenir, "açıldı" el notu. */
    @Test
    fun izinDonusu() {
        val kapi = SahteKaynakKapisi(okunacak = KaynakHesap.degistir(o.hicbiri(), Kaynak.EKRAN, KaynakHali.ACIK))
        kur(o.hicbiri(), kapi)
        kural.waitForIdle()
        val senaryo = kural.activityRule.scenario
        senaryo.moveToState(Lifecycle.State.STARTED)
        senaryo.moveToState(Lifecycle.State.RESUMED)
        kural.waitForIdle()
        yakala("kaynak_izin_donusu")
    }

    @OptIn(ExperimentalRoborazziApi::class)
    private fun onay(ad: String, koyu: Boolean) {
        kur(o.hepsiAcik(), koyu = koyu)
        kural.waitForIdle()
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performClick()
        kural.waitForIdle()
        captureScreenRoboImage(yol(ad))
    }

    @Test fun silmeOnayi() = onay("kaynak_sil_onayi", koyu = false)

    @Config(qualifiers = "+night")
    @Test fun silmeOnayiKoyu() = onay("kaynak_sil_onayi_koyu", koyu = true)

    @Test
    fun silindi() {
        kur(o.hepsiAcik(), SahteKaynakKapisi(okunacak = o.kaynaklar(KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK)))
        kural.waitForIdle()
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(SIL_DUGMESI_ETIKETI).performClick()
        kural.waitForIdle()
        yakala("kaynak_silindi")
    }

    companion object {
        const val UZUN = "w390dp-h1100dp-port-xhdpi"
        const val DAR = "w320dp-h1100dp-port-xhdpi"
    }
}
