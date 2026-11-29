package dev.eren.ajanda.ekran.sahne.kulis

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.Ogrenme
import kotlinx.coroutines.delay
import kotlin.random.Random

/**
 * Kulis'in durum parçaları (KULIS.md §6): yükleniyor, hata, öğreniyor kartı ve çetelesi, izin notu, düğmeler.
 * Dönen çark yok; özür yok.
 */

/** "Defter açılıyor…": veri 300 ms'de gelmediyse (§6 "Yükleniyor"). */
@Composable
internal fun YukleniyorNotu(modifier: Modifier = Modifier) {
    var goster by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        goster = true
    }
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        if (goster) Metin(KulisMetin.DEFTER_ACILIYOR, stil = Sahne.kulisYazi.govde, renk = Sahne.kulisRenk.kursun)
    }
}

/** Okuma başarısız ya da izin geri alındı (§6 "Hata"). [onAyarlar] izin kaynaklı hatada "Ayarları aç". */
@Composable
internal fun HataIcerigi(tur: HataTuru, onYenidenDene: () -> Unit, onAyarlar: (() -> Unit)?, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    Column(modifier.fillMaxWidth()) {
        Metin(KulisMetin.HATA_BASLIGI, Modifier.semantics { heading() }, stil = Sahne.kulisYazi.kulisBolum, renk = r.murekkep)
        Spacer(Modifier.height(10.dp))
        Metin(
            if (tur == HataTuru.IZIN) KulisMetin.HATA_IZIN else KulisMetin.HATA_OKUMA,
            stil = Sahne.kulisYazi.govde,
            renk = r.kursun,
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            KulisDugmesi(KulisMetin.YENIDEN_DENE, onYenidenDene, birincil = true)
            if (tur == HataTuru.IZIN && onAyarlar != null) KulisDugmesi(KulisMetin.AYARLARI_AC, onAyarlar, birincil = false)
        }
    }
}

/**
 * Kulis düğmesi: birincil mürekkep zemin + kâğıt yazı, 4 dp köşe (tam yuvarlak değil; §6); ikincil kalem çerçeveli.
 * Yükseklik 48 dp, `dugme` yazısı.
 */
@Composable
fun KulisDugmesi(yazi: String, onClick: () -> Unit, modifier: Modifier = Modifier, birincil: Boolean = true) {
    val r = Sahne.kulisRenk
    val zemin = if (birincil) r.murekkep else androidx.compose.ui.graphics.Color.Transparent
    Box(
        modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(KulisKose)
            .background(zemin)
            .then(if (birincil) Modifier else Modifier.border(1.5.dp, r.murekkep, KulisKose))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Metin(yazi, stil = Sahne.kulisYazi.dugme, renk = if (birincil) r.kagit else r.murekkep, satirSiniri = 1)
    }
}

/**
 * Öğreniyor (§6): Suflörün notları yerine K2 gravürü (suflör kutusu) kâğıt kartta, yanında Kalam "Suflör ezberliyor."
 * ve kalan gün; altında çetele. Yazı ölçeği ≥ 1.3'te gravür üstte, yazı altta.
 */
@Composable
internal fun OgreniyorKarti(ogrenme: Ogrenme, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val buyuk = LocalDensity.current.fontScale >= 1.3f
    KulisBolumu(KulisMetin.SUFLORUN_NOTLARI, modifier) {
        val gravur = @Composable {
            KagitKart(Modifier.size(160.dp, 200.dp), egim = -1.5f) {
                Gravur(KulisGorselleri.SUFLER, Modifier.fillMaxSize().padding(6.dp).clip(KulisKose), aciklama = KulisMetin.SUFLER_GRAVURU)
            }
        }
        val yazi = @Composable { m: Modifier ->
            Column(m) {
                Metin(KulisMetin.SUFLOR_EZBERLIYOR, stil = y.elNotu, renk = r.murekkep)
                Spacer(Modifier.height(6.dp))
                Metin(KulisMetin.ogreniyor(ogrenme.kalanGun), stil = y.govde, renk = r.kursun)
            }
        }
        if (buyuk) {
            gravur()
            Spacer(Modifier.height(16.dp))
            yazi(Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                gravur()
                Spacer(Modifier.width(18.dp))
                yazi(Modifier.weight(1f))
            }
        }
        // İlk gün çizilecek çizgi yok: çetele yer de tutmaz (boş şerit bölümden sonra fazladan boşluk bırakıyordu).
        if (ogrenme.eldekiGun > 0) {
            Spacer(Modifier.height(18.dp))
            Cetele(ogrenme.eldekiGun, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Çetele (§6): geçen her gün için bir kalem çizgisi, beşte bir çapraz; mürekkep, 2 dp, uçları sabit tohumla ±1 dp
 * titrek (her çizimde aynı). Veri çizimidir (kodla).
 */
@Composable
internal fun Cetele(gun: Int, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    val n = gun.coerceAtLeast(0)
    Canvas(
        modifier
            .height(30.dp)
            .clearAndSetSemantics { contentDescription = KulisMetin.cetele(n) },
    ) {
        val kalem = 2.dp.toPx()
        val ara = 8.dp.toPx()
        val grupArasi = 16.dp.toPx()
        val boy = 24.dp.toPx()
        val titrek = 1.dp.toPx()
        val rnd = Random(4_211)
        fun t() = (rnd.nextFloat() * 2f - 1f) * titrek
        var x = 2.dp.toPx()
        var grupBasi = x
        val ust = (size.height - boy) / 2f
        for (i in 0 until n) {
            val sira = i % 5
            if (sira == 4) {
                drawLine(r.murekkep, Offset(grupBasi - ara * 0.6f + t(), ust + boy * 0.78f + t()), Offset(x - ara + ara * 0.6f + t(), ust + boy * 0.22f + t()), kalem, StrokeCap.Round)
                x += grupArasi - ara
                grupBasi = x
                continue
            }
            if (x > size.width - kalem) break
            drawLine(r.murekkep, Offset(x + t(), ust + t()), Offset(x + t(), ust + boy + t()), kalem, StrokeCap.Round)
            x += ara
        }
    }
}

/**
 * İzin notu (§6 "İzin yok"): Kalam "Telefon kullanımına izin verirsen bu halka dolar." + "İzin ver". Bant görseli
 * olmadığından not kâğıdının üst kenarı yırtıktır (defterden koparılmış not); hafif eğik.
 */
@Composable
fun IzinNotu(onIzinVer: () -> Unit, modifier: Modifier = Modifier, metin: String = KulisMetin.IZIN_NOTU) {
    val r = Sahne.kulisRenk
    Column(modifier.fillMaxWidth().padding(horizontal = 4.dp).graphicsLayer { rotationZ = -1.5f }) {
        YirtikKenar(Modifier.fillMaxWidth().height(30.dp), zemin = r.kagitKart, doku = 0.5f)
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(3.dp, androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp), ambientColor = r.golge, spotColor = r.golge)
                .kagitDokusu(zemin = r.kagitKart, doku = 0.5f)
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        ) {
            Metin(metin, stil = Sahne.kulisYazi.elNotu, renk = r.murekkep)
            Spacer(Modifier.height(12.dp))
            KulisDugmesi(KulisMetin.IZIN_VER, onIzinVer, birincil = false)
        }
    }
}

/** Kenar notu (§5.3): sağa yaslı Kalam, mavi ya da kırmızı kalem, −2° eğik. */
@Composable
internal fun KenarNotuYazisi(not: KenarNotu, modifier: Modifier = Modifier) {
    val r = Sahne.kulisRenk
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Metin(
            not.metin,
            Modifier.graphicsLayer { rotationZ = -2f }.padding(end = 4.dp),
            stil = Sahne.kulisYazi.elNotu.copy(textAlign = TextAlign.End),
            renk = if (not.plan) r.maviKalem else r.kirmiziKalem,
        )
    }
}
