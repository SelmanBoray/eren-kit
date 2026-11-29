package dev.eren.ajanda.ekran.sahne.form

import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.V3Alanlari
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.GeriAlma
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.ekran.sahne.veri.FormBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormIstegi
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.ekran.sahne.veri.FormYuklemesi
import dev.eren.ajanda.ekran.sahne.veri.TekrarSecimi
import dev.eren.ajanda.ekran.sahne.veri.TostKanali
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import dev.eren.ajanda.ekran.FormAlani
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Form gerçek Rust çekirdeğine karşı (JVM, JNA), üretimdeki gibi tek arka iş parçacığıyla: yeni kayıt (aralık ve
 * tekrarla) yazılır ve geri okunur, v3 alanı yazılmaz (kapı), düzenleme temelle gider, çekirdeğin son sözü alanına düşer.
 */
class FormGercekTest {
    @get:Rule
    val gecici = TemporaryFolder()

    @Test
    fun gercekCekirdekleEklerDuzenlerKapiyiKorur() {
        val yol = gecici.newFile("form.sqlite3").absolutePath
        val arka = Executors.newSingleThreadExecutor()
        fun bekle() = arka.submit {}.get(10, TimeUnit.SECONDS)
        val dilim = ZoneId.systemDefault().id
        val bugun = LocalDate.now()
        Cekirdek.ac(yol, TestKimlik(), JavaZaman, TestAlarm()).use { c ->
            val yuz = CekirdekYuzu.Gercek(c)
            val tost = TostKanali()
            val depo = FormDeposu({ yuz }, arka, { it() }, tost, saat = { ZonedDateTime.now() }, cihazDilimi = { dilim })
            var y: FormYuklemesi? = null
            val gun = bugun.plusDays(3)
            depo.yukle(FormIstegi(tarih = gun)) { y = it }
            bekle()
            val ilk = (y as FormYuklemesi.Hazir).hali
            assertEquals(gun, ilk.form.tarih)
            assertEquals(dev.eren.ajanda.cekirdek.varsayilanHatirlatmalar(), ilk.form.hatirlatmalar)

            val h = ilk.baslikVer("  Kuaföre git  ")
                .zamanTuruVer(ZamanTuru.SAATLI, bugun, LocalTime.of(16, 0))
                .saatVer(LocalTime.of(16, 30))
                .bitisVer(LocalTime.of(17, 15))
                .tekrarVer(TekrarSecimi.HER_HAFTA)
                .oneriyiGuncelle()
                .cizimSec("sac")
                .v3Degistir { it.copy(bolge = "Çarşı").baglantiEkle(FormBaglantisi("https://kuafor.example")) }
            assertEquals("sac", h.cizim)
            var s: FormSonucu? = null
            depo.kaydet(FormIstegi(tarih = gun), h) { s = it }
            bekle()
            val k = s as FormSonucu.Kaydedildi
            assertEquals(gun, k.tarih)
            assertEquals("“Kuaföre git” eklendi", k.mesaj)
            val kayit = c.kayit(k.kayitId)!!.kayit
            // Çekirdek kırptı; zaman aralıklı, tekrar haftalık.
            assertEquals("Kuaföre git", kayit.baslik)
            assertEquals(AjandaZamani.An(gun.toString(), "16:30", 45, dilim, null), kayit.zaman)
            assertEquals(TekrarSecimi.HER_HAFTA.tekrar(), kayit.tekrar)
            // Kapı: formdaki simge, yer ve bağlantı çekirdeğe gitmedi.
            assertEquals(V3Alanlari(), kayit.v3)
            assertEquals(GeriAlma.Sil(k.kayitId), tost.tost.value!!.geriAlma)

            // Düzenleme: form kayıttan, temel revizyonla; yalnız değişen gider.
            var d: FormYuklemesi? = null
            depo.yukle(FormIstegi(kayitId = k.kayitId)) { d = it }
            bekle()
            val dh = (d as FormYuklemesi.Hazir).hali
            assertEquals(kayit.revizyon, dh.temel!!.revizyon)
            assertEquals(LocalTime.of(17, 15), dh.bitis)
            assertEquals("sac", dh.cizim) // başlıktan öneri: kuaför
            var ds: FormSonucu? = null
            depo.kaydet(FormIstegi(kayitId = k.kayitId), dh.baslikVer("Kuaför (saç kesimi)")) { ds = it }
            bekle()
            assertTrue(ds is FormSonucu.Kaydedildi)
            val sonra = c.kayit(k.kayitId)!!.kayit
            assertEquals("Kuaför (saç kesimi)", sonra.baslik)
            assertEquals(kayit.zaman, sonra.zaman)
            assertTrue(sonra.revizyon > kayit.revizyon)

            // Çekirdeğin son sözü (ön denetimden geçen ama çekirdeğin reddettiği): alanına çevrilir.
            var hs: FormSonucu? = null
            depo.kaydet(FormIstegi(), FormHali.yeni(bugun, bugun, dilim, emptyList(), true).baslikVer("\u200B\u200B")) { hs = it }
            bekle()
            val sorun = (hs as FormSonucu.Sorunlu).sorun
            assertEquals(FormAlani.BASLIK, sorun.alan)
            // Ön denetim görünmez karakteri boş saymaz; çekirdek temizler ve boş bulur.
            assertEquals("Başlık boş olamaz.", sorun.mesaj)
        }
        arka.shutdown()
    }
}
