package dev.eren.ajanda.ekran.sahne.kulis

import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.PC_PAKET_ONEKI
import dev.eren.ajanda.gozlem.Cihaz
import dev.eren.ajanda.gozlem.GunGorunumu
import dev.eren.ajanda.gozlem.GunOzeti
import dev.eren.ajanda.gozlem.HaftaGorunumu
import dev.eren.ajanda.gozlem.IsDurumu
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KulisOzeti
import dev.eren.ajanda.gozlem.Rekor
import dev.eren.ajanda.gozlem.duvarDakikasi
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.IsoFields
import kotlin.math.abs

/**
 * Motor çıktısını Kulis'in arayüz modeline çevirir (KULIS.md §13 "eşleyici"). Saf; saat motorun görünümünden gelir
 * ([dev.eren.ajanda.gozlem.GunHalkasi.simdiMs]). Hikâye ve başlık motorun anlatısıdır; burada yalnız az veri
 * durumunun cümlesi (§6) ve kenar notu (§10.4, motorda yok) eklenir.
 */
object KulisEsleyici {
    /** Pager'daki en çok gün (bugün dahil; §5.1 "sola 13 gün geriye"). */
    const val GUN_SAYISI = 14

    /** Az veri: günde bundan az ekran dakikası ve [AZ_AJANDA_OLAYI]'ndan az ajanda olayı (§6). */
    const val AZ_EKRAN_DK = 30
    const val AZ_AJANDA_OLAYI = 2

    /** Kenar notu eşikleri (§10.4): plan tuttu için en az saatli iş, ekransız ara (dk). */
    const val PLAN_NOTU_EN_AZ_IS = 2
    const val PLAN_PAYI_DK = 15
    const val EKRANSIZ_NOT_DK = 180

    /** Kadronun oturum sayısına giren en kısa dilim: halka bundan kısasını çizmez (`HalkaEsleyici`, [K] 30 sn). */
    const val KADRO_EN_KISA_MS = 30_000L

    /** Kenar notu "{iş} sonunda bitti ({kez}. ertelemeden sonra)": en az bu kadar taşınmış iş. */
    const val SONUNDA_EN_AZ_ERTELEME = 2

    /**
     * Yeni işaretleri toplar, sonra bütün Kulis'i okur ([oku]). Toplama uzun sürebilir (bazı telefonlarda adım sensörü
     * ilk adıma dek susar): Kulis açılırken önce [oku] ile eldeki veri gösterilir, bu ardından gelir.
     */
    fun yukle(kaynak: KulisKaynagi): KulisHali = try {
        kaynak.topla()
        oku(kaynak)
    } catch (e: Exception) {
        KulisHali.Hata(HataTuru.OKUMA)
    }

    /**
     * Kaynaktaki (toplanmış) veriden bütün Kulis'i okur; toplamaz. Okuma atarsa [HataTuru.OKUMA] (§6).
     *
     * Telefon kullanımı verisi varken izin kapatılmışsa bu bir hata sayfası **değildir** (belgeden sapma, §6): Kulis
     * izinsiz hâliyle açılır ([GunDurumu.IZIN_YOK]) ki kullanıcı kaynaklar bölümüne ulaşıp izni yeniden verebilsin ya
     * da toplanmış geçmişi silebilsin; satır iznin kapatıldığını söyler (`kaynak.KaynakMetni.IZIN_KAPATILDI`).
     */
    fun oku(kaynak: KulisKaynagi): KulisHali = try {
        val ozet = kaynak.ozet()
        val simdi = simdi(ozet.bugun)
        val afisHaftasi = if (simdi.dayOfWeek == DayOfWeek.MONDAY) kaynak.hafta(simdi.toLocalDate().minusDays(1)) else ozet.hafta
        KulisHali.Hazir(sayfalar(ozet, kaynak.gecmis(), afisHaftasi, kaynak::gun))
    } catch (e: Exception) {
        KulisHali.Hata(HataTuru.OKUMA)
    }

    /**
     * Sayfalar: verisi olan son [GUN_SAYISI] gün (§6 "veri silinmiş gün pager'da yok"), son sayfa her zaman bugün.
     * [gunGetir] geçmiş günlerin görünümünü verir.
     */
    fun sayfalar(
        ozet: KulisOzeti,
        gecmis: List<GunOzeti>,
        afisHaftasi: HaftaGorunumu = ozet.hafta,
        gunGetir: (LocalDate) -> GunGorunumu,
    ): KulisSayfalari {
        val simdi = simdi(ozet.bugun)
        val bugun = ozet.bugun.halka.tarih
        val kaynaklar = KulisKaynaklari.durumlardan(ozet.kaynaklar)
        val gunler = sayfaGunleri(gecmis, bugun).dropLast(1).map { gun(gunGetir(it), simdi, kaynaklar, ozet.rekorlar, ozet.hafta) } +
            gun(ozet.bugun, simdi, kaynaklar, ozet.rekorlar, ozet.hafta)
        return KulisSayfalari(
            simdi = simdi,
            gunler = gunler,
            kaynaklar = kaynaklar,
            ogrenme = ozet.icgoruler.ogreniyor,
            icgoruler = ozet.icgoruler,
            rekorlar = ozet.rekorlar,
            seriler = ozet.seriler,
            hafta = ozet.hafta,
            afis = afis(afisHaftasi, simdi),
            gecmis = gecmis,
        )
    }

    /**
     * Kulis'te sayfası olan günler, eskiden yeniye: verisi olan son [GUN_SAYISI] günün geçmişte kalanları ve (her zaman,
     * en sonda) bugün. Takvim'in gün başlığındaki koçan da (§4 G4) yalnız bu günlerde görünür.
     */
    fun sayfaGunleri(gecmis: List<GunOzeti>, bugun: LocalDate): List<LocalDate> {
        val enEski = bugun.minusDays((GUN_SAYISI - 1).toLong())
        return gecmis
            .filter { !it.bos && it.tarih.isBefore(bugun) && !it.tarih.isBefore(enEski) }
            .map { it.tarih }
            .distinct()
            .sorted() + bugun
    }

    /** Bir günün sayfası. */
    fun gun(g: GunGorunumu, simdi: ZonedDateTime, kaynaklar: KulisKaynaklari, rekorlar: List<Rekor>, hafta: HaftaGorunumu): KulisGunu {
        val o = g.ozet
        val tarih = g.halka.tarih
        val bugunMu = tarih == simdi.toLocalDate()
        val durum = durum(g, kaynaklar)
        val tumHikaye = HikayeCozucu.coz(g.anlati.paragraflar, g)
        val hikaye = if (durum == GunDurumu.AZ_VERI) {
            // Az veride tek cümle (§10.1): motorun ilk cümlesi.
            HikayeCozucu.coz(listOfNotNull(ilkCumle(g.anlati.paragraflar.firstOrNull())), g)
        } else {
            tumHikaye
        }
        return KulisGunu(
            tarih = tarih,
            bugunMu = bugunMu,
            durum = durum,
            kapanmis = o.tamamlandi,
            baslik = if (durum == GunDurumu.AZ_VERI) KulisMetin.azVeriBasligi(bugunMu) else g.anlati.baslik,
            gunSuruyor = bugunMu && simdi.toLocalTime().isBefore(KulisMetin.GUN_SURUYOR_SONU),
            hikaye = hikaye,
            kenarNotu = if (durum == GunDurumu.AZ_VERI) null else kenarNotu(g, rekorlar, hafta),
            gorunum = g,
            kocanlar = Kocanlar(
                o.ekranDk, o.elAlma, o.adim, o.bitenIs, o.planliIs, o.erteleme,
                planliBiten = o.planliBiten,
                kalan = o.kalanIs,
                adimYaklasik = adimYaklasik(o),
            ),
            plan = g.plan?.satirlar?.map { s ->
                PlanSatiriModeli(
                    kimlik = s.kimlik,
                    baslik = s.baslik,
                    planDk = s.planSaati?.let { it.hour * 60 + it.minute },
                    bitisDk = s.bitisMs?.let { gunBasindan(it, g) },
                    bitisKesin = s.bitisKesin,
                    farkDk = s.farkDk,
                    durum = s.durum,
                    ertelemeSayisi = s.ertelemeSayisi,
                    tasindigiGunler = s.tasindigiGunler,
                )
            },
            kadro = o.enCokUygulamalar.filter { it.tur.sayilir }.take(5).map { u ->
                val oturum = g.halka.ekranDilimleri.count { it.paket == u.paket && it.sureMs >= KADRO_EN_KISA_MS }
                KadroSatiri(u.paket, u.ad, KulisGrubu.turden(u.tur), u.dakika, oturum)
            } + o.pc?.enCok.orEmpty().filter { it.tur.sayilir }.take(5).map { u ->
                // Bilgisayar satırı (KULIS-KAYNAKLAR.md §7.3): kadro cihazlar arası en uzun beştir; anahtar önekli
                // (telefon paketiyle karışmasın, halkada yalnız bilgisayar dilimleri vurgulansın).
                val oturum = g.halka.pcDilimleri.count { it.kimlik == u.paket && it.sureMs >= KADRO_EN_KISA_MS }
                KadroSatiri(PC_PAKET_ONEKI + u.paket, u.ad, KulisGrubu.turden(u.tur), u.dakika, oturum, Cihaz.PC)
            },
            rekorlar = rekorlar.filter { it.tarih == tarih },
            ilkDokunusDk = o.ilkElAlmaDk,
            sonEkranDk = o.sonKullanimDk,
            repertuvar = if (repertuvarGorunur(kaynaklar)) repertuvar(g) else emptyList(),
            repertuvarBosluklari = if (repertuvarGorunur(kaynaklar)) repertuvarBosluklari(g) else emptyList(),
        )
    }

    /**
     * Günün, çalan medyanın bilinmediği aralıkları (halkadakilerle aynı: [HalkaEsleyici.medyaBosluklari]). Repertuvar
     * bunları notunda söyler: listede olmayan, çalmamış olmayabilir.
     */
    fun repertuvarBosluklari(g: GunGorunumu): List<RepertuvarBoslugu> {
        val h = g.halka
        val gecenSon = minOf(h.bitMs, maxOf(h.basMs, h.simdiMs))
        return HalkaEsleyici.medyaBosluklari(g).map { a ->
            RepertuvarBoslugu(
                basDk = gunBasindan(a.basMs, g).coerceIn(0, 1440),
                // Gün sonunda biten aralık ertesi günün 00:00'ı değil, bu günün 24:00'ıdır.
                bitDk = if (a.bitMs >= h.bitMs) 1440 else gunBasindan(a.bitMs, g).coerceIn(0, 1440),
                butunGun = a.basMs <= h.basMs && a.bitMs >= gecenSon,
            )
        }
    }

    /**
     * Repertuvar yalnız çalan medya kaynağı çalışıyorken ve adlar saklanıyorken görünür (KULIS-KAYNAKLAR.md §7.4):
     * ad saklama kapalıyken satırlar adsız kalırdı; bölüm o zaman hiç çizilmez.
     */
    fun repertuvarGorunur(kaynaklar: KulisKaynaklari): Boolean =
        kaynaklar.medya == KaynakHali.ACIK &&
            kaynaklar.ham.firstOrNull { it.kaynak == Kaynak.MEDYA }?.medya?.adlarSaklaniyor != false

    /**
     * Günün repertuvarı: aynı uygulamada aynı başlık tek satır (süreler toplanır, kaç kez çaldığı sayılır); başlıksız
     * oturumlar uygulama başına tek satır. Sıra süreye göre (eşitlikte önce çalan).
     */
    fun repertuvar(g: GunGorunumu): List<RepertuvarSatiri> =
        g.halka.medya.groupBy { it.paket to it.baslik }.values.map { l ->
            val sirali = l.sortedBy { it.basMs }
            val ms = sirali.sumOf { it.sureMs }
            RepertuvarSatiri(
                baslik = sirali.first().baslik,
                sanatci = sirali.lastOrNull { it.sanatci != null }?.sanatci,
                uygulama = sirali.first().kaynakAdi,
                dk = ((ms + 30_000) / 60_000).toInt().coerceAtLeast(1),
                kez = sirali.size,
                ilkDk = gunBasindan(sirali.first().basMs, g).coerceIn(0, 1439),
            ) to ms
        }.sortedWith(compareByDescending<Pair<RepertuvarSatiri, Long>> { it.second }.thenBy { it.first.ilkDk }).map { it.first }

    /**
     * Günün adım sayısı yaklaşık mı: adım biliniyor ama motor ona güvenmiyor ([GunOzeti.adimGuvenilir] yok). Eşik
     * motorunkidir (belirsiz pay günün adımının onda birinden çok): arayüzün "yaklaşık" dediği gün ile motorun rekor ve
     * içgörüden çıkardığı gün aynı gündür; ikinci bir eşik tutulmaz.
     */
    fun adimYaklasik(o: GunOzeti): Boolean = o.adim != null && o.adimGuvenilir == null

    /** §6: izin yok > az veri > dolu. */
    fun durum(g: GunGorunumu, kaynaklar: KulisKaynaklari): GunDurumu {
        val o = g.ozet
        if (kaynaklar.kullanim != KaynakHali.ACIK) return GunDurumu.IZIN_YOK
        if (o.bos) return GunDurumu.AZ_VERI
        val ajandaOlayi = (o.bitenIs ?: 0) + (o.erteleme ?: 0)
        return if ((o.ekranDk ?: 0) < AZ_EKRAN_DK && ajandaOlayi < AZ_AJANDA_OLAYI) GunDurumu.AZ_VERI else GunDurumu.DOLU
    }

    /**
     * Kenar notu (§10.4), seçim sırası: bu gün kırılan rekor > plan tuttu > en uzun ekransız ara ≥ 3 sa (uyku dışı;
     * motorun odak blokları zaten uyku dışıdır) > haftanın en çok adımı (yalnız motorun güvendiği sayıyla).
     */
    fun kenarNotu(g: GunGorunumu, rekorlar: List<Rekor>, hafta: HaftaGorunumu): KenarNotu? {
        val tarih = g.halka.tarih
        rekorlar.firstOrNull { it.yeni && it.tarih == tarih }?.let { return KenarNotu(KulisMetin.rekorNotu(it.tur, it.deger), plan = false) }
        // Motorun saatli işleri ([GunOzeti.saatliIs]): bitti ama bitiş saati bilinmeyen iş ne tuttu ne kaçtı, sayılmaz.
        val saatliler = g.plan?.satirlar.orEmpty()
            .filter { it.planSaati != null && it.durum != IsDurumu.IPTAL && !(it.durum == IsDurumu.TAMAM && it.farkDk == null) }
        // Başlık zaten "Plan tuttu." (gün sürerken "Plan şimdilik tutuyor.") diyorsa kenar notu aynı şeyi tekrarlamaz.
        if (g.anlati.baslik !in KulisMetin.PLAN_TUTTU_BASLIKLARI && saatliler.size >= PLAN_NOTU_EN_AZ_IS &&
            saatliler.all { it.durum == IsDurumu.TAMAM && it.farkDk != null && abs(it.farkDk!!) <= PLAN_PAYI_DK }
        ) {
            return KenarNotu(KulisMetin.PLAN_TUTTU_NOTU, plan = true)
        }
        g.halka.odakBloklari.maxByOrNull { it.sureDk }?.takeIf { it.sureDk >= EKRANSIZ_NOT_DK }?.let { b ->
            return KenarNotu(KulisMetin.ekransizNotu(g.halka.yerel(b.basMs).toLocalTime(), g.halka.yerel(b.bitMs).toLocalTime()), plan = false)
        }
        // Yaklaşık sayı (bir kısmı komşu günün olabilir) "haftanın en çoğu" diye yazılmaz.
        val adim = g.ozet.adimGuvenilir
        val adimliGun = hafta.gunler.count { (it.adim ?: 0) > 0 }
        if (adim != null && adim > 0 && hafta.enHareketliGun == tarih && adimliGun >= 3) {
            return KenarNotu(KulisMetin.yuruyusNotu(adim), plan = false)
        }
        // §10.4 "{is} sonunda bitti ({kez}. ertelemeden sonra)": bu gün biten, en az iki kez taşınmış iş.
        g.plan?.satirlar.orEmpty().filter { it.durum == IsDurumu.TAMAM && it.ertelemeSayisi >= SONUNDA_EN_AZ_ERTELEME }
            .maxByOrNull { it.ertelemeSayisi }?.let { s ->
                return KenarNotu("${s.baslik} sonunda bitti (${s.ertelemeSayisi}. ertelemeden sonra)", plan = false)
            }
        return null
    }

    /** Haftanın afişi kartı (§5.10); haftada hiç veri yoksa kart yok. */
    fun afis(hafta: HaftaGorunumu, simdi: ZonedDateTime): AfisOzeti? {
        if (hafta.sayilar.veriliGun == 0) return null
        val gun = simdi.dayOfWeek
        val ustte = gun == DayOfWeek.MONDAY || (gun == DayOfWeek.SUNDAY && !simdi.toLocalTime().isBefore(KulisMetin.GUN_SURUYOR_SONU))
        return AfisOzeti(
            ad = hafta.ad.ad,
            altSatir = hafta.ad.neden,
            baslangic = hafta.baslangic,
            bitis = hafta.bitis,
            gorselNo = hafta.baslangic.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) % 7 + 1,
            ustte = ustte,
        )
    }

    /** Motorun "şimdi"si (bugünün halkasından). */
    fun simdi(bugun: GunGorunumu): ZonedDateTime = Instant.ofEpochMilli(bugun.halka.simdiMs).atZone(bugun.halka.dilim)

    /** Paragrafın ilk cümlesi (nokta, soru ya da ünlemle biten). */
    internal fun ilkCumle(paragraf: String?): String? {
        paragraf ?: return null
        val m = Regex("""^.*?[.!?…](?=\s|$)""").find(paragraf.trim())
        return m?.value ?: paragraf.trim().ifEmpty { null }
    }

    /** Günün dakikası, duvar saatiyle (yaz saati gününde de; gece yarısını aşan bitiş > 1440). */
    private fun gunBasindan(ms: Long, g: GunGorunumu): Int =
        duvarDakikasi(Instant.ofEpochMilli(ms).atZone(g.halka.dilim), g.halka.tarih)
}
