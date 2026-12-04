# Özet kanalı (`/ozet`): sözleşme

"Eren de okusun" anahtarı açıkken eşleşmiş ajanda uygulaması (telefon) önceki günün **türetilmiş özetini** PC'ye bu
yoldan yollar ve PC'deki asistanın yazdığı notları buradan çeker. Telefondan PC'ye veri taşıyan tek kanal budur ve
yalnız kullanıcının açık rızasıyla çalışır; `/gozlem` yine yukarı veri taşıyamaz. Bu belge istemciyi servis kodunu
okumadan yazmaya yeter. Tasarım ve gerekçe: `apps/ajanda/tasarim/EZBER.md` §5, §6. Şemalar:
`apps/phone/protocol/src/ozet.ts`. Vektörler: `apps/phone/protocol/vektorler/ozet-mesaj.json` (biçim aşağıda
"Vektörler").

## Kararlar

- Ayrı yol ve ayrı sürüm: `ws://<PC'nin Tailscale adresi>:<servis portu>/ozet`, `OZET_SURUMU` = 1. `/gozlem`'den ve
  `/ajanda`'dan bağımsızdır: özet ajanda eşitlemesine, sohbet geçmişine ve `eren.db`'ye girmez.
- Rıza cihaz başınadır ve PC'de saklanır. PC, anahtarı kapalı (ya da hiç açılmamış) cihazdan gelen `ozet`'i diske
  hiçbir şey yazmadan `error{kapali}` ile reddeder. Rızayı açan **tek** şey bu kanaldaki `ayar{acik:true}`'dur:
  eşleşme, `/gozlem` ya da `/ajanda` çerçevesi rıza açmaz.
- Özet şeması kapalıdır: yalnız aşağıdaki alanlar, hepsi sınırlı; bilinmeyen alan `gecersiz_mesaj` + kapanış. İleti
  metni, arama sorgusu, pencere başlığı, koordinat, video ve parça adı, ajanda kayıtları ve 15 dakikadan ince zaman
  için alan yoktur.
- Yeni eşleştirme yok: `/ajanda` için eşleşmiş cihaz (kapsam `ajanda`) aynı `device_id` ve aynı P-256 anahtarıyla
  gelir; PC'nin açık anahtarı eşleşmedeki `pair_result.server_public_key`'dir. Sohbet uygulamasının cihazı bu yolu
  açamaz. Bağlantı `ws://`'dir; şifrelemeyi Tailscale sağlar.

## Bağlantı ve kimlik

1. Telefon bağlanır ve 10 saniye içinde kimliğini bitirir; bitmezse `error{zaman_asimi}` + kapanış.
2. ↑ `hello{v:1, type:"hello", device_id, client_nonce}`.
3. ↓ `auth_challenge{v:1, type:"auth_challenge", server_nonce, server_signature}`. Telefon `server_signature`'ı
   PC'nin açık anahtarıyla `rol = "pc"` metni üzerinde doğrular; tutmazsa bağlantıyı kapatır ve hiçbir şey yollamaz.
4. ↑ `auth_response{v:1, type:"auth_response", signature}`: `rol = "telefon"` metninin imzası.
5. ↓ `welcome{v:1, type:"welcome", acik, saglayici, son_ozet_gunu, son_not_sira, ay_okuma, ay_siniri, okuma,
   server_time_ms}`.

İmza metni (`ozetKimlikImzaMetni`): yedi satır tek `\n` ile birleşir, sonda satır sonu yok; imzalanan bayt dizisi
metnin UTF-8 hâli; imza ECDSA P-256 + SHA-256, DER, standart base64.

```
eren-ozet-auth-v1
<rol: telefon | pc>
kanal:ozet
kapsam:ajanda
<device_id>
<client_nonce>
<server_nonce>
```

Önek ve `kanal:` satırı öteki kanallarınkinden farklıdır: `/gozlem` ya da `/ajanda` imzası burada geçmez. Servis
denetimleri sırasıyla: uzak adres Tailscale aralığında ve PC'nin kendisi değil (`ip_uyusmuyor`), cihaz kayıtlı
(`cihaz_bilinmiyor`), kapsamı `ajanda` (`kanal_desteklenmiyor`; sunucu imzası üretilmeden), imza (`imza_gecersiz`),
bağlantının adresi eşleşmedeki adres (`ip_uyusmuyor`). Kimlik sonrası her çerçeve geldiğinde ve sıradaki her iş
başlamadan önce cihaz kaydı taze okunur; eşleşme kaldırılmışsa `cihaz_bilinmiyor` + kapanış, iş yapılmaz (ayrıca 2
saniyelik yoklama).

**Taşıma (istemci kuralı).** `/gozlem` ile aynı: `permessage-deflate` istenmez; gelen mesaj 1 MiB'ı aşarsa ya da
okunmamış mesaj 4'ü geçerse istemci bağlantıyı keser. Servis her yukarı çerçeveye en çok bir yanıt yollar; istenmeden
gelen tek çerçeve ret `error`'üdür ve ardından bağlantı kapanır. Telefon bir isteği yollar, yanıtını okur, sonra
sıradakini yollar.

## Çerçeveler

Bütün çerçeveler katıdır (bilinmeyen alan `gecersiz_mesaj`). `v` her çerçevede 1'dir.

### Yukarı (telefon → PC)

| `type` | Alanlar | Anlam | Yanıt |
|---|---|---|---|
| `hello` | `device_id`, `client_nonce` | Kimlik başlangıcı | `auth_challenge` |
| `auth_response` | `signature` | Kimlik | `welcome` |
| `ayar` | `acik: boolean` | "Eren de okusun" anahtarı | `tamam{islem:"ayar", acik}` |
| `ozet` | `gun: "YYYY-MM-DD"`, `govde` | Bir günün özeti; aynı gün yeniden gelirse öncekinin yerini alır | `alindi{gun}` ya da `error{kapali}` |
| `notlar_iste` | `sonra_sira: int ≥ 0`, `azami?: 1..50` | `sonra_sira`'dan sonraki notlar | `notlar` |
| `sil` | (alan yok) | Bu cihazın PC'deki özetlerini ve notlarını siler; anahtarı değiştirmez | `tamam{islem:"sil", acik}` |
| `yeniden_dene` | (alan yok) | Z12: durmuş okuma işini tek bir deneme için açar ("Okuma işi"); yalnız `welcome.okuma` `durdu` iken yollanır | `tamam{islem:"yeniden_dene", acik}` |

### Aşağı (PC → telefon)

| `type` | Alanlar |
|---|---|
| `auth_challenge` | `server_nonce`, `server_signature` |
| `welcome` | `acik` (PC'deki anahtar, bu cihaz için), `saglayici` (rıza metnindeki `{saglayici}`; bugün `"Anthropic"`), `son_ozet_gunu` (PC'deki en yeni özetin günü ya da `null`), `son_not_sira` (verilen son not sırası, yoksa 0), `ay_okuma`, `ay_siniri` (bu ay yapılan okuma ve aylık sınır), `okuma` (`hazir` · `durdu` · `ay_siniri`), `server_time_ms` |
| `alindi` | `gun`: özet kalıcı olarak yazıldı |
| `notlar` | `kayitlar[]` (sıra artan, her biri `son_sira`'yı aşmaz), `son_sira` (telefonun yeni imleci), `devami` (PC'de bundan sonra not var) |
| `tamam` | `islem: "ayar" \| "sil" \| "yeniden_dene"`, `acik` (PC'deki güncel anahtar). `yeniden_dene`'nin `tamam`'ı işin açıldığını söylemez: hâl sonraki `welcome.okuma`'dadır |
| `error` | `code` (aşağıda "Hatalar"); ardından bağlantı kapanır |

## Özet gövdesi (`ozet.govde`)

Telefonun yerel günüdür (`gun`); saatler o günün dakikasıdır (00:00 = 0, 24:00 = 1440). `kapsam` ve `kisaltildi` her
zaman vardır; öteki bölümler isteğe bağlıdır (kullanıcı özet ayarında bir bölümü kapattıysa ya da kaynak yoksa bölüm
hiç yazılmaz; boş liste de olur). Bütün sayılar tam sayıdır.

Ortak biçimler:

| Biçim | Kural |
|---|---|
| Ad | 1-48 UTF-16 birimi, tek satır: denetim (`Cc`), biçim (`Cf`, sıfır genişlikli ve yön karakterleri dahil), satır ve paragraf ayırıcı yok. Telefon adı bu kurala göre temizler ve kırpar; uymayan ad bütün özeti geçersiz kılar |
| Kod | `^[a-z][a-z0-9_]{0,31}$` |
| Gün | `YYYY-MM-DD`, gerçek takvim günü, 2000 ve sonrası |
| Saat15 | 0-1440, 15'in katı. Saat30: 0-1440, 30'un katı |
| Dk (süre) | 0-1440 |
| Adet | 0-1 000 000 |
| Alan adı | `/gozlem`'in alan deseni (`GOZLEM_ALAN_DESENI`): kayıt edilebilir alan, küçük harf ASCII, punycode; yol, sorgu, kapı, IP yok |

| Alan | Şema | EZBER.md §5.2 satırı |
|---|---|---|
| `kapsam` | en çok 11 × `{kaynak, oran}`; `kaynak` ∈ `ekran adim sarj ajanda medya bildirim konum saglik pc steam psn`, `oran` 0-100, 10'un katı | Kapsam |
| `telefon` | `{ekran_dk: Dk, uygulamalar: en çok 5 × {ad: Ad, dk: Dk}, ilk_dokunus: Saat15 \| null, son_dokunus: Saat15 \| null}` | Telefon |
| `medya` | `{kanallar: en çok 5 × {ad: Ad, dk: Dk}}`: kanal ya da sanatçı; video ve parça adı yok | Medya |
| `pc` | `{turler: en çok 16 × {tur: Kod, dk: Dk}, projeler: en çok 10 × {ad: Ad, dk: Dk}, commit: 0-10 000, alanlar: en çok 10 × {alan: Alan adı, ziyaret: Adet, dk: Dk \| null}}`; `dk` ölçülemediyse `null`. Arama sorgusu yok | PC |
| `yerler` | en çok 20 × `{ad: Ad, dk: Dk, bloklar: en çok 48 × {bas: Saat30, bit: Saat30}}`, `bas < bit`; adsız yer "adsız yer {n}". Koordinat yok | Yerler |
| `saglik` | `{uyku_bas, uyku_bit: -720..1440, 15'in katı \| null; adim: 0-200 000 \| null}`; uyku uçları özet gününün 00:00'ına göredir, önceki akşam eksidir (-60 = önceki gün 23:00) | Sağlık |
| `bildirimler` | `{uygulamalar: en çok 20 × {ad: Ad, adet}, konusmalar: en çok 5 × {ad: Ad, adet}}`; konuşma adı yerine kararlı takma ad ("konuşma 4") ya da kullanıcının verdiği ad | Bildirimler |
| `planlar` | en çok 20 × `{tarih: Gün, dk: Saat15 \| null, tur: Kod, yol: "kendiliginden" \| "fis", durum: "eklendi" \| "bekliyor" \| "onaylandi" \| "reddedildi" \| "geri_alindi", konusma: Ad \| null}` | Planlar (§4.9) |
| `ezber` | `{taze: en çok 30 × {tur, anahtar}, yanlis: en çok 50 × anahtar}`. `tur` ∈ `rutin.yer rutin.is yer.sure ilgi.medya ilgi.site ilgi.proje ilgi.oyun konusma ritim.uyanma ritim.yatma ritim.ilk_dokunus degisim`. Anahtar: bu türlerden biriyle başlar, ardından en çok 8 `:`'lı parça (parça 1-48, tek satır, `:` içermez), toplam en çok 160; hiçbir parçası `ilgi.arama` olamaz (büyük/küçük harf fark etmez; adın içinde "arama" harfleri, ör. "Karaman", geçebilir) | Ezber |
| `kisaltildi` | boolean: gövde sınıra sığmadığı için telefon listeleri kısalttı | §5.2 boyut kuralı |

Asla girmez (şemada alanı yok): ileti metni, koordinat, 15 dakikadan ince an, pencere başlığı, uygulamanın ajanda
kayıtları, arama sorguları (`ilgi.arama` maddesi ve aramaya dayanan anahtar dahil; §11 soru 4), video ve parça adı
(§11 soru 9), madde cümlesi (aşağıda "Tasarımdan sapmalar").

**Boyut.** `govde`'nin `JSON.stringify` çıktısı UTF-8'de en çok 16 384 bayt (`OZET_SINIRLARI.GOVDE_BAYT`;
`ozetGovdeBayti`). Telefon aşarsa listeleri alttan (tablodaki sırayla: önce `ezber`, sonra `planlar`, ...) kısaltır ve
`kisaltildi: true` yazar. Gün sonu kapsamı %10'un altındaysa telefon özeti hiç yollamaz (EZBER.md §5.2).

**Gün penceresi.** PC'nin UTC gününe göre 30 gün geriden 1 gün ileriye kadar olan `gun` kabul edilir; dışındaki
`gecersiz_mesaj` + kapanış alır ve yazılmaz. Telefon 7 günden eski bekleyen özeti zaten atar (EZBER.md §5.8). Pencere
telefonun yerel gününü her saat diliminde (UTC-12 … UTC+14) kapsar: "önceki gün" PC'nin UTC gününe göre en çok bir gün
geridedir. Pencere aynı zamanda bir cihazın PC'de tutabileceği özet sayısını sınırlar (en çok 32 gün dosyası).

## Rıza (`ayar`)

- Anahtar telefonda açılır kapanır (rıza penceresi EZBER.md §5.1); telefon değişikliği ilk bağlantıda `ayar` ile
  PC'ye yollar. PC değeri cihaz başına saklar ve her `ozet`'te diskten yeniden okur.
- **İstemci kuralı.** Her bağlantıda `welcome.acik` telefonun anahtarından farklıysa telefon, başka bir şey
  yollamadan önce kendi değerini `ayar` ile yollar (PC'deki alan silindiyse ya da yeniden kurulduysa rıza böyle
  geri gelir; kullanıcının telefondaki kararı kaynaktır). Anahtar kapalıyken telefon `ozet` yollamaz; PC yine de
  reddeder.
- `welcome.acik` `false` ve telefon anahtarı da kapalıysa telefon bağlanmak zorunda değildir (EZBER.md §6.4 e:
  kapalıyken `/ozet` bağlantısı hiç açılmaz). Yalnız kuyrukta `sil` ya da `ayar{false}` varsa bağlanır.
- `ayar`'ın kendisi hiçbir şey silmez. Hiç açılmamış cihaza `ayar{acik:false}` PC'de hiçbir dosya oluşturmaz.

## Notlar

`notlar_iste{sonra_sira}` → `notlar`. Not:

| Alan | Şema |
|---|---|
| `sira` | int ≥ 1; cihazın notları içinde tekil ve artan; silmeden sonra da sürer (yeniden 1'den başlamaz) |
| `an_ms` | PC'nin yazdığı an |
| `tur` | `"not"` (Ezber sayfasında "Eren'in notları") ya da `"oneri"` (fiş, Kalam notu "Eren önerdi") |
| `metin` | 1-600, düz metin; `\n` dışında denetim ve biçim karakteri yok. Telefon eylemsiz düz metin çizer: bağlantı, komut, numara tıklanmaz |
| `dayanak_gunler` | en çok 31 × Gün |
| `oneri` | yalnız ve her zaman `tur` `"oneri"` ise: `{baslik: 1-80 tek satır, tarih: Gün \| null, dk: 0-1439 \| null}` |

İstemci akışı: telefon imlecini (`sonra_sira`) kalıcı tutar; `welcome`'dan sonra `notlar_iste{sonra_sira: imleç}`
yollar, gelen notları `sira` ile tekilleştirip saklar, `imleç = son_sira` yapar ve `devami` `false` olana dek sürer
(sayfa en çok 50 not, en çok 128 KiB). İmleç PC'nin verdiği son sırayı aşıyorsa (PC'deki alan yeniden kuruldu) PC
baştan (0'dan) verir ve `son_sira` telefonun imlecinden küçük olabilir: telefon o zaman notları `(sira, an_ms)` ile
tekilleştirir ve imlecini `son_sira` yapar. Notlar anahtar kapalıyken de çekilebilir (PC'de duruyorsa); yeni not
yalnız anahtar açıkken yazılır.

## Silme

| Olay | PC'de ne gider | Ne kalır |
|---|---|---|
| `sil` | `gelen\` (bütün özetler), `notlar.jsonl`, yarım yazım artıkları: dosyalar diskten silinir; son okunan özetin özü (sha256); okuma oturumlarının dökümleri (varsa, oturum kimliğiyle `~\.claude\projects\` altında aranır) | `durum.json` (anahtar, son not sırası, okuma sayaçları, dökümü aranacak oturum kimlikleri) |
| `eren ozet sil` (PC'de, servis çalışsa da çalışmasa da) | Her cihaz alanında `sil`'in sildiği her şey | `sil` ile aynı |
| `eren ozet sil --hepsi` | Bunlar + her alanın `durum.json`'ı (anahtar, sayaçlar) | Hiçbir şey; ama anahtar telefonda açık kalır: telefon sonraki bağlantıda `ayar{acik:true}` yollar ve okuma yeniden başlayabilir. Aylık sayaç sıfırlanır |
| `ayar{acik:false}` | Hiçbir şey (EZBER.md §5.7: silme ayrı seçimdir ve kapatma penceresinde işaretli gelir) | Her şey; ama anahtar kapalıyken PC özet kabul etmez, not yazmaz ve okuma yolu (Z12) özet göremez |
| Eşleşme kaldırıldı (`eren cihaz kaldir`) | Cihazın bütün alanı, `durum.json` dahil (açılışta ve saatlik bakımda: kaldırmadan sonra en çok bir saat diskte kalır, ama hiçbir bağlantı ona ulaşamaz) | Hiçbir şey; yeniden eşleşen cihaz PC'den yeni bir `device_id` alır, yani yeni ve rızasız bir alanla başlar |
| 30 gün | O günden eski `gelen\<gün>.json` (her yazımda ve saatlik bakımda) | Notlar (en çok 2 000, eskisi düşer) |

- Kapatma akışı (EZBER.md §5.7): telefon `ayar{acik:false}`, kullanıcı seçtiyse ardından `sil` yollar ve her birinin
  `tamam`'ını bekler. PC'ye ulaşılamıyorsa istekler kalıcı kuyruğa girer ve ilk bağlantıda yollanır.
- `sil` tekrarı zararsızdır (`tamam` döner). Çökmeye dayanıklıdır: PC önce silme işaretini yazar, sonra dosyaları
  siler, sonra işareti kaldırır; yarıda kalırsa işaret dururken özet kabul edilmez, notlar verilmez (`notlar` boş
  döner) ve bakım silmeyi bitirir. Silme yarıda `ic_hata` aldıysa telefon `sil`'i kuyrukta tutar ve yeniden yollar.
- Sağlayıcıya (asistanın modeline) ulaşmış olanı hiçbir silme geri alamaz; uygulama bunu rıza ve kapatma metninde
  söyler.
- Süren bir okuma (Z12) `sil` ile durdurulmaz: oturum sonuna dek (en çok 10 dk) çalışır, ama notları yazılmaz
  (deneme kaydı silindi, dayanak özet yok) ve dökümü sonra silinir. Özet o oturumun ilk isteğiyle zaten sağlayıcıya
  gitmiştir.
- `eren ozet sil [--hepsi]` (`server/src/ozet-sil.ts`, kurulu güncel sürümden çalışır): servis aynı anda yazıyorsa
  silmeden sonra alanları yeniden tarar, en çok üç kez tekrarlar; yine de özet ya da not kalırsa 1 ile çıkar ve
  yeniden çalıştırılmasını ister. Çıktıya yalnız sayılar yazılır. Kabuktaki veri kökü servisin kalıcı ortamındakinden
  farklıysa hiçbir şeye dokunmaz.

## Sınırlar

| Sınır | Değer | Aşılınca |
|---|---|---|
| Yukarı çerçeve | 20 480 bayt (`OZET_AZAMI_CERCEVE.YUKARI`; kimlikten önce toplam 16 KiB) | taşıma kapanışı 1009 |
| Aşağı çerçeve | en çok 160 KiB (`ASAGI`) | — |
| Gövde | 16 384 bayt | `gecersiz_mesaj` |
| Sırada bekleyen iş (bağlantı başına) | 4 | `gecersiz_mesaj` |
| Okunmamış gönderim tamponu | 1 MiB | `gecersiz_mesaj` |
| `ayar` + `sil` + `yeniden_dene` (bütün bağlantılar) | dakikada 10 | `gecersiz_mesaj`, uygulanmaz |
| `ozet` (cihaz başına; yeniden bağlanmak sıfırlamaz) | saatte 24 | `gecersiz_mesaj`, yazılmaz |

## Hatalar

`error{code}` sonrası servis bağlantıyı kapatır. Kodlar (`OZET_KANAL_HATALARI`): `HATA_KODLARI`'nın altkümesi ve
yalnız bu kanala özgü `kapali`.

| `code` | Ne zaman | WebSocket kapanışı | Telefon ne yapar |
|---|---|---|---|
| `kapali` | anahtar PC'de bu cihaz için kapalı; özet yazılmadı | 1008 | "İstemci kuralı"na göre `ayar` yollar ya da anahtarı kapalı gösterir; özeti kuyrukta tutar |
| `protokol_uyumsuz` | `v` 1 değil | 1002 | "PC servisi güncel değil" |
| `gecersiz_mesaj` | şemaya uymayan ya da bilinmeyen çerçeve; gün penceresi dışı; bir sınır aşıldı | 1008 | hata (istemci hatası). Telefon her özeti yollamadan önce aynı şemayla denetler ("Vektörler"); yerelde geçerli bir özete gelen `gecersiz_mesaj` sınır ya da gün penceresidir: özet kuyrukta kalır, sonraki bağlantıda yeniden denenir (7 gün kuralı yine geçerli) |
| `mesaj_cok_buyuk` | çözücü sınırı | 1009 | hata |
| `zaman_asimi` | 10 sn'de kimlik bitmedi | 1008 | sonra yeniden dene |
| `ic_hata` | PC'de disk ya da iç hata | 1011 | sonra yeniden dene; özet kuyrukta kalır |
| `yetkisiz` | kimlikten önce iş çerçevesi, sırasız çerçeve | 1008 | hata |
| `imza_gecersiz` | imza tutmadı | 1008 | eşleşmeyi gözden geçir |
| `ip_uyusmuyor` | adres eşleşmedekiyle tutmuyor ya da Tailscale dışı | 1008 | "PC ile eşleşme adresi değişti" |
| `cihaz_bilinmiyor` | cihaz kayıtlı değil ya da kaldırıldı | 1008 | "PC ile eşleşmedi"; anahtar görünmez |
| `kanal_desteklenmiyor` | cihaz ajanda kapsamlı değil | 1008 | hata |

`/ozet` yolunu bilmeyen (eski) servis yükseltmeyi HTTP 404 ile reddeder: telefon "PC'deki servis bu özelliği henüz
tanımıyor." der (EZBER.md §5.8).

## PC'de saklama

`<veri kökü>\ozet\` altında cihaz başına bir alan; alanın adı cihaz kimliğinin özetidir (`c` + sha256'nın ilk 32
onaltılığı; kimlik dosya adına girmez):

```
ozet\c<32 onaltılık>\durum.json        anahtar, son özet günü, son not sırası, silme işareti, okuma sayaçları
ozet\c<32 onaltılık>\gelen\<gün>.json  {surum, gun, alindi_ms, govde}
ozet\c<32 onaltılık>\notlar.jsonl      satır başına bir not, sıra artan
```

Her yazım geçici dosyaya (`.yaziliyor`) yapılır, diske indirilir, sonra adına taşınır; Windows'ta dosya bir an
kilitliyse (virüs tarayıcısı, dizinleyici: EPERM/EBUSY) taşıma ve silme birkaç kez yeniden denenir, olmazsa işlem
`ic_hata` alır (rıza ya da silme sessizce düşmez; telefon yeniden yollar). Bağ izlenmez: `ozet\` ya da altındaki bir
dizin bağ (junction, sembolik bağ) ise hiçbir şey yazılmaz, okunmaz, silinmez. `durum.json` yoksa,
okunamıyorsa ya da başka cihazın kimliğini taşıyorsa anahtar kapalı sayılır ve bakım o alanı siler. Ajanda
deposundan (`eren.db`) ve Kulis günlüğünden (`kulis\`) ayrıdır.

## Mahremiyet

EZBER.md §5.3'ün dört değişmezi ve onları sabitleyen testler:

1. **Anahtar kapalıyken `ozet` diske hiçbir şey yazmadan `kapali` alır.** `server/test/ozet-uctan-uca.test.ts`
   "değişmez 1"; depo düzeyinde `ozet-depo.test.ts` ("rıza yokken ...", "okunamayan ya da başka cihazın durumu ...").
2. **Özet yalnız özet deposuna yazılır**: `eren.db`'ye, `kulis\`'e ve servis günlüğüne girmez; günlükte yalnız gün,
   bayt, kod ve cihaz kimliği (`ozet_alindi`, `ozet_ret`), hata için yalnız hata türü. `ozet-uctan-uca.test.ts`
   "değişmez 2", `ozet-kanal.test.ts` (iç hata metni), `ozet-depo.test.ts` ("günlüğe özet içeriği girmez").
3. **`/gozlem`'in şema testi ve `kulis-bagimlilik.test.ts` değişmeden geçer; Kulis modülü özete dokunmaz.**
   `ozet-bagimlilik.test.ts` "değişmez 3" (iki test); `/gozlem` kanalı özet çerçevesini `gecersiz_mesaj` ile reddeder
   (`ozet-kanal.test.ts`, `protocol/test/ozet.test.ts`).
4. **Özet deposunu yalnız `ana`, özet kanalını yalnız `gateway` içe aktarır; konuşma, asistan araçları, köprü ve
   işler aktarmaz.** `ozet-bagimlilik.test.ts` "değişmez 4": servisin bütün dosyalarının içe aktarma kapanışı (tip
   aktarması, tek tırnak ve dinamik aktarma dahil; kök listesi yok) özet deposuna, kanala, `ana`'ya, `gateway`'e ve
   özet diskini kurabilen `dis-dunya`'ya yalnız izinli dosyalardan ulaşır; adı dizgeyle kurulan aktarma
   (`import(ifade)`, `require`, `createRequire`, `eval`) ve özet klasörüne doğrudan dosya yolu yalnız izinli yerlerde
   geçer; denetimin kendisi bu yolların her biriyle sınanır. Z12 tek bir okuyucuyu bilerek açtı: okuma işi
   (`ozet-okuma.ts`, yalnız `ana` kurar) ve silme komutu (`ozet-sil.ts`, depoyu yalnız silmek için kurar; kimse onu
   içe aktarmaz). Okuma aracının sunucusu (`ozet-okuma-araci.ts`) yalnız `node:readline`'ı alır; içe aktarmasız
   kaçış yolları (yan etki aktarması, `process.getBuiltinModule`, `globalThis`, `eval`) da yasaktır ve denetimin
   kendisi bunlarla sınanır.

Ek olarak şemanın kapalılığı `protocol/test/ozet.test.ts`'te yapısından sabitlenir: her nesne katı, her dizi
sınırlı, her sayı tam sayı (koordinat sığmaz), her metin izinli kısa biçimlerden biri ve hiçbiri çok satırlı metin
kabul etmez; alan adlarında `metin`, `sorgu`, `baslik`, `enlem` ... yok; geçerli özetin her nesnesine eklenen bu tür
alan reddedilir.

**Şemanın sınırı (açıkça).** Şema bir metnin *ad* olduğunu kanıtlayamaz. Ad alanları (en çok 85 tane × 48) ve ezber
anahtarlarının parçaları (en çok 80 anahtar × 160) tek satırlık serbest metindir; bir ileti cümlesi ya da arama
sorgusu 48 karaktere sığarsa şema onu reddetmez. Şemanın verdiği güvence kapasitedir: çok satırlı metin, koordinat,
ince zaman serisi ve 16 KiB'ı aşan gövde taşınamaz; sayılar sınırlı tam sayılardır (gizli kanal olarak kapasiteleri
de sınırlıdır). "İleti metni ve arama sorgusu özete girmez" sözünü telefonun özet kurucusu tutar: adları yalnız
kendi kaynaklarından alır (uygulamanın görünen adı, medya oturumunun kanal/sanatçı alanı, PC'nin proje adı,
kullanıcının verdiği yer ve konuşma adı, kararlı takma ad) ve EZBER.md §6.4 (d) testi özet çerçevelerini sahte bir
mesajın ayırt edici parçası için tarar. Bu güvence telefonda sınanır, PC'de sınanamaz.

## Okuma işi (Z12)

**Durum: kurulu ama kapalı.** İş yalnız `ayar.local.json`'da `"ozet_okuma": true` iken kurulur (varsayılan `false`;
`docs/SERVIS.md` "Ezber"). İlk gerçek okumanın ölçümünden (maliyet, dökümün yeri, sağlayıcıya giden istek) önce
açılmaz. Kapalıyken `welcome.okuma` hep `hazir`, `ay_okuma` 0'dır ve hiçbir süreç başlamaz.

**Ne zaman.** Servis 10 dakikada bir yoklar; anahtarı açık cihazlar sırayla, aynı anda en çok bir okuma. Bir cihaz
için okuma şu kuralların hepsi tutarsa başlar (kurallar depodadır, `ozet-depo.ts` `okumaBaslat`; deneme başlamadan
`durum.json`'a yazılır, çökme ya da yeniden başlama fazladan okuma doğurmaz):

| Kural | Ayrıntı |
|---|---|
| Anahtar açık, silme işareti yok, süren deneme yok | — |
| İş durmamış | 3 ardışık hata işi durdurur (`welcome.okuma` `durdu`) |
| Aylık sınır | Her deneme sayılır, başarılı olsun olmasın (`ay_okuma`); sınır `ozet_okuma_ay_siniri` (1-31, varsayılan 31). Ay yerel saatle; kayıtlı ay geri gitmez |
| Günde bir başarılı okuma | PC'nin yerel günü; başarıdan sonra o gün yeni deneme yok |
| Saat | Yerel saat `ozet_okuma_saat`'ten (0-23, varsayılan 5) önce değil |
| Hata beklemesi | Başarısız denemeden sonra en az 1 saat |
| Yeni özet | En yeni okunabilir özet son okunandan kesin yeni gün olmalı ve içeriği (sha256) son okunandan farklı |

Bir günde en çok 3 hatalı deneme (sonra iş durur) ve `yeniden_dene` ile bir deneme daha: en kötü durumda günde 4
deneme, ayda en çok aylık sınır kadar.

**`yeniden_dene`.** Yalnız durmuş işi açar ve yalnız TEK deneme için: hata sayacı sınırın bir altına iner, o deneme
de başarısızsa iş yeniden durur. Cihaz başına günde (UTC) en çok bir kez açar; aynı gün ikinci istek hiçbir şey
değiştirmez. Durmamış işte de hiçbir şey değiştirmez: hata beklemesi, aylık ve günlük sınırlar kanaldan
atlatılamaz. Okumayı hemen başlatmaz; işin sonraki yoklamasında (en çok 10 dk) bütün kurallar yeniden denetlenir.
Yanıt her durumda `tamam{islem:"yeniden_dene"}`; telefon işin hâlini sonraki `welcome`'dan okur. Uyumluluk: eski
telefon bu çerçeveyi hiç yollamaz, değişen bir şey yok; yeni telefon onu yalnız `welcome.okuma` `durdu` iken
yollamalıdır: Z12'den eski servis `durdu` demez ve bilinmeyen çerçeveyi `gecersiz_mesaj` ile reddedip bağlantıyı
kapatır. Bu yüzden ayrı sürüm ya da yetenek alanı yoktur.

**Saat ve kesinti.** Saat geri alınırsa aynı gün yeniden okunmaz (son okuma günü geri gitmez); iki günden çok
ileride kalmış bir kayıt kilit olmaz (bugüne çekilir). Saat dilimi değişirse yerel gün kayabilir; aylık sınır yine
tutar. Okuma sırasında servis kapanırsa süren oturum kesilir ve hata sayılır; servis çökerse yarım deneme sonraki
açılışta hata sayılır, sayaç geri gelmez. Bilinen açık: çöken servisin başlattığı asistan süreci sonraki açılışta
öldürülmez (kimliği saklanmaz); kendi sonuna dek çalışır, sonucu atılır. `durum.json` bozulur ya da silinirse
alan kapalı rızayla yeniden kurulur ve sayaçlar sıfırdan başlar.

**Asistana ne gider (bir okuma).** Okumanın oturumu `claude -p`'dir (`ozet-okuma.ts` `okumaArgv`); istem yalnız
stdin'den gider (komut satırına, geçici dosyaya, günlüğe girmez):

1. Sistem istemi: sabit yönerge (`OKUMA_YONERGESI`; kişisel veri yok).
2. Kullanıcı iletisi: sabit görev metni ve rastgele kimlikli çitin içinde tek satır JSON:
   `{gun, ozet (özet gövdesi, en çok 16 KiB), gecmis_anahtarlar (son 14 gün, en çok 150 anahtar), yanlis (en çok
   100), onceki_notlar (son 20 not, her biri en çok 300 karakter, denetim ve biçim karakterleri temizlenmiş)}`.
   Toplam en çok 64 KiB; sığmazsa önce en eski günün anahtarları, sonra en eski not, sonra `yanlis` kısalır; özet
   hiç kısalmaz.
3. Tek aracın tanımı (`ezber_notu_yaz`, şeması ve kısa açıklaması).
4. Çalıştırıcının kendi eklediği (ölçüm 2026-12-04, claude 2.1.336, sahte yerel API): sürümünü taşıyan bir fatura
   başlığı satırı ve bir kimlik satırı (sistem isteminde); bir ortam bloğu (çalışma dizini `C:\Windows`, git deposu
   değil, platform, kabuk, işletim sistemi sürümü, model adı, tarih); istek üst verisi (çalıştırıcının kendi cihaz
   özeti ve oturum kimliği) ve HTTP başlıkları (çalıştırıcı, Node ve işletim sistemi sürümü). Kullanıcının
   `CLAUDE.md`'si, ayarları, kancaları, skill'leri ve başka MCP sunucuları gitmez (aynı ölçüm, dikilmiş kanaryalarla).

Çalışma dizini `%SystemRoot%`'tur (`okumaCalismaDizini`): veri kökünün yolu kullanıcı adını taşır, ortam bloğuna
girmesin diye. Ortam izin listesiyle kurulur (`okumaOrtamiKur`: sistem yolları, profil, PATH, geçici dizin,
vekil ve sertifika ayarları); servisin ortamındaki belirteçler, `NODE_OPTIONS` ve `CLAUDE*`/`ANTHROPIC*` geçmez.
Telemetri, hata raporu, güncelleme trafiği ve claude.ai bağlayıcıları kapalıdır.

**Kısıt.** `--tools ""` (yerleşik araç yok), `--strict-mcp-config` ve tek sunuculu `--mcp-config`, `--setting-sources ""`
(kullanıcı, proje ve yerel ayar dosyaları, `CLAUDE.md` yok), `--disable-slash-commands`, `--allowedTools` yalnız
`mcp__eren-ezber__ezber_notu_yaz`, `--permission-mode dontAsk`, `--no-session-persistence`, `autoMemoryEnabled: false`.
Kısıta güvenilmez, çalışırken denetlenir: `system/init`'te araç listesi tam olarak bu tek araç, MCP listesi tam
olarak `eren-ezber`, izin kipi açıkça `dontAsk` değilse ya da skill, komut veya ek dizin varsa süreç ağacı öldürülür,
deneme hata sayılır, not yazılmaz. Model başka bir ad çağırırsa da aynı. Bu denetim kapalı kalır (alan kaybolursa da
durur) ama bir tespittir, engel değildir: kısıtın kendisi çalıştırıcının bu bayraklara uymasına dayanır. Yeni bir
sürüm `init`'te göstermediği bir araç eklerse ve model onu çağırırsa süreç öldürülür, ama öldürme çalıştırıcının
aracı yürütmesiyle yarışır.

**Çıktı.** Notlar oturumun `stream-json` çıktısındaki araç çağrılarından servisin kendi denetimiyle alınır (araç
sunucusu yalnız modele geri bildirim verir, hiçbir şey yazmaz): en çok 5; metin en çok 600 karakter, öneri başlığı
80; denetim ve biçim karakterleri (yön, sıfır genişlik) silinir; bağlantı (`şema://`, `www.`, `mailto:`, `tel:` ...),
e-posta, ters tırnak ve 7 ya da daha çok rakamlık dizi (tarih ve saat hariç) taşıyan not reddedilir. Çıplak alan adı
(`ornek.com`, `Node.js`) yalnız okumanın girdisinde (özet, anahtarlar, `yanlis`) aynen geçiyorsa kalır; önceki notlar
sayılmaz, böylece bir not sonraki okumaya alan adı taşıyamaz. Önceki notun aynısı düşer; `dayanak_gunler` yalnız
son 14 gün. Ret sayıları günlüğe girer. Sınır: bu denetim biçimdir, anlam değildir. Özetteki adlar dış dünyadan
gelir (uygulama, site, konuşma adı); onlara gömülü bir yönerge modelin yazdığı düz metni etkileyebilir. Yönerge ve
çit veriyi talimat saymamasını söyler, sonuç yine yalnız kısa, eylemsiz düz metindir.

**Dökümler ve günlük.** `--no-session-persistence` ile çalıştırıcı oturum dökümü yazmaz (ölçüldü). Yine de oturum
kimliği `durum.json`'da tutulur ve iş bitince, açılışta, saatlik bakımda ve `sil`'de `~\.claude\projects\` altında
aranıp silinir. Oturumun çıktısı bellekte işlenir, diske yazılmaz. Günlüğe yalnız sayılar (bayt, maliyet, token, tur)
ve kısa hata kodları girer.

## Vektörler

`protocol/vektorler/ozet-mesaj.json`:

- `surum`: 1.
- `asagi[]`, `yukari[]`: `{ad, ham, gecerli, tur?, kod?}`; `ham` çerçevenin kendisi; `gecerli` ise `tur` beklenen
  `type`, değilse `kod` beklenen hata (`gecersiz_mesaj`, `protokol_uyumsuz`, `mesaj_cok_buyuk`). Her mesaj türü için
  geçerli örnek; "ozet bütün bölümler" gövdenin her bölümünü taşır. Geçersizler: ileti metni, arama sorgusu, pencere
  başlığı, parça adı, koordinat, kesirli süre, 15'in katı olmayan saat, iki satırlı ad, 49 karakterlik ad, arama
  maddesi, madde cümlesi, 16 KiB'ı aşan gövde, geçersiz gün, aşağı türü yukarıda, `v:2`.
- `imza.metinler[]`: `{girdi, metin}` iki rol için; `imza.ornek`: `{acik_anahtar (SPKI DER base64), metin, imza}`
  gerçek P-256 imzası (telefon rolü).

Kotlin tarafı bu dosyayı kendi çözücüsü ve imza doğrulamasıyla sınamalı; telefonun özet kurucusu ürettiği her gövdeyi
yollamadan önce aynı kurallarla denetlemelidir (geçersiz özet yollanmaz, kuyruktan atılır).

## Servis tarafı

- Yol `gateway.ts`'te dağıtılır (`/ozet` → `gateway-ozet.ts`); yalnız `ana` özet deposunu verince dinlenir.
- Depo `ozet-depo.ts`'tedir; diske yalnız `OzetDiski` portundan (`dis-dunya.ts` `ozetDiskiKur`) dokunur. Bütün
  işlemler tek iş sırasındadır: rıza denetimi ile yazım arasına başka iş giremez. Açılışta (`/ozet` dinlenmeden
  önce) ve saatte bir bakım: yarım silmeyi bitirir, `.yaziliyor` artıklarını, 30 günden eski özetleri, eşleşmesi
  kalkmış cihazın ve durumu okunamayan alanın tamamını siler.
- Kurulum: kanal için yeni yapılandırma yok. Servis güncellenip yeniden başlayınca yol açılır. Eski servise geri
  alınırsa yol 404 döner, `ozet\` klasörü olduğu gibi kalır. Okuma işinin ayarları (`ozet_okuma`, varsayılan kapalı)
  `docs/SERVIS.md` "Ezber"dedir; silme komutu `eren ozet sil [--hepsi]`.

## Tasarımdan sapmalar (EZBER.md'ye düşülecek)

- **Madde cümlesi özete girmez.** §5.2 "Ezber" satırı anahtar ve cümle der; cümle serbest metin alanı olurdu.
  Özet yalnız `tur` ve `anahtar` taşır; asistan maddeyi bunlardan ve özetin öteki bölümlerinden okur.
- **`ilgi.arama` maddesi ve aramaya dayanan anahtar özete girmez** (§11 soru 4'ün varsayılanı şemayla sabitlendi).
- **Rıza ve depo cihaz başınadır.** §5.4 tek `durum.json` der; birden çok ajanda cihazında bir cihazın rızası
  ötekine geçmesin ve notlar yalnız özeti yollayan cihaza dönsün diye alan cihaz başına ayrıldı.
- **Eşleşme kaldırılınca cihazın alanı silinir** (tasarımda yoktu).
- **`kapali` genel hata listesine girmedi**; yalnız bu kanalın listesindedir.
- **`welcome`'a `ay_siniri` eklendi** ("Bu ayın okuma sınırı doldu" metni için); `okuma` §5.8'deki durumları taşır.
- **`yeniden_dene` tek deneme açar, günde bir kez** (Z12). §5.8 yalnız "Yeniden dene" düğmesini der; sınırsız
  açılış §5.5'in "günde en çok bir okuma" ve maliyet kuralını kanaldan deldirirdi.
- **Başarısız deneme de aylık sınıra sayılır**; günde bir kuralı başarılı okumaya uygulanır, hatalılar saatlik
  bekleme ve 3 hatada durma ile sınırlıdır (günde en çok 4 deneme).
- **Okuma oturumunun çalışma dizini `%SystemRoot%`, ortamı izin listesi** (tasarımda yoktu; kişisel yol ve
  servisin belirteçleri gitmesin diye).
