package dev.eren.ajanda.ekran.sahne.kulis.medya

import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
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
        // Dinleyici bağlanmadan önceki sabah da bilinmiyor.
        assertEquals("Çalan medya bilinmiyor", HalkaMetni.okuma(h, 6 * 60).ek)
    }

    @Test
    fun gunDokumuBilinmeyenAraliklariYazar() {
        val satirlar = HalkaMetni.dokum(HalkaEsleyici.esle(dunBosluklu())).filter { "bilinmiyor" in it.metin }
        assertEquals(listOf("00:00–08:00", "14:00–17:00"), satirlar.map { it.saat })
        assertEquals(listOf(0, 14 * 60), satirlar.map { it.dk })
        assertTrue(satirlar.all { it.tur == DokumTuru.MEDYA_YOK && it.metin == HalkaMetni.MEDYA_BILINMIYOR_ARALIK })
        assertTrue(satirlar[1].erisim, satirlar[1].erisim.endsWith(", çalan medya bu aralıkta bilinmiyor"))
    }

    /** Halkanın modeli boşlukları ayrı taşır: çizimde noktalı yay, lejantta "medya bilinmiyor". */
    @Test
    fun halkaBosluklariAyriTasir() {
        val g = dunBosluklu()
        val h = HalkaEsleyici.esle(g)
        assertEquals(listOf(HalkaAraligi(0.0, 8 * 60.0), HalkaAraligi(14 * 60.0, 17 * 60.0)), h.medyaBosluklari)
        assertEquals("oturumlar eskisi gibi", listOf("Kısa Video", "Müzik"), h.medya.map { it.uygulama })
        assertTrue(HalkaSahnesi(h).medyaBosluklari.size == 2)
        // Motorun kendisi de aynı şeyi söyler; 30 saniyeden kısa kopukluk boşluk sayılmaz.
        assertEquals(h.medyaBosluklari.size, g.halka.gozlenmeyenler(Kaynak.MEDYA).size)
        val kisa = g.halka.copy(
            kapsamlar = mapOf(Kaynak.MEDYA to listOf(Aralik(g.halka.basMs, g.halka.basMs + 3_600_000), Aralik(g.halka.basMs + 3_620_000, g.halka.bitMs))),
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
        assertEquals(listOf(RepertuvarBoslugu(0, 8 * 60), RepertuvarBoslugu(14 * 60, 17 * 60)), dunSayfasi.repertuvarBosluklari)
        assertEquals(
            "00:00–08:00 ve 14:00–17:00 arası bilinmiyor. Liste eksik olabilir.",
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

    /** Dinleyicinin hiç bağlı olmadığı gün: Repertuvar boş listeyle değil, "bilinmiyor" notuyla görünür. */
    @Test
    fun hicGozlenmeyenGundeRepertuvarBilinmiyorDer() {
        // Önceki gün yalnız telefon kullanımı var; çalan medya o gün henüz gözlenmiyordu.
        kullanim.olaylar.addAll(dev.eren.ajanda.gozlem.oturum("2026-03-10T09:00", "2026-03-10T09:30", "ornek.video"))
        saat.simdi = zaman("2026-03-10T10:00")
        medya.bagli = null
        motor.topla()
        medya.bagli = an("2026-03-11T08:00")
        dunBosluklu()
        val sayfalar = (KulisEsleyici.oku(MotorKulisKaynagi(motor, toplasin = false)) as KulisHali.Hazir).sayfalar
        val onceki = sayfalar.gunler.single { it.tarih == dun.minusDays(1) }
        assertTrue(onceki.repertuvar.isEmpty())
        assertEquals(listOf(RepertuvarBoslugu(0, 1440, butunGun = true)), onceki.repertuvarBosluklari)
        assertEquals(RepertuvarMetni.BUTUN_GUN_BILINMIYOR, RepertuvarMetni.boslukNotu(onceki.repertuvarBosluklari, satirVar = false))
    }
}
