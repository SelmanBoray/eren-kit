package dev.eren.ajanda.ekran.sahne.bilesen

import android.app.Application
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.eren.ajanda.ekran.sahne.SahneKosucusu
import dev.eren.ajanda.ekran.sahne.TestEtkinligi
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.tema.Metin
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.tema.SahneHareket
import dev.eren.ajanda.ekran.sahne.tema.SahneTema
import dev.eren.ajanda.ekran.sahne.tema.Simgeler
import kotlinx.coroutines.delay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Defter bileşen kataloğu (DEFTER.md §4, §6.11–§6.13, §15: "ilk gerçek taslak"). D0'ın kurduğu ortak takımın her
 * durumu (basılı, odak, etkisiz dahil) dört koşulda: açık, koyu, 320 dp, yazı ölçeği 2. Sayfalar: düğmeler, kalem
 * izleri, kâğıt yüzeyler, cilt şeridi ve tost.
 *
 * Kaydet:  gradlew recordRoborazziDebug --tests "*bilesen.DefterBilesenTest*"
 */
@RunWith(SahneKosucusu::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = UZUN)
class DefterBilesenTest {
    private val etkinlik = TestEtkinligi()

    @get:Rule
    val kurallar = etkinlik.zincir
    private val kural get() = etkinlik.compose

    private fun ciz(sayfa: String, kosul: String, koyu: Boolean = false, icerik: @Composable () -> Unit) {
        kural.mainClock.autoAdvance = false
        kural.setContent {
            SahneTema(koyu = koyu, hareket = SahneHareket.Tam) {
                Box(Modifier.fillMaxSize().kagitDokusu()) { icerik() }
            }
        }
        kural.mainClock.advanceTimeBy(1_500)
        kural.mainClock.advanceTimeByFrame()
        kural.onRoot().captureRoboImage("src/test/screenshots/defter/defter_${sayfa}_$kosul.png")
    }

    @Test fun dugmelerAcik() = ciz("dugmeler", "acik") { DugmeSayfasi() }
    @Test fun dugmelerKoyu() = ciz("dugmeler", "koyu", koyu = true) { DugmeSayfasi() }
    @Config(qualifiers = DAR) @Test fun dugmeler320() = ciz("dugmeler", "320") { DugmeSayfasi() }
    @Config(qualifiers = UZUN_BUYUK, fontScale = 2f) @Test fun dugmelerBuyukYazi() = ciz("dugmeler", "buyuk_yazi") { DugmeSayfasi() }

    @Test fun kalemIzleriAcik() = ciz("kalem_izleri", "acik") { KalemSayfasi() }
    @Test fun kalemIzleriKoyu() = ciz("kalem_izleri", "koyu", koyu = true) { KalemSayfasi() }
    @Config(qualifiers = DAR) @Test fun kalemIzleri320() = ciz("kalem_izleri", "320") { KalemSayfasi() }
    @Config(qualifiers = UZUN_BUYUK, fontScale = 2f) @Test fun kalemIzleriBuyukYazi() = ciz("kalem_izleri", "buyuk_yazi") { KalemSayfasi() }

    @Test fun yuzeylerAcik() = ciz("yuzeyler", "acik") { YuzeySayfasi() }
    @Test fun yuzeylerKoyu() = ciz("yuzeyler", "koyu", koyu = true) { YuzeySayfasi() }
    @Config(qualifiers = DAR) @Test fun yuzeyler320() = ciz("yuzeyler", "320") { YuzeySayfasi() }
    @Config(qualifiers = UZUN_BUYUK, fontScale = 2f) @Test fun yuzeylerBuyukYazi() = ciz("yuzeyler", "buyuk_yazi") { YuzeySayfasi() }

    @Test fun cubukTostAcik() = ciz("cubuk_tost", "acik") { CubukTostSayfasi() }
    @Test fun cubukTostKoyu() = ciz("cubuk_tost", "koyu", koyu = true) { CubukTostSayfasi() }
    @Config(qualifiers = DAR) @Test fun cubukTost320() = ciz("cubuk_tost", "320") { CubukTostSayfasi() }
    @Config(qualifiers = UZUN_BUYUK, fontScale = 2f) @Test fun cubukTostBuyukYazi() = ciz("cubuk_tost", "buyuk_yazi") { CubukTostSayfasi() }
}

private const val UZUN = "w360dp-h1500dp-port-xhdpi"
private const val DAR = "w320dp-h1500dp-port-xhdpi"
private const val UZUN_BUYUK = "w360dp-h2600dp-port-xhdpi"

/** Etkileşim hâli: basılı ya da odakta (BasmaIzi bunları kaynaktan okur). */
private enum class Hal { NORMAL, BASILI, ODAK }

@Composable
private fun hal(h: Hal): MutableInteractionSource {
    val k = remember { MutableInteractionSource() }
    LaunchedEffect(h) {
        // Dinleyen dokunma izi kurulsun (tost ilk karede çizilmez): kaynak geçmişi tutmaz.
        delay(300)
        when (h) {
            Hal.NORMAL -> Unit
            Hal.BASILI -> k.emit(PressInteraction.Press(Offset(10f, 10f)))
            Hal.ODAK -> k.emit(FocusInteraction.Focus())
        }
    }
    return k
}

@Composable
private fun Baslik(yazi: String) {
    Metin(yazi, stil = Sahne.yazi.etiket.copy(fontWeight = FontWeight.SemiBold), renk = Sahne.defter.kursun, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun Not(yazi: String) {
    Metin(yazi, stil = Sahne.yazi.kucuk, renk = Sahne.defter.kursun)
}

@Composable
private fun Sayfa(icerik: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = icerik)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Durumlar(icerik: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { icerik() }
}

@Composable
private fun Etiketli(ad: String, icerik: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        icerik()
        Not(ad)
    }
}

@Composable
private fun DugmeSayfasi() = Sayfa {
    Baslik("Birincil")
    Durumlar {
        Etiketli("normal") { BirincilDugme("Ekle", {}) }
        Etiketli("basılı") { BirincilDugme("Bitti", {}, etkilesim = hal(Hal.BASILI)) }
        Etiketli("odak") { BirincilDugme("Onayla", {}, etkilesim = hal(Hal.ODAK)) }
        Etiketli("etkisiz") { BirincilDugme("Bugüne al", {}, etkin = false) }
    }
    Baslik("İkincil")
    Durumlar {
        Etiketli("normal") { IkincilDugme("Vazgeç", {}) }
        Etiketli("basılı") { IkincilDugme("Başkası", {}, etkilesim = hal(Hal.BASILI)) }
        Etiketli("odak") { IkincilDugme("Bitiş ekle", {}, etkilesim = hal(Hal.ODAK)) }
        Etiketli("etkisiz") { IkincilDugme("Vazgeç", {}, etkin = false) }
    }
    Baslik("Taslak onay (40 dp) ve alt sabit düğme (56 dp)")
    Durumlar {
        Etiketli("onay") { HapDugme("Onayla", {}, onayDugmesi = true) }
        Etiketli("vazgeç") { HapDugme("Vazgeç", {}, dolu = false, onayDugmesi = true) }
        Etiketli("56 dp") { BirincilDugme("Kaydet", {}, boy = 56.dp) }
    }
    Baslik("Metin bağlantısı")
    Durumlar {
        Etiketli("normal") { MetinBaglantisi("Gün dökümünü oku", {}) }
        Etiketli("odak") { MetinBaglantisi("Geri al", {}, etkilesim = hal(Hal.ODAK)) }
        Etiketli("etkisiz") { MetinBaglantisi("Geri al", {}, etkin = false) }
    }
    Baslik("Yuvarlak düğme")
    Durumlar {
        Etiketli("kâğıt") { YuvarlakDugme(Simgeler.Kapat, "Kapat", {}) }
        Etiketli("basılı") { YuvarlakDugme(Simgeler.Ayar, "Ayarlar", {}, etkilesim = hal(Hal.BASILI)) }
        Etiketli("odak") { YuvarlakDugme(Simgeler.Kapat, "Kapat", {}, etkilesim = hal(Hal.ODAK)) }
        Etiketli("etkisiz") { YuvarlakDugme(Simgeler.Kapat, "Kapat", {}, etkin = false) }
        Etiketli("resim üstü") {
            Box(Modifier.size(64.dp).kagitDokusu(zemin = Sahne.defter.kursun), contentAlignment = Alignment.Center) {
                YuvarlakDugme(Simgeler.Kapat, "Kapat", {}, resimUstunde = true)
            }
        }
    }
    Baslik("Tamamla")
    Durumlar {
        Etiketli("açık") { TamamlaDugmesi(false, "Su iç", {}, oyukRengi = Sahne.defter.kagitKart) }
        Etiketli("tamam") { TamamlaDugmesi(true, "Su iç", {}, oyukRengi = Sahne.defter.kagitKart) }
        Etiketli("42 dp") { TamamlaDugmesi(true, "Kitap oku", {}, oyukRengi = Sahne.defter.kagitKart, boyut = 42.dp) }
        Etiketli("odak") { TamamlaDugmesi(false, "Kitap oku", {}, oyukRengi = Sahne.defter.kagitKart, etkilesim = hal(Hal.ODAK)) }
    }
    Baslik("Ara başlık")
    AraBaslik("Önceki günlerden kalan", Modifier.padding(top = 0.dp))
}

/** Yarıya kadar çizilmiş iz (çizilişin ortası). */
private object YarimIz : KalemIzi {
    override val ilerleme = 0.5f
    override val saydamlik = 1f
}

@Composable
private fun KalemSayfasi() = Sayfa {
    val d = Sahne.defter
    Baslik("El dairesi ve tik")
    Durumlar {
        Etiketli("46 dp") { ElDairesi(d.murekkep, tohum = "a") }
        Etiketli("42 dp") { ElDairesi(d.murekkep, cap = 42.dp, tohum = "b") }
        Etiketli("çiziliyor") { ElDairesi(d.murekkep, iz = YarimIz, tohum = "c") }
        Etiketli("tik") { ElTiki(d.murekkep, tohum = "a") }
        Etiketli("tik yarım") { ElTiki(d.murekkep, iz = YarimIz, tohum = "b") }
    }
    Baslik("El elipsi (10 dp dışarıdan)")
    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(30.dp), verticalAlignment = Alignment.CenterVertically) {
        Metin("14", stil = Sahne.yazi.satirAd, renk = d.murekkep, modifier = Modifier.elElipsi(d.maviKalem, tohum = 14))
        Metin("Sabah", stil = Sahne.yazi.etiket, renk = d.murekkep, modifier = Modifier.elElipsi(d.murekkep, tohum = "Sabah"))
        Metin("Geçti", stil = Sahne.yazi.etiket, renk = d.kirmiziKalem, modifier = Modifier.elElipsi(d.kirmiziKalem, tohum = "Geçti"))
        Metin("Akşam", stil = Sahne.yazi.etiket, renk = d.murekkep, modifier = Modifier.elElipsi(d.murekkep, iz = YarimIz, tohum = "Akşam"))
    }
    Baslik("Alt çizgi ve üstü çizgi")
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        Metin("Bugün", stil = Sahne.yazi.etiket, renk = d.murekkep, modifier = Modifier.padding(bottom = 6.dp).elAltCizgisi(d.murekkep, tohum = 1, asagi = 6.dp))
        Metin("Kitap oku", stil = Sahne.yazi.satirAd, renk = d.murekkep, modifier = Modifier.elUstuCizgisi(d.murekkep, tohum = "Kitap"))
        Metin("14:30", stil = Sahne.yazi.etiket, renk = d.kursun, modifier = Modifier.elUstuCizgisi(d.kursun, tohum = "1430"))
        Metin("16:00", stil = Sahne.yazi.etiket, renk = d.maviKalem)
    }
    Baslik("Çentik (plan mavi, çetele kurşun)")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(4) { Centik(d.maviKalem) }
        Box(Modifier.width(16.dp))
        repeat(5) { Centik(d.kursun) }
    }
    Baslik("Kalemler")
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Metin("mürekkep", stil = Sahne.yazi.etiket, renk = d.murekkep)
        Metin("kurşun", stil = Sahne.yazi.etiket, renk = d.kursun)
        Metin("mavi", stil = Sahne.yazi.etiket, renk = d.maviKalem)
        Metin("kırmızı", stil = Sahne.yazi.etiket, renk = d.kirmiziKalem)
    }
}

@Composable
private fun YuzeySayfasi() = Sayfa {
    val d = Sahne.defter
    Baslik("Kâğıt kart (golge1, cizgi kenar) · büyük kart (golge2, 0.6°) · taslak (aydınger, gölgesiz)")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KagitKart(Modifier.weight(1f).height(72.dp), kenar = d.cizgi, kayma = kagitKaymasi("a")) {
            Metin("İş kartı", stil = Sahne.yazi.kartBaslik, renk = d.murekkep, modifier = Modifier.padding(12.dp))
        }
        KagitKart(Modifier.weight(1f).height(72.dp), egim = 0.6f, golge = Sahne.olcu.golge2, kenar = d.cizgi, kayma = kagitKaymasi("b")) {
            Metin("Büyük", stil = Sahne.yazi.kartBaslik, renk = d.murekkep, modifier = Modifier.padding(12.dp))
        }
        KagitKart(Modifier.weight(1f).height(72.dp), zemin = d.aydinger, golge = 0.dp, kenar = d.kursun, kayma = kagitKaymasi("c")) {
            Metin("Taslak", stil = Sahne.yazi.kartBaslik, renk = d.kursun, modifier = Modifier.padding(12.dp))
        }
    }
    Baslik("Not kâğıdı ve hata")
    NotKagidi(egim = -1.5f) { Metin("Bildirim izni kapalı; hatırlatmalar gelmez.", stil = Sahne.yazi.govde, renk = d.murekkep) }
    HataNotu("Kayıtlar okunamadı.", eylem = "Yeniden dene")
    Baslik("Çizgili sayfa")
    CizgiliSayfa(listOf("Kitap oku", "Faturayı öde", "Annemi ara")) { o ->
        Metin(o, stil = Sahne.yazi.satirAd, renk = d.murekkep, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp))
    }
    Baslik("Durum şeridi ve bağlantı göstergesi")
    DurumSeridi("Eren servisiyle eşleşme yok.", "Eşleştir", DurumTonu.UYARI, {})
    DurumSeridi("Hatırlatmalar çalışıyor.", "Ayrıntı", DurumTonu.IYI, {})
    Durumlar {
        GostergeHapi("Bağlı", DurumTonu.IYI, {})
        GostergeHapi("Bağlanıyor", DurumTonu.SURUYOR, {})
        GostergeHapi("Çevrimdışı · 2 bekliyor", DurumTonu.CEVRIMDISI, {})
        GostergeHapi("Hata", DurumTonu.UYARI, {})
    }
    Baslik("Pencere")
    PencereKagidi("Bağlantı", dugmeler = { IkincilDugme("Kapat", {}); BirincilDugme("Yeniden dene", {}) }) {
        Metin("Son eşitleme 12 dakika önce.", stil = Sahne.yazi.govde, renk = d.murekkep)
    }
    Baslik("Boş ve yükleniyor")
    BosMetni("Bu gün boş.")
    YukleniyorIskeleti(kartlar = 2, yukseklik = 72.dp, hemen = true)
}

@Composable
private fun CubukTostSayfasi() = Sayfa {
    Baslik("Cilt şeridi: üç sekme")
    for (s in Hedef.Sekme.entries) SahneCubugu(secili = s, onSekme = {}, onYeni = {})
    Baslik("Artı: basılı, odak")
    SahneCubugu(secili = Hedef.Sekme.BUGUN, onSekme = {}, onYeni = {}, artiEtkilesimi = hal(Hal.BASILI))
    SahneCubugu(secili = Hedef.Sekme.TAKVIM, onSekme = {}, onYeni = {}, artiEtkilesimi = hal(Hal.ODAK))
    Baslik("Tost: eylemsiz, eylemli, hata, eylem odakta")
    Tost("Kaydedildi.")
    Tost("Tamamlandı: Kitap oku", eylem = "Geri al")
    Tost("Gönderilemedi; sonra yeniden denenecek.", hata = true)
    Tost("Silindi: Faturayı öde", eylem = "Geri al", eylemHali = Hal.ODAK)
}

@Composable
private fun Tost(mesaj: String, eylem: String? = null, hata: Boolean = false, eylemHali: Hal = Hal.NORMAL) {
    val durum = remember { TostDurumu().apply { goster(mesaj, eylem = eylem, hata = hata, sure = 600_000L) } }
    TostAlani(durum, Modifier.fillMaxWidth().padding(vertical = 4.dp), eylemEtkilesimi = hal(eylemHali))
}
