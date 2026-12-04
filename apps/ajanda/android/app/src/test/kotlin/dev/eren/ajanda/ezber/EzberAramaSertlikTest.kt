package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * İnceleme bulgularının regresyon testleri (`ilgi.arama`, `ilgi.site`; EZBER.md §2.2, §2.5, §3.4, §5.2):
 * - "Yanlış" işareti (sözcüğün tuzsuz özeti) sözcüğü taşıyan son aramadan uzun yaşamaz ve süresi dolunca hesap
 *   beklenmeden diskten gider; ömrü dolan hassas madde de öyle.
 * - Gizli sözcükler sayfada alfabe sırasıyla dizilmez (sıra sözcük hakkında bilgi vermesin); satır kimliği tuzludur.
 * - `toString` hiçbir ara türde sözcüğü yazmaz; telefondan çıkabilecek madde listesinde hassas madde yoktur.
 * - Siteler okunurken kaydı olmayan gün "tam gözlendi" sayılmaz (anahtar arada kapanmış olabilir).
 * - Sözcük ayırıcı: boşluksuz yazılarda bütün sorgu ve karışık yazılı (benzer harfli) dizgi sözcük sayılmaz.
 */
class EzberAramaSertlikTest {
    private val ISARET = "qzxsertlik"
    private val anahtar = IlgiAramaUretici.anahtar(ISARET)

    /** Sözcük yalnız 34. güne dek, çift günlerde iki aramada; pencerenin sonu (38. gün) ondan sonradır. */
    private fun kurgu(): EzberKurgusu {
        val k = EzberKurgusu(
            gunler = ezberGunleri(40) { t, i ->
                val g = pcGunu(t, i, ilkDokunus = 450, sozcuk = "kek")
                val s = g.aramalar!!.sozcukler.toMutableMap()
                if (i % 2 == 0 && i <= 34) s[ISARET] = 2
                g.copy(aramalar = EzberAramalari(3, s))
            },
        )
        k.gun(PZT.plusDays(39))
        k.motor.hesapla()
        return k
    }

    @Test
    fun yanlisIsaretiSozcugunSonAramasindanUzunYasamaz() {
        val k = kurgu()
        val m = k.madde(anahtar)!!
        assertEquals(PZT.plusDays(38), m.dayanak.sonGun)
        val satir = k.depo.tablo(EzberMotoru.SON)[anahtar].orEmpty()
        assertTrue(satir.replace(ISARET, "*"), "${IlgiAramaUretici.SON_GORULME}\t${PZT.plusDays(34)}" in satir)
        k.motor.yanlis(anahtar)
        assertTrue(EzberMotoru.ozet(anahtar) in k.depo.tablo(EzberMotoru.ISARET))
        // Sözcüğü taşıyan son arama 34. günün; 90 gün sonra telefonda yoktur. İşaret de hesap beklenmeden gider.
        k.gun(PZT.plusDays(34 + EzberHesabi.HASSAS_OMUR_GUN))
        k.motor.durum()
        val isaret = k.depo.tablo(EzberMotoru.ISARET)
        assertFalse("$isaret ${k.simdi.toInstant().toEpochMilli()}", EzberMotoru.ozet(anahtar) in isaret)
    }

    @Test
    fun omruDolanHassasMaddeHesapBeklemedenDiskenGider() {
        val k = kurgu()
        val basGun = k.madde(anahtar)!!.dayanak.basGun
        k.gun(basGun.plusDays(EzberHesabi.HASSAS_OMUR_GUN))
        k.motor.durum()
        assertFalse(anahtar in k.depo.tablo(EzberMotoru.SON))
        assertFalse(anahtar in k.depo.tablo(EzberMotoru.ILK))
        assertNotNull("site kalır", k.madde(IlgiSiteUretici.anahtar("example.com")))
    }

    @Test
    fun gizliSozcuklerAlfabeyleDizilmezSatirKimligiTuzlu() {
        val k = EzberKurgusu(
            gunler = ezberGunleri(40) { t, i ->
                ezberGunu(t, ilkDokunus = 450).copy(aramalar = EzberAramalari(4, mapOf("zeytin" to 3, "armut" to 1, "incir" to 2)))
            },
        )
        k.gun(PZT.plusDays(39))
        k.motor.hesapla()
        val sira = k.motor.durum().maddeler.filter { it.tur == MaddeTuru.ILGI_ARAMA }.map { it.anahtar.substringAfter(':') }
        assertEquals(listOf("zeytin", "incir", "armut"), sira)
        val m = k.madde(IlgiAramaUretici.anahtar("armut"))!!
        assertNotEquals("h:" + EzberMotoru.ozet(m.anahtar).take(16), m.satirKimligi)
        assertTrue(m.satirKimligi.startsWith("h:"))
    }

    @Test
    fun araTurlerSozcuguYazmazVeDisariCikanListedeYok() {
        val k = kurgu()
        val t = IlgiAramaUretici.uret(k.gunler, PZT.plusDays(38)) { null }.single { it.anahtar == anahtar }
        assertFalse(t.toString(), ISARET in t.toString())
        val u = k.motor.unutOnizle(anahtar)
        assertFalse(u.toString(), ISARET in u.toString())
        val d = k.motor.durum()
        assertTrue(d.maddeler.any { it.anahtar == anahtar })
        val disari = d.telefondanCikabilir()
        assertTrue(disari.isNotEmpty())
        assertTrue(disari.none { it.tur.hassas || ISARET in it.toString() || ISARET in it.cumle })
    }

    @Test
    fun kaydiOlmayanGunTamGozlenmisSayilmaz() {
        // Siteler 28 gün okunur görünüyor (bilgisayar kullanımı tam) ama 10-12. günlerde hiç kayıt yok: anahtar o
        // arada kapalı olabilir. Sayı alt sınırdır: "en az".
        val gunler = ezberGunleri(30) { t, _ -> ezberGunu(t, kapsam = TAM - Kaynak.PC) }
        val d = { i: Int -> PZT.plusDays(i.toLong()) }
        val siteler = (0..29).filter { it !in 10..12 }.map { PcSiteKaydi(d(it), "example.com", 1) }
        val pc = gunler.associate { it.tarih to 1.0 }
        val g = PcIlgiGirdisi.ekle(gunler, siteler, emptyList(), pc, acik = true, bugun = d(29), aramaBasi = d(0))
        assertTrue(g[11].kapsam[Kaynak.PC]!! < EzberHesabi.TAM_KAPSAM)
        assertEquals(1.0, g[13].kapsam[Kaynak.PC]!!, 0.0)
        val t = IlgiSiteUretici.uret(g, d(29)) { null }.single()
        assertTrue(IlgiSiteUretici.cumle(t, false), "en az" in IlgiSiteUretici.cumle(t, false))
    }

    @Test
    fun bosluksuzVeKarisikYaziSozcukSayilmaz() {
        // Boşluksuz yazıda dizgi bütün sorgudur; Kiril "а" taşıyan Latin görünüşlü dizgi başka bir sözcüğün taklidi.
        assertEquals(setOf("tarif"), AramaSozcukleri.sozcukler("東京の天気予報 tarif"))
        assertEquals(setOf("kek"), AramaSozcukleri.sozcukler("exаmple kek"))
        assertEquals(setOf("москва", "kek"), AramaSozcukleri.sozcukler("Москва kek"))
        // Görünmez karakter "www." önekini saklamaz.
        assertEquals("example.com", AramaSozcukleri.alan("​www.example.com"))
        assertEquals(LocalDate.of(2026, 1, 5), PZT)
    }
}
