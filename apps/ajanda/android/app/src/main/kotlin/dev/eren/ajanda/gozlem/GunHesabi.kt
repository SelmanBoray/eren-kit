package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/** Bir kaynağın günü kapsayan geniş aralıktaki satırları ve kaynağın gözlediği dönem. */
data class KaynakVerisi<T>(val satirlar: List<T>, val kapsam: Aralik?)

/** Ajandanın günü: günün öğeleri ([AjandaOkuyucu.gun]), bütün kayıtlar ve motorun iş olayları (hepsi). */
data class AjandaVerisi(val gunun: List<AjandaIsi>, val tumu: List<AjandaIsi>, val olaylar: List<IsOlayi>)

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
 *   `elapsedRealtime` farkından gelir (duvar saati değişse de doğru). İlk okuma yalnız taban olur.
 * - **İşler**: bitiş anı motorun olay günlüğünden; günlükte yoksa kaydın son değişimi (tahmini). Kaydın şimdiki
 *   durumu bitmiş değilse (yeniden açıldı) bitiş sayılmaz. Not ve taslak plana girmez.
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

    fun hesapla(g: GunGirdisi): Sonuc {
        val gunBasi = g.tarih.atStartOfDay(g.dilim).toInstant().toEpochMilli()
        val gunSonu = g.tarih.plusDays(1).atStartOfDay(g.dilim).toInstant().toEpochMilli()
        val gun = Aralik(gunBasi, gunSonu)
        val tamamlandi = g.simdiMs >= gunSonu
        val gozlenen = Aralik(gunBasi, minOf(gunSonu, maxOf(gunBasi + 1, g.simdiMs)))

        // ---- kapsam
        val kapsam = LinkedHashMap<Kaynak, Aralik>()
        val kapsamOrani = LinkedHashMap<Kaynak, Double>()
        fun kapsamYaz(k: Kaynak, a: Aralik?) {
            val kes = a?.kesisim(gozlenen)
            if (kes != null) kapsam[k] = kes
            kapsamOrani[k] = (kes?.sureMs ?: 0L).toDouble() / gozlenen.sureMs
        }
        g.ekran?.let { kapsamYaz(Kaynak.EKRAN, it.kapsam) }
        g.adim?.let { kapsamYaz(Kaynak.ADIM, it.kapsam) }
        g.sarj?.let { kapsamYaz(Kaynak.SARJ, it.kapsam) }
        // Ajanda her an okunur; gelecek gün yine de gözlenmemiş sayılır.
        if (g.ajanda != null && g.simdiMs > gunBasi) {
            kapsam[Kaynak.AJANDA] = gozlenen
            kapsamOrani[Kaynak.AJANDA] = 1.0
        } else if (g.ajanda != null) kapsamOrani[Kaynak.AJANDA] = 0.0

        // ---- adım ve şarj (uyku ve odak bunları kullanır)
        val adimAraliklari = g.adim?.let { adimAraliklari(it.satirlar) }.orEmpty()
        val adimDilimleri = if (g.adim != null && kapsam.containsKey(Kaynak.ADIM)) saatlikAdim(adimAraliklari, g.tarih, g.dilim) else emptyList()
        // Günle kesişen okuma aralığı yoksa (yalnız taban okuması, ya da o gün okunmadı) adım bilinmez.
        val gunAdim = if (g.adim != null && kapsam.containsKey(Kaynak.ADIM) &&
            adimAraliklari.any { Aralik(it.basMs, maxOf(it.bitMs, it.basMs + 1)).kesisim(gun) != null }
        ) adimToplami(adimAraliklari, gun) else null
        val tumSarj = g.sarj?.let { sarjDilimleri(it.satirlar, it.kapsam) }.orEmpty()
        val sarjDilimleri = tumSarj.mapNotNull { it.kesisim(gun) }

        // ---- ekran, uyku, odak
        val ekranKapsam = g.ekran?.kapsam
        val ekranVar = g.ekran != null && ekranKapsam != null && kapsam.containsKey(Kaynak.EKRAN)
        val olaylar = g.ekran?.satirlar.orEmpty().sortedBy { it.anMs }
        val oturumlar = if (ekranKapsam != null) oturumlar(olaylar, ekranKapsam.bitMs) else emptyList()
        val dilimler = if (ekranVar) {
            dilimler(oturumlar, olaylar, g.uygulamalar).mapNotNull { d ->
                val b = maxOf(d.basMs, gunBasi)
                val s = minOf(d.bitMs, gunSonu)
                if (s > b) d.copy(basMs = b, bitMs = s) else null
            }
        } else emptyList()
        val sabahUyku = if (ekranVar) uykuBul(oturumlar, ekranKapsam!!, g.tarih, g.dilim, tumSarj, adimAraliklari, g.simdiMs) else null
        val aksamUyku = if (ekranVar && tamamlandi) uykuBul(oturumlar, ekranKapsam!!, g.tarih.plusDays(1), g.dilim, tumSarj, adimAraliklari, g.simdiMs) else null
        val uykular = listOfNotNull(sabahUyku, aksamUyku).filter { it.bitMs > gunBasi && it.basMs < gunSonu }.distinct()
        val gunOturumlari = oturumlar.filter { it.basMs in gunBasi until gunSonu }
        val elAlmalar = if (ekranVar) gunOturumlari.map { it.basMs } else emptyList()
        val kilitBilinir = olaylar.any { it.tur == EkranOlayTuru.KILIT_ACILDI || it.tur == EkranOlayTuru.KILITLENDI }
        val kilitAcmalar = if (ekranVar) olaylar.filter { it.tur == EkranOlayTuru.KILIT_ACILDI && it.anMs in gunBasi until gunSonu }.map { it.anMs } else emptyList()
        val odaklar = if (ekranVar) odakBloklari(oturumlar, ekranKapsam!!, g.tarih, g.dilim, gozlenen, listOfNotNull(sabahUyku, aksamUyku), adimAraliklari, g.adim != null) else emptyList()

        // ---- işler
        val bitenler = g.ajanda?.let { bitenIsler(it, gun, g.dilim) }.orEmpty()
        val plan = g.ajanda?.let { planGercek(it, g.tarih, g.dilim, gun) }

        val halka = GunHalkasi(
            tarih = g.tarih,
            dilim = g.dilim,
            basMs = gunBasi,
            bitMs = gunSonu,
            simdiMs = g.simdiMs,
            ekranDilimleri = dilimler,
            elAlmalar = elAlmalar,
            kilitAcmalar = kilitAcmalar,
            bitenIsler = bitenler,
            adimDilimleri = adimDilimleri,
            uykular = uykular,
            sarjDilimleri = sarjDilimleri,
            odakBloklari = odaklar,
            kapsam = kapsam,
        )

        // ---- özet
        val ekranMs = dilimler.sumOf { it.sureMs }
        val paketSure = dilimler.filter { it.paket != null && it.tur?.sayilir != false }.groupBy { it.paket!! }
            .map { (p, l) -> p to l.sumOf { it.sureMs } }
            .sortedByDescending { it.second }
        val enCok = paketSure.map { (p, ms) ->
            val b = g.uygulamalar[p]
            UygulamaSuresi(p, b?.ad ?: p, b?.tur ?: UygulamaTuru.DIGER, dakika(ms))
        }.filter { it.dakika >= 1 }.take(EN_COK_UYGULAMA)
        val turSure = dilimler.filter { it.tur != null }.groupBy { it.tur!! }
            .map { (t, l) -> TurSuresi(t, dakika(l.sumOf { it.sureMs })) }
            .filter { it.dakika >= 1 }
            .sortedByDescending { it.dakika }
        val dort = ZonedDateTime.of(g.tarih, LocalTime.of(4, 0), g.dilim).toInstant().toEpochMilli()
        val ilkElAlmaMs = when {
            !ekranVar -> null
            sabahUyku != null && !sabahUyku.suruyor && sabahUyku.bitMs in gunBasi until gunSonu -> sabahUyku.bitMs
            else -> gunOturumlari.firstOrNull { it.basMs >= dort }?.basMs
        }
        val ogle = ZonedDateTime.of(g.tarih, LocalTime.NOON, g.dilim).toInstant().toEpochMilli()
        val sonKullanimMs = when {
            !ekranVar || !tamamlandi -> null
            aksamUyku != null && aksamUyku.basMs >= ogle -> aksamUyku.basMs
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
            planliIs = plan?.planli,
            planliBiten = plan?.biten,
            kalanIs = plan?.kalan,
            bitenIs = if (g.ajanda != null) bitenler.size else null,
            zamanindaBiten = plan?.zamaninda,
            gecBiten = plan?.gec,
            ortalamaFarkDk = plan?.ortalamaFarkDk,
            erteleme = plan?.ertelemeSayisi,
            aksamEkranDk = if (ekranVar && tamamlandi) {
                val aksam = Aralik(ZonedDateTime.of(g.tarih, LocalTime.of(18, 0), g.dilim).toInstant().toEpochMilli(), gunSonu)
                dakika(dilimler.sumOf { d -> Aralik(d.basMs, d.bitMs).kesisim(aksam)?.sureMs ?: 0L })
            } else null,
            bitisDakikalari = bitenler.filter { it.kesin && it.anMs != null }.map { duvarDakikasi(halka.yerel(it.anMs!!), g.tarih) },
            saatliFarklar = plan?.satirlar.orEmpty()
                .filter { it.durum == IsDurumu.TAMAM && it.planSaati != null && it.bitisKesin && it.farkDk != null }
                .map { SaatliFark(it.planSaati!!.hour * 60 + it.planSaati.minute, it.farkDk!!) },
            saatliIs = plan?.satirlar?.count { it.planSaati != null && it.durum != IsDurumu.IPTAL },
            vaktindeBiten = plan?.satirlar?.count { vaktinde(it) },
            tarihsizBiten = if (g.ajanda != null) bitenler.count { it.planMs == null } else null,
        )
        return Sonuc(halka, ozet, plan)
    }

    const val EN_COK_UYGULAMA = 5

    /** Saatli iş planlanan saatin ±[ZAMANINDA_PAYI_DK] dakikası içinde bitti mi ("plan tuttu"; §5.9, §10.2). */
    fun vaktinde(s: PlanSatiri): Boolean =
        s.planSaati != null && s.durum == IsDurumu.TAMAM && s.farkDk != null && abs(s.farkDk) <= ZAMANINDA_PAYI_DK

    /** Bundan kısa kilit ekranı dilimi atlanır (kilit açıldıktan sonra uygulamanın öne gelmesi). */
    const val KISA_DILIM_MS = 5_000L

    private fun dakika(ms: Long): Int = ((ms + 30_000) / DK).toInt()

    // =============================================================================================================
    // Ekran
    // =============================================================================================================

    /** Ekran oturumları (an sırasıyla olaylardan). Açık kalan oturum [kapsamSonMs]'de kapanır. */
    internal fun oturumlar(olaylar: List<EkranOlayi>, kapsamSonMs: Long): List<Oturum> {
        val ekranOlayiVar = olaylar.any { it.tur == EkranOlayTuru.EKRAN_ACILDI || it.tur == EkranOlayTuru.EKRAN_KAPANDI }
        val ham = if (ekranOlayiVar) ekranOturumlari(olaylar, kapsamSonMs) else uygulamaOturumlari(olaylar, kapsamSonMs)
        return ham.map { Oturum(it.basMs, minOf(it.bitMs, it.basMs + AZAMI_OTURUM_MS)) }.filter { it.bitMs > it.basMs }
    }

    private fun ekranOturumlari(olaylar: List<EkranOlayi>, kapsamSonMs: Long): List<Oturum> {
        val sonuc = ArrayList<Oturum>()
        var acik: Long? = null
        var sonOlay = Long.MIN_VALUE
        for (o in olaylar) {
            when (o.tur) {
                EkranOlayTuru.EKRAN_ACILDI, EkranOlayTuru.KILIT_ACILDI -> if (acik == null) acik = o.anMs
                EkranOlayTuru.EKRAN_KAPANDI, EkranOlayTuru.KAPANIS -> acik?.let {
                    sonuc.add(Oturum(it, o.anMs))
                    acik = null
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
            sonuc.add(EkranDilimi(b, s, paket, bilgi?.ad ?: paket, paket?.let { bilgi?.tur ?: UygulamaTuru.DIGER }))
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
                val a = if (adimVar) adimToplami(adim, parca) else null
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

    /** Aralıklarla [a]'nın kesişimine düşen adım (eşit dağılım). */
    internal fun adimToplami(araliklar: List<AdimDilimi>, a: Aralik): Int {
        var t = 0.0
        for (d in araliklar) t += pay(d, a)
        return t.roundToInt()
    }

    private fun pay(d: AdimDilimi, a: Aralik): Double {
        if (d.adim == 0) return 0.0
        if (d.bitMs <= d.basMs) return if (a.icerir(d.bitMs)) d.adim.toDouble() else 0.0
        val kes = Aralik(d.basMs, d.bitMs).kesisim(a) ?: return 0.0
        return d.adim * kes.sureMs.toDouble() / (d.bitMs - d.basMs)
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
            sonuc.add(AdimDilimi(b, s, araliklar.sumOf { pay(it, a) }.roundToInt()))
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

    private data class Bitis(val anMs: Long, val kesin: Boolean)

    /** Kimlik başına son geçerli bitiş (sonradan yeniden açılan ya da iptal edilen bitiş geçersiz). */
    private fun gunlukBitisleri(olaylar: List<IsOlayi>): Map<String, Bitis?> {
        val m = HashMap<String, Bitis?>()
        for (o in olaylar.sortedBy { it.anMs }) when (o.tur) {
            IsOlayTuru.BITTI -> m[o.kimlik] = Bitis(o.anMs, o.kesin)
            IsOlayTuru.YENIDEN_ACILDI, IsOlayTuru.IPTAL -> m[o.kimlik] = null
            IsOlayTuru.ERTELENDI -> {}
        }
        return m
    }

    private fun aranan(a: AjandaVerisi): Map<String, AjandaIsi> {
        val m = HashMap<String, AjandaIsi>()
        for (i in a.tumu) m[i.kimlik] = i
        for (i in a.gunun) m[i.kimlik] = i
        return m
    }

    private fun seriBasligi(a: AjandaVerisi, kimlik: String): AjandaIsi? {
        val id = kimlik.substringBefore('@')
        return a.tumu.firstOrNull { it.kayitId == id }
    }

    internal fun bitenIsler(a: AjandaVerisi, gun: Aralik, dilim: ZoneId): List<BitenIs> {
        val bitisler = gunlukBitisleri(a.olaylar)
        val isler = aranan(a)
        val sonuc = LinkedHashMap<String, BitenIs>()
        fun ekle(kimlik: String, i: AjandaIsi, b: Bitis) {
            if (!i.planlanabilir) return
            sonuc[kimlik] = BitenIs(kimlik, i.baslik, i.tur, b.anMs, b.kesin, GozlemToplayici.planAni(i.gun, i.saat, dilim), i.saat != null)
        }
        for ((kimlik, b) in bitisler) {
            if (b == null || !gun.icerir(b.anMs)) continue
            val i = isler[kimlik] ?: seriBasligi(a, kimlik)?.takeIf { kimlik.contains('@') }?.let { s ->
                val ornek = kimlik.substringAfter('@')
                s.copy(ornekTarihi = ornek, gun = runCatching { LocalDate.parse(ornek) }.getOrNull(), durum = IsDurumu.TAMAM, tekrarli = false)
            } ?: continue
            if (i.durum != IsDurumu.TAMAM) continue
            ekle(kimlik, i, b)
        }
        // Günlükte hiç izi olmayan bitmiş işler: kaydın son değişimi (tahmini).
        for (i in isler.values) {
            if (i.tekrarli || i.durum != IsDurumu.TAMAM || i.kimlik in bitisler || i.kimlik in sonuc) continue
            if (gun.icerir(i.guncellemeMs)) ekle(i.kimlik, i, Bitis(i.guncellemeMs, false))
        }
        return sonuc.values.sortedBy { it.anMs ?: Long.MAX_VALUE }
    }

    internal fun planGercek(a: AjandaVerisi, tarih: LocalDate, dilim: ZoneId, gun: Aralik): PlanGercek {
        val bitisler = gunlukBitisleri(a.olaylar)
        fun gunu(ms: Long?): LocalDate? = ms?.let { java.time.Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }
        // Taşınma: işi başka güne (ya da tarihsize) alan erteleme. Aynı gün içinde saati ileri almak taşınma değildir.
        fun tasinma(o: IsOlayi): Boolean = gunu(o.planMs) != gunu(o.yeniPlanMs)
        val ertelemeOlaylari = a.olaylar.filter { it.tur == IsOlayTuru.ERTELENDI }.sortedBy { it.anMs }
        val kimligeGore = ertelemeOlaylari.groupBy { it.kimlik }
        val satirlar = a.gunun.filter { it.planlanabilir && it.gun == tarih }.map { i ->
            val b: Bitis? = if (i.durum == IsDurumu.TAMAM) (bitisler[i.kimlik] ?: Bitis(i.guncellemeMs, false)) else null
            val planMs = GozlemToplayici.planAni(i.gun, i.saat, dilim)
            val fark = if (b != null && i.saat != null && planMs != null) ((b.anMs - planMs) / 60_000).toInt() else null
            val olaylar = kimligeGore[i.kimlik].orEmpty()
            val tasinmalar = olaylar.filter(::tasinma)
            PlanSatiri(
                i.kimlik, i.baslik, i.tur, i.durum, i.saat, b?.anMs, b?.kesin ?: false, fark,
                ertelemeSayisi = tasinmalar.size,
                tasindigiGunler = tasinmalar.mapNotNull { gunu(it.planMs) }.filter { it != tarih }.distinct().sorted(),
                gunIciKaydirma = olaylar.count { !tasinma(it) && gunu(it.planMs) == tarih },
            )
        }.sortedWith(compareBy<PlanSatiri>({ it.planSaati == null }, { it.planSaati }, { it.baslik }))
        val isler = aranan(a)
        val buGundenTasinan = ertelemeOlaylari.filter { it.planMs != null && gun.icerir(it.planMs) && tasinma(it) }
        val ertelemeler = buGundenTasinan
            .groupBy { it.kimlik }
            .map { (kimlik, l) ->
                val son = l.maxBy { it.anMs }
                Erteleme(kimlik, isler[kimlik]?.baslik ?: "Silinmiş bir iş", l.minBy { it.anMs }.planMs, son.yeniPlanMs, son.anMs)
            }
            .filter { e -> isler[e.kimlik]?.let { it.gun != tarih } ?: true }
            .sortedBy { it.anMs }
        val farklar = satirlar.mapNotNull { it.farkDk }
        return PlanGercek(
            ertelemeSayisi = buGundenTasinan.size,
            gunIciKaydirma = ertelemeOlaylari.count { it.planMs != null && gun.icerir(it.planMs) && !tasinma(it) },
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

    fun neYapiyordu(h: GunHalkasi, ms: Long): AnCevabi {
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
                val bilgi = UygulamaBilgisi(d.paket, d.uygulamaAdi ?: d.paket, d.tur ?: UygulamaTuru.DIGER)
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
        if (h.kapsam[Kaynak.EKRAN]?.icerir(ms) == true) {
            return AnCevabi(ms, AnTuru.ARA, "Telefon kenardaydı", "Kısa bir ara; ekran kapalıydı", null)
        }
        return AnCevabi(ms, AnTuru.BILINMIYOR, "Bu an için veri yok", null, null)
    }
}
