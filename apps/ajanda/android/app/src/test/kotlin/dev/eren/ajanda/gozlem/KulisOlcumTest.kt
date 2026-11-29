package dev.eren.ajanda.gozlem

import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlin.random.Random

/**
 * Süre ölçümü (sınama değil): 400 günlük uydurma veriyle dosya deposunda Kulis'in açılış hesabı. Yalnız
 * `KULIS_OLCUM_DOSYASI` ortam değişkeni verilmişse koşar; sonuçları o dosyaya ekler. Sayılar bu makinenin JVM'inindir
 * (telefon daha yavaştır); anlamlı olan turlar arasındaki orandır.
 */
class KulisOlcumTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val simdi0: ZonedDateTime = zaman("2026-03-12T21:30")
    private val gunSayisi = 400

    private fun ms(g: LocalDate, saat: Int, dakika: Int = 0): Long = ZonedDateTime.of(g, LocalTime.of(saat, dakika), IST).toInstant().toEpochMilli()

    private fun doldur(kok: File, ajanda: SahteAjanda) {
        val depo = DosyaGozlemDeposu(kok)
        val kayit = GozlemKayitlari(depo)
        kayit.uygulamaYaz(UYGULAMALAR.values)
        val paketler = UYGULAMALAR.keys.toList()
        val bugun = simdi0.toLocalDate()
        val ilk = bugun.minusDays(gunSayisi - 1L)
        val simdiMs = simdi0.toInstant().toEpochMilli()
        var sayac = 10_000L
        val acilis = ms(ilk.minusDays(2), 9)
        val tum = ArrayList<AjandaIsi>()
        var g = ilk
        while (!g.isAfter(bugun)) {
            val r = Random(g.toEpochDay())
            val ekran = ArrayList<EkranOlayi>()
            var t = ms(g, 7, 30)
            val son = minOf(ms(g, 23, 0), simdiMs)
            while (t < son) {
                val sure = r.nextInt(1, 9) * 60_000L
                ekran.add(EkranOlayi(t, EkranOlayTuru.EKRAN_ACILDI))
                ekran.add(EkranOlayi(t + 1500, EkranOlayTuru.KILIT_ACILDI))
                ekran.add(EkranOlayi(t + 2000, EkranOlayTuru.UYGULAMA, paketler[r.nextInt(paketler.size)]))
                ekran.add(EkranOlayi(t + sure / 2, EkranOlayTuru.UYGULAMA, paketler[r.nextInt(paketler.size)]))
                ekran.add(EkranOlayi(t + sure, EkranOlayTuru.EKRAN_KAPANDI))
                ekran.add(EkranOlayi(t + sure, EkranOlayTuru.KILITLENDI))
                t += sure + r.nextInt(2, 14) * 60_000L
            }
            kayit.ekranYaz(ekran)
            val adim = ArrayList<AdimOrnegi>()
            for (s in 0..23) {
                val an = ms(g, s, 5)
                if (an > simdiMs) break
                sayac += if (s in 8..22) r.nextInt(100, 900) else r.nextInt(0, 10)
                adim.add(AdimOrnegi(an, sayac, an - acilis, 3))
            }
            kayit.adimYaz(adim)
            kayit.sarjYaz(listOf(SarjOlayi(ms(g, 7, 40), false, 95), SarjOlayi(minOf(ms(g, 23, 10), simdiMs), true, 30)))
            val gunun = ArrayList<AjandaIsi>()
            val olaylar = ArrayList<IsOlayi>()
            for (n in 0 until 5) {
                val saat = LocalTime.of(9 + 2 * n, 0)
                val plan = ms(g, saat.hour)
                val bitis = plan + r.nextInt(-10, 50) * 60_000L
                val bitti = n < 3 && bitis <= simdiMs
                val id = "is-${g.toEpochDay()}-$n"
                gunun.add(AjandaIsi(id, null, "İş $n", IsTuru.GOREV, if (bitti) IsDurumu.TAMAM else IsDurumu.ACIK, g, saat, guncellemeMs = if (bitti) bitis else plan - 86_400_000L))
                if (bitti) olaylar.add(IsOlayi(bitis, IsOlayTuru.BITTI, id, plan, null, true))
            }
            kayit.isYaz(olaylar)
            ajanda.gunler[g] = gunun
            tum.addAll(gunun)
            g = g.plusDays(1)
        }
        ajanda.tum = tum
        val bas = ms(ilk, 0)
        val son = simdiMs - 3_600_000L
        for (k in Kaynak.entries) kayit.imlecYaz(k, GozlemKayitlari.Imlec(bas, son))
    }

    @Test
    fun dortYuzGunlukAcilis() {
        val cikti = System.getenv("KULIS_OLCUM_DOSYASI")
        Assume.assumeTrue("ölçüm istenmedi", !cikti.isNullOrEmpty())
        val ajanda = SahteAjanda()
        val kok = File(klasor.root, "gozlem")
        doldur(kok, ajanda)
        val satirlar = ArrayList<String>()
        fun sure(is_: () -> Unit): Long {
            val t = System.nanoTime()
            is_()
            return (System.nanoTime() - t) / 1_000_000
        }
        repeat(4) { tur ->
            val saat = SabitSaat(simdi0)
            val kullanim = SahteKullanim()
            val adim = SahteAdim(okuma = AdimOkumasi(9_000_000, 500L * 86_400_000L, 3))
            val motor = GozlemMotoru(DosyaGozlemDeposu(kok), GozlemKaynaklari(kullanim, adim, SahteSarj(), ajanda), saat)
            val soguk = sure { motor.topla(); motor.kulis() }
            saat.simdi = saat.simdi.plusMinutes(1)
            kullanim.olaylar.addAll(oturum("2026-03-12T21:30", "2026-03-12T21:31", "ornek.sohbet"))
            val yeniden = sure { motor.topla(); motor.kulis() }
            saat.simdi = saat.simdi.plusMinutes(1)
            val kocan = sure { motor.topla(); motor.gun() }
            val ajandaDegisince = sure { motor.ajandaDegisti(); motor.kulis() }
            val gunler = motor.gecmis().size
            satirlar.add("tur=$tur gun=$gunler soguk_acilis_ms=$soguk toplamadan_sonra_acilis_ms=$yeniden kocan_turu_ms=$kocan ajanda_degisince_acilis_ms=$ajandaDegisince")
        }
        File(cikti!!).appendText(satirlar.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }
}
