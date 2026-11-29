package dev.eren.ajanda.ekran.sahne.spot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.cizim.KayitCizimi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.tema.YaziRengi
import kotlin.math.cos
import kotlin.math.sin

/** Test etiketleri. */
const val SPOT_KABUL = "spot_kabul"
const val SPOT_GEC = "spot_gec"
const val SPOT_KAPAT = "spot_kapat"
const val SPOT_GERI_AL = "spot_geri_al"
const val SPOT_TUR = "spot_tur"
const val SPOT_BUGUN = "spot_bugun"

/**
 * Depoya bağlı Spot. [kendiliginden] doğruysa göründüğünde ışık kendiliğinden yanmayı dener (Bugün'ün boş anı:
 * yığın boşsa, bir iş sürüyorsa ya da sıradaki iş yakınsa gizli kalır). Tarihsizler'de [SpotDugmesi] `uyandir(true)`
 * çağırır. [onBugun] verilirse kabulden sonra "Bugün’de gör" çıkar.
 */
@Composable
fun SpotAlani(
    depo: SpotDeposu,
    modifier: Modifier = Modifier,
    kendiliginden: Boolean = true,
    onBugun: (() -> Unit)? = null,
) {
    val m by depo.model.collectAsState()
    LaunchedEffect(depo, kendiliginden) { if (kendiliginden) depo.uyandir() }
    SpotSahnesi(
        model = m,
        onKabul = depo::bugunAl,
        onGec = depo::gec,
        onGeriAl = depo::geriAl,
        onKapat = depo::kapat,
        onBirTurDaha = depo::birTurDaha,
        modifier = modifier,
        onBugun = onBugun,
    )
}

/**
 * Spot sahnesi (durumsuz). Koyu bir sahne levhası: tepede lamba, ışık konisi seçilen işin levhasına düşer, altında
 * ışık havuzu. Geçince koni öbür yana savrulup yeni levhayla geri gelir; kabulde levha zıplar, havuzdan ışık tozu
 * saçılır. Hareketi azalt'ta yalnız kısa solma kalır, durum metinden anlaşılır. [SpotModeli.Gizli] hiçbir şey çizmez.
 */
@Composable
fun SpotSahnesi(
    model: SpotModeli,
    onKabul: () -> Unit,
    onGec: () -> Unit,
    onGeriAl: () -> Unit,
    onKapat: () -> Unit,
    onBirTurDaha: () -> Unit,
    modifier: Modifier = Modifier,
    onBugun: (() -> Unit)? = null,
) {
    if (model is SpotModeli.Gizli) return
    val s = sahneRenkleri()
    YaziRengi(s.yazi) {
        Column(
            modifier
                .fillMaxWidth()
                .clip(Sahne.olcu.levha)
                .background(s.zemin)
                .padding(bottom = 18.dp),
        ) {
            Ust(s, onKapat)
            when (model) {
                is SpotModeli.Isikta -> Isikta(model, s, onKabul, onGec)
                is SpotModeli.Alindi -> Alindi(model, s, onGeriAl, onBugun)
                is SpotModeli.Dinleniyor -> Dinleniyor(model, s, onBirTurDaha)
                is SpotModeli.Gizli -> Unit
            }
        }
    }
}

/** Tarihsizler başına konacak çağırma düğmesi: koyu hap, sarı lamba noktası, "Spot ışığı". */
@Composable
fun SpotDugmesi(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val r = Sahne.renk
    Box(modifier.heightIn(min = Sahne.olcu.dokunma).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .clip(Sahne.olcu.hap)
                .background(r.murekkep)
                .padding(start = 14.dp, end = 18.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(r.vurgu))
            Spacer(Modifier.width(8.dp))
            Metin(SpotMetinleri.CAGIR, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = r.zemin)
        }
    }
}

// --- Parçalar ---

@Immutable
private data class SahneRenk(
    val zemin: Color,
    val yazi: Color,
    val soluk: Color,
    val isik: Color,
    val isikUstu: Color,
    val lamba: Color,
    val hata: Color,
)

@Composable
private fun sahneRenkleri(): SahneRenk {
    val r = Sahne.renk
    val yazi = Color(0xFFF5F3EE)
    return SahneRenk(
        // Açık temada sahne mürekkep (alt çubukla aynı aile), koyuda bir ton açık yüzey: ışık her ikisinde okunur.
        zemin = if (r.koyu) Color(0xFF1C1C22) else r.murekkep,
        yazi = yazi,
        soluk = yazi.copy(alpha = 0.70f),
        isik = r.vurgu,
        isikUstu = r.vurguUstu,
        lamba = Color(0xFF3A3B44),
        hata = Color(0xFFFF9C8A),
    )
}

@Composable
private fun Ust(s: SahneRenk, onKapat: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(s.isik))
        Spacer(Modifier.width(8.dp))
        // El yazısı etiket (KULIS.md §14, 4. dokunuş): Kalam, hafif eğik. Eğim yalnız çizimde; metin düz metin
        // olarak kalır, TalkBack olduğu gibi okur.
        Metin(
            SpotMetinleri.ETIKET,
            stil = Sahne.kulisYazi.elNotuKucuk,
            renk = s.soluk,
            satirSiniri = 1,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    rotationZ = ETIKET_EGIMI
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
        )
        YuvarlakDugme(
            simge = Simgeler.Kapat,
            aciklama = SpotMetinleri.KAPAT,
            onClick = onKapat,
            zemin = Color.White.copy(alpha = 0.08f),
            renk = s.yazi,
            boyut = 36.dp,
            modifier = Modifier.testTag(SPOT_KAPAT),
        )
    }
}

@Composable
private fun Soru(metin: String, s: SahneRenk) {
    Metin(
        metin,
        stil = Sahne.yazi.levhaGenis,
        renk = s.yazi,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 2.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Not(metin: String?, hata: Boolean, s: SahneRenk) {
    if (metin == null) return
    Metin(
        metin,
        stil = Sahne.yazi.etiket.copy(textAlign = TextAlign.Center),
        renk = if (hata) s.hata else s.isik,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dugmeler(kilitli: Boolean, icerik: @Composable () -> Unit) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp)
            .alpha(if (kilitli) 0.55f else 1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { icerik() }
}

@Composable
private fun Isikta(m: SpotModeli.Isikta, s: SahneRenk, onKabul: () -> Unit, onGec: () -> Unit) {
    val hareket = Sahne.hareket
    Soru(m.soru, s)
    // Lamba yanışı bir kez (ilk öneride titreyerek); sonraki önerilerde koni savrularak döner.
    val isik = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (hareket.uzamsal) {
            isik.animateTo(1f, keyframes { durationMillis = 620; 0.8f at 90; 0.2f at 170; 0.95f at 280; 0.6f at 340 })
        } else {
            isik.snapTo(1f)
        }
    }
    key(m.aday.kayitId) {
        val yon = if (m.tur % 2 == 0) -1f else 1f
        val giris = remember { Animatable(if (hareket.uzamsal && m.tur > 0) 0f else 1f) }
        val solma = remember { Animatable(if (m.tur > 0) 0f else 1f) }
        LaunchedEffect(Unit) {
            if (hareket.uzamsal) giris.animateTo(1f, hareket.yay())
        }
        LaunchedEffect(Unit) { solma.animateTo(1f, hareket.solma()) }
        KoniSahnesi(
            aday = m.aday,
            isik = isik.value,
            aci = (1f - giris.value) * 26f * yon,
            levhaAlfa = solma.value,
            levhaKayma = (1f - giris.value) * 56f * -yon,
            s = s,
        )
        Kunye(m.aday, s, m.bosAn)
    }
    Not(m.not, m.notHata, s)
    Dugmeler(m.isleniyor) {
        HapDugme(
            SpotMetinleri.BUGUNE_AL, onClick = { if (!m.isleniyor) onKabul() },
            zemin = s.isik, renk = s.isikUstu,
            modifier = Modifier.testTag(SPOT_KABUL),
        )
        HapDugme(
            m.gecmeMetni, onClick = { if (!m.isleniyor) onGec() }, dolu = false,
            modifier = Modifier
                .testTag(SPOT_GEC)
                .semantics { stateDescription = SpotMetinleri.hak(m.kalanPas) },
        )
    }
    HakNoktalari(m.kalanPas, m.pasHakki, s)
}

/** Işığın altındaki işin künyesi: adı, sözü, ne zamandır beklediği, boş an. TalkBack tek cümle okur. */
@Composable
private fun Kunye(a: SpotAdayi, s: SahneRenk, bosAn: BosAn?) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Metin(a.baslik, stil = Sahne.yazi.levhaBuyuk.copy(textAlign = TextAlign.Center), renk = s.yazi, satirSiniri = 3)
        a.alt?.let {
            Spacer(Modifier.height(6.dp))
            Metin(it, stil = Sahne.yazi.etiket.copy(textAlign = TextAlign.Center), renk = s.soluk, satirSiniri = 2)
        }
        Spacer(Modifier.height(10.dp))
        Metin(
            SpotMetinleri.bekleme(a.bekledigiGun),
            stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
            renk = s.yazi,
            modifier = Modifier
                .clip(Sahne.olcu.hap)
                .background(Color.White.copy(alpha = 0.10f))
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
        SpotMetinleri.bosAn(bosAn)?.let {
            Spacer(Modifier.height(10.dp))
            Metin(it, stil = Sahne.yazi.kucuk.copy(textAlign = TextAlign.Center), renk = s.soluk)
        }
    }
}

/** Geçme hakları: dolu nokta kalan hak. Anlamı geçme düğmesinin durumunda; burada yalnız görüntü. */
@Composable
private fun HakNoktalari(kalan: Int, hak: Int, s: SahneRenk) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(hak) { i ->
            val dolu = i < kalan
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (dolu) s.isik else Color.Transparent)
                    .drawBehind { if (!dolu) drawCircle(s.soluk.copy(alpha = 0.5f), style = Stroke(1.2.dp.toPx())) },
            )
        }
    }
}

@Composable
private fun Alindi(m: SpotModeli.Alindi, s: SahneRenk, onGeriAl: () -> Unit, onBugun: (() -> Unit)?) {
    val hareket = Sahne.hareket
    Soru(SpotMetinleri.ALINDI_BASLIK, s)
    val sicrama = remember { Animatable(0f) }
    val toz = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    val parlama = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (hareket.uzamsal) {
            sicrama.animateTo(1f, tween(150))
            sicrama.animateTo(0f, hareket.yay())
        }
    }
    LaunchedEffect(Unit) { if (hareket.uzamsal) toz.animateTo(1f, tween(TOZ_MS)) }
    LaunchedEffect(Unit) { if (hareket.uzamsal) parlama.animateTo(1f, tween(TOZ_MS)) }
    KoniSahnesi(
        aday = m.aday,
        isik = 1f + 0.35f * (1f - parlama.value),
        aci = 0f,
        levhaAlfa = 1f,
        levhaKayma = 0f,
        s = s,
        sicrama = sicrama.value,
        toz = toz.value,
        tamam = true,
    )
    Metin(
        m.metin,
        stil = Sahne.yazi.govde.copy(textAlign = TextAlign.Center),
        renk = s.yazi,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Not(m.not, hata = false, s = s)
    if (onBugun != null || m.geriAlinabilir) {
        Dugmeler(m.isleniyor) {
            if (onBugun != null) {
                HapDugme(SpotMetinleri.BUGUNDE_GOR, onClick = onBugun, zemin = s.isik, renk = s.isikUstu, modifier = Modifier.testTag(SPOT_BUGUN))
            }
            if (m.geriAlinabilir) {
                HapDugme(SpotMetinleri.GERI_AL, onClick = { if (!m.isleniyor) onGeriAl() }, dolu = false, modifier = Modifier.testTag(SPOT_GERI_AL))
            }
        }
    }
}

@Composable
private fun Dinleniyor(m: SpotModeli.Dinleniyor, s: SahneRenk, onBirTurDaha: () -> Unit) {
    Soru(SpotMetinleri.DINLENIYOR_BASLIK, s)
    KoniSahnesi(aday = null, isik = 0f, aci = 0f, levhaAlfa = 0f, levhaKayma = 0f, s = s)
    Metin(
        m.metin,
        stil = Sahne.yazi.govde.copy(textAlign = TextAlign.Center),
        renk = s.soluk,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Dugmeler(false) {
        HapDugme(SpotMetinleri.BIR_TUR_DAHA, onClick = onBirTurDaha, dolu = false, modifier = Modifier.testTag(SPOT_TUR))
    }
}

/**
 * Sahnenin kendisi: lamba, koni, havuz ve levha. [isik] 0 kapalı, 1 yanık (üstü parlama); [aci] koninin lambadan
 * savrulma açısı (derece); [sicrama] kabulde levhanın zıplaması 0..1; [toz] kabul tozunun ilerlemesi 0..1.
 * [aday] yoksa boş sahne: sönük lamba ve kesikli zemin izi.
 */
@Composable
private fun KoniSahnesi(
    aday: SpotAdayi?,
    isik: Float,
    aci: Float,
    levhaAlfa: Float,
    levhaKayma: Float,
    s: SahneRenk,
    sicrama: Float = 0f,
    toz: Float = 1f,
    tamam: Boolean = false,
) {
    val takim = aday?.let { Sahne.levha(it.renk) }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 14.dp)
            .drawWithContent {
                val levhaG = size.width * LEVHA_ORANI
                val lambaY = LAMBA_DP.dp.toPx()
                val zeminY = size.height - HAVUZ_DP.dp.toPx() / 2f
                cizLamba(s, isik, lambaY)
                if (isik > 0f) {
                    rotate(aci, pivot = Offset(size.width / 2f, lambaY)) { cizKoni(s, isik, lambaY, zeminY, levhaG) }
                } else {
                    cizBosZemin(s, zeminY, levhaG)
                }
                drawContent()
                if (aday != null && toz in 0.001f..0.999f) {
                    cizToz(toz, Offset(size.width / 2f, zeminY - levhaG / LEVHA_EN_BOY / 2f), levhaG, listOf(s.isik, takim!!.zemin, s.yazi, takim.figur))
                }
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (aday == null || takim == null) {
            Spacer(Modifier.fillMaxWidth(LEVHA_ORANI).aspectRatio(LEVHA_EN_BOY * 1.6f).padding(top = LAMBA_DP.dp))
        } else {
            Box(
                Modifier
                    .padding(top = (LAMBA_DP + 34).dp, bottom = (HAVUZ_DP / 2).dp)
                    .fillMaxWidth(LEVHA_ORANI)
                    .aspectRatio(LEVHA_EN_BOY)
                    .graphicsLayer {
                        alpha = levhaAlfa
                        translationX = levhaKayma.dp.toPx()
                        translationY = -14.dp.toPx() * sicrama
                        val o = 1f + 0.07f * sicrama
                        scaleX = o
                        scaleY = o
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(RoundedCornerShape(22.dp))
                    .background(takim.zemin),
            ) {
                KayitCizimi(
                    anahtar = aday.cizim, ilerleme = 1f, takim = takim, canli = false,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp),
                )
                if (tamam) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(s.isik),
                        contentAlignment = Alignment.Center,
                    ) {
                        Simge(Simgeler.Tik, aciklama = null, modifier = Modifier.size(20.dp), renk = s.isikUstu)
                    }
                }
            }
        }
    }
}

private const val LEVHA_ORANI = 0.56f
private const val LEVHA_EN_BOY = 1.28f
private const val LAMBA_DP = 22
private const val HAVUZ_DP = 30
private const val TOZ_MS = 760

/** El yazısı etiketin eğimi (derece; sol ucundan döner, sağ ucu yukarı kalkar). */
private const val ETIKET_EGIMI = -3f

/** Tepedeki lamba: gövde ve mercek. Mercek ışıkla yanar. */
private fun DrawScope.cizLamba(s: SahneRenk, isik: Float, lambaY: Float) {
    val cx = size.width / 2f
    val g = 34.dp.toPx()
    val h = 14.dp.toPx()
    val govde = Path().apply {
        moveTo(cx - g * 0.28f, lambaY - h)
        lineTo(cx + g * 0.28f, lambaY - h)
        lineTo(cx + g / 2f, lambaY)
        lineTo(cx - g / 2f, lambaY)
        close()
    }
    drawLine(s.lamba, Offset(cx, 0f), Offset(cx, lambaY - h), strokeWidth = 2.dp.toPx())
    drawPath(govde, s.lamba)
    val m = isik.coerceIn(0f, 1f)
    drawOval(
        color = if (m > 0f) s.isik.copy(alpha = 0.35f + 0.65f * m) else s.soluk.copy(alpha = 0.25f),
        topLeft = Offset(cx - g * 0.36f, lambaY - 3.dp.toPx()),
        size = Size(g * 0.72f, 6.dp.toPx()),
    )
}

/** Işık konisi ve havuz. [isik] 1'i aşarsa (kabul parlaması) koni biraz daha parlak ve geniş. */
private fun DrawScope.cizKoni(s: SahneRenk, isik: Float, lambaY: Float, zeminY: Float, levhaG: Float) {
    val cx = size.width / 2f
    val ust = 12.dp.toPx()
    // Taban levhadan geniş: koni levhanın iki yanından da görünür, levha ışığın içinde durur.
    val alt = levhaG * (0.84f + 0.10f * (isik - 1f).coerceAtLeast(0f))
    val koni = Path().apply {
        moveTo(cx - ust, lambaY)
        lineTo(cx + ust, lambaY)
        lineTo(cx + alt, zeminY)
        lineTo(cx - alt, zeminY)
        close()
    }
    val a = isik.coerceAtLeast(0f)
    drawPath(
        koni,
        Brush.verticalGradient(
            // Taban sert bir çizgi olmasın (masa gibi durur): koni havuza doğru söner.
            0f to s.isik.copy(alpha = (0.50f * a).coerceAtMost(1f)),
            0.7f to s.isik.copy(alpha = (0.20f * a).coerceAtMost(1f)),
            1f to s.isik.copy(alpha = (0.03f * a).coerceAtMost(1f)),
            startY = lambaY, endY = zeminY,
        ),
    )
    // Havuz: basık bir ışık lekesi (dairesel geçiş dikeyde ezilir).
    val r = levhaG * 0.78f
    scale(1f, 0.16f, pivot = Offset(cx, zeminY)) {
        drawCircle(
            Brush.radialGradient(
                0f to s.isik.copy(alpha = (0.62f * a).coerceAtMost(1f)),
                0.6f to s.isik.copy(alpha = (0.22f * a).coerceAtMost(1f)),
                1f to Color.Transparent,
                center = Offset(cx, zeminY), radius = r,
            ),
            radius = r, center = Offset(cx, zeminY),
        )
    }
}

/** Işık yokken sahnenin zemini: kesikli bir elips, işin duracağı yer. */
private fun DrawScope.cizBosZemin(s: SahneRenk, zeminY: Float, levhaG: Float) {
    val g = levhaG * 1.2f
    val h = HAVUZ_DP.dp.toPx() * 0.7f
    drawOval(
        color = s.soluk.copy(alpha = 0.35f),
        topLeft = Offset(size.width / 2f - g / 2f, zeminY - h / 2f),
        size = Size(g, h),
        style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))),
    )
}

/** Kabul tozu: levhanın çevresinden dışa saçılan, sönen küçük ışıklar. */
private fun DrawScope.cizToz(p: Float, merkez: Offset, levhaG: Float, renkler: List<Color>) {
    val n = 14
    val kolay = 1f - (1f - p) * (1f - p)
    for (i in 0 until n) {
        val aci = Math.toRadians(i * 360.0 / n + (i % 3) * 9.0)
        val uzak = levhaG * (0.42f + 0.38f * kolay + 0.05f * (i % 4))
        val o = Offset(merkez.x + (cos(aci) * uzak).toFloat(), merkez.y + (sin(aci) * uzak * 0.8f).toFloat())
        val r = (if (i % 2 == 0) 4.5f else 3f).dp.toPx() * (1f - 0.5f * p)
        drawCircle(renkler[i % renkler.size].copy(alpha = (1f - p).coerceIn(0f, 1f)), radius = r, center = o)
    }
}
