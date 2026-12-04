package dev.eren.ajanda.gozlem

import android.Manifest
import android.app.AppOpsManager
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.cekirdek.Gozlemci
import dev.eren.ajanda.ekran.CekirdekYuzu
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Gözlemin Android'e bağlı ince kabuğu (birim testi yok; mantık [GozlemMotoru] ve arayüzlerin arkasında sınanır).
 *
 * Bağlama (şefin işi):
 * - `AjandaUygulamasi.onCreate`: [Gozlem.kur] (periyodik işi kurar, şarj alıcısını süreç boyunca kaydeder).
 * - Kulis açılınca: [Gozlem.arkaPlandaTopla], sonra arka iş parçacığında `Gozlem.motor(context).kulis()`.
 * - İsteğe bağlı: `cekirdek.gozlemciEkle(Gozlem.cekirdekGozlemcisi(context))` (bitiş anı kesinleşir).
 *
 * Veri `noBackupFilesDir/gozlem`'de durur: Android yedeğine, cihazdan cihaza aktarıma, uygulamanın dışa aktarmasına
 * ve eşitlemeye girmez.
 */
object Gozlem {
    private const val ETIKET = "AjandaGozlem"
    const val DIZIN = "gozlem"

    /** Adım sayacının çalışma zamanı izni (Android 10+). Arayüz bunu `requestPermissions` ile ister. */
    const val ADIM_IZNI = "android.permission.ACTIVITY_RECOGNITION"

    @Volatile
    private var ornek: GozlemMotoru? = null
    private val alici = AtomicBoolean(false)

    /** Gözlemin tek arka iş parçacığı (toplama ve çekirdek gözlemcisinin işleri sırayla). */
    val yurutucu: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "ajanda-gozlem").apply { isDaemon = true } }

    /** Süreç başına tek motor. Saat: cihazın şimdiki dilimiyle şimdi (Sahne'nin saatiyle aynı biçim). */
    fun motor(context: Context, saat: () -> ZonedDateTime = { ZonedDateTime.now() }): GozlemMotoru =
        ornek ?: synchronized(this) {
            ornek ?: kurMotor(context.applicationContext, saat).also { ornek = it }
        }

    private fun kurMotor(u: Context, saat: () -> ZonedDateTime): GozlemMotoru {
        val kaynaklar = GozlemKaynaklari(
            kullanim = AndroidKullanimOkuyucu(u),
            adim = AndroidAdimOkuyucu(u),
            sarj = AndroidSarjOkuyucu(u),
            ajanda = CekirdekAjandaOkuyucu({ CekirdekYuzu.Gercek(CekirdekErisimi.al(u)) }, { ZoneId.systemDefault() }),
            medya = AndroidMedyaOkuyucu(u),
            bildirim = AndroidBildirimOkuyucu(u),
        )
        return GozlemMotoru(DosyaGozlemDeposu(File(u.noBackupFilesDir, DIZIN)), kaynaklar, saat).also { m ->
            // Kaynak açılıp kapanınca saatlik iş yeniden değerlendirilir (hiçbiri çalışmıyorsa iş iptal edilir).
            // (Medya kaynağı yeniden açılınca ya da silinince dinleyicinin süren oturumları baştan göstermesini motor
            // kendisi ister: MedyaOkuyucu.yenidenEsle.)
            m.kaynakDegisince = { isiAyarla(u, m) }
            // Kaynağın verisi silinince ("Kulis geçmişini sil" dahil) Ezber'in deposundan da o kaynağa dayananlar gider.
            // (`kaynagiSil(Kaynak.PC)` de buradan geçer: bilgisayarın sitelerine ve aramalarına dayanan maddeler ve arama
            // sözcüğüne verilmiş "Yanlış" işaretleri de gider; EzberMotoru.kaynakSilindi.)
            m.kaynakSilinince = { k -> dev.eren.ajanda.ezber.Ezber.kaynakSilindi(u, k) }
            // Kulis açılınca PC'nin günlüğü bayatsa arka planda çekilir (çizim beklemez; PcKanali).
            m.kulisAcilinca = { PcKanali.gerekirseCek(u) }
            m.pcAcilinca = { acik -> PcKanali.ayarIste(u, acik) }
            m.pcSilinince = { PcKanali.sil(u, SilKapsami.PC) }
        }
    }

    /**
     * Saatlik işi çalışan kaynak varsa kurar, yoksa iptal eder (toplayacak bir şey yokken telefon saatte bir
     * uyandırılmaz). Dosya okur: ana iş parçacığından çağırma.
     */
    internal fun isiAyarla(context: Context, motor: GozlemMotoru) {
        val u = context.applicationContext
        try {
            // PC kaynağı açıksa ya da kuyrukta PC isteği varsa iş PC'yi çekmek için de kurulu kalır.
            if (motor.kaynaklar().any { it.calisiyor } || PcKanali.saatlikGerekli(u)) GozlemIsi.kur(u) else GozlemIsi.iptal(u)
        } catch (e: Exception) {
            Log.w(ETIKET, "periyodik iş ayarlanamadı (${e.javaClass.simpleName})")
        }
    }

    /**
     * Uygulama açılışında bir kez: periyodik işi kurar (varsa dokunmaz) ve şarj alıcısını kaydeder (Android 8+
     * şarj olaylarını manifest alıcısına göndermez; süreç yaşarken dinlenir, aradaki değişimi periyodik örnek yakalar).
     */
    fun kur(context: Context) {
        val u = context.applicationContext
        try {
            GozlemIsi.kur(u)
        } catch (e: Exception) {
            Log.w(ETIKET, "periyodik iş kurulamadı (${e.javaClass.simpleName})")
        }
        if (alici.compareAndSet(false, true)) {
            try {
                val filtre = IntentFilter().apply {
                    addAction(Intent.ACTION_POWER_CONNECTED)
                    addAction(Intent.ACTION_POWER_DISCONNECTED)
                }
                if (Build.VERSION.SDK_INT >= 33) u.registerReceiver(SarjAlici(), filtre, Context.RECEIVER_NOT_EXPORTED)
                else u.registerReceiver(SarjAlici(), filtre)
            } catch (e: Exception) {
                alici.set(false)
                Log.w(ETIKET, "şarj alıcısı kaydedilemedi (${e.javaClass.simpleName})")
            }
        }
    }

    /** Sıraya koyar, hemen döner. */
    fun arkaPlandaTopla(context: Context, bitince: (ToplamaSonucu?) -> Unit = {}) {
        val u = context.applicationContext
        yurutucu.execute {
            val s = try {
                motor(u).topla()
            } catch (e: Exception) {
                Log.w(ETIKET, "toplanamadı (${e.javaClass.simpleName})")
                null
            }
            bitince(s)
        }
    }

    /** Çekirdeğe eklenecek gözlemci (kayıt değişince ajanda izi hemen yenilenir). */
    fun cekirdekGozlemcisi(context: Context): Gozlemci {
        val u = context.applicationContext
        return CekirdekAjandaOkuyucu.gozlemci(yurutucu) { motor(u) }
    }

    /**
     * İzin kartının düğmesi: ayar sayfasına giden niyet. Ekran kullanımı için "Kullanım erişimi" sayfası; çalan medya
     * için "Bildirim erişimi" sayfası; adım için `null` (çalışma zamanı izni: [ADIM_IZNI] istenir); öteki kaynaklar
     * izin istemez.
     */
    fun izinNiyeti(kaynak: Kaynak): Intent? = when (kaynak) {
        Kaynak.EKRAN -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        Kaynak.MEDYA -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        Kaynak.BILDIRIM -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        else -> null
    }

    /** İstenecek çalışma zamanı izni (yalnız adım, Android 10+); yoksa `null`. */
    fun calismaZamaniIzni(kaynak: Kaynak): String? =
        if (kaynak == Kaynak.ADIM && Build.VERSION.SDK_INT >= 29) ADIM_IZNI else null
}

/** Periyodik örnekleme işi: saatte bir (Doze'da sistem geciktirebilir), ağ koşulu yok, yeniden başlatmada sürer. */
class GozlemIsi : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val u = applicationContext
        // İki kol: toplama (gözlemin iş parçacığında) ve ardından Ezber'in günlük hesabı (Ezber'in iş parçacığında);
        // PC'nin çekilmesi (kendi iş parçacığında; ağ toplamayı ve Kulis'i bekletmesin). İkisi de bitince iş biter.
        val kalan = java.util.concurrent.atomic.AtomicInteger(2)
        val biri = { if (kalan.decrementAndGet() == 0) jobFinished(params, false) }
        Gozlem.yurutucu.execute {
            var motor: GozlemMotoru? = null
            var ezbereDevredildi = false
            try {
                motor = Gozlem.motor(u)
                motor.topla()
                // Günün ilk çalışmasında Ezber maddeleri, Ezber'in kendi iş parçacığında (Kulis'in işleri bu tek iş
                // parçacığında onun arkasında beklemesin); bu kol hesap bitince biter. Kendi hatasını yutar.
                dev.eren.ajanda.ezber.Ezber.gunlukHesapArkada(u) { biri() }
                ezbereDevredildi = true
            } catch (e: Exception) {
                Log.w("AjandaGozlem", "periyodik toplama düştü (${e.javaClass.simpleName})")
            } finally {
                // Ezber'e devredilemediyse (toplama düştü ya da yürütücü reddetti) bu kol burada biter.
                if (!ezbereDevredildi) biri()
            }
            // Çalışan kaynak kalmadıysa (hepsi kapalı ya da izinsiz) iş iptal edilir; kaynak açılınca ya da
            // uygulama açılınca yeniden kurulur ([Gozlem.kur], [Gozlem.isiAyarla]).
            motor?.let { Gozlem.isiAyarla(u, it) }
        }
        try {
            PcKanali.saatlikCek(u) { biri() }
        } catch (e: Exception) {
            Log.w("AjandaGozlem", "PC çekmesi kurulamadı (${e.javaClass.simpleName})")
            biri()
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        /** `EsitlemeIsi` 7301-7303 kullanır. */
        const val IS_NO = 7311
        const val PERIYOT_MS = 60 * 60_000L

        internal fun kur(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            val mevcut = js.getPendingJob(IS_NO)
            // Aynı iş varsa yeniden kurma: kurmak dönemi sıfırlar.
            if (mevcut != null && mevcut.intervalMillis == PERIYOT_MS && mevcut.isPersisted) return
            js.schedule(
                JobInfo.Builder(IS_NO, ComponentName(context, GozlemIsi::class.java))
                    .setPeriodic(PERIYOT_MS)
                    .setPersisted(true)
                    .build(),
            )
        }

        fun iptal(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(IS_NO)
        }
    }
}

/** Şarj takıldı/çıkarıldı (süreç yaşarken, dinamik kayıt). */
class SarjAlici : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val takili = when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> true
            Intent.ACTION_POWER_DISCONNECTED -> false
            else -> return
        }
        val u = context.applicationContext
        val bekleyen = goAsync()
        Gozlem.yurutucu.execute {
            try {
                Gozlem.motor(u).sarjDegisti(takili, AndroidSarjOkuyucu(u).oku()?.yuzde)
            } catch (e: Exception) {
                Log.w("AjandaGozlem", "şarj yazılamadı (${e.javaClass.simpleName})")
            } finally {
                bekleyen.finish()
            }
        }
    }
}

// =================================================================================================================
// Kaynak sarmalayıcıları
// =================================================================================================================

/** `UsageStatsManager` olay akışı; izin "Kullanım erişimi" (`PACKAGE_USAGE_STATS`, ayarlardan verilir). */
internal class AndroidKullanimOkuyucu(private val context: Context) : KullanimOkuyucu {
    private val baslaticilar: Set<String> by lazy {
        try {
            val niyet = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(niyet, 0).map { it.activityInfo.packageName }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    override fun izin(): IzinDurumu {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return IzinDurumu.CIHAZDA_YOK
        val mod = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        val verildi = if (mod == AppOpsManager.MODE_DEFAULT) {
            context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else mod == AppOpsManager.MODE_ALLOWED
        return if (verildi) IzinDurumu.VAR else IzinDurumu.YOK
    }

    override fun olaylar(basMs: Long, bitMs: Long): List<EkranOlayi> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyList()
        // Açılıştan sonraki ilk kilit açmadan önce (kilitli depolama) akış boş ya da null gelebilir.
        val akis = try {
            usm.queryEvents(basMs, bitMs)
        } catch (e: Exception) {
            null
        } ?: return emptyList()
        val ekranOlayiVar = Build.VERSION.SDK_INT >= 28
        val e = UsageEvents.Event()
        val sonuc = ArrayList<EkranOlayi>()
        while (akis.hasNextEvent()) {
            if (!akis.getNextEvent(e)) break
            // Değerler UsageEvents.Event sabitleri (API düzeyi yorumda); sabit adı yeni API'de olduğundan sayı yazıldı.
            val tur = when (e.eventType) {
                1 -> EkranOlayTuru.UYGULAMA // ACTIVITY_RESUMED (MOVE_TO_FOREGROUND)
                2 -> if (ekranOlayiVar) null else EkranOlayTuru.UYGULAMA_ARKADA // ACTIVITY_PAUSED
                15 -> EkranOlayTuru.EKRAN_ACILDI // SCREEN_INTERACTIVE (28)
                16 -> EkranOlayTuru.EKRAN_KAPANDI // SCREEN_NON_INTERACTIVE (28)
                17 -> EkranOlayTuru.KILITLENDI // KEYGUARD_SHOWN (28)
                18 -> EkranOlayTuru.KILIT_ACILDI // KEYGUARD_HIDDEN (28)
                26 -> EkranOlayTuru.KAPANIS // DEVICE_SHUTDOWN (29)
                27 -> EkranOlayTuru.ACILIS // DEVICE_STARTUP (29)
                else -> null
            } ?: continue
            val paket = if (tur == EkranOlayTuru.UYGULAMA || tur == EkranOlayTuru.UYGULAMA_ARKADA) e.packageName else null
            sonuc.add(EkranOlayi(e.timeStamp, tur, paket))
        }
        return sonuc
    }

    override fun uygulama(paket: String): UygulamaBilgisi? {
        val pm = context.packageManager
        val ai: ApplicationInfo = try {
            if (Build.VERSION.SDK_INT >= 33) pm.getApplicationInfo(paket, PackageManager.ApplicationInfoFlags.of(0))
            else @Suppress("DEPRECATION") pm.getApplicationInfo(paket, 0)
        } catch (e: PackageManager.NameNotFoundException) {
            // Paket görünmüyor (Android 11+ paket görünürlüğü: başlatıcıda simgesi olmayan bileşen) ya da kaldırıldı.
            // Adı bilinmiyor: ham paket adı ad diye saklanmaz (Kadro'da görünürdü). Hesap böyle paketi
            // "[UygulamaTurleri.BILINMEYEN_AD]" ve yerleşik türüyle gösterir; paket görünür olursa adı sonra öğrenilir.
            return null
        }
        val ad = try {
            pm.getApplicationLabel(ai).toString()
        } catch (e: Exception) {
            paket
        }
        val sistem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 && pm.getLaunchIntentForPackage(paket) == null
        return UygulamaBilgisi(paket, ad, UygulamaTurleri.tur(paket, ai.category, paket in baslaticilar, sistem))
    }
}

/**
 * Adım sayacının ilk değerini bekleme süresi (saf). Sayaç çoğu telefonda kayıt olunca son değerini hemen yollar;
 * yollamadığı durumda (Android 9+ arka plandaki uygulamaya sensör olayı vermeyebilir; bazı telefonlar yeni adım
 * atılana dek susar) okuma boşa bekler. Toplama bu beklemeyi kilit altında yapar (Kulis'in açılışı ve silme onu
 * bekler), o yüzden bekleme kısa tutulur ve üst üste başarısızlıkta daha da kısalır; ilk başarıda eski haline döner.
 */
internal class AdimBeklemesi(private val olaganMs: Long = OLAGAN_MS, private val kisaMs: Long = KISA_MS) {
    @Volatile
    private var sonuncuBosDondu = false

    /** Bu okumada en çok beklenecek süre. */
    fun sure(): Long = if (sonuncuBosDondu) kisaMs else olaganMs

    fun bitti(degerGeldi: Boolean) {
        sonuncuBosDondu = !degerGeldi
    }

    companion object {
        const val OLAGAN_MS = 2_500L
        const val KISA_MS = 400L
    }
}

/**
 * `Sensor.TYPE_STEP_COUNTER`: kayıt olup ilk değeri bekler ([AdimBeklemesi]: en çok 2,5 sn, önceki okuma boş döndüyse
 * 0,4 sn), sonra bırakır. Değer gelmezse `null` (o toplamada adım örneği yazılmaz; sonraki okuma aradaki adımları
 * tek aralık olarak verir ve hesap uzun aralığı "belirsiz" sayar).
 */
internal class AndroidAdimOkuyucu(private val context: Context) : AdimOkuyucu {
    private val sm: SensorManager? get() = context.getSystemService(SensorManager::class.java)
    private fun sensor(): Sensor? = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val bekleme = AdimBeklemesi()

    override fun izin(): IzinDurumu = when {
        sensor() == null -> IzinDurumu.CIHAZDA_YOK
        Build.VERSION.SDK_INT >= 29 &&
            context.checkSelfPermission(Gozlem.ADIM_IZNI) != PackageManager.PERMISSION_GRANTED -> IzinDurumu.YOK
        else -> IzinDurumu.VAR
    }

    override fun oku(): AdimOkumasi? {
        val yonetici = sm ?: return null
        val s = sensor() ?: return null
        val deger = ArrayBlockingQueue<Float>(1)
        val dinleyici = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                event.values.firstOrNull()?.let { deger.offer(it) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val is_ = HandlerThread("ajanda-adim").apply { start() }
        val v = try {
            if (yonetici.registerListener(dinleyici, s, SensorManager.SENSOR_DELAY_NORMAL, Handler(is_.looper))) {
                deger.poll(bekleme.sure(), TimeUnit.MILLISECONDS)
            } else null
        } catch (e: Exception) {
            null
        } finally {
            yonetici.unregisterListener(dinleyici)
            is_.quitSafely()
        }
        bekleme.bitti(v != null)
        if (v == null) return null
        val acilisNo = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
        } catch (e: Exception) {
            null
        }
        return AdimOkumasi(v.toLong(), SystemClock.elapsedRealtime(), acilisNo)
    }
}

/** Yapışkan `ACTION_BATTERY_CHANGED`: şu an takılı mı, yüzde kaç. İzin gerekmez. */
internal class AndroidSarjOkuyucu(private val context: Context) : SarjOkuyucu {
    override fun oku(): SarjHali? {
        val i = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (e: Exception) {
            null
        } ?: return null
        val takili = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val seviye = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val olcek = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return SarjHali(takili, if (seviye >= 0 && olcek > 0) seviye * 100 / olcek else null)
    }
}
