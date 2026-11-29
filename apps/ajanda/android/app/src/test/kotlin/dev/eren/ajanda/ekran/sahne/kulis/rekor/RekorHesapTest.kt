package dev.eren.ajanda.ekran.sahne.kulis.rekor

import android.view.HapticFeedbackConstants
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri.bugun
import dev.eren.ajanda.ekran.sahne.kulis.rekor.RekorOrnekleri.dun
import dev.eren.ajanda.ekran.sahne.kulis.KulisEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.KulisHali
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.RekorTuru
import dev.eren.ajanda.gozlem.Rekorlar
import dev.eren.ajanda.gozlem.ozet
import dev.eren.ajanda.gozlem.Seri
import dev.eren.ajanda.gozlem.SeriTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Rekor bölümünün saf hesabı (KULIS.md §5.9, §8.6, §12) ve dokunsal sabit (§7.3). */
class RekorHesapTest {
    private fun hesapla(
        rekorlar: List<Rekor> = RekorOrnekleri.rekorlar(),
        seriler: List<Seri> = RekorOrnekleri.seriler(),
        tarih: LocalDate = bugun,
        bugunMu: Boolean = tarih == bugun,
    ) = RekorHesap.damgalar(tarih, bugunMu, rekorlar.filter { it.tarih == tarih }, rekorlar, seriler)

    @Test
    fun sira_tazeSurenSerilerOtekiRekorlarBitmisSeriler() {
        val d = hesapla()
        assertEquals(
            listOf(
                "rekor|EN_COK_ADIM|$bugun|14210",
                "seri|IS",
                "seri|PLAN",
                "rekor|EN_UZUN_ODAK|$dun|160",
                "rekor|EN_COK_BITEN|${bugun.minusDays(9)}|9",
                "rekor|EN_AZ_EKRAN|${bugun.minusDays(12)}|72",
                "rekor|EN_UZUN_UYKU|${bugun.minusDays(17)}|522",
                "rekor|EN_GEC_ILK_EL_ALMA|${bugun.minusDays(23)}|580",
                "serirekor|PLAN|${bugun.minusDays(30)}|11",
                "serirekor|ADIM|${bugun.minusDays(40)}|4",
            ),
            d.map { it.anahtar },
        )
        assertEquals(listOf(true) + List(9) { false }, d.map { it.taze })
    }

    @Test
    fun taze_yalnizYeniVeBugununRekoru() {
        val r = RekorOrnekleri.bugununAdimi
        assertTrue(RekorHesap.tazeMi(r, bugun))
        assertFalse("dün kırılan rekor dün belliydi", RekorHesap.tazeMi(r.copy(tarih = dun), bugun))
        assertFalse(RekorHesap.tazeMi(r.copy(tarih = bugun.minusDays(2)), bugun))
        assertFalse("ilk günlerin rekoru (yeni değil) damgalanmaz", RekorHesap.tazeMi(r.copy(yeni = false), bugun))
        // Gün bitmeden bilinemeyen tür: dünün en az ekran rekoru ilk kez bugün görülür.
        for (t in RekorTuru.entries) {
            val dunku = Rekor(t, 100, dun, "", 30, yeni = true)
            assertEquals(t.name, t == RekorTuru.EN_AZ_EKRAN, RekorHesap.tazeMi(dunku, bugun))
            assertTrue(t.name, RekorHesap.tazeMi(dunku.copy(tarih = bugun), bugun))
            assertFalse(t.name, RekorHesap.tazeMi(dunku.copy(tarih = bugun.minusDays(2)), bugun))
        }
    }

    /**
     * Motorla birlikte: süren günün adımı eski rekoru aşınca rekor bugünün tarihiyle gelir ve tazedir; süren günün
     * ekranı ne kadar az olursa olsun en az ekran rekoru bugüne geçmez ([RekorHesap.GUN_BITINCE_BELLI] bu yüzden).
     */
    @Test
    fun taze_motorunBugunSaydigiVeSaymadigiTurler() {
        val ilk = bugun.minusDays(20)
        val gecmis = (0 until 20).map { i ->
            ozet(ilk.plusDays(i.toLong()), ekranDk = 200 + i, adim = 5_000 + i * 10, kapsam = mapOf(Kaynak.EKRAN to 1.0, Kaynak.ADIM to 1.0))
        }
        val suren = ozet(bugun, tamamlandi = false, ekranDk = 12, adim = 21_000, kapsam = mapOf(Kaynak.EKRAN to 1.0, Kaynak.ADIM to 1.0))
        val rekorlar = Rekorlar.hesapla(gecmis + suren, bugun)
        val adim = rekorlar.first { it.tur == RekorTuru.EN_COK_ADIM }
        assertEquals(bugun, adim.tarih)
        assertEquals(21_000, adim.deger)
        assertTrue(RekorHesap.tazeMi(adim, bugun))
        val ekran = rekorlar.first { it.tur == RekorTuru.EN_AZ_EKRAN }
        assertEquals("süren günün ekranı rekor sayılmaz", ilk, ekran.tarih)
        assertFalse(RekorHesap.tazeMi(ekran, bugun))
        // Şerit: bugünün rekoru başta ve taze.
        val d = RekorHesap.damgalar(bugun, true, rekorlar.filter { it.tarih == bugun }, rekorlar, emptyList())
        assertEquals("rekor|EN_COK_ADIM|$bugun|21000", d.first().anahtar)
        assertEquals(listOf(true), d.filter { it.taze }.map { it.taze })
        // Gün kapanınca (ertesi gün) dünün en az ekranı belli olur ve o gün damgalanır.
        val yarin = bugun.plusDays(1)
        val ertesi = Rekorlar.hesapla(gecmis + suren.copy(tamamlandi = true), yarin)
        val yeniEkran = ertesi.first { it.tur == RekorTuru.EN_AZ_EKRAN }
        assertEquals(bugun, yeniEkran.tarih)
        assertTrue(RekorHesap.tazeMi(yeniEkran, yarin))
        assertFalse("dünün adım rekoru ertesi gün yeniden damgalanmaz", RekorHesap.tazeMi(ertesi.first { it.tur == RekorTuru.EN_COK_ADIM }, yarin))
    }

    /** Motorun örnek verisi (sakin gün): bugün kırılan telefonsuz ara rekoru bugünün sayfasında taze. */
    @Test
    fun taze_motorunOrnekGunundeBugununRekoru() {
        val s = (KulisEsleyici.yukle(MotorKulisKaynagi(OrnekGozlem.motor(OrnekSenaryo.SAKIN_GUN), toplasin = false)) as KulisHali.Hazir).sayfalar
        assertEquals(listOf(RekorTuru.EN_UZUN_ODAK), s.bugun.rekorlar.map { it.tur })
        val d = RekorHesap.damgalar(s.bugun.tarih, true, s.bugun.rekorlar, s.rekorlar, s.seriler)
        assertTrue(d.first().taze)
        assertEquals("rekor|EN_UZUN_ODAK|${s.bugun.tarih}|${s.bugun.rekorlar.single().deger}", d.first().anahtar)
        assertEquals(1, d.count { it.taze })
        assertTrue(d.first().okuma, d.first().okuma.startsWith("Yeni rekor: en uzun telefonsuz ara, "))
        // Dünün sayfasında taze yok; bugünün rekoru orada sıradan bir damga.
        val dunSayfasi = s.gunler[s.gunler.lastIndex - 1]
        assertTrue(RekorHesap.damgalar(dunSayfasi.tarih, false, dunSayfasi.rekorlar, s.rekorlar, s.seriler).none { it.taze })
    }

    @Test
    fun gecmisGundeTazeYok_oGununRekoruBasta() {
        val d = hesapla(tarih = dun, bugunMu = false)
        assertTrue(d.none { it.taze })
        assertEquals("rekor|EN_UZUN_ODAK|$dun|160", d.first().anahtar)
        assertTrue(d.first().gununRekoru)
        assertEquals(1, d.count { it.gununRekoru })
    }

    @Test
    fun bos_hicRekorVeSuregelenSeriYoksaHicDamgaYok() {
        assertTrue(hesapla(rekorlar = emptyList(), seriler = RekorOrnekleri.kisaSeriler()).isEmpty())
        assertTrue(hesapla(rekorlar = emptyList(), seriler = emptyList()).isEmpty())
    }

    @Test
    fun yalnizSeri_veYalnizRekor() {
        val s = hesapla(rekorlar = emptyList())
        assertTrue(s.isNotEmpty())
        assertTrue(s.none { it.anahtar.startsWith("rekor|") })
        val r = hesapla(seriler = RekorOrnekleri.kisaSeriler())
        assertEquals(6, r.size)
        assertTrue(r.all { it.tur == DamgaTuru.REKOR })
    }

    @Test
    fun seriEsikleri() {
        fun seri(g: Int, u: Int, bitis: LocalDate? = bugun.minusDays(20)) = Seri(SeriTuru.PLAN, g, u, false, bitis)
        assertTrue(hesapla(rekorlar = emptyList(), seriler = listOf(seri(1, 2))).isEmpty())
        assertEquals(listOf("seri|PLAN"), hesapla(rekorlar = emptyList(), seriler = listOf(seri(2, 2))).map { it.anahtar })
        // Süren seri en uzunsa ayrıca rekor damgası çıkmaz.
        assertEquals(1, hesapla(rekorlar = emptyList(), seriler = listOf(seri(5, 5))).size)
        // Bitmiş serinin en uzunu üç günden kısaysa rekor sayılmaz; bitiş tarihi yoksa da.
        assertTrue(hesapla(rekorlar = emptyList(), seriler = listOf(seri(0, 2))).isEmpty())
        assertTrue(hesapla(rekorlar = emptyList(), seriler = listOf(seri(0, 5, bitis = null))).isEmpty())
    }

    @Test
    fun degerBicimleri() {
        fun yaz(p: List<DegerParcasi>) = p.joinToString("") { if (it.birim) "[${it.metin}]" else it.metin }
        val d = hesapla().associateBy { it.anahtar.split('|')[1] }
        assertEquals("14.210", yaz(d.getValue("EN_COK_ADIM").deger))
        assertEquals("2[ sa ]40[ dk]", yaz(d.getValue("EN_UZUN_ODAK").deger))
        assertEquals("1[ sa ]12[ dk]", yaz(d.getValue("EN_AZ_EKRAN").deger))
        assertEquals("09:40", yaz(d.getValue("EN_GEC_ILK_EL_ALMA").deger))
        assertEquals("9", yaz(d.getValue("EN_COK_BITEN").deger))
        assertEquals("14[ gün]", yaz(d.getValue("IS").deger))
        assertEquals("45[ dk]", yaz(RekorHesap.sure(45)))
        assertEquals("3[ sa]", yaz(RekorHesap.sure(180)))
    }

    @Test
    fun yazilar_altYaydaTarihYaDaHal() {
        val d = hesapla().associateBy { it.anahtar }
        assertEquals("12 Mart", d.getValue("rekor|EN_COK_ADIM|$bugun|14210").alt)
        assertEquals("bugün de", d.getValue("seri|IS").alt)
        assertEquals("sürüyor", d.getValue("seri|PLAN").alt)
        assertEquals("plan serisi", d.getValue("serirekor|PLAN|${bugun.minusDays(30)}|11").ad)
        assertEquals(DamgaTuru.SERI, d.getValue("seri|PLAN").tur)
    }

    @Test
    fun talkBack_belgedekiBicim() {
        val d = hesapla().associateBy { it.anahtar }
        assertEquals("Yeni rekor: en çok adım, 14.210, 12 Mart.", d.getValue("rekor|EN_COK_ADIM|$bugun|14210").okuma)
        assertEquals(
            "Rekor: en uzun telefonsuz ara, 2 saat 40 dakika, 11 Mart.",
            d.getValue("rekor|EN_UZUN_ODAK|$dun|160").okuma,
        )
        assertEquals("Seri: her gün bir iş, 14 gün, bugün de sürdü. En uzun serin bu.", d.getValue("seri|IS").okuma)
        assertEquals("Seri: plan tuttu, 6 gün, sürüyor. En uzunu 11 gün.", d.getValue("seri|PLAN").okuma)
        assertEquals(
            "Rekor: en uzun plan serisi, 11 gün, son günü 10 Şubat.",
            d.getValue("serirekor|PLAN|${bugun.minusDays(30)}|11").okuma,
        )
        // Geçmiş günün sayfasında "yeni" denmez.
        assertEquals("Rekor: en uzun telefonsuz ara, 2 saat 40 dakika, 11 Mart.", hesapla(tarih = dun, bugunMu = false).first().okuma)
    }

    @Test
    fun egimVeKayma_sabitTohumlaAralikta() {
        val d = hesapla()
        for (m in d) {
            assertTrue(m.egim in -11f..-5f)
            assertTrue(m.kayma in -3f..3f)
            assertEquals(m.egim, RekorHesap.egim(m.anahtar))
        }
        assertTrue("damgalar aynı açıyla basılmaz", d.map { it.egim }.distinct().size > 1)
    }

    @Test
    fun anahtar_rekorKirilincaDegisir() {
        val r = RekorOrnekleri.bugununAdimi
        assertNotEquals(RekorHesap.anahtar(r), RekorHesap.anahtar(r.copy(deger = 15_000, tarih = bugun.plusDays(1))))
        assertEquals(RekorHesap.anahtar(r), RekorHesap.anahtar(r.copy(metin = "başka", gunSayisi = 31)))
    }

    @Test
    fun ayniRekorIkiListedeysedeBirKez() {
        val r = RekorOrnekleri.bugununAdimi
        val d = RekorHesap.damgalar(bugun, true, listOf(r), listOf(r), emptyList())
        assertEquals(1, d.size)
    }

    @Test
    fun defterBudanir_enEskiTarihlilerGider() {
        val anahtarlar = (0 until 50).map { "rekor|EN_COK_ADIM|${bugun.minusDays(it.toLong())}|$it" }.toSet()
        val b = TercihDamgaDefteri.budanmis(anahtarlar)
        assertEquals(TercihDamgaDefteri.EN_COK, b.size)
        assertTrue("rekor|EN_COK_ADIM|$bugun|0" in b)
        assertFalse("rekor|EN_COK_ADIM|${bugun.minusDays(49)}|49" in b)
    }

    @Test
    fun bellekDefteri() {
        val d = BellekDamgaDefteri()
        assertFalse(d.vurulduMu("a"))
        d.isle("a")
        assertTrue(d.vurulduMu("a"))
        d.sifirla()
        assertFalse(d.vurulduMu("a"))
    }

    @Test
    fun dokunsal_confirmYaDaYedegi() {
        assertEquals(HapticFeedbackConstants.CONFIRM, damgaSabiti(34))
        assertEquals(HapticFeedbackConstants.CONFIRM, damgaSabiti(30))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, damgaSabiti(29))
    }

    @Test
    fun turAdlari() {
        for (t in RekorTuru.entries) assertTrue(RekorHesap.rekorAdi(t).isNotBlank())
        for (t in SeriTuru.entries) assertTrue(RekorHesap.seriAdi(t).isNotBlank())
    }
}

