package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Her eşiğin iki yanı: sınırda madde doğar, bir adım altında doğmaz (EZBER.md §2.2). */
class EzberEsikTest {

    // ---- rutin.is --------------------------------------------------------------------------------------------------

    private val spor = EzberIsi("Spor", 19 * 60)

    /** [hafta] hafta; Perşembeler [sporlu] (hafta sırası) ise spor biter; [gozlenmeyen] Perşembelerde ajanda kapalı. */
    private fun rutin(hafta: Int, sporlu: Set<Int>, gozlenmeyen: Set<Int> = emptySet()) = ezberGunleri(hafta * 7) { t, i ->
        val h = i / 7
        val per = t.dayOfWeek == DayOfWeek.THURSDAY
        ezberGunu(
            t,
            kapsam = if (per && h in gozlenmeyen) TAM + (Kaynak.AJANDA to 0.5) else TAM,
            isler = if (per && h in sporlu) listOf(spor) else emptyList(),
        )
    }

    private fun rutinTutan(g: List<EzberGunu>) = RutinIsUretici.son(g).singleOrNull()

    @Test
    fun rutinEnAzDortGozlenenHafta() {
        assertNull(rutinTutan(rutin(3, setOf(0, 1, 2))))
        val t = rutinTutan(rutin(4, setOf(0, 1, 2, 3)))!!
        assertEquals("rutin.is:spor:4:aksam", t.anahtar)
        assertEquals(Dayanak(4, 4, DayanakBirimi.HAFTA, PZT.plusDays(3), PZT.plusDays(24)), t.dayanak)
        assertEquals(listOf(true, true, true, true), t.cetele)
        assertEquals("Perşembe akşamları genelde “Spor” işini bitiriyorsun.", RutinIsUretici.cumle(t, false))
        assertEquals("Perşembe akşamları genelde “Spor” işini bitiriyordun.", RutinIsUretici.cumle(t, true))
    }

    @Test
    fun rutinDortteUcKurali() {
        assertEquals(4, rutinTutan(rutin(5, setOf(0, 1, 2, 3)))!!.dayanak.tutan) // 4/5
        assertNull(rutinTutan(rutin(6, setOf(0, 1, 2, 3)))) // 4/6
        assertEquals(6, rutinTutan(rutin(8, setOf(0, 1, 2, 3, 4, 5)))!!.dayanak.tutan) // 6/8 = %75 tam sınır
        assertNull(rutinTutan(rutin(7, setOf(0, 1, 2, 3, 4)))) // 5/7
        assertNull(rutinTutan(rutin(4, setOf(0, 1, 2)))) // 3/4 = %75 ama tutan 4'ten az
    }

    @Test
    fun rutinGozlenmeyenHaftaPaydayaGirmez() {
        val t = rutinTutan(rutin(5, setOf(0, 1, 3, 4), gozlenmeyen = setOf(2)))!!
        assertEquals(4, t.dayanak.gozlenen)
        assertEquals(4, t.dayanak.tutan)
    }

    @Test
    fun rutinPencereSekizHafta() {
        // 10 hafta: ilk dört hafta spor, sonra yok; pencere son sekiz haftayı görür (2/8).
        assertNull(rutinTutan(rutin(10, setOf(0, 1, 2, 3))))
    }

    @Test
    fun rutinGeceyeKayar() {
        val g = ezberGunleri(28) { t, _ ->
            ezberGunu(t, isler = if (t.dayOfWeek == DayOfWeek.FRIDAY) listOf(EzberIsi("Okuma", 60)) else emptyList())
        } + ezberGunu(PZT.plusDays(28))
        val t = RutinIsUretici.son(g).single()
        assertEquals("rutin.is:okuma:4:gece", t.anahtar)
        assertEquals("Perşembe geceleri genelde “Okuma” işini bitiriyorsun.", RutinIsUretici.cumle(t, false))
    }

    @Test
    fun rutinUnutulanKanitKullanilmaz() {
        val g = rutin(5, setOf(0, 1, 2, 3, 4))
        val ilkGun = PZT.plusDays(14)
        assertTrue(RutinIsUretici.uret(g, g.last().tarih) { if (it == "rutin.is:spor:4:aksam") ilkGun else null }.isEmpty())
        assertEquals(1, RutinIsUretici.uret(g, g.last().tarih) { if (it == "baska") ilkGun else null }.size)
    }

    // ---- ilgi.medya ------------------------------------------------------------------------------------------------

    /** 28 gün; [gunler] günlerinde (0..27) "Kanal A" [dk] dakika. */
    private fun medya(gunler: Set<Int>, dk: Int, ad: String = "Kanal A") = ezberGunleri(28) { t, i ->
        ezberGunu(t, medya = if (i in gunler) listOf(EzberMedya(ad, dk, UygulamaTuru.VIDEO)) else emptyList())
    }

    @Test
    fun medyaIkiSaatVeUcHafta() {
        // Haftalar (son günden geriye): 0-6, 7-13, 14-20, 21-27.
        assertNull(IlgiMedyaUretici.son(medya(setOf(7, 14, 21), 39)).singleOrNull()) // 117 dk
        val t = IlgiMedyaUretici.son(medya(setOf(7, 14, 21), 40)).single() // 120 dk
        assertEquals("ilgi.medya:kanal a", t.anahtar)
        assertEquals(3, t.dayanak.tutan)
        assertEquals(4, t.dayanak.gozlenen)
        assertEquals(listOf(false, true, true, true), t.cetele)
        assertEquals("Son bir ayda en çok “Kanal A” izledin: iki saat, üç ayrı haftada.", IlgiMedyaUretici.cumle(t, false))
        assertTrue(IlgiMedyaUretici.cumle(t, true).startsWith("5 Ocak–1 Şubat arasında en çok “Kanal A” izledin"))
        // İki hafta yetmez (süre bol olsa da).
        assertNull(IlgiMedyaUretici.son(medya(setOf(14, 15, 21, 22), 300)).singleOrNull())
    }

    @Test
    fun medyaEnCokYalnizEnUzuna() {
        val g = ezberGunleri(28) { t, i ->
            ezberGunu(
                t,
                medya = listOf(EzberMedya("Kanal A", 60, UygulamaTuru.VIDEO), EzberMedya("Sanatçı B", if (i % 7 == 0) 50 else 0, UygulamaTuru.MUZIK)),
            )
        }
        val l = IlgiMedyaUretici.son(g).associateBy { it.anahtar }
        assertEquals("1", l.getValue("ilgi.medya:kanal a").degerler["enCok"])
        val b = l.getValue("ilgi.medya:sanatçı b")
        assertEquals("0", b.degerler["enCok"])
        assertEquals("Son bir ayda üç buçuk saat “Sanatçı B” dinledin, dört ayrı haftada.", IlgiMedyaUretici.cumle(b, false))
    }

    // ---- ritim -----------------------------------------------------------------------------------------------------

    @Test
    fun ilkDokunusOnDortGun() {
        val az = ezberGunleri(28) { t, i -> ezberGunu(t, ilkDokunus = if (i >= 15) 450 else null) } // 13 gün
        assertTrue(RitimUretici.son(az).none { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS })
        val yeter = ezberGunleri(28) { t, i -> ezberGunu(t, ilkDokunus = if (i >= 14) 450 else null) } // 14 gün
        val t = RitimUretici.son(yeter).single { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS }
        assertEquals("Telefonu genelde 07:30 civarı ilk kez eline alıyorsun.", RitimUretici.cumle(t, false))
    }

    @Test
    fun ilkDokunusDortteUcVePay() {
        fun g(sapan: Int, sapma: Int) = ezberGunleri(16) { t, i -> ezberGunu(t, ilkDokunus = if (i < sapan) 450 + sapma else 450) }
        // 16 günün 4'ü 11:00'de: 12/16 = %75 geçer; 5'i: 11/16 geçmez.
        assertEquals(12, RitimUretici.son(g(4, 210)).single { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS }.dayanak.tutan)
        assertTrue(RitimUretici.son(g(5, 210)).none { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS })
        // Pay sınırı: ortancadan tam 60 dakika "civarı"dır, 61 değil (5/16 sapan).
        assertEquals(16, RitimUretici.son(g(5, 60)).single { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS }.dayanak.tutan)
        assertTrue(RitimUretici.son(g(5, 61)).none { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS })
    }

    @Test
    fun uyanmaGrupBasinaBesGun() {
        // 28 gün: hafta içi 20 gün 07:00; hafta sonu 8 gün 09:30. Hafta sonunun yalnız 4'ü gözlenirse o grup düşer.
        fun g(haftaSonuGun: Int): List<EzberGunu> {
            var hs = 0
            return ezberGunleri(28) { t, _ ->
                val sonu = t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY
                val u = when {
                    !sonu -> EzberUyku(-30, 420)
                    hs++ < haftaSonuGun -> EzberUyku(60, 570)
                    else -> null
                }
                ezberGunu(t, uyku = u)
            }
        }
        val dort = RitimUretici.son(g(4)).single { it.tur == MaddeTuru.RITIM_UYANMA }
        assertEquals("Hafta içi genelde 07:00 civarı uyanıyorsun (tahmini).", RitimUretici.cumle(dort, false))
        val bes = RitimUretici.son(g(5)).single { it.tur == MaddeTuru.RITIM_UYANMA }
        assertEquals("Hafta içi genelde 07:00 civarı uyanıyorsun; hafta sonu 09:30 (tahmini).", RitimUretici.cumle(bes, false))
        assertEquals(25, bes.dayanak.gozlenen)
        val yatma = RitimUretici.son(g(5)).single { it.tur == MaddeTuru.RITIM_YATMA }
        assertEquals("Hafta içi genelde 23:30 civarı yatıyorsun; hafta sonu 01:00 (tahmini).", RitimUretici.cumle(yatma, false))
        assertEquals("Hafta içi genelde 23:30 civarı yatıyordun; hafta sonu 01:00 (tahmini).", RitimUretici.cumle(yatma, true))
        // Az gün: hiçbir grup beşe varmıyor.
        assertTrue(RitimUretici.son(g(5).take(4)).none { it.tur == MaddeTuru.RITIM_UYANMA })
    }

    @Test
    fun yatmaGeceYarisiniAsar() {
        val g = ezberGunleri(14) { t, i -> ezberGunu(t, uyku = EzberUyku(if (i % 2 == 0) -20 else 20, 420)) }
        val t = RitimUretici.son(g).single { it.tur == MaddeTuru.RITIM_YATMA }
        assertTrue(RitimUretici.cumle(t, false), RitimUretici.cumle(t, false).startsWith("Hafta içi genelde gece yarısı civarı yatıyorsun"))
    }

    @Test
    fun gozlenmeyenEkranGunuRitmeGirmez() {
        val g = ezberGunleri(28) { t, i -> ezberGunu(t, kapsam = if (i < 15) TAM + (Kaynak.EKRAN to 0.79) else TAM, ilkDokunus = 450) }
        assertTrue(RitimUretici.son(g).none { it.tur == MaddeTuru.RITIM_ILK_DOKUNUS }) // 13 gözlenen gün
    }

    // ---- degisim ---------------------------------------------------------------------------------------------------

    /** 42 biten gün: önceki 28 gün [once], son 14 gün [son] (sinyal "ekran"). */
    private fun degisim(once: Double, son: Double, sonGun: Int = 14, anahtar: String = "ekran") = ezberGunleri(42) { t, i ->
        val v = if (i < 28) once else son
        ezberGunu(t, olcumler = if (i < 28 || i >= 42 - sonGun) mapOf(anahtar to v) else emptyMap())
    }

    @Test
    fun degisimYuzdeYirmiBes() {
        val t = DegisimUretici.son(degisim(400.0, 300.0)).single()
        assertEquals("degisim:ekran:azaldi", t.anahtar)
        assertEquals("Son iki haftada günlük ekran süresi önceki dört haftadan %25 daha kısa.", DegisimUretici.cumle(t, false))
        assertEquals("42 güne bakarak.", EzberSesi.dayanakMetni(t.tur, t.dayanak, PZT))
        assertTrue(DegisimUretici.son(degisim(400.0, 301.0)).isEmpty()) // %24,75
        val artis = DegisimUretici.son(degisim(240.0, 300.0)).single()
        assertEquals("degisim:ekran:artti", artis.anahtar)
        assertEquals("Son iki haftada günlük ekran süresi önceki dört haftadan %25 daha uzun.", DegisimUretici.cumle(artis, false))
    }

    @Test
    fun degisimMutlakEnAz() {
        assertEquals(1, DegisimUretici.son(degisim(100.0, 40.0)).size) // 60 dk
        assertTrue(DegisimUretici.son(degisim(100.0, 41.0)).isEmpty()) // 59 dk (yüzde 59 olsa da)
        val t = DegisimUretici.son(degisim(4000.0, 3000.0, anahtar = "adim")).single() // 1.000 adım, %25
        assertEquals("Son iki haftada günlük adım sayın önceki dört haftadan %25 daha düşük.", DegisimUretici.cumle(t, false))
        assertTrue(DegisimUretici.son(degisim(3996.0, 2997.0, anahtar = "adim")).isEmpty()) // 999 adım, %25
    }

    @Test
    fun degisimEnAzGun() {
        assertEquals(1, DegisimUretici.son(degisim(400.0, 200.0, sonGun = 10)).size)
        assertTrue(DegisimUretici.son(degisim(400.0, 200.0, sonGun = 9)).isEmpty())
        // Önceki dönemde 19 gün yetmez.
        val g = degisim(400.0, 200.0).mapIndexed { i, d -> if (i < 9) d.copy(olcumler = emptyMap()) else d }
        assertTrue(DegisimUretici.son(g).isEmpty())
    }

    @Test
    fun degisimTesaduftenAyrilmaliDir() {
        // Aynı dağılımdan değerler (sabit tohum): fark ne kadar görünse de sınama geçmez.
        val r = kotlin.random.Random(7)
        val g = ezberGunleri(42) { t, _ -> ezberGunu(t, olcumler = mapOf("ekran" to (60 + r.nextInt(400)).toDouble())) }
        assertTrue(DegisimUretici.son(g).isEmpty())
        // Bugün (bitmemiş) hesaba girmez.
        val bugunlu = degisim(400.0, 200.0) + ezberGunu(PZT.plusDays(42), tamamlandi = false, olcumler = mapOf("ekran" to 9999.0))
        assertEquals("50", DegisimUretici.son(bugunlu).single().degerler["oran"])
    }

    // ---- ortak koşul ve yaşam döngüsü ------------------------------------------------------------------------------

    @Test
    fun ortakKosulOnDortGozlenenGun() {
        fun gunler(n: Int) = ezberGunleri(n) { t, _ -> ezberGunu(t, uyku = EzberUyku(-30, 420)) }
        fun hesap(n: Int) = EzberHesabi.hesapla(
            EzberGirdisi(PZT.plusDays(n.toLong()), gunler(n) + ezberGunu(PZT.plusDays(n.toLong()), tamamlandi = false), emptyMap()),
            listOf(RitimUretici),
        )
        // 13 gün: üretici uyanmayı bulur (hafta içi beş gün yeter) ama ekran kaynağı 14 gün gözlenmedi.
        assertTrue(RitimUretici.son(gunler(13)).any { it.tur == MaddeTuru.RITIM_UYANMA })
        val az = hesap(13)
        assertTrue(az.maddeler.isEmpty())
        assertEquals(EzberOgrenme(13, 14), az.ogreniyor)
        val yeter = hesap(14)
        assertEquals(setOf("ritim.uyanma", "ritim.yatma"), yeter.maddeler.map { it.anahtar }.toSet())
        assertNull(yeter.ogreniyor)
    }

    @Test
    fun halSinirlari() {
        val b = LocalDate.of(2026, 6, 1)
        assertEquals(MaddeHali.TAZE, EzberHesabi.hal(b, b))
        assertEquals(MaddeHali.TAZE, EzberHesabi.hal(b, b.minusDays(20)))
        assertEquals(MaddeHali.SOLUYOR, EzberHesabi.hal(b, b.minusDays(21)))
        assertEquals(MaddeHali.SOLUYOR, EzberHesabi.hal(b, b.minusDays(55)))
        assertEquals(MaddeHali.ESKI, EzberHesabi.hal(b, b.minusDays(56)))
        assertEquals(236, EzberHesabi.GERI_BAKIS_GUN)
    }

    @Test
    fun eskiMaddeGeriBakistanSonraDuser() {
        // İlk 15 günde ilk dokunuş var, sonra hiç yok: 236 gün geride kalınca madde hiç bulunmaz.
        val g = ezberGunleri(300) { t, i -> ezberGunu(t, ilkDokunus = if (i < 15) 450 else null) }
        fun hesap(gun: Int) = EzberHesabi.hesapla(EzberGirdisi(PZT.plusDays(gun.toLong()), g.take(gun + 1), emptyMap()), listOf(RitimUretici)).maddeler
        // İlk geçiş gün 13 (14. değer); son geçiş gün 28 (28 günlük pencerede 14 değer kalana dek).
        val son = hesap(100).single()
        assertEquals(MaddeHali.ESKI, son.hal)
        assertEquals(PZT.plusDays(28), son.sonGecisGun)
        assertEquals(PZT.plusDays(13), son.ilkGun)
        assertEquals(1, hesap(28 + 236).size)
        assertTrue(hesap(28 + 237).isEmpty())
    }
}
