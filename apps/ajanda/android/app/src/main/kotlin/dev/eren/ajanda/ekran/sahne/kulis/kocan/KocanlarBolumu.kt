package dev.eren.ajanda.ekran.sahne.kulis.kocan

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.sayac
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Bölümün test etiketi. */
const val KOCANLAR = "kulis_kocanlar"

/** Yazı ölçeği bundan büyükse koçanlar tek sütun (§12). */
internal const val TEK_SUTUN_OLCEGI = 1.3f

/** Sayma, kâğıt girişi oturup halka süpürülmeye başlayınca başlar (§8.2'de halka 420 ms'de). */
internal const val SAYMA_BASLANGICI_MS = 420L

/** Koçanlar arası sayma kademesi (§8.2). */
internal const val SAYMA_KADEMESI_MS = 60L

/** Koçanların el ile yapıştırılmış eğikliği (derece; sabit, her açılışta aynı). */
private val EGIMLER = floatArrayOf(-0.6f, 0.45f, 0.35f, -0.5f, 0.25f)

/**
 * Koçanlar (KULIS.md §5.5): günün dört sayısı, 2 × 2 bilet koçanı (10 dp ara; 390 dp ekranda 154 × 104 dp). Yazı
 * ölçeği ≥ 1.3'te tek sütun (358 × en az 96 dp; §12). Bir satırdaki iki koçan aynı boydadır; içerik alta yaslı.
 *
 * Giriş hareketi oynuyorsa ([KulisYuvaBaglami.girisOynasin]) bölüm ilk kez görünür olunca sayılar 0'dan sayar
 * (`sayac` 700 ms, koçanlar arası 60 ms; §8.2), farklar sayacın sonunda belirir; öteki sayfalarda, ikinci açılışta ve
 * hareketi azaltta her şey son hâlinde (§9). Koçan başına dokunma, çevirme ve TalkBack: [Kocan].
 *
 * Bölüm başlığı yok (§5.1 çizimi ve §10.9 metin listesi koçanlara başlık vermez). Dört değer de bilinmiyor ve hiçbir
 * kaynak izin beklemiyorsa (ör. veri öncesi bir gün) hiçbir şey çizmez.
 */
@Composable
fun KocanlarBolumu(baglam: KulisYuvaBaglami) {
    val modeller = remember(baglam.gun, baglam.sayfalar) { KocanHesap.kocanlar(baglam.gun, baglam.sayfalar) }
    if (modeller.all { it.deger == null && it.eksik == null }) return

    val hareket = Sahne.hareket
    val saysin = baglam.girisOynasin && hareket.uzamsal
    val sayaclar = remember(baglam.gun.tarih) { List(modeller.size) { Animatable(if (saysin) 0f else 1f) } }
    var gorundu by remember(baglam.gun.tarih) { mutableStateOf(false) }
    val girisSaati by rememberUpdatedState(baglam.girisSaati)
    val kaynaklaraGit by rememberUpdatedState(baglam.kaynaklaraGit)

    LaunchedEffect(baglam.gun.tarih, saysin) {
        if (!saysin) {
            sayaclar.forEach { it.snapTo(1f) }
            return@LaunchedEffect
        }
        if (sayaclar.all { it.value >= 1f }) return@LaunchedEffect
        snapshotFlow { gorundu }.first { it }
        while (girisSaati() < SAYMA_BASLANGICI_MS) withFrameMillis { }
        coroutineScope {
            sayaclar.forEachIndexed { i, a ->
                launch {
                    delay(SAYMA_KADEMESI_MS * i)
                    a.animateTo(1f, hareket.sayac())
                }
            }
        }
    }

    val yogunluk = LocalDensity.current
    val tekSutun = yogunluk.fontScale >= TEK_SUTUN_OLCEGI
    val gorunurEsik = with(yogunluk) { 96.dp.toPx() }

    @Composable
    fun KocanYeri(i: Int, modifier: Modifier) = Kocan(
        model = modeller[i],
        ilerleme = { sayaclar[i].value },
        egim = EGIMLER[i],
        enAzYukseklik = if (tekSutun) 96.dp else 104.dp,
        kaynaklaraGit = { kaynaklaraGit() },
        modifier = modifier,
    )

    Column(
        Modifier
            .fillMaxWidth()
            .testTag(KOCANLAR)
            .onGloballyPositioned { c ->
                if (!gorundu) {
                    val b = c.boundsInWindow()
                    if (b.width > 0f && b.height >= minOf(c.size.height * 0.35f, gorunurEsik)) gorundu = true
                }
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (tekSutun) {
            modeller.indices.forEach { KocanYeri(it, Modifier.fillMaxWidth()) }
        } else {
            modeller.indices.chunked(2).forEach { satir ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    satir.forEach { KocanYeri(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}
