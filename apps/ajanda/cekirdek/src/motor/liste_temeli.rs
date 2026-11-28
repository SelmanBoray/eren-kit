//! SAHİBİ: Kol C (L1 G2). Kuyruktaki liste değişikliğinin tabanı: değişikliğin yapıldığı haldeki listeler.
//!
//! Telefon `guncelle`'nin `ekler`/`baglantilar`'ını bütün liste olarak yazar; servis onu `temel_revizyon`'daki
//! listeye göre birleştirir (`kural::liste`). Telefon geçmiş tutmaz: kaydın sunucu kopyası o revizyonu geçince
//! (PC'de ya da telefonun onaylanmış kendi satırıyla) değişikliğin tabanı yiter. Kuyrukta bekleyen satır atılıp
//! geri alınırken (`kanal.rs` `ertelenenleri_at`, `geri_alma_plani`) birleşim başka bir tabanla kurulursa iki
//! tarafın işi karışır: atma anının listesi PC'nin atmadan önceki değer değişikliğini (kapak, bağlantı başlığı)
//! "değişikliğin işi" sayıp geri alır, PC'nin çıkardığı öğeyi "değişiklik ekledi" sayıp geri getirir.
//!
//! Taban bu yüzden yitmeden hemen önce yakalanır (`yakala`): kaydın sunucu kopyasına yazmadan önce (canlı ya da
//! artımlı `kayit`, tam telafinin geçişi), o kaydın bekleyen (yolda ya da onaylanmış değil), liste alanı taşıyan ve
//! tabanı henüz yakalanmamış her `guncelle` satırı için, kopya hâlâ satırın `temel_revizyon`'undaysa, kaydın o satırdan önceki iyimser hali
//! (kopya artı önündeki kuyruk: servisin tabanı da budur) saklanır, yalnız satırın dokunduğu liste alanları.
//! Saklama `meta`'dadır (`LISTE_TEMELLERI`, göç yok): `{"<islem_id>": {"baglantilar": [..], "ekler": [..]}}`,
//! sözleşme biçiminde (`V3Alanlari`; boş liste yazılmaz). Kuyrukta olmayan satırın girdisi her yazımda budanır;
//! bölünen satırın kalanı girdiyi devralır (`tasi`). Yedeğe girmez (kuyruk da girmez).
//!
//! Doğmamış kayıt: `ekle`'si kuyruktayken kaydın aldığı `guncelle` (görünen revizyon iyimser doğumunki, 1) ve
//! bölünmüş `ekle`'nin kalanı (`temel_revizyon` 1) servisin hiçbir revizyonunu temel almaz: servisin revizyonu kayıt
//! başına değil depo geneli tek sayaçtır, kayıt N'de doğar (servis temeli "doğumdan önce" bulur, "yalnız ekle"
//! yapar). Kopya hiçbir an 1'de olmadığından yukarıdaki koşul tutmaz. Bu satırların tabanı kuyruktaki doğum halidir
//! (önündeki `ekle` ve satırlar; kopya yok): kopya ilk kez yazılmadan önce, kopyası olmayan kayıtta, `temel_revizyon`'u
//! `DOGMAMIS_TEMEL` olan satır için yakalanır (doğumun `kayit`'i gelirken `ekle` satırı, yolda ya da onaylanmış,
//! henüz kuyruktadır; kopya yazıldıktan sonra silinir). Önünde `ekle` yoksa iyimser hal yoktur, yakalanmaz.
//!
//! Yakalanamayan taban (satır doğduğunda temeli zaten eskiydi, ör. eski bir formun revizyonu; bu sürümden önce
//! kuyruğa girip eskimiş satır): değişikliğin tabanı bilinmez, `ertelenenleri_at` atma tabanını yazmaz (tabansız
//! girdi, L6; geri alma onay ister).

use std::collections::{BTreeMap, BTreeSet};

use super::iyimser::{IyimserBaglam, islem_coz, iyimser_hal};
use super::kanal::liste_tasir;
use crate::depo::Depo;
use crate::hata::CekirdekHatasi;
use crate::model::json::{Nesne, Yazici};
use crate::model::{AjandaIslem, Surum, V3Alanlari, V3Degisikligi};

/// `meta` anahtarı: kuyruk satırı başına yakalanmış liste tabanı (modülün belgesi).
pub(crate) const LISTE_TEMELLERI: &str = "liste_temelleri";

/// Doğmamış kaydın (`ekle`'si kuyrukta, kopyası yok) `guncelle`'sinin `temel_revizyon`'u: iyimser doğum revizyonu
/// (`iyimser.rs` `eklenen_kayit`) ve bölünmüş `ekle` kalanınınki (`AjandaIslem::surume_bol`).
const DOGMAMIS_TEMEL: i64 = 1;

/// Liste alanlarının JSON anahtarı olarak yazımı (`Depo::kuyruk_parcali_kayitlar` ön süzgeci).
const LISTE_ANAHTARLARI: [&str; 2] = ["\"baglantilar\"", "\"ekler\""];

/// `islem_id` -> yakalanmış taban (yalnız liste alanları dolu).
pub(super) type Temeller = BTreeMap<String, V3Alanlari>;

/// Okunamayan değer boş sayılır, okunamayan girdi atlanır (taban yakalanmamış sayılır: güvenli yön).
pub(super) fn oku(d: &Depo) -> Result<Temeller, CekirdekHatasi> {
    let Some(m) = d.meta_oku(LISTE_TEMELLERI)? else { return Ok(BTreeMap::new()) };
    let Ok(serde_json::Value::Object(n)) = serde_json::from_str::<serde_json::Value>(&m) else { return Ok(BTreeMap::new()) };
    Ok(n.into_iter()
        .filter_map(|(k, v)| {
            let mut n = Nesne::ac(&v, LISTE_TEMELLERI).ok()?;
            let a = V3Alanlari::alanlari_oku(&mut n, Surum::EN_YENI).ok()?;
            n.bitir().ok()?;
            Some((k, a))
        })
        .collect())
}

/// Yazar; kuyrukta olmayan satırların girdileri budanır, boşsa anahtar silinir. Açık bir `Depo::yazma` içinde.
pub(super) fn yaz(d: &Depo, mut t: Temeller) -> Result<(), CekirdekHatasi> {
    if !t.is_empty() {
        let idler: BTreeSet<String> = d.kuyruk_islem_idleri()?.into_iter().collect();
        t.retain(|k, _| idler.contains(k));
    }
    let metin = (!t.is_empty()).then(|| {
        let n: serde_json::Map<String, serde_json::Value> =
            t.iter().map(|(k, a)| (k.clone(), a.alanlari_yaz(Yazici::yeni(), Surum::EN_YENI).bitir())).collect();
        serde_json::Value::Object(n).to_string()
    });
    d.meta_yaz(LISTE_TEMELLERI, metin.as_deref())?;
    Ok(())
}

/// Tabanların yakalanması (modülün belgesi; doğmamış kayıt dahil). `kayitlar`: sunucu kopyası yazılacak kayıtlar
/// (`None`: hepsi, tam telafinin geçişi). Açık bir `Depo::yazma` içinde, kopyaya yazmadan önce çağrılır.
pub(super) fn yakala(d: &Depo, b: &IyimserBaglam, kayitlar: Option<&BTreeSet<&str>>) -> Result<(), CekirdekHatasi> {
    let satirlar = d.kuyruk_parcali_kayitlar(&LISTE_ANAHTARLARI)?;
    if satirlar.is_empty() {
        return Ok(());
    }
    let mut t = oku(d)?;
    let mut yeni = false;
    for s in &satirlar {
        // Yoldaki ya da onaylanmış satır atılmaz (atılan yoldakiyse `ulasmis_olabilir`: değişen her alan zaten
        // çakışmadır); kendi sonucunun `kayit`'i da onun tabanını yakalatmasın.
        if s.bekledigi_rev.is_some()
            || s.yollandi
            || t.contains_key(&s.islem_id)
            || kayitlar.is_some_and(|k| !k.contains(s.kayit_id.as_str()))
        {
            continue;
        }
        let Some(AjandaIslem::Guncelle { temel_revizyon, degisiklik, .. }) = islem_coz(&s.islem_json) else { continue };
        if !liste_tasir(&degisiklik.v3) {
            continue;
        }
        match d.sunucu_revizyonu(&s.kayit_id)? {
            Some(r) if r == temel_revizyon => {}
            // Doğmamış kayıt (modülün belgesi): taban kuyruktaki doğum halidir; ilk kopya yazımından önce.
            None if temel_revizyon == DOGMAMIS_TEMEL => {}
            _ => continue,
        }
        let Some(onceki) = iyimser_hal(d, b, &s.kayit_id, Some(s.sira - 1))?.0 else { continue };
        t.insert(s.islem_id.clone(), dokunulanlar(onceki.v3, &degisiklik.v3));
        yeni = true;
    }
    if yeni {
        yaz(d, t)?;
    }
    Ok(())
}

/// `v`'nin yalnız değişikliğin dokunduğu liste alanları (ötekiler boş).
fn dokunulanlar(v: V3Alanlari, degisiklik: &V3Degisikligi) -> V3Alanlari {
    V3Alanlari {
        baglantilar: if degisiklik.baglantilar.yok_mu() { Vec::new() } else { v.baglantilar },
        ekler: if degisiklik.ekler.yok_mu() { Vec::new() } else { v.ekler },
        ..Default::default()
    }
}

/// Satır bölündü (`kanal.rs` `v3_kalanini_ertele`): listeleri taşıyan kalan (`yeni`) tabanı devralır. Açık bir
/// `Depo::yazma` içinde, satırlar yazıldıktan sonra.
pub(super) fn tasi(d: &Depo, eski: &str, yeni: &str) -> Result<(), CekirdekHatasi> {
    let mut t = oku(d)?;
    if let Some(a) = t.remove(eski) {
        t.insert(yeni.to_string(), a);
        yaz(d, t)?;
    }
    Ok(())
}
