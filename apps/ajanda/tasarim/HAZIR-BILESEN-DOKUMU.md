# Sahne: elle yazılmış altyapı ve hazır karşılıkları (döküm)

Amaç: hazır bir bileşenin yaptığı işi elle yazdığımız yerleri bulmak. Bu bir yeniden yazım kararı değil.
Bugünkü bağımlılıklar: Compose BOM 2026.06.01 (Compose 1.11.4; yalnız `ui` + `foundation`, Material3 yok),
activity-compose 1.13.0. Bu sürüm `lifecycle-runtime-compose`, `lifecycle-viewmodel`, `savedstate` ve
`navigationevent-compose` 1.0.0'ı derleme kapsamında (`compile`) birlikte getiriyor: bunları kullanmak yeni bağımlılık sayılmaz.
Release'te `isMinifyEnabled = false`: R8 kapalı. Yeni eklenen her kütüphane debug'da olduğu gibi release'te de tam boyuyla APK'ya girer.
Kod yolları `app/src/main/kotlin/dev/eren/ajanda/` altında. Klasör adı yazılmayan dosyalar `ekran/sahne/` altındadır.

Hata sayımı 40 bulgudan yapıldı: U1 11, U2 11, G 9, H 9.

| Parça (dosyalar) | Hazır karşılık | Elle yazma gerekçesi | Hata (kod) | Öneri (bedel) |
|---|---|---|---|---|
| Gezinme yığını ve geçişler: `gezinme/Gezgin.kt`, `gezinme/SahneGezinme.kt` | Navigation Compose ya da Navigation3 `NavDisplay` (öngörülü geri, durum saklama süsleyicisi). Geri olayı için `NavigationBackHandler` (navigationevent-compose, zaten sınıf yolunda; `onBackCancelled`/`onBackCompleted` ayrı) | Yığın için güçlü: Düzenle katmanı artıdan büyüyen daireyle açılıyor ve alt çubuk aynı `Transition`'a bağlı; yığın küçük (sekme ve 3 katman). Geri olayını işlemek için zayıf: vazgeçme `CancellationException` ile yakalanıyor | 3: U1 vazgeçince donma, U1 akışı toplamadan dönme, H1 (H1 hedefin kimliğiyle ilgili; kütüphane bunu önlemezdi) | Yığın kalsın. Geri olayı `NavigationBackHandler`'a geçsin (küçük) |
| Paylaşılan öğe geçişi: `bilesen/Paylasim.kt`, `SahneGezinme.kt` (`paylasilanLevha`) | `SharedTransitionLayout` (zaten kullanılıyor) | Zaten hazır bileşen | 0 | Kalsın |
| Tost ve geri al: `bilesen/Tost.kt`, `veri/TostKanali.kt` | Material3 `SnackbarHostState` ve özel `SnackbarHost` içeriği (görünüşü bütünüyle bizim) | `Tost.kt` için zayıf: 96 dp, hap ve 220 ms içerik yuvasına verilebilir; eylemin tek kez çalışması ve TalkBack süresi Snackbar'da hazır. `TostKanali.kt` için güçlü: ekranlar arası geri alma ve gerçek saatle üst sınır Snackbar'da yok | 3: U2 çift "Geri al" ve döndürmede kayıp, G3, H3 (Snackbar yalnız çift eylemi önlerdi) | `Tost.kt` hazır bileşenin üstüne ince katman olabilir ama Material3 ister. R8 açılana kadar kalsın (orta) |
| Sağa çekerek tamamlama: `bilesen/SagaCek.kt` | foundation `AnchoredDraggableState` (BOM'da var). Material3 `SwipeToDismissBox` | Görünüş Sahne'ye özgü (arkada `b` zemini, tik, "Bitti"). Davranış için zayıf: 0/150 dp çapa, 84 dp eşik ve 800 dp/s hız parametreyle verilir. SAHNE §8.3 de bunu öneriyor | 2: U2 kilitte yeniden kurulma, U2 sistem geri hareketiyle çakışma (ikisini de hazır bileşen önlemezdi) | `AnchoredDraggable` üstüne ince katman (küçük) |
| Aşağı çekerek kapatma: `ekranlar/AyrintiEkrani.kt` (NestedScroll) | `AnchoredDraggable` ve `nestedScroll`. `ModalBottomSheet`'in kapanışı | Güçlü: çekme yalnız kapaktan başlıyor, ölçek `1 − d/1600`, levhaya küçülerek kapanıyor ve öngörülü geriyle aynı küçülmeyi paylaşıyor (§5.7 bunu bilerek seçti) | 0 | Kalsın |
| Katmanlar, pencereler, kenar payları: `ekranlar/Ortak.kt`, `bilesen/DurumParcalari.kt` (SahnePenceresi), `ekranlar/FormSecenekleri.kt` (DilimPenceresi) | `Dialog` (zaten kullanılıyor), `WindowInsets.safeDrawing`. Alt sayfa yok, `ModalBottomSheet` gerekmiyor | Katmanlar tam ekran ve gezinmenin parçası | 1: U1 çentik payı | Kalsın |
| Mezura saat seçici: `bilesen/Mezura.kt`, `bilesen/MezuraDurumu.kt`, `bilesen/MezuraHesap.kt`, `bilesen/MezuraSerit.kt` | Material3 `TimePicker` (kadran), platform `TimePicker` | Güçlü: §8.4'teki ürün kararı (5 dk adımlı şerit, takımdan boyama, adım titreşimi, TalkBack eylemleri) | 0 | Kalsın |
| Liste ve ızgara: `ekranlar/BugunMozaik.kt`, `veri/MozaikPlani.kt`, `ekranlar/TakvimIzgarasi.kt` (özel `Layout`'lar) | `LazyVerticalGrid` (`GridItemSpan`). `LazyColumn` zaten kullanılıyor | Takvimde güçlü: hafta başına dönem şeridi ve kayan tek leke (`animateBounds`). Mozaikte orta: plan küçük, `Layout` yetiyor | 1: U2 açılış hareketinin kaydırınca yeniden oynaması (hazır `LazyColumn`'un kullanım tuzağı) | Kalsın |
| Durum tutma: `SahneEtkinligi.kt` (AndroidViewModel), `veri/BugunDeposu.kt`, `veri/KardesDepo.kt`, `veri/TakvimDeposu.kt`, `veri/FormDeposu.kt`, `veri/AyrintiDeposu.kt` | ViewModel ve StateFlow (zaten kullanılıyor), `collectAsStateWithLifecycle`, `SavedStateHandle`, `limitedParallelism(1)` | Çekirdek (JNA) çağrılarının tek iş parçacığında koşması gerekiyor; `Executor` için gerekçe var | 3: U2 kilidin takılı kalması, G4, H6 | Zaten hazır bileşenin üstünde ince katman. Kilit depoya taşınsın (öneri 3, orta) |
| Hareket sürücüsü ve kilitler: `ekranlar/BugunHareketleri.kt` | yok (`Animatable` ve `Transition` hazır, ama kilitle model dondurma Sahne'ye özgü) | Güçlü: §5.2, §5.4 ve §5.5'te hareket sürerken eski model donuk gösteriliyor | 3: U2 ayar değişince kilit kaybı ve çift tamamlama, G1, H2 | Kalsın. Kilidin tek kaynağı depo olsun (öneri 3, orta) |
| Tema ve koyu kip: `tema/SahneTema.kt`, `tema/SahneRenkleri.kt`, `tema/SahneYazi.kt`, `tema/Simgeler.kt`, `bilesen/Levha.kt` | `MaterialTheme` ve `ColorScheme` | Güçlü: levha takımları anlam taşıyor, dinamik renk yok (§1.3) | 1: U1 levha alt satırının kontrastı (renk değeri; hazır tema önlemezdi) | Kalsın |
| "Hareketi azalt" izleme: `tema/SahneHareket.kt` (`sistemHareketi`) | yok (Compose sistemin animasyon ölçeğini vermiyor) | Güçlü: §6 | 1: U1 ölçek geri açılınca takılı kalma | Kalsın |
| Sayı ve metin hareketleri: `AnimatedContent` kullanımları, `ekranlar/FormParcalari.kt` (`sallanma`, `kademeliGiris`) | `AnimatedContent`, `animate*AsState` (zaten kullanılıyor) | Zaten hazır bileşen | 0 | Kalsın |
| Düğmeler ve erişilebilirlik: `bilesen/Dugmeler.kt`, `bilesen/Satirlar.kt` (BitenHapi), `bilesen/SahneCubugu.kt`, `ekranlar/FormParcalari.kt` (FormHapi) | Material3 `IconButton`, `NavigationBar`, `minimumInteractiveComponentSize`. foundation `clickable`, `selectable`, `toggleable` zaten kullanılıyor | Görünüş için güçlü: 44–46 dp görünür daire, yazı sığmayınca yalnız simge. 48 dp alt sınırı her yerde elle sağlamak için zayıf | 3: U1 48 dp altı hedefler, U1 alt çubuğun ezilmesi, G6 44 dp | Tek bir dokunma alanı Modifier'ı (`minimumInteractiveComponentSize`'ın Material3'süz eşi) (küçük) |
| Fotoğraf seçici ve görsel: `ek/FotografSecici.kt`, `ek/EkGorseli.kt`, `ek/Kucultucu.kt`, `ekranlar/AyrintiFotograflari.kt` | PhotoPicker (`PickVisualMedia` zaten kullanılıyor), platform `LruCache` ve `BitmapFactory`. `ImageDecoder` API 28+ (Coil yok) | minSdk 26, EXIF yönü, 4 MiB sınırı | 0 | Kalsın |
| Etkinlik ve manifest: `SahneEtkinligi.kt`, `src/main/AndroidManifest.xml`, `src/debug/AndroidManifest.xml` | `enableEdgeToEdge` (kullanılıyor), androidx.startup | Altyapı değil | 4: U1 iki başlatıcının aynı görevi paylaşması, U1 AndroidX'in birleşik manifeste kattıkları, U1 API 26–28 gezinme perdesi, G8 emoji2 | Kalsın. Her yeni AndroidX bağımlılığından sonra birleşik manifest denetlensin |
| Lisans ekranı: `ekranlar/KatmanYerTutuculari.kt`, `tasarim/LISANSLAR.md` | AndroidX'te yok | Altyapı değil | 2: U1, G7 | Kalsın. Her yeni bağımlılık bir lisans satırı ekler |
| İş mantığı (UI altyapısı değil): `veri/BugunDenetleyici.kt`, `veri/TakvimSahneDenetleyici.kt`, `veri/KayitKurucu.kt`, `veri/AyrintiModeli.kt`, `ekranlar/KatmanYerTutuculari.kt`, `cizim/CizimOnerisi.kt` | yok | Uygulamanın kendi kuralları | 13: U2 iptalin TAMAM'a dönmesi, süren işin "geçti" sayılması, kalanlardan tamamlananın kaybolması, okuma hatasında gidip gelme, yer tutucunun "Bitti"si. G2, G5, H4, H5, H7, H8. G9, H9 | Kalsın |

**Sonuç.** 40 bulgunun 13'ü iş mantığında, 7'si manifest, lisans ve tema değerlerinde. Elle yazılmış UI altyapısına
düşen 20 bulgunun 9'u kilit ve durum üçlüsünde (depo, hareket sürücüsü, tost). Hazır bir bileşen bu 40 bulgudan
olsa olsa 4–5'ini önlerdi: öngörülü geride 2, çift "Geri al"da 1, dokunma hedeflerinde 1–2. Toptan Material3'e ya da
Navigation'a geçiş hata riskini kayda değer azaltmaz. Davranışı hazır bileşenden alıp görünüşü kendimiz çizmek her
satırda mümkün: `SnackbarHost` içeriği, `AnchoredDraggable` ve `NavigationBackHandler` hiçbir görsel getirmiyor.
Bu yüzden "şablon kokmasın" hedefiyle çelişmiyorlar.

**Öneriler** (APK etkileri tahmindir, ölçülmedi):
1. **Öngörülü geri → `NavigationBackHandler`** (`SahneGezinme.kt`). Vazgeçme ve tamamlanma ayrı geri çağrılarla
   gelir. Böylece `CancellationException` yakalamaya ve "akışı boşa topla" geçici çözümüne gerek kalmaz; U1'in iki
   bulgusunun kök nedeni budur. Yığın (`Gezgin`) ve daire geçişi aynen kalır. Bedeli küçük, APK etkisi yaklaşık 0
   (kütüphane zaten APK'da). İmza navigationevent 1.0.0 belgesinden doğrulanmalı.
2. **`SagaCek.kt` → foundation `AnchoredDraggableState`** (0/150 dp çapa, 84 dp eşik, 800 dp/s). Elle yazılmış hız
   izleme, yerine oturma ve kesinti işleri kalkar, görünüş değişmez. Bulunan iki hatayı önlemezdi; ama hareketin
   ortasında kesilme gibi henüz görülmemiş hata sınıfını kapatır. Bedeli küçük, APK etkisi 0 (`foundation` içinde).
3. **Kilitlerin tek kaynağı depo olsun** (`BugunHareketleri.kt` ile `BugunDeposu.kt`/`KardesDepo.kt`).
   "İşlemde/gösterimi bekliyor" durumu depo modelinin (StateFlow, ViewModel'de) parçası olsun, hareket yalnız bundan
   türesin. Bu bir hazır bileşen değil, zaten kullanılan ViewModel + StateFlow deseninin tutarlı uygulaması. En
   yoğun hata kümesini hedefler (U2 ×2, G1, H2, H6). Bedeli orta, APK etkisi 0.

Önerilmeyen: yalnız tost için Material3 eklemek. R8 kapalıyken dex'e tahminen +3–5 MB, APK'ya sıkıştırılmış +1,5–2,5 MB
ekler; R8 açılırsa yalnız kullanılan parça kalır, tahminen 100–300 KB. Navigation Compose kotlinx-serialization'ı da
getirir (R8'siz tahminen +1–2 MB); Navigation3'ün Compose 1.11 ile uyumu doğrulanmadı. R8'i açmak (JNA için keep
kuralları) ayrı bir karardır ve Material3 tartışmasının ön koşuludur.
