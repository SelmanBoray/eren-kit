package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

// ---------------------------------------------------------------------------------------------------------------
// Kaynak arayüzleri: Android sarmalayıcıları (`AndroidGozlem.kt`) ve sahteleri bunları uygular
// ---------------------------------------------------------------------------------------------------------------

/** Telefon kullanımı (`UsageStatsManager`). */
interface KullanimOkuyucu {
    fun izin(): IzinDurumu

    /** `[basMs, bitMs]` aralığındaki olaylar (sıra şart değil). İzin yoksa ya da okunamazsa boş. */
    fun olaylar(basMs: Long, bitMs: Long): List<EkranOlayi>

    /** Paketin adı ve türü; paket artık yoksa `null`. */
    fun uygulama(paket: String): UygulamaBilgisi?
}

/** Adım sayacının anlık okuması (açılıştan beri kümülatif). */
data class AdimOkumasi(val sayac: Long, val acilistanBeriMs: Long, val acilisNo: Int?)

interface AdimOkuyucu {
    fun izin(): IzinDurumu

    /** Okunamazsa (izin yok, sensör susuyor) `null`. */
    fun oku(): AdimOkumasi?
}

data class SarjHali(val takili: Boolean, val yuzde: Int?)

interface SarjOkuyucu {
    fun oku(): SarjHali?
}

/** Ajandanın kendi kayıtları (çekirdek köprüsü: `takvim_gunu`, `liste`). */
interface AjandaOkuyucu {
    /** Günün öğeleri (tekrarın örnekleri dahil, kapalılar dahil); okunamazsa `null`. */
    fun gun(tarih: LocalDate): List<AjandaIsi>?

    /**
     * Bütün kayıtlar (tarihli ve tarihsiz, kapalılar dahil, silinenler hariç); tekrar eden seri [AjandaIsi.tekrarli]
     * işaretli ve örneksiz gelir. Okunamazsa `null`.
     */
    fun tumu(): List<AjandaIsi>?
}

/** Motorun kaynakları; `null` kaynak bu cihazda/yapıda yoktur ([IzinDurumu.CIHAZDA_YOK]). */
data class GozlemKaynaklari(
    val kullanim: KullanimOkuyucu? = null,
    val adim: AdimOkuyucu? = null,
    val sarj: SarjOkuyucu? = null,
    val ajanda: AjandaOkuyucu? = null,
) {
    fun izin(k: Kaynak): IzinDurumu = when (k) {
        Kaynak.EKRAN -> kullanim?.izin() ?: IzinDurumu.CIHAZDA_YOK
        Kaynak.ADIM -> adim?.izin() ?: IzinDurumu.CIHAZDA_YOK
        Kaynak.SARJ -> if (sarj != null) IzinDurumu.VAR else IzinDurumu.CIHAZDA_YOK
        Kaynak.AJANDA -> if (ajanda != null) IzinDurumu.VAR else IzinDurumu.CIHAZDA_YOK
    }
}

/** Bir toplamanın sonucu: kaynak başına yeni satır sayısı; hata veren kaynaklar ayrı. */
data class ToplamaSonucu(val yeniSatir: Map<Kaynak, Int>, val hatalilar: Set<Kaynak>)

/**
 * Ham işaretleri kaynaklardan okuyup depoya yazar. Periyodik işten ([GozlemIsi]), uygulama açılışından ve
 * arayüz Kulis'i açınca çağrılır; sık çağrılması zararsızdır (satırlar tekilleşir). Eşzamanlı; ana iş parçacığından
 * çağırma.
 *
 * Kurallar:
 * - Kapalı ya da izinsiz kaynak okunmaz (imleci de ilerlemez).
 * - Kullanım olayları imleçten (biraz örtüşerek) şimdiye okunur; ilk toplamada [GERI_DOLDURMA_MS] geriye gidilir
 *   (UsageStats birkaç günü saklar). Kullanıcının kapattığı ya da sildiği dönem geri doldurulmaz.
 * - Saat geri alındıysa (imleç gelecekte) son bir gün yeniden okunur; tekrar eden satır yazılmaz.
 * - Ajanda: işlerin şimdiki hali son görülenle ([GozlemKayitlari.iz]) karşılaştırılır; bitiş, iptal, yeniden açılma
 *   ve erteleme olayı çıkarılır. İlk toplamada yalnız iz alınır (geçmişe olay uydurulmaz).
 */
class GozlemToplayici(
    private val kayit: GozlemKayitlari,
    private val kaynaklar: GozlemKaynaklari,
    private val saat: () -> ZonedDateTime,
) {
    fun calisiyor(k: Kaynak): Boolean = kayit.acikMi(k) && kaynaklar.izin(k) == IzinDurumu.VAR

    @Synchronized
    fun topla(): ToplamaSonucu {
        val simdi = saat()
        val ms = simdi.toInstant().toEpochMilli()
        val yeni = LinkedHashMap<Kaynak, Int>()
        val hatali = LinkedHashSet<Kaynak>()
        for (k in Kaynak.entries) {
            if (!calisiyor(k)) continue
            try {
                yeni[k] = when (k) {
                    Kaynak.EKRAN -> ekranTopla(ms)
                    Kaynak.ADIM -> adimTopla(ms)
                    Kaynak.SARJ -> sarjTopla(ms)
                    Kaynak.AJANDA -> ajandaTopla(simdi)
                }
            } catch (e: Exception) {
                hatali.add(k)
            }
        }
        kayit.depo.buda(ms - HAM_SAKLAMA_GUN * GUN_MS)
        return ToplamaSonucu(yeni, hatali)
    }

    /** Şarj alıcısından: an kesindir. */
    @Synchronized
    fun sarjDegisti(takili: Boolean, yuzde: Int?) {
        if (!calisiyor(Kaynak.SARJ)) return
        val ms = saat().toInstant().toEpochMilli()
        kayit.sarjYaz(listOf(SarjOlayi(ms, takili, yuzde, kesin = true)))
        kayit.sonSarjYaz(takili)
        imlecIlerlet(Kaynak.SARJ, ms)
    }

    /** Çekirdek gözlemcisinden (kayıt değişti): yalnız ajanda izini yeniler; an fark edildiği andır. */
    @Synchronized
    fun ajandaDegisti(): Int = if (calisiyor(Kaynak.AJANDA)) ajandaTopla(saat()) else 0

    private fun imlecIlerlet(k: Kaynak, ms: Long, ilkAday: Long = ms) {
        val im = kayit.imlec(k)
        kayit.imlecYaz(k, GozlemKayitlari.Imlec(im.ilkMs ?: ilkAday, ms))
    }

    // ---- ekran ---------------------------------------------------------------------------------------------------

    private fun ekranTopla(ms: Long): Int {
        val okuyucu = kaynaklar.kullanim ?: return 0
        val im = kayit.imlec(Kaynak.EKRAN)
        val son = im.sonMs
        var bas = when {
            son == null -> ms - GERI_DOLDURMA_MS
            son > ms -> ms - GUN_MS
            else -> son - ORTUSME_MS
        }
        kayit.geriDoldurmaSiniri(Kaynak.EKRAN)?.let { bas = maxOf(bas, it) }
        bas = maxOf(bas, ms - GERI_DOLDURMA_MS)
        val olaylar = sikistir(okuyucu.olaylar(bas, ms).filter { it.anMs in bas..ms }.sortedBy { it.anMs })
        val yazilan = kayit.ekranYaz(olaylar)
        val bilinen = kayit.uygulamalar()
        val yeniPaketler = olaylar.mapNotNull { it.paket }.distinct().filter { it !in bilinen }
        kayit.uygulamaYaz(yeniPaketler.mapNotNull { runCatching { okuyucu.uygulama(it) }.getOrNull() })
        imlecIlerlet(Kaynak.EKRAN, ms, ilkAday = if (im.ilkMs == null) (olaylar.firstOrNull()?.anMs ?: ms) else ms)
        return yazilan
    }

    // ---- adım ve şarj --------------------------------------------------------------------------------------------

    private fun adimTopla(ms: Long): Int {
        val o = kaynaklar.adim?.oku() ?: return 0
        val n = kayit.adimYaz(listOf(AdimOrnegi(ms, o.sayac, o.acilistanBeriMs, o.acilisNo)))
        imlecIlerlet(Kaynak.ADIM, ms)
        return n
    }

    private fun sarjTopla(ms: Long): Int {
        val h = kaynaklar.sarj?.oku() ?: return 0
        var n = 0
        if (kayit.sonSarj() != h.takili) {
            n = kayit.sarjYaz(listOf(SarjOlayi(ms, h.takili, h.yuzde, kesin = false)))
            kayit.sonSarjYaz(h.takili)
        }
        imlecIlerlet(Kaynak.SARJ, ms)
        return n
    }

    // ---- ajanda --------------------------------------------------------------------------------------------------

    private fun ajandaTopla(simdi: ZonedDateTime): Int {
        val okuyucu = kaynaklar.ajanda ?: return 0
        val ms = simdi.toInstant().toEpochMilli()
        val dilim = simdi.zone
        val bugun = simdi.toLocalDate()
        val tumu = okuyucu.tumu() ?: throw IllegalStateException("ajanda okunamadı")
        val onceki = kayit.iz()
        val im = kayit.imlec(Kaynak.AJANDA)
        val ilkKez = im.sonMs == null

        val simdiki = LinkedHashMap<String, AjandaIsi>()
        for (i in tumu) if (i.ornekTarihi == null && !i.tekrarli) simdiki[i.kimlik] = i
        val okunamayanGunler = HashSet<LocalDate>()
        var g = bugun.minusDays(IZ_GERI_GUN)
        while (!g.isAfter(bugun.plusDays(IZ_ILERI_GUN))) {
            val gunun = okuyucu.gun(g)
            if (gunun == null) okunamayanGunler.add(g) else for (i in gunun) if (i.ornekTarihi != null) simdiki[i.kimlik] = i
            g = g.plusDays(1)
        }

        val olaylar = ArrayList<IsOlayi>()
        if (!ilkKez) {
            val sonMs = im.sonMs ?: ms
            for ((kimlik, i) in simdiki) {
                val o = onceki[kimlik]
                val planMs = planAni(i.gun, i.saat, dilim)
                val an = anTahmini(i.guncellemeMs, sonMs, ms)
                val kesin = i.guncellemeMs in (sonMs - ORTUSME_MS + 1)..ms
                if (o == null) {
                    if (i.durum == IsDurumu.TAMAM) olaylar.add(IsOlayi(i.guncellemeMs.takeIf { it in 1..ms } ?: ms, IsOlayTuru.BITTI, kimlik, planMs, null, kesin))
                    continue
                }
                when {
                    o.durum != IsDurumu.TAMAM && i.durum == IsDurumu.TAMAM ->
                        olaylar.add(IsOlayi(an, IsOlayTuru.BITTI, kimlik, planMs, null, kesin))
                    o.durum != IsDurumu.IPTAL && i.durum == IsDurumu.IPTAL ->
                        olaylar.add(IsOlayi(an, IsOlayTuru.IPTAL, kimlik, planMs, null, kesin))
                    o.durum != IsDurumu.ACIK && i.durum == IsDurumu.ACIK ->
                        olaylar.add(IsOlayi(an, IsOlayTuru.YENIDEN_ACILDI, kimlik, planMs, null, kesin))
                }
                if (o.durum == IsDurumu.ACIK && i.durum == IsDurumu.ACIK && ertelendiMi(o, i, planMs)) {
                    olaylar.add(IsOlayi(an, IsOlayTuru.ERTELENDI, kimlik, o.planMs, planMs, kesin))
                }
            }
        }

        // Yeni iz: şimdiki haller; okunamayan günlerin örnekleri eski haliyle kalır.
        val yeniIz = LinkedHashMap<String, GozlemKayitlari.IzSatiri>()
        for ((kimlik, o) in onceki) if (o.gun != null && o.gun in okunamayanGunler && kimlik.contains('@')) yeniIz[kimlik] = o
        for ((kimlik, i) in simdiki) {
            yeniIz[kimlik] = GozlemKayitlari.IzSatiri(i.durum, i.gun, i.saat, planAni(i.gun, i.saat, dilim), i.guncellemeMs)
        }
        kayit.izYaz(yeniIz)
        val n = kayit.isYaz(olaylar)
        imlecIlerlet(Kaynak.AJANDA, ms)
        return n
    }

    companion object {
        const val GUN_MS = 86_400_000L
        const val ORTUSME_MS = 10 * 60_000L
        const val GERI_DOLDURMA_MS = 10 * GUN_MS

        /** Ham satırların saklama süresi (günlük özetler bunlardan her seferinde yeniden hesaplanır). */
        const val HAM_SAKLAMA_GUN = 400L

        /** Ajanda izinin tekrar örneklerini kapsayan pencere (bugünden geri ve ileri gün). */
        const val IZ_GERI_GUN = 7L
        const val IZ_ILERI_GUN = 14L

        /** Art arda aynı paketin öne gelişi tek olaya iner (etkinlik değişimleri uygulama değişimi değildir). */
        fun sikistir(olaylar: List<EkranOlayi>): List<EkranOlayi> {
            val sonuc = ArrayList<EkranOlayi>(olaylar.size)
            var sonPaket: String? = null
            for (o in olaylar) {
                when (o.tur) {
                    EkranOlayTuru.UYGULAMA -> {
                        if (o.paket == sonPaket) continue
                        sonPaket = o.paket
                    }
                    EkranOlayTuru.UYGULAMA_ARKADA -> if (o.paket == sonPaket) sonPaket = null
                    EkranOlayTuru.EKRAN_KAPANDI, EkranOlayTuru.KAPANIS, EkranOlayTuru.ACILIS -> sonPaket = null
                    else -> {}
                }
                sonuc.add(o)
            }
            return sonuc
        }

        /** Saatsiz işte günün başı; tarihsizde `null`. */
        fun planAni(gun: LocalDate?, saat: LocalTime?, dilim: ZoneId): Long? =
            gun?.let { ZonedDateTime.of(it, saat ?: LocalTime.MIDNIGHT, dilim).toInstant().toEpochMilli() }

        /** Kaydın güncelleme anı son toplamadan bu yana ise o; değilse şimdi. */
        internal fun anTahmini(guncellemeMs: Long, sonMs: Long, ms: Long): Long =
            if (guncellemeMs in (sonMs - ORTUSME_MS + 1)..ms) guncellemeMs else ms

        /**
         * İş ileri mi alındı: iki ucu saatliyse an karşılaştırılır (dilim değişse de doğru); biri saatsizse gün
         * (saatsiz işin gün başı dilime göre kayar). Tarihsize alınmak da ertelemedir; tarihsizken tarih almak değil.
         */
        internal fun ertelendiMi(o: GozlemKayitlari.IzSatiri, i: AjandaIsi, yeniPlanMs: Long?): Boolean {
            if (o.gun == null) return false
            if (i.gun == null) return true
            if (o.saat != null && i.saat != null && o.planMs != null && yeniPlanMs != null) return yeniPlanMs > o.planMs + 60_000
            return i.gun.isAfter(o.gun)
        }
    }
}
