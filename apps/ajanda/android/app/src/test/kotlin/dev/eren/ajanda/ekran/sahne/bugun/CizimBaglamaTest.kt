package dev.eren.ajanda.ekran.sahne.bugun

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import dev.eren.ajanda.ekran.an
import dev.eren.ajanda.ekran.gun
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ekran.sahne.bilesen.Boyama
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunHareketleri
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.cizim.CizimOnerisi
import dev.eren.ajanda.ekran.sahne.veri.BugunDenetleyici
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.Gorunus
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor
import kotlin.random.Random

/**
 * Bugün levhalarının çizime bağlanması: anahtar seçimi (simge > başlık önerisi > genel) ve "hareketi azalt"ta
 * üstü çizginin ve mürekkeple geçmenin anında bitmesi.
 */
class CizimBaglamaTest {

    // --- Anahtar seçimi ---

    @Test
    fun anahtarBasliktanOnerilirEslesmeYoksaGenel() {
        assertEquals("araba", Gorunus.cizim(null, "Arabayı yıkat"))
        assertEquals("kahve", Gorunus.cizim(null, "Kahve molası"))
        assertEquals("dis", Gorunus.cizim(null, "DİŞ kontrolü"))
        assertEquals("genel", Gorunus.cizim(null, "Qwxz zvq"))
        assertEquals("genel", Gorunus.cizim(null, ""))
        // Sonuç her zaman çizilebilen bir anahtar.
        for (b in listOf("Arabayı yıkat", "Kira öde", "Vesikalık fotoğraf çektir", "Pazartesi planı")) {
            assertTrue(b, Gorunus.cizim(null, b) in CizimOnerisi.ANAHTARLAR)
        }
        // "fotoğraf" içindeki "oto" arabaya düşmez (kelime başı kuralı, SAHNE.md §7.1).
        assertNotEquals("araba", Gorunus.cizim(null, "Vesikalık fotoğraf çektir"))
    }

    @Test
    fun kayitSimgesiOneridenOnceGelir() {
        // v3: kaydın simge alanı verilince başlık önerisi yok sayılır.
        assertEquals("araba", Gorunus.cizim("araba", "Kahve molası"))
        // Biçim dışı simge (sözleşme deseni dışı: büyük harf, boşluk) öneriye düşmez, genel çizer (v3 okuma).
        assertEquals("genel", Gorunus.cizim(" ARABA ", "Kahve molası"))
        // Bilinmeyen simge (yeni sürümden) genel çizer, öneriye düşmez.
        assertEquals("genel", Gorunus.cizim("uzay_gemisi", "Kahve molası"))
        // Boş simge "yok" sayılır: öneri çalışır.
        assertEquals("kahve", Gorunus.cizim("  ", "Kahve molası"))
    }

    @Test
    fun levhaCizimiAnahtardanGelir() {
        val c = BugunCekirdegi()
        c.ekle(
            kayit("araba", "Arabayı yıkat", an(GUN.toString(), "15:00")),
            kayit("x", "Qwxz zvq", an(GUN.toString(), "18:00")),
        )
        val m = model(c)
        val araba = m.acikler.single { it.kayitId == "araba" }
        assertEquals("araba", araba.cizim)
        val bilinmeyen = m.acikler.single { it.kayitId == "x" }
        assertEquals("genel", bilinmeyen.cizim)
    }

    private fun k(id: String) =
        BugunKaydi(anahtar = id, kayitId = id, baslik = id, zaman = null, cizim = null, hal = LevhaHali.ACIK)

    // --- Hareketi azalt: üstü çizgi ve mürekkeple geçme anında; köpük artık hiç patlamaz (gravür) ---

    private class Kuyruk : Executor {
        val isler = ArrayDeque<Runnable>()
        override fun execute(command: Runnable) { isler += command }
        fun bosalt() { while (isler.isNotEmpty()) isler.removeFirst().run() }
    }

    private val titresim = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
    }

    @Test
    fun hareketiAzaltKopukPatlamasiVeBoyamaAnindaSonHalinde() {
        val kuyruk = Kuyruk()
        val h = BugunHareketleri(CoroutineScope(kuyruk.asCoroutineDispatcher()), SahneHareket.Azaltilmis, null, titresim)
        val araba = k("araba").copy(cizim = "araba")
        h.tamamla(araba, levha = true)
        // Aynı anda (hiçbir kare beklemeden) başlığın üstü çizgisi tam; vektör köpüğü yok (DEFTER.md §7.1, §7.4).
        assertEquals(1f, h.yikama["araba"])
        kuyruk.bosalt()
        assertNull("iş bitince temizlenir", h.yikama["araba"])

        val taslak = k("t").copy(cizim = "araba", hal = LevhaHali.TASLAK)
        h.onayla(listOf(taslak))
        assertEquals(Boyama.BOYALI, h.boyama["t"])
        assertEquals(0f, h.dugmeAlfa["t"])
        kuyruk.bosalt()
    }

    @Test
    fun satirTamamlamasindaKopukPatlamaz() {
        val kuyruk = Kuyruk()
        val h = BugunHareketleri(CoroutineScope(kuyruk.asCoroutineDispatcher()), SahneHareket.Azaltilmis, null, titresim)
        h.tamamla(k("araba").copy(cizim = "araba"), levha = false)
        assertNull("satırın çizgisi tikle gelir; kartın çizgi ilerlemesi yok", h.yikama["araba"])
        kuyruk.bosalt()
    }

    private fun model(c: BugunCekirdegi) = BugunDenetleyici(c) { SIMDI }.run {
        hepsiniOku()
        model()
    }
}
