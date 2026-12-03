package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.Gravur
import dev.eren.ajanda.ekran.sahne.bilesen.elTikiYolu
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Şeritte bir iş: saati. [bitti] ise çentik yerine kurşun el tiki. */
@Immutable
data class SeritNoktasi(val saat: LocalTime, val bitti: Boolean = false)

/**
 * Bugünün kayıtlarından şeridin çentikleri: zaman satırı saatle başlayanlar ("14:45", "13:00–21:00 @ İş yeri").
 * Saatsizler ve gün bölümlüler ("Akşam") şeritte yer almaz; taslaklar da (henüz günün parçası değil).
 */
fun seritNoktalari(kayitlar: List<BugunKaydi>): List<SeritNoktasi> = kayitlar.mapNotNull { k ->
    if (k.hal == LevhaHali.TASLAK || k.iptal) return@mapNotNull null
    val m = SAAT_DESENI.find(k.zaman ?: return@mapNotNull null) ?: return@mapNotNull null
    val s = m.groupValues[1].toInt()
    val d = m.groupValues[2].toInt()
    if (s > 23 || d > 59) return@mapNotNull null
    SeritNoktasi(LocalTime.of(s, d), bitti = k.hal == LevhaHali.BITTI)
}

private val SAAT_DESENI = Regex("^\\s*(\\d{1,2}):(\\d{2})")

/**
 * Günün şeridi (DEFTER.md §6.2): sayfanın üst kenarındaki **saat cetveli** ve solunda **gök madalyonu**.
 *
 * - Madalyon: 40 dp yuvarlak, Kulis halkasının gök gravürü ([KulisGorselleri.gok], saatin dilimine göre: sabah,
 *   öğle, akşam, gece), ikili ton, 1 px `kursun` çerçeve. Dilim değişince 600 ms solma; hareket azaltılmışsa anında.
 * - Cetvel: gece yarısından gece yarısına 2 dp `kursun` çizgi; her 3 saatte 1 × 6 dp `kursun` çentik, altında `kucuk`
 *   saat ("03" … "21"; büyük yazıda yalnız "06", "12", "18"); gün doğumu ve batımı 8 dp `kursun` halka; günün saatli
 *   açık işleri `maviKalem` [dev.eren.ajanda.ekran.sahne.bilesen.Centik] (1.5 × 10 dp), biten işler çizginin üstüne oturan
 *   `kursun` 10 dp el tiki (Takvim'in biten işareti; renk olmadan da ayrılır, §10.4); **şimdi**
 *   `murekkep` dolu 10 dp daire.
 * - Üstünde anın adı (`murekkep`) ve cümlesi (`kursun`): "Altın saat · Güneş 16:52'de batıyor." Metin değişmedi.
 * - [acilis]: ilk çizimde "şimdi" gece yarısından yerine yayla akar. Hareket azaltılmışsa doğrudan yerindedir.
 * - TalkBack tek düğüm okur: [Isik.okunus]; madalyon dekoratiftir.
 * - [son]: şeridin altında sağa yaslanan öğe (Bugün'de akşamın "Günü kapat" daveti); kendi düğümüdür.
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
    val d = Sahne.defter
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
    val baslik = buildAnnotatedString {
        withStyle(SpanStyle(color = d.murekkep, fontWeight = FontWeight.SemiBold)) { append(isik.ani.ad) }
        withStyle(SpanStyle(color = d.kursun)) {
            append("  ·  ")
            append(isik.ayrinti)
        }
    }
    val olcer = rememberTextMeasurer()
    val etiketStili = Sahne.yazi.kucuk.copy(color = d.kursun)
    val yogunluk = LocalDensity.current
    val seyrek = yogunluk.fontScale >= 1.5f
    val saatler = if (seyrek) SEYREK_SAATLER else SAATLER
    val etiketler = remember(olcer, etiketStili, saatler) {
        saatler.map { it to olcer.measure("%02d".format(it), etiketStili) }
    }
    val etiketBoyu = etiketler.maxOfOrNull { it.second.size.height } ?: 0
    val gunes = isik.gunes
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = isik.okunus },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GokMadalyonu(isik, Modifier.size(MADALYON))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                BasicText(baslik, style = Sahne.yazi.etiket)
                Spacer(
                    Modifier
                        .padding(top = 4.dp)
                        .fillMaxWidth()
                        .height(with(yogunluk) { CIZGI_Y + CENTIK_ALTI + ETIKET_ARASI + etiketBoyu.toDp() })
                        .drawBehind {
                            val pay = YAN_PAY.toPx()
                            val sol = pay
                            val sag = size.width - pay
                            fun x(k: Float) = sol + (sag - sol) * k.coerceIn(0f, 1f)
                            fun x(t: LocalTime) = x(t.toSecondOfDay() / 86_400f)
                            val y = CIZGI_Y.toPx()

                            drawLine(d.kursun, Offset(sol, y), Offset(sag, y), strokeWidth = 2.dp.toPx())
                            // Üç saatte bir çentik ve saat.
                            val ck = 1.dp.toPx()
                            for (h in 0..24 step 3) {
                                val cx = x(h / 24f)
                                drawLine(d.kursun, Offset(cx, y), Offset(cx, y + CENTIK_ALTI.toPx()), strokeWidth = ck)
                            }
                            val etiketUst = y + (CENTIK_ALTI + ETIKET_ARASI).toPx()
                            for ((h, yazi) in etiketler) {
                                val cx = x(h / 24f)
                                drawText(yazi, topLeft = Offset(cx - yazi.size.width / 2f, etiketUst))
                            }
                            // Gün doğumu ve batımı: kurşun halka (içi kâğıt, çizgi halkanın içinden geçmesin).
                            val hr = HALKA.toPx() / 2f
                            for (t in listOfNotNull(gunes?.dogus, gunes?.batis)) {
                                val m = Offset(x(t), y)
                                drawCircle(d.kagit, hr, m)
                                drawCircle(d.kursun, hr - 0.75.dp.toPx(), m, style = Stroke(1.5.dp.toPx()))
                            }
                            // Günün saatli işleri: açık iş plan çentiği (mavi kalem); biten iş çizginin üstüne oturan
                            // kurşun el tiki (Takvim'in biten işaretiyle aynı biçim): renk olmadan da ayrılır (§10.4).
                            val ny = NOKTA_CENTIK.toPx() / 2f
                            val tb = BITEN_TIK.toPx()
                            val tikKalemi = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            for (n in noktalar) {
                                val nx = x(n.saat)
                                if (n.bitti) {
                                    // Tikin dibi (kutunun 17/22'si) çizginin üstünde.
                                    val yol = elTikiYolu(tb, n.saat, 0.25.dp.toPx(), sol = nx - tb * 9f / 22f, ust = y - 1.dp.toPx() - tb * 17f / 22f)
                                    drawPath(yol, d.kursun, style = tikKalemi)
                                } else {
                                    drawLine(d.maviKalem, Offset(nx, y - ny), Offset(nx, y + ny), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
                                }
                            }
                            // Şimdi: mürekkep dolu daire.
                            drawCircle(d.murekkep, SIMDI.toPx() / 2f, Offset(x(isik.gunKesri * akis.value), y))
                        },
                )
            }
        }
        // Şeridin gece yarısı ucunun altında: günün kapandığı yer.
        if (son != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { son() }
        }
    }
}

/**
 * Gök madalyonu: saatin dilimine göre Kulis gök gravürü, daireye kırpılmış, 1 px `kursun` çerçeve. Dekoratif. Dilim
 * değişince 600 ms solma; hareket azaltılmışsa anında (DEFTER.md §7.4).
 */
@Composable
private fun GokMadalyonu(isik: Isik, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val hareket = Sahne.hareket
    val resim = KulisGorselleri.gok(isik.an?.hour ?: 12)
    Box(modifier.clip(CircleShape).border(1.dp, d.kursun, CircleShape)) {
        Crossfade(
            targetState = resim,
            animationSpec = if (hareket.azalt) snap() else tween(MADALYON_SOLMA_MS, easing = SahneHareket.YUMUSAK),
            label = "gok",
        ) { id ->
            Gravur(id, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

private val SAATLER = listOf(3, 6, 9, 12, 15, 18, 21)
private val SEYREK_SAATLER = listOf(6, 12, 18)
private val MADALYON = 40.dp
private val YAN_PAY = 6.dp
private val CIZGI_Y = 8.dp
private val CENTIK_ALTI = 6.dp
private val ETIKET_ARASI = 2.dp
private val HALKA = 8.dp
private val NOKTA_CENTIK = 10.dp
private val BITEN_TIK = 10.dp
private val SIMDI = 10.dp
private const val MADALYON_SOLMA_MS = 600
private const val AKIS_GECIKMESI_MS = 160L
