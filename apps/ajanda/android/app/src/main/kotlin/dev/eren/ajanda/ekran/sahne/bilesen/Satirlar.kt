package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Agirlik
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.LocalSahneMetinStili
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler

/*
 * Satırlar (DEFTER.md §5.2 "satır", §5.3, §5.5): çizgili sayfanın satırı (kendi kartı yok, yalnız pulu kâğıt kart),
 * önceki günlerden kalan iş kartı, bitenler koçanı, taslak satırı. `renk` parametreleri eski imzadan kalır (renk
 * artık anlam taşımaz; G2b'de `LevhaRengi` ile birlikte kalkar).
 */

/**
 * Satır pulu (DEFTER.md §5.2): 44 dp kare kâğıt kart (`golge1`, plaka izi yok), içinde plaka yuvası pul kipinde
 * (gravür kırpılır). Koyu temada pul plakanın açık baskı kâğıdıdır. [boyama] 0 taslak (aydınger, kesikli kurşun
 * kenar, kurşun kipi), 1 mürekkep; arası mürekkeple geçme cephesi. [soluk]: tamamlanmış ya da silinen iş.
 */
@Composable
fun SatirPulu(
    cizim: PlakaYuvasi?,
    modifier: Modifier = Modifier,
    boyut: Dp = 44.dp,
    boyama: Float = 1f,
    soluk: Boolean = false,
    tohum: Any? = null,
) {
    val d = Sahne.defter
    val r = plakaRenkleri()
    val b = boyama.coerceIn(0f, 1f)
    val kenar = kartKenari()
    KagitKart(
        modifier.size(boyut).clearAndSetSemantics {},
        zemin = lerp(d.aydinger, if (r.acikBaski) r.kagit else d.kagitKart, b),
        kayma = remember(tohum) { kagitKaymasi(tohum) },
        golge = Sahne.olcu.golge1 * b,
        kenar = if (b > 0f) kenar.copy(alpha = kenar.alpha * b) else null,
    ) {
        if (b < 1f) Box(Modifier.matchParentSize().kesikCerceve(d.kursun.copy(alpha = 1f - b), Sahne.olcu.koseYaricapi.value))
        if (cizim != null) PlakaKatmanlari(cizim, b, soluk, pul = true, kagitCiz = false)
    }
}

/**
 * Çizgili sayfa satırı (DEFTER.md §4.3, §5.2; yoğun günün sırası, tarihsizler, yaklaşan günler, Silinenler): solda
 * 44 dp pul, ortada ad ve zaman, sağda 42 dp tamamlama dairesi; en az 64 dp; altında 1 px `cizgi`. Satırın zemini
 * yoktur. Dokunmak ayrıntıyı açar; daire ayrı hedeftir; [cekilebilir] ise sağa çekerek de tamamlanır.
 * - [tamam]: ad kurşun + el çizimi üstü çizgi, pul soluk.
 * - [isaret]: "Geçti" (kırmızı kalem, elips).
 * - [silinen]: Silinenler listesi: pul soluk, ad kurşun, daire yok (alt satır silinme tarihidir).
 * TalkBack satırı tek düğüm okur ([aciklama]); daire ayrıca odaklanır; [erisim] ile özel eylemler.
 */
@Composable
fun KompaktSatir(
    baslik: String,
    alt: String?,
    @Suppress("UNUSED_PARAMETER") renk: LevhaRengi,
    cizim: PlakaYuvasi?,
    tamam: Boolean,
    onAc: () -> Unit,
    onTamamla: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    isaret: String? = null,
    kilitli: Boolean = false,
    cekilebilir: Boolean = onTamamla != null,
    aciklama: String? = null,
    erisim: (SemanticsPropertyReceiver.() -> Unit)? = null,
    silinen: Boolean = false,
) {
    val d = Sahne.defter
    val soluk = tamam || silinen
    SagaCek(
        etkin = cekilebilir && onTamamla != null && !kilitli && !silinen,
        tamam = tamam,
        sekil = KagitKose,
        onTamamla = { onTamamla?.invoke(!tamam) },
        modifier = modifier,
        zeminli = true,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .defterSatiri(solBosluk = 0.dp)
                .clickable(enabled = !kilitli, onClickLabel = "Aç", onClick = onAc)
                .semantics(mergeDescendants = true) {
                    contentDescription = aciklama ?: listOfNotNull(baslik, alt).joinToString(", ")
                    when {
                        tamam -> stateDescription = "tamamlandı"
                        isaret != null -> stateDescription = "saati geçti"
                    }
                    erisim?.invoke(this)
                }
                .padding(start = 2.dp, end = 3.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SatirPulu(cizim, soluk = soluk, tohum = baslik)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                KartBasligi(
                    baslik, Sahne.yazi.satirAd,
                    renk = if (soluk) d.kursun else d.murekkep,
                    cizgi = if (tamam) 1f else 0f, cizgiRengi = d.murekkep, tohum = baslik, satirSiniri = 2,
                )
                if (alt != null || isaret != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (alt != null) Metin(alt, stil = Sahne.yazi.levhaAlt, renk = d.kursun, satirSiniri = 1, modifier = Modifier.weight(1f, fill = false))
                        if (isaret != null) GectiIsareti(isaret)
                    }
                }
            }
            if (onTamamla != null && !silinen) {
                TamamlaDugmesi(tamam, baslik, { onTamamla(it) }, oyukRengi = d.kagit, boyut = 42.dp, renk = d.murekkep)
            }
        }
    }
}

/** Eski ad: satırın küçük resmi artık pul. */
@Composable
fun KucukResim(
    @Suppress("UNUSED_PARAMETER") renk: LevhaRengi,
    cizim: PlakaYuvasi?,
    boyut: Dp,
    modifier: Modifier = Modifier,
    boyama: Float = 1f,
) = SatirPulu(cizim, modifier, boyut, boyama)

/**
 * Önceki günlerden kalan açık iş (Bugün'ün başındaki yatay şerit; DEFTER.md §5.3): kâğıt kart, pul, ad ve "Sal 10 Mar ·
 * 2 gün geçti" (tarih `kursun`, "N gün geçti" `kirmiziKalem`; metin aynı). Kart ayrıntıyı açar, daire tamamlar.
 * Yatay kaydırılan şeritte durduğu için sağa çekme yok. Tamamlanınca ad üstü çizili, pul soluk; şeritte kalır.
 */
@Composable
fun KalanKarti(
    baslik: String,
    alt: String?,
    @Suppress("UNUSED_PARAMETER") renk: LevhaRengi,
    cizim: PlakaYuvasi?,
    tamam: Boolean,
    onAc: () -> Unit,
    onTamamla: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    kilitli: Boolean = false,
    aciklama: String? = null,
    erisim: (SemanticsPropertyReceiver.() -> Unit)? = null,
) {
    val d = Sahne.defter
    KagitKart(
        modifier
            .width(248.dp)
            .clickable(enabled = !kilitli, onClickLabel = "Aç", onClick = onAc)
            .semantics(mergeDescendants = true) {
                contentDescription = aciklama ?: listOfNotNull(baslik, alt).joinToString(", ")
                if (tamam) stateDescription = "tamamlandı"
                erisim?.invoke(this)
            },
        kayma = remember(baslik) { kagitKaymasi(baslik) },
        golge = Sahne.olcu.golge1,
        kenar = kartKenari(),
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(start = 10.dp, end = 3.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SatirPulu(cizim, boyut = 40.dp, soluk = tamam, tohum = baslik)
            Column(Modifier.weight(1f)) {
                KartBasligi(
                    baslik, Sahne.yazi.etiket.copy(fontWeight = Agirlik.Kalin650),
                    renk = if (tamam) d.kursun else d.murekkep,
                    cizgi = if (tamam) 1f else 0f, cizgiRengi = d.murekkep, tohum = baslik, satirSiniri = 2,
                )
                if (alt != null) SapmaliAltSatir(alt)
            }
            TamamlaDugmesi(tamam, baslik, onTamamla, oyukRengi = d.kagitKart, boyut = 38.dp, renk = d.murekkep)
        }
    }
}

/** "Sal 10 Mar · 2 gün geçti": " · " ile ayrılan parçalardan "geçti" ile bitenler kırmızı kalemle, öteki kurşun. */
@Composable
private fun SapmaliAltSatir(alt: String) {
    val d = Sahne.defter
    val stil = LocalSahneMetinStili.current.merge(Sahne.yazi.kucuk).copy(color = d.kursun)
    val metin = remember(alt, d.kirmiziKalem) {
        buildAnnotatedString {
            alt.split(" · ").forEachIndexed { i, p ->
                if (i > 0) append(" · ")
                if (p.endsWith("geçti")) withStyle(SpanStyle(color = d.kirmiziKalem)) { append(p) } else append(p)
            }
        }
    }
    BasicText(metin, style = stil, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/**
 * Bitenler koçanı (DEFTER.md §5.5; eski "biten hap'ı"): 44 dp, `kagitKart`, 4 dp köşe, `golge1`; sol kenarda 8 dp
 * delikli koçan kenarı; içinde 22 dp el çizimi tik, ad `kursun` + el çizimi üstü çizgi, sonunda Kalam bitiş saati.
 * Dokununca ayrıntı açılır; "Yeniden aç" özel eylem olarak ([erisim]) verilir. [iptal]: tik yerine çarpı, TalkBack
 * durumu "iptal edildi".
 *
 * [saat]: işin bittiği saat ("14:28"), yalnız güvenilir saat verilir ([bitisSaati]); bilinmiyorsa `null`. TalkBack
 * durumu "tamamlandı, saat 14:28". Dar yerde ad kısalır, saat kalır.
 */
@Composable
fun BitenHapi(
    ad: String,
    @Suppress("UNUSED_PARAMETER") renk: LevhaRengi,
    onAc: () -> Unit,
    modifier: Modifier = Modifier,
    aciklama: String? = null,
    iptal: Boolean = false,
    erisim: (SemanticsPropertyReceiver.() -> Unit)? = null,
    saat: String? = null,
) {
    val d = Sahne.defter
    // Görünür koçan 44 dp; dokunma alanı en az 48 dp: tıklama dış kutuda.
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .clickable(role = Role.Button, onClickLabel = "Aç", onClick = onAc)
            .semantics(mergeDescendants = true) {
                contentDescription = aciklama ?: ad
                stateDescription = when {
                    iptal -> "iptal edildi"
                    saat != null -> "tamamlandı, saat $saat"
                    else -> "tamamlandı"
                }
                erisim?.invoke(this)
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            KocanKenari(Modifier.width(KOCAN_KENARI).fillMaxHeight())
            KagitKart(
                kayma = remember(ad) { kagitKaymasi(ad) },
                golge = Sahne.olcu.golge1,
                kenar = kartKenari(),
                sekil = KOCAN_SEKLI,
            ) {
                Row(
                    Modifier.heightIn(min = 44.dp).padding(start = 8.dp, end = if (saat != null) 12.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (iptal) {
                        Simge(Simgeler.Kapat, aciklama = null, modifier = Modifier.size(18.dp), renk = d.kursun)
                    } else {
                        ElTiki(d.murekkep, tohum = ad)
                    }
                    val adStili = Sahne.yazi.etiket.copy(fontWeight = Agirlik.Orta550)
                    val adCizgisi = Modifier.elUstuCizgisi(d.murekkep, tohum = ad)
                    if (saat == null) {
                        Metin(ad, stil = adStili, renk = d.kursun, satirSiniri = 1, modifier = adCizgisi)
                    } else {
                        // Ad ve saat aynı taban çizgisinde: üstü çizili adın yanına sonradan kalemle düşülmüş not.
                        Row(horizontalArrangement = Arrangement.spacedBy(BITIS_SAATI_ARASI)) {
                            Metin(ad, Modifier.weight(1f, fill = false).alignByBaseline().then(adCizgisi), stil = adStili, renk = d.kursun, satirSiniri = 1)
                            Metin(saat, Modifier.alignByBaseline(), stil = Sahne.kulisYazi.elNotuKucuk, renk = d.murekkep.copy(alpha = BITIS_SAATI_ALFA), satirSiniri = 1)
                        }
                    }
                }
            }
        }
    }
}

/** Koçanın delikli kenarı (§5.5: 8 dp). */
private val KOCAN_KENARI = 8.dp

/** Koçan gövdesi: delikli kenarın bittiği sol yan düz, sağ köşeler 4 dp. */
private val KOCAN_SEKLI = RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)

/** Koçanda ad ile el yazısı saat arası. */
private val BITIS_SAATI_ARASI = 7.dp

/**
 * Asistanın önerdiği (taslak) kaydın satırı (DEFTER.md §5.3): aydınger zemin, 1.5 dp kesikli kurşun kenar, gölgesiz;
 * pul kurşun kipinde, ad kurşun. Altında "Asistan önerdi, …" ve Onayla / Vazgeç. Onayda ([boyama]) aydınger söner (satır
 * çizgili sayfaya iner), ad mürekkebe, pul mürekkep cephesiyle geçer, düğmeler söner ([dugmeAlfa]); vazgeçte ([cikis])
 * söner, küçülür, döner. Sağa çekme yok. TalkBack: tek düğüm, durum "asistan önerisi, onay bekliyor"; [erisim] ile
 * Onayla / Vazgeç özel eylemleri.
 */
@Composable
fun TaslakSatir(
    baslik: String,
    alt: String?,
    @Suppress("UNUSED_PARAMETER") renk: LevhaRengi,
    cizim: PlakaYuvasi?,
    onAc: () -> Unit,
    onOnayla: () -> Unit,
    onVazgec: () -> Unit,
    modifier: Modifier = Modifier,
    boyama: Boyama = Boyama.KARAKALEM,
    dugmeAlfa: Float = 1f,
    cikis: Float = 0f,
    kilitli: Boolean = false,
    aciklama: String? = null,
    erisim: (SemanticsPropertyReceiver.() -> Unit)? = null,
) {
    val d = Sahne.defter
    val kagit = boyama.daire.coerceIn(0f, 1f)
    val onaylandi = kagit >= 1f
    Column(
        modifier
            .graphicsLayer {
                alpha = 1f - cikis
                scaleX = 1f - 0.3f * cikis; scaleY = scaleX
                rotationZ = 3f * cikis
            }
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .background(d.aydinger.copy(alpha = 1f - kagit), KagitKose)
            .then(if (!onaylandi) Modifier.kesikCerceve(d.kursun.copy(alpha = (1f - kagit * 3f).coerceIn(0f, 1f)), Sahne.olcu.koseYaricapi.value) else Modifier)
            .clickable(enabled = !kilitli, onClickLabel = "Aç", onClick = onAc)
            .semantics(mergeDescendants = true) {
                contentDescription = aciklama ?: listOfNotNull(baslik, alt).joinToString(", ")
                if (!onaylandi) stateDescription = "asistan önerisi, onay bekliyor"
                erisim?.invoke(this)
            }
            .padding(start = 8.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SatirPulu(cizim, boyama = boyama.cizim, tohum = baslik)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Metin(baslik, stil = Sahne.yazi.satirAd, renk = lerp(d.kursun, d.murekkep, boyama.yazi.coerceIn(0f, 1f)), satirSiniri = 2)
                Metin(listOfNotNull("Asistan önerdi", alt).joinToString(", "), stil = Sahne.yazi.levhaAlt, renk = d.kursun, satirSiniri = 2)
            }
        }
        Row(
            Modifier.padding(start = 56.dp, top = 6.dp).graphicsLayer { alpha = dugmeAlfa },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HapDugme("Onayla", onClick = { if (!kilitli) onOnayla() }, onayDugmesi = true)
            HapDugme("Vazgeç", onClick = { if (!kilitli) onVazgec() }, dolu = false, onayDugmesi = true)
        }
    }
}
