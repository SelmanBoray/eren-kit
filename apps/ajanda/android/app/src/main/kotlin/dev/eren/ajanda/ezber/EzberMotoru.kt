package dev.eren.ajanda.ezber

import dev.eren.ajanda.gozlem.GozlemDeposu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TsvKacis
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Maddenin nesnesine ait ham veriyi sayan ya da silen köprü ("Unut"; EZBER.md §2.5). Nesnenin ayrı ham verisi yoksa
 * (ritim, değişim; rutin.is'in nesnesi kullanıcının kendi ajanda kaydıdır, ona dokunulmaz) 0 döner.
 */
fun interface EzberHamVerisi {
    fun nesneVerisi(tur: MaddeTuru, nesne: String?, sil: Boolean): Int

    /**
     * [tur]'de "Unut" maddenin bütün kanıtını siler mi (medya: adın bütün ad satırları; oturumlar adsız kalır). Öyleyse
     * motor unutma özeti yazmaz: aynı kanıt artık yoktur, özet yalnız anahtarı (adı) saklamış olurdu.
     */
    fun kanitiSiler(tur: MaddeTuru): Boolean = false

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
 *   [Madde.cumle], [Madde.altSatir], [Madde.dayanakMetni], [Madde.cetele], [Madde.isaret], [Madde.hal]. Cümledeki adlar
 *   “…” içindedir; yasak söz taşıyan cümle hiç gelmez.
 * - Sayfa açılınca: önce [durum] çizilir, arka planda [gerekirseHesapla] (son hesap [SAYFA_BAYATLIK_MS]'den eskiyse
 *   hesaplar), bitince yeniden çizilir. Saatlik gözlem işi günün ilk çalışmasında [gunlukHesap]'ı çağırır.
 * - Eylemler (hepsi anahtarla, hepsi kalıcı, hepsi anında [durum]'a yansır; hesap gerekmez):
 *   [dogru], [yanlis] (tost: [EzberSesi.YANLIS_TOSTU] + "Geri al" → [isaretiKaldir]), [duzelt] (yalnız
 *   [MaddeTuru.duzeltilebilir]), [unutOnizle] (onay penceresinin sayılı cümlesi) ve [unut], [turuGizle] (bölüm
 *   başlığının menüsü), [ezberiSil] (sayfanın sonu).
 * - Bütün yöntemler eşzamanlıdır ve dosya okur: ana iş parçacığından çağırma. İş parçacığı güvenlidir.
 * - **Hesap ağırdır** ([hesapla], [gerekirseHesapla], [gunlukHesap]: gözlem motorunun ~290 gününü okur; soğuk süreçte
 *   günleri ham satırlardan kurar). Yalnız `Ezber.yurutucu`'da çağır, **asla** `Gozlem.yurutucu`'da değil: Kulis'in
 *   çizimi o tek iş parçacığını bekler. [durum] ve eylemler hesabı beklemez (yalnız sonucun yazımını).
 *
 * ## Silme yolları (hepsi Ezber'in deposuna anında ulaşır)
 * - "Kulis geçmişini sil" ve bir kaynağın silinmesi: gözlem motoru `GozlemMotoru.kaynagiSil`'de [kaynakSilindi]'yi
 *   çağırır (Android'de `Gozlem.motor` kurulurken bağlanır; ekranın ayrıca bir şey çağırması gerekmez).
 * - Medya adlarının saklama süresi dolunca: madde sonraki hesapta çıkmaz; "Doğru" işareti maddesiyle düşer.
 * - Hassas tür ([MaddeTuru.hassas]: `ilgi.arama`, sözcük taşır): sorguların 90 günü dolunca madde [durum]'da
 *   gösterilmez ve sonraki hesapta çıkmaz; "Yanlış" maddeyi diskten de siler ([yanlis]); bilgisayar verisinin
 *   silinmesi ("Kulis geçmişini sil" dahil) "Yanlış" işaretini de götürür; "Unut" sözcüğü taşıyan bütün sorguları
 *   siler (`EzberGozlem.HamVeri`). Hassas madde telefondan çıkmaz: günlük özete, bildirime, pencere öğesine, gün
 *   anlatısına girmez (sayfa dışındaki okuyucu yalnız `EzberDurumu.telefondanCikabilir`'i okur); sayfa sözcüğü yalnız
 *   kullanıcı isteyince açar. "Yanlış"ın anı sözcüğün geçtiği son gündür: tuzsuz özet o günün aramasından uzun
 *   yaşamaz. Ömrü dolan hassas madde ve işaret [durum]'da da diskten silinir (günlük hesap beklenmez).
 *   Silinen arama ve site geri gelmez: PC'deki kopyası (en çok 60 gün) günlük kimliği değişince, imleç geri dönünce
 *   ya da PC'ye yeniden eşleşince baştan gelse de telefon onu yeniden yazmaz (`PcKanalKaydi.atilirMi`: PC başına
 *   teslim ufku; silinen sözcük ya da alan adı hiçbir yerde tutulmaz). Açık kalan: PC'nin henüz teslim etmediği,
 *   "Unut"tan önce yapılmış eşleşen aramalar sonraki çekmede gelir (telefon onları hiç görmemişti; sözleşmede tek
 *   sözcüğü ya da alan adını PC'de silen çerçeve yok).
 * - "Unut" ve "Ezberi sil": aşağıda.
 *
 * ## Yeni sinyal nasıl eklenir (Z3, Z8, Z10 …)
 * 1. Türü [MaddeTuru]'da zaten vardır (yoksa ekle). Günlük girdiyi [EzberGunu]'ne varsayılanlı yeni alan olarak ekle ve
 *    `EzberGozlem.gun`'de gözlem motorunun gününden doldur; bilinmeyen gün `null`/boş kalır, sıfır yazılmaz.
 * 2. [EzberUretici]'yi uygula (sözleşmesi orada; değeri anahtarda olmayan tür [EzberUretici.ayniSoz]'u yazar) ve
 *    [EzberUreticileri.VARSAYILAN]'a ekle. Yaşam döngüsü, işaretler, "Unut", saklama ve "öğreniyor" kendiliğinden
 *    gelir. Yalnız bir sayı değişimi söyleyecekse üretici gerekmez: [EzberGunu.olcumler]'e anahtar yaz,
 *    [DegisimUretici.SINYALLER]'e satır ekle.
 * 3. Nesnenin kendi ham verisi varsa (yer merkezi ve ziyaretleri, konuşma adı ve sayıları, alan adı kayıtları)
 *    [EzberHamVerisi]'nde o tür için say ve sil; silme bütün kanıtı götürüyorsa [EzberHamVerisi.kanitiSiler].
 * 4. Eşiğin her sınırına birim testi; cümleler [EzberSesi.yasakliSozVar] testinden geçer (`EzberSesiTest`).
 *
 * ## Saklananlar (hepsi [depo]'da, `noBackupFilesDir/ezber`: yedeğe ve aktarıma girmez)
 * - `ezber-son`: son hesabın maddeleri (türetilmiş; her hesapta baştan yazılır; kaynağı silinince o kaynağınkiler
 *   hemen düşer). Kaynağın geçmişi sonradan silindiyse madde [durum]'da da gösterilmez.
 * - `ezber-ilk`: maddenin ilk günü ve onu doğrulayan hesabın günü (pencere kaysa da "… beri" ileri kaymasın). Yalnız
 *   koşu bakılan en eski güne dek kesintisiz sürüyorsa ve önceki hesap bu hesabın penceresine değiyorsa kullanılır.
 * - `ezber-isaret`: işaretler, anahtarın **özetiyle** (anahtar adı taşıyabilir: `ilgi.medya:<ad>`). "Doğru" yalnız
 *   verildiği cümlenin koşusunda görünür ve o koşu bitince (cümle değişti, madde listeden düştü, kaynağı silindi)
 *   silinir. "Yanlış" [YANLIS_GUN] gün sonra düşer; kaynak silinse de kalır (tercihtir).
 * - `ezber-ad`: düzeltilen adlar; madde listeden düşünce (gizli tür hariç) silinir.
 * - `ezber-unut`: unutulan anahtarların özeti (SHA-256, tuzsuz: anahtarı tahmin eden doğrulayabilir; bu yüzden yalnız
 *   kanıtı duran türlerde yazılır), unutma anı ve kaynağı. O andan önceki kanıt o anahtar için bir daha kullanılmaz.
 *   Kanıtı silinen türde (medya) yazılmaz. Kaynağın unutmadan önceki verisi kalmayınca ya da [UNUT_OMRU_GUN] sonra
 *   düşer. [ezberiSil] bunu silmez (silmek unutulanı eski kanıttan geri getirirdi).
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

    /** Süren hesap sırasında unutulan anahtarlar ve silinen kaynaklar (bellekte; hesap bunları yazmaz). Kilit: `this`. */
    private val araUnutlar = HashSet<String>()
    private val araSilinenler = HashSet<Kaynak>()

    // ---- okuma ---------------------------------------------------------------------------------------------------

    /** Son hesabın kullanıcının işaretleriyle görünümü (hesaplamaz). */
    @Synchronized
    fun durum(): EzberDurumu {
        val son = depo.tablo(SON)
        val gizli = gizliTurler()
        val isaretler = isaretler()
        val adlar = depo.tablo(AD)
        val basi = kaynakBasi()
        val simdi = saat()
        val simdiMs = simdi.toInstant().toEpochMilli()
        val hesapGunu = son["#hesap"]?.toLongOrNull()?.let { gun(it, simdi.zone) }
        val gorunen = ArrayList<Madde>()
        val hassasSayi = HashMap<String, Int>()
        val omruDolan = ArrayList<String>()
        for ((a, v) in son) {
            if (a.startsWith("#")) continue
            val h = coz(a, v) ?: continue
            // Hassas madde (arama sözcüğü) sorgularının ömrünü aşmaz: dayanağı süresi dolan güne uzanıyorsa gösterilmez
            // ve hesap beklenmeden diskten de silinir (aşağıda).
            if (h.tutan.tur.hassas && h.tutan.dayanak.basGun.isBefore(EzberHesabi.hassasBasi(simdi.toLocalDate()))) {
                omruDolan += a
                continue
            }
            if (h.tutan.tur in gizli) continue
            val kb = basi[h.tutan.kaynak]
            if (kb == null || kb.isAfter(h.tutan.dayanak.basGun)) continue
            if (h.tutan.tur.hassas) hassasSayi[a] = h.tutan.degerler["n"]?.toIntOrNull() ?: 0
            val i = isaretler[ozet(a)]
            if (i != null && i.isaret == Isaret.YANLIS && simdiMs - i.ms < YANLIS_GUN * GUN_MS) continue
            val dogru = i != null && i.isaret == Isaret.DOGRU && dogruGecerli(i, h, simdi.zone)
            val m = madde(h, if (dogru) Isaret.DOGRU else Isaret.YOK, adlar[a]?.takeIf { h.tutan.tur.duzeltilebilir }, hesapGunu)
            // Şablonun kendi sözü yasaksa (adlar muaf) madde hiç gösterilmez: kural yalnız testte kalmasın.
            if (EzberSesi.yasakliSozVar(m.cumle) != null || EzberSesi.yasakliSozVar(m.dayanakMetni) != null) continue
            gorunen.add(m)
        }
        hassasBuda(omruDolan, isaretler, simdiMs)
        // Gizli sözcükler anahtar (alfabe) sırasıyla dizilmez: sıra sözcük hakkında bilgi verirdi. Yerlerinde kalırlar,
        // kendi aralarında sayıya göre (eşitlikte özetle) dizilir.
        val yerler = gorunen.indices.filter { gorunen[it].tur.hassas }
        val dizili = yerler.map { gorunen[it] }.sortedWith(compareBy({ -(hassasSayi[it.anahtar] ?: 0) }, { -it.dayanak.tutan }, { ozet(it.anahtar) }))
        for ((i, y) in yerler.withIndex()) gorunen[y] = dizili[i]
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
     * (taze hal üç hafta sürer; o arada "son bir ayda" ya da "-iyorsun" demek kanıtsız olurdu). Geçmiş zamanlı maddenin
     * kanıt satırı "… beri" değil, aralıktır.
     */
    private fun madde(h: EzberHesabi.Hesaplanan, isaret: Isaret, ad: String?, hesapGunu: LocalDate?): Madde {
        val t = if (ad != null) h.tutan.copy(degerler = h.tutan.degerler + ("ad" to ad), nesneAdi = ad) else h.tutan
        val u = ureticiTuru[t.tur]
        val gecmis = h.hal != MaddeHali.TAZE || (hesapGunu != null && h.sonGecisGun.isBefore(hesapGunu))
        val bugun = hesapGunu ?: h.sonGecisGun
        val cumle = u?.cumle(t, gecmis, bugun).orEmpty()
        val dayanak = EzberSesi.dayanakMetni(t.tur, t.dayanak, h.ilkGun, bugun, if (gecmis) h.sonGecisGun else null)
        val alt = when (h.hal) {
            MaddeHali.TAZE -> dayanak
            MaddeHali.SOLUYOR -> EzberSesi.SOLUYOR_ALT
            MaddeHali.ESKI -> EzberSesi.ESKI_ALT
        }
        return Madde(
            anahtar = t.anahtar, tur = t.tur, cumle = cumle, dayanakMetni = dayanak, altSatir = alt, dayanak = t.dayanak,
            hal = h.hal, isaret = if (ad != null && isaret == Isaret.YOK) Isaret.DUZELTILDI else isaret,
            ilkGun = h.ilkGun, sonGecisGun = h.sonGecisGun, cetele = t.cetele, nesneAdi = t.nesneAdi, kaynak = t.kaynak,
            ortuluCumle = u?.ortuluCumle(t, gecmis, bugun),
        )
    }

    // ---- hesap ---------------------------------------------------------------------------------------------------

    /** İki hesap aynı anda koşmaz; hesap sürerken [durum] ve eylemler beklemez (yalnız yazımı bekler). */
    private val hesapKilidi = Any()

    /**
     * Maddeleri ham günlerden baştan hesaplar ve saklar (gözlem motorunun bütün geçmişini okur; ağır, bkz. sınıf
     * belgesi). Ağır kısım motor kilidinin dışındadır: sayfa o sırada eldekini çizer. Hesap sürerken unutulan madde
     * ve silinen kaynağın maddeleri sonuca yazılmaz.
     */
    fun hesapla(): EzberDurumu = synchronized(hesapKilidi) {
        val simdi = saat()
        val basMs = simdi.toInstant().toEpochMilli()
        val (gizli, unutlar) = synchronized(this) {
            araUnutlar.clear()
            araSilinenler.clear()
            gizliTurler() to unutlar(simdi, kaynakBasi())
        }
        val g = girdi()
        val sonuc = EzberHesabi.hesapla(g, ureticiler, gizli) { a -> unutlar[ozet(a)]?.let { gun(it, simdi.zone).plusDays(1) } }
        synchronized(this) {
            val hesapGunu = simdi.toLocalDate()
            val eskiIlk = depo.tablo(ILK)
            val isr = isaretler()
            // "Yanlış" denen hassas madde diske de yazılmaz (sözcük yalnız ham sorguda kalır; `yanlis`).
            fun yanlisHassas(h: EzberHesabi.Hesaplanan): Boolean = h.tutan.tur.hassas &&
                isr[ozet(h.anahtar)]?.let { it.isaret == Isaret.YANLIS && basMs - it.ms < YANLIS_GUN * GUN_MS } == true
            val maddeler = sonuc.maddeler
                .filter { h -> h.anahtar !in araUnutlar && h.tutan.kaynak !in araSilinenler && !yanlisHassas(h) }
                .map { h -> ilkGunuUzat(h, eskiIlk[h.anahtar], g.kaynakBasi) }
            depo.tabloYaz(ILK, maddeler.associate { it.anahtar to "${it.ilkGun}\t$hesapGunu" })
            val son = LinkedHashMap<String, String>()
            son["#hesap"] = basMs.toString()
            sonuc.ogreniyor?.let { son["#ogren"] = "${it.eldekiGun} ${it.gerekenGun}" }
            for (h in maddeler) son[h.anahtar] = kodla(h)
            depo.tabloYaz(SON, son)
            isaretleriBuda(maddeler, gizli, basMs, simdi.zone)
            val adlar = depo.tablo(AD)
            val anahtarlar = maddeler.map { it.anahtar }.toSet()
            val kalanAd = adlar.filterKeys { it in anahtarlar || turu(it) in gizli }
            if (kalanAd.size != adlar.size) depo.tabloYaz(AD, kalanAd)
            araUnutlar.clear()
            araSilinenler.clear()
            durum()
        }
    }

    /**
     * Saklanan ilk gün yalnız şunlar birlikte doğruysa kullanılır: koşu bakılan en eski güne dek sürüyor
     * ([EzberHesabi.Hesaplanan.acikBas]), saklanan gün daha eski, kaynağın o günkü verisi hâlâ elde ve onu doğrulayan
     * önceki hesap bu hesabın penceresine değiyor (arada doğrulanmamış bir boşluk yok).
     */
    private fun ilkGunuUzat(h: EzberHesabi.Hesaplanan, kayit: String?, basi: Map<Kaynak, LocalDate>): EzberHesabi.Hesaplanan {
        val acik = h.acikBas ?: return h
        val p = kayit?.split('\t') ?: return h
        val s = p.getOrNull(0)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return h
        val dogrulayan = p.getOrNull(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return h
        val kb = basi[h.tutan.kaynak] ?: return h
        return if (s.isBefore(h.ilkGun) && !s.isBefore(kb) && !dogrulayan.isBefore(acik)) h.copy(ilkGun = s) else h
    }

    /** "Yanlış" süresi dolunca, "Doğru" koşusu bitince düşer (gizli türün "Doğru"su kalır: madde üretilmiyor yalnız). */
    private fun isaretleriBuda(maddeler: List<EzberHesabi.Hesaplanan>, gizli: Set<MaddeTuru>, simdiMs: Long, dilim: ZoneId) {
        val t = depo.tablo(ISARET)
        val ozetle = maddeler.associateBy { ozet(it.anahtar) }
        val kalan = t.filter { (o, v) ->
            val i = isaretCoz(v) ?: return@filter false
            when (i.isaret) {
                Isaret.YANLIS -> simdiMs - i.ms < YANLIS_GUN * GUN_MS
                Isaret.DOGRU -> (i.tur != null && i.tur in gizli) || ozetle[o]?.let { dogruGecerli(i, it, dilim) } == true
                else -> false
            }
        }
        if (kalan.size != t.size) depo.tabloYaz(ISARET, kalan)
    }

    /**
     * Ömrü dolan hassas maddeyi ([omruDolan]) son hesaptan ve ilk günlerden, süresi dolan hassas "Yanlış" işaretini
     * işaret tablosundan siler: sözcük (ve özeti) diskte sorgunun ömründen uzun kalmaz, günlük hesabı beklemez.
     * [durum] her okumada çağırır; yazım yalnız silinecek bir şey varsa olur. Kilit: `this`.
     */
    private fun hassasBuda(omruDolan: List<String>, isaretler: Map<String, IsaretKaydi>, simdiMs: Long) {
        if (omruDolan.isNotEmpty()) {
            for (tablo in listOf(SON, ILK)) {
                val t = depo.tablo(tablo)
                val kalan = t - omruDolan.toSet()
                if (kalan.size != t.size) depo.tabloYaz(tablo, kalan)
            }
        }
        val dolan = isaretler.filter { (_, i) -> i.tur?.hassas == true && i.isaret == Isaret.YANLIS && simdiMs - i.ms >= YANLIS_GUN * GUN_MS }.keys
        if (dolan.isNotEmpty()) depo.tabloYaz(ISARET, depo.tablo(ISARET) - dolan)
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
        if (son != null && gun(son, simdi.zone) == simdi.toLocalDate()) return false
        hesapla()
        return true
    }

    // ---- kullanıcının eli ----------------------------------------------------------------------------------------

    /**
     * "Doğru": madde bir tik alır; başka hiçbir hesabı değiştirmez. Tik o cümleye verilmiştir: cümle değişirse
     * (ör. uyanma saati kaydı) ya da madde koşusu bitip yeniden başlarsa görünmez ve işaret silinir.
     */
    @Synchronized
    fun dogru(anahtar: String) = isaretYaz(anahtar, Isaret.DOGRU)

    /**
     * "Yanlış": madde [YANLIS_GUN] gün gösterilmez; ham veri silinmez. Hassas türde ([MaddeTuru.hassas], arama sözcüğü)
     * ayrıca madde son hesaptan, ilk günlerden ve adlardan hemen silinir ve hesap onu yazmaz: sözcük diskte yalnız ham
     * sorguda kalır. İşaretin süresi orada dayanağın son gününden sayılır: sorgular silindiğinde (90 gün) işaret de düşer.
     * "Geri al" için satır yalnız bellekte tutulur.
     */
    @Synchronized
    fun yanlis(anahtar: String) {
        if (turu(anahtar)?.hassas != true) return isaretYaz(anahtar, Isaret.YANLIS)
        val satir = depo.tablo(SON)[anahtar]
        val simdi = saat()
        // İşaretin anı sözcüğün geçtiği son gündür (pencerenin sonu değil): özet, sözcüğü taşıyan son aramadan uzun yaşamaz.
        val ms = satir?.let { coz(anahtar, it) }?.let { h ->
            val gun = h.tutan.degerler[IlgiAramaUretici.SON_GORULME]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?.takeIf { !it.isAfter(h.tutan.dayanak.sonGun) } ?: h.tutan.dayanak.sonGun
            minOf(simdi.toInstant().toEpochMilli(), gun.atStartOfDay(simdi.zone).toInstant().toEpochMilli())
        }
        isaretYaz(anahtar, Isaret.YANLIS, ms ?: simdi.toInstant().toEpochMilli())
        if (satir != null) geriAlinacak[anahtar] = satir
        for (tablo in listOf(SON, AD, ILK)) {
            val t = depo.tablo(tablo)
            if (anahtar in t) depo.tabloYaz(tablo, t - anahtar)
        }
    }

    /** İşareti kaldırır ("Yanlış"ın "Geri al"ı; "Doğru"yu geri çekmek). Düzeltilen ad kalır. */
    @Synchronized
    fun isaretiKaldir(anahtar: String) {
        val t = depo.tablo(ISARET)
        val o = ozet(anahtar)
        if (o in t) depo.tabloYaz(ISARET, t - o)
        // Hassas maddenin "Yanlış"ı geri alındı: bellekteki satır yerine döner (süreç öldüyse sonraki hesap yazar).
        geriAlinacak.remove(anahtar)?.let { satir ->
            val son = depo.tablo(SON)
            if (anahtar !in son) depo.tabloYaz(SON, son + (anahtar to satir))
        }
    }

    /** Hassas maddenin "Yanlış"la silinen satırı, "Geri al" için; yalnız bellekte. Kilit: `this`. */
    private val geriAlinacak = HashMap<String, String>()

    /**
     * "Düzelt": adlı nesnenin adını kullanıcının adıyla değiştirir; [ad] `null` ya da boşsa eski ad döner. Yalnız
     * [MaddeTuru.duzeltilebilir] türlerde ve son hesapta olan maddede; döner: uygulandı mı. Ad telefonda kalır.
     */
    @Synchronized
    fun duzelt(anahtar: String, ad: String?): Boolean {
        val h = depo.tablo(SON)[anahtar]?.let { coz(anahtar, it) } ?: return false
        if (!h.tutan.tur.duzeltilebilir) return false
        val t = depo.tablo(AD)
        val temiz = ad?.let(EzberSesi::ad)?.takeIf { it.isNotEmpty() }
        depo.tabloYaz(AD, if (temiz == null) t - anahtar else t + (anahtar to temiz))
        return true
    }

    /** "Unut"un onay penceresi: ne silineceği, sayıyla. Hiçbir şey silmez. */
    @Synchronized
    fun unutOnizle(anahtar: String): UnutOzeti {
        val n = nesne(anahtar)
        val sayi = n.tur?.let { hamVeri.nesneVerisi(it, n.ad, sil = false) } ?: 0
        return UnutOzeti(anahtar, sayi, if (sayi == 0 && !n.sonda) EzberSesi.UNUT_YOK_ONAY else EzberSesi.unutOnayi(sayi))
    }

    /**
     * "Unut": maddenin nesnesine ait ham veri ([EzberHamVerisi]) silinir, madde son hesaptan, işaretinden, adından ve
     * ilk gününden düşer. Kanıtı duran türde anahtarın unutma anı (özetiyle) yazılır: o güne dek olan kanıt bu madde
     * için bir daha kullanılmaz; kanıtı silinen türde ([EzberHamVerisi.kanitiSiler]) yazılmaz. Madde son hesapta yoksa
     * (sayfa eski hesabı çiziyordu) cümle bir şey silindiğini söylemez. İdempotenttir.
     */
    @Synchronized
    fun unut(anahtar: String): UnutOzeti {
        val n = nesne(anahtar)
        val sayi = n.tur?.let { hamVeri.nesneVerisi(it, n.ad, sil = true) } ?: 0
        val simdi = simdiMs()
        araUnutlar.add(anahtar)
        geriAlinacak.remove(anahtar)
        val o = ozet(anahtar)
        val unut = depo.tablo(UNUT)
        val yeni = if (n.tur != null && hamVeri.kanitiSiler(n.tur)) unut - o else unut + (o to "$simdi\t${n.kaynak?.anahtar.orEmpty()}")
        if (yeni != unut) depo.tabloYaz(UNUT, yeni)
        for (tablo in listOf(SON, AD, ILK)) {
            val t = depo.tablo(tablo)
            if (anahtar in t) depo.tabloYaz(tablo, t - anahtar)
        }
        val i = depo.tablo(ISARET)
        if (o in i) depo.tabloYaz(ISARET, i - o)
        val metin = when {
            sayi > 0 -> EzberSesi.unutuldu(sayi)
            n.sonda -> EzberSesi.unutuldu(0)
            else -> EzberSesi.UNUT_YOK
        }
        return UnutOzeti(anahtar, sayi, metin)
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
     * Gözlem motoru [k]'nin verisini sildi ("Kulis geçmişini sil" ya da kaynağın silinmesi; `GozlemMotoru.kaynakSilinince`).
     * O kaynağa dayanan maddeler son hesaptan, ilk günlerden ve düzeltilen adlardan, "Doğru" işaretleri işaret
     * tablosundan hemen silinir; unutmadan önceki kanıtı kalmayan unutma özetleri düşer. Süren bir hesap bu kaynağın
     * maddesini yazmaz. Kalanlar: "Yanlış" işaretleri (tercih; yalnız özet, [YANLIS_GUN] günle sınırlı) ve gizli
     * türler. [kaynakBasi] silmeden sonraki durumu söylemelidir. İdempotenttir.
     */
    @Synchronized
    fun kaynakSilindi(k: Kaynak) {
        araSilinenler.add(k)
        val son = depo.tablo(SON)
        val giden = son.filter { (a, v) -> !a.startsWith("#") && coz(a, v)?.tutan?.kaynak == k }.keys
        if (giden.isNotEmpty()) depo.tabloYaz(SON, son - giden)
        for (ad in listOf(AD, ILK)) {
            val t = depo.tablo(ad)
            val kalan = t - giden
            if (kalan.size != t.size) depo.tabloYaz(ad, kalan)
        }
        val i = depo.tablo(ISARET)
        // Hassas türün (arama sözcüğü) "Yanlış"ı da gider: özet sözcükten türer, sorgularla birlikte silinir.
        val kalanIsaret = i.filterValues { v ->
            isaretCoz(v)?.let { !(it.isaret == Isaret.DOGRU && it.kaynak == k) && !(k == Kaynak.PC && it.tur?.hassas == true) } ?: false
        }
        if (k == Kaynak.PC) geriAlinacak.keys.removeAll { turu(it)?.hassas == true }
        if (kalanIsaret.size != i.size) depo.tabloYaz(ISARET, kalanIsaret)
        unutlar(saat(), kaynakBasi())
    }

    /**
     * "Ezberi sil" (EZBER.md §2.5): bütün işaretler, düzeltilen adlar, ilk günler ve son hesap silinir; ham kaynak
     * verisi kalır (madde sonraki hesapta işaretsiz yeniden çıkabilir). Kalanlar: unutma özetleri (silinseler unutulan
     * maddeler eski kanıttan geri gelirdi) ve gizlenen türler (tercih). Sonraki dilimler kendi tablolarını (fişler,
     * kökenler, notlar) buraya ekler.
     */
    @Synchronized
    fun ezberiSil() {
        for (t in listOf(SON, ISARET, AD, ILK)) depo.tabloYaz(t, emptyMap())
        geriAlinacak.clear()
    }

    // ---- iç ------------------------------------------------------------------------------------------------------

    private fun simdiMs(): Long = saat().toInstant().toEpochMilli()

    private fun gun(ms: Long, dilim: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(dilim).toLocalDate()

    private fun turu(anahtar: String): MaddeTuru? = MaddeTuru.koddan(anahtar.substringBefore(':'))

    /** Anahtarın türü, ham verideki nesnesi, kaynağı (biliniyorsa) ve son hesapta olup olmadığı. */
    private class Nesne(val tur: MaddeTuru?, val ad: String?, val kaynak: Kaynak?, val sonda: Boolean)

    /**
     * Medyada nesne anahtarın kendisidir (`ilgi.medya:<normal ad>`; cümledeki ad kısaltılmış olabilir): madde son
     * hesaptan düşmüş olsa da "Unut" adın ham verisine ulaşır.
     */
    private fun nesne(anahtar: String): Nesne {
        val h = depo.tablo(SON)[anahtar]?.let { coz(anahtar, it) }
        val tur = h?.tutan?.tur ?: turu(anahtar)
        // Konuşmada nesne kimliktir (`konusma:k_…`; ad ham veride ayrı tabloda durur).
        // Sitede alan adı, aramada sözcük: ikisi de anahtarın kendisidir.
        val anahtarNesne = tur == MaddeTuru.ILGI_MEDYA || tur == MaddeTuru.KONUSMA || tur == MaddeTuru.ILGI_SITE || tur == MaddeTuru.ILGI_ARAMA
        val ad = if (anahtarNesne) anahtar.substringAfter(':') else h?.tutan?.nesneAdi
        return Nesne(tur, ad, h?.tutan?.kaynak, h != null)
    }

    private class IsaretKaydi(val isaret: Isaret, val ms: Long, val kaynak: Kaynak?, val tur: MaddeTuru?)

    /** "Doğru" bu koşuya verildi mi: koşu işaretin gününde zaten sürüyordu. */
    private fun dogruGecerli(i: IsaretKaydi, h: EzberHesabi.Hesaplanan, dilim: ZoneId): Boolean = !h.ilkGun.isAfter(gun(i.ms, dilim))

    private fun isaretYaz(anahtar: String, i: Isaret, ms: Long = simdiMs()) {
        val n = nesne(anahtar)
        val deger = listOf(i.kod, ms.toString(), n.kaynak?.anahtar.orEmpty(), n.tur?.kod.orEmpty()).joinToString("\t")
        depo.tabloYaz(ISARET, depo.tablo(ISARET) + (ozet(anahtar) to deger))
    }

    private fun isaretCoz(v: String): IsaretKaydi? {
        val p = v.split('\t')
        val i = Isaret.koddan(p.getOrNull(0).orEmpty()) ?: return null
        return IsaretKaydi(
            i, p.getOrNull(1)?.toLongOrNull() ?: 0L,
            p.getOrNull(2)?.let { Kaynak.anahtardan(it) }, p.getOrNull(3)?.let { MaddeTuru.koddan(it) },
        )
    }

    private fun isaretler(): Map<String, IsaretKaydi> = depo.tablo(ISARET).mapNotNull { (o, v) -> isaretCoz(v)?.let { o to it } }.toMap()

    /**
     * Unutma anları (özet → ms). Budanır: [UNUT_OMRU_GUN]'den eskiler (o kanıt hiçbir pencereye girmez) ve kaynağın
     * unutma gününe dek olan verisi artık elde olmayanlar (koruyacakları kanıt yok).
     */
    private fun unutlar(simdi: ZonedDateTime, basi: Map<Kaynak, LocalDate>): Map<String, Long> {
        val t = depo.tablo(UNUT)
        val sinir = simdi.toInstant().toEpochMilli() - UNUT_OMRU_GUN * GUN_MS
        val m = LinkedHashMap<String, Long>()
        val kalan = t.filter { (o, v) ->
            val p = v.split('\t')
            val ms = p.getOrNull(0)?.toLongOrNull() ?: return@filter false
            if (ms < sinir) return@filter false
            val k = p.getOrNull(1)?.let { Kaynak.anahtardan(it) }
            if (k != null) {
                val kb = basi[k]
                if (kb == null || kb.isAfter(gun(ms, simdi.zone))) return@filter false
            }
            m[o] = ms
            true
        }
        if (kalan.size != t.size) depo.tabloYaz(UNUT, kalan)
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

        /** Anahtarın özeti (işaret ve unutma tabloları anahtarın kendisini saklamaz). */
        fun ozet(anahtar: String): String =
            MessageDigest.getInstance("SHA-256").digest(anahtar.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
