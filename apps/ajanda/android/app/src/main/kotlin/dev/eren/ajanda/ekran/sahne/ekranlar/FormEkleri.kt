package dev.eren.ajanda.ekran.sahne.ekranlar

import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.PlakaDurumu
import dev.eren.ajanda.ekran.sahne.cizim.GravurPlakasi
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.cizim.CIZIM_ANAHTARLARI
import dev.eren.ajanda.ekran.sahne.cizim.varsayilanLevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ekran.sahne.veri.BaglantiDenetimi
import dev.eren.ajanda.ekran.sahne.veri.FormBaglantisi
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormKapisi
import dev.eren.ajanda.ekran.sahne.veri.FormV3
import dev.eren.ajanda.ekran.sahne.veri.V3Eylemi

/** Çizim anahtarlarının okunur adları (seçicide ve TalkBack'te). Bilinmeyen anahtar kendisiyle yazılır. */
internal val CIZIM_ADLARI: Map<String, String> = mapOf(
    "genel" to "Genel", "araba" to "Araba", "banka" to "Banka", "dis" to "Diş", "dogum_gunu" to "Doğum günü",
    "doktor" to "Doktor", "ev" to "Ev", "fatura" to "Fatura", "ilac" to "İlaç", "is" to "İş", "kahve" to "Kahve",
    "kargo" to "Kargo", "kitap" to "Kitap", "market" to "Market", "okul" to "Okul", "sac" to "Saç",
    "seyahat" to "Seyahat", "spor" to "Spor", "telefon" to "Telefon", "temizlik" to "Temizlik", "toplanti" to "Toplantı",
    "yemek" to "Yemek", "kamp" to "Kamp", "evcil" to "Evcil hayvan", "bitki" to "Bitki", "tamir" to "Tamir",
    "camasir" to "Çamaşır", "eglence" to "Eğlence", "mektup" to "Mektup",
)

/** v3 bölümlerinin dürüst notu: yazma yolu bağlanana kadar bu alanlar kayda gitmez ([FormKapisi]). */
@Composable
internal fun V3Notu() {
    if (!FormKapisi.V3_YOLU_BAGLI) FormSorunMetni("Bu sürümde kayda yazılmıyor; form kapanınca kaybolur.", soluk = true)
}

/**
 * Çizim seçici: 29 anahtarlık takım, her biri kendi renginde küçük levha. İlk kutu "Öneri" (başlıktan; elle seçimi
 * kaldırır). Elle seçim öneriyi ezer: başlık değişse de çizim kalır. TalkBack: radyo grubu, çizimin adıyla.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CizimPaneli(h: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    val koyu = Sahne.renk.koyu
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        V3Notu()
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CizimKutusu("öneri", h.oneri, "Öneri: ${CIZIM_ADLARI[h.oneri] ?: h.oneri}", secili = h.v3.elleCizim == null, koyu = koyu, sira = 0) {
                degistir { it.cizimSec(null) }
            }
            CIZIM_ANAHTARLARI.forEachIndexed { i, a ->
                CizimKutusu(a, a, CIZIM_ADLARI[a] ?: a, secili = h.v3.elleCizim == a, koyu = koyu, sira = i + 1) {
                    degistir { it.cizimSec(a) }
                }
            }
        }
    }
}

@Composable
private fun CizimKutusu(anahtar: String, cizim: String, ad: String, secili: Boolean, koyu: Boolean, sira: Int, onSec: () -> Unit) {
    val r = LocalFormRenkleri.current
    val takim = varsayilanLevhaRengi(cizim).takim(koyu)
    Box(
        Modifier
            .size(64.dp)
            .belirme(sira.coerceAtMost(12))
            .clip(KagitKose)
            .selectable(selected = secili, role = Role.RadioButton, onClick = onSec)
            .semantics { contentDescription = ad }
            .background(takim.zemin)
            .border(if (secili) 2.dp else 1.dp, if (secili) r.yazi else Sahne.defter.cizgi, KagitKose)
            .padding(8.dp),
    ) {
        GravurPlakasi(cizim, PlakaDurumu(takim, 1f, canli = false, pul = true))
        if (anahtar == "öneri") {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(takim.yazi),
            )
        }
    }
}

/**
 * Fotoğraflar (SAHNE.md §3.7, §5.9): yatay şerit, her biri sırayla −1.2° ve +1.4° eğik; yeni kare 0.6 ölçek ve +8°'den
 * yerine yaylanır. Kareye dokunmak onu kapak yapar (yeniden dokunmak çizime döndürür); köşedeki daire çıkarır. Sonda
 * kesikli "Fotoğraf ekle" kutusu (en çok 8).
 */
@Composable
internal fun FotografPaneli(
    h: FormHali,
    ekGorseli: EkGorseliYuvasi,
    fotografEkle: (() -> Unit)?,
    yukleniyor: Boolean,
    degistir: ((FormHali) -> FormHali) -> Unit,
    cikar: (String) -> Unit,
) {
    val r = LocalFormRenkleri.current
    val ekler = h.v3.ekler
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        V3Notu()
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(ekler, key = { _, e -> e.ekId }) { i, e ->
                val kapak = h.v3.kapak == e.ekId
                val hareket = Sahne.hareket
                val p = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
                LaunchedEffect(Unit) { if (p.value < 1f) p.animateTo(1f, hareket.yay()) }
                val egim = if (i % 2 == 0) -1.2f else 1.4f
                Box(
                    Modifier
                        .padding(vertical = 6.dp)
                        .graphicsLayer {
                            val s = 0.6f + 0.4f * p.value
                            scaleX = s
                            scaleY = s
                            alpha = p.value.coerceIn(0f, 1f)
                            rotationZ = 8f + (egim - 8f) * p.value
                        },
                ) {
                    Box(
                        Modifier
                            .size(width = 132.dp, height = 99.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .selectable(selected = kapak, role = Role.RadioButton) { degistir { it.v3Eylem(it.v3.kapakEylemi(e.ekId)) } }
                            .semantics {
                                contentDescription = "Fotoğraf ${i + 1} / ${ekler.size}"
                                stateDescription = if (kapak) "kapak" else "kapak yapmak için dokun"
                            }
                            .then(if (kapak) Modifier.border(3.dp, r.yazi, RoundedCornerShape(2.dp)) else Modifier),
                    ) {
                        ekGorseli(e.ekId, null, Modifier.fillMaxSize())
                        if (kapak) {
                            Metin(
                                "Kapak",
                                stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.Bold),
                                renk = r.zemin,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                                    .clip(Sahne.olcu.hap)
                                    .background(r.yazi)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(Sahne.olcu.dokunma)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { cikar(e.ekId) }
                            .semantics { contentDescription = "Fotoğraf ${i + 1}'i çıkar" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(r.yazi), contentAlignment = Alignment.Center) {
                            Simge(Simgeler.Kapat, aciklama = null, modifier = Modifier.size(14.dp), renk = r.zemin)
                        }
                    }
                }
            }
            if (ekler.size < FormV3.EK_ADET && fotografEkle != null) {
                item(key = "ekle") {
                    Box(
                        Modifier
                            .padding(vertical = 6.dp)
                            .size(width = 99.dp, height = 99.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .clickable(enabled = !yukleniyor, role = Role.Button, onClick = fotografEkle)
                            .drawBehind {
                                drawRoundRect(
                                    r.yazi,
                                    cornerRadius = CornerRadius(20.dp.toPx()),
                                    style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
                                )
                            }
                            .semantics { contentDescription = "Fotoğraf ekle, ${FormV3.EK_ADET - ekler.size} yer kaldı" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
                            Simge(Simgeler.Arti, aciklama = null, modifier = Modifier.size(24.dp), renk = r.yazi)
                            Metin(if (yukleniyor) "Hazırlanıyor…" else "Fotoğraf ekle", stil = Sahne.yazi.kucuk, renk = r.yazi)
                        }
                    }
                }
            }
        }
        if (ekler.isNotEmpty()) FormSorunMetni("${ekler.size} / ${FormV3.EK_ADET} · kapak için fotoğrafa dokun", soluk = true)
    }
}

/**
 * Bağlantılar: adres ve isteğe bağlı başlık. Adres girişte denetlenir ([BaglantiDenetimi]); "ornek.com" `https://`
 * alır. Listede başlık (yoksa alan adı) ve alan adı görünür; önizleme çekilmez (sözleşme v3: eylemsiz veri). Bir
 * bağlantıya dokunmak onu düzenlemeye açar. Her değişiklik ayrı bir öğe eylemidir (ekle, düzenle, çıkar; [V3Eylemi]).
 */
@Composable
internal fun BaglantiPaneli(h: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    val r = LocalFormRenkleri.current
    var adres by rememberSaveable { mutableStateOf("") }
    var baslik by rememberSaveable { mutableStateOf("") }
    var sorun by rememberSaveable { mutableStateOf<String?>(null) }
    /** Düzenlenen bağlantının adresi; `null`: yeni bağlantı. */
    var duzenlenen by rememberSaveable { mutableStateOf<String?>(null) }
    fun temizle() {
        adres = ""
        baslik = ""
        sorun = null
        duzenlenen = null
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        V3Notu()
        h.v3.baglantilar.forEach { b ->
            val alan = BaglantiDenetimi.alanAdi(b.url) ?: b.url
            val secili = duzenlenen == b.url
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(2.dp))
                    .border(if (secili) 3.dp else 2.dp, r.yazi, RoundedCornerShape(2.dp))
                    .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .clickable(role = Role.Button, onClickLabel = "Düzenle") {
                            duzenlenen = b.url
                            adres = b.url
                            baslik = b.baslik.orEmpty()
                            sorun = null
                        }
                        .semantics(mergeDescendants = true) { },
                ) {
                    Metin(b.baslik ?: alan, stil = Sahne.yazi.satirAd, renk = r.yazi, satirSiniri = 1)
                    Metin(alan, stil = Sahne.yazi.kucuk, renk = r.yazi.copy(alpha = 0.7f), satirSiniri = 1)
                }
                Box(
                    Modifier
                        .size(Sahne.olcu.dokunma)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            degistir { it.v3Eylem(V3Eylemi.BaglantiCikar(b.url)) }
                            if (secili) temizle()
                        }
                        .semantics { contentDescription = "Bağlantıyı çıkar: ${b.baslik ?: alan}" },
                    contentAlignment = Alignment.Center,
                ) { Simge(Simgeler.Kapat, aciklama = null, modifier = Modifier.size(18.dp), renk = r.yazi) }
            }
        }
        if (duzenlenen != null || h.v3.baglantilar.size < FormV3.BAGLANTI_ADET) {
            CizgiliAlan(adres, { adres = it; sorun = null }, "Adres (ornek.com/…)", "Bağlantı adresi", sorun, KeyboardType.Uri)
            CizgiliAlan(baslik, { baslik = it.take(FormV3.BAGLANTI_BASLIK_SINIRI) }, "Başlık (isteğe bağlı)", "Bağlantı başlığı", null, KeyboardType.Text)
            FormSorunMetni(sorun)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FormHapi(if (duzenlenen == null) "Bağlantıyı ekle" else "Değişikliği kaydet", secili = false, secimli = false, etkin = adres.isNotBlank(), onClick = {
                    val url = BaglantiDenetimi.duzelt(adres)
                    val yeni = FormBaglantisi(url, baslik.trim().ifEmpty { null })
                    val eski = duzenlenen
                    when {
                        !BaglantiDenetimi.gecerliMi(url) -> sorun = "Adres geçerli değil: http ya da https ile başlayan tam bir adres yaz."
                        h.v3.baglantilar.any { it.url == url && it.url != eski } -> sorun = "Bu bağlantı zaten ekli."
                        else -> {
                            degistir { it.v3Eylem(if (eski == null) V3Eylemi.BaglantiEkle(yeni) else V3Eylemi.BaglantiDuzenle(eski, yeni)) }
                            temizle()
                        }
                    }
                })
                if (duzenlenen != null) FormHapi("Vazgeç", secili = false, secimli = false, onClick = { temizle() })
            }
        }
    }
}

/** Yer (bölge): kaydın yapılacağı yerin adı, en çok 60 karakter. Konum ve "varınca hatırlat" ayrı bir adımın işi. */
@Composable
internal fun YerPaneli(h: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        V3Notu()
        CizgiliAlan(
            h.v3.bolge,
            { s -> degistir { it.v3Degistir { v -> v.copy(bolge = s.replace('\n', ' ').take(FormV3.BOLGE_SINIRI)) } } },
            "Nerede? (iş yeri, market…)",
            "Yer",
            null,
            KeyboardType.Text,
        )
    }
}

/** Zeminsiz, alt çizgili tek satır alan (başlık alanının küçük kardeşi). */
@Composable
private fun CizgiliAlan(deger: String, degisti: (String) -> Unit, ipucu: String, ad: String, sorun: String?, klavye: KeyboardType) {
    val r = LocalFormRenkleri.current
    Column {
        Box(Modifier.fillMaxWidth().heightIn(min = Sahne.olcu.dokunma), contentAlignment = Alignment.CenterStart) {
            if (deger.isEmpty()) Metin(ipucu, stil = Sahne.yazi.zaman, renk = r.yazi.copy(alpha = 0.45f), modifier = Modifier.clearAndSetSemantics { })
            BasicTextField(
                value = deger,
                onValueChange = degisti,
                singleLine = true,
                textStyle = Sahne.yazi.zaman.copy(color = r.yazi),
                cursorBrush = SolidColor(r.yazi),
                keyboardOptions = KeyboardOptions(keyboardType = klavye, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().semantics {
                    contentDescription = ad
                    if (sorun != null) error(sorun)
                },
            )
        }
        FormCizgi(2.dp)
    }
}
