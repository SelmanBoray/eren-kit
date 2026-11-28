package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Şeritte bir iş: saati ve levhasının rengi. [bitti] ise soluk durur. */
@Immutable
data class SeritNoktasi(val saat: LocalTime, val renk: LevhaRengi, val bitti: Boolean = false)

/**
 * Bugünün kayıtlarından şeridin noktaları: zaman satırı saatle başlayanlar ("14:45", "13:00–21:00 @ İş yeri").
 * Saatsizler ve gün bölümlüler ("Akşam") şeritte yer almaz; taslaklar da (henüz günün parçası değil).
 */
fun seritNoktalari(kayitlar: List<BugunKaydi>): List<SeritNoktasi> = kayitlar.mapNotNull { k ->
    if (k.hal == LevhaHali.TASLAK || k.iptal) return@mapNotNull null
    val m = SAAT_DESENI.find(k.zaman ?: return@mapNotNull null) ?: return@mapNotNull null
    val s = m.groupValues[1].toInt()
    val d = m.groupValues[2].toInt()
    if (s > 23 || d > 59) return@mapNotNull null
    SeritNoktasi(LocalTime.of(s, d), k.renk, bitti = k.hal == LevhaHali.BITTI)
}

private val SAAT_DESENI = Regex("^\\s*(\\d{1,2}):(\\d{2})")

/**
 * Günün şeridi: gece yarısından gece yarısına bugünün göğü, uygulamanın levha renkleriyle boyanmış bir hap.
 * Gün doğumu ve batımı renklerin döndüğü yerdedir (mevsimle kayar). "Şimdi" şeridin üstünde bir ışıktır:
 * gündüz güneş (vurgu sarısı, alçaldıkça turuncu), ufukta yarı batmış güneş, gece hilal. Günün saatli
 * işleri levha renklerinde küçük noktalar olarak durur, saati geçenler solar. Üstünde anın adı ve cümlesi:
 * "Altın saat · Güneş 16:52'de batıyor."
 *
 * - [acilis]: ilk çizimde güneş gece yarısından şimdiye yayla akar (gün buraya kadar böyle geldi).
 *   Hareket azaltılmışsa doğrudan yerindedir.
 * - TalkBack tek düğüm okur: [Isik.okunus] ("Gün ışığı: Altın saat. Güneş 16:52'de batıyor.").
 * - [son]: şeridin altında, gece yarısı ucuna (sağa) yaslanan küçük öğe: Bugün'de akşamın "Günü kapat" daveti (ışık
 *   batınca perde gelir; günün bittiği uçta). Anın satırını daraltmaz; okunuş yazı ve şeritte kalır, öğe kendi
 *   düğümüdür. `null` iken şerit eskisinin aynısıdır.
 * - [isik] nötrse hiçbir şey çizmez, yer kaplamaz.
 */
@Composable
fun GunSeridi(
    isik: Isik,
    modifier: Modifier = Modifier,
    noktalar: List<SeritNoktasi> = emptyList(),
    acilis: Boolean = false,
    son: (@Composable () -> Unit)? = null,
) {
    if (isik.notr) return
    val renkler = Sahne.renk
    val hareket = Sahne.hareket
    val akis = remember { Animatable(if (acilis && hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(hareket.azalt) {
        if (hareket.azalt) {
            akis.snapTo(1f)
        } else if (akis.value < 1f) {
            delay(AKIS_GECIKMESI_MS)
            akis.animateTo(1f, hareket.oturma())
        }
    }
    val gunes = remember(isik) { IsikPaleti.gunes(isik.yukseklik) }
    val parilti = remember(isik) { IsikPaleti.parilti(isik) }
    val serit = remember(isik) { isik.seritRenkleri }
    val simdi = isik.an?.toLocalTime()
    val baslik = buildAnnotatedString {
        withStyle(SpanStyle(color = renkler.murekkep, fontWeight = FontWeight.SemiBold)) { append(isik.ani.ad) }
        withStyle(SpanStyle(color = renkler.soluk)) {
            append("  ·  ")
            append(isik.ayrinti)
        }
    }
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = isik.okunus }) {
            BasicText(baslik, style = Sahne.yazi.etiket)
            Spacer(Modifier.height(4.dp))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(SERIT_KUTUSU)
                    .drawBehind {
                        val kR = KURS_YARICAPI.toPx()
                        val halka = HALKA.toPx()
                        val sol = kR + halka
                        val sag = size.width - sol
                        fun x(k: Float) = sol + (sag - sol) * k.coerceIn(0f, 1f)
                        val y = size.height / 2f
                        val sh = SERIT_KALINLIGI.toPx()
                        val ust = Offset(0f, y - sh / 2f)
                        val boy = Size(size.width, sh)
                        val kose = CornerRadius(sh / 2f)
    
                        if (serit.size >= 2) {
                            drawRoundRect(Brush.horizontalGradient(serit, startX = sol, endX = sag), ust, boy, kose)
                        }
                        // Koyu temada gecenin laciverti zeminden zor seçilir (SAHNE.md §10.1, gece levhası gibi): 1 dp çizgi.
                        if (renkler.koyu) {
                            val k = 1.dp.toPx()
                            drawRoundRect(
                                renkler.cizgi, Offset(k / 2f, ust.y + k / 2f), Size(size.width - k, sh - k),
                                CornerRadius((sh - k) / 2f), style = Stroke(k),
                            )
                        }
                        val sx = x(isik.gunKesri * akis.value)
    
                        // Günün saatli işleri.
                        val ic = NOKTA.toPx()
                        for (n in noktalar) {
                            val nx = x(n.saat.toSecondOfDay() / 86_400f)
                            val gecti = n.bitti || (simdi != null && n.saat < simdi)
                            drawCircle(renkler.zemin, ic + 1.5.dp.toPx(), Offset(nx, y))
                            drawCircle(n.renk.takim(renkler.koyu).zemin.copy(alpha = if (gecti) 0.45f else 1f), ic, Offset(nx, y))
                        }
    
                        // Şimdi: ışığın kendisi.
                        val m = Offset(sx, y)
                        val isin = PARILTI.toPx()
                        drawCircle(
                            Brush.radialGradient(
                                0f to parilti.copy(alpha = 0.55f),
                                0.5f to parilti.copy(alpha = 0.18f),
                                1f to parilti.copy(alpha = 0f),
                                center = m, radius = isin,
                            ),
                            radius = isin, center = m,
                        )
                        drawCircle(renkler.zemin, kR + halka, m)
                        kurs(isik.kurs, m, kR, gunes)
                    },
            )
        }
        // Şeridin gece yarısı ucunun altında: günün kapandığı yer.
        if (son != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { son() }
        }
    }
}

/** Şimdinin işareti: güneş, yarı batmış güneş ya da hilal. */
private fun DrawScope.kurs(k: Isik.Kurs, m: Offset, r: Float, gunes: androidx.compose.ui.graphics.Color) {
    when (k) {
        Isik.Kurs.GUNES -> drawCircle(gunes, r, m)
        Isik.Kurs.YARIM -> {
            drawCircle(gunes, r, m)
            clipRect(top = m.y) { drawCircle(IsikPaleti.AY_ZEMINI, r, m) }
        }
        Isik.Kurs.AY -> {
            drawCircle(IsikPaleti.AY_ZEMINI, r, m)
            val ay = Path().apply { addOval(androidx.compose.ui.geometry.Rect(m, r * 0.62f)) }
            val golge = Path().apply {
                addOval(androidx.compose.ui.geometry.Rect(Offset(m.x + r * 0.34f, m.y - r * 0.22f), r * 0.56f))
            }
            drawPath(Path.combine(PathOperation.Difference, ay, golge), IsikPaleti.AY)
        }
    }
}

private val SERIT_KUTUSU = 34.dp
private val SERIT_KALINLIGI = 12.dp
private val KURS_YARICAPI = 11.dp
private val HALKA = 2.5.dp
private val NOKTA = 3.5.dp
private val PARILTI = 30.dp
private const val AKIS_GECIKMESI_MS = 160L
