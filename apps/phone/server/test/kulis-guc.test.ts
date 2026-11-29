import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { boslukSinifla, gucOlaylariCoz, gucSorgusu } from "../src/kulis-guc.ts";
import type { ZamanAraligi } from "../src/kulis-tipler.ts";
import { GENEL, GUC, olayXml, SORUN } from "./kulis-sahte.ts";

const ms = (iso: string): number => Date.parse(iso);
const aralik = (bas: string, bit: string): ZamanAraligi => ({ bas: ms(bas), bit: ms(bit) });
const sinifla = (bosluk: ZamanAraligi, xml: string): [string, string, string][] =>
  boslukSinifla(bosluk, gucOlaylariCoz(xml)).map((k) => [k.hal, new Date(k.bas_ms).toISOString(), new Date(k.bit_ms).toISOString()]);

describe("kulis-guc: sorgu ve çözme", () => {
  it("sorgu yalnız güç sağlayıcılarını, bilinen kimlikleri ve verilen aralığı ister", () => {
    const q = gucSorgusu(aralik("2031-03-04T05:06:07.000Z", "2031-03-04T09:00:00.000Z"));
    for (const parca of [GUC, GENEL, SORUN, "EventID=42", "EventID=107", "EventID=506", "EventID=507", "EventID=12", "EventID=13", "EventID=1 "]) {
      assert.ok(q.includes(parca), parca);
    }
    assert.ok(q.includes("@SystemTime>='2031-03-04T05:06:07.000Z'"));
    assert.ok(q.includes("@SystemTime<='2031-03-04T09:00:00.000Z'"));
  });

  it("olaylar zaman sırasıyla çözülür; tanınmayan sağlayıcı ve kimlik atlanır", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 107, an: "2031-03-04T08:00:00.1234567Z" },
      { saglayici: GUC, kimlik: 42, an: "2031-03-04T06:00:00.7654321Z" },
      { saglayici: GUC, kimlik: 41, an: "2031-03-04T07:00:00.0000000Z" },
      { saglayici: "Baska-Saglayici", kimlik: 42, an: "2031-03-04T07:00:00.0000000Z" },
      { saglayici: GENEL, kimlik: 13, an: "2031-03-04T09:00:00.0000000Z" },
      { saglayici: GENEL, kimlik: 12, an: "2031-03-04T09:01:00.0000000Z" },
      { saglayici: SORUN, kimlik: 1, an: "2031-03-04T08:00:02.0000000Z" },
    ]);
    assert.deepEqual(gucOlaylariCoz(xml), [
      { anMs: ms("2031-03-04T06:00:00.765Z"), tur: "uyku_bas" },
      { anMs: ms("2031-03-04T08:00:00.123Z"), tur: "uyanis" },
      { anMs: ms("2031-03-04T08:00:02.000Z"), tur: "uyanis" },
      { anMs: ms("2031-03-04T09:00:00.000Z"), tur: "kapanis_bas" },
      { anMs: ms("2031-03-04T09:01:00.000Z"), tur: "acilis" },
    ]);
  });

  it("saat düzeltmesi yalnız donanım saatinden ve en az bir dakikalık ileri sıçramaysa sayılır", () => {
    const duzeltme = (neden: string, eski: string, yeni: string) => ({
      saglayici: GENEL,
      kimlik: 1,
      an: yeni,
      veri: { NewTime: yeni, OldTime: eski, Reason: neden },
    });
    const xml = olayXml([
      duzeltme("1", "2031-03-04T01:00:00.0000000Z", "2031-03-04T05:00:00.0000000Z"), // uygulama değiştirdi
      duzeltme("2", "2031-03-04T06:00:19.5963042Z", "2031-03-04T06:00:17.5000000Z"), // küçük geri adım
      duzeltme("2", "2031-03-04T06:00:22.5990766Z", "2031-03-04T09:24:55.5000000Z"),
    ]);
    assert.deepEqual(gucOlaylariCoz(xml), [{ anMs: ms("2031-03-04T09:24:55.500Z"), tur: "saat_duzeltme", eskiMs: ms("2031-03-04T06:00:22.599Z") }]);
  });

  it("bozuk ve boş girdi boş liste verir", () => {
    assert.deepEqual(gucOlaylariCoz(""), []);
    assert.deepEqual(gucOlaylariCoz("<Event><System><EventID>42</EventID></System></Event>"), []);
  });
});

describe("kulis-guc: boşluğu sınıflama (§5.1)", () => {
  const BOSLUK = aralik("2031-03-04T06:00:00.000Z", "2031-03-04T10:00:00.000Z");

  it("uykuya giriş ve dönüş arası uykudur; dışı kayıtsız kalır", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 42, an: "2031-03-04T06:10:00.0000000Z" },
      { saglayici: GUC, kimlik: 107, an: "2031-03-04T09:50:00.0000000Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [["uyku", "2031-03-04T06:10:00.000Z", "2031-03-04T09:50:00.000Z"]]);
  });

  it("hazırda bekletme: dönüş olayı bayat saatle damgalanır, gerçek dönüş saat düzeltmesinin yeni saatidir", () => {
    // Bu makinede ölçülen dizinin biçimi: 42, (küçük geri düzeltme), 107 bayat, büyük ileri düzeltme.
    const xml = olayXml([
      { saglayici: GUC, kimlik: 42, an: "2031-03-04T06:00:07.5180457Z" },
      { saglayici: GENEL, kimlik: 1, an: "2031-03-04T06:00:19.5976598Z", veri: { NewTime: "2031-03-04T06:00:17.5000000Z", OldTime: "2031-03-04T06:00:19.5963042Z", Reason: "2" } },
      { saglayici: GUC, kimlik: 107, an: "2031-03-04T06:00:22.5989443Z" },
      { saglayici: GENEL, kimlik: 1, an: "2031-03-04T09:24:55.5006029Z", veri: { NewTime: "2031-03-04T09:24:55.5000000Z", OldTime: "2031-03-04T06:00:22.5990766Z", Reason: "2" } },
      { saglayici: SORUN, kimlik: 1, an: "2031-03-04T09:24:58.5252257Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [["uyku", "2031-03-04T06:00:07.518Z", "2031-03-04T09:24:55.500Z"]]);
  });

  it("modern bekleme: 506 ve 507 çiftleri; anında yeniden giriş tek aralıkta birleşir", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T06:05:22.0412509Z" },
      { saglayici: GUC, kimlik: 507, an: "2031-03-04T06:05:47.7418983Z" },
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T06:05:47.7426152Z" },
      { saglayici: GUC, kimlik: 507, an: "2031-03-04T06:32:37.0912118Z" },
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T08:00:00.0000000Z" },
      { saglayici: GUC, kimlik: 507, an: "2031-03-04T09:00:00.0000000Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [
      ["uyku", "2031-03-04T06:05:22.041Z", "2031-03-04T06:32:37.091Z"],
      ["uyku", "2031-03-04T08:00:00.000Z", "2031-03-04T09:00:00.000Z"],
    ]);
  });

  it("kapanış ve açılış arası kapalıdır", () => {
    const xml = olayXml([
      { saglayici: GENEL, kimlik: 13, an: "2031-03-04T06:30:17.0005562Z" },
      { saglayici: GENEL, kimlik: 12, an: "2031-03-04T09:30:29.2079776Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [["kapali", "2031-03-04T06:30:17.000Z", "2031-03-04T09:30:29.207Z"]]);
  });

  it("kapanış olayı olmayan açılış (beklenmedik kapanma) hiçbir şey kanıtlamaz", () => {
    const xml = olayXml([{ saglayici: GENEL, kimlik: 12, an: "2031-03-04T09:30:29.2079776Z" }]);
    assert.deepEqual(sinifla(BOSLUK, xml), []);
  });

  it("olay yoksa aralık kayıtsız kalır", () => {
    assert.deepEqual(sinifla(BOSLUK, ""), []);
  });

  it("uykudan sonra kapanış: önce uyku, sonra kapalı", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T06:10:00.0000000Z" },
      { saglayici: GENEL, kimlik: 13, an: "2031-03-04T07:00:00.0000000Z" },
      { saglayici: GENEL, kimlik: 12, an: "2031-03-04T09:00:00.0000000Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [
      ["uyku", "2031-03-04T06:10:00.000Z", "2031-03-04T07:00:00.000Z"],
      ["kapali", "2031-03-04T07:00:00.000Z", "2031-03-04T09:00:00.000Z"],
    ]);
  });

  it("aralıklar boşluğun sınırlarına kırpılır", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T05:00:00.0000000Z" }, // boşluktan önce başladı
      { saglayici: GUC, kimlik: 507, an: "2031-03-04T07:00:00.0000000Z" },
      { saglayici: GUC, kimlik: 506, an: "2031-03-04T09:00:00.0000000Z" }, // boşluk bittiğinde hâlâ beklemede
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [
      ["uyku", "2031-03-04T06:00:00.000Z", "2031-03-04T07:00:00.000Z"],
      ["uyku", "2031-03-04T09:00:00.000Z", "2031-03-04T10:00:00.000Z"],
    ]);
  });

  it("boşluktan sonraki olaylar sayılmaz", () => {
    const xml = olayXml([
      { saglayici: GUC, kimlik: 42, an: "2031-03-04T10:00:05.0000000Z" },
      { saglayici: GUC, kimlik: 107, an: "2031-03-04T11:00:00.0000000Z" },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), []);
  });

  it("giriş olayı olmadan büyük saat sıçraması da uykuyu kanıtlar", () => {
    const xml = olayXml([
      { saglayici: GENEL, kimlik: 1, an: "2031-03-04T09:00:00.0000000Z", veri: { NewTime: "2031-03-04T09:00:00.0000000Z", OldTime: "2031-03-04T06:20:00.0000000Z", Reason: "2" } },
    ]);
    assert.deepEqual(sinifla(BOSLUK, xml), [["uyku", "2031-03-04T06:20:00.000Z", "2031-03-04T09:00:00.000Z"]]);
  });
});
