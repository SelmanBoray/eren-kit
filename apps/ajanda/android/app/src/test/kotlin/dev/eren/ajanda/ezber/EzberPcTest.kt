package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PC kaynağı Ezber'de "bilgisayarın siteleri ve aramaları"dır (`ilgi.site`, `ilgi.arama`; EZBER.md §2.2, §3.4).
 * Bilgisayar kullanımı gözlenip siteler okunmayan gün hiçbir şey öğretmez; PC'nin silinmesi yalnız PC'ye dayanan
 * maddeleri götürür.
 */
class EzberPcTest {
    @Test
    fun sitelerOkunmayanGunlerOgrenmeyiBitirmez() {
        // Bilgisayar kullanımı 20 gün tam gözlendi ama site ya da arama kaydı yok: girdi PC kapsamı almaz.
        val yalnizKullanim = Kaynak.entries.associateWith { 0.0 } - Kaynak.PC
        val n = 20
        val gunler = ezberGunleri(n) { t, _ -> ezberGunu(t, kapsam = yalnizKullanim, ilkDokunus = 450, uyku = EzberUyku(-30, 420)) }
        val bugun = PZT.plusDays(n.toLong())
        val pcKapsam = (0..n).associate { PZT.plusDays(it.toLong()) to 1.0 }
        val girdi = PcIlgiGirdisi.ekle(gunler, emptyList(), emptyList(), pcKapsam, acik = true, bugun = bugun, aramaBasi = PZT)
        assertTrue(girdi === gunler)
        val s = EzberHesabi.hesapla(EzberGirdisi(bugun, girdi + ezberGunu(bugun, tamamlandi = false), emptyMap()), EzberUreticileri.VARSAYILAN)
        assertEquals(EzberOgrenme(0, EzberHesabi.EN_AZ_GUN), s.ogreniyor)
        assertTrue(s.maddeler.isEmpty())
    }

    @Test
    fun pcSilinmesiYalnizPcMaddeleriniGoturur() {
        val k = EzberKurgusu(gunler = ezberGunleri(40) { t, i -> pcGunu(t, i, ilkDokunus = 450) })
        k.gun(PZT.plusDays(30))
        k.motor.hesapla()
        val once = k.motor.durum()
        assertNull(once.ogreniyor)
        assertTrue(once.maddeler.any { it.kaynak == Kaynak.PC })
        assertTrue(once.maddeler.any { it.kaynak == Kaynak.EKRAN })
        k.motor.kaynakSilindi(Kaynak.PC)
        k.motor.kaynakSilindi(Kaynak.PC)
        val sonra = k.motor.durum()
        assertTrue(sonra.maddeler.none { it.kaynak == Kaynak.PC })
        assertEquals(once.maddeler.filter { it.kaynak != Kaynak.PC }, sonra.maddeler)
        // Karşılaştırma: ekranın silinmesi ekran maddelerini düşürür.
        k.motor.kaynakSilindi(Kaynak.EKRAN)
        assertTrue(k.motor.durum().maddeler.none { it.kaynak == Kaynak.EKRAN })
    }
}

/**
 * Siteleri ve aramaları olan sentetik gün: hafta içi `example.com`, her gün `ornek.test` değil (yalnız 4 günde bir);
 * aramalar: "tarif" iki günde bir iki aramada, "bisiklet" üç günde bir; "kek" her gün bir aramada.
 */
fun pcGunu(t: java.time.LocalDate, i: Int, ilkDokunus: Int? = null, sozcuk: String = "tarif"): EzberGunu {
    val haftaIci = t.dayOfWeek.value <= 5
    val siteler = buildMap {
        if (haftaIci) put("example.com", 3L)
        if (i % 4 == 0) put("ornek.test", 1L)
    }
    val sozcukler = buildMap {
        put("kek", 1)
        if (i % 2 == 0) put(sozcuk, 2)
        if (i % 3 == 0) put("bisiklet", 1)
    }
    return ezberGunu(t, ilkDokunus = ilkDokunus).copy(siteler = siteler, aramalar = EzberAramalari(3, sozcukler))
}
