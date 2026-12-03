package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.bilesen.ElTiki
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKart
import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.bilesen.kagitKaymasi
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import dev.eren.ajanda.ekran.sahne.tema.Agirlik
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.tema.YaziRengi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEkleyen
import dev.eren.ajanda.ekran.sahne.veri.AyrintiGecmisi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiModeli
import dev.eren.ajanda.ekran.sahne.veri.AyrintiReti

/** Bölüm başlığı ("Not", "Fotoğraflar" …): `etiket` 600, `s-soft`, alt 10 dp (§3.7). */
@Composable
internal fun BolumBasligi(yazi: String, modifier: Modifier = Modifier) {
    Metin(
        yazi,
        stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
        renk = Sahne.renk.soluk,
        modifier = modifier.padding(bottom = 10.dp).semantics { heading() },
    )
}

/**
 * Başlığın üstündeki durum notu (DEFTER.md §5.3, §6.5): Kalam kenar notu, `kursun`, −3°. Tamamlanmışta önünde
 * `murekkep` el çizimi tik; taslağın notu kurşundur (renk tek başına anlam taşımaz: söz ve tik).
 */
@Composable
internal fun DurumHapi(yazi: String, taslak: Boolean, tamam: Boolean, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    Row(
        modifier
            .heightIn(min = 32.dp)
            .graphicsLayer {
                rotationZ = -3f
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (tamam) ElTiki(d.murekkep, boyut = 18.dp, kalinlik = 2.2.dp, tohum = yazi)
        Metin(yazi, stil = Sahne.kulisYazi.elNotu, renk = d.kursun)
    }
}

/** Ayrıntı metni (not): Ysabeau `murekkep`, seçilip kopyalanabilir. */
@Composable
internal fun NotBolumu(not: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        BolumBasligi("Not")
        SelectionContainer {
            Metin(not, stil = Sahne.yazi.govdeBuyuk, renk = Sahne.defter.murekkep)
        }
    }
}

/**
 * Bölge kartı (§3.7 varış kartı; DEFTER.md §6.5): kâğıt kart, solda küçük mürekkep harita çizimi (gerçek harita değil,
 * §11) ve varış işareti; sağda yalnız bölgenin adı "@ ⟨ad⟩" (YOL-HARITASI 4.3: konum gösterilmez) ve varış hatırlatması.
 */
@Composable
internal fun BolgeKarti(bolge: String, varis: List<String>, pencere: String?, modifier: Modifier = Modifier) {
    val d = Sahne.defter
    val ust = when {
        varis.isEmpty() -> "Bölge"
        varis.size > 1 -> "Varınca ve çıkınca hatırlatır"
        else -> "Varınca hatırlatır"
    } + (pencere?.let { " · $it" } ?: "")
    KagitKart(
        modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "$bolge bölgesi, ${ust.lowercase(TURKCE)}" },
        kenar = d.cizgi,
        kayma = kagitKaymasi(bolge),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HaritaResmi(Modifier.size(84.dp).border(1.dp, d.kursun.copy(alpha = 0.35f)).padding(4.dp), halka = varis.isNotEmpty())
            Column(Modifier.weight(1f)) {
                Metin(ust, stil = Sahne.yazi.levhaAlt, modifier = Modifier.padding(bottom = 4.dp), renk = d.kursun)
                Metin("@ $bolge", stil = Sahne.yazi.kartBaslik, renk = d.murekkep)
            }
        }
    }
}

/** Başlıklı bağlantılar: iki sütun, 10 dp ara; kâğıt kart (4 dp, 1 px `cizgi`), küçük resim + ad + tür (§6.5). */
@Composable
internal fun BaglantiIzgarasi(baglantilar: List<AyrintiBaglantisi>, onAc: (AyrintiBaglantisi) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (ikili in baglantilar.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in ikili) BaglantiKarti(b, onAc, Modifier.weight(1f))
                if (ikili.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BaglantiKarti(b: AyrintiBaglantisi, onAc: (AyrintiBaglantisi) -> Unit, modifier: Modifier) {
    val d = Sahne.defter
    KagitKart(modifier, kenar = d.cizgi, kayma = kagitKaymasi(b.ad)) {
        Column(
            Modifier
                .then(if (b.acilabilir) Modifier.clickable(role = Role.Button, onClickLabel = "Aç") { onAc(b) } else Modifier)
                .semantics(mergeDescendants = true) { contentDescription = b.okunus }
                .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BaglantiResmi(b.tur, Modifier.fillMaxWidth().aspectRatio(1.6f).border(1.dp, d.kursun.copy(alpha = 0.35f)))
            Column(Modifier.padding(horizontal = 2.dp)) {
                Metin(b.ad, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = d.murekkep, satirSiniri = 2)
                Metin(b.altSatir, stil = Sahne.yazi.kucuk, renk = d.kursun, satirSiniri = 1)
            }
        }
    }
}

/** Hatırlatmalar (§6.5): 4 dp köşeli kâğıt etiketler, zil simgesi `murekkep`; varış "Varınca" / "Çıkınca", konum simgesiyle. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HatirlatmaHaplari(hatirlatmalar: List<String>, varis: List<String>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (h in hatirlatmalar) Hap(Simgeler.Zil, h)
        for (v in varis) Hap(AyrintiSimgeleri.Konum, v)
    }
}

@Composable
private fun Hap(simge: ImageVector, yazi: String) {
    val d = Sahne.defter
    Row(
        Modifier
            .heightIn(min = 42.dp)
            .clip(KagitKose)
            .kagitDokusu(d.kagitKart, doku = 0.5f, kayma = kagitKaymasi(yazi))
            .border(1.dp, d.cizgi, KagitKose)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Simge(simge, aciklama = null, modifier = Modifier.size(19.dp), renk = d.murekkep)
        Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = Agirlik.Orta550), renk = d.murekkep)
    }
}

/** Boş sekme sayfası: gizlenmez, içinde boş metni olur (§8.5). */
@Composable
internal fun BosSayfa(yazi: String, modifier: Modifier = Modifier) {
    Metin(yazi, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk, modifier = modifier.padding(vertical = 18.dp))
}

/** Kaydın kaynağı ("Ekleyen", Tabela'dan): elle, asistan, PC oturumu; alıntı, ekleniş zamanı ve gönderim durumu. */
@Composable
internal fun EkleyenBolumu(e: AyrintiEkleyen, bekleyen: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        BolumBasligi("Ekleyen")
        Metin(e.metin, stil = Sahne.yazi.govde)
        e.alinti?.let {
            Row(Modifier.padding(top = 10.dp)) {
                Box(Modifier.padding(end = 12.dp).size(width = 3.dp, height = 22.dp).background(Sahne.defter.cizgi))
                Metin("“$it”", stil = Sahne.yazi.govdeBuyuk, renk = Sahne.renk.soluk, modifier = Modifier.weight(1f))
            }
        }
        Metin(
            listOfNotNull(e.eklendi, bekleyen).joinToString(" · "),
            stil = Sahne.yazi.kucuk, renk = Sahne.renk.soluk, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/**
 * Bilgi kartı (ertelenen işaret, ret girdisi): kâğıt kart (4 dp, 1 px `cizgi`), solda simge. [sapma]: plandan sapma
 * (gönderilemeyen değişiklik; DEFTER.md §2.3, §6.13): solda 3 dp `kirmiziKalem` dikey çizgi.
 */
@Composable
private fun BilgiKarti(
    simge: ImageVector,
    baslik: String,
    metin: String,
    modifier: Modifier = Modifier,
    sapma: Boolean = false,
    alt: (@Composable () -> Unit)? = null,
) {
    val d = Sahne.defter
    KagitKart(modifier.fillMaxWidth(), kenar = d.cizgi, kayma = kagitKaymasi(baslik)) {
        Row(
            Modifier
                .then(
                    if (sapma) {
                        Modifier.drawBehind { drawRect(d.kirmiziKalem, size = Size(3.dp.toPx(), size.height)) }
                    } else {
                        Modifier
                    },
                )
                .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = if (alt != null) 6.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Simge(simge, aciklama = null, modifier = Modifier.padding(top = 1.dp).size(22.dp), renk = d.murekkep)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Metin(baslik, stil = Sahne.yazi.satirAd, renk = d.murekkep)
                Metin(metin, stil = Sahne.yazi.etiket, renk = d.kursun)
                alt?.invoke()
            }
        }
    }
}

/**
 * "Servis güncellenince eşitlenecek" (`KayitGorunumu.ertelenen`). [atDugmesi]: "Bekleyen değişikliği at"
 * (`Cekirdek.ertelenenleriAt`), bayrak arkasında; koordinatör bağlanmasını istemiyor.
 */
@Composable
internal fun ErtelenenKarti(atDugmesi: Boolean, onAt: () -> Unit, modifier: Modifier = Modifier) {
    BilgiKarti(
        AyrintiSimgeleri.Esitle,
        "Servis güncellenince eşitlenecek",
        "Bu kayıttaki son değişiklik telefonda bekliyor; Eren servisi güncellenince kendiliğinden gider.",
        modifier,
        alt = if (atDugmesi) ({ HapDugme("Bekleyen değişikliği at", onClick = onAt, dolu = false, onayDugmesi = true) }) else null,
    )
}

/** Ret listesindeki girdi (eski ayrıntının uyarı kartı): neden; "Düzelt" forma, "At" sorup atar. */
@Composable
internal fun RetKarti(r: AyrintiReti, onDuzelt: ((String) -> Unit)?, onAt: (String) -> Unit, modifier: Modifier = Modifier) {
    BilgiKarti(
        AyrintiSimgeleri.Uyari,
        r.baslik,
        "${r.neden} ${r.zaman.replaceFirstChar { it.titlecase(TURKCE) }}.",
        modifier,
        sapma = true,
        alt = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.duzeltilebilir && onDuzelt != null) HapDugme("Düzelt", onClick = { onDuzelt(r.islemId) }, onayDugmesi = true)
                HapDugme("At", onClick = { onAt(r.islemId) }, dolu = false, onayDugmesi = true)
            }
        },
    )
}

/** Değişiklik geçmişi (PC'den istenir): önce düğme, sonra satırlar, "Daha eskiler". */
@Composable
internal fun GecmisBolumu(g: AyrintiGecmisi, onIste: (Long?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        BolumBasligi("Değişiklik geçmişi")
        if (!g.istendi) {
            HapDugme("Geçmişi göster", onClick = { onIste(null) }, dolu = false, onayDugmesi = true)
            return@Column
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in g.satirlar) Metin(s, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
            when {
                g.kullanilamaz != null -> Metin(g.kullanilamaz, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                g.hata != null -> Metin(g.hata, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                g.yukleniyor -> Metin("Yükleniyor…", stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
                g.satirlar.isEmpty() -> Metin("Kayıtlı değişiklik yok.", stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
            }
            if (g.kullanilamaz != null) {
                HapDugme("Yeniden dene", onClick = { onIste(null) }, dolu = false, onayDugmesi = true)
            } else if (g.devami && !g.yukleniyor) {
                HapDugme("Daha eskiler", onClick = { onIste(g.sonRev) }, dolu = false, onayDugmesi = true)
            }
        }
    }
}

/** Sayfanın sonundaki ikincil eylemler: İptal et, Sil (yıkıcı; tostla geri alınır). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IkincilEylemler(m: AyrintiModeli, onIptal: (() -> Unit)?, onSil: (() -> Unit)?, modifier: Modifier = Modifier) {
    if (onIptal == null && onSil == null) return
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        onIptal?.let { HapDugme(if (m.kayit?.ornekTarihi != null) "Bu günü iptal et" else "İptal et", onClick = it, dolu = false) }
        onSil?.let { HapDugme(if (m.tekrarli) "Seriyi sil" else "Sil", onClick = it, dolu = false) }
    }
}
