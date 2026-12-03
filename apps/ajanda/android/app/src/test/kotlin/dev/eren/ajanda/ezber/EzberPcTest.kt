package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** PC kaynağı (K5) Ezber'de etkisizdir: PC'ye dayanan madde yok. */
class EzberPcTest {
    @Test
    fun yalnizPcGozlenenGunlerOgrenmeyiBitirmez() {
        val yalnizPc = Kaynak.entries.associateWith { if (it == Kaynak.PC) 1.0 else 0.0 }
        val n = 20
        val gunler = ezberGunleri(n) { t, _ -> ezberGunu(t, kapsam = yalnizPc, ilkDokunus = 450, uyku = EzberUyku(-30, 420)) }
        val bugun = PZT.plusDays(n.toLong())
        val s = EzberHesabi.hesapla(EzberGirdisi(bugun, gunler + ezberGunu(bugun, tamamlandi = false), emptyMap()), EzberUreticileri.VARSAYILAN)
        assertEquals(EzberOgrenme(0, EzberHesabi.EN_AZ_GUN), s.ogreniyor)
        assertTrue(s.maddeler.isEmpty())
        assertFalse(Kaynak.PC in EzberHesabi.KAYNAKLAR)
    }

    @Test
    fun pcSilinmesiEzberdeEtkisiz() {
        val k = EzberKurgusu(gunler = ezberGunleri(40) { t, _ -> ezberGunu(t, ilkDokunus = 450, uyku = EzberUyku(-30, 420)) })
        k.gun(PZT.plusDays(30))
        k.motor.hesapla()
        val once = k.motor.durum()
        assertNull(once.ogreniyor)
        assertTrue(once.maddeler.isNotEmpty())
        val surum = k.depo.surum
        k.motor.kaynakSilindi(Kaynak.PC)
        k.motor.kaynakSilindi(Kaynak.PC)
        assertEquals("depoya yazım yok", surum, k.depo.surum)
        assertEquals(once, k.motor.durum())
        // Süren bir hesap da PC yüzünden madde düşürmez.
        assertEquals(once.maddeler.map { it.anahtar }, k.motor.hesapla().maddeler.map { it.anahtar })
        // Karşılaştırma: ekranın silinmesi ekran maddelerini düşürür.
        k.motor.kaynakSilindi(Kaynak.EKRAN)
        assertTrue(k.motor.durum().maddeler.none { it.kaynak == Kaynak.EKRAN })
    }
}
