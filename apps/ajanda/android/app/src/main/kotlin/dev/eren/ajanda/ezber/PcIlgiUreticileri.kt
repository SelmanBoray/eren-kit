package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import java.text.Normalizer
import java.time.LocalDate
import java.util.Locale

/*
 * Bilgisayarın siteleri ve aramaları (EZBER.md §2.2 `ilgi.site`, `ilgi.arama`; §3.4). Veri telefondaki PC
 * defterindendir (`pc_ziyaret`: alan adı ve ziyaret sayısı, 400 gün; `pc_arama`: sorgu, 90 gün).
 *
 * Dürüstlük: siteler ve aramalar okunmuyorken (anahtar kapalı, bilgisayar görünmüyor, aramanın saklama süresi doldu)
 * gün "hiç site yok" sayılmaz; kapsamsızdır ve hiçbir paydaya girmez. Sayılar alt sınırdır: pencere tam
 * gözlenmediyse cümle "en az" der, "en sık" hiç demez. Site ve sözcük nitelenmez; yalnız sayılır.
 */

/** Bir ziyaret kaydı, telefonun gününde ([tarih]). */
data class PcSiteKaydi(val tarih: LocalDate, val alan: String, val adet: Long)

/** Bir arama, telefonun gününde ([tarih]). `toString` sorguyu yazmaz. */
class PcAramaKaydi(val tarih: LocalDate, val sorgu: String) {
    override fun toString() = "PcAramaKaydi(tarih=$tarih, sorgu=<${sorgu.length}>)"
}

/**
 * Sorgudan içerik sözcükleri (EZBER.md §2.2): Unicode NFC, Türkçe küçük harf, harf ya da rakam olmayan her karakter
 * ayırıcıdır; durak sözcükler, yalnız rakamdan oluşanlar ve [EN_KISA]'dan kısalar atılır; **ek budanmaz** ("tarif" ile
 * "tarifi" ayrı sözcüktür). Böylece "Tarif", "TARİF" ve "tarif?" tek sözcüktür. Bir sorguda aynı sözcük bir kez sayılır.
 */
object AramaSozcukleri {
    private val TR = Locale.forLanguageTag("tr")
    const val EN_KISA = 2
    const val EN_UZUN = 40

    /** Türkçe ve İngilizce durak sözcükler (arama sorgularında en sık geçen bağlaç, edat, soru sözleri). */
    val DURAK: Set<String> = setOf(
        "ve", "veya", "ya", "ile", "da", "de", "ki", "mi", "mı", "mu", "mü", "bu", "şu", "o", "bir", "için", "gibi",
        "en", "ne", "nasıl", "nedir", "neden", "niye", "nerede", "nereye", "kaç", "hangi", "ama", "fakat", "daha", "çok",
        "olan", "olarak", "ben", "sen", "biz", "siz", "her", "şey", "var", "yok", "ise", "kadar", "sonra", "önce",
        "göre", "değil", "hem", "hiç", "mı", "the", "an", "of", "to", "in", "on", "for", "and", "or", "is", "are", "how",
        "what", "why", "where", "when", "with", "by", "at", "from", "vs", "ıs", "ın",
    )

    /**
     * Sözcükleri boşlukla ayrılmayan yazılar: oradaki harf dizisi bir sözcük değil, çoğu zaman bütün sorgudur.
     * Böyle dizgi sözcük sayılmaz (sorgunun kendisi "sözcük" diye gösterilmesin).
     */
    private val BOSLUKSUZ = setOf(
        Character.UnicodeScript.HAN, Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.THAI, Character.UnicodeScript.LAO, Character.UnicodeScript.KHMER,
        Character.UnicodeScript.MYANMAR, Character.UnicodeScript.TIBETAN,
    )

    /**
     * Ayrıca: iki ayrı yazının harfini taşıyan dizgi (ör. Latin içinde Kiril "а") atılır; ekranda başka bir sözcüğün
     * taklidi olur ve kimsenin yazdığı bir sözcük değildir. Rakam ve birleşen işaretler yazı saymaz.
     */
    fun sozcukler(sorgu: String): Set<String> {
        val n = Normalizer.normalize(sorgu, Normalizer.Form.NFC).lowercase(TR)
        val sonuc = LinkedHashSet<String>()
        val sb = StringBuilder()
        var yazi: Character.UnicodeScript? = null
        var gecersiz = false
        fun bitir() {
            if (sb.isEmpty()) return
            val s = sb.toString()
            sb.setLength(0)
            val atla = gecersiz
            yazi = null
            gecersiz = false
            if (atla || s.length < EN_KISA || s.length > EN_UZUN || s.all { it.isDigit() } || s in DURAK) return
            sonuc.add(s)
        }
        var i = 0
        while (i < n.length) {
            val cp = n.codePointAt(i)
            if (Character.isLetterOrDigit(cp)) {
                sb.appendCodePoint(cp)
                val y = Character.UnicodeScript.of(cp)
                if (y != Character.UnicodeScript.COMMON && y != Character.UnicodeScript.INHERITED) {
                    if (y in BOSLUKSUZ || (yazi != null && yazi != y)) gecersiz = true
                    yazi = y
                }
            } else {
                bitir()
            }
            i += Character.charCount(cp)
        }
        bitir()
        return sonuc
    }

    /**
     * Alan adının anahtarı: küçük harf, yalnız şemanın karakterleri (önce süzülür: görünmez karakter `www.`'yi
     * saklayamaz), sondaki nokta ve baştaki `www.` atılır.
     */
    fun alan(a: String): String = a.lowercase(Locale.ROOT)
        .filter { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }
        .trimEnd('.').removePrefix("www.").take(253)
}

/** PC defterinin site ve arama kayıtlarından Ezber günlerine (saf; `EzberGozlem.girdi`). */
object PcIlgiGirdisi {
    /** Kapsamı bilinmeyen kenar gün (anahtarın açıldığı ya da kapandığı gün) gözlenmiş sayılmaz: bu orana indirilir. */
    const val KENAR_KAPSAM = 0.5

    /**
     * [gunler]'e site ve arama verisini ekler. Hiç kayıt yoksa [gunler] **aynen** döner (anahtar hiç açılmadıysa Ezber'in
     * girdisi bugünküyle aynıdır). Okunan aralık ilk kaydın gününden, anahtar açıksa ([acik]) bugüne, değilse son kaydın
     * gününe dektir; aralıktaki günün [Kaynak.PC] kapsamı bilgisayarın o günkü kapsamıdır ([pcKapsam]), kenar günler
     * [KENAR_KAPSAM]'a indirilir. Aralık dışındaki günden PC kapsamı silinir. Aramalar yalnız [aramaBasi] ve sonrası için
     * bilinir (daha eskisi saklama süresiyle silindi).
     */
    fun ekle(
        gunler: List<EzberGunu>,
        siteler: List<PcSiteKaydi>,
        aramalar: List<PcAramaKaydi>,
        pcKapsam: Map<LocalDate, Double>,
        acik: Boolean,
        bugun: LocalDate,
        aramaBasi: LocalDate,
    ): List<EzberGunu> {
        val tarihler = siteler.map { it.tarih } + aramalar.map { it.tarih }
        if (tarihler.isEmpty()) return gunler
        val bas = tarihler.min()
        val son = if (acik) bugun else tarihler.max()
        val gununSiteleri = siteler.groupBy { it.tarih }.mapValues { (_, l) ->
            val m = HashMap<String, Long>()
            for (k in l) {
                val a = AramaSozcukleri.alan(k.alan)
                if (a.isNotEmpty()) m[a] = (m[a] ?: 0L) + k.adet
            }
            m.toMap()
        }
        val gununAramalari = aramalar.groupBy { it.tarih }
        val kayitli = tarihler.toHashSet()
        return gunler.map { g ->
            val t = g.tarih
            if (t.isBefore(bas) || t.isAfter(son)) return@map if (Kaynak.PC in g.kapsam) g.copy(kapsam = g.kapsam - Kaynak.PC) else g
            var k = pcKapsam[t] ?: 0.0
            // Kenar gün ve hiç kaydı olmayan gün: anahtarın geçmişi tutulmuyor, o gün okunduğu bilinmez (arada
            // kapanıp açılmış olabilir). Bakılan gün sayılır ama "tam gözlendi" sayılmaz: sayı "en az" olur.
            if (t == bas || (!acik && t == son) || t !in kayitli) k = minOf(k, KENAR_KAPSAM)
            val a = if (t.isBefore(aramaBasi)) {
                null
            } else {
                val l = gununAramalari[t].orEmpty()
                val sozcuk = HashMap<String, Int>()
                for (q in l) for (s in AramaSozcukleri.sozcukler(q.sorgu)) sozcuk[s] = (sozcuk[s] ?: 0) + 1
                EzberAramalari(l.size, sozcuk.toMap())
            }
            g.copy(kapsam = g.kapsam + (Kaynak.PC to k), siteler = gununSiteleri[t].orEmpty(), aramalar = a)
        }
    }
}

/** Pencerenin bitişi: bugün bitmediği için sayılmaz. */
private fun pencereSonu(gunler: List<EzberGunu>, asOf: LocalDate): LocalDate =
    if (gunler.lastOrNull { it.tarih == asOf }?.tamamlandi == false) asOf.minusDays(1) else asOf

/**
 * `ilgi.site` (EZBER.md §2.2): alan adı; son [PENCERE_GUN] günde en az [EN_AZ_GUN] gün açılmış. Sitede geçen süre
 * ölçülmez (§3.4): yalnız gün sayılır. Pencerenin bakılan günleri siteler okunurken biten günlerdir; kısmi günde
 * açılan da gerçektir (alt sınır). Pencere tam gözlenmediyse ([EzberHesabi.TAM_KAPSAM]) cümle "en az" der.
 */
object IlgiSiteUretici : EzberUretici {
    const val PENCERE_GUN = 28
    const val EN_AZ_GUN = 10

    override val turler = setOf(MaddeTuru.ILGI_SITE)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN
    override val pencereGun = PENCERE_GUN + 1

    fun anahtar(alan: String) = "${MaddeTuru.ILGI_SITE.kod}:$alan"

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val son = pencereSonu(gunler, asOf)
        val bas = son.minusDays(PENCERE_GUN - 1L)
        val pencere = gunler.filter { !it.tarih.isBefore(bas) && !it.tarih.isAfter(son) && it.tamamlandi }
        val bakilan = pencere.filter { (it.kapsam[Kaynak.PC] ?: 0.0) > 0.0 || it.siteler.isNotEmpty() }
        if (bakilan.size < EN_AZ_GUN) return emptyList()
        val tam = pencere.size == PENCERE_GUN && pencere.all { (it.kapsam[Kaynak.PC] ?: 0.0) >= EzberHesabi.TAM_KAPSAM }
        val alanlar = bakilan.flatMap { g -> g.siteler.filter { it.value > 0 }.keys }.toSortedSet()
        val sonuc = ArrayList<Tutan>()
        for (alan in alanlar) {
            val a = anahtar(alan)
            val ig = ilkGun(a)
            val bunlar = bakilan.filter { ig == null || !it.tarih.isBefore(ig) }
            if (bunlar.isEmpty()) continue
            val cetele = bunlar.map { (it.siteler[alan] ?: 0L) > 0L }
            val n = cetele.count { it }
            if (n < EN_AZ_GUN) continue
            sonuc += Tutan(
                anahtar = a,
                tur = MaddeTuru.ILGI_SITE,
                kaynak = Kaynak.PC,
                dayanak = Dayanak(bunlar.size, n, DayanakBirimi.GUN, bunlar.first().tarih, son),
                degerler = mapOf("alan" to alan, "n" to n.toString(), "tam" to if (tam) "1" else "0"),
                cetele = cetele,
            )
        }
        return sonuc
    }

    override fun cumle(t: Tutan, gecmis: Boolean): String = cumle(t, gecmis, t.dayanak.sonGun)

    /**
     * "“example.com” son dört haftada 12 gün açıldı." Pencere tam gözlenmediyse "en az 12 gün". Soluyan maddede pencere
     * tarihle söylenir ("3 Ekim–30 Ekim arasında “example.com” 12 gün açıldı.").
     */
    override fun cumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String {
        val alan = "“${AramaSozcukleri.alan(t.degerler["alan"].orEmpty())}”"
        val n = TurkceMetin.sayi(t.degerler["n"]?.toIntOrNull() ?: 0)
        val enAz = if (t.degerler["tam"] == "1") "" else "en az "
        return if (gecmis) {
            "${EzberSesi.tarihAraligi(t.dayanak.sonGun.minusDays(PENCERE_GUN - 1L), t.dayanak.sonGun, bugun)} arasında $alan $enAz$n gün açıldı."
        } else {
            "$alan son dört haftada $enAz$n gün açıldı."
        }
    }
}

/**
 * `ilgi.arama` (EZBER.md §2.2): aramalardaki içerik sözcüğü ([AramaSozcukleri]); son [PENCERE_GUN] günde en az
 * [EN_AZ_ARAMA] aramada ve en az [EN_AZ_GUN] ayrı günde. Sözcükler geçtikleri arama sayısına göre sıralanır; ilk
 * [EN_COK_SOZCUK] içinden eşiği geçenler madde olur. "En sık" yalnız pencerenin on dört günü de tam gözlendiyse ve
 * sözcüğün sayısı öteki her sözcüğünkünden büyükse söylenir; pencere tam değilse sayı "en az"dır.
 *
 * Bu tür [MaddeTuru.hassas]'tır: cümle sözcüğü taşır, [ortuluCumle] taşımaz. Aramalar 90 gün saklandığı için daha eski
 * gün bilinmez ([EzberGunu.aramalar] `null`) ve paydaya girmez.
 */
object IlgiAramaUretici : EzberUretici {
    const val PENCERE_GUN = 14
    const val EN_AZ_ARAMA = 5
    const val EN_AZ_GUN = 3
    const val EN_COK_SOZCUK = 3

    /** `degerler` anahtarı: sözcüğün pencerede geçtiği son gün (ISO tarih). */
    const val SON_GORULME = "sonGorulme"

    override val turler = setOf(MaddeTuru.ILGI_ARAMA)
    override val geriBakisGun = EzberHesabi.GERI_BAKIS_GUN
    override val pencereGun = PENCERE_GUN + 1

    fun anahtar(sozcuk: String) = "${MaddeTuru.ILGI_ARAMA.kod}:$sozcuk"

    override fun uret(gunler: List<EzberGunu>, asOf: LocalDate, ilkGun: (String) -> LocalDate?): List<Tutan> {
        val son = pencereSonu(gunler, asOf)
        val bas = son.minusDays(PENCERE_GUN - 1L)
        val pencere = gunler.filter { !it.tarih.isBefore(bas) && !it.tarih.isAfter(son) && it.tamamlandi }
        val bakilan = pencere.filter { g -> g.aramalar != null && ((g.kapsam[Kaynak.PC] ?: 0.0) > 0.0 || g.aramalar.sayi > 0) }
        if (bakilan.size < EN_AZ_GUN) return emptyList()
        val tam = pencere.size == PENCERE_GUN && pencere.all { it.aramalar != null && (it.kapsam[Kaynak.PC] ?: 0.0) >= EzberHesabi.TAM_KAPSAM }
        fun gecerli(s: String, t: LocalDate) = ilkGun(anahtar(s))?.let { !t.isBefore(it) } ?: true
        val sayilar = HashMap<String, Int>()
        for (g in bakilan) for ((s, n) in g.aramalar!!.sozcukler) if (gecerli(s, g.tarih)) sayilar[s] = (sayilar[s] ?: 0) + n
        val sira = sayilar.entries.sortedWith(compareBy({ -it.value }, { it.key }))
        val sonuc = ArrayList<Tutan>()
        for ((i, e) in sira.take(EN_COK_SOZCUK).withIndex()) {
            val (s, n) = e
            if (n < EN_AZ_ARAMA) continue
            val bunlar = bakilan.filter { gecerli(s, it.tarih) }
            val cetele = bunlar.map { (it.aramalar!!.sozcukler[s] ?: 0) > 0 }
            val g = cetele.count { it }
            if (g < EN_AZ_GUN) continue
            val enCok = tam && i == 0 && n > (sira.getOrNull(1)?.value ?: 0)
            // Sözcüğün geçtiği son gün: "Yanlış" işareti (sözcüğün özeti) bu günün aramasından uzun yaşamaz.
            val sonGorulme: LocalDate = bunlar.zip(cetele).last { it.second }.first.tarih
            sonuc += Tutan(
                anahtar = anahtar(s),
                tur = MaddeTuru.ILGI_ARAMA,
                kaynak = Kaynak.PC,
                dayanak = Dayanak(bunlar.size, g, DayanakBirimi.GUN, bunlar.first().tarih, son),
                degerler = mapOf(
                    "sozcuk" to s, "n" to n.toString(), "g" to g.toString(), "enCok" to if (enCok) "1" else "0", "tam" to if (tam) "1" else "0",
                    SON_GORULME to sonGorulme.toString(),
                ),
                cetele = cetele,
            )
        }
        return sonuc
    }

    override fun cumle(t: Tutan, gecmis: Boolean): String = cumle(t, gecmis, t.dayanak.sonGun)

    /**
     * "Son iki haftada aramalarında en sık geçen sözcük “tarif”: 7 arama, 4 gün." · "Son iki haftada “tarif” sözcüğü
     * 6 aramanda geçti, 3 ayrı günde." · pencere tam değilse "… en az 6 aramanda …". Soluyan maddede dönem tarihle.
     */
    override fun cumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String = kur(t, gecmis, bugun, "“${EzberSesi.ad(t.degerler["sozcuk"].orEmpty())}”")

    /** Sözcüksüz hâl: "Son iki haftada aramalarında en sık geçen sözcük: 7 arama, 4 gün." · "… bir sözcük 6 aramanda …". */
    override fun ortuluCumle(t: Tutan, gecmis: Boolean, bugun: LocalDate): String = kur(t, gecmis, bugun, null)

    private fun kur(t: Tutan, gecmis: Boolean, bugun: LocalDate, sozcuk: String?): String {
        val n = TurkceMetin.sayi(t.degerler["n"]?.toIntOrNull() ?: 0)
        val g = TurkceMetin.sayi(t.degerler["g"]?.toIntOrNull() ?: 0)
        val donem = if (gecmis) "${EzberSesi.tarihAraligi(t.dayanak.sonGun.minusDays(PENCERE_GUN - 1L), t.dayanak.sonGun, bugun)} arasında" else "Son iki haftada"
        val enAz = if (t.degerler["tam"] == "1") "" else "en az "
        return when {
            t.degerler["enCok"] == "1" -> if (sozcuk != null) "$donem aramalarında en sık geçen sözcük $sozcuk: $n arama, $g gün." else "$donem aramalarında en sık geçen sözcük: $n arama, $g gün."
            sozcuk != null -> "$donem $sozcuk sözcüğü $enAz$n aramanda geçti, $g ayrı günde."
            else -> "$donem bir sözcük $enAz$n aramanda geçti, $g ayrı günde."
        }
    }
}
