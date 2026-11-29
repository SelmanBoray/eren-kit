package dev.eren.ajanda.gozlem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** İçgörüler: az veriyle iddia yok, belirgin örüntü bulunur, örüntüsüz veride hiçbir şey söylenmez. */
class IcgoruTest {
    private val ilk = LocalDate.of(2026, 2, 1)

    @Test
    fun azVeriyleOgreniyor() {
        val d = Icgoruler.hesapla((0..9).map { ozet(ilk.plusDays(it.toLong()), ilkElAlma = "07:00", bitenIs = 3) })
        val o = d.ogreniyor!!
        assertEquals(10, o.eldekiGun)
        assertEquals(4, o.kalanGun)
        assertTrue(d.icgoruler.isEmpty())
        assertEquals("Suflör ezberliyor: 10 günlük veri var, ilk notlar için dört gün daha gerekiyor.", d.metin)
        assertEquals(10, d.adaylar.first { it.anahtar == "ilk_el_alma__biten" }.eldekiGun)
        // Bitmemiş gün sayılmaz.
        val bugunlu = (0..13).map { ozet(ilk.plusDays(it.toLong()), tamamlandi = it < 13, bitenIs = 2) }
        assertEquals(13, Icgoruler.hesapla(bugunlu).ogreniyor!!.eldekiGun)
        assertEquals(0, Icgoruler.hesapla(emptyList()).ogreniyor!!.eldekiGun)
    }

    @Test
    fun belirginOruntuBulunur() {
        // Geç başlanan günlerde 5-6 iş, erken başlananlarda 1-2 iş (uydurma).
        val gunler = (0 until 30).map { i ->
            val gec = i % 2 == 0
            ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (gec) "08:${10 + i % 20}" else "06:${30 + i % 20}", bitenIs = if (gec) 5 + i % 3 % 2 else 1 + i % 3 % 2)
        }
        val d = Icgoruler.hesapla(gunler)
        assertNull(d.ogreniyor)
        val i = d.icgoruler.first { it.anahtar == "ilk_el_alma__biten" }
        assertTrue(i.yuksekOrtalama > i.dusukOrtalama + 3)
        assertEquals(15, i.yuksekGrup)
        assertEquals(15, i.dusukGrup)
        assertEquals(IcgoruGucu.GUCLU, i.guc)
        // §10.3: kısa, sayısız cümle; sayılar çubuklarda.
        assertEquals("Telefonu geç açtığın günlerde daha çok iş bitiyor.", i.metin)
        val k = i.karsilastirma!!
        assertEquals(IcgoruBirimi.IS, k.birim)
        assertEquals("Geç açılan günler", k.ust.etiket)
        assertEquals("Erken açılan günler", k.alt.etiket)
        assertEquals(i.yuksekOrtalama, k.ust.deger, 1e-9)
        assertEquals("${TurkceMetin.ondalik(i.yuksekOrtalama)} iş", k.ust.yazi)
        assertTrue(i.ayrinti!!, i.ayrinti!!.startsWith("Geç açılan günler ortalama 5,"))
        assertTrue(i.ayrinti!!, i.ayrinti!!.contains("; erken açılan günler 1,"))
        assertEquals("30 güne dayanıyor (15 geç, 15 erken başlayan gün).", i.dayanak)
        assertTrue(d.metin, d.metin.startsWith("Suflör 30 güne baktı; "))
        // Belirlenimci: aynı veri aynı sonucu verir.
        assertEquals(i, Icgoruler.hesapla(gunler).icgoruler.first { it.anahtar == "ilk_el_alma__biten" })
    }

    @Test
    fun oruntuYoksaSoylenmez() {
        val gunler = (0 until 30).map { i -> ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (i % 2 == 0) "08:30" else "06:45", bitenIs = 2 + i % 3, ekranDk = 100 + (i * 37) % 90) }
        val d = Icgoruler.hesapla(gunler)
        assertNull(d.ogreniyor)
        assertTrue(d.icgoruler.none { it.anahtar == "ilk_el_alma__biten" })
        if (d.icgoruler.isEmpty()) assertEquals("Suflör 30 güne baktı; şimdilik tesadüften ayrılan bir örüntü yok.", d.metin)
    }

    @Test
    fun grupKucukseSinanmaz() {
        // Medyanın üstünde yalnız 3 gün: aday sınanmaz.
        val gunler = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), ilkElAlma = if (i < 3) "09:00" else "07:00", bitenIs = if (i < 3) 9 else 1) }
        assertTrue(Icgoruler.hesapla(gunler).icgoruler.none { it.anahtar == "ilk_el_alma__biten" })
    }

    @Test
    fun ertesiGunKaymasi() {
        // Gece geç bırakılan günün ertesinde az iş (kayma 1).
        val gunler = (0 until 30).map { i ->
            val o = ozet(ilk.plusDays(i.toLong()), bitenIs = if ((i - 1) % 2 == 0) 1 else 5)
            val son = if (i % 2 == 0) "01:30" else "23:00"
            val sonAn = if (i % 2 == 0) java.time.ZonedDateTime.of(o.tarih.plusDays(1), java.time.LocalTime.parse(son), IST)
            else java.time.ZonedDateTime.of(o.tarih, java.time.LocalTime.parse(son), IST)
            o.copy(sonKullanim = sonAn)
        }
        val i = Icgoruler.hesapla(gunler).icgoruler.firstOrNull { it.anahtar == "gece__ertesi_biten" }
        assertNotNull(i)
        assertTrue(i!!.yuksekOrtalama < i.dusukOrtalama)
        // Cümle iş daha çok olan grubu anar; o grup çubukta üstte.
        assertEquals("Telefonu gece erken bıraktığın günlerin ertesinde daha çok iş bitiyor.", i.metin)
        assertEquals("Erken gecelerin ertesi", i.karsilastirma!!.ust.etiket)
        assertTrue(i.karsilastirma!!.ust.deger > i.karsilastirma!!.alt.deger)
    }

    @Test
    fun yargiliKarsilastirmaYokMetinlerSade() {
        // Ekran ve sosyal medya süresi biten işle karşılaştırılmaz (§10.1: yargı yok).
        val gunler = (0 until 30).map { i -> ozet(ilk.plusDays(i.toLong()), ekranDk = if (i % 2 == 0) 400 else 60, bitenIs = if (i % 2 == 0) 1 else 6) }
        val d = Icgoruler.hesapla(gunler)
        assertTrue(d.adaylar.none { it.anahtar == "ekran__biten" || it.anahtar == "sosyal__biten" })
        assertTrue(d.icgoruler.none { it.anahtar.startsWith("ekran") || it.anahtar.startsWith("sosyal") })
    }

    @Test
    fun goreliFarkYuzdeYirmiBestenAzsaSoylenmez() {
        // Hafta sonu 216 dk, hafta içi 180 dk: tutarlı ama %20 fark (belge: en az %25).
        val gunler = (0 until 42).map { i ->
            val t = ilk.plusDays(i.toLong())
            val hs = t.dayOfWeek.value >= 6
            ozet(t, ekranDk = if (hs) 216 + i % 3 else 180 + i % 3)
        }
        assertTrue(Icgoruler.hesapla(gunler).icgoruler.none { it.anahtar == "hafta_sonu__ekran" })
        val buyuk = (0 until 42).map { i ->
            val t = ilk.plusDays(i.toLong())
            ozet(t, ekranDk = if (t.dayOfWeek.value >= 6) 300 + i % 3 else 180 + i % 3)
        }
        val n = Icgoruler.hesapla(buyuk).icgoruler.first { it.anahtar == "hafta_sonu__ekran" }
        assertEquals("Hafta sonları ekran daha uzun açık kalıyor.", n.metin)
        assertEquals(IcgoruBirimi.SURE, n.karsilastirma!!.birim)
        assertEquals("Hafta sonu", n.karsilastirma!!.ust.etiket)
        assertTrue(n.karsilastirma!!.ust.yazi, n.karsilastirma!!.ust.yazi.startsWith("5 sa"))
    }

    @Test
    fun adimVeAksamEkrani() {
        val gunler = (0 until 30).map { i ->
            val yurudu = i % 2 == 0
            ozet(ilk.plusDays(i.toLong()), adim = if (yurudu) 12_000 + i * 10 else 3000 + i * 10, aksamEkranDk = if (yurudu) 60 + i % 4 else 120 + i % 4)
        }
        val n = Icgoruler.hesapla(gunler).icgoruler.first { it.anahtar == "adim__aksam_ekran" }
        assertEquals("Yürüdüğün günlerde akşam ekranı bir saat kadar daha kısa.", n.metin)
        // Cümle hep yürüyen grubu anar; çubukta üstte o.
        assertEquals("Hareketli günler", n.karsilastirma!!.ust.etiket)
        assertTrue(n.karsilastirma!!.ust.deger < n.karsilastirma!!.alt.deger)
    }

    @Test
    fun verimliSaat() {
        // 20 günde günde iki bitiş: biri hep 14:00–17:00 arasında, öteki gün boyu dağınık.
        val gunler = (0 until 20).map { i ->
            ozet(ilk.plusDays(i.toLong()), bitenIs = 2, bitisDakikalari = listOf(14 * 60 + (i * 37) % 170, 8 * 60 + (i * 53) % 600))
        }
        val n = Icgoruler.hesapla(gunler).icgoruler.firstOrNull { it.anahtar == "verimli_saat" }
        assertNotNull(n)
        assertTrue(n!!.metin, Regex("İşlerinin (yarısı|üçte ikisi) 1[34]:00–1[67]:00 arasında bitiyor\\.").matches(n.metin))
        assertNull(n.karsilastirma)
        assertTrue(n.p < 0.01)
        // Dağınık bitişlerde not yok.
        val daginik = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), bitenIs = 2, bitisDakikalari = listOf(7 * 60 + (i * 97) % 900, 7 * 60 + (i * 211 + 400) % 900)) }
        assertTrue(Icgoruler.hesapla(daginik).icgoruler.none { it.anahtar == "verimli_saat" })
    }

    @Test
    fun planSapmasi() {
        val gunler = (0 until 20).map { i ->
            ozet(
                ilk.plusDays(i.toLong()),
                saatliFarklar = listOf(SaatliFark(9 * 60, (i % 5) - 2), SaatliFark(15 * 60, 30 + (i % 7) * 2)),
            )
        }
        val n = Icgoruler.hesapla(gunler).icgoruler.first { it.anahtar == "plan_sapmasi" }
        assertEquals("Öğleden sonraki işler ortalama 35 dakika kayıyor; sabahkiler vaktinde.", n.metin)
        assertTrue(n.ayrinti!!, n.ayrinti!!.startsWith("Öğleden sonraki işler ortalama 3"))
    }

    @Test
    fun kapanisSaati() {
        val gunler = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), sonKullanimDk = 23 * 60 + 10 + (i % 5) * 5) }
        val n = Icgoruler.hesapla(gunler).icgoruler.first { it.anahtar == "kapanis_saati" }
        assertEquals("Işıkları genelde 23:15 civarı söndürüyorsun.", n.metin)
        assertTrue(n.p.isNaN())
        // Gece yarısına yuvarlanan saat "gece yarısı" yazılır; dağınıksa not yok.
        val yarim = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), sonKullanimDk = 23 * 60 + 55 + (i % 3) * 5) }
        assertEquals("Işıkları genelde gece yarısı civarı söndürüyorsun.", Icgoruler.hesapla(yarim).icgoruler.first { it.anahtar == "kapanis_saati" }.metin)
        val daginik = (0 until 20).map { i -> ozet(ilk.plusDays(i.toLong()), sonKullanimDk = 21 * 60 + (i * 47) % 240) }
        assertTrue(Icgoruler.hesapla(daginik).icgoruler.none { it.anahtar == "kapanis_saati" })
    }

    @Test
    fun yasakliSozYok() {
        // §10.1: not cümlelerinde yargı ("çok" yalnız "daha çok" kalıbında), birinci kişi ve sebep yok.
        val gunler = (0 until 30).map { i ->
            val gec = i % 2 == 0
            ozet(
                ilk.plusDays(i.toLong()), ilkElAlma = if (gec) "08:${10 + i % 20}" else "06:${30 + i % 20}", bitenIs = if (gec) 5 else 1,
                sonKullanimDk = 23 * 60 + i % 4, uykuDk = if (gec) 480 else 400,
            )
        }
        val metinler = Icgoruler.hesapla(gunler).let { d -> d.icgoruler.flatMap { listOfNotNull(it.metin, it.ayrinti) } + d.metin }
        assertTrue(metinler.isNotEmpty())
        for (m in metinler) {
            assertFalse(m, Regex("\\bfazla|boşa|verimsiz|bağımlı|çünkü|bu yüzden|sayesinde|baktım|çalışıyorum|ediyorum").containsMatchIn(m))
            assertFalse(m, Regex("(?<!daha )(?<!\\p{L})çok(?!\\p{L})").containsMatchIn(m))
        }
    }

    @Test
    fun permutasyonSinamasiSinirlari() {
        val p = Icgoruler.permutasyonP(List(10) { 5.0 }, List(10) { 1.0 }, 1)
        assertTrue(p < 0.01)
        assertEquals(1.0, Icgoruler.permutasyonP(List(10) { 2.0 }, List(10) { 2.0 }, 1), 1e-9)
        assertEquals(2.5, Icgoruler.medyan(listOf(1.0, 2.0, 3.0, 4.0)), 1e-9)
    }
}
