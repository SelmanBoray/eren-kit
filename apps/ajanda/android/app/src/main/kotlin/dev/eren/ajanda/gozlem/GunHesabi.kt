package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Bir kaynağın günü kapsayan geniş aralıktaki satırları ve kaynağın gözlediği dönem.
 * @property kapsam gözlenen tek dönem (kesintisiz gözlem).
 * @property kapsamlar gözlem kesintiliyse (kaynak kapatılıp açıldı, silindi, uzun süre okunamadı) gözlenen
 *   dönemlerin hepsi; verilmişse [kapsam] yerine bu kullanılır. Dönemler arası boşluk gözlenmemiştir: oradan ekran
 *   süresi, telefonsuz ara, uyku ya da adım çıkarılmaz.
 * @property ilkGozlemMs kaynağın gözlenmeye başladığı an (bütün dönemlerinin ilkinin başı; veri silindiyse silmeden
 *   sonraki ilk gözlem). Yalnız [kapsamlar] kaynağın bütün dönemlerini taşımıyorsa verilir (çalan medyada motor güne
 *   yalnız o günün penceresine değen dönemleri verir); verilmemişse verilen dönemlerin ilkinin başıdır.
 */
data class KaynakVerisi<T>(val satirlar: List<T>, val kapsam: Aralik?, val kapsamlar: List<Aralik>? = null, val ilkGozlemMs: Long? = null) {
    /** Gözlenen dönemler (boş olmayanlar), eskiden yeniye. */
    val donemler: List<Aralik> get() = (kapsamlar ?: listOfNotNull(kapsam)).filter { it.sureMs > 0 }.sortedBy { it.basMs }

    /** Kaynağın gözlenmeye başladığı an ([GunHalkasi.gozlemBasi]); hiç gözlenmediyse `null`. */
    val gozlemBasi: Long? get() = ilkGozlemMs ?: donemler.firstOrNull()?.basMs

    /**
     * Tek dönemde bütün satırlarla (eski davranış), kesintili gözlemde her dönem yalnız kendi satırlarıyla hesaplanır:
     * dönemin son okuması ile sonraki dönemin ilk okuması arası köprü kurulmaz.
     */
    internal fun <R> donemBasina(an: (T) -> Long, hesap: (List<T>, Aralik?) -> List<R>): List<R> {
        val d = donemler
        return if (d.size <= 1) hesap(satirlar, d.firstOrNull() ?: kapsam)
        else d.flatMap { p -> hesap(satirlar.filter { an(it) in p.basMs..p.bitMs }, p) }
    }
}

/**
 * Ajandanın günü: günün öğeleri ([AjandaOkuyucu.gun]), bütün kayıtlar ve motorun iş olayları (hepsi).
 * @property bitmisGorulen kimlik -> işin bitmiş olarak ilk görüldüğü andaki güncelleme anı (motorun ajanda izinden,
 *   [GozlemKayitlari.bitmisGorulenler]). Bitişi günlükte olmayan tekrarsız işin tahmini bitiş anıdır; boşsa kaydın
 *   şimdiki güncelleme anı kullanılır.
 */
data class AjandaVerisi(
    val gunun: List<AjandaIsi>,
    val tumu: List<AjandaIsi>,
    val olaylar: List<IsOlayi>,
    val bitmisGorulen: Map<String, Long> = emptyMap(),
) {
    /** Günden bağımsız dizinler; motor aynı okumadan çok gün hesaplarken tek dizini paylaştırır. */
    internal var dizin: AjandaDizini? = null

    internal fun dizini(): AjandaDizini = dizin ?: AjandaDizini(tumu, olaylar).also { dizin = it }
}

/** Günlükteki bir bitiş. [anMs] `null`: bittiği görüldü ama anı bilinmiyor ([IsOlayTuru.BITTI_ANSIZ]). */
internal data class Bitis(val anMs: Long?, val kesin: Boolean)

/** Ajanda verisinin günden bağımsız dizinleri ([tumu] ve [olaylar] için bir kez kurulur). */
internal class AjandaDizini(tumu: List<AjandaIsi>, olaylar: List<IsOlayi>) {
    /** Kimlik başına son geçerli bitiş (yeniden açılan ya da iptal edilen bitiş `null`). */
    val bitisler: Map<String, Bitis?> = GunHesabi.gunlukBitisleri(olaylar)

    /** Kimlik -> kayıt. */
    val tumu: Map<String, AjandaIsi> = HashMap<String, AjandaIsi>().also { m -> for (i in tumu) m[i.kimlik] = i }

    /** `kayitId` -> kayıt (tekrar örneğinin başlığı ve saati için serisi). */
    val seri: Map<String, AjandaIsi> = HashMap<String, AjandaIsi>().also { m -> for (i in tumu) if (i.kayitId !in m) m[i.kayitId] = i }

    /** Bitmiş ama bitişi günlükte olmayan tekrarsız kayıtlar. */
    val gunluksuzBitmis: List<AjandaIsi> = tumu.filter {
        !it.tekrarli && it.ornekTarihi == null && it.durum == IsDurumu.TAMAM && bitisler[it.kimlik] == null
    }.distinctBy { it.kimlik }

    val ertelemeSirali: List<IsOlayi> = olaylar.filter { it.tur == IsOlayTuru.ERTELENDI }.sortedBy { it.anMs }
    val ertelemeler: Map<String, List<IsOlayi>> = ertelemeSirali.groupBy { it.kimlik }
}

/**
 * Bir günün hesabının girdisi. Kaynak `null`: çalışmıyor (kapalı ya da izinsiz). Ekran ve adım satırları günün
 * öncesini ve sonrasını da kapsamalıdır (önceki ve sonraki gecenin uykusu için [GunHesabi.ONCE_MS], [GunHesabi.SONRA_MS]).
 */
data class GunGirdisi(
    val tarih: LocalDate,
    val dilim: ZoneId,
    val simdiMs: Long,
    val ekran: KaynakVerisi<EkranOlayi>?,
    val uygulamalar: Map<String, UygulamaBilgisi>,
    val adim: KaynakVerisi<AdimOrnegi>?,
    val sarj: KaynakVerisi<SarjOlayi>?,
    val ajanda: AjandaVerisi?,
    /** Çalan medya; `null`: kaynak çalışmıyor. */
    val medya: MedyaVerisi? = null,
    /** PC kayıtları (`PcHesabi.kt`); `null`: PC kaynağı çalışmıyor. */
    val pc: PcVerisi? = null,
)

/**
 * Günün hesabı (saf). Kurallar:
 * - **Ekran oturumu**: ekran açılışından kapanışına (kilit açma, açılış ve kapanış olayları eksik akışı onarır); en
 *   çok [AZAMI_OTURUM_MS]. Ekran olayı hiç yoksa (Android 9 öncesi) uygulama öne/arkaya olaylarından kurulur.
 *   Oturumun içinde öndeki uygulama [EkranDilimi] olur; kilit ekranı dilimin paketi `null`.
 * - **El alma**: günde başlayan oturum. **Kilit açma**: kilit ekranı kalkışı (kilitsiz telefonda bilinmez: `null`).
 * - **Uyku**: gecenin ekranı kapalı en uzun bloğu (en az [UYKU_EN_AZ_MS]; [KISA_UYANIS_MS]'den kısa göz atmalar bloğu
 *   bölmez); uyanış 03:00-14:00 arası, başlangıç önceki gün 17:00'den sonra. Şarj güveni artırır, adım düşürür.
 *   Kapsamın başına dayanan blok sayılmaz (ne zaman başladığı bilinmez).
 * - **Odak**: 06:00'dan sonra, uyku dışında telefona dokunulmayan en az [ODAK_ESIGI_DK] dakikalık ara; içinde
 *   dakikada [HAREKET_DAKIKA_ADIM] adımdan çok varsa hareketli.
 * - **Adım**: ardışık iki okumanın farkı aralığa eşit dağıtılır. Yeniden başlatma (açılış numarası değişti, açılıştan
 *   beri süre ya da sayaç geriledi) sayacı sıfırlar: yeni sayaç açılıştan bu yana sayılır. Aralığın süresi
 *   `elapsedRealtime` farkından gelir (duvar saati değişse de doğru). İlk okuma yalnız taban olur. İki okuma arası
 *   [ADIM_KABA_ARALIK_MS]'den uzunsa adımın ne zaman atıldığı bilinmez: saatlere dağıtılmaz; günün toplamına uyanık
 *   süreyle orantılı tahminle girer ve gün sınırını aşan kısmı [GunOzeti.adimBelirsiz]'dir.
 * - **Kapsam**: kaynağın gözlendiği dönemler ([KaynakVerisi.kapsamlar]). Kullanıcının kaynağı kapalı tuttuğu ya da
 *   sildiği dönem gözlenmemiştir: oradan sıfır ekran süresi, telefonsuz ara, uyku ya da adım çıkmaz (bilinmez).
 * - **Medya**: oturumlar [MedyaHesabi]'ndan; ekran süresine **eklenmez** (ekran kapalıyken çalan dinlemedir).
 *   Dinleyicinin bağlı olmadığı aralar kapsam dışıdır.
 * - **İşler**: bitiş anı motorun olay günlüğünden. Günlükte yoksa (motor bitişi görmedi): tekrarsız kayıtta bitmiş
 *   görüldüğü andaki güncelleme anı (tahmini; plan satırında yalnız planlanan günün içindeyse); tekrar örneğinde an
 *   bilinmez (örnek serinin güncelleme anını taşır), iş yalnız kendi gününde ansız sayılır. Kaydın şimdiki durumu
 *   bitmiş değilse (yeniden açıldı) bitiş sayılmaz. Not ve taslak plana girmez.
 */
object GunHesabi {
    const val AZAMI_OTURUM_MS = 6 * 3_600_000L
    const val KISA_UYANIS_MS = 5 * 60_000L
    const val UYKU_EN_AZ_MS = 3 * 3_600_000L
    const val ODAK_ESIGI_DK = 30

    /** Son toplama bu kadar yeniyse kapsamın sonuna dayanan uyku "sürüyor" sayılır. */
    const val SURUYOR_PAYI_MS = 2 * 3_600_000L
    const val ZAMANINDA_PAYI_DK = 15
    /** Dakikada bu kadar adım (saatte 1.500) hareket sayılır; ev içi gezinme bunun altında kalır. */
    const val HAREKET_DAKIKA_ADIM = 25
    const val SAATLIK_AZAMI_ADIM = 15_000
    private const val DK = 60_000L
    private const val SA = 3_600_000L

    /** Günün öncesinden ve sonrasından okunacak pay (önceki ve sonraki gecenin uykusu). */
    const val ONCE_MS = 18 * SA
    const val SONRA_MS = 15 * SA

    data class Sonuc(val halka: GunHalkasi, val ozet: GunOzeti, val plan: PlanGercek?)

    internal data class Oturum(val basMs: Long, val bitMs: Long)

    /**
     * Günün bütün hesabı: telefon kaynaklarının kısmı ([telefon]) ve onun üstüne ajanda kısmı ([ajandaYenile]). İkisi
     * ayrıdır: ajanda kayıtları değişince motor yalnız ikinciyi yineler (ham satırlar yeniden okunmaz).
     */
    fun hesapla(g: GunGirdisi): Sonuc = ajandaYenile(telefon(g), g)

    private class EkranDonemi(val kapsam: Aralik, val oturumlar: List<Oturum>)

    /** Ekran, adım ve şarjdan günün hesabı; ajandaya bağlı alanlar boştur ([ajandaYenile] doldurur). */
    private fun telefon(g: GunGirdisi): Sonuc {
        val gunBasi = g.tarih.atStartOfDay(g.dilim).toInstant().toEpochMilli()
        val gunSonu = g.tarih.plusDays(1).atStartOfDay(g.dilim).toInstant().toEpochMilli()
        val gun = Aralik(gunBasi, gunSonu)
        val tamamlandi = g.simdiMs >= gunSonu
        val gozlenen = Aralik(gunBasi, minOf(gunSonu, maxOf(gunBasi + 1, g.simdiMs)))

        // ---- kapsam: kaynağın gözlendiği dönemlerin günle kesişimi (kapatılan, silinen dönem dışarıda kalır)
        val kapsam = LinkedHashMap<Kaynak, Aralik>()
        val kapsamlar = LinkedHashMap<Kaynak, List<Aralik>>()
        val kapsamOrani = LinkedHashMap<Kaynak, Double>()
        val gozlemBasi = LinkedHashMap<Kaynak, Long>()
        fun kapsamYaz(k: Kaynak, v: KaynakVerisi<*>) {
            val kesler = v.donemler.mapNotNull { it.kesisim(gozlenen) }
            if (kesler.isNotEmpty()) {
                kapsam[k] = kesler.maxBy { it.sureMs }
                kapsamlar[k] = kesler
            }
            kapsamOrani[k] = kesler.sumOf { it.sureMs }.toDouble() / gozlenen.sureMs
            v.gozlemBasi?.let { gozlemBasi[k] = it }
        }
        g.ekran?.let { kapsamYaz(Kaynak.EKRAN, it) }
        g.adim?.let { kapsamYaz(Kaynak.ADIM, it) }
        g.sarj?.let { kapsamYaz(Kaynak.SARJ, it) }
        g.medya?.let { kapsamYaz(Kaynak.MEDYA, it.olaylar) }
        // PC: bilinen dönemler `pc_hal` ile dilimlerin birleşimi (PcHesabi); telefon hesabına yalnız uykuda karışır.
        val pcGun = g.pc?.let { PcHesabi.gun(it, gun, gozlenen) }
        if (pcGun != null) {
            if (pcGun.kapsamlar.isNotEmpty()) {
                kapsam[Kaynak.PC] = pcGun.kapsamlar.maxBy { it.sureMs }
                kapsamlar[Kaynak.PC] = pcGun.kapsamlar
            }
            kapsamOrani[Kaynak.PC] = pcGun.kapsamlar.sumOf { it.sureMs }.toDouble() / gozlenen.sureMs
            pcGun.gozlemBasi?.let { gozlemBasi[Kaynak.PC] = it }
        }
        val pcUyaniklik = pcGun?.takeIf { !it.saat.uyusmuyor }?.uyaniklik.orEmpty()

        // ---- medya: oturumlar güne kırpılır; ekran hesabına karışmaz
        val medyaVar = g.medya != null && kapsam.containsKey(Kaynak.MEDYA)
        val medya = if (medyaVar) {
            MedyaHesabi.oturumlar(g.medya!!).mapNotNull { o ->
                val b = maxOf(o.basMs, gunBasi)
                val s = minOf(o.bitMs, gunSonu)
                if (s > b) o.copy(basMs = b, bitMs = s) else null
            }
        } else emptyList()

        // ---- adım ve şarj (uyku ve odak bunları kullanır)
        val adimAraliklari = g.adim?.let { v -> v.donemBasina({ it.anMs }) { satirlar, _ -> adimAraliklari(satirlar) } }.orEmpty()
        val adimVar = g.adim != null && kapsam.containsKey(Kaynak.ADIM)
        val adimDilimleri = if (adimVar) saatlikAdim(adimAraliklari, g.tarih, g.dilim) else emptyList()
        val tumSarj = g.sarj?.let { v -> v.donemBasina({ it.anMs }) { satirlar, donem -> sarjDilimleri(satirlar, donem) } }.orEmpty()
        val sarjDilimleri = tumSarj.mapNotNull { it.kesisim(gun) }

        // ---- ekran, uyku, odak (her gözlem dönemi kendi içinde: dönemler arası boşluk "ekran kapalı" değildir)
        val ekranDonemleri = g.ekran?.let { v -> v.donemler.ifEmpty { listOfNotNull(v.kapsam) } }.orEmpty()
        val ekranVar = g.ekran != null && ekranDonemleri.isNotEmpty() && kapsam.containsKey(Kaynak.EKRAN)
        val olaylar = g.ekran?.satirlar.orEmpty().sortedBy { it.anMs }
        val ekranParcalari = if (ekranDonemleri.size <= 1) {
            ekranDonemleri.map { EkranDonemi(it, oturumlar(olaylar, it.bitMs, it.basMs)) }
        } else {
            ekranDonemleri.map { d -> EkranDonemi(d, oturumlar(olaylar.filter { it.anMs in d.basMs..d.bitMs }, d.bitMs, d.basMs)) }
        }
        val oturumlar = ekranParcalari.flatMap { it.oturumlar }.sortedBy { it.basMs }
        val dilimler = if (ekranVar) {
            dilimler(oturumlar, olaylar, g.uygulamalar).mapNotNull { d ->
                val b = maxOf(d.basMs, gunBasi)
                val s = minOf(d.bitMs, gunSonu)
                if (s > b) d.copy(basMs = b, bitMs = s) else null
            }
        } else emptyList()
        fun uyku(uyanisGunu: LocalDate): UykuTahmini? = ekranParcalari
            .mapNotNull { uykuBul(it.oturumlar, it.kapsam, uyanisGunu, g.dilim, tumSarj, adimAraliklari, g.simdiMs) }
            .maxByOrNull { it.bitMs - it.basMs }
        // Telefonun bloğu ("ilk el alma" ve "son kullanım" bundan) ve PC kullanımı çıkarılmış uyku (§6.5).
        val hamSabah = if (ekranVar) uyku(g.tarih) else null
        val hamAksam = if (ekranVar && tamamlandi) uyku(g.tarih.plusDays(1)) else null
        val sabahUyku = PcHesabi.uykuDuzelt(hamSabah, pcUyaniklik)
        val aksamUyku = PcHesabi.uykuDuzelt(hamAksam, pcUyaniklik)
        val uykular = listOfNotNull(sabahUyku, aksamUyku).filter { it.bitMs > gunBasi && it.basMs < gunSonu }.distinct()
        val gunOturumlari = oturumlar.filter { it.basMs in gunBasi until gunSonu }
        val elAlmalar = if (ekranVar) gunOturumlari.map { it.basMs } else emptyList()
        val kilitBilinir = olaylar.any { it.tur == EkranOlayTuru.KILIT_ACILDI || it.tur == EkranOlayTuru.KILITLENDI }
        val kilitAcmalar = if (ekranVar) olaylar.filter { it.tur == EkranOlayTuru.KILIT_ACILDI && it.anMs in gunBasi until gunSonu }.map { it.anMs } else emptyList()
        val odaklar = if (ekranVar) {
            ekranParcalari.flatMap {
                odakBloklari(it.oturumlar, it.kapsam, g.tarih, g.dilim, gozlenen, listOfNotNull(sabahUyku, aksamUyku), adimAraliklari, g.adim != null)
            }.sortedBy { it.basMs }
        } else emptyList()

        // ---- günün adımı: kısa aralıklar eşit dağılımla; uzun (kaba) aralıklar bütünüyle gün içindeyse tam, gün
        // sınırını aşıyorsa uyanık geçen süreyle orantılı tahmin (bilinen uyku dışarıda) ve "belirsiz" işaretli.
        val uykuAraliklari = listOfNotNull(sabahUyku, aksamUyku).filter { it.guven != Guven.DUSUK }.map { Aralik(it.basMs, it.bitMs) }.distinct()
        val kabalar = adimAraliklari.filter { kaba(it) && Aralik(it.basMs, it.bitMs).kesisim(gun) != null }
        val kabaPaylar = kabalar.map { d -> if (icinde(d, gun)) d.adim.toDouble() else kabaPay(d, gun, uykuAraliklari) }
        val belirsizPay = kabalar.indices.filter { !icinde(kabalar[it], gun) }.sumOf { kabaPaylar[it] }
        // Günle kesişen okuma aralığı yoksa (yalnız taban okuması, ya da o gün okunmadı) adım bilinmez.
        val gunAdim = if (adimVar && adimAraliklari.any { Aralik(it.basMs, maxOf(it.bitMs, it.basMs + 1)).kesisim(gun) != null }) {
            (adimAraliklari.sumOf { kesinPay(it, gun) } + belirsizPay).roundToInt()
        } else null
        val kabaAdimlar = if (adimVar) {
            kabalar.mapIndexed { n, d -> AdimDilimi(maxOf(d.basMs, gunBasi), minOf(d.bitMs, gunSonu), kabaPaylar[n].roundToInt()) }
        } else emptyList()

        val halka = GunHalkasi(
            tarih = g.tarih,
            dilim = g.dilim,
            basMs = gunBasi,
            bitMs = gunSonu,
            simdiMs = g.simdiMs,
            ekranDilimleri = dilimler,
            elAlmalar = elAlmalar,
            kilitAcmalar = kilitAcmalar,
            bitenIsler = emptyList(),
            adimDilimleri = adimDilimleri,
            uykular = uykular,
            sarjDilimleri = sarjDilimleri,
            odakBloklari = odaklar,
            kapsam = kapsam,
            kapsamlar = kapsamlar,
            kabaAdimlar = kabaAdimlar,
            medya = medya,
            gozlemBasi = gozlemBasi,
            pcDilimleri = pcGun?.dilimler.orEmpty(),
            pcHalleri = pcGun?.haller.orEmpty(),
            pcMedya = pcGun?.medya.orEmpty(),
            pcSaatUyusmuyor = pcGun?.saat?.uyusmuyor ?: false,
        )

        // ---- özet
        val ekranMs = dilimler.sumOf { it.sureMs }
        val paketSure = dilimler.filter { it.paket != null && it.tur?.sayilir != false }.groupBy { it.paket!! }
            .map { (p, l) -> p to l.sumOf { it.sureMs } }
            .sortedByDescending { it.second }
        val enCok = paketSure.map { (p, ms) ->
            val b = g.uygulamalar[p]
            UygulamaSuresi(p, b?.ad ?: UygulamaTurleri.BILINMEYEN_AD, b?.tur ?: UygulamaTurleri.tur(p, null), dakika(ms))
        }.filter { it.dakika >= 1 }.take(EN_COK_UYGULAMA)
        val turSure = dilimler.filter { it.tur != null }.groupBy { it.tur!! }
            .map { (t, l) -> TurSuresi(t, dakika(l.sumOf { it.sureMs })) }
            .filter { it.dakika >= 1 }
            .sortedByDescending { it.dakika }
        val dort = ZonedDateTime.of(g.tarih, LocalTime.of(4, 0), g.dilim).toInstant().toEpochMilli()
        val ilkElAlmaMs = when {
            !ekranVar -> null
            hamSabah != null && !hamSabah.suruyor && hamSabah.bitMs in gunBasi until gunSonu -> hamSabah.bitMs
            else -> gunOturumlari.firstOrNull { it.basMs >= dort }?.basMs
        }
        val ogle = ZonedDateTime.of(g.tarih, LocalTime.NOON, g.dilim).toInstant().toEpochMilli()
        val sonKullanimMs = when {
            !ekranVar || !tamamlandi -> null
            hamAksam != null && hamAksam.basMs >= ogle -> hamAksam.basMs
            else -> oturumlar.filter { it.bitMs in (ogle + 1)..gunSonu }.maxOfOrNull { it.bitMs }
        }
        val ozet = GunOzeti(
            tarih = g.tarih,
            tamamlandi = tamamlandi,
            kapsam = kapsamOrani,
            ekranDk = if (ekranVar) dakika(ekranMs) else null,
            elAlma = if (ekranVar) elAlmalar.size else null,
            kilitAcma = if (ekranVar && kilitBilinir) kilitAcmalar.size else null,
            ilkElAlma = ilkElAlmaMs?.let { halka.yerel(it) },
            sonKullanim = sonKullanimMs?.let { halka.yerel(it) },
            enCokUygulamalar = enCok,
            turSureleri = turSure,
            odakDk = if (ekranVar) odaklar.sumOf { it.sureDk } else null,
            enUzunOdakDk = if (ekranVar) (odaklar.maxOfOrNull { it.sureDk } ?: 0) else null,
            odakSayisi = if (ekranVar) odaklar.size else null,
            uyku = sabahUyku,
            adim = gunAdim,
            sarjDk = if (g.sarj != null && kapsam.containsKey(Kaynak.SARJ)) dakika(sarjDilimleri.sumOf { it.sureMs }) else null,
            planliIs = null,
            planliBiten = null,
            kalanIs = null,
            bitenIs = null,
            zamanindaBiten = null,
            gecBiten = null,
            ortalamaFarkDk = null,
            erteleme = null,
            aksamEkranDk = if (ekranVar && tamamlandi) {
                val aksam = Aralik(ZonedDateTime.of(g.tarih, LocalTime.of(18, 0), g.dilim).toInstant().toEpochMilli(), gunSonu)
                dakika(dilimler.sumOf { d -> Aralik(d.basMs, d.bitMs).kesisim(aksam)?.sureMs ?: 0L })
            } else null,
            adimBelirsiz = if (gunAdim != null) belirsizPay.roundToInt() else null,
            medyaDk = if (medyaVar) dakika(MedyaHesabi.toplamMs(medya, gun)) else null,
            pc = pcGun?.let { p ->
                PcHesabi.ozet(p, g.dilim, if (ekranVar) dilimler.map { Aralik(it.basMs, it.bitMs) } else null, if (ekranVar) kapsamlar[Kaynak.EKRAN].orEmpty() else null)
            },
        )
        return Sonuc(halka, ozet, null)
    }

    /**
     * [s]'nin ajandaya bağlı alanlarını [g]'nin ajandasıyla yeniden kurar (biten işler, plan ile gerçek, ajanda
     * sayıları ve ajanda kapsamı); telefon alanlarına dokunmaz. `hesapla(g)` ile aynı sonucu verir.
     */
    internal fun ajandaYenile(s: Sonuc, g: GunGirdisi): Sonuc {
        val h = s.halka
        val gun = Aralik(h.basMs, h.bitMs)
        val gozlenen = Aralik(h.basMs, minOf(h.bitMs, maxOf(h.basMs + 1, g.simdiMs)))
        val a = g.ajanda
        // Henüz başlamamış günde biten iş olmaz (önceden işaretlenmiş örnek o gün gelince sayılır).
        val bitenler = a?.takeIf { g.simdiMs > h.basMs }?.let { bitenIsler(it, gun, g.dilim) }.orEmpty()
        val plan = a?.let { planGercek(it, g.tarih, g.dilim, gun) }

        val kapsam = LinkedHashMap(h.kapsam).apply { remove(Kaynak.AJANDA) }
        val kapsamlar = LinkedHashMap(h.kapsamlar).apply { remove(Kaynak.AJANDA) }
        val kapsamOrani = LinkedHashMap(s.ozet.kapsam).apply { remove(Kaynak.AJANDA) }
        // Ajanda her an okunur; gelecek gün yine de gözlenmemiş sayılır.
        if (a != null && g.simdiMs > h.basMs) {
            kapsam[Kaynak.AJANDA] = gozlenen
            kapsamlar[Kaynak.AJANDA] = listOf(gozlenen)
            kapsamOrani[Kaynak.AJANDA] = 1.0
        } else if (a != null) kapsamOrani[Kaynak.AJANDA] = 0.0

        val halka = h.copy(bitenIsler = bitenler, kapsam = kapsam, kapsamlar = kapsamlar)
        val ozet = s.ozet.copy(
            kapsam = kapsamOrani,
            planliIs = plan?.planli,
            planliBiten = plan?.biten,
            kalanIs = plan?.kalan,
            bitenIs = if (a != null) bitenler.size else null,
            zamanindaBiten = plan?.zamaninda,
            gecBiten = plan?.gec,
            ortalamaFarkDk = plan?.ortalamaFarkDk,
            erteleme = plan?.ertelemeSayisi,
            bitisDakikalari = bitenler.filter { it.kesin && it.anMs != null }.map { duvarDakikasi(halka.yerel(it.anMs!!), g.tarih) },
            saatliFarklar = plan?.satirlar.orEmpty()
                .filter { it.durum == IsDurumu.TAMAM && it.planSaati != null && it.bitisKesin && it.farkDk != null }
                .map { SaatliFark(it.planSaati!!.hour * 60 + it.planSaati.minute, it.farkDk!!) },
            // Bitiş anı bilinmeyen bitmiş iş ne tuttu ne kaçtı: plan tutma sayımına girmez.
            saatliIs = plan?.satirlar?.count { it.planSaati != null && it.durum != IsDurumu.IPTAL && !(it.durum == IsDurumu.TAMAM && it.farkDk == null) },
            vaktindeBiten = plan?.satirlar?.count { vaktinde(it) },
            tarihsizBiten = if (a != null) bitenler.count { it.planMs == null } else null,
            gozlenenBiten = if (a != null) bitenler.count { it.gozlendi } else null,
        )
        return Sonuc(halka, ozet, plan)
    }

    const val EN_COK_UYGULAMA = 5

    /**
     * İki adım okuması arası bundan uzunsa aralık "kaba"dır: adımın aralığın neresinde atıldığı bilinmez. Kaba
     * aralık saatlere dağıtılmaz, hareket ve uyku tahminine yalnız bütünüyle içine düştüğü dilimde girer; gün
     * sınırını aşıyorsa günün toplamındaki payı [GunOzeti.adimBelirsiz]'e yazılır. (Saatlik iş en çok iki saatte bir
     * okur; daha uzun ara, sayacın arka planda okunamadığı ya da uygulamanın uzun süre açılmadığı zamandır.)
     */
    const val ADIM_KABA_ARALIK_MS = 3 * 3_600_000L

    /** Saatli iş planlanan saatin ±[ZAMANINDA_PAYI_DK] dakikası içinde bitti mi ("plan tuttu"; §5.9, §10.2). */
    fun vaktinde(s: PlanSatiri): Boolean =
        s.planSaati != null && s.durum == IsDurumu.TAMAM && s.farkDk != null && abs(s.farkDk) <= ZAMANINDA_PAYI_DK

    /** Bundan kısa kilit ekranı dilimi atlanır (kilit açıldıktan sonra uygulamanın öne gelmesi). */
    const val KISA_DILIM_MS = 5_000L

    private fun dakika(ms: Long): Int = ((ms + 30_000) / DK).toInt()

    // =============================================================================================================
    // Ekran
    // =============================================================================================================

    /**
     * Ekran oturumları (an sırasıyla olaylardan). Açık kalan oturum [kapsamSonMs]'de kapanır. [kapsamBasMs]
     * verilmişse ve gözlem ekran açıkken başlamışsa (ilk ekran olayı bir kapanış: açılışı gözlemden önceydi, ör.
     * kaynak uygulamanın içinden yeniden açıldı) ilk oturum gözlemin başından sayılır.
     */
    internal fun oturumlar(olaylar: List<EkranOlayi>, kapsamSonMs: Long, kapsamBasMs: Long? = null): List<Oturum> {
        val ekranOlayiVar = olaylar.any { it.tur == EkranOlayTuru.EKRAN_ACILDI || it.tur == EkranOlayTuru.EKRAN_KAPANDI }
        val ham = if (ekranOlayiVar) ekranOturumlari(olaylar, kapsamSonMs, kapsamBasMs) else uygulamaOturumlari(olaylar, kapsamSonMs)
        return ham.map { Oturum(it.basMs, minOf(it.bitMs, it.basMs + AZAMI_OTURUM_MS)) }.filter { it.bitMs > it.basMs }
    }

    private fun ekranOturumlari(olaylar: List<EkranOlayi>, kapsamSonMs: Long, kapsamBasMs: Long?): List<Oturum> {
        val sonuc = ArrayList<Oturum>()
        var acik: Long? = null
        var sonOlay = Long.MIN_VALUE
        var ekranOlayiGoruldu = false
        for (o in olaylar) {
            when (o.tur) {
                EkranOlayTuru.EKRAN_ACILDI, EkranOlayTuru.KILIT_ACILDI -> {
                    if (acik == null) acik = o.anMs
                    ekranOlayiGoruldu = true
                }
                EkranOlayTuru.EKRAN_KAPANDI, EkranOlayTuru.KAPANIS -> {
                    val a = acik
                    if (a != null) {
                        sonuc.add(Oturum(a, o.anMs))
                        acik = null
                    } else if (!ekranOlayiGoruldu && kapsamBasMs != null && o.anMs > kapsamBasMs && o.anMs - kapsamBasMs <= AZAMI_OTURUM_MS) {
                        // Gözlem ekran açıkken başladı.
                        sonuc.add(Oturum(kapsamBasMs, o.anMs))
                    }
                    ekranOlayiGoruldu = true
                }
                // Kapanış olayı kaçtı: telefon son bilinen olaydan sonra kapandı.
                EkranOlayTuru.ACILIS -> acik?.let {
                    sonuc.add(Oturum(it, maxOf(it, sonOlay)))
                    acik = null
                }
                else -> {}
            }
            sonOlay = o.anMs
        }
        acik?.let { sonuc.add(Oturum(it, maxOf(it, kapsamSonMs))) }
        return sonuc
    }

    /** Ekran olayı olmayan akış: uygulamanın önde kaldığı aralıklar, aralarında 5 sn'den kısa boşluk birleşir. */
    private fun uygulamaOturumlari(olaylar: List<EkranOlayi>, kapsamSonMs: Long): List<Oturum> {
        val araliklar = ArrayList<Oturum>()
        var on: String? = null
        var bas = 0L
        for (o in olaylar) {
            when (o.tur) {
                EkranOlayTuru.UYGULAMA -> {
                    if (on != null) araliklar.add(Oturum(bas, o.anMs))
                    on = o.paket
                    bas = o.anMs
                }
                EkranOlayTuru.UYGULAMA_ARKADA, EkranOlayTuru.KAPANIS, EkranOlayTuru.ACILIS -> if (on != null && (o.tur != EkranOlayTuru.UYGULAMA_ARKADA || o.paket == on)) {
                    araliklar.add(Oturum(bas, o.anMs))
                    on = null
                }
                else -> {}
            }
        }
        if (on != null) araliklar.add(Oturum(bas, maxOf(bas, minOf(kapsamSonMs, bas + AZAMI_OTURUM_MS))))
        val birlesik = ArrayList<Oturum>()
        for (a in araliklar.filter { it.bitMs > it.basMs }) {
            val son = birlesik.lastOrNull()
            if (son != null && a.basMs - son.bitMs < 5_000) birlesik[birlesik.size - 1] = Oturum(son.basMs, maxOf(son.bitMs, a.bitMs))
            else birlesik.add(a)
        }
        return birlesik
    }

    /** Oturumların içinde öndeki uygulamanın dilimleri. */
    internal fun dilimler(oturumlar: List<Oturum>, olaylar: List<EkranOlayi>, uygulamalar: Map<String, UygulamaBilgisi>): List<EkranDilimi> {
        val sonuc = ArrayList<EkranDilimi>()
        val uygulamaOlaylari = olaylar.filter { it.tur == EkranOlayTuru.UYGULAMA || it.tur == EkranOlayTuru.UYGULAMA_ARKADA }
        var i = 0
        fun ekle(b: Long, s: Long, paket: String?) {
            if (s <= b) return
            val bilgi = paket?.let { uygulamalar[it] }
            // Adı bilinmeyen paket (görünmüyor ya da kaldırılmış) ham paket adıyla gösterilmez.
            sonuc.add(
                EkranDilimi(b, s, paket, paket?.let { bilgi?.ad ?: UygulamaTurleri.BILINMEYEN_AD }, paket?.let { bilgi?.tur ?: UygulamaTurleri.tur(it, null) }),
            )
        }
        for (o in oturumlar) {
            while (i < uygulamaOlaylari.size && uygulamaOlaylari[i].anMs < o.basMs) i++
            var paket: String? = null
            var t = o.basMs
            var j = i
            while (j < uygulamaOlaylari.size && uygulamaOlaylari[j].anMs < o.bitMs) {
                val e = uygulamaOlaylari[j]
                if (e.tur == EkranOlayTuru.UYGULAMA && e.paket != paket) {
                    ekle(t, e.anMs, paket)
                    paket = e.paket
                    t = e.anMs
                } else if (e.tur == EkranOlayTuru.UYGULAMA_ARKADA && e.paket == paket) {
                    ekle(t, e.anMs, paket)
                    paket = null
                    t = e.anMs
                }
                j++
            }
            ekle(t, o.bitMs, paket)
        }
        // Art arda aynı paket (oturum sınırı değilse) birleşir; uygulama gelene dek geçen birkaç saniyelik kilit
        // ekranı ayrı dilim değildir.
        // Uygulama içi etkinlik değişiminde (arkaya gidip hemen öne gelme) aradaki birkaç saniyelik boş dilim atlanır
        // ve iki yan aynı kullanım olarak birleşir; yoksa uygulamanın oturum sayısı şişer.
        val birlesik = ArrayList<EkranDilimi>()
        var atlanan: EkranDilimi? = null
        for (d in sonuc) {
            if (d.paket == null && d.sureMs < KISA_DILIM_MS) {
                atlanan = d
                continue
            }
            val son = birlesik.lastOrNull()
            val bitisik = son != null && (son.bitMs == d.basMs || atlanan?.let { son.bitMs == it.basMs && it.bitMs == d.basMs } == true)
            if (son != null && son.paket == d.paket && bitisik) birlesik[birlesik.size - 1] = son.copy(bitMs = d.bitMs)
            else birlesik.add(d)
            atlanan = null
        }
        return birlesik
    }

    /** Ekranın kapalı olduğu aralar (kapsam içinde); ilki kapsamın başına dayanır. */
    private fun bosluklar(oturumlar: List<Oturum>, kapsam: Aralik): List<Aralik> {
        val sonuc = ArrayList<Aralik>()
        var t = kapsam.basMs
        for (o in oturumlar.sortedBy { it.basMs }) {
            if (o.bitMs <= kapsam.basMs) continue
            if (o.basMs > t) sonuc.add(Aralik(t, minOf(o.basMs, kapsam.bitMs)))
            t = maxOf(t, o.bitMs)
            if (t >= kapsam.bitMs) break
        }
        if (t < kapsam.bitMs) sonuc.add(Aralik(t, kapsam.bitMs))
        return sonuc.filter { it.sureMs > 0 }
    }

    // =============================================================================================================
    // Uyku ve odak
    // =============================================================================================================

    /** [uyanisGunu] sabahı biten gecenin uykusu; yoksa `null`. */
    internal fun uykuBul(
        oturumlar: List<Oturum>,
        kapsam: Aralik,
        uyanisGunu: LocalDate,
        dilim: ZoneId,
        sarj: List<Aralik>,
        adim: List<AdimDilimi>,
        simdiMs: Long,
    ): UykuTahmini? {
        fun an(gun: LocalDate, s: Int) = ZonedDateTime.of(gun, LocalTime.of(s, 0), dilim).toInstant().toEpochMilli()
        val enErkenBas = an(uyanisGunu.minusDays(1), 17)
        val enGecBas = an(uyanisGunu, 6)
        val enErkenUyanis = an(uyanisGunu, 3)
        val enGecUyanis = an(uyanisGunu, 14)
        val siraliOturum = oturumlar.sortedBy { it.basMs }
        val bos = bosluklar(siraliOturum, kapsam)
        if (bos.isEmpty()) return null
        // Bloklar: uzun boşluklar, aralarındaki kısa göz atmalarla birleşir.
        data class Blok(val bas: Long, val bit: Long, val kesinti: Int, val bastanKesik: Boolean)
        val bloklar = ArrayList<Blok>()
        var k = 0
        while (k < bos.size) {
            val ilk = bos[k]
            var bit = ilk.bitMs
            var kesinti = 0
            var m = k
            while (m + 1 < bos.size) {
                val arada = bos[m + 1].basMs - bos[m].bitMs
                if (arada <= KISA_UYANIS_MS && bos[m + 1].sureMs >= 20 * DK && bos[m].sureMs >= 20 * DK) {
                    m++
                    bit = bos[m].bitMs
                    kesinti++
                } else break
            }
            bloklar.add(Blok(ilk.basMs, bit, kesinti, ilk.basMs <= kapsam.basMs))
            k = m + 1
        }
        // Süren blok (telefon henüz eline alınmadı) uyanış penceresinden önce de gösterilir.
        val aday = bloklar.filter { b ->
            val suren = b.bit >= kapsam.bitMs
            !b.bastanKesik && b.bit - b.bas >= UYKU_EN_AZ_MS && b.bas in enErkenBas..enGecBas &&
                (b.bit in enErkenUyanis..enGecUyanis || (suren && b.bit < enErkenUyanis))
        }.maxByOrNull { it.bit - it.bas } ?: return null
        val suruyor = aday.bit >= kapsam.bitMs
        val aralik = Aralik(aday.bas, aday.bit)
        val sarjOrani = sarj.sumOf { it.kesisim(aralik)?.sureMs ?: 0L }.toDouble() / aralik.sureMs
        val adimSayisi = adimToplami(adim, aralik)
        var guven = Guven.ORTA
        if (sarjOrani >= 0.5) guven = Guven.YUKSEK
        if (aday.kesinti >= 4) guven = if (guven == Guven.YUKSEK) Guven.ORTA else Guven.DUSUK
        if (adimSayisi > 500 || aralik.sureMs > 12 * SA) guven = Guven.DUSUK
        return UykuTahmini(aday.bas, aday.bit, guven, aday.kesinti, suruyor && kapsam.bitMs >= simdiMs - SURUYOR_PAYI_MS)
    }

    internal fun odakBloklari(
        oturumlar: List<Oturum>,
        kapsam: Aralik,
        tarih: LocalDate,
        dilim: ZoneId,
        gozlenen: Aralik,
        uykular: List<UykuTahmini>,
        adim: List<AdimDilimi>,
        adimVar: Boolean,
    ): List<OdakBlogu> {
        val sabah = ZonedDateTime.of(tarih, LocalTime.of(6, 0), dilim).toInstant().toEpochMilli()
        val pencere = Aralik(maxOf(sabah, gozlenen.basMs), gozlenen.bitMs)
        if (pencere.sureMs <= 0) return emptyList()
        val sonuc = ArrayList<OdakBlogu>()
        for (b in bosluklar(oturumlar.sortedBy { it.basMs }, kapsam)) {
            if (b.basMs <= kapsam.basMs) continue
            val kirpik = b.kesisim(pencere) ?: continue
            for (parca in cikar(kirpik, uykular.map { Aralik(it.basMs, it.bitMs) })) {
                if (parca.sureDk < ODAK_ESIGI_DK) continue
                // Arayı kısmen örten uzun okuma aralığı varsa aradaki adım bilinmez (hareketli denmez, sayı verilmez).
                val a = if (adimVar && !adimBelirsizMi(adim, parca)) adimToplami(adim, parca) else null
                val hareketli = a != null && a >= HAREKET_DAKIKA_ADIM * parca.sureDk
                sonuc.add(OdakBlogu(parca.basMs, parca.bitMs, if (hareketli) OdakTuru.HAREKETLI else OdakTuru.SESSIZ, a))
            }
        }
        return sonuc
    }

    private fun cikar(a: Aralik, cikanlar: List<Aralik>): List<Aralik> {
        var parcalar = listOf(a)
        for (c in cikanlar) {
            parcalar = parcalar.flatMap { p ->
                if (c.kesisim(p) == null) listOf(p)
                else listOfNotNull(
                    Aralik(p.basMs, c.basMs).takeIf { it.sureMs > 0 },
                    Aralik(c.bitMs, p.bitMs).takeIf { it.sureMs > 0 },
                )
            }
        }
        return parcalar
    }

    // =============================================================================================================
    // Adım ve şarj
    // =============================================================================================================

    /** Ardışık okumalar arasındaki adımlar (bkz. nesne açıklaması). */
    internal fun adimAraliklari(ornekler: List<AdimOrnegi>): List<AdimDilimi> {
        val sirali = ornekler.sortedWith(compareBy({ it.anMs }, { it.acilistanBeriMs }))
        val sonuc = ArrayList<AdimDilimi>()
        for (n in 1 until sirali.size) {
            val a = sirali[n - 1]
            val b = sirali[n]
            val ayniAcilis = (a.acilisNo == null || b.acilisNo == null || a.acilisNo == b.acilisNo) &&
                b.acilistanBeriMs >= a.acilistanBeriMs && b.sayac >= a.sayac
            val (bas, adim) = if (ayniAcilis) {
                (b.anMs - (b.acilistanBeriMs - a.acilistanBeriMs)) to (b.sayac - a.sayac)
            } else {
                // Yeniden başlatma: sayaç açılıştan beri sayar; kapanıştan önceki adımlar kayıptır.
                maxOf(a.anMs, b.anMs - b.acilistanBeriMs) to b.sayac
            }
            val basMs = minOf(bas, b.anMs)
            val saat = maxOf(1.0, (b.anMs - basMs).toDouble() / SA)
            if (adim < 0 || adim / saat > SAATLIK_AZAMI_ADIM) continue
            if (adim > 0) sonuc.add(AdimDilimi(basMs, b.anMs, adim.toInt()))
            else sonuc.add(AdimDilimi(basMs, b.anMs, 0))
        }
        return sonuc
    }

    /**
     * [a]'ya **kesin** düşen adım: kısa okuma aralıklarında eşit dağılımla; kaba aralıkta ([ADIM_KABA_ARALIK_MS])
     * yalnız aralık bütünüyle [a]'nın içindeyse (o zaman hepsi [a]'dadır). [a]'yı kısmen örten kaba aralığın payı
     * bilinmez ve sayılmaz ([adimBelirsizMi]).
     */
    internal fun adimToplami(araliklar: List<AdimDilimi>, a: Aralik): Int {
        var t = 0.0
        for (d in araliklar) t += kesinPay(d, a)
        return t.roundToInt()
    }

    /** [a]'yı kısmen örten, adımı olan kaba okuma aralığı var mı ([a]'daki adım sayısı o zaman bilinmez). */
    internal fun adimBelirsizMi(araliklar: List<AdimDilimi>, a: Aralik): Boolean =
        araliklar.any { kaba(it) && !icinde(it, a) && Aralik(it.basMs, it.bitMs).kesisim(a) != null }

    private fun kaba(d: AdimDilimi): Boolean = d.adim > 0 && d.bitMs - d.basMs > ADIM_KABA_ARALIK_MS

    private fun icinde(d: AdimDilimi, a: Aralik): Boolean = d.basMs >= a.basMs && d.bitMs <= a.bitMs

    private fun kesinPay(d: AdimDilimi, a: Aralik): Double =
        if (!kaba(d)) pay(d, a) else if (icinde(d, a)) d.adim.toDouble() else 0.0

    private fun pay(d: AdimDilimi, a: Aralik): Double {
        if (d.adim == 0) return 0.0
        if (d.bitMs <= d.basMs) return if (a.icerir(d.bitMs)) d.adim.toDouble() else 0.0
        val kes = Aralik(d.basMs, d.bitMs).kesisim(a) ?: return 0.0
        return d.adim * kes.sureMs.toDouble() / (d.bitMs - d.basMs)
    }

    /**
     * [a]'yı kısmen örten kaba aralığın [a]'ya düşen **tahmini** payı: adım, aralığın uyanık geçen süresine eşit
     * dağıtılır ([uykular] dışarıda; gece yarısını aşan aralığın adımı uykuya yazılıp ertesi güne kaymasın). Uyku
     * bilinmiyorsa ya da aralığın tamamı uykudaysa düz eşit dağılım.
     */
    private fun kabaPay(d: AdimDilimi, a: Aralik, uykular: List<Aralik>): Double {
        val tum = Aralik(d.basMs, d.bitMs)
        val kes = tum.kesisim(a) ?: return 0.0
        fun uyanik(x: Aralik): Long = (x.sureMs - uykular.sumOf { it.kesisim(x)?.sureMs ?: 0L }).coerceAtLeast(0)
        val payda = uyanik(tum)
        return if (payda > 0) d.adim * uyanik(kes).toDouble() / payda else d.adim * kes.sureMs.toDouble() / tum.sureMs
    }

    /** Günün saat dilimleri (gece yarısından saat saat; yaz saati gününde 23/25 dilim). */
    internal fun saatlikAdim(araliklar: List<AdimDilimi>, tarih: LocalDate, dilim: ZoneId): List<AdimDilimi> {
        val sonuc = ArrayList<AdimDilimi>()
        var bas = tarih.atStartOfDay(dilim)
        val son = tarih.plusDays(1).atStartOfDay(dilim).toInstant().toEpochMilli()
        while (bas.toInstant().toEpochMilli() < son) {
            val b = bas.toInstant().toEpochMilli()
            val s = minOf(bas.plusHours(1).toInstant().toEpochMilli(), son)
            val a = Aralik(b, s)
            sonuc.add(AdimDilimi(b, s, araliklar.sumOf { kesinPay(it, a) }.roundToInt()))
            bas = bas.plusHours(1)
        }
        return sonuc
    }

    /** Şarja takılı aralıklar; açık kalan [kapsam] sonunda kapanır. */
    internal fun sarjDilimleri(olaylar: List<SarjOlayi>, kapsam: Aralik?): List<Aralik> {
        val sonuc = ArrayList<Aralik>()
        var takildi: Long? = null
        for (o in olaylar.sortedBy { it.anMs }) {
            if (o.takili) {
                if (takildi == null) takildi = o.anMs
            } else takildi?.let {
                if (o.anMs > it) sonuc.add(Aralik(it, o.anMs))
                takildi = null
            }
        }
        val son = kapsam?.bitMs
        takildi?.let { if (son != null && son > it) sonuc.add(Aralik(it, son)) }
        return sonuc
    }

    // =============================================================================================================
    // İşler
    // =============================================================================================================

    /** Kimlik başına son geçerli bitiş (sonradan yeniden açılan ya da iptal edilen bitiş geçersiz). */
    internal fun gunlukBitisleri(olaylar: List<IsOlayi>): Map<String, Bitis?> {
        val m = HashMap<String, Bitis?>()
        for (o in olaylar.sortedBy { it.anMs }) when (o.tur) {
            IsOlayTuru.BITTI -> {
                // Aynı ana iki kez yazılmış bitişte kesin olan geçerlidir (tahmini kopya kesini bozmaz).
                val onceki = m[o.kimlik]
                if (!(onceki != null && onceki.anMs == o.anMs && onceki.kesin)) m[o.kimlik] = Bitis(o.anMs, o.kesin)
            }
            IsOlayTuru.BITTI_ANSIZ -> m[o.kimlik] = Bitis(null, false)
            IsOlayTuru.YENIDEN_ACILDI, IsOlayTuru.IPTAL -> m[o.kimlik] = null
            IsOlayTuru.ERTELENDI -> {}
        }
        return m
    }

    /**
     * Bitişi günlükte olmayan tekrarsız kaydın tahmini bitiş anı: bitmiş olarak ilk görüldüğü andaki güncelleme anı
     * ([AjandaVerisi.bitmisGorulen]); iz yoksa kaydın şimdiki güncelleme anı. Sonradan düzenlenen eski bitmiş kayıt
     * böylece düzenlendiği güne taşınmaz. Hiçbiri bilinmiyorsa `null`.
     */
    private fun tahminiBitis(i: AjandaIsi, a: AjandaVerisi): Long? {
        val simdiki = i.guncellemeMs.takeIf { it > 0 }
        val gorulen = a.bitmisGorulen[i.kimlik]?.takeIf { it > 0 }
        return if (gorulen != null && simdiki != null) minOf(gorulen, simdiki) else gorulen ?: simdiki
    }

    /**
     * Günün biten işleri.
     * - Bitişi günlükte olan iş, bitiş anının gününde (motor gördü: [BitenIs.gozlendi]).
     * - Günlükte olmayan ya da günlükte ansız duran ([IsOlayTuru.BITTI_ANSIZ]) bitmiş **tekrar örneği** yalnız kendi
     *   gününde, **ansız**: örnek serinin güncelleme anını taşır, o an bu örneğin bitişi değildir.
     * - Günlükte olmayan bitmiş **tekrarsız kayıt** [tahminiBitis] gününde, tahmini anla.
     */
    internal fun bitenIsler(a: AjandaVerisi, gun: Aralik, dilim: ZoneId): List<BitenIs> {
        val dz = a.dizini()
        val gunun = HashMap<String, AjandaIsi>()
        for (i in a.gunun) gunun[i.kimlik] = i
        val sonuc = LinkedHashMap<String, BitenIs>()
        fun ekle(kimlik: String, i: AjandaIsi, anMs: Long?, kesin: Boolean, gozlendi: Boolean) {
            if (!i.planlanabilir) return
            sonuc[kimlik] = BitenIs(kimlik, i.baslik, i.tur, anMs, kesin, GozlemToplayici.planAni(i.gun, i.saat, dilim), i.saat != null, gozlendi)
        }
        for ((kimlik, b) in dz.bitisler) {
            // Anı bilinmeyen bitiş (ansız) aşağıda, işin kendi gününde sayılır.
            val an = b?.anMs ?: continue
            if (!gun.icerir(an)) continue
            val i = gunun[kimlik] ?: dz.tumu[kimlik] ?: dz.seri[kimlik.substringBefore('@')]?.takeIf { kimlik.contains('@') }?.let { s ->
                val ornek = kimlik.substringAfter('@')
                s.copy(ornekTarihi = ornek, gun = runCatching { LocalDate.parse(ornek) }.getOrNull(), durum = IsDurumu.TAMAM, tekrarli = false)
            } ?: continue
            if (i.durum != IsDurumu.TAMAM) continue
            ekle(kimlik, i, an, b.kesin, true)
        }
        // Bitiş anı günlükte olmayan bitmiş işler: ansız görülen bitiş (motor gördü, anı yok) ve hiç görülmeyenler.
        val tarih = java.time.Instant.ofEpochMilli(gun.basMs).atZone(dilim).toLocalDate()
        for (i in a.gunun) {
            val gunluk = dz.bitisler[i.kimlik]
            if (i.tekrarli || i.durum != IsDurumu.TAMAM || gunluk?.anMs != null || i.kimlik in sonuc) continue
            if (i.ornekTarihi != null || gunluk != null) {
                if (i.gun == tarih) ekle(i.kimlik, i, null, kesin = false, gozlendi = gunluk != null)
            } else {
                tahminiBitis(i, a)?.takeIf { gun.icerir(it) }?.let { ekle(i.kimlik, i, it, kesin = false, gozlendi = false) }
            }
        }
        for (i in dz.gunluksuzBitmis) {
            // Günün öğesi kaydın bu günkü halidir; yukarıda ele alındı.
            if (i.kimlik in gunun || i.kimlik in sonuc) continue
            tahminiBitis(i, a)?.takeIf { gun.icerir(it) }?.let { ekle(i.kimlik, i, it, kesin = false, gozlendi = false) }
        }
        return sonuc.values.sortedBy { it.anMs ?: Long.MAX_VALUE }
    }

    internal fun planGercek(a: AjandaVerisi, tarih: LocalDate, dilim: ZoneId, gun: Aralik): PlanGercek {
        val dz = a.dizini()
        val gununIsleri = HashMap<String, AjandaIsi>()
        for (i in a.gunun) gununIsleri[i.kimlik] = i
        fun gunu(ms: Long?): LocalDate? = ms?.let { java.time.Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }
        // Taşınma: işi başka güne (ya da tarihsize) alan erteleme. Aynı gün içinde saati ileri almak taşınma değildir.
        fun tasinma(o: IsOlayi): Boolean = gunu(o.planMs) != gunu(o.yeniPlanMs)
        val satirlar = a.gunun.filter { it.planlanabilir && it.gun == tarih }.map { i ->
            // Bitiş günlükte yoksa: tekrar örneğinin anı bilinmez; tekrarsız kaydın tahmini anı yalnız bu günün
            // içindeyse verilir (günün dışındaki an çoğunlukla bitiş değil, sonraki bir düzenlemedir).
            val gunluk = dz.bitisler[i.kimlik]
            val bitisMs: Long? = when {
                i.durum != IsDurumu.TAMAM -> null
                gunluk != null -> gunluk.anMs
                i.ornekTarihi != null -> null
                else -> tahminiBitis(i, a)?.takeIf { gun.icerir(it) }
            }
            val planMs = GozlemToplayici.planAni(i.gun, i.saat, dilim)
            val fark = if (bitisMs != null && i.saat != null && planMs != null) ((bitisMs - planMs) / 60_000).toInt() else null
            val olaylar = dz.ertelemeler[i.kimlik].orEmpty()
            val tasinmalar = olaylar.filter(::tasinma)
            PlanSatiri(
                i.kimlik, i.baslik, i.tur, i.durum, i.saat, bitisMs, bitisMs != null && gunluk?.kesin == true, fark,
                ertelemeSayisi = tasinmalar.size,
                tasindigiGunler = tasinmalar.mapNotNull { gunu(it.planMs) }.filter { it != tarih }.distinct().sorted(),
                gunIciKaydirma = olaylar.count { !tasinma(it) && gunu(it.planMs) == tarih },
            )
        }.sortedWith(compareBy<PlanSatiri>({ it.planSaati == null }, { it.planSaati }, { it.baslik }))
        fun bul(kimlik: String): AjandaIsi? = gununIsleri[kimlik] ?: dz.tumu[kimlik]
        val buGundenTasinan = dz.ertelemeSirali.filter { it.planMs != null && gun.icerir(it.planMs) && tasinma(it) }
        val ertelemeler = buGundenTasinan
            .groupBy { it.kimlik }
            .map { (kimlik, l) ->
                val son = l.maxBy { it.anMs }
                Erteleme(kimlik, bul(kimlik)?.baslik ?: "Silinmiş bir iş", l.minBy { it.anMs }.planMs, son.yeniPlanMs, son.anMs)
            }
            .filter { e -> bul(e.kimlik)?.let { it.gun != tarih } ?: true }
            .sortedBy { it.anMs }
        val farklar = satirlar.mapNotNull { it.farkDk }
        return PlanGercek(
            ertelemeSayisi = buGundenTasinan.size,
            gunIciKaydirma = dz.ertelemeSirali.count { it.planMs != null && gun.icerir(it.planMs) && !tasinma(it) },
            satirlar = satirlar,
            planli = satirlar.count { it.durum != IsDurumu.IPTAL },
            biten = satirlar.count { it.durum == IsDurumu.TAMAM },
            kalan = satirlar.count { it.durum == IsDurumu.ACIK },
            iptal = satirlar.count { it.durum == IsDurumu.IPTAL },
            zamaninda = farklar.count { it <= ZAMANINDA_PAYI_DK },
            gec = farklar.count { it > ZAMANINDA_PAYI_DK },
            ortalamaFarkDk = if (farklar.isEmpty()) null else farklar.average().roundToInt(),
            ertelemeler = ertelemeler,
        )
    }

    // =============================================================================================================
    // "O an ne yapıyordu"
    // =============================================================================================================

    /** O anın telefon cevabı; PC çalışıyorsa [AnCevabi.pc] eklenir (telefon kısmı PC'den etkilenmez). */
    fun neYapiyordu(h: GunHalkasi, ms: Long): AnCevabi {
        val c = telefonCevabi(h, ms)
        val pc = PcHesabi.an(h, ms) ?: return c
        return c.copy(pc = pc)
    }

    private fun telefonCevabi(h: GunHalkasi, ms: Long): AnCevabi {
        val saat = { x: Long -> TurkceMetin.saat(h.yerel(x).toLocalTime()) }
        val aralikMetni = { a: Long, b: Long -> "${saat(a)}–${saat(b)}" }
        if (ms > h.simdiMs) return AnCevabi(ms, AnTuru.GELECEK, "Bu an henüz gelmedi", null, null)
        val isler = h.bitenIsler.filter { it.anMs != null && abs(it.anMs - ms) <= 2 * DK }
        if (isler.isNotEmpty()) {
            val ilk = isler.first()
            val baslik = if (isler.size == 1) "“${ilk.baslik}” bitti" else "${isler.size} iş bitti"
            val ayrinti = (if (ilk.kesin) "" else "yaklaşık ") + saat(ilk.anMs!!)
            return AnCevabi(ms, AnTuru.IS_BITTI, baslik, TurkceMetin.buyukBasla(ayrinti), Aralik(ilk.anMs, ilk.anMs + 1), isler = isler)
        }
        h.uykular.firstOrNull { ms >= it.basMs && ms < it.bitMs }?.let { u ->
            val ek = when (u.guven) {
                Guven.YUKSEK -> ""
                Guven.ORTA -> " (tahmini)"
                Guven.DUSUK -> " (emin değilim)"
            }
            return AnCevabi(ms, AnTuru.UYKU, "Uyuyordun$ek", "Uyku ${aralikMetni(u.basMs, u.bitMs)}", Aralik(u.basMs, u.bitMs))
        }
        h.ekranDilimleri.firstOrNull { ms >= it.basMs && ms < it.bitMs }?.let { d ->
            val a = Aralik(d.basMs, d.bitMs)
            return if (d.paket == null) {
                AnCevabi(ms, AnTuru.KILIT_EKRANI, "Telefona göz attın", "Ekran açıktı, uygulama açılmadı · ${aralikMetni(d.basMs, d.bitMs)}", a)
            } else {
                val bilgi = UygulamaBilgisi(d.paket, d.uygulamaAdi ?: UygulamaTurleri.BILINMEYEN_AD, d.tur ?: UygulamaTuru.DIGER)
                AnCevabi(ms, AnTuru.TELEFON, "Telefondaydın", "${bilgi.ad} · ${bilgi.tur.ad} · ${aralikMetni(d.basMs, d.bitMs)}", a, uygulama = bilgi)
            }
        }
        h.odakBloklari.firstOrNull { ms >= it.basMs && ms < it.bitMs }?.let { o ->
            val a = Aralik(o.basMs, o.bitMs)
            return if (o.tur == OdakTuru.HAREKETLI) {
                AnCevabi(ms, AnTuru.HAREKET, "Hareketteydin", "Telefon cepte, yaklaşık ${TurkceMetin.sayi(o.adim ?: 0)} adım · ${aralikMetni(o.basMs, o.bitMs)}", a)
            } else {
                AnCevabi(ms, AnTuru.ODAK, "Telefona dokunmadın", "${TurkceMetin.sure(o.sureDk)} süren sessiz bir ara · ${aralikMetni(o.basMs, o.bitMs)}", a)
            }
        }
        h.adimDilimleri.firstOrNull { ms >= it.basMs && ms < it.bitMs && it.adim >= 1500 }?.let { d ->
            return AnCevabi(ms, AnTuru.HAREKET, "Hareketteydin", "O saatte yaklaşık ${TurkceMetin.sayi(d.adim)} adım", Aralik(d.basMs, d.bitMs))
        }
        // "Ekran kapalıydı" yalnız ekranın gözlendiği dönemde denir (kapatılan, silinen dönemde bilinmez).
        if (h.gozlendi(Kaynak.EKRAN, ms)) {
            return AnCevabi(ms, AnTuru.ARA, "Telefon kenardaydı", "Kısa bir ara; ekran kapalıydı", null)
        }
        return AnCevabi(ms, AnTuru.BILINMIYOR, "Bu an için veri yok", null, null)
    }
}
