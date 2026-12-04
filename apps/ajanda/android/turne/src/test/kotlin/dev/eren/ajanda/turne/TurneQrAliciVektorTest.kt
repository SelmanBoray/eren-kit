package dev.eren.ajanda.turne

import dev.eren.ajanda.turne.TurneVektor.jdeger
import dev.eren.ajanda.turne.TurneVektor.liste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

/** `turne-qr.json` (katılanın QR okuması) ve `turne-alici.json` (alıcı durum makinesi). */
@Suppress("UNCHECKED_CAST")
class TurneQrAliciVektorTest {

    @Test
    fun qrOrnekleri() {
        val q = TurneVektor.dosya("turne-qr.json")
        val b = q["baglam"] as Map<String, Any?>
        val l = liste(q, "ornekler")
        var gecen = 0
        for (o in l) {
            val ad = o["ad"] as String
            val r = Tanisma.qrOku(o["ham"] as String, b["simdi_ms"] as Long, b["kendi_bag_id"] as String, b["kendi_pc_parmak_izi"] as String)
            if (o["gecerli"] == true) {
                assertTrue("$ad: geçerli olmalı ($r)", r is QrSonucu.Gecerli)
                r as QrSonucu.Gecerli
                assertEquals(ad, o["tanitan_bag_id"], r.tanitan.bagId)
                assertEquals(ad, o["tid"], r.tid)
            } else {
                assertEquals(ad, o["kod"], (r as? QrSonucu.Hata)?.kod?.kod)
            }
            gecen++
        }
        assertEquals(27, l.size)
        assertEquals(27, gecen)
    }

    @Test
    fun qrUretimiSinirlari() {
        val telefon = TurneVektor.kimlik("telefon")
        val pc = "dd4643309fb6860270e48c8aaffdbe8c"
        val simdi = 1_796_288_400_000L
        val qr = Tanisma.qrUret(telefon.kart, pc, simdi, SecureRandom())
        assertEquals(simdi + Turne.TANISMA_MS, qr.bekleyen.son)
        assertTrue(!qr.toString().contains(Kodlama.base64Yaz(qr.bekleyen.sir())) && !qr.bekleyen.toString().contains(Kodlama.base64Yaz(qr.bekleyen.sir())))
        // 40 UTF-16 birimlik en uzun etiketle de 1 200 baytın altında kalır (emoji: 80 UTF-8 baytı).
        val uzun = Kart.kur(telefon.imza, telefon.kutu.kutuAcik(), Platform.ANDROID, simdi, "😀".repeat(20))
        assertTrue(Kodlama.utf8(Tanisma.qrUret(uzun, pc, simdi, SecureRandom()).metin).size <= Turne.QR_BAYT)
    }

    private fun durumOku(d: Map<String, Any?>): AliciDurumu {
        val a = AliciDurumu()
        for ((gonderen, g0) in d) {
            val g = g0 as Map<String, Any?>
            val dizin = g["dizin"] as Map<String, Any?>
            val sem = g["semalar"] as Map<String, Any?>
            a.gonderenler[gonderen] = GonderenDurumu(
                GonderenDurumu.Durum.entries.first { it.kod == g["durum"] },
                g["tid"] as String?,
                g["taban"] as Long,
                dizin["sira"] as Long,
                (dizin["yuvalar"] as Map<String, Long>).toMutableMap(),
                (g["son_sira"] as Map<String, Long>).toMutableMap(),
                (g["gorunumler"] as Map<String, Long>).toMutableMap(),
                sem["sira"] as Long,
                sem["liste"] as List<String>,
            )
        }
        return a
    }

    private fun durumYaz(a: AliciDurumu): Map<String, Any?> = a.gonderenler.toSortedMap().mapValues { (_, g) ->
        val m = linkedMapOf<String, Any?>("durum" to g.durum.kod)
        g.tid?.let { m["tid"] = it }
        m["taban"] = g.taban
        m["dizin"] = mapOf("sira" to g.dizinSira, "yuvalar" to g.dizinYuvalari.toSortedMap())
        m["son_sira"] = g.sonSira.toSortedMap()
        m["gorunumler"] = g.gorunumler.toSortedMap()
        m["semalar"] = mapOf("sira" to g.semalarSira, "liste" to g.semalar)
        m
    }

    @Test
    fun aliciSenaryolari() {
        val l = liste(TurneVektor.dosya("turne-alici.json"), "senaryolar")
        var adim = 0
        for (s in l) {
            val ad = s["ad"] as String
            val a = durumOku(s["baslangic"] as Map<String, Any?>)
            for ((i, st) in (s["adimlar"] as List<Map<String, Any?>>).withIndex()) {
                val ic = Icerik.coz(jdeger(st["icerik"]))
                assertTrue("$ad #$i: içerik şemadan geçmeli", ic != null)
                assertEquals("$ad #$i", st["sonuc"], a.uygula(st["gonderen"] as String, ic!!).kod)
                adim++
            }
            assertEquals(ad, s["son_durum"], durumYaz(a))
        }
        assertEquals(15, l.size)
        assertEquals(63, adim)
    }
}
