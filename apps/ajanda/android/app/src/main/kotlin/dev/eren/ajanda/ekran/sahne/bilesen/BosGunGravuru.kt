package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kulis.KapakBellegi
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.LocalKapakArkaPlani
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.withContext

/**
 * Boş günün resmi (KULIS.md §14.5): Bugün'de açık iş kalmadığında (gün boşken ve "Bugünlük bu kadar." durumunda)
 * vektör çizim yerine gerçek bir gravür. Degas'nın *On Stage I*'i (§11 G3; orkestra çukurundan görülen sahne) kâğıt
 * kartta, duvara iliştirilmiş bir baskı gibi hafif eğik ([EGIM]); altında, duvarda, Besley İtalik ile [soz].
 *
 * - Gravür ikili tondadır ([gravurSuzgeci]: siyah mürekkep, beyaz kâğıt kart); koyu temada negatife dönmez, parlaklığı
 *   iner (Kulis'teki kural: lamba altındaki kâğıt). Kart Kulis'in kâğıt kartıdır ([KagitKart]: 4 dp köşe, doku, gölge).
 * - Baskı kırpılmaz (kart da 4:5); çevresinde [PAY] kadar kâğıt payı kalır.
 * - Görsel Kulis'in kapak belleğinden gelir ([KapakBellegi]; çarşamba günü Kulis'in kapağı da aynı görseldir): uygulamada
 *   arka planda bir kez çözülür, satır kaydırılıp geri gelince yeniden çözülmez; çözülene dek kart boş kâğıttır, görsel
 *   kısa bir solmayla belirir. Önizleme ve testte ([LocalKapakArkaPlani] yok) yerinde çözülür.
 * - Süstür: gravürün TalkBack karşılığı yok; [soz] okunur. Ne yapılacağını gün cümlesinin alt satırı zaten söyler.
 */
@Composable
fun BosGunGravuru(modifier: Modifier = Modifier, soz: String = BOS_GUN_SOZU) {
    Column(
        modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // İş kartıyla aynı kâğıt: koyu temada kenar olmadan sayfadan ayrılmıyor (DEFTER.md §3.3 kart kenarı).
        KagitKart(Modifier.width(KART_ENI).testTag(BOS_GUN_KARTI), egim = EGIM, kenar = kartKenari()) {
            BosGunBaskisi(Modifier.padding(PAY).fillMaxWidth().aspectRatio(4f / 5f))
        }
        Metin(
            soz,
            Modifier.padding(top = 18.dp, start = 8.dp, end = 8.dp),
            stil = bosGunSozuStili(),
            renk = Sahne.defter.murekkep,
        )
    }
}

/**
 * Gravürün kendisi: ikili ton, odağına göre hizalı (kart 4:5 olduğundan kırpılmaz). Takvim'in boş günü de küçük kartında
 * bunu kullanır (DEFTER.md §6.13, "G3 paylaşılır").
 */
@Composable
internal fun BosGunBaskisi(modifier: Modifier) {
    val id = KulisGorselleri.kapak(BOS_GUN_KAPAGI)
    val odak = KulisGorselleri.kapakOdagi(BOS_GUN_KAPAGI)
    val parlaklik = Sahne.defter.gravurParlakligi
    val suzgec = remember(parlaklik) { gravurSuzgeci(parlaklik) }
    val arkaPlan = LocalKapakArkaPlani.current
    val kaynaklar = LocalContext.current.resources
    val hazir = remember(id, arkaPlan) { if (arkaPlan == null) null else KapakBellegi.bul(id) }
    val gorsel: ImageBitmap? = when {
        arkaPlan == null -> ImageBitmap.imageResource(id)
        hazir != null -> hazir
        else -> produceState<ImageBitmap?>(null, id, arkaPlan) { value = withContext(arkaPlan) { KapakBellegi.coz(kaynaklar, id) } }.value
    }
    // Baştan hazırsa hemen; sonradan geldiyse solarak.
    val belirme = remember(id) { Animatable(if (hazir != null || arkaPlan == null) 1f else 0f) }
    val solma = Sahne.hareket.solma<Float>(180)
    LaunchedEffect(gorsel != null) { if (gorsel != null && belirme.value < 1f) belirme.animateTo(1f, solma) }
    if (gorsel == null) {
        Box(modifier)
        return
    }
    Image(
        bitmap = gorsel,
        contentDescription = null,
        modifier = modifier.graphicsLayer { alpha = belirme.value },
        contentScale = ContentScale.Crop,
        alignment = BiasAlignment(odak.x * 2f - 1f, odak.y * 2f - 1f),
        colorFilter = suzgec,
    )
}

/**
 * Sözün stili: Besley İtalik 600, 19 / 1.25, ortalı. Hemen üstündeki gün cümlesi kalın düz Besley'dir; baskının altındaki
 * söz ikinci bir başlık gibi değil, baskı altı yazısı gibi okunsun diye italik (Kulis'in `hikayeVurgu` kesimi).
 */
@Composable
@ReadOnlyComposable
private fun bosGunSozuStili(): TextStyle =
    Sahne.kulisYazi.hikayeVurgu.copy(fontSize = 19.sp, lineHeight = 1.25.em, textAlign = TextAlign.Center, lineBreak = LineBreak.Heading)

/** Boş günün sözü (KULIS.md §14.5). */
const val BOS_GUN_SOZU = "Sahne bugün senin."

/** Kartın test etiketi. */
const val BOS_GUN_KARTI = "bos_gun_karti"

/** §11 G3: Degas, *On Stage I* (`kulis_kapak_3`). */
private const val BOS_GUN_KAPAGI = 3

/** Kartın eni; baskı 4:5 olduğundan kart yaklaşık 200 × 246 dp. */
private val KART_ENI = 200.dp

/** Baskının çevresindeki kâğıt payı. */
private val PAY = 9.dp

/** Kartın eğimi (derece); §14.5. */
private const val EGIM = -1.5f
