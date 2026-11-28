package dev.eren.ajanda.ekran.sahne.isik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * Güneş hesabı, yayımlanmış gün doğumu/batımı çizelgeleriyle (İstanbul, UTC+3) karşılaştırılır. Kabul payı altı
 * dakika: çizelgeler kendi aralarında da bir iki dakika ayrışır; ışığın hissi için bu fazlasıyla yeter.
 */
class GunesTest {
    private val istanbul = Konum(41.0082, 28.9784)
    private val tr: ZoneId = ZoneId.of("Europe/Istanbul")

    private fun yakin(beklenen: String, bulunan: LocalTime?, payDk: Int = 6) {
        val b = LocalTime.parse(beklenen)
        requireNotNull(bulunan) { "beklenen $beklenen, bulunan yok" }
        val fark = abs(bulunan.toSecondOfDay() - b.toSecondOfDay()) / 60.0
        assertTrue("beklenen $beklenen, bulunan $bulunan ($fark dk)", fark <= payDk)
    }

    @Test
    fun istanbulYazDonumu() {
        val g = Gunes.gun(LocalDate.of(2026, 6, 21), tr, istanbul)
        yakin("05:32", g.dogus)
        yakin("20:39", g.batis)
        yakin("13:06", g.tepe, payDk = 3)
        // Tepe yüksekliği: 90 − enlem + eğiklik = 72.4°.
        assertEquals(72.4, g.tepeYuksekligi, 0.5)
    }

    @Test
    fun istanbulKisDonumu() {
        val g = Gunes.gun(LocalDate.of(2026, 12, 21), tr, istanbul)
        yakin("08:23", g.dogus)
        yakin("17:40", g.batis)
        assertEquals(25.6, g.tepeYuksekligi, 0.5)
    }

    @Test
    fun ekinokstaGunIkiyeBolunur() {
        val g = Gunes.gun(LocalDate.of(2026, 3, 20), tr, istanbul)
        val gunduz = g.batis!!.toSecondOfDay() - g.dogus!!.toSecondOfDay()
        // Kırılma yüzünden ekinoks günü 12 saatten birkaç dakika uzundur.
        assertTrue("gündüz ${gunduz / 60} dk", gunduz / 60 in 720..735)
        // Tepe, doğuş ile batışın tam ortası (bir iki dakika içinde).
        val orta = (g.dogus.toSecondOfDay() + g.batis.toSecondOfDay()) / 2
        assertTrue(abs(orta - g.tepe.toSecondOfDay()) <= 120)
    }

    @Test
    fun yukseklikTepedeEnBuyukGeceEksi() {
        val g = Gunes.gun(LocalDate.of(2026, 3, 12), tr, Konum.TURKIYE_ORTASI)
        val tepe = ZonedDateTime.of(g.tarih, g.tepe, tr).toInstant()
        val h = Gunes.yukseklik(tepe, Konum.TURKIYE_ORTASI)
        assertEquals(g.tepeYuksekligi, h, 1e-6)
        assertTrue(Gunes.yukseklik(tepe.plusSeconds(3600), Konum.TURKIYE_ORTASI) < h)
        assertTrue(Gunes.yukseklik(tepe.minusSeconds(3600), Konum.TURKIYE_ORTASI) < h)
        val geceYarisi = ZonedDateTime.of(2026, 3, 12, 0, 30, 0, 0, tr).toInstant()
        assertTrue(Gunes.yukseklik(geceYarisi, Konum.TURKIYE_ORTASI) < -30)
    }

    @Test
    fun kutupGunlerindeDogusBatisYok() {
        val tromso = Konum(69.65, 18.96)
        val kis = Gunes.gun(LocalDate.of(2026, 12, 21), ZoneId.of("Europe/Oslo"), tromso)
        assertNull(kis.dogus)
        assertNull(kis.batis)
        assertTrue(kis.tepeYuksekligi < 0)
        val yaz = Gunes.gun(LocalDate.of(2026, 6, 21), ZoneId.of("Europe/Oslo"), tromso)
        assertNull(yaz.dogus)
        assertNull(yaz.batis)
        assertTrue(yaz.tepeYuksekligi > 40)
    }

    @Test
    fun gunKesri() {
        assertEquals(0f, Gunes.gunKesri(ZonedDateTime.of(2026, 3, 12, 0, 0, 0, 0, tr)), 1e-6f)
        assertEquals(0.5f, Gunes.gunKesri(ZonedDateTime.of(2026, 3, 12, 12, 0, 0, 0, tr)), 1e-6f)
        assertEquals(0.75f, Gunes.gunKesri(ZonedDateTime.of(2026, 3, 12, 18, 0, 0, 0, tr)), 1e-6f)
    }
}
