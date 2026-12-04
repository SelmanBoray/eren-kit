/**
 * `turne-gorunum.json`'un örnekleri ve beklenen sonuçları. Beklenenler burada elle yazılır (şemadan hesaplanmaz);
 * `test/turne-vektor.test.ts` şemanın bunlarla aynı karara vardığını sınar.
 */
import { gorunumTanimlari, TURNE_GORUNUM_SEMALARI } from "../../src/index.ts";

type J = Record<string, unknown>;
export type GorunumOrnegi = { ad: string; sema: string; tam_ornek: boolean; govde: J; beklenen: unknown; kati_gecerli: boolean };

const SAAT = 3_600_000;
const GUN_BAS_3 = Date.UTC(2026, 11, 2, 21); // 2026-12-03 00:00, Europe/Istanbul
const GUN_BAS_2 = GUN_BAS_3 - 24 * SAAT;
const GUN_BAS_1 = GUN_BAS_2 - 24 * SAAT;
const SIMDI = Date.UTC(2026, 11, 3, 9);

const TANIM = gorunumTanimlari(false);

function beklenen(sema: string, d: { okunur?: boolean; bozuk?: string[]; yok?: string[] }): unknown {
  if (!(TURNE_GORUNUM_SEMALARI as readonly string[]).includes(sema)) return { bilinen: false };
  const bolumler = Object.keys(TANIM[sema as keyof typeof TANIM].bolumler);
  return {
    bilinen: true,
    okunur: d.okunur ?? true,
    bolumler: Object.fromEntries(bolumler.map((b) => [b, d.bozuk?.includes(b) ? "bozuk" : d.yok?.includes(b) ? "yok" : "gecerli"])),
  };
}

const bosHalka = (bas: number, simdi: number | null): J => ({
  bas_ms: bas,
  bit_ms: bas + 24 * SAAT,
  simdi_ms: simdi,
  izler: [],
  el_almalar: [],
  isler: [],
  uykular: [],
  odaklar: [],
  sarj: [],
  adim_saatleri: [],
  kapsam: [],
});

const doluGun = (): J => ({
  tarih: "2026-12-03",
  dilim: "Europe/Istanbul",
  tamamlandi: false,
  bos: false,
  baslik: "Sabah sakin, öğleye doğru uzun bir odak.",
  paragraflar: [
    "Güne 06.50'de başladın; ilk saat telefon çoğunlukla sessizdi.",
    "09.00 ile 11.40 arasında PC'de kesintisiz çalıştın; bu haftanın en uzun odağı.",
  ],
  kenar_notu: "iyi bir başlangıç",
  halka: {
    bas_ms: GUN_BAS_3,
    bit_ms: GUN_BAS_3 + 24 * SAAT,
    simdi_ms: SIMDI,
    izler: [
      { cihaz: "telefon", dilimler: [[430, 445, "sosyal"], [612, 640, "izle"]] },
      { cihaz: "pc", dilimler: [[540, 700, "calisma"]] },
    ],
    el_almalar: [430, 612, 705],
    isler: [
      { dk: 615, baslik: "Faturayı öde", kesin: true },
      { dk: 700, baslik: "Rapor taslağı", kesin: false },
    ],
    uykular: [{ bas_dk: 0, bit_dk: 410, guven: "orta" }],
    odaklar: [[540, 700]],
    sarj: [[0, 400]],
    adim_saatleri: [[7, 320], [9, 900], [11, 1500]],
    kapsam: [
      { kaynak: "telefon", araliklar: [[0, 720]] },
      { kaynak: "pc", araliklar: [[480, 720]] },
    ],
  },
  kocanlar: [
    { anahtar: "ekran", etiket: "Ekran", deger: "43 dk", yaklasik: false },
    { anahtar: "adim", etiket: "Adım", deger: "2 720", alt: "dün bu saatte 2 100", yaklasik: false },
    { anahtar: "uyku", etiket: "Uyku", deger: "6 sa 50 dk", yaklasik: true },
  ],
  plan: {
    satirlar: [
      { baslik: "Faturayı öde", tur: "is", durum: "bitti", plan_saat: "10:00", bitis_saat: "10:15", fark_dk: 15, erteleme: 0 },
      { baslik: "Yürüyüş", tur: "aliskanlik", durum: "kaldi", plan_saat: "18:00", erteleme: 1 },
    ],
    ozet: "İki plandan biri bitti, biri akşama kaldı.",
  },
  kadro: [
    { ad: "YouTube", cihaz: "telefon", kategori: "izle", dk: 28 },
    { ad: "Visual Studio Code", cihaz: "pc", kategori: "calisma", dk: 160 },
  ],
  repertuvar: [{ ad: "Bir belgesel kanalı", kategori: "izle", dk: 28 }],
});

const bosGun = (): J => ({
  tarih: "2026-12-02",
  dilim: "Europe/Istanbul",
  tamamlandi: true,
  bos: true,
  baslik: "Bu gün için veri yok.",
  paragraflar: [],
  halka: bosHalka(GUN_BAS_2, null),
  kocanlar: [],
  plan: null,
  kadro: [],
  repertuvar: [],
});

const bitenGun = (): J => ({
  ...doluGun(),
  tarih: "2026-12-01",
  tamamlandi: true,
  baslik: "Uzun bir gün: üç iş bitti, akşam erken uyudun.",
  kenar_notu: undefined,
  halka: { ...(doluGun().halka as J), bas_ms: GUN_BAS_1, bit_ms: GUN_BAS_1 + 24 * SAAT, simdi_ms: null },
});

const hafta = (): J => ({
  baslangic: "2026-11-30",
  bitis: "2026-12-06",
  ad: { baslik: "Odaklı bir hafta", alt: "PC'de geçen süre geçen haftadan %20 fazla" },
  gunler: ["2026-11-30", "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06"].map((tarih, i) =>
    i < 2 ? { tarih, bos: false, ekran_dk: 160 + i * 20, biten_is: 2 + i, adim: 5200 + i * 300, uyku_dk: 430 } : i === 2 ? { tarih, bos: true } : i === 3 ? { tarih, bos: false, ekran_dk: 43, adim: 2720 } : { tarih, bos: true },
  ),
  sayilar: [
    { anahtar: "ekran", etiket: "Ekran", deger: "6 sa 23 dk", onceki: "7 sa 10 dk" },
    { anahtar: "is", etiket: "Biten iş", deger: "5" },
  ],
  en_verimli_gun: "2026-12-01",
  en_hareketli_gun: null,
});

const genel = (): J => ({
  kategoriler: [
    { kod: "sosyal", ad: "Sosyal" },
    { kod: "izle", ad: "İzle" },
    { kod: "oku", ad: "Oku" },
    { kod: "calisma", ad: "Çalışma" },
  ],
  rekorlar: [{ metin: "Bu ayın en uzun odağı: 2 sa 40 dk.", tarih: "2026-12-03", yeni: true }],
  seriler: [{ etiket: "Her gün 5 000 adım", guncel: 3, en_uzun: 11, bugun: false }],
  notlar: {
    ogreniyor: { eldeki_gun: 9, gereken_gun: 14 },
    metin: "Suflör senin günlerini tanımaya devam ediyor.",
    liste: [{ baslik: "Sabahlar sakin", metin: "Hafta içi ilk saat telefona az dokunuyorsun.", dayanak: "son 9 günün 7'si" }],
  },
  kaynaklar: [
    { kaynak: "kullanim", ad: "Ekran kullanımı", grup: "telefon", hal: "calisiyor", son_veri_ms: SIMDI - 600_000 },
    { kaynak: "pc", ad: "PC", grup: "pc", hal: "ulasilamiyor", son_veri_ms: SIMDI - 2 * SAAT },
    { kaynak: "steam", ad: "Steam", grup: "hesap", hal: "giris_gerekli" },
  ],
});

const madde = (anahtar: string, grup: string, cumle: string, ek: J = {}): J => ({
  anahtar,
  tur: "yer.ziyaret",
  grup,
  cumle,
  dayanak_metni: "son 30 günde 6 kez",
  hal: "taze",
  isaret: "yok",
  ilk_gun: "2026-11-02",
  son_gecis_gun: "2026-12-02",
  cetele: [true, false, true, true],
  ...ek,
});

const ezberDolu = (): J => ({
  hesap_ms: SIMDI - SAAT,
  gruplar: [
    { kod: "yerler", ad: "Yerler" },
    { kod: "aliskanliklar", ad: "Alışkanlıklar" },
  ],
  maddeler: [
    madde("yer:spor-salonu", "yerler", "Salı ve perşembe akşamları spor salonuna gidiyorsun."),
    madde("aliskanlik:okuma", "aliskanliklar", "Yatmadan önce yarım saat okuyorsun.", { tur: "aliskanlik", isaret: "dogru", alt_satir: "en çok çarşamba" }),
  ],
  eskiler: [madde("yer:kutuphane", "yerler", "Cumartesileri kütüphaneye gidiyordun.", { hal: "eski" })],
  eren_notlari: [{ metin: "Bu hafta okuma saatin biraz kaydı; belki ekranı erken kapatmak işe yarar.", tarih: "2026-12-02", tur: "oneri" }],
});

export function gorunumOrnekleri(): GorunumOrnegi[] {
  const o: GorunumOrnegi[] = [];
  const ek = (ad: string, sema: string, govde: J, d: { okunur?: boolean; bozuk?: string[]; yok?: string[]; kati?: boolean; tam?: boolean } = {}) =>
    o.push({ ad, sema, tam_ornek: d.tam ?? false, govde: JSON.parse(JSON.stringify(govde)) as J, beklenen: beklenen(sema, d), kati_gecerli: d.kati ?? true });

  ek("kulis-gun-1 dolu gün (tam örnek)", "kulis-gun-1", doluGun(), { tam: true });
  ek("kulis-gun-1 boş gün (tam örnek)", "kulis-gun-1", bosGun(), { tam: true, yok: ["kenar_notu"] });
  ek("kulis-gun-1 biten gün (tam örnek)", "kulis-gun-1", bitenGun(), { tam: true, yok: ["kenar_notu"] });
  ek("kulis-hafta-1 (tam örnek)", "kulis-hafta-1", hafta(), { tam: true });
  ek("kulis-genel-1 (tam örnek)", "kulis-genel-1", genel(), { tam: true });
  ek("ezber-1 öğreniyor (tam örnek)", "ezber-1", { hesap_ms: null, ogreniyor: { eldeki_gun: 4, gereken_gun: 14 }, gruplar: [], maddeler: [], eskiler: [], eren_notlari: [] }, { tam: true });
  ek("ezber-1 dolu (tam örnek)", "ezber-1", ezberDolu(), { tam: true, yok: ["ogreniyor"] });

  const g = doluGun();
  const halka = g.halka as J;
  ek("halka 26 saati aşıyor", "kulis-gun-1", { ...g, halka: { ...halka, bit_ms: GUN_BAS_3 + 26 * SAAT + 1 } }, { bozuk: ["halka"], kati: false });
  ek("halka dilimi ters (bas_dk ≥ bit_dk)", "kulis-gun-1", { ...g, halka: { ...halka, odaklar: [[700, 540]] } }, { bozuk: ["halka"], kati: false });
  ek("halka dakikası 1 560'ı aşıyor", "kulis-gun-1", { ...g, halka: { ...halka, el_almalar: [1561] } }, { bozuk: ["halka"], kati: false });
  ek("halkada uygulama adı (alıcı yok sayar, üretici reddeder)", "kulis-gun-1", { ...g, halka: { ...halka, izler: [{ cihaz: "telefon", dilimler: [[430, 445, "sosyal"]], uygulama: "com.ornek.sosyal" }] } }, { kati: false });
  ek("kocanlar 7", "kulis-gun-1", { ...g, kocanlar: Array.from({ length: 7 }, (_, i) => ({ anahtar: "k", etiket: `K${i}`, deger: "1", yaklasik: false })) }, { bozuk: ["kocanlar"], kati: false });
  ek("plan durumu tanınmıyor", "kulis-gun-1", { ...g, plan: { satirlar: [{ baslik: "X", tur: "is", durum: "bilinmiyor", erteleme: 0 }], ozet: "" } }, { bozuk: ["plan"], kati: false });
  ek("paragrafta denetim karakteri", "kulis-gun-1", { ...g, paragraflar: ["bir\nsatır"] }, { bozuk: ["paragraflar"], kati: false });
  ek("kadro cihazı tanınmıyor", "kulis-gun-1", { ...g, kadro: [{ ad: "Saat", cihaz: "saat", kategori: "diger", dk: 3 }] }, { bozuk: ["kadro"], kati: false });
  ek("kenar_notu ve plan yok (isteğe bağlı)", "kulis-gun-1", { ...g, kenar_notu: undefined, plan: undefined }, { yok: ["kenar_notu", "plan"] });
  ek("repertuvar eksik (zorunlu)", "kulis-gun-1", { ...g, repertuvar: undefined }, { bozuk: ["repertuvar"], kati: false });
  ek("tarih takvimde yok: sayfa okunamaz", "kulis-gun-1", { ...g, tarih: "2026-02-30" }, { okunur: false, kati: false });
  ek("baslik eksik: sayfa okunamaz", "kulis-gun-1", { ...g, baslik: undefined }, { okunur: false, kati: false });
  ek("bilinmeyen üst alan (alıcı yok sayar, üretici reddeder)", "kulis-gun-1", { ...g, hava: "güneşli" }, { kati: false });
  ek("koçanda bilinmeyen alan", "kulis-gun-1", { ...g, kocanlar: [{ anahtar: "ekran", etiket: "Ekran", deger: "43 dk", yaklasik: false, renk: "mavi" }] }, { kati: false });
  ek("hafta gunler 6", "kulis-hafta-1", { ...hafta(), gunler: (hafta().gunler as J[]).slice(0, 6) }, { bozuk: ["gunler"], kati: false });
  ek("hafta isteğe bağlı günler yok", "kulis-hafta-1", { ...hafta(), en_verimli_gun: undefined, en_hareketli_gun: undefined }, { yok: ["en_verimli_gun", "en_hareketli_gun"] });
  ek("genel kaynak hâli bilinmiyor (açık küme)", "kulis-genel-1", { ...genel(), kaynaklar: [{ kaynak: "yeni", ad: "Yeni kaynak", grup: "telefon", hal: "yeni_hal" }] });
  ek("genel kategori kodu büyük harf", "kulis-genel-1", { ...genel(), kategoriler: [{ kod: "Sosyal", ad: "Sosyal" }] }, { bozuk: ["kategoriler"], kati: false });
  ek("ezber madde türü büyük harf", "ezber-1", { ...ezberDolu(), maddeler: [madde("x", "yerler", "Bir cümle.", { tur: "Yer" })] }, { bozuk: ["maddeler"], yok: ["ogreniyor"], kati: false });
  ek("ezber not türü tanınmıyor", "ezber-1", { ...ezberDolu(), eren_notlari: [{ metin: "?", tarih: "2026-12-02", tur: "soru" }] }, { bozuk: ["eren_notlari"], yok: ["ogreniyor"], kati: false });
  ek("bilinmeyen şema", "kulis-gun-2", doluGun(), { kati: false });
  return o;
}
