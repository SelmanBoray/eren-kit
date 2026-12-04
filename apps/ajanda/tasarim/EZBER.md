# Ezber: uygulamanın kullanıcıyı kendiliğinden tanıması (tasarım)

Kullanıcının isteği (2026-12-03, kendi sözüyle): "benim hakkımda herşeyi ben söylemeden bilip oraya not edecek
analizleyecek özellikler eklemeni istiyorum". Bu belge o isteğin tasarımıdır: uygulamanın kullanıcı hakkında neyi,
hangi kanıtla "bildiği"; bunun için hangi yeni kaynakların neyi topladığı; mesajlaşma bildirimlerinden planların
ajandaya nasıl kendiliğinden girdiği; "Eren de okusun" yolunun neyi, hangi kanaldan, hangi bedelle taşıdığı; yeni
gerçeğe göre yeniden yazılan mahremiyet sözü; Play ve bağımsız kip; ekran; dilimler. Kod içermez.

Özelliğin adı **Ezber**: suflör oyunu ezberler; Kulis'in "Öğreniyor" durumu zaten "Suflör ezberliyor" der
(`KULIS.md` §6). Ezber, suflörün zamanla oyuncu hakkında ezberlediklerinin durduğu sayfadır.

Kullanıcı kararları (2026-12-03) **[K]**:

1. **Çözümleme melez.** Temel çözümleme (rutinler, ilgiler, değişimler) telefonda. Ek olarak **varsayılan kapalı**
   bir anahtar, "Eren de okusun": açıkken günün özeti PC'deki asistana gider, asistan daha derin notlar yazar.
   Kullanıcıya anahtar açıkken özetin Claude'a (Anthropic) ulaştığı söylendi.
2. **Yeni kaynaklar onaylı:** gidilen yerler (konumdan: ev, okul, iş vb. ve orada geçen süre; arka plan konum izni,
   pil etkisi ölçülecek); bildirim sayıları (hangi uygulamadan, hangi kişiden, kaç tane); PC'de ziyaret edilen
   **bütün** sitelerin adları ve arama konuları; Health Connect uyku ve adım (K2 olarak zaten planlı).
3. **Bildirim içeriği okunsun, plan varsa ajandaya kendiliğinden eklensin** (kullanıcının sözü: "bildirimleri de
   okusun yapılan bir plan varsa otomatik eklesin").
4. **Sonuçlar Kulis'te ayrı bir sayfada birikir;** ajandaya dönüşebilecek şeyler (ör. her salı aynı saatte aynı yer)
   onayına sunulan öneri olarak gelir. Bildirimlerde bulunan planlar ise (3) kendiliğinden eklenir.

## 0. Nasıl okunur

- **[K]** kesin karar; yanında "(kullanıcı, tarih)" yazıyorsa kullanıcınındır, yoksa bu belgenin tasarım kararıdır.
  **[Ö]** öneri: uygulayan değiştirebilir, değiştirdiğini yazar. **[?]** kullanıcının kararı gerekir (§11); iş o
  maddede önerilen varsayılanla ilerler. **[D?]** doğrulanmadı: belge bunu olgu gibi kullanmaz; ilgili dilimin ilk
  adımı onu ölçmektir (§10). Bu belge yazılırken web erişimi yoktu: Play politikasıyla ilgili her yeni iddia
  **[D?]**'dir; yalnız `YOL-HARITASI.md` §5'te "R" (resmi kaynakla doğrulandı) diye geçenler oradan aktarılır.
- `KULIS.md` ve `KULIS-KAYNAKLAR.md`'nin ekidir: belirteçleri, anlatı sesini (`KULIS.md` §10.1), eşik kuralını
  (`KULIS.md` §17) ve "bilinmeyen bilinmiyordur" kuralını (`KULIS-KAYNAKLAR.md` §1, karar 3) devralır. Görsel dil
  `DEFTER.md`'nin kâğıt dilidir; Defter 2026-12-03'te geri alındığından bu dil artık yalnız Kulis'in ve Ezber'indir
  (Sahne yüzleri `SAHNE.md` ile çizilir; `DEFTER.md` başındaki not).
- Örnek cümlelerde gerçek ad yoktur: `{kişi}`, `{konuşma}`, `{yer}`, `{uygulama}`, `{site}`, `{etkinlik}` yazılır.
- Dilimler **Z1–Z12**'dir (§9). `K1–K10` `KULIS-KAYNAKLAR.md`'nin, `D1–D8` ve `E1–E8` yol haritasının dilimleridir.
- Bu belgenin değiştirdiği eski kararlar §6.3'te, eski belgelere düşülecek düzeltmeler §12'dedir. Eski belgeler bu
  belge yazılırken değiştirilmedi.

## 1. Kararlar tek bakışta

| Parça | Karar | Nerede çalışır | Ne saklar | Telefondan çıkar mı |
|---|---|---|---|---|
| Ezber motoru | **[K]** Var olan ve yeni kaynaklardan madde üretir (§2) | Telefon | Maddeler ve kullanıcının işaretleri | Yalnız "Eren de okusun" açıkken, özetin içinde |
| Yerler | **[K]** Konum örnekleri → durak → yer (§3.1) | Telefon | Ham örnek 14 gün; ziyaret 400 gün; yer merkezi silinene dek | Koordinat **hiçbir zaman**; yer adı ve süre yalnız özette |
| Bildirim sayıları | **[K]** Yeni ve ayrı bildirim dinleyicisi (§3.2) | Telefon | Uygulama ve konuşma başına sayılar; konuşma adı 90 gün | Yalnız özette (kişi adları varsayılan takma adla) |
| Bildirimden plan | **[K]** Mesaj metni bellekte okunur, kuralla plan aranır, metin atılır (§4) | Telefon | Yalnız çıkarılan plan ve kökeni | Plan ajanda kaydı olur ve **her kayıt gibi** eşitlenir; mesaj metni hiçbir yere gitmez |
| PC siteleri ve aramaları | **[Ö]** Tarayıcı geçmişinden alan adı ve arama sorgusu; pencere başlığı yine atılır (§3.4) | PC servisi | Alan adı 400 gün, sorgu 90 gün (telefonda) | PC → telefon (`/gozlem`) |
| Health Connect | **[K]** K2 aynen; Ezber yalnız tüketir (§3.5) | Telefon | K2'deki gibi | Yalnız özette |
| Eren de okusun | **[K]** (kullanıcı, 2026-12-03) Varsayılan kapalı. **[Ö]** Ayrı kanal `/ozet` (§5) | Telefon → PC → asistan | PC'de özet 30 gün, notlar silinene dek | Evet: özet PC'ye ve asistanın model sağlayıcısına |
| Öneriler (fiş) | **[K]** (kullanıcı) Rutinden ve Eren'den gelen her şey onaya sunulur (§8.3) | Telefon | Fiş ve kararı | Onaylanınca ajanda kaydı olur |

Beş yapısal karar:

1. **Telefonda düşünür [K].** Bütün çözümleme, eşik ve madde üretimi telefondaki motordadır (`gozlem/` yanında yeni
   `ezber/` paketi). Model yoktur; kurallar ve sayım vardır. Gerekçe: bağımsız kipte ve Play sürümünde asistan yok;
   özellik onsuz da tam çalışmalı.
2. **Yukarı veri yalnız ayrı, açık rızalı bir kanaldan gider [K].** `/gozlem`'in "yalnız çekme" değişmezi
   (`GOZLEM.md` "Kararlar", şema testi `protocol/test/gozlem.test.ts`) **aynen kalır**. Eren'e giden özet yeni
   `/ozet` kanalından gider; o kanal anahtar kapalıyken PC'de hiçbir şey kabul etmez (§5.3).
3. **Mesaj metni saklanmaz ve hiçbir yere gitmez [K]**, "Eren de okusun" açıkken de. Metin, bildirim geldiği anda
   bellekte okunur, plan tanıyıcıdan geçer ve atılır. Gerekçe: metin başkalarının sözüdür; onlar ne bu uygulamaya
   ne bir model sağlayıcısına rıza verdi. Kullanıcının "bildirimleri de okusun" isteği bununla karşılanır: okunur,
   saklanmaz (§4.8).
4. **Kendiliğinden yalnız plan eklenir; gerisi fiştir [K]** (kullanıcı kararı 3 ve 4'ün uzlaştırılması). Kendiliğinden
   eklenen plan hiçbir zaman var olan bir kaydı değiştirmez ya da silmez, kökeniyle işaretlidir ve tek dokunuşla geri
   alınır (§4.6).
5. **Ezber yalnız gördüğünü bilir [K].** "Her şeyi bilmek" bu belgede şu demektir: kaynakların gözlediği aralıkta
   tekrarlanan örüntüleri, eşikle sınanmış olarak söylemek. Duygu, niyet, sebep, kişilik, gözlenmeyen saat
   söylenmez (§2.6). Kullanıcının isteğiyle buradaki çelişki açıktır ve §2.6'da adıyla yazılıdır.

## 2. "Tanımak" ne üretir: Ezber maddeleri

### 2.1 Madde

Ezber'in tek çıktı birimi **madde**dir: kanıtıyla birlikte tek cümlelik bir olgu. Veri modeli **[K]**:

| Alan | Anlam |
|---|---|
| `anahtar` | Kararlı kimlik: tür + nesne + dilim, ör. `rutin.yer:Y3:sal:10:00-12:00`. Aynı örüntü yeniden hesaplanınca aynı anahtarı alır; kullanıcının işareti buna bağlanır |
| `tur` | §2.2'deki türlerden biri |
| `cumle` | Şablondan üretilmiş metin (§2.2); serbest metin yoktur |
| `dayanak` | `{gozlenen, tutan, bas_gun, son_gun}`: kaç gözlem biriminde (gün ya da hafta) bakıldı, kaçında tuttu, hangi aralıkta |
| `hal` | `taze` · `soluyor` · `eski` (§2.4) |
| `isaret` | `yok` · `dogru` · `yanlis` · `duzeltildi` (§2.5) |
| `ilk_ms`, `son_tutma_ms` | İlk eşiği geçtiği ve son tuttuğu an |

Maddeler kalıcı değildir: motor onları her gün ham defterlerden yeniden hesaplar (Kulis motorunun bugünkü düzeniyle
aynı). Kalıcı olan yalnız kullanıcının işaretleri (`ezber-isaret` tablosu) ve maddenin ilk görülme anıdır. Böylece
"Kulis geçmişini sil" maddeleri de kendiliğinden siler; işaretleri ayrıca "Ezberi sil" siler (§2.5).

### 2.2 Madde türleri ve eşikleri

Ortak koşul: maddenin dayandığı kaynak en az **14 gün** gözlenmiş olmalı (`KULIS.md` §17'deki içgörü eşiği).
"Gözlenmiş gün", kaynağın kapsamının o günün en az %80'i olduğu gündür; kapsam dışı saat sıfır sayılmaz, hesaba hiç
girmez.

| Tür | Kaynak | Kural | Şablon (`elNotu` değil, Ysabeau `govde`) |
|---|---|---|---|
| `rutin.yer` | Yerler | Aynı hafta günü, başlangıcı ±30 dk içinde, en az 45 dk süren ziyaret; gözlenen en az **4 haftanın %75'inde** ve en az 4 kez | "Salıları 10:00–12:00 arası genelde {yer}'desin." |
| `rutin.is` | Ajanda + kullanım | Aynı hafta günü ve saat dilimine düşen biten iş türü ya da kaydın başlığı; aynı eşik | "Perşembe akşamları genelde {tur} işini bitiriyorsun." |
| `yer.sure` | Yerler | Adlı her yer için son 7 günün toplamı; betimleme, eşik yok (yalnız ortak koşul) | "Bu hafta {yer}'de {sure} geçirdin." |
| `yer.ad_onerisi` | Yerler | Gecelerin (00:00–05:00) gözlenen en az %60'ı aynı yerde → "Ev?"; hafta içi gündüz en az 4 saat, 3 haftanın her birinde en az 3 gün → "Okul ya da iş?" | Fiş olur, madde değil (§8.3): "Gecelerin çoğunu geçirdiğin yer. Adı 'Ev' olsun mu?" |
| `ilgi.medya` | Çalan medya, PC başlığı | Kanal ya da sanatçı; son 28 günde en az 2 saat ve en az **3 ayrı hafta** | "Son bir ayda en çok {kanal} izledin: {sure}, {n} ayrı haftada." |
| `ilgi.site` | PC siteleri | Alan adı; son 28 günde en az 10 gün açılmış (sitede geçen süre ölçülmez, §3.4) | "{site} son dört haftada {n} gün açıldı." |
| `ilgi.arama` | PC aramaları | Sorgulardaki içerik sözcüğü (durak sözcükler atılır, Türkçe küçük harf, ek budanmaz); en az 5 sorgu, en az 3 ayrı gün | "Son iki haftada aramalarında en sık geçen sözcük '{sozcuk}': {n} arama, {g} gün." |
| `ilgi.proje` | PC projeleri (K6) | Son 28 günde en çok süre | "Bu ay en çok {proje} üzerinde çalıştın: {sure}." |
| `ilgi.oyun` | Steam, PC oyun dilimleri | Son 28 günde en çok süre, en az 3 ayrı gün | "Son bir ayda en çok {oyun} oynadın: {sure}." |
| `konusma` | Bildirim sayıları | Son 7 günde en çok bildirim gelen 3 konuşma; betimleme | "Bu hafta en çok bildirim {konuşma}'dan geldi: {n}." |
| `ritim.uyanma` / `ritim.yatma` | Health Connect uykusu; yoksa uyku tahmini | Hafta içi ve hafta sonu ayrı ortanca; her grupta en az 5 gün | "Hafta içi genelde {saat} civarı uyanıyorsun; hafta sonu {saat2}." Tahminden geliyorsa sonuna "(tahmini)" |
| `ritim.ilk_dokunus` | Ekran | Ortanca; yalnız ortak koşul (14 gözlenen gün) | "Telefonu genelde {saat} civarı ilk kez eline alıyorsun." |
| `degisim` | Herhangi bir süre ya da sayı | Son 14 gün ile önceki 28 gün; permütasyon sınaması ve Holm düzeltmesi (`KULIS.md` §17), ek koşul en az %25 ve mutlak en az 60 dk ya da 10 adet | "Son iki haftada {yer}'de geçen süre önceki dört haftadan %{oran} az." Alt satır yalnız "{n} güne bakarak."; değişim bir ilişki iddia etmediği için "Bir ilişki, sebep değil." eklenmez |

- "Genelde" yalnız **%75 ve üstü** için kullanılır; altında madde doğmaz. Yüzde ekranda yazılmaz, kesir yazılır
  ("6 haftanın 5'inde"): yüzde, olmayan bir kesinlik izlenimi verir.
- Bir madde başka bir maddeyle ilişki kurmaz (ör. "{yer}'de olduğun günler daha az uyuyorsun" **yoktur**). İlişki
  notları Kulis'in Suflör notlarıdır (`KULIS.md` §10.3, §17) ve orada kalır. Gerekçe: Ezber "ne"yi tutar, Kulis
  notları "neyle birlikte"yi; ikisini karıştırmak sayfayı sebep iddiasına yaklaştırır.
- Yasak sözcükler `KULIS.md` §10.1'deki listeyle aynıdır, şunlar eklenir: "bağımlı", "sağlıksız", "yalnız" (kişi
  anlamında), "asosyal", "tembel", "takıntı", "kaçış", "boşa". Ezber kimseyi, kullanıcıyı da, nitelemez.
- Konuşma maddeleri yalnız sayı söyler; "en yakın arkadaşın", "çok konuşuyorsunuz" gibi ilişki yorumu yazılmaz.

### 2.3 Neyle hesaplanır

- Haftalık örüntüde birim **gözlenen hafta günüdür**: o hafta o gün o saat dilimi kaynağın kapsamındaysa sayılır.
  Telefon kapalıyken, konum izni yokken ya da PC görünmezken geçen hafta paydada yoktur.
- Değişim maddesi Kulis içgörü motorunun (`Icgoruler.kt`) sınamasını kullanır; yeni istatistik yazılmaz **[Ö]**.
- Motor maddeleri günde bir kez (gözlemin saatlik işinde, günün ilk çalışmasında) ve Ezber sayfası açılınca son
  hesap 6 saatten eskiyse hesaplar. Sayfa eldekini çizer, hesabı beklemez (Kulis'teki kural).

### 2.4 Yaşam döngüsü

| Hal | Ne zaman | Görünüm |
|---|---|---|
| `taze` | Eşiği son 7 günün hesabında geçti | Öğrendiklerim'de |
| `soluyor` | Son 3 haftada eşiği geçmedi ama son 8 haftada geçmişti | Cümle geçmiş zamana döner: "Salıları 10:00–12:00 arası genelde {yer}'deydin." ve alt satır "Son üç haftada görülmedi." |
| `eski` | 8 haftadır geçmiyor | "Eskiler" katlanmış bölümüne iner; 180 gün sonra listeden düşer (işaret varsa işaret kalır) |

Kullanıcının `dogru` dediği madde soluduğunda da aynı yolu izler; işaret maddeyi doğru tutmaz, yalnız "sen
onayladın" diye gösterilir.

### 2.5 Kullanıcının eli

| Eylem | Nerede | Ne olur |
|---|---|---|
| **Doğru** | Maddenin taşma menüsü | `isaret = dogru`; madde mürekkeple bir tik alır. Başka hiçbir hesabı değiştirmez |
| **Yanlış** | Aynı | `isaret = yanlis`; madde gizlenir; aynı anahtar 90 gün yeniden gösterilmez. Ham veri silinmez. Tost: "Bunu bir daha söylemeyeceğim. Geri al" |
| **Düzelt** | Yalnız ad taşıyan maddelerde (yer, konuşma) | Yerin adı değişir; konuşmaya kullanıcı adı verilebilir ("annem" gibi). Ad telefonda kalır |
| **Unut** | Aynı | Madde ve o maddenin **nesnesine** ait ham veri silinir: yerse yerin merkezi ve bütün ziyaretleri; konuşmaysa o konuşmanın adı ve sayıları; siteyse o alan adının kayıtları. Onay penceresi ne silineceğini sayıyla söyler |
| **Bu tür maddeyi gösterme** | Bölüm başlığının menüsü | O tür hiç üretilmez (ör. `konusma`). Kulis'in "Gizle / Geri getir" düzeniyle aynı (`KULIS.md` §17, §5.8 satırı) |
| **Ezberi sil** | Ezber sayfasının sonu | Bütün işaretler, fişler, kendiliğinden ekleme kökenleri, Eren'in notları silinir; ham kaynak verisi kalır. Kendiliğinden eklenmiş ajanda kayıtları **silinmez** (artık kullanıcının ajandasıdır); yalnız "bildirimden" işaretleri düşer |
| **Kulis geçmişini sil** | Kulis kaynakları | Bugünkü anlamı genişler: yeni kaynakların ham verisi (konum, bildirim, site, arama) dahil her şey; PC'de bekleyen kopya (`sil`) ve "Eren de okusun" açıksa ya da hiç açıldıysa PC'deki özet ve notlar (`/ozet` `sil`) dahil (§5.7). Onay penceresi her satırı ayrı işaretli gösterir |

Her silme idempotenttir ve PC'ye ulaşılamıyorsa kalıcı kuyruğa girer (`KULIS-KAYNAKLAR.md` §7.7'deki düzen).

### 2.6 Neyi bilmez (sınır ve çelişki, açıkça)

Kullanıcı "her şeyi ben söylemeden bilsin" istedi. Bu belge bunu **yapamaz** ve yapıyormuş gibi davranmaz:

- Gözlenmeyeni bilmez: telefonun yanında olmadığı yer, başka cihazda izlenen, yüz yüze konuşulan, kâğıda yazılan.
- Sebebi, niyeti, duyguyu, ilişkiyi bilmez. "Salıları {yer}'desin" bir olgudur; "salıları ders var" bir çıkarımdır ve
  yalnız kullanıcı yeri "Okul" diye adlandırırsa ve rutin fişini onaylarsa ajandaya girer.
- Bir konuşmadan gelen bildirim sayısı o kişiyle konuşma miktarı değildir (sessize alınmış konuşma, uygulama içinde
  okunan mesaj, kullanıcının yazdıkları sayılmaz). Şablon bu yüzden "bildirim geldi" der, "konuştunuz" demez.
- Mesajlaşma bildirimlerinde çoğu zaman yalnız karşı tarafın yazdığı görünür; kullanıcının yanıtı görünmez **[D?]**
  (§4.3). Bu yüzden kaçırılan plan çok, yanlış eklenen az olacaktır: tasarım bilerek böyle seçildi.

En yakın dürüst karşılık: kaynakların gördüğünü sayıyla, kanıtıyla ve yaşıyla söylemek; geri kalanı kullanıcının
düzeltmesine ve (açıksa) Eren'in sorularına bırakmak.

## 3. Yeni kaynaklar

Her kaynak ayrı açılır, kapanır ve verisi ayrı silinir (mevcut `Kaynak` kuralı, `GozlemTipleri.kt`). Kaynak satırları
Kulis'in kaynak bölümüne eklenir (§8.7); Ezber sayfası oraya bağlanır, kendi izin akışı yoktur.

### 3.1 Yerler (telefon, konum)

Bugünkü kodda konum yoktur: `android/.../konum/` paketi yok, derleme dosyasında Play Hizmetleri bağımlılığı yok,
manifestte konum izni yok (okundu: `app/build.gradle.kts`, `AndroidManifest.xml`). Bölge hatırlatması (yol haritası
§4) henüz yazılmadı; tasarımı `konum/BolgePlanlayici`'yı öngörür. Yerler ondan ayrı bir şeydir: bölge, kullanıcının
tanımladığı noktaya varışı bekler; Yerler, kullanıcı hiçbir şey tanımlamadan nerede durduğunu öğrenir.

- **Ne toplanır.** Konum örneği: an, enlem, boylam, doğruluk (m). Hız, yön, yükseklik, sağlayıcı adı toplanmaz.
- **Nasıl [Ö].** Play Hizmetleri'nin birleşik konum sağlayıcısından `PendingIntent` ile arka plan güncellemesi,
  dengeli güç önceliği (~100 m), 10 dakika aralık, en çok 60 dakikalık toplu teslim. Ön plan servisi **yok**
  (yol haritası §4.4 G6 ve §5 madde 9 ile aynı). Kullanıcının bölge için seçtiği Google hizmeti kararı (yol haritası
  §2, 2026-11-27) burada da geçerlidir; konum sistem düzeyinde Google'dan geçer. Toplu teslimin gerçek aralığı ve
  pil maliyeti **[D?]**: dilimin ilk adımı ölçmektir (§10).
- **Durak.** Ardışık örnekler 150 m içinde kaldıkça ve en az 15 dakika sürdükçe bir **durak** olur: başlangıç, bitiş,
  ağırlıklı merkez. 60 dakikadan uzun örneksiz aralık durağı keser: o aralık bilinmiyor.
- **Yer.** Merkezleri 150 m içinde kalan duraklar tek **yer** olur. Yer başlangıçta adsızdır ("Adsız yer 3");
  ad yalnız kullanıcıdan ya da onun onayladığı fişten gelir (§2.2 `yer.ad_onerisi`). Adres çözümlemesi (geocoder),
  harita, yer arama **yoktur [K]**: üçü de koordinatı bir hizmete yollar (yol haritası §4.2'deki harita gerekçesiyle
  aynı).
- **Kaynakta küçültme.** Ham örnek 14 gün tutulur, sonra yalnız duraklar ve yerler kalır. Merkez yer başına tek
  noktadır; iz (rota) hiçbir zaman saklanmaz ve çizilmez.
- **Nerede ve ne kadar.** Telefonda `noBackupFilesDir/gozlem` altında üç defter/tablo: `konum` (ham örnek; 14 gün),
  `konum-durak` (yer kimliği, başlangıç, bitiş; 400 gün, `HAM_SAKLAMA_GUN`), `konum-yerler` tablosu (kimlik, merkez,
  ad; kullanıcı silene dek; adsız ve 180 gündür ziyaret edilmemiş yer düşer). Yedeğe ve dışa aktarmaya girmez
  (`res/xml/kulis_veri_kurallari.xml`'e eklenir).
- **Bölgeyle ilişki [Ö].** Adlı bir yerin taşma menüsünde "Bölge olarak kaydet": yer, bölge hatırlatmasının
  "Bulunduğum yeri kaydet" akışına merkeziyle girer. Bundan sonrası bölgenin kurallarıdır (koordinat bağlı kipte PC'ye
  yedeklenir, yol haritası §4.4 G1). Ezber'in kendi yerleri PC'ye gitmez.
- **İzinler.** Kesin konum (`ACCESS_FINE_LOCATION`) ve arka plan konumu (`ACCESS_BACKGROUND_LOCATION`, Ayarlar'da
  "Her zaman izin ver"), iki ayrı adımda; ikisinden önce uygulama içi açık bilgilendirme (§8.7 metni).
- **İzinsiz.** Kesin konum yoksa kaynak kapalıdır. Yalnız ön planda izin verildiyse kaynak yine kapalıdır: ön plan
  örnekleri durak üretmeye yetmez ve yanıltıcı bir harita çıkar.

| Durum | Kaynak satırındaki metin |
|---|---|
| İzin yok | "Nerelerde zaman geçirdiğini öğrenmem için konuma 'her zaman' izni gerekiyor. Konumun telefondan çıkmaz." |
| Yalnız uygulama açıkken izinli | "Konum yalnız uygulama açıkken izinli; yerler öğrenilemiyor." |
| Konum hizmeti kapalı | "Telefonun konumu kapalı; {an}'dan beri yerler bilinmiyor." |
| Play Hizmetleri yok | "Bu telefonda Google Play Hizmetleri yok; yerler öğrenilemiyor." (satır pasif) |
| Örnek gelmiyor (üretici pil kısıtı) | "{an}'dan beri konum örneği gelmedi; o aradan sonrası bilinmiyor." |

- **Kapsam.** Son örnekten sonraki 60 dakika gözlenmiş sayılır; ötesi bilinmiyor. Gözlenen aralıkta durak dışı zaman
  "yolda ya da kısa uğrak" diye **söylenmez**: yalnız "bilinen bir yerde değil".

### 3.2 Bildirim sayıları (telefon)

- **Bileşen [K].** Yeni bir `NotificationListenerService`: `BildirimDinleyici`. Medya için var olan `MedyaDinleyici`
  **değişmez**; onun geri çağrılarının boş olduğunu, bildirim sınıflarının bayt kodunda geçmediğini ve manifestte
  bütün bildirim türlerinin kapalı olduğunu sabitleyen `MedyaDinleyiciTest` aynen kalır. Gerekçe: medya izni bugün
  "bildirimlerin okunmaz" sözüyle verildi; o sözü geriye dönük bozmak yerine bildirim okumayı ayrı bir bileşene, ayrı
  izin satırına ve ayrı teste koymak. İki dinleyici bileşeninin Ayarlar'daki "Bildirim erişimi" listesinde ayrı ayrı
  izin istediği **[D?]** (beklenen, bileşen adının kayıtlı izin listesinde tutulması; cihazda doğrulanır). Ayrı izin
  çıkmıyorsa medya satırının metni §6.1'in son paragrafına göre değişir.
- **Ne toplanır (sayılar).** Her yeni bildirim için: an, paket, kategori (`Notification.category`), konuşma kimliği
  (yalnız mesajlaşma bildirimlerinde, aşağıda), "grup mu". Toplanmaz: başlık ve metin (mesajlaşma dışı her bildirimde
  **hiç okunmaz**), simge, eylemler, kişinin telefon numarası ya da adresi.
- **Sayılmayan.** Süren bildirimler (`FLAG_ONGOING_EVENT`, ön plan servisi), grup özeti, aynı anahtarın 60 saniye
  içindeki güncellemesi, uygulamanın kendi bildirimleri.
- **Konuşma.** Yalnız mesajlaşma bildirimlerinde (tanım §4.1): ekranda görünen konuşma adı (birebirde karşıdakinin
  görünen adı, grupta grubun adı). Telefonda rastgele yerel kimlik (`k_…`) verilir; ad ayrı tabloda durur. "Kişi"
  yerine **konuşma** denir: grup bir kişi değildir ve aynı kişi iki uygulamada iki konuşmadır **[K]**. Kullanıcı
  "Düzelt" ile iki konuşmayı tek ada bağlayabilir **[Ö]**.
- **Nerede ve ne kadar.** `bildirim` defteri (an, paket, kategori, konuşma kimliği; 30 gün), saatlik paket sayıları ve
  günlük konuşma sayıları (400 gün), `bildirim-konusmalar` tablosu (kimlik → ad; **90 gün**, `medya-ad` ile aynı
  kural: ad düşünce sayılar "adı silinmiş konuşma" olarak kalır).
- **Kapsam.** Dinleyicinin bağlı olduğu aralıklar (Medya'daki düzen: `onListenerConnected`/`Disconnected` ve saatlik
  yoklama). Kapsam dışında "bildirim gelmedi" denmez.

| Durum | Metin |
|---|---|
| İzin yok | "Hangi uygulamadan kaç bildirim geldiğini görmem için bildirim erişimi gerekiyor." |
| İzin geri alındı | "Bildirim erişimi kapandı; {tarih}'ten beri sayılmıyor." |
| Dinleyici bağlı değil | "Bildirim dinleyicisi {saat}'ten beri bağlı değil; o aradan sonrası bilinmiyor." |

### 3.3 Bildirim içeriği (telefon)

Ayrı kaynak: **"Mesajlardaki planlar"**. Aynı `BildirimDinleyici`'yi kullanır ama kendi anahtarı vardır ve
**varsayılan kapalıdır [K]**: bildirim erişimi verilince sayılar başlar, içerik okuma ancak kullanıcı bu satırı ayrıca
açınca başlar (açık bilgilendirme §8.7). Kullanıcının kendi kurulumunda anahtarı ilk açılışta açması beklenir; karar
onun verdiği gibi kalır, yalnız varsayılan Play'deki herkes için güvenli yöndür.

- **Okunan.** Yalnız mesajlaşma bildirimlerinde (§4.1): `MessagingStyle` iletileri (gönderenin görünen adı, ileti
  anı, metin) ya da yoksa başlık ve metin alanı. Başka hiçbir bildirimin metni okunmaz.
- **Saklanan.** Metin **saklanmaz**. Diske yalnız tanıyıcının çıktısı yazılır (§4.8 tablosu).
- **Yapı ile güvence [K].** Metne erişen kod tek sınıftadır (`MesajOkuyucu`). Sınıf yalnız kaynak açık ve bildirim
  mesajlaşma bildirimiyken çağrılır; çıktısı metin alanı taşımayan bir tiptir (`PlanAdayi`, §4.8). Test bunu
  `MedyaDinleyiciTest` gibi bayt kodundan sabitler: `EXTRA_TEXT`, `EXTRA_BIG_TEXT`, `EXTRA_MESSAGES`,
  `MessagingStyle` ve `getText` adları yalnız `MesajOkuyucu`'nun sınıf dosyasında geçer; depoya yazan sınıfların hiçbiri
  `MesajOkuyucu`'nun girdisine erişemez.

### 3.4 PC: siteler ve aramalar

Kullanıcı "ziyaret edilen bütün sitelerin adları ve arama konuları" dedi. Bugün PC kaynağı medya dışı pencere
başlığını bilerek atar (`KULIS-KAYNAKLAR.md` §4.3 [K]; `kulis.ts` başı: "Ham başlık bu modülden dışarı çıkmaz").
Bu tasarım isteği **başlığı saklamadan** karşılar **[Ö]**:

- **Kaynak: tarayıcının kendi geçmiş dosyası.** Chromium ailesi (Chrome, Edge, Brave, Vivaldi, Chromium, Opera,
  Opera GX) ve Firefox ailesi (Firefox, Zen, LibreWolf, Waterfox) geçmişini profil klasöründe SQLite dosyasında
  tutar; servis anahtar açıkken 15 dakikada bir dosyanın kendi klasöründeki kopyasını açıp son imleçten sonraki
  ziyaretleri okur ve kopyayı hemen siler (Z10'da kendi makinede ölçüldü: tarayıcı açıkken kopyalanabiliyor).
  Anahtarın açıldığı andan önceki geçmiş okunmaz. Anahtar kapalıyken hiçbir profil okunmaz.
- **Saklanan.** Ziyaret için yalnız **alan adı** (kayıt edilebilir alan, ör. `ornek.com`; alt alan, yol, sorgu
  dizgesi, kapı, sayfa başlığı **yok**), ilk ve son ziyaret anı ve ziyaret sayısı: aynı alanın arasında 30
  dakikadan uzun boşluk olmayan ziyaretleri bir kayıttır (bir okumanın ve bir profilin içinde; okumalar arasında
  bölünebilir). Arama için arama motorunun kodu (kapalı liste) ve **sorgu metni**: kullanıcının açıkça istediği
  budur. **Başka cihazdan eşitlenmiş ya da içe aktarılmış ziyaret sayılmaz** (telefondaki tarayıcının geçmişi PC'nin
  geçmiş dosyasına eşitlenir; ölçülen makinede son 7 günün yarısı). Gizli pencere ve misafir profili geçmişe
  yazılmaz; bu yolla doğal olarak dışarıda kalır.
- **Süre yok.** Sitede geçen süre ölçülmez: öndeki tarayıcı diliminin ziyaretlerle eşleşmesi Z10'da ölçülemedi
  (örnekte öne tarayıcı gelmedi). `pc_ziyaret`'in `[an_ms, son_ms]` aralığı süre değildir. `pc_dilim.site` eskisi
  gibi kapalı listedeki medya, mesaj ve sosyal sitelerin adıdır; tarayıcı süresi "tarayıcı" olarak kalır.
- **Pencere başlıkları atılmaya devam eder [K].** Editör, terminal, ofis belgesi adları istenmedi; istenmeyeni
  toplamamak kaynakta küçültme kuralının kendisidir. Geçmişin sayfa başlığı hiç okunmaz.
- **Kanal.** `/gozlem` sürüm 2 aşağı yönde iki yeni kayıt tipi taşır: `pc_ziyaret{an_ms, son_ms, alan, adet}` ve
  `pc_arama{an_ms, motor, sorgu}`. PC kaynağının `KaynakHali`'sine ve `ayar` çerçevesine `siteler?: bool` eklenir.
  Sürüm 1 istemcisi aynen çalışır (yeni kayıtları almaz); onun onayı almadığı kayıtları teslim alınmış saymaz,
  sürüm 2'ye geçen istemci onları baştan çekmeden alır (`docs/GOZLEM.md` "Sürümler"). Yukarı yönde veri taşıyan
  alan eklenmez; şema testi aynen geçerlidir.
- **Ömür.** PC'de öteki kayıtlar gibi teslimden 7 gün sonra, en çok 60 gün. Telefonda alan adları 400 gün,
  sorgular **90 gün** (`medya-ad` kuralı).
- **Önkoşul.** Telefonda `/gozlem` istemcisi ve `PC` defteri henüz yok: K4'ün telefon yarısı yazılmadı (okundu:
  `android/.../gozlem/` altında kanal istemcisi yok; `KULIS-KAYNAKLAR.md` §10 K4 satırı). Z10 bu yüzden K4 ve K5'e
  bağlıdır.

### 3.5 Health Connect

K2 (`KULIS-KAYNAKLAR.md` §4.2) aynen geçerlidir; Ezber yeni izin ya da veri istemez. Uyku kaydı varsa ritim maddeleri
ondan, yoksa uyku tahmininden ve "(tahmini)" sözüyle üretilir.

### 3.6 Var olan kaynakların Ezber'e katkısı

| Kaynak | Ezber'e verdiği |
|---|---|
| Telefon kullanımı (`EKRAN`) | İlk dokunuş ritmi; değişim maddeleri (uygulama türü süreleri) |
| Adım, şarj | Değişim maddeleri; uyku tahmini |
| Ajanda (`AJANDA`) | `rutin.is`; tekilleştirme için mevcut kayıtlar (§4.5) |
| Çalan medya (`MEDYA`) | `ilgi.medya` (yalnız ad saklama açıksa) |
| PC, projeler, Steam | `ilgi.*`, değişim |

## 4. Bildirimden plan

### 4.1 Hangi bildirimler

Bir bildirim **mesajlaşma bildirimidir** **[K]**: paketi yerleşik uygulama türü listesinde `MESAJ` türündeyse
(`UygulamaTurleri.kt`) ya da bildirim `MessagingStyle` taşıyorsa ya da kategorisi `CATEGORY_MESSAGE` ise. Hariç:
uygulamanın kendi bildirimleri; kullanıcının dışladığı uygulamalar (kaynak satırında liste); iş profili bildirimleri
**[Ö]** (dinleyicinin iş profilini görüp görmediği **[D?]**); tek kullanımlık kod ve banka bildirimleri (mesajlaşma
türünde değillerse zaten girmez; SMS uygulamasında "kod", "şifre", "OTP" sözcüğü geçen ileti tanıyıcıya hiç verilmez).

### 4.2 Tanıyıcı (modelsiz, Türkçe)

Bugün projede doğal dil tarih ayrıştırıcısı yoktur: çekirdekteki `AjandaZamani.ifade` alanı kullanıcının sözünü
birebir taşır, çözmez (`cekirdek/src/model/zaman.rs`; tek örnek bir testte "yarın 10'da" metni). Tanıyıcı yenidir:
saf Kotlin, `ezber/plan/` altında, Android'e bağlı değil, Türkçe sentetik derlemle sınanır **[Ö]**. Rust'a konmaz:
PC tarafının bu işe ihtiyacı yok (orada asistan var) ve çekirdek başka kolun sahipliğindedir.

Bir iletiden aday çıkarma adımları:

1. **Hazırlık.** Türkçe küçük harf (İ/ı kuralıyla), emoji ve noktalama sadeleşmesi (👍 → "olur"), rakam ve sözcük
   sayıları ("üçte", "on birde", "yarım", "buçuk") ortak biçime. Referans an: iletinin kendi zaman damgası (yoksa
   bildirimin gönderilme anı), işlem anı **değil**.
2. **Gün.** `bugün`, `bu akşam`, `yarın`, `öbür gün`/`ertesi gün`; gün adları ekleriyle (`cumartesi`, `cumartesiye`,
   `cumartesi günü`): referanstan sonraki ilk o gün; `bu {gün}` bu haftanın günü (geçmişteyse aday düşer);
   `haftaya {gün}` gelecek haftanınki; `{gün sayısı} {ay adı}` ve `{g}/{a}`. `hafta sonu`, `bir ara`, `sonra`,
   `müsait olunca` gün **vermez**.
3. **Saat.** `saat {n}`, `{n}'de/'da/'te/'ta`, `{ss}:{dd}`, `{ss}.{dd}'de` (nokta yalnız ek alıyorsa saattir; yoksa
   tarih olabilir, aday düşer), `{n} buçuk`, `çeyrek geçe/kala`, sözcükle saatler. Gün parçası (`sabah`, `öğle(n)`,
   `öğleden sonra`, `akşam`, `gece`) saati kesinleştirir. Parçasız 1–6 öğleden sonra okunur (13–18) **[Ö]**; parçasız
   7–11 **belirsizdir**: aday fiş olur, iki seçenekle (§8.3). Çözülen an referanstan sonra ve en çok 60 gün ileride
   olmalı. Bildirilen olayda (§4.3 "Bildirilen olay") parçasız saat olayın olağan başlangıç aralığıyla okunur
   (kullanıcı kararı 2026-12-04; tablo §4.3).
4. **Bağlılık.** Her ileti üç sınıftan birine girer:
   - **teklif**: soru işareti, `mı/mi/mu/mü` eki, `olur mu`, `ister misin`, `müsait misin`, `buluşalım mı`;
   - **onay**: `tamam`, `olur`, `anlaştık`, `görüşürüz`, `bekliyorum`, `oradayım`/`orada olurum`, `geliyorum`,
     `tamamdır`, `süper`, 👍;
   - **ret ya da iptal**: `olmaz`, `gelemem`, `yapamam`, `iptal`, `başka zaman`, `erteleyelim`, `vazgeç`.
   Ret ve teklif onayı ezer. Listeler kapalıdır ve derlemle sınanır; genişletmek her seferinde derlemdeki kesinliği
   yeniden ölçmeyi gerektirir.
5. **Kim ve ne.** Kim: birebirde konuşma adı, grupta grubun adı. Ne: kapalı etkinlik sözlüğü (`kahve`, `yemek`,
   `kahvaltı`, `maç`, `halı saha`, `sinema`, `toplantı`, `ders`, `etüt`, `antrenman`, `doktor`, `konser`, ~40 sözcük
   **[Ö]**). Başlık şablondur: `{konuşma} ile {etkinlik}` ya da sözlükte yoksa `{konuşma} ile buluşma`; grupta
   `{grup}: {etkinlik}`. İleti metninden başlığa başka sözcük **taşınmaz**.

### 4.3 Konuşmada onay

Bir plan ancak şu üç yoldan biriyle **kesin** sayılır (kendiliğinden eklemeye aday):

| Yol | Koşul |
|---|---|
| A. Tek iletide | Aynı ileti gün **ve** saat içerir, onay işareti taşır, teklif ve ret taşımaz ("tamam yarın 3'te görüşürüz") |
| B. Teklif + karşı tarafın onayı | Bir teklif (gün ve saatli) ve aynı konuşmada 12 saat içinde gelen, yeni zaman içermeyen bir onay iletisi |
| C. Kullanıcının kendi yanıtı görünüyorsa | `MessagingStyle` geçmişinde kullanıcının kendi iletisi (gönderen "ben") bir teklife onay veriyorsa. Uygulamaların bunu bildirime koyup koymadığı **[D?]** |

- Bekleyen teklif yalnız yapılandırılmış hâliyle (konuşma kimliği, çözülmüş an, etkinlik sözcüğü) bellekte ve
  `plan-adaylar` tablosunda 24 saat durur; ileti metni durmaz.
- Onaysız ama gün ve saatli teklif **fiş** olur, zamanı geçince kendiliğinden düşer. Yalnız gün içeren plan ("yarın
  görüşürüz") fiş olur (günlük kayıt önerisi), kendiliğinden eklenmez.
- **Grup konuşmaları** varsayılan olarak yalnız fiş üretir **[?]** (§11 soru 6): grupta "tamam" demek herkesin
  geleceği anlamına gelmez.
- **Bildirilen olay (dördüncü kesin tür; kullanıcı kararı 2026-12-04, sözü: "otomatik ekleme olsun").** Birebir
  konuşmada karşı taraf kullanıcıya gün ve saatli bir olay bildirir ("yarın 9da iş var", "salı 3'te doktor randevun
  var"): onay gerekmez, an tek ve açıksa plan **kesindir** ve kendiliğinden eklenir (gerekçe yalnız `BILDIRIM`, onay
  yolu yok; teklif değildir, sonraki "tamam" bir şey değiştirmez). Korumalar aynen kalır: yalnız birebir, gönderen
  karşı taraf (kullanıcının kendisi ya da bilinmeyen değil), gün **ve** saat söylenmiş; soru, koşul, ret, şaka,
  aktarma, bulanık gün ("her pazartesi"), aralık, birden çok zaman ya da geçmiş an varsa hiçbir şey. Gece yarısından
  sonraki "yarın" kuşkusu fiştir. Grupta bildirilen olay en çok fiştir (§11 soru 6).
  An açıktır: gün parçası ("sabah 9"), 24 saat yazımı ("09:00", "15:00") ya da 12–23 saati söylenmişse; parçasız
  saatte ("9da", "3'te") ancak iki okumadan (saat ve 12 saat sonrası) **yalnız biri** olayın olağan başlangıç
  aralığına düşüyorsa (`ezber/plan/OlaganSaat.kt`). Okuma yoksa fiş kalır ("9da görüşme var": iki seçenekli fiş);
  olağan okuma geçmişte kaldıysa ("bugün 9da iş var", öğleden sonra) hiçbir şey. Aralıklar (dar ve kapalı; ölçülmüş
  değil, yazarın yargısı; kuşkuda fiş) başlangıç saatleridir ve dakikayla birlikte okunur: 07–16, 07:00 ile 16:00
  arasıdır; "4.30da iş" (16:30) aralığın dışındadır, fiş kalır.
  Konuşmada bekleyen bir teklif varken gelen bildirim o teklife cevap olabilir ("yarın 3te kahve içelim mi?" /
  "yarın 3te iş var" bir özürdür): kesinleşmez, en çok fiştir (gerekçe `TEKLIFE_CEVAP`). Saatsiz bir buluşma teklifi
  ya da sorusu ("yarın kahve içelim mi?", "yarın akşam görüşelim mi?") bekleyen teklif doğurmaz ama aynı kural için
  24 saat hatırlanır: ardından gelen "yarın 9da iş var" da kesinleşmez. Saklanan yalnız konuşma, teklif eden taraf
  ve andır (`plan-adaylar`, `saatsiz:` ön ekli satır); ileti metni ve zaman ifadesi saklanmaz.

  | Olay | Olağan başlangıç | Parçasız saat okuması |
  |---|---|---|
  | iş, mesai | 07–16 | 1–4 → 13–16; 5, 6 fiş; 7–11 sabah |
  | sınav | 08–17 | 1–5 → 13–17; 6, 7 fiş; 8–11 sabah |
  | ders, doktor, dişçi, randevu | 09–17 | 1–5 → 13–17; 6–8 fiş; 9–11 sabah |
  | toplantı, görüşme, sunum, prova, kurs, antrenman, etüt | 13–17 | 1–5 → 13–17; 6–11 fiş (sabah da akşam da olur) |
  | vardiya, nöbet | yok | hepsi fiş (gece vardiyası ve nöbeti olağandır) |
- Aynı ileti, uygulama bildirimi güncelledikçe yeniden gelir. Tekrar işlememek için iletinin parmak izi (cihazda
  rastgele tuzla HMAC; metin değil) 48 saat tutulur.

### 4.4 Kesinlik önce

Kaçırılan plan kullanıcıya bir şey kaybettirmez (bugün de elle ekliyor); yanlış eklenen plan güveni kaybettirir.
Bu yüzden **[K]**:

- Belirsizlikte kendiliğinden ekleme yoktur; en çok fiş vardır.
- **Ölçüm kapısı yok (kullanıcı kararı 2026-12-04, §11 soru 1).** "Mesajlardaki planlar" açıkken otomatik ekleme
  baştan açıktır; kimse 20 planlık ölçümü beklemez. Eskiden kip kapalı başlar, kesin adaylar fiş olarak gelir, 20
  adayın %90'ı değiştirilmeden onaylanınca açılırdı; kapı, sayacı, "ölçülüyor" satırı ve "açıldı" duyurusu kalktı.
  Kendini durdurma, geri alma ve "Otomatik ekleme" anahtarı kalır. Eski kurulum: ölçülen (kapıyı bekleyen) kurulum
  güncellenince kullanıcı bir şey yapmadan açık kipe geçer; açıkça kapatılmış kapalı, kendini durdurmuş durmuş
  kalır; kapının sayacı açılışta silinir (veri göçü yok).
- **Kendini durdurma.** Son 14 günde 3 kendiliğinden ekleme geri alınırsa otomatik kip kendini fiş kipine çevirir:
  "Son iki haftada üç planı geri aldın; bir süre önce sorayım." Kullanıcı yeniden açabilir. Durmuş kip yalnız
  kullanıcının "Otomatik ekleme" anahtarıyla açılır: "Mesajlardaki planlar"ı kapatıp açmak ya da "Kulis geçmişini sil"
  onu açmaz (durmanın anı ayardadır, veri tablolarında değil).
- **Teslim edilen (Z7; 2026-12-04 kararıyla güncellendi).** Uygunluğun tek yeri `ezber/plan/OtomatikUygunluk.kt`:
  kesin sınıf, tek an, birebir konuşma; onay yolu (A, B, C) ya da gerekçesi yalnız `BILDIRIM` olan bildirilen olay.
  Grup hiçbir yoldan eklenmez (genişletmek kullanıcının kararı). Kendini durdurmada kullanıcının kipi son açtığı andan
  önceki geri almalar sayılmaz. Kip üç hâllidir: açık (varsayılan), durdu, kullanıcı kapattı
  (`gozlem/OtomatikDefteri.kt`).
- Derlem: en az 300 sentetik ileti (gerçek konuşma yok), her kural için olumlu ve olumsuz örnek; kesin sınıfta
  yanlış pozitif **sıfır** olmadan dilim bitmez. Bildirilen olay için `derlem-bildirim.txt`: her olağan saat
  aralığının iki kenarının iki yanı; kendiliğinden eklenecek bulgularda yanlış pozitif sıfır (üç derlemde de ayrıca
  sayılır), grupta kendiliğinden ekleme yok. Saklı derlemde bir örnek (h090, "yarın 3te görüşme olacak") bu kararla
  FIS'ten KESIN'e yeniden etiketlendi.

### 4.5 Tekilleştirme ve kullanıcının kayıtlarına dokunmama

Kendiliğinden ekleme yalnız **yeni kayıt yaratır** **[K]**. Var olan hiçbir kaydı güncellemez, tamamlamaz, silmez.

| Durum | Ne olur |
|---|---|
| Aynı gün, ±90 dk içinde, başlığı ya da açıklaması konuşma adını ya da etkinlik sözcüğünü içeren açık kayıt var | Eklenmez; iz bırakmaz |
| Aynı gün, aynı konuşma adını taşıyan ama saati farklı kayıt var | Eklenmez; fiş: "{konuşma} ile planın saati {saat} görünüyor; kayıttaki {saat2}. Güncelleyeyim mi?" Onaylanırsa kullanıcının emriyle güncellenir |
| Aynı konuşmadan, aynı an için daha önce kendiliğinden eklenmiş ya da geri alınmış kayıt var | Eklenmez (geri alınan yeniden doğmaz) |
| Aynı tekil anahtarlı (tür, başlık, zaman çekirdeği; `kural/tekil.rs`) silinmiş ya da bitmiş kayıt var | Eklenmez: sözleşmenin "emir olmayan otomasyon silinmiş ve bitmiş kaydı yeniden yaratmaz" kuralı (`ajanda-kural.ts` `ajandaTekilKarari`) |
| Daha sonra aynı konuşmada saat değişiyor ya da iptal geliyor | Hiçbir şey kendiliğinden değişmez; fiş: "Plan {saat}'e kaymış görünüyor" / "Plan iptal olmuş görünüyor; kaldırayım mı?" Yalnız kendiliğinden eklenmiş ve kullanıcının hiç dokunmadığı kayıt için |

### 4.6 Kendiliğinden ekleme ve geri alma

1. Kesin aday tekilleştirmeden geçer → ajandaya **onaylı (taslak olmayan)** kayıt olarak eklenir: tür `randevu`,
   zaman `An{tarih, saat, saat_dilimi, ifade}` (`ifade` = iletideki zaman ifadesinin kendisi, en çok 40 karakter;
   §4.8), olağan varsayılan hatırlatmalar, açıklama: "Bildirimden eklendi · {uygulama} · {konuşma} · {ileti saati}".
2. Telefon bir bildirim gösterir (kanal "Eklenen planlar"): başlık "Plana ekledim", metin "Cumartesi 20:00 · {konuşma}
   ile yemek", eylemler **"Geri al"** ve "Aç". Birden çok ekleme tek bildirimde toplanır.
3. Kart Bugün'de ve Takvim'de olağan onaylı iş kartıdır; tek farkı Kalam notu **"bildirimden"** (`kursun`, −3°;
   `DEFTER.md` §3.2'deki kart başına tek not kuralı: "geçti" gibi durum notu varsa o kazanır) ve Ayrıntı'daki
   **Köken** satırıdır. Not, kullanıcı kaydı ilk kez düzenleyince ya da 7 gün sonra düşer; Köken satırı kalır.
4. **Geri al**: bildirimden, Ayrıntı'daki Köken satırından ya da Ezber sayfasındaki "Son eklenenler" listesinden tek
   dokunuş. Kayıt silinir (mezar taşı; "Silinenler"den geri getirilebilir) ve tanıyıcının ölçümüne "geri alındı" diye
   düşer. Kullanıcı kaydı düzenlemişse geri alma önce sorar: "Bu planı değiştirmiştin. Yine de kaldırayım mı?"
5. Geri alınan plan hiçbir yoldan yeniden doğmaz (§4.5).

Teslim edilen (Z7; `gozlem/KendiligindenEkleme.kt`, `alarm/Bildirimler.kt`): birden çok ekleme tek bildirimde
toplanınca düğme **"Tümünü geri al"** olur (tek tek geri almak "Aç" ile Son eklenenler'den). "Değiştirilmiş" demek
kaydın `elle_alanlar`'ının dolu ya da durumunun açık olmaması demektir; bildirimden geri almada soru ayrı bir bildirimdir
("Kaldır" / "Vazgeç"), geri alınanlar için birkaç saniyelik "Geri aldım" kalır. Ajanda okunamazsa, tekilleştirme kuşkulu
ise ya da ekleme başka bir nedenle reddedilirse aday fiş olur. Bildirim izni ya da kanalı kapalıysa ekleme yine olur
(kayıt Bugün'de ve Son eklenenler'de görünür, oradan geri alınır). Toplu bildirimin satırları uygulamanın kendi
defterinden kurulur (sistemin o an gösterdiğinden değil: `notify` eşzamansızdır); ekleme ve geri alma tek kilitte
sıralanır. Kullanıcı bildirimi kaydırıp kapatırsa defter boşalır; her gösterimin "Geri al"ı yalnız o gösterimin
planlarını taşır (sonradan eklenen planı geri almaz).

### 4.7 Kaydın kökeni: sözleşme değişikliği

Bugünkü sözleşmede telefon kayıt doğurabildiği tek yol insan yoludur (`GirdiYolu { elle, sesli_not }`,
`cekirdek/src/model/kayit.rs`); insan olmayan her yoldan doğan kayıt **taslak** doğar
(`server/src/ajanda-araclar.ts` "İnsan kökenli olmayan turdan gelen ekleme taslak doğar"). Kendiliğinden eklenen
planı `elle` diye yazmak kökeni yalanlar (asistan ve geçmiş ekranı onu kullanıcının yazdığı sanır); taslak doğurmak
kullanıcının "otomatik eklesin" isteğini karşılamaz (taslağa hatırlatma kurulmaz). Karar **[K]**: yeni bir yol.

- Sözleşmeye yeni kaynak yolu `bildirim` ve telefonun `ekle`sine yeni `girdi_yolu: "bildirim"`. Kaynak:
  `{yol: "bildirim", tur_kokeni: "sentetik", device_id}`; `sohbet_id`, `oturum_id`, `kaynak_msg_id` ve `alinti`
  **yasak** (`alinti` başkasının sözü olurdu).
- Kurallar: `bildirim` **emir değildir** (`kullaniciEmriMi` yanlış): kullanıcının `elle_alanlar`'ına dokunamaz,
  silinmiş ve bitmiş eşi yeniden yaratamaz (bugünkü otomasyon kolu). **Tek istisna**: doğduğunda `taslak: false`.
  Gerekçe: kullanıcının açtığı kaynak anahtarı kalıcı bir emirdir; kaydın her alanı yine otomasyon korumasındadır.
- Bugün `device_id` yalnız insan yolunda geçerli (`AjandaKaynagi::kurallar`); `bildirim` için bu kural genişler.
- Sürüm uyumu: yeni yetenek (`bildirim_yolu`) D5 müzakeresiyle açılır; eski servis bunu bilmiyorsa telefon
  kendiliğinden eklemeyi **fiş kipine** düşürür ve kaynak satırında "PC servisi güncel değil; planlar şimdilik
  onayına sunuluyor" der. Yerel kipte yazar telefondur (D1); aynı kural Rust'ta, aynı vektörlerle.
  Teslim edilen (Z7): kuyruktaki ekleme yeteneksiz servise varıp ret listesine `kural: bildirim_yolu` ile düşerse
  telefon onu öneri fişine çevirir ve ret girdisini atar (plan kaybolmaz); `bildirim_esi` reddi (yerelde ya da
  serviste) sessizce düşer, plan yeniden önerilmez.
- Sahipler: sözleşme ve servis Kol C, Rust modeli ve yerel yazar Kol B (yol haritası §7.2). Bu belge şemayı
  sabitlemez; yukarıdaki dört kuralı sabitler.

### 4.8 Başkalarının sözleri: ne saklanır, ne saklanmaz

| Veri | Saklanır mı | Nerede, ne kadar |
|---|---|---|
| İleti metni (karşı tarafın ve kullanıcının) | **Hayır.** Bellekte okunur, tanıyıcıdan sonra atılır | — |
| İletinin zaman ifadesi ("yarın 3'te") | Evet, yalnız eklenen ya da fiş olan planda, en çok 40 karakter | Kaydın `zaman.ifade` alanı; kayıt yaşadıkça |
| Konuşmanın görünen adı (karşıdakinin adı ya da grup adı) | Evet | `bildirim-konusmalar` (90 gün); eklenen planın başlığında ve açıklamasında (kayıt yaşadıkça; bağlı kipte kayıtla birlikte PC'ye ve asistanın ajanda araçlarına gider, elle yazılmış bir kayıttaki ad gibi) |
| Gruptaki gönderenlerin adları | Hayır | — |
| Etkinlik sözcüğü ("yemek") | Evet, kapalı sözlükten | Başlıkta |
| Telefon numarası, profil fotoğrafı, eklenti | Hayır | — |
| İleti parmak izi (HMAC) | Evet, yalnız tekrar işlememek için | 48 saat |
| Bekleyen teklif | Yapılandırılmış hâliyle | 24 saat |

Kaynak satırı ve açık bilgilendirme bunu tek cümleyle söyler (§8.7): "Mesajların telefonda okunur, plan aranır,
metin saklanmaz; plan bulursam ajandana konuşmanın adıyla eklerim, emin olmadığımı Ezber'de öneri olarak gösteririm."
Otomatik ekleme kapalıyken ya da durmuşken cümle "eklerim" demez, öneri der (§8.7).

### 4.9 "Eren de okusun" açıkken bildirimlere ne eklenir

- Eren mesajları **okumaz** (§1, karar 3). Özete yalnız planların yapılandırılmış listesi girer: ne zaman, hangi tür
  etkinlik, kendiliğinden mi eklendi, fiş mi oldu, onaylandı mı, geri alındı mı; konuşma varsayılan olarak takma adla
  (§5.2).
- Eren'in katkısı bunun üstünedir: örüntü ("bu ay üç plan cumartesi akşamına düştü"), çakışma ("cumartesi 20:00 planı
  başka bir kayıtla aynı saatte") ve fiş önerisi. Eren'in önerisi **her zaman fiştir**; kendiliğinden ekleme yalnız
  telefondaki tanıyıcının işidir.
- Belirsiz iletileri Eren'e sormak (metni yollamak) bu tasarımda **yoktur**. İstenirse ayrı, ayrıca rıza isteyen bir
  anahtar gerekir; önerim istememek (§11 soru 3).

## 5. Eren de okusun

### 5.1 Anahtar ve rıza

- Yer: Ezber sayfasının sonu ve Kulis kaynaklarında "PC'nden" grubu. Yalnız PC ile eşleşmiş kurulumda görünür.
  **Varsayılan kapalı [K]** (kullanıcı, 2026-12-03).
- Açarken pencere (`SahnePenceresi`), başlık "Eren de okusun mu?", gövde:
  "Her gün, günün özeti PC'ne gider ve Eren onu okuyup sana notlar yazar. Eren {saglayici}'in modeliyle çalıştığı
  için özet {saglayici}'e de ulaşır. Mesajlarının metni ve konumunun koordinatı özete hiç girmez. Kapatınca yeni özet
  gitmez; PC'deki özetleri ve notları silebilirsin, ama {saglayici}'e ulaşmış olanı bu uygulama geri alamaz."
  Düğmeler "Aç" / "Vazgeç". `{saglayici}` PC'nin bildirdiği addır (§5.3 `welcome`); bugünkü kurulumda "Anthropic".
  Gerekçe: Eren'in harness'tan bağımsızlığı (yol haritası §6) gelince sağlayıcı değişebilir; metin sabit bir ad
  taşırsa yalan olur.
- Anahtar iki yanlıdır: telefonun anahtarı PC'ye `ayar` olarak gider ve PC'de saklanır; PC kapalı anahtarla özet kabul
  etmez (`/gozlem`'deki kaynak anahtarı düzeniyle aynı).

### 5.2 Günlük özet

Telefon her gün, gözlemin günün ilk saatlik işinde, **önceki günün** özetini kurar ve bir sonraki bağlantıda
yollar. İçerik **[Ö]** (her satır özet ayarında ayrı işaretlenebilir; varsayılan sütunu):

| Bölüm | İçerik | Ayrıntı | Varsayılan |
|---|---|---|---|
| Kapsam | Her kaynağın o gün gözlenen oranı | %10 adımla | dahil |
| Telefon | Toplam ekran süresi, en uzun 5 uygulama (görünen ad), ilk ve son dokunuş | süre dakika, saat 15 dk'ya yuvarlı | dahil |
| Medya | En uzun 5 kanal ya da sanatçı ve süre | tek tek video ve parça adı **yok** **[?]** | dahil |
| PC | Tür başına süre, proje başına süre, commit sayısı, en uzun 10 alan adı ve süresi | | dahil |
| PC aramaları | Sorgu metinleri | | **hariç [?]** (§11 soru 4) |
| Yerler | Adlı yer başına süre ve 30 dk'ya yuvarlı bloklar; adsız yerler "adsız yer {n}" | koordinat **hiçbir zaman** | dahil |
| Sağlık | Uyku başlangıç ve bitişi (15 dk), adım toplamı | | dahil |
| Bildirimler | Uygulama başına sayı; en çok bildirim gelen 5 konuşma | konuşma adı yerine kararlı takma ad ("konuşma 4"); kullanıcının verdiği ad varsa o **[?]** | dahil |
| Planlar | §4.9'daki yapılandırılmış liste | | dahil |
| Ezber | O günün `taze` maddelerinin anahtarı ve cümlesi; kullanıcının `yanlis` dediği anahtarlar | Eren aynı şeyi yeniden söylemesin diye | dahil |

- **Asla girmez [K]:** ileti metni, koordinat, ham zaman serisi (15 dakikadan ince an), pencere başlığı, uygulamanın
  ajanda kayıtları (bağlı kipte asistan onları zaten kendi aracıyla görür; özet ikinci kopya taşımaz).
- Boyut sınırı 16 KiB (JSON). Aşarsa en alttaki listeler kısaltılır ve özet bunu bir alanla söyler.
- Gün sonu kapsamı %10'un altındaysa özet yollanmaz (boş günde asistan çalıştırılmaz).

### 5.3 Kanal: `/ozet`

- **Karar [Ö; sahibi Kol C].** Ağ geçidine beşinci yol: `/ozet`, kendi sürümüyle (`OZET_SURUMU` = 1), `ajanda`
  kapsamlı eşleşmiş cihaza açık; kimlik `/gozlem`'deki gibi aynı cihaz anahtarı, imza öneki `eren-ozet-auth-v1`,
  satırlar `kanal:ozet`, `kapsam:ajanda` (bir kanalın imzası öbüründe geçmez). Yeni eşleştirme yok.
- **Reddedilen: `/gozlem`'e yukarı çerçeve eklemek.** `/gozlem`'in bütün mahremiyet güvencesi "yukarı çerçeve veri
  taşıyamaz" değişmezine ve onu şemanın yapısından sabitleyen teste dayanıyor (`GOZLEM.md` "Mahremiyet"). Oraya bir
  veri çerçevesi eklemek o güvenceyi, anahtar kapalıyken de, sınanamaz hâle getirirdi. Ayrı kanalda iki güvence
  ayrı ayrı sınanır: `/gozlem` yine veri taşıyamaz; `/ozet` yalnız anahtar açıkken veri kabul eder.
- **Reddedilen: `/ajanda` eşitlemesine ya da asistanın sohbet kanalına koymak.** Özet ajanda kaydı değildir; sohbete
  girerse sohbet geçmişinde kalır ve silinemez olur.
- **Çerçeveler.** Yukarı: `hello`, `auth_response`, `ayar{acik}`, `ozet{gun, govde}` (katı şema, §5.2 alanları,
  bilinmeyen alan reddedilir), `notlar_iste{sonra_sira}`, `sil{}`. Aşağı: `auth_challenge`,
  `welcome{acik, saglayici, son_ozet_gunu, son_not_sira, ay_okuma, durum}`, `alindi{gun}`,
  `notlar{kayitlar, son_sira, devami}`, `tamam{islem}`, `error{code}`.
- **Değişmezler [K].** (1) PC anahtarı kapalıyken `ozet` çerçevesi diske hiçbir şey yazmadan `kapali` hatası alır.
  (2) Özet yalnız `/ozet` modülünün deposuna yazılır: `eren.db`'ye, `kulis\` günlüğüne ve servis günlüğüne girmez
  (günlüğe yalnız gün, boyut ve kod). (3) `/gozlem`'in şema testi ve `kulis-bagimlilik.test.ts` değişmeden geçer:
  özeti Kulis modülü değil, telefon kurar; PC'de Kulis modülü özete dokunmaz. (4) Özet modülünü yalnız gateway ve
  okuma işi içe aktarır; konuşma modülü ve genel asistan araçları aktarmaz (bağımlılık testi).
- Saat, hata kodları, kapanış kodları ve istemci akışı `GOZLEM.md`'deki düzeni izler; tel sözleşmesi Z11'de
  `apps/phone/docs/OZET.md` olarak yazılır.

### 5.4 PC'de saklama

`<veri kökü>\ozet\` **[Ö]**: `gelen\<gün>.json` (30 gün sonra silinir), `notlar.jsonl` (sıra numaralı; kullanıcı
silene dek, en çok 2 000 not, eskiden düşer), `durum.json` (anahtar, son okuma, ay sayacı, ardışık hata). Ajanda
deposundan ve Kulis günlüğünden ayrıdır. Silme komutu: `eren ozet sil` ve kanalın `sil` çerçevesi.

### 5.5 Eren'in okuması

- **İş [Ö].** Servisin iş oturumu düzeniyle (`server/src/isler.ts`) günde en çok bir kez çalışan "ezber okuması":
  saat ayarlanabilir (varsayılan 05:00), yeni özet yoksa çalışmaz.
- **Girdi.** Son özet + son 14 günün Ezber anahtarları + Eren'in son 20 notu (tekrarı önlemek için) + kullanıcının
  `yanlis` dediği anahtarlar. Girdi sınırı 64 KiB.
- **Araç.** İşe yalnız tek bir araç verilir: `ezber_notu_yaz{tur: "not" | "oneri", metin ≤ 600, dayanak_gunler[],
  oneri?{baslik, zaman}}`. Başka araç, dosya ve ağ erişimi yok. İş komutunun araç izin ve yasak listesi bugün var
  (`isler-komut.ts`, `--allowedTools` / `--disallowedTools`); bu işin yalnız bu aracı görmesi **[D?]**: Z12'nin ilk
  adımı. Not, en çok 5 tane, sonra iş biter.
- **Ses.** İşin yönergesi `KULIS.md` §10.1'in yasaklarını ve §2.2'deki eklenen sözcükleri taşır: yargı yok, sebep
  iddiası yok, teşhis yok. Not eylemsiz metindir: bağlantı, komut, telefon numarası taşımaz; telefon onları düz metin
  çizer (ajanda kaydının "eylemsiz veri" kuralıyla aynı).
- **Maliyet denetimi [K].** Günde en çok bir okuma; yeni özet yoksa ya da özet bir öncekiyle aynıysa okuma yok;
  girdi sınırı; ayda en çok 31 okuma (ayarlanabilir); 3 ardışık hata işi durdurur ve telefona söyler. Model servis
  ayarından gelir; önerim servisin tanıdığı en ucuz model **[?]** (§11 soru 5). Telefon ay sayacını gösterir: "Bu ay
  Eren {n} kez okudu." Seçenek: "haftada bir oku" (yedi özet birlikte, tek okuma).
- **Oturum dökümleri.** Asistanın çalıştırıcısı oturum dökümlerini PC diskine yazıyor olabilir **[D?]**; yazıyorsa
  özet orada da kalır. Z12'nin ilk adımı yeri bulmaktır; iş bittiğinde ve `sil` gelince o döküm de silinir. Bu
  doğrulanana dek rıza metni bir cümle daha taşır: "Özet, PC'deki asistanın oturum kayıtlarında da kalabilir."

### 5.6 Notların dönüşü ve gösterimi

- Telefon her `/ozet` bağlantısında `notlar_iste` ile yeni notları çeker (imleç `/gozlem`'deki gibi kalıcı).
- `not` türü Ezber sayfasının **"Eren'in notları"** bölümünde durur; `oneri` türü **fiş** olur, Kalam notu "Eren
  önerdi".
- Ayrım **[K]**: telefonun kendi maddeleri `kagitKart` üstünde mürekkep yazıdır (gözlenmiş olgu). Eren'in notu
  `aydinger` üstünde **kurşun** yazı, kesikli kurşun kenar, gölgesiz, altında Kalam imza "— Eren" ve `kucuk` `kursun`
  "PC'deki asistandan, {tarih}". Bu `DEFTER.md` §5.3'teki taslak dilidir: asistanın sözü kurşundur, kesinleşmemiştir.
  (`aydinger` 2026-12-03 geri almasında koddan kalktı; bu dilim onu kâğıt takımına Ezber için geri ekler.)
- Eren'in notunda "Doğru / Yanlış / Sil" vardır; "Yanlış" bir sonraki özetle Eren'e döner.

### 5.7 Anahtar kapanınca

1. Telefon `ayar{acik:false}` yollar; bundan sonra özet kurulmaz.
2. Kapatma penceresinde işaretli gelen iki satır: "PC'deki özetler ve Eren'in notları silinsin" (→ `sil`; PC
   `gelen\`, `notlar.jsonl` ve biliniyorsa oturum dökümlerini siler) ve "Bu telefondaki notları da sil".
3. Metin, geri alınamayanı söyler: "{saglayici}'e ulaşmış özetler bu uygulamanın elinde değil; onları ancak
   {saglayici} hesabının kendi ayarları yönetir." Sağlayıcının saklama süresi **[D?]**; belge ve uygulama bunun için
   süre söylemez.
4. PC'ye ulaşılamıyorsa `sil` kalıcı kuyruğa girer: "PC'deki kopya ilk bağlantıda silinecek."

### 5.8 Bozulma

| Durum | Metin |
|---|---|
| Eşleşmemiş | Anahtar görünmez |
| Servis `/ozet`'i tanımıyor | "PC'deki servis bu özelliği henüz tanımıyor." |
| PC'ye ulaşılamıyor | "PC'ye ulaşılamadı; {n} günün özeti bekliyor." (en çok 7 gün bekler, sonra en eskisi düşer) |
| Okuma işi durdu | "Eren son üç denemede okuyamadı; okuma durdu." Düğme "Yeniden dene" |
| Aylık sınır doldu | "Bu ayın okuma sınırı doldu; {tarih}'te sürer." |

## 6. Mahremiyet sözü (yeni hâli)

### 6.1 Cümle cümle

`KULIS-KAYNAKLAR.md` §3.1'deki üç grup cümlesi aşağıdakiyle değişir; Ezber sayfasının başında ayrıca kısa bir özet
cümlesi durur.

| Grup | Bugünkü cümle | Yeni cümle | Neden |
|---|---|---|---|
| Bu telefondan | "Bunlar telefondan çıkmaz; eşitlemeye ve asistana gitmez." | "Bunlar telefondan çıkmaz; eşitlemeye ve asistana gitmez. Tek istisna: 'Eren de okusun'u açarsan günün özeti PC'ne ve Eren'in model sağlayıcısına gider." | Anahtar açıkken eski cümle yalan olur |
| Bu telefondan (yeni ikinci cümle) | — | "Mesajlarının metni telefonda okunur ve saklanmaz; bulunan plan ajandana kayıt olarak girer ve öteki kayıtların gittiği yere gider." | İçerik okunuyor; plan kaydı eşitleniyor |
| PC'nden | "PC'n kendi kullanımını kendi diskine yazar ve yalnız bu telefona, aranızdaki özel ağdan yollar. Telefondan PC'ye Kulis verisi gitmez." | "PC'n kendi kullanımını ve tarayıcı geçmişinden site adlarını ve aramalarını kendi diskine yazar, yalnız bu telefona aranızdaki özel ağdan yollar. Telefondan PC'ye Kulis verisi gitmez; 'Eren de okusun' açıkken yalnız günün özeti gider." | Siteler ve aramalar yeni; özet istisnası |
| Hesaplarından | (değişmez) | (değişmez) | — |
| Ezber sayfası başı | — | "Suflörün senin hakkında öğrendikleri. Hepsi bu telefonda; 'Eren de okusun' açıksa günün özeti PC'ne de gider." (kapalıyken ikinci yarı yok) | Sayfanın kendi sözü |

Medya satırındaki "Bildirimlerin okunmaz." cümlesi (bugün `Kaynak.MEDYA` açıklaması, `GozlemTipleri.kt`;
`KULIS-KAYNAKLAR.md` §4.1 tablosu ve §7.7) şuna döner: "Bu izinle bildirimlerin okunmaz; bildirimleri yalnız
'Bildirimler' satırı, kendi izniyle okur." Ayrı izin çıkmıyorsa (§3.2 [D?]) cümle olduğu gibi kaldırılır; yanlış
kalmasındansa yok olması doğrudur.

### 6.2 Hangi veri nerede, hangi yoldan (eklenen satırlar)

| Veri | Doğduğu yer | Durduğu yer | Yol | Üçüncü taraf ne görür |
|---|---|---|---|---|
| Konum örneği, durak, yer | Telefon (Play Hizmetleri) | Telefon | Yok | Google, sistem konum hizmeti olarak örnekleri işler **[D?]** (bölgeyle aynı kabul) |
| Bildirim sayıları, konuşma adları | Telefon | Telefon | Yok | Hiçbir şey |
| Mesaj metni | Telefon (bildirim) | **Hiçbir yerde** | Yok | Hiçbir şey |
| Bildirimden eklenen plan | Telefon | Ajanda deposu | Bağlı kipte ajanda eşitlemesi | Asistan, ajanda araçlarıyla (her kayıt gibi) |
| Site adı, arama sorgusu | PC (tarayıcı geçmişi) | PC'de tampon, telefonda kalıcı | PC → telefon, Tailscale | Hiçbir şey |
| Günlük özet | Telefon | PC (30 gün) | Telefon → PC (`/ozet`), anahtar açıkken | Asistanın model sağlayıcısı (okuma sırasında) |
| Eren'in notları | PC (asistan) | PC ve telefon | PC → telefon (`/ozet`) | Model sağlayıcısı (üretirken) |

### 6.3 Bu özelliğin bozduğu kararlar

| # | Belge ve bölüm | Eski karar | Ne olur |
|---|---|---|---|
| 1 | `KULIS-KAYNAKLAR.md` §1, yapısal karar 1 "Tek yön [K]" | Telefonun topladığı hiçbir şey telefondan çıkmaz | "Eren de okusun" açıkken türetilmiş günlük özet çıkar; yalnız `/ozet`'ten. `/gozlem` için karar aynen geçerli |
| 2 | `KULIS-KAYNAKLAR.md` §3.1 [K] | Üç cümle | §6.1'deki hâli |
| 3 | `KULIS-KAYNAKLAR.md` §3.3 "Bildirim erişimi" ve §9 soru 4 (kabul 2026-11-29) | Bildirimler okunmaz; izin satırı "Bildirimlerin okunmaz." | `MedyaDinleyici` için doğru kalır (test aynen); uygulama düzeyinde bozulur: yeni `BildirimDinleyici` sayar ve mesajlaşma bildirimini okur |
| 4 | `KULIS-KAYNAKLAR.md` §3.3 "Asistan ve PC" | Gözlem günlüğünü hiçbir asistan aracı, istem ya da özet taşımaz | PC günlüğünün kendisi yine taşınmaz; ama özet PC verisinden türeyen süreleri ve site adlarını taşır ve asistan onu okur |
| 5 | `KULIS-KAYNAKLAR.md` §3.4 (c) | Yayın koşulu: dinleyicinin geri çağrıları boş | (c) `MedyaDinleyici` için kalır; (d) ve (e) eklenir (§6.4) |
| 6 | `KULIS-KAYNAKLAR.md` §4.3 "Kaynakta küçültme [K]", madde 1 | `site` yalnız kapalı listedeki medya, mesaj ve sosyal siteler | Bütün alan adları (tarayıcı geçmişinden) ve arama sorguları; pencere başlığını atma kuralı aynen |
| 7 | `KULIS-KAYNAKLAR.md` §7.7 ve `KULIS.md` §5.11, §15 "Gizlilik metni" | Kaynak bölümünün cümleleri | §6.1; yeni satırlar §8.7 |
| 8 | Sözleşme kuralı: insan olmayan yoldan doğan kayıt taslaktır (`ajanda-araclar.ts`; `apps/phone/docs/AJANDA.md`) | Otomasyon taslak doğurur | `bildirim` yolu taslak doğurmaz (§4.7); öteki otomasyon kuralları aynen |
| 9 | `YOL-HARITASI.md` §2, 2026-11-27 "varış saatleri PC'ye gitmez" | Bölgedeki varış anları PC'ye gitmez | Bölgenin varış anları yine gitmez; ama anahtar açıkken özet adlı yerlerde geçen zamanı 30 dakikalık bloklarla taşır. Kısmen bozulur |

Bozulmayan ama dokunulan: `KULIS-KAYNAKLAR.md` §1 karar 2 ("Üçüncü tarafa yalnız PC sorar") korunur: telefon yine
yalnız kendi PC'siyle konuşur; model sağlayıcısına PC gider. Yol haritası §3.3 "uygulama geliştiriciye hiçbir veri
yollamaz" korunur. `KULIS-KAYNAKLAR.md` §4.1 "Mesajlaşma uygulamaları [K]" (sesli mesajın medya oturumu yazılmaz)
korunur; o kural medya defteri içindir.

### 6.4 Yayın koşulu

`KULIS-KAYNAKLAR.md` §3.4'ün (a), (b), (c) maddeleri sürer; eklenir:

- (d) **Mesaj metni diske ve ağa gitmiyor**: §3.3'teki bayt kodu testi; ayrıca uçtan uca testte sahte bir
  mesajlaşma bildirimi işlendikten sonra `noBackupFilesDir/gozlem`, ajanda deposu ve `/ozet` çerçeveleri metnin
  ayırt edici bir parçası için taranır.
- (e) **Özet kapalıyken gitmiyor ve kapsamı aşmıyor**: telefon tarafında anahtar kapalıyken `/ozet` bağlantısı hiç
  açılmaz; PC tarafında kapalı anahtarla gelen `ozet` diske yazılmaz (§5.3 değişmez 1); özet şeması koordinat ve
  metin alanı kabul etmez (şema testi, `/gozlem`'in yöntemiyle).

## 7. Bağımsız kip ve Play

### 7.1 Parça parça

| Parça | Bağımsız kip (PC yok) | Play derlemesi | Tetiklediği Play konusu |
|---|---|---|---|
| Ezber motoru ve sayfası (var olan kaynaklarla) | Tam | Evet | Yeni izin yok; Kulis'in mevcut beyanları (yol haritası §5 "Kulis'in getirdiği izinler") |
| Rutin fişleri | Tam | Evet | Yok |
| Bildirim sayıları | Tam | Muhtemelen **[D?]** | Bildirim dinleyicisi özel erişimi; belirgin açıklama ve Veri güvenliği formu **[D?]** |
| Mesajlardaki planlar | Tam (yerel yazar, §4.7) | **İlk sürümde hayır [Ö]** | Başkalarının iletilerine erişim: kişisel ve hassas veri için belirgin açıklama ve rıza kuralı **[D?]**; veri cihazdan çıkmadığı için "toplama" sayılmaması **[D?]** (yol haritası §5 madde 5'in tanımına göre beklenen) |
| Yerler | Tam (Play Hizmetleri varsa) | **İlk sürümde hayır [Ö]** | Arka plan konumu: yol haritası §5 madde 1 (R) kolaylık ve kişiselleştirmeyi "minimal fayda" sayar; Yerler tam olarak bu sınıfa düşer, beyanın reddi beklenir **[D?]**. F-Droid derlemesine giremez (Play Hizmetleri) |
| Health Connect | Tam | K2'nin koşuluyla | Health Connect beyan formu **[D?]** (`KULIS-KAYNAKLAR.md` §3.3) |
| PC siteleri ve aramaları | Yok (PC gerekir) | Telefon tarafı yalnız veri alır | Yok (PC tarafı) |
| Eren de okusun | Yok | Bağlı kipte, anahtar arkasında | Veri kullanıcının kendi sunucusuna, oradan model sağlayıcısına gider: Veri güvenliği formunda "paylaşım" sayılıp sayılmadığı **[D?]**; asistanın ürettiği notları gösteren uygulamalara yapay zekâ içeriği politikasının uygulanıp uygulanmadığı **[D?]** |

Sonuç **[Ö]**: ilk Play sürümü Ezber'i var olan kaynaklarla ve rutin fişleriyle taşır; bildirim sayıları beyan
araştırmasından sonra girer; mesaj içeriği ve Yerler ayrı beyanla ve ayrı sürümle gelir. Kullanıcının kendi
derlemesinde hepsi açıktır.

### 7.2 Derleme bayrakları

Bölgenin G6 kuralı gibi (yol haritası §4.4): üç parça derlemede ayrı açılıp kapanır **[Ö]**: `ezber.yerler`,
`ezber.bildirim` (sayılar ve planlar), `ezber.eren`. Kapalıyken bileşen manifeste **hiç girmez** (izin satırı ve
servis bildirimi dahil); bu yüzden bayrak bir kaynak kümesi ya da ürün çeşidi olarak kurulur, çalışma anı ayarı
olarak değil. Biçimi derleme dosyasının sahibi (Kol U) ve manifestin sahibi (koordinatör) seçer.

## 8. Ekran (Defter dili)

### 8.1 Giriş noktaları

- **Kulis'te Ezber kartı.** Kulis sayfa sırasında (`KULIS-KAYNAKLAR.md` §7.8) Notlar'dan sonra, Rekorlar'dan önce:
  `KagitKart`, solda 56 dp suflör kutusu gravürü (`KULIS.md` §11 K2), sağda `kulisBolum` "Ezber" ve `kucuk` satır
  "{n} fiş bekliyor · {m} yeni madde" (ikisi de sıfırsa "Son bakış {tarih}"). Dokununca Ezber sayfası, `kagit()`
  geçişiyle.
- **Bugün ve Takvim'de** kendiliğinden eklenen kartın "bildirimden" Kalam notu (§4.6).
- **Bildirim**: "Plana ekledim" (§4.6) ve günde en çok bir kez, yeni fiş varsa sessiz bildirim "Suflörün {n} önerisi
  var." (kanal varsayılan sessiz) **[Ö]**.

### 8.2 Ezber sayfası iskeleti

Tam sayfa, `kagitDokusu`; Kulis'in geriye bakan sayfa dili (`DEFTER.md` §2.2). Sıra:

1. **Baş.** Yırtık kenarlı kapak gravürü (suflör kutusu); Besley `kulisBolum` "Ezber"; `govde` `kursun` §6.1'deki
   sayfa cümlesi. Sağ üstte `YuvarlakDugme` geri.
2. **Bekleyen fişler** (§8.3): en çok 3 görünür, fazlası "Tümü ({n})" metin bağlantısıyla.
3. **Son eklenenler** (§8.4): son 14 günün kendiliğinden eklenen planları.
4. **Öğrendiklerim** (§8.5): gruplar Rutinler, Yerler, İlgi, Konuşmalar, Gün ritmi, Değişimler; her grupta en çok 5
   madde, fazlası "Tümü".
5. **Eren'in notları** (§8.6): yalnız anahtar açıksa ya da telefonda not varsa.
6. **Eskiler**: katlanmış satır "Eskiler ({n})".
7. **Ezberin ayarları**: "Kaynaklar" (Kulis kaynak bölümüne götürür), "Otomatik ekleme" anahtarı ve cümlesi,
   "Eren de okusun" anahtarı (yalnız eşleşmişse), en altta metin bağlantısı "Ezberi sil".

Bölüm başlıkları `etiket` 600 `kursun` (`DEFTER.md` §4.3). Boş bölüm başlığı gösterilmez.

### 8.3 Fişler (öneriler)

- **Biçim.** `DEFTER.md` §5.3 "Taslak" kartının dili (Sahne'de geri alındı, Ezber'in fişinde kalır): `aydinger`
  zemin (renk geri almada koddan kalktı; fiş dilimi onu kâğıt takımına Ezber için geri ekler), 1.5 dp kesikli `kursun` kenar,
  gölge yok, başlık `kursun`. Kalam notu kökeni söyler: "ezberden" (rutin), "bildirimden" (mesaj), "Eren önerdi".
  Altında `kucuk` `kursun` dayanak: "Son 6 haftanın 5'inde." / "{uygulama} · {konuşma} · {saat}".
- **Eylemler.** Birincil "Ekle", ikincil "Değil", metin bağlantısı "Düzenle" (Form'u önerilen değerlerle açar).
  Saat belirsizse (§4.2 adım 3) başlık altında iki seçenek `ElElipsi` ile seçilir: "08:00" / "20:00"; seçilmeden
  "Ekle" etkisizdir.
- **Ekle.** `DEFTER.md` §7.3 mürekkeple geçme (belirteci geri almada koddan kalktı; fiş dilimi Ezber için geri
  ekler); kayıt kullanıcının emriyle (insan yolu `elle`) doğar: onaylayan
  kullanıcıdır, köken yalan değildir. Rutin fişi haftalık tekrarlı kayıt önerir; çekirdeğin telefondan tekrarlı kayıt
  eklemeyi desteklediği **[D?]** (tekrar arayüzü henüz yok, yol haritası §7.1): desteklemiyorsa fiş bir sonraki
  örneği tek kayıt olarak ekler ve bunu söyler.
- **Değil.** Fiş solarak kalkar; tost "Bunu bir daha önermeyeceğim. Geri al". Aynı anahtar 90 gün önerilmez.
- Fişin ömrü: plan fişi zamanı geçince, rutin fişi 14 gün sonra kendiliğinden düşer.

### 8.4 Son eklenenler

`CizgiliSayfa` satırları: solda `maviKalem` gün ve saat ("Cmt 20:00"), ortada başlık `murekkep`, altında `kucuk`
`kursun` köken; sağda metin bağlantısı "Geri al". Geri alınmış satır `kursun` + `ElUstuCizgisi`, sağda Kalam
"geri alındı"; başlık satır sınırsız okunur, çizgi her satırın ortasından geçer (dar ekranda kesilmez). Bölümün
altında özet satırı (yalnız kip açıkken): "Otomatik ekleme açık · son 30 günde {n} plan, {k}'si geri alındı"; sıfırlar
doğal söylenir ("son 30 günde eklediğim plan yok", "{n} plan, hiçbiri geri alınmadı"). Başlık "Son eklenenler" liste
boşken de durur; liste boş ama son 30 günde eklenen varsa altında "Son iki haftada kendiliğinden eklediğim plan
yok.". Ölçüm satırı ("Otomatik ekleme ölçülüyor: 20 plandan 12'si") ölçüm kapısıyla kalktı (§4.4, 2026-12-04).

Teslim edilen (Z7 ekran; `ekran/sahne/ezber/SonEklenenler.kt`): özet satırı yalnız burada; durmuş ya da kapalı kipte
satır yok. Bölüm "Mesajlardaki planlar" kapalıyken hiç yok; satırı ve özet satırı yoksa da yok. Bir kezlik duyuru notu
yok (kapının "açıldı" cümlesi kapıyla kalktı); kendini durdurmanın cümlesi geri almanın tostunda ve anahtarın altında
kalıcıdır. Geri almada kullanıcı kaydı değiştirmişse
onay penceresi: "Plan kaldırılsın mı?" / "Bu planı değiştirmiştin. Yine de kaldırayım mı?" / "Vazgeç" · "Kaldır".
"Otomatik ekleme" anahtarı yalnız "Ezberin ayarları"ndadır (§8.2.7): yalnız kip açıkken açık; durmuşken açmak yeniden
açar; altındaki cümle üç kipi söyler, açıkken eski serviste §4.7'nin cümlesini.
Yazı ölçeği ≥ 1.5'te satırın sütunları alt alta iner. Kart notu ve Köken satırı kayıttan karar verir (`bildirim` yolu,
`elle_alanlar` boş, `olusturma_ms` 7 günden genç; eklenenler defteri okunmaz): "Kulis geçmişini sil"den sonra da kalır.
Boyalı kartta not takımın yazı rengindedir (`kursun` boyalı zeminde 4.5:1'i tutmaz). Ayrıntı'da Köken satırı "Ekleyen"in
yerini alır ("Bir mesaj bildiriminden kendiliğinden ekledim.", "Geri al"); geri alınca ayrıntı kapanır, tost "Geri aldım: …".

### 8.5 Öğrendiklerim

- Madde satırı (`CizgiliSayfa`): cümle Ysabeau `govde` `murekkep`, altında `kucuk` `kursun` dayanak ("6 haftanın
  5'inde · 3 Kasım'dan beri"). `dogru` işaretli maddenin solunda 16 dp `ElTiki`. `soluyor` madde `kursun`.
- Dokununca madde açılır: dayanak günlerinin küçük çetelesi (gözlenen hafta başına bir çentik, tutanlar mürekkep,
  tutmayanlar `oluk`), ve dört eylem metin bağlantısı: "Doğru", "Yanlış", "Düzelt" (adlı maddelerde), "Unut".
- Yerler grubunda adsız yer satırı: "Adsız yer 3 · bu hafta 6 sa" ve "Adlandır" bağlantısı. Harita yok (§3.1).
- Konuşmalar grubunda yalnız sayı ve ad; sıralama sayıya göre; çubuk ya da renk yok (karşılaştırma ilişki yorumuna
  çağırır).

### 8.6 Eren'in notları

§5.6'daki biçim. En yeni üstte, en çok 5 görünür. Her notun altında `kucuk` `kursun` "PC'deki asistandan, {tarih} ·
{n} güne bakarak" ve metin bağlantıları "Doğru", "Yanlış", "Sil". Anahtar kapalıyken eski notlar kalırsa bölüm başında
`kursun` satır: "Eren şu an okumuyor; bunlar önceki notları."

### 8.7 Kaynak satırları (Kulis kaynaklarına eklenenler)

`KULIS-KAYNAKLAR.md` §7.7'nin tablosuna:

| Grup | Kaynak | Açıklama | Sağda |
|---|---|---|---|
| Bu telefondan | Yerler | "Nerelerde ne kadar zaman geçirdiğin. Konumun telefondan çıkmaz; harita ve adres kullanılmaz." | "İzin ver" ya da anahtar |
| | Bildirimler | "Hangi uygulamadan ve hangi konuşmadan kaç bildirim geldiği. Bildirim metni okunmaz." | "Ayarlardan izin ver" ya da anahtar |
| | Mesajlardaki planlar | Otomatik ekleme açıkken "Mesajların telefonda okunur, plan aranır, metin saklanmaz; plan bulursam ajandana konuşmanın adıyla eklerim, emin olmadığımı Ezber'de öneri olarak gösteririm."; kapalı ya da durmuşken "… plan bulursam konuşmanın adıyla Ezber'de öneri olarak gösteririm, sen eklersen ajandana girer." | Anahtar (varsayılan kapalı); açılınca dışlanan uygulamalar listesi |
| PC'nden | PC kullanımı altında ikinci anahtar | "Siteler ve aramalar: tarayıcı geçmişinden site adları ve arama sorguları. Sayfa adresi ve başlığı saklanmaz." | Anahtar |
| | Eren de okusun | "Her gün günün özeti PC'ne gider, Eren okuyup not yazar; özet {saglayici}'e de ulaşır." | Anahtar (varsayılan kapalı), altında "Bu ay {n} okuma" |

- Yerler ve Mesajlardaki planlar açılmadan önce **açık bilgilendirme** (`DEFTER.md` §6.14'ün kâğıt
  dili; Sahne'nin `ekranlar/IzinAni.kt`'si geri almada eski görünüşüne döndü, örnek alınmaz): Kalam 20 sp tek not ve iki düğme. Yerler: "Nerelerde zaman geçirdiğini öğrenmem için konumuna, uygulama
  kapalıyken de, bakmam gerekiyor. Konumun bu telefondan çıkmaz." / "Devam" · "Şimdi değil". Planlar: §4.8'in
  cümlesi / "Aç" · "Şimdi değil".
- Teslim edilen (Z7 ekran): otomatik ekleme açıkken bağlı servis `bildirim` yolunu bilmiyorsa "Mesajlardaki planlar"
  satırının durumu "Açık; … PC servisi güncel değil; planlar şimdilik onayına sunuluyor. Kapatınca …" der (§4.7).
  Satırın açıklaması ve açma bilgisi otomatik eklemenin kipine göre söyler (2026-12-04): kip açık ve servis güncelse
  "eklerim … tek dokunuşla geri alırsın", kullanıcı kapattıysa, kip kendini durdurduysa ya da servis eskiyse "öneri
  olarak gösteririm, sen eklersen ajandana girer" (`MesajPlanDurumu.kendiliginden`). Kullanıcının seçimi anahtar
  kapanınca da kalır, açma bilgisi açınca olacak olanı söyler: servisin güncelliği anahtar kapalıyken de sorulur, eski
  serviste ilk açılışta da "eklerim" denmez; plan durumu okunmadıysa ya da okunamadıysa kip bilinmez, açma bilgisi
  "eklerim" demez (`MesajPlanMetni.bilgiKendiliginden`). Kip başka yerde değişince (Ezber'in anahtarı, kendini
  durdurma) satır ekranda kalmışsa hemen tazelenir. "Kapatınca bekleyen öneriler ve eklenen planların
  listesi silinir; ajandadaki kayıtlar kalır." "Kulis geçmişini sil" dökümü "kendiliğinden eklenen planların listesi"ni
  sayar (eski "ölçüm sayacı" yerine). Kapatmak da bildirim kaynağının silinmesi de ("Kulis geçmişini sil" dahil)
  "Plana ekledim" bildiriminin kendi defterini (`eklenen_bildirimi` tercih dosyası: tarih, saat, konuşmanın adıyla
  başlık) siler ve ekrandaki bildirimi kaldırır; o dosya yedeğe ve cihazdan cihaza aktarıma girmez
  (`kulis_veri_kurallari.xml`).
- "Kulis geçmişini sil" onayına eklenen satırlar (hepsi işaretli gelir): "Konum geçmişi", "Bildirim sayıları",
  "Site ve arama geçmişi", "Eren'e giden özetler ve notlar (PC'de)".

### 8.8 Durumlar

| Durum | Ne zaman | Görünüm |
|---|---|---|
| Öğreniyor | Hiçbir kaynak 14 gün gözlenmedi | Öğrendiklerim yerine Kulis'in "Öğreniyor" kartı (`KULIS.md` §6): çetele ve "Suflör ezberliyor. {kalanGun} gün daha izlerse ilk maddeleri yazacak." Fişler ve son eklenenler yine görünür |
| Kaynaksız | Ajanda dışında açık kaynak yok | `NotKagidi`, Kalam "Kaynak açarsan ezberlemeye başlarım." ve "Kaynaklar" düğmesi |
| Dolu | Olağan | §8.2 |
| Hesaplanıyor | İlk açılışta madde yok ama hesap sürüyor | `DEFTER.md` §6.13 iskeleti; dönen çark yok |
| Hata | Depo okunamadı | `DEFTER.md` §6.13 hata notu: "Ezber okunamadı." / "Yeniden dene"; "Ezberi sil" erişilir kalır (`KULIS.md` §17 Hata satırının dersi) |

### 8.9 Erişilebilirlik

- Fiş, onaylı kart ve Eren notu arasındaki fark yalnız renkte değildir: kesikli kenar, gölgenin yokluğu, Kalam
  kökeni ve imza (`DEFTER.md` §5.3'teki dört kanal). TalkBack fişi "Öneri, ezberden: {cümle}. Ekle düğmesi." diye,
  Eren notunu "Eren'in notu, {tarih}: {metin}" diye okur.
- Dayanak çetelesinin TalkBack karşılığı cümledir: "6 haftanın 5'inde görüldü."
- 320 dp genişlikte fiş düğmeleri alt alta iner (`DEFTER.md` §10.5).

## 9. Uygulama sırası

Alanlar: **motor** (`android/.../gozlem/` ve yeni `android/.../ezber/`), **ekran** (`android/.../ekran/sahne/kulis/`
ve yeni `ekran/sahne/ezber/`), **köprü** (`apps/phone/protocol`, telefondaki istemciler), **PC servisi**
(`apps/phone/server`), **sözleşme** (ajanda sözleşmesi, Rust modeli).

| Dilim | Alan | Önkoşul | Bitti tanımı | İlk ölçüm adımı |
|---|---|---|---|---|
| **Z1 Ezber motoru** | motor | Yok | Madde modeli, anahtar, yaşam döngüsü, işaret tablosu, "Ezberi sil" ve "Unut"; var olan kaynaklardan `rutin.is`, `ilgi.medya`, `ritim.*`, `degisim`; eşikler ve yasak sözcük listesi birim testli; sahte depoyla 60 günlük senaryo | — |
| **Z2 Ezber sayfası** | ekran | Z1'in arayüzü (sahte veriyle başlayabilir) | §8.1–§8.8; Kulis kartı; ekran görüntü testleri açık ve koyu temada; Kulis'in mevcut görüntüleri değişmemiş | — |
| **Z3 Bildirim dinleyicisi ve sayılar** | motor, ekran (kaynak satırı), manifest | Yok | `BildirimDinleyici`, `BILDIRIM` kaynağı, sayılar, konuşma tablosu, kapsam; `MedyaDinleyiciTest` değişmeden geçiyor; yeni bayt kodu testi: içerik alanları okunmuyor; `konusma` maddeleri | İki dinleyici bileşeni Ayarlar'da ayrı izin mi (§3.2 [D?]); hangi mesajlaşma uygulaması `MessagingStyle` ve gönderen adı veriyor |
| **Z4 Plan tanıyıcı** | motor (saf) | Yok | §4.2–§4.3 kuralları; ≥ 300 iletilik sentetik derlem; kesin sınıfta yanlış pozitif sıfır; derlem sonucu bu belgeye yazılmış | — |
| **Z5 Bildirimden fiş** | motor, ekran | Z2, Z3, Z4 | `MesajOkuyucu` ve bayt kodu testi (§3.3); tekilleştirme (§4.5); plan fişleri; uçtan uca metin tarama testi (§6.4 d) | Kullanıcının yanıtı bildirimde görünüyor mu (§4.3 yol C), grup ve birebirde; iş profili |
| **Z6 Sözleşme: `bildirim` yolu** | sözleşme, PC servisi, Rust | D5 (müzakere) | §4.7'nin dört kuralı protokolde, serviste ve Rust'ta aynı vektörlerle; eski serviste yetenek kapalı; `AJANDA.md` güncel | — |
| **Z7 Kendiliğinden ekleme** | motor, ekran, `alarm/Bildirimler.kt` | Z5, Z6 | §4.6 akışı; "Plana ekledim" bildirimi ve "Geri al"; Köken satırı; kendini durdurma; yerel kipte ve bağlı kipte sınanmış | Ölçüm kapısı kalktı (kullanıcı kararı 2026-12-04: "otomatik ekleme olsun", kip baştan açık; bildirilen olay da birebirde eklenir, §4.3). Gerçek kullanımın geri alma oranı (son 30 gün özet satırı) bu belgeye yazılır |
| **Z8 Yerler** | motor, ekran, manifest, derleme | Z1; Play Hizmetleri bağımlılığı (bölgeyle ortak karar) | Konum örneği, durak, yer, adlandırma, `rutin.yer`, `yer.*` maddeleri, ad fişleri, "Bölge olarak kaydet"; kaynak satırı ve açık bilgilendirme | **Pil**: 3 gün varsayılan ayarla, 3 gün 20 dk aralıkla; `dumpsys batterystats` ve günlük teslim sayısı; tavan günde %2 **[Ö]**, aşarsa aralık büyür. Üretici pil kısıtında örneklerin sürüp sürmediği |
| **Z9 Rutin fişleri** | motor, ekran | Z1, Z2 (yer rutinleri için Z8) | Rutin → fiş → `elle` yoluyla kayıt; tekrarlı kayıt ya da tek örnek | Çekirdeğin telefondan tekrarlı kayıt eklemeyi desteklemesi (§8.3 [D?]) |
| **Z10 PC siteleri ve aramaları** | PC servisi, köprü, motor | K4 (telefon istemcisi), K5 | Geçmiş okuyucu, alan adı ve sorgu kayıtları, bellekte başlık eşleştirmesi; `/gozlem` yeni kayıt tipleri ve `siteler` anahtarı; telefonda `ilgi.site`, `ilgi.arama`; ham başlığın diske yazılmadığını sabitleyen test sürüyor | Tarayıcı açıkken geçmiş dosyası kopyalanıyor mu; tablo ve alan adları; başlık eşleşme oranı (%70 altındaysa süre yalnız "tarayıcı" kalır) |
| **Z11 `/ozet` kanalı ve PC deposu** | köprü, PC servisi | Yok | Şemalar, vektörler, servis ucu, depo, silme, `OZET.md`; §5.3'teki dört değişmezin testleri; `/gozlem` testleri değişmeden geçiyor | — |
| **Z12 Eren okuması ve notlar** | PC servisi, motor, ekran | Z11, Z1, Z2 | Telefonda özet kurucu ve istemci; PC'de okuma işi, tek araç, maliyet sınırları, aylık sayaç; notlar ve Eren fişleri ekranda; anahtar kapatma akışı | İş oturumunun yalnız tek aracı görmesi; asistan oturum dökümlerinin yeri ve silinmesi (§5.5 [D?]); bir okumanın gerçek maliyeti |

- **Hemen ve paralel başlayabilenler:** Z1, Z3, Z4, Z6, Z11; Z8'in pil ölçümü (yalnız ölçüm uygulamasıyla, Play
  Hizmetleri bağımlılığı ana uygulamaya girmeden: yol haritası §4.6'daki `apps/ajanda-bolge-olcum` düzeni).
- **Sıra:** Z2 Z1'den sonra birleşir; Z5 Z2+Z3+Z4'ten; Z7 Z5+Z6'dan; Z12 Z11+Z1+Z2'den; Z10 K4 ve K5'ten.
- **Ortak dosyalar** (yol haritası §7.3 düzeninde, koordinatörle sıraya girer):
  - `gozlem/GozlemTipleri.kt` `Kaynak` (Z3 `BILDIRIM`, Z5 `PLAN`, Z8 `KONUM`) ve `gozlem/GozlemDeposu.kt` `Defter`
    (Z3, Z8): paralel dilimler ayrı satır ekler. `Kaynak.MEDYA` açıklaması §6.1'e göre Z3'te değişir.
  - `res/xml/kulis_veri_kurallari.xml`: yeni tercih ve defter dosyaları (Z3, Z5, Z8, Z12).
  - `AndroidManifest.xml`: `BildirimDinleyici` (Z3), konum izinleri ve alıcı (Z8); yalnız koordinatör uygular.
  - `app/build.gradle.kts`: Play Hizmetleri konum (Z8), derleme bayrakları (§7.2); sahibi Kol U.
  - `alarm/Bildirimler.kt`: "Eklenen planlar" kanalı (Z7), fiş bildirimi (Z5).
  - `apps/phone/protocol/src/ajanda.ts`, `cekirdek/src/model/kayit.rs`, vektörler (Z6; Kol C ve B).
  - `apps/phone/protocol/src/gozlem.ts`, vektörleri, `GOZLEM.md` (Z10); `server/src/gateway.ts` yol dağıtımı (Z11).

## 10. Riskler ve ilk adımda ölçülecekler

| Dilim | Doğrulanmamış | Nasıl ölçülür | Tutmazsa |
|---|---|---|---|
| Z3 | İkinci dinleyici ayrı izin satırı mı; Android 12+ bildirim türü süzgecinde sayılar için hangi türlerin açılması gerektiği | Cihazda iki bileşenle | Tek izin çıkıyorsa medya satırının "okunmaz" cümlesi kalkar (§6.1); süzgeç türü ayarlanır |
| Z3, Z5 | Mesajlaşma uygulamalarının `MessagingStyle`, gönderen adı, ileti zaman damgası verip vermediği | Cihazda yaygın üç mesajlaşma uygulaması ve SMS | Başlık ve metin alanına düşülür; ileti anı yerine bildirim anı |
| Z5 | Kullanıcının kendi yanıtının bildirimde görünmesi (yol C) | Aynı deney, yanıtı bildirimden ve uygulamadan vererek | Yol C yok sayılır; yalnız A ve B |
| Z5 | Dinleyicinin iş profilini görmesi | Cihazda | Görüyorsa iş profili dışlanır |
| Z8 | Toplu konum tesliminin gerçek aralığı, pil maliyeti, üretici pil kısıtında sürmesi | §9 Z8 satırı | Aralık büyür; sürmüyorsa kapsam boşluğu dürüstçe gösterilir, pil muafiyeti istenmez, söylenir |
| Z8 | Kapalı alanda doğruluk ve aynı binadaki iki yerin ayrılması | 3 gün, bilinen yerlerle | 150 m eşiği büyütülür; iki yer tek yer kalır |
| Z10 | Geçmiş dosyasının kilitli olması; tablo adları; başlık eşleşmesi | Kendi makinede | Yalnız ziyaret sayısı kalır, süre yok |
| Z12 | Okuma işinin araç kısıtı; oturum dökümleri; bir okumanın maliyeti | İlk okumalar | Kısıt kurulamazsa okuma araçsız çalışır ve notlar işin çıktısından ayrıştırılır; dökümler silinemiyorsa rıza metni söyler |
| Hepsi | Play politikaları (§7.1'deki her [D?]) | Yayından önce güncel politika sayfası | Parça Play derlemesinden çıkar |

Kalıcı riskler: tanıyıcı Türkçe gündelik dilin küçük bir kısmını kapsar ve öyle kalacaktır (kesinlik bilinçli olarak
duyarlılığa yeğlendi); konum kaynağı pil ve üretici kısıtlarına açıktır; günlük okuma kullanıcının asistan kotasını
her gün harcar; konuşma adları ajanda kayıtlarına girdiği için bağlı kipte asistanın da gördüğü bir veri olur.

## 11. Kullanıcının karar vermesi gerekenler

İş aşağıdaki önerilerle ilerler; her biri sonradan değiştirilebilir.

| # | Soru | Öneri (varsayılan) |
|---|---|---|
| 1 | **Otomatik ekleme hemen mi açılsın, kısa bir ölçümden sonra mı?** | **Yanıtlandı (kullanıcı kararı 2026-12-04: "otomatik ekleme olsun"):** hemen açık; "Mesajlardaki planlar" açıkken ölçüm beklenmez, birebirde bildirilen olay da eklenir (§4.3, §4.4). Kendini durdurma, geri alma ve anahtar kalır. Eski öneri (20 planlık ölçüm) kalktı |
| 2 | **Eren'e giden özette kişiler adıyla mı, takma adla mı?** Adlar başkalarına ait ve özet model sağlayıcısına gidiyor | Takma ad ("konuşma 4"); senin verdiğin ad ("annem" gibi) varsa o |
| 3 | **Belirsiz mesajları Eren'e sormak (metni yollamak) ister misin?** | Hayır; mesaj metni hiçbir zaman telefondan çıkmasın |
| 4 | **Arama sorguların Eren'e gitsin mi?** Telefonda Ezber yine görür | Hayır; özette yalnız site adları |
| 5 | **Eren ne sıklıkla, hangi modelle okusun?** Her okuma kotandan harcar | Günde bir, ayda en çok 31, servisin tanıdığı en ucuz model; istersen haftada bir |
| 6 | **Grup konuşmalarındaki planlar da kendiliğinden eklensin mi?** | Hayır, yalnız fiş; birebir konuşmalar kendiliğinden |
| 7 | **"Bütün siteler" pencere başlıklarını da kapsasın mı?** Bu tasarım tarayıcı geçmişinden site adı ve aramayı alır, belge ve sayfa başlığını yine atar | Hayır; site adı ve arama yeter |
| 8 | **Hangi tarayıcıları kullanıyorsun?** (bilgi) | Chromium ailesi ve Firefox desteklenir |
| 9 | **Video ve şarkı adları özete girsin mi?** | Hayır; yalnız kanal ve sanatçı |
| 10 | **Play'deki ilk sürüm Yerler ve mesaj okumasız çıksın mı?** | Evet; ikisi ayrı beyanla sonra (senin derlemende baştan açık) |

## 12. Eski belgelere düşülecek düzeltmeler

Bu belge eski belgeleri değiştirmedi; birleştiren şunları yapar:

- `KULIS-KAYNAKLAR.md`: §0 tablosuna "Ezber: `EZBER.md`" satırı; §1 karar 1'e istisna cümlesi ve bu belgeye bağlantı;
  §3.1'i §6.1 ile değiştirme; §3.2 tablosuna §6.2'nin satırları; §3.3 "Bildirim erişimi" ve "Asistan ve PC"
  maddelerine §6.3 #3 ve #4; §3.4'e (d) ve (e); §4.1 izin metni ve §7.7 medya satırı (§6.1 son paragraf); §4.3
  madde 1'e siteler istisnası; §7.7'ye §8.7 satırları; §7.8 sayfa sırasına "Ezber kartı"; §9 soru 4'ün altına
  "2026-12-03: bildirim okuma ayrı bileşenle geldi (`EZBER.md` §3.2)".
- `KULIS.md`: §5.11 ve §15 "Gizlilik metni" maddelerine `KULIS-KAYNAKLAR.md` §3.1'in yeni hâline bağlantı (§17 tablosu
  değişmez).
- `apps/phone/docs/GOZLEM.md`: "Kararlar"a "Telefondan PC'ye özet `/ozet`'ten gider; bu kanal değişmedi" notu; Z10'da
  yeni kayıt tipleri.
- `apps/phone/docs/AJANDA.md`: Z6'da `bildirim` yolu ve taslak istisnası.
- `YOL-HARITASI.md`: §2'ye 2026-12-03 kullanıcı kararları (bu belgenin başındaki dört madde); §2 2026-11-27 varış
  saatleri satırına §6.3 #9 notu; §5 "Kulis'in getirdiği izinler" tablosuna yeni izinler (bildirim dinleyicisi
  ikinci bileşeni, konum ve arka plan konumu); §7.1 "sırada bekleyenler"e Z dilimleri; §7.3 ortak dosyalar
  tablosuna §9'daki satırlar.
- Kod metni: `GozlemTipleri.kt` `Kaynak.MEDYA` açıklaması (§6.1), Z3'le birlikte.
