package dev.eren.ajanda.ekran.sahne.kulis.notlar

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ADIM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.GECE
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HAFTA_SONU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ILK
import dev.eren.ajanda.gozlem.IcgoruDurumu
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Suflörün notlarının davranışı: sağa kaydırınca kâğıt uçar, yerinde geri al şeridi kalır ve süresi dolunca kalkar;
 * geri al notu geri getirir; kısa kaydırma ve sola kaydırma notu kaldırmaz (sola kaydırma sayfalayıcıya gider);
 * TalkBack okuması ve "Bu tür notu gizle" eylemi; en çok üç not ve gizlenenin yerine sıradakinin gelmesi; boş ve
 * öğreniyor durumları; gizlenenin uygulama tercihlerine yazılması. Ekran 360 dp.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SuflorunNotlariEtkilesimTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val gun = LocalDate.of(2026, 11, 26)

    private fun kur(
        durum: IcgoruDurumu,
        gizli: GizliNotlar? = GizliNotlar.bellekte(),
        hareket: SahneHareket = SahneHareket.Tam,
    ): GizliNotlar? {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                CompositionLocalProvider(LocalGizliNotlar provides gizli) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                        SuflorunNotlari(durum, gun)
                    }
                }
            }
        }
        ilerle(1_500)
        return gizli
    }

    /** Saat elle: geri al şeridinin süresi (4,2 sn) kendiliğinden geçmesin. */
    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    private fun not(n: dev.eren.ajanda.gozlem.Icgoru) = kural.onNodeWithTag(notEtiketi(n.anahtar))

    private fun notSayisi(vararg n: dev.eren.ajanda.gozlem.Icgoru, beklenen: Int) {
        val toplam = n.sumOf { kural.onAllNodesWithTag(notEtiketi(it.anahtar)).fetchSemanticsNodes().size }
        assertEquals(beklenen, toplam)
    }

    @Test
    fun saga_kaydirinca_ucar_serit_kalir_geri_al_getirir() {
        val g = kur(NotOrnekleri.durum(ILK, HAFTA_SONU))!!
        not(ILK).performTouchInput { swipeRight(startX = left + 10f, endX = right, durationMillis = 200) }
        ilerle(800)
        kural.onAllNodesWithTag(notEtiketi(ILK.anahtar)).assertCountEquals(0)
        assertEquals(setOf(ILK.anahtar), g.anahtarlar)
        kural.onNodeWithTag(GERI_AL_SERIDI).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.NOT_GIZLENDI).assertIsDisplayed()
        // Öteki not yerinde.
        not(HAFTA_SONU).assertIsDisplayed()

        kural.onNodeWithText(KulisMetin.GERI_AL).performClick()
        ilerle(800)
        not(ILK).assertIsDisplayed()
        assertTrue(g.anahtarlar.isEmpty())
        kural.onAllNodesWithTag(GERI_AL_SERIDI).assertCountEquals(0)
    }

    @Test
    fun serit_suresi_dolunca_kalkar_tek_notsa_bolum_de_kalkar() {
        kur(NotOrnekleri.durum(ILK))
        kural.onNodeWithText(KulisMetin.SUFLORUN_NOTLARI).assertIsDisplayed()
        not(ILK).performTouchInput { swipeRight(startX = left + 10f, endX = right, durationMillis = 200) }
        ilerle(800)
        kural.onNodeWithTag(GERI_AL_SERIDI).assertIsDisplayed()
        kural.onNodeWithText(KulisMetin.SUFLORUN_NOTLARI).assertIsDisplayed()
        ilerle(4_400)
        kural.onAllNodesWithTag(GERI_AL_SERIDI).assertCountEquals(0)
        kural.onAllNodesWithText(KulisMetin.SUFLORUN_NOTLARI).assertCountEquals(0)
    }

    @Test
    fun kisa_yavas_kaydirma_notu_kaldirmaz() {
        val g = kur(NotOrnekleri.durum(ILK))!!
        not(ILK).performTouchInput { swipeRight(startX = left + 10f, endX = left + width * 0.2f, durationMillis = 900) }
        ilerle(800)
        not(ILK).assertIsDisplayed()
        assertTrue(g.anahtarlar.isEmpty())
        kural.onAllNodesWithTag(GERI_AL_SERIDI).assertCountEquals(0)
    }

    @Test
    fun sola_kaydirma_sayfalayiciya_gider_notu_kaldirmaz() {
        val g = GizliNotlar.bellekte()
        lateinit var sayfa: PagerState
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                CompositionLocalProvider(LocalGizliNotlar provides g) {
                    sayfa = rememberPagerState { 2 }
                    HorizontalPager(sayfa, Modifier.fillMaxSize()) { i ->
                        Box(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                            if (i == 0) SuflorunNotlari(NotOrnekleri.durum(ILK), gun)
                        }
                    }
                }
            }
        }
        ilerle(1_500)
        not(ILK).performTouchInput { swipeLeft(startX = right - 10f, endX = left, durationMillis = 200) }
        ilerle(1_500)
        assertEquals(1, sayfa.currentPage)
        assertTrue(g.anahtarlar.isEmpty())
    }

    @Test
    fun talkback_metni_olduğu_gibi_okur_ve_gizle_eylemi() {
        val g = kur(NotOrnekleri.durum(ILK, HAFTA_SONU))!!
        val dugum = not(ILK).fetchSemanticsNode()
        assertEquals(listOf(NotMetni.okunus(ILK)), dugum.config[SemanticsProperties.ContentDescription])
        // Okunuş cümleyi, motorun sayılı söyleyişini ve alt satırı taşır (cümlede sayı yok; sayılar çubuklarda).
        val okunus = NotMetni.okunus(ILK)
        assertTrue(okunus, okunus.contains("Geç açılan günler ortalama") && okunus.contains("erken açılan günler") && okunus.endsWith("Bir ilişki, sebep değil."))
        // Kâğıdın içi tek düğüm: çubuk etiketleri ayrıca okunmaz.
        kural.onAllNodesWithText("Geç açılan günler").assertCountEquals(0)
        not(ILK).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(ILK.anahtar), g.anahtarlar)
        kural.onAllNodesWithTag(notEtiketi(ILK.anahtar)).assertCountEquals(0)
        val serit = kural.onNodeWithTag(GERI_AL_SERIDI).fetchSemanticsNode()
        assertTrue(SemanticsProperties.LiveRegion in serit.config)
    }

    @Test
    fun hareket_azaltilmisken_de_gizler() {
        val g = kur(NotOrnekleri.durum(ILK), hareket = SahneHareket.Azaltilmis)!!
        not(ILK).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(ILK.anahtar), g.anahtarlar)
        kural.onNodeWithTag(GERI_AL_SERIDI).assertIsDisplayed()
    }

    @Test
    fun en_cok_uc_not_gizlenenin_yerine_dorduncu_gelir() {
        val dort = arrayOf(ILK, HAFTA_SONU, ADIM, GECE)
        kur(NotOrnekleri.durum(*dort))
        notSayisi(*dort, beklenen = 3)
        val disarida = dort.single { kural.onAllNodesWithTag(notEtiketi(it.anahtar)).fetchSemanticsNodes().isEmpty() }
        val gizlenecek = dort.first { it != disarida }
        not(gizlenecek).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        notSayisi(*dort, beklenen = 3)
        not(disarida).assertIsDisplayed()
    }

    @Test
    fun hic_not_yoksa_bolum_cizilmez() {
        kur(NotOrnekleri.durum())
        kural.onAllNodesWithText(KulisMetin.SUFLORUN_NOTLARI).assertCountEquals(0)
    }

    @Test
    fun hepsi_gizliyse_bolum_cizilmez() {
        kur(NotOrnekleri.durum(ILK), gizli = GizliNotlar.bellekte(setOf(ILK.anahtar)))
        kural.onAllNodesWithText(KulisMetin.SUFLORUN_NOTLARI).assertCountEquals(0)
    }

    @Test
    fun ogreniyorsa_ogreniyor_karti() {
        kur(NotOrnekleri.OGRENIYOR)
        kural.onNodeWithText(KulisMetin.SUFLOR_EZBERLIYOR).assertIsDisplayed()
    }

    @Test
    fun gizlenen_tur_tercihlere_yazilir() {
        val tercih = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(GizliNotlar.DOSYA, Context.MODE_PRIVATE)
        tercih.edit().clear().commit()
        kur(NotOrnekleri.durum(ILK, HAFTA_SONU), gizli = null)
        not(HAFTA_SONU).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(HAFTA_SONU.anahtar), tercih.getStringSet(GizliNotlar.ANAHTAR, null))
        // Başka bir yerden geri alınırsa (komşu sayfa) bu sayfa da görür.
        tercih.edit().putStringSet(GizliNotlar.ANAHTAR, emptySet()).commit()
        // Dinleyici ana döngüye gönderilir; önce o işlesin, sonra yeniden oluşturma için saat ilerlesin.
        kural.waitForIdle()
        ilerle(800)
        // Ekranın alt kenarında: görünür olunca düşecek; burada yalnız geri geldiği sınanır.
        not(HAFTA_SONU).assertExists()
        assertFalse(tercih.getStringSet(GizliNotlar.ANAHTAR, null)!!.contains(HAFTA_SONU.anahtar))
    }

    /**
     * Kulis geçmişi silinince ([GizliNotlar.sifirla]) gizlenen türler açık sayfada geri gelir ve sayfanın belleğindeki
     * eski küme sonraki gizlemede depoya geri yazılmaz.
     */
    @Test
    fun gecmis_silinince_gizlenenler_doner_ve_eski_bellek_geri_yazilmaz() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tercih = context.getSharedPreferences(GizliNotlar.DOSYA, Context.MODE_PRIVATE)
        tercih.edit().putStringSet(GizliNotlar.ANAHTAR, setOf(ILK.anahtar)).commit()
        kur(NotOrnekleri.durum(ILK, HAFTA_SONU), gizli = null)
        kural.onAllNodesWithTag(notEtiketi(ILK.anahtar)).assertCountEquals(0)

        assertTrue(GizliNotlar.sifirla(context))
        kural.waitForIdle()
        ilerle(800)
        not(ILK).assertExists()
        assertFalse(tercih.contains(GizliNotlar.ANAHTAR))

        not(HAFTA_SONU).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(HAFTA_SONU.anahtar), tercih.getStringSet(GizliNotlar.ANAHTAR, null))
        not(ILK).assertExists()
    }

    /** Dosya dinleyiciye haber vermeden boşaltılsa bile (yalnız `clear()`) eski gizleme geri yazılmaz. */
    @Test
    fun dosya_bosaltilinca_eski_gizleme_geri_yazilmaz() {
        val tercih = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences(GizliNotlar.DOSYA, Context.MODE_PRIVATE)
        tercih.edit().putStringSet(GizliNotlar.ANAHTAR, setOf(GECE.anahtar)).commit()
        kur(NotOrnekleri.durum(ILK, HAFTA_SONU), gizli = null)
        tercih.edit().clear().commit()
        kural.waitForIdle()
        not(HAFTA_SONU).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(HAFTA_SONU.anahtar), tercih.getStringSet(GizliNotlar.ANAHTAR, null))
    }
}
