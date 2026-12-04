/**
 * Turne vektör üreticisi. Belirlenimcidir (anahtarlar etiketlerden, imzalar RFC 6979, geçici anahtarlar etiketlerden):
 * aynı kod aynı baytları üretir; `test/turne-vektor.test.ts` dosyaların bununla birebir aynı olduğunu sınar.
 * Yeniden üretmek: `node test/turne/uret.ts` (protocol dizininde). Bütün anahtarlar SINAMA anahtarıdır.
 */
import { writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";
import * as S from "../../src/index.ts";
import { kanitHesapla } from "./alici.ts";
import * as R from "./referans.ts";
import { senaryolar } from "./senaryo.ts";
import { gorunumOrnekleri } from "./ornek-gorunum.ts";

type J = Record<string, unknown>;
const GUN = 86_400_000;
export const SIMDI = Date.UTC(2026, 11, 3, 9, 0, 0);
const UYARI = "SINAMA ANAHTARI: gerçek değildir, yalnız vektör içindir; türetimi 'eren-turne-test-anahtari-v1/<etiket>' girdili RFC 9180 DeriveKeyPair.";

// ---------------------------------------------------------------------------------------------
// Kimlikler
// ---------------------------------------------------------------------------------------------

type Kimlik = {
  ad: string;
  platform: "android" | "ios";
  imzaSk: Uint8Array;
  imzaSpki: Uint8Array;
  kutuSk: Uint8Array;
  kutuPk: Uint8Array;
  bag_id: string;
  kart: S.TurneKart;
};

function kartImzala(alan: Omit<S.TurneKart, "v" | "imza">, sk: Uint8Array): S.TurneKart {
  const imza = R.b64(R.imzala(sk, R.bayt(S.kartImzaMetni(alan))).imza);
  return { v: 1, bag_id: alan.bag_id, platform: alan.platform, imza_acik: alan.imza_acik, kutu_acik: alan.kutu_acik, olusma_ms: alan.olusma_ms, ...(alan.etiket === undefined ? {} : { etiket: alan.etiket }), imza };
}

function kimlik(ad: string, platform: "android" | "ios", etiket?: string): Kimlik {
  const i = R.testAnahtari(`${ad}/imza`);
  const k = R.testAnahtari(`${ad}/kutu`);
  const imzaSpki = R.spki(i.acik);
  const bag_id = S.bagIdHesapla(imzaSpki);
  const alan = { bag_id, platform, imza_acik: R.b64(imzaSpki), kutu_acik: R.b64(k.acik), olusma_ms: SIMDI - 7 * GUN, ...(etiket === undefined ? {} : { etiket }) };
  return { ad, platform, imzaSk: i.ozel, imzaSpki, kutuSk: k.ozel, kutuPk: k.acik, bag_id, kart: kartImzala(alan, i.ozel) };
}

export const TELEFON = kimlik("telefon", "android", "Pixel 8");
export const IPAD = kimlik("ipad", "ios", "Çalışma iPad'i");
export const IPAD_B = kimlik("ipad-b", "ios", "Mutfak iPad'i");
export const IPAD_C = kimlik("ipad-c", "ios");
export const YABANCI = kimlik("yabanci", "android", "Tanınmayan");
const PC = R.testAnahtari("pc/eslesme");
const PC_SPKI = R.spki(PC.acik);
const IPAD_CIHAZ = R.testAnahtari("ipad/cihaz-eslesme");
const PC_IZI = S.pcParmakIzi(PC_SPKI);
const BASKA_PC_IZI = S.pcParmakIzi(R.spki(R.testAnahtari("baska-pc/eslesme").acik));

const kimlikYaz = (k: Kimlik): J => ({
  ad: k.ad,
  platform: k.platform,
  imza_ozel: R.b64(k.imzaSk),
  imza_acik: R.b64(k.imzaSpki),
  kutu_ozel: R.b64(k.kutuSk),
  kutu_acik: R.b64(k.kutuPk),
  bag_id: k.bag_id,
  kart: k.kart,
});

const zarfId = (etiket: string): string => R.hex(R.sha256(R.bayt(`zarf/${etiket}`))).slice(0, 32);
const tidUret = (etiket: string): string => R.hex(R.sha256(R.bayt(`tid/${etiket}`))).slice(0, 16);
const TID = tidUret("tanisma-1");
const SIR = R.b64(R.sha256(R.bayt("sir/tanisma-1")).slice(0, 16));
/** Tanıtanın güvenlik kodu payı (`tanisma_tamam.n`); gerçekte her tanışmada yeni 16 rastgele bayt. */
const N_PAYI = R.b64(R.sha256(R.bayt("n/tanisma-1")).slice(0, 16));

// ---------------------------------------------------------------------------------------------
// Zarf kurucu
// ---------------------------------------------------------------------------------------------

type ZarfSecenek = {
  etiket: string;
  gonderen: Kimlik;
  alici: Kimlik;
  olusma_ms?: number;
  icerik?: unknown;
  j?: Uint8Array;
  p?: Uint8Array;
  kutuPk?: Uint8Array;
  infoBaslik?: Partial<{ gonderen: string; alici: string; zarf_id: string; olusma_ms: number }>;
  aad?: Uint8Array;
  ctDegistir?: (ct: Uint8Array) => Uint8Array;
  encDegistir?: (enc: Uint8Array) => Uint8Array;
  imzalayan?: Uint8Array;
  sonra?: J;
  sil?: string[];
};

function zarfKur(o: ZarfSecenek) {
  const baslik = { gonderen: o.gonderen.bag_id, alici: o.alici.bag_id, zarf_id: zarfId(o.etiket), olusma_ms: o.olusma_ms ?? SIMDI - 3_600_000 };
  const j = o.j ?? (o.icerik === undefined ? new Uint8Array(0) : R.bayt(JSON.stringify(o.icerik)));
  const p = o.p ?? S.cerceveKur(j)!;
  const skE = R.testAnahtari(`gecici/${o.etiket}`).ozel;
  const info = R.bayt(S.zarfInfo({ ...baslik, ...o.infoBaslik }));
  const aad = o.aad ?? new Uint8Array(0);
  const k = R.hpkeKapat({ pkR: o.kutuPk ?? o.alici.kutuPk, skE, info, aad, pt: p });
  const ct = o.ctDegistir?.(k.ct) ?? k.ct;
  const enc = o.encDegistir?.(k.enc) ?? k.enc;
  const govde = { v: 1, ...baslik, enc: R.b64(enc), sifreli: R.b64(ct) };
  const imza = R.imzala(o.imzalayan ?? o.gonderen.imzaSk, R.bayt(S.zarfImzaMetni(govde, R.hex(R.sha256(ct))))).imza;
  const zarf: J = { ...govde, imza: R.b64(imza), ...o.sonra };
  for (const a of o.sil ?? []) delete zarf[a];
  return { zarf, ham: JSON.stringify(zarf), skE, info, aad, p, enc: k.enc, ct, ara: k.ara, j };
}

// ---------------------------------------------------------------------------------------------
// İçerikler
// ---------------------------------------------------------------------------------------------

const ornekler = gorunumOrnekleri();
const bosGun = ornekler.find((o) => o.ad === "kulis-gun-1 boş gün (tam örnek)")!.govde;
const SEMALAR = ["kulis-gun-1", "kulis-hafta-1", "kulis-genel-1", "ezber-1"];

const ic = {
  gorunum: { v: 1, tur: "gorunum", sira: 41, yuva_adi: "kulis/gun/2026-12-02", sema: "kulis-gun-1", uretim_ms: SIMDI - 3_700_000, veri_son_ms: SIMDI - 3_900_000, govde: bosGun },
  gorunumSil: { v: 1, tur: "gorunum_sil", sira: 42, yuvalar: ["kulis/gun/2026-11-19"] },
  hepsi: { v: 1, tur: "gorunum_sil", sira: 43, hepsi: true },
  dizin: {
    v: 1,
    tur: "dizin",
    sira: 44,
    yuvalar: [
      { yuva_adi: "kulis/gun/2026-12-02", sira: 41 },
      { yuva_adi: "kulis/genel", sira: 30 },
      { yuva_adi: "ezber/sayfa", sira: 38 },
    ],
  },
  tamam: { v: 1, tur: "tanisma_tamam", sira: 45, tid: TID, n: N_PAYI },
  ayrilma: { v: 1, tur: "ayrilma", sira: 46 },
  tazele: { v: 1, tur: "tazele_iste", sira: 7 },
  yetenek: { v: 1, tur: "yetenek", sira: 8, semalar: SEMALAR },
  tanisma: { v: 1, tur: "tanisma", sira: 1, tid: TID, kart: IPAD.kart, kanit: kanitHesapla(SIR, TID, TELEFON.bag_id, IPAD.bag_id), semalar: SEMALAR },
};

function dolguluIcerik(jBoyu: number): Uint8Array {
  const yuvalar = [{ yuva_adi: "ezber/sayfa", sira: 40 }];
  const bas = JSON.stringify({ v: 1, tur: "dizin", sira: 47, yuvalar, dolgu: "" });
  const dolgu = "x".repeat(jBoyu - R.bayt(bas).length);
  const j = R.bayt(JSON.stringify({ v: 1, tur: "dizin", sira: 47, yuvalar, dolgu }));
  if (j.length !== jBoyu) throw new Error("dolgu boyu");
  return j;
}

function cerceveElle(len: number, toplam: number, j: Uint8Array, son?: number): Uint8Array {
  const p = new Uint8Array(toplam);
  new DataView(p.buffer).setUint32(0, len);
  p.set(j.slice(0, Math.min(j.length, toplam - 4)), 4);
  if (son !== undefined) p[toplam - 1] = son;
  return p;
}

const bitCevir = (b: Uint8Array, i: number): Uint8Array => {
  const c = b.slice();
  const k = i < 0 ? c.length + i : i;
  c[k] = c[k]! ^ 1;
  return c;
};

/** DER INTEGER içeriği (en kısa, işaret biti için gerekirse 0x00 önekli). */
function tamsayiBayt(n: bigint): number[] {
  let h = n.toString(16);
  if (h.length % 2) h = `0${h}`;
  const b = [...R.hexten(h)];
  if (b[0]! & 0x80) b.unshift(0);
  return b;
}
/** Elle DER imza: verilen INTEGER içerikleriyle; `uzun` ise SEQUENCE boyu uzun biçimde (0x81), DER'de yasak. */
const derElle = (r: number[], s: number[], uzun = false): Uint8Array => {
  const g = [0x02, r.length, ...r, 0x02, s.length, ...s];
  return new Uint8Array(uzun ? [0x30, 0x81, g.length, ...g] : [0x30, g.length, ...g]);
};
const sabit32 = (n: bigint): Uint8Array => R.hexten(n.toString(16).padStart(64, "0"));

function kanonikOlmayan(b64: string): string {
  const sondan = b64.endsWith("==") ? 3 : b64.endsWith("=") ? 2 : 1;
  const i = b64.length - sondan;
  const alfabe = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
  return b64.slice(0, i) + alfabe[alfabe.indexOf(b64[i]!) ^ 1] + b64.slice(i + 1);
}

// ---------------------------------------------------------------------------------------------
// turne-zarf.json
// ---------------------------------------------------------------------------------------------

const BAGLAMLAR = {
  ipad: { simdi_ms: SIMDI, kendi: { bag_id: IPAD.bag_id, kutu_ozel: R.b64(IPAD.kutuSk) }, guvenilenler: [TELEFON.kart], bekleyen_tanismalar: [] as J[] },
  telefon: {
    simdi_ms: SIMDI,
    kendi: { bag_id: TELEFON.bag_id, kutu_ozel: R.b64(TELEFON.kutuSk) },
    guvenilenler: [IPAD_B.kart],
    bekleyen_tanismalar: [{ tid: TID, sir: SIR, son: SIMDI + 5 * 60_000 }] as J[],
  },
};

type ZarfOrnegi = {
  ad: string;
  baglam: "ipad" | "telefon";
  gorulen?: J[];
  guvenilenler?: unknown[];
  bekleyen_tanismalar?: J[];
  ham: string;
  sonuc: "acildi" | "hata";
  icerik?: unknown;
  kod?: S.TurneAcmaHatasi;
};

export const GORUNUM_ZARFI = zarfKur({ etiket: "gorunum", gonderen: TELEFON, alici: IPAD, icerik: ic.gorunum });

function zarfOrnekleri(): ZarfOrnegi[] {
  const o: ZarfOrnegi[] = [];
  const tp = (ad: string, s: Omit<ZarfSecenek, "gonderen" | "alici"> & Partial<Pick<ZarfSecenek, "gonderen" | "alici">>, kod?: S.TurneAcmaHatasi, ek?: Partial<ZarfOrnegi>) => {
    const z = zarfKur({ gonderen: TELEFON, alici: IPAD, ...s });
    o.push({ ad, baglam: "ipad", ham: z.ham, ...(kod ? { sonuc: "hata", kod } : { sonuc: "acildi", icerik: JSON.parse(new TextDecoder().decode(z.j)) }), ...ek });
    return z;
  };
  const tel = (ad: string, s: Omit<ZarfSecenek, "alici">, kod?: S.TurneAcmaHatasi, ek?: Partial<ZarfOrnegi>) => {
    const z = zarfKur({ alici: TELEFON, ...s });
    o.push({ ad, baglam: "telefon", ham: z.ham, ...(kod ? { sonuc: "hata", kod } : { sonuc: "acildi", icerik: JSON.parse(new TextDecoder().decode(z.j)) }), ...ek });
    return z;
  };

  // Geçerli: her içerik türü
  o.push({ ad: "gorunum (kulis-gun-1, boş gün)", baglam: "ipad", ham: GORUNUM_ZARFI.ham, sonuc: "acildi", icerik: ic.gorunum });
  tp("gorunum_sil yuvalar", { etiket: "gorunum-sil", icerik: ic.gorunumSil });
  tp("gorunum_sil hepsi", { etiket: "hepsi", icerik: ic.hepsi });
  tp("dizin", { etiket: "dizin", icerik: ic.dizin });
  tp("tanisma_tamam", { etiket: "tamam", icerik: ic.tamam });
  tp("ayrilma", { etiket: "ayrilma", icerik: ic.ayrilma });
  tel("tazele_iste (bağlı iPad → telefon)", { etiket: "tazele", gonderen: IPAD_B, icerik: ic.tazele });
  tel("yetenek (bağlı iPad → telefon)", { etiket: "yetenek", gonderen: IPAD_B, icerik: ic.yetenek });
  tel("tanisma (tanınmayan katılan → tanıtan, bekleyen tanışma)", { etiket: "tanisma", gonderen: IPAD, icerik: ic.tanisma });
  tp("bilinmeyen tür (aşama 2 türü) açılır, durum makinesi yok sayar", { etiket: "bilinmeyen-tur", icerik: { v: 1, tur: "cihaz_tanit", sira: 48, ne: "aşama 2" } });
  tp("içerikte bilinmeyen alan yok sayılır", { etiket: "bilinmeyen-alan", icerik: { v: 1, tur: "ayrilma", sira: 49, gerekce: "yeni sürüm alanı" } });
  tp("olusma_ms tam şimdi + 1 gün", { etiket: "sinir-ileri", olusma_ms: SIMDI + GUN, icerik: { ...ic.ayrilma, sira: 50 } });
  tp("olusma_ms tam şimdi − 30 gün", { etiket: "sinir-geri", olusma_ms: SIMDI - 30 * GUN, icerik: { ...ic.ayrilma, sira: 51 } });
  tp("J 1 020 bayt: dolgusuz tek blok", { etiket: "j-1020", j: dolguluIcerik(1020) });
  tp("J 1 021 bayt: iki blok", { etiket: "j-1021", j: dolguluIcerik(1021) });
  tp("aynı zarf_id başka gönderenden görülmüş: yinelenen değil", { etiket: "baska-gonderen-gorulen", icerik: { ...ic.ayrilma, sira: 52 } }, undefined, {
    gorulen: [{ gonderen: IPAD_B.bag_id, zarf_id: zarfId("baska-gonderen-gorulen") }],
  });

  // 1. surum_desteklenmiyor, yapi_bozuk
  tp("v 2", { etiket: "v2", icerik: ic.ayrilma, sonra: { v: 2 } }, "surum_desteklenmiyor");
  o.push({ ad: "JSON değil", baglam: "ipad", ham: "{\"v\":1,", sonuc: "hata", kod: "yapi_bozuk" });
  o.push({ ad: "JSON dizisi", baglam: "ipad", ham: "[1]", sonuc: "hata", kod: "yapi_bozuk" });
  tp("v metin", { etiket: "v-metin", icerik: ic.ayrilma, sonra: { v: "1" } }, "yapi_bozuk");
  tp("bilinmeyen alan", { etiket: "fazla", icerik: ic.ayrilma, sonra: { yuva: "x" } }, "yapi_bozuk");
  tp("imza eksik", { etiket: "imzasiz", icerik: ic.ayrilma, sil: ["imza"] }, "yapi_bozuk");
  tp("enc 33 bayt (sıkıştırılmış nokta)", { etiket: "enc-33", icerik: ic.ayrilma, sonra: { enc: R.b64(new Uint8Array([0x02, ...IPAD.kutuPk.slice(1, 33)])) } }, "yapi_bozuk");
  const kanonik = zarfKur({ etiket: "enc-kanonik", gonderen: TELEFON, alici: IPAD, icerik: ic.ayrilma });
  tp("enc kanonik olmayan base64", { etiket: "enc-kanonik", icerik: ic.ayrilma, sonra: { enc: kanonikOlmayan(String(kanonik.zarf.enc)) } }, "yapi_bozuk");
  tp("sifreli 1 039 bayt (kesik)", { etiket: "kesik", icerik: ic.ayrilma, ctDegistir: (c) => c.slice(0, c.length - 1) }, "yapi_bozuk");
  tp("sifreli 1 024 bayt (etiketsiz)", { etiket: "etiketsiz", icerik: ic.ayrilma, ctDegistir: (c) => c.slice(0, 1024) }, "yapi_bozuk");
  const buyuk = new Uint8Array(S.TURNE_SINIRLARI.SIFRELI_AZAMI + 1024).map((_, i) => (i * 7) & 0xff);
  tp("sifreli sınırın bir blok üstünde (263 184 bayt)", { etiket: "cok-buyuk", icerik: ic.ayrilma, ctDegistir: () => buyuk }, "yapi_bozuk");
  tp("gonderen = alici", { etiket: "kendine", icerik: ic.ayrilma, sonra: { gonderen: IPAD.bag_id } }, "yapi_bozuk");
  tp("zarf_id büyük harf", { etiket: "buyuk-harf", icerik: ic.ayrilma, sonra: { zarf_id: zarfId("buyuk-harf").toUpperCase() } }, "yapi_bozuk");
  tp("olusma_ms kesirli", { etiket: "kesirli", icerik: ic.ayrilma, sonra: { olusma_ms: SIMDI - 3_600_000.5 } }, "yapi_bozuk");
  const derDegil = R.b64ten(String(kanonik.zarf.imza));
  derDegil[0] = 0x31;
  tp("imza DER değil", { etiket: "der-degil", icerik: ic.ayrilma, sonra: { imza: R.b64(derDegil) } }, "yapi_bozuk");

  // 2. alici_degil
  tp("başka alıcının zarfı", { etiket: "baska-alici", alici: IPAD_C, icerik: ic.ayrilma }, "alici_degil");
  // 3. zaman_disi
  tp("olusma_ms şimdi + 1 gün + 1 ms", { etiket: "ileri", olusma_ms: SIMDI + GUN + 1, icerik: ic.ayrilma }, "zaman_disi");
  tp("olusma_ms şimdi − 30 gün − 1 ms", { etiket: "geri", olusma_ms: SIMDI - 30 * GUN - 1, icerik: ic.ayrilma }, "zaman_disi");
  // 4. imza_gecersiz
  tp("yabancı anahtarla imzalı", { etiket: "yabanci-imza", icerik: ic.ayrilma, imzalayan: YABANCI.imzaSk }, "imza_gecersiz");
  tp("imzadan sonra olusma_ms değişmiş", { etiket: "olusma-degismis", icerik: ic.ayrilma, sonra: { olusma_ms: SIMDI - 3_500_000 } }, "imza_gecersiz");
  tp("enc başka zarftan", { etiket: "enc-takas", icerik: ic.ayrilma, sonra: { enc: GORUNUM_ZARFI.zarf.enc } }, "imza_gecersiz");
  tp("sifreli başka zarftan (imza özeti tutmaz)", { etiket: "sifreli-takas", icerik: ic.gorunum, sonra: { sifreli: kanonik.zarf.sifreli } }, "imza_gecersiz");
  // Şema yalnız ilk baytı (0x30) ve boyu denetler; DER'in kesinliği imza adımındadır. Gevşek bir DER okuyucu bunu kabul eder.
  for (let i = 0; ; i++) {
    const etiket = `der-gevsek-${i}`;
    const z0 = zarfKur({ etiket, gonderen: TELEFON, alici: IPAD, icerik: ic.ayrilma });
    const imza = R.b64ten(String(z0.zarf.imza));
    if (imza.length > S.TURNE_SINIRLARI.IMZA_DER_AZAMI - 1) continue;
    const { r, s } = R.derAc(imza);
    tp("imza DER'i kanonik değil (r'nin başında fazladan 0x00)", { etiket, icerik: ic.ayrilma, sonra: { imza: R.b64(derElle([0, ...tamsayiBayt(r)], tamsayiBayt(s))) } }, "imza_gecersiz");
    break;
  }
  // 5. yinelenen
  tp("aynı gönderenden görülmüş zarf_id", { etiket: "yinelenen", icerik: { ...ic.ayrilma, sira: 53 } }, "yinelenen", {
    gorulen: [{ gonderen: TELEFON.bag_id, zarf_id: zarfId("yinelenen") }],
  });
  // 6. cozulemedi
  tp("GCM etiketi bozuk (imza yeniden)", { etiket: "etiket-bozuk", icerik: ic.ayrilma, ctDegistir: (c) => bitCevir(c, -1) }, "cozulemedi");
  tp("şifreli metin bozuk (imza yeniden)", { etiket: "ct-bozuk", icerik: ic.ayrilma, ctDegistir: (c) => bitCevir(c, 0) }, "cozulemedi");
  tp("enc eğri dışında (imza yeniden)", { etiket: "enc-egri-disi", icerik: ic.ayrilma, encDegistir: (e) => bitCevir(e, -1) }, "cozulemedi");
  tp("başka alıcının kutu anahtarına şifreli", { etiket: "yanlis-kutu", icerik: ic.ayrilma, kutuPk: IPAD_B.kutuPk }, "cozulemedi");
  tp("info'da başka zarf_id", { etiket: "info-zarf-id", icerik: ic.ayrilma, infoBaslik: { zarf_id: zarfId("baska") } }, "cozulemedi");
  tp("info'da başka olusma_ms", { etiket: "info-olusma", icerik: ic.ayrilma, infoBaslik: { olusma_ms: SIMDI } }, "cozulemedi");
  tp("aad boş değil", { etiket: "aad", icerik: ic.ayrilma, aad: R.bayt("x") }, "cozulemedi");
  // 7. cerceve_bozuk
  const kucuk = R.bayt(JSON.stringify(ic.ayrilma));
  tp("dolgu sıfır değil", { etiket: "dolgu", p: cerceveElle(kucuk.length, 1024, kucuk, 1) }, "cerceve_bozuk");
  tp("len toplamı aşıyor", { etiket: "len-asar", p: cerceveElle(1021, 1024, kucuk) }, "cerceve_bozuk");
  tp("fazla dolgu (en küçük blok değil)", { etiket: "fazla-dolgu", p: cerceveElle(kucuk.length, 2048, kucuk) }, "cerceve_bozuk");
  // 8. icerik_gecersiz
  tp("içerik JSON değil", { etiket: "ic-json", j: R.bayt("{\"v\":1,") }, "icerik_gecersiz");
  tp("içerik JSON dizisi", { etiket: "ic-dizi", j: R.bayt("[{\"v\":1}]") }, "icerik_gecersiz");
  tp("içerik geçersiz UTF-8", { etiket: "ic-utf8", j: R.birlestir(R.bayt("{\"v\":1,\"tur\":\"ayrilma\",\"sira\":5,\"x\":\""), new Uint8Array([0xc3, 0x28]), R.bayt("\"}")) }, "icerik_gecersiz");
  tp("içerik BOM ile başlıyor", { etiket: "ic-bom", j: R.birlestir(new Uint8Array([0xef, 0xbb, 0xbf]), kucuk) }, "icerik_gecersiz");
  tp("sira yok", { etiket: "ic-sirasiz", icerik: { v: 1, tur: "ayrilma" } }, "icerik_gecersiz");
  tp("sira 0", { etiket: "ic-sira0", icerik: { v: 1, tur: "ayrilma", sira: 0 } }, "icerik_gecersiz");
  tp("içerik v 2", { etiket: "ic-v2", icerik: { v: 2, tur: "ayrilma", sira: 5 } }, "icerik_gecersiz");
  tp("gorunum yuva_adi büyük harf", { etiket: "ic-yuva", icerik: { ...ic.gorunum, yuva_adi: "Kulis/gun/2026-12-02" } }, "icerik_gecersiz");
  tp("gorunum govde dizi", { etiket: "ic-govde", icerik: { ...ic.gorunum, govde: [] } }, "icerik_gecersiz");
  tp("gorunum_sil hem yuvalar hem hepsi", { etiket: "ic-sil-iki", icerik: { ...ic.gorunumSil, hepsi: true } }, "icerik_gecersiz");
  tp("dizin yinelenen yuva", { etiket: "ic-dizin", icerik: { ...ic.dizin, yuvalar: [{ yuva_adi: "ezber/sayfa", sira: 38 }, { yuva_adi: "ezber/sayfa", sira: 39 }] } }, "icerik_gecersiz");
  tp("dizin yuva sürümü dizinin sırasından küçük değil", { etiket: "ic-dizin-surum", icerik: { ...ic.dizin, yuvalar: [{ yuva_adi: "ezber/sayfa", sira: 44 }] } }, "icerik_gecersiz");
  tp("dizin eski biçim (sürümsüz yuva listesi)", { etiket: "ic-dizin-eski", icerik: { ...ic.dizin, yuvalar: ["ezber/sayfa"] } }, "icerik_gecersiz");
  tp("tanisma_tamam n eksik", { etiket: "ic-tamam-n", icerik: { ...ic.tamam, n: undefined } }, "icerik_gecersiz");
  tp("tanisma_tamam n 15 bayt", { etiket: "ic-tamam-n15", icerik: { ...ic.tamam, n: R.b64(new Uint8Array(15)) } }, "icerik_gecersiz");
  // Kartın ŞEMASI içerik denetimidir (adım 11); kart_gecersiz (adım 13) yalnız kripto (nokta, imza) içindir.
  tel("tanisma kartında bilinmeyen alan (şema: adım 11)", { etiket: "tanisma-kart-sema", gonderen: IPAD, icerik: { ...ic.tanisma, kart: { ...IPAD.kart, renk: "mavi" } } }, "icerik_gecersiz");
  // 9. gonderen_tanimsiz
  tp("tanınmayan gönderen, bekleyen tanışma yok (açılmaz)", { etiket: "yabanci-ipad", gonderen: YABANCI, icerik: ic.gorunum }, "gonderen_tanimsiz");
  tel("tanınmayan gönderen, bekleyen tanışma var, içerik tanisma değil", { etiket: "yabanci-telefon", gonderen: YABANCI, icerik: ic.gorunum }, "gonderen_tanimsiz");
  // 10. tanışma denetimleri (tanıtan tarafı)
  const bozukKart = { ...IPAD.kart, olusma_ms: IPAD.kart.olusma_ms + 1 };
  tel("tanisma kartının imzası tutmuyor", { etiket: "tanisma-kart", gonderen: IPAD, icerik: { ...ic.tanisma, kart: bozukKart } }, "kart_gecersiz");
  tel("tanisma kartı gönderenin değil", { etiket: "tanisma-baska-kart", gonderen: IPAD, icerik: { ...ic.tanisma, kart: YABANCI.kart } }, "tanisma_gecersiz");
  tel("tanisma zarfı karttaki anahtarla imzalı değil", { etiket: "tanisma-imza", gonderen: IPAD, imzalayan: YABANCI.imzaSk, icerik: ic.tanisma }, "imza_gecersiz");
  tel("tid bekleyen değil", { etiket: "tanisma-tid", gonderen: IPAD, icerik: { ...ic.tanisma, tid: tidUret("baska") } }, "tanisma_gecersiz");
  tel("kanit yanlış", { etiket: "tanisma-kanit", gonderen: IPAD, icerik: { ...ic.tanisma, kanit: kanitHesapla(SIR, TID, TELEFON.bag_id, YABANCI.bag_id) } }, "tanisma_gecersiz");
  // Süresi geçmiş tanışma (şimdi > son + 5 dk) hiç yokmuş gibidir: başka canlı tanışma yoksa adım 8, açmadan.
  const PAY = S.TURNE_ZAMAN.QR_PAYI_MS;
  tel("tanışmanın süresi dolmuş", { etiket: "tanisma-sure", gonderen: IPAD, icerik: ic.tanisma }, "gonderen_tanimsiz", {
    bekleyen_tanismalar: [{ tid: TID, sir: SIR, son: SIMDI - PAY - 1 }],
  });
  tel("tanışma son'dan 1 ms sonra: tanıtanın payı içinde açılır", { etiket: "tanisma-pay-1ms", gonderen: IPAD, icerik: ic.tanisma }, undefined, {
    bekleyen_tanismalar: [{ tid: TID, sir: SIR, son: SIMDI - 1 }],
  });
  tel("tanışma son + 5 dk (sınır dahil) açılır", { etiket: "tanisma-pay-sinir", gonderen: IPAD, icerik: ic.tanisma }, undefined, {
    bekleyen_tanismalar: [{ tid: TID, sir: SIR, son: SIMDI - PAY }],
  });
  tel("süresi dolmuş tanışmanın tid'i, başka canlı tanışma var", { etiket: "tanisma-sure-canli", gonderen: IPAD, icerik: ic.tanisma }, "tanisma_gecersiz", {
    bekleyen_tanismalar: [
      { tid: TID, sir: SIR, son: SIMDI - PAY - 1 },
      { tid: tidUret("canli"), sir: R.b64(R.sha256(R.bayt("sir/canli")).slice(0, 16)), son: SIMDI + 5 * 60_000 },
    ],
  });
  // Kartın bag_id'si imza açığından türemiyor: şemadır (adım 11), kart_gecersiz (13) ya da tanisma_gecersiz (14) değil.
  const turemeyen = kartImzala(
    { bag_id: IPAD.bag_id, platform: "ios", imza_acik: YABANCI.kart.imza_acik, kutu_acik: YABANCI.kart.kutu_acik, olusma_ms: SIMDI - GUN, etiket: "iPad" },
    YABANCI.imzaSk,
  );
  tel("tanisma kartının bag_id'si imza açığından türemiyor (bag_id gönderenin; şema: adım 11)", { etiket: "tanisma-kart-bag-id", gonderen: IPAD, icerik: { ...ic.tanisma, kart: turemeyen } }, "icerik_gecersiz");
  // Yeniden tanışma (gönderen güvenilen): içindeki kartın imza açığı güvenilen kartınkiyle aynı olmalı (adım 14).
  tel("yeniden tanışma: gönderen güvenilen, kart aynı imza açığıyla", { etiket: "yeniden-tanisma", gonderen: IPAD, icerik: ic.tanisma }, undefined, { guvenilenler: [IPAD.kart] });
  // Çarpışma taklidi: bağlamdaki güvenilen kart GEÇERSİZDİR (bag_id iPad'in, gerisi yabancının); gerçekte 128 bitlik
  // bag_id çarpışması gerekir. Bağlam kartları doğrulanmadan kullanılır; zarf yabancının anahtarıyla imzalı (adım 6 geçer).
  tel("yeniden tanışma: kartın imza açığı güvenilen karttakinden farklı (çarpışma taklidi)", { etiket: "yeniden-tanisma-carpisma", gonderen: IPAD, imzalayan: YABANCI.imzaSk, icerik: ic.tanisma }, "tanisma_gecersiz", {
    guvenilenler: [{ ...YABANCI.kart, bag_id: IPAD.bag_id }],
  });

  // JSON metni kuralları (§1): ham metin üstünde; imza çözülmüş değerlerle olduğu için imza yine tutar.
  const tpHam = (ad: string, s: Omit<ZarfSecenek, "gonderen" | "alici">, degistir: (ham: string) => string, kod?: S.TurneAcmaHatasi) => {
    const z = zarfKur({ gonderen: TELEFON, alici: IPAD, ...s });
    const ham = degistir(z.ham);
    if (ham === z.ham) throw new Error(`ham değişmedi: ${ad}`);
    o.push({ ad, baglam: "ipad", ham, ...(kod ? { sonuc: "hata", kod } : { sonuc: "acildi", icerik: JSON.parse(new TextDecoder().decode(z.j)) }) });
  };
  const OLUSMA = SIMDI - 3_600_000;
  tpHam("olusma_ms kesir yazımıyla (değeri tam sayı)", { etiket: "sayi-kesir", icerik: { ...ic.ayrilma, sira: 70 } }, (h) => h.replace(`"olusma_ms":${OLUSMA}`, `"olusma_ms":${OLUSMA}.0`), "yapi_bozuk");
  tpHam("olusma_ms üs yazımıyla (değeri tam sayı)", { etiket: "sayi-us", icerik: { ...ic.ayrilma, sira: 71 } }, (h) => h.replace(`"olusma_ms":${OLUSMA}`, `"olusma_ms":${OLUSMA / 100_000}E5`), "yapi_bozuk");
  tpHam("v 1.0 (sürüm değil yazım: yapi_bozuk)", { etiket: "sayi-v", icerik: { ...ic.ayrilma, sira: 72 } }, (h) => h.replace(`{"v":1,`, `{"v":1.0,`), "yapi_bozuk");
  tpHam("yinelenen anahtar (aynı değer)", { etiket: "yinelenen-anahtar", icerik: { ...ic.ayrilma, sira: 73 } }, (h) => h.replace(`{"v":1,`, `{"v":1,"v":1,`), "yapi_bozuk");
  tpHam("yinelenen anahtar, biri kaçışla yazılmış (\\u0076)", { etiket: "yinelenen-kacis", icerik: { ...ic.ayrilma, sira: 74 } }, (h) => h.replace(`{"v":1,`, `{"v":1,"\\u0076":1,`), "yapi_bozuk");
  tpHam("boşluklu, çok satırlı zarf açılır", { etiket: "bosluklu", icerik: { ...ic.ayrilma, sira: 75 } }, (h) => JSON.stringify(JSON.parse(h), null, 2));
  const icMetin = (etiket: string, j: string, kod?: S.TurneAcmaHatasi) => tp(`içerik: ${etiket}`, { etiket: `ic-metin-${o.length}`, j: R.bayt(j) }, kod);
  icMetin("sira kesir yazımıyla", `{"v":1,"tur":"ayrilma","sira":76.0}`, "icerik_gecersiz");
  icMetin("sira üs yazımıyla", `{"v":1,"tur":"ayrilma","sira":7.7e1}`, "icerik_gecersiz");
  icMetin("bilinmeyen alanda -0", `{"v":1,"tur":"ayrilma","sira":78,"x":-0}`, "icerik_gecersiz");
  icMetin("bilinmeyen alanda 2^53 (sınır dışı)", `{"v":1,"tur":"ayrilma","sira":79,"x":9007199254740992}`, "icerik_gecersiz");
  icMetin("bilinmeyen alanda ±(2^53−1) açılır", `{"v":1,"tur":"ayrilma","sira":80,"x":9007199254740991,"y":-9007199254740991}`);
  icMetin("yinelenen anahtar (sira)", `{"v":1,"tur":"ayrilma","sira":81,"sira":81}`, "icerik_gecersiz");
  icMetin("yinelenen tur, sonuncusu başka (son kazansa ayrilma olurdu)", `{"v":1,"tur":"tazele_iste","sira":82,"tur":"ayrilma"}`, "icerik_gecersiz");
  icMetin("bilinmeyen alanda eşsiz yüksek vekil \\ud800", `{"v":1,"tur":"ayrilma","sira":83,"not":"a\\ud800"}`, "icerik_gecersiz");
  icMetin("bilinmeyen anahtarda eşsiz düşük vekil \\udc00", `{"v":1,"tur":"ayrilma","sira":84,"\\udc00":1}`, "icerik_gecersiz");
  icMetin("vekiller ters sırada \\ude00\\ud83d", `{"v":1,"tur":"ayrilma","sira":85,"not":"\\ude00\\ud83d"}`, "icerik_gecersiz");
  icMetin("kaçışla yazılmış vekil çifti \\ud83d\\ude00 açılır", `{"v":1,"tur":"ayrilma","sira":86,"not":"\\ud83d\\ude00"}`);
  icMetin(
    "görünüm gövdesinin bilinmeyen alanında eşsiz vekil",
    JSON.stringify({ ...ic.gorunum, sira: 87, govde: { ...bosGun, gelecek: "PLACEHOLDER" } }).replace(`"PLACEHOLDER"`, `"\\udbff"`),
    "icerik_gecersiz",
  );
  const derin = (k: number) => `{"v":1,"tur":"ayrilma","sira":${88 + k},"x":${"[".repeat(k)}${"]".repeat(k)}}`;
  icMetin(`derinlik ${S.TURNE_SINIRLARI.JSON_DERINLIK} (sınır) açılır`, derin(S.TURNE_SINIRLARI.JSON_DERINLIK - 1));
  icMetin(`derinlik ${S.TURNE_SINIRLARI.JSON_DERINLIK + 1}`, derin(S.TURNE_SINIRLARI.JSON_DERINLIK), "icerik_gecersiz");
  return o;
}

// ---------------------------------------------------------------------------------------------
// turne-kripto.json
// ---------------------------------------------------------------------------------------------

function kriptoDosyasi(): J {
  const kartlar: J[] = [];
  const kart = (ad: string, k: unknown, gecerli: boolean) => kartlar.push({ ad, kart: k, gecerli });
  const t = TELEFON;
  const alan = { bag_id: t.bag_id, platform: t.platform, imza_acik: t.kart.imza_acik, kutu_acik: t.kart.kutu_acik, olusma_ms: t.kart.olusma_ms, etiket: t.kart.etiket! };
  kart("telefon kartı", t.kart, true);
  kart("iPad kartı", IPAD.kart, true);
  kart("etiketsiz kart", IPAD_C.kart, true);
  kart("v 2", { ...t.kart, v: 2 }, false);
  kart("bilinmeyen alan", { ...t.kart, renk: "mavi" }, false);
  kart("imza eksik", { ...t.kart, imza: undefined }, false);
  kart("bag_id başka kimliğin", kartImzala({ ...alan, bag_id: IPAD.bag_id }, t.imzaSk), false);
  kart("bag_id büyük harf", { ...t.kart, bag_id: t.bag_id.toUpperCase() }, false);
  kart("platform tanınmıyor", kartImzala({ ...alan, platform: "windows" as "android" }, t.imzaSk), false);
  kart("imza_acik başka anahtar (bag_id eski)", { ...t.kart, imza_acik: IPAD.kart.imza_acik }, false);
  kart("imza_acik sıkıştırılmış SPKI", { ...t.kart, imza_acik: R.b64(R.birlestir(R.hexten("3039301306072a8648ce3d020106082a8648ce3d030107032200"), new Uint8Array([0x02 + (t.imzaSpki[90]! & 1)]), t.imzaSpki.slice(27, 59))) }, false);
  const egriDisiImza = bitCevir(t.imzaSpki, -1);
  kart("imza_acik eğri dışında (bag_id ondan türemiş)", kartImzala({ ...alan, imza_acik: R.b64(egriDisiImza), bag_id: S.bagIdHesapla(egriDisiImza) }, t.imzaSk), false);
  kart("kutu_acik eğri dışında (imza yeniden)", kartImzala({ ...alan, kutu_acik: R.b64(bitCevir(t.kutuPk, -1)) }, t.imzaSk), false);
  kart("kutu_acik 64 bayt", kartImzala({ ...alan, kutu_acik: R.b64(t.kutuPk.slice(0, 64)) }, t.imzaSk), false);
  kart("olusma_ms imzadan sonra değişmiş", { ...t.kart, olusma_ms: t.kart.olusma_ms + 1 }, false);
  kart("etiket imzadan sonra değişmiş", { ...t.kart, etiket: "Pixel 9" }, false);
  kart("etiket imzadan sonra silinmiş", { ...t.kart, etiket: undefined }, false);
  kart("etiket imzadan sonra eklenmiş", { ...IPAD_C.kart, etiket: "iPad" }, false);
  kart("etiket boş (imza yeniden)", kartImzala({ ...alan, etiket: "" }, t.imzaSk), false);
  kart("etiket satır sonu içeriyor (imza yeniden)", kartImzala({ ...alan, etiket: "Pixel\n8" }, t.imzaSk), false);
  kart("etiket 41 karakter (imza yeniden)", kartImzala({ ...alan, etiket: "a".repeat(41) }, t.imzaSk), false);
  // Sınır UTF-16 birimidir: Swift `String.count` (grafem) ya da UTF-8 bayt sayan gerçekleme bu ikisinden birini şaşırır.
  kart("etiket 20 emoji = 40 UTF-16 birimi, 80 UTF-8 baytı (sınırda geçerli; imza yeniden)", kartImzala({ ...alan, etiket: "😀".repeat(20) }, t.imzaSk), true);
  kart("etiket 21 emoji = 42 UTF-16 birimi (String.count 21 sayar; imza yeniden)", kartImzala({ ...alan, etiket: "😀".repeat(21) }, t.imzaSk), false);
  kart("imza başka anahtarla", kartImzala(alan, YABANCI.imzaSk), false);
  kart("imza bozuk", { ...t.kart, imza: R.b64(bitCevir(R.b64ten(t.kart.imza), -1)) }, false);
  const kartlarTemiz = kartlar.map((k) => JSON.parse(JSON.stringify(k)) as J);

  const hpke: J[] = [];
  const hpkeOrnek = (ad: string, pkR: Uint8Array, skR: Uint8Array, skE: Uint8Array, info: Uint8Array, aad: Uint8Array, pt: Uint8Array) => {
    const k = R.hpkeKapat({ pkR, skE, info, aad, pt });
    hpke.push({ ad, mode: 0, kem_id: 16, kdf_id: 1, aead_id: 2, skRm: R.hex(skR), pkRm: R.hex(pkR), skEm: R.hex(skE), pkEm: R.hex(k.enc), enc: R.hex(k.enc), info: R.hex(info), aad: R.hex(aad), pt: R.hex(pt), ct: R.hex(k.ct), ...k.ara });
    return k;
  };
  hpkeOrnek("zarf: telefon → iPad, gorunum (turne-zarf.json'un ilk örneği)", IPAD.kutuPk, IPAD.kutuSk, GORUNUM_ZARFI.skE, GORUNUM_ZARFI.info, GORUNUM_ZARFI.aad, GORUNUM_ZARFI.p);
  const kisaInfo = R.bayt(S.zarfInfo({ gonderen: IPAD.bag_id, alici: TELEFON.bag_id, zarf_id: zarfId("kisa"), olusma_ms: SIMDI }));
  const kisa = hpkeOrnek("kısa açık metin (çerçevesiz; yalnız HPKE)", TELEFON.kutuPk, TELEFON.kutuSk, R.testAnahtari("gecici/kisa").ozel, kisaInfo, new Uint8Array(0), R.bayt("Merhaba telefon"));
  // Elle DHKEM tuzakları (ör. Kotlin `BigInteger.toByteArray()`): koordinatlar ve dh sabit 32 bayttır, baştaki 0x00 korunur.
  const geciciAra = (on: string, kosul: (sk: Uint8Array) => boolean): Uint8Array => {
    for (let i = 0; ; i++) {
      const sk = R.testAnahtari(`gecici/${on}-${i}`).ozel;
      if (kosul(sk)) return sk;
    }
  };
  const merhaba = R.bayt("Merhaba telefon");
  hpkeOrnek("enc'in X'i 0x00 ile başlıyor (65 bayt korunur)", TELEFON.kutuPk, TELEFON.kutuSk, geciciAra("x-sifir", (sk) => R.acikNokta(sk)[1] === 0), kisaInfo, new Uint8Array(0), merhaba);
  hpkeOrnek("dh 0x00 ile başlıyor (32 bayt korunur)", TELEFON.kutuPk, TELEFON.kutuSk, geciciAra("dh-sifir", (sk) => R.dh(sk, TELEFON.kutuPk)[0] === 0), kisaInfo, new Uint8Array(0), merhaba);
  // Her açılmaz örnek tek bir olumlu örnekten (`kaynak`) yalnız `degisen` alanlarıyla ayrılır; `pkRm` = skRm'nin açığı
  // (kem_context'e giren alıcı açığı). Sınama önce kaynağın açıldığını görmeli: yoksa örnek yanlış nedenle geçer.
  const acilmaz = (ad: string, d: { enc?: Uint8Array; info?: Uint8Array; ct?: Uint8Array; skR?: Uint8Array }): J => ({
    ad,
    kaynak: hpke[1]!.ad,
    degisen: [...(d.skR ? ["skRm", "pkRm"] : []), ...(d.enc ? ["enc"] : []), ...(d.info ? ["info"] : []), ...(d.ct ? ["ct"] : [])],
    skRm: R.hex(d.skR ?? TELEFON.kutuSk),
    pkRm: R.hex(R.acikNokta(d.skR ?? TELEFON.kutuSk)),
    enc: R.hex(d.enc ?? kisa.enc),
    info: R.hex(d.info ?? kisaInfo),
    aad: "",
    ct: R.hex(d.ct ?? kisa.ct),
  });
  const hpkeAcilmaz = [
    acilmaz("başka info", { info: R.bayt(S.zarfInfo({ gonderen: IPAD.bag_id, alici: TELEFON.bag_id, zarf_id: zarfId("kisa"), olusma_ms: SIMDI + 1 })) }),
    acilmaz("etiket bozuk", { ct: bitCevir(kisa.ct, -1) }),
    acilmaz("enc eğri dışında", { enc: bitCevir(kisa.enc, -1) }),
    acilmaz("başka alıcının özel anahtarı", { skR: IPAD.kutuSk }),
    acilmaz("şifreli metin 15 bayt", { ct: kisa.ct.slice(0, 15) }),
  ];

  const j0 = new Uint8Array(0);
  const j1020 = dolguluIcerik(1020);
  const j1021 = dolguluIcerik(1021);
  const kucuk = R.bayt(JSON.stringify(ic.ayrilma));
  const cerceve = (ad: string, j: Uint8Array | undefined, p: Uint8Array): J => ({ ad, p: R.hex(p), gecerli: j !== undefined, ...(j ? { j: R.hex(j) } : {}) });
  const cerceveler = [
    cerceve("boş J", j0, S.cerceveKur(j0)!),
    cerceve("küçük içerik", kucuk, S.cerceveKur(kucuk)!),
    cerceve("J 1 020 bayt, dolgusuz 1 024", j1020, S.cerceveKur(j1020)!),
    cerceve("J 1 021 bayt, 2 048", j1021, S.cerceveKur(j1021)!),
    cerceve("dolgu sıfır değil", undefined, cerceveElle(kucuk.length, 1024, kucuk, 1)),
    cerceve("len toplamı aşıyor", undefined, cerceveElle(1021, 1024, kucuk)),
    cerceve("fazla dolgu", undefined, cerceveElle(kucuk.length, 2048, kucuk)),
    cerceve("boy 1 024'ün katı değil", undefined, cerceveElle(kucuk.length, 1000, kucuk)),
    cerceve("len en büyük bit set (işaretsiz okunmalı)", undefined, cerceveElle(0x80000000, 1024, kucuk)),
  ];

  const tuz = R.sha256(R.bayt("yuva-tuzu/telefon"));
  const yuva = ["kulis/gun/2026-12-02", "kulis/genel", "ezber/sayfa", "dizin", `tek/${zarfId("gorunum-sil")}`].map((ad) => ({
    tuz: R.b64(tuz),
    alici: IPAD.bag_id,
    yuva_adi: ad,
    ileti: S.yuvaMetni(IPAD.bag_id, ad),
    yuva: R.hex(R.hmac(tuz, R.bayt(S.yuvaMetni(IPAD.bag_id, ad)))).slice(0, 32),
  }));

  const sasGirdileri: [string, S.GuvenlikKoduGirdisi][] = [
    ["telefon tanıtan, iPad katılan", { tanitan: TELEFON.bag_id, katilan: IPAD.bag_id, tid: TID, n: N_PAYI }],
    ["roller ters (YANLIŞ kullanım: başka kod çıkar)", { tanitan: IPAD.bag_id, katilan: TELEFON.bag_id, tid: TID, n: N_PAYI }],
    ["aynı çift, başka n (her tanışmada başka kod)", { tanitan: TELEFON.bag_id, katilan: IPAD.bag_id, tid: TID, n: R.b64(new Uint8Array(16)) }],
    ["başka çift", { tanitan: TELEFON.bag_id, katilan: IPAD_B.bag_id, tid: "0000000000000000", n: N_PAYI }],
  ];
  const sas = sasGirdileri.map(([ad, g]) => {
    const ileti = S.guvenlikKoduMetni(g);
    const k = S.guvenlikKodu(g);
    return { ad, ...g, ileti, ozet: R.hex(R.sha256(R.bayt(ileti))), kod: k.kod, gosterim: k.gosterim };
  });

  const kanit = [
    { sir: SIR, tid: TID, tanitan_bag_id: TELEFON.bag_id, katilan_bag_id: IPAD.bag_id },
    { sir: R.b64(new Uint8Array(16)), tid: "0000000000000000", tanitan_bag_id: TELEFON.bag_id, katilan_bag_id: IPAD_B.bag_id },
  ].map((k) => ({ ...k, ileti: S.kanitMetni(k.tid, k.tanitan_bag_id, k.katilan_bag_id), kanit: kanitHesapla(k.sir, k.tid, k.tanitan_bag_id, k.katilan_bag_id) }));

  const zarfMetinGirdisi = { gonderen: TELEFON.bag_id, alici: IPAD.bag_id, zarf_id: zarfId("gorunum"), olusma_ms: SIMDI - 3_600_000 };
  const vk = { device_id: "ipad-cihaz-01", client_nonce: R.b64(R.sha256(R.bayt("client_nonce"))), server_nonce: R.b64(R.sha256(R.bayt("server_nonce"))) };
  const imzaMetinleri = {
    kart: [IPAD.kart, IPAD_C.kart].map((k) => ({ girdi: { ...k, imza: undefined, v: undefined }, metin: S.kartImzaMetni(k) })).map((x) => JSON.parse(JSON.stringify(x)) as J),
    zarf_info: [{ girdi: zarfMetinGirdisi, metin: S.zarfInfo(zarfMetinGirdisi), info: R.hex(R.bayt(S.zarfInfo(zarfMetinGirdisi))) }],
    zarf_imza: [
      {
        girdi: { ...zarfMetinGirdisi, enc: GORUNUM_ZARFI.zarf.enc, sifreli_sha256: R.hex(R.sha256(GORUNUM_ZARFI.ct)) },
        metin: S.zarfImzaMetni({ ...zarfMetinGirdisi, enc: String(GORUNUM_ZARFI.zarf.enc) }, R.hex(R.sha256(GORUNUM_ZARFI.ct))),
      },
    ],
    vestiyer_kimlik: (["cihaz", "pc"] as const).map((rol) => ({ girdi: { rol, ...vk }, metin: S.vestiyerKimlikImzaMetni({ rol, ...vk }) })),
    vestiyer_bag: [{ girdi: { ...vk, bag_id: IPAD.bag_id }, metin: S.vestiyerBagImzaMetni({ ...vk, bag_id: IPAD.bag_id }) }],
  };

  const kartMetni = S.kartImzaMetni(TELEFON.kart);
  const kartImza = R.b64ten(TELEFON.kart.imza);
  const zarfImzaMetni = imzaMetinleri.zarf_imza[0]!.metin;
  const imzalar: J[] = [
    { ad: "telefon kartı imzası", imza_acik: TELEFON.kart.imza_acik, metin: kartMetni, imza: TELEFON.kart.imza, gecerli: true },
    { ad: "aynı imzanın öbür S hâli (yüksek ya da düşük S kabul edilir)", imza_acik: TELEFON.kart.imza_acik, metin: kartMetni, imza: R.b64(R.imzaYansit(kartImza)), gecerli: true },
    { ad: "zarf imzası", imza_acik: TELEFON.kart.imza_acik, metin: zarfImzaMetni, imza: String(GORUNUM_ZARFI.zarf.imza), gecerli: true },
    { ad: "başka metin", imza_acik: TELEFON.kart.imza_acik, metin: `${kartMetni}x`, imza: TELEFON.kart.imza, gecerli: false },
    { ad: "başka anahtar", imza_acik: IPAD.kart.imza_acik, metin: kartMetni, imza: TELEFON.kart.imza, gecerli: false },
    { ad: "r ile s yer değiştirmiş", imza_acik: TELEFON.kart.imza_acik, metin: kartMetni, imza: R.b64(R.derImza(R.derAc(kartImza).s, R.derAc(kartImza).r)), gecerli: false },
  ].map((x) => ({ ...x, yuksek_s: R.yuksekS(R.b64ten(x.imza)) }));
  // Kodlama tuzakları: hepsi aynı (r, s) değerinin yanlış kodlanmışıdır ya da aralık dışıdır; hepsi reddedilir.
  const { r: kr, s: ks } = R.derAc(kartImza);
  const tuzak = (ad: string, imza: Uint8Array) => ({ ad, imza_acik: TELEFON.kart.imza_acik, metin: kartMetni, imza: R.b64(imza), gecerli: false });
  imzalar.push(
    tuzak("ham r‖s, 64 bayt (CryptoKit rawRepresentation / Java P1363): DER değil", R.birlestir(sabit32(kr), sabit32(ks))),
    tuzak("r'nin başında fazladan 0x00 (kanonik olmayan DER)", derElle([0, ...tamsayiBayt(kr)], tamsayiBayt(ks))),
    tuzak("SEQUENCE boyu uzun biçimde (0x30 0x81 ..)", derElle(tamsayiBayt(kr), tamsayiBayt(ks), true)),
    tuzak("DER'den sonra fazladan bayt", R.birlestir(R.derImza(kr, ks), new Uint8Array([0]))),
    tuzak("r = 0, s = 0 (CVE-2022-21449)", derElle([0], [0])),
    tuzak("s = n (aralık dışı)", derElle(tamsayiBayt(kr), tamsayiBayt(R.N))),
    tuzak("s = s + n (aynı s mod n, aralık dışı)", derElle(tamsayiBayt(kr), tamsayiBayt(ks + R.N))),
  );

  const noktalar = [
    { ad: "telefon kutu açığı", nokta: R.b64(TELEFON.kutuPk), gecerli: true },
    { ad: "y'nin son biti çevrilmiş", nokta: R.b64(bitCevir(TELEFON.kutuPk, -1)), gecerli: false },
    { ad: "x = p (alan dışı)", nokta: R.b64(R.birlestir(new Uint8Array([4]), R.hexten(R.P.toString(16)), TELEFON.kutuPk.slice(33))), gecerli: false },
    { ad: "sıfır nokta", nokta: R.b64(R.birlestir(new Uint8Array([4]), new Uint8Array(64))), gecerli: false },
  ];

  const base64 = [
    { metin: "", gecerli: true, hex: "" },
    { metin: "AAEC", gecerli: true, hex: "000102" },
    { metin: "AAE=", gecerli: true, hex: "0001" },
    { metin: "AA==", gecerli: true, hex: "00" },
    { metin: "AAF=", gecerli: false },
    { metin: "AB==", gecerli: false },
    { metin: "AAE", gecerli: false },
    { metin: "AA E=", gecerli: false },
    { metin: "AAE=\n", gecerli: false },
    { metin: "-_8=", gecerli: false },
    { metin: "AA=A", gecerli: false },
  ];

  return {
    surum: S.TURNE_SURUMU,
    aciklama:
      "Kodlama: kablodaki alanlar kablodaki gibi (base64 metin); özel anahtarlar ham 32 bayt skaler, base64 (CryptoKit rawRepresentation). 'hpke' bölümü CFRG vektör dosyasının alan adlarını ve onaltılık kodlamasını kullanır. " +
      UYARI,
    test_kimlikleri: [TELEFON, IPAD, IPAD_B, IPAD_C, YABANCI].map(kimlikYaz),
    pc: { ad: "pc", pc_spki: R.b64(PC_SPKI), parmak_izi: PC_IZI },
    bag_id: [TELEFON, IPAD, IPAD_B, IPAD_C, YABANCI].map((k) => ({ imza_acik: R.b64(k.imzaSpki), bag_id: k.bag_id })),
    kartlar: kartlarTemiz,
    hpke,
    hpke_acilmaz: hpkeAcilmaz,
    cerceve: cerceveler,
    kanit,
    guvenlik_kodu: sas,
    yuva,
    imza_metinleri: imzaMetinleri,
    imzalar,
    noktalar,
    base64,
  };
}

// ---------------------------------------------------------------------------------------------
// turne-qr.json
// ---------------------------------------------------------------------------------------------

function qrDosyasi(): J {
  const temel = { t: "eren-turne", v: 1, tid: TID, sir: SIR, son: SIMDI + 5 * 60_000, pc: PC_IZI, kart: TELEFON.kart };
  const o: J[] = [];
  const q = (ad: string, d: J | string, kod?: S.TurneQrHatasi) => {
    const ham = typeof d === "string" ? d : JSON.stringify(d);
    o.push({ ad, ham, gecerli: kod === undefined, ...(kod ? { kod } : { tanitan_bag_id: TELEFON.bag_id, tid: TID }) });
  };
  q("geçerli", temel);
  q("geçerli, son = şimdi − 5 dk (sınır)", { ...temel, son: SIMDI - 5 * 60_000 });
  q("geçerli, son = şimdi + 15 dk (sınır)", { ...temel, son: SIMDI + 15 * 60_000 });
  q("JSON değil", "eren-turne:1", "qr_tanimsiz");
  q("başka uygulamanın QR'ı (t yok)", { v: 1, url: "https://ornek.com" }, "qr_tanimsiz");
  q("t yanlış", { ...temel, t: "eren-pair" }, "qr_tanimsiz");
  q("v 2", { ...temel, v: 2 }, "qr_surum");
  q("tid eksik", { ...temel, tid: undefined }, "qr_tanimsiz");
  q("bilinmeyen alan", { ...temel, hesap: "x" }, "qr_tanimsiz");
  q("sir 15 bayt", { ...temel, sir: R.b64(new Uint8Array(15)) }, "qr_tanimsiz");
  q("kart eksik", { ...temel, kart: undefined }, "qr_tanimsiz");
  q("1 200 baytı aşıyor", { ...temel, kart: { ...TELEFON.kart, dolgu: "x".repeat(700) } }, "qr_tanimsiz");
  q("süre dolmuş (son = şimdi − 5 dk − 1 ms)", { ...temel, son: SIMDI - 5 * 60_000 - 1 }, "qr_suresi_doldu");
  q("saat uyuşmuyor (son = şimdi + 15 dk + 1 ms)", { ...temel, son: SIMDI + 15 * 60_000 + 1 }, "qr_saat_uyusmuyor");
  q("başka PC", { ...temel, pc: BASKA_PC_IZI }, "qr_baska_pc");
  q("başka PC ve bozuk kart: PC önce", { ...temel, pc: BASKA_PC_IZI, kart: { ...TELEFON.kart, imza: IPAD.kart.imza } }, "qr_baska_pc");
  q("kart imzası tutmuyor", { ...temel, kart: { ...TELEFON.kart, imza: IPAD.kart.imza } }, "kart_gecersiz");
  q("kart etiketi değiştirilmiş", { ...temel, kart: { ...TELEFON.kart, etiket: "iPad" } }, "kart_gecersiz");
  q("kartta bilinmeyen alan", { ...temel, kart: { ...TELEFON.kart, x: 1 } }, "kart_gecersiz");
  q("kart bir dizi", { ...temel, kart: [] }, "kart_gecersiz");
  q("kendi kartı", { ...temel, kart: IPAD.kart }, "kendi_karti");
  // JSON metni kuralları (§1) adım 1'dedir: kartın içindeki ihlal de qr_tanimsiz verir, kart_gecersiz değil.
  const tm = JSON.stringify(temel);
  const qHam = (ad: string, ham: string, kod?: S.TurneQrHatasi) => {
    if (ham === tm) throw new Error(`QR değişmedi: ${ad}`);
    q(ad, ham, kod);
  };
  qHam("son kesir yazımıyla (değeri tam sayı)", tm.replace(`"son":${temel.son}`, `"son":${temel.son}.0`), "qr_tanimsiz");
  qHam("kartın olusma_ms'i üs yazımıyla (değeri tam sayı)", tm.replace(`"olusma_ms":${TELEFON.kart.olusma_ms}`, `"olusma_ms":${TELEFON.kart.olusma_ms / 1000}e3`), "qr_tanimsiz");
  qHam("tid iki kez (yinelenen anahtar)", tm.replace(`"tid":"${TID}"`, `"tid":"${TID}","tid":"${TID}"`), "qr_tanimsiz");
  qHam("kart etiketinde eşsiz vekil kaçışı", tm.replace(`"etiket":"${TELEFON.kart.etiket!}"`, `"etiket":"Pixel \\udc00"`), "qr_tanimsiz");
  qHam(`kartta derinlik ${S.TURNE_SINIRLARI.JSON_DERINLIK + 1}`, tm.replace(`"kart":{`, `"kart":{"x":${"[".repeat(S.TURNE_SINIRLARI.JSON_DERINLIK - 1)}${"]".repeat(S.TURNE_SINIRLARI.JSON_DERINLIK - 1)},`), "qr_tanimsiz");
  qHam("boşluklu, çok satırlı QR geçerli", JSON.stringify(temel, null, 1));
  return {
    surum: S.TURNE_SURUMU,
    aciklama:
      "Katılanın (iPad) QR okuması. Sıra: yapı (qr_tanimsiz, qr_surum) → saat → PC → kart → kendi kartı. Geçerli örnekte tanıtanın bag_id'si ve tid. Güvenlik kodu QR'dan hesaplanmaz: tanisma_tamam'daki n gelince hesaplanır (turne-kripto.json → guvenlik_kodu). " +
      UYARI,
    baglam: { simdi_ms: SIMDI, kendi_bag_id: IPAD.bag_id, kendi_pc_parmak_izi: PC_IZI },
    ornekler: o.map((x) => JSON.parse(JSON.stringify(x)) as J),
  };
}

// ---------------------------------------------------------------------------------------------
// vestiyer-mesaj.json
// ---------------------------------------------------------------------------------------------

function vestiyerDosyasi(): J {
  const vk = { device_id: "ipad-cihaz-01", client_nonce: R.b64(R.sha256(R.bayt("client_nonce"))), server_nonce: R.b64(R.sha256(R.bayt("server_nonce"))) };
  const kimlikCihaz = S.vestiyerKimlikImzaMetni({ rol: "cihaz", ...vk });
  const kimlikPc = S.vestiyerKimlikImzaMetni({ rol: "pc", ...vk });
  const bagMetni = S.vestiyerBagImzaMetni({ ...vk, bag_id: IPAD.bag_id });
  const imzaCihaz = R.b64(R.imzala(IPAD_CIHAZ.ozel, R.bayt(kimlikCihaz)).imza);
  const imzaPc = R.b64(R.imzala(PC.ozel, R.bayt(kimlikPc)).imza);
  const bagImza = R.b64(R.imzala(IPAD.imzaSk, R.bayt(bagMetni)).imza);
  const yuvaTuz = R.sha256(R.bayt("yuva-tuzu/telefon"));
  const yuva = R.hex(R.hmac(yuvaTuz, R.bayt(S.yuvaMetni(IPAD.bag_id, "kulis/gun/2026-12-02")))).slice(0, 32);
  const kutuId = R.hex(R.sha256(R.bayt("kutu"))).slice(0, 16);

  const yukari: J[] = [];
  const asagi: J[] = [];
  const ek = (yon: J[], ad: string, d: J | string, kod?: string) => {
    const ham = typeof d === "string" ? d : JSON.stringify(d);
    yon.push({ ad, ham, gecerli: kod === undefined, ...(kod ? { kod } : { tur: (JSON.parse(ham) as J).type }) });
  };
  ek(yukari, "hello", { v: 1, type: "hello", device_id: vk.device_id, client_nonce: vk.client_nonce });
  ek(yukari, "auth_response", { v: 1, type: "auth_response", signature: imzaCihaz, kart: IPAD.kart, bag_imza: bagImza });
  ek(yukari, "koy", { v: 1, type: "koy", istek_id: "k-1", yuva, zarf: GORUNUM_ZARFI.zarf });
  ek(yukari, "al ilk (kutu_id null)", { v: 1, type: "al", kutu_id: null, sonra_sira: 0 });
  ek(yukari, "al onaylı, azami", { v: 1, type: "al", kutu_id: kutuId, sonra_sira: 17, azami: 50 });
  ek(yukari, "geri_al hepsi", { v: 1, type: "geri_al", istek_id: "g-1" });
  ek(yukari, "geri_al alıcı ve yuva", { v: 1, type: "geri_al", istek_id: "g-2", alici: IPAD.bag_id, yuva });
  ek(yukari, "v 2", { v: 2, type: "hello", device_id: vk.device_id, client_nonce: vk.client_nonce }, "protokol_uyumsuz");
  ek(yukari, "JSON değil", "{", "gecersiz_mesaj");
  ek(yukari, "bilinmeyen tür", { v: 1, type: "iste" }, "gecersiz_mesaj");
  ek(yukari, "hello bilinmeyen alan", { v: 1, type: "hello", device_id: vk.device_id, client_nonce: vk.client_nonce, bag_id: IPAD.bag_id }, "gecersiz_mesaj");
  ek(yukari, "koy alici alanı (zarf.alici kullanılır)", { v: 1, type: "koy", istek_id: "k-2", alici: IPAD.bag_id, yuva, zarf: GORUNUM_ZARFI.zarf }, "gecersiz_mesaj");
  ek(yukari, "koy yuva 31 hex", { v: 1, type: "koy", istek_id: "k-3", yuva: yuva.slice(1), zarf: GORUNUM_ZARFI.zarf }, "gecersiz_mesaj");
  ek(yukari, "koy zarf bozuk", { v: 1, type: "koy", istek_id: "k-4", yuva, zarf: { ...GORUNUM_ZARFI.zarf, imza: undefined } }, "gecersiz_mesaj");
  ek(yukari, "al azami 101", { v: 1, type: "al", kutu_id: kutuId, sonra_sira: 0, azami: 101 }, "gecersiz_mesaj");
  ek(yukari, "geri_al istek_id boşluklu", { v: 1, type: "geri_al", istek_id: "g 1" }, "gecersiz_mesaj");
  const koyHam = JSON.stringify({ v: 1, type: "koy", istek_id: "k-5", yuva, zarf: GORUNUM_ZARFI.zarf });
  const zOlusma = String(GORUNUM_ZARFI.zarf.olusma_ms);
  ek(yukari, "koy: zarfın olusma_ms'i kesir yazımıyla", koyHam.replace(`"olusma_ms":${zOlusma}`, `"olusma_ms":${zOlusma}.0`), "gecersiz_mesaj");
  ek(yukari, "al sonra_sira -0", `{"v":1,"type":"al","kutu_id":null,"sonra_sira":-0}`, "gecersiz_mesaj");
  ek(yukari, "al v 1.0", `{"v":1.0,"type":"al","kutu_id":null,"sonra_sira":0}`, "gecersiz_mesaj");
  ek(yukari, "hello yinelenen anahtar", `{"v":1,"type":"hello","type":"hello","device_id":"${vk.device_id}","client_nonce":"${vk.client_nonce}"}`, "gecersiz_mesaj");
  ek(yukari, "auth_response kart bozuk", { v: 1, type: "auth_response", signature: imzaCihaz, kart: { ...IPAD.kart, bag_id: TELEFON.bag_id }, bag_imza: bagImza }, "gecersiz_mesaj");

  const ogeler = [
    { sira: 3, yuva, konma_ms: SIMDI - 60_000, zarf: GORUNUM_ZARFI.zarf },
    { sira: 5, yuva: R.hex(R.sha256(R.bayt("y2"))).slice(0, 32), konma_ms: SIMDI - 30_000, zarf: { v: 1, bozuk: true } },
  ];
  ek(asagi, "auth_challenge", { v: 1, type: "auth_challenge", server_nonce: vk.server_nonce, server_signature: imzaPc });
  ek(asagi, "welcome", { v: 1, type: "welcome", kutu_id: kutuId, son_sira: 5, server_time_ms: SIMDI, kota: { azami_bayt: 33_554_432, kullanilan_bayt: 4_200, azami_zarf: 2000 } });
  ek(asagi, "sonuc koy", { v: 1, type: "sonuc", istek_id: "k-1", ok: true, sira: 6 });
  ek(asagi, "sonuc geri_al", { v: 1, type: "sonuc", istek_id: "g-1", ok: true, silinen: 2 });
  ek(asagi, "sonuc kota_asildi", { v: 1, type: "sonuc", istek_id: "k-1", ok: false, code: "kota_asildi" });
  ek(asagi, "kutu (ikinci zarf bozuk: çerçeve yine geçerli, alıcı zarfı ayrıca reddeder)", { v: 1, type: "kutu", kutu_id: kutuId, zarflar: ogeler, son_sira: 5, devami: false });
  ek(asagi, "kutu boş", { v: 1, type: "kutu", kutu_id: kutuId, zarflar: [], son_sira: 5, devami: false });
  ek(asagi, "haber", { v: 1, type: "haber", son_sira: 6 });
  ek(asagi, "error kart_gecersiz", { v: 1, type: "error", code: "kart_gecersiz" });
  ek(asagi, "sonuc ok ve code", { v: 1, type: "sonuc", istek_id: "k-1", ok: true, code: "cok_sik" }, "gecersiz_mesaj");
  ek(asagi, "sonuc başarısız, code yok", { v: 1, type: "sonuc", istek_id: "k-1", ok: false }, "gecersiz_mesaj");
  ek(asagi, "kutu sıra artmıyor", { v: 1, type: "kutu", kutu_id: kutuId, zarflar: [ogeler[1], ogeler[0]], son_sira: 5, devami: false }, "gecersiz_mesaj");
  ek(asagi, "kutu sıra son_sira'yı aşıyor", { v: 1, type: "kutu", kutu_id: kutuId, zarflar: ogeler, son_sira: 4, devami: false }, "gecersiz_mesaj");
  ek(asagi, "kutu 101 zarf", { v: 1, type: "kutu", kutu_id: kutuId, zarflar: Array.from({ length: 101 }, (_, i) => ({ sira: i + 1, yuva, konma_ms: SIMDI, zarf: {} })), son_sira: 101, devami: true }, "gecersiz_mesaj");
  ek(asagi, "welcome kutu_id null", { v: 1, type: "welcome", kutu_id: null, son_sira: 0, server_time_ms: SIMDI, kota: { azami_bayt: 1, kullanilan_bayt: 0, azami_zarf: 1 } }, "gecersiz_mesaj");
  ek(asagi, "error başka kanalın kodu", { v: 1, type: "error", code: "kapali" }, "gecersiz_mesaj");
  ek(asagi, "v 2", { v: 2, type: "haber", son_sira: 6 }, "protokol_uyumsuz");
  ek(asagi, "haber son_sira üs yazımıyla", `{"v":1,"type":"haber","son_sira":6e0}`, "gecersiz_mesaj");
  // Derinlik çerçevenin bütününde sayılır: kutu (1) → zarflar (2) → öge (3) → zarf (4) → zarfın içi.
  const kutuDerin = (k: number) =>
    JSON.stringify({ v: 1, type: "kutu", kutu_id: kutuId, zarflar: [{ sira: 5, yuva, konma_ms: SIMDI, zarf: { x: "D" } }], son_sira: 5, devami: false }).replace(`"D"`, `${"[".repeat(k)}${"]".repeat(k)}`);
  const D = S.TURNE_SINIRLARI.JSON_DERINLIK;
  ek(asagi, `kutu: zarfın içiyle çerçeve derinliği ${D} (sınır; zarfı alıcı ayrıca reddeder)`, kutuDerin(D - 4));
  ek(asagi, `kutu: çerçeve derinliği ${D + 1} (bütün çerçeve geçersiz)`, kutuDerin(D - 3), "gecersiz_mesaj");
  ek(asagi, "kutu: zarfta eşsiz vekil (bütün çerçeve geçersiz)", JSON.stringify({ v: 1, type: "kutu", kutu_id: kutuId, zarflar: [{ sira: 5, yuva, konma_ms: SIMDI, zarf: { x: "V" } }], son_sira: 5, devami: false }).replace(`"V"`, `"\\ud800"`), "gecersiz_mesaj");

  return {
    surum: S.VESTIYER_SURUMU,
    aciklama: "/vestiyer çerçeveleri. Geçersizlerde kod çözücünün kodudur (gecersiz_mesaj, protokol_uyumsuz, mesaj_cok_buyuk). " + UYARI,
    yukari,
    asagi,
    imza: {
      metinler: {
        kimlik: (["cihaz", "pc"] as const).map((rol) => ({ girdi: { rol, ...vk }, metin: S.vestiyerKimlikImzaMetni({ rol, ...vk }) })),
        bag: [{ girdi: { ...vk, bag_id: IPAD.bag_id }, metin: bagMetni }],
      },
      ornekler: [
        { ad: "cihaz kimlik imzası (iPad'in PC eşleşme anahtarı)", acik_anahtar: R.b64(R.spki(IPAD_CIHAZ.acik)), metin: kimlikCihaz, imza: imzaCihaz },
        { ad: "PC kimlik imzası", acik_anahtar: R.b64(PC_SPKI), metin: kimlikPc, imza: imzaPc },
        { ad: "bağ imzası (iPad'in bağ imza anahtarı)", acik_anahtar: IPAD.kart.imza_acik, metin: bagMetni, imza: bagImza },
      ],
    },
  };
}

// ---------------------------------------------------------------------------------------------
// Dosyalar
// ---------------------------------------------------------------------------------------------

const yaz = (x: unknown): string => `${JSON.stringify(x, null, 1)}\n`;

export function vektorleriUret(): Record<string, string> {
  const zarflar = zarfOrnekleri();
  const kripto = kriptoDosyasi();
  return {
    "turne-kripto.json": yaz(kripto),
    "turne-zarf.json": yaz({
      surum: S.TURNE_SURUMU,
      aciklama:
        "Tam zarflar → açılmış içerik ya da hata kodu. Her örnek adlandırılmış bağlamla (alıcının kimliği, güvendiği kartlar, bekleyen tanışmaları, şimdi) ve isteğe bağlı 'gorulen' (bu gönderenden işlenmiş zarf_id'ler) ile açılır; 'bekleyen_tanismalar' ya da 'guvenilenler' verilmişse bağlamınkinin yerine geçer. Bağlamdaki kartlar doğrulanmadan kullanılır (bir örnek bilerek geçersiz kartla çarpışma taklit eder). Bekleyen tanışma şimdi ≤ son + 5 dk iken canlıdır. " +
        UYARI,
      baglamlar: BAGLAMLAR,
      ornekler: zarflar,
    }),
    "turne-qr.json": yaz(qrDosyasi()),
    "turne-gorunum.json": yaz({
      surum: S.TURNE_SURUMU,
      aciklama: "Görünüm gövdeleri → alıcının bölüm bölüm denetimi (hoşgörülü) ve üreticinin katı şemasının kararı. 'tam_ornek' olanlar ekran işi için gerçekçi sayfalardır.",
      semalar: S.TURNE_GORUNUM_SEMALARI,
      ornekler,
    }),
    "turne-alici.json": yaz({
      surum: S.TURNE_SURUMU,
      aciklama: "Alıcı durum makinesi: açılmış (zarf denetimlerinden geçmiş) içerikler sırayla uygulanır; her adımın sonucu ve son durum. Durum gönderen başına: durum, tid (yalnız bekliyor), taban, dizin {sira, yuvalar: yuva → güncel sürüm}, son_sira, gorunumler (yuva → sira), semalar {sira, liste}.",
      senaryolar: senaryolar({ telefon: TELEFON.bag_id, ipad: IPAD.bag_id, ikinci_telefon: YABANCI.bag_id }, TID, ic.tanisma),
    }),
    "vestiyer-mesaj.json": yaz(vestiyerDosyasi()),
  };
}

if (process.argv[1] !== undefined && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const dizin = new URL("../../vektorler/", import.meta.url);
  for (const [ad, icerik] of Object.entries(vektorleriUret())) writeFileSync(new URL(ad, dizin), icerik);
  console.log("yazıldı");
}
