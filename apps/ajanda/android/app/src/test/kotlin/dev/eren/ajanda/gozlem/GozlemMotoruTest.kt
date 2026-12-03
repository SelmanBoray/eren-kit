package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneId

/** Motorun bütünü: toplama -> gün, kaynak kapatma ve silme, önbellek, dilim, Kulis özeti (dosya deposuyla). */
class GozlemMotoruTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val saat = SabitSaat(zaman("2026-03-12T09:00"))
    private val kullanim = SahteKullanim()
    private val adim = SahteAdim(okuma = AdimOkumasi(1000, 3 * 3_600_000L, 5))
    private val sarj = SahteSarj()
    private val ajanda = SahteAjanda()
    private val depo by lazy { DosyaGozlemDeposu(File(klasor.root, "gozlem")) }
    private val motor by lazy { GozlemMotoru(depo, GozlemKaynaklari(kullanim, adim, sarj, ajanda), saat) }

    private fun doldur() {
        kullanim.olaylar.addAll(oturum("2026-03-11T22:30", "2026-03-11T23:10", "ornek.video"))
        kullanim.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
        kullanim.olaylar.addAll(oturum("2026-03-12T08:40", "2026-03-12T08:50", "ornek.akis"))
        ajanda.tum = listOf(isi("a", saat = "08:30", baslik = "Kargo teslimi"))
        ajanda.gunler[GUN] = ajanda.tum!!
        motor.topla()
        saat.simdi = zaman("2026-03-12T10:00")
        adim.okuma = AdimOkumasi(1600, 4 * 3_600_000L, 5)
        ajanda.tum = listOf(isi("a", saat = "08:30", baslik = "Kargo teslimi", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T09:20")))
        ajanda.gunler[GUN] = ajanda.tum!!
        kullanim.olaylar.addAll(oturum("2026-03-12T09:18", "2026-03-12T09:21", "dev.eren.ajanda"))
        motor.topla()
    }

    @Test
    fun toplamadanGune() {
        doldur()
        val g = motor.gun()
        assertEquals(GUN, g.halka.tarih)
        assertEquals(33, g.ozet.ekranDk)
        assertEquals(3, g.ozet.elAlma)
        assertEquals(600, g.ozet.adim)
        assertFalse(g.ozet.tamamlandi)
        val p = g.plan!!
        assertEquals(1, p.biten)
        assertEquals(50, p.satirlar.single().farkDk)
        assertTrue(p.satirlar.single().bitisKesin)
        assertEquals("Kargo teslimi", g.halka.bitenIsler.single().baslik)
        assertEquals(AnTuru.IS_BITTI, motor.neYapiyordu(zaman("2026-03-12T09:20")).tur)
        assertEquals(AnTuru.TELEFON, motor.neYapiyordu(zaman("2026-03-12T07:10")).tur)
        assertTrue(g.anlati.paragraflar.isNotEmpty())
        // Gece 23:10-07:05 ekran kapalı: uyku; sabahın ilk el alması uyanış.
        assertEquals(an("2026-03-11T23:10"), g.ozet.uyku!!.basMs)
        assertEquals(zaman("2026-03-12T07:05"), g.ozet.ilkElAlma)
    }

    @Test
    fun kapaliKaynakGizlenirAcilincaDoner() {
        doldur()
        motor.kaynagiAc(Kaynak.EKRAN, false)
        assertNull(motor.gun().ozet.ekranDk)
        assertFalse(motor.kaynaklar().first { it.kaynak == Kaynak.EKRAN }.acik)
        motor.kaynagiAc(Kaynak.EKRAN, true)
        assertEquals(33, motor.gun().ozet.ekranDk)
    }

    @Test
    fun silinenKaynakVerisiGider() {
        doldur()
        val dun = motor.gun(GUN.minusDays(1))
        assertEquals(40, dun.ozet.ekranDk)
        motor.kaynagiSil(Kaynak.EKRAN)
        val durum = motor.kaynaklar().first { it.kaynak == Kaynak.EKRAN }
        assertNull(durum.ilkVeriMs)
        assertTrue(durum.acik)
        assertNull(motor.gun().ozet.ekranDk)
        assertNull(motor.gun(GUN.minusDays(1)).ozet.ekranDk)
        assertFalse(File(klasor.root, "gozlem/ekran").exists())
        assertEquals(600, motor.gun().ozet.adim)
    }

    @Test
    fun bitmisGunOnbellektenDepoDegisinceYenilenir() {
        doldur()
        saat.simdi = zaman("2026-03-14T12:00")
        val ilk = motor.gun(GUN)
        assertTrue(ilk.ozet.tamamlandi)
        assertEquals(ilk, motor.gun(GUN))
        motor.kaynagiAc(Kaynak.ADIM, false)
        assertNull(motor.gun(GUN).ozet.adim)
    }

    @Test
    fun dilimDegisinceGunSiniriKayar() {
        doldur()
        saat.simdi = zaman("2026-03-12T07:00", ZoneId.of("Europe/London"))
        // Londra'da 12 Mart 07:00 = İstanbul 10:00; 22:30 İstanbul oturumu Londra'da 19:30, aynı gün (11 Mart).
        val dun = motor.gun(GUN.minusDays(1))
        assertEquals(ZoneId.of("Europe/London"), dun.halka.dilim)
        assertEquals(40, dun.ozet.ekranDk)
        assertEquals(an("2026-03-11T00:00", ZoneId.of("Europe/London")), dun.halka.basMs)
        assertEquals(AnTuru.TELEFON, motor.neYapiyordu(zaman("2026-03-12T07:10")).tur)
    }

    @Test
    fun kulisTekGecis() {
        doldur()
        val k = motor.kulis()
        assertEquals(GUN, k.bugun.halka.tarih)
        assertEquals(Hafta.baslangic(GUN), k.hafta.baslangic)
        assertEquals("ilk_perde", k.hafta.ad.anahtar)
        assertNotNull(k.icgoruler.ogreniyor)
        // PC'nin satır durumu kanalındır (PcKanali.durum); motorun listesi telefon kaynaklarıdır.
        assertEquals(Kaynak.entries.count { it != Kaynak.PC }, k.kaynaklar.size)
        assertEquals(k.seriler.size, SeriTuru.entries.size)
        assertTrue(motor.gecmis().isNotEmpty())
    }
}
