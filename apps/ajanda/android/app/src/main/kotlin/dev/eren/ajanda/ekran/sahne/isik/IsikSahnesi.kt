package dev.eren.ajanda.ekran.sahne.isik

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Bugün ekranının kök kutusu. Eskiden içeriğin arkasına günün göğünü (saatle renklenen yıkama, parıltı, yıldızlar)
 * düşürür, levhalara güneşin karşısına gölge verirdi; defterde ikisi de kalktı (DEFTER.md §6.2): sayfa kâğıttır, kâğıt
 * gölgesi sabittir. Işığın bütün görüntüsü artık başın altındaki [GunSeridi]'ndedir (gök madalyonu ve saat cetveli).
 *
 * Kök olarak kalır ki ışık açılıp kapansa da (dakika ilerlese de) ağaç aynı kalsın: içerik yeniden kurulmaz, kaydırma
 * yeri korunur. [isik] ne olursa olsun zemine hiçbir şey çizmez; TalkBack ağacına düğüm eklemez.
 */
@Composable
fun IsikSahnesi(
    @Suppress("UNUSED_PARAMETER") isik: Isik,
    modifier: Modifier = Modifier,
    icerik: @Composable BoxScope.() -> Unit,
) {
    Box(modifier, content = icerik)
}

/** [an]'ın ışığı, an değişene dek hatırlanır. */
@Composable
fun rememberGunIsigi(an: ZonedDateTime, konum: Konum = Konum.TURKIYE_ORTASI): Isik =
    remember(an, konum) { gunIsigi(an, konum) }

/**
 * Dakikada bir ilerleyen an: [saat] dışarıdan verilir (uygulamada sistem saati, testte sabit an). Yalnız ekran
 * görünürken (yaşam döngüsü STARTED) sayar; öne gelince hemen tazelenir. Dönen an dakikaya kırpılmıştır.
 */
@Composable
fun rememberDakikaAni(saat: () -> ZonedDateTime): ZonedDateTime {
    val guncelSaat by rememberUpdatedState(saat)
    var an by remember { mutableStateOf(saat().truncatedTo(ChronoUnit.MINUTES)) }
    val yasam by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val gorunur = yasam.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(gorunur) {
        if (!gorunur) return@LaunchedEffect
        while (true) {
            val simdi = guncelSaat()
            an = simdi.truncatedTo(ChronoUnit.MINUTES)
            val kalanMs = 60_000L - (simdi.second * 1_000L + simdi.nano / 1_000_000L)
            delay(kalanMs.coerceIn(1_000L, 60_000L))
        }
    }
    return an
}
