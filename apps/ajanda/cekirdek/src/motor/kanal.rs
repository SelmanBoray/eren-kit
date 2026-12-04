//! SAHİBİ: R4. `/ajanda` kanal durum makinesi (sans-IO). Akış `docs/AJANDA.md` "Kanal akışı":
//! eşleştirme bekliyorsa `pair_request` -> `pair_result` (aynı bağlantıda sürer); eşleşmişse `hello` ->
//! `auth_challenge` (PC imzasını `KimlikKabugu.dogrula`) -> `auth_response` (`KimlikKabugu.imzala`) ->
//! `welcome` -> telafi (`kayit`...`esitlendi`) -> canlı; `esitlendi`'den sonra kuyruk birer birer.
//! Kurallar: `kural::{esitleme, kuyruk, birlesim, ornek}`.
//!
//! Çerçeve kuralı: her gelen çerçeve bağlantının sürümüyle `ajanda_asagi_coz_surum`'dan geçer, her giden
//! çerçeve onunla yazılır (`kodla_surum`); geçersiz ya da aşamaya uymayan çerçeve
//! (`welcome`'dan önce `kayit` gibi) bağlantıyı kapatır (`Etkiler.kapat`, aşama `Kapaniyor`: Kotlin
//! `baglanti_kapandi` diyene dek gelenler yok sayılır). `error` çerçevesi `son_hata`'ya yazılır, bağlantı
//! kapatılır. Çerçeve işlenirken depo hatası olursa da kapatılır: yarım telafi bir sonraki bağlantıda
//! baştan yapılır.
//!
//! Sürüm uyumu (D5, `docs/AJANDA.md` "Sürüm uyumu"; durum `KanalSurumu`):
//! - Bağlantı kümenin en büyüğüyle (`Surum::EN_YENI`) açılır; `pair_request` ve `hello` aynı sürümdedir.
//!   Bağlantının sürümü durumda tutulur, bütün çerçeveler onunla çözülür ve yazılır.
//! - `protokol_uyumsuz` (bağlantının sürümüyle ya da dondurulmuş zarfla başka sürümden okunan ret çerçevesi;
//!   ya da `auth_challenge`'dan önce çerçevesiz kapanış 1002: sonrasında servis sürümü kabul etmiştir, 1002
//!   sıradan kopmadır) kararı `ajanda_geri_dusus`'tür. `YenidenDene`:
//!   düşülen sürüm saklanır, bağlantı kapanır, `surum_uyusmazligi` yazılmaz, önceki `protokol_uyumsuz` kalkar (kabuk sıradan kopma
//!   gibi kısa beklemeyle yeniden bağlanır; yeni bağlantı düşülen sürümle açılır). `UygulamaEski`/`ServisEski`/`Bilinmiyor`:
//!   `son_hata = protokol_uyumsuz` ve `surum_uyusmazligi` (yeniden bağlanmayı geri çekmek kabuğun işidir).
//!   Hiçbir kayıt, kuyruk ya da alarm değişmez.
//! - Düşülen sürüm süreç boyunca tutulur; `YUKARI_DENEME_MS` dolunca bir sonraki bağlantı yeniden en
//!   büyükle açılır (servis bu arada güncellenmiş olabilir; eski serviste bedeli bir ret ve bir yeniden
//!   bağlanmadır). Düşülen sürümle açık kalan bağlantı o süre dolunca kasıtlı kapatılır (`yukari_denemesi`):
//!   servis bağlantı açıkken (ya da düşüşten kısa süre sonra yeniden başlayıp) güncellendiyse telefon alt
//!   sürümde kalmaz.
//! - Bağlantının sürümünden başka sürümlü öteki ret çerçeveleri (ör. sürüm sabitlenmeden önce gelen
//!   `zaman_asimi`) dondurulmuş zarfla (`ajanda_donmus_hata_oku`) okunur ve kodun kendisi olarak işlenir;
//!   geri düşüşe yol açmaz. Ret olmayan başka sürümlü çerçeve sözleşme dışıdır: `protokol_uyumsuz`, yönü
//!   çerçevenin `v`'sinin kümeye göre yeri (`kume_yonu`).
//! - v3 `hello` istemcinin yeteneklerini (`ISTEMCI_YETENEKLERI`) yollar; `welcome.yetenekler` bağlantının
//!   durumunda saklanır.
//! - Sunucu kopyası alt sürümlü bir bağlantıyla dolduysa (`KOPYA_SURUMU`; v3 öncesi kurulumda yok, 2
//!   sayılır) üst sürümlü ilk bağlantı tam telafi ister (`hello` boş kopya gibi): v2 bağlantıda gelmeyen
//!   v3 alanları değişmemiş kayıtlarda da gelir.
//! - v2 bağlantıda kuyruğun v3 alanı taşıyan işlemi ertelenir ("Erteleme" aşağıda): v2'de gidebilen kısım
//!   yerinde gider, v3 kalanı kuyrukta kalır ve servisle v3 konuşulan ilk bağlantıda kendiliğinden gider.
//!   Hiçbiri kuyruğu tıkamaz, hiçbir alan sessizce düşmez, ertelenen kalan kendi başına ret listesine gitmez:
//!   yalnız kullanıcı atınca ("Serbest bırakma") ya da bölünmüş bir `ekle`'nin v2 kısmı ret aldığında gider; o
//!   zaman v3 kalanı ayrı girdi olmaz, `ekle`'nin ret girdisine katılır (girdi bütün `ekle`'dir) ve kuyruktan
//!   çıkar (R3, `ret_listesine_tasi`, `islem.rs` `reddedilen_eklenin_kalani`). Aynı kaydın arkasındaki `sil` öne
//!   geçmez: "Sıra".
//!
//! Erteleme (v2 servis, v3 alanı). Bilinen servis sürümü `meta.servis_surumu`'dur (`SERVIS_SURUMU`: her
//! `welcome`'da o bağlantının sürümü yazılır; göç gerekmez, yoksa bilinmiyor sayılır). Erteleme yalnız bağlı
//! kipte ve bilinen servis sürümü v3'ten küçükken vardır (`erteleme_surumu`); yerel kipte hiç yoktur (servis
//! yok, v3 alanları kısıtsız: yerel yazar doğrudan uygular).
//! - Satırın hali (`kuyruk_ertelemeleri`): bekleyen satırın işlemi o sürümde gidemeyen alan taşıyorsa
//!   ertelenen değişikliği vardır; hiç gidecek kısmı yoksa (yalnız v3 alanı değiştiren `guncelle`) satır
//!   bütünüyle ertelenmiştir. Ayrı bir sütun yoktur: hal işlemden, bilinen sürümden ve kaydın önceki
//!   satırlarından hesaplanır.
//! - Sıra: kuyruk yine sırayla, birer birer gider; bütünüyle ertelenmiş satır yerinde kalır ve atlanır
//!   (arkasındaki alan işlemleri gider). Karma satır kuyruğun başına gelince bölünür (`v3_kalanini_ertele`,
//!   tek işlem): satır yerinde v2 kısmına döner (aynı `islem_id`, deneme, an) ve hemen yollanır; v3 kalanı
//!   yeni bir `islem_id`'yle hemen arkasına girer. v2 kısmı sonra gelen bir işlemin ardına geçmez. Kaydın
//!   sırası şu hallerde tutulur (satırla birlikte kaydın arkasındaki bütün satırları da bütünüyle ertelenmiş
//!   sayılır, v3'te sırayla gider): ertelenmiş satırın arkasındaki `sil`/`geri_yukle`/`ekle` (ertelenen
//!   değişiklik silinmiş kayda gidip ret listesine düşmesin) ve daha önce v3'te bütün olarak yollanmış
//!   (`deneme > 0`) karma satır (bölünmez: servis onu uygulamış olabilir; v3 kalanı yeni kimlikle ikinci kez
//!   uygulanıp PC'de arada değişen alanı ezmesin, bütün satır aynı `islem_id`'yle gider).
//! - Çakışma: ertelenen satırlar yalnız v3 alanlarına dokunur, onları atlayan v2 satırları yalnız v2
//!   alanlarına; aynı v3 alanına sonradan dokunan değişiklik de ertelenir ve sırada arkadadır: v3'te sırayla
//!   gidince sonraki kazanır, ertelenen onun üstüne yazmaz. İyimser hal (görünen kopya) kuyruğun sırasıyla
//!   hesaplanır; kayıt v3 alanlarıyla görünmeye devam eder.
//! - Ertelenen satır yollanmaz: denemesi artmaz, `Kopma` sayılmaz, kendiliğinden hiç atılmaz. Telafiler (tam
//!   ya da artımlı) onu taze kopya üstüne yeniden uygular. v3 bağlantının `welcome`'u bilinen sürümü 3 yapar;
//!   `esitlendi`'den sonra ertelenenler sıradaki yerlerinden gider.
//! - Kuyruk boşalması: `BaglantiDurumu.kuyrukta` bütünüyle ertelenmiş satırları saymaz (Kotlin'in "kuyruk
//!   boşalana dek" beklemeleri v2 serviste sonsuza dek beklemesin); onlar `BaglantiDurumu.ertelenen_islem`'dir
//!   (gönderilmemiş değişikliklerin toplamı `kuyrukta + ertelenen_islem`: kabuk "gönderilmemiş değişiklik
//!   yok" demeden ikisine de bakar). Ertelenen v3 değişikliği taşıyanların (karma dahil; sırası tutulan v2
//!   satırları, ör. bekleyen `sil`, sayılmaz) sayısı `baglanti_yetenekleri().ertelenen` (`ertelenenleri_at`'ın
//!   ret listesine koyacağı sayı), kayıt başına `KayitGorunumu.ertelenen` (yalnız ertelenmiş satırı olan
//!   kaydın `bekleyen`'i yanlıştır).
//! - Süresiz bekleme ve serbest bırakma: servis hiç güncellenmezse ertelenenler ve kaydın arkasında sırası
//!   tutulan satırlar (silme dahil) süresiz bekler. Kullanıcı `ertelenenleri_at` (kayıt ya da hepsi) ile
//!   ertelenen v3 değişikliklerini atıp kaydı serbest bırakır: her v3 değişikliği
//!   (yalnız v3 satırı bütünüyle, karma satırın v3 kalanı ayrı bir girdiyle) ret listesine `ertelenen_atildi`
//!   işaretiyle geçer (sessizce kaybolmaz; neden `teslim_edilemedi`), v2 kısımları yerinde kalır ve sırası
//!   tutulan satırlar bu serviste hemen gider; görünen kopya v3 değerini bırakır. Atılanın ne olduğu ret
//!   listesinde görünür (`RetGirdisi.v3_degisikligi`: konan alanlar ve kaldırılanlar; içerik `islem_json`'da
//!   durur). Daha önce (v3'te) yollanmış satırdan atılan `ERTELENEN_ATILDI_YOLLANMIS`'tır
//!   (`RetGirdisi.ulasmis_olabilir`: servis onu uygulamış olabilir). Kullanıcı `ertelenen_geri_al` ile atılanı
//!   yeniden uygular: girdi çıkar, değişiklik yeni kimlikle kuyruğun sonuna girer (v3'te gider); yerel kipte
//!   doğrudan uygulanır. Yolda olan satıra dokunulmaz; atma tek işlemdir. Yeniden uygulama atıldıktan sonra
//!   değişen alanı sessizce ezmez (C1): atma anındaki taban ret satırında durur (`ATMA_TABANI`), değişiklik
//!   kaydın şimdiki haline (gönderilmemiş değişiklikler dahil) karşılaştırılarak uygulanır (`geri_alma_plani`:
//!   tekil alanda çakışma bildirilir, listeler birleşir, hiçbir yeni öğe düşmez); bağlı kipte yalnız canlıyken
//!   ve PC'nin v3 hali biliniyorken (servis v3, v3 eşitlemesi bitti) yapılır.
//!   Ek dosyası: telefon bugün ek dosyası üretmez ve saklamaz (yalnız kayıttaki üstveri); ek deposu yazılınca
//!   ret listesindeki girdilerin `ekler`'i de başvuru sayılmalı, yoksa yeniden uygulanan değişiklik silinmiş
//!   dosyayı gösterir.
//! - Koparma ve depo değişimi (`yerel.rs` `bagli_kipten_cik`): ertelenenler öteki bekleyen satırlar gibi
//!   kuyrukla atılır; değerleri görünen kopyada (artık yerel gerçek) kalır, `KoparmaSonucu.gonderilmeyen_*`
//!   onları sayar (`gonderilmeyen_islem` = koparma anındaki `kuyrukta + ertelenen_islem`).
//!
//! Liste ertelemesi (v3 servis, `liste_birlesimi` yok; ölçü `Olcu::Liste`). Böyle bir servis `guncelle`'nin
//! `ekler`/`baglantilar`'ını tabana göre birleştirmez, yerine koyar: başka cihazın eklediği öğe düşer, eski kayıp
//! geri gelir. Giriş kapısı (`liste_kapisi`) yeni liste değişikliğini reddeder; yetenekli serviste kuyruğa girmiş
//! olanı gönderim anı tutar: yukarıdaki erteleme düzeniyle aynı (bölme, sıra, sayılar, `ertelenenleri_at`), yalnız
//! ertelenen kısım v3 alanlarının hepsi değil, liste alanlarıdır (`liste_bol`). `ekle` gider: yeni kaydın tam
//! halidir, tabanı ve birleştirilecek eşzamanlı değişikliği yoktur. Bilinen yetenekler `meta.servis_yetenekleri`'dir
//! (`SERVIS_YETENEKLERI`, `welcome`'da `servis_surumu` ile birlikte yazılır; yoksa bilinmiyor: liste ertelemesi
//! yok); ölçü `erteleme_olcusu`, gönderimde bağlantının kendisinden (`baglanti_olcusu`). Ret yerine erteleme:
//! değişiklik kullanıcı atmadıkça kaybolmaz, servis yeteneği kazanınca kendiliğinden gider.
//!
//! Telafi (`kural::esitleme` ile aynı anlam, SQLite'ta: `depo/kopya.rs`):
//! - `welcome{tam:false}`: `depo_id` yazılır; gelen `kayit`'ler sunucu kopyasına (yalnız büyük revizyon)
//!   ve görünen kopyaya `TELAFI_TAMPONU`'luk işlemlerle yazılır, `son_rev` her işlemde ilerler (kesilen
//!   artımlı telafi kaldığı yerden sürer; tampondaki yazılmamışlar `son_rev`'i de ilerletmemiştir).
//! - `welcome{tam:true}`: gelenler `telafi_kayitlari`'na toplanır; görünen kopya, alarmlar, `son_rev`,
//!   `depo_id` değişmez. `esitlendi`'de tek işlemde toplanan kopya sunucu kopyasının yerine geçer, görünen
//!   kopya yeniden hesaplanır (kuyruk taze kopya üstüne yeniden uygulanır), sonra bütün alarmlar
//!   (`alarm_senkronu(&[])`) ve `Degisim.tumu`. Kopmada toplanan atılır.
//! - Canlı `kayit` hemen (tek işlem) uygulanır.
//! - Yerel kipte (bağlanma sürüyor, `yerel.rs` "Geçişler"): `hello` boş kopya gibi gider, telafi hep tam
//!   sayılıp toplanır; `esitlendi`'de `yereli_kuyruga_dok` yerel kayıtları kuyruğa döker ve kip `bagli` olur.
//! - Bağlı kipte `welcome` saklı `depo_id`'den farklı `depo_id` getirirse (D2) önce `depo_degisti` kipi
//!   yerele çevirir (veri kalır, eşleşme kalır); bağlantı yukarıdaki yerel kip yolundan sürer.
//!
//! Kuyruk (`kural::kuyruk::ajanda_kuyruk_karari`): yalnız `Canli`'da, en çok bir işlem yolda. Yollanan satır
//! kalıcı olarak `yollandi` işaretlenir; sonucu gelmeden bağlantı biterse (ya da süreç ölürse: sonraki
//! açılışta) `Kopma` sayılır. Yollanmadan kopmak olay değildir. Geçici ret (`ic_hata`) aynı `islem_id` ile
//! hemen yeniden yollanır (sınır `ISLEM_DENEME`). Başarıda servis bir revizyon verdiyse ve o `kayit` henüz
//! gelmediyse satır "onaylandı" olur (iyimser hal görünmeye devam eder; sıra garanti değil). Bozuk satır
//! (JSON çözülmüyor) yollanmadan `gecersiz_islem` ile ret listesine geçer: arkasındakileri tıkamaz.

use std::collections::{BTreeMap, BTreeSet};

use super::eslesme::Eslesme;
use super::islem::reddedilen_eklenin_kalani;
use super::iyimser::{IyimserBaglam, Uygulama, gorunen_yenile, islem_coz, islem_uygula, istenen_govde, iyimser_hal};
use super::liste_temeli;
use super::{Etkiler, Motor, Ortam, TELAFI_TAMPONU};
use crate::depo::{KopyaTablosu, KuyrukSatiri, RetSatiri, anahtar};
use crate::hata::CekirdekHatasi;
use crate::kopru::tipler::{
    BaglantiAsamasi, BaglantiDurumu, BaglantiKipi, BaglantiYetenekleri, ErtelenenGeriAlma, GecmisSatiri, GecmisSayfasi,
    SurumUyusmazligi,
};
use crate::kural::esitleme::HelloAlanlari;
use crate::kural::kuyruk::{KuyrukKarari, KuyrukOlayi, ajanda_kuyruk_karari};
use crate::kural::liste::{AJANDA_LISTE_YETENEGI, ListeKurali, ListeOgesi, ajanda_liste_birlesimi};
use crate::model::json::{Nesne, Yazici};
use crate::model::metin::opak_id_mi;
use crate::model::kanonik::{base64_coz, base64_yaz};
use crate::model::{
    AJANDA_SURUMLERI, AjandaAlani, AjandaAsagi, AjandaDegisiklik, AjandaEslestirmeQr, AjandaGecmisGirdisi, AjandaIslem,
    AjandaKanalHatasi, AjandaKaydi, AjandaRetNedeni, AjandaYukari, Alan, CozumKodu, GeriDusus, ImzaRolu, KuyrukRetNedeni,
    Surum, SurumBolumu, V3Alanlari, V3Degisikligi,
    ajanda_asagi_coz_surum, ajanda_donmus_hata_oku, ajanda_geri_dusus, ajanda_kimlik_imza_metni,
};

/// WebSocket kapanış kodu 1002 (protokol hatası): servis bunu yalnız `protokol_uyumsuz` ile kullanır.
const KAPANIS_PROTOKOL_HATASI: i32 = 1002;

/// Düşülen sürümden yukarı yeniden deneme aralığı: bundan eski bir geri düşüşten sonraki ilk bağlantı yeniden
/// kümenin en büyüğüyle açılır; düşülen sürümle açık kalan bağlantı da bu süre dolunca, sonraki ilk köprü
/// çağrısında (gelen çerçeve, yazma, durum okuma; kabuk boştaki bağlantı için `BaglantiDurumu.yukari_deneme_ms`
/// anına yoklama kurar) yolda işlem ve yanıtı beklenen geçmiş isteği (en çok `GECMIS_BEKLEME_MS`) yokken kasıtlı
/// kapatılır (`yukari_denemesi`). Böylece servis güncellenince uygulama düşüşten bir saat sonra (bağlantı açık
/// olsa da) üst sürüme geçer: alt sürümde kalmak pahalıdır (v2
/// bağlantıda v3 alanlı işlemler ertelenir, PC'nin v3 alanları gelmez). Eski serviste bedeli saatte en çok bir
/// kısa ret ve bir yeniden bağlanmadır. Yolda işlem varken beklenir (sonucu gelmeden kapatmak `Kopma` sayılırdı).
pub(crate) const YUKARI_DENEME_MS: i64 = 60 * 60 * 1000;

/// v3 `hello`'nun istediği yetenekler (`AjandaYetenekler`: ASCII artan, tekil). `liste_birlesimi`: telefon
/// liste alanlarının (`ekler`, `baglantilar`) `guncelle`'sini servisin tabana göre birleştirmesine dayanır
/// (`kural::liste`); kesişimde değilse bağlı kipte liste değişikliği kapalıdır (`liste_kapisi`). `ek_yedegi`
/// ek yükleme ve indirme (`ek_*` çerçeveleri) yazılınca eklenir, öncesinde değil (servis yeteneği yalnız
/// istenince kesişime koyar). Test sabitler.
/// `bildirim_yolu`: telefon `bildirim` kökenini tanır ve bildirim eklemesini yollayabilir (`motor/bildirim.rs`).
pub(crate) const ISTEMCI_YETENEKLERI: [&str; 2] = [crate::model::bildirim::AJANDA_BILDIRIM_YETENEGI, AJANDA_LISTE_YETENEGI];

/// `meta` anahtarı: sunucu kopyasının dolduğu en düşük bağlantı sürümü (tam telafinin sonunda o bağlantının
/// sürümü; alt sürümlü bağlantının `welcome`'unda o sürüm). Yoksa 2 sayılır: v3 öncesi kurulumun kopyası v2
/// bağlantıyla doldu. Kopyadan büyük sürümlü bağlantı tam telafi ister (`hello_yolla`).
pub(super) const KOPYA_SURUMU: &str = "kopya_surumu";

/// `meta` anahtarı: bilinen servis sürümü, son `welcome`'un bağlantı sürümü ("Erteleme"). Yoksa bilinmiyor:
/// erteleme yok (bu sürümden önceki kurulum ilk `welcome`'a dek eskisi gibi sayar).
const SERVIS_SURUMU: &str = "servis_surumu";

/// `meta` anahtarı: bilinen servis yetenekleri, son `welcome`'un `yetenekler`'i (istenenlerle sunulanların
/// kesişimi; v2 bağlantıda boş) JSON metin dizisi olarak, ör. `["liste_birlesimi"]` ("Liste ertelemesi"). Yoksa
/// ya da okunamıyorsa bilinmiyor: liste ertelemesi yok (bu sürümden önceki kurulum ilk `welcome`'a dek eskisi gibi).
const SERVIS_YETENEKLERI: &str = "servis_yetenekleri";

/// Ertelemenin ölçüsü: bilinen servisin neyi taşıyamadığı ("Erteleme", "Liste ertelemesi").
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) enum Olcu {
    /// Alt sürümlü servis: o sürümün taşıyamadığı v3 alanları ertelenir (`AjandaIslem::surume_bol`).
    Surum(Surum),
    /// v3 servis, `liste_birlesimi` yok: `guncelle`'nin liste alanları ertelenir (`liste_bol`).
    Liste,
}

impl Olcu {
    /// Servis sürümü ve `liste_birlesimi`'nin sunulup sunulmadığından ölçü; ertelenecek bir şey yoksa `None`.
    fn sec(s: Surum, liste_birlesimi: bool) -> Option<Olcu> {
        if !s.v3_mu() {
            Some(Olcu::Surum(s))
        } else if !liste_birlesimi {
            Some(Olcu::Liste)
        } else {
            None
        }
    }

    /// İşlemin bu ölçüde gidecek kısmı ve ertelenecek kalanı.
    fn bol(self, islem: &AjandaIslem) -> SurumBolumu {
        match self {
            Olcu::Surum(s) => islem.surume_bol(s),
            Olcu::Liste => liste_bol(islem),
        }
    }
}

/// `Olcu::Liste`'nin bölümü: liste alanı taşıyan `guncelle`'nin liste dışı kısmı (v3 tekil alanları dahil) gider
/// (yoksa `None`), liste alanları aynı `kayit_id` ve `temel_revizyon`'la ayrı bir `guncelle` kalanına çıkar (servis
/// onu sonra o tabana göre birleştirir; araya giren kısım listeye dokunmaz). Öteki işlemler olduğu gibi gider:
/// `ekle` yeni kaydın tam halidir (tabanı yok; kayıt PC'de varsa servis `kimlik_cakisiyor` ile reddeder).
fn liste_bol(islem: &AjandaIslem) -> SurumBolumu {
    let butun = || SurumBolumu { gidecek: Some(islem.clone()), kalan: None };
    let AjandaIslem::Guncelle { kayit_id, temel_revizyon, degisiklik } = islem else { return butun() };
    if !liste_tasir(&degisiklik.v3) {
        return butun();
    }
    let mut gidecek = degisiklik.clone();
    let liste = V3Degisikligi {
        baglantilar: std::mem::take(&mut gidecek.v3.baglantilar),
        ekler: std::mem::take(&mut gidecek.v3.ekler),
        ..Default::default()
    };
    let guncelle =
        |degisiklik: AjandaDegisiklik| AjandaIslem::Guncelle { kayit_id: kayit_id.clone(), temel_revizyon: *temel_revizyon, degisiklik };
    SurumBolumu {
        gidecek: (!gidecek.bos_mu()).then(|| guncelle(gidecek)),
        kalan: Some(guncelle(AjandaDegisiklik { v3: liste, ..Default::default() })),
    }
}

/// Bilinen servis yetenekleri (`SERVIS_YETENEKLERI`); yoksa ya da okunamıyorsa `None` (bilinmiyor).
pub(super) fn servis_yetenekleri(d: &crate::depo::Depo) -> Result<Option<Vec<String>>, CekirdekHatasi> {
    Ok(d.meta_oku(SERVIS_YETENEKLERI)?.and_then(|m| serde_json::from_str::<Vec<String>>(&m).ok()))
}

/// Ertelemenin ölçüsü `meta`'dan (bilinen servis sürümü ve yetenekleri: yeniden başlatmada korunur): bağlı kipte
/// bilinen servis alt sürümlüyse `Surum`, v3 ama bilinen yetenekleri `liste_birlesimi`'ni içermiyorsa `Liste`;
/// yerel kipte, bilinmeyen sürümde ya da bilinmeyen yetenekte `None`. Gönderimde aynı ölçü bağlantının kendisinden
/// kurulur (`Motor::baglanti_olcusu`; `welcome` ikisini de yazar). Yalnız `Depo` okur (sorgular da çağırır).
pub(super) fn erteleme_olcusu(d: &crate::depo::Depo) -> Result<Option<Olcu>, CekirdekHatasi> {
    if d.yerel_kip_mi()? {
        return Ok(None);
    }
    let Some(s) = d.meta_oku(SERVIS_SURUMU)?.and_then(|m| m.parse::<i64>().ok()).and_then(Surum::coz) else {
        return Ok(None);
    };
    let liste = servis_yetenekleri(d)?.is_none_or(|y| y.iter().any(|a| a == AJANDA_LISTE_YETENEGI));
    Ok(Olcu::sec(s, liste))
}

/// Bir kuyruk satırının ertelemedeki hali (`satir_ertelemesi`).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(super) enum SatirErtelemesi {
    /// Ertelenen değişikliği yok (ya da erteleme yok).
    Yok,
    /// Bilinen sürümde gidecek kısmı var, v3 kalanı ertelenecek (karma satır, henüz bölünmedi).
    Kismen,
    /// Bilinen sürümde gidecek kısmı yok: satır bütünüyle ertelenmiş, yollanmaz.
    Tam,
}

/// Ertelemenin sürümü: bağlı kipte bilinen servis sürümü v3'ten küçükse o, değilse (yerel kip, v3 servis,
/// bilinmeyen sürüm) `None`. Yalnız `Depo` okur. Liste ertelemesini de kapsayan ölçü `erteleme_olcusu`'dur; bu
/// yalnız PC'nin v3 halinin bilinip bilinmediğine bakanlar içindir.
pub(super) fn erteleme_surumu(d: &crate::depo::Depo) -> Result<Option<Surum>, CekirdekHatasi> {
    if d.yerel_kip_mi()? {
        return Ok(None);
    }
    let s = d.meta_oku(SERVIS_SURUMU)?.and_then(|m| m.parse::<i64>().ok()).and_then(Surum::coz);
    Ok(s.filter(|s| !s.v3_mu()))
}

/// Satırların ertelemedeki halleri, kuyruk sırasıyla ("Erteleme" "Sıra"). `satirlar` kuyruğun (ya da bir
/// kaydın) satırlarıdır, sırayla; hal kaydın kendi önceki satırlarına bağlıdır, öteki kayıtlara bağlı değildir
/// (bir kaydın satırlarıyla hesaplanan hal bütün kuyrukla hesaplananla aynıdır). Onaylanmış, yollanmış ya da
/// çözülemeyen satır ertelenmiş sayılmaz. `Tam` olanlar:
/// - yalnız v3 alanı değiştiren `guncelle` (bu sürümde gidecek kısmı yok);
/// - daha önce yollanmış (`deneme > 0`) karma satır: bölünmez, bütünüyle bekler. Karma satır alt sürümde
///   bölünmeden yollanmaz, yani bir v3 bağlantıda bütün olarak gitmiştir ve servis onu uygulamış olabilir;
///   bölünse v3 kalanı yeni kimlikle ikinci kez uygulanır, arada PC'de değişen alanı eski değerle ezerdi.
///   Bütün satır v3'te aynı `islem_id`'yle gider (servis uyguladıysa önbelleğinden döner);
/// - kaydın bütünüyle ertelenmiş bir satırının arkasındaki `sil`, `geri_yukle`, `ekle` (öne geçseydi
///   ertelenen değişiklik silinmiş kayda gider, `kayit_silinmis` ile ret listesine düşerdi) ve kaydın bu
///   satırlarından ya da yukarıdaki karma satırdan sonraki bütün satırları (kaydın sırası tutulur).
///
/// Ertelenmiş satırın arkasındaki öteki alan işlemleri (`guncelle`, `durum`, `onayla`) öne geçer: ertelenen
/// yalnız v3 alanlarına dokunur, onlar yalnız v2 alanlarına (karma olan bölünür). `Olcu::Liste`'de aynı kurallar
/// liste alanlarıyla işler (`liste_bol`; "v3 alanı" yerine "liste alanı").
pub(super) fn kuyruk_ertelemeleri(satirlar: &[KuyrukSatiri], olcu: Option<Olcu>) -> Vec<SatirErtelemesi> {
    let Some(olcu) = olcu else { return vec![SatirErtelemesi::Yok; satirlar.len()] };
    // Bütünüyle ertelenmiş (yalnız v3) satırı olan kayıtlar ve sırası tutulan (bütün satırları bekleyen) kayıtlar.
    let mut ertelenmis: BTreeSet<&str> = BTreeSet::new();
    let mut tutulan: BTreeSet<&str> = BTreeSet::new();
    satirlar
        .iter()
        .map(|s| {
            if s.bekledigi_rev.is_some() || s.yollandi {
                return SatirErtelemesi::Yok;
            }
            let k = s.kayit_id.as_str();
            // Ucuz ön süzgeç: v3 alan adı geçmeyen ve kaydı ertelemede olmayan satır çözülmeden `Yok`'tur
            // (her durum okumasında bütün kuyruk çözülmesin; R6 ölçümü: 5 000 satırda çözmek ~0,4 s).
            if !ertelenmis.contains(k) && !tutulan.contains(k) && !v3_alani_gecebilir(&s.islem_json) {
                return SatirErtelemesi::Yok;
            }
            let Some(islem) = islem_coz(&s.islem_json) else { return SatirErtelemesi::Yok };
            if tutulan.contains(k) {
                return SatirErtelemesi::Tam;
            }
            match olcu.bol(&islem) {
                SurumBolumu { gidecek: None, .. } => {
                    ertelenmis.insert(k);
                    SatirErtelemesi::Tam
                }
                SurumBolumu { kalan: Some(_), .. } if s.deneme > 0 => {
                    tutulan.insert(k);
                    SatirErtelemesi::Tam
                }
                _ if ertelenmis.contains(k)
                    && matches!(islem, AjandaIslem::Sil { .. } | AjandaIslem::GeriYukle { .. } | AjandaIslem::Ekle { .. }) =>
                {
                    tutulan.insert(k);
                    SatirErtelemesi::Tam
                }
                SurumBolumu { kalan: None, .. } => SatirErtelemesi::Yok,
                SurumBolumu { .. } => SatirErtelemesi::Kismen,
            }
        })
        .collect()
}

/// v3 alanlarının (`AjandaAlani::HEPSI[V2_ADEDI..]`) JSON anahtarı olarak yazımı.
const V3_ANAHTARLARI: [&str; 6] = ["\"simge\"", "\"bolge\"", "\"bolge_konumu\"", "\"varis\"", "\"baglantilar\"", "\"ekler\""];

/// İşlem metninde bir v3 alanı geçebilir mi (`kuyruk_ertelemeleri`'nin ön süzgeci). Yanlış olumlu (ör. başlıkta
/// geçen ad) yalnız çözmeye yol açar; v3 alanı taşıyan işlemin metninde anahtar hep vardır.
fn v3_alani_gecebilir(json: &str) -> bool {
    V3_ANAHTARLARI.iter().any(|a| json.contains(a))
}

/// Bölümün ertelenecek bir v3 değişikliği var mı: alt sürümde gidecek kısmı yok (yalnız v3 `guncelle`) ya da
/// v3 kalanı var (karma). Sırası tutulan v2 satırında (ör. `sil`) yoktur.
fn v3_degisikligi_var(b: &SurumBolumu) -> bool {
    b.gidecek.is_none() || b.kalan.is_some()
}

/// Ret listesinde (`ret_listesi.neden`, yerel ad) kullanıcının attığı ertelenen v3 değişikliği
/// (`Motor::ertelenenleri_at`). Köprüde `KuyrukRetNedeni::TeslimEdilemedi` ve `RetGirdisi.ertelenen_atildi`
/// olarak görünür (`sorgu.rs`): kapalı neden listesi (TS `AJANDA_KUYRUK_RET_NEDENLERI` ile ortak) değişmez.
pub(super) const ERTELENEN_ATILDI: &str = "ertelenen_atildi";

/// `ERTELENEN_ATILDI`'nın daha önce yollanmış (`deneme > 0`) satırdan atılanı (A4): satır bir v3 bağlantıda
/// yollanmış, sonucu gelmemişti; servis onu uygulamış olabilir (karma satırın v2 kısmı aynı `islem_id`'yle
/// gider ve servisin önbelleğinden dönebilir). Köprüde ayrıca `RetGirdisi.ulasmis_olabilir`. Ayrı ad: göç
/// gerekmez (`neden` serbest metindir).
pub(super) const ERTELENEN_ATILDI_YOLLANMIS: &str = "ertelenen_atildi_yollanmis";

/// Ret girdisinin nedeni kullanıcının attığı ertelenen v3 değişikliği mi (iki ad).
pub(super) fn ertelenen_atildi_mi(neden: &str) -> bool {
    neden == ERTELENEN_ATILDI || neden == ERTELENEN_ATILDI_YOLLANMIS
}

/// Atılan değişikliğin ret satırındaki (`ret_listesi.islem_json`) ek anahtarı (C1): atma anındaki taban, kaydın o
/// satırdan önceki halinin v3 alanları (`V3Alanlari`, sözleşme biçimi; yok alan yazılmaz). Göç gerekmez: işlem
/// metninin içinde durur, okurken çıkarılır (`atilan_coz`). Yeniden uygulama atıldıktan sonra değişen alanı
/// bununla bulur. Bu sürümden önce atılanlarda yoktur (boş sayılır). Satırın temeli atmadan önce eskimişse (G1,
/// `temeli_eskimis`: arada kayıt sunucuda yeniden yazıldı) liste alanları değişikliğin yapıldığı halinkidir
/// (`liste_temeli`, G2; `eskimis_liste_tabani`); o hal yakalanamadıysa anahtar hiç yazılmaz (tabansız girdi, L6).
/// Biçim aynıdır, yeni anahtar yoktur (yedek etkilenmez).
pub(super) const ATMA_TABANI: &str = "atma_tabani";

/// Ret satırındaki ikinci ek anahtar (L7): kaydın atma bittikten sonraki (aynı çağrıda atılan öteki satırları da
/// düşmüş) görünen halinin v3 alanları. Aynı kayda birden çok satır atıldıysa sonrakinin tabanı öncekinin değerini
/// taşır; şimdiki değer bununla aynıysa alan atmadan beri değişmemiştir (sahte çakışma yok). Yalnız tekil alanlarda
/// kullanılır. Bu sürümden önce atılanlarda yoktur.
pub(super) const ATMA_SONRASI: &str = "atma_sonrasi";

/// Ret satırındaki (`ret_listesi.islem_json`) üçüncü ek anahtar: servisin kalıcı reddinin bozulan kuralı (v3
/// `islem_sonucu.kural`, açık küme; metin, ör. `"ret_kurali":"ek_siniri"`). Yalnız kuralı gelmiş retlerde
/// vardır; köprüde `RetGirdisi.kural`. Göç gerekmez: işlem metninin içinde durur, okurken çıkarılır.
pub(super) const RET_KURALI: &str = "ret_kurali";

/// İşlem metnine reddin kuralını ekler (`RET_KURALI`). Metin JSON nesnesi değilse olduğu gibi kalır. Bugün yalnız
/// servisin kalıcı reddi (`ret_listesine_tasi`) yazar. Telefonun kendi liste birleşimi sınırı aşınca
/// (`ajanda_liste_birlesimi` `Err`) ret satırının da bununla yazılması Kol B'nin yapılacak işidir (`yerel.rs`;
/// `MIMARI.md` "Kapı 3"); bu yüzden `pub(super)`.
pub(super) fn kuralli_json(islem_json: &str, kural: &str) -> String {
    match serde_json::from_str::<serde_json::Value>(islem_json) {
        Ok(serde_json::Value::Object(mut n)) => {
            n.insert(RET_KURALI.into(), serde_json::Value::String(kural.to_string()));
            serde_json::Value::Object(n).to_string()
        }
        _ => islem_json.to_string(),
    }
}

/// Ret satırı metnindeki reddin kuralı (`RET_KURALI`); yoksa ya da okunamıyorsa `None`.
pub(super) fn ret_kurali_coz(islem_json: &str) -> Option<String> {
    let v: serde_json::Value = serde_json::from_str(islem_json).ok()?;
    crate::model::alan::ret_kurali_oku(v.get(RET_KURALI)?, RET_KURALI).ok()
}

/// Atılan değişikliğin ret satırı metni: işlemin JSON'u, (biliniyorsa) `ATMA_TABANI` ve `ATMA_SONRASI`.
fn atilan_json(islem: &AjandaIslem, taban: Option<&V3Alanlari>, sonrasi: &V3Alanlari) -> String {
    let mut j = islem.json();
    if let serde_json::Value::Object(n) = &mut j {
        if let Some(taban) = taban {
            n.insert(ATMA_TABANI.into(), taban.alanlari_yaz(Yazici::yeni(), Surum::EN_YENI).bitir());
        }
        n.insert(ATMA_SONRASI.into(), sonrasi.alanlari_yaz(Yazici::yeni(), Surum::EN_YENI).bitir());
    }
    j.to_string()
}

fn v3_alanlari_coz(v: &serde_json::Value, yol: &str) -> Option<V3Alanlari> {
    let mut n = Nesne::ac(v, yol).ok()?;
    let a = V3Alanlari::alanlari_oku(&mut n, Surum::EN_YENI).ok()?;
    n.bitir().ok()?;
    Some(a)
}

/// Ret satırının işlemi, (varsa) atma anındaki tabanı ve atma sonrası hali (`RET_KURALI` atlanır). Ek anahtarsız
/// metin (öteki retler, eski girdiler) `islem_coz` gibi okunur. Okunamayan işlem `None`; okunamayan taban ya da sonrası yok sayılır
/// (boş taban: tekil alanda şimdiki her değer çakışma; listede birleşim yapılamaz, `geri_alma_plani`).
pub(super) fn atilan_coz(json: &str) -> Option<(AjandaIslem, Option<V3Alanlari>, Option<V3Alanlari>)> {
    let mut v: serde_json::Value = serde_json::from_str(json).ok()?;
    let taban = v.as_object_mut().and_then(|n| n.remove(ATMA_TABANI));
    let sonrasi = v.as_object_mut().and_then(|n| n.remove(ATMA_SONRASI));
    v.as_object_mut().and_then(|n| n.remove(RET_KURALI));
    let islem = AjandaIslem::oku(&v, "").ok()?;
    let taban = taban.and_then(|t| v3_alanlari_coz(&t, ATMA_TABANI));
    let sonrasi = sonrasi.and_then(|t| v3_alanlari_coz(&t, ATMA_SONRASI));
    Some((islem, taban, sonrasi))
}

/// Ret satırının geri almaya giren atma izi.
#[derive(Debug, Clone, Default)]
struct AtmaIzi {
    /// `ATMA_TABANI`; `None`: eski girdi (L6) ya da liste tabanı yakalanamamış satır (G2; `sonrasi` vardır).
    taban: Option<V3Alanlari>,
    /// `ATMA_SONRASI`.
    sonrasi: Option<V3Alanlari>,
    /// `ERTELENEN_ATILDI_YOLLANMIS` (L5): servis değişikliği uygulamış olabilir; taban gönderimden önceki haldir.
    ulasmis: bool,
}

/// Onayın kapsadığı alanlar: çakışanlar ve (`bolge_konumu` çakışıyorsa) `bolge` (konum bölgeye bağlıdır: bölge
/// yeniden değişirse onay geçmemeli). Kanonik sırada.
fn onay_alanlari(cakisan: &[AjandaAlani]) -> Vec<AjandaAlani> {
    let mut l = cakisan.to_vec();
    if l.contains(&AjandaAlani::BolgeKonumu) && !l.contains(&AjandaAlani::Bolge) {
        l.push(AjandaAlani::Bolge);
    }
    l.sort_by_key(|a| v3_alanlari().iter().position(|x| x == a));
    l
}

/// Halin yalnız `alanlar`'ı (ötekiler boş).
fn v3_secili(v: &V3Alanlari, alanlar: &[AjandaAlani]) -> V3Alanlari {
    let var = |a: AjandaAlani| alanlar.contains(&a);
    V3Alanlari {
        simge: if var(AjandaAlani::Simge) { v.simge.clone() } else { None },
        bolge: if var(AjandaAlani::Bolge) { v.bolge.clone() } else { None },
        bolge_konumu: if var(AjandaAlani::BolgeKonumu) { v.bolge_konumu } else { None },
        varis: if var(AjandaAlani::Varis) { v.varis.clone() } else { None },
        baglantilar: if var(AjandaAlani::Baglantilar) { v.baglantilar.clone() } else { Vec::new() },
        ekler: if var(AjandaAlani::Ekler) { v.ekler.clone() } else { Vec::new() },
    }
}

/// Çakışmanın onay anahtarı (L2; `ErtelenenGeriAlma.onay`): onay alanlarının adları ve kaydın şimdiki halindeki
/// değerleri (`{"alanlar":[..],"hal":{..}}`). Çakışma yoksa boş.
fn onay_anahtari(simdiki: &V3Alanlari, cakisan: &[AjandaAlani]) -> String {
    if cakisan.is_empty() {
        return String::new();
    }
    let alanlar = onay_alanlari(cakisan);
    serde_json::json!({
        "alanlar": alan_adlari(&alanlar),
        "hal": v3_secili(simdiki, &alanlar).alanlari_yaz(Yazici::yeni(), Surum::EN_YENI).bitir(),
    })
    .to_string()
}

/// Onay anahtarının çözümü: onaylanan alanlar ve o andaki değerleri. Boş anahtar: onay yok (`None`); bozuk:
/// `GecersizGirdi{alan:"onay"}`.
fn onay_coz(anahtar: &str) -> Result<Option<(Vec<AjandaAlani>, V3Alanlari)>, CekirdekHatasi> {
    if anahtar.is_empty() {
        return Ok(None);
    }
    let bozuk = || CekirdekHatasi::GecersizGirdi { alan: "onay".into(), neden: "onay anahtarı okunamıyor".into() };
    let v: serde_json::Value = serde_json::from_str(anahtar).map_err(|_| bozuk())?;
    let n = v.as_object().filter(|n| n.len() == 2).ok_or_else(bozuk)?;
    let alanlar = n
        .get("alanlar")
        .and_then(|a| a.as_array())
        .ok_or_else(bozuk)?
        .iter()
        .map(|a| a.as_str().and_then(AjandaAlani::coz).filter(|a| v3_alanlari().contains(a)))
        .collect::<Option<Vec<_>>>()
        .ok_or_else(bozuk)?;
    let hal = n.get("hal").and_then(|h| v3_alanlari_coz(h, "onay")).ok_or_else(bozuk)?;
    Ok(Some((alanlar, hal)))
}

/// Onay şimdiki çakışmayı kapsıyor mu: şimdiki her onay alanı onaylanmış ve değeri onay anındakiyle aynı (küme
/// büyüdüyse ya da çakışan alan yeniden değiştiyse geçmez; küçüldüyse geçer).
fn onay_kapsar(onay: &(Vec<AjandaAlani>, V3Alanlari), simdiki: &V3Alanlari, cakisan: &[AjandaAlani]) -> bool {
    onay_alanlari(cakisan).iter().all(|a| onay.0.contains(a) && v3_alani_ayni(simdiki, &onay.1, *a))
}

/// `simdiki` listede olup `yeni`'de olmayan öğelerin anahtarları (L8; `ek_id`, `url`).
fn cikanlar<T: ListeOgesi>(simdiki: &[T], yeni: &[T]) -> Vec<String> {
    simdiki
        .iter()
        .filter(|x| !yeni.iter().any(|y| y.anahtar() == x.anahtar()))
        .map(|x| x.anahtar().to_string())
        .collect()
}

/// v3 alanları, kanonik sırada.
fn v3_alanlari() -> &'static [AjandaAlani] {
    &AjandaAlani::HEPSI[AjandaAlani::V2_ADEDI..]
}

fn alan_adlari(l: &[AjandaAlani]) -> Vec<String> {
    l.iter().map(|a| a.ad().to_string()).collect()
}

/// İki halin v3 alanı aynı mı.
fn v3_alani_ayni(a: &V3Alanlari, b: &V3Alanlari, alan: AjandaAlani) -> bool {
    match alan {
        AjandaAlani::Simge => a.simge == b.simge,
        AjandaAlani::Bolge => a.bolge == b.bolge,
        AjandaAlani::BolgeKonumu => a.bolge_konumu == b.bolge_konumu,
        AjandaAlani::Varis => a.varis == b.varis,
        AjandaAlani::Baglantilar => a.baglantilar == b.baglantilar,
        AjandaAlani::Ekler => a.ekler == b.ekler,
        _ => true,
    }
}

/// Değişikliğin yalnız `alanlar`'ı (ötekiler `Yok`).
fn degisiklik_suz(d: &V3Degisikligi, alanlar: &[AjandaAlani]) -> V3Degisikligi {
    fn al<T: Clone>(a: &Alan<T>, var: bool) -> Alan<T> {
        if var { a.clone() } else { Alan::Yok }
    }
    let v = |a: AjandaAlani| alanlar.contains(&a);
    V3Degisikligi {
        simge: al(&d.simge, v(AjandaAlani::Simge)),
        bolge: al(&d.bolge, v(AjandaAlani::Bolge)),
        bolge_konumu: al(&d.bolge_konumu, v(AjandaAlani::BolgeKonumu)),
        varis: al(&d.varis, v(AjandaAlani::Varis)),
        baglantilar: al(&d.baglantilar, v(AjandaAlani::Baglantilar)),
        ekler: al(&d.ekler, v(AjandaAlani::Ekler)),
    }
}

/// Liste değişikliğinin istediği liste (`Kaldir`: boş); `Yok`: dokunmuyor.
fn istenen_liste<T>(a: &Alan<Vec<T>>) -> Option<&[T]> {
    match a {
        Alan::Yok => None,
        Alan::Kaldir => Some(&[]),
        Alan::Deger(l) => Some(l),
    }
}

/// Modelde boş liste "alan yok"tur.
fn liste_alani<T>(l: Vec<T>) -> Alan<Vec<T>> {
    if l.is_empty() { Alan::Kaldir } else { Alan::Deger(l) }
}

/// Atılan değişikliğin bir liste alanının yeniden uygulanması (C1, L6): yazılacak liste ve çakışma var mı.
/// - Atma tabanı varsa liste servisin kuralıyla birleşir (`kural::liste::ajanda_liste_birlesimi`; taban atma
///   anındaki liste, gelen değişikliğin listesi, güncel kaydın şimdiki listesi): eklemeler birleşir, öğeyi yalnız
///   onu çıkaran taraf çıkarır, çıkarma değişikliği yener, değer ve kapak çakışmasında değişiklik kazanır.
///   Önizleme (`ErtelenenGeriAlma`) bu sonuçtur; servis de aynı kuralla birleştirir (`geri_alma_plani`).
/// - Tabanı olmayan girdide (bu sürümden önce atılmış, L6; ya da liste tabanı yakalanamamış eskimiş satır, G2)
///   birleşim kurulamaz: değişikliğin listesi olduğu gibi yazılır; şimdiki listeyi değiştiriyorsa çakışmadır.
///
/// Çakışma (L2, onaysız yazılmaz): atıldıktan sonra değişmiş bir şimdiki öğe (atma tabanındakinden farklı ya da
/// tabanda yok) yazımda değişiyor ya da çıkıyor; tabansız girdide değişiklik bilinmediği için yazımda değişen ya
/// da çıkan her şimdiki öğe ve şimdikide olmayıp yazımla gelen her öğe (değişiklik eklemiş de olabilir, PC
/// çıkarmış da: sessizce geri gelmez, G2). Sınır aşılırsa `Err` (L3, `engeller`).
fn liste_plani<T: ListeOgesi>(taban: Option<&[T]>, istenen: &[T], simdiki: &[T]) -> Result<(Vec<T>, bool), ListeKurali> {
    fn bul<'a, T: ListeOgesi>(l: &'a [T], k: &str) -> Option<&'a T> {
        l.iter().find(|x| x.anahtar() == k)
    }
    let liste = match taban {
        Some(t) => ajanda_liste_birlesimi(Some(t), istenen, simdiki)?.liste,
        None if istenen.len() > T::SINIR => return Err(T::KURAL),
        None => istenen.to_vec(),
    };
    let cakisma = simdiki.iter().any(|c| {
        let degisti = taban.is_none_or(|t| bul(t, c.anahtar()) != Some(c));
        degisti && bul(&liste, c.anahtar()) != Some(c)
    }) || (taban.is_none() && liste.iter().any(|x| bul(simdiki, x.anahtar()).is_none()));
    Ok((liste, cakisma))
}

/// Değişiklik bir liste alanına (`baglantilar`, `ekler`) dokunuyor mu (`Motor::liste_kapisi`).
pub(crate) fn liste_tasir(v3: &V3Degisikligi) -> bool {
    !v3.baglantilar.yok_mu() || !v3.ekler.yok_mu()
}

/// Atılan satırın değişikliği yapıldıktan sonra kayıt sunucuda yeniden yazıldı mı (G1; `ertelenenleri_at`):
/// satır bir `guncelle` ve `temel_revizyon`'u kaydın şimdiki sunucu revizyonundan küçük. O zaman atma anındaki hal
/// (sunucu kopyası artı önceki satırlar) değişikliğin yapıldığı hal değildir: arada PC'de (ya da telefonun daha önce
/// onaylanmış kendi satırıyla) değişmiştir. Telefon geçmiş tutmaz: `temel_revizyon`'daki liste ancak kopya o
/// revizyonu geçmeden yakalandıysa bilinir (`liste_temeli`, G2). `ekle` (yeni kaydın tam hali) hiç eskimez.
/// Bölünmüş `ekle`'nin kalanı ve doğmamış kayda yapılan `guncelle` ise `temel_revizyon`'u 1 olan satırlardır; servisin
/// revizyonu depo geneli tek sayaç olduğundan kayıt N'de doğar, kopya hiç 1'de olmaz: doğduğu anda eskir. Tabanları
/// doğumdan önce kuyruktaki doğum halinden yakalanır (`liste_temeli`, "Doğmamış kayıt").
fn temeli_eskimis(d: &crate::depo::Depo, s: &KuyrukSatiri, islem: &AjandaIslem) -> Result<bool, CekirdekHatasi> {
    let AjandaIslem::Guncelle { temel_revizyon, .. } = islem else { return Ok(false) };
    Ok(d.sunucu_revizyonu(&s.kayit_id)?.is_some_and(|r| r > *temel_revizyon))
}

/// Temeli eskimiş satırın (`temeli_eskimis`) atma tabanının liste alanları (G1, G2): değişikliğin dokunduğu liste
/// alanı yakalanmış tabandan (`liste_temeli`: değişikliğin yapıldığı hal, servisin tabanı) gelir, ötekiler atma
/// anındaki gibi kalır. Geri almanın birleşimi (`liste_plani`) böylece servisin değişikliği zamanında alsaydı
/// yapacağını yapar: atmadan önce PC'nin eklediği öğe kalır, değiştirdiği değer (kapak, başlık) korunur, çıkardığı
/// öğe geri gelmez; değişikliğin kendi çıkarması da uygulanır. O arada (atmadan önce ya da sonra) PC'nin de
/// değiştirdiği öğeyi değişiklik de değiştirdiyse çakışmadır. Taban yakalanmadıysa çağrılmaz: girdi tabansızdır.
fn eskimis_liste_tabani(taban: &mut V3Alanlari, yakalanan: &V3Alanlari, degisiklik: &V3Degisikligi) {
    if !degisiklik.baglantilar.yok_mu() {
        taban.baglantilar = yakalanan.baglantilar.clone();
    }
    if !degisiklik.ekler.yok_mu() {
        taban.ekler = yakalanan.ekler.clone();
    }
}

/// Yeniden uygulamanın planı (`geri_alma_plani`).
#[derive(Debug, Clone, PartialEq, Eq)]
struct GeriAlmaPlani {
    /// Yazılacak değişiklik: yalnız `degisen` alanlar (listeler birleşmiş halleriyle).
    degisiklik: V3Degisikligi,
    /// Yazımdan sonraki v3 alanları (engel varken şimdiki hal).
    yeni: V3Alanlari,
    /// Kanonik sırada (üçü de).
    degisen: Vec<AjandaAlani>,
    cakisan: Vec<AjandaAlani>,
    birlesen: Vec<AjandaAlani>,
    /// Birleşen halin geçersizlik nedenleri (L3; `ErtelenenGeriAlma.engeller`). Doluysa yazılacak bir şey yoktur.
    engeller: Vec<&'static str>,
}

/// Birleşen ek listesinin kapak denetimi (L3): servis kuralı (`islem_uygula`) bunu adsız `tutarsiz_kayit` ile
/// reddeder. Birleşim kapak çakışmasını çözdüğünden (değişiklik kazanır) yalnız bozuk girdide doğar; sınır
/// birleşimin kendi sonucudur (`liste_plani`).
fn liste_engelleri(v3: &V3Degisikligi) -> Vec<&'static str> {
    match &v3.ekler {
        Alan::Deger(ekler) if ekler.iter().filter(|e| e.kapak).count() > 1 => vec!["kapak_cakismasi"],
        _ => Vec::new(),
    }
}

/// Atılan v3 değişikliğinin (`istenen`) kaydın şimdiki haline (`kayit`) güvenle uygulanması (C1; `iz`: ret
/// satırındaki atma izi). Listeler `liste_plani` ile servisin kuralıyla birleşir; birleşmiş değişiklik kayda
/// servis kurallarıyla (`islem_uygula`; bölge değişince konumun düşmesi dahil) uygulanır. Değeri değişecek tekil
/// alan atıldıktan sonra değiştiyse (şimdiki değer ne atma anındakine ne atma sonrasındakine eşit; PC'de ya da
/// kuyrukta) çakışmadır; `bolge_konumu` ayrıca `bolge` atıldıktan sonra değiştiyse çakışır (L4: konum bölgeye
/// bağlıdır). `ulasmis_olabilir` girdisinde (L5) değişecek her alan çakışmadır: taban gönderimden önceki haldir,
/// servis değişikliği uygulamış ve PC değeri geri çekmiş olabilir. Tabanı olmayan eski girdide (L6) liste
/// birleşemez (`liste_plani`). Birleşen liste sınırı ya da kapak kuralını bozuyorsa `engeller` (L3); öteki
/// geçersizlikler `GecersizDurum`.
///
/// Servise giden (`Motor::ertelenen_geri_al`): birleşmiş liste, `temel_revizyon` kaydın şimdiki sunucu revizyonu
/// (görünen kaydın revizyonu; iyimser uygulama revizyonu değiştirmez). Servis onu bu tabana göre yeniden
/// birleştirir: taban o revizyondaki liste ve telefonun ondan sonraki kendi yazımları (önündeki kuyruk), yani
/// önizlemenin "şimdiki"si. Arada PC'de değişiklik yoksa servisin sonucu önizlemenin kendisidir (güncel tabana
/// eşit: gelen), varsa servis o eşzamanlı değişikliği aynı kuralla korur. Atılan listeyi özgün `temel_revizyon`'la
/// yollamak yanlış olurdu: servis tabana telefonun o revizyondan sonraki bütün kendi satırlarını (atmadan sonra
/// yapılanlar dahil) işler, atılan liste onları içermez; atmadan sonra telefonda eklenen öğe "gelen çıkardı"
/// sayılıp silinir, çıkarılan geri gelirdi. Telefon o revizyondaki listeyi de bilmez (geçmiş tutmaz): önizleme
/// servisin sonucuyla örtüşmezdi.
fn geri_alma_plani(kayit: &AjandaKaydi, istenen: &V3Degisikligi, iz: &AtmaIzi, b: &IyimserBaglam) -> Result<GeriAlmaPlani, CekirdekHatasi> {
    let simdiki = &kayit.v3;
    let taban = iz.taban.as_ref();
    let mut cakisan = Vec::new();
    let mut birlesen = Vec::new();
    let mut engeller = Vec::new();
    let mut birlesik = istenen.clone();
    if let Some(d) = istenen_liste(&istenen.baglantilar) {
        match liste_plani(taban.map(|t| &t.baglantilar[..]), d, &simdiki.baglantilar) {
            Err(k) => engeller.push(k.ad()),
            Ok((l, c)) => {
                if c {
                    cakisan.push(AjandaAlani::Baglantilar);
                }
                if l != d {
                    birlesen.push(AjandaAlani::Baglantilar);
                }
                birlesik.baglantilar = liste_alani(l);
            }
        }
    }
    if let Some(d) = istenen_liste(&istenen.ekler) {
        match liste_plani(taban.map(|t| &t.ekler[..]), d, &simdiki.ekler) {
            Err(k) => engeller.push(k.ad()),
            Ok((l, c)) => {
                if c {
                    cakisan.push(AjandaAlani::Ekler);
                }
                if l != d {
                    birlesen.push(AjandaAlani::Ekler);
                }
                birlesik.ekler = liste_alani(l);
            }
        }
    }
    engeller.extend(liste_engelleri(&birlesik));
    if !engeller.is_empty() {
        return Ok(GeriAlmaPlani {
            degisiklik: V3Degisikligi::default(),
            yeni: simdiki.clone(),
            degisen: Vec::new(),
            cakisan,
            birlesen,
            engeller,
        });
    }
    let uygula = |v3: &V3Degisikligi| -> Result<V3Alanlari, CekirdekHatasi> {
        let islem = AjandaIslem::Guncelle {
            kayit_id: kayit.kayit_id.clone(),
            temel_revizyon: kayit.revizyon,
            degisiklik: AjandaDegisiklik { v3: v3.clone(), ..Default::default() },
        };
        match islem_uygula(Some(kayit), &islem, b.simdi_ms, b) {
            Uygulama::Yeni(k) => Ok(k.v3),
            Uygulama::Etkisiz => Ok(simdiki.clone()),
            Uygulama::Ret(n) => Err(CekirdekHatasi::GecersizDurum {
                mesaj: format!("değişiklik kaydın şimdiki haline uygulanamıyor ({})", n.ad()),
            }),
        }
    };
    let yeni = uygula(&birlesik)?;
    let degisen: Vec<AjandaAlani> = v3_alanlari().iter().copied().filter(|a| !v3_alani_ayni(&yeni, simdiki, *a)).collect();
    // Atıldıktan sonra değişti mi: şimdiki değer ne atma anındakine (tabansız eski girdide boş hal) ne (varsa) atma
    // sonrasındakine eşit. Liste tabanı yakalanamamış girdide (G2: atma sonrası var, taban yok) tekil alanın atma
    // anındaki değeri de yazılmadı: yalnız atma sonrasıyla karşılaştırılır (boş hal yerine geçseydi PC'nin atmadan
    // sonra sildiği değer çakışmasız ezilirdi). Bedeli güvenli yöndedir: şimdiki değer atma anındakine dönmüşse de
    // (ör. aynı kaydın önceki girdisi geri alındı) çakışma sayılır.
    let bos = V3Alanlari::default();
    let degisti = |a: AjandaAlani| match (taban, iz.sonrasi.as_ref()) {
        (None, Some(s)) => !v3_alani_ayni(simdiki, s, a),
        (t, s) => !v3_alani_ayni(simdiki, t.unwrap_or(&bos), a) && s.is_none_or(|s| !v3_alani_ayni(simdiki, s, a)),
    };
    for a in &degisen {
        let liste = matches!(a, AjandaAlani::Baglantilar | AjandaAlani::Ekler);
        let c = iz.ulasmis
            || (!liste && degisti(*a))
            || (*a == AjandaAlani::BolgeKonumu && degisti(AjandaAlani::Bolge));
        if c && !cakisan.contains(a) {
            cakisan.push(*a);
        }
    }
    cakisan.sort_by_key(|a| v3_alanlari().iter().position(|x| x == a));
    // Yalnız değişecek alanlar gider (değişmeyen alan, gönderilene dek PC'de değişirse ezilmesin). Süzülmüş hal
    // aynı sonucu vermiyorsa (alanlar birbirine bağlıysa) birleşik değişikliğin bütünü gider.
    let mut degisiklik = degisiklik_suz(&birlesik, &degisen);
    if uygula(&degisiklik)? != yeni {
        degisiklik = birlesik;
    }
    Ok(GeriAlmaPlani { degisiklik, yeni, degisen, cakisan, birlesen, engeller })
}

/// `islem_sonucu` çerçevesinin kuyruğa giren alanları (`Motor::islem_sonucu`).
struct IslemSonucuGirdisi {
    ok: bool,
    rev: Option<i64>,
    code: Option<AjandaRetNedeni>,
    korunan_alanlar: Vec<AjandaAlani>,
    kural: Option<String>,
}

/// `meta` anahtarı (L1 dilim 4): servisin çıkarmasını uygulamadığı liste alanları, kayıt başına
/// (`{"<kayit_id>":{"rev":<n>,"alanlar":["baglantilar"|"ekler",..]}}`, alanlar kanonik sırada). Servis telefonun
/// `guncelle`'sinde liste tabanını kuramayınca "yalnız ekle" yapar ve `islem_sonucu.korunan_alanlar` ile bildirir:
/// telefonun çıkardığı öğeler kayıtta kaldı. İşaret o yazımın revizyonuna bağlıdır: kaydın sunucu revizyonu onu
/// geçince (kayıt yeniden değişti) görünmez ve sonraki yazımda budanır (kaydı sunucu kopyasında olmayan da); aynı
/// kayda sonraki başarılı sonuç (listesi korunmamış) işareti siler, tam telafi hepsini siler. Göç gerekmez. Köprüde `KayitGorunumu.cikarma_uygulanmadi`.
pub(crate) const LISTE_KORUNANI: &str = "liste_korunani";

/// `LISTE_KORUNANI`'nın okunmuşu: kayıt -> (revizyon, alan adları). Bozuk değer boş sayılır.
pub(crate) fn liste_korunani_oku(d: &crate::depo::Depo) -> Result<BTreeMap<String, (i64, Vec<String>)>, CekirdekHatasi> {
    let Some(m) = d.meta_oku(LISTE_KORUNANI)? else { return Ok(BTreeMap::new()) };
    let Ok(serde_json::Value::Object(n)) = serde_json::from_str::<serde_json::Value>(&m) else { return Ok(BTreeMap::new()) };
    Ok(n.into_iter()
        .filter_map(|(k, v)| {
            let rev = v.get("rev")?.as_i64()?;
            let alanlar = v.get("alanlar")?.as_array()?.iter().map(|a| a.as_str().map(str::to_string)).collect::<Option<Vec<_>>>()?;
            Some((k, (rev, alanlar)))
        })
        .collect())
}

/// Kaydın liste işaretini yazar (`alanlar` boşsa siler) ve sunucu revizyonu geçilmiş işaretleri budar. Açık bir
/// `Depo::yazma` içinde. Döner: kaydın işareti değişti mi. Telefonun kendi "yalnız ekle" birleşiminin işareti de
/// bununla yazılacak (Kol B'nin yapılacak işi; `MIMARI.md` "Kapı 3"); bugün yalnız `islem_sonucu` yazar.
pub(super) fn liste_korunani_yaz(d: &crate::depo::Depo, kayit_id: &str, rev: i64, alanlar: &[AjandaAlani]) -> Result<bool, CekirdekHatasi> {
    let mut m = liste_korunani_oku(d)?;
    if m.is_empty() && alanlar.is_empty() {
        return Ok(false);
    }
    let onceki = m.get(kayit_id).cloned();
    let mut kalan = BTreeMap::new();
    for (k, (r, a)) in std::mem::take(&mut m) {
        // Kaydı sunucu kopyasında olmayan (silinmiş, başka depo) ya da revizyonu geçilmiş işaret düşer.
        if k != kayit_id && d.sunucu_revizyonu(&k)?.is_some_and(|sr| sr <= r) {
            kalan.insert(k, (r, a));
        }
    }
    let yeni = (!alanlar.is_empty()).then(|| (rev, alan_adlari(alanlar)));
    if let Some(y) = &yeni {
        kalan.insert(kayit_id.to_string(), y.clone());
    }
    let metin = (!kalan.is_empty()).then(|| {
        let n: serde_json::Map<String, serde_json::Value> =
            kalan.into_iter().map(|(k, (r, a))| (k, serde_json::json!({ "rev": r, "alanlar": a }))).collect();
        serde_json::Value::Object(n).to_string()
    });
    d.meta_yaz(LISTE_KORUNANI, metin.as_deref())?;
    Ok(onceki != yeni)
}

// Geçmiş isteğinin yanıtının en uzun beklenişi (A5, C5): servis geçmişi tek okumayla yanıtlar; bundan eski istek
/// (yaş `gecmis_yasi`) yanıtsız sayılır, sayfası `ic_hata` ile biter, yukarı denemede bağlantıyı açık tutmaz (yanıt
/// hiç gelmezse ya da kayıt kimliği uymazsa yukarı deneme o bağlantı boyunca hiç yapılmazdı). Her sürümde geçerli:
/// v3 bağlantıda kaybolan yanıt da sayfayı süresiz "yükleniyor"da bırakmaz (`gecmis_beklemesi`).
pub(crate) const GECMIS_BEKLEME_MS: i64 = 60 * 1000;

/// Geçmiş isteğinin yaşı, ms (C5): duvar saatinin ilerlemesi (`simdi_ms - an_ms`; geri gidiş sıfır sayılır) ile
/// tekdüze saatin (`std::time::Instant`, süreç içi) ilerlemesinin büyüğü. Saat geri giderse istek hemen yanıtsız
/// sayılmaz, tekdüze saatle yine en geç `GECMIS_BEKLEME_MS`'te düşer; ileri sıçramada erken düşer (yalnız sayfa
/// `ic_hata` olur, yeniden istenir). Duvar ölçüsü kabuğun saatini (testlerde sahte saat) izler.
fn gecmis_yasi(simdi_ms: i64, an_ms: i64, tekduze: std::time::Duration) -> i64 {
    let duvar = simdi_ms.saturating_sub(an_ms).max(0);
    duvar.max(i64::try_from(tekduze.as_millis()).unwrap_or(i64::MAX))
}

/// Ertelemesi olabilecek satırlar: onaylanmamış bir satırının metninde v3 alan adı geçen kayıtların bütün
/// satırları, sırayla (SQL'de süzülür). Öteki kayıtların her satırı `Yok`'tur (hal kayıt başınadır, v3 alanı
/// taşımayan kayıtta bütünüyle ertelenmiş satır olmaz): sayım ve atlama bütün kuyruğu okumaz.
fn erteleme_adaylari(d: &crate::depo::Depo) -> Result<Vec<KuyrukSatiri>, CekirdekHatasi> {
    d.kuyruk_parcali_kayitlar(&V3_ANAHTARLARI)
}

/// Ret olmayan, bağlantıdan başka sürümlü çerçevenin yönü: `v`'si kümenin en büyüğünden büyükse uygulama
/// eski, en küçüğünden küçükse servis eski; öteki hal (kümede ama bağlantının değil, okunamıyor) bilinmez.
fn kume_yonu(metin: &str) -> SurumUyusmazligi {
    let v = serde_json::from_str::<serde_json::Value>(metin).ok().and_then(|d| d.get("v")?.as_f64());
    let (en_kucuk, en_buyuk) = (Surum::HEPSI[0].no() as f64, Surum::EN_YENI.no() as f64);
    match v {
        Some(v) if v > en_buyuk => SurumUyusmazligi::UygulamaEski,
        Some(v) if v < en_kucuk => SurumUyusmazligi::ServisEski,
        _ => SurumUyusmazligi::Bilinmiyor,
    }
}

/// Kanalın sürüm durumu (bellek içi, `Motor.surum`). Süreç ölünce düşülen sürüm de unutulur: yeni süreç
/// en büyükle açar.
pub(crate) struct KanalSurumu {
    /// Açık (ya da son açılan) bağlantının sürümü: `pair_request`/`hello` bununla gitti, bütün çerçeveler
    /// bununla çözülür ve yazılır.
    baglanti: Surum,
    /// `protokol_uyumsuz` sonrası düşülen sürüm ve düşüş anı (`YenidenDene`).
    dusulen: Option<(Surum, i64)>,
    /// Bu bağlantının `welcome.yetenekler`'i (v3; istenenlerle sunulanların kesişimi). Bağlantı açılınca ve
    /// kapanınca boşalır.
    yetenekler: Vec<String>,
    /// Ertelemeli bağlantıda (`baglanti_olcusu`) `kuyruk_ilerlet`'in atlama önbelleği (`Atlama`). Bağlantı açılınca ve kapanınca,
    /// kuyruğun önekini değiştiren her yazımda (ertelenenleri atma) boşalır; izi tutmazsa kendiliğinden atılır.
    atlama: Option<Atlama>,
}

impl KanalSurumu {
    pub(crate) fn yeni() -> Self {
        KanalSurumu { baglanti: Surum::EN_YENI, dusulen: None, yetenekler: Vec::new(), atlama: None }
    }
}

/// Kuyruğun başından `son`'a dek (dahil) onaylanmamış bütün satırların bütünüyle ertelenmiş (`Tam`) bulunduğu
/// önek: alt sürümlü bağlantıda her gönderim baştaki ertelenmiş satırları yeniden yürüyüp çözmesin (bulgu 3:
/// k ertelenmiş satırın arkasındaki N işlemin boşalması O(N·k) okuma ve çözme idi). Önekteki bir satırın hali
/// yalnız kendi kaydının önceki satırlarına bağlıdır; onlar da önektedir (ya da onaylanmıştır: onaylanmış satır
/// hali etkilemez). Yeni satır hep arkaya girer (`AUTOINCREMENT`), gönderim önekin arkasındaki satıra dokunur.
/// Öneki değiştirebilecek tek yol satır silmek ya da yerinde yazmaktır: `iz` (`Depo::kuyruk_onek_izi`: adet,
/// deneme ve bayt toplamı) her kullanımda denetlenir, tutmazsa önbellek atılıp baştan yürünür.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
struct Atlama {
    son: i64,
    iz: (i64, i64, i64),
}

/// Bağlantının bellek içi aşaması.
pub(crate) enum Asama {
    Kopuk,
    /// Motor kapattı (`Etkiler.kapat`); Kotlin `baglanti_kapandi` diyene dek gelen çerçeveler yok sayılır.
    Kapaniyor,
    /// `pair_request` yollandı.
    Eslestirme { qr: AjandaEslestirmeQr },
    /// `hello` yollandı, `auth_challenge` bekleniyor.
    Hello { eslesme: Eslesme, client_nonce: String },
    /// `auth_response` yollandı, `welcome` bekleniyor.
    Yanit,
    Telafi(Telafi),
    Canli,
}

pub(crate) struct Telafi {
    /// `Some((depo_id, son_rev))`: tam telafi sürüyor; toplanan kopyanın kimliği ve ulaştığı revizyon.
    tam: Option<(String, i64)>,
    /// Henüz yazılmamış `kayit` çerçeveleri (en çok `TELAFI_TAMPONU`).
    tampon: Vec<AjandaKaydi>,
}

impl Asama {
    fn disari(&self) -> BaglantiAsamasi {
        match self {
            Asama::Kopuk | Asama::Kapaniyor => BaglantiAsamasi::Kopuk,
            Asama::Eslestirme { .. } => BaglantiAsamasi::Eslestirme,
            Asama::Hello { .. } | Asama::Yanit => BaglantiAsamasi::ElSikisma,
            Asama::Telafi(_) => BaglantiAsamasi::Telafi,
            Asama::Canli => BaglantiAsamasi::Canli,
        }
    }
}

/// Aşamanın kısa adı (çerçeve eşleştirmesi; `Asama`'yı ödünç almadan).
#[derive(Clone, Copy, PartialEq, Eq)]
enum Tur {
    Kopuk,
    Eslestirme,
    Hello,
    Yanit,
    Telafi,
    Canli,
}

pub(super) fn gecmis_satiri(g: AjandaGecmisGirdisi) -> GecmisSatiri {
    let onceki = g.onceki.json();
    let sonraki = g.sonraki.json();
    let mut alanlar: BTreeSet<String> = BTreeSet::new();
    for v in [&onceki, &sonraki] {
        if let Some(n) = v.as_object() {
            alanlar.extend(n.keys().cloned());
        }
    }
    GecmisSatiri {
        rev: g.rev,
        ts_ms: g.ts_ms,
        islem: g.islem,
        yazar: g.yazar,
        ornek_tarihi: g.ornek_tarihi,
        alanlar: alanlar.into_iter().collect(),
        onceki_json: onceki.to_string(),
        sonraki_json: sonraki.to_string(),
    }
}

impl Motor {
    fn tur(&self) -> Tur {
        match self.asama {
            Asama::Kopuk | Asama::Kapaniyor => Tur::Kopuk,
            Asama::Eslestirme { .. } => Tur::Eslestirme,
            Asama::Hello { .. } => Tur::Hello,
            Asama::Yanit => Tur::Yanit,
            Asama::Telafi(_) => Tur::Telafi,
            Asama::Canli => Tur::Canli,
        }
    }

    /// Aşamayı değiştirir; dışarıdan görünen aşama değiştiyse `Degisim.baglanti`.
    fn asama_yaz(&mut self, e: &mut Etkiler, yeni: Asama) {
        if self.asama.disari() != yeni.disari() {
            e.degisim.baglanti = true;
        }
        self.asama = yeni;
    }

    /// Bağlantıyı kapatır: Kotlin soketi kapatıp `baglanti_kapandi`'yı çağırır.
    pub(crate) fn kapat(&mut self, e: &mut Etkiler, neden: &str) {
        e.kapat = Some(neden.to_string());
        self.asama_yaz(e, Asama::Kapaniyor);
    }

    fn kanal_hatasi(&mut self, e: &mut Etkiler, kod: AjandaKanalHatasi, neden: &str) {
        self.son_hata = Some(kod);
        if kod != AjandaKanalHatasi::ProtokolUyumsuz {
            self.surum_uyusmazligi = None;
        } else if self.surum_uyusmazligi.is_none() {
            self.surum_uyusmazligi = Some(SurumUyusmazligi::Bilinmiyor);
        }
        e.degisim.baglanti = true;
        self.kapat(e, neden);
    }

    /// Açık (ya da son açılan) bağlantının sürümü.
    pub(crate) fn baglanti_surumu(&self) -> Surum {
        self.surum.baglanti
    }

    /// Bu bağlantının `welcome.yetenekler`'inde `ad` var mı (ek yedeği yazılınca yüklemeyi bu açar).
    #[cfg_attr(not(test), allow(dead_code, reason = "ek yedeği (ek_yedegi) yazılınca kanal kullanacak; bugün testler okur"))]
    pub(crate) fn kanal_yetenegi(&self, ad: &str) -> bool {
        self.surum.yetenekler.iter().any(|y| y == ad)
    }

    /// Yeni bağlantının sürümü: düşülen sürüm `YUKARI_DENEME_MS`'ten tazeyse o, değilse (ya da saat geri
    /// gittiyse) en büyük; eskimiş düşüş unutulur.
    fn acilis_surumu(&mut self, simdi_ms: i64) -> Surum {
        match self.surum.dusulen {
            Some((s, an)) if (0..YUKARI_DENEME_MS).contains(&simdi_ms.saturating_sub(an)) => s,
            _ => {
                self.surum.dusulen = None;
                Surum::EN_YENI
            }
        }
    }

    /// Sunucu kopyasının dolduğu en düşük bağlantı sürümü (`KOPYA_SURUMU`; yoksa ya da okunamazsa v2).
    fn kopya_surumu(&self) -> Result<Surum, CekirdekHatasi> {
        let s = self.depo.meta_oku(KOPYA_SURUMU)?.and_then(|m| m.parse::<i64>().ok()).and_then(Surum::coz);
        Ok(s.unwrap_or(Surum::V2))
    }

    /// Bağlı kipte kopya bu bağlantıdan alt bir sürümle doldu (`hello_yolla`): `hello` boş kopya gibi, izsiz
    /// gider; servisin tam telafisi yedekten dönüş kanıtı değildir (`esitlendi`).
    fn kopya_eski(&self) -> Result<bool, CekirdekHatasi> {
        Ok(!self.yerel_mi()? && self.depo.depo_id()?.is_some() && self.kopya_surumu()? < self.surum.baglanti)
    }

    /// `protokol_uyumsuz`'un kararı (`ajanda_geri_dusus`; `ret`: ret çerçevesinden okunan sürüm, çerçevesiz
    /// 1002'de `None`). Bağlantıyı kapatmak çağıranın işidir. `YenidenDene`'de uyuşmazlık yazılmaz (öncekinin
    /// `protokol_uyumsuz`'u kalkar): kabuk sıradan kopma gibi yeniden bağlanır, yeni bağlantı düşülen sürümle
    /// açılır.
    fn geri_dus(&mut self, o: &Ortam, e: &mut Etkiler, ret: Option<i64>) {
        e.degisim.baglanti = true;
        let yon = match ajanda_geri_dusus(self.surum.baglanti.no(), ret, &AJANDA_SURUMLERI) {
            // `ajanda_geri_dusus` yalnız kümedeki sürümü önerir.
            GeriDusus::YenidenDene { surum } => match Surum::coz(surum) {
                Some(s) => {
                    // Önceki denemenin uyuşmazlığı da kalkar: alt sürüm denenecek, kullanıcıya gösterilecek
                    // bir ret yok (öteki kanal hataları olduğu gibi kalır).
                    self.surum.dusulen = Some((s, o.simdi_ms()));
                    self.surum_uyusmazligi = None;
                    if self.son_hata == Some(AjandaKanalHatasi::ProtokolUyumsuz) {
                        self.son_hata = None;
                    }
                    return;
                }
                None => SurumUyusmazligi::Bilinmiyor,
            },
            GeriDusus::UygulamaEski => SurumUyusmazligi::UygulamaEski,
            GeriDusus::ServisEski => SurumUyusmazligi::ServisEski,
            GeriDusus::Bilinmiyor => SurumUyusmazligi::Bilinmiyor,
        };
        self.son_hata = Some(AjandaKanalHatasi::ProtokolUyumsuz);
        self.surum_uyusmazligi = Some(yon);
    }

    /// Soket açıldı (köprü taşımayı kaydetti). Bağlantının sürümü seçilir (`acilis_surumu`). Eşleştirme
    /// bekliyorsa `pair_request`, eşleşmişse `hello`, ikisi de o sürümle. Önceki süreçten sonucu gelmeden
    /// kalmış işlem burada `Kopma` sayılır.
    pub(crate) fn baglanti_acildi(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        if !matches!(self.asama, Asama::Kopuk) {
            self.baglanti_kapandi(o, e, None)?;
        }
        self.kopmalari_isle(o, e)?;
        self.surum.baglanti = self.acilis_surumu(o.simdi_ms());
        self.surum.yetenekler.clear();
        self.surum.atlama = None;
        if let Some(qr) = self.bekleyen_qr()? {
            let public_key = base64_yaz(&o.kimlik.acik_anahtar()?);
            let m = AjandaYukari::PairRequest { kod: qr.kod.clone(), public_key, etiket: None };
            e.gonderilecek.push(m.kodla_surum(self.surum.baglanti));
            self.asama_yaz(e, Asama::Eslestirme { qr });
            return Ok(());
        }
        match self.eslesme_oku()? {
            Some(eslesme) => self.hello_yolla(o, e, eslesme),
            None => Err(CekirdekHatasi::Eslesme { mesaj: "eşleşme yok; önce eslestirme_baslat".into() }),
        }
    }

    fn hello_yolla(&mut self, o: &Ortam, e: &mut Etkiler, eslesme: Eslesme) -> Result<(), CekirdekHatasi> {
        let client_nonce = base64_yaz(&o.kimlik.rastgele(32)?);
        let s = self.surum.baglanti;
        // Yerel kipte boş kopya gibi (`son_rev` 0, `depo_id` yok): servis hep tam telafi yapar, koparma
        // anındaki PC temeli artımlı telafiyle ezilmez (`yerel.rs` "Geçişler"). Bağlı kipte kopya bu
        // bağlantıdan alt bir sürümle dolduysa da boş kopya gibi: tam telafi, alt sürümün taşımadığı alanlar
        // (v2 bağlantıda v3 alanları) değişmemiş kayıtlarda da gelir. Kopya hiç yoksa (`depo_id` yok) servis
        // zaten tam der.
        let yerel = self.yerel_mi()?;
        let kopya_eski = self.kopya_eski()?;
        let h = if yerel || kopya_eski {
            HelloAlanlari { son_rev: 0, depo_id: None, son_rev_izi: None }
        } else {
            self.depo.hello_alanlari()?
        };
        let m = AjandaYukari::Hello {
            device_id: eslesme.device_id.clone(),
            son_rev: h.son_rev,
            depo_id: h.depo_id,
            son_rev_izi: h.son_rev_izi,
            client_nonce: client_nonce.clone(),
            yetenekler: s.v3_mu().then(|| ISTEMCI_YETENEKLERI.iter().map(|y| y.to_string()).collect()),
        };
        e.gonderilecek.push(m.kodla_surum(s));
        self.asama_yaz(e, Asama::Hello { eslesme, client_nonce });
        Ok(())
    }

    /// Bağlantının sürümüyle çözülemeyen (`protokol_uyumsuz`: başka `v`) çerçeve. Dondurulmuş `error`
    /// zarfına uyuyorsa: `protokol_uyumsuz` geri düşüştür (`v`'si servisin en yüksek sürümü), öteki kod
    /// kodun kendisidir (bu tarafın kümesinde yoksa `gecersiz_mesaj`). Uymuyorsa sözleşme dışı bir çerçevedir:
    /// `protokol_uyumsuz`, yönü `kume_yonu`. Her durumda bağlantı kapanır.
    fn surum_disi_cerceve(&mut self, o: &Ortam, e: &mut Etkiler, metin: &str) {
        match ajanda_donmus_hata_oku(metin) {
            Some(h) if h.code == AjandaKanalHatasi::ProtokolUyumsuz.ad() => {
                self.geri_dus(o, e, Some(h.v));
                self.kapat(e, AjandaKanalHatasi::ProtokolUyumsuz.ad());
            }
            Some(h) => {
                let kod = AjandaKanalHatasi::coz(&h.code).unwrap_or(AjandaKanalHatasi::GecersizMesaj);
                self.kanal_hatasi(e, kod, kod.ad());
            }
            None => {
                self.surum_uyusmazligi = Some(kume_yonu(metin));
                self.kanal_hatasi(e, AjandaKanalHatasi::ProtokolUyumsuz, CozumKodu::ProtokolUyumsuz.ad());
            }
        }
    }

    /// Gelen metin çerçevesi (bağlantının sürümüyle `ajanda_asagi_coz_surum`'dan geçirilir; geçersizse kapat).
    pub(crate) fn cerceve_geldi(&mut self, o: &Ortam, e: &mut Etkiler, metin: &str) -> Result<(), CekirdekHatasi> {
        if self.tur() == Tur::Kopuk {
            return Ok(());
        }
        let m = match ajanda_asagi_coz_surum(metin, Some(self.surum.baglanti)) {
            Ok((_, m)) => m,
            Err(h) if h.kod == CozumKodu::ProtokolUyumsuz => {
                self.surum_disi_cerceve(o, e, metin);
                return Ok(());
            }
            Err(h) => {
                self.kanal_hatasi(e, h.kod.kanal_hatasi(), h.kod.ad());
                return Ok(());
            }
        };
        let sonuc = self.cerceveyi_isle(o, e, m);
        if sonuc.is_err() {
            // Depo ya da kabuk hatası: yarım kalan telafi/işlem sonraki bağlantıda baştan yapılır. Aşama
            // hangisi olursa olsun (işleyici hatadan önce `Kapaniyor`'a geçirmiş olabilir: o zaman taşımaya
            // henüz kapat gitmemiştir) taşıma kapattırılır; yoksa soket açık ama işlemez kalır. Buraya
            // girerken aşama `Kopuk`/`Kapaniyor` değildi (yukarıda dönülür), yani kapat bu çerçeveye aittir.
            self.kanal_hatasi(e, AjandaKanalHatasi::IcHata, "iç hata");
        }
        sonuc
    }

    fn cerceveyi_isle(&mut self, o: &Ortam, e: &mut Etkiler, m: AjandaAsagi) -> Result<(), CekirdekHatasi> {
        match (self.tur(), m) {
            (_, AjandaAsagi::Error { code: AjandaKanalHatasi::ProtokolUyumsuz, .. }) => {
                // Bağlantının sürümüyle gelen ret: ret sürümü denenenin kendisidir (`bilinmiyor`).
                self.geri_dus(o, e, Some(self.surum.baglanti.no()));
                self.kapat(e, AjandaKanalHatasi::ProtokolUyumsuz.ad());
                Ok(())
            }
            (_, AjandaAsagi::Error { code, .. }) => {
                self.kanal_hatasi(e, code, code.ad());
                Ok(())
            }
            (Tur::Eslestirme, AjandaAsagi::PairResult { ok, device_id, code, .. }) => {
                let Asama::Eslestirme { qr } = std::mem::replace(&mut self.asama, Asama::Kapaniyor) else { unreachable!() };
                e.degisim.eslesme = true;
                match (ok, device_id) {
                    (true, Some(device_id)) => {
                        let eslesme = self.eslesme_kaydet(&qr, &device_id)?;
                        // Bağlantı açık kalır: aynı bağlantıda kimlik doğrulamasıyla sürer.
                        self.hello_yolla(o, e, eslesme)
                    }
                    _ => {
                        let kod = code.unwrap_or(AjandaKanalHatasi::IcHata);
                        self.eslesme_reddedildi(kod)?;
                        self.kanal_hatasi(e, kod, "eşleştirme reddedildi");
                        Ok(())
                    }
                }
            }
            (Tur::Hello, AjandaAsagi::AuthChallenge { server_nonce, server_signature }) => {
                let Asama::Hello { eslesme, client_nonce } = std::mem::replace(&mut self.asama, Asama::Kapaniyor) else {
                    unreachable!()
                };
                self.sinamayi_yanitla(o, e, &eslesme, &client_nonce, &server_nonce, &server_signature)
            }
            (Tur::Yanit, AjandaAsagi::Welcome { depo_id, tam, yetenekler, .. }) => {
                self.surum.yetenekler = yetenekler.unwrap_or_default();
                // Alt sürümlü bağlantı kopyaya o sürümün taşıdığı kadarını yazar: üst sürümün ilk bağlantısı
                // tam telafi istesin (`hello_yolla`).
                let s = self.surum.baglanti;
                if s < Surum::EN_YENI {
                    self.depo.meta_yaz(KOPYA_SURUMU, Some(&s.no().to_string()))?;
                }
                self.servis_surumunu_yaz(e, s)?;
                // D2, kesin kural: bağlı kipte saklı `depo_id`'den farklı depo (başka servisle yeni eşleşme ya
                // da sıfırdan kurulmuş servis) görünen kopyayı tam telafisiyle ezemez. Önce koparmanın veri
                // kısmı (`depo_degisti`, eşleşme kalır), sonra bu bağlantı aşağıda yerel kipten bağlanma
                // olarak sürer. Saklı `depo_id` yoksa (ilk `welcome`) bugünkü gibi.
                if !self.yerel_mi()?
                    && let Some(eski) = self.depo.depo_id()?
                    && eski != depo_id
                {
                    self.depo_degisti(o, e, &depo_id)?;
                }
                // Tam telafi kuyruğa dokunmaz (`ajanda_kuyruk_karari(TamTelafi)` = `Bekle`, deneme aynı):
                // işlemler `esitlendi`'de taze kopya üstüne yeniden uygulanır ve sırayla yeniden gider.
                // Yerel kipte telafi hep toplanır (servis boş `hello`'ya zaten tam der): PC temeli bağlanma
                // bitene dek koparma anındaki haliyle kalmalı.
                let tam = if tam || self.yerel_mi()? {
                    self.depo.telafiyi_sil()?;
                    Some((depo_id, 0))
                } else {
                    self.depo.depo_id_yaz(&depo_id)?;
                    None
                };
                self.asama_yaz(e, Asama::Telafi(Telafi { tam, tampon: Vec::new() }));
                Ok(())
            }
            (Tur::Telafi, AjandaAsagi::Kayit { kayit }) => {
                let Asama::Telafi(t) = &mut self.asama else { unreachable!() };
                t.tampon.push(kayit);
                if t.tampon.len() >= TELAFI_TAMPONU {
                    self.telafi_tamponunu_yaz(o, e)?;
                }
                Ok(())
            }
            (Tur::Telafi, AjandaAsagi::Esitlendi { .. }) => self.esitlendi(o, e),
            (Tur::Canli, AjandaAsagi::Kayit { kayit }) => self.sunucu_kayitlarini_uygula(o, e, vec![kayit]),
            (Tur::Canli, AjandaAsagi::IslemSonucu { islem_id, ok, rev, code, korunan_alanlar, kural, .. }) => {
                let sonuc = IslemSonucuGirdisi { ok, rev, code, korunan_alanlar: korunan_alanlar.unwrap_or_default(), kural };
                self.islem_sonucu(o, e, &islem_id, sonuc)
            }
            (Tur::Canli, AjandaAsagi::Gecmis { istek_id, kayit_id, girdiler, devami, code }) => {
                self.gecmis_geldi(e, &istek_id, &kayit_id, girdiler, devami, code);
                Ok(())
            }
            (_, m) => {
                self.kanal_hatasi(e, AjandaKanalHatasi::GecersizMesaj, &format!("beklenmeyen çerçeve: {}", m.tur()));
                Ok(())
            }
        }
    }

    /// `auth_challenge`: PC imzasını QR'daki anahtarla doğrula, telefonun imzasını yolla.
    fn sinamayi_yanitla(
        &mut self,
        o: &Ortam,
        e: &mut Etkiler,
        eslesme: &Eslesme,
        client_nonce: &str,
        server_nonce: &str,
        server_signature: &str,
    ) -> Result<(), CekirdekHatasi> {
        let pc_metni = ajanda_kimlik_imza_metni(ImzaRolu::Pc, &eslesme.device_id, client_nonce, server_nonce);
        let gecerli = match (base64_coz(&eslesme.server_public_key), base64_coz(server_signature)) {
            (Some(anahtar), Some(imza)) => o.kimlik.dogrula(anahtar, pc_metni.into_bytes(), imza)?,
            _ => false,
        };
        if !gecerli {
            self.kanal_hatasi(e, AjandaKanalHatasi::ImzaGecersiz, "PC imzası geçersiz");
            return Ok(());
        }
        let metin = ajanda_kimlik_imza_metni(ImzaRolu::Telefon, &eslesme.device_id, client_nonce, server_nonce);
        let imza = o.kimlik.imzala(metin.into_bytes())?;
        e.gonderilecek.push(AjandaYukari::AuthResponse { signature: base64_yaz(&imza) }.kodla_surum(self.surum.baglanti));
        self.asama_yaz(e, Asama::Yanit);
        Ok(())
    }

    /// Tam telafi sürüyor mu (testler).
    #[cfg(test)]
    pub(super) fn tam_telafi_suruyor(&self) -> bool {
        matches!(&self.asama, Asama::Telafi(Telafi { tam: Some(_), .. }))
    }

    /// Telafi tamponunu yazar: tam telafide toplanan kopyaya, artımlıda sunucu ve görünen kopyaya.
    pub(super) fn telafi_tamponunu_yaz(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        let Asama::Telafi(t) = &mut self.asama else { return Ok(()) };
        let tampon = std::mem::take(&mut t.tampon);
        if t.tam.is_none() {
            return self.sunucu_kayitlarini_uygula(o, e, tampon);
        }
        self.depo.yazma(|d| {
            for k in &tampon {
                d.kopya_kaydi_uygula(KopyaTablosu::Telafi, k)?;
            }
            Ok(())
        })?;
        if let Asama::Telafi(Telafi { tam: Some((_, son_rev)), .. }) = &mut self.asama {
            *son_rev = tampon.iter().map(|k| k.revizyon).fold(*son_rev, i64::max);
        }
        Ok(())
    }

    /// Artımlı telafi ya da canlı `kayit`'ler: sunucu kopyasına (yalnız büyük revizyon), `son_rev`, görünen
    /// kopya; tek işlem. Kayıt geldiyse onun revizyonuna kadar onaylanmış kuyruk satırları gereksizdir.
    fn sunucu_kayitlarini_uygula(&mut self, o: &Ortam, e: &mut Etkiler, kayitlar: Vec<AjandaKaydi>) -> Result<(), CekirdekHatasi> {
        if kayitlar.is_empty() {
            return Ok(());
        }
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let degisen = self.depo.yazma(|d| {
            // Kopya yazılmadan önce: temeli yitecek liste satırlarının tabanı (G2).
            let gelenler: BTreeSet<&str> = kayitlar.iter().map(|k| k.kayit_id.as_str()).collect();
            liste_temeli::yakala(d, &b, Some(&gelenler))?;
            let onceki_rev = d.son_rev()?;
            let mut son_rev = onceki_rev;
            let mut dokunulan: BTreeSet<&str> = BTreeSet::new();
            for k in &kayitlar {
                son_rev = son_rev.max(k.revizyon);
                let yazildi = d.kopya_kaydi_uygula(KopyaTablosu::Sunucu, k)?;
                let rev = d.sunucu_revizyonu(&k.kayit_id)?.unwrap_or(k.revizyon);
                let onay_bitti = d.kaydin_onaylananlarini_sil(&k.kayit_id, rev)?;
                if yazildi || onay_bitti {
                    dokunulan.insert(&k.kayit_id);
                }
            }
            if son_rev != onceki_rev {
                d.son_rev_yaz(son_rev)?;
            }
            let mut degisen = Vec::new();
            for kayit_id in dokunulan {
                if gorunen_yenile(d, &b, kayit_id)? {
                    degisen.push(kayit_id.to_string());
                }
            }
            Ok(degisen)
        })?;
        self.gorunenler_degisti(o, e, &degisen);
        Ok(())
    }

    /// `esitlendi`: telafi biter, bağlantı canlı olur, kuyruk yollanmaya başlar.
    fn esitlendi(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        self.telafi_tamponunu_yaz(o, e)?;
        let Asama::Telafi(t) = std::mem::replace(&mut self.asama, Asama::Kapaniyor) else { unreachable!() };
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let simdi = o.simdi_ms().to_string();
        // Yerel kipte bağlanma burada biter: servisin tam kopyası elde edildi; tek işlemde yerel kayıtlar
        // kuyruğa dökülür ve kip `bagli` olur (`yerel.rs` `yereli_kuyruga_dok`). Yerel kipte telafi hep tamdır.
        // D4: gidecek bir şey varsa önce kullanıcının onayı (`birlestirme.rs`); beklerken telafi aşamasında
        // kalınır (canlı `kayit`'ler toplanan kopyaya), onay bağlantıyı canlıya geçirir.
        let yerel = self.yerel_mi()?;
        // Tam telafi kopyanın yerine geçer: kopya artık bu bağlantının sürümüyle dolu (`KOPYA_SURUMU`).
        let kopya_surumu = self.surum.baglanti.no().to_string();
        // `hello` izsiz gittiyse (kopya eski) servisin tam demesi iz kaybı değildir.
        let iz_yollandi = !self.kopya_eski()?;
        match t.tam {
            Some((depo_id, son_rev)) if yerel => {
                // Yerel kipten (D2 başka depo da) bağlanma da tam telafidir: liste işaretleri düşer (yerel kipte
                // zaten görünmez; onay beklense de geri gelmez, yerel kipte `islem_sonucu` yoktur).
                self.depo.meta_yaz(LISTE_KORUNANI, None)?;
                if !self.yerelden_baglan(o, e, &b, &depo_id, son_rev)? {
                    self.asama = Asama::Telafi(Telafi { tam: Some((depo_id, son_rev)), tampon: Vec::new() });
                    return Ok(());
                }
            }
            Some((depo_id, son_rev)) => {
                self.depo.yazma(|d| {
                    // Kopya yerine geçmeden önce: kuyruktaki liste satırlarının tabanı (G2).
                    liste_temeli::yakala(d, &b, None)?;
                    // Aynı depo (servis yedekten dönmüş): PC'nin yitirdiği onaylı haller kuyruğa (`yerel.rs`).
                    super::yerel::geri_donenleri_kuyruga_koy(d, o, &b, &depo_id, iz_yollandi)?;
                    d.telafiyi_sunucuya_gecir()?;
                    d.depo_id_yaz(&depo_id)?;
                    d.son_rev_yaz(son_rev)?;
                    // Kopya yerine geçti (servis yedekten dönmüş ya da başka depo): liste işaretlerinin revizyonu
                    // artık güvenilmez, düşer (`LISTE_KORUNANI`; yalnız bilgi işaretidir).
                    d.meta_yaz(LISTE_KORUNANI, None)?;
                    // Telafi her onaylanmış işlemin sonucunu kapsar (`bas_rev` sonuçlardan sonra).
                    d.butun_onaylananlari_sil()?;
                    d.sahipsiz_gorunenleri_sil()?;
                    for k in d.gorunenden_farkli_sunucu_kayitlari()? {
                        d.gorunen_yaz(&k, false)?;
                    }
                    for kayit_id in d.kuyruktaki_kayitlar()? {
                        gorunen_yenile(d, &b, &kayit_id)?;
                    }
                    d.meta_yaz(anahtar::SON_ESITLENME_MS, Some(&simdi))?;
                    d.meta_yaz(KOPYA_SURUMU, Some(&kopya_surumu))?;
                    Ok(())
                })?;
                self.hepsi_degisti(o, e);
            }
            None => {
                let degisen = self.depo.yazma(|d| {
                    let mut degisen = Vec::new();
                    for kayit_id in d.butun_onaylananlari_sil()? {
                        if gorunen_yenile(d, &b, &kayit_id)? {
                            degisen.push(kayit_id);
                        }
                    }
                    d.meta_yaz(anahtar::SON_ESITLENME_MS, Some(&simdi))?;
                    Ok(degisen)
                })?;
                self.gorunenler_degisti(o, e, &degisen);
            }
        }
        self.son_hata = None;
        self.surum_uyusmazligi = None;
        e.degisim.baglanti = true;
        self.asama = Asama::Canli;
        self.kuyruk_ilerlet(o, e)
    }

    /// Bilinen servis sürümünü ve yeteneklerini yazar (`welcome`, `SERVIS_SURUMU`, `SERVIS_YETENEKLERI`: bu
    /// bağlantının `yetenekler`'i, önceden `self.surum.yetenekler`'e yazılmış). Erteleme ölçüsü değiştiyse (servis
    /// güncellendi, geri alındı ya da yetenek kazandı/bıraktı): `Degisim.baglanti` (sayılar) ve iki ölçüden birinde
    /// ertelenen bekleyen satırların kayıtları `Degisim.kayitlar`'a (kayıt işareti).
    fn servis_surumunu_yaz(&mut self, e: &mut Etkiler, s: Surum) -> Result<(), CekirdekHatasi> {
        let yeni = s.no().to_string();
        let yetenekler = serde_json::Value::from(self.surum.yetenekler.clone()).to_string();
        if self.depo.meta_oku(SERVIS_SURUMU)?.as_deref() == Some(yeni.as_str())
            && self.depo.meta_oku(SERVIS_YETENEKLERI)?.as_deref() == Some(yetenekler.as_str())
        {
            return Ok(());
        }
        let once = erteleme_olcusu(&self.depo)?;
        self.depo.meta_yaz(SERVIS_SURUMU, Some(&yeni))?;
        self.depo.meta_yaz(SERVIS_YETENEKLERI, Some(&yetenekler))?;
        let sonra = erteleme_olcusu(&self.depo)?;
        if once == sonra {
            return Ok(());
        }
        e.degisim.baglanti = true;
        let kuyruk = erteleme_adaylari(&self.depo)?;
        for olcu in [once, sonra] {
            for (satir, hal) in kuyruk.iter().zip(kuyruk_ertelemeleri(&kuyruk, olcu)) {
                if hal != SatirErtelemesi::Yok {
                    e.kayit_degisti(&satir.kayit_id);
                }
            }
        }
        Ok(())
    }

    /// Bu bağlantının ertelemesi (gönderim anı, "Liste ertelemesi"): sürümü ve `welcome.yetenekler`'i.
    fn baglanti_olcusu(&self) -> Option<Olcu> {
        Olcu::sec(self.surum.baglanti, self.kanal_yetenegi(AJANDA_LISTE_YETENEGI))
    }

    /// Canlıysa ve yolda işlem yoksa kuyruğun sıradaki satırını bağlantının sürümüyle yollar. Çözülemeyen
    /// satır ret listesine geçer. Bağlantının taşıyamadığı alanları olan işlem ertelenir ("Erteleme"; v3'te
    /// `liste_birlesimi` yoksa liste alanları, "Liste ertelemesi"; ölçü `baglanti_olcusu`): gidecek kısmı yoksa
    /// yerinde kalır ve atlanır; varsa bölünür (`v3_kalanini_ertele`) ve gidecek kısmı yollanır.
    pub(crate) fn kuyruk_ilerlet(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        if self.tur() != Tur::Canli || !self.depo.kuyruk_yollananlar()?.is_empty() {
            return Ok(());
        }
        let surum = self.surum.baglanti;
        let olcu = self.baglanti_olcusu();
        'bastan: loop {
            // Erteleme yokken her satır olduğu gibi gider: yalnız baş okunur. Ertelemede kuyruk baştan birer satır,
            // ilk ertelenmemiş satıra dek yürünür; her satırın hali kendi kaydının satırlarıyla hesaplanır (hal kayıt
            // başınadır; kayıt dizinle okunur). Uzun kuyruğun boşalması her gönderimde bütün kuyruğu okumaz (R6);
            // baştaki ertelenmiş önek de her gönderimde yeniden yürünüp çözülmez (`Atlama`, bulgu 3).
            let mut kayit_halleri: BTreeMap<String, BTreeMap<i64, SatirErtelemesi>> = BTreeMap::new();
            let mut atlama = if olcu.is_none() { None } else { self.gecerli_atlama()? };
            let mut siradaki = match atlama {
                Some(a) => self.depo.kuyruk_sonraki(a.son)?,
                None => self.depo.kuyruk_basi()?,
            };
            let mut bas = None;
            while let Some(s) = siradaki {
                let hal = if olcu.is_none() {
                    SatirErtelemesi::Yok
                } else {
                    if !kayit_halleri.contains_key(&s.kayit_id) {
                        let kaydin = self.depo.kuyruk_kaydin(&s.kayit_id)?;
                        let haller = kuyruk_ertelemeleri(&kaydin, olcu);
                        kayit_halleri.insert(s.kayit_id.clone(), kaydin.iter().map(|k| k.sira).zip(haller).collect());
                    }
                    kayit_halleri[&s.kayit_id].get(&s.sira).copied().unwrap_or(SatirErtelemesi::Yok)
                };
                if hal != SatirErtelemesi::Tam {
                    bas = Some(s);
                    break;
                }
                // Bütünüyle ertelenmiş ya da sırası tutulan: yerinde kalır, önek uzar, arkasındaki satıra geçilir.
                let (adet, deneme, bayt) = atlama.map_or((0, 0, 0), |a| a.iz);
                let iz = (adet + 1, deneme + i64::from(s.deneme), bayt + s.islem_json.len() as i64);
                atlama = Some(Atlama { son: s.sira, iz });
                siradaki = self.depo.kuyruk_sonraki(s.sira)?;
            }
            if olcu.is_some() {
                self.surum.atlama = atlama;
            }
            let Some(bas) = bas else { return Ok(()) };
            let Some(islem) = islem_coz(&bas.islem_json) else {
                self.ret_listesine_tasi(o, e, &bas, KuyrukRetNedeni::GecersizIslem, None)?;
                continue 'bastan;
            };
            // Bildirim eklemesi `bildirim_yolu`'nu konuşmayan bağlantıya (eski servis, v2) yollanmaz: servis onu
            // kalıcı `gecersiz_islem` ile reddederdi. Gövdesiyle ret listesine `kural: bildirim_yolu` olarak düşer
            // (uygulama öneri fişine çevirir; `motor/bildirim.rs`).
            if matches!(&islem, AjandaIslem::Ekle { girdi_yolu: crate::model::GirdiYolu::Bildirim, .. })
                && !self.kanal_yetenegi(crate::model::bildirim::AJANDA_BILDIRIM_YETENEGI)
            {
                let kural = crate::model::bildirim::AJANDA_BILDIRIM_YETENEGI;
                self.ret_listesine_tasi(o, e, &bas, KuyrukRetNedeni::GecersizIslem, Some(kural))?;
                continue 'bastan;
            }
            let bolum = match olcu {
                Some(olcu) => olcu.bol(&islem),
                None => islem.surume_bol(surum),
            };
            match bolum {
                SurumBolumu { gidecek: Some(gidecek), kalan: None } => {
                    self.depo.kuyruk_yollandi_yaz(bas.sira, true)?;
                    e.gonderilecek.push(AjandaYukari::Islem { islem_id: bas.islem_id, islem: gidecek }.kodla_surum(surum));
                }
                // Satır gidecek kısmına döner, kalanı arkasına girer; döngü yeniden okur ve onu yollar.
                SurumBolumu { gidecek: Some(gidecek), kalan: Some(kalan) } => {
                    self.v3_kalanini_ertele(o, e, &bas, &gidecek, &kalan)?;
                    continue 'bastan;
                }
                // `kuyruk_ertelemeleri` gidecek kısmı olmayanı `Tam` sayar: buraya gelmez.
                SurumBolumu { gidecek: None, .. } => {}
            }
            return Ok(());
        }
    }

    /// Atlama önbelleği hâlâ geçerliyse o (`Atlama`): önekin izi depodakiyle aynı. Değilse atılır.
    fn gecerli_atlama(&mut self) -> Result<Option<Atlama>, CekirdekHatasi> {
        let Some(a) = self.surum.atlama else { return Ok(None) };
        if self.depo.kuyruk_onek_izi(a.son)? == a.iz {
            return Ok(Some(a));
        }
        self.surum.atlama = None;
        Ok(None)
    }

    /// Ertelemeli bağlantıda karma kuyruk satırını böler, tek işlemde: satır yerinde gidecek kısmına döner
    /// (`islem_id`, deneme, an aynı), kalan (`kalan`, v3 ya da liste alanlarının `guncelle`'si) yeni bir `islem_id`'yle,
    /// denemesiz ve aynı anla hemen arkasına girer; arkasındakiler aynı sırayla yeniden dizilir (satırın
    /// işlemini yerinde yazmak `kuyruk_islemini_yaz` ile olur ama kalanın araya girmesi olmaz: `sira`
    /// `AUTOINCREMENT`'tır, yeni satır yalnız sona girer; yolda satır yokken çağrılır, onaylanmışların
    /// `bekledigi_rev`'i geri yazılır). İki satırın etkisi özgün satırınkiyle aynıdır: görünen kopya yine de
    /// yeniden hesaplanır.
    fn v3_kalanini_ertele(
        &mut self,
        o: &Ortam,
        e: &mut Etkiler,
        bas: &KuyrukSatiri,
        gidecek: &AjandaIslem,
        kalan: &AjandaIslem,
    ) -> Result<(), CekirdekHatasi> {
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let kalan_satiri = KuyrukSatiri {
            islem_id: Motor::yeni_kimlik(o, "i_")?,
            islem_json: kalan.json().to_string(),
            deneme: 0,
            yollandi: false,
            bekledigi_rev: None,
            ..bas.clone()
        };
        let degisti = self.depo.yazma(|d| {
            let arkasi: Vec<KuyrukSatiri> = d.kuyruk()?.into_iter().filter(|s| s.sira >= bas.sira).collect();
            for s in &arkasi {
                d.kuyruk_sil(s.sira)?;
            }
            for s in &arkasi {
                if s.sira == bas.sira {
                    d.kuyruga_yeniden_ekle(&KuyrukSatiri { islem_json: gidecek.json().to_string(), ..s.clone() })?;
                    d.kuyruga_yeniden_ekle(&kalan_satiri)?;
                } else {
                    d.kuyruga_yeniden_ekle(s)?;
                }
            }
            // Listeleri kalan taşır: yakalanmış taban (G2) onundur.
            liste_temeli::tasi(d, &bas.islem_id, &kalan_satiri.islem_id)?;
            if arkasi.iter().any(|s| s.bekledigi_rev.is_some()) {
                for yeni in d.kuyruk()? {
                    if let Some(rev) = arkasi.iter().find(|s| s.islem_id == yeni.islem_id).and_then(|s| s.bekledigi_rev) {
                        d.kuyruk_onaylandi_yaz(yeni.sira, rev)?;
                    }
                }
            }
            gorunen_yenile(d, &b, &bas.kayit_id)
        })?;
        e.degisim.baglanti = true;
        if degisti {
            self.gorunenler_degisti(o, e, std::slice::from_ref(&bas.kayit_id));
        }
        Ok(())
    }

    /// `islem_sonucu` çerçevesi (`IslemSonucuGirdisi`). Başarıda `korunan_alanlar`'da bir liste alanı varsa
    /// (servis tabanı kuramadı, "yalnız ekle": telefonun çıkardığı öğeler kaldı) kayda liste işareti yazılır
    /// (`liste_korunani_yaz`, `KayitGorunumu.cikarma_uygulanmadi`); kalıcı retteki `kural` ret satırına geçer
    /// (`RET_KURALI`, `RetGirdisi.kural`).
    fn islem_sonucu(&mut self, o: &Ortam, e: &mut Etkiler, islem_id: &str, g: IslemSonucuGirdisi) -> Result<(), CekirdekHatasi> {
        // Yolda olmayan işlemin sonucu (eski ya da yinelenen): yok sayılır.
        let Some(s) = self.depo.kuyruk_yollananlar()?.into_iter().find(|s| s.islem_id == islem_id) else {
            return Ok(());
        };
        let IslemSonucuGirdisi { ok, rev, code, korunan_alanlar, kural } = g;
        let olay = if ok { KuyrukOlayi::SonucOk } else { KuyrukOlayi::SonucRet(code.unwrap_or(AjandaRetNedeni::IcHata)) };
        match ajanda_kuyruk_karari(olay, s.deneme) {
            KuyrukKarari::Cikar => {
                let cevirici = o.cevirici();
                let b = self.iyimser_baglam(o, &cevirici)?;
                let liste_korunan: Vec<AjandaAlani> =
                    korunan_alanlar.into_iter().filter(|a| matches!(a, AjandaAlani::Baglantilar | AjandaAlani::Ekler)).collect();
                let (degisti, isaret) = self.depo.yazma(|d| {
                    let sunucu_rev = d.sunucu_revizyonu(&s.kayit_id)?;
                    match rev {
                        Some(r) if sunucu_rev.is_none_or(|sr| sr < r) => d.kuyruk_onaylandi_yaz(s.sira, r)?,
                        _ => d.kuyruk_sil(s.sira)?,
                    }
                    let isaret = match rev.or(sunucu_rev) {
                        Some(r) if ok => liste_korunani_yaz(d, &s.kayit_id, r, &liste_korunan)?,
                        _ => false,
                    };
                    Ok((gorunen_yenile(d, &b, &s.kayit_id)?, isaret))
                })?;
                e.degisim.baglanti = true;
                if degisti {
                    self.gorunenler_degisti(o, e, std::slice::from_ref(&s.kayit_id));
                } else if isaret {
                    e.kayit_degisti(&s.kayit_id);
                }
            }
            KuyrukKarari::Bekle { deneme } => {
                self.depo.kuyruk_deneme_yaz(s.sira, deneme)?;
            }
            KuyrukKarari::RetListesi { neden } => self.ret_listesine_tasi(o, e, &s, neden, kural.as_deref())?,
        }
        self.kuyruk_ilerlet(o, e)
    }

    /// İşlemi ret listesine taşır: kuyruktan çıkar, iyimser hali geri alınır (görünen kopya yeniden
    /// hesaplanır), içeriği ve nedeniyle kullanıcıya görünür. `kural`: servisin bildirdiği bozulan kural (v3
    /// `islem_sonucu.kural`), ret satırının metnine `RET_KURALI` olarak girer.
    pub(crate) fn ret_listesine_tasi(
        &mut self,
        o: &Ortam,
        e: &mut Etkiler,
        s: &KuyrukSatiri,
        neden: KuyrukRetNedeni,
        kural: Option<&str>,
    ) -> Result<(), CekirdekHatasi> {
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let ts_ms = o.simdi_ms();
        let degisti = self.depo.yazma(|d| {
            let islem = islem_coz(&s.islem_json);
            let govde_json = istenen_govde(d, &b, &s.kayit_id, s.sira, islem.as_ref())?
                .map(|g| g.alanlari_yaz(Yazici::yeni()).bitir().to_string());
            // Bölünmüş `ekle`'nin v3 kalanı girdiye katılır ve kuyruktan çıkar (R3, `reddedilen_eklenin_kalani`).
            let kalan = reddedilen_eklenin_kalani(d, s, islem.as_ref())?;
            d.ret_ekle(&RetSatiri {
                islem_id: s.islem_id.clone(),
                kayit_id: s.kayit_id.clone(),
                // Bölünmüş `ekle`'nin girdisi bütün `ekle`'dir (R3); servisin bildirdiği kural onun üstüne yazılır.
                islem_json: {
                    let girdi_json = kalan.as_ref().map_or_else(|| s.islem_json.clone(), |(j, _)| j.clone());
                    match kural {
                        Some(k) => kuralli_json(&girdi_json, k),
                        None => girdi_json,
                    }
                },
                neden: neden.ad().to_string(),
                ts_ms,
                govde_json,
                sira: s.sira,
            })?;
            d.kuyruk_sil(s.sira)?;
            if let Some((_, sira)) = kalan {
                d.kuyruk_sil(sira)?;
            }
            gorunen_yenile(d, &b, &s.kayit_id)
        })?;
        e.degisim.ret_listesi = true;
        e.degisim.baglanti = true;
        if degisti {
            self.gorunenler_degisti(o, e, std::slice::from_ref(&s.kayit_id));
        }
        Ok(())
    }

    /// Yollanmış ama sonucu gelmemiş satırlar: `Kopma` (bu bağlantı ya da ölen süreçten kalan).
    fn kopmalari_isle(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        for s in self.depo.kuyruk_yollananlar()? {
            e.degisim.baglanti = true;
            match ajanda_kuyruk_karari(KuyrukOlayi::Kopma, s.deneme) {
                KuyrukKarari::Bekle { deneme } => self.depo.kuyruk_deneme_yaz(s.sira, deneme)?,
                KuyrukKarari::RetListesi { neden } => self.ret_listesine_tasi(o, e, &s, neden, None)?,
                // Kopma hiçbir zaman çıkarmaz; yine de satır yollanmamış sayılsın.
                KuyrukKarari::Cikar => self.depo.kuyruk_yollandi_yaz(s.sira, false)?,
            }
        }
        Ok(())
    }

    /// Soket kapandı: süren tam telafi atılır, artımlı tampon yazılır (gelenler geçerli), yollanmış işlem
    /// `Kopma` sayılır (`kural::kuyruk`), bekleyen geçmiş istekleri düşer. `kapanis_kodu`: karşı tarafın
    /// kapanış çerçevesinin kodu (biliniyorsa). Servis 1002'yi yalnız `protokol_uyumsuz` ile kullanır; ret
    /// çerçevesi gelmemişse karar çerçevesiz geri düşüştür (`geri_dus(None)`), ama yalnız servis bağlantının
    /// sürümünü henüz kabul etmemişken: `pair_request` ya da `hello` yanıtsızken (`Eslestirme`, `Hello`).
    /// `auth_challenge` geldikten sonra (`Yanit`, telafi, canlı) servis sürümü sabitlemiş ve o sürümle yazmıştır
    /// (sürümü bağlantının ilk `hello`/`pair_request`'inden sabitler, uymayanı `auth_challenge`'dan önce reddeder);
    /// telefon da her çerçeveyi o sürümle yazar: 1002 sürüm uyuşmazlığı olamaz, başka bir nedendir ve sıradan
    /// kopma sayılır (R7; yoksa telefon v3 serviste boşuna bir saat v2'de kalırdı).
    pub(crate) fn baglanti_kapandi(&mut self, o: &Ortam, e: &mut Etkiler, kapanis_kodu: Option<i32>) -> Result<(), CekirdekHatasi> {
        // Motor bu bağlantıyı kendisi kapattıysa (`Kapaniyor`: çözülen ret çerçevesi kararı zaten verdi)
        // kapanış kodu yeni bilgi değildir; değilse bu bağlantının uyuşmazlığı yalnız koddan bilinir.
        if kapanis_kodu == Some(KAPANIS_PROTOKOL_HATASI) && matches!(self.asama, Asama::Eslestirme { .. } | Asama::Hello { .. }) {
            self.geri_dus(o, e, None);
        }
        self.surum.yetenekler.clear();
        self.surum.atlama = None;
        let eski = std::mem::replace(&mut self.asama, Asama::Kopuk);
        if eski.disari() != BaglantiAsamasi::Kopuk {
            e.degisim.baglanti = true;
        }
        let mut sonuc = Ok(());
        if let Asama::Telafi(t) = eski {
            sonuc = match t.tam {
                Some(_) => self.depo.telafiyi_sil(),
                None => self.sunucu_kayitlarini_uygula(o, e, t.tampon),
            };
        }
        let kopma = self.kopmalari_isle(o, e);
        for (kayit_id, sayfa) in self.gecmis.iter_mut() {
            if sayfa.yukleniyor {
                sayfa.yukleniyor = false;
                e.degisim.gecmis.push(kayit_id.clone());
            }
        }
        self.gecmis_istekleri.clear();
        sonuc.and(kopma)
    }

    pub(crate) fn baglanti_durumu(&self) -> Result<BaglantiDurumu, CekirdekHatasi> {
        // Yerel kipte kuyruk yoktur (göç 4 toplar, yerel yazar kullanmaz): gönderilecek iş sıfırdır. Bütünüyle
        // ertelenmiş satır bu serviste gönderilecek iş değildir ama gönderilmemiştir ("Erteleme"): ayrı sayılır.
        let (kuyrukta, ertelenen) = if self.yerel_mi()? {
            (0, 0)
        } else {
            let tam = self.ertelenenler()?.1;
            (self.depo.kuyruk_sayisi()? - tam, tam)
        };
        Ok(BaglantiDurumu {
            asama: self.asama.disari(),
            kuyrukta: i32::try_from(kuyrukta).unwrap_or(i32::MAX),
            ret_listesinde: i32::try_from(self.depo.ret_sayisi()?).unwrap_or(i32::MAX),
            son_esitlenme_ms: self.depo.meta_oku(anahtar::SON_ESITLENME_MS)?.and_then(|s| s.parse().ok()),
            son_hata: self.son_hata,
            surum_uyusmazligi: self.surum_uyusmazligi,
            ertelenen_islem: i32::try_from(ertelenen).unwrap_or(i32::MAX),
            yukari_deneme_ms: self.yukari_deneme_ani(),
            gecmis_bekleme_ms: self.gecmis_bekleme_ani(),
        })
    }

    /// Açık bağlantı alt sürümde canlı mı (yukarı denemenin konusu).
    fn alt_surumde_canli(&self) -> bool {
        self.tur() == Tur::Canli && self.surum.baglanti < Surum::EN_YENI
    }

    /// Açık bağlantı düşülen alt sürümde canlıysa yukarı deneme anı: düşüş anı + `YUKARI_DENEME_MS`
    /// (`BaglantiDurumu.yukari_deneme_ms`).
    fn yukari_deneme_ani(&self) -> Option<i64> {
        let (_, an) = self.surum.dusulen.filter(|_| self.alt_surumde_canli())?;
        Some(an.saturating_add(YUKARI_DENEME_MS))
    }

    /// Alt sürümlü açık bağlantıdan yukarı deneme (`YUKARI_DENEME_MS`): düşüş eskidiyse (ya da saat geri
    /// gittiyse: `acilis_surumu` gibi), bağlantı canlıysa ve yolda işlem yoksa bağlantı kapatılır; kabuk sıradan
    /// kopma gibi yeniden bağlanır, yeni bağlantı en büyükle açılır (eski serviste bedeli bir ret ve bir yeniden
    /// bağlanmadır, sonra yine düşülür). Hata ya da uyuşmazlık yazılmaz. Köprü her çağrının sonunda çağırır
    /// (`kopru::Cekirdek::calistir`): gelen çerçeve, yazma, durum okuma.
    pub(crate) fn yukari_denemesi(&mut self, o: &Ortam, e: &mut Etkiler) -> Result<(), CekirdekHatasi> {
        // Yanıtsız geçmiş isteği her sürümde düşer (C5): v3 bağlantıda kaybolan yanıt da sayfayı sonsuza dek
        // "yükleniyor"da bırakmaz.
        let gecmis_bekliyor = self.gecmis_beklemesi(o, e);
        if !self.alt_surumde_canli() {
            return Ok(());
        }
        let simdi = o.simdi_ms();
        if self.surum.dusulen.is_some_and(|(_, an)| (0..YUKARI_DENEME_MS).contains(&simdi.saturating_sub(an))) {
            return Ok(());
        }
        if !self.depo.kuyruk_yollananlar()?.is_empty() {
            return Ok(());
        }
        // Yanıtı beklenen geçmiş isteği varken de beklenir: kapatmak onu düşürür, kullanıcı hatasız boş geçmiş
        // görürdü (bulgu 1). Yanıt gelince ya da bağlantı başka nedenle kapanınca istek listeden çıkar. Ama en
        // çok `GECMIS_BEKLEME_MS` (A5, `gecmis_beklemesi`): daha eski istek yukarıda düştü, bağlantıyı açık tutmaz.
        if gecmis_bekliyor {
            return Ok(());
        }
        self.kapat(e, "yukarı sürüm denemesi");
        Ok(())
    }

    /// Yanıtı beklenen geçmiş isteklerinin süresi (A5, C5): `GECMIS_BEKLEME_MS`'i dolan istek yanıtsız sayılır,
    /// listeden çıkar, sayfası (kaydın başka bekleyen isteği yoksa) `ic_hata` ile biter (yeniden istenebilir; geç
    /// gelen yanıt yok sayılır). Bağlantının sürümünden bağımsızdır; köprü her çağrının sonunda çağırır
    /// (`yukari_denemesi`). Yaş `gecmis_yasi`'dır: saat geri gidince istek hemen düşmez. Döner: süresi dolmamış
    /// istek kaldı mı.
    fn gecmis_beklemesi(&mut self, o: &Ortam, e: &mut Etkiler) -> bool {
        if self.gecmis_istekleri.is_empty() {
            return false;
        }
        let simdi = o.simdi_ms();
        let mut dolan = Vec::new();
        for (istek_id, (_, an, tekduze)) in self.gecmis_istekleri.iter_mut() {
            // Saat geri gittiyse duvar ölçüsü şimdiden yeniden başlar (tekdüze ölçü sürer): `gecmis_bekleme_ms`
            // kabuğun şimdiki saatinde kalır.
            if simdi < *an {
                *an = simdi;
            }
            if gecmis_yasi(simdi, *an, tekduze.elapsed()) >= GECMIS_BEKLEME_MS {
                dolan.push(istek_id.clone());
            }
        }
        for istek_id in dolan {
            let Some((kayit_id, ..)) = self.gecmis_istekleri.remove(&istek_id) else { continue };
            if self.gecmis_istekleri.values().any(|(k, ..)| *k == kayit_id) {
                continue;
            }
            if let Some(sayfa) = self.gecmis.get_mut(&kayit_id) {
                sayfa.yukleniyor = false;
                sayfa.hata = Some(AjandaRetNedeni::IcHata);
                e.degisim.gecmis.push(kayit_id);
            }
        }
        !self.gecmis_istekleri.is_empty()
    }

    /// `BaglantiDurumu.gecmis_bekleme_ms`: en eski bekleyen geçmiş isteğinin duvar saatindeki son anı.
    fn gecmis_bekleme_ani(&self) -> Option<i64> {
        self.gecmis_istekleri.values().map(|(_, an, _)| an.saturating_add(GECMIS_BEKLEME_MS)).min()
    }

    /// Ertelenen v3 değişikliği taşıyan satır sayısı ve bütünüyle ertelenmiş (yollanmayan) satır sayısı. İkincisi
    /// sırası tutulan v2 satırlarını (ör. bekleyen `sil`) da sayar (gönderilmemiş iş), birincisi saymaz (bulgu 4:
    /// `BaglantiYetenekleri.ertelenen` "v3 değişikliği taşıyan işlem sayısı"dır, `ertelenenleri_at`'ın sayısı).
    fn ertelenenler(&self) -> Result<(i64, i64), CekirdekHatasi> {
        let Some(olcu) = erteleme_olcusu(&self.depo)? else { return Ok((0, 0)) };
        let (mut ertelenen, mut tam) = (0, 0);
        let adaylar = erteleme_adaylari(&self.depo)?;
        for (s, hal) in adaylar.iter().zip(kuyruk_ertelemeleri(&adaylar, Some(olcu))) {
            if hal == SatirErtelemesi::Yok {
                continue;
            }
            if hal == SatirErtelemesi::Tam {
                tam += 1;
            }
            if islem_coz(&s.islem_json).is_some_and(|i| v3_degisikligi_var(&olcu.bol(&i))) {
                ertelenen += 1;
            }
        }
        Ok((ertelenen, tam))
    }

    /// Ertelenen v3 değişikliklerini atar, kayıtları serbest bırakır ("Serbest bırakma"; köprü
    /// `ertelenenleri_at`). `kayit_id`: yalnız o kayıt; `None`: bütün kayıtlar. Erteleme yokken (`liste_birlesimi`'li
    /// v3 ya da bilinmeyen servis, yerel kip) hiçbir şey yapmaz; liste ertelemesinde atılan liste alanlarıdır. Tek işlemde, kaydın her ertelenmiş satırı için
    /// (`kuyruk_ertelemeleri` `Tam`/`Kismen`):
    /// - yalnız v3 alanı değiştiren satır bütünüyle ret listesine geçer (aynı `islem_id`);
    /// - karma satır (`ekle` ya da `guncelle`) yerinde v2 kısmına döner (aynı `islem_id`, sıra, deneme, an), v3
    ///   kalanı yeni bir `islem_id`'yle ret listesine geçer;
    /// - v3 alanı taşımayan, yalnız sırası tutulan satır (ör. `sil`) yerinde kalır: artık bekletilmez, bu
    ///   serviste gider.
    ///
    /// Ret girdisi `ERTELENEN_ATILDI` nedeniyle (daha önce yollanmış satırdan atılan `ERTELENEN_ATILDI_YOLLANMIS`)
    /// yazılır (köprüde `neden` `teslim_edilemedi`, `RetGirdisi.ertelenen_atildi`, `v3_degisikligi`); gövdesi
    /// öteki retlerdeki gibi düzeltme formunun halidir (`istenen_govde`; form v3 alanı taşımaz). Yollanmış ve onaylanmış satırlara dokunulmaz. Görünen kopya yeniden hesaplanır:
    /// atılan v3 değeri gider, kayıt PC'deki (ya da kuyruğun önceki) haliyle görünür. Döner: ret listesine geçen
    /// v3 değişikliği sayısı (önceki `BaglantiYetenekleri.ertelenen`'in atılan kısmı). Canlıysa kuyruk hemen ilerler.
    pub(crate) fn ertelenenleri_at(&mut self, o: &Ortam, e: &mut Etkiler, kayit_id: Option<&str>) -> Result<i32, CekirdekHatasi> {
        if kayit_id.is_some_and(|k| !opak_id_mi(k)) {
            return Err(CekirdekHatasi::GecersizGirdi { alan: "kayit_id".into(), neden: "geçersiz kimlik".into() });
        }
        let Some(olcu) = erteleme_olcusu(&self.depo)? else { return Ok(0) };
        let adaylar = match kayit_id {
            Some(k) => self.depo.kuyruk_kaydin(k)?,
            None => erteleme_adaylari(&self.depo)?,
        };
        let haller = kuyruk_ertelemeleri(&adaylar, Some(olcu));
        // (satır, işlemi, bölümü, v3 kalanının ret kimliği). Yalnız v3 değişikliği olanlar: sırası tutulan v2
        // satırı yerinde kalır (önündeki v3 değişikliği gidince hali kendiliğinden `Yok` olur).
        let mut atilacak = Vec::new();
        for (s, hal) in adaylar.into_iter().zip(haller) {
            if hal == SatirErtelemesi::Yok {
                continue;
            }
            let Some(islem) = islem_coz(&s.islem_json) else { continue };
            let bolum = olcu.bol(&islem);
            if !v3_degisikligi_var(&bolum) {
                continue;
            }
            let kalan_id = match bolum.gidecek {
                Some(_) => Some(Motor::yeni_kimlik(o, "i_")?),
                None => None,
            };
            atilacak.push((s, islem, bolum, kalan_id));
        }
        if atilacak.is_empty() {
            return Ok(0);
        }
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let ts_ms = o.simdi_ms();
        let kayitlar: BTreeSet<String> = atilacak.iter().map(|(s, ..)| s.kayit_id.clone()).collect();
        let degisen = self.depo.yazma(|d| {
            // Gövdeler kuyruk değişmeden hesaplanır: her biri satırın önceki haline göre.
            let mut retler = Vec::new();
            let temeller = liste_temeli::oku(d)?;
            for (s, islem, bolum, kalan_id) in &atilacak {
                let (islem_id, ret_islemi) = match (&bolum.kalan, kalan_id) {
                    (Some(kalan), Some(id)) => (id.clone(), kalan),
                    _ => (s.islem_id.clone(), islem),
                };
                let govde_json = istenen_govde(d, &b, &s.kayit_id, s.sira, Some(ret_islemi))?
                    .map(|g| g.alanlari_yaz(Yazici::yeni()).bitir().to_string());
                // Daha önce yollanmış satır (v3'te, sonucu gelmedi): servis uygulamış olabilir (A4).
                let neden = if s.deneme > 0 { ERTELENEN_ATILDI_YOLLANMIS } else { ERTELENEN_ATILDI };
                // Atma anındaki taban (C1): kaydın bu satırdan önceki halinin v3 alanları. Satırın temeli eskimişse
                // (G1) listeler değişikliğin yapıldığı hal değildir: liste tabanı yakalanmış tabandır
                // (`eskimis_liste_tabani`, G2); yakalanmadıysa taban bilinmez, girdi tabansızdır (L6).
                let mut taban = Some(iyimser_hal(d, &b, &s.kayit_id, Some(s.sira - 1))?.0.map(|k| k.v3).unwrap_or_default());
                if let AjandaIslem::Guncelle { degisiklik, .. } = ret_islemi
                    && liste_tasir(&degisiklik.v3)
                    && temeli_eskimis(d, s, islem)?
                {
                    taban = match (taban, temeller.get(&s.islem_id)) {
                        (Some(mut t), Some(y)) => {
                            eskimis_liste_tabani(&mut t, y, &degisiklik.v3);
                            Some(t)
                        }
                        _ => None,
                    };
                }
                let r = RetSatiri {
                    islem_id,
                    kayit_id: s.kayit_id.clone(),
                    islem_json: String::new(),
                    neden: neden.to_string(),
                    ts_ms,
                    govde_json,
                    sira: s.sira,
                };
                retler.push((r, ret_islemi, taban));
            }
            for (s, _, bolum, _) in &atilacak {
                match &bolum.gidecek {
                    Some(gidecek) => d.kuyruk_islemini_yaz(s.sira, &gidecek.json().to_string())?,
                    None => d.kuyruk_sil(s.sira)?,
                }
            }
            // Atılan satırın yakalanmış tabanı ret satırına geçti (yerinde kalan kısım listeye dokunmaz).
            if atilacak.iter().any(|(s, ..)| temeller.contains_key(&s.islem_id)) {
                let mut t = temeller;
                for (s, ..) in &atilacak {
                    t.remove(&s.islem_id);
                }
                liste_temeli::yaz(d, t)?;
            }
            // Atma sonrası hal (L7): kuyruk değiştikten sonra, kayıt başına bir kez.
            let mut sonrasi = BTreeMap::new();
            for kayit_id in &kayitlar {
                sonrasi.insert(kayit_id.as_str(), iyimser_hal(d, &b, kayit_id, None)?.0.map(|k| k.v3).unwrap_or_default());
            }
            for (mut r, ret_islemi, taban) in retler {
                r.islem_json = atilan_json(ret_islemi, taban.as_ref(), &sonrasi[r.kayit_id.as_str()]);
                d.ret_ekle(&r)?;
            }
            let mut degisen = Vec::new();
            for kayit_id in &kayitlar {
                if gorunen_yenile(d, &b, kayit_id)? {
                    degisen.push(kayit_id.clone());
                }
            }
            Ok(degisen)
        })?;
        self.surum.atlama = None;
        e.degisim.ret_listesi = true;
        e.degisim.baglanti = true;
        self.gorunenler_degisti(o, e, &degisen);
        // Kayıt işareti (`KayitGorunumu.ertelenen`, `bekleyen`) görünen satır değişmese de değişti.
        for kayit_id in &kayitlar {
            e.kayit_degisti(kayit_id);
        }
        // Atma kalıcıdır: ilerlemenin hatası çağrıyı başarısız yapmaz (A6; `islem.rs` kuralı: hata dönseydi kabuk
        // yeniden dener, ikinci çağrı atılacak bulmaz). Kuyruk sonraki olayda (sonuç, işlem, bağlantı) ilerler.
        let _ = self.kuyruk_ilerlet(o, e);
        Ok(i32::try_from(atilacak.len()).unwrap_or(i32::MAX))
    }

    /// Atılmış ertelenen v3 değişikliğini yeniden uygular (köprü `ertelenen_geri_al`,
    /// `ertelenen_geri_al_denetimli` ve `ertelenen_geri_al_onayli`; "Serbest bırakma"). Yalnız `ertelenen_atildi_mi`
    /// girdisi (servisin reddettiği işlemin yolu düzeltme formudur: `GecersizGirdi`). Kayıt görünen kopyada yoksa
    /// `KayitYok`, mezar taşıysa `GecersizDurum` (önce geri yükle; `islem.rs` kuralı); girdi kalır. İşlemin
    /// `kayit_id`'si ret satırınınkiyle aynı olmalı (C6; değilse `GecersizDurum`).
    ///
    /// Atıldıktan sonra değişmiş alanı sessizce ezmez (C1, `geri_alma_plani`): değişiklik kaydın şimdiki haline
    /// (bağlı kipte görünen kopya: PC'nin bilinen hali ve kuyruktaki gönderilmemiş değişiklikler; yerel kipte
    /// yerel gerçek) uygulanır ve ret satırındaki atma iziyle (`ATMA_TABANI`, `ATMA_SONRASI`) karşılaştırılır.
    /// Çakışmada yalnız `onay` (`onay_anahtari`, önceki sonucun `onay`'ı) şimdiki çakışmayı kapsıyorsa (L2,
    /// `onay_kapsar`) çakışan alanlara değişikliğin değeri yazılır; kapsamıyorsa hiçbir şey değişmez, sonuç şimdiki
    /// çakışmayı ve yeni anahtarı taşır (`onay` verilmişse `onay_eskidi`). Bozuk anahtar `GecersizGirdi{alan:"onay"}`.
    /// Birleşen hal liste kuralını bozuyorsa (L3) `engeller` dolar, hiçbir şey değişmez (onay da çözmez). Çakışmalı
    /// sonuçta `birlesen` ve `cikan_*` onayın yapacağı yazımı anlatır. Bağlı kipte PC'nin v3 hali bilinmiyorsa
    /// (`v3_hali_bilinmiyor`) ya da bağlantı canlı değilse karşılaştırma güvenilir değildir: `GecersizDurum`, girdi
    /// kalır. Yalnız değişecek alanlar yazılır; hiçbiri değişmiyorsa (değişiklik zaten duruyor) girdi yalnızca silinir.
    /// - bağlı kipte tek işlemde girdi silinir, değişiklik yeni bir `islem_id`'yle (eski kimlik servisin
    ///   önbelleğinden dönüp uygulanmadan geçebilirdi) şimdiki anla kuyruğun sonuna girer, görünen kopya yeniden
    ///   hesaplanır;
    /// - yerel kipte (koparmadan sonra) yerel yazarla uygulanır, sonra girdi silinir. Yerel yazar kendi işlemini
    ///   açar (`yerel.rs`; iç içe işlem yok), iki adım tek işlem değildir (C2): arada çökme ya da silme hatası
    ///   olursa değişiklik yazılmış, girdi kalmıştır. Yeniden denemek güvenlidir: değişiklik artık duruyor, plan
    ///   hiçbir alanı değiştirmez, yalnız girdi silinir (aynı değer yeniden yazılmaz, geçmiş satırı eklenmez);
    ///   arada alan yeniden değiştiyse çakışma olarak bildirilir.
    ///
    /// Liste kapısı (`liste_kapisi`, bağlı kipte liste alanı yazacak planda) engellerden ve çakışma önizlemesinden
    /// sonra, yazımdan önce denetlenir: kullanıcı önce çakışmayı ve `onay`'ı görür; çakışmasız ya da onaylı yazımda
    /// kapı kapalıysa `GecersizDurum`, hiçbir şey yazılmaz, girdi kalır.
    ///
    /// Yeniden kuyruğa giriş hep yeni `islem_id`'yledir (ret listesinin girdisi eski kimliği taşır): servis kendi
    /// cihazının o kimlikli işlemini önbellekten (`ok`) döndürüp uygulamadan geçebilirdi.
    ///
    /// Gözlemciye (uygulandıysa) `ret_listesi`, `baglanti`, kaydın `kayitlar`'ı.
    pub(crate) fn ertelenen_geri_al(
        &mut self,
        o: &Ortam,
        e: &mut Etkiler,
        islem_id: &str,
        onay: &str,
    ) -> Result<ErtelenenGeriAlma, CekirdekHatasi> {
        if !opak_id_mi(islem_id) {
            return Err(CekirdekHatasi::GecersizGirdi { alan: "islem_id".into(), neden: "geçersiz kimlik".into() });
        }
        let onay = onay_coz(onay)?;
        let Some(r) = self.depo.ret_girdisi(islem_id)? else { return Ok(ErtelenenGeriAlma::default()) };
        if !ertelenen_atildi_mi(&r.neden) {
            return Err(CekirdekHatasi::GecersizGirdi {
                alan: "islem_id".into(),
                neden: "atılmış ertelenen değişiklik değil".into(),
            });
        }
        let okunamiyor = || CekirdekHatasi::GecersizDurum { mesaj: "atılan değişiklik okunamıyor".into() };
        let (islem, taban, sonrasi) = atilan_coz(&r.islem_json).ok_or_else(okunamiyor)?;
        // Atılan hep yalnız v3 alanı değiştiren `guncelle`'dir (`ertelenenleri_at`).
        let AjandaIslem::Guncelle { kayit_id, degisiklik, .. } = &islem else { return Err(okunamiyor()) };
        if *kayit_id != r.kayit_id {
            return Err(CekirdekHatasi::GecersizDurum { mesaj: "girdi tutarsız: işlemin kaydı satırınkinden farklı".into() });
        }
        let kayit = self
            .depo
            .gorunen_kayit(&r.kayit_id)?
            .ok_or_else(|| CekirdekHatasi::KayitYok { kayit_id: r.kayit_id.clone() })?
            .kayit;
        if kayit.silindi {
            return Err(CekirdekHatasi::GecersizDurum { mesaj: "kayıt silinmiş; önce geri yükle".into() });
        }
        let yerel = self.yerel_mi()?;
        if !yerel && self.v3_hali_bilinmiyor()? {
            return Err(CekirdekHatasi::GecersizDurum {
                mesaj: "PC'nin v3 hali bilinmiyor (servis eski ya da v3 eşitlemesi bitmedi): servis güncellenip eşitlenince yeniden dene"
                    .into(),
            });
        }
        // Bağlantı yokken telefonun bildiği hal eskimiş olabilir ve değişiklik bağlanana dek kuyrukta bekler: o
        // arada PC'de değişen alanı görmeden ezebilirdi. Canlıyken görünen kopya PC'nin şimdiki halidir ve
        // değişiklik hemen gider.
        if !yerel && !self.canli_mi() {
            return Err(CekirdekHatasi::GecersizDurum {
                mesaj: "bağlantı canlı değil: geri alma PC'nin şimdiki haline göre yapılır; bağlanınca yeniden dene".into(),
            });
        }
        let cevirici = o.cevirici();
        let b = self.iyimser_baglam(o, &cevirici)?;
        let iz = AtmaIzi { taban, sonrasi, ulasmis: r.neden == ERTELENEN_ATILDI_YOLLANMIS };
        // Çakışmada da plan onayın yapacağı yazımdır (çakışan alanlarda değişikliğin değeri).
        let plan = geri_alma_plani(&kayit, &degisiklik.v3, &iz, &b)?;
        let mut sonuc = ErtelenenGeriAlma {
            bulundu: true,
            uygulandi: false,
            degisen: Vec::new(),
            cakisan: alan_adlari(&plan.cakisan),
            birlesen: alan_adlari(&plan.birlesen),
            engeller: plan.engeller.iter().map(|s| s.to_string()).collect(),
            onay: String::new(),
            onay_eskidi: false,
            cikan_ekler: cikanlar(&kayit.v3.ekler, &plan.yeni.ekler),
            cikan_baglantilar: cikanlar(&kayit.v3.baglantilar, &plan.yeni.baglantilar),
        };
        if !plan.engeller.is_empty() {
            return Ok(sonuc);
        }
        if !plan.cakisan.is_empty() && !onay.as_ref().is_some_and(|k| onay_kapsar(k, &kayit.v3, &plan.cakisan)) {
            sonuc.onay = onay_anahtari(&kayit.v3, &plan.cakisan);
            sonuc.onay_eskidi = onay.is_some();
            return Ok(sonuc);
        }
        // Liste kapısı engellerden ve çakışma önizlemesinden sonra, yazımdan önce: kullanıcı önce neyin değişeceğini
        // ve çakışmayı görür, onaylayınca (ya da çakışmasız yazımda) kapı kapalıysa yine hiçbir şey yazılmaz.
        if !yerel && liste_tasir(&plan.degisiklik) {
            self.liste_kapisi()?;
        }
        let gidecek = (!plan.degisen.is_empty()).then(|| AjandaIslem::Guncelle {
            kayit_id: r.kayit_id.clone(),
            temel_revizyon: kayit.revizyon,
            degisiklik: AjandaDegisiklik { v3: plan.degisiklik.clone(), ..Default::default() },
        });
        if yerel {
            if let Some(g) = gidecek {
                self.yerel_yaz(o, e, g)?;
            }
            self.depo.ret_sil(islem_id)?;
        } else {
            let yeni_id = match gidecek {
                Some(_) => Some(Motor::yeni_kimlik(o, "i_")?),
                None => None,
            };
            let degisti = self.depo.yazma(|d| {
                d.ret_sil(islem_id)?;
                if let (Some(g), Some(id)) = (&gidecek, &yeni_id) {
                    d.kuyruga_ekle(id, &r.kayit_id, &g.json().to_string(), b.simdi_ms)?;
                }
                gorunen_yenile(d, &b, &r.kayit_id)
            })?;
            if degisti {
                self.gorunenler_degisti(o, e, std::slice::from_ref(&r.kayit_id));
            }
            // Kayıt işareti (`ertelenen`) görünen satır değişmese de değişti.
            e.kayit_degisti(&r.kayit_id);
            // Girdi kalıcı olarak çıktı: ilerlemenin hatası çağrıyı başarısız yapmaz (`ertelenenleri_at` gibi).
            let _ = self.kuyruk_ilerlet(o, e);
        }
        e.degisim.ret_listesi = true;
        e.degisim.baglanti = true;
        sonuc.uygulandi = true;
        sonuc.degisen = alan_adlari(&plan.degisen);
        Ok(sonuc)
    }

    /// Bağlı kipte telefonun PC'deki v3 alanlarını bilmediği hal (C1): bilinen servis v2 (erteleme var; v2 kopyası
    /// v3 alanı taşımaz) ya da sunucu kopyası henüz v3 bağlantıyla dolmadı (`KOPYA_SURUMU`; üst sürümlü ilk
    /// bağlantının tam telafisi bitmedi). Bu halde geri almanın karşılaştırması yapılamaz: değişiklik kuyrukta
    /// beklerken PC'de değişen alanı görmeden ezebilirdi.
    fn v3_hali_bilinmiyor(&self) -> Result<bool, CekirdekHatasi> {
        Ok(erteleme_surumu(&self.depo)?.is_some() || !self.kopya_surumu()?.v3_mu())
    }

    /// Liste değişikliğinin kapısı (L1 dilim 4): bağlı kipte telefonun liste alanı (`ekler`, `baglantilar`) taşıyan
    /// `guncelle`'si yalnız servis `liste_birlesimi`'ni sunarken (`welcome.yetenekler` kesişiminde) gider; değilse
    /// servis listeyi yerine koyar (eski davranış), telefonun görmediği eşzamanlı ekleme düşerdi. Kapalıyken açık
    /// nedenle `GecersizDurum`; değişiklik kuyruğa girmez, ertelenmez. Bağlantı canlı değilken (yetenek bilinmez)
    /// de kapalıdır. Yerel kipte çağrılmaz (tek yazar, kısıt yok). Köprüden liste değişikliği getiren her yol
    /// (bugün `ertelenen_geri_al`) kuyruğa koymadan önce çağırır. Yetenekli serviste kuyruğa önceden girmiş liste
    /// değişikliğini gönderim anı tutar ("Liste ertelemesi").
    pub(crate) fn liste_kapisi(&self) -> Result<(), CekirdekHatasi> {
        if self.canli_mi() && self.kanal_yetenegi(AJANDA_LISTE_YETENEGI) {
            return Ok(());
        }
        Err(CekirdekHatasi::GecersizDurum {
            mesaj: format!(
                "liste düzenlemesi kapalı: servis liste birleşimini ({AJANDA_LISTE_YETENEGI}) sunmuyor; servis güncellenince yeniden dene"
            ),
        })
    }

    /// Arayüzün bağlantıya göre neyi açacağı (`kopru::tipler::BaglantiYetenekleri`). `Bagli`: bağlı kipte
    /// `welcome` geldi (telafi ya da canlı; sürüm ve yetenekler bu bağlantınındır). `BagliDegil`'de v3
    /// alanlarının gidip gitmeyeceği bilinen servis sürümündendir (bilinmiyorsa gider sayılır).
    pub(crate) fn baglanti_yetenekleri(&self) -> Result<BaglantiYetenekleri, CekirdekHatasi> {
        let ertelenen = i32::try_from(self.ertelenenler()?.0).unwrap_or(i32::MAX);
        if self.yerel_mi()? {
            return Ok(BaglantiYetenekleri {
                kip: BaglantiKipi::Yerel,
                surum: None,
                v3_alanlari: true,
                yetenekler: Vec::new(),
                ertelenen,
            });
        }
        if matches!(self.tur(), Tur::Telafi | Tur::Canli) {
            let s = self.surum.baglanti;
            return Ok(BaglantiYetenekleri {
                kip: BaglantiKipi::Bagli,
                surum: Some(i32::try_from(s.no()).unwrap_or(i32::MAX)),
                v3_alanlari: s.v3_mu(),
                yetenekler: self.surum.yetenekler.clone(),
                ertelenen,
            });
        }
        Ok(BaglantiYetenekleri {
            kip: BaglantiKipi::BagliDegil,
            surum: None,
            v3_alanlari: erteleme_surumu(&self.depo)?.is_none(),
            yetenekler: Vec::new(),
            ertelenen,
        })
    }

    pub(crate) fn canli_mi(&self) -> bool {
        self.tur() == Tur::Canli
    }

    fn gecmis_geldi(
        &mut self,
        e: &mut Etkiler,
        istek_id: &str,
        kayit_id: &str,
        girdiler: Vec<AjandaGecmisGirdisi>,
        devami: bool,
        code: Option<AjandaRetNedeni>,
    ) {
        // Bilinmeyen ya da başka kayda ait yanıt yok sayılır.
        if self.gecmis_istekleri.get(istek_id).is_none_or(|(k, ..)| k != kayit_id) {
            return;
        }
        self.gecmis_istekleri.remove(istek_id);
        let sayfa = self.gecmis.entry(kayit_id.to_string()).or_insert_with(|| GecmisSayfasi {
            kayit_id: kayit_id.to_string(),
            satirlar: Vec::new(),
            devami: false,
            yukleniyor: false,
            hata: None,
        });
        sayfa.satirlar.extend(girdiler.into_iter().map(gecmis_satiri));
        sayfa.satirlar.sort_by_key(|s| std::cmp::Reverse(s.rev));
        sayfa.satirlar.dedup_by_key(|s| s.rev);
        sayfa.devami = devami && code.is_none();
        sayfa.yukleniyor = false;
        sayfa.hata = code;
        e.degisim.gecmis.push(kayit_id.to_string());
    }
}

#[cfg(test)]
mod testler {
    use super::*;
    use crate::model::alan::{AJANDA_YETENEKLERI, yetenekler_oku};

    #[test]
    fn istemci_yetenekleri_liste_birlesimi_ek_yedegi_ek_yuklemeyle_gelir() {
        // Ek yükleme/indirme (`ek_*`) yazılmadan `ek_yedegi` istenmez; eklenince bu test güncellenir.
        assert_eq!(ISTEMCI_YETENEKLERI, ["bildirim_yolu", "liste_birlesimi"]);
        assert!(!ISTEMCI_YETENEKLERI.contains(&"ek_yedegi"));
        assert!(ISTEMCI_YETENEKLERI.iter().all(|y| AJANDA_YETENEKLERI.contains(y)), "adlar sözleşmede");
        assert!(AJANDA_YETENEKLERI.contains(&"ek_yedegi"), "ad sözleşmede");
        let l = serde_json::json!(ISTEMCI_YETENEKLERI);
        assert!(yetenekler_oku(&l, "").is_ok(), "liste kablo biçiminde");
    }

    /// `kuyruk_ertelemeleri`: v2'de yalnız v3 `guncelle` bütünüyle ertelenir; arkasındaki alan işlemi gider,
    /// `sil` ve ardındakiler tutulur; yollanmış karma satır bölünmez ve kaydı tutar; başka kayıt etkilenmez.
    /// Bir kaydın satırlarıyla hesaplanan hal bütün kuyrukla hesaplananla aynıdır (`sorgu.rs` buna dayanır).
    #[test]
    fn kuyruk_ertelemeleri_kayit_basina_sirayla() {
        use crate::model::{AjandaDegisiklik, Alan, V3Degisikligi};
        use SatirErtelemesi::{Kismen, Tam, Yok};
        let v3 = || V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() };
        let gun = |k: &str, baslik: Option<&str>, v3: V3Degisikligi| AjandaIslem::Guncelle {
            kayit_id: k.into(),
            temel_revizyon: 1,
            degisiklik: AjandaDegisiklik { baslik: baslik.map(Into::into), v3, ..Default::default() },
        };
        let satir = |sira: i64, islem: AjandaIslem, deneme: u32| KuyrukSatiri {
            sira,
            islem_id: format!("i_{sira}"),
            kayit_id: islem.kayit_id().to_string(),
            islem_json: islem.json().to_string(),
            deneme,
            yollandi: false,
            olusturma_ms: 0,
            bekledigi_rev: None,
        };
        let kuyruk = vec![
            satir(1, gun("a", None, v3()), 0),
            satir(2, gun("a", Some("A2"), V3Degisikligi::default()), 0),
            satir(3, gun("b", Some("B2"), v3()), 0),
            satir(4, AjandaIslem::Sil { kayit_id: "a".into() }, 0),
            satir(5, gun("a", Some("A3"), V3Degisikligi::default()), 0),
            satir(6, gun("c", Some("C2"), v3()), 1),
            satir(7, gun("c", Some("C3"), V3Degisikligi::default()), 0),
            satir(8, AjandaIslem::Sil { kayit_id: "b".into() }, 0),
        ];
        let v2 = Some(Olcu::Surum(Surum::V2));
        let haller = kuyruk_ertelemeleri(&kuyruk, v2);
        assert_eq!(haller, [Tam, Yok, Kismen, Tam, Tam, Tam, Tam, Yok]);
        assert_eq!(kuyruk_ertelemeleri(&kuyruk, Some(Olcu::Surum(Surum::V3))), [Yok; 8]);
        assert_eq!(kuyruk_ertelemeleri(&kuyruk, Some(Olcu::Liste)), [Yok; 8], "liste alanı yok");
        assert_eq!(kuyruk_ertelemeleri(&kuyruk, None), [Yok; 8]);
        for k in ["a", "b", "c"] {
            let (satirlar, beklenen): (Vec<KuyrukSatiri>, Vec<SatirErtelemesi>) =
                kuyruk.iter().cloned().zip(haller.iter().copied()).filter(|(s, _)| s.kayit_id == k).unzip();
            assert_eq!(kuyruk_ertelemeleri(&satirlar, v2), beklenen, "{k}");
        }
    }

    /// Liste ertelemesi (`Olcu::Liste`: v3 servis, `liste_birlesimi` yok): yalnız liste alanı değiştiren `guncelle`
    /// bütünüyle, karma olan kısmen ertelenir; tekil v3 alanı ve listeli `ekle` gider; ertelenmiş satırın arkasındaki
    /// `sil` tutulur (R2), alan işlemi öne geçer. Bölme: liste dışı kısım (tekil v3 alanı dahil) gider, liste kalanı
    /// aynı tabanla. Ölçünün seçimi.
    #[test]
    fn kuyruk_ertelemeleri_liste_olcusu() {
        use crate::model::{AjandaBaglanti, GirdiYolu, KayitGovdesi, KayitTuru};
        use SatirErtelemesi::{Kismen, Tam, Yok};
        let baglanti = || vec![AjandaBaglanti { url: "https://ornek.example/a".into(), baslik: None }];
        let liste = || V3Degisikligi { baglantilar: Alan::Deger(baglanti()), ..Default::default() };
        let simge = || V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() };
        let gun = |k: &str, baslik: Option<&str>, v3: V3Degisikligi| AjandaIslem::Guncelle {
            kayit_id: k.into(),
            temel_revizyon: 4,
            degisiklik: AjandaDegisiklik { baslik: baslik.map(Into::into), v3, ..Default::default() },
        };
        let satir = |sira: i64, islem: AjandaIslem| KuyrukSatiri {
            sira,
            islem_id: format!("i_{sira}"),
            kayit_id: islem.kayit_id().to_string(),
            islem_json: islem.json().to_string(),
            deneme: 0,
            yollandi: false,
            olusturma_ms: 0,
            bekledigi_rev: None,
        };
        let ekle = AjandaIslem::Ekle {
            kayit_id: "c".into(),
            govde: KayitGovdesi {
                tur: KayitTuru::Gorev,
                baslik: "C".into(),
                aciklama: None,
                zaman: None,
                hatirlatmalar: vec![],
                tekrar: None,
            },
            v3: V3Alanlari { baglantilar: baglanti(), ..Default::default() },
            girdi_yolu: GirdiYolu::Elle,
        };
        let kuyruk = vec![
            satir(1, gun("a", None, liste())),
            satir(2, gun("a", Some("A2"), V3Degisikligi::default())),
            satir(3, AjandaIslem::Sil { kayit_id: "a".into() }),
            satir(4, gun("b", Some("B2"), V3Degisikligi { ekler: Alan::Kaldir, ..Default::default() })),
            satir(5, gun("b", None, simge())),
            satir(6, ekle),
        ];
        assert_eq!(kuyruk_ertelemeleri(&kuyruk, Some(Olcu::Liste)), [Tam, Yok, Tam, Kismen, Yok, Yok]);

        let karma = gun("b", Some("B2"), V3Degisikligi { ekler: Alan::Kaldir, ..simge() });
        let b = Olcu::Liste.bol(&karma);
        assert_eq!(b.gidecek, Some(gun("b", Some("B2"), simge())));
        assert_eq!(b.kalan, Some(gun("b", None, V3Degisikligi { ekler: Alan::Kaldir, ..Default::default() })));
        let yalniz = gun("a", None, liste());
        let b = Olcu::Liste.bol(&yalniz);
        assert_eq!(b, SurumBolumu { gidecek: None, kalan: Some(yalniz) });
        let duz = gun("a", Some("A3"), simge());
        let b = Olcu::Liste.bol(&duz);
        assert_eq!(b, SurumBolumu { gidecek: Some(duz), kalan: None });

        assert_eq!(Olcu::sec(Surum::V3, true), None);
        assert_eq!(Olcu::sec(Surum::V3, false), Some(Olcu::Liste));
        assert_eq!(Olcu::sec(Surum::V2, true), Some(Olcu::Surum(Surum::V2)));
        assert_eq!(Olcu::sec(Surum::V2, false), Some(Olcu::Surum(Surum::V2)));
    }

    /// Atlama önbelleği (bulgu 3) önekin izi değişince atılır: önekte satır silinmesi ya da yerinde yazım; önekin
    /// arkasına eklenen satır izi değiştirmez.
    #[test]
    fn atlama_onbellegi_onek_degisince_atilir() {
        let mut m = Motor::ac(":memory:").unwrap();
        for i in 1..=3 {
            m.depo.kuyruga_ekle(&format!("i_{i}"), "k_a", &format!("islem-{i}"), 0).unwrap();
        }
        let kur = |m: &mut Motor| {
            let a = Atlama { son: 2, iz: m.depo.kuyruk_onek_izi(2).unwrap() };
            m.surum.atlama = Some(a);
            a
        };
        let a = kur(&mut m);
        assert_eq!(a.iz, (2, 0, 14));
        m.depo.kuyruga_ekle("i_4", "k_a", "islem-4", 0).unwrap();
        m.depo.kuyruk_deneme_yaz(3, 2).unwrap();
        assert_eq!(m.gecerli_atlama().unwrap(), Some(a), "önekin arkası izi değiştirmez");
        m.depo.kuyruk_islemini_yaz(1, "islem-1-uzun").unwrap();
        assert_eq!(m.gecerli_atlama().unwrap(), None, "yerinde yazım");
        assert!(m.surum.atlama.is_none());
        kur(&mut m);
        m.depo.kuyruk_sil(2).unwrap();
        assert_eq!(m.gecerli_atlama().unwrap(), None, "silme");
        kur(&mut m);
        m.depo.kuyruk_deneme_yaz(1, 1).unwrap();
        assert_eq!(m.gecerli_atlama().unwrap(), None, "deneme");
    }

    /// C1, L6: geri almanın liste planı servisin birleşimidir (atıldıktan sonra eklenen öğe düşmez, çıkarma
    /// değişikliği yener, değer çakışmasında değişiklik kazanır); atıldıktan sonra değişmiş öğeye dokunmak çakışmadır.
    /// Tabansız girdide değişikliğin listesi yazılır; şimdiki listeden düşen, değişen ya da ona yeni giren her öğe
    /// çakışmadır.
    #[test]
    fn liste_plani_servis_birlesimi_ve_cakisma() {
        use crate::model::AjandaBaglanti;
        fn l(x: &[&str]) -> Vec<AjandaBaglanti> {
            x.iter()
                .map(|s| {
                    let (u, b) = s.split_once(':').unwrap_or((s, ""));
                    AjandaBaglanti { url: format!("https://ornek.example/{u}"), baslik: (!b.is_empty()).then(|| b.to_string()) }
                })
                .collect()
        }
        let p = |t: Option<&[&str]>, d: &[&str], c: &[&str]| {
            let t = t.map(l);
            liste_plani(t.as_deref(), &l(d), &l(c)).unwrap()
        };
        // Fotoğraf senaryosu: taban boş, değişiklik A ekler, PC'de B eklendi.
        assert_eq!(p(Some(&[]), &["a"], &["b"]), (l(&["b", "a"]), false));
        // Değişiklik zaten duruyor.
        assert_eq!(p(Some(&[]), &["a"], &["a", "b"]), (l(&["a", "b"]), false));
        // Değişmemiş öğenin kaldırılması ve değiştirilmesi.
        assert_eq!(p(Some(&["x", "y"]), &["y:2"], &["x", "y", "b"]), (l(&["y:2", "b"]), false));
        // Atıldıktan sonra değişmiş öğeyi kaldırmak: çıkarma kazanır, çakışma; B kalır.
        assert_eq!(p(Some(&["x"]), &[], &["x:2", "b"]), (l(&["b"]), true));
        // İki taraf da değiştirdi: değişiklik kazanır, çakışma.
        assert_eq!(p(Some(&["x"]), &["x:3"], &["x:2"]), (l(&["x:3"]), true));
        // Aynı anahtar atıldıktan sonra başka içerikle eklendi.
        assert_eq!(p(Some(&[]), &["a"], &["a:2"]), (l(&["a"]), true));
        // Değişikliğin dokunmadığı öğe sonradan çıkarıldı: çıkmış kalır; değiştirdiği çıkarıldı: çıkarma kazanır.
        assert_eq!(p(Some(&["x"]), &["x", "a"], &[]), (l(&["a"]), false));
        assert_eq!(p(Some(&["x"]), &["x:2"], &[]), (l(&[]), false));
        // Tabansız (eski ya da tabanı yakalanamamış) girdi: değişikliğin listesi; şimdiki listeden düşen ya da değişen
        // öğe çakışmadır, şimdikide olmayıp gelen öğe de (değişiklik eklemiş de olabilir, PC çıkarmış da: G2).
        assert_eq!(p(None, &["y"], &["x", "y"]), (l(&["y"]), true));
        assert_eq!(p(None, &["y", "a"], &["y"]), (l(&["y", "a"]), true));
        assert_eq!(p(None, &["y"], &["y"]), (l(&["y"]), false));
        // Sınır: birleşim sınırı aşarsa kural.
        let cok: Vec<String> = (0..11).map(|i| format!("u{i}")).collect();
        let cok: Vec<&str> = cok.iter().map(String::as_str).collect();
        assert_eq!(liste_plani(Some(&[]), &l(&cok[..6]), &l(&cok[6..])), Err(ListeKurali::BaglantiSiniri));
        assert_eq!(liste_plani(None, &l(&cok), &[]), Err(ListeKurali::BaglantiSiniri));
    }

    /// G2: liste tabanı yakalanamamış girdide (atma tabanı yok, atma sonrası var) tekil alan atma sonrasıyla denetlenir.
    /// Atma sonrası simge "is"; PC sonra simgeyi siler; geri alma "ev" yazacak: çakışmadır (boş hal taban sayılsaydı
    /// kaçardı, PC'nin silmesi sessizce ezilirdi). Şimdiki atma sonrasına eşitse çakışma yok. Eski girdi (L6, ikisi de
    /// yok) eskisi gibi: boş şimdiki değişmemiş sayılır. (Liste alanları `liste_plani`'nın işidir, burada yok.)
    #[test]
    fn tabansiz_girdide_tekil_alan_atma_sonrasiyla_denetlenir() {
        use crate::kural::SabitOfsetCevirici;
        use crate::model::{Alan, V3Degisikligi};
        let kayit = |simge: Option<&str>| {
            let mut v = serde_json::json!({
                "kayit_id": "k_a", "revizyon": 7, "tur": "gorev", "baslik": "A", "hatirlatmalar": [], "ornekler": [],
                "durum": "acik", "taslak": false, "silindi": false, "elle_alanlar": [],
                "kaynak": {"yol": "elle", "tur_kokeni": "insan", "device_id": "cihaz1"},
                "olusturma_ms": 1_795_000_000_000_i64, "guncelleme_ms": 1_795_000_000_000_i64
            });
            if let Some(s) = simge {
                v["simge"] = s.into();
            }
            AjandaKaydi::oku(&v, "").unwrap()
        };
        let cevirici = SabitOfsetCevirici::yeni([("Europe/Istanbul", 180)]);
        let b = IyimserBaglam { device_id: "cihaz1".into(), simdi_ms: 1_795_000_100_000, cihaz_dilimi: "Europe/Istanbul".into(), cevirici: &cevirici };
        let istenen = V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() };
        let iz = AtmaIzi { taban: None, sonrasi: Some(V3Alanlari { simge: Some("is".into()), ..Default::default() }), ulasmis: false };
        let p = geri_alma_plani(&kayit(None), &istenen, &iz, &b).unwrap();
        assert_eq!((p.degisen.clone(), p.cakisan.clone()), (vec![AjandaAlani::Simge], vec![AjandaAlani::Simge]), "{p:?}");
        let p = geri_alma_plani(&kayit(Some("is")), &istenen, &iz, &b).unwrap();
        assert!(p.degisen == [AjandaAlani::Simge] && p.cakisan.is_empty(), "{p:?}");
        let p = geri_alma_plani(&kayit(None), &istenen, &AtmaIzi::default(), &b).unwrap();
        assert!(p.cakisan.is_empty(), "{p:?}");
    }

    /// Ret satırındaki kural (`RET_KURALI`) işlem okuyucusunu bozmaz: `atilan_coz` atlar, `ret_kurali_coz` okur.
    #[test]
    fn ret_kurali_satir_metninde_durur() {
        let islem = AjandaIslem::Sil { kayit_id: "k_a".into() };
        let j = kuralli_json(&islem.json().to_string(), "ek_siniri");
        assert_eq!(ret_kurali_coz(&j).as_deref(), Some("ek_siniri"));
        assert_eq!(atilan_coz(&j), Some((islem.clone(), None, None)));
        assert_eq!(ret_kurali_coz(&islem.json().to_string()), None);
        assert_eq!(ret_kurali_coz(&kuralli_json(&islem.json().to_string(), "Bozuk")), None, "desene uymayan yok sayılır");
        assert_eq!(kuralli_json("bozuk", "ek_siniri"), "bozuk");
    }

    /// C5: geçmiş isteğinin yaşı duvar ölçüsünün (geri gidiş sıfır) ve tekdüze ölçünün büyüğüdür.
    #[test]
    fn gecmis_yasi_saat_geri_gidince_tekduzeyle_sayar() {
        use std::time::Duration;
        assert_eq!(gecmis_yasi(1_000, 400, Duration::from_millis(5)), 600);
        assert_eq!(gecmis_yasi(400, 1_000, Duration::from_millis(5)), 5, "saat geri gitti: tekdüze ölçü");
        assert_eq!(gecmis_yasi(400, 1_000, Duration::from_secs(61)), 61_000, "tekdüze ölçü yine düşürür");
        assert_eq!(gecmis_yasi(i64::MIN, i64::MAX, Duration::MAX), i64::MAX);
    }

    /// C1: ret satırındaki taban işlemle birlikte okunur; tabansız metin (öteki retler) `islem_coz` gibi.
    #[test]
    fn atilan_metni_tabaniyla_okunur() {
        use crate::model::{AjandaDegisiklik, Alan, V3Alanlari, V3Degisikligi};
        let islem = AjandaIslem::Guncelle {
            kayit_id: "k_a".into(),
            temel_revizyon: 1,
            degisiklik: AjandaDegisiklik { v3: V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() }, ..Default::default() },
        };
        let taban = V3Alanlari { simge: Some("is".into()), ..Default::default() };
        let sonrasi = V3Alanlari { simge: Some("okul".into()), ..Default::default() };
        let j = atilan_json(&islem, Some(&taban), &sonrasi);
        assert!(j.contains(ATMA_TABANI) && j.contains(ATMA_SONRASI));
        // Taban bilinmiyorsa (G2: yakalanamayan liste tabanı) anahtar yazılmaz: girdi tabansızdır.
        let tabansiz = atilan_json(&islem, None, &sonrasi);
        assert!(!tabansiz.contains(ATMA_TABANI) && tabansiz.contains(ATMA_SONRASI));
        assert_eq!(atilan_coz(&tabansiz), Some((islem.clone(), None, Some(sonrasi.clone()))));
        assert!(islem_coz(&j).is_none(), "işlem okuyucusu katıdır: taban yalnız `atilan_coz` ile");
        assert_eq!(atilan_coz(&j), Some((islem.clone(), Some(taban), Some(sonrasi.clone()))));
        assert_eq!(atilan_coz(&islem.json().to_string()), Some((islem.clone(), None, None)));
        let bozuk = j.replace("\"is\"", "7");
        assert_eq!(atilan_coz(&bozuk), Some((islem, None, Some(sonrasi))), "okunamayan taban yok sayılır");
    }

    /// L2: onay anahtarı onay alanlarını ve değerlerini taşır; `bolge_konumu` çakışmasında `bolge` de girer.
    /// Küme büyürse ya da değer değişirse kapsamaz, küçülürse kapsar; bozuk anahtar `GecersizGirdi`.
    #[test]
    fn onay_anahtari_kumeyi_ve_degerleri_kapsar() {
        use crate::model::AjandaBolgeKonumu;
        let konum = AjandaBolgeKonumu { enlem_e6: 1, boylam_e6: 2, yaricap_m: 150 };
        let hal = V3Alanlari { simge: Some("is".into()), bolge: Some("İş".into()), bolge_konumu: None, ..Default::default() };
        let a = onay_anahtari(&hal, &[AjandaAlani::BolgeKonumu]);
        let o = onay_coz(&a).unwrap().unwrap();
        assert_eq!(o.0, [AjandaAlani::Bolge, AjandaAlani::BolgeKonumu]);
        assert!(onay_kapsar(&o, &hal, &[AjandaAlani::BolgeKonumu]));
        assert!(!onay_kapsar(&o, &V3Alanlari { bolge: Some("Okul".into()), ..hal.clone() }, &[AjandaAlani::BolgeKonumu]));
        assert!(!onay_kapsar(&o, &V3Alanlari { bolge_konumu: Some(konum), ..hal.clone() }, &[AjandaAlani::BolgeKonumu]));
        assert!(!onay_kapsar(&o, &hal, &[AjandaAlani::Simge, AjandaAlani::BolgeKonumu]), "küme büyüdü");
        assert!(onay_kapsar(&o, &hal, &[]), "çakışma kalmadı");
        assert_eq!(onay_anahtari(&hal, &[]), "");
        assert_eq!(onay_coz("").unwrap(), None);
        for bozuk in ["{", "[]", r#"{"alanlar":["baslik"],"hal":{}}"#, r#"{"alanlar":[],"hal":{"x":1}}"#, r#"{"alanlar":[]}"#] {
            assert!(matches!(onay_coz(bozuk), Err(CekirdekHatasi::GecersizGirdi { .. })), "{bozuk}");
        }
    }

    #[test]
    fn v3_anahtarlari_alan_kumesiyle_ayni() {
        use crate::model::AjandaAlani;
        let adlar: Vec<String> = AjandaAlani::HEPSI[AjandaAlani::V2_ADEDI..].iter().map(|a| format!("\"{}\"", a.ad())).collect();
        assert_eq!(adlar, V3_ANAHTARLARI);
    }

    #[test]
    fn kume_yonu_cercevenin_v_si() {
        assert_eq!(kume_yonu(r#"{"v":4,"type":"esitlendi","rev":1}"#), SurumUyusmazligi::UygulamaEski);
        assert_eq!(kume_yonu(r#"{"v":1,"type":"esitlendi","rev":1}"#), SurumUyusmazligi::ServisEski);
        assert_eq!(kume_yonu(r#"{"v":2,"type":"esitlendi","rev":1}"#), SurumUyusmazligi::Bilinmiyor);
        assert_eq!(kume_yonu("{bozuk"), SurumUyusmazligi::Bilinmiyor);
    }
}
