package dev.eren.ajanda.gozlem

import java.time.LocalDate
import java.time.LocalTime

/**
 * Gözlem motorunun ham işaret tipleri ve kaynakları (saf; Android'e bağlı değil).
 *
 * Motorun beş kaynağı vardır ([Kaynak]); her biri ayrı açılır, kapanır ve verisi ayrı silinir. Ham işaretler yalnız
 * cihazda, uygulamanın yedeğe girmeyen dizininde durur (`noBackupFilesDir/gozlem`); çekirdeğe, eşitlemeye, dışa
 * aktarmaya ve yedeğe girmez.
 */
enum class Kaynak(
    /** Depodaki dizin ve ayar adı (değişmez). */
    val anahtar: String,
    /** Arayüzde kaynağın adı. */
    val ad: String,
    /** İzin kartının açıklaması: kaynak ne toplar. */
    val aciklama: String,
    /**
     * Ayarda hiç kayıt yokken açık mı. Kulis'in ilk kaynakları açık başlar (izin yoksa zaten toplanmaz); bildirim
     * sayıları kullanıcı açıkça açana dek kapalıdır (EZBER.md §3.2).
     */
    val varsayilanAcik: Boolean = true,
) {
    EKRAN("ekran", "Telefon kullanımı", "Ekranın ne zaman açık olduğu, kilit açmalar ve öndeki uygulama."),
    ADIM("adim", "Adım", "Telefonun adım sayacı; saat saat kaç adım attığın."),
    SARJ("sarj", "Şarj", "Telefonun şarja takıldığı aralıklar; uyku tahminine yardım eder."),
    AJANDA("ajanda", "Ajanda işleri", "Ajandadaki işlerin ne zaman bittiği ve ertelendiği."),

    /** Telefonda çalan medya (bildirim dinleyicisi üstünden medya oturumları; `Medya.kt`). */
    MEDYA("medya", "Çalan medya", "Bu telefonda çalan videonun ve müziğin adı. Bildirimlerin okunmaz."),

    /**
     * PC kullanımı (`/gozlem`'den gelen `PC` defteri; `PcHesabi.kt`). Telefonda toplanmaz: anahtarı kanalındır
     * (`PcKanali.ayarIste`), verisi `PcKanali.sil` ile gider; motorun kaynak listesinde ([GozlemMotoru.kaynaklar])
     * yer almaz. Hesaba girmesi için anahtar açık ve defterde en az bir kayıt olmalı.
     */
    /**
     * Bildirim sayıları (`Bildirim.kt`, `AndroidBildirim.kt`; EZBER.md §3.2): hangi uygulamadan ve hangi konuşmadan kaç
     * bildirim geldiği. Ayrı bir dinleyici ([BildirimDinleyici]) sayar; bildirim metni okunmaz. Varsayılan kapalı.
     */
    BILDIRIM(
        "bildirim",
        "Bildirimler",
        "Hangi uygulamadan ve hangi konuşmadan kaç bildirim geldiği; konuşmanın adı da saklanır. Bildirim metni okunmaz.",
        varsayilanAcik = false,
    ),

    PC("pc", "PC kullanımı", "PC'de öndeki uygulama, projelerin ve commit'lerin. Medya sitelerinin ve oynatıcıların pencere başlığı dışında başlık saklanmaz."),
    ;

    companion object {
        fun anahtardan(a: String): Kaynak? = entries.firstOrNull { it.anahtar == a }
    }
}

/** Kaynağın izin durumu (arayüzün izin kartı). */
enum class IzinDurumu {
    /** İzin verildi ya da gerekmiyor. */
    VAR,

    /** Kullanıcının izin vermesi gerekiyor ([Gozlem.izinNiyeti] ayarlar sayfasını ya da istek akışını söyler). */
    YOK,

    /** Cihazda bu kaynak yok (ör. adım sayacı sensörü). */
    CIHAZDA_YOK,
}

/**
 * Bir kaynağın arayüze görünen durumu.
 * @property acik kullanıcı açık bıraktı mı (varsayılan açık; izin yoksa yine toplanmaz).
 * @property ilkVeriMs depodaki en eski işaretin anı; veri yoksa `null`.
 * @property sonToplamaMs son başarılı toplamanın anı; hiç toplanmadıysa `null`.
 */
data class KaynakDurumu(
    val kaynak: Kaynak,
    val acik: Boolean,
    val izin: IzinDurumu,
    val ilkVeriMs: Long?,
    val sonToplamaMs: Long?,
    /** Yalnız [Kaynak.MEDYA]'da ve kaynak çalışıyorken: dinleyicinin bağlantısı ve son günün dökümü. */
    val medya: MedyaDurumu? = null,
    /** Yalnız [Kaynak.BILDIRIM]'de ve kaynak çalışıyorken: dinleyicinin bağlantısı ve son günün sayısı. */
    val bildirim: BildirimDurumu? = null,
) {
    /** Bu kaynak şimdi toplanıyor ve hesaplara giriyor. */
    val calisiyor: Boolean get() = acik && izin == IzinDurumu.VAR
}

// ---------------------------------------------------------------------------------------------------------------
// Ham işaretler (depoda satır satır durur)
// ---------------------------------------------------------------------------------------------------------------

/** Ekran ve uygulama olayının türü. [kod] depodaki kısaltmadır (değişmez). */
enum class EkranOlayTuru(val kod: String) {
    /** Ekran açıldı (etkileşimli). */
    EKRAN_ACILDI("ea"),
    EKRAN_KAPANDI("ek"),

    /** Kilit ekranı kalktı (kullanıcı kilidi açtı). */
    KILIT_ACILDI("ka"),
    KILITLENDI("kl"),

    /** [EkranOlayi.paket] öne geldi. */
    UYGULAMA("u"),

    /** [EkranOlayi.paket] arkaya gitti (yalnız ekran olayı bilinmeyen eski Android'de gerekli). */
    UYGULAMA_ARKADA("ua"),

    /** Telefon kapanıyor. */
    KAPANIS("kp"),

    /** Telefon açıldı. */
    ACILIS("ac"),
    ;

    companion object {
        fun koddan(k: String): EkranOlayTuru? = entries.firstOrNull { it.kod == k }
    }
}

/** Kullanım olayı (`UsageStatsManager` olay akışından süzülmüş). */
data class EkranOlayi(val anMs: Long, val tur: EkranOlayTuru, val paket: String? = null)

/**
 * Adım sayacının bir okuması. Sayaç telefon açıldığından beri kümülatiftir; yeniden başlatmada sıfırlanır.
 * @property acilistanBeriMs okuma anında `SystemClock.elapsedRealtime()`; duvar saati değişse de aralığı doğru verir.
 * @property acilisNo cihazın açılış sayısı (`Settings.Global.BOOT_COUNT`); bilinmiyorsa `null`.
 */
data class AdimOrnegi(val anMs: Long, val sayac: Long, val acilistanBeriMs: Long, val acilisNo: Int? = null)

/**
 * Şarj durumu değişimi. [kesin] yanlışsa an periyodik örnekten gelir (değişim o andan önce bir yerde oldu).
 */
data class SarjOlayi(val anMs: Long, val takili: Boolean, val yuzde: Int? = null, val kesin: Boolean = true)

/** Ajanda işinin motorun kendi günlüğündeki olayı. */
enum class IsOlayTuru(val kod: String) {
    BITTI("b"),
    ERTELENDI("e"),
    IPTAL("i"),

    /** Bitmiş iş yeniden açıldı: önceki [BITTI] geçersizdir. */
    YENIDEN_ACILDI("y"),

    /**
     * İş bitti ama ne zaman bittiği bilinmiyor; [IsOlayi.anMs] yalnız fark edildiği andır, bitiş anı diye
     * gösterilmez. Tekrar örneğinin geç fark edilen (başka cihazda yapılıp eşitlemeyle gelen) bitişi: örnek serinin
     * güncelleme anını taşıdığından kendi bitiş anı çıkarılamaz. İş kendi gününde, ansız sayılır.
     */
    BITTI_ANSIZ("ba"),
    ;

    companion object {
        fun koddan(k: String): IsOlayTuru? = entries.firstOrNull { it.kod == k }
    }
}

/**
 * Ajanda işinin olayı. Motor bunu çekirdekteki kayıtların iki halini karşılaştırarak çıkarır (çekirdek tamamlanma
 * anını ayrıca tutmaz).
 * @property kimlik `kayitId` ya da tekrarın örneğinde `kayitId@ornekTarihi` ([AjandaIsi.kimlik]).
 * @property kesin an kaydın kendi güncelleme anıdır ve değişim son toplamadan bu yana olmuştur. Yanlışsa an
 *   tahminidir: değişim başka cihazda yapılıp geç geldiyse kaydın (daha eski) güncelleme anı, o da bilinmiyorsa
 *   fark edildiği an.
 * @property planMs ertelemede eski, öteki olaylarda işin planlanan anı (saatsiz işte günün başı); yoksa `null`.
 * @property yeniPlanMs yalnız ertelemede: yeni planlanan an.
 */
data class IsOlayi(
    val anMs: Long,
    val tur: IsOlayTuru,
    val kimlik: String,
    val planMs: Long? = null,
    val yeniPlanMs: Long? = null,
    val kesin: Boolean = false,
)

// ---------------------------------------------------------------------------------------------------------------
// Uygulamalar
// ---------------------------------------------------------------------------------------------------------------

/** Uygulama türü (halkadaki renk ve özetlerdeki grup). */
enum class UygulamaTuru(val kod: String, val ad: String) {
    SOSYAL("sosyal", "Sosyal medya"),
    VIDEO("video", "Video"),
    MESAJ("mesaj", "Mesajlaşma"),
    OKUMA("okuma", "Okuma ve haber"),
    OYUN("oyun", "Oyun"),
    MUZIK("muzik", "Müzik ve ses"),
    HARITA("harita", "Harita ve ulaşım"),
    URETKENLIK("uretkenlik", "Üretkenlik"),
    FOTOGRAF("fotograf", "Fotoğraf"),
    ALISVERIS("alisveris", "Alışveriş"),
    TARAYICI("tarayici", "Tarayıcı"),
    ARAMA("arama", "Telefon görüşmesi"),
    ANA_EKRAN("ana_ekran", "Ana ekran"),
    SISTEM("sistem", "Sistem"),
    DIGER("diger", "Diğer"),
    ;

    /** Süre sıralamalarına girer mi (ana ekran ve sistem ekranları "en çok kullanılan" sayılmaz). */
    val sayilir: Boolean get() = this != ANA_EKRAN && this != SISTEM

    companion object {
        fun koddan(k: String): UygulamaTuru = entries.firstOrNull { it.kod == k } ?: DIGER
    }
}

/** Paketin görünen adı ve türü. */
data class UygulamaBilgisi(val paket: String, val ad: String, val tur: UygulamaTuru)

// ---------------------------------------------------------------------------------------------------------------
// Ajanda
// ---------------------------------------------------------------------------------------------------------------

enum class IsTuru { GOREV, RANDEVU, NOT }

enum class IsDurumu { ACIK, TAMAM, IPTAL }

/**
 * Ajandadaki bir iş, gözlemin gördüğü haliyle (çekirdek kaydından ya da takvim öğesinden çevrilir).
 * @property gun planlandığı gün (cihaz diliminde); tarihsiz işte `null`.
 * @property saat saatli işin başlangıcı (cihaz diliminde); saatsizde `null`.
 * @property guncellemeMs kaydın son değişiminin anı (çekirdeğin `guncelleme_ms`'i).
 */
data class AjandaIsi(
    val kayitId: String,
    val ornekTarihi: String?,
    val baslik: String,
    val tur: IsTuru,
    val durum: IsDurumu,
    val gun: LocalDate?,
    val saat: LocalTime?,
    val taslak: Boolean = false,
    val guncellemeMs: Long = 0,
    /** Tekrar eden serinin kendisi ([AjandaOkuyucu.tumu]'de; örnekleri [AjandaOkuyucu.gun]'den gelir). */
    val tekrarli: Boolean = false,
) {
    /** Bugün ekranının paylaşım kimliğiyle aynı: `kayitId` ya da `kayitId@ornekTarihi`. */
    val kimlik: String get() = kimlikOf(kayitId, ornekTarihi)

    /** Plan ile gerçeğe girer mi: görev ya da randevu, taslak değil. */
    val planlanabilir: Boolean get() = !taslak && tur != IsTuru.NOT

    companion object {
        fun kimlikOf(kayitId: String, ornekTarihi: String?): String =
            if (ornekTarihi == null) kayitId else "$kayitId@$ornekTarihi"
    }
}
