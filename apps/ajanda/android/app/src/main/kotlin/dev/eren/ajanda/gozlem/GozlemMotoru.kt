package dev.eren.ajanda.gozlem

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Kulis'in ana ekranı için tek çağrıda gelen her şey ([GozlemMotoru.kulis]). */
data class KulisOzeti(
    val bugun: GunGorunumu,
    val hafta: HaftaGorunumu,
    val rekorlar: List<Rekor>,
    val seriler: List<Seri>,
    val icgoruler: IcgoruDurumu,
    val kaynaklar: List<KaynakDurumu>,
)

/**
 * Gözlem motorunun tek giriş noktası (arayüz yalnız bunu tanır). Üretimde `Gozlem.motor(context)`; önizleme ve
 * testte [OrnekGozlem] ya da sahte kaynaklarla doğrudan kurulur.
 *
 * Bütün yöntemler eşzamanlıdır (depo dosyası ve çekirdek okunur): ana iş parçacığından çağırma. İş parçacığı
 * güvenlidir. Saat tek kaynaktan, [saat]'ten gelir (Sahne'nin `SahneEtkinligi.Veri.saat`'iyle aynı biçim); gün sınırı
 * saatin dilimindedir (cihazın şimdiki dilimi; takvimle aynı kural).
 *
 * Tipik akış: Kulis açılınca arka planda [topla] sonra [kulis]; halkaya dokunulunca [GunHalkasi.neYapiyordu];
 * izin kartı [kaynaklar]; ayar ekranı [kaynagiAc] ve [kaynagiSil].
 */
class GozlemMotoru(
    val depo: GozlemDeposu,
    private val kaynaklar: GozlemKaynaklari,
    private val saat: () -> ZonedDateTime,
) {
    private val kayit = GozlemKayitlari(depo)
    private val toplayici = GozlemToplayici(kayit, kaynaklar, saat)

    // ---- kaynaklar -----------------------------------------------------------------------------------------------

    /** Kaynakların açık/kapalı, izin ve veri durumu (izin kartı). */
    fun kaynaklar(): List<KaynakDurumu> = Kaynak.entries.map { k ->
        val im = kayit.imlec(k)
        val ilk = Defter.entries.filter { it.kaynak == k && it != Defter.IS }.mapNotNull { depo.ilkAn(it) }.minOrNull()
            ?: if (k == Kaynak.AJANDA) im.ilkMs else null
        KaynakDurumu(k, kayit.acikMi(k), kaynaklar.izin(k), ilk, im.sonMs)
    }

    /** Kaynağı açar ya da kapatır. Kapalı kaynak toplanmaz ve hesaplara girmez; verisi silinene dek durur. */
    fun kaynagiAc(k: Kaynak, acik: Boolean) {
        kayit.acikYaz(k, acik, simdiMs())
        temizle()
    }

    /** Kaynağın bütün verisini siler (ham işaretler, imleç, kaynağa ait tablolar). Silinen dönem geri doldurulmaz. */
    fun kaynagiSil(k: Kaynak) {
        depo.sil(k)
        kayit.silindiYaz(k, simdiMs())
        temizle()
    }

    // ---- toplama -------------------------------------------------------------------------------------------------

    fun topla(): ToplamaSonucu = toplayici.topla().also { temizle() }

    /** Şarj alıcısından (an kesin). */
    fun sarjDegisti(takili: Boolean, yuzde: Int?) {
        toplayici.sarjDegisti(takili, yuzde)
        temizle()
    }

    /** Çekirdek gözlemcisinden: ajanda izi hemen yenilenir (bitiş anı kesinleşir). */
    fun ajandaDegisti() {
        toplayici.ajandaDegisti()
        temizle()
    }

    // ---- günler --------------------------------------------------------------------------------------------------

    fun bugun(): LocalDate = saat().toLocalDate()

    /** Günün halkası, sayıları, planı ve anlatısı. */
    fun gun(tarih: LocalDate = bugun()): GunGorunumu = Toplu(saat()).gun(tarih)

    /** Halkada bir anın cevabı (o anın günü hesaplanır). */
    fun neYapiyordu(an: ZonedDateTime): AnCevabi {
        val simdi = saat()
        val tarih = an.withZoneSameInstant(simdi.zone).toLocalDate()
        return Toplu(simdi).gun(tarih).halka.neYapiyordu(an.toInstant().toEpochMilli())
    }

    /** [gun]'ün haftası (Pazartesi-Pazar), önceki haftayla ve haftanın adıyla. */
    fun hafta(gun: LocalDate = bugun()): HaftaGorunumu = Toplu(saat()).hafta(gun)

    fun rekorlar(): List<Rekor> = Toplu(saat()).let { Rekorlar.hesapla(it.gecmis(), it.bugun) }

    fun seriler(): List<Seri> = Toplu(saat()).let { Seriler.hesapla(it.gecmis(), it.bugun) }

    fun icgoruler(): IcgoruDurumu = Toplu(saat()).let { t -> Icgoruler.hesapla(t.gecmis().filter { !it.tarih.isBefore(t.bugun.minusDays(ICGORU_GUN)) }) }

    /** Kulis'in ana ekranı: bugün, bu hafta, rekorlar, seriler, içgörüler ve kaynaklar tek geçişte. */
    fun kulis(): KulisOzeti {
        val t = Toplu(saat())
        val gecmis = t.gecmis()
        return KulisOzeti(
            bugun = t.gun(t.bugun),
            hafta = t.hafta(t.bugun),
            rekorlar = Rekorlar.hesapla(gecmis, t.bugun),
            seriler = Seriler.hesapla(gecmis, t.bugun),
            icgoruler = Icgoruler.hesapla(gecmis.filter { !it.tarih.isBefore(t.bugun.minusDays(ICGORU_GUN)) }),
            kaynaklar = kaynaklar(),
        )
    }

    /** Verinin başladığı günden bugüne günlük özetler (en çok [GECMIS_GUN] gün). */
    fun gecmis(): List<GunOzeti> = Toplu(saat()).gecmis()

    // ---- iç ------------------------------------------------------------------------------------------------------

    private fun simdiMs() = saat().toInstant().toEpochMilli()

    /**
     * Biten günlerin hesabı ve görünümü önbellekte durur; depo değişince ya da dilim değişince bayatlar. Hesap
     * (sayılar) ile görünüm (anlatı dahil) ayrı tutulur: anlatı önceki günlerin sayılarını ister, görünümlerini değil.
     */
    private val onbellek = HashMap<LocalDate, GunGorunumu>()
    private val hesapOnbellegi = HashMap<LocalDate, GunHesabi.Sonuc>()
    private var onbellekAnahtari: Pair<Long, ZoneId>? = null

    @Synchronized
    private fun temizle() {
        onbellek.clear()
        hesapOnbellegi.clear()
        onbellekAnahtari = null
    }

    @Synchronized
    private fun anahtarDenetle(dilim: ZoneId) {
        if (onbellekAnahtari != (depo.surum to dilim)) {
            onbellek.clear()
            hesapOnbellegi.clear()
            onbellekAnahtari = depo.surum to dilim
        }
    }

    @Synchronized
    private fun onbellekten(tarih: LocalDate, dilim: ZoneId): GunGorunumu? {
        anahtarDenetle(dilim)
        return onbellek[tarih]
    }

    @Synchronized
    private fun onbellegeYaz(tarih: LocalDate, g: GunGorunumu) {
        onbellek[tarih] = g
    }

    @Synchronized
    private fun hesapOnbellekten(tarih: LocalDate, dilim: ZoneId): GunHesabi.Sonuc? {
        anahtarDenetle(dilim)
        return hesapOnbellegi[tarih]
    }

    @Synchronized
    private fun hesapOnbellegeYaz(tarih: LocalDate, s: GunHesabi.Sonuc) {
        hesapOnbellegi[tarih] = s
    }

    /** Tek bir hesap geçişi: aynı saat, aynı kaynak durumu, ajandanın bütün kayıtları ve iş olayları bir kez okunur. */
    private inner class Toplu(val simdi: ZonedDateTime) {
        val dilim: ZoneId = simdi.zone
        val simdiMs: Long = simdi.toInstant().toEpochMilli()
        val bugun: LocalDate = simdi.toLocalDate()
        private val calisan = Kaynak.entries.filter { toplayici.calisiyor(it) }.toSet()
        private val durumlar by lazy { kaynaklar() }
        private val uygulamalar by lazy { kayit.uygulamalar() }
        private val tumIsler by lazy { kaynaklar.ajanda?.tumu().orEmpty() }
        private val isOlaylari by lazy {
            depo.ilkAn(Defter.IS)?.let { kayit.isOlaylari(it, maxOf(it, simdiMs) + 2 * GozlemToplayici.GUN_MS) }.orEmpty()
        }

        private fun kapsam(k: Kaynak): Aralik? {
            val im = kayit.imlec(k)
            val ilk = im.ilkMs ?: return null
            val son = im.sonMs ?: return null
            return if (son > ilk) Aralik(ilk, son) else null
        }

        private fun bitti(tarih: LocalDate): Boolean =
            simdiMs >= tarih.plusDays(1).atStartOfDay(dilim).toInstant().toEpochMilli() + GunHesabi.SONRA_MS

        fun gun(tarih: LocalDate): GunGorunumu {
            val bitti = bitti(tarih)
            if (bitti) onbellekten(tarih, dilim)?.let { return it }
            val s = sonuc(tarih)
            val baglam = AnlatiBaglami.gunlerden((1L..7L).map { sonuc(tarih.minusDays(it)).ozet })
            val g = GunGorunumu(s.halka, s.ozet, s.plan, GunAnlatisi.kur(s.ozet, s.plan, s.halka, baglam), durumlar)
            if (bitti) onbellegeYaz(tarih, g)
            return g
        }

        /** Günün sayıları (anlatısız); biten gün önbellekte. */
        fun sonuc(tarih: LocalDate): GunHesabi.Sonuc {
            val bitti = bitti(tarih)
            if (bitti) hesapOnbellekten(tarih, dilim)?.let { return it }
            val s = hesapla(tarih)
            if (bitti) hesapOnbellegeYaz(tarih, s)
            return s
        }

        private fun hesapla(tarih: LocalDate): GunHesabi.Sonuc {
            val gunBasi = tarih.atStartOfDay(dilim).toInstant().toEpochMilli()
            val gunSonu = tarih.plusDays(1).atStartOfDay(dilim).toInstant().toEpochMilli()
            val genisBas = gunBasi - GunHesabi.ONCE_MS
            val genisSon = gunSonu + GunHesabi.SONRA_MS
            val uzunBas = gunBasi - 3 * GozlemToplayici.GUN_MS
            val girdi = GunGirdisi(
                tarih = tarih,
                dilim = dilim,
                simdiMs = simdiMs,
                ekran = if (Kaynak.EKRAN in calisan) KaynakVerisi(kayit.ekran(genisBas, genisSon), kapsam(Kaynak.EKRAN)) else null,
                uygulamalar = uygulamalar,
                adim = if (Kaynak.ADIM in calisan) KaynakVerisi(kayit.adim(uzunBas, genisSon), kapsam(Kaynak.ADIM)) else null,
                sarj = if (Kaynak.SARJ in calisan) KaynakVerisi(kayit.sarj(uzunBas, genisSon), kapsam(Kaynak.SARJ)) else null,
                ajanda = if (Kaynak.AJANDA in calisan) {
                    AjandaVerisi(kaynaklar.ajanda?.gun(tarih).orEmpty(), tumIsler, isOlaylari)
                } else null,
            )
            return GunHesabi.hesapla(girdi)
        }

        fun hafta(herhangi: LocalDate): HaftaGorunumu {
            val bas = Hafta.baslangic(herhangi)
            val haftaSonuclari = (0L..6L).map { sonuc(bas.plusDays(it)) }
            val gunler = haftaSonuclari.map { it.ozet }
            val gecmisler = gunler.filter { !it.tarih.isAfter(bugun) }
            val sayilar = Hafta.sayilar(gecmisler)
            val ilkVeri = ilkVeriGunu()
            val onceki = (1..ONCEKI_HAFTA).mapNotNull { n ->
                val b = bas.minusWeeks(n.toLong())
                if (ilkVeri == null || b.plusDays(6).isBefore(ilkVeri)) null
                else Hafta.sayilar((0L..6L).map { sonuc(b.plusDays(it)).ozet })
            }
            // §10.8 "Ertelenenlerin Dönüşü": bu hafta biten ve bu haftadan önce ertelenmiş işler.
            val haftaBasiMs = bas.atStartOfDay(dilim).toInstant().toEpochMilli()
            val oncedenErtelenen = isOlaylari.filter { it.tur == IsOlayTuru.ERTELENDI && it.anMs < haftaBasiMs }.map { it.kimlik }.toSet()
            val donen = haftaSonuclari.flatMap { s -> s.halka.bitenIsler.map { it.kimlik } }.distinct().count { it in oncedenErtelenen }
            return HaftaGorunumu(
                baslangic = bas,
                bitis = bas.plusDays(6),
                gunler = gunler,
                sayilar = sayilar,
                onceki = onceki.firstOrNull(),
                ad = Hafta.ad(sayilar, onceki, bas, donen),
                enVerimliGun = gecmisler.filter { (it.bitenIs ?: 0) > 0 }.maxByOrNull { it.bitenIs ?: 0 }?.tarih,
                enHareketliGun = gecmisler.filter { (it.adim ?: 0) > 0 }.maxByOrNull { it.adim ?: 0 }?.tarih,
            )
        }

        /** Çalışan kaynakların en eski verisinin günü. */
        fun ilkVeriGunu(): LocalDate? = calisan.mapNotNull { kayit.imlec(it).ilkMs }.minOrNull()
            ?.let { Instant.ofEpochMilli(it).atZone(dilim).toLocalDate() }

        fun gecmis(): List<GunOzeti> {
            val ilk = ilkVeriGunu() ?: return emptyList()
            val bas = maxOf(ilk, bugun.minusDays(GECMIS_GUN))
            val ozetler = ArrayList<GunOzeti>()
            var g = bas
            while (!g.isAfter(bugun)) {
                ozetler.add(sonuc(g).ozet)
                g = g.plusDays(1)
            }
            return ozetler
        }
    }

    companion object {
        /** Rekor ve seriler için geriye bakılan en çok gün. */
        const val GECMIS_GUN = 400L

        /** İçgörüler son bu kadar günden (alışkanlıklar değişir; eski günler bugünü anlatmaz). */
        const val ICGORU_GUN = 90L

        /** Haftanın adı için kişisel taban (önceki haftalar; §10.8 "4 haftalık ortalama"). */
        const val ONCEKI_HAFTA = Hafta.TABAN_HAFTA
    }
}
