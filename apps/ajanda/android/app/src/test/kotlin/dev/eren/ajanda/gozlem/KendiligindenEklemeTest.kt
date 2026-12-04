package dev.eren.ajanda.gozlem

import dev.eren.ajanda.cekirdek.AjandaAlani
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.BildirimKipi
import dev.eren.ajanda.cekirdek.CekirdekHatasi
import dev.eren.ajanda.cekirdek.Hatirlatma
import dev.eren.ajanda.cekirdek.IslemTuru
import dev.eren.ajanda.cekirdek.KayitDurumu
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.cekirdek.KuyrukRetNedeni
import dev.eren.ajanda.cekirdek.RetGirdisi
import dev.eren.ajanda.ekran.kayit
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Kendiliğinden ekleme (EZBER.md §4.3–§4.7; Z7): hangi adayın eklendiği, hangisinin fiş kaldığı, eşin düşmesi, eski
 * servisin reddinin fişe dönmesi, geri alma (değiştirilmiş kayıtta önce sorma), geri alınanın yeniden doğmaması ve
 * özelliğin kendiliğinden hiçbir kaydı güncellememesi, tamamlamaması, silmemesi. Konuşmalar uydurmadır.
 */
class KendiligindenEklemeTest {
    private val dilim = ZoneId.of("Europe/Istanbul")
    private val simdi = Instant.parse("2026-03-12T15:00:00Z") // Perşembe 18:00
    private val ms = simdi.toEpochMilli()
    private val depo = BellekGozlemDeposu()
    private val d = MesajPlanDefteri(depo).also { it.ac(true) }
    private val oto = OtomatikDefteri(depo)
    private val c = SahteOtomatikCekirdek()
    private val bil = SahteBildirici()
    private var cekirdekIstendi = 0
    private val motor = KendiligindenEkleyici(d, oto, { cekirdekIstendi++; c }, bil) { "Kurgu Mesaj" }
    private val k = Konusma("k_ornek1", "Kurgu Arkadaş", grup = false)

    @After
    fun kapat() = d.ac(false)

    private fun oku(metin: String, konusma: Konusma = k, gonderen: GonderenTuru = GonderenTuru.KARSI, anMs: Long = ms): List<String> {
        val b = d.baglam(anMs, dilim)
        val l = b.takipci.isle(konusma, Ileti(metin, Instant.ofEpochMilli(anMs), gonderen))
        return motor.isle(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), anMs)
    }

    private fun ac() = oto.sec(true, ms - 1)

    /** Kullanıcı kararı 2026-12-04: anahtar açıkken kip baştan açıktır; ölçüm beklenmez. */
    @Test
    fun yeniKurulumdaAnahtarAcikkenKipAcikKesinPlanHemenEklenir() {
        assertEquals(OtomatikHal.ACIK, oto.hal())
        assertEquals(0, oto.durum(ms, false).son30GunEklenen)
        assertEquals(1, oku(KESIN).size)
        assertTrue(d.fisler(ms).isEmpty())
    }

    @Test
    fun kapatilmisKipteKesinPlanFisOlurCekirdegeDokunulmaz() {
        oto.sec(false, ms - 1)
        assertEquals(OtomatikHal.KAPATILDI, oto.hal())
        assertTrue(oku(KESIN).isEmpty())
        assertTrue(oku("yarın 9da iş var", konusma = Konusma("k_2", "Kurgu 2", false)).isEmpty())
        assertTrue(d.fisler(ms).all { it.kesin } && d.fisler(ms).size == 2)
        assertEquals("kapalıyken çekirdek hiç istenmez", 0, cekirdekIstendi)
        assertTrue(c.cagrilar.isEmpty())
    }

    @Test
    fun acikKipteYerelKipteKesinPlanOnayliKayitOlurBildirilir() {
        ac()
        val id = oku(KESIN).single()
        assertTrue("fiş yok", d.fisler(ms).isEmpty())
        val g = c.govdeler.getValue(id)
        assertEquals(KayitTuru.RANDEVU, g.tur)
        assertEquals("Kurgu Arkadaş ile kahve", g.baslik)
        val z = g.zaman as AjandaZamani.An
        assertEquals("2026-03-13" to "15:00", z.tarih to z.saat)
        assertEquals("Europe/Istanbul", z.saatDilimi)
        assertTrue(z.ifade!!.isNotBlank() && z.ifade!!.length <= 40)
        assertEquals(listOf(Hatirlatma.Once(60)), g.hatirlatmalar)
        assertEquals("Bildirimden eklendi · Kurgu Mesaj · Kurgu Arkadaş · 18:00", g.aciklama)
        assertEquals("Cuma 15:00 · Kurgu Arkadaş ile kahve", bil.satirlar.getValue(id))
        val p = oto.eklenenler(ms).single()
        assertEquals(id to "Kurgu Arkadaş", p.kayitId to p.konusmaAdi)
        // Aynı plan yeniden gelir (bildirim güncellendi, ya da yeni bir "tamam"): ikinci kayıt, fiş doğmaz.
        assertTrue(oku(KESIN, anMs = ms + 60_000).isEmpty())
        assertEquals(1, c.cagrilar.count { it == "ekle" })
        assertTrue(d.fisler(ms).isEmpty())
    }

    @Test
    fun bagliKipteYetenekVarsaEklenirYoksaFis() {
        ac()
        c.yerel = false
        assertEquals(1, oku(KESIN).size)
        c.kip = BildirimKipi.FIS
        assertTrue(oku("tamam cumartesi 20:00'de yemek, görüşürüz").isEmpty())
        assertEquals(1, c.cagrilar.count { it == "ekle" })
        assertTrue(d.fisler(ms).single().kesin)
    }

    @Test
    fun kapatilmisVeAjandaOkunamazkenFis() {
        oto.sec(false, ms)
        assertTrue(oku(KESIN).isEmpty())
        assertEquals(OtomatikHal.KAPATILDI, oto.hal())
        assertTrue(oku("tamam cumartesi 20:00'de yemek, görüşürüz").isEmpty())
        oto.sec(true, ms)
        c.gunler = { null }
        assertTrue(oku(KESIN, konusma = Konusma("k_9", "Kurgu 9", false)).isEmpty())
        assertEquals(0, c.cagrilar.count { it == "ekle" })
        assertEquals(3, d.fisler(ms).size)
    }

    @Test
    fun ajandadaYakinIlgiliKayitVarsaEklenmez() {
        ac()
        c.gunler = { listOf(AjandaIsi("x", null, "Kurgu Arkadaş kahve", IsTuru.RANDEVU, IsDurumu.ACIK, it, LocalTime.of(15, 30))) }
        assertTrue(oku(KESIN).isEmpty())
        assertEquals(0, c.cagrilar.count { it == "ekle" })
    }

    @Test
    fun esiVarsaSessizceDuserYenidenOnerilmez() {
        ac()
        c.esVar = true
        assertTrue(oku(KESIN).isEmpty())
        assertTrue(d.fisler(ms).isEmpty())
        c.esVar = false
        assertTrue(oku(KESIN, anMs = ms + 60_000).isEmpty())
        assertTrue("yeniden önerilmez", d.fisler(ms).isEmpty())
        // Çekirdek eklemeyi `bildirim_esi` ile reddederse de aynı.
        c.ekleHatasi = CekirdekHatasi.GecersizGirdi("bildirim_esi", "eş")
        assertTrue(oku("tamam cumartesi 20:00'de yemek, görüşürüz").isEmpty())
        assertTrue(d.fisler(ms).isEmpty())
        // Başka bir red (dar kalıp) kuşkudur: fiş.
        c.ekleHatasi = CekirdekHatasi.GecersizGirdi("baslik", "uzun")
        assertTrue(oku(KESIN, konusma = Konusma("k_9", "Kurgu 9", false)).isEmpty())
        assertEquals(1, d.fisler(ms).size)
        assertTrue(c.yazanlar().isEmpty())
    }

    @Test
    fun eskiServisReddiFiseDonerEsReddiDuser() {
        ac()
        c.yerel = false
        val id = oku(KESIN).single()
        val id2 = oku("tamam cumartesi 20:00'de yemek, görüşürüz").single()
        fun ret(islem: String, kayitId: String, kural: String) = RetGirdisi(
            islemId = islem, kayitId = kayitId, islem = IslemTuru.EKLE, neden = KuyrukRetNedeni.TUTARSIZ_KAYIT,
            govde = c.govdeler[kayitId], tsMs = ms, kural = kural,
        )
        c.ret += ret("i1", id, "bildirim_yolu")
        c.ret += ret("i2", id2, "bildirim_esi")
        c.ret += ret("i3", "baskasi", "bildirim_yolu")
        assertEquals(2, motor.retleriFiseCevir(ms))
        val f = d.fisler(ms).single()
        assertTrue(f.kesin && f.otomatikUygun)
        assertEquals("Kurgu Arkadaş ile kahve", f.baslik)
        assertEquals((c.govdeler.getValue(id).zaman as AjandaZamani.An).ifade, f.ifade)
        assertEquals(listOf("i3"), c.ret.map { it.islemId })
        assertTrue(oto.eklenenler(ms).isEmpty())
        assertEquals(setOf(id, id2), bil.kaldirilan.toSet())
        assertTrue(c.yazanlar().isEmpty())
    }

    /**
     * Kabul örneği (kullanıcı kararı 2026-12-04, "otomatik ekleme olsun"): birebirde karşı taraf "yarın 9da iş var"
     * der; varsayılan kipte (kimse bir şey seçmeden) yarın 09:00'a kayıt doğar, "Plana ekledim" satırı gelir, geri alma
     * kaydı siler ve plan yeniden doğmaz.
     */
    @Test
    fun birebirBildirilenOlayKendiligindenEklenirGeriAlinir() {
        val id = oku("yarın 9da iş var").single()
        assertTrue("fiş yok", d.fisler(ms).isEmpty())
        val g = c.govdeler.getValue(id)
        val z = g.zaman as AjandaZamani.An
        assertEquals("2026-03-13" to "09:00", z.tarih to z.saat)
        assertTrue(g.baslik, g.baslik.isNotBlank() && "Kurgu Arkadaş" in g.baslik)
        assertTrue(g.aciklama!!.startsWith("Bildirimden eklendi · Kurgu Mesaj · Kurgu Arkadaş · "))
        assertEquals("Cuma 09:00 · ${g.baslik}", bil.satirlar.getValue(id))
        assertEquals("Plana ekledim", dev.eren.ajanda.alarm.EklemeIcerigi.BASLIK)
        assertEquals(id, oto.eklenenler(ms).single().kayitId)
        // Sonraki "tamam" bir şey değiştirmez; aynı bildirim yinelenince ikinci kayıt yok.
        assertTrue(oku("tamam", gonderen = GonderenTuru.BEN, anMs = ms + 30_000).isEmpty())
        assertTrue(oku("yarın 9da iş var", anMs = ms + 60_000).isEmpty())
        assertEquals(1, c.cagrilar.count { it == "ekle" })

        val s = motor.geriAl(id, zorla = false, simdiMs = ms + 90_000)
        assertEquals(GeriAlmaDurumu.GERI_ALINDI, s.durum)
        assertEquals(listOf("sil:$id"), c.yazanlar())
        assertTrue(oto.eklenenler(ms).single().geriAlindi)
        assertTrue(oku("yarın 9da iş var", anMs = ms + 120_000).isEmpty())
        assertTrue("geri alınan yeniden doğmaz", d.fisler(ms).isEmpty())
        assertEquals(1, c.cagrilar.count { it == "ekle" })
    }

    /** Parçasız saatin olağan okuması yoksa ("9da görüşme var": 09:00 da 21:00 da olur) iki seçenekli fiş; kayıt yok. */
    @Test
    fun belirsizSaatliBildirimIkiSecenekliFisKayitYok() {
        assertTrue(oku("yarın 9da görüşme var").isEmpty())
        val f = d.fisler(ms).single()
        assertTrue(f.bildirim)
        assertFalse(f.kesin || f.otomatikUygun)
        assertEquals(listOf("09:00", "21:00"), f.secenekler.map { it.toLocalTime().toString() })
        assertEquals(0, c.cagrilar.count { it == "ekle" })
    }

    /** Grup kendiliğinden eklenmez (§11 soru 6): gruba söylenen olay da ortak kesin plan da fiştir. */
    @Test
    fun grupBildirimVeGrupKesinPlanFisKalir() {
        val g = Konusma("k_grup", "Kurgu Grup", grup = true)
        assertTrue(oku("yarın 9da iş var", konusma = g).isEmpty())
        assertTrue(oku(KESIN, konusma = g).isEmpty())
        assertTrue(oku("yarın 15:00'te kahve içelim mi?", konusma = g) + oku("tamam", konusma = g, gonderen = GonderenTuru.BEN, anMs = ms + 60_000) == emptyList<String>())
        assertEquals(0, c.cagrilar.count { it == "ekle" })
        val fisler = d.fisler(ms)
        assertTrue(fisler.any { it.bildirim && it.grup })
        assertTrue(fisler.all { it.grup })
        assertTrue(fisler.none { it.otomatikUygun })
    }

    /** Kullanıcının kendi iletisi bildirim değildir ("yarın 9da iş var" diyen kullanıcı): ne kayıt ne fiş. */
    @Test
    fun kullanicininKendiBildirimiEklenmez() {
        assertTrue(oku("yarın 9da iş var", gonderen = GonderenTuru.BEN).isEmpty())
        assertTrue(d.fisler(ms).isEmpty())
        assertEquals(0, c.cagrilar.count { it == "ekle" })
    }

    @Test
    fun geriAlmaSilerGeriAlinanYenidenDogmaz() {
        ac()
        val id = oku(KESIN).single()
        val s = motor.geriAl(id, zorla = false, simdiMs = ms + 1000)
        assertEquals(GeriAlmaDurumu.GERI_ALINDI, s.durum)
        assertFalse(s.kendiniDurdurdu)
        assertEquals(listOf("sil:$id"), c.yazanlar())
        assertTrue(c.kayitlar.getValue(id).silindi)
        assertEquals(ms + 1000, oto.eklenenler(ms).single().geriAlindiMs)
        assertEquals(1, oto.durum(ms + 2000, false).son30GunGeriAlinan)
        // Aynı plan yeniden gelir: ne kayıt ne fiş.
        assertTrue(oku(KESIN, anMs = ms + 120_000).isEmpty())
        assertTrue(d.fisler(ms).isEmpty())
        assertEquals(1, c.cagrilar.count { it == "ekle" })
        // İkinci geri alma bir şey yapmaz.
        assertEquals(GeriAlmaDurumu.ZATEN_YOK, motor.geriAl(id, zorla = true, simdiMs = ms).durum)
    }

    @Test
    fun degistirilmisKaydiGeriAlmaOnceSorar() {
        ac()
        val id = oku(KESIN).single()
        c.kayitlar[id] = c.kayitlar.getValue(id).copy(elleAlanlar = listOf(AjandaAlani.BASLIK))
        assertEquals(GeriAlmaDurumu.DEGISTIRILMIS, motor.geriAl(id, zorla = false, simdiMs = ms).durum)
        assertTrue(c.yazanlar().isEmpty())
        c.kayitlar[id] = c.kayitlar.getValue(id).copy(elleAlanlar = emptyList(), durum = KayitDurumu.TAMAM)
        assertEquals(GeriAlmaDurumu.DEGISTIRILMIS, motor.geriAl(id, zorla = false, simdiMs = ms).durum)
        assertEquals(GeriAlmaDurumu.GERI_ALINDI, motor.geriAl(id, zorla = true, simdiMs = ms).durum)
        assertEquals(listOf("sil:$id"), c.yazanlar())
    }

    @Test
    fun bizimOlmayanKayitGeriAlinmaz() {
        c.kayitlar["elle1"] = kayit("elle1", "Elle yazılmış")
        assertEquals(GeriAlmaDurumu.BIZIM_DEGIL, motor.geriAl("elle1", zorla = true, simdiMs = ms).durum)
        assertTrue(c.yazanlar().isEmpty())
    }

    /** Özellik yalnız yaratır (§4.5): çekirdek yüzünde düzenleme ya da durum yöntemi yok; akışlar hiç silmez. */
    @Test
    fun ozellikKendiligindenGuncellemezTamamlamazSilmez() {
        val yontemler = OtomatikCekirdek::class.java.declaredMethods.map { it.name }.toSet()
        assertEquals(
            setOf("bildirimKipi", "yerelMi", "bildirimEsiVar", "bildirimdenEkle", "kayit", "geriAlmaSil", "retListesi", "retAt",
                "govdeyiHazirla", "varsayilanHatirlatmalar", "gun"),
            yontemler,
        )
        ac()
        c.yerel = false
        val id = oku(KESIN).single()
        oku("tamam cumartesi 20:00'de yemek, görüşürüz")
        oku("yarın gelemiyorum, iptal edelim")
        oku("kahveyi 16:00'ya alalım mı?", anMs = ms + 60_000)
        c.ret += RetGirdisi("i1", id, IslemTuru.EKLE, KuyrukRetNedeni.TUTARSIZ_KAYIT, c.govdeler.getValue(id), ms, kural = "bildirim_yolu")
        motor.retleriFiseCevir(ms)
        assertTrue(c.yazanlar().toString(), c.yazanlar().isEmpty())
        assertTrue(c.kayitlar.values.none { it.silindi || it.durum != KayitDurumu.ACIK })
    }

    /** §4.8: ileti metni hiçbir tabloya ve kayda girmez; eklenenler defterinin alanları sabittir. */
    @Test
    fun iletiMetniSaklanmaz() {
        ac()
        val id = oku("tamam yarın 15:00'te kahve $IZ, görüşürüz").single()
        motor.geriAl(id, zorla = false, simdiMs = ms)
        val tablolar = (MesajPlanDefteri.VERI_TABLOLARI + MesajPlanDefteri.AYAR).flatMap { t -> depo.tablo(t).entries.map { "$t ${it.key} ${it.value}" } }
        assertTrue(tablolar.any { "Kurgu Arkadaş" in it })
        assertTrue(tablolar.filter { IZ in it.uppercase() }.toString(), tablolar.none { IZ in it.uppercase() })
        assertFalse(c.govdeler.getValue(id).toString().uppercase().contains(IZ))
        fun alanlar(cl: Class<*>) = cl.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()
        assertEquals(
            setOf("kayitId", "id", "konusmaKimligi", "konusmaAdi", "paket", "an", "dilim", "etkinlik", "baslik", "iletiAniMs", "eklenmeMs", "geriAlindiMs"),
            alanlar(EklenenPlan::class.java),
        )
    }

    @Test
    fun kendiniDurdurmaAritmetigi() {
        val gun = 86_400_000L
        assertFalse(KendiniDurdurma.durur(listOf(ms - 15 * gun, ms - gun, ms), ms, 0))
        assertTrue(KendiniDurdurma.durur(listOf(ms - 13 * gun, ms - gun, ms), ms, 0))
        assertFalse("yeniden açmadan öncekiler sayılmaz", KendiniDurdurma.durur(listOf(ms - 13 * gun, ms - gun, ms), ms, ms - 2 * gun))
    }

    /**
     * Güncellenen eski kurulum (kalkan ölçüm kapısı; kullanıcı kararı 2026-12-04): kapıyı bekleyen ("ölçülüyor")
     * kurulum kullanıcı hiçbir şey yapmadan açık kipe geçer; kapının sayacı açılışta silinir; kapıdan kalan "açıldı"
     * izi ve duyurusu söylenmez.
     */
    @Test
    fun olculenEskiKurulumKendiligindenAcikKipeGecer() {
        depo.tabloYaz(MesajPlanDefteri.ESKI_OLCUM, mapOf("f1" to "1", "f2" to "0"))
        assertEquals(OtomatikHal.ACIK, oto.hal())
        d.yukle()
        assertTrue(depo.tablo(MesajPlanDefteri.ESKI_OLCUM).isEmpty())
        assertEquals(OtomatikHal.ACIK, oto.hal())
        assertEquals(1, oku(KESIN).size)
    }

    @Test
    fun kapidanKalanAcildiIziVeDuyurusuOkunmaz() {
        depo.tabloYaz(MesajPlanDefteri.OTOMATIK, mapOf("acildi" to (ms - 5000).toString(), "duyuru" to "acildi"))
        assertEquals(OtomatikHal.ACIK, oto.hal())
        assertEquals(OtomatikHal.ACIK, oto.durum(ms, false).hal)
        // Kullanıcının ilk seçimi eski duyuruyu siler.
        oto.sec(false, ms)
        assertEquals(null, depo.tablo(MesajPlanDefteri.OTOMATIK)["duyuru"])
        assertEquals(OtomatikHal.KAPATILDI, oto.hal())
    }

    /** Eski kurulumda kullanıcının açıkça kapattığı kip kapalı, kendini durdurmuş kip durmuş kalır. */
    @Test
    fun eskiKurulumdaKapatilanVeKendiniDurduranKalir() {
        depo.tabloYaz(MesajPlanDefteri.AYAR, depo.tablo(MesajPlanDefteri.AYAR) + mapOf("oto" to "kapa", "oto_ms" to (ms - 9000).toString()))
        depo.tabloYaz(MesajPlanDefteri.ESKI_OLCUM, mapOf("f1" to "1"))
        d.yukle()
        assertEquals(OtomatikHal.KAPATILDI, oto.hal())
        assertTrue(oku(KESIN).isEmpty())
        assertEquals(0, cekirdekIstendi)

        val d2 = BellekGozlemDeposu()
        MesajPlanDefteri(d2).ac(true)
        d2.tabloYaz(MesajPlanDefteri.OTOMATIK, mapOf("durdu" to (ms - 9000).toString(), "duyuru" to "durdu"))
        MesajPlanDefteri(d2).yukle()
        val o2 = OtomatikDefteri(d2)
        assertEquals(OtomatikHal.DURDU, o2.hal())
        assertEquals(ms - 9000, o2.durum(ms, false).durduMs)
        // Kullanıcı durmuş kipi yeniden açarsa açılır.
        o2.sec(true, ms)
        assertEquals(OtomatikHal.ACIK, o2.hal())
        MesajPlanDefteri(d2).ac(false)
    }

    @Test
    fun ucGeriAlmaKendiniDurdururYenidenAcilabilir() {
        ac()
        val gun = 86_400_000L
        val idler = (1..3).map { i -> oku("tamam yarın 15:00'te kahve, görüşürüz", konusma = Konusma("k_$i", "Kurgu $i", false)).single() }
        assertFalse(motor.geriAl(idler[0], false, ms).kendiniDurdurdu)
        assertFalse(motor.geriAl(idler[1], false, ms + gun).kendiniDurdurdu)
        var duyuru = 0
        val birak = OtomatikDegisimi.dinle { duyuru++ }
        assertTrue(motor.geriAl(idler[2], false, ms + 2 * gun).kendiniDurdurdu)
        birak()
        assertEquals("kendini durdurma ekrandaki satırlara duyurulur", 1, duyuru)
        assertEquals(OtomatikHal.DURDU, oto.hal())
        assertEquals("Son iki haftada üç planı geri aldın; bir süre önce sorayım.", OtomatikMetni.DURDU)
        assertTrue("durmuşken fiş", oku("tamam cumartesi 20:00'de yemek, görüşürüz").isEmpty())
        // Anahtarı kapatıp açmak ya da Kulis geçmişini silmek durmuş kipi açmaz; yalnız kullanıcının kendi seçimi açar.
        d.ac(false); d.ac(true)
        assertEquals("anahtar kapatılıp açıldı", OtomatikHal.DURDU, oto.hal())
        assertEquals(ms + 2 * gun, oto.durum(ms + 2 * gun, false).durduMs)
        depo.sil(Kaynak.BILDIRIM)
        assertEquals("geçmiş silindi", OtomatikHal.DURDU, oto.hal())
        assertTrue("durmuşken yine fiş", oku("tamam pazar 20:00'de yemek, görüşürüz").isEmpty())
        // Yeniden açılır; önceki geri almalar yeni durdurmaya sayılmaz.
        oto.sec(true, ms + 3 * gun)
        assertEquals(OtomatikHal.ACIK, oto.hal())
        val yeni = oku(KESIN).single()
        assertFalse(motor.geriAl(yeni, false, ms + 4 * gun).kendiniDurdurdu)
        assertEquals(OtomatikHal.ACIK, oto.hal())
    }

    @Test
    fun anahtarKapaliykenEklenmez() {
        ac()
        val b = d.baglam(ms, dilim)
        val l = b.takipci.isle(k, Ileti(KESIN, simdi, GonderenTuru.KARSI))
        d.ac(false)
        assertTrue(motor.isle(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms).isEmpty())
        assertTrue(c.cagrilar.isEmpty())
    }

    private companion object {
        const val KESIN = "tamam yarın 15:00'te kahve, görüşürüz"
        const val IZ = "ZIRVELIMON"
    }
}
