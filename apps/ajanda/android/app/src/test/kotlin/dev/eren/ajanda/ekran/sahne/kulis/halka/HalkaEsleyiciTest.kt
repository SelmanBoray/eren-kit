package dev.eren.ajanda.ekran.sahne.kulis.halka

import dev.eren.ajanda.gozlem.AnTuru
import dev.eren.ajanda.gozlem.Anlati
import dev.eren.ajanda.gozlem.Aralik
import dev.eren.ajanda.gozlem.BitenIs
import dev.eren.ajanda.gozlem.EkranDilimi
import dev.eren.ajanda.gozlem.EkranOlayi
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunHalkasi
import dev.eren.ajanda.gozlem.GunHesabi
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.Guven
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.IsTuru
import dev.eren.ajanda.gozlem.IzinDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import dev.eren.ajanda.gozlem.KaynakVerisi
import dev.eren.ajanda.gozlem.OrnekGozlem
import dev.eren.ajanda.gozlem.OrnekSenaryo
import dev.eren.ajanda.gozlem.PlanGercek
import dev.eren.ajanda.gozlem.PlanSatiri
import dev.eren.ajanda.gozlem.UygulamaTuru
import dev.eren.ajanda.gozlem.UykuTahmini
import dev.eren.ajanda.gozlem.an
import dev.eren.ajanda.gozlem.girdi
import dev.eren.ajanda.gozlem.oturum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Motorun gün çıktısından halka girdisine: grup eşlemesi, dakika dönüşümü, yaz saati, gece yarısı, bugün, izin yok. */
class HalkaEsleyiciTest {
    private companion object {
        /** Ekranın gözlenmediği anın okuması (bilinmiyor; "ekran kapalı" değil). */
        const val KAYIT_YOK = "Bu saat için ekran kaydı yok"
    }

    @Test
    fun grupEslemesiSabitVeEksiksiz() {
        val beklenen = mapOf(
            UygulamaTuru.SOSYAL to HalkaGrubu.SOSYAL, UygulamaTuru.MESAJ to HalkaGrubu.SOSYAL, UygulamaTuru.ARAMA to HalkaGrubu.SOSYAL,
            UygulamaTuru.VIDEO to HalkaGrubu.IZLE, UygulamaTuru.MUZIK to HalkaGrubu.IZLE, UygulamaTuru.OYUN to HalkaGrubu.IZLE,
            UygulamaTuru.FOTOGRAF to HalkaGrubu.IZLE,
            UygulamaTuru.OKUMA to HalkaGrubu.OKU, UygulamaTuru.URETKENLIK to HalkaGrubu.OKU, UygulamaTuru.HARITA to HalkaGrubu.OKU,
            UygulamaTuru.TARAYICI to HalkaGrubu.OKU,
            UygulamaTuru.ALISVERIS to HalkaGrubu.DIGER, UygulamaTuru.ANA_EKRAN to HalkaGrubu.DIGER, UygulamaTuru.SISTEM to HalkaGrubu.DIGER,
            UygulamaTuru.DIGER to HalkaGrubu.DIGER,
        )
        assertEquals(UygulamaTuru.entries.toSet(), beklenen.keys)
        beklenen.forEach { (t, g) -> assertEquals(t.name, g, HalkaEsleyici.grup(t)) }
        assertEquals(HalkaGrubu.DIGER, HalkaEsleyici.grup(null))
    }

    @Test
    fun ornekMotorBugun() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val g = HalkaEsleyici.esle(motor.gun())
        assertTrue(g.bugun)
        assertEquals(21 * 60 + 30.0, g.simdiDk!!, 0.01)
        assertTrue(g.ekranIzni)
        assertTrue(g.ekran.isNotEmpty())
        assertTrue(g.ekran.all { it.bitDk - it.basDk >= 0.5 && it.basDk >= 0.0 && it.bitDk <= g.simdiDk!! + 0.01 })
        assertEquals(g.ekran.sortedBy { it.basDk }, g.ekran)
        assertTrue(g.adimlar.isNotEmpty())
        // Halkada okuma motorun cevabıyla çelişmez: motor "Telefondaydın" diyorsa okuma "Ekran açık".
        val h = motor.gun().halka
        var denenen = 0
        g.ekran.filter { it.uygulama != null && it.bitDk - it.basDk >= 3 }.forEach { d ->
            val dk = ((d.basDk + d.bitDk) / 2).toInt()
            if (h.neYapiyordu(h.dakikadanAn(dk)).baslik == "Telefondaydın") {
                denenen++
                assertEquals("Ekran açık: ${d.uygulama}", HalkaMetni.okuma(g, dk).satir)
            }
        }
        assertTrue(denenen > 0)
    }

    @Test
    fun ornekMotorDunKapanmis() {
        val motor = OrnekGozlem.motor(OrnekSenaryo.DOLU)
        val dun = OrnekGozlem.VARSAYILAN_SIMDI.toLocalDate().minusDays(1)
        val g = HalkaEsleyici.esle(motor.gun(dun))
        assertFalse(g.bugun)
        assertNull(g.simdiDk)
        assertNotNull(g.sonVeriDk)
        assertTrue(g.isler.any { it.bitti })
    }

    @Test
    fun ornekMotorIzinYok() {
        val g = HalkaEsleyici.esle(OrnekGozlem.motor(OrnekSenaryo.IZIN_YOK).gun())
        assertFalse(g.ekranIzni)
        assertTrue(g.ekran.isEmpty())
        assertTrue(g.uykular.isEmpty())
    }

    /**
     * 12 Mart'ın halkası, ekran yalnız [donemler]de gözlenmişken (aralarda kaynak kapalıydı). Motorun gün hesabından
     * geçer: halka motorun `kapsamlar`'ını okur. Dönüş: halkanın girdisi ve motorun halkası.
     */
    private fun kesintiliGun(olaylar: List<EkranOlayi>, vararg donemler: Pair<String, String>): Pair<HalkaGunu, GunHalkasi> {
        val ekran = KaynakVerisi(olaylar.sortedBy { it.anMs }, null, donemler.map { (b, s) -> Aralik(an(b), an(s)) })
        val s = GunHesabi.hesapla(girdi().copy(ekran = ekran))
        val kaynaklar = listOf(KaynakDurumu(Kaynak.EKRAN, true, IzinDurumu.VAR, null, null))
        return HalkaEsleyici.esle(GunGorunumu(s.halka, s.ozet, s.plan, Anlati("", emptyList()), kaynaklar)) to s.halka
    }

    private fun oku(g: HalkaGunu, saat: String) = HalkaMetni.okuma(g, LocalTime.parse(saat).toSecondOfDay() / 60).satir

    /** Okuma motorun "o an" cevabıyla çelişmez: motorun bilmediği an "kapalı" okunmaz, bildiği an "kayıt yok" okunmaz. */
    private fun motorlaUyumlu(g: HalkaGunu, h: GunHalkasi) {
        for (dk in 0 until g.uzunlukDk step 5) {
            val satir = HalkaMetni.okuma(g, dk).satir
            when (h.neYapiyordu(h.dakikadanAn(dk) + 30_000).tur) {
                AnTuru.BILINMIYOR -> assertEquals("$dk. dakika", KAYIT_YOK, satir)
                AnTuru.ARA, AnTuru.ODAK -> assertTrue("$dk. dakika: $satir", satir.startsWith("Ekran kapalı"))
                else -> Unit
            }
        }
    }

    @Test
    fun kesintiliGundeKisaParcaGozlenmisKapaliDonemBilinmiyor() {
        // Ekran 10:00'a dek, 14:00–19:00 arası ve 22:00'den sonra gözlendi; 10:00–14:00 ve 19:00–22:00 kaynak kapalıydı.
        val (g, h) = kesintiliGun(
            oturum("2026-03-11T23:00", "2026-03-11T23:10", "ornek.sohbet") +
                oturum("2026-03-12T06:30", "2026-03-12T06:40", "ornek.sohbet") +
                oturum("2026-03-12T08:00", "2026-03-12T08:20", "ornek.akis") +
                oturum("2026-03-12T15:00", "2026-03-12T15:10", "ornek.akis") +
                oturum("2026-03-12T22:30", "2026-03-12T22:40", "ornek.video") +
                oturum("2026-03-13T07:00", "2026-03-13T07:10", "ornek.sohbet"),
            "2026-03-11T20:00" to "2026-03-12T10:00",
            "2026-03-12T14:00" to "2026-03-12T19:00",
            "2026-03-12T22:00" to "2026-03-14T12:00",
        )
        // Halka motorun dönem listesinin hepsini taşır (günle kesişimleri), yalnız en uzununu değil.
        assertEquals(listOf(0.0 to 600.0, 840.0 to 1140.0, 1320.0 to 1440.0), g.ekranKapsamlar.map { it.basDk to it.bitDk })
        // En uzun parça (10:00'a dek) eskisi gibi okunur.
        assertEquals("Ekran kapalı, 40 dakikadır", oku(g, "09:00"))
        // Kapalı dönemler bilinmiyor: "ekran kapalı" denmez.
        assertEquals(KAYIT_YOK, oku(g, "12:00"))
        assertEquals(KAYIT_YOK, oku(g, "20:00"))
        // Kısa parçalar da gözlenmiştir: "kayıt yok" okunmaz.
        assertEquals("Ekran açık: Akış", oku(g, "15:05"))
        assertEquals("Ekran kapalı, 50 dakikadır", oku(g, "16:00"))
        assertEquals("Ekran kapalı", oku(g, "22:10"))
        motorlaUyumlu(g, h)
    }

    @Test
    fun kapaliDonemEkranKapaliSuresineSayilmaz() {
        // 06:00–10:00 kaynak kapalıydı. 11:00'de son bilinen oturum 05:30'da bitmişti, ama aradaki dört saat gözlenmedi:
        // "5 buçuk saattir kapalı" denmez, yalnız bu dönemin başından beri kapalı olduğu bilinir.
        val (g, h) = kesintiliGun(
            oturum("2026-03-11T23:00", "2026-03-11T23:10", "ornek.sohbet") +
                oturum("2026-03-12T05:00", "2026-03-12T05:30", "ornek.akis") +
                oturum("2026-03-12T12:00", "2026-03-12T12:10", "ornek.akis") +
                oturum("2026-03-12T23:00", "2026-03-12T23:10", "ornek.sohbet") +
                oturum("2026-03-13T07:00", "2026-03-13T07:10", "ornek.sohbet"),
            "2026-03-11T20:00" to "2026-03-12T06:00",
            "2026-03-12T10:00" to "2026-03-14T12:00",
        )
        assertEquals("Ekran kapalı, 15 dakikadır", oku(g, "05:45"))
        assertEquals(KAYIT_YOK, oku(g, "08:00"))
        assertEquals("Ekran kapalı", oku(g, "11:00"))
        assertEquals("Ekran kapalı, 20 dakikadır", oku(g, "12:30"))
        motorlaUyumlu(g, h)
    }

    @Test
    fun yazSaatiGunuGeceYarisiVeIsler() {
        val berlin = ZoneId.of("Europe/Berlin")
        val tarih = LocalDate.of(2026, 3, 29)
        fun ms(gun: LocalDate, s: String) = ZonedDateTime.of(gun, LocalTime.parse(s), berlin).toInstant().toEpochMilli()
        val bas = ms(tarih, "00:00")
        val bit = ms(tarih.plusDays(1), "00:00")
        val halka = GunHalkasi(
            tarih = tarih, dilim = berlin, basMs = bas, bitMs = bit, simdiMs = bit + 3_600_000,
            ekranDilimleri = listOf(
                EkranDilimi(ms(tarih, "01:50"), ms(tarih, "03:10"), "ornek.akis", "Akış", UygulamaTuru.SOSYAL), // yaz saati boşluğunu aşar: 20 dk
                EkranDilimi(ms(tarih, "09:00"), ms(tarih, "09:00") + 20_000, "ornek.sohbet", "Sohbet", UygulamaTuru.MESAJ), // 20 sn: atılır
                EkranDilimi(ms(tarih, "10:00"), ms(tarih, "10:30"), null, null, null),
            ),
            elAlmalar = emptyList(), kilitAcmalar = emptyList(),
            bitenIsler = listOf(
                BitenIs("a", "Kargo teslimi", IsTuru.GOREV, ms(tarih, "14:40"), true, ms(tarih, "14:00"), saatli = true),
                BitenIs("b", "Çamaşır", IsTuru.GOREV, ms(tarih, "12:00"), false, ms(tarih, "00:00"), saatli = false),
            ),
            adimDilimleri = emptyList(),
            uykular = listOf(UykuTahmini(ms(tarih.minusDays(1), "23:10"), ms(tarih, "07:40"), Guven.YUKSEK, 0)),
            sarjDilimleri = emptyList(), odakBloklari = emptyList(),
            kapsam = mapOf(Kaynak.EKRAN to Aralik(bas, bit)),
        )
        val ozet = GunOzeti(
            tarih, true, emptyMap(), null, null, null, null, null, emptyList(), emptyList(), null, null, null, null, null, null,
            null, null, null, null, null, null, null, null,
        )
        val plan = PlanGercek(
            satirlar = listOf(PlanSatiri("c", "Diş randevusu", IsTuru.RANDEVU, IsDurumu.ACIK, LocalTime.of(16, 0), null, false, null, 0)),
            planli = 1, biten = 0, kalan = 1, iptal = 0, zamaninda = 0, gec = 0, ortalamaFarkDk = null, ertelemeler = emptyList(), ertelemeSayisi = 0,
        )
        val kaynaklar = listOf(KaynakDurumu(Kaynak.EKRAN, true, IzinDurumu.VAR, null, null))
        val g = HalkaEsleyici.esle(GunGorunumu(halka, ozet, plan, Anlati("", emptyList()), kaynaklar))

        assertEquals(1380, g.uzunlukDk)
        assertNull(g.simdiDk)
        // Dönem listesi verilmemiş halkada tek kapsam okunur (motorun `gozlendi`'si gibi).
        assertEquals(listOf(HalkaAraligi(0.0, 1380.0)), g.ekranKapsamlar)
        assertEquals(2, g.ekran.size)
        assertEquals(110.0, g.ekran[0].basDk, 1e-6)
        assertEquals(130.0, g.ekran[0].bitDk, 1e-6)
        assertEquals(HalkaGrubu.DIGER, g.ekran[1].grup)
        // Önceki geceden gelen uyku kırpılmaz: eksi dakikayla başlar.
        assertEquals(-50.0, g.uykular.single().basDk, 1e-6)
        // Saatli plan dakikaya (yaz saati: 14:00 = 780. dk), saatsizin planı halkaya girmez, açık plan eklenir.
        val kargo = g.isler.single { it.kimlik == "a" }
        assertEquals(780.0, kargo.planDk!!, 1e-6)
        assertEquals(820.0, kargo.bitisDk!!, 1e-6)
        assertNull(g.isler.single { it.kimlik == "b" }.planDk)
        val dis = g.isler.single { it.kimlik == "c" }
        assertFalse(dis.bitti)
        assertEquals(900.0, dis.planDk!!, 1e-6)
        // Okuma duvar saatini yazar.
        assertEquals("14:40", HalkaMetni.okuma(g, 820).saat)
        assertEquals("Kargo teslimi bitti (plan 14:00)", HalkaMetni.okuma(g, 820).satir)
        assertEquals("Tahmini uyku", HalkaMetni.dokum(g).first().metin)
        assertEquals("23:10–07:40", HalkaMetni.dokum(g).first().saat)
    }
}
