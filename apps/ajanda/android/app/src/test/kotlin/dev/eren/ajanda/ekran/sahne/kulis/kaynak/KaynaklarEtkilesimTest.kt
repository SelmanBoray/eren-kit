package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kaynaklar bölümünün davranışı sahte kapıyla (§5.11, §6, §12): anahtar, kullanım izni ayar ekranı ve dönüşte yeniden
 * okuma, adım izni (verilir, reddedilir, kalıcı ret), cihazda olmayan kaynak, izni geri alma yolu, geçmişi silme
 * (vazgeç, onay, hata), ayar ekranı açılamazsa, model yenilenince, TalkBack karşılıkları ve yuva girişi.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KaynaklarEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri

    private fun ciz(model: KulisKaynaklari, kapi: SahteKaynakKapisi) {
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                    KulisinKaynaklari(model, kapi, o.BUGUN, o.DILIM)
                }
            }
        }
        kural.waitForIdle()
    }

    private fun tikla(etiket: String) {
        kural.onNodeWithTag(etiket).performScrollTo().performClick()
        kural.waitForIdle()
    }

    /** Ayar ekranına gidip dönmek: etkinlik duraklar, sonra yeniden öne gelir. */
    private fun ayarlardanDon() {
        val senaryo = kural.activityRule.scenario
        senaryo.moveToState(Lifecycle.State.STARTED)
        senaryo.moveToState(Lifecycle.State.RESUMED)
        kural.waitForIdle()
    }

    private fun anahtar(k: Kaynak) = kural.onNodeWithTag(kaynakDenetimiEtiketi(k))

    private fun durumu(s: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, s)

    @Test
    fun anahtarKapatirOkurVeKulisiYeniler() {
        val kapi = SahteKaynakKapisi(okunacak = o.hepsiAcik())
        ciz(o.hepsiAcik(), kapi)
        anahtar(Kaynak.SARJ).assert(durumu("açık"))
        tikla(kaynakDenetimiEtiketi(Kaynak.SARJ))
        assertEquals(listOf(Kaynak.SARJ to false), kapi.anahtarlar)
        assertEquals(1, kapi.okuma)
        assertEquals(1, kapi.yenileme)
        anahtar(Kaynak.SARJ).assert(durumu("kapalı"))
        kural.onNodeWithText(KaynakMetni.KAPALI).assertIsDisplayed()
        // Yeniden açılır.
        tikla(kaynakDenetimiEtiketi(Kaynak.SARJ))
        assertEquals(Kaynak.SARJ to true, kapi.anahtarlar.last())
        anahtar(Kaynak.SARJ).assert(durumu("açık"))
    }

    @Test
    fun acilistaOkumazIlkResumeSayilmaz() {
        val kapi = SahteKaynakKapisi(okunacak = o.hepsiAcik())
        ciz(o.hicbiri(), kapi)
        assertEquals(0, kapi.okuma)
        assertEquals(0, kapi.yenileme)
    }

    @Test
    fun kullanimIzniAyarlardanVeDonusteOkunur() {
        val kapi = SahteKaynakKapisi(okunacak = o.hicbiri())
        ciz(o.hicbiri(), kapi)
        kural.onNodeWithText(KulisMetin.AYARLARDAN_IZIN_VER).assertIsDisplayed()
        tikla(kaynakDenetimiEtiketi(Kaynak.EKRAN))
        assertEquals(listOf(Kaynak.EKRAN), kapi.ayarlar)
        assertEquals(0, kapi.okuma)
        // Kullanıcı izni verip döndü.
        kapi.okunacak = KaynakHesap.degistir(o.hicbiri(), Kaynak.EKRAN, KaynakHali.ACIK)
        ayarlardanDon()
        assertEquals(1, kapi.okuma)
        assertEquals(1, kapi.yenileme)
        anahtar(Kaynak.EKRAN).assert(durumu("açık"))
        kural.onNodeWithText(KaynakMetni.ACILDI).assertIsDisplayed()
        kural.onAllNodesWithTag(kaynakDenetimiEtiketi(Kaynak.EKRAN)).assertCountEquals(1)
        // Değişiklik yoksa dönüşte okur ama Kulis'i yenilemez.
        ayarlardanDon()
        assertEquals(2, kapi.okuma)
        assertEquals(1, kapi.yenileme)
    }

    @Test
    fun adimIzniVerilir() {
        val kapi = SahteKaynakKapisi(okunacak = KaynakHesap.degistir(o.hicbiri(), Kaynak.ADIM, KaynakHali.ACIK), izinSonucu = true)
        ciz(o.hicbiri(), kapi)
        tikla(kaynakDenetimiEtiketi(Kaynak.ADIM))
        assertEquals(listOf(Kaynak.ADIM), kapi.izinIstekleri)
        assertEquals(1, kapi.yenileme)
        anahtar(Kaynak.ADIM).assert(durumu("açık"))
    }

    @Test
    fun adimReddedilinceAyarlaraYollar() {
        val kapi = SahteKaynakKapisi(okunacak = o.hicbiri(), izinSonucu = false)
        ciz(o.hicbiri(), kapi)
        tikla(kaynakDenetimiEtiketi(Kaynak.ADIM))
        kural.onNodeWithText(KaynakMetni.REDDEDILDI).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.AYARLARI_AC).assertIsDisplayed()
        assertEquals(0, kapi.yenileme)
        tikla(kaynakDenetimiEtiketi(Kaynak.ADIM))
        assertEquals(listOf(Kaynak.ADIM), kapi.izinIstekleri)
        assertEquals(listOf(Kaynak.ADIM), kapi.ayarlar)
    }

    @Test
    fun kaliciRetAcilistaBilinir() {
        val kapi = SahteKaynakKapisi(reddedildi = true)
        ciz(o.hicbiri(), kapi)
        kural.onNodeWithText(KaynakMetni.REDDEDILDI).assertIsDisplayed()
        tikla(kaynakDenetimiEtiketi(Kaynak.ADIM))
        assertTrue(kapi.izinIstekleri.isEmpty())
        assertEquals(listOf(Kaynak.ADIM), kapi.ayarlar)
    }

    @Test
    fun cihazdaOlmayanKaynakDenetimsiz() {
        ciz(o.adimsiz(), SahteKaynakKapisi())
        kural.onNodeWithText("Bu telefonda adım sayacı yok.").assertIsDisplayed()
        kural.onAllNodesWithTag(kaynakDenetimiEtiketi(Kaynak.ADIM)).assertCountEquals(0)
        kural.onAllNodesWithTag(kaynakGeriAlEtiketi(Kaynak.ADIM)).assertCountEquals(0)
    }

    @Test
    fun izniGeriAlmaYolu() {
        val kapi = SahteKaynakKapisi()
        ciz(o.hepsiAcik(), kapi)
        tikla(kaynakGeriAlEtiketi(Kaynak.EKRAN))
        tikla(kaynakGeriAlEtiketi(Kaynak.ADIM))
        assertEquals(listOf(Kaynak.EKRAN, Kaynak.ADIM), kapi.ayarlar)
        kural.onAllNodesWithTag(kaynakGeriAlEtiketi(Kaynak.SARJ)).assertCountEquals(0)
        kural.onAllNodesWithTag(kaynakGeriAlEtiketi(Kaynak.AJANDA)).assertCountEquals(0)
    }

    @Test
    fun silmeVazgecilince() {
        val kapi = SahteKaynakKapisi()
        ciz(o.hepsiAcik(), kapi)
        tikla(GECMISI_SIL_ETIKETI)
        kural.onNode(hasText(KaynakMetni.SIL_ONAYI_BASLIK).and(hasAnyAncestor(isDialog()))).assertIsDisplayed()
        kural.onNode(hasText(KaynakMetni.GERI_ALINMAZ).and(hasAnyAncestor(isDialog()))).assertIsDisplayed()
        kural.onNode(hasText("Ajanda kayıtların yerinde kalır.").and(hasAnyAncestor(isDialog()))).assertIsDisplayed()
        kural.onNodeWithTag(VAZGEC_DUGMESI_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onAllNodes(isDialog()).assertCountEquals(0)
        assertEquals(0, kapi.silme)
    }

    @Test
    fun silmeOnaylaninca() {
        val kapi = SahteKaynakKapisi(okunacak = o.kaynaklar(KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK))
        ciz(o.hepsiAcik(), kapi)
        kural.onAllNodes(hasText("Kayıtlar 31 Ocak'tan başlıyor.")).assertCountEquals(2)
        tikla(GECMISI_SIL_ETIKETI)
        kural.onNodeWithTag(SIL_DUGMESI_ETIKETI).performClick()
        kural.waitForIdle()
        assertEquals(1, kapi.silme)
        kural.onAllNodes(isDialog()).assertCountEquals(0)
        kural.onNodeWithTag(BILDIRI_ETIKETI).assert(hasText(KaynakMetni.SILINDI))
        assertEquals(1, kapi.okuma)
        assertEquals(1, kapi.yenileme)
        // Silinen geçmişin "ne zamandan beri"si kalkar; açık kaynaklar dürüstçe "henüz" der.
        kural.onAllNodes(hasText("Kayıtlar 31 Ocak'tan başlıyor.")).assertCountEquals(0)
        kural.onAllNodes(hasText(KaynakMetni.HENUZ_YOK)).assertCountEquals(3)
    }

    @Test
    fun silinemezseSoyler() {
        val kapi = SahteKaynakKapisi(silmeHatasi = true)
        ciz(o.hepsiAcik(), kapi)
        tikla(GECMISI_SIL_ETIKETI)
        kural.onNodeWithTag(SIL_DUGMESI_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onNodeWithTag(BILDIRI_ETIKETI).assert(hasText(KaynakMetni.SILINEMEDI))
        assertEquals(0, kapi.yenileme)
    }

    @Test
    fun ayarEkraniAcilamazsaSoyler() {
        ciz(o.hicbiri(), SahteKaynakKapisi(ayarAcilir = false))
        tikla(kaynakDenetimiEtiketi(Kaynak.EKRAN))
        kural.onNodeWithTag(BILDIRI_ETIKETI).assert(hasText(KaynakMetni.AYAR_ACILAMADI))
    }

    @Test
    fun modelYenileninceEsasAlinir() {
        var model by mutableStateOf(o.hicbiri())
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                Column(Modifier.verticalScroll(rememberScrollState())) { KulisinKaynaklari(model, SahteKaynakKapisi(), o.BUGUN, o.DILIM) }
            }
        }
        kural.waitForIdle()
        kural.onNodeWithText(KulisMetin.AYARLARDAN_IZIN_VER).assertExists()
        model = o.hepsiAcik()
        kural.waitForIdle()
        kural.onAllNodes(hasText(KulisMetin.AYARLARDAN_IZIN_VER)).assertCountEquals(0)
        anahtar(Kaynak.EKRAN).assert(durumu("açık"))
    }

    @Test
    fun talkBack() {
        ciz(o.karisik(), SahteKaynakKapisi())
        kural.onNode(hasText(KulisMetin.KULISIN_KAYNAKLARI).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))).assertExists()
        // Anahtarlı satır tek düğüm: anahtar rolü, açık/kapalı durumu, ad ve açıklama birlikte.
        anahtar(Kaynak.SARJ)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
            .assert(hasText("Şarj", substring = true))
            .assert(hasText(KaynakMetni.KAPALI, substring = true))
        // Düğmeli satırda yazı bir düğüm, düğme ayrı.
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.ADIM)).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        // Gravürler dekoratif: açıklamasız.
        kural.onAllNodes(hasContentDescription("", substring = true).and(hasAnyAncestor(hasTestTag(kaynakSatiriEtiketi(Kaynak.ADIM))))).assertCountEquals(0)
        // Ajanda satırının değiştirilemez olduğu okunur.
        kural.onNode(hasText(KulisMetin.HER_ZAMAN_ACIK)).assertExists()
    }

    @Test
    fun yuvaGirisiModeliSayfalardanAlir() {
        val sayfalar = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.IZIN_YOK), toplasin = false)) as KulisHali.Hazir).sayfalar
        val baglam = KulisYuvaBaglami(sayfalar.bugun, sayfalar, false, { Long.MAX_VALUE }, null, {}, {}, {})
        val kapi = SahteKaynakKapisi()
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                CompositionLocalProvider(LocalKaynakKapisi provides kapi) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { KaynaklarBolumu(baglam) }
                }
            }
        }
        kural.waitForIdle()
        kural.onNodeWithTag(KAYNAKLAR_ETIKETI).assertExists()
        kural.onNodeWithText(KulisMetin.AYARLARDAN_IZIN_VER).assertExists()
        tikla(kaynakDenetimiEtiketi(Kaynak.EKRAN))
        assertEquals(listOf(Kaynak.EKRAN), kapi.ayarlar)
    }
}
