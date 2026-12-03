package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.GozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TsvKacis
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Maddenin nesnesine ait ham veriyi sayan ya da silen köprü ("Unut"; EZBER.md §2.5). Nesnenin ayrı ham verisi yoksa
 * (ritim, değişim; rutin.is'in nesnesi kullanıcının kendi ajanda kaydıdır, ona dokunulmaz) 0 döner.
 */
fun interface EzberHamVerisi {
    fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean): Int

    companion object {
        val YOK = EzberHamVerisi { _, _, _ -> 0 }
    }
}

/**
 * Ezber motoru: kullanıcının söylemeden öğrenilenler (EZBER.md §2). Tek giriş noktası; üretimde `Ezber.motor(context)`
 * (`AndroidEzber.kt`), testte sahte girdi ve [dev.eren.ajanda.gozlem.BellekGozlemDeposu] ile doğrudan kurulur.
 * Hiçbir şey telefondan çıkmaz; hesap modelsizdir (kural ve sayım).
 *
 * ## Sayfa (Z2) nasıl okur
 * - [durum]: son hesabı **hesaplamadan** döner (dosya okur, hızlı): [EzberDurumu.maddeler] (önce taze, sonra soluyan;
 *   "Yanlış" denenler yok), [EzberDurumu.eskiler], [EzberDurumu.ogreniyor]. Her [Madde] çizilecek her şeyi taşır:
 *   [Madde.cumle], [Madde.altSatir], [Madde.dayanakMetni], [Madde.cetele], [Madde.isaret], [Madde.hal].
 * - Sayfa açılınca: önce [durum] çizilir, arka planda [gerekirseHesapla] (son hesap [SAYFA_BAYATLIK_MS]'den eskiyse
 *   hesaplar), bitince yeniden çizilir. Saatlik gözlem işi günün ilk çalışmasında [gunlukHesap]'ı çağırır.
 * - Eylemler (hepsi anahtarla, hepsi kalıcı, hepsi anında [durum]'a yansır; hesap gerekmez):
 *   [dogru], [yanlis] (tost: [EzberSesi.YANLIS_TOSTU] + "Geri al" → [isaretiKaldir]), [duzelt] (yalnız
 *   [MaddeTuru.duzeltilebilir]), [unutOnizle] (onay penceresinin sayılı cümlesi) ve [unut], [turuGizle] (bölüm
 *   başlığının menüsü), [ezberiSil] (sayfanın sonu).
 * - Bütün yöntemler eşzamanlıdır ve dosya okur: ana iş parçacığından çağırma. İş parçacığı güvenlidir (tek kilit).
 *
 * ## Yeni sinyal nasıl eklenir (Z3, Z8, Z10 …)
 * 1. Türü [MaddeTuru]'da zaten vardır (yoksa ekle). Günlük girdiyi [EzberGunu]'ne varsayılanlı yeni alan olarak ekle ve
 *    `EzberGozlem.gun`'de gözlem motorunun gününden doldur; bilinmeyen gün `null`/boş kalır, sıfır yazılmaz.
 * 2. [EzberUretici]'yi uygula (sözleşmesi orada) ve [EzberUreticileri.VARSAYILAN]'a ekle. Yaşam döngüsü, işaretler,
 *    "Unut", saklama ve "öğreniyor" kendiliğinden gelir. Yalnız bir sayı değişimi söyleyecekse üretici gerekmez:
 *    [EzberGunu.olcumler]'e anahtar yaz, [DegisimUretici.SINYALLER]'e satır ekle.
 * 3. Nesnenin kendi ham verisi varsa (yer merkezi ve ziyaretleri, konuşma adı ve sayıları, alan adı kayıtları)
 *    [EzberHamVerisi]'nde o tür için say ve sil.
 * 4. Eşiğin her sınırına birim testi; cümleler [EzberSesi.yasakliSozVar] testinden geçer (`EzberSesiTest`).
 *
 * ## Saklananlar (hepsi [depo]'da, `noBackupFilesDir/ezber`: yedeğe ve aktarıma girmez)
 * - `ezber-son`: son hesabın maddeleri (türetilmiş; her hesapta baştan yazılır). Kaynağın geçmişi sonradan silindiyse
 *   (kaynağın elde kalan en eski verisi maddenin dayanağından yeni) madde [durum]'da gösterilmez.
 * - `ezber-isaret`, `ezber-ad`: kullanıcının işaretleri ve düzelttiği adlar. `ezber-ilk`: maddenin ilk görüldüğü gün
 *   (ham veri pencereden çıksa da "… beri" geriye kaymasın diye).
 * - `ezber-unut`: unutulan anahtarların **özeti** (SHA-256; anahtarın kendisi saklanmaz) ve unutma anı. O andan önceki
 *   kanıt o anahtar için bir daha kullanılmaz: madde aynı kanıttan geri gelmez, yalnız yeni kanıt eşiği yeniden
 *   geçerse döner. [ezberiSil] bunu silmez (okunur bir şey içermez; silmek unutulanı geri getirirdi).
 * - `ezber-ayar`: gizlenen türler (tercih; [ezberiSil] silmez).
 */
class EzberMotoru(
    val depo: GozlemDeposu,
    private val girdi: () -> EzberGirdisi,
    private val kaynakBasi: () -> Map<Kaynak, LocalDate>,
    private val saat: () -> ZonedDateTime,
    private val hamVeri: EzberHamVerisi = EzberHamVerisi.YOK,
    val ureticiler: List<EzberUretici> = EzberUreticileri.VARSAYILAN,
) {
    private val ureticiTuru: Map<MaddeTuru, EzberUretici> = ureticiler.flatMap { u -> u.turler.map { it to u } }.toMap()

    // ---- okuma ---------------------------------------------------------------------------------------------------

    /** Son hesabın kullanıcının işaretleriyle görünümü (hesaplamaz). */
    @Synchronized
    fun durum(): EzberDurumu {
        val son = depo.tablo(SON)
        val gizli = gizliTurler()
        val isaretler = isaretler()
        val adlar = depo.tablo(AD)
        val basi = kaynakBasi()
        val simdiMs = simdiMs()
        val hesapGunu = son["#hesap"]?.toLongOrNull()?.let { Instant.ofEpochMilli(it).atZone(saat().zone).toLocalDate() }
        val gorunen = ArrayList<Madde>()
        for ((a, v) in son) {
            if (a.startsWith("#")) continue
            val h = coz(a, v) ?: continue
            if (h.tutan.tur in gizli) continue
            val kb = basi[h.tutan.kaynak]
            if (kb == null || kb.isAfter(h.tutan.dayanak.basGun)) continue
            val i = isaretler[a]
            if (i != null && i.first == Isaret.YANLIS && simdiMs - i.second < YANLIS_GUN * GUN_MS) continue
            val isaret = i?.first?.takeIf { it != Isaret.YANLIS } ?: Isaret.YOK
            gorunen.add(madde(h, isaret, adlar[a]?.takeIf { h.tutan.tur.duzeltilebilir }, hesapGunu))
        }
        val ogren = son["#ogren"]?.split(' ')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }?.let { EzberOgrenme(it[0], it[1]) }
        return EzberDurumu(
            hesapMs = son["#hesap"]?.toLongOrNull(),
            maddeler = gorunen.filter { it.hal != MaddeHali.ESKI },
            eskiler = gorunen.filter { it.hal == MaddeHali.ESKI },
            gizliTurler = gizli,
            ogreniyor = ogren,
        )
    }

    /**
     * Cümle geçmiş zamandadır: madde soluyorsa ya da eskiyse, **veya** taze olsa da hesabın gününde eşiği geçmiyorsa
     * (taze hal üç hafta sürer; o arada "son bir ayda" ya da "-iyorsun" demek kanıtsız olurdu).
     */
    private fun madde(h: EzberHesabi.Hesaplanan, isaret: Isaret, ad: String?, hesapGunu: LocalDate?): Madde {
        val t = if (ad != null) h.tutan.copy(degerler = h.tutan.degerler + ("ad" to ad), nesneAdi = ad) else h.tutan
        val u = ureticiTuru[t.tur]
        val gecmis = h.hal != MaddeHali.TAZE || (hesapGunu != null && h.sonGecisGun.isBefore(hesapGunu))
        val cumle = u?.cumle(t, gecmis).orEmpty()
        val dayanak = EzberSesi.dayanakMetni(t.tur, t.dayanak, h.ilkGun)
        val alt = when (h.hal) {
            MaddeHali.TAZE -> dayanak
            MaddeHali.SOLUYOR -> EzberSesi.SOLUYOR_ALT
            MaddeHali.ESKI -> EzberSesi.ESKI_ALT
        }
        return Madde(
            anahtar = t.anahtar, tur = t.tur, cumle = cumle, dayanakMetni = dayanak, altSatir = alt, dayanak = t.dayanak,
            hal = h.hal, isaret = if (ad != null && isaret == Isaret.YOK) Isaret.DUZELTILDI else isaret,
            ilkGun = h.ilkGun, sonGecisGun = h.sonGecisGun, cetele = t.cetele, nesneAdi = t.nesneAdi, kaynak = t.kaynak,
        )
    }

    // ---- hesap ---------------------------------------------------------------------------------------------------

    /** İki hesap aynı anda koşmaz; hesap sürerken [durum] ve eylemler beklemez (yalnız yazımı bekler). */
    private val hesapKilidi = Any()

    /**
     * Maddeleri ham günlerden baştan hesaplar ve saklar (gözlem motorunun bütün geçmişini okur; ağır). Ağır kısım
     * motor kilidinin dışındadır: sayfa o sırada eldekini çizer. Hesap sürerken unutulan madde sonuca yazılmaz.
     */
    fun hesapla(): EzberDurumu = synchronized(hesapKilidi) {
        val simdi = saat()
        val basMs = simdi.toInstant().toEpochMilli()
        val (gizli, unutlar) = synchronized(this) { gizliTurler() to unutlar(simdi) }
        val g = girdi()
        val sonuc = EzberHesabi.hesapla(g, ureticiler, gizli) { a ->
            unutlar[ozet(a)]?.let { Instant.ofEpochMilli(it).atZone(simdi.zone).toLocalDate().plusDays(1) }
        }
        synchronized(this) {
            val simdiUnut = depo.tablo(UNUT)
            // İlk gün: saklanan daha eskiyse ve o gün kaynağın verisi hâlâ elde tutuluyorsa o (pencere kaysa da geri kaymasın).
            val eskiIlk = depo.tablo(ILK)
            val maddeler = sonuc.maddeler.filter { h -> (simdiUnut[ozet(h.anahtar)]?.toLongOrNull() ?: Long.MIN_VALUE) < basMs }.map { h ->
                val s = eskiIlk[h.anahtar]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                val kb = g.kaynakBasi[h.tutan.kaynak]
                if (s != null && kb != null && !s.isBefore(kb) && s.isBefore(h.ilkGun)) h.copy(ilkGun = s) else h
            }
            depo.tabloYaz(ILK, maddeler.associate { it.anahtar to it.ilkGun.toString() })
            val son = LinkedHashMap<String, String>()
            son["#hesap"] = basMs.toString()
            sonuc.ogreniyor?.let { son["#ogren"] = "${it.eldekiGun} ${it.gerekenGun}" }
            for (h in maddeler) son[h.anahtar] = kodla(h)
            depo.tabloYaz(SON, son)
            // Süresi dolan "Yanlış" işaretleri düşer (madde yeniden işaretsiz görünür).
            val isaretTablosu = depo.tablo(ISARET)
            val kalan = isaretTablosu.filter { (_, v) -> isaretCoz(v)?.let { it.first != Isaret.YANLIS || basMs - it.second < YANLIS_GUN * GUN_MS } ?: false }
            if (kalan.size != isaretTablosu.size) depo.tabloYaz(ISARET, kalan)
            durum()
        }
    }

    private fun sonHesapMs(): Long? = synchronized(this) { depo.tablo(SON)["#hesap"]?.toLongOrNull() }

    /** Sayfa açılınca: son hesap [bayatlikMs]'den eskiyse (ya da hiç yoksa) hesaplar; değilse eldekini döner. */
    fun gerekirseHesapla(bayatlikMs: Long = SAYFA_BAYATLIK_MS): EzberDurumu {
        val son = sonHesapMs()
        return if (son == null || simdiMs() - son >= bayatlikMs) hesapla() else durum()
    }

    /** Saatlik işten: bugün hiç hesaplanmadıysa hesaplar. Döner: hesapladı mı. */
    fun gunlukHesap(): Boolean {
        val simdi = saat()
        val son = sonHesapMs()
        if (son != null && Instant.ofEpochMilli(son).atZone(simdi.zone).toLocalDate() == simdi.toLocalDate()) return false
        hesapla()
        return true
    }

    // ---- kullanıcının eli ----------------------------------------------------------------------------------------

    /** "Doğru": madde bir tik alır; başka hiçbir hesabı değiştirmez. */
    @Synchronized
    fun dogru(anahtar: String) = isaretYaz(anahtar, Isaret.DOGRU)

    /** "Yanlış": madde [YANLIS_GUN] gün gösterilmez; ham veri silinmez. */
    @Synchronized
    fun yanlis(anahtar: String) = isaretYaz(anahtar, Isaret.YANLIS)

    /** İşareti kaldırır ("Yanlış"ın "Geri al"ı; "Doğru"yu geri çekmek). Düzeltilen ad kalır. */
    @Synchronized
    fun isaretiKaldir(anahtar: String) {
        val t = depo.tablo(ISARET)
        if (anahtar in t) depo.tabloYaz(ISARET, t - anahtar)
    }

    /**
     * "Düzelt": adlı nesnenin adını kullanıcının adıyla değiştirir; [ad] `null` ya da boşsa eski ad döner. Yalnız
     * [MaddeTuru.duzeltilebilir] türlerde ve son hesapta olan maddede; döner: uygulandı mı. Ad telefonda kalır.
     */
    @Synchronized
    fun duzelt(anahtar: String, ad: String?): Boolean {
        val h = depo.tablo(SON)[anahtar]?.let { coz(anahtar, it) } ?: return false
        if (!h.tutan.tur.duzeltilebilir) return false
        val t = depo.tablo(AD)
        val temiz = ad?.trim()?.replace(Regex("\\s+"), " ")?.takeIf { it.isNotEmpty() }
        depo.tabloYaz(AD, if (temiz == null) t - anahtar else t + (anahtar to temiz))
        return true
    }

    /** "Unut"un onay penceresi: ne silineceği, sayıyla. Hiçbir şey silmez. */
    @Synchronized
    fun unutOnizle(anahtar: String): UnutOzeti {
        val n = nesne(anahtar)?.let { (tur, ad) -> hamVeri.nesneVerisi(tur, ad, sil = false) } ?: 0
        return UnutOzeti(anahtar, n, EzberSesi.unutOnayi(n))
    }

    /**
     * "Unut": maddenin nesnesine ait ham veri ([EzberHamVerisi]) silinir, madde son hesaptan, işaretinden, adından ve
     * ilk gününden düşer; anahtarın unutma anı (özetiyle) yazılır: o güne dek olan kanıt bu madde için bir daha
     * kullanılmaz. İdempotenttir.
     */
    @Synchronized
    fun unut(anahtar: String): UnutOzeti {
        val n = nesne(anahtar)?.let { (tur, ad) -> hamVeri.nesneVerisi(tur, ad, sil = true) } ?: 0
        val simdi = simdiMs()
        depo.tabloYaz(UNUT, depo.tablo(UNUT) + (ozet(anahtar) to simdi.toString()))
        for (tablo in listOf(SON, ISARET, AD, ILK)) {
            val t = depo.tablo(tablo)
            if (anahtar in t) depo.tabloYaz(tablo, t - anahtar)
        }
        return UnutOzeti(anahtar, n, EzberSesi.unutuldu(n))
    }

    /** "Bu tür maddeyi gösterme" ve geri alması. Gizli tür hiç üretilmez; işaretleri kalır. */
    @Synchronized
    fun turuGizle(tur: MaddeTuru, gizli: Boolean) {
        val s = gizliTurler().toMutableSet()
        if (gizli) s.add(tur) else s.remove(tur)
        val t = depo.tablo(AYAR)
        depo.tabloYaz(AYAR, if (s.isEmpty()) t - GIZLI else t + (GIZLI to s.joinToString(",") { it.kod }))
    }

    @Synchronized
    fun gizliTurler(): Set<MaddeTuru> =
        depo.tablo(AYAR)[GIZLI]?.split(',')?.mapNotNull { MaddeTuru.koddan(it) }?.toSet().orEmpty()

    /**
     * "Ezberi sil" (EZBER.md §2.5): bütün işaretler, düzeltilen adlar, ilk günler ve son hesap silinir; ham kaynak
     * verisi kalır (madde sonraki hesapta işaretsiz yeniden çıkabilir). Kalanlar: unutma özetleri (okunur bilgi
     * taşımaz; silinseler unutulan maddeler eski kanıttan geri gelirdi) ve gizlenen türler (tercih). Sonraki dilimler
     * kendi tablolarını (fişler, kökenler, notlar) buraya ekler.
     */
    @Synchronized
    fun ezberiSil() {
        for (t in listOf(SON, ISARET, AD, ILK)) depo.tabloYaz(t, emptyMap())
    }

    // ---- iç ------------------------------------------------------------------------------------------------------

    private fun simdiMs(): Long = saat().toInstant().toEpochMilli()

    private fun nesne(anahtar: String): Pair<MaddeTuru, String?>? =
        depo.tablo(SON)[anahtar]?.let { coz(anahtar, it) }?.let { it.tutan.tur to it.tutan.nesneAdi }

    private fun isaretYaz(anahtar: String, i: Isaret) {
        depo.tabloYaz(ISARET, depo.tablo(ISARET) + (anahtar to "${i.kod}\t${simdiMs()}"))
    }

    private fun isaretCoz(v: String): Pair<Isaret, Long>? {
        val p = v.split('\t')
        val i = Isaret.koddan(p.getOrNull(0).orEmpty()) ?: return null
        return i to (p.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    private fun isaretler(): Map<String, Pair<Isaret, Long>> = depo.tablo(ISARET).mapNotNull { (a, v) -> isaretCoz(v)?.let { a to it } }.toMap()

    /** Unutma anları (özet → ms); kanıt penceresinin ötesine düşenler budanır. */
    private fun unutlar(simdi: ZonedDateTime): Map<String, Long> {
        val t = depo.tablo(UNUT)
        val sinir = simdi.toInstant().toEpochMilli() - UNUT_OMRU_GUN * GUN_MS
        val m = t.mapNotNull { (k, v) -> v.toLongOrNull()?.let { k to it } }.toMap().filterValues { it >= sinir }
        if (m.size != t.size) depo.tabloYaz(UNUT, m.mapValues { it.value.toString() })
        return m
    }

    private fun kodla(h: EzberHesabi.Hesaplanan): String {
        val t = h.tutan
        val d = t.dayanak
        val alanlar = listOf(
            t.tur.kod, t.kaynak.anahtar, h.hal.kod, h.ilkGun.toString(), h.sonGecisGun.toString(),
            d.gozlenen.toString(), d.tutan.toString(), d.birim.name, d.basGun.toString(), d.sonGun.toString(),
            t.cetele.joinToString("") { if (it) "1" else "0" }, t.nesneAdi ?: "\u0000",
        ) + t.degerler.flatMap { listOf(it.key, it.value) }
        return alanlar.joinToString("\t") { TsvKacis.kac(it) }
    }

    /** Bozuk ya da bilinmeyen türden satır `null` (atlanır; sonraki hesap yeniden yazar). */
    private fun coz(anahtar: String, v: String): EzberHesabi.Hesaplanan? = runCatching {
        val p = v.split('\t').map { TsvKacis.coz(it) }
        val tur = MaddeTuru.koddan(p[0])!!
        val dayanak = Dayanak(p[5].toInt(), p[6].toInt(), DayanakBirimi.valueOf(p[7]), LocalDate.parse(p[8]), LocalDate.parse(p[9]))
        val degerler = LinkedHashMap<String, String>()
        var i = 12
        while (i + 1 < p.size) {
            degerler[p[i]] = p[i + 1]
            i += 2
        }
        val t = Tutan(
            anahtar = anahtar, tur = tur, kaynak = Kaynak.anahtardan(p[1])!!, dayanak = dayanak, degerler = degerler,
            cetele = p[10].map { it == '1' }, nesneAdi = p[11].takeIf { it != "\u0000" },
        )
        EzberHesabi.Hesaplanan(t, MaddeHali.koddan(p[2])!!, LocalDate.parse(p[3]), LocalDate.parse(p[4]))
    }.getOrNull()

    companion object {
        const val SON = "ezber-son"
        const val ISARET = "ezber-isaret"
        const val AD = "ezber-ad"
        const val ILK = "ezber-ilk"
        const val UNUT = "ezber-unut"
        const val AYAR = "ezber-ayar"
        private const val GIZLI = "gizli"

        /** "Yanlış" denen anahtarın gösterilmediği süre (EZBER.md §2.5). */
        const val YANLIS_GUN = 90L

        /** Sayfa açılınca son hesap bundan eskiyse yeniden hesaplanır (EZBER.md §2.3). */
        const val SAYFA_BAYATLIK_MS = 6 * 3_600_000L

        /** Unutma özeti bu kadar gün tutulur: bundan eski kanıt zaten hiçbir pencereye girmez. */
        const val UNUT_OMRU_GUN = EzberHesabi.GIRDI_GUN + 7

        private const val GUN_MS = 86_400_000L

        /** Anahtarın özeti (unutma tablosu anahtarın kendisini saklamaz). */
        fun ozet(anahtar: String): String =
            MessageDigest.getInstance("SHA-256").digest(anahtar.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
