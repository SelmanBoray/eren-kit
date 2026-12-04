package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.BildirimGunu
import dev.eren.ajanda.gozlem.BildirimSayisi
import dev.eren.ajanda.gozlem.Kaynak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * `konusma` maddeleri (EZBER.md §2.2): eşiklerin her sınırı, boşluklu ve kısmi kapsamlı pencere, adı bilinmeyen konuşma,
 * eşitlik, bugünün sayılmaması, cümleler ve motor üstünden ortak koşul. Uydurma kimlik ve adlar.
 */
class KonusmaUreticiTest {
    private val u = KonusmaUretici

    /** 5 Ocak 2026 Pazartesi'den 20 gün; son gün (24 Ocak) değerlendirilir. */
    private val son: LocalDate = PZT.plusDays(19)

    private fun gun(t: LocalDate, kapsam: Double = 1.0, vararg k: EzberKonusma, tamamlandi: Boolean = true) =
        ezberGunu(t, tamamlandi = tamamlandi, kapsam = TAM + (Kaynak.BILDIRIM to kapsam)).copy(konusmalar = k.toList())

    /** Penceredeki her güne aynı sayılar: [gunluk] kimlik -> günlük sayı. */
    private fun gunler(gunluk: Map<String, Int>, adlar: Map<String, String?> = gunluk.keys.associateWith { "Ad $it" }, kapsam: (LocalDate) -> Double? = { 1.0 }): List<EzberGunu> =
        (0 until 20).mapNotNull { i ->
            val t = PZT.plusDays(i.toLong())
            val oran = kapsam(t) ?: return@mapNotNull null
            gun(t, oran, *gunluk.map { (k, n) -> EzberKonusma(k, adlar[k], n) }.toTypedArray())
        }

    private fun calistir(g: List<EzberGunu>, asOf: LocalDate = son) = u.uret(g, asOf) { null }

    @Test
    fun enCokTamPenceredeVeAcikFarkla() {
        val t = calistir(gunler(mapOf("k_a" to 3, "k_b" to 2, "k_c" to 1)))
        assertEquals(listOf("konusma:k_a", "konusma:k_b", "konusma:k_c"), t.map { it.anahtar })
        assertEquals(listOf("21", "14", "7"), t.map { it.degerler["n"] })
        assertEquals(listOf("1", "0", "0"), t.map { it.degerler["enCok"] })
        assertEquals("Son yedi günde en çok bildirim “Ad k_a” konuşmasından geldi: 21.", u.cumle(t[0], gecmis = false))
        assertEquals("Son yedi günde “Ad k_b” konuşmasından 14 bildirim geldi.", u.cumle(t[1], gecmis = false))
        assertTrue(t.all { it.kaynak == Kaynak.BILDIRIM && it.tur == MaddeTuru.KONUSMA })
        assertEquals(Dayanak(7, 7, DayanakBirimi.GUN, son.minusDays(6), son), t[0].dayanak)
    }

    @Test
    fun enAzBesBildirim() {
        // Haftada 4 (eşiğin altı) ve 5 (eşikte): yalnız ikincisi madde olur.
        val g = gunler(emptyMap()).mapIndexed { i, d ->
            val gunIndeksi = i - 13 // pencere: 13..19
            val k = buildList {
                if (gunIndeksi in 0..3) add(EzberKonusma("k_dort", "Dört", 1))
                if (gunIndeksi in 0..4) add(EzberKonusma("k_bes", "Beş", 1))
            }
            d.copy(konusmalar = k)
        }
        val t = calistir(g)
        assertEquals(listOf("konusma:k_bes"), t.map { it.anahtar })
        assertEquals("5", t.single().degerler["n"])
        assertEquals(5, t.single().dayanak.tutan)
        assertEquals(listOf(true, true, true, true, true, false, false), t.single().cetele)
    }

    @Test
    fun yalnizIlkUcVeAdsizKonusmaYerTutar() {
        val t = calistir(gunler(mapOf("k_a" to 9, "k_adsiz" to 8, "k_b" to 7, "k_c" to 6), adlar = mapOf("k_a" to "A", "k_adsiz" to null, "k_b" to "B", "k_c" to "C")))
        // Adı bilinmeyen ikinci sırayı tutar; dördüncü (k_c) ilk üçe girmez.
        assertEquals(listOf("konusma:k_a", "konusma:k_b"), t.map { it.anahtar })
        assertEquals("1", t[0].degerler["enCok"])
    }

    @Test
    fun adsizIlkseKimseEnCokDegil() {
        val t = calistir(gunler(mapOf("k_adsiz" to 9, "k_b" to 7), adlar = mapOf("k_adsiz" to null, "k_b" to "B")))
        assertEquals(listOf("konusma:k_b"), t.map { it.anahtar })
        assertEquals("0", t.single().degerler["enCok"])
    }

    @Test
    fun esitlikteEnCokSoylenmez() {
        val t = calistir(gunler(mapOf("k_a" to 2, "k_b" to 2)))
        assertEquals(listOf("0", "0"), t.map { it.degerler["enCok"] })
    }

    @Test
    fun kismiKapsamdaEnAzDer() {
        // Bir gün dinleyici saatlerce bağlı değildi (%85: gözlenmiş, ama tam değil).
        val t = calistir(gunler(mapOf("k_a" to 3, "k_b" to 1)) { d -> if (d == son.minusDays(2)) 0.85 else 1.0 })
        assertEquals("0", t[0].degerler["enCok"])
        assertEquals("0", t[0].degerler["tam"])
        assertEquals("Son yedi günde “Ad k_a” konuşmasından en az 21 bildirim geldi.", u.cumle(t[0], gecmis = false))
    }

    @Test
    fun bosluklaGunEksikseEnAzVeSayiYalnizGorulenden() {
        // İki gün hiç gözlenmedi (gün yok): 5 gözlenmiş gün eşikte.
        val t = calistir(gunler(mapOf("k_a" to 3)) { d -> if (d == son.minusDays(1) || d == son.minusDays(4)) null else 1.0 })
        assertEquals("15", t.single().degerler["n"])
        assertEquals("0", t.single().degerler["tam"])
        assertEquals(5, t.single().dayanak.gozlenen)
    }

    @Test
    fun azGozlenenPenceredeMaddeYok() {
        // Üç gün %50 kapsamlı: 4 gözlenmiş gün, eşiğin (5) altında. Kısmi günlerin sayısı yine de gerçektir ama söylenmez.
        val t = calistir(gunler(mapOf("k_a" to 9)) { d -> if (d.isAfter(son.minusDays(3))) 0.5 else 1.0 })
        assertTrue(t.isEmpty())
    }

    @Test
    fun kismiGununSayisiAltSinirOlarakGirer() {
        // %50 kapsamlı tek gün: gözlenmiş sayılmaz ama o gün gelenler toplama girer.
        val t = calistir(gunler(mapOf("k_a" to 2)) { d -> if (d == son) 0.5 else 1.0 })
        assertEquals("14", t.single().degerler["n"])
        assertEquals(6, t.single().dayanak.gozlenen)
    }

    @Test
    fun bugunSayilmaz() {
        val g = gunler(mapOf("k_a" to 1)).dropLast(1) + gun(son, 1.0, EzberKonusma("k_a", "Ad k_a", 100), tamamlandi = false)
        val t = calistir(g)
        // Pencere dünde biter: son yedi biten gün, günde 1.
        assertEquals("7", t.single().degerler["n"])
        assertEquals(son.minusDays(1), t.single().dayanak.sonGun)
        assertEquals("1", t.single().degerler["tam"])
    }

    @Test
    fun unutulanKonusmaninEskiKanitiGirmez() {
        val t = u.uret(gunler(mapOf("k_a" to 3)), son) { a -> if (a == "konusma:k_a") son.minusDays(1) else null }
        // Yalnız iki gün (6+... değil): 2 × 3 = 6 bildirim.
        assertEquals("6", t.single().degerler["n"])
    }

    @Test
    fun gecmisCumleTarihle() {
        val t = calistir(gunler(mapOf("k_a" to 3, "k_b" to 1)))
        assertEquals("18 Ocak–24 Ocak arasında en çok bildirim “Ad k_a” konuşmasından geldi: 21.", u.cumle(t[0], gecmis = true, bugun = son.plusDays(30)))
    }

    @Test
    fun cumlelerdeYasakSozYok() {
        val adlar = mapOf("k_a" to "Fazla Mesai", "k_b" to "B")
        val hepsi = calistir(gunler(mapOf("k_a" to 3, "k_b" to 1), adlar)) +
            calistir(gunler(mapOf("k_a" to 3, "k_b" to 1), adlar) { d -> if (d == son) 0.9 else 1.0 })
        for (t in hepsi) for (g in listOf(false, true)) {
            val c = u.cumle(t, g, son.plusDays(40))
            assertNull(c, EzberSesi.yasakliSozVar(c))
            assertTrue(c, "konuştunuz" !in c && "kişi" !in c)
        }
    }

    // ---- girdi -----------------------------------------------------------------------------------------------------------

    @Test
    fun bildirimGunuYoksaGirdiAyniNesne() {
        val g = gunler(emptyMap())
        assertSame(g, KonusmaGirdisi.ekle(g, emptyList(), mapOf("k_a" to "A")))
    }

    @Test
    fun girdiKapsamiVeEksikGunuEkler() {
        val kulis = listOf(ezberGunu(PZT, kapsam = mapOf(Kaynak.EKRAN to 1.0)))
        val b = listOf(
            BildirimGunu(PZT, true, 0.5, listOf(BildirimSayisi("ornek.mesaj", "k_a", 2), BildirimSayisi("ornek.sohbet", "k_a", 1), BildirimSayisi("ornek.haber", null, 9))),
            BildirimGunu(PZT.plusDays(1), false, 1.0, emptyList()),
        )
        val g = KonusmaGirdisi.ekle(kulis, b, mapOf("k_a" to "A"))
        assertEquals(listOf(PZT, PZT.plusDays(1)), g.map { it.tarih })
        assertEquals(mapOf(Kaynak.EKRAN to 1.0, Kaynak.BILDIRIM to 0.5), g[0].kapsam)
        assertEquals(listOf(EzberKonusma("k_a", "A", 3)), g[0].konusmalar)
        assertEquals(mapOf(Kaynak.BILDIRIM to 1.0), g[1].kapsam)
        assertEquals(false, g[1].tamamlandi)
    }

    // ---- motor üstünden ----------------------------------------------------------------------------------------------------

    private fun yalnizBildirim(n: Int) = ezberGunleri(n) { t, _ ->
        ezberGunu(t, kapsam = mapOf(Kaynak.BILDIRIM to 1.0), medyaAdsizDk = null).copy(konusmalar = listOf(EzberKonusma("k_a", "Ad k_a", 2)))
    }

    @Test
    fun ortakKosulOnDortGun() {
        val k = EzberKurgusu(yalnizBildirim(14))
        k.gun(PZT.plusDays(13))
        k.motor.hesapla()
        assertNull("13 biten gün: ortak koşul tutmaz", k.madde("konusma:k_a"))
        k.gun(PZT.plusDays(14))
        k.gunler = yalnizBildirim(15)
        k.motor.hesapla()
        val m = k.madde("konusma:k_a")!!
        assertEquals(Kaynak.BILDIRIM, m.kaynak)
        assertEquals("Ad k_a", m.nesneAdi)
        assertEquals("Son yedi günde en çok bildirim “Ad k_a” konuşmasından geldi: 14.", m.cumle)
    }

    @Test
    fun kaynakSilinceMaddeDuser() {
        val k = EzberKurgusu(yalnizBildirim(20))
        k.gun(PZT.plusDays(19))
        k.motor.hesapla()
        assertTrue(k.madde("konusma:k_a") != null)
        k.gunler = emptyList()
        k.kaynakBasi = emptyMap()
        k.motor.kaynakSilindi(Kaynak.BILDIRIM)
        assertNull(k.madde("konusma:k_a"))
    }
}
