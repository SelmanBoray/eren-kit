package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.SahneRenkleri
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** Işığın saf kısmı: anlar, sözler, gölgenin yönü, kontrast bekçisi, nötr hâl, şeridin noktaları. */
class IsikTest {
    private val tr: ZoneId = ZoneId.of("Europe/Istanbul")
    private val gun = LocalDate.of(2026, 3, 12)
    private val gunes = Gunes.gun(gun, tr, Konum.TURKIYE_ORTASI)

    private fun an(t: LocalTime, tarih: LocalDate = gun) = ZonedDateTime.of(tarih, t, tr)
    private fun an(s: String, tarih: LocalDate = gun) = an(LocalTime.parse(s), tarih)

    @Test
    fun gununAnlariSirayla() {
        val dogus = gunes.dogus!!
        val batis = gunes.batis!!
        assertEquals(GununAni.GECE, gunIsigi(an("03:00")).ani)
        assertEquals(GununAni.SAFAK, gunIsigi(an(dogus.minusMinutes(12))).ani)
        assertEquals(GununAni.SABAH, gunIsigi(an(dogus.plusMinutes(10))).ani)
        assertEquals(GununAni.SABAH, gunIsigi(an("09:00")).ani)
        assertEquals(GununAni.OGLE, gunIsigi(an(gunes.tepe)).ani)
        assertEquals(GununAni.OGLEDEN_SONRA, gunIsigi(an("15:30")).ani)
        assertEquals(GununAni.ALTIN_SAAT, gunIsigi(an(batis.minusMinutes(25))).ani)
        assertEquals(GununAni.ALACAKARANLIK, gunIsigi(an(batis.plusMinutes(12))).ani)
        assertEquals(GununAni.GECE, gunIsigi(an("22:30")).ani)
    }

    @Test
    fun ayniSaatIkiMevsim() {
        // 18:30: Haziran'da gün sürüyor, Aralık'ta gece çoktan inmiş.
        val yaz = gunIsigi(an("18:30", LocalDate.of(2026, 6, 21)))
        val kis = gunIsigi(an("18:30", LocalDate.of(2026, 12, 21)))
        assertTrue(yaz.ani in setOf(GununAni.OGLEDEN_SONRA, GununAni.ALTIN_SAAT))
        assertEquals(GununAni.GECE, kis.ani)
        assertTrue(yaz.gunKesri == kis.gunKesri)
    }

    @Test
    fun saatEkleriOkunusaUyar() {
        val beklenen = mapOf(
            "07:02" to "de", "18:40" to "ta", "19:00" to "da", "05:45" to "te", "16:52" to "de", "17:10" to "da",
            "06:30" to "da", "12:00" to "de", "13:00" to "te", "14:00" to "te", "16:00" to "da", "20:00" to "de",
            "23:00" to "te", "00:00" to "da", "18:03" to "te", "18:06" to "da", "18:09" to "da", "18:07" to "de",
            "18:20" to "de", "18:50" to "de", "10:00" to "da", "09:00" to "da", "08:00" to "de", "04:00" to "te",
        )
        for ((s, ek) in beklenen) assertEquals(s, ek, IsikMetni.bulunmaEki(LocalTime.parse(s)))
        assertEquals("16:52'de", IsikMetni.saatte(LocalTime.of(16, 52)))
    }

    @Test
    fun sozler() {
        val batis = gunes.batis!!
        val altin = gunIsigi(an(batis.minusMinutes(25)))
        assertEquals("Güneş ${IsikMetni.saatte(batis)} batıyor.", altin.ayrinti)
        assertEquals("Gün ışığı: Altın saat. ${altin.ayrinti}", altin.okunus)
        // Gece yarısından önce sıradaki doğuş yarınki, sonra bugünkü.
        val yarin = Gunes.gun(gun.plusDays(1), tr, Konum.TURKIYE_ORTASI).dogus!!
        assertEquals("Güneş ${IsikMetni.saatte(yarin)} doğacak.", gunIsigi(an("22:30")).ayrinti)
        assertEquals("Güneş ${IsikMetni.saatte(gunes.dogus!!)} doğacak.", gunIsigi(an("03:00")).ayrinti)
        assertEquals("Güneş en tepede.", gunIsigi(an(gunes.tepe)).ayrinti)
    }

    @Test
    fun belirlenimli() {
        val a = gunIsigi(an("18:05"))
        val b = gunIsigi(an("18:05"))
        assertEquals(a.ani, b.ani)
        assertEquals(a.yukseklik, b.yukseklik, 0.0)
        assertEquals(a.seritRenkleri, b.seritRenkleri)
        assertEquals(Isik.SERIT_ORNEGI + 1, a.seritRenkleri.size)
    }

    @Test
    fun yonDogudanBatiya() {
        val saatler = listOf("08:00", "10:00", "12:00", "14:00", "16:00", "18:00").map { gunIsigi(an(it)).yon }
        assertTrue(saatler.toString(), saatler.zipWithNext().all { (a, b) -> b > a })
        assertTrue(saatler.first() < -0.5f && saatler.last() > 0.5f)
        assertTrue(abs(gunIsigi(an(gunes.tepe)).yon) < 0.02f)
    }

    @Test
    fun golgeGunesinKarsisinaDuser() {
        val takim = LevhaRengi.KOBALT.takim(false)
        val sabah = IsikPaleti.golge(gunIsigi(an("08:30")), takim, koyu = false)!!
        val ogle = IsikPaleti.golge(gunIsigi(an(gunes.tepe)), takim, koyu = false)!!
        val aksam = IsikPaleti.golge(gunIsigi(an(gunes.batis!!.minusMinutes(25))), takim, koyu = false)!!
        assertTrue("sabah sağa: ${sabah.dx}", sabah.dx.value > 0f)
        assertTrue("akşam sola: ${aksam.dx}", aksam.dx.value < 0f)
        assertTrue(abs(ogle.dx.value) < 0.5f)
        // Güneş alçaldıkça gölge uzar ve yumuşar; altın saatte koyulaşır.
        assertTrue(ogle.dy < sabah.dy && ogle.dy < aksam.dy)
        assertTrue(ogle.yaricap < aksam.yaricap)
        assertTrue(aksam.alfa > ogle.alfa)
        // Açık temada gece gölge yok: levhalar bugünkü gibi düz.
        assertNull(IsikPaleti.golge(gunIsigi(an("22:30")), takim, koyu = false))
        // Koyu temada gece levha zemine kendi renginde hafifçe yansır.
        val koyuGece = IsikPaleti.golge(gunIsigi(an("22:30")), LevhaRengi.KOBALT.takim(true), koyu = true)!!
        assertEquals(LevhaRengi.KOBALT.takim(true).zemin, koyuGece.renk)
    }

    /**
     * Kontrast: dört mevsimin günlerinde on dakikada bir, iki temada; zeminin en boyalı yerinde (tepede yıkama
     * ve parıltının ikisi tam) ikincil yazı ≥ 4.5:1, ana yazı ≥ 7:1 (SAHNE.md §10.1 eşikleri).
     */
    @Test
    fun yazilarHerAndaOkunur() {
        val gunler = listOf(LocalDate.of(2026, 3, 12), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 9, 23), LocalDate.of(2026, 12, 21))
        var enDusukSoluk = Double.MAX_VALUE
        for (koyu in listOf(false, true)) {
            val r = if (koyu) SahneRenkleri.Koyu else SahneRenkleri.Acik
            for (g in gunler) for (dk in 0 until 24 * 60 step 10) {
                val isik = gunIsigi(an(LocalTime.of(dk / 60, dk % 60), g))
                val z = IsikPaleti.parilti(isik, r).compositeOver(IsikPaleti.yikama(isik, r).compositeOver(r.zemin))
                val soluk = IsikPaleti.kontrast(r.soluk, z)
                val murekkep = IsikPaleti.kontrast(r.murekkep, z)
                enDusukSoluk = minOf(enDusukSoluk, soluk)
                assertTrue("$g ${isik.an?.toLocalTime()} koyu=$koyu soluk $soluk", soluk >= 4.5)
                assertTrue("$g ${isik.an?.toLocalTime()} koyu=$koyu mürekkep $murekkep", murekkep >= 7.0)
            }
        }
        assertTrue(enDusukSoluk < 100)
    }

    /** Işık gerçekten görünür: altın saatte açık temada zemin belirgin biçimde ısınır (bekçi her şeyi silmez). */
    @Test
    fun altinSaatGorunur() {
        val isik = gunIsigi(an(gunes.batis!!.minusMinutes(25)))
        val r = SahneRenkleri.Acik
        val z = IsikPaleti.parilti(isik, r).compositeOver(IsikPaleti.yikama(isik, r).compositeOver(r.zemin))
        // Mavi kanal kırmızıdan belirgin düşük: sıcak bir zemin.
        assertTrue("zemin $z", z.red - z.blue > 0.08f)
    }

    @Test
    fun notrHicbirSeyCizmez() {
        val n = Isik.Notr
        assertTrue(n.notr)
        assertEquals("", n.okunus)
        for (r in listOf(SahneRenkleri.Acik, SahneRenkleri.Koyu)) {
            assertEquals(Color.Transparent, IsikPaleti.yikama(n, r))
            assertEquals(Color.Transparent, IsikPaleti.parilti(n, r))
            assertEquals(Color.Transparent, IsikPaleti.yildiz(n, r))
        }
        assertNull(IsikPaleti.golge(n, LevhaRengi.KUM.takim(false), koyu = false))
        assertNull(IsikPaleti.golge(n, LevhaRengi.KUM.takim(true), koyu = true))
    }

    @Test
    fun seritNoktalariSaatliIslerdenKurulur() {
        fun k(id: String, zaman: String?, hal: LevhaHali = LevhaHali.ACIK, renk: LevhaRengi = LevhaRengi.KOBALT) =
            BugunKaydi(anahtar = id, kayitId = id, baslik = id, zaman = zaman, renk = renk, cizim = null, hal = hal)
        val n = seritNoktalari(
            listOf(
                k("a", "14:45"),
                k("b", "13:00–21:00 @ İş yeri", renk = LevhaRengi.CAM),
                k("c", "Akşam"),
                k("d", null),
                k("e", "9:05", hal = LevhaHali.BITTI),
                k("f", "10:00", hal = LevhaHali.TASLAK),
                k("g", "25:00"),
            ),
        )
        assertEquals(
            listOf(
                SeritNoktasi(LocalTime.of(14, 45), LevhaRengi.KOBALT),
                SeritNoktasi(LocalTime.of(13, 0), LevhaRengi.CAM),
                SeritNoktasi(LocalTime.of(9, 5), LevhaRengi.KOBALT, bitti = true),
            ),
            n,
        )
    }
}
