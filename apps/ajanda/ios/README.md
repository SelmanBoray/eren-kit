# Ajanda — iOS / iPadOS kabuğu

Android kabuğunun (`../android`) iOS karşılığı: **aynı Rust çekirdeği** (`../cekirdek`) UniFFI ile Swift'e
bağlanır, ekranlar SwiftUI'dır. İş mantığı, eşitleme protokolü, alarm planı ve yerel depo çekirdekte
olduğundan iki platform aynı kuralla çalışır; bu dizin yalnız platform kabuklarını içerir.

Durum: **deneme sürümü (0.1.0)**. iPhone ve iPad (iOS 17+), simülatörde ve uçtan uca denendi (aşağıda).
Gerçek cihazda henüz denenmedi.

## Ne var

| Parça | Dosya | Android karşılığı |
|---|---|---|
| Kimlik (`KimlikKabugu`): P-256 cihaz anahtarı anahtarlıkta, SPKI DER, ECDSA DER | `Ajanda/Kabuk/AnahtarlikKimlik.swift` | `kimlik/KeystoreKimlik.kt`, `P256.kt` |
| Zaman (`ZamanKabugu`): java.time kuralı (yaz saati boşluğu/çakışması, öncül Gregoryen) | `Ajanda/Kabuk/SistemZamani.swift` | `kabuk/JavaZaman.kt` |
| Alarm (`AlarmKabugu`): yerel bildirim (UNUserNotificationCenter) | `Ajanda/Kabuk/BildirimAlarmi.swift` | `alarm/AlarmPlanlayici.kt` |
| Ağ (`Tasima`): URLSessionWebSocketTask, yeniden bağlanma, ping, arka plan eşitlemesi | `Ajanda/Ag/BaglantiYoneticisi.swift` | `ag/` (`AgStratejisi.kt` sayıları) |
| Ekranlar: Ajanda (tarihli), Tarihsiz + taslaklar, Takvim (ay + gün), ayrıntı, form, eşleştirme (QR/yapıştır), ret listesi, birleştirme onayı, silinenler, dışa/içe aktarma | `Ajanda/Ekran/` | `ekran/`, `kimlik/`, `aktarma/`, `birlestirme/` |

Yok (bilerek): Kulis/gözlem (Android'e özgü kullanım istatistiği API'leri), Sahne/Defter görsel yüzü,
fotoğraf ekleri, bölge (konum) hatırlatması. v3 alanları gösterilir, düzenlenmez (Android'deki
`V3_YAZMA_ACIK` kapısıyla aynı).

## iOS'a özgü kararlar

- **Hatırlatma = yerel bildirim.** İçerik kurulurken belli olmalı; kayıt başlığı alarm kuyruğunda okunur
  (geri çağrı etki kilidi altındadır, çekirdeğe yeniden girmez). Uygulama öndeyken bildirim çekirdeğe
  sorulur (`alarmCaldi`); kayıt arada değiştiyse gösterilmez. Uygulama kapalıyken gösterilenler açılışta
  `alarmCaldi` ile teslim işaretlenir (yoksa çekirdek bunları "kaçırıldı" özetiyle yeniden gösterirdi).
- **64 bildirim sınırı.** iOS uygulama başına en yakın 64 bekleyen bildirimi tutar; çekirdeğin bütçesi
  400'dür. Fazlası her açılışta (`alarmlariYenidenKur`) sıraya girer.
- **Saat/dilim değişimi** (`NSSystemClockDidChange`, `NSSystemTimeZoneDidChange`) `alarmlariYenidenKur`
  çağırır; bildirim tetikleri görelidir, aynı numarayla yeniden kurulur.
- **Arka plan eşitlemesi** `BGAppRefreshTask` (en erken 15 dk; zamanı iOS seçer, garanti değildir).
  Oturum: bağlan, `canli && kuyrukta == 0` olunca kapat, üst sınır 25 s. Yerel kipte bağlanmaz
  (birleştirme onayı yalnız ön planda).
- **Cihaz anahtarı** Secure Enclave'de değil, anahtarlıkta (`AfterFirstUnlockThisDeviceOnly`): arka
  planda kilitli ekranda imzalayabilsin, simülatörde de çalışsın; yedekle başka cihaza geçmez.
  Veritabanı da iCloud/iTunes yedeğinden hariçtir (eşleşme cihaz anahtarına bağlı).
- **ATS:** servis `ws://` konuşur (Tailscale tüneli şifreler), `NSAllowsArbitraryLoads` açık.

## Derleme

Gereksinimler: Xcode 16+ (27.2 ile denendi), `xcodegen`, rustup araç zinciri ve hedefler:

```sh
rustup target add aarch64-apple-ios aarch64-apple-ios-sim
cd apps/ajanda/ios
./derle.sh test        # Rust -> XCFramework + Swift bağlamaları + Xcode projesi, simülatörde testler
./derle.sh simulator   # cikti/Ajanda-simulator.app.zip
./derle.sh ipa         # cikti/Ajanda-unsigned.ipa
./derle.sh hepsi
```

`Uretilen/` (XCFramework, `ajanda_cekirdek.swift`), `Ajanda.xcodeproj` ve `Ajanda/Info.plist` üretilir,
git'e girmez. Xcode'da açmak için önce `./derle.sh hazirla`, sonra `Ajanda.xcodeproj`. Kendi cihazına
kurmak için Xcode'da *Signing & Capabilities* altında ekibini seç (Bundle ID gerekirse değiştir).

Notlar: Simülatör dilimi yalnız arm64 (Apple Silicon). Simülatör derlemesi geçici (`-`) imzalanır:
imzasız derlemede anahtarlık yetkisi olmaz (`errSecMissingEntitlement`, -34018) ve cihaz anahtarı
saklanamaz. `derle.sh`, PATH'teki başka bir `cc`'ye takılmamak için `CC=/usr/bin/clang` verir.

## Kurulum (yayın dosyaları)

- **Ajanda-unsigned.ipa**: imzasızdır; AltStore, SideStore ya da Sideloadly kendi Apple kimliğinizle
  imzalayıp kurar (ücretsiz hesapta 7 günde bir yenilenir). TrollStore'lu cihazda doğrudan kurulur.
- **Ajanda-simulator.app.zip**: `unzip` sonra `xcrun simctl install booted Ajanda.app`.

## Doğrulama (2026-12-03, bu makine)

- `./derle.sh test`: 9 test geçti (zaman: İstanbul, New York yaz saati boşluğu ve çakışması, 1500 yılı;
  anahtarlık P-256 üret/imzala/doğrula/sil; gerçek çekirdekle ekle-listele-takvim-düzenle-tamamla-sil-geri
  yükle-dışa aktar-önizle).
- Simülatörde (iPhone 17 Pro, iOS 26): kayıt ekleme, liste, takvim, ayarlar.
- **Uçtan uca, gerçek servis koduyla:** `apps/phone/server`'ın gerçek gateway'i, ajanda modülü ve
  WebSocket'i (Tailscale'siz makinede adres yönlendirmeli geçici düzenek) ile: QR'ın Rust'ta çözülmesi,
  parmak izi, eşleştirme (`pair_request`/imza), yerel kayıtla birleştirme onayı, telefondan PC'ye ekleme,
  PC'den telefona canlı kayıt, telefonda tamamlamanın PC'ye gitmesi. Yönlendirme yalnız DEBUG
  derlemesindedir (`AJANDA_ADRES_YONLENDIR`); yayın derlemesinde yoktur.
- Denenmedi: gerçek cihaz, gerçek Tailscale, arka plan eşitlemesinin iOS'ta ne sıklıkla çalıştığı,
  bildirimin uygulama kapalıyken çalması.
