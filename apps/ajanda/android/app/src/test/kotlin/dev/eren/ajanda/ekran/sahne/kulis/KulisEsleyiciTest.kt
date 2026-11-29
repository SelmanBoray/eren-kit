package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanHesap
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanMetni
import dev.eren.ajanda.gozlem.AdimOrnegi
import dev.eren.ajanda.gozlem.AjandaVerisi
import dev.eren.ajanda.gozlem.BERLIN
import dev.eren.ajanda.gozlem.GUN
import dev.eren.ajanda.gozlem.GunAnlatisi
import dev.eren.ajanda.gozlem.GunGirdisi
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunHesabi
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.Hafta
import dev.eren.ajanda.gozlem.HaftaAdi
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.IsOlayTuru
import dev.eren.ajanda.gozlem.IsOlayi
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.UygulamaTuru
import dev.eren.ajanda.gozlem.an
import dev.eren.ajanda.gozlem.girdi
import dev.eren.ajanda.gozlem.isi
import dev.eren.ajanda.gozlem.oturum
import dev.eren.ajanda.gozlem.zaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

/** Motordan arayüz modeline eşleme (§13), durumlar (§6), kenar notu (§10.4), afişin yeri (§5.10). */
class KulisEsleyiciTest {
    private fun kaynak(s: OrnekSenaryo, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI) =
        MotorKulisKaynagi(OrnekGozlem.motor(s, simdi), toplasin = false)

    private fun sayfalar(s: OrnekSenaryo, simdi: ZonedDateTime = OrnekGozlem.VARSAYILAN_SIMDI): KulisSayfalari {
        val h = KulisEsleyici.yukle(kaynak(s, simdi))
        assertTrue("$s: $h", h is KulisHali.Hazir)
        return (h as KulisHali.Hazir).sayfalar
    }

    @Test
    fun doluGunSonSayfaBugunVeEnCok14Gun() {
        val s = sayfalar(OrnekSenaryo.DOLU)
        val bugun = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate()
        assertEquals(bugun, s.bugun.tarih)
        assertTrue(s.bugun.bugunMu)
        assertTrue(s.gunler.size in 2..KulisEsleyici.GUN_SAYISI)
        assertEquals(s.gunler.map { it.tarih }.sorted(), s.gunler.map { it.tarih })
        assertTrue(s.gunler.all { !it.tarih.isBefore(bugun.minusDays(13)) })
        assertEquals(GunDurumu.DOLU, s.bugun.durum)
        assertEquals(OrnekGozlem.kulis(OrnekSenaryo.DOLU).bugun.anlati.baslik, s.bugun.baslik)
        assertTrue(s.bugun.hikaye.degerler.isNotEmpty())
        assertFalse("21:30: gün sürüyor notu yok", s.bugun.gunSuruyor)
        assertEquals(KaynakHali.ACIK, s.kaynaklar.kullanim)
        assertEquals(s.sayfa(null), s.gunler.lastIndex)
        assertEquals(s.sayfa(bugun.minusDays(1)), s.gunler.indexOfFirst { it.tarih == bugun.minusDays(1) }.let { if (it < 0) s.gunler.lastIndex else it })
    }

    @Test
    fun ondokuzdanOnceGunSuruyor() {
        val s = sayfalar(OrnekSenaryo.DOLU, OrnekGozlem.VARSAYILAN_SIMDI.withHour(15))
        assertTrue(s.bugun.gunSuruyor)
        assertFalse(s.gunler.first().gunSuruyor)
    }

    @Test
    fun izinYokHataDegilGunDurumu() {
        val s = sayfalar(OrnekSenaryo.IZIN_YOK)
        assertEquals(KaynakHali.IZIN_YOK, s.kaynaklar.kullanim)
        assertTrue(s.gunler.all { it.durum == GunDurumu.IZIN_YOK })
        assertNull(s.bugun.kocanlar.ekranDk)
    }

    @Test
    fun ogreniyorSayfalardaDurur() {
        val s = sayfalar(OrnekSenaryo.OGRENIYOR)
        val o = s.ogrenme
        assertNotNull(o)
        assertTrue(o!!.kalanGun > 0)
        assertNull(sayfalar(OrnekSenaryo.DOLU).ogrenme)
    }

    @Test
    fun bosGunAzVeriBasligiVeTekCumle() {
        val s = sayfalar(OrnekSenaryo.BOS_GUN)
        assertEquals(GunDurumu.AZ_VERI, s.bugun.durum)
        assertEquals("Kulise bugün pek bir şey düşmedi.", s.bugun.baslik)
        assertEquals(1, s.bugun.hikaye.paragraflar.size)
        assertNull(s.bugun.kenarNotu)
    }

    @Test
    fun yeniKurulumdaYalnizBugun() {
        val s = sayfalar(OrnekSenaryo.YENI)
        assertEquals(1, s.gunler.size)
    }

    @Test
    fun okumaAtarsaOkumaHatasi() {
        val bozuk = object : KulisKaynagi {
            override fun ozet(): KulisOzeti = error("disk")
            override fun gun(tarih: LocalDate): GunGorunumu = error("disk")
            override fun hafta(gun: LocalDate): HaftaGorunumu = error("disk")
            override fun gecmis(): List<GunOzeti> = error("disk")
        }
        assertEquals(KulisHali.Hata(HataTuru.OKUMA), KulisEsleyici.yukle(bozuk))
    }

    /**
     * Telefon kullanımı verisi varken izin kapatılmış: hata sayfası değil (kullanıcı kaynaklar bölümüne ve "Kulis
     * geçmişini sil"e ulaşabilsin), Kulis'in izinsiz hâli.
     */
    @Test
    fun izinSonradanKalkincaIzinsizHal() {
        val ic = kaynak(OrnekSenaryo.DOLU)
        val kalkan = object : KulisKaynagi by ic {
            override fun ozet(): KulisOzeti = ic.ozet().let { o ->
                o.copy(kaynaklar = o.kaynaklar.map { if (it.kaynak == Kaynak.EKRAN) it.copy(izin = IzinDurumu.YOK) else it })
            }
        }
        val hal = KulisEsleyici.yukle(kalkan)
        assertTrue("$hal", hal is KulisHali.Hazir)
        val s = (hal as KulisHali.Hazir).sayfalar
        assertEquals(KaynakHali.IZIN_YOK, s.kaynaklar.kullanim)
        assertTrue(s.gunler.all { it.durum == GunDurumu.IZIN_YOK })
        // Toplanmış veri yerinde: ilk veri anı kaynak satırına gider.
        assertTrue(s.kaynaklar.ham.first { it.kaynak == Kaynak.EKRAN }.ilkVeriMs != null)
    }

    @Test
    fun afisPazarAksamiVePazartesiUstte() {
        val ozet = OrnekGozlem.kulis(OrnekSenaryo.DOLU)
        val h = ozet.hafta
        val pazar = ZonedDateTime.of(h.bitis, java.time.LocalTime.of(19, 30), OrnekGozlem.DILIM)
        assertTrue(KulisEsleyici.afis(h, pazar)!!.ustte)
        assertFalse(KulisEsleyici.afis(h, pazar.withHour(18))!!.ustte)
        assertTrue(KulisEsleyici.afis(h, pazar.plusDays(1).withHour(10))!!.ustte)
        assertFalse(KulisEsleyici.afis(h, OrnekGozlem.VARSAYILAN_SIMDI)!!.ustte)
        assertTrue(KulisEsleyici.afis(h, pazar)!!.gorselNo in 1..7)
        assertEquals(h.ad.ad, KulisEsleyici.afis(h, pazar)!!.ad)
    }

    @Test
    fun kadroVePlanEslenir() {
        val s = sayfalar(OrnekSenaryo.DOLU)
        val g = s.bugun
        val o = g.gorunum.ozet
        assertEquals(o.enCokUygulamalar.filter { it.tur.sayilir }.take(5).map { it.paket }, g.kadro.map { it.paket })
        assertTrue(g.kadro.all { it.oturum >= 1 })
        assertEquals(g.gorunum.plan?.satirlar?.size, g.plan?.size)
        g.plan?.zip(g.gorunum.plan!!.satirlar)?.forEach { (m, s) ->
            assertEquals(s.planSaati?.let { it.hour * 60 + it.minute }, m.planDk)
        }
        assertEquals(o.ekranDk, g.kocanlar.ekranDk)
        assertEquals(o.adim, g.kocanlar.adim)
    }

    @Test
    fun ilkCumle() {
        assertEquals("Bir. ", KulisEsleyici.ilkCumle("Bir. İki.")?.plus(" "))
        assertEquals("Gün boyu 8.432 adım attın.", KulisEsleyici.ilkCumle("Gün boyu 8.432 adım attın. Sonra."))
        assertNull(KulisEsleyici.ilkCumle(null))
    }

    @Test
    fun tasinmaVeKocanSayilariEslenir() {
        val s = sayfalar(OrnekSenaryo.DOLU)
        val g = s.bugun
        val ham = g.gorunum.plan!!.satirlar
        g.plan!!.zip(ham).forEach { (m, h) ->
            assertEquals(h.tasindigiGunler, m.tasindigiGunler)
            assertEquals(h.ertelemeSayisi, m.ertelemeSayisi)
        }
        // Örnekte 9 Mart'tan 10 Mart'a taşınan bir iş var.
        val onu = s.gunler.first { it.tarih == g.tarih.minusDays(2) }
        assertTrue(onu.plan!!.any { it.tasindigiGunler == listOf(onu.tarih.minusDays(1)) && it.ertelemeSayisi == 1 })
        assertEquals(g.gorunum.ozet.planliBiten, g.kocanlar.planliBiten)
        assertEquals(g.gorunum.ozet.kalanIs, g.kocanlar.kalan)
        // Bugün kırılan rekor bugünün sayfasında.
        assertEquals(s.rekorlar.filter { it.tarih == g.tarih }, g.rekorlar)
    }

    private val acik = KulisKaynaklari(KaynakHali.ACIK, KaynakHali.ACIK, KaynakHali.ACIK, emptyList())

    private fun gorunum(g: GunGirdisi): GunGorunumu {
        val s = GunHesabi.hesapla(g)
        return GunGorunumu(s.halka, s.ozet, s.plan, GunAnlatisi.kur(s.ozet, s.plan, s.halka), emptyList())
    }

    private fun haftasi(o: GunOzeti) = HaftaGorunumu(
        o.tarih, o.tarih, listOf(o), Hafta.sayilar(listOf(o)), null, HaftaAdi("x", "x", "x"), null, null,
    )

    @Test
    fun yazSaatiGunundePlanBitisiDuvarSaatinden() {
        // Berlin 2026-03-29: saat 02:00'de ileri alınır. 10:00'da biten iş duvar saatiyle 600. dakikadır (540 değil).
        val tarih = LocalDate.of(2026, 3, 29)
        val g = gorunum(
            girdi(
                tarih = tarih, dilim = BERLIN, simdi = an("2026-03-30T12:00", BERLIN),
                ajanda = AjandaVerisi(
                    gunun = listOf(isi("a", gun = tarih, saat = "09:00", durum = IsDurumu.TAMAM)),
                    tumu = emptyList(),
                    olaylar = listOf(IsOlayi(an("2026-03-29T10:00", BERLIN), IsOlayTuru.BITTI, "a", kesin = true)),
                ),
            ),
        )
        val k = KulisEsleyici.gun(g, zaman("2026-03-30T12:00", BERLIN), acik, emptyList(), haftasi(g.ozet))
        assertEquals(540, k.plan!!.single().planDk)
        assertEquals(600, k.plan!!.single().bitisDk)
    }

    /**
     * Motorun görmediği tekrar örneği: bitti ama bitiş anı bilinmiyor. Motor onu saatli işlerden saymaz
     * ([GunOzeti.saatliIs]); Plan ve gerçek özeti de saymaz.
     */
    @Test
    fun saatiBilinmeyenBitisPlanOzetindeSaatliSayilmaz() {
        val gun = GUN.minusDays(6)
        val seriAni = an("2026-03-12T08:55")
        val seri = isi("v", gun = GUN.minusDays(30), saat = "09:00", baslik = "Vitamin", tekrarli = true, guncelleme = seriAni)
        val ornek = isi("v", gun = gun, saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Vitamin", ornek = gun.toString(), guncelleme = seriAni)
        val kargo = isi("k", gun = gun, saat = "14:00", durum = IsDurumu.TAMAM, baslik = "Kargo teslimi")
        val g = gorunum(
            girdi(
                tarih = gun,
                ajanda = AjandaVerisi(
                    gunun = listOf(ornek, kargo),
                    tumu = listOf(seri, kargo),
                    olaylar = listOf(IsOlayi(an("2026-03-06T14:05"), IsOlayTuru.BITTI, "k", kesin = true)),
                ),
            ),
        )
        assertEquals(1, g.ozet.saatliIs)
        assertEquals(1, g.ozet.vaktindeBiten)
        val simdi = zaman("2026-03-14T12:00")
        val k = KulisEsleyici.gun(g, simdi, acik, emptyList(), haftasi(g.ozet))
        assertEquals(2, k.plan!!.size)
        val defter = PlanHesap.defter(k, simdi)!!
        assertEquals("Tek saatli iş planlanan saatin 15 dakika içinde bitti.", PlanMetni.ozet(defter))
        // Özetin saydığı motorun saydığıyla aynı; düşen iş dipnotta.
        assertEquals(g.ozet.saatliIs, defter.karsilastirilan.size)
        assertEquals("Bitiş saati bilinmeyen bir iş bu karşılaştırmaya girmedi.", PlanMetni.dipnot(defter))
    }

    /**
     * Sayaç 11 Mart 21:00'de ve 12 Mart 09:00'da okundu (arada okunamadı): aradaki 1.200 adımın 900'ü 12 Mart'a tahminle
     * yazıldı, hangi günde atıldığı bilinmiyor. Motor bu güne güvenmez; arayüz de sayıyı kesinmiş gibi söylemez.
     */
    @Test
    fun belirsizAdimYaklasikIsaretlenirVeKenarNotunaGirmez() {
        val sa = 3_600_000L
        val adim = listOf(
            AdimOrnegi(an("2026-03-11T20:00"), 4000, 20 * sa, 1),
            AdimOrnegi(an("2026-03-11T21:00"), 5000, 21 * sa, 1),
            AdimOrnegi(an("2026-03-12T09:00"), 6200, 33 * sa, 1),
            AdimOrnegi(an("2026-03-12T10:00"), 6500, 34 * sa, 1),
        )
        val g = gorunum(girdi(adim = adim))
        assertEquals(1200, g.ozet.adim)
        assertEquals(900, g.ozet.adimBelirsiz)
        val simdi = zaman("2026-03-14T12:00")
        val k = KulisEsleyici.gun(g, simdi, acik, emptyList(), haftasi(g.ozet))
        assertEquals(1200, k.kocanlar.adim)
        assertTrue(k.kocanlar.adimYaklasik)
        // Aynı günün belirsiz payı onda biri aşmıyorsa sayı kesindir.
        val kesin = g.copy(ozet = g.ozet.copy(adimBelirsiz = 120))
        assertFalse(KulisEsleyici.gun(kesin, simdi, acik, emptyList(), haftasi(kesin.ozet)).kocanlar.adimYaklasik)
        assertFalse(KulisEsleyici.adimYaklasik(g.ozet.copy(adim = null, adimBelirsiz = null)))

        // Haftanın en hareketli günü bu gün olsa da yaklaşık sayı "haftanın en çoğu" diye yazılmaz.
        fun hafta(o: GunOzeti): HaftaGorunumu {
            val gunler = listOf(o, o.copy(tarih = o.tarih.minusDays(1), adim = 800, adimBelirsiz = 0), o.copy(tarih = o.tarih.minusDays(2), adim = 700, adimBelirsiz = 0))
            return HaftaGorunumu(o.tarih.minusDays(2), o.tarih, gunler, Hafta.sayilar(gunler), null, HaftaAdi("x", "x", "x"), null, o.tarih)
        }
        assertNull(KulisEsleyici.kenarNotu(g, emptyList(), hafta(g.ozet)))
        assertEquals("1.200 adım, haftanın en çoğu", KulisEsleyici.kenarNotu(kesin, emptyList(), hafta(kesin.ozet))?.metin)
    }

    /** Bitiş saati bilinmeyen iş "plan tuttu" notunu ne kurar ne bozar (motorun plan serisindeki gibi). */
    @Test
    fun saatiBilinmeyenBitisPlanTuttuNotunuBozmaz() {
        val gun = GUN.minusDays(6)
        val seriAni = an("2026-03-12T08:55")
        val seri = isi("v", gun = GUN.minusDays(30), saat = "09:00", baslik = "Vitamin", tekrarli = true, guncelleme = seriAni)
        val ornek = isi("v", gun = gun, saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Vitamin", ornek = gun.toString(), guncelleme = seriAni)
        val kargo = isi("k", gun = gun, saat = "14:00", durum = IsDurumu.TAMAM, baslik = "Kargo teslimi")
        val fatura = isi("f", gun = gun, saat = "16:00", durum = IsDurumu.TAMAM, baslik = "Su faturası")
        fun gorunumu(vararg isler: dev.eren.ajanda.gozlem.AjandaIsi) = gorunum(
            girdi(
                tarih = gun,
                ajanda = AjandaVerisi(
                    gunun = isler.toList(),
                    tumu = listOf(seri, kargo, fatura),
                    olaylar = listOf(
                        IsOlayi(an("2026-03-06T14:05"), IsOlayTuru.BITTI, "k", kesin = true),
                        IsOlayi(an("2026-03-06T16:10"), IsOlayTuru.BITTI, "f", kesin = true),
                    ),
                ),
            ),
        ).copy(anlati = dev.eren.ajanda.gozlem.Anlati("Cuma böyle geçti.", emptyList()))
        // İki iş saatinde, üçüncünün saati bilinmiyor: not yazılır.
        val hepsi = gorunumu(ornek, kargo, fatura)
        assertEquals(2, hepsi.ozet.saatliIs)
        assertEquals(KulisMetin.PLAN_TUTTU_NOTU, KulisEsleyici.kenarNotu(hepsi, emptyList(), haftasi(hepsi.ozet))?.metin)
        // Saati bilinmeyen iş sayıyı ikiye tamamlamaz: tek karşılaştırılabilir işle not yok.
        val tek = gorunumu(ornek, kargo)
        assertNull(KulisEsleyici.kenarNotu(tek, emptyList(), haftasi(tek.ozet)))
    }

    @Test
    fun tarayiciHalkadakiGrupta() {
        // Halka (HalkaEsleyici.grup) tarayıcıyı "Oku ve üret"e koyar; kadro aynı grubu vermeli.
        assertEquals(KulisGrubu.OKU, KulisGrubu.turden(UygulamaTuru.TARAYICI))
        for (t in UygulamaTuru.entries) {
            assertEquals(t.name, KulisGrubu.turden(t).name, dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici.grup(t).name)
        }
    }

    @Test
    fun kadroOturumuHalkadakiDilimlerKadar() {
        // Halka 30 sn'den kısa dilimi çizmez; kadronun oturum sayısı da onu saymaz.
        val ekran = oturum("2026-03-12T10:00:00", "2026-03-12T10:00:22", "ornek.sohbet") +
            oturum("2026-03-12T11:00", "2026-03-12T11:05", "ornek.sohbet") +
            oturum("2026-03-12T12:00", "2026-03-12T12:03", "ornek.sohbet")
        val g = gorunum(girdi(ekran = ekran))
        val k = KulisEsleyici.gun(g, zaman("2026-03-14T12:00"), acik, emptyList(), haftasi(g.ozet))
        assertEquals(2, k.kadro.single { it.paket == "ornek.sohbet" }.oturum)
    }

    /** Örnek verinin dökümü (gözle denetim için; test raporunun standart çıktısında). */
    @Test
    fun dokum() {
        for (sn in OrnekSenaryo.entries) {
            val h = KulisEsleyici.yukle(kaynak(sn))
            println("== $sn: ${h::class.simpleName}")
            val s = (h as? KulisHali.Hazir)?.sayfalar ?: continue
            println("gunler=${s.gunler.map { it.tarih }} ogrenme=${s.ogrenme} afis=${s.afis}")
            println("icgoru: ${s.icgoruler.metin}")
            for (i in s.icgoruler.icgoruler) println("  [${i.anahtar}] ${i.metin} | ${i.ayrinti} | ${i.karsilastirma}")
            println("rekorlar: ${s.rekorlar.map { "${it.tur}=${it.metin}@${it.tarih}" }}")
            for (g in s.gunler) {
                println("-- ${g.tarih} ${g.durum} '${g.baslik}' kenar=${g.kenarNotu}")
                println(g.hikaye.metin)
                println("degerler=${g.hikaye.degerler}")
            }
        }
    }
}
