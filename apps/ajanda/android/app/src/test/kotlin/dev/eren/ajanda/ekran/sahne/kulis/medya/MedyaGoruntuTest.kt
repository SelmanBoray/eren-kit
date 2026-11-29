package dev.eren.ajanda.ekran.sahne.kulis.medya

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HALKA
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisSahnesi
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarBoslugu
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarSatiri
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMetni
import dev.eren.ajanda.ekran.sahne.kulis.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kulis.kagitEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.GECMISI_SIL_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KAYNAKLAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakMetni
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KulisinKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.kaynakAltAnahtarEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.kaynakDenetimiEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.kaynakGeriAlEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.kaynakIkinciDugmeEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.kaynakSatiriEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.REPERTUVAR_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.REPERTUVAR_HEPSI_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.REPERTUVAR_NOT_ETIKETI
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.Repertuvar
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.RepertuvarMetni
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.repertuvarSatiriEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.varsayilanKulisYuvalari
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekMedya
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Çalan medyanın ekrandaki yüzü (KULIS-KAYNAKLAR.md §4.1, §7.1, §7.4, §7.7): kaynak satırı ve izin yolu, Repertuvar,
 * halkadaki dinleme çizgisi ve okuma; görüntüler ve etkileşimler. Uydurma örnek veri, saat Perşembe 21:30.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.kulis.medya.MedyaGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class MedyaGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val o = KaynakOrnekleri
    private val m = MedyaOrnekleri
    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()

    private fun yol(ad: String) = "src/test/screenshots/kulis/medya/$ad.png"
    private fun yakala(ad: String) = kural.onRoot().captureRoboImage(yol(ad))

    // ---- kaynak satırı ---------------------------------------------------------------------------------------------

    private fun kaynaklar(model: KulisKaynaklari, kapi: KaynakKapisi = MedyaKapisi(), koyu: Boolean = false) {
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
    fun kaynakIzinYok() {
        kaynaklar(m.izinYok())
        yakala("medya_kaynak_izin_yok")
    }

    /** Mağaza dışından kurulum: kısıtlı ayar adımı ve "Uygulama bilgisini aç". */
    @Config(qualifiers = UZUN)
    @Test
    fun kaynakIzinYokKisitli() {
        kaynaklar(m.izinYok(), MedyaKapisi(kisitli = true))
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_kisitli"))
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun kaynakIzinYokKisitliKoyu() {
        kaynaklar(m.izinYok(), MedyaKapisi(kisitli = true), koyu = true)
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_kisitli_koyu"))
    }

    @Config(qualifiers = UZUN_DAR, fontScale = 1.5f)
    @Test
    fun kaynakIzinYokKisitliDarBuyukYazi() {
        kaynaklar(m.izinYok(), MedyaKapisi(kisitli = true))
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_kisitli_dar_buyuk"))
    }

    @Config(qualifiers = UZUN)
    @Test
    fun kaynakAcik() {
        kaynaklar(m.acik())
        yakala("medya_kaynak_acik")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun kaynakAcikKoyu() {
        kaynaklar(m.acik(), koyu = true)
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_acik_koyu"))
    }

    @Config(qualifiers = UZUN_DAR)
    @Test
    fun kaynakAcikDar() {
        kaynaklar(m.acik())
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_acik_dar"))
    }

    @Config(qualifiers = COK_UZUN, fontScale = 1.5f)
    @Test
    fun kaynakAcikBuyukYazi() {
        kaynaklar(m.acik(adlar = false))
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_adlar_kapali_buyuk"))
    }

    @Config(qualifiers = UZUN)
    @Test
    fun kaynakKopuk() {
        kaynaklar(m.kopuk())
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_kopuk"))
    }

    @Config(qualifiers = UZUN)
    @Test
    fun kaynakIzinKapatilmis() {
        kaynaklar(m.izinKapatilmis())
        kural.onNodeWithTag(kaynakSatiriEtiketi(Kaynak.MEDYA)).captureRoboImage(yol("medya_kaynak_izin_kapatilmis"))
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Config(qualifiers = UZUN)
    @Test
    fun silmeOnayiMedyayiDaSayar() {
        kaynaklar(m.acik())
        kural.onNodeWithTag(GECMISI_SIL_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(KaynakMetni.SILINECEKLER_MEDYALI).assertExists()
        captureScreenRoboImage(yol("medya_kaynak_sil_onayi"))
    }

    /** İzin düğmesi bildirim erişimi ayarını, ikinci düğme uygulama bilgisini açar. */
    @Config(qualifiers = UZUN)
    @Test
    fun izinDugmeleriAyarlariAcar() {
        val kapi = MedyaKapisi(kisitli = true)
        kaynaklar(m.izinYok(), kapi)
        kural.onNodeWithText(KaynakMetni.MEDYA_ADIM_1).assertExists()
        kural.onNodeWithText(KaynakMetni.MEDYA_ADIM_KISITLI).assertExists()
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.MEDYA)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.MEDYA), kapi.ic.ayarlar)
        kural.onNodeWithTag(kaynakIkinciDugmeEtiketi(Kaynak.MEDYA)).performClick()
        kural.waitForIdle()
        assertEquals(1, kapi.bilgiAcma)
    }

    /** Mağazadan kurulumda (kısıtlı ayar yok) ikinci adım ve ikinci düğme görünmez. */
    @Config(qualifiers = UZUN)
    @Test
    fun kisitliAyarYokkenIkinciAdimYok() {
        kaynaklar(m.izinYok(), MedyaKapisi(kisitli = false))
        kural.onNodeWithText(KaynakMetni.MEDYA_ADIM_1).assertExists()
        kural.onAllNodesWithTag(kaynakIkinciDugmeEtiketi(Kaynak.MEDYA)).assertCountEquals(0)
    }

    /** "Adları sakla" anahtarı kapıya gider, hemen yer değiştirir ve Kulis'i yeniletir (Repertuvar ona bağlı). */
    @Config(qualifiers = UZUN)
    @Test
    fun adlariSaklaAnahtari() {
        val kapi = MedyaKapisi()
        kaynaklar(m.acik(), kapi)
        val anahtar = kural.onNodeWithTag(kaynakAltAnahtarEtiketi(Kaynak.MEDYA))
        anahtar.assertIsOn()
        anahtar.performClick()
        kural.waitForIdle()
        assertEquals(listOf(false), kapi.adSaklama)
        anahtar.assertIsOff()
        kural.onNodeWithText(KaynakMetni.ADLAR_KAPALI).assertExists()
        assertEquals(1, kapi.ic.yenileme)
        // Kaynağın kendi anahtarı ayrı: kapatınca motorun kaynağı kapanır, ikinci anahtar kalkar.
        kural.onNodeWithTag(kaynakDenetimiEtiketi(Kaynak.MEDYA)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.MEDYA to false), kapi.ic.anahtarlar)
        kural.onAllNodesWithTag(kaynakAltAnahtarEtiketi(Kaynak.MEDYA)).assertCountEquals(0)
    }

    /** İzin verilmişken "İzni Ayarlar'dan geri al" bildirim erişimi ayarına götürür. */
    @Config(qualifiers = UZUN)
    @Test
    fun izniGeriAlmaYolu() {
        val kapi = MedyaKapisi()
        kaynaklar(m.acik(), kapi)
        kural.onNodeWithTag(kaynakGeriAlEtiketi(Kaynak.MEDYA)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(Kaynak.MEDYA), kapi.ic.ayarlar)
    }

    // ---- Repertuvar -------------------------------------------------------------------------------------------------

    private var hepsi by mutableStateOf(false)
    private val dokunulan = mutableListOf<RepertuvarSatiri>()

    private fun repertuvar(satirlar: List<RepertuvarSatiri> = m.REPERTUVAR, koyu: Boolean = false, not: String? = null) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().kagitDokusu()) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp)) {
                        Repertuvar(satirlar, hepsi, onHepsi = { hepsi = it }, onSatir = { dokunulan += it }, not = not)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    /** Günün bir kısmında dinleyici bağlı değildi: listenin altında "bilinmiyor" notu. */
    @Test
    fun repertuvarBoslukNotu() {
        val not = RepertuvarMetni.boslukNotu(listOf(RepertuvarBoslugu(0, 8 * 60), RepertuvarBoslugu(14 * 60, 17 * 60)), satirVar = true)
        repertuvar(m.REPERTUVAR.take(3), not = not)
        kural.onNodeWithTag(REPERTUVAR_NOT_ETIKETI).assert(hasText("00:00–08:00 ve 14:00–17:00 arası bilinmiyor. Liste eksik olabilir."))
        yakala("repertuvar_bosluk_notu")
    }

    /** Dinleyici o gün hiç bağlı değildi: bölüm satırsız, yalnız notla görünür (koyu, büyük yazı). */
    @Config(qualifiers = "+night", fontScale = 1.5f)
    @Test
    fun repertuvarYalnizNot() {
        repertuvar(emptyList(), koyu = true, not = RepertuvarMetni.boslukNotu(listOf(RepertuvarBoslugu(0, 1440, butunGun = true)), satirVar = false))
        kural.onNodeWithText(RepertuvarMetni.BUTUN_GUN_BILINMIYOR).assertExists()
        kural.onAllNodesWithTag(repertuvarSatiriEtiketi(0)).assertCountEquals(0)
        yakala("repertuvar_yalniz_not_koyu_buyuk")
    }

    @Test
    fun repertuvarAcik() {
        repertuvar()
        yakala("repertuvar_acik")
    }

    @Config(qualifiers = "+night")
    @Test
    fun repertuvarKoyu() {
        repertuvar(koyu = true)
        yakala("repertuvar_koyu")
    }

    @Config(fontScale = 1.5f)
    @Test
    fun repertuvarBuyukYazi() {
        repertuvar()
        yakala("repertuvar_buyuk_yazi")
    }

    @Config(qualifiers = DAR)
    @Test
    fun repertuvarDar() {
        repertuvar()
        yakala("repertuvar_dar_320")
    }

    @Test
    fun repertuvarHepsi() {
        hepsi = true
        repertuvar()
        yakala("repertuvar_hepsi")
    }

    @Test
    fun repertuvarAzSatir() {
        repertuvar(m.REPERTUVAR.take(2))
        kural.onAllNodesWithTag(REPERTUVAR_HEPSI_ETIKETI).assertCountEquals(0)
        yakala("repertuvar_iki_satir")
    }

    /** En çok beş satır; "Hepsini göster (7)" yedisini de açar; satıra dokunmak o içeriği bildirir. */
    @Test
    fun repertuvarBesSatirHepsiniGosterVeDokunma() {
        repertuvar()
        kural.onNodeWithTag(REPERTUVAR_ETIKETI).assertExists()
        kural.onNode(hasText(KulisMetin.REPERTUVAR) and isHeading()).assertExists()
        kural.onAllNodesWithTag(repertuvarSatiriEtiketi(4)).assertCountEquals(1)
        kural.onAllNodesWithTag(repertuvarSatiriEtiketi(5)).assertCountEquals(0)
        // TalkBack satırı tek düğüm okur.
        kural.onNodeWithTag(repertuvarSatiriEtiketi(4))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Gece Treni, Kıyı Orkestrası, Müzik, 12 dakika, 3 kez")))
        kural.onNodeWithText(RepertuvarMetni.hepsiniGoster(7)).assertExists()
        kural.onNodeWithTag(REPERTUVAR_HEPSI_ETIKETI).performClick()
        kural.waitForIdle()
        kural.onAllNodesWithTag(repertuvarSatiriEtiketi(6)).assertCountEquals(1)
        kural.onNodeWithText(RepertuvarMetni.DAHA_AZ).assertExists()
        kural.onNodeWithTag(repertuvarSatiriEtiketi(3)).performClick()
        kural.waitForIdle()
        assertEquals(listOf(m.REPERTUVAR[3]), dokunulan)
    }

    // ---- bütün sayfa: halka, okuma, Repertuvar'ın yeri --------------------------------------------------------------

    private object SessizKapi : KaynakKapisi {
        override suspend fun oku() = null
        override fun izinReddedildi(kaynak: Kaynak) = false
        override suspend fun izinIste(kaynak: Kaynak) = false
        override fun ayarlariAc(kaynak: Kaynak) = false
        override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {}
        override suspend fun gecmisiSil() {}
        override fun kulisiYenile() {}
    }

    private val bugunde get() = hasAnyAncestor(hasTestTag(kagitEtiketi(bugun)))

    private fun sayfa(medya: OrnekMedya = OrnekMedya.DOLU, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI, koyu: Boolean = false) {
        val hal: KulisHali = KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU, simdi, medya), toplasin = false))
        kural.mainClock.autoAdvance = false
        kural.setContent {
            CompositionLocalProvider(LocalKaynakKapisi provides SessizKapi) {
                SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                    KulisSahnesi(hal, bugun, onKapat = {}, yuvalar = varsayilanKulisYuvalari(), girisHareketi = false, ipucu = false)
                }
            }
        }
        ilerle(1_000)
    }

    private fun ilerle(ms: Long) {
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
    }

    /** Günün kâğıdını, [dugum] ekran yüksekliğinin [oran]'ına gelecek biçimde kaydırır. */
    private fun kaydir(dugum: SemanticsMatcher, oran: Float) {
        val d = kural.onNode(dugum and bugunde, useUnmergedTree = true).fetchSemanticsNode()
        val ekran = kural.onRoot().fetchSemanticsNode().size.height
        val fark = d.positionInRoot.y - ekran * oran
        kural.onNodeWithTag(kagitEtiketi(bugun)).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, fark) }
        ilerle(1_200)
    }

    /** Halkada dinleme çizgisi, lejantta "çalan medya"; şimdi çalan okumanın ek satırında (saat 20:00, video sürüyor). */
    @Test
    fun sayfadaHalka() {
        sayfa(simdi = OrnekGozlem.VARSAYILAN_SIMDI.withHour(20).withMinute(0))
        kaydir(hasTestTag(HALKA), 0.12f)
        kural.onNode(hasText("Kısa Video çalıyor", substring = true) and bugunde, useUnmergedTree = true).assertExists()
        kural.onNode(hasText("çalan medya") and bugunde, useUnmergedTree = true).assertExists()
        yakala("sayfa_halka")
    }

    @Config(qualifiers = "+night")
    @Test
    fun sayfadaHalkaKoyu() {
        sayfa(simdi = OrnekGozlem.VARSAYILAN_SIMDI.withHour(20).withMinute(0), koyu = true)
        kaydir(hasTestTag(HALKA), 0.12f)
        yakala("sayfa_halka_koyu")
    }

    /**
     * Dinleyici 18:40'tan beri bağlı değil (saat 21:30): halkada o aralık noktalı (bilinmiyor), lejantta "medya
     * bilinmiyor", okumada "Çalan medya bilinmiyor"; Repertuvar listenin eksik olabileceğini söyler.
     */
    @Test
    fun sayfadaHalkaKapsamBoslugu() {
        sayfa(OrnekMedya.KOPUK)
        kaydir(hasTestTag(HALKA), 0.12f)
        kural.onNode(hasText(HalkaMetni.MEDYA_BILINMIYOR, substring = true) and bugunde, useUnmergedTree = true).assertExists()
        kural.onNode(hasText("medya bilinmiyor") and bugunde, useUnmergedTree = true).assertExists()
        kural.onNode(hasText("çalan medya") and bugunde, useUnmergedTree = true).assertExists()
        yakala("sayfa_halka_bosluk")
        kural.onNode(hasTestTag(REPERTUVAR_NOT_ETIKETI) and bugunde, useUnmergedTree = true)
            .assert(hasText("18:40–21:30 arası bilinmiyor. Liste eksik olabilir."))
    }

    @Config(qualifiers = "+night")
    @Test
    fun sayfadaHalkaKapsamBosluguKoyu() {
        sayfa(OrnekMedya.KOPUK, koyu = true)
        kaydir(hasTestTag(HALKA), 0.12f)
        yakala("sayfa_halka_bosluk_koyu")
    }

    /** Dinleyici bağlıyken ve gün baştan beri gözlenmişken boşluk işareti, lejant öğesi ve not yoktur. */
    @Test
    fun bagliGundeBoslukIsaretiYok() {
        sayfa()
        kural.onAllNodes(hasText("medya bilinmiyor") and bugunde, useUnmergedTree = true).assertCountEquals(0)
        kural.onAllNodes(hasTestTag(REPERTUVAR_NOT_ETIKETI) and bugunde, useUnmergedTree = true).assertCountEquals(0)
    }

    /** Repertuvar Kadro'dan sonra, Suflörün notlarından önce (§7.8 sayfa sırası). */
    @Test
    fun sayfadaRepertuvarKadrodanSonra() {
        sayfa()
        fun y(mm: SemanticsMatcher) = kural.onNode(mm and bugunde, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        val kadro = y(hasText(KulisMetin.KADRO) and isHeading())
        val repertuvar = y(hasTestTag(REPERTUVAR_ETIKETI))
        val notlar = y(hasText(KulisMetin.SUFLORUN_NOTLARI) and isHeading())
        val kaynaklar = y(hasTestTag(KAYNAKLAR_ETIKETI))
        assertTrue("Kadro < Repertuvar < Notlar < Kaynaklar: $kadro $repertuvar $notlar $kaynaklar", kadro < repertuvar && repertuvar < notlar && notlar < kaynaklar)
        kaydir(hasTestTag(REPERTUVAR_ETIKETI), 0.14f)
        yakala("sayfa_repertuvar")
    }

    /** Sayfanın kaynaklar bölümünde çalan medya satırı (toplanıyor, dökümüyle). */
    @Test
    fun sayfadaKaynakSatiri() {
        sayfa()
        kaydir(hasTestTag(kaynakSatiriEtiketi(Kaynak.MEDYA)), 0.14f)
        kural.onNode(hasTestTag(kaynakAltAnahtarEtiketi(Kaynak.MEDYA)) and bugunde).assertExists()
        yakala("sayfa_kaynak_satiri")
    }

    /** İzin verilmemişken sayfada yalnız kaynak satırı vardır: Repertuvar yok, halkada ve lejantta iz yok. */
    @Test
    fun izinYokkenSayfadaYalnizKaynakSatiri() {
        sayfa(OrnekMedya.IZIN_YOK)
        kural.onAllNodes(hasTestTag(REPERTUVAR_ETIKETI) and bugunde).assertCountEquals(0)
        kural.onAllNodes(hasText("çalan medya") and bugunde, useUnmergedTree = true).assertCountEquals(0)
        kural.onNode(hasTestTag(kaynakSatiriEtiketi(Kaynak.MEDYA)) and bugunde).assertExists()
        kural.onNode(hasText(KaynakMetni.MEDYA_IZIN_GEREKLI) and bugunde, useUnmergedTree = true).assertExists()
    }

    /** Çalan medya kaynağı olmayan yapıda sayfada medyadan hiçbir iz yoktur (eski görüntüler değişmez). */
    @Test
    fun medyaKaynagiYokkenSayfadaIzYok() {
        sayfa(OrnekMedya.YOK)
        kural.onAllNodes(hasTestTag(REPERTUVAR_ETIKETI) and bugunde).assertCountEquals(0)
        kural.onAllNodes(hasTestTag(kaynakSatiriEtiketi(Kaynak.MEDYA)) and bugunde).assertCountEquals(0)
        kural.onAllNodes(hasText("çalan medya") and bugunde, useUnmergedTree = true).assertCountEquals(0)
    }

    companion object {
        const val UZUN = "w390dp-h1300dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h1300dp-port-night-xhdpi"
        const val COK_UZUN = "w390dp-h2600dp-port-xhdpi"
        const val UZUN_DAR = "w320dp-h3400dp-port-xhdpi"
        const val DAR = "w320dp-h640dp-port-xhdpi"
    }
}
