package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_IZIN_NOTU
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA_OKUMA
import dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroHesap
import dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroMetni
import dev.eren.ajanda.ekran.sahne.kulis.kadro.kadroSatiriEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Açık Kulis'in tazelenmesi ve bölümler arası bağlar (gerçek yuvalar, örnek motor): öne dönüşte izin geldiyse halka
 * dolar, sayfa "Yükleniyor"a dönmez (§8.3); kaynaklar bölümünün kapısından gelen yenileme istekleri birleşir; dakika
 * sınırında bugünün sayfası yeniden okunur; kadrodan seçilen uygulama halkanın okumasına iner, halka ekranda değilken
 * pusula belirir ve halkaya götürür; kaynaklar bölümü yokken "İzin ver" doğrudan izni ister.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisTazelemeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))

    /** Senaryosu değiştirilebilen, çağrıları sayan kaynak. */
    private class DegisenKaynak(var senaryo: OrnekSenaryo) : KulisKaynagi {
        private val motorlar = HashMap<OrnekSenaryo, KulisKaynagi>()
        private val ic get() = motorlar.getOrPut(senaryo) { MotorKulisKaynagi(OrnekGozlem.motor(senaryo), toplasin = false) }
        var ozetSayisi = 0
        var gunSayisi = 0
        override fun ozet(): KulisOzeti = ic.ozet().also { ozetSayisi++ }
        override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih).also { gunSayisi++ }
        override fun hafta(gun: LocalDate) = ic.hafta(gun)
        override fun gecmis() = ic.gecmis()
    }

    private class Yasam : LifecycleOwner {
        val kayit = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = kayit
    }

    private class SahteKapi : KaynakKapisi {
        var yenileme = 0
        override suspend fun oku() = null
        override fun izinReddedildi(kaynak: Kaynak) = false
        override suspend fun izinIste(kaynak: Kaynak) = false
        override fun ayarlariAc(kaynak: Kaynak) = false
        override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {}
        override suspend fun gecmisiSil() {}
        override fun kulisiYenile() {
            yenileme++
        }
    }

    private val yasam = Yasam()
    private val kapi = SahteKapi()
    private var bolumKapisi: KaynakKapisi? = null
    private val izinIstekleri = mutableListOf<Kaynak>()

    private fun kur(kaynak: KulisKaynagi, yuvalar: KulisYuvalari = varsayilanKulisYuvalari()) {
        kural.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides yasam, LocalKaynakKapisi provides kapi) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    KulisEkrani(
                        kaynak, bugun, onKapat = {}, yuvalar = yuvalar, girisHareketi = false, ipucu = false,
                        arkaPlan = EmptyCoroutineContext, izinIste = { izinIstekleri += it },
                    )
                }
            }
        }
        kural.waitForIdle()
    }

    private fun duraklaDon() {
        kural.runOnUiThread { yasam.kayit.currentState = Lifecycle.State.STARTED }
        kural.waitForIdle()
        kural.runOnUiThread { yasam.kayit.currentState = Lifecycle.State.RESUMED }
    }

    private fun izinNotuVar() = kural.onAllNodes(hasTestTag(HALKA_IZIN_NOTU) and bugunde, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** §8.3: izin verilip dönülünce halka dolar, not düşer; arada "Defter açılıyor" görünmez. */
    @Test
    fun oneDonunceIzinGeldiyseHalkaDolar() {
        val k = DegisenKaynak(OrnekSenaryo.IZIN_YOK)
        kur(k)
        assertTrue(izinNotuVar())
        k.senaryo = OrnekSenaryo.DOLU
        duraklaDon()
        kural.mainClock.advanceTimeByFrame()
        kural.onAllNodes(hasText(KulisMetin.DEFTER_ACILIYOR)).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        kural.waitUntil(10_000) { !izinNotuVar() }
        kural.onNode(hasTestTag(HALKA) and bugunde).assertExists()
    }

    private fun kaydirma(): Float =
        kural.onNodeWithTag(kagitEtiketi(bugun)).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    /**
     * İzin verilince geçmiş günler de gelir (sayfa sayısı artar): açık gün yine bugündür ve kaydırması yerinde kalır
     * (kullanıcı kaynaklar bölümünden döndüğünde sayfa başa ya da en eski güne atlamaz).
     */
    @Test
    fun gunSayisiArtincaBugunVeKaydirmaYerindeKalir() {
        val k = DegisenKaynak(OrnekSenaryo.YENI)
        kur(k)
        assertTrue(izinNotuVar())
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 700f) }
        kural.waitForIdle()
        val once = kaydirma()
        assertTrue(once > 0f)
        k.senaryo = OrnekSenaryo.DOLU
        duraklaDon()
        kural.waitUntil(10_000) { !izinNotuVar() }
        kural.waitForIdle()
        kural.onNodeWithTag(kagitEtiketi(bugun)).assertIsDisplayed()
        kural.onNodeWithTag(kagitEtiketi(bugun.minusDays(1))).assertExists()
        assertEquals(once, kaydirma())
    }

    /** Geçmiş silinince sayfa sayısı azalır: Kulis çökmez, bugünün sayfası açık kalır. */
    @Test
    fun gunSayisiAzalincaCokmezBugunKalir() {
        val k = DegisenKaynak(OrnekSenaryo.DOLU)
        kur(k)
        kural.onNodeWithTag(kagitEtiketi(bugun.minusDays(1))).assertExists()
        k.senaryo = OrnekSenaryo.YENI
        duraklaDon()
        kural.waitUntil(10_000) { izinNotuVar() }
        kural.waitForIdle()
        kural.onNodeWithTag(kagitEtiketi(bugun)).assertIsDisplayed()
        kural.onAllNodes(hasTestTag(kagitEtiketi(bugun.minusDays(1)))).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
    }

    /** Kaynaklar bölümünün kapısından art arda gelen yenileme istekleri tek okumaya iner; öne dönüşle de birleşir. */
    @Test
    fun yenilemeIstekleriBirlesir() {
        val k = DegisenKaynak(OrnekSenaryo.DOLU)
        kur(
            k,
            varsayilanKulisYuvalari().copy(kaynaklar = { bolumKapisi = LocalKaynakKapisi.current; Box(Modifier.fillMaxWidth().height(10.dp)) }),
        )
        val once = k.ozetSayisi
        kural.runOnUiThread {
            bolumKapisi!!.kulisiYenile()
            bolumKapisi!!.kulisiYenile()
            bolumKapisi!!.kulisiYenile()
        }
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        assertEquals(once + 1, k.ozetSayisi)
        // Dışarıdan verilen kapı da haberi alır.
        assertEquals(3, kapi.yenileme)

        // Öne dönüş ve hemen ardından bölümün haberi: yine tek okuma.
        duraklaDon()
        kural.runOnUiThread { bolumKapisi!!.kulisiYenile() }
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        assertEquals(once + 2, k.ozetSayisi)
    }

    /** Dakika sınırında yalnız bugünün sayfası yeniden okunur (özet değil). */
    @Test
    fun dakikadaBirBugunTazelenir() {
        val k = DegisenKaynak(OrnekSenaryo.DOLU)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides yasam, LocalKaynakKapisi provides kapi) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    KulisEkrani(k, bugun, onKapat = {}, girisHareketi = false, ipucu = false, arkaPlan = EmptyCoroutineContext)
                }
            }
        }
        kural.mainClock.advanceTimeBy(1_000)
        val ozet = k.ozetSayisi
        val gun = k.gunSayisi
        kural.mainClock.advanceTimeBy(61_000)
        kural.mainClock.advanceTimeByFrame()
        assertEquals(ozet, k.ozetSayisi)
        assertTrue("bugünün görünümü yeniden okunmalı", k.gunSayisi > gun)
    }

    /** Kadrodan seçim halkanın okumasına iner; halka ekranda değilken pusula görünür, dokununca halka görünür. */
    @Test
    fun kadroSecimiHalkayaVePusulaya() {
        kur(DegisenKaynak(OrnekSenaryo.DOLU))
        val s = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
        val ilk = KadroHesap.diz(s.bugun.kadro).first()
        val satir = kural.onNode(hasTestTag(kadroSatiriEtiketi(ilk.paket)) and bugunde)
        // Satıra kadar kaydır (halka ekrandan çıkar).
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, satir.fetchSemanticsNode().positionInRoot.y - 300f * kural.density.density)
        }
        kural.waitForIdle()
        satir.performClick()
        kural.waitForIdle()
        // Okuma alanı TalkBack'e kapalı (aynı bilgi halkanın durumunda); seçim pusulada adıyla okunur.
        kural.onNodeWithTag(KADRO_PUSULASI).assertIsDisplayed()
            .assert(androidx.compose.ui.test.hasText(KulisMetin.halkadaYalniz(ilk.ad), substring = true))
            .performClick()
        kural.waitForIdle()
        kural.onNode(hasTestTag(HALKA) and bugunde).assertIsDisplayed()
        kural.waitUntil(5_000) { kural.onAllNodes(hasTestTag(KADRO_PUSULASI)).fetchSemanticsNodes().isEmpty() }
    }

    /** Kaynaklar bölümü bağlı değilken halka notunun "İzin ver"i telefon kullanımı iznini doğrudan ister. */
    @Test
    fun kaynaklarYokkenIzinVerDogrudanIster() {
        kur(DegisenKaynak(OrnekSenaryo.IZIN_YOK), varsayilanKulisYuvalari().copy(kaynaklar = null))
        // Halkanın notu (ilk); kadronun yerindeki not da aynı düğmeyi taşır.
        kural.onAllNodes(hasText(KulisMetin.IZIN_VER) and bugunde, useUnmergedTree = true)[0].performScrollTo().performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.EKRAN), izinIstekleri)
    }
}
