package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Bulunan hataların gerileme testleri (her biri düzeltmeden önce kırmızıydı). Yalnız eski açık yüzeyi kullanır.
 */
class HataDuzeltmeTest {
    @Test
    fun yazSaatiGunundeDakikaDuvarSaatinden() {
        // Berlin'de 2026-03-29 02:00'de saat ileri alınır: 09:12 gece yarısından 492 dk sonradır ama duvar saati 552.
        val gun = LocalDate.of(2026, 3, 29)
        val o = ozet(gun).copy(
            ilkElAlma = ZonedDateTime.of(gun, LocalTime.of(9, 12), BERLIN),
            sonKullanim = ZonedDateTime.of(gun.plusDays(1), LocalTime.of(0, 40), BERLIN),
        )
        assertEquals(552, o.ilkElAlmaDk)
        assertEquals(1480, o.sonKullanimDk)
    }

    @Test
    fun uygulamaIciEtkinlikGecisiDilimiBolmez() {
        // Aynı uygulamada etkinlik değişimi: arkaya gidiş ve 0,8 sn sonra yeniden öne geliş tek kullanımdır.
        val b = an("2026-03-12T10:00")
        val olaylar = listOf(
            EkranOlayi(b, EkranOlayTuru.EKRAN_ACILDI),
            EkranOlayi(b + 1000, EkranOlayTuru.KILIT_ACILDI),
            EkranOlayi(b + 2000, EkranOlayTuru.UYGULAMA, "ornek.sohbet"),
            EkranOlayi(b + 60_000, EkranOlayTuru.UYGULAMA_ARKADA, "ornek.sohbet"),
            EkranOlayi(b + 60_800, EkranOlayTuru.UYGULAMA, "ornek.sohbet"),
            EkranOlayi(b + 120_000, EkranOlayTuru.EKRAN_KAPANDI),
        )
        val d = GunHesabi.dilimler(GunHesabi.oturumlar(olaylar, b + 200_000), olaylar, UYGULAMALAR)
        assertEquals(listOf("ornek.sohbet"), d.map { it.paket })
        assertEquals(b + 2000, d.single().basMs)
        assertEquals(b + 120_000, d.single().bitMs)
    }

    @Test
    fun gunIciSaatKaydirmasiErtelemeSayilmaz() {
        val gun = Aralik(an("2026-03-12T00:00"), an("2026-03-13T00:00"))
        val a = AjandaVerisi(
            gunun = listOf(isi("a", saat = "15:00"), isi("b", saat = "11:00")),
            tumu = emptyList(),
            olaylar = listOf(
                // a: aynı gün 10:00'dan 15:00'e.
                IsOlayi(an("2026-03-12T09:00"), IsOlayTuru.ERTELENDI, "a", an("2026-03-12T10:00"), an("2026-03-12T15:00"), true),
                // b: 10 Mart'tan 11 Mart'a, oradan 12 Mart'a.
                IsOlayi(an("2026-03-10T20:00"), IsOlayTuru.ERTELENDI, "b", an("2026-03-10T11:00"), an("2026-03-11T11:00"), true),
                IsOlayi(an("2026-03-11T20:00"), IsOlayTuru.ERTELENDI, "b", an("2026-03-11T11:00"), an("2026-03-12T11:00"), true),
            ),
        )
        val p = GunHesabi.planGercek(a, GUN, IST, gun)
        assertEquals(0, p.satirlar.first { it.kimlik == "a" }.ertelemeSayisi)
        assertEquals(2, p.satirlar.first { it.kimlik == "b" }.ertelemeSayisi)
        // Bu günden başka güne alınan iş yok; gün içi kaydırma erteleme değildir.
        assertEquals(0, p.ertelemeSayisi)
    }

    @Test
    fun haftaAdindaYuzdeEkiDogru() {
        val s = HaftaSayilari(7, null, null, null, null, null, null, 7, 0.86, null, null, null)
        val ad = Hafta.ad(s, emptyList())
        assertFalse(ad.neden, Regex("%\\d+'(yı|yi|yu|yü)").containsMatchIn(ad.neden))
    }

    @Test
    fun bugunKirilanRekorAyniGunGorunur() {
        val bas = LocalDate.of(2026, 3, 1)
        val bugun = bas.plusDays(10)
        val gunler = (0..9).map { ozet(bas.plusDays(it.toLong()), adim = 6000 + it * 100) } +
            ozet(bugun, tamamlandi = false, adim = 30_000)
        val r = Rekorlar.hesapla(gunler, bugun).first { it.tur == RekorTuru.EN_COK_ADIM }
        assertEquals(30_000, r.deger)
        assertEquals(bugun, r.tarih)
    }
}
