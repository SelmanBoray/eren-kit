package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** PC kaynağının gün hesabı (K5 motor; bütün veri uydurmadır). */
class PcHesabiTest {
    private val dk = 60_000L

    private fun dilim(bas: String, bit: String, ad: String = "Editör", tur: String = "uretkenlik", uyg: String = ad.lowercase() + ".exe", baslik: String? = null, kayma: Long = 0) =
        PcDilimi(an(bas) + kayma, an(bit) + kayma, uyg, ad, tur, baslik = baslik)

    private fun hal(bas: String, bit: String, h: PcHalTuru = PcHalTuru.IZLENDI, kayma: Long = 0) = PcHali(an(bas) + kayma, an(bit) + kayma, h)

    private fun pcGun(tarih: LocalDate, pc: PcVerisi, g: GunGirdisi = girdi(tarih = tarih)): GunHesabi.Sonuc = GunHesabi.hesapla(g.copy(tarih = tarih, pc = pc))

    @Test
    fun geceYarisiniAsanDilimVeHalIkiGuneBolunur() {
        val pc = PcVerisi(
            dilimler = listOf(dilim("2026-03-11T23:30", "2026-03-12T00:45")),
            haller = listOf(hal("2026-03-11T22:00", "2026-03-12T01:00"), hal("2026-03-12T01:00", "2026-03-12T09:00", PcHalTuru.KAPALI)),
            ilkMs = an("2026-03-11T22:00"),
        )
        val dun = pcGun(GUN.minusDays(1), pc)
        val bugun = pcGun(GUN, pc)
        assertEquals(30, dun.ozet.pc!!.dk)
        assertEquals(45, bugun.ozet.pc!!.dk)
        assertEquals(an("2026-03-12T00:00"), bugun.halka.pcDilimleri.single().basMs)
        assertEquals(listOf(Aralik(an("2026-03-12T00:00"), an("2026-03-12T09:00"))), bugun.halka.kapsamlar[Kaynak.PC])
        assertEquals(PcHalTuru.KAPALI, bugun.halka.pcHalleri.last().hal)
        // Bilinen ve bilinmeyen anlar
        assertEquals("Bilgisayarda Editör", bugun.halka.neYapiyordu(an("2026-03-12T00:10")).pc!!.metin)
        assertEquals("Bilgisayar açıktı, kullanılmıyordu", bugun.halka.neYapiyordu(an("2026-03-12T00:50")).pc!!.metin)
        assertEquals("Bilgisayar kapalıydı", bugun.halka.neYapiyordu(an("2026-03-12T03:00")).pc!!.metin)
        val bilinmeyen = bugun.halka.neYapiyordu(an("2026-03-12T10:00")).pc!!
        assertTrue(bilinmeyen.bilinmiyor)
        assertEquals("Bilgisayar bu aralıkta görünmüyor", bilinmeyen.metin)
        assertEquals(listOf(Aralik(an("2026-03-12T09:00"), an("2026-03-13T00:00"))), bugun.halka.gozlenmeyenler(Kaynak.PC))
        // Gözlemin başından önce PC'ye dair söylenecek bir şey yok (kopukluk değil).
        val onceki = pcGun(GUN.minusDays(2), pc)
        assertNull(onceki.halka.neYapiyordu(an("2026-03-10T12:00")).pc)
        assertNull(onceki.ozet.pc)
        assertTrue(onceki.halka.gozlenmeyenler(Kaynak.PC).isEmpty())
        // Yalnız PC'den bilinen gün boş değildir; telefonun sayıları bilinmiyor kalır.
        assertFalse(bugun.ozet.bos)
        assertNull(bugun.ozet.ekranDk)
        assertEquals(9.0 / 24, bugun.ozet.kapsam[Kaynak.PC]!!, 1e-9)
    }

    @Test
    fun turkiyeSaatindeYazSaatiGunuYirmiDortSaat() {
        // AB'de saatlerin ileri alındığı gün; Türkiye'de kayma yok, dilim 03:00'ü kesintisiz geçer.
        val g = LocalDate.of(2026, 3, 29)
        val pc = PcVerisi(listOf(dilim("2026-03-29T02:30", "2026-03-29T03:30")), listOf(hal("2026-03-29T02:00", "2026-03-29T04:00")), ilkMs = an("2026-03-29T02:00"))
        val s = pcGun(g, pc, girdi(tarih = g, simdi = an("2026-03-30T12:00")))
        assertEquals(24 * 3_600_000L, s.halka.uzunlukMs)
        assertEquals(60, s.ozet.pc!!.dk)
    }

    @Test
    fun ustUsteBinenPcDilimleriBirKezSayilir() {
        val pc = PcVerisi(
            listOf(dilim("2026-03-12T10:00", "2026-03-12T11:00"), dilim("2026-03-12T10:30", "2026-03-12T11:30", ad = "Tarayıcı", tur = "tarayici")),
            listOf(hal("2026-03-12T09:00", "2026-03-12T12:00")),
            ilkMs = an("2026-03-12T09:00"),
        )
        val o = pcGun(GUN, pc).ozet.pc!!
        assertEquals(90, o.dk)
        assertEquals(listOf("Editör" to 60, "Tarayıcı" to 30), o.enCok.map { it.ad to it.dakika })
        assertEquals(60, o.calismaDk)
        assertEquals(zaman("2026-03-12T10:00"), o.ilk)
        assertEquals(zaman("2026-03-12T11:30"), o.son)
    }

    @Test
    fun telefonVePcAyniAndaVeSaatFarki() {
        val ekran = oturum("2026-03-12T10:00", "2026-03-12T10:20", "ornek.sohbet")
        fun veri(kayma: Long, ham: Long?) = PcVerisi(
            listOf(dilim("2026-03-12T09:00", "2026-03-12T12:00", kayma = kayma)),
            listOf(hal("2026-03-12T08:00", "2026-03-12T13:00", kayma = kayma)),
            PcSaati.hamdan(ham),
            an("2026-03-12T08:00") + kayma,
        )
        val esit = pcGun(GUN, veri(0, 12_000), girdi(ekran = ekran))
        assertEquals(20, esit.ozet.ekranDk)
        assertEquals(20, esit.ozet.pc!!.ikisiBirdenDk)
        assertEquals(160, esit.ozet.pc!!.telefonKenardaDk)
        val c = esit.halka.neYapiyordu(an("2026-03-12T10:10"))
        assertEquals(AnTuru.TELEFON, c.tur)
        assertEquals("Bilgisayarda Editör; telefonda Sohbet.", c.pc!!.okumaSatiri(c))
        val yalnizPc = esit.halka.neYapiyordu(an("2026-03-12T11:00"))
        assertEquals("Bilgisayarda Editör.", yalnizPc.pc!!.okumaSatiri(yalnizPc))

        // PC iki dakika geride: kayıtlar düzeltilir, karşılaştırma sürer.
        val geri = pcGun(GUN, veri(-2 * dk, -2 * dk), girdi(ekran = ekran))
        assertEquals(an("2026-03-12T09:00"), geri.halka.pcDilimleri.single().basMs)
        assertEquals(20, geri.ozet.pc!!.ikisiBirdenDk)

        // PC on dakika ileride: kendi izi düzeltilmiş çizilir, cihazlar karşılaştırılmaz.
        val ileri = pcGun(GUN, veri(10 * dk, 10 * dk), girdi(ekran = ekran))
        assertEquals(an("2026-03-12T09:00"), ileri.halka.pcDilimleri.single().basMs)
        assertTrue(ileri.ozet.pc!!.saatUyusmuyor)
        assertNull(ileri.ozet.pc!!.ikisiBirdenDk)
        assertNull(ileri.ozet.pc!!.telefonKenardaDk)
        val c2 = ileri.halka.neYapiyordu(an("2026-03-12T10:10"))
        assertEquals("Bilgisayarda Editör.", c2.pc!!.okumaSatiri(c2))
        // Telefonun okuması PC'den etkilenmez.
        assertEquals(c.copy(pc = null), c2.copy(pc = null))
    }

    @Test
    fun saatFarkininYorumu() {
        assertEquals(PcSaati(0, false), PcSaati.hamdan(29_000))
        assertEquals(PcSaati(0, false), PcSaati.hamdan(null))
        assertEquals(PcSaati(60_000, false), PcSaati.hamdan(45_000))
        assertEquals(PcSaati(-300_000, false), PcSaati.hamdan(-300_000))
        assertEquals(PcSaati(-300_000, true), PcSaati.hamdan(-300_001))
    }

    private val geceEkrani = oturum("2026-03-11T22:30", "2026-03-11T23:10", "ornek.video") +
        oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet")

    private fun geceGun(vararg dilimler: PcDilimi, saat: PcSaati = PcSaati.ESIT): GunHesabi.Sonuc =
        pcGun(GUN, PcVerisi(dilimler.toList(), listOf(hal("2026-03-11T22:00", "2026-03-12T08:00")), saat, an("2026-03-11T22:00")), girdi(ekran = geceEkrani))

    @Test
    fun pcKullanimiUykuSayilmaz() {
        val yalniz = GunHesabi.hesapla(girdi(ekran = geceEkrani))
        assertEquals(an("2026-03-11T23:10"), yalniz.ozet.uyku!!.basMs)

        // Gece yarısını aşan PC kullanımı uykunun başını öteler; film uykuyu bölmez; ilk el alma telefonundur.
        val s = geceGun(dilim("2026-03-11T23:00", "2026-03-12T01:30"), dilim("2026-03-12T02:00", "2026-03-12T05:00", ad = "Oynatıcı", tur = "video"))
        assertEquals(an("2026-03-12T01:30"), s.ozet.uyku!!.basMs)
        assertEquals(an("2026-03-12T07:05"), s.ozet.uyku!!.bitMs)
        assertEquals(zaman("2026-03-12T07:05"), s.ozet.ilkElAlma)
        assertEquals(s.ozet.uyku, s.halka.uykular.first())

        // Kısa bakış bölmez, kesinti sayılır.
        val kisa = geceGun(dilim("2026-03-11T23:00", "2026-03-12T01:30"), dilim("2026-03-12T03:00", "2026-03-12T03:03"))
        assertEquals(an("2026-03-12T01:30"), kisa.ozet.uyku!!.basMs)
        assertEquals(yalniz.ozet.uyku!!.kesintiSayisi + 1, kisa.ozet.uyku!!.kesintiSayisi)

        // Uzun kullanım geceyi üç saatten kısa parçalara bölerse o gece uyku bulunmaz.
        val bolunmus = geceGun(dilim("2026-03-11T23:00", "2026-03-12T01:30"), dilim("2026-03-12T03:00", "2026-03-12T06:00"))
        assertNull(bolunmus.ozet.uyku)
        assertEquals(zaman("2026-03-12T07:05"), bolunmus.ozet.ilkElAlma)

        // Saatler uyuşmuyorsa düzeltme yapılmaz.
        val uyusmaz = geceGun(dilim("2026-03-11T23:00", "2026-03-12T01:30"), saat = PcSaati(0, true))
        assertEquals(an("2026-03-11T23:10"), uyusmaz.ozet.uyku!!.basMs)
    }

    @Test
    fun uykuDuzeltmesiKesisimYoksaAyniNesne() {
        val u = UykuTahmini(an("2026-03-11T23:00"), an("2026-03-12T07:00"), Guven.ORTA, 0)
        assertSame(u, PcHesabi.uykuDuzelt(u, listOf(Aralik(an("2026-03-12T08:00"), an("2026-03-12T09:00")))))
        assertSame(u, PcHesabi.uykuDuzelt(u, emptyList()))
        assertNull(PcHesabi.uykuDuzelt(null, listOf(Aralik(0, 1))))
    }

    @Test
    fun adlar90GunSonraGiderSureKalir() {
        val depo = BellekGozlemDeposu()
        val defter = PcDefteri(depo)
        defter.yaz(
            listOf(
                dilim("2026-03-12T20:00", "2026-03-12T21:30", ad = "Tarayıcı", tur = "video", baslik = "Uydurma belgesel"),
                hal("2026-03-12T19:00", "2026-03-12T22:00"),
            ),
        )
        fun hesap(): GunHesabi.Sonuc {
            val k = defter.kayitlar(an("2026-03-12T00:00"), an("2026-03-13T00:00"))
            return pcGun(GUN, PcVerisi(k.filterIsInstance<PcDilimi>(), k.filterIsInstance<PcHali>(), ilkMs = defter.ilkAn()))
        }
        val once = hesap()
        assertEquals("Uydurma belgesel", once.halka.pcMedya.single().baslik)
        assertEquals(Cihaz.PC, once.halka.pcMedya.single().cihaz)
        // PC'deki video telefonun dinleme çizgisine girmez.
        assertTrue(once.halka.medya.isEmpty())
        assertNull(once.ozet.medyaDk)
        depo.buda(Defter.PC_AD, an("2026-03-12T00:00") + PcDefteri.AD_SAKLAMA_GUN * PcHesabi.GUN_MS)
        val sonra = hesap()
        assertTrue(sonra.halka.pcMedya.isEmpty())
        assertEquals(90, sonra.ozet.pc!!.dk)
        assertEquals(listOf(TurSuresi(UygulamaTuru.VIDEO, 90)), sonra.ozet.pc!!.turSureleri)
    }

    @Test
    fun hikayeVeBaslik() {
        // Yalnız PC'den bilinen bir öğleden sonra.
        val pc = PcVerisi(
            listOf(dilim("2026-03-12T14:00", "2026-03-12T16:30"), dilim("2026-03-12T16:32", "2026-03-12T16:40", ad = "Tarayıcı", tur = "tarayici")),
            listOf(hal("2026-03-12T13:00", "2026-03-12T17:00")),
            ilkMs = an("2026-03-12T13:00"),
        )
        val s = pcGun(GUN, pc)
        val a = GunAnlatisi.kur(s.ozet, s.plan, s.halka)
        assertEquals("Perşembe böyle geçti.", a.baslik)
        assertTrue(a.metin, a.metin.contains("Öğleden sonra iki buçuk saat bilgisayar başındaydın; çoğu Editör."))

        // Telefon kenarda, PC başında: sessiz aranın cümlesi PC'yi anar, ayrı PC cümlesi gelmez.
        // Gün boyu iki saatte bir kısa bakış; en uzun telefonsuz ara 13:05-16:45.
        val ekran = listOf("07:00", "09:00", "11:00", "13:00", "16:45", "18:30", "20:30", "22:30").flatMap { t ->
            val b = saat(t)
            oturum("2026-03-12T$t", "2026-03-12T${b.plusMinutes(5)}", "ornek.sohbet")
        }
        val t = pcGun(GUN, pc, girdi(ekran = ekran))
        val b = GunAnlatisi.kur(t.ozet, t.plan, t.halka)
        assertTrue(b.metin, b.metin.contains("Telefon üç buçuk saat kenardaydı; o sırada bilgisayarda Editör."))
        assertFalse(b.metin, b.metin.contains("bilgisayar başındaydın"))

        // Sürerken: "…'ten beri bilgisayar başındasın".
        val surer = pcGun(GUN, pc, girdi(simdi = an("2026-03-12T16:41")))
        val c = GunAnlatisi.kur(surer.ozet, surer.plan, surer.halka)
        assertTrue(c.metin, c.metin.contains("14:00'ten beri bilgisayar başındasın; çoğu Editör."))

        // PC çalışmıyorsa hikâye değişmez.
        val yok = GunHesabi.hesapla(girdi(ekran = ekran))
        val d = GunAnlatisi.kur(yok.ozet, yok.plan, yok.halka)
        assertFalse(d.metin.contains("PC"))
    }

    @Test
    fun haftaPcOrtalamasi() {
        fun ozet(gun: LocalDate, pcDk: Int?) = GunHesabi.hesapla(girdi(tarih = gun)).ozet.copy(
            pc = pcDk?.let { PcGunOzeti(it, 0, emptyList(), emptyList(), null, null, null, null, null, false) },
        )
        val s = Hafta.sayilar(listOf(ozet(GUN.minusDays(2), 100), ozet(GUN.minusDays(1), 200), ozet(GUN, null)))
        assertEquals(150, s.pcDk)
        assertNull(Hafta.sayilar(listOf(ozet(GUN.minusDays(1), null))).pcDk)
        assertNotNull(s)
    }
}
