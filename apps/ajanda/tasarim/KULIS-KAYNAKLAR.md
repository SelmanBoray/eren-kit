# Kulis: telefon dışı ve ek kaynaklar (tasarım)

Kulis bugün yalnız telefonun gördüğünü anlatıyor. Bu belge günün telefon dışında geçen kısmını (PC, oyun
hesapları) ve telefondaki iki ek kaynağı (çalan medya, Health Connect) Kulis'e nasıl katacağımızı tanımlar:
her kaynağın ne topladığı, verinin hangi makineler arasında hangi yoldan gittiği, motorun veri modeli, ekran,
uygulama sırası ve kullanıcının vermesi gereken kararlar. Kod içermez. `KULIS.md`'nin ekidir; onun
belirteçlerini, ölçülerini ve anlatı sesini devralır.

Kullanıcı kararları (2026-11-29): Kulis'e telefon dışı kaynaklar (PC kullanımı, PlayStation hesabı, YouTube
hesabı ve benzerleri); YouTube'da ne izlendiği de görünsün; gayriresmî PlayStation girişi kabul; PC verisi
ajandanın PC servisinden geçsin; ek olarak telefonda medya oturumu dinleyicisi, Health Connect (adım ve uyku),
PC'de proje süresi ve commit sayısı, Steam, "iş sırasında telefona bakma" içgörüsü, iç içe cihaz halkaları.
Sıra: fizibilite (yapıldı; özeti §11), tasarım (bu belge), kod.

## 0. Nasıl okunur

- **[K]** kesin karar. **[Ö]** öneri: uygulayan değiştirebilir, değiştirdiğini yazar. **[?]** kullanıcının ya da
  şefin kararı gerekir (§9). **[D?]** doğrulanmadı: belge bunu olgu gibi kullanmaz; ilgili dilimin ilk adımı
  onu ölçmektir (§10).
- Kaynak ve hizmet adları (YouTube, Steam, PlayStation, Health Connect) gerçektir, çünkü kaynağın kendisidir.
  Örnek cümlelerde içerik adı yoktur: `{uygulama}`, `{oyun}`, `{proje}`, `{baslik}` yazılır.
- "Köprü" bu belgede telefonla PC arasındaki yoldur: sözleşme (`apps/phone/protocol`), servisin kanal ucu ve
  telefondaki istemci. Rust çekirdeğinin `kopru` modülü değildir; bu tasarım çekirdeğe dokunmaz.
- `KULIS.md` ile ilişki. Mevcut bölümler değişmedi; aşağıdakiler bu belgeyle genişler ya da yer değiştirir:

| KULIS.md | Bu belgede | Ne olur |
|---|---|---|
| §1.1 "Telefon gün boyu ne gördüyse" | §1, §3 | Kavram genişler: defter artık PC'nin ve hesapların gördüğünü de yazar |
| §5.4 Gün halkası geometrisi | §7.1 | Yarıçapı 91 dp'den küçük katmanlar yeniden çizilir; dış katmanlar aynen kalır |
| §5.5 Koçanlar | §7.2 | Izgara 2 × 2'den en çok 2 × 3'e büyür |
| §5.7 Kadro | §7.3 | "Uygulama" satırı "cihaz + uygulama" olur; ardına Repertuvar bölümü eklenir |
| §5.8, §10.3 Notlar | §7.6 | Üç yeni not türü; eşik §17'deki hâliyle aynen geçerli |
| §5.11 Kulisin kaynakları | §7.7 | **Yerine geçer**: dört satır yerine üç grup; gizlilik metni §3'teki üç cümle |
| §10.5, §10.6 okuma ve hikâye | §7.5 | Yeni şablonlar eklenir; var olanlar değişmez |
| §15 "Gizlilik metni" maddesi | §3.4 | Doğrulama koşulu üç cümlenin her biri için ayrı ayrı geçerlidir |

## 1. Kararlar tek bakışta

| Kaynak | Karar | Toplayan | Ayrıntı | Üçüncü taraf |
|---|---|---|---|---|
| Çalan medya (YouTube, müzik) | **[K]** Telefonda medya oturumu dinleyicisi | Telefon | Oturum: başlık, sanatçı ya da kanal, süre | Yok |
| Health Connect | **[K]** Adım (saatlik) ve uyku oturumu | Telefon | Saat; uyku başlangıç ve bitiş | Yok (cihaz içi okuma) |
| PC kullanımı | **[Ö]** Servisin içinde kendi küçük yoklayıcımız; ActivityWatch yedek yol **[?]** | PC servisi | Öndeki uygulama dilimleri; başlık kaynakta süzülür | Yok |
| Projeler ve commit'ler | **[K]** PC kaynağının parçası | PC servisi | Proje başına süre; commit anı | Yok |
| Steam | **[K]** Resmi Web API, PC servisi sorar | PC servisi | Oyun başına birikimli süre; günlük süre farktan | Valve (yalnız sorgu) |
| PlayStation | **[?]** Ertelendi; önce ayrı hesap deneyi (§4.6, §9) | PC servisi | Oyun başına birikimli süre | Sony (gayriresmî sorgu) |
| YouTube hesabı | **[K]** Hesaba bağlanılmaz; telefonda medya oturumu, PC'de pencere başlığı | Telefon, PC | İzlenen başlık ve süre | Yok |

Üç yapısal karar:

1. **Tek yön [K].** Veri yalnız PC'den telefona akar. Telefonun topladığı hiçbir şey telefondan çıkmaz;
   birleştirme, hesap ve içgörü telefonda yapılır. Gerekçe: mevcut söz ("telefondan çıkmaz") telefon verisi için
   harfiyen doğru kalır; PC, asistanın yaşadığı makinedir ve telefonun kullanım verisini orada biriktirmek için
   bir neden yok.
2. **Üçüncü tarafa yalnız PC sorar [K].** Telefon yalnız kullanıcının kendi PC'siyle konuşur. Steam ve PlayStation
   sorguları PC servisinden çıkar; APK'da Sony'ye ya da Valve'a giden kod yoktur. Gerekçe: Play'de yayınlanacak
   sürüm gayriresmî bir API'ye dayanmaz; gizli anahtarlar telefonda durmaz. Bedeli §4.5'te: PC kapalıyken
   oynanan sürenin saati belirsiz kalır.
3. **Bilinmeyen bilinmiyordur [K].** Mevcut dürüstlük kuralı (`GunTipleri.kt` başı: `null` bilinmiyor, sıfır
   gerçekten sıfır) cihazlar arası da geçerlidir. PC'nin görünmediği saat için "PC kapalıydı" denmez; birikimli
   sayaçtan türeyen süre saatiyle bilinmiyorsa saatiyle çizilmez.

## 2. Mimari ve veri yolu

```
            TELEFON                                        PC (kullanıcının kendi makinesi)
  +------------------------------+                +------------------------------------------+
  | Android kaynakları           |                | eren-servis (kullanıcı oturumunda)        |
  |  kullanım, adım, şarj        |                |  yoklayıcı: öndeki pencere, boşta, kilit  |
  |  çalan medya (dinleyici)     |                |  proje eşleme, git commit anları          |
  |  Health Connect              |                |  hesap yoklayıcı --> Steam Web API        |
  |            |                 |                |                 --> PlayStation (ertelendi)|
  |            v                 |   /gozlem      |            |                              |
  |  gözlem deposu (noBackup)  <-+----------------+--  gözlem günlüğü (<veri kökü>\kulis\)   |
  |            |                 |  Tailscale,    |     teslimden 7 gün sonra silinir         |
  |            v                 |  yalnız çekme  +------------------------------------------+
  |  gözlem motoru --> Kulis     |
  +------------------------------+
```

- Telefon PC'ye yalnız şunları yollar: kimlik, "şu sıradan sonrasını ver" imleci, kaynak anahtarları (aç, kapat,
  başlık sakla) ve silme isteği. Gözlem verisi taşıyan yukarı çerçeve şemada yoktur (§5.3).
- Yol, ajanda eşitlemesinin kullandığı yoldur: Tailscale adresi, eşleşmiş ajanda cihazının anahtarıyla imzalı
  el sıkışma (`apps/phone/docs/AJANDA.md` "Kapsam ve eşleştirme"). Yeni eşleştirme gerekmez. Bağlantı `ws://`
  olduğu için şifrelemeyi Tailscale sağlar; bugünkü ajanda kanalıyla aynı varsayım.
- PC ile eşleşmemiş telefonda (bağımsız kip) telefon kaynakları (medya, Health Connect) tam çalışır; PC ve hesap
  kaynakları "PC ile eşleşmedi" der.

## 3. Mahremiyet sözü

### 3.1 Sözün yeni hâli **[K]**

"Hiçbiri telefondan çıkmaz" tek cümlesi üç cümleye ayrılır; her biri kendi grubunun altında durur (§7.7):

| Grup | Ekrandaki cümle (`kucuk`, `kursun`) |
|---|---|
| Bu telefondan | "Bunlar telefondan çıkmaz; eşitlemeye ve asistana gitmez." |
| PC'nden | "PC'n kendi kullanımını kendi diskine yazar ve yalnız bu telefona, aranızdaki özel ağdan yollar. Telefondan PC'ye Kulis verisi gitmez." |
| Hesaplarından | "Steam'e ve PlayStation'a PC'n senin hesabınla sorar; yalnız oyun sürelerin okunur, onlara Kulis'ten veri gönderilmez." |

### 3.2 Hangi veri nerede, hangi yoldan

| Veri | Doğduğu yer | Durduğu yer | Yol | Üçüncü taraf ne görür |
|---|---|---|---|---|
| Telefon kullanımı, adım, şarj, ajanda izleri | Telefon | Telefon (`noBackupFilesDir/gozlem`) | Yok | Hiçbir şey |
| Çalan medya başlıkları | Telefon | Telefon | Yok | Hiçbir şey |
| Health Connect adım ve uyku | Telefon (Health Connect) | Telefon | Cihaz içi | Hiçbir şey |
| PC dilimleri, proje, commit anı | PC | PC'de tampon, telefonda kalıcı | PC → telefon, Tailscale | Hiçbir şey |
| Steam ve PlayStation sayaçları | Valve, Sony | PC'de tampon, telefonda kalıcı | Hizmet → PC → telefon | Hizmet, kullanıcının anahtarıyla gelen sorguyu ve PC'nin IP adresini görür |
| Steam anahtarı, PlayStation jetonu | Kullanıcı girer | PC (`<veri kökü>\kulis\gizli.json`) | Telefona gitmez | Kendi hizmeti |

### 3.3 Sözün sınırları (açıkça)

- **Asistan ve PC.** Asistan PC'de çalışır ve dosya sistemine erişebilir. Bu yüzden PC grubunun cümlesinde
  "asistan göremez" **denmez**. Verdiğimiz söz daha dardır ve sınanabilir: gözlem günlüğünü hiçbir asistan aracı,
  istem ya da özet taşımaz; ajanda deposuna (`eren.db`) girmez. Asıl koruma veriyi kaynakta küçültmektir (§4.3:
  yalnız medya sitesi ve oynatıcı başlığı "ad" olarak yazılır, başka pencere başlığı diske yazılmaz) ve PC'deki
  kopyanın kısa ömrüdür (teslimden 7 gün sonra silinir; teslim yokken en çok 60 gün).
  Telefonun anahtarına şifreleme düşünüldü, tek kullanıcılı kurulumda getirisi karmaşıklığını karşılamadığı için
  alınmadı **[?]** (§9, soru 8).
- **Bildirim erişimi.** Medya oturumlarını okumanın tek yolu bildirim dinleyicisi iznidir (§4.1); bu izin
  teknik olarak bütün bildirimleri okumaya yeter. Dinleyicinin bildirim geri çağrıları boştur **[K]** ve bunu
  bir test sabitler. İzin satırı bunu söyler: "Bildirimlerin okunmaz."
- **Play Veri güvenliği.** Yol haritası §5 madde 5'e göre "toplama" veriyi cihazdan dışarı iletmektir. Bu tasarımda
  telefon veri iletmez, alır; beyan değişmez. Health Connect için ayrı beyan formu gerekir; bildirim dinleyicisi
  için ayrı form olup olmadığı **[D?]** (§11).

### 3.4 Yayın koşulu

`KULIS.md` §15'teki koşul sürer ve genişler: üç cümlenin her biri, ilgili parçanın sahibi şunu sınamadan yayına
girmez: (a) telefondaki `/gozlem` istemcisi gözlem verisi taşıyan çerçeve üretemiyor (şema testi), (b) servisin
gözlem modülünü asistan araçları ve konuşma modülü içe aktarmıyor (bağımlılık testi), (c) dinleyicinin bildirim
geri çağrıları boş.

## 4. Kaynaklar

Her kaynak ayrı açılır, kapanır ve verisi ayrı silinir (mevcut `Kaynak` kuralı). Bozulma metinleri kaynak
satırının açıklama yerinde, `govde` `kursun` ile görünür; koçan ve halkadaki karşılıkları §7'dedir.

### 4.1 Çalan medya (telefon)

- **Ne toplanır.** Çalan medya oturumu: başlangıç, bitiş, uygulama paketi, başlık, sanatçı ya da kanal, içeriğin
  toplam süresi. Kapak görseli, oynatma konumu ve bildirim içeriği toplanmaz.
- **Nasıl.** `NotificationListenerService` bileşeni yalnız `MediaSessionManager.getActiveSessions` çağırabilmek
  için vardır (okundu: API referansı, §11). Etkin oturumların değişimi dinlenir; her denetleyicinin meta veri ve
  oynatma durumu değişiminden oturum üretilir: "çalıyor" durumuyla başlar; duraklama, durma, başlık değişimi ya
  da oturumun yok olmasıyla biter. 30 saniyeden kısa oturum atılır, aynı başlığın 3 dakikadan kısa aralı parçaları
  birleşir (halkanın dilim kuralıyla aynı).
- **Ayrıntı.** Oturum düzeyi. Hangi uygulamanın ne kadar meta veri verdiği **[D?]**: dilimin ilk adımı cihazda
  denemektir (video uygulaması, müzik uygulaması, tarayıcı; ekran açık ve kapalı).
- **Nerede.** Telefonda iki defter: `medya` (süre, uygulama; 400 gün) ve `medya-ad` (başlık, sanatçı, içerik
  uzunluğu; 90 gün; içerik uzunluğu adla birlikte silinir). Başlık saklama kapalıysa başlık ve sanatçı hiç
  yazılmaz, yalnız süre ve uygulama.
- **Saklama.** Gözlem dönemleri artık 200 ile sınırlı değildir (güvenlik sınırı 20 000); asıl sınır saklama
  süresidir. Eski dönemler `<kaynak>-donemler` arşiv tablosunda durur (en yeni 16'sı `<kaynak>-imlec`'te);
  "Kulis geçmişini sil" arşivi de siler. Ad budaması (90 gün) saat sıçramasından sonra beklemeden, sıçramadan
  önceki saate göre yapılır. Saat ileri sıçradığında bütün budamalar (ham satırlar, adlar, dönemler) güvenilen
  saate göre yapılır; sıçrama hangi yoldan fark edilirse edilsin (saatlik toplama, dinleyici yoklaması, medya
  olayı, şarj alıcısı, ajanda gözlemcisi) geçmiş silinmez.
- **Kullanıcı ne yapar.** Ayarlar'dan "Bildirim erişimi"ni açar. Yan yüklenen uygulamada Android 13+ önce kısıtlı
  ayar engeli çıkarır: Uygulama bilgisi, üç nokta, "Kısıtlı ayarlara izin ver" (ikincil kaynak, §11). Kaynak
  satırı bu iki adımı sırayla anlatır.
- **Ne zaman bozulur, Kulis ne der.**

| Durum | Metin |
|---|---|
| İzin verilmemiş | "Ne çaldığını görmem için bildirim erişimi gerekiyor. Bildirimlerin okunmaz." |
| İzin geri alınmış | "Bildirim erişimi kapandı; {tarih}'ten beri çalanlar görünmüyor." |
| Dinleyici bağlı değil (sistem ya da pil kısıtı öldürmüş) | "Dinleyici {saat}'ten beri bağlı değil; o aradan sonrası bilinmiyor." |
| Uygulama başlık vermiyor | Satır başlıksız görünür: "{uygulama}, 40 dk" |

- **Kapsam.** Dinleyicinin bağlı olduğu aralıklar (`onListenerConnected` / `onListenerDisconnected` ve saatlik
  işteki yoklama) `MEDYA` kapsamıdır; dışında "hiçbir şey çalmadı" denmez.
  - 30 saniyeden kısa dinleyici kopukluğu boşluk sayılmaz (en kısa oturumdan kısa; saklanacak oturum barındıramaz).
  - "Bilinmiyor" yalnız kaynağın ilk gözleminden sonraki kopukluklar içindir. İlk gözlemden ve geçmiş silmeden
    önceki zamanda medyanın hiçbir izi olmaz: o günler kaynak eklenmeden önceki hâliyle görünür. Kaynağın
    kapatılıp yeniden açıldığı ara "bilinmiyor"dur.
- **Mesajlaşma uygulamaları [K, kullanıcı kararı 2026-11-29].** Mesajlaşma türündeki uygulamaların medya oturumu
  (sesli mesaj) kaydedilmez: olay, ad ve uygulama satırı yazılmaz. Önceden yazılmış olan gösterilmez; diskte
  ömrü dolana ya da "Kulis geçmişini sil"e dek durur. Mesajlaşma yalnız yerleşik uygulama türü listesindeki
  paketlerle tanınır; listede olmayan mesajlaşma uygulaması elenmez.
- **Silme ve yeniden açma.** Silme ve yeniden açma sınırından önce damgalanmış medya olayı yazılmaz. Çalarken
  "Kulis geçmişini sil" yapılırsa süren oturumun kalanı yeni bir "başladı" ile kaydedilir; silinen kısmın adı ve
  bitişi yazılmaz.
- **Yazım sıklığı.** Olay üretmeyen medya geri çağrısı diske yazmaz ve hesap önbelleğini boşa düşürmez.
  Aynı bağlantının 30 saniye içindeki olaysız yoklaması depoya dokunmaz.

### 4.2 Health Connect (telefon)

- **Ne toplanır.** Adım: saatlik toplam (`StepsRecord`, `aggregate` ile; kaynaklar arası tekilleştirmeyi Health
  Connect yapar; okundu). Uyku: `SleepSessionRecord` başlangıç ve bitişi, yazan uygulamanın adı **[D?]** (kayıt
  türünün sayfası fizibilitede okunmadı). Evreler, kalp atışı ve başka sağlık verisi istenmez.
- **Nasıl.** Yalnız ön planda **[K]**: Kulis açılınca son 3 gün (ilk izinde 30 gün) yeniden okunur ve saat
  anahtarlı tabloya yazılır (son yazan kazanır). Health Connect veriyi kendi sakladığı için arka plan okuması ve
  onun ek izni (`READ_HEALTH_DATA_IN_BACKGROUND`) gerekmez. 30 günden uzun süre açılmayan Kulis'te aradaki günler
  bilinmiyor kalır.
- **Motora etkisi.** Health Connect çalışıyorsa o günün adımı oradan gelir; değilse bugünkü sensör yolu sürer.
  İkisi toplanmaz. Uyku kaydı olan gecede tahmin yerine kayıt kullanılır; "tahmini" sözü kalkar, kaynak adı
  yazılır. Puan ve evre dökümü yine yok.
- **Kullanıcı ne yapar.** İzin penceresinde adım ve uykuyu işaretler. Saatinin ya da sağlık uygulamasının Health
  Connect'e yazması kullanıcının kendi ayarıdır; hiçbir uygulama uyku yazmıyorsa uyku tahmini kalır.
- **Ne zaman bozulur.**

| Durum | Metin |
|---|---|
| Health Connect yok ya da güncel değil | "Bu telefonda Health Connect yok." (satır pasif; sensör yolu sürer) |
| İzin yok ya da geri alınmış | "Health Connect izni yok; adımlar telefonun sayacından." |
| Uyku yazan uygulama yok | "Uyku kaydı gelmiyor; uyku tahmini sürüyor." |
| Uygulama yeniden kuruldu | Geçmiş penceresi sıfırlanır (okundu); metin yok, eski günler depodan okunur |

### 4.3 PC kullanımı

- **Ne toplanır (tam liste).** Öndeki uygulamanın adı (exe adıyla), başlangıç ve bitiş anı, tanınan sitenin adı;
  ayrıca PC'nin açık (izlenen), kilitli, uykuda ve kapalı olduğu aralıklar (uyku ve kapanış Windows olay
  günlüğünden okunur). Tür (`UygulamaTuru` kodu) bunlardan türetilir.
- **Kaynakta küçültme [K].** Ham pencere başlığı bellekte işlenir; diske yalnız aşağıdakiler yazılır:
  1. `site`: tarayıcı başlığı bilinen bir kalıpla bitiyorsa sitenin adı (kapalı liste; video, müzik, mesaj ve
     sosyal siteler).
  2. `ad`: medya sitelerinde ve oynatıcılarda pencere başlığının tamamı saklanır. Bu, video ya da parça adının
     yanında o sitedeki arama sorgusunu, hesap sayfası başlığını ve oynatıcıda açılan dosya adını da kapsar;
     Spotify uygulamasında sanatçı adı da yazılır. Kullanıcı bunu kabul etti (2026-11-29); koşul:
     `eren kulis pc ac` iletisi bunu açıkça söyler (söylüyor). İstemeyen `eren kulis pc ac --basliksiz` kullanır.
  3. `proje`: başlık, proje listesindeki bir adı içeriyorsa (§4.4).
  Başka her pencere başlığı (editör, terminal, ofis, medya dışı tarayıcı sayfası) atılır. Tarayıcının gizli
  penceresi başlıktaki işaretle tanınır ve `site` ile `ad` yazılmaz. İleti kullanıcıya "yalnız Edge ve Firefox'ta
  tanınır; Chrome, Brave, Opera ve Vivaldi'nin gizli penceresinde site adı ve medya başlığı yazılır" der. Bu
  cihazda ölçülmedi **[D?]**.
- **Siteler ve aramalar (Z10; ayrı anahtar, varsayılan kapalı; `EZBER.md` §3.4).** Yalnız PC kullanımıyla birlikte
  açıkken servis tarayıcıların geçmiş dosyasının kopyasını 15 dakikada bir okur. Diske yalnız şunlar yazılır:
  `pc_ziyaret{an_ms, son_ms, alan, adet}` (kayıt edilebilir alan adı; ilk ve son ziyaret anı, ziyaret sayısı) ve
  `pc_arama{an_ms, motor, sorgu}` (kapalı listedeki arama motorunda yazılan metin). Sayfa adresi, yol, sorgu dizgesi
  ve sayfa başlığı yazılmaz; geçmişin başlığı hiç okunmaz. Başka cihazdan eşitlenmiş ve içe aktarılmış ziyaret
  sayılmaz. Sitede geçen süre ölçülmez: `pc_dilim.site` yukarıdaki kapalı listedir ve öyle kalır. Anahtar kapanınca
  okuma imleci ve kopya artıkları silinir; yazılmış kayıtlar öteki kayıtların ömrüne bağlıdır.
- **Nasıl.** Yoklayıcı 5 saniyede bir öndeki pencereyi, sürecini ve son girdiden beri geçen süreyi okur (§5.1).
  Girdi 3 dakikadır yoksa dilim son girdi anında biter (ActivityWatch'ın varsayılan eşiği; §11).
  İstisna: türü video, müzik ya da oyun olan dilimde boşta kesmesi uygulanmaz (izlerken ve oyun kumandasıyla
  oynarken klavye ve fare susar), dilim kilit, uyku ya da 6 saat sınırıyla biter.
- **Tür eşlemesi.** Servisteki tek tabloda: editör, terminal, ofis → üretkenlik; tarayıcı → `site` kuralı tuttuysa
  sitenin türü, tutmadıysa tarayıcı; yolu bir oyun mağazasının kurulum klasöründen geçen süreç → oyun (klasör
  adı oyunun adıdır) **[Ö]**; kalanı diğer. Halkadaki dört grup rengi (`KULIS.md` §3.3) aynen kullanılır.
- **Nerede.** PC'de gözlem günlüğü (§5.2); telefonda `pc` defteri.
- **Kullanıcı ne yapar.** Servisi günceller ve Kulis'te "PC kullanımı" anahtarını açar. Anahtar açılana dek PC
  hiçbir şey toplamaz **[K]**; toplama isteği telefondan gelir, servis onu saklar.
- **Ne zaman bozulur.**

| Durum | Metin |
|---|---|
| Telefon eşleşmemiş | "PC ile eşleşmedi." (düğme: eşleştirme ekranı) |
| Servis eski, kanalı sunmuyor | "PC'deki servis bu kaynağı henüz tanımıyor." |
| PC'ye ulaşılamıyor (Tailscale kapalı, PC kapalı) | "PC'ye ulaşılamadı; son veri {an}." |
| Yoklayıcı çalışmıyor | "PC'de gözlem durmuş görünüyor; {an}'dan sonrası bilinmiyor." |
| PC saati telefonla 5 dakikadan çok ayrı | "PC'nin saati telefonla uyuşmuyor; iki cihazı karşılaştıran notlar bekliyor." |

- **Kapsam.** Servis kanıtlayabildiği hâli yazar: yoklayıcının çalıştığı aralık "izlendi"; uyku ve kapanış, sistem
  olay günlüğünden doğrulanabiliyorsa "uyku" ve "kapalı" **[D?]**. Bunların hiçbirine girmeyen aralık (servis
  çökmüş, yoklayıcı ölmüş) kayıtsız kalır ve telefonda bilinmiyordur. "PC kullanılmıyordu" yalnız izlendi, kilitli,
  uyku ve kapalı aralıklarında söylenebilir.

### 4.4 Projeler ve commit'ler (PC kaynağının parçası)

- **Proje listesi.** Ad ve depo kökü çiftleri. Servisin zaten tuttuğu proje listesi (`ayar.ts`, `projeler.json`)
  biçimi uygunsa oradan, değilse `<veri kökü>\kulis\ayar.json` içindeki listeden **[Ö]**. Liste boşsa bu parça
  sessizce yoktur.
- **Proje süresi.** Üretkenlik türündeki bir dilimin başlığı proje adını içeriyorsa dilim o projeye yazılır.
  Eşlenemeyen üretkenlik süresi "eşlenmedi" olarak ayrı tutulur ve gösterilir; tahminle dağıtılmaz. **İlk hafta
  ölçülecek:** üretkenlik süresinin ne kadarı bir projeye eşleniyor. Oran %70'in altındaysa ikinci bir işaret
  (ör. terminalin çalışma dizini) ayrı tasarlanır; şimdi eklenmez.
- **Commit.** 15 dakikada bir, listedeki her depoda bütün dallardan, yazarı deponun `user.email`'i olan
  commit'ler okunur. Saklanan: yazım anı, proje, tekilleştirme anahtarı (yazım anı ile konu satırının özeti;
  yeniden temellendirilen commit ikinci kez sayılmaz), "asistanla" bayrağı (ortak yazar satırı varsa). Commit
  iletisi, dosya adı ve fark saklanmaz **[K]**.
- **Dürüstlük notu.** Asistanın kullanıcı adına attığı commit'ler kullanıcının e-postasını taşır; ayırt etmenin
  tek yolu ortak yazar satırıdır. Kulis "commit" der, "senin commit'in" demez; asistanla atılanları ayrıca sayar.

### 4.5 Steam

- **Ne toplanır.** Oyun başına birikimli oynama süresi (dakika), oyunun adı ve kimliği. Resmi Web API:
  `IPlayerService/GetRecentlyPlayedGames` ve gerekirse `GetOwnedGames` (uçlar resmi sayfada; yanıt alanlarının
  adları sayfada şema olarak yok **[D?]**). Oturum başlangıcı ve bitişi yoktur.
- **Nasıl.** PC servisi 15 dakikada bir ve her açılışında sorar (günde en çok ~100 çağrı; koşullardaki sınır
  100.000, sayfa eski **[D?]**). Sayaç değiştiyse bir örnek yazar: an, toplam, bir önceki başarılı sorgunun anı.
  Günlük süreyi telefon türetir (§6.3).
- **PC'de oynanan oyun.** PC'de oynanan Steam oyunu zaten PC diliminde saatiyle görünür. Aynı aralıktaki Steam
  farkından PC'nin oyun dilimleri düşülür; kalan başka cihazda oynanmıştır ve konsol izinde çizilir (§6.4).
- **Kullanıcı ne yapar.** Steam'den Web API anahtarı alır, profilinde oyun ayrıntılarını herkese açık yapar
  (yoksa yanıt boş döner; Valve wiki), PC'de `eren kulis steam` ile anahtarı ve hesap kimliğini girer.
- **Ne zaman bozulur.** Anahtar geçersiz: "Steam anahtarı kabul edilmedi." Yanıt boş: "Steam oyun ayrıntıların
  gizli görünüyor; profil ayarından açılabilir." PC kapalı kaldıysa süre kaybolmaz (sayaç birikimlidir), yalnız
  saati belirsizleşir: "{oyun}: {an1} ile {an2} arasında bir yerde {sure}."

### 4.6 PlayStation **[?]**

- **Bulgu.** Resmi genel API bulunamadı **[D?]**. Gayriresmî yol (Android uygulamasının tersine mühendisliği)
  oyun başına birikimli süre (`playDuration`) ve son oynama anı verir, yalnız PS4 ve PS5 başlıkları için; oturum
  yoktur. Ayrı bir uçtan "şu an oynuyor" bilgisi okunabilir.
- **Risk (kullanıcı henüz duymadı).** Bu yolu kullanan kütüphanenin kendi belgesi aşırı kullanımın geçici ya da
  **kalıcı hesap yasağına** yol açabileceğini söyler ve ayrı hesap önerir. 2021'de Sony, üçüncü taraf bir oyun
  süresi sitesiyle ilişkilendirdiği hesapları yasakladı (haber, §11). Tek hesap, düşük sıklık, yalnız kendi verin:
  risk düşük ama sıfır değil. Yasak kalıcı olursa kaybedilen, hesaptaki satın alınmış oyunlar ve kupalardır;
  kazanılan, Kulis'te oyun dakikalarıdır. Denge bu yüzden kullanıcının kararıdır.
- **Öneri.** Sıranın sonuna ertelenir. Önce risksiz bir deney: ayrı açılmış ikinci bir hesap, ana hesabın oyun
  sürelerini (arkadaş görünürlüğüyle) okuyabiliyor mu **[D?]**. Okuyabiliyorsa yalnız ikinci hesapla girilir ve
  ana hesap hiç riske girmez. Okuyamıyorsa kullanıcı ana hesapla düşük sıklığı (30 dakikada bir, günde ~50 istek;
  bilinen hız sınırı 15 dakikada 300) bilerek seçer ya da kaynak eklenmez.
- **Girilirse.** Kimlik: kullanıcı tarayıcıda PlayStation'a girer, NPSSO değerini alır ve PC'de `eren kulis
  psn-giris`'e **kendisi** yapıştırır (parola gibi gizlidir; asistan görmez, günlüğe yazılmaz). Ondan üretilen
  yenileme jetonu yaklaşık 2 ay yaşar. Model Steam'le aynıdır (birikimli sayaç); ek olarak son oynama anı
  belirsiz aralığı daraltabilir (alanın anlamı ve sayaçların gecikmesi **[D?]**, deneyle ölçülür).
- **Ne zaman bozulur.** Jetonun bitmesine 7 gün kala: "PlayStation girişi {n} gün sonra yenilenmeli." Bittiğinde:
  "PlayStation girişi doldu; {tarih}'ten sonrası bilinmiyor." Kullanıcı PlayStation sitesinden çıkış yaparsa ya
  da başka yerde yeni NPSSO alırsa jeton hemen düşer; aynı metin. Sony yolu kapatırsa: "PlayStation şu an veri
  vermiyor." Kaynak sessizce sıfır göstermez.

### 4.7 YouTube: bir kaynak değil, iki kaynağın görünümü

- **Bulgu.** Data API izleme geçmişini vermiyor (ikincil alıntı **[D?]**). Data Portability API'de izleme
  etkinliği kapsamı var ama kısıtlı kapsamdır (güvenlik değerlendirmesi, yıllık yeniden doğrulama) ve hesap ülkesi
  AB, İsviçre ya da Birleşik Krallık değilse kullanılamaz; Türkiye listede görünmüyor (arama özetinden; yetkili
  liste sayfası okunmadı). Takeout'un otomatik kazınması koşullara aykırıdır.
- **Karar [K].** Hesaba bağlanılmaz. Telefonda izlenen, çalan medya kaynağından (§4.1); PC'de izlenen, tarayıcı
  başlığının site kuralından (§4.3) gelir. İkisi Repertuvar bölümünde tek listede görünür (§7.4).
- **Kapsamadığı.** Televizyonda, konsolda ya da başka bir cihazda izlenen. Kulis bunu söylemez, çünkü bilmez;
  kaynak satırının açıklaması söyler: "Bu telefonda ve PC'nde çalanlar."
- **İsteğe bağlı, sonra [Ö].** Kullanıcının kendi indirdiği Takeout izleme geçmişi dosyasını Kulis'e elle içe
  aktarması (cihazda, tek seferlik, geçmişi doldurur). Koşul riski yoktur; ayrı küçük dilim (§8, K10).

### 4.8 Kapsam dışı (bu tasarımda yok)

Spotify Web API (çalan medya zaten kapsıyor), Xbox ve Nintendo (yalnız gayriresmî ya da doğrulanamamış yollar),
tarayıcı eklentisi (adres çubuğu; başlık kuralı yetiyor), erişilebilirlik servisiyle ekran okuma (aşırı izin).

## 5. PC servisi

### 5.1 Yoklayıcı

- **Bulgu (depodan doğrulandı).** Servis bir Windows servisi (oturum 0) değildir: Görev Zamanlayıcı görevi
  `LogonType=InteractiveToken` ile kullanıcının oturumunda `conhost --headless node` başlatır
  (`apps/phone/kurulum/gorev-kaydet.ts`, `apps/phone/docs/SERVIS.md` "Zincir"). Fizibilitedeki "oturum 0 masaüstünü
  göremez" engeli bu kurulumda yapısal olarak yoktur; ayrı bir kullanıcı ajanı kurmaya gerek kalmayabilir.
- **Doğrulanmayan [D?].** `conhost --headless` altındaki süreçten öndeki pencerenin gerçekten okunabildiği. K3'ün
  ilk adımı 10 dakikalık deneydir: pencere değiştir, kilitle ve aç, uyut ve uyandır; okunanları yaz.
- **Biçim [Ö].** Servisin (`ana`) başlattığı ayrı bir çocuk süreç: Windows'la gelen PowerShell'de, Win32
  çağrılarını (öndeki pencere, pencerenin süreci, sürecin yolu, pencere başlığı, son girdi anı) 5 saniyede bir
  yapıp yalnız değişimde ve dakikada bir nabız olarak tek satır JSON yazan betik. Gerekçe: yeni bağımlılık yok;
  yerel çağrıda bir çökme asistanı ve ajandayı taşıyan `ana` sürecini düşürmez. Seçenek: süreç içi yerel çağrı
  kütüphanesi (daha az bellek; yeni yerel bağımlılık ve çökme riski). Uygulayan ikisini ölçüp seçer; bütçe:
  ortalama işlemci %0,5'in, bellek 80 MB'ın altında. Antivirüsün gizli PowerShell betiğini izleme yazılımı sayma
  olasılığı **[D?]**.
- **Kilit, uyku, kapanış.** Kilit: öndeki süreç kilit ekranıysa ya da öndeki pencere 10 saniyedir yoksa. Uyku ve
  kapanış: nabız 90 saniyeden uzun kesildiyse servis dönüşte sistem olay günlüğünden o aralığı sınıflar (güç ve
  açılış olayları **[D?]**); sınıflayamazsa aralık kayıtsız kalır.
- **Evrensel uygulamalar.** Öndeki pencere çerçeve sürecine ait görünebilir; gerçek uygulama çocuk pencereden
  çözülür **[D?]**. Çözülemezse ad çerçevenin başlığından alınır, tür diğer olur.

### 5.2 Gözlem günlüğü

- `<veri kökü>\kulis\` altında, ajanda deposundan (`eren.db`) ayrı **[K]**: `gunluk\` (yalnız eklenen kayıtlar),
  `durum.json` (sıra sayacı, günlük kimliği, kaynak anahtarları, telefonun teslim aldığı son sıra), `gizli.json`
  (Steam anahtarı, PlayStation jetonu; hiçbir günlüğe ve hata metnine girmez, Telegram jetonundaki kuralla aynı).
- Her kayıt tek artan bir sıra numarası taşır. Biçim **[Ö]**: günlük dosya başına satır satır JSON; depolama
  portu üzerinden SQLite de olabilir (`depo.ts` "tek `node:sqlite` kullanıcısı" kuralını bozmadan).
- **Ömür [K].** Telefonun teslim aldığı kayıt 7 gün sonra silinir. Teslim alınmayan kayıt en çok 60 gün bekler,
  sonra en eskiden düşer; telefonda o aralık bilinmiyor olur. 60 gün kuralı durum dosyası olmadan da işler.
  Teslim, kanalın `iste` çerçevesidir (§5.3; K4 servis ucu 2026-12-03). Uzun süreli geçmişi yalnız telefon tutar
  (400 gün, `HAM_SAKLAMA_GUN`).
- **Dayanıklılık.** `durum.json` yok, boş ya da bozuksa günlük sıfırlanmaz: sayaç ve dizin gün dosyalarından
  yeniden kurulur, günlük kimliği yenilenir, teslim geçmişi boşalır. Yazmalar diske boşaltılır (`fsync`); yarım
  kalan son satır sonraki kaydı bozmaz.
- **Artıklar.** Geçici dosya artıkları (`durum.json.*.tmp`, `gunluk\*.tmp`) açılışta ve saatlik işte, özellik
  kapalıyken de süpürülür; silinemeyen dosya atlanır ve yüklemeyi durdurmaz. Özellik kapalıyken `durum.json`'da
  PC izi (açık dilim) kalmaz: servis açılınca denetim noktası günlüğe geçirilir, durum boşaltılır.
- **Telefondan silme (K4).** Kanalın `sil` çerçevesi PC'de duran kayıtları ve kaynak açıksa açık dilimi siler;
  günlük kimliği ve sıra sayacı kalır (telefonun imleci geçerli). Elle bozulmuş günlük kimliği kanalda yenilenir.
- **Elle silme.** Silme komutu yok. Koşul: `eren kulis pc kapat`; `eren kulis durum` çıktısında Yoklayıcı satırı
  "çalışmıyor" olana dek bekle (erken silinirse servis son açık kaydı yeniden yazar); sonra önce `gunluk`
  klasörünü, sonra `durum.json`'u sil.
- Açık dilim en çok 15 dakikada bir kesilip yazılır; telefon bitmemiş bir oturumun yazılmış kısmını görür, motor
  bitişik parçaları birleştirir.
- İşletim: `eren kulis durum` (kaynaklar, son kayıt, bekleyen kayıt sayısı; içerik göstermez), `eren kulis steam`,
  `eren kulis psn-giris`, `eren kulis sil`. `eren kulis durum` Yoklayıcı satırında dört durum söyler: çalışıyor,
  çalışmıyor, "durmayı bekliyor" (anahtar kapalı ama servis henüz uygulamadı), "bilinmiyor" (durum dosyası
  okunamadı). Servis günlüğüne yalnız sayı taşıyan yeni olaylar düşer: `gunluk_yeniden_kuruldu`,
  `pc_artigi_kapandi`, `artik_supuruldu`.

### 5.3 Kanal: `/gozlem` **[K; servis ucu yapıldı 2026-12-03]**

Tel sözleşmesi `apps/phone/docs/GOZLEM.md`'dedir (çerçeveler, sınırlar, hatalar, istemci akışı, vektörler); bu
bölüm kararları ve gerekçelerini tutar. Şemalar `apps/phone/protocol/src/gozlem.ts`, servis ucu
`apps/phone/server/src/gateway-gozlem.ts` ve Kulis modülünün `gozlem` yüzü. Telefondaki istemci ve `PC` defteri
K4'ün kalan yarısıdır.

- **Karar.** Tek porttaki ağ geçidine dördüncü yol: `/gozlem`, kendi sürüm sabitiyle (`GOZLEM_SURUMU` = 1; Z10'da
  2, servis 1 ve 2'yi kabul eder).
  `ajanda` kapsamındaki cihaza açıktır (`GOZLEM_KAPSAMLARI`); kimlik aynı cihaz anahtarıdır. İmza metninin öneki
  `eren-gozlem-auth-v1`, satırları `kanal:gozlem`, `kapsam:ajanda`: ajanda imzası burada, buradaki orada geçmez.
  Yeni eşleştirme yoktur (`pair_request` bu yolda tanınmaz).
- **Reddedilen seçenek.** Çerçeveleri `/ajanda`'ya eklemek. Sözleşme kuralına göre çerçeve eklemek sürüm
  artışıdır (v4); v3 daha canlıya kurulmadı. Ayrıca gözlem verisi ajanda eşitlemesiyle aynı şemaya, aynı
  uyarlamaya ve Rust kanalına girerdi; "eşitlemeye gitmez" sözü bulanırdı. Ayrı kanalın bedeli telefonda ikinci
  bir kısa el sıkışmadır (Kotlin'de, Rust'a girmeden).
- **Akış.** `hello{device_id, client_nonce}` → `auth_challenge` → `auth_response` →
  `welcome{gunluk_id, son_sira, server_time_ms, kaynaklar}` → `iste{gunluk_id, sonra_sira, azami?}` →
  `parca{gunluk_id, kayitlar, son_sira, devami}` (yinelenir; boş ve `devami` yanlış parçada biter) → telefon
  kapatır. Öteki yukarı çerçeveler: `ayar{kaynak, acik, basliklar?}` ve `sil{kaynak?}`; ikisine de
  `tamam{islem, kaynaklar}`. Ret `error{code}` + kapanış. PC'de günlük yoksa `gunluk_id` `null`, parça boş, dosya
  oluşmaz. Telefon bir yanıtı beklemeden ikinci istek yollamaz (servis en çok 4 bekleyeni kabul eder; istemcinin
  okumadığı yanıt 1 MiB'ı aşmışken yeni iş başlamaz, bağlantı kapanır: okumayan istemci paylaşılan süreçte belleği
  büyütemez). `ayar` kanal genelinde dakikada en çok 10'dur (her biri yoklayıcıyı başlatıp durdurabilir).
- **Değişmezler [K].** (1) Yukarı çerçevelerin hiçbiri serbest metin ya da gözlem verisi taşıyamaz: her metin alanı
  sabit biçimli kimlik ya da kapalı listedir, dizi ve iç içe nesne yoktur, şema katıdır (protokol testi şemanın
  yapısından sabitler). (2) `gunluk_id` değişmişse telefon imlecini 0'a çeker ve baştan çeker; kayıtları kimlikle
  (`sira` dışındaki bütün alanlar, `gozlemKaydiAnahtari`) tekilleştirerek ekler ve **hiçbir kaydı atmaz**: PC'nin
  artık tutmadığı geçmiş telefonda kalır (karar aşağıda). (3) Parça en çok 500 kayıt ve kayıtları en çok 256 KiB.
  (4) `iste` teslim onayıdır: kimlik tutuyorsa ve `sonra_sira` PC'nin verdiği son sırayı aşmıyorsa `sonra_sira`'ya
  kadar olanlar teslim alınmış sayılır; değilse onay yoktur, imleç 0'dır (sayacı aşan imleç, telefon hatası ya da
  geri yüklenmiş yedek, sonradan yazılacak ve hiç gönderilmemiş kayıtları onaylardı). Telefon bir parçayı ve yeni
  imleci kalıcı yazmadan sonraki `iste`'yi yollamaz. (5) Ekleme hatasından sonra sıra numaralarında boşluk olabilir;
  telefon sıranın yoğun olduğunu varsaymaz. Bozuk günlük satırı (tam sayı olmayan ya da çift sıra, şemaya uymayan
  kayıt) kanalı tıkamaz: atlanır, imleç onu geçer, günlüğe hata düzeyinde sırası ve alan adı yazılır. (6) PC kaydı
  yazıldıktan sonra değişmez; aynı kimlikli iki kayıt aynı kayıttır.
- **İstemci kuralları (telefon istemcisiyle kesinleşti; ayrıntı `GOZLEM.md` "Bağlantı ve kimlik").** "Aynı PC"
  PC'nin açık anahtarıyla tanınır, `device_id` ile değil (yeniden eşleşme imleci ve kuyruktaki `sil`/`ayar`'ı
  korur; başka anahtar yeni PC'dir); telefon sıkıştırma istemez ve 1 MiB'ı aşan mesajda keser: servis
  sıkıştırmaya dayanmaz, en büyük aşağı çerçevesi 320 KiB'dır.
- **Karar (2026-12-03): telefon, PC'nin artık tutmadığı geçmişi kaybetmez.** Eski değişmez 2'de kimlik yenilenince
  telefon PC defterinin tamamını (400 güne kadar) atıp PC'den en çok 60 günü geri alırdı. Yerine: telefon PC'nin
  tuttuğunu yeniden çeker ve kendi defteriyle birleştirir, daha eskisini korur. Uygulama biçimi zaman aralığı değil
  kayıt kimliğidir: PC kayıtları zamana göre değil sıra ve yazılış gününe göre siler, durum dosyası kaybolunca neyi
  sildiğini de bilmez; "PC'nin tuttuğu aralık" kesin verilemez, sınırdaki kayıtlar kaybolurdu. Kimlikle birleştirme
  aynı sonucu (PC'nin tuttuğu aralık PC'deki hâliyle, öncesi telefonda) sunucudan bilgi istemeden ve kesin verir.
  Telefonun yerelde sildiği kaydın baştan çekmede geri gelmemesi için kullanıcının silme isteği kalıcı kuyruktadır
  ve bağlantıda `iste`'den önce `sil` olarak gider.
- **Teslim ve ömür.** Teslim alınan kayıt 7 gün sonra, teslim alınmayan en çok 60 gün sonra silinir (§5.2). `sil`
  günlük kimliğini ve sayacı değiştirmez; kaynak açıksa açık dilimi de atar (silme anından öncesi bir daha yazılmaz).
  Teslim onayı ve `sil` cihaz başına değil, PC günlüğünündür: birden çok ajanda cihazı eşleşmişse (depo buna izin
  verir) birinin onayı ötekini beklemez, ötekinin almadığı kayıt da 7 gün sonra silinir. Günlük tek telefonun
  teslim tamponudur; kabul edilen sınır `GOZLEM.md` "Birden çok ajanda cihazı"nda.
- **Mahremiyet (§3.3, §3.4 b).** Kanal modülünü yalnız gateway, Kulis'i yalnız `ana` içe aktarır; asistan araçları,
  köprü ve konuşmanın içe aktarma kapanışında ikisi de yoktur (test). Kayıtlar yalnız `/gozlem` bağlantısına yazılır:
  `eren.db`'ye girmez, servis günlüğüne yalnız sayı, kod, şema alan adı ve cihaz kimliği, hataya yalnız hata türü yazılır;
  geçici kökte gerçek soketle uçtan uca test `eren.db` dosyasını ve günlüğü tarar.
- **Kayıt türleri.**

| Tür | Alanlar | Not |
|---|---|---|
| `pc_dilim` | `bas_ms`, `bit_ms`, `uyg`, `ad`, `tur`, `site?`, `proje?`, `baslik?`, `sanatci?` | `tur` motorun `UygulamaTuru` kodu (açık küme, `^[a-z_]{1,32}$`); bilinmeyen kod "diğer" okunur |
| `pc_hal` | `bas_ms`, `bit_ms`, `hal` (`izlendi`, `kilitli`, `uyku`, `kapali`) | PC kapsamı bundan kurulur |
| `commit` | `an_ms`, `proje`, `anahtar`, `ortak` | `ortak`: asistanla atıldı |
| `sayac` | `kaynak` (`steam`, `psn`), `oyun`, `ad`, `an_ms`, `toplam_dk`, `onceki_an_ms`, `son_oynama_ms?` | Yalnız sayaç değişince; aralık `(onceki_an_ms, an_ms]` |
| `oturum` | `kaynak`, `oyun`, `ad`, `bas_ms`, `bit_ms`, `pay_ms` | Yalnız "şu an oynuyor" yoklamasıyla (K10); `pay_ms` uçların belirsizliği |
| `kaynak_hali` | `kaynak`, `an_ms`, `hal`, `bitis_ms?` | `calisiyor`, `giris_gerekli`, `giris_bitiyor`, `erisilemiyor`, `kapali` |

Her kayıt ayrıca `tip` ve `sira` taşır; ad ve başlık alanları en çok 200 karakter. Bugün yalnız `pc_dilim` ve
`pc_hal` üretilir; öteki dördü şemada vardır, üreticileri K6, K7, K10'dadır.

- **Ne zaman çekilir.** Gözlemin kendi saatlik işinde (`GozlemIsi`), ağ varsa; ve Kulis açılınca, son çekme
  2 dakikadan eskiyse. Kulis açılışta eldekini çizer, çekmeyi beklemez (mevcut kural); yeni veri gelince yeniden
  çizer.
- **Saat farkı.** `welcome.server_time_ms` ile telefon saati arasındaki fark her çekmede saklanır. 30 saniyenin
  altı yok sayılır; 5 dakikanın üstünde PC kaynağı "saat uyuşmuyor" notu alır ve iki cihazı karşılaştıran hesaplar
  o günleri saymaz. PC'nin zaman damgaları düzeltilmeden saklanır.

## 6. Motorun veri modeli

Hepsi `android/.../gozlem/` içinde, saf Kotlin; adlar öneridir **[Ö]**, kurallar kesindir.

### 6.1 Kaynak ve cihaz

- `Kaynak`'a beş değer: `MEDYA`, `SAGLIK`, `PC`, `STEAM`, `PSN`. Her birine `yer`: `TELEFON`, `PC`, `HESAP`
  (kaynaklar bölümünün grubu).
- `IzinDurumu`'na uzak kaynak hâlleri: `PC_ESLESMEDI`, `PC_SUNMUYOR`, `GIRIS_GEREKLI`. `KaynakDurumu`'na
  `sonVeriMs` (kaynağın en yeni kaydı) ve `not` (ulaşılamıyor, giriş bitiyor, saat uyuşmuyor, dinleyici bağlı
  değil). `calisiyor` tanımı aynı kalır: açık ve izinli.
- Yeni `Cihaz`: `TELEFON`, `PC`, `KONSOL`. Halkalar cihaza, renkler türe göredir.
- `Defter`'e: `MEDYA`, `PC` (dilim, hâl, commit), `HESAP` (sayaç, oturum). Health Connect saatleri defter değil
  tablodur (aynı saat yeniden yazılır). Uzak defterler de `noBackupFilesDir/gozlem` altındadır; yedek ve cihaz
  aktarımı dışında kalır.

### 6.2 Yeni gün tipleri

- `CihazDilimi(cihaz, basMs, bitMs, kimlik, ad, tur, site?, proje?)`: PC ve konsol dilimleri. Telefonun
  `EkranDilimi`'si değişmez.
- `MedyaOturumu(basMs, bitMs, cihaz, kaynakAdi, baslik?, sanatci?, tur)`: telefonda dinleyiciden, PC'de `baslik`
  taşıyan dilimden.
- `BelirsizSure(aralik, dakika, kaynak, ad)`: saati bilinmeyen süre (§6.3).
- `CalismaBlogu(basMs, bitMs, proje?, elAlma)`: §7.6'daki notun birimi.
- `GunHalkasi`'na: `pcDilimleri`, `konsolDilimleri`, `belirsizOyun`, `medya`, `commitler`, `calismaBloklari`,
  `uykuKaydi` (kayıt mı tahmin mi). `kapsamlar` zaten kaynak anahtarlıdır; yeni kaynaklar aynı haritaya girer.
- `GunOzeti`'ne: `pcDk`, `pcCalismaDk`, `projeSureleri`, `eslenmeyenCalismaDk`, `commit`, `asistanlaCommit`,
  `oyunDk`, `oyunBelirsizDk`, `calisirkenElAlma`, `calismaDisiElAlma`. `ekranDk` telefonun ekranı olarak kalır.

### 6.3 Birikimli sayaçtan günlük süre

Adım sayacındaki düzenin aynısı (`AdimOrnegi`, `kabaAdimlar`, `adimBelirsiz`):

1. Bir `sayac` kaydı fark verir: Δ = `toplam_dk` eksi aynı oyunun önceki toplamı. İlk görülen oyun, önceki sorgu
   o oyunu içermediyse taban sayılır (fark yok). Azalan sayaç tabanı yeniler.
2. Farkın olabileceği pencere `(onceki_an_ms, an_ms]`'tir; `son_oynama_ms` anlamı doğrulanırsa pencereyi daraltır.
3. Pencere 60 dakikadan kısaysa süre o saat dilimine yazılır ve halkada dilim olarak çizilir. Uzunsa
   `BelirsizSure` olur: günün toplamına girer, saatlere dağıtılmaz.
4. Pencere gece yarısını aşıyorsa gün başına alt ve üst sınır hesaplanır: alt = max(0, Δ − öteki güne düşen
   pencere), üst = min(Δ, bu güne düşen pencere). Günün değeri pencere payıyla orantılı tahmindir, sınırlara
   kırpılır; üst eksi alt `oyunBelirsizDk`'ya eklenir.
5. `oyunBelirsizDk` günün `oyunDk`'sının onda birini aşıyorsa gün oyun için güvenilir değildir: koçan "yaklaşık"
   der, rekor ve içgörü o günü saymaz (`adimGuvenilir` kuralıyla aynı).
6. Δ pencereden uzunsa (sayaç geç güncellenmiş) pencere bir önceki kayda kadar genişletilir; yine sığmıyorsa
   bütün fark belirsizdir.

Sayaç kaynağında kapsam şudur: ardışık iki başarılı sorgu arasındaki süre kaybolmaz (sayaç birikimlidir), yalnız
saati belirsizleşir. Gün, kendisini kapsayan bir sorgu çifti varsa gözlenmiştir; sorgu zinciri hiç yoksa
bilinmiyordur.

### 6.4 Çift sayım kuralları **[K]**

1. Telefonda medya oturumu ekran dilimine süre eklemez, onu etiketler. Ekran kapalıyken çalan ses "dinleme"dir;
   ekran süresine girmez.
2. PC'nin oyun dilimleri, aynı aralıktaki Steam farkından düşülür; kalan konsol izine gider.
3. "Şu an oynuyor" oturumlarının süresi aynı oyunun farkından düşülür; kalan belirsizdir.
4. Cihazlar arası tek bir "toplam ekran" sayısı **yoktur** (cihazlar aynı anda açık olabilir; toplam yanıltır).
   Koçanlar cihaz ya da tür başınadır.
5. Health Connect çalışan günde adım yalnız oradan; sensörle toplanmaz.

### 6.5 Var olan hesaplara etkisi

- **Uyku tahmini.** Telefonun gece boyu kapalı kaldığı blok, PC ya da konsol etkinliğiyle kesişiyorsa kesişen
  kısım uyku sayılmaz. Health Connect uyku kaydı varsa tahmin hiç yapılmaz.
- **Odak blokları.** Tanım aynı kalır (telefona dokunulmayan uzun ara); anlatı o sırada PC'de ne olduğunu
  ekleyebilir.
- **Önbellek.** `ToplamaEtkisi`'ne uzak kaynakların "şu andan sonrası değişti" alanı eklenir; geç gelen PC verisi
  yalnız etkilediği günleri düşürür.
- **Boş gün.** `GunOzeti.bos` yeni kaynakların kapsamını da sayar: yalnız PC verisi olan gün boş değildir.

## 7. Ekran

Genel kural **[K]**: yeni her öğe yalnız kaynağı çalışıyorsa görünür. Yalnız telefon kaynakları açık olan Kulis,
bugünkü Kulis'le piksel piksel aynıdır (mevcut ekran görüntüsü testleri değişmeden geçer).

### 7.1 Gün halkası: iç içe cihaz halkaları

Tuval 348 × 348 dp aynı. Yarıçapı 91 dp ve üstü olan katmanlar (`KULIS.md` §5.4: uyku ve şarj, ekran izi, iş izi,
adım, etiketler) **değişmez**. İç bölge, PC ya da hesap kaynağı çalışıyorsa şöyle çizilir **[Ö]**:

| Katman | Yarıçap (dp) | Kalınlık | Çizim |
|---|---|---|---|
| Merkez gravür | 0–56 (çerçeve dahil) | | Aynı gravür, küçülmüş. Yalnız PC varsa 0–66 |
| Konsol izi | 60–68 | 8 | Dilim: "İzle ve dinle" grup rengi. Belirsiz süre: pencere boyunca `kursun` %40 taralı yay |
| PC izi | 72–86 | 14 | İzlenen ama boş: `oluk`. Dilim: grup rengi. Bilinmeyen aralık: oluk yok (kâğıt) |
| Commit | 79 | | PC izinin içinde 5 dp daire: `kagit` dolgu, 1,5 dp `murekkep` çerçeve |
| Dinleme çizgisi | 100 | 2 | Telefonda çalan medya: `murekkep` %50 kesik çizgi (ekran kapalıyken de; düz çizgi şarj çizgisinden ayırt edilemiyordu). Bilinmeyen medya aralığı: aynı yarıçapta noktalı yay (`kursun` %70, 2 dp nokta, 6 dp adım) |

- Sıra dıştan içe: telefon (eski "ekran izi"; ad değişir, ölçü değişmez), PC, konsol. Aynı açıda üst üste gelen
  yaylar aynı anı gösterir: PC'de çalışırken ele alınan telefon, dolu PC yayının hizasında kısa telefon dilimi
  olarak kendiliğinden görünür.
- Dilim kuralları aynı (30 saniyeden kısa atılır, 3 dakikadan kısa aralı aynı grup birleşir, en küçük 0,8°).
- Lejanta, yalnız ilgili katman varsa, üçüncü satır eklenir: "dıştan içe: telefon, PC, konsol", "○ commit",
  "▨ saati belirsiz", "medya bilinmiyor" (noktalı yay; yalnız medya boşluğu varsa). Öğeler metindir.
- Gün dökümü satırları cihaz adıyla başlar: "14:05–15:40 PC, {uygulama}, Oku ve üret, 1 sa 35 dk";
  "16:12 Commit, {proje}"; "21:00–10:00 arası PlayStation, {oyun}, yaklaşık 1 sa 20 dk, saati belirsiz";
  "17:00–18:10 PC bu aralıkta görünmüyor".
- Tuval küçülüp PC izi 10 dp'nin altına düşerse konsol izi çizilmez; bilgisi okuma satırında ve dökümde kalır.
- İlk kez veri gelen iç halka, izin sonrası dolma hareketiyle (`KULIS.md` §8.3) bir kez çizilir.

### 7.2 Koçanlar

Mevcut dört koçan aynen. Kaynağı çalışıyorsa iki koçan daha (en çok 2 × 3):

| Koçan | Büyük sayı | Ad | Fark satırı |
|---|---|---|---|
| PC | "4 sa 10" | "PC başında" | "en çok {proje}: 2 sa 40 dk" ya da "6 commit, 4'ü asistanla" |
| Oyun | "1 sa 20" | "oyun" (güvenilir değilse "oyun, yaklaşık") | "{oyun}" (günün en uzunu) |

- Beş koçan varsa beşincisi tam genişlikte, 72 dp yüksek; sayı solda, fark sağda.
- "Oyun" koçanı tür sayısıdır: PC'deki oyun dilimleri, konsol ve başka cihazdaki Steam süresi birlikte. Cihaz
  sayısı değildir; §6.4 madde 4 bozulmaz.
- Adım koçanının arka yüzüne kaynak satırı: "Health Connect'ten" ya da "telefonun sayacından".
- Uzak kaynak ulaşılamıyorsa sayı kalır, ad altına `kucuk`: "son veri {an}". Hiç veri yoksa "—".

### 7.3 Kadro

- Hâlâ günün en uzun 5 satırı; satır artık cihaz ve uygulamadır. Telefon satırları bugünkü gibi. PC ve konsol
  satırında adın altında `kucuk` `kursun` cihaz etiketi ("PC", "PlayStation"); simge yerine 32 dp `kagitKart`
  daire içinde adın ilk harfi (Besley) **[Ö]**. PC'den simge taşınmaz.
- Özet satırına, PC varsa, ikinci cümle: "PC'de ilk 10:02, son 19:40."
- Dokunma davranışı aynı: satırın cihazındaki halkada yalnız o uygulamanın dilimleri kalır.

### 7.4 Repertuvar (yeni bölüm, Kadro'dan sonra)

Günün izlenenleri ve dinlenenleri. Başlık "Repertuvar"; en çok 5 satır, fazlası "Hepsini göster ({n})".

- Satır 52 dp: başlık (`satirAd`, tek satır); altında `kucuk` `kursun` "{kanal ya da sanatçı} · {uygulama ya da
  site} · PC" (telefonda cihaz yazılmaz); sağda `deger` süre. Aynı başlık gün içinde yinelendiyse tek satır,
  süreler toplanır, sonuna "3 kez".
- Sıra süreye göre. Satıra dokununca halka o oturumun başına döner.
- Başlık saklama kapalıysa bölüm görünmez; hiç oturum yoksa da görünmez, yalnız medya bilinmeyen bir aralık
  varsa bölüm yalnız notla görünür: "Bu günün çalanları bilinmiyor.". Adsız satırın alt yazısı "içeriğin adı gelmedi".
- **Başlıklar başka hiçbir yere taşınmaz [K]:** hikâyeye, başlık cümlesine, nota, rekora ve haftanın afişine
  içerik adı girmez; oralarda yalnız tür ve süre geçer ("40 dakika video").

### 7.5 Okuma satırı ve hikâye

- Medya bilinmeyen aralık varsa okuma satırına "Çalan medya bilinmiyor" eki gelir; gün dökümünde aralık satırı
  "Çalan medya bu aralıkta bilinmiyor". Okumada ve dökümde medya için yalnız uygulama adı geçer ("Kısa Video
  çalıyordu"); içerik adı yalnız Repertuvar'dadır.
- Halka okuması tek satır kalır; en çok iki cihaz: "PC'de {uygulama}; telefonda {uygulama}." Konsol: "{oyun},
  PlayStation." Belirsiz yayda: "{oyun}: bu aralıkta bir yerde 1 sa 20 dk."
- Hikâyeye eklenen şablonlar (ses `KULIS.md` §10.1; saatler dokunulabilir):
  - "Öğleden sonra {sure} PC başındaydın; çoğu {proje}."
  - "{n} commit attın; ilki {saat}, sonuncusu {saat}."
  - "Akşam {sure} {oyun} oynadın." Saati belirsizse: "{sure} {oyun} oynanmış görünüyor; saati belli değil."
  - "Telefon {sure} kenardaydı; o sırada PC'de {proje}."
  - "Gece {sure} uyudun." (yalnız uyku kaydı varsa; tahminde mevcut "tahmini" cümlesi sürer)
- Cümle sayısı sınırı aynı (dolu gün 3–4). Yeni cümleler eskileri itmez; sıralama günün ayırt edici olanına göre.

### 7.6 Suflörün notları

Eşik `KULIS.md` §17'deki hâliyle geçerlidir: en az 14 gün, grup başına en az 5 gün, permütasyon sınaması ve Holm
düzeltmesi, ek koşul olarak en az %25 ve mutlak fark. Alt satır aynı: "{n} güne bakarak. Bir ilişki, sebep değil."

| Tür | Şablon | Koşul |
|---|---|---|
| Çalışırken telefon | "PC'de çalışırken telefonu saatte {a} kez eline alıyorsun; günün geri kalanında {b} kez." | Aşağıda |
| Bakışın süresi | "Çalışırken telefonu eline aldığında ortalama {dk} dakika telefonda kalıyorsun." | Betimleme: en az 14 gün ve 40 bakış; sınama yok |
| PC'nin kapanışı | "PC'den genelde {saat} civarı kalkıyorsun." | Betimleme; "kapanış saati" notunun koşullarıyla |

"Çalışırken telefon" tanımı **[K]**:

- **Çalışma bloğu:** PC izinde türü üretkenlik olan dilimlerin, aralarındaki boşluk 5 dakikayı geçmeyecek biçimde
  birleşimi; en az 25 dakika.
- **Bakış:** blok içinde telefonun ele alınması (`elAlmalar`). Yalnız iki kaynağın da gözlendiği dakikalar
  sayılır; saat uyuşmazlığı olan gün sayılmaz.
- **Günün iki değeri:** blok içinde saat başına ele alma; blok dışında, uyku ve gözlenmeyen aralıklar hariç,
  saat başına ele alma. Gün, en az 60 dakika çalışma bloğu varsa sayılır.
- **Sınama:** günler eşli olduğu için eşli (işaret çeviren) permütasyon; ek koşul en az %25 ve saatte en az 1
  ele alma fark. Karşılaştırma çubukları: "Çalışırken 2,1 kez/sa" ve "Öteki saatlerde 4,3 kez/sa" (yeni birim:
  oran).
- **Ses:** yön ne olursa olsun aynı cümle; "dikkat dağınıklığı", "kaçış", "verim" yok. Telefona bakmayı commit ya
  da biten iş sayısıyla karşılaştıran not **yazılmaz**: §17'de kaldırılan iki türle aynı nedenle yargı ima eder.

Rekorlara eklenenler **[Ö]**: "en çok commit" ve "en uzun çalışma bloğu", yalnız PC kapsamı günün en az %80'i
olan günlerde. Oyun ve izleme süresine rekor ya da seri verilmez.

### 7.7 Kulisin kaynakları (`KULIS.md` §5.11'in yerine geçer)

Üç grup; her grubun altında §3.1'deki cümle. Satır ölçüsü ve gravür düzeni aynı (72 dp, kâğıt kart).

| Grup | Kaynak | Açıklama | Sağda |
|---|---|---|---|
| Bu telefondan | Ajanda kayıtları, Telefon kullanımı, Adımlar, Şarj | Bugünkü gibi | Bugünkü gibi |
| | Çalan medya | "Bu telefonda çalan videonun ve müziğin adı. Bildirimlerin okunmaz." | "Ayarlardan izin ver" ya da anahtar |
| | Health Connect | "Saatinden ve sağlık uygulamalarından adım ve uyku." | "İzin ver" ya da anahtar |
| PC'nden | PC kullanımı | "PC'de öndeki uygulama, projelerin ve commit'lerin. Medya sitelerinin ve oynatıcıların pencere başlığı dışında başlık saklanmaz." | Anahtar; eşleşmemişse "PC ile eşleş" |
| Hesaplarından | Steam | "Oyun sürelerin. PC'n Steam'e senin anahtarınla sorar." | Anahtar; kurulmamışsa "PC'de kurulur" |
| | PlayStation | "Oyun sürelerin. Resmi olmayan bir yoldan okunur." | Anahtar; kurulmamışsa "PC'de kurulur" |

- "Çalan medya" ve "PC kullanımı" satırlarının altında ikinci anahtar: "Video ve müzik adlarını sakla". Kapalıyken
  yalnız süre ve uygulama saklanır; kapatmak eski adları silmez, silme ayrı eylemdir.
- Uzak satırın açıklama altında durum satırı: "Son veri 14:05" ya da §4'teki bozulma metni.
- PC ve hesap grupları, içlerindeki hiçbir kaynak açık değilse tek satıra kapanır ("PC'nden: kapalı") **[Ö]**.
- Hesap anahtarları telefonda girilmez; satır yalnız PC'deki komutun adını söyler.
- "Kulis geçmişini sil" onayına ikinci satır: "PC'de bekleyen kopya da silinsin" (işaretli gelir). PC'ye
  ulaşılamazsa silme isteği kalıcı kuyruğa girer ve metin bunu söyler: "PC'deki kopya ilk bağlantıda silinecek."
- İzin akışı: bildirim erişimi `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS` ile açılır, dönüşte yeniden
  okunur (kullanım erişimindeki düzenle aynı). Health Connect izni kendi izin sözleşmesiyle istenir; Health
  Connect yoksa satır pasiftir.

### 7.8 Küçük ekranda yoğunluk

- Sayfa sırası: Baş, Hikâye, Halka, Koçanlar, Plan ve gerçek, Kadro, **Repertuvar**, Notlar, Rekorlar, Afiş,
  Kaynaklar. Eklenen tek bölüm Repertuvar'dır.
- Sabit tavanlar: koçan 6, kadro 5, repertuvar 5, not 3, okuma tek satır, lejant en çok üç satır.
- Halkada yeni bilgi dış çapı büyütmez; iç bölgeyi kullanır.
- Haftanın afişi: "Kadroda" cihazlar arası olur (yalnız ad), "Bu hafta" olgularına commit sayısı girebilir; içerik
  adı girmez.

## 8. Uygulama sırası

Alanlar: **motor** (`android/.../gozlem/`), **ekran** (`android/.../ekran/sahne/kulis/`), **köprü** (`/gozlem`
sözleşmesi ve telefondaki istemci), **PC servisi** (`apps/phone/server`, `apps/phone/kurulum`). K1, K2 ve K3
birbirinden bağımsızdır ve hemen başlayabilir.

| Dilim | Alan | Önkoşul | Bitti tanımı |
|---|---|---|---|
| **K1 Çalan medya** | motor, ekran | Yok | İlk adım cihaz denemesi: üç uygulama türünde hangi meta veri geliyor, dinleyici bir gece yaşıyor mu; sonuç §10 tablosuna yazılır. Sonra: `MEDYA` kaynağı, oturum üretimi ve kapsamı sahte denetleyicilerle sınanmış; kaynak satırı ve izin akışı; Repertuvar ve dinleme çizgisi; bildirim geri çağrılarının boş olduğunu sabitleyen test |
| **K2 Health Connect** | motor, ekran | Yok | `SAGLIK` kaynağı; adımda öncelik ve sensöre düşüş sınanmış; uyku kaydı tahminin yerine geçiyor; kaynak satırı; Health Connect'siz cihazda satır pasif; 30 günlük ilk dolum |
| **K3 PC yoklayıcı** | PC servisi | Yok | İlk adım §5.1 deneyi. Sonra: yoklayıcı, dilim üretimi, tür ve başlık kuralları, günlük, `eren kulis durum`; medya dışı ham başlığın diske yazılmadığını sabitleyen test; kendi makinede 3 gün çalışmış ve bir günün dökümü elle doğrulanmış; işlemci ve bellek ölçülmüş. Telefon gerekmez |
| **K4 Kanal** | köprü, PC servisi, motor | K3 | `/gozlem` şemaları ve vektörleri; servis ucu; telefonda istemci ve `PC` defteri; sahte servisle uçtan uca test (imleç, parça, günlük kimliği değişimi, silme kuyruğu); yukarı çerçevelerin veri taşıyamadığını sabitleyen şema testi |
| **K5 PC ekranda** | motor, ekran | K4 | `CihazDilimi`, PC özeti, kapsam, saat farkı, uyku düzeltmesi; PC izi, PC koçanı, kadro, okuma ve hikâye şablonları; yalnız telefon kaynaklı Kulis'in ekran görüntüleri değişmemiş |
| **K6 Projeler ve commit** | PC servisi, motor, ekran | K5 | Proje eşleme ve commit okuma; commit işaretleri, proje süresi, "eşlenmedi" süresi; ilk haftanın eşleme oranı ölçülüp bu belgeye yazılmış |
| **K7 Steam** | PC servisi, motor, ekran | K4 | Hesap yoklayıcı; sayaçtan güne türetme (§6.3) altı kuralıyla sınanmış; çift sayım kuralı 2; Oyun koçanı, konsol izi, belirsiz yay |
| **K8 Notlar** | motor, ekran | K5 ve en az 14 günlük veri | Üç not türü, eşli sınama, oran birimi; iki yeni rekor |
| **K9 PlayStation** | PC servisi | §9 soru 1 ve K7 | Ayrı hesap deneyi sonuçlanmış; karar verilmişse giriş komutu, jeton ömrü uyarıları, sayaç kayıtları; sayaç gecikmesi ölçülmüş |
| **K10 Sonra** | çeşitli | | "Şu an oynuyor" oturumları; Takeout içe aktarma; proje için ikinci işaret |

Ortak dosyalar: `Kaynak` ve `Defter` enum'ları (`GozlemTipleri.kt`, `GozlemDeposu.kt`) K1, K2 ve K4'te birer satır
büyür; paralel dilimler ayrı satır ekler. Yeni kaynakların tercih ve defter dosyaları yedek dışı kural dosyasına
(`res/xml/kulis_veri_kurallari.xml`) eklenir. Manifest (dinleyici servisi, Health Connect izinleri ve gerekçe
etkinliği **[D?]**), derleme dosyası (Health Connect istemci kitaplığı) ve ağ geçidindeki yol dağıtımı yol
haritasındaki ortak dosya sırasına girer.

## 9. Kullanıcının karar vermesi gerekenler

| # | Soru | Öneri | Karar |
|---|---|---|---|
| 1 | **PlayStation: ana hesap mı, ayrı hesap mı, erteleme mi?** Gayriresmî girişi kabul ettin, ama şunu o gün bilmiyordun: bu yol kalıcı hesap yasağıyla sonuçlanabiliyor (§4.6); kaybedilecek olan satın alınmış oyunlar ve kupalar | Ertele. Önce ayrı hesapla deney; ana hesabın sürelerini okuyabiliyorsa yalnız onunla gir. Okuyamıyorsa kararı o zaman, riski bilerek ver | Öneri kabul (2026-11-29) |
| 2 | **PC toplayıcı: ActivityWatch mı, kendi küçük yoklayıcımız mı?** | Kendi yoklayıcımız. Servis zaten kullanıcı oturumunda çalışıyor, ayrı kurulum gerekmiyor ve başlığı kaynakta süzebiliyoruz; ActivityWatch pencere başlıklarını kendi veritabanında tutar (saklama süresi ve silme denetimi bizde değil; ayrıntısı [D?]). §5.1 deneyi başarısız olursa ActivityWatch yedek yoldur | Öneri kabul (2026-11-29) |
| 3 | **YouTube: medya dinleyicisi ve PC başlığıyla yetinelim mi?** Televizyonda ve konsolda izlenen görünmez | Evet. Hesap yolu büyük olasılıkla Türkiye'de kapalı ve pahalı bir denetim istiyor. İstersen sonra Takeout dosyasını elle içe aktarma eklenir | Öneri kabul (2026-11-29) |
| 4 | **Bildirim erişimi iznini verir misin?** İzin geniştir; yalnız "ne çalıyor" için kullanılır, bildirimler okunmaz | Evet; izin satırı bunu açıkça yazar ve test sabitler | Öneri kabul (2026-11-29) |
| 5 | **Video ve müzik adları ne kadar saklansın?** | Varsayılan açık (görmek istediğin bu); adlar 90 gün sonra silinsin, süre ve tür 400 gün kalsın | Öneri kabul (2026-11-29) |
| 6 | **PC kapalıyken oynanan oyunun saati belirsiz kalır; kabul mü?** Seçenek: telefon da Steam'e sorsun | Kabul. Telefona üçüncü taraf bağlantısı eklemeyelim; süre kaybolmuyor, yalnız saati belirsiz | Sorulmadı; öneriyle ilerleniyor, geri alınabilir |
| 7 | **Asistanın attığı commit'ler sayılsın mı?** | Sayılsın, ayrı gösterilsin ("6 commit, 4'ü asistanla") | Sorulmadı; öneriyle ilerleniyor, geri alınabilir |
| 8 | **PC'deki kopya: teslimden 7 gün sonra silinmesi yeterli mi, şifreleme ister misin?** Asistan PC'de dosyalara erişebilir | Yeterli. Ham başlık zaten yazılmıyor; şifreleme şimdilik yok | Öneri kabul (2026-11-29) |
| 9 | **Hangi klasörler "proje" sayılsın?** | Servisin proje listesiyle başla; eksik olanı sen eklersin | Sorulmadı; öneriyle ilerleniyor, geri alınabilir |
| 10 | **Health Connect'e uyku yazan bir saatin ya da uygulaman var mı?** (bilgi) | Yoksa uyku tahmini aynen sürer; kaynak yine adım için işe yarar | Sorulmadı |

Not (2026-11-29): medya sitelerinde ve oynatıcılarda başlık "ad" olarak yazılır (§4.3); kullanıcı bunu ayrıca kabul etti.

2026-11-29: kullanıcı 1-5 ve 8 için önerileri kabul etti. Sonuç: PlayStation ertelendi (K9 ayrı hesap deneyine kadar başlamaz); PC için kendi yoklayıcımız yazılıyor; YouTube için hesap yolu yok, medya dinleyicisi ve PC başlığı; bildirim erişimi izni verilecek; adlar 90 gün, süre ve tür 400 gün saklanır; PC'deki kopya teslimden 7 gün sonra silinir, şifreleme yok. K1 ve K3 başladı; K2, K1'in ardından.

## 10. Riskler ve dilimlerin ilk adımında ölçülecekler

| Dilim | Doğrulanmamış | Nasıl ölçülür | Tutmazsa |
|---|---|---|---|
| K1 | Video ve müzik uygulamaları medya oturumunda başlık ve kanal veriyor mu; ekran kapalıyken oturum sürüyor mu | Cihazda üç uygulamayla 10 dakika | Başlıksız satır; YouTube için telefonda yalnız süre kalır |
| K1 | Üreticinin pil kısıtı dinleyiciyi öldürüyor mu; sistem yeniden bağlıyor mu | Bir gece bırak, kapsam aralıklarını oku | Kapsam boşluğu dürüstçe gösterilir; pil muafiyeti istenmez, kullanıcıya söylenir |
| K1 | Yan yüklemede kısıtlı ayar adımı bu Android sürümünde nasıl | Cihazda izin akışı | Rehber metni düzeltilir |
| K2 | Bu telefonda Health Connect'e kim adım ve uyku yazıyor | İzin sonrası kaynak adlarını oku | Sensör ve tahmin sürer |
| K3 | `conhost --headless` altından öndeki pencere okunuyor mu | §5.1 deneyi | İkinci zamanlanmış görev ya da ActivityWatch |
| K3 | Uyku ve kapanış olay günlüğünden sınıflanabiliyor mu; evrensel uygulamanın gerçek süreci çözülüyor mu; kumanda girdisi "son girdi"yi yeniliyor mu | Deney | Aralık bilinmiyor kalır; ad çerçeveden; oyun türünde boşta kesmesi zaten yok |
| K3 | Antivirüs yoklayıcıyı işaretliyor mu | Kendi makinede 3 gün | Süreç içi yerel çağrıya geç |
| K1 (2026-11-29, kod main'de; cihazda hiç çalışmadı) | **[D?]** Manifest süzgecinin değer biçimi (`dumpsys notification`); bir gecede oluşan dönemler ve boşluk saatleri (bir şey çalmıyorken süreç ölürse kapsam yalnız saatlik işle uzar, uzun "bilinmiyor" aralıkları çıkabilir); sık durum yayınlayan uygulamada yazımın seyrelmesi (`medya-imlec.tsv` değişim zamanı); çalarken silme; sesli mesajın deftere düşmemesi; 2 dp noktaların gerçek ekranda okunması; izni bugün verince önceki sayfaların eskisiyle aynı kalması; tarihi yıllar ileri alıp geri alınca geçmişin durması | Cihazda, yukarıdaki satırlarla birlikte | Noktalar okunmuyorsa adım ya da çap ayarlanır; öteki bulgularda sonuca göre düzeltilir |
| K3 (2026-11-29, kod main'de; varsayılan kapalı, canlıya kurulmadı) | **[D?]** Kilit canlı ölçülmedi (`-AralikMs 2000 -Adet 30` ile Win+L); gizli pencere tanıma (Edge ve Firefox dışında); kumanda girdisi; 3 gün ölçütü ve antivirüs | Kurulumdan sonra kendi makinede | Gizli pencere kuralı daraltılır ya da kullanıcı `--basliksiz` kullanır |
| K4 (2026-12-03, servis ucu ve sözleşme `kulis-kanal` dalında; telefon istemcisi yok) | **[D?]** Gerçek telefondan Tailscale üzerinden çekme (yalnız 127.0.0.1 gerçek soket ve sahte soketle sınandı); 60 günlük dolu günlükte ilk çekmenin süresi ve belleği; Kotlin istemcisinin vektörlerle sınanması; gönderim tamponu sınırının (1 MiB, `bufferedAmount`) gerçek sokette okumayan istemciyi kesmesi (yalnız sahte bağlantıyla sınandı) | Telefon istemcisi yazılınca cihazda, `servis.log` `gozlem_parca` satırlarıyla | Parça boyu (`azami`) küçültülür; sözleşme değişirse sürüm artar |
| K7 | Steam yanıt alanları ve sayacın güncellenme gecikmesi | Bir oyun oturumunda 5 dakikada bir sorgu | §6.3 kural 6 sıkılaştırılır |
| K9 | İkinci hesap ana hesabın sürelerini görebiliyor mu; son oynama anının anlamı; sayaç gecikmesi | Ayrı hesapla deney | Soru 1'e dönülür |

Kalıcı riskler: gayriresmî PlayStation yolu haber vermeden kırılabilir (kaynak "veri vermiyor" der, Kulis'in
gerisi etkilenmez); üretici pil kısıtları telefon kaynaklarında boşluk açar; Play beyanları (bildirim dinleyicisi,
Health Connect) yayın işini büyütür ve yayından önce güncel politika sayfasından doğrulanmalıdır.

## 11. Dayanak: fizibilite özeti ve kaynak adresleri (2026-11-29)

Fizibilite raporu geçici bir dosyaydı; tasarımın dayandığı bulgular buraya taşındı. Araştırma web araması ve
sayfa okumayla yapıldı. "Okundu": sayfanın kendisi okundu. "İkincil": başka bir kaynağın özeti. **[D?]**:
doğrulanamadı. Bu belgeyi yazarken web'e çıkılmadı; aşağıdakiler raporun bulgularıdır.

**PlayStation.** Resmi açık API bulunamadı [D?]. Gayriresmî kütüphaneler oyun başına `playDuration` (ISO 8601
süre) ve `lastPlayedDateTime` verir, yalnız PS4 ve PS5 başlıkları; oturum yok. Kimlik NPSSO ile; ondan üretilen
yenileme jetonu ~2 ay; aynı hesapta yeni NPSSO eskisini düşürür; siteden çıkış jetonu geçersiz kılar. Hız sınırı
300 istek / 15 dakika. Kütüphane belgesi yasak riskini ve ayrı hesap önerisini yazar. 2021'de bir oyun süresi
sitesiyle ilişkili hesaplar yasaklandı (haber). Sayaçların güncellenme gecikmesi, iki adımlı doğrulamanın
kütüphaneye etkisi ve bir Node kütüphanesinin bakım durumu [D?].
https://github.com/isFakeAccount/psnawp ·
https://psnawp.readthedocs.io/en/latest/_modules/psnawp_api/models/title_stats.html ·
https://www.home-assistant.io/integrations/playstation_network · https://github.com/achievements-app/psn-api ·
https://www.pushsquare.com/news/2021/08/ps5_ps4_playtime_website_encounters_turbulence_as_sony_bans_accounts

**YouTube.** Data API'nin izleme geçmişi listeleri 2016'da kapatıldı (ikincil; Google'ın değişiklik geçmişi
sayfasına erişilemedi) [D?]. Data Portability API'de `dataportability.myactivity.youtube` kapsamı var, kısıtlı
(okundu); doğrulama, güvenlik değerlendirmesi ve yıllık yenileme ister (okundu). Desteklenen ülkeler AB üyeleri,
İsviçre ve Birleşik Krallık; Türkiye listede yok (arama özetinden). Takeout zamanlı dışa aktarımı iki ayda birdir,
resmi otomasyon API'si yok.
https://developers.google.com/data-portability/user-guide/scopes ·
https://developers.google.com/data-portability/user-guide/overview ·
https://support.google.com/accounts/answer/14452558 · https://support.google.com/accounts/answer/3024190 ·
https://developers.google.com/youtube/v3/revision_history

**Android medya oturumu.** `MediaSessionManager.getActiveSessions` etkin bir bildirim dinleyicisi bileşeni ister;
değişim dinleyicisi var; denetleyiciden meta veri ve oynatma durumu okunur (okundu). Hangi uygulamanın ne verdiği
[D?]. Yan yüklemede Android 13+ kısıtlı ayar adımı (ikincil). Play'de bildirim erişimine özgü beyan formu
görülmedi, kesin değil [D?].
https://developer.android.com/reference/android/media/session/MediaSessionManager ·
https://kaspersky.com/blog/android-restricted-settings/49991 ·
https://androidauthority.com/android-15-restricted-settings-sideloading-3481098 ·
https://support.google.com/googleplay/android-developer/answer/9888170

**Health Connect.** `StepsRecord` için `aggregate` önerilir, küçük zaman dilimleriyle saatlik ayrıntı alınır
(okundu). `SleepSessionRecord` sayfası okunmadı [D?]. Android 14+ Health Connect kendi adım sayacını yazar;
Haziran 2026'dan beri cihaz adımları cihaza özel bir kaynak adına yazılır, kaynağa göre süzülürse iki ad da
verilmelidir (okundu). İzin verildiği günden 30 gün geriye okunur, yeniden kurulumda pencere sıfırlanır (okundu).
Play'de Health Connect beyan formu gerekir (okundu). İstemci kitaplığının güncel sürümü ve manifestteki gerekçe
etkinliğinin tam biçimi [D?].
https://developer.android.com/health-and-fitness/health-connect/develop/read-data ·
https://developer.android.com/health-and-fitness/health-connect/migration/fit

**Windows.** Oturum 0'daki servis kullanıcı masaüstünü göremez (Microsoft). ActivityWatch MPL-2.0'dır (okundu);
izleyiciler yerel sunucuya nabız yollar, sunucu REST sunar; boşta eşiği varsayılan 3 dakika; REST portu ve
izleyici depolarının lisansı [D?]. Evrensel uygulamalarda çerçeve süreci davranışı [D?]. Bu tasarımın eklediği ve
doğrulanmamış varsayımlar: oyun kumandasının son girdi sayacına etkisi, güç olaylarının olay günlüğünden okunması,
tarayıcı gizli penceresinin başlıktan tanınması [D?].
https://github.com/ActivityWatch/activitywatch · https://docs.activitywatch.net/en/latest/architecture.html ·
https://docs.activitywatch.net/en/latest/watchers.html ·
https://techcommunity.microsoft.com/blog/askperf/application-compatibility---session-0-isolation/372361

**Steam.** `IPlayerService/GetRecentlyPlayedGames` ve `GetOwnedGames` resmi (okundu); yanıt alanları sayfada şema
olarak yok [D?]. Oyun ayrıntıları herkese açık değilse yanıt boş (Valve wiki). Günde 100.000 çağrı sınırı (sayfa
2010 tarihli) [D?].
https://partner.steamgames.com/doc/webapi/IPlayerService · https://developer.valvesoftware.com/wiki/Steam_Web_API ·
https://steamcommunity.com/dev/apiterms

**Öteki.** Spotify Web API, Şubat 2026'dan beri geliştirme kipinde sahibin ücretli üyeliğini ister
(https://developer.spotify.com/documentation/web-api/tutorials/february-2026-migration-guide); Xbox ve Nintendo
için yalnız üçüncü taraf ya da doğrulanamayan yollar bulundu [D?].

**Depodan doğrulananlar (bu belge yazılırken okundu).** Servisin kullanıcı oturumunda çalıştığı
(`apps/phone/kurulum/gorev-kaydet.ts`, `apps/phone/docs/SERVIS.md` "Zincir"); tek portta yol başına kanal ve kanal
başına sürüm (`apps/phone/server/src/gateway.ts`); çerçeve eklemenin sürüm artışı sayıldığı ve yeteneklerin açık
küme olduğu (`apps/phone/docs/AJANDA.md` "Kararlar", "Sürüm uyumu"); motorun kapsam, birikimli adım ve belirsiz
pay kavramları (`gozlem/GunTipleri.kt`, `GozlemTipleri.kt`); içgörü eşikleri (`gozlem/Icgoruler.kt`); 400 günlük
saklama (`gozlem/GozlemToplayici.kt`); gözlemin saatlik işi ve Kulis'in bugünkü izinleri (yol haritası §5).
