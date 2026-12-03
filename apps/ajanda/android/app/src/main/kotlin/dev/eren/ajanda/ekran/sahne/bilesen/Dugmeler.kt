package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Agirlik
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneOlculer
import dev.eren.ajanda.ekran.sahne.tema.Simge

/*
 * Düğmeler (DEFTER.md §4.2). Biçim 4 dp köşe (yalnız simgeli düğme daire); hap biçimi yok. Her düğmenin dokunma alanı
 * en az 48 dp. Etkisiz düğme %38 saydam ve tıklanmaz. [etkilesim] verilirse basılı ve odak hâli dışarıdan gözlenir ya
 * da gösterilir (katalog testi); verilmezse Compose kendisi kurar. Dokunma izi temanın `BasmaIzi`'dir (basınca %97,
 * odakta 3 dp mürekkep çerçeve).
 */

/** Etkisiz düğmenin saydamlığı (AYARLAR.md §0.1). */
const val ETKISIZ_SAYDAMLIK = 0.38f

/**
 * Yuvarlak simge düğmesi (kapat, ay değiştir, ayarlar). [aciklama] TalkBack'in okuduğu ad, zorunlu.
 *
 * Görünüş (DEFTER.md §4.2): kâğıt üstünde `kagitKart` daire + 1 dp `cizgi` kenar, simge `murekkep`; [resimUstunde]
 * (kapak, Spot) `murekkep` %55 dolgu ve `kagit` simge. [zemin] ve [renk] verilirse onlar geçerlidir ve kenar yalnız
 * [kenar] açıkça verilirse çizilir (Kulis kapak düğmeleri kendi renklerini verir). [cerceve]: rengi [renk] olan 2 dp
 * çerçeve (eski kullanım).
 *
 * [boyut] görünür dairedir (46 dp, `Sahne.olcu.yuvarlakDugme`). Dokunma alanı dairenin çevresindeki kutudur ve en az
 * 48 dp: tıklama dış kutuda olduğu için Compose'un küçük öğe genişletmesine güvenilmez. [modifier]'daki konum payı
 * dış kutuya uygulanır.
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
 * Yuvarlak düğmenin görünür boyu (prototipte 46 dp); dokunma alanı [Sahne.olcu] `dokunma` (48 dp).
 * Değer temanın varsayılan ölçüsünden ([SahneOlculer.yuvarlakDugme]) gelir: tek kaynak orası.
 */
val YUVARLAK_DUGME_GORUNUR: Dp = SahneOlculer().yuvarlakDugme

/**
 * Birincil düğme ("Ekle", "Bitti", "Onayla", "Bugüne al"): 4 dp köşe, `murekkep` dolu, `kagit` yazı (`etiket` 650).
 * Görünür boy [boy] 48 dp (ekranın altına sabitlenen düğmeler 56 / 58 verir).
 */
@Composable
fun BirincilDugme(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    boy: Dp = 48.dp,
    etkin: Boolean = true,
    etkilesim: MutableInteractionSource? = null,
) {
    val d = Sahne.defter
    YaziliDugme(yazi, onClick, modifier, dolu = true, zemin = d.murekkep, renk = d.kagit, boy = boy, yatayPay = 20.dp, etkin = etkin, etkilesim = etkilesim)
}

/**
 * İkincil düğme ("Vazgeç", "Başkası", "Bitiş ekle"): 4 dp köşe, 1.5 dp çerçeve, zeminsiz (Kulis "İzin ver" düğmesi).
 * Rengi içinde bulunduğu yüzeyin yazı rengidir (kâğıtta `murekkep`).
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
    YaziliDugme(yazi, onClick, modifier, dolu = false, zemin = Color.Transparent, renk = renk, boy = boy, yatayPay = 20.dp, etkin = etkin, etkilesim = etkilesim)
}

/**
 * Metin bağlantısı ("Gün dökümünü oku", "Geri al"): Ysabeau 600 [renk] (`murekkep`), 3 dp aşağıda 1 dp alt çizgi
 * (Kulis deseni). Dokunma alanı en az 48 dp yüksek.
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
            .clip(Sahne.olcu.kose)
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
 * Eski ad (SAHNE.md'nin hap düğmesi): [dolu] birincil, değilse ikincil düğme; artık 4 dp köşeli (DEFTER.md §4.2).
 * [onayDugmesi]: taslaktaki "Onayla / Vazgeç": görünür boy 40 dp, yazı 650. [zemin] ve [renk] dolu düğmenin dolgu ve
 * yazısıdır. Dokunma alanı her durumda en az 48 dp. Yeni kod [BirincilDugme] / [IkincilDugme] kullanır.
 */
@Composable
fun HapDugme(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dolu: Boolean = true,
    onayDugmesi: Boolean = false,
    zemin: Color = Sahne.defter.murekkep,
    renk: Color = Sahne.defter.kagit,
    etkin: Boolean = true,
    etkilesim: MutableInteractionSource? = null,
) {
    val cizgi = if (dolu) zemin else LocalSahneMetinStili.current.color
    YaziliDugme(
        yazi, onClick, modifier, dolu = dolu, zemin = zemin, renk = if (dolu) renk else cizgi,
        boy = if (onayDugmesi) 40.dp else 48.dp, yatayPay = if (onayDugmesi) 16.dp else 20.dp,
        etkin = etkin, etkilesim = etkilesim,
    )
}

@Composable
private fun YaziliDugme(
    yazi: String,
    onClick: () -> Unit,
    modifier: Modifier,
    dolu: Boolean,
    zemin: Color,
    renk: Color,
    boy: Dp,
    yatayPay: Dp,
    etkin: Boolean,
    etkilesim: MutableInteractionSource?,
) {
    val kose = Sahne.olcu.kose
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
                .clip(kose)
                .then(if (dolu) Modifier.background(zemin) else Modifier.border(1.5.dp, renk, kose))
                .padding(horizontal = yatayPay, vertical = 8.dp)
                .defaultMinSize(minWidth = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = Agirlik.Kalin650), renk = renk)
        }
    }
}

/**
 * Tamamla düğmesi (DEFTER.md §4.1, §7.1): el çizimi daire ([ElDairesi], [boyut] 46 dp, 2 dp); tamamlanınca dairenin
 * içine el çizimi tik ([ElTiki]) `yazilis` (280 ms) ile çizilir; hareket azaltılmışsa tik anında belirir, rengi 150 ms
 * solar. Rengi içinde bulunduğu yüzeyin yazı rengidir (kâğıtta `murekkep`). Taslakta kullanılmaz. Çizgilerin
 * titrekliği [baslik]'tan tohumlanır (her açılışta aynı). [oyukRengi] eski imzadan kalır, kullanılmaz (tik artık dolu
 * dairede oyuk değil, mürekkeple çizilir). TalkBack: "Tamamla: <başlık>", durum "tamamlandı / açık".
 */
@Composable
fun TamamlaDugmesi(
    tamam: Boolean,
    baslik: String,
    onDegis: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") oyukRengi: Color,
    modifier: Modifier = Modifier,
    boyut: Dp = 46.dp,
    renk: Color = LocalSahneMetinStili.current.color,
    etkilesim: MutableInteractionSource? = null,
) {
    val tik = rememberKalemIzi(tamam, yazilis = true)
    Box(
        modifier
            .size(maxOf(boyut, Sahne.olcu.dokunma))
            .clip(CircleShape)
            .toggleable(value = tamam, interactionSource = etkilesim, indication = LocalIndication.current, role = Role.Checkbox, onValueChange = onDegis)
            .semantics {
                contentDescription = "Tamamla: $baslik"
                stateDescription = if (tamam) "tamamlandı" else "açık"
            },
        contentAlignment = Alignment.Center,
    ) {
        ElDairesi(renk, cap = boyut, tohum = baslik)
        ElTiki(renk, boyut = boyut * (22f / 46f), kalinlik = 2.6.dp, iz = tik, tohum = baslik)
    }
}

/** Küçük ara başlık ("Bitenler", "Önceki günlerden kalan"): `etiket` 600 `kursun`. */
@Composable
fun AraBaslik(yazi: String, modifier: Modifier = Modifier) {
    Metin(
        yazi,
        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
        renk = Sahne.defter.kursun,
        modifier = modifier
            .padding(start = 2.dp, top = Sahne.olcu.bolumAraligi, bottom = 10.dp)
            .semantics { heading() },
    )
}
