package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKart
import dev.eren.ajanda.ekran.sahne.bilesen.PlakaDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.kagitGolgesi
import dev.eren.ajanda.ekran.sahne.bilesen.plakaRenkleri
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.cizim.GravurTakimi
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.delay

/**
 * Bir ekin görseli. Gerçeği `dev.eren.ajanda.ek.EkGorseli(ekId, contentDescription, modifier, kirp)`'tir (fotoğraf
 * hattı başka dilimde; bu dilim yazılırken depoda yoktu). Form bu yuvayı alır; verilmezse [GeciciEkGorseli] çizer.
 */
typealias EkGorseliYuvasi = @Composable (ekId: String, aciklama: String?, modifier: Modifier) -> Unit

/**
 * Geçici görsel: dosyayı açmaz; kimlikten kararlı, iki tonlu bir yüzey ve ufuk çizgisi çizer ki fotoğraf yerleşimi
 * (kapak, şerit, büyütme) gerçek hat gelmeden görülebilsin.
 */
@Composable
fun GeciciEkGorseli(ekId: String, aciklama: String?, modifier: Modifier) {
    val renkler = remember(ekId) {
        val h = ekId.hashCode()
        val tonlar = listOf(
            Color(0xFF7FA7C9) to Color(0xFF2F4F6B), Color(0xFFE2B07A) to Color(0xFF7A4A24),
            Color(0xFF9CC5A1) to Color(0xFF2E5B3A), Color(0xFFD9A3B7) to Color(0xFF6B2E45),
        )
        tonlar[Math.floorMod(h, tonlar.size)]
    }
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(renkler.first, renkler.second)))
            .then(if (aciklama == null) Modifier.clearAndSetSemantics { } else Modifier),
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxSize(0.42f)
                .clip(RoundedCornerShape(topStartPercent = 100, topEndPercent = 100))
                .background(renkler.second.copy(alpha = 0.55f)),
        )
    }
}

/**
 * Yeni kayıt sahnesi (DEFTER.md §6.6): önerilen gravür plakada (1 px `kursun` %35 plaka izi, 8 dp pay). Başlık
 * yazıldıkça öneri değişince eski gravür 160 ms solar, yenisi kurşundan mürekkebe 300 ms'de basılır (mürekkeple
 * geçmenin kısa hâli); aynı gravür kalırsa hiçbir şey oynamaz. Döngüsel hareket yok (gravür durağandır, §3.5).
 * Kapak fotoğrafsa fotoğraf sahneyi kaplar (yapıştırılmış baskı), gravür sol altta 64 dp, −6° pul olur (§5.6).
 *
 * Gravür süstür (TalkBack okumaz); anlamı başlık taşır.
 */
@Composable
internal fun FormSahnesi(
    cizim: String,
    takim: LevhaTakimi,
    kapak: String?,
    ekGorseli: EkGorseliYuvasi,
    ilkGiris: Boolean,
    modifier: Modifier = Modifier,
) {
    val hareket = Sahne.hareket
    Box(modifier.clearAndSetSemantics { }) {
        AnimatedContent(
            targetState = kapak,
            transitionSpec = { fadeIn(hareket.solma(240)) togetherWith fadeOut(hareket.solma(240)) },
            label = "kapak",
            modifier = Modifier.fillMaxSize(),
        ) { k ->
            if (k == null) {
                DegisenGravur(cizim, takim, ilkGiris, Modifier.fillMaxSize())
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .kagitGolgesi(2.dp, FOTO_KOSESI)
                        .clip(FOTO_KOSESI)
                        .background(Sahne.defter.aydinger)
                        .padding(5.dp),
                ) {
                    ekGorseli(k, null, Modifier.fillMaxSize())
                    KapakKarartmasi()
                    GravurEtiketi(cizim, takim)
                }
            }
        }
    }
}

private val FOTO_KOSESI = RoundedCornerShape(2.dp)

@Composable
private fun DegisenGravur(cizim: String, takim: LevhaTakimi, ilkGiris: Boolean, modifier: Modifier) {
    val hareket = Sahne.hareket
    val d = Sahne.defter
    val pr = plakaRenkleri()
    // İlk gravür açılışta yerinde durur (form kâğıt olarak kayarak gelir, §7.1); sonrakiler kurşundan basılır.
    val ilk = remember { booleanArrayOf(true) }
    Box(
        modifier
            .then(if (pr.acikBaski) Modifier.background(pr.kagit) else Modifier)
            .border(1.dp, d.kursun.copy(alpha = 0.35f)),
    ) {
        AnimatedContent(
            targetState = GravurTakimi.gravurAnahtari(cizim),
            transitionSpec = { fadeIn(hareket.solma(160)) togetherWith fadeOut(hareket.solma(160)) },
            label = "gravur",
            modifier = Modifier.fillMaxSize().padding(8.dp),
        ) { anahtar ->
            val acilis = remember { ilk[0].also { ilk[0] = false } }
            val oyna = hareket.uzamsal && !acilis
            val p = remember { Animatable(if (oyna) 0f else 1f) }
            LaunchedEffect(Unit) { if (p.value < 1f) p.animateTo(1f, tween(BASKI_MS, easing = SahneHareket.YUMUSAK)) }
            GravurPlakasi(
                anahtar,
                PlakaDurumu(takim, p.value, canli = false, murekkep = if (pr.acikBaski) pr.murekkep else Color.Unspecified),
            )
        }
    }
}

/** Yeni gravürün basılışı: mürekkeple geçmenin kısa hâli (DEFTER.md §6.6). */
private const val BASKI_MS = 300

/** Fotoğraf kapakta gravür pulu: 64 dp kâğıt kart, −6°, `golge1`; hafif büyükten oturur (ilkGiris yok sayılır). */
@Composable
private fun BoxScope.GravurEtiketi(cizim: String, takim: LevhaTakimi) {
    val hareket = Sahne.hareket
    val p = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(160)
            p.animateTo(1f, hareket.yay())
        }
    }
    val pr = plakaRenkleri()
    KagitKart(
        Modifier
            .align(Alignment.BottomStart)
            .padding(10.dp)
            .size(64.dp)
            .graphicsLayer {
                val v = p.value
                alpha = v.coerceIn(0f, 1f)
                val s = 1.14f - 0.14f * v
                scaleX = s
                scaleY = s
            },
        egim = -6f,
        zemin = if (pr.acikBaski) pr.kagit else Sahne.defter.kagitKart,
    ) {
        Box(Modifier.fillMaxSize().padding(6.dp)) {
            GravurPlakasi(cizim, PlakaDurumu(takim, 1f, canli = false, pul = true, murekkep = if (pr.acikBaski) pr.murekkep else Color.Unspecified))
        }
    }
}
