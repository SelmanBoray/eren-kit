package dev.eren.ajanda.ekran.sahne.kulis.kadro

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

/** Simgenin kutusu (§5.7: 32 dp, `PackageManager`'dan gerçek görsel). */
internal val SIMGE_BOYU = 32.dp

/**
 * Uygulama simgeleri: `PackageManager`'dan bir kez okunur, piksel boyuna göre önbellekte durur. Paket bulunamazsa
 * (kaldırılmış, ya da Android 11+ paket görünürlüğü yüzünden görünmüyor) "yok" diye önbelleğe yazılır.
 */
internal object UygulamaSimgeleri {
    private sealed interface Kayit
    private class Var(val resim: ImageBitmap) : Kayit
    private data object Yok : Kayit

    private val onbellek = LruCache<String, Kayit>(48)
    private val okunan = AtomicInteger(0)

    /** Okunmakta olan simge sayısı (testler yüklenmeyi bekler). */
    val bekleyen: Int get() = okunan.get()

    private fun anahtar(paket: String, px: Int) = "$paket@$px"

    /** Önbellekteyse: simge ya da `null` (yok). Hiç okunmadıysa [Okunmadi]. */
    fun bak(paket: String, px: Int): Any? = when (val k = onbellek.get(anahtar(paket, px))) {
        null -> Okunmadi
        is Var -> k.resim
        Yok -> null
    }

    /** [paket]'in simgesi (herhangi bir boyda) okundu mu (testler yüklenmeyi bekler). */
    fun okunduMu(paket: String): Boolean = onbellek.snapshot().keys.any { it.startsWith("$paket@") }

    /** Önbelleği boşaltır (paket kurulunca ya da kaldırılınca; testler arasında). */
    fun temizle() = onbellek.evictAll()

    /** Okunmadı işareti ([bak]). */
    object Okunmadi

    /** Simgeyi okur (ana iş parçacığında çağırma). */
    fun oku(pm: PackageManager, paket: String, px: Int): ImageBitmap? {
        okunan.incrementAndGet()
        try {
            val resim = try {
                val d = pm.getApplicationIcon(paket)
                val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                d.setBounds(0, 0, px, px)
                d.draw(Canvas(b))
                b.asImageBitmap()
            } catch (e: PackageManager.NameNotFoundException) {
                null
            } catch (e: RuntimeException) {
                null
            }
            onbellek.put(anahtar(paket, px), if (resim != null) Var(resim) else Yok)
            return resim
        } finally {
            okunan.decrementAndGet()
        }
    }
}

/**
 * Satırın simgesi (32 dp). Simge arka planda okunur ve gelince `solma` ile belirir; uygulama bulunamazsa yerine
 * baskı harfi: kâğıt kart zeminde Besley baş harf (dizgideki büyük ilk harf gibi). Dekoratiftir (TalkBack'e kapalı;
 * ad satırın okunuşunda).
 */
@Composable
internal fun UygulamaSimgesi(paket: String, basHarf: String, modifier: Modifier = Modifier) {
    // Bilgisayar satırı: simge taşınmaz (KULIS-KAYNAKLAR.md §7.3), hemen baskı harfi.
    if (paket.startsWith(dev.eren.ajanda.ekran.sahne.kulis.halka.PC_PAKET_ONEKI)) {
        Box(modifier.size(SIMGE_BOYU).clearAndSetSemantics { }, contentAlignment = Alignment.Center) { BaskiHarfi(basHarf) }
        return
    }
    val pm = LocalContext.current.packageManager
    val px = with(LocalDensity.current) { SIMGE_BOYU.roundToPx() }
    val hareket = Sahne.hareket
    val ilk = remember(paket, px) { UygulamaSimgeleri.bak(paket, px) }
    val durum by produceState(initialValue = ilk, paket, px) {
        if (value === UygulamaSimgeleri.Okunmadi) value = withContext(Dispatchers.IO) { UygulamaSimgeleri.oku(pm, paket, px) }
    }
    // Önbellekten gelen simge hemen tam; sonradan gelen solarak.
    val gorunurluk = remember(paket, px) { Animatable(if (ilk === UygulamaSimgeleri.Okunmadi) 0f else 1f) }
    LaunchedEffect(durum) {
        if (durum !== UygulamaSimgeleri.Okunmadi) gorunurluk.animateTo(1f, hareket.solma())
    }
    Box(
        modifier
            .size(SIMGE_BOYU)
            .clearAndSetSemantics { }
            .graphicsLayer { alpha = gorunurluk.value },
        contentAlignment = Alignment.Center,
    ) {
        when (val d = durum) {
            UygulamaSimgeleri.Okunmadi -> Unit
            is ImageBitmap -> Image(d, contentDescription = null, modifier = Modifier.fillMaxSize())
            else -> BaskiHarfi(basHarf)
        }
    }
}

/** Simgesi bulunamayan uygulamanın yeri: kâğıt kartta baş harf. Yazı ölçeğiyle büyümez (simge gibi sabit). */
@Composable
private fun BaskiHarfi(harf: String) {
    val r = Sahne.kulisRenk
    val boy = with(LocalDensity.current) { 17.dp.toSp() }
    Box(
        Modifier
            .fillMaxSize()
            .clip(KulisKose)
            .background(r.kagitKart)
            .border(1.dp, r.kursun.copy(alpha = 0.35f), KulisKose),
        contentAlignment = Alignment.Center,
    ) {
        Metin(
            harf,
            stil = Sahne.kulisYazi.kulisBolum.copy(fontSize = boy, lineHeight = boy, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified, textAlign = TextAlign.Center),
            renk = r.murekkep,
            satirSiniri = 1,
        )
    }
}
