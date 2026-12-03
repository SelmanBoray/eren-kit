package dev.eren.ajanda.ekran.sahne

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.SpringSpec
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Gezinme yığını ve hareket belirteçleri: düz JVM, Android ya da çekirdek gerekmez. */
class GezginTest {
    private fun gezgin(vararg h: Hedef) = Gezgin.saklayici().let { s ->
        // Saklayıcının geri yükleme yolu, kurucuyla aynı onarımı yapar.
        with(s) { restore(h.map { it.anahtar })!! }
    }

    @Test
    fun hedefAnahtarlariGidipGelir() {
        val hepsi = listOf(
            Hedef.Sekme.BUGUN, Hedef.Sekme.TAKVIM, Hedef.Sekme.TARIHSIZ,
            Hedef.Ayrinti("a:b:c"), Hedef.Duzenle(null), Hedef.Duzenle("k1"), Hedef.Ayarlar,
        )
        for (h in hepsi) assertEquals(h, Hedef.coz(h.anahtar))
        assertNull(Hedef.coz("bilinmeyen"))
        assertNull(Hedef.coz("ayrinti:"))
    }

    @Test
    fun ornekTarihliAyrintiKaydedilipGeriYuklenir() {
        val gun = java.time.LocalDate.of(2026, 3, 12)
        val a = Hedef.Ayrinti("a:b@c", gun)
        assertEquals("ayrinti@2026-03-12:a:b@c", a.anahtar)
        assertEquals(a, Hedef.coz(a.anahtar))
        // Örneksiz anahtar eski biçimde kalır (önceki sürümün sakladığı yığın çözülür).
        assertEquals("ayrinti:k1", Hedef.Ayrinti("k1").anahtar)
        assertEquals(Hedef.Ayrinti("k1"), Hedef.coz("ayrinti:k1"))
        assertNull(Hedef.coz("ayrinti@2026-13-40:k1"))
        assertNull(Hedef.coz("ayrinti@2026-03-12:"))
        // Aynı kaydın iki örneği ayrı katmandır; yığın saklanıp geri gelince örnekler korunur.
        val g = gezgin(Hedef.Sekme.TAKVIM, Hedef.Ayrinti("k1", gun), Hedef.Ayrinti("k1", gun.plusDays(1)))
        assertEquals(3, g.derinlik)
        val geri = with(Gezgin.saklayici()) { restore(g.anahtarlar())!! }
        assertEquals(Hedef.Ayrinti("k1", gun.plusDays(1)), geri.ust)
        assertEquals(Hedef.Ayrinti("k1", gun), geri.alttaki())
    }

    @Test
    fun tarihliYeniKayitVeRetDuzeltmeKaydedilipGeriYuklenir() {
        val gun = java.time.LocalDate.of(2026, 3, 20)
        val hedefler = listOf(
            Hedef.Duzenle.yeni(gun),
            Hedef.Duzenle(null, gun),
            Hedef.Duzenle.retDuzelt("i:1@x"),
            Hedef.Duzenle(null),
            Hedef.Duzenle("k:2"),
        )
        for (h in hedefler) assertEquals(h, Hedef.coz(h.anahtar))
        assertEquals("duzenle@2026-03-20:", Hedef.Duzenle.yeni(gun).anahtar)
        // Eski anahtarlar aynı kalır (önceki sürümün sakladığı yığın).
        assertEquals("duzenle:", Hedef.Duzenle(null).anahtar)
        assertEquals("duzenle:k1", Hedef.Duzenle("k1").anahtar)
        assertNull(Hedef.coz("duzenle@bozuk:"))
        assertNull(Hedef.coz("duzenle!ret:"))
        val g = gezgin(Hedef.Sekme.TAKVIM, Hedef.Duzenle.yeni(gun))
        val geri = with(Gezgin.saklayici()) { restore(g.anahtarlar())!! }
        assertEquals(Hedef.Duzenle.yeni(gun), geri.ust)
        assertEquals(Hedef.Sekme.TAKVIM, geri.sekme)
    }

    @Test
    fun katmanAcilirVeGeriKapanir() {
        val g = gezgin(Hedef.Sekme.BUGUN)
        g.ac(Hedef.Ayrinti("k1"))
        g.ac(Hedef.Duzenle("k1"))
        assertEquals(3, g.derinlik)
        assertEquals(Hedef.Ayrinti("k1"), g.alttaki())
        assertTrue(g.geri())
        assertEquals(Hedef.Ayrinti("k1"), g.ust)
        assertTrue(g.geri())
        assertEquals(Hedef.Sekme.BUGUN, g.ust)
        assertFalse("Bugün'de geri etkinliği kapatır", g.geri())
    }

    @Test
    fun ayniKatmanIkiKezAcilmaz() {
        val g = gezgin(Hedef.Sekme.BUGUN)
        g.ac(Hedef.Ayarlar)
        g.ac(Hedef.Ayarlar)
        assertEquals(2, g.derinlik)
    }

    @Test
    fun sekmeDegisimiYiginiIndirirVeGeriBugunuDoner() {
        val g = gezgin(Hedef.Sekme.BUGUN)
        g.ac(Hedef.Ayrinti("k1"))
        g.sekmeSec(Hedef.Sekme.TARIHSIZ)
        assertEquals(1, g.derinlik)
        assertEquals(Hedef.Sekme.TARIHSIZ, g.sekme)
        assertTrue(g.geriGidilebilir())
        assertTrue(g.geri())
        assertEquals(Hedef.Sekme.BUGUN, g.ust)
        assertFalse(g.geriGidilebilir())
    }

    @Test
    fun geriYonuYigindanAnlasilir() {
        val g = gezgin(Hedef.Sekme.BUGUN)
        val a = Hedef.Ayrinti("k1")
        assertFalse("açılış ileri", run { g.ac(a); g.geriMi(Hedef.Sekme.BUGUN, a) })
        assertTrue("parmakla geri çekerken (yığın değişmeden) geri", g.geriMi(a, Hedef.Sekme.BUGUN))
        g.geri()
        assertTrue("kapanmış katmandan dönüş geri", g.geriMi(a, Hedef.Sekme.BUGUN))
    }

    @Test
    fun bozukSaklananYiginOnarilir() {
        val g = Gezgin.saklayici().let { with(it) { restore(listOf("ayrinti:k1", "takvim", "olmayan")) }!! }
        // Kök sekme değilse Bugün eklenir; kök dışındaki sekmeler ve çözülemeyenler atılır.
        assertEquals(listOf("bugun", "ayrinti:k1"), g.anahtarlar())
    }

    @Test
    fun kapananKatmanlarinDurumuSilinir() {
        val g = gezgin(Hedef.Sekme.BUGUN)
        g.ac(Hedef.Ayrinti("k1"))
        assertEquals(emptyList<String>(), g.kapananlar())
        g.geri()
        assertEquals(listOf("ayrinti:k1"), g.kapananlar())
        assertEquals(emptyList<String>(), g.kapananlar())
    }

    @Test
    fun azaltilmisHareketYerDegistirmezAnindaBiter() {
        val az = SahneHareket.Azaltilmis
        assertTrue(az.yay<Float>() is SnapSpec)
        assertTrue(az.oturma<Float>() is SnapSpec)
        assertTrue(az.acilis<Float>() is SnapSpec)
        assertFalse(az.uzamsal)
        assertFalse(az.surekli)
        assertEquals(0, az.kademe(3))
        val tam = SahneHareket.Tam
        val yay = tam.yay<Float>() as SpringSpec
        // DEFTER.md §3.5: YAY = kâğıt yayı, sönüm 0.82, sertlik 240; oturan = 0.8 / 220.
        assertEquals(0.82f, yay.dampingRatio)
        assertEquals(240f, yay.stiffness)
        assertEquals(220f, (tam.oturma<Float>() as SpringSpec).stiffness)
        assertEquals(140 + 2 * 90, tam.kademe(2, ilkMs = 140))
    }

    @Test
    fun koyuTemadaYalnizLevhaZeminiDegisir() {
        // DEFTER.md §3.1: renkli levhalar öldü; her levha temanın aynı kâğıt takımını alır.
        for (r in LevhaRengi.entries) {
            assertEquals(LevhaRengi.KOBALT.takim(koyu = false), r.takim(koyu = false))
            assertEquals(LevhaRengi.KOBALT.takim(koyu = true), r.takim(koyu = true))
        }
    }

    /** G1: katman yalnız kendini kapatır; kapanış sürerken ikinci kapatma (çift dokunuş, gecikmeli kapanış) alttakine dokunmaz. */
    @Test
    fun katmanYalnizKendiniKapatir() {
        val g = gezgin(Hedef.Sekme.TAKVIM)
        val a = Hedef.Ayrinti("k1")
        val d = Hedef.Duzenle("k1")
        g.ac(a)
        g.ac(d)
        assertTrue(g.kapat(d))
        assertEquals(a, g.ust)
        assertFalse("form artık üstte değil: ikinci Vazgeç ayrıntıyı kapatmaz", g.kapat(d))
        assertEquals(a, g.ust)
        assertTrue(g.kapat(a))
        assertEquals(Hedef.Sekme.TAKVIM, g.ust)
        // "Bitti"nin gecikmeli kapanışı geri tuşundan sonra gelir: Takvim'den Bugün'e düşmez.
        assertFalse(g.kapat(a))
        assertEquals(Hedef.Sekme.TAKVIM, g.ust)
        assertFalse("sekme kapatılmaz", g.kapat(Hedef.Sekme.TAKVIM))
        assertEquals(Hedef.Sekme.TAKVIM, g.ust)
        // Başka bir katman açıldıysa eskisinin gecikmeli kapanışı onu kapatmaz.
        val b = Hedef.Ayrinti("k2")
        g.ac(b)
        assertFalse(g.kapat(a))
        assertEquals(b, g.ust)
    }

    /** b: her yeni kayıt formu ayrı katmandır (açılış numarası); anahtarı saklanıp geri gelir, numarasızı eskisi gibi. */
    @Test
    fun yeniKayitFormlariAyriKatmandir() {
        val gun = java.time.LocalDate.of(2026, 3, 20)
        val x = Hedef.Duzenle.yeniAcilis(null)
        val y = Hedef.Duzenle.yeniAcilis(null)
        assertTrue(x != y && x.anahtar != y.anahtar)
        assertTrue(x.anahtar, x.anahtar.matches(Regex("duzenle#[0-9a-f]{12}:")))
        val t = Hedef.Duzenle.yeniAcilis(gun)
        assertTrue(t.anahtar, t.anahtar.matches(Regex("duzenle#[0-9a-f]{12}@2026-03-20:")))
        for (h in listOf(x, y, t)) assertEquals(h, Hedef.coz(h.anahtar))
        assertEquals(Hedef.Duzenle.yeni(gun), t.numarasiz)
        assertEquals(Hedef.Duzenle(null), x.numarasiz)
        assertNull(Hedef.coz("duzenle#:"))
        assertNull(Hedef.coz("duzenle#ab12@bozuk:"))
        assertNull(Hedef.coz("duzenle#ab12:k1"))
        // Kapanmakta olan formun yerine yeni form açılır (aynı katman geri gelmez); yığın saklanıp geri gelir.
        val g = gezgin(Hedef.Sekme.BUGUN)
        g.ac(x)
        assertTrue(g.kapat(x))
        g.ac(y)
        assertEquals(y, g.ust)
        val geri = with(Gezgin.saklayici()) { restore(g.anahtarlar())!! }
        assertEquals(y, geri.ust)
    }
}
