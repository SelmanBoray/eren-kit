package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.TercihliAcilisDefteri
import dev.eren.ajanda.ekran.sahne.kulis.notlar.GizliNotlar
import dev.eren.ajanda.ekran.sahne.kulis.rekor.TercihDamgaDefteri
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.gozlem.KaynakDurumu
import dev.eren.ajanda.gozlem.MedyaDinleyici
import dev.eren.ajanda.gozlem.CekmeSonucu
import dev.eren.ajanda.gozlem.PcKanali
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * [KaynakKapisi]'nın cihazdaki gerçeği: gözlem motoru ([Gozlem]), sistem izin penceresi ve ayar ekranları. Bağlayan
 * Kulis'i yenileme işini [kulisiYenile] ile verir:
 *
 * ```
 * CompositionLocalProvider(LocalKaynakKapisi provides rememberAndroidKaynakKapisi(kulisiYenile = { yenile() })) { … }
 * ```
 *
 * Motor çağrıları gözlemin tek arka iş parçacığında ([Gozlem.yurutucu]) toplamayla sırayla yürür.
 */
@Composable
fun rememberAndroidKaynakKapisi(kulisiYenile: () -> Unit = {}): KaynakKapisi {
    val context = LocalContext.current
    val yenile by rememberUpdatedState(kulisiYenile)
    val bekleyen = remember { BekleyenIzin() }
    // İzin penceresi yalnız bir sonuç kaydı sahibi (ComponentActivity) varken; yoksa (önizleme) istek "verilmedi" döner.
    val pencere: ((String) -> Unit)? = if (LocalActivityResultRegistryOwner.current != null) {
        val baslatici = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bekleyen.bitir(it) }
        remember(baslatici) { { izin: String -> baslatici.launch(izin) } }
    } else {
        null
    }
    return remember(context, pencere) { AndroidKaynakKapisi(context, pencere, bekleyen) { yenile() } }
}

/** Sistem penceresinin beklenen sonucu (bir anda en çok bir istek; yenisi eskisini "verilmedi" sayar). */
internal class BekleyenIzin {
    private var deger: CompletableDeferred<Boolean>? = null

    fun yeni(): CompletableDeferred<Boolean> {
        deger?.complete(false)
        return CompletableDeferred<Boolean>().also { deger = it }
    }

    fun bitir(verildi: Boolean) {
        deger?.complete(verildi)
        deger = null
    }
}

internal class AndroidKaynakKapisi(
    private val context: Context,
    private val pencere: ((String) -> Unit)?,
    private val bekleyen: BekleyenIzin,
    private val yenile: () -> Unit,
) : KaynakKapisi, MesajPlanKapisi {
    private val u: Context = context.applicationContext
    private val tercih by lazy { u.getSharedPreferences(DOSYA, Context.MODE_PRIVATE) }
    private val motorIsi by lazy { Gozlem.yurutucu.asCoroutineDispatcher() }

    override suspend fun oku(): KulisKaynaklari? = try {
        withContext(motorIsi) { kaynaklardan(Gozlem.motor(u).kaynaklar()) }
    } catch (e: Exception) {
        null
    }

    override fun izinReddedildi(kaynak: Kaynak): Boolean {
        val izin = Gozlem.calismaZamaniIzni(kaynak) ?: return false
        if (u.checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED) return false
        // Android "gerekçe göster" derse bir kez reddedildi; demezse ya hiç sorulmadı ya da kalıcı reddedildi. İkisini
        // bizim "soruldu" işaretimiz ayırır (alarm/IzinPlani ile aynı kural).
        val gerekce = context.etkinlik()?.shouldShowRequestPermissionRationale(izin) ?: false
        return gerekce || tercih.getBoolean(soruldu(kaynak), false)
    }

    override suspend fun izinIste(kaynak: Kaynak): Boolean {
        val izin = Gozlem.calismaZamaniIzni(kaynak) ?: return true
        if (u.checkSelfPermission(izin) == PackageManager.PERMISSION_GRANTED) return true
        val p = pencere ?: return false
        tercih.edit().putBoolean(soruldu(kaynak), true).apply()
        val sonuc = bekleyen.yeni()
        p(izin)
        return sonuc.await()
    }

    override fun ayarlariAc(kaynak: Kaynak): Boolean {
        val paket = Uri.fromParts("package", u.packageName, null)
        val adaylar = when (kaynak) {
            // Android 10+ çoğu telefonda paket verisiyle doğrudan uygulamanın kullanım erişimi anahtarına gider;
            // gitmezse genel liste.
            Kaynak.EKRAN -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, paket), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            // Android 11+ doğrudan dinleyicinin kendi anahtarına gider; gitmezse bildirim erişimi listesi.
            Kaynak.MEDYA -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(u, MedyaDinleyici::class.java).flattenToString(),
                    )
                } else {
                    null
                },
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            // Bildirim sayıları ayrı dinleyicidir (EZBER.md §3.2): kendi anahtarına gider.
            Kaynak.BILDIRIM -> listOfNotNull(
                if (Build.VERSION.SDK_INT >= 30) {
                    Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                        Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                        ComponentName(u, dev.eren.ajanda.gozlem.BildirimDinleyici::class.java).flattenToString(),
                    )
                } else {
                    null
                },
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
            else -> listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paket))
        }
        return ac(adaylar)
    }

    private fun ac(adaylar: List<Intent>): Boolean {
        for (niyet in adaylar) {
            if (context.etkinlik() == null) niyet.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(niyet)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }

    override suspend fun medyaAdlariniSakla(sakla: Boolean) {
        withContext(motorIsi) { Gozlem.motor(u).medyaAdlariniSakla(sakla) }
    }

    /**
     * Android 13+ mağaza dışından kurulan uygulamaya bildirim erişimini "kısıtlı ayar" diye kapatabilir. Kurulumun
     * kaynağı kesin okunamaz (engelin kendisi sorulamaz); Play'den gelmeyen kurulumda adım anlatılır.
     */
    override fun kisitliAyarOlabilir(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        val kuran = try {
            u.packageManager.getInstallSourceInfo(u.packageName).installingPackageName
        } catch (e: Exception) {
            null
        }
        return kuran != PLAY_PAKETI
    }

    override fun uygulamaBilgisiniAc(): Boolean =
        ac(listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", u.packageName, null))))

    override suspend fun acKapat(kaynak: Kaynak, acik: Boolean) {
        withContext(motorIsi) { Gozlem.motor(u).kaynagiAc(kaynak, acik) }
    }

    override suspend fun gecmisiSil() {
        withContext(motorIsi) {
            val motor = Gozlem.motor(u)
            Kaynak.entries.forEach { motor.kaynagiSil(it) }
            bolumKayitlariniSil(u)
        }
    }

    override fun kulisiYenile() = yenile()

    override suspend fun planDurumu(): MesajPlanDurumu? = withContext(motorIsi) {
        val izin = Gozlem.motor(u).kaynaklar().firstOrNull { it.kaynak == Kaynak.BILDIRIM }?.izin == dev.eren.ajanda.gozlem.IzinDurumu.VAR
        val defter = dev.eren.ajanda.gozlem.MesajPlanDefteri(Gozlem.motor(u).depo)
        val acik = defter.acikMi()
        // Kip açıkken çekirdeğe servisin `bildirim` yolunu bilip bilmediği sorulur (EZBER.md §4.7); okunamazsa söylenmez.
        // Kip açıkken çekirdeğe servisin `bildirim` yolunu bilip bilmediği anahtar kapalıyken de sorulur: açma bilgisi ve
        // satırın açıklaması "eklerim" demeden önce eski servisi bilmeli (açınca olacak olanı söyler).
        val eski = runCatching { dev.eren.ajanda.gozlem.OtomatikEkleme.durum(u).servisGuncelDegil }.getOrDefault(false)
        // Kipin hâli anahtar kapalıyken de okunur (kullanıcının seçimi ve kendini durdurma kalır).
        val hal = runCatching { dev.eren.ajanda.gozlem.OtomatikDefteri(Gozlem.motor(u).depo).hal() }.getOrNull()
        MesajPlanDurumu(
            izin, acik, if (acik) runCatching { defter.fisler(System.currentTimeMillis()).size }.getOrNull() else null, defter.dislanan().size,
            servisGuncelDegil = eski,
            kendiliginden = hal == dev.eren.ajanda.gozlem.OtomatikHal.ACIK && !eski,
        )
    }

    override fun planDinle(dinle: () -> Unit): () -> Unit {
        val ana = Handler(Looper.getMainLooper())
        val d: () -> Unit = { ana.post { dinle() } }
        return dev.eren.ajanda.gozlem.OtomatikDegisimi.dinle(d)
    }

    override suspend fun planAc(acik: Boolean) {
        withContext(motorIsi) { dev.eren.ajanda.gozlem.MesajPlanlari.ac(u, acik) }
    }

    /**
     * Dışlama listesi: son 30 günde mesaj kategorisinde sayılan, konuşma adı saklanan ya da öneri doğuran uygulamalar ve
     * zaten dışlananlar (bildirim sayıları kapalıysa yalnız son ikisi). Metin okunmaz; yalnız paket adları.
     */
    override suspend fun planUygulamalari(): List<PlanUygulamasi> = withContext(motorIsi) {
        val depo = Gozlem.motor(u).depo
        val simdi = System.currentTimeMillis()
        val bd = dev.eren.ajanda.gozlem.BildirimDefteri(depo)
        val pd = dev.eren.ajanda.gozlem.MesajPlanDefteri(depo)
        val dislanan = pd.dislanan()
        val paketler = buildSet {
            bd.ham(simdi - 30 * 86_400_000L, simdi).filter { it.kategori == "msg" }.forEach { add(it.paket) }
            bd.adlar().values.forEach { add(it.paket) }
            runCatching { pd.fisler(simdi) }.getOrNull()?.forEach { add(it.paket) }
            addAll(dislanan)
            remove(u.packageName)
        }
        val pm = u.packageManager
        paketler.map { p ->
            val ad = runCatching { StringBuilder(pm.getApplicationLabel(pm.getApplicationInfo(p, 0))).toString() }.getOrNull()
            PlanUygulamasi(p, ad, p in dislanan)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.ad ?: it.paket })
    }

    override suspend fun planDisla(paket: String, disla: Boolean) {
        withContext(motorIsi) { dev.eren.ajanda.gozlem.MesajPlanlari.disla(u, paket, disla) }
    }

    // Kanalın durumu ve isteği dosya okur/yazar, kısa sürer; çekme iş parçacığında değil (süren bir çekmenin ağını
    // beklemesin), G/Ç havuzunda.
    override suspend fun pcDurumu(): PcDurumu? = try {
        withContext(Dispatchers.IO) { PcDurumu.kanaldan(PcKanali.durum(u)) }
    } catch (e: Exception) {
        null
    }

    override suspend fun pcAyarla(acik: Boolean, basliklar: Boolean?) {
        withContext(motorIsi) {
            // Önce motor (isteği kuyruğa koyar, önbelleği boşaltır); başlık seçimi aynı isteğin son hâline yazılır.
            Gozlem.motor(u).kaynagiAc(Kaynak.PC, acik)
            if (basliklar != null) PcKanali.ayarIste(u, acik, basliklar)
        }
    }

    override suspend fun pcSiteGunu(tarih: java.time.LocalDate): PcSiteGunu? = try {
        withContext(Dispatchers.IO) {
            val d = PcKanali.durum(u)
            val dilim = java.time.ZoneId.systemDefault()
            val bas = tarih.atStartOfDay(dilim).toInstant().toEpochMilli()
            val son = tarih.plusDays(1).atStartOfDay(dilim).toInstant().toEpochMilli()
            val fark = d.etkinSaatFarkiMs
            // Defter PC saatindedir: pencere saat farkıyla kayar, bir gün payla okunur, süzme telefon saatiyle.
            val kayitlar = PcKanali.defter(u).kayitlar(bas + fark - GUN_PAYI_MS, son + fark + GUN_PAYI_MS)
            PcSiteHesabi.gun(kayitlar, bas, son, fark, PcSiteHesabi.durum(d))
        }
    } catch (e: Exception) {
        null
    }

    override suspend fun pcSitelerAyarla(acik: Boolean) {
        withContext(Dispatchers.IO) {
            val d = PcKanali.durum(u)
            PcKanali.ayarIste(u, d.pcAcik == true, siteler = acik)
        }
    }

    /** Uygulamanın eşleştirme ekranı (Bugün'deki bağlantı penceresinin "Eşleştir"iyle aynı); dönüşte satır yeniden okunur. */
    override fun eslestirmeyiAc(): Boolean = try {
        dev.eren.ajanda.kimlik.EslestirmeEkrani.ac(context)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    override fun pcDinle(dinle: (yeniVeri: Boolean) -> Unit): () -> Unit {
        val ana = Handler(Looper.getMainLooper())
        val d: (CekmeSonucu) -> Unit = { s ->
            if (s != CekmeSonucu.Suruyor) ana.post { dinle(s is CekmeSonucu.Tamam && s.yeniKayit > 0) }
        }
        PcKanali.dinleyiciEkle(d)
        return { PcKanali.dinleyiciCikar(d) }
    }

    companion object {
        /** Site penceresinin iki yandaki payı (saat farkı ve gün sınırındaki kayıtlar için). */
        private const val GUN_PAYI_MS = 86_400_000L

        /** Bu bölümün tek yerel kaydı: çalışma anı izninin bir kez sorulduğu (geçmiş değil; silmede kalır). */
        const val DOSYA = "kulis_kaynak"

        private const val PLAY_PAKETI = "com.android.vending"

        private fun soruldu(k: Kaynak) = "soruldu_${k.anahtar}"

        /**
         * Bölümlerin geçmişle birlikte silinen yerel kayıtları: gizlenen not türleri, vurulmuş damgalar, açılış
         * sayacı. Notlar ve damgalar kendi sıfırlama yollarıyla silinir ([GizliNotlar.sifirla],
         * [TercihDamgaDefteri.sifirla]): açık sayfalar haberdar olur ve hiçbir bölümün belleğindeki eski kayıt
         * sonradan geri yazılmaz. (Dosyaları buradan boşaltmak yetmiyordu: `clear()` dinleyiciye anahtarsız gelir,
         * bölümlerin bellekteki kopyası eski kalıyordu.) Açılış defteri bellekte kopya tutmaz; dosyası boşaltılır.
         */
        internal fun bolumKayitlariniSil(context: Context) {
            val u = context.applicationContext
            check(GizliNotlar.sifirla(u)) { "${GizliNotlar.DOSYA} silinemedi" }
            check(TercihDamgaDefteri.sifirla(u)) { "${TercihDamgaDefteri.DOSYA} silinemedi" }
            check(u.getSharedPreferences(TercihliAcilisDefteri.DOSYA, Context.MODE_PRIVATE).edit().clear().commit()) {
                "${TercihliAcilisDefteri.DOSYA} silinemedi"
            }
        }

        fun kaynaklardan(ham: List<KaynakDurumu>) = KulisKaynaklari.durumlardan(ham)
    }
}

private tailrec fun Context.etkinlik(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.etkinlik()
    else -> null
}
