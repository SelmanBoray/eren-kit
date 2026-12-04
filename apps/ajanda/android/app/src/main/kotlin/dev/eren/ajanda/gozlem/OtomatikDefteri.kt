package dev.eren.ajanda.gozlem

import dev.eren.ajanda.ezber.plan.Etkinlik
import java.time.LocalDateTime
import java.time.ZoneId

/*
 * Kendiliğinden eklemenin (EZBER.md §4.4, §4.6; Z7) saklanan yarısı: ölçüm kapısı, kendini durdurma, kullanıcının
 * seçimi ve eklenenlerin defteri. Saf katman ([GozlemDeposu] tabloları); bütün yazımlar [MesajPlanDefteri.KILIT]'te.
 * İleti metni hiçbir yerde yok (§4.8): eklenenler defteri yalnız kaydın kendisinde de duranları (şablon başlık, konuşmanın
 * adı, an) ve tekilleştirme anahtarlarını tutar.
 */

/** Ölçüm kapısının ve kendini durdurmanın aritmetiği (EZBER.md §4.4). Saf. */
object OtomatikKapi {
    /** Kapı en az bu kadar karar verilmiş kesin aday birikince açılabilir. */
    const val EN_AZ_ADAY = 20

    /** ... bunların en az bu yüzdesi değiştirilmeden onaylandıysa ... */
    const val EN_AZ_YUZDE = 90

    /** ... ve değiştirilmeden onaylananlar en az bu kadar ayrı konuşmadan geldiyse. */
    const val EN_AZ_KONUSMA = 5

    /** Bu pencerede bu kadar geri alma otomatik kipi fiş kipine çevirir. */
    const val DURDURMA_SAYISI = 3
    const val DURDURMA_PENCERESI_MS = 14 * 86_400_000L

    fun acilir(o: PlanOlcumu, konusmaSayisi: Int): Boolean =
        o.karar >= EN_AZ_ADAY && o.degismeden * 100 >= o.karar * EN_AZ_YUZDE && konusmaSayisi >= EN_AZ_KONUSMA

    /**
     * [geriAlmalar] (anlar) son [DURDURMA_PENCERESI_MS] içinde ve [baslangicMs]'den (kullanıcının kipi son açtığı an)
     * sonra en az [DURDURMA_SAYISI] tane mi. Yeniden açmadan önceki geri almalar sayılmaz.
     */
    fun durur(geriAlmalar: Collection<Long>, simdiMs: Long, baslangicMs: Long): Boolean {
        val alt = maxOf(simdiMs - DURDURMA_PENCERESI_MS, baslangicMs)
        return geriAlmalar.count { it > alt && it <= simdiMs } >= DURDURMA_SAYISI
    }
}

/** Otomatik kipin hâli. Yalnız [ACIK]'ta kendiliğinden eklenir; ötekilerde aynı aday fiş olur. */
enum class OtomatikHal {
    /** Kapı kapalı (varsayılan): adaylar fiş, ölçüm sürüyor. */
    OLCULUYOR,

    /** Kapı kendiliğinden açıldı ya da kullanıcı atladı / yeniden açtı. */
    ACIK,

    /** Kendini durdurdu (§4.4); kullanıcı yeniden açabilir. */
    DURDU,

    /** Kullanıcı kapattı. */
    KAPATILDI,
}

/**
 * Otomatik eklemenin ekrana açılan durumu (UI'dan bağımsız).
 * @property kapiAtlandi kullanıcı kapı kendiliğinden açılmadan açtı.
 * @property olcum kapının sayacı; [konusmaSayisi] değiştirilmeden onaylananların ayrı konuşma sayısı (en çok 5).
 * @property duyuru bir kez söylenecek cümle (kapı açıldı ya da kendini durdurdu); gösterilince [OtomatikEkleme.duyuruyuGor].
 * @property servisGuncelDegil bağlı kipte servis `bildirim_yolu`'nu bilmiyor: kip açık olsa da planlar fiş olur
 *   ([OtomatikMetni.SERVIS_ESKI]). Yalnız kip açıkken hesaplanır.
 * @property son30GunEklenen, son30GunGeriAlinan "Otomatik ekleme açık · son 30 günde {n} plan, {k}'si geri alındı".
 */
data class OtomatikDurumu(
    val hal: OtomatikHal,
    val kapiAtlandi: Boolean,
    val kapiAcildiMs: Long?,
    val durduMs: Long?,
    val olcum: PlanOlcumu,
    val konusmaSayisi: Int,
    val duyuru: String?,
    val servisGuncelDegil: Boolean,
    val son30GunEklenen: Int,
    val son30GunGeriAlinan: Int,
) {
    /** Şu an bir kesin aday gelse kendiliğinden eklenir mi. */
    val ekliyor: Boolean get() = hal == OtomatikHal.ACIK && !servisGuncelDegil
}

/**
 * Kendiliğinden eklenen bir plan ("Son eklenenler", Köken satırı, geri alma, ret listesinden fişe dönüş).
 * @property id tekilleştirme anahtarı (konuşma kimliği ve an; fişin kimliğiyle aynı).
 * @property geriAlindiMs kullanıcı geri aldıysa anı; geri alınan plan yeniden doğmaz.
 */
data class EklenenPlan(
    val kayitId: String,
    val id: String,
    val konusmaKimligi: String,
    val konusmaAdi: String,
    val paket: String,
    val an: LocalDateTime,
    val dilim: ZoneId,
    val etkinlik: Etkinlik?,
    val baslik: String,
    val iletiAniMs: Long,
    val eklenmeMs: Long,
    val geriAlindiMs: Long? = null,
) {
    val geriAlindi: Boolean get() = geriAlindiMs != null

    /** Ret listesinden dönerken sunulacak fiş ([ifade]: reddedilen gövdenin zaman ifadesi). */
    fun fis(ifade: String): PlanFisi = PlanFisi(
        id = id, kesin = true, konusmaKimligi = konusmaKimligi, konusmaAdi = konusmaAdi, paket = paket, grup = false,
        secenekler = listOf(an), gun = an.toLocalDate(), gunBolumu = null, dilim = dilim, etkinlik = etkinlik,
        baslik = baslik, ifade = ifade.take(40), iletiAniMs = iletiAniMs, sonMs = an.atZone(dilim).toInstant().toEpochMilli(),
    )
}

/** Kullanıcıya görünen cümleler (EZBER.md §4.4, §4.6, §4.7). */
object OtomatikMetni {
    const val KAPI_ACILDI = "Otomatik ekleme açıldı: önerdiğim kesin planları neredeyse hep olduğu gibi onayladın. " +
        "Bundan sonra kesin planları kendim ekliyorum; her seferinde haber veririm, tek dokunuşla geri alırsın."
    const val DURDU = "Son iki haftada üç planı geri aldın; bir süre önce sorayım."
    const val SERVIS_ESKI = "PC servisi güncel değil; planlar şimdilik onayına sunuluyor"
    const val DEGISTIRMISTIN = "Bu planı değiştirmiştin. Yine de kaldırayım mı?"
    const val KOKEN = "bildirimden"

    /** "Otomatik ekleme açık · son 30 günde {n} plan, {k}'si geri alındı". */
    fun acikSatiri(n: Int, k: Int) = "Otomatik ekleme açık · son 30 günde $n plan, ${TurkceMetin.iyelik(k.toLong())} geri alındı"
}

class OtomatikDefteri(private val depo: GozlemDeposu) {
    companion object {
        /** Eklenenler defterinde bir satır en az bu kadar (ve planın anı geçene dek) durur. */
        const val SAKLAMA_MS = 90 * 86_400_000L
        const val OTUZ_GUN_MS = 30 * 86_400_000L

        private const val SECIM = "oto"
        private const val SECIM_MS = "oto_ms"
        private const val ACILDI = "acildi"
        private const val DURDU = "durdu"
        private const val DUYURU = "duyuru"
        private const val DUYURU_ACILDI = "acildi"
        private const val DUYURU_DURDU = "durdu"
    }

    private val kilit get() = MesajPlanDefteri.KILIT
    private fun acik() = depo.tablo(MesajPlanDefteri.AYAR)["acik"] == "1"
    private fun ayar() = depo.tablo(MesajPlanDefteri.AYAR)
    private fun hal_() = depo.tablo(MesajPlanDefteri.OTOMATIK)

    fun hal(): OtomatikHal = synchronized(kilit) {
        val a = ayar()
        val h = hal_()
        val secim = a[SECIM]
        val secimMs = a[SECIM_MS]?.toLongOrNull() ?: 0L
        val durdu = h[DURDU]?.toLongOrNull()
        when {
            secim == "kapa" -> OtomatikHal.KAPATILDI
            durdu != null && durdu >= secimMs -> OtomatikHal.DURDU
            secim == "ac" || h[ACILDI] != null -> OtomatikHal.ACIK
            else -> OtomatikHal.OLCULUYOR
        }
    }

    /** Durum; [servisGuncelDegil] çağıranın çekirdekten okuduğu (yalnız kip açıkken anlamlı). */
    fun durum(simdiMs: Long, servisGuncelDegil: Boolean): OtomatikDurumu = synchronized(kilit) {
        val a = ayar()
        val h = hal_()
        val defter = MesajPlanDefteri(depo)
        val son = eklenenler(simdiMs).filter { simdiMs - it.eklenmeMs < OTUZ_GUN_MS }
        OtomatikDurumu(
            hal = hal(),
            kapiAtlandi = a[SECIM] == "ac" && h[ACILDI] == null,
            kapiAcildiMs = h[ACILDI]?.toLongOrNull(),
            durduMs = h[DURDU]?.toLongOrNull(),
            olcum = defter.olcum(),
            konusmaSayisi = defter.olcumKonusmaSayisi(),
            duyuru = when (h[DUYURU]) {
                DUYURU_ACILDI -> OtomatikMetni.KAPI_ACILDI
                DUYURU_DURDU -> OtomatikMetni.DURDU
                else -> null
            },
            servisGuncelDegil = servisGuncelDegil,
            son30GunEklenen = son.size,
            son30GunGeriAlinan = son.count { it.geriAlindi },
        )
    }

    /**
     * Kullanıcının anahtarı (kalıcı ayar): [acik] doğruysa kapı atlanır ya da kendini durdurmuş kip yeniden açılır
     * (önceki geri almalar yeni durdurmaya sayılmaz); yanlışsa kip kapanır, adaylar fiş olur.
     */
    fun sec(acik: Boolean, simdiMs: Long) = synchronized(kilit) {
        depo.tabloYaz(MesajPlanDefteri.AYAR, ayar() + mapOf(SECIM to if (acik) "ac" else "kapa", SECIM_MS to simdiMs.toString()))
        val h = hal_()
        if (h[DUYURU] != null) depo.tabloYaz(MesajPlanDefteri.OTOMATIK, h - DUYURU)
    }

    /**
     * Ölçüm kapısını tartar (her sayılan kararda): kapı daha açılmadıysa ve koşullar ([OtomatikKapi.acilir]) tutuyorsa
     * açılır. Kip o an ölçülüyorduysa bunu bir kez söyler ([OtomatikDurumu.duyuru]). Döner: şimdi açıldı mı.
     */
    fun kapiyiTart(simdiMs: Long): Boolean = synchronized(kilit) {
        if (!acik()) return false
        val h = hal_()
        if (h[ACILDI] != null) return false
        val d = MesajPlanDefteri(depo)
        if (!OtomatikKapi.acilir(d.olcum(), d.olcumKonusmaSayisi())) return false
        val once = hal()
        var yeni = h + (ACILDI to simdiMs.toString())
        if (once == OtomatikHal.OLCULUYOR) yeni = yeni + (DUYURU to DUYURU_ACILDI)
        depo.tabloYaz(MesajPlanDefteri.OTOMATIK, yeni)
        true
    }

    fun duyuruGoruldu() = synchronized(kilit) {
        val h = hal_()
        if (h[DUYURU] != null) depo.tabloYaz(MesajPlanDefteri.OTOMATIK, h - DUYURU)
    }

    // ---- eklenenler ----------------------------------------------------------------------------------------------

    /** Kendiliğinden eklenenler, en yeni önce. Süresi dolanlar atılır. */
    fun eklenenler(simdiMs: Long): List<EklenenPlan> = synchronized(kilit) {
        val t = depo.tablo(MesajPlanDefteri.EKLENENLER)
        val kalan = t.filterValues { v -> coz(v)?.let { yasar(it, simdiMs) } == true }
        if (kalan.size != t.size) depo.tabloYaz(MesajPlanDefteri.EKLENENLER, kalan)
        kalan.values.mapNotNull(::coz).sortedWith(compareByDescending<EklenenPlan> { it.eklenmeMs }.thenBy { it.kayitId })
    }

    fun eklenen(kayitId: String): EklenenPlan? = synchronized(kilit) { depo.tablo(MesajPlanDefteri.EKLENENLER)[kayitId]?.let(::coz) }

    /** Aynı konuşmadan aynı an için daha önce eklenmiş ya da geri alınmış plan var mı (§4.5: yeniden doğmaz). */
    fun anahtarVar(id: String): Boolean = synchronized(kilit) {
        depo.tablo(MesajPlanDefteri.EKLENENLER).values.any { v -> coz(v)?.id == id }
    }

    /** Geri alınmamış eklenen var mı (ret listesine bakmaya değer mi). */
    fun bekleyenVar(): Boolean = synchronized(kilit) {
        depo.tablo(MesajPlanDefteri.EKLENENLER).values.any { v -> coz(v)?.geriAlindi == false }
    }

    fun eklendi(p: EklenenPlan) = synchronized(kilit) {
        if (!acik()) return
        depo.tabloYaz(MesajPlanDefteri.EKLENENLER, depo.tablo(MesajPlanDefteri.EKLENENLER) + (p.kayitId to kodla(p)))
    }

    /** Kayda dönüşemedi (ret listesinden fişe döndü ya da servis eş saydı): defterden çıkar. */
    fun kaldir(kayitId: String) = synchronized(kilit) {
        val t = depo.tablo(MesajPlanDefteri.EKLENENLER)
        if (kayitId in t) depo.tabloYaz(MesajPlanDefteri.EKLENENLER, t - kayitId)
    }

    /**
     * Kullanıcı geri aldı: satır işaretlenir; kip açıksa ve son 14 günde (kullanıcının kipi son açtığı andan beri) 3 geri
     * alma olduysa kip kendini durdurur ve bunu söyler. Döner: şimdi durdu mu.
     */
    fun geriAlindi(kayitId: String, simdiMs: Long): Boolean = synchronized(kilit) {
        val t = depo.tablo(MesajPlanDefteri.EKLENENLER)
        val p = t[kayitId]?.let(::coz) ?: return false
        if (p.geriAlindi) return false
        val yeni = t + (kayitId to kodla(p.copy(geriAlindiMs = simdiMs)))
        depo.tabloYaz(MesajPlanDefteri.EKLENENLER, yeni)
        if (hal() != OtomatikHal.ACIK) return false
        val baslangic = ayar()[SECIM_MS]?.toLongOrNull()?.takeIf { ayar()[SECIM] == "ac" } ?: 0L
        val anlar = yeni.values.mapNotNull { coz(it)?.geriAlindiMs }
        if (!OtomatikKapi.durur(anlar, simdiMs, baslangic)) return false
        depo.tabloYaz(MesajPlanDefteri.OTOMATIK, hal_() + mapOf(DURDU to simdiMs.toString(), DUYURU to DUYURU_DURDU))
        true
    }

    private fun yasar(p: EklenenPlan, simdiMs: Long): Boolean =
        simdiMs - p.eklenmeMs < SAKLAMA_MS || p.an.atZone(p.dilim).toInstant().toEpochMilli() > simdiMs

    // ---- kodlama (TSV; dizeler TsvKacis ile) ---------------------------------------------------------------------

    private fun kodla(p: EklenenPlan) = listOf(
        TsvKacis.kac(p.kayitId), TsvKacis.kac(p.id), p.konusmaKimligi, TsvKacis.kac(p.konusmaAdi), TsvKacis.kac(p.paket),
        p.an.toString(), p.dilim.id, p.etkinlik?.name ?: "-", TsvKacis.kac(p.baslik), p.iletiAniMs.toString(),
        p.eklenmeMs.toString(), p.geriAlindiMs?.toString() ?: "-",
    ).joinToString("\t")

    private fun coz(v: String): EklenenPlan? = runCatching {
        val p = v.split('\t')
        EklenenPlan(
            kayitId = TsvKacis.coz(p[0]), id = TsvKacis.coz(p[1]), konusmaKimligi = p[2], konusmaAdi = TsvKacis.coz(p[3]),
            paket = TsvKacis.coz(p[4]), an = LocalDateTime.parse(p[5]), dilim = ZoneId.of(p[6]),
            etkinlik = p[7].takeIf { it != "-" }?.let { k -> Etkinlik.entries.firstOrNull { it.name == k } },
            baslik = TsvKacis.coz(p[8]), iletiAniMs = p[9].toLong(), eklenmeMs = p[10].toLong(),
            geriAlindiMs = p[11].takeIf { it != "-" }?.toLong(),
        )
    }.getOrNull()
}
