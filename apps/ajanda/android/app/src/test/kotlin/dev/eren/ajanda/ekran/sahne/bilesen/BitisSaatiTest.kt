package dev.eren.ajanda.ekran.sahne.bilesen

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.SahneKok
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bugun.BugunCekirdegi
import dev.eren.ajanda.ekran.sahne.bugun.DILIM
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.sahteDepo
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaIsi
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Biten hap'ının el yazısı saati (KULIS.md §14.4): yalnız güvenilir saat yazılır.
 *
 * - [BitisSaatleri.halkadan]: Kulis'in bugün **kesin** gördüğü bitiş "14:28" olur; tahmini an, anı bilinmeyen bitiş,
 *   bitmemiş iş ve başka günün halkası saat vermez. [BitisSaatleri.bul]: bitmemiş ve iptal edilmiş kayda saat yok.
 * - [BitenHapi]: saat verilince Kalam metni ve "tamamlandı, saat 14:28"; verilmeyince eskisi gibi saatsiz.
 * - [rememberBitisSaatleri]: taban mini halkadır (okuma yok); yeni biten iş görülünce bir kez daha okunur; listenin ilk
 *   gelişi okuma başlatmaz; okuma atarsa eldeki kalır; mini halka yenilenince ek okuma bırakılır.
 * - Uçtan uca (Sahne kökü, Tarihsizler): motorun kesin gördüğü bitişin saati hap'ta, motorun bilmediği bitiş saatsiz.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.bilesen.BitisSaatiTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class BitisSaatiTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun halka(vararg isler: HalkaIsi, tarih: java.time.LocalDate = GUN) =
        HalkaGunu(tarih = tarih, dilim = DILIM, simdiDk = 15.0 * 60, isler = isler.toList())

    private fun biten(id: String, hal: LevhaHali = LevhaHali.BITTI, iptal: Boolean = false, ornek: String? = null) = BugunKaydi(
        anahtar = id, kayitId = id, baslik = id, zaman = null, renk = LevhaRengi.KUM, cizim = null, hal = hal,
        iptal = iptal, ornekTarihi = ornek,
    )

    private val DK_14_28 = 14.0 * 60 + 28

    // ---------------------------------------------------------------------------------------------
    // Saf: hangi bitiş saat verir
    // ---------------------------------------------------------------------------------------------

    @Test
    fun yalnizBugunKesinGorulenBitisSaatVerir() {
        val s = BitisSaatleri.halkadan(
            halka(
                HalkaIsi("kesin", "Kesin", bitisDk = DK_14_28 + 0.9, kesin = true),
                HalkaIsi("tahmini", "Tahmini", bitisDk = 600.0, kesin = false),
                HalkaIsi("ansiz", "Ansız", bitisDk = null, kesin = false, bitti = true),
                HalkaIsi("acik", "Açık plan", bitisDk = null, planDk = 990.0, bitti = false),
                HalkaIsi("sabah", "Sabah", bitisDk = 8.0 * 60 + 5, kesin = true),
                HalkaIsi("gun-disi", "Gün dışı", bitisDk = -12.0, kesin = true),
            ),
            GUN,
        )
        // 14:28:54 saat gibi okunur: dakika yuvarlanmaz.
        assertEquals(mapOf("kesin" to "14:28", "sabah" to "08:05"), s.saatler)
        assertEquals("14:28", s.bul(biten("kesin")))
        assertNull("tahmini an yazılmaz", s.bul(biten("tahmini")))
        assertNull("anı bilinmeyen bitiş yazılmaz", s.bul(biten("ansiz")))
        assertNull("motorun bilmediği bitiş yazılmaz", s.bul(biten("yok")))
    }

    @Test
    fun baskaGununHalkasiVeBosHalkaSaatVermez() {
        val dun = halka(HalkaIsi("kesin", "Kesin", bitisDk = DK_14_28, kesin = true), tarih = GUN.minusDays(1))
        assertSame(BitisSaatleri.Yok, BitisSaatleri.halkadan(dun, GUN))
        assertSame(BitisSaatleri.Yok, BitisSaatleri.halkadan(null, GUN))
        assertSame(BitisSaatleri.Yok, BitisSaatleri.halkadan(halka(), GUN))
    }

    @Test
    fun bitmemisVeIptalKaydaSaatYokOrnekKimligiyleEslesir() {
        val s = BitisSaatleri(mapOf("a" to "14:28", "v@$GUN" to "08:05"))
        assertEquals("14:28", s.bul(biten("a")))
        assertNull("yeniden açılan iş", s.bul(biten("a", hal = LevhaHali.ACIK)))
        assertNull("iptal edilen iş", s.bul(biten("a", iptal = true)))
        assertEquals("tekrarın o günkü örneği", "08:05", s.bul(biten("v", ornek = GUN.toString())))
        assertNull("serinin başka örneği", s.bul(biten("v", ornek = GUN.minusDays(1).toString())))
        assertNull("örneksiz kayıt örneğin saatini almaz", s.bul(biten("v")))
    }

    // ---------------------------------------------------------------------------------------------
    // Hap
    // ---------------------------------------------------------------------------------------------

    private fun durum(ad: String) = kural.onNodeWithContentDescription(ad).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    @OptIn(ExperimentalLayoutApi::class)
    private fun haplar(koyu: Boolean = false) {
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin).sahneGreni().padding(16.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BitenHapi("Formu imzala", LevhaRengi.CAM, {}, saat = "09:12")
                        BitenHapi("Vitamin", LevhaRengi.GOK, {})
                        BitenHapi("Kahve molası", LevhaRengi.HARDAL, {}, saat = "14:28")
                        BitenHapi("Kargo teslimi", LevhaRengi.DOMATES, {}, iptal = true)
                        BitenHapi("Yıllık izin formunu insan kaynaklarına teslim et", LevhaRengi.KOBALT, {}, saat = "16:05")
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    @Test
    fun saatVarsaElYazisiylaYazilirYoksaHapSaatsiz() {
        haplar()
        kural.onNodeWithText("14:28", useUnmergedTree = true).assertExists()
        kural.onNodeWithText("09:12", useUnmergedTree = true).assertExists()
        assertEquals("tamamlandı, saat 14:28", durum("Kahve molası"))
        assertEquals("tamamlandı", durum("Vitamin"))
        assertEquals("iptal edildi", durum("Kargo teslimi"))
        // Saatsiz hap'ta adından başka metin yok.
        val vitamin = kural.onNodeWithContentDescription("Vitamin").fetchSemanticsNode()
        assertEquals(listOf("Vitamin"), vitamin.config[SemanticsProperties.Text].map { it.text })
        // Dar yerde ad kısalır, saat ekranda kalır.
        val uzun = kural.onNodeWithContentDescription("Yıllık izin formunu insan kaynaklarına teslim et").fetchSemanticsNode()
        val saat = kural.onNodeWithText("16:05", useUnmergedTree = true).fetchSemanticsNode()
        assertTrue("saat hap'ın içinde: ${saat.boundsInRoot} / ${uzun.boundsInRoot}", saat.boundsInRoot.right <= uzun.boundsInRoot.right && saat.size.width > 0)
        assertTrue("hap ekrana sığar", uzun.boundsInRoot.right <= kural.onRoot().fetchSemanticsNode().size.width)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/biten_hapi_saat_acik.png")
    }

    @Config(qualifiers = "+night")
    @Test
    fun koyuTemadaSaat() {
        haplar(koyu = true)
        kural.onNodeWithText("14:28", useUnmergedTree = true).assertExists()
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/biten_hapi_saat_koyu.png")
    }

    @Test
    fun iptalHapindaSaatDurumaGirmez() {
        kural.setContent { SahneTema(koyu = false) { BitenHapi("İptal", LevhaRengi.KUM, {}, iptal = true, saat = "10:00") } }
        assertEquals("iptal edildi", durum("İptal"))
    }

    // ---------------------------------------------------------------------------------------------
    // Saatlerin tazelenmesi
    // ---------------------------------------------------------------------------------------------

    private class Durum {
        var halka by mutableStateOf<HalkaGunu?>(null)
        var bitenler by mutableStateOf<List<Set<String>?>>(listOf(null))
        var okunacak: HalkaGunu? = null
        var hata = false
        var okuma = 0
        var sonuc = BitisSaatleri.Yok
    }

    private fun kur(d: Durum) {
        val oku: () -> HalkaGunu? = {
            d.okuma++
            if (d.hata) error("okunamadı")
            d.okunacak
        }
        kural.setContent {
            d.sonuc = rememberBitisSaatleri(oku, GUN, d.halka, d.bitenler, arkaPlan = EmptyCoroutineContext)
        }
        kural.waitForIdle()
    }

    /** Önce bekleyen durum değişikliği bileşime işlenir (bekleme ondan sonra başlar), sonra saat ilerler. */
    private fun bekle(ms: Long) {
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(ms)
        kural.waitForIdle()
    }

    @Test
    fun tabanMiniHalkadirIlkListeOkumaBaslatmaz() {
        val d = Durum()
        d.halka = halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true))
        kur(d)
        assertEquals(mapOf("a" to "14:28"), d.sonuc.saatler)
        d.bitenler = listOf(setOf("a"))
        bekle(5_000)
        assertEquals("ilk gelen liste okuma başlatmaz", 0, d.okuma)
        // Dakika yürür (halka kopyalanır, iş listesi aynı): saatler aynı kalır, okuma yok.
        d.halka = d.halka!!.copy(simdiDk = 15.0 * 60 + 1)
        bekle(5_000)
        assertEquals(mapOf("a" to "14:28"), d.sonuc.saatler)
        assertEquals(0, d.okuma)
    }

    @Test
    fun yeniBitenIsGorulunceHalkaBirKezDahaOkunur() {
        val d = Durum()
        d.halka = halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true))
        d.bitenler = listOf(setOf("a"))
        kur(d)
        d.okunacak = halka(
            HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true),
            HalkaIsi("b", "B", bitisDk = 15.0 * 60 + 2, kesin = true),
        )
        d.bitenler = listOf(setOf("a", "b"))
        kural.waitForIdle()
        assertEquals("motor yazana dek beklenir", 0, d.okuma)
        assertNull(d.sonuc.saatler["b"])
        bekle(BEKLEMELER_MS[0] + 50)
        assertEquals(1, d.okuma)
        assertEquals(mapOf("a" to "14:28", "b" to "15:02"), d.sonuc.saatler)
        bekle(10_000)
        assertEquals("saat geldi: ikinci deneme yok", 1, d.okuma)
    }

    @Test
    fun saatGelmediyseBirKezDahaDenenirSonraBirakilir() {
        val d = Durum()
        d.bitenler = listOf(emptySet())
        d.halka = halka()
        kur(d)
        // Motor bitişi kesin görmedi (tahmini): okuma saat vermez.
        d.okunacak = halka(HalkaIsi("b", "B", bitisDk = 15.0 * 60 + 2, kesin = false))
        d.bitenler = listOf(setOf("b"))
        bekle(BEKLEMELER_MS[0] + 50)
        assertEquals(1, d.okuma)
        bekle(BEKLEMELER_MS[1] + 50)
        assertEquals(2, d.okuma)
        bekle(60_000)
        assertEquals("iki denemeden sonra bırakılır", 2, d.okuma)
        assertSame("saat uydurulmaz", BitisSaatleri.Yok, d.sonuc)
    }

    @Test
    fun okumaAtarsaEldekiKalirMiniHalkaYenileninceEkOkumaBirakilir() {
        val d = Durum()
        d.halka = halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true))
        d.bitenler = listOf(setOf("a"), null)
        kur(d)
        d.hata = true
        d.bitenler = listOf(setOf("a", "b"), null)
        bekle(10_000)
        assertEquals(2, d.okuma)
        assertEquals("okunamayınca eldeki kalır", mapOf("a" to "14:28"), d.sonuc.saatler)

        // İkinci liste (başka sekme) ilk kez gelir: okuma yok. Sonra ona yeni iş girer: okunur.
        d.hata = false
        d.bitenler = listOf(setOf("a", "b"), setOf("x", "y"))
        bekle(10_000)
        assertEquals(2, d.okuma)
        d.okunacak = halka(HalkaIsi("z", "Z", bitisDk = 16.0 * 60, kesin = true))
        d.bitenler = listOf(setOf("a", "b"), setOf("x", "y", "z"))
        bekle(BEKLEMELER_MS[0] + 50)
        assertEquals(3, d.okuma)
        assertEquals("en son okunan bütün resim geçerlidir", mapOf("z" to "16:00"), d.sonuc.saatler)

        // Mini halka yeniden okundu (yeni iş listesi): ek okumanın yerini alır.
        d.halka = halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true), HalkaIsi("z", "Z", bitisDk = 16.0 * 60 + 1, kesin = true))
        kural.waitForIdle()
        assertEquals(mapOf("a" to "14:28", "z" to "16:01"), d.sonuc.saatler)
    }

    @Test
    fun tabanYokkenEkrandaBitenVarsaBirKezOkunur() {
        val d = Durum()
        d.okunacak = halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true))
        kur(d)
        bekle(5_000)
        assertEquals("biten yokken okunmaz", 0, d.okuma)
        d.bitenler = listOf(setOf("a"))
        bekle(BEKLEMELER_MS[0] + 50)
        assertEquals(1, d.okuma)
        assertEquals(mapOf("a" to "14:28"), d.sonuc.saatler)
        bekle(60_000)
        assertEquals(1, d.okuma)
    }

    @Test
    fun kulisYoksaSaatYok() {
        var s: BitisSaatleri? = null
        kural.setContent { s = rememberBitisSaatleri(null, GUN, halka(HalkaIsi("a", "A", bitisDk = DK_14_28, kesin = true)), listOf(setOf("a"))) }
        kural.waitForIdle()
        assertSame(BitisSaatleri.Yok, s)
    }

    // ---------------------------------------------------------------------------------------------
    // Uçtan uca: Sahne kökü, Tarihsizler, gözlem motoru
    // ---------------------------------------------------------------------------------------------

    @Test
    fun tarihsizlerdeMotorunKesinGorduguBitisSaatliBilmedigiSaatsiz() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val gorulen = motor.gun(GUN).halka.bitenIsler.first { it.kesin && it.anMs != null && '@' !in it.kimlik }
        val beklenen = Instant.ofEpochMilli(gorulen.anMs!!).atZone(DILIM).toLocalTime()
            .let { String.format(java.util.Locale.ROOT, "%02d:%02d", it.hour, it.minute) }
        val c = BugunCekirdegi()
        c.ekle(
            kayit(gorulen.kimlik, "Motorun gördüğü", durum = KayitDurumu.TAMAM),
            kayit("gorulmeyen", "Motorun görmediği", durum = KayitDurumu.TAMAM),
            kayit("acik", "Açık iş"),
        )
        val depo = sahteDepo(c).also { it.acilisOynadi = true; it.basla() }
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Azaltilmis) {
                SahneKok(
                    bugun = GUN, gezgin = rememberGezgin(Hedef.Sekme.TARIHSIZ), bugunDeposu = depo,
                    kulisKaynagi = MotorKulisKaynagi(motor, toplasin = false),
                )
            }
        }
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(BEKLEMELER_MS[0] + 50)
        val saatli = hasContentDescription("Motorun gördüğü", substring = true)
            .and(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "tamamlandı, saat $beklenen"))
        kural.waitUntil(10_000) { kural.onAllNodes(saatli).fetchSemanticsNodes().isNotEmpty() }
        kural.onNode(hasText(beklenen), useUnmergedTree = true).assertExists()
        val saatsiz = hasContentDescription("Motorun görmediği", substring = true)
            .and(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "tamamlandı"))
        kural.onNode(saatsiz).assertExists()
    }
}
