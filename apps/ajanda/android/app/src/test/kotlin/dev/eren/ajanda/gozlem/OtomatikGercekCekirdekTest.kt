package dev.eren.ajanda.gozlem

import dev.eren.ajanda.KopruKaniti
import dev.eren.ajanda.cekirdek.AjandaZamani
import dev.eren.ajanda.cekirdek.BaglantiAsamasi
import dev.eren.ajanda.cekirdek.BildirimKipi
import dev.eren.ajanda.cekirdek.CalismaKipi
import dev.eren.ajanda.cekirdek.Cekirdek
import dev.eren.ajanda.cekirdek.KaynakYolu
import dev.eren.ajanda.cekirdek.Tasima
import dev.eren.ajanda.cekirdek.eslestirmeQrCoz
import dev.eren.ajanda.ekran.TestAlarm
import dev.eren.ajanda.ekran.TestKimlik
import dev.eren.ajanda.ezber.plan.GonderenTuru
import dev.eren.ajanda.ezber.plan.Ileti
import dev.eren.ajanda.ezber.plan.Konusma
import dev.eren.ajanda.kabuk.JavaZaman
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.time.ZoneId

/**
 * Kendiliğinden ekleme gerçek Rust çekirdeğine karşı (JVM, JNA; EZBER.md §4.7): yerel kipte ve `bildirim_yolu`
 * yeteneği olan bağlı kipte onaylı `bildirim` kaydı doğar; yeteneksiz serviste fiş kalır; kuyruktaki ekleme yeteneksiz
 * servise varınca ret listesinden fişe döner; geri alınan plan (mezar taşı) geçmiş silinse de yeniden doğmaz.
 */
class OtomatikGercekCekirdekTest {
    @get:Rule
    val gecici = TemporaryFolder()

    private val dilim = ZoneId.systemDefault()
    private val simdi = System.currentTimeMillis()

    private fun ac(ad: String): Cekirdek = Cekirdek.ac(gecici.newFile(ad).absolutePath, TestKimlik(), JavaZaman, TestAlarm())

    /** [sec]: kullanıcının otomatik ekleme seçimi; `null` hiç seçmemiş (varsayılan kip). */
    private class Kurulum(c: Cekirdek, val depo: BellekGozlemDeposu = BellekGozlemDeposu(), sec: Boolean? = true) {
        val d = MesajPlanDefteri(depo).also { it.ac(true) }
        val oto = OtomatikDefteri(depo).also { o -> sec?.let { o.sec(it, System.currentTimeMillis()) } }
        val bil = SahteBildirici()
        val motor = KendiligindenEkleyici(d, oto, { CekirdekOtomatik(c) { ZoneId.systemDefault() } }, bil) { "Kurgu Mesaj" }
    }

    private fun Kurulum.oku(metin: String, kim: String = "1"): List<String> {
        val b = d.baglam(simdi, dilim)
        val l = b.takipci.isle(Konusma("k_$kim", "Kurgu $kim", false), Ileti(metin, Instant.ofEpochMilli(simdi), GonderenTuru.KARSI))
        return motor.isle(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), simdi)
    }

    private class SahteSoket : Tasima {
        val giden = mutableListOf<String>()
        override fun gonder(metin: String): Boolean {
            giden += metin
            return true
        }
        override fun kapat(neden: String) {}
    }

    private fun cerceve(tur: String, govde: String) = """{"v":3,"type":"$tur"$govde}"""

    /** Eşleştirir ve canlıya geçer; [yetenekler] servisin `welcome`'daki yetenekleri. Döner: bağlantının nesli. */
    private fun bagla(c: Cekirdek, soket: SahteSoket, yetenekler: String, eslestir: Boolean = true): ULong {
        val qr = eslestirmeQrCoz(KopruKaniti.ORNEK_QR)
        if (eslestir) c.eslestirmeBaslat(qr)
        val nesil = c.baglantiAcildi(soket)
        if (eslestir) c.cerceveGeldi(nesil, cerceve("pair_result", ""","ok":true,"device_id":"c_cihaz1","server_public_key":"${qr.serverPublicKey}","kapsam":"ajanda""""))
        c.cerceveGeldi(nesil, cerceve("auth_challenge", ""","server_nonce":"QUFBQUFBQUFBQUFBQUFBQUFBQUFBQUFB","server_signature":"MEUCIQCq""""))
        c.cerceveGeldi(nesil, cerceve("welcome", ""","depo_id":"d_depo1","bas_rev":0,"tam":true,"server_time_ms":1,"yetenekler":[$yetenekler]"""))
        c.cerceveGeldi(nesil, cerceve("esitlendi", ""","rev":0"""))
        assertEquals(BaglantiAsamasi.CANLI, c.baglantiDurumu().asama)
        return nesil
    }

    @Test
    fun yerelKipteEklenirGeriAlinirGecmisSilinseDeYenidenDogmaz() {
        ac("yerel.sqlite3").use { c ->
            assertEquals(CalismaKipi.YEREL, c.kip())
            assertEquals(BildirimKipi.EKLE, c.bildirimKipi())
            val k = Kurulum(c)
            val id = k.oku(KESIN).single()
            val kayit = c.kayit(id)!!.kayit
            assertEquals(KaynakYolu.BILDIRIM, kayit.kaynak.yol)
            assertFalse("onaylı doğar", kayit.taslak)
            assertTrue(kayit.elleAlanlar.isEmpty())
            assertTrue(kayit.aciklama!!.startsWith("Bildirimden eklendi · Kurgu Mesaj · Kurgu 1 · "))
            val z = kayit.zaman as AjandaZamani.An
            assertEquals("15:00", z.saat)
            assertTrue(z.ifade!!.length in 1..40)
            assertTrue(kayit.hatirlatmalar.isNotEmpty())

            assertEquals(GeriAlmaDurumu.GERI_ALINDI, k.motor.geriAl(id, zorla = false, simdiMs = simdi).durum)
            assertTrue("mezar taşı", c.kayit(id)?.kayit?.silindi != false)
            // Kulis geçmişi silindi (kararlar ve eklenenler yok): çekirdeğin eş kuralı yine engeller; fiş de doğmaz.
            val yeni = Kurulum(c)
            assertTrue(yeni.oku(KESIN).isEmpty())
            assertTrue(yeni.d.fisler(simdi).isEmpty())
        }
    }

    /**
     * Kabul örneği gerçek çekirdekle (kullanıcı kararı 2026-12-04): kimse bir şey seçmeden, birebirde karşı tarafın
     * "yarın 9da iş var"ı yarın 09:00'a onaylı `bildirim` kaydı olur, "Plana ekledim" satırı gelir, geri alınır;
     * "yarın 9da görüşme var" kayıt doğurmaz, iki seçenekli fiş olur.
     */
    @Test
    fun bildirilenOlayVarsayilanKipteEklenirGeriAlinir() {
        ac("bildirim.sqlite3").use { c ->
            val k = Kurulum(c, sec = null)
            assertEquals(OtomatikHal.ACIK, k.oto.hal())
            val ogle = java.time.LocalDate.now(dilim).atTime(14, 0)
            val ms = ogle.atZone(dilim).toInstant().toEpochMilli()
            fun oku(metin: String, kim: String): List<String> {
                val b = k.d.baglam(ms, dilim)
                val l = b.takipci.isle(Konusma("k_$kim", "Kurgu $kim", false), Ileti(metin, Instant.ofEpochMilli(ms), GonderenTuru.KARSI))
                return k.motor.isle(b, PlanOkumasi(l.map { PlanAdayi("com.ornek.mesaj", it) }), ms)
            }
            val id = oku("yarın 9da iş var", "1").single()
            val kayit = c.kayit(id)!!.kayit
            assertEquals(KaynakYolu.BILDIRIM, kayit.kaynak.yol)
            assertFalse("onaylı doğar", kayit.taslak)
            val z = kayit.zaman as AjandaZamani.An
            assertEquals(ogle.toLocalDate().plusDays(1).toString() to "09:00", z.tarih to z.saat)
            assertTrue(k.bil.satirlar.getValue(id).endsWith("09:00 · ${kayit.baslik}"))
            assertEquals(GeriAlmaDurumu.GERI_ALINDI, k.motor.geriAl(id, zorla = false, simdiMs = ms + 60_000).durum)
            assertTrue("mezar taşı", c.kayit(id)?.kayit?.silindi != false)

            assertTrue(oku("yarın 9da görüşme var", "2").isEmpty())
            val f = k.d.fisler(ms).single()
            assertTrue(f.bildirim && !f.kesin && f.secenekler.size == 2)
        }
    }

    @Test
    fun bagliKipteYetenekliServisteEklenirYeteneksizdeFisKalir() {
        ac("yetenekli.sqlite3").use { c ->
            bagla(c, SahteSoket(), "\"bildirim_yolu\"")
            assertEquals(BildirimKipi.EKLE, c.bildirimKipi())
            val k = Kurulum(c)
            val id = k.oku(KESIN).single()
            assertEquals(KaynakYolu.BILDIRIM, c.kayit(id)!!.kayit.kaynak.yol)
        }
        ac("yeteneksiz.sqlite3").use { c ->
            bagla(c, SahteSoket(), "")
            assertEquals(BildirimKipi.FIS, c.bildirimKipi())
            val k = Kurulum(c)
            assertTrue(k.oku(KESIN).isEmpty())
            assertTrue(k.d.fisler(simdi).single().kesin)
        }
    }

    @Test
    fun kuyruktakiEklemeEskiServiseVarincaFiseDoner() {
        ac("ret.sqlite3").use { c ->
            val nesil = bagla(c, SahteSoket(), "\"bildirim_yolu\"")
            c.baglantiKapandi(nesil, null)
            assertEquals("bilinen son yetenek korunur", BildirimKipi.EKLE, c.bildirimKipi())
            val k = Kurulum(c)
            val id = k.oku(KESIN).single()
            // Servis eski sürüme döndü: yeniden bağlanınca kuyruktaki bildirim eklemesi ret listesine düşer.
            bagla(c, SahteSoket(), "", eslestir = false)
            assertTrue(c.retListesi().toString(), c.retListesi().any { it.kayitId == id && it.kural == "bildirim_yolu" })
            assertEquals(1, k.motor.retleriFiseCevir(simdi))
            assertTrue(c.retListesi().isEmpty())
            val f = k.d.fisler(simdi).single()
            assertTrue(f.kesin)
            assertEquals("Kurgu 1 ile kahve", f.baslik)
            assertTrue(k.oto.eklenenler(simdi).isEmpty())
        }
    }

    private companion object {
        const val KESIN = "tamam yarın 15:00'te kahve, görüşürüz"
    }
}
