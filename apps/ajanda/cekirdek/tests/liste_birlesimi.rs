//! L1 dilim 4 (Rust): servisin liste birleşimine uyum uçtan uca (köprü + sahte kabuklar + sahte PC, `ortak`).
//!
//! - Kuyruğa giren `guncelle`'nin `temel_revizyon`'u kullanıcının düzenlediği sunucu revizyonudur (iyimser
//!   değil): kuyrukta art arda iki işlemin temeli aynıdır (servis ikincinin tabanına birincisini kendisi işler).
//! - Atılan değişikliğin geri alınması birleşmiş listeyi kaydın sunucu revizyonuyla yollar; önizleme servisin
//!   kuralıyla (`kural::liste`) hesaplanır, servis aynı kuralla yeniden birleştirdiğinde sonuç değişmez. Sahte PC
//!   (`ortak`) de `liste_birlesimi`'ni sunarken listeleri `temel_revizyon`'daki tabana göre bu kuralla birleştirir.
//! - G1: atılan liste değişikliğinin tabanı değişikliğin yapıldığı haldir: atmadan önce PC'de eklenen öğe geri
//!   almada düşmez. Liste kapısı çakışma önizlemesinden sonra denetlenir. G2: taban yitmeden yakalanır; doğmamış
//!   kaydın satırında (`temel_revizyon` 1; sahte PC de servis gibi tek sayaçtır, kayıt N'de doğar) doğum halinden.
//! - Kapı: servis `liste_birlesimi`'ni sunmuyorsa bağlı kipte liste değişikliği kapalıdır (ertelenmez); tekil
//!   alan ve yerel kip etkilenmez. İstemci `hello`'da yeteneği ister.
//! - Gönderim kapısı: yetenekli serviste kuyruğa girmiş liste değişikliği yeteneksiz v3 serviste gitmez, ertelenir
//!   (karma satırın liste dışı kısmı bölünüp gider, arkasındaki `sil` öne geçmez); servis yetenek kazanınca gider,
//!   kullanıcı atabilir. Listeli `ekle` gider. Bilinen yetenekler yeniden başlatmada korunur (`servis_yetenekleri`).
//! - `islem_sonucu.kural` ret listesine geçer (bilinmeyen ad da olduğu gibi); `korunan_alanlar`'daki liste alanı
//!   kayıt görünümünde "çıkarma uygulanmadı" işaretidir, kayıt yeniden değişince kalkar.

mod ortak;

use ajanda_cekirdek::depo::Depo;
use ajanda_cekirdek::hata::CekirdekHatasi;
use ajanda_cekirdek::kopru::tipler::{CalismaKipi, DuzenlemeTemeli, ErtelenenGeriAlma, KayitGorunumu};
use ajanda_cekirdek::model::{
    AjandaBaglanti, AjandaDegisiklik, AjandaEki, AjandaIslem, AjandaKaydi, Alan, GirdiYolu, KayitGovdesi, KuyrukRetNedeni, V3Alanlari,
    V3Degisikligi,
};
use ortak::*;

fn depo(h: &Hat) -> Depo {
    Depo::ac(&h.yol).unwrap()
}

fn gorunum(h: &Hat, id: &str) -> KayitGorunumu {
    h.c.kayit(id.into()).unwrap().expect("kayıt")
}

fn kayit(h: &Hat, id: &str) -> AjandaKaydi {
    gorunum(h, id).kayit
}

/// Kuyruğa doğrudan satır (liste değişikliğini bugün Kotlin formu üretemez).
fn kuyruga_yaz(h: &Hat, islem_id: &str, islem: &AjandaIslem) {
    rusqlite::Connection::open(&h.yol)
        .unwrap()
        .execute(
            "INSERT INTO kuyruk (islem_id, kayit_id, islem_json, olusturma_ms) VALUES (?1, ?2, ?3, ?4)",
            rusqlite::params![islem_id, islem.kayit_id(), islem.json().to_string(), SIMDI],
        )
        .unwrap();
}

/// Kuyruktaki işlemlerin JSON'u, sırayla.
fn kuyruk_json(h: &Hat) -> Vec<serde_json::Value> {
    depo(h).kuyruk().unwrap().iter().map(|s| serde_json::from_str(&s.islem_json).unwrap()).collect()
}

fn ek(i: u32) -> AjandaEki {
    AjandaEki {
        ek_id: format!("ek_{i:02}"),
        mime: "image/jpeg".into(),
        bayt: 1_000,
        genislik: None,
        yukseklik: None,
        ozet: format!("{i:064x}"),
        kapak: false,
        olusturma_ms: SIMDI,
    }
}

fn ekler(l: Vec<AjandaEki>) -> V3Degisikligi {
    V3Degisikligi { ekler: Alan::Deger(l), ..Default::default() }
}

fn yalniz_v3(kayit_id: &str, temel_revizyon: i64, v3: V3Degisikligi) -> AjandaIslem {
    AjandaIslem::Guncelle { kayit_id: kayit_id.into(), temel_revizyon, degisiklik: AjandaDegisiklik { v3, ..Default::default() } }
}

/// v3'te eşleşip bir kayıt ekler; döner: kaydın kimliği.
fn kurulum(h: &mut Hat) -> String {
    h.eslestir();
    let a = h.c.ekle(govde("A", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    assert!(h.pc.d.kayitlar.contains_key(&a));
    a
}

/// v2 serviste `i_v3` (yalnız liste değişikliği) ertelenir ve atılır; servis güncellenir, v3'te eşitlenilir.
fn atilip_v3e_gecilen(h: &mut Hat, v3: V3Degisikligi) -> String {
    let a = kurulum(h);
    h.kopar();
    h.pc.surum_kumesi(&[2]);
    kuyruga_yaz(h, "i_v3", &yalniz_v3(&a, 1, v3));
    h.sureci_oldur_ve_ac();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    h.kopar();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    a
}

/// Madde 3: kullanıcının art arda iki düzenlemesi (bağlantı yokken kuyrukta bekler) aynı sunucu revizyonunu
/// temel alır; iyimser uygulama görünen kaydın revizyonunu ilerletmez. Form temelli düzenleme de formun açıldığı
/// görünen revizyonu taşır. Servis ikincinin tabanına birincisini (aynı cihazın elle satırı) kendisi işler.
#[test]
fn kuyruktaki_ardisik_guncellemelerin_temeli_ayni_sunucu_revizyonu() {
    let mut h = Hat::yeni("liste-temel-revizyon");
    let a = kurulum(&mut h);
    // PC kaydı bir kez daha değiştirir: sunucu revizyonu doğum revizyonundan büyük olsun.
    let k = h.pc.disaridan_degistir(&a, |k| k.baslik = "A (PC)".into());
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    assert!(r > 1);
    assert_eq!(kayit(&h, &a).revizyon, r);
    h.kopar();

    h.c.duzenle(a.clone(), None, govde("A2", None)).unwrap();
    assert_eq!(kayit(&h, &a).revizyon, r, "iyimser uygulama revizyonu ilerletmez");
    let form = gorunum(&h, &a).kayit;
    let temel = DuzenlemeTemeli {
        revizyon: form.revizyon,
        govde: KayitGovdesi {
            tur: form.tur,
            baslik: form.baslik.clone(),
            aciklama: form.aciklama.clone(),
            zaman: form.zaman.clone(),
            hatirlatmalar: form.hatirlatmalar.clone(),
            tekrar: form.tekrar.clone(),
        },
    };
    h.c.duzenle(a.clone(), Some(temel), govde("A3", None)).unwrap();
    let kuyruk = kuyruk_json(&h);
    assert_eq!(kuyruk.len(), 2, "{kuyruk:?}");
    for i in &kuyruk {
        assert_eq!(i["islem"], "guncelle");
        assert_eq!(i["temel_revizyon"], r, "temel kullanıcının gördüğü sunucu revizyonu: {i}");
    }
    h.baglan();
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A3");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// Madde 2: geri alma birleşmiş listeyi (önizlemenin kendisi) kaydın sunucu revizyonuyla yollar. Servis bunu aynı
/// kuralla tabana (o revizyondaki liste) göre birleştirince sonuç önizlemedir; arada PC'de eklenen öğe de korunur.
#[test]
fn geri_alma_birlesmis_listeyi_sunucu_revizyonuyla_yollar() {
    let mut h = Hat::yeni("liste-geri-alma-gonderimi");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(2)]);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;

    let on = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    // Önizleme uygulandı mı (çakışma yok); PC yanıtlamasın ki gönderilen satır kuyrukta görünsün.
    assert!(on.uygulandi && on.cakisan.is_empty() && on.birlesen == ["ekler"], "{on:?}");
    h.pc.islem_yut = 1;
    let kuyruk = kuyruk_json(&h);
    assert_eq!(kuyruk.len(), 1, "{kuyruk:?}");
    assert_eq!(kuyruk[0]["temel_revizyon"], r, "taban kaydın şimdiki sunucu revizyonu");
    let giden: Vec<AjandaEki> = kuyruk[0]["degisiklik"]["ekler"].as_array().unwrap().iter().map(|e| AjandaEki::oku(e, "").unwrap()).collect();
    assert_eq!(giden, vec![ek(2), ek(1)], "önizlemenin listesi: PC'nin eklediği kaldı, atılan arkaya girdi");
    assert_eq!(kayit(&h, &a).v3.ekler, giden);
    // Servisin birleşimi (sahte PC, `kural::liste`): taban o revizyondaki liste ([2]). Satır yanıtsız kaldı; PC
    // arada 3'ü ekler, satır yeniden bağlanınca aynı kimlikle yeniden gider: PC'nin 3'ü de kalır.
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(2)], "satır yutuldu");
    h.pc.disaridan_degistir(&a, |k| k.v3.ekler.push(ek(3)));
    h.kopar();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(2), ek(3), ek(1)], "taban [2]: PC'nin 3'ü ve atılan 1 birlikte");
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(kayit(&h, &a).v3.ekler, h.pc.d.kayitlar[&a].v3.ekler);
}

/// G1: atılan liste değişikliğinin tabanı değişikliğin yapıldığı haldir, atma anının sunucu kopyası değil. Telefon
/// ek1'i temel `r` ile ekler; yeteneksiz v3 serviste satır ertelenir. Bu arada (atmadan ÖNCE) PC ek2'yi ekler
/// (`r2`, kopya [2]). Kullanıcı ertelenenleri atar; yetenek gelince geri alır. ek2 düşmez: sonuç [2, 1], çakışma ve
/// çıkan öğe yok; servise giden `guncelle` de ek2'yi taşır (şimdiki sunucu revizyonuyla, yeni kimlikle). Eskiden
/// ret satırının tabanı [2] olurdu: birleşim "değişiklik 2'yi çıkardı" sayıp [1] yazardı.
#[test]
fn atmadan_once_pcde_eklenen_oge_geri_almada_dusmez() {
    let mut h = Hat::yeni("liste-g1-atma-tabani");
    let a = kurulum(&mut h);
    let r = h.pc.d.kayitlar[&a].revizyon;
    yeteneksizde_baglan(&mut h, &[("i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])))]);
    assert_eq!(h.c.baglanti_durumu().unwrap().ertelenen_islem, 1, "liste satırı ertelendi");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(2)]);
    h.pc_degisti(k);
    let r2 = h.pc.d.kayitlar[&a].revizyon;
    assert!(r2 > r);
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(2)], "atılan liste görünmez, PC'nin 2'si görünür");

    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    assert!(h.canli_mi());
    let s = h.c.ertelenen_geri_al_denetimli("i_liste".into(), false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty() && s.birlesen == ["ekler"], "{s:?}");
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 1, "{kuyruk:?}");
    assert_ne!(kuyruk[0].islem_id, "i_liste", "ret listesinden yeniden giriş yeni kimlikle");
    let j: serde_json::Value = serde_json::from_str(&kuyruk[0].islem_json).unwrap();
    assert_eq!(j["temel_revizyon"], r2, "şimdiki sunucu revizyonu: {j}");
    let giden: Vec<AjandaEki> = j["degisiklik"]["ekler"].as_array().unwrap().iter().map(|e| AjandaEki::oku(e, "").unwrap()).collect();
    assert_eq!(giden, vec![ek(2), ek(1)], "servise giden liste ek2'yi korur");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(2), ek(1)]);
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(2), ek(1)]);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert!(h.c.ret_listesi().unwrap().is_empty());
}

/// G2 akışı: kayıt PC'de `ilk` haline getirilir (revizyon `r`); telefonun liste değişikliği (`v3`, temel `r`)
/// yeteneksiz v3 serviste ertelenir; atmadan ÖNCE PC kaydı `pc` ile değiştirir; kullanıcı atar; servis yetenek
/// kazanınca denetimli geri alınır. Döner: kayıt ve geri almanın sonucu.
fn atmadan_once_pc_degistirince(
    h: &mut Hat,
    ilk: impl FnOnce(&mut AjandaKaydi),
    v3: V3Degisikligi,
    pc: impl FnOnce(&mut AjandaKaydi),
) -> (String, ErtelenenGeriAlma) {
    let a = kurulum(h);
    let k = h.pc.disaridan_degistir(&a, ilk);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    yeteneksizde_baglan(h, &[("i_liste", &yalniz_v3(&a, r, v3))]);
    assert_eq!(h.c.baglanti_durumu().unwrap().ertelenen_islem, 1, "liste satırı ertelendi");
    let k = h.pc.disaridan_degistir(&a, pc);
    h.pc_degisti(k);
    assert!(h.pc.d.kayitlar[&a].revizyon > r);
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    assert!(h.canli_mi());
    let s = h.c.ertelenen_geri_al_denetimli("i_liste".into(), false).unwrap();
    (a, s)
}

fn kapakli(e: AjandaEki) -> AjandaEki {
    AjandaEki { kapak: true, ..e }
}

fn bag(url: &str, baslik: Option<&str>) -> AjandaBaglanti {
    AjandaBaglanti { url: url.into(), baslik: baslik.map(Into::into) }
}

/// G2 (açık 1): atmadan önce PC'nin bir öğede yaptığı değer değişikliği geri almada sessizce geri alınmaz. Ekler:
/// tabanda [1 (kapak), 2]; telefon 3'ü ekler; PC kapağı 2'ye taşır. Sonuç [1, 2 (kapak), 3], çakışma yok. Eskiden
/// atma tabanı atma anının listesiydi ([1, 2 (kapak)]): birleşim kapağı "değişikliğin işi" sayıp 1'e geri alırdı.
/// Aynısı bağlantı başlığında.
#[test]
fn atmadan_once_pcde_degisen_oge_degeri_geri_almada_korunur() {
    let mut h = Hat::yeni("liste-g2-kapak");
    let (a, s) = atmadan_once_pc_degistirince(
        &mut h,
        |k| k.v3.ekler = vec![kapakli(ek(1)), ek(2)],
        ekler(vec![kapakli(ek(1)), ek(2), ek(3)]),
        |k| k.v3.ekler = vec![ek(1), kapakli(ek(2))],
    );
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty(), "{s:?}");
    h.pompala();
    let beklenen = vec![ek(1), kapakli(ek(2)), ek(3)];
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, beklenen, "PC'nin kapağı korunur, telefonun 3'ü eklenir");
    assert_eq!(kayit(&h, &a).v3.ekler, beklenen);
    assert!(h.c.ret_listesi().unwrap().is_empty());

    let (x, y) = ("https://ornek.test/x", "https://ornek.test/y");
    let mut h = Hat::yeni("liste-g2-baslik");
    let (a, s) = atmadan_once_pc_degistirince(
        &mut h,
        |k| k.v3.baglantilar = vec![bag(x, Some("X"))],
        V3Degisikligi { baglantilar: Alan::Deger(vec![bag(x, Some("X")), bag(y, None)]), ..Default::default() },
        |k| k.v3.baglantilar = vec![bag(x, Some("X (PC)"))],
    );
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_baglantilar.is_empty(), "{s:?}");
    h.pompala();
    let beklenen = vec![bag(x, Some("X (PC)")), bag(y, None)];
    assert_eq!(h.pc.d.kayitlar[&a].v3.baglantilar, beklenen, "PC'nin başlığı korunur");
    assert_eq!(kayit(&h, &a).v3.baglantilar, beklenen);
}

/// G2 (açık 2): atmadan önce PC'nin çıkardığı öğe geri almada geri gelmez ("silinen ek geri gelmez"). Tabanda [1];
/// telefon 2'yi ekler ([1, 2]); PC 1'i çıkarır. Sonuç [2], çakışma yok. Eskiden atma tabanı atma anının listesiydi
/// ([]): birleşim 1'i "değişiklik ekledi" sayıp geri getirirdi.
#[test]
fn atmadan_once_pcde_cikarilan_oge_geri_almada_geri_gelmez() {
    let mut h = Hat::yeni("liste-g2-cikarma");
    let (a, s) = atmadan_once_pc_degistirince(&mut h, |k| k.v3.ekler = vec![ek(1)], ekler(vec![ek(1), ek(2)]), |k| k.v3.ekler = vec![]);
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty() && s.birlesen == ["ekler"], "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(2)], "PC'nin çıkardığı 1 geri gelmez");
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(2)]);
    assert!(h.c.ret_listesi().unwrap().is_empty());
}

/// G2: telefonun onaylanmış kendi satırı da temeli eskitir; taban yine değişikliğin yapıldığı haldir, değişikliğin
/// kendi çıkarması da uygulanır. Tabanda [1, 2]; kuyrukta önce başlık düzenlemesi, sonra 2'yi çıkaran liste satırı
/// (ikisi de temel `r`). Yeteneksiz serviste başlık gider ve onaylanır (`r2`), liste ertelenir; atılıp geri alınınca
/// sonuç [1]. Eskiden 2 kalırdı (daraltılmış taban [1]: "şimdiki ekledi").
#[test]
fn onaylanan_kendi_satirindan_sonra_atilan_cikarma_geri_almada_uygulanir() {
    let mut h = Hat::yeni("liste-g2-kendi-satiri");
    let a = kurulum(&mut h);
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(1), ek(2)]);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    let baslik = AjandaIslem::Guncelle {
        kayit_id: a.clone(),
        temel_revizyon: r,
        degisiklik: AjandaDegisiklik { baslik: Some("A2".into()), ..Default::default() },
    };
    yeteneksizde_baglan(&mut h, &[("i_baslik", &baslik), ("i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])))]);
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A2", "başlık gitti");
    assert!(h.pc.d.kayitlar[&a].revizyon > r);
    assert_eq!(h.c.baglanti_durumu().unwrap().ertelenen_islem, 1, "liste ertelendi");
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    let s = h.c.ertelenen_geri_al_denetimli("i_liste".into(), false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler == ["ek_02"], "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(1)]);
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(1)]);
}

/// G2: bölünen karma satırın liste kalanı da değişikliğin yapıldığı tabanla atılır. Tabanda [1]; karma satır başlığı
/// değiştirir ve 2'yi ekler (temel `r`). Yeteneksiz serviste başlık kısmı gider (onaylanır), liste kalanı ertelenir;
/// atmadan önce PC 1'i çıkarır. Geri alınınca sonuç [2]: 1 geri gelmez, çakışma yok.
#[test]
fn bolunen_satirin_liste_kalani_da_yakalanan_tabanla_atilir() {
    let mut h = Hat::yeni("liste-g2-bolunen");
    let a = kurulum(&mut h);
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(1)]);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    let karma = AjandaIslem::Guncelle {
        kayit_id: a.clone(),
        temel_revizyon: r,
        degisiklik: AjandaDegisiklik { baslik: Some("A2".into()), v3: ekler(vec![ek(1), ek(2)]), ..Default::default() },
    };
    yeteneksizde_baglan(&mut h, &[("i_karma", &karma)]);
    assert_eq!(h.pc.d.kayitlar[&a].baslik, "A2", "liste dışı kısım gitti");
    let kalan_id = depo(&h).kuyruk().unwrap()[0].islem_id.clone();
    assert_ne!(kalan_id, "i_karma");
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![]);
    h.pc_degisti(k);
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    let s = h.c.ertelenen_geri_al_denetimli(kalan_id, false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty(), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(2)]);
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(2)]);
    assert_eq!(depo(&h).meta_oku("liste_temelleri").unwrap(), None, "kuyruk boşalınca taban girdisi kalmaz");
}

/// G2: tabanı yakalanamayan eskimiş satır (doğduğunda temeli zaten eskiydi, ör. eski bir formun revizyonu) tabansız
/// atılır: geri almada hangi öğeyi kimin değiştirdiği bilinmez. Tabanda [1] (`r`), PC 1'i çıkarır (`r2`, telefon
/// görür); sonra temel `r` ile [1, 2] kuyruğa girer, ertelenir, atılır. Geri alma 1'i sessizce geri getirmez:
/// çakışma bildirilir, onaysız hiçbir şey yazılmaz; onaylanınca değişikliğin listesi yazılır.
#[test]
fn tabani_yakalanamayan_eskimis_satirin_geri_almasi_onay_ister() {
    let mut h = Hat::yeni("liste-g2-yakalanamayan");
    let a = kurulum(&mut h);
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![ek(1)]);
    h.pc_degisti(k);
    let r = h.pc.d.kayitlar[&a].revizyon;
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.ekler = vec![]);
    h.pc_degisti(k);
    assert!(h.pc.d.kayitlar[&a].revizyon > r);
    yeteneksizde_baglan(&mut h, &[("i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1), ek(2)])))]);
    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    let s = h.c.ertelenen_geri_al_denetimli("i_liste".into(), false).unwrap();
    assert!(!s.uygulandi && s.cakisan == ["ekler"] && !s.onay.is_empty(), "{s:?}");
    h.pompala();
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    assert!(h.pc.d.kayitlar[&a].v3.ekler.is_empty(), "onaysız yazılmadı");
    let s = h.c.ertelenen_geri_al_onayli("i_liste".into(), s.onay).unwrap();
    assert!(s.uygulandi, "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(1), ek(2)], "kullanıcı onayladı");
}

/// G2, doğmamış kayıt: bölünmüş `ekle`'nin liste kalanı (`temel_revizyon` 1) servisin tek sayacında kaydın doğum
/// revizyonu değildir (servis kaydı N'de doğurur, N > 1). Taban kalanın yapıldığı hal, yani kuyruktaki doğum halidir
/// (listesiz `ekle`). v2 serviste ekli yeni kayıt eklenir: `ekle` gider, ek kalanı ertelenir; kullanıcı atar; servis
/// v3'e (yetenekli) geçer; geri alınır. PC hiçbir şeye dokunmadı: uygulanır, çakışma yok. Eskiden kalanın tabanı hiç
/// yakalanmazdı (kopya 1'de değil): girdi tabansız kalır, ek "çakışma" diye onay isterdi.
#[test]
fn bolunen_eklenin_liste_kalani_atilip_geri_alininca_cakisma_yok() {
    let mut h = Hat::yeni("liste-g2-ekle-kalani");
    kurulum(&mut h);
    h.kopar();
    h.pc.surum_kumesi(&[2]);
    let ekle = AjandaIslem::Ekle {
        kayit_id: "k_ekli".into(),
        govde: govde("Ekli", None),
        v3: V3Alanlari { ekler: vec![ek(1)], ..Default::default() },
        girdi_yolu: GirdiYolu::Elle,
    };
    kuyruga_yaz(&h, "i_ekle", &ekle);
    h.sureci_oldur_ve_ac();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 2)));
    let pc = &h.pc.d.kayitlar["k_ekli"];
    assert!(pc.revizyon > 1 && pc.v3.ekler.is_empty(), "tek sayaç: doğum 1 değil; v2'ye ek gitmedi");
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 1, "{kuyruk:?}");
    let j: serde_json::Value = serde_json::from_str(&kuyruk[0].islem_json).unwrap();
    assert_eq!((j["islem"].as_str(), j["temel_revizyon"].as_i64()), (Some("guncelle"), Some(1)), "{j}");
    let kalan_id = kuyruk[0].islem_id.clone();
    assert_eq!(h.c.ertelenenleri_at(Some("k_ekli".into())).unwrap(), 1);
    h.pompala();

    h.kopar();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    let s = h.c.ertelenen_geri_al_denetimli(kalan_id, false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty() && s.onay.is_empty(), "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar["k_ekli"].v3.ekler, vec![ek(1)]);
    assert_eq!(kayit(&h, "k_ekli").v3.ekler, vec![ek(1)]);
    assert!(h.c.ret_listesi().unwrap().is_empty());
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// G2, doğmamış kayıt: kaydın doğmadan (`ekle` kuyrukta) aldığı liste düzenlemesi görünen revizyonu (1) temel alır.
/// Yeteneksiz v3 serviste listeli `ekle` gider (doğum [1], revizyon N > 1), düzenleme ([1, 2]) ertelenir; atmadan
/// önce PC 1'i çıkarır. Geri alınınca taban doğum halidir ([1]): 1 geri gelmez, 2 eklenir, çakışma yok. Eskiden
/// taban yakalanmazdı: onay istenirdi.
#[test]
fn dogmamis_kaydin_liste_duzenlemesi_dogum_tabaniyla_atilir() {
    let mut h = Hat::yeni("liste-g2-dogmamis");
    kurulum(&mut h);
    let ekle = AjandaIslem::Ekle {
        kayit_id: "k_yeni".into(),
        govde: govde("Yeni", None),
        v3: V3Alanlari { ekler: vec![ek(1)], ..Default::default() },
        girdi_yolu: GirdiYolu::Elle,
    };
    let liste = yalniz_v3("k_yeni", 1, ekler(vec![ek(1), ek(2)]));
    yeteneksizde_baglan(&mut h, &[("i_ekle", &ekle), ("i_liste", &liste)]);
    assert!(h.pc.d.kayitlar["k_yeni"].revizyon > 1);
    assert_eq!(h.pc.d.kayitlar["k_yeni"].v3.ekler, vec![ek(1)], "listeli ekle gitti");
    assert_eq!(h.c.baglanti_durumu().unwrap().ertelenen_islem, 1, "liste düzenlemesi ertelendi");
    let k = h.pc.disaridan_degistir("k_yeni", |k| k.v3.ekler = vec![]);
    h.pc_degisti(k);
    assert_eq!(h.c.ertelenenleri_at(Some("k_yeni".into())).unwrap(), 1);
    h.pompala();
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    assert!(h.canli_mi());
    let s = h.c.ertelenen_geri_al_denetimli("i_liste".into(), false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.cikan_ekler.is_empty() && s.birlesen == ["ekler"], "{s:?}");
    h.pompala();
    assert_eq!(h.pc.d.kayitlar["k_yeni"].v3.ekler, vec![ek(2)], "PC'nin çıkardığı 1 geri gelmez");
    assert_eq!(kayit(&h, "k_yeni").v3.ekler, vec![ek(2)]);
    assert!(h.c.ret_listesi().unwrap().is_empty());
}

/// Liste kapısı çakışma önizlemesinden sonra (L1 izlenecek c): yeteneksiz serviste çakışmalı geri alma önce
/// önizlemeyi (`cakisan`, `onay`) döner, kapı hatası değil; onaylı yazım kapı kapalıyken yine reddedilir, hiçbir şey
/// yazılmaz, girdi kalır.
#[test]
fn liste_kapisi_cakisma_onizlemesinden_sonra_denetlenir() {
    let mut h = Hat::yeni("liste-kapi-sirasi");
    h.pc.sunulan_yetenekler = vec![];
    let v3 = V3Degisikligi { simge: Alan::Deger("ev".into()), ekler: Alan::Deger(vec![ek(1)]), ..Default::default() };
    let a = atilip_v3e_gecilen(&mut h, v3);
    let k = h.pc.disaridan_degistir(&a, |k| k.v3.simge = Some("is".into()));
    h.pc_degisti(k);
    let s = h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).unwrap();
    assert!(!s.uygulandi && s.cakisan == ["simge"] && !s.onay.is_empty(), "önce önizleme: {s:?}");
    match h.c.ertelenen_geri_al_onayli("i_v3".into(), s.onay.clone()) {
        Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("liste_birlesimi"), "{mesaj}"),
        s => panic!("kapı yazımı engellemeli: {s:?}"),
    }
    h.pompala();
    assert!(depo(&h).kuyruk().unwrap().is_empty(), "kuyruğa girmedi");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    let pc_a = &h.pc.d.kayitlar[&a];
    assert_eq!((pc_a.v3.simge.as_deref(), pc_a.v3.ekler.is_empty()), (Some("is"), true));
}

/// Madde 6: servis `liste_birlesimi`'ni sunmuyorsa (kesişimde yok) bağlı kipte liste değişikliğinin geri alınması
/// açık nedenle reddedilir, kuyruğa girmez, ertelenmez, girdi kalır. Tekil alan değişikliği etkilenmez. Yerel kipte
/// kısıt yoktur. İstemci `hello`'da yeteneği ister; sunulunca `baglanti_yetenekleri`'nde görünür.
#[test]
fn liste_birlesimi_sunulmazsa_liste_degisikligi_kapali() {
    let mut h = Hat::yeni("liste-kapi");
    h.pc.sunulan_yetenekler = vec![];
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    let istenen = vec!["bildirim_yolu".to_string(), "liste_birlesimi".to_string()];
    assert_eq!(h.pc.hello_yetenekleri.last(), Some(&Some(istenen)), "istemci ister");
    assert!(h.c.baglanti_yetenekleri().unwrap().yetenekler.is_empty());
    for s in [
        h.c.ertelenen_geri_al("i_v3".into()).map(|_| ()),
        h.c.ertelenen_geri_al_denetimli("i_v3".into(), false).map(|_| ()),
    ] {
        match s {
            Err(CekirdekHatasi::GecersizDurum { mesaj }) => assert!(mesaj.contains("liste_birlesimi"), "{mesaj}"),
            s => panic!("{s:?}"),
        }
    }
    h.pompala();
    assert!(depo(&h).kuyruk().unwrap().is_empty(), "kuyruğa girmedi");
    assert_eq!(h.c.ret_listesi().unwrap().len(), 1, "girdi kaldı");
    assert!(h.pc.d.kayitlar[&a].v3.ekler.is_empty());

    // Yerel kipte kısıt yok.
    h.c.baglantiyi_kopar().unwrap();
    h.pompala();
    assert_eq!(h.c.kip().unwrap(), CalismaKipi::Yerel);
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(1)]);

    // Tekil alan: kapı yok.
    let mut h = Hat::yeni("liste-kapi-tekil");
    h.pc.sunulan_yetenekler = vec![];
    let a = atilip_v3e_gecilen(&mut h, V3Degisikligi { simge: Alan::Deger("ev".into()), ..Default::default() });
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.simge.as_deref(), Some("ev"));

    // Sunulunca açık.
    let mut h = Hat::yeni("liste-kapi-acik");
    let a = atilip_v3e_gecilen(&mut h, ekler(vec![ek(1)]));
    assert_eq!(h.c.baglanti_yetenekleri().unwrap().yetenekler, ["liste_birlesimi"]);
    assert!(h.c.ertelenen_geri_al("i_v3".into()).unwrap());
    h.pompala();
    assert_eq!(h.pc.d.kayitlar[&a].v3.ekler, vec![ek(1)]);
}

/// Madde 4: servisin kalıcı reddinin kuralı (v3 `islem_sonucu.kural`) ret listesine geçer; bilinmeyen ad da olduğu
/// gibi gelir (arayüz bilinmeyende genel metne düşer). Kuralsız rette `None`.
#[test]
fn servisin_ret_kurali_ret_listesinde() {
    for (ad, kural) in [("liste-kural-ek", Some("ek_siniri")), ("liste-kural-bilinmeyen", Some("gelecekte_bir_kural2")), ("liste-kuralsiz", None)] {
        let mut h = Hat::yeni(ad);
        let a = kurulum(&mut h);
        let r = h.pc.d.kayitlar[&a].revizyon;
        h.kopar();
        match kural {
            Some(k) => h.pc.liste_reddi = Some(k.into()),
            None => {
                h.pc.gecersiz.insert(a.clone());
            }
        }
        kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])));
        h.sureci_oldur_ve_ac();
        h.baglan();
        let ret = h.c.ret_listesi().unwrap();
        assert_eq!(ret.len(), 1, "{ret:?}");
        assert_eq!(ret[0].kural.as_deref(), kural, "{ad}");
        let neden = if kural.is_some() { KuyrukRetNedeni::TutarsizKayit } else { KuyrukRetNedeni::GecersizIslem };
        assert_eq!(ret[0].neden, neden);
        assert!(ret[0].v3_degisikligi.is_some(), "işlem metni kuralla da okunur");
        assert!(kayit(&h, &a).v3.ekler.is_empty(), "iyimser hal geri alındı");
    }
}

/// Madde 5: servis liste tabanını kuramayıp "yalnız ekle" yaptıysa (`korunan_alanlar`'da liste alanı) kayıt
/// görünümü "çıkarma uygulanmadı" der; kalıcıdır (süreç ölse de), kayıt yeniden değişince kalkar. Listesi
/// korunmayan sonraki başarılı sonuç işareti siler.
#[test]
fn cikarma_uygulanmadi_isareti() {
    let mut h = Hat::yeni("liste-korunan");
    let a = kurulum(&mut h);
    let r = h.pc.d.kayitlar[&a].revizyon;
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, r, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.gozlemci.al();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    assert!(h.gozlemci.al().iter().any(|d| d.tumu || d.kayitlar.contains(&a)), "kayıt değişti");
    h.sureci_oldur_ve_ac();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"], "kalıcı");
    assert!(h.c.liste(ajanda_cekirdek::kopru::tipler::ListeSorgusu {
        sekme: ajanda_cekirdek::kopru::tipler::Sekme::Tarihsiz,
        kapalilar_dahil: true
    })
    .unwrap()
    .iter()
    .any(|g| g.kayit.kayit_id == a && g.cikarma_uygulanmadi == ["ekler"]));
    // Kayıt PC'de yeniden değişti: işaret kalkar.
    h.baglan();
    let k = h.pc.disaridan_degistir(&a, |k| k.baslik = "A (PC)".into());
    h.pc_degisti(k);
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());

    // Listesi korunmayan sonraki sonuç işareti siler.
    let mut h = Hat::yeni("liste-korunan-silinir");
    let a = kurulum(&mut h);
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, h.pc.d.kayitlar[&a].revizyon, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    h.pc.liste_korunani = false;
    h.c.duzenle(a.clone(), None, govde("A2", None)).unwrap();
    h.pompala();
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());

    // Tam telafi (başka depo) işaretleri siler: revizyonları artık güvenilmez.
    let mut h = Hat::yeni("liste-korunan-tam");
    let a = kurulum(&mut h);
    h.kopar();
    h.pc.liste_korunani = true;
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, h.pc.d.kayitlar[&a].revizyon, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    h.kopar();
    h.pc.d.depo_id = "d_liste_yeni".into();
    h.baglan();
    assert_eq!(h.pc.son_welcome_tam, Some(true));
    assert!(gorunum(&h, &a).cikarma_uygulanmadi.is_empty());
}

/// Gönderim kapısının kurulumu: bağlantı yetenekli serviste kopar, `satirlar` kuyruğa girer (yetenekli serviste
/// kuyruğa girmiş gibi; süreç yeniden açılır, bilinen servis yetenekli: hiçbiri ertelenmiş değil). Servis yeteneği
/// bırakır (v3, `liste_birlesimi` kesişimde yok), yeniden bağlanılır. Döner: bağlanmadan önceki uygulanan sayısı.
fn yeteneksizde_baglan(h: &mut Hat, satirlar: &[(&str, &AjandaIslem)]) -> usize {
    h.kopar();
    for (islem_id, islem) in satirlar {
        kuyruga_yaz(h, islem_id, islem);
    }
    h.sureci_oldur_ve_ac();
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (satirlar.len() as i32, 0), "bilinen servis yetenekli");
    h.pc.sunulan_yetenekler = vec![];
    let once = h.pc.uygulanan.len();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    once
}

/// Gönderim kapısı: yetenekli serviste kuyruğa girmiş liste değişikliği (`ekler`) servis v3 ama `liste_birlesimi`'ni
/// sunmuyorken gitmez ("yerine geç" olurdu), ertelenir: kuyrukta kalır, yollanmaz, denemesi artmaz, ret listesine
/// gitmez; `ertelenen_islem`, `baglanti_yetenekleri().ertelenen` ve kayıt işareti onu sayar, yeniden başlatmada da
/// (`meta.servis_yetenekleri`). Arkasındaki aynı kaydın `sil`'i öne geçmez (R2); başka kaydın işlemi gider. Servis
/// yetenek kazanınca kaydın satırları özgün sırayla, aynı kimlikle gider.
#[test]
fn yeteneksiz_v3_serviste_liste_guncellemesi_tutulur_yetenek_gelince_gider() {
    let mut h = Hat::yeni("liste-gonderim-tutulur");
    let a = kurulum(&mut h);
    let b = h.c.ekle(govde("B", None), GirdiYolu::Elle).unwrap();
    h.pompala();
    let (ra, rb) = (h.pc.d.kayitlar[&a].revizyon, h.pc.d.kayitlar[&b].revizyon);
    assert_eq!(depo(&h).meta_oku("servis_yetenekleri").unwrap().as_deref(), Some(r#"["liste_birlesimi"]"#));
    // Yetenekli dönemde kuyruğa girer: liste satırı doğrudan (köprüde liste düzenleyen form yok), arkasındaki
    // `sil` ve başka kaydın düzenlemesi köprünün yollarından. Doğrudan yazılan satır görünen kopyayı yenilemez;
    // köprünün `sil`'i kaydı sunucu hali + kuyruktan yeniden hesaplar (gerçek akışta her satır böyle girer).
    h.kopar();
    kuyruga_yaz(&h, "i_liste", &yalniz_v3(&a, ra, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.c.sil(a.clone()).unwrap();
    h.c.duzenle(b.clone(), None, govde("B2", None)).unwrap();
    let kimlikler: Vec<String> = depo(&h).kuyruk().unwrap().into_iter().map(|s| s.islem_id).collect();
    let [i_liste, i_sil, i_b] = <[String; 3]>::try_from(kimlikler).expect("üç satır");
    assert_eq!(i_liste, "i_liste");
    let b_json = &kuyruk_json(&h)[2];
    assert_eq!((b_json["islem"].as_str(), b_json["temel_revizyon"].as_i64()), (Some("guncelle"), Some(rb)), "{b_json}");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (3, 0), "bilinen servis yetenekli");
    h.pc.sunulan_yetenekler = vec![];
    let once = h.pc.uygulanan.len();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    assert_eq!(h.pc.uygulanan[once..], [i_b], "yalnız başka kaydın işlemi gitti");
    let pc_a = &h.pc.d.kayitlar[&a];
    assert!(pc_a.v3.ekler.is_empty() && !pc_a.silindi, "liste ve arkasındaki sil gitmedi");
    assert_eq!(h.pc.d.kayitlar[&b].baslik, "B2");
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.iter().map(|s| s.islem_id.as_str()).collect::<Vec<_>>(), [i_liste.as_str(), i_sil.as_str()]);
    assert!(kuyruk.iter().all(|s| s.deneme == 0 && !s.yollandi), "yollanmadı, denemesiz");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 2, 0), "kuyruk boş görünür; ikisi ertelenen");
    assert_eq!(h.c.baglanti_yetenekleri().unwrap().ertelenen, 1, "liste değişikliği taşıyan bir işlem");
    let g = gorunum(&h, &a);
    assert_eq!((g.kayit.v3.ekler.clone(), g.kayit.silindi, g.bekleyen, g.ertelenen), (vec![ek(1)], true, false, true), "iyimser hal");
    assert_eq!(depo(&h).meta_oku("servis_yetenekleri").unwrap().as_deref(), Some("[]"));

    // Yeniden başlatma: bilinen yetenekler meta'da; sayılar ve işaret aynı, yeteneksiz serviste yine gitmez.
    h.kopar();
    h.sureci_oldur_ve_ac();
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (0, 2));
    assert!(gorunum(&h, &a).ertelenen);
    let once = h.pc.uygulanan.len();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.uygulanan.len(), once);

    // Servis yetenek kazandı: sırayla, aynı kimlikle gider.
    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.uygulanan[once..], [i_liste.as_str(), i_sil.as_str()]);
    let pc_a = &h.pc.d.kayitlar[&a];
    assert_eq!((pc_a.v3.ekler.clone(), pc_a.silindi), (vec![ek(1)], true));
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 0));
    assert!(!gorunum(&h, &a).ertelenen);
    assert_eq!(depo(&h).meta_oku("servis_yetenekleri").unwrap().as_deref(), Some(r#"["liste_birlesimi"]"#));
}

/// Gönderim kapısında karma satır bölünür: liste dışı kısmı (başlık ve tekil v3 alanı) aynı `islem_id`'yle yerinde
/// gider, liste kalanı aynı `temel_revizyon`'la yeni kimlikle arkasında ertelenir; kayıt iki değişikliğiyle görünür.
/// Servis yetenek kazanınca kalan da gider.
#[test]
fn yeteneksiz_v3_serviste_karma_guncellemenin_liste_disi_kismi_bolunup_gider() {
    let mut h = Hat::yeni("liste-gonderim-bolme");
    let a = kurulum(&mut h);
    let r = h.pc.d.kayitlar[&a].revizyon;
    let karma = AjandaIslem::Guncelle {
        kayit_id: a.clone(),
        temel_revizyon: r,
        degisiklik: AjandaDegisiklik {
            baslik: Some("A2".into()),
            v3: V3Degisikligi { simge: Alan::Deger("ev".into()), ekler: Alan::Deger(vec![ek(1)]), ..Default::default() },
            ..Default::default()
        },
    };
    let once = yeteneksizde_baglan(&mut h, &[("i_karma", &karma)]);
    assert_eq!(h.pc.uygulanan[once..], ["i_karma"], "liste dışı kısım aynı kimlikle gitti");
    let pc_a = &h.pc.d.kayitlar[&a];
    assert_eq!((pc_a.baslik.as_str(), pc_a.v3.simge.as_deref()), ("A2", Some("ev")));
    assert!(pc_a.v3.ekler.is_empty(), "liste gitmedi");
    let kuyruk = depo(&h).kuyruk().unwrap();
    assert_eq!(kuyruk.len(), 1, "{kuyruk:?}");
    let kalan_id = kuyruk[0].islem_id.clone();
    assert_ne!(kalan_id, "i_karma");
    assert_eq!((kuyruk[0].deneme, kuyruk[0].yollandi), (0, false));
    let kalan: serde_json::Value = serde_json::from_str(&kuyruk[0].islem_json).unwrap();
    assert_eq!((kalan["islem"].as_str(), kalan["temel_revizyon"].as_i64()), (Some("guncelle"), Some(r)), "{kalan}");
    let alanlar: Vec<&String> = kalan["degisiklik"].as_object().unwrap().keys().collect();
    assert_eq!(alanlar, ["ekler"], "kalan yalnız liste");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 1, 0));
    let g = gorunum(&h, &a);
    assert_eq!(
        (g.kayit.baslik.as_str(), g.kayit.v3.simge.as_deref(), g.kayit.v3.ekler.clone(), g.bekleyen, g.ertelenen),
        ("A2", Some("ev"), vec![ek(1)], false, true)
    );

    h.kopar();
    h.pc.sunulan_yetenekler = vec!["liste_birlesimi".into()];
    let once = h.pc.uygulanan.len();
    h.baglan();
    assert_eq!(h.pc.uygulanan[once..], [kalan_id]);
    let pc_a = &h.pc.d.kayitlar[&a];
    assert_eq!((pc_a.baslik.as_str(), pc_a.v3.simge.as_deref(), pc_a.v3.ekler.clone()), ("A2", Some("ev"), vec![ek(1)]));
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    assert_eq!(&kayit(&h, &a), pc_a);
}

/// Gönderim kapısında tutulan liste değişikliğini kullanıcı atar (`ertelenenleri_at`): ret listesine işaretli geçer
/// (sessizce kaybolmaz), arkasında sırası tutulan `sil` bu serviste hemen gider, liste servise hiç gitmez.
#[test]
fn yeteneksiz_v3_serviste_ertelenen_liste_degisikligi_atilir() {
    let mut h = Hat::yeni("liste-gonderim-at");
    let a = kurulum(&mut h);
    let liste = yalniz_v3(&a, h.pc.d.kayitlar[&a].revizyon, ekler(vec![ek(1)]));
    let sil = AjandaIslem::Sil { kayit_id: a.clone() };
    yeteneksizde_baglan(&mut h, &[("i_liste", &liste), ("i_sil", &sil)]);
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem), (0, 2));
    assert!(!h.pc.d.kayitlar[&a].silindi);

    assert_eq!(h.c.ertelenenleri_at(Some(a.clone())).unwrap(), 1);
    h.pompala();
    let ret = h.c.ret_listesi().unwrap();
    assert_eq!(ret.len(), 1, "{ret:?}");
    assert_eq!(ret[0].islem_id, "i_liste");
    assert_eq!(ret[0].neden, KuyrukRetNedeni::TeslimEdilemedi);
    assert!(ret[0].ertelenen_atildi && !ret[0].ulasmis_olabilir);
    assert_eq!(ret[0].v3_degisikligi.as_ref().map(|o| o.konan.ekler.clone()), Some(vec![ek(1)]));
    let pc_a = &h.pc.d.kayitlar[&a];
    assert!(pc_a.silindi, "serbest kalan sil gitti");
    assert!(pc_a.v3.ekler.is_empty(), "atılan liste servise gitmedi");
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 1));
    assert_eq!(h.c.baglanti_yetenekleri().unwrap().ertelenen, 0);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
}

/// `ekle` gönderim kapısından geçer: yeni kaydın tam halidir (tabanı yok; servisin birleştireceği eşzamanlı
/// değişiklik olamaz, kayıt PC'de varsa `kimlik_cakisiyor`), listeleriyle bütün ve aynı kimlikle gider.
#[test]
fn yeteneksiz_v3_serviste_listeli_ekle_gider() {
    let mut h = Hat::yeni("liste-gonderim-ekle");
    kurulum(&mut h);
    let ekle = AjandaIslem::Ekle {
        kayit_id: "k_liste".into(),
        govde: govde("Listeli", None),
        v3: V3Alanlari { ekler: vec![ek(1)], ..Default::default() },
        girdi_yolu: GirdiYolu::Elle,
    };
    let once = yeteneksizde_baglan(&mut h, &[("i_ekle", &ekle)]);
    assert_eq!(h.pc.uygulanan[once..], ["i_ekle"], "bütün, aynı kimlikle");
    assert_eq!(h.pc.d.kayitlar["k_liste"].v3.ekler, vec![ek(1)]);
    assert!(depo(&h).kuyruk().unwrap().is_empty());
    let d = h.c.baglanti_durumu().unwrap();
    assert_eq!((d.kuyrukta, d.ertelenen_islem, d.ret_listesinde), (0, 0, 0));
    let g = gorunum(&h, "k_liste");
    assert_eq!((g.kayit.v3.ekler.clone(), g.bekleyen, g.ertelenen), (vec![ek(1)], false, false));
}

/// Yedek geçişi (Kol B'nin biçim 3 ret yedeğiyle, `motor/aktarma.rs`): ret satırının `islem_json`'undaki dilim 4 ve
/// C1/L7 anahtarları (`ret_kurali`, `atma_tabani`, `atma_sonrasi`) yedekten bayt bayt geçer; yeni telefonda
/// `RetGirdisi.kural` ve `v3_degisikligi` aynı okunur, atma tabanı geri almada kullanılır (liste birleşir).
///
/// Meta `liste_korunani` ve `servis_yetenekleri` yedeğe girmez (belgede yoktur) ve içe aktarma hedefin meta'sına
/// dokunmaz. Bu güvenlidir: `liste_korunani` yalnız gösterim işaretidir, bağlı kipte sunucu revizyonuna bağlıdır
/// (başka telefonda ya da başka depoda anlamsızdır; yerel kipte hiç gösterilmez); `servis_yetenekleri` bir sonraki
/// `welcome`'da yenilenir (yoksa bilinmiyor sayılır: liste ertelemesi yok, gönderim bağlantının kendi ölçüsüyle).
#[test]
fn liste_ret_izleri_yedekten_gecer_meta_isaretleri_yedege_girmez() {
    let mut h = Hat::yeni("liste-yedek-a");
    let a = kurulum(&mut h);
    // 1. Atılan liste değişikliği (atma izi): v2 serviste ertelenir, kullanıcı atar; servis v3'e döner.
    h.kopar();
    h.pc.surum_kumesi(&[2]);
    let r = h.pc.d.kayitlar[&a].revizyon;
    kuyruga_yaz(&h, "i_v3", &yalniz_v3(&a, r, ekler(vec![ek(3)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.c.ertelenenleri_at(None).unwrap(), 1);
    h.kopar();
    h.pc.surum_kumesi(&[2, 3]);
    h.zaman.ilerlet(SAAT);
    h.baglan();
    assert!(h.canli_mi());
    assert_eq!(h.pc.acilislar.last(), Some(&("hello", 3)));
    // 2. Servisin kurallı kalıcı reddi (`ret_kurali`).
    h.kopar();
    h.pc.liste_reddi = Some("ek_siniri".into());
    let r = h.pc.d.kayitlar[&a].revizyon;
    kuyruga_yaz(&h, "i_kural", &yalniz_v3(&a, r, ekler(vec![ek(1)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert!(h.canli_mi());
    // 3. "Çıkarma uygulanmadı" işareti (meta `liste_korunani`).
    h.kopar();
    h.pc.liste_reddi = None;
    h.pc.liste_korunani = true;
    let r = h.pc.d.kayitlar[&a].revizyon;
    kuyruga_yaz(&h, "i_korunan", &yalniz_v3(&a, r, ekler(vec![ek(2)])));
    h.sureci_oldur_ve_ac();
    h.baglan();
    assert!(h.canli_mi());
    h.pc.liste_korunani = false;
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);
    assert_eq!(kayit(&h, &a).v3.ekler, vec![ek(2)]);

    let retler = h.c.ret_listesi().unwrap();
    assert_eq!(retler.len(), 2, "{retler:?}");
    let atilan = retler.iter().find(|g| g.ertelenen_atildi).expect("atılan girdi").clone();
    let kuralli = retler.iter().find(|g| g.kural.is_some()).expect("kurallı girdi").clone();
    assert_eq!(kuralli.kural.as_deref(), Some("ek_siniri"));
    let ozet = |l: Vec<AjandaEki>| ajanda_cekirdek::kopru::tipler::V3DegisiklikOzeti {
        konan: V3Alanlari { ekler: l, ..Default::default() },
        kaldirilan: vec![],
    };
    assert_eq!(kuralli.v3_degisikligi, Some(ozet(vec![ek(1)])));
    assert_eq!(atilan.v3_degisikligi, Some(ozet(vec![ek(3)])));
    let liste_korunani = depo(&h).meta_oku("liste_korunani").unwrap();
    let servis_yetenekleri = depo(&h).meta_oku("servis_yetenekleri").unwrap();
    assert!(liste_korunani.is_some());
    assert_eq!(servis_yetenekleri.as_deref(), Some(r#"["liste_birlesimi"]"#));

    // Dışa aktarma: iki girdi de biçim 3 öğesi; satır metinleri anahtarlarıyla belgede, meta anahtarları yok.
    let d = h.c.disa_aktar().unwrap();
    assert_eq!((d.ret_yedekte, d.ret_listesinde, d.bicim_surumu), (2, 0, 3));
    let belge: serde_json::Value = serde_json::from_str(&d.belge).unwrap();
    let oge_metni = |id: &str| -> serde_json::Value {
        let o = belge["retler"].as_array().unwrap().iter().find(|o| o["islem_id"] == id).expect("ret öğesi");
        serde_json::from_str(o["islem_json"].as_str().expect("islem_json")).unwrap()
    };
    assert_eq!(oge_metni(&kuralli.islem_id)["ret_kurali"], "ek_siniri");
    let atma = oge_metni(&atilan.islem_id);
    assert!(atma["atma_tabani"].is_object() && atma["atma_sonrasi"].is_object(), "{atma}");
    assert!(!d.belge.contains("liste_korunani") && !d.belge.contains("servis_yetenekleri"), "meta yedeğe girmez");

    // Aynı telefona geri içe aktarma: hiçbir şey yinelenmez, meta (işaret ve yetenekler) dokunulmadan kalır.
    assert!(h.ice_aktar_onayla(&d.belge).uygulandi);
    assert_eq!(h.c.ret_listesi().unwrap().len(), 2);
    assert_eq!(depo(&h).meta_oku("liste_korunani").unwrap(), liste_korunani);
    assert_eq!(depo(&h).meta_oku("servis_yetenekleri").unwrap(), servis_yetenekleri);
    assert_eq!(gorunum(&h, &a).cikarma_uygulanmadi, ["ekler"]);

    // Yeni telefon (yerel kip): satırlar bayt bayt, girdiler aynı okunur; meta anahtarları yok.
    let mut b = Hat::yeni("liste-yedek-b");
    assert_eq!(b.c.kip().unwrap(), CalismaKipi::Yerel);
    assert!(b.ice_aktar_onayla(&d.belge).uygulandi);
    let satirlar = |h: &Hat| {
        let mut l: Vec<(String, String, String, String, i64)> = depo(h)
            .ret_listesi()
            .unwrap()
            .into_iter()
            .map(|r| (r.islem_id, r.kayit_id, r.islem_json, r.neden, r.ts_ms))
            .collect();
        l.sort();
        l
    };
    assert_eq!(satirlar(&b), satirlar(&h), "islem_json ve neden bayt bayt");
    let sirali = |mut l: Vec<ajanda_cekirdek::kopru::tipler::RetGirdisi>| {
        l.sort_by(|x, y| x.islem_id.cmp(&y.islem_id));
        l
    };
    assert_eq!(sirali(b.c.ret_listesi().unwrap()), sirali(retler.clone()), "kural ve v3 özeti aynı okunur");
    assert_eq!(depo(&b).meta_oku("liste_korunani").unwrap(), None);
    assert_eq!(depo(&b).meta_oku("servis_yetenekleri").unwrap(), None);
    assert!(gorunum(&b, &a).cikarma_uygulanmadi.is_empty(), "yerel kipte işaret yok");
    assert_eq!(kayit(&b, &a).v3.ekler, vec![ek(2)]);

    // Atma tabanı (boş liste) yedekten geldi: atılan liste şimdiki listeyle birleşir (taban yitseydi birleşmez,
    // şimdiki öğe çıkacağı için onay isterdi).
    let s = b.c.ertelenen_geri_al_denetimli(atilan.islem_id.clone(), false).unwrap();
    assert!(s.uygulandi && s.cakisan.is_empty() && s.birlesen == ["ekler"] && s.cikan_ekler.is_empty(), "{s:?}");
    assert_eq!(kayit(&b, &a).v3.ekler, vec![ek(2), ek(3)]);

    // `servis_yetenekleri` ilk `welcome`'da yenilenir.
    b.eslestir();
    assert!(b.canli_mi());
    assert_eq!(depo(&b).meta_oku("servis_yetenekleri").unwrap().as_deref(), Some(r#"["liste_birlesimi"]"#));
    assert_eq!(b.pc.d.kayitlar[&a].v3.ekler, vec![ek(2), ek(3)]);
}
