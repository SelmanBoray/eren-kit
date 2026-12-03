/**
 * `/gozlem` uçtan uca (Kulis K4): gerçek `ws` sunucusu (`dis-dunya` `wsKur`, 127.0.0.1, rastgele port), gerçek
 * `ws` istemcisi, gerçek P-256, geçici veri kökünde gerçek depo dosyası (`eren.db`) ve gerçek Kulis günlüğü
 * (`<kök>\kulis`, `kulisDiskiKur`). Yoklayıcı sahtedir (masaüstü okunmaz). Canlı servisin kökü, borusu ve
 * kilidi kullanılmaz. Sonunda geçici kökteki her dosya ve servis günlüğü gözlem verisi için taranır (§3.3).
 */
import assert from "node:assert/strict";
import { generateKeyPairSync, sign as imzaAt, verify as imzaDogrula, createPublicKey } from "node:crypto";
import { mkdtempSync, readdirSync, readFileSync, rmSync, statSync } from "node:fs";
import { createServer } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, describe, it } from "node:test";
import { WebSocket } from "ws";
import { GOZLEM_AZAMI_CERCEVE, gozlemAsagiCoz, gozlemKaydiAnahtari, gozlemKimlikImzaMetni } from "@eren/protocol";
import type { GozlemKaydi } from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { wsKur } from "../src/dis-dunya.ts";
import { gozlemKanaliKur } from "../src/gateway-gozlem.ts";
import { kulisDiskiKur } from "../src/kulis-dis.ts";
import { kulisGunluguKur } from "../src/kulis-gunluk.ts";
import type { KulisKayit } from "../src/kulis-tipler.ts";
import { kulisKur } from "../src/kulis.ts";
import type { AnahtarPortu, KapatilabilirSunucu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { sahteOlayGunlugu, sahteYoklayici } from "./kulis-sahte.ts";
import { sahteGunluk, sahteRastgele } from "./sahte.ts";

type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
const GIZLI = "GIZLIUCTANUCA9";
const NONCE = Buffer.alloc(32, 3).toString("base64");

const anahtarUret = () => {
  const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  return { private: privateKey, acik: publicKey.export({ type: "spki", format: "der" }).toString("base64") };
};
const imzala = (k: ReturnType<typeof anahtarUret>["private"], metin: string): string =>
  imzaAt("sha256", Buffer.from(metin, "utf8"), k).toString("base64");

const port = (): Promise<number> =>
  new Promise((coz, red) => {
    const s = createServer();
    s.once("error", red);
    s.listen(0, "127.0.0.1", () => {
      const p = (s.address() as { port: number }).port;
      s.close(() => coz(p));
    });
  });

/** Gerçek soketten konuşan telefon: her gelen çerçeve kablo şemasından geçer. */
class Telefon {
  readonly gelen: Msg[] = [];
  private bekleyen: ((m: Msg) => void) | null = null;
  kapanis: number | null = null;
  readonly ws: WebSocket;
  constructor(ws: WebSocket) {
    this.ws = ws;
    ws.on("message", (veri) => {
      const s = gozlemAsagiCoz(veri.toString());
      assert.equal(s.ok, true, veri.toString().slice(0, 200));
      const m = (s.ok ? s.mesaj : {}) as Msg;
      this.gelen.push(m);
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
  static ac(p: number): Promise<Telefon> {
    return new Promise((coz, red) => {
      const ws = new WebSocket(`ws://127.0.0.1:${p}/gozlem`);
      const t = new Telefon(ws);
      ws.once("open", () => coz(t));
      ws.once("error", red);
    });
  }
  istek(m: Msg): Promise<Msg> {
    return new Promise((coz) => {
      this.bekleyen = coz;
      this.ws.send(JSON.stringify(m));
    });
  }
  async giris(device_id: string, k: ReturnType<typeof anahtarUret>): Promise<Msg> {
    const ch = await this.istek({ v: 1, type: "hello", device_id, client_nonce: NONCE });
    if (ch.type !== "auth_challenge") return ch;
    return this.istek({
      v: 1,
      type: "auth_response",
      signature: imzala(k.private, gozlemKimlikImzaMetni({ rol: "telefon", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce })),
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

describe("gözlem uçtan uca: gerçek soket, geçici veri kökü", () => {
  const kok = mkdtempSync(join(tmpdir(), "eren-gozlem-"));
  const acilacak: Array<() => Promise<void> | void> = [];
  after(async () => {
    for (const f of acilacak.reverse()) await f();
    rmSync(kok, { recursive: true, force: true });
  });

  it("eşleşmiş ajanda cihazı imleçle çeker, kopup sürdürür, onaylar, anahtarı çevirir, siler; öteki cihazlar reddedilir", async () => {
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
    const gunluk = sahteGunluk();
    const depo = depoAc({ yol: join(kok, "eren.db"), saat, veriyolu: veriyoluKur({ gunluk }), gunluk });
    acilacak.push(() => depo.kapat());
    const AJ = anahtarUret();
    const TEL = anahtarUret();
    depo.cihazEkle({ device_id: "aj-1", public_key: AJ.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1, kapsam: "ajanda" });
    depo.cihazEkle({ device_id: "tel-1", public_key: TEL.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1 });

    // Kulis günlüğü: iki gün dosyasında 1 100 kayıt, başlıklarda mahremiyet işareti.
    const disk = kulisDiskiKur(join(kok, "kulis"));
    const g0 = kulisGunluguKur({ disk, rastgeleKimlik: () => "00112233445566ff" });
    await g0.yukle();
    const t0 = Date.now() - 2 * 86_400_000;
    const uret = (n: number, bas: number): KulisKayit[] =>
      Array.from({ length: n }, (_, i): KulisKayit => ({
        tip: "pc_dilim",
        bas_ms: bas + i * 60_000,
        bit_ms: bas + (i + 1) * 60_000,
        uyg: "firefox.exe",
        ad: "Firefox",
        tur: "video",
        site: "YouTube",
        baslik: `${GIZLI} ${i}`,
      }));
    await g0.ekle(uret(600, t0), t0 + 86_400_000 * 0);
    await g0.ekle(uret(500, t0 + 86_400_000), t0 + 86_400_000);

    const yoklayici = sahteYoklayici();
    const kulis = kulisKur({ saat, zamanlayici, disk, yoklayici, olayGunlugu: sahteOlayGunlugu(""), rastgeleKimlik: () => "aabbccddeeff0011", gunluk });
    acilacak.push(() => kulis.kapat());
    const pcAnahtar = anahtarUret();
    const anahtar: Pick<AnahtarPortu, "imzala" | "dogrula"> = {
      imzala: (m) => imzala(pcAnahtar.private, m),
      dogrula: (a, m, i) => {
        try {
          return imzaDogrula("sha256", Buffer.from(m, "utf8"), createPublicKey({ key: Buffer.from(a, "base64"), format: "der", type: "spki" }), Buffer.from(i, "base64"));
        } catch {
          return false;
        }
      },
    };
    const kanal = gozlemKanaliKur({ depo, gozlem: kulis.gozlem, anahtar, rastgele: sahteRastgele(), saat, zamanlayici, gunluk, elSikismaMs: 10_000, uzakIzinli: () => true });
    acilacak.push(() => kanal.kapat());
    const p = await port();
    const sunucu: KapatilabilirSunucu = await wsKur({ aralikMs: 60_000, herAralik: zamanlayici.herAralik }).dinle({
      host: "127.0.0.1",
      port: p,
      azamiCerceve: { "/sohbet": 1024, "/cihaz": 1024, "/gozlem": GOZLEM_AZAMI_CERCEVE.YUKARI },
      kimlikOncesiAzamiBayt: 16_384,
      ipBasinaAzamiBaglanti: 8,
      baglanti: (b) => (b.yol === "/gozlem" ? kanal.baglantiAl(b) : b.kapat(1008, "yol")),
    });
    acilacak.push(() => sunucu.kapat());

    // Sohbet kapsamlı ve bilinmeyen cihaz.
    const t1 = await Telefon.ac(p);
    assert.deepEqual(await t1.giris("tel-1", TEL), { v: 1, type: "error", code: "kanal_desteklenmiyor" });
    await t1.kapat();
    const t2 = await Telefon.ac(p);
    assert.deepEqual(await t2.giris("yok-1", AJ), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
    await t2.kapat();

    // Telefonun defteri: kimlikle tekilleştirir.
    const defter = new Map<string, GozlemKaydi>();
    let imlec = 0;
    let id: string | null = null;
    const cek = async (t: Telefon, enCok = Infinity): Promise<number> => {
      let n = 0;
      for (;;) {
        const parca = await t.istek({ v: 1, type: "iste", gunluk_id: id, sonra_sira: imlec });
        assert.equal(parca.type, "parca");
        if (parca.gunluk_id !== id) imlec = 0;
        id = parca.gunluk_id;
        for (const k of parca.kayitlar as GozlemKaydi[]) defter.set(gozlemKaydiAnahtari(k), k);
        imlec = parca.son_sira;
        n += 1;
        if ((parca.kayitlar.length === 0 && !parca.devami) || n >= enCok) return n;
      }
    };

    const t3 = await Telefon.ac(p);
    const w = await t3.giris("aj-1", AJ);
    assert.equal(w.type, "welcome");
    assert.deepEqual([w.gunluk_id, w.son_sira], ["00112233445566ff", 1_100]);
    assert.ok(Math.abs(w.server_time_ms - Date.now()) < 60_000);
    id = w.gunluk_id;
    assert.equal(await cek(t3, 1), 1);
    assert.equal(imlec, 500);
    await t3.kapat();

    const t4 = await Telefon.ac(p);
    await t4.giris("aj-1", AJ);
    assert.equal(await cek(t4), 3);
    assert.equal(defter.size, 1_100);
    assert.equal(imlec, 1_100);
    const durum = JSON.parse(readFileSync(join(kok, "kulis", "durum.json"), "utf8")) as Msg;
    assert.equal(durum.teslim.at(-1).sira, 1_100);

    // Anahtar: aç (yoklayıcı başlar), kapat.
    assert.deepEqual(await t4.istek({ v: 1, type: "ayar", kaynak: "pc", acik: true }), {
      v: 1,
      type: "tamam",
      islem: "ayar",
      kaynaklar: [{ kaynak: "pc", acik: true, basliklar: true }],
    });
    assert.equal(yoklayici.calisanSayisi(), 1);
    const kapali = await t4.istek({ v: 1, type: "ayar", kaynak: "pc", acik: false });
    assert.deepEqual(kapali.kaynaklar, [{ kaynak: "pc", acik: false, basliklar: true }]);
    assert.equal(yoklayici.calisanSayisi(), 0);

    // Sil: gün dosyaları gider; imleç ve kimlik geçerli kalır.
    assert.equal((await t4.istek({ v: 1, type: "sil" })).islem, "sil");
    assert.deepEqual(readdirSync(join(kok, "kulis", "gunluk")).filter((a) => a.endsWith(".jsonl")), []);
    const bos = await t4.istek({ v: 1, type: "iste", gunluk_id: id, sonra_sira: imlec });
    assert.deepEqual([bos.gunluk_id, bos.kayitlar.length, bos.son_sira, bos.devami], [id, 0, 1_100, false]);

    // Veri yukarı gidemez: kayıt taşıyan çerçeve bağlantıyı kapatır.
    const ret = await t4.istek({ v: 1, type: "iste", gunluk_id: id, sonra_sira: 0, kayitlar: [] });
    assert.deepEqual(ret, { v: 1, type: "error", code: "gecersiz_mesaj" });
    await t4.kapat();

    // §3.3: gözlem verisi eren.db'ye ve servis günlüğüne girmedi.
    depo.kapat();
    acilacak.splice(acilacak.indexOf(acilacak[0] as () => void), 1);
    for (const ad of readdirSync(kok)) {
      if (!ad.startsWith("eren.db") || !statSync(join(kok, ad)).isFile()) continue;
      const icerik = readFileSync(join(kok, ad)).toString("latin1");
      assert.equal(icerik.includes(GIZLI), false, ad);
      assert.equal(icerik.includes("YouTube"), false, ad);
    }
    const metin = JSON.stringify(gunluk.girdiler);
    assert.equal(metin.includes(GIZLI), false);
    assert.equal(metin.includes("YouTube"), false);
    assert.equal(metin.includes("firefox"), false);
  });
});
