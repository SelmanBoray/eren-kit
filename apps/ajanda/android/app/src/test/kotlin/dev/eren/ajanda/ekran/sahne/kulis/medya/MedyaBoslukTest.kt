package dev.eren.ajanda.ekran.sahne.kulis.medya

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisGunu
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarBoslugu
import dev.eren.ajanda.ekran.sahne.kulis.halka.DokumTuru
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaAraligi
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMetni
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaSahnesi
import dev.eren.ajanda.ekran.sahne.kulis.repertuvar.RepertuvarMetni
import dev.eren.ajanda.gozlem.Aralik
import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.GozlemKaynaklari
import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.MedyaHesabi
import dev.eren.ajanda.gozlem.MedyaOlayTuru
import dev.eren.ajanda.gozlem.MedyaOlayi
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekMedya
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.SabitSaat
import dev.eren.ajanda.gozlem.SahteKullanim
import dev.eren.ajanda.gozlem.SahteMedya
import dev.eren.ajanda.gozlem.an
import dev.eren.ajanda.gozlem.zaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Geçmişteki medya kapsam boşluğu (dinleyicinin bağlı olmadığı aralık) sessizlikten ayırt edilir: "bilinmiyor"dur,
 * "bir şey çalmadı" değil. Senaryo gözden geçirmedeki gibi: dinleyici dün 14:00–17:00 arası ölüydü, sonra yeniden
 * bağlandı; bugün öğlen düne bakılıyor.
 *
 * "Bilinmiyor" yalnız kaynağın yaşadığı dönemin içindeki kopukluklar içindir: kaynağın ilk gözleminden (ve "Kulis
 * geçmişini sil"den) önceki zamanda medyanın hiçbir izi olmaz; o günler kaynak eklenmeden önceki hâliyle görünür.
 * Temel senaryoda kaynak ilk kez dün 08:00'de gözlendi (dün açılış günüdür).
 */
class MedyaBoslukTest {
    private val saat = SabitSaat(zaman("2026-03-11T08:00"))
    private val medya = SahteMedya(bagli = an("2026-03-11T08:00"))
    private val kullanim = SahteKullanim()
    private val motor = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(kullanim = kullanim, medya = medya), saat)
    private val dun: LocalDate = LocalDate.of(2026, 3, 11)

    private fun cal(bas: String, bit: String, no: String, paket: String, baslik: String) {
        saat.simdi = zaman(bit)
        motor.medyaOlaylari(
            listOf(MedyaOlayi(an(bas), MedyaOlayTuru.BASLADI, no, paket, baslik), MedyaOlayi(an(bit), MedyaOlayTuru.BITTI, no)),
            medya.bagli!!,
        )
    }

    private fun topla(t: String) {
        saat.simdi = zaman(t)
        motor.topla()
    }

    private fun dunBosluklu(): GunGorunumu {
        topla("2026-03-11T08:00") // dinleyici 08:00'de bağlandı
        cal("2026-03-11T13:00", "2026-03-11T13:40", "v1", "ornek.video", "Ekmek")
        topla("2026-03-11T14:00") // dinleyicinin yaşadığı bilinen son an
        medya.bagli = null
        topla("2026-03-11T16:00") // süreç ölü: kapsam uzamaz
        medya.bagli = an("2026-03-11T17:00")
        saat.simdi = zaman("2026-03-11T17:00")
        motor.medyaOlaylari(emptyList(), medya.bagli!!) // yeniden bağlandı
        cal("2026-03-11T20:00", "2026-03-11T20:30", "m1", "ornek.muzik", "Gece Treni")
        var t = zaman("2026-03-11T21:00")
        while (!t.isAfter(zaman("2026-03-12T12:00"))) {
            saat.simdi = t
            motor.topla()
            t = t.plusHours(1)
        }
        return motor.gun(dun)
    }

    @Test
    fun okumaSatiriKapsamBoslugunuSessizliktenAyirir() {
        val h = HalkaEsleyici.esle(dunBosluklu())
        val boslukta = HalkaMetni.okuma(h, 15 * 60)
        assertEquals("Çalan medya bilinmiyor", boslukta.ek)
        assertTrue(boslukta.erisim, boslukta.erisim.endsWith(", çalan medya bilinmiyor"))
        // Dinleyici bağlıyken ve bir şey çalmıyorken ek yok: orası gerçekten sessiz.
        assertNull(HalkaMetni.okuma(h, 10 * 60).ek)
        assertNull(HalkaMetni.okuma(h, 18 * 60).ek)
        assertEquals("Kısa Video çalıyordu", HalkaMetni.okuma(h, 13 * 60 + 10).ek)
        // Kaynağın ilk gözleminden önceki sabah: medyanın izi yok (bilinmiyor da denmez).
        assertNull(HalkaMetni.okuma(h, 6 * 60).ek)
        assertNull(HalkaMetni.okuma(h, 0).ek)
    }

    @Test
    fun gunDokumuBilinmeyenAraliklariYazar() {
        val satirlar = HalkaMetni.dokum(HalkaEsleyici.esle(dunBosluklu())).filter { "bilinmiyor" in it.metin }
        // Açılış günü: yalnız açılıştan sonraki kopukluk yazılır (00:00–08:00 kaynağın ilk gözleminden öncedir).
        assertEquals(listOf("14:00–17:00"), satirlar.map { it.saat })
        assertEquals(listOf(14 * 60), satirlar.map { it.dk })
        assertTrue(satirlar.all { it.tur == DokumTuru.MEDYA_YOK && it.metin == HalkaMetni.MEDYA_BILINMIYOR_ARALIK })
        assertTrue(satirlar[0].erisim, satirlar[0].erisim.endsWith(", çalan medya bu aralıkta bilinmiyor"))
    }

    /** Halkanın modeli boşlukları ayrı taşır: çizimde noktalı yay, lejantta "medya bilinmiyor". */
    @Test
    fun halkaBosluklariAyriTasir() {
        val g = dunBosluklu()
        val h = HalkaEsleyici.esle(g)
        assertEquals(listOf(HalkaAraligi(14 * 60.0, 17 * 60.0)), h.medyaBosluklari)
        assertEquals("oturumlar eskisi gibi", listOf("Kısa Video", "Müzik"), h.medya.map { it.uygulama })
        assertTrue(HalkaSahnesi(h).medyaBosluklari.size == 1)
        // Motorun kendisi de aynı şeyi söyler; 30 saniyeden kısa kopukluk boşluk sayılmaz.
        assertEquals(listOf(Aralik(an("2026-03-11T14:00"), an("2026-03-11T17:00"))), g.halka.gozlenmeyenler(Kaynak.MEDYA))
        val sekiz = an("2026-03-11T08:00")
        val kisa = g.halka.copy(
            kapsamlar = mapOf(Kaynak.MEDYA to listOf(Aralik(sekiz, sekiz + 3_600_000), Aralik(sekiz + 3_620_000, g.halka.bitMs))),
        )
        assertEquals(1, kisa.gozlenmeyenler(Kaynak.MEDYA).size)
        assertTrue(kisa.gozlenmeyenler(Kaynak.MEDYA, MedyaHesabi.EN_KISA_MS).isEmpty())
    }

    /** Bugünde boşluk şimdide biter (gelecek "bilinmiyor" değildir); dinleyici bağlıyken gün boşluksuzdur. */
    @Test
    fun bugundeBoslukSimdideBiterBagliGundeBoslukYok() {
        val kopuk = HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.KOPUK).gun())
        assertEquals(listOf(HalkaAraligi(18 * 60 + 40.0, 21 * 60 + 30.0)), kopuk.medyaBosluklari)
        assertTrue(HalkaMetni.okuma(kopuk, kopuk.ustDk).ek!!.endsWith(HalkaMetni.MEDYA_BILINMIYOR))
        assertTrue(HalkaMetni.okuma(kopuk, 20 * 60).ek!!.endsWith(HalkaMetni.MEDYA_BILINMIYOR))
        assertTrue(HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.DOLU).gun()).medyaBosluklari.isEmpty())
        // Kaynak yokken ya da izinsizken boşluk da yok: medyanın hiçbir izi olmaz.
        assertTrue(HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU).gun()).medyaBosluklari.isEmpty())
        assertTrue(HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.DOLU, medya = OrnekMedya.IZIN_YOK).gun()).medyaBosluklari.isEmpty())
    }

    @Test
    fun repertuvarBoslugunuNotundaSoyler() {
        dunBosluklu()
        val sayfalar = (KulisEsleyici.oku(MotorKulisKaynagi(motor, toplasin = false)) as KulisHali.Hazir).sayfalar
        val dunSayfasi = sayfalar.gunler.single { it.tarih == dun }
        assertEquals(listOf("Ekmek", "Gece Treni"), dunSayfasi.repertuvar.map { it.baslik })
        assertEquals(listOf(RepertuvarBoslugu(14 * 60, 17 * 60)), dunSayfasi.repertuvarBosluklari)
        assertEquals(
            "14:00–17:00 arası bilinmiyor. Liste eksik olabilir.",
            RepertuvarMetni.boslukNotu(dunSayfasi.repertuvarBosluklari, satirVar = true),
        )
        // Bugün baştan beri gözlendi: not yok.
        assertTrue(sayfalar.bugun.repertuvarBosluklari.isEmpty())
        // Ad saklama kapalıyken Repertuvar görünmez: notu da yok.
        motor.medyaAdlariniSakla(false)
        val kapali = (KulisEsleyici.oku(MotorKulisKaynagi(motor, toplasin = false)) as KulisHali.Hazir).sayfalar
        assertTrue(kapali.gunler.all { it.repertuvarBosluklari.isEmpty() })
    }

    @Test
    fun repertuvarNotununBicimleri() {
        fun notu(vararg b: RepertuvarBoslugu, satirVar: Boolean = false) = RepertuvarMetni.boslukNotu(b.toList(), satirVar)
        assertNull(notu())
        assertEquals("14:00–17:00 arası bilinmiyor.", notu(RepertuvarBoslugu(840, 1020)))
        assertEquals("18:40–24:00 arası bilinmiyor. Liste eksik olabilir.", notu(RepertuvarBoslugu(1120, 1440), satirVar = true))
        assertEquals(
            "Günün 3 aralığı bilinmiyor (toplam 2 sa 30 dk).",
            notu(RepertuvarBoslugu(0, 60), RepertuvarBoslugu(120, 180), RepertuvarBoslugu(600, 630)),
        )
        // Günün tamamı bilinmiyorsa (dinleyici o gün hiç bağlanmadı) liste zaten yoktur.
        assertEquals(RepertuvarMetni.BUTUN_GUN_BILINMIYOR, notu(RepertuvarBoslugu(0, 1440, butunGun = true), satirVar = true))
    }

    private fun sayfalar(m: GozlemMotoru = motor) = (KulisEsleyici.oku(MotorKulisKaynagi(m, toplasin = false)) as KulisHali.Hazir).sayfalar

    /** Günde medyanın hiçbir izi yok: halkada, lejantta, okumada, dökümde ve Repertuvar'da. */
    private fun medyasiz(gun: KulisGunu) {
        val h = HalkaEsleyici.esle(gun.gorunum)
        assertTrue("${gun.tarih}: halkada bilinmeyen aralık", h.medyaBosluklari.isEmpty())
        assertTrue("${gun.tarih}: halkada dinleme", h.medya.isEmpty())
        assertTrue(HalkaSahnesi(h).medyaBosluklari.isEmpty())
        assertTrue("${gun.tarih}: dökümde medya", HalkaMetni.dokum(h).none { it.tur == DokumTuru.MEDYA_YOK || "medya" in it.metin })
        for (dk in 0 until 1440 step 90) {
            val ek = HalkaMetni.okuma(h, dk).ek.orEmpty()
            assertTrue("${gun.tarih} $dk: $ek", "medya" !in ek && "çalıyor" !in ek)
        }
        assertTrue(gun.gorunum.halka.gozlenmeyenler(Kaynak.MEDYA).isEmpty())
        assertTrue("${gun.tarih}: Repertuvar", gun.repertuvar.isEmpty() && gun.repertuvarBosluklari.isEmpty())
        assertNull(RepertuvarMetni.boslukNotu(gun.repertuvarBosluklari, satirVar = false))
    }

    /**
     * Kaynağın ilk gözleminden önceki gün: Repertuvar görünmez, halkada ve okumada medyanın izi yoktur (eskiden bütün gün
     * "bilinmiyor" çiziliyordu).
     */
    @Test
    fun kaynakAcilmadanOncekiGundeMedyaninIziYok() {
        // Önceki gün yalnız telefon kullanımı var; çalan medya o gün henüz gözlenmiyordu.
        kullanim.olaylar.addAll(dev.eren.ajanda.gozlem.oturum("2026-03-10T09:00", "2026-03-10T09:30", "ornek.video"))
        saat.simdi = zaman("2026-03-10T10:00")
        medya.bagli = null
        motor.topla()
        medya.bagli = an("2026-03-11T08:00")
        dunBosluklu()
        val s = sayfalar()
        medyasiz(s.gunler.single { it.tarih == dun.minusDays(1) })
        // Açılış günü yalnız açılıştan sonraki kopukluğu gösterir.
        assertEquals(listOf(RepertuvarBoslugu(14 * 60, 17 * 60)), s.gunler.single { it.tarih == dun }.repertuvarBosluklari)
    }

    /**
     * Engel senaryosu: telefon kullanımı günlerdir toplanıyor, çalan medyanın izni bugün 15:00'te verildi. Önceki günlerin
     * sayfaları, çalan medya kaynağı hiç olmayan bir motorun sayfalarıyla aynı görünür; bugünün 15:00'ten öncesi de izsizdir.
     */
    @Test
    fun kaynakBugunAcilincaOncekiGunlerKaynakYokkenkiGibiGorunur() {
        val saat = SabitSaat(zaman("2026-03-08T22:00"))
        val kullanim = SahteKullanim()
        val medya = SahteMedya(izinDurumu = IzinDurumu.YOK)
        val medyali = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(kullanim = kullanim, medya = medya), saat)
        val yalin = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(kullanim = kullanim), saat)
        for (g in 8..11) {
            kullanim.olaylar.addAll(dev.eren.ajanda.gozlem.oturum("2026-03-%02dT09:00".format(g), "2026-03-%02dT09:30".format(g), "ornek.video"))
            saat.simdi = zaman("2026-03-%02dT22:00".format(g))
            medyali.topla()
            yalin.topla()
        }
        kullanim.olaylar.addAll(dev.eren.ajanda.gozlem.oturum("2026-03-12T09:00", "2026-03-12T09:30", "ornek.video"))
        medya.izinDurumu = IzinDurumu.VAR
        medya.bagli = an("2026-03-12T15:00")
        saat.simdi = zaman("2026-03-12T15:00")
        medyali.medyaOlaylari(emptyList(), medya.bagli!!)
        saat.simdi = zaman("2026-03-12T15:40")
        medyali.medyaOlaylari(
            listOf(
                MedyaOlayi(an("2026-03-12T15:10"), MedyaOlayTuru.BASLADI, "v1", "ornek.video", "Ekmek"),
                MedyaOlayi(an("2026-03-12T15:40"), MedyaOlayTuru.BITTI, "v1"),
            ),
            medya.bagli!!,
        )
        saat.simdi = zaman("2026-03-12T18:00")
        medyali.topla()
        yalin.topla()

        val s = sayfalar(medyali)
        val eskiler = sayfalar(yalin)
        assertEquals(5, s.gunler.size)
        for ((gun, eski) in s.gunler.zip(eskiler.gunler).dropLast(1)) {
            medyasiz(gun)
            val h = HalkaEsleyici.esle(gun.gorunum)
            assertEquals("${gun.tarih}: halka kaynak yokkenki ile aynı", HalkaEsleyici.esle(eski.gorunum), h)
            assertEquals(HalkaMetni.dokum(HalkaEsleyici.esle(eski.gorunum)), HalkaMetni.dokum(h))
        }
        // Bugün: iznin verildiği andan öncesi izsiz, sonrası gözlendi (kopukluk yok).
        val bugun = HalkaEsleyici.esle(s.bugun.gorunum)
        assertTrue(bugun.medyaBosluklari.isEmpty())
        assertNull(HalkaMetni.okuma(bugun, 10 * 60).ek)
        assertNull(HalkaMetni.okuma(bugun, 16 * 60).ek)
        assertEquals("Kısa Video çalıyordu", HalkaMetni.okuma(bugun, 15 * 60 + 20).ek)
        assertEquals(listOf("Ekmek"), s.bugun.repertuvar.map { it.baslik })
        assertTrue(s.bugun.repertuvarBosluklari.isEmpty())
    }

    /** "Kulis geçmişini sil"den önceki zaman da medyasızdır: silinen günler ve bugünün silme anından öncesi. */
    @Test
    fun gecmisSilinirseSilmedenOncekiZamanMedyasizGorunur() {
        dunBosluklu() // şimdi 12 Mart 12:00
        motor.kaynagiSil(Kaynak.MEDYA)
        motor.medyaOlaylari(emptyList(), medya.bagli!!)
        cal("2026-03-12T12:10", "2026-03-12T12:40", "v2", "ornek.video", "Silmeden Sonra")
        topla("2026-03-12T14:00")
        val s = sayfalar()
        medyasiz(s.gunler.single { it.tarih == dun })
        val bugun = HalkaEsleyici.esle(s.bugun.gorunum)
        assertTrue("silme anından öncesi bilinmiyor çizilmez", bugun.medyaBosluklari.isEmpty())
        assertNull(HalkaMetni.okuma(bugun, 9 * 60).ek)
        assertEquals("Kısa Video çalıyordu", HalkaMetni.okuma(bugun, 12 * 60 + 20).ek)
        assertEquals(listOf("Silmeden Sonra"), s.bugun.repertuvar.map { it.baslik })
        assertTrue(s.bugun.repertuvarBosluklari.isEmpty())
    }

    /**
     * Kaynağın yaşadığı dönemin içi eskisi gibidir: kaynak 9 Mart akşamı gözlenmeye başladı, dinleyici 10 Mart'ta hiç
     * bağlanmadı, 11 Mart 08:00'de döndü. 10 Mart baştan sona, 11 Mart'ın sabahı ve öğleden sonrası bilinmiyor.
     */
    @Test
    fun yasananDonemdeHicGozlenmeyenGunVeSabahBilinmiyorKalir() {
        medya.bagli = an("2026-03-09T20:00")
        topla("2026-03-09T20:00")
        topla("2026-03-09T22:00")
        medya.bagli = null
        kullanim.olaylar.addAll(dev.eren.ajanda.gozlem.oturum("2026-03-10T09:00", "2026-03-10T09:30", "ornek.video"))
        topla("2026-03-10T10:00")
        medya.bagli = an("2026-03-11T08:00")
        val dunGorunumu = dunBosluklu()
        val s = sayfalar()

        // Hiç gözlenmeyen gün: Repertuvar boş listeyle değil, "bilinmiyor" notuyla görünür.
        val onceki = s.gunler.single { it.tarih == dun.minusDays(1) }
        assertTrue(onceki.repertuvar.isEmpty())
        assertEquals(listOf(RepertuvarBoslugu(0, 1440, butunGun = true)), onceki.repertuvarBosluklari)
        assertEquals(RepertuvarMetni.BUTUN_GUN_BILINMIYOR, RepertuvarMetni.boslukNotu(onceki.repertuvarBosluklari, satirVar = false))
        assertEquals(listOf(HalkaAraligi(0.0, 1440.0)), HalkaEsleyici.esle(onceki.gorunum).medyaBosluklari)

        // Dün: dinleyici bağlanmadan önceki sabah da bilinmiyor (kaynak o sırada yaşıyordu).
        val h = HalkaEsleyici.esle(dunGorunumu)
        assertEquals(listOf(HalkaAraligi(0.0, 8 * 60.0), HalkaAraligi(14 * 60.0, 17 * 60.0)), h.medyaBosluklari)
        assertEquals("Çalan medya bilinmiyor", HalkaMetni.okuma(h, 6 * 60).ek)
        val satirlar = HalkaMetni.dokum(h).filter { "bilinmiyor" in it.metin }
        assertEquals(listOf("00:00–08:00", "14:00–17:00"), satirlar.map { it.saat })
        assertEquals(listOf(0, 14 * 60), satirlar.map { it.dk })
        val dunSayfasi = s.gunler.single { it.tarih == dun }
        assertEquals(listOf(RepertuvarBoslugu(0, 8 * 60), RepertuvarBoslugu(14 * 60, 17 * 60)), dunSayfasi.repertuvarBosluklari)
        assertEquals(
            "00:00–08:00 ve 14:00–17:00 arası bilinmiyor. Liste eksik olabilir.",
            RepertuvarMetni.boslukNotu(dunSayfasi.repertuvarBosluklari, satirVar = true),
        )

        // Açılış günü (9 Mart): 20:00'den öncesi izsiz; 22:00'den sonraki kopukluk bilinmiyor.
        val acilis = motor.gun(dun.minusDays(2))
        assertEquals(listOf(Aralik(an("2026-03-09T22:00"), an("2026-03-10T00:00"))), acilis.halka.gozlenmeyenler(Kaynak.MEDYA))
        assertEquals(listOf(HalkaAraligi(22 * 60.0, 1440.0)), HalkaEsleyici.esle(acilis).medyaBosluklari)
    }
}
