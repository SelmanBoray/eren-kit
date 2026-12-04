package dev.eren.ajanda.ekran.sahne.kulis

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import dev.eren.ajanda.ekran.sahne.gezinme.LocalHedefKapsami
import dev.eren.ajanda.ekran.sahne.kagit.KagitEtkilesimi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.gozlem.Kaynak
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.KaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.LocalKaynakKapisi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.rememberAndroidKaynakKapisi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext

/**
 * Kulis (KULIS.md): Sahne'nin arkası, günün gerçeği. Bir sekme değil, katmandır (`Hedef.Kulis`). Veriyi [kaynak]'tan
 * arka planda ([arkaPlan]) okur; `null` iken "Yükleniyor"da kalır (bağlanmamış uygulama).
 *
 * - [bugun]: verisi gelmeden çizilen kapak ve tarih için (Sahne'nin günü).
 * - [gun]: açılacak gün (`null`: bugün; verisi olmayan gün bugüne düşer).
 * - [yuvalar]: bölümler; varsayılan uygulamanınkiler ([varsayilanKulisYuvalari]).
 * - [onIzinIste]: izin kaynaklı hatada "Ayarları aç" (bağlanınca kullanım erişimi ayarları); `null`: düğme yok.
 * - [girisHareketi]: §8.2'nin yazılış ve süpürmesi oynasın mı; `null`: oturumun ilk açılışıysa (10 dk) oynar.
 *   "Hareketi azalt"ta hiç oynamaz.
 * - [ipucu]: halkanın okuma alanında ipucu; `null`: ilk üç oturumda ([KulisAcilisi.ipucu]).
 * - [acilisDefteri]: açılışları sayan defter (uygulamada kalıcı).
 * - [izinIste]: telefon kullanımı iznini ister (etkinliğin işi: kullanım erişimi ayarı); hata ekranının "Ayarları
 *   aç"ı ([onIzinIste] yoksa) ve kaynaklar bölümü bağlı değilken halka notunun "İzin ver"i.
 *
 * Açılış: önce eldeki veri okunur ve gösterilir ([KulisEsleyici.oku]), sonra yeni işaretler toplanıp sayfa sessizce
 * tazelenir ([KulisEsleyici.yukle]); kullanıcı toplamanın bitmesini beklemez.
 *
 * Tazeleme: öndeyken dakika sınırlarında bugünün sayfası yeniden okunur ([KulisTazeleme.bugunu]). Bütün Kulis'in
 * sessizce yeniden okunması ([KulisTazeleme.sessiz]) tek yoldan geçer: öne her dönüşte ve kaynaklar bölümünün
 * kapısı ([LocalKaynakKapisi], uygulamada [rememberAndroidKaynakKapisi]) `kulisiYenile` dediğinde; yakın istekler
 * birleşir.
 */
@Composable
fun KulisEkrani(
    kaynak: KulisKaynagi?,
    bugun: LocalDate,
    onKapat: () -> Unit,
    modifier: Modifier = Modifier,
    gun: LocalDate? = null,
    yuvalar: KulisYuvalari = varsayilanKulisYuvalari(),
    onIzinIste: (() -> Unit)? = null,
    girisHareketi: Boolean? = null,
    ipucu: Boolean? = null,
    acilisDefteri: KulisAcilisDefteri = rememberKulisAcilisDefteri(),
    arkaPlan: CoroutineContext = Dispatchers.Default,
    izinIste: ((Kaynak) -> Unit)? = null,
) {
    var deneme by remember { mutableIntStateOf(0) }
    var hal by remember { mutableStateOf<KulisHali>(KulisHali.Yukleniyor) }
    val yasam = LocalLifecycleOwner.current.lifecycle
    // Tek yenileme yolu: öne dönüş ve kaynaklar bölümünün kapısı ([KaynakKapisi.kulisiYenile]) buraya istek bırakır;
    // art arda gelenler birleşir (yakın zamanda gelen ikinci istek ayrı okuma doğurmaz).
    val istekler = remember { Channel<Unit>(Channel.CONFLATED) }
    val disKapi = LocalKaynakKapisi.current
    val kapi: KaynakKapisi = if (disKapi != null) {
        remember(disKapi, istekler) { YenileyenKapi(disKapi) { istekler.trySend(Unit) } }
    } else {
        rememberAndroidKaynakKapisi(kulisiYenile = { istekler.trySend(Unit) })
    }
    // Bilgisayardan yeni kayıt geldi (çekme Kulis açılınca arka planda başlar; çizim onu beklemez): sessizce yeniden oku.
    DisposableEffect(kapi) {
        val birak = kapi.pcDinle { yeni -> if (yeni) istekler.trySend(Unit) }
        onDispose { birak() }
    }
    LaunchedEffect(kaynak, deneme, yasam) {
        if (kaynak == null) return@LaunchedEffect
        if (deneme > 0) hal = KulisHali.Yukleniyor
        // Eldeki veri hemen: açılış toplamayı beklemez (bazı telefonlarda adım sensörü ilk adıma dek susar, toplama
        // saniyeler sürer). Toplama ardından gelir ve sayfayı sessizce tazeler.
        hal = withContext(arkaPlan) { KulisEsleyici.oku(kaynak) }
        istekler.tryReceive()
        val kilit = Mutex()
        coroutineScope {
            launch {
                kilit.withLock { hal = KulisTazeleme.sessiz(hal, withContext(arkaPlan) { KulisEsleyici.yukle(kaynak) }) }
            }
            // Sessiz yeniden okuma: okunan sayfa yerinde kalır, "Yükleniyor"a dönülmez; izin geldiyse halka dolar (§8.3),
            // gittiyse hata görünür.
            launch {
                for (i in istekler) {
                    delay(KulisTazeleme.BIRLESTIRME_MS)
                    istekler.tryReceive()
                    kilit.withLock { hal = KulisTazeleme.sessiz(hal, withContext(arkaPlan) { KulisEsleyici.yukle(kaynak) }) }
                }
            }
            // Öndeyken dakika sınırlarında bugünün sayfası tazelenir (halka "şimdi"ye kadar dolu kalsın, §8.9); öne her
            // dönüşte (izin ayarından, başka uygulamadan) bütün Kulis yeniden okunur.
            var ilk = true
            yasam.currentStateFlow.map { it.isAtLeast(Lifecycle.State.RESUMED) }.distinctUntilChanged().collectLatest { onde ->
                val donus = !ilk
                ilk = false
                if (!onde) return@collectLatest
                if (donus) istekler.trySend(Unit)
                while (true) {
                    delay(KulisTazeleme.dakikaSinirinaKalan(System.currentTimeMillis()))
                    kilit.withLock {
                        val h = hal as? KulisHali.Hazir
                        if (h != null) hal = withContext(arkaPlan) { KulisTazeleme.bugunu(h, kaynak) }
                    }
                }
            }
        }
    }
    CompositionLocalProvider(LocalKaynakKapisi provides kapi) {
        KulisSahnesi(
        hal = hal,
        bugun = bugun,
        onKapat = onKapat,
        modifier = modifier,
        gun = gun,
        yuvalar = yuvalar,
        onYenidenDene = { deneme++ },
        onIzinIste = onIzinIste,
        girisHareketi = girisHareketi,
        ipucu = ipucu,
        acilisDefteri = acilisDefteri,
        izinIste = izinIste,
        )
    }
}

/** Dışarıdan verilen kapı (test, önizleme); `kulisiYenile`'si Kulis'in yenileme yoluna da gider. */
private class YenileyenKapi(private val ic: KaynakKapisi, private val yenile: () -> Unit) : KaynakKapisi by ic {
    override fun kulisiYenile() {
        ic.kulisiYenile()
        yenile()
    }
}

/**
 * Kulis'in durumsuz çizimi (önizleme ve ekran görüntüleri doğrudan [hal] verir).
 *
 * Giriş (§8.2): gezinme içindeyse kâğıt alttan, −2°'den düzelerek gelir (`kagit` yayı; pivot alt orta), açan ekran
 * 0,94'e çekilir (gezinmenin işi) ve üstüne %35 karartma düşer; kapanışta `kapanis` 380 ms ile aşağı kayar. Bunlar
 * gezinme geçişine bağlıdır: öngörülü geri hareketi parmağı izler. Kapak, başlık ve hikâyenin girişi kendi saatiyle
 * ([GIRIS_SONU_MS]); veri gelince başlar.
 */
@Composable
fun KulisSahnesi(
    hal: KulisHali,
    bugun: LocalDate,
    onKapat: () -> Unit,
    modifier: Modifier = Modifier,
    gun: LocalDate? = null,
    yuvalar: KulisYuvalari = varsayilanKulisYuvalari(),
    onYenidenDene: () -> Unit = {},
    onIzinIste: (() -> Unit)? = null,
    girisHareketi: Boolean? = null,
    ipucu: Boolean? = null,
    acilisDefteri: KulisAcilisDefteri = rememberKulisAcilisDefteri(),
    izinIste: ((Kaynak) -> Unit)? = null,
) {
    val r = Sahne.kulisRenk
    val hareket = Sahne.hareket
    // Açılış bir kez sayılır (ikisi de verilmişse hiç: önizleme ve testler deftere yazmaz).
    val acilis = remember { if (girisHareketi != null && ipucu != null) null else acilisDefteri.acildi() }
    val girisOynasin = (girisHareketi ?: acilis?.girisOynasin ?: true) && hareket.uzamsal
    val ipucuGoster = ipucu ?: acilis?.ipucu ?: false
    val saat = remember { Animatable(if (girisOynasin) 0f else GIRIS_SONU_MS.toFloat()) }
    val hazir = hal is KulisHali.Hazir
    LaunchedEffect(hazir) {
        if (hazir && saat.value < GIRIS_SONU_MS) saat.animateTo(GIRIS_SONU_MS.toFloat(), tween(GIRIS_SONU_MS - saat.value.toInt(), easing = LinearEasing))
    }

    // Gezinmenin giriş/çıkış geçişi (yoksa: önizleme, tek ekran testi) tam açık.
    val gecis = LocalHedefKapsami.current?.transition
    val ilerleme = gecis?.animateFloat(
        transitionSpec = { if (targetState == EnterExitState.Visible) hareket.kagit() else hareket.kapanis() },
        label = "kulis",
    ) { if (it == EnterExitState.Visible) 1f else 0f }

    var kagitta by remember { mutableStateOf(false) }
    SistemCubuguSimgeleri(acik = !(kagitta && !r.koyu))

    Box(
        modifier
            .fillMaxSize()
            .semantics { paneTitle = KulisMetin.KULIS }
            .drawBehind { drawRect(Color.Black, alpha = 0.35f * (ilerleme?.value ?: 1f)) },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = ilerleme?.value ?: 1f
                    if (hareket.uzamsal && p < 1f) {
                        translationY = (1f - p) * size.height
                        rotationZ = -2f * (1f - p)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                }
                .background(r.kagit),
        ) {
            // Kâğıdın dokunma izi (Sahne'ninki değil): Kulis ve üst katmanları (afiş, Ezber) kaydedildikleri gibi basılır.
            KagitEtkilesimi { when (hal) {
                KulisHali.Yukleniyor -> TekSayfa(gun ?: bugun, bugun, onKapat, saat = { saat.value }, onKagitta = { kagitta = it }) {
                    YukleniyorNotu()
                }
                is KulisHali.Hata -> TekSayfa(gun ?: bugun, bugun, onKapat, saat = { saat.value }, onKagitta = { kagitta = it }) {
                    HataIcerigi(hal.tur, onYenidenDene, onIzinIste ?: izinIste?.let { f -> { f(Kaynak.EKRAN) } })
                }
                is KulisHali.Hazir -> CompositionLocalProvider(LocalKulisIpucu provides ipucuGoster) {
                    KulisSayfalariGorunumu(
                        sayfalar = hal.sayfalar,
                        baslangic = gun,
                        yuvalar = yuvalar,
                        onKapat = onKapat,
                        girisOynasin = girisOynasin,
                        saat = { saat.value },
                        onKagitta = { kagitta = it },
                        izinIste = izinIste,
                    )
                }
            } }
        }
    }
}

/** Kulis'in giriş saatinin sonu (ms): tutamak 1320'de, koçanlar ve notlar ardından; bütün giriş bundan kısa. */
const val GIRIS_SONU_MS = 3_000

/** Durum çubuğu simgeleri: kapak üstündeyken açık (beyaz), kâğıda geçince temaya göre (§5.1). */
@Composable
private fun SistemCubuguSimgeleri(acik: Boolean) {
    if (LocalInspectionMode.current) return
    val view = LocalView.current
    val pencere = (view.context as? Activity)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(pencere, view).isAppearanceLightStatusBars = !acik
    }
}

/** Açık katmanı geri tuşu kapatır (gezinmenin geri işleyicisinden sonra kaydolduğu için önce o çalışır). */
@Composable
internal fun KatmanGeriIsleyicisi(acik: Boolean, kapat: () -> Unit) {
    BackHandler(enabled = acik, onBack = kapat)
}
