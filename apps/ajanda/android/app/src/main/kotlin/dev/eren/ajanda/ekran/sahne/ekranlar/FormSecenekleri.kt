package dev.eren.ajanda.ekran.sahne.ekranlar

import dev.eren.ajanda.ekran.sahne.bilesen.KagitKose
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.eren.ajanda.cekirdek.HatirlatmaOnizlemesi
import dev.eren.ajanda.cekirdek.KayitTuru
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.KayitFormu
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormMetinleri
import dev.eren.ajanda.ekran.sahne.veri.TekrarSecimi
import java.time.LocalDate
import java.time.ZoneId

/** Formun ikincil bölümleri: hızlı yol (başlık + zaman + Ekle) kısa kalsın diye özet hap'larının altında açılır. */
enum class FormPaneli(val ad: String, val v3: Boolean = false) {
    TUR("Tür"),
    HATIRLATMA("Hatırlatma"),
    TEKRAR("Tekrar"),
    NOT("Not"),
    CIZIM("Çizim", v3 = true),
    FOTOGRAF("Fotoğraflar", v3 = true),
    BAGLANTI("Bağlantılar", v3 = true),
    YER("Yer", v3 = true),
}

/** Panelin hap'taki özeti ("1 saat önce", "Her hafta", "Not ekle"). */
internal fun panelOzeti(p: FormPaneli, h: FormHali, bugun: LocalDate): String = when (p) {
    FormPaneli.TUR -> EkranMetinleri.tur(h.form.tur)
    FormPaneli.HATIRLATMA -> when (h.form.hatirlatmalar.size) {
        0 -> "Hatırlatma yok"
        1 -> KayitFormu.hatirlatmaAdi(h.form.hatirlatmalar.single(), h.form, bugun)
        else -> "${h.form.hatirlatmalar.size} hatırlatma"
    }
    FormPaneli.TEKRAR -> FormMetinleri.tekrar(h)
    FormPaneli.NOT -> if (h.form.aciklama.isBlank()) "Not ekle" else "Not"
    FormPaneli.CIZIM -> if (h.v3.elleCizim != null) "Çizim seçildi" else "Çizim"
    FormPaneli.FOTOGRAF -> if (h.v3.ekler.isEmpty()) "Fotoğraf" else "${h.v3.ekler.size} fotoğraf"
    FormPaneli.BAGLANTI -> if (h.v3.baglantilar.isEmpty()) "Bağlantı" else "${h.v3.baglantilar.size} bağlantı"
    FormPaneli.YER -> h.v3.bolge.ifBlank { "Yer" }
}

/**
 * Özet hap'ları: her biri panelin şimdiki değerini söyler; dokununca o panel açılır (biri açıkken öteki kapanır).
 * Panelde sorun varsa hap işaretlenir ("!") ve TalkBack sorunu da okur.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecenekHaplari(
    paneller: List<FormPaneli>,
    acik: FormPaneli?,
    ozet: (FormPaneli) -> String,
    sorunlu: (FormPaneli) -> Boolean,
    onSec: (FormPaneli) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        paneller.forEachIndexed { i, p ->
            val o = ozet(p)
            val s = sorunlu(p)
            // Tek hatırlatmanın adı ("O gün", "1 saat önce") hap'ta tek başına belirsiz: ne olduğu önüne yazılır.
            val gorunen = if (p == FormPaneli.HATIRLATMA && !o.contains("atırlatma")) "Hatırlat: $o" else o
            FormHapi(
                (if (s) "! " else "") + gorunen,
                secili = acik == p,
                onClick = { onSec(p) },
                secimli = false,
                aciklama = "${p.ad}: $o" + (if (s) ", düzeltilmesi gerekiyor" else "") + if (acik == p) ", açık" else "",
                modifier = Modifier.belirme(i),
            )
        }
    }
}

/** Açık panelin içeriği; paneller arası geçiş ve açılıp kapanma yaylı yükseklik ve solmayla. */
@Composable
internal fun PanelAlani(acik: FormPaneli?, modifier: Modifier = Modifier, icerik: @Composable (FormPaneli) -> Unit) {
    val hareket = Sahne.hareket
    AnimatedContent(
        targetState = acik,
        transitionSpec = {
            val boy = if (hareket.uzamsal) {
                (fadeIn(hareket.solma(220)) + expandVertically(hareket.oturma())) togetherWith
                    (fadeOut(hareket.solma(140)) + shrinkVertically(hareket.oturma()))
            } else {
                fadeIn(hareket.solma()) togetherWith fadeOut(hareket.solma())
            }
            boy.using(SizeTransform(clip = true))
        },
        label = "panel",
        modifier = modifier.fillMaxWidth(),
    ) { p ->
        if (p != null) Box(Modifier.fillMaxWidth().padding(top = 4.dp)) { icerik(p) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TurPaneli(h: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KayitTuru.entries.forEachIndexed { i, t ->
            FormHapi(
                EkranMetinleri.tur(t),
                secili = h.form.tur == t,
                onClick = { degistir { it.turVer(t) } },
                rol = Role.RadioButton,
                aciklama = "Tür: ${EkranMetinleri.tur(t)}",
                modifier = Modifier.belirme(i),
            )
        }
    }
}

/**
 * Hatırlatmalar (eski formun seçenekleri ve kuralı): hazır seçenekler + kayıttan gelenler, çoklu seçim. Altında
 * hatırlatmanın gerçekte ne zaman çalacağı ([KayitFormu.hatirlatmaNotu], çekirdeğin önizlemesiyle).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HatirlatmaPaneli(
    h: FormHali,
    bugun: LocalDate,
    onizleme: HatirlatmaOnizlemesi?,
    sorun: String?,
    degistir: ((FormHali) -> FormHali) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KayitFormu.hatirlatmaSecenekleri(h.form).forEachIndexed { i, s ->
                val ad = KayitFormu.hatirlatmaAdi(s, h.form, bugun)
                FormHapi(
                    ad,
                    secili = s in h.form.hatirlatmalar,
                    onClick = { degistir { it.hatirlatmaDegistir(s) } },
                    rol = Role.Checkbox,
                    aciklama = "Hatırlatma: $ad",
                    modifier = Modifier.belirme(i),
                )
            }
        }
        KayitFormu.hatirlatmaNotu(h.form, onizleme, bugun, h.meta.etkinlik)?.let { FormSorunMetni(it, soluk = true) }
        FormSorunMetni(sorun)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TekrarPaneli(h: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    val secili = h.tekrarSecimi
    val secenekler = TekrarSecimi.HAZIR + if (secili == TekrarSecimi.OZEL) listOf(TekrarSecimi.OZEL) else emptyList()
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        secenekler.forEachIndexed { i, t ->
            FormHapi(
                if (t == TekrarSecimi.OZEL) FormMetinleri.tekrar(h) else t.ad,
                secili = t == secili,
                onClick = { degistir { it.tekrarVer(t) } },
                rol = Role.RadioButton,
                aciklama = "Tekrar: " + if (t == TekrarSecimi.OZEL) FormMetinleri.tekrar(h) else t.ad,
                modifier = Modifier.belirme(i),
            )
        }
    }
}

/** Not (ayrıntı metni; sözleşme v3'te de `aciklama`): çok satırlı, en çok 4.000 karakter. */
@Composable
internal fun NotPaneli(h: FormHali, sorun: String?, degistir: ((FormHali) -> FormHali) -> Unit) {
    val r = LocalFormRenkleri.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .clip(KagitKose)
                .kagitDokusu(Sahne.defter.kagitKart, doku = 0.5f)
                .border(1.dp, Sahne.defter.cizgi, KagitKose)
                .padding(14.dp),
        ) {
            if (h.form.aciklama.isEmpty()) {
                Metin("Ayrıntı, adres, ne getireceğin…", stil = Sahne.yazi.govdeBuyuk, renk = Sahne.defter.kursun.copy(alpha = 0.6f))
            }
            BasicTextField(
                value = h.form.aciklama,
                onValueChange = { s -> degistir { it.aciklamaVer(s) } },
                textStyle = Sahne.yazi.govdeBuyuk.copy(color = r.yazi),
                cursorBrush = SolidColor(r.yazi),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Not"
                        if (sorun != null) error(sorun)
                    },
            )
        }
        FormSorunMetni(sorun)
    }
}

/**
 * Saat dilimi: yalnız telefonun dilimi çekirdekçe tanınmadıysa ya da kaydın dilimi telefonunkinden farklıysa görünür
 * (eski formla aynı). "Dilim seç" bilinen dilimleri uzaklığa göre sıralı listeler.
 */
@Composable
internal fun DilimSatiri(h: FormHali, cihazDilimi: String, sorun: String?, onSec: (String) -> Unit) {
    val taninmadi = !h.dilimTanindi && h.form.dilim == cihazDilimi
    val goster = !h.dilimTanindi || (h.form.tarih != null && h.form.dilim != cihazDilimi)
    if (!goster && sorun == null) return
    val pencere = remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FormSorunMetni(
            if (taninmadi) "Telefonun saat dilimi (${h.form.dilim}) tanınmadı; tarihli kayıt için bir dilim seç." else "Saat dilimi: ${h.form.dilim}",
            soluk = !taninmadi,
        )
        FormHapi("Dilim seç", secili = false, secimli = false, onClick = { pencere.value = true })
    }
    if (pencere.value) {
        DilimPenceresi(onKapat = { pencere.value = false }) { d ->
            pencere.value = false
            onSec(d)
        }
    }
}

@Composable
private fun DilimPenceresi(onKapat: () -> Unit, onSec: (String) -> Unit) {
    val dilimler = remember {
        val simdi = java.time.Instant.now()
        ZoneId.getAvailableZoneIds()
            .filter { '/' in it && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map { ZoneId.of(it) to it }
            .sortedWith(compareBy({ it.first.rules.getOffset(simdi).totalSeconds }, { it.second }))
            .map { (z, ad) -> ad to "${z.rules.getOffset(simdi).id.replace("Z", "+00:00")}  $ad" }
    }
    Dialog(onDismissRequest = onKapat) {
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .clip(Sahne.olcu.levha)
                .background(Sahne.renk.zemin)
                .padding(vertical = 12.dp),
        ) {
            items(dilimler, key = { it.first }) { (ad, gorunen) ->
                Metin(
                    gorunen,
                    stil = Sahne.yazi.govde,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sahne.olcu.dokunma)
                        .clickable(role = Role.Button) { onSec(ad) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }
}
