# Kulis: Android tasarım belgesi

Sahne planı gösterir, Kulis gerçeği. Bu belge, Ajanda'nın gün sonu istatistik ve anlatı yüzü olan **Kulis**'in
ve Sahne'ye eklenecek altı küçük dokunuşun tek tasarım kaynağıdır. Ürün kararları `../YOL-HARITASI.md` 4A'da,
Sahne'nin kendi ölçüleri `SAHNE.md`'dedir; Kulis o belgenin hareket belirteçlerini (`SahneHareket`) ve
erişilebilirlik kurallarını devralır, burada yalnız yeni olan yazılıdır.

## 0. Nasıl okunur

- Birimler `SAHNE.md` §0 ile aynı: 390 dp genişlik başvuru ekranıdır; yazı `sp`, ölçü `dp`.
- **[K]** kesin karar, olduğu gibi uygulanır. **[Ö]** öneri: uygulayan agent değiştirebilir, değiştirdiğini
  yazar. **[?]** şefin ya da kullanıcının kararı gerekir (§15).
- Hareket adları `SahneHareket`'teki adlardır (`yay`, `yayHizli`, `oturma`, `yumusak`, `solma`, `kademe`).
  Yeni hareketler §8.1'de tanımlanır.
- Yazı tipi dosyaları `yazi/` altındadır (§2). Görseller henüz indirilmedi; çekim listesi §11'dedir.
- Bütün örnek metinler uydurmadır; gerçek kişi, gerçek uygulama adı ya da gerçek kullanım verisi yoktur.
  Uygulama adı yerine `{uygulama}` yazılır.

## 1. Kavram

### 1.1 Fikir

Gün bir oyundur. Sahne'de (Bugün, Işık, Spot, Perde) oyunun **planı** oynanır: renkli levhalar, büyük
başlık, ne yapılacağı. Perde inince kulise geçilir. **Kulis**, suflörün masasıdır: bir defter, kenarlarına
kurşun ve kırmızı kalemle notlar düşülmüş; bantla yapıştırılmış bir bilet koçanı; köşede bir damga; duvarda
bu haftanın afişi. Telefon gün boyu ne gördüyse (ekran, uygulamalar, adımlar, şarj) ve ajandada ne olduysa
(planlanan saat, biten an, ertelemeler) bu deftere yazılır; defter bunu bir anlatıya, bir halkaya ve birkaç
sayıya çevirir.

Malzeme ayrımı bu yüzün bel kemiğidir **[K]**:

| | Sahne (plan) | Kulis (gerçek) |
|---|---|---|
| Yüzey | düz renkli levha, 26 dp köşe | kâğıt (gerçek tarama dokusu), 4 dp köşe |
| Görsel | vektör çizim | gerçek gravür, taşbaskı, tablo (kamu malı) |
| Yazı | Besley başlık, Ysabeau Office arayüz | aynı takım + Kalam el yazısı kenar notu |
| Renk | levha takımları | mürekkep, kurşun kalem, mavi kalem (plan), kırmızı kalem (sapma) |
| Hareket | yaylı, oyuncu | kâğıt hareketi: kayar, düşer, damgalanır; daha ağır yay |

Mavi ve kırmızı kalem ayrımı gerçek bir sahne geleneğinden gelir: sahne amirleri suflör defterinde
işaretleri mavi kalemle koyar, düzeltmeleri kırmızıyla. Kulis'te **mavi kalem = plan**, **mürekkep = gerçek**,
**kırmızı kalem = plandan sapma**. Bu üç renk her grafikte aynı anlamı taşır.

### 1.2 Kullanıcı ne yaşar (tek cümleyle)

Akşam Perde'yi indirir, "Kulise geç"e dokunur; üstte Degas'nın kulisteki dansçıları, altında kâğıda
yazılmış iki üç cümlelik günü; halkada parmağını gezdirince gün geri sarılır, ortadaki gravür sabahtan geceye
döner, her çeyrek saatte telefon hafifçe tıklar; anlatıdaki "09:12"ye dokununca halka o ana kendisi döner.

### 1.3 Şefin çekirdek fikrine göre değişenler (gerekçeli)

1. **Kabul**: Kulis adı, defter/afiş dili, Günün hikâyesi, Gün halkası ve geri sarma, Plan ile gerçek,
   Haftanın afişi, içgörüler ve rekorlar kalıyor.
2. **Eklendi: anlatı ile halka bağlı.** Hikâyedeki saatler ve olaylar dokunulabilir; dokununca halka o ana
   döner. Halka ile kadro da bağlı: bir uygulamaya dokununca halkada yalnız onun dilimleri kalır. İstatistik
   ekranlarının "sayı yığını" hissini kıran şey bu karşılıklı gösterme.
3. **Değişti: "uygulama türüne göre" renk.** Android'in `ApplicationInfo.category` değeri kaba ve çoğu
   uygulamada `UNDEFINED`. On renkli bir halka okunmaz. Üç grup + "Diğer" (§3.3); tek tek uygulama, kadrodan
   seçilerek görülür.
4. **Değişti: uyku.** Sayı ya da puan yok. Halkada soluk bir bant ve her yerde "tahmini" sözü. Yanlış tahmin
   kullanıcıyı rahatsız eder; alçakgönüllü dil zorunlu (§10.6).
5. **Değişti: rekor ve seri.** Bozulan seri hiç gösterilmez ("seri bitti" yok); yalnız süren seriler ve en
   iyiler. Ekran süresine iyi/kötü rengi verilmez; kırmızı yalnız "plandan saptı" demektir, bu bir olgudur,
   yargı değil.
6. **Eklendi: Gün dökümü.** Halkanın tablo karşılığı (zaman sırasıyla bloklar). Hem TalkBack hem veriyi
   kendi gözüyle doğrulamak isteyen kullanıcı için.
7. **Ertelendi: afişi paylaşma.** Afiş kişisel veridir; ilk sürümde dışa aktarma yok **[?]** (§15).

## 2. Yazı

### 2.1 Seçim

Bricolage Grotesque çıkar. Yerine üç yüzlük bir takım gelir; üçü de google/fonts deposundan, SIL OFL 1.1,
ayrılmış yazı tipi adı (Reserved Font Name) yok. Dosyalar `yazi/` altında, değiştirilmeden:

| Rol | Yazı tipi | Dosya (`tasarim/yazi/`) | Bayt | Eksen / ağırlık | Tasarımcı |
|---|---|---|---|---|---|
| Başlık, afiş, anlatı | **Besley** | `Besley[wght].ttf` | 108.640 | wght 400–900 | Owen Earl (indestructible type*) |
| Başlık italiği, anlatıda vurgu | **Besley Italic** | `Besley-Italic[wght].ttf` | 112.792 | wght 400–900 | aynı |
| Arayüz, gövde, bütün rakamlar | **Ysabeau Office** | `YsabeauOffice[wght].ttf` | 401.964 | wght 1–1000 | Christian Thalmann |
| El yazısı kenar notu | **Kalam** | `Kalam-Regular.ttf` | 427.360 | tek ağırlık (400) | Indian Type Foundry |
| Lisanslar | | `OFL-Besley.txt`, `OFL-YsabeauOffice.txt`, `OFL-Kalam.txt` | 13.157 | | |

Toplam yazı tipi: **1.050.756 bayt** (~1,0 MB; Bricolage tek başına 408.496 bayttı). sha256 değerleri §16'da.

**Neden bunlar (bakılarak seçildi).** On beş başlık, dokuz gövde, dört el yazısı adayı Türkçe örnek metinle
önce düz görüntüye, sonra gerçek metin şekillendirmesiyle (başsız Chrome, `lang="tr"`) telefon genişliğinde
üç takım hâlinde döküldü ve karşılaştırıldı.

- **Besley** bir Clarendon yeniden yorumudur; Clarendon 19. yüzyıl tiyatro afişinin ve oyun programının
  harfidir. 800'de "Gün geç açıldı, güçlü kapandı." bir afiş satırı gibi durur, 400'de anlatı paragrafı
  basılı bir program gibi okunur. Renkli levhalarda (Sahne) başlık bilet gibi görünür. Young Serif daha
  tuhaf ve sevimli ama tek ağırlık; Kalnia ve Gloock ekranda tiyatrodan çok moda dergisi; Ultra ve Alfa Slab
  tek ağırlıkta fazla bağırıyor; IM Fell ve Sorts Mill küçük boyda dağılıyor.
- **Ysabeau Office**, Garamond'un iskeletine oturan, kalem izi taşıyan bir sans. Besley'nin iri ve düz
  karşısında hafif ve insanî; küçük boyda (13 sp) açık. Lining ve tabular rakamları düzgün çalışıyor (tnum
  ölçüldü, §2.4). Türkçe dil sistemi (`TRK`) tanımlı, `locl` var: Türkçe metinde `fi` bitişiği kendiliğinden
  kapanır.
- **Kalam** gerçek bir tükenmez kalem eli: harfler eğik, birbirine değmeden akıyor, Türkçe harflerin hepsi
  doğru. Mynerve elendi (küçük ş büyük harf biçiminde çiziliyor); Patrick Hand keçeli kalem gibi, çizgi
  roman havasına kayıyor; Playpen Sans fazla düzenli.
- Kaçınılanlar: Inter, Space Grotesk, Bricolage, Fraunces, Instrument Serif, Playfair, DM Sans, Poppins,
  Caveat; ayrıca son dönemde çok görülen Literata, Newsreader, Cormorant da aday yapılmadı.

*Besley'nin `METADATA.pb` telif satırı: "Copyright 2020 The Besley Project Authors
(https://github.com/indestructible-type)".

### 2.2 Türkçe kapsamı (doğrulandı)

fontTools ile `cmap` tablosundan okundu (2026-11-29): dört dosyada da `ç ğ ı İ ö ş ü Ç Ğ I Ö Ş Ü` ve
şapkalı `â î û Â Î Û` **eksiksiz**. Büyük harfe çevirme gerçek şekillendirmeyle sınandı: "istanbul ışık iğne
fiş" → "İSTANBUL IŞIK İĞNE FİŞ" (Ysabeau Office).

### 2.3 Compose'a aktarım (SahneYazi.kt'yi yazacak agent için)

- **[K]** `res/font/` adları: `besley.ttf`, `besley_italic.ttf`, `ysabeau_office.ttf`, `kalam.ttf`.
  Lisanslar `res/raw/`: `ofl_besley.txt`, `ofl_ysabeau_office.txt`, `ofl_kalam.txt`. Bricolage dosyası ve
  `ofl_bricolage_grotesque.txt` artık kullanılmıyorsa kaldırılır; lisans ekranı listesi (`LISANS_METINLERI`)
  güncellenir.
- **[K]** İkisinde de `opsz` ekseni yok; `SahneYazi.kt`'deki üç optik boy kovası (Baslik/Ara/Metin) kalkar.
  Her dosya için tek `FontFamily`, kullanılan her ağırlık için bir `Font(resId, weight = FontWeight(w),
  style, variationSettings = FontVariation.Settings(FontVariation.weight(w)))`.
  - `Besley`: 400, 600, 700, 800, 900 (Normal, `besley`) ve 400, 600, 700 (Italic, `besley_italic`).
  - `Ysabeau`: 430, 500, 550, 600, 650, 700.
  - `Kalam`: yalnız 400 Normal.
- **[K]** Bütün `TextStyle`'lara `localeList = LocaleList("tr")`; Türkçe `locl` ve büyük harf kuralları
  buna bağlı. Büyük harfe çevirmede `uppercase(Locale.forLanguageTag("tr"))`.
- **[K]** `fontSynthesis = FontSynthesis.None` (Kalam'ın kalını ya da italiği uydurulmasın; Besley Italic
  gerçek dosyadan gelsin).
- **[K] Rakam kuralı: rakamlar Ysabeau Office ile yazılır**, saat, süre, sayaç, mezura okuması dahil
  (`fontFeatureSettings = "tnum"` gerektiğinde). Besley yalnız sözcük taşır; afiş başlığında geçen tek tük
  sayı (ör. "7 gün") istisna, orada `tnum` kapalıdır. Gerekçe §2.4.
- Satır kırılımı: başlıklar `LineBreak.Heading`, anlatı `LineBreak.Paragraph`, `Hyphens.None`.

### 2.4 Bilinen kusur: Besley'de `tnum`

Besley'nin değişken dosyasında `tnum` açılınca **0 ve 1** ağırlık eksenini izlemeyen ince bir biçime düşüyor
(800'de "6.48**0**" ve "**1**0:00" ince görünüyor; gerçek şekillendirmeyle görüldü). Bu yüzden `mezuraOkuma`
dahil hiçbir yerde Besley + `tnum` kullanılmaz. Ysabeau Office'te `tnum` düzgün.

### 2.5 Ölçek

Boy sp, satır `em`. Ysabeau Office aynı boyda Bricolage'dan biraz hafif görünür; gövde ağırlığı 430'dur.
Besley Bricolage'dan geniştir; büyük başlıklar 1–2 sp küçültüldü ve harf aralığı −0.03'ten −0.012'ye
açıldı (Besley sıkıştırılınca serifler çarpışır).

**Kulis rolleri**

| Ad | Yazı tipi | Ağırlık | Boy | Satır | Harf aralığı | Nerede |
|---|---|---|---|---|---|---|
| `kulisGun` | Besley | 800 | 34 | 1.04 | −0.012 | Günün başlık cümlesi |
| `kulisBolum` | Besley | 700 | 22 | 1.15 | −0.005 | Bölüm başlıkları ("Plan ve gerçek") |
| `hikaye` | Besley | 400 | 17 | 1.55 | 0 | Günün hikâyesi; en çok 34 em genişlik |
| `hikayeVurgu` | Besley Italic | 600 | 17 | 1.55 | 0 | Hikâyede dokunulabilir değerler |
| `okumaSaat` | Ysabeau Office | 700 | 40 | 1.0 | −0.01 | Halka okuması "14:32" (`tnum`) |
| `okumaSatiri` | Ysabeau Office | 500 | 16 | 1.35 | 0 | Halka okumasının alt satırı |
| `kocanSayi` | Ysabeau Office | 700 | 30 | 1.0 | −0.01 | Koçandaki büyük sayı (`tnum`) |
| `kocanAd` | Ysabeau Office | 550 | 13 | 1.3 | 0.01 | Koçan etiketi |
| `satirAd` | Ysabeau Office | 600 | 16 | 1.3 | 0 | Kadro ve plan satırı adı |
| `deger` | Ysabeau Office | 600 | 15 | 1.3 | 0 | Satır sonundaki süre/saat (`tnum`) |
| `govde` | Ysabeau Office | 430 | 16 | 1.45 | 0 | Açıklamalar, durum metinleri |
| `kucuk` | Ysabeau Office | 500 | 13 | 1.35 | 0 | Halka saat etiketleri (12 sp), lejant, kaynak satırı |
| `elNotu` | Kalam | 400 | 19 | 1.25 | 0 | Kenar notu, içgörü kartı başlığı |
| `elNotuKucuk` | Kalam | 400 | 16 | 1.2 | 0 | Koçan farkı ("+40 dk"), gecikme notu |
| `damga` | Besley | 800 | 15 | 1.0 | 0.08 | Damga yazısı; Türkçe büyük harf (tek büyük harf yeri) |
| `afisUst` | Besley Italic | 400 | 16 | 1.2 | 0 | "Kulis Tiyatrosu sunar" |
| `afisBaslik` | Besley | 900 | 44 | 0.95 | −0.015 | Haftanın adı, ortalı |
| `afisRol` | Ysabeau Office | 600 | 15 | 1.35 | 0 | Afiş kadrosu (`tnum` sayılarla) |
| `dugme` | Ysabeau Office | 650 | 16 | 1.0 | 0 | Düğmeler |

**Sahne rollerinin yeni karşılığı** (`SahneYazi.kt`; boyutlar `SAHNE.md` §2.2 ile aynı, değişenler kalın):

| Stil | Yazı tipi, ağırlık | Boy / satır / harf aralığı |
|---|---|---|
| `ayBasligi` | Besley 800 | **50** / 0.92 / **−0.015** |
| `gunBasligi` | Besley 800 | **37** / 1.02 / **−0.012** |
| `ayrintiBasligi` | Besley 800 | **36** / 1.02 / **−0.012** |
| `yeniGiris` | Besley 700 | **29** / 1.3 / −0.01 |
| `levhaBuyuk` | Besley 700 | **27** / 1.02 / −0.01 |
| `takvimGun` | Besley 700 | **23** / 1.3 / −0.005 |
| `levhaGenis`, `levhaKare` | Besley 700 | 22, **20** / 1.05 / −0.005 |
| `kartBaslik` | Besley 700 | **18** / 1.15 / 0 |
| `dugmeBuyuk` | Ysabeau Office 700 | 18 |
| `gunNo` | Ysabeau Office 600 (bugün 800) | 18 (`tnum`) |
| `satirAd` | Ysabeau Office 600 | 17 |
| `govdeBuyuk` | Ysabeau Office 430 | 17 / 1.5 |
| `zaman` | Ysabeau Office 550 | 17 (`tnum`) |
| `govde` | Ysabeau Office 430 | 16 |
| `etiket` | Ysabeau Office 550 (600 / 650 kopyaları aynı) | 15 |
| `levhaAlt` | Ysabeau Office 550 | 14 (`tnum`) |
| `kucuk` | Ysabeau Office 500 | 13 |
| `mezuraOkuma` | **Ysabeau Office 700** | 46 / 1.0, `tnum` (Besley değil, §2.4) |

Kayıtlı ekran görüntülerinin hepsi değişir; yeniden kaydı bu işin parçasıdır.

## 3. Renk ve doku

### 3.1 Kulis belirteçleri

Kâğıt rengi gerçek taramadan gelir (§11, K7); aşağıdaki `kagit` değeri dokunun ortalaması ve doku
yüklenmeden önceki zemindir. Kremsi zemin + terrakota vurgu yapay zekâ tasarımlarının en bilinen kalıbıdır;
burada vurgu yoktur: renkleri kalemler taşır ve her biri bir anlam taşır (§1.1).

| Belirteç | Açık | Koyu | Görevi |
|---|---|---|---|
| `kagit` | `#ECE6D6` | `#1C1A16` | Kulis zemini (doku altında) |
| `kagitKart` | `#E2DAC6` | `#26231D` | Koçan, not kâğıdı, gün dökümü satır zemini |
| `murekkep` | `#23201B` | `#ECE4D2` | Ana yazı, biten iş noktası, adım çubukları |
| `kursun` | `#625C51` | `#A39B8A` | İkincil yazı, farklar, eksen etiketleri |
| `maviKalem` | `#2D4FA0` | `#93A9EE` | Plan işareti (halkada çentik, plan satırında çentik) |
| `kirmiziKalem` | `#B32638` | `#F08A96` | Plandan sapma çizgisi ve notu |
| `oluk` | `#DDD5C3` | `#2E2B24` | Halkanın boş izi (veri olmayan yer) |
| `uyku` | `#C9C1AE` | `#4A4538` | Tahmini uyku bandı (bilerek düşük karşıtlık, yazıyla etiketli) |

Koyu temada mürekkep kalem ışığı altında tebeşir rengine döner; gravürler ve kâğıt kartlar (not, koçan,
afiş) **açık kâğıt olarak kalır** ve `ColorMatrix` ile parlaklığı ×0.82'ye indirilir: karanlık kulisde
çalışma lambası altındaki kâğıt. Gravür negatife çevrilmez.

**Kontrast (WCAG, ölçüldü):** `murekkep`/`kagit` 13.03 (koyu 13.73); `kursun`/`kagit` 5.32, `kursun`/
`kagitKart` 4.76 (koyu 6.30 / 5.68); `maviKalem`/`kagit` 6.16 (koyu 7.57); `kirmiziKalem`/`kagit` 5.18,
`/kagitKart` 4.64 (koyu 7.26 / 6.55). Hepsi metin için ≥ 4.5.

### 3.2 Doku ve malzeme kuralları

- **Kâğıt zemini [K]**: K7 dokusu `ImageShader(TileMode.Repeated)` ile `drawBehind`'da döşenir. Koyu temada
  aynı doku gri tonlu, `BlendMode.Screen` ile %6 saydamlıkta `kagit` üstüne.
- **Kâğıt kart [K]**: köşe **4 dp** (Sahne levhasının 26 dp'sinden bilerek uzak), zemin `kagitKart` + K7
  dokusu %50, gölge: `shadow(elevation = 2.dp, ambientColor = spotColor = #3A2E1A @ %35)`. Bantlı notlarda
  −3°…+3° eğiklik (kayıt anahtarından türetilen sabit tohumla; her açılışta aynı).
- **Bant**: K9 görselleri; notun üst kenarının ortasına, 64×20 dp, −8°…+8°. Kodla çizilmez.
- **Damga**: K10 çerçeve görseli + `damga` yazısı; ikisi birlikte K10b mürekkep dokusuyla maskelenir
  (`BlendMode.DstIn`); renk `kirmiziKalem` %88; −8° eğik.
- **Yırtık kenar**: K16; Kulis kâğıdının kapak görseline bindiği üst kenar.
- **Kodla çizilenler yalnız veri ve arayüz**: halka, çubuklar, plan çizelgesi, çetele, odak halkaları,
  düğme çerçeveleri. Süs, doku, sahne, kapak her zaman görseldir.

### 3.3 Halka ve kadro kategorileri (doğrulandı)

Sabit sıra, döngüsüz **[K]**. Eşleme `ApplicationInfo.category` (API 26+) üzerinden:

| Sıra | Grup | Android kategorileri | Açık | Koyu |
|---|---|---|---|---|
| 1 | Sosyal ve mesaj | `SOCIAL` | `#7B3F94` | `#A97BD6` |
| 2 | İzle ve dinle | `VIDEO`, `AUDIO`, `GAME`, `IMAGE` | `#A86A00` | `#D08F22` |
| 3 | Oku ve üret | `PRODUCTIVITY`, `NEWS`, `MAPS` | `#008A70` | `#2FA88F` |
| 4 | Diğer | `UNDEFINED`, `ACCESSIBILITY`, bilinmeyen | `#857C6B` | `#857E70` |

`dataviz` doğrulayıcısıyla (`validate_palette.js`, `--pairs all`) üç renkli grup iki temada da geçti:
açıkta en kötü CVD ΔE 10.5, normal görüş ΔE 18.4, yüzeye karşı hepsi ≥ 3:1; koyuda 10.9 / 19.7, hepsi
≥ 3:1. "Diğer" nötrdür (açık 3.31:1, koyu 4.32:1). Mavi ve kırmızı kalem grup rengi değildir; başka
işaret biçimiyle (çentik, ince çizgi) ve başka halkada çizilir.

## 4. Giriş noktaları

Kulis bir sekme değil, katmandır: `Hedef.Kulis(gun: LocalDate? = null)` **[Ö]** (anahtar `kulis` /
`kulis@2026-11-24`). Alt çubuk dört öğede kalır.

| # | Nereden | Ne görünür | Davranış |
|---|---|---|---|
| G1 | **Perde → "Kulise geç"** | Perde indikten sonraki kapanış söylemi altında ikincil düğme, `dugme`, 48 dp, çerçevesiz, `kagit` renkli yazı | Perde kumaşı yerinde kalır, Kulis kâğıdı alttan kayar (§8.2 G-perde). Hikâyenin en doğal yolu. |
| G2 | **Bugün → kulis koçanı** | Bugün başında tarih satırının sağında küçük koçan: 104 × 40 dp görünür, dokunma alanı 48 dp; solda 24 dp **canlı mini halka** (yalnız ekran izi ve "şimdi" ucu), sağda "Kulis" (`etiket` 600). Zemini K11 delikli koçan kenarı + K7 kâğıt. | Dokununca Kulis (bugün). İzin yoksa mini halka boş oluk. |
| G3 | **Bugün'de yukarıdan aşağı çekme** | Liste en üstteyken aşağı çekilince ekranın üstünden yırtık kâğıt kenarı (K16) iner, üstünde Kalam "Bırak, kulise geç". | Eşik 96 dp; eşikte `GestureThresholdActivate` haptiği; bırakınca Kulis. Eşik altında bırakınca kâğıt `yayHizli` ile geri çekilir. Sahne dokunuşu 6 (§14). |
| G4 | Takvim → geçmiş gün başlığı | Seçili gün başlığının sağında "Kulis" metin düğmesi (yalnız verisi olan son 14 gün) | O günün Kulis'i. **[Ö]**, sonraya kalabilir. |

Geri hareketi Kulis'i kapatır ve açan yere döner; G2'de odak koçana döner.

## 5. Ekran ve bileşen dökümü

### 5.1 İskelet

Tek dikey kaydırma; günler arası yatay `HorizontalPager` (en sağda bugün, sola 13 gün geriye). Yan boşluk
**20 dp** (Sahne'nin 16'sı değil; defter kenar payı). Bölümler arası 40 dp; bölüm başlığı (`kulisBolum`)
altında 12 dp.

```
┌──────────────────────────────┐
│ [×]        Bugün        [≡]  │  üst çubuk 56 dp (yüzer, kapak üstünde)
│                              │
│   KAPAK GÖRSELİ (haftanın    │  300 dp, ContentScale.Crop, paralaks 0.5
│   gününe göre, §11 G1–G7)    │
│▒▒▒▒▒▒▒ yırtık kâğıt kenarı ▒▒│  kâğıt kapak üstüne 60 dp biner
│ Salı, 24 Kasım               │  §5.2 baş
│ Gün geç açıldı,              │
│ güçlü kapandı.               │
│ Telefona ilk 09:12'de…       │  §5.3 hikâye (+ kenar notu)
│        14:32                 │  §5.4 okuma (64 dp sabit)
│     ╭──────────────╮         │
│     │   ◯ halka    │         │  §5.4 halka 348 dp
│     ╰──────────────╯         │
│ ● Sosyal ● İzle ● Oku ● Diğer│  lejant
│ Gün dökümünü oku             │
│ Koçanlar 2×2                 │  §5.5
│ Plan ve gerçek               │  §5.6
│ Kadro                        │  §5.7
│ Suflörün notları             │  §5.8
│ Rekorlar ve seriler          │  §5.9
│ Haftanın afişi (kart)        │  §5.10
│ Kulisin kaynakları           │  §5.11
└──────────────────────────────┘
```

- **Üst çubuk**: solda 48 dp "Kapat" (Sahne'nin aşağı ok simgesi), ortada gün adı ("Bugün", "Dün", sonra
  "Pzt, 23 Kasım"; `etiket` 600), sağda 48 dp "Kaynaklar" (§5.11'e kaydırır). Zemin kapak üstündeyken
  saydam ve yazı `#FFFFFF` + 1 dp `#000 @ %40` gölge; kâğıt üst çubuğa değince zemin `kagit` olur
  (`solma` 240 ms) ve yazı `murekkep`. Durum çubuğu simgeleri buna göre açık/koyu.
- **Kapak**: 300 dp yükseklik + `statusBars`; görsel haftanın gününe göre (§11 G1–G7, odak noktaları
  çizelgede); kaydırmada `translationY = kaydirma × 0.5`. Koyu temada parlaklık ×0.85.
- **Kâğıt**: kapağın 240. dp'sinden başlar; üst kenarı K16 yırtık kenar (48 dp yükseklik, kâğıtla aynı
  renge boyanır). Kâğıdın içi 20 dp yan boşluklu.
- **Gün değişimi**: sayfa (bütün kâğıt) yatay kayar. Halkanın üstünde yatay sürükleme halkaya aittir
  (§7.2); sayfa yalnız halka dışında kayar.

### 5.2 Baş

- Tarih satırı: "Salı, 24 Kasım" (`etiket` 500, `kursun`); bugünse yanında hiçbir ek yok, geçmiş günde aynı.
- 6 dp altında **günün başlık cümlesi** (`kulisGun`, en çok 3 satır). Kural ve şablonlar §10.2.
- Bugün ve saat 19:00'dan önceyse başlığın altında `kursun` `govde`: "Gün sürüyor; defter akşama kadar
  yazılmaya devam ediyor."

### 5.3 Günün hikâyesi

- `hikaye` stilinde 2–4 cümlelik paragraf, 12 dp üst boşluk. Şablon ve ses §10.
- Paragraf içindeki **değerler** (saat, süre, sayı, iş adı) `hikayeVurgu` ile yazılır ve altları 1.5 dp
  `maviKalem` (planla ilgiliyse) ya da `kursun` çizgiyle çizilidir. Her biri ayrı dokunma hedefidir
  (`LinkAnnotation.Clickable`; dokunma alanı satır yüksekliği × en az 48 dp genişlik). Dokununca halka o
  dakikaya döner (§8.4) ve okuma o anı gösterir.
- **Kenar notu**: paragrafın sağ altında, paragraftan 8 dp aşağıda, sağa yaslı, `elNotu`, `kirmiziKalem`
  ya da `maviKalem`, −2° eğik; en çok bir tane. İçerik: günün en ilginç tek olgusu (§10.4). Yoksa yok.

### 5.4 Gün halkası

**Okuma alanı** (halkanın üstünde, sabit **64 dp**, ortalı):

- Boşta: `govde` `kursun`: "Halkada parmağını gezdir; gün geri sarılsın." (ilk 3 açılış; sonra yalnız
  `okumaSaat` "şimdi" saatini ve `okumaSatiri` "şimdi" bilgisini gösterir.)
- Sürüklerken: üstte `okumaSaat` "14:32", altında `okumaSatiri`: o dakikanın özeti (§10.5).

**Geometri** (tuval 348 × 348 dp, ortalı; merkezden yarıçaplar):

| Katman | Yarıçap (dp) | Kalınlık | Çizim |
|---|---|---|---|
| Merkez gravür | 0–80 | | Günün saatine göre gök gravürü (§11 K3–K6), daire kırpılmış; kâğıt kart çerçevesi 3 dp `kagitKart` |
| Uyku ve şarj | 94 | 6 | Tahmini uyku: `uyku` dolgu. Şarj: aynı izde 2 dp `kursun` çizgi, uykunun içinde de görünür |
| Ekran izi | 114 | 22 (103–125) | Boş: `oluk`. Ekran açık dilim: grup rengi (§3.3). Komşu dilimler arası 2 dp (yay) `kagit` boşluk |
| İş izi | 137 | | Biten iş: 9 dp `murekkep` daire. Plan: 2 × 12 dp radyal `maviKalem` çentik (131–143). Sapma: plan ile bitiş arası 2 dp `kirmiziKalem` yay (yalnız ≥ 10 dk) |
| Adım | 147 → en çok 159 | 3 | 24 saatlik çubuk; boy = saatin adımı / günün en yüksek saati × 12 dp; `murekkep` %70; uçlar yuvarlak |
| Saat etiketleri | 168 (merkez) | | Yalnız "00", "06", "12", "18"; `kucuk` 12 sp `kursun` |
| Şimdi ucu | 103–131 | 3 | `murekkep` radyal çizgi + dış ucunda 12 dp daire (tutamak) |

- Açı: 00:00 tepede, saat yönünde; `aci = dakika / 1440 × 360° − 90°`.
- Dilim kuralları **[K]**: 30 sn'den kısa ön plan oturumu atılır; aynı grubun 3 dk'dan kısa aralı
  oturumları birleşir; çizilen en küçük dilim 0.8° (~3 dk).
- Bugün için "şimdi"den sonrası boş oluk; geçmiş günde tutamak 23:59'da değil, son veri noktasındadır.
- **Lejant** (halkanın 12 dp altında, iki satır, sola yaslı): dört grup (10 dp daire + ad, `kucuk`), sonra
  ikinci satırda işaretler: "● biten iş", "| plan" (mavi çentik), "— gecikme" (kırmızı), "▬ tahmini uyku",
  "▮ adım", ve yalnız çalan medya kaynağında bilinmeyen aralık varsa "┄ medya bilinmiyor" (noktalı yay).
  Lejant öğeleri metindir; renk tek başına anlam taşımaz.
- Lejantın altında metin düğmesi **"Gün dökümünü oku"** (`dugme`, `murekkep`, altı çizili, 48 dp): alt
  sayfa açar; her satır bir blok: "09:12–09:40 Ekran açık, Sosyal ve mesaj, 28 dk", "11:05 İş bitti:
  {iş}, plan 11:00", "00:40–07:55 Tahmini uyku". Satır 52 dp, `kagitKart` zemin, saat `deger`.

### 5.5 Koçanlar

2 × 2 ızgara, 10 dp ara; her koçan (358 − 40 − 10) / 2 = **154 × 104 dp**. Sol kenarda K11 delikli koçan
kenarı (14 dp), zemin kâğıt kart. İçerik 12 dp iç boşluklu, alta yaslı:

| Koçan | Büyük sayı (`kocanSayi`) | Ad (`kocanAd`) | Fark (`elNotuKucuk`, `kursun`) |
|---|---|---|---|
| Ekran | "3 sa 12" (dk küçük: "sa"/"dk" 15 sp 600) | "ekran açık" | "haftalık ortalamadan 40 dk az" |
| Açılış | "46" | "kez açıldı" | "en uzun ara 2 sa 40 dk" |
| Adım | "6.480" | "adım" | "dünden 1.200 fazla" |
| İş | "5/7" | "iş bitti" | "2'si yarına kaldı" |

- Fark metni yargısızdır; renk her zaman `kursun`. Ok, artı/eksi işareti yok, sözcük var.
- Kaynak izni yoksa sayı yerine "—" ve ad altında `kucuk` "izin yok"; koçana dokununca §5.11'e gider.
- Uzun basınca koçan **döner** (§8.5) ve arka yüzde son 7 günün küçük çubukları (7 çubuk, 6 dp genişlik,
  bugün `murekkep`, öncekiler `kursun` %50) ile "7 günlük ortalama 3 sa 52 dk" görünür.

### 5.6 Plan ve gerçek

Yalnız saatli işler. Başlık "Plan ve gerçek", altında bir özet cümlesi (`hikaye` 17 sp, 400):
"Saatli 5 işin 3'ü planlanan saatin 15 dakika içinde bitti."

Satır (en az 64 dp, kâğıt üstünde düz; satırlar arası 1 dp `oluk` çizgi):

```
İş adı (satirAd)                         ┃ mini çizelge 150 dp ┃
plan 14:00, bitti 14:40 (kucuk, kursun)   |───────●     +40 dk (Kalam, kırmızı)
```

- **Mini çizelge** 150 × 24 dp: yatay ölçek planın −60 dk'sından +120 dk'sına. Plan: `maviKalem` 2 × 16 dp
  dikey çentik. Bitiş: 9 dp `murekkep` daire. Aradaki 2 dp çizgi: ≥ 10 dk geç ise `kirmiziKalem`, değilse
  `kursun`. Ölçek dışı bitişte daire kenarda yarım çizilir ve not metni taşır ("3 sa sonra").
- **Not**: çizelgenin sağında `elNotuKucuk`: "+40 dk" (kırmızı) / "tam vaktinde" (kurşun) / "20 dk erken"
  (mavi). Bitmemişse daire yok, not "açık" (kurşun).
- **Erteleme**: kayıt ertelendiyse adın altına `elNotuKucuk` `kirmiziKalem`: "Pazartesi ve çarşambadan
  taşındı" (en çok iki gün adı, fazlası "ve 2 gün daha"); önceki gün adları üstü çizili yazılmaz, sözle
  söylenir.
- Satıra dokununca halka plan dakikasına döner. Satır 6'dan fazlaysa ilk 5 ve "Hepsini göster (8)".
- Saatli iş yoksa bölüm yerine tek satır `govde` `kursun`: "Bugün saatli iş yoktu; plan ile gerçek
  karşılaştırılacak bir şey kalmadı."

### 5.7 Kadro

Günün en uzun 5 uygulaması. Başlık "Kadro"; özet `govde`: "Ekran 46 kez açıldı; ilk 09:12, son 23:05."

Satır 52 dp: solda 32 dp uygulama simgesi (`PackageManager`'dan; gerçek görsel), 12 dp; ad (`satirAd`,
tek satır "…"); altında 4 dp ara ile 6 dp yüksek çubuk (grup rengi, uç 3 dp yuvarlak, genişlik = süre /
en uzun × kalan genişlik); sağda `deger` "1 sa 05 dk".

- Satıra dokununca **halkada yalnız o uygulamanın dilimleri** tam renkte kalır, ötekiler %20'ye iner
  (`solma` 240 ms); okuma "{uygulama}: bugün 1 sa 05 dk, 9 oturum" olur. Aynı satıra ya da halka dışına
  dokununca geri döner. Seçili satır `kagitKart` zeminli.
- Telefon kullanımı izni yoksa bölüm yerine bantlı not (§6 izin yok).

### 5.8 Suflörün notları (içgörüler)

En çok 3 not; her biri bantlı kâğıt not: genişlik 100%, iç 16 dp, üstte bant (K9), eğiklik ±1.5°.

- Üst satır `elNotu` (Kalam): notun kendisi, ör. "Telefonu geç açtığın günlerde daha çok iş bitiyor."
- Altında **iki çubuklu karşılaştırma** (yalnız karşılaştırma notlarında): iki satır, her biri 20 dp:
  etiket (`kucuk`, 120 dp) + çubuk (8 dp yükseklik, `murekkep` ve `kursun` %60) + değer (`deger`). Ör.
  "Geç açılan günler 4,8 iş" / "Erken açılan günler 3,1 iş".
- En altta `kucuk` `kursun`: "18 güne bakarak. Bir ilişki, sebep değil."
- Not sağa kaydırılınca kâğıt uçar ve tost "Bu tür notu artık göstermeyeceğim. Geri al" (geri alınabilir).
- Kural ve şablon §10.3. Veri yetmiyorsa §6 öğreniyor.

### 5.9 Rekorlar ve seriler

- Yatay kaydırılan damga şeridi, 112 × 112 dp damgalar, 12 dp ara. Damga = K10 çerçeve + iki satır:
  üstte `damga` büyük harf ("REKOR" ya da "SERİ"), ortada `kocanSayi` 24 sp değer ("14.210"), altta
  `kucuk` 2 satır ("en çok adım", "12 Kasım").
- Her damganın altında 4 dp, `kucuk` `kursun` açıklama yok; açıklama TalkBack'te.
- Türler: en çok adım; en kısa ekran günü; en erken kapanan gün (son ekran); plan tutma serisi (gün sayısı,
  her gün saatli işlerin hepsi ±15 dk içinde); Perde serisi (üst üste gün kapatma); en çok biten iş.
- Bugün kırılan rekor **ilk görüşte damgalanır** (§8.6); sonraki açılışlarda durağan.
- Hiç rekor yoksa bölüm görünmez (boş bölüm başlığı gösterilmez).

### 5.10 Haftanın afişi

**Kart** (Kulis'te; pazartesi 00:00'dan pazar 19:00'a kadar en altta, pazar 19:00'dan pazartesi bitimine
kadar baş bölümünün hemen altında): kâğıt kart, 358 × 168 dp; solda 112 × 168 dp afiş küçük resmi (afişin
kendisi küçültülmüş), sağda `afisUst` "Bu haftanın oyunu", `kulisBolum` başlık ("Ertelenenlerin Dönüşü"),
`kucuk` "23–29 Kasım". Dokununca tam ekran afiş (§8.7 paylaşılan sınır).

**Tam ekran afiş** (zemin `murekkep` %92 perde; afiş ortada, 2:3, genişlik ekran − 32 dp; afiş kâğıdı K7 +
`kagitKart`; içerik ortalı, poster geleneği):

1. Üst 20 dp: `afisUst` "Kulis Tiyatrosu sunar"
2. 10 dp: `afisBaslik` haftanın adı (en çok 2 satır)
3. 14 dp: haftanın gravürü (§11 G1–G7, haftanın numarası mod 7), afiş genişliği × 0.56 yükseklik, kırpılmış,
   1 dp `murekkep` çerçeve
4. 14 dp: "Başrollerde" (`afisUst`), altında en çok 3 satır `afisRol`: haftanın en çok biten iş türleri ya
   da işleri ("Market alışverişi, 4 kez")
5. 10 dp: "Kadroda": en uzun 4 uygulama, ad + "6 sa 20 dk" (`tnum`)
6. 10 dp: "Bu hafta": 1–2 rekor ya da olgu ("En çok adım: perşembe, 14.210")
7. Altta: `kucuk` "23–29 Kasım"; sağ altta Kalam `elNotuKucuk` −4°: "7 gün, 31 iş".

- Kapat: sol üst 48 dp; aşağı çekince kapanır (Sahne §5.7 ile aynı).
- İlk hafta (7 günden az veri): afiş "İlk perde" adıyla, kadro olabildiğince doldurulmuş; hiç veri yoksa kart
  görünmez.

### 5.11 Kulisin kaynakları

Başlık "Kulisin kaynakları". Dört satır, her biri en az 72 dp, kâğıt kart:

| Kaynak | Solda gravür (56 dp, §11 K15) | Ad / açıklama (`satirAd` / `govde` `kursun`) | Sağda |
|---|---|---|---|
| Ajanda kayıtları | defter ve hokka | "Ajanda kayıtları" / "Planlanan saat, biten an, ertelemeler." | `kucuk` "her zaman açık" |
| Telefon kullanımı | cep saati | "Telefon kullanımı" / "Hangi uygulamada ne kadar kaldığın, ekranın açılıp kapanması." | Düğme "Ayarlardan izin ver" ya da anahtar |
| Adımlar | yürüyen adam / adımsayar | "Adımlar" / "Telefonun adım sayacı. Konum kullanılmaz." | Düğme "İzin ver" ya da anahtar |
| Şarj | pil (Leclanché ya da Volta pili) | "Şarj" / "Telefonu ne zaman şarja taktığın; uyku tahminine yardım eder." | Anahtar |

- Altında `kucuk` `kursun`: "Bunların hiçbiri telefondan çıkmaz; eşitlemeye ve asistana gitmez."
  **[?]** Motor sahibi bunu doğrulamadan metin yayına girmez (§15).
- En altta metin düğmesi "Kulis geçmişini sil" → onay penceresi: "Kulisin topladığı geçmiş silinsin mi?
  Ajanda kayıtların yerinde kalır." düğmeler "Sil" / "Vazgeç".
- Telefon kullanımı özel izindir (`PACKAGE_USAGE_STATS`): düğme `Settings.ACTION_USAGE_ACCESS_SETTINGS`
  açar; dönüşte (`ON_RESUME`) izin yeniden okunur; verildiyse satır "açık" olur ve halka §8.3 ile çizilir.
- Adım: `ACTIVITY_RECOGNITION` (API 29+) çalışma anı izni. Reddedilirse açıklama satırı: "İzin
  verilmedi. Ayarlardan açabilirsin." ve düğme "Ayarları aç".

## 6. Durumlar

| Durum | Ne zaman | Görünüm ve metin |
|---|---|---|
| Yükleniyor | Veri okunuyor | Kapak, kâğıt, baş anında; hikâye yerine 300 ms sonra hâlâ yoksa `govde` `kursun` "Defter açılıyor…"; halka boş oluklar. Dönen çark yok. |
| İzin yok | Yalnız ajanda kaynağı | Hikâye yalnız ajanda olaylarıyla (§10.1 "izinsiz" kolu). Halka: ekran izi `oluk`; halkanın alt yarısına bantlı not: Kalam "Telefon kullanımına izin verirsen bu halka dolar." + `dugme` "İzin ver" (§5.11'e götürür). Koçanlarda "—". Kadro yerine aynı not. |
| Öğreniyor | İçgörü için yeterli gün yok (§10.3), ya da ilk hafta | Suflörün notları yerine K2 gravürü (La Touche, suflör kutusu) 160 × 200 dp kâğıt kart, yanında `elNotu` "Suflör ezberliyor." ve `govde` "{kalanGun} gün daha izlerse ilk notlarını yazacak." Altında **çetele**: geçen her gün için bir kalem çizgisi (beşte bir çapraz), `murekkep`, 2 dp, uçları hafif titrek (sabit tohumlu ±1 dp). |
| Az veri | Günde < 30 dk ekran verisi ve < 2 ajanda olayı | Başlık: "Kulise bugün pek bir şey düşmedi." Hikâye tek cümle. Halka olduğu gibi. Koçanlar gerçek değer. |
| Dolu | Normal | §5 |
| Hata | Okuma başarısız ya da izin sonradan geri alındı | Kâğıt üstünde: `kulisBolum` "Kulis defteri okunamadı." `govde`: hata türüne göre "Telefon kullanım verisine ulaşılamadı. İzin kapatılmış olabilir." / "Kayıtlar okunurken bir sorun çıktı." Düğmeler: "Yeniden dene" (birincil: `murekkep` zemin, `kagit` yazı, 48 dp, tam yuvarlak değil 4 dp köşe), izin kaynaklıysa "Ayarları aç". Özür yok. |
| Geçmiş gün, veri silinmiş | Saklama süresi dışında | Pager o günü göstermez (yalnız verisi olan günler). |

## 7. Etkileşimler

### 7.1 Dokunma

- Hikâyedeki değer → halka o dakikaya (§8.4).
- Koçan dokunma → (izin yoksa) kaynaklar; uzun basma → çevir (§8.5).
- Plan satırı → halka plan dakikasına.
- Kadro satırı → uygulama vurgusu (§5.7).
- Afiş kartı → tam ekran afiş.
- Halka merkezine (gravür) dokunma → tutamak "şimdi"ye döner.
- **Gizli küçük sevinç**: halkada parmak 2 saniyeden kısa sürede tam tur atarsa bir kez (gün başına)
  Kalam tost: "Bir günü iki saniyede yaşadın." ve `Confirm` haptiği.

### 7.2 Halkayı sürükleme (geri sarma)

- Dokunma alanı: yarıçap 88–170 dp halkası (merkez gravür hariç). Bu alanda başlayan sürükleme halkaya
  aittir; `pointerInput` tüketir, pager kaymaz.
- Parmağın açısı → dakika (1 dk çözünürlük); tutamak parmağı **doğrudan** izler (animasyon yok).
- Gece yarısı sınırı: 23:59'dan 00:00'a geçmez; uçta durur ve `Reject` haptiği bir kez.
- Bugünde "şimdi"den ileri gidilmez; tutamak "şimdi"de durur.
- Bırakınca tutamak o dakikada **2.5 sn** kalır, sonra `oturma` yayıyla "şimdi"ye (geçmiş günde son veri
  noktasına) döner ve okuma boşta hâline geçer. Bu sürede yeniden dokunmak sayacı sıfırlar.

### 7.3 Dokunsal geri bildirim

Compose 1.11 `HapticFeedbackType` (yoksa `View.performHapticFeedback` karşılığı):

| An | Tür | Yedek (API < 30) |
|---|---|---|
| Halkada sürükleme başlar | `GestureThresholdActivate` | `VIRTUAL_KEY` |
| Her 15 dk sınırı | `SegmentFrequentTick` | `CLOCK_TICK` |
| Her tam saat | `SegmentTick` | `CLOCK_TICK` |
| Biten iş noktasının ±2 dk'sına girmek | `Confirm` | `CONTEXT_CLICK` |
| Gece yarısı ucu | `Reject` | `LONG_PRESS` |
| Sürükleme biter | `GestureEnd` | yok |
| Gün sayfası oturur | `SegmentTick` | `CLOCK_TICK` |
| Damga vurulur | `Confirm` | `CONTEXT_CLICK` |
| G3 eşiği | `GestureThresholdActivate` | `VIRTUAL_KEY` |

Kısıt: art arda iki tık arası en az 40 ms (hızlı sürüklemede taşma olmasın).

## 8. Hareket

### 8.1 Yeni belirteçler [Ö]

`SahneHareket`'e eklenir; hepsi `azalt` açıkken `snap()` ya da §9'daki karşılık.

| Ad | Değer | Nerede |
|---|---|---|
| `kagit` | `spring(dampingRatio = 0.82f, stiffness = 240f)` | Kulis kâğıdının girişi, gün sayfası |
| `notDusme` | `spring(dampingRatio = 0.55f, stiffness = 260f)` | Bantlı notların düşmesi |
| `damgaIn` | `tween(140, easing = CubicBezierEasing(0.4f, 0f, 1f, 1f))` | Damganın kâğıda inişi |
| `halkaCiz` | `tween(900, easing = YUMUSAK)` | Halka izlerinin süpürülmesi |
| `sayac` | `tween(700, easing = YUMUSAK)` | Koçan sayılarının sayması |
| `yazilis` | `tween(280, easing = YUMUSAK)`, satır başına 70 ms kademe | Hikâye satırlarının açılması |

### 8.2 Kulis'e giriş (tek düzenlenmiş an)

| t (ms) | Ne |
|---|---|
| 0 | Açan ekran: ölçek 1 → 0.94, karartma `#000` %0 → %35 (`kagit`). G1'de Perde kumaşı yerinde kalır. |
| 0 | Kulis katmanı: `translationY` ekran yüksekliği → 0, `rotationZ` −2° → 0°, pivot alt orta (`kagit`). Kapak görseli kâğıtla birlikte gelir. |
| 180 | Kapak görseli içinde `scale` 1.08 → 1.0 (`yumusak` 900). |
| 260 | Başlık cümlesi: saydamlık 0 → 1, `translationY` 8 → 0 dp (`yumusak` 360). |
| 320 | Hikâye: satır satır soldan sağa açılır (her satır `clipRect` genişliği 0 → %100, `yazilis`). Mürekkep "kuruyor": satır rengi `maviKalem` → `murekkep` (`solma` 600, satırın açılışı bitince). |
| 420 | Halka: izler 00:00'dan "şimdi"ye süpürülür (`halkaCiz`); süpürme bir iş noktasının açısını geçtiğinde nokta `scale` 0 → 1 (`yayHizli`). Adım çubukları süpürmeyle birlikte boyu 0 → değer. Bu sırada haptik yok. |
| 1320 | Tutamak "şimdi"de belirir (`scale` 0.6 → 1, `yayHizli`). |
| görünür olunca | Koçan sayıları 0 → değer (`sayac`), koçanlar arası 60 ms kademe; notlar §8.6. |

Kapanış: tersine değil, Sahne kapanışı gibi `kapanis` 380 ms ile aşağı kayar; açan ekran 0.94 → 1,
karartma kalkar.

Bir oturumda ikinci açılışta (10 dk içinde) halka süpürmesi ve yazılış atlanır; yalnız kâğıt girişi oynar.

### 8.3 İzin verilince halkanın dolması

Kaynaklar'dan dönünce ekran izi `halkaCiz` ile süpürülür; bantlı izin notu −12° dönüp `translationY`
+40 dp ve saydamlık → 0 (`yumusak` 360) ile düşer.

### 8.4 Hikâyeden/satırdan halkaya atlama

Tutamak hedef açıya kısa yoldan (gece yarısını geçmeden) `oturma` yayıyla döner; okuma `solma` 120 ms ile
değişir; varışta o dakikada bir iş varsa `Confirm`. Halka görünür değilse önce sayfa halkayı ortalayacak
şekilde `animateScrollTo` (`yumusak` 420), sonra dönüş.

### 8.5 Koçan çevirme

`rotationY` 0 → 180° (`oturma`), `cameraDistance = 12 × density`; 90°'yi geçince arka yüz çizilir. Tekrar
uzun basma ya da 4 sn sonra geri döner.

### 8.6 Notlar ve damgalar

- Not ilk kez görünür olunca: `translationY` −24 dp → 0, `rotationZ` (son açı ±4°) → son açı
  (`notDusme`); bant 80 ms sonra `scale` 1.2 → 1 (`yayHizli`). Notlar arası 120 ms kademe.
- Damga (yalnız bugün kırılan rekor, ilk görüş): `scale` 1.6 → 1.0 ve saydamlık 0 → 1 (`damgaIn`); temas
  anında `Confirm`; mürekkep maskesi `scale` 1.0 → 1.03 (`yumusak` 160) ile hafif yayılır; kâğıt kart
  (damganın altındaki) 1 dp aşağı iner ve `yayHizli` ile döner.

### 8.7 Afiş

Kart → tam ekran: Sahne §5.6'daki paylaşılan sınır geçişi (`sharedBounds`, `oturma`); perde zemini
`solma` 240. Afişin içi açıldıktan sonra yukarıdan aşağı satır kademesi 50 ms.

### 8.8 Gün değiştirme

Pager kaydırması parmağı izler; oturunca yeni sayfanın kâğıdı `rotationZ` ±1.2° → 0 (`kagit`) ve
`SegmentTick`. Yeni günün halkası süpürülmez, hemen tam çizilir (yalnız ilk girişte süpürme).

### 8.9 Döngüsel hareket

Kulis'te sürekli hareket **yok** **[K]**. Tek istisna: bugünkü sayfada "şimdi" tutamağı dakikada bir yer
değiştirir (`yumusak` 600). Pil ve sakinlik için.

## 9. "Hareketi azalt" açıkken

`LocalHareketAz` / `SahneHareket.azalt` (`SAHNE.md` §6).

| Hareket | Azaltılınca |
|---|---|
| 8.2 Giriş | Kulis doğrudan görünür; açan ekran ölçeklenmez; yalnız 150 ms solma. Yazılış, süpürme, sayma yok; her şey son hâlinde. |
| 8.3 İzin | Halka dolu belirir; not kalkar. |
| 8.4 Atlama | Tutamak anında hedefte; kaydırma anlık. Haptik kalır. |
| 8.5 Çevirme | Arka yüz 150 ms solmayla gelir (dönme yok). |
| 8.6 Not, damga | Son yerinde, son açısında belirir (eğiklik durağan biçimdir). Damga haptiği kalır. |
| 8.7 Afiş | Anlık açılır. |
| 8.8 Gün | Pager parmağı izler (doğrudan işlem); oturma dönmesi yok. |
| 7.2 Sürükleme | Değişmez (doğrudan işlem); bırakınca "şimdi"ye dönüş anlık. |
| G3 çekme | Parmağı izler; bırakınca anlık açılır. |

## 10. Metinler ve anlatı sesi

### 10.1 Ses

- Anlatıcı **suflördür**: ikinci tekil kişi ("dokundun", "kapattın"), sıcak, gözlemci, kısa cümleler.
- Yargı yok: "çok", "fazla", "boşa", "verimsiz", "bağımlı" yasak. Ekran süresi bir olgudur.
- Sebep iddiası yok: "çünkü", "bu yüzden", "sayesinde" yasak; "oldu", "görünüyor", "denk geldi" kullanılır.
- Ünlem en çok Kalam notunda ve günde bir tane.
- Gün sürüyorsa geçmiş zaman yerine "şimdilik" ve şimdiki zaman: "Gün şimdilik sakin gidiyor."
- Cümle sayısı: dolu gün 3–4, az veri 1, izinsiz 2–3.
- Sayılar: 1–9 yazıyla ("iki iş"), 10 ve üstü rakamla ("12 iş"); süreler insan diliyle (§10.7).

### 10.2 Günün başlık cümlesi

Günün ayırt edici özelliğine göre ilk tutan kural seçilir (yukarıdan aşağı). Değişkenler `{…}`.

| Koşul | Başlık |
|---|---|
| Saatli işlerin hepsi ±15 dk içinde ve ≥ 3 saatli iş | "Plan tuttu." |
| İlk dokunuş haftalık ortalamadan ≥ 60 dk geç ve biten iş ≥ ortalama | "Gün geç açıldı, güçlü kapandı." |
| Öğleden sonra biten iş ≥ sabahın 2 katı | "Sakin bir sabah, kalabalık bir öğleden sonra." |
| Adım haftalık ortalamanın ≥ 1.5 katı | "Yürüyerek geçen bir gün." |
| 11:00–16:00 arası ekran ≤ 15 dk | "Ekransız bir öğle." |
| Ertelenen iş ≥ 2 ve biten iş ≤ 1 | "Erteleme günüydü; olur böyle." |
| Biten iş = açık iş sayısı ve ≥ 3 | "Yarına bir şey kalmadı." |
| Hiç olay yok | "Kulise bugün pek bir şey düşmedi." |
| Hiçbiri | "{gunAdi} böyle geçti." |

### 10.3 Suflörün notları (içgörü kuralları)

Ortak eşik: en az **10 gün** veri; karşılaştırılan iki grubun her biri en az **4 gün**; fark en az %25 ve
mutlak en az 1 iş (ya da 20 dk). Tutmayan not gösterilmez. Gösterilenler günde bir döner (tarih tohumu).

| Tür | Şablon |
|---|---|
| İlk dokunuş ↔ biten iş | "Telefonu geç açtığın günlerde daha çok iş bitiyor." / "…erken açtığın günlerde…" |
| Verimli saat | "İşlerinin {oran} {basSaat}–{bitSaat} arasında bitiyor." (oran: "üçte biri", "yarısı") |
| Plan sapması | "Öğleden sonraki işler ortalama {dk} dakika kayıyor; sabahkiler vaktinde." |
| Adım ↔ akşam ekranı | "Yürüdüğün günlerde akşam ekranı {fark} daha kısa." |
| Erteleme türü | "En çok ertelenen tür {tur}: ortalama {kez} kez." (`tur` kaydın çizim anahtarının Türkçe adı) |
| Kapanış saati | "Perdeyi genelde {saat} civarı indiriyorsun." |

Alt satır her zaman: "{n} güne bakarak. Bir ilişki, sebep değil."

### 10.4 Kenar notu (Kalam, günde en çok bir)

Seçim sırası: bugün kırılan rekor > plan tuttu > en uzun ekransız ara ≥ 3 sa (uyku dışı) > yürüyüş.

- "rekor! {deger} {birim}"
- "plan tuttu, hem de saatiyle"
- "{sure} ekransız; iyi gelmiş olmalı" → **yasak** (yargı). Doğrusu: "{basSaat}–{bitSaat} arası telefon
  hiç açılmadı"
- "{adim} adım, haftanın en çoğu"
- "{is} sonunda bitti ({kez}. ertelemeden sonra)"

### 10.5 Halka okuması (`okumaSatiri`)

| O dakika | Metin |
|---|---|
| Ekran açık, uygulama biliniyor | "Ekran açık: {uygulama}" |
| Ekran açık, uygulama yok (API 26–27 boşlukları) | "Ekran açık" |
| Ekran kapalı | "Ekran kapalı, {sure}dır" ("40 dakikadır") |
| Tahmini uyku içinde | "Büyük olasılıkla uyuyordun" |
| Şarjda (ek) | " · şarjda" yerine ikinci satır: "Şarjdaydı" |
| İş noktasının ±2 dk'sı | "{is} bitti" (+ planlıysa " (plan {saat})") |
| Bugün, şimdi | "Şimdi" + o anki durum |

### 10.6 Günün hikâyesi: şablonlar

Hikâye dört yuvadan kurulur; her yuvadan koşulu tutan ilk kalıp alınır, kalıplar arası seçim gün tarihinden
türetilen tohumla (aynı gün hep aynı metin). Değişkenler: `{ilk}` ilk dokunuş saati, `{son}` son ekran,
`{bitti}` biten iş, `{toplam}` günün işleri, `{enUzunBlok}` en uzun ekran bloğunun aralığı, `{enUzunGrup}`
o bloğun grubu (küçük harf: "sosyal ve mesaj"), `{adim}`, `{yuruyusAraligi}`, `{ekran}` toplam ekran,
`{ertelenen}`, `{gunBolumu}`.

**1. Açılış (ilk dokunuş)**
- "Telefona ilk {ilk}{DE} dokundun." → "Telefona ilk 09:12'de dokundun."
- "Gün {ilk}{DE} başladı; önce {ilkGrup} geldi."
- izinsiz: "Ajandaya ilk {ilk}{DE} uğradın." (ilk ajanda olayı)

**2. İşler**
- "{gunBolumu} kadar {bitti} iş bitti." → "Öğleye kadar iki iş bitti."
- "{toplam} işin {bitti}{I} kapandı." → "Yedi işin beşi kapandı."
- "Planlı işlerin hepsi vaktinde bitti."
- "{ertelenen} iş yarına kaydı; acelesi yok."

**3. Dönüm (günün en belirgin olayı)**
- "{enUzunBlok} arası ekran uzun açık kaldı, çoğu {enUzunGrup}."
- "Akşamüstü yürüyüşü {adim} adımla günü toparladı."
- "{basSaat}–{bitSaat} arası telefon hiç açılmadı."

**4. Kapanış**
- Gün bitti: "Işıklar {son}{DE} söndü." / "Perde {perde}{DE} indi."
- Gün sürüyor: "Gün şimdilik {durum} gidiyor." (`durum`: "sakin", "dolu", "dengeli")
- Uyku tahmini varsa en sona, ayrı cümle: "Uyku, tahminen {uykuBas}–{uykuBit}."

Örnek (dolu, kapanmış gün; uydurma):

> Telefona ilk *09:12*'de dokundun. Öğleye kadar *iki iş* bitti. *14:05–15:40* arası ekran uzun açık kaldı,
> çoğu sosyal ve mesaj. Akşamüstü yürüyüşü *4.210 adımla* günü toparladı. Işıklar *23:10*'da söndü.

Örnek (izinsiz): "Ajandaya ilk *08:40*'ta uğradın. Yedi işin *beşi* kapandı; *Kargo teslimi* planından
*40 dakika* sonra bitti. Perde *22:15*'te indi."

Örnek (az veri): "Kulise bugün pek bir şey düşmedi; yalnız *bir iş* bitti."

### 10.7 Türkçe ek ve sayı yardımcıları [K]

Rakamdan sonraki ek, sayının **okunuşunun son sözcüğüne** göre seçilir (kesme işaretiyle). Saatte dakika 00
ise saatin okunuşu esas alınır; 00:00 yazılmaz, "gece yarısı" yazılır.

| Son sözcük | Bulunma `{DE}` | Yönelme `{E}` | Belirtme `{I}` |
|---|---|---|---|
| bir (1) | 'de | 'e | 'i |
| iki (2) | 'de | 'ye | 'yi |
| üç (3), dört (4) | 'te | 'e | 'ü |
| beş (5) | 'te | 'e | 'i |
| altı (6) | 'da | 'ya | 'yı |
| yedi (7), yirmi (20), elli (50) | 'de | 'ye | 'yi |
| sekiz (8), seksen (80) | 'de | 'e | 'i |
| dokuz (9), on (10), otuz (30), doksan (90) | 'da | 'a | 'u |
| kırk (40) | 'ta | 'a | 'ı |
| altmış (60), yetmiş (70) | 'ta / 'te | 'a / 'e | 'ı / 'i |
| yüz (100) | 'de | 'e | 'ü |
| bin (1000) | 'de | 'e | 'i |
| sıfır (0) | 'da | 'a | 'ı |

Örnekler: 09:12'de, 10:00'da, 13:30'da, 08:40'ta, 22:15'te, 6.480'i, "beşi" (yazıyla sayıda iyelik:
bir → biri, iki → ikisi, üç → üçü, dört → dördü, beş → beşi, altı → altısı, yedi → yedisi, sekiz → sekizi,
dokuz → dokuzu).

**Süre insan diliyle**: < 60 dk "{dk} dakika"; 60–74 "bir saat kadar"; 75–104 "bir buçuk saate yakın"
(90 ±15); sonra "{s} saat" (kalan < 15), "{s} buçuk saat" (kalan 15–44), "{s+1} saate yakın" (kalan ≥ 45).
Koçan ve satırlarda kesin biçim: "3 sa 12 dk", "45 dk".

Bin ayırıcı nokta (6.480), ondalık virgül (4,8). `Locale.forLanguageTag("tr")` ile biçimlenir.

### 10.8 Haftanın adı

| Koşul (haftalık) | Ad | Afiş alt satırı |
|---|---|---|
| Önceki haftalarda ertelenmiş ≥ 3 iş bu hafta bitti | "Ertelenenlerin Dönüşü" | "Bekleyenler sonunda sahneye çıktı." |
| Plan tutma ≥ %80 | "Dakik Kumpanya" | "Perde her gün vaktinde açıldı." |
| Adım ortalaması 4 haftalık ortalamanın ≥ 1.3 katı | "Yedi Günlük Yürüyüş" | |
| İlk dokunuş ortalaması 4 haftalık ortalamadan ≥ 45 dk geç | "Sessiz Sabahlar" | |
| Son ekran ortalaması ≥ 00:30 | "Gece Kuşunun Haftası" | |
| Tarihsizlerden ≥ 4 iş bitti | "Büyük Temizlik" | |
| Biten iş 4 haftalık ortalamanın ≤ 0.6 katı | "Sakin Sezon" | "Her sezon gürültülü olmaz." |
| İlk hafta | "İlk Perde" | "Kulis seni tanımaya başladı." |
| Hiçbiri | "{ayAdi}'ın {n}. Haftası" ("Kasım'ın 4. Haftası") | |

### 10.9 Arayüz metinleri (tam liste)

Kulis, Kapat, Kaynaklar, Bugün, Dün, Gün dökümünü oku, Gün dökümü, Plan ve gerçek, Kadro, Suflörün
notları, Rekorlar ve seriler, Haftanın afişi, Bu haftanın oyunu, Kulis Tiyatrosu sunar, Başrollerde,
Kadroda, Bu hafta, Kulisin kaynakları, Ajanda kayıtları, Telefon kullanımı, Adımlar, Şarj, her zaman açık,
Ayarlardan izin ver, İzin ver, Ayarları aç, Yeniden dene, Kulis geçmişini sil, Sil, Vazgeç, Hepsini göster
({n}), Kulise geç, Bırak, kulise geç, Halkada parmağını gezdir; gün geri sarılsın., Defter açılıyor…,
Suflör ezberliyor., izin yok, Bu tür notu artık göstermeyeceğim., Geri al.

## 11. Görsel çekim listesi

Kurallar **[K]**:
- Yalnız kamu malı / CC0 (öncelik: Art Institute of Chicago, Met Open Access, Smithsonian Open Access,
  Rijksmuseum, NYPL kamu malı, Wikimedia Commons kamu malı, Openverse CC0). CC BY yalnız açık atıfla ve
  ancak kamu malı yoksa. rawpixel "CC0" öğelerinde lisans açılış sayfasından ayrıca doğrulanır; müze kaynağı
  varsa o tercih edilir.
- Biçim: WebP, `res/drawable-nodpi/`, adlar `kulis_*`. Gri tonlu gravürler **tek kanallı gri** kaydedilir
  (renk uygulamada `ColorMatrix` ile verilir; tek dosya iki temaya yeter). Saydamlık gerekenler kayıpsız
  saydamlıklı WebP (alfa), renk kanalı kayıplı.
- İşleme Pillow ile: `save(..., "WEBP", quality=q, method=6)`. Kırpma odakları aşağıda; "ton" = gri tonlu
  görselde siyah nokta / beyaz nokta seviye ayarı.
- AIC indirme: `https://www.artic.edu/iiif/2/{image_id}/full/1686,/0/default.jpg` (başlık
  `AIC-User-Agent: ajanda-tasarim`); yoksa 843 genişlik. Her görselin künyesi (eser adı, sanatçı, tarih,
  kurum, nesne no, lisans, adres) `LISANSLAR.md`'ye yazılır.
- **Bütçe: toplam ≤ 2,0 MB** (izin verilen 3 MB'ın altında); her satırda hedef bayt.

| No | Dosya | Rol | Kaynak (bulundu, kamu malı doğrulandı) ya da arama | En-boy, piksel | İşleme | Hedef |
|---|---|---|---|---|---|---|
| G1 | `kulis_kapak_1` | Kapak (Pzt) ve afiş | AIC **18951** Degas, *Yellow Dancers (In the Wings)*, 1874–76; image_id `8fe022ba-e358-5cda-aa70-d96edd0b4f20` | 4:5, 1200×1500 | Renkli; doygunluk −%15; odak (0.55, 0.45) | 180 KB |
| G2 | `kulis_kapak_2` | Kapak (Sal) ve afiş | AIC **3105** Degas, *On Stage III*, 1876–77, yumuşak zemin gravür; `0bf5ada1-bd5e-6cf7-dd46-ef7667ca4c9c` | 4:5, 1200×1500 (yatay eserden orta kırpım) | Gri; ton 18/238; kâğıt kenarı kırpılır; odak (0.45, 0.5) | 170 KB |
| G3 | `kulis_kapak_3` | Kapak (Çar) ve afiş | AIC **211879** Degas, *On Stage I*, 1876; `135a967f-57e4-513c-9617-2ffb011bb2b4` | 4:5, 1200×1500 | Gri; ton 15/240; odak (0.6, 0.55) | 170 KB |
| G4 | `kulis_kapak_4` | Kapak (Per) ve afiş | AIC **88989** Cassatt, *In the Opera Box, No. 3*, 1880; `40927708-ae7a-6f4b-0a5e-ba332c266a0e` | 4:5, 1200×1500 (yalnız baskı alanı, paspartu dışarıda) | Gri; ton 20/235; odak (0.5, 0.4) | 160 KB |
| G5 | `kulis_kapak_5` | Kapak (Cum) ve afiş | AIC **191507** Degas, *Café-Concert (The Spectators)*, 1876/77; `caafc4a1-9ed1-bd13-7168-5fd2d258c3aa` | 4:5, 1200×1500 (sağ yarı, sahneye bakan seyirciler) | Renkli; doygunluk −%10; odak (0.7, 0.5) | 180 KB |
| G6 | `kulis_kapak_6` | Kapak (Cmt) ve afiş | AIC **18161** Toulouse-Lautrec, *At the Concert*, 1896, renkli taşbaskı; `21568f14-d853-b9fb-e005-27e3cb4d62a5` | 4:5, 1200×1500 | Renkli; **yalnız figürler kırpılır, afişin yazıları (üst başlık, alt satırlar) dışarıda kalır**; odak (0.5, 0.45) | 180 KB |
| G7 | `kulis_kapak_7` | Kapak (Paz) ve afiş | AIC **6174** Toulouse-Lautrec, *Taking a Bow* (Yvette Guilbert, 8. levha), 1898; `41ae687d-b69c-6ffd-b9b2-7e611b4f8381` | 4:5, 1200×1500 (yalnız baskı alanı) | Gri; ton 30/230 (soluk taşbaskı, karşıtlık artırılır); odak (0.5, 0.4) | 150 KB |
| K2 | `kulis_sufler` | Öğreniyor durumu | AIC **46251** Gaston La Touche, *Plate from l'Assommoir (singer onstage with prompter)*, 1878; `1d3593b2-9790-fe62-5e52-4429682d2d1c` | 4:5, 720×900 | Gri; suflör kutusu ve şarkıcı kırpılır (alt %70); ton 20/235 | 80 KB |
| K3 | `kulis_gok_sabah` | Halka merkezi 05–11 | AIC **43259** *Sunrise*, 1850, gravür; `c9fa40c5-b0b4-37d0-2848-7b5fc9d3076e` | 1:1, 600×600 | Gri; ufuk ortada kare kırpım; ton 15/240 | 45 KB |
| K4 | `kulis_gok_ogle` | Halka merkezi 11–16 | AIC **49843** Jacques Adrien Lavieille, *Noon*, 1860, ahşap gravür; `d020791c-0e62-d9cb-a8b4-b30a14b7b371` | 1:1, 600×600 | Gri; uyuyan figür merkezde; ton 10/240 | 45 KB |
| K5 | `kulis_gok_aksam` | Halka merkezi 16–22 | AIC **5187** *Setting Sun*, 1879, akuatint; `01bf92a8-b1b8-248b-b0f4-0d9f2f7a653b` | 1:1, 600×600 | Gri; yalnız baskı alanı; ton 25/230 | 45 KB |
| K6 | `kulis_gok_gece` | Halka merkezi 22–05 | AIC **139288** Whistler, *Nocturne*, 1878, litotint; `0c025221-1687-3a83-c0ba-018d05f37b27` | 1:1, 600×600 | Gri; yalnız baskı alanı; ton 40/200 (çok soluk, karşıtlık artırılır) | 40 KB |
| K7 | `kulis_kagit` | Kâğıt dokusu (zemin, kart) | Openverse CC0: rawpixel 5913072 "Free old paper texture" ya da Commons "blank endpaper scan" / "laid paper texture" (kamu malı kitap taraması) | 1:1, 512×512, **döşenebilir** | Renkli; ofset + iz rötuşu ile dikişsiz; ortalama renk `#ECE6D6`'ya çekilir; leke ve yazı yok | 70 KB |
| K8 | `kulis_gren` | Sahne zemin greni (§14.2) | K7'den türetilir | 1:1, 256×256 döşenebilir | Gri; yüksek geçiren süzgeç, ortalama %50 gri | 20 KB |
| K9 | `kulis_bant_1..3` | Bant parçaları | Openverse/WordPress Photo Directory CC0 "masking tape strip", "paper tape torn" | yaklaşık 360×110 | Alfa; yırtık uçlar korunur; hafif yarı saydam (%85) | 3 × 17 KB |
| K10 | `kulis_damga_cerceve` | Damga çerçevesi | Openverse CC0 / Commons kamu malı "round rubber stamp impression", "postmark ring" (yazısız kısım) | 1:1, 400×400 | Alfa; yalnız çift halka; iç temizlenir | 30 KB |
| K10b | `kulis_murekkep` | Damga mürekkep maskesi | Openverse CC0 "ink stamp texture", "rubber stamp ink pad print" | 1:1, 512×512 döşenebilir | Gri; beyaz = mürekkep yok | 50 KB |
| K11 | `kulis_kocan_kenar` | Koçan delikli kenarı | Rijksmuseum kamu malı "toegangsbewijs" / Commons "theatre ticket 19th century" taramasından **yalnız delikli kenar** | 64×600 dikey şerit | Alfa; delikler saydam; dikey döşenebilir | 10 KB |
| K13 | `kulis_kadife` | Perde yan kumaşı (§14.3) | Openverse CC0: rawpixel 6038875 "Red curtain"; yedek Commons kamu malı "theatre curtain velvet" | 540×1600 (sol yarı; sağ aynalanır) | Renkli; kıvrımlar dikey; alt kenar doğal | 130 KB |
| K15 | `kulis_kaynak_defter`, `_saat`, `_adim`, `_pil` | Kaynak satırı gravürleri | Commons kamu malı 19. yy ansiklopedi gravürleri (Meyers Konversations-Lexikon, Nordisk familjebok, Brockhaus): "Tintenfass Feder" / "inkwell quill engraving"; "Taschenuhr" / "pocket watch engraving"; "pedometer antique engraving" ya da yürüyen adam figürü; "Leclanché element" / "Voltaic pile engraving". Yedek: Smithsonian Open Access CC0 nesne fotoğrafı (gri tona çevrilir) | 1:1, 400×400 | Gri; nesne ortada, zemin beyaz; ton 10/245 | 4 × 30 KB |
| K16 | `kulis_yirtik` | Yırtık kâğıt kenarı | Openverse CC0 "torn paper edge" (beyaz kâğıt, düz zemin) | 1080×64 yatay döşenebilir | Alfa; yalnız kenar şekli; uygulamada `kagit` ile boyanır | 20 KB |

**Toplam tahmin**: G1–G7 1.190 KB + K2 80 + K3–K6 175 + K7 70 + K8 20 + K9 51 + K10 30 + K10b 50 + K11 10 +
K13 130 + K15 120 + K16 20 = **~1.950 KB** (21 satır, 26 dosya). Bütçe aşılırsa önce G1–G7'nin
kalitesi 70'ten 62'ye iner.

**Kapak sırası**: haftanın günü (Pzt = G1 … Paz = G7). **Afiş görseli**: ISO hafta numarası mod 7 + 1.
**Yedek**: AIC **126020** Bartolozzi, *Ticket for the Benefit of M. Gardini*, 1780 (`9d051d6a-39ba-70a5-3628-ac70e139b5dc`);
bir G görseli düşerse yerine.

**Kullanım**: gri görseller `ColorMatrix` ile ikili tona çevrilir: siyah → `murekkep` (açık tema değeri),
beyaz → `kagitKart`; koyu temada aynı eşleme + parlaklık ×0.82 (§3.1). Bellek: `painterResource` görseli
tam çözer; G1–G7 ekranda tek tek gösterildiği için sorun değil, ama pager'da komşu sayfalar aynı kapağı
kullandığından (aynı gün değilse farklı) en çok 3 kapak bellekte tutulur.

## 12. Erişilebilirlik

- **Odak sırası**: Kapat → gün adı (pager durumu: "Bugün, 14 günden 14.") → başlık → hikâye (paragraf tek
  düğüm; değerler bağlantı olarak ayrı odaklanır) → halka → lejant → Gün dökümü → koçanlar → bölümler.
- **Halka**: tek odak düğümü, `contentDescription` "Gün halkası", `stateDescription` o anki okuma ("14:32,
  ekran açık, okuma uygulaması"). Kaydırıcı gibi davranır: `setProgress` eylemi (dakika), ses tuşlarıyla
  ±15 dk; `customActions`: "Bir saat geri", "Bir saat ileri", "Şimdiye dön", "Gün dökümünü oku".
  Özet: "Bugün ekran 3 saat 12 dakika açık; 5 iş bitti; tahmini uyku 00:40–07:55."
- **Gün dökümü** halkanın tam metin karşılığıdır; her satır tek düğüm.
- **Koçan**: "Ekran açık, 3 saat 12 dakika. Haftalık ortalamadan 40 dakika az." Uzun basma özel eylem:
  "Son yedi günü göster".
- **Plan satırı**: "Kargo teslimi. Plan 14:00, bitti 14:40, 40 dakika geç. Pazartesiden taşındı."
- **Kadro satırı**: "{uygulama}, 1 saat 5 dakika, 9 oturum." Seçili durum `selected`.
- **Not**: Kalam metni olduğu gibi okunur + "18 güne bakarak". Kaydırarak kaldırmanın karşılığı özel
  eylem "Bu tür notu gizle".
- **Damga**: "Rekor: en çok adım, 14.210, 12 Kasım."
- **Gravürler**: dekoratif (`contentDescription = null`); yalnız K2 (öğreniyor) anlam taşır: "Gravür:
  suflör kutusundan sahneye bakan suflör."
- **Renk tek başına anlam taşımaz**: plan = çentik + "plan" sözü; sapma = kırmızı çizgi + "+40 dk" yazısı;
  gruplar = lejant + kadro adı.
- **Büyük yazı**: ölçek ≥ 1.3'te koçanlar tek sütun (358 × en az 96 dp); ölçek ≥ 1.5'te halka 300 dp'ye
  iner ve saat etiketleri kalkar (lejant ve okuma kalır); hikâye satır aralığı korunur.
- **Dokunma hedefleri**: hepsi ≥ 48 dp; hikâye bağlantıları en az 48 × 48 dp dokunma alanı (görünür alanı
  küçük olsa da).
- **Hareketi azalt**: §9. **Koyu/açık tema**: §3.1; ekran görüntüsü testleri iki tema için.
- **Kontrast**: §3.1 ve §3.3'te ölçüldü.

## 13. Uygulama sırası

Bağımsız yazılabilenler aynı anda verilebilir.

| Sıra | Parça | Bağımlılık | Bağımsız mı |
|---|---|---|---|
| 1 | **Yazı tipleri**: `res/font`, `res/raw` lisansları, `SahneYazi.kt` (§2.3, §2.5), ekran görüntülerinin yeniden kaydı | yok | evet; ilk iş |
| 2 | **Görsel indirme ve işleme** (§11), `LISANSLAR.md` künyeleri | yok | evet |
| 3 | **Arayüz modeli** `KulisGunu` (aşağıda) ve sahte veri üreteci | motorla sözleşme | evet (sahte veriyle) |
| 4 | **Türkçe metin motoru**: ek yardımcısı (§10.7), başlık (§10.2), hikâye (§10.6), not (§10.3–10.4), hafta adı (§10.8). Saf Kotlin, birim testli | 3 | evet |
| 5 | **Gün halkası**: çizim, sürükleme, haptik, okuma, Gün dökümü, TalkBack | 3 | evet |
| 6 | **Kulis iskeleti**: `Hedef.Kulis`, kapak, kâğıt, pager, giriş/kapanış hareketi, Kulis renkleri | 1, 2 | 5 ile koşut |
| 7 | Koçanlar, Plan ve gerçek, Kadro | 3, 6 | birbirinden bağımsız |
| 8 | Suflörün notları, Rekorlar, damga | 2, 4, 6 | |
| 9 | Haftanın afişi (kart + tam ekran) | 2, 4, 6 | |
| 10 | Kulisin kaynakları ve izin akışı | motorun izin API'si | |
| 11 | Giriş noktaları G1, G2 (G3 Sahne dokunuşu 6 ile) | 6 | |
| 12 | Sahne dokunuşları (§14) | 1, 2 | her biri ayrı |
| 13 | Ekran görüntüsü testleri: her durum (§6) × açık/koyu × büyük yazı × azaltılmış | hepsi | |

**Önerilen arayüz modeli [Ö]** (motor `dev.eren.ajanda.gozlem` sahibiyle uzlaşılır; arayüz motor
sınıflarına doğrudan bağlanmaz, bir eşleyici üzerinden bu modeli alır):

```
KulisGunu(tarih, durum: Yukleniyor|IzinYok|Ogreniyor(kalanGun, gecenGun)|AzVeri|Dolu|Hata(tur),
          kapanmis: Boolean, kaynaklar: Kaynaklar(kullanim, adim, sarj: Izin),
          halka: Halka(ekran: List<Dilim(basDk, bitDk, grup, paket?)>, uyku: Aralik?, sarj: List<Aralik>,
                       isler: List<IsIzi(kimlik, baslik, planDk?, bitisDk?)>, adimSaatlik: IntArray(24)?),
          kocanlar: Kocanlar(ekranDk?, acilis?, adim?, biten, toplam, farklar...),
          plan: List<PlanSatiri(kimlik, baslik, planDk, bitisDk?, ertelemeGunleri: List<LocalDate>)>,
          kadro: List<KadroSatiri(paket, etiket, grup, dk, oturum)>,
          notlar: List<Not(tur, metin, karsilastirma?, gunSayisi)>,
          rekorlar: List<Rekor(tur, deger, tarih, bugunKirildi)>,
          ilkDokunusDk?, sonEkranDk?, perdeDk?)
```

Hesaplar (içgörü eşikleri, rekorlar, hikâye seçimi) saf fonksiyon olur; saat dışarıdan gelir
(`SahneSaati.kt`).

## 14. Sahne için altı dokunuş

Az kod, çok etki; yoğunluk düşük kalır. Her birinin yeri ve bedeli:

| # | Dokunuş | Dokunulacak yer | Bedel |
|---|---|---|---|
| 1 | **Yazı takımı**: Besley başlık, Ysabeau Office arayüz ve rakam (§2). Uygulamanın "yapay" hissinin en büyük tek kaynağı yazıydı. | `tema/SahneYazi.kt`, `res/font`, `res/raw`, lisans ekranı listesi | Küçük kod; bütün kayıtlı ekran görüntüleri yeniden kaydedilir |
| 2 | **Kâğıt greni**: Bugün, Takvim ve Tarihsizler zemininde K8 greni, açıkta `BlendMode.Multiply` %4, koyuda `Screen` %5. Levhalar gren almaz (galeri duvarı nötr kalır, yalnız duvar "dokunur"). | Sahne kök kabı (`SahneTema` ya da ekran iskeleti) tek `drawBehind` | Bir değiştirici + 20 KB |
| 3 | **Perde'de gerçek malzeme**: vektör kadife yerine K13 fotoğrafı (sol yarı, sağ aynalanmış); gece gökyüzü ve spot konisi yerine o haftanın gravürü (§11, G2 ya da G3 gibi gri olanlar) `murekkep`'e çekilmiş ikili ton ve üstte %55 karartma. Selam veren levhalar aynı kalır. | `perde/PerdeCizimleri.kt` (fon ve kumaş çizimi), `perde/GunPerdesi.kt` (yerleşim) | Orta; perde açılış/iniş hareketi aynı kalır, yalnız boya değişir |
| 4 | **El yazısı ve etiket temizliği**: Bitenler hap'ında üstü çizili adın yanına Kalam `elNotuKucuk` bitiş saati ("14:28"); Perde Kadro'sunda noktalı çizgi yerine Kalam saat. Spot'un harf aralıklı büyük harf "SPOT" etiketi kalkar, yerine Kalam "spot sende" (−3°). | `bilesen/Satirlar.kt` (biten hap), `perde/GunPerdesi.kt` (kadro satırı), `spot/SpotSahnesi.kt` (etiket) | Küçük; üç metin bileşeni |
| 5 | **Boş günde gravür**: Bugün boşken ve "Bugünlük bu kadar." durumunda vektör yerine G3 (*On Stage I*) kâğıt kartta, 4 dp köşe, −1.5°, altında Besley "Sahne bugün senin." | `ekranlar/BugunDurum.kt` | Küçük; görsel G3 ile paylaşılır |
| 6 | **Çek, kulise geç** (G3): Bugün en üstteyken aşağı çekince yırtık kâğıt kenarı iner (§4); ayrıca Perde'ye "Kulise geç" (G1) ve tarih satırına kulis koçanı (G2). | `ekranlar/BugunVitrini.kt` (`nestedScroll` ile aşırı kaydırma), `perde/GunPerdesi.kt`, Bugün başı | Orta; Kulis iskeleti hazır olunca |

Durum: 2-5 `ff69c79` ile, 6 `586aeba` ile yapıldı; belgeden ayrılanlar §17'de.

## 15. Açık kararlar ve riskler

**Şefin kullanıcıya sorması gereken**

1. **Levha çizimleri.** Sahne'nin düz vektör çizimleri (30 kadar) "yapay" hissin yazıdan sonraki en büyük
   kaynağı. Gerçek gravür takımıyla (her çizim anahtarı için bir kamu malı gravür, ikili tona çevrilmiş)
   değiştirmek mümkün ama ayrı ve büyük bir iş (~30 görsel, ~1,2 MB ek, karakalem/boyalı geçişinin yeniden
   tasarımı). Bu belgenin kapsamı dışında tutuldu.
2. **Afişi paylaşma** (görüntü olarak kaydet/gönder): kişisel veri içerdiği için ilk sürümde yok.
   İstenirse yalnız cihaza kaydetme önerilir.

**Uygulayıcıların bilmesi gerekenler**

- **Besley `tnum` kusuru** (§2.4): rakamlar Ysabeau Office ile; mezura okuması dahil.
- **Kalam 427 KB**'ın çoğu Devanagari. OFL alt küme çıkarmaya izin verir ve ayrılmış ad yok; Latin alt
  kümesi ~60–80 KB'a iner. Şimdilik tam dosya; alt küme ayrı karar (değiştirilmiş dosya lisansta not edilir).
- **minSdk 26–27**: `UsageEvents.SCREEN_INTERACTIVE/NON_INTERACTIVE` ve `KEYGUARD_*` olayları API 28'de
  geldi. 26–27'de ekran izi ön plan olaylarından tahmin edilir; açılış sayısı koçanı o sürümlerde
  "uygulamaya geçiş" sayar; metin "kez açıldı" yerine "uygulamaya geçiş" olur.
- **UsageStats saklama süresi** sınırlı (olaylar birkaç gün); 14 günlük pager ve içgörüler için motorun
  kendi özetini saklaması gerekir. Saklanmayan gün pager'da yoktur (§6).
- **Uyku tahmini** yanılabilir; her yerde "tahmini" ve "büyük olasılıkla". Puan yok.
- **Gizlilik metni** (§5.11 "telefondan çıkmaz") motorun gerçekten eşitlemeye ve asistana bir şey
  göndermediği doğrulanmadan yayına girmez.
- **Yerel ayar**: `localeList = tr` verilmezse Ysabeau'nun `locl` ayarı çalışmaz ve `fi` bitişiği
  Türkçe metinde de oluşur.
- **Hikâye bağlantıları** `LinkAnnotation` ile; TalkBack bağlantıları ayrı odaklar, test edilmeli.
- **Halka ve pager çakışması**: halka alanındaki yatay sürükleme pager'a geçmemeli (§7.2); gerçek telefonda
  denenmeli.
- **Haptik türleri** eski sürümlerde yedeğe düşer (§7.3); bazı cihazlarda `CLOCK_TICK` hissedilmez, bu
  kabul edilir.
- Görseller indirilirken kamu malı durumu kaynak sayfasında yeniden doğrulanır; AIC'de `is_public_domain`
  alanı bu belge için 2026-11-29'da okundu (hepsi `true`).

## 16. LISANSLAR.md'ye eklenecek satırlar (şef işletir)

Gömülü varlıklar tablosuna (dosyalar `res/font`'a kopyalandığında yol güncellenir):

| Ad | Dosya | Kaynak | Biçim | Boyut | sha256 | Tasarımcı | Lisans | Telif | Lisans metni |
|---|---|---|---|---|---|---|---|---|---|
| Besley | `res/font/besley.ttf` (kaynak `tasarim/yazi/Besley[wght].ttf`) | google/fonts `ofl/besley` | Değişken, wght 400–900 | 108.640 | `71f352d8859c787631a0978161d48497a72caa69dcae6996d6712a564df86c1e` | Owen Earl | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright 2020 The Besley Project Authors (https://github.com/indestructible-type/Besley) | `res/raw/ofl_besley.txt` |
| Besley Italic | `res/font/besley_italic.ttf` (`Besley-Italic[wght].ttf`) | aynı | Değişken, wght 400–900 | 112.792 | `de502a1ab6b06a63982dce8c9e58b3eee8aada175e78d5a4dc0a7b3721f26562` | Owen Earl | aynı | aynı | aynı |
| Ysabeau Office | `res/font/ysabeau_office.ttf` (`YsabeauOffice[wght].ttf`) | google/fonts `ofl/ysabeauoffice` | Değişken, wght 1–1000 | 401.964 | `0f305c8451c1566f0ae62dca9921831fa59f09f6468b012fd6c9161362b5d360` | Christian Thalmann | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright 2023 The Ysabeau Project Authors (https://github.com/CatharsisFonts/Ysabeau) | `res/raw/ofl_ysabeau_office.txt` |
| Kalam | `res/font/kalam.ttf` (`Kalam-Regular.ttf`) | google/fonts `ofl/kalam` | Durağan, 400 | 427.360 | `57cecb63d4608019371954274ae1d8c397764debd5b19d4a33c1efa4dc923c0b` | Indian Type Foundry | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright (c) 2014, Indian Type Foundry (info@indiantypefoundry.com) | `res/raw/ofl_kalam.txt` |

Lisanslar tablosunda "SIL OFL 1.1" satırı: "Besley, Ysabeau Office, Kalam" (Bricolage kaldırılınca).
Görsel künyeleri §11 indirildikten sonra eklenir.

## 17. Uygulamada belgeden ayrılanlar (2026-11-29)

Bu bölüm, belgenin geri kalanı değiştirilmeden, uygulamanın bilinçli olarak ayrıldığı yerleri kaydeder; çelişkide bu bölüm geçerlidir.

| Bölüm | Belge ne diyordu | Uygulama ne yapıyor | Neden |
|---|---|---|---|
| §5.8 | Not sağa kaydırılınca kâğıt uçar, tost "Bu tür notu artık göstermeyeceğim. Geri al" | Sağa kaydırma yok; her notun altında "Gizle" bağlantısı, bölümün altında kalıcı "Geri getir" | Sağa kaydırma düne geçme hareketiyle aynı yöndü, yanlışlıkla kalıcı gizlemeye yol açıyordu |
| §7.2 | Yarıçap 88–170 dp halkasında başlayan sürükleme halkaya aittir, pager kaymaz | Halka bandında belirgin dikey hareket sayfaya bırakılır; yatay hareket, kısa tutup çekme ve tutamaktan sürükleme halkanındır | Bant dar ekranda neredeyse kenardan kenara, sayfayı kaydırmak engelleniyordu |
| §6 (Hata) | Okuma başarısız ya da izin sonradan geri alındı: "Kulis defteri okunamadı." hata sayfası, "Yeniden dene" / "Ayarları aç" | İzin geri alınınca hata sayfası yok; Kulis izinsiz hâliyle açılır, kaynaklar bölümü ve geçmişi silme erişilir kalır | Hata sayfası kullanıcıyı toplanmış veriyi silemeyeceği bir çıkmaza sokuyordu |
| §10.3 | En az 10 gün veri; her grup en az 4 gün; fark en az %25 ve mutlak en az 1 iş (ya da 20 dk) | En az 14 gün, grup başına en az 5 gün; permütasyon sınaması ve Holm düzeltmesi; belgenin %25 ve 1 iş / 20 dk şartı ek koşul. Ekran ve sosyal medya süresini biten işle karşılaştıran iki not türü kaldırıldı | 4'e 4 günle sınama hiçbir zaman anlamlı çıkamıyor; kaldırılan türler yargı ima ediyor |
| §5.10 | Tam ekran afiş ortada, 2:3 | Dolu haftada afiş 2:3'ten uzun (yaklaşık 1:1,65); "Rekor haftası" damgası resmin köşesindeki kâğıt pulun üstüne basılır | Dolu haftada belgedeki bütün satırlar 2:3'e sığmıyor; damga koyu resmin üstünde okunmuyordu |
| §5.7 | Kadro satırına dokununca halkada yalnız o uygulamanın dilimleri kalır; halkanın ekranda olup olmadığı anılmıyor | Halka ekranda değilse üst çubuğun altında "Halkada yalnız {uygulama}" etiketi çıkar; sayfa kendiliğinden kaymaz | Kadro halkadan çok aşağıda; seçimin halkadaki sonucu ekranda görünmüyordu |
| §4 (G4) | Takvim'de seçili gün başlığının sağında "Kulis" metin düğmesi | Metin düğmesi yerine koçan | Bugün'deki koçanla (G2) aynı giriş nesnesi; uygulayanın tercihi |
| §5.8, §8.6 | Notlarda bantlı kâğıt (K9); bant `scale` 1.2 → 1 ile oturur | K9 bant görseli bulunamadı; notlar ve izin notu yırtık kenarlı kâğıtla çizilir, §8.6'daki bant hareketi yok | Görsel bulunamadı |
| §5.9 | Türler arasında "en erken kapanan gün (son ekran)" ve "Perde serisi (üst üste gün kapatma)" | İkisi yok | Perdenin inişi motorda kaydedilmiyor |
| §14.2 | Kâğıt greni: açıkta `Multiply` %4, koyuda `Screen` %5 (düz oran) | Tek yanlı gren: açıkta yalnız koyu lifler (`Multiply` 0,09), koyuda yalnız açık lifler (`Screen` 0,08); doku pikseli 0,75 dp; kökte tek çizim (`bilesen/SahneGreni.kt`, `SahneKok.kt`); levha ve yüzeyler grensiz | Düz oran saf beyaza ve siyaha yakın zeminde görünmüyordu; görünür oranda duvarı griye çekiyordu |
| §14.3 | Üstte düz %55 karartma; kadife rengi K13'ün kendisi; gravür seçimi G2/G3 gibi gri olanlar | Karartma merkezden kenara %40→%72; kadife fotoğrafın rengi temanın domates tonuna çekilir, üstünde K8 greni `Overlay` %60; gravür afişle aynı kuralla seçilir (ISO hafta mod 7 + 1), afişin renkli olduğu haftada komşu gri (1→2, 5→4, 6→7); inen perdenin üst kenarının ötesine kumaş eklendi; yeni dosya `perde/PerdeMalzemesi.kt` | Kenara doğru koyulaşan karartma, kalkan spot konisinin işini görüyor; perde sekerken tepeden sahne görünüyordu; belge fon için gri gravürleri öngörüyordu, renkli haftada komşu gri seçilir |
| §14.4 | Biten hap'ında bitiş saati her biten işte | Saat yalnız gözlem motorunun bugün ve kesin gördüğü bitişte yazılır; tahmini, ansız, dünkü ve iptal saatsiz kalır. Kalam saat 16 sp, mürekkep %84; "spot sende" `elNotuKucuk` 16 sp, soluk renk, −3°; Kadro saati tebeşir rengi, satıra göre sabit −1°…−4° eğim | Çekirdek tamamlanma anı tutmuyor; tahmini saati kesin gibi yazmak yanıltırdı |
| §14.5 | Boş günde G3 kâğıt kartta, altında Besley "Sahne bugün senin." | *On Stage I* kâğıt kartta 200 dp, −1,5° (`bilesen/BosGunGravuru.kt`); söz Besley İtalik 600, 19 sp; Bugün'deki "Boş bir gün." metni kalktı | Belgedeki kalın düz Besley gün cümlesinin altında ikinci başlık gibi duruyordu |
| §11 (K13) | Kadife fotoğrafı yaklaşık 130 KB | `kulis_kadife.webp` gerçekte 540×1600, 19 KB | Depodaki dosyanın ölçülen boyutu; görsel pürüzsüz, hav dokusunu ton ve gren veriyor |
| §5.4, §10.5 | Halka okuması günü bütün olarak gözlenmiş sayar; "Ekran kapalı, N dakikadır" son oturumdan sayılır | Halka okuması motorun gözlem dönemleri listesine (`kapsamlar`) bakar; kesintili günde kısa parça gözlenmiş okunur, dönem dışı an "Bu saat için ekran kaydı yok" der; süre yalnız o dönemin içindeki son oturumdan sayılır | Gözlenmeyen anı "veri yok" ya da sıfır diye okumak yanlıştı |
| §5.5 | Adım koçanı sayıyı olduğu gibi yazar, dünle kıyaslar | Belirsiz pay günün adımının onda birinden çoksa (motorun `adimGuvenilir` sınırı) sayı yuvarlanır (6.483 → 6.500), ad "adım, yaklaşık" olur, fark satırı "bir kısmı komşu günün olabilir" der; dünün adımı yaklaşıksa bugünün koçanı onunla kıyaslamaz | Gün sınırındaki adım komşu güne ait olabilir; kesin sayı yanıltırdı |
| §5.6 | "Saatli N iş" biten işleri saatiyle sayar | "Saatli N iş" motorun `saatliIs`'iyle aynı işleri sayar; bitiş saati bilinmeyen biten iş düşer ve dipnotta söylenir ("Bitiş saati bilinmeyen bir iş bu karşılaştırmaya girmedi."); o satırın notu "saati bilinmiyor" | Arayüz ile motorun aynı işi saymasını sağlamak |
| §10.4, §5.10 | Kenar notu "haftanın en çoğu" ve afişin "En çok adım" satırı her adım sayısını sayar | Yalnız güvenilir adım girer; yaklaşık adım ikisine de girmez; "Plan tuttu" kenar notu saati bilinmeyen bitişi saymaz | Yaklaşık bir sayıyla rekor ya da "en çok" iddia edilmez |

Telefon dışı ve ek kaynakların tasarımı `KULIS-KAYNAKLAR.md`'de; o belgenin §0 tablosu bu belgede hangi bölümlerin yerine geçtiğini söyler.
