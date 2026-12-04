package dev.eren.ajanda.ekran.sahne.ezber

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.bilesen.TostDurumu
import dev.eren.ajanda.ekran.sahne.kagit.BosMetni
import dev.eren.ajanda.ekran.sahne.kagit.HataNotu
import dev.eren.ajanda.ekran.sahne.kagit.IkincilDugme
import dev.eren.ajanda.ekran.sahne.kagit.kagitDokusu
import dev.eren.ajanda.ekran.sahne.kagit.KagitEtkilesimi
import dev.eren.ajanda.ekran.sahne.kagit.KagitKart
import dev.eren.ajanda.ekran.sahne.kagit.KagitKose
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kagit.NotKagidi
import dev.eren.ajanda.ekran.sahne.kagit.TostAlani
import dev.eren.ajanda.ekran.sahne.kagit.YirtikKenar
import dev.eren.ajanda.ekran.sahne.kagit.YukleniyorIskeleti
import dev.eren.ajanda.ekran.sahne.kagit.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.kulis.Cetele
import dev.eren.ajanda.ekran.sahne.kulis.Gravur
import dev.eren.ajanda.ekran.sahne.kulis.KaynakHali
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumBasligi
import dev.eren.ajanda.ekran.sahne.kulis.KulisGorselleri
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynaklari
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import dev.eren.ajanda.ezber.EzberDurumu
import dev.eren.ajanda.ezber.EzberOgrenme
import dev.eren.ajanda.ezber.Madde
import dev.eren.ajanda.ezber.MaddeGrubu
import java.time.Instant
import java.time.ZonedDateTime

/**
 * Sonraki dilimlerin bölüm yuvaları (EZBER.md §8.2). Her biri `null` iken o bölüm yoktur: boş başlık da yer de yok.
 * Bölüm kendi başlığını çizer; iskelet aralarına 40 dp koyar.
 * - [fisler] (§8.3, Z5/Z9): "Ekle / Değil" fişleri, başın hemen altında.
 * - [sonEklenenler] (§8.4, Z7): kendiliğinden eklenen planlar ve ölçüm satırı.
 * - [erenNotlari] (§8.6, Z12): Öğrendiklerim'den sonra, Eskiler'den önce.
 * - [ayarlar] (§8.2.7, Z7/Z12): "Otomatik ekleme" ve "Eren de okusun" satırları; "Kaynaklar" ile "Ezberi sil" arasında.
 */
@Immutable
data class EzberSayfaYuvalari(
    val fisler: (@Composable () -> Unit)? = null,
    val sonEklenenler: (@Composable () -> Unit)? = null,
    val erenNotlari: (@Composable () -> Unit)? = null,
    val ayarlar: (@Composable ColumnScope.() -> Unit)? = null,
)

/** Sayfanın kaydırılan sütununun test etiketi. */
const val EZBER_SAYFASI = "ezber_sayfasi"
const val EZBERI_SIL_ETIKETI = "ezber_sil"

/** Bir grupta açılmadan görünen en çok madde (EZBER.md §8.2). */
const val GRUPTA_EN_COK = 5

/**
 * Ezber sayfası (EZBER.md §8.2), durumsuz çizim: Kulis'in geriye bakan kâğıdı. Sıra: üst satır ("Kulis'e dön"), yırtık
 * kenarlı suflör gravürü, başlık ve sayfanın sözü, son hesabın anı; fişler; son eklenenler; Öğrendiklerim (ya da
 * öğreniyor, kaynaksız, boş, hesaplanıyor, hata); Eren'in notları; Eskiler (katlı); gizli bölümler; ezberin ayarları
 * ve en altta "Ezberi sil" (hata durumunda da erişilir).
 *
 * @param kaynaklar Kulis'in kaynakları; ajanda dışında hiçbiri açık değilse ve madde yoksa "Kaynaksız" notu çizilir.
 *   `null`: bilinmiyor (not çizilmez).
 * @param onKaynaklar Kulis'in kaynaklar bölümüne götürür; `null`: bağlantı yok.
 */
@Composable
fun EzberSayfasi(
    hal: EzberSayfaHali,
    simdi: ZonedDateTime,
    onKapat: () -> Unit,
    modifier: Modifier = Modifier,
    eylemler: EzberEylemleri = EzberEylemleri.BOS,
    kaynaklar: KulisKaynaklari? = null,
    silindi: Boolean = false,
    onKaynaklar: (() -> Unit)? = null,
    tost: TostDurumu? = null,
    yuvalar: EzberSayfaYuvalari = EzberSayfaYuvalari(),
    kaydirma: ScrollState = rememberScrollState(),
) {
    val alt = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Kâğıdın dokunma izi (Sahne'ninki değil): Kulis'in dışında çizildiğinde de sayfa kaydedildiği gibi basılır.
    KagitEtkilesimi { Box(modifier.fillMaxSize().kagitDokusu()) {
        Column(
            Modifier
                .fillMaxSize()
                .testTag(EZBER_SAYFASI)
                .verticalScroll(kaydirma),
        ) {
            Spacer(Modifier.height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding()))
            Box(Modifier.fillMaxWidth().height(56.dp)) {
                YuvarlakDugme(
                    Simgeler.Asagi,
                    aciklama = EzberMetni.KULISE_DON,
                    onClick = onKapat,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    boyut = 48.dp,
                )
            }
            KapakGravuru()
            Column(Modifier.padding(horizontal = KENAR)) {
                Bas(hal, simdi, eylemler)
                val hazir = hal as? EzberSayfaHali.Hazir
                yuvalar.fisler?.let { Bolum { it() } }
                yuvalar.sonEklenenler?.let { Bolum { it() } }
                Bolum { Ogrendiklerim(hal, eylemler, kaynaklar, silindi, onKaynaklar) }
                yuvalar.erenNotlari?.let { Bolum { it() } }
                hazir?.durum?.let { d ->
                    if (d.eskiler.isNotEmpty()) Bolum { Eskiler(d.eskiler, eylemler) }
                    if (d.gizliTurler.isNotEmpty()) Bolum { GizliSatiri(d, eylemler) }
                }
                Bolum { Ayarlar(eylemler, onKaynaklar, yuvalar) }
            }
            Spacer(Modifier.height(alt + 96.dp))
        }
        if (tost != null) {
            TostAlani(
                tost,
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = alt + 16.dp),
            )
        }
    } }
}

private val KENAR = 20.dp
private val BOLUM_ARASI = 40.dp

@Composable
private fun Bolum(icerik: @Composable () -> Unit) {
    Spacer(Modifier.height(BOLUM_ARASI))
    icerik()
}

/**
 * Baş gravürü: suflör kutusu (K2), kâğıttan koparılmış bir pencere gibi üstü ve altı yırtık. Dekoratif. Kulis'in
 * kapağı gibi durum çubuğunun altına girmez (durum çubuğu kâğıdın üstünde kalır, simgeleri temaya göre okunur).
 */
@Composable
private fun KapakGravuru() {
    val buyuk = LocalDensity.current.fontScale >= 1.5f
    Box(Modifier.fillMaxWidth().height(if (buyuk) 140.dp else 184.dp)) {
        Gravur(KulisGorselleri.SUFLER, Modifier.fillMaxSize(), alignment = BiasAlignment(-0.55f, 0.62f))
        YirtikKenar(Modifier.fillMaxWidth().height(28.dp).align(Alignment.TopCenter).graphicsLayer { rotationZ = 180f })
        YirtikKenar(Modifier.fillMaxWidth().height(36.dp).align(Alignment.BottomCenter))
    }
}

/** Başlık (`kulisBolum`), sayfanın sözü (`govde` `kursun`) ve son hesabın anı ya da hesabın sürdüğü. */
@Composable
private fun Bas(hal: EzberSayfaHali, simdi: ZonedDateTime, eylemler: EzberEylemleri) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Spacer(Modifier.height(8.dp))
    Metin(EzberMetni.BASLIK, Modifier.fillMaxWidth().semantics { heading() }, stil = y.kulisBolum, renk = r.murekkep)
    Spacer(Modifier.height(6.dp))
    Metin(EzberMetni.SAYFA_CUMLESI, stil = y.govde, renk = r.kursun)
    val h = hal as? EzberSayfaHali.Hazir ?: return
    val satir = when {
        h.hesaplaniyor -> EzberMetni.HESAPLANIYOR
        h.durum.hesapMs != null -> EzberMetni.sonHesap(Instant.ofEpochMilli(h.durum.hesapMs).atZone(simdi.zone), simdi)
        else -> null
    }
    if (satir != null) {
        Spacer(Modifier.height(6.dp))
        Metin(satir, stil = y.kucuk, renk = r.kursun)
    }
    // Eldeki gösteriliyor ama son hesap denemesi olmadı: yerinde kısa not ve yeniden dene.
    if (h.hesapHatasi && h.durum.hesapMs != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Metin(EzberMetni.HESAPLANAMADI, stil = y.kucuk, renk = r.kursun)
            Spacer(Modifier.width(4.dp))
            MetinBaglantisi(EzberMetni.YENIDEN_DENE, onClick = eylemler::yenidenDene)
        }
    }
}

/** Öğrendiklerim ya da yerine durumun notu (EZBER.md §8.8). */
@Composable
private fun Ogrendiklerim(
    hal: EzberSayfaHali,
    eylemler: EzberEylemleri,
    kaynaklar: KulisKaynaklari?,
    silindi: Boolean,
    onKaynaklar: (() -> Unit)?,
) {
    when (hal) {
        EzberSayfaHali.Okunuyor -> Iskelet()
        EzberSayfaHali.Hata -> HataNotu(EzberMetni.OKUNAMADI, eylem = EzberMetni.YENIDEN_DENE, onEylem = eylemler::yenidenDene)
        is EzberSayfaHali.Hazir -> {
            val d = hal.durum
            when {
                silindi && d.hesapMs == null -> NotKagidi(egim = -1f) {
                    Metin(EzberMetni.SILINDI, stil = Sahne.kulisYazi.elNotu, renk = Sahne.defter.murekkep)
                }
                d.hesapMs == null && hal.hesapHatasi -> HataNotu(EzberMetni.HESAPLANAMADI, eylem = EzberMetni.YENIDEN_DENE, onEylem = eylemler::yenidenDene)
                d.hesapMs == null -> Iskelet()
                d.maddeler.isEmpty() && d.eskiler.isEmpty() -> {
                    val o = d.ogreniyor
                    when {
                        o != null -> OgreniyorKarti(o)
                        kaynaksiz(kaynaklar) -> KaynakYokNotu(onKaynaklar)
                        else -> {
                            KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
                            BosMetni(EzberMetni.BOS)
                        }
                    }
                }
                d.maddeler.isNotEmpty() -> MaddeGruplari(d, eylemler)
                // Yalnız eski maddeler var: Öğrendiklerim boş, Eskiler aşağıda.
                else -> {
                    KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
                    BosMetni(EzberMetni.BOS)
                }
            }
        }
    }
}

/** Ajanda dışında açık kaynak yok (telefon kullanımı da çalan medya da açık değil). */
internal fun kaynaksiz(k: KulisKaynaklari?): Boolean =
    k != null && k.kullanim != KaynakHali.ACIK && k.medya != KaynakHali.ACIK

/** Hesaplanıyor (DEFTER.md §6.13): ilk 600 ms boş, sonra kurşun iskelet; dönen çark yok. */
@Composable
private fun Iskelet() {
    Column {
        KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
        YukleniyorIskeleti(kartlar = 3, yukseklik = 72.dp)
    }
}

/** Öğrendiklerim: gruplar motorun sırasıyla (§8.5); her grupta en çok [GRUPTA_EN_COK], fazlası "Tümü". */
@Composable
private fun MaddeGruplari(d: EzberDurumu, eylemler: EzberEylemleri) {
    var acik by rememberSaveable { mutableStateOf<String?>(null) }
    var tumu by rememberSaveable { mutableStateOf(listOf<String>()) }
    val hareket = Sahne.hareket
    Column(Modifier.animateContentSize(hareket.yumusak(320))) {
        KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
        var ilk = true
        for (g in MaddeGrubu.entries) {
            val maddeler = d.grup(g)
            if (maddeler.isEmpty()) continue
            if (!ilk) Spacer(Modifier.height(20.dp))
            ilk = false
            GrupBasligi(g, onGizle = { eylemler.grubuGizle(g) })
            val hepsi = g.name in tumu
            val gorunen = if (hepsi) maddeler else maddeler.take(GRUPTA_EN_COK)
            for (m in gorunen) {
                MaddeSatiri(m, acik = acik == m.satirKimligi, onAcKapa = { acik = if (acik == m.satirKimligi) null else m.satirKimligi }, eylemler = eylemler)
            }
            if (maddeler.size > GRUPTA_EN_COK) {
                MetinBaglantisi(
                    if (hepsi) EzberMetni.DAHA_AZ else EzberMetni.tumu(maddeler.size),
                    onClick = { tumu = if (hepsi) tumu - g.name else tumu + g.name },
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/** Grup başlığı (`etiket` 600 `kursun`, DEFTER.md §4.3) ve sağında "Gizle" (EZBER.md §2.5 "Bu tür maddeyi gösterme"). */
@Composable
private fun GrupBasligi(g: MaddeGrubu, onGizle: () -> Unit) {
    val r = Sahne.defter
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Metin(
            g.ad,
            Modifier.weight(1f).semantics { heading() },
            stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
            renk = r.kursun,
        )
        MetinBaglantisi(EzberMetni.GIZLE, onClick = onGizle, renk = r.kursun, modifier = Modifier.semantics { contentDescription = EzberMetni.gizle(g) }.testTag(gizleEtiketi(g)))
    }
}

fun gizleEtiketi(g: MaddeGrubu) = "ezber_gizle:${g.name}"
const val ESKILER_ETIKETI = "ezber_eskiler"

/** "Eskiler ({n})": katlı satır; açılınca eski maddeler (soluk), aynı eylemlerle. */
@Composable
private fun Eskiler(eskiler: List<Madde>, eylemler: EzberEylemleri) {
    var acikMi by rememberSaveable { mutableStateOf(false) }
    var acik by rememberSaveable { mutableStateOf<String?>(null) }
    val r = Sahne.defter
    Column(Modifier.animateContentSize(Sahne.hareket.yumusak(320))) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sahne.olcu.dokunma)
                .clip(KagitKose)
                .clickable(role = Role.Button, onClick = { acikMi = !acikMi })
                .semantics { stateDescription = if (acikMi) "açık" else "kapalı" }
                .testTag(ESKILER_ETIKETI),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Metin(EzberMetni.eskiler(eskiler.size), Modifier.weight(1f), stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = r.kursun)
            androidx.compose.foundation.Image(
                Simgeler.Asagi,
                contentDescription = null,
                modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = if (acikMi) 180f else 0f },
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(r.kursun),
            )
        }
        if (acikMi) {
            for (m in eskiler) {
                MaddeSatiri(m, acik = acik == m.satirKimligi, onAcKapa = { acik = if (acik == m.satirKimligi) null else m.satirKimligi }, eylemler = eylemler)
            }
        }
    }
}

/** Gizlenen bölümler oldukça kalıcı satır: gizleme her zaman geri alınabilir. */
@Composable
private fun GizliSatiri(d: EzberDurumu, eylemler: EzberEylemleri) {
    val n = d.gizliTurler.map { it.grup }.distinct().size
    Row(verticalAlignment = Alignment.CenterVertically) {
        Metin(EzberMetni.gizliBolumler(n), stil = Sahne.kulisYazi.kucuk, renk = Sahne.defter.kursun)
        Spacer(Modifier.width(4.dp))
        MetinBaglantisi(EzberMetni.GERI_GETIR, onClick = eylemler::gizlileriGeriGetir)
    }
}

/** Ezberin ayarları (EZBER.md §8.2.7): "Kaynaklar", sonraki dilimlerin satırları, en altta "Ezberi sil". */
@Composable
private fun Ayarlar(eylemler: EzberEylemleri, onKaynaklar: (() -> Unit)?, yuvalar: EzberSayfaYuvalari) {
    val r = Sahne.defter
    Column(Modifier.fillMaxWidth()) {
        Metin(EzberMetni.AYARLAR, Modifier.semantics { heading() }, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = r.kursun)
        Spacer(Modifier.height(4.dp))
        if (onKaynaklar != null) MetinBaglantisi(EzberMetni.KAYNAKLAR, onClick = onKaynaklar)
        yuvalar.ayarlar?.invoke(this)
        Spacer(Modifier.height(8.dp))
        MetinBaglantisi(EzberMetni.EZBERI_SIL, onClick = eylemler::silIste, renk = r.kirmiziKalem, modifier = Modifier.testTag(EZBERI_SIL_ETIKETI))
    }
}

/**
 * Öğreniyor (EZBER.md §8.8): Kulis'in öğreniyor kartının dili: kâğıt kartta suflör gravürü, Kalam "Suflör ezberliyor.",
 * kalan gün ve çetele. Yazı ölçeği ≥ 1.3'te gravür üstte.
 */
@Composable
private fun OgreniyorKarti(o: EzberOgrenme) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val buyuk = LocalDensity.current.fontScale >= 1.3f
    Column(Modifier.fillMaxWidth()) {
        KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
        val gravur = @Composable {
            KagitKart(Modifier.size(120.dp, 150.dp), egim = -1.5f) {
                Gravur(KulisGorselleri.SUFLER, Modifier.fillMaxSize().padding(6.dp), alignment = BiasAlignment(-0.6f, 0.6f))
            }
        }
        val yazi = @Composable { m: Modifier ->
            Column(m) {
                Metin(EzberMetni.SUFLOR_EZBERLIYOR, stil = y.elNotu, renk = r.murekkep)
                Spacer(Modifier.height(6.dp))
                Metin(EzberMetni.ogreniyor(o.kalanGun), stil = y.govde, renk = r.kursun)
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
        if (o.eldekiGun > 0) {
            Spacer(Modifier.height(18.dp))
            Cetele(o.eldekiGun, Modifier.fillMaxWidth())
        }
    }
}

/** Kaynaksız (EZBER.md §8.8): yırtık not kâğıdı, Kalam söz ve "Kaynaklar". */
@Composable
private fun KaynakYokNotu(onKaynaklar: (() -> Unit)?) {
    Column {
        KulisBolumBasligi(EzberMetni.OGRENDIKLERIM)
        NotKagidi(egim = -1.5f) {
            Metin(EzberMetni.KAYNAK_YOK, stil = Sahne.kulisYazi.elNotu, renk = Sahne.defter.murekkep)
            if (onKaynaklar != null) {
                Spacer(Modifier.height(12.dp))
                IkincilDugme(EzberMetni.KAYNAKLAR, onClick = onKaynaklar, renk = Sahne.defter.murekkep)
            }
        }
    }
}
