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
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Bağımsız gözden geçirmenin bulgularının gerileme testleri (A–F; her biri düzeltmeden önce kırmızıydı): günlükte izi
 * olmayan bitişler, kapalı dönemin kapsam sayılması, önbelleğin toplamadan sağ çıkması, silme ile toplamanın
 * eşzamanlılığı, uzun adım aralıkları ve küçükler.
 */
class GozdenGecirmeTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val sa = 3_600_000L
    private val saat = SabitSaat(zaman("2026-03-12T09:00"))
    private val kullanim = SahteKullanim()
    private val adim = SahteAdim(okuma = null)
    private val sarj = SahteSarj()
    private val ajanda = SahteAjanda()
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val motor by lazy { GozlemMotoru(depo, GozlemKaynaklari(kullanim, adim, sarj, ajanda), saat) }

    private fun hesap(g: GunGirdisi) = GunHesabi.hesapla(g)

    // =============================================================================================================
    // A. Günlükte izi olmayan bitişler
    // =============================================================================================================

    @Test
    fun tekrarOrnegininGunluksuzBitisiAnsizVeKendiGununde() {
        // Her gün 09:00'daki tekrarlı işin 6 Mart örneği bitmiş; günlükte izi yok. Örnek serinin güncelleme anını
        // taşır: seri en son 12 Mart'ta (o günün örneği bitirilince) değişti.
        val gun = GUN.minusDays(6)
        val seriAni = an("2026-03-12T08:55")
        val seri = isi("v", gun = GUN.minusDays(30), saat = "09:00", baslik = "Vitamin", tekrarli = true, guncelleme = seriAni)
        val ornek = isi("v", gun = gun, saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Vitamin", ornek = gun.toString(), guncelleme = seriAni)
        val s = hesap(girdi(tarih = gun, ajanda = AjandaVerisi(listOf(ornek), listOf(seri), emptyList())))
        val satir = s.plan!!.satirlar.single()
        assertEquals(IsDurumu.TAMAM, satir.durum)
        assertNull(satir.bitisMs)
        assertNull(satir.farkDk)
        assertFalse(satir.bitisKesin)
        assertEquals(0, s.plan!!.gec)
        val b = s.halka.bitenIsler.single()
        assertEquals("v@$gun", b.kimlik)
        assertNull(b.anMs)
        assertFalse(b.gozlendi)
        assertEquals(1, s.ozet.bitenIs)
        assertEquals(0, s.ozet.gozlenenBiten)
        // Bitiş saati bilinmeyen iş plan serisinde ne tuttu ne kaçtı sayılır: gün nötr.
        assertEquals(0, s.ozet.saatliIs)
        assertEquals(0, s.ozet.vaktindeBiten)
        // Önceden işaretlenmiş gelecek örnek, günü gelmeden "bitti" sayılmaz.
        val yarin = GUN.plusDays(3)
        val gelecek = ornek.copy(ornekTarihi = yarin.toString(), gun = yarin)
        val g = hesap(girdi(tarih = yarin, ajanda = AjandaVerisi(listOf(gelecek), listOf(seri), emptyList())))
        assertEquals(0, g.ozet.bitenIs)
        assertEquals(1, g.ozet.planliBiten)
        // Serinin değiştiği gün bu örneği "o gün bitti" saymaz.
        val degisimGunu = hesap(girdi(ajanda = AjandaVerisi(emptyList(), listOf(seri), emptyList())))
        assertEquals(0, degisimGunu.ozet.bitenIs)
    }

    @Test
    fun ansizBitisKendiGunundeGozlenmisSayilir() {
        // 11 Mart örneğinin bitişi 12 Mart'ta fark edildi (başka cihazda yapılmış): günlükte "ansız bitti".
        val gun = GUN.minusDays(1)
        val seri = isi("v", gun = GUN.minusDays(30), saat = "09:00", baslik = "Vitamin", tekrarli = true)
        val ornek = isi("v", gun = gun, saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Vitamin", ornek = gun.toString())
        val olay = IsOlayi(an("2026-03-12T13:00"), IsOlayTuru.BITTI_ANSIZ, "v@$gun", an("2026-03-11T09:00"), null, false)
        val s = hesap(girdi(tarih = gun, ajanda = AjandaVerisi(listOf(ornek), listOf(seri), listOf(olay))))
        val b = s.halka.bitenIsler.single()
        assertNull(b.anMs)
        assertTrue(b.gozlendi)
        assertEquals(1, s.ozet.gozlenenBiten)
        assertNull(s.plan!!.satirlar.single().bitisMs)
        assertNull(s.plan!!.satirlar.single().farkDk)
        assertEquals(0, s.ozet.saatliIs)
        // Fark edildiği gün (12 Mart) bitiş günü değildir.
        val fark = hesap(girdi(ajanda = AjandaVerisi(emptyList(), listOf(seri), listOf(olay))))
        assertEquals(0, fark.ozet.bitenIs)
        // Sonradan yeniden açılırsa bitiş geçersizdir.
        val acildi = IsOlayi(an("2026-03-12T14:00"), IsOlayTuru.YENIDEN_ACILDI, "v@$gun", null, null, true)
        val acik = hesap(girdi(tarih = gun, ajanda = AjandaVerisi(listOf(ornek.copy(durum = IsDurumu.ACIK)), listOf(seri), listOf(olay, acildi))))
        assertEquals(0, acik.ozet.bitenIs)
    }

    @Test
    fun bitirmeSerisiYalnizGozlenenBitisleriSayar() {
        // Motor izlemeye başlamadan önceki günlerin bitişleri kayıttan kestirilir: seriye sayılmaz.
        val bas = LocalDate.of(2026, 3, 1)
        val gunler = (0..9).map { n -> ozet(bas.plusDays(n.toLong()), bitenIs = 2).copy(gozlenenBiten = if (n < 7) 0 else 2) }
        val seri = Seriler.hesapla(gunler, bas.plusDays(10)).first { it.tur == SeriTuru.IS }
        assertEquals(3, seri.guncel)
        assertEquals(3, seri.enUzun)
    }

    @Test
    fun gunluksuzBitisGununDisindaysaAnVerilmez() {
        val gun = GUN.minusDays(6)
        val i = isi("k", gun = gun, saat = "10:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T08:00"))
        val satir = hesap(girdi(tarih = gun, ajanda = AjandaVerisi(listOf(i), listOf(i), emptyList()))).plan!!.satirlar.single()
        assertEquals(IsDurumu.TAMAM, satir.durum)
        assertNull(satir.bitisMs)
        assertNull(satir.farkDk)
        // Kaydın son değişimi kendi günündeyse an tahmini olarak verilir.
        val j = i.copy(guncellemeMs = an("2026-03-06T10:20"))
        val t = hesap(girdi(tarih = gun, ajanda = AjandaVerisi(listOf(j), listOf(j), emptyList()))).plan!!.satirlar.single()
        assertEquals(20, t.farkDk)
        assertFalse(t.bitisKesin)
    }

    @Test
    fun eskidenBitmisKayitDuzenlenincenBugunBitmisSayilmaz() {
        val eskiGun = GUN.minusDays(5)
        val eski = isi("e", gun = eskiGun, durum = IsDurumu.TAMAM, guncelleme = an("2026-03-07T15:00"))
        ajanda.tum = listOf(eski)
        ajanda.gunler[eskiGun] = listOf(eski)
        motor.topla()
        assertEquals(0, motor.gun().ozet.bitenIs)
        // PC'de ya da asistanla toplu düzenleme: durum aynı, güncelleme anı bugün.
        val duzenli = eski.copy(baslik = "Yeni ad", guncellemeMs = an("2026-03-12T09:30"))
        ajanda.tum = listOf(duzenli)
        ajanda.gunler[eskiGun] = listOf(duzenli)
        saat.simdi = zaman("2026-03-12T10:00")
        motor.topla()
        assertEquals(0, motor.gun().ozet.bitenIs)
        val o = motor.gun(eskiGun)
        assertEquals(1, o.ozet.bitenIs)
        assertEquals(0, o.ozet.gozlenenBiten)
        assertEquals(an("2026-03-07T15:00"), o.halka.bitenIsler.single().anMs)
        assertEquals("Yeni ad", o.halka.bitenIsler.single().baslik)
    }

    @Test
    fun enCokBitenRekoruYalnizGozlenenBitisleriSayar() {
        val bas = LocalDate.of(2026, 3, 1)
        val gunler = (0..9).map { n ->
            ozet(bas.plusDays(n.toLong()), bitenIs = if (n == 4) 40 else 3).copy(gozlenenBiten = if (n == 4) 2 else 3)
        }
        val r = Rekorlar.hesapla(gunler, bas.plusDays(10)).first { it.tur == RekorTuru.EN_COK_BITEN }
        assertEquals(3, r.deger)
    }

    // =============================================================================================================
    // B. Kapalı dönem gözlenmiş sayılmaz
    // =============================================================================================================

    /** [GozlemMotoruTest] ile aynı iki toplama: 11 Mart gecesi ve 12 Mart sabahı; son toplama 12 Mart 10:00. */
    private fun doldur() {
        adim.okuma = AdimOkumasi(1000, 3 * sa, 5)
        kullanim.olaylar.addAll(oturum("2026-03-11T22:30", "2026-03-11T23:10", "ornek.video"))
        kullanim.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
        kullanim.olaylar.addAll(oturum("2026-03-12T08:40", "2026-03-12T08:50", "ornek.akis"))
        motor.topla()
        saat.simdi = zaman("2026-03-12T10:00")
        adim.okuma = AdimOkumasi(1600, 4 * sa, 5)
        kullanim.olaylar.addAll(oturum("2026-03-12T09:18", "2026-03-12T09:21", "ornek.sohbet"))
        motor.topla()
    }

    @Test
    fun kapaliDonemGozlenmisSayilmaz() {
        doldur()
        motor.kaynagiAc(Kaynak.EKRAN, false)
        saat.simdi = zaman("2026-03-14T10:00")
        motor.topla()
        motor.kaynagiAc(Kaynak.EKRAN, true)
        // Kapalıyken telefonda olanlar sistemde dursa da geri doldurulmaz.
        kullanim.olaylar.addAll(oturum("2026-03-13T12:00", "2026-03-13T12:30", "ornek.akis"))
        kullanim.olaylar.addAll(oturum("2026-03-14T10:30", "2026-03-14T10:40", "ornek.sohbet"))
        saat.simdi = zaman("2026-03-14T11:00")
        motor.topla()
        saat.simdi = zaman("2026-03-16T12:00")

        // 13 Mart bütünüyle kapalı dönemde: sıfır değil, bilinmiyor.
        val kapali = motor.gun(GUN.plusDays(1))
        assertNull(kapali.ozet.ekranDk)
        assertNull(kapali.ozet.elAlma)
        assertNull(kapali.ozet.enUzunOdakDk)
        assertEquals(0.0, kapali.ozet.kapsam[Kaynak.EKRAN] ?: 0.0, 1e-9)
        assertTrue(kapali.halka.odakBloklari.isEmpty())

        // 12 Mart 10:00'a dek gözlendi; sonrası bilinmiyor (telefonsuz ara uydurulmaz).
        val kapanan = motor.gun(GUN)
        assertEquals(33, kapanan.ozet.ekranDk)
        assertEquals(10.0 / 24, kapanan.ozet.kapsam[Kaynak.EKRAN]!!, 1e-3)
        assertTrue(kapanan.halka.odakBloklari.none { it.bitMs > an("2026-03-12T10:00") })
        assertEquals(AnTuru.BILINMIYOR, motor.neYapiyordu(zaman("2026-03-12T15:00")).tur)

        // 14 Mart yeniden açıldığı andan sonra gözlendi; başa dayanan boşluk uyku ya da odak değildir.
        val acilan = motor.gun(GUN.plusDays(2))
        assertEquals(10, acilan.ozet.ekranDk)
        assertEquals(an("2026-03-14T10:00"), acilan.halka.kapsamlar[Kaynak.EKRAN]!!.single().basMs)
        assertNull(acilan.ozet.uyku)
        assertTrue(acilan.halka.odakBloklari.none { it.basMs < an("2026-03-14T10:40") })

        // Sahte "ölçülü ekran" serisi yok.
        assertEquals(0, motor.seriler().first { it.tur == SeriTuru.EKRAN }.enUzun)
    }

    @Test
    fun yenidenAcilanDonemEkranAcikkenBaslar() {
        // Kaynak 10:00'da, kullanıcı uygulamadayken (ekran açık) yeniden açıldı: ekranın açılış olayı kapalı dönemde
        // kaldı. Dönemin başından ilk kapanışa dek ekran açıktı.
        val olaylar = listOf(
            EkranOlayi(an("2026-03-12T10:05"), EkranOlayTuru.UYGULAMA, "ornek.sohbet"),
            EkranOlayi(an("2026-03-12T10:20"), EkranOlayTuru.EKRAN_KAPANDI),
        ) + oturum("2026-03-12T11:00", "2026-03-12T11:10", "ornek.akis")
        val donemler = listOf(
            Aralik(an("2026-03-11T08:00"), an("2026-03-11T20:00")),
            Aralik(an("2026-03-12T10:00"), an("2026-03-14T12:00")),
        )
        val s = hesap(girdi().copy(ekran = KaynakVerisi(olaylar, null, donemler)))
        assertEquals(30, s.ozet.ekranDk)
        assertEquals(2, s.ozet.elAlma)
        assertEquals(an("2026-03-12T10:00"), s.halka.ekranDilimleri.first().basMs)
    }

    @Test
    fun kapaliDonemdeAtilanAdimlarGeriGelmez() {
        adim.okuma = AdimOkumasi(1000, 10 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-12T10:00")
        adim.okuma = AdimOkumasi(1500, 11 * sa, 5)
        motor.topla()
        motor.kaynagiAc(Kaynak.ADIM, false)
        // İki gün kapalı; sayaç bu arada 9.000 adım ilerledi.
        saat.simdi = zaman("2026-03-14T10:00")
        motor.kaynagiAc(Kaynak.ADIM, true)
        adim.okuma = AdimOkumasi(10_500, 59 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-14T11:00")
        adim.okuma = AdimOkumasi(10_900, 60 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-16T12:00")
        assertEquals(500, motor.gun(GUN).ozet.adim)
        assertNull(motor.gun(GUN.plusDays(1)).ozet.adim)
        assertEquals(400, motor.gun(GUN.plusDays(2)).ozet.adim)
    }

    // =============================================================================================================
    // C. Önbellek toplamadan sağ çıkar
    // =============================================================================================================

    /** 20 günlük ekran geçmişi (her gün bir oturum) doğrudan depoya; son toplama 12 Mart 08:00. */
    private fun yirmiGun() {
        val ilk = GUN.minusDays(20)
        val olaylar = (0..20).flatMap { n ->
            val g = ilk.plusDays(n.toLong())
            oturum("${g}T07:30", "${g}T07:50", "ornek.sohbet")
        }
        kayit.ekranYaz(olaylar)
        kayit.uygulamaYaz(UYGULAMALAR.values)
        kayit.imlecYaz(Kaynak.EKRAN, GozlemKayitlari.Imlec(an("${ilk}T07:30"), an("2026-03-12T08:00")))
    }

    @Test
    fun toplamaBitmisGunleriYenidenHesaplatmaz() {
        yirmiGun()
        motor.topla()
        val ilkOzet = motor.kulis()
        val ilkTur = motor.gunHesabiSayisi.get()
        assertTrue("ilk açılış bütün günleri hesaplar: $ilkTur", ilkTur >= 21)
        val eskiGun = motor.gun(GUN.minusDays(5))

        saat.simdi = zaman("2026-03-12T09:01")
        kullanim.olaylar.addAll(oturum("2026-03-12T08:58", "2026-03-12T09:00", "ornek.akis"))
        motor.topla()
        val once = motor.gunHesabiSayisi.get()
        val ikinciOzet = motor.kulis()
        val ikinciTur = motor.gunHesabiSayisi.get() - once
        // Yalnız bugün, henüz kapanmamış dün ve haftanın gelecek üç günü (boş) hesaplanır.
        assertTrue("toplamadan sonra yeniden hesaplanan gün: $ikinciTur", ikinciTur <= 6)
        assertEquals(eskiGun.ozet, motor.gun(GUN.minusDays(5)).ozet)
        assertEquals(ilkOzet.rekorlar, ikinciOzet.rekorlar)
        // Yeni olay bugüne yansır.
        assertEquals(22, ikinciOzet.bugun.ozet.ekranDk)
        assertEquals(20, ilkOzet.bugun.ozet.ekranDk)
    }

    @Test
    fun ajandaDegisinceTelefonKismiYenidenHesaplanmaz() {
        yirmiGun()
        val gun = GUN.minusDays(5)
        val acik = isi("a", gun = gun, saat = "10:00", baslik = "Kitap iadesi")
        ajanda.tum = listOf(acik)
        ajanda.gunler[gun] = listOf(acik)
        motor.topla()
        motor.kulis()
        assertEquals(0, motor.gun(gun).ozet.planliBiten)
        val once = motor.gunHesabiSayisi.get()

        // Beş gün önceki iş şimdi işaretlendi.
        saat.simdi = zaman("2026-03-12T09:05")
        val bitti = acik.copy(durum = IsDurumu.TAMAM, guncellemeMs = an("2026-03-12T09:04"))
        ajanda.tum = listOf(bitti)
        ajanda.gunler[gun] = listOf(bitti)
        motor.ajandaDegisti()
        val g = motor.gun(gun)
        assertEquals(1, g.ozet.planliBiten)
        assertEquals(20, g.ozet.ekranDk)
        val k = motor.kulis()
        assertEquals(1, k.bugun.ozet.bitenIs)
        val fark = motor.gunHesabiSayisi.get() - once
        assertTrue("ajanda değişince telefon hesabı yinelenen gün: $fark", fark <= 6)
    }

    @Test
    fun ajandaYenilemeTamHesaplaAyni() {
        val ekran = oturum("2026-03-11T23:00", "2026-03-11T23:30", "ornek.video") +
            oturum("2026-03-12T07:15", "2026-03-12T07:30", "ornek.sohbet") +
            oturum("2026-03-12T12:00", "2026-03-12T12:10", "ornek.akis")
        val adim = listOf(AdimOrnegi(an("2026-03-12T09:00"), 1000, 5 * sa, 2), AdimOrnegi(an("2026-03-12T10:00"), 1700, 6 * sa, 2))
        val bos = AjandaVerisi(emptyList(), emptyList(), emptyList())
        val a = isi("a", saat = "10:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T10:20"))
        val b = isi("b", saat = "14:00")
        val dolu = AjandaVerisi(
            listOf(a, b), listOf(a, b),
            listOf(
                IsOlayi(an("2026-03-12T10:20"), IsOlayTuru.BITTI, "a", an("2026-03-12T10:00"), null, true),
                IsOlayi(an("2026-03-12T08:00"), IsOlayTuru.ERTELENDI, "b", an("2026-03-12T13:00"), an("2026-03-12T14:00"), true),
            ),
        )
        val g1 = girdi(ekran = ekran, adim = adim, sarj = listOf(SarjOlayi(an("2026-03-11T23:20"), true)), ajanda = bos)
        val g2 = g1.copy(ajanda = dolu)
        val g3 = g1.copy(ajanda = null)
        assertEquals(hesap(g2), GunHesabi.ajandaYenile(hesap(g1), g2))
        assertEquals(hesap(g3), GunHesabi.ajandaYenile(hesap(g2), g3))
        assertEquals(hesap(g2), GunHesabi.ajandaYenile(hesap(g3), g2))
        assertEquals(1, hesap(g2).ozet.bitenIs)
    }

    // =============================================================================================================
    // D. Silme ile toplama aynı kuyrukta
    // =============================================================================================================

    @Test
    fun silmeToplamaninOrtasinaDenkGelirseVeriGeriYazilmaz() {
        val okumada = CountDownLatch(1)
        val birak = CountDownLatch(1)
        val olaylar = oturum("2026-03-12T08:00", "2026-03-12T08:10", "ornek.sohbet")
        val yavas = object : KullanimOkuyucu {
            override fun izin() = IzinDurumu.VAR
            override fun olaylar(basMs: Long, bitMs: Long): List<EkranOlayi> {
                okumada.countDown()
                birak.await(10, TimeUnit.SECONDS)
                return olaylar.filter { it.anMs in basMs..bitMs }
            }
            override fun uygulama(paket: String) = UYGULAMALAR[paket]
        }
        val m = GozlemMotoru(depo, GozlemKaynaklari(kullanim = yavas), saat)
        val toplama = thread { m.topla() }
        assertTrue(okumada.await(10, TimeUnit.SECONDS))
        // Toplama kullanım olaylarını okurken kullanıcı geçmişi siliyor.
        val silme = thread { m.kaynagiSil(Kaynak.EKRAN) }
        silme.join(400)
        birak.countDown()
        toplama.join(10_000)
        silme.join(10_000)
        assertFalse(toplama.isAlive || silme.isAlive)
        assertTrue(kayit.ekran(0, Long.MAX_VALUE / 4).isEmpty())
        assertNull(kayit.imlec(Kaynak.EKRAN).sonMs)
        // Sonraki toplama silinen dönemi geri doldurmaz.
        saat.simdi = zaman("2026-03-12T09:30")
        m.topla()
        assertTrue(kayit.ekran(0, Long.MAX_VALUE / 4).isEmpty())
        assertNotNull(kayit.imlec(Kaynak.EKRAN).sonMs)
    }

    // =============================================================================================================
    // E. Uzun adım aralıkları
    // =============================================================================================================

    @Test
    fun uzunOkumaAraligiSaatlereDagitilmazGunSinirindaBelirsizdir() {
        // 11 Mart 21:00'de ve 12 Mart 09:00'da okundu (arada okunamadı): 1.200 adım, ne zaman atıldığı bilinmiyor.
        val adim = listOf(
            AdimOrnegi(an("2026-03-11T20:00"), 4000, 20 * sa, 1),
            AdimOrnegi(an("2026-03-11T21:00"), 5000, 21 * sa, 1),
            AdimOrnegi(an("2026-03-12T09:00"), 6200, 33 * sa, 1),
            AdimOrnegi(an("2026-03-12T10:00"), 6500, 34 * sa, 1),
        )
        val dun = hesap(girdi(tarih = GUN.minusDays(1), adim = adim))
        val bugun = hesap(girdi(adim = adim))
        // Saatlik dilimlere yalnız kısa aralıklar girer.
        assertEquals(1000, dun.halka.adimDilimleri.sumOf { it.adim })
        assertEquals(300, bugun.halka.adimDilimleri.sumOf { it.adim })
        assertEquals(0, bugun.halka.adimDilimleri.first { it.basMs == an("2026-03-12T03:00") }.adim)
        // Günün toplamı tahmini payı içerir (uyku bilinmiyorsa eşit dağılım); belirsiz kısım ayrıca verilir.
        assertEquals(1300, dun.ozet.adim)
        assertEquals(300, dun.ozet.adimBelirsiz)
        assertEquals(1200, bugun.ozet.adim)
        assertEquals(900, bugun.ozet.adimBelirsiz)
        assertEquals(listOf(AdimDilimi(an("2026-03-12T00:00"), an("2026-03-12T09:00"), 900)), bugun.halka.kabaAdimlar)
        assertNull(bugun.ozet.adimGuvenilir)
        // O saat sorulunca adım uydurulmaz.
        assertEquals(AnTuru.BILINMIYOR, bugun.halka.neYapiyordu(an("2026-03-12T03:30")).tur)
    }

    @Test
    fun uzunAraliginAdimlariUykuyaYazilmaz() {
        // Ekrandan uyku 23:30–07:15 biliniyor; 22:00–09:00 arası tek okuma aralığı, 1.300 adım: uyanık geçen 90 dakika
        // 11 Mart'ta, 105 dakika 12 Mart'ta.
        val ekran = oturum("2026-03-11T18:00", "2026-03-11T18:10", "ornek.akis") +
            oturum("2026-03-11T23:00", "2026-03-11T23:30", "ornek.video") +
            oturum("2026-03-12T07:15", "2026-03-12T07:30", "ornek.sohbet") +
            oturum("2026-03-12T12:00", "2026-03-12T12:10", "ornek.akis")
        val adim = listOf(AdimOrnegi(an("2026-03-11T22:00"), 1000, 22 * sa, 1), AdimOrnegi(an("2026-03-12T09:00"), 2300, 33 * sa, 1))
        val dun = hesap(girdi(tarih = GUN.minusDays(1), ekran = ekran, adim = adim))
        val bugun = hesap(girdi(ekran = ekran, adim = adim))
        assertEquals(an("2026-03-11T23:30"), bugun.ozet.uyku!!.basMs)
        assertEquals(600, dun.ozet.adim)
        assertEquals(700, bugun.ozet.adim)
        assertEquals(Guven.ORTA, bugun.ozet.uyku!!.guven)
    }

    @Test
    fun gunlerArasiOkumaAraligiGununPayiniKaybetmez() {
        // 12 Mart 20:00 ve 14 Mart 09:00'da okundu (37 saat, 4.000 adım): 12 Mart'ın dört saati payını alır.
        saat.simdi = zaman("2026-03-12T19:00")
        adim.okuma = AdimOkumasi(900, 19 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-12T20:00")
        adim.okuma = AdimOkumasi(1000, 20 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-14T09:00")
        adim.okuma = AdimOkumasi(5000, 57 * sa, 5)
        motor.topla()
        saat.simdi = zaman("2026-03-16T12:00")
        val o = motor.gun(GUN).ozet
        assertEquals(100 + 432, o.adim)
        assertEquals(432, o.adimBelirsiz)
    }

    @Test
    fun belirsizAdimRekorVeSeriSaymaz() {
        val bas = LocalDate.of(2026, 3, 1)
        val gunler = (0..9).map { n ->
            ozet(bas.plusDays(n.toLong()), adim = if (n == 5) 20_000 else 9000).copy(adimBelirsiz = if (n == 5) 15_000 else 0)
        }
        val bugun = bas.plusDays(10)
        assertEquals(9000, Rekorlar.hesapla(gunler, bugun).first { it.tur == RekorTuru.EN_COK_ADIM }.deger)
        val seri = Seriler.hesapla(gunler, bugun).first { it.tur == SeriTuru.ADIM }
        // 6 Mart'ın 20.000 adımının 15.000'i komşu günlere ait olabilir: seri orada kesilir.
        assertEquals(4, seri.guncel)
        assertEquals(5, seri.enUzun)
    }

    // =============================================================================================================
    // F. Küçükler
    // =============================================================================================================

    @Test
    fun saatIleriSicrayincaGecmisBudanmaz() {
        kullanim.olaylar.addAll(oturum("2026-03-12T08:00", "2026-03-12T08:10", "ornek.sohbet"))
        motor.topla()
        assertEquals(4, kayit.ekran(0, Long.MAX_VALUE / 4).size)
        // Saat yanlışlıkla iki yıl ileri alındı; iki toplama koştu.
        saat.simdi = zaman("2028-03-12T09:00")
        motor.topla()
        saat.simdi = zaman("2028-03-12T10:00")
        motor.topla()
        assertEquals(4, kayit.ekran(0, Long.MAX_VALUE / 4).size)
        // Saat düzeltilince geçmiş yerinde.
        saat.simdi = zaman("2026-03-12T11:00")
        motor.topla()
        assertEquals(10, motor.gun().ozet.ekranDk)
    }

    @Test
    fun budamaNormalAkistaSurer() {
        kayit.ekranYaz(listOf(EkranOlayi(an("2024-01-01T10:00"), EkranOlayTuru.EKRAN_ACILDI)))
        kayit.imlecYaz(Kaynak.EKRAN, GozlemKayitlari.Imlec(an("2024-01-01T10:00"), an("2026-03-12T08:00")))
        motor.topla()
        assertTrue(kayit.ekran(0, Long.MAX_VALUE / 4).isEmpty())
    }

    @Test
    fun bozukAyarDosyasiKaynagiAcikSaymaz() {
        val kok = File(klasor.root, "gozlem")
        val k = GozlemKayitlari(DosyaGozlemDeposu(kok))
        k.acikYaz(Kaynak.EKRAN, false, 1)
        assertFalse(k.acikMi(Kaynak.EKRAN))
        assertTrue(k.acikMi(Kaynak.ADIM))
        val dosya = File(kok, "tablolar/gozlem-ayarlar.tsv")
        assertTrue(dosya.isFile)
        // Yarım kalmış yazım: dosya var ama boş ya da satırı yarım. Kullanıcının kapattığı kaynak açılmış sayılmaz.
        dosya.writeText("")
        assertFalse(k.acikMi(Kaynak.EKRAN))
        assertFalse(k.acikMi(Kaynak.ADIM))
        dosya.writeText("ekr")
        assertFalse(k.acikMi(Kaynak.EKRAN))
        // Kullanıcı birini yeniden açınca ötekiler kendiliğinden açılmaz.
        k.acikYaz(Kaynak.ADIM, true, 2)
        assertTrue(k.acikMi(Kaynak.ADIM))
        assertFalse(k.acikMi(Kaynak.EKRAN))
        // Ayar hiç yazılmamışsa varsayılan açık.
        dosya.delete()
        assertTrue(k.acikMi(Kaynak.EKRAN))
    }

    @Test
    fun adiBilinmeyenPaketHamAdiylaGorunmez() {
        val s = hesap(girdi(ekran = oturum("2026-03-12T10:00", "2026-03-12T10:20", "com.ornek.gizli.bilesen")))
        val u = s.ozet.enCokUygulamalar.single()
        assertEquals("com.ornek.gizli.bilesen", u.paket)
        assertFalse(u.ad, u.ad.contains("ornek"))
        assertFalse(s.halka.ekranDilimleri.single().uygulamaAdi!!.contains("ornek"))
        assertFalse(s.halka.neYapiyordu(an("2026-03-12T10:10")).ayrinti!!.contains("com.ornek"))
    }

    @Test
    fun kaynakDegisinceKabugaHaberVerilir() {
        // Android kabuğu saatlik işi bu haberle kurar ya da iptal eder (çalışan kaynak kalmadıysa iptal).
        val haberler = ArrayList<List<Kaynak>>()
        motor.kaynakDegisince = { haberler.add(motor.kaynaklar().filter { it.calisiyor }.map { it.kaynak }) }
        for (k in Kaynak.entries) motor.kaynagiAc(k, false)
        assertEquals(Kaynak.entries.size, haberler.size)
        assertTrue(haberler.last().isEmpty())
        motor.kaynagiAc(Kaynak.SARJ, true)
        assertEquals(listOf(Kaynak.SARJ), haberler.last())
        // Haber atarsa kaynak yine de açılıp kapanır.
        motor.kaynakDegisince = { throw IllegalStateException("kabuk yok") }
        motor.kaynagiAc(Kaynak.SARJ, false)
        assertFalse(motor.kaynaklar().first { it.kaynak == Kaynak.SARJ }.acik)
    }

    @Test
    fun ayniAnaYazilmisTahminiKopyaKesinBitisiBozmaz() {
        val a = isi("a", saat = "10:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T10:05"))
        val olaylar = listOf(
            IsOlayi(an("2026-03-12T10:05"), IsOlayTuru.BITTI, "a", an("2026-03-12T10:00"), null, true),
            IsOlayi(an("2026-03-12T10:05"), IsOlayTuru.BITTI, "a", an("2026-03-12T10:00"), null, false),
        )
        val s = hesap(girdi(ajanda = AjandaVerisi(listOf(a), listOf(a), olaylar)))
        assertTrue(s.plan!!.satirlar.single().bitisKesin)
        assertTrue(s.halka.bitenIsler.single().kesin)
    }

    @Test
    fun adimBeklemesiBosDonunceKisalirDegerGelinceDuzelir() {
        val b = AdimBeklemesi(olaganMs = 2500, kisaMs = 400)
        assertEquals(2500, b.sure())
        b.bitti(degerGeldi = false)
        assertEquals(400, b.sure())
        b.bitti(degerGeldi = false)
        assertEquals(400, b.sure())
        b.bitti(degerGeldi = true)
        assertEquals(2500, b.sure())
    }

    // =============================================================================================================
    // Dosya biçimi: eski tablolar okunur
    // =============================================================================================================

    @Test
    fun eskiBicimImlecVeIzOkunur() {
        // Eski imleç: yalnız ilk ve son; tek dönem sayılır.
        depo.tabloYaz("ekran-imlec", mapOf("ilk" to "1000", "son" to "5000"))
        val eski = kayit.imlec(Kaynak.EKRAN)
        assertEquals(listOf(Aralik(1000, 5000)), eski.kapsam)
        // Üstüne yeni biçim yazılır; ilk ve son korunur, dönemler eklenir.
        kayit.imlecYaz(Kaynak.EKRAN, eski.ilerle(9000, okunanBas = 7000))
        val yeni = kayit.imlec(Kaynak.EKRAN)
        assertEquals(listOf(Aralik(1000, 5000), Aralik(7000, 9000)), yeni.kapsam)
        assertEquals(1000L, yeni.ilkMs)
        assertEquals(9000L, yeni.sonMs)
        assertEquals("1000", depo.tablo("ekran-imlec")["ilk"])
        assertEquals("9000", depo.tablo("ekran-imlec")["son"])
        // Kesintisiz okuma süren dönemi uzatır; saat geri alınınca gelecekte kalan dönem düşer.
        assertEquals(listOf(Aralik(1000, 5000), Aralik(7000, 12_000)), yeni.ilerle(12_000, okunanBas = 8900).kapsam)
        assertEquals(listOf(Aralik(1000, 6000)), yeni.ilerle(6000, okunanBas = 4000).kapsam)

        // Eski iz satırı (beş sütun): bitmiş işte güncelleme anı bitmiş görülme anıdır.
        depo.tabloYaz("ajanda-iz", mapOf("a" to "TAMAM\t2026-03-12\t10:00\t123\t456", "b" to "ACIK\t-\t-\t-\t789"))
        assertEquals(456L, kayit.iz()["a"]?.bitmisMs)
        assertNull(kayit.iz()["b"]?.bitmisMs)
        assertEquals(mapOf("a" to 456L), kayit.bitmisGorulenler())
        kayit.izYaz(kayit.iz())
        assertEquals(kayit.iz(), GozlemKayitlari(depo).iz())
        assertEquals(java.time.LocalTime.of(10, 0), kayit.iz()["a"]?.saat)
    }

    @Test
    fun eskiBicimDepoylaMotorCalisir() {
        // Bu sürümden önce yazılmış bir depo (dönemsiz imleç, beş sütunlu iz) üstünde toplama ve hesap.
        kayit.ekranYaz(oturum("2026-03-11T10:00", "2026-03-11T10:30", "ornek.sohbet"))
        depo.tabloYaz("ekran-imlec", mapOf("ilk" to an("2026-03-11T10:00").toString(), "son" to an("2026-03-12T08:00").toString()))
        depo.tabloYaz("ajanda-imlec", mapOf("ilk" to an("2026-03-11T10:00").toString(), "son" to an("2026-03-12T08:00").toString()))
        val bitmis = isi("e", gun = GUN.minusDays(1), saat = "09:00", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-11T09:10"))
        depo.tabloYaz("ajanda-iz", mapOf("e" to "TAMAM\t2026-03-11\t09:00\t${an("2026-03-11T09:00")}\t${an("2026-03-11T09:10")}"))
        ajanda.tum = listOf(bitmis)
        ajanda.gunler[GUN.minusDays(1)] = listOf(bitmis)
        motor.topla()
        val dun = motor.gun(GUN.minusDays(1))
        assertEquals(30, dun.ozet.ekranDk)
        assertEquals(10, dun.plan!!.satirlar.single().farkDk)
        assertEquals(listOf(Aralik(an("2026-03-11T10:00"), an("2026-03-12T09:00"))), kayit.imlec(Kaynak.EKRAN).kapsam)
        assertEquals(an("2026-03-11T09:10"), kayit.iz()["e"]?.bitmisMs)
    }

    // =============================================================================================================
    // G. Dosya ve bellek deposu aynı sonucu verir
    // =============================================================================================================

    @Test
    fun dosyaVeBellekDeposuAyniSonucuVerir() {
        fun kos(d: GozlemDeposu): Triple<KulisOzeti, List<GunOzeti>, Map<String, String>> {
            val s = SabitSaat(zaman("2026-03-12T09:00"))
            val ku = SahteKullanim()
            val ad = SahteAdim(okuma = AdimOkumasi(1000, 3 * sa, 5))
            val aj = SahteAjanda()
            val m = GozlemMotoru(d, GozlemKaynaklari(ku, ad, SahteSarj(), aj), s)
            ku.olaylar.addAll(oturum("2026-03-11T22:30", "2026-03-11T23:10", "ornek.video"))
            ku.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
            aj.tum = listOf(isi("a", saat = "08:30", baslik = "Kargo\tteslimi"))
            aj.gunler[GUN] = aj.tum!!
            m.topla()
            s.simdi = zaman("2026-03-12T10:00")
            ad.okuma = AdimOkumasi(1600, 4 * sa, 5)
            aj.tum = listOf(isi("a", saat = "08:30", baslik = "Kargo\tteslimi", durum = IsDurumu.TAMAM, guncelleme = an("2026-03-12T09:20")))
            aj.gunler[GUN] = aj.tum!!
            m.topla()
            m.sarjDegisti(true, 40)
            m.kaynagiAc(Kaynak.SARJ, false)
            m.kaynagiAc(Kaynak.SARJ, true)
            s.simdi = zaman("2026-03-13T16:00")
            m.topla()
            m.kaynagiSil(Kaynak.ADIM)
            s.simdi = zaman("2026-03-13T17:00")
            m.topla()
            val tablolar = listOf("gozlem-ayarlar", "ekran-imlec", "adim-imlec", "sarj-imlec", "ajanda-imlec", "ajanda-iz", "ekran-uygulamalar", "sarj-son")
                .associateWith { ad2 -> d.tablo(ad2).toSortedMap().toString() }
            val ham = Defter.entries.associate { it.anahtar to d.oku(it, 0, Long.MAX_VALUE / 4).toString() }
            return Triple(m.kulis(), m.gecmis(), tablolar + ham)
        }
        val bellek = kos(BellekGozlemDeposu())
        val dosya = kos(DosyaGozlemDeposu(File(klasor.root, "esdeger")))
        assertEquals(bellek.third, dosya.third)
        assertEquals(bellek.second, dosya.second)
        assertEquals(bellek.first, dosya.first)
        assertTrue(bellek.second.isNotEmpty())
    }
}
