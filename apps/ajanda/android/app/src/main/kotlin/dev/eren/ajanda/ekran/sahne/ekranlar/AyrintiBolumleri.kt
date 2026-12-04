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
import dev.eren.ajanda.ekran.sahne.tema.Agirlik
import dev.eren.ajanda.ekran.sahne.tema.LevhaTakimi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.tema.YaziRengi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.AyrintiEkleyen
import dev.eren.ajanda.ekran.sahne.veri.KokenNotu
import androidx.compose.ui.platform.testTag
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

/** Başlığın üstündeki durum hap'ı: taslakta kesikli karakalem çerçeve, tamamlanmışta tik (renk tek başına anlam taşımaz). */
@Composable
internal fun DurumHapi(yazi: String, taslak: Boolean, tamam: Boolean, modifier: Modifier = Modifier) {
    val murekkep = Sahne.renk.murekkep
    Row(
        modifier
            .heightIn(min = 32.dp)
            .clip(Sahne.olcu.hap)
            .then(
                if (taslak) {
                    Modifier.drawBehind {
                        val k = 1.5.dp.toPx()
                        drawRoundRect(
                            murekkep, topLeft = Offset(k / 2, k / 2), size = Size(size.width - k, size.height - k),
                            cornerRadius = CornerRadius(size.height / 2),
                            style = Stroke(k, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                        )
                    }
                } else {
                    Modifier.background(Sahne.renk.yuz)
                },
            )
            .padding(start = if (tamam) 8.dp else 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (tamam) Simge(Simgeler.Tik, aciklama = null, modifier = Modifier.size(18.dp))
        Metin(yazi, stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.SemiBold))
    }
}

/** Ayrıntı metni (not): seçilip kopyalanabilir. */
@Composable
internal fun NotBolumu(not: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        BolumBasligi("Not")
        SelectionContainer {
            Metin(not, stil = Sahne.yazi.govdeBuyuk)
        }
    }
}

/**
 * Bölge kartı (§3.7 varış kartı): kaydın renginde, solda küçük harita çizimi (gerçek harita değil, §11) ve sürekli
 * varış halkası; sağda yalnız bölgenin adı "@ ⟨ad⟩" (YOL-HARITASI 4.3: konum gösterilmez) ve varış hatırlatması.
 */
@Composable
internal fun BolgeKarti(bolge: String, varis: List<String>, pencere: String?, takim: LevhaTakimi, modifier: Modifier = Modifier) {
    val ust = when {
        varis.isEmpty() -> "Bölge"
        varis.size > 1 -> "Varınca ve çıkınca hatırlatır"
        else -> "Varınca hatırlatır"
    } + (pencere?.let { " · $it" } ?: "")
    YaziRengi(takim.yazi) {
        Row(
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(takim.zemin)
                .semantics(mergeDescendants = true) { contentDescription = "$bolge bölgesi, ${ust.lowercase(TURKCE)}" }
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            HaritaResmi(takim, Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)), halka = varis.isNotEmpty())
            Column(Modifier.weight(1f)) {
                Metin(ust, stil = Sahne.yazi.levhaAlt, modifier = Modifier.padding(bottom = 4.dp), renk = takim.yazi.copy(alpha = 0.88f))
                Metin("@ $bolge", stil = Sahne.yazi.kartBaslik)
            }
        }
    }
}

/** Başlıklı bağlantılar: iki sütun, 10 dp ara; kart `s-yuz`, köşe 20, küçük resim + ad + tür (§3.7). */
@Composable
internal fun BaglantiIzgarasi(baglantilar: List<AyrintiBaglantisi>, takim: LevhaTakimi, onAc: (AyrintiBaglantisi) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (ikili in baglantilar.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (b in ikili) BaglantiKarti(b, takim, onAc, Modifier.weight(1f))
                if (ikili.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BaglantiKarti(b: AyrintiBaglantisi, takim: LevhaTakimi, onAc: (AyrintiBaglantisi) -> Unit, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Sahne.renk.yuz)
            .then(
                if (b.acilabilir) Modifier.clickable(role = Role.Button, onClickLabel = "Aç") { onAc(b) } else Modifier,
            )
            .semantics(mergeDescendants = true) { contentDescription = b.okunus }
            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BaglantiResmi(b.tur, takim, Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.padding(horizontal = 2.dp)) {
            Metin(b.ad, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), satirSiniri = 2)
            Metin(b.altSatir, stil = Sahne.yazi.kucuk, renk = Sahne.renk.soluk, satirSiniri = 1)
        }
    }
}

/** Hatırlatmalar: 42 dp hap'lar, zil simgesi; varış hatırlatması "Varınca" / "Çıkınca" hap'ı, konum simgesiyle. */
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
    Row(
        Modifier
            .heightIn(min = 42.dp)
            .clip(Sahne.olcu.hap)
            .background(Sahne.renk.yuz)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Simge(simge, aciklama = null, modifier = Modifier.size(19.dp))
        Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = Agirlik.Orta550))
    }
}

/** Boş sekme sayfası: gizlenmez, içinde boş metni olur (§8.5). */
@Composable
internal fun BosSayfa(yazi: String, modifier: Modifier = Modifier) {
    Metin(yazi, stil = Sahne.yazi.govde, renk = Sahne.renk.soluk, modifier = modifier.padding(vertical = 18.dp))
}

/**
 * Kaydın kaynağı ("Ekleyen", Tabela'dan): elle, asistan, PC oturumu; alıntı, ekleniş zamanı ve gönderim durumu.
 * Kendiliğinden eklenen planda ([AyrintiEkleyen.koken]) bölüm "Köken" adını alır ve [onGeriAl] verilmişse altında "Geri al"
 * (EZBER.md §4.6 adım 3–4). Köken satırı kartın "bildirimden" notu düşse de kalır.
 */
@Composable
internal fun EkleyenBolumu(e: AyrintiEkleyen, bekleyen: String?, modifier: Modifier = Modifier, onGeriAl: (() -> Unit)? = null) {
    Column(modifier.then(if (e.koken) Modifier.testTag(AYRINTI_KOKEN) else Modifier)) {
        BolumBasligi(if (e.koken) KokenNotu.BASLIK else "Ekleyen")
        Metin(e.metin, stil = Sahne.yazi.govde)
        e.alinti?.let {
            Row(Modifier.padding(top = 10.dp)) {
                Box(Modifier.padding(end = 12.dp).size(width = 3.dp, height = 22.dp).clip(Sahne.olcu.hap).background(Sahne.renk.cizgi))
                Metin("“$it”", stil = Sahne.yazi.govdeBuyuk, renk = Sahne.renk.soluk, modifier = Modifier.weight(1f))
            }
        }
        Metin(
            listOfNotNull(e.eklendi, bekleyen).joinToString(" · "),
            stil = Sahne.yazi.kucuk, renk = Sahne.renk.soluk, modifier = Modifier.padding(top = 8.dp),
        )
        if (e.koken && onGeriAl != null) {
            Box(Modifier.padding(top = 12.dp)) {
                HapDugme(KokenNotu.GERI_AL, onClick = onGeriAl, dolu = false, modifier = Modifier.testTag(AYRINTI_KOKEN_GERI_AL))
            }
        }
    }
}

/** Köken satırının ve "Geri al"ının test etiketleri. */
const val AYRINTI_KOKEN = "ayrinti_koken"
const val AYRINTI_KOKEN_GERI_AL = "ayrinti_koken_geri_al"

/** Yüzey kartı (ertelenen işaret, ret girdisi): `s-yuz`, köşe 20, solda simge. */
@Composable
private fun BilgiKarti(simge: ImageVector, baslik: String, metin: String, modifier: Modifier = Modifier, alt: (@Composable () -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Sahne.renk.yuz)
            .padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = if (alt != null) 6.dp else 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Simge(simge, aciklama = null, modifier = Modifier.padding(top = 1.dp).size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Metin(baslik, stil = Sahne.yazi.satirAd)
            Metin(metin, stil = Sahne.yazi.etiket, renk = Sahne.renk.soluk)
            alt?.invoke()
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
