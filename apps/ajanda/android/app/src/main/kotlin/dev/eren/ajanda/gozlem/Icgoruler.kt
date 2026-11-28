package dev.eren.ajanda.gozlem

import java.time.DayOfWeek
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** İçgörünün gücü: [BELIRGIN] etki orta, [GUCLU] etki büyük ve olasılık çok düşük. */
enum class IcgoruGucu { BELIRGIN, GUCLU }

/**
 * Günler arası bir örüntü. [metin] insan dilinde iddiadır ("... günlerde ortalama 4,2 iş bitiyor; ... 2,6."),
 * [dayanak] kaç güne dayandığı. Neden-sonuç iddiası değildir; arayüz bunu [NEDEN_DEGIL] ile söyleyebilir.
 * @property p iki grubun farkının şansla bu kadar büyük çıkma olasılığı (permütasyon sınaması; Holm düzeltmesinden önce).
 * @property etki Cohen d (fark / birleşik standart sapma).
 */
data class Icgoru(
    val anahtar: String,
    val baslik: String,
    val metin: String,
    val dayanak: String,
    val gunSayisi: Int,
    val yuksekGrup: Int,
    val dusukGrup: Int,
    val yuksekOrtalama: Double,
    val dusukOrtalama: Double,
    val p: Double,
    val etki: Double,
    val guc: IcgoruGucu,
) {
    companion object {
        const val NEDEN_DEGIL = "Bu bir birliktelik; birinin ötekine yol açtığı anlamına gelmez."
    }
}

/** Bir örüntü adayının veri durumu: [eldekiGun] kullanılabilir gün; [gerekenGun]'e ulaşınca sınanır. */
data class AdayDurumu(val anahtar: String, val baslik: String, val eldekiGun: Int, val gerekenGun: Int) {
    val kalanGun: Int get() = maxOf(0, gerekenGun - eldekiGun)
    val sinandi: Boolean get() = kalanGun == 0
}

/** "Öğreniyorum" durumu: en az [gerekenGun] günlük veri birikmeden hiçbir örüntü iddia edilmez. */
data class Ogrenme(val eldekiGun: Int, val gerekenGun: Int) {
    val kalanGun: Int get() = maxOf(0, gerekenGun - eldekiGun)
    val oran: Double get() = (eldekiGun.toDouble() / gerekenGun).coerceIn(0.0, 1.0)
}

/**
 * İçgörülerin bütünü. [ogreniyor] doluysa henüz yeterli gün yok; [icgoruler] boştur. [metin] durumu tek cümlede
 * söyler (arayüz başlığın altına koyar).
 */
data class IcgoruDurumu(
    val ogreniyor: Ogrenme?,
    val icgoruler: List<Icgoru>,
    val adaylar: List<AdayDurumu>,
    val metin: String,
)

/**
 * Kişisel içgörüler (saf, belirlenimci). Her aday için günler bir özelliğe göre ikiye ayrılır (medyanın üstü ve
 * altı; hafta sonu gibi ikili özellikte evet/hayır), hedefin iki grup ortalaması karşılaştırılır.
 *
 * Dürüstlük kuralları:
 * - En az [EN_AZ_GUN] kullanılabilir gün ve her grupta en az [EN_AZ_GRUP] gün; yoksa aday sınanmaz.
 * - Fark permütasyon sınamasıyla ([PERMUTASYON] karıştırma, sabit tohum) sınanır; birden çok aday aynı anda
 *   sınandığı için Holm düzeltmesi uygulanır (%5).
 * - Etki büyüklüğü en az 0,5 (Cohen d) ve adaya özgü en küçük anlamlı fark aranır; küçük farklar söylenmez.
 * - Yalnız biten günler kullanılır (bugünün yarım sayıları girmez).
 */
object Icgoruler {
    const val EN_AZ_GUN = 14
    const val EN_AZ_GRUP = 5
    const val PERMUTASYON = 2000
    const val ANLAMLILIK = 0.05
    const val EN_AZ_ETKI = 0.5

    private class Aday(
        val anahtar: String,
        val baslik: String,
        val ozellik: (GunOzeti) -> Double?,
        val hedef: (GunOzeti) -> Double?,
        /** Hedef kaç gün sonraki günden okunur (0: aynı gün; 1: ertesi gün). */
        val kayma: Int = 0,
        val ikili: Boolean = false,
        /** Bundan küçük ortalama farkı söylenmeye değmez (hedefin biriminde). */
        val enAzFark: Double,
        val metin: (esik: Double, yuksek: Double, dusuk: Double) -> String,
        val dayanak: (n: Int, y: Int, d: Int) -> String,
    )

    private fun saatMetni(dk: Double): String {
        val d = ((dk.roundToInt() % 1440) + 1440) % 1440
        return TurkceMetin.saat(LocalTime.of(d / 60, d % 60))
    }

    private fun saatten(dk: Double): String {
        val d = ((dk.roundToInt() % 1440) + 1440) % 1440
        return TurkceMetin.saatten(LocalTime.of(d / 60, d % 60))
    }

    /** "2 saat 15 dakikadan", "3 saatten", "45 dakikadan". */
    private fun sureden(dk: Double): String {
        val s = TurkceMetin.sure(dk.roundToInt())
        return if (s.endsWith("saat")) s + "ten" else s + "dan"
    }

    private fun is_(x: Double) = TurkceMetin.ondalik(x)
    private fun sure(x: Double) = TurkceMetin.sure(x.roundToInt())

    private val ADAYLAR = listOf(
        Aday(
            "ilk_el_alma__biten", "Sabahın ilk dokunuşu ve biten işler",
            ozellik = { it.ilkElAlmaDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, enAzFark = 0.75,
            metin = { e, y, d -> "Telefonu sabah ${saatten(e)} sonra ilk kez eline aldığın günlerde ortalama ${is_(y)} iş bitiyor; daha erken aldığın günlerde ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y geç, $d erken başlayan gün)." },
        ),
        Aday(
            "uyku__biten", "Uyku ve biten işler",
            ozellik = { g -> g.uyku?.takeIf { it.guven != Guven.DUSUK }?.sureDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, enAzFark = 0.75,
            metin = { e, y, d -> "${TurkceMetin.buyukBasla(sureden(e))} uzun uyuduğun günlerde ortalama ${is_(y)} iş bitiyor; daha kısa uyuduğun günlerde ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y uzun, $d kısa uykulu gün)." },
        ),
        Aday(
            "ekran__biten", "Ekran süresi ve biten işler",
            ozellik = { g -> g.ekranDk?.takeIf { (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 }?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, enAzFark = 0.75,
            metin = { e, y, d -> "Ekranda ${sureden(e)} fazla kaldığın günlerde ortalama ${is_(y)} iş bitiyor; daha az kaldığın günlerde ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y yoğun, $d sakin ekranlı gün)." },
        ),
        Aday(
            "sosyal__biten", "Sosyal medya ve biten işler",
            ozellik = { g -> g.turDk(UygulamaTuru.SOSYAL, UygulamaTuru.VIDEO)?.takeIf { (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 }?.toDouble() },
            hedef = { it.bitenIs?.toDouble() }, enAzFark = 0.75,
            metin = { e, y, d -> "Sosyal medyaya ve videoya ${sureden(e)} fazla ayırdığın günlerde ortalama ${is_(y)} iş bitiyor; daha az ayırdığın günlerde ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y çok, $d az sosyal medyalı gün)." },
        ),
        Aday(
            "odak__biten", "Telefonsuz aralar ve biten işler",
            ozellik = { it.odakDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, enAzFark = 0.75,
            metin = { e, y, d -> "Telefonsuz aralara ${sureden(e)} fazla ayırdığın günlerde ortalama ${is_(y)} iş bitiyor; daha az ayırdığın günlerde ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y uzun, $d kısa aralı gün)." },
        ),
        Aday(
            "adim__uyku", "Hareket ve o gecenin uykusu",
            ozellik = { g -> g.adim?.takeIf { (g.kapsam[Kaynak.ADIM] ?: 0.0) >= 0.8 }?.toDouble() },
            hedef = { g -> g.uyku?.takeIf { it.guven != Guven.DUSUK }?.sureDk?.toDouble() }, kayma = 1, enAzFark = 20.0,
            metin = { e, y, d -> "${TurkceMetin.sayidan(e.roundToInt().toLong())} fazla adım attığın günlerin gecesinde ortalama ${sure(y)} uyuyorsun; daha az attığın günlerde ${sure(d)}." },
            dayanak = { n, y, d -> "$n geceye dayanıyor ($y hareketli, $d sakin gün)." },
        ),
        Aday(
            "gece__ertesi_biten", "Geç yatış ve ertesi gün",
            ozellik = { it.sonKullanimDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, kayma = 1, enAzFark = 0.75,
            metin = { e, y, d -> "Telefonu gece ${saatten(e)} sonra bıraktığında ertesi gün ortalama ${is_(y)} iş bitiyor; daha erken bıraktığında ${is_(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y geç, $d erken biten gece)." },
        ),
        Aday(
            "hafta_sonu__ekran", "Hafta sonu ve ekran",
            ozellik = { g -> if (g.tarih.dayOfWeek == DayOfWeek.SATURDAY || g.tarih.dayOfWeek == DayOfWeek.SUNDAY) 1.0 else 0.0 },
            hedef = { g -> g.ekranDk?.takeIf { (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 }?.toDouble() }, ikili = true, enAzFark = 30.0,
            metin = { _, y, d -> "Hafta sonları günde ortalama ${sure(y)} ekrandasın; hafta içi ${sure(d)}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y hafta sonu, $d hafta içi)." },
        ),
    )

    fun hesapla(gunler: List<GunOzeti>): IcgoruDurumu {
        val biten = gunler.filter { it.tamamlandi && !it.bos }
        val tarihle = biten.associateBy { it.tarih }
        val eldeki = biten.size
        data class Hazir(val aday: Aday, val ciftler: List<Pair<Double, Double>>)
        val hazirlar = ADAYLAR.map { a ->
            Hazir(a, biten.mapNotNull { g ->
                val x = a.ozellik(g) ?: return@mapNotNull null
                val h = (if (a.kayma == 0) g else tarihle[g.tarih.plusDays(a.kayma.toLong())]) ?: return@mapNotNull null
                val y = a.hedef(h) ?: return@mapNotNull null
                x to y
            })
        }
        val adaylar = hazirlar.map { AdayDurumu(it.aday.anahtar, it.aday.baslik, it.ciftler.size, EN_AZ_GUN) }
        if (eldeki < EN_AZ_GUN) {
            val o = Ogrenme(eldeki, EN_AZ_GUN)
            val metin = if (eldeki == 0) "Seni tanımaya yeni başladım; ilk örüntüler için en az $EN_AZ_GUN günlük veri gerekiyor."
            else "Seni tanımaya çalışıyorum: $eldeki günlük veri var, ilk örüntüler için ${o.kalanGun} gün daha gerekiyor."
            return IcgoruDurumu(o, emptyList(), adaylar, metin)
        }

        data class Sinanan(val aday: Aday, val n: Int, val esik: Double, val yuksek: List<Double>, val dusuk: List<Double>, val fark: Double, val etki: Double, val p: Double)
        val sinananlar = hazirlar.mapNotNull { (a, c) ->
            if (c.size < EN_AZ_GUN) return@mapNotNull null
            val esik = if (a.ikili) 0.5 else medyan(c.map { it.first })
            var yuksek = c.filter { it.first > esik }.map { it.second }
            var dusuk = c.filter { it.first <= esik }.map { it.second }
            // Medyanda yığılma varsa (çok gün aynı değerde) medyan üst gruba alınarak bir kez daha denenir.
            if (!a.ikili && (yuksek.size < EN_AZ_GRUP || dusuk.size < EN_AZ_GRUP)) {
                yuksek = c.filter { it.first >= esik }.map { it.second }
                dusuk = c.filter { it.first < esik }.map { it.second }
            }
            if (yuksek.size < EN_AZ_GRUP || dusuk.size < EN_AZ_GRUP) return@mapNotNull null
            val fark = yuksek.average() - dusuk.average()
            val sd = birlesikSapma(yuksek, dusuk)
            val etki = if (sd > 0) fark / sd else if (fark != 0.0) Double.POSITIVE_INFINITY * fark else 0.0
            val p = permutasyonP(yuksek, dusuk, a.anahtar.hashCode() * 31 + c.size)
            Sinanan(a, c.size, esik, yuksek, dusuk, fark, etki, p)
        }
        // Holm: küçükten büyüğe p, i. sıradaki eşik alfa / (m - i); ilk geçemeyende durulur.
        val m = sinananlar.size
        val anlamli = HashSet<String>()
        for ((i, s) in sinananlar.sortedBy { it.p }.withIndex()) {
            if (s.p <= ANLAMLILIK / (m - i)) anlamli.add(s.aday.anahtar) else break
        }
        val icgoruler = sinananlar.filter {
            it.aday.anahtar in anlamli && abs(it.etki) >= EN_AZ_ETKI && abs(it.fark) >= it.aday.enAzFark
        }.sortedByDescending { abs(it.etki) }.map { s ->
            Icgoru(
                anahtar = s.aday.anahtar,
                baslik = s.aday.baslik,
                metin = s.aday.metin(s.esik, s.yuksek.average(), s.dusuk.average()),
                dayanak = s.aday.dayanak(s.n, s.yuksek.size, s.dusuk.size),
                gunSayisi = s.n,
                yuksekGrup = s.yuksek.size,
                dusukGrup = s.dusuk.size,
                yuksekOrtalama = s.yuksek.average(),
                dusukOrtalama = s.dusuk.average(),
                p = s.p,
                etki = s.etki,
                guc = if (abs(s.etki) >= 0.8 && s.p < 0.01) IcgoruGucu.GUCLU else IcgoruGucu.BELIRGIN,
            )
        }
        val metin = if (icgoruler.isEmpty()) {
            "$eldeki günlük veriye baktım; şansla açıklanamayacak bir örüntü henüz yok. İzlemeye devam ediyorum."
        } else "$eldeki günlük veriden ${icgoruler.size} örüntü çıktı."
        return IcgoruDurumu(null, icgoruler, adaylar, metin)
    }

    internal fun medyan(l: List<Double>): Double {
        val s = l.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }

    private fun birlesikSapma(a: List<Double>, b: List<Double>): Double {
        fun kare(l: List<Double>): Double {
            val o = l.average()
            return l.sumOf { (it - o) * (it - o) }
        }
        val sd = a.size + b.size - 2
        return if (sd <= 0) 0.0 else sqrt((kare(a) + kare(b)) / sd)
    }

    /** İki yönlü permütasyon sınaması (sabit tohum: aynı veri hep aynı sonucu verir). */
    internal fun permutasyonP(a: List<Double>, b: List<Double>, tohum: Int): Double {
        val havuz = (a + b).toDoubleArray()
        val na = a.size
        val gozlenen = abs(a.average() - b.average())
        val toplam = havuz.sum()
        val r = Random(tohum)
        var asan = 0
        repeat(PERMUTASYON) {
            for (i in havuz.size - 1 downTo 1) {
                val j = r.nextInt(i + 1)
                val t = havuz[i]
                havuz[i] = havuz[j]
                havuz[j] = t
            }
            var sa = 0.0
            for (i in 0 until na) sa += havuz[i]
            val fark = abs(sa / na - (toplam - sa) / (havuz.size - na))
            if (fark >= gozlenen - 1e-9) asan++
        }
        return (asan + 1).toDouble() / (PERMUTASYON + 1)
    }
}
