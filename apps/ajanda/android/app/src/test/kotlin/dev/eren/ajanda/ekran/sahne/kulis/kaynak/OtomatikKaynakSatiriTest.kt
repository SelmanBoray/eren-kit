package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dev.eren.ajanda.cekirdek.BildirimKipi
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.MesajPlanDefteri
import dev.eren.ajanda.gozlem.MesajPlanlari
import dev.eren.ajanda.gozlem.OtomatikEkleme
import dev.eren.ajanda.gozlem.SahteOtomatikCekirdek
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Uygulamanın kaynak kapısında "Mesajlardaki planlar" satırının otomatik ekleme yarısı (EZBER.md §4.7, §8.7): anahtar
 * kapalıyken (ilk açılışın olağan yolu) de eski PC servisi bilinir, satır ve açma bilgisi "eklerim" demez; kipin
 * başka yerde değişmesi (Ezber'in anahtarı) satırın dinleyicisine ana iş parçacığında ulaşır.
 */
@RunWith(SahneKosucusu::class)
@Config(sdk = [35], application = Application::class)
class OtomatikKaynakSatiriTest {
    private val u: Context = ApplicationProvider.getApplicationContext()
    private val ilkCekirdek = OtomatikEkleme.cekirdekKur

    private fun motoruBirak() {
        Gozlem.yurutucu.submit {}.get()
        Gozlem::class.java.getDeclaredField("ornek").apply { isAccessible = true }.set(null, null)
        MesajPlanlari.bellegiBirak()
    }

    @Before
    fun kur() = motoruBirak()

    @After
    fun kapat() {
        runCatching { MesajPlanDefteri(Gozlem.motor(u).depo).ac(false) }
        OtomatikEkleme.cekirdekKur = ilkCekirdek
        motoruBirak()
    }

    private fun kapi() = AndroidKaynakKapisi(u, null, BekleyenIzin()) {}

    @Test
    fun anahtarKapaliykenEskiServisteEklerimDemez() {
        OtomatikEkleme.cekirdekKur = { SahteOtomatikCekirdek(kip = BildirimKipi.FIS, yerel = false) }
        assertFalse(MesajPlanDefteri(Gozlem.motor(u).depo).acikMi())
        val d = runBlocking { kapi().planDurumu() }!!
        assertFalse(d.acik)
        assertTrue("anahtar kapalıyken de servis sorulur", d.servisGuncelDegil)
        assertFalse(d.kendiliginden)
        assertTrue(OtomatikEkleme.durum(u).servisGuncelDegil)
        assertFalse(OtomatikEkleme.durum(u).ekliyor)
        assertEquals(MesajPlanMetni.ACIKLAMA_ONERI, MesajPlanMetni.satir(d).aciklama)
        assertEquals(MesajPlanMetni.BILGI_ONERI, MesajPlanMetni.bilgi(d.kendiliginden))

        // Güncel servis ya da yerel kip: eklerim.
        OtomatikEkleme.cekirdekKur = { SahteOtomatikCekirdek(kip = BildirimKipi.EKLE, yerel = false) }
        assertTrue(runBlocking { kapi().planDurumu() }!!.kendiliginden)
        OtomatikEkleme.cekirdekKur = { SahteOtomatikCekirdek(kip = BildirimKipi.FIS, yerel = true) }
        assertTrue(runBlocking { kapi().planDurumu() }!!.kendiliginden)
    }

    @Test
    fun kipDegisinceSatirDinleyicisiCagrilir() {
        val k = kapi()
        var sayi = 0
        val birak = k.planDinle { sayi++ }
        OtomatikEkleme.sec(u, false)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, sayi)
        OtomatikEkleme.sec(u, true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, sayi)
        birak()
        OtomatikEkleme.sec(u, false)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, sayi)
    }
}
