package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Günün hesabı: oturumlar, dilimler, gün sınırı, yaz saati, uyku, odak, adım, şarj, işler ve "o an". */
class GunHesabiTest {
    private fun hesap(g: GunGirdisi) = GunHesabi.hesapla(g)

    private val sabahOturumlari =
        oturum("2026-03-12T08:00", "2026-03-12T08:20", "ornek.sohbet", "ornek.akis") +
            listOf(EkranOlayi(an("2026-03-12T12:00"), EkranOlayTuru.EKRAN_ACILDI), EkranOlayi(an("2026-03-12T12:05"), EkranOlayTuru.EKRAN_KAPANDI))

    @Test
    fun oturumDilimleriVeSayilar() {
        val s = hesap(girdi(ekran = sabahOturumlari))
        val d = s.halka.ekranDilimleri
        // Kilit açıldıktan sonraki iki saniye ayrı dilim değil; uygulamasız oturum kilit ekranı dilimidir.
        assertEquals(listOf("ornek.sohbet", "ornek.akis", null), d.map { it.paket })
        assertEquals(UygulamaTuru.MESAJ, d[0].tur)
        assertEquals("Sohbet", d[0].uygulamaAdi)
        assertEquals(an("2026-03-12T12:00"), d[2].basMs)
        assertEquals(25, s.ozet.ekranDk)
        assertEquals(2, s.ozet.elAlma)
        assertEquals(1, s.ozet.kilitAcma)
        assertEquals(setOf("ornek.sohbet", "ornek.akis"), s.ozet.enCokUygulamalar.map { it.paket }.toSet())
        assertEquals(setOf(UygulamaTuru.MESAJ, UygulamaTuru.SOSYAL), s.ozet.turSureleri.map { it.tur }.toSet())
        assertEquals(1.0, s.ozet.kapsam[Kaynak.EKRAN]!!, 1e-9)
        assertTrue(s.ozet.tamamlandi)
    }

    @Test
    fun kilitBilinmeyenTelefondaKilitAcmaBilinmez() {
        val olaylar = sabahOturumlari.filter { it.tur != EkranOlayTuru.KILIT_ACILDI }
        assertNull(hesap(girdi(ekran = olaylar)).ozet.kilitAcma)
    }

    @Test
    fun geceYarisiniAsanOturumIkiGuneBolunur() {
        val olaylar = oturum("2026-03-11T23:50", "2026-03-12T00:20", "ornek.video")
        val bugun = hesap(girdi(ekran = olaylar))
        assertEquals(20, bugun.ozet.ekranDk)
        assertEquals(0, bugun.ozet.elAlma)
        assertEquals(an("2026-03-12T00:00"), bugun.halka.ekranDilimleri.first().basMs)
        val dun = hesap(girdi(tarih = GUN.minusDays(1), ekran = olaylar))
        assertEquals(10, dun.ozet.ekranDk)
        assertEquals(1, dun.ozet.elAlma)
    }

    @Test
    fun kapanisOlayiKacarsaAcilisOturumuKapatir() {
        val olaylar = listOf(
            EkranOlayi(an("2026-03-12T10:00"), EkranOlayTuru.EKRAN_ACILDI),
            EkranOlayi(an("2026-03-12T10:05"), EkranOlayTuru.UYGULAMA, "ornek.sohbet"),
            EkranOlayi(an("2026-03-12T14:00"), EkranOlayTuru.ACILIS),
        )
        assertEquals(5, hesap(girdi(ekran = olaylar)).ozet.ekranDk)
    }

    @Test
    fun acikKalanOturumKapsamSonundaVeAzamiSuredeKapanir() {
        val olaylar = listOf(EkranOlayi(an("2026-03-12T10:00"), EkranOlayTuru.EKRAN_ACILDI))
        val simdi = an("2026-03-12T10:30")
        val s = hesap(girdi(simdi = simdi, ekran = olaylar, ekranKapsam = Aralik(an("2026-03-12T00:00"), simdi)))
        assertEquals(30, s.ozet.ekranDk)
        assertFalse(s.ozet.tamamlandi)
        val uzun = hesap(girdi(ekran = olaylar))
        assertEquals((GunHesabi.AZAMI_OTURUM_MS / 60_000).toInt(), uzun.ozet.ekranDk)
    }

    @Test
    fun ekranOlayiOlmayanEskiAndroidUygulamaOlaylarindanKurulur() {
        val olaylar = listOf(
            EkranOlayi(an("2026-03-12T09:00"), EkranOlayTuru.UYGULAMA, "ornek.sohbet"),
            EkranOlayi(an("2026-03-12T09:04"), EkranOlayTuru.UYGULAMA_ARKADA, "ornek.sohbet"),
            EkranOlayi(an("2026-03-12T09:04:02"), EkranOlayTuru.UYGULAMA, "ornek.akis"),
            EkranOlayi(an("2026-03-12T09:10"), EkranOlayTuru.UYGULAMA_ARKADA, "ornek.akis"),
        )
        val s = hesap(girdi(ekran = olaylar))
        assertEquals(10, s.ozet.ekranDk)
        assertEquals(1, s.ozet.elAlma)
        assertEquals(listOf("ornek.sohbet", "ornek.akis"), s.halka.ekranDilimleri.map { it.paket })
    }

    @Test
    fun yazSaatiGunleriVeSaatlikAdim() {
        for ((tarih, saat) in listOf(LocalDate.of(2026, 3, 29) to 23, LocalDate.of(2026, 10, 25) to 25, LocalDate.of(2026, 6, 1) to 24)) {
            val bas = tarih.atStartOfDay(BERLIN).toInstant().toEpochMilli()
            val son = tarih.plusDays(1).atStartOfDay(BERLIN).toInstant().toEpochMilli()
            // Saat başı okuma (uzun aralıklar saatlere dağıtılmaz; bkz. GozdenGecirmeTest).
            val adim = (0..saat).map { h -> AdimOrnegi(bas + h * 3_600_000L, 1000L + h * 100, (10 + h) * 3_600_000L, 3) }
            val s = hesap(girdi(tarih = tarih, dilim = BERLIN, simdi = son + 86_400_000L, adim = adim, adimKapsam = Aralik(bas, son + 1)))
            assertEquals(saat.toLong() * 3_600_000, s.halka.uzunlukMs)
            assertEquals(saat, s.halka.adimDilimleri.size)
            assertTrue(s.halka.adimDilimleri.all { it.adim == 100 })
            assertEquals(saat * 100, s.ozet.adim)
            assertEquals(0.5, s.halka.oran(bas + (son - bas) / 2), 1e-9)
        }
    }

    @Test
    fun adimSayaciYenidenBaslatmadaSifirlanir() {
        for (no in listOf(4, null)) {
            val adim = listOf(
                AdimOrnegi(an("2026-03-12T08:00"), 5000, 10 * 3_600_000L, 3),
                AdimOrnegi(an("2026-03-12T10:00"), 6000, 12 * 3_600_000L, 3),
                AdimOrnegi(an("2026-03-12T12:00"), 7000, 14 * 3_600_000L, 3),
                // 13:00'te yeniden başladı; 14:00 okuması açılıştan beri 300 adım.
                AdimOrnegi(an("2026-03-12T14:00"), 300, 3_600_000L, no),
            )
            val s = hesap(girdi(adim = adim))
            assertEquals(2300, s.ozet.adim)
            val saatlik = s.halka.adimDilimleri.associate { it.basMs to it.adim }
            assertEquals(500, saatlik[an("2026-03-12T08:00")])
            assertEquals(0, saatlik[an("2026-03-12T12:00")])
            assertEquals(300, saatlik[an("2026-03-12T13:00")])
        }
    }

    @Test
    fun saatGeriAlinsaDaAdimAraligiDogru() {
        // Duvar saati 10:00'dan sonra bir saat geri alındı; gerçek geçen süre 90 dakika (elapsedRealtime).
        val adim = listOf(
            AdimOrnegi(an("2026-03-12T10:00"), 1000, 5 * 3_600_000L, 3),
            AdimOrnegi(an("2026-03-12T10:30"), 1600, 5 * 3_600_000L + 90 * 60_000L, 3),
        )
        val saatlik = hesap(girdi(adim = adim)).halka.adimDilimleri.associate { it.basMs to it.adim }
        assertEquals(400, saatlik[an("2026-03-12T09:00")])
        assertEquals(200, saatlik[an("2026-03-12T10:00")])
    }

    @Test
    fun tekOkumaYalnizTabandirAdimBilinmez() {
        val s = hesap(girdi(adim = listOf(AdimOrnegi(an("2026-03-12T10:00"), 1000, 5 * 3_600_000L, 3))))
        assertNull(s.ozet.adim)
    }

    // ---- uyku ------------------------------------------------------------------------------------------------

    private val geceOturumlari =
        oturum("2026-03-11T18:00", "2026-03-11T18:10", "ornek.akis") +
            oturum("2026-03-11T23:00", "2026-03-11T23:30", "ornek.video") +
            oturum("2026-03-12T03:00", "2026-03-12T03:02", "ornek.sohbet") +
            oturum("2026-03-12T07:15", "2026-03-12T07:30", "ornek.sohbet") +
            oturum("2026-03-12T12:00", "2026-03-12T12:10", "ornek.akis")

    @Test
    fun uykuKisaBakisaRagmenTekBlokSarjGuveniArtirir() {
        val sarj = listOf(SarjOlayi(an("2026-03-11T23:20"), true), SarjOlayi(an("2026-03-12T07:20"), false))
        val s = hesap(girdi(ekran = geceOturumlari, sarj = sarj))
        val u = s.ozet.uyku!!
        assertEquals(an("2026-03-11T23:30"), u.basMs)
        assertEquals(an("2026-03-12T07:15"), u.bitMs)
        assertEquals(1, u.kesintiSayisi)
        assertEquals(Guven.YUKSEK, u.guven)
        assertEquals(zaman("2026-03-12T07:15"), s.ozet.ilkElAlma)
        assertEquals(465, s.ozet.uykuDk)
        // Şarj dilimi gün sınırında kırpılır: 00:00-07:20.
        assertEquals(440, s.ozet.sarjDk)
        // Halka: önceki gece kırpılmadan; oran gün başına kırpar.
        assertEquals(an("2026-03-11T23:30"), s.halka.uykular.single().basMs)
        assertEquals(0.0, s.halka.oran(s.halka.uykular.single().basMs), 1e-9)
        assertEquals(Guven.ORTA, hesap(girdi(ekran = geceOturumlari)).ozet.uyku!!.guven)
    }

    @Test
    fun geceHareketliyseUykuGuveniDuser() {
        val adim = listOf(
            AdimOrnegi(an("2026-03-11T23:30"), 100, 3_600_000L, 1),
            AdimOrnegi(an("2026-03-12T07:00"), 3100, 3_600_000L + 450 * 60_000L, 1),
        )
        assertEquals(Guven.DUSUK, hesap(girdi(ekran = geceOturumlari, adim = adim)).ozet.uyku!!.guven)
    }

    @Test
    fun kapsamBasinaDayananBoslukUykuSayilmaz() {
        val olaylar = oturum("2026-03-12T07:00", "2026-03-12T07:10", "ornek.sohbet")
        val s = hesap(girdi(ekran = olaylar, ekranKapsam = Aralik(an("2026-03-12T01:00"), an("2026-03-14T12:00"))))
        assertNull(s.ozet.uyku)
        assertEquals(zaman("2026-03-12T07:00"), s.ozet.ilkElAlma)
    }

    @Test
    fun sonKullanimSonrakiGecedenGelir() {
        val olaylar = geceOturumlari + oturum("2026-03-12T23:40", "2026-03-13T00:35", "ornek.video") + oturum("2026-03-13T07:30", "2026-03-13T07:40", "ornek.sohbet")
        val s = hesap(girdi(ekran = olaylar))
        assertEquals(zaman("2026-03-13T00:35"), s.ozet.sonKullanim)
        assertEquals(24 * 60 + 35, s.ozet.sonKullanimDk)
        // Bugün bitmeden son kullanım söylenmez.
        val simdi = an("2026-03-12T22:00")
        assertNull(hesap(girdi(ekran = olaylar, simdi = simdi, ekranKapsam = Aralik(an("2026-03-10T00:00"), simdi))).ozet.sonKullanim)
    }

    @Test
    fun telefonHenuzElAlinmadiysaUykuSuruyor() {
        val olaylar = oturum("2026-03-11T18:00", "2026-03-11T18:10", "ornek.akis") + oturum("2026-03-11T23:00", "2026-03-11T23:30", "ornek.video")
        val simdi = an("2026-03-12T06:30")
        val s = hesap(girdi(ekran = olaylar, simdi = simdi, ekranKapsam = Aralik(an("2026-03-10T00:00"), simdi)))
        val u = s.ozet.uyku!!
        assertTrue(u.suruyor)
        assertEquals(simdi, u.bitMs)
        assertNull(s.ozet.ilkElAlma)
    }

    // ---- odak ------------------------------------------------------------------------------------------------

    private val odakOturumlari =
        oturum("2026-03-12T09:00", "2026-03-12T09:05", "ornek.sohbet") +
            oturum("2026-03-12T10:30", "2026-03-12T10:35", "ornek.sohbet") +
            oturum("2026-03-12T10:50", "2026-03-12T10:55", "ornek.akis")
    private val ogle = an("2026-03-12T12:00")
    private val ogleKapsami = Aralik(an("2026-03-12T00:00"), ogle)

    @Test
    fun odakBloklariVeHareket() {
        val adim = listOf(
            AdimOrnegi(an("2026-03-12T09:00"), 1000, 5 * 3_600_000L, 2),
            // 90 dakikada 3.000 adım: dakikada 33 (yürüyüş).
            AdimOrnegi(an("2026-03-12T10:30"), 4000, 6 * 3_600_000L + 30 * 60_000L, 2),
        )
        val s = hesap(girdi(simdi = ogle, ekran = odakOturumlari, ekranKapsam = ogleKapsami, adim = adim, adimKapsam = ogleKapsami))
        val o = s.halka.odakBloklari
        assertEquals(2, o.size)
        assertEquals(an("2026-03-12T09:05"), o[0].basMs)
        assertEquals(85, o[0].sureDk)
        assertEquals(OdakTuru.HAREKETLI, o[0].tur)
        assertEquals(65, o[1].sureDk)
        assertEquals(85, s.ozet.enUzunOdakDk)
        assertEquals(150, s.ozet.odakDk)
        val sessiz = hesap(girdi(simdi = ogle, ekran = odakOturumlari, ekranKapsam = ogleKapsami)).halka.odakBloklari
        assertEquals(OdakTuru.SESSIZ, sessiz[0].tur)
        assertNull(sessiz[0].adim)
    }

    @Test
    fun uykuOdakSayilmaz() {
        val s = hesap(girdi(ekran = geceOturumlari))
        assertTrue(s.halka.odakBloklari.none { it.basMs < an("2026-03-12T07:15") })
        // 07:30-12:00 sessiz ara odaktır.
        assertEquals(an("2026-03-12T07:30"), s.halka.odakBloklari.first().basMs)
    }

    // ---- kaynaksız ve boş gün --------------------------------------------------------------------------------

    @Test
    fun izinYoksaSayilarBilinmez() {
        val s = hesap(girdi())
        assertNull(s.ozet.ekranDk)
        assertNull(s.ozet.elAlma)
        assertNull(s.ozet.adim)
        assertNull(s.ozet.uyku)
        assertNull(s.ozet.bitenIs)
        assertNull(s.plan)
        assertTrue(s.halka.kapsam.isEmpty())
        assertTrue(s.ozet.bos)
        assertEquals(AnTuru.BILINMIYOR, s.halka.neYapiyordu(an("2026-03-12T10:00")).tur)
    }

    @Test
    fun gozlenenAmaKullanilmayanGunSifirdir() {
        val s = hesap(girdi(ekran = emptyList()))
        assertEquals(0, s.ozet.ekranDk)
        assertEquals(0, s.ozet.elAlma)
        assertFalse(s.ozet.bos)
        assertEquals(AnTuru.ARA, s.halka.neYapiyordu(an("2026-03-12T10:00")).tur)
    }

    @Test
    fun kapsamDisindakiGunBilinmez() {
        val s = hesap(girdi(ekran = emptyList(), ekranKapsam = Aralik(an("2026-03-13T00:00"), an("2026-03-14T00:00"))))
        assertNull(s.ozet.ekranDk)
        assertEquals(0.0, s.ozet.kapsam[Kaynak.EKRAN]!!, 1e-9)
    }

    @Test
    fun gelecekGunBostur() {
        val s = hesap(girdi(tarih = GUN.plusDays(5), ekran = emptyList(), ajanda = AjandaVerisi(emptyList(), emptyList(), emptyList())))
        assertTrue(s.ozet.bos)
        assertEquals(AnTuru.GELECEK, s.halka.neYapiyordu(s.halka.basMs + 1).tur)
    }

    // ---- "o an ne yapıyordu" ---------------------------------------------------------------------------------

    @Test
    fun anCevaplari() {
        val ajanda = AjandaVerisi(
            gunun = listOf(isi("a", saat = "15:00", durum = IsDurumu.TAMAM, baslik = "Kargo teslimi")),
            tumu = emptyList(),
            olaylar = listOf(IsOlayi(an("2026-03-12T15:00"), IsOlayTuru.BITTI, "a", kesin = true)),
        )
        val ekran = geceOturumlari.filter { it.anMs < an("2026-03-12T11:00") } + sabahOturumlari +
            oturum("2026-03-12T08:30", "2026-03-12T08:35", "ornek.akis")
        val h = hesap(girdi(ekran = ekran, ajanda = ajanda)).halka
        val telefon = h.neYapiyordu(an("2026-03-12T08:05"))
        assertEquals(AnTuru.TELEFON, telefon.tur)
        assertEquals("Telefondaydın", telefon.baslik)
        assertEquals("ornek.sohbet", telefon.uygulama?.paket)
        assertTrue(telefon.ayrinti!!.startsWith("Sohbet · Mesajlaşma · 08:00"))
        assertEquals(AnTuru.KILIT_EKRANI, h.neYapiyordu(an("2026-03-12T12:02")).tur)
        val uyku = h.neYapiyordu(an("2026-03-12T02:00"))
        assertEquals(AnTuru.UYKU, uyku.tur)
        assertEquals("Uyuyordun (tahmini)", uyku.baslik)
        val is_ = h.neYapiyordu(an("2026-03-12T15:01"))
        assertEquals(AnTuru.IS_BITTI, is_.tur)
        assertEquals("“Kargo teslimi” bitti", is_.baslik)
        assertEquals(AnTuru.ODAK, h.neYapiyordu(an("2026-03-12T10:00")).tur)
        assertEquals("Telefona dokunmadın", h.neYapiyordu(an("2026-03-12T10:00")).baslik)
        assertEquals(AnTuru.ARA, h.neYapiyordu(an("2026-03-12T08:25")).tur)
        assertEquals(AnTuru.GELECEK, h.neYapiyordu(an("2026-03-20T08:25")).tur)
    }

    // ---- işler -----------------------------------------------------------------------------------------------

    private fun ajandaGunu(): AjandaVerisi {
        val gunun = listOf(
            isi("a", saat = "10:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T10:20")),
            isi("b", saat = "14:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T14:05")),
            isi("c", saat = "16:00", tur = IsTuru.RANDEVU),
            isi("d", saat = "11:00", durum = IsDurumu.TAMAM, tur = IsTuru.NOT, guncelleme = an("2026-03-12T11:00")),
            isi("e", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T19:00")),
            isi("f", saat = "09:00", durum = IsDurumu.IPTAL),
            isi("t", saat = "09:30", durum = IsDurumu.TAMAM, taslak = true, guncelleme = an("2026-03-12T09:30")),
        )
        val tumu = gunun + listOf(
            isi("x", gun = GUN.plusDays(1), saat = "13:00", baslik = "Kitap iadesi"),
            isi("y", gun = GUN.minusDays(1), durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T09:15")),
            isi("z", durum = IsDurumu.ACIK),
            isi("w", gun = GUN.minusDays(2), durum = IsDurumu.ACIK),
            isi("eski", gun = GUN.minusDays(9), durum = IsDurumu.TAMAM, guncelleme = an("2026-03-03T10:00")),
        )
        val olaylar = listOf(
            IsOlayi(an("2026-03-12T10:20"), IsOlayTuru.BITTI, "a", an("2026-03-12T10:00"), null, true),
            IsOlayi(an("2026-03-12T08:00"), IsOlayTuru.ERTELENDI, "a", an("2026-03-12T09:30"), an("2026-03-12T10:00"), true),
            IsOlayi(an("2026-03-12T18:00"), IsOlayTuru.BITTI, "e", an("2026-03-12T00:00"), null, true),
            IsOlayi(an("2026-03-12T12:00"), IsOlayTuru.ERTELENDI, "x", an("2026-03-12T13:00"), an("2026-03-13T13:00"), true),
            IsOlayi(an("2026-03-12T09:10"), IsOlayTuru.BITTI, "y", null, null, true),
            IsOlayi(an("2026-03-12T11:00"), IsOlayTuru.BITTI, "z", null, null, true),
            IsOlayi(an("2026-03-12T11:30"), IsOlayTuru.YENIDEN_ACILDI, "z", null, null, true),
            IsOlayi(an("2026-03-12T17:00"), IsOlayTuru.BITTI, "w", null, null, true),
        )
        return AjandaVerisi(gunun, tumu, olaylar)
    }

    @Test
    fun planIleGercek() {
        val s = hesap(girdi(ajanda = ajandaGunu()))
        val p = s.plan!!
        assertEquals(listOf("f", "a", "b", "c", "e"), p.satirlar.map { it.kimlik })
        assertEquals(4, p.planli)
        assertEquals(3, p.biten)
        assertEquals(1, p.kalan)
        assertEquals(1, p.iptal)
        val a = p.satirlar.first { it.kimlik == "a" }
        assertEquals(20, a.farkDk)
        assertTrue(a.bitisKesin)
        // a'nın saati aynı gün 09:30'dan 10:00'a kaydı: taşınma değil, gün içi kaydırma.
        assertEquals(0, a.ertelemeSayisi)
        assertEquals(1, a.gunIciKaydirma)
        assertEquals(emptyList<java.time.LocalDate>(), a.tasindigiGunler)
        val b = p.satirlar.first { it.kimlik == "b" }
        assertEquals(5, b.farkDk)
        assertFalse(b.bitisKesin)
        assertNull(p.satirlar.first { it.kimlik == "e" }.farkDk)
        assertEquals(1, p.zamaninda)
        assertEquals(1, p.gec)
        assertEquals(13, p.ortalamaFarkDk)
        assertEquals(listOf("x"), p.ertelemeler.map { it.kimlik })
        assertEquals("Kitap iadesi", p.ertelemeler.single().baslik)
        assertEquals(1, p.ertelemeSayisi)
        assertEquals(1, p.gunIciKaydirma)
        assertEquals(1, s.ozet.erteleme)
        // Saatli: f iptal; a (+20), b (+5, tahmini an), c açık. Vaktinde (±15): b.
        assertEquals(3, s.ozet.saatliIs)
        assertEquals(1, s.ozet.vaktindeBiten)
        // Kesin bitişi olanlar: y 09:10, a 10:20, e 18:00 (z yeniden açıldı, w şimdi açık, b'nin anı tahmini).
        assertEquals(listOf(9 * 60 + 10, 10 * 60 + 20, 18 * 60), s.ozet.bitisDakikalari.sorted())
        assertEquals(listOf(SaatliFark(10 * 60, 20)), s.ozet.saatliFarklar)
        // Tarihsiz: z yeniden açıldı; e saatsiz ama tarihli.
        assertEquals(0, s.ozet.tarihsizBiten)
    }

    @Test
    fun tasindigiGunlerSiraliVeTekrarsiz() {
        val a = AjandaVerisi(
            gunun = listOf(isi("k", saat = "10:00")),
            tumu = emptyList(),
            olaylar = listOf(
                IsOlayi(an("2026-03-09T21:00"), IsOlayTuru.ERTELENDI, "k", an("2026-03-09T10:00"), an("2026-03-11T10:00"), true),
                IsOlayi(an("2026-03-11T08:00"), IsOlayTuru.ERTELENDI, "k", an("2026-03-11T10:00"), an("2026-03-11T15:00"), true),
                IsOlayi(an("2026-03-11T21:00"), IsOlayTuru.ERTELENDI, "k", an("2026-03-11T15:00"), an("2026-03-12T10:00"), true),
            ),
        )
        val k = GunHesabi.planGercek(a, GUN, IST, Aralik(an("2026-03-12T00:00"), an("2026-03-13T00:00"))).satirlar.single()
        assertEquals(2, k.ertelemeSayisi)
        assertEquals(listOf(GUN.minusDays(3), GUN.minusDays(1)), k.tasindigiGunler)
        assertEquals(0, k.gunIciKaydirma)
    }

    @Test
    fun aksamEkraniOnSekizdenSonra() {
        val ekran = oturum("2026-03-12T17:30", "2026-03-12T18:30", "ornek.sohbet") +
            oturum("2026-03-12T22:00", "2026-03-12T22:20", "ornek.video")
        val s = hesap(girdi(ekran = ekran))
        assertEquals(50, s.ozet.aksamEkranDk)
        // Gün bitmeden akşam ekranı bilinmez.
        assertNull(hesap(girdi(ekran = ekran, simdi = an("2026-03-12T21:00"))).ozet.aksamEkranDk)
    }

    @Test
    fun bitenIslerGunlukVeTahminiAnlarla() {
        val s = hesap(girdi(ajanda = ajandaGunu()))
        val b = s.halka.bitenIsler
        // y: dünün işi bugün bitti; z: yeniden açıldı; w: şimdi açık (bitiş geçersiz); not ve taslak sayılmaz.
        assertEquals(listOf("y", "a", "b", "e"), b.map { it.kimlik })
        assertEquals(an("2026-03-12T09:10"), b[0].anMs)
        assertFalse(b.first { it.kimlik == "b" }.kesin)
        assertEquals(an("2026-03-12T18:00"), b.first { it.kimlik == "e" }.anMs)
        assertEquals(4, s.ozet.bitenIs)
        assertEquals(3, s.ozet.planliBiten)
    }

    @Test
    fun tekrarOrneginBitisiSeriAdiyla() {
        val ajanda = AjandaVerisi(
            gunun = emptyList(),
            tumu = listOf(isi("v", gun = GUN.minusDays(20), saat = "09:00", baslik = "Vitamin", tekrarli = true)),
            olaylar = listOf(IsOlayi(an("2026-03-12T00:30"), IsOlayTuru.BITTI, "v@2026-03-11", null, null, true)),
        )
        val b = hesap(girdi(ajanda = ajanda)).halka.bitenIsler.single()
        assertEquals("Vitamin", b.baslik)
        assertEquals(an("2026-03-11T09:00"), b.planMs)
    }
}
