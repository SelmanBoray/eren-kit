package dev.eren.ajanda.ekran.sahne.bilesen

import android.graphics.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import dev.eren.ajanda.R
import dev.eren.ajanda.ekran.sahne.tema.Sahne

/**
 * Sahne zemininin kâğıt greni (KULIS.md §14.2): galeri duvarı "dokunur", üstündeki her şey (levha, satır, hap, alt
 * çubuk) kendi düz yüzeyini boyadığı için grensiz kalır. Kökte bir kez, zemin renginin hemen üstüne çizilir
 * ([dev.eren.ajanda.ekran.sahne.SahneKok]); katmanlar (ayrıntı, form, Kulis) kendi zeminlerini boyar, onlara geçmez.
 *
 * Belgedeki düz karışım (%50 gri doku, açıkta `Multiply` %4, koyuda `Screen` %5) Sahne'nin zemininde işe yaramıyor:
 * zemin saf beyaz (#FFFFFF) ve neredeyse siyah (#0E0E11); o oranlarda doku ±1 ton oynar (görünmez), görünür kılacak
 * oranda ise bütün duvarı griye çeker ve yüzey rengiyle (#F1F1F3) arasındaki farkı yer. Bu yüzden gren **tek
 * yanlıdır**: dokunun orta grisi "etkisiz"e çekilir ([grenSuzgeci]); açık temada yalnız koyu lifler hafifçe
 * koyulaştırır, koyu temada yalnız açık lifler hafifçe aydınlatır. Duvarın ortalaması yerinde kalır (açıkta ~253/255,
 * koyuda zemin + 1–2 ton), doku okunur.
 *
 * Ölçek: dokunun bir pikseli [GREN_PIKSELI_DP] dp'dir (yoğunluktan bağımsız; 256 piksellik döşeme 192 dp). Piksel
 * pikseline çizilince yüksek yoğunluklu ekranda gren seçilmiyor, 2× ekranda ise sayısal kar gibi duruyordu; hafif
 * büyütülmüş (çift doğrusal süzülmüş) doku kâğıt benekleri gibi okunuyor.
 *
 * Başarım: görsel bileşim başına bir kez çözülür ([imageResource] hatırlar), fırça ve süzgeç hatırlanır; çizim tek
 * dikdörtgendir. Kök kutunun kendi çizimidir: içerik kaydırılırken yeniden çözülen ya da yeniden kurulan bir şey yok.
 *
 * API 26–28'de `BlendMode.Multiply`'ın karşılığı yok (düz üst üste bindirmeye düşer); beyaz zemin üstünde ikisi aynı
 * sonucu verir (süzgeç "etkisiz"i beyaza çektiği için). `Screen` her sürümde var.
 */
@Composable
fun Modifier.sahneGreni(): Modifier {
    val koyu = Sahne.renk.koyu
    val yogunluk = LocalDensity.current.density
    val doku = ImageBitmap.imageResource(R.drawable.kulis_gren)
    val firca = remember(doku, yogunluk) {
        val olcek = yogunluk * GREN_PIKSELI_DP
        val golgelendirici = ImageShader(doku, TileMode.Repeated, TileMode.Repeated)
        golgelendirici.setLocalMatrix(Matrix().apply { setScale(olcek, olcek) })
        ShaderBrush(golgelendirici)
    }
    val suzgec = remember(koyu) { grenSuzgeci(koyu) }
    return drawBehind {
        drawRect(
            firca,
            alpha = if (koyu) GREN_KOYU else GREN_ACIK,
            colorFilter = suzgec,
            blendMode = if (koyu) BlendMode.Screen else BlendMode.Multiply,
        )
    }
}

/** Dokunun bir pikselinin ekrandaki boyu (dp). */
internal const val GREN_PIKSELI_DP = 0.75f

/** Dokunun orta gri çevresindeki oynamasını büyüten kazanç ([grenSuzgeci]). */
internal const val GREN_KAZANCI = 4f

/** Açık temada grenin saydamlığı: en koyu lif zemini en çok ~%7 koyulaştırır, ortalama ~%1. */
internal const val GREN_ACIK = 0.09f

/** Koyu temada grenin saydamlığı (koyu zeminde aynı fark daha çok göze batar; daha az). */
internal const val GREN_KOYU = 0.08f

/**
 * Dokuyu tek yanlı yapar ([GREN_KAZANCI] `k`, doku değeri `s`, orta gri 0.5):
 * - açık tema: `1 − k·(0.5 − s)`, 1'de kırpılır. Orta gri ve açığı beyaz (çarpımda etkisiz), koyusu koyulaştırır.
 * - koyu tema: `k·(s − 0.5)`, 0'da kırpılır. Orta gri ve koyusu siyah (`Screen`'de etkisiz), açığı aydınlatır.
 */
internal fun grenSuzgeci(koyu: Boolean): ColorFilter {
    val k = GREN_KAZANCI
    val kayma = (if (koyu) -0.5f * k else 1f - 0.5f * k) * 255f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                k, 0f, 0f, 0f, kayma,
                0f, k, 0f, 0f, kayma,
                0f, 0f, k, 0f, kayma,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
