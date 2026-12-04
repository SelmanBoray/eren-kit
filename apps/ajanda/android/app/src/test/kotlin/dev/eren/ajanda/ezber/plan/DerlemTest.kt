package dev.eren.ajanda.ezber.plan

import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sentetik derlem üzerinde ölçüm (§4.4). Kesin sınıfta ve kendiliğinden eklenecek bulgularda ([OtomatikUygunluk])
 * yanlış pozitif sıfır olmalı; duyarlılık yalnız raporlanır (bildirim kümesi hariç: orada her KESIN etiketli örnek bulunur).
 * Rapor: build/plan-derlem-<küme>.txt
 */
class DerlemTest {
    private val dilim = ZoneId.of("Europe/Istanbul")

    enum class Etiket { KESIN, FIS, GUN, YOK }

    class Ornek(
        val kimlik: String,
        val grup: Boolean,
        val iletiler: List<Ileti>,
        val etiket: Etiket,
        val an: LocalDateTime?,
    )

    /** [otomatik]: kendiliğinden eklenecek bulguların anları ([OtomatikUygunluk.uygun]). */
    class Sonuc(val ornek: Ornek, val tahmin: Etiket, val tahminAn: LocalDateTime?, val otomatik: List<LocalDateTime> = emptyList()) {
        val kesinYanlis get() = tahmin == Etiket.KESIN && (ornek.etiket != Etiket.KESIN || ornek.an != tahminAn)
        val otomatikYanlis get() = otomatik.any { ornek.etiket != Etiket.KESIN || ornek.an != it }
    }

    private fun oku(ad: String): List<Ornek> {
        val akis = javaClass.getResourceAsStream("/dev/eren/ajanda/ezber/plan/$ad")
            ?: error("derlem yok: $ad")
        val satirlar = akis.bufferedReader(Charsets.UTF_8).readLines()
        val ornekler = mutableListOf<Ornek>()
        var kimlik: String? = null
        var grup = false
        var an = LocalDateTime.of(2026, 12, 3, 14, 0).atZone(dilim).toInstant()
        var iletiler = mutableListOf<Ileti>()
        val iletiDeseni = Regex("^(K2|K|B|U)(?:\\s+\\+(\\d+))?:\\s?(.*)$")
        for (ham in satirlar) {
            val s = ham.trimEnd()
            when {
                s.isBlank() || s.startsWith("#") -> Unit
                s.startsWith("== ") -> {
                    val p = s.removePrefix("== ").split(Regex("\\s+"))
                    kimlik = p[0]
                    grup = "grup" in p
                    val ref = p.firstOrNull { it.startsWith("ref=") }?.removePrefix("ref=")
                    an = (if (ref != null) LocalDateTime.parse(ref) else LocalDateTime.of(2026, 12, 3, 14, 0))
                        .atZone(dilim).toInstant()
                    iletiler = mutableListOf()
                }
                s.startsWith("=> ") -> {
                    val p = s.removePrefix("=> ").split(Regex("\\s+"))
                    val etiket = Etiket.valueOf(p[0])
                    val etiketAn = if (etiket == Etiket.KESIN) LocalDateTime.parse("${p[1]}T${p[2]}") else null
                    ornekler += Ornek(kimlik ?: error("kimliksiz örnek"), grup, iletiler.toList(), etiket, etiketAn)
                    kimlik = null
                }
                else -> {
                    val m = iletiDeseni.matchEntire(s) ?: error("çözülemeyen satır: $s")
                    if (iletiler.isNotEmpty()) an = an.plusSeconds(60L * (m.groupValues[2].toLongOrNull() ?: 2L))
                    val gonderen = when (m.groupValues[1]) {
                        "B" -> GonderenTuru.BEN
                        "U" -> GonderenTuru.BILINMIYOR
                        else -> GonderenTuru.KARSI
                    }
                    iletiler += Ileti(m.groupValues[3], an, gonderen)
                }
            }
        }
        return ornekler
    }

    private fun calistir(o: Ornek): Sonuc {
        val takipci = PlanTakipcisi()
        val konusma = Konusma(if (o.grup) "g-${o.kimlik}" else "k-${o.kimlik}", if (o.grup) "Grup" else "Deniz", o.grup)
        val bulgular = o.iletiler.flatMap { takipci.isle(konusma, it) }
        val kesin = bulgular.firstOrNull { it.sinif == PlanSinifi.KESIN }
        val tahmin = when {
            kesin != null -> Etiket.KESIN
            bulgular.any { it.sinif == PlanSinifi.FIS } -> Etiket.FIS
            bulgular.any { it.sinif == PlanSinifi.GUN_FISI } -> Etiket.GUN
            else -> Etiket.YOK
        }
        val otomatik = bulgular.filter(OtomatikUygunluk::uygun).map { it.secenekler.single() }
        return Sonuc(o, tahmin, kesin?.secenekler?.single(), otomatik)
    }

    private fun olc(ad: String, kume: String): List<Sonuc> {
        val sonuclar = oku(ad).map { calistir(it) }
        val r = StringBuilder()
        r.appendLine("Derlem: $kume ($ad), ${sonuclar.size} örnek")
        r.appendLine("sınıf  etiket  tahmin  doğru  kesinlik  duyarlılık")
        for (e in Etiket.entries) {
            val etiketli = sonuclar.count { it.ornek.etiket == e }
            val tahminli = sonuclar.count { it.tahmin == e }
            val dogru = sonuclar.count {
                it.ornek.etiket == e && it.tahmin == e && (e != Etiket.KESIN || it.ornek.an == it.tahminAn)
            }
            fun oran(a: Int, b: Int) = if (b == 0) "-" else "%.2f".format(a.toDouble() / b)
            r.appendLine("%-6s %6d %7d %6d %9s %11s".format(e, etiketli, tahminli, dogru, oran(dogru, tahminli), oran(dogru, etiketli)))
        }
        val yanlisKesin = sonuclar.filter { it.kesinYanlis }
        r.appendLine("Kesin sınıfta yanlış pozitif: ${yanlisKesin.size}")
        r.appendLine("Kendiliğinden eklenecek: ${sonuclar.sumOf { it.otomatik.size }}, yanlış pozitif: ${sonuclar.count { it.otomatikYanlis }}")
        r.appendLine("Karışıklık (etiket -> tahmin):")
        for (e in Etiket.entries) {
            r.appendLine("  $e -> " + Etiket.entries.joinToString(" ") { t -> "$t=${sonuclar.count { it.ornek.etiket == e && it.tahmin == t }}" })
        }
        r.appendLine("Uyuşmayanlar:")
        sonuclar.filter { it.tahmin != it.ornek.etiket || it.kesinYanlis || it.otomatikYanlis }.forEach {
            r.appendLine("  ${it.ornek.kimlik}: etiket ${it.ornek.etiket} ${it.ornek.an ?: ""} tahmin ${it.tahmin} ${it.tahminAn ?: ""}")
        }
        File("build").mkdirs()
        File("build/plan-derlem-$kume.txt").writeText(r.toString(), Charsets.UTF_8)
        println(r)
        return sonuclar
    }

    @Test
    fun ayarKumesi() {
        val s = olc("derlem-ayar.txt", "ayar")
        assertEquals("kesin sınıfta yanlış pozitif", 0, s.count { it.kesinYanlis })
        assertEquals("kendiliğinden eklemede yanlış pozitif", 0, s.count { it.otomatikYanlis })
    }

    @Test
    fun sakliKume() {
        val s = olc("derlem-sakli.txt", "sakli")
        assertEquals("kesin sınıfta yanlış pozitif", 0, s.count { it.kesinYanlis })
        assertEquals("kendiliğinden eklemede yanlış pozitif", 0, s.count { it.otomatikYanlis })
    }

    /**
     * Karşı tarafın bildirdiği olay ("yarın 9da iş var"; kullanıcı kararı 2026-12-04): birebirde anı açık olan kesin ve
     * kendiliğinden eklenir, gerisi fiş ya da hiçbir şey. Yanlış pozitif sıfır; her KESIN etiketli örnek kendi anıyla
     * eklenir; FIS etiketli her örnek fiş kalır (kuşkuda fiş); grupta hiçbir şey kendiliğinden eklenmez.
     */
    @Test
    fun bildirimKumesi() {
        val s = olc("derlem-bildirim.txt", "bildirim")
        assertEquals("kesin sınıfta yanlış pozitif", 0, s.count { it.kesinYanlis })
        assertEquals("kendiliğinden eklemede yanlış pozitif", 0, s.count { it.otomatikYanlis })
        val kesinler = s.filter { it.ornek.etiket == Etiket.KESIN }
        assertTrue("en az 40 kesin örnek: ${kesinler.size}", kesinler.size >= 40)
        // Kaçırmak yanlış eklemeden ucuzdur; bilinen tek kaçak "haftaya salı" (kural bu gün ifadesinde bildirim bulmaz).
        val kacan = kesinler.filter { it.otomatik != listOf(it.ornek.an) }.map { it.ornek.kimlik }
        assertEquals("kesin etiketli ama kendiliğinden eklenmeyen", listOf("b022"), kacan)
        // Birebirde kuşkulu bildirim fiş kalır (kural kaçırırsa da kesin olmaz); grupta kaçan gerçek duyurular raporda.
        val fisKalmayan = s.filter { !it.ornek.grup && it.ornek.etiket == Etiket.FIS && it.tahmin != Etiket.FIS }.map { it.ornek.kimlik }
        assertEquals("birebirde fiş etiketli ama fiş kalmayan", emptyList<String>(), fisKalmayan)
        assertTrue("grupta kendiliğinden ekleme", s.filter { it.ornek.grup }.all { it.otomatik.isEmpty() && it.tahmin != Etiket.KESIN })
    }

    @Test
    fun derlemBoyutu() {
        val toplam = oku("derlem-ayar.txt").size + oku("derlem-sakli.txt").size
        assertTrue("derlem en az 300 örnek olmalı: $toplam", toplam >= 300)
    }
}
