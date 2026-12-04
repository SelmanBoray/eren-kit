package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.BildirimDurumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Bildirim sayılarının kaynak satırı (EZBER.md §3.2, §8.7): izin yok, izin verildi ama kapalı (varsayılan), toplanıyor,
 * dinleyici kopuk, izin geri alınmış; açık ve koyu. Satırın sözleri kodun yaptığıyla aynı (`BildirimDinleyiciTest`).
 * Saat Perşembe 12 Mart 2026 21:30; uydurma sayılar.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kaynak.BildirimKaynakGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class BildirimKaynakGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri

    private fun yol(ad: String) = "src/test/screenshots/kulis/kaynak/$ad.png"
    private fun satiriYakala(ad: String) = kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.BILDIRIM)).captureRoboImage(yol(ad))

    /** Öteki kaynaklar açık; bildirim satırı [izin], [acik], [ilkGunOnce] ve [b] ile. */
    private fun model(izin: IzinDurumu, acik: Boolean, ilkGunOnce: Long? = null, b: BildirimDurumu? = null, sonToplamaMs: Long? = null): KulisKaynaklari {
        val temel = o.hepsiAcik()
        val d = KaynakDurumu(Kaynak.BILDIRIM, acik, izin, ilkGunOnce?.let { o.once(it) }, sonToplamaMs, bildirim = b)
        return temel.copy(ham = temel.ham + d)
    }

    private fun izinYok() = model(IzinDurumu.YOK, acik = false)
    private fun ilkKapali() = model(IzinDurumu.VAR, acik = false)
    private fun acik() = model(IzinDurumu.VAR, acik = true, ilkGunOnce = 16, b = BildirimDurumu(true, o.SIMDI.toInstant().toEpochMilli(), 142, 9))
    private fun kopuk() = model(
        IzinDurumu.VAR, acik = true, ilkGunOnce = 16,
        b = BildirimDurumu(false, o.SIMDI.withHour(18).withMinute(40).toInstant().toEpochMilli(), 37, 0),
    )
    private fun izinKapatilmis() = model(IzinDurumu.YOK, acik = true, ilkGunOnce = 16, sonToplamaMs = o.SIMDI.minusDays(1).withHour(18).withMinute(40).toInstant().toEpochMilli())

    private fun kaynaklar(model: KulisKaynaklari, kapi: KaynakKapisi = SahteKaynakKapisi(), koyu: Boolean = false) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        KulisinKaynaklari(model, kapi, o.BUGUN, o.DILIM)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    @Config(qualifiers = UZUN)
    @Test
    fun izinYokSatiri() {
        kaynaklar(izinYok())
        kural.onNodeWithText(KaynakMetni.BILDIRIM_IZIN_GEREKLI).assertExists()
        kural.onNodeWithText(KaynakMetni.BILDIRIM_ADIM_1).assertExists()
        satiriYakala("bildirim_kaynak_izin_yok")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun izinYokSatiriKoyu() {
        kaynaklar(izinYok(), koyu = true)
        satiriYakala("bildirim_kaynak_izin_yok_koyu")
    }

    /** Varsayılan kapalı: izin verildi, anahtar kapalı, sayım başlamadı. */
    @Config(qualifiers = UZUN)
    @Test
    fun izinVarAmaKapali() {
        kaynaklar(ilkKapali())
        kural.onNodeWithText(KaynakMetni.BILDIRIM_ILK_KAPALI).assertExists()
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).assertIsOff()
        satiriYakala("bildirim_kaynak_kapali")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun izinVarAmaKapaliKoyu() {
        kaynaklar(ilkKapali(), koyu = true)
        satiriYakala("bildirim_kaynak_kapali_koyu")
    }

    @Config(qualifiers = UZUN)
    @Test
    fun toplaniyor() {
        kaynaklar(acik())
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).assertIsOn()
        satiriYakala("bildirim_kaynak_acik")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun toplaniyorKoyu() {
        kaynaklar(acik(), koyu = true)
        satiriYakala("bildirim_kaynak_acik_koyu")
    }

    @Config(qualifiers = UZUN)
    @Test
    fun dinleyiciKopuk() {
        kaynaklar(kopuk())
        kural.onNodeWithText("Bildirim dinleyicisi 18:40'tan beri bağlı değil; o aradan sonrası bilinmiyor.").assertExists()
        satiriYakala("bildirim_kaynak_kopuk")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun dinleyiciKopukKoyu() {
        kaynaklar(kopuk(), koyu = true)
        satiriYakala("bildirim_kaynak_kopuk_koyu")
    }

    @Config(qualifiers = UZUN)
    @Test
    fun izinGeriAlinmis() {
        kaynaklar(izinKapatilmis())
        kural.onNodeWithText("Bildirim erişimi kapandı; dün 18:40'tan beri sayılmıyor. Toplanmış olan, sen silene dek durur.").assertExists()
        satiriYakala("bildirim_kaynak_izin_kapatilmis")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun izinGeriAlinmisKoyu() {
        kaynaklar(izinKapatilmis(), koyu = true)
        satiriYakala("bildirim_kaynak_izin_kapatilmis_koyu")
    }

    /** İzin düğmesi bu dinleyicinin ayarını açar. */
    @Config(qualifiers = UZUN)
    @Test
    fun izinDugmesiKapiya() {
        val kapi = SahteKaynakKapisi()
        kaynaklar(izinYok(), kapi)
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.BILDIRIM), kapi.ayarlar)
    }

    /** Anahtar kaynağı açar ve hemen yer değiştirir. */
    @Config(qualifiers = UZUN)
    @Test
    fun anahtarKapiya() {
        val kapi2 = SahteKaynakKapisi()
        kaynaklar(ilkKapali(), kapi2)
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.BILDIRIM to true), kapi2.anahtarlar)
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).assertIsOn()
    }

    /** Bu yapıda kaynak yoksa (eski örnekler, okuyucusuz motor) satır hiç çizilmez: eski görüntüler değişmez. */
    @Config(qualifiers = UZUN)
    @Test
    fun kaynakYokkenSatirYok() {
        kaynaklar(o.hepsiAcik())
        kural.onAllNodesWithTag(kaynakSatiriEtiketi(Kaynak.BILDIRIM)).assertCountEquals(0)
        assertTrue(KaynakHesap.satirlar(o.hepsiAcik(), false, o.BUGUN, o.DILIM).none { it.kaynak == Kaynak.BILDIRIM })
        assertEquals(KaynakHali.CIHAZDA_YOK, KaynakHesap.hali(o.hepsiAcik(), Kaynak.BILDIRIM))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Config(qualifiers = UZUN)
    @Test
    fun silmeOnayiBildirimleriDeSayar() {
        kaynaklar(acik())
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(KaynakMetni.silinecekler(medya = false, bildirim = true)).assertExists()
        captureScreenRoboImage(yol("bildirim_kaynak_sil_onayi"))
    }

    @Test
    fun satirMetinleri() {
        val s = KaynakHesap.satir(acik(), Kaynak.BILDIRIM, false, o.BUGUN, o.DILIM)
        assertEquals(KaynakMetni.BILDIRIM_ACIKLAMASI, s.aciklama)
        assertEquals("Son bir günde 142 bildirim sayıldı, 9 ayrı konuşmadan. " + KaynakMetni.BILDIRIM_ADLAR, s.teshis)
        assertTrue(s.geriAlinabilir)
        val k = KaynakHesap.satir(kopuk(), Kaynak.BILDIRIM, false, o.BUGUN, o.DILIM)
        assertEquals("Son bir günde 37 bildirim sayıldı; hiçbiri bir konuşmaya bağlanmadı. " + KaynakMetni.BILDIRIM_ADLAR, k.teshis)
        val kisitli = KaynakHesap.satir(izinYok(), Kaynak.BILDIRIM, false, o.BUGUN, o.DILIM, kisitliAyar = true)
        assertEquals(listOf(KaynakMetni.BILDIRIM_ADIM_1, KaynakMetni.MEDYA_ADIM_KISITLI), kisitli.adimlar)
        assertEquals(
            "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, bildirim sayıları ve konuşma adları, işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri.",
            KaynakMetni.silinecekler(medya = false, bildirim = true),
        )
    }

    /** Bilgisayar da eşleşmişse döküm ikisini de sayar: önce telefonun bildirim sayıları, sonra bilgisayardan gelenler. */
    @Test
    fun silmeDokumuBildirimVeBilgisayariBirlikteSayar() {
        assertEquals(
            "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, çalan medya kayıtları ve adları, bildirim sayıları ve " +
                "konuşma adları, bilgisayardan gelen kayıtlar, işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri.",
            KaynakMetni.silinecekler(medya = true, pc = true, bildirim = true),
        )
        assertEquals(KaynakMetni.SILINECEKLER, KaynakMetni.silinecekler(medya = false, pc = false, bildirim = false))
    }

    companion object {
        const val UZUN = "w390dp-h1300dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h1300dp-port-night-xhdpi"
    }
}
