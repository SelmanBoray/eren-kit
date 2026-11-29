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

/** Sahte dinleyici: izin ve bağlantı testin söylediği gibi. */
class SahteMedya(var izinDurumu: IzinDurumu = IzinDurumu.VAR, var bagli: Long? = null) : MedyaOkuyucu {
    var yenidenBaglama = 0
    override fun izin() = izinDurumu
    override fun bagliBeri(): Long? = bagli
    override fun yenidenBagla() {
        yenidenBaglama++
    }

    override fun uygulama(paket: String) = MEDYA_UYGULAMALARI[paket]
}

val MEDYA_UYGULAMALARI = mapOf(
    "ornek.video" to UygulamaBilgisi("ornek.video", "Kısa Video", UygulamaTuru.VIDEO),
    "ornek.muzik" to UygulamaBilgisi("ornek.muzik", "Müzik", UygulamaTuru.MUZIK),
)

/** Sahte denetleyicilerle oturum üretimi: [MedyaIzleyici] (durum makinesi) ve [MedyaHesabi] (olaylardan oturum). */
class MedyaIzleyiciTest {
    private var sira = 0
    private val izleyici = MedyaIzleyici { "o${++sira}" }
    private val video = Any()
    private val muzik = Any()

    private fun calan(baslik: String? = null, sanatci: String? = null, sure: Long? = null, paket: String = "ornek.video") =
        MedyaAni(paket, caliyor = true, baslik = baslik, sanatci = sanatci, icerikSureMs = sure)

    private fun duran(paket: String = "ornek.video") = MedyaAni(paket, caliyor = false, baslik = "Kalan Başlık")

    @Test
    fun calmaylaBaslarDuraklamaylaBiter() {
        assertTrue("çalmayan denetleyici olay üretmez", izleyici.gor(1_000, video, duran()).isEmpty())
        val bas = izleyici.gor(2_000, video, calan("Ekmek", "Mutfak", 600_000))
        assertEquals(listOf(MedyaOlayi(2_000, MedyaOlayTuru.BASLADI, "o1", "ornek.video", "Ekmek", "Mutfak", 600_000)), bas)
        assertTrue(izleyici.calanVar)
        assertTrue("aynı hâl yinelenince olay yok", izleyici.gor(3_000, video, calan("Ekmek", "Mutfak", 600_000)).isEmpty())
        assertEquals(listOf(MedyaOlayi(9_000, MedyaOlayTuru.BITTI, "o1")), izleyici.gor(9_000, video, duran()))
        assertFalse(izleyici.calanVar)
        assertTrue("duran denetleyici yeniden durunca olay yok", izleyici.gor(9_500, video, duran()).isEmpty())
    }

    @Test
    fun baslikDegisinceEskiBiterYeniAyniAndaBaslar() {
        izleyici.gor(1_000, muzik, calan("Gece Treni", "Kıyı", paket = "ornek.muzik"))
        val o = izleyici.gor(5_000, muzik, calan("Uzak Liman", null, paket = "ornek.muzik"))
        assertEquals(
            listOf(
                MedyaOlayi(5_000, MedyaOlayTuru.BITTI, "o1"),
                // Yeni içerik eskisinin sanatçısını devralmaz.
                MedyaOlayi(5_000, MedyaOlayTuru.BASLADI, "o2", "ornek.muzik", "Uzak Liman", null, null),
            ),
            o,
        )
    }

    @Test
    fun gecGelenBaslikOturumuBolmezAdOlarakEklenir() {
        // Uygulama önce "çalıyor" der, adı sonra yollar.
        assertEquals(MedyaOlayTuru.BASLADI, izleyici.gor(1_000, video, calan()).single().tur)
        val ad = izleyici.gor(1_300, video, calan("Ekmek")).single()
        assertEquals(MedyaOlayi(1_300, MedyaOlayTuru.AD, "o1", null, "Ekmek", null, null), ad)
        // Kanal ve uzunluk daha da sonra.
        val ayrinti = izleyici.gor(2_000, video, calan("Ekmek", "Mutfak", 600_000)).single()
        assertEquals(MedyaOlayi(2_000, MedyaOlayTuru.AD, "o1", null, "Ekmek", "Mutfak", 600_000), ayrinti)
        // Başlık bir an boş gelirse (geçiş) oturum bölünmez, ad silinmez.
        assertTrue(izleyici.gor(2_500, video, calan()).isEmpty())
        assertTrue(izleyici.gor(2_600, video, calan("Ekmek", "Mutfak", 600_000)).isEmpty())
    }

    @Test
    fun denetleyiciYokOluncaVeDinleyiciKopuncaBiter() {
        izleyici.gor(1_000, video, calan("A"))
        izleyici.gor(1_000, muzik, calan("B", paket = "ornek.muzik"))
        assertEquals(listOf(MedyaOlayi(4_000, MedyaOlayTuru.BITTI, "o1")), izleyici.yokOldu(4_000, video))
        assertTrue(izleyici.yokOldu(4_100, video).isEmpty())
        assertEquals(listOf(MedyaOlayi(6_000, MedyaOlayTuru.BITTI, "o2")), izleyici.hepsiBitti(6_000))
        assertFalse(izleyici.calanVar)
    }

    @Test
    fun metinKirpilirBosMetinBilinmezSayilir() {
        val uzun = "x".repeat(500)
        val o = izleyici.gor(1_000, video, calan("  Satır\nsonu\tve sekme  ", "   ", -5)).single()
        assertEquals("Satır sonu ve sekme", o.baslik)
        assertNull("boş sanatçı bilinmiyor", o.sanatci)
        assertNull("sıfır ya da eksi uzunluk bilinmiyor", o.icerikSureMs)
        val o2 = izleyici.gor(2_000, video, calan(uzun))
        assertEquals(MedyaIzleyici.AZAMI_METIN, o2.last().baslik!!.length)
    }
}

class MedyaHesabiTest {
    private val gun = Aralik(an("2026-03-12T00:00"), an("2026-03-13T00:00"))
    private var sira = 0

    private fun cal(bas: String, bit: String?, baslik: String?, paket: String = "ornek.video", sanatci: String? = null): List<MedyaOlayi> {
        val no = "o${++sira}"
        return listOfNotNull(
            MedyaOlayi(an(bas), MedyaOlayTuru.BASLADI, no, paket, baslik, sanatci),
            bit?.let { MedyaOlayi(an(it), MedyaOlayTuru.BITTI, no) },
        )
    }

    /** Olayları motorun yazıp okuduğu yoldan geçirir (ad satırları ayrı defterde). */
    private fun veri(olaylar: List<MedyaOlayi>, vararg donemler: Aralik, adlar: Boolean = true): MedyaVerisi {
        val kayit = GozlemKayitlari(BellekGozlemDeposu())
        kayit.medyaYaz(olaylar, adlar)
        val d = donemler.toList().ifEmpty { listOf(gun) }
        return MedyaVerisi(KaynakVerisi(kayit.medya(0, Long.MAX_VALUE / 4), d.last(), d), kayit.medyaAdlari(0, Long.MAX_VALUE / 4), MEDYA_UYGULAMALARI)
    }

    @Test
    fun otuzSaniyedenKisaOturumAtilir() {
        val o = MedyaHesabi.oturumlar(veri(cal("2026-03-12T10:00:00", "2026-03-12T10:00:29", "Kısa") + cal("2026-03-12T11:00:00", "2026-03-12T11:00:30", "Tam")))
        assertEquals(listOf("Tam"), o.map { it.baslik })
        assertEquals(30_000L, o.single().sureMs)
        assertEquals("Kısa Video", o.single().kaynakAdi)
        assertEquals(UygulamaTuru.VIDEO, o.single().tur)
        assertEquals(Cihaz.TELEFON, o.single().cihaz)
    }

    @Test
    fun ayniBasliginUcDakikadanKisaAraliParcalariBirlesir() {
        val olaylar = cal("2026-03-12T10:00", "2026-03-12T10:10", "Ekmek") +
            cal("2026-03-12T10:12:59", "2026-03-12T10:20", "Ekmek", sanatci = "Mutfak") + // 2 dk 59 sn ara: birleşir
            cal("2026-03-12T10:23", "2026-03-12T10:30", "Ekmek") + // tam 3 dk ara: ayrı
            cal("2026-03-12T10:31", "2026-03-12T10:40", "Radyo") // başka başlık: ayrı
        val o = MedyaHesabi.oturumlar(veri(olaylar))
        assertEquals(listOf("Ekmek", "Ekmek", "Radyo"), o.map { it.baslik })
        assertEquals(Aralik(an("2026-03-12T10:00"), an("2026-03-12T10:20")), Aralik(o[0].basMs, o[0].bitMs))
        assertEquals("sonradan gelen kanal birleşen oturuma yazılır", "Mutfak", o[0].sanatci)
        assertEquals(an("2026-03-12T10:23"), o[1].basMs)
    }

    @Test
    fun kisaParcalarBirlesinceSayilirBasliksizlarUygulamaBasinaBirlesir() {
        // Her biri 20 sn; aralar kısa: birleşince 30 sn'yi aşar.
        val olaylar = cal("2026-03-12T10:00:00", "2026-03-12T10:00:20", null) + cal("2026-03-12T10:00:40", "2026-03-12T10:01:00", null) +
            cal("2026-03-12T10:00:10", "2026-03-12T10:00:25", null, paket = "ornek.muzik")
        val o = MedyaHesabi.oturumlar(veri(olaylar))
        assertEquals(1, o.size)
        assertEquals("ornek.video", o.single().paket)
        assertNull(o.single().baslik)
        assertEquals(60_000L, o.single().sureMs)
    }

    @Test
    fun bitisiYazilmamisOturumKapsaminSonundaBiter() {
        // Süreç 10:05'ten sonra öldü: dinleyicinin yaşadığı bilinen son an 10:05 (son yoklama).
        val donem = Aralik(an("2026-03-12T08:00"), an("2026-03-12T10:05"))
        val o = MedyaHesabi.oturumlar(veri(cal("2026-03-12T10:00", null, "Yarım"), donem))
        assertEquals(an("2026-03-12T10:05"), o.single().bitMs)
    }

    @Test
    fun donemlerArasiKopruKurulmaz() {
        val sabah = Aralik(an("2026-03-12T08:00"), an("2026-03-12T10:01"))
        val oglen = Aralik(an("2026-03-12T10:02"), an("2026-03-12T12:00"))
        // Aynı başlık, ara 1 dk; ama arada dinleyici kopmuş: birleşmez. İlk parçanın bitişi yok: döneminin sonunda biter.
        val olaylar = cal("2026-03-12T10:00", null, "Ekmek") + cal("2026-03-12T10:02", "2026-03-12T10:10", "Ekmek")
        val o = MedyaHesabi.oturumlar(veri(olaylar, sabah, oglen))
        assertEquals(2, o.size)
        assertEquals(an("2026-03-12T10:01"), o[0].bitMs)
        assertEquals(an("2026-03-12T10:02"), o[1].basMs)
    }

    @Test
    fun adSaklamaKapaliykenOturumAdsizAmaSureliKalir() {
        val v = veri(cal("2026-03-12T10:00", "2026-03-12T10:40", "Gizli Başlık", sanatci = "Gizli Kanal"), adlar = false)
        assertTrue("ad defterine hiçbir şey yazılmadı", v.adlar.isEmpty())
        val o = MedyaHesabi.oturumlar(v).single()
        assertNull(o.baslik)
        assertNull(o.sanatci)
        assertEquals(40 * 60_000L, o.sureMs)
        assertEquals("Kısa Video", o.kaynakAdi)
    }

    @Test
    fun ustUsteCalanlarToplamdaBirKezSayilir() {
        val olaylar = cal("2026-03-12T10:00", "2026-03-12T10:30", "A") + cal("2026-03-12T10:20", "2026-03-12T10:40", "B", paket = "ornek.muzik") +
            cal("2026-03-12T23:50", "2026-03-13T00:20", "Gece")
        val o = MedyaHesabi.oturumlar(veri(olaylar, Aralik(gun.basMs, an("2026-03-13T06:00"))))
        // 10:00–10:40 (40 dk) + 23:50–24:00 (10 dk): gün dışı sayılmaz.
        assertEquals(50 * 60_000L, MedyaHesabi.toplamMs(o, gun))
    }

    @Test
    fun teshisUygulamaBasinaNeGeldiginiSayar() {
        val olaylar = cal("2026-03-12T10:00", "2026-03-12T10:30", "A", sanatci = "Kanal") + cal("2026-03-12T11:00", "2026-03-12T11:30", "B") +
            cal("2026-03-12T12:00", "2026-03-12T12:30", null, paket = "ornek.muzik")
        val t = MedyaHesabi.teshis(MedyaHesabi.oturumlar(veri(olaylar)))
        assertEquals(
            listOf(MedyaUygulamaTeshisi("Kısa Video", 2, baslikli = 2, sanatcili = 1, sureli = 0), MedyaUygulamaTeshisi("Müzik", 1, 0, 0, 0)),
            t,
        )
    }
}

/** Motorda çalan medya: kapsam, izin ve ayar kuralları, saklama süreleri, silme, günün hesabı. */
class MedyaKaynagiTest {
    private val depo = BellekGozlemDeposu()
    private val kayit = GozlemKayitlari(depo)
    private val saat = SabitSaat(zaman("2026-03-12T12:00"))
    private val medya = SahteMedya(bagli = an("2026-03-12T08:00"))
    private val kullanim = SahteKullanim()
    private val motor = GozlemMotoru(depo, GozlemKaynaklari(kullanim = kullanim, medya = medya), saat)
    private val gunMs = 86_400_000L
    private var sira = 0

    private fun simdi() = saat.simdi.toInstant().toEpochMilli()

    /** Dinleyicinin yapacağı gibi: şimdi biten bir oturum (başı [dkOnce] dakika önce). */
    private fun cal(dkOnce: Int, baslik: String?, sanatci: String? = null, paket: String = "ornek.video", bitti: Boolean = true) {
        val no = "t${++sira}"
        val bas = simdi() - dkOnce * 60_000L
        motor.medyaOlaylari(
            listOfNotNull(
                MedyaOlayi(bas, MedyaOlayTuru.BASLADI, no, paket, baslik, sanatci, if (baslik != null) 600_000 else null),
                if (bitti) MedyaOlayi(simdi(), MedyaOlayTuru.BITTI, no) else null,
            ),
            medya.bagli!!,
        )
    }

    private fun kapsam() = kayit.imlec(Kaynak.MEDYA).kapsam

    @Test
    fun kapsamDinleyicininBagliOlduguAraliktir() {
        // İlk yoklama: kapsam bağlantı anından şimdiye.
        motor.topla()
        assertEquals(listOf(Aralik(an("2026-03-12T08:00"), an("2026-03-12T12:00"))), kapsam())
        // Bağlıyken sonraki yoklama süren dönemi uzatır.
        saat.simdi = zaman("2026-03-12T13:00")
        motor.topla()
        assertEquals(listOf(Aralik(an("2026-03-12T08:00"), an("2026-03-12T13:00"))), kapsam())
        // Dinleyici öldü: kapsam uzamaz, sistemden yeniden bağlaması istenir.
        medya.bagli = null
        saat.simdi = zaman("2026-03-12T15:00")
        motor.topla()
        assertEquals(listOf(Aralik(an("2026-03-12T08:00"), an("2026-03-12T13:00"))), kapsam())
        assertEquals(1, medya.yenidenBaglama)
        // Yeniden bağlandı: yeni dönem bağlantı anından; aradaki 13:00–15:30 gözlenmedi.
        medya.bagli = an("2026-03-12T15:30")
        saat.simdi = zaman("2026-03-12T16:00")
        motor.topla()
        assertEquals(
            listOf(Aralik(an("2026-03-12T08:00"), an("2026-03-12T13:00")), Aralik(an("2026-03-12T15:30"), an("2026-03-12T16:00"))),
            kapsam(),
        )
        val h = motor.gun().halka
        assertTrue(h.gozlendi(Kaynak.MEDYA, an("2026-03-12T09:00")))
        assertFalse("kopuk arada 'hiçbir şey çalmadı' denmez: bilinmiyor", h.gozlendi(Kaynak.MEDYA, an("2026-03-12T14:00")))
        assertTrue(h.gozlendi(Kaynak.MEDYA, an("2026-03-12T15:45")))
    }

    @Test
    fun olayVeYoklamaKapsamiUzatirSurecOlunceAcikOturumSonYoklamadaBiter() {
        cal(dkOnce = 10, baslik = "Yarım", bitti = false) // 11:50'de başladı, sürüyor
        saat.simdi = zaman("2026-03-12T12:01")
        motor.medyaOlaylari(emptyList(), medya.bagli!!) // dakikalık yoklama
        assertEquals(an("2026-03-12T12:01"), kapsam().single().bitMs)
        // Süreç öldü, 12:30'da yeniden bağlandı: yarım oturum son yoklamada (12:01) biter, ötesi bilinmez.
        medya.bagli = an("2026-03-12T12:30")
        saat.simdi = zaman("2026-03-12T12:40")
        motor.topla()
        val o = motor.gun().halka.medya.single()
        assertEquals(an("2026-03-12T11:50"), o.basMs)
        assertEquals(an("2026-03-12T12:01"), o.bitMs)
    }

    @Test
    fun izinsizVeKapaliKaynakYazmaz() {
        medya.izinDurumu = IzinDurumu.YOK
        cal(20, "İzinsiz")
        motor.topla()
        assertTrue(kayit.medya(0, Long.MAX_VALUE / 4).isEmpty())
        assertTrue(kapsam().isEmpty())
        assertNull(motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }.medya)

        medya.izinDurumu = IzinDurumu.VAR
        motor.kaynagiAc(Kaynak.MEDYA, false)
        cal(20, "Kapalı")
        motor.topla()
        assertTrue(kayit.medya(0, Long.MAX_VALUE / 4).isEmpty())
        assertNull(motor.gun().ozet.medyaDk)

        // Yeniden açılınca kapsam açılış anından başlar: kapalı geçen sabah gözlenmiş sayılmaz.
        saat.simdi = zaman("2026-03-12T13:00")
        motor.kaynagiAc(Kaynak.MEDYA, true)
        saat.simdi = zaman("2026-03-12T14:00")
        motor.topla()
        assertEquals(listOf(Aralik(an("2026-03-12T13:00"), an("2026-03-12T14:00"))), kapsam())
    }

    @Test
    fun medyaKaynagiOlmayanMotordaKaynakYokVeSayfaEskisiGibi() {
        val m = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(kullanim = kullanim), saat)
        m.topla()
        val d = m.kaynaklar().first { it.kaynak == Kaynak.MEDYA }
        assertEquals(IzinDurumu.CIHAZDA_YOK, d.izin)
        assertFalse(d.calisiyor)
        val g = m.gun()
        assertTrue(g.halka.medya.isEmpty())
        assertNull(g.ozet.medyaDk)
        assertFalse(Kaynak.MEDYA in g.ozet.kapsam)
    }

    @Test
    fun gununHesabiEkranSuresineEklemezGuneKirpar() {
        kullanim.olaylar.addAll(oturum("2026-03-12T09:00", "2026-03-12T09:20", "ornek.video"))
        // Gece yarısını aşan dinleme: dün 23:40'ta başladı, bugün 00:30'da bitti.
        val dunBagli = an("2026-03-11T20:00")
        medya.bagli = dunBagli
        saat.simdi = zaman("2026-03-12T00:30")
        cal(50, "Gece Treni", "Kıyı", paket = "ornek.muzik")
        saat.simdi = zaman("2026-03-12T12:00")
        cal(40, "Ekmek", "Mutfak")
        motor.topla()

        val bugun = motor.gun()
        assertEquals("ekran süresi medyadan etkilenmez", 20, bugun.ozet.ekranDk)
        assertEquals(30 + 40, bugun.ozet.medyaDk)
        assertEquals(listOf("Gece Treni", "Ekmek"), bugun.halka.medya.map { it.baslik })
        assertEquals("güne kırpılır", an("2026-03-12T00:00"), bugun.halka.medya.first().basMs)
        assertEquals(UygulamaTuru.MUZIK, bugun.halka.medya.first().tur)
        assertEquals("Müzik", bugun.halka.medya.first().kaynakAdi)

        val dun = motor.gun(GUN.minusDays(1))
        assertEquals(20, dun.ozet.medyaDk)
        assertEquals(an("2026-03-12T00:00"), dun.halka.medya.single().bitMs)
        assertFalse("yalnız medyası olan gün boş değildir", dun.ozet.bos)
    }

    @Test
    fun adSaklamaKapaliykenAdYazilmazKapatmakEskiAdlariSilmez() {
        assertTrue("varsayılan açık", motor.medyaAdlariSaklaniyor())
        cal(30, "Önceki", "Kanal")
        motor.medyaAdlariniSakla(false)
        assertFalse(motor.medyaAdlariSaklaniyor())
        saat.simdi = zaman("2026-03-12T13:00")
        cal(30, "Sonraki", "Kanal")
        val adlar = kayit.medyaAdlari(0, Long.MAX_VALUE / 4)
        assertEquals("kapatmak eski adı silmez, yenisini yazmaz", listOf("Önceki"), adlar.map { it.baslik })
        val o = motor.gun().halka.medya
        assertEquals(listOf("Önceki", null), o.map { it.baslik })
        assertEquals(listOf(30 * 60_000L, 30 * 60_000L), o.map { it.sureMs })
        assertEquals(false, motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }.medya?.adlarSaklaniyor)
        // Depoda başlık metni yalnız ad defterinde: olay defteri ad taşımaz.
        assertTrue(depo.oku(Defter.MEDYA, 0, Long.MAX_VALUE / 4).none { "Önceki" in it.govde || "Sonraki" in it.govde || "Kanal" in it.govde })
    }

    @Test
    fun adlarDoksanGunSureVeUygulamaDortYuzGunSaklanir() {
        cal(30, "Eski Başlık", "Eski Kanal")
        motor.topla()
        val gun0 = saat.simdi
        fun oturumlar() = motor.gun(gun0.toLocalDate()).halka.medya

        // Günler birer birer yürür (iki toplama arası 2 günden uzunsa budama bir hafta bekler: saat sıçraması koruması).
        fun yuru(gun: Long) {
            while (saat.simdi.isBefore(gun0.plusDays(gun))) {
                saat.simdi = saat.simdi.plusDays(1)
                motor.topla()
            }
        }

        // 89 gün sonra ad duruyor.
        yuru(89)
        assertEquals("Eski Başlık", oturumlar().single().baslik)

        // 92 gün sonra ad gitti; oturumun süresi, uygulaması ve türü duruyor.
        yuru(92)
        assertTrue(kayit.medyaAdlari(0, Long.MAX_VALUE / 4).isEmpty())
        val o = oturumlar().single()
        assertNull(o.baslik)
        assertNull(o.sanatci)
        assertEquals(30 * 60_000L, o.sureMs)
        assertEquals("Kısa Video", o.kaynakAdi)
        assertEquals(UygulamaTuru.VIDEO, o.tur)

        // 399 gün sonra hâlâ duruyor; 402 gün sonra oturum da gitti.
        yuru(399)
        assertEquals(1, kayit.medya(0, Long.MAX_VALUE / 4).count { it.tur == MedyaOlayTuru.BASLADI })
        yuru(402)
        assertTrue(kayit.medya(0, Long.MAX_VALUE / 4).isEmpty())
    }

    @Test
    fun gecmisiSilmeMedyayiDaSiler() {
        cal(30, "Silinecek", "Kanal")
        motor.topla()
        assertNotNull(depo.ilkAn(Defter.MEDYA))
        assertNotNull(depo.ilkAn(Defter.MEDYA_AD))
        assertTrue(kayit.medyaUygulamalari().isNotEmpty())

        // "Kulis geçmişini sil" bütün kaynakları siler (kapının yaptığı).
        saat.simdi = zaman("2026-03-12T12:30")
        Kaynak.entries.forEach { motor.kaynagiSil(it) }
        assertNull(depo.ilkAn(Defter.MEDYA))
        assertNull(depo.ilkAn(Defter.MEDYA_AD))
        assertTrue(kayit.medyaUygulamalari().isEmpty())
        assertTrue(kapsam().isEmpty())
        assertTrue(motor.gun().halka.medya.isEmpty())

        // Silinen dönem geri gelmez: kapsam silme anından başlar.
        saat.simdi = zaman("2026-03-12T13:00")
        motor.topla()
        assertEquals(listOf(Aralik(an("2026-03-12T12:30"), an("2026-03-12T13:00"))), kapsam())
    }

    @Test
    fun kaynakDurumuBaglantiyiVeSonGununDokumunuVerir() {
        cal(40, "Ekmek", "Mutfak")
        cal(5, null, paket = "ornek.muzik")
        val d = motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }
        assertTrue(d.calisiyor)
        val m = d.medya!!
        assertTrue(m.bagli)
        assertEquals(simdi(), m.sonGorulmeMs)
        assertEquals(
            listOf(MedyaUygulamaTeshisi("Kısa Video", 1, 1, 1, 1), MedyaUygulamaTeshisi("Müzik", 1, 0, 0, 0)),
            m.uygulamalar,
        )
        medya.bagli = null
        assertFalse(motor.kaynaklar().first { it.kaynak == Kaynak.MEDYA }.medya!!.bagli)
    }

    @Test
    fun medyaOlayiEskiGunlerinOnbelleginiDusurmez() {
        // Üç gün önce bir oturum; o gün hesaplanıp önbelleğe girer.
        saat.simdi = zaman("2026-03-09T12:00")
        medya.bagli = an("2026-03-09T08:00")
        cal(30, "Eski")
        saat.simdi = zaman("2026-03-12T12:00")
        motor.topla()
        motor.gun(GUN.minusDays(3))
        val once = motor.gunHesabiSayisi.get()
        cal(10, "Yeni")
        motor.gun(GUN.minusDays(3))
        assertEquals("yeni olay üç gün önceyi yeniden hesaplatmaz", once, motor.gunHesabiSayisi.get())
        assertEquals(listOf("Yeni"), motor.gun().halka.medya.map { it.baslik })
    }
}

/** Defter başına budama, iki depoda da. */
class MedyaBudamaTest {
    @get:Rule
    val klasor = TemporaryFolder()
    private val gunMs = 86_400_000L

    private fun dene(depo: GozlemDeposu) {
        val eski = 10 * gunMs + 5
        val yeni = 200 * gunMs + 5
        for (d in listOf(Defter.MEDYA, Defter.MEDYA_AD, Defter.EKRAN)) depo.ekle(d, listOf(HamSatir(eski, "eski"), HamSatir(yeni, "yeni")))
        depo.buda(Defter.MEDYA_AD, 100 * gunMs)
        assertEquals(listOf("yeni"), depo.oku(Defter.MEDYA_AD, 0, Long.MAX_VALUE / 4).map { it.govde })
        assertEquals("öteki defterlere dokunulmaz", 2, depo.oku(Defter.MEDYA, 0, Long.MAX_VALUE / 4).size)
        assertEquals(2, depo.oku(Defter.EKRAN, 0, Long.MAX_VALUE / 4).size)
        // Kaynağı silmek iki defteri de siler; başka kaynağa dokunmaz.
        depo.tabloYaz("medya-uygulamalar", mapOf("p" to "Ad\tvideo"))
        depo.tabloYaz("ekran-uygulamalar", mapOf("p" to "Ad\tvideo"))
        depo.sil(Kaynak.MEDYA)
        assertNull(depo.ilkAn(Defter.MEDYA))
        assertNull(depo.ilkAn(Defter.MEDYA_AD))
        assertTrue(depo.tablo("medya-uygulamalar").isEmpty())
        assertEquals(1, depo.tablo("ekran-uygulamalar").size)
        assertEquals(2, depo.oku(Defter.EKRAN, 0, Long.MAX_VALUE / 4).size)
    }

    @Test fun bellekDeposu() = dene(BellekGozlemDeposu())

    @Test fun dosyaDeposu() = dene(DosyaGozlemDeposu(File(klasor.root, "gozlem")))
}
