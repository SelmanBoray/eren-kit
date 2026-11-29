package dev.eren.ajanda.ekran.sahne.perde

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.eren.ajanda.ekran.sahne.bilesen.HapDugme
import dev.eren.ajanda.ekran.sahne.cizim.KayitCizimi
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.YaziRengi
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.tema.KulisRenkleri
import androidx.compose.ui.text.style.TextDecoration
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import java.time.LocalTime

/**
 * Perde: günün kapanışı (salt görüntüleme; hiçbir kaydı değiştirmez).
 *
 * Kapalı kadife perdenin üstünde günün adı okunur, perde kalkar; bugün biten işlerin çizimleri sahneye çıkıp soldan
 * sağa dalga hâlinde selam verir. Altta tiyatro programı gibi bir özet: ne bitti (kadro), ne yarına kaldı (karakalem
 * çizimler: "yarın boyanacak"), yarının afişi. Sahneye dokunmak alkıştır: bir gül düşer, oyuncular yeniden eğilir.
 * "Perdeyi indir" ile ağır perde yayla iner; önüne hayalet lamba (tiyatroda boş sahnede gece boyu yanık kalan tek
 * ampul) yanar ve saate göre bir söz söylenir. Hiçbir şeyin bitmediği ya da boş günde sahnede yalnız o lamba durur:
 * suçlama yok, "bazı günler böyle geçer".
 *
 * - [model] ve [saat] dışarıdan gelir (içeride sistem saati okunmaz): aynı girdi aynı kareyi verir.
 * - [onKapat]: "Kapat" düğmesi ve geri tuşu. Çağıran katmanı kaldırır.
 * - Hareket azaltılmışsa ([Sahne.hareket]) perde baştan açık, herkes yerinde ve dik; alkış çiçeği yerinde belirir,
 *   perde inişi kısa bir solmadır. Özet her durumda okunur.
 * - TalkBack: pencere adı "Günün perdesi"; sahne tek düğümdür ve kimin selam verdiğini okur, "Alkışla" özel eylemi
 *   vardır; program başlığı `heading`; perde inince alttakiler gizlenir, kapanış sözü kibarca duyurulur.
 *
 * Tam ekran katman olarak tasarlandı (kenardan kenara; durum ve gezinme çubuğu payını kendisi bırakır).
 */
@Composable
fun GunPerdesi(model: BugunModeli, saat: LocalTime, onKapat: () -> Unit, modifier: Modifier = Modifier, onKulis: (() -> Unit)? = null) {
    val ozet = remember(model, saat) { PerdeOzeti.kur(model, saat) }
    GunPerdesi(ozet, onKapat, modifier, onKulis)
}

/** [PerdeOzeti]'nden perde (önizleme ve testler için; asıl giriş noktası modeli alan biçimdir). */
@Composable
fun GunPerdesi(ozet: PerdeOzeti, onKapat: () -> Unit, modifier: Modifier = Modifier, onKulis: (() -> Unit)? = null) {
    val azalt = Sahne.hareket.azalt
    val n = ozet.sahnedekiler.size
    // Durum oyuncu sayısına bağlanmaz: perde açıkken başka cihazdan bir iş biterse perde baştan oynamaz, inikse kalkmaz.
    val durum = remember(azalt) { PerdeDurumu(azalt, n) }
    LaunchedEffect(durum, n) { durum.kadroDegisti(n) }
    LaunchedEffect(durum) { durum.ac() }
    val kapsam = rememberCoroutineScope()
    val kapat by rememberUpdatedState(onKapat)
    BackHandler { kapat() }

    val r = perdeRenkleri()
    val m = rememberPerdeMalzemesi(ozet.fonNo, r)
    val ust = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // Tam ekran katman: açıkken (kalkış, iniş ve kapanış dahil) altındakine hiçbir dokunuş geçmez. Olayı
            // tüketmez (perdenin kendi düğmeleri, kaydırması ve alkışı çalışır); yalnız isabet buradadır.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .background(r.salon)
            .semantics { paneTitle = PERDE_ADI },
    ) {
        val sahneBoyu = (maxHeight * SAHNE_ORANI).coerceIn(240.dp, 440.dp)
        val sacakAlti = ust + SACAK
        val yanPay = (SahneOlcusu.KENAR * 0.62f).dp + 16.dp
        val ortulu = durum.evre == PerdeEvresi.INIYOR || durum.evre == PerdeEvresi.KAPALI

        Column(Modifier.fillMaxSize().then(if (ortulu) Modifier.clearAndSetSemantics {} else Modifier)) {
            SahneAlani(ozet, durum, r, m, sacakAlti, Modifier.fillMaxWidth().height(sahneBoyu)) { durum.alkisla(kapsam) }
            Program(ozet, durum, r, yanPay, Modifier.weight(1f).fillMaxWidth())
            Box(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = durum.program.value }
                    // Kayan programın altı düğmenin üstünde yumuşakça kaybolur.
                    .drawBehind {
                        val p = 28.dp.toPx()
                        drawRect(
                            androidx.compose.ui.graphics.Brush.verticalGradient(0f to r.salon.copy(alpha = 0f), 1f to r.salon, startY = -p, endY = 0f),
                            topLeft = Offset(0f, -p), size = androidx.compose.ui.geometry.Size(size.width, p),
                        )
                    }
                    .navigationBarsPadding()
                    .padding(top = 4.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                HapDugme(INDIR, onClick = { durum.indir(kapsam) }, zemin = Sahne.renk.vurgu, renk = Sahne.renk.vurguUstu)
            }
        }

        PerdeKatmani(ozet, durum, r, m, onKulis) { kapat() }

        // Çerçeve (sahne ağzı): yan perdeler ve saçak hep önde; dokunmayı almaz, TalkBack okumaz.
        Canvas(Modifier.fillMaxSize()) {
            yanPerdeler(r, m, bagY = sahneBoyu.toPx() * 0.9f)
            sacak(r, m, ust.toPx(), SACAK.toPx())
        }
    }
}

/**
 * Bugün ekranındaki davet: akşam ([perdeAcilabilir]) günün şeridinin gece yarısı ucunun altında küçük bir kadife hap.
 * Perdenin kendi kumaşından (domates takımı; yeni renk yok), solunda iki kanatlı minik perde. Görünür boy 34 dp,
 * dokunma alanı 48 dp (§3.1): baş bölümünü bir satır daha büyütmesin diye tam boy hap değil.
 */
@Composable
fun GunuKapatDugmesi(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val kadife = Sahne.levha(LevhaRengi.DOMATES)
    Box(
        modifier
            .heightIn(min = Sahne.olcu.dokunma)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 34.dp)
                .clip(Sahne.olcu.hap)
                .background(kadife.zemin)
                .padding(start = 11.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sirma = kadife.figur
            Spacer(Modifier.size(width = 14.dp, height = 12.dp).drawBehind { minikPerde(sirma) })
            Spacer(Modifier.width(7.dp))
            Metin(GUNU_KAPAT, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = kadife.yazi)
        }
    }
}

/** Davetin simgesi: üstte saçak çizgisi, altında ortadan iki yana bağlanmış iki kanat. */
private fun DrawScope.minikPerde(renk: Color) {
    val w = size.width
    val h = size.height
    val s = 1.8.dp.toPx()
    drawRoundRect(renk, size = Size(w, s), cornerRadius = CornerRadius(s / 2f))
    fun kanat(sag: Boolean) {
        fun x(p: Float) = if (sag) w - w * p else w * p
        val p = Path().apply {
            moveTo(x(0f), s)
            lineTo(x(0.44f), s)
            quadraticTo(x(0.30f), h * 0.42f, x(0.16f), h * 0.62f)
            quadraticTo(x(0.22f), h * 0.84f, x(0.30f), h)
            lineTo(x(0f), h)
            close()
        }
        drawPath(p, renk)
    }
    kanat(false)
    kanat(true)
}

// -------------------------------------------------------------------------------------------------
// Sahne
// -------------------------------------------------------------------------------------------------

@Composable
private fun SahneAlani(
    ozet: PerdeOzeti,
    durum: PerdeDurumu,
    r: PerdeRenkleri,
    m: PerdeMalzemesi,
    ust: Dp,
    modifier: Modifier,
    onAlkis: () -> Unit,
) {
    val alkis by rememberUpdatedState(onAlkis)
    BoxWithConstraints(
        modifier
            .clipToBounds()
            .then(if (ozet.alkislanir) Modifier.pointerInput(Unit) { detectTapGestures { alkis() } } else Modifier)
            .clearAndSetSemantics {
                contentDescription = ozet.sahneOkunusu
                if (ozet.alkislanir) customActions = listOf(CustomAccessibilityAction(ALKISLA) { alkis(); true })
            },
    ) {
        val w = maxWidth.value
        val h = maxHeight.value
        val dizilis = ozet.dizilis
        val yer = remember(w, h, ust, dizilis) { SahneOlcusu.kur(w, h, ust.value, dizilis) }
        val sahnedekiler = ozet.sahnedekiler
        Canvas(Modifier.fillMaxSize()) {
            val zu = yer.zeminUst.dp.toPx()
            fon(r, m, ust.toPx(), zu)
            zemin(r, zu)
            val t = durum.giris.value
            for (y in yer.yerler) golge(r, y.x.dp.toPx(), y.alt.dp.toPx(), y.g.dp.toPx(), PerdeZamani.giris(y.sira, t))
            if (sahnedekiler.isEmpty()) {
                hayaletLamba(r, Offset(size.width / 2f, zu + (size.height - zu) * 0.66f), 1f, 1f)
            }
        }
        for (y in yer.yerler) {
            val o = sahnedekiler[y.sira]
            key(o.anahtar) { OyuncuLevhasi(o, y, durum, r) }
        }
        yer.fazla?.let { FazlaRozeti(ozet.oyuncular.size - sahnedekiler.size, it, durum, r) }
        Canvas(Modifier.fillMaxSize()) {
            if (durum.cicekler.isEmpty()) return@Canvas
            // Çiçekler ön sıranın önüne, sahnenin ön kenarına düşer (levhaların üstüne değil).
            val on = (yer.yerler.maxOfOrNull { it.alt }?.dp?.toPx() ?: yer.zeminUst.dp.toPx()) + 5.dp.toPx()
            val bas = ust.toPx()
            for (c in durum.cicekler) {
                val t = c.dusus.value
                val hedef = on + (size.height - on - 7.dp.toPx()).coerceAtLeast(0f) * c.derinlik
                gul(r, Offset(size.width * c.x, bas + (hedef - bas) * ziplama(t)), 0.85f + 0.4f * c.derinlik, c.aci * t, c.pembe)
            }
        }
    }
}

@Composable
private fun OyuncuLevhasi(o: Oyuncu, y: OyuncuYeri, durum: PerdeDurumu, r: PerdeRenkleri) {
    val takim = Sahne.levha(o.renk)
    val sekil = RoundedCornerShape((y.g * 0.16f).dp)
    Box(
        Modifier
            .offset(y.x.dp, y.ust.dp)
            .size(y.g.dp, y.y.dp)
            .graphicsLayer {
                val gp = PerdeZamani.giris(y.sira, durum.giris.value)
                val e = girisEgrisi(gp)
                val b = selamEgrisi(PerdeZamani.selam(y.dalga, durum.selam.value))
                alpha = (gp * 3f).coerceIn(0f, 1f)
                translationY = (1f - e) * 44.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 1f)
                rotationX = SELAM_ACISI * b
                val s = 0.8f + 0.2f * e
                scaleX = s
                scaleY = s * (1f - 0.06f * b)
                cameraDistance = 6f
            }
            .clip(sekil)
            .background(takim.zemin)
            .then(
                if (y.arka) Modifier.drawWithContent { drawContent(); drawRect(r.gece, alpha = 0.24f) } else Modifier,
            ),
    ) {
        KayitCizimi(o.cizim, 1f, takim, canli = true, modifier = Modifier.fillMaxSize().padding((y.g * 0.07f).dp))
    }
}

@Composable
private fun FazlaRozeti(sayi: Int, y: OyuncuYeri, durum: PerdeDurumu, r: PerdeRenkleri) {
    val cap = (minOf(y.g, y.y) * 0.84f).dp
    Box(
        Modifier
            .offset(y.x.dp + (y.g.dp - cap) / 2, y.alt.dp - cap)
            .size(cap)
            .graphicsLayer { alpha = PerdeZamani.giris(y.sira - 1, durum.giris.value) }
            .clip(CircleShape)
            .background(r.salon.copy(alpha = 0.85f))
            .border(1.5.dp, r.sirma.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Metin("+$sayi", stil = Sahne.yazi.levhaAlt.copy(fontWeight = FontWeight.Bold), renk = r.sirma, satirSiniri = 1)
    }
}

// -------------------------------------------------------------------------------------------------
// Program (özet)
// -------------------------------------------------------------------------------------------------

@Composable
private fun Program(ozet: PerdeOzeti, durum: PerdeDurumu, r: PerdeRenkleri, yanPay: Dp, modifier: Modifier) {
    val yazi = Sahne.yazi
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .graphicsLayer {
                alpha = durum.program.value
                translationY = (1f - durum.program.value) * 14.dp.toPx()
            }
            .padding(horizontal = yanPay)
            .padding(top = 12.dp, bottom = 12.dp),
    ) {
        if (ozet.alkislanir) {
            Metin(
                ALKIS_IPUCU, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp),
                stil = yazi.kucuk.copy(textAlign = TextAlign.Center), renk = r.soluk.copy(alpha = 0.7f),
            )
        }
        Metin(ozet.tarih, stil = yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = r.sirma)
        Spacer(Modifier.height(6.dp))
        Metin(ozet.baslik, Modifier.semantics { heading() }, stil = yazi.gunBasligi, renk = r.yazi)
        Spacer(Modifier.height(10.dp))
        Metin(ozet.alt, stil = yazi.govde, renk = r.soluk)

        if (ozet.kadro.isNotEmpty()) {
            BolumBasligi(KADRO, r)
            for (o in ozet.kadro) KadroSatiri(o, r)
            if (ozet.kadroFazlasi > 0) {
                Metin("ve ${ozet.kadroFazlasi} iş daha", Modifier.padding(start = 20.dp, top = 4.dp), stil = yazi.levhaAlt, renk = r.soluk)
            }
        }
        ozet.emanetMetni?.let { metin ->
            BolumBasligi(EMANET, r)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in ozet.emanetler.take(EMANET_CIZIMI)) Karakalem(o, r)
            }
            Spacer(Modifier.height(10.dp))
            Metin(metin, stil = yazi.govde, renk = r.yazi)
        }
        ozet.yarinMetni?.let { metin ->
            BolumBasligi(AFIS, r)
            Metin(metin, stil = yazi.govde, renk = r.yazi)
        }
    }
}

@Composable
private fun BolumBasligi(yazi: String, r: PerdeRenkleri) {
    Metin(
        yazi,
        Modifier.padding(top = 22.dp, bottom = 8.dp).semantics { heading() },
        stil = Sahne.yazi.kucuk.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.08.em),
        renk = r.sirma,
    )
}

/**
 * Programdaki kadro satırı: renk noktası, basılı ad ve hemen yanında elle düşülmüş saat (KULIS.md §14.4: noktalı
 * çizgi yerine Kalam). Saat, programın kenarına kalemle not alınmış gibi adın bitişiğinde durur ve satırdan satıra
 * biraz farklı eğilir (kayıt anahtarından sabit; her açılışta aynı). Rengi Kulis'in kuralıyla "gerçek"in mürekkebi:
 * koyu zeminde tebeşire dönen mürekkep ([KulisRenkleri.Koyu]).
 */
@Composable
private fun KadroSatiri(o: Oyuncu, r: PerdeRenkleri) {
    val nokta = Sahne.levha(o.renk).zemin
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(nokta))
        Spacer(Modifier.width(10.dp))
        Row(Modifier.weight(1f)) {
            Metin(
                o.baslik, Modifier.weight(1f, fill = false).alignBy(LastBaseline),
                stil = Sahne.yazi.satirAd, renk = r.yazi, satirSiniri = 2,
            )
            o.zaman?.let {
                val egim = remember(o.anahtar) { KADRO_EGIMI_EN_COK + (KADRO_EGIMI_EN_AZ - KADRO_EGIMI_EN_COK) * karisik(o.anahtar.hashCode(), 53) }
                Metin(
                    it,
                    Modifier
                        .alignBy(LastBaseline)
                        .padding(start = 12.dp)
                        .graphicsLayer {
                            rotationZ = egim
                            transformOrigin = TransformOrigin(0f, 1f)
                        },
                    stil = Sahne.kulisYazi.elNotuKucuk, renk = KulisRenkleri.Koyu.murekkep, satirSiniri = 1,
                )
            }
        }
    }
}

/** Yarına emanet edilen iş: karakalem (taslak) hâli, kesik çerçeveli küçük levha; yarın boyanacak. */
@Composable
private fun Karakalem(o: Oyuncu, r: PerdeRenkleri) {
    val sekil = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(60.dp, 44.dp)
            .drawBehind {
                drawRoundRect(
                    r.soluk.copy(alpha = 0.55f), cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clip(sekil)
            .padding(6.dp),
    ) {
        KayitCizimi(o.cizim, 0f, Sahne.levha(o.renk), canli = false, modifier = Modifier.fillMaxSize(), karakalemRengi = r.soluk)
    }
}

// -------------------------------------------------------------------------------------------------
// İnen perde ve kapanış
// -------------------------------------------------------------------------------------------------

@Composable
private fun PerdeKatmani(
    ozet: PerdeOzeti,
    durum: PerdeDurumu,
    r: PerdeRenkleri,
    m: PerdeMalzemesi,
    onKulis: (() -> Unit)?,
    onKapat: () -> Unit,
) {
    val gorunur by remember(durum) { derivedStateOf { durum.perde.value > 0.0005f } }
    if (!gorunur) return
    val acilis = durum.evre == PerdeEvresi.ACILIYOR
    val yazi = Sahne.yazi
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boy = maxHeight
        // Perde ekrandan biraz uzun: inikken sırma saçağı ekranın altında kalır, kalkarken görünür.
        Box(
            Modifier
                .fillMaxWidth()
                .height(boy + 12.dp)
                .graphicsLayer {
                    translationY = -(1f - durum.perde.value) * size.height
                    alpha = durum.perdeAlfa.value
                }
                // İnik perde arkadakine dokundurmaz.
                .then(if (acilis) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { } }),
        ) {
            Canvas(Modifier.fillMaxSize()) { inenPerde(r, m) }
            if (acilis) {
                Column(
                    Modifier.align(Alignment.Center).padding(start = 44.dp, end = 44.dp, bottom = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Metin(PERDE_ADI, stil = yazi.etiket.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.em), renk = r.sirma)
                    Spacer(Modifier.height(10.dp))
                    Metin(ozet.tarih, stil = yazi.ayrintiBasligi.copy(textAlign = TextAlign.Center), renk = r.sirma)
                }
            }
        }
        if (!acilis) {
            // Kapanış: perde indikten sonra belirir. Lamba perdenin önünde, yerde durur.
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = durum.son.value }) {
                val taban = size.height * LAMBA_YERI
                onZemin(r, taban - 14.dp.toPx())
                hayaletLamba(r, Offset(size.width / 2f, taban), 1.15f, 1f)
            }
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = boy * 0.24f, start = 44.dp, end = 44.dp)
                    .graphicsLayer {
                        alpha = durum.son.value
                        translationY = (1f - durum.son.value) * 10.dp.toPx()
                    }
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Metin(ozet.kapanis, stil = yazi.gunBasligi.copy(textAlign = TextAlign.Center), renk = r.sirma)
                Spacer(Modifier.height(12.dp))
                Metin(ozet.kapanisAlt, stil = yazi.govde.copy(textAlign = TextAlign.Center), renk = r.sirma.copy(alpha = 0.85f))
                // G1 (KULIS.md §4): kapanış sözünün altında ikincil, çerçevesiz "Kulise geç"; kâğıt rengi yazı.
                if (onKulis != null) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(role = Role.Button, onClick = onKulis)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Metin(
                            KulisMetin.KULISE_GEC,
                            stil = Sahne.kulisYazi.dugme.copy(textDecoration = TextDecoration.Underline),
                            renk = KulisRenkleri.Acik.kagit,
                        )
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = durum.son.value }
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp),
            ) {
                YaziRengi(r.sirma) { HapDugme(KAPAT, onKapat, dolu = false) }
            }
        }
    }
}

// -------------------------------------------------------------------------------------------------
// Ölçüler ve metinler
// -------------------------------------------------------------------------------------------------

/** Sahnenin ekran yüksekliğindeki payı (gerisi program). */
internal const val SAHNE_ORANI = 0.46f
/** Saçağın boyu (durum çubuğunun altında). */
internal val SACAK = 34.dp
/** Selamda öne eğilme açısı (derece; taban ekseninde, üst kenar izleyiciye gelir). */
internal const val SELAM_ACISI = -38f
internal const val EMANET_CIZIMI = 4
/** Kadrodaki el yazısı saatin eğimi (derece): en yatığı ile en diki arası; satıra göre sabit. */
internal const val KADRO_EGIMI_EN_COK = -4f
internal const val KADRO_EGIMI_EN_AZ = -1f
/** Kapanışta lambanın ayağının ekran yüksekliğindeki yeri. */
internal const val LAMBA_YERI = 0.80f

const val PERDE_ADI = "Günün perdesi"
const val ALKIS_IPUCU = "Alkışlamak için sahneye dokun."
const val ALKISLA = "Alkışla"
const val INDIR = "Perdeyi indir"
const val KAPAT = "Kapat"
const val KADRO = "Kadro"
const val EMANET = "Yarına emanet"
const val AFIS = "Yarının afişi"
const val GUNU_KAPAT = "Günü kapat"
