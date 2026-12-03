// Z10: "siteler ve aramalar" anahtarı Kulis modülünde: kapalıyken hiçbir profil okunmaz; açıkken kayıtlar yalnız
// gözlem günlüğüne gider; tam adres, yol, sorgu dizgesi ve sayfa başlığı hiçbir yere yazılmaz; arama metni servis
// günlüğüne girmez. Bütün adresler ve sorgular uydurmadır.
import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { satirCoz } from "../src/kulis-gunluk.ts";
import { kulisAyariCoz, kulisAyariYaz, kulisKur } from "../src/kulis.ts";
import type { GecmisOkumasi, GecmisPortu, GecmisSatiri, Kulis, KulisAyarIstegi, SiraliKayit } from "../src/kulis-tipler.ts";
import { ornekSatiri, sahteKulisDiski, sahteOlayGunlugu, sahteYoklayici } from "./kulis-sahte.ts";
import { sahteGunluk, sahteZaman } from "./sahte.ts";

const T0 = Date.parse("2031-03-04T10:00:00.000Z");
const SN = 1000;
const DK = 60 * SN;
const ACIK = kulisAyariYaz({ pc: { acik: true, basliklar: true } });
const SITELI = kulisAyariYaz({ pc: { acik: true, basliklar: true, siteler: true } });
const KAPALI_SITELI = kulisAyariYaz({ pc: { acik: false, basliklar: true, siteler: true } });

/** Diske, servis günlüğüne ve hata metnine hiçbir zaman girmemesi gerekenler. */
const YASAK = ["gizli-yol", "OTURUM-JETONU", "https://", "www.", "?", "SAYFA-BASLIGI", "sxsrf"];
const SORGU = "ozel arama metni";

const bosalt = (): Promise<void> => new Promise((coz) => setImmediate(coz));

function sahteGecmis() {
  const satirlar: GecmisSatiri[] = [];
  let degisme = 1;
  const p = {
    satirlar,
    profilCagrisi: 0,
    okumaCagrisi: 0,
    /** Profil listesi geçici olarak boş ("bos") ya da hata ("hata"): klasör o an okunamadı. */
    aksaklik: null as null | "bos" | "hata",
    ekle(url: string, an_ms: number): void {
      satirlar.push({ id: satirlar.length + 1, an_ms, url, gecis: 0x30000000, disaridan: false });
      degisme += 1;
    },
    port: {
      profiller: async () => {
        p.profilCagrisi += 1;
        if (p.aksaklik === "hata") throw new Error("EACCES");
        if (p.aksaklik === "bos") return [];
        return [{ anahtar: "chrome/Default", aile: "chromium" as const, degisme_ms: degisme, boyut: satirlar.length }];
      },
      oku: async (_a: string, sonraId: number, enErken: number, azami: number): Promise<GecmisOkumasi> => {
        p.okumaCagrisi += 1;
        return {
          durum: "tamam",
          satirlar: satirlar.filter((s) => s.id > sonraId && s.an_ms >= enErken).slice(0, azami),
          enBuyukId: satirlar.length,
        };
      },
    } satisfies GecmisPortu,
  };
  return p;
}

function ortam(ayar: string | null) {
  const disk = sahteKulisDiski();
  if (ayar !== null) disk.dosyalar.set("ayar.json", ayar);
  const zaman = sahteZaman(T0);
  const yoklayici = sahteYoklayici();
  const gunluk = sahteGunluk();
  const gecmis = sahteGecmis();
  let n = 0;
  const kulis: Kulis = kulisKur({
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    disk,
    yoklayici,
    olayGunlugu: sahteOlayGunlugu(""),
    rastgeleKimlik: () => `kimlik${++n}`.padEnd(16, "0"),
    gunluk,
    gecmis: gecmis.port,
  });
  return {
    disk,
    zaman,
    yoklayici,
    gunluk,
    gecmis,
    kulis,
    kayitlar(): SiraliKayit[] {
      const liste: SiraliKayit[] = [];
      for (const [ad, icerik] of disk.dosyalar) {
        if (!ad.startsWith("gunluk/")) continue;
        for (const s of icerik.split("\n")) {
          const k = s === "" ? null : satirCoz(s);
          if (k !== null) liste.push(k);
        }
      }
      return liste.sort((a, b) => a.sira - b.sira);
    },
    /** Dakikalık işler ve yoklayıcı örnekleriyle `ms` ilerler. */
    async ilerlet(ms: number): Promise<void> {
      for (let t = 0; t < ms; t += 5 * SN) {
        zaman.ilerlet(5 * SN);
        await bosalt();
        if (yoklayici.surecler.length > 0 && !yoklayici.son().durduruldu) yoklayici.son().satir(ornekSatiri({ exe: "chrome.exe", baslik: "SAYFA-BASLIGI - Google Chrome" }));
        await bosalt();
      }
    },
    servisGunlugu: (): string => JSON.stringify(gunluk.girdiler),
  };
}

describe("kulis siteler: anahtar (Z10)", () => {
  it("varsayılan kapalı: PC kaynağı açıkken bile hiçbir profil okunmaz, imleç dosyası oluşmaz", async () => {
    const o = ortam(ACIK);
    await o.kulis.baslat();
    o.gecmis.ekle("https://ornek.com/", T0 + DK);
    await o.ilerlet(40 * DK);
    assert.equal(o.gecmis.profilCagrisi + o.gecmis.okumaCagrisi, 0);
    assert.equal(o.disk.dosyalar.has("siteler.json"), false);
    assert.equal(o.kayitlar().some((k) => k.tip === "pc_ziyaret" || k.tip === "pc_arama"), false);
    await o.kulis.kapat();
  });

  it("PC kaynağı kapalıyken 'siteler' açık yazılmış olsa da hiçbir şey okunmaz ve diske tek bayt yazılmaz", async () => {
    const o = ortam(KAPALI_SITELI);
    await o.kulis.baslat();
    await o.ilerlet(40 * DK);
    assert.equal(o.gecmis.profilCagrisi + o.gecmis.okumaCagrisi, 0);
    assert.deepEqual(o.disk.yazilanlar, []);
    await o.kulis.kapat();
  });

  it("ayar çözme ve yazma: siteler yalnız açıkça true iken taşınır; eski ayar dosyası aynen kalır", () => {
    assert.deepEqual(kulisAyariCoz(SITELI), { pc: { acik: true, basliklar: true, siteler: true } });
    assert.deepEqual(kulisAyariCoz('{"pc":{"acik":true,"siteler":"evet"}}'), { pc: { acik: true, basliklar: true } });
    assert.equal(ACIK, kulisAyariYaz(kulisAyariCoz(ACIK)));
    assert.equal(ACIK.includes("siteler"), false);
  });
});

describe("kulis siteler: toplama ve küçültme (Z10)", () => {
  it("açılıştan sonraki ziyaret ve arama 15 dakikada bir günlüğe yazılır; açılıştan öncesi okunmaz", async () => {
    const o = ortam(SITELI);
    o.gecmis.ekle("https://acilistan-once.com/", T0 - DK);
    await o.kulis.baslat();
    assert.equal(JSON.parse(o.disk.dosyalar.get("siteler.json") ?? "{}").baslangic_ms, T0);
    o.gecmis.ekle("https://www.ornek.com/gizli-yol?oturum=OTURUM-JETONU", T0 + 2 * DK);
    o.gecmis.ekle(`https://www.google.com/search?q=${encodeURIComponent(SORGU)}&sxsrf=x`, T0 + 3 * DK);
    await o.ilerlet(16 * DK);
    const k = o.kayitlar().filter((x) => x.tip === "pc_ziyaret" || x.tip === "pc_arama");
    assert.deepEqual(
      k.map(({ sira: _s, ...x }) => x),
      [
        { tip: "pc_ziyaret", an_ms: T0 + 2 * DK, son_ms: T0 + 2 * DK, alan: "ornek.com", adet: 1 },
        { tip: "pc_ziyaret", an_ms: T0 + 3 * DK, son_ms: T0 + 3 * DK, alan: "google.com", adet: 1 },
        { tip: "pc_arama", an_ms: T0 + 3 * DK, motor: "google", sorgu: SORGU },
      ],
    );
    await o.kulis.kapat();
  });

  it("tam adres, yol, sorgu dizgesi ve başlık hiçbir dosyaya yazılmaz; arama metni ve alan servis günlüğüne girmez", async () => {
    const o = ortam(SITELI);
    await o.kulis.baslat();
    o.gecmis.ekle("https://www.ornek.com/gizli-yol?oturum=OTURUM-JETONU", T0 + 2 * DK);
    o.gecmis.ekle(`https://www.google.com/search?q=${encodeURIComponent(SORGU)}&sxsrf=x`, T0 + 3 * DK);
    await o.ilerlet(31 * DK);
    await o.kulis.kapat();
    const disk = o.disk.yazilanlar.join("\n");
    for (const y of YASAK) assert.equal(disk.includes(y), false, `diskte: ${y}`);
    // Sorgu yalnız gün dosyasında (gözlem günlüğü); imleç ve durum dosyasında yok.
    for (const [ad, icerik] of o.disk.dosyalar) if (!ad.startsWith("gunluk/")) assert.equal(icerik.includes(SORGU), false, ad);
    const servis = o.servisGunlugu();
    for (const y of [...YASAK, SORGU, "ozel", "ornek.com", "google.com"]) assert.equal(servis.includes(y), false, `serviste: ${y}`);
    assert.ok(servis.includes("siteler_okundu"));
  });

  it("anahtar kapanınca imleç dosyası ve kopya artıkları silinir; yeniden açılış yeni başlangıçtır", async () => {
    const o = ortam(SITELI);
    await o.kulis.baslat();
    o.disk.dosyalar.set("kopya/1234.1.db", "artik");
    o.gecmis.ekle("https://ornek.com/", T0 + DK);
    await o.ilerlet(16 * DK);
    const okuma = o.gecmis.okumaCagrisi;
    o.disk.dosyalar.set("ayar.json", ACIK);
    await o.ilerlet(DK);
    assert.equal(o.disk.dosyalar.has("siteler.json"), false);
    assert.equal([...o.disk.dosyalar.keys()].some((a) => a.startsWith("kopya/")), false);
    o.gecmis.ekle("https://kapaliyken.com/", T0 + 20 * DK);
    await o.ilerlet(30 * DK);
    assert.equal(o.gecmis.okumaCagrisi, okuma);
    // Yeniden açılış: kapalıyken yapılan ziyaret okunmaz.
    await o.kulis.gozlem.ayarla({ kaynak: "pc", acik: true, siteler: true } as KulisAyarIstegi);
    o.gecmis.ekle("https://yeniden.com/", o.zaman.simdi() + DK);
    await o.ilerlet(16 * DK);
    const alanlar = o.kayitlar().flatMap((k) => (k.tip === "pc_ziyaret" ? [k.alan] : []));
    assert.deepEqual(alanlar, ["ornek.com", "yeniden.com"]);
    await o.kulis.kapat();
  });

  it("kanal: welcome ve ayar 'siteler'i bildirir; siteler verilmeyen ayar onu korur; sil yeni kayıtları da siler", async () => {
    const o = ortam(SITELI);
    await o.kulis.baslat();
    assert.deepEqual((await o.kulis.gozlem.ozet()).kaynaklar, [{ kaynak: "pc", acik: true, basliklar: true, siteler: true }]);
    assert.deepEqual(await o.kulis.gozlem.ayarla({ kaynak: "pc", acik: true, basliklar: false }), [{ kaynak: "pc", acik: true, basliklar: false, siteler: true }]);
    o.gecmis.ekle("https://ornek.com/", T0 + DK);
    await o.ilerlet(16 * DK);
    assert.ok(o.kayitlar().some((k) => k.tip === "pc_ziyaret"));
    await o.kulis.gozlem.sil("pc");
    assert.equal(o.kayitlar().some((k) => k.tip === "pc_ziyaret" || k.tip === "pc_arama"), false);
    assert.deepEqual(await o.kulis.gozlem.ayarla({ kaynak: "pc", acik: true, siteler: false } as KulisAyarIstegi), [{ kaynak: "pc", acik: true, basliklar: false, siteler: false }]);
    assert.equal(o.disk.dosyalar.has("siteler.json"), false);
    await o.kulis.kapat();
  });

  for (const aksaklik of ["bos", "hata"] as const) {
    it(`profil listesi bir okumada ${aksaklik === "bos" ? "boş" : "hatalı"} gelirse imleç düşmez: okunmuş ziyaret yeniden yazılmaz`, async () => {
      const o = ortam(SITELI);
      await o.kulis.baslat();
      o.gecmis.ekle("https://bir.com/", T0 + DK);
      await o.ilerlet(16 * DK);
      o.gecmis.aksaklik = aksaklik;
      await o.ilerlet(15 * DK);
      o.gecmis.aksaklik = null;
      o.gecmis.ekle("https://iki.com/", o.zaman.simdi());
      await o.ilerlet(15 * DK);
      assert.deepEqual(o.kayitlar().flatMap((k) => (k.tip === "pc_ziyaret" ? [k.alan] : [])), ["bir.com", "iki.com"]);
      await o.kulis.kapat();
    });
  }

  it("açılışta (anahtar açıkken) önceki çökmeden kalan geçmiş kopyası hemen silinir", async () => {
    const o = ortam(SITELI);
    o.disk.dosyalar.set("kopya/1234.1.db", "artik");
    o.disk.dosyalar.set("kopya/1234.1.db-journal", "artik");
    await o.kulis.baslat();
    assert.equal([...o.disk.dosyalar.keys()].some((a) => a.startsWith("kopya/")), false);
    await o.kulis.kapat();
  });

  it("servis yeniden başlayınca imleçten sürer: aradaki ziyaretler kaybolmaz, okunanlar yinelenmez", async () => {
    const o = ortam(SITELI);
    await o.kulis.baslat();
    o.gecmis.ekle("https://bir.com/", T0 + DK);
    await o.ilerlet(16 * DK);
    await o.kulis.kapat();
    o.gecmis.ekle("https://iki.com/", T0 + 20 * DK);
    const o2 = kulisKur({
      saat: o.zaman.saat,
      zamanlayici: o.zaman.zamanlayici,
      disk: o.disk,
      yoklayici: o.yoklayici,
      olayGunlugu: sahteOlayGunlugu(""),
      rastgeleKimlik: () => "ffffffffffffffff",
      gunluk: o.gunluk,
      gecmis: o.gecmis.port,
    });
    await o2.baslat();
    await o.ilerlet(16 * DK);
    assert.deepEqual(o.kayitlar().flatMap((k) => (k.tip === "pc_ziyaret" ? [k.alan] : [])), ["bir.com", "iki.com"]);
    await o2.kapat();
  });
});
