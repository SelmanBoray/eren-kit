package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.DuzenlemeTemeli
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_LISTESI
import dev.eren.ajanda.ekran.sahne.ekranlar.YENI_KAYIT_EYLEMI
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.takvim.GUNLUK
import dev.eren.ajanda.ekran.sahne.takvim.TakvimCekirdegi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDurumu
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Sahne'nin parçalarının uygulamada birlikte çalışması (SahneKok, gerçek depolar): levhadan gerçek ayrıntı (kimlik ve
 * örnek), ayrıntıdan Düzenle ile forma gidip kaydedince ayrıntıya ve Bugün'e dönülmesi (sahte çekirdekle ve gerçek
 * Rust çekirdeğiyle), Takvim'de güne uzun basma ve artı ile tarihli form, gönderilemeyenin "Düzelt"inin formu açması
 * (Bugün'ün durum penceresinden ve ayrıntının ret kartından).
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class SahneBaglamaTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    @get:Rule
    val gecici = TemporaryFolder()

    /** Takvim sahtesi; ekleme ve düzenlemeyi de gerçek çekirdek gibi gözlemciye bildirir (form yazınca ekranlar yenilensin). */
    class BildirenCekirdek(val ic: TakvimCekirdegi = TakvimCekirdegi()) : CekirdekYuzu by ic {
        private fun bildir(id: String) = ic.ic.gozlemci?.degisti(Degisim(listOf(id), false, false, false, false, emptyList()))
        override fun ekle(govde: KayitGovdesi): String = ic.ekle(govde).also(::bildir)
        override fun duzenle(kayitId: String, temel: DuzenlemeTemeli?, govde: KayitGovdesi) {
            ic.duzenle(kayitId, temel, govde)
            bildir(kayitId)
        }
        override fun retAt(islemId: String) {
            ic.retAt(islemId)
            ic.ic.gozlemci?.degisti(Degisim(emptyList(), false, true, false, false, emptyList()))
        }
    }

    private val c = BildirenCekirdek()
    private val sahte get() = c.ic.sahte
    private lateinit var depo: BugunDeposu
    private lateinit var gezgin: Gezgin
    private val kaydedilenler = mutableListOf<FormSonucu.Kaydedildi>()

    private fun t(n: Long) = GUN.plusDays(n).toString()

    private fun ac(vararg yigin: Hedef = arrayOf(Hedef.Sekme.BUGUN), hareket: SahneHareket = SahneHareket.Azaltilmis) {
        depo = BugunDeposu(
            yuz = { c }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() },
            baglan = { g -> c.ic.ic.gozlemci = g; { c.ic.ic.gozlemci = null } },
        ).also { it.acilisOynadi = true; it.basla() }
        val form = FormDeposu({ c }, Hemen, { it() }, depo.tostKanali, geriAl = { depo.geriAl(it) }, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" })
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                gezgin = rememberGezgin(*yigin)
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = depo, formDeposu = form, onKaydedildi = { kaydedilenler += it })
            }
        }
        kural.waitForIdle()
    }

    private fun levha(bas: String) = kural.onNode(
        hasContentDescription(bas, substring = true)
            .and(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
            .and(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)),
    )

    private fun baslikAlani() = kural.onNode(hasSetTextAction().and(hasContentDescription("Başlık")))

    private fun baslikAlaniMetni(): String =
        baslikAlani().fetchSemanticsNode().config.getOrElse(SemanticsProperties.EditableText) { AnnotatedString("") }.text

    private fun ayrintiBasligi(metin: String): SemanticsNodeInteraction =
        kural.onNode(hasText(metin).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)))

    /** Üstteki yeni kayıt formu, açılış numarası olmadan; artı ve uzun basma her açılışa numara verir. */
    private fun yeniForm(): Hedef.Duzenle {
        val u = gezgin.ust as Hedef.Duzenle
        assertTrue("yeni form açılış numarası taşımalı: ${u.anahtar}", u.acilis != null)
        return u.numarasiz
    }

    private fun hucre(okunusBasi: String) =
        kural.onNode(hasContentDescription(okunusBasi, substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)))

    /** Levhaya dokunmak gerçek ayrıntıyı açar: ayrıntı deposu o kaydı okur, not ve "Bitti" gerçek ekranın. */
    @Test
    fun bugundeLevhaGercekAyrintiyiAcar() {
        sahte.kayitlar["kahve"] = kayit("kahve", "Kahve molası", an(GUN.toString(), "15:30"), aciklama = "Kek de al.")
        ac(hareket = SahneHareket.Tam)
        levha("Kahve molası").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Ayrinti("kahve", null), gezgin.ust)
        val m = depo.ayrinti.model.value
        assertEquals("kahve" to AyrintiDurumu.HAZIR, m.kayitId to m.durum)
        ayrintiBasligi("Kahve molası").assertIsDisplayed()
        kural.onNodeWithText("Kek de al.").assertIsDisplayed()
        kural.onNodeWithText("Bitti").assertIsDisplayed()
        kural.onNodeWithContentDescription("Kapat").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
    }

    /** Takvim'de tekrarın örneğine dokunmak ayrıntıyı kimlik **ve örnekle** açar; ayrıntı o örneği okur ve kapatır. */
    @Test
    fun takvimdeLevhaAyrintiyiKimlikVeOrnekleAcar() {
        c.ic.ekle(kayit("ders", "Piyano dersi", an(t(-2), "18:00"), aciklama = "Gamlar.").copy(tekrar = GUNLUK))
        c.ic.ornekGunleri["ders"] = listOf(t(-2), t(0), t(2))
        ac(Hedef.Sekme.TAKVIM)
        levha("Piyano dersi").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Ayrinti("ders", GUN), gezgin.ust)
        val m = depo.ayrinti.model.value
        assertEquals(Triple("ders", GUN.toString(), AyrintiDurumu.HAZIR), Triple(m.kayitId, m.ornekTarihi, m.durum))
        kural.onNodeWithText("Gamlar.").assertIsDisplayed()
        kural.onNodeWithText("Bitti").performClick()
        kural.waitForIdle()
        assertTrue(c.ic.cagrilar.toString(), c.ic.cagrilar.any { it.startsWith("durum:ders:TAMAM:${t(0)}") })
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
    }

    /** Ayrıntı -> Düzenle -> Kaydet: forma gidilir, kaydedilince ayrıntıya dönülür, değişiklik orada ve Bugün'de görünür. */
    @Test
    fun ayrintidanDuzenleKaydedinceAyrintiyaVeBugunDonulur() {
        sahte.kayitlar["kahve"] = kayit("kahve", "Kahve molası", an(GUN.toString(), "15:30"))
        ac()
        levha("Kahve molası").performClick()
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Düzenle").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle("kahve"), gezgin.ust)
        assertEquals("Kahve molası", baslikAlaniMetni())
        baslikAlani().performTextReplacement("Kahve ve kek")
        kural.onNodeWithText("Kaydet").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Ayrinti("kahve", null), gezgin.ust)
        assertEquals("Kahve ve kek", sahte.kayitlar.getValue("kahve").baslik)
        assertEquals(FormIstegi.Kip.DUZENLE, kaydedilenler.single().kip)
        ayrintiBasligi("Kahve ve kek").assertIsDisplayed()
        kural.onNodeWithContentDescription("Kapat").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        levha("Kahve ve kek").assertIsDisplayed()
    }

    /** Takvim: güne uzun basmak o güne form açar (TalkBack eylemiyle de); artı seçili güne açar; kaydedince gün seçili. */
    @Test
    fun takvimdeUzunBasmaVeArtiTarihliFormAcar() {
        ac(Hedef.Sekme.TAKVIM)
        val cuma = hucre("Cuma, 13 Mart")
        assertEquals(YENI_KAYIT_EYLEMI, cuma.fetchSemanticsNode().config[SemanticsActions.OnLongClick].label)
        cuma.performTouchInput { longClick() }
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle.yeni(GUN.plusDays(1)), yeniForm())
        baslikAlani().performTextReplacement("Kitap al")
        // İleri güne açılan form saatli ve önerilen saatle gelir; düğme saati söyler (SAHNE.md §3.8).
        kural.onNodeWithText("Ekle · 09:00").performClick()
        kural.waitForIdle()
        // Kaydedilen kayıt o günde; Takvim'e dönülür, gün seçili, yeni levha şeritte.
        val s = kaydedilenler.single()
        assertEquals(GUN.plusDays(1), s.tarih)
        val zaman = sahte.kayitlar.getValue(s.kayitId).zaman as AjandaZamani.An
        assertEquals(t(1) to "09:00", zaman.tarih to zaman.saat)
        assertEquals(Hedef.Sekme.TAKVIM, gezgin.ust)
        assertEquals(GUN.plusDays(1), depo.takvim.secim.value.secili)
        levha("Kitap al").assertIsDisplayed()

        // Artı: seçili güne (14 Mart).
        hucre("Cumartesi, 14 Mart").performClick()
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Yeni kayıt").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle.yeni(GUN.plusDays(2)), yeniForm())
        kural.onNodeWithContentDescription("Vazgeç").performClick()
        kural.waitForIdle()
        // Bugün sekmesinde artı bugüne açar.
        kural.onNode(hasContentDescription("Bugün").and(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))).performClick()
        kural.waitForIdle()
        kural.onNodeWithContentDescription("Yeni kayıt").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle.yeni(null), yeniForm())
    }

    /**
     * Kaydetme sürerken ekran döner: kompozisyon gider ve kaydedilmiş durumdan yeniden kurulur (gezinme nesnesi yeni bir
     * örnek, `remember` durumu kayıp; `StateRestorationTester` etkinliğin yeniden kurulmasının Compose karşılığı). Sonuç
     * yeniden kurulan forma gelir: form kapanır (yeni gezgin Bugün'de), "kaydedildi" bir kez yeni geri çağrıya gider,
     * kayıt bir kez yazılır. Sonuç gelene dek düğme "Kaydediliyor…" kalır (döndükten sonra ikinci kaydetme yok).
     */
    @Test
    fun kaydetmeSurerkenDonunceSonucYeniFormaGelir() {
        val kuyruk = ArrayDeque<Runnable>()
        fun calistir() {
            while (kuyruk.isNotEmpty()) kuyruk.removeFirst().run()
        }
        depo = BugunDeposu(
            yuz = { c }, saat = { SIMDI }, calistirici = Hemen, anaya = { it() },
            baglan = { g -> c.ic.ic.gozlemci = g; { c.ic.ic.gozlemci = null } },
        ).also { it.acilisOynadi = true; it.basla() }
        // Formun çekirdek işleri elle sürülür: kaydetme dönmeden önce "ekran döner".
        val form = FormDeposu({ c }, java.util.concurrent.Executor { kuyruk.addLast(it) }, { it() }, depo.tostKanali, saat = { SIMDI }, cihazDilimi = { "Europe/Istanbul" })
        val gezginler = mutableListOf<Gezgin>()
        val donus = StateRestorationTester(kural)
        donus.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                gezgin = rememberGezgin(Hedef.Sekme.BUGUN, Hedef.Duzenle.yeni(null))
                if (gezginler.lastOrNull() !== gezgin) gezginler += gezgin
                SahneKok(bugun = GUN, gezgin = gezgin, bugunDeposu = depo, formDeposu = form, onKaydedildi = { kaydedilenler += it })
            }
        }
        calistir()
        kural.waitForIdle()
        baslikAlani().performTextReplacement("Kitap al")
        kural.onNodeWithText("Ekle").performClick()
        kural.waitForIdle()
        assertTrue("kaydetme kuyrukta beklemeli", kuyruk.isNotEmpty())
        kural.onNodeWithText("Kaydediliyor…").assertExists()

        donus.emulateSavedInstanceStateRestore()
        kural.waitForIdle()
        assertEquals("döndürmede yeni gezgin kurulmalı", 2, gezginler.size)
        assertEquals(Hedef.Duzenle.yeni(null), gezgin.ust)
        // Sonuç gelene dek yeniden kurulan form da meşgul: ikinci "Ekle" yok.
        kural.onNodeWithText("Kaydediliyor…").assertExists()
        assertTrue(kural.onAllNodes(hasText("Ekle")).fetchSemanticsNodes().isEmpty())

        calistir()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        assertEquals(1, kaydedilenler.size)
        assertEquals(1, sahte.kayitlar.values.count { it.baslik == "Kitap al" })
        levha("Kitap al").assertIsDisplayed()
    }

    private fun retKur() {
        sahte.kayitlar["r"] = kayit("r", "Fatura", gun(GUN.toString()))
        val govde = KayitGovdesi(KayitTuru.GOREV, "Fatura öde", null, gun(GUN.toString()), emptyList(), null)
        sahte.ret += RetGirdisi("i1", "r", IslemTuru.GUNCELLE, KuyrukRetNedeni.IC_HATA, govde, 0)
    }

    /**
     * Bugün'ün durum şeridinde metne dokunulan gövde, metin tek satıra sığsa da en az 48 dp (DEFTER.md §10.3; eski
     * `DurumSeridi` 56 dp'ydi). Geniş pencere: metin tek satır (testin duyarlılığı).
     */
    @Config(qualifiers = "w600dp-h900dp-port-xhdpi")
    @Test
    fun durumSeridininGovdesiEnAz48Dp() {
        retKur()
        ac()
        val metin = "1 değişiklik Eren servisine gönderilemedi."
        val satir = kural.onNode(hasText(metin), useUnmergedTree = true).getBoundsInRoot()
        assertTrue("metin tek satır olmalı: ${satir.height}", satir.height < 30.dp)
        val govde = kural.onNode(hasText(metin).and(hasClickAction())).getBoundsInRoot()
        assertTrue("gövdenin dokunma hedefi ${govde.height}", govde.height >= 48.dp)
        kural.onNode(hasText(metin).and(hasClickAction())).performClick()
        kural.waitForIdle()
        kural.onNode(hasText("Düzelt").and(hasAnyAncestor(isDialog()))).assertExists()
    }

    /** Bugün'ün gönderilemeyenler penceresindeki "Düzelt" Sahne formunu açar (eski kayıt ekranını değil); gönderince düzelir. */
    @Test
    fun bugundenRetDuzeltFormuAcar() {
        retKur()
        ac()
        kural.onNodeWithText("Gör").performClick()
        kural.waitForIdle()
        kural.onNode(hasText("Düzelt").and(hasAnyAncestor(isDialog()))).performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle.retDuzelt("i1"), gezgin.ust)
        kural.onNodeWithText("Eren servisine gönderilemedi", substring = true).assertExists()
        assertEquals("Fatura öde", baslikAlaniMetni())
        kural.onNodeWithText("Düzelt ve gönder").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Sekme.BUGUN, gezgin.ust)
        assertTrue(sahte.ret.isEmpty())
        assertEquals("Fatura öde", sahte.kayitlar.getValue("r").baslik)
        assertEquals(FormIstegi.Kip.RET, kaydedilenler.single().kip)
    }

    /** Ayrıntının ret kartındaki "Düzelt" de formu açar; dönünce kart gitmiştir. */
    @Test
    fun ayrintidanRetDuzeltFormuAcar() {
        retKur()
        ac(Hedef.Sekme.BUGUN, Hedef.Ayrinti("r"))
        kural.onNode(hasTestTag(AYRINTI_LISTESI)).performScrollToNode(hasText("Düzelt"))
        kural.onNodeWithText("Düzelt").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Duzenle.retDuzelt("i1"), gezgin.ust)
        kural.onNodeWithText("Düzelt ve gönder").performClick()
        kural.waitForIdle()
        assertEquals(Hedef.Ayrinti("r"), gezgin.ust)
        assertTrue(sahte.ret.isEmpty())
        assertTrue(kural.onAllNodes(hasText("Düzelt")).fetchSemanticsNodes().isEmpty())
        ayrintiBasligi("Fatura öde").assertIsDisplayed()
    }

    /**
     * Uçtan uca, gerçek Rust çekirdeğiyle (JNA), üretimdeki gibi tek arka iş parçacığı ve ana iş parçacığına geçişle:
     * Bugün'deki levha -> ayrıntı (not çekirdekten) -> Düzenle -> başlık -> Kaydet -> ayrıntı yeni başlıkla -> Kapat ->
     * Bugün'de yeni başlık. Değişiklik ekranlara çekirdeğin gözlemcisiyle gelir.
     */
    @Test
    fun gercekCekirdekleAyrintiFormAyrintiBugun() {
        val yol = gecici.newFile("sahne.sqlite3").absolutePath
        val arka = Executors.newSingleThreadExecutor()
        val ana = Handler(Looper.getMainLooper())
        Cekirdek.ac(yol, TestKimlik(), JavaZaman, TestAlarm()).use { ck ->
            val yuz = CekirdekYuzu.Gercek(ck)
            val dilim = ZoneId.systemDefault().id
            val bugun = LocalDate.now()
            val id = yuz.ekle(
                yuz.govdeyiHazirla(
                    KayitGovdesi(KayitTuru.GOREV, "Diş kontrolü", "Dolgu kontrolü", AjandaZamani.Gun(bugun.toString(), null, dilim, null), emptyList(), null),
                ),
            )
            val bd = BugunDeposu(
                yuz = { yuz }, saat = { ZonedDateTime.now() }, calistirici = arka, anaya = { f -> ana.post(f) },
                baglan = { g -> val no = ck.gozlemciEkle(g); { ck.gozlemciCikar(no) } },
            ).also { it.acilisOynadi = true; it.basla() }
            val form = FormDeposu({ yuz }, arka, { f -> ana.post(f) }, bd.tostKanali, geriAl = { bd.geriAl(it) })
            kural.setContent {
                SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                    gezgin = rememberGezgin()
                    SahneKok(bugun = bugun, gezgin = gezgin, bugunDeposu = bd, formDeposu = form)
                }
            }
            // `waitUntil` Robolectric'te ana iş parçacığının kuyruğunu (test iş parçacığının kendisi) boşaltmaz: arka iş
            // parçacığının `ana.post` ettiği sonuç (ör. formun "kaydedildi" geri çağrısı, ardından `gezgin.geri()`) ancak
            // bir eşitlemede (`waitForIdle`; düğüm sorguları da yapar) çalışır. Koşul eşitleyen sorguya varmadan kısa
            // devreyle yanlış dönerse sonuç hiç çalışmaz; bu yüzden her denemeden önce eşitlenir.
            fun bekle(kosul: () -> Boolean) = try {
                kural.waitUntil(20_000) {
                    kural.waitForIdle()
                    kosul()
                }
            } catch (e: Throwable) {
                // Neden beklenen gelmedi: yığın (zaman aşımı anında ve ağacı basan eşitlemeden sonra), çekirdekteki
                // başlık ve ekran ağacı.
                val ustOnce = gezgin.ust
                val agac = kural.onRoot(useUnmergedTree = false).printToString(maxDepth = 40)
                throw AssertionError(
                    "ust=$ustOnce (eşitlemeden sonra ${gezgin.ust}) baslik=${runCatching { yuz.kayit(id)?.kayit?.baslik }.getOrNull()}\n$agac",
                    e,
                )
            }
            fun var_(m: SemanticsMatcher) = kural.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

            bekle { var_(hasContentDescription("Diş kontrolü", substring = true).and(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))) }
            levha("Diş kontrolü").performClick()
            bekle { var_(hasText("Dolgu kontrolü")) }
            assertEquals(Hedef.Ayrinti(id, null), gezgin.ust)

            kural.onNodeWithContentDescription("Düzenle").performClick()
            bekle { var_(hasSetTextAction().and(hasContentDescription("Başlık"))) && baslikAlaniMetni() == "Diş kontrolü" }
            baslikAlani().performTextReplacement("Diş kontrolü (dolgu)")
            kural.onNodeWithText("Kaydet").performClick()
            bekle { gezgin.ust == Hedef.Ayrinti(id, null) && var_(hasText("Diş kontrolü (dolgu)").and(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))) }
            assertEquals("Diş kontrolü (dolgu)", yuz.kayit(id)!!.kayit.baslik)

            kural.onNodeWithContentDescription("Kapat").performClick()
            bekle { gezgin.ust == Hedef.Sekme.BUGUN && var_(hasContentDescription("Diş kontrolü (dolgu)", substring = true)) }

            bd.dur()
            arka.shutdown()
            assertTrue(arka.awaitTermination(10, TimeUnit.SECONDS))
        }
    }
}
