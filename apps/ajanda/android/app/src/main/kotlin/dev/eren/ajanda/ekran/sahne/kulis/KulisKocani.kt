package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Stable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaMetni
import dev.eren.ajanda.ekran.sahne.tema.halkaCiz
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Bugün başındaki kulis koçanının test etiketi (G2). */
const val KULIS_KOCANI = "kulis_kocani"

/** Koçanın tam boyu (KULIS.md §4 G2): 104 × 40 dp görünür, dokunma alanı 48 dp. */
val KOCAN_TAM_EN = 104.dp

/** Dar başta yalnız delikli kenar ve mini halka. */
val KOCAN_DAR_EN = 54.dp

/**
 * Kulis'e giriş koçanı (§4 G2): delikli kenarlı küçük kâğıt bilet; solda canlı mini halka (yalnız ekran izi ve "şimdi"
 * ucu), [tam] ise sağında "Kulis". İzin yoksa ya da veri gelmemişse halka boş oluktur. Basınca hafifçe çöker ve
 * eğilir (yay); veri ilk gelişinde mini halkanın izi gece yarısından şimdiye süpürülür (§8.2'nin küçük yankısı).
 *
 * [odakIste] doğruysa koçan bir kez odak ister, sonra [onOdakIstendi] (Kulis'ten dönüşte odak koçana döner, §4 "G2'de odak
 * koçana döner"; TalkBack odağı girdi odağını izler).
 *
 * [supurme]: süpürmenin koçanın dışında tutulan durumu ([rememberMiniHalkaSupurmesi]). Koçan bir listenin satırındaysa
 * (Bugün'ün başı) satır kaydırılıp geri gelince süpürme yeniden oynamasın diye verilir; `null`: koçanın kendi durumu.
 */
@Composable
fun KulisKocani(
    gun: HalkaGunu?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tam: Boolean = true,
    odakIste: Boolean = false,
    onOdakIstendi: () -> Unit = {},
    supurme: MiniHalkaSupurmesi? = null,
) {
    val r = Sahne.kulisRenk
    val hareket = Sahne.hareket
    val etkilesim = remember { MutableInteractionSource() }
    val basili by etkilesim.collectIsPressedAsState()
    val basma by animateFloatAsState(if (basili && hareket.uzamsal) 1f else 0f, hareket.kagitHizli(), label = "kocanBasma")
    val odak = remember { FocusRequester() }
    LaunchedEffect(odakIste) {
        if (!odakIste) return@LaunchedEffect
        // Yerleşimden sonra (düğüm bağlı olsun); istek bir kez.
        withFrameNanos { }
        runCatching { odak.requestFocus() }
        onOdakIstendi()
    }
    val durum = remember(gun) { gun?.let { if (it.ekranIzni) HalkaMetni.ozet(it) else HalkaMetni.IZIN_NOTU } }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .focusRequester(odak)
            // Dokunma kipinde de odak alabilsin (clickable orada odaklanmaz): dönüşte odak buraya konur.
            .focusable(interactionSource = etkilesim)
            .testTag(KULIS_KOCANI)
            .clickable(interactionSource = etkilesim, indication = null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = KulisMetin.KULIS
                role = Role.Button
                durum?.let { stateDescription = it }
                onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .width(if (tam) KOCAN_TAM_EN else KOCAN_DAR_EN)
                .height(40.dp)
                .graphicsLayer {
                    val s = 1f - 0.05f * basma
                    scaleX = s
                    scaleY = s
                    rotationZ = -1.5f * basma
                },
        ) {
            KocanKenari(Modifier.width(10.dp).fillMaxHeight())
            KagitKart(Modifier.weight(1f).fillMaxHeight()) {
                Row(
                    Modifier.align(Alignment.CenterStart).padding(start = 6.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniHalka(gun, Modifier.size(24.dp), supursun = true, supurme = supurme)
                    if (tam) {
                        Spacer(Modifier.width(9.dp))
                        Metin(
                            KulisMetin.KULIS,
                            stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight(600)),
                            renk = r.murekkep,
                            satirSiniri = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Mini gün halkası: boş oluk, ekran izi (grup renkleri) ve "şimdi" ucu. [vurguluPaket] verilirse ötekiler %25'e iner
 * (kadro vurgusunun pusulası). [supursun]: veri ilk gelince iz `halkaCiz` ile süpürülür; [supurme] verilirse süpürmenin
 * durumu orada yaşar (bir kez oynar, halka bileşimden çıkıp girse de). Dekoratiftir (anlamı çağıran söyler).
 */
@Composable
fun MiniHalka(
    gun: HalkaGunu?,
    modifier: Modifier = Modifier,
    vurguluPaket: String? = null,
    supursun: Boolean = false,
    kalinlik: Dp = 4.dp,
    supurme: MiniHalkaSupurmesi? = null,
) {
    val renk = kulisHalkaRenkleri()
    val hareket = Sahne.hareket
    val yerel = remember { Animatable(if (supursun && hareket.uzamsal) 0f else 1f) }
    val ilerleme = if (supursun && supurme != null) supurme.deger else yerel
    val geldi = gun != null
    LaunchedEffect(geldi) { if (geldi && ilerleme.value < 1f) ilerleme.animateTo(1f, hareket.halkaCiz()) }
    Canvas(modifier) {
        val k = kalinlik.toPx()
        val yaricap = (size.minDimension - k) / 2f
        val merkez = Offset(size.width / 2f, size.height / 2f)
        val kutuSol = Offset(merkez.x - yaricap, merkez.y - yaricap)
        val kutu = Size(yaricap * 2f, yaricap * 2f)
        // Kâğıt kartta oluk zeminine çok yakın: kurşunla biraz koyulur (izinsizken de halka seçilsin).
        drawCircle(lerp(renk.oluk, renk.kursun, 0.22f), yaricap, merkez, style = Stroke(k))
        val g = gun ?: return@Canvas
        if (!g.ekranIzni) return@Canvas
        val uzunluk = g.uzunlukDk.toDouble()
        val sinir = (g.simdiDk ?: uzunluk) * ilerleme.value
        for (d in g.ekran) {
            if (d.basDk >= sinir) continue
            val bas = d.basDk.coerceAtLeast(0.0)
            val bit = minOf(d.bitDk, sinir)
            if (bit <= bas) continue
            val soluk = vurguluPaket != null && d.paket != vurguluPaket
            drawArc(
                renk.grup(d.grup).copy(alpha = if (soluk) 0.22f else 1f),
                startAngle = (bas / uzunluk * 360.0 - 90.0).toFloat(),
                sweepAngle = maxOf(((bit - bas) / uzunluk * 360.0).toFloat(), 1.6f),
                useCenter = false,
                topLeft = kutuSol,
                size = kutu,
                style = Stroke(k),
            )
        }
        val simdi = g.simdiDk ?: return@Canvas
        val aci = (simdi * ilerleme.value / uzunluk * 2.0 * PI - PI / 2.0)
        val yon = Offset(cos(aci).toFloat(), sin(aci).toFloat())
        val ic = merkez + yon * (yaricap - k / 2f - 1.dp.toPx())
        val dis = merkez + yon * (yaricap + k / 2f + 0.5.dp.toPx())
        drawLine(renk.murekkep, ic, dis, strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(renk.murekkep, 1.4.dp.toPx(), dis)
    }
}

/**
 * Mini halkanın süpürmesinin, halkanın kendisinden uzun yaşayan durumu (0: hiç çizilmedi … 1: tam). Bugün'ün başındaki
 * koçan bir listenin satırıdır; satır ekrandan çıkıp girince koçan yeniden kurulur, süpürme ise bir kez oynar.
 */
@Stable
class MiniHalkaSupurmesi internal constructor(uzamsal: Boolean) {
    internal val deger = Animatable(if (uzamsal) 0f else 1f)
}

@Composable
fun rememberMiniHalkaSupurmesi(): MiniHalkaSupurmesi {
    val uzamsal = Sahne.hareket.uzamsal
    return remember { MiniHalkaSupurmesi(uzamsal) }
}

/**
 * Bugünün halkası (mini halka için). [kaynak] `null`: hep `null`. Okuma atarsa eldeki kalır.
 *
 * 24 dp'lik bir halka için dakikada bir toplama yapılmaz: uygulama öne gelince bir kez toplanır ve okunur; sonra
 * dakika sınırlarında yalnız "şimdi" ucu yürür (veri okunmaz; öndeyken yeni kullanım zaten bu uygulamanınkidir).
 * On dakikada bir ([TAZELEME_MS]) yeniden toplanıp okunur. [etkin] yanlışken (koçan görünmüyor: başka sekme, üstte bir
 * katman ya da Kulis açık) hiçbir şey yapılmaz; Kulis kendi toplamasını yapar. Yeniden etkin olunca yalnız okunur
 * (Kulis az önce topladı).
 *
 * Koçanın yaşadığı liste satırında değil, ondan uzun yaşayan bir yerde çağrılır (Sahne'nin kökü): satır kaydırılıp
 * geri gelince halka sıfırlanmaz, yeniden okunmaz.
 */
@Composable
fun rememberBugununHalkasi(
    kaynak: KulisKaynagi?,
    bugun: LocalDate,
    arkaPlan: CoroutineContext = Dispatchers.Default,
    etkin: Boolean = true,
): HalkaGunu? {
    var gun by remember(kaynak) { mutableStateOf<HalkaGunu?>(null) }
    val yasam = LocalLifecycleOwner.current.lifecycle
    val etkinSon by rememberUpdatedState(etkin)
    LaunchedEffect(kaynak, bugun, yasam) {
        if (kaynak == null) return@LaunchedEffect
        var ondeydi = false
        yasam.currentStateFlow.map { it.isAtLeast(Lifecycle.State.RESUMED) }
            .combine(snapshotFlow { etkinSon }) { onde, etkin -> onde to etkin }
            .distinctUntilChanged()
            .collectLatest { (onde, etkin) ->
                val oneGeldi = onde && !ondeydi
                ondeydi = onde
                if (!onde || !etkin) return@collectLatest
                var toplasin = oneGeldi
                while (true) {
                    val okunan = withContext(arkaPlan) {
                        try {
                            if (toplasin) kaynak.topla()
                            kaynak.gun(bugun).let { HalkaEsleyici.esle(it) to it.halka.simdiMs }
                        } catch (e: Exception) {
                            null
                        }
                    }
                    if (okunan != null) gun = okunan.first
                    // Dakika sınırları görünümün okunduğu andan sayılır (motorun saati; halkanın "şimdi"siyle aynı sınır).
                    val okunanMs = okunan?.second ?: System.currentTimeMillis()
                    var gecenMs = 0L
                    while (gecenMs < TAZELEME_MS) {
                        val kalanMs = if (gecenMs == 0L) DAKIKA - Math.floorMod(okunanMs, DAKIKA) else DAKIKA
                        delay(kalanMs)
                        gecenMs += kalanMs
                        // Yalnız "şimdi" ucu yürür (beklenen süre kadar); veri okunmaz.
                        gun = gun?.let { g ->
                            g.simdiDk?.let { g.copy(simdiDk = (it + kalanMs / 60_000.0).coerceAtMost(g.uzunlukDk.toDouble())) } ?: g
                        }
                    }
                    toplasin = true
                }
            }
    }
    return gun
}

/** Mini halkanın verisi öndeyken bu kadar sürede bir yeniden toplanıp okunur (on dakika). */
private const val TAZELEME_MS = 10 * 60_000L
private const val DAKIKA = 60_000L

/**
 * Kulis'te sayfası olan günler ([KulisEsleyici.sayfaGunleri]; §4 G4: Takvim'de koçan yalnız bunların başlığında).
 * Arka planda bir kez okunur; okunamazsa ya da [kaynak] `null` ise boş.
 */
@Composable
fun rememberKulisGunleri(kaynak: KulisKaynagi?, bugun: LocalDate, arkaPlan: CoroutineContext = Dispatchers.Default): Set<LocalDate> {
    val gunler by produceState(emptySet<LocalDate>(), kaynak, bugun) {
        value = if (kaynak == null) {
            emptySet()
        } else {
            withContext(arkaPlan) {
                try {
                    KulisEsleyici.sayfaGunleri(kaynak.gecmis(), bugun).toSet()
                } catch (e: Exception) {
                    emptySet()
                }
            }
        }
    }
    return gunler
}

/** Bir günün halkası (Takvim'deki koçanın mini halkası), gün başına bir kez okunur; okunana dek ve okunamazsa `null`. */
@Composable
fun rememberGununHalkasi(kaynak: KulisKaynagi?, tarih: LocalDate, arkaPlan: CoroutineContext = Dispatchers.Default): HalkaGunu? {
    val gun by produceState<HalkaGunu?>(null, kaynak, tarih) {
        value = if (kaynak == null) {
            null
        } else {
            withContext(arkaPlan) {
                try {
                    HalkaEsleyici.esle(kaynak.gun(tarih))
                } catch (e: Exception) {
                    null
                }
            }
        }
    }
    return gun
}
