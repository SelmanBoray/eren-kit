package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.TurkceMetin
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Kulisin kaynakları bölümünün metinleri (KULIS.md §5.11, §10.1 ses: ikinci tekil, yargısız, sebep iddiası yok).
 * Başlık, kaynak adları ve düğmeler [KulisMetin]'den (§10.9); buradakiler satırların açıklama ve durum cümleleri.
 */
object KaynakMetni {
    const val AJANDA_ACIKLAMASI = "Planlanan saat, biten an, ertelemeler."
    const val KULLANIM_ACIKLAMASI = "Hangi uygulamada ne kadar kaldığın, ekranın açılıp kapanması."
    const val ADIM_ACIKLAMASI = "Telefonun adım sayacı. Konum kullanılmaz."
    const val SARJ_ACIKLAMASI = "Telefonu ne zaman şarja taktığın; uyku tahminine yardım eder."

    /** KULIS-KAYNAKLAR.md §7.7. İznin genişliği satırın kendisinde söylenir: "Bildirimlerin okunmaz." */
    const val MEDYA_ACIKLAMASI = "Bu telefonda çalan videonun ve müziğin adı. Bildirimlerin okunmaz."

    /**
     * Bildirim erişimi verilmemiş. İzin geniştir (teknik olarak bütün bildirimlere yeter); satır onun yalnız ne için
     * kullanıldığını açıkça yazar.
     */
    const val MEDYA_IZIN_GEREKLI =
        "Ne çaldığını görmem için bildirim erişimi gerekiyor. Bu izin geniştir; Kulis onu yalnız neyin çaldığını görmek için kullanır."

    /** İzin yolunun ilk adımı (bildirim erişimi sistem ayarıdır; çalışma anı penceresi yok). */
    const val MEDYA_ADIM_1 = "1. “Ayarlardan izin ver”e dokun, açılan sayfada Ajanda'yı aç, sonra buraya dön."

    /**
     * Mağaza dışından kurulumda Android 13+ önce "kısıtlı ayar" engelini çıkarır; "Kısıtlı ayarlara izin ver" seçeneği
     * ancak engel bir kez görüldükten sonra uygulama bilgisindeki üç nokta menüsünde belirir.
     */
    const val MEDYA_ADIM_KISITLI =
        "2. Telefon “kısıtlı ayar” diyerek izin vermezse: “Uygulama bilgisini aç”a dokun, sağ üstteki üç noktadan “Kısıtlı ayarlara izin ver”i seç, sonra 1. adımı yinele."
    const val UYGULAMA_BILGISINI_AC = "Uygulama bilgisini aç"

    /** Çalan medyanın ikinci anahtarı (§7.7). */
    const val ADLARI_SAKLA = "Video ve müzik adlarını sakla"
    const val ADLAR_KAPALI = "Kapalıyken yalnız süre ve uygulama saklanır. Saklanmış adlar, sen silene dek durur."
    const val ADLAR_ACIK = "Adlar 90 gün sonra silinir; süre ve uygulama kalır."

    const val MEDYA_HENUZ_YOK = "Dinleyici bağlı; henüz bir şey çalmadı."
    const val DINLEYICI_BEKLENIYOR = "Dinleyici henüz bağlanmadı; bağlanana dek çalanlar görünmez."

    /** Adım izni reddedildi (§5.11). */
    const val REDDEDILDI = "İzin verilmedi. Ayarlardan açabilirsin."

    /**
     * Kullanım erişimi sistem ayarıdır (çalışma anı penceresi yok); bazı telefonlarda sayfa bir uygulama listesi
     * olarak açılır. Kullanıcı orada ne yapacağını ve sonra nereye döneceğini bilsin.
     */
    const val KULLANIM_YOLU = "Açılan sayfada Ajanda'ya kullanım erişimi ver, sonra buraya dön."

    /** Onay penceresindeki silinecekler dökümü: kullanıcı neyin gideceğini görsün. */
    const val SILINECEKLER =
        "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri."

    /** Çalan medya kaynağı olan kurulumda döküm onu da sayar. */
    const val SILINECEKLER_MEDYALI =
        "Silinecekler: telefon kullanımı, adım ve şarj kayıtları, çalan medya kayıtları ve adları, işlerin bitiş izi, rekor damgaları ve gizlediğin not türleri."

    /** Bildirim sayıları satırı olan kurulumda döküm onu da sayar (EZBER.md §8.7). */
    const val SILINECEKLER_BILDIRIM_PARCASI = "bildirim sayıları ve konuşma adları"

    /**
     * "Mesajlardaki planlar" açıkken bildirim kaynağıyla silinen tablolar (`MesajPlanDefteri.VERI_TABLOLARI`): fişler,
     * yanıt bekleyen teklifler, kararlar, işlenmiş iletilerin parmak izleri ve onların tuzu; Z7'den beri otomatik kipin
     * hâli (kendini durdurma) ve kendiliğinden eklenenlerin defteri ("Son eklenenler"; ajandadaki
     * kayıtların kendisi kalır); eski kurulumda kalmışsa kalkan ölçüm kapısının sayacı. Ayar (anahtar, otomatik ekleme
     * seçimi, dışlanan uygulamalar) kalır. Görünen cümle eklenenlerin listesini adıyla sayar (kullanıcı kararı
     * 2026-12-04'ten beri otomatik ekleme baştan açık: liste her kurulumda dolabilir); kipin hâli kararların içinde kalır.
     */
    const val SILINECEKLER_PLAN_PARCASI =
        "mesajlardan çıkan öneriler, yanıt bekleyen planlar, Ekle ve Değil kararların, kendiliğinden eklenen planların listesi ve okunan iletilerin parmak izleri"

    fun silinecekler(medya: Boolean, pc: Boolean = false, bildirim: Boolean = false, plan: Boolean = false): String {
        val s = if (medya) SILINECEKLER_MEDYALI else SILINECEKLER
        // Cihaz kayıtları bir arada, "işlerin bitiş izi"nden önce: önce telefonun bildirim sayıları, sonra bilgisayardan gelenler.
        val ekler = listOfNotNull(
            SILINECEKLER_BILDIRIM_PARCASI.takeIf { bildirim },
            SILINECEKLER_PLAN_PARCASI.takeIf { plan },
            PcMetni.SILINECEKLER_PARCASI.takeIf { pc },
        )
        return if (ekler.isEmpty()) s else s.replace(", işlerin bitiş izi", ", ${ekler.joinToString(", ")}, işlerin bitiş izi")
    }

    // ---- bildirim sayıları (EZBER.md §3.2, §8.7) ---------------------------------------------------------------------

    const val BILDIRIMLER = "Bildirimler"

    /** Satırın sözü kodun yaptığıyla birebir: konuşmanın adı saklanır, bildirimin metni hiç okunmaz. */
    const val BILDIRIM_ACIKLAMASI = "Hangi uygulamadan ve hangi konuşmadan kaç bildirim geldiği; konuşmanın adı da saklanır. Bildirim metni okunmaz."

    const val BILDIRIM_IZIN_GEREKLI =
        "Hangi uygulamadan kaç bildirim geldiğini görmem için bildirim erişimi gerekiyor. Bu izin geniştir; bu satır onu yalnız saymak için kullanır."

    /** Bildirim erişimi listesinde bu dinleyicinin adı (manifestteki `android:label`). */
    const val BILDIRIM_ADIM_1 = "1. “Ayarlardan izin ver”e dokun, açılan sayfada “Ajanda: bildirim sayıları”nı aç, sonra buraya dön."

    /** Varsayılan kapalı: izin verilmiş, sayım kullanıcı açana dek başlamaz. */
    const val BILDIRIM_ILK_KAPALI = "İzin verildi. Anahtarı açınca bundan sonra gelen bildirimler sayılır."
    const val BILDIRIM_HENUZ_YOK = "Dinleyici bağlı; henüz bildirim sayılmadı."
    const val BILDIRIM_DINLEYICI_BEKLENIYOR = "Dinleyici henüz bağlanmadı; bağlanana dek gelen bildirimler sayılmaz."
    const val BILDIRIM_ADLAR = "Konuşma adları son görülmelerinden 90 gün sonra silinir; sayılar kalır."

    /** EZBER.md §3.2 "Dinleyici bağlı değil". */
    fun bildirimDinleyicisiKopuk(sonGorulmeMs: Long, bugun: LocalDate, dilim: java.time.ZoneId): String =
        "Bildirim dinleyicisi ${andanBeri(sonGorulmeMs, bugun, dilim)} beri bağlı değil; o aradan sonrası bilinmiyor."

    /** EZBER.md §3.2 "İzin geri alındı". */
    fun bildirimSayimiKapandi(sonGorulmeMs: Long?, bugun: LocalDate, dilim: java.time.ZoneId): String =
        if (sonGorulmeMs == null) "Bildirim erişimi kapandı; bildirimler sayılmıyor. Toplanmış olan, sen silene dek durur."
        else "Bildirim erişimi kapandı; ${andanBeri(sonGorulmeMs, bugun, dilim)} beri sayılmıyor. Toplanmış olan, sen silene dek durur."

    /** Son bir günün sayımı (cihazda konuşmaların gelip gelmediğini görmek için); hiç yoksa `null`. */
    fun bildirimTeshisi(sayi: Int, konusma: Int): String? = when {
        sayi <= 0 -> null
        konusma > 0 -> "Son bir günde $sayi bildirim sayıldı, $konusma ayrı konuşmadan."
        else -> "Son bir günde $sayi bildirim sayıldı; hiçbiri bir konuşmaya bağlanmadı."
    }

    /**
     * Verisi olan kaynağın izni sistemden geri alınmış: Kulis izinsiz hâliyle açılır; kullanıcı toplanmış olanın
     * durduğunu ve silebileceğini (bölümün altındaki "Kulis geçmişini sil") ya da izni yeniden verebileceğini bilsin.
     */
    const val IZIN_KAPATILDI = "İzin kapatılmış; yeni bir şey toplanmıyor. Toplanmış olan, sen silene dek durur."

    const val KAPALI = "Kapalı; yeni bir şey toplanmıyor. Toplanmış olan, sen silene dek durur."
    const val HENUZ_YOK = "Henüz bir şey toplanmadı."

    const val GERI_AL = "İzni Ayarlar'dan geri al"
    const val ACILDI = "açıldı"
    const val ACIK = "açık"
    const val KAPALI_DURUM = "kapalı"

    const val SIL_ONAYI_BASLIK = "Kulisin topladığı geçmiş silinsin mi?"
    const val GERI_ALINMAZ = "Silinen geçmiş geri gelmez."
    const val SILINDI = "Kulis geçmişi silindi. Açık kaynaklar bundan sonrasını yeniden toplar."
    const val SILINEMEDI = "Geçmiş silinemedi. Yeniden deneyebilirsin."
    const val AYAR_ACILAMADI = "Ayar ekranı açılamadı."

    fun ad(k: Kaynak): String = when (k) {
        Kaynak.AJANDA -> KulisMetin.AJANDA_KAYITLARI
        Kaynak.EKRAN -> KulisMetin.TELEFON_KULLANIMI
        Kaynak.ADIM -> KulisMetin.ADIMLAR
        Kaynak.SARJ -> KulisMetin.SARJ
        Kaynak.MEDYA -> KulisMetin.CALAN_MEDYA
        Kaynak.BILDIRIM -> BILDIRIMLER
        Kaynak.PC -> PcMetni.AD
    }

    fun aciklama(k: Kaynak): String = when (k) {
        Kaynak.AJANDA -> AJANDA_ACIKLAMASI
        Kaynak.EKRAN -> KULLANIM_ACIKLAMASI
        Kaynak.ADIM -> ADIM_ACIKLAMASI
        Kaynak.SARJ -> SARJ_ACIKLAMASI
        Kaynak.MEDYA -> MEDYA_ACIKLAMASI
        Kaynak.BILDIRIM -> BILDIRIM_ACIKLAMASI
        Kaynak.PC -> PcMetni.ACIKLAMA
    }

    fun cihazdaYok(k: Kaynak): String = when (k) {
        Kaynak.ADIM -> "Bu telefonda adım sayacı yok."
        Kaynak.EKRAN -> "Bu telefon kullanım verisini vermiyor."
        Kaynak.SARJ -> "Bu telefon şarj bilgisini vermiyor."
        Kaynak.AJANDA -> "Ajanda kayıtları şu an okunamıyor."
        Kaynak.MEDYA -> "Bu telefon çalan medyayı vermiyor."
        Kaynak.BILDIRIM -> "Bu telefon bildirim sayılarını vermiyor."
        Kaynak.PC -> PcMetni.ESLESMEDI
    }

    /** "bugün 18:40'tan", "dün 18:40'tan", "9 Mart 18:40'tan" (o günün saatiyle). */
    private fun andanBeri(ms: Long, bugun: LocalDate, dilim: java.time.ZoneId): String {
        val z = java.time.Instant.ofEpochMilli(ms).atZone(dilim)
        val saat = TurkceMetin.saatten(z.toLocalTime())
        return when (ChronoUnit.DAYS.between(z.toLocalDate(), bugun)) {
            0L -> saat
            1L -> "dün $saat"
            else -> "${TurkceMetin.tarih(z.toLocalDate())} $saat"
        }
    }

    /** Dinleyici bağlı değil (sistem ya da pil kısıtı durdurmuş): kapsam boşluğu dürüstçe söylenir (§4.1). */
    fun dinleyiciKopuk(sonGorulmeMs: Long, bugun: LocalDate, dilim: java.time.ZoneId): String =
        "Dinleyici ${andanBeri(sonGorulmeMs, bugun, dilim)} beri bağlı değil; o aradan sonrası bilinmiyor."

    /** Verisi varken bildirim erişimi sistemden kapatılmış (§4.1). */
    fun bildirimErisimiKapandi(sonGorulmeMs: Long?, bugun: LocalDate, dilim: java.time.ZoneId): String =
        if (sonGorulmeMs == null) "Bildirim erişimi kapandı; çalanlar görünmüyor. Toplanmış olan, sen silene dek durur."
        else "Bildirim erişimi kapandı; ${andanBeri(sonGorulmeMs, bugun, dilim)} beri çalanlar görünmüyor. Toplanmış olan, sen silene dek durur."

    /**
     * Son bir günde hangi uygulamadan ne geldiği, tek satır: "Son bir günde: Kısa Video 2 oturum, Müzik 5 oturum,
     * Tarayıcı 1 oturum (adı gelmiyor)". Uygulama başlık vermiyorsa "(adı gelmiyor)", başlık verip sanatçı ya da kanal
     * vermiyorsa "(kanalı gelmiyor)". Ad saklama kapalıyken bu ayrım bilinmez, yazılmaz. Oturum yoksa `null`.
     */
    fun medyaTeshisi(uygulamalar: List<dev.eren.ajanda.gozlem.MedyaUygulamaTeshisi>, adlarSaklaniyor: Boolean): String? {
        if (uygulamalar.isEmpty()) return null
        val parcalar = uygulamalar.take(TESHIS_EN_COK).map { u ->
            val ek = when {
                !adlarSaklaniyor -> ""
                u.baslikli == 0 -> " (adı gelmiyor)"
                u.baslikli < u.oturum -> " (${u.baslikli} tanesinin adı geldi)"
                u.sanatcili == 0 -> " (kanalı gelmiyor)"
                else -> ""
            }
            "${u.ad} ${u.oturum} oturum$ek"
        }
        val kalan = uygulamalar.size - parcalar.size
        return "Son bir günde: " + parcalar.joinToString(", ") + (if (kalan > 0) " ve $kalan uygulama daha" else "") + "."
    }

    /** Dökümde adıyla sayılan en çok uygulama. */
    const val TESHIS_EN_COK = 4


    /**
     * Kaynağın kayıtlarının nereden başladığı: "Kayıtlar bugünden başlıyor.", "Kayıtlar dünden başlıyor.", "Kayıtlar üç
     * gün öncesinden başlıyor." (2–13 gün; 1–9 yazıyla, §10.1), "Kayıtlar 12 Kasım'dan başlıyor." (14 gün ve üstü;
     * başka yıldaysa "3 Aralık 2025'ten"). Saat geri gittiyse (ilk veri gelecekte) bugün sayılır.
     *
     * "Şu kadar gündür toplanıyor" denmez: ilk veri anı toplamanın başladığı an değildir. Telefon kullanımına izin
     * verildiği gün sistem geçmiş günlerin olaylarını da verir (motor geri doldurur); o gün "On gündür toplanıyor."
     * yanlış olurdu. Kayıtların nereye uzandığı ise her durumda doğrudur.
     */
    fun nedenBeri(ilk: LocalDate, bugun: LocalDate): String {
        val gun = ChronoUnit.DAYS.between(ilk, bugun).coerceAtLeast(0)
        val nereden = when {
            gun == 0L -> "bugünden"
            gun == 1L -> "dünden"
            gun < 14 -> "${KulisMetin.sayiYaziyla(gun.toInt())} gün öncesinden"
            ilk.year == bugun.year -> "${TurkceMetin.tarih(ilk)}'${ayrilma(AYLAR[ilk.monthValue - 1])}"
            else -> "${TurkceMetin.tarih(ilk)} ${ilk.year}'${ayrilma(TurkceMetin.sonSozcuk(ilk.year.toLong()))}"
        }
        return "Kayıtlar $nereden başlıyor."
    }

    private val AYLAR = arrayOf("Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık")

    /**
     * Ayrılma eki, sözcüğün okunuşuna göre: son ünlü kalınsa "-dan", inceyse "-den"; sert ünsüzle bitiyorsa d → t
     * ("Mart'tan", "Eylül'den", "Kasım'dan", "beş" → "'ten").
     */
    internal fun ayrilma(sozcuk: String): String {
        val s = sozcuk.lowercase(java.util.Locale.forLanguageTag("tr"))
        val unlu = s.lastOrNull { it in "aıoueiöü" } ?: 'e'
        val kalin = unlu in "aıou"
        val sert = s.lastOrNull()?.let { it in "fstkçşhp" } ?: false
        return (if (sert) "t" else "d") + (if (kalin) "an" else "en")
    }
}
