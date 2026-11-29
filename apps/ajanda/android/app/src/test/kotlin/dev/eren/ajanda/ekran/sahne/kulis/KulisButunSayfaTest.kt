package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.afis.AFIS_KARTI_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.afis.AFIS_KATMANI_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.afis.AfisMetni
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KAYNAKLAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KOCANLAR
import dev.eren.ajanda.ekran.sahne.kulis.rekor.REKORLAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Bütün sayfa, uygulamanın gerçek yuvalarıyla ([varsayilanKulisYuvalari]; örnek motor): her bölüm ve afiş kartı
 * sayfada, §5.1 sırasında; her senaryo (dolu, sakin, boş, izin yok, öğreniyor, yeni kurulum) çökmeden açılır ve sonuna
 * kadar kayar; afiş açıkken alttaki Kulis ekran okuyucudan gizlenir (§12), geri tuşu yalnız afişi kapatır.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisButunSayfaTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))
    private var senaryo by mutableStateOf(OrnekSenaryo.DOLU)
    private var kapandi = 0

    /** Cihaza dokunmayan kapı (kaynaklar bölümü gerçek motoru aramasın). */
    private object SessizKapi : KaynakKapisi {
        override suspend fun oku() = null
        override fun izinReddedildi(kaynak: Kaynak) = false
        override suspend fun izinIste(kaynak: Kaynak) = false
        override fun ayarlariAc(kaynak: Kaynak) = false
        override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {}
        override suspend fun gecmisiSil() {}
        override fun kulisiYenile() {}
    }

    private fun kur(ilk: OrnekSenaryo = OrnekSenaryo.DOLU) {
        senaryo = ilk
        kural.setContent {
            CompositionLocalProvider(LocalKaynakKapisi provides SessizKapi) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    key(senaryo) {
                        KulisEkrani(
                            MotorKulisKaynagi(OrnekGozlem.motor(senaryo), toplasin = false), bugun,
                            onKapat = { kapandi++ }, girisHareketi = false, ipucu = false, arkaPlan = EmptyCoroutineContext,
                        )
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    private fun y(m: SemanticsMatcher): Float =
        kural.onNode(m and bugunde, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y

    private fun baslik(metin: String) = hasText(metin) and isHeading()

    private fun sonaKaydir() {
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        kural.waitForIdle()
    }

    /** Dolu günde bütün bölümler ve afiş kartı var, §5.1 sırasında (afiş hafta içinde en altta, kaynaklardan önce). */
    @Test
    fun butunBolumlerVeAfisSirasiyla() {
        kur()
        val sira = listOf(
            hasTestTag(HALKA),
            hasTestTag(KOCANLAR),
            baslik(KulisMetin.PLAN_VE_GERCEK),
            baslik(KulisMetin.KADRO),
            baslik(KulisMetin.SUFLORUN_NOTLARI),
            hasTestTag(REKORLAR_ETIKETI),
            hasTestTag(AFIS_KARTI_ETIKETI),
            hasTestTag(KAYNAKLAR_ETIKETI),
        ).map { y(it) }
        assertTrue("bölümler §5.1 sırasında: $sira", sira == sira.sorted() && sira.toSet().size == sira.size)
    }

    /** Her senaryo gerçek yuvalarla çökmeden açılır; sayfanın sonunda Kulisin kaynakları görünür. */
    @Test
    fun herSenaryoAcilirVeSonunaKadarKayar() {
        kur(OrnekSenaryo.entries.first())
        for (s in OrnekSenaryo.entries) {
            kural.runOnUiThread { senaryo = s }
            kural.waitForIdle()
            kural.onNode(hasTestTag(HALKA) and bugunde).assertExists(s.name)
            sonaKaydir()
            kural.onNode(hasTestTag(KAYNAKLAR_ETIKETI) and bugunde).assertIsDisplayed()
            // İzin yokken kadro yerine not; öğrenirken notlar yerine öğreniyor kartı: ikisi de başlıksız kalmaz.
            if (s == OrnekSenaryo.IZIN_YOK) {
                kural.onNode(hasText(KulisMetin.KADRO_IZIN_NOTU) and bugunde).assertExists()
            }
        }
    }

    /** §12: afiş açıkken alttaki Kulis okunmaz; geri tuşu afişi kapatır, Kulis açık kalır ve yeniden okunur. */
    @Test
    fun afisAcikkenAlttakiKulisGizliGeriYalnizAfisiKapatir() {
        kur()
        // Kartı ekranın ortasına getir (en altta kaynaklar var; kart onun üstünde).
        val kart = kural.onNode(hasTestTag(AFIS_KARTI_ETIKETI) and bugunde)
        val fark = kart.fetchSemanticsNode().positionInRoot.y - 300f * kural.density.density
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, fark) }
        kural.waitForIdle()
        kart.assertIsDisplayed().performClick()
        kural.waitUntil(10_000) { kural.onAllNodesWithTag(AFIS_KATMANI_ETIKETI).fetchSemanticsNodes().isNotEmpty() }
        kural.waitForIdle()
        kural.onNodeWithTag(AFIS_KATMANI_ETIKETI)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, AfisMetni.HAFTANIN_AFISI))
        // Alttaki kâğıt, üst çubuk ve bölümler ekran okuyucunun gördüğü (birleşik) ağaçta yok. Birleşmemiş ağaç
        // düğümleri tutar; erişilebilirlik köprüsü temizlenen düğümün çocuklarına inmez.
        kural.onAllNodesWithTag(kagitEtiketi(bugun)).assertCountEquals(0)
        kural.onAllNodesWithTag(KAYNAKLAR_ETIKETI).assertCountEquals(0)
        kural.onAllNodes(baslik(KulisMetin.KADRO)).assertCountEquals(0)
        kural.onAllNodes(hasText(KulisMetin.ustGunAdi(bugun, bugun))).assertCountEquals(0)

        kural.runOnUiThread { kural.activity.onBackPressedDispatcher.onBackPressed() }
        kural.waitUntil(10_000) { kural.onAllNodesWithTag(AFIS_KATMANI_ETIKETI).fetchSemanticsNodes().isEmpty() }
        kural.onNodeWithTag(kagitEtiketi(bugun)).assertExists()
        kural.onNode(hasTestTag(KAYNAKLAR_ETIKETI) and bugunde).assertExists()
        assertTrue("geri tuşu Kulis'i kapatmadı", kapandi == 0)
    }
}
