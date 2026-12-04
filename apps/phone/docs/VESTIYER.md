# Turne ve vestiyer (`/vestiyer`): sözleşme, aşama 1

Telefon (Android) hesapladığı salt okunur sayfaları (Kulis günleri, haftası, genel bölümü; Ezber sayfası) bağlı
ekranlı cihaza (iPad) **uçtan uca şifreli** yollar. Kullanıcının PC'si yalnız kör bir posta kutusudur (vestiyer):
zarfları saklar ve verir, açamaz. Bu belge iPad'i (ve Android'i) başka hiçbir dosya okumadan yazmaya yeter.

**Normatiftir.** Tasarım ve gerekçe `apps/ajanda/tasarim/TURNE.md` §4 ve §9'dadır; ikisi ayrışırsa bu belge ve
vektörler geçerlidir (ayrıştığı yerler sonda, "TURNE.md §9'a göre değişiklikler"). Şemalar (TypeScript, yalnız
başvuru): `apps/phone/protocol/src/turne.ts`, `turne-gorunum.ts`, `vestiyer.ts`. Vektörler:
`apps/phone/protocol/vektorler/turne-*.json`, `vestiyer-mesaj.json`.

## 0. Nereden başlanır

Önerilen sıra (her adım bir vektör dosyasıyla biter; ağ gerekmez):

1. **Kodlama yardımcıları:** katı base64, küçük harf hex, nokta denetimi. `turne-kripto.json` → `base64`, `noktalar`.
   Ham JSON metni denetimi (§1: sayı yazımı, eşsiz vekil, derinlik, yinelenen anahtar); platformun ayrıştırıcısı bunları
   yapmaz, her JSON metni ondan önce bundan geçer.
2. **HPKE:** önce `vektorler/kaynak/cfrg-hpke-p256-sha256-aes256gcm.json` (CFRG'nin resmi vektörü, bu takımın tam
   karşılığı), sonra `turne-kripto.json` → `hpke` ve `hpke_acilmaz`. İki dosya aynı alan adlarını ve hex kodlamasını
   kullanır; aynı sınama kodu ikisini de okur.
   - **Swift (CryptoKit):** geçici anahtar dışarıdan verilemez; `hpke` örneklerinde yalnız **açma** sınanır
     (`skRm`, `enc`, `info`, `aad`, `ct` → `pt`); ayrıca kendi kapattığını açma.
   - **Kotlin (elle):** `skEm` verilerek **kapatma** da sınanır ve her ara değer (`dh`, `kem_context`, `eae_prk`,
     `shared_secret`, `psk_id_hash`, `info_hash`, `key_schedule_context`, `secret`, `key`, `base_nonce`,
     `exporter_secret`) tek tek karşılaştırılır.
3. **İmza ve kart:** `imzalar`, `imza_metinleri`, `kartlar`, `bag_id`, `pc`.
4. **Kanıt, güvenlik kodu, yuva:** `kanit`, `guvenlik_kodu`, `yuva`; açık metin çerçevesi: `cerceve`.
5. **Zarf açma:** `turne-zarf.json` (her hata kodu için en az bir örnek). **QR:** `turne-qr.json`.
6. **Alıcı durum makinesi:** `turne-alici.json`.
7. **Görünümler:** `turne-gorunum.json` (tam örnekler ekran işi için de kullanılır). **Taşıma:** `vestiyer-mesaj.json`.

Vektörlerdeki bütün anahtarlar **sınama anahtarıdır** (RFC 9180 `DeriveKeyPair`, girdi
`eren-turne-test-anahtari-v1/<etiket>`); gerçek bir cihazda kullanılmaz.

## 1. Kodlama kuralları

- JSON UTF-8'dir; JSON metninde BOM yoktur. `*_ms` alanları Unix epoch milisaniyesidir. Her alanın aralığı kendi
  satırındadır; belirtilmemişse 0 ≤ x ≤ 2^53−1 (eksi değer alan tek alan görünümdeki `fark_dk`'dir, §9).
- **JSON metni kuralları.** Turne'nin her JSON metni (QR, zarf, içerik `J`, `/vestiyer` çerçevesi) ayrıştırıcıya
  bırakılmadan **ham metin üstünde** şunlara uyar; uymayan metin bütünüyle geçersizdir, bilinmeyen (yok sayılan) alanlar
  ve hoşgörülü gövdeler dahil:
  1. RFC 8259 dilbilgisi, tek değer; boşluk yalnız ` `, `\t`, `\n`, `\r` ve belirteçler arasında serbesttir (üretici
     yazmaz, alıcı kabul eder; QR da dahil).
  2. Her sayı `-?(0|[1-9][0-9]*)` biçimindedir: kesir (`1.0`), üs (`1e0`, `1E3`) ve `-0` yazılmaz; mutlak değer
     ≤ 2^53−1 (9007199254740991). Değer tam sayı olsa da başka yazım geçersizdir (`JSON.parse` ve Swift
     `JSONSerialization` `1.0`'ı 1 yapar; buna güvenilmez).
  3. Her metin (nesne anahtarları dahil) kaçışlar çözüldükten sonra iyi biçimli UTF-16'dır: eşsiz vekil yoktur. `"\ud800"`,
     `"\udc00"`, ters sıralı `"\ude00\ud83d"` geçersizdir; `"😀"` (çift) geçerlidir. (Eşsiz vekil taşıyan bir
     görünüm alıcıda saklanamaz ve kutuyu tıkayabilirdi.)
  4. En çok **32** iç içe kap (nesne ya da dizi; en dıştaki 1). Şemaların gerektirdiği en çok 6'dır (içerikte görünüm
     gövdesi), `/vestiyer`'de `kutu` çerçevesi 4 (kutu → `zarflar` → öge → `zarf`) artı zarfın içi; kalan pay yeni
     görünüm şemaları içindir. Ayrıştırıcının özyinelemesi bununla sınırlı kalır.
  5. Bir nesnede **aynı adlı iki üye yoktur**; adlar kaçışlar çözüldükten sonra karşılaştırılır (`"v"` ile `"v"`
     aynıdır). Alıcı her zaman reddeder; "sonuncuyu al" ya da "ilkini al" geçersiz davranıştır.

  Sonuç: zarf → `yapi_bozuk` (§6.7 adım 1, sürüm denetiminden önce: `"v":1.0` `surum_desteklenmiyor` değil `yapi_bozuk`);
  içerik `J` → `icerik_gecersiz` (adım 11); QR → `qr_tanimsiz` (§5 adım 1; kartın içindeki ihlal de, `kart_gecersiz`
  değil); `/vestiyer` çerçevesi → `gecersiz_mesaj` (§10). Başvuru: `turneJsonDenetle` (`protocol/src/turne.ts`). Vektör:
  `turne-zarf.json` ("kesir yazımıyla", "üs yazımıyla", "v 1.0", "yinelenen anahtar", "içerik: …" örnekleri, "boşluklu,
  çok satırlı zarf açılır"), `turne-qr.json`, `vestiyer-mesaj.json` (aynı adlı örnekler).
- İkili alanlar **standart base64, dolgulu ve kanonik**dir (RFC 4648 §4): yalnız `A-Z a-z 0-9 + /`, sonda en çok iki
  `=`, boşluk ve satır sonu yok, kullanılmayan son bitler sıfır. Kural: çözülüp yeniden kodlanınca aynı metin
  çıkmalı; çıkmıyorsa alan geçersizdir. (Swift'in `Data(base64Encoded:)`'ı ve Java'nın `Base64.getDecoder()`'ı bunu
  denetlemez; yeniden kodlayıp karşılaştırın.)
- Hex küçük harftir. `bag_id`, `zarf_id`, `pc`, `yuva`: 32 hex. `tid`, `kutu_id`: 16 hex.
- **Metin** alanı: sınır UTF-16 birimidir (Swift `s.utf16.count`, **`s.count` değil**: o grafem sayar; Kotlin
  `s.length`); denetim karakteri (U+0000-U+001F, U+007F-U+009F) ve eşsiz vekil içermez (satır sonu da yasaktır).
  Unicode normalleştirmesi **yapılmaz**: değer çözüldüğü gibi kullanılır, imzalanır ve gösterilir (`ç` ile `ç`
  aynı değerdir; NFC ile NFD farklı değerdir). Vektör: `kartlar` → 20 ve 21 emojili etiket. `kod` = `^[a-z_]{1,32}$`. `tarih` = takvimde var olan `YYYY-MM-DD`. `saat` = `HH:MM`
  (00:00-23:59).
- **Katı** nesne: bilinmeyen alan → geçersiz. Kart, QR, zarf ve `/vestiyer` çerçeveleri katıdır. **Hoşgörülü** nesne:
  bilinen alanlar türüne ve sınırına uymalı, bilinmeyen alan yok sayılır. İçerik ve görünüm gövdeleri hoşgörülüdür
  (telefon iPad uygulamasından hızlı güncellenir).
- **İmzalı ve özetlenen metinler** satırların tek `\n` (0x0A) ile birleşimidir, sonda satır sonu yoktur; kullanılan
  bayt dizisi metnin UTF-8'idir. Satırlar **çözülmüş değerlerden** kurulur, ham JSON baytlarından değil: tam sayı en
  kısa ondalık yazımıyla (`1796295600000`), base64 alanı zarftaki metniyle. Hiçbir alan `\n` içeremez (şema), bu
  yüzden birleşim tek anlamlıdır. Her metin kendine özgü bir önek satırıyla başlar; bir bağlamın imzası ötekinde
  geçmez.
- İmza: **ECDSA P-256 + SHA-256, kesin DER** (X.690 DER: `SEQUENCE { INTEGER r, INTEGER s }`, kısa biçimli boylar, en
  kısa tam sayılar, sonda fazla bayt yok; 8-72 bayt), base64; 1 ≤ r, s ≤ n−1. Şema (zarf adım 3) yalnız boyu ve ilk
  baytın `0x30` olduğunu denetler; DER'in kesinliği ve aralık imza doğrulamasının parçasıdır (`imza_gecersiz`).
  **Ham r‖s (64 bayt) geçersizdir**: CryptoKit'te `derRepresentation` kullanın, `rawRepresentation` değil. Alıcı
  yüksek ve düşük S'yi kabul eder; imza değerine göre hiçbir karar verilmez (tekrar denetimi `zarf_id` ve `sira`
  iledir), bu yüzden S'nin iki hâli zararsızdır. CryptoKit: `P256.Signing.ECDSASignature(derRepresentation:)`,
  `isValidSignature(_:for:)` (SHA-256'yı kendisi alır). Java: `Signature.getInstance("SHA256withECDSA")` (Android'de
  Conscrypt, kesin DER). Vektör: `imzalar` (iki S hâli; ham r‖s, kanonik olmayan DER, uzun boy, fazla bayt,
  r = s = 0 [CVE-2022-21449], s ≥ n reddedilir), `turne-zarf.json` → "imza DER'i kanonik değil".
- Elle kodlanan sayılar sabit boydadır: nokta koordinatları ve `dh` 32 bayt, baştaki `0x00` korunur (Kotlin
  `BigInteger.toByteArray()` işaret baytı ekler ya da baştaki sıfırı atar). Vektör: `hpke` → "enc'in X'i 0x00 ile
  başlıyor", "dh 0x00 ile başlıyor".

## 2. Anahtarlar ve bağ kimliği

Her cihazın Turne için **iki** uzun ömürlü anahtarı vardır; ayrıca PC eşleşmesinin bugünkü anahtarı sürer:

| Anahtar | Tür | Ne yapar | Ne yapmaz |
|---|---|---|---|
| PC eşleşme anahtarı (bugünkü) | P-256 imza | `/vestiyer` kimlik metnini imzalar (§10) | Turne zarfına ve kartına dokunmaz |
| **Bağ imza anahtarı** | P-256 imza (CryptoKit `P256.Signing`) | Kartı, zarfı ve vestiyer bağ metnini imzalar | Anahtar anlaşması |
| **Kutu anahtarı** | P-256 anahtar anlaşması (CryptoKit `P256.KeyAgreement`) | HPKE alıcı anahtarı: kendisine gelen zarfları açar | İmza |

- **Bir anahtar iki işte kullanılmaz.** İki platformun belgeleri de bir donanım anahtarının hem imza hem ECDH
  yapabileceğini garanti etmez; CryptoKit iki işi ayrı tiplerle ayırır.
- **Bağlama:** `bag_id` = `hex(SHA-256(imza açığının SPKI DER'i))`'nin ilk 32 karakteri. Kart (§3) imza anahtarıyla
  imzalanır ve kutu açığını içerir: kutu anahtarı kimliğe yalnız kartın imzasıyla bağlıdır. Kart doğrulanmadan kutu
  açığına şifrelenmez.
- **İmza açığının biçimi tektir:** 91 bayt = sabit önek
  `3059301306072a8648ce3d020106082a8648ce3d030107034200` (26 bayt) ‖ `0x04` ‖ X (32) ‖ Y (32). CryptoKit
  `P256.Signing.PublicKey.derRepresentation` ve Java `ECPublicKey.getEncoded()` bunu üretir. Başka bir DER biçimi
  (sıkıştırılmış nokta, açık eğri parametreleri) geçersizdir; böylece bir anahtarın tek `bag_id`'si olur.
- **Kutu açığı** ve zarfın `enc`'i: 65 bayt, `0x04` ‖ X ‖ Y (SEC1 sıkıştırılmamış; CryptoKit `x963Representation`).
  Nokta eğri üstünde olmalıdır (§6'da `cozulemedi`, kartta `kart_gecersiz`).
- **Saklama:** iki anahtar ve gönderen sayacı (`sira`) birlikte bir birimdir. iPad'de anahtarlıkta
  `kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, iCloud'a eşitlenmez; Secure Enclave anahtarı kullanılabilir
  (CryptoKit HPKE alıcısı Secure Enclave anahtar anlaşması anahtarını kabul eder, iOS 17). Android'de Keystore
  (API 31+ için `PURPOSE_AGREE_KEY`), altında Keystore AES ile sarılmış yazılım anahtarı; `noBackup`.
- **Alıcı, gönderenin anahtar korumasına dair hiçbir şey varsayamaz.** Kart bunu söylemez; donanım anahtarı,
  sarılmış yazılım anahtarı ya da düz dosya aynı kartı üretir.
- **Sayaç (`sira`):** kalıcı tam sayı; ilk içerik 1, her gönderilen içerikte (her alıcıya ayrı içerik sayılır) bir
  artar, hiç geri gitmez. Alıcılar eski sırayı atar (§8). **Sayaç kaybolursa kimlik yeniden üretilmelidir**
  (yeni `bag_id`, yeniden tanışma). iOS'ta anahtarlık öğeleri uygulama silinince kalabilir: uygulama verisi yokken
  anahtarlıkta eski bağ kimliği bulunursa silinir ve yenisi üretilir.
- **Yuva tuzu:** 32 rastgele bayt, kimlikle birlikte saklanır, hiç paylaşılmaz (§6.6).
- **Yedek:** Turne'nin bütün durumu (anahtar başvuruları, `sira`, yuva tuzu, güvenilen kartlar, gönderen başına durum,
  işlenmiş `zarf_id`'ler, güvenlik kodu girdileri, vestiyer imleci, görünümler, giden kuyruk) **yedeğe girmez** (iOS `isExcludedFromBackup`,
  Android `noBackupFilesDir`). Anahtarlık öğesi aynı cihaza geri yüklenen şifreli yedekten dönebilir; o zaman uygulama
  verisi yoktur ve yukarıdaki kural kimliği yeniden üretir. Böylece eski bir sayaç ya da eski bir alıcı durumu eski
  anahtarla hiç buluşmaz (sayaç geri giderse cihazın yeni içerikleri karşıda "eski" sayılır, `ayrilma` dahil).
- **Ömür:** uygulama silinene ya da kullanıcı "Bağ kimliğini sıfırla" diyene dek. PC eşleşmesini kaldırmak silmez;
  yedekten geri yüklenen cihaz yeniden tanışır (istenen davranış). Karşı taraf eski kimliği kendiliğinden unutmaz:
  bağlı cihazlar listesinde kalır, kullanıcı kaldırır.

## 3. Kart

JSON nesnesi, katı:

| Alan | Tür ve sınır |
|---|---|
| `v` | `1` |
| `bag_id` | 32 hex; imza açığından türer |
| `platform` | `"android"`, `"ios"`, `"pc"` (`pc` aşama 2 içindir) |
| `imza_acik` | base64, tam 91 bayt (§2) |
| `kutu_acik` | base64, 65 bayt, `0x04` ile başlar, eğri üstünde |
| `olusma_ms` | ms |
| `etiket` | isteğe bağlı metin, 1-40; **imzalıdır**, ama sahibinin seçtiği addır: yalnız gösterilir, ona göre karar verilmez |
| `imza` | DER imza (§1), bağ imza anahtarıyla aşağıdaki metnin |

```
eren-turne-kart-v1
<bag_id>
<platform>
<imza_acik>
<kutu_acik>
<olusma_ms>
<etiket; yoksa boş satır>
```

Kart geçerlidir ancak ve ancak: katı şema ve sınırlar; `imza_acik` §2'deki biçimde; `bag_id` ondan türüyor; iki nokta
eğri üstünde; imza bu metinle `imza_acik` altında tutuyor. Biri tutmazsa: `kart_gecersiz`. Vektör: `turne-kripto.json`
→ `kartlar` (her alan tek tek bozulmuş).

## 4. Güvenlik kodu

`s = SHA-256(UTF-8("eren-turne-sas-v1\n" + tanitan_bag_id + "\n" + katilan_bag_id + "\n" + tid + "\n" + n))`; `n`
tanıtanın `tanisma_tamam`'da yolladığı 16 rastgele baytın base64 metnidir (§5). Roller sabittir (önce tanıtan; ters
sıra başka kod verir). Kod = `s`'in ilk 4 baytının büyük sonlu işaretsiz değeri mod 100 000 000, 8 haneye soldan
sıfırla; "1234 5678" biçiminde gösterilir. İki cihaz aynı kodu gösterir. Vektör: `guvenlik_kodu`.

**Saklanır, sonradan yeniden gösterilir.** Bağ kurulunca (katılanda `tanisma_tamam` uygulanınca, tanıtanda
`tanisma_tamam` yollanınca) iki cihaz da o bağ için kodun girdilerini tutar: rolü (tanıtan ya da katılan), `tid`'i ve
`n`'yi (karşının `bag_id`'si zaten bağdadır). Bunlar Turne durumunun parçasıdır ve onun gibi **yedeğe girmez** (§2);
gizli değildir (`n` zarfın içinde, `tid` QR'da gider), kodu yeniden hesaplamaya yeter. Bağlı cihaz menüsündeki
"Güvenlik kodu" kodu bu girdilerden yeniden hesaplar; iki ekranda aynı olmalıdır. Yeniden tanışma (§8) girdileri yenisiyle
değiştirir; bağ silinince silinir. Yalnız girdiler değil kodun kendisi de saklanabilir (aynı sonucu verir).

Neden `n`: kod yalnız iki `bag_id`'den çıksaydı, iki kimliği önceden bilen biri (ör. PC; kartlar ona görünür)
kendi kimliğini 10^8 denemede kodu tutturacak biçimde üretebilir ve kod karşılaştırması onu yakalamazdı. `n`'yi tanıtan
katılanın kartını gördükten **sonra** seçer; katılan kendi kimliğini `n`'ye göre seçemez.

## 5. Tanışma (QR)

Roller: **tanıtan** QR'ı gösterir (aşama 1'de telefon), **katılan** okur (iPad).

QR içeriği: tek satırlık UTF-8 JSON, en çok 1 200 bayt, QR bayt kipinde. Katı:

| Alan | Tür |
|---|---|
| `t` | `"eren-turne"` |
| `v` | `1` |
| `tid` | 16 hex (8 rastgele bayt): tanışma kimliği |
| `sir` | base64, tam 16 rastgele bayt |
| `son` | ms: geçerlilik sonu = oluşturma + 10 dk |
| `pc` | tanıtanın PC parmak izi = `hex(SHA-256(PC'nin eşleşmedeki SPKI DER'i))`'nin ilk 32 karakteri |
| `kart` | tanıtanın kartı |

**Katılan, bu sırayla** (ilk tutmayan kodu verir; `turne-qr.json`):

| # | Denetim | Kod | Ekranda |
|---|---|---|---|
| 1 | Boy ≤ 1 200 bayt (UTF-8), JSON nesnesi, `t` = `"eren-turne"` | `qr_tanimsiz` | "Bu bir Ajanda bağlama kodu değil." |
| 2 | `v` sayı ve 1 değil | `qr_surum` | "Bu kodu okumak için uygulamayı güncelle." |
| 3 | `kart` var; kart dışındaki alanlar katı şemaya uyuyor | `qr_tanimsiz` | "Bu bir Ajanda bağlama kodu değil." |
| 4 | `son` < şimdi − 5 dk | `qr_suresi_doldu` | "Bu kodun süresi doldu; telefonda yenisini aç." |
| 5 | `son` > şimdi + 15 dk | `qr_saat_uyusmuyor` | "Telefonun ve iPad'in saati uyuşmuyor." |
| 6 | `pc` kendi PC parmak izine eşit değil | `qr_baska_pc` | "Telefon başka bir PC'ye bağlı. İkisi aynı PC'ye eşleşmeli." |
| 7 | Kart geçerli değil (§3) | `kart_gecersiz` | "Bu bir Ajanda bağlama kodu değil." |
| 8 | `kart.bag_id` kendi `bag_id`'si | `kendi_karti` | "Bu kod bu cihazın kendi kodu." |

Saat sınırları dahildir: `son` = şimdi − 5 dk ve `son` = şimdi + 15 dk geçerlidir (`turne-qr.json` → "(sınır)"
örnekleri).

Hepsi geçince: kullanıcıya tanıtanın etiketini göster ("{etiket} ile bağlan?"), onaylat (kod henüz yoktur). Onay
anında 4. adım kendi saatiyle **yeniden** denetlenir (kullanıcı onay ekranında beklemiş olabilir); tutmazsa
`qr_suresi_doldu` gösterilir ve hiçbir şey yollanmaz. Onayda:

1. Tanıtanın kartını güvenilenlere **`bekliyor`** durumunda, `tid`'iyle yaz (§8).
2. `kanit` = base64(HMAC-SHA256(anahtar = `sir`'ın 16 baytı, ileti = UTF-8(`"eren-turne-tanisma-v1\n" + tid + "\n" +
   tanitan_bag_id + "\n" + katilan_bag_id`))).
3. `tanisma` içeriğini (§7) tanıtana zarfla yolla; zarf kalıcı giden kuyruğa girer.
4. `tanisma_tamam` gelince (§8) bağ kurulur, `sir` silinir; güvenlik kodunu (§4, `n` bu içerikten) göster: "Telefonda
   bu kodu onayla: 1234 5678". Telefonun onayı ilk `dizin`'in gelmesiyle anlaşılır; o zamana dek ekran "Telefonda onay
   bekleniyor" der.
5. Bekleme süresi **kendi saatiyle**, `tanisma` kuyruğa girdikten sonra 15 dakikadır (`son`'a bakılmaz: saatler 5
   dakikaya dek ayrışabilir ve QR `son`'dan sonra da okunmuş olabilir). Süre dolarsa ya da kullanıcı vazgeçerse tanıtana
   `ayrilma` yollar ve kartı güvenilenlerden çıkarır: "Telefondan yanıt gelmedi. Telefonda kod ekranı açık mıydı?"
   (Telefon bağı kurmuş ama `tanisma_tamam` kaybolmuşsa, bu `ayrilma` telefonu da temizler.)

**Tanıtan** (telefon) her QR için `tid`'i, `sir`'ı ve `son`'u bekleyen tanışma olarak tutar. Bekleyen tanışma kendi
saatiyle **şimdi ≤ `son` + 5 dk** iken **canlıdır** (sınır dahil); ekran yeni bir QR göstermiş olsa da eskisi bu süre
dolana dek canlı kalır. Süresi dolan tanışma her denetimde **hiç yokmuş gibi** ele alınır (§6.7 adım 8 ve 16); hemen
silinmesi gerekmez ama davranış silinmiş gibidir ve `sir` en geç sonraki zarf işlenirken silinir. Neden pay: katılan
QR'ı saat farkı için `son` + 5 dk'ya dek kabul eder (adım 4); tanıtan `son`'da kesseydi, saati önde bir iPad'in ya da
son anda okunan bir QR'ın `tanisma`'sı sessizce düşerdi. Güvenliğin sınırı pencere değil, kullanıcının karşılaştırdığı
güvenlik kodudur (aşağıda); pay bir QR fotoğrafının kullanılabildiği süreyi 10'dan 15 dakikaya uzatır, başka bir şey
açmaz. Kalan durum: iPad'in saati telefonunkinden gerideyse ve zarf geç varırsa telefon yine düşürür; iPad 15 dakika
sonra "Telefondan yanıt gelmedi" der (sessiz kalmaz). Vektör: `turne-zarf.json` → "tanışma son'dan 1 ms sonra…",
"tanışma son + 5 dk (sınır dahil) açılır", "tanışmanın süresi dolmuş", "süresi dolmuş tanışmanın tid'i, başka canlı
tanışma var".

`tanisma` zarfını §6.7'deki sırayla açar (kart, kartın sahibi = gönderen, zarf imzası bu kartla, `tid` canlı
tanışmalarda, `kanit`). Hepsi tutunca:

1. `tid`'i **tüketir** (ikinci `tanisma` aynı `tid`'le geçmez), katılanı `bagli` yazar (taban = içeriğin `sira`'sı, §8)
   ve **onaylanmamış** işaretler (kalıcı).
2. `n` = 16 yeni rastgele bayt; kodun girdilerini saklar (§4); `tanisma_tamam{tid, n}` yollar ve kodu gösterir: "{etiket} bağlanmak istiyor. iPad'de
   görünen kod 1234 5678 mi?" [Evet] [Hayır].
3. **Evet** → onaylı işaretler, bütün görünümleri ve bir `dizin` yollar, "{etiket} bağlandı." **Hayır** ya da 15
   dakika yanıt yok → `ayrilma` yollar, katılanın durumunu ve kartını siler.

Onaylanmamış bir katılana `tanisma_tamam` ve `ayrilma` dışında hiçbir içerik yollanmaz. Bağlıyken gelen geçerli
`tanisma` (yeniden tanışma) da aynı onaydan geçer. Tutmayan `tanisma` sessizce atılır (yalnız kodu sayılır).

Neden telefonda onay: `sir` yalnız QR'dadır, ama QR'ın fotoğrafını çeken ve vestiyere zarf koyabilen biri (aynı PC'ye
eşleşmiş bir cihaz ya da PC'nin kendisi) iPad'den önce geçerli bir `tanisma` yollayabilir. Onaysız telefon bütün
sayfaları ona yollardı. Onaylı akışta saldırgan yalnız `tanisma_tamam` alır (içinde sır yok); iPad'de kod görünmez
(telefon iPad'e yanıt vermemiştir) ya da başka kod görünür, kullanıcı "Hayır" der.

## 6. Zarf

### 6.1 Alanlar (katı)

| Alan | Tür ve sınır |
|---|---|
| `v` | `1` (sayı ve başka değer: `surum_desteklenmiyor`) |
| `gonderen` | `bag_id` |
| `alici` | `bag_id`, `gonderen`'den farklı |
| `zarf_id` | 32 hex (16 rastgele bayt) |
| `olusma_ms` | ms (gönderenin saati) |
| `enc` | base64, 65 bayt, `0x04` ile başlar (HPKE kapsüllenmiş anahtar) |
| `sifreli` | base64; çözülmüş boyu 1 040 ile 262 160 bayt arası ve (boy − 16) 1 024'ün katı |
| `imza` | DER imza (§1), gönderenin bağ imza anahtarıyla §6.5'teki metnin |

Zarf JSON'u en çok 358 400 karakterdir (en büyük `sifreli` 349 548 karakter).

### 6.2 HPKE (RFC 9180), işlev işlev

Takım: kip `mode_base` (0x00); KEM `DHKEM(P-256, HKDF-SHA256)` = 0x0010; KDF `HKDF-SHA256` = 0x0001; AEAD
`AES-256-GCM` = 0x0002. Nk = 32, Nn = 12, Nt = 16, Nsecret = 32, Nenc = Npk = 65.

- `suite_id_KEM` = `"KEM"` ‖ `0x0010` = `4b454d0010`; `suite_id_HPKE` = `"HPKE"` ‖ `0x0010` ‖ `0x0001` ‖ `0x0002` =
  `48504b45001000010002`.
- `LabeledExtract(salt, label, ikm)` = HKDF-Extract(salt, `"HPKE-v1"` ‖ suite_id ‖ label ‖ ikm). Boş `salt` = 32 sıfır
  bayt anahtarlı HMAC (HMAC'te ikisi aynıdır).
- `LabeledExpand(prk, label, info, L)` = HKDF-Expand(prk, I2OSP(L, 2) ‖ `"HPKE-v1"` ‖ suite_id ‖ label ‖ info, L).
- **Encap(pkR)** (gönderen): her zarf için **yeni** geçici anahtar çifti (skE, pkE); `dh` = ECDH(skE, pkR)'nin X
  koordinatı, 32 bayt; `enc` = pkE (65 bayt); `kem_context` = `enc` ‖ pkR (130 bayt); `eae_prk` =
  LabeledExtract("", "eae_prk", dh) [KEM]; `shared_secret` = LabeledExpand(eae_prk, "shared_secret", kem_context, 32)
  [KEM].
- **Decap(enc, skR)** (alıcı): `enc` eğri üstünde değilse dur (`cozulemedi`); `dh` = ECDH(skR, enc); gerisi aynı
  (pkR alıcının kendi kutu açığıdır).
- **KeySchedule** [HPKE]: `psk_id_hash` = LabeledExtract("", "psk_id_hash", ""); `info_hash` = LabeledExtract("",
  "info_hash", info); `key_schedule_context` = `0x00` ‖ psk_id_hash ‖ info_hash; `secret` =
  LabeledExtract(shared_secret, "secret", ""); `key` = LabeledExpand(secret, "key", ksc, 32); `base_nonce` =
  LabeledExpand(secret, "base_nonce", ksc, 12).
- **Seal/Open tek atımlık** (sıra 0): nonce = `base_nonce`; AES-256-GCM(key, nonce, aad, P) → şifreli metin ‖ 16
  baytlık etiket = `sifreli`.
- `info` = UTF-8(`"eren-turne-zarf-v1\n" + gonderen + "\n" + alici + "\n" + zarf_id + "\n" + olusma_ms`).
  **`aad` = boş bayt dizisi.** `pkR` = alıcının kartındaki `kutu_acik`.

CryptoKit (iOS 17+): `HPKE.Sender(recipientKey:ciphersuite: .P256_SHA256_AES_GCM_256, info:)`,
`sender.seal(P, authenticating: Data())`, `sender.encapsulatedKey`; açma `HPKE.Recipient(privateKey:ciphersuite:info:
encapsulatedKey:)`, `recipient.open(sifreli, authenticating: Data())`.

Android (JCA, elle): geçici anahtar `KeyPairGenerator("EC")` + `ECGenParameterSpec("secp256r1")`; ECDH
`KeyAgreement("ECDH")` (alıcıda Keystore kutu anahtarıyla); HKDF `Mac("HmacSHA256")`; AEAD
`Cipher("AES/GCM/NoPadding")` + `GCMParameterSpec(128, nonce)`. Gelen `enc` noktasının eğri üstünde olduğu açıkça
denetlenir (`turne-zarf.json` → "enc eğri dışında"). Doğruluk: önce CFRG vektörü, sonra `turne-kripto.json` → `hpke`.

Kurallar: geçici anahtar hiçbir zaman yeniden kullanılmaz; bir `zarf_id` farklı içerikle hiç yeniden kapatılmaz.
Yeniden yollama (giden kuyruk) **aynı zarfın aynı baytlarıdır**.

### 6.3 Açık metin çerçevesi `P`

`P` = `uint32_be(len(J))` ‖ `J` ‖ `0x00` × k. `J` içeriğin (§7) UTF-8 JSON'udur; k, toplamı 1 024'ün **en küçük**
katına tamamlayan sıfır sayısıdır (0 ≤ k < 1 024). Toplam en çok 262 144 bayt (J en çok 262 140). Açarken: boy
1 024'ün katı ve sınırda; `len` işaretsiz okunur; `4 + len` ≤ boy; boy tam olarak `4 + len`'in en küçük 1 024 katı;
dolgunun her baytı sıfır. Biri tutmazsa `cerceve_bozuk`. Vektör: `cerceve`.

### 6.4 Gönderen, adım adım

1. İçeriği kur (§7), `sira`'yı sayaçtan al ve sayacı kalıcı artır. `J`'yi UTF-8'e çevir, `P`'yi kur (sığmazsa içerik
   küçültülür).
2. `zarf_id` = 16 rastgele bayt (hex); `olusma_ms` = şimdi.
3. `enc`, `sifreli` = Seal(alıcının `kutu_acik`'ı, info, aad = boş, P).
4. İmzala (§6.5); zarfı kalıcı giden kuyruğa yaz; yuva kimliğiyle (§6.6) `koy` (§10).

### 6.5 İmza

```
eren-turne-zarf-imza-v1
<gonderen>
<alici>
<zarf_id>
<olusma_ms>
<enc (zarftaki base64 metni)>
<hex(SHA-256(sifreli'nin çözülmüş baytları))>
```

İmza bütün üst bilgiyi ve şifreli metni kapsar; `info` da üst bilgiyi anahtar takvimine bağlar. Bu yüzden aracı
zarfı başka alıcıya ya da başka gönderene taşıyamaz, `enc`'i ya da şifreli metni değiştiremez.

### 6.6 Yuva kimliği (aracının gördüğü)

`yuva` = `hex(HMAC-SHA256(gönderenin yuva tuzu, UTF-8("eren-turne-yuva-v1\n" + alici + "\n" + yuva_adi)))`'nin ilk
32 karakteri. Aynı alıcıya aynı yuvaya bırakılan zarf, vestiyerde teslim edilmemiş eskisinin yerine geçer. Yuva
adları §7'de. Aracı yuva adını göremez. Vektör: `yuva`.

### 6.7 Zarfı açma (alıcı), bu sırayla

Bağlam: kendi `bag_id`'si ve kutu özel anahtarı; güvenilen kartlar (`bekliyor` ya da `bagli`, §8); bu cihazın
tanıtan olarak tuttuğu **canlı** tanışmalar (şimdi ≤ `son` + 5 dk, §5; süresi dolanlar yokmuş gibi); gönderen başına
işlenmiş `zarf_id`'ler; şimdi. İlk tutmayan adım kodu verir.

Zarfın metni: vektörde `ham`; `/vestiyer`'de `kutu.zarflar[].zarf`'ın çerçevedeki metni. Çerçeve §1'in JSON metni
kurallarından geçmişse içindeki zarf da geçmiştir (kurallar yereldir; derinlik çerçevenin bütününde sayılır, §10);
alıcı zarfı ayrıştırılmış nesneden de denetleyebilir.

| # | Adım | Kod |
|---|---|---|
| 1 | Boy aşıyor (§6.1), JSON metni kuralları (§1), JSON nesnesi değil | `yapi_bozuk` |
| 2 | `v` sayı ve 1 değil | `surum_desteklenmiyor` |
| 3 | Katı şema, sınırlar, kanonik base64, `gonderen` ≠ `alici` | `yapi_bozuk` |
| 4 | `alici` kendi `bag_id`'si değil | `alici_degil` |
| 5 | `olusma_ms` > şimdi + 1 gün ya da < şimdi − 30 gün | `zaman_disi` |
| 6 | Gönderen güvenilenlerde: imza onun kartıyla tutmuyor | `imza_gecersiz` |
| 7 | Gönderen güvenilenlerde: bu `zarf_id` bu gönderenden işlenmiş | `yinelenen` |
| 8 | Gönderen güvenilmiyor ve canlı tanışma yok (açmadan, özel anahtara dokunmadan) | `gonderen_tanimsiz` |
| 9 | HPKE açılmıyor (nokta eğri dışında, etiket tutmuyor) | `cozulemedi` |
| 10 | Çerçeve (§6.3) | `cerceve_bozuk` |
| 11 | `J` katı UTF-8 değil, BOM ile başlıyor, JSON metni kuralları (§1), JSON nesnesi değil; `v` ≠ 1, `tur` `kod` değil, `sira` 1..2^53−1 değil; bilinen türse o türün alanları (§7). `tanisma`'daki kartın **şeması** buradadır: katı alanlar, türler, sınırlar, kanonik base64, `imza_acik` biçimi (§2) ve `bag_id`'nin `imza_acik`'tan türemesi | `icerik_gecersiz` |
| 12 | Gönderen güvenilmiyor ve `tur` ≠ `tanisma` | `gonderen_tanimsiz` |
| 13 | `tanisma`: içindeki kartın iki noktası eğri üstünde değil ya da kart imzası tutmuyor (yalnız bunlar; şeması 11. adımdadır) | `kart_gecersiz` |
| 14 | `tanisma`: `kart.bag_id` ≠ `gonderen`; gönderen güvenilense `kart.imza_acik` güvenilen kartın `imza_acik`'ından bayt bayt farklı | `tanisma_gecersiz` |
| 15 | `tanisma`, gönderen güvenilmiyor: zarf imzası içindeki kartla tutmuyor | `imza_gecersiz` |
| 16 | `tanisma`: `tid` canlı tanışmalarda değil (hiç olmamış, tüketilmiş ya da şimdi > `son` + 5 dk); `kanit` tutmuyor | `tanisma_gecersiz` |

`tanisma` denetimleri (13-16) gönderen güvenilse de uygulanır (yeniden tanışma). 14. adımın ikinci yarısı: `bag_id`
128 bittir; aynı `bag_id`'ye düşen ikinci bir anahtar ~2^64 denemeyle (doğum günü) üretilebilir, bu yüzden yeniden
tanışma güvenilen kimliği ancak aynı imza açığıyla yenileyebilir (vektör: "yeniden tanışma: kartın imza açığı güvenilen
karttakinden farklı (çarpışma taklidi)"; bağlamdaki kart bilerek geçersizdir, gerçekte çarpışma gerekir). Kartın şeması
ile kriptosunun ayrımı: "tanisma kartının bag_id'si imza açığından türemiyor" `icerik_gecersiz`'dir (QR'da aynı kart
`kart_gecersiz` verir: orada kartın her denetimi tek adımdır, §5). Hepsi tutarsa içerik durum makinesine (§8) gider.
**Hata hangisi olursa olsun** içerik gösterilmez ve saklanmaz, yalnız kod sayılır; zarf teslim alınmış sayılır (imleç
ilerler, kutu tıkanmaz).

**Alıcının kendi anahtar işlemi başarısız olursa** (9. adımda kutu özel anahtarıyla ECDH; Keystore ya da anahtarlık
hatası, cihaz ilk kilit açılışından önce) bu bir zarf hatası **değildir**: `enc`'in eğri denetimi anahtar işleminden
önce yapılır (yapılmazsa bozuk bir nokta anahtar deposu hatası gibi görünür ve kutuyu tıkar), sonrasında atan anahtar
işlemi alıcının arızasıdır. Alıcı o `kutu`'yu orada bırakır: ondan önceki zarflar işlenmiş ve yazılmış kalır, imleç bu
zarfın öncesinde durur (§10: `imlec` yalnız bütün `kutu` işlenince `son_sira`'ya ilerler; kısmi işlemede son işlenen
zarfın `sira`'sına ilerletilebilir), hiçbir kod sayılmaz; yeniden bağlanma beklemesiyle (§11) yeniden dener. Anahtar
**kalıcı** olarak kullanılamıyorsa (Android `KeyPermanentlyInvalidatedException`, anahtarlıkta anahtar yok) kimlik
kaybolmuştur: §2'deki sayaç kaybı gibi kimlik yeniden üretilir (yeni `bag_id`, bağlar yeniden kurulur; PC eski kutuyu
siler, §10). Bu kural kabloda görünmez; vektörü yoktur.

**İşlenmiş `zarf_id` kaydı:** yalnız 1-16 geçtikten sonra, durum değişikliğiyle aynı kalıcı işlemde yazılır (bozuk bir
zarf gerçeğinin `zarf_id`'sini "görülmüş" yapamaz). Kayıt en az `olusma_ms + 30 gün`'e dek tutulur (o zamandan sonra
5. adım zaten reddeder). Tekrarlara karşı asıl koruma `sira`'dır (§8): her içerik türü tekrar uygulandığında etkisizdir.

## 7. İçerik türleri

Her içerik bir JSON nesnesidir (hoşgörülü): `{v: 1, tur, sira, ...}`. `sira` gönderenin sayacıdır (§2). Bilinmeyen
`tur` geçerlidir ve yok sayılır (aşama 2'nin `cihaz_tanit`, `cihaz_cikar`, `ajanda_esitle`, `ajanda_yanit`, `golge`,
`golge_bitti` türleri dahil); yeni tür eklemek bu yüzden sürüm artışı değildir, bir türün anlamını değiştirmek yeni ad
ister.

| `tur` | Yön | Alanlar | Yuva adı |
|---|---|---|---|
| `tanisma` | katılan → tanıtan | `tid` (16 hex), `kart` (katılanın, katı), `kanit` (base64, 32 bayt), `semalar` ([şema adı] ≤ 16) | `tek/<zarf_id>` |
| `tanisma_tamam` | tanıtan → katılan | `tid`, `n` (base64, 16 bayt; güvenlik kodunun tanıtan payı, §4) | `tanisma_tamam` |
| `yetenek` | herhangi | `semalar`: liste değişince | `yetenek` |
| `gorunum` | telefon → ekranlı cihaz | `yuva_adi` (`^[a-z0-9/_-]{1,64}$`), `sema` (`^[a-z0-9-]{1,32}$`), `uretim_ms`, `veri_son_ms` (ms ya da `null`), `govde` (JSON nesnesi, §9) | `yuva_adi` |
| `gorunum_sil` | telefon → | `yuvalar` ([yuva adı] 1-64) **ya da** `hepsi: true` (yalnız biri) | `tek/<zarf_id>` |
| `dizin` | telefon → | `yuvalar` ([{`yuva_adi`, `sira`}] ≤ 64, `yuva_adi` tekil, her `sira` dizinin kendi `sira`'sından küçük): bu alıcı için şu an var olan bütün yuvalar ve her birinin güncel sürümü | `dizin` |
| `tazele_iste` | iPad → telefon | (yok) | `tazele_iste` |
| `ayrilma` | herhangi | (yok): bağ kaldırıldı | `ayrilma` |

Görünüm yuva adları: `kulis/gun/<tarih>` (bugün ve önceki 13 gün), `kulis/hafta/<pazartesinin tarihi>` (bu ve geçen
hafta), `kulis/genel`, `ezber/sayfa`.

**Telefonun yükümlülükleri:** bağ onaylanınca (§5), her saatlik işin sonunda ve her silme ya da değişiklikten (ör.
Ezber'de "unut") sonra, o alıcıya yolladığı görünümlerden sonra bir `dizin` yollar. Dizindeki bir yuvanın `sira`'sı,
telefonun o alıcıya o yuva için yolladığı **son `gorunum`'un `sira`'sıdır** (alıcı başına, yuva başına saklanır).
Seçici düşürülen bir silmeyi ya da güncellemeyi sonraki `dizin` onarır (§8). Silme kalıcı kuyruğa girer ve ilk
bağlantıda her şeyden önce gider. Her alıcıya o alıcının `semalar` listesindeki en yeni uygun şemayla yollar.

**iPad'in yükümlülüğü:** dizinde olup elindeki sürümü eksik ya da eski olan yuva için eski sayfayı göstermez ("Bu
sayfanın güncel hâli henüz gelmedi"; durum makinesi onu zaten siler, §8) ve en çok saatte bir `tazele_iste` yollar.
Ekranda son uygulanan `dizin` zarfının `olusma_ms`'ini (imzalı; aracı tazeleyemez) "Son eşitleme: 3 saat önce" diye
gösterir.

## 8. Alıcı durum makinesi

Gönderen başına kalıcı durum:

| Alan | Anlamı |
|---|---|
| `durum` | `bekliyor` (katılan, `tanisma_tamam` bekliyor; `tid` tutar) ya da `bagli` |
| `taban` | Bu sıraya kadar (dahil) gelen her içerik eskidir: bağ kurulurken konur (önceki bir bağın zarfları geçmez) |
| `dizin` | `{sira, yuvalar: {yuva → sürüm}}`: son `dizin` ya da `gorunum_sil{hepsi}` (= boş); başta `{0, {}}` |
| `son_sira[yuva]` | Yuvada uygulanmış son sıra (görünüm ya da silme; silme bir mezardır) |
| `gorunumler[yuva]` | Saklanan görünüm (ve sırası) |
| `semalar` | `{sira, liste}`: gönderenin son bildirdiği şema listesi (`tanisma` ya da `yetenek`); başta `{0, []}` |

Kurallar (her adımın sonucu: `uygulandi`, `yok_sayildi` ya da `gonderen_tanimsiz`; `turne-alici.json`):

| Durum / içerik | Kural |
|---|---|
| Gönderen yok, `tanisma` (tanıtan, §6.7'den geçmiş) | İçindeki kartı güvenilenlere ekle; `bagli` yaz, `taban` = `sira`, `dizin` = `{0, {}}`, `son_sira` ve `gorunumler` boş, `semalar` = {`sira`, içerikteki liste}; onay §5'tedir (gönderme kapısı, durum makinesinin dışında) |
| Gönderen yok, başka tür | `gonderen_tanimsiz` |
| `bekliyor`, `tanisma_tamam` ve `tid` tutuyor | `bagli`, `taban` = `sira` |
| `bekliyor`, başka her şey | Yok say |
| `bagli`, `sira` ≤ `taban` | Yok say |
| `gorunum` | `sira` ≤ `son_sira[y]` ise yok say. `sira` < `dizin.sira` ise yalnız `y` dizinde **ve** `sira` ≥ `dizin.yuvalar[y]` ise geçer, değilse yok say. Geçerse sakla (eskisinin yerine), `son_sira[y]` = `sira` |
| `gorunum_sil{yuvalar}` | Her `y` için `sira` > `son_sira[y]` ise görünümü sil, `son_sira[y]` = `sira`. Uygulandı |
| `gorunum_sil{hepsi}`, `dizin` | `sira` < `dizin.sira` ise yok say. Değilse `dizin` = `{sira, yuvalar}` (`hepsi`'de boş). Her bilinen `y` için: listede yoksa ve `son_sira[y]` < `sira` ise görünümü sil, `son_sira[y]` = `sira`; listede sürüm `v` ile varsa ve saklanan görünümün sırası < `v` ise görünümü sil (`son_sira[y]` değişmez: geç gelen `v` sürümü yine saklanır) |
| `ayrilma` | Gönderenin bütün görünümlerini ve durumunu sil, kartını güvenilenlerden çıkar; ekranda "{etiket} bağı kaldırdı; sayfaları silindi." |
| `tanisma` (bağlıyken, §6.7'den geçmiş) | Durumu sıfırla, ilk satırdaki gibi (`bagli`, `taban` = `sira`, görünümler silinir, `semalar` = {`sira`, içerikteki liste}); güvenilen kart içindeki kartla **değiştirilir** (aynı `imza_acik`, §6.7 adım 14; `kutu_acik`, `etiket`, `olusma_ms`, `platform` yenisinden); güvenlik kodu girdileri yenilenir (§4) |
| `tanisma_tamam` (bağlıyken), bilinmeyen tür | Yok say |
| `yetenek` | `sira` ≤ `semalar.sira` ise yok say (geciktirilmiş eski liste yenisini ezmez); değilse `semalar` = {`sira`, liste}. Görünüm deposu değişmez |
| `tazele_iste` | Uygulandı (durum değişmez; telefon bir sonraki işte bütün görünümleri ve bir `dizin` yollar) |

- `hepsi` ve `dizin` yalnız **kendi sırasından eski** görünümleri siler: telefonun silmeden sonra yolladığı ama daha önce
  varmış görünüm kalır.
- Bir zarfın işlenmesi (durum + görünüm + işlenmiş `zarf_id`) tek kalıcı işlemde yazılır; yazılmadan vestiyer imleci
  ilerlemez (§10).
- iPad'de 30 günden eski `kulis/gun/*` görünümleri kendiliğinden silinir. Görünümler Uygulama Desteği dizininde,
  yedekten hariç (`isExcludedFromBackup`), `NSFileProtectionCompleteUntilFirstUserAuthentication` ile saklanır.
- iPad'in bağ durumları (ekran): `yok` → `okutuluyor` → `onay` → `yollaniyor` (PC'ye ulaşılamazsa kuyrukta) →
  `yanit_bekleniyor` (kendi saatiyle en çok 15 dk; durum makinesinde `bekliyor`) → `kod` (`bagli`, kod gösterilir,
  telefonun onayı bekleniyor) → ilk `dizin` → `bagli`; `bagli` → kullanıcı kaldırır (`ayrilma` yollar) ya da `ayrilma`
  gelir → `yok`.
- Telefonun bağ durumları (ekran): QR açık → `tanisma` geldi → `kod` (onay bekliyor, en çok 15 dk) → `bagli` ya da
  reddedildi (`ayrilma`) → QR yenilenir.

## 9. Görünüm şemaları

`gorunum.govde` hoşgörülü okunur ve **bölüm bölüm** denetlenir. Her şemanın **çekirdek** alanları vardır: biri bozuksa
sayfa çizilmez ("Bu sayfa okunamadı"). Öteki her üst düzey alan bağımsız bir **bölüm**dür: bozuksa (türü ya da
sınırı tutmuyorsa, zorunluyken yoksa) yalnız o bölüm yerine "Bu bölüm okunamadı" çizilir; isteğe bağlıysa ve yoksa
bölüm çizilmez. Bilinmeyen alan her düzeyde yok sayılır. Bilinmeyen şema adı: "Bu bölümü göstermek için uygulamayı
güncelle."

**Telefon (üretici) katıdır:** her gövde yollanmadan önce bilinmeyen alanı reddeden şemadan geçer; böylece şemada
olmayan hiçbir alan (paket adı, koordinat, dakika düzeyinde uygulama adı, medya başlığı, mesaj ya da arama metni)
kabloya çıkamaz. Vektör: `turne-gorunum.json` (her örnekte alıcının bölüm kararı ve üreticinin kararı `kati_gecerli`).
Şema adı sürümü taşır; kırıcı değişiklik yeni ad ister, alan eklemek istemez.

Gösterimler: `dk` = gün başlangıcından (`halka.bas_ms`) dakika, 0-1 560 tam sayı; `aralık` = `[bas_dk, bit_dk]`,
`bas_dk` < `bit_dk`; `sayı` = tam sayı ≥ 0; `?` isteğe bağlı; metin sınırları UTF-16 birimi.

**`kulis-gun-1`** (`kulis/gun/<tarih>`). Çekirdek: `tarih` (tarih), `dilim` (IANA adı, `^[A-Za-z0-9_+\-/]{1,64}$`),
`tamamlandi` (bool), `bos` (bool), `baslik` (metin ≤ 160). Bölümler:

| Bölüm | Tür ve sınır |
|---|---|
| `paragraflar` | [metin ≤ 1 200] ≤ 6 |
| `kenar_notu`? | metin ≤ 120 |
| `halka` | {`bas_ms`, `bit_ms` (> `bas_ms`, en çok 26 saat sonra), `simdi_ms` (ms ya da `null`: biten gün), `izler` [{`cihaz`: `telefon`/`pc`/`konsol`, `dilimler` [[`bas_dk`, `bit_dk`, `kategori` kod]] ≤ 720}] ≤ 3, `el_almalar` [dk] ≤ 600, `isler` [{`dk`, `baslik` ≤ 120, `kesin` bool}] ≤ 100, `uykular` [{`bas_dk`, `bit_dk`, `guven`: `dusuk`/`orta`/`yuksek`}] ≤ 3, `odaklar` [aralık] ≤ 48, `sarj` [aralık] ≤ 48, `adim_saatleri` [[saat 0-25, adım sayı]] ≤ 26, `kapsam` [{`kaynak` kod, `araliklar` [aralık] ≤ 48}] ≤ 12} |
| `kocanlar` | [{`anahtar` kod, `etiket` ≤ 24, `deger` ≤ 16, `birim`? ≤ 12, `alt`? ≤ 80, `yaklasik` bool}] ≤ 6 |
| `plan`? | `null` ya da {`satirlar` [{`baslik` ≤ 120, `tur` kod, `durum`: `bitti`/`kaldi`/`iptal`/`ertelendi`, `plan_saat`? saat, `bitis_saat`? saat, `fark_dk`? tam sayı −1 560..1 560, `erteleme` sayı}] ≤ 80, `ozet` ≤ 200} |
| `kadro` | [{`ad` ≤ 64, `cihaz`: `telefon`/`pc`/`konsol`, `kategori` kod, `dk` sayı}] ≤ 20 |
| `repertuvar` | [{`ad` ≤ 64, `kategori` kod, `dk` sayı}] ≤ 10 |

Halka tür düzeyindedir: dilimde uygulama adı yoktur (uygulama adı yalnız günün toplamında, `kadro`). `halka.isler[].baslik`
kullanıcının kendi işinin adıdır. Bilinmeyen kategori "Diğer" çizilir.

**`kulis-hafta-1`** (`kulis/hafta/<pazartesi>`). Çekirdek: `baslangic`, `bitis` (tarih). Bölümler: `ad` {`baslik` ≤ 80,
`alt`? ≤ 160}; `gunler` tam 7 × {`tarih`, `bos` bool, `ekran_dk`?, `biten_is`?, `adim`?, `uyku_dk`? (sayı)}; `sayilar`
[{`anahtar` kod, `etiket` ≤ 24, `deger` ≤ 16, `onceki`? ≤ 16, `alt`? ≤ 80}] ≤ 8; `en_verimli_gun`?, `en_hareketli_gun`?
(tarih ya da `null`).

**`kulis-genel-1`** (`kulis/genel`). Çekirdek yok. Bölümler: `kategoriler` [{`kod` kod, `ad` ≤ 24}] ≤ 16 (halka
lejantı); `rekorlar` [{`metin` ≤ 200, `tarih`, `yeni` bool}] ≤ 12; `seriler` [{`etiket` ≤ 40, `guncel` sayı, `en_uzun`
sayı, `bugun` bool}] ≤ 8; `notlar` {`ogreniyor`? {`eldeki_gun`, `gereken_gun` sayı}, `metin` ≤ 400, `liste` [{`baslik`
≤ 80, `metin` ≤ 400, `dayanak` ≤ 160}] ≤ 8}; `kaynaklar` [{`kaynak` kod, `ad` ≤ 40, `grup`: `telefon`/`pc`/`hesap`,
`hal` kod, `son_veri_ms`? ms}] ≤ 16. `hal` açık kümedir: `calisiyor`, `kapali`, `izin_yok`, `eslesmedi`,
`ulasilamiyor`, `saat_uyusmuyor`, `giris_gerekli`, `sunmuyor`; bilinmeyen "durumu bilinmiyor" okunur.

**`ezber-1`** (`ezber/sayfa`). Çekirdek yok. Bölümler: `hesap_ms`? (ms ya da `null`); `ogreniyor`? {`eldeki_gun`,
`gereken_gun`}; `gruplar` [{`kod`, `ad` ≤ 24}] ≤ 12; `maddeler` ve `eskiler` [Madde] ≤ 200 her biri; `eren_notlari`
[{`metin` ≤ 600, `tarih`, `tur`: `not`/`oneri`}] ≤ 50. Madde: `anahtar` metin 1-128, `tur` `^[a-z_.]{1,32}$`, `grup`
kod, `cumle` ≤ 240, `dayanak_metni` ≤ 160, `alt_satir`? ≤ 160, `hal`: `taze`/`soluyor`/`eski`, `isaret`:
`yok`/`dogru`/`duzeltildi`, `ilk_gun`, `son_gecis_gun` (tarih), `cetele` [bool] ≤ 12.

## 10. `/vestiyer` taşıması (aşama 1)

**Bağlantı.** `ws://<host>:<port>/vestiyer` (ajanda eşleşmesinin adresi). `permessage-deflate` istenmez. İkili çerçeve
yoktur (gelirse 1003 ile kapat). İstemci gelen mesaj sınırını 2 MiB yapar. Ping 30 s. Bir yanıtı okumadan ikinci
istek yollanmaz. Servis bağlantı başına en çok 4 bekleyen (yanıtı henüz yollanmamış) çerçeve tutar: 5.'si gelince
bağlantıyı `gecersiz_mesaj` ile kapatır; gönderim tamponunda istemcinin okumadığı 4 MiB'tan (iki aşağı çerçeve) çok veri
varken sıradaki işe başlamaz, yine `gecersiz_mesaj` ile kapatır. Yukarı çerçeve en çok 512 KiB (`mesaj_cok_buyuk`).
Çerçeveler sırasıyla: boy (`mesaj_cok_buyuk`), JSON metni kuralları (§1; iki yönde de, `gecersiz_mesaj`), `v` sayı ve 1
değilse `protokol_uyumsuz`, katı şemaya uymuyorsa `gecersiz_mesaj`. Bütün çerçeveler `v: 1` ve `type` taşır. `kutu`
çerçevesi bir zarfın içi yüzünden §1'i tutmazsa (derinlik çerçevenin bütününde sayılır; eşsiz vekil) bütün çerçeve
geçersizdir: bunu yalnız PC yapabilir, o da kutuyu zaten tıkayabilir (servis zarfı katı şemayla alıp yeniden yazdığı
için dürüst bir PC'nin `kutu`'sunda bu olmaz). Yolu bilmeyen (eski) servis yükseltmeyi HTTP 404 ile reddeder: "PC'deki servis bu
özelliği henüz tanımıyor."

**Kimlik** (10 s içinde bitmeli):

1. ↑ `hello{v:1, type:"hello", device_id, client_nonce}`; `client_nonce` 32 rastgele bayt, base64.
2. ↓ `auth_challenge{server_nonce, server_signature}`. İstemci `server_signature`'ı PC'nin eşleşmedeki açık
   anahtarıyla `rol = pc` kimlik metni üzerinde doğrular; tutmazsa kapatır.
3. ↑ `auth_response{signature, kart, bag_imza}`. `signature`: PC eşleşme anahtarıyla `rol = cihaz` kimlik metni.
   `kart`: kendi bağ kartı. `bag_imza`: bağ imza anahtarıyla bağ metni.
4. ↓ `welcome{kutu_id, son_sira, server_time_ms, kota{azami_bayt, kullanilan_bayt, azami_zarf}}`.

```
eren-vestiyer-auth-v1
<rol: cihaz | pc>
kanal:vestiyer
kapsam:ajanda
<device_id>
<client_nonce>
<server_nonce>
```

```
eren-vestiyer-bag-v1
<device_id>
<bag_id>
<client_nonce>
<server_nonce>
```

Servis denetimleri sırasıyla: uzak adres Tailscale aralığında ve PC'nin kendisi değil (`ip_uyusmuyor`); cihaz kayıtlı
(`cihaz_bilinmiyor`); kapsamı `ajanda` (`kanal_desteklenmiyor`); kimlik imzası (`imza_gecersiz`); kart (§3) ve bağ
imzası (`kart_gecersiz`); adres eşleşmedeki adres (`ip_uyusmuyor`). Geçince PC `device_id` ↔ `bag_id` eşlemesini yazar
(bir `bag_id` aynı anda tek `device_id`'ye bağlıdır). Bağlantının kutusu bu `bag_id`'nin kutusudur. `welcome`'dan hemen
sonra, kutu boş olsa da, bir `haber{son_sira}` gelir (boş kutuda `son_sira` `welcome`'dakiyle aynıdır).

**Bağ kimliği yenilenince** (aynı `device_id` yeni bir `bag_id` ile kimlik doğrulayınca) PC eski `bag_id`'nin kutusunu
ve eski kimliğin öteki kutulara bıraktığı teslim edilmemiş zarfları siler; eski `bag_id` artık eşlemesizdir (ona `koy`
→ `alici_bilinmiyor`) ve eski kimlikle açık bağlantılar `cihaz_bilinmiyor` ile kapanır. Gönderen alt kotası (aşağıda)
böylece cihaz başına kalır, bağ başına değil. Bir `bag_id` başka bir `device_id`'ye taşınırsa eski cihazın o bağla açık
bağlantıları da kapanır.

**Çerçeveler:**

| Yön | `type` | Alanlar | Not |
|---|---|---|---|
| ↑ | `koy` | `istek_id` (`^[A-Za-z0-9_-]{1,32}$`), `yuva` (32 hex), `zarf` (§6, katı) | Alıcı `zarf.alici`'dir. Aynı (alıcı, gönderen, yuva) için teslim edilmemiş zarfın yerine geçer. Denetim sırası aşağıda |
| ↑ | `al` | `kutu_id` (16 hex ya da `null`), `sonra_sira` (0..2^53−1), `azami`? (1..100) | `kutu_id` tutuyorsa `sonra_sira`'ya kadar olanlar teslim alınmış sayılır ve silinir |
| ↑ | `geri_al` | `istek_id`, `alici`? (32 hex), `yuva`? (32 hex) | Bu bağlantının `bag_id`'siyle bırakılmış, teslim edilmemiş zarfları siler |
| ↓ | `sonuc` | `istek_id`, `ok`, `sira`? (`koy`), `silinen`? (`geri_al`), `code`? (`ok` yanlışken var, doğruyken yok) | Bağlantı kapanmaz |
| ↓ | `kutu` | `kutu_id`, `zarflar` [{`sira` ≥ 1, `yuva`, `konma_ms`, `zarf` (JSON nesnesi)}] ≤ 100, `son_sira`, `devami` | `al` yanıtı; `sira` kesin artan ve ≤ `son_sira`; zarfların JSON toplamı ≤ 768 KiB |
| ↓ | `haber` | `son_sira` | İstenmeden gelir: `welcome`'dan hemen sonra (kutu boş olsa da), kutuya yeni zarf düşünce; en çok 2 s'de bir (arada düşenler tek habere toplanır) |
| ↓ | `error` | `code` | Ardından kapanış |

`kutu.zarflar[].zarf` çerçeve düzeyinde yalnız bir JSON nesnesidir: her biri §6.7 ile ayrıca açılır; şemaya uymayan
bir zarf çerçeveyi geçersiz kılmaz ve imleci tıkamaz (§1'in JSON metni kuralları ise çerçevenin bütününe uygulanır,
yukarıda). Alıcı `kutu`'daki `sira`, `yuva` ve `konma_ms`'e göre hiçbir karar vermez
(yalnız imleç); güvenlik kararları zarfın kendisindendir.

**İmleç.** İstemci kalıcı olarak `(kutu_id, imlec)` tutar, başta `(null, 0)`. `welcome.kutu_id` saklanandan farklıysa
`imlec = 0`. Döngü: `al{kutu_id, sonra_sira: imlec}` → `kutu`; zarfları sırayla aç ve işle (§6.7, §8), kalıcı yaz;
`imlec = kutu.son_sira` yaz; `zarflar` boş ve `devami` yanlışsa dur. `sonra_sira` servisin sayacını aşarsa ya da
`kutu_id` tutmazsa servis hiçbir şeyi onaylamaz ve baştan verir.

**Servisin sınırları:** alıcı başına teslim edilmemiş en çok 2 000 zarf ve 32 MiB, bunun içinde aynı gönderenden en
çok 1 000 zarf ve 16 MiB (eşleşmiş tek bir cihaz, aracı bağları bilmediği için herkese zarf koyabilir; bir alıcının
kutusunu tek başına doldurup telefonun zarflarını `kota_asildi`'ya düşüremesin); teslim edilmeyen zarf 30 gün sonra
silinir; `koy` **cihaz başına** (bağlantı başına değil: yeniden bağlanmak sayacı sıfırlamaz) kayan bir dakikada 60:
61.'si `cok_sik` alır; başka nedenle reddedilen ve aynı zarfın yeniden yollanması da sayılır, `cok_sik` ile reddedilen
sayılmaz. `al` ve `geri_al`'ın sıklık sınırı yoktur (v1; §13). Cihazın ajanda eşleşmesi kaldırılınca eşlemesi ve kutusu
silinir.

**`koy` denetim sırası** (ilk tutmayan `sonuc` kodunu verir):

1. Cihazın son dakikadaki `koy` sayısı 60'a ulaşmış → `cok_sik`.
2. `zarf.gonderen` bağlantının `bag_id`'si değil, zarf §6.1'e uymuyor ya da zarf imzası (§6.5) bağlantının kartındaki
   `imza_acik` ile tutmuyor → `zarf_gecersiz`.
3. `zarf.alici` bu PC'de eşlemesiz → `alici_bilinmiyor`: alıcı `/vestiyer` kimliğini bu PC'de **hiç tamamlamamış**,
   ajanda eşleşmesi kaldırılmış ya da bağ kimliğini yenilemiş (eski `bag_id`).
4. Aynı gönderenden aynı `zarf_id`'li teslim edilmemiş zarf var: zarf aynıysa (aynı alan değerleri) **ve** yuva aynıysa
   `sonuc{ok, sira}` eskisinin `sira`'sıyla döner, kutu değişmez, yeni `haber` yollanmaz (giden kuyruğun yeniden
   yollaması güvenlidir); zarf ya da yuva farklıysa → `zarf_gecersiz`. Teslim edilmiş (onaylanmış) bir zarfın
   `zarf_id`'si servisçe hatırlanmaz: yeniden yollanırsa yeni zarf gibi konur, alıcı onu `yinelenen` ile atar (§6.7).
5. Yerine geçeceği zarf (aynı alıcı, gönderen, yuva) çıkarıldıktan sonra alıcı başına ya da gönderen alt kotası aşılıyor
   → `kota_asildi`.

Geçerse zarf yeni bir `sira` ile konur, aynı yuvadaki eskisi silinir, `sonuc{ok, sira}` döner ve alıcının açık
bağlantılarına `haber` planlanır.

## 11. Hatalar

`error{code}` ve kapanış:

| `code` | Kapanış | İstemci ne yapar |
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

`sonuc.code` (bağlantı kapanmaz): `alici_bilinmiyor` (alıcı bu PC'de eşlemesiz, §10'daki üç durum: kuyrukta tut, günde
bir dene, 7 günde düşür), `kota_asildi` (1 saat sonra), `zarf_gecersiz` (kalıcı: at), `cok_sik` (1 dk sonra). Yeniden bağlanma: 1 s, 2 s,
4 s ... en çok 60 s, ±%20.

Zarf açma kodları (§6.7) ve QR kodları (§5) ağa gitmez; yalnız sayılır ve gerekirse ekranda söylenir.

## 12. Vektörler

Hepsi `apps/phone/protocol/vektorler/` altında, UTF-8 JSON; düzyazı ayrıştırmadan okunur. Her dosyanın `surum`'u ve
`aciklama`'sı vardır. Kodlama: kablodaki alanlar kablodaki gibi (base64 metin); özel anahtarlar ham 32 baytlık skaler,
base64 (`P256.*.PrivateKey(rawRepresentation:)`); `hpke` bölümleri CFRG dosyasının alan adları ve hex'iyle.

| Dosya | İçerik | Sınama |
|---|---|---|
| `kaynak/cfrg-hpke-p256-sha256-aes256gcm.json` | CFRG HPKE vektör dosyasından bu takımın tek kaydı, değiştirilmeden (kaynak adresi ve SHA-256'sı içinde). Bu takım RFC 9180 Ek A'da yoktur; bağımsız tek dış sabit budur. Kaynak deposunun lisans dosyası açık değildir; kayıt bir programın ürettiği sayısal değerlerdir, yüzlerce kayıttan biridir ve kaynağıyla anılır (HPKE kitaplıkları aynı dosyayı sınamalarında taşır). Kaynağın sahibi itiraz ederse yerine RFC 9180 A.3 (aynı KEM ve KDF, AES-128-GCM) konur | DeriveKeyPair, Encap/Decap, KeySchedule, üç şifreleme |
| `turne-kripto.json` | `test_kimlikleri` (özel/açık anahtarlar, `bag_id`, kart), `pc`, `bag_id`, `kartlar` (geçerli ve tek tek bozuk; emoji etiket sınırı), `hpke` (ara değerlerle; baştaki 0x00 tuzakları), `hpke_acilmaz`, `cerceve`, `kanit`, `guvenlik_kodu` ({`ad`, `tanitan`, `katilan`, `tid`, `n`, `ileti`, `ozet`, `kod`, `gosterim`}), `yuva`, `imza_metinleri`, `imzalar` (yüksek/düşük S ve `yuksek_s`; `yuksek_s`'siz olanlar kodlama tuzaklarıdır, hepsi geçersiz), `noktalar`, `base64`. `hpke_acilmaz` [{`ad`, `kaynak`, `degisen`, `skRm`, `pkRm`, `enc`, `info`, `aad`, `ct`}]: her biri `hpke`'deki `kaynak` adlı olumlu örnekten yalnız `degisen` alanlarıyla ayrılır; `pkRm` = `skRm`'nin açığı (kem_context'e giren). Sınama önce kaynağın açıldığını, sonra bunun açılmadığını görmelidir; yoksa örnek yanlış nedenle (ör. pkR'yi yanlış kuran Decap) geçer | Hepsi |
| `turne-zarf.json` | `baglamlar` (iPad ve telefon) + `ornekler` [{`ad`, `baglam`, `gorulen`?, `bekleyen_tanismalar`?, `guvenilenler`?, `ham`, `sonuc`: `acildi` + `icerik` ya da `hata` + `kod`}]. `bekleyen_tanismalar` ve `guvenilenler` verilmişse bağlamınkinin yerine geçer; bağlamdaki kartlar doğrulanmadan kullanılır (çarpışma taklidi örneği bilerek geçersiz kart taşır). Bekleyen tanışmalar ham listedir: canlılığı (§5) sınanan gerçekleme hesaplar | Zarf açma, her adım; JSON metni kuralları |
| `turne-qr.json` | `baglam` + `ornekler` [{`ad`, `ham`, `gecerli`, `kod`? ya da `tanitan_bag_id`, `tid`}] | QR okuma |
| `turne-gorunum.json` | `ornekler` [{`ad`, `sema`, `tam_ornek`, `govde`, `beklenen` {`bilinen`, `okunur`, `bolumler`}, `kati_gecerli`}] | Görünüm çözücü; ekranlar tam örneklerle |
| `turne-alici.json` | `senaryolar` [{`ad`, `kendi`, `baslangic`, `adimlar` [{`gonderen`, `icerik`, `sonuc`}], `son_durum`}] | Durum makinesi (durum biçimi §8; listeler sıralı) |
| `vestiyer-mesaj.json` | `yukari`, `asagi` [{`ad`, `ham`, `gecerli`, `tur`? ya da `kod`}], `imza` {`metinler`, `ornekler`} | Çözücü ve kodlayıcı |

Vektörleri bir başvuru gerçeklemesi üretir (`apps/phone/protocol/test/turne/`, Node; yalnız sınama içindir, sözleşme ona
dayanmaz). Üretim belirlenimcidir (RFC 6979 imzaları, etiketten türeyen anahtarlar); `npm test` dosyaların üreticiyle
bayt bayt aynı olduğunu, her vektörün tutarlı olduğunu ve başvurunun CFRG ve RFC 6979 A.2.5 vektörlerini tuttuğunu
sınar. Yeniden üretmek: `apps/phone/protocol` içinde `node test/turne/uret.ts`.

## 13. Güvenlik özeti

- **PC (vestiyer) neyi görür:** gönderen ve alıcı `bag_id`'leri, zamanlar, 1 KiB'a yuvarlanmış boylar, opak yuva
  kimlikleri, kartlar (etiketler dahil: "Çalışma iPad'i"). İçeriği ve şemayı görmez. Yuvanın adını görmez ama
  **çıkarabilir**: yuva kimliği sabittir, her yuvanın güncellenme düzeni ve boyu ayrıdır (her gün yeni bir yuva = günün
  sayfası; saatlik büyüyen = bugün; `tek/` yuvalı 1 KiB'lık zarf = silme ya da tanışma). Boylardan sayfanın
  büyüklüğünü (ör. Ezber'deki madde sayısının kabaca kaçla değiştiği), zamanlardan telefonun saatlik işini ve iPad'in
  ne zaman açıldığını (`al`, `tazele_iste`) öğrenir. Aşama 2'deki barındırılan aracı da aynısını görür; orada
  `auth_response` kart yerine yalnız `imza_acik` taşımalı (etiket ve kutu açığı aracıya gerekmez) ve hesap kimliği
  `bag_id`'lerle ilişkilendirilebilir. Bu sözleşmenin kriptosu aşama 2'de değişmeden kullanılabilir (aracıya güven
  gerektirmez); değişen yalnız aracının gördüğüdür.
- **PC ne yapabilir, ne olur:** zarfı düşürebilir ya da 30 güne dek geciktirebilir (görünüm yaşı `uretim_ms` ile
  gösterilir; eski bir sayfa yeni görünemez). Yeniden oynatırsa `yinelenen` ya da `sira` kuralı etkisiz kılar. Sırayı
  bozarsa `sira` kuralları doğru sonucu verir. Zarfı başka alıcıya ya da başka bağa taşırsa `alici_degil`, imza ya da
  `info` tutmaz. Silmeyi ya da bir güncellemeyi seçici düşürürse bir sonraki `dizin` onarır (eski sayfa gösterilmez,
  §8). **Bütün** zarfları (ya da bütün `dizin`'leri) düşürürse iPad son eşitlemedeki hâli gösterir ve "Son eşitleme: …
  önce" der; telefondaki bir "unut" o zamana dek iPad'e ulaşmamış olabilir. Telefon bunu bilemez (alındı bildirimi
  yoktur). Önceki bir bağın zarflarını yeni bağa sokamaz (`taban`). Zarf üretemez, değiştiremez, açamaz.
- **Tanışma:** QR yüz yüze okunur, PC `sir`'ı görmez. QR'ın fotoğrafını çeken ve vestiyere zarf koyabilen biri tanışma
  canlıyken iPad'den önce `tanisma` yollayabilir; telefon ona yalnız `tanisma_tamam` yollar, kullanıcı telefonda
  kodu iPad'dekiyle karşılaştırıp reddeder (§5). Kullanıcı karşılaştırmadan "Evet" derse saldırgan bağlanır: korunma
  bu karşılaştırmadır. Eski bir QR'ı iPad'e okutmak bir şey kazandırmaz (`tid` tüketilmiş ya da süresi geçmiştir).
  Canlı pencere tanıtanın saatiyle `son` + 5 dk'dır (§5): QR fotoğrafı en çok 15 dakika işe yarar.
- **QR açıkken kimliksiz iş:** canlı bir tanışma varken, zarf koyabilen herkes (aynı PC'ye eşleşmiş her cihaz ya da PC)
  telefona, hiçbir kimlik doğrulaması olmadan, kutu özel anahtarıyla bir ECDH, 256 KiB'a dek şifre çözme, ayrıştırma ve
  bir kart doğrulaması yaptırabilir (§6.7 adım 9-15 gönderen tanınmadan çalışır). Bu bir kâhin değildir: sonuç ağa
  gitmez, yalnız sayılır, ve HPKE temel kipinin açma işlemi saldırgana anahtar hakkında bilgi vermez. Bedeli işlemci ve
  pildir; servisin `koy` sınırı (cihaz başına dakikada 60) ve gönderen alt kotası (kutu başına 1 000 zarf) onu sınırlar.
  **Önerilir:** telefon, gönderen tanınmıyorken açtığı zarfları kayan bir dakikada 20 ile sınırlar; fazlasını açmadan
  `gonderen_tanimsiz` sayar (teslim alınmış sayılır, kutu tıkanmaz). Meşru bir tanışma tek zarftır; sınır yalnız
  saldırı altında meşru `tanisma`'yı düşürebilir, o zaman iPad 15 dakika sonra "Telefondan yanıt gelmedi" der ve yeni QR
  okutulur. Bu öneri kabloda görünmez, vektörü yoktur. Pencere dışında (canlı tanışma yokken) tanınmayan gönderenin
  zarfı adım 8'de açılmadan düşer.
- **Aynı kutuyu paylaşan gönderenler birbirini görür (v1'in özelliği):** `sonuc{ok, sira}` alıcının kutu sayacıdır;
  bir alıcıya bağlı iki gönderenden biri (ör. iki telefon), art arda iki `koy`'unun `sira` farkından aradaki sürede
  başkalarının o kutuya kaç zarf bıraktığını ve (sık yoklarsa) ne zaman bıraktığını çıkarır; `kota_asildi` da kutunun
  doluluğunu sızdırır. İçeriği, gönderenini ve yuvasını görmez. Sonraki sürüm için aday: `sonuc`'tan `sira`'yı
  kaldırmak (gönderen ona hiçbir karar bağlamaz; yalnız günlükte kullanılır) ve kotayı gönderen başına bildirmek.
- **`al`'ın sıklık sınırı yoktur (v1).** Bedeli istekte bulunanın kendi kutusuyla sınırlıdır: yanıt en çok 100 zarf ve
  768 KiB'tır, istemci okumadan ikinci istek yollayamaz (4 bekleyen çerçeve, 4 MiB okunmamış tampon, §10). 30 gün
  çevrimdışı kalmış bir iPad'in dolu bir kutuyu (2 000 zarf, 32 MiB) boşaltması en kötü durumda ~80 `al` ister (her
  `kutu` en büyük zarfla en az ~418 KiB taşır); bir sınır bunun altına inemez ve `al`'ın sınır aşımını bildirecek bir
  yanıtı (`istek_id`, `sonuc`) yoktur. Sınır gerekirse kapatmadan yanıtı geciktirme olarak eklenebilir (kablo
  değişmez).
- **Bilinen sınırlar:** HPKE temel kipi göndereni doğrulamaz; doğrulama zarf imzasıyladır (şifrele-sonra-imzala:
  imza şifreli metni ve `enc`'i kapsar, `info` gönderen ve alıcıyı anahtar takvimine bağlar; imzayı kendi imzasıyla
  değiştiren biri `info` tutmadığı için açtıramaz). Zarf imzası aracıya görünür ama aracının zaten bildiği üst bilgiyi
  imzalar. AES-GCM anahtar bağlayıcı değildir; zarfın tek alıcısı olduğu için bu bir açık doğurmaz. Kaybolan bir
  iPad'deki eski sayfalar uzaktan silinemez. Kutu anahtarı ele geçen cihazın gelen zarfları okunur, ama kimse onun
  adına imzalayamaz (imza anahtarı ayrıdır); imza anahtarı ele geçerse kimlik sıfırlanmalıdır.

## 14. TURNE.md §9'a göre değişiklikler

TURNE.md §9 bu maddelerle düzeltilmelidir (T10):

1. Kart imza metnine `etiket` satırı eklendi (yoksa boş): kart bütünüyle imzalı (§3).
2. `imza_acik` tek DER biçimine bağlandı (91 bayt, sabit önek), base64 kanonik olmak zorunda; imza sınırı DER 8-72 bayt.
3. Zarf açma sırası: `yinelenen` imzadan sonra; işlenmiş `zarf_id` yalnız başarıyla işlenince ve `olusma_ms + 30 gün`'e
   dek tutulur (bozuk zarfla gerçeğini "görülmüş" yapma ve saklama penceresi açığı kapandı); `surum_desteklenmiyor`,
   `tanisma_gecersiz`, `kart_gecersiz` kodları; tanınmayan gönderen ve bekleyen tanışma yoksa açmadan
   `gonderen_tanimsiz`.
4. **`taban`** (yeni): bağ kurulurken (`tanisma`/`tanisma_tamam`'ın `sira`'sı) konur; önceki bağın zarfları (ör. eski
   `ayrilma`) yeni bağda geçmez. TURNE.md'de bağ kaldırılınca durum silindiği için aracı 30 gün içindeki eski zarfları
   yeniden bağlanan çifte oynatabiliyordu.
5. **`bekliyor`**: katılan, `tanisma_tamam` gelene dek o göndericiden başka içerik işlemez.
6. **`dizin`** (yeni içerik türü): seçici düşürülen silmeyi onarır; `gorunum_sil{hepsi}` yalnız kendi sırasından eski
   görünümleri siler (TURNE.md'de hepsini siliyordu: sıra dışı varan yeni görünüm de giderdi).
7. Yeniden tanışma: `tanisma` denetimleri gönderen güvenilse de uygulanır, başarıda durum sıfırlanır.
8. Açık metin çerçevesinde dolgu en küçük olmak zorunda; `J` katı UTF-8, BOM yok; içerik `v` = 1 ve `sira` ≥ 1.
9. Yuva HMAC iletisine `eren-turne-yuva-v1` öneki.
10. QR: `qr_saat_uyusmuyor` (son > şimdi + 15 dk) ve kodlu sıra; kart denetimi PC denetiminden sonra.
11. `/vestiyer`: `koy.alici` kaldırıldı (alıcı `zarf.alici`); `kutu.zarflar[].zarf` çerçevede yalnız nesne (bozuk zarf
    kutuyu tıkamaz); `welcome.kutu_id` `null` olamaz; `sonuc.ok` ile `code` birbirini dışlar.
12. Gönderen sayacının kaybı kimliğin yeniden üretilmesini gerektirir (iOS anahtarlığı uygulama silinince kalabilir).
13. §9.13'teki "AES-256-GCM'li resmi vektör var mı [D?]": var (CFRG vektör dosyası, mode 0, kem 16, kdf 1, aead 2);
    `vektorler/kaynak/` altında.

Bağımsız gözden geçirmeden sonra (T1):

14. **Telefonda onay:** tanıtan geçerli `tanisma`'dan sonra yalnız `tanisma_tamam` yollar; kullanıcı kodu iPad'dekiyle
    karşılaştırıp onaylamadan görünüm yollamaz (QR fotoğrafı + vestiyere zarf koyabilen biri iPad'den önce davranıp
    bütün sayfaları alabiliyordu; kod ancak sonradan gösteriliyordu).
15. **Güvenlik kodu** `tanisma_tamam.n`'yi (tanıtanın taze payı), `tid`'i ve sabit rol sırasını içerir; QR okununca
    değil `tanisma_tamam` gelince gösterilir (iki `bag_id`'den çıkan kod, kimlikleri bilen biri için önceden
    tutturulabilirdi).
16. Katılanın bekleme süresi kendi saatiyle 15 dk; vazgeçince tanıtana `ayrilma` yollar (`son`'a göre bekleme, saat
    payıyla kabul edilen QR'da hemen bitebiliyordu; telefon bağlı, iPad bağsız kalabiliyordu).
17. **`dizin` sürümlü:** her yuva `{yuva_adi, sira}`; sürümü eksik yuvanın eskisi gösterilmez, iPad `tazele_iste`
    yollar ("unut"tan sonraki güncellemeyi seçici düşürmek eski sayfayı süresiz gösteriyordu).
18. `yetenek` sıraya bağlı (`semalar.sira`): geciktirilmiş eski liste yenisini ezmez.
19. İmza kesin DER, 1 ≤ r, s ≤ n−1, ham r‖s geçersiz (vektörlü); metin sınırı UTF-16 birimi, normalleştirme yok;
    yinelenen JSON anahtarı; Turne durumunun tamamı yedek dışı; `tanisma` kartının şeması adım 11'dedir.
20. Güvenlik özeti: aracının yuva anlamını düzen ve boydan çıkarabildiği, kartlardaki etiketleri gördüğü ve "unut"un
    iPad'e ulaştığının telefonda bilinemediği açıkça yazıldı.

İki bağımsız gerçekleme ve iki gözden geçirmeden sonra (sözleşme sürümü 1 kalır: uyumlu bir v1 üreticinin yazdığı
hiçbir ileti geçersizleşmez):

21. **JSON metni kuralları** (§1) ham metin üstünde, her yerde: sayı `-?(0|[1-9][0-9]*)`, `-0`, kesir ve üs yok, mutlak
    değer ≤ 2^53−1; eşsiz vekil yok (kaçışla yazılmış dahil); en çok 32 iç içe kap; yinelenen anahtar **her zaman**
    reddedilir (19'daki "göremeyen hangisini seçerse seçsin" kalktı). Zarfta `yapi_bozuk`, içerikte `icerik_gecersiz`,
    QR'da `qr_tanimsiz`, çerçevede `gecersiz_mesaj`.
22. **Bekleyen tanışma** tanıtanın saatiyle `son` + 5 dk'ya dek canlıdır (katılanın QR payıyla aynı); süresi dolan
    yokmuş gibidir, adım 8'de açmadan `gonderen_tanimsiz`. Katılan onay anında `son`'u yeniden denetler.
23. `tanisma` kartının `bag_id`'si imza açığından türemiyorsa adım 11 (`icerik_gecersiz`); adım 13 yalnız noktalar ve
    imza. Yeniden tanışmada kartın `imza_acik`'ı güvenilen kartınkiyle aynı olmalı (adım 14); başarıda güvenilen kart
    yenisiyle değişir ve durum ilk tanışmadaki gibi kurulur (`semalar` dahil).
24. Alıcının kendi özel anahtar işlemi başarısız olursa zarf tüketilmez, imleç durur, yeniden denenir; kalıcıysa kimlik
    yeniden üretilir (§6.7).
25. Güvenlik kodunun girdileri (rol, `tid`, `n`) bağla birlikte saklanır, yedeğe girmez; "Güvenlik kodu" menüsü kodu
    bunlardan yeniden hesaplar (§4).
26. `/vestiyer`: `koy` sınırı cihaz başına (bağlantı değil); `koy` denetim sırası ve aynı `zarf_id`'nin yeniden
    yollanması; `alici_bilinmiyor`'un kapsamı; bağ kimliği yenilenince eski kutunun silinmesi; 4 bekleyen çerçeve ve
    4 MiB okunmamış tampon aşımında `gecersiz_mesaj`; `welcome`'dan sonra her zaman `haber` (§10).
27. Güvenlik özeti: `sonuc.sira` ve `kota_asildi`'nın aynı kutuyu paylaşan gönderenlere sızdırdığı, QR açıkken kimliksiz
    özel anahtar işi (önerilen sınır), `al`'ın sınırsızlığı (§13).
28. `hpke_acilmaz` örneklerinde `pkRm`, `kaynak` ve `degisen` (§12).
