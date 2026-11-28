# Tasarım kaynağının lisans notları

Bu klasördeki prototip (`ajanda-yonler.html`, `parca/`) yazı tiplerini Google Fonts üzerinden bağlantıyla
yükler (`test/yap.mjs` satır 11, `ajanda-yonler.html` satır 3); yazı tipi dosyası depoda yoktur.
Uygulamaya gömülecek dosyaları indirmek ayrı bir iştir; aşağıdaki bilgiler o iş için kaynaktır.
Bilgiler google/fonts deposundaki `METADATA.pb` dosyalarından alındı (2026-11-27).

| Yazı tipi | Prototipte nerede | Tasarımcı | Lisans | Telif satırı | Kaynak depo | Eksenler | Alt kümeler |
|---|---|---|---|---|---|---|---|
| **Bricolage Grotesque** | Sahne yönünün tek yazı tipi (`--f-s`, `parca/10-kabuk.css` satır 6) | Mathieu Triay | SIL Open Font License 1.1 | Copyright 2022 The Bricolage Grotesque Project Authors | https://github.com/ateliertriay/bricolage | opsz 12–96, wdth 75–100, wght 200–800 | latin, latin-ext, vietnamese |
| Archivo | Kabuk ve Cetvel yönü (`--f-c`, satır 5) | Omnibus-Type | SIL Open Font License 1.1 | Copyright 2020 The Archivo Project Authors | https://github.com/Omnibus-Type/Archivo | wdth 62–125, wght 100–900 | latin, latin-ext, vietnamese |
| Barlow | Tabela yönü gövde yazısı (`--f-tm`, satır 8) | Jeremy Tribby | SIL Open Font License 1.1 | Copyright 2017 The Barlow Project Authors | https://github.com/jpt/barlow | durağan ağırlıklar | latin, latin-ext, vietnamese |
| Barlow Condensed | Tabela yönü kanat yazısı (`--f-t`, satır 7) | Jeremy Tribby | SIL Open Font License 1.1 | Copyright 2017 The Barlow Project Authors | https://github.com/jpt/barlow | durağan ağırlıklar | latin, latin-ext, vietnamese |

## Android uygulamasına girecek olan

- Yalnız **Bricolage Grotesque** gerekir (Sahne yönü). Değişken dosya (`opsz,wdth,wght`) tek dosyayla
  550 ve 650 gibi ara ağırlıkları da verir; `minSdk 26` olduğu için Compose `FontVariation` ile kullanılabilir.
  Ayrıntı: `SAHNE.md` "Yazı" bölümü.
- Cetvel'den alınan mezura saat seçicisi Sahne'ye taşınırken Archivo'nun dar kesimi (`font-stretch:62%`)
  yerine Bricolage Grotesque kullanılır (önerimiz; `SAHNE.md` "Etkileşimler"). Archivo ve Barlow'u
  uygulamaya gömmek gerekmez.
- `latin-ext` alt kümesi Türkçe harfleri (ı, İ, ş, ğ, ç, ö, ü) kapsar; prototipin ekran görüntülerinde
  bu harfler Bricolage Grotesque ile çizilmiş görünüyor (`goruntu/1-bugun-acik.png`).

## Uygulamaya gömülen varlıklar

| Ad | Dosya | Kaynak | Biçim | Boyut | sha256 | Tasarımcı | Lisans | Telif | Lisans metni |
|---|---|---|---|---|---|---|---|---|---|
| Bricolage Grotesque (gömülü) | `apps/ajanda/android/app/src/main/res/font/bricolage_grotesque.ttf` | google/fonts deposu, `ofl/bricolagegrotesque` | Değişken eksenler opsz/wdth/wght | 408.496 bayt | `413e7357809ddd12fd80a96a8a396de0e401638d4acd3cb3e37532f0472ac682` | Mathieu Triay | SIL OFL 1.1; ayrılmış yazı tipi adı yok; dosya değiştirilmedi | Copyright 2022 The Bricolage Grotesque Project Authors | `app/src/main/res/raw/ofl_bricolage_grotesque.txt`; uygulamada Ayarlar > Açık kaynak lisansları ekranında gösterilir |
| Besley (Kulis; **henüz gömülmedi**) | şimdilik `apps/ajanda/tasarim/yazi/Besley[wght].ttf`; hedef `res/font/besley.ttf` | google/fonts `ofl/besley` | Değişken, wght 400–900 | 108.640 bayt | `71f352d8859c787631a0978161d48497a72caa69dcae6996d6712a564df86c1e` | Owen Earl | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright 2020 The Besley Project Authors (https://github.com/indestructible-type/Besley) | şimdilik `tasarim/yazi/OFL-Besley.txt`; hedef `res/raw/ofl_besley.txt` |
| Besley Italic (Kulis; **henüz gömülmedi**) | şimdilik `apps/ajanda/tasarim/yazi/Besley-Italic[wght].ttf`; hedef `res/font/besley_italic.ttf` | aynı | Değişken, wght 400–900 | 112.792 bayt | `de502a1ab6b06a63982dce8c9e58b3eee8aada175e78d5a4dc0a7b3721f26562` | Owen Earl | aynı | aynı | aynı |
| Ysabeau Office (Kulis; **henüz gömülmedi**) | şimdilik `apps/ajanda/tasarim/yazi/YsabeauOffice[wght].ttf`; hedef `res/font/ysabeau_office.ttf` | google/fonts `ofl/ysabeauoffice` | Değişken, wght 1–1000 | 401.964 bayt | `0f305c8451c1566f0ae62dca9921831fa59f09f6468b012fd6c9161362b5d360` | Christian Thalmann | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright 2023 The Ysabeau Project Authors (https://github.com/CatharsisFonts/Ysabeau) | şimdilik `tasarim/yazi/OFL-YsabeauOffice.txt`; hedef `res/raw/ofl_ysabeau_office.txt` |
| Kalam (Kulis; **henüz gömülmedi**) | şimdilik `apps/ajanda/tasarim/yazi/Kalam-Regular.ttf`; hedef `res/font/kalam.ttf` | google/fonts `ofl/kalam` | Durağan, 400 | 427.360 bayt | `57cecb63d4608019371954274ae1d8c397764debd5b19d4a33c1efa4dc923c0b` | Indian Type Foundry | SIL OFL 1.1; ayrılmış ad yok; değiştirilmedi | Copyright (c) 2014, Indian Type Foundry (info@indiantypefoundry.com) | şimdilik `tasarim/yazi/OFL-Kalam.txt`; hedef `res/raw/ofl_kalam.txt` |

Kulis yazı tipleri (`KULIS.md` §16) bu tabloya dosyalar `tasarim/yazi/` altındayken işlendi; `res/font`'a ve
lisans metinleri `res/raw`'a taşınınca yol sütunu ve aşağıdaki lisanslar tablosu ("SIL OFL 1.1" satırı:
"Besley, Ysabeau Office, Kalam", Bricolage kaldırılınca) güncellenir. sha256 değerleri `tasarim/yazi/`
dosyalarından yeniden ölçüldü ve §16 ile aynı.

### Kulis görselleri (`KULIS.md` §11)

Hepsi `apps/ajanda/android/app/src/main/res/drawable-nodpi/` altında, WebP. Lisans her satırda kaynağın kendi
kaydından okundu (2026-11-29): AIC için API alanı `is_public_domain: true`
(`https://api.artic.edu/api/v1/artworks/{id}`), Commons için dosya sayfasının lisans şablonu (`action=raw`),
Smithsonian için Open Access API alanı `metadata_usage.access: CC0`. Hiçbir görselde filigran ya da müze
damgası bırakılmadı; işlenmiş her dosyaya tek tek bakıldı. "Ton a/b" = gri görselde siyah nokta a, beyaz
nokta b (doğrusal seviye). Gri görseller tek kanaldan (L) kaydedildi; WebP'de gri kip olmadığı için dosya
renk kanalları eşit RGB olarak çözülür. Kalite (q) Pillow `method=6` ile; "kayıpsız" = alfa ve renk kayıpsız.

| No | Ad | Kaynak (kurum, eser, sanatçı, tarih, kayıt no, kalıcı bağlantı) | Lisans ve okunduğu yer | İşleme | Boyut | sha256 |
|---|---|---|---|---|---|---|
| G1 | `kulis_kapak_1.webp` | Art Institute of Chicago, *Yellow Dancers (In the Wings)*, Edgar Degas, 1874–76, 1963.923 (id 18951), https://www.artic.edu/artworks/18951 | Kamu malı; AIC API `is_public_domain: true` (görüntü CC0) | 1672×2090 kırpım, 1200×1500, renkli, doygunluk −%15, q75 | 107.160 | `e5a685b1476dcfcf299ea45d7cce472c52f1a2a86c2c6a6e8461e66b3b6b6fd2` |
| G2 | `kulis_kapak_2.webp` | AIC, *On Stage III*, Edgar Degas, 1876–77, 1956.605 (id 3105), https://www.artic.edu/artworks/3105 | Kamu malı; AIC API | Kâğıt kenarı dışarıda, odak (0.45, 0.5), 1200×1500, gri, hafif gürültü yumuşatma (Gauss 0.7 px), ton 18/238, q55 | 205.456 | `07b768b1d242fd3e6395358e32b46c12dadc5f63c324b1b9980b2cbbb9a368b5` |
| G3 | `kulis_kapak_3.webp` | AIC, *On Stage I*, Edgar Degas, 1876, 2011.359 (id 211879), https://www.artic.edu/artworks/211879 | Kamu malı; AIC API | Yalnız baskı alanı, odak (≈0.66, 0.55), **848×1060** (kaynak en büyük 1602 px; büyütülmedi), gri, Gauss 0.5, ton 15/240, q75 | 157.038 | `e8760125ac62d2b66bae635493f5227077ad3b52b3e0ce15db6b2f0283a3e9cf` |
| G4 | `kulis_kapak_4.webp` | AIC, *In the Opera Box, No. 3*, Mary Cassatt, 1880, 1970.424 (id 88989), https://www.artic.edu/artworks/88989 | Kamu malı; AIC API | Yalnız baskı alanı (paspartu, imza dışarıda), IIIF karolarından birleştirildi, 1200×1500, gri, Gauss 0.6, ton 20/235, q72 | 198.668 | `1e883f1b2dc9234ed851e84d778195901de7372bfe8e6a802e3df97e889688cb` |
| G5 | `kulis_kapak_5.webp` | AIC, *Café-Concert (The Spectators)*, Edgar Degas, 1876/77, 2007.286 (id 191507), https://www.artic.edu/artworks/191507 | Kamu malı; AIC API | Sağ yarı (IIIF karoları), sahne ve seyirciler, 1200×1500, renkli, doygunluk −%10, q75 | 121.132 | `f736fbc48fd2bd6449aa93f168f07caf651fee6eda205e39ae43e88605fb54b9` |
| G6 | `kulis_kapak_6.webp` | AIC, *At the Concert*, Henri de Toulouse-Lautrec, 1896, renkli taşbaskı, 1934.3 (id 18161), https://www.artic.edu/artworks/18161 | Kamu malı; AIC API | Yalnız figürler; üst başlık ve alt yazılar dışarıda, 1200×1500, renkli, Gauss 0.7, q55 | 244.848 | `24fad8f60cf1925992797287db70b513e82ff8261ed578c0040b9b82a50b0fcd` |
| G7 | `kulis_kapak_7.webp` | AIC, *Taking a Bow*, *Yvette Guilbert* 8. levha, Henri de Toulouse-Lautrec, 1898 (baskı 1930), 1930.806 (id 6174), https://www.artic.edu/artworks/6174 | Kamu malı; AIC API | Yalnız baskı alanı (çizili çerçevenin içi), 1200×1500, gri, Gauss 0.8, ton 30/230, q55 | 247.226 | `948826e47e91560ddc1a06c5a8a9884805afdecf23ae3d94e9cf94ca878eeb86` |
| K2 | `kulis_sufler.webp` | AIC, *Plate from l'Assommoir (singer onstage with prompter)*, Gaston La Touche, 1878, 1927.3949 (id 46251), https://www.artic.edu/artworks/46251 | Kamu malı; AIC API | Suflör kutusu + şarkıcı (levha imzası dışarıda), 720×900, gri, Gauss 0.4, ton 20/235, q71 | 79.210 | `5e14d8b8a75a53d2705ef6e2487dacba17be1b3418be9551d09bcd66ce7cf8c8` |
| K3 | `kulis_gok_sabah.webp` | AIC, *Sunrise*, Charles François Daubigny, 1850, 1927.2599 (id 43259), https://www.artic.edu/artworks/43259 | Kamu malı; AIC API | Kare, alt kenardaki basımcı yazısı dışarıda, 600×600, gri, Gauss 0.5, ton 15/240, q68 | 49.794 | `d07d840c13557f49b7500e64292ac973624d1f0ebe6a1635c2921504c320b70b` |
| K4 | `kulis_gok_ogle.webp` | AIC, *Noon*, Jacques Adrien Lavieille (Millet'den), 1860, 1944.75 (id 49843), https://www.artic.edu/artworks/49843 | Kamu malı; AIC API | Kare, uyuyan figürler ortada, levha çizgisi dışarıda, 600×600, gri, Gauss 0.45, ton 10/240, q55 | 86.124 | `b1c0cdf515ec4144f61a58a102dda20f362adb9b04c441f43eae99aa1b777df1` |
| K5 | `kulis_gok_aksam.webp` | AIC, *Setting Sun*, Camille Pissarro, 1879, 1957.19 (id 5187), https://www.artic.edu/artworks/5187 | Kamu malı; AIC API | Yalnız baskı alanı (IIIF karoları), 600×600, gri, Gauss 0.5, ton 25/230, q73 | 49.048 | `a63543f5345a648062aae821ab36e86c85c1e07a90d42580f60438e86b89c595` |
| K6 | `kulis_gok_gece.webp` | AIC, *Nocturne*, James McNeill Whistler, 1878 (yayım 1887), 2004.529 (id 139288), https://www.artic.edu/artworks/139288 | Kamu malı; AIC API | Yalnız baskı alanı (IIIF karoları), kayık ve kıyı, 600×600, gri, Gauss 0.8, ton 40/200, q75 | 30.680 | `71bf5ef03d28ef93349c2de1b49fb7338df2eb47bf69cd4728153cc8eb2cf66a` |
| K7 | `kulis_kagit.webp` | NYPL taraması, boş kitap sayfası "Blank page (NYPL b16776589-1804918)", 18. yy (175-?), Wikimedia Commons: https://commons.wikimedia.org/wiki/File:Blank_page_(NYPL_b16776589-1804918).tiff | Kamu malı; Commons dosya sayfası lisans alanı "Public domain" (NYPL taraması) | Çerçeve içi boş alandan 1100 px kesit, leke/toz temizliği (yerel medyanla), 512×512, büyük ölçekli ışık farkı çıkarıldı, offset karışımıyla dikişsiz, ortalama `#ECE6D6`'ya çekildi, karşıtlık ×2, renkli, q80 | 9.274 | `ce5ae91f3b11f04a370e7dba1bb1754cabb9cee4f48ce3c9d2e8e1c14154dc1d` |
| K8 | `kulis_gren.webp` | K7'den türetildi (aynı kaynak) | K7 ile aynı | 256×256'ya küçültme, gri, sarmal yüksek geçiren süzgeç (Gauss 6), uç değerler kırpıldı, ortalama 128, sapma 18, dikişsiz, q78 | 19.740 | `121543495c2782659c1509ca900c7f3924714b297367fd9ff3ad34872b9b33e8` |
| K10 | `kulis_damga_cerceve.webp` | Hollanda posta kartı, Amsterdam–Berlin, 7 Mayıs 1894, "grootrond" çift halkalı Amsterdam damgası; Commons: https://commons.wikimedia.org/wiki/File:Netherlands_1894-05-07_5c_postal_card_Amsterdam-Berlin_G29.jpg | Kamu malı; Commons dosya sayfası "Public domain" (Netherlands Post, 1894) | Mürekkep, mavi pul ve karttan renkle ayrıldı; yalnız dış çift halka halkası (yarıçap bandı) bırakıldı, içteki yazı ve pul temizlendi, 400×400, alfa = mürekkep, renk siyah, kayıpsız | 31.340 | `b6f6abd8210314f7379884d482f1d8b068cf9bd1e283eb014fccd8f00b1b946e` |
| K10b | `kulis_murekkep.webp` | AIC, *Nocturne*, Whistler (K6 ile aynı eser), su yüzeyindeki litotint greni, IIIF tam çözünürlük karoları | Kamu malı; AIC API | 1024 px kesit → 512×512, gri, büyük ölçekli ton farkı çıkarıldı, dikişsiz, Gauss 1.6, seviye p62→siyah / p99→beyaz (beyaz = mürekkep yok, ~%80 mürekkep), q64 | 49.366 | `105481d31d24c4ef99b1451646929785c707534d032b8665d7ecdfe128f0d02a` |
| K11 | `kulis_kocan_kenar.webp` | Smithsonian NMAAHC, bilet koçanı *Song of the Lusitanian Bogey and Daddy Goodness*, 30 Temmuz 1968, 2011.45.93.3, https://nmaahc.si.edu/object/nmaahc_2011.45.93.3 (ark: http://n2t.net/ark:/65665/fd568258ad1-3656-400f-be78-a0fe3c7bc476) | CC0; Smithsonian Open Access API `metadata_usage.access: CC0` (kayıt ve medya) | Yalnız koparılmış delikli kenarın biçimi: gri zeminden alfa çıkarıldı, yatay aynalandı (delikler solda), ×0.25, 64×600, dikey dikişsiz (kesim kenarların eşleştiği satırda), renk beyaz, kayıpsız; bilet yazısı kullanılmadı | 2.970 | `bc7d3e34e0770223a89c9e8140ed7efd708aeec68484d30d817902a9f758ec57` |
| K13 | `kulis_kadife.webp` | Kırmızı sahne perdesi fotoğrafı "Curtain-939464", tommybuddy, 2015-09-16; Commons: https://commons.wikimedia.org/wiki/File:Curtain-939464.jpg (özgün kaynak pixabay.com 939464) | CC0 1.0; Commons dosya sayfası `{{Pixabay|939464|status=confirmed|reviewer=Seb26|date=2017-05-24}}`, lisans alanı CC0 (o tarihteki Pixabay CC0 sürümü, Commons gözden geçireninin onayıyla) | Sol-orta 788 px şerit (x 1100–1888), 540×1600, kıvrımlar dikey, renkli, q88 | 19.494 | `f4fc09d579723e003aebf1d771ed9d334ae58bf34e4679ea3014b4e004a0d5ce` |
| K15 | `kulis_kaynak_defter.webp` | Kitap, tüy kalem, hokka ve küre vinyeti, anonim, ≈1900, *Breu compendi de la historia de la literatura catalana* (1900) içinden; Commons: https://commons.wikimedia.org/wiki/File:Quill,_inkwell,_books_and_globe.jpg | Kamu malı; Commons dosya sayfası `{{PD-old-70}}` | Gri, ton 40/195 (kâğıt zemin beyaza), beyaz zeminde ortalandı, 400×400, q80 | 23.658 | `bf0598dcd13ebe3432a440717b1d5239c8184194ef04ef89f77df86cb4cd5e6b` |
| K15 | `kulis_kaynak_saat.webp` | Rijksmuseum, *Zakhorloge met witgeëmailleerde wijzerplaat*, Daniel Grignion (Londra) / J.C. Göller (Amsterdam), 1763 öncesi, BK-NM-10004-A, http://hdl.handle.net/10934/RM0001.COLLECT.19386; Commons: https://commons.wikimedia.org/wiki/File:Zakhorloge_met_witge%C3%ABmailleerde_wijzerplaat,_BK-NM-10004-A.jpg | CC0; Commons dosya sayfası `{{CC-zero}}` (Rijksmuseum) | Nesne fotoğrafı (§11'deki yedek yol: gravür yerine fotoğraf, gri); kurma anahtarı dışarıda, gri, ton 10/190 (zemin beyaza), 400×400, q80 | 10.882 | `ed69cf46364a22f7a3b66c272b2f85be5fb8ae930f4d0c513fbbba3cc78a00fb` |
| K15 | `kulis_kaynak_adim.webp` | Levinus Hulsius, *Gründtliche Beschreibung deß ... Instruments Viatorii oder Wegzählers*, Frankfurt 1605, Figur 2 "Gebrauch des Wegzählers" (belinde adımsayarla yürüyen adam), bakır gravür; SLUB Dresden 4.A.4365,angeb.4, Deutsche Fotothek df_tg_0004373; Commons: https://commons.wikimedia.org/wiki/File:Fotothek_df_tg_0004373_Mechanik_%5E_Instrument_%5E_Vermessung_%5E_Strecke.jpg | Kamu malı; Commons dosya sayfası `{{Fotothek-License|License=PD-old-100}}` | Yalnız yürüyen adam (at, "Fig. 2", kaynak satırı, levha çizgisi dışarıda; mızrak ucu hafif kesik), gri, ton 60/145 (arka sayfadan geçen yazı silindi), 400×400, q80 | 25.032 | `1df8c31d84205847b1f9262794b330ac3297d3c3446ad4fe38c131006b96c7c6` |
| K15 | `kulis_kaynak_pil.webp` | *Meyers Konversations-Lexikon* 4. baskı, cilt 6 s. 872, "Element von Leclanché", ≈1885; Commons: https://commons.wikimedia.org/wiki/File:Meyers_b6_s0872_b3.png | Kamu malı; Commons dosya sayfası `{{PD-Meyers}}` | Yalnız sağdaki Leclanché pili (soldaki Bunsen pili dışarıda), gri, ton 10/245, 400×400, q80 | 12.964 | `ca8a218b8e938d046f460bc75430fb2e3d8ec0579bd5a837cda256b8fd482d3c` |
| K16 | `kulis_yirtik.webp` | *An Act ... for the Militia of the State of Indiana*, Corydon 1824, sayfa 3 taraması (DPLA); Commons: https://commons.wikimedia.org/wiki/File:Indiana_acts,_1824,_eighth_session,_militia_act_-_DPLA_-_0494d9386596f81cd4f81c78f12cbfd4_(page_3).jpg | Kamu malı; Commons dosya sayfası lisans alanı "Public domain" (1824 eyalet yayını) | Yalnız sayfanın yırtık üst kenarının biçimi: zeminden alfa, büyük eğri düzleştirildi (181 px kayan ortalama), ×1.6, 1080×64, yatay dikişsiz (kenarların eşleştiği sütunda kesim), renk beyaz, kayıpsız; sayfa yazısı kullanılmadı | 7.832 | `7461cb43ad806aceaf3649949729e549d1106563fbb13eae97c0fbac4e856e6c` |

**Toplam**: 23 dosya, 1.788.936 bayt (bütçe ≤ 2,0 MB). **Bulunamayan**: K9 `kulis_bant_1..3` (bant
parçaları): lisansı doğrulanabilir, düz zeminde, yırtık uçlu bir bant şeridi bulunamadı (Openverse/WordPress
Photo Directory CC0 adayı odak dışı ve tek parça; Commons'taki kamu malı bant fotoğrafları sahne içinde ya
da kesik uçlu). Dosya üretilmedi; kodla çizilmez (§3.2).

## Uygulamanın açık kaynak lisansları ekranı

Uygulama, içerdiği bütün açık kaynak bileşenlerin listesini ve lisans metinlerini Ayarlar > "Açık kaynak
lisansları" ekranında gösterir (`ekran/sahne/ekranlar/KatmanYerTutuculari.kt`, `LISANS_METINLERI`; sırayla
aşağıdaki beş dosya). Liste derleme çıktısından üretildi: Gradle `releaseRuntimeClasspath` bağımlılık ağacı
ve Rust çekirdeğinin `cargo tree -e normal,no-proc-macro` ağacı. **Bağımlılık değişince liste yeniden
üretilmelidir**; bu belge yalnız özetidir, sürümlerin kesin kaynağı `acik_kaynak_bilesenleri.txt`'dir.

| Dosya (`apps/ajanda/android/app/src/main/res/raw/`) | İçerik |
|---|---|
| `acik_kaynak_bilesenleri.txt` | Bileşen listesi, lisanslara göre gruplu (1–6 aşağıdaki tabloda); çift lisanslılarda seçilen lisans yazılı; MPL ve MIT bileşenlerinin kaynak adresleri |
| `lisans_apache_2_0.txt` | Apache License 2.0 tam metni (bir kez; Apache grubundaki bütün bileşenler için) |
| `lisans_mpl_2_0.txt` | Mozilla Public License 2.0 tam metni |
| `lisans_mit_zlib.txt` | MIT ve zlib bileşenlerinin her birinin kendi lisans dosyası, telif satırıyla, olduğu gibi |
| `ofl_bricolage_grotesque.txt` | Bricolage Grotesque'in OFL 1.1 metni (yukarıdaki gömülü varlık) |

| Lisans | Bileşenler | Not |
|---|---|---|
| **Apache License 2.0** | AndroidX (activity, annotation, arch.core, autofill, collection, Compose animation/foundation/runtime/ui 1.11.4, concurrent-futures, core, customview-poolingcontainer, documentfile, dynamicanimation, emoji2, graphics-path, interpolator, legacy-support-core-utils, lifecycle 2.9.4, loader, localbroadcastmanager, navigationevent, print, profileinstaller, savedstate, startup-runtime, tracing, transition, versionedparcelable, window); Guava listenablefuture; OkHttp 4.12.0; Okio 3.6.0; JetBrains annotations; Kotlin stdlib 2.2.20; kotlinx-coroutines 1.9.0; kotlinx-serialization-core 1.7.3; JSpecify | Metin: `lisans_apache_2_0.txt` |
| Apache License 2.0 (seçimli) | **JNA 5.17.0** (LGPL 2.1+ ya da Apache 2.0; Apache seçildi). Rust çekirdeği `libajanda_cekirdek.so`: Rust standart kitaplığı ve anyhow, bitflags, camino, cargo-platform, cfg-if, equivalent, errno, fallible-iterator, fallible-streaming-iterator, fastrand, getrandom, hashbrown, hashlink, heck, indexmap, itoa, libc, linux-raw-sys, once_cell, rustix, semver, serde, serde_core, serde_json, smallvec, static_assertions, tempfile, thiserror | Hepsi "MIT OR Apache-2.0" türü çift lisanslı; listede her birinin yanında "burada Apache-2.0 seçildi" yazar |
| **Mozilla Public License 2.0** | uniffi, uniffi_core, uniffi_pipeline 0.32.2; Public Suffix List (OkHttp içinde, `publicsuffixes.gz`) | Değiştirilmeden kullanıldı; MPL'nin istediği kaynak adresleri listede (uniffi-rs `v0.32.2` etiketi, publicsuffix.org). Metin: `lisans_mpl_2_0.txt` |
| **MIT** | bytes 1.12.2, cargo_metadata 0.23.1, libsqlite3-sys 0.40.0, memchr 2.8.3 (Unlicense OR MIT; MIT seçildi), rusqlite 0.43.0, zmij 1.0.23, libffi (JNA'nın `libjnidispatch.so`'su içinde) | Her birinin telif satırı ve metni ayrı: `lisans_mit_zlib.txt` |
| **zlib** | foldhash 0.2.0 | Metin: `lisans_mit_zlib.txt` |
| Kamu malı | SQLite 3.54.1 (libsqlite3-sys içinde gömülü) | Lisans metni yok; https://sqlite.org/copyright.html |
| **SIL OFL 1.1** | Bricolage Grotesque | Metin: `ofl_bricolage_grotesque.txt` |

- Apache 2.0 ve MPL 2.0 metinleri her bileşen için yinelenmez: lisans metni tektir, bileşenler listede
  adlarıyla durur. MIT ve zlib'de telif satırı bileşene özgü olduğu için her birinin kendi dosyası konur.
- Uygulamanın kendi kodu bu tabloya girmez. Testte görünürlük: `SahneEtkilesimTest.lisansEkraniButunBilesenleriGosterir`.

## OFL 1.1'in uygulama için gerektirdikleri

- Yazı tipi uygulamayla birlikte dağıtılabilir, ticari uygulamada da kullanılabilir.
- Lisans metni (OFL.txt) ve telif satırı yazı tipiyle birlikte dağıtılmalıdır; uygulamada "Açık kaynak
  lisansları" ekranında ya da varlık klasöründe lisans dosyasıyla gösterilmesi yeterlidir.
- Yazı tipi tek başına satılamaz. Değiştirilirse (alt küme çıkarmak da değiştirmektir) "Reserved Font
  Name" varsa o ad kullanılamaz; Bricolage Grotesque'in `OFL.txt` dosyasında ayrılmış ad olup olmadığı
  dosya indirilirken kontrol edilmelidir.

## Öteki varlıklar

- Çizimler (`cizim/*.svg`, prototipte `parca/50-ortak.js` `RESIM`) ve simgeler (`IK`) bu prototip için
  elle yazılmış SVG yollarıdır; dış kaynaktan alınmadı.
- "Fotoğraf" yerine geçen görseller (`FOTO`) de elle çizilmiş SVG'dir; gerçek fotoğraf yoktur.
- Ekran görüntüleri (`goruntu/*.png`) prototipin başsız Chrome'da alınmış kareleridir; örnek verinin
  tamamı uydurmadır.
