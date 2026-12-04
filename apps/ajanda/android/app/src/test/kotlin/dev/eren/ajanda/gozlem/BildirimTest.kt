package dev.eren.ajanda.gozlem

import android.app.Notification
import android.app.NotificationManager
import dev.eren.ajanda.ezber.EzberGozlem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Bildirim sayıları kaynağı (EZBER.md §3.2): süzgeç, güncelleme ayıklama, konuşma kimliği, varsayılan kapalılık, kapsam,
 * günlük sayılar, ömürler, silme ve Kulis'in hesabına dokunmama. Uydurma paketler ve adlar.
 */
class BildirimTest {
    private val saat = SabitSaat(zaman("2026-01-05T10:00"))
    private val okuyucu = SahteBildirim()
    private val sarj = SahteSarj()
    private val depo = BellekGozlemDeposu()
    private val motor = GozlemMotoru(depo, GozlemKaynaklari(sarj = sarj, bildirim = okuyucu), saat)

    class SahteBildirim(var izinDurumu: IzinDurumu = IzinDurumu.VAR, var bagli: Long? = null) : BildirimOkuyucu {
        var yenidenBaglama = 0
        override fun izin() = izinDurumu
        override fun bagliBeri() = bagli
        override fun yenidenBagla() {
            yenidenBaglama++
        }
    }

    private val ms get() = saat.simdi.toInstant().toEpochMilli()
    private fun durum() = motor.kaynaklar().single { it.kaynak == Kaynak.BILDIRIM }

    private val NUMARALI = "+900000000001@ornek.mesaj"
    private fun mesaj(anMs: Long = ms, kisayol: String? = NUMARALI, ad: String? = "Örnek Grup") =
        BildirimAni(anMs, "ornek.mesaj", "msg", kisayol, ad)

    private fun bagla(beri: Long = ms) {
        okuyucu.bagli = beri
        motor.bildirimler(emptyList(), beri)
    }

    private fun ac() = motor.kaynagiAc(Kaynak.BILDIRIM, true)

    private fun depodakiMetin(): String = buildString {
        for (d in Defter.entries) depo.ilkAn(d)?.let { i -> depo.oku(d, i, Long.MAX_VALUE).forEach { append(it.govde).append('\n') } }
        for (t in listOf(BildirimDefteri.KONUSMALAR, BildirimDefteri.OZET, "bildirim-imlec", GozlemKayitlari.AYARLAR)) append(depo.tablo(t)).append('\n')
    }

    // ---- süzgeç ------------------------------------------------------------------------------------------------------

    @Test
    fun suzgecBayraklariSistemle() {
        assertEquals(Notification.FLAG_ONGOING_EVENT, BildirimSuzgeci.SUREN)
        assertEquals(Notification.FLAG_FOREGROUND_SERVICE, BildirimSuzgeci.ON_PLAN)
        assertEquals(Notification.FLAG_GROUP_SUMMARY, BildirimSuzgeci.GRUP_OZETI)
        assertEquals(NotificationManager.IMPORTANCE_MIN, BildirimSuzgeci.EN_DUSUK_ONEM)
        assertTrue(Notification.CATEGORY_MESSAGE in BildirimSuzgeci.KATEGORILER)
    }

    @Test
    fun suzgecSayilmayanlar() {
        val s = BildirimSuzgeci
        assertTrue(s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, 0, NotificationManager.IMPORTANCE_DEFAULT))
        assertTrue("sessiz bildirim sayılır", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, 0, NotificationManager.IMPORTANCE_LOW))
        assertTrue("önem bilinmiyorsa sayılır", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, 0, null))
        assertFalse("kendi bildirimi", s.sayilir("dev.eren.ajanda", "dev.eren.ajanda", true, 0, null))
        assertFalse("iş profili", s.sayilir("ornek.mesaj", "dev.eren.ajanda", false, 0, null))
        assertFalse("süren", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, Notification.FLAG_ONGOING_EVENT, null))
        assertFalse("ön plan", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, Notification.FLAG_FOREGROUND_SERVICE, null))
        assertFalse("grup özeti", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, Notification.FLAG_GROUP_SUMMARY, null))
        assertFalse("küçültülmüş", s.sayilir("ornek.mesaj", "dev.eren.ajanda", true, 0, NotificationManager.IMPORTANCE_MIN))
        assertEquals("msg", s.kategori("msg"))
        assertNull("serbest dize saklanmaz", s.kategori("uygulamanin-kendi-sozu"))
        assertNull(s.kategori(null))
    }

    @Test
    fun ayniAnahtarinAltmisSaniyeIcindekiGuncellemesiSayilmaz() {
        val t = BildirimTekillestirici(azami = 2)
        assertTrue(t.yeniMi("a", 0))
        assertFalse(t.yeniMi("a", 59_999))
        // Pencere son sayılandan ölçülür: sürekli güncellenen bildirim dakikada bir sayılır.
        assertTrue(t.yeniMi("a", 60_000))
        assertTrue(t.yeniMi("b", 60_001))
        assertTrue(t.yeniMi("c", 60_002))
        // Tavan aşıldı: en eski anahtar düştü, yeniden yeni sayılır.
        assertTrue(t.yeniMi("a", 60_003))
        assertFalse(t.yeniMi("c", 60_004))
    }

    @Test
    fun konusmaKimligiAnahtarliVeKisa() {
        val a = ByteArray(32) { it.toByte() }
        val b = ByteArray(32) { (it + 1).toByte() }
        val k = KonusmaKimligi.kimlik(a, "ornek.mesaj", NUMARALI)
        assertTrue(k, Regex("k_[0-9a-f]{16}").matches(k))
        assertEquals(k, KonusmaKimligi.kimlik(a, "ornek.mesaj", NUMARALI))
        assertTrue(k != KonusmaKimligi.kimlik(b, "ornek.mesaj", NUMARALI))
        assertTrue("aynı kişi iki uygulamada iki konuşmadır", k != KonusmaKimligi.kimlik(a, "ornek.sohbet", NUMARALI))
        assertEquals("Örnek Grup", KonusmaKimligi.ad("  Örnek\n  Grup "))
        assertNull(KonusmaKimligi.ad("  "))
        assertEquals(KonusmaKimligi.AD_EN_UZUN, KonusmaKimligi.ad("x".repeat(200))!!.length)
    }

    /**
     * Ad başkasının seçtiği metindir (grubun adını her üye değiştirebilir) ve Ezber'in cümlesinin içine girer: yön
     * denetimi (cümleyi görünürde ters çevirir), satır ayırıcı ve öteki denetim karakterleri saklanmaz.
     */
    @Test
    fun konusmaAdiYonVeDenetimKarakterleriniAtar() {
        assertEquals("Örnek evil", KonusmaKimligi.ad("Örnek ‮evil"))
        assertEquals("Örnek Grup", KonusmaKimligi.ad("Örnek Grup"))
        assertEquals("Örnek Grup", KonusmaKimligi.ad("Örnek Grup"))
        assertEquals("Örnek Grup", KonusmaKimligi.ad("⁦Örnek Grup⁩‏"))
        assertEquals("ÖrnekGrup", KonusmaKimligi.ad("Örnek\u0000\u0007Grup"))
        assertNull(KonusmaKimligi.ad("‮​"))
        // Birleştiriciler kalır (emoji dizileri, bazı yazılar).
        assertEquals("a‍b", KonusmaKimligi.ad("a‍b"))
        // Kırpma vekil çiftini bölmez.
        val uzun = KonusmaKimligi.ad("x".repeat(58) + "😀" + "y".repeat(10))!!
        assertFalse(Character.isHighSurrogate(uzun[uzun.length - 2]))
    }

    /** Bellekteki an, bir hata ya da günlük satırına düşerse ham kısayolu (numara taşıyabilir) ve adı göstermez. */
    @Test
    fun aninDizesiKisayoluVeAdiTasimaz() {
        val s = mesaj().toString()
        assertFalse(s, "900000000001" in s)
        assertFalse(s, "Örnek Grup" in s)
        assertTrue(s, "ornek.mesaj" in s)
    }

    // ---- varsayılan kapalı, izin ---------------------------------------------------------------------------------------

    /**
     * Kaynak kapalıyken (izin verilmiş, dinleyici bağlı, bildirim geliyor, saatlik iş koşuyor) diskteki gözlem deposu,
     * bildirim okuyucusu hiç olmayan yapınınkiyle bayt bayt aynıdır.
     */
    @Test
    fun kapaliykenDepoBaytBaytAyni() {
        val k1 = java.nio.file.Files.createTempDirectory("bildirim-yok").toFile()
        val k2 = java.nio.file.Files.createTempDirectory("bildirim-kapali").toFile()
        try {
            val s1 = SabitSaat(saat.simdi)
            val m1 = GozlemMotoru(DosyaGozlemDeposu(k1), GozlemKaynaklari(sarj = sarj), s1)
            val s2 = SabitSaat(saat.simdi)
            val b = SahteBildirim(bagli = s2.simdi.toInstant().toEpochMilli())
            val m2 = GozlemMotoru(DosyaGozlemDeposu(k2), GozlemKaynaklari(sarj = sarj, bildirim = b), s2)
            for (g in 0..3) {
                for ((m, s) in listOf(m1 to s1, m2 to s2)) {
                    s.simdi = zaman("2026-01-05T10:00").plusDays(g.toLong())
                    sarj.hal = SarjHali(g % 2 == 0, 40 + g)
                    m.topla()
                }
                val t = s2.simdi.toInstant().toEpochMilli()
                b.bagli = t - 3_600_000
                m2.bildirimler(emptyList(), b.bagli!!)
                m2.bildirimler(listOf(mesaj(t)), b.bagli!!)
                m2.kaynaklar()
                m2.bildirimGunleri()
                EzberGozlem.girdi(m2)
            }
            fun agac(k: java.io.File) = k.walkTopDown().filter { it.isFile }.associate { it.relativeTo(k).path to it.readBytes().toList() }
            val a1 = agac(k1)
            val a2 = agac(k2)
            assertEquals(a1.keys, a2.keys)
            for (p in a1.keys) assertEquals(p, a1[p], a2[p])
        } finally {
            k1.deleteRecursively()
            k2.deleteRecursively()
        }
    }

    /**
     * Bu kaynaktan önceki bir kurulumun ayarları: öteki kaynakların açıklığı aynen okunur (kayıt yoksa açık, "0"
     * kapalı), bildirim kaydı olmadığı için kapalıdır; açılınca açıldığı an sınır olur.
     */
    @Test
    fun eskiKurulumdanYukseltmedeKapaliOtekilerAyni() {
        depo.tabloYaz(GozlemKayitlari.AYARLAR, mapOf("medya" to "0", "ekran" to "1", "sarj.acildi" to "5"))
        val k = GozlemKayitlari(depo)
        assertFalse(k.acikMi(Kaynak.BILDIRIM))
        assertFalse(k.acikMi(Kaynak.MEDYA))
        assertTrue(k.acikMi(Kaynak.EKRAN))
        assertTrue(k.acikMi(Kaynak.ADIM))
        assertTrue(k.acikMi(Kaynak.SARJ))
        assertFalse(durum().acik)
        ac()
        assertTrue(durum().acik)
        assertEquals(ms, k.geriDoldurmaSiniri(Kaynak.BILDIRIM))
        assertEquals("öteki ayarlar yerinde", "0", depo.tablo(GozlemKayitlari.AYARLAR)["medya"])
    }

    @Test
    fun varsayilanKapaliVeHicbirSeyYazilmaz() {
        assertFalse(durum().acik)
        assertFalse(durum().calisiyor)
        val once = depo.surum
        bagla()
        motor.bildirimler(listOf(mesaj()), ms)
        motor.topla()
        assertNull(depo.ilkAn(Defter.BILDIRIM))
        assertTrue(depo.tablo("bildirim-imlec").isEmpty())
        assertTrue(depo.tablo(BildirimDefteri.KONUSMALAR).isEmpty())
        assertTrue(motor.bildirimGunleri().isEmpty())
        assertTrue("toplama yalnız öteki kaynakları yazdı", depo.surum >= once)
        // Öteki kaynakların varsayılanı değişmedi.
        assertTrue(motor.kaynaklar().single { it.kaynak == Kaynak.SARJ }.acik)
    }

    @Test
    fun izinsizHicbirSeyYazilmaz() {
        okuyucu.izinDurumu = IzinDurumu.YOK
        ac()
        bagla()
        motor.bildirimler(listOf(mesaj()), ms)
        assertNull(depo.ilkAn(Defter.BILDIRIM))
        assertTrue(depo.tablo("bildirim-imlec").isEmpty())
        assertEquals(IzinDurumu.YOK, durum().izin)
        assertNull(durum().bildirim)
    }

    @Test
    fun kapatilincaYazimDurur() {
        ac()
        bagla()
        motor.bildirimler(listOf(mesaj()), ms)
        motor.kaynagiAc(Kaynak.BILDIRIM, false)
        motor.bildirimler(listOf(mesaj(ms + 120_000)), ms)
        assertEquals(1, BildirimDefteri(depo).ham(0, Long.MAX_VALUE).size)
    }

    // ---- yazım ve küçültme ----------------------------------------------------------------------------------------------

    @Test
    fun kisayolSaklanmazYalnizKimlikVeAd() {
        ac()
        bagla()
        saat.simdi = saat.simdi.plusMinutes(1)
        motor.bildirimler(listOf(mesaj(), BildirimAni(ms, "ornek.haber", "promo")), okuyucu.bagli!!)
        val ham = BildirimDefteri(depo).ham(0, Long.MAX_VALUE)
        assertEquals(2, ham.size)
        val k = ham[0].konusma!!
        assertTrue(Regex("k_[0-9a-f]{16}").matches(k))
        assertEquals("msg", ham[0].kategori)
        assertNull(ham[1].konusma)
        assertEquals(mapOf(k to "Örnek Grup"), motor.bildirimKonusmaAdlari())
        val metin = depodakiMetin()
        assertFalse("ham kısayol (numara) diske düşmez:\n$metin", "900000000001" in metin)
        // Kaynak satırının sayımı.
        assertEquals(BildirimDurumu(true, ms, 2, 1), durum().bildirim)
    }

    @Test
    fun siniriOncesiDamgalananYazilmaz() {
        ac()
        saat.simdi = saat.simdi.plusMinutes(5)
        bagla()
        motor.bildirimler(listOf(mesaj(ms - 10 * 60_000)), ms)
        assertNull(depo.ilkAn(Defter.BILDIRIM))
    }

    // ---- kapsam ---------------------------------------------------------------------------------------------------------

    @Test
    fun kapsamYalnizBagliyken() {
        ac()
        val bas = ms
        bagla(bas)
        saat.simdi = zaman("2026-01-05T12:00")
        motor.topla()
        okuyucu.bagli = null
        saat.simdi = zaman("2026-01-05T14:00")
        motor.topla()
        assertEquals(1, okuyucu.yenidenBaglama)
        saat.simdi = zaman("2026-01-05T15:00")
        bagla()
        saat.simdi = zaman("2026-01-05T16:00")
        motor.topla()
        val kapsam = GozlemKayitlari(depo).imlec(Kaynak.BILDIRIM).kapsam
        assertEquals(listOf(Aralik(bas, an("2026-01-05T12:00")), Aralik(an("2026-01-05T15:00"), an("2026-01-05T16:00"))), kapsam)
        // Bağlı olunmayan saatler bilinmiyor: bugünün oranı 3 saat / 16 saat (sıfır değil, bir de değil).
        val bugun = motor.bildirimGunleri().single()
        assertEquals(3.0 / 16.0, bugun.kapsam, 1e-9)
        assertFalse(bugun.tamamlandi)
        // Kopuk dinleyici satırda: son görülme.
        okuyucu.bagli = null
        assertEquals(BildirimDurumu(false, an("2026-01-05T16:00"), 0, 0), durum().bildirim)
    }

    @Test
    fun bosYoklamaSeyreltilir() {
        ac()
        bagla()
        val surum = depo.surum
        saat.simdi = saat.simdi.plusSeconds(10)
        motor.bildirimler(emptyList(), okuyucu.bagli!!)
        assertEquals(surum, depo.surum)
    }

    // ---- günlük sayılar ve ömürler ---------------------------------------------------------------------------------------

    @Test
    fun gunlukSayilarHamSatirdanUzunYasarAdDoksanGundeDuser() {
        ac()
        bagla()
        val ilkGun = saat.simdi.toLocalDate()
        motor.bildirimler(listOf(mesaj(), mesaj(ms + 61_000), BildirimAni(ms + 62_000, "ornek.haber", null)), ms)
        val k = BildirimDefteri(depo).ham(0, Long.MAX_VALUE).first().konusma!!
        // Her gün dinleyici bağlı, saatlik toplama.
        for (g in 1..100) {
            saat.simdi = saat.simdi.plusDays(1)
            okuyucu.bagli = ms - 3_600_000
            motor.topla()
        }
        assertNull("ham satırların ömrü 30 gün", depo.ilkAn(Defter.BILDIRIM)?.takeIf { it < ms - 31 * GozlemToplayici.GUN_MS })
        assertTrue("ad son görülmeden 90 gün sonra düşer", motor.bildirimKonusmaAdlari().isEmpty())
        val gun = motor.bildirimGunleri(200).first { it.tarih == ilkGun }
        assertEquals(listOf(BildirimSayisi("ornek.haber", null, 1), BildirimSayisi("ornek.mesaj", k, 2)), gun.sayilar)
    }

    @Test
    fun konusmayiUnutTumVerisiniSiler() {
        ac()
        bagla()
        motor.bildirimler(listOf(mesaj(), mesaj(ms + 61_000), BildirimAni(ms + 62_000, "ornek.haber", null)), ms)
        val k = BildirimDefteri(depo).ham(0, Long.MAX_VALUE).first().konusma!!
        saat.simdi = saat.simdi.plusDays(2)
        okuyucu.bagli = ms
        motor.topla()
        // İki ham satır, bir günlük sayı satırı, bir ad.
        assertEquals(4, motor.bildirimKonusmasiniSil(k, yalnizSay = true))
        assertEquals(4, EzberGozlem.HamVeri { motor }.nesneVerisi(dev.eren.ajanda.ezber.MaddeTuru.KONUSMA, k, sil = true))
        assertTrue(motor.bildirimKonusmaAdlari().isEmpty())
        assertTrue(BildirimDefteri(depo).ham(0, Long.MAX_VALUE).none { it.konusma == k })
        assertTrue(motor.bildirimGunleri().flatMap { it.sayilar }.none { it.konusma == k })
        assertEquals("öteki uygulamanın sayısı kalır", 1, motor.bildirimGunleri().flatMap { it.sayilar }.sumOf { it.sayi })
    }

    /**
     * Saat yıllar ileri alınır, o sırada bildirim gelir ve saatlik iş koşar, sonra saat düzelir. Günlük sayıya çevirme
     * yanlış saatle "biten günleri" ileri taşımamalı: yoksa düzeldikten sonra gerçek günler "çevrildi" sayılır, sayıları
     * bir daha okunmaz (kapsamlı günde sıfır görünür) ve ham satırları 30 günde sayıya dönmeden gider. Konuşma adının
     * son görülmesi de yanlış saatle yazılmamalı: yoksa ad 90 gün yerine yıllarca kalır.
     */
    @Test
    fun saatSicrayincaGunlukSayilarVeAdOmruBozulmaz() {
        saat.simdi = zaman("2026-01-05T09:00")
        ac()
        for (g in 0..3) {
            saat.simdi = zaman("2026-01-05T09:30").plusDays(g.toLong())
            bagla(ms - 30 * 60_000)
            motor.bildirimler(listOf(mesaj()), okuyucu.bagli!!)
            saat.simdi = saat.simdi.plusMinutes(30)
            motor.topla()
        }
        val once = motor.bildirimGunleri(30).associate { it.tarih to it.sayilar }
        assertEquals(4, once.values.count { it.isNotEmpty() })
        // Sıçrama: bildirim ve iki saatlik iş yanlış saatle.
        saat.simdi = zaman("2026-01-08T11:30").plusYears(3)
        motor.bildirimler(listOf(mesaj()), okuyucu.bagli!!)
        motor.topla()
        saat.simdi = saat.simdi.plusDays(1)
        motor.topla()
        // Saat düzelir; yeni süreç.
        saat.simdi = zaman("2026-01-09T11:00")
        okuyucu.bagli = an("2026-01-09T10:30")
        val yeni = GozlemMotoru(depo, GozlemKaynaklari(sarj = sarj, bildirim = okuyucu), saat)
        yeni.topla()
        val sonra = yeni.bildirimGunleri(30).associate { it.tarih to it.sayilar }
        for ((t, l) in once) assertEquals("$t günü", l, sonra[t])
        val adlar = BildirimDefteri(depo).adlar().values
        assertTrue("ad yanlış saatle tazelendi: $adlar", adlar.all { it.sonMs <= ms })
    }

    /**
     * "Ezberi sil" (EZBER.md §2.5) ham kaynak verisine dokunmaz: Ezber sayfasının onay metni de "Kulis'in gözlemleri
     * silinmez" der. Bildirim satırları, günlük sayılar ve konuşma adları yerinde kalır.
     */
    @Test
    fun ezberiSilBildirimVerisineDokunmaz() {
        ac()
        bagla()
        motor.bildirimler(listOf(mesaj()), ms)
        val ezber = dev.eren.ajanda.ezber.EzberMotoru(
            BellekGozlemDeposu(), { EzberGozlem.girdi(motor) }, { emptyMap() }, saat, EzberGozlem.HamVeri { motor },
        )
        val once = depodakiMetin()
        ezber.ezberiSil()
        assertEquals(once, depodakiMetin())
        assertEquals(1, BildirimDefteri(depo).ham(0, Long.MAX_VALUE).size)
        assertEquals(1, motor.bildirimKonusmaAdlari().size)
    }

    @Test
    fun kaynagiSilmekHerSeyiSiler() {
        ac()
        bagla()
        motor.bildirimler(listOf(mesaj()), ms)
        saat.simdi = saat.simdi.plusDays(2)
        okuyucu.bagli = ms
        motor.topla()
        assertNotNull(depo.ilkAn(Defter.BILDIRIM_GUN))
        motor.kaynagiSil(Kaynak.BILDIRIM)
        assertNull(depo.ilkAn(Defter.BILDIRIM))
        assertNull(depo.ilkAn(Defter.BILDIRIM_GUN))
        for (t in listOf(BildirimDefteri.KONUSMALAR, BildirimDefteri.ANAHTAR, BildirimDefteri.OZET, "bildirim-imlec")) {
            assertTrue(t, depo.tablo(t).isEmpty())
        }
        assertNull(durum().ilkVeriMs)
    }

    // ---- Kulis'in ve Ezber'in hesabına dokunmama ----------------------------------------------------------------------------

    private fun sarjGunleri(m: GozlemMotoru, s: SabitSaat) {
        for (g in 0..3) {
            s.simdi = zaman("2026-01-05T10:00").plusDays(g.toLong())
            sarj.hal = SarjHali(g % 2 == 0, 40 + g)
            m.topla()
        }
    }

    @Test
    fun kapaliykenKulisVeEzberBugunkuyleAyni() {
        // Aynı geçmiş: biri bildirim okuyucusu olmayan yapı, öteki izinli ama kaynağı kapalı.
        val s1 = SabitSaat(saat.simdi)
        val m1 = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(sarj = sarj), s1)
        val s2 = SabitSaat(saat.simdi)
        val m2 = GozlemMotoru(BellekGozlemDeposu(), GozlemKaynaklari(sarj = sarj, bildirim = SahteBildirim(bagli = 0L)), s2)
        sarjGunleri(m1, s1)
        sarjGunleri(m2, s2)
        m2.bildirimler(listOf(mesaj(s2.simdi.toInstant().toEpochMilli())), 0L)
        assertEquals(m1.gecmis(), m2.gecmis())
        assertEquals(m1.hafta(), m2.hafta())
        assertEquals(EzberGozlem.girdi(m1), EzberGozlem.girdi(m2))
    }

    @Test
    fun aciklenKulisGunleriDegismezOnbellekDusmez() {
        sarjGunleri(motor, saat)
        val gecmis = motor.gecmis()
        val hesap = motor.gunHesabiSayisi.get()
        ac()
        // Kaynağı açmak çalışan kaynakları değiştirir: önbellek bir kez boşalır.
        motor.gecmis()
        val s1 = motor.gunHesabiSayisi.get()
        assertTrue(s1 >= hesap)
        // Bitmemiş gün her geçişte yeniden hesaplanır: bir geçişin bedeli.
        motor.gecmis()
        val s2 = motor.gunHesabiSayisi.get()
        bagla()
        repeat(5) { motor.bildirimler(listOf(mesaj(ms + it * 61_000L)), okuyucu.bagli!!) }
        assertEquals(gecmis, motor.gecmis())
        assertEquals("bildirim yazımı Kulis'in günlerini yeniden hesaplatmaz", s2 - s1, motor.gunHesabiSayisi.get() - s2)
        // Kulis'in geçmişi bildirim kaynağının ilk gününden başlamaz.
        assertEquals(gecmis.first().tarih, motor.gecmis().first().tarih)
    }

    @Test
    fun bildirimGunuKulisteOlmayanGunuEzbereEkler() {
        ac()
        bagla()
        saat.simdi = saat.simdi.plusMinutes(1)
        motor.bildirimler(listOf(mesaj()), okuyucu.bagli!!)
        val g = EzberGozlem.girdi(motor)
        val bugun = g.gunler.single { it.tarih == LocalDate.of(2026, 1, 5) }
        assertTrue((bugun.kapsam[Kaynak.BILDIRIM] ?: 0.0) > 0.0)
        assertEquals(1, bugun.konusmalar.single().sayi)
        assertEquals("Örnek Grup", bugun.konusmalar.single().ad)
    }
}
