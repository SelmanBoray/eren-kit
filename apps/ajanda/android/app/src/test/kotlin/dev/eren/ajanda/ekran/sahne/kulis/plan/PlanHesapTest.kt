package dev.eren.ajanda.ekran.sahne.kulis.plan

import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.GUN
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.acik
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.bitti
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.d
import dev.eren.ajanda.ekran.sahne.kulis.plan.PlanOrnekleri.iptal
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.GunHesabi
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Plan ve gerçeğin saf hesapları (KULIS.md §5.6). */
class PlanHesapTest {
    @Test
    fun olcekPlaninAltmisDakikaOncesindenYuzYirmiSonrasina() {
        assertEquals(0f, PlanHesap.konum(-60), 1e-6f)
        assertEquals(1f / 3f, PlanHesap.konum(0), 1e-6f)
        assertEquals(1f / 3f + 40f / 180f, PlanHesap.konum(40), 1e-6f)
        assertEquals(1f, PlanHesap.konum(120), 1e-6f)
        // Ölçek dışı kenara yapışır.
        assertEquals(1f, PlanHesap.konum(190), 1e-6f)
        assertEquals(0f, PlanHesap.konum(-80), 1e-6f)
        assertEquals(1f / 3f, PlanHesap.PLAN_KONUMU, 1e-6f)
        assertEquals(0, PlanHesap.olcekDisi(120))
        assertEquals(1, PlanHesap.olcekDisi(121))
        assertEquals(0, PlanHesap.olcekDisi(-60))
        assertEquals(-1, PlanHesap.olcekDisi(-61))
    }

    @Test
    fun onDakikaSapmaSiniri() {
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(9))
        assertEquals(PlanSonucu.GEC, PlanHesap.bitisSonucu(10))
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(-9))
        assertEquals(PlanSonucu.ERKEN, PlanHesap.bitisSonucu(-10))
        assertEquals(PlanSonucu.ZAMANINDA, PlanHesap.bitisSonucu(0))
    }

    @Test
    fun altidanFazlaysaIlkBes() {
        assertEquals(6, PlanHesap.gosterilen(6, acik = false))
        assertEquals(5, PlanHesap.gosterilen(7, acik = false))
        assertEquals(8, PlanHesap.gosterilen(8, acik = true))
        assertEquals(0, PlanHesap.gosterilen(0, acik = false))
    }

    @Test
    fun doluGunSaateGoreSiniflanir() {
        val k = PlanOrnekleri.dolu().kalemler
        assertEquals(listOf("Su faturası", "Market alışverişi", "Kargo teslimi", "Rapor taslağı", "Kitap iadesi", "Akşam yürüyüşü"), k.map { it.baslik })
        assertEquals(
            listOf(PlanSonucu.ZAMANINDA, PlanSonucu.ERKEN, PlanSonucu.GEC, PlanSonucu.ACIK_KALDI, PlanSonucu.TASINDI, PlanSonucu.GEC),
            k.map { it.sonuc },
        )
        assertEquals(listOf(6, -22, 40, null, null, 12), k.map { it.farkDk })
        assertEquals(1, k[2].ertelemeSayisi)
        assertEquals(listOf(PlanOrnekleri.PAZARTESI), k[2].tasindigiGunler)
        assertEquals(GUN.plusDays(2), k[4].yeniGun)
        assertEquals(false, k[5].bitisKesin)
        // Saatsiz iş satır olmaz, dipnotta sayılır.
        assertEquals(1, PlanOrnekleri.dolu().saatsiz)
    }

    @Test
    fun surenGundeAcikVeSirada() {
        val k = PlanOrnekleri.suruyor().kalemler.associate { it.baslik to it.sonuc }
        assertEquals(PlanSonucu.ACIK, k["Kargo teslimi"])
        assertEquals(PlanSonucu.SIRADA, k["Rapor taslağı"])
        assertEquals(PlanSonucu.SIRADA, k["Akşam yürüyüşü"])
        // Saati tam şimdi olan iş sırada değil, açık.
        val tam = PlanHesap.defter(GUN, true, true, d("14:00"), listOf(acik("a", "A", "14:00"))).kalemler.single()
        assertEquals(PlanSonucu.ACIK, tam.sonuc)
    }

    @Test
    fun iptalSaatsizSayilmazTasinanTekrarlanmaz() {
        val defter = PlanHesap.defter(
            GUN, false, false, null,
            listOf(iptal("i", "İptal", "10:00"), acik("s", "Saatsiz", null), bitti("b", "Biten", "12:00", "12:00")),
            tasinanlar = listOf(
                Tasinan("b", "Biten", d("09:00"), GUN.plusDays(1)), // aynı kimlik bugünün satırında: tekrar edilmez
                Tasinan("x", "Aynı güne", d("08:00"), GUN), // aynı güne alınmış: taşınmış sayılmaz
                Tasinan("y", "Yarına", d("07:00"), GUN.plusDays(1)),
            ),
        )
        assertEquals(listOf("Yarına", "İptal", "Biten"), defter.kalemler.map { it.baslik })
        assertEquals(PlanSonucu.IPTAL, defter.kalemler[1].sonuc)
        assertEquals(1, defter.saatsiz)
    }

    /** Saatler, fark, erteleme sayısı ve taşındığı günler modelden olduğu gibi: defter yeniden hesaplamaz. */
    @Test
    fun modelinVerdigiOlduguGibi() {
        val gunler = listOf(GUN.minusDays(9), PlanOrnekleri.PAZARTESI)
        // Aynı günden iki kez taşınmış: sayı üç, gün iki.
        val s = bitti("1", "Kargo", "23:30", "00:50", gunKaydir = 1, tasindi = gunler, erteleme = 3)
        val k = PlanHesap.defter(GUN, false, false, null, listOf(s)).kalemler.single()
        assertEquals(d("23:30"), k.planDk)
        assertEquals(1440 + d("00:50"), k.bitisDk)
        assertEquals(80, k.farkDk)
        assertEquals(3, k.ertelemeSayisi)
        assertEquals(gunler, k.tasindigiGunler)
        // Modelin farkı ile bitişi ayrışsa da (motor farkı geçen süreden, saati duvardan verir) ikisi de modelden.
        val yaz = PlanHesap.defter(GUN, false, false, null, listOf(s.copy(farkDk = 20))).kalemler.single()
        assertEquals(20, yaz.farkDk)
        assertEquals(1440 + d("00:50"), yaz.bitisDk)
    }

    /** Motorun örnek verisi: 4 Mart'tan 5 Mart'a taşınan iş, satırında taşındığı günle. */
    @Test
    fun motorunTasidigiGunSatirda() {
        val sayfalar = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.DOLU), toplasin = false)) as KulisHali.Hazir).sayfalar
        val gun = sayfalar.gunler.first { it.tarih == LocalDate.of(2026, 3, 5) }
        val defter = PlanHesap.defter(gun, sayfalar.simdi)!!
        val kargo = defter.kalemler.first { it.baslik == "Kargo teslimi" }
        assertEquals(listOf(LocalDate.of(2026, 3, 4)), kargo.tasindigiGunler)
        assertEquals(1, kargo.ertelemeSayisi)
        assertEquals("Önceki günden taşındı", PlanMetni.ertelemeNotu(kargo, gun.tarih, gun.bugunMu))
        assertTrue(PlanMetni.erisim(kargo, gun.tarih, gun.bugunMu), PlanMetni.erisim(kargo, gun.tarih, gun.bugunMu).endsWith(" Önceki günden taşındı."))
        // Defterin her satırı modelin satırıyla aynı saatleri ve günleri taşır.
        val model = gun.plan!!.associateBy { it.kimlik }
        for (k in defter.kalemler.filter { it.sonuc != PlanSonucu.TASINDI }) {
            val m = model.getValue(k.kimlik)
            assertEquals(k.baslik, m.planDk, k.planDk)
            assertEquals(k.baslik, m.tasindigiGunler, k.tasindigiGunler)
            assertEquals(k.baslik, m.ertelemeSayisi, k.ertelemeSayisi)
            if (m.durum == IsDurumu.TAMAM) assertEquals(k.baslik, m.bitisDk, k.bitisDk)
        }
        // Bir önceki günün sayfasında aynı iş "başka güne alındı" satırıdır (motorun ertelemeleri).
        val dun = sayfalar.gunler.first { it.tarih == LocalDate.of(2026, 3, 4) }
        val alinan = PlanHesap.defter(dun, sayfalar.simdi)!!.kalemler.first { it.baslik == "Kargo teslimi" }
        assertEquals(PlanSonucu.TASINDI, alinan.sonuc)
        assertEquals(LocalDate.of(2026, 3, 5), alinan.yeniGun)
    }

    /**
     * Özetin saydığı ("saatli N işin M'si planlanan saatin 15 dakika içinde") motorun saydığıyla aynı: aynı işler,
     * aynı pay. Plan serisi ve "Plan tuttu." başlığı da motorun bu sayılarından gelir.
     */
    @Test
    fun ozetinSayilariMotorunkiyleAyni() {
        assertEquals(GunHesabi.ZAMANINDA_PAYI_DK, PlanHesap.PAY_DK)
        var saatliGun = 0
        for (senaryo in listOf(OrnekSenaryo.DOLU, OrnekSenaryo.SAKIN_GUN, OrnekSenaryo.IZIN_YOK)) {
            val sayfalar = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(senaryo), toplasin = false)) as KulisHali.Hazir).sayfalar
            for (gun in sayfalar.gunler) {
                val defter = PlanHesap.defter(gun, sayfalar.simdi) ?: continue
                val gunun = defter.kalemler.filter { it.sonuc != PlanSonucu.TASINDI && it.sonuc != PlanSonucu.IPTAL }
                val o = gun.gorunum.ozet
                assertEquals("$senaryo ${gun.tarih} saatli iş", o.saatliIs, gunun.size)
                assertEquals(
                    "$senaryo ${gun.tarih} vaktinde biten",
                    o.vaktindeBiten,
                    gunun.count { k -> k.farkDk?.let { kotlin.math.abs(it) <= PlanHesap.PAY_DK } == true },
                )
                if (gunun.isNotEmpty()) saatliGun++
            }
        }
        assertTrue("örnek veride saatli işli günler olmalı: $saatliGun", saatliGun > 10)
    }

    @Test
    fun farkYoksaBitistenHesaplanir() {
        val s = bitti("1", "A", "14:00", "14:20").copy(farkDk = null)
        assertEquals(20, PlanHesap.defter(GUN, false, false, null, listOf(s)).kalemler.single().farkDk)
        val bilinmez = s.copy(bitisDk = null)
        val k = PlanHesap.defter(GUN, false, false, null, listOf(bilinmez)).kalemler.single()
        assertEquals(PlanSonucu.BITTI, k.sonuc)
        assertNull(k.farkDk)
    }

    @Test
    fun gurultuSabitVeSinirli() {
        val a = (0 until 200).map { gurultu(1234, it) }
        assertEquals(a, (0 until 200).map { gurultu(1234, it) })
        a.forEach { org.junit.Assert.assertTrue(it in -1f..1f) }
        org.junit.Assert.assertTrue(a.toSet().size > 150)
    }
}
