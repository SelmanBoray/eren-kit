package dev.eren.ajanda.ekran.sahne.bilesen

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.Layout
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Mezura saat seçici (SAHNE.md §8.4, Cetvel'den alınır). Kenardan kenara bir şerit metre: ortada sabit ibre,
 * şerit parmakla sürülür ve fırlatılır, bırakınca en yakın 5 dakikaya yaylı oturur. Saat başı çentikleri
 * uzun ve kalın, altında saat numarası; yarım saat çentikleri orta boy; 5 dakikalar kısa. Her adım geçişinde
 * hafif tık titreşimi (sistemin dokunma geri bildirimi ayarına uyar; izin gerekmez) ve okuma 2 dp zıplar.
 *
 * Aralık 00:00–23:45, adım 5 dakika. [deger] null ise "saat yok": şerit görünür, ibre soluk, okuma "––:––";
 * ilk dokunuş ya da sürükleme bir saat seçer. Boşken şerit [bosKonum]'da bekler (verilmezse şimdiden 20 dk
 * sonrası, 07:00–23:00 içinde): ilk açılışta gündüz bölümü görünür.
 *
 * Başka yollar (yalnız sürüklemeye mahkûm değil):
 * - Okumaya dokununca küçük bir sayı alanı açılır: "1430", "14:30", "930", "9" yazılır, "Bitti" ile oturur.
 * - TalkBack: ayarlanabilir öğe, "Saat, 14:30"; ses tuşu ya da yukarı/aşağı kaydırma 5 dakika; özel eylemler
 *   "5 dakika ileri/geri", "1 saat ileri/geri", "Saati yaz".
 * - Klavye: sol/sağ ok 5 dakika, Page Up/Down 1 saat, Home/End 00:00/23:45.
 *
 * Görünüş (DEFTER.md §6.7): şerit kâğıt (`kagitKart` + doku, 4 dp köşe, 1 px `cizgi` kenar, 72 dp; yazıyla büyür),
 * çentikler mürekkep, ibre ve okuma `maviKalem`. [oneri]: saat dokunulmamış bir öneri (formdaki önerilen saat,
 * SAHNE.md §3.8): okuma ve ibre `kursun` ve okumanın sağında Kalam "öneri" notu (TalkBack okumaz); öneri kalkınca
 * mavi kaleme 220 ms'de döner, not solar.
 * [etiketGoster] okumanın üstüne [etiket]'i yazar (aralıkta "Başlangıç" / "Bitiş" için).
 *
 * [kullaniciDokundu]: kullanıcı mezuraya dokundu, saat aynı kalsa da (şeride dokunma, sürükleme, klavye ve TalkBack
 * adımı, yazma alanını onaylama; değiştirmeden onay dahil). [degisti] yalnız değer değişince gelir; ikisi ayrıdır.
 * İlk çizimde, [deger] dışarıdan değişince, sayfa mezuranın üstünden kaydırılırken ve yazma alanından vazgeçilince
 * çağrılmaz. Önerilen bir saatin "görüldü ve bırakıldı" sayılması içindir (SAHNE.md §3.8); verilmezse hiçbir şey değişmez.
 *
 * Saat dilimi ve yaz saati bu bileşenin işi değildir; yalnız duvar saati seçer.
 */
@Composable
fun MezuraSaatSecici(
    deger: LocalTime?,
    degisti: (LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    etiket: String = "Saat",
    bosKonum: LocalTime? = null,
    etiketGoster: Boolean = false,
    kullaniciDokundu: () -> Unit = {},
    oneri: Boolean = false,
) {
    val hareket = Sahne.hareket
    val d = Sahne.defter
    val vurgu by animateColorAsState(if (oneri) d.kursun else d.maviKalem, hareket.solma(ONERI_GECISI_MS), label = "mezuraVurgu")
    val renk = mezuraRenkleri(vurgu)
    // Okuma 48 sp; 320 dp genişlikte 40 sp (DEFTER.md §10.5).
    val okumaStili = Sahne.yazi.mezuraOkuma.copy(
        fontSize = if (LocalConfiguration.current.screenWidthDp < DAR_EKRAN_DP) 40.sp else 48.sp,
        textAlign = TextAlign.Center,
    )
    val yogunluk = LocalDensity.current
    val titresim = LocalHapticFeedback.current
    val kapsam = rememberCoroutineScope()
    val kesik = deger?.withSecond(0)?.withNano(0)
    val guncelDeger by rememberUpdatedState(kesik)

    val bos = remember(bosKonum) {
        bosKonum?.let { MezuraHesap.oturt(MezuraHesap.dakika(it).toFloat()) } ?: MezuraHesap.bosKonum(LocalTime.now())
    }
    val durum = remember {
        MezuraDurumu(kesik?.let { MezuraHesap.dakika(it).toFloat() } ?: bos.toFloat(), kesik, kapsam)
    }
    val ziplama = remember { Animatable(0f) }
    val ziplaPx = with(yogunluk) { 2.dp.toPx() }
    durum.hareket = hareket
    durum.degisti = degisti
    durum.kullaniciDokundu = kullaniciDokundu
    durum.titresim = titresim
    durum.pxDk = with(yogunluk) { MezuraOlcu.ADIM.toPx() } / MezuraHesap.ADIM_DK
    durum.zipla = {
        if (hareket.uzamsal) kapsam.launch {
            ziplama.snapTo(-ziplaPx)
            ziplama.animateTo(0f, tween(ZIPLAMA_MS))
        }
    }

    LaunchedEffect(durum) { snapshotFlow { durum.adim }.collect { durum.adimDegisti(it) } }
    LaunchedEffect(kesik) { if (kesik == null) durum.bosaltildi() else durum.disaridan(kesik) }
    LaunchedEffect(bos) { if (guncelDeger == null) durum.bosKonumaGit(bos) }

    val secili = kesik != null || durum.yerelSecim
    val goster by remember { derivedStateOf { durum.gosterilen(guncelDeger) } }
    val okumaMetni = if (secili) MezuraHesap.bicim(goster) else BOS_OKUMA
    val durumMetni = if (secili) MezuraHesap.bicim(goster) else BOS_DURUM

    var yaziyor by remember { mutableStateOf(false) }
    var alan by remember { mutableStateOf(TextFieldValue()) }
    var hata by remember { mutableStateOf(false) }
    // Alan açılırken içine konan metin: değiştirilmeden onaylanırsa değer korunur (çözümleme 5'e yuvarlar;
    // 23:59 → 23:45, 10:03 → 10:05 sessizce kaymasın). "Bitti", odak kaybı ve TalkBack "Yazarak gir" hep buradan.
    var acilan by remember { mutableStateOf("") }
    val ac = {
        val m = if (secili) MezuraHesap.bicim(goster) else ""
        alan = TextFieldValue(m, TextRange(0, m.length))
        acilan = m
        hata = false
        yaziyor = true
    }
    val onayla: () -> Boolean = {
        val t = MezuraHesap.cozumle(alan.text)
        if (acilan.isNotEmpty() && alan.text == acilan) {
            hata = false
            yaziyor = false
            // Değer aynı kaldı, bildirilmez; ama kullanıcı saati görüp onayladı.
            durum.dokundu()
            true
        } else if (t == null) {
            hata = true
            false
        } else {
            hata = false
            yaziyor = false
            durum.git(MezuraHesap.dakika(t))
            true
        }
    }
    val vazgec = { hata = false; yaziyor = false }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (etiketGoster) {
            Metin(
                etiket,
                stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                renk = d.kursun,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Box(Modifier.fillMaxWidth().heightIn(min = Sahne.olcu.dokunma), contentAlignment = Alignment.Center) {
            if (yaziyor) {
                SayiAlani(
                    alan = alan,
                    degisti = { yeni ->
                        val suz = MezuraHesap.yaziSuz(yeni.text)
                        alan = if (suz == yeni.text) yeni else TextFieldValue(suz, TextRange(suz.length))
                        hata = false
                    },
                    etiket = etiket,
                    renk = renk,
                    stil = okumaStili,
                    onayla = { onayla() },
                    vazgec = vazgec,
                )
            } else {
                val okumaSaydam by animateFloatAsState(if (secili) 1f else 0.4f, hareket.solma(), label = "okuma")
                val notSaydam by animateFloatAsState(if (oneri && secili) 1f else 0f, hareket.solma(ONERI_NOTU_MS), label = "oneriNotu")
                OkumaVeNot(
                    not = {
                        // Not hep ölçülür (görünmezken saydam): öneri gelip gidince ibre ve şerit yerinden oynamasın.
                        Metin(
                            "öneri",
                            stil = Sahne.kulisYazi.elNotu,
                            renk = d.kursun,
                            satirSiniri = 1,
                            modifier = Modifier
                                .clearAndSetSemantics {}
                                .graphicsLayer {
                                    alpha = notSaydam
                                    rotationZ = -3f
                                    translationY = (1f - notSaydam) * -6.dp.toPx()
                                },
                        )
                    },
                ) {
                Metin(
                    okumaMetni,
                    stil = okumaStili,
                    renk = renk.okuma.copy(alpha = renk.okuma.alpha * okumaSaydam),
                    satirSiniri = 1,
                    modifier = Modifier
                        .testTag(MEZURA_OKUMA)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = ac)
                        .clearAndSetSemantics {
                            contentDescription = "$etiket yaz"
                            stateDescription = durumMetni
                            role = Role.Button
                            onClick(label = "Yazarak gir") { ac(); true }
                        }
                        .graphicsLayer { translationY = ziplama.value }
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                )
                }
            }
        }
        if (hata) {
            Metin(
                HATA_METNI,
                stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.SemiBold),
                renk = d.kirmiziKalem,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        MezuraSeridi(
            durum = durum,
            renk = renk,
            secili = secili,
            etiket = etiket,
            durumMetni = durumMetni,
            goster = goster,
            ac = ac,
            deger = { guncelDeger },
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * Başlangıç ve bitiş için iki mezura alt alta. Sıra korunur ([MezuraHesap.aralikDuzelt]): başlangıç bitişi
 * geçerse bitiş bir saat sonraya itilir, bitiş başlangıcın önüne çekilirse başlangıç bir saat önceye iner.
 * Bitiş boşken şeridi başlangıcın bir saat sonrasında bekler ve başlangıç değiştikçe onu izler.
 */
@Composable
fun MezuraAralikSecici(
    baslangic: LocalTime?,
    bitis: LocalTime?,
    degisti: (baslangic: LocalTime?, bitis: LocalTime?) -> Unit,
    modifier: Modifier = Modifier,
    bosKonum: LocalTime? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        MezuraSaatSecici(
            deger = baslangic,
            degisti = { yeni ->
                val (b, s) = MezuraHesap.aralikDuzelt(yeni, bitis, MezuraHesap.Uc.BASLANGIC)
                degisti(b, s)
            },
            etiket = "Başlangıç",
            bosKonum = bosKonum,
            etiketGoster = true,
        )
        val bitisBos = (baslangic ?: bosKonum)?.let { MezuraHesap.saat(MezuraHesap.dakika(it) + 60) }
        MezuraSaatSecici(
            deger = bitis,
            degisti = { yeni ->
                val (b, s) = MezuraHesap.aralikDuzelt(baslangic, yeni, MezuraHesap.Uc.BITIS)
                degisti(b, s)
            },
            etiket = "Bitiş",
            bosKonum = bitisBos,
            etiketGoster = true,
        )
    }
}

@Composable
private fun MezuraSeridi(
    durum: MezuraDurumu,
    renk: MezuraRenkleri,
    secili: Boolean,
    etiket: String,
    durumMetni: String,
    goster: Int,
    ac: () -> Unit,
    deger: () -> LocalTime?,
    modifier: Modifier,
) {
    val hareket = Sahne.hareket
    val yogunluk = LocalDensity.current
    val olcer = rememberTextMeasurer(cacheSize = 32)
    val rakamlar = remember(olcer, yogunluk) {
        List(24) { s -> olcer.measure("%02d".format(s), MezuraRakamStili, density = yogunluk) }
    }
    // Şerit yazıyla büyür (SAHNE.md §10.2): uzun çentik + pay + rakam + alt pay, en az 58 dp.
    val seritBoy: Dp = with(yogunluk) {
        val rakam = rakamlar[0].size.height.toDp()
        maxOf(MezuraOlcu.OLAGAN_SERIT, MezuraOlcu.SAAT_CENTIK + MezuraOlcu.RAKAM_PAYI + rakam + 8.dp)
    }
    val ibreSaydam by animateFloatAsState(if (secili) 1f else 0.35f, hareket.solma(), label = "ibre")
    val kaynak = remember { MutableInteractionSource() }
    val odakta by kaynak.collectIsFocusedAsState()
    var kayiyordu by remember { mutableStateOf(false) }
    val suruklemeDurumu = rememberDraggableState { fark -> durum.suruklendi(fark) }

    Box(
        modifier
            .fillMaxWidth()
            .height(seritBoy + MezuraOlcu.TASMA * 2)
            .testTag(MEZURA_SERIT)
            .semantics {
                contentDescription = etiket
                stateDescription = durumMetni
                progressBarRangeInfo = ProgressBarRangeInfo(
                    goster.toFloat(),
                    MezuraHesap.EN_AZ_DK.toFloat()..MezuraHesap.EN_COK_DK.toFloat(),
                    steps = MezuraHesap.ADIM_SAYISI - 2,
                )
                setProgress { v -> durum.git(MezuraHesap.oturt(v)); true }
                customActions = listOf(
                    CustomAccessibilityAction(EYLEM_5_ILERI) { durum.adimAt(5, deger()); true },
                    CustomAccessibilityAction(EYLEM_5_GERI) { durum.adimAt(-5, deger()); true },
                    CustomAccessibilityAction(EYLEM_SAAT_ILERI) { durum.adimAt(60, deger()); true },
                    CustomAccessibilityAction(EYLEM_SAAT_GERI) { durum.adimAt(-60, deger()); true },
                    CustomAccessibilityAction(EYLEM_YAZ) { ac(); true },
                )
            }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> durum.adimAt(5, deger())
                    Key.DirectionLeft -> durum.adimAt(-5, deger())
                    Key.PageUp -> durum.adimAt(60, deger())
                    Key.PageDown -> durum.adimAt(-60, deger())
                    Key.MoveHome -> durum.git(MezuraHesap.EN_AZ_DK)
                    Key.MoveEnd -> durum.git(MezuraHesap.EN_COK_DK)
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable(interactionSource = kaynak)
            .pointerInput(durum) {
                detectTapGestures(
                    onPress = {
                        kayiyordu = durum.basildi()
                        if (!tryAwaitRelease()) durum.yarimKaldi()
                    },
                    onTap = { p -> durum.dokunuldu(p.x, size.width.toFloat(), kayiyordu) },
                )
            }
            // `draggable`: hız ölçümü parmağın kalkışını da sayar (durup bırakınca hız sıfır, fırlatma yok).
            .draggable(
                state = suruklemeDurumu,
                orientation = Orientation.Horizontal,
                onDragStarted = { durum.suruklemeBasladi() },
                onDragStopped = { hiz -> durum.birakildi(hiz) },
            )
            .drawWithContent {
                drawContent()
                mezuraCiz(
                    konum = durum.konum,
                    pxDk = durum.pxDk,
                    seritUst = MezuraOlcu.TASMA.toPx(),
                    seritBoy = seritBoy.toPx(),
                    tasma = MezuraOlcu.TASMA.toPx(),
                    renk = renk,
                    rakamlar = rakamlar,
                    ibreSaydamligi = ibreSaydam,
                    odakta = odakta,
                )
            },
    ) {
        // Şeridin kâğıdı: `kagitKart` + doku 0.5, 4 dp köşe, 1 px `cizgi` kenar (§6.7).
        Box(
            Modifier
                .fillMaxSize()
                .padding(vertical = MezuraOlcu.TASMA)
                .clip(KagitKose)
                .kagitDokusu(renk.serit, doku = 0.5f)
                .border(1.dp, renk.kenar, KagitKose),
        )
    }
}

@Composable
private fun SayiAlani(
    alan: TextFieldValue,
    degisti: (TextFieldValue) -> Unit,
    etiket: String,
    renk: MezuraRenkleri,
    stil: TextStyle,
    onayla: () -> Boolean,
    vazgec: () -> Unit,
) {
    val istek = remember { FocusRequester() }
    // Düz değişkenler (çizimi etkilemez): odak bir kez alındı mı, alan "Bitti" ya da Esc ile kapandı mı.
    val bayrak = remember { BooleanArray(2) }
    LaunchedEffect(Unit) { istek.requestFocus() }
    BasicTextField(
        value = alan,
        onValueChange = degisti,
        singleLine = true,
        textStyle = stil.copy(color = renk.okuma),
        cursorBrush = SolidColor(renk.okuma),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (onayla()) bayrak[1] = true }),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .focusRequester(istek)
            .onFocusChanged { f ->
                if (f.isFocused) {
                    bayrak[0] = true
                } else if (bayrak[0] && !bayrak[1]) {
                    // Odak başka yere gidince: geçerliyse kabul, değilse eski değerde kal.
                    bayrak[1] = true
                    if (MezuraHesap.cozumle(alan.text) != null) onayla() else vazgec()
                }
            }
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { bayrak[1] = true; vazgec(); true } else false
            }
            .semantics { contentDescription = "$etiket, saat ve dakika" }
            .testTag(MEZURA_ALAN),
        decorationBox = { ic ->
            Box(
                Modifier.drawBehind {
                    val k = 1.5.dp.toPx()
                    drawLine(renk.okuma, androidx.compose.ui.geometry.Offset(0f, size.height - k / 2f),
                        androidx.compose.ui.geometry.Offset(size.width, size.height - k / 2f), k)
                }.padding(bottom = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (alan.text.isEmpty()) {
                    Metin(
                        "ss:dd",
                        stil = stil,
                        renk = renk.okuma.copy(alpha = 0.35f),
                        satirSiniri = 1,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                ic()
            }
        },
    )
}

internal const val MEZURA_SERIT = "mezura_serit"
internal const val MEZURA_OKUMA = "mezura_okuma"
internal const val MEZURA_ALAN = "mezura_alan"
internal const val EYLEM_5_ILERI = "5 dakika ileri"
internal const val EYLEM_5_GERI = "5 dakika geri"
internal const val EYLEM_SAAT_ILERI = "1 saat ileri"
internal const val EYLEM_SAAT_GERI = "1 saat geri"
internal const val EYLEM_YAZ = "Saati yaz"
internal const val BOS_OKUMA = "––:––"
internal const val BOS_DURUM = "seçilmedi"
internal const val HATA_METNI = "00:00 ile 23:45 arasında bir saat yaz"
private const val ZIPLAMA_MS = 90
private const val ONERI_GECISI_MS = 220
private const val ONERI_NOTU_MS = 160

/**
 * Büyük okuma ortada, Kalam "öneri" notu sağ kenarda (8 dp içeride, okumayla dikey ortalı). Büyük yazıda dar ekranda
 * not okumanın yanına sığmazsa (okumanın 16 dp iç payı dışındaki rakamlarına binerdi) okumanın altına, yine sağa
 * yaslı iner; o zaman kutu notun boyu kadar uzar. Karar öneri gelip gitmeden bağımsızdır (not hep ölçülür): şerit,
 * kullanıcı dokunurken yerinden oynamaz.
 */
@Composable
private fun OkumaVeNot(not: @Composable () -> Unit, okuma: @Composable () -> Unit) {
    Layout(content = { not(); okuma() }, modifier = Modifier.fillMaxWidth()) { olculer, kisit ->
        val serbest = kisit.copy(minWidth = 0, minHeight = 0)
        val n = olculer[0].measure(serbest)
        val o = olculer[1].measure(serbest)
        val en = if (kisit.hasBoundedWidth) kisit.maxWidth else maxOf(o.width, n.width)
        // Ortalamalar Box'un Alignment.Center'ı gibi yuvarlanır (eski yerleşimle piksel piksel aynı).
        fun orta(bosluk: Int) = (bosluk / 2f).roundToInt()
        val okumaX = orta(en - o.width)
        val notX = en - n.width - 8.dp.roundToPx()
        val yanda = notX >= okumaX + o.width - 16.dp.roundToPx()
        val boy = if (yanda) maxOf(o.height, n.height) else o.height + n.height
        val tam = boy.coerceIn(kisit.minHeight, if (kisit.hasBoundedHeight) kisit.maxHeight else boy)
        val ust = orta(tam - boy)
        layout(en, tam) {
            if (yanda) {
                o.place(okumaX, ust + orta(boy - o.height))
                n.place(notX, ust + orta(boy - n.height))
            } else {
                o.place(okumaX, ust)
                n.place(notX, ust + o.height)
            }
        }
    }
}
private const val DAR_EKRAN_DP = 340
