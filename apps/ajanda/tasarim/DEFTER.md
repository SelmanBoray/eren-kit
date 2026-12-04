# Defter: uygulamanın tamamı kâğıda geçer

> **GERİ ALINDI (2026-12-03 akşamı, kullanıcı kararı).** Kullanıcı Defter'li sürümü telefonunda görünce yazdı
> (kelimesi kelimesine): "ui stilini eskiye çevirsene tamamen yenisini beğenmedim". Hangi eskiye sorulunca seçtiği:
> Sahne dünkü görünüşüne döner (renkli levhalar, vektör çizimler); Kulis ve Ezber sayfası, Kulis'in baştan beri
> olduğu gibi kâğıtta kalır. Bununla `KULIS.md` §1.1'deki malzeme ayrımı (kâğıt yalnız Kulis tarafında) yeniden
> yürürlüktedir; aşağıdaki "kaldırıldı" ve "her yüzey kâğıt" hükümleri geçersizdir. Sahne'nin yüzleri `6363be7^`
> hâline döndü; 29 gravür ve kâğıt Sahne bileşenleri silindi; vektör çizim takımı, `LevhaRengi` ve patlama geri
> geldi. Kulis ve Ezber'in kullandığı kâğıt parçaları `ekran/sahne/kagit/` paketinde yaşar (yalnız Kulis tarafı).
> Bu belge tarih olarak kalır; yeni iş için sözleşme değildir.

Tarih: 2026-12-03. Dal: `ajanda-kulis`. Bu belge, Kulis'in malzemesinin (kâğıt, mürekkep, kalemler, gravür)
Sahne'nin bütün yüzlerine yayılmasının tasarım sözleşmesidir. Uygulama agent'ları (Kotlin/Compose) ve görsel
varlık agent'ı soru sormadan bu belgeyle çalışır.

Kullanıcı kararı (2026-12-03, kelimesi kelimesine): "kulisdeki stilimizi beğendim uygulamanın tamamına entegre
edelim bunu". Seçilen yol: "Hepsi kâğıda dönsün: levhalar Kulis'teki gibi 4 dp köşeli kâğıt karta döner, vektör
çizimlerin yerine kamu malı gravürler gelir (yaklaşık 30 görsel bulunup işlenir), renk yalnız kalem işaretlerinde
kalır. Uygulama tek bir defter gibi görünür. İki aşamada: önce yüzeyler ve bileşenler, sonra gravür takımı."
İkinci karar (aynı gün): eski View tabanlı ekranlar kaldırılacak, yeniden giydirilmeyecek.

## 0. Nasıl okunur

- **Öncelik**: bu belge, §16'daki tabloda adı geçen SAHNE.md ve KULIS.md bölümlerinin **yerine geçer**. Tabloda
  olmayan her şey (davranış, metin, veri, gezinme, ölçüler) o belgelerde yazdığı gibi kalır.
- **İşaretler**: **[K]** karar (bu belge verdi, tartışılmaz), **[Ö]** öneri (uygulayan daha iyisini bulursa
  gerekçesini commit iletisine yazarak değiştirebilir), **[?]** kullanıcıya sorulacak (§17).
- **Ölçüler** 390 × 844 dp ekrana göredir (içerik 358 dp); 320 dp kuralları §13'te.
- **Yollar**: `P` = `apps/ajanda/android/app/src/main/kotlin/dev/eren/ajanda/`, `R` =
  `apps/ajanda/android/app/src/main/res/`, `S` = `apps/ajanda/android/app/src/test/screenshots/`.
- Belgede geçen bütün karşıtlık sayıları yerel betikle (WCAG 2.x göreli parlaklık) hesaplandı (§3.4).

## 1. Bugünkü hâl (ekran görüntülerinden, 2026-12-03)

Kayıtlı görüntülere bakılarak (`S/sahne/bugun_normal_acik.png`, `bugun_yogun_acik.png`, `takvim_normal_acik.png`,
`form_saatli_acik.png`, `ayrinti_fotografli_acik.png`, `tarihsiz_dolu_acik.png`, `perde_dolu.png`,
`spot_isikta_acik.png`, `bagli_bugun_aksam_acik.png`, `S/kulis/kulis_tam_sayfa_dolu.png`, `kulis_dolu_koyu.png`,
`kulis_malzeme.png`):

- **Sahne**: saf beyaz zemin (gren neredeyse görünmüyor), dev doygun levhalar (kobalt, cam yeşili, hardal,
  pembe, domates), düz vektör çizimler, kalın siyah halka tamamlama düğmeleri, gri `yuz` hap'lar, siyah hap alt
  çubuk ve sarı artı. Besley başlık ve Ysabeau arayüz zaten Kulis'le ortak; yüzü ayıran şey yazı değil, **renk
  ve malzeme**. Form ekranın tamamını levha rengine boyuyor (hardal); Ayrıntı kapağı kobalt; Spot siyah kart
  üstünde kobalt levha; Perde lacivert panel üstünde renkli kare simgeler.
- **Kulis**: krem kâğıt dokusu, gravür kapak ve yırtık kenar, kâğıt kartlar (koçanlar) neredeyse görünmeyen
  gölgeyle, kırmızı damga, Kalam kenar notu, çetele, kurşun/mavi/kırmızı kalem çizgileri. Renk yalnız veri
  işaretlerinde (halkadaki grup renkleri, plan/sapma çizgileri).
- **Fark**: Sahne'den Kulis'e geçen kullanıcı başka bir uygulamaya geçmiş gibi olur. Bu belgenin işi bu farkı
  kaldırmak; Kulis'i kopyalamak değil, aynı defterin başka sayfalarını kurmak.

## 2. Birleşik kavram

### 2.1 Uygulama bir sahne amirinin defteridir [K]

Tiyatroda sahne amirinin (stage manager) **istem defteri** (prompt book) oyunun tek kaynağıdır: planlanan her
giriş kurşun ya da mavi kalemle işaretlenir, oyun oynanınca ne olduğu mürekkeple yazılır, sapmalar kırmızıyla
düzeltilir; arkasında provaların ve oyunların kaydı, kenarlarda notlar, cebinde biletler. Ajanda bu defterdir.
Her ekran defterin bir yeridir:

| Ekran / katman | Defterdeki yeri | Bir cümleyle |
|---|---|---|
| Bugün | **Günün sayfası** | Bugünün oyun planı: sıradaki giriş en büyük fişte, ötekiler altında. |
| Işık (Bugün başı) | Sayfanın üst kenarındaki saat cetveli | Günün nerede olduğu, mürekkeple "şimdi", mavi çentiklerle planlananlar. |
| Takvim | **Ay yaprağı** (repertuvar çizelgesi) | Basılı ay ızgarası; seçilen gün mavi kalemle daire içine alınmış. |
| Tarihsizler | **Arka kapak cebi** | Sırası sonra gelecekler: çizgili sayfaya yazılmış liste ve iliştirilmiş notlar. |
| Ayrıntı | **Açılmış fiş** | Bir işin kartı: üstte gravür ya da yapıştırılmış fotoğraf, altında yazılanlar. |
| Form | **Boş fiş** | Doldurulacak kart: seçenekler daire içine alınarak seçilir. |
| Spot | **Kenara iliştirilmiş not** | Suflörün "şimdi şunu yapsan?" fısıltısı, lamba altında. |
| Perde | **Perde iner** | Defterin tek tiyatro anı; kadife ve gravür fon kalır. |
| Kulis | **Arka sayfalar** | Gerçekleşenin kaydı (değişmez; yalnız ortak belirteçlere bağlanır). |
| Ayarlar, eşleştirme, yedek | **Defterin künye sayfası** | Kimin defteri, nereye eşlendiği, yedeği. |
| Tost | **Kenar fişi** | Altta beliren küçük kâğıt şerit. |
| Alt çubuk | **Cilt şeridi** | Defterin bez sırtı; sekmeler onun üstündeki kâğıt etiketler. |

### 2.2 Sahne ile Kulis arasında kalan fark [K]

Malzeme farkı **kalkar**. KULIS.md §1.1 tablosundaki "Sahne = düz renkli levha, vektör, yaylı; Kulis = kâğıt,
gravür, kâğıt hareketi" ayrımının yerine tek malzeme gelir. Kalan fark **zaman yönüdür**, ve malzemeyle değil
kalemle anlatılır:

- Sahne yüzleri (Bugün, Takvim, Tarihsizler, Form, Ayrıntı, Spot) **ileriye bakar**: işler fiştir, plan mavi
  kalemle yazılmıştır, gravürler büyüktür, yoğunluk düşüktür.
- Kulis **geriye bakar**: sayılar, halka, çetele, damga, kırmızı düzeltmeler. Kapak gravürü ve yırtık kenar
  Kulis'in imzası olarak kalır (Sahne'de yalnız Ayrıntı kapağında kullanılır; §6.5).

### 2.3 Kalemlerin anlamı uygulamanın tamamına genelleşir [K]

KULIS.md §1.1'deki üç kalem anlamı korunur ve bütün uygulamaya yayılır; dördüncü olarak kurşun kalem
"henüz kesin değil" anlamını alır:

| Kalem | Anlam | Sahne yüzlerinde nerede |
|---|---|---|
| **Mürekkep** (`murekkep`) | Gerçek, kesinleşmiş | İş başlıkları (onaylı iş), biten işin tiki ve üstü çizgisi, kullanıcının seçtiği şey (formda daire), "şimdi" işareti, birincil düğme |
| **Kurşun kalem** (`kursun`) | İkincil ya da henüz kesin değil | İkincil yazı; **taslak** (asistanın önerisi) bütünüyle kurşundur; formda **önerilen saat**; kenar notları |
| **Mavi kalem** (`maviKalem`) | Plan | Saatli işin saati, takvimde açık işin noktası ve seçili gün dairesi, Işık şeridinde planlanan işlerin çentiği, mezuranın ibresi ve okuması, artı (yeni plan) |
| **Kırmızı kalem** (`kirmiziKalem`) | Plandan sapma (olgu, yargı değil) | Saati geçmiş iş ("Geçti" etrafında el çizimi daire), önceki günlerden kalan işin "N gün geçti"si, gönderilemeyen değişiklik, hata notu |

Kurallar:
- Bir öğe aynı anda iki kalemle yazılmaz; ertelenen işte eski saat kurşunla üstü çizilir, yeni saat mavidir.
- Renk hiçbir zaman tek başına anlam taşımaz: her kalem işaretinin yanında sözü ya da biçimi vardır (§13.4).
- Kulis'in grup renkleri (sosyal, izle, oku, diğer) yalnız Kulis halkasında ve kadrosunda kalır; Sahne
  yüzlerine girmez. Perde'nin kadifesi (gerçek kumaş fotoğrafı) malzemedir, renk belirteci değildir; kalır.

## 3. Belirteçler

### 3.1 Renk [K]

Tek renk sınıfı `DefterRenkleri` (yeni, `P/ekran/sahne/tema/DefterRenkleri.kt`). Değerler KULIS.md §3.1'den
gelir; üç yeni belirteç eklenir. `Sahne.defter` erişimi; `Sahne.kulisRenk` aynı nesneyi döndürür (Kulis kodu
değişmeden çalışır; `KulisRenkleri` bir `typealias` ya da `DefterRenkleri`'nin alt kümesi olur).

| Belirteç | Açık | Koyu | Görevi | Kaynak |
|---|---|---|---|---|
| `kagit` | `#ECE6D6` | `#1C1A16` | Bütün ekran zeminleri (doku altında) | Kulis, genelleşir |
| `kagitKart` | `#E2DAC6` | `#26231D` | İş kartı, koçan, satır pulu, pencere, tost, mezura şeridi | Kulis, genelleşir |
| `aydinger` | `#F4F0E6` | `#201E1A` | **Taslak** kartının zemini (ince, yarı saydam kâğıt); fotoğraf baskısının kenarı | **yeni** |
| `murekkep` | `#23201B` | `#ECE4D2` | Ana yazı, tik, üstü çizgi, birincil düğme, cilt şeridi (alt çubuk) | Kulis |
| `kursun` | `#625C51` | `#A39B8A` | İkincil yazı, taslak, öneri, ikincil kenar | Kulis |
| `maviKalem` | `#2D4FA0` | `#93A9EE` | Plan işaretleri (§2.3) | Kulis |
| `kirmiziKalem` | `#B32638` | `#F08A96` | Sapma işaretleri (§2.3) | Kulis |
| `cizgi` | `#CFC6B1` | `#3F3A30` | Çizgili sayfa çizgisi, kart kenarı (1 px), takvim hafta çizgisi | **yeni** |
| `oluk` | `#DDD5C3` | `#2E2B24` | Kulis halkasının boş izi; Sahne'de iskelet çizgileri | Kulis |
| `golge` | `#3A2E1A` %35 | `#000000` %35 | Kâğıt gölgesi | Kulis |
| `cilt` | = `murekkep` | = `murekkep` | Alt çubuğun zemini (koyu temada açık şerit olur, bugünkü `s-ink` davranışı) | **yeni ad** |
| `ciltYazi` | = `kagit` | = `kagit` | Cilt üstündeki yazı ve simge | **yeni ad** |

**Ölen Sahne belirteçleri [K]**: `LevhaRengi` ve `LevhaTakimi` (sekiz levha takımı), `SahneRenkleri.vurgu` /
`vurguUstu` (sarı artı), `foto-perde`, Işık'ın gök tonları (zemin rengi olarak). `SahneRenkleri`'nin kalan alanları
birinci dilimde (D0) defter değerlerine **eşlenir** ve sonra yavaşça kaldırılır, böylece henüz dönüştürülmemiş her
çağrı yeri ilk günden kâğıt tonunda görünür:

| `SahneRenkleri` alanı | Aşama 1'de eşlendiği değer |
|---|---|
| `zemin` | `kagit` |
| `yuz` | `kagitKart` |
| `murekkep` | `murekkep` |
| `soluk` | `kursun` |
| `cizgi` | `cizgi` |
| `vurgu` | `kagit` (artı etiketi; §6.11) |
| `vurguUstu` | `maviKalem` |
| `perde` | `murekkep` %50 (açık) / `#000000` %60 (koyu) |

`LevhaRengi` enum'u D0'da silinmez: sekiz değerin `takim(koyu)` işlevi aynı kâğıt takımını döndürür (`zemin =
kagitKart`, `figur = murekkep`, `koyuAyrinti = murekkep`, `acikAyrinti = kagit`, `yazi = murekkep`). Böylece 40'a
yakın çağrı yeri derlenir ve aynı anda kâğıda döner; enum aşama 2'nin sonunda (G2b) kaldırılır.

### 3.2 Yazı [K]

Yazı takımı değişmez (Besley başlık, Ysabeau Office arayüz ve rakam, Kalam el yazısı; KULIS.md §2). Ölçek
SAHNE.md §2.2 ve KULIS.md §2.5'teki gibi kalır. Değişen yalnız **Kalam'ın görevi**:

- Kalam yalnız **kenar notu** içindir: durum notları ("asistan önerdi", "geçti", "ertelendi", "spot sende"),
  bitiş saati ("14:28"), Spot ve izin anı fısıltıları. Başlıkta, düğmede, saat okumasında, form alanında
  Kalam **kullanılmaz**.
- Kart başına en çok **bir** Kalam notu. Not −2° ile −4° arası sabit eğimle yazılır (kayıt kimliğinden tohum).
- Kalam notu `elNotuKucuk` (16 sp) en küçüğüdür; 14 sp'ye inmez (el yazısı küçükte okunmaz).
- Saat ve sayılar her yerde Ysabeau Office `tnum` (Besley `tnum` kusuru, KULIS.md §2.4).

### 3.3 Köşe, gölge, doku, eğim [K]

| Belirteç | Değer | Nerede |
|---|---|---|
| `kose` | **4 dp** | Her yüzey: kart, satır pulu, düğme, tost, pencere, alt çubuk, mezura şeridi, etiket. SAHNE.md'nin 26 / 20 / 14 / 34 dp köşeleri ve tam yuvarlak hap'lar ölür. |
| `daire` | tam daire | Yalnız simgeli düğme (`YuvarlakDugme`), tamamlama dairesi, takvim noktaları. |
| `golge1` | `shadow(2.dp)`, `golge` rengi | İş kartı, koçan, satır pulu |
| `golge2` | `shadow(3.dp)` | Büyük (sıradaki iş) kartı, Spot kartı |
| `golge3` | `shadow(6.dp)` | Alt çubuk, tost |
| `golge4` | `shadow(8.dp)` | Pencere (`SahnePenceresi`) |
| Taslak | gölge **yok** | Aydınger kâğıdı masaya yapışık durur. |
| Kart kenarı | 1 px `cizgi` | Kart ile zemin arasındaki karşıtlık 1.12; kenar ve gölge birlikte sınırı çizer (§3.4). |
| `kagitDokusu` | `KulisMalzeme.kagitDokusu` | **Bütün ekran zeminleri** doku 1.0 (Kulis gibi). `sahneGreni` kalkar. |
| Kart dokusu | doku 0.5 + **kayma** | Her kartın dokusu kayıt kimliğinden türetilen sabit `Offset(0..511, 0..511)` ile kaydırılır; yan yana kartların deseni aynı olmaz (tekdüzeliği kıran bedava ayrıntı). |
| Eğim | büyük kart ±0.6°, öteki kartlar 0° | Listede eğik kartlar dağınık görünür; tek nesneler (büyük kart, boş gün gravürü −1.5°, fotoğraf baskıları ±1.3°, Kalam notları −2…−4°) eğilir. Eğim kayıt kimliğinden sabit tohumla; her açılışta aynı. |

### 3.4 Karşıtlık (ölçüldü) [K]

Betik: WCAG 2.x göreli parlaklık; saydam renkler alttaki zeminle karıştırılarak ölçüldü. Metin için en az 4.5,
büyük metin ve arayüz öğesi için 3.0.

| Çift | Açık | Koyu | Durum |
|---|---|---|---|
| `murekkep` / `kagit` · `kagitKart` · `aydinger` | 13.03 · 11.65 · 14.26 | 13.73 · 12.38 · 13.15 | iyi |
| `kursun` / `kagit` · `kagitKart` · `aydinger` | 5.32 · 4.76 · 5.82 | 6.30 · 5.68 · 6.03 | iyi (taslak başlığı aydınger üstünde kurşun: 5.82 / 6.03) |
| `maviKalem` / `kagit` · `kagitKart` · `aydinger` | 6.16 · 5.51 · 6.74 | 7.57 · 6.83 · 7.25 | iyi |
| `kirmiziKalem` / `kagit` · `kagitKart` · `aydinger` | 5.18 · 4.64 · 5.68 | 7.26 · 6.55 · 6.96 | iyi (en düşük: kart üstünde kırmızı 4.64) |
| `murekkep` %84 / `kagitKart` (Kalam bitiş saati) | 7.64 | 9.12 | iyi |
| `ciltYazi` / `cilt` (alt çubuk seçili) | 13.03 | 13.73 | iyi |
| `ciltYazi` %72 / `cilt` (seçili olmayan sekme) | 7.42 | 6.07 | iyi |
| `cilt` / `kagit` (alt çubuğun zeminden ayrılması) | 13.03 | 13.73 | iyi |
| artı etiketi (`kagit`) / `cilt` | 13.03 | 13.73 | iyi (Sahne'de koyu temada 1.39'du; sorun kapanır) |
| `maviKalem` artı / artı etiketi | 6.16 | 7.57 | iyi |
| `kagit` yazı / `murekkep` dolu düğme | 13.03 | 13.73 | iyi |
| Gravür ikili ton (`GravurKoyu` / `GravurAcik`) | 11.65 | 8.28 (×0.82) | iyi |
| Gravür plakası (×0.82) / koyu `kagitKart` | (açıkta plaka kart rengindedir) | 7.48 | koyu temada plaka karttan açıkça ayrılır |
| Taslak gravürü (kurşun %70 / `aydinger`) | 3.09 | | süs; ≥ 3 |
| `kursun` %70 / `kagitKart` (dekoratif çentik) | 2.75 | 3.53 | yalnız süs; anlam taşıyan çentik tam opak çizilir |
| `kagitKart` / `kagit` (kart kenarı) | 1.12 | 1.11 | **zayıf**: kart sınırı 1 px `cizgi` kenar + gölgeyle çizilir; kartın anlamını yazısı taşır |
| `cizgi` / `kagitKart` · `kagit` | 1.22 · 1.36 | 1.39 · 1.54 | süs (çizgili sayfa); anlam taşımaz |
| `aydinger` / `kagit` | 1.09 | 1.04 | taslak zemini tek başına ayırt edilmez; ayıran **kesikli kurşun kenar** (kurşun/kâğıt 5.32 / 6.30) ve "asistan önerdi" notudur |
| `kagit` yazı / beyaz fotoğraf üstünde %62 mürekkep perde | 3.69 | | **yetersiz**; bu yüzden fotoğraf üstüne yazı **yazılmaz** (§5.6) |
| Aynı, %70 perde | 4.81 | | Ayrıntı kapağında üst düğmelerin arkası için yeterli |

### 3.5 Hareket belirteçleri [K]

| Ad | Bugün | Defter'de | Not |
|---|---|---|---|
| `SahneHareket.yay()` | sönüm 0.65, sertlik 200 | **sönüm 0.82, sertlik 240** (= `KulisHareket.KAGIT_*`) | Kâğıt sekmez; hafifçe oturur. Bütün çağrı yerleri D0'da kendiliğinden değişir. |
| `yayHizli()` / `basma()` | 0.65 / 300 | 0.85 / 320 | Basınca kart %97'ye iner, bırakınca döner. |
| `oturma()` | 0.8 / 220 | değişmez | |
| `kagit()`, `notDusme()`, `damgaIn()`, `yazilis()` | Kulis | **genelleşir** | Kalam notu `notDusme`, tik ve üstü çizgi `yazilis`. |
| `murekkepleGecme` | yok | **yeni**: 600 ms, `YUMUSAK` eğri, 120 ms gecikme | Taslağın onaylanması (§7.3). |
| `kalemIzi` | yok | **yeni**: 220 ms, `ACILIS` eğri | El çizimi daire, elips, alt çizgi, üstü çizgi çizilişi. |
| Döngüsel hareketler (köpük, buhar, pırıltı) | var | aşama 1'de kalır; **aşama 2'de ölür** | Gravürde parça yoktur. |

## 4. Kâğıt bileşenleri (D0'ın kurduğu ortak takım)

Kulis malzemesinin ortak parçaları `P/ekran/sahne/kulis/KulisMalzeme.kt`'den yeni `P/ekran/sahne/bilesen/Kagit.kt`'ye
taşınır (`KagitKart`, `kagitDokusu`, `YirtikKenar`, `KocanKenari`, `Gravur`, `gravurSuzgeci`, `KulisKose`); Kulis
dosyası bunları içe aktarır. Yeni bileşenler:

### 4.1 Kalem izleri (`bilesen/KalemIzleri.kt`, yeni) [K]

Kodla çizilir (KULIS.md §3.2'deki "kodla yalnız veri ve arayüz" kuralı: bunlar arayüz işaretidir). Hepsi el
çizimi titrekliğini **sabit** bir yoldan alır: yol, kayıt ya da öğe kimliğinden tohumlanan küçük bir sapma
(çevre boyunca 6 nokta, her biri ±0.6 dp) ile bir kez kurulur ve önbelleğe alınır. Her açılışta aynı.

| İz | Ölçü | Kullanım |
|---|---|---|
| `ElDairesi` | çap 42 / 46 dp, çizgi 2 dp, başlangıç ve bitiş 8° üst üste biner (kalem kalkmamış görünür) | Tamamlama dairesi (renk `murekkep`; taslakta yoktur) |
| `ElTiki` | 22 dp, çizgi 2.6 dp, yuvarlak uç | Tamamlanınca dairenin içine `yazilis` ile çizilir |
| `ElElipsi` | hedefin 10 dp dışından, çizgi 2 dp | Takvimde seçili gün (`maviKalem`), formda seçili seçenek (`murekkep`), "Geçti" (`kirmiziKalem`) |
| `ElAltCizgisi` | 2 dp, hafif yay (orta 1 dp aşağıda) | Alt çubukta seçili sekme, Ayrıntı sekmeleri, bugünün takvim numarası |
| `ElUstuCizgisi` | 1.5 dp, metnin x-yüksekliğinin ortasından, ±0.8 dp dalga | Biten işin adı, ertelenen işin eski saati |
| `Centik` | 1.5 dp × 10 dp dikey | Işık şeridinde plan çentiği, takvimde çetele |

### 4.2 Düğmeler (`bilesen/Dugmeler.kt` yeniden) [K]

| Düğme | Bugün | Defter'de |
|---|---|---|
| Birincil (`HapDugme(dolu)`, "Ekle", "Bitti", "Onayla", "Bugüne al") | tam yuvarlak hap, `s-ink` dolu | **4 dp köşe**, `murekkep` dolu, `kagit` yazı (`etiket` 650); boy 48 (alt sabit düğmeler 56 / 58) |
| İkincil ("Vazgeç", "Başkası", "Bitiş ekle") | hap, 2 dp çerçeve | 4 dp köşe, **1.5 dp `murekkep` çerçeve**, zemin yok (Kulis "İzin ver" düğmesi, `kulis_malzeme.png`) |
| Metin bağlantısı ("Gün dökümünü oku", "Geri al") | yok / tost içinde | Ysabeau 600, `murekkep`, 1 dp alt çizgi 3 dp aşağıda (Kulis deseni) |
| `YuvarlakDugme` (kapat, ayar, ok) | `s-yuz` dolu daire | daire, **`kagitKart` + 1 dp `cizgi` kenar**, simge `murekkep`; resim üstünde (kapak, Spot) `murekkep` %55 dolgu ve `kagit` simge (Kulis kapak düğmeleri) |
| Etkisiz | %38 saydam | aynı (AYARLAR.md §0.1) |

Dokunma alanı her düğmede en az 48 dp (`minimumInteractiveComponentSize`).

### 4.3 Kâğıt yüzeyler [K]

- **Sayfa**: `kagitDokusu()` tam ekran. Bölüm başlıkları ("Önceki günlerden kalan", "Bitenler", "Notlar")
  `etiket` 600 `kursun` olarak kalır.
- **Çizgili sayfa** (`CizgiliSayfa`, yeni): liste kabı; her satırın altında 1 px `cizgi`, satırın sol
  boşluğuyla hizalı başlar, sağda sayfa kenarına kadar gider. Satırların kendi zemini **yoktur** (kart değil,
  defter satırı). Tarihsizler, yoğun gün sırası, Ayarlar ve Silinenler bunu kullanır.
- **Not kâğıdı** (`NotKagidi`, yeni): `kagitKart` + üst kenarda `YirtikKenar` (Kulis izin notu,
  `kulis_malzeme.png`); izin anı, hata, Tarihsizler'deki notlar, birleştirme şeridi.
- **Koçan** (`Kocan`, var; Kulis): delikli kenarlı kâğıt; biten işler (§5.5) ve eşleştirme kodu.
- **Pencere** (`SahnePenceresi`): `kagit` + doku, 4 dp, `golge4`, başlık Besley `kartBaslik`, düğmeler sağa yaslı.

## 5. İş kartı (eski levha)

`bilesen/Levha.kt`'nin yerine `bilesen/IsKarti.kt` (yeni). Mozaik düzeni, biçimler, en/boy oranları, sıralama ve
yoğun gün eşikleri **değişmez** (SAHNE.md §3.2, §9); değişen kartın kendisidir.

### 5.1 Ortak yapı [K]

```
┌─────────────────────────────────────┐  4 dp köşe, kagitKart + doku 0.5 (kaymalı), 1 px cizgi kenar, gölge
│ 14:45            (Kalam not)    ( ) │  baş satırı: saat (maviKalem) ya da gün bölümü (kursun); el dairesi
│   ┌─────────────────────────────┐   │
│   │          gravür             │   │  plaka: 1 px kursun %35 plaka izi, içinde 8 dp pay
│   └─────────────────────────────┘   │
│ Arabayı yıkat                       │  başlık Besley, murekkep
│ 25 dakika sonra · İş yeri           │  alt satır Ysabeau, kursun
└─────────────────────────────────────┘
```

- **Plaka** [K]: gravürün oturduğu alan. Çevresinde 1 px `kursun` %35 dikdörtgen (asıl gravürlerdeki **plaka
  izi**, platemark); gravür plakaya `ContentScale.Fit` ile 8 dp payla oturur. Açık temada plakanın içi kartla
  aynı renktir (gravür doğrudan karta basılmış); koyu temada plaka açık kâğıttır (×0.82; KULIS.md §3.1 kuralı)
  ve karta yapıştırılmış bir baskı gibi durur.
- **Başlık** her zaman kâğıdın üstündedir; görselin (gravür ya da fotoğraf) **üstüne yazı yazılmaz** [K]. Bu
  kural SAHNE.md'nin fotoğraf perdesi sorununu (§3.4'te 3.69) kökten kaldırır.
- **Saat** baş satırının solunda: saatliyse "14:45" (Ysabeau 600 15 sp, `maviKalem`, `tnum`); aralıklıysa
  "13:00–21:00"; gün bölümlüyse "Akşam" (`kursun`). Alt satır SAHNE.md'deki zaman/yer satırıdır, `kursun`.
- **Tamamlama dairesi**: `ElDairesi`, `murekkep`; ölçü ve yer SAHNE.md §3.2 tablosundaki gibi (büyük ve geniş
  46 dp sağ-alt 12 dp; kare ve şerit 42 dp sağ-üst 10 dp). Ayrı dokunma hedefidir.

### 5.2 Biçimler [K]

| Biçim | En/boy (en az) | Plaka (üst, sağ, alt, sol; kartın yüzdesi) | Yazı | Daire |
|---|---|---|---|---|
| **büyük** (sıradaki iş) | 1 : 0.84 (358 × 301) | %15, %8, %34, %8 | alta yaslı; iç 16 / 68 / 16 / 18; `levhaBuyuk`, en çok 3 satır | 46 dp sağ-alt |
| **kare** | 1 : 1.2 (174 × 209) | %24, %10, %40, %10 | alta yaslı; iç 14; `levhaKare`, en çok 3 satır | 42 dp sağ-üst |
| **geniş** | 1 : 0.52 (358 × 186) | %12, %4, %12, %54 (sağ yarı) | sol yarı, üste yaslı; iç 16 / %50 / 62 / 18; `levhaGenis` | 46 dp sağ-alt |
| **şerit** (takvim) | 1 : 1.08, genişlik %64 | kare ile aynı | kare ile aynı | 42 dp sağ-üst |
| **satır** (yoğun gün, tarihsiz) | 64 dp en az | 44 dp kare **pul** (kâğıt kart, plaka izi yok, gravür kırpılmış) | ad `satirAd`, alt satır `kursun` | 42 dp sağ |

Büyük kart ±0.6° eğilir (§3.3); `golge2`. Kare, geniş, şerit `golge1`, eğimsiz. Satırın kendi kartı yoktur;
çizgili sayfa satırıdır (§4.3), yalnız pulu kâğıt karttır.

### 5.3 Durumlar [K]

| Durum | Zemin ve kenar | Gravür | Başlık | Baş satırı / not | Daire |
|---|---|---|---|---|---|
| **Onaylı, açık** | `kagitKart`, 1 px `cizgi`, gölge | mürekkep ikili ton | `murekkep` | saat `maviKalem` | `ElDairesi` boş |
| **Sıradaki** | büyük biçim, `golge2`, ±0.6° | büyük plaka | `murekkep` | saat + "N dakika sonra" (gün cümlesiyle aynı metin, değişmez) | 46 dp |
| **Taslak** (asistan önerisi, onay bekliyor) | **`aydinger`**, **1.5 dp kesikli `kursun` kenar** (5 / 4 dp), **gölge yok** | **kurşun kipi**: siyah → `kursun`, beyaz → `aydinger`, %80 opak | **`kursun`** | Kalam "asistan önerdi" (`kursun`, −3°); alt satır "Asistan önerdi, bugün, tüm gün" metni değişmez | yok; yerine "Onayla" (birincil) ve "Vazgeç" (ikincil) |
| **Tamamlanmış** (takvim şeridi, Ayrıntı) | onaylı gibi | soluk: siyah → `kursun`, kontrast ×0.5 | `kursun` + `ElUstuCizgisi` (`murekkep`) | Kalam bitiş saati "14:28" (`murekkep` %84; yalnız KULIS.md §17'deki kesin bitişte) | dolu: `ElDairesi` + `ElTiki` |
| **Gecikmiş** (saati geçmiş, açık) | onaylı gibi | mürekkep | `murekkep` | saat `maviKalem` + sağında **"Geçti"** `kirmiziKalem` Ysabeau 600 14 sp, çevresinde `ElElipsi` (`kirmiziKalem`) | boş |
| **Önceki günlerden kalan** | satır (KalanKarti) | pul | `murekkep` | "Sal 10 Mar" `kursun` · "2 gün geçti" `kirmiziKalem` (metin aynı) | boş |
| **Ertelenmiş** | onaylı gibi | mürekkep | `murekkep` | eski saat/tarih `kursun` + `ElUstuCizgisi`, yanında yeni saat `maviKalem`; varsa "ertelendi" Kalam `kursun` | boş |
| **İptal** | onaylı gibi, %60 opak | soluk | `kursun` + üstü çizgi | Kalam "iptal" `kursun` | yok |
| **Silinen** (Silinenler listesi) | satır | pul soluk | `kursun` | silinme tarihi `kursun` | yok |

Taslak ile onaylı iş arasındaki fark **dört kanaldan** okunur: zemin tonu (zayıf), kesikli kenar, gölgenin
yokluğu, kurşun yazı ve "asistan önerdi" notu. Renk körü ve gri ekranda da üçü kalır.

### 5.4 Renk gidince işler nasıl ayrılır, liste nasıl tekdüzeleşmez [K]

Levhanın rengi bir işi ötekinden ayırıyordu; onun yerini beş şey alır:

1. **Gravür**: her anahtarın gravürü biçimce farklıdır (kum saati, daktilo, çadır, kedi). Takım tek dönem ve
   teknikten seçildiği hâlde konular siluetçe ayrışacak biçimde seçilir (§8.3 "siluet kuralı").
2. **Biçim ritmi**: büyük, kare, geniş kartlar mozaikte dönüşümlü durur (düzen değişmez).
3. **Saat sütunu**: her kartın sol üstünde mavi saat; göz saatten saate atlar (bir oyun planındaki giriş
   saatleri gibi).
4. **Kâğıt farkı**: kart dokusunun kayması (§3.3) ve büyük kartın hafif eğimi; aydınger taslak, delikli koçan
   biten iş, çizgili satır tarihsiz iş. Her durumun kendi kâğıdı vardır.
5. **Fotoğraf**: kullanıcının kapak fotoğrafı renkli kalır (kullanıcının malıdır, §5.6); sayfadaki tek tam renk
   odur ve bu yüzden öne çıkar.

### 5.5 Bitenler (koçan) [K]

Bugün'deki "Bitenler" hap'ları **koçana** döner (Kulis koçanının küçüğü): boy 44 dp, `kagitKart`, 4 dp köşe,
`golge1`; sol kenarda 8 dp `KocanKenari` (delikli kenar görseli K11); içinde 22 dp `ElTiki` (`murekkep`), ad
`kursun` + `ElUstuCizgisi`, sonunda Kalam bitiş saati (KULIS.md §17 kuralıyla). Sarılan sıra, 8 dp ara; 6'yı
geçince "ve N iş daha" koçanı (SAHNE.md §9). Dokununca Ayrıntı.

### 5.6 Kullanıcının fotoğrafı [K]

- **Kartta**: fotoğraf plakanın yerine geçer ve **yapıştırılmış baskı** gibi durur: 5 dp `aydinger` kenarlı,
  `golge1`, kayıt kimliğinden ±1.3° eğik, `ContentScale.Crop`. Renkli kalır; koyu temada ×0.85 parlaklık
  (`kapakParlakligi`). Başlık altta kâğıtta (§5.1); perde yoktur.
- **Ayrıntıda**: §6.5.
- Gravür ile fotoğraf yan yana gelmez: kartta fotoğraf varsa gravür kartta görünmez (Ayrıntı kapağında küçük
  pul olarak durur).

### 5.7 Yoğun gün [K]

SAHNE.md §9'un eşikleri ve düzeni aynen kalır. Görünüş: sahne (büyük + iki kare kart) kâğıt karttır; **sıra**
çizgili sayfadır (satır biçimi, §5.2); öneriler grubu tek bir **aydınger yaprak** (kesikli kurşun kenar,
gölgesiz; başlık "Asistanın 3 önerisi" Besley `kursun`; "Hepsini onayla" birincil düğme) içinde yatay kaydırılan
taslak kartlardır. Yoğun günde sayfa böylece "üstte üç fiş, altta defter satırları" olur; renkli levha yığınının
yarattığı gürültü yerine sakin bir liste.

## 6. Ekranlar ve katmanlar

Her ekranın davranışı, metni ve düzeni SAHNE.md'deki gibidir; aşağıda yalnız görünüş.

### 6.1 Bugün [K]

- **Zemin**: `kagitDokusu()`. `sahneGreni` kalkar.
- **Baş**: tarih satırı (`kursun`), sağda bağlantı durumu ve ayar düğmesi. **Durum**: hap zemini kalkar; metin
  ("Bağlı") Ysabeau 14 sp `kursun`, solunda 8 dp işaret: bağlı = `murekkep` dolu nokta, sürüyor = `kursun` dolu
  nokta, çevrimdışı = `kursun` halka, uyarı = `kirmiziKalem` dolu nokta ve metin `kirmiziKalem`. Yeşil (`iyi`)
  ölür. Dokunma alanı 48 dp; davranış aynı (durum penceresi).
- **Gün cümlesi** Besley, `murekkep`; alt satır `kursun`. Kulis koçanı (G2) değişmez.
- **Önceki günlerden kalan**: çizgili satır (§5.3).
- **Mozaik**: §5.
- **Bitenler**: koçanlar (§5.5). **Yaklaşan günler** bölümü ve tarihsizler: çizgili sayfa satırları.
- **Boş gün**: `BosGunGravuru` değişmez (zaten kâğıt).
- **Şeritler** (eşleşme, hatırlatma uyarısı, gönderilemeyenler, birleştirme bekliyor): `NotKagidi`; uyarı
  türündekilerin metni `kirmiziKalem` değil `murekkep`, başında 8 dp `kirmiziKalem` nokta (uzun metni kırmızı
  okutmamak için); eylem ikincil düğme.

### 6.2 Işık [K]

Işık salt görüntüdür; bilgisi kalır, boyası değişir.

- **Gök rengi** (zeminin saatle renklenmesi) **kalkar**. Yerine şeridin solunda 40 dp yuvarlak **gök madalyonu**:
  Kulis halkasının gök gravürleri (K3–K6, `KulisGorselleri.gok(saat)`), `gravurSuzgeci` ile, 1 px `kursun`
  çerçeve. Saat dilimi değişince 600 ms `solma`. **[?]** (§17.1)
- **Gün şeridi** → **saat cetveli**: 2 dp `kursun` yatay çizgi; her 3 saatte 1 dp × 6 dp `kursun` çentik ve
  altında `kucuk` saat ("06", "09" …); gün doğumu ve batımı 8 dp `kursun` halka; **şimdi** `murekkep` dolu 10 dp
  daire; saatli işler `maviKalem` `Centik` (1.5 × 10 dp). Renkli gradyan ve güneş/hilal simgesi kalkar. Gece
  "Gece · Güneş 06:54'te doğacak." metni değişmez.
- **Kart gölgelerinin güneşi izlemesi kalkar**: kâğıt gölgesi sabittir (`golge1`/`golge2`). Gerekçe: Compose
  `shadow` yön almaz; eski etki renkli levhada görünüyordu, kâğıt kartta 2 dp gölgede fark edilmez.
- **"Günü kapat"**: kırmızı dolu hap → **ikincil düğme** (1.5 dp `murekkep` çerçeve, 4 dp) ve solunda 16 dp
  kadife parçası (K13'ten kırpılmış kare, Perde'nin habercisi).

### 6.3 Takvim [K]

- **Baş**: ay adı Besley (`ayBasligi`), yıl `kursun`, ok düğmeleri `YuvarlakDugme`.
- **Izgara**: basılı ay yaprağı. Haftalar arasında 1 px `cizgi` yatay çizgi (dikey çizgi yok). Hafta günü
  adları `kucuk` `kursun`. Ay dışı günler `kursun` %50.
- **Gün işaretleri** (numaranın altında, en çok üç, 3 dp ara): açık iş `maviKalem` dolu 6 dp nokta; biten iş
  `murekkep` 8 dp `ElTiki`; taslak `kursun` 1.5 dp kesikli 7 dp halka; üçten fazlaysa üçüncünün yerine "+"
  `kucuk` `kursun`. Sıra: açıklar, taslaklar, bitenler.
- **Bugün**: numaranın altında `ElAltCizgisi` (`murekkep`), numara 800.
- **Seçili gün**: renkli leke kalkar; numara `ElElipsi` (`maviKalem`, 2 dp) ile çevrilir, numara 700. Bugün
  seçiliyse alt çizgi ve elips birlikte. Seçim değişince elips `kalemIzi` ile çizilir (220 ms).
- **Dönem kayıtları** (`takvim_donemli`): günlerin altından geçen 3 dp `maviKalem` %60 bant (kalem çizgisi);
  bitmişse `murekkep` %40.
- **Seçili günün kayıtları**: şerit kartlar (§5.2), yoğunsa çizgili satırlar. Kulis koçanı (G4) değişmez.

### 6.4 Tarihsizler [K]

- Sayfa başı ("Zamanı sonra belli olur", "Tarihsizler", sayım cümlesi) aynı.
- İşler **çizgili sayfa** satırlarıdır (§5.2 satır): 44 dp gravür pulu, ad, sağda 42 dp `ElDairesi`. Taslak
  satırı aydınger kart (kesikli kenar) olarak satırların üstünde durur, "Onayla" / "Vazgeç" düğmeleriyle.
- **Notlar**: her not bir `NotKagidi` (yırtık üst kenar), başlık `satirAd` `murekkep`, metin `kursun`; iki not
  arası 10 dp.
- **Bitenler**: koçanlar.
- **"Spot ışığı" düğmesi**: ikincil düğme, solunda 8 dp `murekkep` nokta (sarı nokta ölür).

### 6.5 Ayrıntı [K]

- **Kapak** (ekranın %40'ı, en az 240 dp): Kulis kapağının diliyle.
  - Gravürlü kayıt: zemin `kagitKart` + doku; ortada plaka (genişliğin %72'si, plaka izi 1 px `kursun` %35);
    alt kenarda `YirtikKenar` kapaktan sayfaya (`kagit`) geçer. Aşama 1'de plakada mürekkep kipli vektör çizim
    durur (§8.6).
  - Fotoğraflı kayıt (kapak seçicide "Fotoğraf"): fotoğraf kapağı kenardan kenara kaplar (Kulis kapağı gibi),
    altında `YirtikKenar`; sol-altta **gravür pulu**: 64 dp `KagitKart`, −6°, `golge1` (eski 76 dp çizim
    etiketinin yeri). Üst köşe düğmeleri resim üstü kipte (`murekkep` %55 daire, `kagit` simge; arkası için
    §3.4'teki %70 kuralı düğme dairesinin kendisiyle sağlanır).
  - **Kapak seçici** ("Çizim" / "Fotoğraf"; metin değişmez): 4 dp köşeli `kagitKart` şerit, seçili olan
    `murekkep` dolu, `kagit` yazı.
- **Başlık** Besley `ayrintiBasligi`; zaman satırı saat `maviKalem` + gerisi `kursun`; durum notları §5.3'teki
  gibi.
- **Sekmeler** (SAHNE.md §8.5): Ysabeau 600 `kursun`; seçili `murekkep` ve altında `ElAltCizgisi`; çizgi
  sekmeden sekmeye `kagit()` yayla kayar.
- **Bölümler**: başlıkları `etiket` 600 `kursun`. Varış kartı `KagitKart` (harita çizimi aşama 2'ye dek
  mürekkep kipte). Not metni Ysabeau `murekkep`. **Fotoğraflar** baskı (5 dp `aydinger` kenar, `golge1`, ±1.3°
  eğim, köşe 2 dp); "Fotoğraf ekle" kutusu 1.5 dp kesikli `kursun` kenarlı aydınger. Bağlantılar `KagitKart`.
  Hatırlatmalar 4 dp köşeli `kagitKart` etiketler, zil simgesi `murekkep`.
- **Alt düğme** "Bitti": birincil, 56 dp, 4 dp köşe, tam genişlik; tamamlanmışta "Bitti, geri al" ikincil.
  Arkasında `kagit`'e geçen degrade.
- **Taslağın ayrıntısı**: kapak plakası kurşun kipte, başlık `kursun`; altta "Onayla" / "Vazgeç".

### 6.6 Form [K]

Tam ekran renkli zemin **ölür**. Form, defterden çıkmış **boş bir fiştir**:

- Zemin `kagit` + doku. Üstte 46 dp kapat düğmesi (`YuvarlakDugme`).
- **Sahne alanı**: önerilen gravür plakada (genişliğin %56'sı, plaka izi). Başlık yazıldıkça öneri değişince eski
  gravür 160 ms solar, yenisi `murekkepleGecme`'nin kısa hâliyle (300 ms) basılır. Aşama 1'de mürekkep kipli
  vektör (§8.6); sürekli hareketleri (buhar vb.) aşama 1'de oynar.
- **"Ne yapacaksın?"** `etiket` `kursun`. **Başlık alanı** Besley `yeniGiris` `murekkep`; altında 1.5 dp
  `murekkep` satır çizgisi (kalın 3 dp çizgi incelir: defter satırı). İpucu `kursun` %60.
- **Örnek hap'lar** → 4 dp köşeli, 1 dp `cizgi` kenarlı `kagitKart` etiketler.
- **Zaman türü** ("Saatli / Gün içinde / Tarihsiz") ve **gün seçenekleri** ("Bugün", "Yarın", "Cmt 14" …):
  çerçeveli parçalı seçici kalkar; seçenekler yan yana düz yazıdır (Ysabeau 600 16 sp, seçili olmayan `kursun`);
  **seçili olan `ElElipsi` ile daire içine alınmış** ve `murekkep` 700'dür ("birini daire içine alın" kâğıt formu).
  Seçim değişince eski elips 120 ms solar, yenisi `kalemIzi` ile çizilir. Semantik `Role.RadioButton` grubu ve
  seçili durumu değişmez.
- **Gün bölümü hap'ları** aynı daire kuralıyla.
- **Mezura** (§6.7).
- **"Ekle"**: birincil, 58 dp, 4 dp köşe, tam genişlik; önerilen saatte "Ekle · 09:00" metni değişmez.
- **Önerilen saat** (SAHNE.md §3.8): saat dokunulmamış bir öneriyken okuma ve ibre **`kursun`** çizilir ve
  okumanın sağında Kalam "öneri" notu durur (`kursun`, −3°; TalkBack'te okunmaz, canlı bölge metni zaten
  söylüyor). Kullanıcı sahiplenince okuma ve ibre `maviKalem`'e döner (220 ms renk geçişi), not `notDusme` ile
  kalkar. Belirgin not ("Kaydetmeden önce saate bak …") `murekkep` 600 ve solunda `kirmiziKalem` 3 dp dikey
  çizgi.

### 6.7 Mezura (`bilesen/Mezura*.kt`) [K]

- Şerit: `kagitKart` + doku 0.5, 4 dp köşe, 1 px `cizgi` kenar, yükseklik 72 dp (yazıyla büyür, en az 58 dp).
- Çentikler `murekkep`: saat başı 2 dp × 24 dp ve altında saat numarası (Ysabeau 600 `tnum`); yarım saat
  1.5 dp × 16 dp; 15 dk 1 dp × 10 dp `kursun`. 5 dk adımları çizilmez.
- **İbre**: `maviKalem` 2.5 dp tam boy + üstte 8 dp üçgen (öneride `kursun`).
- **Okuma** ("15:30"): Ysabeau 700 48 sp `tnum`, `maviKalem` (öneride `kursun`); aralıkta iki okuma.
- Davranış, adım, aralık, dokunsal geri bildirim SAHNE.md §8.4'teki gibi.

### 6.8 Spot [K]

- Kart: `kagitKart` + doku, 4 dp, `golge2`. Siyah kart ve sarı ışık konisi **ölür**; yerine kartın kendi
  **ışık lekesi**: plaka arkasında merkezden kenara `aydinger` → `kagitKart` dairesel geçiş (yarıçap kart
  genişliğinin %45'i) ve kart kenarına doğru `murekkep` %0 → %14 vinyet. Lamba gravür değil, ışığın kâğıda
  düşüşüdür.
- Kalam "spot sende" (`kursun`, −3°) kalır; "Şimdi şunu yapsan?" Besley `murekkep`.
- İşin gravürü büyük plakada (aşama 1'de mürekkep kipli vektör). İş adı Besley; tırnaklı not `kursun` italik;
  "12 gündür sırasını bekliyor" çipi → Kalam not `kursun` (metin aynı).
- "Bugüne al" birincil, "Başkası" ikincil. Geçme hakkı noktaları: 6 dp `murekkep` dolu / 1.5 dp halka boş.
- Kapat: `YuvarlakDugme`.

### 6.9 Perde [K]

Perde defterin tek tiyatro anıdır; Kulis dokunuşları (KULIS.md §14.3, §17) kalır.

- Kadife (K13), gravür fon, karartma, iniş ve kalkış hareketleri **değişmez**.
- **Selam veren levhalar** → 64 dp **küçük kâğıt kartlar** (`kagitKart`, 4 dp, `golge1`), içlerinde işin
  gravürü (aşama 1'de mürekkep kipli vektör). Selam hareketi aynı.
- **Alt panel**: lacivert ölür; her temada `DefterRenkleri.Koyu.kagit` + doku (gece kâğıdı); yazılar tebeşir
  (`Koyu.murekkep`), ikincil `Koyu.kursun`; "Kadro" başlığı `etiket` `Koyu.kursun`. Kadro satırlarındaki renkli
  noktalar → 14 dp tebeşir `ElTiki`; Kalam saatler kalır.
- **"Perdeyi indir"** sarı hap → **bilet**: `Acik.kagit` zemin + doku, 4 dp, `murekkep` yazı, sol kenarda
  `KocanKenari`. "Kulise geç" aynı biçimde.
- "Alkışlamak için sahneye dokun." `Koyu.kursun`.

### 6.10 Kulis

Değişmez; yalnız D5'te ortak belirteçlere bağlanır (`Sahne.defter`, `bilesen/Kagit.kt`, `bilesen/KalemIzleri.kt`)
ve Kulis'in kendi kopyaları silinir. Görüntüsü aynı kalmalıdır (`S/kulis/` yeniden kaydedilmez; değişirse
hatadır).

### 6.11 Alt çubuk (`bilesen/SahneCubugu.kt`) [K]

- **Cilt şeridi**: `cilt` zemin, 4 dp köşe, `golge3`, yükseklik 64 dp, alttan `14 dp + navigationBars`, iç
  boşluk 6 dp. Yatay konum ve genişlik bugünkü gibi.
- **Sekmeler** (Bugün, Takvim, Tarihsizler): simge + yazı `ciltYazi`; seçili olmayan %72 (7.42 / 6.07).
  Seçili sekmenin altında 2 dp `ElAltCizgisi` (`ciltYazi`); bugünkü kayan **leke** yerine bu çizgi `kagit()`
  yayla kayar.
- **Artı**: 56 × 48 dp **kâğıt etiket**: `kagit` + doku, 4 dp, içinde 24 dp `maviKalem` "+" (çizgi 2.4 dp).
  Sarı ölür. Artı = "plana ekle" (mavi kalem = plan).
- Yazı ölçeği ≥ 1.3'te yazılar gizlenir (SAHNE.md §10.2) ve seçili sekme yalnız alt çizgiyle belirir.

### 6.12 Tost (`bilesen/Tost.kt`) [K]

Kâğıt **kenar fişi**: `kagitKart` + doku, 4 dp, `golge3`, −0.5°; metin Ysabeau `murekkep`; eylem ("Geri al")
metin bağlantısı (§4.2). Alt çubuğun 10 dp üstünde. Giriş `kagit()` ile 24 dp aşağıdan kayarak; çıkış 160 ms
solma. Hata tostunun solunda 3 dp `kirmiziKalem` dikey çizgi.

### 6.13 Boş, yükleniyor, hata [K]

- **Boş**: Bugün `BosGunGravuru`; Takvim "Bu gün boş. …" Ysabeau `kursun` ve altında 120 dp, −1.5° küçük
  gravür kartı (G3 paylaşılır); Tarihsizler boşken Kalam not "Arka cep boş." **değil**: metin değişmez, mevcut boş
  metin `kursun` yazılır.
- **Yükleniyor**: ilk 600 ms hiçbir şey; sonra kurşun iskelet: biçimine göre boş kâğıt kartlar, içlerinde 2–3
  `oluk` renkli 10 dp çizgi (kurşunla çizilmiş satır yeri). Parıltı (shimmer) yok.
- **Hata**: `NotKagidi`, başında 3 dp `kirmiziKalem` dikey çizgi, metin Ysabeau `murekkep`, eylem ikincil düğme.

### 6.14 İzin anı, geçiş kartı, durum pencereleri [K]

- **İzin anı** (`ekranlar/IzinAni.kt`): `NotKagidi`, metin Kalam 20 sp `murekkep` (Kulis izin notu gibi), düğmeler
  birincil/ikincil.
- **Geçiş kartı** (`bilesen/GecisParcalari.kt`): `KagitKart` + `KocanKenari` (geçiş bir "devir biletidir").
- **Durum pencereleri** (`ekranlar/BugunDurum.kt`: bağlantı, hatırlatma durumu, gönderilemeyenler): pencere
  (§4.3). "Gönderilemeyenler" satırları çizgili sayfa; her satırın başında 3 dp `kirmiziKalem` dikey çizgi.

### 6.15 Ayarlar ve künye sayfaları [K]

AYARLAR.md'nin bütün bölümleri (Ayarlar, eşleştirme ve koparma, dışa/içe aktarma, otomatik yedek, birleştirme,
geçiş kartı, izin anı, ertelenenler, bildirimler, lisanslar) **içerik ve davranış olarak** geçerlidir; görünüşte
şu kurallar onun bileşen tarifinin yerine geçer:

- Ayarlar tek **çizgili sayfa**dır: bölüm başlıkları Besley `kartBaslik`; `AyarSatiri` zeminsiz çizgili satır
  (64 dp en az), ad `satirAd`, açıklama `kursun`; `AnahtarSatiri` Kulis kaynak satırındaki anahtarla aynı
  (`kulis_tam_sayfa_dolu.png`, "Kulisin kaynakları"); `UyariKarti` = `NotKagidi`.
- **Eşleştirme** (AYARLAR.md §2.2): kod alanı bir **koçan**dır (delikli kenar, kod Ysabeau 600 28 sp `tnum`,
  hücreler 1 px `cizgi` ile ayrılır); yönerge Ysabeau `murekkep`; durum notu Kalam.
- **Silinenler** (yeni sayfa, §11.2): çizgili sayfa, satır biçimi "Silinen" durumu (§5.3).
- **Lisanslar**: Ysabeau `kucuk` `kursun` metin, çizgili sayfa.

## 7. Hareket ve dokunsal

### 7.1 Kalanlar ve dönenler [K]

| Hareket (SAHNE.md) | Defter'de |
|---|---|
| §5.1 Açılış | Kartlar 16 dp aşağıdan `kagit()` ile oturur, kademe 70 ms (Kulis `YAZILIS_KADEME_MS`); ölçek animasyonu yok. |
| §5.2 Tamamlama | (1) `ElTiki` dairenin içine `yazilis` (280 ms) ile çizilir, aynı anda `CONFIRM` dokunsal; (2) başlığın üstüne `ElUstuCizgisi` soldan sağa 240 ms; (3) 300 ms bekleme; (4) kart soluk hâle geçer ve SAHNE.md'deki yeniden diz hareketiyle Bitenler'e iner, orada koçan olarak belirir (`sharedBounds`, `kagit()`). Köpük patlaması aşama 1'de kalır, aşama 2'de ölür. |
| §5.3 Yeniden diz | Aynı; yay `kagit()`. |
| §5.4 Onaylama (karakalemden boyamaya) | **Mürekkeple geçme** (§7.3). |
| §5.5 Vazgeç | Kart 24 dp sola kayarak 200 ms'de solar (`kagit()`); buruşma yok. |
| §5.6 Karttan ayrıntıya büyüme | `sharedBounds` aynı; köşe 4 → 0, eğim → 0°, plaka → kapak plakası (paylaşılan anahtar plakadadır). Gölge geçiş boyunca 2 → 0 dp. |
| §5.7 Aşağı çekerek kapatma | Aynı; yırtık kenar kapağın altında kalır. |
| §5.8 Kapak değişimi | Fotoğraf ↔ gravür 240 ms çapraz solma; gravür pulu `notDusme` ile köşeye düşer. |
| §5.11 Form açılışı | Aynı geçiş; zemin artık renk değil kâğıt olduğu için daire açılışı yerine form 24 dp aşağıdan `kagit()` ile kayar ve solarak gelir (yanlarda renk patlaması olmaz). |
| §5.12 Takvim | Ay değişimi aynı; seçili gün elipsi `kalemIzi`. |
| §5.13 Tost | §6.12. |
| §5.15 Döngüsel | Aşama 1'de kalır; aşama 2'de gravürle birlikte ölür. Işık madalyonu ve Spot ışık lekesi durağandır. |
| Sağa çekme (§8.3) | Kart kâğıt gibi kayar (gölge 2 → 4 dp); arkasında `kagit` zemin üstünde `murekkep` `ElTiki` belirir, eşikte (bugünkü eşik) tik `yazilis` ile tamamlanır ve `SEGMENT_TICK`; bırakınca §5.2. |

### 7.2 Dokunsal geri bildirim [K]

Bugünkü eşlemeler aynı kalır (SAHNE.md ve KULIS.md §7.3). Ek: mürekkeple geçmenin sonunda `CONFIRM`; formda
seçenek daire içine alınınca `CLOCK_TICK`.

### 7.3 Mürekkeple geçme (taslak → onaylı) [K]

Gerçek gravür ve çizgi romandaki sıra: önce kurşunla çizilir, sonra mürekkeple geçilir (inking). Onaylanınca:

1. 0–120 ms: hiçbir şey (dokunuşun algılanması).
2. 120–720 ms (`murekkepleGecme`, 600 ms): gravürün ikili tonu kurşun kipinden mürekkebe geçer, ama bir anda değil:
   sol üstten sağ alta giden çapraz bir **mürekkep cephesi** ile (`clipPath` ile kırpılan iki katman: altta kurşun,
   üstte mürekkep; cephe 0 → %100). Başlık rengi `kursun` → `murekkep` aynı sürede.
3. Aynı anda: kesikli kenar 200 ms'de solar, `cizgi` kenar ve gölge (0 → 2 dp) gelir; zemin `aydinger` →
   `kagitKart`. Kalam "asistan önerdi" `notDusme` tersine kalkar. "Onayla"/"Vazgeç" 160 ms solar, `ElDairesi`
   `kalemIzi` ile çizilir.
4. Sonunda `CONFIRM`; kart SAHNE.md §5.4'teki gibi sıraya iner.

### 7.4 "Hareketi azalt" açıkken [K]

| Hareket | Azaltılmış |
|---|---|
| Kalem izleri (tik, elips, alt çizgi, üstü çizgi) | Anında tam çizili; renk 150 ms solma. |
| Mürekkeple geçme | Cephe yok; kurşun → mürekkep 150 ms çapraz solma. |
| Kart oturma, yeniden diz, ayrıntıya büyüme, form açılışı | SAHNE.md §6'daki karşılıkları (solma 150 ms, uzamsal hareket yok). |
| Büyük kart eğimi, Kalam not eğimi | Kalır (durağan çizimdir, hareket değildir). |
| Döngüsel hareketler | Yok (bugünkü gibi). |
| Işık madalyonu değişimi | Anında. |

## 8. Gravür takımı şartnamesi (aşama 2; görsel varlık agent'ı için)

### 8.1 Sanat yönü [K]

- **Dönem ve teknik**: **1880–1910 arası basılı katalog ve ansiklopedi gravürleri**: uç ağaç gravürü (end-grain
  wood engraving) ve onun fotoğrafik çizgi kalıbı (line block) baskıları. Tek nesne, beyaz zemin üstünde, ¾ ya
  da yandan görünüş, ışık sol üstten, sıkı paralel tarama. Bu dönem ve teknik, Kulis'in kaynak gravürleriyle
  (K15) ve kapaklardaki 19. yüzyıl baskılarıyla aynı ailedendir.
- **Birincil kaynak (tutarlılık için önce buradan)**: **Sears, Roebuck and Co. katalogları**, 1897 (No. 104) ve
  1902 (No. 111, No. 112 araçlar bölümü). Internet Archive'da taranmış, **Public Domain Mark 1.0** ile (ABD'de
  1930 öncesi yayın). Doğrulandı (2026-12-03, archive.org arama API'si):
  - `https://archive.org/details/sears-roebuck-catalogue-111` (Bahar 1902; lisans PDM 1.0)
  - `https://archive.org/details/sears-roebuck-catalog-104-spring-1897` (PDM 1.0)
  - `https://archive.org/details/sears-roebuck-catalog-112-t-fall-1902-tools` (PDM 1.0)
  - `https://archive.org/details/searsroebuckandcocatno1041897tools` (PDM 1.0)
  - No. 111'in OCR metninde (5,7 MB) konuların geçtiği satır sayısı: typewriter 19, sad iron 13, opera glass 21,
    coffee pot 14, broom 21, dumb bell 5, trunk 106, globe 81, flower pot 10, tooth brush 8, shears 72,
    basket 40, bicycle 195, envelope 30, monkey wrench 3, incandescent 3, hour glass 2. Stethoscope 0, soup
    tureen 0, gavel 0 (bu konular için ikincil kaynak).
- **İkincil kaynaklar** (Sears'ta yoksa, aynı teknikte): *Nordisk familjebok* 1. ve 2. baskı (1876–1926;
  Wikimedia Commons ve Project Runeberg; örnek doğrulandı: Commons `File:Telefon, Nordisk familjebok.png`,
  `File:Järnväg, Motorvagn driven med trefasström, Nordisk familjebok.png`); *Meyers Konversations-Lexikon* 4.–6.
  baskı (1885–1909); Th. du Moncel, *Le Téléphone* (Paris 1880; Commons `File:Fig 7 Le Telephone by T du Moncel
  Paris 1880.jpg`); Commons `File:Ordinary Bell telephone (1880).jpg`; Smithsonian Libraries ticari katalogları
  (CC0). Müze (AIC, Met, Rijksmuseum) yalnız bunlarda yoksa; AIC'de `is_public_domain = true` alanı okunur.
- **Kullanılmaz**: Wellcome Collection (çoğu CC BY), Pearson Scott Foresman çizimleri (kamu malı ama modern düz
  çizgi; takımı bozar), renkli taşbaskı ve kromolitografi, fotoğraf (K15'teki gibi fotoğrafa düşmek bu takımda
  **yok**: bulunamayan konu §8.4'teki yedek konuya geçer), rawpixel (lisans doğrulaması güç), kaynağı tek tek
  doğrulanamayan her şey.
- **Lisans**: yalnız kamu malı ya da CC0. Her görselin kamu malı gerekçesi künyede yazılır (ABD'de 1930 öncesi
  yayın; ya da yazar ölümünden 70+ yıl / anonim eser 70+ yıl, `PD-old-70`, `PD-anon-70`).

### 8.2 Teknik biçim [K]

| Özellik | Değer |
|---|---|
| Dosya | `R/drawable-nodpi/gravur_<anahtar>.webp` (anahtar CizimOnerisi.ANAHTARLAR'daki gibi; `gravur_dogum_gunu.webp`) |
| Sayı | 29 (sözleşmedeki 29 anahtarın hepsi, `genel` dahil) |
| Tuval | **960 × 640 px (3:2)**, gri tonlu (Pillow `L`), zemin saf beyaz (255) |
| Nesne yerleşimi | Nesnenin sınır kutusu tuvalin ortasında; uzun kenarı tuvalin ilgili kenarının **%78'i**; hiçbir kenara 48 px'ten yakın değil. Plaka (`ContentScale.Fit`) böylece her kart biçiminde aynı payla oturur. |
| Ton | Siyah nokta ve beyaz nokta seviye ayarı; zemin (sararmış kâğıt, ışık düşmesi) **tam beyaza** çekilir: 236 ve üstü → 255. Leke, fig. numarası, yazı, çerçeve çizgisi, sayfa kenarı silinir. |
| Görsel ağırlık (takımın tutarlılık ölçüsü) | Mürekkep kaplaması (piksel değeri < 128 olanların oranı, nesne sınır kutusu içinde) **%14–%30**. Dışında kalan görsel seviye ayarıyla bu aralığa çekilir; çekilemiyorsa yedek görsele geçilir. Agent her görselin değerini künyeye yazar. |
| Çizgi inceliği | 960 px'te en ince tarama çizgisi **≥ 2 px** (büyük kart plakasında ekran yoğunluğu 3x'te moiré olmasın). Kaynak daha inceyse küçültmeden önce Gaussian σ 0.6 px, sonra LANCZOS. |
| Kodlama | WebP kayıplı, `quality=78`, `method=6`; alfa **yok** (beyaz zemin `gravurSuzgeci` ile kâğıda oturur). |
| Hedef boyut | Tek görsel **≤ 42 KB**; takım toplamı **≤ 1,2 MB**. Aşılırsa önce `quality` 70'e iner. |
| Koyu tema | Ayrı dosya yok; `gravurSuzgeci` + ×0.82 (KULIS.md §3.1). Negatif yok. |
| Taslak (kurşun) | Ayrı dosya yok; `gravurSuzgeci(koyu = kursun, acik = aydinger)` + %80 opaklık. |
| Kırpılmış pul (44 / 64 dp) | Ayrı dosya yok; plaka görseli `ContentScale.Crop` ile nesnenin merkezine kırpılır. Agent, nesnenin **kare merkez kırpımında tanınır** kaldığını denetler (siluet kuralı). |

### 8.3 Konu listesi [K]

Siluet kuralı: yan yana iki kartın gravürü küçük boyutta (44 dp pul) karıştırılmamalıdır; benzer siluetli iki
konu seçilmez (ör. çekiç ile tokmak). Dönem gereği 2026'nın nesneleri yoktur; konu, işin **en eski tanınır
nesnesidir**.

| Anahtar | Konu | Birincil arama (kaynak) | Yedek konu |
|---|---|---|---|
| `genel` | Kum saati | Sears 1902 "hour glass"; Nordisk familjebok "Timglas" | Masa saati |
| `araba` | Erken otomobil, yandan (1895–1910) | Sears 1909 motorlu araba kataloğu (doğrulanmadı); Nordisk familjebok "Automobil"; yedek AIC **45949** Posada, *The Automobile* (kamu malı, çinko kabartma) | At arabası, yandan |
| `banka` | Çelik kasa | Sears 1902 "safe" | Para kesesi |
| `dis` | Diş fırçası ve diş tozu kutusu | Sears 1902 "tooth brush" | Azı dişi kesiti (Meyers "Zahn") |
| `dogum_gunu` | Mumlu pasta | Ansiklopedi ya da yemek kitabı gravürü "Torte" (doğrulanmadı) | Kurdeleli hediye kutusu |
| `doktor` | Stetoskop (tahta, düz) | Nordisk familjebok / Meyers "Stethoskop" (Sears'ta yok) | Doktor çantası |
| `ev` | Kır evi, cepheden ¾ | Nordisk familjebok "Villa"; Sears ev planı katalogları (1908+) | Anahtar ve kilit |
| `fatura` | Akkor lamba (Edison tipi) | Sears 1902 "incandescent"; Nordisk familjebok "Glödlampa" | Gaz sayacı |
| `ilac` | Havan ve tokmak | Sears 1902 "mortar" (yapı harcıyla karışır; elle bakılır); Meyers "Mörser" | Eczane şişesi |
| `is` | Daktilo | Sears 1902 "typewriter" | Evrak çantası |
| `kahve` | Kahve ibriği | Sears 1902 "coffee pot" | Fincan ve tabağı |
| `kargo` | İple bağlanmış koli / tahta sandık | Sears 1902 nakliye sayfaları "packing case" (doğrulanmadı) | Mühürlü paket |
| `kitap` | Açık kitap | Sears 1902 kitap bölümü | Kitap yığını |
| `market` | Hasır alışveriş sepeti | Sears 1902 "basket" | File |
| `okul` | Yer küresi (ayaklı) | Sears 1902 "globe" (lamba camıyla karışır; elle bakılır) | Okul sırası |
| `sac` | Makas ve tarak | Sears 1902 "shears" / berber bölümü | Usturası |
| `seyahat` | Seyahat sandığı / valiz | Sears 1902 "trunk", "valise" | Buharlı gemi |
| `spor` | Dambıl çifti ve gürz | Sears 1902 "dumb bell", "Indian clubs" | Bisiklet (velocipede) |
| `telefon` | Duvar telefonu (1880'ler) | Commons `File:Ordinary Bell telephone (1880).jpg`; `File:Telefon, Nordisk familjebok.png` | Masa telefonu |
| `temizlik` | Süpürge ve kova | Sears 1902 "broom" | Tüy toz alıcı |
| `toplanti` | Yuvarlak masa ve sandalyeler | Sears 1902 mobilya bölümü (doğrulanmadı) | Masa zili |
| `yemek` | Kapaklı tencere | Sears 1902 mutfak bölümü "kettle" (doğrulanmadı) | Çorba kâsesi |
| `kamp` | Çadır | Sears 1902 "tent" (kamp bölümü) | Kamp feneri |
| `evcil` | Oturan kedi | Nordisk familjebok / Meyers "Katze" (doğrulanmadı) | Köpek tasması ve kulübe |
| `bitki` | Saksıda bitki | Sears 1902 "flower pot" | Sulama kabı |
| `tamir` | İngiliz anahtarı ve pense | Sears 1902 araçlar "monkey wrench" | Alet çantası |
| `camasir` | Ütü (dökme demir) | Sears 1902 "sad iron" | Çamaşır tahtası |
| `eglence` | Opera dürbünü | Sears 1902 "opera glass" | Tiyatro bileti (Kulis yedeği AIC 126020 değil; o kapak yedeği) |
| `mektup` | Mühürlü zarf | Sears 1902 "envelope"; mühür için ansiklopedi | Hokka ve tüy kalem **değil** (K15 ile çakışır) |

"Doğrulanmadı" yazanlar için aday bu belgede denetlenmedi; agent kaynağı bulamazsa yedek konuya geçer ve
künyeye yazar. Toplam 29 görsel.

### 8.4 Varlık agent'ının işi ve sınırı [K]

- **Yapar**: görselleri bulur, kamu malı durumunu kaynak sayfasında doğrular, indirir (her indirme kendi boş
  klasörüne; betikler ayrı klasörde; Python `-I`), §8.2'ye göre işler, `R/drawable-nodpi/gravur_*.webp` yazar,
  `tasarim/LISANSLAR.md`'ye künyeleri ekler, bir **katalog görüntüsü** üretir (29 görsel 6 sütun, her biri hem
  plaka hem 44 dp pul boyutunda, açık ve koyu tema ikili tonunda; depoya girmez, raporla verilir).
- **Yapmaz**: Kotlin, test, ekran görüntüsü. `kulis_*` dosyalarına dokunmaz.
- **Künye kalıbı** (`LISANSLAR.md`'de yeni alt başlık "Defter gravürleri (`DEFTER.md` §8)", Kulis görselleri
  tablosunun sütunlarıyla, iki sütun eklenerek):

  `| No | Ad | Kaynak (kurum/arşiv, yayın, yıl, sayfa ya da levha, kayıt no, kalıcı bağlantı) | Lisans ve okunduğu yer | İşleme | Kaplama | Boyut | sha256 |`

  Örnek satır biçimi (değerler örnektir):
  `| D07 | gravur_is.webp | Internet Archive, Sears, Roebuck and Co. Catalogue No. 111, 1902, s. 156, "Typewriter", sears-roebuck-catalogue-111, https://archive.org/details/sears-roebuck-catalogue-111/page/n155 | Public Domain Mark 1.0; archive.org öğe sayfası, okunma 2026-12-xx | Kırpım, eğiklik −0.4°, ton 22/236, 960×640, q78 | %21 | 31.204 | ... |`

### 8.5 Gravür hazır olmadan (aşama 1 → aşama 2 arası) [K]

Aşama 1 bittiğinde uygulama tamamen kâğıttır ama görseller hâlâ vektör takımıdır. Ara hâlin düzgün görünmesi için
vektör çizimler **mürekkep kipi**nde çizilir (`cizim/KayitCizimi.kt`'ye yeni `CizimKipi.MUREKKEP`; boyalı kip
yalnız aşama 2'ye dek geri dönüş için kalır):

| Rol (SAHNE.md §7.2) | Mürekkep kipi |
|---|---|
| `pf` (ana dolgu) | dolgu `murekkep` %16 + 1.2 birim `murekkep` kontur |
| `pd` (koyu ayrıntı) | dolgu `murekkep` %78 |
| `pl` (açık ayrıntı) | dolgu `kagit` (kâğıdın kendi ışığı) + 1.2 birim `murekkep` kontur |
| `pb2` | çizilmez |
| `ps`, `ps2`, `ps3` | çizgi `murekkep`, rolün kalınlığı, saydamlık ×1 (`ps3` %55 kalır) |
| `rs-zemin` | dolgu `murekkep` %10 |
| köpük, imza | `murekkep` kontur, dolgu yok |

Sonuç tek renkli bir linol baskı gibidir: kâğıt kartın üstünde renkli bir leke olmaz, takım gravürlerle
değişene dek kâğıtla çelişmez. Taslak için bugünkü karakalem kipi kalır, rengi `kursun`. Plaka izi aşama 1'de
de çizilir (vektör çizim plakanın içinde). Gravür takımı gelince `KayitCizimi` yerine `GravurPlakasi` (yeni)
geçer; vektör takımı (`cizim/takim/`, 29 dosya) ve boyalı kip aşama 2'nin son diliminde silinir; `CizimOnerisi`
(başlıktan anahtar önerisi) değişmez.

## 9. Korunanlar [K]

- **Davranış**: dokunma, sürükleme, sağa çekme, aşağı çekme, geri alma, Işık/Spot/Perde zamanlamaları, yoğun gün
  eşikleri, formun öneri ve sahiplenme kuralları, Kulis giriş noktaları. Hiçbir depo, denetleyici, model
  (`P/ekran/sahne/veri/`) bu işte değişmez; değişmesi gerekirse dilim durur ve şefe yazar.
- **Veri**: kayıt, simge anahtarı, kapak fotoğrafı, sözleşme alanları. Kaydın rengi zaten simge anahtarından
  türetiliyordu (`veri/BugunModeli.renkAnahtardan`); rengi saklayan bir alan yok, bu yüzden renk kalkınca veri
  kaybı yok.
- **Gezinme**: `Hedef`'ler, geri yığını, sekmeler (yalnız §11'deki yeni hedefler eklenir).
- **Metinler**: hepsi aynen ("Geçti", "Asistan önerdi, …", "Çizim / Fotoğraf", "Spot ışığı"). Yalnız Kalam ile
  yazılacak kısa notlar (§3.2) var olan metin parçalarından gelir; yeni metin yok.

### 9.1 Değişmesi gerektiğini düşündüğüm davranışlar (ayrı karar)

1. **Işık'ın gölge yönü** kalkıyor (§6.2): görünüş kararıdır ama Işık'ın tanıtılan bir özelliğiydi.
2. **Form açılışının daire açılışı** kâğıt kaymasına dönüyor (§7.1): geçiş biçimi değişir, süre aynı.
3. **Döngüsel çizim hareketleri** (köpük, buhar, pırıltı, imza) aşama 2'de ölüyor; tamamlamadaki köpük patlaması
   da. Yerine kalem izleri geliyor.
4. **Kapak seçicideki "Çizim" sözü**: gravür de bir çizimdir; metin değişmez [K].

## 10. Erişilebilirlik

### 10.1 Karşıtlık
§3.4. Bütün metin çiftleri ≥ 4.5; arayüz öğeleri ≥ 3. Bilerek zayıf olanlar (kart kenarı, aydınger zemin, çizgili
sayfa) anlam taşımaz; ayıran kanal yanlarında yazılıdır.

### 10.2 Büyük yazı
SAHNE.md §10.2 ve KULIS.md §12 kuralları aynen. Ek: ölçek ≥ 1.3'te Kalam notları kartın baş satırından alt
satırın altına iner (taşmasın); ölçek ≥ 1.5'te büyük kartın plakası %15 küçülür, başlığa yer açılır; plaka
44 dp pulun altına inmez.

### 10.3 TalkBack
SAHNE.md §10.3 aynen; durum açıklamaları (`stateDescription`) değişmez: "tamamlandı", "asistan önerisi, onay
bekliyor", ek olarak gecikmişte "saati geçti" ve ertelenende "ertelendi" (metinler ekranda zaten yazılı olan
sözlerdir). Gravürler dekoratiftir (`contentDescription = null`). Kalam notları ayrı odak almaz, kartın birleşik
açıklamasına katılır. Seçili takvim günü `selected = true`; formda daire içine alınmış seçenek `RadioButton`
seçili.

### 10.4 Renk körlüğü ve gri ekran
Durum bilgisi hiçbir yerde yalnız renge dayanmaz:

| Durum | Renk | Renk dışı kanal |
|---|---|---|
| Plan (saat) | mavi | konum (kartın sol üstü), saat biçimi |
| Gecikmiş | kırmızı | "Geçti" sözü + elips |
| Önceki günden kalan | kırmızı | "N gün geçti" sözü, ayrı bölüm |
| Taslak | kurşun | kesikli kenar, gölgesizlik, "asistan önerdi", düğmeler |
| Tamamlanmış | mürekkep | tik, üstü çizgi, koçan biçimi |
| Seçili takvim günü | mavi | elips biçimi, kalın numara |
| Takvim noktaları | mavi / mürekkep / kurşun | dolu nokta / tik / kesikli halka (üç ayrı biçim) |
| Bağlantı durumu | mürekkep / kurşun / kırmızı | dolu / halka biçimi + metin |

Mavi kalem ile kırmızı kalem deuteranopide birbirine yaklaşır (mavi/mor); ikisi hiçbir yerde aynı biçimde
kullanılmaz (mavi = nokta, çentik, elips; kırmızı = elips yalnız "Geçti" sözünün çevresinde, dikey çizgi).

### 10.5 320 dp genişlik
İçerik 288 dp. Kare kartlar 139 dp'ye iner; plaka %40 yüksekliğinde gravür hâlâ tanınır (siluet kuralı, §8.3).
**288 dp'den dar içerikte kare kartlar geniş biçime geçer** (tek sütun) [K]. Alt çubukta yazılar sığmazsa
SAHNE.md'deki gizleme kuralı (simge + açıklama). Formdaki seçenekler (daire içine alınanlar) tek satıra sığmazsa
`FlowRow` ile alt satıra kayar; elips iki satırda ayrı ayrı çizilir. Mezura okuması 40 sp'ye iner.

## 11. Eski ekranlar: kaldırma ve işlev eşitliği [K]

### 11.1 Karar ve olgular

Kullanıcı kararı (2026-12-03): eski View ekranları kaldırılır, giydirilmez. Kaldırılacaklar: `P/ekran/AnaEkran.kt`,
`AnaDenetleyici.kt`, `KayitEkrani.kt`, `KayitFormu.kt`, `FormKaydi.kt`, `Liste.kt`, `Takvim.kt`,
`TakvimDenetleyici.kt`, `TakvimGorunumu.kt`, `Tasarim.kt`, `EkranMetinleri.kt` ve `CekirdekYuzu.kt` (yalnız bunlar
kullanıyorsa; kaldırma dilimi her dosyanın başka kullanıcısını arar), `P/kimlik/EslestirmeEkrani.kt` (yerine
Compose eşleştirme gelince). `DurumGostergesi.kt` Sahne tarafından da kullanıldığı için (`ekranlar/BugunDurum.kt`,
`veri/BugunDenetleyici.kt`) **kalır**, Sahne paketine taşınabilir.

Koddan doğrulanan olgular (2026-12-03):
- Manifest: `.ekran.AnaEkran` tek release başlatıcısı (`MAIN`/`LAUNCHER`); `SahneEtkinligi` `exported="false"`,
  başlatıcı girişi yalnız `src/debug/AndroidManifest.xml`'de ("Ajanda Sahne").
- `P/alarm/Bildirimler.kt:219` durum bildirimine dokununca `AnaEkran`'ı **sınıf adıyla** açıyor
  (`setClassName(…, "dev.eren.ajanda.ekran.AnaEkran")`); kaldırmadan önce `SahneEtkinligi`'ne çevrilmeli,
  yoksa bildirim dokunuşu çöker.
- `SahneEtkinligi.kt:313` eşleştirme için eski `kimlik.EslestirmeEkrani`'nı açıyor.
- `YOL-HARITASI.md` §1, "Sahne arayüzü (Kol U)" satırı: kapı koşullarından biri **"Sahne yalnız debug
  başlatıcısında"**; ayrıca v3'e yazan yüz ve "Bekleyen değişikliği at / Yeniden uygula" bağlı değil
  (`FormKapisi.V3_YAZMA_ACIK`, `V3_YOLU_BAGLI` kapalı), fotoğraf ekleme kapalı.
- `YOL-HARITASI.md` §1 "v3 kapısı": beş maddeden 3 ve 4 kapalı, 1 kısmen açık (telefonun yerel birleşme ve
  yedekten dönüşte öğe öğe liste birleşimi), 5 açık (E1, eklerin yedeği), 2'nin kapanışı ayrıca doğrulanmadı.
  Hepsi kapanmadan `ajanda_arac_v3` açılmaz ve v3 düzenleme yüzleri çekirdeğe bağlanmaz.

Sonuç: Sahne'nin asıl başlatıcı olması (release'te açılması), bugün yazılı olan kapı koşulunu ("yalnız debug")
değiştirir. Bu iki yoldan biriyle olabilir: (a) v3 kapısı kapanır; ya da (b) Sahne, v3 yüzleri kapalıyken
(`FormKapisi` bayrakları kapalı, fotoğraf ekleme kapalı) release'e çıkarılır ve kapı notu buna göre güncellenir.
Hangisi olduğu ürün ve güvenlik kararıdır (§17.3). Kaldırma dilimi (K) bu karar verilmeden başlamaz.

### 11.2 Yalnız eski ekranlarda olan işlevler ve Sahne'deki yerleri

Sahne'de karşılığı **olanlar** (kaldırınca kayıp yok, koddan doğrulandı): bağlantı durumu ve penceresi
(`BugunDurum.kt`), hatırlatma durumu ve çözüm düğmeleri (`BugunDurum.kt`, `HatirlatmaUyarilari`), gönderilemeyenler
ve "Düzelt / At" (`BugunDurum.kt`, `Gezgin.retIslemId`), tamamla / yeniden aç / iptal / sil / seriyi düzenle
(`AyrintiEkrani.kt`, `AyrintiBolumleri.kt`), silinen kaydın geri yüklenmesi ayrıntıdan (`AyrintiModeli`),
tarihli işlerin listesi (Bugün'deki "Yaklaşan günler" kümesi, `BugunModeli.kt:82`), taslak onayı (Bugün, Takvim,
Tarihsizler), eşleşmemiş kurulum şeridi (`BugunDurum.kt`), izin anı (`IzinAni.kt`), geçiş kartı (`GecisParcalari.kt`).

Sahne'de karşılığı **olmayanlar** ve yerleri:

| Eski yer | İşlev | Sahne'de nereye, nasıl | Tasarım kaynağı |
|---|---|---|---|
| `kimlik/EslestirmeEkrani` (View) | Eren servisiyle eşleştirme (kod girişi) | Ayarlar > Eren servisi > "Eren'e bağlan" → Compose eşleştirme katmanı; kod alanı koçan (§6.15) | AYARLAR.md §2.2 |
| `AnaEkran` menüsü "Dışa aktar" / "İçe aktar" (`AktarmaAkisi`, SAF dosya seçici) | Kayıtları dosyaya yedekleme ve geri alma | Ayarlar > Yedek bölümü, iki çizgili satır; önizleme penceresi `SahnePenceresi` | AYARLAR.md §3 |
| `AnaEkran` "Eren servisiyle birleştir…" ve birleştirme şeridi (`BirlestirmeAkisi`) | Yerel kayıtları servisle birleştirme onayı, "Şimdi değil" sonrası yeniden açma | Bugün başında `NotKagidi` şerit (diğer şeritlerle aynı yer) + Ayarlar > Eren servisi satırı; soru penceresi dışarı dokununca kapanmaz | AYARLAR.md §5 |
| `AnaEkran` menüsü "Silinenler" (`Gorunum.SILINENLER`) | Silinmiş kayıtların listesi ve geri yükleme | **Yeni** `Hedef.Silinenler`: Ayarlar'da "Kayıtlar" bölümü (Eren servisi ile Yedek arasında), satır "Silinenler" + sayı; sayfa çizgili liste (§5.3 "Silinen"), satıra dokununca Ayrıntı (silinen kipi, "Geri yükle"). Metin "Silinenler" eski menüden aynen. | bu belge |
| `AnaEkran` menüsü "Taslaklar (N)" (`Gorunum.TASLAKLAR`) | Bütün taslakların tek listesi (ileri tarihliler dahil) | Bugün'de, açılmamış ileri tarihli taslak varsa "Yaklaşan günler" kümesinde zaten görünüp görünmediği **D1'de koddan doğrulanacak**; görünmüyorsa Bugün başında `NotKagidi` şerit "Asistan N taslak ekledi; onayınızı bekliyor." (eski metin) + "Gözden geçir" → Takvim'de ilk taslaklı güne gider. | bu belge [Ö] |
| `AnaEkran` menüsü "Tamamlananları göster/gizle" | Listede bitenleri açma | Karşılığı gerekmez: Bugün'de Bitenler koçanları, Takvim'de her günün bitenleri görünür. Kaldırılır. | yok |
| `AnaEkran` "Eren servisi eşleştirmesi" menüsü | Eşleştirmeye ulaşma | Ayarlar satırı + bağlantı durumu penceresindeki "Eşleştirme" düğmesi (var) | AYARLAR.md §2 |
| `alarm/Bildirimler.kt` durum bildirimi | Bildirime dokununca uygulamayı açma | Hedef `SahneEtkinligi`; bildirimden gelişte Bugün açılır (bugünkü `bildirimdenGeldiyse` davranışının karşılığı `SahneEtkinligi`'de var mı **K'da doğrulanır**) | bu belge |
| Otomatik klasör yedeği (`aktarma/OtomatikYedek*`) | Hiçbir ekranda arayüzü yok (eski ekranda da) | Kaldırmanın ön koşulu değil; AYARLAR.md §4 ile Ayarlar'a gelir | AYARLAR.md §4 |

## 12. Uygulama sırası (dilimler)

Kurallar: her dilim bir agent'ın uçtan uca yapacağı büyüklüktedir (yaklaşık 30 istek / 150 bin belirteç). İki
paralel dilim aynı dosyaya dokunmaz. **Ortak bileşenlere (`bilesen/`, `tema/`) yalnız D0 dokunur**; sonraki
dilimler bir ortak bileşende değişiklik gerektiğini görürse durur ve şefe yazar (paralel dilimlerin ekran
görüntülerini bozmamak için). Ekran görüntüsü dosyalarının sahibi tabloda yazılıdır; bir dilim yalnız kendi
önekindeki görüntüleri yeniden kaydeder (`recordRoborazziDebug` filtreli) ve hepsini doğrular
(`verifyRoborazziDebug`). Gradle derleme kilidi paylaşıldığı için paralel dilimlerin derlemeleri sıraya girer;
şef bunu planlar.

### 12.1 Aşama 1: yüzeyler ve bileşenler

| Dilim | Kapsam | Sahip olduğu yollar | Yeniden kaydedilen görüntüler | Bağımlılık |
|---|---|---|---|---|
| **D0 Temel** | `DefterRenkleri` ve `SahneRenkleri` eşlemesi (§3.1), `LevhaRengi`'nin tek kâğıt takımı, `SahneOlculer` köşeleri, hareket belirteçleri (§3.5), `bilesen/Kagit.kt` (Kulis malzemesinin taşınması), `KalemIzleri.kt`, `IsKarti.kt` (Levha'nın yerine; bütün durumlar §5.3, mürekkeple geçme §7.3), `Satirlar.kt` (satır, pul, koçan, KalanKarti), `Dugmeler.kt`, `SahneCubugu.kt`, `Tost.kt`, `DurumParcalari.kt` (pencere, şerit, `NotKagidi`, `CizgiliSayfa`), `SagaCek.kt`, `CizimYuvasi.kt`, `BosGunGravuru.kt`, `GecisParcalari.kt`, `SahneGreni.kt` (kaldırma), `cizim/KayitCizimi.kt` mürekkep kipi (§8.5), kökte `kagitDokusu` (`SahneKok.kt`, `SahneTema.kt`). Yeni bileşen katalog testi. | `P/ekran/sahne/tema/`, `P/ekran/sahne/bilesen/` (Mezura* hariç), `P/ekran/sahne/cizim/KayitCizimi.kt`, `P/ekran/sahne/cizim/HazirCizim.kt`, `P/ekran/sahne/kulis/KulisMalzeme.kt` (yalnız taşıma), `P/ekran/sahne/SahneKok.kt`, yeni test `DefterBilesenTest` | `S/defter/` (yeni katalog), ardından **`S/sahne/` tamamı bir kez** (renk eşlemesi her ekranı değiştirir); `S/kulis/` doğrulanır, değişmemeli | yok; **ilk ve tek başına** |
| **D1 Bugün ve Işık** | §6.1, §6.2, §5.7 (Bugün tarafı), şeritler, Kulis çekmesi; ileri tarihli taslak şeridinin gerekip gerekmediğinin doğrulanması (§11.2) | `P/ekran/sahne/ekranlar/Bugun*.kt` (BugunDurum hariç), `KulisCekmesi.kt`, `Ortak.kt`, `P/ekran/sahne/isik/` | `bugun_*`, `bagli_bugun_*`, `bos_gun_*`, `biten_hapi_*`, `isik*`, `kulis_giris_cekme*`, `kulis_giris_kocan*` | D0 |
| **D2 Takvim, Tarihsizler, Spot** | §6.3, §6.4, §6.8 | `P/ekran/sahne/ekranlar/Takvim*.kt`, `TarihsizEkrani.kt`, `P/ekran/sahne/spot/` | `takvim_*`, `tarihsiz_*`, `spot_*`, `bagli_tarihsiz_spot*`, `kulis_giris_takvim*` | D0 |
| **D3 Ayrıntı, Form, Mezura** | §6.5, §6.6, §6.7 | `P/ekran/sahne/ekranlar/Ayrinti*.kt`, `Form*.kt`, `Ornekler.kt`, `P/ekran/sahne/bilesen/Mezura*.kt` | `ayrinti_*`, `form_*`, `mezura*`, `yeni_kayit*` | D0 |
| **D4 Perde ve katmanlar** | §6.9, §6.14 (izin anı, durum pencereleri), Ayarlar yer tutucusunun görünüşü | `P/ekran/sahne/perde/`, `ekranlar/IzinAni.kt`, `ekranlar/BugunDurum.kt`, `ekranlar/KatmanYerTutuculari.kt` | `perde_*`, `bagli_perde*`, `gecis_*`, `kulis_giris_perde*` | D0 |
| **D5 Kulis bağlama ve akış** | Kulis'in ortak belirteçlere ve bileşenlere bağlanması (§6.10), yinelenen Kulis kodunun silinmesi, uçtan uca akış görüntüleri, iki tema ve 320 dp son göz denetimi | `P/ekran/sahne/kulis/` (kaynak, halka, plan vb. içerik değişmez), `P/ekran/sahne/gezinme/` (yalnız geçiş görünüşü gerekirse) | `akis_*`, `cizim_*`; `S/kulis/` **doğrulanır, değişmemeli** | D1, D2, D3, D4 |

D1, D2, D3, D4 **paralel** gider (dosyaları ayrık). D0 ve D5 sıralıdır.

### 12.2 Aşama 2: gravür takımı

| Dilim | Kapsam | Sahip olduğu yollar | Görüntüler | Bağımlılık |
|---|---|---|---|---|
| **G1 Gravür varlıkları** (görsel varlık agent'ı) | §8: 29 görsel, künyeler, katalog görüntüsü (depo dışı) | `R/drawable-nodpi/gravur_*.webp`, `tasarim/LISANSLAR.md` | yok | yok; **aşama 1'le paralel başlayabilir** |
| **G2a Gravür katmanı** | `GravurPlakasi` (anahtar → görsel, ikili ton, kurşun kipi, mürekkeple geçmenin gravür hâli, pul kırpımı, bellek: aynı anda en çok 12 çözülmüş görsel, `ImageBitmap` önbelleği); `IsKarti`, satır pulu, koçan ve `CizimYuvasi`'nın gravüre geçmesi | `P/ekran/sahne/cizim/` (yeni `Gravur*.kt`), `P/ekran/sahne/bilesen/` | `S/defter/`, `S/sahne/` tamamı | G1, D5 |
| **G2b Gravürün özel yerleri ve temizlik** | Ayrıntı kapağı ve gravür pulu, Form öneri gravürü, Spot, Perde selamı, Takvim boş gün; döngüsel hareketlerin kaldırılması; vektör takımın (`cizim/takim/`, `Cizim.kt`, `CizimHareketi.kt`, `CizimKaydi.kt`, `HazirCizim.kt`) ve `LevhaRengi`'nin silinmesi; `CizimOnerisi` kalır | `P/ekran/sahne/ekranlar/Ayrinti*.kt`, `Form*.kt`, `P/ekran/sahne/spot/`, `P/ekran/sahne/perde/`, `P/ekran/sahne/cizim/takim/` ve eski çizim dosyaları, `tema/SahneRenkleri.kt` | `ayrinti_*`, `form_*`, `spot_*`, `perde_*`, `akis_*`, `cizim_*` (katalog gravür kataloğuna döner) | G2a |

### 12.3 Eşitlik ve kaldırma

| Dilim | Kapsam | Sahip olduğu yollar | Görüntüler | Bağımlılık |
|---|---|---|---|---|
| **U4 Künye sayfaları** | AYARLAR.md §12'deki dilimler, bu belgenin bileşenleriyle (§6.15); ek olarak `Hedef.Silinenler` (§11.2). Büyüklüğü bir dilimi aşarsa AYARLAR.md §12'deki bölümlemeyle birden çok agent'a ayrılır. | AYARLAR.md §11–12'nin yolları, `ekranlar/Ayarlar*.kt`, `ekranlar/Silinenler*.kt` (yeni), `veri/Ayarlar*.kt`, `veri/Silinenler*.kt` (yeni), `gezinme/Gezgin.kt` (yeni hedefler) | `ayarlar_*`, `silinenler_*` (yeni) | D0; Bugün'deki birleştirme şeridi için D1 |
| **K Eski ekranların kaldırılması** | Manifest: `SahneEtkinligi` asıl başlatıcı ve release'te açık, `AnaEkran`/`KayitEkrani`/`EslestirmeEkrani` girdileri kalkar, debug'daki ikinci başlatıcı kalkar; `Bildirimler.kt` hedefi; §11.1'deki dosyaların silinmesi ve testlerinin kaldırılması ya da Sahne'ye taşınması; `YOL-HARITASI.md` kapı notunun güncellenmesi (şef) | `AndroidManifest.xml` (main ve debug), `P/ekran/*.kt` (Sahne dışı), `P/kimlik/EslestirmeEkrani.kt`, `P/alarm/Bildirimler.kt` (yalnız hedef satırı), ilgili testler | yok (eski ekranların görüntüsü yoksa); `verifyRoborazziDebug` | U4 tamam **ve** §11.1'deki kapı kararı (§17.3) |

Sıra özeti: D0 → (D1 ‖ D2 ‖ D3 ‖ D4) → D5 → G2a → G2b. G1, D0 ile aynı anda başlar. U4, D0'dan sonra (birleştirme
şeridi D1'den sonra) aşama 1 ile paralel gidebilir; dosyaları ayrıktır, yalnız `gezinme/Gezgin.kt`'ye U4 dokunur.
K en sondadır.

## 13. Kontrol listesi (her dilimin bitti tanımına eklenir)

1. Açık ve koyu temada, 320 dp'de ve yazı ölçeği 2'de kendi görüntüleri kayıtlı.
2. Ekranında yeni renk değeri yok: renkler yalnız `Sahne.defter` üzerinden (`Color(0x…)` araması temiz;
   gravür ikili ton sabitleri hariç).
3. Köşe 4 dp (daireler hariç); hap biçimi kalmadı.
4. Durum bilgisi renk dışı kanalla da veriliyor (§10.4).
5. Hareketi azalt kipinde §7.4 karşılıkları.
6. Metin değişmedi (`SahneMetinleriTest` yeşil).
7. Kulis görüntüleri değişmedi.

## 14. Bilinen riskler

- **Kâğıt dokusu bellek ve çizim maliyeti**: bütün ekranlar ve kartlar aynı `ImageShader`'ı paylaşır
  (`dosemeFircasi` bir kez); kart başına yeni bitmap yok. Kayma (`translate`) ücretsizdir.
- **Kart sınırının zayıflığı** (1.12): gölgesi kapalı cihazlarda (düşük güç kipi gölgeyi kapatmaz ama bazı
  üretici temaları `elevation`'ı sadeleştirir) kenarın 1 px `cizgi`'si tek sınırdır. Kabul edildi.
- **Gravür tutarlılığı**: tek kaynaktan 29 konu bulunamayabilir; §8.2'deki kaplama aralığı ve §8.3'teki yedek
  konular bu yüzden var. Takım tutarsız görünürse G1 katalog görüntüsüyle şefe döner, G2a başlamaz.
- **Gravür belleği**: 960 × 640 gri görsel ARGB_8888'de 2,4 MB; Bugün'de 12'den fazla kart nadirdir ama yoğun
  günde pul (44 dp) için `inSampleSize` ile küçültülmüş çözüm gerekir (G2a).
- **Sharedbounds ve eğim**: büyük kartın 0.6° eğimi geçişte 0'a iner; eğimli kırpma ile paylaşılan sınırın
  çakışması gerçek telefonda denenmeli.

## 15. Görsel taslak

Bu belge için ayrı taslak görüntü üretilmedi; ölçüler kayıtlı ekran görüntülerinden ve Kulis'in var olan
bileşenlerinden çıkarıldı. D0'ın bileşen katalog testi (`S/defter/`) ilk gerçek taslaktır ve şef onu
kullanıcıya gösterir.

## 16. SAHNE.md ve KULIS.md ile ilişki

Bu belge o iki belgeyi değiştirmez; aşağıdaki bölümlerin yerine geçer. Tabloda olmayan bölümler geçerlidir.

| Belge, bölüm | Konu | Bu belgede | İlişki |
|---|---|---|---|
| SAHNE.md §1.1 | Yüzey belirteçleri | §3.1 | **yerine geçer** (eşleme tablosuyla) |
| SAHNE.md §1.2, §1.3 | Levha takımları ve Compose'a aktarımı | §3.1, §5 | **yerine geçer** (takımlar ölür) |
| SAHNE.md §2 | Yazı | §3.2 | geçerli; Kalam kuralı eklenir |
| SAHNE.md §3.1 | Genel ölçüler (26 dp köşe) | §3.3 | köşe **yerine geçer**; paylar ve dokunma hedefleri geçerli |
| SAHNE.md §3.2 | Bugün ve mozaik | §5.1–5.2, §6.1 | düzen ve sıralama geçerli; levhanın içi ve tamamlama dairesi **yerine geçer** |
| SAHNE.md §3.3 | Taslak (karakalem) levha | §5.3 | **yerine geçer** |
| SAHNE.md §3.4 | Bitenler ve tarihsizler | §5.5, §6.4 | **yerine geçer** |
| SAHNE.md §3.5 | Alt çubuk | §6.11 | görünüş **yerine geçer**; davranış geçerli |
| SAHNE.md §3.6 | Takvim | §6.3 | görünüş **yerine geçer**; ızgara kuralı geçerli |
| SAHNE.md §3.7 | Ayrıntı | §6.5 | görünüş **yerine geçer**; içerik sırası geçerli |
| SAHNE.md §3.8 | Yeni kayıt | §6.6 | görünüş **yerine geçer**; öneri/sahiplenme kuralları geçerli |
| SAHNE.md §4 | Hareket ilkeleri ve eğriler | §3.5 | yay değerleri **yerine geçer**; eğriler geçerli |
| SAHNE.md §5.1–5.7, §5.11, §5.15 | Hareketler | §7.1, §7.3 | belirtilen satırlar **yerine geçer** |
| SAHNE.md §6 | Hareketi azalt | §7.4 | genişletir |
| SAHNE.md §7 | Çizimler | §8 | aşama 1'de §7.2 rolleri §8.5 mürekkep kipine eşlenir; aşama 2'de bütünüyle **yerine geçer** (§7.1'in anahtar tablosu `CizimOnerisi`'nde yaşar, geçerli) |
| SAHNE.md §8.3, §8.4 | Sağa çekme, mezura | §7.1, §6.7 | görünüş **yerine geçer**; davranış geçerli |
| SAHNE.md §8.5 | Sekmeli ayrıntı | §6.5 | görünüş **yerine geçer** |
| SAHNE.md §9 | Yoğun gün | §5.7 | eşikler geçerli; görünüş **yerine geçer** |
| SAHNE.md §10.1 | Kontrast | §3.4 | **yerine geçer** |
| SAHNE.md §10.2, §10.3 | Büyük yazı, TalkBack | §10.2, §10.3 | geçerli; eklenir |
| SAHNE.md §11 | Taşınmayacaklar | §8.5 | "Bağlantı kartındaki harita çizimi" aşama 2'de gravüre döner |
| KULIS.md §1.1 | Malzeme ayrımı tablosu | §2.2, §2.3 | **yerine geçer** (ayrım kalkar; kalem anlamları genelleşir) |
| KULIS.md §2 | Yazı | §3.2 | geçerli |
| KULIS.md §3.1 | Kulis belirteçleri | §3.1 | `DefterRenkleri`'ne **genelleşir** (değerler aynı) |
| KULIS.md §3.2 | Doku ve malzeme | §3.3, §4 | genelleşir; bileşenler `bilesen/Kagit.kt`'ye taşınır |
| KULIS.md §8.1 | Hareket belirteçleri | §3.5 | genelleşir |
| KULIS.md §11 | Görsel çekim listesi | §8 | geçerli (Kulis görselleri); yeni takım §8'de |
| KULIS.md §14 | Sahne için altı dokunuş | §6 | **yerine geçer** (dokunuş değil, tam geçiş); §14.2 gren ve §14.4 biten hap'ı ölür, öteki dört kalır |
| KULIS.md §15.1 madde 1 | Levha çizimleri ayrı iş | §8, §12.2 | **kapsama alındı** |
| KULIS.md §17 | Belgeden ayrılanlar | yok | geçerli (biten saati kuralı §5.5'te kullanılır) |
| AYARLAR.md §0.1 ve bileşen tarifleri | Ayar bileşenlerinin görünüşü | §6.15 | görünüş **yerine geçer**; içerik ve davranış geçerli |

## 17. Kullanıcıya sorulacaklar (önerimle)

1. **Işık'ın gök rengi.** Bugün zemininin saate göre renklenmesi kâğıtta yok olur; yerine şeridin yanında saatle
   değişen küçük bir gök gravürü (Kulis halkasının ortasındaki dört gravür) gelir. **Önerim: evet, madalyon.**
   Zeminin kendisini renklendirmek "renk yalnız kalemde" kuralını bozar ve kâğıt dokusunu bulandırır.
2. **Uygulama simgesi.** Bugünkü başlatıcı simgesi Android'in hazır takvim simgesi (`@android:drawable/ic_menu_agenda`).
   Defter kavramıyla bir simge (kâğıt üstünde mürekkep gravür) bu işin kapsamında değil ama Sahne asıl başlatıcı
   olunca görünür hâle gelir. **Önerim: K diliminden önce ayrı küçük iş olarak sorulsun.**
3. **Sahne'nin release'e çıkma yolu** (§11.1): v3 kapısı kapanmayı beklesin mi, yoksa v3 yüzleri kapalı Sahne
   release'e çıkıp eski ekranlar daha erken mi kalksın? **Önerim: (b)**: Sahne'deki v3 yazan yüzler zaten
   bayrakla kapalı; eski ekranlar da v3 yazmıyor; Sahne'yi release'te açmak v3 kapısının koruduğu yolu açmaz.
   Ama kapı notunu yazan gözden geçirmenin bu ayrımı onaylaması gerekir; karar kullanıcının ve şefin.

## 18. Uygulamada belgeden ayrılanlar (2026-12-03)

Bu bölüm, belgenin geri kalanı değiştirilmeden, uygulamanın bilinçli olarak ayrıldığı yerleri kaydeder; çelişkide
bu bölüm geçerlidir. Dosya yolları `P/ekran/sahne/` altındadır. Kullanıcı kararları (2026-12-03) belgenin
temelidir ve değişmedi: Kulis stili uygulamanın tamamına taşınır; renkli levhalar kâğıt karta, vektör çizimler kamu
malı gravüre döner, renk yalnız kalem işaretlerinde kalır; eski View ekranları giydirilmez, kaldırılır.

### 18.1 Ayrılıklar

| Bölüm | Belge ne diyordu | Uygulama ne yapıyor | Neden |
|---|---|---|---|
| §8.1 | Birincil kaynak Sears 1897 ve 1902 katalogları; bulunamayan konu için ansiklopedi ve müze kaynakları | Takımın 29 görselinin hepsi tek kaynaktan: Sears, Roebuck Catalogue No. 104, Bahar 1897 (Public Domain Mark 1.0); 1902 katalogları ve ikincil kaynaklar kullanılmadı. Künyeler `LISANSLAR.md` "Defter gravürleri" | Takım tek elden çıkmış görünsün |
| §8.3 | Konu tablosu (birincil konu, yedek konu) | Tek kaynakta birincil konu olmayan anahtarlar başka nesneye geçti: `araba` at ve örtülü yük arabası, `genel` çalar saat, `telefon` masa telefonu, `dogum_gunu` "Best Wishes" yazılı şekerlik, `fatura` gazyağı lambası, `kargo` çuvallı el arabası, `is` kepenkli büro masası, `spor` tenis raketi, `evcil` av köpeği başı, `doktor` doktor çantası, `ev` asma kilit ve anahtarı, `toplanti` el zili, `bitki` sulama kabı, `temizlik` fırçalı faraş, `mektup` zarf desteleri. Bir kısmı tablodaki yedek de değil | Tek kaynak kuralı (yukarıdaki satır); seçimler künyede |
| §8.2 (pul) | Pul, plaka görselinin `ContentScale.Crop` ile merkez kırpımı | Pula nesnenin **sınır kutusu** (çevresinde pay) sığdırılır; kutu çözümde bir kez ölçülür (`cizim/GravurPlakasi.kt`, `cizim/GravurBellegi.kt`) | Kare merkez kırpımı uzun nesneleri (at arabası) yarıda keser |
| §8.2, §14 (bellek) | Dosyada alfa yok, beyaz zemin `gravurSuzgeci` ile kâğıda oturur; bellek tahmini ARGB_8888 ile | Dosyada yine alfa yok; çizimde gri görsel mürekkep katmanına çevrilir: beyaz eşiğin üstü tam saydam, altındaki kâğıt ve dokusu görünür. Görseller RGB_565 çözülür; bellekte en son kullanılan en çok 12 çözülmüş görsel (LRU), pulda küçültülmüş çözüm | WebP'nin zemin gürültüsü kâğıtta leke bırakmasın; RGB_565 gri gravürde ARGB_8888'in yarısı (960 × 640 → 1,2 MB, en kötü 12 × 1,2 MB) |
| §3.5 | `yayHizli()` / `basma()` 0.85 / 320 | `yayHizli` kalktı; aynı değerlerle adı `kagitHizli` (`tema/SahneHareket.kt`), `basma` onu kullanır. Kulis'in koçan basması, plan çentiği, tutamak ve rekor kartı da eski 0.65 / 300 yayından bu yaya geçti | Kulis ortak yaya bağlandı (D5b) |
| §6.10, §13 madde 7 | Kulis görüntüleri değişmez | Ortak yaya geçiş yüzünden Kulis'te yalnız iki ara kare görüntüsü değişti (D5b commit iletisi) | Yukarıdaki satırın sonucu |
| §4.1 | `ElDairesi` titrekliği ±0.6 dp, uçlar 8° üst üste | Tamamlama dairesinde titreklik 1.3 dp, uçlar 14° üst üste, dikey basıklık 0.95 (`bilesen/KalemIzleri.kt`); öteki izler ±0.6 dp | 42–46 dp'lik dairede 0.6 dp gözle seçilmiyordu; 1.3 dp el çizimi gibi okunuyor, bozuk daire görünmüyor |
| §5.1, §5.3 (kenar) | Kart kenarı 1 px `cizgi` | Koyu temada kenar `kursun` %38 (`bilesen/IsKarti.kt`) | Koyu temada `cizgi` kartı sayfadan ayırmaya yetmiyor, gölge siyah zeminde görünmüyor |
| §4.1, §5.3 ("Geçti") | `ElElipsi` hedefin 10 dp dışından | "Geçti" elipsinin payı 4 dp; dar kartta (kare, 320 dp, büyük yazı) "Geçti" ve not alt satıra kayar | Baş satırına sığsın, kesilmesin |
| §5.3 (taslak) | Taslakta daire yok, yerine "Onayla" / "Vazgeç" | Onay düğmeleri kartın altına akışla yerleşir | Yazıyla ya da plakayla çakışmasın |
| §5.3 (iptal) | İptal kartı "onaylı gibi, %60 opak" | %60 solukluk yalnız kâğıda (zemin, kenar, gölge); yazı saydamlaşmaz, plaka soluk, başlık üstü çizili | Karşıtlık (§10.1): kurşun başlık açıkta ≥ 4,76:1, koyuda ≥ 5,68:1 |
| §5.2 (geniş) | Geniş kartta yazı sol yarıda, plaka sağ yarıda | En uzun kelime sol yarıya sığmazsa düzen alt alta olur: plaka üstte, yazı tam genişlikte altta. Öneri yaprağının başlığında aynı durumda düğme başlığın altına iner (`ekranlar/BugunMozaik.kt`) | Büyük yazıda başlık kelime ortasından kırılmasın |
| §6.11 | Cilt şeridi iç boşluğu 6 dp; yazılar yalnız ölçek ≥ 1.3'te gizlenir | 64 dp = 6 dp yan, 8 dp üst/alt pay + 48 dp öğe; yalnız seçili sekme yazısını gösterir, ötekiler simge (ölçek ≥ 1.3'te hiçbiri). Sekmelerde odak ve basma izi `ciltYazi` (`bilesen/SahneCubugu.kt`) | Üç sekme yazılarıyla 360 dp'ye sığmıyor; cilt = `murekkep` olduğundan mürekkep renkli odak izi görünmezdi |
| §7.4, §6.12 | Hareket azaltılınca kalem izleri anında çizili ama renk 150 ms solar; tostun çıkışı 160 ms solma | Hareket azaltılınca kalem izi ve tost solmaz, anında gelir ve gider | SAHNE.md §6 "her şey anında biter" ve ekran testlerinin "anında son hâlinde" sözleşmesi |
| §6.2, §17.1 | Gök rengi sorusu açık bırakılmıştı (öneri: madalyon) | Önerilen yol uygulandı: zemin saate göre renklenmez (`IsikPaleti` kalktı); gök madalyonu ve saat cetveli | §17.1'deki öneri |
| §6.2 (şerit) | Saatli işler cetvelde `maviKalem` çentik | Açık işler çentik; biten iş çizginin üstüne oturan `kursun` 10 dp el tiki (`isik/GunSeridi.kt`) | Renk olmadan da ayrılsın (§10.4); Takvim'in biten işaretiyle aynı biçim |
| §6.1, §5.3 (kalanlar) | "Önceki günlerden kalan" çizgili satır | Küçük kâğıt kartların (`KalanKarti`) yatay şeridi kaldı, sayfa kenarına taşar; şeritte sağa çekme yok | Bugün'ün düzeni korundu (§5: düzen değişmez, değişen kartın kendisi) |
| §6.3 | Seçili gün elipsi hedefin 10 dp dışından; numara ağırlığı yalnız bugün (800) ve seçili (700) için | Elips payı 6 dp; ay içi günler 500, ay dışı 400. Dönem çizgisinin adı çizginin üstünde yazılır, tamamlanan dönemin adı üstü çizili, taslak dönem kesikli `kursun` (`ekranlar/TakvimIzgarasi.kt`) | 320 dp'de hücre 41 dp, elips komşuya değmesin; belge öteki günlerin ağırlığını ve dönem adını tanımlamıyordu |
| §6.8 | Işık lekesi `aydinger` → `kagitKart`; kenar vinyeti `murekkep` %0 → %14 | Koyu temada lekenin merkezi `kagitKart`'ın `murekkep`'e %7 açılmışı; vinyet `golge` %30 (`spot/SpotSahnesi.kt`) | Koyu temada `aydinger` karttan koyu, `murekkep` açık: belgenin kuralı ışığı koyulaştırır, kenarı aydınlatırdı |
| §6.5, §3.5 | Ayrıntı'nın "Bitti" hareketi anılmıyordu (eski konfeti) | "Bitti"de konfeti yerine başlığın üstü çizilir; `patlama` silindi | Döngüsel ve parçalı hareketler aşama 2'de ölür |
| §13 madde 2 | Renkler yalnız `Sahne.defter` üzerinden | Bilinçli istisnalar: tam ekran fotoğraf görüntüleyici temadan bağımsız koyu ışık kutusu, sayfa göstergesi beyaz (`ekranlar/AyrintiFotograflari.kt`); yer tutucu fotoğrafların tonları ham renk (`ekranlar/FormSahnesi.kt`) | Fotoğraf kendi renkleriyle görülsün; yer tutucu tonlar arayüz rengi değil, fotoğrafın yerine geçen içerik |
| §6.9 | Selam kartları 64 dp `kagitKart`; kadife değişmez (KULIS.md §17: temanın domates tonuna çekilir) | Sahnedeki kartlar ve biletler her temada açık kâğıt (`SahneRenkleri.Acik`); kart boyu sahneye göre hesaplanır (en çok 150 dp, kişi sayısına göre sığar, arka sıra ×0.74; `perde/PerdeHareketi.kt`); kadifenin rengi K13 fotoğrafının kendisi (`perde/PerdeCizimleri.kt`) | Gece sahnesinde ışık alan nesneler; kadife malzemedir, renk belirteci değil (§2.3) |
| §6.14 | İzin anı metni Kalam 20 sp | Kulis'in `elNotu` stili (Kalam 19 sp; `ekranlar/IzinAni.kt`) | Kulis izin notuyla aynı rol ve stil |

### 18.2 Durum (2026-12-03)

**Biten dilimler** (hepsi ana dalda ve origin'de, uç `d29db21`): G1 gravür varlıkları `7e3c7e1` (29 görsel, 582 KB); D0a ortak
temel `b6d2e25`; D0b iş kartı, satırlar, pul, koçan `f5161fa`; G2a gravür katmanı `a8da231` (`884cbc4`
birleşmesinin içinde); D1 Bugün ve Işık `3b0c1fc`; D2 Takvim, Tarihsizler, Spot `5ce8ebd`; D3 Ayrıntı, Form, Mezura
`e6a610d`; D4 Perde ve katmanlar `eb4075c`; D5a temizlik `ce84cec` (vektör takım, `LevhaRengi`, `patlama`; 40 dosya,
yaklaşık 2.450 satır silindi; hiçbir ekran görüntüsü değişmedi); D5b göz denetimi ve Kulis'in ortak yaya bağlanması
`4fa1762`; gözden geçirme düzeltmeleri `d29db21`.

**Sıra §12'den nasıl ayrıldı.** Gravür takımı erken bittiği için G2a ekran dilimlerinden (D1–D4) önce yapıldı.
G2b'nin özel yerleri ekran dilimlerine dağıtıldı (Spot ve Takvim boş günü D2'de, Ayrıntı kapağı ve Form önerisi
D3'te, Perde selam kartları D4'te); G2b'nin temizliği D5a oldu. D1–D4 paralel değil sırayla koştu: tek çalışma
ağacında paralel agent'lar birbirinin derlemesini kırardı. D0 iki commit'e (D0a, D0b), D5 iki commit'e (D5a, D5b)
bölündü.

**Doğrulama** (şefin koşusu, `d29db21`): `testDebugUnitTest verifyRoborazziDebug assembleDebug` yeşil; 2012 test,
0 başarısız, 2 atlanan. İki bağımsız gözden geçirme (ortak katman; ekranlar) engel bulmadı, küçük bulgular
düzeltildi; düzeltmelerin yeniden turu da engel bulmadı. Debug APK'lar (`eb4075c`, ardından `d29db21`) telefona
gönderildi; **cihazda henüz denenmedi**.

**Kalanlar.**
- U4 (Ayarlar sayfaları ve Silinenler; `AYARLAR.md`, §12.3).
- K (eski ekranların kaldırılması): önce `alarm/Bildirimler.kt`'nin `AnaEkran` hedefi düzeltilmeli; Sahne'nin
  release'e çıkma kararı kullanıcıda (§17.3).
- Uygulama simgesi (§17.2): kullanıcıya soruldu, cevap yok.
- `HapDugme` adının değişmesi (belgelerle birlikte); `kulis/KulisMalzeme.kt`'deki yönlendirme sarmalayıcılarının
  kaldırılması (§12.1 D5'te kalkacaktı, kalmadı).
- Gerçek telefonda denenecekler: gravürün ilk karede boş plaka göstermesi, kadifenin OLED'de kırmızısı, bilet
  koçanının görünürlüğü, Spot lekesinin kayarken gecikmesi, büyük yazıda seçili gün elipsi, form seçeneğindeki tık
  titreşimi.
- Zayıf gravürler: koyu temada `kamp` taslak pulu ve `bitki`; anlamca `dogum_gunu`, `fatura`, `kargo`.
- Durum şeridindeki "Gör" düğmesinin dokunma hedefinin 48 dp olup olmadığı doğrulanmadı.
