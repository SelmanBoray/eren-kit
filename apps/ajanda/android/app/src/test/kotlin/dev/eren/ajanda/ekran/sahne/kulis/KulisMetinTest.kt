package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Kulis'in arayüz metinleri ve §10.7 yardımcıları (motorda olmayanlar), hedefin anahtarı, grup eşlemesi. */
class KulisMetinTest {
    private val sali = LocalDate.of(2026, 11, 24)

    @Test
    fun ustGunAdiBugunDunVeKisaTarih() {
        assertEquals("Bugün", KulisMetin.ustGunAdi(sali, sali))
        assertEquals("Dün", KulisMetin.ustGunAdi(sali.minusDays(1), sali))
        assertEquals("Pzt, 23 Kasım", KulisMetin.ustGunAdi(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 25)))
        assertEquals("Paz, 22 Kasım", KulisMetin.ustGunAdi(LocalDate.of(2026, 11, 22), sali))
    }

    @Test
    fun tarihSatiriVeSayfaDurumu() {
        assertEquals("Salı, 24 Kasım", KulisMetin.tarihSatiri(sali))
        assertEquals("Çarşamba, 1 Ocak", KulisMetin.tarihSatiri(LocalDate.of(2025, 1, 1)))
        assertEquals("Bugün, 14 günden 14.", KulisMetin.sayfaDurumu("Bugün", 14, 14))
    }

    @Test
    fun sayiYaziylaDokuzaKadarSozcukSonraRakam() {
        assertEquals("iki", KulisMetin.sayiYaziyla(2))
        assertEquals("dokuz", KulisMetin.sayiYaziyla(9))
        assertEquals("10", KulisMetin.sayiYaziyla(10))
        assertEquals("6.480", KulisMetin.sayiYaziyla(6480))
    }

    @Test
    fun iyelikOkunusaGore() {
        assertEquals("biri", KulisMetin.iyelikli(1))
        assertEquals("dördü", KulisMetin.iyelikli(4))
        assertEquals("beşi", KulisMetin.iyelikli(5))
        assertEquals("altısı", KulisMetin.iyelikli(6))
        assertEquals("dokuzu", KulisMetin.iyelikli(9))
        assertEquals("10'u", KulisMetin.iyelikli(10))
        assertEquals("12'si", KulisMetin.iyelikli(12))
        assertEquals("40'ı", KulisMetin.iyelikli(40))
        assertEquals("20'si", KulisMetin.iyelikli(20))
        assertEquals("100'ü", KulisMetin.iyelikli(100))
    }

    @Test
    fun insanSuresiBelgedekiKesimler() {
        assertEquals("45 dakika", KulisMetin.insanSuresi(45))
        assertEquals("bir saat kadar", KulisMetin.insanSuresi(60))
        assertEquals("bir saat kadar", KulisMetin.insanSuresi(74))
        assertEquals("bir buçuk saate yakın", KulisMetin.insanSuresi(75))
        assertEquals("bir buçuk saate yakın", KulisMetin.insanSuresi(104))
        assertEquals("iki saat", KulisMetin.insanSuresi(125))
        assertEquals("iki buçuk saat", KulisMetin.insanSuresi(150))
        assertEquals("üç saate yakın", KulisMetin.insanSuresi(170))
        assertEquals("12 saat", KulisMetin.insanSuresi(12 * 60 + 5))
        assertEquals("1 dakika", KulisMetin.insanSuresi(0))
    }

    @Test
    fun durumMetinleri() {
        assertEquals("Dört gün daha izlerse ilk notlarını yazacak.", KulisMetin.ogreniyor(4))
        assertEquals("12 gün daha izlerse ilk notlarını yazacak.", KulisMetin.ogreniyor(12))
        assertEquals("Kulise bugün pek bir şey düşmedi.", KulisMetin.azVeriBasligi(true))
        assertEquals("Kulise o gün pek bir şey düşmedi.", KulisMetin.azVeriBasligi(false))
        assertEquals("Hepsini göster (8)", KulisMetin.hepsiniGoster(8))
    }

    @Test
    fun kenarNotlari() {
        assertEquals("rekor! 14.210 adım", KulisMetin.rekorNotu(RekorTuru.EN_COK_ADIM, 14_210))
        assertEquals("rekor! yedi iş", KulisMetin.rekorNotu(RekorTuru.EN_COK_BITEN, 7))
        assertEquals("rekor! telefon ilk 10:30'da", KulisMetin.rekorNotu(RekorTuru.EN_GEC_ILK_EL_ALMA, 630))
        assertEquals("13:10–16:40 arası telefon hiç açılmadı", KulisMetin.ekransizNotu(LocalTime.of(13, 10), LocalTime.of(16, 40)))
        assertEquals("11.420 adım, haftanın en çoğu", KulisMetin.yuruyusNotu(11_420))
    }

    @Test
    fun hedefAnahtariGidipGelir() {
        assertEquals("kulis", Hedef.Kulis().anahtar)
        assertEquals("kulis@2026-11-24", Hedef.Kulis(sali).anahtar)
        assertEquals(Hedef.Kulis(), Hedef.coz("kulis"))
        assertEquals(Hedef.Kulis(sali), Hedef.coz("kulis@2026-11-24"))
        assertNull(Hedef.coz("kulis@bozuk"))
    }

    /** Başlık günün sürdüğünü söylüyorsa alttaki not onu yinelemez (yalnız defter cümlesi). */
    @Test
    fun gunSuruyorNotuBasligiYinelemez() {
        assertEquals("Defter akşama kadar yazılmaya devam ediyor.", KulisMetin.gunSuruyorNotu("Perşembe henüz sürüyor."))
        assertEquals("Defter akşama kadar yazılmaya devam ediyor.", KulisMetin.gunSuruyorNotu("Plan şimdilik tutuyor."))
        assertEquals(KulisMetin.GUN_SURUYOR, KulisMetin.gunSuruyorNotu("Ekransız bir öğle."))
        assertEquals(KulisMetin.GUN_SURUYOR, KulisMetin.gunSuruyorNotu("Kulise bugün pek bir şey düşmedi."))
    }

    @Test
    fun grupEslemesiUcGrupVeDiger() {
        assertEquals(KulisGrubu.SOSYAL, KulisGrubu.turden(UygulamaTuru.MESAJ))
        assertEquals(KulisGrubu.IZLE, KulisGrubu.turden(UygulamaTuru.OYUN))
        assertEquals(KulisGrubu.OKU, KulisGrubu.turden(UygulamaTuru.HARITA))
        assertEquals(KulisGrubu.OKU, KulisGrubu.turden(UygulamaTuru.TARAYICI))
        assertEquals(KulisGrubu.DIGER, KulisGrubu.turden(null))
    }
}
