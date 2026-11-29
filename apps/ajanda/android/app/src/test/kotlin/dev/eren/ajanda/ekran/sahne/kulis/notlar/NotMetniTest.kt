package dev.eren.ajanda.ekran.sahne.kulis.notlar

import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ADIM
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.GECE
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.HAFTA_SONU
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.ILK
import dev.eren.ajanda.ekran.sahne.kulis.notlar.NotOrnekleri.UZUN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Notun çerçeve metinleri, çubuk etiketleri ve değerleri, TalkBack okuması (§5.8, §10.3, §12). */
class NotMetniTest {
    @Test
    fun alt_satir() {
        assertEquals("18 güne bakarak. Bir ilişki, sebep değil.", NotMetni.alt(18))
        assertEquals("Yedi güne bakarak. Bir ilişki, sebep değil.", NotMetni.alt(7))
    }

    @Test
    fun is_karsilastirmasi() {
        val k = NotMetni.karsilastirma(ILK)!!
        assertEquals(CubukSatiri("Geç açılan günler", 4.8, "4,8 iş"), k.ust)
        assertEquals(CubukSatiri("Erken açılan günler", 3.1, "3,1 iş"), k.alt)
        assertEquals(1f, k.oran(k.ust))
        assertEquals((3.1 / 4.8).toFloat(), k.oran(k.alt), 1e-5f)
    }

    @Test
    fun dusuk_grup_buyukse_o_tam_boy() {
        val k = NotMetni.karsilastirma(GECE)!!
        assertEquals("2,2 iş", k.ust.yazi)
        assertEquals(1f, k.oran(k.alt))
    }

    @Test
    fun sure_karsilastirmasi() {
        val k = NotMetni.karsilastirma(HAFTA_SONU)!!
        assertEquals("Hafta sonu", k.ust.etiket)
        assertEquals("4 sa 10 dk", k.ust.yazi)
        assertEquals("2 sa 35 dk", k.alt.yazi)
        assertEquals("7 sa 40 dk", NotMetni.karsilastirma(ADIM)!!.ust.yazi)
    }

    @Test
    fun bilinmeyen_ya_da_gecersizse_cubuk_yok() {
        assertNull(NotMetni.karsilastirma(UZUN))
        assertNull(NotMetni.karsilastirma(ILK.copy(yuksekOrtalama = Double.NaN)))
        assertNull(NotMetni.karsilastirma(ILK.copy(dusukOrtalama = -1.0)))
        assertNotNull(NotMetni.karsilastirma(ILK.copy(yuksekOrtalama = 0.0, dusukOrtalama = 0.0)))
        assertEquals(0f, NotMetni.karsilastirma(ILK.copy(yuksekOrtalama = 0.0, dusukOrtalama = 0.0))!!.let { it.oran(it.ust) })
    }

    @Test
    fun kisa_sure() {
        assertEquals("0 dk", NotMetni.kisaSure(-3))
        assertEquals("45 dk", NotMetni.kisaSure(45))
        assertEquals("3 sa", NotMetni.kisaSure(180))
        assertEquals("1 sa 5 dk", NotMetni.kisaSure(65))
    }

    @Test
    fun talkback_okumasi_cumle_arti_alt_satir() = assertEquals(
        "Telefonu sabah 09:30'dan sonra ilk kez eline aldığın günlerde ortalama 4,8 iş bitiyor; daha erken aldığın günlerde 3,1. " +
            "18 güne bakarak. Bir ilişki, sebep değil.",
        NotMetni.okunus(ILK),
    )

    @Test
    fun gizli_notlar_bellekte() {
        val g = GizliNotlar.bellekte()
        g.gizle("a"); g.gizle("a"); g.gizle("b")
        assertEquals(setOf("a", "b"), g.anahtarlar)
        g.geriAl("a")
        assertEquals(setOf("b"), g.anahtarlar)
    }
}
