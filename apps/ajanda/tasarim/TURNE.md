# Turne: telefon, iPad ve PC arasında bağ (tasarım)

Kullanıcının isteği (2026-12-03, kendi sözüyle): "ipade uygulama getiriyoruz senden isteğim ipadle telefonu
bağlayabileceğimiz bir sistem". Bu belge o sistemin tasarımıdır: ajanda kayıtlarının iki cihaz arasında nasıl
gidip geldiği (bugün ne çalışıyor, ne eksik), Kulis ve Ezber'in iPad'de nasıl göründüğü, iki cihazın birbirinin
anahtarına nasıl güvendiği, önce PC üzerinden sonra üyelikle nasıl kurulduğu, mahremiyet sözünün yeni hâli, iPad
ekranlarının iskeleti, tel sözleşmesinin özeti (§9; **normatif hâli `apps/phone/docs/VESTIYER.md`**) ve dilimler.
Kod içermez.

Adı **Turne**: oyun (ajanda, Kulis, Ezber) başka bir sahneye, iPad'e götürülür; ama oyunu yalnız telefon oynar,
iPad onu izler. Paketlerin beklediği yer **vestiyer**dir: emanet alınan paltoyu saklar, cebine bakmaz. PC (aşama 1)
ve barındırılan sunucu (aşama 2) yalnız vestiyerdir.

## 0. Nasıl okunur

- **[K]** kesin karar; yanında "(kullanıcı, tarih)" yazıyorsa kullanıcınındır, yoksa bu belgenin tasarım kararıdır.
  **[Ö]** öneri: uygulayan değiştirebilir, değiştirdiğini yazar. **[?]** kullanıcının kararı gerekir (§11); iş o
  maddede önerilen varsayılanla ilerler. **[D?]** doğrulanmadı: belge bunu olgu gibi kullanmaz; ilgili dilimin ilk
  adımı onu ölçmektir (§12).
- Platform olguları (§2) 2026-12-03'te birincil kaynaklardan yapılan araştırmadandır; adresleri §14'te. Bu belge
  yazılırken web'e ayrıca bakılmadı: araştırmada "doğrulanmadı" diye geçenler ve burada ilk kez ileri sürülen her
  platform iddiası **[D?]**'dir.
- Var olan koda dair her cümle kodla karşılaştırıldı; yol ve satır yanında verilir (satır numaraları
  `cihaz-baglantisi` dalının açıldığı `bc42808` içindir).
- `KULIS.md`, `KULIS-KAYNAKLAR.md`, `EZBER.md`, `apps/phone/docs/AJANDA.md`, `GOZLEM.md` ve `YOL-HARITASI.md`'nin
  ekidir. Görsel dil: telefonda Sahne yüzleri `SAHNE.md`; `DEFTER.md`'nin kâğıt dili 2026-12-03 geri almasından beri
  yalnız Kulis'in ve Ezber'indir (`DEFTER.md` başındaki not). Eski belgeler bu belge yazılırken değiştirilmedi; düzeltmeleri §13'te.
- Dilimler: aşama 1 **T0–T10**, aşama 2 **U0–U9** (§10). `K*` `KULIS-KAYNAKLAR.md`'nin, `Z*` `EZBER.md`'nin, `D*`
  yol haritasının dilimleridir.
- **iOS geliştiricisi** §2, §8 ve `apps/phone/docs/VESTIYER.md`'yi okur; VESTIYER.md kendi başına yeter (Android'in
  ve servisin kodunu okumak gerekmez), §9 onun tasarım özetidir. Ajanda eşitlemesi için bugünkü iOS kabuğu ve Rust çekirdeği aynen kullanılır (§9.12).
- Örneklerde gerçek ad yoktur: `{etiket}`, `{cihaz}`, `{hizmet}`, `{saat}` yazılır.

## 1. İstek, kararlar, tek bakışta sonuç

### 1.1 Kullanıcı kararları [K]

| Tarih | Karar |
|---|---|
| 2026-11-30 | Üyelikle giriş; aynı üyelikteki cihazların verisi birleşir. Cihazlar arası veri her yerde çalışmalı, yalnız ev ağında değil (aynı yerel ağla sınırlı bir deneme reddedildi) |
| 2026-12-03 | Neyin bağlanacağı: (1) ajanda kayıtları, iki yönlü; (2) Kulis ve Ezber iPad'de görünsün (telefonun cihaz içi gün istatistikleri ve uygulamanın onun hakkında öğrendikleri); (3) iPad'in kendi kullanımı Kulis'e katkı versin. Kullanıcıya (2)'nin telefon verisinin telefondan çıkması demek olduğu, (3)'ün Apple platformunda büyük olasılıkla yapılamadığı söylendi |
| 2026-12-03 | Yol: **ikisi de, sırayla**. Önce kullanıcının kendi PC'si üzerinden (iPad uygulaması PC servisine telefon gibi eşleşir; PC açık ve iki cihazda özel ağ VPN'i açık olmalı), sonra PC'si olmayanlar ve PC kapalıyken için **üyelik** |
| 2026-12-03 | iPadOS tarafını iOS geliştiricisi yazar; sözleşmeyi, PC servisini ve Android tarafını biz yazarız |

### 1.2 Tek bakışta

| Ne | Aşama 1 (PC üzerinden) | Aşama 2 (üyelik) | Bugün |
|---|---|---|---|
| (1) Ajanda, iki yönlü | iPad PC'ye ajanda kapsamıyla eşleşir; PC tek yazar (bugünkü sözleşme) | PC'li hesapta yazar yine PC, ona Tailscale olmadan aktarıcıdan da ulaşılır; PC'siz hesapta yazar telefon (§5.7) | **Çalışıyor**, boşluklarıyla (§3) |
| (2) Kulis ve Ezber iPad'de | Telefon çizilmiş sayfaları iPad'in anahtarına şifreler; PC kör vestiyer (§4) | Aynı zarflar barındırılan vestiyerden (§5) | Yok |
| (3) iPad kullanımı Kulis'e | **Yapılamaz** (§2.1) | **Yapılamaz** | — |

### 1.3 Yapısal kararlar [K]

1. **Kulis ve Ezber'i yalnız telefon hesaplar.** iPad'e hesaplanmış, çizilmeye hazır **görünüm** gider; ham gözlem
   defterleri gitmez (§4.1). iPad hiçbir hesap yapmaz, yalnız çizer.
2. **Görünüm uçtan uca şifrelidir.** Yalnız alıcı cihazın anahtarı açar; arada duran (PC ya da sunucu) yalnız taşır
   ve neyi taşıdığını göremez (§4.2). Bu, "asistanın makinesi telefon gözlemlerini okumaz" sözünü korur.
3. **Güven yüz yüze kurulur.** İki cihaz birbirinin anahtarını telefondaki QR'ı iPad'in kamerasıyla okutarak öğrenir;
   aracı hiçbir zaman anahtar dağıtmaz (§4.3).
4. **Ajandada tek yazar kuralı sürer.** Bir hesapta her an tek yazar vardır (PC servisi ya da PC'siz hesapta
   telefon); cihazlar ona doğrudan ya da vestiyer üzerinden ulaşır. Yazar tek, taşıma iki (§5.7, §5.8).
5. **Aşama 1, aşama 2'nin parçalarıyla kurulur.** Cihaz kimliği, zarf, şifreleme, içerik türleri ve alıcının durum
   makinesi iki aşamada aynıdır; aşama 2'de değişen yalnız taşıma bağlaması (WebSocket yerine HTTPS) ve hesaptır
   (§5.12).
6. **"Anında" sözü verilmez.** iPadOS uygulamayı arka planda güvenilir biçimde uyandırmaz; eşitleme uygulama
   açılınca, fırsat buldukça arka planda ve (isteğe bağlı) bildirimle olur (§2.2).

## 2. Platformun koyduğu sınırlar

### 2.1 iPad'in kullanımı iPad'den çıkamaz: karar (3) istendiği gibi yapılamaz

Bunu yumuşatmadan söylüyoruz: **iPad'de hangi uygulamanın ne kadar kullanıldığı Kulis'e giremez.**

- Ekran süresini gösteren tek API olan `DeviceActivityReport` uzantısı bir kum havuzunda çalışır; Apple'ın kendi
  belgesine göre bu havuz uzantının "ağ isteği yapmasını ya da hassas içeriği uzantının adres alanının dışına
  taşımasını engeller". Apple geliştirici desteği 2026'da bunun bilinçli olduğunu ve rapor uzantısından App Group'a
  yazmanın da engellendiğini doğruladı (§14). Yani süre ekranda gösterilebilir, ama ne uygulamaya ne telefona
  ulaşabilir.
- `DeviceActivityMonitor` uzantısı süre vermez: yalnız aralık başladı ve bitti ile "eşik aşıldı" olaylarını verir.
- Başka uygulamaların çalan medyasını ya da bildirimlerini okuyan bir API yoktur (telefondaki medya ve bildirim
  kaynaklarının iPad karşılığı yoktur).

**Tek kısmi yol ve değerlendirmesi [Ö: yapılmaz].** `DeviceActivityMonitor` ile, kullanıcının sistem seçicisinde
işaretlediği uygulamalar için eşikler (ör. 15, 30, 60, 120 dakika) kurulup "eşik aşıldı" anları toplanabilir.
Bedelleri:

- Family Controls yetkisi gerekir; dağıtım için Apple'ın başvuruyu onaylaması gerekir **[D?]**. Bugünkü yan yükleme
  (ücretsiz Apple kimliğiyle imzalanan IPA, `apps/ajanda/ios/README.md` "Kurulum") bu yetkiyi taşıyamaz **[D?]**.
- Seçicinin verdiği uygulama belirteci opaktır: uygulama, seçilen uygulamanın adını ya da paket kimliğini bilmez,
  adı yalnız ekranda sistem bileşeniyle çizebilir **[D?]**. Telefona gidebilecek bilgi "seçtiğin 3. uygulama bugün
  60 dakikayı 21:14'te geçti" olur; telefon bunun hangi uygulama olduğunu yazamaz.
- Elde edilen basamaklı bir alt sınırdır (60'ı geçti, 120'yi geçmedi); halkaya çizilemez, koçan "en az 1 saat" der.

Sonuç: Kulis'in "bilinmeyen bilinmiyordur" kuralıyla (`KULIS-KAYNAKLAR.md` §1, karar 3) bu, ekrana anlamlı bir şey
taşımaz; yetki başvurusu ve ücretli geliştirici hesabı gerektirir. Önerimiz yapmamak **[?]** (§11 soru 10). Apple
rapor uzantısının sınırını gevşetirse yeniden değerlendirilir.

**iPad'in gerçekten katabildikleri.**

1. **Ajanda.** iPad'de eklenen, düzenlenen ve bitirilen kayıtlar eşitlemeyle telefona gelir; telefondaki Kulis'in
   "Plan ve gerçek" bölümü ve Ezber'in `rutin.is` maddesi ajanda kayıtlarını okur (`gozlem/CekirdekAjandaOkuyucu.kt`).
   Yani iPad'de bitirilen iş Kulis'e zaten girer. Bitiş anının iPad'de dokunulan an mı, telefonun kaydı eşitlemeyle
   öğrendiği an mı sayıldığı **[D?]** (T0'da ölçülür; ikincisiyse Kulis o işi "saati bilinmiyor" saymalıdır).
2. **iPad'de Ajanda'nın önde kaldığı süre.** Uygulama kendi ön plan süresini ölçebilir. Değeri düşük (yalnız bu
   uygulamanın süresi), Kulis'te ayrı halka açmaya değmez; yapılmaz **[Ö]**.
3. Başka bir şey yok: iOS kabuğunda gözlem kodu yoktur ve bilerek yoktur (`apps/ajanda/ios/README.md` "Yok
   (bilerek)").

Kullanıcıya söylenecek en yakın dürüst karşılık: "iPad'de bitirdiğin işler Kulis'e girer; iPad'de neye ne kadar
baktığın giremez, çünkü iPadOS bu bilgiyi hiçbir uygulamaya vermiyor."

### 2.2 Arka planda güvenilir eşitleme yok

- `BGAppRefreshTask`: sistemin seçtiği zamanda en çok 30 saniye; sıklık güvencesi yok. Sessiz bildirim (push):
  APNs gerekir, 30 saniye, saatte 2-3'ün ötesi kısılır, kullanıcı uygulamayı kaydırarak kapattıysa hiç gelmez (§14).
- Askıdaki uygulamanın WebSocket'i canlı tutulmaz (çıkarım). VPN tüneli (Tailscale) uygulama askıdayken de açık
  kalır, ama uygulamayı uyandırmaz.
- Bugünkü iOS kabuğu bunu zaten böyle yapar: arka plan oturumu `BGAppRefreshTask` ile, üst sınır 25 s, "zamanı iOS
  seçer, garanti değildir" (`apps/ajanda/ios/README.md` "iOS'a özgü kararlar"; `Ag/BaglantiYoneticisi.swift`
  `arkaPlanOturumu`). Gerçek cihazda ne sıklıkla çalıştığı **[D?]** (README "Denenmedi"; T0).
- Tasarımın sonucu [K]: iPad uygulama açılınca eşitler; açıkken canlıdır; arka planda fırsat buldukça; sessiz
  bildirim yalnız aşama 2'de ve isteğe bağlı (§11 soru 9). Ekran her zaman verinin yaşını söyler (§8.4).

### 2.3 Sunucusuz cihazdan cihaza

Sunucusuz yalnız ön planda "yan yana getir, şimdi eşitle" yapılabilir: yerel ağ (yerel ağ izni,
`NSLocalNetworkUsageDescription`) ya da Bluetooth. Gözetimsiz eşitleme bu yoldan olmaz; Multipeer yalnız Apple
cihazları arasındadır. Ayrıca yol haritası §3.3 "düz yerel ağ desteği açılmamalıdır" der (kimlik sonrası çerçeveler
imzasızdır). Bu yol kullanıcının "her yerde çalışsın" kararını (2026-11-30) karşılamaz; **kurulmaz [K]**. Aşama 1
Tailscale ile her yerde çalışır (iki cihazda VPN açıksa), aşama 2 VPN'siz de.

### 2.4 Mağaza kuralları (aşama 2'yi bağlar)

| Kural | Sonuç |
|---|---|
| App Store 5.1.1(v): uygulamada hesap açılabiliyorsa hesap silme de uygulamanın içinde olmalı | Üyelik silme iki platformda da uygulama içinde (§5.10) |
| App Store 4.8: üçüncü taraf ya da sosyal giriş sunulursa eşdeğer, mahremiyeti koruyan bir giriş (Sign in with Apple uygun) de sunulmalı; kendi e-posta + kod/parola/geçiş anahtarı hesabı bu kurala girmez | Giriş kendi hesabımızla (e-posta + tek kullanımlık kod); Google/Apple girişi yok (§5.1) |
| App Store gizlilik etiketi: eşitlenen kullanım verisi cihaz dışında okunabiliyorsa "Usage Data" | Uçtan uca şifreli verinin "toplanmış" sayılıp sayılmadığı **[D?]**; muhafazakâr beyan (§7.4) |
| `NSLocalNetworkUsageDescription` | iOS kabuğunda zaten var (`apps/ajanda/ios/project.yml` satır 64); Tailscale'in 100.64/10 adresine bağlanmanın yerel ağ izni isteyip istemediği **[D?]** |
| Google Play: hesap silme uygulama içinde **ve** web'de; Veri güvenliği formu | Web silme sayfası (§5.10); form §7.4 |

## 3. Bugün ne çalışıyor: ajanda, telefon ve iPad, PC üzerinden

### 3.1 Koddan doğrulanan

- **Birden çok ajanda cihazı aynı anda eşleşir.** `eren eslestir --ajanda` her seferinde yeni cihaz ekler, öncekini
  kaldırmaz (`apps/phone/server/src/depo.ts` `cihazEkle`, satır 1524-1549; `apps/phone/docs/GOZLEM.md` "Birden çok
  ajanda cihazı"). Cihazlar `ajanda_cihazlari` tablosundadır (`depo.ts` satır 376-383).
- **PC her yazıyı bütün canlı bağlantılara yollar.** `kayitYazildi` her `ajandada` aşamasındaki bağlantıya `kayit`
  yollar, telafideki bağlantıda bekletir (`apps/phone/server/src/gateway-ajanda.ts` satır 367-383). iPad'de eklenen
  kayıt telefona, telefonda eklenen iPad'e, ikisi de açıkken saniyeler içinde gelir.
- **iOS kabuğu Android'le aynı çekirdeği konuşur.** Eşleştirme (QR ya da yapıştır), kimlik, telafi, kuyruk,
  birleştirme onayı, yerel bildirimle hatırlatma, arka plan oturumu (`apps/ajanda/ios/README.md` "Ne var");
  gerçek servis koduyla uçtan uca denendi (README "Doğrulama", 2026-12-03), gerçek cihazda ve gerçek Tailscale'de
  denenmedi.
- **Sürüm kümesi iki istemcide aynıdır** (`apps/ajanda/cekirdek/src/model/surum.rs` satır 22: `[2, 3]`), çünkü iki
  kabuk aynı çekirdeği derler.
- **Yalnız Tailscale.** QR yalnız 100.64.0.0/10 adresini kabul eder (`cekirdek/src/model/eslesme.rs` satır 19-37);
  iPad'de Tailscale uygulaması açık olmalıdır.

### 3.2 Boşluklar

| # | Boşluk | Etkisi | Ne yapılır |
|---|---|---|---|
| G1 | `pair_request.platform` kapalı bir sabittir: `"android"` (`apps/phone/protocol/src/ajanda.ts` satır 645; çekirdek `model/cerceve.rs` satır 81, 264, 330). iPad de `android` yollar | PC'nin cihaz listesi iPad'i Android sayar; servis iPad'i ayırt edemez (G6'nın sertleştirmesi bu yüzden servis tarafında yapılamaz) | Kapalı listeye öğe eklemek sürüm artışıdır (`AJANDA.md` "Kararlar"); yalnız bunun için v4 açılmaz. `ios` ilk v4'e yazılır **[K]**; o zamana dek iPad `etiket`'le ayrılır ("iPad") |
| G2 | Hatırlatma iki cihazda da çalar: her cihaz kendi kopyasından kurar | Aynı hatırlatma telefonda ve iPad'de; birinde kapatmak ötekini susturmaz | iPad'de cihaz başına "Bu cihazda hatırlatma çalmasın" anahtarı **[?]** (§11 soru 3); varsayılan ikisi de çalar |
| G3 | Fotoğraf ekleri iPad'de yok: ek yedeğinin uygulama tarafı Android'de de yazılmadı (`AJANDA.md` satır 165, 316), iOS kabuğunda fotoğraf eki yok (README) | Telefonda eklenen fotoğraf iPad'de "ek var ama burada değil" | Ek yedeği uygulama tarafı yazılınca iPad de aynı çerçevelerle indirir; Turne'nin işi değil |
| G4 | Bölge (konum) hatırlatması yalnız telefonda | iPad bölge alanını gösterir, çalmaz | Doğru davranış; iPad metni "Konum hatırlatması telefonunda çalar" |
| G5 | v3 alanları iOS'ta salt okunur (`V3_YAZMA_ACIK` kapısının karşılığı, README) | iPad simge, bağlantı, ayrıntı düzenleyemez | Android'deki kapı açılınca iOS'ta da açılır; Turne'nin işi değil |
| G6 | `/gozlem` ajanda kapsamlı **her** cihaza açıktır ve teslim onayı cihazın değil PC günlüğünündür (`GOZLEM.md` "Birden çok ajanda cihazı") | iPad `/gozlem` açıp çekseydi PC kayıtları onun onayıyla 7 gün sonra silinir, telefon onları hiç almayabilirdi | **iPad `/gozlem` açmaz [K]** (§9.12). Servis sertleştirmesi (cihaz başına imleç ya da iOS'a kapalı yol) G1 çözülünce |
| G7 | İki cihaz eşleşmeden önce yerel kipteyse ikisi de birleştirme önizlemesiyle kendi kayıtlarını PC'ye döker | Aynı iş iki cihazda ayrı ayrı yazıldıysa iki kayıt olur | Var olan "olası çiftler" işareti (yol haritası §3.4 karar 3) yeter; yeni iş yok |
| G8 | PC kapalıyken iki cihaz birbirini görmez | Telefonda yapılan değişiklik iPad'e PC açılıp iki cihaz da bağlanana dek gelmez | Aşama 2 (§5.7); aşama 1'de ekranda söylenir (§3.3) |
| G9 | iPad yalnız açılınca ve arka plan oturumunda eşitler | Telefonda eklenen hatırlatma, iPad eşitlenmeden iPad'de çalmaz | Doğru davranış; söylenir |
| G10 | iPad'in PC'nin açık anahtarına Swift'ten erişimi yok: çekirdek saklar (`cekirdek/src/depo/mod.rs` satır 37) ama `EslesmeDurumu.Eslesti` yalnız `device_id`, `host`, `port` verir (`kopru/tipler.rs` satır 401-408). Android bunu kendi `PcAnahtari`'nda tutar (`gozlem/AndroidPcKanali.kt` satır 214-216) | `/vestiyer`'de PC'nin imzasını doğrulamak için gerekir (§9.1) | Çekirdeğe salt okunur `eslesme_pc_anahtari()` eklenir (T8b); önceden eşleşmiş iPad'de de çalışır, çünkü anahtar zaten saklıdır |

### 3.3 PC kapalıyken kim ne görür

| Durum | Telefon | iPad |
|---|---|---|
| PC kapalı, iki cihaz da çevrimdışı düzenliyor | Kendi değişiklikleri hemen görünür (iyimser uygulama), kuyrukta bekler | Aynısı |
| Öteki cihazın değişikliği | Görünmez | Görünmez |
| PC açılır, telefon bağlanır | Kuyruğu PC'ye gider, PC sırayla uygular | Değişmez (bağlı değil) |
| iPad açılır ve bağlanır | — | Kendi kuyruğu gider, telafiyle telefonun değişikliklerini alır |
| Aynı alanı ikisi de değiştirdiyse | PC'ye son varan kazanır; öteki geçmişte durur, geri alınabilir (§6) | Aynı |
| Kulis ve Ezber (Turne) | Paketler kuyrukta bekler | PC'ye ulaşamaz; son gelen sayfa yaşıyla gösterilir (§8.4) |

Ekran metni (iki cihazda, bağlantı göstergesinde): "PC'ye ulaşılamıyor. Değişikliklerin bu cihazda duruyor; PC
açılınca öteki cihazına da gider."

### 3.4 İki istemci, farklı sözleşme sürümleri

- Her bağlantı kendi sürümünü PC'yle ayrı müzakere eder; PC her aşağı çerçeveyi o bağlantının sürümüne uyarlar
  (`AJANDA.md` "Sürüm uyumu"). iPad v2'de, telefon v3'te aynı anda bağlı olabilir.
- Eski istemci yeni alanı silemez: `guncelle` kısmidir ve listelerin öğesine sonradan özellik eklenmez (`AJANDA.md`
  "Genişleme kuralları" 1 ve 4). Bu iki cihaz için de geçerlidir; yeni bir kural gerekmez.
- Yan yüklemede (ücretsiz Apple kimliği) iOS derlemesinin imzası 7 günde bir yenilenmezse uygulama açılmaz
  (README "Kurulum"); verinin durduğu **[D?]**. Bu süre içinde telefon ve PC yürür, iPad geri gelince telafiyle
  yetişir.
- Turne'nin kendi sürümleri ajanda sürümünden bağımsızdır: `/vestiyer` (`VESTIYER_SURUMU`), zarf (`v`) ve
  görünüm şemaları (`sema` adı) ayrı sayılır (§9).

## 4. Aşama 1: Kulis ve Ezber iPad'e

### 4.1 Ne gönderilir: hesaplanmış görünüm, ham defter değil [K]

| Seçenek | Artı | Eksi | Karar |
|---|---|---|---|
| Ham defterler (ekran dilimleri, adım, medya oturumları, konum ziyaretleri...) | iPad kendi hesaplar, istediği gibi gösterir | Kulis ve Ezber motoru (Kotlin, `gozlem/`, `ezber/`; ~10 bin satır) Swift'e taşınmalı, iki motor ayrışır; en çok veri telefondan çıkar; "Unut" ve silme iPad'de de ham veri üstünde yürümeli | Reddedildi |
| Ekran görüntüsü (resim) | En basit | iPad'in büyük ekranına uymaz, erişilebilir değil, okunamaz metin | Reddedildi |
| **Hesaplanmış görünüm** | Tek motor (telefon); metinler (hikâye, notlar, Ezber cümleleri) telefonda Türkçe kurulmuş gelir; iPad'in işi çizmek; telefondan çıkan veri ekranda görünenle sınırlı | Görünüm şeması bir sözleşmedir, Kulis büyüdükçe sürümlenir (§9.7) | **Seçildi** |

Görünüm, telefondaki ekranın gösterdiğinden **daha az** taşır [K]:

- Halka **tür düzeyindedir**: dakika aralığı ve kategori (Sosyal, İzle, Oku, Diğer...), uygulama adı yok. "Hangi
  dakikada hangi uygulama" iPad'e gitmez. Uygulama adı yalnız günün toplamında (Kadro) gider.
- Medya yalnız kanal ya da sanatçı düzeyinde ve günün toplamıyla gider; tek tek video ve parça adı gitmez
  **[?]** (§11 soru 1). (`EZBER.md` §5.2'deki özet varsayılanıyla aynı ölçü.)
- Paket adı, koordinat, mesaj metni, arama sorgusunun kendisi, bildirim içeriği hiçbir görünümde **yoktur**; şema bu
  alanları tanımaz.
- Ezber'den yalnız telefonda görünen maddeler gider: kullanıcının "yanlış" dediği maddeler, fişler (öneriler) ve
  gizlenen türler gitmez. Adlı maddeler (yer adı, konuşma adı, arama sözcüğü) telefonda nasıl görünüyorsa öyle gider
  **[?]** (§11 soru 2; telefonda tür tür kapatılabilir).
- "Eren'in notları" Ezber sayfasının parçası olarak gider (telefonda zaten duruyorlar).

Bir görünüm sayfası, Kulis'in pager'ındaki bir gündür. Yuvalar [K]: bugün ve önceki 13 gün (`kulis/gun/<tarih>`,
Kulis'in 14 günlük pager'ı, `KULIS.md` §5.1), bu ve geçen hafta (`kulis/hafta/<pazartesi>`), genel bölümler
(`kulis/genel`: rekorlar, seriler, Suflörün notları, kaynakların durumu) ve Ezber sayfası (`ezber/sayfa`). Alanları
§9.7'de. Kaynak tipleri: `GozlemMotoru.kt` `KulisOzeti`, `GunTipleri.kt` `GunGorunumu`, `Donemler.kt`
`HaftaGorunumu`, `Icgoruler.kt` `IcgoruDurumu`, `EzberTipleri.kt` `Madde` ve `EzberDurumu`.

### 4.2 Kimden kime, hangi yoldan: kör vestiyer [K]

Görünümü yalnız telefon üretir; alıcıları kullanıcının bağladığı ekranlı cihazlardır (iPad'ler, ikinci telefon).
**PC hiçbir zaman görünüm alıcısı değildir [K]**, aşama 2'de bağ kimliği olsa da (§5.7).

| Yol | Artı | Eksi | Karar |
|---|---|---|---|
| (a) Telefon görünümü PC'ye açık yollar, PC iPad'e verir | En az iş (şifreleme yok) | "Telefondan PC'ye Kulis verisi gitmez" sözü (`KULIS-KAYNAKLAR.md` §3.1 [K]) bozulur; görünüm asistanın yaşadığı makinenin diskinde açık durur | Reddedildi |
| (b) Telefon ile iPad doğrudan (yerel ağ ya da Bluetooth) | Aracı yok | Yalnız iki cihaz aynı anda önde ve yan yanayken; "her yerde" kararına aykırı (§2.3) | Reddedildi |
| (c) **Telefon iPad'in anahtarına şifreler, PC kör vestiyer** | Söz büyük ölçüde korunur: PC açamaz; aşama 2'nin barındırılan aktarıcısı aynı zarfı taşır, şifreleme işi boşa gitmez | Şifreleme, anahtar ve güven işi (bu belgenin çoğu) | **Seçildi** |
| (d) iCloud / CloudKit | Apple tarafında kolay | Her kullanıcıya Apple kimliği, Android'de tarayıcıyla giriş, Android SDK'sı olup olmadığı **[D?]**; Apple'a bağlanmak | Reddedildi |

(c)'de PC'nin ne gördüğü açıkça: hangi bağ kimliğinden hangisine, ne zaman, ne büyüklükte (1 KiB'a yuvarlanmış)
paket gittiği ve kartlar (etiketler dahil: "Çalışma iPad'i"). Yuva adları opaktır (gönderenin gizli tuzuyla türetilir,
§9.5): PC yuvanın adını görmez, ama **düzen ve boydan çıkarabilir** (her gün yeni bir yuva = günün sayfası; saatlik
büyüyen = bugün; `tek/` yuvalı 1 KiB'lık zarf = silme ya da tanışma; boydan Ezber'in kabaca ne kadar değiştiği). PC'nin
göremedikleri: içerik ve şema. Ayrıntı VESTIYER.md §13.

Neden "büyük ölçüde": PC'de çalışan asistan servis kodunu değiştirip araya girmeye kalkarsa bile anahtarı yüz yüze
kurulmuş bir bağı açamaz (§4.3); ama paketlerin üst bilgisini görür. Bu, verdiğimiz sözün sınırıdır ve metinde
söylenir (§7.1).

### 4.3 Güven: yüz yüze tanışma [K]

- Her cihazın PC eşleşmesinden ayrı, uzun ömürlü bir **bağ kimliği** vardır: bir imza anahtarı ve bir kutu (şifre
  çözme) anahtarı. PC eşleşmesi kaldırılıp yenilense de bağ kimliği değişmez; bu yüzden aşama 2'ye taşınır (§5.12).
- **Telefon QR gösterir, iPad okur.** Gerekçe ölçüldü: Android uygulamasının kamera izni ve QR okuyucusu yoktur
  (`AndroidManifest.xml`'de `CAMERA` yok; bağımlılıklarda QR kitaplığı yok, `app/build.gradle.kts` satır 199-207),
  iOS kabuğunun ise kamera gerekçesi ve QR okuması vardır (`project.yml` satır 63; `Ekran/EslestirmeGorunumu.swift`).
  Telefonda QR **üretmek** kamera izni istemez; yalnız bir QR kodlayıcı gerekir **[Ö]** (`zxing-core`, Apache 2.0;
  ortak derleme dosyası, §10).
- QR telefonun kimlik kartını ve tek kullanımlık 16 baytlık bir sırrı taşır. iPad kartı doğrular, kullanıcıya
  onaylatır ve kendi kartını, sırla imzalanmış bir kanıtla birlikte telefona şifreli zarfla yollar. Telefon kanıtı
  doğrulayınca yalnız `tanisma_tamam` yollar; iki cihaz 8 haneli **güvenlik kodunu** gösterir ve telefon, kullanıcı
  kodu iPad'dekiyle karşılaştırıp onaylamadan görünüm yollamaz. Akış ve baytlar §9.4.
- **Aracı araya giremez:** QR ekrandan kameraya gider, PC sırrı hiç görmez; telefonun kartı QR'dadır, iPad'in kartı
  sırrı bilmeyen birince üretilemez. PC zarfı düşürebilir (bağlanma olmaz, ekran söyler), değiştiremez. Sırrı bilen
  tek dış kişi QR'ın fotoğrafını çekendir: vestiyere zarf koyabiliyorsa (aynı PC'ye eşleşmiş bir cihaz ya da PC'nin
  kendisi) iPad'den önce tanışma yollayabilir; telefondaki kod onayı bunu yakalar (iPad'de kod görünmez ya da başka
  kod görünür).
- Reddedilenler: PC'nin iki cihazı tanıştırması (PC anahtarı değiştirip okuyabilirdi); aracı üzerinden ilk gelene
  güvenmek (aynı açık); QR'sız, yalnız kısa kod karşılaştırmasıyla tanışma (taahhüt şeması ister; kamera bozuksa
  yedek olarak sonra **[Ö]**). Kod karşılaştırması QR'ın **yanında** zorunludur (yukarıda).
- **Güvenlik kodu** iki bağ kimliğinden, `tid`'den ve tanıtanın `tanisma_tamam`'da seçtiği taze `n`'den türer
  (§9.3); `tanisma_tamam` gelince gösterilir, QR okununca değil. Bağdan sonra da istendiğinde iki ekranda
  karşılaştırılabilir.

### 4.4 Ne sıklıkla

- **Telefon yollar:** gözlemin saatlik işinde (`GozlemIsi`), ağ varsa, içeriği değişen yuvaları (gövdenin özeti
  önceki gönderilenle karşılaştırılır); gün kapanınca dünün son hâlini; Ezber hesaplanınca `ezber/sayfa`'yı;
  kullanıcı bağı telefonda onaylayınca hepsini; silmede hemen (§4.5); iPad "yeniden iste" derse bir sonraki işte
  hepsini. Her işin ve her silmenin sonunda o alıcıya bir `dizin` (var olan yuvalar ve sürümleri, §9.6). Telefon aynı işte
  kendi kutusunu da okur (tanışma yanıtları, yeniden iste, bağı kaldırma).
- **iPad alır:** açılınca; açıkken canlı (vestiyer "yeni paket" haberi); arka plan oturumunda; Kulis ya da Ezber
  sayfası açılınca son alma 2 dakikadan eskiyse; elle yenileyince (§9.11).
- **Gecikme, dürüstçe:** telefonun saatlik işi + PC'nin açık olması + iPad'in açılması. Bugünün sayfası iPad'de
  çoğu zaman en çok bir iki saat eskidir; PC kapalıysa PC açılana dek eskir. Ekran yaşını söyler (§8.4).

### 4.5 Silme ve unutma

Görünüm anlıktır: telefonda silinen veri, o veriden hesaplanan bir sonraki görünümde yoktur. Telefon her silmeden
sonra etkilenen bütün yuvaları yeniden yollar; artık var olmayan yuva için `gorunum_sil` yollar [K]. Ardından bir
`dizin` yollar: aracı bir silmeyi ya da güncellemeyi seçici düşürürse sonraki `dizin` onarır, iPad sürümü eksik
yuvanın eski sayfasını göstermez (§9.8). Sınır, dürüstçe: aracı **bütün** zarfları düşürürse iPad son eşitlemedeki
hâli "Son eşitleme: … önce" diye gösterir ve telefondaki bir "unut" iPad'e o zamana dek ulaşmamış olabilir; alındı
bildirimi olmadığı için **telefon bunu bilemez**.

| Telefonda | iPad'de olan | Vestiyerde olan |
|---|---|---|
| Ezber'de "Yanlış", "Unut", "Bu tür maddeyi gösterme" | `ezber/sayfa` yeni hâliyle değişir | Eski zarf teslim edilmediyse yenisiyle değişir (aynı yuva) |
| "Ezberi sil" | Aynı | Aynı |
| "Kulis geçmişini sil" | `gorunum_sil{hepsi}`: o telefondan gelen ve silmeden **eski** bütün görünümler silinir (silmeden sonra üretilip önce varan görünüm kalır); sonra kalan (boş) görünümler ve `dizin` gelir | Teslim edilmemiş bütün zarflar geri alınır (`geri_al`) |
| Bir kaynağın verisini silme | Etkilenen günler yeniden gelir | Eski zarflar değişir |
| Bağı kaldır (telefonda ya da iPad'de) | iPad o telefondan gelen her şeyi siler, kartını unutur | `ayrilma` zarfı; telefon iPad'e yazdığı teslim edilmemiş zarfları geri alır |
| iPad kayboldu, telefonda "Bu cihazı çıkar" | Kayıp iPad'deki eski sayfalar uzaktan silinemez (dürüstçe söylenir) | Telefon iPad'e yollamayı keser, teslim edilmemişleri geri alır; PC'de `eren eslestir --ajanda --kaldir` vestiyer kutusunu da siler |

PC'ye ulaşılamazken yapılan silme kalıcı kuyruğa girer ve ilk bağlantıda her şeyden önce gider
(`KULIS-KAYNAKLAR.md` §7.7 ve `GOZLEM.md` "Silme" düzeniyle aynı).

### 4.6 Birden çok cihaz

- Bir telefon birden çok iPad'e yollar: her alıcıya ayrı zarf (aynı içerik, alıcının anahtarına şifreli) [K].
- İki Android telefon varsa ikisi de görünüm üretebilir; iPad kaynakları telefon başına ayırır ve hangi telefonunkini
  gösterdiğini başta söyler ("{etiket}'ten") **[Ö]**. Kulis'te telefonlar birleştirilmez (çift sayım, `KULIS-KAYNAKLAR.md`
  §6.4 kural 4'ün ruhu).
- Bir cihaz en çok 8 bağlı cihaz tutar **[Ö]**.

## 5. Aşama 2: üyelik

### 5.1 Hesap nedir, nasıl girilir

- **Hesap**, vestiyerdeki bir ad alanıdır: kayıtlı cihazların listesi, her cihazın kutusu, kota. İçerik okumaz; içeriği
  açan anahtarlar yalnız cihazlardadır.
- **Giriş: e-posta + tek kullanımlık kod [Ö, ?]** (§11 soru 5). Gerekçe: kullanıcı "üyelikle giriş" istedi; parola
  saklamayız; üçüncü taraf girişi olmadığı için App Store 4.8 devreye girmez (§2.4); geçiş anahtarı (passkey) ilişkili
  alan adı yetkisi ister, yan yüklemede çalışmaz **[D?]**, sonra eklenebilir.
- **Dürüst olan şu:** uçtan uca şifrelemede girişin kendisi veriye erişim vermez. Yeni bir iPad'de e-postayla
  girilince iPad hesaba kaydolur ama hiçbir şey açamaz; bunun için hesaptaki bir cihazın onu tanıması (QR, §4.3)
  ya da kurtarma anahtarı (U8) gerekir. Ekran bunu söyler: "Girdin. Verilerini görmek için bu iPad'i telefonundan
  onayla."
- Alternatif (e-postasız): hesap = cihaz grubu; ilk cihaz grubu kurar, ötekiler QR'la katılır. Kişisel veri yok,
  e-posta altyapısı yok; ama web'den silme ve kötüye kullanım sınırı zorlaşır. Kullanıcıya sorulur.

### 5.2 Cihaz ekleme, çıkarma, güven zinciri

- **Ekleme:** yeni cihaz e-postayla girer (sunucu listesine girer), sonra hesapta zaten güvenilen bir cihazla tanışır
  (aşama 1'deki aynı QR akışı, `yol` alanında PC parmak izi yerine hesap kimliği; §9.4). Tanıştıran cihaz, yeni
  cihazın kartını kendi güvendiği öteki cihazlara imzalı bir `cihaz_tanit` zarfıyla bildirir; onlar da güvenir
  (tanıştıranın imzası, tanıştırana duyulan güvene dayanır). Cihaz listesinde "kim ekledi" görünür [K].
- Sunucunun listesi yalnız yönlendirme içindir; **bir cihaz sunucunun listesinde diye ona güvenilmez [K]**: güven
  yalnız QR'dan ya da güvenilen bir cihazın imzalı tanıtımından gelir.
- **Çıkarma:** güvenilen herhangi bir cihaz ötekini çıkarabilir: imzalı `cihaz_cikar` zarfı ötekilere, sunucuya da
  oturumunu kapatma isteği. Çıkarılan cihaza bir daha zarf yazılmaz. İleti başına geçici anahtar kullanıldığı için
  anahtar döndürmeye gerek yoktur; çıkarılan cihazın elindeki eski veri geri alınamaz (söylenir).
- Bir cihazın ele geçmesi (güvenilen bir cihazın kötü bir cihazı tanıtması) zincirin bilinen sınırıdır; liste
  "kim ekledi"yi gösterir, kullanıcı çıkarabilir.

### 5.3 Anahtarlar: sunucu neyi okuyamaz, neyi görür

- Hesap düzeyinde ana anahtar yoktur; her zarf alıcı cihazın kutu anahtarına HPKE ile şifrelenir (§9.5) [K].
- Sunucu göremez: görünümlerin, ajanda kayıtlarının ve tanışma kartlarının içeriğini.
- Sunucu görür: e-posta adresi, hesaptaki cihaz sayısı ve açık anahtarları, kimin kime ne zaman ne büyüklükte paket
  yazdığı, IP adresleri, giriş zamanları. Bunlar gizlilik metninde yazılır (§7.1).
- PC (aşama 2'de hesapta ise) ajanda yazarı olarak kayıtları bugünkü gibi okur; görünüm almaz (§4.2).

### 5.4 Kayıp cihaz ve kurtarma: geri alınamayan

| Kaybolan | Kurtarılan | Dürüstçe kurtarılamayan |
|---|---|---|
| iPad | Hiçbir şey kaybolmaz: yeni iPad tanışınca telefon bütün görünümleri yeniden yollar; ajanda yazardan tam telafiyle gelir | Kayıp iPad'deki sayfalar uzaktan silinemez |
| Telefon (PC'li hesap) | Ajanda PC'de; yeni telefon eşleşir, tam telafi alır | **Kulis ve Ezber'in ham verisi yalnız eski telefondaydı: gider.** iPad'deki son sayfalar salt okunur kalır, yeni telefon onları yeniden hesaplayamaz |
| Telefon (PC'siz hesap, telefon yazar) | iPad'in ajanda kopyası tamdır; yeni telefon iPad'den tohumlanır (iPad geçici yazar olur ya da dışa aktarma dosyası) **[Ö]** | Kulis ve Ezber ham verisi; telefondaki iletilmemiş değişiklikler |
| Bütün cihazlar | Kurtarma anahtarı (U8) ve şifreli ajanda yedeği seçilmişse ajanda | Kurtarma anahtarı yoksa her şey: sunucuda yalnız açılamayan şifreli paket vardır. E-postayla girmek bunu değiştirmez |

### 5.5 Aktarıcının sözleşmesi (HTTPS bağlaması)

Vestiyerin işlemleri aşama 1'dekiyle aynıdır (`koy`, `al`, `geri_al`; gövdeler aynı JSON, zarf bayt bayt aynı); yalnız
taşıma ve kimlik değişir. Taslağı §9.14'te; kesin hâli U1'de yazılır.

### 5.6 Arka uç seçimi ve maliyet

| Seçenek | Artı | Eksi | Maliyet (araştırma, 2026-12-03) |
|---|---|---|---|
| **Supabase** (Postgres + satır düzeyi yetki + kendi ince API'miz) **[Ö]** | Açık kaynak, kendi sunucuna taşınabilir (bağımsızlık, yol haritası §6); e-posta koduyla giriş hazır; iki platformda da yalnız HTTPS ile konuşulur, SDK şart değil | Ücretsiz projede bir hafta boşta kalan proje duraklatılır; e-posta gönderim sınırı düşük, kendi SMTP'si gerekir **[D?]** | Ücretsiz: 500 MB veritabanı, 50 bin aylık etkin kullanıcı. Ücretli planın fiyatı **[D?]** (U0) |
| Firebase | Duraklatma yok | Google'a bağlanmak; Firestore işlem başına sayılır; iOS'ta ağır SDK | Spark: Firestore 1 GiB, günde 50 bin okuma, 20 bin yazma |
| Kullanıcının PC'si (aşama 1'in kendisi) | Bedava, veri evde | PC kapalıyken yok; kararın amacı tam da bu | — |

Kaba hesap **[Ö]**: bir telefon + bir iPad günde ~16 `koy` (değişen yuvalar), ~10 `al`, teslimle silme; kullanıcı
başına günde ~30-40 yazma. Firebase Spark'ta bu ~500-650 kullanıcıya yeter. Supabase'de sınır depodur: alıcı başına
teslim edilmemiş tam takım ~0,5 MB (14 gün × ~30 KB + hafta + Ezber), teslim edilen silinir; 500 MB'ta yüzlerce,
olağan kullanımda binlerce kullanıcı. Seçim: Supabase **[?]** (§11 soru 6), ama sözleşme arka uçtan bağımsızdır:
istemci yalnız bizim HTTPS uçlarımızı tanır, arka uç değişirse istemci değişmez [K].

### 5.7 Ajanda üyelikte

- **Yazar.** PC'li hesapta yazar PC kalır [Ö, ?] (§11 soru 7): asistanın araçları bugünkü gibi yazar, sözleşme
  değişmez. PC'siz hesapta yazar telefondur: çekirdeğin yerel kip yazar yolu (`cekirdek/src/motor/yerel.rs`; yerel
  revizyon, geçmiş) başka cihazların işlemlerini de uygulayacak biçimde genişler (U6). Neyin hazır olduğu **[D?]**:
  yabancı cihaz için tekrarsızlık kaydı ve telafi üreticisi büyük olasılıkla yok.
- **Posta eşitlemesi.** `/ajanda` bağlantı yönelimlidir (hello, telafi, canlı); saatlerce gecikebilen bir kutu
  üzerinde tüneli yürümez. Yerine istek-yanıt biçimi [Ö]: cihaz yazara `ajanda_esitle{depo_id?, son_rev,
  son_rev_izi?, islemler[]}` yollar; yazar `ajanda_yanit{depo_id, bas_rev, tam, kayitlar[], sonuclar[], devami}`
  yollar. `kayit` ve `islem_sonucu` nesneleri `/ajanda`'daki şekliyle aynıdır (çekirdeğin çözücüleri yeniden
  kullanılır), işlemlerin anlamı aynıdır (`AJANDA.md` "Kanal akışı" 3-5). Kesin şekil U1.
- **PC kapalıyken (PC'li hesap).** Yazar kapalıyken hiçbir değişiklik kesinleşmez. Görünürlük için **gölge kuyruk**
  [Ö, U7]: cihaz kuyruğundaki işlemi öteki cihazlara da `golge` zarfıyla bildirir; onlar onu kendi kopyalarının
  üstüne "PC onayı bekliyor" işaretiyle iyimser uygular, yazara **yollamaz**; asıl cihaz sonucu alınca `golge_bitti`
  yollar. Son söz yazarındır; gölgeyle görünen ile PC'nin sonucu ayrışabilir, ekran işaretler.
- Çelişki, açıkça: kullanıcı "PC kapalıyken de" dedi; tek yazar kuralında (yol haritası §3.3, çok yazarlı eşitleme
  reddedildi) PC'li hesapta PC kapalıyken kesinleşme olamaz. En yakın dürüst karşılık: gölge kuyrukla görünürlük;
  ya da yazarı telefona almak (asistanın yazıları telefon kapalıyken bekler). Seçim kullanıcının (§11 soru 7).

### 5.8 Aşama 1 ile aşama 2 bir cihazda: hiçbir şey iki kez uygulanmaz [K]

1. **Bir cihazın ajanda kopyasının tek kaynağı vardır:** bir yazar (`depo_id`). Taşıma (doğrudan WebSocket ya da
   vestiyer) yalnız yoldur; aynı yazara iki yoldan gitmek iki kaynak değildir.
2. **Yazarın tekrarsızlık anahtarı taşımadan bağımsızdır.** Bugün anahtar `(device_id, islem_id)`'dir (`AJANDA.md`
   "Kanal akışı" 4). Vestiyerden gelen işlemde yazar bağ kimliğini, `/vestiyer` bağlarken kurduğu eşlemeyle
   (bağ kimliği → PC `device_id`, §9.9) PC `device_id`'sine çevirir; aynı işlem iki yoldan gelse de bir kez uygulanır.
   PC'siz yazarda anahtar bağ kimliğidir.
3. **Görünümler çift gelse de bir kez uygulanır:** alıcı `zarf_id`'yi 30 gün hatırlar ve yuva başına `sira`'yı
   karşılaştırır (§9.8). Kural olarak gönderen bir zarfı alıcı başına **tek** vestiyere yazar: ikisi de üyeyse
   barındırılan vestiyere, değilse PC'ye [K].

### 5.9 PC'li kurulumdan üyeliğe geçiş

- Bağ kimlikleri ve güven listesi aşama 1'de kurulmuştur; üyeliğe geçmek yalnız kartı hesaba kaydetmektir. Yeniden
  tanışma gerekmez [K].
- Ajanda: yazar PC kalır; hiçbir kayıt yeniden eşitlenmez. PC de hesaba bir bağ kimliğiyle katılır (platform `pc`);
  kartını **PC eşleşme anahtarı imzalar**, cihazlar bu imzayı eşleşmede öğrendikleri PC anahtarıyla doğrular. PC'nin
  kartı görünüm almaz (§4.2).
- PC'siz hesaba sonradan PC eklemek "servis değiştirme"dir: koparma + bağlanma, birleştirme önizlemesiyle (yol
  haritası §3.3 "Geçişler"); görünen kopya hiçbir zaman başka `depo_id`'nin tam telafisiyle değiştirilmez.

### 5.10 Hesap ve veri silme

- **Uygulama içinde** (iki platform): Ayarlar > Üyelik > "Üyeliği sil". Sunucu hesabı, cihaz listesini, bütün
  kutuları ve oturumları siler. Cihazlardaki veri kalır; cihazlar aşama 1'e (PC varsa) ya da bağımsız kipe döner.
  Onay penceresi bunu söyler.
- **Web'de** (Play koşulu): e-posta + kodla giriş, tek düğme. Aynı silme.
- Sunucu sağlayıcısının yedeklerinde kalma süresi **[D?]**; metin süre söylemez, "sağlayıcının yedeklerinden
  {n} gün içinde düşer" ancak doğrulanınca yazılır.
- Bir cihazı çıkarmak hesabı silmez (§5.2).

### 5.11 Kötüye kullanım ve kota [Ö]

- Hesap başına en çok 8 cihaz; alıcı başına teslim edilmemiş en çok 2 000 zarf ve 32 MiB; zarf en çok 384 KiB.
- `koy` cihaz başına saatte 600, `al` saatte 240; aşan `cok_sik`.
- Teslim edilmeyen zarf 30 gün sonra silinir; 180 gün hiçbir cihazı görünmeyen hesap, 30 gün önceden e-postayla
  uyarılıp silinir **[?]**.
- Kod isteği e-posta başına saatte 5, IP başına saatte 20 **[D?]** (sağlayıcının kendi sınırıyla birlikte).
- Hesap açma kötüye kullanımına karşı App Attest / Play Integrity **[D?]**; ilk sürümde yok, ölçüme göre.

### 5.12 Aşama 1'de şimdiden kurulması gerekenler [K]

Aşama 2'nin yeniden yazmaya dönmemesi için aşama 1'de:

1. Bağ kimliği PC eşleşmesinden **ayrı** ve uzun ömürlü (§9.3).
2. Zarf, içerik türleri, görünüm şemaları ve alıcı durum makinesi taşımadan bağımsız bir modülde (§9.5-§9.8).
3. Vestiyer işlemleri (`koy`, `al`, `geri_al`) WebSocket'e bağlı değil, işlem düzeyinde tanımlı; bağlama ince katman.
4. Güven listesi "kim tanıttı" alanıyla tutulur (aşama 1'de hep "QR").
5. Gönderenin kalıcı kuyruğu alıcı ve vestiyer başına (aşama 2'de ikinci vestiyer eklenir).
6. PC'de vestiyer deposu ajanda deposundan ayrı ve bir arayüz arkasında (aşama 2'de PC aynı arayüzü istemci olarak
   da kullanır).

## 6. Ajanda birleştirme anlamı: iki istemci ve PC

**Var olan ve aynen kullanılan [K]** (`AJANDA.md` "Çakışma ve otomasyon kuralları", "Kanal akışı"):

- Tek yazar, varış sırası; iki insan düzenlemesinde alan alan son varan kazanır, reddetme yok.
- Listelerde (`ekler`, `baglantilar`) üç yollu birleşim: hiçbir tarafın eklediği öğe düşmez (`ajandaListeBirlesimi`).
- Silme otomasyonu yener; mezar taşına `geri_yukle` dışında her işlem `kayit_silinmis` alır ve ret listesine düşer:
  telefonda silinen kayıt iPad'de düzenlenmişse iPad'in düzenlemesi kaybolmaz, ret listesinde görünür.
- `(device_id, islem_id)` tekrarsızlığı, kalıcı kuyruk, ret listesi, tam telafi, birleştirme önizlemesi ve olası çift
  işareti. Her değişiklik geçmişe yazılır, geri alınabilir.
- Telefon ile iPad yazar için iki ayrı cihazdır; aşama 1'de **yeni kural gerekmez.**

**Eksik olanlar:**

| # | Eksik | Ne zaman |
|---|---|---|
| M1 | Geçmiş girdisi hangi cihazdan geldiğini göstermez (`yol` ve `tur_kokeni` var, cihaz yok). İki cihazda "bunu kim değiştirdi" sorusu doğar | v4 ile, girdiye isteğe bağlı `cihaz_etiketi` **[Ö]** |
| M2 | Taşımadan bağımsız cihaz kimliği (tekrarsızlık) | U5 (§5.8 madde 2) |
| M3 | Yazar kapalıyken cihazlar arası görünürlük | U7 (gölge kuyruk) |
| M4 | PC'siz yazar: yabancı cihazın işlemini uygulama, tekrarsızlık, telafi üretimi | U6 |
| M5 | Hatırlatmanın teslimi cihazlar arasında paylaşılmaz (telefonda kapatılan iPad'de çalar) | Bilerek yok; G2'deki anahtar |

## 7. Mahremiyet sözü (yeni hâli)

### 7.1 Cümle cümle

Dört kurulum: **A** yalnız telefon; **B** telefon + PC; **C** + bağlı iPad (aşama 1); **D** üyelik. Cümleler Kulis
kaynakları bölümünde (`KULIS-KAYNAKLAR.md` §7.7 düzeni) ve Ezber sayfasının başında durur; yalnız o kurulumda
doğru olan cümle gösterilir.

| Yer | Kurulum | Cümle |
|---|---|---|
| "Bu telefondan" | A, B | (`EZBER.md` §6.1'deki hâli, değişmez) |
| "Bu telefondan" | C, D | "Bunlar telefondan yalnız iki yoldan çıkar: bağladığın cihazlara, yalnız onların açabileceği biçimde şifreli sayfa olarak; ve 'Eren de okusun' açıksa günün özeti olarak PC'ne ve Eren'in model sağlayıcısına." |
| Yeni grup "Bağlı cihazların" | C | "Kulis ve Ezber sayfaların bağladığın {cihaz}'a, yalnız onun açabileceği biçimde şifrelenip PC'n üzerinden gider. PC'n bu paketleri taşır ama açamaz; kimden kime, ne zaman, ne büyüklükte gittiğini görür. Hangi dakikada hangi uygulamayı açtığın gitmez: halka yalnız türleri, uygulamalar yalnız günün toplamını taşır." |
| "Bağlı cihazların" | D | İlk cümlede "PC'n üzerinden" yerine "{hizmet} üzerinden"; ikinci cümle: "{hizmet} bu paketleri açamaz; e-posta adresini, kaç cihazın olduğunu, IP adresini ve paketlerin ne zaman, ne büyüklükte gittiğini görür." |
| Ezber sayfası başı | C, D | "Suflörün senin hakkında öğrendikleri. Hepsi bu telefonda hesaplanır; bağladığın cihazlara yalnız bu sayfa, şifreli gider." ("Eren de okusun" açıksa `EZBER.md` §6.1'deki ek yarım cümle sürer) |
| iPad'de Kulis ve Ezber'in sonu | C, D | "Bu sayfayı telefonun hesapladı ve yalnız bu iPad'in açabileceği biçimde yolladı. iPad'in kendi kullanımı burada yok: iPadOS bunu hiçbir uygulamaya vermiyor." |
| Ajanda, üyelik ayarı | D | "Ajanda kayıtların PC'ne doğrudan ulaşılamadığında {hizmet} üzerinden şifreli geçer; {hizmet} açamaz. PC'n kayıtları bugünkü gibi okur ve yazar." (PC'siz hesapta ikinci cümle: "Kayıtların asıl kopyası telefonundadır.") |
| Gizlilik politikası | A, B, C | "Uygulama geliştiriciye hiçbir veri yollamaz." (değişmez) |
| Gizlilik politikası | D | "Üyelik açarsan geliştiricinin işlettiği aktarıcı e-posta adresini ve şifreli paketlerin üst bilgisini tutar; içeriği açamaz. Üyeliği uygulamadan ya da web'den silebilirsin." |

### 7.2 Hangi veri nerede, hangi yoldan (eklenen satırlar)

| Veri | Doğduğu yer | Durduğu yer | Yol | Aracı ne görür |
|---|---|---|---|---|
| Kulis görünümü (gün, hafta, genel) | Telefon (hesap) | Telefon; bağlı iPad (salt okunur, yedek dışı) | Telefon → PC vestiyeri ya da {hizmet} → iPad, uçtan uca şifreli | Üst bilgi: kimden, kime, ne zaman, boy |
| Ezber sayfası | Telefon | Telefon; bağlı iPad | Aynı | Aynı |
| Bağ kartı (açık anahtarlar, etiket) | Her cihaz | Bağlı cihazlar; vestiyer (yönlendirme için) | QR ve zarf | Açık anahtarlar ve etiket |
| E-posta adresi | Kullanıcı | {hizmet} | HTTPS | Kendisi |
| Ajanda kayıtları (D) | Cihazlar, PC | Yazar ve cihazlar | Doğrudan ya da vestiyer, şifreli | Vestiyer üst bilgiyi görür; PC yazar olarak içeriği okur (bugünkü gibi) |

### 7.3 Bu belgenin bozduğu ya da değiştirdiği kararlar

| # | Belge ve bölüm | Eski karar | Ne olur |
|---|---|---|---|
| 1 | `KULIS-KAYNAKLAR.md` §1, yapısal karar 1 "Tek yön [K]" (`EZBER.md` §6.3 #1'de zaten kısmen bozuldu) | Telefonun topladığı hiçbir şey telefondan çıkmaz | Hesaplanmış görünüm bağlı cihazlara, uçtan uca şifreli çıkar. `/gozlem` "yalnız çekme" değişmezi aynen |
| 2 | `KULIS-KAYNAKLAR.md` §3.1 [K] ve `EZBER.md` §6.1 | "Bu telefondan" ve "PC'nden" cümleleri; Ezber sayfası başı "Hepsi bu telefonda" | §7.1; yeni grup "Bağlı cihazların" |
| 3 | `KULIS-KAYNAKLAR.md` §3.2 ve `EZBER.md` §6.2 tabloları | Telefon verisinin "Durduğu yer: Telefon, Yol: Yok" | §7.2 satırları eklenir |
| 4 | `EZBER.md` §1 tablo, "Ezber motoru" satırı "Telefondan çıkar mı" | Yalnız "Eren de okusun" açıkken | Ayrıca bağlı cihazlara, sayfa olarak |
| 5 | `YOL-HARITASI.md` §3.3 "Güvenlik sınırı" (ve `EZBER.md` §6.3'ün "korunur" notu) | "Uygulama geliştiriciye hiçbir veri yollamaz. Veri yalnız kullanıcının kendi ağında kendi PC'sine gider." | Aşama 1'de doğru kalır. Aşama 2'de (üyelik açan kullanıcıda) bozulur: şifreli paket ve e-posta geliştiricinin aktarıcısına gider |
| 6 | `YOL-HARITASI.md` §5 madde 5 | Politikada "veri geliştiriciye gitmez; eşitleme kullanıcının kendi sunucusuna" | Aşama 2 için §7.1'deki cümle; Veri güvenliği formu yeniden (§7.4) |
| 7 | `YOL-HARITASI.md` §2, 2026-11-25 "yalnız Android" | — | iOS kabuğu (`685d955`) zaten bozmuştu; burada kayda geçer |
| 8 | `apps/ajanda/ios/README.md` "Yok (bilerek): Kulis/gözlem" | iOS'ta Kulis yok | iPad Kulis ve Ezber'i salt okunur gösterir; toplama yine yok |
| 9 | `KULIS.md` §5.11, §15 "Gizlilik metni" | Kaynak bölümünün cümleleri | §7.1 |
| 10 | `AJANDA.md` "Kapsam ve eşleştirme" | Ajanda cihazı `/ajanda` ve `/gozlem` açar | `/vestiyer`'i de açar (genişleme, bozma değil); iPad `/gozlem` açmaz |
| 11 | `GOZLEM.md` "Birden çok ajanda cihazı" | Kabul edilen sınır | Bozulmaz; "iPad bu yolu açmaz" cümlesi eklenir |
| 12 | `AJANDA.md` `pair_request.platform` = `"android"` | Tek platform | iPad bugün `android` yollar; v4'te `ios` (G1) |

Bozulmayanlar: `YOL-HARITASI.md` §3.3 "düz yerel ağ desteği açılmamalıdır" (Turne yerel ağ açmaz); `KULIS-KAYNAKLAR.md`
§1 karar 2 "üçüncü tarafa yalnız PC sorar" (aktarıcı içerik görmez, sorgu yapmaz); `KULIS-KAYNAKLAR.md` §9 soru 8
(PC'deki gözlem kopyası; Turne'yle ilgisiz); `EZBER.md` yapısal karar 3 (mesaj metni hiçbir yere gitmez: görünüm şeması
böyle bir alanı tanımaz).

### 7.4 Yayın koşulu

`KULIS-KAYNAKLAR.md` §3.4 (a)-(c) ve `EZBER.md` §6.4 (d)-(e) sürer; eklenir:

- (f) **Görünüm şeması yasak alan taşıyamaz:** paket adı, koordinat, dakika düzeyinde uygulama adı, medya başlığı,
  mesaj ya da arama metni için alan yoktur; şema testi bunu şemanın yapısından sabitler (`/gozlem`'in yöntemi).
- (g) **PC açık metin görmez:** uçtan uca testte telefon, ayırt edici bir işaret metni taşıyan görünüm yollar; PC'nin
  veri kökü (vestiyer deposu dahil), `eren.db` ve servis günlüğü bu işaret için taranır, bulunmaz.
- (h) **Vestiyer modülünü asistan araçları ve konuşma içe aktarmaz** (bağımlılık testi, `kulis-bagimlilik.test.ts`
  düzeni); depo `eren.db`'ye girmez.
- (i) Aşama 2: uygulama içi ve web'de hesap silme çalışıyor; App Store gizlilik etiketi ve Play Veri güvenliği formu
  uçtan uca şifreli veri için **muhafazakâr** doldurulur ("kullanım verisi, uygulama işlevi için, kimliğe bağlı
  değil, şifreli aktarılıyor") ta ki şifreli verinin "toplanmış" sayılmadığı birincil kaynakla doğrulanana dek **[D?]**.

## 8. iPad ekranları (iskelet, durumlar, metinler)

Görsel dil, bu belge yazılırken `DEFTER.md` diye seçilmişti (kâğıt, mürekkep, kurşun; `kagit`, `kagitKart`,
`murekkep`, `kursun`; Kalam yalnız kenar notu). Defter 2026-12-03'te geri alındı: telefonda kâğıt dili artık yalnız
Kulis'in ve Ezber'indir, `aydinger` koddan kalktı; iPad'in dili iPad dilimi başlarken yeniden seçilir. iOS geliştiricisi bu iskelet içinde tasarlar; ölçüleri ve hareketi kendisi seçer, değiştirdiğini
yazar. iPad yatay ve dikey çalışır (`project.yml` iPad yönleri).

### 8.1 Bağlama (Ayarlar > "Telefonla bağla")

| Durum | Ekranda |
|---|---|
| PC eşleşmesi yok | "Önce bu iPad'i PC'ne eşleştir; telefonla bağ PC üzerinden kurulur." Düğme: "PC ile eşleştir" |
| Hazır | "Telefonunda Ajanda > Ayarlar > Bağlı cihazlar > 'iPad bağla'yı aç ve çıkan kodu okut." Düğme: "Kodu okut" |
| Okutuldu, onay | Başlık "{etiket} ile bağlanılsın mı?"; gövde "Bu telefonun Kulis ve Ezber sayfaları bu iPad'e gelecek." (güvenlik kodu bu anda yoktur, §9.4). Düğmeler "Bağla" / "Vazgeç" |
| Yollanıyor ya da yanıt bekleniyor | "Telefonun yanıtı bekleniyor. Telefonda kod ekranı açık kalsın." (kendi saatiyle en çok 15 dk; "Vazgeç" telefona `ayrilma` yollar) |
| Kod geldi, telefonun onayı bekleniyor | "Telefonda bu kodu onayla: 1234 5678" ve "Telefonda onay bekleniyor" (ilk `dizin` gelene dek) |
| Bağlandı | Kenar notu (Kalam) "bağlandı"; satır: "{etiket} · telefon · bağlandı {tarih}" |
| Hatalar | Süre doldu: "Bu kodun süresi doldu; telefonda yenisini aç." · Saat: "Telefonun ve iPad'in saati uyuşmuyor." · Başka PC: "Telefon başka bir PC'ye bağlı. İkisi aynı PC'ye eşleşmeli." · Bozuk ya da tanınmayan kod: "Bu bir Ajanda bağlama kodu değil." · Yeni sürüm kodu: "Bu kodu okumak için uygulamayı güncelle." · Kendi kodu: "Bu kod bu cihazın kendi kodu." · PC'ye ulaşılamıyor: "PC'ye ulaşılamıyor; bağ PC açılınca tamamlanır." · Yanıt gelmedi: "Telefondan yanıt gelmedi. Telefonda kod ekranı açık mıydı?" |

Bağlı cihaz satırının menüsü: "Güvenlik kodu" (sekiz hane, iki ekranda karşılaştırılır; bağla birlikte saklanan girdilerden yeniden hesaplanır, VESTIYER.md §4), "Telefondan yeniden iste"
(`tazele_iste`), "Bağı kaldır" (onay: "Bu telefondan gelen Kulis ve Ezber sayfaları bu iPad'den silinecek.").

### 8.2 Kulis (salt okunur)

- Giriş: iPad'in ana ekranında Kulis girişi yalnız bağlı bir telefon varsa görünür **[Ö]**.
- İskelet, `KULIS.md` §5.1'in sırası: baş (gün adı, başlık cümlesi) → hikâye → halka → koçanlar → plan ve gerçek →
  kadro → repertuvar → Suflörün notları → rekorlar ve seriler → haftanın afişi → kaynaklar. Yatayda iki sütun
  **[Ö]**: solda halka ve koçanlar, sağda metinler. Günler arası yatay kaydırma, 14 gün.
- Halkaya dokunmak saat ve kategoriyi okur ("14:32 · İzle"); uygulama adı yoktur (§4.1).
- Hiçbir düzenleme, gizleme ya da izin düğmesi yoktur. Kaynaklar bölümü telefonun kaynaklarının durumunu yazar ve
  §7.1'deki iPad cümlesiyle biter.
- Başın altında her zaman kaynak satırı (`kucuk`, `kursun`): "{etiket}'ten · son paket {saat}".

### 8.3 Ezber (salt okunur)

- `EZBER.md` §8.2 iskeleti: gruplar, maddeler (cümle, dayanak, çetele), "Eskiler" katlı, "Eren'in notları" kurşun
  yazıyla ve "— Eren" imzasıyla (`EZBER.md` §5.6).
- İşaret, unut, gizle yoktur. Sayfa sonu: "Doğru, yanlış ve unut işaretlerini telefondan verirsin."
- `isaret = dogru` maddede mürekkep tik; `duzeltildi`'de kullanıcının verdiği ad zaten cümlededir.

### 8.4 Bayatlık ve boş durumlar

| Durum | Gösterim |
|---|---|
| Bugünün sayfası 2 saatten yeni | Yalnız kaynak satırı |
| 2-24 saat | Kaynak satırı `kursun` + kenar notu "biraz eski" |
| 24 saatten eski ya da bugünün sayfası yok | Sayfa başında kâğıt şerit: "Telefondan bir gündür yeni sayfa gelmedi. Telefon kapalı olabilir, PC'ye ulaşamıyor olabilir ya da bağ kopmuş olabilir." Düğme "Telefondan yeniden iste" |
| iPad PC'ye ulaşamıyor | "PC'ye ulaşılamıyor; gösterilen sayfalar son gelenler." |
| Hiç sayfa gelmedi | "Henüz telefondan bir şey gelmedi. Telefon saatte bir yollar; beklemek istemezsen telefonda Kulis'i aç." |
| Bilinmeyen şema | O bölüm yerine: "Bu bölümü göstermek için uygulamayı güncelle." |
| Yuva `dizin`'de, elindeki sürüm eksik ya da eski | Eski sayfa gösterilmez: "Bu sayfanın güncel hâli henüz gelmedi"; iPad en çok saatte bir `tazele_iste` yollar |
| Bağ kaldırıldı (telefon tarafından) | Tost: "{etiket} bağı kaldırdı; sayfaları silindi." |

"Telefon kapalı" ile "PC kapalı" iPad'den ayırt edilemez; metin ikisini de olasılık olarak söyler, birini iddia etmez
("bilinmeyen bilinmiyordur").

### 8.5 Telefon tarafı (Android): Ayarlar > "Bağlı cihazlar"

- Liste: "{etiket} · iPad · bağlandı {tarih} · son paket {saat}".
- "iPad bağla": tam ekran QR (Defter kâğıdı üstünde mürekkep), altında "iPad'de Ayarlar > Telefonla bağla > Kodu
  okut." ve geri sayım (10 dk). `tanisma` gelince: "{etiket} bağlanmak istiyor. iPad'de görünen kod 1234 5678 mi?"
  [Evet] [Hayır] (en çok 15 dk). Evet: "{etiket} bağlandı." ve sayfalar yollanır; Hayır ya da süre dolması: `ayrilma`,
  QR yenilenir.
- Cihaz menüsü: "Güvenlik kodu" (bağla saklanan rol, `tid` ve `n`'den yeniden hesaplanır; yedeğe girmez, VESTIYER.md §4), "Neler gider" (Ezber türleri tek tek, §11 soru 2), "Bu cihazı çıkar".
- Kulis kaynaklarında yeni grup "Bağlı cihazların" ve §7.1 cümlesi.

## 9. iOS geliştiricisi için sözleşme

> **Normatif olan bu bölüm değil, `apps/phone/docs/VESTIYER.md`'dir** (T1'de yazıldı; vektörleri
> `apps/phone/protocol/vektorler/turne-*.json`, `vestiyer-mesaj.json`). İkisi ayrışırsa **VESTIYER.md ve vektörler
> geçerlidir**; bu bölüm düzeltilir. iOS ve Android VESTIYER.md'den yazılır, buradan değil.

Bu bölüm sözleşmenin tasarım özetidir. VESTIYER.md §14'ün bağımsız kripto gözden geçirmesinden çıkan sapmalar
burada ve §4, §8'de işlendi; baytı baytına tanım (DER, HPKE ara değerleri, açma adımlarının tam tablosu, durum
makinesi kuralları) yalnız VESTIYER.md'dedir.

### 9.0 Kapsam ve ilk dilim

- iPad'in işi: bağ kimliği; QR okuyup tanışma; `/vestiyer` istemcisi; zarf açma ve yollama; alıcı durum makinesi;
  görünümleri yerelde saklama ve çizme. Ajanda eşitlemesi bugünkü kabuk ve çekirdekle sürer (§9.12).
- Kripto yalnız CryptoKit ile yapılır; çekirdeğe girmez (Android'de de Kotlin'dedir, `/gozlem` istemcisi gibi).
- **İlk dilim (T6a):** ağsız kitaplık: anahtar üret/sakla, kart kur ve doğrula, `bag_id`, zarf aç ve kapat, açık metin
  çerçevesi, kanıt, güvenlik kodu, yuva kimliği; `turne-kripto.json` ve `turne-alici.json` vektörlerinin hepsi
  geçiyor. Önerilen sıra VESTIYER.md §0'dadır (HPKE önce CFRG vektörüyle, §9.13).

### 9.1 Ön koşullar

- iPad ajanda kapsamıyla PC'ye eşleşmiştir. Çekirdekten: `eslesmeDurumu()` → `Eslesti{deviceId, host, port}`;
  PC'nin açık anahtarı (SPKI DER) → `eslesmePcAnahtari()` (T8b ekler; G10). PC eşleşme anahtarıyla imza bugünkü
  `AnahtarlikKimlik` (`KimlikKabugu`) ile atılır.
- **PC parmak izi** = `hex(SHA-256(PC SPKI DER))`'in ilk 32 karakteri (küçük harf).
- Saat: bütün `*_ms` alanları Unix epoch milisaniyesidir, tam sayı, 0 ≤ x ≤ 2^53−1.

### 9.2 Kodlama kuralları

- JSON UTF-8'dir, BOM yoktur. İkili alanlar **standart base64, dolgulu ve kanonik** (RFC 4648 §4; çözülüp yeniden
  kodlanınca aynı metin çıkmalı, çıkmıyorsa alan geçersiz). Hex küçük harftir. Aynı adlı iki üyeli JSON nesnesi
  üretilmez; ayrıştırıcısı bunu görebilen alıcı reddeder (VESTIYER.md §1).
- Metin sınırları UTF-16 birimidir (`GOZLEM.md` ile aynı; Swift'te `s.utf16.count`, `s.count` değil). Unicode
  normalleştirmesi yapılmaz: değer çözüldüğü gibi kullanılır, imzalanır, gösterilir. Metin alanlarında denetim
  karakteri (U+0000-U+001F, U+007F-U+009F) ve eşsiz vekil yoktur.
- İmza metinleri satırların tek `\n` ile birleşimidir, sonda satır sonu yoktur; imzalanan bayt dizisi metnin
  UTF-8'idir. İmza: ECDSA P-256 + SHA-256, **kesin DER** (8-72 bayt, 1 ≤ r, s ≤ n−1), base64 (CryptoKit
  `P256.Signing.ECDSASignature.derRepresentation`). Ham r‖s (64 bayt) ve kanonik olmayan DER geçersizdir.
- `kod` = `^[a-z_]{1,32}$`. `tarih` = `YYYY-MM-DD`. `saat` = `HH:MM` (24 saat).
- Taşıma çerçeveleri ve zarf **katıdır** (bilinmeyen alan → ret). Zarfın içindeki içerik ve görünüm gövdeleri
  **hoşgörülüdür**: bilinen alanlar türüne ve sınırına uymalı, bilinmeyen alan yok sayılır (gönderen iPad
  uygulamasından hızlı güncellenir).

### 9.3 Bağ kimliği

| Parça | Tanım |
|---|---|
| İmza anahtarı | `P256.Signing.PrivateKey`; açığı SPKI DER (`derRepresentation`) |
| Kutu anahtarı | `P256.KeyAgreement.PrivateKey`; açığı X9.63 sıkıştırılmamış nokta, 65 bayt, `0x04` ile başlar (`x963Representation`) |
| Saklama | İkisi de anahtarlıkta, `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, eşitlenmez (iCloud Anahtar Zinciri yok), yedekle başka cihaza geçmez (bugünkü cihaz anahtarı kararıyla aynı, README). Turne'nin **bütün** durumu (sayaç, yuva tuzu, güvenilen kartlar, gönderen başına durum, işlenmiş `zarf_id`'ler, imleç, görünümler, giden kuyruk) yedek dışıdır. Geri yüklenen iPad'in yeniden tanışması gerekir; bu istenen davranıştır |
| Ömür | Uygulama silinene ya da kullanıcı "Bağ kimliğini sıfırla" diyene dek. PC eşleşmesini kaldırmak silmez. iOS'ta anahtarlık öğeleri uygulama silinince kalabilir: uygulama verisi yokken anahtarlıkta eski bağ kimliği bulunursa silinir, yenisi üretilir |
| `bag_id` | `hex(SHA-256(imza SPKI DER))`'in ilk 32 karakteri |
| Yuva tuzu | 32 rastgele bayt, kimlikle birlikte; hiç paylaşılmaz (§9.5) |
| Gönderen sayacı | Kalıcı tam sayı, 1'den başlar, her gönderilen içerikte bir artar (`sira`), hiç geri gitmez. Anahtarlarla bir birimdir: **sayaç kaybolursa kimlik yeniden üretilir** (yeni `bag_id`, yeniden tanışma) |

**Kart** (JSON nesnesi, katı):

| Alan | Tür ve sınır |
|---|---|
| `v` | `1` |
| `bag_id` | 32 hex |
| `platform` | `"android"`, `"ios"`, `"pc"` |
| `imza_acik` | base64, **tam 91 bayt**: tek DER biçimi, sabit önek `3059301306072a8648ce3d020106082a8648ce3d030107034200` ‖ `0x04` ‖ X ‖ Y (başka DER biçimi geçersiz; bir anahtarın tek `bag_id`'si olur) |
| `kutu_acik` | base64, 65 bayt, `0x04` ile başlar, eğri üstünde |
| `olusma_ms` | ms |
| `etiket` | isteğe bağlı, metin 1-40; **imzalıdır** (kart bütünüyle imzalı), ama sahibinin seçtiği addır: yalnız gösterilir, ona göre karar verilmez |
| `imza` | kesin DER imza (§9.2); imza anahtarıyla aşağıdaki metnin imzası |

Kart imza metni:

```
eren-turne-kart-v1
<bag_id>
<platform>
<imza_acik>
<kutu_acik>
<olusma_ms>
<etiket; yoksa boş satır>
```

Kart doğrulama: katı şema ve sınırlar; `imza_acik` yukarıdaki biçimde; `bag_id` ondan türüyor; iki nokta eğri
üstünde; imza tutuyor. Herhangi biri tutmazsa kart geçersiz (`kart_gecersiz`).

**Güvenlik kodu:** `s = SHA-256(UTF-8("eren-turne-sas-v1\n" + tanitan_bag_id + "\n" + katilan_bag_id + "\n" + tid +
"\n" + n))`; `n`, tanıtanın `tanisma_tamam`'da yolladığı 16 rastgele baytın base64'üdür (§9.4). Roller sabit sıradadır
(önce tanıtan). Kod = `s`'in ilk 4 baytının büyük sonlu işaretsiz tamsayısı mod 100 000 000, 8 haneye sıfırla
doldurulur, "1234 5678" biçiminde gösterilir. Kod yalnız iki `bag_id`'den çıksaydı, kimlikleri önceden bilen biri
(ör. PC) kendi kimliğini kodu tutturacak biçimde üretebilirdi; `n`'yi tanıtan katılanın kartını gördükten sonra seçer.

### 9.4 Tanışma

Roller: **tanıtan** QR'ı gösterir (aşama 1'de telefon), **katılan** okur (iPad).

QR içeriği: tek satır UTF-8 JSON, en çok 1 200 bayt, QR bayt kipinde (katı):

| Alan | Tür |
|---|---|
| `t` | `"eren-turne"` |
| `v` | `1` |
| `tid` | 16 hex (8 rastgele bayt): tanışma kimliği |
| `sir` | base64, tam 16 bayt |
| `son` | ms: geçerlilik sonu (oluşturma + 10 dk) |
| `pc` | Aşama 1: tanıtanın PC parmak izi (§9.1). Aşama 2'de yerine `hesap` (U1) |
| `kart` | Tanıtanın kartı |

Katılanın adımları:

1. QR denetimleri, bu sırayla ve her biri kendi koduyla (tam tablo VESTIYER.md §5, `turne-qr.json`): boy, JSON, `t`
   (`qr_tanimsiz`); `v` (`qr_surum`); katı alanlar (`qr_tanimsiz`); `son` < şimdi − 5 dk (`qr_suresi_doldu`);
   `son` > şimdi + 15 dk (`qr_saat_uyusmuyor`: "Telefonun ve iPad'in saati uyuşmuyor."); `pc` kendi PC parmak izi
   değil (`qr_baska_pc`); **sonra** kart (§9.3, `kart_gecersiz`); `kart.bag_id` kendi `bag_id`'si (`kendi_karti`).
2. Kullanıcıya tanıtanın etiketini gösterip onaylat ("{etiket} ile bağlan?"); güvenlik kodu bu anda **yoktur**. Onay
   anında `son` < şimdi − 5 dk denetimi yeniden yapılır (tutmazsa `qr_suresi_doldu`, hiçbir şey yollanmaz).
3. Onayda: tanıtanın kartını güvenilenlere **`bekliyor`** durumunda, `tid`'iyle yaz (§9.8); `kanit` hesapla;
   `tanisma` içeriğini tanıtana zarfla yolla (§9.6, kalıcı giden kuyruk).
4. `tanisma_tamam{tid, n}` gelince bağ kurulur (`bagli`), `sir` silinir; güvenlik kodu (§9.3) gösterilir: "Telefonda
   bu kodu onayla: 1234 5678". Telefonun onayı ilk `dizin`'in gelmesiyle anlaşılır; o zamana dek "Telefonda onay
   bekleniyor".
5. Bekleme **kendi saatiyle**, `tanisma` kuyruğa girdikten sonra 15 dakikadır (`son`'a bakılmaz). Süre dolarsa ya da
   kullanıcı vazgeçerse tanıtana `ayrilma` yollar, kartı güvenilenlerden çıkarır: "Telefondan yanıt gelmedi. Telefonda
   kod ekranı açık mıydı?" (telefon bağı kurmuş ama `tanisma_tamam` kaybolmuşsa bu `ayrilma` telefonu da temizler).

`kanit` = base64(HMAC-SHA256(anahtar = `sir` baytları, ileti = UTF-8(`"eren-turne-tanisma-v1\n" + tid + "\n" +
tanitan_bag_id + "\n" + katilan_bag_id`))).

Tanıtanın adımları (telefon; iPad'in bilmesi için): `tanisma` zarfını açar; içindeki kartı doğrular, `kart.bag_id`
zarfın `gonderen`'ine eşit mi, zarf imzası bu kartla tutuyor mu, `tid` canlı mı (kendi saatiyle şimdi ≤ `son` + 5 dk:
katılanın QR payıyla aynı pay, yoksa son anda okunan QR'ın `tanisma`'sı düşerdi; VESTIYER.md §5), `kanit`
tutuyor mu bakar. Hepsi tutarsa `tid`'i **tüketir**, katılanı `bagli` ama **onaylanmamış** yazar, 16 rastgele baytlık
`n` ile `tanisma_tamam{tid, n}` yollar ve kodu gösterir: "{etiket} bağlanmak istiyor. iPad'de görünen kod 1234 5678
mi?" [Evet] [Hayır]. **Yalnız Evet'ten sonra** bütün görünümleri ve bir `dizin` yollar; Hayır ya da 15 dk yanıt yoksa
`ayrilma` yollar ve katılanı siler. Onaylanmamış katılana `tanisma_tamam` ve `ayrilma` dışında hiçbir şey gitmez.
Bağlıyken gelen geçerli `tanisma` (yeniden tanışma) da aynı onaydan geçer. Tutmayan `tanisma` sessizce atılır
(yalnız kodu sayılır).

Neden telefonda onay: `sir` yalnız QR'dadır, ama QR'ın fotoğrafını çeken ve vestiyere zarf koyabilen biri (aynı PC'ye
eşleşmiş bir cihaz ya da PC'nin kendisi) iPad'den önce geçerli bir `tanisma` yollayabilir; onaysız telefon bütün
sayfaları ona yollardı. Onaylı akışta saldırgan yalnız `tanisma_tamam` alır; iPad'de kod görünmez ya da başka kod
görünür, kullanıcı telefonda "Hayır" der.

### 9.5 Zarf

Zarf JSON nesnesi (katı):

| Alan | Tür ve sınır |
|---|---|
| `v` | `1` (sayı ve başka değer: `surum_desteklenmiyor`) |
| `gonderen` | `bag_id` |
| `alici` | `bag_id`, `gonderen`'den farklı |
| `zarf_id` | 32 hex (16 rastgele bayt) |
| `olusma_ms` | ms |
| `enc` | base64, 65 bayt, `0x04` ile başlar (HPKE kapsüllenmiş anahtar) |
| `sifreli` | base64; çözülmüş boyu 1 040 ile 262 160 bayt arası ve (boy − 16) 1 024'ün katı |
| `imza` | kesin DER imza (§9.2) |

**Şifreleme: HPKE, RFC 9180, temel kip (mode_base).** Takım: KEM `DHKEM(P-256, HKDF-SHA256)` (0x0010), KDF
`HKDF-SHA256` (0x0001), AEAD `AES-256-GCM` (0x0002). CryptoKit karşılığı `HPKE.Ciphersuite.P256_SHA256_AES_GCM_256`
(iOS 17+ **[D?]**, T0a; uygulamanın en düşük sürümü zaten iOS 17, README). Android'de platformda HPKE yoktur; aynı
takım JCA üstünde (ECDH, HMAC-SHA256, AES/GCM; API 26'da var) RFC'ye göre yazılır.

- Alıcı açık anahtarı `pkR` = alıcının `kutu_acik`'ı.
- `info` = UTF-8(`"eren-turne-zarf-v1\n" + gonderen + "\n" + alici + "\n" + zarf_id + "\n" + olusma_ms`).
- `aad` = boş.
- Tek atımlık: `enc, sifreli = Seal(pkR, info, aad, P)`; `sifreli` = şifreli metin ‖ 16 baytlık GCM etiketi
  (CryptoKit `HPKE.Sender(recipientKey:ciphersuite:info:)`, `seal(_:authenticating:)`, `encapsulatedKey`).

**Açık metin çerçevesi `P`:** `uint32_be(len(J)) ‖ J ‖ 0x00 × k`. `J` içeriğin UTF-8 JSON'u; `k`, toplam boyu
1 024'ün en küçük katına tamamlayan sıfır sayısı (0 ≤ k < 1 024). Toplam en çok 262 144 bayt (256 KiB). Açarken: ilk
4 bayt `len` (işaretsiz); `4 + len` ≤ toplam; toplam **tam olarak** `4 + len`'in en küçük 1 024 katı (dolgu en küçük
olmak zorunda); dolgu baytlarının hepsi sıfır; değilse `cerceve_bozuk`. `J` katı UTF-8'dir, BOM ile başlamaz.

**İmza:** gönderenin imza anahtarıyla şu metnin imzası:

```
eren-turne-zarf-imza-v1
<gonderen>
<alici>
<zarf_id>
<olusma_ms>
<enc (base64, zarftaki gibi)>
<hex(SHA-256(sifreli'nin çözülmüş baytları))>
```

**Yuva kimliği (aracının gördüğü):** `yuva` = `hex(HMAC-SHA256(gönderenin yuva tuzu, UTF-8("eren-turne-yuva-v1\n" +
alici + "\n" + yuva_adi)))`'nin ilk 32 karakteri. Aynı alıcıya aynı adla yazılan zarf, vestiyerde teslim edilmemiş eskisinin yerine
geçer. Yerine geçmesi istenmeyen içerik (tanışma, görünüm silme) için `yuva_adi` = `"tek/" + zarf_id` (§9.6).

**Açma sırası (alıcı)**, özet; 16 adımlık tam tablo VESTIYER.md §6.7'dedir, ilk tutmayan adım kodu verir:

1. JSON değil ya da boy aşıyor → `yapi_bozuk`; `v` sayı ve 1 değil → `surum_desteklenmiyor`; katı şema, sınırlar,
   kanonik base64, `gonderen` ≠ `alici` → `yapi_bozuk`.
2. `alici` kendi `bag_id`'si değil → `alici_degil`. `olusma_ms` şimdi + 1 gün'den ileride ya da 30 günden eski →
   `zaman_disi`.
3. Gönderen güvenilenlerdeyse: imza onun kartıyla (`imza_gecersiz`), **sonra** `zarf_id` bu gönderenden işlenmiş mi
   (`yinelenen`). Gönderen güvenilmiyor ve bekleyen tanışma yoksa **açmadan** `gonderen_tanimsiz`.
4. Aç (`cozulemedi`), çerçeve (`cerceve_bozuk`), içerik: katı UTF-8, BOM yok, JSON nesnesi, `v` = 1, `sira` ≥ 1,
   bilinen türün alanları (`icerik_gecersiz`; `tanisma` kartının şeması da burada). Gönderen güvenilmiyor ve `tur` ≠
   `tanisma` → `gonderen_tanimsiz`.
5. `tanisma` denetimleri, gönderen güvenilse de (yeniden tanışma): kartın noktaları ve imzası (`kart_gecersiz`),
   `kart.bag_id` = `gonderen` (`tanisma_gecersiz`), güvenilmeyen gönderende zarf imzası içindeki kartla
   (`imza_gecersiz`), `tid` bekliyor ve `son` geçmemiş, `kanit` (`tanisma_gecersiz`).
6. Hata hangisi olursa olsun: içerik gösterilmez ve saklanmaz, yalnız kod sayılır; zarf vestiyerde teslim alınmış
   sayılır (§9.9 `al`), kutuyu tıkamaz.

**İşlenmiş `zarf_id` kaydı** yalnız bütün adımlar geçince, durum değişikliğiyle aynı kalıcı işlemde yazılır (bozuk
bir zarf gerçeğinin `zarf_id`'sini "görülmüş" yapamaz) ve en az `olusma_ms + 30 gün`'e dek tutulur. Tekrara karşı
asıl koruma `sira`'dır (§9.8).

### 9.6 İçerik türleri

Her içerik `{v: 1, tur, sira, ...}` taşır; `v` = 1, `sira` 1..2^53−1. `sira` gönderenin sayacıdır (§9.3). Bilinmeyen
`tur` yok sayılır.

| `tur` | Yön | Alanlar |
|---|---|---|
| `tanisma` | katılan → tanıtan | `tid` (16 hex), `kart` (katılanın), `kanit` (base64, 32 bayt), `semalar` ([metin ≤ 32] ≤ 16: çizebildiği şemalar) |
| `tanisma_tamam` | tanıtan → katılan | `tid`, `n` (base64, 16 bayt: güvenlik kodunun tanıtan payı, §9.3) |
| `yetenek` | herhangi | `semalar`: uygulama güncellenip liste değişince yollanır |
| `gorunum` | telefon → ekranlı cihaz | `yuva_adi` (`^[a-z0-9/_-]{1,64}$`), `sema` (§9.7), `uretim_ms`, `veri_son_ms` (ms ya da null: dayandığı en yeni veri), `govde` (nesne) |
| `gorunum_sil` | telefon → | `yuvalar` ([yuva_adi] 1-64) **ya da** `hepsi: true` (yalnız biri) |
| `dizin` | telefon → | `yuvalar` ([{`yuva_adi`, `sira`}] ≤ 64): bu alıcı için şu an var olan bütün yuvalar ve her birine yollanan son `gorunum`'un `sira`'sı. Telefon bağ onaylanınca, her saatlik işin sonunda ve her silme ya da değişiklikten (ör. "unut") sonra yollar; seçici düşürülen silmeyi ya da güncellemeyi onarır (§9.8) |
| `tazele_iste` | iPad → telefon | (yok) |
| `ayrilma` | herhangi | (yok): bağ kaldırıldı |
| `cihaz_tanit`, `cihaz_cikar`, `ajanda_esitle`, `ajanda_yanit`, `golge`, `golge_bitti` | — | Aşama 2 (U1); aşama 1'de gelmez, gelirse yok sayılır |

Yuva adları (§9.5'teki yuva kimliğinin girdisi): görünümde `yuva_adi` alanı (`kulis/gun/<tarih>`,
`kulis/hafta/<pazartesinin tarihi>`, `kulis/genel`, `ezber/sayfa`); `tazele_iste`, `ayrilma`, `yetenek`, `dizin` ve
`tanisma_tamam`'da içeriğin `tur`'u (`"tazele_iste"` gibi: aynı türden teslim edilmemiş eskisinin yerine geçer);
`tanisma` ve `gorunum_sil`'de `"tek/" + zarf_id` (hiçbiri ötekinin yerine geçmemeli: iki ayrı silme ikisi de
ulaşmalı).

### 9.7 Görünüm şemaları

Telefon her alıcıya o alıcının `semalar` listesindeki en yeni uygun şemayla yollar. Şema adı sürümü taşır; kırıcı
değişiklik yeni ad ister, eklenen alan istemez (hoşgörü kuralı, §9.2). Gösterimler: `dk` = gün başlangıcından
(`halka.bas_ms`) dakika, 0-1 560; `[a, b, k]` üçlü dizi.

**`kulis-gun-1`** (`kulis/gun/<tarih>`):

| Alan | Tür ve sınır | Anlamı |
|---|---|---|
| `tarih`, `dilim` | tarih; metin ≤ 64 (IANA) | Gün ve telefonun o günkü saat dilimi |
| `tamamlandi`, `bos` | bool | Gün bitti mi; hiç veri yok mu |
| `baslik` | metin ≤ 160 | Günün başlık cümlesi |
| `paragraflar` | [metin ≤ 1 200] ≤ 6 | Günün hikâyesi |
| `kenar_notu` | metin ≤ 120, isteğe bağlı | Kalam notu |
| `halka.bas_ms`, `halka.bit_ms`, `halka.simdi_ms` | ms; `bit_ms` > `bas_ms`, en çok 26 saat sonra; `simdi_ms` null olabilir (biten gün) | Halkanın zaman ekseni |
| `halka.izler` | [{`cihaz`: `"telefon"`, `"pc"`, `"konsol"`; `dilimler`: [[`bas_dk`, `bit_dk`, `kategori` (kod)]] ≤ 720}] ≤ 3 | Dakika aralığı ve kategori; uygulama adı yok |
| `halka.el_almalar` | [dk] ≤ 600 | Telefonu eline alma anları |
| `halka.isler` | [{`dk`, `baslik` ≤ 120, `kesin` bool}] ≤ 100 | Biten işler |
| `halka.uykular` | [{`bas_dk`, `bit_dk`, `guven`: `"dusuk"`, `"orta"`, `"yuksek"`}] ≤ 3 | Uyku tahmini |
| `halka.odaklar`, `halka.sarj` | [[`bas_dk`, `bit_dk`]] ≤ 48 | Odak blokları, şarj |
| `halka.adim_saatleri` | [[saat 0-25, adım ≥ 0]] ≤ 26 | Saatlik adım |
| `halka.kapsam` | [{`kaynak` kod, `araliklar` [[`bas_dk`, `bit_dk`]] ≤ 48}] ≤ 12 | Gözlenen aralıklar (dışı "bilinmiyor" çizilir) |
| `kocanlar` | [{`anahtar` kod, `etiket` ≤ 24, `deger` ≤ 16, `birim` ≤ 12?, `alt` ≤ 80?, `yaklasik` bool}] ≤ 6 | Biçimlenmiş metin; iPad hesap yapmaz |
| `plan` | null ya da {`satirlar`: [{`baslik` ≤ 120, `tur` kod, `durum`: `"bitti"`, `"kaldi"`, `"iptal"`, `"ertelendi"`; `plan_saat` saat?, `bitis_saat` saat?, `fark_dk` tam sayı?, `erteleme` ≥ 0}] ≤ 80, `ozet` ≤ 200} | Plan ve gerçek |
| `kadro` | [{`ad` ≤ 64, `cihaz`, `kategori` kod, `dk` ≥ 0}] ≤ 20 | Uygulama başına günün toplamı |
| `repertuvar` | [{`ad` ≤ 64, `kategori` kod, `dk` ≥ 0}] ≤ 10 | Kanal ya da sanatçı, günün toplamı |

**`kulis-hafta-1`** (`kulis/hafta/<pazartesi>`): `baslangic`, `bitis` (tarih); `ad` {`baslik` ≤ 80, `alt` ≤ 160?};
`gunler` [{`tarih`, `bos` bool, `ekran_dk`?, `biten_is`?, `adim`?, `uyku_dk`?}] tam 7; `sayilar` [{`anahtar` kod,
`etiket` ≤ 24, `deger` ≤ 16, `onceki` ≤ 16?, `alt` ≤ 80?}] ≤ 8; `en_verimli_gun`, `en_hareketli_gun` (tarih?).

**`kulis-genel-1`** (`kulis/genel`): `kategoriler` [{`kod`, `ad` ≤ 24}] ≤ 16 (halka lejantı; bilinmeyen kategori
"Diğer" çizilir); `rekorlar` [{`metin` ≤ 200, `tarih`, `yeni` bool}] ≤ 12; `seriler` [{`etiket` ≤ 40, `guncel` ≥ 0,
`en_uzun` ≥ 0, `bugun` bool}] ≤ 8; `notlar` {`ogreniyor` {`eldeki_gun`, `gereken_gun`}?, `metin` ≤ 400, `liste`
[{`baslik` ≤ 80, `metin` ≤ 400, `dayanak` ≤ 160}] ≤ 8}; `kaynaklar` [{`kaynak` kod, `ad` ≤ 40, `grup`: `"telefon"`,
`"pc"`, `"hesap"`; `hal` kod (`calisiyor`, `kapali`, `izin_yok`, `eslesmedi`, `ulasilamiyor`, `saat_uyusmuyor`,
`giris_gerekli`, `sunmuyor`; bilinmeyen "durumu bilinmiyor" okunur); `son_veri_ms` ms?}] ≤ 16.

**`ezber-1`** (`ezber/sayfa`): `hesap_ms` ms?; `ogreniyor` {`eldeki_gun`, `gereken_gun`}?; `gruplar` [{`kod`, `ad` ≤
24}] ≤ 12; `maddeler` ve `eskiler` [Madde] ≤ 200 her biri; `eren_notlari` [{`metin` ≤ 600, `tarih`, `tur`: `"not"`,
`"oneri"`}] ≤ 50. Madde: `anahtar` ≤ 128, `tur` (`^[a-z_.]{1,32}$`), `grup` kod, `cumle` ≤ 240, `dayanak_metni` ≤ 160,
`alt_satir` ≤ 160?, `hal`: `"taze"`, `"soluyor"`, `"eski"`; `isaret`: `"yok"`, `"dogru"`, `"duzeltildi"`; `ilk_gun`,
`son_gecis_gun` (tarih); `cetele` [bool] ≤ 12.

Bir alan sınırı aşarsa ya da türü tutmazsa **yalnız o bölüm** gösterilmez ("Bu bölüm okunamadı"); görünümün geri
kalanı çizilir.

### 9.8 Alıcı durum makinesi

Özet; kuralların tam tablosu ve `turne-alici.json` VESTIYER.md §8'dedir.

Gönderen başına kalıcı durum: `durum` (`bekliyor`: katılan, `tanisma_tamam` bekliyor ve o göndericiden başka içerik
işlemez; ya da `bagli`); **`taban`** (bağ kurulurken konan sıra: buna kadar gelen her içerik eskidir, böylece önceki bir
bağın zarfları, ör. eski bir `ayrilma`, yeni bağda geçmez); `dizin` (`{sira, yuvalar: {yuva → sürüm}}`, başta
`{0, {}}`); `son_sira[yuva]` (görünüm ya da silme; silme mezardır); saklanan görünümler; `semalar` (`{sira, liste}`).

| İçerik | Kural |
|---|---|
| `tanisma_tamam` (`bekliyor`, `tid` tutuyor) | `bagli`, `taban` = `sira` |
| Herhangi (`bagli`, `sira` ≤ `taban`) | Yok say |
| `gorunum` | `sira` ≤ `son_sira[y]` ise yok say. `sira` < `dizin.sira` ise yalnız `y` dizinde ve `sira` ≥ dizindeki sürümüyse geçer. Geçerse sakla (eskisinin yerine), `son_sira[y]` = `sira` |
| `gorunum_sil{yuvalar}` | Her yuva için `sira` > `son_sira[y]` ise sil ve `son_sira[y]` = `sira` (mezar: sonradan gelen eski zarf onu diriltemez) |
| `gorunum_sil{hepsi}`, `dizin` | `sira` < `dizin.sira` ise yok say; değilse `dizin` = bu liste (`hepsi`'de boş). Listede olmayan yuvanın görünümü **yalnız kendi sırasından eskiyse** silinir (silmeden sonra yollanıp önce varan görünüm kalır); listede `v` sürümüyle olan yuvanın saklanan görünümü `v`'den eskiyse silinir |
| `tanisma` (bağlıyken, denetimlerden geçmiş) | Durumu sıfırla: `bagli`, `taban` = `sira` |
| `yetenek` | `sira` ≤ `semalar.sira` ise yok say (geciktirilmiş eski liste yenisini ezmez); değilse `semalar` = {`sira`, liste} |
| `ayrilma` | Gönderenin bütün görünümlerini ve durumunu sil, kartını güvenilenlerden çıkar; bağ "yok" |
| `tazele_iste`, bilinmeyen | Durum değişmez |

**iPad'in `dizin` yükümlülüğü:** dizinde olup elindeki sürümü eksik ya da eski olan yuvanın eski sayfasını göstermez
("Bu sayfanın güncel hâli henüz gelmedi") ve en çok saatte bir `tazele_iste` yollar. Son uygulanan `dizin`'in
`olusma_ms`'i "Son eşitleme" olarak gösterilir.

Ek kurallar: 30 günden eski `kulis/gun/*` görünümleri iPad'de kendiliğinden silinir. Görünümler Uygulama Desteği
dizininde, yedekten hariç (`isExcludedFromBackup`) ve `NSFileProtectionCompleteUntilFirstUserAuthentication` ile
saklanır. Bir zarfın işlenmesi (durum + görünüm + işlenmiş `zarf_id`) tek işlemde kalıcı yazılır; yazılmadan imleç
ilerlemez (§9.9).

iPad'in bağ durumları: `yok` → `okutuluyor` → `onay` → `yollaniyor` (PC'ye ulaşılamazsa kuyrukta bekler) →
`yanit_bekleniyor` (kendi saatiyle en çok 15 dk; durum makinesinde `bekliyor`) → `kod` (`bagli`, kod gösterilir,
telefonun onayı bekleniyor) → ilk `dizin` → `bagli`; `bagli` → kullanıcı kaldırır (`ayrilma` yollar) ya da `ayrilma`
gelir → `yok`.

### 9.9 `/vestiyer` taşıması (aşama 1)

**Bağlantı.** `ws://<host>:<port>/vestiyer` (ajanda eşleşmesinin adresi). `permessage-deflate` istenmez. İkili
çerçeve yoktur (gelirse 1003 ile kapat). İstemci gelen mesaj sınırını 2 MiB yapar (`URLSessionWebSocketTask`
varsayılanı 1 MiB'tır; bugünkü kabuk 6 MiB kullanır, `Ag/BaglantiYoneticisi.swift` satır 32). Ping 30 s. Bir yanıtı
okumadan ikinci istek yollanmaz; servis bağlantı başına en çok 4 bekleyen çerçeve kabul eder.

**Kimlik** (`GOZLEM.md` "Bağlantı ve kimlik" ile aynı düzen; 10 s içinde bitmeli):

1. ↑ `hello{v:1, type:"hello", device_id, client_nonce}`. `client_nonce`: 32 rastgele bayt, base64 (24-88 karakter).
2. ↓ `auth_challenge{v:1, type:"auth_challenge", server_nonce, server_signature}`. İstemci `server_signature`'ı PC'nin
   açık anahtarıyla `rol = pc` metni üzerinde doğrular; tutmazsa kapatır (PC'ye güvenme).
3. ↑ `auth_response{v:1, type:"auth_response", signature, kart, bag_imza}`. `signature`: PC eşleşme anahtarıyla
   `rol = cihaz` metninin imzası. `kart`: kendi bağ kartı. `bag_imza`: bağ imza anahtarıyla bağ metninin imzası.
4. ↓ `welcome{v:1, type:"welcome", kutu_id, son_sira, server_time_ms, kota}`.

Kimlik metni:

```
eren-vestiyer-auth-v1
<rol: cihaz | pc>
kanal:vestiyer
kapsam:ajanda
<device_id>
<client_nonce>
<server_nonce>
```

Bağ metni:

```
eren-vestiyer-bag-v1
<device_id>
<bag_id>
<client_nonce>
<server_nonce>
```

Servis denetimleri sırasıyla: uzak adres Tailscale aralığında ve PC'nin kendisi değil (`ip_uyusmuyor`); cihaz kayıtlı
(`cihaz_bilinmiyor`); kapsamı `ajanda` (`kanal_desteklenmiyor`); kimlik imzası (`imza_gecersiz`); kart ve bağ imzası
(`kart_gecersiz`); adres eşleşmedeki adres (`ip_uyusmuyor`). Geçince PC `device_id` ↔ `bag_id` eşlemesini yazar (bir
`bag_id` aynı anda tek `device_id`'ye bağlıdır; yeni eşleşmeyle bağ kimliği taşınır).

**Çerçeveler** (her biri `v` ve `type` taşır; katı):

| Yön | `type` | Alanlar | Not |
|---|---|---|---|
| ↑ | `koy` | `istek_id` (`^[A-Za-z0-9_-]{1,32}$`), `yuva` (32 hex), `zarf` (§9.5, katı) | Ayrı `alici` alanı yoktur: alıcı `zarf.alici`'dir. `zarf.gonderen` bağlantının `bag_id`'si değilse ya da zarf şemaya uymuyorsa `sonuc{zarf_gecersiz}`; aynı (alıcı, gönderen, yuva) için teslim edilmemiş zarfın yerine geçer |
| ↑ | `al` | `kutu_id` (16 hex ya da null), `sonra_sira` (0..2^53−1), `azami?` (1..100) | `kutu_id` tutuyorsa `sonra_sira`'ya kadar olanlar teslim alınmış sayılır ve silinir |
| ↑ | `geri_al` | `istek_id`, `alici?` (32 hex), `yuva?` (32 hex) | Bu bağlantının gönderdiği, teslim edilmemiş zarfları siler (alıcı ve yuvayla daraltılır) |
| ↓ | `auth_challenge`, `welcome` | yukarıda; `welcome.kutu_id` 16 hex, `null` olamaz; `kota` = {`azami_bayt`, `kullanilan_bayt`, `azami_zarf`} | |
| ↓ | `sonuc` | `istek_id`, `ok` bool, `sira?` (`koy`), `silinen?` (`geri_al`), `code?` | `koy` ve `geri_al` yanıtı; `code` yalnız `ok` yanlışken vardır, doğruyken yoktur; başarısızlıkta bağlantı kapanmaz |
| ↓ | `kutu` | `kutu_id`, `zarflar` [{`sira` ≥ 1, `yuva`, `konma_ms`, `zarf`}] ≤ 100 (zarfların toplamı ≤ 768 KiB), `son_sira`, `devami` bool | `al` yanıtı; sıra kesin artan. `zarf` çerçeve düzeyinde **yalnız bir JSON nesnesidir**: her biri §9.5 ile ayrıca açılır, bozuk zarf çerçeveyi geçersiz kılmaz ve kutuyu tıkamaz |
| ↓ | `haber` | `son_sira` | İstenmeden gelir: kimlikten sonra, kutuya yeni zarf düşünce, en çok 2 s'de bir |
| ↓ | `error` | `code` | Ardından kapanış |

Yukarı çerçeve en çok 512 KiB (aşan `mesaj_cok_buyuk`).

**İmleç.** İstemci kalıcı olarak `(kutu_id, imlec)` tutar, başta `(null, 0)`. `welcome.kutu_id` saklanandan farklıysa
`imlec = 0`. Döngü: `al{kutu_id, sonra_sira: imlec}` → `kutu`; zarfları sırayla işle (§9.5, §9.8) ve kalıcı yaz;
`imlec = kutu.son_sira` yaz; `zarflar` boş ve `devami` yanlışsa dur. `sonra_sira` servisin sayacını aşarsa ya da
`kutu_id` tutmazsa servis hiçbir şeyi onaylamaz ve baştan verir (`GOZLEM.md` "İmleç ve teslim" ile aynı).

**Servisin sınırları:** alıcı başına teslim edilmemiş en çok 2 000 zarf ve 32 MiB, bunun içinde aynı gönderenden en
çok 1 000 zarf ve 16 MiB (tek bir cihaz bir alıcının kutusunu doldurup telefonun zarflarını düşüremesin); teslim edilmeyen zarf 30 gün sonra
silinir; `koy` cihaz başına dakikada 60 (yeniden bağlanmak sıfırlamaz; denetim sırası, aynı `zarf_id`'nin yeniden
yollanması ve bağ kimliği yenilenince eski kutunun silinmesi VESTIYER.md §10'da). Cihazın ajanda eşleşmesi kaldırılınca (`eren eslestir --ajanda --kaldir`)
eşlemesi ve kutusu silinir. Depo `<veri kökü>\vestiyer\`'dedir, `eren.db`'ye girmez **[Ö]**. Yolu bilmeyen (eski)
servis yükseltmeyi HTTP 404 ile reddeder: "PC'deki servis bu özelliği henüz tanımıyor."

### 9.10 Hatalar

`error{code}` ve kapanış (`GOZLEM.md` "Hatalar" ile aynı kodlar ve kapanış kodları):

| `code` | Kapanış | iPad ne yapar |
|---|---|---|
| `protokol_uyumsuz` | 1002 | "PC'deki servis güncel değil"; öne gelince bir kez yeniden dener, sonra 30 dk bekler |
| `gecersiz_mesaj` | 1008 | İstemci hatası; günlüğe yaz, artan bekleme |
| `mesaj_cok_buyuk` | 1009 | İstemci hatası |
| `zaman_asimi` | 1008 | Artan bekleme ile yeniden |
| `ic_hata` | 1011 | Artan bekleme; imleç değişmez |
| `yetkisiz` | 1008 | İstemci hatası (kimlikten önce iş çerçevesi) |
| `imza_gecersiz`, `kart_gecersiz` | 1008 | "Bağ kimliğinde sorun var"; yeniden denemez, kullanıcıya gösterir |
| `ip_uyusmuyor` | 1008 | "PC ile eşleşme adresi değişti" |
| `cihaz_bilinmiyor` | 1008 | "PC ile eşleşmedi" |
| `kanal_desteklenmiyor` | 1008 | İstemci hatası |

`sonuc.code` (bağlantı kapanmaz): `alici_bilinmiyor` (alıcı bu PC'de bağlı değil: kuyrukta tut, günde bir dene, 7
günde düşür), `kota_asildi` (alıcının kutusu dolu: 1 saat sonra), `zarf_gecersiz` (kalıcı: at), `cok_sik` (1 dk
sonra).

Yeniden bağlanma: bugünkü kabuğun sayıları (`Ag/BaglantiYoneticisi.swift`): 1 s, 2 s, 4 s ... en çok 60 s, ±%20.

### 9.11 Eşitleme tetikleri (iPad)

| Tetik | Ne yapılır |
|---|---|
| Uygulama öne geldi | Bağlan, giden kuyruğu yolla, kutuyu boşalt; önde kaldıkça bağlı kal |
| `haber` (önde) | Kutuyu boşalt |
| Arka plan oturumu (`BGAppRefreshTask`, bugünkü `dev.eren.ajanda.esitleme`) | Ajanda oturumuyla aynı 25 s içinde: bağlan, yolla, boşalt, kapat. Bitmezse imleç kalır, bir sonrakinde sürer |
| Kulis ya da Ezber açıldı | Son alma 2 dk'dan eskiyse boşalt; eldekini hemen çiz, beklemez |
| Elle yenileme | Boşalt; telefon sayfası 2 saatten eskiyse `tazele_iste` de yolla |
| Bağ kuruldu | `tazele_iste` yollamaz: telefon kullanıcı kodu onaylayınca hepsini ve bir `dizin`'i zaten yollar |

Giden kuyruk (tanışma, `tazele_iste`, `ayrilma`) kalıcıdır ve aynı `zarf_id` ile yeniden yollanır (vestiyer aynı
yuvada yerine koyar; alıcı `zarf_id` ile tekilleştirir).

### 9.12 Ajanda tarafında iPad'in uyacakları

- Ajanda eşitlemesi bugünkü iOS kabuğu ve Rust çekirdeğiyle sürer; Turne ona dokunmaz.
- **`/gozlem` açılmaz** (G6). PC'nin Kulis günlüğünün teslim onayı bütün cihazlarda ortaktır; iPad'in çekmesi
  telefonun kayıtları kaybetmesine yol açabilir.
- `pair_request.platform` bugün `android`'dir (G1); iPad'i PC'nin listesinde ayırt etmek için `etiket` olarak "iPad"
  ya da cihazın adı yollanır (sınır `CIHAZ_ETIKETI` = 64, `apps/phone/protocol/src/sinirlar.ts`; bugünkü kabuğun
  `etiket` yollayıp yollamadığı T8a'da bakılır).
- Cihaz başına "Bu cihazda hatırlatma çalmasın" anahtarı (G2, §11 soru 3) yalnız kabukta: çekirdeğin alarm planı
  hesaplanır, kabuk bildirimi kurmaz.

### 9.13 Sınama vektörleri

T1 üretir; dosyalar `apps/phone/protocol/vektorler/` altındadır. Biçim `gozlem-mesaj.json`'dakiyle aynı düzen
(`{ad, ham, gecerli, kod?}`). Özel anahtarlar vektörde ham 32 bayt skaler, base64 (`P256.*.PrivateKey(
rawRepresentation:)`).

| Dosya | İçerik | iPad'in sınaması |
|---|---|---|
| `turne-kripto.json` | `bag_id` örnekleri; geçerli ve bozuk kartlar (her alan tek tek bozulmuş); HPKE açma örnekleri (`skR`, `pkR`, `info`, `aad`, `enc`, `ct`, `pt`); açık metin çerçevesi (geçerli, kısa, dolgusu sıfır olmayan); `kanit`; güvenlik kodu; yuva kimliği; imza metinleri (kart, zarf, vestiyer kimlik ve bağ) ve gerçek P-256 imzalı birer örnek | Hepsi; HPKE'de yalnız açma (CryptoKit geçici anahtarı dışarıdan almaz), ayrıca kendi kapattığını açma |
| `turne-zarf.json` | Alıcı özel anahtarıyla tam zarflar → beklenen içerik JSON'u ya da §9.5 hata kodu (her adım için en az bir bozuk örnek) | Hepsi |
| `turne-qr.json` | QR içerikleri → geçerli ya da hata kodu (süre, saat uyuşmuyor, başka PC, bozuk kart, kendi kartı, eksik alan) | Hepsi |
| `vestiyer-mesaj.json` | Yukarı ve aşağı çerçeveler, geçerli ve geçersiz; `imza.ornek` | Kendi çözücüsü ve kodlayıcısı |
| `turne-gorunum.json` | Her şema için geçerli ve geçersiz gövdeler; ekran işi için gerçekçi birer **tam örnek** (dolu gün, boş gün, biten gün, Ezber öğreniyor) | Çözücü; ekranlar bu örneklerle geliştirilir |
| `turne-alici.json` | Senaryolar: sıralı içerik dizisi (sıra dışı varış, yeniden oynatma, mezar, `hepsi` ve `dizin`, `taban`, `ayrilma`) → beklenen son durum (yuva → `sira`, gövde özeti) | Durum makinesi |

HPKE'nin kendisi için ayrıca bu takımın resmi vektörü: AES-256-GCM'li örnek CFRG'nin HPKE vektör dosyasında **var**
(mode 0, kem 16, kdf 1, aead 2); değiştirilmeden `vektorler/kaynak/cfrg-hpke-p256-sha256-aes256gcm.json` olarak durur
ve bağımsız tek dış sabittir (RFC 9180 Ek A.3'ün AEAD'ı AES-128-GCM'dir). Dosyaların tam listesi ve alanları
VESTIYER.md §12'dedir; `turne-kripto.json` ayrıca imza tuzaklarını (ham r‖s, kanonik olmayan DER, r = s = 0, s ≥ n)
ve emojili etiket sınırını taşır.

### 9.14 Aşama 2 bağlaması (taslak; U1'de kesinleşir)

- Taban: `https://<alan>/v1/`. Gövdeler §9.9'daki çerçevelerin `type`'sız hâli; zarf bayt bayt aynı.
- Giriş: `POST /v1/oturum/kod {eposta}` → e-posta; `POST /v1/oturum/dogrula {eposta, kod, kart, kart_imza}` →
  `{hesap_id, jeton}` (taşıyıcı jeton, 30 gün **[Ö]**).
- Her istekte: `Authorization: Bearer <jeton>`, `X-Bag-Id`, `X-Bag-Zaman` (ms), `X-Bag-Imza`: bağ imza anahtarıyla
  `eren-vestiyer-http-v1\n<YÖNTEM>\n<yol>\n<zaman>\n<hex(SHA-256(gövde))>` imzası. Sunucu ±5 dk dışını ve yinelenen
  imzayı reddeder (çalınan jeton tek başına iş görmez).
- Uçlar: `POST /v1/koy`, `POST /v1/al`, `POST /v1/geri_al`, `GET /v1/cihazlar` (hesaptaki kartlar: yalnız yönlendirme),
  `DELETE /v1/cihazlar/<bag_id>`, `DELETE /v1/hesap`.
- `haber`'in karşılığı yoktur; isteğe bağlı sessiz bildirim U9.
- QR'da `pc` yerine `hesap` (hesap kimliği); iki cihaz aynı hesapta olmalı.

## 10. Dilimler

Alanlar: **sözleşme** (`apps/phone/protocol`, `apps/phone/docs`), **PC servisi** (`apps/phone/server`),
**Android motor** (`android/.../turne/` yeni paket, `gozlem/`, `ezber/` kancaları), **Android ekran**
(`android/.../ekran/`), **çekirdek** (`apps/ajanda/cekirdek`), **iPadOS** (`apps/ajanda/ios`), **arka uç**.
Sahip: **ajan** (kodlama ajanları) ya da **iOS** (iOS geliştiricisi).

| Dilim | Alan | Sahip | Önkoşul | Bitti tanımı | İlk ölçüm adımı |
|---|---|---|---|---|---|
| **T0 Ölçümler** | iPadOS | iOS | Yok | (a) CryptoKit HPKE takımı iOS 17 cihazda kapatıp açıyor, RFC 9180 P-256 örnekleri geçiyor; (b) gerçek iPad + Tailscale ile bugünkü ajanda eşleşmesi uçtan uca; (c) telefon ve iPad aynı PC'ye aynı anda bağlı, canlı `kayit` iki yönde; iPad'de bitirilen işin telefonda Kulis'e hangi anla girdiği (§2.1); (d) `BGAppRefreshTask` 7 gün günlüğü (kaç kez, hangi saatlerde) | Hepsi ölçümdür; sonuç §12'ye yazılır |
| **T1 Sözleşme** | sözleşme | ajan | Yok | `apps/phone/docs/VESTIYER.md` (§9'un normatif hâli); `protocol/src/turne.ts`, `vestiyer.ts` (şemalar, imza metinleri, sınırlar); TS'de başvuru kriptosu (Node `crypto`: ECDH, HKDF, AES-GCM, ECDSA) ve RFC 9180 örnekleriyle sınanmış HPKE; §9.13'ün altı vektör dosyası; görünüm şemalarının yasak alan taşıyamadığını sabitleyen şema testi (§7.4 f) | AES-256-GCM'li resmi HPKE örneği var mı |
| **T2 PC vestiyeri** | PC servisi | ajan | T1 | `/vestiyer` yolu, kimlik, eşleme, depo (`eren.db` dışı), sınırlar, 30 gün temizliği, `--kaldir`'da silme, `haber`; bağımlılık testi ve açık metin tarama testi (§7.4 g, h); sahte istemcilerle uçtan uca | — |
| **T3 Android bağ çekirdeği** | Android motor | ajan | T1 | Bağ kimliği (API 31+ Keystore ECDH; altında Keystore AES ile sarılmış yazılım anahtarı, `noBackup`) **[Ö]**; kart, HPKE (JCA), zarf, vestiyer istemcisi, kalıcı giden kuyruk, tanıtan denetimleri; T1 vektörleri geçiyor | Keystore'da ECDH (`PURPOSE_AGREE_KEY`) hedef cihazda çalışıyor mu |
| **T4 Android görünüm üretici** | Android motor | ajan | T3 | Dört şema `KulisOzeti`, `GunGorunumu`, `HaftaGorunumu`, `EzberDurumu`'ndan; gövde özetiyle değişim algısı; saatlik iş, gün kapanışı, silme yayılımı (§4.5); üretilen her gövde T1 şemasından geçiyor; yasak alan testi | Gerçek bir günün gövde boyu (hedef < 64 KiB) |
| **T5 Android ekran** | Android ekran | ajan (Kol U) | T3 | "Bağlı cihazlar" (§8.5), QR ekranı, güvenlik kodu, "Neler gider", çıkarma; Kulis kaynaklarında yeni grup ve §7.1 cümleleri | QR kodlayıcı seçimi (`zxing-core` boyutu) |
| **T6 iPadOS bağ** | iPadOS | iOS | T1 (vektörler), T0a | T6a (§9.0): ağsız kitaplık ve vektörler. T6b: `/vestiyer` istemcisi (önce `vestiyer-mesaj.json`, sonra T2'ye karşı), kuyruk, imleç, durum makinesi, yerel görünüm deposu. T6c: QR okuma ve tanışma akışı (§8.1) | — |
| **T7 iPadOS ekranlar** | iPadOS | iOS | T6b (ekran işi T1'in `turne-gorunum.json` örnekleriyle önce başlar) | §8.1-§8.4; Kulis ve Ezber salt okunur, iki yön, açık ve koyu; bilinmeyen şema ve bozuk bölüm durumları | — |
| **T8 Ajanda boşlukları** | iPadOS, çekirdek, sözleşme | iOS (a), ajan (b, c) | Yok | (a) iPad'de hatırlatma anahtarı, `/gozlem` açmama, `etiket`; (b) çekirdeğe `eslesme_pc_anahtari()` (salt okunur köprü yöntemi); (c) `AJANDA.md`'ye G1'in v4 notu, sürüm artışı yok | (b) T6b'nin önkoşulu |
| **T9 Uçtan uca** | hepsi | ajan + iOS | T2, T4, T5, T6, T7 | Gerçek telefon, gerçek iPad, PC: tanışma, görünüm, silme, "Kulis geçmişini sil", bağı kaldırma, PC kapalı ve açık; PC diskinde işaret metni taraması (§7.4 g); bir hafta gerçek kullanım ve bayatlık ölçümü | — |
| **T10 Belge düzeltmeleri** | belgeler | şef | T9'dan önce | §13'teki her madde işlendi | — |
| **U0 Kararlar ve doğrulama** | — | kullanıcı + şef | §11 soru 5-8, 12 | Arka uç hesabı, alan adı, e-posta sağlayıcısı, ücret; App Store ve Play kuralları ile sağlayıcı sınırları birincil kaynaktan yeniden okunmuş | Bütün [D?] mağaza ve sağlayıcı maddeleri |
| **U1 Sözleşme v2** | sözleşme | ajan | T1, U0 | HTTPS bağlaması (§9.14), hesap uçları, `cihaz_tanit`, `cihaz_cikar`, `ajanda_esitle`, `ajanda_yanit`, `golge*` içerikleri; vektörler | — |
| **U2 Arka uç** | arka uç | ajan | U1 | Şema, yetki, uçlar, kotalar (§5.11), web silme sayfası, izleme; yük denemesi | Sağlayıcının duraklatma ve e-posta sınırları |
| **U3 Android üyelik** | Android motor, ekran | ajan | U1, T3 | Giriş, HTTPS istemcisi, cihaz listesi ve güven zinciri, hesap silme | — |
| **U4 iPadOS üyelik** | iPadOS | iOS | U1, T6 | Aynısı iPad'de | — |
| **U5 Ajanda aktarıcıdan (PC yazar)** | PC servisi, çekirdek, iPadOS | ajan; iOS taşımayı bağlar | U1, U2 | PC hesaba bağ kimliğiyle katılır (kartını eşleşme anahtarı imzalar); bağ → `device_id` eşlemesiyle tekrarsızlık (§5.8); çekirdeğe posta eşitlemesi yüzü; iki yoldan gelen aynı işlem bir kez uygulanıyor (test) | — |
| **U6 PC'siz yazar (telefon)** | çekirdek, Android motor | ajan | U5 | Telefon yabancı cihaz işlemlerini tekrarsız uygular, telafi üretir; kayıp telefonda iPad'den tohumlama (§5.4) | `motor/yerel.rs`'nin bunun ne kadarını taşıdığı |
| **U7 Gölge kuyruk** | çekirdek | ajan | U5 | §5.7; "PC onayı bekliyor" işareti | — |
| **U8 Kurtarma anahtarı ve şifreli ajanda yedeği** | hepsi | ajan + iOS | U3, U4; §11 soru 8 | Kurtarma anahtarı bir "kurtarma cihazı" bağ kimliği türetir; yedek ona da şifrelenir | — |
| **U9 Sessiz bildirim** | arka uç, iki platform | ajan + iOS | U2; §11 soru 9 | APNs ve FCM; kısma ölçüldü | Ücretli Apple geliştirici hesabı |

- **Hemen ve paralel başlayabilenler:** T0, T1, T8. T1 bitince T2, T3 ve T6a paralel; T7'nin ekran işi T1'in örnek
  görünümleriyle; T4 ve T5 T3'ten sonra (ikisi paralel). U* T9'dan ve U0'dan sonra; U3 ve U4 paralel.
- **Ortak dosyalar** (yol haritası §7.3 düzeninde, şefle sıraya girer):
  - `apps/phone/server/src/gateway.ts` (yol dağıtımı), `ana.ts` (bağlama), `eslestir.ts` (`--kaldir`'da vestiyer
    silme), `sozlesme.ts`; `apps/phone/protocol/src/index.ts`, `sinirlar.ts` (T1, T2).
  - `apps/ajanda/cekirdek/src/kopru/mod.rs`, `kopru/tipler.rs`: yalnız ekleme (T8b; sonra U5, U6).
  - `apps/ajanda/android/app/build.gradle.kts` ve sürüm kataloğu (`zxing-core`; sahibi Kol U), `tasarim/LISANSLAR.md`
    (T5).
  - `gozlem/GozlemMotoru.kt` ve saatlik iş (yayın kancası), `ezber/EzberMotoru.kt` (T4); `res/xml/
    kulis_veri_kurallari.xml` (bağ kimliği ve kuyruk dosyaları yedek dışı, T3).
  - `apps/ajanda/ios/project.yml` (iOS geliştiricisinin; arka plan görevi aynı kimlikle paylaşılır).

## 11. Kullanıcının karar vermesi gerekenler

| # | Soru | Öneri (varsayılan) |
|---|---|---|
| 1 | iPad'e Kulis ne ayrıntıyla gitsin? | Halka tür düzeyinde; uygulama adları yalnız günün toplamında; medya kanal ya da sanatçı düzeyinde, tek tek video ve parça adı yok |
| 2 | Ezber'in adlı maddeleri (yer, konuşma, arama sözcüğü) iPad'e gitsin mi? | Gitsin (kendi cihazın, şifreli); telefonda "Neler gider"den tür tür kapatılabilir |
| 3 | Hatırlatma iki cihazda da çalsın mı? | İkisi de çalar; iPad'de "Bu cihazda hatırlatma çalmasın" anahtarı |
| 4 | iOS geliştiricisi bugünkü iOS kabuğu ve Rust çekirdeği üstünden mi sürdürsün? | Evet: ajanda motoru çekirdekte, Swift'te yeniden yazmak iki kural kümesi doğurur. Turne'nin kriptosu ve ekranları Swift'te |
| 5 | Üyelikte giriş nasıl olsun? | E-posta + tek kullanımlık kod. Alternatif: e-postasız cihaz grubu (kişisel veri yok, web'den silme ve kötüye kullanım sınırı zor). Her ikisinde de veriye erişim yalnız cihaz onayıyla |
| 6 | Arka uç hangisi, kim işletir, kim öder? | Supabase, sözleşme arka uçtan bağımsız; yayından önce duraklatmayan ücretli plan (fiyatı U0'da doğrulanır) |
| 7 | PC'li hesapta ajanda yazarı kim? | PC (asistan bugünkü gibi yazar); PC kapalıyken gölge kuyrukla görünürlük. Alternatif: yazar telefon, PC istemci |
| 8 | Kurtarma anahtarı ve sunucuda şifreli ajanda yedeği olsun mu? | Olsun ama isteğe bağlı ve U8'de; o zamana dek yedek dışa aktarma dosyası |
| 9 | Sessiz bildirim (push) olsun mu? | İlk sürümde yok: açılışta ve arka plan yenilemesinde eşitleme yeter; ücretli Apple hesabı ve Google bağımlılığı ister |
| 10 | iPad'de Ekran Süresi eşik olayları (§2.1) denensin mi? | Hayır: uygulama adını bile bilemiyor, Apple onayı ister, Kulis'e anlamlı bir şey taşımaz |
| 11 | iPad'den Ezber işaretlenebilsin mi (doğru, yanlış, unut)? | İlk sürümde hayır, salt okunur; sonra telefona komut zarfıyla eklenebilir |
| 12 | Aşama 2 App Store yayını ve ücretli Apple geliştirici hesabı gerektirir; ne zaman? | Aşama 1 yan yüklemeyle sürer; hesap U0'da, aşama 2 başlamadan |

## 12. Riskler ve ilk adımda ölçülecekler

| Risk ya da [D?] | Nasıl ölçülür | Kötü çıkarsa |
|---|---|---|
| CryptoKit HPKE takımı iOS 17'de yok ya da farklı | T0a | Aynı takım CryptoKit'in ECDH, HKDF ve AES-GCM'iyle elle (Android'deki gibi) |
| Android'in elle yazılan HPKE'si yanlış | T1'in RFC örnekleri ve T0a çapraz denetimi | Vektörler geçmeden T3 birleşmez |
| `BGAppRefreshTask` seyrek ya da hiç | T0d | Metinler zaten "açınca" der; push (U9) değerlendirilir |
| Gerçek iPad'de Tailscale ve `ws://` (gerçek cihazda hiç denenmedi) | T0b | Bütün aşama 1 buna dayanır; çözülemezse aşama 2 öne alınır |
| iPad'de bitirilen işin Kulis'te bitiş anı | T0c | Kulis o işi "saati bilinmiyor" sayar (§2.1) |
| Görünüm gövdesi büyük | T4 ilk adımı | Halka dilimleri birleştirilir; sınır aşılmaz |
| Yan yüklemenin 7 günlük imza süresi | Kullanım | iPad birkaç gün geri kalır; veri kaybı yok **[D?]** |
| Saat farkı (iPad ile telefon) | `olusma_ms` denetimi ±1 gün; sıralama `sira`'yla | Saate dayanan karar yok |
| PC vestiyer deposunun büyümesi | T2 sınırları; T9'da bir haftalık boy | Kota ve 30 gün |
| Uçtan uca şifreli verinin mağaza beyanı | U0 | Muhafazakâr beyan (§7.4 i) |
| Supabase duraklatma, e-posta teslimi | U0, U2 | Ücretli plan; başka SMTP |
| Güven zincirinde ele geçmiş cihaz | Tasarım sınırı | "Kim ekledi" görünür; çıkarma |

## 13. Eski belgelere düşülecek düzeltmeler

1. `KULIS-KAYNAKLAR.md` §1 karar 1, §3.1, §3.2, §3.4: §7.1-§7.4'e göre; "Tek yön" kararının yanına "bağlı cihazlara
   görünüm, uçtan uca şifreli (`TURNE.md`)".
2. `EZBER.md` §1 tablo ("Ezber motoru" satırı), §6.1 (Ezber sayfası başı), §6.2, §6.3 (#5'teki "yol haritası §3.3
   korunur" notu aşama 2 için artık doğru değil).
3. `KULIS.md` §5.11 ve §15 "Gizlilik metni": yeni grup "Bağlı cihazların".
4. `YOL-HARITASI.md` §2 (2026-11-30 ve 2026-12-03 kararları satır olarak; 2026-11-25 "yalnız Android" kararının iOS
   kabuğuyla aşıldığı notu), §3.3 "Güvenlik sınırı" (aşama 2 istisnası), §5 madde 5 (gizlilik politikası ve Veri
   güvenliği), §7.3 (yeni ortak dosyalar).
5. `apps/phone/docs/AJANDA.md` "Kapsam ve eşleştirme": ajanda cihazı `/vestiyer`'i de açar; "Sonraya bırakılanlar":
   `platform: "ios"` v4'te (G1); geçmiş girdisine cihaz etiketi (M1).
6. `apps/phone/docs/GOZLEM.md` "Birden çok ajanda cihazı": "iPad bu yolu açmaz" ve G6'nın servis sertleştirmesi açık
   iş olarak.
7. `apps/ajanda/ios/README.md` "Yok (bilerek)": Kulis ve Ezber salt okunur gelir, toplama yine yok.
8. `apps/phone/docs/` altında yeni `VESTIYER.md` (T1) ve `SERVIS.md`'ye vestiyer deposu ve silme komutu.

## 14. Kaynaklar

Platform olguları 2026-12-03 araştırmasından (birincil kaynak):

- DeviceActivityReport kum havuzu: https://developer.apple.com/documentation/deviceactivity/deviceactivityreport
- Apple DTS, rapor uzantısının bilinçli sınırı ve App Group yazımı: https://developer.apple.com/forums/thread/817516 ,
  https://developer.apple.com/forums/thread/834794
- Arka plan stratejileri: https://developer.apple.com/documentation/backgroundtasks/choosing-background-strategies-for-your-app
- Arka plan güncellemesi (sessiz bildirim): https://developer.apple.com/documentation/usernotifications/pushing-background-updates-to-your-app
- HPKE: RFC 9180, https://www.rfc-editor.org/rfc/rfc9180
- Supabase ve Firebase ücretsiz plan sınırları, App Store 5.1.1(v) ve 4.8, App Store gizlilik etiketi, Google Play hesap
  silme ve Veri güvenliği: aynı günün araştırma özetinden aktarıldı; adresleri bu belgeye geçmedi, U0'da birincil
  kaynaktan yeniden okunur **[D?]**.
