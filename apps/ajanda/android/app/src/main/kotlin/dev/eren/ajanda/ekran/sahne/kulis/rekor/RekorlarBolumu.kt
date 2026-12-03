package dev.eren.ajanda.ekran.sahne.kulis.rekor

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KagitKart
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisOlcu
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.tema.damgaIn
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Rekorlar ve seriler (KULIS.md §5.9): kullanıcının kendi rekorları ve süren serileri, bir kayıt kartına basılmış
 * damgalar olarak; kart yatay kayar (kâğıdın kenarına dek taşar, ilk damga metinle hizalı). Bugün kırılan rekor ilk
 * görüldüğünde damgalanır (§8.6): yukarıdan iner (1.6 → 1, 140 ms), kâğıda değdiği an `Confirm` titreşimi, mürekkep
 * hafifçe yayılır, kart 1 dp çöküp yaylanır. Aynı rekor bir daha damgalanmaz ([DamgaDefteri]); "hareketi azalt"ta
 * damga yerinde durur, titreşim kalır (§9).
 *
 * Hiç damga yoksa bölüm hiçbir şey çizmez (başlık da yok; yükseklik sıfır, iskelet boşluk koymaz).
 * Bağlama: `KulisYuvalari(rekorlar = { RekorlarBolumu(it) })`.
 */
@Composable
fun RekorlarBolumu(baglam: KulisYuvaBaglami) {
    val gun = baglam.gun
    val s = baglam.sayfalar
    val damgalar = remember(gun.tarih, gun.bugunMu, gun.rekorlar, s.rekorlar, s.seriler) {
        RekorHesap.damgalar(gun.tarih, gun.bugunMu, gun.rekorlar, s.rekorlar, s.seriler)
    }
    if (damgalar.isEmpty()) return
    KulisBolumu(KulisMetin.REKORLAR_VE_SERILER, Modifier.testTag(REKORLAR_ETIKETI)) { DamgaSeridi(damgalar) }
}

/** Damgaların kartı ve yatay şeridi (§5.9: 112 dp damga, 12 dp ara). */
@Composable
internal fun DamgaSeridi(damgalar: List<DamgaModeli>, modifier: Modifier = Modifier) {
    val hareket = Sahne.hareket
    val defter = rememberDamgaDefteri()
    val titresim = rememberDamgaTitresimi()
    val kart = remember { Animatable(0f) }
    val kapsam = rememberCoroutineScope()
    // Büyük yazıda damga da büyür (içindeki yazılar damgaya oranlı); en çok 1.5 kat.
    val kat = LocalDensity.current.fontScale.coerceIn(1f, EN_BUYUK_KAT)
    val boyut = DAMGA * kat
    Box(
        modifier
            .fillMaxWidth()
            .yanlaraTas(KulisOlcu.KENAR)
            .testTag(SERIT_ETIKETI)
            .horizontalScroll(rememberScrollState()),
    ) {
        // Kart arkada, damgalar onun üstünde ama içinde değil: inen damga (1.6 kat) kartın kenarında kırpılmasın.
        Box(
            Modifier
                .padding(horizontal = KulisOlcu.KENAR, vertical = UST_ALT_PAY)
                .graphicsLayer { translationY = kart.value * density },
        ) {
            KagitKart(Modifier.matchParentSize()) {}
            Row(
                Modifier.padding(horizontal = ARA, vertical = ARA + KAYMA_PAYI),
                horizontalArrangement = Arrangement.spacedBy(ARA),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (d in damgalar) {
                    key(d.anahtar) {
                        DamgaYeri(d, boyut, defter, titresim, hareket) {
                            kapsam.launch {
                                kart.snapTo(KART_COKMESI_DP)
                                kart.animateTo(0f, hareket.kagitHizli())
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Bir damga ve (tazeyse) ilk görüşteki vuruşu. */
@Composable
private fun DamgaYeri(
    d: DamgaModeli,
    boyut: Dp,
    defter: DamgaDefteri,
    titresim: DamgaTitresimi,
    hareket: SahneHareket,
    kartiSars: () -> Unit,
) {
    val renk = damgaRengi(d.tur, Sahne.kulisRenk)
    val vurus = remember(d.anahtar) { DamgaVurusu(bekliyor = d.taze && !defter.vurulduMu(d.anahtar), azalt = hareket.azalt) }
    val kapsam = rememberCoroutineScope()
    var gorunur by remember { mutableStateOf(false) }
    if (vurus.bekliyor) {
        LaunchedEffect(gorunur) {
            if (!gorunur || vurus.basladi) return@LaunchedEffect
            // Göz bölüme varsın (kaydırma dursun); bu arada görünmez olursa beklemek iptal olur.
            delay(ILK_GORUS_MS)
            vurus.basladi = true
            defter.isle(d.anahtar)
            kapsam.launch {
                vurus.vur(hareket) {
                    titresim.titret()
                    kartiSars()
                }
            }
        }
    }
    KayitDamgasi(
        d,
        boyut,
        renk,
        Modifier
            .offset(y = d.kayma.dp)
            .testTag(damgaEtiketi(d.anahtar))
            .then(if (vurus.bekliyor) Modifier.onVisibilityChanged(minFractionVisible = GORUNURLUK_ESIGI) { gorunur = it } else Modifier),
        olcek = { vurus.olcek.value },
        gorunurluk = { vurus.gorunurluk.value },
        murekkep = { vurus.murekkep.value },
    )
}

/** Rekor kırmızı kalem (§3.2), seri mürekkep: iki ayrı ıstampa. Ayrımı renk tek başına taşımaz, üst yay da söyler. */
internal fun damgaRengi(t: DamgaTuru, r: KulisRenkleri): Color = when (t) {
    DamgaTuru.REKOR -> r.kirmiziKalem.copy(alpha = 0.88f)
    DamgaTuru.SERI -> r.murekkep.copy(alpha = 0.82f)
}

/**
 * Bir taze damganın vuruşu (§8.6). [bekliyor]: taze ve daha önce vurulmamış; görünür olunca [vur]. Tam harekette
 * vurulana dek görünmez (1.6 kat, saydam); "hareketi azalt"ta baştan yerindedir, vuruşta yalnız titreşim olur.
 */
@Stable
internal class DamgaVurusu(val bekliyor: Boolean, azalt: Boolean) {
    var basladi = false
    val olcek = Animatable(if (bekliyor && !azalt) ILK_OLCEK else 1f)
    val gorunurluk = Animatable(if (bekliyor && !azalt) 0f else 1f)
    val murekkep = Animatable(1f)

    /** [temas]: damga kâğıda değdi (titreşim, kartın çökmesi). */
    suspend fun vur(h: SahneHareket, temas: () -> Unit) {
        if (h.azalt) {
            olcek.snapTo(1f)
            gorunurluk.snapTo(1f)
            temas()
            return
        }
        coroutineScope {
            launch { gorunurluk.animateTo(1f, h.damgaIn()) }
            olcek.animateTo(1f, h.damgaIn())
        }
        temas()
        murekkep.animateTo(MUREKKEP_YAYILMASI, h.yumusak(MUREKKEP_MS))
    }
}

/** Şerit, kâğıdın yan boşluğunu ([tasma]) iki yandan aşar: kaydırılınca damgalar ekranın kenarına dek gider. */
private fun Modifier.yanlaraTas(tasma: Dp): Modifier = layout { olculebilir, k ->
    if (!k.hasBoundedWidth) {
        val p = olculebilir.measure(k)
        return@layout layout(p.width, p.height) { p.place(0, 0) }
    }
    val ek = tasma.roundToPx()
    val g = k.maxWidth + 2 * ek
    val p = olculebilir.measure(k.copy(minWidth = g, maxWidth = g))
    layout(k.maxWidth, p.height) { p.place(-ek, 0) }
}

fun damgaEtiketi(anahtar: String) = "kulis_damga_$anahtar"

const val REKORLAR_ETIKETI = "kulis_rekorlar"
const val SERIT_ETIKETI = "kulis_rekor_seridi"

internal val DAMGA = 112.dp
internal val ARA = 12.dp

/** Kartın üstü ve altı: gölge ve inen damganın taşması için (kaydırma kabı yan eksende ~15 dp daha taşırır). */
private val UST_ALT_PAY = 8.dp
private val KAYMA_PAYI = 3.dp
internal const val EN_BUYUK_KAT = 1.5f
internal const val ILK_OLCEK = 1.6f
internal const val MUREKKEP_YAYILMASI = 1.03f
private const val MUREKKEP_MS = 160
private const val KART_COKMESI_DP = 1f

/** İlk görüş: damga bu kadar ms görünür kalınca vurulur. */
internal const val ILK_GORUS_MS = 240L
private const val GORUNURLUK_ESIGI = 0.9f
