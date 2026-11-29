package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.CoroutineContext

/**
 * Kapak görseli (1200 × 1500) uygulamada bileşim sırasında çözülmez: arka planda çözülür, süreç boyu bellekte durur;
 * önizleme ve testlerde (arka plan bağlamı verilmemişken) eskisi gibi yerinde çözülür ve bellek kullanılmaz.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KapakBellegiTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val gun = LocalDate.of(2026, 3, 12)
    private val id = KulisGorselleri.kapak(KulisGorselleri.kapakNo(gun))
    private val yurutucu = Executors.newSingleThreadExecutor()

    @After
    fun kapat() {
        yurutucu.shutdownNow()
        KapakBellegi.bosalt()
    }

    /** İşi [kapi] açılana dek bekleten arka plan. */
    private inner class BekleyenArkaPlan(val kapi: CountDownLatch) : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            yurutucu.execute {
                kapi.await(20, TimeUnit.SECONDS)
                block.run()
            }
        }
    }

    @Test
    fun uygulamadaKapakArkaPlandaCozulurVeBellekteKalir() {
        KapakBellegi.bosalt()
        val kapi = CountDownLatch(1)
        kural.setContent {
            CompositionLocalProvider(LocalKapakArkaPlani provides BekleyenArkaPlan(kapi)) {
                SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                    Box(Modifier.size(360.dp, 300.dp)) { KapakGorseli(gun) }
                }
            }
        }
        kural.waitForIdle()
        // Bileşim bitti; görsel henüz çözülmedi (bileşim çözmeyi beklemedi).
        assertNull(KapakBellegi.bul(id))
        kapi.countDown()
        kural.waitUntil(10_000) { KapakBellegi.bul(id) != null }
        kural.waitForIdle()
        val ilk = KapakBellegi.bul(id)
        assertNotNull(ilk)
        // İkinci istek yeniden çözmez.
        assertSame(ilk, KapakBellegi.coz(kural.activity.resources, id))
    }

    @Test
    fun onizlemedeYerindeCozulurBellekKullanilmaz() {
        KapakBellegi.bosalt()
        kural.setContent {
            SahneTema(koyu = false, hareket = SahneHareket.Tam) {
                Box(Modifier.size(360.dp, 300.dp)) { KapakGorseli(gun) }
            }
        }
        kural.waitForIdle()
        assertNull(KapakBellegi.bul(id))
    }
}
