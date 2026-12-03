package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BellekGozlemDeposu
import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.UygulamaTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Motorun yaşam döngüsü, kullanıcının eli ve saklama; sahte depoyla 60 günlük senaryo (EZBER.md §9 Z1).
 */
class EzberMotoruTest {
    @get:Rule
    val klasor = TemporaryFolder()

    /**
     * 60 günlük senaryo (5 Ocak – 5 Mart 2026), bütün kaynaklar her gün tam gözlenmiş:
     * - ilk dokunuş hafta içi 07:30–07:40, hafta sonu 08:15; uyku (Health Connect'ten, tahmin değil: tahmini uyanma
 *   varken ilk dokunuş maddesi çıkmaz) hafta içi 23:30–07:00, hafta sonu 00:30–09:30;
     * - ilk dört Perşembe 19:00'da "Spor" biter, sonra bitmez;
     * - "Kanal A" ilk 40 gün Pazartesi, Çarşamba ve Cuma 30 dakika çalar;
     * - ekran süresi ilk 46 gün 240 dk civarı, sonra 120 dk civarı.
     */
    private fun senaryo(): List<EzberGunu> = ezberGunleri(60) { t, i ->
        val sonu = t.dayOfWeek == DayOfWeek.SATURDAY || t.dayOfWeek == DayOfWeek.SUNDAY
        ezberGunu(
            t,
            ilkDokunus = if (sonu) 495 else 450 + (i % 3) * 5,
            uyku = if (sonu) EzberUyku(30, 570, saglik = true) else EzberUyku(-30, 420, saglik = true),
            isler = if (t.dayOfWeek == DayOfWeek.THURSDAY && i < 28) listOf(EzberIsi("Spor", 19 * 60)) else emptyList(),
            medya = if (i < 40 && t.dayOfWeek in setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)) {
                listOf(EzberMedya("Kanal A", 30, UygulamaTuru.VIDEO))
            } else emptyList(),
            olcumler = mapOf("ekran" to (if (i < 46) 240.0 else 120.0) + i % 5),
        )
    }

    private val SPOR = "rutin.is:spor:4:aksam"
    private val KANAL = "ilgi.medya:kanal a"

    @Test
    fun altmisGunlukSenaryo() {
        val k = EzberKurgusu(senaryo())
        val gunluk = HashMap<Int, EzberDurumu>()
        for (i in 0 until 60) {
            k.gun(PZT.plusDays(i.toLong()))
            assertTrue(k.motor.gunlukHesap())
            assertFalse("aynı gün ikinci kez hesaplanmaz", k.motor.gunlukHesap())
            when (i) {
                20 -> k.motor.unut("ritim.uyanma")
                30 -> {
                    k.motor.dogru(SPOR)
                    k.motor.yanlis("ritim.ilk_dokunus")
                }
            }
            gunluk[i] = k.motor.durum()
        }
        fun anahtarlar(i: Int) = gunluk.getValue(i).let { d -> (d.maddeler + d.eskiler).map { it.anahtar }.toSet() }
        fun madde(i: Int, a: String) = gunluk.getValue(i).let { d -> (d.maddeler + d.eskiler).firstOrNull { it.anahtar == a } }

        // Öğreniyor: 14 biten gün olana dek hiçbir madde yok.
        for (i in 0..13) {
            assertEquals(EzberOgrenme(i, 14), gunluk.getValue(i).ogreniyor)
            assertTrue("gün $i", anahtarlar(i).isEmpty())
        }
        assertNull(gunluk.getValue(14).ogreniyor)
        assertTrue(anahtarlar(14).containsAll(setOf("ritim.ilk_dokunus", "ritim.uyanma", "ritim.yatma", KANAL)))

        // Rutin: dördüncü Perşembe (29 Ocak, gün 24) bittikten sonraki gün doğar, 4/4.
        assertNull(madde(24, SPOR))
        val spor = madde(25, SPOR)!!
        assertEquals(Dayanak(4, 4, DayanakBirimi.HAFTA, LocalDate.of(2026, 1, 8), LocalDate.of(2026, 1, 29)), spor.dayanak)
        assertEquals("4 haftanın 4'ünde · 29 Ocak'tan beri", spor.dayanakMetni)
        assertEquals(MaddeHali.TAZE, spor.hal)
        // Son geçiş 11 Şubat (5 Perşembenin 4'ü); 6 Perşembede 4 geçmez. 21 gün sonra (gün 58) solar, işaret kalır.
        assertEquals(LocalDate.of(2026, 2, 11), madde(57, SPOR)!!.sonGecisGun)
        assertEquals(MaddeHali.TAZE, madde(57, SPOR)!!.hal)
        val solan = madde(58, SPOR)!!
        assertEquals(MaddeHali.SOLUYOR, solan.hal)
        assertEquals(Isaret.DOGRU, solan.isaret)
        assertEquals("Perşembe akşamları genelde “Spor” işini bitiriyordun.", solan.cumle)
        assertEquals(EzberSesi.SOLUYOR_ALT, solan.altSatir)
        assertEquals(LocalDate.of(2026, 1, 29), solan.ilkGun)

        // "Yanlış" denen ritim gün 30'dan sonra hiç görünmez (90 gün).
        assertNotNull(madde(29, "ritim.ilk_dokunus"))
        for (i in 30..59) assertNull(madde(i, "ritim.ilk_dokunus"))

        // "Unut" (gün 20, Pazar): eski kanıt bir daha kullanılmaz. Yeni beş hafta içi günü (26–30 Ocak) bitince döner,
        // dayanağı ve ilk günü unutmadan sonradır.
        for (i in 20..25) assertNull("gün $i", madde(i, "ritim.uyanma"))
        val donen = madde(26, "ritim.uyanma")!!
        assertEquals(LocalDate.of(2026, 1, 26), donen.dayanak.basGun)
        assertFalse(donen.ilkGun.isBefore(LocalDate.of(2026, 1, 26)))
        assertEquals("Hafta içi genelde 07:00 civarı uyanıyorsun.", donen.cumle)

        // Kanal: son çaldığı gün 13 Şubat (gün 39); üç hafta eşiği 26 Şubat'a dek tutar. Bugün tutmayan madde taze
        // kalsa da "son bir ayda" diyemez: cümle o dönemin tarihleriyle söylenir.
        assertEquals("Son bir ayda en çok “Kanal A” izledin: altı saat, dört ayrı haftada.", madde(40, KANAL)!!.cumle)
        val kanal = madde(59, KANAL)!!
        assertEquals(MaddeHali.TAZE, kanal.hal)
        assertEquals(LocalDate.of(2026, 2, 26), kanal.sonGecisGun)
        assertEquals("30 Ocak–26 Şubat arasında en çok “Kanal A” izledin: üç buçuk saat, üç ayrı haftada.", kanal.cumle)
        assertEquals("Perşembe akşamları genelde “Spor” işini bitiriyordun.", madde(57, SPOR)!!.cumle)

        // Değişim: ekran süresi son iki haftada yarıya yakın; ancak ikinci haftanın sonunda söylenir.
        assertNull(madde(50, "degisim:ekran:azaldi"))
        val d = madde(59, "degisim:ekran:azaldi")!!
        assertTrue(d.cumle, Regex("Son iki haftada günlük ekran süresi önceki dört haftadan %\\d\\d daha kısa\\.").matches(d.cumle))
        assertEquals("42 güne bakarak.", d.altSatir)

        // Bütün metinler yasak sözsüz.
        for (s in gunluk.values) for (m in s.maddeler + s.eskiler) {
            for (t in listOf(m.cumle, m.altSatir, m.dayanakMetni)) assertNull("$t", EzberSesi.yasakliSozVar(t))
        }
    }

    @Test
    fun yanlisDoksanGunSonraDuser() {
        val k = EzberKurgusu(ezberGunleri(200) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        k.gun(PZT.plusDays(30))
        k.motor.hesapla()
        k.motor.yanlis("ritim.ilk_dokunus")
        assertNull(k.madde("ritim.ilk_dokunus"))
        k.motor.isaretiKaldir("ritim.ilk_dokunus") // "Geri al"
        assertEquals(Isaret.YOK, k.madde("ritim.ilk_dokunus")!!.isaret)
        k.motor.yanlis("ritim.ilk_dokunus")
        k.simdi = k.simdi.plusDays(89)
        k.motor.hesapla()
        assertNull(k.madde("ritim.ilk_dokunus"))
        k.simdi = k.simdi.plusDays(1)
        k.motor.hesapla()
        assertEquals(Isaret.YOK, k.madde("ritim.ilk_dokunus")!!.isaret)
        assertTrue(k.depo.tablo(EzberMotoru.ISARET).isEmpty())
    }

    @Test
    fun unutHamVeriyiSilerVeAyniKanittanGeriGelmez() {
        val medyaGunleri = ezberGunleri(40) { t, _ -> ezberGunu(t, medya = listOf(EzberMedya("Kanal A", 20, UygulamaTuru.VIDEO))) }
        val k = EzberKurgusu(medyaGunleri)
        val silinen = ArrayList<String>()
        k.hamVeri = EzberHamVerisi { tur, nesne, sil ->
            if (tur == MaddeTuru.ILGI_MEDYA && nesne == "kanal a") {
                if (sil) silinen.add(nesne)
                12
            } else 0
        }
        k.gun(PZT.plusDays(30))
        k.motor.hesapla()
        assertNotNull(k.madde(KANAL))
        val onizleme = k.motor.unutOnizle(KANAL)
        assertEquals(12, onizleme.hamSatir)
        assertEquals("Bu madde ve dayandığı 12 kayıt silinecek.", onizleme.metin)
        assertTrue(silinen.isEmpty())
        val sonuc = k.motor.unut(KANAL)
        assertEquals("medyada nesne anahtardaki addır (cümledeki kısalmış olabilir)", listOf("kanal a"), silinen)
        assertEquals("Madde ve dayandığı 12 kayıt silindi.", sonuc.metin)
        assertNull(k.madde(KANAL))
        // Unutma tablosu anahtarın kendisini saklamaz.
        assertTrue(k.depo.tablo(EzberMotoru.UNUT).keys.none { it.contains("kanal") })
        // Sahte veri silinmemiş olsa da aynı kanıttan geri gelmez; Ezberi sil de geri getirmez.
        k.motor.hesapla()
        assertNull(k.madde(KANAL))
        k.motor.ezberiSil()
        k.motor.hesapla()
        assertNull(k.madde(KANAL))
        // Son hesapta olmayan anahtarda pencere bir şey silineceğini söylemez.
        assertEquals(EzberSesi.UNUT_YOK_ONAY, k.motor.unutOnizle("ritim.yok").metin)
    }

    @Test
    fun ezberiSilIsaretleriSilerHamVeriKalir() {
        val k = EzberKurgusu(ezberGunleri(30) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        k.gun(PZT.plusDays(29))
        k.motor.hesapla()
        k.motor.dogru("ritim.ilk_dokunus")
        k.motor.turuGizle(MaddeTuru.DEGISIM, true)
        k.motor.ezberiSil()
        val d = k.motor.durum()
        assertNull(d.hesapMs)
        assertTrue(d.maddeler.isEmpty())
        for (t in listOf(EzberMotoru.SON, EzberMotoru.ISARET, EzberMotoru.AD, EzberMotoru.ILK)) assertTrue(t, k.depo.tablo(t).isEmpty())
        assertEquals(setOf(MaddeTuru.DEGISIM), d.gizliTurler)
        // Ham veri durduğu için madde işaretsiz yeniden çıkar.
        assertEquals(Isaret.YOK, k.motor.gerekirseHesapla().maddeler.single().isaret)
    }

    @Test
    fun gizliTurUretilmez() {
        val k = EzberKurgusu(ezberGunleri(30) { t, _ -> ezberGunu(t, ilkDokunus = 450, uyku = EzberUyku(-30, 420, saglik = true)) })
        k.gun(PZT.plusDays(29))
        k.motor.turuGizle(MaddeTuru.RITIM_YATMA, true)
        assertEquals(setOf("ritim.ilk_dokunus", "ritim.uyanma"), k.motor.hesapla().maddeler.map { it.anahtar }.toSet())
        k.motor.turuGizle(MaddeTuru.RITIM_YATMA, false)
        assertTrue(k.motor.hesapla().maddeler.any { it.anahtar == "ritim.yatma" })
    }

    @Test
    fun kaynagiSilinenMaddeGosterilmez() {
        val k = EzberKurgusu(ezberGunleri(30) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        k.gun(PZT.plusDays(29))
        k.motor.hesapla()
        assertNotNull(k.madde("ritim.ilk_dokunus"))
        // "Kulis geçmişini sil": ekran kaynağının verisi gitti; son hesap yeniden yapılmadan da madde görünmez.
        k.kaynakBasi = Kaynak.entries.filter { it != Kaynak.EKRAN }.associateWith { PZT }
        assertNull(k.madde("ritim.ilk_dokunus"))
        k.kaynakBasi = Kaynak.entries.associateWith { PZT.plusDays(29) }
        assertNull(k.madde("ritim.ilk_dokunus"))
        // Gözlem motoru silmeyi bildirince maddenin kendisi de depodan gider (yalnız gizlenmez).
        k.motor.dogru("ritim.ilk_dokunus")
        k.motor.kaynakSilindi(Kaynak.EKRAN)
        for (t in listOf(EzberMotoru.SON, EzberMotoru.ISARET, EzberMotoru.ILK)) {
            assertTrue(t, k.depo.tablo(t).keys.none { it.startsWith("ritim") })
        }
        assertTrue(k.depo.tablo(EzberMotoru.ISARET).isEmpty())
    }

    @Test
    fun sonHesapDosyadaKalir() {
        val kok = File(klasor.root, "ezber")
        val k = EzberKurgusu(ezberGunleri(40) { t, _ -> ezberGunu(t, ilkDokunus = 450, medya = listOf(EzberMedya("Kanal\\tA\\b", 20, UygulamaTuru.MUZIK))) }, depo = DosyaGozlemDeposu(kok))
        k.gun(PZT.plusDays(35))
        val ilk = k.motor.hesapla()
        k.motor.dogru("ritim.ilk_dokunus")
        val ikinci = EzberKurgusu(k.gunler, k.simdi, DosyaGozlemDeposu(kok))
        val okunan = ikinci.motor.durum()
        assertEquals(ilk.maddeler.map { it.copy(isaret = Isaret.DOGRU.takeIf { _ -> it.anahtar == "ritim.ilk_dokunus" } ?: it.isaret) }, okunan.maddeler)
        // Ad kaçış dizisi taşıyabilir (sekme ve satır sonu adda boşluk olur: EzberSesi.ad).
        assertTrue(okunan.maddeler.any { it.nesneAdi == "Kanal\\tA\\b" })
        assertEquals(ilk.hesapMs, okunan.hesapMs)
        // 6 saatten yeni: sayfa yeniden hesaplamaz.
        ikinci.simdi = ikinci.simdi.plusHours(5)
        assertEquals(ilk.hesapMs, ikinci.motor.gerekirseHesapla().hesapMs)
        ikinci.simdi = ikinci.simdi.plusHours(1)
        assertEquals(ikinci.simdi.toInstant().toEpochMilli(), ikinci.motor.gerekirseHesapla().hesapMs)
    }

    @Test
    fun ilkGunPencereKaysaDaKalir() {
        // İlk dokunuş 330 gün boyunca; ilk gün saklanır, geri bakış penceresinin dışına çıksa da ileri kaymaz (hesaplar
        // aralıklı da olsa birbirinin penceresine değer).
        val k = EzberKurgusu(ezberGunleri(330) { t, _ -> ezberGunu(t, ilkDokunus = 450) })
        k.gun(PZT.plusDays(20))
        assertEquals(PZT.plusDays(13), k.motor.hesapla().maddeler.single().ilkGun)
        for (g in 50..300 step 50) {
            k.gun(PZT.plusDays(g.toLong()))
            k.motor.hesapla()
        }
        k.gun(PZT.plusDays(320))
        assertEquals(PZT.plusDays(13), k.motor.hesapla().maddeler.single().ilkGun)
        // Hesaplar arasında pencereden uzun bir boşluk varsa aradaki süreklilik doğrulanmamıştır: saklanan gün kullanılmaz.
        val seyrek = EzberKurgusu(k.gunler)
        seyrek.gun(PZT.plusDays(20))
        seyrek.motor.hesapla()
        seyrek.gun(PZT.plusDays(320))
        assertEquals(PZT.plusDays(320 - EzberHesabi.GERI_BAKIS_GUN.toLong()), seyrek.motor.hesapla().maddeler.single().ilkGun)
        // Kaynağın eski verisi gittiyse saklanan ilk gün kullanılmaz.
        k.kaynakBasi = Kaynak.entries.associateWith { PZT.plusDays(60) }
        assertTrue(k.motor.hesapla().maddeler.single().ilkGun.isAfter(PZT.plusDays(60)))
    }

    @Test
    fun hesapSurerkenUnutulanYazilmaz() {
        val simdi = PZT.plusDays(29).atTime(21, 0).atZone(DILIM)
        val gunler = ezberGunleri(30) { t, i -> ezberGunu(t, tamamlandi = i < 29, ilkDokunus = 450) }
        val basi = Kaynak.entries.associateWith { PZT }
        var araya: (() -> Unit)? = null
        lateinit var m: EzberMotoru
        m = EzberMotoru(BellekGozlemDeposu(), { araya?.invoke(); EzberGirdisi(simdi.toLocalDate(), gunler, basi) }, { basi }, { simdi })
        assertEquals(1, m.hesapla().maddeler.size)
        // Hesap girdiyi okurken (motor kilidinin dışında) kullanıcı "Unut" der: sonuç o maddeyi yazmaz.
        araya = { m.unut("ritim.ilk_dokunus") }
        assertTrue(m.hesapla().maddeler.isEmpty())
        araya = null
        assertTrue(m.hesapla().maddeler.isEmpty())
    }

    /** Sonraki dilimlerin yolu: yeni bir üretici, düzeltilebilir bir tür. */
    private object SahteKonusma : EzberUretici {
        override val turler = setOf(MaddeTuru.KONUSMA)
        override val geriBakisGun = 0
        override val pencereGun = 7
        override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?) = listOf(
            Tutan("konusma:k1", MaddeTuru.KONUSMA, Kaynak.EKRAN, Dayanak(7, 7, DayanakBirimi.GUN, asOf.minusDays(6), asOf), mapOf("ad" to "Konuşma 1", "n" to "12"), nesneAdi = "Konuşma 1"),
        )
        override fun cumle(t: Tutan, gecmis: Boolean) = "Bu hafta en çok bildirim ${t.degerler["ad"]} konuşmasından geldi: ${t.degerler["n"]}."
    }

    @Test
    fun yeniUreticiVeDuzelt() {
        val k = EzberKurgusu(ezberGunleri(20), ureticiler = EzberUreticileri.VARSAYILAN + SahteKonusma)
        k.gun(PZT.plusDays(19))
        k.motor.hesapla()
        assertEquals("Bu hafta en çok bildirim Konuşma 1 konuşmasından geldi: 12.", k.madde("konusma:k1")!!.cumle)
        assertTrue(k.motor.duzelt("konusma:k1", "  Takma  ad "))
        val m = k.madde("konusma:k1")!!
        assertEquals("Bu hafta en çok bildirim Takma ad konuşmasından geldi: 12.", m.cumle)
        assertEquals(Isaret.DUZELTILDI, m.isaret)
        assertEquals("Takma ad", m.nesneAdi)
        assertTrue(k.motor.duzelt("konusma:k1", null))
        assertEquals(Isaret.YOK, k.madde("konusma:k1")!!.isaret)
        // Ad taşımayan türde "Düzelt" yok.
        assertFalse(k.motor.duzelt("ritim.ilk_dokunus", "x"))
        assertFalse(k.motor.duzelt("olmayan", "x"))
    }
}
