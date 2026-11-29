package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

/**
 * Gün anlatısı (KULIS.md §10.1, §10.2, §10.6): suflörün sesi, dört yuva, Türkçe ekler, bilinmeyen sayı yok,
 * belirlenimci.
 */
class GunAnlatisiTest {
    private val ekran =
        oturum("2026-03-11T18:00", "2026-03-11T18:10", "ornek.akis") +
            oturum("2026-03-11T23:00", "2026-03-11T23:40", "ornek.video") +
            oturum("2026-03-12T07:10", "2026-03-12T07:30", "ornek.sohbet") +
            oturum("2026-03-12T10:00", "2026-03-12T10:20", "ornek.sohbet") +
            oturum("2026-03-12T13:00", "2026-03-12T13:40", "ornek.video") +
            oturum("2026-03-12T22:50", "2026-03-12T23:06", "ornek.akis") +
            oturum("2026-03-13T07:00", "2026-03-13T07:05", "ornek.sohbet")
    private val ajanda = AjandaVerisi(
        gunun = listOf(
            isi("a", saat = "09:00", durum = IsDurumu.TAMAM, baslik = "Kargo teslimi"),
            isi("b", saat = "15:00", durum = IsDurumu.TAMAM, baslik = "Su faturası"),
            isi("c", saat = "17:00"),
        ),
        tumu = emptyList(),
        olaylar = listOf(
            IsOlayi(an("2026-03-12T09:10"), IsOlayTuru.BITTI, "a", kesin = true),
            IsOlayi(an("2026-03-12T15:40"), IsOlayTuru.BITTI, "b", kesin = true),
        ),
    )

    private fun anlati(g: GunGirdisi, baglam: AnlatiBaglami? = null): Anlati {
        val s = GunHesabi.hesapla(g)
        return GunAnlatisi.kur(s.ozet, s.plan, s.halka, baglam)
    }

    private fun cumleler(m: String) = m.trim().split(Regex("""(?<=[.!?])\s+""")).filter { it.isNotBlank() }

    @Test
    fun doluGununHikayesi() {
        val a = anlati(girdi(ekran = ekran, ajanda = ajanda))
        val m = a.metin
        // Gün ve gece (kapanış) iki paragraf.
        assertEquals(2, a.paragraflar.size)
        assertTrue(a.paragraflar[1], a.paragraflar[1].contains("23:06'da"))
        assertTrue(m, m.startsWith("Telefona ilk 07:10'da dokundun.") || m.startsWith("Gün 07:10'da başladı; ilk açılan Sohbet oldu."))
        assertTrue(m, m.contains("Üç işin ikisi kapandı; ilki “Kargo teslimi”, 09:10'da.") || m.contains("Akşama kadar iki iş bitti; ilki “Kargo teslimi”, 09:10'da."))
        assertTrue(m, m.contains("13:40–22:50 arası telefon hiç açılmadı."))
        assertTrue(m, m.contains("Işıklar 23:06'da söndü.") || m.contains("Telefonu en son 23:06'da bıraktın."))
        // Şarj ve adım yoksa gecenin uyku tahmini düşük güvenlidir: söylenmez.
        assertFalse(m, m.contains("Uyku,"))
        assertTrue(m, cumleler(m).size in 3..5)
        assertEquals("Perşembe böyle geçti.", a.baslik)
        assertFalse(m, m.contains("null"))
        // Aynı gün hep aynı metni verir.
        assertEquals(a, anlati(girdi(ekran = ekran, ajanda = ajanda)))
    }

    @Test
    fun izinsizGunYalnizAjanda() {
        val a = anlati(girdi(ajanda = ajanda))
        val m = a.metin
        assertFalse(m, m.contains("ekran", ignoreCase = true))
        assertFalse(m, m.contains("adım"))
        assertFalse(m, m.contains("uyu", ignoreCase = true))
        assertTrue(m, m.startsWith("Ajandaya ilk 09:10'da uğradın."))
        assertTrue(m, m.contains("Üç işin ikisi kapandı.") || m.contains("Akşama kadar iki iş bitti."))
        assertTrue(m, cumleler(m).size in 2..3)
    }

    @Test
    fun bosGun() {
        val a = anlati(girdi())
        assertEquals("Kulise o gün pek bir şey düşmedi.", a.baslik)
        assertEquals(1, a.paragraflar.size)
        assertEquals("Kulise bugün pek bir şey düşmedi.", anlati(girdi(simdi = an("2026-03-12T10:00"))).baslik)
    }

    @Test
    fun gunSuruyorsaSimdilik() {
        val simdi = an("2026-03-12T14:00")
        val a = anlati(girdi(simdi = simdi, ekran = ekran.filter { it.anMs <= simdi }, ekranKapsam = Aralik(an("2026-03-10T00:00"), simdi), ajanda = ajanda))
        assertFalse(a.metin, a.metin.contains("söndü") || a.metin.contains("bıraktın") || a.metin.contains("Uyku,"))
        assertTrue(a.metin, a.metin.contains("Gün şimdilik "))
        assertTrue(a.baslik, a.baslik.startsWith("Perşembe "))
        assertFalse(a.baslik, a.baslik.contains("geçti"))
    }

    @Test
    fun kaliplarGundenGuneCesitlenir() {
        val ilkler = (0L..13L).map { n ->
            val t = GUN.plusDays(n)
            val e = oturum("${t}T08:00", "${t}T08:20", "ornek.sohbet") + oturum("${t}T12:00", "${t}T12:10", "ornek.akis")
            cumleler(anlati(girdi(tarih = t, simdi = an("2026-04-01T12:00"), ekran = e, ekranKapsam = Aralik(an("2026-03-10T00:00"), an("2026-04-01T12:00")))).metin).first()
        }.toSet()
        assertTrue(ilkler.toString(), ilkler.size >= 2)
    }

    @Test
    fun basliklar() {
        fun ajandaIle(vararg saatler: Pair<String, String?>) = AjandaVerisi(
            gunun = saatler.mapIndexed { i, (plan, bitti) -> isi("p$i", saat = plan, durum = if (bitti != null) IsDurumu.TAMAM else IsDurumu.ACIK) },
            tumu = emptyList(),
            olaylar = saatler.mapIndexedNotNull { i, (_, bitti) -> bitti?.let { IsOlayi(an("2026-03-12T$it"), IsOlayTuru.BITTI, "p$i", kesin = true) } },
        )
        // Plan tuttu: üç saatli iş, hepsi ±15 dk.
        assertEquals("Plan tuttu.", anlati(girdi(ajanda = ajandaIle("09:00" to "09:10", "13:00" to "12:50", "17:00" to "17:15"))).baslik)
        // Sakin bir sabah, kalabalık bir öğleden sonra.
        assertEquals(
            "Sakin bir sabah, kalabalık bir öğleden sonra.",
            anlati(girdi(ajanda = ajandaIle("09:00" to "14:00", "10:00" to "15:00", "11:00" to "16:00", "18:00" to null))).baslik,
        )
        // Yürüyerek geçen bir gün: adım haftalık ortalamanın 1,5 katı.
        val adim = listOf(AdimOrnegi(an("2026-03-12T08:00"), 1000, 1_000_000, 1), AdimOrnegi(an("2026-03-12T20:00"), 13_000, 1_000_000 + 12 * 3_600_000L, 1))
        assertEquals("Yürüyerek geçen bir gün.", anlati(girdi(adim = adim), AnlatiBaglami(null, null, 6000.0)).baslik)
        assertEquals("Perşembe böyle geçti.", anlati(girdi(adim = adim), AnlatiBaglami(null, null, 10_000.0)).baslik)
        // Erteleme günüydü: iki iş başka güne alındı, en çok bir iş bitti.
        val erteleme = AjandaVerisi(
            gunun = listOf(isi("k", saat = "10:00")),
            tumu = listOf(isi("x", gun = GUN.plusDays(1), saat = "11:00"), isi("y", gun = GUN.plusDays(1), saat = "12:00")),
            olaylar = listOf(
                IsOlayi(an("2026-03-12T09:00"), IsOlayTuru.ERTELENDI, "x", an("2026-03-12T11:00"), an("2026-03-13T11:00"), true),
                IsOlayi(an("2026-03-12T09:05"), IsOlayTuru.ERTELENDI, "y", an("2026-03-12T12:00"), an("2026-03-13T12:00"), true),
            ),
        )
        val e = anlati(girdi(ajanda = erteleme))
        assertEquals("Erteleme günüydü; olur böyle.", e.baslik)
        assertTrue(e.metin, e.metin.contains("İki iş ertesi güne kaydı; acelesi yok."))
        // Yarına bir şey kalmadı: üç işin hepsi bitti (saatsiz).
        val hepsi = AjandaVerisi(
            gunun = (0..2).map { isi("h$it", durum = IsDurumu.TAMAM) },
            tumu = emptyList(),
            olaylar = (0..2).map { IsOlayi(an("2026-03-12T1${it}:00"), IsOlayTuru.BITTI, "h$it", kesin = true) },
        )
        val h = anlati(girdi(ajanda = hepsi))
        assertEquals("Yarına bir şey kalmadı.", h.baslik)
        assertTrue(h.metin, h.metin.contains("Üç işin hepsi kapandı."))
    }

    @Test
    fun yalnizAdimVarsaAdimSoylenir() {
        val adim = listOf(AdimOrnegi(an("2026-03-12T08:00"), 1000, 1_000_000, 1), AdimOrnegi(an("2026-03-12T20:00"), 7_480, 1_000_000 + 12 * 3_600_000L, 1))
        assertEquals("Gün boyu 6.480 adım attın.", anlati(girdi(adim = adim)).metin)
    }

    @Test
    fun ekransizOgleVeGecAcilanGun() {
        val e = oturum("2026-03-12T09:30", "2026-03-12T09:40", "ornek.sohbet") +
            oturum("2026-03-12T10:00", "2026-03-12T10:10", "ornek.sohbet") +
            oturum("2026-03-12T17:00", "2026-03-12T17:30", "ornek.akis") +
            oturum("2026-03-12T21:00", "2026-03-12T21:20", "ornek.akis")
        assertEquals("Ekransız bir öğle.", anlati(girdi(ekran = e)).baslik)
        val ajandaBir = AjandaVerisi(listOf(isi("a", durum = IsDurumu.TAMAM)), emptyList(), listOf(IsOlayi(an("2026-03-12T18:00"), IsOlayTuru.BITTI, "a", kesin = true)))
        // İlk dokunuş 09:30, haftalık ortalama 08:00; biten iş ortalamanın üstünde.
        assertEquals("Gün geç açıldı, güçlü kapandı.", anlati(girdi(ekran = e, ajanda = ajandaBir), AnlatiBaglami(8 * 60.0, 1.0, null)).baslik)
    }

    @Test
    fun geceYarisiYazilir() {
        val e = oturum("2026-03-12T08:00", "2026-03-12T08:30", "ornek.sohbet") +
            oturum("2026-03-12T23:40", "2026-03-13T00:00", "ornek.akis") +
            oturum("2026-03-13T08:00", "2026-03-13T08:10", "ornek.sohbet")
        val m = anlati(girdi(ekran = e)).metin
        assertFalse(m, m.contains("00:00"))
        assertTrue(m, m.contains("Işıklar gece yarısı söndü.") || m.contains("Telefonu en son gece yarısı bıraktın."))
    }

    @Test
    fun yuvaTurkcesiDenetlenir() {
        // Örnek verinin her günü, her senaryo: ses, yasak sözler, ekler, yazıyla sayılar.
        val yasak = Regex(
            "elimde|göremedim|bulamadım|anlatacağım|Tahminime|emin değilim|baktım|ediyorum|\\bfazla|boşa|verimsiz|bağımlı|çünkü|bu yüzden|sayesinde|null|00:00",
        )
        val tekRakam = Regex("(?<![\\d.,:])[1-9] (iş|kez|gün)")
        val saatEki = Regex("(\\d\\d):(\\d\\d)'(\\p{L}+)")
        var sayac = 0
        for (sn in OrnekSenaryo.entries) {
            val motor = OrnekGozlem.motor(sn)
            val tarihler = motor.gecmis().map { it.tarih }.ifEmpty { listOf(motor.bugun()) }
            for (t in tarihler) {
                val a = motor.gun(t).anlati
                for (m in listOf(a.baslik) + a.paragraflar) {
                    sayac++
                    assertFalse("$sn $t: $m", yasak.containsMatchIn(m))
                    assertFalse("$sn $t: $m", Regex("(?<!daha )(?<!en )(?<!\\p{L})çok(?!\\p{L})").containsMatchIn(m))
                    assertFalse("$sn $t: $m", tekRakam.containsMatchIn(m))
                    for (e in saatEki.findAll(m)) {
                        val lt = LocalTime.of(e.groupValues[1].toInt(), e.groupValues[2].toInt())
                        val olasi = setOf(TurkceMetin.saatte(lt), TurkceMetin.saatten(lt), TurkceMetin.saate(lt))
                        assertTrue("$sn $t: ${e.value} in $m", e.value in olasi)
                    }
                }
                assertTrue("$sn $t: ${a.metin}", cumleler(a.metin).size <= 5)
            }
        }
        assertTrue(sayac > 100)
    }
}
