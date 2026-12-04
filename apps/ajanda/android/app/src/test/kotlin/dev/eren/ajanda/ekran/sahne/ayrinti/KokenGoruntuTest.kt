package dev.eren.ajanda.ekran.sahne.ayrinti

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import dev.eren.ajanda.cekirdek.AjandaAlani
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.ekran.Liste
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gor
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.bilesen.KompaktSatir
import dev.eren.ajanda.ekran.sahne.bilesen.Levha
import dev.eren.ajanda.ekran.sahne.bilesen.LevhaBoyu
import dev.eren.ajanda.ekran.sahne.bugun.GUN
import dev.eren.ajanda.ekran.sahne.bugun.Hemen
import dev.eren.ajanda.ekran.sahne.bugun.SIMDI
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_KOKEN
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_KOKEN_GERI_AL
import dev.eren.ajanda.ekran.sahne.ekranlar.AYRINTI_LISTESI
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiEkrani
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.veri.AyrintiDeposu
import dev.eren.ajanda.ekran.sahne.veri.AyrintiGecmisi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiKurucu
import dev.eren.ajanda.ekran.sahne.veri.DepoOrtami
import dev.eren.ajanda.ekran.sahne.veri.KayitKurucu
import dev.eren.ajanda.ekran.sahne.veri.KokenGeriAlma
import dev.eren.ajanda.ekran.sahne.veri.KokenNotu
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import dev.eren.ajanda.gozlem.GeriAlmaDurumu
import dev.eren.ajanda.gozlem.GeriAlmaSonucu
import dev.eren.ajanda.gozlem.OtomatikMetni
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Kendiliğinden eklenen kaydın tanınması (EZBER.md §4.6 adım 3–4; Z7): kartın "bildirimden" Kalam notu (var, "Geçti"
 * gibi durum işaretine yer verir, ilk düzenlemede ve 7 gün sonra düşer) ve Ayrıntı'daki Köken satırı ("Geri al";
 * değiştirilmiş kayıtta önce soru). Sahte çekirdek ve sahte geri alma; an 12 Mart 2026 14:20. Açık ve koyu.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "dev.eren.ajanda.ekran.sahne.ayrinti.KokenGoruntuTest"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = KokenGoruntuTest.UZUN)
class KokenGoruntuTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val simdiMs = SIMDI.toInstant().toEpochMilli()
    private val saatOnce = simdiMs - 3_600_000L
    private fun oto(id: String = "b1", olusturma: Long = saatOnce) =
        kayit(id, "Kurgu Arkadaş ile yemek", an(GUN.toString(), "20:00"), tur = KayitTuru.RANDEVU, yol = KaynakYolu.BILDIRIM, olusturma = olusturma,
            aciklama = "Bildirimden eklendi · Örnek Mesaj · Kurgu Arkadaş · 09:41")

    private val gonderim = Liste.Gonderim.hesapla(false, null)
    private fun kart(k: dev.eren.ajanda.cekirdek.AjandaKaydi, hal: LevhaHali = LevhaHali.ACIK, gecti: Boolean = false) =
        KayitKurucu.kur(gor(k), k.kayitId, "20:00", hal, gecti, null, gonderim, null, simdiMs = simdiMs)

    // ---- kartın notu (saf) ----------------------------------------------------------------------------------------

    @Test
    fun notVarDuserVeDurumNotunaYerVerir() {
        val k = kart(oto())
        assertTrue(k.bildirimden)
        assertFalse("bildirimden doğan kayıt asistanın değil", k.asistan)
        assertTrue(k.aciklama.endsWith(", " + KokenNotu.OKUNUS))
        assertEquals(KokenNotu.NOT, k.elNotu(null))
        // Kart başına tek not: "Geçti" kazanır.
        assertNull(k.elNotu("Geçti"))
        // İlk düzenlemeden sonra düşer.
        assertFalse(kart(oto().copy(elleAlanlar = listOf(AjandaAlani.BASLIK))).bildirimden)
        // 7 gün sonra düşer (bir an önce hâlâ var).
        assertTrue(kart(oto(olusturma = simdiMs - KokenNotu.OMUR_MS + 1)).bildirimden)
        assertFalse(kart(oto(olusturma = simdiMs - KokenNotu.OMUR_MS)).bildirimden)
        // Tamamlanmış, taslak, silinmiş ya da elle eklenmiş kayıtta yok; saat verilmezse (ayrıntı kapağı) yok.
        assertFalse(kart(oto().copy(durum = KayitDurumu.TAMAM), LevhaHali.BITTI).bildirimden)
        assertFalse(kart(oto().copy(taslak = true), LevhaHali.TASLAK).bildirimden)
        assertFalse(kart(kayit("e1", yol = KaynakYolu.ELLE, olusturma = saatOnce)).bildirimden)
        assertFalse(KayitKurucu.kur(gor(oto()), "b1", null, LevhaHali.ACIK, false, null, gonderim, null).bildirimden)
        // Eski servise düşürülmüş hâli (arka_plan, oturum "bildirim") de kendiliğinden eklenmiştir.
        val dusuk = oto().let { it.copy(kaynak = it.kaynak.copy(yol = KaynakYolu.ARKA_PLAN, oturumId = "bildirim")) }
        assertTrue(kart(dusuk).bildirimden)
    }

    private fun kartlar(koyu: Boolean = false) {
        val acik = kart(oto())
        val gecmis = kart(oto("b2"), gecti = true)
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                Box(Modifier.fillMaxSize().background(Sahne.renk.zemin)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (k in listOf(acik, gecmis)) {
                                val isaret = if (k.gecti) "Geçti" else null
                                Levha(
                                    k.baslik, k.zaman, LevhaRengi.KUM, LevhaBoyu.KARE, onAc = {}, cizim = null,
                                    modifier = Modifier.width(170.dp), isaret = isaret, elNotu = k.elNotu(isaret), aciklama = k.aciklama,
                                )
                            }
                        }
                        Levha(acik.baslik, acik.zaman, LevhaRengi.GOK, LevhaBoyu.SERIT, onAc = {}, cizim = null, elNotu = acik.elNotu(null), aciklama = acik.aciklama)
                        KompaktSatir(acik.baslik, acik.zaman, LevhaRengi.KUM, null, tamam = false, onAc = {}, onTamamla = {}, elNotu = acik.elNotu(null), aciklama = acik.aciklama)
                    }
                }
            }
        }
        kural.waitForIdle()
    }

    @Test
    fun kartNotuGoruntusu() {
        kartlar()
        // Üç kartta not, "Geçti"li kartta yok (yerine işaret).
        kural.onAllNodesWithText(KokenNotu.NOT, useUnmergedTree = true).assertCountEquals(3)
        kural.onAllNodesWithText("Geçti", useUnmergedTree = true).assertCountEquals(1)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/kart_bildirimden.png")
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun kartNotuGoruntusuKoyu() {
        kartlar(koyu = true)
        kural.onRoot().captureRoboImage("src/test/screenshots/sahne/kart_bildirimden_koyu.png")
    }

    // ---- Ayrıntı'daki Köken satırı --------------------------------------------------------------------------------

    @Test
    fun kokenModeli() {
        val m = AyrintiKurucu.kur("b1", null, gor(oto()), true, null, null, SIMDI, gonderim, emptyList(), AyrintiGecmisi())
        val e = m.ekleyen!!
        assertTrue(e.koken)
        assertEquals(KokenNotu.METIN, e.metin)
        // Düzenlenmiş kayıtta da Köken kalır (not düşer, satır kalır).
        val d = AyrintiKurucu.kur("b1", null, gor(oto().copy(elleAlanlar = listOf(AjandaAlani.BASLIK))), true, null, null, SIMDI, gonderim, emptyList(), AyrintiGecmisi())
        assertTrue(d.ekleyen!!.koken)
        val elle = AyrintiKurucu.kur("e1", null, gor(kayit("e1")), true, null, null, SIMDI, gonderim, emptyList(), AyrintiGecmisi())
        assertFalse(elle.ekleyen!!.koken)
    }

    private val c = AyrintiCekirdegi()
    private lateinit var kanal: TostKanali
    private var kapandi = 0
    private val cagrilar = mutableListOf<Pair<String, Boolean>>()

    /** Motorun kuralı: değiştirilmiş (elle alan ya da durum) kayıt zorlanmadan geri alınmaz. */
    private val geriAlma = KokenGeriAlma { id, zorla ->
        cagrilar += id to zorla
        val k = c.kaydi(id)
        if (!zorla && (k.elleAlanlar.isNotEmpty() || k.durum != KayitDurumu.ACIK)) {
            GeriAlmaSonucu(GeriAlmaDurumu.DEGISTIRILMIS, baslik = k.baslik)
        } else {
            c.sil(id)
            GeriAlmaSonucu(GeriAlmaDurumu.GERI_ALINDI, baslik = k.baslik)
        }
    }

    private fun ayrinti(id: String, koyu: Boolean = false) {
        kanal = TostKanali { simdiMs }
        val ortam = DepoOrtami({ c }, { SIMDI }, Hemen, { it() }, kanal, { false }, {}, geriAlma)
        val depo = AyrintiDeposu(ortam)
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Azaltilmis) {
                AyrintiEkrani(id, null, onKapat = { kapandi++ }, depo = depo)
            }
        }
        kural.waitForIdle()
        kural.onNode(hasTestTag(AYRINTI_LISTESI)).performScrollToNode(hasTestTag(AYRINTI_KOKEN))
        kural.waitForIdle()
    }

    @Test
    fun kokenSatiriGeriAlir() {
        c.ekle(oto())
        ayrinti("b1")
        kural.onNodeWithText(KokenNotu.BASLIK).assertExists()
        kural.onNodeWithText(KokenNotu.METIN).assertExists()
        kural.onNodeWithTag(AYRINTI_KOKEN).captureRoboImage("src/test/screenshots/sahne/ayrinti_koken.png")
        kural.onNodeWithTag(AYRINTI_KOKEN_GERI_AL).performClick()
        kural.waitForIdle()
        assertEquals(listOf("b1" to false), cagrilar)
        assertTrue(c.kaydi("b1").silindi)
        assertEquals(1, kapandi)
        assertEquals(KokenNotu.geriAlindi("Kurgu Arkadaş ile yemek"), kanal.tost.value?.mesaj)
    }

    @Config(qualifiers = UZUN_KOYU)
    @Test
    fun kokenSatiriKoyu() {
        c.ekle(oto())
        ayrinti("b1", koyu = true)
        kural.onNodeWithTag(AYRINTI_KOKEN).captureRoboImage("src/test/screenshots/sahne/ayrinti_koken_koyu.png")
    }

    /** Değiştirilmiş kayıt: önce soru; "Vazgeç" dokunmaz, "Kaldır" zorla geri alır ve kapatır. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun degistirilmisKayitOnceSorar() {
        c.ekle(oto().copy(elleAlanlar = listOf(AjandaAlani.BASLIK)))
        ayrinti("b1")
        kural.onNodeWithTag(AYRINTI_KOKEN_GERI_AL).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(OtomatikMetni.DEGISTIRMISTIN).assertExists()
        captureScreenRoboImage("src/test/screenshots/sahne/ayrinti_koken_soru.png")
        kural.onNodeWithText("Vazgeç").performClick()
        kural.waitForIdle()
        kural.onAllNodesWithText(OtomatikMetni.DEGISTIRMISTIN).assertCountEquals(0)
        assertFalse(c.kaydi("b1").silindi)
        assertEquals(0, kapandi)
        kural.onNodeWithTag(AYRINTI_KOKEN_GERI_AL).performClick()
        kural.waitForIdle()
        kural.onNodeWithText(KokenNotu.KALDIR).performClick()
        kural.waitForIdle()
        assertEquals(listOf("b1" to false, "b1" to false, "b1" to true), cagrilar)
        assertTrue(c.kaydi("b1").silindi)
        assertEquals(1, kapandi)
    }

    /** Elle eklenen kayıtta Köken yok ("Ekleyen" kalır), geri alma sunulmaz. */
    @Test
    fun elleEklenendeKokenYok() {
        c.ekle(kayit("e1", "Elle yazılan", an(GUN.toString(), "18:00")))
        kanal = TostKanali { simdiMs }
        val depo = AyrintiDeposu(DepoOrtami({ c }, { SIMDI }, Hemen, { it() }, kanal, { false }, {}, geriAlma))
        kural.setContent { SahneTema(hareket = SahneHareket.Azaltilmis) { AyrintiEkrani("e1", null, onKapat = {}, depo = depo) } }
        kural.waitForIdle()
        kural.onAllNodesWithTag(AYRINTI_KOKEN).assertCountEquals(0)
        kural.onAllNodesWithTag(AYRINTI_KOKEN_GERI_AL).assertCountEquals(0)
    }

    companion object {
        const val UZUN = "w390dp-h1400dp-port-xhdpi"
        const val UZUN_KOYU = "w390dp-h1400dp-port-night-xhdpi"
    }
}
