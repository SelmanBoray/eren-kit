package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.TercihliAcilisDefteri
import dev.eren.ajanda.ekran.sahne.kulis.notlar.GizliNotlar
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotMetni
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.notlar.SuflorunNotlari
import dev.eren.ajanda.ekran.sahne.kulis.notlar.notEtiketi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.DamgaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.LocalDamgaTitresimi
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorHesap
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorlarBolumu
import dev.eren.ajanda.ekran.sahne.kulis.rekor.TercihDamgaDefteri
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
 * "Kulis geçmişini sil"in bölümlerdeki yanı (§5.11), cihazdaki gerçek kayıtlarla: gizlenen not türleri, vurulmuş
 * damgalar ve açılış sayacı silinir; o sırada açık olan bölümler eski durumu göstermez ve sonradan yazdıklarında eski
 * kayıtları geri getirmez. Motorun kendi geçmişi motorun testlerindedir.
 */
@OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class GecmisiSilmeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private fun tercih(dosya: String) = context.getSharedPreferences(dosya, Context.MODE_PRIVATE)

    private val ilk = NotOrnekleri.ILK
    private val haftaSonu = NotOrnekleri.HAFTA_SONU
    private val rekor = RekorHesap.anahtar(RekorOrnekleri.bugununAdimi)
    private val eskiDamga = "rekor|EN_COK_BITEN|2026-03-02|9"

    private fun ilerle(ms: Long) {
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(ms)
        kural.mainClock.advanceTimeByFrame()
        kural.waitForIdle()
    }

    @Test
    fun acikBolumlerEskiDurumuGeriGetirmez() {
        // Silmeden önce: bir not türü gizli, eski bir damga vurulmuş, Kulis iki kez açılmış.
        tercih(GizliNotlar.DOSYA).edit().putStringSet(GizliNotlar.ANAHTAR, setOf(ilk.anahtar)).commit()
        TercihDamgaDefteri.al(context).isle(eskiDamga)
        var saat = 0L
        val acilis = TercihliAcilisDefteri(tercih(TercihliAcilisDefteri.DOSYA)) { saat }
        acilis.acildi()
        saat += 20 * 60_000L
        assertEquals(2, acilis.acildi().oturum)
        saat += 20 * 60_000L

        var titresim = 0
        var rekorlarAcik by mutableStateOf(true)
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                // Depo ve defter verilmez: bölümler cihazdakileri kullanır (uygulamadaki gibi).
                CompositionLocalProvider(LocalDamgaTitresimi provides DamgaTitresimi { titresim++ }) {
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                        if (rekorlarAcik) RekorlarBolumu(RekorOrnekleri.baglam())
                        SuflorunNotlari(NotOrnekleri.durum(ilk, haftaSonu), LocalDate.of(2026, 3, 12))
                    }
                }
            }
        }
        ilerle(1_500)
        kural.onAllNodesWithTag(notEtiketi(ilk.anahtar)).assertCountEquals(0)
        assertEquals("bugünün rekoru bir kez damgalandı", 1, titresim)
        assertEquals(setOf(eskiDamga, rekor), tercih(TercihDamgaDefteri.DOSYA).getStringSet(TercihDamgaDefteri.ANAHTAR, null))

        AndroidKaynakKapisi.bolumKayitlariniSil(context)
        ilerle(800)

        // Kayıtlar gitti; açık notlar sayfası gizlenen türü yeniden gösteriyor.
        assertTrue(tercih(GizliNotlar.DOSYA).all.isEmpty())
        assertTrue(tercih(TercihDamgaDefteri.DOSYA).all.isEmpty())
        assertTrue(tercih(TercihliAcilisDefteri.DOSYA).all.isEmpty())
        kural.onNodeWithTag(notEtiketi(ilk.anahtar)).assertExists()
        assertEquals("açılış sayacı baştan", 1, acilis.acildi().oturum)

        // Bölümler silmeden sonra yazınca yalnız yeni kayıt kalır: eski gizleme ve eski damga geri gelmez.
        kural.onNodeWithTag(notEtiketi(haftaSonu.anahtar)).performCustomAccessibilityActionWithLabel(NotMetni.GIZLE_EYLEMI)
        ilerle(800)
        assertEquals(setOf(haftaSonu.anahtar), tercih(GizliNotlar.DOSYA).getStringSet(GizliNotlar.ANAHTAR, null))
        kural.onNodeWithTag(notEtiketi(ilk.anahtar)).assertExists()

        rekorlarAcik = false
        ilerle(100)
        rekorlarAcik = true
        ilerle(1_500)
        assertEquals("silinen geçmişten sonra rekor yeniden damgalanır", 2, titresim)
        assertEquals(setOf(rekor), tercih(TercihDamgaDefteri.DOSYA).getStringSet(TercihDamgaDefteri.ANAHTAR, null))
    }

    /** İzin sorusunun sorulduğu kaydı geçmiş değildir; silmede kalır (kalıcı ret ayrımı bozulmasın). */
    @Test
    fun izinSorulduKaydiKalir() {
        val kapi = tercih(AndroidKaynakKapisi.DOSYA)
        kapi.edit().putBoolean("soruldu_adim", true).commit()
        AndroidKaynakKapisi.bolumKayitlariniSil(context)
        assertTrue(kapi.getBoolean("soruldu_adim", false))
    }
}
