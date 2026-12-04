/**
 * `/vestiyer` uçtan uca (Turne T2; TURNE.md §7.4 g): gerçek `ws` sunucusu (`dis-dunya` `wsKur`, 127.0.0.1, rastgele
 * port), gerçek `ws` istemcileri (sahte telefon ve sahte tablet), gerçek P-256 ve gerçek HPKE (başvuru kriptosu),
 * geçici veri kökünde gerçek depo (`eren.db`) ve gerçek vestiyer deposu (`<kök>\vestiyer`, `ozetDiskiKur`). Canlı
 * servisin kökü, borusu ve kilidi kullanılmaz.
 *
 * Açık metin taraması: telefonun zarfına koyduğu işaret metni tabletin açtığı içerikte vardır (yol gerçekten
 * kullanıldı), ama PC'nin veri kökünün hiçbir dosyasında (vestiyer deposu ve `eren.db` dahil) ve servis günlüğünde
 * yoktur.
 */
import assert from "node:assert/strict";
import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync } from "node:fs";
import { createServer } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, before, describe, it } from "node:test";
import { WebSocket } from "ws";
import { VESTIYER_AZAMI_CERCEVE, vestiyerAsagiCoz, vestiyerBagImzaMetni, vestiyerKimlikImzaMetni } from "@eren/protocol";
import type { TurneZarf } from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { ozetDiskiKur, wsKur } from "../src/dis-dunya.ts";
import { vestiyerKanaliKur } from "../src/gateway-vestiyer.ts";
import type { KapatilabilirSunucu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { VESTIYER_KLASORU, vestiyerDeposuKur } from "../src/vestiyer-depo.ts";
import { sahteGunluk, sahteRastgele } from "./sahte.ts";
import { anahtarUret, bagUret, gercekAnahtar, imzala, zarfAc, zarfKur } from "./vestiyer-sahte.ts";
import type { Anahtar, Bag } from "./vestiyer-sahte.ts";

type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
const NONCE = Buffer.alloc(32, 5).toString("base64");
/** Zarfın içinde geçen, PC'de hiçbir yerde geçmemesi gereken işaret. */
const ISARET = "VESTIYERISARETI7Q";

const port = (): Promise<number> =>
  new Promise((coz, red) => {
    const s = createServer();
    s.once("error", red);
    s.listen(0, "127.0.0.1", () => {
      const p = (s.address() as { port: number }).port;
      s.close(() => coz(p));
    });
  });

const bekle = async (kosul: () => boolean, ms = 4000): Promise<void> => {
  const son = Date.now() + ms;
  while (!kosul()) {
    if (Date.now() > son) throw new Error("bekleme süresi doldu");
    await new Promise((r) => setTimeout(r, 10));
  }
};

/** Gerçek soketten konuşan istemci: her gelen çerçeve kablo şemasından geçer; `haber` ayrı tutulur. */
class Istemci {
  readonly haberler: number[] = [];
  private bekleyen: ((m: Msg) => void) | null = null;
  kapanis: number | null = null;
  readonly ws: WebSocket;
  constructor(ws: WebSocket) {
    this.ws = ws;
    ws.on("message", (veri, ikili) => {
      assert.equal(ikili, false);
      const s = vestiyerAsagiCoz(veri.toString());
      assert.equal(s.ok, true, veri.toString().slice(0, 200));
      const m = (s.ok ? s.mesaj : {}) as Msg;
      if (m.type === "haber") return void this.haberler.push(m.son_sira);
      const b = this.bekleyen;
      this.bekleyen = null;
      b?.(m);
    });
    ws.on("close", (kod) => {
      this.kapanis = kod;
      const b = this.bekleyen;
      this.bekleyen = null;
      b?.({ type: "kapandi", kod });
    });
  }
  static ac(p: number, ek: { perMessageDeflate?: boolean } = {}): Promise<Istemci> {
    return new Promise((coz, red) => {
      const ws = new WebSocket(`ws://127.0.0.1:${p}/vestiyer`, { perMessageDeflate: ek.perMessageDeflate ?? false });
      const t = new Istemci(ws);
      ws.once("open", () => coz(t));
      ws.once("error", red);
    });
  }
  sonraki(): Promise<Msg> {
    return new Promise((coz) => {
      if (this.kapanis !== null) return coz({ type: "kapandi", kod: this.kapanis });
      this.bekleyen = coz;
    });
  }
  istek(m: Msg | string | Buffer): Promise<Msg> {
    const p = this.sonraki();
    this.ws.send(typeof m === "string" || Buffer.isBuffer(m) ? m : JSON.stringify(m));
    return p;
  }
  async giris(device_id: string, k: Anahtar, bag: Bag): Promise<Msg> {
    const ch = await this.istek({ v: 1, type: "hello", device_id, client_nonce: NONCE });
    assert.equal(ch.type, "auth_challenge", JSON.stringify(ch));
    const n = { device_id, client_nonce: NONCE, server_nonce: ch.server_nonce };
    return this.istek({
      v: 1,
      type: "auth_response",
      signature: imzala(k.private, vestiyerKimlikImzaMetni({ rol: "cihaz", ...n })),
      kart: bag.kart,
      bag_imza: imzala(bag.imza, vestiyerBagImzaMetni({ ...n, bag_id: bag.bag_id })),
    });
  }
  kapat(): Promise<void> {
    return new Promise((coz) => {
      if (this.kapanis !== null) return coz();
      this.ws.once("close", () => coz());
      this.ws.close(1000);
    });
  }
}

/** Ağaçtaki bütün dosyalar (tam yol). */
const agac = (kok: string): string[] =>
  existsSync(kok)
    ? (readdirSync(kok, { recursive: true, withFileTypes: true }) as import("node:fs").Dirent[]).filter((d) => d.isFile()).map((d) => join(d.parentPath, d.name))
    : [];

describe("vestiyer uçtan uca: gerçek soket, gerçek disk, sahte telefon ve tablet", () => {
  const kok = mkdtempSync(join(tmpdir(), "eren-vestiyer-"));
  const kapanacak: Array<() => Promise<void> | void> = [];
  const gunluk = sahteGunluk();
  const TEL_K = anahtarUret();
  const IPAD_K = anahtarUret();
  const TEL = bagUret("android", "Telefon");
  const IPAD = bagUret("ios", "Tablet");
  const saat = { simdiMs: () => Date.now() };
  const zamanlayici = {
    sonra: (ms: number, f: () => void) => {
      const t = setTimeout(f, ms);
      return () => clearTimeout(t);
    },
    herAralik: (ms: number, f: () => void) => {
      const t = setInterval(f, ms);
      t.unref();
      return () => clearInterval(t);
    },
  };
  const depo = depoAc({ yol: join(kok, "eren.db"), saat, veriyolu: veriyoluKur({ gunluk }), gunluk });
  const vestiyer = vestiyerDeposuKur({
    disk: ozetDiskiKur(join(kok, VESTIYER_KLASORU)),
    saat,
    zamanlayici,
    rastgele: sahteRastgele(11),
    gunluk,
    eslesmisMi: (id) => depo.kapsamliCihazGetir(id)?.kapsam === "ajanda",
  });
  let p = 0;
  const icerik = (sira: number) => ({ v: 1, tur: "gorunum", sira, yuva_adi: "kulis/gun/2026-12-04", govde: { baslik: `${ISARET} başlık`, not: ISARET.repeat(40) } });

  before(async () => {
    depo.cihazEkle({ device_id: "tel", public_key: TEL_K.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1, kapsam: "ajanda" });
    depo.cihazEkle({ device_id: "ipad", public_key: IPAD_K.acik, tailscale_ip: "127.0.0.1", platform: "ipad", etiket: null, eslesme_ms: 1, kapsam: "ajanda" });
    const kanal = vestiyerKanaliKur({ depo, vestiyer, anahtar: gercekAnahtar(), rastgele: sahteRastgele(), saat, zamanlayici, gunluk, elSikismaMs: 10_000, uzakIzinli: () => true });
    await vestiyer.baslat();
    p = await port();
    const sunucu: KapatilabilirSunucu = await wsKur({ aralikMs: 60_000, herAralik: zamanlayici.herAralik }).dinle({
      host: "127.0.0.1",
      port: p,
      azamiCerceve: { "/sohbet": 1024, "/cihaz": 1024, "/vestiyer": VESTIYER_AZAMI_CERCEVE.YUKARI },
      kimlikOncesiAzamiBayt: 16_384,
      ipBasinaAzamiBaglanti: 16,
      baglanti: (b) => (b.yol === "/vestiyer" ? kanal.baglantiAl(b) : b.kapat(1008, "yol")),
    });
    kapanacak.push(() => kanal.kapat(), () => sunucu.kapat(), () => vestiyer.kapat());
  });

  after(async () => {
    for (const f of kapanacak.reverse()) await f();
    depo.kapat();
    rmSync(kok, { recursive: true, force: true });
  });

  it("telefon şifreli zarf koyar, tablet haberle çeker ve açar; imleçle yeniden bağlanınca yalnız yenileri gelir", async () => {
    const tel = await Istemci.ac(p);
    const ipad = await Istemci.ac(p);
    const w = await ipad.giris("ipad", IPAD_K, IPAD);
    assert.equal(w.type, "welcome", JSON.stringify(w));
    assert.equal((await tel.giris("tel", TEL_K, TEL)).type, "welcome");
    await bekle(() => ipad.haberler.length >= 1);
    const z1 = zarfKur(TEL, IPAD, { icerik: icerik(1) });
    assert.deepEqual(await tel.istek({ v: 1, type: "koy", istek_id: "k1", yuva: "a".repeat(32), zarf: z1 }), { v: 1, type: "sonuc", istek_id: "k1", ok: true, sira: 1 });
    await bekle(() => ipad.haberler.includes(1));
    const k = await ipad.istek({ v: 1, type: "al", kutu_id: w.kutu_id, sonra_sira: 0 });
    assert.equal(k.type, "kutu");
    assert.equal(k.zarflar.length, 1);
    const acilan = zarfAc(IPAD, k.zarflar[0].zarf as TurneZarf) as Msg;
    assert.equal(acilan?.govde?.baslik, `${ISARET} başlık`, "tablet içeriği açabiliyor");
    const imlec = { kutu_id: k.kutu_id as string, sira: k.son_sira as number };
    await ipad.kapat();

    // Tablet yokken iki zarf; biri onaylanmadan diskte kalacak (tarama onu da görür).
    for (const [i, y] of [[2, "b"], [3, "c"]] as const) {
      const r = await tel.istek({ v: 1, type: "koy", istek_id: `k${i}`, yuva: y.repeat(32), zarf: zarfKur(TEL, IPAD, { icerik: icerik(i) }) });
      assert.equal(r.ok, true);
    }
    const ipad2 = await Istemci.ac(p);
    const w2 = await ipad2.giris("ipad", IPAD_K, IPAD);
    assert.deepEqual([w2.kutu_id, w2.son_sira], [imlec.kutu_id, 3]);
    assert.ok(w2.kota.kullanilan_bayt > 0);
    const k2 = await ipad2.istek({ v: 1, type: "al", kutu_id: imlec.kutu_id, sonra_sira: imlec.sira });
    assert.deepEqual(k2.zarflar.map((x: Msg) => x.sira), [2, 3]);
    // İmleç ileride: hiçbir şey onaylanmaz, baştan.
    const k3 = await ipad2.istek({ v: 1, type: "al", kutu_id: imlec.kutu_id, sonra_sira: 999 });
    assert.deepEqual(k3.zarflar.map((x: Msg) => x.sira), [2, 3]);
    const k4 = await ipad2.istek({ v: 1, type: "al", kutu_id: imlec.kutu_id, sonra_sira: 2, azami: 1 });
    assert.deepEqual(k4.zarflar.map((x: Msg) => x.sira), [3]);
    await ipad2.kapat();
    await tel.kapat();
  });

  it("düşmanca soket: büyük çerçeve 1009, ikili çerçeve 1003, bozuk JSON 1008; sıkıştırma kabul edilmez", async () => {
    const a = await Istemci.ac(p, { perMessageDeflate: true });
    assert.equal(a.ws.extensions, "", "permessage-deflate anlaşılmaz");
    assert.equal((await a.giris("tel", TEL_K, TEL)).type, "welcome");
    const buyuk = JSON.stringify({ v: 1, type: "al", kutu_id: null, sonra_sira: 0, x: "a".repeat(VESTIYER_AZAMI_CERCEVE.YUKARI) });
    assert.deepEqual(await a.istek(buyuk), { type: "kapandi", kod: 1009 });
    const b = await Istemci.ac(p);
    assert.equal((await b.giris("tel", TEL_K, TEL)).type, "welcome");
    assert.deepEqual(await b.istek(Buffer.from([1, 2, 3])), { type: "kapandi", kod: 1003 });
    const c = await Istemci.ac(p);
    assert.deepEqual(await c.istek("{bozuk"), { v: 1, type: "error", code: "gecersiz_mesaj" });
    await bekle(() => c.kapanis !== null);
    assert.equal(c.kapanis, 1008);
    // Kimlikten önce büyük çerçeve: bağlantı kimlik öncesi bayt sınırında kopar.
    const d = await Istemci.ac(p);
    const r = await d.istek(JSON.stringify({ v: 1, type: "hello", device_id: "tel", client_nonce: NONCE, x: "b".repeat(64 * 1024) }));
    assert.equal(r.type, "kapandi");
  });

  it("açık metin taraması: işaret PC'nin veri kökünde (vestiyer deposu ve eren.db dahil) ve günlükte yok", () => {
    const dosyalar = agac(kok);
    const vestiyerDosyalari = dosyalar.filter((f) => f.includes(`${VESTIYER_KLASORU}`) && /z\d{16}\.json$/.test(f));
    assert.ok(vestiyerDosyalari.length >= 1, "taranan depoda en az bir zarf var");
    assert.ok(dosyalar.some((f) => f.endsWith("eren.db")));
    const bicimler = [Buffer.from(ISARET, "utf8"), Buffer.from(ISARET, "utf16le"), Buffer.from(Buffer.from(ISARET, "utf8").toString("base64").slice(0, 16), "utf8")];
    for (const f of dosyalar) {
      const icerik = readFileSync(f);
      for (const b of bicimler) assert.equal(icerik.includes(b), false, `${f} işareti içeriyor`);
    }
    assert.equal(JSON.stringify(gunluk.girdiler).includes(ISARET), false);
    assert.ok(gunluk.girdiler.length > 0);
  });
});

describe("vestiyer: yolu tanımayan (eski) servis", () => {
  it("/vestiyer dinlenmiyorsa yükseltme HTTP 404 ile reddedilir", async () => {
    const p = await port();
    const sunucu = await wsKur({ aralikMs: 60_000, herAralik: () => () => undefined }).dinle({
      host: "127.0.0.1",
      port: p,
      azamiCerceve: { "/sohbet": 1024, "/cihaz": 1024 },
      kimlikOncesiAzamiBayt: 16_384,
      ipBasinaAzamiBaglanti: 4,
      baglanti: (b) => b.kapat(1008, "yol"),
    });
    try {
      const durum = await new Promise<number>((coz, red) => {
        const ws = new WebSocket(`ws://127.0.0.1:${p}/vestiyer`);
        ws.once("unexpected-response", (_req, res) => {
          coz(res.statusCode ?? 0);
          ws.terminate();
        });
        ws.once("open", () => red(new Error("açıldı")));
        ws.once("error", () => undefined);
      });
      assert.equal(durum, 404);
    } finally {
      await sunucu.kapat();
    }
  });
});
