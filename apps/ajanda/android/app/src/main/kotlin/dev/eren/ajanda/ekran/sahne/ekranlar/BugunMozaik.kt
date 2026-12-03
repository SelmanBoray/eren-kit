package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.BirincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.Boyama
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.bilesen.KompaktSatir
import dev.eren.ajanda.ekran.sahne.bilesen.IsKarti
import dev.eren.ajanda.ekran.sahne.bilesen.LevhaBoyu
import dev.eren.ajanda.ekran.sahne.bilesen.SagaCek
import dev.eren.ajanda.ekran.sahne.bilesen.TamamlaDugmesi
import dev.eren.ajanda.ekran.sahne.bilesen.gravurYuvasiOnbellekli
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.bilesen.kagitKaymasi
import dev.eren.ajanda.ekran.sahne.bilesen.kesikCerceve
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.LevhaHali
import dev.eren.ajanda.ekran.sahne.veri.MozaikBicimi
import dev.eren.ajanda.ekran.sahne.veri.MozaikParcasi
import kotlinx.coroutines.delay
import kotlin.math.max

/** Bir parçanın ekrana girişi. */
internal enum class Giris {
    /** Hareketsiz: yerinde. */
    YOK,

    /** Açılış (DEFTER.md §7.1): sırayla (70 ms kademe), 16 dp aşağıdan oturarak. */
    ACILIS,

    /** Yeniden dizde yeni gelen (§5.3): küçükten, eğik. */
    YENI,
}

/**
 * Giriş hareketi. Karar ilk çizimde verilir ve hatırlanır (sonraki yeniden çizimler hareketi yeniden
 * başlatmaz). Hareket azaltılmışsa hiç oynamaz.
 */
@Composable
internal fun Modifier.giris(giris: Giris, sira: Int): Modifier {
    val hareket = Sahne.hareket
    val karar = remember { if (hareket.uzamsal) giris else Giris.YOK }
    val p = remember { Animatable(if (karar == Giris.YOK) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (karar == Giris.ACILIS) delay(ACILIS_ILK_MS + sira * ACILIS_KADEME_MS)
        if (p.value < 1f) p.animateTo(1f, hareket.yay())
    }
    val d = LocalDensity.current
    if (karar == Giris.YOK) return this
    return graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        when (karar) {
            // Kâğıt oturur (DEFTER.md §7.1 "Açılış"): 16 dp aşağıdan, `kagit()` yayıyla; ölçek ve dönme yok.
            Giris.ACILIS -> translationY = (1f - v) * with(d) { 16.dp.toPx() }
            Giris.YENI -> {
                scaleX = 0.5f + 0.5f * v; scaleY = scaleX
                rotationZ = -6f * (1f - v)
            }
            Giris.YOK -> Unit
        }
    }
}

/**
 * Günün mozaiği (SAHNE.md §3.2, §9): taslaklar, sıradaki iş (büyük), ikişer kareler, yoğun günde kompakt
 * satırlar. Her parça kendi anahtarıyla durur; sıra ya da biçim değişince (iş bitti, öneri onaylandı,
 * sıradaki değişti) eski yerinden ve boyundan yenisine kayar ([animateBounds], §5.3 "yeniden diz"); yeni
 * gelen küçükten büyür. İlk çizimde [acilis] ise parçalar sırayla açılış hareketiyle gelir (§5.1).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun BugunMozaik(
    parcalar: List<MozaikParcasi>,
    siradaki: String?,
    hareketler: BugunHareketleri,
    acilis: Boolean,
    onKayit: (BugunKaydi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hareket = Sahne.hareket
    val aralik = Sahne.olcu.aralik
    val gorulen = remember { HashSet<String>() }
    val ilk = remember { booleanArrayOf(true) }
    val diz = remember(hareket) { BoundsTransform { _, _ -> hareket.oturma<Rect>() } }
    LookaheadScope {
        Layout(
            modifier = modifier,
            content = {
                parcalar.forEachIndexed { i, p ->
                    key(p.anahtar) {
                        val g = when {
                            ilk[0] -> if (acilis) Giris.ACILIS else Giris.YOK
                            p.anahtar !in gorulen -> Giris.YENI
                            else -> Giris.YOK
                        }
                        Box(
                            Modifier
                                .then(if (hareket.uzamsal) Modifier.animateBounds(this@LookaheadScope, boundsTransform = diz) else Modifier)
                                .giris(g, i),
                        ) {
                            MozaikParcasiCiz(p, p.anahtar == siradaki, hareketler, onKayit)
                        }
                    }
                }
            },
        ) { olculer, c ->
            val w = c.maxWidth
            val bosluk = aralik.roundToPx()
            val satirAraligi = 8.dp.roundToPx()
            val yerler = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>(olculer.size)
            var y = 0
            var i = 0
            while (i < olculer.size) {
                val b = parcalar[i].bicim
                if (b == MozaikBicimi.KARE && i + 1 < olculer.size && parcalar[i + 1].bicim == MozaikBicimi.KARE) {
                    val sol = (w - bosluk) / 2
                    val a = olculer[i].measure(Constraints.fixedWidth(sol))
                    val s = olculer[i + 1].measure(Constraints.fixedWidth(w - bosluk - sol))
                    yerler += Triple(a, 0, y)
                    yerler += Triple(s, sol + bosluk, y)
                    y += max(a.height, s.height)
                    i += 2
                } else {
                    val p = olculer[i].measure(Constraints.fixedWidth(w))
                    yerler += Triple(p, 0, y)
                    y += p.height
                    i += 1
                }
                if (i < olculer.size) {
                    y += if (b == MozaikBicimi.SATIR && parcalar[i].bicim == MozaikBicimi.SATIR) satirAraligi else bosluk
                }
            }
            layout(w, y) { yerler.forEach { (p, x, py) -> p.place(x, py) } }
        }
    }
    SideEffect {
        ilk[0] = false
        gorulen.clear()
        parcalar.mapTo(gorulen) { it.anahtar }
    }
}

@Composable
private fun MozaikParcasiCiz(p: MozaikParcasi, siradaki: Boolean, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit) {
    when (p.bicim) {
        MozaikBicimi.BUYUK, MozaikBicimi.KARE, MozaikBicimi.GENIS -> AcikLevha(
            p.kayit,
            when (p.bicim) {
                MozaikBicimi.BUYUK -> LevhaBoyu.BUYUK
                MozaikBicimi.KARE -> LevhaBoyu.KARE
                else -> LevhaBoyu.GENIS
            },
            siradaki, h, onKayit,
        )
        MozaikBicimi.TASLAK -> TaslakLevha(p.kayit, h, onKayit)
        MozaikBicimi.TASLAK_GRUBU -> OneriGrubu(p.kayitlar, h, onKayit)
        MozaikBicimi.SATIR -> BugunSatiri(p.kayit, h, onKayit)
    }
}

/** Tamamla / Geri al özel eylemi (TalkBack). */
internal fun SemanticsPropertyReceiver.tamamlaEylemi(k: BugunKaydi, h: BugunHareketleri, levha: Boolean) {
    if (!k.tamamlanabilir) return
    val tamam = k.hal == LevhaHali.BITTI
    customActions = listOf(
        CustomAccessibilityAction(if (tamam) "Yeniden aç" else "Tamamla") { h.tamamla(k, !tamam, levha); true },
    )
}

@Composable
private fun AcikLevha(k: BugunKaydi, boy: LevhaBoyu, siradaki: Boolean, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit) {
    val tamam = h.tamamGorunsun(k)
    val kilitli = h.kilitli(k.anahtar)
    SagaCek(
        etkin = k.tamamlanabilir && !kilitli,
        tamam = tamam,
        sekil = Sahne.olcu.levha,
        onTamamla = { h.tamamla(k, !tamam, levha = true) },
    ) {
        IsKarti(
            baslik = k.baslik,
            altSatir = k.zaman,
            boy = boy,
            onAc = { onKayit(k) },
            cizim = gravurYuvasiOnbellekli(k.cizim),
            kayitId = k.paylasimKimligi,
            isaret = if (k.gecti) "Geçti" else null,
            yikama = h.yikama[k.anahtar] ?: 0f,
            kilitli = kilitli,
            aciklama = k.aciklama + if (siradaki) ", sıradaki iş" else "",
            erisim = { tamamlaEylemi(k, h, levha = true) },
            kose = if (k.tamamlanabilir) {
                {
                    TamamlaDugmesi(
                        tamam, k.baslik, { h.tamamla(k, it, levha = true) },
                        oyukRengi = Sahne.defter.kagitKart,
                        boyut = if (boy == LevhaBoyu.KARE) 42.dp else 46.dp,
                    )
                }
            } else {
                null
            },
        )
    }
}

/** Taslak (karakalem) levha: "Asistan önerdi, …", Onayla / Vazgeç (§3.3, §5.4, §5.5). */
@Composable
private fun TaslakLevha(k: BugunKaydi, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit, modifier: Modifier = Modifier) {
    val cikis = h.cikis[k.anahtar] ?: 0f
    val alfa = h.dugmeAlfa[k.anahtar] ?: 1f
    IsKarti(
        baslik = k.baslik,
        altSatir = listOfNotNull("Asistan önerdi", k.zaman).joinToString(", "),
        boy = LevhaBoyu.GENIS,
        onAc = { onKayit(k) },
        cizim = gravurYuvasiOnbellekli(k.cizim),
        modifier = modifier.graphicsLayer {
            alpha = 1f - cikis
            scaleX = 1f - 0.3f * cikis; scaleY = scaleX
            rotationZ = 4f * cikis
        },
        kayitId = k.paylasimKimligi,
        taslak = true,
        boyama = h.boyama[k.anahtar] ?: Boyama.KARAKALEM,
        kilitli = h.kilitli(k.anahtar),
        aciklama = listOfNotNull(k.baslik, k.zaman).joinToString(", "),
        erisim = {
            customActions = listOf(
                CustomAccessibilityAction("Onayla") { h.onayla(listOf(k)); true },
                CustomAccessibilityAction("Vazgeç") { h.vazgec(k); true },
            )
        },
        kose = {
            Row(Modifier.graphicsLayer { this.alpha = alfa }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HapDugme("Onayla", onClick = { h.onayla(listOf(k)) }, onayDugmesi = true)
                HapDugme("Vazgeç", onClick = { h.vazgec(k) }, dolu = false, onayDugmesi = true)
            }
        },
    )
}

/**
 * Yoğun günde birden çok öneri (DEFTER.md §5.7): tek **aydınger yaprak** (aydınger + doku, 1.5 dp kesikli kurşun
 * kenar, gölgesiz), başlık "Asistanın N önerisi" Besley `kursun`, "Hepsini onayla" birincil düğme; içinde yatay
 * kaydırılan taslak kartlar, her birinde Onayla / Vazgeç (SAHNE.md §9). Kart en çok 300 dp, dar ekranda yaprağın içine
 * sığar; kaydırma penceresi kesikli kenarın içinde biter (kartlar kenarın üstüne binmez).
 */
/**
 * Başlık solda (kalan eni doldurur), düğme sağda, dikey ortalı; başlığın en uzun sözcüğü düğmenin yanına sığmazsa
 * (büyük yazı, dar ekran) düğme başlığın altına, sola yaslı iner: başlık hece hece bölünmez.
 */
@Composable
private fun BaslikVeDugme(modifier: Modifier, icerik: @Composable () -> Unit) {
    Layout(content = icerik, modifier = modifier) { olculer, kisit ->
        val serbest = kisit.copy(minWidth = 0, minHeight = 0)
        val dugme = olculer[1].measure(serbest)
        val kalan = (kisit.maxWidth - dugme.width).coerceAtLeast(0)
        fun orta(bosluk: Int) = (bosluk / 2f).roundToInt()
        if (olculer[0].minIntrinsicWidth(Constraints.Infinity) <= kalan) {
            val baslik = olculer[0].measure(Constraints(minWidth = kalan, maxWidth = kalan))
            val boy = maxOf(baslik.height, dugme.height)
            layout(kisit.maxWidth, boy) {
                baslik.place(0, orta(boy - baslik.height))
                dugme.place(kalan, orta(boy - dugme.height))
            }
        } else {
            val baslik = olculer[0].measure(serbest)
            val ara = 8.dp.roundToPx()
            layout(kisit.maxWidth, baslik.height + ara + dugme.height) {
                baslik.place(0, 0)
                dugme.place(0, baslik.height + ara)
            }
        }
    }
}

@Composable
private fun OneriGrubu(kayitlar: List<BugunKaydi>, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit) {
    val d = Sahne.defter
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(Sahne.olcu.kose)
            .kagitDokusu(zemin = d.aydinger, doku = 0.5f, kayma = remember { kagitKaymasi("oneriler") })
            .kesikCerceve(d.kursun, Sahne.olcu.koseYaricapi.value),
    ) {
        val kartEni = minOf(ONERI_KARTI_EN_COK, maxWidth - ONERI_PAYI * 2)
        Column(Modifier.padding(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BaslikVeDugme(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp)) {
                Metin(
                    "Asistanın ${kayitlar.size} önerisi",
                    stil = Sahne.yazi.levhaGenis,
                    renk = d.kursun,
                    modifier = Modifier.semantics { heading() },
                )
                BirincilDugme("Hepsini onayla", onClick = { h.onayla(kayitlar) }, boy = 40.dp)
            }
            // Kaydırma penceresi kesikli kenarın içinde biter: kaydırılan kartlar kenarın üstüne binmez.
            Row(
                Modifier
                    .padding(horizontal = KESIK_KENAR_PAYI)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = ONERI_PAYI - KESIK_KENAR_PAYI),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                for (k in kayitlar) key(k.anahtar) { TaslakLevha(k, h, onKayit, Modifier.width(kartEni)) }
            }
        }
    }
}

private const val ACILIS_ILK_MS = 140L

/** Kulis `YAZILIS_KADEME_MS` ile aynı (DEFTER.md §7.1). */
private const val ACILIS_KADEME_MS = 70L

private val ONERI_KARTI_EN_COK = 300.dp
private val ONERI_PAYI = 12.dp
private val KESIK_KENAR_PAYI = 3.dp

/** Yoğun günün sırasındaki ve yaklaşan günlerdeki kompakt satır. */
@Composable
internal fun BugunSatiri(k: BugunKaydi, h: BugunHareketleri, onKayit: (BugunKaydi) -> Unit, modifier: Modifier = Modifier) {
    KompaktSatir(
        baslik = k.baslik,
        alt = k.zaman,
        cizim = gravurYuvasiOnbellekli(k.cizim),
        tamam = h.tamamGorunsun(k),
        onAc = { onKayit(k) },
        onTamamla = if (k.tamamlanabilir) { t -> h.tamamla(k, t) } else null,
        modifier = modifier,
        isaret = if (k.gecti && k.hal == LevhaHali.ACIK) "Geçti" else null,
        kilitli = h.kilitli(k.anahtar),
        aciklama = k.aciklama,
        erisim = { tamamlaEylemi(k, h, levha = false) },
    )
}
