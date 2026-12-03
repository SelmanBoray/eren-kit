package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Sağa çekerek tamamlama (SAHNE.md §8.3, Tabela'dan; görünüşü DEFTER.md §7.1): içerik kâğıt gibi 0–150 dp sağa kayar
 * (gölgesi 2 dp artar); arkada [zemin] (`kagit`) üstünde [yazi] (`murekkep`) el çizimi tik eşiğe yaklaştıkça çizilir,
 * yanında "Bitti" (tamamlanmışsa "Geri al"). [zeminli]: içeriğin kendi zemini yoksa (çizgili satır) kayarken altına
 * sayfa rengi serilir ki tik yazının arkasından görünmesin. 84 dp'yi geçip ya da 800 dp/s'den hızlı
 * bırakılırsa [onTamamla] çağrılır. İçerik her durumda yayla yerine döner. Eşik geçildiği anda bir kez
 * hafif titreşim. Dikey kaydırmayla çakışmaz: yatay eşik aşılmadan sürükleme başlamaz.
 *
 * Parmağı doğrudan izlediği için "hareketi azalt"ta da çalışır (§6); yalnız bırakınca dönüş anlıktır.
 * Erişilebilirlik: tek yol değildir; daire ve özel eylem aynı işi yapar (§10.3).
 *
 * [etkin] yanlışsa (kayıt kilitli: tamamlama hareketi sürüyor) yalnız sürükleme kapanır; düzen aynı kalır.
 * İçerik başka bir gruba taşınıp baştan kurulmasın diye: kurulsa içerideki tamamlama dairesi dolumunu ve
 * yaylanmasını yitirir (§5.2) ve çekilmiş içerik yayla dönmek yerine yerine sıçrar.
 *
 * Sistemin geri hareketi: sol kenardan başlayan sürüklemeyi sistem alır (hareketli gezinmede kenar şeridi).
 * Bilerek `Modifier.systemGestureExclusion` kullanılmaz: Android kenar başına yalnız 200 dp dikey
 * dışlamayı dikkate alır; Bugün'ün mozaiği bundan uzun (büyük levha tek başına ≈300 dp), dışlama levhaların
 * bir kısmında işleyip ötekinde işlemezdi. Üstelik ana ekranın sol kenarındaki geri hareketini (uygulamadan
 * çıkış) elinden alırdı. Levha kenardan 16 dp içeride başlar; çekme levhanın her yerinden başlar ve tek
 * yol değildir (daire, TalkBack eylemi).
 */
@Composable
fun SagaCek(
    etkin: Boolean,
    tamam: Boolean,
    sekil: Shape,
    onTamamla: () -> Unit,
    modifier: Modifier = Modifier,
    zemin: Color = Sahne.defter.kagit,
    yazi: Color = Sahne.defter.murekkep,
    zeminli: Boolean = false,
    icerik: @Composable () -> Unit,
) {
    val hareket = Sahne.hareket
    val d = LocalDensity.current
    val enCok = with(d) { 150.dp.toPx() }
    val esik = with(d) { 84.dp.toPx() }
    val hizEsigi = with(d) { 800.dp.toPx() }
    val kayma = remember { Animatable(0f) }
    val kapsam = rememberCoroutineScope()
    val titresim = LocalHapticFeedback.current
    val guncelTamamla = rememberUpdatedState(onTamamla)
    // Sürükleme sürerken kilitlenirse (başka yoldan tamamlandı) yarım kalan kayma yerine döner.
    LaunchedEffect(etkin) {
        if (!etkin && kayma.value != 0f && !kayma.isRunning) kayma.animateTo(0f, hareket.kagitHizli())
    }
    // Sürükleme dış kutuda dinlenir (kaymayan koordinatlar: hız doğru ölçülür), içerik kayar.
    Box(
        modifier
            .pointerInput(etkin) {
                if (!etkin) return@pointerInput
                val izci = VelocityTracker()
                var gecti = false
                // Konum burada eşzamanlı tutulur; Animatable'a yazmak eşyordamla, bir kare geriden gelir.
                var konum = 0f
                detectHorizontalDragGestures(
                    onDragStart = { izci.resetTracking(); gecti = false; konum = kayma.value },
                    onDragEnd = {
                        val hiz = izci.calculateVelocity().x
                        val tetik = konum > esik || hiz > hizEsigi
                        konum = 0f
                        kapsam.launch { kayma.animateTo(0f, hareket.kagitHizli()) }
                        if (tetik) guncelTamamla.value()
                    },
                    onDragCancel = { konum = 0f; kapsam.launch { kayma.animateTo(0f, hareket.kagitHizli()) } },
                ) { degisim, miktar ->
                    izci.addPosition(degisim.uptimeMillis, degisim.position)
                    val yeni = (konum + miktar).coerceIn(0f, enCok)
                    konum = yeni
                    if (!gecti && yeni > esik) {
                        gecti = true
                        titresim.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    } else if (gecti && yeni < esik) {
                        gecti = false
                    }
                    degisim.consume()
                    kapsam.launch { kayma.snapTo(yeni) }
                }
            },
    ) {
        val surukleniyor = kayma.value > 0.5f
        if (surukleniyor) {
            // Kâğıt kayar, arkasında sayfa: tik eşiğe dek el çizimiyle tamamlanır (DEFTER.md §7.1 "sağa çekme").
            val tik = remember { CekmeTiki { (kayma.value / esik).coerceIn(0f, 1f) } }
            Box(
                Modifier
                    .matchParentSize()
                    .clip(sekil)
                    .background(zemin)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier
                        .padding(start = 18.dp)
                        .graphicsLayer { alpha = (kayma.value / esik * 2f).coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ElTiki(yazi, iz = tik, tohum = "cekme")
                    Metin(if (tamam) "Geri al" else "Bitti", stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.Bold), renk = yazi, satirSiniri = 1)
                }
            }
        }
        val golge = Sahne.defter.golge
        val kaldirma = with(d) { 2.dp.toPx() }
        Box(
            Modifier
                .offset { IntOffset(kayma.value.roundToInt(), 0) }
                // Kayan kâğıt kalkar: kartın 2 dp gölgesine 2 dp daha (2 → 4 dp).
                .graphicsLayer {
                    shadowElevation = (kayma.value / esik).coerceIn(0f, 1f) * kaldirma
                    shape = sekil
                    ambientShadowColor = golge
                    spotShadowColor = golge
                }
                .then(if (zeminli && surukleniyor) Modifier.background(zemin, sekil) else Modifier),
        ) { icerik() }
    }
}

/** Çekmenin tiki: çizilmiş oranı parmağın eşiğe yakınlığıdır (çizim evresinde okunur). */
private class CekmeTiki(private val oran: () -> Float) : KalemIzi {
    override val ilerleme: Float get() = oran()
    override val saydamlik: Float get() = 1f
}
