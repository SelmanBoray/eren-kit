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
class Bildirimler(
    private val context: Context,
    /** Duvar saati (ms); testte sahtesi ([YOLDA_MS] penceresi için). */
    private val saat: () -> Long = System::currentTimeMillis,
) : Bildirici, PlanBildiricisi {
    private val nm: NotificationManager by lazy { context.getSystemService(NotificationManager::class.java) }

    // --- Eklenen planlar (EZBER.md §4.6): kendi kanalı, tek toplu bildirim, "Geri al" ve "Aç" ----------------------
    // Bu yöntemler sınıfın kendisinde durur (yardımcı sınıfta değil): uygulamanın kendi etkin bildirimlerini okuyan tek
    // sınıf budur (MesajOkuyucuTest, BildirimDinleyiciTest). Eylem `Notification.Action` tipi kullanılmadan eklenir.
    //
    // Toplu bildirimin satırları sistemin o an gösterdiğinden değil, uygulamanın kendi defterinden ([EKLENEN_DOSYA])
    // kurulur: `notify` eşzamansızdır, `activeNotifications` az önce gönderileni henüz göstermeyebilir (art arda iki
    // eklemede ilk satır düşerdi; geri alma ile yeni ekleme yarışında geri alınan satır dönerdi). Defterin her okuma-yazma-
    // gönderme sırası tek kilitte ([EKLENEN_KILIT]); gönderimler bu sırayla sisteme ulaşır. Kullanıcı bildirimi kaydırıp
    // kapatınca silme niyeti ([PlanEylemAlici.KAPATILDI]) defteri boşaltır; dokunup açınca (otomatik kapanma, niyet yok)
    // defter, son gönderimden [YOLDA_MS] sonra hâlâ ekranda olmayan bildirimi kapatılmış sayar. Her gösterimin "Geri al"
    // niyeti kendi istek koduyla kendi kimliklerini taşır: eski bir görünüşe dokunmak sonradan eklenen planı geri almaz.

    override fun planEklendi(kayitId: String, satir: String): Boolean = synchronized(EKLENEN_KILIT) {
        if (!eklenenGosterilebilir()) return@synchronized false
        val d = eklenenDefteri()
        val simdi = saat()
        val eski = if (kapatilmisSay(d, simdi)) emptyList() else d.satirlar
        eklenenGoster(EklemeIcerigi.birlestir(eski, EklemeIcerigi.Satir(kayitId, satir)), sessiz = false, d, simdi)
    }

    override fun planSatirlariniKaldir(kayitIdler: List<String>, bilgi: EklemeIcerigi.Bilgi?): Unit = synchronized(EKLENEN_KILIT) {
        val d = eklenenDefteri()
        val simdi = saat()
        val kalan = d.satirlar.filter { it.kayitId !in kayitIdler }
        when {
            kalan.size == d.satirlar.size -> Unit
            kalan.isEmpty() -> eklenenKapat()
            // Kullanıcı bildirimi kapatmışsa geri alma onu yeniden açmaz.
            kapatilmisSay(d, simdi) -> eklenenDefteriniYaz(EklenenDefteri(emptyList(), d.nesil, d.sonMs))
            eklenenGosterilebilir() -> eklenenGoster(kalan, sessiz = true, d, simdi)
            else -> eklenenDefteriniYaz(d.copy(satirlar = kalan))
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
        Unit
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

    /**
     * Kullanıcı "Plana ekledim" bildirimini kaydırıp kapattı ([PlanEylemAlici.KAPATILDI]). [nesil]: kapatılan gösterim;
     * ardından yeni bir gösterim gönderildiyse (kapatılanın satırları onda da durur) defter kalır.
     */
    fun eklenenKapatildi(nesil: Long): Unit = synchronized(EKLENEN_KILIT) {
        val d = eklenenDefteri()
        if (d.nesil == nesil) eklenenDefteriniYaz(EklenenDefteri(emptyList(), d.nesil, d.sonMs))
        Unit
    }

    /** Toplu bildirimin defteri: gösterilen satırlar, son gösterimin sırası ve anı. */
    private data class EklenenDefteri(val satirlar: List<EklemeIcerigi.Satir>, val nesil: Long, val sonMs: Long)

    private val eklenenTercih by lazy { context.getSharedPreferences(EKLENEN_DOSYA, Context.MODE_PRIVATE) }

    private fun eklenenDefteri(): EklenenDefteri {
        val t = eklenenTercih
        val satirlar = try {
            val a = org.json.JSONArray(t.getString("satirlar", "[]"))
            (0 until a.length()).map { val o = a.getJSONArray(it); EklemeIcerigi.Satir(o.getString(0), o.getString(1)) }
        } catch (e: Exception) {
            emptyList()
        }
        return EklenenDefteri(satirlar, t.getLong("nesil", 0L), t.getLong("son_ms", 0L))
    }

    private fun eklenenDefteriniYaz(d: EklenenDefteri) {
        val a = org.json.JSONArray()
        d.satirlar.forEach { a.put(org.json.JSONArray().put(it.kayitId).put(it.metin)) }
        eklenenTercih.edit().putString("satirlar", a.toString()).putLong("nesil", d.nesil).putLong("son_ms", d.sonMs).commit()
    }

    private fun eklenenKapat() {
        val d = eklenenDefteri()
        eklenenDefteriniYaz(EklenenDefteri(emptyList(), d.nesil, d.sonMs))
        nm.cancel(ETIKET_EKLENEN, EKLENEN_ID)
    }

    /**
     * Defterde satır var ama bildirim ekranda değil ve son gösterimden bu yana [YOLDA_MS] geçti: kullanıcı kapattı
     * (dokunup açtı). Pencere içindeyken gönderim henüz sisteme ulaşmamış olabilir: defter esastır.
     */
    private fun kapatilmisSay(d: EklenenDefteri, simdi: Long): Boolean {
        if (d.satirlar.isEmpty()) return false
        if (simdi - d.sonMs in 0..YOLDA_MS) return false
        val ekranda = try {
            nm.activeNotifications.any { it.tag == ETIKET_EKLENEN && it.id == EKLENEN_ID }
        } catch (e: Exception) {
            true
        }
        return !ekranda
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
    private fun eklenenGoster(satirlar: List<EklemeIcerigi.Satir>, sessiz: Boolean, d: EklenenDefteri, simdi: Long): Boolean {
        val nesil = d.nesil + 1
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
            .setDeleteIntent(planEylemi(PlanEylemAlici.KAPATILDI, emptyList(), istekKodu(KAPATMA_ISTEK_TABANI, nesil), nesil))
            .addAction(R.drawable.alarm_bildirim_simgesi, g.geriAlEtiketi, planEylemi(PlanEylemAlici.GERI_AL, idler, istekKodu(GERI_AL_ISTEK_TABANI, nesil), nesil))
            .addAction(R.drawable.alarm_bildirim_simgesi, EklemeIcerigi.AC, uygulamayiAcNiyeti(context, g.acilacakKayit, istekKodu = EKLENEN_ISTEK_TABANI - 2))
            .build()
        val oldu = guvenleGoster(ETIKET_EKLENEN, EKLENEN_ID, n)
        // Gösterilemediyse (izin geri alındı) defter boşalır: sonraki gösterim kullanıcının görmediği satırı taşımasın.
        eklenenDefteriniYaz(if (oldu) EklenenDefteri(satirlar, nesil, simdi) else EklenenDefteri(emptyList(), nesil, simdi))
        return oldu
    }

    /** Gösterim başına ayrı istek kodu (FLAG_UPDATE_CURRENT eski gösterimin niyetini ezmesin); bin gösterimde bir döner. */
    private fun istekKodu(taban: Int, nesil: Long): Int = taban - (nesil % NIYET_DONGUSU).toInt()

    private fun guvenleGoster(etiket: String, no: Int, n: Notification): Boolean = try {
        nm.notify(etiket, no, n)
        true
    } catch (e: SecurityException) {
        false
    }

    private fun planEylemi(eylem: String, kayitIdler: List<String>, istekKodu: Int, nesil: Long = 0L): PendingIntent {
        val i = Intent(context, PlanEylemAlici::class.java).setAction(eylem)
            .putExtra(PlanEylemAlici.KAYITLAR, kayitIdler.toTypedArray())
            .putExtra(PlanEylemAlici.NESIL, nesil)
        return PendingIntent.getBroadcast(context, istekKodu, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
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
        /** "Geri al" ve silme niyetlerinin istek kodu aralıkları (gösterim başına; [NIYET_DONGUSU] genişliğinde). */
        private const val GERI_AL_ISTEK_TABANI = -10_000
        private const val KAPATMA_ISTEK_TABANI = -20_000
        private const val NIYET_DONGUSU = 1000L

        /** Toplu bildirimin defteri (kayıt kimliği ve satır: şablon başlık ve konuşmanın adı; ileti metni yok). */
        const val EKLENEN_DOSYA = "eklenen_bildirimi"

        /**
         * Gönderilen bildirimin sistemin etkin listesinde görünmesi için tanınan süre; içinde ekranda görünmeyen bildirim
         * kapatılmış sayılmaz. Gönderim milisaniyeler sürer; pencere bolca geniş.
         */
        const val YOLDA_MS = 5_000L

        /** Toplu bildirimin defterini ve gönderimini sıralar (dinleyici iş parçacığı ve eylem alıcısı yarışmasın). */
        private val EKLENEN_KILIT = Any()

        /**
         * "Mesajlardaki planlar" kapanınca ya da bildirim kaynağının verisi silinince ("Kulis geçmişini sil" dahil),
         * özelliğin öteki tablolarıyla birlikte: defterin satırları (tarih, saat, konuşmanın adıyla başlık) silinir,
         * ekrandaki "Plana ekledim", soru ve bilgi bildirimleri kalkar. Yalnız gösterim sırası ([EklenenDefteri.nesil];
         * sayı, kişisel değil) kalır: eski niyetlerin istek kodları yeni gösterimle karışmasın.
         */
        fun eklenenleriSil(context: Context): Unit = synchronized(EKLENEN_KILIT) {
            val t = context.getSharedPreferences(EKLENEN_DOSYA, Context.MODE_PRIVATE)
            t.edit().remove("satirlar").remove("son_ms").commit()
            val nm = context.getSystemService(NotificationManager::class.java) ?: return@synchronized
            for (no in listOf(EKLENEN_ID, SORU_ID, BILGI_ID)) nm.cancel(ETIKET_EKLENEN, no)
        }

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
