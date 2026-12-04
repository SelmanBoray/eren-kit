package dev.eren.ajanda.ekran.sahne.ezber

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.eren.ajanda.ekran.sahne.kagit.Centik
import dev.eren.ajanda.ekran.sahne.kagit.defterSatiri
import dev.eren.ajanda.ekran.sahne.kagit.ElTiki
import dev.eren.ajanda.ekran.sahne.kagit.MetinBaglantisi
import dev.eren.ajanda.ekran.sahne.kagit.rememberKalemIzi
import dev.eren.ajanda.ekran.sahne.kulis.kaynak.EkranGoruntusuKapali
import dev.eren.ajanda.ekran.sahne.tema.defter
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ezber.Isaret
import dev.eren.ajanda.ezber.Madde
import dev.eren.ajanda.ezber.MaddeHali

/**
 * Sayfanın eylemleri (denetleyici uygular; önizleme ve görüntü testleri boşunu verir). Hepsi ana iş parçacığından
 * çağrılır ve hemen döner.
 */
interface EzberEylemleri {
    fun dogru(m: Madde) {}
    fun yanlis(m: Madde) {}
    fun duzeltAc(m: Madde) {}
    fun unutIste(m: Madde) {}
    fun grubuGizle(g: dev.eren.ajanda.ezber.MaddeGrubu) {}
    fun gizlileriGeriGetir() {}
    fun silIste() {}
    fun yenidenDene() {}

    companion object {
        val BOS: EzberEylemleri = object : EzberEylemleri {}
    }
}

/** Madde satırının test etiketi. */
fun maddeEtiketi(anahtar: String) = "ezber_madde:$anahtar"

/**
 * Madde satırı (EZBER.md §8.5): defterin çizgili satırı. Cümle Ysabeau `govde` `murekkep` (soluyan ve eski madde
 * `kursun`), altında `kucuk` `kursun` motorun alt satırı. Solda 16 dp'lik tik yeri: "Doğru" denince tik `yazilis` ile
 * çizilir, kaldırılınca silinir (satır kaymaz). Dokununca açılır: dayanağın çetelesi ve dört eylem metin bağlantısı.
 *
 * TalkBack: satır tek düğüm (cümle ve alt satır); "Doğru" işaretliyse durum "doğru dedin" (tikin renk dışı karşılığı);
 * eylemler açmadan da özel eylem olarak erişilir.
 *
 * Hassas madde (arama sözcüğü; [Madde.ortuluCumle]) Kulis'in arama listesiyle aynı düzende çizilir: sözcüksüz cümle,
 * altında "Sözcüğü göster". Açık hâl kaydedilmez; satır yeniden kurulunca ve uygulama arka plana geçince kapanır;
 * açıkken pencere ekran görüntüsüne ve son uygulamalar önizlemesine kapalıdır (`FLAG_SECURE`). Satırın etiketi ve
 * açık satır kimliği anahtarın özetidir ([Madde.satirKimligi]).
 */
@Composable
internal fun MaddeSatiri(
    m: Madde,
    acik: Boolean,
    onAcKapa: () -> Unit,
    eylemler: EzberEylemleri,
    modifier: Modifier = Modifier,
) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    val hareket = Sahne.hareket
    val soluk = m.hal != MaddeHali.TAZE
    val dogru = m.isaret == Isaret.DOGRU
    val iz = rememberKalemIzi(cizili = dogru, yazilis = true)
    val eylemListesi = eylemleri(m, eylemler)
    val ortulu = m.ortuluCumle
    val sozcukHali = remember(m.satirKimligi, m.cumle) { mutableStateOf(false) }
    var sozcukAcik by sozcukHali
    if (ortulu != null) {
        val yasam = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(yasam, sozcukHali) {
            val gozcu = LifecycleEventObserver { _, olay -> if (olay == Lifecycle.Event.ON_STOP) sozcukHali.value = false }
            yasam.addObserver(gozcu)
            onDispose { yasam.removeObserver(gozcu) }
        }
        if (sozcukAcik) EkranGoruntusuKapali()
    }
    Column(
        modifier
            .fillMaxWidth()
            .defterSatiri(0.dp)
            .animateContentSize(hareket.yumusak(260))
            .testTag(maddeEtiketi(m.satirKimligi)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sahne.olcu.dokunma)
                .clickable(onClickLabel = if (acik) EzberMetni.AYRINTIYI_KAPAT else EzberMetni.AYRINTIYI_AC, onClick = onAcKapa)
                .semantics(mergeDescendants = true) {
                    if (dogru) stateDescription = EzberMetni.DOGRU_DEDIN
                    customActions = eylemListesi.map { (ad, f) -> CustomAccessibilityAction(ad) { f(); true } }
                }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Tikin el çizimi tohumdan türer: hassas maddede tohum sözcük olsaydı gizli satırın görüntüsü sözcüğe bağlı olurdu.
            ElTiki(r.murekkep, Modifier.padding(top = 3.dp), boyut = 16.dp, kalinlik = 2.2.dp, iz = iz, tohum = if (m.tur.hassas) m.tur.kod else m.anahtar)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Metin(if (ortulu != null && !sozcukAcik) ortulu else m.cumle, stil = y.govde, renk = if (soluk) r.kursun else r.murekkep)
                Spacer(Modifier.height(4.dp))
                Metin(m.altSatir, stil = y.kucuk, renk = r.kursun)
            }
        }
        if (ortulu != null) {
            MetinBaglantisi(
                if (sozcukAcik) EzberMetni.SOZCUGU_GIZLE else EzberMetni.SOZCUGU_GOSTER,
                onClick = { sozcukAcik = !sozcukAcik },
                modifier = Modifier.padding(start = 24.dp, bottom = 8.dp).testTag(sozcukEtiketi(m.satirKimligi)),
            )
        }
        if (acik) Ayrinti(m, eylemListesi)
    }
}

/** Hassas maddenin "Sözcüğü göster" bağlantısının test etiketi ([Madde.satirKimligi] ile). */
fun sozcukEtiketi(satir: String) = "ezber_sozcuk:$satir"

/** Açık maddenin altı: çetele (değişimde yok), düzeltilmiş adın notu ve eylemler (dar ekranda alt satıra kayar). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Ayrinti(m: Madde, eylemListesi: List<Pair<String, () -> Unit>>) {
    val r = Sahne.defter
    val y = Sahne.kulisYazi
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, bottom = 8.dp)) {
        if (m.cetele.isNotEmpty()) {
            CeteleSatiri(m)
            Spacer(Modifier.height(8.dp))
        }
        if (m.isaret == Isaret.DUZELTILDI) {
            Metin(EzberMetni.ADINI_SEN_VERDIN, stil = y.kucuk, renk = r.kursun)
            Spacer(Modifier.height(4.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((ad, f) in eylemListesi) {
                MetinBaglantisi(ad, onClick = f, modifier = Modifier.testTag(eylemEtiketi(m.satirKimligi, ad)))
            }
        }
    }
}

/** Eylem bağlantısının test etiketi. */
fun eylemEtiketi(anahtar: String, eylem: String) = "ezber_eylem:$anahtar:$eylem"

/**
 * Dayanağın çetelesi (EZBER.md §8.5): gözlenen her birim (hafta ya da gün) için bir çentik, eskiden yeniye; tutanlar
 * mürekkep, tutmayanlar `oluk`. Ekran okuyucu motorun kanıt satırını okur.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CeteleSatiri(m: Madde) {
    val r = Sahne.defter
    FlowRow(
        Modifier
            .padding(vertical = 4.dp)
            .clearAndSetSemantics { contentDescription = EzberMetni.cetele(m.dayanakMetni) },
        horizontalArrangement = Arrangement.spacedBy(if (m.cetele.size > 14) 5.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (tuttu in m.cetele) Centik(if (tuttu) r.murekkep else r.oluk, kalinlik = 2.dp, boy = 14.dp)
    }
}

/** Maddenin eylemleri, sırasıyla: "Doğru" (ya da kaldırması), "Yanlış", "Düzelt" (adlı türde), "Unut". */
private fun eylemleri(m: Madde, e: EzberEylemleri): List<Pair<String, () -> Unit>> = buildList {
    add((if (m.isaret == Isaret.DOGRU) EzberMetni.DOGRUYU_KALDIR else EzberMetni.DOGRU) to { e.dogru(m) })
    add(EzberMetni.YANLIS to { e.yanlis(m) })
    if (m.tur.duzeltilebilir) add(EzberMetni.DUZELT to { e.duzeltAc(m) })
    add(EzberMetni.UNUT to { e.unutIste(m) })
}
