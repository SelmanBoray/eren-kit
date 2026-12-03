package dev.eren.ajanda.ekran.sahne.ekranlar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.DurumGostergesi
import dev.eren.ajanda.ekran.RetListesi
import androidx.compose.foundation.layout.fillMaxWidth
import dev.eren.ajanda.ekran.sahne.bilesen.BirincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.IkincilDugme
import dev.eren.ajanda.ekran.sahne.bilesen.SahnePenceresi
import dev.eren.ajanda.ekran.sahne.bilesen.defterSatiri
import dev.eren.ajanda.ekran.sahne.bilesen.solKalemCizgisi
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import java.util.Locale

/**
 * Durum penceresi (PC göstergesine ya da bir şeride dokununca): eski ana ekranın bağlantı penceresi,
 * "Hatırlatma durumu" penceresi ve "Gönderilemeyenler" görünümü tek yerde. Her sorunun yanında çözüm düğmesi.
 *
 * Defter (DEFTER.md §6.14): pencere kâğıdı ([SahnePenceresi]); yazılar `murekkep`, açıklamalar `kursun`; düğmeler
 * 40 dp ikincil (çerçeveli) ve birincil ("Kapat", "At"). Hatırlatmayı engelleyen sorun ve her gönderilemeyen satırı
 * başında 3 dp `kirmiziKalem` dikey çizgiyle (sapma) yazılır; anlam metindedir. Gönderilemeyenler çizgili sayfadır.
 */
@Composable
internal fun BugunDurumPenceresi(model: BugunModeli, depo: BugunDeposu?, eylemler: BugunEylemleri, onKapat: () -> Unit) {
    val d = model.durum
    val g = d.gosterge
    var atilacak by rememberSaveable { mutableStateOf<String?>(null) }
    SahnePenceresi(
        baslik = "Eren servisi bağlantısı: ${g.kisa}",
        onKapat = onKapat,
        dugmeler = {
            IkincilDugme(
                if (g.eylem == DurumGostergesi.Eylem.ESLESTIR) "Eşleştir" else "Eşleştirme",
                onClick = { onKapat(); eylemler.eslestir() },
                renk = Sahne.defter.murekkep, boy = DUGME_BOYU,
            )
            BirincilDugme("Kapat", onClick = onKapat, boy = DUGME_BOYU)
        },
    ) {
        Metin(g.ayrinti, stil = Sahne.yazi.govde, renk = Sahne.defter.kursun)

        AltBaslik("Hatırlatmalar")
        if (d.hatirlatma.isEmpty()) {
            Metin(
                "Hatırlatmaları engelleyen bir sorun görünmüyor. Hatırlatmalar Eren servisi kapalıyken de bu telefonda çalar.",
                stil = Sahne.yazi.govde, renk = Sahne.defter.kursun,
            )
        }
        for (u in d.hatirlatma) {
            val kalem = Sahne.defter.kirmiziKalem
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (u.engel) Modifier.solKalemCizgisi(kalem).padding(start = SATIR_PAYI) else Modifier),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Metin(
                    u.baslik, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold),
                    renk = if (u.engel) kalem else Sahne.defter.murekkep,
                )
                Metin(u.aciklama, stil = Sahne.yazi.govde, renk = Sahne.defter.kursun)
                IkincilDugme(u.dugme, onClick = { onKapat(); eylemler.hatirlatmaCoz(u) }, renk = Sahne.defter.murekkep, boy = DUGME_BOYU)
            }
        }

        if (d.retler.isNotEmpty()) {
            AltBaslik("Gönderilemeyenler")
            Metin(
                "Eren servisi bu değişiklikleri kalıcı olarak reddetti. Düzeltip yeniden ekleyebilir ya da atabilirsin.",
                stil = Sahne.yazi.govde, renk = Sahne.defter.kursun,
            )
            for (r in d.retler) RetSatiri(r, onDuzelt = { onKapat(); eylemler.retDuzelt(r.islemId) }, onAt = { atilacak = r.islemId })
        }
    }

    val at = atilacak
    val r = d.retler.firstOrNull { it.islemId == at }
    if (r != null) {
        SahnePenceresi(
            baslik = "Değişiklik atılsın mı?",
            onKapat = { atilacak = null },
            dugmeler = {
                IkincilDugme("Vazgeç", onClick = { atilacak = null }, renk = Sahne.defter.murekkep, boy = DUGME_BOYU)
                BirincilDugme("At", onClick = { atilacak = null; depo?.retAt(r.islemId) }, boy = DUGME_BOYU)
            },
        ) {
            Metin(
                "“${r.baslik}” için gönderilemeyen ${r.islemMetni.lowercase(Locale.forLanguageTag("tr"))} kalıcı olarak atılır.",
                stil = Sahne.yazi.govde, renk = Sahne.defter.murekkep,
            )
        }
    }
}

/** Penceredeki düğmelerin görünür boyu (dokunma alanı yine 48 dp). */
private val DUGME_BOYU = 40.dp

/** Başında kalem çizgisi olan satırın sol payı ([solKalemCizgisi] en az 16 dp ister). */
private val SATIR_PAYI = 22.dp

@Composable
private fun AltBaslik(s: String) {
    Metin(
        s, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = Sahne.defter.murekkep,
        modifier = Modifier.padding(top = 10.dp).semantics { heading() },
    )
}

/** Gönderilemeyen değişiklik: çizgili sayfa satırı, başında 3 dp `kirmiziKalem` dikey çizgi (DEFTER.md §6.14). */
@Composable
private fun RetSatiri(r: RetListesi.RetSatiri, onDuzelt: () -> Unit, onAt: () -> Unit) {
    val d = Sahne.defter
    Column(
        Modifier
            .fillMaxWidth()
            .defterSatiri(solBosluk = 0.dp)
            .solKalemCizgisi(d.kirmiziKalem)
            .padding(start = SATIR_PAYI, top = 6.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Metin(r.baslik, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = d.murekkep)
        Metin("${r.islemMetni} gönderilemedi · ${r.zaman}", stil = Sahne.yazi.kucuk, renk = d.kursun)
        Metin(r.neden, stil = Sahne.yazi.govde, renk = d.kursun)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (r.duzeltilebilir) IkincilDugme("Düzelt", onClick = onDuzelt, renk = d.murekkep, boy = DUGME_BOYU)
            IkincilDugme("At", onClick = onAt, renk = d.murekkep, boy = DUGME_BOYU)
        }
    }
}
