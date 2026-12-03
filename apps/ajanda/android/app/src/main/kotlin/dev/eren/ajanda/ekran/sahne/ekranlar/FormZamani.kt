package dev.eren.ajanda.ekran.sahne.ekranlar

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.cekirdek.GunBolumu
import dev.eren.ajanda.ekran.EkranMetinleri
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.FormHali
import dev.eren.ajanda.ekran.sahne.veri.FormMetinleri
import dev.eren.ajanda.ekran.sahne.veri.ZamanTuru
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime

/**
 * Zaman bölümü (SAHNE.md §3.8): parçalı tür seçici; türe göre gün şeridi + saat (mezura) + bitiş, gün şeridi + gün
 * bölümü ya da "Tarih vermeden listeye girer.". Tür değişince alttaki seçenekler sırayla 0.7 ölçekten belirir (§5.11).
 * Dokunulmamış özgün dönem ya da belirsiz zaman olduğu gibi yazılır ve kaydedilince korunur (eski formla aynı).
 *
 * Yeni kayıtta, kullanıcı zamana dokunana dek tür güne uyar ([FormHali.zamanOtomatik]): ileri bir gün seçilince mezura
 * önerilen saatle açılır, bugüne dönülünce kapanır. Önerilen saatin altında öneri olduğu yazar ([FormMetinleri.saatOnerisi]);
 * [saatVurgusu] (klavyenin "Bitti"si saati kaydetmeyip buraya getirdi) notu belirginleştirir. Mezuraya her dokunuş, saat
 * değişmese de, öneriyi kullanıcının yapar ([FormHali.saatiSahiplen]).
 *
 * Gün şeridi iki günlü türde ortaktır (tür değişirken yeniden kurulmaz): şeritten gün seçince tür değişse de şerit yerinde
 * durur, kaydırması ve açık "Başka gün…" penceresi bozulmaz.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FormZamani(
    hali: FormHali,
    bugun: LocalDate,
    simdi: () -> LocalTime,
    degistir: ((FormHali) -> FormHali) -> Unit,
    sorun: String?,
    modifier: Modifier = Modifier,
    saatVurgusu: Boolean = false,
) {
    val hareket = Sahne.hareket
    val tur = hali.zamanTuru
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ParcaliSecici(
            secenekler = listOf(ZamanTuru.SAATLI to "Saatli", ZamanTuru.GUN_ICINDE to "Gün içinde", ZamanTuru.TARIHSIZ to "Tarihsiz"),
            secili = tur,
            onSec = { t -> degistir { it.zamanTuruVer(t, bugun, FormHali.varsayilanSaat(simdi())) } },
        )
        FormMetinleri.ozgunZaman(hali, bugun)?.let { FormSorunMetni("$it (değiştirmek için yukarıdan seçin)", soluk = true) }
        FormMetinleri.soylenen(hali)?.let { FormSorunMetni(it, soluk = true) }
        AnimatedContent(
            targetState = ZamanGrubu.nedir(tur),
            transitionSpec = { (fadeIn(hareket.solma(200)) togetherWith fadeOut(hareket.solma(120))).using(SizeTransform(clip = false)) },
            label = "zamanGrubu",
        ) { grup ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (grup) {
                    ZamanGrubu.GUNLU -> {
                        GunSeridi(hali.form.tarih, bugun) { t -> degistir { it.tarihVer(t, bugun) } }
                        // Tarihsize geçerken solan içerik son günlü türünde kalsın (solarken biçim değiştirmesin).
                        val sonGunlu = remember { Ref<Boolean>() }
                        if (tur == ZamanTuru.SAATLI || tur == ZamanTuru.GUN_ICINDE) sonGunlu.value = tur == ZamanTuru.SAATLI
                        AnimatedContent(
                            targetState = sonGunlu.value == true,
                            transitionSpec = { (fadeIn(hareket.solma(200)) togetherWith fadeOut(hareket.solma(120))).using(SizeTransform(clip = false)) },
                            label = "zamanTuru",
                        ) { saatli ->
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (saatli) Saatli(hali, degistir, saatVurgusu) else GunBolumleri(hali, degistir)
                            }
                        }
                    }
                    ZamanGrubu.TARIHSIZ -> FormSorunMetni("Tarih vermeden listeye girer.", soluk = true, modifier = Modifier.belirme(0))
                    ZamanGrubu.YOK -> Unit
                }
            }
        }
        FormSorunMetni(sorun)
    }
}

/** Zaman bölümünün alt içeriği: günlü türler (saatli, gün içinde) gün şeridini paylaşır. */
private enum class ZamanGrubu {
    GUNLU, TARIHSIZ, YOK;

    companion object {
        fun nedir(t: ZamanTuru?) = when (t) {
            ZamanTuru.SAATLI, ZamanTuru.GUN_ICINDE -> GUNLU
            ZamanTuru.TARIHSIZ -> TARIHSIZ
            null -> YOK
        }
    }
}

/** Saatli: mezura, saat öneriyse notu, bitiş. Tür saatsize dönerken solan mezura son saatini gösterir ("––:––" yanıp sönmez). */
@Composable
private fun Saatli(hali: FormHali, degistir: ((FormHali) -> FormHali) -> Unit, saatVurgusu: Boolean) {
    val sonSaat = remember { Ref<LocalTime>() }
    hali.form.saat?.let { sonSaat.value = it }
    FormSaati(
        hali.form.saat ?: sonSaat.value,
        { s -> degistir { it.saatVer(s) } },
        Modifier.belirme(1),
        etiket = "Başlangıç saati",
        // Saat değişmeden de (ibrenin altındaki çentiğe dokunma, "09:00"ı yazarak onaylama) öneri kullanıcının olur.
        // Öneri yokken (düzenleme, sahiplenilmiş saat) dokunuş formu hiç değiştirmez; sorun metinleri de yerinde kalır.
        dokunuldu = { if (hali.saatOneri) degistir { it.saatiSahiplen() } },
        oneri = hali.saatOneri && hali.form.saat != null,
    )
    FormSorunMetni(FormMetinleri.saatOnerisi(hali, saatVurgusu), soluk = !saatVurgusu)
    Bitis(hali, degistir)
}

/** Gün içinde: isteğe bağlı gün bölümü. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GunBolumleri(hali: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    FormEtiketi("Günün bölümü (isteğe bağlı)")
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GunBolumu.entries.forEachIndexed { i, b ->
            FormHapi(
                EkranMetinleri.gunBolumuBuyuk(b),
                secili = hali.form.gunBolumu == b,
                onClick = { degistir { it.bolumVer(b) } },
                rol = Role.RadioButton,
                modifier = Modifier.belirme(i),
            )
        }
    }
}

/** Aralık: "Bitiş ekle" ya da bitiş saati + kaldır; ertesi güne düşerse söylenir. Bir günü aşan süre korunur. */
@Composable
private fun Bitis(hali: FormHali, degistir: ((FormHali) -> FormHali) -> Unit) {
    val s = hali.form.saat ?: return
    val b = hali.bitis
    when {
        b != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FormEtiketi("Bitiş" + if (hali.bitisErtesiGun) " (ertesi gün)" else "")
            FormSaati(b, { y -> degistir { it.bitisVer(y) } }, etiket = "Bitiş saati")
            FormHapi("Bitişi kaldır", secili = false, onClick = { degistir { it.bitisVer(null) } }, secimli = false, modifier = Modifier.belirme(2))
        }
        hali.sureDk != null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FormSorunMetni("Süre: ${EkranMetinleri.sure(hali.sureDk)}", soluk = true)
            FormHapi("Süreyi kaldır", secili = false, onClick = { degistir { it.bitisVer(null) } }, secimli = false)
        }
        else -> FormHapi(
            "Bitiş ekle",
            secili = false,
            onClick = { degistir { it.bitisVer(s.plusHours(1)) } },
            secimli = false,
            modifier = Modifier.belirme(2),
        )
    }
}

/**
 * Gün şeridi: bugünden 5 hafta, seçili gün bu aralığın dışındaysa o da; sonda "Başka gün…" sistem tarih seçicisini
 * açar ([BaskaGunPenceresi]). Seçili gün görünür yere kayar. TalkBack: radyo grubu, her gün uzun adıyla
 * ("Cumartesi, 30 Kasım").
 */
@Composable
private fun GunSeridi(secili: LocalDate?, bugun: LocalDate, onSec: (LocalDate) -> Unit) {
    // Pencerenin açıklığı durumdadır (döndürmede yeniden açılır); çift dokunuş ikinci pencere açmaz.
    var baskaGun by rememberSaveable { mutableStateOf(false) }
    if (baskaGun) BaskaGunPenceresi(secili ?: bugun, onSec = onSec, onKapandi = { baskaGun = false })
    val gunler = remember(bugun, secili) {
        val l = (0L until 35L).map { bugun.plusDays(it) }.toMutableList()
        if (secili != null && secili !in l) {
            if (secili < bugun) l.add(0, secili) else l.add(secili)
        }
        l
    }
    val durum = rememberLazyListState()
    LaunchedEffect(secili) {
        val i = gunler.indexOf(secili)
        if (i > 1) durum.animateScrollToItem(i - 1)
    }
    LazyRow(
        state = durum,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 8.dp),
    ) {
        itemsIndexed(gunler, key = { _, t -> t.toString() }) { i, t ->
            val ad = when (t) {
                bugun -> "Bugün"
                bugun.plusDays(1) -> "Yarın"
                else -> "${EkranMetinleri.kisaGunAdi(t.dayOfWeek)} ${t.dayOfMonth}"
            }
            FormHapi(
                ad,
                secili = t == secili,
                onClick = { onSec(t) },
                rol = Role.RadioButton,
                aciklama = goreliTarih(t, bugun),
                modifier = if (i < 7) Modifier.belirme(i) else Modifier,
            )
        }
        item(key = "baska") {
            FormHapi("Başka gün…", secili = false, secimli = false, onClick = { baskaGun = true })
        }
    }
}

/**
 * Sistemin tarih seçicisi ([DatePickerDialog]), kompozisyona bağlı: kompozisyondan çıkınca (döndürme, form kapandı,
 * tür değişti) pencere kapatılır, sızmaz. Seçilen gün [onSec]'e; pencere nasıl kapanırsa kapansın [onKapandi].
 */
@Composable
private fun BaskaGunPenceresi(ilk: LocalDate, onSec: (LocalDate) -> Unit, onKapandi: () -> Unit) {
    val baglam = LocalContext.current
    val secSon by rememberUpdatedState(onSec)
    val kapandiSon by rememberUpdatedState(onKapandi)
    DisposableEffect(baglam) {
        val p = DatePickerDialog(baglam, { _, y, a, g -> secSon(LocalDate.of(y, a + 1, g)) }, ilk.year, ilk.monthValue - 1, ilk.dayOfMonth)
        p.setOnDismissListener { kapandiSon() }
        p.show()
        onDispose {
            // Kompozisyon gidiyor: kapanış durumu değiştirmesin (döndürmede saklanan "açık" yeni pencereyi açar).
            p.setOnDismissListener(null)
            p.dismiss()
        }
    }
}

/** Seçenek belirişi: 0.7 ölçekten yayla, gecikme `i × 35` ms (SAHNE.md §5.11). */
internal fun Modifier.belirme(i: Int): Modifier = composed {
    val hareket = Sahne.hareket
    val p = remember { Animatable(if (hareket.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(hareket.kademe(i, adimMs = 35).toLong())
            p.animateTo(1f, hareket.yay())
        }
    }
    graphicsLayer {
        val s = 0.7f + 0.3f * p.value
        scaleX = s
        scaleY = s
        alpha = p.value.coerceIn(0f, 1f)
    }
}
