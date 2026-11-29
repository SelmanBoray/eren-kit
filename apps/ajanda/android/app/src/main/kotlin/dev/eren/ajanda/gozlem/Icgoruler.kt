package dev.eren.ajanda.gozlem

import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** İçgörünün gücü: [BELIRGIN] etki orta, [GUCLU] etki büyük ve olasılık çok düşük. */
enum class IcgoruGucu { BELIRGIN, GUCLU }

/** Karşılaştırma çubuğunun birimi: ortalama iş sayısı ya da süre (dakika). */
enum class IcgoruBirimi { IS, SURE }

/**
 * Karşılaştırmanın bir çubuğu (KULIS.md §5.8): [etiket] "Geç açılan günler", [deger] çubuk boyu için ham değer
 * (birimde: iş ya da dakika), [yazi] yazılı değer ("4,8 iş", "7 sa 40 dk").
 */
data class IcgoruCubugu(val etiket: String, val deger: Double, val yazi: String)

/**
 * İki çubuklu karşılaştırma. [ust] notun cümlesinin andığı grup (çizimde mürekkep), [alt] öteki grup (kurşun).
 * Değerler hiç eksi değildir.
 */
data class IcgoruKarsilastirmasi(val ust: IcgoruCubugu, val alt: IcgoruCubugu, val birim: IcgoruBirimi)

/**
 * Günler arası bir örüntü, suflörün notu (§10.3). [metin] kısa, yargısız not cümlesidir ("Telefonu geç açtığın
 * günlerde daha çok iş bitiyor."); karşılaştırmanın sayıları cümlede yoktur, [karsilastirma] çubuklarındadır.
 * [ayrinti] sayılı tam söyleyiş (TalkBack ve "neden" sorusu için). Neden-sonuç iddiası değildir.
 *
 * İki tür not var:
 * - **Karşılaştırma** (iki grup): [p] permütasyon sınamasının olasılığı (Holm düzeltmesinden önce), [etki] Cohen d,
 *   [yuksekGrup]/[dusukGrup] özelliği medyanın üstünde/altında kalan gün (ya da iş) sayısı ve ortalamaları.
 * - **Betimleme** (`verimli_saat`, `kapanis_saati`): `verimli_saat`'te [p] eşit dağılıma karşı tarama sınaması,
 *   [yuksekGrup] penceredeki bitiş, [dusukGrup] dışındakiler, [yuksekOrtalama] gözlenen pay, [dusukOrtalama] eşit
 *   dağılımda beklenen pay, [etki] ikisinin oranı. `kapanis_saati`'nde sınama yoktur: [p] `NaN`, [etki] çeyrekler
 *   arası açıklık (dakika), ortalamalar medyan saat (dakika).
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
    val karsilastirma: IcgoruKarsilastirmasi? = null,
    val ayrinti: String? = null,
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

/** "Öğreniyor" durumu: en az [gerekenGun] günlük veri birikmeden hiçbir örüntü iddia edilmez. */
data class Ogrenme(val eldekiGun: Int, val gerekenGun: Int) {
    val kalanGun: Int get() = maxOf(0, gerekenGun - eldekiGun)
    val oran: Double get() = (eldekiGun.toDouble() / gerekenGun).coerceIn(0.0, 1.0)
}

/**
 * İçgörülerin bütünü. [ogreniyor] doluysa henüz yeterli gün yok; [icgoruler] boştur. [metin] durumu tek cümlede
 * söyler (suflörün sesiyle; arayüz başlığın altına koyabilir).
 */
data class IcgoruDurumu(
    val ogreniyor: Ogrenme?,
    val icgoruler: List<Icgoru>,
    val adaylar: List<AdayDurumu>,
    val metin: String,
)

/**
 * Suflörün notları (saf, belirlenimci; KULIS.md §10.3).
 *
 * Dürüstlük kuralları (belgeden bilinçli sapma: belge 10 gün / grup başına 4 gün / %25 fark diyor):
 * - En az [EN_AZ_GUN] biten gün; karşılaştırmada her grupta en az [EN_AZ_GRUP] gün. Gerekçe: dört günlük iki grup
 *   (8 gün) için permütasyon sınamasının en küçük iki yönlü olasılığı 2/70 ≈ 0,029'dur; birden çok aday birlikte
 *   sınandığında (Holm) bu hiçbir zaman %5 altına inemez, yani belgenin eşiği ya hiç not çıkarmaz ya da sınamasız
 *   iddia eder. 7'ye 7 günde en küçük olasılık 2/3432 ≈ 0,0006'dır ve dokuz adaylı Holm'u geçebilir.
 * - Fark permütasyon sınamasıyla ([PERMUTASYON] karıştırma, sabit tohum), bütün sınanan adaylara birlikte Holm (%5).
 * - Belgenin büyüklük eşikleri ek olarak aranır: fark en az %25 (küçük grubun ortalamasına göre) ve mutlak en az bir
 *   iş ya da 20 dakika; etki en az 0,5 (Cohen d). Küçük farklar söylenmez.
 * - Yalnız biten günler (bugünün yarım sayıları girmez).
 *
 * Belgede olup burada olmayan: "erteleme türü" (kaydın çizim anahtarı gözlem yüzeyinde yok). Belgede olmayıp burada
 * olan: uyku, telefonsuz ara, gece ve hafta sonu karşılaştırmaları (yargısız, olgu). Ekran ve sosyal medya süresinin
 * biten işle karşılaştırması kaldırıldı: ekran süresini verimle eşleştirmek §10.1'in yasakladığı yargıyı ima eder.
 */
object Icgoruler {
    const val EN_AZ_GUN = 14
    const val EN_AZ_GRUP = 5
    const val PERMUTASYON = 2000
    const val ANLAMLILIK = 0.05
    const val EN_AZ_ETKI = 0.5

    /** Belge §10.3: fark en az %25. */
    const val EN_AZ_GORELI_FARK = 0.25

    /** Verimli saat: en az bu kadar kesin bitiş, pencerede en az bu kadar ayrı gün, pencere 3 saat. */
    const val VERIMLI_EN_AZ_BITIS = 20
    const val VERIMLI_EN_AZ_GUN = 4
    const val VERIMLI_PENCERE_SA = 3

    /** Plan sapması: her grupta en az bu kadar saatli iş, en az bu kadar ayrı günden. */
    const val SAPMA_EN_AZ_IS = 6
    const val SAPMA_EN_AZ_GUN = 4

    /** Kapanış saati: çeyrekler arası açıklık en çok bu kadar dakikaysa "genelde" denir. */
    const val KAPANIS_EN_COK_ACIKLIK_DK = 60

    private val TR = Locale.forLanguageTag("tr")

    private class Aday(
        val anahtar: String,
        val baslik: String,
        val ozellik: (GunOzeti) -> Double?,
        val hedef: (GunOzeti) -> Double?,
        /** Hedef kaç gün sonraki günden okunur (0: aynı gün; 1: ertesi gün). */
        val kayma: Int = 0,
        val ikili: Boolean = false,
        val birim: IcgoruBirimi,
        /** Özelliği yüksek ve düşük grubun çubuk etiketi. */
        val yuksekEtiket: String,
        val dusukEtiket: String,
        /** Doğruysa cümle hep yüksek grubu anar (çubukta üstte); yanlışsa hedefi büyük olan grubu. */
        val sabitUst: Boolean = false,
        /** Cümle: [yuksekAnilir] cümlenin andığı grup özelliği yüksek grup mu; [fark] mutlak fark (birimde). */
        val metin: (yuksekAnilir: Boolean, hedefiBuyuk: Boolean, fark: Double) -> String,
        val dayanak: (n: Int, y: Int, d: Int) -> String,
    ) {
        val enAzFark: Double get() = if (birim == IcgoruBirimi.IS) 1.0 else 20.0
    }

    private val ADAYLAR = listOf(
        Aday(
            "ilk_el_alma__biten", "Sabahın ilk dokunuşu ve biten işler",
            ozellik = { it.ilkElAlmaDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, birim = IcgoruBirimi.IS,
            yuksekEtiket = "Geç açılan günler", dusukEtiket = "Erken açılan günler",
            metin = { y, _, _ -> "Telefonu ${if (y) "geç" else "erken"} açtığın günlerde daha çok iş bitiyor." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y geç, $d erken başlayan gün)." },
        ),
        Aday(
            "uyku__biten", "Uyku ve biten işler",
            ozellik = { g -> g.uyku?.takeIf { it.guven != Guven.DUSUK }?.sureDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, birim = IcgoruBirimi.IS,
            yuksekEtiket = "Uzun uykulu günler", dusukEtiket = "Kısa uykulu günler",
            metin = { y, _, _ -> "${if (y) "Uzun" else "Kısa"} uyuduğun günlerde daha çok iş bitiyor." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y uzun, $d kısa uykulu gün)." },
        ),
        Aday(
            "odak__biten", "Telefonsuz aralar ve biten işler",
            ozellik = { it.odakDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, birim = IcgoruBirimi.IS,
            yuksekEtiket = "Uzun aralı günler", dusukEtiket = "Kısa aralı günler",
            metin = { y, _, _ -> "Telefonsuz araların ${if (y) "uzun" else "kısa"} olduğu günlerde daha çok iş bitiyor." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y uzun, $d kısa aralı gün)." },
        ),
        Aday(
            "gece__ertesi_biten", "Gecenin kapanışı ve ertesi gün",
            ozellik = { it.sonKullanimDk?.toDouble() }, hedef = { it.bitenIs?.toDouble() }, kayma = 1, birim = IcgoruBirimi.IS,
            yuksekEtiket = "Geç gecelerin ertesi", dusukEtiket = "Erken gecelerin ertesi",
            metin = { y, _, _ -> "Telefonu gece ${if (y) "geç" else "erken"} bıraktığın günlerin ertesinde daha çok iş bitiyor." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y geç, $d erken biten gece)." },
        ),
        Aday(
            "adim__uyku", "Hareket ve o gecenin uykusu",
            ozellik = { g -> g.adimGuvenilir?.takeIf { (g.kapsam[Kaynak.ADIM] ?: 0.0) >= 0.8 }?.toDouble() },
            hedef = { g -> g.uyku?.takeIf { it.guven != Guven.DUSUK }?.sureDk?.toDouble() }, kayma = 1, birim = IcgoruBirimi.SURE,
            yuksekEtiket = "Hareketli günler", dusukEtiket = "Sakin günler",
            metin = { y, _, _ -> "${if (y) "Hareketli" else "Sakin"} günlerin gecesinde daha uzun uyuyorsun." },
            dayanak = { n, y, d -> "$n geceye dayanıyor ($y hareketli, $d sakin gün)." },
        ),
        Aday(
            "adim__aksam_ekran", "Hareket ve akşam ekranı",
            ozellik = { g -> g.adimGuvenilir?.takeIf { (g.kapsam[Kaynak.ADIM] ?: 0.0) >= 0.8 }?.toDouble() },
            hedef = { g -> g.aksamEkranDk?.takeIf { (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 }?.toDouble() }, birim = IcgoruBirimi.SURE,
            yuksekEtiket = "Hareketli günler", dusukEtiket = "Sakin günler", sabitUst = true,
            metin = { _, buyuk, f -> "Yürüdüğün günlerde akşam ekranı ${TurkceMetin.insanSuresi(f.roundToInt())} daha ${if (buyuk) "uzun" else "kısa"}." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y hareketli, $d sakin gün)." },
        ),
        Aday(
            "hafta_sonu__ekran", "Hafta sonu ve ekran",
            ozellik = { g -> if (g.tarih.dayOfWeek == DayOfWeek.SATURDAY || g.tarih.dayOfWeek == DayOfWeek.SUNDAY) 1.0 else 0.0 },
            hedef = { g -> g.ekranDk?.takeIf { (g.kapsam[Kaynak.EKRAN] ?: 0.0) >= 0.9 }?.toDouble() }, ikili = true, birim = IcgoruBirimi.SURE,
            yuksekEtiket = "Hafta sonu", dusukEtiket = "Hafta içi",
            metin = { y, _, _ -> "${if (y) "Hafta sonları" else "Hafta içi"} ekran daha uzun açık kalıyor." },
            dayanak = { n, y, d -> "$n güne dayanıyor ($y hafta sonu, $d hafta içi)." },
        ),
    )

    private const val VERIMLI = "verimli_saat"
    private const val SAPMA = "plan_sapmasi"
    private const val KAPANIS = "kapanis_saati"
    private const val VERIMLI_BASLIK = "İşlerin bittiği saatler"
    private const val SAPMA_BASLIK = "Saatli işlerin kayması"
    private const val KAPANIS_BASLIK = "Günün kapanış saati"

    /** Sınanan (olasılığı olan) bir aday; Holm bunların hepsine birlikte uygulanır. */
    private class Sinanan(val anahtar: String, val p: Double, val etkiMutlak: Double, val gecerli: Boolean, val icgoru: () -> Icgoru)

    fun hesapla(gunler: List<GunOzeti>): IcgoruDurumu {
        val biten = gunler.filter { it.tamamlandi && !it.bos }.sortedBy { it.tarih }
        val tarihle = biten.associateBy { it.tarih }
        val eldeki = biten.size

        val ciftler = ADAYLAR.map { a ->
            a to biten.mapNotNull { g ->
                val x = a.ozellik(g) ?: return@mapNotNull null
                val h = (if (a.kayma == 0) g else tarihle[g.tarih.plusDays(a.kayma.toLong())]) ?: return@mapNotNull null
                val y = a.hedef(h) ?: return@mapNotNull null
                x to y
            }
        }
        val adaylar = ciftler.map { (a, c) -> AdayDurumu(a.anahtar, a.baslik, c.size, EN_AZ_GUN) } + listOf(
            AdayDurumu(VERIMLI, VERIMLI_BASLIK, biten.count { it.bitisDakikalari.isNotEmpty() }, EN_AZ_GUN),
            AdayDurumu(SAPMA, SAPMA_BASLIK, biten.count { it.saatliFarklar.isNotEmpty() }, EN_AZ_GUN),
            AdayDurumu(KAPANIS, KAPANIS_BASLIK, biten.count { it.sonKullanimDk != null }, EN_AZ_GUN),
        )
        if (eldeki < EN_AZ_GUN) {
            val o = Ogrenme(eldeki, EN_AZ_GUN)
            val metin = if (eldeki == 0) "Suflör ezberliyor; ilk notlar için en az $EN_AZ_GUN günlük veri gerekiyor."
            else "Suflör ezberliyor: ${TurkceMetin.yaziyla(eldeki)} günlük veri var, ilk notlar için ${TurkceMetin.yaziyla(o.kalanGun)} gün daha gerekiyor."
            return IcgoruDurumu(o, emptyList(), adaylar, metin)
        }

        val sinananlar = ArrayList<Sinanan>()
        for ((a, c) in ciftler) karsilastir(a, c)?.let { sinananlar.add(it) }
        verimliSaat(biten)?.let { sinananlar.add(it) }
        planSapmasi(biten)?.let { sinananlar.add(it) }

        // Holm: küçükten büyüğe p, i. sıradaki eşik alfa / (m - i); ilk geçemeyende durulur.
        val m = sinananlar.size
        val anlamli = HashSet<String>()
        for ((i, s) in sinananlar.sortedBy { it.p }.withIndex()) {
            if (s.p <= ANLAMLILIK / (m - i)) anlamli.add(s.anahtar) else break
        }
        val icgoruler = sinananlar.filter { it.anahtar in anlamli && it.gecerli }
            .sortedByDescending { it.etkiMutlak }
            .map { it.icgoru() } +
            listOfNotNull(kapanisSaati(biten))

        val metin = if (icgoruler.isEmpty()) {
            "Suflör $eldeki güne baktı; şimdilik tesadüften ayrılan bir örüntü yok."
        } else "Suflör $eldeki güne baktı; ${TurkceMetin.yaziyla(icgoruler.size)} not çıktı."
        return IcgoruDurumu(null, icgoruler, adaylar, metin)
    }

    private fun yazi(birim: IcgoruBirimi, x: Double): String =
        if (birim == IcgoruBirimi.IS) "${TurkceMetin.ondalik(x)} iş" else TurkceMetin.kisaSure(x.roundToInt())

    private fun karsilastir(a: Aday, c: List<Pair<Double, Double>>): Sinanan? {
        if (c.size < EN_AZ_GUN) return null
        val esik = if (a.ikili) 0.5 else medyan(c.map { it.first })
        var yuksek = c.filter { it.first > esik }.map { it.second }
        var dusuk = c.filter { it.first <= esik }.map { it.second }
        // Medyanda yığılma varsa (çok gün aynı değerde) medyan üst gruba alınarak bir kez daha denenir.
        if (!a.ikili && (yuksek.size < EN_AZ_GRUP || dusuk.size < EN_AZ_GRUP)) {
            yuksek = c.filter { it.first >= esik }.map { it.second }
            dusuk = c.filter { it.first < esik }.map { it.second }
        }
        if (yuksek.size < EN_AZ_GRUP || dusuk.size < EN_AZ_GRUP) return null
        val yo = yuksek.average()
        val dos = dusuk.average()
        val fark = yo - dos
        val sd = birlesikSapma(yuksek, dusuk)
        val etki = if (sd > 0) fark / sd else if (fark != 0.0) Double.POSITIVE_INFINITY * fark else 0.0
        val p = permutasyonP(yuksek, dusuk, a.anahtar.hashCode() * 31 + c.size)
        val kucuk = minOf(abs(yo), abs(dos))
        val goreli = if (kucuk > 0) abs(fark) / kucuk else Double.POSITIVE_INFINITY
        val gecerli = abs(etki) >= EN_AZ_ETKI && abs(fark) >= a.enAzFark && goreli >= EN_AZ_GORELI_FARK
        return Sinanan(a.anahtar, p, abs(etki), gecerli) {
            val yuksekUstte = a.sabitUst || yo >= dos
            val ust = if (yuksekUstte) IcgoruCubugu(a.yuksekEtiket, yo, yazi(a.birim, yo)) else IcgoruCubugu(a.dusukEtiket, dos, yazi(a.birim, dos))
            val alt = if (yuksekUstte) IcgoruCubugu(a.dusukEtiket, dos, yazi(a.birim, dos)) else IcgoruCubugu(a.yuksekEtiket, yo, yazi(a.birim, yo))
            Icgoru(
                anahtar = a.anahtar,
                baslik = a.baslik,
                metin = a.metin(yuksekUstte, ust.deger > alt.deger, abs(fark)),
                dayanak = a.dayanak(c.size, yuksek.size, dusuk.size),
                gunSayisi = c.size,
                yuksekGrup = yuksek.size,
                dusukGrup = dusuk.size,
                yuksekOrtalama = yo,
                dusukOrtalama = dos,
                p = p,
                etki = etki,
                guc = if (abs(etki) >= 0.8 && p < 0.01) IcgoruGucu.GUCLU else IcgoruGucu.BELIRGIN,
                karsilastirma = IcgoruKarsilastirmasi(ust, alt, a.birim),
                ayrinti = "${ust.etiket} ortalama ${ust.yazi}; ${alt.etiket.lowercase(TR)} ${alt.yazi}.",
            )
        }
    }

    /**
     * Verimli saat (§10.3): kesin bitişlerin en yoğun üç saatlik penceresi (06:00–23:00 arası tam saatlerde başlar).
     * Pay en az üçte bir olmalı, pencereye en az [VERIMLI_EN_AZ_GUN] ayrı gün katılmalı ve en büyük pencere payı
     * bitişler 06:00–24:00'e eşit dağılsaydı şansla bu kadar çıkmamalı (tarama sınaması, Monte Carlo, sabit tohum).
     */
    private fun verimliSaat(biten: List<GunOzeti>): Sinanan? {
        val bitisler = biten.flatMap { g -> g.bitisDakikalari.filter { it in BAS_DK until SON_DK }.map { g.tarih to it } }
        if (biten.count { it.bitisDakikalari.isNotEmpty() } < EN_AZ_GUN || bitisler.size < VERIMLI_EN_AZ_BITIS) return null
        val dk = bitisler.map { it.second }
        val pencere = VERIMLI_PENCERE_SA * 60
        val (basSaat, sayi) = enYogun(dk.toIntArray(), pencere)
        val n = dk.size
        val pay = sayi.toDouble() / n
        val gunler = bitisler.filter { it.second in basSaat * 60 until basSaat * 60 + pencere }.map { it.first }.distinct().size
        val beklenen = pencere.toDouble() / (SON_DK - BAS_DK)
        val r = Random(VERIMLI.hashCode() * 31 + n)
        var asan = 0
        val ornek = IntArray(n)
        repeat(PERMUTASYON) {
            for (i in 0 until n) ornek[i] = BAS_DK + r.nextInt(SON_DK - BAS_DK)
            if (enYogun(ornek, pencere).second >= sayi) asan++
        }
        val p = (asan + 1).toDouble() / (PERMUTASYON + 1)
        val oran = when {
            pay >= 0.75 -> "dörtte üçü"
            pay >= 2.0 / 3 -> "üçte ikisi"
            pay >= 0.5 -> "yarısı"
            pay >= 1.0 / 3 -> "üçte biri"
            else -> null
        }
        val gecerli = oran != null && gunler >= VERIMLI_EN_AZ_GUN
        return Sinanan(VERIMLI, p, 0.0, gecerli) {
            val bas = LocalTime.of(basSaat, 0)
            val bit = LocalTime.of(basSaat + VERIMLI_PENCERE_SA, 0)
            Icgoru(
                anahtar = VERIMLI,
                baslik = VERIMLI_BASLIK,
                metin = "İşlerinin $oran ${TurkceMetin.aralik(bas, bit)} arasında bitiyor.",
                dayanak = "${biten.count { it.bitisDakikalari.isNotEmpty() }} günün $n bitişine dayanıyor.",
                gunSayisi = biten.count { it.bitisDakikalari.isNotEmpty() },
                yuksekGrup = sayi,
                dusukGrup = n - sayi,
                yuksekOrtalama = pay,
                dusukOrtalama = beklenen,
                p = p,
                etki = pay / beklenen,
                guc = if (p < 0.01 && pay >= 0.5) IcgoruGucu.GUCLU else IcgoruGucu.BELIRGIN,
                ayrinti = "$n bitişin ${TurkceMetin.iyelik(sayi.toLong())} ${TurkceMetin.aralik(bas, bit)} arasında.",
            )
        }
    }

    private const val BAS_DK = 6 * 60
    private const val SON_DK = 24 * 60

    /** En çok bitiş içeren pencerenin başlangıç saati ve bitiş sayısı (eşitlikte erken pencere). */
    private fun enYogun(dk: IntArray, pencere: Int): Pair<Int, Int> {
        var enSaat = BAS_DK / 60
        var enSayi = -1
        for (s in BAS_DK / 60..(SON_DK - pencere) / 60 - 1) {
            val b = s * 60
            var k = 0
            for (x in dk) if (x >= b && x < b + pencere) k++
            if (k > enSayi) {
                enSayi = k
                enSaat = s
            }
        }
        return enSaat to enSayi
    }

    /**
     * Plan sapması (§10.3): saatli işler sabah (12:00 öncesi plan) ve öğleden sonra diye ikiye ayrılır; biri ortalama
     * en az 20 dakika geç biterken öteki vaktindeyse (ortalama sapma ±15 dk içinde) not çıkar. Yalnız bitiş anı kesin
     * işler; her grupta en az [SAPMA_EN_AZ_IS] iş, en az [SAPMA_EN_AZ_GUN] ayrı günden.
     */
    private fun planSapmasi(biten: List<GunOzeti>): Sinanan? {
        if (biten.count { it.saatliFarklar.isNotEmpty() } < EN_AZ_GUN) return null
        val isler = biten.flatMap { g -> g.saatliFarklar.map { g.tarih to it } }
        val sabah = isler.filter { it.second.planDk < 12 * 60 }
        val ogle = isler.filter { it.second.planDk >= 12 * 60 }
        fun yeter(l: List<Pair<java.time.LocalDate, SaatliFark>>) = l.size >= SAPMA_EN_AZ_IS && l.map { it.first }.distinct().size >= SAPMA_EN_AZ_GUN
        if (!yeter(sabah) || !yeter(ogle)) return null
        val s = sabah.map { it.second.farkDk.toDouble() }
        val o = ogle.map { it.second.farkDk.toDouble() }
        val so = s.average()
        val oo = o.average()
        val ogleKayiyor = oo >= so
        val kayan = if (ogleKayiyor) oo else so
        val vaktinde = if (ogleKayiyor) so else oo
        val sd = birlesikSapma(o, s)
        val etki = if (sd > 0) (oo - so) / sd else 0.0
        val p = permutasyonP(o, s, SAPMA.hashCode() * 31 + isler.size)
        val gecerli = kayan >= 20 && abs(vaktinde) <= GunHesabi.ZAMANINDA_PAYI_DK && kayan - vaktinde >= 20 && abs(etki) >= EN_AZ_ETKI
        return Sinanan(SAPMA, p, abs(etki), gecerli) {
            val kayma = TurkceMetin.insanSuresi(((kayan / 5).roundToInt() * 5).coerceAtLeast(5))
            fun sozle(x: Double): String {
                val d = x.roundToInt()
                return when {
                    d > 0 -> "${TurkceMetin.insanSuresi(d)} geç"
                    d < 0 -> "${TurkceMetin.insanSuresi(-d)} erken"
                    else -> "tam vaktinde"
                }
            }
            Icgoru(
                anahtar = SAPMA,
                baslik = SAPMA_BASLIK,
                metin = if (ogleKayiyor) "Öğleden sonraki işler ortalama $kayma kayıyor; sabahkiler vaktinde."
                else "Sabahki işler ortalama $kayma kayıyor; öğleden sonrakiler vaktinde.",
                dayanak = "${isler.size} saatli işe dayanıyor (${sabah.size} sabah, ${ogle.size} öğleden sonra).",
                gunSayisi = isler.map { it.first }.distinct().size,
                yuksekGrup = ogle.size,
                dusukGrup = sabah.size,
                yuksekOrtalama = oo,
                dusukOrtalama = so,
                p = p,
                etki = etki,
                guc = if (abs(etki) >= 0.8 && p < 0.01) IcgoruGucu.GUCLU else IcgoruGucu.BELIRGIN,
                ayrinti = "Öğleden sonraki işler ortalama ${sozle(oo)}, sabahkiler ${sozle(so)} bitiyor.",
            )
        }
    }

    /**
     * Kapanış saati (§10.3; belgede "Perdeyi … indiriyorsun"): perdenin inişi gözlemde yok, bu yüzden telefonun gece
     * son bırakılışından ("Işıklar söndü", anlatıyla aynı dil). Betimlemedir, sınama yoktur: en az [EN_AZ_GUN] gün ve
     * günlerin yarısı medyanın çevresinde [KAPANIS_EN_COK_ACIKLIK_DK] dakikalık bir aralıkta kalmalı ("genelde").
     */
    private fun kapanisSaati(biten: List<GunOzeti>): Icgoru? {
        val dk = biten.mapNotNull { it.sonKullanimDk }.sorted()
        if (dk.size < EN_AZ_GUN) return null
        val q1 = ceyrek(dk, 0.25)
        val q3 = ceyrek(dk, 0.75)
        val aciklik = q3 - q1
        if (aciklik > KAPANIS_EN_COK_ACIKLIK_DK) return null
        val med = medyan(dk.map { it.toDouble() })
        val yuvarlak = ((med / 15).roundToInt() * 15)
        fun saat(x: Int): LocalTime = Math.floorMod(x, 1440).let { LocalTime.of(it / 60, it % 60) }
        val soz = if (Math.floorMod(yuvarlak, 1440) == 0) "gece yarısı" else TurkceMetin.saat(saat(yuvarlak))
        return Icgoru(
            anahtar = KAPANIS,
            baslik = KAPANIS_BASLIK,
            metin = "Işıkları genelde $soz civarı söndürüyorsun.",
            dayanak = "${dk.size} güne dayanıyor.",
            gunSayisi = dk.size,
            yuksekGrup = dk.size,
            dusukGrup = 0,
            yuksekOrtalama = med,
            dusukOrtalama = med,
            p = Double.NaN,
            etki = aciklik.toDouble(),
            guc = IcgoruGucu.BELIRGIN,
            ayrinti = "Günlerin yarısında telefon ${TurkceMetin.aralik(saat(q1.roundToInt()), saat(q3.roundToInt()))} arasında bırakıldı.",
        )
    }

    private fun ceyrek(sirali: List<Int>, q: Double): Double {
        val k = (sirali.size - 1) * q
        val a = sirali[k.toInt()]
        val b = sirali[minOf(k.toInt() + 1, sirali.lastIndex)]
        return a + (b - a) * (k - k.toInt())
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
