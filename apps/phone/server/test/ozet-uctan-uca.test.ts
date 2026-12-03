/**
 * `/ozet` uçtan uca (Ezber Z11): gerçek `ws` sunucusu (`dis-dunya` `wsKur`, 127.0.0.1, rastgele port), gerçek `ws`
 * istemcisi, gerçek P-256, geçici veri kökünde gerçek depo (`eren.db`) ve gerçek özet deposu (`<kök>\ozet`,
 * `ozetDiskiKur`). Canlı servisin kökü, borusu ve kilidi kullanılmaz. EZBER.md §5.3'ün dört değişmezinden 1 ve 2
 * burada, 3 ve 4 `ozet-bagimlilik.test.ts`'te sabitlenir.
 */
import assert from "node:assert/strict";
import { createPublicKey, generateKeyPairSync, sign as imzaAt, verify as imzaDogrula } from "node:crypto";
import { existsSync, mkdtempSync, readdirSync, readFileSync, rmSync, statSync } from "node:fs";
import { createServer } from "node:net";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { after, before, describe, it } from "node:test";
import { WebSocket } from "ws";
import { gozlemKimlikImzaMetni, OZET_AZAMI_CERCEVE, ozetAsagiCoz, ozetKimlikImzaMetni } from "@eren/protocol";
import type { OzetGovdesi } from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { ozetDiskiKur, wsKur } from "../src/dis-dunya.ts";
import { ozetKanaliKur } from "../src/gateway-ozet.ts";
import { ozetAlanAdi, ozetDeposuKur } from "../src/ozet-depo.ts";
import type { AnahtarPortu, KapatilabilirSunucu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { sahteGunluk, sahteRastgele } from "./sahte.ts";

type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
const NONCE = Buffer.alloc(32, 5).toString("base64");
/** Özette geçen, başka hiçbir yerde geçmemesi gereken işaretler. */
const GIZLI_YER = "GIZLIYER77";
const GIZLI_UYG = "GIZLIUYG77";
const GIZLI_KONUSMA = "GIZLIKONUSMA77";

const anahtarUret = () => {
  const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  return { private: privateKey, acik: publicKey.export({ type: "spki", format: "der" }).toString("base64") };
};
type Anahtar = ReturnType<typeof anahtarUret>;
const imzala = (k: Anahtar["private"], metin: string): string => imzaAt("sha256", Buffer.from(metin, "utf8"), k).toString("base64");

const port = (): Promise<number> =>
  new Promise((coz, red) => {
    const s = createServer();
    s.once("error", red);
    s.listen(0, "127.0.0.1", () => {
      const p = (s.address() as { port: number }).port;
      s.close(() => coz(p));
    });
  });

const gun = (geri: number): string => new Date(Date.now() - geri * 86_400_000).toISOString().slice(0, 10);
const govde = (yer = GIZLI_YER): OzetGovdesi => ({
  kapsam: [{ kaynak: "ekran", oran: 100 }, { kaynak: "konum", oran: 80 }],
  telefon: { ekran_dk: 200, uygulamalar: [{ ad: GIZLI_UYG, dk: 60 }], ilk_dokunus: 450, son_dokunus: 1380 },
  yerler: [{ ad: yer, dk: 600, bloklar: [{ bas: 0, bit: 480 }] }],
  bildirimler: { uygulamalar: [{ ad: GIZLI_UYG, adet: 9 }], konusmalar: [{ ad: GIZLI_KONUSMA, adet: 4 }] },
  kisaltildi: false,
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
      const s = ozetAsagiCoz(veri.toString());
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
      const ws = new WebSocket(`ws://127.0.0.1:${p}/ozet`);
      const t = new Telefon(ws);
      ws.once("open", () => coz(t));
      ws.once("error", red);
    });
  }
  istek(m: Msg | string): Promise<Msg> {
    return new Promise((coz) => {
      this.bekleyen = coz;
      this.ws.send(typeof m === "string" ? m : JSON.stringify(m));
    });
  }
  /** Ret çerçevesinden sonra kapanışı da bekler. */
  async kapanisBekle(): Promise<number> {
    if (this.kapanis !== null) return this.kapanis;
    return new Promise((coz) => this.ws.once("close", (k) => coz(k)));
  }
  async giris(device_id: string, k: Anahtar, metinKur = ozetKimlikImzaMetni): Promise<Msg> {
    const ch = await this.istek({ v: 1, type: "hello", device_id, client_nonce: NONCE });
    if (ch.type !== "auth_challenge") return ch;
    return this.istek({
      v: 1,
      type: "auth_response",
      signature: imzala(k.private, metinKur({ rol: "telefon", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce })),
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

/** Ağaçtaki bütün dosyalar (köke göre). */
const agac = (kok: string): string[] =>
  existsSync(kok)
    ? (readdirSync(kok, { recursive: true, withFileTypes: true }) as import("node:fs").Dirent[])
        .filter((d) => d.isFile())
        .map((d) => join(d.parentPath, d.name).slice(kok.length + 1).replaceAll("\\", "/"))
        .sort()
    : [];

describe("özet uçtan uca: gerçek soket, geçici veri kökü", () => {
  const kok = mkdtempSync(join(tmpdir(), "eren-ozet-"));
  const ozetKoku = join(kok, "ozet");
  const kapanacak: Array<() => Promise<void> | void> = [];
  const gunluk = sahteGunluk();
  const AJ = anahtarUret();
  const AJ2 = anahtarUret();
  const TEL = anahtarUret();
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
  let depoAcik = true;
  const ozet = ozetDeposuKur({
    disk: ozetDiskiKur(ozetKoku),
    saat,
    zamanlayici,
    gunluk,
    saglayici: "Anthropic",
    eslesmisMi: (id) => depo.kapsamliCihazGetir(id) !== null,
  });
  let p = 0;
  const alan = ozetAlanAdi("aj-1");

  before(async () => {
    depo.cihazEkle({ device_id: "aj-1", public_key: AJ.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1, kapsam: "ajanda" });
    depo.cihazEkle({ device_id: "aj-2", public_key: AJ2.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1, kapsam: "ajanda" });
    depo.cihazEkle({ device_id: "tel-1", public_key: TEL.acik, tailscale_ip: "127.0.0.1", platform: "android", etiket: null, eslesme_ms: 1 });
    const pc = anahtarUret();
    const anahtar: Pick<AnahtarPortu, "imzala" | "dogrula"> = {
      imzala: (m) => imzala(pc.private, m),
      dogrula: (a, m, i) => {
        try {
          return imzaDogrula("sha256", Buffer.from(m, "utf8"), createPublicKey({ key: Buffer.from(a, "base64"), format: "der", type: "spki" }), Buffer.from(i, "base64"));
        } catch {
          return false;
        }
      },
    };
    const kanal = ozetKanaliKur({ depo, ozet, anahtar, rastgele: sahteRastgele(), saat, zamanlayici, gunluk, elSikismaMs: 10_000, uzakIzinli: () => true });
    p = await port();
    const sunucu: KapatilabilirSunucu = await wsKur({ aralikMs: 60_000, herAralik: zamanlayici.herAralik }).dinle({
      host: "127.0.0.1",
      port: p,
      azamiCerceve: { "/sohbet": 1024, "/cihaz": 1024, "/ozet": OZET_AZAMI_CERCEVE.YUKARI },
      kimlikOncesiAzamiBayt: 16_384,
      ipBasinaAzamiBaglanti: 8,
      baglanti: (b) => (b.yol === "/ozet" ? kanal.baglantiAl(b) : b.kapat(1008, "yol")),
    });
    kapanacak.push(() => kanal.kapat(), () => sunucu.kapat(), () => ozet.kapat());
  });

  after(async () => {
    for (const f of kapanacak.reverse()) await f();
    if (depoAcik) depo.kapat();
    rmSync(kok, { recursive: true, force: true });
  });

  it("eşleşmemiş, sohbet kapsamlı, yanlış imzalı ve kimliksiz istek reddedilir; diske bir şey yazılmaz", async () => {
    const t1 = await Telefon.ac(p);
    assert.deepEqual(await t1.giris("tel-1", TEL), { v: 1, type: "error", code: "kanal_desteklenmiyor" });
    const t2 = await Telefon.ac(p);
    assert.deepEqual(await t2.giris("yok-1", AJ), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
    // `/gozlem` imzası `/ozet`'te geçmez.
    const t3 = await Telefon.ac(p);
    assert.deepEqual(await t3.giris("aj-1", AJ, gozlemKimlikImzaMetni), { v: 1, type: "error", code: "imza_gecersiz" });
    // Başka cihazın anahtarıyla.
    const t4 = await Telefon.ac(p);
    assert.deepEqual(await t4.giris("aj-1", AJ2), { v: 1, type: "error", code: "imza_gecersiz" });
    const t5 = await Telefon.ac(p);
    assert.deepEqual(await t5.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde() }), { v: 1, type: "error", code: "yetkisiz" });
    for (const t of [t1, t2, t3, t4, t5]) assert.equal(await t.kapanisBekle(), 1008);
    assert.deepEqual(agac(ozetKoku), []);
  });

  it("değişmez 1: anahtar kapalıyken `ozet` diske hiçbir şey yazmadan `kapali` alır; rıza eşleşmeyle ya da başka kanalın çerçevesiyle açılmaz", async () => {
    const t = await Telefon.ac(p);
    const w = await t.giris("aj-1", AJ);
    assert.deepEqual({ ...w, server_time_ms: 0 }, {
      v: 1,
      type: "welcome",
      acik: false,
      saglayici: "Anthropic",
      son_ozet_gunu: null,
      son_not_sira: 0,
      ay_okuma: 0,
      ay_siniri: 31,
      okuma: "hazir",
      server_time_ms: 0,
    });
    assert.deepEqual(await t.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde() }), { v: 1, type: "error", code: "kapali" });
    assert.equal(await t.kapanisBekle(), 1008);
    assert.deepEqual(agac(ozetKoku), []);
    // `/gozlem`'in kaynak anahtarı burada çerçeve değildir: rıza açılmaz.
    const t2 = await Telefon.ac(p);
    await t2.giris("aj-1", AJ);
    assert.deepEqual(await t2.istek({ v: 1, type: "ayar", kaynak: "pc", acik: true }), { v: 1, type: "error", code: "gecersiz_mesaj" });
    assert.equal((await ozet.hal("aj-1")).acik, false);
    assert.deepEqual(agac(ozetKoku), []);
    assert.equal(gunluk.bul("ozet_ret").at(-1)?.alanlar?.code, "kapali");
  });

  it("rıza açılır, özet yazılır, aynı gün yerine yazılır; yeniden bağlanınca welcome son günü söyler", async () => {
    const t = await Telefon.ac(p);
    await t.giris("aj-1", AJ);
    assert.deepEqual(await t.istek({ v: 1, type: "ayar", acik: true }), { v: 1, type: "tamam", islem: "ayar", acik: true });
    assert.deepEqual(await t.istek({ v: 1, type: "ozet", gun: gun(2), govde: govde() }), { v: 1, type: "alindi", gun: gun(2) });
    assert.deepEqual(await t.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde("Ev") }), { v: 1, type: "alindi", gun: gun(1) });
    assert.deepEqual(await t.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde("Okul") }), { v: 1, type: "alindi", gun: gun(1) });
    assert.deepEqual(agac(ozetKoku), [`${alan}/durum.json`, `${alan}/gelen/${gun(1)}.json`, `${alan}/gelen/${gun(2)}.json`].sort());
    assert.equal((await ozet.ozetOku("aj-1", gun(1)))?.yerler?.[0]?.ad, "Okul");
    await t.kapat();
    const t2 = await Telefon.ac(p);
    const w = await t2.giris("aj-1", AJ);
    assert.deepEqual([w.acik, w.son_ozet_gunu], [true, gun(1)]);
    // Başka ajanda cihazının rızası ayrıdır: aj-1'in açık anahtarı aj-2'ye geçmez.
    const t3 = await Telefon.ac(p);
    assert.equal((await t3.giris("aj-2", AJ2)).acik, false);
    assert.deepEqual(await t3.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde() }), { v: 1, type: "error", code: "kapali" });
    await t2.kapat();
  });

  it("notlar döner: sayfa, imleç, devamı; başka cihaz bu notları göremez", async () => {
    for (let i = 0; i < 60; i++) await ozet.notEkle("aj-1", { tur: "not", metin: `not ${i}`, dayanak_gunler: [gun(1)] });
    await ozet.notEkle("aj-1", { tur: "oneri", metin: "Salı sabahı için kayıt?", dayanak_gunler: [gun(1)], oneri: { baslik: "Spor", tarih: null, dk: 600 } });
    const t = await Telefon.ac(p);
    assert.equal((await t.giris("aj-1", AJ)).son_not_sira, 61);
    const s1 = await t.istek({ v: 1, type: "notlar_iste", sonra_sira: 0 });
    assert.deepEqual([s1.type, s1.kayitlar.length, s1.son_sira, s1.devami], ["notlar", 50, 50, true]);
    const s2 = await t.istek({ v: 1, type: "notlar_iste", sonra_sira: s1.son_sira, azami: 20 });
    assert.deepEqual([s2.kayitlar.length, s2.son_sira, s2.devami, s2.kayitlar.at(-1).tur], [11, 61, false, "oneri"]);
    const s3 = await t.istek({ v: 1, type: "notlar_iste", sonra_sira: 61 });
    assert.deepEqual([s3.kayitlar.length, s3.son_sira, s3.devami], [0, 61, false]);
    await t.kapat();
    const t2 = await Telefon.ac(p);
    await t2.giris("aj-2", AJ2);
    assert.deepEqual(await t2.istek({ v: 1, type: "notlar_iste", sonra_sira: 0 }), { v: 1, type: "notlar", kayitlar: [], son_sira: 0, devami: false });
    await t2.kapat();
  });

  it("bozuk, şema dışı, pencere dışı ve büyük çerçeveler bağlantıyı kapatır; hiçbiri yazılmaz", async () => {
    const once = agac(ozetKoku);
    const gelenOnce = readFileSync(join(ozetKoku, alan, "gelen", `${gun(1)}.json`), "utf8");
    const dene = async (ham: string, beklenen: Msg, kod: number): Promise<void> => {
      const t = await Telefon.ac(p);
      await t.giris("aj-1", AJ);
      assert.deepEqual(await t.istek(ham), beklenen, ham.slice(0, 80));
      assert.equal(await t.kapanisBekle(), kod);
    };
    await dene("{bozuk", { v: 1, type: "error", code: "gecersiz_mesaj" }, 1008);
    const fazla = { v: 1, type: "ozet", gun: gun(1), govde: { ...govde(), metin: "{ileti}" } };
    await dene(JSON.stringify(fazla), { v: 1, type: "error", code: "gecersiz_mesaj" }, 1008);
    const sorgu = { v: 1, type: "ozet", gun: gun(1), govde: { ...govde(), pc: { turler: [], projeler: [], commit: 0, alanlar: [], aramalar: ["{sorgu}"] } } };
    await dene(JSON.stringify(sorgu), { v: 1, type: "error", code: "gecersiz_mesaj" }, 1008);
    await dene(JSON.stringify({ v: 1, type: "ozet", gun: gun(40), govde: govde() }), { v: 1, type: "error", code: "gecersiz_mesaj" }, 1008);
    await dene(JSON.stringify({ v: 2, type: "sil" }), { v: 1, type: "error", code: "protokol_uyumsuz" }, 1002);
    // Taşıma sınırı (`maxPayload`): çerçeve okunmadan kapanır.
    const t = await Telefon.ac(p);
    await t.giris("aj-1", AJ);
    assert.deepEqual(await t.istek(JSON.stringify({ v: 1, type: "sil", dolgu: "x".repeat(OZET_AZAMI_CERCEVE.YUKARI + 10) })), { type: "kapandi", kod: 1009 });
    assert.deepEqual(agac(ozetKoku), once);
    assert.equal(readFileSync(join(ozetKoku, alan, "gelen", `${gun(1)}.json`), "utf8"), gelenOnce);
  });

  it("okumayan istemci: gönderim tamponu sınırı aşınca bağlantı kapanır", async () => {
    for (let i = 0; i < 50; i++) await ozet.notEkle("aj-1", { tur: "not", metin: "ş".repeat(600), dayanak_gunler: [gun(1)] });
    const t = await Telefon.ac(p);
    await t.giris("aj-1", AJ);
    const alt = (t.ws as unknown as { _socket: { pause(): void; resume(): void } })._socket;
    alt.pause();
    const ret = (): boolean => gunluk.bul("tampon_doldu").some((g) => g.alanlar?.kanal === "ozet");
    // Her istek bir öncekinin yanıtı yollandıktan sonra (sıra sınırına değil tampon sınırına takılsın; yük altında
    // disk yavaşlasa da).
    const yanitlanan = (): number => gunluk.bul("ozet_notlar").length;
    for (let i = 0; i < 600 && !ret(); i++) {
      const once = yanitlanan();
      t.ws.send(JSON.stringify({ v: 1, type: "notlar_iste", sonra_sira: 61 }));
      for (let j = 0; j < 400 && yanitlanan() === once && !ret(); j++) await new Promise((coz) => setTimeout(coz, 5));
    }
    assert.equal(ret(), true);
    alt.resume();
    assert.equal(await t.kapanisBekle(), 1008);
  });

  it("anahtar kapanınca yeni özet `kapali`; `sil` özetleri ve notları dosya olarak siler, tekrarı zararsız", async () => {
    const t = await Telefon.ac(p);
    await t.giris("aj-1", AJ);
    assert.deepEqual(await t.istek({ v: 1, type: "ayar", acik: false }), { v: 1, type: "tamam", islem: "ayar", acik: false });
    // Kapatmak silmez (EZBER.md §5.7: silme ayrı istek); okuma yolu kapalı.
    assert.ok(agac(ozetKoku).includes(`${alan}/notlar.jsonl`));
    assert.equal(await ozet.ozetOku("aj-1", gun(1)), null);
    assert.deepEqual(await t.istek({ v: 1, type: "sil" }), { v: 1, type: "tamam", islem: "sil", acik: false });
    assert.deepEqual(agac(ozetKoku), [`${alan}/durum.json`]);
    assert.deepEqual(await t.istek({ v: 1, type: "sil" }), { v: 1, type: "tamam", islem: "sil", acik: false });
    assert.deepEqual(await t.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde() }), { v: 1, type: "error", code: "kapali" });
    assert.deepEqual(agac(ozetKoku), [`${alan}/durum.json`]);
  });

  it("eşleşmesi kaldırılan cihaz: açık bağlantı ilk çerçevede kapanır, bakım alanını siler", async () => {
    const t = await Telefon.ac(p);
    await t.giris("aj-1", AJ);
    await t.istek({ v: 1, type: "ayar", acik: true });
    await t.istek({ v: 1, type: "ozet", gun: gun(1), govde: govde() });
    assert.equal(depo.cihazKaldir("aj-1").sonuc, "kaldirildi");
    assert.deepEqual(await t.istek({ v: 1, type: "notlar_iste", sonra_sira: 0 }), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
    await ozet.bakim();
    assert.equal(existsSync(join(ozetKoku, alan)), false);
    assert.equal(agac(ozetKoku).some((y) => y.startsWith(alan)), false);
  });

  it("değişmez 2: özet eren.db'ye, servis günlüğüne ve hata metnine girmez; günlükte yalnız gün, boyut ve kod", () => {
    depo.kapat();
    depoAcik = false;
    for (const ad of readdirSync(kok)) {
      if (!ad.startsWith("eren.db") || !statSync(join(kok, ad)).isFile()) continue;
      const icerik = readFileSync(join(kok, ad)).toString("latin1");
      for (const g of [GIZLI_YER, GIZLI_UYG, GIZLI_KONUSMA, "Okul"]) assert.equal(icerik.includes(g), false, `${ad}: ${g}`);
    }
    const metin = JSON.stringify(gunluk.girdiler);
    for (const g of [GIZLI_YER, GIZLI_UYG, GIZLI_KONUSMA, "{ileti}", "{sorgu}", "Okul", "not 1"]) assert.equal(metin.includes(g), false, g);
    const alindi = gunluk.bul("ozet_alindi");
    assert.ok(alindi.length >= 4);
    for (const g of alindi) assert.deepEqual(Object.keys(g.alanlar ?? {}).sort(), ["bayt", "device_id", "gun", "kanal"]);
    for (const g of gunluk.bul("ozet_ret")) assert.deepEqual(Object.keys(g.alanlar ?? {}).sort(), ["bayt", "code", "device_id", "gun", "kanal"]);
  });
});
