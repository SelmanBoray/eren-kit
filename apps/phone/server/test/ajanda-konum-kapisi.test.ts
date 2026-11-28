/**
 * `bolge` ile `bolge_konumu` tek çift (telefonun `guncelle`'si), servis yolu uçtan uca: gerçek depo (`:memory:`),
 * gerçek ajanda modülü, `islemUygula`. Saf kural ve vektörler protokolde (`protocol/test/ajanda-konum-kapisi.test.ts`,
 * `ajanda-liste-birlesimi.json` `konum_kapisi`); burada servisin bölge tabanını kendi geçmişinden kurduğu, konumu
 * dayandığı bölge değişince ya da taban bilinmeyince uygulamadığı ve bunu `korunan_alanlar` ile bildirdiği sınanır.
 */
import assert from "node:assert/strict";
import { afterEach, describe, it } from "node:test";
import {
  AJANDA_SURUMU,
  type AjandaAsagi,
  type AjandaBolgeKonumu,
  type AjandaIslem,
  AjandaIslemSonucu,
  type AjandaKaydi,
  type AjandaYazar,
  ajandaAsagiSurume,
} from "@eren/protocol";
import { ajandaKur } from "../src/ajanda.ts";
import { depoAc } from "../src/depo.ts";
import type { CihazYonetimliDepo } from "../src/depo.ts";
import type { AjandaBagimliliklari, AjandaIslemSonucuGovdesi } from "../src/sozlesme.ts";
import { sahteGunluk, sahteRastgele, sahteTakvim, sahteZaman } from "./sahte.ts";

const T0 = 1_795_606_200_000;
const DILIM = "Europe/Istanbul";
const TEL = "cihaz_tel";
const PC = "cihaz_pc";

const acik: CihazYonetimliDepo[] = [];
afterEach(() => {
  for (const d of acik.splice(0)) d.kapat();
});

type DepoYuzu = AjandaBagimliliklari["depo"];
type Degisiklik = Extract<AjandaIslem, { islem: "guncelle" }>["degisiklik"];

const kur = () => {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, gunluk });
  acik.push(depo);
  const sayac = { satir: 0 };
  const yuz: DepoYuzu = new Proxy(depo, {
    get(h, ad, r) {
      if (ad === "ajandaGecmisi") {
        return (g: Parameters<DepoYuzu["ajandaGecmisi"]>[0]) => {
          const s = h.ajandaGecmisi(g);
          sayac.satir += s.length;
          return s;
        };
      }
      const v = Reflect.get(h, ad, r);
      return typeof v === "function" ? v.bind(h) : v;
    },
  });
  const ajanda = ajandaKur({ depo: yuz, takvim: sahteTakvim(DILIM), saat: zaman.saat, rastgele: sahteRastgele(), gunluk, turBaglami: () => null });
  ajanda.baslat();
  let n = 0;
  const islem = (cihaz: string, i: AjandaIslem): AjandaIslemSonucuGovdesi => {
    const islem_id = `i_${++n}`;
    const s = ajanda.islemUygula(cihaz, islem_id, i);
    AjandaIslemSonucu.parse({ v: AJANDA_SURUMU, type: "islem_sonucu", islem_id, ...s });
    return s;
  };
  const kayit = (id: string): AjandaKaydi => {
    const k = depo.ajandaKaydiGetir(id);
    assert.ok(k !== null);
    return k;
  };
  const ekle = (id: string, alan: { bolge?: string; bolge_konumu?: AjandaBolgeKonumu } = {}) =>
    islem(TEL, { islem: "ekle", kayit_id: id, tur: "gorev", baslik: "Süt al", hatirlatmalar: [], girdi_yolu: "elle", ...alan });
  const guncelle = (cihaz: string, id: string, temel: number, degisiklik: Degisiklik) =>
    islem(cihaz, { islem: "guncelle", kayit_id: id, temel_revizyon: temel, degisiklik });
  const sonSatir = (id: string) => depo.ajandaGecmisi({ kayit_id: id, adet: 1 })[0]!;
  return { depo, gunluk, kayit, ekle, guncelle, sonSatir, sayac };
};

const konum = (n: number): AjandaBolgeKonumu => ({ enlem_e6: 41_000_000 + n, boylam_e6: 29_000_000 + n, yaricap_m: 150 });
const K1 = konum(1);
const K2 = konum(2);
const K3 = konum(3);

const v2ye = (s: AjandaIslemSonucuGovdesi) => {
  const u = ajandaAsagiSurume({ v: AJANDA_SURUMU, type: "islem_sonucu", islem_id: "i_x", ...s } as AjandaAsagi, 2);
  assert.ok(u.ok);
  return (u.mesaj as { korunan_alanlar?: unknown }).korunan_alanlar;
};

/** Temel: bölge Market, konumu K1 (rev `r`). */
const hazirla = () => {
  const o = kur();
  o.ekle("k1", { bolge: "Market", bolge_konumu: K1 });
  return { o, r: o.kayit("k1").revizyon };
};

describe("konum kapısı (servis): bulgudaki yarış", () => {
  it("telefon yalnız konumu K2 yapar, araya PC bölgeyi Bakkal yapar: Bakkal, Market'in koordinatını almaz", () => {
    const { o, r } = hazirla();
    // PC bölgeyi Bakkal yapar (konum vermez): mevcut düşme kuralıyla Market'in konumu K1 kalkar.
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal" }).ok, true);
    assert.equal(o.kayit("k1").bolge_konumu, undefined);
    // Telefonun bekleyen düzenlemesi (temel r): Market'in yeni koordinatı K2 ve başlık.
    const s = o.guncelle(TEL, "k1", r, { baslik: "Süt ve ekmek al", bolge_konumu: K2 });
    const k = o.kayit("k1");
    assert.deepEqual(s, { ok: true, kayit_id: "k1", rev: k.revizyon, korunan_alanlar: ["bolge_konumu"] });
    assert.equal(k.bolge, "Bakkal");
    assert.equal(k.bolge_konumu, undefined, "Bakkal, Market'in koordinatıyla durmaz");
    assert.equal(k.baslik, "Süt ve ekmek al", "değişikliğin geri kalanı uygulanır");
    const g = o.sonSatir("k1");
    assert.equal(g.temel_revizyon, r);
    assert.deepEqual(g.korunan_alanlar, ["bolge_konumu"]);
    assert.deepEqual(Object.keys(g.sonraki), ["baslik"]);
    // Günlükte neden var, konum ve bölge adı yok.
    const satir = o.gunluk.bul("konum_uygulanmadi")[0];
    assert.ok(satir !== undefined);
    assert.equal(satir.alanlar?.neden, "bolge_degisti");
    assert.doesNotMatch(JSON.stringify(o.gunluk.girdiler.filter((x) => x.modul === "ajanda")), /Bakkal|Market|41000002/);
    // v2'ye uyarlamada v3 alanı düşer.
    assert.deepEqual(v2ye(s), []);
  });

  it("PC Bakkal'ı kendi konumuyla (K3) koyduysa telefonun K2'si onu da ezmez", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal", bolge_konumu: K3 }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.deepEqual(s, { ok: true, kayit_id: "k1", korunan_alanlar: ["bolge_konumu"] }, "başka değişiklik yok: rev'siz");
    assert.deepEqual(o.kayit("k1").bolge_konumu, K3);
  });

  it("konumu kaldırmak (null) da konum ifadesidir: Bakkal'ın konumu kalır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal", bolge_konumu: K3 }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: null });
    assert.deepEqual(s.korunan_alanlar, ["bolge_konumu"]);
    assert.deepEqual(o.kayit("k1").bolge_konumu, K3);
  });

  it("PC bölgeyi kaldırdıysa telefonun konumu uygulanmaz (bölgesiz konum tutarsız kayıt olurdu)", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: null }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.deepEqual(s, { ok: true, kayit_id: "k1", korunan_alanlar: ["bolge_konumu"] });
    assert.equal(o.kayit("k1").bolge, undefined);
    assert.equal(o.kayit("k1").bolge_konumu, undefined);
  });
});

describe("konum kapısı (servis): kapı açık", () => {
  it("bölge değişmediyse (araya başka alan yazıldı) konum uygulanır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { baslik: "Başka" }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").bolge_konumu, K2);
  });

  it("bölgenin yalnız yazılışı değiştiyse (MARKET) aynı yerdir: konum uygulanır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "MARKET" }).ok, true);
    assert.deepEqual(o.kayit("k1").bolge_konumu, K1, "aynı yer: mevcut kural konumu düşürmez");
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.equal(s.korunan_alanlar, undefined);
    assert.deepEqual(o.kayit("k1").bolge_konumu, K2);
  });

  it("telefon bölge ve konumu birlikte verir: çift birlikte uygulanır (son yazan kazanır)", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal" }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge: "Manav", bolge_konumu: K2 });
    assert.equal(s.korunan_alanlar, undefined);
    assert.equal(o.kayit("k1").bolge, "Manav");
    assert.deepEqual(o.kayit("k1").bolge_konumu, K2);
  });

  it("kendi kuyruk dizisi: birinci işlem bölgeyi Bakkal yapar, ikincisi (aynı temel) Bakkal'ın konumunu verir", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { bolge: "Bakkal" }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.equal(s.korunan_alanlar, undefined, "telefonun kendi satırı tabana işlenir");
    assert.deepEqual(o.kayit("k1").bolge_konumu, K2);
  });

  it("öteki cihazın satırı tabana işlenmez: PC'nin aynı temelli dizisinde de kapı kapanır", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(TEL, "k1", r, { bolge: "Bakkal" }).ok, true);
    const s = o.guncelle(PC, "k1", r, { bolge_konumu: K2 });
    assert.deepEqual(s.korunan_alanlar, ["bolge_konumu"]);
  });

  it("verilen konum güncel konumla aynıysa bildirim yok", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal", bolge_konumu: K2 }).ok, true);
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.deepEqual(s, { ok: true, kayit_id: "k1" });
  });
});

describe("konum kapısı (servis): taban bilinmiyor", () => {
  it("temel ileride: konum uygulanmaz, bildirilir, geri kalan uygulanır", () => {
    const { o, r } = hazirla();
    const s = o.guncelle(TEL, "k1", r + 5, { baslik: "Yeni", bolge_konumu: K2 });
    assert.deepEqual(s.korunan_alanlar, ["bolge_konumu"]);
    assert.deepEqual(o.kayit("k1").bolge_konumu, K1);
    assert.equal(o.kayit("k1").baslik, "Yeni");
    const satir = o.gunluk.bul("konum_uygulanmadi")[0];
    assert.ok(satir !== undefined);
    assert.equal(satir.alanlar?.neden, "taban_yok");
    assert.equal(satir.alanlar?.taban_yok, "temel_ileride");
  });

  it("temel kaydın satırı değil (başka kaydın revizyonu): konum uygulanmaz", () => {
    const o = kur();
    o.ekle("k0");
    const yabanci = o.kayit("k0").revizyon;
    o.ekle("k1", { bolge: "Market", bolge_konumu: K1 });
    const s = o.guncelle(TEL, "k1", yabanci, { bolge_konumu: K2 });
    assert.deepEqual(s, { ok: true, kayit_id: "k1", korunan_alanlar: ["bolge_konumu"] });
    assert.deepEqual(o.kayit("k1").bolge_konumu, K1);
  });

  it("liste alanıyla birlikte: tek geçmiş okuması, korunan kanonik sırada (bolge_konumu, ekler)", () => {
    const o = kur();
    const ek = (id: string) => ({ ek_id: `ek_${id}`, mime: "image/jpeg", bayt: 1000, ozet: "cd".repeat(32), olusturma_ms: T0 });
    o.ekle("k1", { bolge: "Market", bolge_konumu: K1 });
    const r0 = o.kayit("k1").revizyon;
    assert.equal(o.guncelle(TEL, "k1", r0, { ekler: [ek("X"), ek("B")] }).ok, true);
    const ileride = o.kayit("k1").revizyon + 3;
    o.sayac.satir = 0;
    const s = o.guncelle(TEL, "k1", ileride, { ekler: [ek("X")], bolge_konumu: K2 });
    assert.deepEqual(s.korunan_alanlar, ["bolge_konumu", "ekler"]);
    // Temel ileride: geçmiş okunmaz bile.
    assert.equal(o.sayac.satir, 0);
  });
});

describe("konum kapısı (servis): etkilenmeyenler", () => {
  it("v2 telefon (v3 alanı yazmaz): yalnız tekil alan; geçmiş okunmaz, konum ve bölge yerinde", () => {
    const { o, r } = hazirla();
    assert.equal(o.guncelle(PC, "k1", r, { bolge: "Bakkal", bolge_konumu: K3 }).ok, true);
    o.sayac.satir = 0;
    const s = o.guncelle(TEL, "k1", r, { baslik: "v2 düzenlemesi" });
    assert.equal(s.korunan_alanlar, undefined);
    assert.equal(o.sayac.satir, 0, "konum yoksa taban kurulmaz");
    const k = o.kayit("k1");
    assert.equal(k.bolge, "Bakkal");
    assert.deepEqual(k.bolge_konumu, K3);
    assert.equal(k.baslik, "v2 düzenlemesi");
  });

  it("asistan aracının bölge değişikliği: mevcut düşme kuralı; ardından telefonun eski tabanlı konumu uygulanmaz", () => {
    const { o, r } = hazirla();
    // Araç yolu `ajandaDegisikligiUygula`'yı doğrudan kullanır; burada onun yazdığı satır depoya doğrudan yazılır.
    const ARAC: AjandaYazar = { yol: "sohbet_araci", tur_kokeni: "insan", sohbet_id: "ana" };
    const k = o.kayit("k1");
    const { revizyon: _r, guncelleme_ms: _g, bolge_konumu: _k, ...govde } = k;
    o.depo.ajandaDegisiklikYaz({
      kayit: { ...govde, bolge: "Bakkal" },
      girdi: { islem: "guncelle", yazar: ARAC, onceki: { bolge: "Market", bolge_konumu: K1 }, sonraki: { bolge: "Bakkal", bolge_konumu: null } },
      ts_ms: T0,
    });
    const s = o.guncelle(TEL, "k1", r, { bolge_konumu: K2 });
    assert.deepEqual(s.korunan_alanlar, ["bolge_konumu"]);
    assert.equal(o.kayit("k1").bolge_konumu, undefined);
  });
});
