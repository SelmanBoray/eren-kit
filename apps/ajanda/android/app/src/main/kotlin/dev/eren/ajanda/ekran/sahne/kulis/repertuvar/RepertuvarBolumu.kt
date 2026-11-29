package dev.eren.ajanda.ekran.sahne.kulis.repertuvar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.eren.ajanda.ekran.sahne.kulis.KulisBolumu
import dev.eren.ajanda.ekran.sahne.kulis.KulisKose
import dev.eren.ajanda.ekran.sahne.kulis.KulisMetin
import dev.eren.ajanda.ekran.sahne.kulis.KulisYuvaBaglami
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarBoslugu
import dev.eren.ajanda.ekran.sahne.kulis.RepertuvarSatiri
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.kulisRenk
import dev.eren.ajanda.gozlem.TurkceMetin

/**
 * Repertuvar (KULIS-KAYNAKLAR.md §7.4): günün izlenenleri ve dinlenenleri, Kadro'dan sonra. En çok [EN_COK] satır,
 * fazlası "Hepsini göster (n)". Satır: içeriğin adı (tek satır), altında "{kanal ya da sanatçı} · {uygulama}", sağda
 * süre; aynı içerik gün içinde yinelendiyse tek satır ve "3 kez". Uygulama ad vermiyorsa satır uygulamanın adıyla
 * görünür. Satıra dokununca halka o içeriğin ilk çaldığı ana döner.
 *
 * Gösterecek bir şey yoksa (çalan medya kaynağı çalışmıyor, ad saklama kapalı, o gün baştan sona gözlenmiş ve hiçbir şey
 * çalmamış, ya da gün kaynağın ilk gözleminden önce) bölüm hiçbir şey çizmez. İçerik adları yalnız buradadır: hikâyeye,
 * nota, rekora, afişe taşınmaz.
 *
 * Günün bir kısmında çalan medya gözlenmediyse (dinleyici bağlı değildi; [dev.eren.ajanda.ekran.sahne.kulis.KulisGunu.repertuvarBosluklari])
 * bölümün altında bunu söyleyen bir not durur: liste o aralıkta çalanı içermez, "çalmadı" da demez. Hiç satır yokken de
 * bölüm bu notla görünür.
 */
@Composable
fun RepertuvarBolumu(baglam: KulisYuvaBaglami) {
    val satirlar = baglam.gun.repertuvar
    val not = RepertuvarMetni.boslukNotu(baglam.gun.repertuvarBosluklari, satirlar.isNotEmpty())
    if (satirlar.isEmpty() && not == null) return
    var hepsi by rememberSaveable(baglam.gun.tarih.toEpochDay()) { mutableStateOf(false) }
    Repertuvar(satirlar, hepsi, onHepsi = { hepsi = it }, onSatir = { baglam.anaAtla(it.ilkDk) }, not = not)
}

/** Bölümün çizimi (testler satırları doğrudan verir). [not]: bilinmeyen aralıkların notu ([RepertuvarMetni.boslukNotu]). */
@Composable
internal fun Repertuvar(
    satirlar: List<RepertuvarSatiri>,
    hepsi: Boolean,
    onHepsi: (Boolean) -> Unit,
    onSatir: (RepertuvarSatiri) -> Unit,
    modifier: Modifier = Modifier,
    not: String? = null,
) {
    val r = Sahne.kulisRenk
    val y = Sahne.kulisYazi
    val gorunen = if (hepsi) satirlar else satirlar.take(EN_COK)
    KulisBolumu(KulisMetin.REPERTUVAR, modifier.testTag(REPERTUVAR_ETIKETI)) {
        gorunen.forEachIndexed { i, s ->
            val cizgi = r.kursun.copy(alpha = 0.25f)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(KulisKose)
                    .clickable(role = Role.Button, onClickLabel = RepertuvarMetni.HALKADA_GOSTER) { onSatir(s) }
                    .semantics(mergeDescendants = true) { contentDescription = RepertuvarMetni.erisim(s) }
                    .drawBehind {
                        // Satırlar arasında defter çizgisi (son satırın altında yok).
                        if (i < gorunen.lastIndex) drawLine(cizgi, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                    }
                    .padding(vertical = 6.dp)
                    .testTag(repertuvarSatiriEtiketi(i)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).clearAndSetSemantics { }) {
                    Metin(RepertuvarMetni.ad(s), stil = y.satirAd, renk = r.murekkep, satirSiniri = 1)
                    Metin(RepertuvarMetni.altSatir(s), stil = y.kucuk, renk = r.kursun, satirSiniri = 1)
                }
                Spacer(Modifier.width(12.dp))
                Metin(TurkceMetin.kisaSure(s.dk), Modifier.clearAndSetSemantics { }, stil = y.deger, renk = r.murekkep, satirSiniri = 1)
            }
        }
        if (satirlar.size > EN_COK) {
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(KulisKose)
                    .clickable(role = Role.Button) { onHepsi(!hepsi) }
                    .testTag(REPERTUVAR_HEPSI_ETIKETI),
                contentAlignment = Alignment.CenterStart,
            ) {
                Metin(
                    if (hepsi) RepertuvarMetni.DAHA_AZ else RepertuvarMetni.hepsiniGoster(satirlar.size),
                    stil = y.kucuk.copy(textDecoration = TextDecoration.Underline),
                    renk = r.murekkep,
                )
            }
        }
        not?.let {
            Metin(
                it,
                Modifier.padding(top = if (satirlar.isEmpty()) 0.dp else 8.dp).testTag(REPERTUVAR_NOT_ETIKETI),
                stil = y.kucuk,
                renk = r.kursun,
            )
        }
    }
}

/** Repertuvar metinleri (saf). */
object RepertuvarMetni {
    const val HALKADA_GOSTER = "Halkada göster"
    const val DAHA_AZ = "Daha az göster"

    /** Uygulama içeriğin adını vermediğinde alt satır. */
    const val ADSIZ = "içeriğin adı gelmedi"

    fun hepsiniGoster(n: Int): String = "Hepsini göster ($n)"

    /** Günün geçen kısmının tamamında çalan medya gözlenmedi. */
    const val BUTUN_GUN_BILINMIYOR = "Bu günün çalanları bilinmiyor."

    /** Liste varken notun ikinci cümlesi: listede olmayan, çalmamış olmayabilir. */
    const val LISTE_EKSIK = "Liste eksik olabilir."

    /**
     * Çalan medyanın gözlenmediği aralıkların notu; aralık yoksa `null`. "14:00–17:00 arası bilinmiyor.",
     * "00:00–08:00 ve 14:00–17:00 arası bilinmiyor.", üçten çoksa "Günün 4 aralığı bilinmiyor (toplam 5 sa 10 dk)."
     * [satirVar] doğruysa ardından "Liste eksik olabilir."
     */
    fun boslukNotu(bosluklar: List<RepertuvarBoslugu>, satirVar: Boolean): String? {
        if (bosluklar.isEmpty()) return null
        fun saat(dk: Int) = "%02d:%02d".format(java.util.Locale.ROOT, dk / 60, dk % 60)
        fun aralik(b: RepertuvarBoslugu) = "${saat(b.basDk)}–${saat(b.bitDk)}"
        val govde = when {
            bosluklar.any { it.butunGun } -> return BUTUN_GUN_BILINMIYOR
            bosluklar.size == 1 -> "${aralik(bosluklar[0])} arası bilinmiyor."
            bosluklar.size == 2 -> "${aralik(bosluklar[0])} ve ${aralik(bosluklar[1])} arası bilinmiyor."
            else -> "Günün ${bosluklar.size} aralığı bilinmiyor (toplam ${TurkceMetin.kisaSure(bosluklar.sumOf { it.bitDk - it.basDk }.coerceAtLeast(1))})."
        }
        return if (satirVar) "$govde $LISTE_EKSIK" else govde
    }

    /** Satırın adı: içeriğin adı; yoksa uygulamanın adı ("{uygulama}, 40 dk"). */
    fun ad(s: RepertuvarSatiri): String = s.baslik ?: s.uygulama

    /** "{kanal ya da sanatçı} · {uygulama} · 3 kez"; adsız satırda "içeriğin adı gelmedi · 3 kez". */
    fun altSatir(s: RepertuvarSatiri): String = listOfNotNull(
        if (s.baslik == null) ADSIZ else s.sanatci,
        if (s.baslik == null) null else s.uygulama,
        if (s.kez > 1) "${s.kez} kez" else null,
    ).joinToString(" · ")

    /** TalkBack okuması: "Gece Treni, Kıyı Orkestrası, Müzik, 12 dakika, 3 kez". */
    fun erisim(s: RepertuvarSatiri): String = listOfNotNull(
        ad(s),
        if (s.baslik == null) ADSIZ else s.sanatci,
        if (s.baslik == null) null else s.uygulama,
        TurkceMetin.sure(s.dk),
        if (s.kez > 1) "${s.kez} kez" else null,
    ).joinToString(", ")
}

/** Görünen en çok satır (§7.8 sabit tavan). */
const val EN_COK = 5

const val REPERTUVAR_ETIKETI = "kulis_repertuvar"
const val REPERTUVAR_HEPSI_ETIKETI = "kulis_repertuvar_hepsi"
const val REPERTUVAR_NOT_ETIKETI = "kulis_repertuvar_not"

fun repertuvarSatiriEtiketi(sira: Int) = "kulis_repertuvar_satir_$sira"
