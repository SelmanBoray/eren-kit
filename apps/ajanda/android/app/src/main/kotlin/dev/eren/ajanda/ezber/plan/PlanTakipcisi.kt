package dev.eren.ajanda.ezber.plan

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime

/**
 * Konuşma bağlamı (§4.3): bekleyen teklifler ve kesin sayılan planlar yalnız yapılandırılmış hâlleriyle tutulur.
 * İletiler konuşma içinde zaman sırasıyla verilmelidir. Saf ve iş parçacığı güvenli değildir (tek çağıran).
 *
 * Yol B: bir taraf gün+saatli teklif yapar, öbür taraf 12 saat içinde yeni zaman içermeyen bir onay verir.
 * Yol C: aynısı, onayı veren kullanıcının kendisi ([GonderenTuru.BEN]).
 * Gönderen bilinmiyorsa ya da teklifi ve onayı aynı taraf verdiyse kesin yoktur (fiş kalır).
 */
class PlanTakipcisi(
    private val taniyici: PlanTaniyici = PlanTaniyici(),
    private val saat: Clock = Clock.systemUTC(),
    /** §11 soru 6: grupta varsayılan yalnız fiş. */
    private val grupKesinOlabilir: Boolean = false,
    baslangic: List<BekleyenTeklif> = emptyList(),
) {
    private val bekleyenler = mutableMapOf<String, BekleyenTeklif>()
    private val kesinler = mutableMapOf<String, MutableList<KesinPlan>>()

    /**
     * Saatsiz teklifler: konuşmada son [BEKLEME_SURESI] içinde saatsiz bir buluşma teklifi ya da sorusu geçti ("yarın
     * kahve içelim mi?"). Bekleyen teklif doğurmaz (onaylanacak an yok); yalnız ardından bildirilen olayın bir özür
     * olabileceğini söyler ([Gerekce.TEKLIFE_CEVAP]). Seçeneksiz [BekleyenTeklif]: konuşma, teklif eden ve an; metin yok.
     */
    private val saatsizler = mutableMapOf<String, BekleyenTeklif>()

    private class KesinPlan(val an: Instant, val yerel: LocalDateTime)

    init {
        baslangic.forEach { if (it.secenekler.isEmpty()) saatsizler[it.konusmaKimligi] = it else bekleyenler[it.konusmaKimligi] = it }
    }

    /** Saklanmak üzere bekleyen teklifler (süresi dolanlar atılır). */
    fun bekleyenTeklifler(simdi: Instant = saat.instant()): List<BekleyenTeklif> {
        temizle(simdi)
        return bekleyenler.values.sortedBy { it.teklifAni }
    }

    /** Saklanmak üzere saatsiz teklifler (seçeneksiz; süresi dolanlar atılır). [baslangic]'a geri verilir. */
    fun saatsizTeklifler(simdi: Instant = saat.instant()): List<BekleyenTeklif> {
        temizle(simdi)
        return saatsizler.values.sortedBy { it.teklifAni }
    }

    fun isle(konusma: Konusma, ileti: Ileti): List<PlanBulgusu> {
        temizle(ileti.an)
        val c = taniyici.coz(ileti.metin, ileti.an)
        val grup = konusma.grup && !grupKesinOlabilir
        val cikti = mutableListOf<PlanBulgusu>()
        val bekleyen = bekleyenler[konusma.kimlik]

        if (c.engelli) return cikti
        if (c.ret) {
            if (bekleyen != null) {
                bekleyenler.remove(konusma.kimlik)
                cikti += bulgu(PlanSinifi.IPTAL_ISARETI, null, konusma, bekleyen.secenekler, c, ileti, bekleyen)
            }
            kesinler.remove(konusma.kimlik)?.filter { it.an.isAfter(ileti.an) }?.forEach {
                cikti += bulgu(PlanSinifi.IPTAL_ISARETI, null, konusma, listOf(it.yerel), c, ileti, null)
            }
            return cikti
        }

        // Bekleyen teklife onay mı? (Yeni zaman içermeyen ya da aynı zamanı yineleyen salt onay.)
        if (bekleyen != null && salinOnay(c) && tutarli(c, bekleyen)) {
            val gerekce = bekleyen.engeller.toMutableSet()
            val ayniTaraf = bekleyen.teklifEden == ileti.gonderen ||
                bekleyen.teklifEden == GonderenTuru.BILINMIYOR || ileti.gonderen == GonderenTuru.BILINMIYOR
            if (ayniTaraf) gerekce += Gerekce.AYNI_TARAF
            if (Duration.between(bekleyen.teklifAni, ileti.an) > ONAY_PENCERESI) gerekce += Gerekce.GEC_ONAY
            if (grup) gerekce += Gerekce.GRUP
            if (!bekleyen.kesinlesemez && gerekce.isEmpty() && bekleyen.secenekler.size == 1) {
                bekleyenler.remove(konusma.kimlik)
                val yol = if (ileti.gonderen == GonderenTuru.BEN) OnayYolu.C else OnayYolu.B
                kesinEkle(cikti, konusma, bekleyen.secenekler, c, ileti, yol, bekleyen)
            }
            // Kesinleşmeyen onay yeni bir şey doğurmaz: teklif zaten fiş olarak görüldü.
            return cikti
        }

        // Saatsiz buluşma teklifi ya da sorusu ("yarın kahve içelim mi?"): bekleyen teklif doğmaz ama ardından gelen
        // bildirim ona cevap olabilir. Bu iletinin kendisi değil, ondan önceki saatsiz teklif sayılır.
        val saatsiz = saatsizler[konusma.kimlik]
        if (c.secenekler.isEmpty() && taniyici.ortakTeklif(c)) {
            saatsizler[konusma.kimlik] = BekleyenTeklif(
                konusmaKimligi = konusma.kimlik, secenekler = emptyList(), etkinlik = null, yerTuru = null, ifade = "",
                teklifEden = ileti.gonderen, teklifAni = ileti.an, kesinlesemez = true, engeller = emptySet(),
            )
        }

        val k = taniyici.karar(c, konusma.grup && !grupKesinOlabilir)
        if (k.sinif == null) {
            // Ortak plan yok; belki karşı taraf bir olay bildiriyor. Teklif olmaz (bekleyen teklife dokunmaz); birebirde
            // açık anlı bildirim kesindir (onay yolu yok), aynı an yinelenirse ikinci kez çıkmaz. Konuşmada bekleyen bir
            // teklif ya da son 24 saatte saatsiz bir teklif varken bildirilen olay o teklife cevap olabilir ("yarın 3te
            // kahve?" ya da "yarın kahve içelim mi?" / "yarın 9da iş var" bir özürdür): kesinleşmez, en çok fiş olur
            // ([Gerekce.TEKLIFE_CEVAP]).
            val b = taniyici.bildirimKarari(c, konusma.grup, ileti.gonderen) ?: return cikti
            val an = b.an
            if (bekleyen != null || saatsiz != null) {
                val secenekler = if (b.sinif == PlanSinifi.KESIN && an != null) listOf(an) else c.secenekler
                cikti += bulgu(PlanSinifi.FIS, null, konusma, secenekler, c, ileti, null, b.gerekceler + Gerekce.TEKLIFE_CEVAP, c.bildirilen)
                return cikti
            }
            if (b.sinif == PlanSinifi.KESIN && an != null) {
                val anlik = an.atZone(taniyici.saatDilimi).toInstant()
                val liste = kesinler.getOrPut(konusma.kimlik) { mutableListOf() }
                if (liste.none { it.an == anlik }) {
                    liste += KesinPlan(anlik, an)
                    cikti += bulgu(PlanSinifi.KESIN, null, konusma, listOf(an), c, ileti, null, b.gerekceler, c.bildirilen)
                }
            } else {
                cikti += bulgu(PlanSinifi.FIS, null, konusma, c.secenekler, c, ileti, null, b.gerekceler, c.bildirilen)
            }
            return cikti
        }
        when (k.sinif) {
            PlanSinifi.KESIN -> kesinEkle(cikti, konusma, c.secenekler, c, ileti, OnayYolu.A, null)
            PlanSinifi.FIS -> cikti += bulgu(PlanSinifi.FIS, null, konusma, c.secenekler, c, ileti, null, k.gerekceler)
            PlanSinifi.GUN_FISI -> cikti += bulgu(PlanSinifi.GUN_FISI, null, konusma, emptyList(), c, ileti, null, k.gerekceler)
            else -> Unit
        }
        if (k.teklifMi && c.secenekler.isNotEmpty()) {
            val engeller = (k.gerekceler - Gerekce.TEKLIF_ONAYSIZ).toMutableSet()
            if (c.yalnizMusaitlik) engeller += Gerekce.MUSAITLIK_SORUSU
            if (Isaret.KOSUL in c.isaretler) engeller += Gerekce.KOSULLU_TEKLIF
            bekleyenler[konusma.kimlik] = BekleyenTeklif(
                konusmaKimligi = konusma.kimlik,
                secenekler = c.secenekler,
                etkinlik = c.etkinlik,
                yerTuru = c.yerTuru,
                ifade = c.ifade,
                teklifEden = ileti.gonderen,
                teklifAni = ileti.an,
                kesinlesemez = engeller.isNotEmpty() || c.secenekler.size != 1,
                engeller = engeller,
            )
        }
        // Daha önce kesin sayılan planın saati kaymış görünüyor mu?
        val yeni = c.secenekler.singleOrNull()
        if (yeni != null && k.sinif == PlanSinifi.FIS) {
            kesinler[konusma.kimlik]?.filter { it.yerel.toLocalDate() == yeni.toLocalDate() && it.yerel != yeni }
                ?.forEach { _ -> cikti += bulgu(PlanSinifi.KAYMA_ISARETI, null, konusma, listOf(yeni), c, ileti, null) }
        }
        return cikti
    }

    /** Teklif, ret, koşul ve başka eylem taşımayan onay. */
    private fun salinOnay(c: IletiCozumu): Boolean {
        val i = c.isaretler
        return c.onay && !c.teklif && Isaret.KOSUL !in i && Isaret.BASKA_EYLEM !in i &&
            c.zamanEngelleri.none { it != Gerekce.GUN_SOYLENMEDI }
    }

    /** Onaydaki zaman ifadeleri (varsa) bekleyen teklifin tek seçeneğiyle aynı olmalı. */
    private fun tutarli(c: IletiCozumu, b: BekleyenTeklif): Boolean {
        if (!c.gunSoylendi && !c.saatSoylendi) return true
        val hedef = b.secenekler.singleOrNull() ?: return false
        val gunUyar = !c.gunSoylendi || c.gunler == listOf(hedef.toLocalDate())
        val saatUyar = !c.saatSoylendi || c.saatler == listOf(hedef.toLocalTime())
        return gunUyar && saatUyar
    }

    private fun kesinEkle(
        cikti: MutableList<PlanBulgusu>,
        konusma: Konusma,
        secenekler: List<LocalDateTime>,
        c: IletiCozumu,
        ileti: Ileti,
        yol: OnayYolu,
        bekleyen: BekleyenTeklif?,
    ) {
        val yerel = secenekler.single()
        val an = yerel.atZone(taniyici.saatDilimi).toInstant()
        val liste = kesinler.getOrPut(konusma.kimlik) { mutableListOf() }
        if (liste.any { it.an == an }) return // aynı plan yinelendi: ikinci kez önerilmez
        liste.filter { it.yerel.toLocalDate() == yerel.toLocalDate() }.forEach { _ ->
            cikti += bulgu(PlanSinifi.KAYMA_ISARETI, null, konusma, listOf(yerel), c, ileti, null)
        }
        liste += KesinPlan(an, yerel)
        bekleyenler.remove(konusma.kimlik)
        cikti += bulgu(PlanSinifi.KESIN, yol, konusma, secenekler, c, ileti, bekleyen)
    }

    private fun bulgu(
        sinif: PlanSinifi,
        yol: OnayYolu?,
        konusma: Konusma,
        secenekler: List<LocalDateTime>,
        c: IletiCozumu,
        ileti: Ileti,
        bekleyen: BekleyenTeklif?,
        gerekce: Set<Gerekce> = emptySet(),
        bildirilen: Etkinlik? = null,
    ): PlanBulgusu {
        val etkinlik = bildirilen ?: bekleyen?.etkinlik ?: c.etkinlik
        val baslik = if (bildirilen != null) Sozluk.bildirimBasligi(konusma, bildirilen) else Sozluk.baslik(konusma, etkinlik)
        return PlanBulgusu(
            sinif = sinif,
            yol = yol,
            konusma = konusma,
            secenekler = secenekler,
            gun = secenekler.firstOrNull()?.toLocalDate() ?: c.gunler.firstOrNull(),
            gunBolumu = if (sinif == PlanSinifi.GUN_FISI) c.gunBolumu else null,
            saatDilimi = taniyici.saatDilimi,
            etkinlik = etkinlik,
            yerTuru = bekleyen?.yerTuru ?: c.yerTuru,
            baslik = baslik,
            ifade = bekleyen?.ifade ?: c.ifade,
            iletiAni = ileti.an,
            teklifAni = bekleyen?.teklifAni,
            gerekceler = gerekce,
        )
    }

    private fun temizle(simdi: Instant) {
        bekleyenler.values.removeAll { b ->
            Duration.between(b.teklifAni, simdi) > BEKLEME_SURESI ||
                b.secenekler.all { !it.atZone(taniyici.saatDilimi).toInstant().isAfter(simdi) }
        }
        saatsizler.values.removeAll { Duration.between(it.teklifAni, simdi) > BEKLEME_SURESI }
        kesinler.values.forEach { l -> l.removeAll { !it.an.plus(Duration.ofHours(1)).isAfter(simdi) } }
        kesinler.values.removeAll { it.isEmpty() }
    }

    companion object {
        val ONAY_PENCERESI: Duration = Duration.ofHours(12)
        val BEKLEME_SURESI: Duration = Duration.ofHours(24)
    }
}
