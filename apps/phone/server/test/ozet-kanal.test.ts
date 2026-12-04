/**
 * Gateway `/ozet` kanalı (Ezber Z11; `docs/OZET.md`). Gerçek gateway, gerçek depo (`:memory:`), gerçek P-256;
 * sahte WebSocket, sahte zaman ve bellekte sahte özet yüzü (çağrıları kaydeder). Gerçek soket ve gerçek disk:
 * `ozet-uctan-uca.test.ts`.
 *
 * - Yol ve bağımlılık: `/ozet` yalnız `ozet` verilince dinlenir; öteki yolların sınırları değişmez.
 * - `/gozlem` özet çerçevesini taşıyamaz (yukarı veri yine yalnız `/ozet`'ten).
 * - Sınırlar: `ayar`+`sil` dakikada 10, `ozet` cihaz başına saatte 24, sırada en çok 4 iş.
 * - Yetki yoklaması, iç hata (hata metni günlüğe girmez), her işlem yalnız kendi cihazının alanına.
 */
import assert from "node:assert/strict";
import { createPublicKey, generateKeyPairSync, sign as imzaAt, timingSafeEqual, verify as imzaDogrula } from "node:crypto";
import type { KeyObject } from "node:crypto";
import { afterEach, describe, it } from "node:test";
import { AZAMI_CERCEVE, gozlemAsagiCoz, gozlemKimlikImzaMetni, OZET_AZAMI_CERCEVE, ozetAsagiCoz, ozetKimlikImzaMetni } from "@eren/protocol";
import type { OzetGovdesi } from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { gatewayKur } from "../src/gateway.ts";
import { gozlemKanaliKur } from "../src/gateway-gozlem.ts";
import { OZET_BEKLEYEN_CERCEVE, OZET_ISLEM_SINIRI, OZET_YAZIM_SINIRI } from "../src/gateway-ozet.ts";
import type { AnahtarPortu, GatewayBagimliliklari, GozlemYuzu, OzetCihazHali, OzetKanalYuzu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { sahteGunluk, sahteRastgele, sahteWs, sahteZaman } from "./sahte.ts";
import type { SahteWsBaglantisi } from "./sahte.ts";

const T0 = Date.UTC(2026, 11, 3, 9, 0, 0);
const SUNUCU_IP = "100.64.0.10";
const IP1 = "100.64.0.20";
const NONCE = Buffer.alloc(32, 9).toString("base64");
const GIZLI = "GIZLIHATA5Z";
type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any

const bosalt = async (): Promise<void> => {
  for (let i = 0; i < 30; i++) await new Promise<void>((r) => setImmediate(r));
};
const anahtarUret = () => {
  const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  return { private: privateKey, acik: publicKey.export({ type: "spki", format: "der" }).toString("base64") };
};
const imzala = (k: KeyObject, metin: string): string => imzaAt("sha256", Buffer.from(metin, "utf8"), k).toString("base64");
const AJ1 = anahtarUret();
const AJ2 = anahtarUret();

function gercekAnahtar(): AnahtarPortu {
  const k = anahtarUret();
  return {
    acikAnahtar: () => k.acik,
    imzala: (metin) => imzala(k.private, metin),
    dogrula: (a, metin, imza) => {
      try {
        return imzaDogrula("sha256", Buffer.from(metin, "utf8"), createPublicKey({ key: Buffer.from(a, "base64"), format: "der", type: "spki" }), Buffer.from(imza, "base64"));
      } catch {
        return false;
      }
    },
    sabitZamanEsit: (a, b) => {
      const x = Buffer.from(a, "utf8");
      const y = Buffer.from(b, "utf8");
      return x.length === y.length && timingSafeEqual(x, y);
    },
  };
}

const HAL: OzetCihazHali = { acik: true, saglayici: "Anthropic", son_ozet_gunu: null, son_not_sira: 0, ay_okuma: 0, ay_siniri: 31, okuma: "hazir" };
const GOVDE: OzetGovdesi = { kapsam: [{ kaynak: "ekran", oran: 100 }], kisaltildi: false };

/** Bellekte özet yüzü: çağrıları (yöntem, cihaz) kaydeder; `takil` verilirse `notlar` hiç dönmez. */
function sahteOzet(sec: { takil?: boolean; patla?: boolean } = {}) {
  const cagrilar: string[] = [];
  const yuz: OzetKanalYuzu = {
    hal: async (id) => (cagrilar.push(`hal ${id}`), HAL),
    ayarla: async (id, acik) => (cagrilar.push(`ayarla ${id} ${acik}`), { ...HAL, acik }),
    ozetYaz: async (id, gun) => {
      cagrilar.push(`ozetYaz ${id} ${gun}`);
      if (sec.patla) throw new Error(`${GIZLI} C:\\gizli\\yol`);
      return "yazildi";
    },
    notlar: (id, sonra) => {
      cagrilar.push(`notlar ${id} ${sonra}`);
      return sec.takil === true ? new Promise(() => undefined) : Promise.resolve({ kayitlar: [], son_sira: 0, devami: false });
    },
    sil: async (id) => (cagrilar.push(`sil ${id}`), HAL),
    yenidenDene: async (id) => (cagrilar.push(`yenidenDene ${id}`), HAL),
  };
  return { yuz, cagrilar };
}

const acilacaklar: Array<() => void> = [];
afterEach(() => {
  for (const f of acilacaklar.splice(0)) f();
});

async function kur(sec: { ozet?: OzetKanalYuzu | false } = {}) {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const veriyolu = veriyoluKur({ gunluk });
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, veriyolu, gunluk });
  acilacaklar.push(() => depo.kapat());
  const ws = sahteWs();
  const anahtar = gercekAnahtar();
  const b = {
    ayar: { wsPort: 47821, sureler: { komutPayiMs: 15000 }, servis: { surum: "abc123def456", baslangic_ms: T0 } },
    depo,
    sohbetler: { konusma: () => null, durumlar: () => [], aktifTurlar: () => [], olustur: () => null, adlandir: () => null },
    planlar: { karar: async () => ({ ok: true, deger: undefined }) },
    isler: { soruCevapla: () => null, durdur: async () => null, aktifSayisi: () => 0, ram: () => ({ bosMb: 8000, toplamMb: 16000, dusuk: false }) },
    temizlik: { gecmisiSil: () => null, sohbetiSil: () => null },
    ...(sec.ozet !== false && sec.ozet !== undefined && { ozet: sec.ozet }),
    cihaz: { baglandi: () => undefined },
    kilit: { durum: () => ({ tur: "serbest" }) },
    sistem: { tailscaleAdresi: () => SUNUCU_IP },
    ws,
    anahtar,
    rastgele: sahteRastgele(),
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    veriyolu,
    gunluk,
  } as unknown as GatewayBagimliliklari;
  const gw = gatewayKur(b);
  acilacaklar.push(() => void gw.kapat());
  depo.cihazEkle({ device_id: "aj-1", public_key: AJ1.acik, tailscale_ip: IP1, platform: "android", etiket: null, eslesme_ms: T0, kapsam: "ajanda" });
  depo.cihazEkle({ device_id: "aj-2", public_key: AJ2.acik, tailscale_ip: IP1, platform: "android", etiket: null, eslesme_ms: T0, kapsam: "ajanda" });
  await gw.baslat();
  await bosalt();
  /** Kimliği tamamlanmış `/ozet` bağlantısı. */
  const giris = async (device_id = "aj-1", k = AJ1): Promise<Ist> => {
    const ist = new Ist(ws.baglan("/ozet", IP1));
    ist.yolla({ v: 1, type: "hello", device_id, client_nonce: NONCE });
    const ch = ist.son() as Msg;
    assert.equal(ch?.type, "auth_challenge");
    ist.yolla({ v: 1, type: "auth_response", signature: imzala(k.private, ozetKimlikImzaMetni({ rol: "telefon", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce })) });
    await bosalt();
    assert.equal(ist.son()?.type, "welcome", JSON.stringify(ist.oku()));
    return ist;
  };
  return { zaman, gunluk, depo, ws, anahtar, gw, giris };
}

class Ist {
  readonly kare: Msg[] = [];
  readonly b: SahteWsBaglantisi;
  constructor(b: SahteWsBaglantisi) {
    this.b = b;
  }
  yolla(m: Msg): void {
    this.b.mesajGonder(JSON.stringify(m));
  }
  oku(): Msg[] {
    for (const ham of this.b.gonderilenler.slice(this.kare.length)) {
      const s = ozetAsagiCoz(ham);
      assert.equal(s.ok, true, `şemaya uymayan aşağı çerçeve: ${ham.slice(0, 200)}`);
      this.kare.push(s.ok ? s.mesaj : {});
    }
    return this.kare;
  }
  son(): Msg | undefined {
    return this.oku().at(-1);
  }
}

describe("özet: yol ve bağımlılık", () => {
  it("ozet yoksa yol dinlenmez, sınırlar bugünkü gibi; gelen bağlantı kapanır", async () => {
    const o = await kur({ ozet: false });
    assert.deepEqual(o.ws.istek()?.azamiCerceve, { "/sohbet": AZAMI_CERCEVE.SOHBET, "/cihaz": AZAMI_CERCEVE.CIHAZ });
    assert.deepEqual(o.ws.baglan("/ozet", IP1).kapanis, { kod: 1008, neden: "kanal_desteklenmiyor" });
  });

  it("ozet verilince yalnız /ozet sınırı eklenir", async () => {
    const o = await kur({ ozet: sahteOzet().yuz });
    assert.deepEqual(o.ws.istek()?.azamiCerceve, { "/sohbet": AZAMI_CERCEVE.SOHBET, "/cihaz": AZAMI_CERCEVE.CIHAZ, "/ozet": OZET_AZAMI_CERCEVE.YUKARI });
  });

  it("her işlem yalnız bağlantının kendi cihazına gider", async () => {
    const s = sahteOzet();
    const o = await kur({ ozet: s.yuz });
    const a = await o.giris("aj-2", AJ2);
    a.yolla({ v: 1, type: "ayar", acik: true });
    a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    a.yolla({ v: 1, type: "notlar_iste", sonra_sira: 0 });
    a.yolla({ v: 1, type: "sil" });
    await bosalt();
    assert.deepEqual(s.cagrilar, ["hal aj-2", "ayarla aj-2 true", "ozetYaz aj-2 2026-12-02", "notlar aj-2 0", "sil aj-2"]);
    assert.deepEqual(a.oku().map((m) => m.type), ["auth_challenge", "welcome", "tamam", "alindi", "notlar", "tamam"]);
  });

  it("Z12 `yeniden_dene` yalnız kendi cihazına gider ve `tamam{islem:yeniden_dene}` döner", async () => {
    const s = sahteOzet();
    const o = await kur({ ozet: s.yuz });
    const a = await o.giris("aj-2", AJ2);
    a.yolla({ v: 1, type: "yeniden_dene" });
    await bosalt();
    assert.deepEqual(s.cagrilar, ["hal aj-2", "yenidenDene aj-2"]);
    const son = a.oku().at(-1) as { type: string; islem?: string };
    assert.equal(son.type, "tamam");
    assert.equal(son.islem, "yeniden_dene");
  });
});

describe("özet: `/gozlem` yukarı veri taşıyamaz", () => {
  it("`/gozlem` kanalına gelen özet çerçevesi `gecersiz_mesaj` ile kapanır, gözlem yüzüne hiçbir şey gitmez", async () => {
    const zaman = sahteZaman(T0);
    const gunluk = sahteGunluk();
    const depo = depoAc({ yol: ":memory:", saat: zaman.saat, veriyolu: veriyoluKur({ gunluk }), gunluk });
    acilacaklar.push(() => depo.kapat());
    depo.cihazEkle({ device_id: "aj-1", public_key: AJ1.acik, tailscale_ip: IP1, platform: "android", etiket: null, eslesme_ms: T0, kapsam: "ajanda" });
    const cagrilar: string[] = [];
    const gozlem: GozlemYuzu = {
      ozet: async () => (cagrilar.push("ozet"), { gunluk_id: null, son_sira: 0, kaynaklar: [] }),
      oku: async () => (cagrilar.push("oku"), { gunluk_id: null, sonra_sira: 0, kayitlar: [], devami: false }),
      ayarla: async () => (cagrilar.push("ayarla"), []),
      sil: async () => (cagrilar.push("sil"), []),
    };
    const kanal = gozlemKanaliKur({ depo, gozlem, anahtar: gercekAnahtar(), rastgele: sahteRastgele(), saat: zaman.saat, zamanlayici: zaman.zamanlayici, gunluk, elSikismaMs: 10_000, uzakIzinli: () => true });
    const ws = sahteWs();
    let b: SahteWsBaglantisi | null = null;
    await ws.dinle({ host: "x", port: 1, azamiCerceve: { "/sohbet": 1, "/cihaz": 1 }, kimlikOncesiAzamiBayt: 1, ipBasinaAzamiBaglanti: 1, baglanti: (x) => kanal.baglantiAl(x) });
    b = ws.baglan("/gozlem", IP1);
    b.mesajGonder(JSON.stringify({ v: 2, type: "hello", device_id: "aj-1", client_nonce: NONCE }));
    const ch = gozlemAsagiCoz(b.gonderilenler.at(-1) as string);
    assert.ok(ch.ok && ch.mesaj.type === "auth_challenge");
    const sn = ch.ok && ch.mesaj.type === "auth_challenge" ? ch.mesaj.server_nonce : "";
    b.mesajGonder(JSON.stringify({ v: 2, type: "auth_response", signature: imzala(AJ1.private, gozlemKimlikImzaMetni({ rol: "telefon", device_id: "aj-1", client_nonce: NONCE, server_nonce: sn })) }));
    await bosalt();
    b.mesajGonder(JSON.stringify({ v: 2, type: "ozet", gun: "2026-12-02", govde: GOVDE }));
    await bosalt();
    assert.deepEqual(JSON.parse(b.gonderilenler.at(-1) as string), { v: 2, type: "error", code: "gecersiz_mesaj" });
    assert.deepEqual(b.kapanis, { kod: 1008, neden: "gecersiz_mesaj" });
    assert.deepEqual(cagrilar, ["ozet"]);
    kanal.kapat();
  });
});

describe("özet: sınırlar, yoklama, iç hata", () => {
  it(`ayar ve sil kanal genelinde dakikada ${OZET_ISLEM_SINIRI}; aşan kapanır, bir dakika sonra yine kabul`, async () => {
    const o = await kur({ ozet: sahteOzet().yuz });
    const a = await o.giris();
    for (let i = 0; i < OZET_ISLEM_SINIRI; i++) {
      a.yolla({ v: 1, type: i % 2 === 0 ? "ayar" : "sil", ...(i % 2 === 0 && { acik: true }) });
      await bosalt();
    }
    assert.equal(a.oku().filter((m) => m.type === "tamam").length, OZET_ISLEM_SINIRI);
    a.yolla({ v: 1, type: "ayar", acik: false });
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "gecersiz_mesaj" });
    o.zaman.ilerlet(60_000);
    const c = await o.giris();
    c.yolla({ v: 1, type: "ayar", acik: false });
    await bosalt();
    assert.equal(c.son()?.type, "tamam");
  });

  it(`ozet cihaz başına saatte ${OZET_YAZIM_SINIRI}; öteki cihaz etkilenmez`, async () => {
    const o = await kur({ ozet: sahteOzet().yuz });
    let a = await o.giris();
    for (let i = 0; i < OZET_YAZIM_SINIRI; i++) {
      // Sıra sınırına takılmamak için her 4'te bir boşalt.
      a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
      if (i % 3 === 2) await bosalt();
    }
    await bosalt();
    assert.equal(a.oku().filter((m) => m.type === "alindi").length, OZET_YAZIM_SINIRI);
    a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "gecersiz_mesaj" });
    // Yeniden bağlanmak sayacı sıfırlamaz; başka cihazın sayacı ayrıdır.
    a = await o.giris();
    a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "gecersiz_mesaj" });
    const b = await o.giris("aj-2", AJ2);
    b.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    await bosalt();
    assert.equal(b.son()?.type, "alindi");
  });

  it(`sırada en çok ${OZET_BEKLEYEN_CERCEVE} iş; fazlası kapanır`, async () => {
    const o = await kur({ ozet: sahteOzet({ takil: true }).yuz });
    const a = await o.giris();
    for (let i = 0; i <= OZET_BEKLEYEN_CERCEVE; i++) a.yolla({ v: 1, type: "notlar_iste", sonra_sira: 0 });
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "gecersiz_mesaj" });
    assert.deepEqual(a.b.kapanis, { kod: 1008, neden: "gecersiz_mesaj" });
  });

  it("eşleşmesi kaldırılan cihazın açık bağlantısı yoklamada kapanır", async () => {
    const o = await kur({ ozet: sahteOzet().yuz });
    const a = await o.giris();
    assert.equal(o.depo.cihazKaldir("aj-1").sonuc, "kaldirildi");
    o.zaman.ilerlet(2_000);
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
  });

  it("sırada bekleyen iş, çalışmadan önce eşleşmesi kalkmışsa yapılmaz (yoklamayı beklemeden)", async () => {
    const s = sahteOzet();
    let birak: () => void = () => undefined;
    const yuz: OzetKanalYuzu = {
      ...s.yuz,
      notlar: (id, sonra) => {
        s.cagrilar.push(`notlar ${id} ${sonra}`);
        return new Promise((coz) => {
          birak = () => coz({ kayitlar: [], son_sira: 0, devami: false });
        });
      },
    };
    const o = await kur({ ozet: yuz });
    const a = await o.giris();
    a.yolla({ v: 1, type: "notlar_iste", sonra_sira: 0 });
    a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    await bosalt();
    // Çerçeve geldiğinde cihaz eşleşmişti; iş sıraya girdi. Şimdi eşleşme kalkar (yoklama henüz koşmadı).
    assert.equal(o.depo.cihazKaldir("aj-1").sonuc, "kaldirildi");
    birak();
    await bosalt();
    assert.equal(s.cagrilar.some((c) => c.startsWith("ozetYaz")), false, s.cagrilar.join(","));
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
  });

  it("depo hatası `ic_hata` ile kapanır; hata metni günlüğe girmez", async () => {
    const o = await kur({ ozet: sahteOzet({ patla: true }).yuz });
    const a = await o.giris();
    a.yolla({ v: 1, type: "ozet", gun: "2026-12-02", govde: GOVDE });
    await bosalt();
    assert.deepEqual(a.son(), { v: 1, type: "error", code: "ic_hata" });
    assert.deepEqual(a.b.kapanis, { kod: 1011, neden: "ic_hata" });
    const metin = JSON.stringify(o.gunluk.girdiler);
    assert.equal(metin.includes(GIZLI), false);
    assert.equal(metin.includes("gizli"), false);
    assert.equal(o.gunluk.bul("ozet_yazim_hatasi")[0]?.alanlar?.hata_turu, "Error");
  });
});
