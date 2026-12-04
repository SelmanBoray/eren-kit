package dev.eren.ajanda.ekran.sahne.kagit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.TostIcerigi
import dev.eren.ajanda.ekran.sahne.tema.Agirlik
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.kagit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Kâğıt parçaları: Kulis ve Ezber sayfasının düğmeleri, not kâğıdı, çizgili satır, yükleniyor iskeleti, hata notu, boş
 * metin ve tost fişi. Sahne'nin aynı adlı parçaları (`bilesen/`) renkli levha dilindedir; bu paket yalnız Kulis tarafı
 * içindir (KULIS.md §1.1). Her düğmenin dokunma alanı en az 48 dp; etkisiz düğme %38 saydam ve tıklanmaz. [etkilesim]
 * verilirse basılı ve odak hâli dışarıdan gözlenir; verilmezse Compose kendisi kurar.
 */

/** Kâğıt ölçüleri: gölge yükseklikleri (kart 2, not kâğıdı 3, tost 6 dp). */
object KagitOlcu {
    val golge1: Dp = 2.dp
    val golge2: Dp = 3.dp
    val golge3: Dp = 6.dp
}

/** Etkisiz düğmenin saydamlığı (AYARLAR.md §0.1). */
private const val ETKISIZ_SAYDAMLIK = 0.38f

/**
 * Yuvarlak simge düğmesi (kâğıt üstünde): `kagitKart` daire + 1 dp `cizgi` kenar, simge `murekkep`; [resimUstunde]
 * (kapak) `murekkep` %55 dolgu ve `kagit` simge. [zemin] ve [renk] verilirse onlar geçerlidir ve kenar yalnız [kenar]
 * açıkça verilirse çizilir (Kulis kapak düğmeleri kendi renklerini verir). [cerceve]: rengi [renk] olan 2 dp çerçeve.
 * [aciklama] TalkBack'in okuduğu ad, zorunlu. [boyut] görünür dairedir (46 dp); dokunma alanı en az 48 dp.
 */
@Composable
fun YuvarlakDugme(
    simge: ImageVector,
    aciklama: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    zemin: Color = Color.Unspecified,
    renk: Color = Color.Unspecified,
    cerceve: Boolean = false,
    boyut: Dp = Sahne.olcu.yuvarlakDugme,
    kenar: Color = Color.Unspecified,
    resimUstunde: Boolean = false,
    etkin: Boolean = true,
    etkilesim: MutableInteractionSource? = null,
) {
    val d = Sahne.defter
    val otomatik = zemin == Color.Unspecified
    val z = when {
        !otomatik -> zemin
        resimUstunde -> d.murekkep.copy(alpha = 0.55f)
        else -> d.kagitKart
    }
    val r = when {
        renk != Color.Unspecified -> renk
        resimUstunde -> d.kagit
        else -> d.murekkep
    }
    val k = when {
        kenar != Color.Unspecified -> kenar
        otomatik && !resimUstunde -> d.cizgi
        else -> null
    }
    val alan = if (boyut > Sahne.olcu.dokunma) boyut else Sahne.olcu.dokunma
    Box(
        modifier
            .size(alan)
            .alpha(if (etkin) 1f else ETKISIZ_SAYDAMLIK)
            .clip(CircleShape)
            .clickable(
                interactionSource = etkilesim,
                indication = LocalIndication.current,
                enabled = etkin,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = aciklama },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(boyut)
                .clip(CircleShape)
                .background(z)
                .then(if (k != null) Modifier.border(1.dp, k, CircleShape) else Modifier)
                .then(if (cerceve) Modifier.border(2.dp, r, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Simge(simge, aciklama = null, modifier = Modifier.size(22.dp), renk = r)
        }
    }
}

/**
 * İkincil düğme ("Vazgeç", "İzin ver"): 4 dp köşe, 1.5 dp çerçeve, zeminsiz. Rengi içinde bulunduğu yüzeyin yazı
 * rengidir (kâğıtta `murekkep`).
 */
@Composable
fun IkincilDugme(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boy: Dp = 48.dp,
    renk: Color = LocalSahneMetinStili.current.color,
    etkin: Boolean = true,
    etkilesim: MutableInteractionSource? = null,
) {
    Box(
        modifier
            .heightIn(min = maxOf(boy, Sahne.olcu.dokunma))
            .alpha(if (etkin) 1f else ETKISIZ_SAYDAMLIK)
            .clickable(interactionSource = etkilesim, indication = LocalIndication.current, enabled = etkin, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = boy)
                .clip(KagitKose)
                .border(1.5.dp, renk, KagitKose)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .defaultMinSize(minWidth = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = Agirlik.Kalin650), renk = renk)
        }
    }
}

/**
 * Metin bağlantısı ("Geri al", "Hepsini gör"): 600 ağırlık [renk] (`murekkep`), 3 dp aşağıda 1 dp alt çizgi (Kulis
 * deseni). Dokunma alanı en az 48 dp yüksek.
 */
@Composable
fun MetinBaglantisi(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    renk: Color = Sahne.defter.murekkep,
    etkin: Boolean = true,
    etkilesim: MutableInteractionSource? = null,
) {
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .alpha(if (etkin) 1f else ETKISIZ_SAYDAMLIK)
            .clip(KagitKose)
            .clickable(interactionSource = etkilesim, indication = LocalIndication.current, enabled = etkin, role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Metin(
            yazi,
            stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
            renk = renk,
            satirSiniri = 2,
            modifier = Modifier.metinAltCizgisi(renk),
        )
    }
}

/** Metnin 3 dp altına 1 dp düz çizgi (metin bağlantısı). */
private fun Modifier.metinAltCizgisi(renk: Color): Modifier = drawBehind {
    val k = 1.dp.toPx()
    val y = size.height + 3.dp.toPx() - k / 2f
    drawLine(renk, Offset(0f, y), Offset(size.width, y), strokeWidth = k)
}

/**
 * Kenar boşluğuna kalemle çekilmiş dikey çizgi ([kalinlik] 3 dp, [renk] çoğunlukla `kirmiziKalem`): hata notu, hata
 * tostu. Kutunun solundan 8 dp içeride, üstten ve alttan 10 dp payla; içerik en az 16 dp sol pay bırakmalıdır.
 */
fun Modifier.solKalemCizgisi(renk: Color, kalinlik: Dp = 3.dp): Modifier = drawWithContent {
    drawContent()
    val k = kalinlik.toPx()
    val x = 8.dp.toPx() + k / 2f
    val p = 10.dp.toPx()
    drawLine(renk, Offset(x, p), Offset(x, size.height - p), strokeWidth = k, cap = StrokeCap.Round)
}

/**
 * Not kâğıdı: `kagitKart` + doku, üst kenarı yırtık ([YirtikKenar], Kulis izin notu). [egim] derece. [solCizgi]
 * verilirse içerik başında 3 dp dikey kalem çizgisi ([solKalemCizgisi]). Gölge `golge2` (3 dp), yalnız alt köşeler
 * yuvarlak.
 */
@Composable
fun NotKagidi(
    modifier: Modifier = Modifier,
    egim: Float = 0f,
    solCizgi: Color? = null,
    kayma: Offset = Offset.Zero,
    icerik: @Composable ColumnScope.() -> Unit,
) {
    val d = Sahne.defter
    val alt = RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)
    Column(if (egim == 0f) modifier else modifier.graphicsLayer { rotationZ = egim }) {
        YirtikKenar(Modifier.fillMaxWidth().height(NOT_YIRTIK_BOY), zemin = d.kagitKart, doku = 0.5f)
        Column(
            Modifier
                .fillMaxWidth()
                .kagitGolgesi(KagitOlcu.golge2, alt)
                .kagitDokusu(zemin = d.kagitKart, doku = 0.5f, kayma = kayma)
                .then(if (solCizgi != null) Modifier.solKalemCizgisi(solCizgi) else Modifier)
                .padding(start = if (solCizgi != null) 22.dp else 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            content = icerik,
        )
    }
}

private val NOT_YIRTIK_BOY = 22.dp

/**
 * Çizgili sayfa satırı: satırın altında 1 px `cizgi`, [solBosluk]'tan başlar, sağda kutunun kenarına gider. Satırın
 * kendi zemini yoktur (kart değil, defter satırı).
 */
@Composable
fun Modifier.defterSatiri(solBosluk: Dp = Sahne.olcu.kenar): Modifier {
    val renk = Sahne.defter.cizgi
    return drawBehind {
        val k = 1.dp.toPx()
        val y = size.height - k / 2f
        drawLine(renk, Offset(solBosluk.toPx(), y), Offset(size.width, y), strokeWidth = k)
    }
}

/** Yükleniyor iskeletinin gecikmesi: ilk 600 ms hiçbir şey. */
private const val ISKELET_GECIKMESI_MS = 600L

/**
 * Yükleniyor: ilk [ISKELET_GECIKMESI_MS] hiçbir şey; sonra kurşunla çizilmiş iskelet: [kartlar] boş kâğıt kart,
 * içlerinde 2–3 `oluk` renkli 10 dp çizgi (satır yeri). Parıltı yok. [yukseklik] kart başına. Dekoratiftir (TalkBack'e
 * yükleniyor bilgisini ekran verir).
 */
@Composable
fun YukleniyorIskeleti(
    modifier: Modifier = Modifier,
    kartlar: Int = 3,
    yukseklik: Dp = 92.dp,
    hemen: Boolean = false,
) {
    var gorunur by remember { mutableStateOf(hemen) }
    LaunchedEffect(Unit) {
        if (!gorunur) {
            delay(ISKELET_GECIKMESI_MS)
            gorunur = true
        }
    }
    Column(modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(Sahne.olcu.aralik)) {
        if (!gorunur) return@Column
        val d = Sahne.defter
        repeat(kartlar) { i ->
            KagitKart(
                Modifier.fillMaxWidth().height(yukseklik),
                golge = KagitOlcu.golge1,
                kenar = d.cizgi,
                kayma = kagitKaymasi(i),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val oranlar = if (i % 2 == 0) listOf(0.62f, 0.38f) else listOf(0.5f, 0.72f, 0.3f)
                    for (o in oranlar) {
                        Spacer(Modifier.fillMaxWidth(o).height(10.dp).clip(KagitKose).background(d.oluk))
                    }
                }
            }
        }
    }
}

/** Hata: [NotKagidi], başında 3 dp `kirmiziKalem` dikey çizgi, metin `murekkep`, eylem ikincil düğme (varsa). */
@Composable
fun HataNotu(
    metin: String,
    modifier: Modifier = Modifier,
    eylem: String? = null,
    onEylem: () -> Unit = {},
) {
    val d = Sahne.defter
    NotKagidi(modifier, solCizgi = d.kirmiziKalem) {
        Metin(metin, stil = Sahne.yazi.govde, renk = d.murekkep)
        if (eylem != null) {
            IkincilDugme(eylem, onClick = onEylem, renk = d.murekkep, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** Boş durum metni: `kursun`. */
@Composable
fun BosMetni(metin: String, modifier: Modifier = Modifier) {
    Metin(metin, stil = Sahne.yazi.govde, renk = Sahne.defter.kursun, modifier = modifier)
}

/**
 * Tostun kâğıt hâli (kenar fişi): `kagitKart` + doku, 4 dp, `golge3`, −0.5° eğik; metin `murekkep`; eylem ("Geri al")
 * metin bağlantısı. Hata tostunun solunda 3 dp `kirmiziKalem` dikey çizgi. Giriş `kagit()` yayıyla 24 dp aşağıdan
 * kayarak ve 220 ms'de belirerek (görünen tostun yerine yenisi gelirse fiş yerinde kalır, kaymaz); çıkış 160 ms solma
 * (hareket azaltılmışsa anında; SAHNE.md §6). Durumu Sahne'nin [TostDurumu]'dur; konumu çağıran verir. TalkBack: kibar
 * canlı bölge.
 */
@Composable
fun TostAlani(durum: TostDurumu, modifier: Modifier = Modifier, eylemEtkilesimi: MutableInteractionSource? = null) {
    val hareket = Sahne.hareket
    val d = Sahne.defter
    val erisim = LocalAccessibilityManager.current
    val yog = LocalDensity.current
    // Ekranda kalan içerik (sönerken de çizilsin).
    var cizilen by remember { mutableStateOf<TostIcerigi?>(null) }
    val gorunurluk = remember { Animatable(0f) }
    val kayma = remember { Animatable(1f) }
    val hedef = durum.gorunen
    LaunchedEffect(hedef) {
        if (hedef != null) {
            // Görünen (ya da sönmekte olan) fişin yerine yenisi gelirse fiş yerinde kalır, yalnız metni değişir: aşağıdan
            // kayma yalnız ekranda tost yokken. Okuma, görünürlük yayı başlamadan.
            val gizliydi = gorunurluk.value <= 0f
            cizilen = hedef
            launch { gorunurluk.animateTo(1f, hareket.yumusak(220)) }
            launch {
                if (!hareket.uzamsal) kayma.snapTo(0f)
                else {
                    if (gizliydi) kayma.snapTo(1f)
                    kayma.animateTo(0f, hareket.kagit())
                }
            }
            // Süre adım adım sayılır (kare saatiyle aynı zaman): ekran giderse kalan süre bilinir.
            var kalan = hedef.sure ?: TostDurumu.sure(hedef.eylem != null, erisim)
            hedef.onKalan(kalan)
            while (kalan > 0) {
                val adim = minOf(kalan, TostDurumu.ADIM_MS)
                delay(adim)
                kalan -= adim
                hedef.onKalan(kalan)
            }
            durum.kapat(hedef.no)
        } else {
            gorunurluk.animateTo(0f, hareket.yumusak(160))
            cizilen = null
        }
    }
    val t = cizilen ?: return
    // Sönen tost (artık görünen değil) dokunulmaz.
    val etkin = durum.gorunen?.no == t.no
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = gorunurluk.value.coerceIn(0f, 1f)
                    translationY = kayma.value * with(yog) { 24.dp.toPx() }
                    rotationZ = TOST_EGIMI
                }
                .widthIn(max = 480.dp)
                .heightIn(min = 52.dp)
                .kagitGolgesi(KagitOlcu.golge3, KagitKose)
                .clip(KagitKose)
                .kagitDokusu(zemin = d.kagitKart, doku = 0.5f, kayma = kagitKaymasi(t.no))
                .then(if (t.hata) Modifier.solKalemCizgisi(d.kirmiziKalem) else Modifier)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = 18.dp, end = if (t.eylem != null) 6.dp else 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Metin(
                t.mesaj,
                stil = Sahne.yazi.etiket,
                renk = d.murekkep,
                satirSiniri = 2,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 12.dp),
            )
            if (t.eylem != null) {
                MetinBaglantisi(t.eylem, onClick = { durum.eylem(t.no) }, etkin = etkin, etkilesim = eylemEtkilesimi, modifier = Modifier.padding(end = 6.dp))
            }
        }
    }
}

/** Tost fişinin eğimi (derece). */
private const val TOST_EGIMI = -0.5f
