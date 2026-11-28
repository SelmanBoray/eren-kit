package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Hafta sayıları ve adı, rekorlar, seriler. */
class DonemlerTest {
    private val pazartesi = LocalDate.of(2026, 3, 9)

    private fun hafta(vararg adimlar: Int?, tamamlandi: Boolean = true) =
        adimlar.mapIndexed { i, a -> ozet(pazartesi.plusDays(i.toLong()), tamamlandi = tamamlandi, adim = a, ekranDk = 150, bitenIs = 2) }

    @Test
    fun haftaSayilariBilinmeyeniKatmaz() {
        val gunler = hafta(10_000, null, 8_000) + ozet(pazartesi.plusDays(3), tamamlandi = false, adim = 100, bitenIs = 5)
        val s = Hafta.sayilar(gunler)
        assertEquals(9_000, s.adim)
        assertEquals(11, s.bitenIs)
        assertEquals(4, s.veriliGun)
        assertNull(s.uykuDk)
    }

    @Test
    fun haftaninAdi() {
        assertEquals("tanisma", Hafta.ad(Hafta.sayilar(hafta(9000, 9000)), emptyList()).anahtar)
        val hareketli = Hafta.sayilar(hafta(12_000, 13_000, 12_500, 12_000))
        val ad = Hafta.ad(hareketli, emptyList())
        assertEquals("Hareketli hafta", ad.ad)
        assertEquals("Günde ortalama 12.375 adım.", ad.neden)
        // Kişisel taban: hep bu kadar yürüyen biri için olağan hafta.
        val gecmis = List(3) { Hafta.sayilar(hafta(12_000, 12_400, 12_800, 12_000)) }
        assertEquals("dengeli", Hafta.ad(hareketli, gecmis).anahtar)
        assertEquals("Haftanın başlangıcı Pazartesi", pazartesi, Hafta.baslangic(LocalDate.of(2026, 3, 15)))
    }

    @Test
    fun rekorlarYeterliGunIsterEsitliktErkenGunTutar() {
        val bugun = pazartesi.plusDays(30)
        val az = (0..5).map { ozet(pazartesi.plusDays(it.toLong()), adim = 5000 + it) }
        assertTrue(Rekorlar.hesapla(az, bugun).isEmpty())
        val gunler = (0..9).map { ozet(pazartesi.plusDays(it.toLong()), adim = if (it == 4 || it == 7) 15_000 else 6000 + it, bitenIs = it % 3) }
        val r = Rekorlar.hesapla(gunler, bugun)
        val adim = r.first { it.tur == RekorTuru.EN_COK_ADIM }
        assertEquals(15_000, adim.deger)
        assertEquals(pazartesi.plusDays(4), adim.tarih)
        assertEquals("15.000 adım", adim.metin)
        assertFalse(adim.yeni)
        // Biten iş 0 olan günler rekor adayı değil: 2 iş (6 gün içinde).
        assertNull(r.firstOrNull { it.tur == RekorTuru.EN_COK_BITEN })
        // Bitmemiş gün (bugün) rekora girmez.
        val bugunlu = gunler + ozet(bugun, tamamlandi = false, adim = 30_000)
        assertEquals(15_000, Rekorlar.hesapla(bugunlu, bugun).first { it.tur == RekorTuru.EN_COK_ADIM }.deger)
    }

    @Test
    fun yeniRekorUzunGecmisteIsaretlenir() {
        val bugun = pazartesi.plusDays(20)
        val gunler = (0..19).map { ozet(pazartesi.plusDays(it.toLong()), adim = if (it == 18) 20_000 else 7000) }
        assertTrue(Rekorlar.hesapla(gunler, bugun).first { it.tur == RekorTuru.EN_COK_ADIM }.yeni)
    }

    @Test
    fun serilerBilinmeyenGunBozarNotrGunBozmaz() {
        val bugun = pazartesi.plusDays(6)
        val gunler = listOf(
            ozet(pazartesi, adim = 9000, planliIs = 2, kalanIs = 0),
            ozet(pazartesi.plusDays(1), adim = 9500, planliIs = 0, kalanIs = 0),
            // 2. gün: veri yok (adım serisini bozar)
            ozet(pazartesi.plusDays(3), adim = 8500, planliIs = 3, kalanIs = 0),
            ozet(pazartesi.plusDays(4), adim = 8100, planliIs = 1, kalanIs = 1),
            ozet(pazartesi.plusDays(5), adim = 8200, planliIs = 0, kalanIs = 0),
            ozet(bugun, tamamlandi = false, adim = 8800, planliIs = 2, kalanIs = 1),
        )
        val s = Seriler.hesapla(gunler, bugun).associateBy { it.tur }
        val adim = s.getValue(SeriTuru.ADIM)
        assertEquals(4, adim.guncel)
        assertEquals(4, adim.enUzun)
        assertTrue(adim.bugunSaglandi)
        val plan = s.getValue(SeriTuru.PLAN)
        assertEquals(0, plan.guncel)
        assertFalse(plan.bugunSaglandi)
        assertEquals(0, s.getValue(SeriTuru.EKRAN).guncel)
    }

    @Test
    fun planSerisiNotrGunuAtlar() {
        val bugun = pazartesi.plusDays(3)
        val gunler = listOf(
            ozet(pazartesi, planliIs = 2, kalanIs = 0),
            ozet(pazartesi.plusDays(1), planliIs = 0, kalanIs = 0),
            ozet(pazartesi.plusDays(2), planliIs = 1, kalanIs = 0),
        )
        val p = Seriler.hesapla(gunler, bugun).first { it.tur == SeriTuru.PLAN }
        assertEquals(2, p.guncel)
        assertEquals(pazartesi.plusDays(2), p.enUzunBitis)
    }

    @Test
    fun veriYoksaSerilerSifir() {
        assertTrue(Seriler.hesapla(emptyList(), pazartesi).all { it.guncel == 0 && it.enUzun == 0 })
    }
}
