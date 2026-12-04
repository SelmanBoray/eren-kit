package dev.eren.ajanda.ekran.sahne.ekranlar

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
import dev.eren.ajanda.ekran.sahne.cizim.KayitCizimi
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
 * Yeni kayıt sahnesi (SAHNE.md §3.8, §5.11): önerilen çizim canlı oynar. Çizim değişince yeni çizim saydam, 0.4 ölçek ve
 * −14°'den yerine yaylanır, eskisi solar; aynı çizim kalırsa hiçbir şey oynamaz. [ilkGiris]: açılışta çizim 0.5'ten
 * gelir (200 ms gecikme). Kapak fotoğrafsa fotoğraf sahneyi kaplar, çizim sol altta −6° eğik etiket olur (§3.7, §5.8).
 *
 * Çizim süstür (TalkBack okumaz); anlamı başlık taşır.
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
            transitionSpec = { kapakGecisi(hareket.uzamsal, hareket) },
            label = "kapak",
            modifier = Modifier.fillMaxSize(),
        ) { k ->
            if (k == null) {
                Box(Modifier.fillMaxSize()) { DegisenCizim(cizim, takim, ilkGiris, Modifier.fillMaxSize()) }
            } else {
                Box(Modifier.fillMaxSize()) {
                    ekGorseli(k, null, Modifier.fillMaxSize().clip(Sahne.olcu.levha))
                    CizimEtiketi(cizim, takim)
                }
            }
        }
    }
}

private fun kapakGecisi(uzamsal: Boolean, hareket: dev.eren.ajanda.ekran.sahne.tema.SahneHareket): ContentTransform =
    if (!uzamsal) {
        fadeIn(hareket.solma()) togetherWith fadeOut(hareket.solma())
    } else {
        (fadeIn(hareket.yumusak(520)) + scaleIn(hareket.yumusak(520), initialScale = 1.12f)) togetherWith fadeOut(hareket.solma(300))
    }

@Composable
private fun DegisenCizim(cizim: String, takim: LevhaTakimi, ilkGiris: Boolean, modifier: Modifier) {
    val hareket = Sahne.hareket
    // İlk çizim açılış girişini, sonrakiler öneri girişini oynar (sahnenin ömrü boyunca bir kez).
    val ilk = remember { booleanArrayOf(true) }
    AnimatedContent(
        targetState = cizim,
        transitionSpec = { EnterTransition.None togetherWith fadeOut(hareket.solma(200)) + scaleOut(hareket.oturma(), targetScale = 0.8f) },
        label = "cizim",
        modifier = modifier,
    ) { anahtar ->
        val acilis = remember { ilk[0].also { ilk[0] = false } }
        val oyna = hareket.uzamsal && (!acilis || ilkGiris)
        val p = remember { Animatable(if (oyna) 0f else 1f) }
        LaunchedEffect(Unit) {
            if (p.value < 1f) {
                if (acilis) delay(200)
                p.animateTo(1f, hareket.yay())
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val v = p.value
                    alpha = v.coerceIn(0f, 1f)
                    val bas = if (acilis) 0.5f else 0.4f
                    val s = bas + (1f - bas) * v
                    scaleX = s
                    scaleY = s
                    rotationZ = if (acilis) 0f else -14f * (1f - v)
                },
        ) {
            KayitCizimi(anahtar, ilerleme = 1f, takim = takim, canli = true, modifier = Modifier.fillMaxSize())
        }
    }
}

/** Fotoğraf kapakta çizim etiketi: 76 dp kare, köşe 22, `b` zemin, 8 dp iç pay, −6°; 0 ölçek ve +30°'den gelir. */
@Composable
private fun BoxScope.CizimEtiketi(cizim: String, takim: LevhaTakimi) {
    val hareket = Sahne.hareket
    val p = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(160)
            p.animateTo(1f, hareket.yay())
        }
    }
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .padding(14.dp)
            .size(76.dp)
            .graphicsLayer {
                scaleX = p.value
                scaleY = p.value
                rotationZ = 30f + (-6f - 30f) * p.value
            }
            .clip(RoundedCornerShape(22.dp))
            .background(takim.zemin)
            .padding(8.dp),
    ) {
        KayitCizimi(cizim, ilerleme = 1f, takim = takim, canli = false, modifier = Modifier.fillMaxSize())
    }
}
