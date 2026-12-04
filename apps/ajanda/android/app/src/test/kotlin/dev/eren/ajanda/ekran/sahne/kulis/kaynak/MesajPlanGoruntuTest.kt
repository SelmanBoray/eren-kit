package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.BildirimDurumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Mesajlardaki planlar" satırı (EZBER.md §8.7, §8.8): izin yok, kapalı (varsayılan), açık ve bekleyen yok, açık ve
 * bekleyen öneri ile dışlanan uygulama; açık bilgilendirme; dışlanan uygulamalar penceresi; plan açıkken "Kulis
 * geçmişini sil" dökümü. Açık ve koyu. Uygulama adları ve sayılar uydurmadır.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.kaynak.MesajPlanGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = MesajPlanGoruntuTest.UZUN)
class MesajPlanGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri

    /** Kaynak kapısı ve plan yarısı: çağrıları sayar, durumu testin söylediği gibi döner. */
    private class SahtePlanKapisi(
        var durum: MesajPlanDurumu?,
        var uygulamalar: List<PlanUygulamasi> = emptyList(),
        val ic: SahteKaynakKapisi = SahteKaynakKapisi(),
    ) : KaynakKapisi by ic, MesajPlanKapisi {
        val acmalar = mutableListOf<Boolean>()
        val dislamalar = mutableListOf<Pair<String, Boolean>>()

        override suspend fun planDurumu() = durum
        override suspend fun planAc(acik: Boolean) {
            acmalar += acik
            durum = durum?.copy(acik = acik)
        }
        override suspend fun planUygulamalari() = uygulamalar
        var dinleyici: (() -> Unit)? = null
        override fun planDinle(dinle: () -> Unit): () -> Unit {
            dinleyici = dinle
            return { dinleyici = null }
        }
        override suspend fun planDisla(paket: String, disla: Boolean) {
            dislamalar += paket to disla
            uygulamalar = uygulamalar.map { if (it.paket == paket) it.copy(dislandi = disla) else it }
            durum = durum?.copy(dislanan = uygulamalar.count { it.dislandi })
        }
    }

    private fun model(izin: IzinDurumu): KulisKaynaklari {
        val temel = o.hepsiAcik()
        val b = if (izin == IzinDurumu.VAR) BildirimDurumu(true, o.SIMDI.toInstant().toEpochMilli(), 142, 9) else null
        return temel.copy(ham = temel.ham + KaynakDurumu(Kaynak.BILDIRIM, izin == IzinDurumu.VAR, izin, o.once(16), null, bildirim = b))
    }

    private val uygulamalar = listOf(
        PlanUygulamasi("com.ornek.mesaj", "Örnek Mesaj", false),
        PlanUygulamasi("com.ornek.is", "Kurgu İş Sohbeti", true),
        PlanUygulamasi("com.ornek.bilinmez", null, false),
    )

    private fun kaynaklar(kapi: SahtePlanKapisi, izin: IzinDurumu = IzinDurumu.VAR, koyu: Boolean = false) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        KulisinKaynaklari(model(izin), kapi, o.BUGUN, o.DILIM)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun yol(ad: String) = "src/test/screenshots/kulis/kaynak/$ad.png"
    private fun satiriYakala(ad: String) = kural.onNodeWithTag(MESAJ_PLAN_SATIRI).captureRoboImage(yol(ad))
    private fun anahtar() = kural.onNode(hasTestTag(kaynakDenetimiEtiketi(Kaynak.BILDIRIM)).and(hasAnyAncestor(hasTestTag(MESAJ_PLAN_SATIRI))))

    private val izinYok = MesajPlanDurumu(izin = false, acik = false, bekleyen = null)
    private val kapali = MesajPlanDurumu(izin = true, acik = false, bekleyen = null)
    private val acikBos = MesajPlanDurumu(izin = true, acik = true, bekleyen = 0)
    private val acikDolu = MesajPlanDurumu(izin = true, acik = true, bekleyen = 2, dislanan = 1)

    @Test
    fun izinYokSatiri() {
        kaynaklar(SahtePlanKapisi(izinYok), izin = IzinDurumu.YOK)
        kural.onNodeWithText(MesajPlanMetni.IZIN_GEREKLI).assertExists()
        kural.onAllNodesWithTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI).assertCountEquals(0)
        satiriYakala("mesaj_plan_izin_yok")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun izinYokSatiriKoyu() {
        kaynaklar(SahtePlanKapisi(izinYok), izin = IzinDurumu.YOK, koyu = true)
        satiriYakala("mesaj_plan_izin_yok_koyu")
    }

    @Test
    fun kapaliSatir() {
        kaynaklar(SahtePlanKapisi(kapali))
        kural.onNodeWithText(MesajPlanMetni.KAPALI).assertExists()
        anahtar().assertIsOff()
        kural.onAllNodesWithTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI).assertCountEquals(0)
        satiriYakala("mesaj_plan_kapali")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun kapaliSatirKoyu() {
        kaynaklar(SahtePlanKapisi(kapali), koyu = true)
        satiriYakala("mesaj_plan_kapali_koyu")
    }

    @Test
    fun acikBekleyenYok() {
        kaynaklar(SahtePlanKapisi(acikBos))
        kural.onNodeWithText("Açık; bekleyen öneri yok. " + MesajPlanMetni.KAPANINCA).assertExists()
        anahtar().assertIsOn()
        kural.onNodeWithText(MesajPlanMetni.uygulamaBaglantisi(0)).assertExists()
        satiriYakala("mesaj_plan_acik")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun acikBekleyenYokKoyu() {
        kaynaklar(SahtePlanKapisi(acikBos), koyu = true)
        satiriYakala("mesaj_plan_acik_koyu")
    }

    @Test
    fun acikBekleyenVar() {
        kaynaklar(SahtePlanKapisi(acikDolu))
        kural.onNodeWithText("Açık; Ezber'de 2 öneri bekliyor. " + MesajPlanMetni.KAPANINCA).assertExists()
        kural.onNodeWithText("Uygulamalar · 1 okunmuyor").assertExists()
        satiriYakala("mesaj_plan_acik_bekleyen")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun acikBekleyenVarKoyu() {
        kaynaklar(SahtePlanKapisi(acikDolu), koyu = true)
        satiriYakala("mesaj_plan_acik_bekleyen_koyu")
    }

    /** EZBER.md §4.7: otomatik ekleme açık ama PC servisi `bildirim` yolunu bilmiyor; satır bunu söyler. */
    private val servisEski = acikDolu.copy(servisGuncelDegil = true, kendiliginden = false)

    @Test
    fun servisGuncelDegil() {
        kaynaklar(SahtePlanKapisi(servisEski))
        kural.onNodeWithText(
            "Açık; Ezber'de 2 öneri bekliyor. PC servisi güncel değil; planlar şimdilik onayına sunuluyor. " + MesajPlanMetni.KAPANINCA,
        ).assertExists()
        anahtar().assertIsOn()
        satiriYakala("mesaj_plan_servis_eski")
        // Kapalı kaynakta söylenmez.
        assertEquals(MesajPlanMetni.KAPALI, MesajPlanMetni.satir(servisEski.copy(acik = false)).durum)
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun servisGuncelDegilKoyu() {
        kaynaklar(SahtePlanKapisi(servisEski), koyu = true)
        satiriYakala("mesaj_plan_servis_eski_koyu")
    }

    /** Anahtar önce bilgilendirmeyi açar; "Aç" kapıya gider, satır açık olur. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun bilgilendirmeVeAcma() {
        val kapi = SahtePlanKapisi(kapali)
        kaynaklar(kapi)
        anahtar().performClick()
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.BILGI).assertExists()
        assertEquals(emptyList<Boolean>(), kapi.acmalar)
        captureScreenRoboImage(yol("mesaj_plan_bilgi"))
        kural.onNodeWithText(MesajPlanMetni.AC).performClick()
        kural.waitForIdle()
        assertEquals(listOf(true), kapi.acmalar)
        anahtar().assertIsOn()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun bilgilendirmeKoyu() {
        kaynaklar(SahtePlanKapisi(kapali), koyu = true)
        anahtar().performClick()
        kural.waitForIdle()
        captureScreenRoboImage(yol("mesaj_plan_bilgi_koyu"))
    }

    /**
     * Otomatik ekleme kapalıyken (kullanıcı kapattı ya da kip kendini durdurdu) satır ve açma bilgisi "eklerim" demez:
     * her plan önerilir (kullanıcı kararı 2026-12-04; cümle her kipte doğru olmalı).
     */
    @Test
    fun otomatikEklemeKapalikenCumleOneriSoyler() {
        val oneri = acikBos.copy(kendiliginden = false)
        assertEquals(MesajPlanMetni.ACIKLAMA_ONERI, MesajPlanMetni.satir(oneri).aciklama)
        assertEquals(MesajPlanMetni.ACIKLAMA, MesajPlanMetni.satir(acikBos).aciklama)
        assertEquals(MesajPlanMetni.ACIKLAMA_ONERI, MesajPlanMetni.satir(kapali.copy(kendiliginden = false)).aciklama)
        assertTrue("açıkken eklerim der", "eklerim" in MesajPlanMetni.ACIKLAMA && "eklerim" in MesajPlanMetni.BILGI)
        assertFalse("kapalıyken eklerim demez", "eklerim" in MesajPlanMetni.ACIKLAMA_ONERI || "eklerim" in MesajPlanMetni.BILGI_ONERI)
        kaynaklar(SahtePlanKapisi(oneri))
        kural.onNodeWithText(MesajPlanMetni.ACIKLAMA_ONERI).assertExists()
        kural.onAllNodesWithText(MesajPlanMetni.ACIKLAMA).assertCountEquals(0)
    }

    /** Kullanıcı otomatik eklemeyi kapatmışsa anahtarı açarken bilgi de öneri der (seçim anahtar kapanınca da kalır). */
    @Test
    fun bilgilendirmeOtomatikKapaliyken() {
        val kapi = SahtePlanKapisi(kapali.copy(kendiliginden = false))
        kaynaklar(kapi)
        anahtar().performClick()
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.BILGI_ONERI).assertExists()
        kural.onAllNodesWithText(MesajPlanMetni.BILGI).assertCountEquals(0)
    }

    /**
     * Otomatik eklemenin kipi başka yerde değişince (Ezber katmanında anahtar kapandı ya da üçüncü geri almada kip
     * kendini durdurdu; bölüm altta çizili kalır) satır hemen tazelenir; tersine açılınca da.
     */
    @Test
    fun kipDegisinceSatirTazelenir() {
        val kapi = SahtePlanKapisi(acikBos)
        kaynaklar(kapi)
        kural.onNodeWithText(MesajPlanMetni.ACIKLAMA).assertExists()
        kapi.durum = acikBos.copy(kendiliginden = false)
        kural.runOnIdle { kapi.dinleyici!!.invoke() }
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.ACIKLAMA_ONERI).assertExists()
        kural.onAllNodesWithText(MesajPlanMetni.ACIKLAMA).assertCountEquals(0)
        kapi.durum = acikBos
        kural.runOnIdle { kapi.dinleyici!!.invoke() }
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.ACIKLAMA).assertExists()
    }

    /** "Şimdi değil" hiçbir şey açmaz. */
    @Test
    fun simdiDegil() {
        val kapi = SahtePlanKapisi(kapali)
        kaynaklar(kapi)
        anahtar().performClick()
        kural.onNodeWithText(MesajPlanMetni.SIMDI_DEGIL).performClick()
        kural.waitForIdle()
        assertEquals(emptyList<Boolean>(), kapi.acmalar)
        anahtar().assertIsOff()
    }

    /** Açıkken kapatmak bilgilendirmesiz, hemen. */
    @Test
    fun kapatmaHemen() {
        val acikKapi = SahtePlanKapisi(acikBos)
        kaynaklar(acikKapi)
        anahtar().performClick()
        kural.waitForIdle()
        assertEquals(listOf(false), acikKapi.acmalar)
        kural.onAllNodesWithText(MesajPlanMetni.BILGI).assertCountEquals(0)
    }

    /** Dışlanan uygulamalar penceresi: anahtar uygulamayı dışlar ya da geri alır; satırın sayısı tazelenir. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun uygulamalarPenceresi() {
        val kapi = SahtePlanKapisi(acikDolu, uygulamalar)
        kaynaklar(kapi)
        kural.onNodeWithTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.UYGULAMALAR_BASLIK).assertExists()
        kural.onNodeWithText("com.ornek.bilinmez").assertExists()
        kural.onNodeWithTag(planUygulamaEtiketi("com.ornek.is")).assertIsOff()
        kural.onNodeWithTag(planUygulamaEtiketi("com.ornek.mesaj")).assertIsOn()
        captureScreenRoboImage(yol("mesaj_plan_uygulamalar"))
        kural.onNodeWithTag(planUygulamaEtiketi("com.ornek.mesaj")).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(planUygulamaEtiketi("com.ornek.is")).performClick()
        kural.waitForIdle()
        assertEquals(listOf("com.ornek.mesaj" to true, "com.ornek.is" to false), kapi.dislamalar)
        kural.onNodeWithTag(planUygulamaEtiketi("com.ornek.mesaj")).assertIsOff()
        kural.onNodeWithText(MesajPlanMetni.TAMAM).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithTag(MESAJ_PLAN_UYGULAMALARI).assertCountEquals(0)
        kural.onNodeWithText("Uygulamalar · 1 okunmuyor").assertExists()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun uygulamalarPenceresiKoyu() {
        kaynaklar(SahtePlanKapisi(acikDolu, uygulamalar), koyu = true)
        kural.onNodeWithTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI).performClick()
        kural.waitForIdle()
        captureScreenRoboImage(yol("mesaj_plan_uygulamalar_koyu"))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun uygulamaYokPenceresi() {
        kaynaklar(SahtePlanKapisi(acikBos))
        kural.onNodeWithTag(MESAJ_PLAN_UYGULAMA_BAGLANTISI).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(MesajPlanMetni.UYGULAMA_YOK).assertExists()
        captureScreenRoboImage(yol("mesaj_plan_uygulama_yok"))
    }

    /** Plan açıkken silme dökümü plan tablolarını da sayar; kapalıyken saymaz (kapatmak zaten siler). */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun silmeOnayiPlanlariDaSayar() {
        kaynaklar(SahtePlanKapisi(acikDolu))
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performScrollTo().performClick()
        kural.waitForIdle()
        val dokum = KaynakMetni.silinecekler(medya = false, bildirim = true, plan = true)
        assertTrue(KaynakMetni.SILINECEKLER_PLAN_PARCASI in dokum)
        kural.onNodeWithText(dokum).assertExists()
        captureScreenRoboImage(yol("bildirim_kaynak_sil_onayi_planli"))
    }

    @Test
    fun kapaliykenDokumPlaniSaymaz() {
        kaynaklar(SahtePlanKapisi(kapali))
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performScrollTo().performClick()
        kural.waitForIdle()
        kural.onNodeWithText(KaynakMetni.silinecekler(medya = false, bildirim = true)).assertExists()
    }

    @Test
    fun dokumMetni() {
        assertEquals(
            "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, bildirim sayıları ve konuşma adları, mesajlardan çıkan " +
                "öneriler, yanıt bekleyen planlar, Ekle ve Değil kararların, kendiliğinden eklenen planların listesi ve okunan iletilerin parmak izleri, " +
                "işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri.",
            KaynakMetni.silinecekler(medya = false, bildirim = true, plan = true),
        )
    }

    companion object {
        /** Bildirim satırının altındaki plan satırı ve bağlantısı ekrana sığsın diye uzun ekran. */
        const val UZUN = "w390dp-h1800dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h1800dp-port-night-xhdpi"
    }
}
