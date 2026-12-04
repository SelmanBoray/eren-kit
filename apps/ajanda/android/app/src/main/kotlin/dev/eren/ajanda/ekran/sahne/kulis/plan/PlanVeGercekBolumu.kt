package dev.eren.ajanda.ekran.sahne.kulis.plan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.yazilis
import kotlin.math.max
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kulis'in "Plan ve gerçek" bölümü (KULIS.md §5.6, §7.1, §12): o günün saatli işleri, sahne amirinin defteri gibi:
 * her satırda iş, "plan 14:00, bitti 14:40", mavi kalem çentikle mürekkep daire arasında mini çizelge ve kenarda el
 * notu ("+40 dk", "tam vaktinde", "20 dk erken", "açık"). Ertelenen (bu güne taşınan) ve başka güne alınan işler kırmızı
 * kalemle, yapılmayanlar "açık kaldı" diye görünür. Satıra dokununca halka plan dakikasına döner
 * ([KulisYuvaBaglami.anaAtla]).
 *
 * Ajanda kaynağı kapalıysa (`plan == null`) hiçbir şey çizmez; saatli iş yoksa başlık ve tek satır. Yuvaya bağlama:
 * `KulisYuvalari(planVeGercek = { PlanVeGercekBolumu(it) })`.
 *
 * Hareket: satır ilk kez görünür olunca kâğıda yazılır: satır solarak 10 dp yukarı oturur, plan çentiği vurulur,
 * çizgi plandan bitişe çekilir, daire konur, not soldan sağa yazılır; aynı anda görünen satırlar arası 70 ms.
 * "Hareketi azalt"ta her şey son hâlinde (§9); bir sayfada bir kez oynar.
 */
@Composable
fun PlanVeGercekBolumu(baglam: KulisYuvaBaglami) {
    val defter = remember(baglam.gun, baglam.sayfalar.simdi) { PlanHesap.defter(baglam.gun, baglam.sayfalar.simdi) } ?: return
    PlanVeGercekIcerigi(defter, onSatir = baglam.anaAtla)
}

/** Satırın test etiketi: `plan_satiri_<kimlik>`. */
internal fun planSatiriEtiketi(kimlik: String) = "plan_satiri_$kimlik"

internal const val HEPSINI_GOSTER_ETIKETI = "plan_hepsini_goster"

private val ARALIK_CIZELGE = 12.dp
private val ARALIK_NOT = 8.dp

/** Defterin çizimi; [onSatir] plan dakikasıyla çağrılır. */
@Composable
internal fun PlanVeGercekIcerigi(defter: PlanDefteri, onSatir: (dakika: Int) -> Unit, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val h = Sahne.hareket
    KulisBolumu(KulisMetin.PLAN_VE_GERCEK, modifier) {
        if (defter.kalemler.isEmpty()) {
            Metin(PlanMetni.bosSatir(defter.bugunMu), Modifier.fillMaxWidth(), stil = y.govde, renk = r.kursun)
            return@KulisBolumu
        }
        val ozet = remember(defter) { PlanMetni.ozet(defter) }
        Metin(ozet, Modifier.fillMaxWidth(), stil = y.hikaye, renk = r.murekkep)
        Spacer(Modifier.height(16.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val yer = yerlesim(defter, maxWidth)
            val kademe = remember { Kademe() }
            var acik by rememberSaveable(defter.tarih) { mutableStateOf(false) }
            val n = defter.kalemler.size
            val kisa = PlanHesap.gosterilen(n, acik = false)
            Column(Modifier.fillMaxWidth()) {
                OlcekBasligi(yer)
                defter.kalemler.forEachIndexed { i, k ->
                    if (i < kisa) {
                        PlanSatiri(k, defter, yer, ilk = i == 0, kademe = kademe, onSatir = onSatir)
                    } else {
                        AnimatedVisibility(
                            visible = acik,
                            enter = expandVertically(h.oturma()) + fadeIn(h.solma()),
                            exit = shrinkVertically(h.oturma()) + fadeOut(h.solma()),
                        ) {
                            // Dokunuşla açılan satır zaten görünür: görünürlük ölçümünü beklemeden yazılır
                            // (açılırken yüksekliği 0'dan büyüdüğü için ölçüm güvenilir değil).
                            PlanSatiri(k, defter, yer, ilk = false, kademe = kademe, onSatir = onSatir, hemenYaz = true)
                        }
                    }
                }
                AnimatedVisibility(
                    visible = !acik && n > kisa,
                    enter = fadeIn(h.solma()),
                    exit = shrinkVertically(h.oturma()) + fadeOut(h.solma()),
                ) {
                    HepsiniGoster(n) { acik = true }
                }
                remember(defter) { PlanMetni.dipnot(defter) }?.let { dipnot ->
                    Metin(
                        dipnot,
                        Modifier.fillMaxWidth().padding(top = 10.dp),
                        stil = y.kucuk,
                        renk = r.kursun,
                    )
                }
            }
        }
    }
}

/**
 * Satırın yerleşimi. [yanYana]: plan metni, çizelge ve not tek sırada (belgedeki yerleşim); sığmıyorsa (dar ekran,
 * büyük yazı) çizelge ve not metnin altına iner. [notGenisligi] bütün satırlarda aynı: çizelgeler (ve plan çentikleri)
 * tek sütunda hizalansın.
 */
@Stable
private class Yerlesim(val yanYana: Boolean, val notGenisligi: Dp)

@Composable
private fun yerlesim(defter: PlanDefteri, genislik: Dp): Yerlesim {
    val olcer = rememberTextMeasurer()
    val y = Sahne.kulisYazi
    val yog = LocalDensity.current
    return remember(defter, genislik, yog, y) {
        fun gen(s: String, stil: androidx.compose.ui.text.TextStyle): Dp =
            with(yog) { olcer.measure(s, stil, softWrap = false, maxLines = 1).size.width.toDp() }
        // Plan metninin en az ihtiyacı ("bitti 00:00") dışında kalan yer nota: sığarsa notlar tek satır, sığmazsa en
        // uzun sözcük kadar (iki satır, "tam / vaktinde"); o bile sığmıyorsa çizelge metnin altına iner.
        val notlar = defter.kalemler.map { PlanMetni.not(it).metin }
        val tamNot = notlar.maxOf { gen(it, y.elNotuKucuk) } + 4.dp
        val sozcukNot = notlar.maxOf { m -> m.split(' ').maxOf { gen(it, y.elNotuKucuk) } } + 4.dp
        // Plan metninin en uzun bölünmez parçası ("cumartesiye", "sularında", "bitti 14:40") sözcük ortasından kırılmasın.
        val planGen = defter.kalemler.maxOf { k ->
            PlanMetni.planSatiri(k, defter.tarih, defter.bugunMu, tekSatir = false)
                .split(' ', '\n').maxOf { gen(it, y.kucuk) }
        } + 4.dp
        val bos = genislik - CizelgeOlcu.GENISLIK - ARALIK_CIZELGE - ARALIK_NOT - planGen
        Yerlesim(yanYana = bos >= sozcukNot, notGenisligi = maxOf(sozcukNot, minOf(tamNot, bos)))
    }
}

/** Aynı anda görünür olan satırların yazılışı arası 70 ms (§8.1 `yazilis` kademesi). */
private class Kademe {
    private var son = Long.MIN_VALUE / 2

    fun al(simdiMs: Long): Long {
        val bas = max(simdiMs, son + ADIM_MS)
        son = bas
        return bas - simdiMs
    }

    companion object {
        const val ADIM_MS = 70L
    }
}

/** Bir satırın yazılışı: giriş (solma + oturma), çentik, çizgi, daire, not; ve dokunma vurgusu. */
@Stable
private class SatirHareketi(bas: Float) {
    val giris = Animatable(bas)
    val centik = Animatable(bas)
    val cizgi = Animatable(bas)
    val nokta = Animatable(bas)
    val not = Animatable(bas)
    val vurgu = Animatable(0f)
    val ilerleme = CizelgeIlerlemesi({ centik.value }, { cizgi.value }, { nokta.value }, { vurgu.value })

    suspend fun oynat(h: SahneHareket, gecikmeMs: Long) = coroutineScope {
        delay(gecikmeMs)
        launch { giris.animateTo(1f, h.yumusak(360)) }
        launch { centik.animateTo(1f, h.kagitHizli()) }
        delay(CENTIK_MS)
        cizgi.animateTo(1f, h.yumusak(CIZGI_MS))
        launch { nokta.animateTo(1f, h.kagitHizli()) }
        not.animateTo(1f, h.yazilis())
    }

    companion object {
        const val CENTIK_MS = 120L
        const val CIZGI_MS = 420
    }
}

@Composable
private fun PlanSatiri(
    k: PlanKalemi,
    d: PlanDefteri,
    yer: Yerlesim,
    ilk: Boolean,
    kademe: Kademe,
    onSatir: (Int) -> Unit,
    hemenYaz: Boolean = false,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val h = Sahne.hareket
    var oynadi by rememberSaveable(d.tarih, k.kimlik) { mutableStateOf(false) }
    val hz = remember { SatirHareketi(if (h.azalt || oynadi) 1f else 0f) }
    var gorunur by remember { mutableStateOf(hemenYaz) }
    LaunchedEffect(gorunur) {
        if (!gorunur || oynadi || h.azalt) return@LaunchedEffect
        oynadi = true
        val t = withFrameMillis { it }
        hz.oynat(h, kademe.al(t))
    }
    val kapsam = rememberCoroutineScope()
    val not = PlanMetni.not(k)
    val notRengi = when (not.ton) {
        NotTonu.KURSUN -> r.kursun
        NotTonu.KIRMIZI -> r.kirmiziKalem
        NotTonu.MAVI -> r.maviKalem
    }
    val erteleme = PlanMetni.ertelemeNotu(k, d.tarih, d.bugunMu)
    val erisim = PlanMetni.erisim(k, d.tarih, d.bugunMu)
    val soluk = k.sonuc == PlanSonucu.IPTAL || k.sonuc == PlanSonucu.TASINDI
    val tohum = k.kimlik.hashCode()

    Column(
        Modifier
            .fillMaxWidth()
            .testTag(planSatiriEtiketi(k.kimlik))
            .onVisibilityChanged(minFractionVisible = 0.4f) { if (it) gorunur = true }
            .graphicsLayer {
                val g = hz.giris.value
                alpha = g.coerceIn(0f, 1f)
                translationY = (1f - g) * 10.dp.toPx()
            }
            .drawBehind {
                if (!ilk) drawLine(r.oluk, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
            .clickable(onClickLabel = PlanMetni.HALKADA_GOSTER, role = Role.Button) {
                kapsam.launch {
                    hz.vurgu.snapTo(1f)
                    hz.vurgu.animateTo(0f, h.yumusak(520))
                }
                onSatir(k.planDk)
            }
            .semantics { contentDescription = erisim }
            .heightIn(min = 64.dp)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            Metin(k.baslik, Modifier.fillMaxWidth(), stil = y.satirAd, renk = if (soluk) r.kursun else r.murekkep, satirSiniri = 3)
            if (erteleme != null) {
                ElNotu(erteleme, r.kirmiziKalem, hz.not, tohum + 1, Modifier.padding(top = 2.dp))
            }
            if (yer.yanYana) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Metin(
                        PlanMetni.planSatiri(k, d.tarih, d.bugunMu, tekSatir = false),
                        Modifier.weight(1f),
                        stil = y.kucuk,
                        renk = r.kursun,
                    )
                    Spacer(Modifier.width(ARALIK_CIZELGE))
                    PlanCizelgesi(k, r, ilerleme = hz.ilerleme)
                    Spacer(Modifier.width(ARALIK_NOT))
                    ElNotu(not.metin, notRengi, hz.not, tohum, Modifier.width(yer.notGenisligi))
                }
            } else {
                Metin(
                    PlanMetni.planSatiri(k, d.tarih, d.bugunMu, tekSatir = true),
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    stil = y.kucuk,
                    renk = r.kursun,
                )
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlanCizelgesi(k, r, ilerleme = hz.ilerleme)
                    Spacer(Modifier.width(ARALIK_NOT))
                    ElNotu(not.metin, notRengi, hz.not, tohum)
                }
            }
        }
    }
}

/**
 * Kalam el notu: kalem eli gibi ±1.5° eğik (sabit tohum) ve [yazilis] ilerledikçe soldan sağa açılır (yazılıyor gibi).
 * Eğiklik durağan biçimdir, "hareketi azalt"ta da kalır (§9).
 */
@Composable
private fun ElNotu(metin: String, renk: Color, yazilis: Animatable<Float, AnimationVector1D>, tohum: Int, modifier: Modifier = Modifier) {
    Metin(
        metin,
        modifier
            .graphicsLayer { rotationZ = 1.5f * gurultu(tohum, 11) }
            .drawWithContent {
                val p = yazilis.value.coerceIn(0f, 1f)
                if (p >= 1f) {
                    drawContent()
                } else if (p > 0f) {
                    clipRect(right = size.width * p) { this@drawWithContent.drawContent() }
                }
            },
        stil = Sahne.kulisYazi.elNotuKucuk,
        renk = renk,
    )
}

/** Çizelge sütununun üstünde ölçek: "−1 sa", mavi "plan", "+2 sa"; sığmayan uç etiketi düşer. Dekoratif. */
@Composable
private fun OlcekBasligi(yer: Yerlesim) {
    val r = Sahne.kulisRenk
    val stil = Sahne.kulisYazi.kucuk.copy(fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().padding(bottom = 2.dp).clearAndSetSemantics {}, verticalAlignment = Alignment.Bottom) {
        // Satırdaki plan metni (ağırlık) + 12 dp aralığın toplamı.
        if (yer.yanYana) Spacer(Modifier.weight(1f))
        Layout(
            content = {
                Metin(PlanMetni.OLCEK_ONCE, stil = stil, renk = r.kursun)
                Metin(PlanMetni.OLCEK_PLAN, stil = stil, renk = r.maviKalem)
                Metin(PlanMetni.OLCEK_SONRA, stil = stil, renk = r.kursun)
            },
            modifier = Modifier.width(CizelgeOlcu.GENISLIK),
        ) { olculer, kisit ->
            val p = olculer.map { it.measure(kisit.copy(minWidth = 0)) }
            val w = kisit.maxWidth
            val bosluk = 4.dp.roundToPx()
            val planX = (w * PlanHesap.PLAN_KONUMU).toInt() - p[1].width / 2
            val boy = p.maxOf { it.height }
            layout(w, boy) {
                if (p[0].width + bosluk <= planX) p[0].place(0, boy - p[0].height)
                p[1].place(planX.coerceAtLeast(0), boy - p[1].height)
                if (planX + p[1].width + bosluk <= w - p[2].width) p[2].place(w - p[2].width, boy - p[2].height)
            }
        }
        if (yer.yanYana) Spacer(Modifier.width(ARALIK_NOT + yer.notGenisligi))
    }
}

/** "Hepsini göster (8)": kalem çizgisiyle altı çizili düz düğme, 48 dp. */
@Composable
private fun HepsiniGoster(n: Int, onClick: () -> Unit) {
    val r = Sahne.kulisRenk
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(r.oluk, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .testTag(HEPSINI_GOSTER_ETIKETI)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Metin(
            KulisMetin.hepsiniGoster(n),
            Modifier.drawBehind {
                val yk = size.height + 3.dp.toPx()
                drawLine(r.kursun, Offset(0f, yk), Offset(size.width, yk), strokeWidth = 1.dp.toPx())
            },
            stil = Sahne.kulisYazi.dugme,
            renk = r.murekkep,
        )
    }
}
