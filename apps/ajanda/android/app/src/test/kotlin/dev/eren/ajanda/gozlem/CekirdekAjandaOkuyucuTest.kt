package dev.eren.ajanda.gozlem

import dev.eren.ajanda.cekirdek.Degisim
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.TakvimOgesi
import dev.eren.ajanda.cekirdek.Tekrar
import dev.eren.ajanda.cekirdek.TekrarSikligi
import dev.eren.ajanda.ekran.SahteYuz
import dev.eren.ajanda.ekran.gor
import dev.eren.ajanda.ekran.kayit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.Executor
import dev.eren.ajanda.ekran.an as kayitAni
import dev.eren.ajanda.ekran.gun as kayitGunu

/** Çekirdek köprüsünden salt okuma: takvim öğesi ve kayıt gözlemin iş tipine doğru çevrilir. */
class CekirdekAjandaOkuyucuTest {
    private val yuz = SahteYuz()
    private val okuyucu = CekirdekAjandaOkuyucu({ yuz }, { ZoneId.of("Europe/London") })

    @Test
    fun takvimOgesiCevrilir() {
        val k = kayit("k1", baslik = "Kargo teslimi", tur = KayitTuru.RANDEVU, zaman = kayitAni("2026-03-12", "10:00"))
        yuz.takvimGunleri["2026-03-12"] = listOf(
            TakvimOgesi(gor(k), null, KayitDurumu.TAMAM, "2026-03-12", "2026-03-12", "10:00", null),
            TakvimOgesi(gor(kayit("k2", silindi = true)), null, KayitDurumu.ACIK, "2026-03-12", "2026-03-12", null, null),
            TakvimOgesi(gor(kayit("k3")), "2026-03-12", KayitDurumu.IPTAL, "2026-03-12", "2026-03-12", "08:15", null),
        )
        val l = okuyucu.gun(LocalDate.of(2026, 3, 12))!!
        assertEquals(2, l.size)
        val a = l[0]
        assertEquals("k1", a.kimlik)
        assertEquals("Kargo teslimi", a.baslik)
        assertEquals(IsTuru.RANDEVU, a.tur)
        assertEquals(IsDurumu.TAMAM, a.durum)
        assertEquals(LocalTime.of(10, 0), a.saat)
        assertEquals("k3@2026-03-12", l[1].kimlik)
        assertEquals(IsDurumu.IPTAL, l[1].durum)
    }

    @Test
    fun okumaHatasiNullDoner() {
        yuz.takvimHatasi = IllegalStateException("çekirdek kapalı")
        assertNull(okuyucu.gun(LocalDate.of(2026, 3, 12)))
    }

    @Test
    fun kayitlarCihazDilimineCevrilir() {
        yuz.kayitlar["a"] = kayit("a", zaman = kayitAni("2026-03-12", "10:00", dilim = "Europe/Istanbul"), durum = KayitDurumu.TAMAM)
        yuz.kayitlar["b"] = kayit("b", zaman = kayitGunu("2026-03-13"))
        yuz.kayitlar["c"] = kayit("c")
        yuz.kayitlar["s"] = kayit("s", silindi = true, zaman = kayitGunu("2026-03-13"))
        yuz.kayitlar["t"] = kayit("t", zaman = kayitAni("2026-03-01", "09:00")).copy(tekrar = Tekrar(TekrarSikligi.GUNLUK, 1, null, null, null))
        val m = okuyucu.tumu()!!.associateBy { it.kayitId }
        assertEquals(setOf("a", "b", "c", "t"), m.keys)
        assertEquals(LocalDate.of(2026, 3, 12), m.getValue("a").gun)
        assertEquals(LocalTime.of(7, 0), m.getValue("a").saat)
        assertEquals(IsDurumu.TAMAM, m.getValue("a").durum)
        assertEquals(LocalDate.of(2026, 3, 13), m.getValue("b").gun)
        assertNull(m.getValue("b").saat)
        assertNull(m.getValue("c").gun)
        assertTrue(m.getValue("t").tekrarli)
    }

    @Test
    fun gozlemciYalnizKayitDegisinceIsAtar() {
        val isler = ArrayList<Runnable>()
        val g = CekirdekAjandaOkuyucu.gozlemci(Executor { isler.add(it) }) { throw IllegalStateException("çağrılmamalı") }
        g.degisti(Degisim(emptyList(), false, true, true, false, emptyList()))
        assertTrue(isler.isEmpty())
        g.degisti(Degisim(listOf("a"), false, false, false, false, emptyList()))
        assertEquals(1, isler.size)
        // Motor hatası yürütücüyü düşürmez.
        isler.single().run()
    }
}
