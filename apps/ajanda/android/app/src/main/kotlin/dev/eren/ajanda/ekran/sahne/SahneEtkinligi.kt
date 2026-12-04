package dev.eren.ajanda.ekran.sahne

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import dev.eren.ajanda.CekirdekErisimi
import dev.eren.ajanda.ag.BaglantiYoneticisi
import dev.eren.ajanda.alarm.AlarmYenidenKurma
import dev.eren.ajanda.alarm.Bildirimler
import dev.eren.ajanda.alarm.HatirlatmaDurumu
import dev.eren.ajanda.alarm.HatirlatmaSorunu
import dev.eren.ajanda.alarm.IzinAni
import dev.eren.ajanda.alarm.IzinKarari
import dev.eren.ajanda.alarm.IzinPlani
import dev.eren.ajanda.cekirdek.YenidenKurmaNedeni
import dev.eren.ajanda.ekran.CekirdekYuzu
import dev.eren.ajanda.ekran.HatirlatmaUyarilari
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEylemleri
import dev.eren.ajanda.ekran.sahne.ekranlar.IzinPenceresi
import dev.eren.ajanda.ekran.sahne.spot.SpotDeposu
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ek.EkDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.EkDeposuHatti
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormEkHatti
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import dev.eren.ajanda.kimlik.EslestirmeEkrani
import dev.eren.ajanda.ekran.sahne.kulis.GecikmeliKulisKaynagi
import kotlinx.coroutines.Dispatchers
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.LocalKapakArkaPlani
import dev.eren.ajanda.ekran.sahne.kulis.MotorKulisKaynagi
import dev.eren.ajanda.gozlem.Gozlem
import dev.eren.ajanda.gozlem.Kaynak
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Sahne arayüzünün etkinliği (Jetpack Compose). Eski ekranlar (`ekran/AnaEkran` ...) yeni ekranlar hazır
 * olana kadar başlatıcı girişi olarak kalır; bu etkinlik yalnız debug derlemede ikinci bir başlatıcı
 * girişiyle ("Ajanda Sahne", `src/debug/AndroidManifest.xml`) açılır.
 *
 * Veri: Bugün'ün durum tutucusu ([BugunDeposu]) bir `ViewModel`'de yaşar (ekran dönüşünde yeniden okunmaz,
 * açılış hareketi bir kez oynar); çekirdek çağrıları onun tek arka iş parçacığında. Gözlemci öne gelişte
 * eklenir, arka plana geçişte çıkarılır. Formun deposu ([FormDeposu]) aynı iş parçacığını ve tost kanalını
 * paylaşır; seçilen fotoğraflar ek deposundan, kendi iş parçacığında geçer. Eski ana ekranın etkinlik işleri burada da yapılır: açılışta
 * alarmların yeniden kurulması, bildirimden gelen kaydın açılması, eşleştirme, hatırlatma sorunlarının çözümü ve
 * dakika sayacı. Gönderilemeyen değişikliğin düzeltilmesi Sahne formundadır (eski kayıt ekranı açılmaz).
 *
 * Bildirim izni açılışta **istenmez** (AYARLAR.md §7): izin anı hatırlatmalı kayıt kaydedildiğinde ([kaydedildi]) ve
 * hatırlatma uyarı şeridinin "İzin ver"ine dokunulduğunda ([uyariCoz]) gelir. Karar eski arayüzle ortak izin planının
 * ([IzinPlani]; `AnaEkran.izinKarari` ile aynı yürütme): bütün bildirim izni istekleri [IzinPlani.bildirimIzniIste]'den
 * geçer (işaret ancak böyle güvenilir; kalıcı retten sonra ölü düğme kalmaz). Ayara yönlendiren açıklama
 * [IzinPenceresi]'dir; kararı VM'de durur ([Veri.izinPenceresi]), döndürmede kaybolmaz.
 *
 * Kenardan kenara çizer. Durum çubuğu saydam; gezinme çubuğu sistemin varsayılan perdesiyle: API 29+'da
 * 3 tuşlu gezinmede sistem kendisi karşıtlık perdesi koyar (hareketle gezinmede perde yok), API 26-28'de
 * tuşların arkasında her zaman yarı saydam perde durur ki koyu levha geçerken de okunsunlar.
 */
class SahneEtkinligi : ComponentActivity() {

    /** Etkinlik yeniden kurulsa da yaşayan durum: Bugün deposu ve iş parçacığı. */
    class Veri(uygulama: Application) : AndroidViewModel(uygulama) {
        private val arka: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "ajanda-sahne") }

        /**
         * Fotoğraf hazırlama (çözme, küçültme, özet, diske yazma; büyük görselde saniyeler) ve atılan eklerin silinmesi:
         * kendi iş parçacığında. Çekirdeğin sırasını tutmaz; sekiz büyük fotoğraf Bugün'ün işlerini bekletmez.
         */
        private val ekArka: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "ajanda-sahne-ek") }
        private val ana = Handler(Looper.getMainLooper())
        private val tercih = uygulama.getSharedPreferences("ajanda_sahne", Context.MODE_PRIVATE)

        /** Sahnenin tek saati: Bugün'ün günü, ışık, Spot'un boş anı ve akşamın perdesi hep buradan okunur. */
        val saat: () -> ZonedDateTime = { ZonedDateTime.now() }

        val bugun = BugunDeposu(
            yuz = { CekirdekYuzu.Gercek(CekirdekErisimi.al(uygulama)) },
            saat = saat,
            calistirici = arka,
            anaya = { f -> ana.post(f) },
            // Tek gözlemci kaydı: Bugün deposu ve ardından Spot (ışıktaki iş başka yerden değişirse).
            baglan = { g ->
                val c = CekirdekErisimi.al(uygulama)
                // Kulis'in gözlemi de aynı kayıtla: kayıt değişince ajanda izi yenilenir, bitiş anı kesinleşir.
                val gozlem = Gozlem.cekirdekGozlemcisi(uygulama)
                val no = c.gozlemciEkle(g.ileBirlikte { d -> spot.degisti(d) }.ileBirlikte { d -> gozlem.degisti(d) })
                ({ c.gozlemciCikar(no) })
            },
            bitenleriGizle = tercih.getBoolean("bitenleri_gizle", false),
            bitenleriGizleYaz = { tercih.edit().putBoolean("bitenleri_gizle", it).apply() },
            // Ayrıntı'daki Köken satırının "Geri al"ı (EZBER.md §4.6): motorun geri alması (ölçüm, kendini durdurma, bildirim).
            kokenGeriAlma = { id, zorla -> dev.eren.ajanda.gozlem.OtomatikEkleme.geriAl(uygulama, id, zorla) },
        )

        /** Yeni kayıt ve düzenleme formunun çekirdek işleri: Bugün'le aynı tek iş parçacığı, tost ve geri alma. */
        val form = FormDeposu(
            yuz = { CekirdekYuzu.Gercek(CekirdekErisimi.al(uygulama)) },
            calistirici = arka,
            anaya = { f -> ana.post(f) },
            tost = bugun.tostKanali,
            geriAl = { g -> bugun.geriAl(g) },
            // Ek deposu ilk fotoğrafta (arka iş parçacığında) kurulur: açılışta ana iş parçacığı diske gitmez.
            ekHatti = object : FormEkHatti {
                private val hat by lazy { EkDeposuHatti(EkDeposu.al(uygulama)) }
                override fun hazirla(uri: String) = hat.hazirla(uri)
                override fun sil(ekId: String) = hat.sil(ekId)
            },
            ekCalistirici = ekArka,
            // Yeni kaydın "Geri al"ı Bugün deposundan, beklentisiyle (kayıt bu arada değiştiyse silmez).
            denetimliGeriAl = { g, b -> bugun.geriAl(g, b) },
        )

        /**
         * Spot: Tarihsizler'den tek iş. Bugün'le aynı tek arka iş parçacığı (çekirdeğin sırası tek), aynı saat; kabulü
         * formun düzenleme yolundan yalnız v2 zamanını yazar. Seçim üretimde ağırlıklı rastgele.
         */
        val spot = SpotDeposu(
            yuz = { CekirdekYuzu.Gercek(CekirdekErisimi.al(uygulama)) },
            calistirici = arka,
            anaya = { f -> ana.post(f) },
            saat = saat,
        )

        /**
         * Kulis'in verisi: süreç başına tek gözlem motoru (`Gozlem.motor`). Motor ilk okumada, arka planda kurulur
         * (dizin açar); Kulis açılınca toplar, sonra okur.
         */
        val kulis: KulisKaynagi = GecikmeliKulisKaynagi { MotorKulisKaynagi(Gozlem.motor(uygulama)) }

        /** Ezber'in kapısı (Kulis kartı ve Ezber sayfası; EZBER.md §8). Kurmak dosya açmaz; okumalar arka planda. */
        val ezber: dev.eren.ajanda.ekran.sahne.ezber.EzberKapisi = dev.eren.ajanda.ekran.sahne.ezber.EzberKapisi.android(uygulama)

        /** İzin anının ayara yönlendiren açıklaması (açıksa); `null`: pencere yok. */
        var izinPenceresi by mutableStateOf<IzinKarari.AyaraYonlendir?>(null)

        override fun onCleared() {
            bugun.dur()
            arka.shutdown()
            ekArka.shutdown()
        }
    }

    private lateinit var veri: Veri
    private val ana = Handler(Looper.getMainLooper())
    private var acilacakKayit by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            // Varsayılan perde (androidx.activity): açıkta %90 beyaz, koyuda %50 koyu gri.
            navigationBarStyle = SystemBarStyle.auto(PERDE_ACIK, PERDE_KOYU),
        )
        super.onCreate(savedInstanceState)
        veri = ViewModelProvider(this)[Veri::class.java]
        val ilkAcilis = !veri.bugun.acilisOynadi
        if (savedInstanceState == null) {
            // Açılışta alarmlar yeniden kurdurulur (bildirim kanallarını da kurar); kendi iş parçacığında.
            AlarmYenidenKurma.arkaPlanda(this, YenidenKurmaNedeni.UYGULAMA_ACILDI)
            // Açılışta izin istenmez; izin işaretinin güvenilirliği her istekten önce bir kez okunur (AnaEkran gibi).
            IzinPlani.isaretGuvenilirMi(this)
            bildirimdenGeldiyse(intent)
        }
        // Gönderilemeyenin "Düzelt"i SahneKok'ta Sahne formuna bağlanır.
        val eylemler = BugunEylemleri(eslestir = ::eslestir, hatirlatmaCoz = ::uyariCoz)
        setContent {
            // "Bugün" deponun izlediği gündür (öne gelişte ve dakika sayacında yenilenir): gece arka planda kalıp sabah
            // açılan formda dün "Bugün" görünmez.
            val bugun = sahneBugunu(veri.bugun)
            SahneTema {
                // Kulis'in kapak görselleri ana iş parçacığında değil arka planda çözülür.
                CompositionLocalProvider(
                    LocalKapakArkaPlani provides Dispatchers.Default,
                    dev.eren.ajanda.ekran.sahne.ezber.LocalEzberKapisi provides veri.ezber,
                ) {
                SahneKok(
                    bugun = bugun,
                    bugunDeposu = veri.bugun,
                    formDeposu = veri.form,
                    bugunEylemleri = eylemler,
                    acilis = ilkAcilis,
                    acilacakKayit = acilacakKayit,
                    kayitAcildi = { acilacakKayit = null },
                    onKaydedildi = ::kaydedildi,
                    saat = veri.saat,
                    spotDeposu = veri.spot,
                    kulisKaynagi = veri.kulis,
                    kulisIzni = ::kulisIzni,
                )
                }
                veri.izinPenceresi?.let { k ->
                    IzinPenceresi(k, onAyar = { izinAyariAc(k) }, onVazgec = { izinPenceresiKapat(k) })
                }
            }
        }
    }

    /**
     * Form kaydetti: izin anı ([IzinAni.KAYIT_KAYDEDILDI], `s.hatirlatmaVar`). Hatırlatmasız kayıtta plan hiçbir şey
     * istemez; kayıt anında olgular okunamazsa da hiçbir şey yapılmaz (uyarı şeridi sorunu söylemeyi sürdürür).
     * Kapanmış bir etkinliğe (döndürmeden önce başlayan kaydetme) gelen sonuçta izin istenmez.
     */
    internal fun kaydedildi(s: FormSonucu.Kaydedildi) {
        if (isFinishing || isDestroyed) return
        izinKarari(IzinAni.KAYIT_KAYDEDILDI, s.hatirlatmaVar)
    }

    /**
     * İzin kararı ([IzinPlani]) ve yürütülmesi (`AnaEkran.izinKarari` ile aynı). Döner `false`: olgular okunamadı, hiçbir
     * şey yapılmadı.
     */
    private fun izinKarari(an: IzinAni, hatirlatmaVar: Boolean): Boolean {
        val k = try {
            IzinPlani.karar(IzinPlani.oku(this, an, hatirlatmaVar))
        } catch (_: Exception) {
            return false
        }
        when (k) {
            IzinKarari.Hicbiri -> if (an == IzinAni.UYARIYA_DOKUNULDU) hatirlatmayiOku()
            // İşareti koyar, sonra sistem penceresi; sonuç onRequestPermissionsResult'ta yeniden okunur.
            IzinKarari.BildirimIzniIste -> IzinPlani.bildirimIzniIste(this, ISTEK_IZIN)
            is IzinKarari.AyaraYonlendir -> {
                if (an == IzinAni.KAYIT_KAYDEDILDI && k.sorun == HatirlatmaSorunu.KESIN_ALARM_IZNI_YOK) {
                    IzinPlani.kesinAlarmAciklandi(this)
                }
                veri.izinPenceresi = k
            }
        }
        return true
    }

    /** Pencerenin ayar düğmesi: bir kez (pencere hâlâ bu kararla açıksa) kapatır ve ayar ekranını açar. */
    internal fun izinAyariAc(k: IzinKarari.AyaraYonlendir) {
        if (veri.izinPenceresi !== k) return
        veri.izinPenceresi = null
        ayarAc(k.sorun)
    }

    internal fun izinPenceresiKapat(k: IzinKarari.AyaraYonlendir) {
        if (veri.izinPenceresi === k) veri.izinPenceresi = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bildirimdenGeldiyse(intent)
    }

    override fun onStart() {
        super.onStart()
        veri.bugun.basla()
        hatirlatmayiOku()
        dakikaSayaci.run()
    }

    override fun onStop() {
        ana.removeCallbacks(dakikaSayaci)
        veri.bugun.dur()
        super.onStop()
    }

    /** "Geçti", gün cümlesi ve gün değişimi için dakikada bir yeniden kurar. */
    private val dakikaSayaci = object : Runnable {
        override fun run() {
            veri.bugun.dakika()
            val simdi = System.currentTimeMillis()
            ana.postDelayed(this, 60_000 - simdi % 60_000 + 50)
        }
    }

    private fun bildirimdenGeldiyse(i: Intent?) {
        val id = i?.getStringExtra(Bildirimler.KAYIT_ID) ?: return
        i.removeExtra(Bildirimler.KAYIT_ID)
        acilacakKayit = id
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            ISTEK_ESLESTIRME -> {
                veri.bugun.yenile()
                if (resultCode == RESULT_OK) BaglantiYoneticisi.simdiDene()
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        @Suppress("DEPRECATION")
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == ISTEK_IZIN) hatirlatmayiOku()
    }

    private fun eslestir() {
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(this, EslestirmeEkrani::class.java), ISTEK_ESLESTIRME)
    }

    // Hatırlatma sorunları (eski ana ekranla aynı yol).

    private fun hatirlatmayiOku() {
        val h = try {
            HatirlatmaDurumu.oku(this)
        } catch (_: Exception) {
            null
        }
        veri.bugun.hatirlatmaVer(h)
    }

    internal fun uyariCoz(u: HatirlatmaUyarilari.Uyari) {
        when (u.cozum) {
            // Sistem penceresi mi ayar ekranı mı: IzinPlani (kalıcı reddi ayırt eder; ölü düğme olmaz). Olgular
            // okunamazsa ayar ekranı.
            HatirlatmaUyarilari.Cozum.IZIN_ISTE -> if (!izinKarari(IzinAni.UYARIYA_DOKUNULDU, false)) ayarAc(u.sorun)
            HatirlatmaUyarilari.Cozum.AYARI_AC -> ayarAc(u.sorun)
            HatirlatmaUyarilari.Cozum.GORULDU -> {
                HatirlatmaDurumu.goruldu(this)
                hatirlatmayiOku()
            }
        }
    }

    private fun ayarAc(s: HatirlatmaSorunu) {
        val niyet = HatirlatmaDurumu.cozumNiyeti(this, s)
        try {
            if (niyet != null) startActivity(niyet) else uygulamaAyrintisi()
        } catch (_: ActivityNotFoundException) {
            uygulamaAyrintisi()
        } catch (_: SecurityException) {
            uygulamaAyrintisi()
        }
    }

    /**
     * Kulis'in telefon kullanımı izni (KULIS.md §6 hata "Ayarları aç", halka notunun "İzin ver"i kaynaklar bölümü
     * yokken): özel izindir, "Kullanım erişimi" ayarı açılır (Android 10+ önce doğrudan bu uygulamanın sayfası). Öteki
     * kaynakların izni kaynaklar bölümünün kapısındadır (`kulis/kaynak/AndroidKaynakKapisi`). Dönüşte Kulis kendisi
     * yeniden okur (öne dönüş).
     */
    internal fun kulisIzni(k: Kaynak) {
        if (k != Kaynak.EKRAN) return uygulamaAyrintisi()
        val niyet = Gozlem.izinNiyeti(Kaynak.EKRAN) ?: return
        val dogrudan = Intent(niyet).setData(Uri.fromParts("package", packageName, null))
        val acildi = listOf(dogrudan, niyet).any { n ->
            try {
                startActivity(n)
                true
            } catch (_: ActivityNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
        if (!acildi) uygulamaAyrintisi()
    }

    private fun uygulamaAyrintisi() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } catch (_: Exception) {
            veri.bugun.tostGoster("Ayar ekranı açılamadı.", null, hata = true)
        }
    }

    companion object {
        private const val ISTEK_ESLESTIRME = 42
        private const val ISTEK_IZIN = 43

        /** androidx.activity `EdgeToEdge`'in varsayılan perdeleri (orada `internal`). */
        private val PERDE_ACIK = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        private val PERDE_KOYU = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}

/**
 * Sahne'nin "bugün"ü: Bugün deposunun modelindeki gün ([dev.eren.ajanda.ekran.sahne.veri.BugunModeli.bugun]). Depo onu
 * etkinlik öne gelince ([BugunDeposu.basla]) ve dakikada bir ([BugunDeposu.dakika]) saatten yeniden kurar; gece yarısı
 * geçince ve uygulama sabah öne gelince yeni gün buraya gelir. Yalnız gün değişince okuyanı yeniden çizer (model
 * dakikada bir yenilense de).
 */
@Composable
internal fun sahneBugunu(depo: BugunDeposu): LocalDate {
    val model = depo.model.collectAsState()
    val gun by remember(model) { derivedStateOf { model.value.bugun } }
    return gun
}
