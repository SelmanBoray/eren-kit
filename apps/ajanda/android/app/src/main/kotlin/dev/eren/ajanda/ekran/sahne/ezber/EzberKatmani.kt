package dev.eren.ajanda.ekran.sahne.ezber

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.core.view.WindowCompat
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.kulis.KulisUstBaglami
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/** [KulisUstBaglami.acikKatman] anahtarı: Kulis kartı `katmanAc(EZBER_KATMANI)` der. */
const val EZBER_KATMANI = "ezber"
const val EZBER_KATMANI_ETIKETI = "ezber_katmani"

/**
 * Kulis'in üst katmanı olarak Ezber sayfası (EZBER.md §8.1–§8.2). [LocalEzberKapisi] yoksa ya da katman kapalıysa
 * hiçbir şey çizmez. Geri tuşunu Kulis'in iskeleti karşılar ([KulisUstBaglami.katmanKapat]); açıkken alttaki Kulis
 * ekran okuyucudan gizlidir (iskeletin işi).
 */
@Composable
fun EzberKatmani(ust: KulisUstBaglami) {
    val kapi = LocalEzberKapisi.current ?: return
    EzberKatmanCizimi(
        kapi = kapi,
        acik = ust.acikKatman == EZBER_KATMANI,
        onKapat = ust.katmanKapat,
        kaynaklar = ust.sayfalar.kaynaklar,
        onKaynaklar = ust.kaynaklaraGit,
    )
}

/**
 * Katmanın kendisi. Giriş Kulis'in kendi girişiyle aynı (KULIS.md §8.2): kâğıt alttan, −2°'den düzelerek gelir
 * (`kagit` yayı; pivot alt orta), altına %35 karartma düşer; kapanışta `kapanis` 380 ile aşağı kayar. "Hareketi
 * azalt"ta yalnız solma. Açıldıkça yeni bir denetleyici kurulur: önce eldeki çizilir, hesap arkada sürer.
 *
 * Durum çubuğu simgeleri açıkken kâğıda göre (açık temada koyu), kapanınca önceki hâline döner.
 */
@Composable
fun EzberKatmanCizimi(
    kapi: EzberKapisi,
    acik: Boolean,
    onKapat: () -> Unit,
    modifier: Modifier = Modifier,
    kaynaklar: KulisKaynaklari? = null,
    onKaynaklar: (() -> Unit)? = null,
    yuvalar: EzberSayfaYuvalari = EzberSayfaYuvalari(),
) {
    val hareket = Sahne.hareket
    val ilerleme = remember { Animatable(0f) }
    var cizili by remember { mutableStateOf(false) }
    val kapat by rememberUpdatedState(onKapat)
    LaunchedEffect(acik) {
        if (acik) {
            cizili = true
            ilerleme.animateTo(1f, if (hareket.uzamsal) hareket.kagit() else hareket.solma())
        } else if (cizili) {
            ilerleme.animateTo(0f, if (hareket.uzamsal) hareket.kapanis() else hareket.solma())
            cizili = false
        }
    }
    if (!acik && !cizili) return

    val kapsam = rememberCoroutineScope()
    val d = remember(kapi) { EzberDenetleyici(kapi, kapsam) }
    LaunchedEffect(d) { d.ac() }
    // Plan fişleri (Z5): kapı fiş veriyorsa ve çağıran kendi fiş yuvasını vermediyse.
    val fd = kapi.fisler?.let { fk -> remember(kapi) { PlanFisDenetleyici(fk, kapi.okumaBaglami, kapsam, d.tost) } }
    if (fd != null) LaunchedEffect(fd) { fd.oku() }
    // Kendiliğinden ekleme (Z7): "Son eklenenler", anahtar ve geri almanın sorusu. Durum okunurken eski servisin retleri
    // fişe döner: fişler ardından yeniden okunur. Fiş "Ekle"si ölçümü ilerletir: bölüm yeniden okunur.
    val od = kapi.otomatik?.let { ok -> remember(kapi) { OtomatikDenetleyici(ok, kapi.okumaBaglami, kapsam, d.tost) } }
    if (od != null) {
        LaunchedEffect(od) {
            fd?.degisti = od::tazele
            od.yukle()
            fd?.oku()
        }
    }
    // Ölçüm satırı otomatik bölüm varken onun altında (EZBER.md §8.4), yoksa fişlerin altında.
    val olcumFiste = od == null
    // Fiş de ölçüm satırı da yoksa yuva boş kalır: boş bölümün yeri (40 dp) de çizilmez (EZBER.md §8.2).
    var yuva = if (fd != null && yuvalar.fisler == null && planFisleriGorunur(fd.fisler, fd.olcum, olcumFiste)) {
        yuvalar.copy(fisler = { PlanFisleriBolumu(fd, olcumFiste) })
    } else {
        yuvalar
    }
    if (od != null && yuva.sonEklenenler == null && sonEklenenlerGorunur(od.eklenenler, od.durum, od.duyuru)) {
        yuva = yuva.copy(sonEklenenler = { SonEklenenlerBolumu(od) })
    }
    if (od != null && yuva.ayarlar == null && od.durum != null) {
        yuva = yuva.copy(ayarlar = { OtomatikAnahtarSatiri(od) })
    }
    DurumCubugu(acik)

    Box(
        modifier
            .fillMaxSize()
            .testTag(EZBER_KATMANI_ETIKETI)
            .drawBehind { drawRect(Color.Black, alpha = 0.35f * ilerleme.value.coerceIn(0f, 1f)) }
            .then(
                if (acik) {
                    Modifier.semantics {
                        paneTitle = EzberMetni.BASLIK
                        isTraversalGroup = true
                        dismiss(EzberMetni.KULISE_DON) {
                            kapat()
                            true
                        }
                    }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
    ) {
        EzberSayfasi(
            hal = d.hal,
            simdi = kapi.saat(),
            onKapat = { if (acik) kapat() },
            modifier = Modifier.graphicsLayer {
                val p = ilerleme.value
                if (hareket.uzamsal) {
                    translationY = (1f - p) * size.height
                    rotationZ = -2f * (1f - p)
                    transformOrigin = TransformOrigin(0.5f, 1f)
                } else {
                    alpha = p.coerceIn(0f, 1f)
                }
            },
            eylemler = d,
            kaynaklar = kaynaklar,
            silindi = d.silindi,
            onKaynaklar = onKaynaklar,
            tost = d.tost,
            yuvalar = yuva,
        )
    }
    if (acik) {
        EzberPenceresiniCiz(d)
        if (od != null) OtomatikSoruPenceresi(od)
    }
}

/** Açıkken durum çubuğu simgeleri kâğıda göre; kapanınca (ya da katman giderken) önceki hâl. */
@Composable
private fun DurumCubugu(acik: Boolean) {
    if (LocalInspectionMode.current) return
    val view = LocalView.current
    val pencere = (view.context as? Activity)?.window ?: return
    val koyu = Sahne.defter.koyu
    DisposableEffect(acik, koyu) {
        if (!acik) return@DisposableEffect onDispose {}
        val k = WindowCompat.getInsetsController(pencere, view)
        val onceki = k.isAppearanceLightStatusBars
        k.isAppearanceLightStatusBars = !koyu
        onDispose { k.isAppearanceLightStatusBars = onceki }
    }
}
