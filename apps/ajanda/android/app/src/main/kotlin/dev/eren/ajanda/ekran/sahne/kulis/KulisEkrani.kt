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
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.Dispatchers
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
) {
    var deneme by remember { mutableIntStateOf(0) }
    var hal by remember { mutableStateOf<KulisHali>(KulisHali.Yukleniyor) }
    LaunchedEffect(kaynak, deneme) {
        if (kaynak == null) return@LaunchedEffect
        if (deneme > 0) hal = KulisHali.Yukleniyor
        hal = withContext(arkaPlan) { KulisEsleyici.yukle(kaynak) }
    }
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
    )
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
            when (hal) {
                KulisHali.Yukleniyor -> TekSayfa(gun ?: bugun, bugun, onKapat, saat = { saat.value }, onKagitta = { kagitta = it }) {
                    YukleniyorNotu()
                }
                is KulisHali.Hata -> TekSayfa(gun ?: bugun, bugun, onKapat, saat = { saat.value }, onKagitta = { kagitta = it }) {
                    HataIcerigi(hal.tur, onYenidenDene, onIzinIste)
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
                    )
                }
            }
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
