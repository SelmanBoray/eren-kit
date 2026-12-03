package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.delay

/*
 * Kâğıt yüzeyler ve durum parçaları (DEFTER.md §4.3, §6.13): not kâğıdı, çizgili sayfa, pencere, durum şeridi,
 * bağlantı göstergesi, yükleniyor iskeleti, hata notu, boş durum metni.
 */

/** Durumun tonu: rengi ve biçimi noktada taşınır; anlam metindedir (DEFTER.md §10.4). */
enum class DurumTonu { IYI, SURUYOR, CEVRIMDISI, UYARI }

/**
 * Durum noktası (DEFTER.md §10.4 "bağlantı durumu"): iyi `murekkep` dolu, sürüyor `kursun` dolu, çevrimdışı `kursun`
 * halka, uyarı `kirmiziKalem` dolu. Biçim (dolu / halka) ve yanındaki metin rengi tek başına bırakmaz.
 */
@Composable
fun DurumNoktasi(t: DurumTonu, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val r = when (t) {
        DurumTonu.IYI -> d.murekkep
        DurumTonu.SURUYOR, DurumTonu.CEVRIMDISI -> d.kursun
        DurumTonu.UYARI -> d.kirmiziKalem
    }
    Box(
        modifier
            .size(9.dp)
            .clip(CircleShape)
            .then(if (t == DurumTonu.CEVRIMDISI) Modifier.border(2.dp, r, CircleShape) else Modifier.background(r)),
    )
}

/**
 * Bağlantı göstergesi: nokta + kısa metin ("Bağlı", "Çevrimdışı · 2 bekliyor") küçük kâğıt etiket üstünde
 * (`kagitKart` + doku, 4 dp, 1 px `cizgi` kenar). Dokununca ayrıntı penceresi. Görünür boy 36 dp, dokunma alanı 48 dp.
 */
@Composable
fun GostergeHapi(kisa: String, ton: DurumTonu, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val kose = Sahne.olcu.kose
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .clip(kose)
            .clickable(role = Role.Button, onClickLabel = "Ayrıntı", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "Eren servisi bağlantısı: $kisa" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .widthIn(max = 200.dp)
                .clip(kose)
                .kagitDokusu(zemin = d.kagitKart, doku = 0.5f)
                .border(1.dp, d.cizgi, kose)
                .padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            DurumNoktasi(ton)
            Metin(
                kisa, stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.Medium),
                renk = d.murekkep, satirSiniri = 1,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * Durum şeridi (eşleşme yok, hatırlatma sorunu, gönderilemeyenler): sayfaya iliştirilmiş kâğıt şerit (`kagitKart` +
 * doku, 4 dp, 1 px `cizgi` kenar, gölgesiz); solda ton noktası, metin, sağda ikincil düğme. Uyarı tonunda başında 3 dp
 * `kirmiziKalem` dikey çizgi (sapma). Metne dokunmak [onGovde] (varsa) yapar.
 */
@Composable
fun DurumSeridi(
    metin: String,
    dugme: String,
    ton: DurumTonu,
    onDugme: () -> Unit,
    modifier: Modifier = Modifier,
    onGovde: (() -> Unit)? = null,
) {
    val d = Sahne.defter
    val kose = Sahne.olcu.kose
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(kose)
            .kagitDokusu(zemin = d.kagitKart, doku = 0.5f, kayma = kagitKaymasi(metin))
            .border(1.dp, d.cizgi, kose)
            .then(if (ton == DurumTonu.UYARI) Modifier.solKalemCizgisi(d.kirmiziKalem) else Modifier)
            .then(if (onGovde != null) Modifier.clickable(onClickLabel = "Ayrıntı", onClick = onGovde) else Modifier)
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DurumNoktasi(ton)
        Metin(metin, stil = Sahne.yazi.etiket, renk = d.murekkep, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        HapDugme(dugme, onClick = onDugme, dolu = false, onayDugmesi = true, modifier = Modifier.semantics { contentDescription = "$dugme: $metin" })
    }
}

/**
 * Kenar boşluğuna kalemle çekilmiş dikey çizgi ([kalinlik] 3 dp, [renk] çoğunlukla `kirmiziKalem`): hata notu, hata
 * tostu, gönderilemeyen satırı. Kutunun solundan 8 dp içeride, üstten ve alttan 10 dp payla; içerik en az 16 dp sol
 * pay bırakmalıdır.
 */
fun Modifier.solKalemCizgisi(renk: Color, kalinlik: Dp = 3.dp): Modifier = drawWithContent {
    drawContent()
    val k = kalinlik.toPx()
    val x = 8.dp.toPx() + k / 2f
    val p = 10.dp.toPx()
    drawLine(renk, Offset(x, p), Offset(x, size.height - p), strokeWidth = k, cap = StrokeCap.Round)
}

/**
 * Not kâğıdı (DEFTER.md §4.3): `kagitKart` + doku, üst kenarı yırtık ([YirtikKenar], Kulis izin notu); izin anı, hata,
 * Tarihsizler'deki notlar, birleştirme şeridi. [egim] derece (izin notu −1.5°; listede 0). [solCizgi] verilirse içerik
 * başında 3 dp dikey kalem çizgisi ([solKalemCizgisi]). Gölge `golge2` (3 dp), yalnız alt köşeler yuvarlak.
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
    val alt = RoundedCornerShape(bottomStart = Sahne.olcu.koseYaricapi, bottomEnd = Sahne.olcu.koseYaricapi)
    Column(modifier.graphicsLayerEgim(egim)) {
        YirtikKenar(Modifier.fillMaxWidth().height(NOT_YIRTIK_BOY), zemin = d.kagitKart, doku = 0.5f)
        Column(
            Modifier
                .fillMaxWidth()
                .kagitGolgesi(Sahne.olcu.golge2, alt)
                .kagitDokusu(zemin = d.kagitKart, doku = 0.5f, kayma = kayma)
                .then(if (solCizgi != null) Modifier.solKalemCizgisi(solCizgi) else Modifier)
                .padding(start = if (solCizgi != null) 22.dp else 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            content = icerik,
        )
    }
}

private val NOT_YIRTIK_BOY = 22.dp

private fun Modifier.graphicsLayerEgim(egim: Float): Modifier =
    if (egim == 0f) this else graphicsLayer { rotationZ = egim }

/**
 * Çizgili sayfa satırı (DEFTER.md §4.3): satırın altında 1 px `cizgi`, [solBosluk]'tan başlar, sağda kutunun kenarına
 * gider. Satırın kendi zemini yoktur (kart değil, defter satırı). Tembel listede her satıra bu verilir; düz listede
 * [CizgiliSayfa].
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

/**
 * Çizgili sayfa (DEFTER.md §4.3): [ogeler]'i alt alta, her birinin altına [defterSatiri] çizgisiyle dizer. Tarihsizler,
 * yoğun gün sırası, Ayarlar ve Silinenler. Sayfa zemini dokunun kendisidir (bu kap zemin boyamaz).
 */
@Composable
fun <T> CizgiliSayfa(
    ogeler: List<T>,
    modifier: Modifier = Modifier,
    solBosluk: Dp = Sahne.olcu.kenar,
    satir: @Composable (T) -> Unit,
) {
    Column(modifier) {
        for (o in ogeler) {
            Box(Modifier.fillMaxWidth().defterSatiri(solBosluk)) { satir(o) }
        }
    }
}

/**
 * Pencerenin kâğıdı (DEFTER.md §4.3): `kagit` + doku, 4 dp, `golge4`; başlık Besley `kartBaslik`, kaydırılabilir gövde,
 * düğmeler sağa yaslı. [SahnePenceresi] bunu `Dialog` içinde çizer; katalog ve önizleme doğrudan kullanır.
 */
@Composable
fun PencereKagidi(
    baslik: String,
    dugmeler: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    govde: @Composable ColumnScope.() -> Unit,
) {
    val kose = Sahne.olcu.kose
    Column(
        modifier
            .widthIn(max = 520.dp)
            .kagitGolgesi(Sahne.olcu.golge4, kose)
            .clip(kose)
            .kagitDokusu()
            .padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 12.dp),
    ) {
        Metin(ayiriciyiBagla(baslik), stil = Sahne.yazi.kartBaslik, renk = Sahne.defter.murekkep, modifier = Modifier.semantics { heading() })
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = govde,
        )
        Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(6.dp)) { dugmeler() }
    }
}

/**
 * " · " ayırıcısını önceki kelimeye bağlar (önündeki boşluk bölünmez boşluk olur): dar pencerede satır "·" ile
 * başlamasın. Görünüş ve okunuş aynı; satır yalnız ayırıcıdan sonra kırılabilir.
 */
internal fun ayiriciyiBagla(metin: String): String = metin.replace(" · ", " · ")

/** Sahne'nin penceresi: ortada [PencereKagidi]. Dışına dokunmak ya da geri kapatır. */
@Composable
fun SahnePenceresi(
    baslik: String,
    onKapat: () -> Unit,
    dugmeler: @Composable () -> Unit,
    govde: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onKapat) {
        PencereKagidi(baslik, dugmeler, Modifier.padding(8.dp), govde)
    }
}

/** Yükleniyor iskeletinin gecikmesi: ilk 600 ms hiçbir şey (DEFTER.md §6.13). */
const val ISKELET_GECIKMESI_MS = 600L

/**
 * Yükleniyor (DEFTER.md §6.13): ilk [ISKELET_GECIKMESI_MS] hiçbir şey; sonra kurşunla çizilmiş iskelet: [kartlar] boş
 * kâğıt kart, içlerinde 2–3 `oluk` renkli 10 dp çizgi (satır yeri). Parıltı yok. [yukseklik] kart başına. Dekoratiftir
 * (TalkBack'e yükleniyor bilgisini ekran verir).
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
                golge = Sahne.olcu.golge1,
                kenar = d.cizgi,
                kayma = kagitKaymasi(i),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val oranlar = if (i % 2 == 0) listOf(0.62f, 0.38f) else listOf(0.5f, 0.72f, 0.3f)
                    for (o in oranlar) {
                        Spacer(Modifier.fillMaxWidth(o).height(10.dp).clip(Sahne.olcu.kose).background(d.oluk))
                    }
                }
            }
        }
    }
}

/**
 * Hata (DEFTER.md §6.13): [NotKagidi], başında 3 dp `kirmiziKalem` dikey çizgi, metin Ysabeau `murekkep`, eylem
 * ikincil düğme (varsa).
 */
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

/** Boş durum metni (DEFTER.md §6.13): mevcut boş metin olduğu gibi, Ysabeau `kursun`. */
@Composable
fun BosMetni(metin: String, modifier: Modifier = Modifier) {
    Metin(metin, stil = Sahne.yazi.govde, renk = Sahne.defter.kursun, modifier = modifier)
}
