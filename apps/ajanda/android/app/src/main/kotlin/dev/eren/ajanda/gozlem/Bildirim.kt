package dev.eren.ajanda.gozlem

import java.security.SecureRandom
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/*
 * Bildirim sayıları kaynağı ([Kaynak.BILDIRIM]; EZBER.md §3.2). Saf; Android'e bağlı kısım `AndroidBildirim.kt`'de
 * (dinleyici servisi [BildirimDinleyici]).
 *
 * Yol: dinleyici her yeni bildirimi [BildirimSuzgeci] ve [BildirimTekillestirici]'den geçirir; sayılan bildirimden
 * yalnız [BildirimAni] çıkar (an, paket, kategori, sistemin konuşma kısayolu ve onun adı; metin alanı yoktur). Motor
 * kısayolu anahtarlı özetle konuşma kimliğine çevirir ([KonusmaKimligi]) ve [BildirimDefteri]'ne yazar: kısayolun
 * kendisi (bazı uygulamalarda telefon numarası taşır) diske hiç düşmez.
 *
 * Saklananlar ve ömürleri (`noBackupFilesDir/gozlem`; yedeğe, aktarıma, eşitlemeye girmez):
 * - `bildirim` defteri: an, paket, kategori, konuşma kimliği; [BildirimDefteri.HAM_SAKLAMA_GUN] gün.
 * - `bildirim-gun` defteri: biten günün (paket, konuşma) başına sayısı; Kulis'in ham ömrü kadar (400 gün).
 * - `bildirim-konusmalar` tablosu: konuşma kimliği -> görünen ad, paket, son görülme; ad son görülmeden
 *   [BildirimDefteri.AD_SAKLAMA_GUN] gün sonra silinir, sayılar "adı silinmiş konuşma" olarak kalır.
 * - `bildirim-anahtar` tablosu: konuşma kimliklerinin özet anahtarı (rastgele; kaynakla birlikte silinir).
 *
 * Kapsam: dinleyicinin bağlı olduğu dönemler (Medya'daki düzen). Kapsam dışında "bildirim gelmedi" denmez.
 */

/**
 * Dinleyicinin sayılan bir bildirimden çıkardığı (bellekte; diske böyle yazılmaz).
 * @property kisayol sistemin bu bildirimi bağladığı konuşmanın kısayol kimliği (yalnız sistem bildirimi konuşma
 *   sayıyorsa); motor bunu [KonusmaKimligi] ile özetler, kendisini saklamaz.
 * @property konusmaAdi o konuşmanın sistemdeki görünen adı (kısayolun kısa adı); yoksa `null`.
 */
data class BildirimAni(
    val anMs: Long,
    val paket: String,
    val kategori: String? = null,
    val kisayol: String? = null,
    val konusmaAdi: String? = null,
) {
    /** Hata ya da günlük satırına düşerse ham kısayolu (numara taşıyabilir) ve adı göstermez. */
    override fun toString(): String =
        "BildirimAni(anMs=$anMs, paket=$paket, kategori=$kategori, kisayol=${if (kisayol == null) "-" else "…"}, konusmaAdi=${if (konusmaAdi == null) "-" else "…"})"
}

/** `bildirim` defterinin satırı: sayılan bir bildirim. [konusma] `k_…` kimliği ya da `null`. */
data class BildirimKaydi(val anMs: Long, val paket: String, val kategori: String?, val konusma: String?)

/** Bir günde bir uygulamadan (ve varsa bir konuşmadan) gelen bildirim sayısı. */
data class BildirimSayisi(val paket: String, val konusma: String?, val sayi: Int)

/**
 * Bir günün bildirim sayıları. [kapsam] günün dinleyicinin bağlı olduğu oranı (0..1); kapsam dışında gelen bildirim
 * sayılmamıştır: sayılar alt sınırdır, [kapsam] 1 değilse "hiç gelmedi" anlamına gelmez.
 */
data class BildirimGunu(val tarih: LocalDate, val tamamlandi: Boolean, val kapsam: Double, val sayilar: List<BildirimSayisi>)

/** Konuşma tablosunun satırı. */
data class KonusmaAdi(val kimlik: String, val ad: String, val paket: String, val sonMs: Long)

/** Bildirim dinleyicisinin motora görünen yüzü. */
interface BildirimOkuyucu {
    /** Bildirim sayıları dinleyicisine ([BildirimDinleyici]) bildirim erişimi verilmiş mi. */
    fun izin(): IzinDurumu

    /** Dinleyicinin süren bağlantısının başladığı an; bağlı değilse `null`. */
    fun bagliBeri(): Long?

    /** Bağlı değilken sistemden dinleyiciyi yeniden bağlamasını ister (saatlik işteki yoklama). */
    fun yenidenBagla() {}
}

/**
 * Bildirim kaynağının anlık durumu ([KaynakDurumu.bildirim]): kaynak satırı bunu okur.
 * @property sonGunSayisi son 24 saatte sayılan bildirim; [sonGunKonusma] onların bağlandığı ayrı konuşma sayısı.
 */
data class BildirimDurumu(val bagli: Boolean, val sonGorulmeMs: Long?, val sonGunSayisi: Int, val sonGunKonusma: Int)

/**
 * Bir bildirimin sayılıp sayılmayacağı (EZBER.md §3.2 "Sayılmayan"). Yalnız bayraklara, pakete ve öneme bakar; metne
 * hiç bakmaz (dinleyici metni hiç okumaz).
 */
object BildirimSuzgeci {
    /** `Notification.FLAG_ONGOING_EVENT`. */
    const val SUREN = 0x2

    /** `Notification.FLAG_FOREGROUND_SERVICE`. */
    const val ON_PLAN = 0x40

    /** `Notification.FLAG_GROUP_SUMMARY`: grubun özeti; içindeki bildirimler ayrıca gelir. */
    const val GRUP_OZETI = 0x200

    /** `NotificationManager.IMPORTANCE_MIN`: bundan düşük ya da eşit önemdeki bildirim (gölgede küçültülmüş) sayılmaz. */
    const val EN_DUSUK_ONEM = 1

    /** Aynı anahtarın bu süre içindeki yeniden gönderimi güncellemedir, yeni bildirim değildir. */
    const val GUNCELLEME_MS = 60_000L

    /**
     * Sistemin bildirim kategorileri (`Notification.CATEGORY_*` değerleri). Uygulama başka bir dize yazmışsa kategori
     * saklanmaz: serbest dize uygulamanın kendi sözüdür.
     */
    val KATEGORILER: Set<String> = setOf(
        "alarm", "call", "email", "err", "event", "location_sharing", "msg", "missed_call", "navigation", "progress",
        "promo", "recommendation", "reminder", "service", "social", "status", "stopwatch", "sys", "transport",
        "voicemail", "workout",
    )

    /**
     * @param ayniKullanici bildirim bu kullanıcınınsa (iş profili ve öteki kullanıcılar sayılmaz).
     * @param onem sıralamanın önemi; bilinmiyorsa `null` (sayılır).
     */
    fun sayilir(paket: String, kendiPaket: String, ayniKullanici: Boolean, bayraklar: Int, onem: Int?): Boolean = when {
        paket == kendiPaket -> false
        !ayniKullanici -> false
        bayraklar and (SUREN or ON_PLAN or GRUP_OZETI) != 0 -> false
        onem != null && onem <= EN_DUSUK_ONEM -> false
        else -> true
    }

    fun kategori(ham: String?): String? = ham?.takeIf { it in KATEGORILER }
}

/**
 * Güncellemeleri ayıklar: aynı anahtarın son **sayılan** gönderiminden [BildirimSuzgeci.GUNCELLEME_MS] geçmeden gelen
 * gönderimi sayılmaz. Bellekte durur, diske yazılmaz; en çok [azami] anahtar tutar (en eskisi düşer).
 */
class BildirimTekillestirici(private val azami: Int = 512) {
    private val son = LinkedHashMap<String, Long>()

    @Synchronized
    fun yeniMi(anahtar: String, anMs: Long): Boolean {
        val o = son[anahtar]
        if (o != null && anMs - o in 0 until BildirimSuzgeci.GUNCELLEME_MS) return false
        son.remove(anahtar)
        son[anahtar] = anMs
        while (son.size > azami) son.remove(son.keys.first())
        return true
    }
}

/**
 * Konuşma kimliği ve adı (EZBER.md §3.2 "Konuşma", kaynakta küçültme). Kimlik, paket ve sistemin konuşma kısayolundan
 * cihaza özgü rastgele bir anahtarla alınan HMAC-SHA256'nın ilk 8 baytıdır: aynı konuşma hep aynı kimliği alır, ama
 * kısayolun kendisi (bazı uygulamalarda telefon numarası) saklanmaz ve anahtar silinince kimlikler bir daha
 * eşleştirilemez. "Kişi" denmez: grup bir kişi değildir, aynı kişi iki uygulamada iki konuşmadır.
 */
object KonusmaKimligi {
    const val ON = "k_"

    /** Görünen adın en çok uzunluğu (karakter). */
    const val AD_EN_UZUN = 60

    fun yeniAnahtar(): ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) }

    fun kimlik(anahtar: ByteArray, paket: String, kisayol: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(anahtar, "HmacSHA256"))
        val ozet = mac.doFinal("$paket\u0000$kisayol".toByteArray(Charsets.UTF_8))
        return ON + ozet.take(8).joinToString("") { "%02x".format(it) }
    }

    /**
     * Adın saklanan biçimi: tek satır, boşluklar teklenmiş, en çok [AD_EN_UZUN]; boşsa `null`. Ad başkasının seçtiği
     * metindir (grubun adını her üye değiştirebilir) ve Ezber'in cümlesine girer: her tür boşluk ve satır ayırıcı tek
     * boşluğa, denetim ve biçim karakterleri (yön denetimi, sıfır genişlikli boşluk) atılır; yalnız birleştiriciler
     * (U+200C, U+200D: emoji dizileri, bazı yazılar) kalır.
     */
    fun ad(ham: String?): String? {
        val temiz = ham?.let { s ->
            buildString(s.length) {
                for (c in s) when {
                    Character.isWhitespace(c) || Character.isSpaceChar(c) -> append(' ')
                    c == '‌' || c == '‍' -> append(c)
                    Character.getType(c).let { t -> t == Character.CONTROL.toInt() || t == Character.FORMAT.toInt() } -> {}
                    else -> append(c)
                }
            }
        }
        val tek = temiz?.replace(Regex(" +"), " ")?.trim().orEmpty()
        if (tek.isEmpty()) return null
        if (tek.length <= AD_EN_UZUN) return tek
        var n = AD_EN_UZUN - 1
        if (Character.isHighSurrogate(tek[n - 1])) n--
        return tek.substring(0, n).trimEnd() + "…"
    }
}

/**
 * Bildirim kaynağının defterleri ve tabloları ([GozlemDeposu] üstünde; saf). Toplayıcının kilidinde çağrılır.
 */
class BildirimDefteri(private val depo: GozlemDeposu) {
    companion object {
        const val KONUSMALAR = "bildirim-konusmalar"
        const val ANAHTAR = "bildirim-anahtar"
        const val OZET = "bildirim-ozet"

        /** Ham satırların (an, paket, kategori, kimlik) ömrü. */
        const val HAM_SAKLAMA_GUN = 30L

        /** Konuşma adının son görülmeden sonraki ömrü. */
        const val AD_SAKLAMA_GUN = 90L

        /** Konuşma adının son görülme anı en çok bu kadar bayatken yeniden yazılır (tabloyu her bildirimde yazmamak için). */
        const val AD_TAZELEME_MS = 6 * 3_600_000L

        /** Gün bittikten bu kadar sonra günlük sayılara çevrilir (kuyrukta bekleyen son yazımlar için pay). */
        const val OZET_PAYI_MS = 10 * 60_000L

        private const val GUN_MS = 86_400_000L
    }

    private fun gunBasi(g: LocalDate, dilim: ZoneId): Long = g.atStartOfDay(dilim).toInstant().toEpochMilli()
    private fun gunu(ms: Long, dilim: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(dilim).toLocalDate()

    /** Konuşma kimliklerinin anahtarı; yoksa üretilir ve yazılır. */
    fun anahtar(): ByteArray {
        depo.tablo(ANAHTAR)["k"]?.let { h -> if (h.length == 64) return ByteArray(32) { h.substring(2 * it, 2 * it + 2).toInt(16).toByte() } }
        val a = KonusmaKimligi.yeniAnahtar()
        depo.tabloYaz(ANAHTAR, mapOf("k" to a.joinToString("") { "%02x".format(it) }))
        return a
    }

    /**
     * Sayılan bildirimleri yazar: ham satırlar (kısayol kimliğe çevrilir) ve adı bilinen konuşmaların adı. Döner: yeni
     * satır sayısı.
     */
    fun yaz(anlar: List<BildirimAni>, simdiMs: Long): Int {
        if (anlar.isEmpty()) return 0
        val a = if (anlar.any { it.kisayol != null }) anahtar() else null
        val adlar = LinkedHashMap<String, Pair<String, String>>()
        val satirlar = anlar.map { b ->
            val kimlik = b.kisayol?.let { k -> KonusmaKimligi.kimlik(a!!, b.paket, k) }
            if (kimlik != null) KonusmaKimligi.ad(b.konusmaAdi)?.let { adlar[kimlik] = it to b.paket }
            HamSatir(b.anMs, "${TsvKacis.kac(b.paket)}\t${b.kategori ?: "-"}\t${kimlik ?: "-"}")
        }
        val n = depo.ekle(Defter.BILDIRIM, satirlar)
        if (adlar.isNotEmpty()) {
            val t = depo.tablo(KONUSMALAR)
            val yeni = LinkedHashMap(t)
            for ((k, v) in adlar) {
                val eski = t[k]?.let { coz(k, it) }
                if (eski == null || eski.ad != v.first || eski.paket != v.second || simdiMs - eski.sonMs > AD_TAZELEME_MS) {
                    yeni[k] = "${TsvKacis.kac(v.first)}\t${TsvKacis.kac(v.second)}\t$simdiMs"
                }
            }
            if (yeni != t) depo.tabloYaz(KONUSMALAR, yeni)
        }
        return n
    }

    fun ham(basMs: Long, bitMs: Long): List<BildirimKaydi> = depo.oku(Defter.BILDIRIM, basMs, bitMs).mapNotNull { s ->
        val p = s.govde.split('\t')
        val paket = p.getOrNull(0)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        BildirimKaydi(s.anMs, paket, p.getOrNull(1)?.takeIf { it != "-" && it.isNotEmpty() }, p.getOrNull(2)?.takeIf { it.startsWith(KonusmaKimligi.ON) })
    }

    private fun coz(kimlik: String, v: String): KonusmaAdi? {
        val p = v.split('\t')
        val ad = p.getOrNull(0)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() } ?: return null
        return KonusmaAdi(kimlik, ad, p.getOrNull(1)?.let(TsvKacis::coz).orEmpty(), p.getOrNull(2)?.toLongOrNull() ?: 0L)
    }

    /** Adı bilinen konuşmalar (ömrü dolmamış). */
    fun adlar(): Map<String, KonusmaAdi> = depo.tablo(KONUSMALAR).mapNotNull { (k, v) -> coz(k, v)?.let { k to it } }.toMap()

    /** Günlük sayılara çevrilmiş son gün; yoksa `null`. */
    fun ozetSonu(): LocalDate? = depo.tablo(OZET)["son"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * Biten günlerin ham satırlarını günlük sayılara çevirir (son çevrilen günden, yoksa ilk ham satırdan; hiçbir gün
     * atlanmaz: atlanan günün ham satırları sayıya dönmeden budanırdı). Yinelenirse aynı satırlar yeniden yazılmaz
     * (defter tekilleştirir). [guvenilenMs] güvenilen saattir (`GozlemToplayici.guvenilenSaat`), telefonun saati
     * değil: yıllar ileri alınmış saatle "biten günler" ileri taşınsaydı, saat düzelince gerçek günler çevrilmiş
     * sayılır, sayıları okunmaz ve ham satırları sayıya dönmeden giderdi.
     */
    fun ozetle(guvenilenMs: Long, dilim: ZoneId) {
        val ilk = depo.ilkAn(Defter.BILDIRIM) ?: return
        val son = gunu(guvenilenMs - OZET_PAYI_MS, dilim).minusDays(1)
        var g = maxOf(ozetSonu()?.plusDays(1) ?: gunu(ilk, dilim), gunu(ilk, dilim))
        if (g.isAfter(son)) return
        val satirlar = ArrayList<HamSatir>()
        while (!g.isAfter(son)) {
            val bas = gunBasi(g, dilim)
            for ((k, l) in ham(bas, gunBasi(g.plusDays(1), dilim)).groupBy { it.paket to it.konusma }) {
                satirlar += HamSatir(bas, "$g\t${TsvKacis.kac(k.first)}\t${k.second ?: "-"}\t${l.size}")
            }
            g = g.plusDays(1)
        }
        depo.ekle(Defter.BILDIRIM_GUN, satirlar)
        depo.tabloYaz(OZET, mapOf("son" to son.toString()))
    }

    /**
     * Ömrü dolanları siler: ham satırlar [HAM_SAKLAMA_GUN], adlar son görülmeden [AD_SAKLAMA_GUN] gün sonra. Önce biten
     * günler sayıya çevrilir (kaynak kapalıyken de: ham satır sayısı kalmadan gitmesin). [guvenilenMs] `null`: saate
     * güvenilmiyor, hiçbir şey çevrilmez ve silinmez.
     */
    fun bakim(dilim: ZoneId, guvenilenMs: Long?) {
        if (guvenilenMs == null) return
        ozetle(guvenilenMs, dilim)
        val sinir = minOf(guvenilenMs - HAM_SAKLAMA_GUN * GUN_MS, ozetSonu()?.let { gunBasi(it.plusDays(1), dilim) } ?: Long.MIN_VALUE)
        if (sinir != Long.MIN_VALUE) depo.buda(Defter.BILDIRIM, sinir)
        // Gelecekte görünen son görülme (saat geri alınmış) güvenilen saate çekilir: ad 90 günden uzun kalmasın.
        val t = depo.tablo(KONUSMALAR)
        val kalan = LinkedHashMap<String, String>()
        for ((k, v) in t) {
            val a = coz(k, v) ?: continue
            if (a.sonMs < guvenilenMs - AD_SAKLAMA_GUN * GUN_MS) continue
            kalan[k] = if (a.sonMs > guvenilenMs) "${TsvKacis.kac(a.ad)}\t${TsvKacis.kac(a.paket)}\t$guvenilenMs" else v
        }
        if (kalan != t) depo.tabloYaz(KONUSMALAR, kalan)
    }

    /**
     * Günlerin sayıları ve kapsamı, [bas]–[bit] (dahil). Günlük sayılara çevrilmiş günler `bildirim-gun`'dan, ötekiler
     * ham satırlardan. Kapsamı sıfır olan ve satırı olmayan gün listede yoktur (bilinmiyor).
     */
    fun gunler(bas: LocalDate, bit: LocalDate, dilim: ZoneId, simdiMs: Long, kapsam: List<Aralik>): List<BildirimGunu> {
        if (bit.isBefore(bas)) return emptyList()
        val sayilar = HashMap<LocalDate, MutableList<BildirimSayisi>>()
        val ozetSonu = ozetSonu()
        if (ozetSonu != null && !bas.isAfter(ozetSonu)) {
            val o = minOf(bit, ozetSonu)
            for (s in depo.oku(Defter.BILDIRIM_GUN, gunBasi(bas, dilim) - GUN_MS, gunBasi(o.plusDays(1), dilim) + GUN_MS)) {
                val p = s.govde.split('\t')
                val t = p.getOrNull(0)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: continue
                if (t.isBefore(bas) || t.isAfter(o)) continue
                val paket = p.getOrNull(1)?.let(TsvKacis::coz)?.takeIf { it.isNotEmpty() } ?: continue
                val n = p.getOrNull(3)?.toIntOrNull() ?: continue
                sayilar.getOrPut(t) { ArrayList() } += BildirimSayisi(paket, p.getOrNull(2)?.takeIf { it.startsWith(KonusmaKimligi.ON) }, n)
            }
        }
        val hamBas = if (ozetSonu != null && !bas.isAfter(ozetSonu)) ozetSonu.plusDays(1) else bas
        if (!hamBas.isAfter(bit)) {
            for ((t, l) in ham(gunBasi(hamBas, dilim), gunBasi(bit.plusDays(1), dilim)).groupBy { gunu(it.anMs, dilim) }) {
                sayilar.getOrPut(t) { ArrayList() } += l.groupBy { it.paket to it.konusma }.map { (k, v) -> BildirimSayisi(k.first, k.second, v.size) }
            }
        }
        val sonuc = ArrayList<BildirimGunu>()
        var g = bas
        while (!g.isAfter(bit)) {
            val gb = gunBasi(g, dilim)
            val gs = gunBasi(g.plusDays(1), dilim)
            val uc = minOf(gs, simdiMs)
            val ortusen = kapsam.sumOf { a -> maxOf(0L, minOf(a.bitMs, uc) - maxOf(a.basMs, gb)) }
            val oran = if (uc > gb) (ortusen.toDouble() / (uc - gb)).coerceIn(0.0, 1.0) else 0.0
            val l = sayilar[g].orEmpty().sortedWith(compareBy({ it.paket }, { it.konusma.orEmpty() }))
            if (oran > 0.0 || l.isNotEmpty()) sonuc += BildirimGunu(g, simdiMs >= gs, oran, l)
            g = g.plusDays(1)
        }
        return sonuc
    }

    /**
     * Bir konuşmanın bütün verisi (ham satırları, günlük sayıları, adı): Ezber'in "Unut"u. [yalnizSay] doğruysa silmez,
     * sayar. Döner: satır sayısı (ad satırı dahil).
     */
    fun konusmayiSil(kimlik: String, yalnizSay: Boolean): Int {
        if (!kimlik.startsWith(KonusmaKimligi.ON)) return 0
        val hamMi = { s: HamSatir -> s.govde.split('\t').getOrNull(2) == kimlik }
        val gunMu = { s: HamSatir -> s.govde.split('\t').getOrNull(2) == kimlik }
        val t = depo.tablo(KONUSMALAR)
        val ad = if (kimlik in t) 1 else 0
        if (yalnizSay) {
            val h = depo.ilkAn(Defter.BILDIRIM)?.let { depo.oku(Defter.BILDIRIM, it, Long.MAX_VALUE).count(hamMi) } ?: 0
            val g = depo.ilkAn(Defter.BILDIRIM_GUN)?.let { depo.oku(Defter.BILDIRIM_GUN, it, Long.MAX_VALUE).count(gunMu) } ?: 0
            return h + g + ad
        }
        val n = depo.ayikla(Defter.BILDIRIM, hamMi) + depo.ayikla(Defter.BILDIRIM_GUN, gunMu)
        if (ad > 0) depo.tabloYaz(KONUSMALAR, t - kimlik)
        return n + ad
    }

    /** Son [sureMs]'deki sayım: (bildirim, ayrı konuşma). */
    fun sonSayim(simdiMs: Long, sureMs: Long): Pair<Int, Int> {
        val l = ham(simdiMs - sureMs, simdiMs + 1)
        return l.size to l.mapNotNull { it.konusma }.toSet().size
    }
}
