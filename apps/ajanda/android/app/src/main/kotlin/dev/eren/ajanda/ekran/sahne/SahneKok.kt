package dev.eren.ajanda.ekran.sahne

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.eren.ajanda.ekran.sahne.bilesen.BitisSaatleri
import dev.eren.ajanda.ekran.sahne.bilesen.LocalBitisSaatleri
import dev.eren.ajanda.ekran.sahne.bilesen.SahneCubugu
import dev.eren.ajanda.ekran.sahne.bilesen.rememberBitisSaatleri
import dev.eren.ajanda.ekran.sahne.bilesen.sahneGreni
import dev.eren.ajanda.ekran.sahne.cizim.CizimOnerisi
import dev.eren.ajanda.ekran.sahne.cizim.varsayilanLevhaRengi
import dev.eren.ajanda.ekran.sahne.ekranlar.AyarlarYerTutucu
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiBayraklari
import dev.eren.ajanda.ekran.sahne.ekranlar.AyrintiEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.BugunEylemleri
import dev.eren.ajanda.ekran.sahne.ekranlar.FormEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.Ornekler
import dev.eren.ajanda.ekran.sahne.ekranlar.TakvimEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.TarihsizEkrani
import dev.eren.ajanda.ekran.sahne.ekranlar.ayrintiKapakRengi
import dev.eren.ajanda.ekran.sahne.ekranlar.formIstegi
import dev.eren.ajanda.ekran.sahne.gezinme.Gezgin
import dev.eren.ajanda.ekran.sahne.gezinme.Hedef
import dev.eren.ajanda.ekran.sahne.gezinme.SahneGezinme
import dev.eren.ajanda.ekran.sahne.gezinme.rememberGezgin
import dev.eren.ajanda.ekran.sahne.isik.Isik
import dev.eren.ajanda.ekran.sahne.kulis.KapaklariIsit
import dev.eren.ajanda.ekran.sahne.kulis.KulisEkrani
import dev.eren.ajanda.ekran.sahne.kulis.KulisKaynagi
import dev.eren.ajanda.ekran.sahne.kulis.KulisKocani
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaEsleyici
import dev.eren.ajanda.ekran.sahne.kulis.halka.HalkaGunu
import dev.eren.ajanda.ekran.sahne.kulis.rememberBugununHalkasi
import dev.eren.ajanda.ekran.sahne.kulis.rememberGununHalkasi
import dev.eren.ajanda.ekran.sahne.kulis.rememberKulisGunleri
import dev.eren.ajanda.ekran.sahne.kulis.rememberMiniHalkaSupurmesi
import dev.eren.ajanda.ekran.sahne.gezinme.LocalHedefKapsami
import dev.eren.ajanda.gozlem.Kaynak
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import dev.eren.ajanda.ekran.sahne.isik.rememberDakikaAni
import dev.eren.ajanda.ekran.sahne.isik.rememberGunIsigi
import dev.eren.ajanda.ekran.sahne.perde.GunPerdesi
import dev.eren.ajanda.ekran.sahne.perde.perdeAcilabilir
import dev.eren.ajanda.ekran.sahne.spot.SpotDeposu
import dev.eren.ajanda.ekran.sahne.tema.LevhaRengi
import dev.eren.ajanda.ekran.sahne.tema.Sahne
import dev.eren.ajanda.ekran.sahne.veri.AyrintiOzeti
import dev.eren.ajanda.ekran.sahne.veri.BugunDeposu
import dev.eren.ajanda.ekran.sahne.veri.BugunKaydi
import dev.eren.ajanda.ekran.sahne.veri.BugunModeli
import dev.eren.ajanda.ekran.sahne.veri.FormDeposu
import dev.eren.ajanda.ekran.sahne.veri.FormSonucu
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * Sahne arayüzünün kökü: gezinme, hedefler ve alt çubuk. Tema dışarıdan ([dev.eren.ajanda.ekran.sahne.tema.SahneTema]).
 * Çekirdeğe kendisi dokunmaz: veri [bugunDeposu]'ndan (ve kardeşlerinden: takvim, tarihsiz, ayrıntı) ve formun
 * deposundan ([formDeposu]) gelir (`null`: yer tutucu örnekler; iskelet testleri). [bugun] dışarıdan gelir ki
 * görüntüler günden güne değişmesin.
 *
 * - [acilis]: soğuk açılış; alt çubuk aşağıdan gelir (SAHNE.md §5.1).
 * - [acilacakKayit]: bildirimden gelen kayıt; ayrıntısı açılır, sonra [kayitAcildi] çağrılır.
 * - Levhaya dokunmak ayrıntıyı kimliği ve örneğiyle açar; kapak levhadan büyür (iki yanda aynı paylaşılan kimlik:
 *   `paylasimKimligi(kimlik, örnek)`). Ayrıntıdaki "Düzenle" formu açar; form kaydedince ayrıntıya dönülür ve
 *   ayrıntı çekirdekten yeniden okunur. Gönderilemeyen değişikliğin "Düzelt"i (Bugün'ün durum penceresi, ayrıntının
 *   ret kartı) de formu açar ([Hedef.Duzenle.retDuzelt]); eski kayıt ekranına gidilmez.
 * - Artı: yeni kayıt (Takvim'de seçili güne); Takvim'de güne uzun basmak o güne yeni kayıt.
 * - [onKaydedildi]: form kaydetti. İzin anı burası ([FormSonucu.Kaydedildi.hatirlatmaVar]); etkinlik bağlar.
 * - [saat]: sahnenin saati ([SahneSaati]); uygulamada sistem saati, testte sabit an. Dakikada bir okunur; Bugün'ün
 *   ışığı, Spot'un vakti ve akşamın perdesi hep bu andan. `null`: ışık nötr, Spot kendiliğinden yanmaz, perde
 *   önerilmez (eski görüntüler ve iskelet testleri).
 * - [spotDeposu]: Spot; Bugün'de gündüz boş anda, Tarihsizler'de çağrılınca. `null`: Spot yok.
 * - Perde: akşam Bugün'deki davetle açılır; bütün sahnenin (alt çubuk dahil) üstünde tam ekran bir katmandır, geri
 *   tuşu ve "Kapat" kaldırır. Vakti geçerse (gece yarısı) kendiliğinden kalkar. Hiçbir kaydı değiştirmez. Açıkken
 *   altındakiler dokunuş almaz (perde tutar) ve TalkBack'e kapalıdır. Perdeden açılan Kulis perde kalksa da açık
 *   kalır (kullanıcı kapatır).
 */
@Composable
fun SahneKok(
    bugun: LocalDate,
    modifier: Modifier = Modifier,
    gezgin: Gezgin = rememberGezgin(),
    bugunDeposu: BugunDeposu? = null,
    formDeposu: FormDeposu? = null,
    bugunEylemleri: BugunEylemleri = BugunEylemleri(),
    acilis: Boolean = false,
    acilacakKayit: String? = null,
    kayitAcildi: () -> Unit = {},
    onKaydedildi: (FormSonucu.Kaydedildi) -> Unit = {},
    saat: (() -> ZonedDateTime)? = null,
    spotDeposu: SpotDeposu? = null,
    /** Kulis'in verisi (`Hedef.Kulis`); `null`: Kulis açılırsa "Yükleniyor"da kalır (henüz bağlanmadı). */
    kulisKaynagi: KulisKaynagi? = null,
    /** Kulis'in izin isteği (etkinliğin işi: kullanım erişimi ayarı, adım izni penceresi). */
    kulisIzni: ((Kaynak) -> Unit)? = null,
) {
    // Formun zemininin takımı (sistem çubukları için) ve hangi form hedefine ait olduğu.
    var formRengi by remember { mutableStateOf<Pair<String, LevhaRengi>?>(null) }

    // Sahnenin anı: tek saatten, dakikada bir. Işık, Spot vakti ve perde bundan.
    val an: ZonedDateTime? = if (saat != null) rememberDakikaAni(saat) else null
    val isik = if (an != null) rememberGunIsigi(an) else Isik.Notr
    val spotVakti = an != null && SahneSaati.spotVakti(an.toLocalTime())
    val bugunModeli = bugunDeposu?.model?.collectAsState()
    val perdeOlur by remember(bugunModeli, an) {
        derivedStateOf { an != null && bugunModeli != null && perdeAcilabilir(bugunModeli.value, an.toLocalTime()) }
    }
    var perdeAcik by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(perdeOlur) { if (!perdeOlur) perdeAcik = false }
    val perdeGorunur = perdeAcik && perdeOlur
    // Perde'den Kulis'e (G1): Kulis perdenin üstünde açılır; kapanınca perde (kapanış sözü) yerinde durur.
    var perdedenKulis by rememberSaveable { mutableStateOf(false) }
    // Perdenin vakti geçince (gece yarısı) ya da günün verisi okunamaz olunca perde kalkar; üstünde açık duran Kulis
    // ise kendiliğinden kapanmaz (okuyan kullanıcının önünden sayfa hareketsiz kaybolurdu): kullanıcı kapatır, altında
    // ne varsa ona döner.
    val kulisPerdede = perdedenKulis && kulisKaynagi != null
    // Koçandan açılan Kulis kapanınca odak koçana döner (G2).
    var kocandanAcildi by remember { mutableStateOf(false) }
    // Bugün başındaki koçanın mini halkası burada yaşar (koçan liste satırındadır; satır kaydırılıp geri gelince
    // yeniden okunmasın, süpürme yeniden oynamasın). Yalnız Bugün üstteyken ve Kulis kapalıyken tazelenir: Kulis
    // açıkken toplamayı o yapar, iki döngü birlikte çalışmaz.
    val miniHalka = rememberBugununHalkasi(
        kulisKaynagi, bugun,
        etkin = gezgin.ust == Hedef.Sekme.BUGUN && !kulisPerdede && !perdeGorunur,
    )
    val miniSupurme = rememberMiniHalkaSupurmesi()
    // Biten hap'larının el yazısı saati (KULIS.md §14.4): yalnız Kulis'in bugün, kesin gördüğü bitişler; ötekiler saatsiz.
    val bitisSaatleri = bugununBitisSaatleri(
        kulisKaynagi, bugunDeposu, bugunModeli, tarihsizde = gezgin.sekme == Hedef.Sekme.TARIHSIZ, bugun, miniHalka,
    )
    // Kulis açılmadan bugünün kapağı arka planda çözülür (açılışın ilk karesi görsel çözmeyi beklemesin).
    if (kulisKaynagi != null) KapaklariIsit(remember(bugun) { listOf(bugun) })
    // Gün değişince Spot'un dünkü durumu (kabul ve geri alması, dinlenme) bugüne kalmaz.
    val gun = an?.toLocalDate()
    LaunchedEffect(spotDeposu, gun) { if (gun != null) spotDeposu?.gunuDenetle() }

    SistemCubuklari(gezgin, bugunDeposu, formRengi, perde = perdeAcik, kulisUstte = kulisPerdede)
    LaunchedEffect(acilacakKayit) {
        if (acilacakKayit != null) {
            // Bildirimden gelen kayıt perdenin arkasında açılmasın.
            perdeAcik = false
            perdedenKulis = false
            gezgin.ac(Hedef.Ayrinti(acilacakKayit))
            kayitAcildi()
        }
    }
    // Gönderilemeyen değişikliğin "Düzelt"i Sahne formunu açar.
    val eylemler = remember(bugunEylemleri, gezgin) {
        BugunEylemleri(
            eslestir = bugunEylemleri.eslestir,
            hatirlatmaCoz = bugunEylemleri.hatirlatmaCoz,
            retDuzelt = { gezgin.ac(Hedef.Duzenle.retDuzelt(it)) },
        )
    }
    val kaydedildiSon by rememberUpdatedState(onKaydedildi)
    val hareketTemasi = Sahne.hareket
    // Alt çubuk açılışta 96 dp aşağıdan, 380 ms gecikmeyle yayla gelir (§5.1).
    val cubukGiris = remember { Animatable(if (acilis && hareketTemasi.uzamsal) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (cubukGiris.value < 1f) {
            delay(380)
            cubukGiris.animateTo(1f, hareketTemasi.yay())
        }
    }
    val yogunluk = LocalDensity.current
    // Zemin ve kâğıt greni (KULIS.md §14.2): duvar dokunur; levhalar ve katmanlar kendi yüzeyini boyar, gren almaz.
    Box(modifier.fillMaxSize().background(Sahne.renk.zemin).sahneGreni()) {
        SahneGezinme(
            gezgin,
            // Perde (ya da perdeden açılmış Kulis) açıkken altındakiler TalkBack'e de kapalı (dokunuşu üstteki tutar).
            modifier = if (perdeGorunur || kulisPerdede) Modifier.clearAndSetSemantics {} else Modifier,
            katmanUstu = { gecis ->
                val hareket = Sahne.hareket
                gecis.AnimatedVisibility(
                    visible = { it is Hedef.Sekme },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        // Dar ekranda çubuk kenara değmesin ve ölçüsü belli olsun (iç öğeler bu genişliğe sığar).
                        .padding(start = Sahne.olcu.kenar, end = Sahne.olcu.kenar, bottom = Sahne.olcu.cubukAltPayi)
                        .graphicsLayer {
                            translationY = (1f - cubukGiris.value) * with(yogunluk) { 96.dp.toPx() }
                            alpha = cubukGiris.value.coerceIn(0f, 1f)
                        },
                    enter = fadeIn(hareket.solma(200)) + if (hareket.uzamsal) slideInVertically(hareket.yay()) { it * 2 } else fadeIn(hareket.solma()),
                    exit = fadeOut(hareket.solma(160)) + if (hareket.uzamsal) slideOutVertically(hareket.oturma()) { it * 2 } else fadeOut(hareket.solma()),
                ) {
                    SahneCubugu(
                        secili = gezgin.sekme,
                        onSekme = gezgin::sekmeSec,
                        onYeni = { gezgin.ac(yeniKayitHedefi(gezgin, bugunDeposu)) },
                    )
                }
            },
        ) { h ->
            when (h) {
                Hedef.Sekme.BUGUN -> CompositionLocalProvider(LocalBitisSaatleri provides bitisSaatleri) {
                    BugunEkrani(
                        bugunDeposu, bugun,
                        onKayit = { gezgin.ac(it.ayrintiHedefi()) },
                        onAyarlar = { gezgin.ac(Hedef.Ayarlar) },
                        eylemler = eylemler,
                        isik = isik,
                        onGunuKapat = if (perdeOlur) ({ perdeAcik = true }) else null,
                        spot = spotDeposu,
                        spotVakti = spotVakti,
                        kulisKocani = if (kulisKaynagi == null) null else { tam ->
                            KulisKocani(
                                miniHalka,
                                onClick = {
                                    kocandanAcildi = true
                                    gezgin.ac(Hedef.Kulis())
                                },
                                tam = tam,
                                odakIste = kocandanAcildi && gezgin.ust == Hedef.Sekme.BUGUN,
                                onOdakIstendi = { kocandanAcildi = false },
                                supurme = miniSupurme,
                            )
                        },
                        onKulis = if (kulisKaynagi == null) null else ({ gezgin.ac(Hedef.Kulis()) }),
                    )
                }
                Hedef.Sekme.TAKVIM -> TakvimEkrani(
                    bugunDeposu?.takvim, bugun,
                    onKayit = { gezgin.ac(it.ayrintiHedefi()) },
                    onYeni = { gezgin.ac(Hedef.Duzenle.yeniAcilis(it)) },
                    // G4: seçili günün Kulis'te sayfası varsa başlığında koçan (mini halka o günün); o günün Kulis'ini açar.
                    kulisKocani = if (kulisKaynagi == null) null else { gun, tam ->
                        val kulisGunleri = rememberKulisGunleri(kulisKaynagi, bugun)
                        if (gun in kulisGunleri) {
                            key(gun) {
                                KulisKocani(
                                    rememberGununHalkasi(kulisKaynagi, gun),
                                    onClick = { gezgin.ac(Hedef.Kulis(gun.takeIf { it != bugun })) },
                                    modifier = Modifier.padding(start = 8.dp),
                                    tam = tam,
                                )
                            }
                        }
                    },
                )
                Hedef.Sekme.TARIHSIZ -> CompositionLocalProvider(LocalBitisSaatleri provides bitisSaatleri) {
                    TarihsizEkrani(
                        bugunDeposu?.tarihsiz,
                        onKayit = { gezgin.ac(it.ayrintiHedefi()) },
                        spot = spotDeposu,
                        onSpotBugun = { gezgin.sekmeSec(Hedef.Sekme.BUGUN) },
                    )
                }
                // Katman yalnız kendini kapatır (Gezgin.kapat): kapanış sürerken ikinci "Kapat", "Bitti"nin gecikmeli
                // kapanışı ya da kaydetmenin sonucu alttakini kapatmaz.
                is Hedef.Ayrinti -> AyrintiEkrani(
                    kayitId = h.kayitId,
                    ornek = h.ornek,
                    onKapat = { gezgin.kapat(h) },
                    depo = bugunDeposu?.ayrinti,
                    onizleme = ayrintiOnizlemesi(bugunDeposu, h, gezgin.sekme),
                    onDuzenle = { gezgin.ac(Hedef.Duzenle(it)) },
                    onRetDuzelt = { gezgin.ac(Hedef.Duzenle.retDuzelt(it)) },
                    // KAPI: kapak seçici, "Fotoğraf ekle" ve "Bekleyen değişikliği at" çekirdeğe v3 yazar; kapalı kalır.
                    bayraklar = AyrintiBayraklari(),
                )
                is Hedef.Duzenle -> FormEkrani(
                    h.formIstegi(), formDeposu, bugun,
                    onKapat = { gezgin.kapat(h) },
                    onKaydedildi = { s ->
                        // Kaydedilen gün Takvim'de seçilsin: dönünce yeni (ya da taşınan) levha o günün şeridinde.
                        val gun = s.tarih
                        if (gezgin.sekme == Hedef.Sekme.TAKVIM && gun != null) bugunDeposu?.takvim?.gunSec(gun)
                        kaydedildiSon(s)
                    },
                    onTakimRengi = { formRengi = h.anahtar to it },
                )
                Hedef.Ayarlar -> AyarlarYerTutucu(onKapat = { gezgin.kapat(h) })
                is Hedef.Kulis -> KulisEkrani(kulisKaynagi, bugun, onKapat = { gezgin.kapat(h) }, gun = h.gun, izinIste = kulisIzni)
            }
        }
        // Günün perdesi: her şeyin (alt çubuk dahil) üstünde. Perde kapalı gelir, kendisi kalkar; inişi de kendisinin.
        val perdeHareketi = Sahne.hareket
        AnimatedVisibility(
            visible = perdeGorunur,
            // Üstünde Kulis açıkken (G1) perde yerinde durur ama ekran okuyucuya kapalıdır: odak Kulis'te kalır.
            modifier = if (kulisPerdede) Modifier.clearAndSetSemantics {} else Modifier,
            enter = fadeIn(perdeHareketi.solma(220)),
            exit = fadeOut(perdeHareketi.solma(260)),
        ) {
            val m = bugunModeli?.value ?: return@AnimatedVisibility
            val s = an ?: return@AnimatedVisibility
            GunPerdesi(
                m, s.toLocalTime(),
                onKapat = { perdeAcik = false },
                onKulis = if (kulisKaynagi == null) null else ({ perdedenKulis = true }),
            )
        }
        // G1: Kulis perdenin üstünde; perde kumaşı yerinde kalır, kâğıt alttan kayar (KULIS.md §8.2). Giriş ve kapanış
        // hareketi Kulis'in kendisinde, bu katmanın geçişine bağlı (gezinmedeki gibi). Geri tuşu yalnız Kulis'i kapatır.
        val kulisHareketi = Sahne.hareket
        AnimatedVisibility(
            visible = kulisPerdede,
            enter = if (kulisHareketi.uzamsal) EnterTransition.None else fadeIn(kulisHareketi.solma(150)),
            // Çıkış: Kulis'in kendi kapanış hareketi bu geçişe bağlı; geçiş o bitince biter (içerik ancak o zaman kalkar).
            exit = if (kulisHareketi.uzamsal) ExitTransition.None else fadeOut(kulisHareketi.solma(150)),
        ) {
            val kapsam = this
            CompositionLocalProvider(LocalHedefKapsami provides kapsam) {
                KulisEkrani(kulisKaynagi, bugun, onKapat = { perdedenKulis = false }, izinIste = kulisIzni)
            }
            BackHandler(enabled = transition.targetState == EnterExitState.Visible) { perdedenKulis = false }
        }
    }
}

/**
 * Bugünün güvenilir bitiş saatleri ([BitisSaatleri]): taban Bugün koçanının mini halkasıdır ([miniHalka]; ek okuma
 * yok). Bugün'ün ya da (o sekme açıkken) Tarihsizler'in bitenlerine yeni bir iş girince halka bir kez daha okunur ki
 * saat hap'ın yanına hemen düşsün ([rememberBitisSaatleri]). Tarihsizler'in modeli yalnız o sekme seçiliyken izlenir
 * (deposu sekmeye ilk geçişte kurulur; burada erkenden kurulmaz). [kaynak] `null`: Kulis yok, hiç saat yok.
 */
@Composable
private fun bugununBitisSaatleri(
    kaynak: KulisKaynagi?,
    depo: BugunDeposu?,
    bugunModeli: State<BugunModeli>?,
    tarihsizde: Boolean,
    bugun: LocalDate,
    miniHalka: HalkaGunu?,
): BitisSaatleri {
    if (kaynak == null) return BitisSaatleri.Yok
    val oku = remember(kaynak, bugun) { { HalkaEsleyici.esle(kaynak.gun(bugun)) } }
    val bugunde by remember(bugunModeli) {
        derivedStateOf { bugunModeli?.value?.takeIf { it.yuklendi }?.bitenler?.mapTo(HashSet()) { it.paylasimKimligi } }
    }
    val tarihsizModeli = if (depo != null && tarihsizde) depo.tarihsiz.model.collectAsState() else null
    val tarihsizlerde by remember(tarihsizModeli) {
        derivedStateOf { tarihsizModeli?.value?.takeIf { it.yuklendi }?.bitenler?.mapTo(HashSet()) { it.paylasimKimligi } }
    }
    return rememberBitisSaatleri(oku, bugun, miniHalka, listOf(bugunde, tarihsizlerde))
}

/** Dokunulan satırın ayrıntısı: kimlik ve örnek günü (tekrarda ayrıntı ve eylemleri yalnız o örneği hedefler). */
private fun BugunKaydi.ayrintiHedefi() = Hedef.Ayrinti(kayitId, ornekGunu)

/**
 * Artının açtığı yeni kayıt: Takvim'de seçili güne, öteki sekmelerde bugüne. Seçim dokunuş anında okunur. Her açılış
 * yeni bir katmandır ([Hedef.Duzenle.yeniAcilis]).
 */
private fun yeniKayitHedefi(gezgin: Gezgin, depo: BugunDeposu?): Hedef.Duzenle =
    Hedef.Duzenle.yeniAcilis(if (gezgin.sekme == Hedef.Sekme.TAKVIM) depo?.takvim?.secim?.value?.secili else null)

/**
 * Ayrıntının ilk karesi: dokunulan levhanın kaydı, ayrıntıyı açan sekmenin ([sekme]) modelinden (renk o levhayla
 * aynı: anahtardan ve komşu kuralından; takvimde o günün örneği), yoksa Bugün modelinden. Her yerde dokunulan
 * satırın **örneği** aranır ([Hedef.Ayrinti.ornek]; gece yarısını aşan tekrarda aynı gün aynı kimliğin iki örneği
 * vardır). Kapak bununla levhadan büyür; çekirdekten okunan model (ayrıntı deposu) ardından gelir. Depo yoksa `null`.
 */
@Composable
private fun ayrintiOnizlemesi(depo: BugunDeposu?, hedef: Hedef.Ayrinti, sekme: Hedef.Sekme): AyrintiOzeti? {
    if (depo == null) return null
    val sekmede = when (sekme) {
        Hedef.Sekme.TAKVIM -> depo.takvim.model.collectAsState().value.ayrintiOzeti(hedef.kayitId, hedef.ornek)
        Hedef.Sekme.TARIHSIZ -> depo.tarihsiz.model.collectAsState().value.ayrintiOzeti(hedef.kayitId, hedef.ornek)
        Hedef.Sekme.BUGUN -> null
    }
    val bugunde = depo.model.collectAsState().value.ayrintiOzeti(hedef.kayitId, hedef.ornek)
    return sekmede ?: bugunde
}

/**
 * Durum ve gezinme çubuğu simgelerinin açık/koyu seçimi (SAHNE.md §1.3): zeminde temaya göre; ayrıntıda ve formda
 * üst kenar renkli olduğundan o takımın yazı rengine göre. Ayrıntıda kapağın rengi ayrıntı modelinden
 * ([ayrintiKapakRengi]; okunana dek levhanınki), formda zeminin takımı ([formRengi]; önerilen çizimden). Perde açıkken
 * ([perde]) salon her temada koyudur: simgeler açık.
 */
@Composable
private fun SistemCubuklari(
    gezgin: Gezgin,
    depo: BugunDeposu?,
    formRengi: Pair<String, LevhaRengi>?,
    perde: Boolean = false,
    kulisUstte: Boolean = false,
) {
    if (LocalInspectionMode.current) return
    val view = LocalView.current
    val pencere = (view.context as? Activity)?.window ?: return
    val koyuZemin = Sahne.renk.koyu
    val ust = gezgin.ust
    val ustRengi = when (ust) {
        is Hedef.Ayrinti -> {
            val akan = depo?.ayrinti?.model?.collectAsState()?.value
                ?.takeIf { it.kayitId == ust.kayitId && it.ornekTarihi == ust.ornek?.toString() && it.kayit != null }
            val ilk = ayrintiOnizlemesi(depo, ust, gezgin.sekme)
            when {
                akan != null -> ayrintiKapakRengi(akan)
                ilk != null -> ilk.kayit.renk
                else -> Ornekler.bul(ust.kayitId)?.renk ?: LevhaRengi.KUM
            }
        }
        is Hedef.Duzenle -> formRengi?.takeIf { it.first == ust.anahtar }?.second ?: varsayilanLevhaRengi(CizimOnerisi.GENEL)
        else -> null
    }
    val ustYazi = ustRengi?.let { Sahne.levha(it).yazi }
    SideEffect {
        val denetci = WindowCompat.getInsetsController(pencere, view)
        // Açık görünüm = koyu simge. Kapak yazısı koyuysa (açık zemin) simgeler koyu olmalı.
        // Kulis durum çubuğunu kendisi yönetir (kapak üstünde açık, kâğıtta temaya göre); burada ezilmez.
        val kulisAcik = kulisUstte || ust is Hedef.Kulis
        if (!kulisAcik) {
            denetci.isAppearanceLightStatusBars = if (perde) false else ustYazi?.let { it.luminance() < 0.5f } ?: !koyuZemin
        }
        // API 26-28: gezinme çubuğu (3 tuş) sistemin perdesinde durur (SahneEtkinligi); simge rengi o perdeye
        // göre sistemde kalır, kapağa göre değiştirilirse koyu levha üstünde tuşlar kaybolur.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            denetci.isAppearanceLightNavigationBars = when {
                kulisAcik -> !koyuZemin
                perde -> false
                ust is Hedef.Duzenle -> (ustYazi?.luminance() ?: 1f) < 0.5f
                else -> !koyuZemin
            }
        }
    }
}
