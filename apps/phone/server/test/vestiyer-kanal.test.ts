/**
 * Gateway `/vestiyer` kanalı (Turne T2; `docs/VESTIYER.md` §10-§12). Gerçek gateway, gerçek depo (`:memory:`),
 * gerçek P-256 ve gerçek vestiyer deposu (bellekte disk); sahte WebSocket ve sahte zaman. Her aşağı çerçeve kablo
 * şemasından geçer. Gerçek soket ve gerçek disk: `vestiyer-uctan-uca.test.ts`.
 *
 * - Yol ve bağımlılık; `vestiyer-mesaj.json` vektörleri (yukarı çözücü, aşağı şema, imza metinleri ve örnekleri).
 * - Kimlik: sıra ve kodlar, yeniden oynatılan yanıt, bozuk kart, yanlış bağ imzası, zaman aşımı.
 * - Düşmanca istemci: başkasının adına zarf, kurcalanmış zarf, bilinmeyen alıcı, dakikada 60, sırada 4.
 * - `haber` sıklığı, `--kaldir`, bağ taşıma, iç hata.
 */
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { afterEach, describe, it } from "node:test";
import { fileURLToPath } from "node:url";
import {
  AZAMI_CERCEVE,
  VESTIYER_AZAMI_CERCEVE,
  VESTIYER_SINIRLARI,
  vestiyerAsagiCoz,
  vestiyerBagImzaMetni,
  vestiyerKimlikImzaMetni,
} from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { gatewayKur } from "../src/gateway.ts";
import type { GatewayBagimliliklari, VestiyerKanalYuzu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { vestiyerDeposuKur } from "../src/vestiyer-depo.ts";
import { imzaGecerliMi } from "../src/vestiyer-imza.ts";
import { sahteGunluk, sahteRastgele, sahteWs, sahteZaman } from "./sahte.ts";
import type { SahteWsBaglantisi } from "./sahte.ts";
import { anahtarUret, bagUret, bellekDiski, gercekAnahtar, gercekDogrula, imzala, zarfKur } from "./vestiyer-sahte.ts";
import type { Anahtar, Bag } from "./vestiyer-sahte.ts";

const T0 = Date.UTC(2026, 11, 4, 9, 0, 0);
const SUNUCU_IP = "100.64.0.10";
const IP1 = "100.64.0.20";
const IP2 = "100.64.0.21";
const NONCE = Buffer.alloc(32, 9).toString("base64");
const GIZLI = "GIZLIHATA7V";
type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
const VEKTOR = JSON.parse(
  readFileSync(join(dirname(fileURLToPath(import.meta.url)), "..", "..", "protocol", "vektorler", "vestiyer-mesaj.json"), "utf8"),
) as { yukari: Msg[]; asagi: Msg[]; imza: Msg };

const bosalt = async (): Promise<void> => {
  for (let i = 0; i < 40; i++) await new Promise<void>((r) => setImmediate(r));
};

const TEL_K = anahtarUret();
const IPAD_K = anahtarUret();
const IPAD2_K = anahtarUret();
const SOHBET_K = anahtarUret();
const TEL = bagUret("android", "Telefon");
const IPAD = bagUret("ios", "Tablet");
const YABANCI = bagUret("android");

class Ist {
  readonly b: SahteWsBaglantisi;
  private okunan = 0;
  constructor(b: SahteWsBaglantisi) {
    this.b = b;
  }
  yolla(m: Msg | string): void {
    this.b.mesajGonder(typeof m === "string" ? m : JSON.stringify(m));
  }
  /** Bütün aşağı çerçeveler (şemadan geçmiş). */
  hepsi(): Msg[] {
    return this.b.gonderilenler.map((ham) => {
      const s = vestiyerAsagiCoz(ham);
      assert.equal(s.ok, true, `şemaya uymayan aşağı çerçeve: ${ham.slice(0, 200)}`);
      return (s.ok ? s.mesaj : {}) as Msg;
    });
  }
  /** Son okumadan bu yana gelenler. */
  yeni(): Msg[] {
    const h = this.hepsi();
    const y = h.slice(this.okunan);
    this.okunan = h.length;
    return y;
  }
  /** `haber` dışındaki yeni çerçeveler. */
  yanitlar(): Msg[] {
    return this.yeni().filter((m) => m.type !== "haber");
  }
  haberler(): Msg[] {
    return this.hepsi().filter((m) => m.type === "haber");
  }
}

const acilacaklar: Array<() => void> = [];
afterEach(() => {
  for (const f of acilacaklar.splice(0)) f();
});

async function kur(sec: { vestiyer?: false | ((y: VestiyerKanalYuzu) => VestiyerKanalYuzu) } = {}) {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const veriyolu = veriyoluKur({ gunluk });
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, veriyolu, gunluk });
  acilacaklar.push(() => depo.kapat());
  const ws = sahteWs();
  const anahtar = gercekAnahtar();
  const disk = bellekDiski();
  const vestiyer = vestiyerDeposuKur({
    disk: disk.disk,
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    rastgele: sahteRastgele(3),
    gunluk,
    eslesmisMi: (id) => depo.kapsamliCihazGetir(id)?.kapsam === "ajanda",
  });
  const yuz = sec.vestiyer === false ? undefined : sec.vestiyer === undefined ? vestiyer : sec.vestiyer(vestiyer);
  /** Gateway'in duvar saati geri alınabilir (sahte saat geri gitmez): `simdiMs` = sahte saat − `geri.ms`. */
  const geri = { ms: 0 };
  const b = {
    ayar: { wsPort: 47821, sureler: { komutPayiMs: 15000 }, servis: { surum: "abc123def456", baslangic_ms: T0 } },
    depo,
    sohbetler: { konusma: () => null, durumlar: () => [], aktifTurlar: () => [], olustur: () => null, adlandir: () => null },
    planlar: { karar: async () => ({ ok: true, deger: undefined }) },
    isler: { soruCevapla: () => null, durdur: async () => null, aktifSayisi: () => 0, ram: () => ({ bosMb: 8000, toplamMb: 16000, dusuk: false }) },
    temizlik: { gecmisiSil: () => null, sohbetiSil: () => null },
    ...(yuz !== undefined && { vestiyer: yuz }),
    cihaz: { baglandi: () => undefined },
    kilit: { durum: () => ({ tur: "serbest" }) },
    sistem: { tailscaleAdresi: () => SUNUCU_IP },
    ws,
    anahtar,
    rastgele: sahteRastgele(),
    saat: { simdiMs: () => zaman.saat.simdiMs() - geri.ms },
    zamanlayici: zaman.zamanlayici,
    veriyolu,
    gunluk,
  } as unknown as GatewayBagimliliklari;
  const gw = gatewayKur(b);
  acilacaklar.push(() => void gw.kapat());
  const cihaz = (device_id: string, k: Anahtar, kapsam?: "ajanda", ip = IP1) =>
    depo.cihazEkle({ device_id, public_key: k.acik, tailscale_ip: ip, platform: "android", etiket: null, eslesme_ms: T0, ...(kapsam && { kapsam }) });
  cihaz("tel", TEL_K, "ajanda");
  cihaz("ipad", IPAD_K, "ajanda");
  cihaz("ipad2", IPAD2_K, "ajanda", IP2);
  cihaz("sohbet-1", SOHBET_K);
  await gw.baslat();
  await bosalt();

  const ac = (ip = IP1): Ist => new Ist(ws.baglan("/vestiyer", ip));
  /** `hello` → `auth_challenge` (PC imzası doğrulanır); `auth_response`'u kurup döndürür. */
  const sinama = (ist: Ist, device_id: string, k: Anahtar, bag: Bag) => {
    ist.yolla({ v: 1, type: "hello", device_id, client_nonce: NONCE });
    const ch = ist.yeni()[0] as Msg;
    if (ch?.type !== "auth_challenge") return { ch, yanit: null };
    const pcMetni = vestiyerKimlikImzaMetni({ rol: "pc", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce });
    assert.equal(gercekDogrula(anahtar.acikAnahtar(), pcMetni, ch.server_signature), true, "PC imzası");
    const yanit = {
      v: 1,
      type: "auth_response",
      signature: imzala(k.private, vestiyerKimlikImzaMetni({ rol: "cihaz", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce })),
      kart: bag.kart,
      bag_imza: imzala(bag.imza, vestiyerBagImzaMetni({ device_id, bag_id: bag.bag_id, client_nonce: NONCE, server_nonce: ch.server_nonce })),
    };
    return { ch, yanit };
  };
  const giris = async (device_id: string, k: Anahtar, bag: Bag, ip = IP1): Promise<Ist> => {
    const ist = ac(ip);
    const { yanit } = sinama(ist, device_id, k, bag);
    ist.yolla(yanit as Msg);
    await bosalt();
    const g = ist.yeni();
    assert.equal(g[0]?.type, "welcome", JSON.stringify(g));
    assert.equal(g[1]?.type, "haber");
    assert.equal(g[1]?.son_sira, g[0]?.son_sira);
    return ist;
  };
  const istek = async (ist: Ist, m: Msg): Promise<Msg> => {
    ist.yolla(m);
    await bosalt();
    return ist.yanitlar()[0] as Msg;
  };
  return { zaman, gunluk, depo, ws, anahtar, gw, vestiyer, disk, ac, sinama, giris, istek, geri };
}

const kapanis = (ist: Ist) => ist.b.kapanis;

describe("vestiyer: yol ve vektörler", () => {
  it("vestiyer yoksa yol dinlenmez (eski servis), varsa yalnız /vestiyer sınırı eklenir", async () => {
    const yok = await kur({ vestiyer: false });
    assert.deepEqual(yok.ws.istek()?.azamiCerceve, { "/sohbet": AZAMI_CERCEVE.SOHBET, "/cihaz": AZAMI_CERCEVE.CIHAZ });
    assert.deepEqual(yok.ws.baglan("/vestiyer", IP1).kapanis, { kod: 1008, neden: "kanal_desteklenmiyor" });
    const var_ = await kur();
    assert.deepEqual(var_.ws.istek()?.azamiCerceve, { "/sohbet": AZAMI_CERCEVE.SOHBET, "/cihaz": AZAMI_CERCEVE.CIHAZ, "/vestiyer": VESTIYER_AZAMI_CERCEVE.YUKARI });
  });

  it("vestiyer-mesaj.json yukarı: geçersizler çözücünün koduyla kapanır; geçerli iş çerçeveleri kimlikten önce yetkisiz", async () => {
    const o = await kur();
    for (const v of VEKTOR.yukari) {
      const ist = o.ac();
      ist.yolla(v.ham);
      await bosalt();
      const g = ist.yeni();
      let beklenen: string;
      if (!v.gecerli) beklenen = v.kod;
      else if (v.tur === "hello") beklenen = "cihaz_bilinmiyor"; // vektördeki cihaz bu PC'de eşleşmemiş
      else beklenen = "yetkisiz";
      assert.deepEqual(g, [{ v: 1, type: "error", code: beklenen }], v.ad);
      assert.equal(kapanis(ist)?.kod, beklenen === "protokol_uyumsuz" ? 1002 : 1008, v.ad);
    }
  });

  it("vestiyer-mesaj.json yukarı: kimlik sonrası geçerli koy/al/geri_al yanıt alır, bağlantı açık kalır", async () => {
    const o = await kur();
    const ist = await o.giris("ipad", IPAD_K, IPAD);
    for (const v of VEKTOR.yukari.filter((x) => x.gecerli && ["koy", "al", "geri_al"].includes(x.tur))) {
      const y = await o.istek(ist, JSON.parse(v.ham));
      if (v.tur === "koy") assert.deepEqual(y, { v: 1, type: "sonuc", istek_id: "k-1", ok: false, code: "zarf_gecersiz" }, "zarfın göndereni bu bağ değil");
      if (v.tur === "al") assert.equal(y?.type, "kutu", v.ad);
      if (v.tur === "geri_al") assert.equal((y as Msg).silinen, 0, v.ad);
      assert.equal(kapanis(ist), null, v.ad);
    }
  });

  it("vestiyer-mesaj.json aşağı ve imza: çözücü sonuçları ve imza metinleri/örnekleri tutar", () => {
    for (const v of VEKTOR.asagi) {
      const s = vestiyerAsagiCoz(v.ham);
      assert.equal(s.ok, v.gecerli, v.ad);
      if (!s.ok) assert.equal(s.kod, v.kod, v.ad);
    }
    for (const m of VEKTOR.imza.metinler.kimlik) assert.equal(vestiyerKimlikImzaMetni(m.girdi), m.metin);
    for (const m of VEKTOR.imza.metinler.bag) assert.equal(vestiyerBagImzaMetni(m.girdi), m.metin);
    for (const m of VEKTOR.imza.ornekler) assert.equal(imzaGecerliMi(gercekDogrula, m.acik_anahtar, m.metin, m.imza), true, m.ad);
  });
});

describe("vestiyer: kimlik", () => {
  it("sıra ve kodlar: kapsam, adres, PC imzası, yeniden oynatma, kart, bağ imzası, eşleşme adresi", async () => {
    const o = await kur();
    const dene = async (f: (ist: Ist) => void, ip = IP1): Promise<Msg[]> => {
      const ist = o.ac(ip);
      f(ist);
      await bosalt();
      assert.notEqual(kapanis(ist), null);
      return ist.yeni().filter((m) => m.type === "error");
    };
    const kod = (c: string) => [{ v: 1, type: "error", code: c }];
    assert.deepEqual(await dene((i) => i.yolla({ v: 1, type: "hello", device_id: "yok", client_nonce: NONCE })), kod("cihaz_bilinmiyor"));
    assert.deepEqual(await dene((i) => i.yolla({ v: 1, type: "hello", device_id: "sohbet-1", client_nonce: NONCE })), kod("kanal_desteklenmiyor"));
    assert.deepEqual(await dene((i) => i.yolla({ v: 1, type: "hello", device_id: "tel", client_nonce: NONCE }), SUNUCU_IP), kod("ip_uyusmuyor"));
    assert.deepEqual(await dene((i) => i.yolla({ v: 1, type: "hello", device_id: "tel", client_nonce: NONCE }), "192.0.2.7"), kod("ip_uyusmuyor"));
    // Yanlış anahtarla kimlik imzası.
    assert.deepEqual(
      await dene((i) => {
        const { yanit } = o.sinama(i, "tel", IPAD_K, TEL);
        i.yolla(yanit as Msg);
      }),
      kod("imza_gecersiz"),
    );
    // Başka oturumun yanıtı (başka server_nonce) yeniden oynatılır.
    const eski = o.ac();
    const { yanit: eskiYanit } = o.sinama(eski, "tel", TEL_K, TEL);
    assert.deepEqual(
      await dene((i) => {
        i.yolla({ v: 1, type: "hello", device_id: "tel", client_nonce: NONCE });
        i.yolla(eskiYanit as Msg);
      }),
      kod("imza_gecersiz"),
    );
    // Kart başkasının anahtarıyla imzalı (şema geçer, imza tutmaz).
    assert.deepEqual(
      await dene((i) => {
        const { yanit } = o.sinama(i, "tel", TEL_K, TEL);
        i.yolla({ ...(yanit as Msg), kart: { ...TEL.kart, imza: IPAD.kart.imza } });
      }),
      kod("kart_gecersiz"),
    );
    // Bağ imzası başka bağın anahtarıyla (kart geçerli ama sahibi kanıtlanmadı).
    assert.deepEqual(
      await dene((i) => {
        const { yanit } = o.sinama(i, "tel", TEL_K, TEL);
        i.yolla({ ...(yanit as Msg), kart: IPAD.kart });
      }),
      kod("kart_gecersiz"),
    );
    // Kart şemaya uymuyor: çözücü reddeder.
    assert.deepEqual(
      await dene((i) => {
        const { yanit } = o.sinama(i, "tel", TEL_K, TEL);
        i.yolla({ ...(yanit as Msg), kart: { ...TEL.kart, bag_id: IPAD.bag_id } });
      }),
      kod("gecersiz_mesaj"),
    );
    // Eşleşmedeki adresten başka bir Tailscale adresi.
    assert.deepEqual(
      await dene((i) => {
        const { yanit } = o.sinama(i, "tel", TEL_K, TEL);
        i.yolla(yanit as Msg);
      }, IP2),
      kod("ip_uyusmuyor"),
    );
    assert.equal(o.vestiyer.eslemeGecerliMi("tel", TEL.bag_id), false, "başarısız kimlik eşleme yazmaz");
  });

  it("kimlikten önce iş çerçevesi yetkisiz; 10 s'de bitmeyen kimlik zaman_asimi; kimlikten sonra ikinci hello yetkisiz", async () => {
    const o = await kur();
    const a = o.ac();
    a.yolla({ v: 1, type: "al", kutu_id: null, sonra_sira: 0 });
    assert.deepEqual(a.yeni(), [{ v: 1, type: "error", code: "yetkisiz" }]);
    const b = o.ac();
    o.zaman.ilerlet(VESTIYER_SINIRLARI.KIMLIK_MS);
    assert.deepEqual(b.yeni(), [{ v: 1, type: "error", code: "zaman_asimi" }]);
    const c = await o.giris("tel", TEL_K, TEL);
    c.yolla({ v: 1, type: "hello", device_id: "tel", client_nonce: NONCE });
    assert.deepEqual(c.yanitlar(), [{ v: 1, type: "error", code: "yetkisiz" }]);
  });
});

describe("vestiyer: akış ve düşmanca istemci", () => {
  it("telefon koyar, tablet haber alır ve çeker; haber en çok 2 s'de bir, arada gelenler tek habere toplanır", async () => {
    const o = await kur();
    const tel = await o.giris("tel", TEL_K, TEL);
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    o.zaman.ilerlet(VESTIYER_SINIRLARI.HABER_ARALIGI_MS);
    const z = zarfKur(TEL, IPAD, { blok: 2 });
    assert.deepEqual(await o.istek(tel, { v: 1, type: "koy", istek_id: "k1", yuva: "a".repeat(32), zarf: z }), { v: 1, type: "sonuc", istek_id: "k1", ok: true, sira: 1 });
    assert.deepEqual(ipad.haberler().at(-1), { v: 1, type: "haber", son_sira: 1 });
    const n = ipad.haberler().length;
    await o.istek(tel, { v: 1, type: "koy", istek_id: "k2", yuva: "b".repeat(32), zarf: zarfKur(TEL, IPAD) });
    await o.istek(tel, { v: 1, type: "koy", istek_id: "k3", yuva: "c".repeat(32), zarf: zarfKur(TEL, IPAD) });
    assert.equal(ipad.haberler().length, n, "2 s dolmadan haber yok");
    o.zaman.ilerlet(VESTIYER_SINIRLARI.HABER_ARALIGI_MS);
    assert.deepEqual(ipad.haberler().slice(n), [{ v: 1, type: "haber", son_sira: 3 }]);
    assert.equal(tel.haberler().length, 1, "gönderene haber gitmez (yalnız kimlik sonrası)");
    const k = await o.istek(ipad, { v: 1, type: "al", kutu_id: null, sonra_sira: 0 });
    assert.equal(k.type, "kutu");
    assert.deepEqual(k.zarflar.map((x: Msg) => x.sira), [1, 2, 3]);
    assert.deepEqual(k.zarflar[0].zarf, z);
    assert.deepEqual(k.zarflar[0].yuva, "a".repeat(32));
  });

  it("başkası adına zarf, kurcalanmış zarf, bilinmeyen alıcı: sonuc kodu, bağlantı açık", async () => {
    const o = await kur();
    const tel = await o.giris("tel", TEL_K, TEL);
    await o.giris("ipad", IPAD_K, IPAD);
    const koy = (istek_id: string, zarf: Msg) => o.istek(tel, { v: 1, type: "koy", istek_id, yuva: "d".repeat(32), zarf });
    const ret = (istek_id: string, code: string) => ({ v: 1, type: "sonuc", istek_id, ok: false, code });
    assert.deepEqual(await koy("x1", zarfKur(YABANCI, IPAD)), ret("x1", "zarf_gecersiz"), "geçerli imzalı ama başka bağın zarfı");
    const z = zarfKur(TEL, IPAD);
    const kurcali = { ...z, sifreli: Buffer.from(Buffer.from(z.sifreli, "base64").map((x, i) => (i === 5 ? x ^ 1 : x))).toString("base64") };
    assert.deepEqual(await koy("x2", kurcali), ret("x2", "zarf_gecersiz"));
    assert.deepEqual(await koy("x3", { ...z, olusma_ms: z.olusma_ms + 1 }), ret("x3", "zarf_gecersiz"), "üst bilgi imzalı");
    assert.deepEqual(await koy("x4", zarfKur(TEL, YABANCI)), ret("x4", "alici_bilinmiyor"));
    assert.equal(kapanis(tel), null);
    assert.equal((await koy("x5", z)).ok, true);
  });

  it("koy cihaz başına dakikada 60: fazlası cok_sik, yeniden bağlanmak sıfırlamaz, dakika dolunca açılır", async () => {
    const o = await kur();
    await o.giris("ipad", IPAD_K, IPAD);
    let tel = await o.giris("tel", TEL_K, TEL);
    const z = zarfKur(TEL, IPAD);
    for (let i = 0; i < VESTIYER_SINIRLARI.KOY_DAKIKA; i++) assert.equal((await o.istek(tel, { v: 1, type: "koy", istek_id: `k${i}`, yuva: "e".repeat(32), zarf: z })).ok, true);
    assert.equal((await o.istek(tel, { v: 1, type: "koy", istek_id: "fazla", yuva: "e".repeat(32), zarf: z })).code, "cok_sik");
    tel.b.istemciKopar();
    tel = await o.giris("tel", TEL_K, TEL);
    assert.equal((await o.istek(tel, { v: 1, type: "koy", istek_id: "yeni", yuva: "e".repeat(32), zarf: z })).code, "cok_sik");
    o.zaman.ilerlet(60_000);
    assert.equal((await o.istek(tel, { v: 1, type: "koy", istek_id: "sonra", yuva: "e".repeat(32), zarf: z })).ok, true);
  });

  it("saat geri giderse koy penceresi tıkanmaz: kayan pencere geçmişteki anları sayar, gelecektekileri değil", async () => {
    const o = await kur();
    await o.giris("ipad", IPAD_K, IPAD);
    const tel = await o.giris("tel", TEL_K, TEL);
    const z = zarfKur(TEL, IPAD);
    const koy = (istek_id: string) => o.istek(tel, { v: 1, type: "koy", istek_id, yuva: "e".repeat(32), zarf: z });
    for (let i = 0; i < VESTIYER_SINIRLARI.KOY_DAKIKA; i++) assert.equal((await koy(`k${i}`)).ok, true);
    assert.equal((await koy("fazla")).code, "cok_sik");
    o.geri.ms = 60 * 60 * 1000; // duvar saati bir saat geri alındı (NTP, elle)
    o.zaman.ilerlet(61_000);
    assert.equal((await koy("sonra")).ok, true, "bir saat boyunca cok_sik olmamalı");
  });

  it("saat geri giderse haber gecikmez: en çok 2 s içinde gelir", async () => {
    const o = await kur();
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    const tel = await o.giris("tel", TEL_K, TEL);
    o.zaman.ilerlet(5_000);
    o.geri.ms = 60 * 60 * 1000;
    const once = ipad.haberler().length;
    assert.equal((await o.istek(tel, { v: 1, type: "koy", istek_id: "h1", yuva: "e".repeat(32), zarf: zarfKur(TEL, IPAD) })).ok, true);
    o.zaman.ilerlet(VESTIYER_SINIRLARI.HABER_ARALIGI_MS);
    await bosalt();
    assert.equal(ipad.haberler().length, once + 1, "haber bir saat ertelenmemeli");
  });

  it("yanıtı beklemeden 5 çerçeve: sırada en çok 4, fazlası gecersiz_mesaj ile kapanır", async () => {
    const o = await kur();
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    for (let i = 0; i < 5; i++) ipad.yolla({ v: 1, type: "al", kutu_id: null, sonra_sira: 0 });
    await bosalt();
    assert.deepEqual(ipad.yanitlar().at(-1), { v: 1, type: "error", code: "gecersiz_mesaj" });
    assert.equal(kapanis(ipad)?.kod, 1008);
  });

  it("eslestir --kaldir: açık bağlantı kapanır, eşleme ve kutu silinir, alıcı artık bilinmiyor", async () => {
    const o = await kur();
    const tel = await o.giris("tel", TEL_K, TEL);
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    await o.istek(tel, { v: 1, type: "koy", istek_id: "k1", yuva: "f".repeat(32), zarf: zarfKur(TEL, IPAD) });
    assert.ok([...o.disk.dosyalar.keys()].some((k) => k.startsWith(`k${IPAD.bag_id}/z`)));
    assert.equal(o.depo.cihazKaldir("ipad").sonuc, "kaldirildi");
    o.zaman.ilerlet(2_000);
    await bosalt();
    assert.deepEqual(ipad.yanitlar().at(-1), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
    assert.deepEqual([...o.disk.dosyalar.keys()].filter((k) => k.includes(IPAD.bag_id)), []);
    assert.deepEqual(await o.istek(tel, { v: 1, type: "koy", istek_id: "k2", yuva: "f".repeat(32), zarf: zarfKur(TEL, IPAD) }), {
      v: 1,
      type: "sonuc",
      istek_id: "k2",
      ok: false,
      code: "alici_bilinmiyor",
    });
  });

  it("bağ başka cihaza taşınınca eski cihazın bağlantısı kapanır; kutu yeni cihazda sürer", async () => {
    const o = await kur();
    const tel = await o.giris("tel", TEL_K, TEL);
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    await o.istek(tel, { v: 1, type: "koy", istek_id: "k1", yuva: "1".repeat(32), zarf: zarfKur(TEL, IPAD) });
    const ipad2 = await o.giris("ipad2", IPAD2_K, IPAD, IP2);
    assert.deepEqual(ipad.yanitlar().at(-1), { v: 1, type: "error", code: "cihaz_bilinmiyor" });
    const k = await o.istek(ipad2, { v: 1, type: "al", kutu_id: null, sonra_sira: 0 });
    assert.equal(k.zarflar.length, 1);
  });

  it("depo hatası ic_hata ile kapanır; hata metni günlüğe girmez", async () => {
    const o = await kur({
      vestiyer: (y) => ({
        ...y,
        al: async () => {
          throw new Error(`${GIZLI} C:\\gizli\\yol`);
        },
      }),
    });
    const ipad = await o.giris("ipad", IPAD_K, IPAD);
    assert.deepEqual(await o.istek(ipad, { v: 1, type: "al", kutu_id: null, sonra_sira: 0 }), { v: 1, type: "error", code: "ic_hata" });
    assert.equal(kapanis(ipad)?.kod, 1011);
    assert.equal(JSON.stringify(o.gunluk.girdiler).includes(GIZLI), false);
  });
});
