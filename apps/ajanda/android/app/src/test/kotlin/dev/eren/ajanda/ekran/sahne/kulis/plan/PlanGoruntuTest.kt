package dev.eren.ajanda.ekran.sahne.kulis.plan

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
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
 * Plan ve gerçeğin ekran görüntüleri (KULIS.md §5.6): kapanmış dolu gün açık ve koyu, süren gün, kenar durumları
 * (uzun başlık, iptal, ölçek dışı, ertesi güne taşan bitiş, tarihsizlere alınan), sekiz satır kapalı ve açık, saatli
 * işi olmayan gün, büyük yazı (1.3 koyu, 1.5), 320 dp, hareketi azalt (ilk kare), yazılışın ortası ve motorun örnek
 * günleri (dün; başka günden taşınan işli gün). Zemin Kulis kâğıdı, yan boşluk 20 dp; başvuru ekranı 390 dp.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.plan.PlanGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PlanGoruntuTest.BASVURU)
class PlanGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun kur(koyu: Boolean = false, hareket: SahneHareket = SahneHareket.Tam, icerik: @Composable () -> Unit) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = hareket) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) { icerik() }
                }
            }
        }
    }

    private fun ciz(ad: String, koyu: Boolean = false, hareket: SahneHareket = SahneHareket.Tam, icerik: @Composable () -> Unit) {
        kur(koyu, hareket, icerik)
        kural.waitForIdle()
        yakala(ad)
    }

    private fun yakala(ad: String) = kural.onRoot().captureRoboImage("src/test/screenshots/kulis/plan/$ad.png")

    private fun defter(d: PlanDefteri): @Composable () -> Unit = { PlanVeGercekIcerigi(d, onSatir = {}) }

    @Test fun doluAcik() = ciz("plan_dolu_acik", icerik = defter(PlanOrnekleri.dolu()))

    @Config(qualifiers = "+night")
    @Test fun doluKoyu() = ciz("plan_dolu_koyu", koyu = true, icerik = defter(PlanOrnekleri.dolu()))

    @Test fun surenGun() = ciz("plan_suruyor", icerik = defter(PlanOrnekleri.suruyor()))

    @Test fun kenarlar() = ciz("plan_kenarlar", icerik = defter(PlanOrnekleri.kenarlar()))

    @Test fun cokSatirKapali() = ciz("plan_cok_kapali", icerik = defter(PlanOrnekleri.cok()))

    @Test
    fun cokSatirAcik() {
        kur(icerik = defter(PlanOrnekleri.cok()))
        kural.waitForIdle()
        kural.onNodeWithTag(HEPSINI_GOSTER_ETIKETI).performClick()
        kural.waitForIdle()
        yakala("plan_cok_acik")
    }

    /** Bölüm ekranın altındayken satırlar yazılmaz; kaydırıp görünür olunca yazılır. */
    @Test
    fun kaydirincaYazilir() {
        kur {
            Spacer(Modifier.height(1200.dp))
            PlanVeGercekIcerigi(PlanOrnekleri.dolu(), onSatir = {})
        }
        kural.waitForIdle()
        kural.onNodeWithTag(planSatiriEtiketi("6")).performScrollTo()
        kural.waitForIdle()
        yakala("plan_kaydirinca")
    }

    @Test fun saatliIsYok()= ciz("plan_saatli_yok", icerik = defter(PlanOrnekleri.saatsiz()))

    @Config(fontScale = 1.5f)
    @Test fun buyukYazi() = ciz("plan_buyuk_yazi", icerik = defter(PlanOrnekleri.dolu()))

    @Config(qualifiers = "+night", fontScale = 1.3f)
    @Test fun buyukYaziKoyu() = ciz("plan_buyuk_yazi_koyu", koyu = true, icerik = defter(PlanOrnekleri.kenarlar()))

    @Config(qualifiers = DAR)
    @Test fun dar320() = ciz("plan_dar_320", icerik = defter(PlanOrnekleri.dolu()))

    @Config(qualifiers = TELEFON_360)
    @Test fun telefon360() = ciz("plan_telefon_360", icerik = defter(PlanOrnekleri.dolu()))

    /** "Hareketi azalt": ilk karede her şey son hâlinde (§9). */
    @Test
    fun azaltIlkKare() {
        kural.mainClock.autoAdvance = false
        kur(hareket = SahneHareket.Azaltilmis, icerik = defter(PlanOrnekleri.dolu()))
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        yakala("plan_azalt_ilk_kare")
        kural.mainClock.autoAdvance = true
    }

    /** Yazılışın ortası: satırlar kademeyle oturuyor, çizgiler çekiliyor. */
    @Test
    fun yazilisOrtasi() {
        kural.mainClock.autoAdvance = false
        kur(icerik = defter(PlanOrnekleri.dolu()))
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeBy(380)
        yakala("plan_yazilis_ortasi")
        kural.mainClock.autoAdvance = true
    }

    /** Motorun örnek günü, yuva bağlamıyla (bağlama sözleşmesinin girişi). */
    @Test
    fun motorunOrnekGunu() {
        val sayfalar = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
        val gun = sayfalar.gunler[sayfalar.gunler.lastIndex - 1]
        val baglam = KulisYuvaBaglami(gun, sayfalar, false, { Long.MAX_VALUE }, null, {}, {}, {})
        ciz("plan_motor_dun") { PlanVeGercekBolumu(baglam) }
    }

    /** Motorun örnek verisinde taşınan iş: 5 Mart'ın sayfasında "Önceki günden taşındı" (4 Mart'tan iki iş). */
    @Test
    fun motorunTasinanIsi() {
        val sayfalar = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
        val gun = sayfalar.gunler.first { it.tarih == java.time.LocalDate.of(2026, 3, 5) }
        val baglam = KulisYuvaBaglami(gun, sayfalar, false, { Long.MAX_VALUE }, null, {}, {}, {})
        ciz("plan_motor_tasinan") { PlanVeGercekBolumu(baglam) }
    }

    companion object {
        const val BASVURU = "w390dp-h844dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
        const val TELEFON_360 = "w360dp-h780dp-port-xhdpi"
    }
}
