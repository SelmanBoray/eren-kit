package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.SahtePcKapisi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.gozlem.GunGorunumu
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
 * Bilgisayardan yeni veri gelince açık Kulis'in sessizce yeniden okunması (KULIS-KAYNAKLAR.md §5.3; `PcKanali`'nın
 * dinleyicisi kapıdan): yeni kayıt varsa okunur, yalnız hâl haberi okutmaz, ekran kapanınca dinleme bırakılır.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class PcYenilemeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose
    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()

    private class SayanKaynak : KulisKaynagi {
        private val ic = MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)
        @Volatile var ozetSayisi = 0
        override fun ozet(): KulisOzeti = ic.ozet().also { ozetSayisi++ }
        override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih)
        override fun hafta(gun: LocalDate) = ic.hafta(gun)
        override fun gecmis() = ic.gecmis()
    }

    private val kaynak = SayanKaynak()
    private val kapi = SahtePcKapisi(pc = null)
    private var acik by mutableStateOf(true)

    private fun kur() {
        kural.setContent {
            CompositionLocalProvider(LocalKaynakKapisi provides kapi) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    if (acik) KulisEkrani(kaynak, bugun, onKapat = {}, girisHareketi = false, ipucu = false, arkaPlan = EmptyCoroutineContext)
                }
            }
        }
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
    }

    @Test
    fun yeniVeriGelinceYenidenOkunur() {
        kur()
        val once = kaynak.ozetSayisi
        assertTrue(kapi.dinleyiciler.isNotEmpty())
        kural.runOnUiThread { kapi.haberVer(true) }
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitUntil(10_000) { kaynak.ozetSayisi > once }
    }

    @Test
    fun yalnizHalHaberiOkutmaz() {
        kur()
        val once = kaynak.ozetSayisi
        kural.runOnUiThread { kapi.haberVer(false) }
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        assertEquals(once, kaynak.ozetSayisi)
    }

    @Test
    fun kapanincaDinlemeBirakilir() {
        kur()
        assertTrue(kapi.dinleyiciler.isNotEmpty())
        kural.runOnUiThread { acik = false }
        kural.waitForIdle()
        assertTrue(kapi.dinleyiciler.isEmpty())
    }
}
