package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.random.Random

/** PC kaynağının motordaki yolu: çalışma koşulu, önbellek, çok günlük senaryo ve maliyet (bütün veri uydurmadır). */
class PcMotorTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val saat = SabitSaat(zaman("2026-03-12T21:00"))
    private val kullanim = SahteKullanim()
    private val ajanda = SahteAjanda()
    private val depo by lazy { DosyaGozlemDeposu(File(klasor.root, "gozlem")) }
    private fun yeniMotor() = GozlemMotoru(depo, GozlemKaynaklari(kullanim, SahteAdim(okuma = AdimOkumasi(1000, 3 * 3_600_000L, 5)), SahteSarj(), ajanda), saat)
    private val defter by lazy { PcDefteri(depo) }

    private fun ms(g: LocalDate, s: Int, d: Int = 0): Long = ZonedDateTime.of(g, LocalTime.of(s, d), IST).toInstant().toEpochMilli()

    private fun telefonDoldur(motor: GozlemMotoru) {
        kullanim.olaylar.addAll(oturum("2026-03-11T22:30", "2026-03-11T23:10", "ornek.video"))
        kullanim.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
        kullanim.olaylar.addAll(oturum("2026-03-12T10:00", "2026-03-12T10:20", "ornek.akis"))
        ajanda.tum = listOf(isi("a", saat = "08:30", baslik = "Kargo teslimi"))
        ajanda.gunler[GUN] = ajanda.tum!!
        motor.topla()
    }

    /** [g] günü için PC kayıtları: 09:00-12:00 ve 13:00-17:30 çalışma, akşam video; hâller. */
    private fun pcGunu(g: LocalDate): List<UzakKayit> = listOf(
        PcHali(ms(g, 8, 30), ms(g, 18, 0), PcHalTuru.IZLENDI),
        PcHali(ms(g, 18, 0), ms(g, 23, 0), PcHalTuru.KAPALI),
        PcDilimi(ms(g, 9), ms(g, 12), "editor.exe", "Editör", "uretkenlik"),
        PcDilimi(ms(g, 13), ms(g, 17, 30), "editor.exe", "Editör", "uretkenlik", proje = "ornek-proje"),
        PcDilimi(ms(g, 17, 30), ms(g, 17, 50), "tarayici.exe", "Tarayıcı", "video", site = "Video Sitesi", baslik = "Uydurma video"),
    )

    private fun pcAc(acik: Boolean, saatFarki: Long? = 5_000) =
        depo.tabloYaz(PcKanalKaydi.TABLO, PcKanalKaydi.oku(depo).copy(pcAcik = acik, saatFarkiMs = saatFarki, sonBasariMs = 1).tablo())

    @Test
    fun pcKapaliYaDaBosKenKulisAyniKalir() {
        val m = yeniMotor()
        telefonDoldur(m)
        val taban = m.kulis()
        // Kayıt var ama kaynak kapalı (ya da hiç açılmamış: eşleşmemiş telefon).
        defter.yaz(pcGunu(GUN) + pcGunu(GUN.minusDays(1)))
        assertEquals(taban, m.kulis())
        pcAc(false)
        assertEquals(taban, m.kulis())
        assertEquals(taban, yeniMotor().kulis())
        assertFalse(m.pcCalisiyor())
        // Açık ama defter boş.
        defter.sil(SilKapsami.PC)
        pcAc(true)
        assertEquals(taban, m.kulis())
        assertEquals(taban, yeniMotor().kulis())
        assertEquals(taban.bugun.halka.neYapiyordu(an("2026-03-12T10:10")), m.neYapiyordu(zaman("2026-03-12T10:10")))
        // Kaynak listesi PC'yi hiç göstermez.
        assertTrue(m.kaynaklar().none { it.kaynak == Kaynak.PC })
        // Veri gelince hesaba girer; silinince (kanca kanala gider) yine aynı.
        defter.yaz(pcGunu(GUN))
        assertTrue(m.pcCalisiyor())
        assertEquals(470, m.gun().ozet.pc!!.dk)
        m.pcSilinince = { defter.sil(SilKapsami.PC) }
        m.kaynagiSil(Kaynak.PC)
        assertEquals(taban, m.kulis())
    }

    @Test
    fun cokGunluSenaryo() {
        val m = yeniMotor()
        telefonDoldur(m)
        pcAc(true)
        // Telefon verisinden önce de PC verisi var: geçmiş oradan başlar, o gün boş değildir.
        val ilk = GUN.minusDays(10)
        defter.yaz((0L..10L).flatMap { pcGunu(ilk.plusDays(it)) })
        val k = m.kulis()
        val bugun = k.bugun
        val pc = bugun.ozet.pc!!
        assertEquals(470, pc.dk)
        assertEquals(450, pc.calismaDk)
        assertEquals("Editör", pc.enCok.first().ad)
        assertEquals(zaman("2026-03-12T09:00"), pc.ilk)
        assertEquals(zaman("2026-03-12T17:50"), pc.son)
        // Telefon 10:00-10:20 açıktı, PC'de de Editör.
        assertEquals(20, pc.ikisiBirdenDk)
        // PC süresi telefonun ekran süresine eklenmez.
        assertEquals(40, bugun.ozet.ekranDk)
        assertEquals("Uydurma video", bugun.halka.pcMedya.single().baslik)
        assertTrue(bugun.anlati.metin, bugun.anlati.metin.contains("bilgisayar"))
        val c = m.neYapiyordu(zaman("2026-03-12T10:10"))
        assertEquals("Bilgisayarda Editör; telefonda Akış.", c.pc!!.okumaSatiri(c))
        assertEquals("Bilgisayar kapalıydı", m.neYapiyordu(zaman("2026-03-12T19:00")).pc!!.metin)
        assertEquals(470, k.hafta.sayilar.pcDk)
        val gecmis = m.gecmis()
        assertEquals(ilk, gecmis.first().tarih)
        assertFalse(gecmis.first().bos)
        // Saat farkı 5 dakikayı aşınca karşılaştırma düşer, iz kalır.
        pcAc(true, saatFarki = 10 * 60_000L)
        val uyusmaz = m.gun().ozet.pc!!
        assertTrue(uyusmaz.saatUyusmuyor)
        assertNull(uyusmaz.ikisiBirdenDk)
        assertEquals(470, uyusmaz.dk)
    }

    @Test
    fun gecGelenPcVerisiYalnizEtkiledigiGunleriDusurur() {
        val m = yeniMotor()
        telefonDoldur(m)
        pcAc(true)
        defter.yaz((0L..30L).flatMap { pcGunu(GUN.minusDays(40).plusDays(it)) })
        m.kulis()
        val ilk = m.gunHesabiSayisi.get()
        m.kulis()
        // Bitmemiş günler (bugün ve haftanın kalanı) her geçişte hesaplanır; değişimsiz geçişin bedeli bu.
        val bos = m.gunHesabiSayisi.get() - ilk
        assertTrue("değişimsiz geçiş: $bos", bos <= 4)
        // Kanalın her çekmede yazdığı tablo önbelleği düşürmez.
        depo.tabloYaz(PcKanalKaydi.TABLO, PcKanalKaydi.oku(depo).copy(sonDenemeMs = 42).tablo())
        val once = m.gunHesabiSayisi.get()
        m.kulis()
        assertEquals(bos, m.gunHesabiSayisi.get() - once)
        // 25 gün önceye geç gelen bir dilim: yalnız penceresi o ana uzanan birkaç gün ve bugün yeniden hesaplanır.
        val g = GUN.minusDays(25)
        defter.yaz(listOf(PcDilimi(ms(g, 20), ms(g, 21), "oyun.exe", "Oyun", "oyun")))
        val oncesi = m.gunHesabiSayisi.get()
        val sonrakiKulis = m.kulis()
        val yeniden = m.gunHesabiSayisi.get() - oncesi - bos
        assertTrue("yeniden hesaplanan gün: $yeniden", yeniden in 1..8)
        assertEquals(470 + 60, m.gun(g).ozet.pc!!.dk)
        // Bugünün PC'si yok (veri 10 gün önce bitiyor): bilinmiyor, sıfır değil.
        assertNull(sonrakiKulis.bugun.ozet.pc)
    }

    /**
     * Maliyet ölçümü: 60 günlük gerçekçi PC defteri (günde ~300 dilim ve ~40 hâl) dosya deposunda. Soğuk motorla
     * `kulis()` (bugün, hafta, 60 günlük geçmiş), sonra bir günün ve bir haftanın soğuk hesabı. Sayılar bu makinenin
     * JVM'inindir; sınır yalnız kabaca bozulmayı yakalar.
     */
    @Test
    fun maliyet() {
        val gunSayisi = 60L
        val bugun = GUN
        val kayitlar = ArrayList<UzakKayit>()
        for (n in 0 until gunSayisi) {
            val g = bugun.minusDays(n)
            val r = Random(g.toEpochDay())
            var t = ms(g, 8)
            val son = ms(g, 23, 30)
            var hal = t
            while (t < son) {
                val sure = r.nextLong(20_000, 6 * 60_000)
                val tur = listOf("uretkenlik", "tarayici", "mesaj", "video", "oyun")[r.nextInt(5)]
                kayitlar += PcDilimi(t, t + sure, "uyg${r.nextInt(25)}.exe", "Uygulama ${r.nextInt(25)}", tur, baslik = if (tur == "video") "Uydurma ${r.nextInt(1000)}" else null)
                t += sure + r.nextLong(0, 60_000)
                if (t - hal > 25 * 60_000) {
                    kayitlar += PcHali(hal, t, PcHalTuru.IZLENDI)
                    hal = t
                }
            }
            kayitlar += PcHali(hal, ms(g.plusDays(1), 8), PcHalTuru.KAPALI)
        }
        defter.yaz(kayitlar)
        pcAc(true)
        kullanim.olaylar.addAll(oturum("2026-03-12T07:05", "2026-03-12T07:25", "ornek.sohbet"))
        val m0 = yeniMotor()
        m0.topla()
        fun olc(f: () -> Unit): Long {
            val b = System.nanoTime()
            f()
            return (System.nanoTime() - b) / 1_000_000
        }
        val kulis = olc { yeniMotor().kulis() }
        val gun = olc { yeniMotor().gun(bugun.minusDays(3)) }
        val hafta = olc { yeniMotor().hafta(bugun.minusDays(14)) }
        val sicak = yeniMotor().let { m -> m.kulis(); olc { m.kulis() } }
        println("PC maliyet: ${kayitlar.size} kayıt, $gunSayisi gün; soğuk kulis ${kulis} ms, soğuk gün ${gun} ms, soğuk hafta ${hafta} ms, sıcak kulis ${sicak} ms")
        assertTrue(kulis < 60_000 && gun < 10_000 && hafta < 20_000)
    }

    @Test
    fun pcSilinmesiKanalaVeKancayaBirKezGider() {
        val m = yeniMotor()
        var kanal = 0
        val silinen = ArrayList<Kaynak>()
        m.pcSilinince = { kanal++ }
        m.kaynakSilinince = { silinen += it }
        m.kaynagiSil(Kaynak.PC)
        assertEquals(1, kanal)
        assertEquals(listOf(Kaynak.PC), silinen)
        // "Kulis geçmişini sil": her kaynak bir kez, PC dahil; kanal yine bir kez.
        silinen.clear()
        Kaynak.entries.forEach { m.kaynagiSil(it) }
        assertEquals(2, kanal)
        assertEquals(Kaynak.entries.toList(), silinen)
    }

    @Test
    fun ayiklamaOnbellektenEtkiledigiGunleriDusurur() {
        val m = yeniMotor()
        telefonDoldur(m)
        pcAc(true)
        defter.yaz((0L..30L).flatMap { pcGunu(GUN.minusDays(40).plusDays(it)) })
        m.kulis()
        val g = GUN.minusDays(25)
        assertEquals(470, m.gun(g).ozet.pc!!.dk)
        // Ezber'in gün sonuçları değişimsiz ikinci çağrıda önbellekten gelir (bitmemiş birkaç gün dışında).
        m.gunSonuclari()
        val a = m.gunHesabiSayisi.get()
        m.gunSonuclari()
        val bos = m.gunHesabiSayisi.get() - a
        assertTrue("değişimsiz gün sonuçları: $bos", bos <= 4)
        // Uzak defterden ayıklama (motorun dışından): yalnız o güne uzanan birkaç gün yeniden hesaplanır.
        val gBas = ms(g, 0)
        val gSon = ms(g.plusDays(1), 0)
        assertTrue(depo.ayikla(Defter.PC) { it.anMs in gBas until gSon } > 0)
        val b = m.gunHesabiSayisi.get()
        assertNotEquals(470, m.gun(g).ozet.pc?.dk)
        m.gunSonuclari()
        val yeniden = m.gunHesabiSayisi.get() - b - bos
        assertTrue("yeniden hesaplanan gün: $yeniden", yeniden in 1..8)
        // Telefon defterinden ayıklama: yerel değişim, bütün önbellek düşer.
        assertTrue(depo.ayikla(Defter.EKRAN) { true } > 0)
        val c = m.gunHesabiSayisi.get()
        m.gunSonuclari()
        assertTrue("telefon ayıklaması önbelleği düşürmeli", m.gunHesabiSayisi.get() - c > 20)
    }
}
