package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.R
import dev.eren.ajanda.ekran.sahne.bilesen.YuvarlakDugme
import dev.eren.ajanda.ekran.sahne.bilesen.defterSatiri
import dev.eren.ajanda.ekran.sahne.bilesen.kagitDokusu
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.Simge
import dev.eren.ajanda.ekran.sahne.tema.Simgeler

/**
 * Ayarlar yer tutucusu: başlık ve satırlar. "Açık kaynak lisansları" APK'ya giren bütün açık kaynak
 * bileşenlerin listesini ve lisans metinlerini gösterir ([LISANS_METINLERI]; Play Store için lisansların
 * uygulamada görünmesi; SAHNE.md / LISANSLAR.md).
 *
 * Defter (DEFTER.md §6.15, künye sayfası): sayfa kâğıdı + doku; satırlar zeminsiz **çizgili sayfa** satırı (64 dp en az,
 * altında 1 px `cizgi`), ad `satirAd` `murekkep`, açıklama `kursun`; lisans metni `kucuk` `kursun`.
 */
@Composable
fun AyarlarYerTutucu(onKapat: () -> Unit, modifier: Modifier = Modifier) {
    var lisans by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val metinler = remember(lisans) {
        if (!lisans) emptyList()
        else LISANS_METINLERI.map { id -> context.resources.openRawResource(id).bufferedReader().use { it.readText() } }
    }
    Box(modifier.fillMaxSize().kagitDokusu()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(sayfaPayi(ust = 76.dp, alt = 40.dp)),
        ) {
            Metin(
                "Ayarlar", stil = Sahne.yazi.ayrintiBasligi, renk = Sahne.defter.murekkep,
                modifier = Modifier.padding(start = 2.dp, bottom = 14.dp).semantics { heading() },
            )
            AyarSatiri("Eşleştirme", "Bilgisayarla bağlantı", onClick = {})
            AyarSatiri("Bildirimler", "Hatırlatmalar ve izinler", onClick = {})
            AyarSatiri("Açık kaynak lisansları", "Kullanılan kitaplıklar ve yazı tipleri", onClick = { lisans = !lisans })
            for (metin in metinler) {
                Metin(metin, stil = Sahne.yazi.kucuk, renk = Sahne.defter.kursun, modifier = Modifier.padding(horizontal = 2.dp, vertical = 8.dp))
            }
        }
        YuvarlakDugme(
            Simgeler.Geri, aciklama = "Geri", onClick = onKapat,
            modifier = Modifier.padding(koseDugmesiPayi(sag = false)),
        )
    }
}

/**
 * Lisans ekranının metinleri, sırayla: bileşen listesi (hangi bileşen hangi lisansla), sonra lisans metinleri.
 * Liste APK'nın bağımlılık ağaçlarından üretildi (Gradle releaseRuntimeClasspath, Rust çekirdeği için
 * `cargo tree -e normal,no-proc-macro`); bağımlılık eklenince ya da sürüm değişince yeniden üretilmeli.
 */
internal val LISANS_METINLERI = listOf(
    R.raw.acik_kaynak_bilesenleri,
    R.raw.lisans_apache_2_0,
    R.raw.lisans_mpl_2_0,
    R.raw.lisans_mit_zlib,
    R.raw.ofl_besley,
    R.raw.ofl_ysabeau_office,
    R.raw.ofl_kalam,
)

/**
 * Üst köşedeki yuvarlak düğmenin payı: yanda sayfa içeriğiyle aynı hizada (kenar payı ya da güvenli alan,
 * hangisi büyükse; yatay çentikte düğme çentiğin altında kalmaz), üstte güvenli alanın 12 dp altında.
 */
@Composable
private fun koseDugmesiPayi(sag: Boolean): PaddingValues {
    val pay = sayfaPayi(ust = 12.dp, alt = 0.dp)
    val yon = LocalLayoutDirection.current
    return if (sag) {
        PaddingValues(end = pay.calculateEndPadding(yon), top = pay.calculateTopPadding())
    } else {
        PaddingValues(start = pay.calculateStartPadding(yon), top = pay.calculateTopPadding())
    }
}

@Composable
private fun AyarSatiri(ad: String, aciklama: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .defterSatiri(solBosluk = 0.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Metin(ad, stil = Sahne.yazi.satirAd, renk = Sahne.defter.murekkep)
            Metin(aciklama, stil = Sahne.yazi.etiket, renk = Sahne.defter.kursun)
        }
        Simge(Simgeler.Ileri, aciklama = null, modifier = Modifier.padding(start = 8.dp).height(20.dp), renk = Sahne.defter.kursun)
    }
}

