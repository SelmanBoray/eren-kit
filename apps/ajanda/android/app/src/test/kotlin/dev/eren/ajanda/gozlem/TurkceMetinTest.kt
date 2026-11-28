package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Sayıya ve saate gelen ekler okunuşun son sözcüğüne uyar; biçimler Türkçe. */
class TurkceMetinTest {
    private fun t(s: String) = LocalTime.parse(s)

    @Test
    fun saatinBulunmaEki() {
        assertEquals("08:30'da", TurkceMetin.saatte(t("08:30")))
        assertEquals("07:00'de", TurkceMetin.saatte(t("07:00")))
        assertEquals("09:40'ta", TurkceMetin.saatte(t("09:40")))
        assertEquals("13:03'te", TurkceMetin.saatte(t("13:03")))
        assertEquals("00:00'da", TurkceMetin.saatte(t("00:00")))
        assertEquals("10:00'da", TurkceMetin.saatte(t("10:00")))
        assertEquals("12:00'de", TurkceMetin.saatte(t("12:00")))
        assertEquals("14:50'de", TurkceMetin.saatte(t("14:50")))
        assertEquals("19:00'da", TurkceMetin.saatte(t("19:00")))
        assertEquals("21:04'te", TurkceMetin.saatte(t("21:04")))
        assertEquals("23:06'da", TurkceMetin.saatte(t("23:06")))
    }

    @Test
    fun saatinAyrilmaVeYonelmeEki() {
        assertEquals("09:40'tan", TurkceMetin.saatten(t("09:40")))
        assertEquals("07:00'den", TurkceMetin.saatten(t("07:00")))
        assertEquals("08:30'dan", TurkceMetin.saatten(t("08:30")))
        assertEquals("07:00'ye", TurkceMetin.saate(t("07:00")))
        assertEquals("08:30'a", TurkceMetin.saate(t("08:30")))
        assertEquals("06:00'ya", TurkceMetin.saate(t("06:00")))
        assertEquals("11:20'ye", TurkceMetin.saate(t("11:20")))
    }

    @Test
    fun sayininEkleri() {
        assertEquals("2'yi", TurkceMetin.sayiyi(2))
        assertEquals("6'yı", TurkceMetin.sayiyi(6))
        assertEquals("3'ü", TurkceMetin.sayiyi(3))
        assertEquals("10'u", TurkceMetin.sayiyi(10))
        assertEquals("85'i", TurkceMetin.sayiyi(85))
        assertEquals("100'ü", TurkceMetin.sayiyi(100))
        assertEquals("3'te", TurkceMetin.sayida(3))
        assertEquals("40'ta", TurkceMetin.sayida(40))
        assertEquals("8.400'den", TurkceMetin.sayidan(8400))
        assertEquals("1.000.000'dan", TurkceMetin.sayidan(1_000_000))
        assertEquals("60'tan", TurkceMetin.sayidan(60))
    }

    @Test
    fun sayiOndalikVeSure() {
        assertEquals("8.432", TurkceMetin.sayi(8432))
        assertEquals("1.234.567", TurkceMetin.sayi(1_234_567))
        assertEquals("-1.200", TurkceMetin.sayi(-1200))
        assertEquals("999", TurkceMetin.sayi(999))
        assertEquals("2,5", TurkceMetin.ondalik(2.46))
        assertEquals("3", TurkceMetin.ondalik(3.0))
        assertEquals("0", TurkceMetin.ondalik(0.04))
        assertEquals("1 dakikadan az", TurkceMetin.sure(0))
        assertEquals("45 dakika", TurkceMetin.sure(45))
        assertEquals("1 saat", TurkceMetin.sure(60))
        assertEquals("2 saat 15 dakika", TurkceMetin.sure(135))
        assertEquals("2 sa 15 dk", TurkceMetin.kisaSure(135))
    }

    @Test
    fun tarihBuyukHarfVeListe() {
        assertEquals("12 Mart", TurkceMetin.tarih(LocalDate.of(2026, 3, 12)))
        assertEquals("Perşembe", TurkceMetin.gunAdi(LocalDate.of(2026, 3, 12)))
        assertEquals("İlk", TurkceMetin.buyukBasla("ilk"))
        assertEquals("Işık", TurkceMetin.buyukBasla("ışık"))
        assertEquals("a, b ve c", TurkceMetin.liste(listOf("a", "b", "c")))
        assertEquals("a ve b", TurkceMetin.liste(listOf("a", "b")))
    }
}
