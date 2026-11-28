package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/** Toplama: izin ve ayar kuralları, imleçler, geri doldurma, saat değişimi, ajanda farkından olay çıkarma. */
class GozlemToplayiciTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val saat = SabitSaat(zaman("2026-03-12T12:00"))
    private val kullanim = SahteKullanim()
    private val adim = SahteAdim(okuma = AdimOkumasi(1200, 3_600_000, 7))
    private val sarj = SahteSarj()
    private val ajanda = SahteAjanda()
    private val t = GozlemToplayici(kayit, GozlemKaynaklari(kullanim, adim, sarj, ajanda), saat)
    private val gunMs = 86_400_000L

    @Test
    fun izinsizKaynakOkunmazImleciIlerlemez() {
        kullanim.izinDurumu = IzinDurumu.YOK
        adim.izinDurumu = IzinDurumu.YOK
        val s = t.topla()
        assertTrue(kullanim.sorgular.isEmpty())
        assertEquals(0, adim.okunma)
        assertNull(kayit.imlec(Kaynak.EKRAN).sonMs)
        assertFalse(Kaynak.EKRAN in s.yeniSatir)
        assertTrue(Kaynak.SARJ in s.yeniSatir)
    }

    @Test
    fun kapaliKaynakOkunmaz() {
        kayit.acikYaz(Kaynak.ADIM, false, 0)
        t.topla()
        assertEquals(0, adim.okunma)
        assertTrue(kayit.adim(0, Long.MAX_VALUE / 4).isEmpty())
    }

    @Test
    fun ilkToplamaOnGunGeriDoldururSonrakiOrtusur() {
        kullanim.olaylar.addAll(oturum("2026-03-05T09:00", "2026-03-05T09:10", "ornek.sohbet"))
        kullanim.olaylar.addAll(oturum("2026-03-12T11:00", "2026-03-12T11:10", "ornek.akis"))
        val s1 = t.topla()
        val simdi = an("2026-03-12T12:00")
        assertEquals(simdi - 10 * gunMs to simdi, kullanim.sorgular.single())
        assertEquals(8, s1.yeniSatir[Kaynak.EKRAN])
        assertEquals(an("2026-03-05T09:00"), kayit.imlec(Kaynak.EKRAN).ilkMs)
        assertEquals("Sohbet", kayit.uygulamalar()["ornek.sohbet"]?.ad)

        saat.simdi = zaman("2026-03-12T13:00")
        kullanim.olaylar.addAll(oturum("2026-03-12T11:55", "2026-03-12T12:20", "ornek.video"))
        val s2 = t.topla()
        assertEquals(simdi - GozlemToplayici.ORTUSME_MS, kullanim.sorgular.last().first)
        assertEquals(4, s2.yeniSatir[Kaynak.EKRAN])
        assertEquals(an("2026-03-05T09:00"), kayit.imlec(Kaynak.EKRAN).ilkMs)
        assertEquals(an("2026-03-12T13:00"), kayit.imlec(Kaynak.EKRAN).sonMs)
    }

    @Test
    fun saatGeriAlinincaSonGunYenidenOkunur() {
        t.topla()
        saat.simdi = zaman("2026-03-12T09:00")
        t.topla()
        assertEquals(an("2026-03-12T09:00") - gunMs, kullanim.sorgular.last().first)
        assertEquals(an("2026-03-12T09:00"), kayit.imlec(Kaynak.EKRAN).sonMs)
    }

    @Test
    fun kapatilanVeSilinenDonemGeriDoldurulmaz() {
        kullanim.olaylar.addAll(oturum("2026-03-11T09:00", "2026-03-11T09:10", "ornek.sohbet"))
        kayit.acikYaz(Kaynak.EKRAN, false, an("2026-03-10T00:00"))
        t.topla()
        assertTrue(kullanim.sorgular.isEmpty())
        kayit.acikYaz(Kaynak.EKRAN, true, an("2026-03-12T11:00"))
        t.topla()
        assertEquals(an("2026-03-12T11:00"), kullanim.sorgular.last().first)
        assertTrue(kayit.ekran(0, Long.MAX_VALUE / 4).isEmpty())

        val motor = GozlemMotoru(depo, GozlemKaynaklari(kullanim, adim, sarj, ajanda), saat)
        saat.simdi = zaman("2026-03-12T15:00")
        motor.kaynagiSil(Kaynak.EKRAN)
        motor.topla()
        assertEquals(an("2026-03-12T15:00"), kullanim.sorgular.last().first)
    }

    @Test
    fun ayniPaketinArdArdaGelisiTekOlaya() {
        val l = listOf(
            EkranOlayi(1, EkranOlayTuru.UYGULAMA, "a"),
            EkranOlayi(2, EkranOlayTuru.UYGULAMA, "a"),
            EkranOlayi(3, EkranOlayTuru.UYGULAMA, "b"),
            EkranOlayi(4, EkranOlayTuru.EKRAN_KAPANDI),
            EkranOlayi(5, EkranOlayTuru.UYGULAMA, "b"),
        )
        assertEquals(listOf(1L, 3L, 4L, 5L), GozlemToplayici.sikistir(l).map { it.anMs })
    }

    @Test
    fun adimVeSarj() {
        t.topla()
        assertEquals(listOf(AdimOrnegi(an("2026-03-12T12:00"), 1200, 3_600_000, 7)), kayit.adim(0, Long.MAX_VALUE / 4))
        // İlk şarj hali yazılır, aynı hal ikinci kez yazılmaz, değişim yazılır (tahmini).
        assertEquals(1, kayit.sarj(0, Long.MAX_VALUE / 4).size)
        saat.simdi = zaman("2026-03-12T13:00")
        t.topla()
        assertEquals(1, kayit.sarj(0, Long.MAX_VALUE / 4).size)
        sarj.hal = SarjHali(true, 40)
        saat.simdi = zaman("2026-03-12T14:00")
        t.topla()
        val l = kayit.sarj(0, Long.MAX_VALUE / 4)
        assertEquals(SarjOlayi(an("2026-03-12T14:00"), true, 40, kesin = false), l.last())
        saat.simdi = zaman("2026-03-12T14:30")
        t.sarjDegisti(false, 41)
        assertEquals(SarjOlayi(an("2026-03-12T14:30"), false, 41, kesin = true), kayit.sarj(0, Long.MAX_VALUE / 4).last())
    }

    @Test
    fun hataVerenKaynakOtekileriDurdurmaz() {
        ajanda.tum = null
        val s = t.topla()
        assertEquals(setOf(Kaynak.AJANDA), s.hatalilar)
        assertEquals(1, s.yeniSatir[Kaynak.ADIM])
    }

    // ---- ajanda ----------------------------------------------------------------------------------------------

    private fun olaylar() = kayit.isOlaylari(0, Long.MAX_VALUE / 4)

    @Test
    fun ilkToplamadaYalnizIzAlinir() {
        ajanda.tum = listOf(isi("a", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T10:00")))
        t.topla()
        assertTrue(olaylar().isEmpty())
        assertEquals(IsDurumu.TAMAM, kayit.iz()["a"]?.durum)
    }

    @Test
    fun bitisIptalYenidenAcilmaVeErteleme() {
        ajanda.tum = listOf(
            isi("a", saat = "10:00"),
            isi("b", saat = "10:00"),
            isi("c"),
            isi("d", saat = "16:00"),
            isi("e", durum = IsDurumu.TAMAM),
            isi("f", saat = "09:00"),
            isi("g"),
        )
        t.topla()
        saat.simdi = zaman("2026-03-12T13:00")
        ajanda.tum = listOf(
            isi("a", saat = "10:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T12:40")),
            isi("b", saat = "11:00"),
            isi("c", gun = GUN.plusDays(1)),
            isi("d", gun = null),
            isi("e"),
            isi("f", saat = "09:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-11T08:00")),
            isi("g", durum = IsDurumu.IPTAL, guncelleme = an("2026-03-12T12:59")),
        )
        t.topla()
        val m = olaylar().associateBy { it.kimlik }
        assertEquals(IsOlayi(an("2026-03-12T12:40"), IsOlayTuru.BITTI, "a", an("2026-03-12T10:00"), null, kesin = true), m["a"])
        assertEquals(IsOlayTuru.ERTELENDI, m["b"]?.tur)
        assertEquals(an("2026-03-12T10:00"), m["b"]?.planMs)
        assertEquals(an("2026-03-12T11:00"), m["b"]?.yeniPlanMs)
        assertEquals(IsOlayTuru.ERTELENDI, m["c"]?.tur)
        assertEquals(an("2026-03-13T00:00"), m["c"]?.yeniPlanMs)
        assertEquals(IsOlayTuru.ERTELENDI, m["d"]?.tur)
        assertNull(m["d"]?.yeniPlanMs)
        assertEquals(IsOlayTuru.YENIDEN_ACILDI, m["e"]?.tur)
        // Güncelleme anı son toplamadan eski: fark edildiği an, tahmini.
        assertEquals(IsOlayi(an("2026-03-12T13:00"), IsOlayTuru.BITTI, "f", an("2026-03-12T09:00"), null, kesin = false), m["f"])
        assertEquals(IsOlayTuru.IPTAL, m["g"]?.tur)
        assertEquals(7, olaylar().size)
        // Aynı hal yeniden okununca yeni olay yok.
        saat.simdi = zaman("2026-03-12T14:00")
        t.topla()
        assertEquals(7, olaylar().size)
    }

    @Test
    fun oneAlmakVeTarihsizeTarihVermekErtelemeDegil() {
        ajanda.tum = listOf(isi("a", saat = "15:00"), isi("b", gun = null), isi("c", gun = GUN.plusDays(2)))
        t.topla()
        ajanda.tum = listOf(isi("a", saat = "09:00"), isi("b"), isi("c", gun = GUN.plusDays(1)))
        saat.simdi = zaman("2026-03-12T13:00")
        t.topla()
        assertTrue(olaylar().isEmpty())
    }

    @Test
    fun dilimDegisinceErtelemeUydurulmaz() {
        ajanda.tum = listOf(isi("a", saat = "10:00"), isi("b"))
        t.topla()
        // Yolculuk: telefon Londra'ya geçti; çekirdek saatli işi yeni dilime çevirir (07:00), plan anı aynı.
        val londra = ZoneId.of("Europe/London")
        saat.simdi = zaman("2026-03-12T12:00", londra)
        ajanda.tum = listOf(isi("a", saat = "07:00"), isi("b"))
        t.topla()
        assertTrue(olaylar().isEmpty())
    }

    @Test
    fun tekrarOrneginBitisi() {
        ajanda.gunler[GUN] = listOf(isi("v", saat = "09:00", ornek = GUN.toString()))
        ajanda.tum = listOf(isi("v", gun = GUN.minusDays(30), saat = "09:00", tekrarli = true))
        t.topla()
        saat.simdi = zaman("2026-03-12T13:00")
        ajanda.gunler[GUN] = listOf(isi("v", saat = "09:00", ornek = GUN.toString(), durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T12:30")))
        t.topla()
        val o = olaylar().single()
        assertEquals("v@2026-03-12", o.kimlik)
        assertEquals(IsOlayTuru.BITTI, o.tur)
        assertEquals(an("2026-03-12T12:30"), o.anMs)
        assertFalse(kayit.iz().containsKey("v"))
    }
}
