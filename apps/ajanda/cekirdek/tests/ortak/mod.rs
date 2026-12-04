//! Uçtan uca testlerin ortak düzeneği (R4): Kotlin'in yerine geçen sahte kabuklar (kimlik, saat, alarm,
//! taşıma, gözlemci) ve `/ajanda` kanalını konuşan bir sahte PC servisi. Yalnız köprünün açık yüzeyi
//! (`Cekirdek`) kullanılır: Kotlin'in gördüğünün aynısı. Kişisel veri yoktur.
//!
//! Sahte PC servisin (`apps/phone/server/src/gateway-ajanda.ts`, `ajanda.ts`) davranışını kuralların
//! kendisiyle (`kural::birlesim`, `kural::ornek`, `kural::telafi`, `kural::liste`) yeniden kurar: tek sayaçtan revizyon,
//! `(device_id, islem_id)` tekrarsızlığı (geçici ret yazılmaz), telafi kararı, sayfa sayfa telafi, canlı
//! `kayit`. Gelen her çerçeveyi bağlantının sürümüyle `ajanda_yukari_coz_surum` ile denetler: uygulama
//! geçersiz çerçeve yollarsa test düşer.
//!
//! Sürüm uyumu (`gateway-ajanda.ts`): servisin bir sürüm kümesi vardır (`SahtePc.surumler`, varsayılan
//! `[2, 3]`). Bağlantının sürümü ilk çözülen `hello`/`pair_request`'in `v`'siyle sabitlenir; kümede olmayan
//! (ya da sabitlenmiş bağlantıda başka) `v` `{v: kümenin en büyüğü, type:"error", code:"protokol_uyumsuz"}`
//! ve kapanış 1002 alır (`cercevesiz_ret`: yalnız 1002). Giden her çerçeve `ajanda_asagi_surume` ile
//! bağlantının sürümüne uyarlanır ve denetlenir. `surumler: vec![2]` bugün canlıdaki v2 servisin davranışıdır.

#![allow(dead_code)]

use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};

use ajanda_cekirdek::kopru::kabuklar::{AlarmKabugu, Gozlemci, KimlikKabugu, Tasima, ZamanKabugu};
use ajanda_cekirdek::kopru::tipler::{Degisim, KacirilanBildirimi, KurulacakAlarm};
use ajanda_cekirdek::kural::birlesim::ajanda_degisikligi_uygula;
use ajanda_cekirdek::kural::liste::{AJANDA_LISTE_YETENEGI, ListeKurali, ListeOgesi, ajanda_liste_birlesimi};
use ajanda_cekirdek::kural::ornek::{OrnekDurumuSonucu, ajanda_ornek_durumu_uygula};
use ajanda_cekirdek::kural::telafi::{TelafiGirdisi, ajanda_telafi_tam_mi};
use ajanda_cekirdek::kural::{AnCevirici, SabitOfsetCevirici};
use ajanda_cekirdek::model::kanonik::{base64_coz, base64_yaz};
use ajanda_cekirdek::model::{
    AjandaAlani, AjandaAsagi, AjandaBaglanti, AjandaEki, AjandaEslestirmeQr, AjandaGecmisGirdisi, AjandaIslem,
    AjandaKanalHatasi, AjandaKaydi, AjandaKaynagi, AjandaParca, AjandaRetNedeni, AjandaYazar, AjandaYukari, AjandaZamani,
    Alan, AlanDegisikligi, Hatirlatma, ImzaRolu, KayitDurumu, KayitGovdesi, KayitTuru, KaynakYolu, Surum, TurKokeni,
    V3Alanlari, V3Degisikligi, YazarKimligi, YerelAn,
    ajanda_asagi_surume, ajanda_kimlik_imza_metni, ajanda_yetenek_kesisimi, ajanda_yukari_coz_surum,
};
use ajanda_cekirdek::{Cekirdek, KabukHatasi};

/// 2026-11-25 14:30 Europe/Istanbul (UTC+3) = 11:30 UTC.
pub const SIMDI: i64 = 1_795_606_200_000;
pub const DK: i64 = 60_000;
pub const SAAT: i64 = 60 * DK;
pub const GUN: i64 = 24 * SAAT;
pub const IST: &str = "Europe/Istanbul";

/// Bugünün (25 Kasım) yerel `HH:MM`'inin anı.
pub fn bugun(saat: i64, dk: i64) -> i64 {
    SIMDI - (14 * SAAT + 30 * DK) + saat * SAAT + dk * DK
}

// ---------------------------------------------------------------------------------------------
// Sahte kabuklar
// ---------------------------------------------------------------------------------------------

/// İmza = verinin tersi; doğrulama = imza verinin tersi mi; rastgele = süreçler arası artan sayaç
/// (aynı `Arc` yeniden açılışta da verilir: kimlikler çakışmasın).
#[derive(Default)]
pub struct SahteKimlik {
    sayac: AtomicU64,
    pub silinen_anahtar: AtomicU64,
    /// Sonraki bu kadar `imzala` geçici hata versin (Keystore'un geçici hatası gibi).
    pub imza_hatasi: AtomicU64,
    /// Sonraki bu kadar `rastgele` hata versin.
    pub rastgele_hatasi: AtomicU64,
    /// `rastgele_hatasi` doluyken önce bu kadar çağrı hatasız geçsin (işlemin ortasında hata).
    pub rastgele_atla: AtomicU64,
}

/// Sayaç sıfır değilse bir azaltır ve `true` döner.
fn hata_sirasi(sayac: &AtomicU64) -> bool {
    let mut n = sayac.load(Ordering::SeqCst);
    while n > 0 {
        match sayac.compare_exchange(n, n - 1, Ordering::SeqCst, Ordering::SeqCst) {
            Ok(_) => return true,
            Err(simdiki) => n = simdiki,
        }
    }
    false
}

impl KimlikKabugu for SahteKimlik {
    fn acik_anahtar(&self) -> Result<Vec<u8>, KabukHatasi> {
        Ok(vec![4; 65])
    }
    fn imzala(&self, mut veri: Vec<u8>) -> Result<Vec<u8>, KabukHatasi> {
        if hata_sirasi(&self.imza_hatasi) {
            return Err(KabukHatasi::Basarisiz { mesaj: "keystore geçici hata".into() });
        }
        veri.reverse();
        Ok(veri)
    }
    fn dogrula(&self, _acik: Vec<u8>, mut veri: Vec<u8>, imza: Vec<u8>) -> Result<bool, KabukHatasi> {
        veri.reverse();
        Ok(veri == imza)
    }
    fn rastgele(&self, uzunluk: u32) -> Result<Vec<u8>, KabukHatasi> {
        if self.rastgele_hatasi.load(Ordering::SeqCst) > 0 && !hata_sirasi(&self.rastgele_atla) && hata_sirasi(&self.rastgele_hatasi) {
            return Err(KabukHatasi::Basarisiz { mesaj: "rastgele üretilemedi".into() });
        }
        let n = self.sayac.fetch_add(1, Ordering::SeqCst) + 1;
        Ok((0..uzunluk as usize).map(|i| n.to_be_bytes()[i % 8] ^ (i as u8)).collect())
    }
    fn anahtari_sil(&self) -> Result<(), KabukHatasi> {
        self.silinen_anahtar.fetch_add(1, Ordering::SeqCst);
        Ok(())
    }
}

pub struct SahteZaman {
    pub simdi: AtomicI64,
    cevirici: SabitOfsetCevirici,
}

impl SahteZaman {
    pub fn yeni(simdi_ms: i64) -> Self {
        SahteZaman { simdi: AtomicI64::new(simdi_ms), cevirici: cevirici() }
    }
    pub fn ayarla(&self, ms: i64) {
        self.simdi.store(ms, Ordering::SeqCst);
    }
    pub fn ilerlet(&self, ms: i64) {
        self.simdi.fetch_add(ms, Ordering::SeqCst);
    }
}

pub fn cevirici() -> SabitOfsetCevirici {
    SabitOfsetCevirici::yeni([("UTC", 0), ("Etc/GMT-3", 180), (IST, 180)])
}

impl ZamanKabugu for SahteZaman {
    fn simdi_ms(&self) -> i64 {
        self.simdi.load(Ordering::SeqCst)
    }
    fn cihaz_dilimi(&self) -> String {
        IST.into()
    }
    fn yerelden_ana(&self, tarih: String, saat: String, saat_dilimi: String) -> Result<i64, KabukHatasi> {
        self.cevirici.ana_cevir(&tarih, &saat, &saat_dilimi).map_err(|e| KabukHatasi::Basarisiz { mesaj: e.mesaj })
    }
    fn andan_yerele(&self, an_ms: i64, saat_dilimi: String) -> Result<YerelAn, KabukHatasi> {
        self.cevirici.yerele_cevir(an_ms, &saat_dilimi).map_err(|e| KabukHatasi::Basarisiz { mesaj: e.mesaj })
    }
}

/// Android AlarmManager'ın yerine: kurulu alarmlar (`alarm_no` -> alarm), çağrı kayıtları.
#[derive(Default)]
pub struct SahteAlarm {
    pub kurulu: Mutex<BTreeMap<i64, KurulacakAlarm>>,
    pub kur_sayisi: AtomicU64,
    pub iptal_edilen: Mutex<Vec<i64>>,
    pub kacirilan: Mutex<Vec<KacirilanBildirimi>>,
    /// Kaçırılan özeti gösterilemesin (bildirim izni yok gibi).
    pub kacirilan_basarisiz: AtomicBool,
}

impl SahteAlarm {
    /// Kurulu alarmların `(kayit_id, tetik_ms)`'leri.
    pub fn kurulular(&self) -> Vec<(String, i64)> {
        let mut l: Vec<(String, i64)> = self.kurulu.lock().unwrap().values().map(|a| (a.kayit_id.clone(), a.tetik_ms)).collect();
        l.sort();
        l
    }
    pub fn kurulu_nolar(&self) -> Vec<i64> {
        self.kurulu.lock().unwrap().keys().copied().collect()
    }
}

impl AlarmKabugu for SahteAlarm {
    fn kur(&self, alarm: KurulacakAlarm) -> Result<(), KabukHatasi> {
        self.kur_sayisi.fetch_add(1, Ordering::SeqCst);
        self.kurulu.lock().unwrap().insert(alarm.alarm_no, alarm);
        Ok(())
    }
    fn iptal(&self, alarm_no: i64) -> Result<(), KabukHatasi> {
        self.kurulu.lock().unwrap().remove(&alarm_no);
        self.iptal_edilen.lock().unwrap().push(alarm_no);
        Ok(())
    }
    fn kacirilanlari_goster(&self, bildirim: KacirilanBildirimi) -> Result<(), KabukHatasi> {
        if self.kacirilan_basarisiz.load(Ordering::SeqCst) {
            return Err(KabukHatasi::Basarisiz { mesaj: "bildirim izni yok".into() });
        }
        self.kacirilan.lock().unwrap().push(bildirim);
        Ok(())
    }
}

#[derive(Default)]
pub struct SahteTasima {
    pub giden: Mutex<Vec<String>>,
    pub kapatildi: Mutex<Option<String>>,
}

impl Tasima for SahteTasima {
    fn gonder(&self, metin: String) -> bool {
        self.giden.lock().unwrap().push(metin);
        true
    }
    fn kapat(&self, neden: String) {
        *self.kapatildi.lock().unwrap() = Some(neden);
    }
}

#[derive(Default)]
pub struct SahteGozlemci {
    pub gelen: Mutex<Vec<Degisim>>,
}

impl SahteGozlemci {
    pub fn al(&self) -> Vec<Degisim> {
        std::mem::take(&mut *self.gelen.lock().unwrap())
    }
}

impl Gozlemci for SahteGozlemci {
    fn degisti(&self, degisim: Degisim) {
        self.gelen.lock().unwrap().push(degisim);
    }
}

// ---------------------------------------------------------------------------------------------
// Kayıt yardımcıları
// ---------------------------------------------------------------------------------------------

pub fn an(tarih: &str, saat: &str) -> AjandaZamani {
    AjandaZamani::An { tarih: tarih.into(), saat: saat.into(), sure_dk: None, saat_dilimi: IST.into(), ifade: None }
}

pub fn govde(baslik: &str, zaman: Option<AjandaZamani>) -> KayitGovdesi {
    KayitGovdesi {
        tur: KayitTuru::Randevu,
        baslik: baslik.into(),
        aciklama: None,
        zaman,
        hatirlatmalar: vec![Hatirlatma::Once { dk: 60 }],
        tekrar: None,
    }
}

// ---------------------------------------------------------------------------------------------
// Sahte PC servisi
// ---------------------------------------------------------------------------------------------

/// PC'nin açık anahtarı (QR'da): sahte kimlikte imza doğrulaması anahtara bakmaz.
pub const PC_ANAHTARI: [u8; 4] = [9, 9, 9, 9];
pub const ESLESTIRME_KODU: &str = "ABC123";
pub const CIHAZ: &str = "c_telefon1";

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Sonuc {
    pub ok: bool,
    pub kayit_id: Option<String>,
    pub rev: Option<i64>,
    pub code: Option<AjandaRetNedeni>,
    /// v3 `korunan_alanlar` (yalnız `liste_korunani`'yla).
    pub korunan_alanlar: Option<Vec<AjandaAlani>>,
    /// v3 `kural` (yalnız `liste_reddi`'yle).
    pub kural: Option<String>,
}

impl Sonuc {
    fn ok(kayit_id: &str, rev: Option<i64>) -> Self {
        Sonuc { ok: true, kayit_id: Some(kayit_id.into()), rev, code: None, korunan_alanlar: None, kural: None }
    }
    fn ret(kayit_id: Option<&str>, code: AjandaRetNedeni) -> Self {
        Sonuc { ok: false, kayit_id: kayit_id.map(str::to_string), rev: None, code: Some(code), korunan_alanlar: None, kural: None }
    }
}

/// PC'nin bir bağlantı için tuttuğu. `HelloBekliyor` dışındakiler bağlantının sabitlenmiş sürümünü taşır.
pub enum PcAsama {
    HelloBekliyor,
    /// `pair_request` kabul edildi; `hello` aynı bağlantıda, aynı sürümle beklenir.
    Eslesti { surum: Surum },
    YanitBekliyor {
        hello_son_rev: i64,
        depo_id: Option<String>,
        iz: Option<(String, i64)>,
        client_nonce: String,
        server_nonce: String,
        surum: Surum,
    },
    Ajandada { son_rev: i64, surum: Surum },
}

impl PcAsama {
    /// Bağlantının sabitlenmiş sürümü.
    pub fn surum(&self) -> Option<Surum> {
        match self {
            PcAsama::HelloBekliyor => None,
            PcAsama::Eslesti { surum } | PcAsama::YanitBekliyor { surum, .. } | PcAsama::Ajandada { surum, .. } => Some(*surum),
        }
    }
}

pub struct PcCikti {
    pub cerceveler: Vec<String>,
    pub kapat: bool,
}

/// Servisin durumu. Alanlar testten değiştirilebilir (yedekten geri yükleme, hata enjeksiyonu).
#[derive(Clone)]
pub struct PcDurumu {
    pub depo_id: String,
    pub rev: i64,
    pub kayitlar: BTreeMap<String, AjandaKaydi>,
    /// Geçmiş: `rev` -> (kayit_id, ts): telafi izi.
    pub gecmis_izi: BTreeMap<i64, (String, i64)>,
    pub gecmis: BTreeMap<String, Vec<AjandaGecmisGirdisi>>,
    /// Tekrarsızlık: `islem_id` -> sonuç (geçici ret yazılmaz).
    pub sonuclar: HashMap<String, Sonuc>,
    /// Liste geçmişi (servisin `ajandaListeTabani`'nın dayandığı geçmiş satırlarının karşılığı): kayıt -> her
    /// yazımın listeleri, artan revizyonla. Testin doğrudan `kayitlar`'a koyduğu kaydın geçmişi yoktur.
    pub liste_gecmisi: BTreeMap<String, Vec<ListeAni>>,
}

/// Kaydın bir yazımdaki listeleri (`PcDurumu::liste_gecmisi`).
#[derive(Debug, Clone)]
pub struct ListeAni {
    pub rev: i64,
    /// Telefonun (`CIHAZ`) kendi `elle` yazımı: servis temelden sonraki bu satırları tabana işler.
    pub kendi: bool,
    pub baglantilar: Vec<AjandaBaglanti>,
    pub ekler: Vec<AjandaEki>,
}

impl PcDurumu {
    /// `temel` revizyondaki listeler, telefonun temelden sonraki kendi satırları işlenmiş (servisin
    /// `ajandaListeTabani`'nın sadeleşmiş karşılığı; servis temelde kaydın bir satırını ister, sahte PC temeldeki hali
    /// alır). `None`: taban kurulamadı (temel kaydın doğumundan önce ya da ileride; servis "yalnız ekle" yapar).
    /// Geçmişi hiç olmayan (testin doğrudan koyduğu) kayıtta güncel listeler: temel güncel sayılır (o testlerin eski
    /// davranışı, "yerine geç").
    pub fn liste_tabani(&self, k: &AjandaKaydi, temel: i64) -> Option<(Vec<AjandaBaglanti>, Vec<AjandaEki>)> {
        let Some(anlar) = self.liste_gecmisi.get(&k.kayit_id).filter(|l| !l.is_empty()) else {
            return Some((k.v3.baglantilar.clone(), k.v3.ekler.clone()));
        };
        // `temel`'deki hal: temelden eski ya da ona eşit son yazım (revizyonlar tek sayaçtandır). Temel kaydın
        // doğumundan önceyse ya da güncelden ilerideyse taban yoktur.
        if temel > k.revizyon {
            return None;
        }
        let i = anlar.iter().rposition(|a| a.rev <= temel)?;
        let mut baglantilar = anlar[i].baglantilar.clone();
        let mut ekler = anlar[i].ekler.clone();
        for w in anlar[i..].windows(2) {
            let (once, sonra) = (&w[0], &w[1]);
            if !sonra.kendi {
                continue;
            }
            if once.baglantilar != sonra.baglantilar {
                baglantilar = kendi_farki(&baglantilar, &once.baglantilar, &sonra.baglantilar);
            }
            if once.ekler != sonra.ekler {
                ekler = kendi_farki(&ekler, &once.ekler, &sonra.ekler);
            }
        }
        Some((baglantilar, ekler))
    }
}

/// Bir kendi satırının `once` -> `sonra` farkını tabana işler (protokol `kendiFarkiniIsle`): satırın çıkardığı
/// çıkar, eklediği eklenir, değerini değiştirdiği yenilenir; satırın `once`'sinde olup tabanda olmayan (başka yazarın
/// eklediği) tabana girmez. Sıra: satırın `sonra` sırası, ardından satırın hiç görmediği taban öğeleri.
fn kendi_farki<T: ListeOgesi>(taban: &[T], once: &[T], sonra: &[T]) -> Vec<T> {
    fn bul<'a, T: ListeOgesi>(l: &'a [T], k: &str) -> Option<&'a T> {
        l.iter().find(|x| x.anahtar() == k)
    }
    let mut sonuc = Vec::new();
    for y in sonra {
        let o = bul(once, y.anahtar());
        match bul(taban, y.anahtar()) {
            None => {
                if o.is_none() {
                    sonuc.push(y.clone());
                }
            }
            Some(x) => sonuc.push(if o != Some(y) { y.clone() } else { x.clone() }),
        }
    }
    for x in taban {
        if bul(sonra, x.anahtar()).is_none() && bul(once, x.anahtar()).is_none() {
            sonuc.push(x.clone());
        }
    }
    sonuc
}

/// Değişikliğin bir liste alanını tabana göre birleştirir (servis `listeleriBirlestir`; kural `kural::liste`).
/// Döner: çıkarma bastırıldı mı (taban yok, "yalnız ekle"). Alan yoksa dokunmaz.
fn liste_alani_birlestir<T: ListeOgesi>(alan: &mut Alan<Vec<T>>, taban: Option<&[T]>, guncel: &[T]) -> Result<bool, ListeKurali> {
    let gelen: Vec<T> = match alan {
        Alan::Yok => return Ok(false),
        Alan::Kaldir => Vec::new(),
        Alan::Deger(l) => l.clone(),
    };
    let b = ajanda_liste_birlesimi(taban, &gelen, guncel)?;
    *alan = if b.liste.is_empty() { Alan::Kaldir } else { Alan::Deger(b.liste) };
    Ok(!b.bastirilan.is_empty())
}

/// `guncelle`'nin liste alanlarını servis gibi birleştirir (`liste_birlesimi` sunulurken). Döner: çıkarması
/// bastırılan alanlar (`korunan_alanlar`), kanonik sırada; sınır aşılırsa bozulan kural.
fn listeleri_birlestir(
    v3: &mut V3Degisikligi,
    taban: Option<&(Vec<AjandaBaglanti>, Vec<AjandaEki>)>,
    guncel: &V3Alanlari,
) -> Result<Vec<AjandaAlani>, ListeKurali> {
    let mut korunan = Vec::new();
    if liste_alani_birlestir(&mut v3.baglantilar, taban.map(|t| &t.0[..]), &guncel.baglantilar)? {
        korunan.push(AjandaAlani::Baglantilar);
    }
    if liste_alani_birlestir(&mut v3.ekler, taban.map(|t| &t.1[..]), &guncel.ekler)? {
        korunan.push(AjandaAlani::Ekler);
    }
    Ok(korunan)
}

pub struct SahtePc {
    pub d: PcDurumu,
    pub zaman: Arc<SahteZaman>,
    pub cihaz_public_key: Option<String>,
    /// Gerçekten uygulanan (yan etkili ya da etkisiz) işlem kimlikleri, sırayla: çift uygulama denetimi.
    pub uygulanan: Vec<String>,
    // Hata enjeksiyonu
    /// Bu kayda işlem gelirse kaç kez daha `ic_hata` dönsün (`"*"`: her kayıt).
    pub ic_hata: HashMap<String, u32>,
    /// Bu kayıtlara gelen işlemin gövdesi "servisin şemasından geçmez": `gecersiz_islem`.
    pub gecersiz: HashSet<String>,
    /// `ekle` bu nedenle reddedilsin.
    pub ekle_reddi: Option<AjandaRetNedeni>,
    /// Sonraki bu kadar işlemi uygula ama yanıtlamadan bağlantıyı düşür.
    pub yanitsiz_kopar: u32,
    /// Sonraki bu kadar işlemi hiç işleme, yanıtlama (bağlantı açık kalır: telefon süreci yolda ölür).
    pub islem_yut: u32,
    /// Telafide bu kadar `kayit` yolladıktan sonra bağlantıyı düşür (bir kez).
    pub telafi_kes: Option<usize>,
    /// `islem_sonucu`'nu `kayit`'ten önce yolla.
    pub sonuc_once: bool,
    pub telafi_sayisi: u32,
    pub son_welcome_tam: Option<bool>,
    // Sürüm uyumu
    /// Servisin sürüm kümesi (artan). Yalnız 2 ve 3 çözülür; kümede olmayan sürüm hep reddedilir.
    pub surumler: Vec<i64>,
    /// Servisin sunduğu yetenekler (`welcome.yetenekler` kesişimi bununla). Varsayılan bugünkü servis:
    /// `liste_birlesimi`.
    pub sunulan_yetenekler: Vec<String>,
    /// Liste alanı taşıyan `guncelle` bu kuralla reddedilsin (`tutarsiz_kayit` + v3 `kural`): servisin liste
    /// birleşiminin sınır reddi.
    pub liste_reddi: Option<String>,
    /// Liste alanı taşıyan `guncelle` uygulanır ve sonucu taşıdığı liste alanlarını `korunan_alanlar`'da bildirir
    /// (servis tabanı kuramadı, "yalnız ekle"; sahte PC listeyi yine kendi birleşimiyle yazar, bayrak yalnız işareti
    /// zorlar). `liste_birlesimi` sunulurken sahte PC listeleri `temel_revizyon`'daki tabana göre birleştirir
    /// (`PcDurumu::liste_tabani`); taban kurulamazsa "yalnız ekle" ve `korunan_alanlar` kendiliğinden gelir.
    pub liste_korunani: bool,
    /// `protokol_uyumsuz` reddi çerçevesiz (yalnız kapanış 1002) olsun.
    pub cercevesiz_ret: bool,
    /// Bir sonraki kapanışın kodu (ret 1002 yazar; `Hat::kopar` tüketir).
    pub kapanis_kodu: Option<i32>,
    /// Gelen her `hello`/`pair_request`: (tür, `v`), reddedilenler dahil.
    pub acilislar: Vec<(&'static str, i64)>,
    /// Kabul edilen `hello`'ların `yetenekler`'i.
    pub hello_yetenekleri: Vec<Option<Vec<String>>>,
    /// `protokol_uyumsuz` ile reddedilen çerçeve sayısı.
    pub surum_retleri: u32,
}

impl SahtePc {
    pub fn yeni(depo_id: &str, zaman: Arc<SahteZaman>) -> Self {
        SahtePc {
            d: PcDurumu {
                depo_id: depo_id.into(),
                rev: 0,
                kayitlar: BTreeMap::new(),
                gecmis_izi: BTreeMap::new(),
                gecmis: BTreeMap::new(),
                sonuclar: HashMap::new(),
                liste_gecmisi: BTreeMap::new(),
            },
            zaman,
            cihaz_public_key: None,
            uygulanan: Vec::new(),
            ic_hata: HashMap::new(),
            gecersiz: HashSet::new(),
            ekle_reddi: None,
            yanitsiz_kopar: 0,
            islem_yut: 0,
            telafi_kes: None,
            sonuc_once: false,
            telafi_sayisi: 0,
            son_welcome_tam: None,
            surumler: ajanda_cekirdek::model::AJANDA_SURUMLERI.to_vec(),
            sunulan_yetenekler: vec!["liste_birlesimi".into()],
            liste_reddi: None,
            liste_korunani: false,
            cercevesiz_ret: false,
            kapanis_kodu: None,
            acilislar: vec![],
            hello_yetenekleri: vec![],
            surum_retleri: 0,
        }
    }

    /// Yalnız bu sürüm kümesini konuşan servis (`[2]`: bugünkü v2 servis; `[4]`: v2 ve v3'ü bırakmış bir
    /// gelecek servis).
    pub fn surum_kumesi(&mut self, kume: &[i64]) {
        self.surumler = kume.to_vec();
    }

    pub fn qr() -> AjandaEslestirmeQr {
        AjandaEslestirmeQr { host: "100.64.0.1".into(), port: 8787, kod: ESLESTIRME_KODU.into(), server_public_key: base64_yaz(&PC_ANAHTARI) }
    }

    fn simdi(&self) -> i64 {
        self.zaman.simdi_ms()
    }

    /// Servisin `cerceveYaz`'ı: bağlantının sürümüne uyarlar ve denetler (uyarlanamayan çerçeve sahte PC'nin
    /// hatasıdır).
    fn cerceve(m: AjandaAsagi, s: Surum) -> String {
        ajanda_asagi_surume(&m, s).unwrap_or_else(|h| panic!("sahte PC uyarlanamayan çerçeve yazdı: {h:?} {m:?}")).to_string()
    }

    /// Değişikliği tek sayaçtan revizyonla yazar; `kayit` çerçevesini döner.
    fn yaz(&mut self, mut k: AjandaKaydi, ts: i64, islem: ajanda_cekirdek::model::IslemTuru, yazar: AjandaYazar) -> AjandaKaydi {
        self.d.rev += 1;
        k.revizyon = self.d.rev;
        k.guncelleme_ms = ts;
        k.gecerli_mi().unwrap_or_else(|h| panic!("sahte PC bozuk kayıt yazdı: {} {}", h.yol, h.neden));
        self.d.liste_gecmisi.entry(k.kayit_id.clone()).or_default().push(ListeAni {
            rev: self.d.rev,
            kendi: yazar.yol == KaynakYolu::Elle && yazar.device_id.as_deref() == Some(CIHAZ),
            baglantilar: k.v3.baglantilar.clone(),
            ekler: k.v3.ekler.clone(),
        });
        self.d.gecmis_izi.insert(self.d.rev, (k.kayit_id.clone(), ts));
        self.d.gecmis.entry(k.kayit_id.clone()).or_default().insert(
            0,
            AjandaGecmisGirdisi {
                rev: self.d.rev,
                ts_ms: ts,
                islem,
                yazar,
                temel_revizyon: None,
                korunan_alanlar: None,
                ornek_tarihi: None,
                onceki: AjandaParca::default(),
                sonraki: AjandaParca { baslik: Some(k.baslik.clone()), ..Default::default() },
            },
        );
        self.d.kayitlar.insert(k.kayit_id.clone(), k.clone());
        k
    }

    fn arac_yazari() -> AjandaYazar {
        AjandaYazar { yol: KaynakYolu::SohbetAraci, tur_kokeni: TurKokeni::Insan, device_id: None, sohbet_id: Some("ana".into()), oturum_id: None }
    }

    /// Sohbet aracından (PC tarafında) yeni kayıt; `taslak`: sentetik turdan doğdu.
    pub fn disaridan_ekle(&mut self, kayit_id: &str, g: &KayitGovdesi, taslak: bool) -> AjandaKaydi {
        let ts = self.simdi();
        let k = AjandaKaydi {
            kayit_id: kayit_id.into(),
            revizyon: 1,
            tur: g.tur,
            baslik: g.baslik.clone(),
            aciklama: g.aciklama.clone(),
            zaman: g.zaman.clone(),
            hatirlatmalar: g.hatirlatmalar.clone(),
            tekrar: g.tekrar.clone(),
            ornekler: vec![],
            durum: KayitDurumu::Acik,
            taslak,
            silindi: false,
            elle_alanlar: vec![],
            kaynak: AjandaKaynagi {
                yol: KaynakYolu::SohbetAraci,
                tur_kokeni: if taslak { TurKokeni::Sentetik } else { TurKokeni::Insan },
                sohbet_id: Some("ana".into()),
                oturum_id: None,
                kaynak_msg_id: None,
                device_id: None,
                alinti: None,
                tekil_anahtar: None,
            },
            olusturma_ms: ts,
            guncelleme_ms: ts,
            v3: Default::default(),
        };
        self.yaz(k, ts, ajanda_cekirdek::model::IslemTuru::Ekle, Self::arac_yazari())
    }

    /// PC tarafında (araç ya da v3 istemci) v3 alanlarıyla yeni kayıt.
    pub fn disaridan_v3_ekle(&mut self, kayit_id: &str, g: &KayitGovdesi, v3: ajanda_cekirdek::model::V3Alanlari) -> AjandaKaydi {
        let ts = self.simdi();
        let mut k = AjandaKaydi { v3, ..self.disaridan_ekle(kayit_id, g, false) };
        // `disaridan_ekle`'nin yazdığı revizyonun yerine aynı revizyonla v3'lü hal.
        self.d.rev -= 1;
        k.revizyon = 1;
        self.d.gecmis.get_mut(kayit_id).unwrap().remove(0);
        self.d.liste_gecmisi.get_mut(kayit_id).unwrap().pop();
        self.yaz(k, ts, ajanda_cekirdek::model::IslemTuru::Ekle, Self::arac_yazari())
    }

    /// PC tarafında var olan kaydı değiştirir (araç ya da başka cihaz).
    pub fn disaridan_degistir(&mut self, kayit_id: &str, f: impl FnOnce(&mut AjandaKaydi)) -> AjandaKaydi {
        let mut k = self.d.kayitlar[kayit_id].clone();
        f(&mut k);
        let ts = self.simdi().max(k.guncelleme_ms);
        self.yaz(k, ts, ajanda_cekirdek::model::IslemTuru::Guncelle, Self::arac_yazari())
    }

    /// Servis `islemCalistir`'inin karşılığı.
    fn islem_calistir(&mut self, islem: &AjandaIslem) -> (Sonuc, Option<AjandaKaydi>) {
        use ajanda_cekirdek::model::IslemTuru as T;
        let simdi = self.simdi();
        let yazar_yolu = match islem {
            AjandaIslem::Ekle { girdi_yolu, .. } => girdi_yolu.yol(),
            _ => KaynakYolu::Elle,
        };
        // `bildirim` sentetiktir (servis: `tur_kokeni: yol === "bildirim" ? "sentetik" : "insan"`).
        let tur_kokeni = if yazar_yolu == KaynakYolu::Bildirim { TurKokeni::Sentetik } else { TurKokeni::Insan };
        let yazar = AjandaYazar { yol: yazar_yolu, tur_kokeni, device_id: Some(CIHAZ.into()), sohbet_id: None, oturum_id: None };
        let kimlik = YazarKimligi { yol: yazar_yolu, tur_kokeni };
        let kayit_id = islem.kayit_id().to_string();
        if let AjandaIslem::Ekle { govde: g, girdi_yolu, v3, .. } = islem {
            if matches!(girdi_yolu, ajanda_cekirdek::model::GirdiYolu::Bildirim) {
                // Servis kapısı (`gateway-ajanda.ts` `islemAl`): yeteneği sunmayan servis kalıcı `gecersiz_islem`.
                if !self.sunulan_yetenekler.iter().any(|y| y == "bildirim_yolu") {
                    return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::GecersizIslem), None);
                }
            }
            if self.d.kayitlar.contains_key(&kayit_id) {
                return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::KimlikCakisiyor), None);
            }
            if let Some(n) = self.ekle_reddi {
                return (Sonuc::ret(Some(&kayit_id), n), None);
            }
            if matches!(girdi_yolu, ajanda_cekirdek::model::GirdiYolu::Bildirim) {
                // Eş kuralı (servis `ajandaKur` `ekle`): aynı tekil anahtarlı her kayıt, her halde, engeller.
                let anahtar = ajanda_cekirdek::kural::tekil::ajanda_bildirim_tekil_anahtari(g.tur, &g.baslik, g.zaman.as_ref());
                if self.d.kayitlar.values().any(|k| k.kaynak.tekil_anahtar.as_deref() == Some(anahtar.as_str())) {
                    let mut s = Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::TutarsizKayit);
                    s.kural = Some("bildirim_esi".into());
                    return (s, None);
                }
            }
            let mut elle = vec![AjandaAlani::Tur, AjandaAlani::Baslik];
            if g.aciklama.is_some() {
                elle.push(AjandaAlani::Aciklama);
            }
            if g.zaman.is_some() {
                elle.push(AjandaAlani::Zaman);
            }
            elle.push(AjandaAlani::Hatirlatmalar);
            if g.tekrar.is_some() {
                elle.push(AjandaAlani::Tekrar);
            }
            for (var, a) in [
                (v3.simge.is_some(), AjandaAlani::Simge),
                (v3.bolge.is_some(), AjandaAlani::Bolge),
                (v3.bolge_konumu.is_some(), AjandaAlani::BolgeKonumu),
                (v3.varis.is_some(), AjandaAlani::Varis),
                (!v3.baglantilar.is_empty(), AjandaAlani::Baglantilar),
                (!v3.ekler.is_empty(), AjandaAlani::Ekler),
            ] {
                if var {
                    elle.push(a);
                }
            }
            let k = AjandaKaydi {
                kayit_id: kayit_id.clone(),
                revizyon: 1,
                tur: g.tur,
                baslik: g.baslik.clone(),
                aciklama: g.aciklama.clone(),
                zaman: g.zaman.clone(),
                hatirlatmalar: g.hatirlatmalar.clone(),
                tekrar: g.tekrar.clone(),
                ornekler: vec![],
                durum: KayitDurumu::Acik,
                taslak: false,
                silindi: false,
                elle_alanlar: elle,
                kaynak: AjandaKaynagi {
                    yol: girdi_yolu.yol(),
                    tur_kokeni: TurKokeni::Insan,
                    sohbet_id: None,
                    oturum_id: None,
                    kaynak_msg_id: None,
                    device_id: Some(CIHAZ.into()),
                    alinti: None,
                    tekil_anahtar: None,
                },
                olusturma_ms: simdi,
                guncelleme_ms: simdi,
                v3: v3.clone(),
            };
            // Bildirim yolu (servis `ajandaKur` `ekle`): sentetik köken, alan izi yok, tekil anahtar.
            let k = if matches!(girdi_yolu, ajanda_cekirdek::model::GirdiYolu::Bildirim) {
                let anahtar = ajanda_cekirdek::kural::tekil::ajanda_bildirim_tekil_anahtari(g.tur, &g.baslik, g.zaman.as_ref());
                let kaynak = AjandaKaynagi { tur_kokeni: TurKokeni::Sentetik, tekil_anahtar: Some(anahtar), ..k.kaynak };
                AjandaKaydi { elle_alanlar: vec![], kaynak, ..k }
            } else {
                k
            };
            let k = self.yaz(k, simdi, T::Ekle, yazar);
            return (Sonuc::ok(&kayit_id, Some(k.revizyon)), Some(k));
        }
        let Some(k) = self.d.kayitlar.get(&kayit_id).cloned() else {
            return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::KayitBulunamadi), None);
        };
        // Taban kurulamadığı için çıkarması bastırılan liste alanları (`korunan_alanlar`).
        let mut korunan: Vec<AjandaAlani> = Vec::new();
        let yeni: Option<AjandaKaydi> = match islem {
            AjandaIslem::Sil { .. } => (!k.silindi).then(|| AjandaKaydi { silindi: true, ..k.clone() }),
            AjandaIslem::GeriYukle { .. } => k.silindi.then(|| AjandaKaydi { silindi: false, ..k.clone() }),
            _ if k.silindi => return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::KayitSilinmis), None),
            AjandaIslem::Guncelle { degisiklik, temel_revizyon, .. } => {
                // Servis `liste_birlesimi`'ni sunuyorsa liste alanları `temel_revizyon`'daki tabana göre birleşir
                // (`kural::liste`, TS vektörleriyle sınanmış); sunmuyorsa yerine geçer (eski servis).
                let mut degisiklik = degisiklik.clone();
                if self.sunulan_yetenekler.iter().any(|y| y == AJANDA_LISTE_YETENEGI) {
                    let taban = self.d.liste_tabani(&k, *temel_revizyon);
                    match listeleri_birlestir(&mut degisiklik.v3, taban.as_ref(), &k.v3) {
                        Ok(l) => korunan = l,
                        Err(kural) => {
                            let sonuc = Sonuc { kural: Some(kural.ad().into()), ..Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::TutarsizKayit) };
                            return (sonuc, None);
                        }
                    }
                }
                let b = ajanda_degisikligi_uygula(&k, &AlanDegisikligi::from(degisiklik), kimlik);
                (!b.uygulanan.is_empty()).then_some(b.kayit)
            }
            AjandaIslem::Durum { durum, ornek_tarihi: None, .. } => {
                let b = ajanda_degisikligi_uygula(&k, &AlanDegisikligi { durum: Some(*durum), ..Default::default() }, kimlik);
                (!b.uygulanan.is_empty()).then_some(b.kayit)
            }
            AjandaIslem::Durum { durum, ornek_tarihi: Some(t), .. } => {
                let dilim = match &k.zaman {
                    Some(AjandaZamani::An { saat_dilimi, .. }) | Some(AjandaZamani::Gun { saat_dilimi, .. }) => saat_dilimi.clone(),
                    _ => IST.into(),
                };
                let gun = cevirici().yerele_cevir(simdi, &dilim).unwrap().tarih;
                match ajanda_ornek_durumu_uygula(&k, t, *durum, &gun) {
                    OrnekDurumuSonucu::Gecersiz => return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::OrnekGecersiz), None),
                    OrnekDurumuSonucu::Tamam { degisti: false, .. } => None,
                    OrnekDurumuSonucu::Tamam { ornekler, .. } => Some(AjandaKaydi { ornekler, ..k.clone() }),
                }
            }
            AjandaIslem::Onayla { .. } => k.taslak.then(|| AjandaKaydi { taslak: false, ..k.clone() }),
            AjandaIslem::Ekle { .. } => unreachable!(),
        };
        let korunan_alanlar = (!korunan.is_empty()).then_some(korunan);
        let Some(yeni) = yeni else { return (Sonuc { korunan_alanlar, ..Sonuc::ok(&kayit_id, None) }, None) };
        if yeni.gecerli_mi().is_err() {
            return (Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::TutarsizKayit), None);
        }
        let ts = simdi.max(k.guncelleme_ms);
        let tur = islem.tur();
        let y = self.yaz(yeni, ts, tur, yazar);
        (Sonuc { korunan_alanlar, ..Sonuc::ok(&kayit_id, Some(y.revizyon)) }, Some(y))
    }

    fn sonuc_cercevesi(islem_id: &str, s: &Sonuc, surum: Surum) -> String {
        Self::cerceve(
            AjandaAsagi::IslemSonucu {
                islem_id: islem_id.into(),
                ok: s.ok,
                kayit_id: s.kayit_id.clone(),
                rev: s.rev,
                korunan_alanlar: s.korunan_alanlar.clone(),
                code: s.code,
                kural: s.kural.clone(),
            },
            surum,
        )
    }

    fn kayit_yolla(b: &mut PcAsama, k: &AjandaKaydi, cikti: &mut Vec<String>) {
        if let PcAsama::Ajandada { son_rev, surum } = b
            && k.revizyon > *son_rev
        {
            cikti.push(Self::cerceve(AjandaAsagi::Kayit { kayit: k.clone() }, *surum));
            *son_rev = k.revizyon;
        }
    }

    /// Canlı yayın: bağlı telefona gidecek `kayit` (gateway `kayitYazildi`).
    pub fn yayin(b: &mut PcAsama, k: &AjandaKaydi) -> Vec<String> {
        let mut c = Vec::new();
        Self::kayit_yolla(b, k, &mut c);
        c
    }

    /// Ret çerçevesi bağlantının sürümüyle (`retSurumu`: sabitlenmiş sürüm; bu çerçeve sabitledi).
    fn hata(code: AjandaKanalHatasi, surum: Surum) -> PcCikti {
        PcCikti { cerceveler: vec![Self::cerceve(AjandaAsagi::Error { code, detail: None }, surum)], kapat: true }
    }

    /// `protokol_uyumsuz`: `v`'si servisin en yüksek sürümü, kapanış 1002 (`cercevesiz_ret`: yalnız 1002).
    fn surum_reddi(&mut self) -> PcCikti {
        self.surum_retleri += 1;
        self.kapanis_kodu = Some(1002);
        if self.cercevesiz_ret {
            return PcCikti { cerceveler: vec![], kapat: true };
        }
        let v = *self.surumler.iter().max().expect("servisin sürüm kümesi boş değil");
        let ret = serde_json::json!({"v": v, "type": "error", "code": "protokol_uyumsuz"});
        PcCikti { cerceveler: vec![ret.to_string()], kapat: true }
    }

    /// Telefondan gelen bir çerçeve.
    pub fn isle(&mut self, b: &mut PcAsama, ham: &str) -> PcCikti {
        // Önce sürüm (`ajandaYukariCoz(ham, g.surum)`): sabitlenmişse yalnız o, değilse servisin kümesi.
        let deger: serde_json::Value = serde_json::from_str(ham).unwrap_or_else(|_| panic!("uygulama JSON olmayan çerçeve yolladı: {ham}"));
        let v = deger["v"].as_i64().unwrap_or_else(|| panic!("uygulama sayı olmayan v yolladı: {ham}"));
        let tur = match deger["type"].as_str() {
            Some("hello") => Some("hello"),
            Some("pair_request") => Some("pair_request"),
            _ => None,
        };
        if let Some(t) = tur {
            self.acilislar.push((t, v));
        }
        let kabul = match b.surum() {
            Some(s) => s.no() == v,
            None => self.surumler.contains(&v),
        };
        if !kabul {
            return self.surum_reddi();
        }
        let s = Surum::coz(v).unwrap_or_else(|| panic!("sahte PC {v} sürümünü çözemez"));
        let (_, m) = ajanda_yukari_coz_surum(ham, Some(s)).unwrap_or_else(|h| panic!("uygulama geçersiz çerçeve yolladı: {h:?} {ham}"));
        let mut c = Vec::new();
        match (&*b, m) {
            (PcAsama::HelloBekliyor, AjandaYukari::PairRequest { kod, public_key, .. }) => {
                if kod != ESLESTIRME_KODU {
                    let r = AjandaAsagi::PairResult { ok: false, device_id: None, server_public_key: None, code: Some(AjandaKanalHatasi::EslestirmeKoduGecersiz) };
                    return PcCikti { cerceveler: vec![Self::cerceve(r, s)], kapat: true };
                }
                self.cihaz_public_key = Some(public_key);
                let r = AjandaAsagi::PairResult {
                    ok: true,
                    device_id: Some(CIHAZ.into()),
                    server_public_key: Some(base64_yaz(&PC_ANAHTARI)),
                    code: None,
                };
                c.push(Self::cerceve(r, s));
                *b = PcAsama::Eslesti { surum: s };
            }
            (PcAsama::HelloBekliyor | PcAsama::Eslesti { .. }, AjandaYukari::Hello { device_id, son_rev, depo_id, son_rev_izi, client_nonce, yetenekler }) => {
                if device_id != CIHAZ || self.cihaz_public_key.is_none() {
                    return Self::hata(AjandaKanalHatasi::CihazBilinmiyor, s);
                }
                self.hello_yetenekleri.push(yetenekler);
                let server_nonce = base64_yaz(&[self.d.rev as u8 ^ 0x5a; 32]);
                let mut imza = ajanda_kimlik_imza_metni(ImzaRolu::Pc, CIHAZ, &client_nonce, &server_nonce).into_bytes();
                imza.reverse();
                c.push(Self::cerceve(AjandaAsagi::AuthChallenge { server_nonce: server_nonce.clone(), server_signature: base64_yaz(&imza) }, s));
                *b = PcAsama::YanitBekliyor {
                    hello_son_rev: son_rev,
                    depo_id,
                    iz: son_rev_izi.map(|i| (i.kayit_id, i.guncelleme_ms)),
                    client_nonce,
                    server_nonce,
                    surum: s,
                };
            }
            (PcAsama::YanitBekliyor { hello_son_rev, depo_id, iz, client_nonce, server_nonce, .. }, AjandaYukari::AuthResponse { signature }) => {
                let mut beklenen = ajanda_kimlik_imza_metni(ImzaRolu::Telefon, CIHAZ, client_nonce, server_nonce).into_bytes();
                beklenen.reverse();
                if base64_coz(&signature) != Some(beklenen) {
                    return Self::hata(AjandaKanalHatasi::ImzaGecersiz, s);
                }
                let hello_son_rev = *hello_son_rev;
                let tam = ajanda_telafi_tam_mi(&TelafiGirdisi {
                    hello_son_rev,
                    hello_depo_id: depo_id.clone(),
                    hello_son_rev_izi: iz.clone().map(|(kayit_id, guncelleme_ms)| ajanda_cekirdek::model::AjandaRevIzi { kayit_id, guncelleme_ms }),
                    depo_id: self.d.depo_id.clone(),
                    bas_rev: self.d.rev,
                    izdeki: self.d.gecmis_izi.get(&hello_son_rev).cloned(),
                });
                self.telafi_sayisi += 1;
                self.son_welcome_tam = Some(tam);
                let istenen = self.hello_yetenekleri.last().cloned().flatten();
                let yetenekler = Some(ajanda_yetenek_kesisimi(istenen.as_deref(), &self.sunulan_yetenekler));
                c.push(Self::cerceve(
                    AjandaAsagi::Welcome { depo_id: self.d.depo_id.clone(), bas_rev: self.d.rev, tam, server_time_ms: self.simdi(), yetenekler },
                    s,
                ));
                let alt = if tam { 0 } else { hello_son_rev.min(self.d.rev) };
                let mut sirali: Vec<&AjandaKaydi> = self.d.kayitlar.values().filter(|k| k.revizyon > alt).collect();
                sirali.sort_by_key(|k| k.revizyon);
                for (i, k) in sirali.into_iter().enumerate() {
                    if self.telafi_kes == Some(i) {
                        self.telafi_kes = None;
                        return PcCikti { cerceveler: c, kapat: true };
                    }
                    c.push(Self::cerceve(AjandaAsagi::Kayit { kayit: k.clone() }, s));
                }
                c.push(Self::cerceve(AjandaAsagi::Esitlendi { rev: self.d.rev }, s));
                *b = PcAsama::Ajandada { son_rev: self.d.rev, surum: s };
            }
            (PcAsama::Ajandada { .. }, AjandaYukari::Islem { islem_id, islem }) => {
                if self.islem_yut > 0 {
                    self.islem_yut -= 1;
                    return PcCikti { cerceveler: vec![], kapat: false };
                }
                if let Some(sonuc) = self.d.sonuclar.get(&islem_id) {
                    c.push(Self::sonuc_cercevesi(&islem_id, sonuc, s));
                    return PcCikti { cerceveler: c, kapat: false };
                }
                let kayit_id = islem.kayit_id().to_string();
                if self.gecersiz.contains(&kayit_id) {
                    let sonuc = Sonuc::ret(None, AjandaRetNedeni::GecersizIslem);
                    self.d.sonuclar.insert(islem_id.clone(), sonuc.clone());
                    c.push(Self::sonuc_cercevesi(&islem_id, &sonuc, s));
                    return PcCikti { cerceveler: c, kapat: false };
                }
                for anahtar in [kayit_id.as_str(), "*"] {
                    if let Some(n) = self.ic_hata.get_mut(anahtar)
                        && *n > 0
                    {
                        *n -= 1;
                        c.push(Self::sonuc_cercevesi(&islem_id, &Sonuc::ret(None, AjandaRetNedeni::IcHata), s));
                        return PcCikti { cerceveler: c, kapat: false };
                    }
                }
                let liste_alanlari: Vec<AjandaAlani> = match &islem {
                    AjandaIslem::Guncelle { degisiklik, .. } => [
                        (!degisiklik.v3.baglantilar.yok_mu(), AjandaAlani::Baglantilar),
                        (!degisiklik.v3.ekler.yok_mu(), AjandaAlani::Ekler),
                    ]
                    .into_iter()
                    .filter_map(|(var, a)| var.then_some(a))
                    .collect(),
                    _ => vec![],
                };
                if let Some(kural) = self.liste_reddi.clone().filter(|_| !liste_alanlari.is_empty()) {
                    let sonuc = Sonuc { kural: Some(kural), ..Sonuc::ret(Some(&kayit_id), AjandaRetNedeni::TutarsizKayit) };
                    self.uygulanan.push(islem_id.clone());
                    self.d.sonuclar.insert(islem_id.clone(), sonuc.clone());
                    c.push(Self::sonuc_cercevesi(&islem_id, &sonuc, s));
                    return PcCikti { cerceveler: c, kapat: false };
                }
                let (mut sonuc, kayit) = self.islem_calistir(&islem);
                if self.liste_korunani && sonuc.ok && !liste_alanlari.is_empty() {
                    sonuc.korunan_alanlar = Some(liste_alanlari);
                }
                self.uygulanan.push(islem_id.clone());
                self.d.sonuclar.insert(islem_id.clone(), sonuc.clone());
                if self.yanitsiz_kopar > 0 {
                    self.yanitsiz_kopar -= 1;
                    return PcCikti { cerceveler: vec![], kapat: true };
                }
                let sonuc = Self::sonuc_cercevesi(&islem_id, &sonuc, s);
                if self.sonuc_once {
                    c.push(sonuc.clone());
                }
                if let Some(k) = &kayit {
                    Self::kayit_yolla(b, k, &mut c);
                }
                if !self.sonuc_once {
                    c.push(sonuc);
                }
            }
            (PcAsama::Ajandada { .. }, AjandaYukari::GecmisIste { istek_id, kayit_id, once_rev }) => {
                let girdiler: Vec<AjandaGecmisGirdisi> = self
                    .d
                    .gecmis
                    .get(&kayit_id)
                    .map(|l| l.iter().filter(|g| once_rev.is_none_or(|r| g.rev < r)).take(2).cloned().collect())
                    .unwrap_or_default();
                let devami = self
                    .d
                    .gecmis
                    .get(&kayit_id)
                    .map(|l| l.iter().filter(|g| once_rev.is_none_or(|r| g.rev < r)).count() > 2)
                    .unwrap_or(false);
                c.push(Self::cerceve(AjandaAsagi::Gecmis { istek_id, kayit_id, girdiler, devami, code: None }, s));
            }
            (_, m) => panic!("sahte PC: beklenmeyen çerçeve {}", m.tur()),
        }
        PcCikti { cerceveler: c, kapat: false }
    }
}

// ---------------------------------------------------------------------------------------------
// Hat: çekirdek + sahteler + PC, çerçeveleri iki yöne taşır
// ---------------------------------------------------------------------------------------------

pub struct Baglanti {
    pub nesil: u64,
    pub tasima: Arc<SahteTasima>,
    pub pc: PcAsama,
}

pub struct Hat {
    pub c: Arc<Cekirdek>,
    pub yol: String,
    pub kimlik: Arc<SahteKimlik>,
    pub zaman: Arc<SahteZaman>,
    pub alarm: Arc<SahteAlarm>,
    pub gozlemci: Arc<SahteGozlemci>,
    pub pc: SahtePc,
    pub baglanti: Option<Baglanti>,
    /// D4: trafik durulunca onay bekleyen birleştirme kendiliğinden onaylanır (`pompala`). Yerel kipten
    /// bağlanmanın sonucunu (D1, D2 kuralları) sınayan testler için; önizleme testleri kapatır.
    pub otomatik_onay: bool,
    /// Son alan: çekirdek kapandıktan sonra düşer ve dosyaları siler.
    _dosya: GeciciDosya,
}

/// Düşünce veritabanı dosyalarını siler.
pub struct GeciciDosya(pub String);

impl Drop for GeciciDosya {
    fn drop(&mut self) {
        for ek in ["", "-wal", "-shm"] {
            let _ = std::fs::remove_file(format!("{}{ek}", self.0));
        }
    }
}

pub fn gecici_yol(ad: &str) -> String {
    let yol = std::env::temp_dir().join(format!(
        "ajanda-uctan-{ad}-{}-{}.sqlite3",
        std::process::id(),
        std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_nanos()
    ));
    yol.to_str().unwrap().to_string()
}

impl Hat {
    /// Dosyada (yeniden açılabilir) yeni hat.
    pub fn yeni(ad: &str) -> Hat {
        let zaman = Arc::new(SahteZaman::yeni(SIMDI));
        let kimlik = Arc::new(SahteKimlik::default());
        let alarm = Arc::new(SahteAlarm::default());
        let gozlemci = Arc::new(SahteGozlemci::default());
        let yol = gecici_yol(ad);
        let c = Cekirdek::ac(yol.clone(), kimlik.clone(), zaman.clone(), alarm.clone()).unwrap();
        c.gozlemci_ekle(gozlemci.clone());
        let pc = SahtePc::yeni("d_pc1", zaman.clone());
        Hat { c, yol: yol.clone(), kimlik, zaman, alarm, gozlemci, pc, baglanti: None, otomatik_onay: true, _dosya: GeciciDosya(yol) }
    }

    /// Var olan bir yerel veritabanının üstüne (yükseltme): `sql` dosyaya yazılır, sonra çekirdek açılır.
    pub fn sql_depoyla(ad: &str, sql: &str) -> Hat {
        let yol = gecici_yol(ad);
        let dosya = GeciciDosya(yol.clone());
        rusqlite::Connection::open(&yol).unwrap().execute_batch(sql).unwrap();
        let zaman = Arc::new(SahteZaman::yeni(SIMDI));
        let kimlik = Arc::new(SahteKimlik::default());
        let alarm = Arc::new(SahteAlarm::default());
        let gozlemci = Arc::new(SahteGozlemci::default());
        let c = Cekirdek::ac(yol.clone(), kimlik.clone(), zaman.clone(), alarm.clone()).unwrap();
        c.gozlemci_ekle(gozlemci.clone());
        let pc = SahtePc::yeni("d_pc1", zaman.clone());
        Hat { c, yol, kimlik, zaman, alarm, gozlemci, pc, baglanti: None, otomatik_onay: true, _dosya: dosya }
    }

    /// Süreç öldü ve yeniden açıldı: bağlantı kapanış haberi verilmeden çekirdek düşer. Android'in
    /// alarmları süreçten bağımsızdır (sahte alarm aynı kalır).
    pub fn sureci_oldur_ve_ac(&mut self) {
        self.baglanti = None;
        let c = Cekirdek::ac(self.yol.clone(), self.kimlik.clone(), self.zaman.clone(), self.alarm.clone()).unwrap();
        c.gozlemci_ekle(self.gozlemci.clone());
        self.c = c;
    }

    /// QR okut ve eşleştir (bağlanır, eşitler).
    pub fn eslestir(&mut self) {
        self.c.eslestirme_baslat(SahtePc::qr()).unwrap();
        self.baglan();
    }

    /// Yeni bağlantı açar ve trafik durulana dek çerçeveleri taşır.
    pub fn baglan(&mut self) {
        let tasima = Arc::new(SahteTasima::default());
        let nesil = self.c.baglanti_acildi(tasima.clone()).unwrap();
        self.baglanti = Some(Baglanti { nesil, tasima, pc: PcAsama::HelloBekliyor });
        self.pompala();
    }

    /// Bağlantı koptu (iki taraf da kapanışı görür). Kapanış kodu PC'nin son reddininki (1002), yoksa yok.
    pub fn kopar(&mut self) {
        if let Some(b) = self.baglanti.take() {
            let kod = self.pc.kapanis_kodu.take();
            self.c.baglanti_kapandi(b.nesil, kod).unwrap();
        }
    }

    /// Telefonun yolladıklarını PC'ye, PC'nin yanıtlarını telefona taşır; durulunca döner.
    pub fn pompala(&mut self) {
        for _ in 0..10_000 {
            let Some(b) = self.baglanti.as_mut() else { return };
            if b.tasima.kapatildi.lock().unwrap().take().is_some() {
                self.kopar();
                return;
            }
            let giden: Vec<String> = std::mem::take(&mut *b.tasima.giden.lock().unwrap());
            if giden.is_empty() {
                if self.otomatik_onay
                    && let Some(p) = self.c.birlestirme_onizlemesi().unwrap()
                {
                    assert!(self.c.birlestirmeyi_onayla(Some(p.iz)).unwrap().uygulandi);
                    continue;
                }
                return;
            }
            for f in giden {
                let b = self.baglanti.as_mut().unwrap();
                let cikti = self.pc.isle(&mut b.pc, &f);
                let nesil = b.nesil;
                for g in cikti.cerceveler {
                    self.c.cerceve_geldi(nesil, g).unwrap();
                }
                if cikti.kapat {
                    self.kopar();
                    return;
                }
            }
        }
        panic!("trafik durulmadı");
    }

    /// PC tarafında değişiklik; bağlıysa canlı yayın telefona gider.
    pub fn pc_degisti(&mut self, k: AjandaKaydi) {
        if let Some(b) = self.baglanti.as_mut() {
            let nesil = b.nesil;
            for f in SahtePc::yayin(&mut b.pc, &k) {
                self.c.cerceve_geldi(nesil, f).unwrap();
            }
        }
        self.pompala();
    }

    pub fn canli_mi(&self) -> bool {
        self.c.baglanti_durumu().unwrap().asama == ajanda_cekirdek::kopru::tipler::BaglantiAsamasi::Canli
    }

    /// Kullanıcının içe aktarma yolu: önizleme, sonra onun iziyle uygulama (iz zorunlu).
    pub fn ice_aktar_onayla(&self, belge: &str) -> ajanda_cekirdek::kopru::tipler::IceAktarmaSonucu {
        let on = self.c.ice_aktarma_onizlemesi(belge.to_string()).unwrap();
        self.c.ice_aktar(belge.to_string(), Some(on.iz)).unwrap()
    }
}
