# Sahne U4: ayarlar, bağlantı, yedek ve geçiş ekranları

U4'ü kodlayacak agent'lar için tek kaynak bu belge. Ekranlar Kol B ve Kol C'nin mantığına dayanır. Adlar bu
dalın (`ajanda-arayuz`, `abc0093`) koduyla denetlendi. Koordinatör notu ile kod çeliştiğinde koddaki imza
esas alınır ve çelişki §13'te yazılıdır. Hareket adları `tema/SahneHareket.kt`'deki adlardır, SAHNE.md §4
tablosundaki karşılıkları yanlarında verilir.

Kısaltmalar: **arka** = ana iş parçacığı dışı. **VM** = `SahneEtkinligi.Veri` (`AndroidViewModel`). **Süreç
tekili** = süreç boyunca tek örnek (bir `object` içinde tembel kurulur). `P` = paket kökü
`apps/ajanda/android/app/src/main/kotlin/dev/eren/ajanda/`.

**Yeni** yazılan adlar yalnız bu belgenin önerisidir. Kodda henüz yoktur ve her geçtiği yerde "(yeni)" diye
işaretlidir.

---

## 0. Ortak kurallar (her ekran)

| Konu | Kural |
|---|---|
| Çekirdek çağrısı | Ana iş parçacığında yapılmaz. `BirlestirmeAkisi` ve `AktarmaAkisi` kendi kilitleri altında her iş parçacığından çağrılabilir. U4 için önerilen yürütücü: **ayrı tek iş parçacığı** `ajanda-ayarlar` (yeni), VM'de durur. Gerekçe: 64 MiB'lık bir içe aktarma, Bugün'ün `ajanda-sahne` yürütücüsünü dakikalarca tutmasın. Çekirdek başka iş parçacıklarından da çağrılıyor (`OtomatikYedek` kendi `ISCI` yürütücüsünde, `BaglantiDenetcisi`); `DepoOrtami`'nın "tek iş parçacığı" kuralı yalnız Bugün ailesi için geçerli. |
| Gözlemci | Çekirdek gözlemciyi kendi etki kilidi altında çağırır. Gözlemcide çekirdeğe girilmez, yalnız arkaya iş atılır (`AnaEkran.gozlemci` deseni). U4 depoları kendi `Gozlemci`'sini `CekirdekErisimi.al(ctx).gozlemciEkle` ile ekler: `onStart`'ta ekler, `onStop`'ta `gozlemciCikar` ile çıkarır. Bunu `BugunDeposu.basla` / `dur` çağrıları yapar. |
| Akışlar | `BirlestirmeAkisi` ve `AktarmaAkisi` **süreç tekili**dir (yeni `veri/Akislar.kt`). "Şimdi değil" ve bekleyen içe aktarma, etkinlik yeniden kurulsa da bilinir. `AnaEkran`'ın kendi tekilleri `private`'tır; iki etkinlik ayrı akış tutar. Bu bilinen bir sınırdır: `AnaEkran` gidince kalkar. |
| Ekran durumu | Akışın son adımı VM'de bir `StateFlow`'da durur. Döndürmede pencere aynı adımla yeniden çizilir. Süreç ölümünde soru saklanmaz: `onStart`'taki `denetle()` soruyu yeniden kurar. Bilgi ve hata adımları kaybolur. Etkinlik gerçekten kapanınca (`onCleared`) bekleyen içe aktarma için `AktarmaAkisi.vazgec()` çağrılır; bu, `AnaEkran.sahipsizseAt` kuralının karşılığıdır. |
| Tek seferlik düğme | Her pencere açılışta kendine bir belirteç alır (yeni nesne). Düğmenin işi, belirteç hâlâ ekrandaysa **bir kez** yapılır. Bu `BirlestirmePenceresi.kapandi` ve `AnaEkran.aktarmaGoster.kapandi` kuralıdır. Akış da aynı adımla gelen ikinci onayı çekirdeğe göndermez. |
| Dosya ve klasör seçici | Activity Result API kullanılır (`rememberLauncherForActivityResult`): `CreateDocument(AktarmaAkisi.MIME)` ile `AktarmaAkisi.onerilenAd(LocalDate.now())`, `OpenDocument` ile `arrayOf(AktarmaAkisi.MIME)`, klasör için `StartActivityForResult` ile `OtomatikYedek.klasorSecmeNiyeti()`. Seçici açıkken süreç ölse de sonuç yeniden kurulan etkinliğe gelir. `ActivityNotFoundException` tostla söylenir ("Dosya seçici açılamadı.", `AnaEkran.dosyaSec`'teki metin). |
| Metin | Kullanıcı metninde "PC" geçmez, "Eren servisi" yazılır. Metin önce Kol B'nin sınıflarından gelir (`BirlestirmeMetinleri`, `AktarmaMetinleri`, `OtomatikYedekMetinleri`, `GecisMetinleri`, `EslestirmeMetinleri`, `IzinKarari`). Sahne'nin kendi metni yalnız düğme, başlık ve boş durum içindir. `SahneMetinleriTest` bu metinleri tarar. |
| Mahremiyet | Kayıt başlığı ve dosya içeriği günlüğe ve metne girmez. Metinler yalnız sayı, tarih ve dosya adı taşır. |
| 320 dp | Pencere düğmeleri tek satıra sığmazsa alt satıra kayar (FlowRow, sağa yaslı). Düğme metni kısaltılmaz. |
| Büyük yazı | Bütün metin `sp`. Pencere gövdesi kaydırılır (`SahnePenceresi` zaten öyle). Satırlar en az 64 dp yüksektir ve yazı büyüdükçe uzar (`AyarSatiri` deseni). |
| TalkBack | Pencere başlığı `heading()`. İçerik değişince (yeni plan, sonuç) gövde `liveRegion = Polite` olur. Etkisiz düğme `disabled` okunur. Şerit ve satır tek odaktır (`mergeDescendants`). |

### 0.1 Bileşen değişiklikleri (ortak, önce yapılır)

| Bileşen | Değişiklik | Neden |
|---|---|---|
| `bilesen/Dugmeler.kt` `HapDugme` | `etkin: Boolean = true` parametresi eklenir (yeni). Yanlışken tıklama kapalı olur, %38 saydam çizilir, semantik `disabled()` verilir. | Yer değiştiren birleştirme sorusunda "Birleştir" `BirlestirmePenceresi.ONAY_BEKLEME_MS` boyunca etkisizdir. İşlem sürerken de düğmeler etkisizdir. |
| `bilesen/DurumParcalari.kt` `SahnePenceresi` | `disariKapatir: Boolean = true` (yeni): `DialogProperties(dismissOnClickOutside = disariKapatir)`. Düğme dizisi `FlowRow` olur (`Arrangement.End`, satır aralığı 6 dp). İsteğe bağlı `ust: (@Composable () -> Unit)?` (yeni): sol hizalı üçüncül düğme yuvası. | Birleştirme sorusu dışına dokunulunca ertelenmemeli (`AnaEkran`: `setCanceledOnTouchOutside(false)`). Üç düğme 320 dp'ye sığmaz. |
| `bilesen/AyarParcalari.kt` (yeni dosya) | Bu dosyaya `AyarSatiri` taşınır (bugün `ekranlar/KatmanYerTutuculari.kt` içinde `private`). Yanına `AnahtarSatiri` (yeni; satır + `Switch`, `Role.Switch`, `toggleable`) ve `UyariKarti` (yeni; `DurumSeridi` görünümünde, düğmesiz ya da tek düğmeli, çok satırlı metin) eklenir. | Ayarlar, yedek ve geçiş kartı bunları paylaşır. |
| `gezinme/Gezgin.kt` | `Hedef.Lisanslar` (yeni; anahtar `"lisanslar"`) eklenir; `Hedef.coz` bu anahtarı tanır. | Lisans metni uzun; ayrı katman gerekir. |

Yeni bir alt sayfa (bottom sheet) bileşeni gerekmez: bütün sorular `SahnePenceresi` ile sorulur.

---

## 1. Ayarlar ekranı

| | |
|---|---|
| Nereden | `Hedef.Ayarlar` (var). Bugün başındaki `YuvarlakDugme(Simgeler.Ayar)` açar (`BugunEkrani` `onAyarlar`). Katman, `SahneGezinme.gecisBicimi`'nin katman geçişiyle açılır. `SahneKok` içindeki `AyarlarYerTutucu` yerine `AyarlarEkrani` (yeni, `ekranlar/AyarlarEkrani.kt`) gelir. |
| Düzen | Başlık "Ayarlar" (`Sahne.yazi.ayrintiBasligi`, `heading`), sol üstte Geri (`YuvarlakDugme(Simgeler.Geri)`), sayfa payı `sayfaPayi(ust = 76.dp, alt = 40.dp)`. Bölümler sırasıyla: **Eren servisi** (§2), **Yedek** (dışa ve içe aktar, §3), **Otomatik yedek** (§4), **Bildirimler** (§9), **Hakkında**: "Açık kaynak lisansları" (§10). Bölüm başlığı için `AraBaslik` kullanılır. |
| Veri | `AyarlarDeposu` (yeni, `veri/AyarlarDeposu.kt`) arkada okur ve `StateFlow<AyarlarModeli>` (yeni) yayınlar. Okunanlar: `kip()`, `eslesmeDurumu()`, `baglantiAdresi()`, `baglantiDurumu()` ve `OtomatikYedek.gorunum(ctx)`. Bunlar `AyarCekirdegi` (yeni, §11) üzerinden okunur. Yeniden okuma tetikleyicileri: `Degisim.eslesme`, `Degisim.baglanti`, `Degisim.tumu` (koordinatör C), `onStart` ve bir işlemin bitişi. |
| Durumlar | Yükleniyor: bölüm başlıkları ve iskelet satırlar soluk çizilir, eylemler etkisizdir. Hata (çekirdek okunamadı): Eren servisi bölümünde `UyariKarti` gösterilir, metni "Durum okunamadı." (Sahne metni), "Yeniden dene" düğmesi yeniden okur; öteki bölümler çalışmayı sürdürür. Boş durum yoktur. |
| Hareket | Bölümler ilk açılışta `Sahne.hareket.kademe(i, 60, 140)` gecikmesiyle, 24 dp aşağıdan ve saydamdan gelir (`yay()` + `solma(220)`; SAHNE.md §5.6 içerik kademesi). Azaltılmış harekette (`azalt`) kademe yoktur, yalnız `solma()`. |
| TalkBack, yazı, 320 dp | Bölüm başlıkları `heading`. Satır tek odaktır: ad ve açıklama birlikte okunur. Satır yazı büyüdükçe uzar. 320 dp'de satır içi düğme (ör. "Bağlantıyı kopar") satırın altına iner. |
| Test | Robolectric (`SahneKosucusu`) + gerçek çekirdek (`Cekirdek.ac` geçici dosyayla, `AktarmaGercekTest` deseni). Eşleşmesiz kurulumda "Eren'e bağlan" görünür, "Bağlantıyı kopar" görünmez. `SahteSoket` (`GercekCekirdekTest`) ile eşleşip `esitlendi`'ye varan kurulumda tersi geçerlidir. Döndürmeden sonra açık pencere yerinde kalır. Roborazzi görüntüleri açık ve koyu temada, 320 dp'de ve yazı ölçeği 2'de alınır. |

---

## 2. Eren servisi bölümü: eşleştirme ve koparma

### 2.1 Satırın hâli

| Koşul (arkada okunur) | Gösterilen | Eylem |
|---|---|---|
| `eslesmeDurumu()` `EslesmeDurumu.Yok`, ya da `Reddedildi` ve `baglantiAdresi() == null` | Ad `EslestirmeMetinleri.BASLIK` ("Eren'e bağlan"); açıklama "Kayıtlar yalnız bu telefonda." (Sahne metni) | Eşleştirmeyi açar (§2.2) |
| `Bekliyor`, ya da kip `YEREL` iken adres var (bağlanıyor, birleştirme bekliyor, `DEPO_DEGISTI` sonrası) | Göstergenin kısa metni: `DurumGostergesi.birlestirmeyle(hesapla(...), bekleyen)` (§5.4) | `GecisMetinleri.KOPAR_DUGMESI` ("Bağlantıyı kopar"); birleştirme bekliyorsa ayrıca "Gözden geçir" (`BirlestirmeMetinleri.bekleyenDugmesi`, `denetle(zorla = true)`) |
| `Eslesti` ve kip `BAGLI` | Gösterge kısa metni + ayrıntısı (`Gosterge.ayrinti`) | "Bağlantıyı kopar" ve "Eşleşme ayrıntısı" (eşleştirme ekranını açar; kimlik ve "Eşleşmeyi kaldır" orada) |

### 2.2 "Eren'e bağlan": eşleştirme ekranı

- **Nereden:** Ayarlar satırı ve durum penceresindeki "Eşleştir" (`BugunEylemleri.eslestir`). Yerel kipte
  açılışta sorulmaz, Bugün'de de şerit olarak önerilmez (§14, S1).
- **U4'te:** eski View ekranı kalır (`kimlik/EslestirmeEkrani`). `SahneEtkinligi.eslestir()` onu
  `startActivityForResult(..., ISTEK_ESLESTIRME)` ile açar. Dönüşte `veri.bugun.yenile()` çağrılır;
  `RESULT_OK` geldiyse `BaglantiYoneticisi.simdiDene()` de çağrılır. Koordinatör notu
  `EslestirmeEkrani.ac` diyor, ama `ac` sonucu döndürmez (`startActivity`); bu yüzden mevcut yol kullanılır
  (§13, Ç3).
- **Sahne'ye taşıma (U4-H, isteğe bağlı, en son):** yeni katman `Hedef.Eslestirme` (yeni).
  - Mantık saf `EslestirmeMakinesi`'nden gelir: `isle(EkranDurumu, Olay)` → `Gecis(durum, komutlar)`,
    `yenidenKur`. Komutlar (`Komut.EslestirmeyiBaslat`, `BaglantiyiBaslat`, `ZamanlayiciKur`,
    `EslesmeyiKaldir`, `DurumuOku`) yeni `veri/EslestirmeDeposu.kt`'de arkada yürür. Bunlar
    `EslestirmeEkrani.komutuYurut`'un birebir karşılığıdır: önce `KeystoreKimlik.acikAnahtar()`, sonra
    `eslestirmeBaslat`, sonra `BaglantiYoneticisi.simdiDene()`.
  - Katman açıkken pencereye `FLAG_SECURE` konur, kapanınca kaldırılır (`DisposableEffect`). Alanlar
    kişiselleştirilmiş öğrenmeye ve otomatik doldurmaya kapalıdır.
  - `EkranDurumu` döndürmede VM'de korunur. Süreç ölümünde yeniden okunur (`Yukleniyor`), kod alanı
    saklanmaz.
  - Metinler: `EslestirmeMetinleri.ADIMLAR`, `veriHatasi`, `kodHatasi`, `hata`, `asama`, `adres`,
    `PARMAK_IZI_ACIKLAMASI`, `KALDIRMA_BASLIGI`, `KALDIRMA_ONAYI`, `KALDIR_DUGMESI`, `bilgi`.
  - Bu iş `kimlik/` mantığına dokunmaz; yalnız yeni bir görünüm yazılır. Ama güvenlik yüzeyi büyüktür
    (pano, `FLAG_SECURE`, zamanlayıcı). Bu yüzden U4'ün geri kalanından sonra yapılır.

### 2.3 "Bağlantıyı kopar"

| Adım | Ne olur | İşlev | İş parçacığı |
|---|---|---|---|
| 1 | Düğmeye dokununca önce sayı okunur | `baglantiDurumu().kuyrukta` (okunamazsa `null`) | arka |
| 2 | Onay penceresi açılır. Başlık `GecisMetni.baslik`, gövde `govde`; düğmeler `GecisMetinleri.VAZGEC_DUGMESI` ve `KOPAR_DUGMESI` (dolu) | `GecisMetinleri.koparmaOnayi(kuyrukta)` | ana |
| 3 | "Bağlantıyı kopar" seçilince düğmeler etkisiz olur ve "Koparılıyor…" yazar | `AyarCekirdegi.baglantiyiKopar()` → `KoparmaSonucu` | arka, tek seferlik |
| 4 | Sonuç penceresi açılır (tek "Tamam") | `GecisMetinleri.koparma(sonuc)` | ana |
| 5 | Aynı geçişin kartı yeniden çıkmasın diye geçiş gösterilmiş sayılır | `sonGecis()?.tsMs` okunur, sonra `DuraklamaBildirimi.gecisGosterildi(ctx, tsMs)` | arka |
| Hata | Pencere "Bağlantı koparılamadı" der (Sahne metni); gövdesi `KayitFormu.hataMesaji(e).mesaj`. Kip değişmez, satır yeniden okunur. | `CekirdekHatasi` | — |

- **Döndürme:** onay penceresinin açık olduğu bilgisi `rememberSaveable`'da tutulur. Sayı ve sonuç VM'de
  durur.
- **Süreç ölümü:** onay penceresi yeniden açılır ve sayı yeniden okunur. Sonuç penceresi kaybolur; bu
  durumda geçiş, sonraki açılışta §6'daki kart olarak söylenir. Adım 5 çalışmadan süreç öldüyse kayıp
  olmaz.
- **TalkBack:** onay penceresinin gövdesi baştan okunur. "Bağlantıyı kopar" düğmesi, kopmanın sonucunu
  açıklayan `onClickLabel` taşır.
- **Bileşen:** `SahnePenceresi`, `HapDugme(etkin)`.
- **Hareket:** pencere içeriği `scaleIn(yay(), 0.96f)` + `fadeIn(solma(200))` ile gelir (SAHNE.md `YAY`).
  Azaltılmış harekette yalnız `solma()`.
- **Test:** gerçek çekirdek ve `SahteSoket` ile `esitlendi`'ye kadar gidilir. Sonra "Bağlantıyı kopar"
  çağrılır. Beklenen: `kip()` `YEREL` olur, sonuç metni `GecisMetinleri.koparma` ile aynıdır,
  `DuraklamaBildirimi.gosterilenGecis(ctx)` `sonGecis().tsMs`'e eşittir ve kart çıkmaz. Kip yerelken
  "kopar" çağrılırsa metin "Bağlanma durduruldu" ya da "Bağlı değil" olur.
- **Kapı:** v3 kapısının 2. maddesi, onay metninin ertelenen işlemleri de saymasını ister
  (`koparmaOnayi(d: BaglantiDurumu)`). Bu imza Kol B'nin `92c4b91` commit'inde var, bu dalda yok (§13,
  Ç5). Gelince ona geçilir; şimdilik `koparmaOnayi(kuyrukta)` kullanılır.

---

## 3. Dışa ve içe aktarma (önizlemeli)

| | |
|---|---|
| Nereden | Ayarlar "Yedek" bölümünde iki satır: "Dışa aktar" ve "İçe aktar". Pencereler etkinlik düzeyinde çizilir (`AktarmaKatmani`, yeni, `ekranlar/AktarmaKatmani.kt`). Bu yüzden Ayarlar kapansa da açık pencere sürer. |
| Akış | Süreç tekili `AktarmaAkisi(AktarmaCekirdegi.Gercek(CekirdekErisimi.al(app)), AktarmaMetinleri(ZoneId.systemDefault()))`. Bu kurulum koordinatör notundaki 3a ile aynıdır. `CekirdekYuzu` kurucusu kullanılmaz, çünkü bellek kazancı yoktur. |
| Depo | `AktarmaDeposu` (yeni, `veri/AktarmaDeposu.kt`): `StateFlow<AktarmaGorunumu?>` yayınlar. Hâller: `Isleniyor(metin)` (yeni) ya da `Adim(AktarmaAkisi.Adim, belirtec)` (yeni). |

**Dışa aktar**

| Adım | İşlev | İş parçacığı |
|---|---|---|
| Seçici açılır; önerilen ad `AktarmaAkisi.onerilenAd(LocalDate.now())`, tür `AktarmaAkisi.MIME` | `CreateDocument` | ana |
| Dosyaya yazılır. Akış `contentResolver.openOutputStream(uri, "wt")` ile açılır. Hata olursa `DocumentsContract.deleteDocument(cr, uri)` yarım dosyayı siler. | `AktarmaAkisi.disaAktar(ac, basarisizsa)` | arka |
| `Adim.Bilgi` (başlık `disaBaslik`, metin `disaSonucu`) ya da `Adim.Hata` (`disaHataBaslik`, `hata(e, yazarken = true)`). Tek "Tamam". | — | ana |

**İçe aktar**

| Adım | İşlev | İş parçacığı |
|---|---|---|
| Seçici açılır | `OpenDocument(arrayOf(AktarmaAkisi.MIME))` | ana |
| "Dosya okunuyor…" yazar, ilerleme belirsizdir | `AktarmaAkisi.dosyaOku { cr.openInputStream(uri) ?: throw IOException() }` | arka |
| `Adim.Onay` gelirse önizleme gösterilir (aşağıda). Düğmeler: "Vazgeç" ve `Adim.Onay.dugme` ("İçe aktar"). `AktarmaMetinleri.yapilacakVar` yanlışsa akış zaten `Adim.Bilgi` döner, onay sorulmaz. | — | ana |
| "İçe aktar" seçilince "İçe aktarılıyor…" yazar | `AktarmaAkisi.onayla(adim)`. Adım hep geçilir; adımsız çağrı eski yoldur, kullanılmaz. | arka, tek seferlik |
| Dönen `Adim.Onay` (başlık `degistiBaslik`) önizlemenin yerine geçer: telefon bu arada değişmiştir. "İçe aktar" `ONAY_BEKLEME_MS` (1 sn) etkisiz açılır. Dönen `Bilgi` ya da `Hata` sonucu gösterir. | — | ana |
| "Vazgeç", geri tuşu ya da dışarıya dokunma | `AktarmaAkisi.vazgec()` | arka |

- **Önizlemenin görünümü:** `Adim.metin` satırlara bölünür.
  - İlk satır (tarih ve toplam) `govdeBuyuk` stilinde yazılır.
  - "• " ile başlayan satırlar madde olur.
  - "   – " ile başlayan satırlar girintili alt madde olur (`silinecek`, `geriYuklenecek`,
    `taslakOnaylanacak`, `taslagaDonecek`, `okunamayanRetListesine`).
  - Son satır (nereye yazılacağı) `etiket` stilinde, soluk renkte yazılır.
  - Metni metinden ayrıştırmak kırılgandır. B'den yapılı satır listesi istenir (§13, E4). O gelene dek bu
    bölme kuralı tek bir yardımcıda durur.
- **Döndürme:** adım VM'de durur ve pencere aynı adımla yeniden çizilir. Bekleyen dosya
  (`AktarmaAkisi.onayBekliyor`) süreç tekilindedir.
- **Süreç ölümü:** okunan dosya bellekteydi ve kaybolur. Onay penceresi geri gelmez, hiçbir şey yazılmamış
  olur. Seçici sonucu süreç ölümünden sonra gelirse okuma yeniden başlar. Etkinlik gerçekten kapanırsa
  (`onCleared`) bekleyen adım için `vazgec()` çağrılır.
- **Durumlar:**

  | Durum | Görünüm |
  |---|---|
  | Yükleniyor | `Isleniyor` |
  | Boş | `Adim.Bilgi`; metin "Telefona eklenecek ya da güncellenecek kayıt yok." ile biter |
  | Hata | `Adim.Hata`; metin `AktarmaMetinleri.hata` |
  | Başarı | `Adim.Bilgi`; metin `iceSonucu` ya da `iceSonucuKisa` |

- **Hareket:** pencere §2.3'teki gibi açılır. Adım değişince gövde `AnimatedContent` ile değişir
  (`fadeIn(solma(220))` / `fadeOut(solma(160))`; yer değiştirme yoktur). Azaltılmış harekette yalnız solma.
- **TalkBack:** madde satırlarının her biri ayrı okunur. Adım değişince gövde `liveRegion` ile duyurulur;
  "Telefon bu arada değişti" başlığı da duyurulur. İlerleme göstergesi "Dosya okunuyor" okunur.
- **320 dp ve büyük yazı:** gövde kaydırılır. Alt maddelerin girintisi 12 dp'dir.
- **Bileşen:** `SahnePenceresi(disariKapatir = true)` (dışarıya dokunmak vazgeçmektir) ve `HapDugme(etkin)`.
- **Test:**
  - Gerçek çekirdekle gidiş-dönüş: kayıt eklenir, `disaAktar` `ByteArrayOutputStream`'e yazar, boş
    çekirdeğe `dosyaOku` → `Onay` → `onayla` → `Bilgi`; kayıtlar aynıdır.
  - Önizleme ile onay arasında aynı çekirdeğe kayıt eklenir: `onayla` başlığı `degistiBaslik` olan bir
    `Onay` döner ve depo düğmeyi 1 sn etkisiz tutar.
  - Çift dokunuşta çekirdeğe tek `iceAktarBayt` gider.
  - `Isleniyor` sürerken döndürmede sonuç yeni çizime ulaşır.
  - `onCleared` `vazgec` çağırır.
- **Kapı:** ek dosyaları. `AktarmaAkisi` ve `OtomatikYedekci` varsayılan olarak `EkDeposu.Yok` alır.
  - Eki olan bir kaydın dışa aktarılması bütünüyle düşer: "ek dosyası telefonda yok".
  - Eki olan bir yedeğin içe aktarılması da düşer: `EkDeposu.Yok.yaz` hata atar.
  - Fotoğraf yazma kapı arkasında olduğu sürece bu yol açılmaz. Kapı açılmadan önce
    `aktarma.EkDeposu` → `ek.DosyaEkDeposu` uyarlayıcısı gerekir (§13, E1).

---

## 4. Otomatik klasör yedeği

| | |
|---|---|
| Nereden | Ayarlar'daki "Otomatik yedek" bölümü (`OtomatikYedekBolumu`, yeni, `ekranlar/OtomatikYedekBolumu.kt`). Başlık `OtomatikYedekMetinleri.baslik`, açıklama `aciklama`. |
| Veri | `OtomatikYedekDeposu` (yeni) arkada `OtomatikYedek.gorunum(ctx)` → `YedekGorunumu(durum, klasorAdi, erisimVar, sonYedekGunOnce, soylenmemis)` okur. Bölüm açılınca `OtomatikYedek.isiDenetleArkaPlanda(ctx)` çağrılır. Metinler `OtomatikYedekMetinleri(ZoneId.systemDefault())` sınıfındandır. |

**Gösterilenler**

| Parça | Kaynak |
|---|---|
| Aç/kapa anahtarı | `durum.acik`; `AnahtarSatiri` (yeni) |
| Klasör satırı | `klasorAdi` ya da `klasorSecilmedi` |
| Son yedek | `gunOnce(sonYedekGunOnce)`; altında soluk yazıyla `sonYedek(durum)` (tam an) |
| Uyarılar | `uyarilar(durum)`: her biri `UyariKarti`. Liste boşsa hiçbir şey çizilmez |
| Son hata | `sonHata(durum)`. `null` değilse UYARI tonunda kart gösterilir. `DOGRULANAMADI` de gösterilir; metni `sorun()`'dan gelir |
| Söylenmemiş sorun | `soylenmemis != null` ise en üstte kart: başlık ve metin `bildirim(soylenmemis, sonYedekGunOnce)`. Kart **ekranda görünür olunca** arkada `OtomatikYedek.soylendi(ctx, soylenmemis)` çağrılır (`LaunchedEffect(soylenmemis)`) |

**Eylemler**

| Eylem | İşlev | İş parçacığı | Not |
|---|---|---|---|
| Anahtarı aç | Klasör yoksa önce klasör seçici açılır. `klasorSecildi` doğru dönerse ardından `acKapat(ctx, true)` | arka | `acKapat` yanlış dönerse anahtar geri döner ve tost "Ayar kaydedilemedi." gösterilir (Sahne metni) |
| Anahtarı kapat | `OtomatikYedek.acKapat(ctx, false)` | arka | Bildirim de kalkar (mantıkta) |
| Klasör seç / değiştir | `klasorSecmeNiyeti()` → `OtomatikYedek.klasorSecildi(ctx, uri)` | arka | `klasorSecildi` belgesi ana iş parçacığını kabul ediyor, ama içinde `commit` var; arkada çağrılır. Yanlış dönerse tost "Klasör izni alınamadı." gösterilir (Sahne metni) |
| **Klasörü yeniden seç** | Klasör seç ile aynı | arka | Gösterim koşulu: `!erisimVar \|\| durum.sonHata == YedekSorunu.ERISIM_YOK`. O zaman klasör satırının düğmesi bu adı alır ve hata kartında da görünür |
| Şimdi yedekle | `OtomatikYedek.simdiYedekle(ctx) { s -> ... }` | Geri çağrı `ajanda-otomatik-yedek` iş parçacığında gelir; ana iş parçacığına aktarılır | Sonuç tostta gösterilir: `sonuc(s)`; `Basarisiz` sonuç hata tonunda. Ardından `gorunum` yeniden okunur. Klasör yoksa düğme etkisizdir |

- **İş parçacığı:** `gorunum` sağlayıcıya sorar, ana iş parçacığında çağrılmaz. Bütün `OtomatikYedek`
  yazmaları `SharedPreferences.commit` kullanır, bu yüzden hepsi arkada çağrılır.
- **Döndürme:** "Şimdi yedekle" sürüyor bilgisi ve sonucu VM'de durur.
- **Süreç ölümü:** deneme yedek iş parçacığında sürer ya da kesilir. Sonuç ayara yazıldığı için yeniden
  açılışta `gorunum` son hatayı ve son yedeği gösterir.
- **Durumlar:**

  | Durum | Görünüm |
  |---|---|
  | Yükleniyor | Satırlar soluk çizilir, anahtar etkisizdir |
  | Boş (klasör yok) | `klasorSecilmedi` ve "Klasör seç" |
  | Hata | `sonHata` kartı |
  | Başarı | `gunOnce` ve uyarı listesi |

- **Hareket:**
  - Anahtar, sistem `Switch` hareketiyle değişir.
  - Kart girişi ve çıkışı `AnimatedVisibility` ile olur: `expandVertically(oturma())` + `fadeIn(solma(220))`.
  - Azaltılmış harekette yalnız solma.
  - "Şimdi yedekle" sürerken düğme metni "Yedekleniyor…" olur ve dönen bir gösterge eklenmez.
- **TalkBack:** anahtar "Otomatik yedek, açık/kapalı" okunur. Hata kartı kendiliğinden duyurulmaz; ilk
  odakta okunur. "Şimdi yedekle"nin sonucu tostla, `Polite` olarak duyurulur.
- **320 dp:** klasör adı en çok 2 satır olur, sonra "…" gelir; düğme alta iner.
- **Bileşen:** `AnahtarSatiri`, `AyarSatiri`, `UyariKarti` (hepsi yeni, §0.1) ve `HapDugme`.
- **Test:**
  - `OtomatikYedekMetinleri` saf olduğu için görünüm metinleri birim testle sınanır.
  - Depo testi sahte `YedekGorunumu` dizileri kullanır. Denenecek koşullar: `erisimVar = false` →
    "Klasörü yeniden seç"; `sonHata = ERISIM_YOK` → "Klasörü yeniden seç"; `DOGRULANAMADI` → kart
    görünür; `soylenmemis` görünür olunca `soylendi` bir kez çağrılır.
  - SAF ve JobScheduler cihazda denenmedi (MIMARI D6, açık kalanlar). Cihaz denemesi koordinatöre bırakılır.

---

## 5. Birleştirme onayı ve bekleyen birleştirme şeridi

### 5.1 Nereden ve nasıl

- Soru **uygulamanın her yerinde** açılabilir. Bu yüzden birleştirme katmanı (`BirlestirmeKatmani`, yeni,
  `ekranlar/BirlestirmeKatmani.kt`) `SahneKok`'ta, `SahneGezinme`'nin üstünde çizilir.
- Depo: `BirlestirmeDeposu` (yeni, `veri/BirlestirmeDeposu.kt`). Süreç tekili
  `BirlestirmeAkisi(CekirdekBirlestirmesi(CekirdekErisimi.al(app)))` kullanır.
- Pencere kuralı `ekran/BirlestirmePenceresi` sınıfından gelir. Sınıf bugün `ekran/AnaEkran.kt` içinde
  `internal`'dır ve aynı modülde olduğu için doğrudan kullanılabilir. `AnaEkran.kt`'ye dokunulmaz; sınıf
  `AnaEkran` silinirken ayrı dosyaya taşınır.

| Tetik | Çağrı | İş parçacığı |
|---|---|---|
| `onStart` (`BugunDeposu.basla` ile birlikte) | `BirlestirmeAkisi.denetle()` | arka |
| Gözlemci: `BirlestirmeAkisi.ilgili(degisim)` | `denetle()`. Birikmesin diye `AtomicBoolean` sırası tutulur (`AnaEkran.birlestirmeSirada` deseni) | gözlemciden arkaya |
| Şeride, göstergeye ya da Ayarlar'daki "Gözden geçir"e dokunma | `denetle(zorla = true)` | arka |
| Her çağrıdan sonra | `sonBekleyen` okunur ve şerit ile gösterge için yayınlanır. Önizleme yeniden kurulmaz | arka → ana |

### 5.2 Pencere (soru)

`Adim.Onay` gelince `BirlestirmePenceresi.geldi(adim)` → `Is.Goster(adim, onayBeklet)` döner. Pencere:

- **Başlık ve gövde:** `adim.baslik` ve `adim.metin`. Gövde §3'teki bölme kuralıyla madde madde çizilir.
- **Düğmeler:**
  - `adim.onayDugmesi` ("Birleştir", dolu): `onayla(adim)`.
  - `adim.sonraDugmesi` ("Şimdi değil", çerçeveli): `simdiDegil(adim)`. "Birleştir"in yanında durur;
    güvenli kapatmadır.
  - `adim.vazgecDugmesi` ("Eşleşmeyi kaldır"): ayrı köşede, `ust` yuvasında, sol hizalı, çerçeveli.
    `kaldirmaIstendi` ile ikinci onaya geçer.
- **Dışarıya dokunmak** pencereyi kapatmaz (`disariKapatir = false`).
- **Geri tuşu** `geriBasildi(belirtec)` ile "Şimdi değil" sayılır.
- **`onayBeklet` doğruysa** "Birleştir" `BirlestirmePenceresi.ONAY_BEKLEME_MS` boyunca `etkin = false`
  kalır. Kural: kullanıcı dokunmak üzereyken pencere aynı yerde başka anlamlı bir düğmeyle yer
  değiştirmez.
- **Çerçeve kuralı (Compose eki):** "Birleştir"e basılınca `kapandi(belirtec)` çağrılır (tek seferlik), ama
  çerçeve kapanmaz. Düğmeler etkisizleşir ve "Birleştiriliyor…" yazar. Akıştan dönen adım aynı çerçevede
  gösterilir. Dönen adım `Onay` ise (plan değişmiş; başlık `degistiBaslik`) "Birleştir" yine 1 sn etkisiz
  açılır: `onayBeklet || cerceveAcikti` (`cerceveAcikti` yeni). Böylece onay eski adımla yapılırsa yeni soru döner ve yanlışlıkla
  onaylanmaz.

**İkinci onay ("Eşleşmeyi kaldır")**

| Parça | Kaynak |
|---|---|
| Başlık, gövde | `BirlestirmeMetinleri.vazgecOnayBaslik`, `vazgecOnayMetni` |
| Düğmeler | `geriDonDugmesi` → `soruyaDon(belirtec)` (soru yeniden açılır); `vazgecOnayDugmesi` → `vazgec()` (arka, tek seferlik) |
| Geri tuşu | "Geri dön" sayılır |
| Bu sırada yeni soru gelirse | `geldi()` `Is.Dokunma` döner. Pencere yerinde kalır, yalnız saklı soru güncellenir; "Geri dön" yeni soruyu açar |

**Sonuç ve kapanış**

- `Adim.Bilgi` ve `Adim.Hata` tek "Tamam" ile kapanır.
- `geldi(null)` `Is.Kapat` döndürürse açık soru kapanır ve tost `BirlestirmeMetinleri.soruKapandi`'yi
  gösterir.
- Soru açıkken bekleyen kalkarsa akış zaten açıklayan bir `Adim.Bilgi` döner: `zatenBaslik`/`zaten`,
  `koptuBaslik`/`koptu` ya da `belirsizBaslik`/`belirsiz`.

### 5.3 Bekleyen şerit

- **Yer:** Bugün'ün `durumSeritleri` bölümünde, eşleşme şeridinin yerinde.
- **Bileşen:** `DurumSeridi(b.serit, b.dugme, DurumTonu.UYARI, onDugme = { denetle(zorla = true) }, onGovde = aynı)`.
  `b`, `BirlestirmeAkisi.Bekleyen` değeridir ve `sonBekleyen`'den okunur.
- **Okunamadı:** `b.okunamadi` doğruysa metin `okunamadiSeridi`, düğme `yenidenDeneDugmesi`'dir
  ("Yeniden dene").
- **Ayarlar'da:** Eren servisi satırı aynı şeridi taşır (§2.1).
- **Hareket:** `ogeHareketi()` (`animateItem`; `solma(220)`, `oturma()`). Azaltılmış harekette hareket yok.

### 5.4 Gösterge

- Bugün başındaki `GostergeHapi`, `BugunDurumPenceresi` ve Ayarlar'daki Eren servisi satırı aynı kuralı
  kullanır: `DurumGostergesi.birlestirmeyle(hesapla(...), bekliyor = sonBekleyen != null && !sonBekleyen.okunamadi)`.
- `BIRLESTIRME_BEKLIYOR` ("Onay bekliyor") yalnız bekleyen **okunabildiyse** kullanılır.
- `okunamadi` doğruysa gösterge "Onay bekliyor" **demez**. Bugün buna karşılık gelen bir sabit yok
  (§13, E2). B'nin sabiti gelene dek U4'te `Gosterge("Okunamadı", BirlestirmeMetinleri().okunamadiSeridi, Ton.UYARI, Eylem.YOK)`
  kurulur.
- Durum penceresinde `BIRLESTIRME_BEKLIYOR` görünüyorsa başlık "Eren servisi: Onay bekliyor" olur ve
  düğme `bekleyen.dugme` → `denetle(zorla = true)`. Bu `AnaEkran.durumPenceresi`'nin karşılığıdır.

### 5.5 Koruma, test ve kapı

- **İş parçacığı:** akışın bütün yöntemleri arkada çağrılır. `sonBekleyen` ana iş parçacığından da
  okunabilir. `BirlestirmePenceresi` yalnız ana iş parçacığında kullanılır.
- **Döndürme:** `BirlestirmePenceresi` örneği ve açık adım VM'de durur; çerçeve aynı adımla yeniden çizilir.
  Belirteç yenilenir: eski belirtecin geç gelen kapanışı yok sayılır.
- **Süreç ölümü:** soru saklanmaz; `onStart`'ta `denetle()` onu yeniden kurar. "Şimdi değil" kalmaz:
  `BaglantiKusagi` süreç ölünce sıfırlanır ve aynı soru yeniden sorulur. Bu davranış kasıtlıdır
  (`BaglantiKusagi` belgesi).
- **TalkBack:**
  - Pencere açılınca odak başlığa gider.
  - "Kayıtlar bu arada değişti" başlığı `liveRegion = Assertive` ile duyurulur: sayılar değişti, kullanıcı
    bilmeli.
  - Etkisiz "Birleştir" "etkisiz" okunur; 1 sn sonra etkinleşir.
  - "Eşleşmeyi kaldır"ın `onClickLabel`'ı "geri alınamaz, onay ister" der.
- **320 dp ve büyük yazı:** üç düğme iki satıra dağılır: üstte "Eşleşmeyi kaldır", altta sağa yaslı
  "Şimdi değil" ve "Birleştir". Gövde kaydırılır; düğmeler hep görünür kalır.
- **Hareket:** ilk açılış §2.3'teki gibidir. Aynı çerçevede adım değişince gövde `AnimatedContent` ile solar.
  Azaltılmış harekette hepsi `solma()`'dır.
- **Test (gerçek çekirdek):** yerel kipte bir kayıt eklenir. Ardından `eslestirmeBaslat` →
  `baglantiAcildi(SahteSoket)` → `pair_result` → `auth_challenge` → `welcome{tam:true}` → `esitlendi`
  (`GercekCekirdekTest` deseni). Sonra:
  - `birlestirmeOnizlemesi()` doludur ve `denetle()` `Onay` döner.
  - "Şimdi değil" → şerit; `denetle()` `null` döner; `denetle(zorla = true)` yine `Onay` döner.
  - Önizlemeden sonra bir kayıt değişir ve eski adımla `onayla` çağrılır: başlığı `degistiBaslik` olan
    `Onay` döner, çerçeve "Birleştir"i 1 sn etkisiz tutar.
  - Doğru adımla onay → `kip() == BAGLI` ve `Bilgi(sonucBaslik)`.
  - "Eşleşmeyi kaldır" → ikinci onay → `vazgec()` → eşleşme silinir, kayıtlar aynıdır.
  - Önizleme okunamazsa (sahte `BirlestirmeCekirdegi` hata atar): şerit `okunamadiSeridi` gösterir,
    gösterge "Onay bekliyor" **göstermez**.
  - `BirlestirmePenceresiTest` saf kuralları zaten sınıyor; Compose çerçevesi ayrıca sınanır: çift dokunuş
    ve geri tuşunun "Şimdi değil" sayılması.
- **Kapı:** yok. Bu akış v3'e yazmaz.

---

## 6. Geçiş bildirimi kartı

| | |
|---|---|
| Nereden | Bugün'ün başında, `durumSeritleri`'nden önce bir kart (`GecisKarti`, yeni, `ekranlar/GecisKarti.kt`). `DEPO_DEGISTI` karttan ayrıdır: o geçiş `SahnePenceresi` ile açılır, çünkü mutlaka görülmesi gerekir (koordinatör E). |
| Veri | `GecisDeposu` (yeni). Tetikler: açılış (`onStart`) ve `Degisim.tumu`. Arkada `sonGecis()` ve `DuraklamaBildirimi.gosterilenGecis(ctx)` okunur. `GecisMetinleri.gosterilmeli(g, gosterilen)` doğruysa `GecisMetinleri.gecis(g)` → `GecisMetni(baslik, satirlar)` yayınlanır. |
| Gösterilince | Kart ya da pencere ilk kez **ekranda** çizilince (`LaunchedEffect(g.tsMs)`) arkada `DuraklamaBildirimi.gecisGosterildi(ctx, g.tsMs)` çağrılır. Bu hem işaretler hem duraklama bildirimini kaldırır. Kart, kullanıcı "Tamam" diyene dek VM'de kalır. |
| Eylem | "Tamam" kartı kapatır. Kart yalnız bilgidir: koparma ya da birleştirme düğmesi taşımaz. Birleştirme bekliyorsa şerit zaten altındadır. |

- **`DEPO_DEGISTI`:** başlık "Başka bir Eren servisi", gövde `depoDegistiSatirlari`'ndan gelir
  (`GecisMetinleri.gecis` içinde). Pencere dışarıya dokununca kapanmaz; tek "Tamam" vardır.
  - Sorun: duraklama bildirimi ve arayüz aynı `tsMs` deposunu paylaşıyor (`TercihGosterilenGecis`).
    Arka planda gösterilen kısa duraklama bildirimi bu geçişi "söylenmiş" sayar ve uygulamadaki pencere
    hiç açılmaz. Bu, "mutlaka gösterilir" kuralına aykırıdır (§13, E3).
  - B'nin çözümü gelene dek: `DEPO_DEGISTI` için arayüz kendi deposuna da bakar
    (`ajanda_sahne` tercihinde `arayuz_gecis_ts`, yeni). Pencere, `gecisGosterildi` çağrılmış olsa bile
    arayüz onu göstermediyse açılır.
- **Döndürme:** kart VM'de durur.
- **Süreç ölümü:** `gecisGosterildi` çağrıldıysa kart geri gelmez (söylenmiş sayılır). Çağrılmadan süreç
  öldüyse kart yeniden çıkar.
- **Durumlar:** geçiş yoksa ya da gösterildiyse kart çizilmez. `sonGecis()` hata verirse kart da çizilmez
  ve hata sessizdir; gösterge zaten hatayı söyler.
- **Hareket:** kart `ogeHareketi()` ile girer. Kapanırken `animateItem` solar ve alttakiler yerine oturur
  (`oturma()`). Azaltılmış harekette anlık.
- **TalkBack:** kart tek odaktır; başlık `heading`, satırlar sırayla okunur. Açılışta duyurulmaz, çünkü
  Bugün'ün başındadır. `DEPO_DEGISTI` penceresi açılınca odak başlığa gider.
- **320 dp:** satırlar sarar; kart uzar.
- **Bileşen:** `UyariKarti` (yeni) ve `SahnePenceresi`.
- **Test:** gerçek çekirdekle bağlı kipe gidilir, `baglantiyiKopar()` çağrılır. Beklenen:
  - `sonGecis().neden == KOPARMA` ve kart görünür.
  - Görünür olunca `gosterilenGecis == tsMs` olur.
  - Yeniden açılışta kart çıkmaz.
  - Bağlı kipte farklı `depo_id`'li `welcome` gelince `DEPO_DEGISTI` penceresi açılır. Duraklama bildirimi
    aynı `tsMs`'i yazmış olsa da açılır (E3 çözülene dek yeni anahtarla).
- **Kapı:** yok.

---

## 7. Bildirim izni anı

| | |
|---|---|
| Ne zaman | Yalnız iki anda. (1) Hatırlatmalı kayıt kaydedilince: `SahneEtkinligi.kaydedildi(s: FormSonucu.Kaydedildi)`, `s.hatirlatmaVar` doğruysa. (2) Uyarı şeridindeki "İzin ver"e dokununca (`HatirlatmaUyarilari.Cozum.IZIN_ISTE`). **Açılışta izin istenmez.** İlk kurulumda (`savedInstanceState == null`) `IzinPlani.isaretGuvenilirMi(this)` bir kez okunur; `AnaEkran.onCreate` aynısını yapıyor. |
| Karar | `IzinPlani.karar(IzinPlani.oku(this, IzinAni.KAYIT_KAYDEDILDI, s.hatirlatmaVar))`. Uyarıda `IzinAni.UYARIYA_DOKUNULDU` ve `hatirlatmaVar = false` verilir. `oku` ana iş parçacığından çağrılabilir. Hata atarsa: uyarı yolunda `ayarAc(u.sorun)` çağrılır, kayıt yolunda hiçbir şey yapılmaz (`AnaEkran.izinKarari` ve `uyariCoz` deseni). |
| `IzinKarari.Hicbiri` | Uyarı anındaysa `hatirlatmayiOku()`. |
| `IzinKarari.BildirimIzniIste` | `IzinPlani.bildirimIzniIste(this, ISTEK_IZIN)`. İşaret burada konur. Sonuç gelince `onRequestPermissionsResult` → `hatirlatmayiOku()` (var). |
| `IzinKarari.AyaraYonlendir` | `SahnePenceresi(k.baslik)` açılır, gövdesi `k.aciklama`. Düğmeler "Vazgeç" ve `k.dugme` → `ayarAc(k.sorun)` (var; `HatirlatmaDurumu.cozumNiyeti`). Kayıt anında `k.sorun == HatirlatmaSorunu.KESIN_ALARM_IZNI_YOK` ise önce `IzinPlani.kesinAlarmAciklandi(this)`. |

- **Kaldırılacak:** `SahneEtkinligi.uyariCoz`'un `IZIN_ISTE` dalındaki elle karar (`tercih` dosyası
  `ajanda_sahne` + `"izin_soruldu"`) ve `bildirimIzniIste()` (işaretsiz istek). İkisinin yerine yukarıdaki
  karar gelir. İşaret ancak bütün istekler `IzinPlani.bildirimIzniIste`'den geçerse güvenilir (`IzinPlani`
  belgesi). Eski işaret başka dosyada (`ajanda_ekran`) olduğu için bugünkü kod iki işaret tutuyor.
- **Döndürme:** ayara yönlendiren pencerenin kararı etkinlikte `rememberSaveable` ile değil, VM'de
  `mutableStateOf<IzinKarari.AyaraYonlendir?>` (yeni) olarak tutulur. Sistem izin penceresi kendi
  döndürmesini yönetir.
- **Süreç ölümü:** pencere kaybolur. Uyarı şeridi izni sormayı sürdürür.
- **Hareket, TalkBack, 320 dp:** §2.3'teki pencere kuralları geçerlidir.
- **Test:**
  - `IzinPlani` saf testleri var.
  - Robolectric: `hatirlatmaVar = true` ile kaydedilen form (SDK 33+, izin yok, hiç sorulmamış) →
    `requestPermissions` çağrılır ve `izin_soruldu` (`IzinPlani.BILDIRIM_SORULDU`) `ajanda_ekran`
    dosyasında doğrudur.
  - `hatirlatmaVar = false` → istek yok.
  - Açılış → istek yok.
  - Kalıcı ret durumunda (işaret var, gerekçe yok) uyarıya dokununca ayar penceresi açılır.

---

## 8. Bekleyen (ertelenen) değişiklikler — KAPI ARKASINDA

Bu bölümün hiçbir eylemi çekirdeğe bağlanmaz. Tasarlanır, sahte veriyle yazılır, bayrak kapalı kalır. Bayrak
`V3Kapisi(ertelenenAt = false, yenidenUygula = false)` (yeni; `veri/` altında, tek kaynak). Mevcut
`AyrintiBayraklari.ertelenenAt` da bu kaynaktan okunur. **Okuma serbesttir:** sayının ve işaretin
gösterilmesi kapıya takılmaz.

| Parça | Yer | Gösterilen | Eylem (bayrak açıkken) |
|---|---|---|---|
| Sayı satırı | `BugunDurumPenceresi`, "Gönderilemeyenler"in üstü | `baglantiYetenekleri().ertelenen > 0` ise "N değişiklik Eren servisinin güncellenmesini bekliyor" (Sahne metni). Toplamı `bekleyenMetni(kuyrukta, ertelenenIslem)` söyler | "Hepsini at" → onay penceresi → `ertelenenleriAt(null)` → dönen sayı tostta gösterilir ("N değişiklik gönderilemeyenlere taşındı") |
| Ayrıntı kartı | `ErtelenenKarti` (var) | `KayitGorunumu.ertelenen` | "Bekleyen değişikliği at" → `ertelenenleriAt(kayitId)` |
| Yeniden uygula | Ret satırı (`RetGirdisi.ertelenenAtildi`) | Satırın nedeni `BugunDenetleyici.retSatiri`'ndan gelir (var) | Aşağıdaki üç adım |

**Yeniden uygulamanın adımları** (`ertelenenGeriAlDenetimli(islemId, zorla)` → `ErtelenenGeriAlma{bulundu, uygulandi, degisen, cakisan, birlesen}`):

1. `zorla = false` ile çağrılır.
2. `!bulundu` ise tost: "Değişiklik artık listede yok."
3. `uygulandi` ise tost: "Yeniden uygulandı". `birlesen` boş değilse "N alan birleştirildi" eklenir.
4. `!uygulandi && cakisan.isNotEmpty()` ise pencere açılır: "Şu alanlar sonradan değişti: …; yeniden
   uygularsanız üstüne yazılır". Onaylanırsa `zorla = true` ile çağrılır ve ardından `birlesen` gösterilir.

- **Alan adları:** `cakisan` ve `birlesen` çekirdek alan adlarıdır (`simge`, `bolge`, `ekler`...).
  Kullanıcıya gösterilecek adlar için bir metin sınıfı gerekir (§13, E5). İmza değişebilir (koordinatör).
- **İş parçacığı:** arka ve tek seferlik. Sonuçtan sonra Bugün ve ret listesi yenilenir.
- **Döndürme ve süreç ölümü:** onay penceresi VM'de durur. Süreç ölünce kaybolur; hiçbir şey yazılmamıştır.
- **Test:** bayrak kapalıyken düğmeler hiç çizilmez (Robolectric). Bayrak açık sahte çekirdekle üç yol
  sınanır: `bulundu = false`, çakışma → `zorla = true`, doğrudan uygulandı.
- **Kapı:** v3 kapısının 1, 3 ve 4. maddeleri kapanınca ve koordinatör izin verince açılır.

---

## 9. Bildirimler satırı (Ayarlar)

- **Gösterilen:** Ayarlar'ın "Bildirimler" bölümü `BugunModeli.durum.hatirlatma` listesini gösterir
  (`HatirlatmaUyarilari.Uyari`; `baslik`, `aciklama`, `dugme`). Her uyarı bir `UyariKarti`'dır.
  Düğmesi `BugunEylemleri.hatirlatmaCoz(u)` ile çözümü açar.
- **Liste boşsa:** "Hatırlatmaları engelleyen bir sorun görünmüyor." (`BugunDurumPenceresi`'ndeki metin).
- **Veri:** veri Bugün deposundadır; ayrı okuma yapılmaz.
- **Hareket:** liste değişince kartlar solar. Azaltılmış harekette anlık.
- **Test:** sahte `HatirlatmaDurumu` ile kart ve düğme eşlemesi sınanır.
- **Kapı:** yok.

## 10. Açık kaynak lisansları

| | |
|---|---|
| Nereden | Ayarlar "Hakkında" → `Hedef.Lisanslar` (yeni katman; `ekranlar/LisanslarEkrani.kt`, yeni). Bugünkü `AyarlarYerTutucu`'daki satır içi açılma kaldırılır. |
| Gösterilen | `LISANS_METINLERI` (var; `R.raw.acik_kaynak_bilesenleri`, `lisans_apache_2_0`, `lisans_mpl_2_0`, `lisans_mit_zlib`, `ofl_bricolage_grotesque`). Toplam 47 KB metin. Her kaynak bir bölümdür; başlığı dosyanın ilk satırı olur. |
| Okuma | `openRawResource` bugün `remember` içinde, ana iş parçacığında yapılıyor. Bunun yerine `produceState` + `Dispatchers.IO` kullanılır. Gösterim `LazyColumn` ile, paragraf başına bir öğe: dev tek `Metin` büyük yazıda ölçümü yavaşlatır. |
| Durumlar | Yükleniyor: başlık ve boş alan. Hata: "Lisans metinleri okunamadı." (Sahne metni). |
| Hareket | Katman geçişi. İçerik kademesizdir. |
| TalkBack | Her bölüm başlığı `heading`; metin paragraf paragraf okunur. |
| Test | Beş kaynak açılır ve boş değildir. Bu, Play koşulu için bir duman testidir. |
| Kapı | Yok. |

---

## 11. Veri katmanı (yeni dosyalar)

| Dosya (yeni) | İçerik |
|---|---|
| `veri/AyarCekirdegi.kt` | Ayarların dar çekirdek yüzü (`BirlestirmeCekirdegi` deseni): `kip`, `eslesmeDurumu`, `baglantiAdresi`, `baglantiDurumu`, `baglantiYetenekleri`, `baglantiyiKopar`, `sonGecis`, `ertelenenleriAt`, `ertelenenGeriAlDenetimli`, ve `Gercek(c: Cekirdek)`. Bunlar UniFFI `Cekirdek` yöntemleridir. `CekirdekYuzu`'na dokunulmaz, çünkü B'nin `92c4b91`'i onu değiştiriyor ve çakışma çıkar. |
| `veri/Akislar.kt` | Süreç tekilleri: `birlestirme(ctx)` ve `aktarma(ctx)` |
| `veri/AyarlarDeposu.kt`, `BirlestirmeDeposu.kt`, `AktarmaDeposu.kt`, `OtomatikYedekDeposu.kt`, `GecisDeposu.kt` | Her biri `StateFlow` yayınlar. Hepsi VM'de kurulur ve `ajanda-ayarlar` yürütücüsünü paylaşır. Tostlar `bugun.tostKanali` üzerinden gider. Ayarlar ekranı kendi `TostAlani`'nı `TostKanaliniBagla` ile bağlar. |
| `veri/V3Kapisi.kt` | §8'deki bayraklar |

`SahneEtkinligi.Veri` bu depoları kurar. `onStart`/`onStop` çağrıları `BugunDeposu.basla`/`dur` yanında bu
depolara da dağıtılır. `onCleared` içinde `aktarma.vazgec()` çağrılır ve `ajanda-ayarlar` yürütücüsü
kapatılır.

---

## 12. Kodlama dilimleri

Paralel çalışacak agent'lar için dilimler aşağıdadır. Sıra: **U4-0** önce, A–F paralel, **U4-T** en son,
H isteğe bağlı.

| Dilim | Sahip olduğu dosyalar | Bağımlılık |
|---|---|---|
| **U4-0 Ortak** | `bilesen/Dugmeler.kt` (`HapDugme.etkin`), `bilesen/DurumParcalari.kt` (`SahnePenceresi`), `bilesen/AyarParcalari.kt`, `gezinme/Gezgin.kt` (`Hedef.Lisanslar`), `veri/AyarCekirdegi.kt`, `veri/Akislar.kt`, `veri/V3Kapisi.kt` | — |
| **U4-A Birleştirme** | `veri/BirlestirmeDeposu.kt`, `ekranlar/BirlestirmeKatmani.kt`; testleri | U4-0 |
| **U4-B Aktarma** | `veri/AktarmaDeposu.kt`, `ekranlar/AktarmaKatmani.kt`; testleri | U4-0 |
| **U4-C Otomatik yedek** | `veri/OtomatikYedekDeposu.kt`, `ekranlar/OtomatikYedekBolumu.kt`; testleri | U4-0 |
| **U4-D Ayarlar** | `ekranlar/AyarlarEkrani.kt`, `ekranlar/LisanslarEkrani.kt`, `veri/AyarlarDeposu.kt`; `ekranlar/KatmanYerTutuculari.kt` içinde `AyarlarYerTutucu` silinir, `LISANS_METINLERI` kalır; koparma akışı | U4-0. B ve C'nin bölüm bileşenlerini parametreyle alır. |
| **U4-E Geçiş ve izin** | `veri/GecisDeposu.kt`, `ekranlar/GecisKarti.kt`; izin anı kodu ayrı bir yardımcıda (`ekranlar/IzinAni.kt`, yeni) | U4-0 |
| **U4-F Metin ve gösterge** | `ekran/DurumGostergesi.kt` ("PC" temizliği, okunamadı göstergesi, E2 yerel karşılığı), `ekran/EkranMetinleri.kt` ve `ekran/Liste.kt` ("PC", `Gonderim`'in kipe uyması; S2); `DurumGostergesiTest`, `ListeTest`; `SahneMetinleriTest` bu üç dosyayı da tarar | Yok. Eski `AnaEkran` metinleri de değişir; koordinatöre haber verilir. |
| **U4-G Kapı** | `veri/ErtelenenDeposu.kt` (yeni); `BugunDurum.kt` içine bayraklı bölüm, U4-T ile sırayla | U4-0 |
| **U4-T Tümleştirme** (tek agent) | `SahneEtkinligi.kt` (depolar, izin anı, `isaretGuvenilirMi`, eski izin kodunun silinmesi), `SahneKok.kt` (katmanlar, `Hedef.Lisanslar`), `ekranlar/BugunEkrani.kt` (şerit, kart, gösterge, S1), `ekranlar/BugunDurum.kt` | A–G |
| **U4-H Eşleştirme (isteğe bağlı)** | `veri/EslestirmeDeposu.kt`, `ekranlar/EslestirmeKatmani.kt`, `Hedef.Eslestirme` | U4-T |

**Ortak noktalar:**

- `SahneKok.kt`, `SahneEtkinligi.kt`, `BugunEkrani.kt`, `BugunDurum.kt`: yalnız U4-T değiştirir. Öteki
  dilimler bunlara bağlanacak composable ve depo yüzlerini dışarı verir.
- `Dugmeler.kt`, `DurumParcalari.kt`, `Gezgin.kt`: yalnız U4-0 değiştirir.
- `DurumGostergesi.kt`: yalnız U4-F değiştirir. B oraya `BIRLESTIRME_BEKLIYOR` ekledi; E2 B'ye
  verilirse U4-F bekler.
- Sınır dışı: `AnaEkran.kt` (koordinatör kuralı), `kimlik/`, `aktarma/`, `birlestirme/`, `alarm/`, `ag/`
  mantığı. Eksik bir şey varsa B'den istenir (§13).
- Derleme ve test ancak makine kilidi boşken koşulur (`eren-derleme-kilidi`).

---

## 13. Mantık yüzeyinde eksik ya da çelişkili yerler

**B'ye gidecek istekler**

| No | Konu | İstek |
|---|---|---|
| E1 | `aktarma.EkDeposu` (özete göre) ile `ek.DosyaEkDeposu` (`ek_id`'ye göre; `yerlestir(ekId, veri, ozet)`) birbirine bağlı değil. `AktarmaAkisi` ve `OtomatikYedekci` varsayılan olarak `EkDeposu.Yok` alıyor. Eki olan kaydın dışa aktarılması ve otomatik yedeği bütünüyle düşüyor. | Uyarlayıcı ve kurulumu. v3 fotoğraf kapısı açılmadan önce gerekli. |
| E2 | Bekleyen birleştirme okunamadığında gösterge karşılığı yok: `DurumGostergesi.birlestirmeyle(g, bekliyor: Boolean)` bu durumu ayırmıyor. | `birlestirmeyle(g, b: BirlestirmeAkisi.Bekleyen?)` ya da `BIRLESTIRME_OKUNAMADI` sabiti. U4-F'nin yerel karşılığı geçicidir. |
| E3 | `DuraklamaBildirimi` ve arayüz aynı "gösterilen geçiş" deposunu paylaşıyor. Arka plan bildirimi geçişi söylenmiş sayınca uygulamadaki `DEPO_DEGISTI` penceresi açılmıyor. | Ayrı bir arayüz işareti (ör. `arayuzdeGosterildi`) ya da `gosterilmeli`'nin `DEPO_DEGISTI` için arayüz işaretine bakması. |
| E4 | `AktarmaAkisi.Adim.metin` ve `BirlestirmeAkisi.Adim.metin` tek dize. Madde ve alt madde ayrımı metinden ayrıştırılıyor. | İsteğe bağlı: `Adim` içinde `satirlar: List<Satir(metin, duzey)>`. |
| E5 | `ErtelenenGeriAlma.cakisan` ve `birlesen` çekirdek alan adları taşıyor; kullanıcıya gösterilecek ad yok. | Alan adı → Türkçe ad eşlemesi. C'nin alan kümesiyle birlikte yapılmalı. |
| E6 | `OtomatikYedekMetinleri` düğme ve tost metinlerini taşımıyor ("Klasör seç", "Klasörü yeniden seç", "Şimdi yedekle", ayar yazılamadı). | İsteğe bağlı. Yoksa Sahne kendi metnini kullanır; kural buna izin veriyor. |
| E7 | `OtomatikYedek` belgesinde "ayar ekranı yok, bildirim arayüz görünürken de gösterilir" yazıyor (`OtomatikYedekci.soyle` ve MIMARI D6). | Ayarlar ekranı gelince bu cümle güncellenmeli. Davranış değişmeyebilir. |
| E8 | `klasorSecildi`'nin belgesi "ana iş parçacığında çağrılabilir" diyor, ama işlev içinde `commit` (disk yazımı) var. | Belge düzeltilmeli ya da yazım arkaya alınmalı. U4 bu işlevi zaten arkada çağırır. |

**Bu dalda olmayan imzalar (Kol B `92c4b91`, ana dalda değil).** O commit gelince yeni imzalar kullanılır:

| Bu daldaki | `92c4b91`'deki |
|---|---|
| `GecisMetinleri.koparmaOnayi(kuyrukta)` | `koparmaOnayi(d: BaglantiDurumu)` ve `gonderilmeyenler` (v3 kapısı 2) |
| `CekirdekYuzu`'da yok | `CekirdekYuzu.retDuzelt` ve `ertelenenleriAt` |
| `EslestirmeMetinleri.KALDIRMA_ONAYI` | Sayılı `kaldirmaOnayi(kuyrukta, ertelenen)` |
| `AktarmaMetinleri`'nde `retBayat` | `retSonraDegisen` ve `retSinirAsan` |
| — | `YedekDurumu.sonKimlikler` |

`BirlestirmeAkisi`'nin bu daldaki hâli (Q1–Q6, `711ba89`) `92c4b91`'den yenidir. Birleştirme yapılırken
dikkat edilmelidir.

**Koordinatör notlarıyla çelişkiler (koddaki imza esas alınır)**

| No | Not | Kod | Karar |
|---|---|---|---|
| Ç1 | F: "AnaEkran.onStart açılış izin isteğini U kaldıracak" | `AnaEkran.onStart` artık izin istemiyor; `SahneEtkinligi` de istemiyor. Ama `SahneEtkinligi.uyariCoz` `IzinPlani`'ndan geçmiyor. | §7'de düzeltilir |
| Ç2 | A: `onayla()` / `simdiDegil()` adımsız | `onayla(adim: Adim.Onay)`, `simdiDegil(adim)`; `AktarmaAkisi.onayla(adim: Adim.Onay? = null)` | Hep adımla çağrılır |
| Ç3 | C: "Eren'e bağlan" → `EslestirmeEkrani.ac` | `ac` `startActivity` kullanıyor; `RESULT_OK` ve `simdiDene` kayboluyor | `SahneEtkinligi.eslestir()` (`startActivityForResult`) kullanılır |
| Ç4 | Notlar `DurumGostergesi`'ni bir yerde "U'nun" sayıyor; `SahneMetinleriTest` ise onu "Kol B'nin sırası" diye taramıyor | YOL-HARITASI 7.2: `ekran/**` U'nundur | U4-F alır; koordinatöre haber verilir |
| Ç5 | v3 kapısı 2: kaldırma ve koparma onayı ertelenenleri sayar | Bu dalda yok (`92c4b91`) | §2.3'te not edildi |
| Ç6 | B: "İlk açılışta eşleştirme sorulmaz; yerel kipte gönderim rozeti yok" | Bugün her açılışta "Eren servisiyle eşleşmedi" şeridini gösteriyor; gösterge "Eşleşmedi" (UYARI). `Liste.Gonderim.hesapla(adresVar, asama)` kip `YEREL` iken adres varsa `BEKLIYOR` rozeti veriyor. | S1, S2 |
| Ç7 | (Kol notları) Eski ekran metinleri | `DurumGostergesi.kt` (15), `EkranMetinleri.kt` (15), `Liste.kt` (5) dizede "PC" geçiyor. Sahne bunları gösteriyor: gösterge ayrıntısı, ret nedeni, rozet okunuşu. | U4-F |

---

## 14. Ürün kararı gereken açık sorular

| No | Soru | Önerilen varsayılan |
|---|---|---|
| S1 | Yerel kipte (eşleşme yok) Bugün'de "Eren servisiyle eşleşmedi" şeridi ve "Eşleşmedi" (UYARI) göstergesi kalsın mı? | Kalmasın. Gösterge hapı gizlenir, şerit çıkmaz. "Eren'e bağlan" yalnız Ayarlar'da durur (YOL-HARITASI 3.3: "eşleştirme ayarlarda isteğe bağlı"). |
| S2 | Kip `YEREL` iken eşleşme varsa (birleştirme bekliyor, `DEPO_DEGISTI`) kayıtlarda "bekliyor" rozeti görünsün mü? | Görünmesin; rozet yalnız `BAGLI` kipte. Şerit ve gösterge durumu zaten söylüyor. |
| S3 | Ayarlar'da hem "Bağlantıyı kopar" (`baglantiyiKopar`) hem eşleştirme ekranındaki "Eşleşmeyi kaldır" (`eslesmeyiKaldir`; ikisi de bağlı kipte koparma yapar, ikincisi ayrıca servisten kaldırma komutunu gösterir) dursun mu? | İkisi de kalsın. Ayarlar'da "Bağlantıyı kopar"; kaldırma komutu için "Eşleşme ayrıntısı" → "Eşleşmeyi kaldır". |
| S4 | Geçiş kartı Bugün'de mi gösterilsin, pencere olarak mı? | Kart (Bugün'ün başında, "Tamam" ile kapanır). `DEPO_DEGISTI` pencere olsun. |
| S5 | Eşleştirme ekranı U4'te Sahne'ye taşınsın mı? | Taşınmasın. View ekranı kalır; taşıma U4-H olarak en sona bırakılır. |
| S6 | İçe aktarma önizlemesinde dışarıya dokunmak vazgeçmek sayılsın mı? | Sayılsın: hiçbir şey yazılmaz, dosya yeniden seçilir. Birleştirmede sayılmaz. |
| S7 | "Şimdi yedekle" sonucu tost mu olsun, kart mı? | Tost (eylemsiz, 2200 ms, SAHNE.md §5.13). Hata ise hata tostu; `sonHata` kartı da kalır. |
