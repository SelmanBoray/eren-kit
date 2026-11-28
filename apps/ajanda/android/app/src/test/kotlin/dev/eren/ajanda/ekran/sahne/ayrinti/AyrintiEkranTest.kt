package dev.eren.ajanda.ekran.sahne.ayrinti

import android.graphics.Bitmap
import dev.eren.ajanda.ek.DosyaEkDeposu
import dev.eren.ajanda.ek.EkDeposu
import dev.eren.ajanda.ek.EkGorselDurumAnahtari
import java.io.ByteArrayOutputStream
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import dev.eren.ajanda.cekirdek.AjandaBaglanti
import dev.eren.ajanda.cekirdek.AjandaEki
import dev.eren.ajanda.cekirdek.AjandaVaris
import dev.eren.ajanda.cekirdek.BaglantiAsamasi
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitGovdesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.gunSonra
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_LISTESI
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiBayraklari
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiEkrani
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDeposu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiKurucu
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Ayrıntı ekranının etkileşimleri sahte çekirdekle: eylem düğmeleri gerçekten çekirdeği değiştirir ve tostla geri
 * alınır, "Bitti" köpükten sonra kapanır, G2 (seride Bitti yok, örnekte var), taslak, eki bu cihazda olmayan
 * fotoğraf ve büyütme, bayraklar (kapalıyken düğme yok), ret girdisi, geçmiş, aşağı çekerek kapatma, "hareketi
 * azalt" ve TalkBack anlamları.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class AyrintiEkranTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val c = AyrintiCekirdegi()
    private lateinit var depo: AyrintiDeposu
    private lateinit var kanal: TostKanali
    private var kapandi = 0
    private var duzenlenen: String? = null
    private var duzeltilen: String? = null
    private var atildi = 0
    private var bayraklar by mutableStateOf(AyrintiBayraklari())
    private var ornek by mutableStateOf<LocalDate?>(null)
    private val liste get() = kural.onNode(hasTestTag(AYRINTI_LISTESI))

    private fun ek(id: String) = AjandaEki(id, "image/jpeg", 1000, 1600, 1200, "o_$id", false, 1_000)

    private fun ciz(id: String, hareket: SahneHareket = SahneHareket.Tam, saatDursun: Boolean = false) {
        val (d, k) = ayrintiDeposu(c)
        depo = d
        kanal = k
        if (saatDursun) kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = hareket) {
                AyrintiEkrani(
                    id, ornek, onKapat = { kapandi++ }, depo = d,
                    onDuzenle = { duzenlenen = it }, onRetDuzelt = { duzeltilen = it },
                    bayraklar = bayraklar, onErtelenenAt = { atildi++ },
                )
            }
        }
        kural.waitForIdle()
        // Saat dururken model (çekirdekten okunan) bir sonraki karede çizilir.
        if (saatDursun) kural.mainClock.advanceTimeBy(48)
    }

    @Test
    fun bittiTamamlarKopukSonraKapanir() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k", saatDursun = true)
        kural.onNodeWithText("Bitti").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(KayitDurumu.TAMAM, c.kaydi("k").durum)
        assertEquals("köpük patlarken açık kalır", 0, kapandi)
        kural.mainClock.advanceTimeBy(600)
        assertEquals(1, kapandi)
        // Kapanırken ikinci dokunuş bir şey değiştirmez.
        kural.onNodeWithText("Bitti, geri al").performClick()
        kural.mainClock.advanceTimeBy(600)
        assertEquals(KayitDurumu.TAMAM, c.kaydi("k").durum)
        kural.mainClock.autoAdvance = true
    }

    /** G1: "Kapat"a çift dokunma bir kez kapatır (çağıranın gezinmesi alttakini de kapatırdı). */
    @Test
    fun kapatCiftDokunuldaBirKezKapatir() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k", saatDursun = true)
        kural.onNodeWithContentDescription("Kapat").performClick()
        kural.mainClock.advanceTimeByFrame()
        kural.onNodeWithContentDescription("Kapat").performClick()
        kural.mainClock.advanceTimeBy(600)
        assertEquals(1, kapandi)
        kural.mainClock.autoAdvance = true
    }

    /** G1: "Bitti"den sonra 520 ms dolmadan "Kapat" ya da aşağı çekme: ekran bir kez kapanır, gecikmeli kapanış ikinci kez değil. */
    @Test
    fun bittidenSonraKapatBirKezKapatir() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k", saatDursun = true)
        kural.onNodeWithText("Bitti").performClick()
        kural.mainClock.advanceTimeByFrame()
        kural.onNodeWithContentDescription("Kapat").performClick()
        kural.mainClock.advanceTimeByFrame()
        assertEquals(1, kapandi)
        liste.performTouchInput { swipeDown(startY = centerY * 0.4f, endY = centerY * 1.6f, durationMillis = 150) }
        kural.mainClock.advanceTimeBy(1_000)
        assertEquals(KayitDurumu.TAMAM, c.kaydi("k").durum)
        assertEquals(1, kapandi)
        kural.mainClock.autoAdvance = true
    }

    @Test
    fun hareketAzaltilincaHerSeyAninda() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")).copy(v3 = V3Alanlari(ekler = listOf(ek("e1")))))
        ciz("k", hareket = SahneHareket.Azaltilmis, saatDursun = true)
        liste.performScrollToNode(hasContentDescription("Fotoğraf 1 / 1"))
        kural.onNodeWithContentDescription("Fotoğraf 1 / 1").performClick()
        kural.mainClock.advanceTimeBy(50)
        kural.onNodeWithContentDescription("Fotoğrafı kapat").performClick()
        kural.mainClock.advanceTimeBy(50)
        kural.onAllNodesWithContentDescription("Fotoğrafı kapat").assertCountEquals(0)
        kural.onNodeWithText("Bitti").performClick()
        // Köpük ve 520 ms bekleme yok: hemen kapanır (§6, 5.10).
        assertEquals(1, kapandi)
        kural.mainClock.autoAdvance = true
    }

    @Test
    fun ekBuCihazdaDegilVeBuyutulur() {
        c.ekle(kayit("k", "Araba yıkama", an(GUN.toString(), "16:00")).copy(v3 = V3Alanlari(simge = "araba", ekler = listOf(ek("e1"), ek("e2")))))
        ciz("k")
        liste.performScrollToNode(hasContentDescription("Fotoğraf 1 / 2"))
        // Gerçek ek görseli (fotoğraf hattı): dosyaya arka planda bakar, bulamayınca "bu cihazda değil" yer tutucusu.
        kural.waitUntil(10_000) { ekDurumundaki("yok") > 0 }
        kural.onNodeWithContentDescription("Fotoğraf 1 / 2").performClick()
        kural.waitUntil(10_000) {
            kural.onAllNodesWithContentDescription("Fotoğraf 1 / 2, bu cihazda değil", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        kural.onNodeWithText("1 / 2").assertExists()
        kural.onNodeWithContentDescription("Fotoğrafı kapat").performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText("1 / 2").assertCountEquals(0)
        assertEquals(0, kapandi)
    }

    /** G2: seri ayrıntıdan kapatılamaz; aynı kayıt bir örnekle açılınca "Bitti" o günü kapatır. */
    @Test
    fun g2SerideBittiYokOrnekteVar() {
        c.ekle(kayit("d", "Ders", an(gunSonra(-2), "22:00", sure = 240)).copy(tekrar = Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null)))
        ciz("d")
        kural.onAllNodesWithText("Bitti").assertCountEquals(0)
        kural.onNodeWithText(AyrintiKurucu.SERI_UYARISI).assertExists()
        ornek = GUN
        kural.waitForIdle()
        kural.onNodeWithText(AyrintiKurucu.SERI_UYARISI).assertDoesNotExist()
        kural.onNodeWithText("Bugün, 22:00–02:00 · her gün").assertExists()
        kural.onNodeWithText("Bitti").performClick()
        kural.waitForIdle()
        assertTrue("durum:d:TAMAM:$GUN" in c.cagrilar)
        assertEquals(KayitDurumu.ACIK, c.kaydi("d").durum)
    }

    @Test
    fun taslakOnaylanirYaDaVazgecilir() {
        c.ekle(kayit("t", "Eczaneden ilaç al", gun(GUN.toString()), taslak = true))
        ciz("t")
        kural.onAllNodesWithText("Bitti").assertCountEquals(0)
        kural.onNodeWithText("Asistan önerisi").assertExists()
        kural.onNodeWithText("Onayla").performClick()
        kural.waitForIdle()
        assertFalse(c.kaydi("t").taslak)
        kural.onNodeWithText("Bitti").assertExists()
        assertEquals(0, kapandi)
    }

    @Test
    fun vazgecKapatirTostlaGeriAlinir() {
        c.ekle(kayit("t", "Eczaneden ilaç al", gun(GUN.toString()), taslak = true))
        ciz("t")
        kural.onNodeWithText("Vazgeç").performClick()
        kural.waitForIdle()
        assertEquals(1, kapandi)
        assertTrue(c.kaydi("t").silindi)
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertFalse(c.kaydi("t").silindi)
    }

    @Test
    fun silVeIptalTostlaGeriAlinir() {
        c.ekle(kayit("s", "Kargo teslimi", gun(GUN.toString())))
        ciz("s")
        liste.performScrollToNode(hasText("İptal et"))
        // Liste düğümü görünene dek kaydırır; düğüm alttaki "Bitti" düğmesinin altında kalabilir (yazı ölçüsüne bağlı): koordinatla değil eylemle bas.
        kural.onNodeWithText("İptal et").performSemanticsAction(SemanticsActions.OnClick)
        kural.waitForIdle()
        assertEquals(KayitDurumu.IPTAL, c.kaydi("s").durum)
        assertEquals(1, kapandi)
        assertEquals("İptal edildi: Kargo teslimi", kanal.tost.value!!.mesaj)
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertEquals(KayitDurumu.ACIK, c.kaydi("s").durum)
    }

    @Test
    fun silTostlaGeriAlinir() {
        c.ekle(kayit("s", "Kargo teslimi", gun(GUN.toString())))
        ciz("s")
        liste.performScrollToNode(hasText("Sil"))
        kural.onNodeWithText("Sil").performSemanticsAction(SemanticsActions.OnClick)
        kural.waitForIdle()
        assertTrue(c.kaydi("s").silindi)
        assertEquals(1, kapandi)
        kural.onNodeWithText("Geri al").performClick()
        kural.waitForIdle()
        assertFalse(c.kaydi("s").silindi)
    }

    @Test
    fun seriSilinmedenOnceSorulur() {
        c.ekle(kayit("d", "Ders", an(gunSonra(-2), "10:00")).copy(tekrar = Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null)))
        ciz("d")
        liste.performScrollToNode(hasText("Seriyi sil"))
        kural.onNodeWithText("Seriyi sil").performClick()
        kural.waitForIdle()
        assertFalse("sormadan silinmez", c.kaydi("d").silindi)
        kural.onNode(hasText("Seriyi sil").and(hasAnyAncestor(isDialog()))).performClick()
        kural.waitForIdle()
        assertTrue(c.kaydi("d").silindi)
        assertEquals(1, kapandi)
    }

    @Test
    fun duzenleFormaGider() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k")
        kural.onNodeWithContentDescription("Düzenle").performClick()
        assertEquals("k", duzenlenen)
    }

    /** Bayraklar kapalıyken v3 yazan ve bağlanmamış düğmeler yok; açılınca tasarım görünür. */
    @Test
    fun bayrakArkasindakilerKapaliyken() {
        c.ekle(kayit("e", "Arabayı yıkat", an(GUN.toString(), "16:00")).copy(v3 = V3Alanlari(ekler = listOf(ek("e1")))))
        c.sahte.ertelenenler += "e"
        ciz("e")
        liste.performScrollToNode(hasText("Servis güncellenince eşitlenecek"))
        kural.onAllNodesWithText("Bekleyen değişikliği at").assertCountEquals(0)
        kural.onAllNodesWithText("Çizim").assertCountEquals(0)
        kural.onAllNodesWithText("Fotoğraf ekle").assertCountEquals(0)

        bayraklar = AyrintiBayraklari(kapakDegistir = true, fotografEkle = true, ertelenenAt = true)
        kural.waitForIdle()
        kural.onNodeWithText("Bekleyen değişikliği at").performClick()
        kural.waitForIdle()
        assertEquals("önce sorar", 0, atildi)
        kural.onNode(hasText("At").and(hasAnyAncestor(isDialog()))).performClick()
        kural.waitForIdle()
        assertEquals(1, atildi)
        liste.performScrollToNode(hasText("Fotoğraf ekle"))
        kural.onNodeWithText("Fotoğraf ekle").assertExists()
        liste.performScrollToNode(hasText("Çizim"))
        kural.onNodeWithText("Fotoğraf").performClick()
        kural.waitForIdle()
        // Seçilen fotoğrafın dosyası bu cihazda yok: kapak çizimde kalır ("bu cihazda değil" kapağı yok).
        kural.onAllNodesWithContentDescription("Kapak fotoğrafı", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }

    /**
     * Kapak fotoğrafının dosyası bu cihazda yoksa kapak kaydın çizimidir (gri "bu cihazda değil" kapağı yok); dosya
     * gelince (eşitleme, geri yükleme) fotoğraf çizimin üstünden belirir. Dosyaya arka planda bakılır.
     */
    @Test
    fun kapakFotografiBuCihazdaYoksaCizimGelinceFotograf() {
        val ekler = EkDeposu.al(kural.activity)
        ekler.sil("e_kapak")
        c.ekle(kayit("k", "Araba yıkama", an(GUN.toString(), "16:00")).copy(v3 = V3Alanlari(simge = "araba", ekler = listOf(ek("e_kapak").copy(kapak = true)))))
        ciz("k")
        // Dosya yokken: kapakta fotoğraf yok, çizim etiketi yok; galeride ek "bu cihazda değil".
        kural.waitUntil(10_000) { ekDurumundaki("yok") > 0 }
        kural.onAllNodesWithContentDescription("Kapak fotoğrafı", substring = true, useUnmergedTree = true).assertCountEquals(0)

        val veri = ByteArrayOutputStream().also { o ->
            Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4A90D9.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, o)
        }.toByteArray()
        ekler.yerlestir("e_kapak", veri, DosyaEkDeposu.sha256(veri))
        kural.waitUntil(10_000) {
            kural.onAllNodesWithContentDescription("Kapak fotoğrafı", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        ekler.sil("e_kapak")
    }

    private fun ekDurumundaki(ad: String) =
        kural.onAllNodes(SemanticsMatcher.expectValue(EkGorselDurumAnahtari, ad), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun retGirdisiDuzeltilirYaDaAtilir() {
        c.ekle(kayit("r", "Fatura", gun(GUN.toString())))
        val govde = KayitGovdesi(KayitTuru.GOREV, "Fatura", null, null, emptyList(), null)
        c.sahte.ret += RetGirdisi("i1", "r", IslemTuru.GUNCELLE, KuyrukRetNedeni.IC_HATA, govde, 0)
        ciz("r")
        liste.performScrollToNode(hasText("Düzenleme Eren servisine gönderilemedi"))
        kural.onNodeWithText("Düzelt").performClick()
        assertEquals("i1", duzeltilen)
        kural.onNodeWithText("At").performClick()
        kural.waitForIdle()
        kural.onNode(hasText("At").and(hasAnyAncestor(isDialog()))).performClick()
        kural.waitForIdle()
        assertTrue(c.sahte.ret.isEmpty())
        kural.onAllNodesWithText("Düzenleme Eren servisine gönderilemedi").assertCountEquals(0)
    }

    @Test
    fun gecmisBagliDegilkenNedeniniSoyler() {
        c.ekle(kayit("g", "Fatura", gun(GUN.toString())))
        c.asama = BaglantiAsamasi.KOPUK
        ciz("g")
        liste.performScrollToNode(hasText("Geçmişi göster"))
        kural.onNodeWithText("Geçmişi göster").performClick()
        kural.waitForIdle()
        liste.performScrollToNode(hasText(AyrintiKurucu.GECMIS_UYARISI))
        kural.onNodeWithText(AyrintiKurucu.GECMIS_UYARISI).assertExists()
    }

    @Test
    fun asagiCekerekKapanir() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k")
        liste.performTouchInput { swipeDown(startY = centerY * 0.4f, endY = centerY * 1.6f, durationMillis = 150) }
        kural.waitForIdle()
        assertEquals(1, kapandi)
    }

    @Test
    fun kisaCekisGeriYaylanir() {
        c.ekle(kayit("k", "Kahve molası", an(GUN.toString(), "15:30")))
        ciz("k")
        liste.performTouchInput { swipeDown(startY = centerY * 0.4f, endY = centerY * 0.4f + 60f, durationMillis = 1500) }
        kural.waitForIdle()
        assertEquals(0, kapandi)
    }

    /** TalkBack: pencere başlığı, başlık önce okunur, düğmelerin adı ve rolü, fotoğraf ve bağlantının okunuşu. */
    @Test
    fun talkBackAnlamlari() {
        c.ekle(
            kayit("v", "Vardiya", an(GUN.toString(), "13:00", sure = 480), durum = KayitDurumu.TAMAM).copy(
                v3 = V3Alanlari(
                    bolge = "İş yeri",
                    varis = AjandaVaris(null, cikista = false),
                    baglantilar = listOf(AjandaBaglanti("https://maps.google.com/?q=is", "İş yeri girişi")),
                    ekler = listOf(ek("e1"), ek("e2")),
                ),
            ),
        )
        ciz("v")
        kural.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Kayıt ayrıntısı")).assertExists()
        val baslik = kural.onNode(hasText("Vardiya").and(isHeading()))
        assertEquals(-1f, baslik.fetchSemanticsNode().config[SemanticsProperties.TraversalIndex])
        kural.onNodeWithText("Tamamlandı").assertExists()
        kural.onNodeWithContentDescription("Kapat").assertHasClickAction()
        kural.onNodeWithText("Bitti, geri al").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        liste.performScrollToNode(hasContentDescription("İş yeri bölgesi, varınca hatırlatır"))
        liste.performScrollToNode(hasContentDescription("Fotoğraf 2 / 2"))
        val foto = kural.onNodeWithContentDescription("Fotoğraf 2 / 2").fetchSemanticsNode().config
        assertEquals(Role.Button, foto[SemanticsProperties.Role])
        assertEquals("Büyüt", foto[SemanticsActions.OnClick].label)
        liste.performScrollToNode(hasContentDescription("İş yeri girişi, harita, maps.google.com"))
        kural.onNodeWithContentDescription("İş yeri girişi, harita, maps.google.com").assertHasClickAction()
        liste.performScrollToNode(hasText("Varınca"))
    }
}
