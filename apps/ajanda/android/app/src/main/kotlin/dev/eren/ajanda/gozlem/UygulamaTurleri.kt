package dev.eren.ajanda.gozlem

/**
 * Uygulama türünün kararı (saf). Sıra:
 * 1. Yerleşik eşleme ([YERLESIK]): yaygın, herkese açık paket adları (ApplicationInfo.category çoğu uygulamada boştur
 *    ya da kabadır: mesajlaşma uygulamaları kendini "sosyal" bildirir).
 * 2. Başlatıcı (ana ekran uygulaması; Android tarafı `HOME` niyetinden bilir) -> [UygulamaTuru.ANA_EKRAN].
 * 3. `ApplicationInfo.category` ([kategoriden]).
 * 4. Başlatıcısı olmayan sistem uygulaması -> [UygulamaTuru.SISTEM]; kalan her şey [UygulamaTuru.DIGER].
 */
object UygulamaTurleri {
    /** `ApplicationInfo.CATEGORY_*` değerleri (API 26; erişilebilirlik 31). */
    const val KATEGORI_OYUN = 0
    const val KATEGORI_SES = 1
    const val KATEGORI_VIDEO = 2
    const val KATEGORI_GORSEL = 3
    const val KATEGORI_SOSYAL = 4
    const val KATEGORI_HABER = 5
    const val KATEGORI_HARITA = 6
    const val KATEGORI_URETKENLIK = 7
    const val KATEGORI_ERISILEBILIRLIK = 8

    /**
     * Adı öğrenilemeyen paketin (Android 11+ paket görünürlüğünde görünmeyen bileşen ya da sonradan kaldırılmış
     * uygulama) arayüzdeki adı. Ham paket adı gösterilmez.
     */
    const val BILINMEYEN_AD = "Bilinmeyen uygulama"

    private fun esle(tur: UygulamaTuru, vararg paketler: String) = paketler.map { it to tur }

    /** Tam paket adı -> tür. */
    val YERLESIK: Map<String, UygulamaTuru> = (
        esle(
            UygulamaTuru.MESAJ,
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.google.android.apps.messaging", "com.facebook.orca", "com.discord", "com.viber.voip",
            "jp.naver.line.android", "com.samsung.android.messaging", "com.android.mms", "com.skype.raider",
            "com.microsoft.teams", "com.slack",
        ) + esle(
            UygulamaTuru.SOSYAL,
            "com.instagram.android", "com.instagram.barcelona", "com.twitter.android", "com.facebook.katana",
            "com.snapchat.android", "com.reddit.frontpage", "com.linkedin.android", "com.pinterest",
            "org.joinmastodon.android", "xyz.blueskyweb.app", "com.tumblr",
        ) + esle(
            UygulamaTuru.VIDEO,
            "com.google.android.youtube", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
            "com.netflix.mediaclient", "tv.twitch.android.app", "com.disney.disneyplus",
            "com.amazon.avod.thirdpartyclient", "com.google.android.videos",
        ) + esle(
            UygulamaTuru.MUZIK,
            "com.spotify.music", "com.google.android.apps.youtube.music", "deezer.android.app",
            "com.apple.android.music", "com.soundcloud.android", "com.google.android.apps.podcasts",
            "com.audible.application",
        ) + esle(
            UygulamaTuru.HARITA,
            "com.google.android.apps.maps", "com.waze", "ru.yandex.yandexmaps", "ru.yandex.yandexnavi",
            "com.ubercab", "com.citymapper.app.release",
        ) + esle(
            UygulamaTuru.TARAYICI,
            "com.android.chrome", "org.mozilla.firefox", "com.brave.browser", "com.opera.browser",
            "com.sec.android.app.sbrowser", "com.microsoft.emmx", "com.duckduckgo.mobile.android",
            "com.google.android.googlequicksearchbox",
        ) + esle(
            UygulamaTuru.ARAMA,
            "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer",
            "com.android.incallui", "com.samsung.android.incallui", "com.android.server.telecom",
        ) + esle(
            UygulamaTuru.FOTOGRAF,
            "com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2",
            "com.sec.android.app.camera", "com.google.android.apps.photos", "com.sec.android.gallery3d",
            "com.miui.gallery",
        ) + esle(
            UygulamaTuru.URETKENLIK,
            "dev.eren.ajanda", "com.google.android.gm", "com.google.android.calendar",
            "com.google.android.keep", "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
            "com.google.android.apps.docs.editors.sheets", "com.microsoft.office.outlook", "com.notion.id",
            "com.todoist", "com.microsoft.todos", "com.google.android.calculator", "com.android.calendar",
            "com.samsung.android.calendar", "com.google.android.deskclock",
        ) + esle(
            UygulamaTuru.OKUMA,
            "com.google.android.apps.magazines", "com.amazon.kindle", "com.google.android.apps.books",
            "com.medium.reader", "com.ideashower.readitlater.pro", "org.wikipedia",
        ) + esle(
            UygulamaTuru.ALISVERIS,
            "com.amazon.mShop.android.shopping", "com.ebay.mobile", "com.alibaba.aliexpresshd",
        ) + esle(
            UygulamaTuru.SISTEM,
            "com.android.settings", "com.android.systemui", "com.google.android.permissioncontroller",
            "com.android.permissioncontroller", "com.android.packageinstaller", "com.google.android.packageinstaller",
            "com.android.vending", "com.android.documentsui", "com.google.android.documentsui",
        ) + esle(
            UygulamaTuru.ANA_EKRAN,
            "com.google.android.apps.nexuslauncher", "com.sec.android.app.launcher", "com.miui.home",
            "com.android.launcher3", "net.oneplus.launcher", "com.huawei.android.launcher",
        )
        ).toMap()

    /** `ApplicationInfo.category` -> tür; tanımsız (-1) ya da bilinmeyen `null`. */
    fun kategoriden(kategori: Int?): UygulamaTuru? = when (kategori) {
        KATEGORI_OYUN -> UygulamaTuru.OYUN
        KATEGORI_SES -> UygulamaTuru.MUZIK
        KATEGORI_VIDEO -> UygulamaTuru.VIDEO
        KATEGORI_GORSEL -> UygulamaTuru.FOTOGRAF
        KATEGORI_SOSYAL -> UygulamaTuru.SOSYAL
        KATEGORI_HABER -> UygulamaTuru.OKUMA
        KATEGORI_HARITA -> UygulamaTuru.HARITA
        KATEGORI_URETKENLIK -> UygulamaTuru.URETKENLIK
        KATEGORI_ERISILEBILIRLIK -> UygulamaTuru.SISTEM
        else -> null
    }

    /**
     * @param baslatici paket bir ana ekran uygulaması (Android: `CATEGORY_HOME` niyetini karşılıyor).
     * @param sistem başlatıcı simgesi olmayan sistem uygulaması.
     */
    fun tur(paket: String, kategori: Int?, baslatici: Boolean = false, sistem: Boolean = false): UygulamaTuru =
        YERLESIK[paket]
            ?: (if (baslatici) UygulamaTuru.ANA_EKRAN else null)
            ?: kategoriden(kategori)
            ?: (if (sistem) UygulamaTuru.SISTEM else UygulamaTuru.DIGER)
}
