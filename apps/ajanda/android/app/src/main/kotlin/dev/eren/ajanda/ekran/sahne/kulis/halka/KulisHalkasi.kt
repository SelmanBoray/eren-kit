package dev.eren.ajanda.ekran.sahne.kulis.halka

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.eren.ajanda.R
import dev.eren.ajanda.ekran.sahne.tema.DefterRenkleri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

/**
 * Kulis'in gün halkası (KULIS.md §5.4): üstte okuma, ortada 24 saatlik halka, altında lejant ve "Gün dökümünü oku".
 * Bantta başlayan dokunuşun halkaya mı sayfaya mı ait olduğu ilk hareketle belli olur (`halkaDokunmasi`).
 * Yuvaya tek çağrıyla bağlanır:
 *
 * ```
 * val halka = rememberKulisHalkaDurumu()
 * KulisHalkasi(gun = remember(gorunum) { HalkaEsleyici.esle(gorunum) }, durum = halka, anDegisti = { ... })
 * // hikâyedeki "09:12"ye dokununca: halka.atla(LocalTime.of(9, 12))
 * ```
 *
 * @param gun halkanın girdisi ([HalkaEsleyici.esle]); bugünse her dakika yeni `simdiDk` ile verilir.
 * @param durum tutamak ve dışarıdan atlama ([KulisHalkaDurumu.atla], [KulisHalkaDurumu.simdiyeDon]).
 * @param anDegisti gösterilen dakika ya da boşta oluşu değişince.
 * @param hareket "hareketi azalt" ([SahneHareket.azalt]); varsayılan temanınki.
 * @param renk Kulis belirteçleri buradan beslenir ([HalkaRenkleri]).
 * @param ipucu boştayken okuma yerine "Halkada parmağını gezdir…" (ilk üç açılışta; sayımı çağıranın işi).
 * @param supur ilk girişte izler 00:00'dan şimdiye süpürülsün (§8.2); gün değiştirmede ve ikinci açılışta yanlış.
 * @param vurguluPaket kadrodan seçilen uygulama: yalnız onun dilimleri tam renkte kalır.
 * @param izinVer izin notundaki "İzin ver" (kaynaklara götürür); `null`sa düğme yok.
 * @param vurguOkumasi kadro vurgusu açıkken boştaki okuma satırı (§5.7: "Akış: bugün 1 sa 05 dk, 9 oturum");
 *   sürüklerken o dakikanın okuması geçer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KulisHalkasi(
    gun: HalkaGunu,
    modifier: Modifier = Modifier,
    durum: KulisHalkaDurumu = rememberKulisHalkaDurumu(),
    anDegisti: (HalkaAni) -> Unit = {},
    hareket: SahneHareket = Sahne.hareket,
    renk: HalkaRenkleri = halkaRenkleri(),
    ipucu: Boolean = false,
    supur: Boolean = false,
    vurguluPaket: String? = null,
    izinVer: (() -> Unit)? = null,
    vurguOkumasi: String? = null,
) {
    val kapsam = rememberCoroutineScope()
    val titresim = rememberHalkaTitresimi()
    val getirici = remember { BringIntoViewRequester() }
    durum.baglan(gun, hareket, titresim, kapsam) { getirici.bringIntoView() }
    LaunchedEffect(durum) { durum.kur(supur) }
    LaunchedEffect(gun.dinlenmeDk) { durum.dinlenmeDegisti() }

    // İzin sonradan verildi: ekran izi süpürülerek dolar, not düşer (§8.3).
    var oncekiIzin by remember { mutableStateOf(gun.ekranIzni) }
    LaunchedEffect(gun.ekranIzni) {
        if (gun.ekranIzni && !oncekiIzin) durum.doldur()
        oncekiIzin = gun.ekranIzni
    }

    val guncelGun by rememberUpdatedState(gun)
    val guncelBildirim by rememberUpdatedState(anDegisti)
    LaunchedEffect(durum) {
        snapshotFlow { durum.gosterilenDk to durum.bosta }.distinctUntilChanged().collect { (dk, bosta) ->
            val g = guncelGun
            val a = HalkaAni(dk, g.saat(dk), HalkaMetni.okuma(g, dk), bosta)
            durum.an = a
            guncelBildirim(a)
        }
    }

    // Açık gün dökümü etkinlik yeniden kurulunca da (döndürme, tema) açık kalır.
    var dokumAcik by rememberSaveable { mutableStateOf(false) }
    val buyukYazi = LocalDensity.current.fontScale >= HalkaOlcu.BUYUK_YAZI_ESIGI

    Column(
        modifier
            .fillMaxWidth()
            .bringIntoViewRequester(getirici),
    ) {
        HalkaOkumaAlani(gun, durum, renk, ipucu, Modifier.align(Alignment.CenterHorizontally), vurguOkumasi)
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val enCok = if (buyukYazi) HalkaOlcu.BUYUK_YAZI_TUVAL.dp else HalkaOlcu.TUVAL.dp
            val boyut = minOf(enCok, maxWidth)
            HalkaTuvali(
                gun = gun,
                durum = durum,
                renk = renk,
                boyut = boyut,
                etiketler = !buyukYazi,
                vurguluPaket = vurguluPaket,
                dokumuAc = { dokumAcik = true },
                izinVer = izinVer,
            )
        }
        HalkaLejanti(Modifier.padding(top = 12.dp), renk, medya = gun.medya.isNotEmpty(), medyaBoslugu = gun.medyaBosluklari.isNotEmpty(), pc = gun.pc != null)
        Box(
            Modifier
                .padding(top = 4.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(4.dp))
                .clickable(role = Role.Button) { dokumAcik = true }
                .testTag(HALKA_DOKUM_DUGMESI),
            contentAlignment = Alignment.CenterStart,
        ) {
            Metin(
                HalkaMetni.DOKUM_DUGMESI,
                stil = Sahne.kulisYazi.dugme.copy(textDecoration = TextDecoration.Underline),
                renk = renk.murekkep,
            )
        }
    }

    if (dokumAcik) {
        GunDokumuPenceresi(
            gun = gun,
            kapat = { dokumAcik = false },
            renk = renk,
            satirSecildi = { s ->
                dokumAcik = false
                s.dk?.let { durum.atlaDk(it) }
            },
        )
    }
}

/**
 * Okuma alanı (§5.4): boştayken ipucu ya da "şimdi"nin okuması; sürüklerken o dakikanın saati ve özeti. Yüksekliği
 * sabittir (saat + iki satır; yazı büyüse de sürüklerken halka zıplamasın). TalkBack'e kapalı: aynı bilgi halkanın
 * durum metnindedir.
 */
@Composable
internal fun HalkaOkumaAlani(
    gun: HalkaGunu,
    durum: KulisHalkaDurumu,
    renk: HalkaRenkleri,
    ipucu: Boolean,
    modifier: Modifier = Modifier,
    vurguOkumasi: String? = null,
) {
    val y = Sahne.kulisYazi
    val olcer = rememberTextMeasurer()
    val yogunluk = LocalDensity.current
    val yukseklik: Dp = remember(olcer, yogunluk, y) {
        with(yogunluk) {
            val saat = olcer.measure("00:00", y.okumaSaat, density = yogunluk).size.height
            val satir = olcer.measure("Ay", y.okumaSatiri, density = yogunluk).size.height
            maxOf(64.dp, (saat + 2 * satir).toDp() + 4.dp)
        }
    }
    val dk = durum.gosterilenDk
    val okuma = remember(gun, dk) { HalkaMetni.okuma(gun, dk) }
    val bosta = durum.bosta && !durum.surukleniyor && durum.okumaHedefi == null
    val vurguSatiri = vurguOkumasi?.takeIf { bosta }
    val ipucuGoster = ipucu && bosta && vurguSatiri == null
    Box(
        modifier
            .height(yukseklik)
            .fillMaxWidth()
            .testTag(HALKA_OKUMA)
            .clearAndSetSemantics { }
            .graphicsLayer { alpha = durum.okumaSaydam.value },
        contentAlignment = Alignment.Center,
    ) {
        if (ipucuGoster) {
            Metin(HalkaMetni.IPUCU, stil = y.govde.copy(textAlign = TextAlign.Center), renk = renk.kursun, modifier = Modifier.padding(horizontal = 8.dp))
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Metin(okuma.saat, stil = y.okumaSaat, renk = renk.murekkep, satirSiniri = 1)
                if (vurguSatiri != null) {
                    Metin(vurguSatiri, stil = y.okumaSatiri.copy(textAlign = TextAlign.Center), renk = renk.murekkep, satirSiniri = 2, enKucukOran = 0.8f)
                } else {
                    Metin(okuma.satir, stil = y.okumaSatiri.copy(textAlign = TextAlign.Center), renk = renk.murekkep, satirSiniri = 1, enKucukOran = 0.8f)
                    okuma.ek?.let { Metin(it, stil = y.okumaSatiri.copy(textAlign = TextAlign.Center), renk = renk.kursun, satirSiniri = 1) }
                }
            }
        }
    }
}

@Composable
private fun HalkaTuvali(
    gun: HalkaGunu,
    durum: KulisHalkaDurumu,
    renk: HalkaRenkleri,
    boyut: Dp,
    etiketler: Boolean,
    vurguluPaket: String?,
    dokumuAc: () -> Unit,
    izinVer: (() -> Unit)?,
) {
    val sahne = remember(gun) { HalkaSahnesi(gun) }
    val olcer = rememberTextMeasurer()
    val yogunluk = LocalDensity.current
    val etiketStili = Sahne.kulisYazi.kucuk.copy(fontSize = 12.sp)
    val etiketOlculeri = remember(olcer, yogunluk, etiketler, sahne) {
        if (!etiketler) null else sahne.etiketler.map { (ad, _) -> olcer.measure(ad, etiketStili, density = yogunluk) }
    }
    val olcek = boyut / HalkaOlcu.TUVAL.dp
    val dk = durum.gosterilenDk
    val okuma = remember(gun, dk) { HalkaMetni.okuma(gun, dk) }
    val ozet = remember(gun) { HalkaMetni.ozet(gun) }
    val L = gun.uzunlukDk
    // TalkBack ses tuşu adımı 15 dk: aralık 0..L, adım sayısı L/15 − 1 (artış L / (adım + 1) = 15).
    val adimSayisi = L / 15 - 1

    Box(Modifier.size(boyut), contentAlignment = Alignment.Center) {
        // Ortadaki gök gravürü: tutamağın dakikasının saatine göre (§11 K3–K6), ikili ton, daire kırpılmış.
        val ani = HalkaHesap.gokAni(gun.saat(dk).hour)
        Crossfade(targetState = ani, animationSpec = durum.hareket.solma(), label = "gok") { a ->
            Image(
                painter = painterResource(gokResmi(a)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = renk.gravurSuzgeci,
                modifier = Modifier.size(boyut * (2 * HalkaOlcu.gravur(gun.pc != null) / HalkaOlcu.TUVAL)).clip(CircleShape),
            )
        }
        Box(
            Modifier
                .size(boyut)
                .testTag(HALKA)
                .semantics {
                    contentDescription = "${HalkaMetni.HALKA_ADI}. $ozet"
                    stateDescription = okuma.erisim
                    progressBarRangeInfo = ProgressBarRangeInfo(dk.toFloat(), 0f..L.toFloat(), steps = adimSayisi)
                    setProgress { v -> durum.erisimleGit(v.roundToInt()); true }
                    customActions = listOf(
                        CustomAccessibilityAction(HalkaMetni.EYLEM_SAAT_GERI) { durum.erisimleGit(durum.gosterilenDk - 60); true },
                        CustomAccessibilityAction(HalkaMetni.EYLEM_SAAT_ILERI) { durum.erisimleGit(durum.gosterilenDk + 60); true },
                        CustomAccessibilityAction(HalkaMetni.EYLEM_SIMDI) { durum.simdiyeDon(); true },
                        CustomAccessibilityAction(HalkaMetni.DOKUM_DUGMESI) { dokumuAc(); true },
                    )
                }
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val su = durum.gosterilenDk
                    when (e.key) {
                        Key.DirectionRight, Key.DirectionUp -> durum.erisimleGit(su + 15)
                        Key.DirectionLeft, Key.DirectionDown -> durum.erisimleGit(su - 15)
                        Key.PageUp -> durum.erisimleGit(su + 60)
                        Key.PageDown -> durum.erisimleGit(su - 60)
                        Key.MoveHome -> durum.erisimleGit(0)
                        Key.MoveEnd -> durum.simdiyeDon()
                        else -> return@onKeyEvent false
                    }
                    true
                }
                .focusable()
                .pointerInput(durum) { halkaDokunmasi(durum) }
                .drawBehind {
                    val aci = sahne.aci(durum.cizimDk)
                    halkaCiz(
                        sahne,
                        HalkaCizimHali(
                            tutamakAci = aci,
                            tutamakGorunur = durum.tutamakGorunur.value,
                            supurme = durum.supurme.value,
                            ekranSupurme = durum.ekranSupurme.value,
                            vurguPaket = vurguluPaket,
                            aktifYay = if (durum.bosta) -1 else sahne.yayIndeksi(aci),
                            etiketler = etiketOlculeri,
                        ),
                        renk,
                        size.width / HalkaOlcu.TUVAL,
                    )
                },
        )
        if (!gun.ekranIzni) IzinNotu(renk, olcek, izinVer, Modifier.align(Alignment.Center).offset(y = boyut * 0.2f))
        IzinNotuCikisi(gun, durum, renk, olcek, Modifier.align(Alignment.Center).offset(y = boyut * 0.2f))
        SevincNotu(durum, renk, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
    }
}

/**
 * Halkadaki dokunma (§7.2). Merkez gravüre dokunmak tutamağı şimdiye döndürür. 88–170 dp bandında:
 *
 * - Dokunuş tutamağın üstündeyse hemen halkanındır (her yöne sürüklenir; sayfa ve sayfalayıcı kaymaz).
 * - Bandın başka yerinde karar ilk harekete kalır ([bantKarari]): belirgin dikey hareket sayfanındır (hiçbir olay
 *   tüketilmez, sayfa kayar; tutamak oynamaz, titreşim yok), yatay hareket halkanındır (sayfalayıcı kaymaz), parmak
 *   [HalkaOlcu.TUTMA_MS] yerinde durursa da halkanındır (sonra her yöne sürüklenir). Kısa dokunuş tutamağı o ana götürür.
 *
 * Belgeden sapma: §7.2 bantta başlayan her sürüklemeyi halkaya verir; 360–390 dp ekranda bant neredeyse kenardan
 * kenara olduğundan sayfayı kaydıran parmak takılıyordu (§15'in kendi saydığı risk).
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.halkaDokunmasi(durum: KulisHalkaDurumu) {
    awaitEachGesture {
        val ilk = awaitFirstDown(requireUnconsumed = false)
        val merkez = Offset(size.width / 2f, size.height / 2f)
        val pxDp = size.width / HalkaOlcu.TUVAL
        fun aci(p: Offset) = HalkaHesap.noktaAcisi(p.x - merkez.x, p.y - merkez.y)
        val uzaklik = HalkaHesap.uzaklik(ilk.position.x - merkez.x, ilk.position.y - merkez.y) / pxDp
        when (HalkaHesap.bolge(uzaklik)) {
            HalkaHesap.Bolge.MERKEZ -> {
                val kalkis = waitForUpOrCancellation()
                if (kalkis != null) {
                    kalkis.consume()
                    durum.merkezeDokunuldu()
                }
            }
            HalkaHesap.Bolge.HALKA -> {
                val tutamakta = HalkaHesap.tutamakta(aci(ilk.position), durum.tutamakAcisi, uzaklik)
                var son: PointerInputChange = ilk
                val karar = if (tutamakta) BantKarari.HALKA else bantKarari(ilk) { son = it }
                when (karar) {
                    BantKarari.SAYFA -> Unit
                    BantKarari.DOKUNUS -> {
                        son.consume()
                        durum.dokunmaBasladi(aci(son.position), son.uptimeMillis)
                        durum.birakildi()
                    }
                    BantKarari.HALKA -> {
                        son.consume()
                        durum.dokunmaBasladi(aci(son.position), son.uptimeMillis)
                        try {
                            while (true) {
                                val olay = awaitPointerEvent()
                                val c = olay.changes.firstOrNull { it.id == ilk.id } ?: break
                                if (c.pressed && c.positionChange() != Offset.Zero) durum.suruklendi(aci(c.position), c.uptimeMillis)
                                olay.changes.forEach { it.consume() }
                                if (!c.pressed) break
                            }
                        } finally {
                            durum.birakildi()
                        }
                    }
                }
            }
            HalkaHesap.Bolge.DIS -> Unit
        }
    }
}

/** Bantta (tutamağın dışında) başlayan dokunuşun sahibi. */
private enum class BantKarari { HALKA, SAYFA, DOKUNUS }

/**
 * Karar verilene dek hiçbir olay tüketilmez (sayfa ve sayfalayıcı kendi eşiklerini sayar). Parmak dokunma eşiğini
 * aşınca yönüne bakılır ([HalkaHesap.ilkHareket]); aşmadan kalkarsa dokunuştur; [HalkaOlcu.TUTMA_MS] yerinde durursa
 * tutuştur (halkanın). Başkası olayı tükettiyse (sayfa kaymaya başladı) sayfanındır. [sonDegisim] görülen son olay.
 */
private suspend fun AwaitPointerEventScope.bantKarari(ilk: PointerInputChange, sonDegisim: (PointerInputChange) -> Unit): BantKarari {
    val esik = viewConfiguration.touchSlop
    val karar = withTimeoutOrNull(HalkaOlcu.TUTMA_MS) {
        var sonuc: BantKarari? = null
        while (sonuc == null) {
            val olay = awaitPointerEvent()
            val c = olay.changes.firstOrNull { it.id == ilk.id }
            if (c == null || c.isConsumed) {
                sonuc = BantKarari.SAYFA
            } else {
                sonDegisim(c)
                val d = c.position - ilk.position
                sonuc = when {
                    !c.pressed -> BantKarari.DOKUNUS
                    d.getDistance() <= esik -> null
                    HalkaHesap.ilkHareket(d.x, d.y) == HalkaHesap.IlkHareket.SAYFA -> BantKarari.SAYFA
                    else -> BantKarari.HALKA
                }
            }
        }
        sonuc
    }
    return karar ?: BantKarari.HALKA
}

private fun gokResmi(a: GokAni): Int = when (a) {
    GokAni.SABAH -> R.drawable.kulis_gok_sabah
    GokAni.OGLE -> R.drawable.kulis_gok_ogle
    GokAni.AKSAM -> R.drawable.kulis_gok_aksam
    GokAni.GECE -> R.drawable.kulis_gok_gece
}

/**
 * İzin yokken halkanın alt yarısındaki kâğıt not (§6 "İzin yok"): Kalam "Telefon kullanımına izin verirsen bu halka
 * dolar." ve "İzin ver". Kâğıt kart koyu temada da açık kâğıttır (×0.82). Bant görseli (K9) depoda yok; bantsız.
 */
@Composable
private fun IzinNotu(renk: HalkaRenkleri, olcek: Float, izinVer: (() -> Unit)?, modifier: Modifier = Modifier) {
    val doku = ImageBitmap.imageResource(R.drawable.kulis_kagit)
    val firca = remember(doku) { ShaderBrush(ImageShader(doku, TileMode.Repeated, TileMode.Repeated)) }
    val y = Sahne.kulisYazi
    Column(
        modifier
            .graphicsLayer { rotationZ = -2f }
            .widthIn(max = (232 * olcek).coerceAtLeast(200f).dp)
            .shadow(2.dp, RoundedCornerShape(4.dp), ambientColor = GOLGE, spotColor = GOLGE)
            .clip(RoundedCornerShape(4.dp))
            .background(renk.kartZemini)
            .drawBehind { drawRect(firca, alpha = 0.5f * renk.kartParlakligi) }
            .testTag(HALKA_IZIN_NOTU)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Metin(HalkaMetni.IZIN_NOTU, stil = y.elNotu.copy(textAlign = TextAlign.Center), renk = renk.kartYazisi)
        if (izinVer != null) {
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(role = Role.Button, onClick = izinVer)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Metin(HalkaMetni.IZIN_DUGMESI, stil = y.dugme.copy(textDecoration = TextDecoration.Underline), renk = renk.kartYazisi)
            }
        }
    }
}

/** İzin verilince notun düşüşü: −12°, +40 dp, saydamlık → 0 (`yumusak` 360); hareket azaltılmışsa yok (not kalkar). */
@Composable
private fun IzinNotuCikisi(gun: HalkaGunu, durum: KulisHalkaDurumu, renk: HalkaRenkleri, olcek: Float, modifier: Modifier) {
    var dusen by remember { mutableStateOf(false) }
    var onceki by remember { mutableStateOf(gun.ekranIzni) }
    val ilerleme = remember { Animatable(0f) }
    LaunchedEffect(gun.ekranIzni) {
        if (gun.ekranIzni && !onceki && durum.hareket.uzamsal) {
            dusen = true
            ilerleme.snapTo(0f)
            ilerleme.animateTo(1f, durum.hareket.yumusak(360))
            dusen = false
        }
        onceki = gun.ekranIzni
    }
    if (!dusen) return
    val yogunluk = LocalDensity.current
    Box(
        modifier
            .clearAndSetSemantics { }
            .graphicsLayer {
                val p = ilerleme.value
                rotationZ = -2f - 10f * p
                translationY = with(yogunluk) { 40.dp.toPx() } * p
                alpha = 1f - p
            },
    ) { IzinNotu(renk, olcek, null) }
}

/** Gizli küçük sevinç (§7.1): Kalam "Bir günü iki saniyede yaşadın." kâğıt şeritte, 2.6 sn. */
@Composable
private fun SevincNotu(durum: KulisHalkaDurumu, renk: HalkaRenkleri, modifier: Modifier) {
    val saydam by animateFloatAsState(if (durum.sevincGosteriliyor) 1f else 0f, durum.hareket.solma(), label = "sevinc")
    if (saydam <= 0f && !durum.sevincGosteriliyor) return
    Box(
        modifier
            .graphicsLayer { alpha = saydam; rotationZ = 2f }
            .shadow(2.dp, RoundedCornerShape(4.dp), ambientColor = GOLGE, spotColor = GOLGE)
            .clip(RoundedCornerShape(4.dp))
            .background(renk.kartZemini)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(HALKA_SEVINC)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Metin(HalkaMetni.SEVINC, stil = Sahne.kulisYazi.elNotuKucuk, renk = renk.kartYazisi)
    }
}

/** Halkanın üstündeki açık kâğıt notların gölgesi: notlar iki temada da açık kâğıt olduğu için açık temanın gölgesi. */
private val GOLGE = DefterRenkleri.Acik.golge

const val HALKA = "kulis_halka"
const val HALKA_OKUMA = "kulis_halka_okuma"
const val HALKA_DOKUM_DUGMESI = "kulis_halka_dokum_dugmesi"
const val HALKA_IZIN_NOTU = "kulis_halka_izin_notu"
const val HALKA_SEVINC = "kulis_halka_sevinc"
