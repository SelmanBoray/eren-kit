package dev.eren.ajanda.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.eren.ajanda.R
import dev.eren.ajanda.cekirdek.HatirlatmaBildirimi
import dev.eren.ajanda.cekirdek.KayitTuru
import java.time.LocalDate
import java.time.ZoneId

/** Bildirim gösterme yüzü (testte sahtesi). `false`: gösterilemedi (izin, uygulama ya da kanal kapalı). */
interface Bildirici {
    fun hatirlatmaGoster(b: HatirlatmaBildirimi): Boolean

    /** Bir ya da daha çok satır: tek özet bildirim (ekranda duran özetle birleşir). */
    fun kacirilanGoster(satirlar: List<HatirlatmaBildirimi>): Boolean

    /** Alarm çaldı ama çekirdek içeriği veremedi: kaçırmaktansa ayrıntısız hatırlatma. */
    fun ayrintisizGoster(alarmNo: Long): Boolean
}

/**
 * Üretim bildirimleri (platform API'si; AndroidX yok). İki kanal: hatırlatmalar (yüksek önem, sesli) ve
 * kaçırılanlar (varsayılan önem). Kilit ekranı: kanal ve bildirim `VISIBILITY_PRIVATE`, açık yüzde
 * başlık yok (`Icerik.gizli*`). Dokununca uygulamanın başlatıcı etkinliği açılır (`KAYIT_ID` ekstrasıyla).
 * Ayrıca üçüncü, düşük önemli durum kanalı ([KANAL_DURUM]: duran eşitleme, alınamayan otomatik yedek;
 * [durumGoster]); hatırlatma kanallarından bağımsızdır.
 */
class Bildirimler(private val context: Context) : Bildirici, PlanBildiricisi {
    private val nm: NotificationManager by lazy { context.getSystemService(NotificationManager::class.java) }

    // --- Eklenen planlar (EZBER.md §4.6): kendi kanalı, tek toplu bildirim, "Geri al" ve "Aç" ----------------------
    // Bu yöntemler sınıfın kendisinde durur (yardımcı sınıfta değil): uygulamanın kendi etkin bildirimlerini okuyan tek
    // sınıf budur (MesajOkuyucuTest, BildirimDinleyiciTest). Eylem `Notification.Action` tipi kullanılmadan eklenir.

    override fun planEklendi(kayitId: String, satir: String): Boolean {
        if (!eklenenGosterilebilir()) return false
        return eklenenGoster(EklemeIcerigi.birlestir(ekrandakiEklenenler(), EklemeIcerigi.Satir(kayitId, satir)), sessiz = false)
    }

    override fun planSatirlariniKaldir(kayitIdler: List<String>, bilgi: EklemeIcerigi.Bilgi?) {
        val ekranda = ekrandakiEklenenler()
        val kalan = ekranda.filter { it.kayitId !in kayitIdler }
        if (kalan.size != ekranda.size) {
            if (kalan.isEmpty()) nm.cancel(ETIKET_EKLENEN, EKLENEN_ID) else if (eklenenGosterilebilir()) eklenenGoster(kalan, sessiz = true)
        }
        if (bilgi != null && eklenenGosterilebilir()) {
            val b = Notification.Builder(context, KANAL_EKLENEN)
                .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
                .setContentTitle(bilgi.baslik)
                .setContentText(bilgi.metin)
                .setStyle(Notification.BigTextStyle().bigText(bilgi.metin))
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(eklenenAcik(bilgi.baslik, null))
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(uygulamayiAcNiyeti(context, null, istekKodu = EKLENEN_ISTEK_TABANI - 5))
            if (bilgi.sureli) b.setTimeoutAfter(BILGI_SURESI_MS)
            guvenleGoster(ETIKET_EKLENEN, BILGI_ID, b.build())
        }
    }

    @Suppress("DEPRECATION") // Notification.Action tipi kullanılmasın diye eski addAction(int, CharSequence, PendingIntent).
    override fun degistirilmisSor(kayitIdler: List<String>, basliklar: List<String>) {
        if (kayitIdler.isEmpty() || !eklenenGosterilebilir()) return
        val s = EklemeIcerigi.soru(basliklar)
        val n = Notification.Builder(context, KANAL_EKLENEN)
            .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
            .setContentTitle(s.baslik)
            .setContentText(s.metin)
            .setStyle(Notification.BigTextStyle().bigText(s.metin))
            .setCategory(Notification.CATEGORY_EVENT)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(eklenenAcik(s.baslik, null))
            .setAutoCancel(true)
            .setContentIntent(uygulamayiAcNiyeti(context, kayitIdler.singleOrNull(), istekKodu = EKLENEN_ISTEK_TABANI - 6))
            .addAction(R.drawable.alarm_bildirim_simgesi, EklemeIcerigi.KALDIR, planEylemi(PlanEylemAlici.KALDIR, kayitIdler, EKLENEN_ISTEK_TABANI - 3))
            .addAction(R.drawable.alarm_bildirim_simgesi, EklemeIcerigi.VAZGEC, planEylemi(PlanEylemAlici.VAZGEC, kayitIdler, EKLENEN_ISTEK_TABANI - 4))
            .build()
        guvenleGoster(ETIKET_EKLENEN, SORU_ID, n)
    }

    override fun soruyuKapat() {
        nm.cancel(ETIKET_EKLENEN, SORU_ID)
    }

    private fun eklenenGosterilebilir(): Boolean {
        if (!nm.areNotificationsEnabled()) return false
        eklenenKanaliniKur(context)
        return nm.getNotificationChannel(KANAL_EKLENEN)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Kilit ekranındaki yüz: ad ve başlık yok. */
    private fun eklenenAcik(baslik: String, metin: String?): Notification = Notification.Builder(context, KANAL_EKLENEN)
        .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
        .setContentTitle(baslik)
        .apply { if (metin != null) setContentText(metin) }
        .build()

    @Suppress("DEPRECATION") // Notification.Action tipi kullanılmasın diye eski addAction(int, CharSequence, PendingIntent).
    private fun eklenenGoster(satirlar: List<EklemeIcerigi.Satir>, sessiz: Boolean): Boolean {
        val g = EklemeIcerigi.gorunum(satirlar)
        val stil = if (satirlar.size > 1) {
            Notification.InboxStyle().also { s ->
                g.satirlar.forEach { s.addLine(it) }
                if (g.tasan > 0) s.setSummaryText(EklemeIcerigi.tasan(g.tasan))
            }
        } else {
            Notification.BigTextStyle().bigText(g.metin)
        }
        val idler = satirlar.map { it.kayitId }
        val n = Notification.Builder(context, KANAL_EKLENEN)
            .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
            .setContentTitle(g.baslik)
            .setContentText(g.metin)
            .setStyle(stil)
            .setNumber(satirlar.size)
            .setCategory(Notification.CATEGORY_EVENT)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(eklenenAcik(g.baslik, g.gizliMetin))
            .setOnlyAlertOnce(sessiz)
            .setAutoCancel(true)
            .setContentIntent(uygulamayiAcNiyeti(context, g.acilacakKayit, istekKodu = EKLENEN_ISTEK_TABANI))
            .addAction(R.drawable.alarm_bildirim_simgesi, g.geriAlEtiketi, planEylemi(PlanEylemAlici.GERI_AL, idler, EKLENEN_ISTEK_TABANI - 1))
            .addAction(R.drawable.alarm_bildirim_simgesi, EklemeIcerigi.AC, uygulamayiAcNiyeti(context, g.acilacakKayit, istekKodu = EKLENEN_ISTEK_TABANI - 2))
            .addExtras(android.os.Bundle().apply {
                putStringArray(EK_EKLENEN_KAYITLAR, idler.toTypedArray())
                putStringArray(EK_EKLENEN_SATIRLAR, satirlar.map { it.metin }.toTypedArray())
            })
            .build()
        return guvenleGoster(ETIKET_EKLENEN, EKLENEN_ID, n)
    }

    private fun guvenleGoster(etiket: String, no: Int, n: Notification): Boolean = try {
        nm.notify(etiket, no, n)
        true
    } catch (e: SecurityException) {
        false
    }

    private fun planEylemi(eylem: String, kayitIdler: List<String>, istekKodu: Int): PendingIntent {
        val i = Intent(context, PlanEylemAlici::class.java).setAction(eylem)
            .putExtra(PlanEylemAlici.KAYITLAR, kayitIdler.toTypedArray())
        return PendingIntent.getBroadcast(context, istekKodu, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Ekranda duran "Plana ekledim" bildiriminin satırları (kullanıcı kapattıysa boş). */
    private fun ekrandakiEklenenler(): List<EklemeIcerigi.Satir> = try {
        val ek = nm.activeNotifications
            .firstOrNull { it.tag == ETIKET_EKLENEN && it.id == EKLENEN_ID }
            ?.notification?.extras
        val idler = ek?.getStringArray(EK_EKLENEN_KAYITLAR)
        val metinler = ek?.getStringArray(EK_EKLENEN_SATIRLAR)
        if (idler == null || metinler == null || idler.size != metinler.size) emptyList()
        else idler.indices.map { EklemeIcerigi.Satir(idler[it], metinler[it]) }
    } catch (e: Exception) {
        emptyList()
    }

    override fun hatirlatmaGoster(b: HatirlatmaBildirimi): Boolean {
        if (!gosterilebilir(KANAL_HATIRLATMA)) return false
        val i = BildirimIcerigi.hatirlatma(b, LocalDate.now(), ZoneId.systemDefault().id)
        val n = taslak(KANAL_HATIRLATMA, i)
            .setCategory(if (b.tur == KayitTuru.RANDEVU) Notification.CATEGORY_EVENT else Notification.CATEGORY_REMINDER)
            .setWhen(b.tetikMs)
            .setShowWhen(true)
            .setContentIntent(uygulamayiAcNiyeti(context, b.kayitId, istekKodu = b.alarmNo.toInt()))
            .build()
        nm.notify(ETIKET_HATIRLATMA, b.alarmNo.toInt(), n)
        return true
    }

    override fun kacirilanGoster(satirlar: List<HatirlatmaBildirimi>): Boolean {
        if (satirlar.isEmpty()) return true
        if (!gosterilebilir(KANAL_KACIRILAN)) return false
        val bugun = LocalDate.now()
        val dilim = ZoneId.systemDefault().id
        val yeni = satirlar.map { BildirimIcerigi.ozetSatiri(it, bugun, dilim) }
        val ozet = BildirimIcerigi.kacirilan(BildirimIcerigi.birlestir(ekrandakiOzet(), yeni))
        val stil = Notification.InboxStyle()
        ozet.gorunenSatirlar.forEach { stil.addLine(it) }
        if (ozet.tasan > 0) stil.setSummaryText(AlarmMetinleri.tasan(ozet.tasan))
        val n = taslak(KANAL_KACIRILAN, ozet.icerik)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setStyle(stil)
            .setNumber(ozet.satirlar.size)
            .setContentIntent(uygulamayiAcNiyeti(context, null, istekKodu = -1))
            .addExtras(android.os.Bundle().apply {
                putLongArray(EK_ALARMLAR, ozet.satirlar.map { it.alarmNo }.toLongArray())
                putLongArray(EK_TETIKLER, ozet.satirlar.map { it.tetikMs }.toLongArray())
                putStringArray(EK_KAYITLAR, ozet.satirlar.map { it.kayitId }.toTypedArray())
                putStringArray(EK_SATIRLAR, ozet.satirlar.map { it.metin }.toTypedArray())
            })
            .build()
        nm.notify(ETIKET_KACIRILAN, KACIRILAN_ID, n)
        return true
    }

    override fun ayrintisizGoster(alarmNo: Long): Boolean {
        if (!gosterilebilir(KANAL_HATIRLATMA)) return false
        val n = taslak(KANAL_HATIRLATMA, BildirimIcerigi.ayrintisiz())
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(uygulamayiAcNiyeti(context, null, istekKodu = alarmNo.toInt()))
            .build()
        nm.notify(ETIKET_HATIRLATMA, alarmNo.toInt(), n)
        return true
    }

    /** Uygulama bildirimleri (Android 13+: izin) ve kanal açık mı; kapalıyken `notify` sessizce düşer. */
    private fun gosterilebilir(kanal: String): Boolean {
        if (!nm.areNotificationsEnabled()) return false
        kanallariKur(context)
        return nm.getNotificationChannel(kanal)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun taslak(kanal: String, i: Icerik): Notification.Builder {
        val acik = Notification.Builder(context, kanal)
            .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
            .setContentTitle(i.gizliBaslik)
            .setContentText(i.gizliMetin)
            .build()
        return Notification.Builder(context, kanal)
            .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
            .setContentTitle(i.baslik)
            .setContentText(i.metin)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(acik)
    }

    /** Ekranda duran kaçırılan özetinin satırları (kullanıcı silmediyse yenileriyle birleşir). */
    private fun ekrandakiOzet(): List<OzetSatiri> = try {
        val ek = nm.activeNotifications
            .firstOrNull { it.tag == ETIKET_KACIRILAN && it.id == KACIRILAN_ID }
            ?.notification?.extras ?: return emptyList()
        val alarmlar = ek.getLongArray(EK_ALARMLAR) ?: return emptyList()
        val tetikler = ek.getLongArray(EK_TETIKLER) ?: return emptyList()
        val kayitlar = ek.getStringArray(EK_KAYITLAR) ?: return emptyList()
        val satirlar = ek.getStringArray(EK_SATIRLAR) ?: return emptyList()
        if (setOf(alarmlar.size, tetikler.size, kayitlar.size).size != 1 || satirlar.size != alarmlar.size) {
            emptyList()
        } else {
            alarmlar.indices.map { OzetSatiri(alarmlar[it], tetikler[it], kayitlar[it], satirlar[it]) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    companion object {
        const val KANAL_HATIRLATMA = "ajanda_hatirlatma"
        const val KANAL_KACIRILAN = "ajanda_kacirilan"
        const val ETIKET_HATIRLATMA = "ajanda.hatirlatma"
        const val ETIKET_KACIRILAN = "ajanda.kacirilan"
        const val KACIRILAN_ID = 1

        /** Bildirime dokununca açılan etkinliğe giden kayıt kimliği (K4 okuyabilir; yoksa yalnız uygulama açılır). */
        const val KAYIT_ID = "dev.eren.ajanda.KAYIT_ID"

        private const val EK_ALARMLAR = "dev.eren.ajanda.kacirilan.alarmlar"
        private const val EK_TETIKLER = "dev.eren.ajanda.kacirilan.tetikler"
        private const val EK_KAYITLAR = "dev.eren.ajanda.kacirilan.kayitlar"
        private const val EK_SATIRLAR = "dev.eren.ajanda.kacirilan.satirlar"

        /** Kanalları kurar (tekrar çağrı zararsız; kullanıcının değiştirdiği önem korunur). */
        fun kanallariKur(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            val hatirlatma = NotificationChannel(
                KANAL_HATIRLATMA, AlarmMetinleri.KANAL_HATIRLATMA, NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = AlarmMetinleri.KANAL_HATIRLATMA_ACIKLAMA
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                enableVibration(true)
            }
            val kacirilan = NotificationChannel(
                KANAL_KACIRILAN, AlarmMetinleri.KANAL_KACIRILAN, NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = AlarmMetinleri.KANAL_KACIRILAN_ACIKLAMA
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannels(listOf(hatirlatma, kacirilan))
            durumKanaliniKur(context)
        }

        // --- Durum kanalı: arka planda duran eşitleme ve otomatik yedek (düşük önem, sessiz) ---------------

        const val KANAL_DURUM = "ajanda_durum"
        const val ETIKET_DURUM = "ajanda.durum"

        /** Durum bildirimlerinin numaraları ([ETIKET_DURUM] altında). */
        const val DURUM_YEDEK = 1
        const val DURUM_ESITLEME = 2

        private const val KANAL_DURUM_ADI = "Eşitleme ve yedek durumu"
        private const val KANAL_DURUM_ACIKLAMA =
            "Arka planda eşitleme durduğunda ya da otomatik yedek alınamadığında bir kez haber verir."

        /** Durum kanalını kurar (tekrar çağrı zararsız; kullanıcının değiştirdiği önem korunur). */
        fun durumKanaliniKur(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val k = NotificationChannel(KANAL_DURUM, KANAL_DURUM_ADI, NotificationManager.IMPORTANCE_LOW).apply {
                description = KANAL_DURUM_ACIKLAMA
                setShowBadge(true)
            }
            nm.createNotificationChannel(k)
        }

        /**
         * Durum bildirimi (içerik taşımaz: yalnız durum metni; kilit ekranında da görünür). Dokununca `AnaEkran`
         * açılır. Döner `false`: bildirim izni (Android 13+) ya da kanal kapalı, gösterilmedi.
         */
        fun durumGoster(context: Context, no: Int, baslik: String, metin: String): Boolean {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            if (!nm.areNotificationsEnabled()) return false
            durumKanaliniKur(context)
            if (nm.getNotificationChannel(KANAL_DURUM)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            val n = Notification.Builder(context, KANAL_DURUM)
                .setSmallIcon(R.drawable.alarm_bildirim_simgesi)
                .setContentTitle(baslik)
                .setContentText(metin)
                .setStyle(Notification.BigTextStyle().bigText(metin))
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(anaEkranNiyeti(context, istekKodu = DURUM_ISTEK_TABANI - no))
                .build()
            return try {
                nm.notify(ETIKET_DURUM, no, n)
                true
            } catch (e: SecurityException) {
                false
            }
        }

        fun durumKaldir(context: Context, no: Int) {
            context.getSystemService(NotificationManager::class.java)?.cancel(ETIKET_DURUM, no)
        }

        private const val DURUM_ISTEK_TABANI = -100

        // --- Eklenen planlar kanalı (EZBER.md §4.6) ------------------------------------------------------------------

        const val KANAL_EKLENEN = "ajanda_eklenen_planlar"
        const val ETIKET_EKLENEN = "ajanda.eklenen"

        /** "Plana ekledim" (toplu), değiştirilmiş planın sorusu ve kısa bilgi ([ETIKET_EKLENEN] altında). */
        const val EKLENEN_ID = 1
        const val SORU_ID = 2
        const val BILGI_ID = 3
        const val BILGI_SURESI_MS = 8_000L
        private const val EKLENEN_ISTEK_TABANI = -200
        private const val EK_EKLENEN_KAYITLAR = "dev.eren.ajanda.eklenen.kayitlar"
        private const val EK_EKLENEN_SATIRLAR = "dev.eren.ajanda.eklenen.satirlar"

        /** Kanalı ilk eklemede kurar (tekrar çağrı zararsız; kullanıcının değiştirdiği önem korunur). */
        fun eklenenKanaliniKur(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val k = NotificationChannel(KANAL_EKLENEN, EklemeIcerigi.KANAL, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = EklemeIcerigi.KANAL_ACIKLAMA
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            nm.createNotificationChannel(k)
        }

        /** Açık niyetle `AnaEkran` (`ekran` paketine derleme bağımlılığı yok: sınıf adıyla). */
        private fun anaEkranNiyeti(context: Context, istekKodu: Int): PendingIntent {
            val i = Intent().setClassName(context, "dev.eren.ajanda.ekran.AnaEkran")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            return PendingIntent.getActivity(
                context, istekKodu, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        /**
         * Uygulamanın başlatıcı etkinliğini açan niyet (`ekran` paketine derleme bağımlılığı yok).
         * `istekKodu` bildirim başına farklı olmalı (ekstralar FLAG_UPDATE_CURRENT ile ezilmesin).
         */
        fun uygulamayiAcNiyeti(context: Context, kayitId: String?, istekKodu: Int = 0): PendingIntent {
            val i = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent().setPackage(context.packageName)
            i.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (kayitId != null) i.putExtra(KAYIT_ID, kayitId)
            return PendingIntent.getActivity(
                context, istekKodu, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
