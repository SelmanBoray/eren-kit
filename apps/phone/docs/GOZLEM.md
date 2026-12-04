# Gözlem kanalı (`/gozlem`): sözleşme

Eşleşmiş ajanda uygulaması (telefon) PC'nin Kulis gözlem günlüğünü (PC kullanımı: öndeki uygulama dilimleri, PC
hâlleri; sürüm 2'den: tarayıcı geçmişinden site ziyaretleri ve aramalar, aşağıda "Sürümler") bu yoldan çeker. Bu belge istemciyi servis kodunu okumadan yazmaya yeter. Tasarım ve gerekçe:
`apps/ajanda/tasarim/KULIS-KAYNAKLAR.md` §5.2-§5.3. Şemalar: `apps/phone/protocol/src/gozlem.ts`. Vektörler:
`apps/phone/protocol/vektorler/gozlem-mesaj.json` (biçim aşağıda "Vektörler").

## Kararlar

- Ayrı yol ve ayrı sürüm: `ws://<PC'nin Tailscale adresi>:<servis portu>/gozlem`, `GOZLEM_SURUMU` = 2 (servis 1 ve
  2'yi kabul eder; aşağıda "Sürümler"). `/ajanda`'dan bağımsızdır: gözlem verisi ajanda eşitlemesine, ajanda şemasına
  ve Rust çekirdeğine girmez.
- Yalnız çekme. Telefon PC'ye yalnız kimlik, imleç, kaynak anahtarı ve silme isteği yollar. Gözlem verisi taşıyan
  yukarı çerçeve yoktur; bütün çerçeveler katıdır (bilinmeyen alan `gecersiz_mesaj` + kapanış).
- Yeni eşleştirme yok: `/ajanda` için eşleşmiş cihaz (kapsam `ajanda`) aynı `device_id` ve aynı P-256 anahtarıyla
  gelir; PC'nin açık anahtarı eşleşmedeki `pair_result.server_public_key`'dir. Sohbet uygulamasının cihazı bu yolu
  açamaz.
- Bağlantı `ws://`'dir; şifrelemeyi Tailscale sağlar (`/ajanda` ile aynı varsayım).

## Bağlantı ve kimlik

1. Telefon bağlanır ve 10 saniye içinde kimliğini bitirir; bitmezse `error{zaman_asimi}` + kapanış.
2. ↑ `hello{v, type:"hello", device_id, client_nonce}`. `v` bağlantının sürümünü sabitler (1 ya da 2; Kotlin
   istemcisi önce 2 yollar, yalnız gerekirse 1'e düşer, aşağıda "Sürümler").
3. ↓ `auth_challenge{v, type:"auth_challenge", server_nonce, server_signature}`. Telefon `server_signature`'ı
   PC'nin açık anahtarıyla `rol = "pc"` metni üzerinde doğrular; tutmazsa bağlantıyı kapatır.
4. ↑ `auth_response{v, type:"auth_response", signature}`: `rol = "telefon"` metninin imzası.
5. ↓ `welcome{v, type:"welcome", gunluk_id, son_sira, server_time_ms, kaynaklar}`.

İmza metni (`gozlemKimlikImzaMetni`): aşağıdaki yedi satır tek `\n` ile birleşir, sonda satır sonu yoktur; imzalanan
bayt dizisi metnin UTF-8 hâlidir; imza ECDSA P-256 + SHA-256, DER, standart base64.

```
eren-gozlem-auth-v1
<rol: telefon | pc>
kanal:gozlem
kapsam:ajanda
<device_id>
<client_nonce>
<server_nonce>
```

Önek ve `kanal:` satırı `/ajanda`'nınkinden (`eren-ajanda-auth-v1`, `kanal:ajanda`) farklıdır: bir kanalın imzası
öbüründe geçmez. Servis denetimleri sırasıyla: uzak adres Tailscale aralığında ve PC'nin kendisi değil
(`ip_uyusmuyor`), cihaz kayıtlı (`cihaz_bilinmiyor`), kapsamı `ajanda` (`kanal_desteklenmiyor`; sunucu imzası
üretilmeden), imza (`imza_gecersiz`), bağlantının adresi eşleşmedeki adres (`ip_uyusmuyor`). Kimlik sonrası her
çerçevede cihaz kaydı taze okunur; eşleşme kaldırılmışsa `cihaz_bilinmiyor` + kapanış (ayrıca dakikalık yoklama).

**"Aynı PC" (istemci kuralı).** Telefon PC'yi `device_id` ile değil, PC'nin **açık anahtarıyla** tanır. Aynı PC'ye
yeniden eşleşmek (yeni `device_id`) telefonun `(gunluk_id, imlec)`'ini ve kuyruktaki `sil`/`ayar` isteklerini korur,
onları yollar. Başka anahtarlı PC yeni PC'dir: imleç 0'dan, eski PC'nin kuyruğu atılır, telefondaki eski kayıtlar
kalır. PC'nin günlüğü, imleç onayı ve `sil` cihazın değil PC'nindir (aşağıda "Birden çok ajanda cihazı").

**Taşıma (istemci kuralı).** Telefon `permessage-deflate` istemez (başlığı çıkarır); gelen bir mesaj 1 MiB'ı aşarsa ya
da okunmamış mesaj 4'ü geçerse bağlantıyı keser. Servis sıkıştırmaya dayanmaz (`ws` sunucusu `perMessageDeflate:
false`) ve her aşağı çerçeve 1 MiB'ın epey altındadır: en büyüğü `parca`'dır, kayıtlarının JSON'u en çok 256 KiB
(`PARCA_BAYT`; tek kayıt şemayla sınırlı, birkaç KiB) + zarf, toplam en çok 320 KiB (`GOZLEM_AZAMI_CERCEVE.ASAGI`;
sürüm 2'nin `pc_ziyaret` ve `pc_arama` kayıtları da bu sınırdadır). Servis her yukarı çerçeveye en çok bir yanıt
yollar (kimlik akışı dahil); istenmeden gelen tek çerçeve ret `error`'üdür ve ardından bağlantı kapanır. Bu yüzden yanıtı okuyup sonra isteyen istemcide okunmamış mesaj 4'ü
geçmez.

## Sürümler

| `GOZLEM_SURUMU` | Dilim | Gelenler |
|---|---|---|
| 1 | K4 | İlk sürüm |
| 2 | Z10 (PC siteleri ve aramaları) | `pc_ziyaret` ve `pc_arama` kayıtları; `KaynakHali.siteler?` ve `ayar.siteler?` |

- Bağlantının sürümü `hello`'nun `v`'sidir ve bağlantı boyunca sabittir: PC'nin her aşağı çerçevesi o `v`'yi taşır,
  telefonun sonraki çerçeveleri de onu taşımalıdır (başka sayı `v` `protokol_uyumsuz` + kapanış). Kimlikten önceki
  ret çerçevesi `hello`'nun `v`'sini, `hello` hiç çözülmediyse en yeni sürümü taşır.
- Her sürümün şeması kendi içinde katıdır: `v:1` çerçevede `siteler` alanı ya da `v:1` `parca`'da `pc_ziyaret`
  `gecersiz_mesaj`'dır.
- Sürüm 1 konuşan (eski) istemci sürüm 1'in çerçevelerini alır: `pc_ziyaret` ve `pc_arama` ona hiç yollanmaz,
  imleç (`son_sira`) onları sessizce geçer (atlanan kayıt hatası yazılmaz, `gozlem_parca` olayında `surum_disi`
  sayısı); `KaynakHali`'de `siteler` alanı yazılmaz; onun `ayar`'ı `siteler`'i değiştirmez (PC'deki değer kalır).
  Kablodaki davranışı sürüm 1'inkiyle aynıdır.
- **Taşınamayan kayıt teslim alınmış sayılmaz.** Eski sürüm bağlantısının `iste` onayı, henüz teslim alınmamış ve o
  sürümün taşıyamadığı ilk kaydın önünde durur: PC'de teslim noktası oraya kadar ilerler, 7 gün kuralı sonrasına
  işlemez (o kayıtlar ve ardından gelenler en çok 60 gün bekler). Bu yüzden eski telefon açıkken "siteler" açılsa da
  kayıt teslim edilmeden silinmez (60 günü aşmadıkça).
- **Yükseltilen istemci baştan çekmez.** Bütün tipleri taşıyan (en yeni sürüm) bağlantının **ilk** `iste`'sinde imleç
  PC'nin son teslim noktasını aşıyorsa okuma teslim noktasından başlar, o istek bir şey onaylamaz: eski sürümün
  geçtiği kayıtlar böyle gelir. `parca.son_sira` yollanan imleçten küçük olabilir ve parça telefonda zaten olan
  kayıtları da taşıyabilir (aşağıda "İmleç ve teslim": telefon kimlikle tekilleştirir, imleci olduğu gibi saklar).
  Aynı bağlantının sonraki istekleri olağan onaydır. Olağan akışta oturum boş parçayı getiren `iste` ile bittiği için
  sonraki oturumun imleci teslim noktasındadır, yeniden yollanan olmaz; oturum ortada kesildiyse en çok yarım kalan
  parça yeniden gelir.
- **Bugün iki taraf:** servis 1 ve 2'yi kabul eder (`GOZLEM_SURUMLERI`), en yenisi 2'dir. Kotlin istemcisi de 1 ve
  2'yi konuşur (`PcKanalProtokolu.kt`, `GozlemKanali.SURUMLER`, en yenisi `SURUM = 2`); çözücüsü ve yukarı denetçisi
  bağlantının sürümüne sabittir (`v:1` bağlantıda `pc_ziyaret`, `pc_arama` ve `siteler` şemaya uymaz). Vektör dosyası
  iki sürümü de içerir (aşağıda "Vektörler").
- **Yeni istemci, eski servis** (Kotlin istemcisi, `PcKanalIstemcisi.cekIc`): her çekme önce `hello{v:2}` ile
  bağlanır. Servis bunu kimlikten **önce** reddederse (`error{protokol_uyumsuz}` hangi `v` ile gelirse gelsin ya da
  `auth_challenge`'tan önce 1002 kapanışı) aynı çekmede yeni bir bağlantıyla `hello{v:1}` dener; o da reddedilirse
  "PC servisi güncel değil". Sürüm 1 bağlantısı yukarıdaki "eski istemci" yoludur: `ayar`'ın `siteler` kısmı
  yollanmaz ve kuyruktan düşer (kaynak anahtarı ve başlıklar gider), telefon siteleri "servis tanımıyor" sayar
  (`servis_surumu` = 1). Sonraki her çekme yine önce 2'yi dener: servis güncellenince kendiliğinden geçer, sürüm 1'in
  geçtiği kayıtlar yukarıdaki kuralla baştan çekmeden gelir. Eski servise karşı bir çekme iki bağlantıdır. Kimlikten
  sonraki hiçbir hata (1002 dahil) sürüm düşürmez. Servis daha yeni bir sürümle reddederse (`v` istemcinin
  bilmediği) sürüm düşürülmez: "uygulama güncel değil".
- **Sürüm düşürme saldırısı.** Kimlikten önceki ret imzasızdır: yoldaki biri (ya da bozuk bir servis) `hello{v:2}`'ye
  `protokol_uyumsuz` yollayıp telefonu sürüm 1'e indirebilir. Sürüm 1'e inmek kayıt kaybettirmez (taşınamayan kayıt
  teslim alınmış sayılmaz; PC'de en çok 60 gün bekler) ama siteler gelmez, `siteler` isteği gidemez ve ekran "servis
  tanımıyor" der. Bu yüzden Kotlin istemcisi kimlikli bir bağlantıda bir kez konuştuğu sürümü PC'nin açık anahtarına
  bağlı olarak saklar (`servis_surumu`; başka PC'ye eşleşince silinir) ve **o PC'ye karşı ondan aşağı hiç inmez**:
  ret "PC servisi güncel değil" olarak kalır, kuyruktaki `ayar` ve `sil` bekler, imleç ve kayıtlar yerinde durur.
  Bedeli: aynı PC'de servis bilerek eski sürüme geri alınırsa telefon o PC'den servis güncellenene dek çekemez. Hiç
  sürüm 2 konuşmamış telefon ilk temasta indirilebilir; indirme kalıcı değildir (her çekme önce 2'yi dener).

## Çerçeveler

Her çerçeve tek JSON nesnesidir, `v` (bağlantının sürümü) ve `type` taşır. Sayılar tam sayıdır (`ms` alanları Unix epoch
milisaniyesi, ≥ 0). Metin sınırları UTF-16 birimidir.

### Yukarı (telefon → PC)

| `type` | Alanlar | Not |
|---|---|---|
| `hello` | `device_id`: `^[A-Za-z0-9_-]{1,64}$`; `client_nonce`: base64, 24-88 karakter | 32 rastgele bayt önerilir |
| `auth_response` | `signature`: base64, en çok 256 | |
| `iste` | `gunluk_id`: `^[0-9a-f]{16}$` ya da `null`; `sonra_sira`: 0..2^53-1; `azami?`: 1..500 | Çekme ve teslim onayı |
| `ayar` | `kaynak`: `"pc"`; `acik`: bool; `basliklar?`: bool; `siteler?`: bool (yalnız v2) | Kaynak anahtarı; `basliklar` ya da `siteler` yoksa PC'deki değer kalır |
| `sil` | `kaynak?`: `"pc"` | PC'deki kopyayı siler; `kaynak` yoksa bütün kaynaklar |

Başka alan, başka tür, ya da yukarıdakilerin dışında değer `error{gecersiz_mesaj}` + kapanış alır. Yukarı çerçeve
sınırı 4 096 karakterdir (aşan `mesaj_cok_buyuk`). `v` sayı ama bağlantının sürümü değilse (`hello`'da: 1 ya da 2
değilse) `protokol_uyumsuz`.

### Aşağı (PC → telefon)

| `type` | Alanlar |
|---|---|
| `auth_challenge` | `server_nonce`, `server_signature` |
| `welcome` | `gunluk_id`: 16 hex ya da `null`; `son_sira`: PC'nin verdiği son sıra (yoksa 0); `server_time_ms`; `kaynaklar`: en çok 8 `KaynakHali` |
| `parca` | `gunluk_id`: 16 hex ya da `null`; `kayitlar`: en çok 500 kayıt, sıra kesin artan, her biri ≤ `son_sira`; `son_sira`: yeni imleç; `devami`: bool |
| `tamam` | `islem`: `"ayar"` ya da `"sil"`; `kaynaklar` |
| `error` | `code` (aşağıda "Hatalar"); ardından bağlantı kapanır |

`KaynakHali` = `{kaynak: "pc" | "steam" | "psn", acik: bool, basliklar?: bool, siteler?: bool}` (`siteler` yalnız v2);
servis yalnız `{kaynak:"pc", acik, basliklar, siteler}` yollar (v1 bağlantısına `siteler`'siz). `siteler`: "siteler ve
aramalar" anahtarı (varsayılan `false`); yalnız `acik` da `true` iken iş görür. `gunluk_id` `null` iken `parca` boştur (`kayitlar: []`, `son_sira: 0`,
`devami: false`). Bir `parca`'nın kayıtlarının JSON'u en çok 256 KiB'dır; aşağı çerçeve hiçbir zaman 320 KiB'ı
aşmaz (istemcinin okuma sınırı).

### Kayıt türleri (`parca.kayitlar[]`, `tip` ile ayrılır)

Her kayıt `sira` taşır (günlük içinde tekil, artan; boşluklu olabilir, yoğun varsayılmaz). Aralıklar `[bas_ms,
bit_ms)`, `bas_ms < bit_ms`. Ad ve başlık alanları en çok 200 karakter. Zaman damgaları PC saatindedir ve
düzeltilmeden saklanır.

| `tip` | Alanlar | Not |
|---|---|---|
| `pc_dilim` | `bas_ms`, `bit_ms`, `uyg`, `ad`, `tur`, `site?`, `proje?`, `baslik?`, `sanatci?` | Öndeki uygulama. `tur` `^[a-z_]{1,32}$`, motorun `UygulamaTuru` kodu; bilinmeyen kod "diğer" okunur. `baslik`/`sanatci` yalnız medya sitesi ve oynatıcıda, kullanıcı başlıkları kapatmadıysa |
| `pc_hal` | `bas_ms`, `bit_ms`, `hal`: `izlendi` \| `kilitli` \| `uyku` \| `kapali` | PC kapsamı bundan kurulur; kayıt olmayan aralık "bilinmiyor"dur |
| `commit` | `an_ms`, `proje`, `anahtar` (`^[0-9a-f]{7,64}$`), `ortak`: bool | Henüz üreticisi yok (K6) |
| `sayac` | `kaynak`: `steam` \| `psn`, `oyun`, `ad`, `an_ms`, `toplam_dk` (≥ 0), `onceki_an_ms` (< `an_ms`), `son_oynama_ms?` | Henüz üreticisi yok (K7); aralık `(onceki_an_ms, an_ms]` |
| `oturum` | `kaynak`, `oyun`, `ad`, `bas_ms`, `bit_ms`, `pay_ms` (≥ 0) | Henüz üreticisi yok (K10) |
| `kaynak_hali` | `kaynak`, `an_ms`, `hal`: `calisiyor` \| `giris_gerekli` \| `giris_bitiyor` \| `erisilemiyor` \| `kapali`, `bitis_ms?` | Henüz üreticisi yok |
| `pc_ziyaret` (v2) | `an_ms`, `son_ms` (≥ `an_ms`), `alan`, `adet` (1..100 000) | PC'deki tarayıcıda `alan`'a `[an_ms, son_ms]` içinde `adet` ziyaret. Aralık süre değildir (bkz. aşağıda) |
| `pc_arama` (v2) | `an_ms`, `motor` (`^[a-z0-9_]{1,32}$`), `sorgu` (1..200, tek satır) | Tanınan bir arama motorunda yapılan arama; `sorgu` kullanıcının yazdığı metin |

PC açık dilimi en çok 15 dakikada bir kesip yazar: süren bir oturumun yazılmış kısmı birden çok bitişik dilim olarak
gelir; birleştirmek motorun işidir.

### Siteler ve aramalar (v2, Z10)

Kaynak PC'deki tarayıcıların kendi geçmiş dosyasıdır (Chromium ailesi: Chrome, Edge, Brave, Vivaldi, Chromium, Opera,
Opera GX; Firefox ailesi: Firefox, Zen, LibreWolf, Waterfox). Pencere başlığı bu yolla da saklanmaz.

- **`alan`**: kayıt edilebilir alan adı, küçük harf ASCII, uluslararası ad punycode (`xn--`): `^(?=.{4,253}$)(?:[a-z0-9]
  (?:[a-z0-9-]{0,61}[a-z0-9])?\.)+(?:[a-z]{2,63}|xn--[a-z0-9-]{1,59})$` (`GOZLEM_ALAN_DESENI`). Alt alan atılır
  (`posta.ornek.com` → `ornek.com`); ikinci düzeyde açılan ülke uzantıları tanınır (`haber.ornek.com.tr` →
  `ornek.com.tr`); barındırma platformunun alt alanı platforma iner (`kisi.github.io` → `github.io`). IP adresi, tek
  etiketli ad ve yerel ağ adları (`.local`, `.lan`, `localhost`…) hiç yazılmaz. Yol, sorgu dizgesi, kapı, kullanıcı
  bilgisi ve sayfa başlığı kayıtta yoktur; şema bunları taşıyamaz.
- **Birleştirme**: bir okumada bir profilin aynı alana ziyaretleri aralarında 30 dakikadan uzun boşluk yoksa tek
  `pc_ziyaret`'tir. Okumalar (15 dakikada bir) ve profiller arasında birleştirilmez: süren bir gezinti birden çok
  bitişik `pc_ziyaret` olarak gelebilir; telefon bir kaydı bir oturum saymamalıdır (gün sayımı ve `adet` toplamı
  bundan etkilenmez). Aralık
  süre değildir: `an_ms`'ten `son_ms`'e kadar geçen zamanın o sitede geçtiği söylenemez; telefon gün sayımı ve ziyaret
  sayısı için kullanır. Sitede geçen süre ölçülmez (pencere başlığı eşleştirmesi ölçülemedi; `pc_dilim.site` eskisi
  gibi yalnız kapalı listedeki medya, mesaj ve sosyal sitelerin adıdır).
- **Sayılmayan ziyaret**: başka cihazdan eşitlenmiş ya da içe aktarılmış (telefondaki tarayıcının geçmişi PC'nin
  geçmiş dosyasına eşitlenir: ölçülen makinede son 7 günün ziyaretlerinin %51'i), çerçeve içi yükleme, yönlendirmenin
  ara durağı, yenileme (Chromium), gömülü ve indirme (Firefox). Gizli pencere ve misafir profili tarayıcı geçmişine
  yazılmaz; bu yolla dışarıda kalır.
- **`motor`**: PC'nin tanıdıkları (kapalı liste; telefon bilinmeyen kodu "diğer" okur): `google` (`/search?q=`), `bing`,
  `duckduckgo`, `yandex` (`text=`), `yahoo` (`p=`), `ecosia`, `brave`, `startpage` (`query=`), `youtube`
  (`/results?search_query=`). Sorgu yalnız o parametreden okunur, adresin geri kalanı atılır. Arama sayfası aynı
  zamanda motorun alanına bir ziyarettir (`pc_ziyaret{alan:"google.com"}`).
- **`sorgu`**: Unicode NFC; denetim, biçim (yön işaretleri) ve satır ayırıcı karakterler boşluk olur, boşluklar
  sadeleşir, 200 birimde kesilir. Büyük-küçük harf korunur (Türkçe küçük harfe çevirmek telefonun işidir). Aynı motor
  ve aynı sorgu 30 dakika içinde bir kez yazılır (sayfalama, yenileme, öteki profil).
- **Zaman**: an ziyaretin tarayıcıdaki anıdır (PC saati). Anahtarın açıldığı andan önceki geçmiş okunmaz; PC
  saatinden 24 saatten çok ileride görünen ziyaret atılır. Kayıtlar okunduğu sırayla gelir: aynı `parca`'da anlar
  sıralı olmayabilir ve bir `pc_ziyaret`'in anları önceki `parca`'daki `pc_dilim`'lerden eski olabilir (geçmiş 15
  dakikada bir okunur).
- **Ömür**: PC'de öteki kayıtlarla aynı (teslimden 7 gün sonra, en çok 60 gün). Telefonda tasarımın kuralı: alan
  adları 400 gün, sorgular 90 gün (`EZBER.md` §3.4). Telefonun budaması gün kovasını telefon saatiyle siler; anı
  ileride olan satır sözü aşardı. Bu yüzden Kotlin istemcisi `an_ms`'i telefon saatinden bir günden çok ileride ya da
  90 günden eski `pc_arama`'yı ve `son_ms`'i bir günden çok ileride `pc_ziyaret`'i yazmaz (`PcDefteri.saklanirMi`);
  imleç yine geçer, kayıt teslim alınmış sayılır (bilerek atılmıştır; PC saati ileri kaymışsa o aradaki aramalar
  telefona hiç girmez).
- **Telefonda (Kotlin)**: sorgu yalnız `pc-ad` defterinin gün dosyalarında durur (`noBackupFilesDir`; Android yedeği ve
  cihaz aktarımı dışında), 90 günlük budamayla, "PC verisini sil" ve "Kulis geçmişini sil" ile gider; kanal tablosuna,
  günlüğe, hata metnine ve `toString`'e girmez; gözlem motorunun, Ezber'in ve yukarı çerçevelerin hiçbirine girmez
  (`PcAramaSizintiTest`). Ekranda yalnız kullanıcı "Aramaları göster" deyince görünür; açıkken pencere
  `FLAG_SECURE`'dur, uygulama arka plana geçince kapanır.
- **Tekilleştirme**: kayıt kimliği öteki türlerdeki gibi `sira` dışındaki bütün alanlardır. PC okuma ile imleç yazımı
  arasında çökerse aynı kayıt yeni sırayla bir daha gelebilir: kimlik aynıdır, telefon tekilleştirir.
- **Telefonda silinen geri gelmez (Kotlin, telefon tarafı; sözleşme değişmedi)**: telefon kullanıcının sildiği site ve
  aramayı (tek alan adı ya da sözcük için "Unut", "PC verisini sil", "Kulis geçmişini sil") PC baştan yollasa da
  yazmaz. Silinenin kendisi hiçbir yerde tutulmaz; telefon PC başına bir **teslim ufku** tutar: o PC'den yazdığı en
  yeni site ya da arama kaydının `an_ms`'i, ve "bu günlükte bu sıradan sonrası kesin yeni" noktası (`gunluk_id`,
  sıra). Kesin yeni olmayan (aynı günlükte o sıraya dek, ya da başka günlükte: kimlik değişti, imleç geri döndü, PC'ye
  yeniden eşleşildi) ve anı ufuktan yeni olmayan `pc_ziyaret`/`pc_arama` yazılmaz, imleç yine geçer: böyle kayıt
  telefonda ya zaten durur ya da bilerek silinmiştir. Yeni günlük, sonuna dek bir kez okununca benimsenir. Ufuk yerel
  silmeyle silinmez ve başka PC'ye eşleşince o PC için saklanır (`sil` kuyruğu düşse de aynı PC'ye dönünce silinen
  gelmez). Bedeli: PC'nin ufuktan eski anla **ve** telefon onu hiç görmeden yazdığı kayıt (ör. PC saati geri gitti,
  bir okuma iki parçaya bölündü) yalnız baştan yollamada gelirse atılır. Kesin yeni sıradaki kayıt hiç süzülmez.

## İmleç ve teslim

Telefon kalıcı olarak `(gunluk_id, imlec)` tutar (ilk kurulumda `(null, 0)`).

- `iste{gunluk_id, sonra_sira}`: `gunluk_id` PC'nin günlük kimliğiyle aynıysa ve `sonra_sira` PC'nin verdiği son
  sırayı aşmıyorsa `sonra_sira`'ya kadar olan bütün kayıtlar **teslim alınmış** sayılır ve `sonra_sira`'dan büyük
  sıralı kayıtlar gelir. Kimlik farklıysa, `null`'sa ya da `sonra_sira` PC'nin sayacından büyükse (telefon hatası,
  geri yüklenmiş yedek ya da PC durum dosyası) hiçbir şey onaylanmaz ve imleç 0 sayılır (baştan).
- `parca.son_sira` telefonun yeni imlecidir; kayıt yoksa isteğin geçerli imlecidir (baştan sayıldıysa 0). Bu yüzden
  `son_sira` yollanan `sonra_sira`'dan **küçük** olabilir; telefon onu olduğu gibi saklar (imlecin hiç azalmadığını
  varsaymaz). Tekilleştirme sayesinde baştan çekmek bir şey kaybettirmez, çiftlemez.
- Bütün tipleri taşıyan bağlantının ilk `iste`'si imleci PC'nin son teslim noktasına geri alabilir (onay yok; bkz.
  "Sürümler"); eski sürüm bağlantısının onayı o sürümün taşıyamadığı kaydı kapsamaz.
- PC teslim alınan kaydı teslimden 7 gün sonra siler; teslim alınmayan kayıt en çok 60 gün bekler. Uzun geçmişi
  yalnız telefon tutar. Bu yüzden telefon bir parçanın kayıtlarını **ve** yeni imleci kalıcı olarak yazmadan sonraki
  `iste`'yi yollamaz.
- Servis bozuk kaydı (şemaya uymayan; PC günlüğünde sırası tam sayı olmayan ya da çift) atlar ve imleç onu geçer:
  `son_sira` parçanın son kaydının sırasından büyük olabilir. Parçada kayıt yoksa ama `devami` doğruysa telefon
  yeni imleçle sürer. Atlanan kayıt telefona hiç gelmez; PC günlüğüne hata düzeyinde (içeriksiz) yazılır.

### İstemci akışı (bir çekme)

```
bağlan, kimlik → welcome
bekleyen sil isteği varsa: sil → tamam (önce bu; bkz. "Silme")
welcome.gunluk_id ≠ saklanan gunluk_id ise: gunluk_id = welcome.gunluk_id, imlec = 0
döngü:
  iste{gunluk_id, sonra_sira: imlec} → parca
  parca.gunluk_id ≠ gunluk_id ise: gunluk_id = parca.gunluk_id   (araya kimlik değişimi girdi)
  kayıtları kimlikle tekilleştirerek ekle; imlec = parca.son_sira; ikisini birlikte kalıcı yaz
  parca.kayitlar boş ve parca.devami yanlışsa: çık
bağlantıyı kapat (1000)
```

Son, boş `parca`'yı getiren `iste` ondan önceki her şeyi onaylar; ek bir onay çerçevesi yoktur. `azami` verilmezse
500'dür; daha küçük parça istemek serbesttir. Telefon bir yanıtı beklemeden ikinci istek yollamamalıdır: servis
bağlantı başına en çok 4 bekleyen çerçeve kabul eder, fazlası `gecersiz_mesaj` + kapanış. Ayrıca bir çerçevenin işi
başlarken bağlantıda telefonun henüz okumadığı aşağı veri 1 MiB'ı aşıyorsa iş koşmaz, `gecersiz_mesaj` + kapanış
(okumadan istek yollayan istemci PC servisinin belleğini büyütemez). Yanıtı okuyup sonra isteyen istemci bu sınıra
hiç değmez.

Ne zaman çekilir (tasarım §5.3): gözlemin saatlik işinde ağ varsa; Kulis açılınca son çekme 2 dakikadan eskiyse.

### Kayıt kimliği ve tekilleştirme

Kaydın kimliği `sira` dışındaki bütün alanlarıdır. PC bir kaydı yazdıktan sonra değiştirmez; aynı kimlikli iki kayıt
aynı kayıttır. Telefon her eklemede kimlikle tekilleştirir (ör. PC defterinde bu alanlar üzerinde tekil dizin; `sira`
ve `gunluk_id` ayrıca saklanabilir ama tekillik onlarla kurulmaz).

Kimlik anahtarı kabloya çıkmaz: PC onu ne yollar ne bekler, servisin hiçbir davranışı ona dayanmaz. Telefonun
anahtarı yalnız telefonda **belirlenimci** (aynı kayıt hep aynı anahtar, telefon sürümleri arasında da: anahtar
telefonun deposunda durur) ve **birebir** (farklı alan değerleri farklı anahtar; yok alan ile boş metin ayrı) olmalı;
PC'nin `gozlemKaydiAnahtari` çıktısıyla bayt bayt aynı olması gerekmez. `gozlemKaydiAnahtari` (alan adları sıralı
`JSON.stringify`) bir örnek uygulamadır; vektördeki `kayit_anahtari[]` örnekleri yalnız yazdırılabilir karakter
taşır ve alan kümesini gösterir. Denetim karakteri ya da eşsiz vekil (lone surrogate) taşıyan metnin kaçışı
tanımlanmamıştır, telefonda kendi kodlayıcısının tutarlı çıktısı yeter.

### Günlük kimliği değişince (karar 2026-12-03)

`gunluk_id` PC'nin durum dosyası kaybolunca (elektrik kesintisi, elle silme) ya da bozulunca yenilenir; sıra
numaraları yeniden verilebilir, ama PC'de duran kayıtlar silinmez. Telefonun yapacağı:

1. İmleci 0'a çeker, yeni kimliği saklar ve olağan akışla baştan çeker.
2. Kayıtları kimlikle tekilleştirerek ekler: PC'nin hâlâ tuttuğu ve telefonda zaten olan kayıtlar çiftlenmez.
3. **Hiçbir kaydı atmaz.** PC'nin artık tutmadığı (teslimden 7 gün sonra silinmiş) eski kayıtlar telefonda kalır.
   Tek ayrık (telefon tarafı): telefonda silinmiş olabilecek site ve arama kayıtları yeniden yazılmaz (bkz. "Siteler
   ve aramalar", "Telefonda silinen geri gelmez").

Sonuç, "PC'nin tuttuğu aralığı PC'deki hâliyle değiştir, öncesini koru" ile aynıdır ve ondan güvenlidir: PC
kayıtları zamana göre değil sıra ve yazılış gününe göre siler, durum dosyası kaybolunca neyi sildiğini de bilmez;
zaman aralığına dayanan bir değiştirme sınırdaki kayıtları kaybedebilirdi. Kimlikle birleştirme sunucudan aralık
bilgisi istemez.

## Kaynak anahtarı (`ayar`)

`ayar{kaynak:"pc", acik, basliklar?, siteler?}` PC'deki `kulis\ayar.json`'u yazar ve hemen uygular (`acik:true` PC
yoklayıcısını başlatır, `false` durdurur; `eren kulis pc ac|kapat` ve `eren kulis pc siteler ac|kapat` ile aynı
dosya). `siteler:true` tarayıcı geçmişini okumayı açar: açıldığı andan sonraki ziyaretler 15 dakikada bir okunur;
`false` okumayı durdurur ve PC'deki okuma imlecini siler (yeniden açılış yeni bir başlangıçtır; yazılmış kayıtlar
silinmez, onları `sil` siler). `acik:false` siteleri de durdurur ama `siteler` tercihi kalır. Yanıt `tamam{islem:"ayar", kaynaklar}`: güncel
anahtarlar. `welcome.kaynaklar` da her bağlantıda güncel anahtarları verir; başka yerden (PC'deki komut) değişmiş
olabilir. Servis dakikada en çok 10 `ayar` kabul eder (bütün bağlantılar toplamı; yeniden bağlanmak sayacı
sıfırlamaz): fazlası uygulanmaz, `error{gecersiz_mesaj}` + kapanış. Telefon `ayar`'ı yalnız kullanıcı anahtarı
değiştirince yollar.

## Silme (`sil`)

`sil{kaynak?}` PC'de duran kayıtları siler (kaynak verilmezse hepsini; `pc` site ve arama kayıtlarını da kapsar); kaynak açıksa o anki açık dilim de atılır,
silme anından öncesi bir daha yazılmaz. Günlük kimliği ve sıra sayacı değişmez: telefonun imleci geçerli kalır.
Yanıt `tamam{islem:"sil", kaynaklar}`. İdempotenttir. Telefon kullanıcının "PC verisini sil" isteğini kalıcı bir
kuyruğa koyar ve bağlantıda `iste`'den önce yollar: böylece bir kimlik değişiminden sonraki baştan çekme silinen
kayıtları geri getirmez. `sil` telefonun kendi kopyasına dokunmaz; onu telefon siler.

Tek bir alan adının ya da sözcüğün silinmesi ("Unut") için çerçeve yoktur: PC'deki kopya kendi ömrüyle (teslimden 7
gün, en çok 60 gün) düşer; telefon onu baştan yollamada yeniden yazmaz (teslim ufku, "Siteler ve aramalar"). PC'nin
henüz teslim etmediği, "Unut"tan önce yapılmış eşleşen aramalar ise sonraki çekmede gelir (telefon onları görmemişti).

## Birden çok ajanda cihazı

PC aynı anda birden çok ajanda cihazını eşleşmiş tutabilir (her `eslestir --ajanda` yeni bir cihaz ekler, öncekini
kaldırmaz). PC'nin gözlem günlüğü ise tek telefonun teslim tamponudur: imleç onayı ve `sil` cihaz başına değil,
günlüğündür. Sonuçları (kabul edilen sınır):

- Bir cihazın onayı ötekini beklemez: ötekinin henüz çekmediği kayıt, ilkinin onayından 7 gün sonra PC'den silinir
  ve öteki cihaza hiç gelmez. Silinmemiş her kayıt ise her cihaza gelir (onay kaydı gizlemez; her cihaz kendi
  imleciyle çeker).
- Herhangi bir cihazın `sil`'i PC'deki kopyayı herkes için siler.

Gözlem geçmişini tek telefon tutar; ikinci ajanda cihazı (ör. eski telefon) PC gözlemlerini eksik görebilir. Eski
cihazın eşleşmesi `eslestir --ajanda --kaldir <kimlik>` ile kaldırılır.

## Saat farkı

`welcome.server_time_ms` PC'nin o anki saatidir. Telefon `server_time_ms - telefon saati`'ni (gidiş-dönüşün yarısı
ihmal edilebilir) her çekmede saklar; 30 saniyenin altı yok sayılır, 5 dakikanın üstünde PC kaynağı "saat uyuşmuyor"
notu alır (tasarım §5.3). Kayıt zamanları düzeltilmeden saklanır.

## Hatalar

`error{code}` sonrası servis bağlantıyı kapatır. Kodlar (`GOZLEM_KANAL_HATALARI`) ve kapanış kodları:

| `code` | Ne zaman | WebSocket kapanışı | Telefon ne yapar |
|---|---|---|---|
| `protokol_uyumsuz` | `v` desteklenmiyor (`hello`'da 1 ya da 2 değil) ya da bağlantının sürümü değil | 1002 | "PC servisi güncel değil" |
| `gecersiz_mesaj` | şemaya uymayan ya da bilinmeyen çerçeve; sıra sınırı (4 bekleyen), okunmamış veri sınırı (1 MiB) ya da `ayar` sınırı (dakikada 10) aşıldı | 1008 | hata (istemci hatası) |
| `mesaj_cok_buyuk` | yukarı çerçeve 4 096'yı aştı | 1009 | hata |
| `zaman_asimi` | 10 sn'de kimlik bitmedi | 1008 | sonra yeniden dene |
| `ic_hata` | PC'de disk ya da iç hata | 1011 | sonra yeniden dene; imleç değişmez |
| `yetkisiz` | kimlikten önce `iste`/`ayar`/`sil`, sırasız çerçeve | 1008 | hata |
| `imza_gecersiz` | imza tutmadı | 1008 | eşleşmeyi gözden geçir |
| `ip_uyusmuyor` | adres eşleşmedekiyle tutmuyor ya da Tailscale dışı | 1008 | "PC ile eşleşme adresi değişti" |
| `cihaz_bilinmiyor` | cihaz kayıtlı değil ya da kaldırıldı | 1008 | "PC ile eşleşmedi" |
| `kanal_desteklenmiyor` | cihaz ajanda kapsamlı değil | 1008 | hata |

`/gozlem` yolunu bilmeyen (eski) servis yükseltmeyi HTTP 404 ile reddeder: telefon bunu "PC servisi bu özelliği
henüz desteklemiyor" diye gösterir ve PC kaynaklarını "PC ile eşleşmedi" yerine "PC servisi güncel değil" sayar.

## Mahremiyet

- Yukarı çerçevelerin her metin alanı sabit biçimli bir kimliktir (cihaz kimliği, nonce, imza, günlük kimliği,
  kapalı liste); dizi ve iç içe nesne yoktur. Protokol testi (`protocol/test/gozlem.test.ts`) bunu şemanın yapısından
  sabitler: telefon istese de gözlem verisi yollayamaz.
- Servis gözlem verisini yalnız bu bağlantıya yazar: `eren.db`'ye girmez, servis günlüğüne yalnız sayı, kod, şema
  alan adı ve cihaz kimliği, hata için yalnız hata türü yazılır (`server/test/gozlem-kanal.test.ts`, `gozlem-uctan-uca.test.ts`). Kanal
  modülünü (`gateway-gozlem.ts`) yalnız gateway, Kulis'i yalnız `ana` içe aktarır; asistan araçlarının ve konuşmanın
  içe aktarma kapanışında ikisi de yoktur (`kulis-bagimlilik.test.ts`).
- Arama sorgusu (v2) yalnız Kulis günlüğünde ve bu bağlantıda durur: servis günlüğüne, `eren.db`'ye ve hata metnine
  girmez; tarayıcının tam adresi ve sayfa başlığı hiçbir dosyaya yazılmaz (`kulis-siteler.test.ts`,
  `kulis-site.test.ts`). Başlık geçmişten hiç okunmaz (`kulis-gecmis.test.ts`).

## Vektörler

`protocol/vektorler/gozlem-mesaj.json`:

- `surum`: en yeni sürüm (2); `surumler`: servisin kabul ettikleri (`[1, 2]`).
- `asagi[]`, `yukari[]`: `{ad, ham, gecerli, tur?, kod?, baglanti?}`; `ham` çerçevenin kendisi, `gecerli` ise `tur`
  beklenen `type`, değilse `kod` beklenen hata (`gecersiz_mesaj`, `protokol_uyumsuz`, `mesaj_cok_buyuk`). `baglanti`
  verilmişse çözücü o sürüme sabitlenmiş bağlantıdaymış gibi çözer; verilmemişse ilk çerçeve gibi (1 ya da 2). Sürüm 1
  örnekleri değişmeden durur (eski istemcinin sözleşmesi); sürüm 2 örneklerinin adı `v2 ` ile başlar. Tek sürüm
  konuşan istemci `baglanti`'sı kendi sürümü olmayan örnekleri atlar; `baglanti` alanı olmayan ve `v`'si servisin
  kabul ettiği başka bir sürüm olan örnekleri geçerli ya da geçersiz fark etmeksizin `protokol_uyumsuz` sayar
  (bağlantısı kendi sürümüne sabittir); gerisini olduğu gibi sınar. Kotlin istemcisi iki sürümü de konuştuğu için
  hiçbir örneği atlamaz: `baglanti`'lı örneği o sürüme sabit, `baglanti`'sızı ilk çerçeve gibi çözer; atlanan örnek
  sayısı sıfır olmalıdır, sürüm 2 örneklerinin hepsi koşmalıdır (`PcKanalVektorTest.kt`). Biçim
  `cihaz-mesaj.json` ile aynı. Her mesaj türü ve her kayıt tipi için geçerli örnek; yukarıda veri taşımaya çalışan
  çerçevelerin (kayıt, başlık, serbest metin, zaman aralığı, aşağı türleri) hepsi geçersiz örnekte.
- `imza.metinler[]`: `{girdi, metin}` iki rol için; `imza.ornek`: `{acik_anahtar (SPKI DER base64), metin, imza}`
  gerçek P-256 imzası (telefon rolü).
- `kayit_anahtari[]`: `{kayit, anahtar}`: `gozlemKaydiAnahtari` çıktısı (örnek; telefonun anahtarının bununla bayt
  bayt aynı olması gerekmez, bkz. "Kayıt kimliği ve tekilleştirme").

Kotlin tarafı bu dosyayı kendi çözücüsü, imza doğrulaması ve tekilleştirme anahtarıyla sınamalıdır.

## Servis tarafı

- Yol `gateway.ts`'te dağıtılır (`/gozlem` → `gateway-gozlem.ts`); yalnız `ana` gözlem yüzünü verince dinlenir.
- Gözlem yüzü Kulis modülündedir (`kulis.ts` `gozlem`): yoklayıcıyla aynı iş sırasında koşar. Kaynak kapalıyken de
  çalışır (günlük diskten okunur); diskte günlük yoksa `gunluk_id: null` döner ve hiçbir dosya oluşturmaz.
- Kurulum: yeni yapılandırma yok. Servis güncellenip yeniden başlayınca yol açılır (`SERVIS.md` "Kulis").
