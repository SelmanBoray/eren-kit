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
        // İlk hafta (önceki haftada hiç veri yok): "İlk Perde".
        val ilk = Hafta.ad(Hafta.sayilar(hafta(9000, 9000)), emptyList(), pazartesi)
        assertEquals("İlk Perde", ilk.ad)
        assertEquals("Kulis seni tanımaya başladı.", ilk.neden)
        val olagan = Hafta.sayilar(hafta(9000, 9100, 9200, 9000))
        val gecmis = List(4) { Hafta.sayilar(hafta(9000, 9400, 8800, 9000)) }
        // Hiçbir kural tutmazsa ayın kaçıncı haftası: 9 Mart haftasının perşembesi 12 Mart.
        val ay = Hafta.ad(olagan, gecmis, pazartesi)
        assertEquals("ay_haftasi", ay.anahtar)
        assertEquals("Mart'ın 2. Haftası", ay.ad)
        // Yürüyüş: 4 haftalık ortalamanın 1,3 katı.
        val hareketli = Hafta.sayilar(hafta(12_000, 13_000, 12_500, 12_000))
        assertEquals("Yedi Günlük Yürüyüş", Hafta.ad(hareketli, gecmis, pazartesi).ad)
        assertEquals("Günde ortalama 12.375 adım.", Hafta.ad(hareketli, gecmis, pazartesi).neden)
        // Hep bu kadar yürüyen biri için olağan hafta.
        val yuruyenler = List(3) { Hafta.sayilar(hafta(12_000, 12_400, 12_800, 12_000)) }
        assertEquals("ay_haftasi", Hafta.ad(hareketli, yuruyenler, pazartesi).anahtar)
        // Taban iki haftadan azsa tabana dayanan kural sınanmaz.
        assertEquals("ay_haftasi", Hafta.ad(hareketli, gecmis.take(1), pazartesi).anahtar)
        // Sıra: ertelenenler > dakik.
        val dakik = olagan.copy(planTutmaOrani = 0.86, saatliIs = 7)
        assertEquals("Dakik Kumpanya", Hafta.ad(dakik, gecmis, pazartesi).ad)
        assertEquals("Perde her gün vaktinde açıldı.", Hafta.ad(dakik, gecmis, pazartesi).neden)
        assertEquals("Ertelenenlerin Dönüşü", Hafta.ad(dakik, gecmis, pazartesi, ertelenenDonen = 3).ad)
        // Gece kuşu: son ekran medyanı ≥ 00:30.
        val gece = olagan.copy(sonKullanimDk = 24 * 60 + 40)
        assertEquals("Gece Kuşunun Haftası", Hafta.ad(gece, gecmis, pazartesi).ad)
        assertEquals("Işıklar genelde 00:45 civarı söndü.", Hafta.ad(gece, gecmis, pazartesi).neden)
        assertEquals("Büyük Temizlik", Hafta.ad(olagan.copy(tarihsizBiten = 4), gecmis, pazartesi).ad)
        assertEquals("Tarihsizlerden dört iş bitti.", Hafta.ad(olagan.copy(tarihsizBiten = 4), gecmis, pazartesi).neden)
        // Sakin sezon: günlük biten iş tabanın 0,6 katı ya da altı (taban günde 2 iş).
        assertEquals("Sakin Sezon", Hafta.ad(olagan.copy(bitenIs = 4), gecmis, pazartesi).ad)
        // Sessiz sabahlar: ilk dokunuş tabandan 45 dk geç.
        val sabahci = List(4) { Hafta.sayilar(hafta(9000, 9000, 9000)).copy(ilkElAlmaDk = 7 * 60) }
        assertEquals("Sessiz Sabahlar", Hafta.ad(olagan.copy(ilkElAlmaDk = 8 * 60), sabahci, pazartesi).ad)
        assertEquals("Haftanın başlangıcı Pazartesi", pazartesi, Hafta.baslangic(LocalDate.of(2026, 3, 15)))
    }

    @Test
    fun ayHaftasiEkleri() {
        assertEquals("Kasım'ın 4. Haftası", Hafta.ayHaftasi(LocalDate.of(2026, 11, 23)))
        assertEquals("Temmuz'un 1. Haftası", Hafta.ayHaftasi(LocalDate.of(2026, 6, 29)))
        assertEquals("Eylül'ün 2. Haftası", Hafta.ayHaftasi(LocalDate.of(2026, 9, 7)))
        assertEquals("Ekim'in 5. Haftası", Hafta.ayHaftasi(LocalDate.of(2026, 10, 26)))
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
        // Süren gün (bugün) yalnız aşınca rekor olur; eşitlik eski günde kalır.
        val bugunlu = gunler + ozet(bugun, tamamlandi = false, adim = 30_000, ekranDk = 5)
        val r2 = Rekorlar.hesapla(bugunlu, bugun)
        assertEquals(bugun, r2.first { it.tur == RekorTuru.EN_COK_ADIM }.tarih)
        assertEquals(11, r2.first { it.tur == RekorTuru.EN_COK_ADIM }.gunSayisi)
        val esit = Rekorlar.hesapla(gunler + ozet(bugun, tamamlandi = false, adim = 15_000), bugun)
        assertEquals(pazartesi.plusDays(4), esit.first { it.tur == RekorTuru.EN_COK_ADIM }.tarih)
    }

    @Test
    fun enAzEkranGunBitmedenRekorOlmaz() {
        val bugun = pazartesi.plusDays(10)
        val gunler = (0..9).map { ozet(pazartesi.plusDays(it.toLong()), ekranDk = 200 + it) } + ozet(bugun, tamamlandi = false, ekranDk = 20)
        val r = Rekorlar.hesapla(gunler, bugun).first { it.tur == RekorTuru.EN_AZ_EKRAN }
        assertEquals(200, r.deger)
        assertEquals(pazartesi, r.tarih)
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
        // Plan tutma serisi (§5.9): saatli işlerin hepsi ±15 dk içinde; saatli işi olmayan gün nötr.
        val bugun = pazartesi.plusDays(4)
        val gunler = listOf(
            ozet(pazartesi, saatliIs = 2, vaktindeBiten = 1),
            ozet(pazartesi.plusDays(1), saatliIs = 2, vaktindeBiten = 2),
            ozet(pazartesi.plusDays(2), saatliIs = 0, vaktindeBiten = 0, planliIs = 3, kalanIs = 3),
            ozet(pazartesi.plusDays(3), saatliIs = 1, vaktindeBiten = 1),
        )
        val p = Seriler.hesapla(gunler, bugun).first { it.tur == SeriTuru.PLAN }
        assertEquals(2, p.guncel)
        assertEquals(pazartesi.plusDays(3), p.enUzunBitis)
    }

    @Test
    fun veriYoksaSerilerSifir() {
        assertTrue(Seriler.hesapla(emptyList(), pazartesi).all { it.guncel == 0 && it.enUzun == 0 })
    }
}
