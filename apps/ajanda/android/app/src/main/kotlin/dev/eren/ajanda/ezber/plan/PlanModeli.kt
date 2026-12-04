package dev.eren.ajanda.ezber.plan

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/*
 * Plan tanıyıcının dış yüzü (EZBER.md §4.2-§4.5). Saf Kotlin: Android'e bağlı değil.
 * İleti metni hiçbir sonuç nesnesinde taşınmaz (§4.8); yalnız en çok 40 karakterlik zaman ifadesi taşınır.
 */

/** İletiyi kim yazdı. Gruptaki gönderenlerin adları tanıyıcıya hiç verilmez (§4.8). */
enum class GonderenTuru { BEN, KARSI, BILINMIYOR }

/** Tek ileti: metin yalnız bellekte okunur; [an] referans andır (işlem anı değil, §4.2 adım 1). */
data class Ileti(val metin: String, val an: Instant, val gonderen: GonderenTuru)

/** Konuşma: birebirde karşıdakinin görünen adı, grupta grubun adı. [kimlik] uygulamanın konuşma anahtarı. */
data class Konusma(val kimlik: String, val ad: String, val grup: Boolean)

enum class PlanSinifi {
    /**
     * Kendiliğinden eklemeye aday, tek ve açık an: §4.3 onay yollarından biri ([PlanBulgusu.yol]) ya da birebirde
     * karşı tarafın bildirdiği olay ([Gerekce.BILDIRIM], yol yok; kullanıcı kararı 2026-12-04).
     */
    KESIN,
    /** Gün ve saatli öneri fişi; [PlanBulgusu.secenekler] birden çoksa kullanıcı seçer. */
    FIS,
    /** Yalnız günlü öneri (günlük kayıt önerisi). */
    GUN_FISI,
    /** Aynı konuşmada daha önce görülen plan iptal olmuş görünüyor (§4.5 son satır); kendiliğinden hiçbir şey değişmez. */
    IPTAL_ISARETI,
    /** Aynı konuşmada daha önce kesin sayılan planın saati kaymış görünüyor (§4.5 son satır). */
    KAYMA_ISARETI,
}

/** §4.3: A tek iletide, B teklif + karşı tarafın onayı, C karşı tarafın teklifine kullanıcının kendi onayı. */
enum class OnayYolu { A, B, C }

enum class GunBolumu { SABAH, OGLE, OGLEDEN_SONRA, AKSAM, GECE }

/** Bir bulgunun neden en çok o sınıfta kaldığı. Tanılama ve derlem raporu için; metin içermez. */
enum class Gerekce {
    TEKLIF_ONAYSIZ,
    BELIRSIZ_SAAT,
    BELIRSIZ_GUN,
    GECE_YARISI,
    GUN_SOYLENMEDI,
    ARALIK,
    COKLU_ZAMAN,
    KOSUL,
    ZAYIF_ONAY,
    BASKA_EYLEM,
    GRUP,
    AYNI_TARAF,
    GEC_ONAY,
    KOSULLU_TEKLIF,
    MUSAITLIK_SORUSU,
    /**
     * Karşı taraf kullanıcıya bir olay bildiriyor ("yarın 9da iş var"); teklif ya da onay değil, bekleyen teklif
     * doğurmaz, sonraki onay bir şey değiştirmez. Birebirde an tek ve açıksa bulgu [PlanSinifi.KESIN]'dir (yolsuz);
     * grupta ya da saat belirsizken en çok [PlanSinifi.FIS] ([PlanTaniyici.bildirimKarari]).
     */
    BILDIRIM,
    /**
     * Bildirilen olay, aynı konuşmada bekleyen bir teklifin ardından geldi ("yarın 3te kahve içelim mi?" / "yarın 3te
     * iş var"): bağlamda bir özür ya da ret gibi okunur, kendiliğinden eklenmez; en çok fiştir.
     */
    TEKLIFE_CEVAP,
}

/**
 * Tanıyıcının bir bulgusu. Kesin sınıfta [secenekler] tam bir öğedir.
 * Tekilleştirme (§4.5) girdileri: [konusma] (kimlik ve ad), [etkinlik], [gun], [secenekler], [an], [tekilAnahtari].
 */
data class PlanBulgusu(
    val sinif: PlanSinifi,
    val yol: OnayYolu?,
    val konusma: Konusma,
    val secenekler: List<LocalDateTime>,
    val gun: LocalDate?,
    val gunBolumu: GunBolumu?,
    val saatDilimi: ZoneId,
    val etkinlik: Etkinlik?,
    val yerTuru: YerTuru?,
    val baslik: String,
    /** İletideki zaman ifadesinin kendisi, en çok 40 karakter (§4.6, §4.8). */
    val ifade: String,
    /** Bulguyu doğuran iletinin anı. */
    val iletiAni: Instant,
    /** B/C yolunda teklifin anı. */
    val teklifAni: Instant?,
    val gerekceler: Set<Gerekce>,
) {
    /** Tek seçenek varsa onun anı. */
    val an: Instant? get() = secenekler.singleOrNull()?.atZone(saatDilimi)?.toInstant()

    /** §4.5 "aynı konuşmadan, aynı an": konuşma kimliği ve an. Tek seçenek yoksa null. */
    val tekilAnahtari: String? get() = an?.let { "${konusma.kimlik}|${it.epochSecond}" }

    /** Fişin kendiliğinden düşeceği an (§4.3): saatli öneride en geç seçenek, günlü öneride günün sonu. */
    val sonGecerlilik: Instant?
        get() = secenekler.maxOrNull()?.atZone(saatDilimi)?.toInstant()
            ?: gun?.plusDays(1)?.atStartOfDay(saatDilimi)?.toInstant()
}

/**
 * Yanıt bekleyen teklif, yalnız yapılandırılmış hâliyle (§4.3, §4.8): metin yok, gönderen adı yok.
 * Uygulama bunu `plan-adaylar` tablosunda en çok 24 saat tutar ve [PlanTakipcisi]'ne geri verebilir.
 */
data class BekleyenTeklif(
    val konusmaKimligi: String,
    val secenekler: List<LocalDateTime>,
    val etkinlik: Etkinlik?,
    val yerTuru: YerTuru?,
    val ifade: String,
    val teklifEden: GonderenTuru,
    val teklifAni: Instant,
    /** Teklif kesinlik engeli taşıyordu (koşul, belirsiz saat ya da gün, yalnız müsaitlik sorusu). */
    val kesinlesemez: Boolean,
    val engeller: Set<Gerekce>,
)
