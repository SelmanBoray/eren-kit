package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TELEFON
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.coroutines.EmptyCoroutineContext

/**
 * Bugün başındaki koçanın mini halkası (KULIS.md §4 G2, §8.9): 24 dp'lik halka için dakikada bir toplama yapılmaz;
 * öne gelince bir kez toplanır ve okunur, sonra "şimdi" ucu veri okumadan dakika dakika yürür.
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TELEFON)
class KulisKocaniTazelemeTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private val bugun: LocalDate = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()

    private class SayanKaynak : KulisKaynagi {
        private val ic = MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)
        var toplama = 0
        var okuma = 0
        override fun topla() {
            toplama++
        }
        override fun ozet(): KulisOzeti = ic.ozet()
        override fun gun(tarih: LocalDate): GunGorunumu = ic.gun(tarih).also { okuma++ }
        override fun hafta(gun: LocalDate) = ic.hafta(gun)
        override fun gecmis() = ic.gecmis()
    }

    @Test
    fun miniHalkaDakikadaBirToplamaz() {
        val k = SayanKaynak()
        var gun: HalkaGunu? = null
        kural.mainClock.autoAdvance = false
        kural.setContent { gun = rememberBugununHalkasi(k, bugun, EmptyCoroutineContext) }
        kural.mainClock.advanceTimeBy(1_000)
        assertNotNull(gun)
        assertEquals(1, k.toplama)
        val ilkSimdi = gun!!.simdiDk!!
        repeat(3) { kural.mainClock.advanceTimeBy(61_000) }
        kural.mainClock.advanceTimeByFrame()
        assertEquals("dakikada bir toplanmamalı", 1, k.toplama)
        assertEquals("dakikada bir okunmamalı", 1, k.okuma)
        // "Şimdi" ucu yine de yürür.
        assertTrue("şimdi ilerlemeli: $ilkSimdi -> ${gun!!.simdiDk}", gun!!.simdiDk!! >= ilkSimdi + 2.0)
        // On dakikada bir yeniden toplanıp okunur.
        repeat(8) { kural.mainClock.advanceTimeBy(61_000) }
        kural.mainClock.advanceTimeByFrame()
        assertEquals(2, k.toplama)
        assertEquals(2, k.okuma)
    }

    /**
     * Koçan görünmüyorken (Kulis açık, başka sekme) mini halka ne toplar ne okur: Kulis'in kendi döngüsüyle birlikte
     * çalışmaz. Yeniden görününce yalnız okur (Kulis az önce topladı).
     */
    @Test
    fun etkinDegilkenCalismazEtkinOluncaYalnizOkur() {
        val k = SayanKaynak()
        var etkin by mutableStateOf(true)
        kural.mainClock.autoAdvance = false
        kural.setContent { rememberBugununHalkasi(k, bugun, EmptyCoroutineContext, etkin = etkin) }
        kural.mainClock.advanceTimeBy(1_000)
        assertEquals(1, k.toplama)
        assertEquals(1, k.okuma)
        kural.runOnUiThread { etkin = false }
        kural.waitForIdle()
        repeat(15) { kural.mainClock.advanceTimeBy(61_000) }
        assertEquals(1, k.toplama)
        assertEquals(1, k.okuma)
        kural.runOnUiThread { etkin = true }
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(1_000)
        kural.waitForIdle()
        assertEquals("yeniden etkin olunca toplamaz", 1, k.toplama)
        assertEquals(2, k.okuma)
    }

    /** Süpürmenin durumu koçanın dışında yaşar: koçan bileşimden çıkıp girince süpürme yeniden oynamaz. */
    @Test
    fun supurmeKocanYenidenKurulsaDaBirKezOynar() {
        val k = SayanKaynak()
        var goster by mutableStateOf(true)
        lateinit var supurme: MiniHalkaSupurmesi
        kural.mainClock.autoAdvance = false
        kural.setContent {
            dev.eren.ajanda.ekran.sahne.tema.SahneTema(koyu = false, hareket = dev.eren.ajanda.ekran.sahne.tema.SahneHareket.Tam) {
                val gun = rememberBugununHalkasi(k, bugun, EmptyCoroutineContext)
                supurme = rememberMiniHalkaSupurmesi()
                if (goster) KulisKocani(gun, onClick = {}, supurme = supurme)
            }
        }
        kural.mainClock.advanceTimeBy(3_000)
        assertEquals(1f, supurme.deger.value, 0f)
        kural.runOnUiThread { goster = false }
        kural.waitForIdle()
        kural.mainClock.advanceTimeBy(500)
        kural.runOnUiThread { goster = true }
        kural.waitForIdle()
        kural.mainClock.advanceTimeByFrame()
        kural.mainClock.advanceTimeByFrame()
        assertEquals("süpürme baştan başlamamalı", 1f, supurme.deger.value, 0f)
        assertEquals("yeniden okunmamalı", 1, k.okuma)
    }
}
