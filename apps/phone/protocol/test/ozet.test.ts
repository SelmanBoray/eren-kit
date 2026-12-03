/**
 * `/ozet` sözleşmesi (Ezber Z11; `docs/OZET.md`, EZBER.md §5). Vektörler `vektorler/ozet-mesaj.json`: Kotlin
 * istemcisi aynı dosyayı kendi çözücüsüyle sınar. "Özet şeması kapalı" değişmezi (EZBER.md §6.4 e) aşağıdaki
 * yapı testleriyle şemanın kendisinden sabitlenir: koordinat, ileti metni, arama sorgusu ve pencere başlığı
 * taşıyabilecek alan yoktur.
 */
import assert from "node:assert/strict";
import { createPublicKey, verify } from "node:crypto";
import { readFileSync } from "node:fs";
import { describe, it } from "node:test";
import type { z } from "zod";
import {
  ajandaKimlikImzaMetni,
  gozlemKimlikImzaMetni,
  GozlemYukari,
  HATA_KODLARI,
  Imza,
  kimlikImzaMetni,
  Nonce,
  OpakId,
  OZET_AZAMI_CERCEVE,
  OZET_IMZA_ONEKI,
  OZET_KANAL_HATALARI,
  OZET_SINIRLARI,
  OZET_SURUMU,
  OZET_YUKARI_SEMALARI,
  OzetAd,
  OzetAlan,
  ozetAsagiCoz,
  OzetEzberAnahtari,
  OzetGovdesi,
  ozetGovdeBayti,
  OzetGun,
  OzetKod,
  ozetKapsamdaMi,
  ozetKimlikImzaMetni,
  OzetNotGirdisi,
  OzetSira,
  OzetYukari,
  ozetYukariCoz,
} from "../src/index.ts";
import type { ImzaRolu } from "../src/index.ts";

type Oge = { ad: string; ham: string; gecerli: boolean; tur?: string; kod?: string };
interface Dosya {
  surum: number;
  asagi: Oge[];
  yukari: Oge[];
  imza: {
    metinler: { girdi: { rol: ImzaRolu; device_id: string; client_nonce: string; server_nonce: string }; metin: string }[];
    ornek: { acik_anahtar: string; metin: string; imza: string };
  };
}

const dosya = JSON.parse(readFileSync(new URL("../vektorler/ozet-mesaj.json", import.meta.url), "utf8")) as Dosya;

const dene = (yon: Oge[], coz: (ham: string) => { ok: boolean; mesaj?: { type: string }; kod?: string }): void => {
  assert.ok(yon.length > 0);
  for (const o of yon) {
    const s = coz(o.ham);
    if (o.gecerli) {
      assert.equal(s.ok, true, o.ad);
      assert.equal(s.mesaj?.type, o.tur, o.ad);
    } else {
      assert.equal(s.ok, false, o.ad);
      assert.equal(s.kod, o.kod, o.ad);
    }
  }
};

const tamOzet = (): { v: number; type: string; gun: string; govde: Record<string, unknown> } => {
  const o = dosya.yukari.find((x) => x.ad === "ozet bütün bölümler");
  assert.ok(o);
  return JSON.parse(o.ham);
};

describe("özet vektörleri", () => {
  it("sürüm, adlar yön içinde tekil", () => {
    assert.equal(dosya.surum, OZET_SURUMU);
    for (const yon of [dosya.asagi, dosya.yukari]) assert.equal(new Set(yon.map((o) => o.ad)).size, yon.length);
  });

  it("aşağı yön çözücüyle aynı sonucu verir", () => dene(dosya.asagi, ozetAsagiCoz));
  it("yukarı yön çözücüyle aynı sonucu verir", () => dene(dosya.yukari, ozetYukariCoz));

  it("her mesaj türünden geçerli örnek var", () => {
    const asagi = new Set(dosya.asagi.filter((o) => o.gecerli).map((o) => o.tur));
    assert.deepEqual([...asagi].sort(), ["alindi", "auth_challenge", "error", "notlar", "tamam", "welcome"]);
    const yukari = new Set(dosya.yukari.filter((o) => o.gecerli).map((o) => o.tur));
    assert.deepEqual([...yukari].sort(), Object.keys(OZET_YUKARI_SEMALARI).sort());
  });

  it("tam örnek gövdenin her bölümünü taşır", () => {
    assert.deepEqual(Object.keys(tamOzet().govde).sort(), Object.keys(OzetGovdesi.shape).sort());
  });

  it("imza metni vektörü ve gerçek P-256 imzası", () => {
    for (const { girdi, metin } of dosya.imza.metinler) assert.equal(ozetKimlikImzaMetni(girdi), metin);
    const { acik_anahtar, metin, imza } = dosya.imza.ornek;
    const anahtar = createPublicKey({ key: Buffer.from(acik_anahtar, "base64"), format: "der", type: "spki" });
    assert.equal(verify("sha256", Buffer.from(metin, "utf8"), anahtar, Buffer.from(imza, "base64")), true);
    assert.equal(verify("sha256", Buffer.from(`${metin}x`, "utf8"), anahtar, Buffer.from(imza, "base64")), false);
  });
});

describe("özet kimliği, kapsam, hatalar, sınırlar", () => {
  const g = { device_id: "aj-1", client_nonce: "A".repeat(32), server_nonce: "B".repeat(32) };

  it("imza metni öteki kanallarınkinden ayrıdır, rol metne girer", () => {
    const tel = ozetKimlikImzaMetni({ rol: "telefon", ...g });
    assert.ok(tel.startsWith(`${OZET_IMZA_ONEKI}\ntelefon\nkanal:ozet\nkapsam:ajanda\n`));
    assert.notEqual(tel, ozetKimlikImzaMetni({ rol: "pc", ...g }));
    assert.notEqual(tel, gozlemKimlikImzaMetni({ rol: "telefon", ...g }));
    assert.notEqual(tel, ajandaKimlikImzaMetni({ rol: "telefon", ...g }));
    assert.notEqual(tel, kimlikImzaMetni({ rol: "telefon", kanal: "sohbet", ...g }));
  });

  it("yalnız ajanda kapsamı açar", () => {
    assert.equal(ozetKapsamdaMi("ajanda"), true);
    assert.equal(ozetKapsamdaMi("sohbet"), false);
  });

  it("hata kümesi: HATA_KODLARI altkümesi ve yalnız bu kanala özgü `kapali`", () => {
    for (const k of OZET_KANAL_HATALARI) {
      if (k === "kapali") assert.ok(!(HATA_KODLARI as readonly string[]).includes(k));
      else assert.ok((HATA_KODLARI as readonly string[]).includes(k), k);
    }
    assert.ok(!(OZET_KANAL_HATALARI as readonly string[]).includes("eslestirme_kapali"));
  });

  it("sınırlar: en büyük gövde yukarı çerçeveye, en büyük not sayfası aşağı çerçeveye sığar", () => {
    assert.ok(OZET_SINIRLARI.GOVDE_BAYT + 1024 < OZET_AZAMI_CERCEVE.YUKARI);
    assert.ok(OZET_SINIRLARI.NOTLAR_BAYT + 1024 < OZET_AZAMI_CERCEVE.ASAGI);
    // En uzun not (600 tırnak, JSON'da 1 200 bayt; 600 üç baytlık harf 1 800) sayfa bayt sınırında kalır.
    assert.ok(OZET_SINIRLARI.NOTLAR_ADET * (OZET_SINIRLARI.NOT_METNI * 3 + 512) < OZET_SINIRLARI.NOTLAR_BAYT);
  });

  it("gövde bayt ölçüsü UTF-8'dir", () => {
    assert.equal(ozetGovdeBayti({ a: "ş" }), 10);
  });

  it("not girdisi: tür ve öneri tutarlı", () => {
    assert.equal(OzetNotGirdisi.safeParse({ tur: "not", metin: "a", dayanak_gunler: [] }).success, true);
    assert.equal(OzetNotGirdisi.safeParse({ tur: "oneri", metin: "a", dayanak_gunler: [] }).success, false);
    assert.equal(OzetNotGirdisi.safeParse({ tur: "not", metin: "a", dayanak_gunler: [], baglanti: "https://ornek.com" }).success, false);
  });

  it("gün: gerçek takvim günü", () => {
    for (const iyi of ["2026-12-03", "2028-02-29"]) assert.equal(OzetGun.safeParse(iyi).success, true, iyi);
    for (const kotu of ["2026-02-29", "2026-13-01", "2026-1-01", "26-12-03", "2026-12-03T00:00", "1999-12-31"]) {
      assert.equal(OzetGun.safeParse(kotu).success, false, kotu);
    }
  });
});

// ---------------------------------------------------------------------------------------------
// Kapalı özet şeması (EZBER.md §5.2 "Asla girmez", §6.4 e, §11 soru 3, 4, 9).
// ---------------------------------------------------------------------------------------------

type Sema = z.ZodType & {
  _zod: {
    def: {
      type: string;
      innerType?: Sema;
      shape?: Record<string, Sema>;
      catchall?: Sema;
      element?: Sema;
      checks?: { _zod: { def: { check: string; maximum?: number; format?: string } } }[];
    };
  };
};
type Denetim = { check: string; maximum?: number; format?: string };
const denetimler = (s: Sema): Denetim[] => (s._zod.def.checks ?? []).map((c) => c._zod.def as Denetim);
const enCokAdet = (s: Sema): number | undefined => denetimler(s).find((c) => c.check === "max_length")?.maximum;
const tamSayiMi = (s: Sema): boolean => denetimler(s).some((c) => c.check === "number_format" && c.format === "safeint");

/** Özette izinli metin şemaları: hepsi tek satırlık, kısa ve sabit biçimli. */
const IZINLI_METIN: ReadonlyMap<z.ZodType, string> = new Map<z.ZodType, string>([
  [OzetAd, "ad"],
  [OzetKod, "kod"],
  [OzetGun, "gün"],
  [OzetAlan, "alan adı"],
  [OzetEzberAnahtari, "ezber anahtarı"],
]);

/** Şemayı dolaşır; her yaprağı `yol` ve şemasıyla verir. */
const dolas = (s: Sema, yol: string, f: (yol: string, s: Sema) => void): void => {
  const t = s._zod.def.type;
  if (t === "optional" || t === "nullable") return dolas(s._zod.def.innerType as Sema, yol, f);
  f(yol, s);
  if (t === "object") for (const [a, x] of Object.entries(s._zod.def.shape ?? {})) dolas(x, `${yol}.${a}`, f);
  if (t === "array") dolas(s._zod.def.element as Sema, `${yol}[]`, f);
};

describe("özet şeması kapalı: metin, koordinat, ince zaman serisi taşıyamaz", () => {
  const govde = OzetGovdesi as unknown as Sema;

  it("her nesne katı, her dizi sınırlı, her sayı tam sayı, her metin izinli kısa bir biçim", () => {
    const ihlaller: string[] = [];
    dolas(govde, "govde", (yol, s) => {
      const t = s._zod.def.type;
      if (t === "object") {
        if (s._zod.def.catchall?._zod.def.type !== "never") ihlaller.push(`${yol}: katı değil`);
      } else if (t === "array") {
        if (!((enCokAdet(s) ?? Infinity) <= 50)) ihlaller.push(`${yol}: sınırsız dizi`);
      } else if (t === "number") {
        if (s.safeParse(1.5).success || s.safeParse(30.25).success) ihlaller.push(`${yol}: kesirli sayı kabul ediyor`);
        if (!tamSayiMi(s)) ihlaller.push(`${yol}: tam sayı değil`);
      } else if (t === "string") {
        if (!IZINLI_METIN.has(s)) ihlaller.push(`${yol}: izinsiz metin alanı`);
      } else if (t !== "boolean" && t !== "enum" && t !== "literal") {
        ihlaller.push(`${yol}: ${t}`);
      }
    });
    assert.deepEqual(ihlaller, []);
  });

  it("izinli metin şemaları çok satırlı, uzun ya da denetim karakterli metni reddeder", () => {
    for (const [s, ad] of IZINLI_METIN) {
      for (const kotu of ["iki\nsatır", "sekme\tvar", "a‮b", "a b", "x".repeat(161), ""]) {
        assert.equal(s.safeParse(kotu).success, false, `${ad}: ${JSON.stringify(kotu.slice(0, 20))}`);
      }
    }
    assert.equal(OzetAd.safeParse("a".repeat(48)).success, true);
    assert.equal(OzetAd.safeParse("a".repeat(49)).success, false);
  });

  it("alan adlarında içerik taşıyacak alan yok", () => {
    const yasak = /metin|mesaj|ileti|sorgu|arama|baslik|pencere|enlem|boylam|koordinat|cumle|^(?:url|adres|konum|parca|video|govde)$/;
    const ihlaller: string[] = [];
    dolas(govde, "govde", (yol) => {
      const son = yol.split(".").at(-1)?.replace("[]", "") ?? "";
      if (yol !== "govde" && yasak.test(son)) ihlaller.push(yol);
    });
    assert.deepEqual(ihlaller, []);
  });

  it("geçerli tam özetin her nesnesine eklenen alan reddedilir", () => {
    const yollar: (string | number)[][] = [];
    const topla = (d: unknown, yol: (string | number)[]): void => {
      if (Array.isArray(d)) d.forEach((x, i) => topla(x, [...yol, i]));
      else if (typeof d === "object" && d !== null) {
        yollar.push(yol);
        for (const [a, x] of Object.entries(d)) topla(x, [...yol, a]);
      }
    };
    const m = tamOzet();
    topla(m.govde, []);
    assert.ok(yollar.length >= 15, String(yollar.length));
    for (const yol of yollar) {
      for (const [alan, deger] of [["metin", "{ileti}"], ["sorgu", "{sorgu}"], ["enlem", 41.0082], ["baslik", "{baslik}"]] as const) {
        const kopya = structuredClone(m);
        let hedef: Record<string | number, unknown> = kopya.govde;
        for (const p of yol) hedef = hedef[p] as Record<string | number, unknown>;
        hedef[alan] = deger;
        assert.equal(ozetYukariCoz(JSON.stringify(kopya)).ok, false, `${yol.join(".")} + ${alan}`);
      }
    }
  });

  it("aramaya dayanan ezber anahtarı ve türü tutmaz", () => {
    assert.equal(OzetEzberAnahtari.safeParse("rutin.yer:Y3:sal:10:00-12:00").success, true);
    // İçinde "arama" harfleri geçen ad (yer, kanal, proje) aramaya dayanmaz: bütün özet bunun için düşmemeli.
    for (const iyi of ["rutin.yer:Karaman:sal:10:00-12:00", "ilgi.medya:Karamanlı Haber", "ilgi.proje:parametre-arama-motoru"]) {
      assert.equal(OzetEzberAnahtari.safeParse(iyi).success, true, iyi);
    }
    for (const kotu of ["ilgi.arama:{sozcuk}", "degisim:ilgi.arama:{sozcuk}", "degisim:ILGI.ARAMA", "bilinmeyen.tur:x", "rutin.yer:", "rutin.yer::x"]) {
      assert.equal(OzetEzberAnahtari.safeParse(kotu).success, false, kotu);
    }
  });
});

// ---------------------------------------------------------------------------------------------
// Öteki yukarı çerçeveler veri taşımaz; `/gozlem` `ozet`'i tanımaz.
// ---------------------------------------------------------------------------------------------

const IZINLI_KIMLIK: ReadonlySet<z.ZodType> = new Set<z.ZodType>([OpakId, Nonce, Imza, OzetSira]);

describe("yukarı çerçeveler", () => {
  it("yukarı birleşimi tam olarak listelenen altı çerçevedir", () => {
    assert.equal(OzetYukari.options.length, Object.keys(OZET_YUKARI_SEMALARI).length);
    for (const s of Object.values(OZET_YUKARI_SEMALARI)) assert.ok(OzetYukari.options.includes(s as never));
  });

  it("`ozet` dışındaki yukarı çerçeveler yalnız kimlik, mantıksal ve tam sayı taşır", () => {
    const ihlaller: string[] = [];
    for (const [tur, sema] of Object.entries(OZET_YUKARI_SEMALARI)) {
      if (tur === "ozet") continue;
      const def = (sema as unknown as Sema)._zod.def;
      if (def.catchall?._zod.def.type !== "never") ihlaller.push(`${tur}: katı değil`);
      for (const [alan, s0] of Object.entries(def.shape ?? {})) {
        let s = s0;
        while (s._zod.def.type === "optional") s = s._zod.def.innerType as Sema;
        const t = s._zod.def.type;
        if (IZINLI_KIMLIK.has(s) || t === "literal" || t === "boolean") continue;
        if (t === "number" && tamSayiMi(s)) continue;
        ihlaller.push(`${tur}.${alan}: ${t}`);
      }
    }
    assert.deepEqual(ihlaller, []);
  });

  it("`/gozlem` özet çerçevesini tanımaz (veri yine yalnız `/ozet`'ten çıkar)", () => {
    const o = dosya.yukari.find((x) => x.ad === "ozet yalnız kapsam");
    assert.ok(o);
    assert.equal(GozlemYukari.safeParse(JSON.parse(o.ham)).success, false);
  });
});
