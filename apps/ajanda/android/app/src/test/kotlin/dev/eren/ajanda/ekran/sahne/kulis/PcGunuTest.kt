package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.ekran.sahne.kulis.PcGunOrnekleri.Tur
import dev.eren.ajanda.ekran.sahne.kulis.halka.DokumTuru
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMetni
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaPc
import dev.eren.ajanda.ekran.sahne.kulis.halka.PC_PAKET_ONEKI
import dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroHesap
import dev.eren.ajanda.ekran.sahne.kulis.kadro.KadroMetni
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanHesap
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanOrnekleri
import dev.eren.ajanda.ekran.sahne.kulis.kocan.KocanTuru
import dev.eren.ajanda.gozlem.PcHalTuru
import dev.eren.ajanda.gozlem.PcAni
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bilgisayarlı Kulis (KULIS-KAYNAKLAR.md §7.1–§7.5; ekranda "bilgisayar", D6): halkanın bilgisayar izi, okuması,
 * dökümü ve TalkBack özeti; koçan; kadro; hikâye. Bilinmeyen bilinmiyor kalır; ekrana giden hiçbir metinde "PC" yok.
 */
class PcGunuTest {
    private val pcSozcugu = Regex("(?<![\\p{L}\\p{N}_])PC(?![\\p{L}\\p{N}_])")

    private fun halka(tur: Tur): HalkaGunu = HalkaEsleyici.esle(PcGunOrnekleri.motor(tur).gun())

    private fun dk(saat: String): Int = java.time.LocalTime.parse(saat).toSecondOfDay() / 60

    @Test
    fun doluGundeIzOkumaVeDokum() {
        val g = halka(Tur.DOLU)
        val pc = assertNotNull(g.pc).let { g.pc!! }
        assertTrue(pc.dilimler.isNotEmpty())
        assertTrue(pc.dilimler.all { it.paket!!.startsWith(PC_PAKET_ONEKI) })
        // Gözlem dün başladı: bugün 09:30'a dek bilgisayar bilinmiyor (oluk yok), "kapalı" değil.
        assertTrue(pc.bilinmeyen.any { it.icerir(dk("08:00").toDouble()) })
        assertTrue(pc.bilinen.none { it.icerir(dk("08:00").toDouble()) })
        assertEquals("Bilgisayar bu aralıkta görünmüyor", pc.an(dk("08:00") + 0.5)!!.metin)
        assertEquals(PcHalTuru.KILITLI, pc.an(dk("12:45") + 0.5)!!.hal)

        val onBir = HalkaMetni.okuma(g, dk("11:00"))
        assertTrue(onBir.toString(), (onBir.satir + " " + onBir.ek).contains("Bilgisayarda Editör"))
        val sekiz = HalkaMetni.okuma(g, dk("08:00"))
        assertTrue(sekiz.toString(), sekiz.ek.orEmpty().contains("Bilgisayar bu aralıkta görünmüyor"))
        assertFalse(sekiz.toString(), sekiz.ek.orEmpty().contains("kapalı"))
        assertTrue(sekiz.erisim, sekiz.erisim.contains("bilgisayar bu aralıkta görünmüyor"))

        val dokum = HalkaMetni.dokum(g)
        assertTrue(dokum.any { it.tur == DokumTuru.PC && it.metin.startsWith("Bilgisayar, Editör, Oku ve üret") })
        assertTrue(dokum.any { it.tur == DokumTuru.PC_YOK && it.metin == HalkaPc.BILINMIYOR })
        assertTrue(HalkaMetni.ozet(g), HalkaMetni.ozet(g).contains("bilgisayarda "))
    }

    @Test
    fun ikiCihazTekSatirSaatUyusmuyorsaYanYanaYazilmaz() {
        val g = halka(Tur.DOLU)
        val ortak = (0 until g.ustDk).firstOrNull { m ->
            val x = m + 0.5
            g.pc!!.dilimler.any { x >= it.basDk && x < it.bitDk } && g.ekran.any { x >= it.basDk && x < it.bitDk && it.uygulama != null }
        }
        assertNotNull("örnek günde telefonun ve bilgisayarın birlikte kullanıldığı bir dakika olmalı", ortak)
        val okuma = HalkaMetni.okuma(g, ortak!!)
        assertTrue(okuma.satir, okuma.satir.startsWith("Bilgisayarda ") && okuma.satir.contains("; telefonda "))

        val u = halka(Tur.SAAT_UYUSMUYOR)
        assertTrue(u.pc!!.saatUyusmuyor)
        (0 until u.ustDk).forEach { m -> assertFalse(HalkaMetni.okuma(u, m).satir.contains("; telefonda ")) }
    }

    @Test
    fun bilinmeyenGunHicbirAniUydurmaz() {
        val g = halka(Tur.BILINMIYOR)
        val pc = g.pc!!
        // 00:00–16:00 ve 19:00–şimdi bilinmiyor; bilinen tek dönem 16:00–19:00.
        assertEquals(1, pc.bilinen.size)
        assertTrue(pc.bilinmeyen.any { it.icerir(dk("10:00").toDouble()) })
        assertTrue(pc.bilinmeyen.any { it.icerir(dk("20:00").toDouble()) })
        assertTrue(pc.an(dk("20:00") + 0.5)!!.bilinmiyor)
        // Dökümde "kapalı" denmez; "görünmüyor" satırları var.
        val dokum = HalkaMetni.dokum(g)
        assertEquals(2, dokum.count { it.tur == DokumTuru.PC_YOK })
        assertTrue(dokum.none { it.metin.contains("Bilgisayar kapalı") })
    }

    @Test
    fun gozlemdenOnceHalkaVeKoçanEskisiGibi() {
        val sayfalar = PcGunOrnekleri.sayfalar(Tur.DOLU)
        val evvelsi = sayfalar.gunler.first { it.tarih == PcGunOrnekleri.bugun.minusDays(2) }
        assertNull(HalkaEsleyici.esle(evvelsi.gorunum).pc)
        assertTrue(KocanHesap.kocanlar(evvelsi, sayfalar).none { it.tur == KocanTuru.PC })
        assertTrue(evvelsi.kadro.none { it.paket.startsWith(PC_PAKET_ONEKI) })
    }

    @Test
    fun kocanVeKadro() {
        val sayfalar = PcGunOrnekleri.sayfalar(Tur.DOLU)
        val k = KocanHesap.kocanlar(sayfalar.bugun, sayfalar)
        assertEquals(5, k.size)
        val pc = k.last()
        assertEquals(KocanTuru.PC, pc.tur)
        assertEquals("bilgisayar başında", pc.ad)
        assertNotNull(pc.deger)
        assertTrue(pc.fark.orEmpty(), pc.fark.orEmpty().startsWith("en çok Editör: "))
        assertTrue(pc.okunus, pc.okunus.startsWith("Bilgisayar başında, "))

        val oyuncular = KadroHesap.diz(sayfalar.bugun.kadro)
        val editor = oyuncular.first { it.paket == PC_PAKET_ONEKI + "editor.exe" }
        assertEquals(KadroMetni.BILGISAYAR, editor.cihaz)
        assertTrue(KadroMetni.cihazliOkunus(editor).endsWith(", bilgisayarda."))
        assertTrue(oyuncular.filter { !it.paket.startsWith(PC_PAKET_ONEKI) }.all { it.cihaz == null })
        assertTrue(sayfalar.bugun.gorunum.anlati.paragraflar.joinToString(" ").contains("bilgisayar"))
    }

    /** Kullanıcı metni kuralı (D6) motorun ekrana giden metinlerinde de: hikâye, okuma, döküm, özet, koçan, kadro. */
    @Test
    fun ekranaGidenHicbirMetindePcYok() {
        val bulunan = mutableListOf<String>()
        fun bak(nerede: String, metin: String?) {
            if (metin != null && pcSozcugu.containsMatchIn(metin)) bulunan += "$nerede: $metin"
        }
        Tur.entries.forEach { tur ->
            val sayfalar = PcGunOrnekleri.sayfalar(tur)
            sayfalar.gunler.forEach { gun ->
                val a = gun.gorunum.anlati
                bak("$tur ${gun.tarih} hikâye başlığı", a.baslik)
                a.paragraflar.forEach { bak("$tur ${gun.tarih} hikâye", it) }
                bak("$tur ${gun.tarih} baş", gun.baslik)
                val g = HalkaEsleyici.esle(gun.gorunum)
                (0 until g.uzunlukDk step 5).forEach { m ->
                    val o = HalkaMetni.okuma(g, m)
                    bak("$tur okuma", o.satir); bak("$tur okuma eki", o.ek); bak("$tur okuma erişim", o.erisim)
                }
                HalkaMetni.dokum(g).forEach { bak("$tur döküm", it.metin); bak("$tur döküm erişim", it.erisim) }
                bak("$tur özet", HalkaMetni.ozet(g))
                KocanHesap.kocanlar(gun, sayfalar).forEach { bak("$tur koçan", "${it.ad} ${it.fark} ${it.okunus}") }
                KadroHesap.diz(gun.kadro).forEach { bak("$tur kadro", KadroMetni.cihazliOkunus(it) + " " + it.cihaz) }
            }
        }
        PcHalTuru.entries.forEach { bak("hâl", PcAni(null, it, false).metin) }
        bak("bilinmiyor", HalkaPc.BILINMIYOR)
        bak("lejant", HalkaMetni.LEJANT_CIHAZLAR)
        assertTrue("\"PC\" geçen ekran metinleri:\n" + bulunan.joinToString("\n"), bulunan.isEmpty())
    }
}
