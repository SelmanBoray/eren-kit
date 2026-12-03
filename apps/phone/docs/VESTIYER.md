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

- JSON UTF-8'dir; JSON metninde BOM yoktur. Sayılar tam sayıdır (kesir ve üs yazılmaz), 0 ≤ x ≤ 2^53−1. `*_ms` alanları
  Unix epoch milisaniyesidir.
- İkili alanlar **standart base64, dolgulu ve kanonik**dir (RFC 4648 §4): yalnız `A-Z a-z 0-9 + /`, sonda en çok iki
  `=`, boşluk ve satır sonu yok, kullanılmayan son bitler sıfır. Kural: çözülüp yeniden kodlanınca aynı metin
  çıkmalı; çıkmıyorsa alan geçersizdir. (Swift'in `Data(base64Encoded:)`'ı ve Java'nın `Base64.getDecoder()`'ı bunu
  denetlemez; yeniden kodlayıp karşılaştırın.)
- Hex küçük harftir. `bag_id`, `zarf_id`, `pc`, `yuva`: 32 hex. `tid`, `kutu_id`: 16 hex.
- **Metin** alanı: sınır UTF-16 birimidir; denetim karakteri (U+0000-U+001F, U+007F-U+009F) ve eşsiz vekil içermez
  (satır sonu da yasaktır). `kod` = `^[a-z_]{1,32}$`. `tarih` = takvimde var olan `YYYY-MM-DD`. `saat` = `HH:MM`
  (00:00-23:59).
- **Katı** nesne: bilinmeyen alan → geçersiz. Kart, QR, zarf ve `/vestiyer` çerçeveleri katıdır. **Hoşgörülü** nesne:
  bilinen alanlar türüne ve sınırına uymalı, bilinmeyen alan yok sayılır. İçerik ve görünüm gövdeleri hoşgörülüdür
  (telefon iPad uygulamasından hızlı güncellenir).
- Aynı adlı iki üye taşıyan JSON nesnesi üretilmez; alıcının buna tepkisi tanımsızdır (vektör yok).
- **İmzalı ve özetlenen metinler** satırların tek `\n` (0x0A) ile birleşimidir, sonda satır sonu yoktur; kullanılan
  bayt dizisi metnin UTF-8'idir. Satırlar **çözülmüş değerlerden** kurulur, ham JSON baytlarından değil: tam sayı en
  kısa ondalık yazımıyla (`1796295600000`), base64 alanı zarftaki metniyle. Hiçbir alan `\n` içeremez (şema), bu
  yüzden birleşim tek anlamlıdır. Her metin kendine özgü bir önek satırıyla başlar; bir bağlamın imzası ötekinde
  geçmez.
- İmza: **ECDSA P-256 + SHA-256, DER** (8-72 bayt, `0x30` ile başlar), base64. Alıcı yüksek ve düşük S'yi kabul eder
  (`imzalar` vektöründe ikisi de var). CryptoKit: `P256.Signing.ECDSASignature(derRepresentation:)`,
  `isValidSignature(_:for:)` (SHA-256'yı kendisi alır). Java: `Signature.getInstance("SHA256withECDSA")`.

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
- **Ömür:** uygulama silinene ya da kullanıcı "Bağ kimliğini sıfırla" diyene dek. PC eşleşmesini kaldırmak silmez;
  yedekten geri yüklenen cihaz yeniden tanışır (istenen davranış).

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

`a`, `b` iki `bag_id`; `m` = sözlük sırasıyla küçüğü + `\n` + büyüğü. `s = SHA-256(UTF-8("eren-turne-sas-v1\n" + m))`.
Kod = `s`'in ilk 4 baytının büyük sonlu işaretsiz değeri mod 100 000 000, 8 haneye soldan sıfırla; "1234 5678"
biçiminde gösterilir. İki cihaz aynı kodu gösterir. Vektör: `guvenlik_kodu`.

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

Hepsi geçince: kullanıcıya etiketi ve güvenlik kodunu (§4) göster, onaylat. Onayda:

1. Tanıtanın kartını güvenilenlere **`bekliyor`** durumunda, `tid`'iyle yaz (§8).
2. `kanit` = base64(HMAC-SHA256(anahtar = `sir`'ın 16 baytı, ileti = UTF-8(`"eren-turne-tanisma-v1\n" + tid + "\n" +
   tanitan_bag_id + "\n" + katilan_bag_id`))).
3. `tanisma` içeriğini (§7) tanıtana zarfla yolla; zarf kalıcı giden kuyruğa girer.
4. `tid`'i ve `sir`'ı `tanisma_tamam` gelene ya da `son` geçene dek sakla. `tanisma_tamam` gelince bağ kurulur, `sir`
   silinir. Süre dolarsa kart güvenilenlerden çıkar: "Telefondan yanıt gelmedi. Telefonda kod ekranı açık mıydı?"

**Tanıtan** (telefon) `tid`'i, `sir`'ı ve `son`'u bekleyen tanışma olarak tutar; `tanisma` zarfını §6.7'deki sırayla
açar (kart, kartın sahibi = gönderen, zarf imzası bu kartla, `tid` bekliyor ve `son` geçmemiş, `kanit`). Hepsi tutunca
`tid`'i **tüketir** (ikinci `tanisma` aynı `tid`'le geçmez), katılanı `bagli` yazar (taban = içeriğin `sira`'sı, §8),
`tanisma_tamam` yollar, hemen ardından bütün görünümleri ve bir `dizin` yollar ve "{etiket} bağlandı. Güvenlik kodu
1234 5678." gösterir. Tutmayan `tanisma` sessizce atılır (yalnız kodu sayılır).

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
tanıtan olarak beklediği tanışmalar; gönderen başına işlenmiş `zarf_id`'ler; şimdi. İlk tutmayan adım kodu verir.

| # | Adım | Kod |
|---|---|---|
| 1 | JSON nesnesi değil, boy aşıyor | `yapi_bozuk` |
| 2 | `v` sayı ve 1 değil | `surum_desteklenmiyor` |
| 3 | Katı şema, sınırlar, kanonik base64, `gonderen` ≠ `alici` | `yapi_bozuk` |
| 4 | `alici` kendi `bag_id`'si değil | `alici_degil` |
| 5 | `olusma_ms` > şimdi + 1 gün ya da < şimdi − 30 gün | `zaman_disi` |
| 6 | Gönderen güvenilenlerde: imza onun kartıyla tutmuyor | `imza_gecersiz` |
| 7 | Gönderen güvenilenlerde: bu `zarf_id` bu gönderenden işlenmiş | `yinelenen` |
| 8 | Gönderen güvenilmiyor ve bekleyen tanışma yok (açmadan) | `gonderen_tanimsiz` |
| 9 | HPKE açılmıyor (nokta eğri dışında, etiket tutmuyor) | `cozulemedi` |
| 10 | Çerçeve (§6.3) | `cerceve_bozuk` |
| 11 | `J` katı UTF-8 değil, BOM ile başlıyor, JSON nesnesi değil; `v` ≠ 1, `tur` `kod` değil, `sira` 1..2^53−1 değil; bilinen türse o türün alanları (§7) | `icerik_gecersiz` |
| 12 | Gönderen güvenilmiyor ve `tur` ≠ `tanisma` | `gonderen_tanimsiz` |
| 13 | `tanisma`: içindeki kart geçerli değil | `kart_gecersiz` |
| 14 | `tanisma`: `kart.bag_id` ≠ `gonderen` | `tanisma_gecersiz` |
| 15 | `tanisma`, gönderen güvenilmiyor: zarf imzası içindeki kartla tutmuyor | `imza_gecersiz` |
| 16 | `tanisma`: `tid` bekleyenlerde değil ya da `son` geçmiş; `kanit` tutmuyor | `tanisma_gecersiz` |

`tanisma` denetimleri (13-16) gönderen güvenilse de uygulanır (yeniden tanışma). Hepsi tutarsa içerik durum
makinesine (§8) gider. **Hata hangisi olursa olsun** içerik gösterilmez ve saklanmaz, yalnız kod sayılır; zarf
teslim alınmış sayılır (imleç ilerler, kutu tıkanmaz).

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
| `tanisma_tamam` | tanıtan → katılan | `tid` | `tanisma_tamam` |
| `yetenek` | herhangi | `semalar`: liste değişince | `yetenek` |
| `gorunum` | telefon → ekranlı cihaz | `yuva_adi` (`^[a-z0-9/_-]{1,64}$`), `sema` (`^[a-z0-9-]{1,32}$`), `uretim_ms`, `veri_son_ms` (ms ya da `null`), `govde` (JSON nesnesi, §9) | `yuva_adi` |
| `gorunum_sil` | telefon → | `yuvalar` ([yuva adı] 1-64) **ya da** `hepsi: true` (yalnız biri) | `tek/<zarf_id>` |
| `dizin` | telefon → | `yuvalar` ([yuva adı] ≤ 64, tekil): bu alıcı için şu an var olan bütün yuvalar | `dizin` |
| `tazele_iste` | iPad → telefon | (yok) | `tazele_iste` |
| `ayrilma` | herhangi | (yok): bağ kaldırıldı | `ayrilma` |

Görünüm yuva adları: `kulis/gun/<tarih>` (bugün ve önceki 13 gün), `kulis/hafta/<pazartesinin tarihi>` (bu ve geçen
hafta), `kulis/genel`, `ezber/sayfa`.

**Telefonun yükümlülükleri:** bağ kurulunca, her saatlik işin sonunda ve her silmeden sonra, o alıcıya yolladığı
görünümlerden sonra bir `dizin` yollar (seçici düşürülen bir silmeyi sonraki `dizin` onarır, §8). Silme kalıcı
kuyruğa girer ve ilk bağlantıda her şeyden önce gider. Her alıcıya o alıcının `semalar` listesindeki en yeni uygun
şemayla yollar.

## 8. Alıcı durum makinesi

Gönderen başına kalıcı durum:

| Alan | Anlamı |
|---|---|
| `durum` | `bekliyor` (katılan, `tanisma_tamam` bekliyor; `tid` tutar) ya da `bagli` |
| `taban` | Bu sıraya kadar (dahil) gelen her içerik eskidir: bağ kurulurken konur (önceki bir bağın zarfları geçmez) |
| `dizin` | `{sira, yuvalar}`: son `dizin` ya da `gorunum_sil{hepsi}` (= boş liste); başta `{0, []}` |
| `son_sira[yuva]` | Yuvada uygulanmış son sıra (görünüm ya da silme; silme bir mezardır) |
| `gorunumler[yuva]` | Saklanan görünüm (ve sırası) |

Kurallar (her adımın sonucu: `uygulandi`, `yok_sayildi` ya da `gonderen_tanimsiz`; `turne-alici.json`):

| Durum / içerik | Kural |
|---|---|
| Gönderen yok, `tanisma` (tanıtan, §6.7'den geçmiş) | `bagli` yaz, `taban` = `sira` |
| Gönderen yok, başka tür | `gonderen_tanimsiz` |
| `bekliyor`, `tanisma_tamam` ve `tid` tutuyor | `bagli`, `taban` = `sira` |
| `bekliyor`, başka her şey | Yok say |
| `bagli`, `sira` ≤ `taban` | Yok say |
| `gorunum` | `sira` > `son_sira[y]` **ve** değil (`sira` < `dizin.sira` ve `y` ∉ `dizin.yuvalar`) ise sakla (eskisinin yerine), `son_sira[y]` = `sira`; değilse yok say |
| `gorunum_sil{yuvalar}` | Her `y` için `sira` > `son_sira[y]` ise görünümü sil, `son_sira[y]` = `sira`. Uygulandı |
| `gorunum_sil{hepsi}`, `dizin` | `sira` < `dizin.sira` ise yok say. Değilse `dizin` = `{sira, yuvalar}` (`hepsi`'de boş); listede olmayan ve `son_sira[y]` < `sira` olan her yuvanın görünümünü sil, `son_sira[y]` = `sira` |
| `ayrilma` | Gönderenin bütün görünümlerini ve durumunu sil, kartını güvenilenlerden çıkar; ekranda "{etiket} bağı kaldırdı; sayfaları silindi." |
| `tanisma` (bağlıyken, §6.7'den geçmiş) | Durumu sıfırla: `bagli`, `taban` = `sira` |
| `tanisma_tamam` (bağlıyken), bilinmeyen tür | Yok say |
| `yetenek`, `tazele_iste` | Uygulandı (görünüm deposu değişmez; tanıtan `semalar`'ı saklar, `tazele_iste`'de bir sonraki işte hepsini yollar) |

- `hepsi` ve `dizin` yalnız **kendi sırasından eski** görünümleri siler: telefonun silmeden sonra yolladığı ama daha önce
  varmış görünüm kalır.
- Bir zarfın işlenmesi (durum + görünüm + işlenmiş `zarf_id`) tek kalıcı işlemde yazılır; yazılmadan vestiyer imleci
  ilerlemez (§10).
- iPad'de 30 günden eski `kulis/gun/*` görünümleri kendiliğinden silinir. Görünümler Uygulama Desteği dizininde,
  yedekten hariç (`isExcludedFromBackup`), `NSFileProtectionCompleteUntilFirstUserAuthentication` ile saklanır.
- iPad'in bağ durumları (ekran): `yok` → `okutuluyor` → `onay` → `yollaniyor` (PC'ye ulaşılamazsa kuyrukta) →
  `yanit_bekleniyor` (en çok 10 dk; durum makinesinde `bekliyor`) → `bagli`; `bagli` → kullanıcı kaldırır (`ayrilma`
  yollar) ya da `ayrilma` gelir → `yok`.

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
istek yollanmaz; servis bağlantı başına en çok 4 bekleyen çerçeve kabul eder. Yukarı çerçeve en çok 512 KiB
(`mesaj_cok_buyuk`). Bütün çerçeveler `v: 1` ve `type` taşır ve katıdır; `v` sayı ve 1 değilse `protokol_uyumsuz`,
şemaya uymuyorsa `gecersiz_mesaj`. Yolu bilmeyen (eski) servis yükseltmeyi HTTP 404 ile reddeder: "PC'deki servis bu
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
(bir `bag_id` aynı anda tek `device_id`'ye bağlıdır). Bağlantının kutusu bu `bag_id`'nin kutusudur.

**Çerçeveler:**

| Yön | `type` | Alanlar | Not |
|---|---|---|---|
| ↑ | `koy` | `istek_id` (`^[A-Za-z0-9_-]{1,32}$`), `yuva` (32 hex), `zarf` (§6, katı) | Alıcı `zarf.alici`'dir. `zarf.gonderen` bağlantının `bag_id`'si değilse ya da zarf §6.1'e uymuyorsa `sonuc{zarf_gecersiz}`. Aynı (alıcı, gönderen, yuva) için teslim edilmemiş zarfın yerine geçer |
| ↑ | `al` | `kutu_id` (16 hex ya da `null`), `sonra_sira` (0..2^53−1), `azami`? (1..100) | `kutu_id` tutuyorsa `sonra_sira`'ya kadar olanlar teslim alınmış sayılır ve silinir |
| ↑ | `geri_al` | `istek_id`, `alici`? (32 hex), `yuva`? (32 hex) | Bu bağlantının `bag_id`'siyle bırakılmış, teslim edilmemiş zarfları siler |
| ↓ | `sonuc` | `istek_id`, `ok`, `sira`? (`koy`), `silinen`? (`geri_al`), `code`? (`ok` yanlışken var, doğruyken yok) | Bağlantı kapanmaz |
| ↓ | `kutu` | `kutu_id`, `zarflar` [{`sira` ≥ 1, `yuva`, `konma_ms`, `zarf` (JSON nesnesi)}] ≤ 100, `son_sira`, `devami` | `al` yanıtı; `sira` kesin artan ve ≤ `son_sira`; zarfların JSON toplamı ≤ 768 KiB |
| ↓ | `haber` | `son_sira` | İstenmeden gelir: kimlikten sonra, kutuya zarf düşünce, en çok 2 s'de bir |
| ↓ | `error` | `code` | Ardından kapanış |

`kutu.zarflar[].zarf` çerçeve düzeyinde yalnız bir JSON nesnesidir: her biri §6.7 ile ayrıca açılır; bozuk bir zarf
çerçeveyi geçersiz kılmaz ve imleci tıkamaz. Alıcı `kutu`'daki `sira`, `yuva` ve `konma_ms`'e göre hiçbir karar vermez
(yalnız imleç); güvenlik kararları zarfın kendisindendir.

**İmleç.** İstemci kalıcı olarak `(kutu_id, imlec)` tutar, başta `(null, 0)`. `welcome.kutu_id` saklanandan farklıysa
`imlec = 0`. Döngü: `al{kutu_id, sonra_sira: imlec}` → `kutu`; zarfları sırayla aç ve işle (§6.7, §8), kalıcı yaz;
`imlec = kutu.son_sira` yaz; `zarflar` boş ve `devami` yanlışsa dur. `sonra_sira` servisin sayacını aşarsa ya da
`kutu_id` tutmazsa servis hiçbir şeyi onaylamaz ve baştan verir.

**Servisin sınırları:** alıcı başına teslim edilmemiş en çok 2 000 zarf ve 32 MiB; teslim edilmeyen zarf 30 gün sonra
silinir; `koy` bağlantı başına dakikada 60. Cihazın ajanda eşleşmesi kaldırılınca eşlemesi ve kutusu silinir.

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

`sonuc.code` (bağlantı kapanmaz): `alici_bilinmiyor` (alıcı bu PC'de bağlı değil: kuyrukta tut, günde bir dene, 7 günde
düşür), `kota_asildi` (1 saat sonra), `zarf_gecersiz` (kalıcı: at), `cok_sik` (1 dk sonra). Yeniden bağlanma: 1 s, 2 s,
4 s ... en çok 60 s, ±%20.

Zarf açma kodları (§6.7) ve QR kodları (§5) ağa gitmez; yalnız sayılır ve gerekirse ekranda söylenir.

## 12. Vektörler

Hepsi `apps/phone/protocol/vektorler/` altında, UTF-8 JSON; düzyazı ayrıştırmadan okunur. Her dosyanın `surum`'u ve
`aciklama`'sı vardır. Kodlama: kablodaki alanlar kablodaki gibi (base64 metin); özel anahtarlar ham 32 baytlık skaler,
base64 (`P256.*.PrivateKey(rawRepresentation:)`); `hpke` bölümleri CFRG dosyasının alan adları ve hex'iyle.

| Dosya | İçerik | Sınama |
|---|---|---|
| `kaynak/cfrg-hpke-p256-sha256-aes256gcm.json` | CFRG HPKE vektör dosyasından bu takımın tek kaydı (kaynak adresi ve SHA-256'sı içinde) | DeriveKeyPair, Encap/Decap, KeySchedule, üç şifreleme |
| `turne-kripto.json` | `test_kimlikleri` (özel/açık anahtarlar, `bag_id`, kart), `pc`, `bag_id`, `kartlar` (geçerli ve tek tek bozuk), `hpke` (ara değerlerle), `hpke_acilmaz`, `cerceve`, `kanit`, `guvenlik_kodu`, `yuva`, `imza_metinleri`, `imzalar` (yüksek/düşük S), `noktalar`, `base64` | Hepsi |
| `turne-zarf.json` | `baglamlar` (iPad ve telefon) + `ornekler` [{`ad`, `baglam`, `gorulen`?, `bekleyen_tanismalar`?, `ham`, `sonuc`: `acildi` + `icerik` ya da `hata` + `kod`}] | Zarf açma, her adım |
| `turne-qr.json` | `baglam` + `ornekler` [{`ad`, `ham`, `gecerli`, `kod`? ya da `tanitan_bag_id`, `guvenlik_kodu`, `tid`}] | QR okuma |
| `turne-gorunum.json` | `ornekler` [{`ad`, `sema`, `tam_ornek`, `govde`, `beklenen` {`bilinen`, `okunur`, `bolumler`}, `kati_gecerli`}] | Görünüm çözücü; ekranlar tam örneklerle |
| `turne-alici.json` | `senaryolar` [{`ad`, `kendi`, `baslangic`, `adimlar` [{`gonderen`, `icerik`, `sonuc`}], `son_durum`}] | Durum makinesi (durum biçimi §8; listeler sıralı) |
| `vestiyer-mesaj.json` | `yukari`, `asagi` [{`ad`, `ham`, `gecerli`, `tur`? ya da `kod`}], `imza` {`metinler`, `ornekler`} | Çözücü ve kodlayıcı |

Vektörleri bir başvuru gerçeklemesi üretir (`apps/phone/protocol/test/turne/`, Node; yalnız sınama içindir, sözleşme ona
dayanmaz). Üretim belirlenimcidir (RFC 6979 imzaları, etiketten türeyen anahtarlar); `npm test` dosyaların üreticiyle
bayt bayt aynı olduğunu, her vektörün tutarlı olduğunu ve başvurunun CFRG ve RFC 6979 A.2.5 vektörlerini tuttuğunu
sınar. Yeniden üretmek: `apps/phone/protocol` içinde `node test/turne/uret.ts`.

## 13. Güvenlik özeti

- **PC (vestiyer) neyi görür:** gönderen ve alıcı `bag_id`'leri, zamanlar, 1 KiB'a yuvarlanmış boylar, opak yuva
  kimlikleri, kartlar. İçeriği, yuvanın anlamını ve şemayı görmez.
- **PC ne yapabilir, ne olur:** zarfı düşürebilir ya da 30 güne dek geciktirebilir (görünüm yaşı `uretim_ms` ile
  gösterilir; eski bir sayfa yeni görünemez). Yeniden oynatırsa `yinelenen` ya da `sira` kuralı etkisiz kılar. Sırayı
  bozarsa `sira` kuralları doğru sonucu verir. Zarfı başka alıcıya ya da başka bağa taşırsa `alici_degil`, imza ya da
  `info` tutmaz. Silmeyi seçici düşürürse bir sonraki `dizin` onarır; bütün `dizin`'leri düşürürse sayfalar bayatlar
  ve ekran bunu söyler. Önceki bir bağın zarflarını yeni bağa sokamaz (`taban`). Zarf üretemez, değiştiremez, açamaz.
- **Tanışma:** QR yüz yüze okunur, PC `sir`'ı görmez. QR'ın fotoğrafını çeken biri 10 dakika içinde ve aynı PC'ye
  eşleşmiş bir cihazdan tanışmayı deneyebilir; telefonun bağlantı sonrası gösterdiği güvenlik kodu bunu ortaya çıkarır.
- **Bilinen sınırlar:** HPKE temel kipi göndereni doğrulamaz; doğrulama zarf imzasıyladır. AES-GCM anahtar
  bağlayıcı değildir; zarfın tek alıcısı olduğu için bu bir açık doğurmaz. Kaybolan bir iPad'deki eski sayfalar
  uzaktan silinemez.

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
