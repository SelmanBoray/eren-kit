package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.AdimOkumasi
import dev.eren.ajanda.gozlem.AdimOrnegi
import dev.eren.ajanda.gozlem.AjandaIsi
import dev.eren.ajanda.gozlem.DosyaGozlemDeposu
import dev.eren.ajanda.gozlem.EkranOlayTuru
import dev.eren.ajanda.gozlem.EkranOlayi
import dev.eren.ajanda.gozlem.GozlemKayitlari
import dev.eren.ajanda.gozlem.GozlemKaynaklari
import dev.eren.ajanda.gozlem.GozlemMotoru
import dev.eren.ajanda.gozlem.IST
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.IsOlayTuru
import dev.eren.ajanda.gozlem.IsOlayi
import dev.eren.ajanda.gozlem.IsTuru
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.SabitSaat
import dev.eren.ajanda.gozlem.SahteAdim
import dev.eren.ajanda.gozlem.SahteAjanda
import dev.eren.ajanda.gozlem.SahteKullanim
import dev.eren.ajanda.gozlem.SahteSarj
import dev.eren.ajanda.gozlem.SarjOlayi
import dev.eren.ajanda.gozlem.UYGULAMALAR
import dev.eren.ajanda.gozlem.zaman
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
 * Süre ölçümü (sınama değil): Ezber'in soğuk süreçteki günlük hesabı, dosya deposunda 300 günlük uydurma gözlemle
 * (ekran, adım, şarj, ajanda; `KulisOlcumTest` ile aynı yoğunluk). Yalnız `EZBER_OLCUM_DOSYASI` ortam değişkeni
 * verilmişse koşar ve sonuçları o dosyaya ekler. Sayılar bu makinenin JVM'inindir; telefon birkaç kat yavaştır.
 */
class EzberOlcumTest {
    @get:Rule
    val klasor = TemporaryFolder()

    private val simdi0: ZonedDateTime = zaman("2026-12-03T21:30")
    private val gunSayisi = 300

    private fun ms(g: LocalDate, saat: Int, dakika: Int = 0): Long = ZonedDateTime.of(g, LocalTime.of(saat, dakika), IST).toInstant().toEpochMilli()

    private fun doldur(kok: File, ajanda: SahteAjanda) {
        val kayit = GozlemKayitlari(DosyaGozlemDeposu(kok))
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
            var t = ms(g, 7, 20 + r.nextInt(0, 30))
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
        for (k in Kaynak.entries) kayit.imlecYaz(k, GozlemKayitlari.Imlec(ms(ilk, 0), simdiMs - 3_600_000L))
    }

    private fun sure(is_: () -> Unit): Long {
        val t = System.nanoTime()
        is_()
        return (System.nanoTime() - t) / 1_000_000
    }

    @Test
    fun sogukSurecteGunlukHesap() {
        val cikti = System.getenv("EZBER_OLCUM_DOSYASI")
        Assume.assumeTrue("ölçüm istenmedi", !cikti.isNullOrEmpty())
        val ajanda = SahteAjanda()
        val kok = File(klasor.root, "gozlem")
        doldur(kok, ajanda)
        val satirlar = ArrayList<String>()
        repeat(4) { tur ->
            // Her tur yeni bir süreç gibi: gözlem motorunun gün önbelleği boş.
            val saat = SabitSaat(simdi0)
            val gozlem = GozlemMotoru(DosyaGozlemDeposu(kok), GozlemKaynaklari(SahteKullanim(), SahteAdim(okuma = AdimOkumasi(9_000_000, 500L * 86_400_000L, 3)), SahteSarj(), ajanda), saat)
            lateinit var girdi: EzberGirdisi
            val girdiMs = sure { girdi = EzberGozlem.girdi(gozlem) }
            var maddeSayisi = 0
            val safMs = sure { maddeSayisi = EzberHesabi.hesapla(girdi, EzberUreticileri.VARSAYILAN).maddeler.size }
            val motor = EzberMotoru(DosyaGozlemDeposu(File(klasor.root, "ezber$tur")), { EzberGozlem.girdi(gozlem) }, { EzberGozlem.kaynakBasi(gozlem) }, saat)
            val sicakMs = sure { motor.hesapla() }
            satirlar.add(
                "tur=$tur gun=${girdi.gunler.size} madde=$maddeSayisi soguk_girdi_ms=$girdiMs saf_hesap_ms=$safMs " +
                    "sicak_onbellekle_motor_hesabi_ms=$sicakMs",
            )
        }
        File(cikti!!).appendText(satirlar.joinToString("\n", postfix = "\n"), Charsets.UTF_8)
    }
}
