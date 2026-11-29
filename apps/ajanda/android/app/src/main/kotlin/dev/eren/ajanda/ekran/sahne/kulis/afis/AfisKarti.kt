package dev.eren.ajanda.ekran.sahne.kulis.afis

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KagitKart
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.notDusme
import kotlin.math.min
import kotlin.math.roundToInt

const val AFIS_KARTI_ETIKETI = "kulis_afis_karti"

/**
 * Haftanın afişi kartı (KULIS.md §5.10): kâğıt kart, en az 168 dp; solda 112 dp genişlikte afişin kendisi küçültülmüş
 * (aynı dizilim, aynı genişlik: tam ekran afiş buradan büyür, §8.7), sağda `afisUst` "Bu haftanın oyunu", `kulisBolum`
 * haftanın adı, `kucuk` tarih. Kartın yeri iskeletin işi ([dev.eren.ajanda.ekran.sahne.kulis.AfisOzeti.ustte]).
 * Haftanın afişi yoksa hiçbir şey çizmez.
 *
 * Dokununca tam ekran afiş açılır ([AfisKatmani]). İlk görünüşte küçük afiş üst ortasından asılmış gibi −6°'den yerine
 * sallanır (`notDusme`), yazılar 60 ms kademeyle gelir; "hareketi azalt"ta yerinde.
 * TalkBack tek düğüm, düğme: "Haftanın afişi. Bu haftanın oyunu: Dakik Kumpanya. 23 ile 29 Kasım arası."
 */
@Composable
fun AfisKarti(baglam: KulisYuvaBaglami) {
    val icerik = remember(baglam.sayfalar) { AfisHesap.icerik(baglam.sayfalar) } ?: return
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val hareket = Sahne.hareket
    val ben = remember { Any() }
    val yer = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val giris = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    var gorunur by remember { mutableStateOf(false) }
    LaunchedEffect(gorunur) {
        if (gorunur && giris.value < 1f) giris.animateTo(1f, hareket.notDusme())
    }
    val okunus = AfisHesap.kartOkunusu(icerik)
    val katmanAc = baglam.katmanAc
    val ac = {
        AfisGecisi.kalk(ben, yer[0])
        katmanAc(AFIS_KATMANI)
    }
    val kayma = with(LocalDensity.current) { 8.dp.toPx() }
    val golge = r.golge
    KagitKart(
        Modifier
            .fillMaxWidth()
            .testTag(AFIS_KARTI_ETIKETI)
            .onVisibilityChanged(minFractionVisible = 0.5f) { if (it) gorunur = true }
            .clickable(onClickLabel = AfisMetni.AFISI_AC, role = Role.Button, onClick = ac)
            .clearAndSetSemantics {
                contentDescription = okunus
                role = Role.Button
                onClick(AfisMetni.AFISI_AC) { ac(); true }
            },
    ) {
        Layout(
            contents = listOf(
                {
                    // Küçük afiş kartın üstüne iğnelenmiş: kenardan 10 dp içeride, −2° eğik, hafif gölgeli.
                    Box(Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.onGloballyPositioned { yer[0] = it }) {
                            AfisMinyaturu(
                                icerik,
                                Modifier.graphicsLayer {
                                    val g = giris.value
                                    rotationZ = AfisOlcu.KUCUK_EGIM - 6f * (1f - g)
                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                    alpha = if (AfisGecisi.gizli(ben)) 0f else 1f
                                    shadowElevation = 3.dp.toPx()
                                    shape = KUCUK_KOSE
                                    ambientShadowColor = golge
                                    spotShadowColor = golge
                                },
                            )
                        }
                    }
                },
                {
                    Column(
                        Modifier.padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Metin(
                                AfisMetni.BU_HAFTANIN_OYUNU,
                                Modifier.kartKademesi({ giris.value }, 0, kayma),
                                stil = y.afisUst,
                                renk = r.kursun,
                            )
                            Spacer(Modifier.height(4.dp))
                            SigdiranBaslik(
                                icerik.ad,
                                y.kulisBolum,
                                r.murekkep,
                                Modifier.kartKademesi({ giris.value }, 1, kayma),
                                enKucuk = 15,
                                satirSiniri = 3,
                            )
                        }
                        Metin(
                            icerik.tarih,
                            Modifier.padding(top = 8.dp).kartKademesi({ giris.value }, 2, kayma),
                            stil = y.kucuk,
                            renk = r.kursun,
                            satirSiniri = 1,
                        )
                    }
                },
            ),
        ) { (minyatur, yazilar), c ->
            val w = c.maxWidth
            val mw = KUCUK_RESIM_GENISLIGI.roundToPx().coerceAtMost(w / 2)
            val enAz = KART_YUKSEKLIGI.roundToPx()
            val pY = yazilar.first().measure(Constraints(minWidth = w - mw, maxWidth = w - mw, minHeight = enAz))
            val h = pY.height
            val pM = minyatur.first().measure(Constraints.fixed(mw, h))
            layout(w, h) {
                pM.place(0, 0)
                pY.place(mw, 0)
            }
        }
    }
}

private val KUCUK_RESIM_GENISLIGI = 112.dp
private val KART_YUKSEKLIGI = 168.dp
private val KUCUK_KOSE = RoundedCornerShape(2.dp)

/** Kart yazılarının girişi: [giris] 0 → 1 (yayın aşması dahil), öğe başına 60 ms'lik pay. */
private fun Modifier.kartKademesi(giris: () -> Float, i: Int, kayma: Float): Modifier = graphicsLayer {
    val g = giris()
    val k = ((g - i * 0.12f) / 0.76f).coerceAtMost(1.15f)
    alpha = k.coerceIn(0f, 1f)
    translationY = (1f - k) * kayma
}

/**
 * Afişin kendisi, verilen yere sığacak kadar küçültülmüş: tam ekranla aynı genişlikte dizilir (satırlar aynı yerden
 * kırılır) ve ölçeklenir; boyu küçültülmüş afişin boyudur (gölge ve uçuşun kaynağı tam afişe oturur). Dekoratif (kart
 * kendi okunuşunu verir).
 */
@Composable
private fun AfisMinyaturu(icerik: AfisIcerigi, modifier: Modifier) {
    val gen = afisGenisligi()
    Layout(
        content = { AfisKagidi(icerik, gen, resimOrneklemesi = 4) },
        modifier = modifier.clearAndSetSemantics {},
    ) { olculer, c ->
        val gpx = gen.roundToPx()
        val p = olculer.first().measure(Constraints(minWidth = gpx, maxWidth = gpx))
        val k = min(c.maxWidth / p.width.toFloat(), c.maxHeight / p.height.toFloat())
        layout((p.width * k).roundToInt(), (p.height * k).roundToInt()) {
            p.placeWithLayer(0, 0) {
                scaleX = k
                scaleY = k
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}
