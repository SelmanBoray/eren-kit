package dev.eren.ajanda.ezber.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/**
 * Bildirilen olayın olağan saati (EZBER.md §4.3 "bildirim", kullanıcı kararı 2026-12-04): her aralığın iki kenarının iki
 * yanı, parçasız 1-11 saatlerinin tam tablosu ve aralığı olmayan olaylar. Tanıyıcının içinden aynı sınırlar
 * `BildirimKarariTest.olaganSaatSinirlari`'nda.
 */
class OlaganSaatTest {
    private fun t(h: Int, d: Int = 0) = LocalTime.of(h, d)

    /** Olay için 1..11'in her parçasız saatinin okuması (yoksa null). */
    private fun tablo(olay: Etkinlik): List<Int?> = (1..11).map { OlaganSaat.oku(olay, t(it))?.hour }

    @Test
    fun aralikTablosu() {
        for (e in listOf(Etkinlik.IS, Etkinlik.MESAI)) assertEquals(e.name, 7..16, OlaganSaat.aralik(e))
        assertEquals(8..17, OlaganSaat.aralik(Etkinlik.SINAV))
        for (e in listOf(Etkinlik.DERS, Etkinlik.DOKTOR, Etkinlik.DISCI, Etkinlik.RANDEVU)) assertEquals(e.name, 9..17, OlaganSaat.aralik(e))
        for (e in listOf(Etkinlik.TOPLANTI, Etkinlik.GORUSME, Etkinlik.SUNUM, Etkinlik.PROVA, Etkinlik.KURS, Etkinlik.ANTRENMAN, Etkinlik.ETUT)) {
            assertEquals(e.name, 13..17, OlaganSaat.aralik(e))
        }
        assertNull(OlaganSaat.aralik(Etkinlik.VARDIYA))
        assertNull(OlaganSaat.aralik(Etkinlik.NOBET))
        // Bildirilen olay sözlüğünde olmayan (ortak plan) etkinlikler de aralıksız.
        assertNull(OlaganSaat.aralik(Etkinlik.KAHVE))
    }

    /** İş, mesai 07-16: 1-4 öğleden sonra, 5 ve 6 kuşkulu (17-18 de 05-06 da dışarıda), 7-11 sabah. */
    @Test
    fun isMesai() {
        val beklenen = listOf(13, 14, 15, 16, null, null, 7, 8, 9, 10, 11)
        assertEquals(beklenen, tablo(Etkinlik.IS))
        assertEquals(beklenen, tablo(Etkinlik.MESAI))
    }

    /** Sınav 08-17: 1-5 öğleden sonra, 6 ve 7 kuşkulu, 8-11 sabah. */
    @Test
    fun sinav() = assertEquals(listOf(13, 14, 15, 16, 17, null, null, 8, 9, 10, 11), tablo(Etkinlik.SINAV))

    /** Ders, doktor, dişçi, randevu 09-17: 1-5 öğleden sonra, 6-8 kuşkulu, 9-11 sabah. */
    @Test
    fun dersDoktorDisciRandevu() {
        val beklenen = listOf(13, 14, 15, 16, 17, null, null, null, 9, 10, 11)
        for (e in listOf(Etkinlik.DERS, Etkinlik.DOKTOR, Etkinlik.DISCI, Etkinlik.RANDEVU)) assertEquals(e.name, beklenen, tablo(e))
    }

    /** Toplantı benzeri 13-17: yalnız 1-5 (öğleden sonra); 6-11 sabah da akşam da olur, fiş. */
    @Test
    fun toplantiBenzeri() {
        val beklenen = listOf(13, 14, 15, 16, 17, null, null, null, null, null, null)
        for (e in listOf(Etkinlik.TOPLANTI, Etkinlik.GORUSME, Etkinlik.SUNUM, Etkinlik.PROVA, Etkinlik.KURS, Etkinlik.ANTRENMAN, Etkinlik.ETUT)) {
            assertEquals(e.name, beklenen, tablo(e))
        }
    }

    /** Vardiya, nöbet: gece de olağan; hiçbir parçasız saat okunmaz. */
    @Test
    fun vardiyaNobetHicOkunmaz() {
        assertEquals(List(11) { null }, tablo(Etkinlik.VARDIYA))
        assertEquals(List(11) { null }, tablo(Etkinlik.NOBET))
    }

    /**
     * Dakika korunur ve aralıkla birlikte okunur: aralık başlangıç saatleridir, son saatin ötesi (16:45, iş 07-16)
     * dışarıdadır (önceki sürüm saatin yalnız kendisine bakıp 16:45'i alıyordu). Parçasız sayılmayan saatler (0, 12 ve
     * sonrası) okunmaz.
     */
    @Test
    fun dakikaVeSinirDisi() {
        assertEquals(t(8, 30), OlaganSaat.oku(Etkinlik.IS, t(8, 30)))
        assertEquals(t(15, 45), OlaganSaat.oku(Etkinlik.IS, t(3, 45)))
        assertEquals(t(16), OlaganSaat.oku(Etkinlik.IS, t(4)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(4, 45)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(4, 1)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(6, 59)))
        assertEquals(t(7), OlaganSaat.oku(Etkinlik.IS, t(7)))
        assertEquals(t(16, 30), OlaganSaat.oku(Etkinlik.TOPLANTI, t(4, 30)))
        assertNull(OlaganSaat.oku(Etkinlik.TOPLANTI, t(5, 30)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(0)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(12)))
        assertNull(OlaganSaat.oku(Etkinlik.IS, t(14)))
    }
}
