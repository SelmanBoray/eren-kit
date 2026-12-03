package dev.eren.ajanda.ekran.sahne.spot

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.BirincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.ElDairesi
import dev.eren.ajanda.ekran.sahne.bilesen.ElTiki
import dev.eren.ajanda.ekran.sahne.bilesen.IkincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKart
import dev.eren.ajanda.ekran.sahne.bilesen.PlakaDurumu
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.bilesen.kagitKaymasi
import dev.eren.ajanda.ekran.sahne.bilesen.kagitTakimi
import dev.eren.ajanda.ekran.sahne.bilesen.kartKenari
import dev.eren.ajanda.ekran.sahne.bilesen.kesikCerceve
import dev.eren.ajanda.ekran.sahne.bilesen.plakaRenkleri
import dev.eren.ajanda.ekran.sahne.bilesen.rememberKalemIzi
import dev.eren.ajanda.ekran.sahne.bilesen.solKalemCizgisi
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.tema.YaziRengi
import kotlin.math.hypot

/** Test etiketleri. */
const val SPOT_KABUL = "spot_kabul"
const val SPOT_GEC = "spot_gec"
const val SPOT_KAPAT = "spot_kapat"
const val SPOT_GERI_AL = "spot_geri_al"
const val SPOT_TUR = "spot_tur"
const val SPOT_BUGUN = "spot_bugun"

/**
 * Depoya bağlı Spot. [kendiliginden] doğruysa göründüğünde ışık kendiliğinden yanmayı dener (Bugün'ün boş anı:
 * yığın boşsa, bir iş sürüyorsa ya da sıradaki iş yakınsa gizli kalır). Tarihsizler'de [SpotDugmesi] `uyandir(true)`
 * çağırır. [onBugun] verilirse kabulden sonra "Bugün’de gör" çıkar.
 */
@Composable
fun SpotAlani(
    depo: SpotDeposu,
    modifier: Modifier = Modifier,
    kendiliginden: Boolean = true,
    onBugun: (() -> Unit)? = null,
) {
    val m by depo.model.collectAsState()
    LaunchedEffect(depo, kendiliginden) { if (kendiliginden) depo.uyandir() }
    SpotSahnesi(
        model = m,
        onKabul = depo::bugunAl,
        onGec = depo::gec,
        onGeriAl = depo::geriAl,
        onKapat = depo::kapat,
        onBirTurDaha = depo::birTurDaha,
        modifier = modifier,
        onBugun = onBugun,
    )
}

/**
 * Spot sahnesi (durumsuz; DEFTER.md §6.8 "kenara iliştirilmiş not"): kâğıt kart (`kagitKart` + doku, 4 dp, `golge2`).
 * Lamba ve koni yok; ışık kâğıda düşer: plakanın arkasında merkezden kenara açık bir **ışık lekesi** (yarıçap kart
 * eninin %45'i) ve kart kenarına doğru koyulaşan vinyet. Leke durağandır (§7.1).
 *
 * İşin gravürü büyük plakada; geçince plaka ve künye yandan kayarak ve solarak gelir; kabulde plakanın köşesine el
 * çizimi daire ve tik `yazilis` ile çizilir. Hareketi azalt'ta hepsi anında (§7.4). [SpotModeli.Gizli] hiçbir şey çizmez.
 */
@Composable
fun SpotSahnesi(
    model: SpotModeli,
    onKabul: () -> Unit,
    onGec: () -> Unit,
    onGeriAl: () -> Unit,
    onKapat: () -> Unit,
    onBirTurDaha: () -> Unit,
    modifier: Modifier = Modifier,
    onBugun: (() -> Unit)? = null,
) {
    if (model is SpotModeli.Gizli) return
    val d = Sahne.defter
    YaziRengi(d.murekkep) {
        KagitKart(
            modifier.fillMaxWidth(),
            golge = Sahne.olcu.golge2,
            kenar = kartKenari(),
            kayma = remember { kagitKaymasi("spot") },
        ) {
            // Leke bütün içeriğin arkasında çizilir (plakanın kutusunda çizilseydi üstteki soruyu örterdi); yeri plakanın
            // ortasıdır, plaka konumlanınca bildirir.
            val isik = remember { IsikYeri() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { isik.kolon = it.positionInRoot() }
                    .vinyet()
                    .isikLekesi(isik, yanik = model !is SpotModeli.Dinleniyor)
                    .padding(bottom = 18.dp),
            ) {
                Ust(onKapat)
                when (model) {
                    is SpotModeli.Isikta -> Isikta(model, isik, onKabul, onGec)
                    is SpotModeli.Alindi -> Alindi(model, isik, onGeriAl, onBugun)
                    is SpotModeli.Dinleniyor -> Dinleniyor(model, onBirTurDaha)
                    is SpotModeli.Gizli -> Unit
                }
            }
        }
    }
}

/**
 * Tarihsizler başına konacak çağırma düğmesi (DEFTER.md §6.4): ikincil düğme (1.5 dp `murekkep` çerçeve, 4 dp), solunda
 * 8 dp `murekkep` nokta, "Spot ışığı". Dokunma alanı en az 48 dp.
 */
@Composable
fun SpotDugmesi(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val kose = Sahne.olcu.kose
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .clip(kose)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 44.dp)
                .border(1.5.dp, d.murekkep, kose)
                .padding(start = 14.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(d.murekkep))
            Spacer(Modifier.width(8.dp))
            Metin(SpotMetinleri.CAGIR, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = d.murekkep)
        }
    }
}

// --- Parçalar ---

/**
 * Kart kenarına doğru vinyet (DEFTER.md §6.8: `murekkep` %0 → %14). Koyu temada mürekkep açık renktir; vinyet orada
 * gölge rengiyle koyulaşır (kenar aydınlanmasın).
 */
@Composable
private fun Modifier.vinyet(): Modifier {
    val d = Sahne.defter
    val renk = if (d.koyu) d.golge.copy(alpha = 0.30f) else d.murekkep.copy(alpha = 0.14f)
    return drawBehind {
        val r = hypot(size.width, size.height) / 2f
        drawRect(
            Brush.radialGradient(
                0f to Color.Transparent,
                0.55f to Color.Transparent,
                1f to renk,
                center = Offset(size.width / 2f, size.height / 2f),
                radius = r,
            ),
        )
    }
}

/**
 * Plakanın arkasındaki ışık lekesi: merkezde `aydinger`'den kenarda `kagitKart`'a dairesel geçiş, yarıçap kart eninin
 * %45'i (§6.8). Koyu temada `aydinger` karttan koyudur; leke orada kartın hafifçe mürekkebe (tebeşire) açılmış hâlidir.
 */
@Composable
private fun Modifier.isikLekesi(isik: IsikYeri, yanik: Boolean): Modifier {
    val d = Sahne.defter
    val merkez = if (d.koyu) lerp(d.kagitKart, d.murekkep, 0.07f) else d.aydinger
    return drawBehind {
        val p = isik.plaka
        if (!yanik || p == Offset.Unspecified) return@drawBehind
        val c = p - isik.kolon
        val r = size.width * LEKE_ORANI
        drawCircle(
            Brush.radialGradient(0f to merkez, 0.45f to merkez.copy(alpha = 0.75f), 1f to merkez.copy(alpha = 0f), center = c, radius = r),
            radius = r,
            center = c,
        )
    }
}

/** Işık lekesinin yeri: kartın içeriği ile plakanın kök koordinatları (çizimde okunur). */
@Stable
private class IsikYeri {
    var kolon by mutableStateOf(Offset.Zero)
    var plaka by mutableStateOf(Offset.Unspecified)
}

@Composable
private fun Ust(onKapat: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // El yazısı etiket (KULIS.md §14, 4. dokunuş; DEFTER.md §6.8): Kalam `kursun`, −3°. Eğim yalnız çizimde; metin düz
        // metin olarak kalır, TalkBack olduğu gibi okur.
        Metin(
            SpotMetinleri.ETIKET,
            stil = Sahne.kulisYazi.elNotuKucuk,
            renk = Sahne.defter.kursun,
            satirSiniri = 1,
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    rotationZ = ETIKET_EGIMI
                    transformOrigin = TransformOrigin(0f, 0.5f)
                },
        )
        YuvarlakDugme(
            simge = Simgeler.Kapat,
            aciklama = SpotMetinleri.KAPAT,
            onClick = onKapat,
            modifier = Modifier.testTag(SPOT_KAPAT),
        )
    }
}

@Composable
private fun Soru(metin: String) {
    Metin(
        metin,
        stil = Sahne.yazi.levhaGenis,
        renk = Sahne.defter.murekkep,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 2.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/** Bilgi notu (`kursun`, ortalı); hata notunun başında kırmızı kalem çizgisi (§6.13), metni `murekkep`. */
@Composable
private fun Not(metin: String?, hata: Boolean) {
    if (metin == null) return
    val d = Sahne.defter
    Metin(
        metin,
        stil = Sahne.yazi.etiket.copy(textAlign = if (hata) TextAlign.Start else TextAlign.Center),
        renk = if (hata) d.murekkep else d.kursun,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .then(if (hata) Modifier.solKalemCizgisi(d.kirmiziKalem).padding(start = 22.dp, top = 8.dp, bottom = 8.dp) else Modifier)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dugmeler(kilitli: Boolean, icerik: @Composable () -> Unit) {
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 10.dp)
            .alpha(if (kilitli) 0.55f else 1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { icerik() }
}

@Composable
private fun Isikta(m: SpotModeli.Isikta, isik: IsikYeri, onKabul: () -> Unit, onGec: () -> Unit) {
    val hareket = Sahne.hareket
    Soru(m.soru)
    key(m.aday.kayitId) {
        // Geçince yeni iş yandan kayarak ve solarak gelir (önceki öneriden ters yöne); ilk öneri yerinde.
        val yon = if (m.tur % 2 == 0) -1f else 1f
        val giris = remember { Animatable(if (hareket.uzamsal && m.tur > 0) 0f else 1f) }
        val solma = remember { Animatable(if (m.tur > 0 && !hareket.azalt) 0f else 1f) }
        LaunchedEffect(Unit) { if (hareket.uzamsal) giris.animateTo(1f, hareket.yay()) }
        LaunchedEffect(Unit) { if (!hareket.azalt) solma.animateTo(1f, hareket.solma()) }
        Column(
            Modifier.graphicsLayer {
                alpha = solma.value
                translationX = (1f - giris.value) * 40.dp.toPx() * -yon
            },
        ) {
            Plaka(m.aday, isik)
            Kunye(m.aday, m.bosAn)
        }
    }
    Not(m.not, m.notHata)
    Dugmeler(m.isleniyor) {
        BirincilDugme(
            SpotMetinleri.BUGUNE_AL, onClick = { if (!m.isleniyor) onKabul() },
            modifier = Modifier.testTag(SPOT_KABUL),
        )
        IkincilDugme(
            m.gecmeMetni, onClick = { if (!m.isleniyor) onGec() },
            renk = Sahne.defter.murekkep,
            modifier = Modifier
                .testTag(SPOT_GEC)
                .semantics { stateDescription = SpotMetinleri.hak(m.kalanPas) },
        )
    }
    HakNoktalari(m.kalanPas, m.pasHakki)
}

/**
 * Işığın altındaki işin künyesi: adı (Besley), tırnaklı sözü (`kursun` italik), ne zamandır beklediği (Kalam not
 * `kursun`), boş an. TalkBack tek cümle okur.
 */
@Composable
private fun Kunye(a: SpotAdayi, bosAn: BosAn?) {
    val d = Sahne.defter
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Metin(a.baslik, stil = Sahne.yazi.levhaBuyuk.copy(textAlign = TextAlign.Center), renk = d.murekkep, satirSiniri = 3)
        a.alt?.let {
            Spacer(Modifier.height(6.dp))
            Metin(it, stil = Sahne.yazi.etiket.copy(textAlign = TextAlign.Center, fontStyle = FontStyle.Italic), renk = d.kursun, satirSiniri = 2)
        }
        Spacer(Modifier.height(8.dp))
        Metin(
            SpotMetinleri.bekleme(a.bekledigiGun),
            stil = Sahne.kulisYazi.elNotuKucuk.copy(textAlign = TextAlign.Center),
            renk = d.kursun,
            modifier = Modifier.graphicsLayer { rotationZ = NOT_EGIMI },
        )
        SpotMetinleri.bosAn(bosAn)?.let {
            Spacer(Modifier.height(8.dp))
            Metin(it, stil = Sahne.yazi.kucuk.copy(textAlign = TextAlign.Center), renk = d.kursun)
        }
    }
}

/** Geçme hakları (§6.8): kalan hak 6 dp `murekkep` dolu nokta, harcanan 1.5 dp halka. Anlamı geçme düğmesinin durumunda. */
@Composable
private fun HakNoktalari(kalan: Int, hak: Int) {
    val murekkep = Sahne.defter.murekkep
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.Center,
    ) {
        repeat(hak) { i ->
            val dolu = i < kalan
            Spacer(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(6.dp)
                    .drawBehind {
                        if (dolu) {
                            drawCircle(murekkep)
                        } else {
                            val k = 1.5.dp.toPx()
                            drawCircle(murekkep, radius = size.minDimension / 2f - k / 2f, style = Stroke(k))
                        }
                    },
            )
        }
    }
}

@Composable
private fun Alindi(m: SpotModeli.Alindi, isik: IsikYeri, onGeriAl: () -> Unit, onBugun: (() -> Unit)?) {
    val hareket = Sahne.hareket
    Soru(SpotMetinleri.ALINDI_BASLIK)
    // Kabul: dairenin içine tik `yazilis` ile çizilir (§7.1); hareket azaltılmışsa ilk karede tam.
    var tikli by remember { mutableStateOf(hareket.azalt) }
    LaunchedEffect(Unit) { tikli = true }
    Plaka(m.aday, isik, tamam = tikli)
    Metin(
        m.metin,
        stil = Sahne.yazi.govde.copy(textAlign = TextAlign.Center),
        renk = Sahne.defter.murekkep,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Not(m.not, hata = false)
    if (onBugun != null || m.geriAlinabilir) {
        Dugmeler(m.isleniyor) {
            if (onBugun != null) {
                BirincilDugme(SpotMetinleri.BUGUNDE_GOR, onClick = onBugun, modifier = Modifier.testTag(SPOT_BUGUN))
            }
            if (m.geriAlinabilir) {
                IkincilDugme(
                    SpotMetinleri.GERI_AL, onClick = { if (!m.isleniyor) onGeriAl() },
                    renk = Sahne.defter.murekkep,
                    modifier = Modifier.testTag(SPOT_GERI_AL),
                )
            }
        }
    }
}

@Composable
private fun Dinleniyor(m: SpotModeli.Dinleniyor, onBirTurDaha: () -> Unit) {
    Soru(SpotMetinleri.DINLENIYOR_BASLIK)
    Plaka(aday = null, isik = null)
    Metin(
        m.metin,
        stil = Sahne.yazi.govde.copy(textAlign = TextAlign.Center),
        renk = Sahne.defter.kursun,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    Dugmeler(false) {
        IkincilDugme(SpotMetinleri.BIR_TUR_DAHA, onClick = onBirTurDaha, renk = Sahne.defter.murekkep, modifier = Modifier.testTag(SPOT_TUR))
    }
}

/**
 * Işık lekesi ve büyük plaka: plaka izi (1 px kart kenarı), içinde işin gravürü ([GravurPlakasi], mürekkep ikili ton;
 * koyu temada açık baskı kâğıdına basılı). [aday] yoksa (dinleniyor) boş yer: kesikli kurşun çerçeve, ışık yok.
 * [tamam] verilirse (kabul) plakanın sağ üstünde el çizimi daire ve tik; `false` → `true` geçişinde çizilir. Süstür
 * (TalkBack okumaz).
 */
@Composable
private fun Plaka(aday: SpotAdayi?, isik: IsikYeri?, tamam: Boolean? = null) {
    val d = Sahne.defter
    val r = plakaRenkleri()
    Box(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .then(
                if (isik != null) {
                    Modifier.onGloballyPositioned { isik.plaka = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) }
                } else {
                    Modifier
                },
            )
            .padding(top = 14.dp, bottom = 18.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val kose = Sahne.olcu.kose
        if (aday == null) {
            Spacer(
                Modifier
                    .fillMaxWidth(PLAKA_ORANI)
                    .aspectRatio(PLAKA_EN_BOY * 1.6f)
                    .kesikCerceve(d.kursun.copy(alpha = 0.6f), Sahne.olcu.koseYaricapi.value),
            )
            return@Box
        }
        Box(
            Modifier
                .fillMaxWidth(PLAKA_ORANI)
                .aspectRatio(PLAKA_EN_BOY)
                .then(if (r.acikBaski) Modifier.clip(kose).background(r.kagit) else Modifier)
                .border(1.dp, kartKenari(), kose)
                .padding(10.dp),
        ) {
            GravurPlakasi(aday.cizim, PlakaDurumu(kagitTakimi(), 1f, false, murekkep = r.murekkep, kagit = r.kagit), Modifier.fillMaxSize())
        }
        if (tamam != null) TamamIsareti(tamam, Modifier.align(Alignment.TopEnd).padding(end = 12.dp))
    }
}

/** Kabul işareti: 42 dp el çizimi daire (`murekkep`), içine `yazilis` ile tik; [tamam] yanlışken hiçbir şey görünmez. */
@Composable
private fun TamamIsareti(tamam: Boolean, modifier: Modifier) {
    val d = Sahne.defter
    val tik = rememberKalemIzi(tamam, yazilis = true, gecikmeMs = TIK_GECIKMESI_MS)
    val daire = rememberKalemIzi(tamam)
    Box(modifier.size(TAMAM_CAPI), contentAlignment = Alignment.Center) {
        ElDairesi(d.murekkep, cap = TAMAM_CAPI, iz = daire, tohum = "spot")
        ElTiki(d.murekkep, boyut = TAMAM_CAPI * (22f / 46f), kalinlik = 2.6.dp, iz = tik, tohum = "spot")
    }
}

private const val PLAKA_ORANI = 0.62f
private const val PLAKA_EN_BOY = 1.28f
private val TAMAM_CAPI = 42.dp

/** Kabul işaretinde tik, daire çizilmeye başladıktan bu kadar sonra (ms). */
private const val TIK_GECIKMESI_MS = 160

/** Işık lekesinin yarıçapı, kart eninin oranı (§6.8). */
private const val LEKE_ORANI = 0.45f

/** El yazısı etiketin eğimi (derece; sol ucundan döner, sağ ucu yukarı kalkar). */
private const val ETIKET_EGIMI = -3f

/** "N gündür sırasını bekliyor" Kalam notunun eğimi (derece). */
private const val NOT_EGIMI = -2f
