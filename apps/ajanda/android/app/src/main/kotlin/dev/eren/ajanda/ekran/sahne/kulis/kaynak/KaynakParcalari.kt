package dev.eren.ajanda.ekran.sahne.kulis.kaynak

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.eren.ajanda.ekran.sahne.kulis.Gravur
import dev.eren.ajanda.ekran.sahne.kulis.KagitKart
import dev.eren.ajanda.ekran.sahne.kulis.KulisDugmesi
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.tema.kagit
import dev.eren.ajanda.ekran.sahne.tema.kagitHizli
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.gozlem.Kaynak
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Gravürün kâğıt üstündeki genişliği ve yazının başladığı yer (§5.11: 56 dp gravür). */
private val GRAVUR = 56.dp
private val ARALIK = 14.dp
private val ICERDEN = GRAVUR + ARALIK

/** Toplanmayan kaynağın gravürü: mürekkebi solmuş (yazı da söyler; renk tek başına anlam taşımaz, §12). */
private const val SOLGUN = 0.38f

@DrawableRes
internal fun gravuru(k: Kaynak): Int = when (k) {
    Kaynak.AJANDA -> KulisGorselleri.KAYNAK_DEFTER
    Kaynak.EKRAN -> KulisGorselleri.KAYNAK_SAAT
    Kaynak.ADIM -> KulisGorselleri.KAYNAK_ADIM
    Kaynak.SARJ -> KulisGorselleri.KAYNAK_PIL
    // Çalan medyanın kendi gravürü henüz yok: suflör gravürü (sahnenin altından dinleyen) kullanılır.
    Kaynak.MEDYA -> KulisGorselleri.SUFLER
    // Bildirimlerin kendi gravürü henüz yok: suflör gravürü.
    Kaynak.BILDIRIM -> KulisGorselleri.SUFLER
    // Bilgisayar kullanımı da "nerede ne kadar kaldın"dır: telefon kullanımının saat gravürü (yeni gravür yok).
    Kaynak.PC -> KulisGorselleri.KAYNAK_SAAT
}

/**
 * Bir kaynak satırı (§5.11): kâğıt kart, en az 72 dp; solda 56 dp gravür, ad (`satirAd`) ve açıklama (`govde` kurşun),
 * altında durum (`kucuk`); sağda anahtar ya da "her zaman açık"; izin düğmesi yazının altında (geniş düğme yazıyı
 * daraltmasın). İlk görünüşte kâğıt gibi yerine oturur (§8.1 `kagit`, 70 ms kademe); hâl değişince denetim ve durum
 * solarak yer değiştirir, gravürün mürekkebi dolar ya da solar.
 */
@Composable
internal fun KaynakKarti(
    satir: KaynakSatiri,
    sira: Int,
    kademe: Kademe,
    izniGeldi: Boolean,
    mesgul: Boolean,
    onAnahtar: (Boolean) -> Unit,
    onDenetim: () -> Unit,
    onGeriAl: () -> Unit,
    onAltAnahtar: (Boolean) -> Unit = {},
    onIkinciDugme: () -> Unit = {},
    girisOynasin: Boolean = true,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val h = Sahne.hareket
    val k = satir.kaynak
    var oynadi by rememberSaveable(k) { mutableStateOf(false) }
    val giris = remember { Animatable(if (h.azalt || oynadi || !girisOynasin) 1f else 0f) }
    var gorunur by remember { mutableStateOf(false) }
    LaunchedEffect(gorunur) {
        if (!gorunur || oynadi || h.azalt || !girisOynasin) return@LaunchedEffect
        oynadi = true
        delay(kademe.al(withFrameMillis { it }))
        giris.animateTo(1f, h.kagit())
    }
    val egim = if (sira % 2 == 0) -1.1f else 0.9f
    val murekkep by animateFloatAsState(if (satir.murekkepli) 1f else SOLGUN, h.yumusak(600), label = "murekkep")

    KagitKart(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .onVisibilityChanged(minFractionVisible = 0.3f) { if (it) gorunur = true }
            .graphicsLayer {
                val g = giris.value
                alpha = g.coerceIn(0f, 1f)
                translationY = (1f - g) * 18.dp.toPx()
                rotationZ = (1f - g) * egim
            }
            .testTag(kaynakSatiriEtiketi(k)),
    ) {
        Column(Modifier.fillMaxWidth()) {
            val anahtarli = satir.denetim == Denetim.ANAHTAR
            // Büyük yazıda ya da dar ekranda sağ sütun yazıyı boğar: "her zaman açık" adın altına iner (§12).
            val sutunDar = LocalDensity.current.fontScale >= 1.3f || LocalConfiguration.current.screenWidthDp < 360
            val ust = Modifier
                .fillMaxWidth()
                .then(
                    if (anahtarli) {
                        Modifier
                            .toggleable(value = satir.acik, enabled = !mesgul, role = Role.Switch, onValueChange = onAnahtar)
                            .semantics {
                                stateDescription = if (satir.acik) KaynakMetni.ACIK else KaynakMetni.KAPALI_DURUM
                            }
                    } else {
                        Modifier.semantics(mergeDescendants = true) {}
                    },
                )
                .then(if (anahtarli) Modifier.testTag(kaynakDenetimiEtiketi(k)) else Modifier)
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = when {
                    satir.denetim.dugmeli -> 4.dp
                    satir.geriAlinabilir -> 0.dp
                    else -> 12.dp
                })
            Row(ust, verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .size(GRAVUR)
                        .clip(KulisKose)
                        .graphicsLayer { alpha = murekkep },
                ) {
                    // Suflör gravürü bir sahnedir; kare kutuda suflörün kendisi (sol alt) kalsın.
                    Gravur(gravuru(k), Modifier.fillMaxSize(), alignment = if (k == Kaynak.MEDYA) Alignment.BottomStart else Alignment.Center)
                }
                Spacer(Modifier.width(ARALIK))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Metin(satir.ad, Modifier.weight(1f, fill = false), stil = y.satirAd, renk = r.murekkep)
                        IzinNotu(izniGeldi)
                    }
                    if (satir.denetim == Denetim.HER_ZAMAN && sutunDar) {
                        Metin(KulisMetin.HER_ZAMAN_ACIK, stil = y.kucuk, renk = r.kursun)
                    }
                    Metin(satir.aciklama, Modifier.padding(top = 2.dp), stil = y.govde, renk = r.kursun)
                    AnimatedContent(
                        targetState = satir.durum,
                        transitionSpec = { fadeIn(h.solma()) togetherWith fadeOut(h.solma()) },
                        label = "durum",
                    ) { d ->
                        if (d != null) Metin(d, Modifier.padding(top = 6.dp), stil = y.kucuk, renk = r.kursun)
                    }
                    // İzin yolunun adımları ve son günün dökümü (çalan medya).
                    satir.adimlar.forEach { a -> Metin(a, Modifier.padding(top = 6.dp), stil = y.kucuk, renk = r.murekkep) }
                    satir.teshis?.let { Metin(it, Modifier.padding(top = 6.dp).testTag(kaynakTeshisEtiketi(k)), stil = y.kucuk, renk = r.kursun) }
                }
                when (satir.denetim) {
                    Denetim.ANAHTAR -> {
                        Spacer(Modifier.width(12.dp))
                        KulisAnahtari(satir.acik, Modifier.padding(top = 2.dp))
                    }
                    Denetim.HER_ZAMAN -> if (!sutunDar) {
                        Spacer(Modifier.width(10.dp))
                        Metin(KulisMetin.HER_ZAMAN_ACIK, Modifier.padding(top = 3.dp), stil = y.kucuk, renk = r.kursun, satirSiniri = 1)
                    }
                    else -> Unit
                }
            }
            AnimatedVisibility(
                visible = satir.denetim.dugmeli,
                enter = fadeIn(h.solma()) + expandVertically(h.yumusak(360)),
                exit = fadeOut(h.solma()) + shrinkVertically(h.yumusak(360)),
            ) {
                // Çıkışta son düğme yerinde kalsın (solarken yazısı değişmesin).
                var son by remember { mutableStateOf(satir.denetim) }
                if (satir.denetim.dugmeli) son = satir.denetim
                // Hem dar ekran hem büyük yazı: düğme yazısı sığsın diye gravürün altından başlar.
                val cokDar = LocalDensity.current.fontScale >= 1.3f && LocalConfiguration.current.screenWidthDp < 360
                Column(Modifier.padding(start = if (cokDar) 12.dp else 12.dp + ICERDEN, end = 12.dp, top = 6.dp, bottom = if (satir.ikinciDugme != null) 4.dp else 12.dp)) {
                    KulisDugmesi(
                        yazi = son.dugmeYazisi,
                        onClick = { if (!mesgul) onDenetim() },
                        modifier = Modifier.testTag(kaynakDenetimiEtiketi(k)),
                        birincil = false,
                    )
                    satir.ikinciDugme?.let { yazi ->
                        Box(
                            Modifier
                                .padding(start = 0.dp, top = 2.dp)
                                .heightIn(min = 48.dp)
                                .clip(KulisKose)
                                .clickable(role = Role.Button, onClick = onIkinciDugme)
                                .padding(horizontal = 4.dp)
                                .testTag(kaynakIkinciDugmeEtiketi(k)),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Metin(yazi, stil = y.kucuk.copy(textDecoration = TextDecoration.Underline), renk = r.murekkep)
                        }
                    }
                }
            }
            // İkinci anahtar (çalan medya: adları sakla): kendi satırı, bütün satır dokunulur.
            AnimatedVisibility(
                visible = satir.altAnahtar != null,
                enter = fadeIn(h.solma()) + expandVertically(h.yumusak(360)),
                exit = fadeOut(h.solma()) + shrinkVertically(h.yumusak(360)),
            ) {
                var sonAlt by remember { mutableStateOf(satir.altAnahtar) }
                satir.altAnahtar?.let { sonAlt = it }
                val a = sonAlt ?: return@AnimatedVisibility
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = a.acik, enabled = !mesgul, role = Role.Switch, onValueChange = onAltAnahtar)
                        .semantics { stateDescription = if (a.acik) KaynakMetni.ACIK else KaynakMetni.KAPALI_DURUM }
                        .testTag(kaynakAltAnahtarEtiketi(k))
                        .padding(start = 12.dp + ICERDEN, end = 12.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f)) {
                        Metin(a.ad, stil = y.govde, renk = r.murekkep)
                        Metin(a.aciklama, Modifier.padding(top = 2.dp), stil = y.kucuk, renk = r.kursun)
                    }
                    Spacer(Modifier.width(12.dp))
                    KulisAnahtari(a.acik, Modifier.padding(top = 2.dp))
                }
            }
            AnimatedVisibility(
                visible = satir.geriAlinabilir,
                enter = fadeIn(h.solma()) + expandVertically(h.yumusak(360)),
                exit = fadeOut(h.solma()) + shrinkVertically(h.yumusak(360)),
            ) {
                Box(
                    Modifier
                        .padding(start = 12.dp + ICERDEN - 4.dp, end = 12.dp, bottom = 4.dp)
                        .heightIn(min = 48.dp)
                        .clip(KulisKose)
                        .clickable(role = Role.Button, onClick = onGeriAl)
                        .padding(horizontal = 4.dp)
                        .testTag(kaynakGeriAlEtiketi(k)),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Metin(
                        KaynakMetni.GERI_AL,
                        stil = y.kucuk.copy(textDecoration = TextDecoration.Underline),
                        renk = r.kursun,
                    )
                }
            }
        }
    }
}

private val Denetim.dugmeli: Boolean
    get() = this == Denetim.AYARLARDAN_IZIN_VER || this == Denetim.IZIN_VER || this == Denetim.AYARLARI_AC || this == Denetim.ESLES

private val Denetim.dugmeYazisi: String
    get() = when (this) {
        Denetim.AYARLARDAN_IZIN_VER -> KulisMetin.AYARLARDAN_IZIN_VER
        Denetim.IZIN_VER -> KulisMetin.IZIN_VER
        Denetim.ESLES -> PcMetni.ESLES
        else -> KulisMetin.AYARLARI_AC
    }

/**
 * İzin bu oturumda verildi: adın yanında Kalam el notu "açıldı", kalemle düşülmüş gibi eğik; ilk görünüşte büyükten
 * yerine basar (`kagitHizli`). "Hareketi azalt"ta yerinde belirir.
 */
@Composable
private fun IzinNotu(gorunur: Boolean) {
    if (!gorunur) return
    val h = Sahne.hareket
    val g = remember { Animatable(if (h.azalt) 1f else 0f) }
    LaunchedEffect(Unit) { if (!h.azalt) g.animateTo(1f, h.kagitHizli()) }
    Metin(
        KaynakMetni.ACILDI,
        Modifier
            .padding(start = 8.dp)
            .graphicsLayer {
                val v = g.value
                alpha = v.coerceIn(0f, 1f)
                val o = 1.3f - 0.3f * v
                scaleX = o
                scaleY = o
                rotationZ = -4f
            },
        stil = Sahne.kulisYazi.elNotuKucuk,
        renk = Sahne.kulisRenk.murekkep,
    )
}

/**
 * Kulis anahtarı (arayüz çizimi; §3.2 "kodla çizilenler yalnız veri ve arayüz"): 4 dp köşeli kalem çerçevesi, içinde
 * kare düğme. Açılınca mürekkep düğmenin ardından çerçeveyi doldurur (`oturma` yayı); kapanınca geri çekilir. Kendisi
 * dokunulmaz: satır `toggleable`'dır (TalkBack tek düğüm, dokunma alanı bütün satır).
 */
@Composable
internal fun KulisAnahtari(acik: Boolean, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    val h = Sahne.hareket
    val konum by animateFloatAsState(if (acik) 1f else 0f, h.oturma(), label = "anahtar")
    val murekkep = r.murekkep
    val kart = r.kagitKart
    val kursun = r.kursun
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clearAndSetSemantics { }
            .drawBehind {
                val k = 4.dp.toPx()
                val cizgi = 1.5.dp.toPx()
                val ic = 4.dp.toPx()
                val dugme = size.height - ic * 2
                val yol = size.width - ic * 2 - dugme
                val x = ic + yol * konum
                // Mürekkep: soldan düğmenin arkasına kadar dolar.
                if (konum > 0.001f) {
                    drawRoundRect(murekkep, size = Size(x + dugme + ic, size.height), cornerRadius = CornerRadius(k), alpha = konum.coerceIn(0f, 1f))
                }
                drawRoundRect(murekkep, topLeft = Offset(cizgi / 2, cizgi / 2), size = Size(size.width - cizgi, size.height - cizgi), cornerRadius = CornerRadius(k), style = Stroke(cizgi))
                val dz = lerpRenk(kursun, kart, konum)
                drawRoundRect(dz, topLeft = Offset(x, ic), size = Size(dugme, dugme), cornerRadius = CornerRadius(3.dp.toPx()))
            },
    )
}

private fun lerpRenk(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

/**
 * "Kulis geçmişini sil" onayı (§5.11): soru, ajandanın yerinde kaldığı, silinenin geri gelmediği ve neyin silindiği;
 * "Vazgeç" önce (odak sırası), "Sil" kırmızı kalem zeminde. Kâğıt kart hafif eğik düşer ve yerine oturur (`kagit`);
 * azaltta yerinde belirir. Silme sürerken düğmeler kilitli, dışarı dokunmak kapatmaz.
 */
@Composable
internal fun SilmeOnayi(
    mesgul: Boolean,
    onSil: () -> Unit,
    onVazgec: () -> Unit,
    medya: Boolean = false,
    pc: Boolean = false,
    bildirim: Boolean = false,
    plan: Boolean = false,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val h = Sahne.hareket
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val g = remember { Animatable(if (h.azalt) 1f else 0f) }
        LaunchedEffect(Unit) { if (!h.azalt) launch { g.animateTo(1f, h.kagit()) } }
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(onVazgec) { detectTapGestures { onVazgec() } }
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            KagitKart(
                Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = g.value
                        alpha = v.coerceIn(0f, 1f)
                        translationY = (1f - v) * 24.dp.toPx()
                        rotationZ = (1f - v) * -1.5f
                    }
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = KaynakMetni.SIL_ONAYI_BASLIK }
                    .testTag(SIL_ONAYI_ETIKETI),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Metin(KaynakMetni.SIL_ONAYI_BASLIK, Modifier.semantics { heading() }, stil = y.kulisBolum, renk = r.murekkep)
                    Spacer(Modifier.size(10.dp))
                    Metin(KulisMetin.SIL_ONAYI.substringAfter("? ").trim(), stil = y.govde, renk = r.murekkep)
                    Metin(KaynakMetni.GERI_ALINMAZ, stil = y.govde, renk = r.murekkep)
                    Spacer(Modifier.size(8.dp))
                    Metin(KaynakMetni.silinecekler(medya, pc = pc, bildirim = bildirim, plan = plan), stil = y.kucuk, renk = r.kursun)
                    // Bilgisayar eşleşmişse silme iki cihaza gider; kullanıcı bunu onaylamadan bilsin.
                    if (pc) {
                        Spacer(Modifier.size(8.dp))
                        Metin(PcMetni.SILME_SATIRI, Modifier.testTag(PC_SILME_SATIRI_ETIKETI), stil = y.govde, renk = r.murekkep)
                    }
                    Spacer(Modifier.size(20.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
                        KulisDugmesi(KulisMetin.VAZGEC, { if (!mesgul) onVazgec() }, Modifier.testTag(VAZGEC_DUGMESI_ETIKETI), birincil = false)
                        SilDugmesi(mesgul, onSil)
                    }
                }
            }
        }
    }
}

/** Geri dönüşsüz eylemin düğmesi: kırmızı kalem zemin, kâğıt yazı, 4 dp köşe, 48 dp (§6 düğme ölçüsü). */
@Composable
private fun SilDugmesi(mesgul: Boolean, onSil: () -> Unit) {
    val r = Sahne.kulisRenk
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 72.dp)
            .clip(KulisKose)
            .background(r.kirmiziKalem.copy(alpha = if (mesgul) 0.5f else 1f))
            .clickable(role = Role.Button, enabled = !mesgul, onClick = onSil)
            .padding(horizontal = 18.dp)
            .testTag(SIL_DUGMESI_ETIKETI),
        contentAlignment = Alignment.Center,
    ) {
        Metin(KulisMetin.SIL, stil = Sahne.kulisYazi.dugme, renk = r.kagit, satirSiniri = 1)
    }
}
