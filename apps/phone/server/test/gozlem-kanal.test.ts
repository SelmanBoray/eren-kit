/**
 * Gateway `/gozlem` kanalı (Kulis K4; `docs/GOZLEM.md`, KULIS-KAYNAKLAR.md §5.3). Gerçek gateway, gerçek depo
 * (`:memory:`, kapsam tabloları), gerçek P-256 anahtarlar, gerçek Kulis modülü ve gözlem günlüğü (bellekte sahte
 * disk, sahte yoklayıcı); sahte WebSocket. Giden her `/gozlem` çerçevesi `gozlemAsagiCoz`'dan geçer. Gerçek soket
 * ve gerçek disk: `gozlem-uctan-uca.test.ts`.
 *
 * - Yol ve bağımlılık: `/gozlem` yalnız `gozlem` verilince dinlenir; öteki yolların sınırları değişmez.
 * - Kimlik: ajanda cihazı el sıkışır; sohbet cihazı, bilinmeyen cihaz, yanlış imza ve adres reddedilir.
 * - Çekme: imleçle parça parça, bağlantılar arası; teslim onayı; parça adet ve bayt sınırı.
 * - Günlük kimliği değişimi (karar 2026-12-03): telefon baştan çeker, kayıt kimliğiyle birleştirir, PC'nin
 *   artık tutmadığı geçmiş telefonda kalır.
 * - `ayar`, `sil`, günlüksüz PC, yetki kalkması, sıra sınırı, mahremiyet (günlük ve hata metni).
 */
import assert from "node:assert/strict";
import { createPublicKey, generateKeyPairSync, sign as imzaAt, timingSafeEqual, verify as imzaDogrula } from "node:crypto";
import type { KeyObject } from "node:crypto";
import { afterEach, describe, it } from "node:test";
import {
  AJANDA_AZAMI_CERCEVE,
  AZAMI_CERCEVE,
  ajandaKimlikImzaMetni,
  GOZLEM_AZAMI_CERCEVE,
  GOZLEM_GUNLUK_KIMLIGI_DESENI,
  GOZLEM_SINIRLARI,
  gozlemAsagiCoz,
  gozlemKaydiAnahtari,
  gozlemKimlikImzaMetni,
} from "@eren/protocol";
import type { CihazKapsami, GozlemKaydi } from "@eren/protocol";
import { depoAc } from "../src/depo.ts";
import { gatewayKur } from "../src/gateway.ts";
import { GOZLEM_AYAR_SINIRI, GOZLEM_BEKLEYEN_CERCEVE, GOZLEM_TAMPON_SINIRI, gozlemKanaliKur } from "../src/gateway-gozlem.ts";
import { kulisGunluguKur } from "../src/kulis-gunluk.ts";
import { KULIS_GUNLUK_KIMLIGI } from "../src/kulis-tipler.ts";
import type { GunlukKaydi, KulisKayit } from "../src/kulis-tipler.ts";
import { kulisKur } from "../src/kulis.ts";
import type { AnahtarPortu, GatewayBagimliliklari, GozlemYuzu } from "../src/sozlesme.ts";
import { veriyoluKur } from "../src/veriyolu.ts";
import { ornekSatiri, sahteKulisDiski, sahteOlayGunlugu, sahteYoklayici } from "./kulis-sahte.ts";
import type { SahteKulisDiski } from "./kulis-sahte.ts";
import { sahteGunluk, sahteRastgele, sahteWs, sahteZaman } from "./sahte.ts";
import type { SahteWsBaglantisi } from "./sahte.ts";

const T0 = Date.UTC(2026, 11, 1, 9, 0, 0);
const GUN = 86_400_000;
const SUNUCU_IP = "100.64.0.10";
const IP1 = "100.64.0.20";
const IP2 = "100.64.0.21";
const NONCE = Buffer.alloc(32, 7).toString("base64");
/** Mahremiyet testlerinin işareti: kayıt alanlarında durur, günlükte ve hata metninde hiç görünmemeli. */
const GIZLI = "GIZLIBASLIK7Q";

type Msg = Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any

const bosalt = async (): Promise<void> => {
  for (let i = 0; i < 30; i++) await new Promise<void>((r) => setImmediate(r));
};

interface Anahtarli {
  private: KeyObject;
  acik: string;
}
const anahtarUret = (): Anahtarli => {
  const { privateKey, publicKey } = generateKeyPairSync("ec", { namedCurve: "P-256" });
  return { private: privateKey, acik: publicKey.export({ type: "spki", format: "der" }).toString("base64") };
};
const TEL = anahtarUret();
const AJ1 = anahtarUret();
const AJ2 = anahtarUret();
const imzala = (k: KeyObject, metin: string): string => imzaAt("sha256", Buffer.from(metin, "utf8"), k).toString("base64");

function gercekAnahtar(): AnahtarPortu & { imzalananlar: string[]; acik: string } {
  const k = anahtarUret();
  const imzalananlar: string[] = [];
  return {
    imzalananlar,
    acik: k.acik,
    acikAnahtar: () => k.acik,
    imzala: (metin) => {
      imzalananlar.push(metin);
      return imzala(k.private, metin);
    },
    dogrula: (a, metin, imza) => {
      try {
        const p = createPublicKey({ key: Buffer.from(a, "base64"), format: "der", type: "spki" });
        return imzaDogrula("sha256", Buffer.from(metin, "utf8"), p, Buffer.from(imza, "base64"));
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

/** `n` kayıt: dilimler ve aralarda bir hâl; `baslik` mahremiyet işaretini taşır. */
const kayitlarUret = (n: number, basMs: number, ust: Partial<KulisKayit> = {}): KulisKayit[] =>
  Array.from({ length: n }, (_, i): KulisKayit =>
    i % 10 === 9
      ? { tip: "pc_hal", bas_ms: basMs + i * 60_000, bit_ms: basMs + (i + 1) * 60_000, hal: "izlendi" }
      : ({
          tip: "pc_dilim",
          bas_ms: basMs + i * 60_000,
          bit_ms: basMs + (i + 1) * 60_000,
          uyg: "firefox.exe",
          ad: "Firefox",
          tur: "video",
          site: "YouTube",
          baslik: `${GIZLI} ${i}`,
          ...ust,
        } as KulisKayit),
  );

class Ist {
  readonly kare: Msg[] = [];
  readonly b: SahteWsBaglantisi;
  constructor(b: SahteWsBaglantisi) {
    this.b = b;
  }
  yolla(m: Msg): void {
    this.b.mesajGonder(JSON.stringify(m));
  }
  /** Gelen her çerçeve kablo şemasından geçer. */
  oku(): Msg[] {
    for (const ham of this.b.gonderilenler.slice(this.kare.length)) {
      const s = gozlemAsagiCoz(ham);
      assert.equal(s.ok, true, `şemaya uymayan aşağı çerçeve: ${ham.slice(0, 200)}`);
      this.kare.push(s.ok ? s.mesaj : {});
    }
    return this.kare;
  }
  tur(t: string): Msg[] {
    return this.oku().filter((m) => m.type === t);
  }
  son(): Msg | undefined {
    return this.oku().at(-1);
  }
  get hataKodu(): string | undefined {
    return this.tur("error")[0]?.code;
  }
}

const acilacaklar: Array<() => void> = [];
afterEach(() => {
  for (const f of acilacaklar.splice(0)) f();
});

function kur(sec: { gozlem?: boolean; disk?: SahteKulisDiski } = {}) {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const veriyolu = veriyoluKur({ gunluk });
  const depo = depoAc({ yol: ":memory:", saat: zaman.saat, veriyolu, gunluk });
  acilacaklar.push(() => depo.kapat());
  const ws = sahteWs();
  const anahtar = gercekAnahtar();
  const disk = sec.disk ?? sahteKulisDiski();
  const yoklayici = sahteYoklayici();
  let n = 0;
  const kulis = kulisKur({
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    disk,
    yoklayici,
    olayGunlugu: sahteOlayGunlugu(""),
    rastgeleKimlik: () => (++n).toString(16).padStart(16, "a"),
    gunluk,
  });
  const b = {
    ayar: { wsPort: 47821, sureler: { komutPayiMs: 15000 }, servis: { surum: "abc123def456", baslangic_ms: T0 } },
    depo,
    sohbetler: { konusma: () => null, durumlar: () => [], aktifTurlar: () => [], olustur: () => null, adlandir: () => null },
    planlar: { karar: async () => ({ ok: true, deger: undefined }) },
    isler: { soruCevapla: () => null, durdur: async () => null, aktifSayisi: () => 0, ram: () => ({ bosMb: 8000, toplamMb: 16000, dusuk: false }) },
    temizlik: { gecmisiSil: () => null, sohbetiSil: () => null },
    ...(sec.gozlem !== false && { gozlem: kulis.gozlem }),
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
  const o = {
    zaman,
    gunluk,
    depo,
    ws,
    anahtar,
    disk,
    yoklayici,
    kulis,
    gw,
    cihazEkle(device_id: string, t: Anahtarli, ip: string, kapsam?: CihazKapsami): void {
      depo.cihazEkle({
        device_id,
        public_key: t.acik,
        tailscale_ip: ip,
        platform: "android",
        etiket: null,
        eslesme_ms: T0,
        ...(kapsam !== undefined && { kapsam }),
      });
    },
    /** Günlüğe doğrudan yazar (yoklayıcının yerine): kanalın okuduğu dosyalar. */
    async gunlugeYaz(kayitlar: readonly GunlukKaydi[], simdiMs = zaman.simdi(), kimlik = "0123456789abcdef"): Promise<void> {
      const g = kulisGunluguKur({ disk, rastgeleKimlik: () => kimlik });
      await g.yukle();
      for (let i = 0; i < kayitlar.length; i += 100) await g.ekle(kayitlar.slice(i, i + 100), simdiMs);
    },
    /** Kimliği tamamlanmış `/gozlem` bağlantısı; `welcome` gelmiştir. */
    async giris(device_id = "aj-1", t: Anahtarli = AJ1, ip = IP1, v: 1 | 2 = 1): Promise<Ist> {
      const ist = new Ist(ws.baglan("/gozlem", ip));
      ist.yolla({ v, type: "hello", device_id, client_nonce: NONCE });
      const ch = ist.son() as Msg;
      assert.equal(ch?.type, "auth_challenge", `sınama gelmedi: ${JSON.stringify(ist.oku())}`);
      ist.yolla({
        v,
        type: "auth_response",
        signature: imzala(t.private, gozlemKimlikImzaMetni({ rol: "telefon", device_id, client_nonce: NONCE, server_nonce: ch.server_nonce })),
      });
      await bosalt();
      assert.equal(ist.son()?.type, "welcome", `welcome gelmedi: ${JSON.stringify(ist.oku())}`);
      return ist;
    },
    /** Tek `iste` → `parca`. */
    async iste(ist: Ist, gunluk_id: string | null, sonra_sira: number, azami?: number, v: 1 | 2 = 1): Promise<Msg> {
      const once = ist.tur("parca").length;
      ist.yolla({ v, type: "iste", gunluk_id, sonra_sira, ...(azami !== undefined && { azami }) });
      await bosalt();
      const p = ist.tur("parca");
      assert.equal(p.length, once + 1, `parca gelmedi: ${JSON.stringify(ist.son())}`);
      return p.at(-1) as Msg;
    },
  };
  return o;
}

type Ortam = ReturnType<typeof kur>;

async function hazir(sec: Parameters<typeof kur>[0] = {}): Promise<Ortam> {
  const o = kur(sec);
  o.cihazEkle("tel-1", TEL, IP1);
  o.cihazEkle("aj-1", AJ1, IP1, "ajanda");
  o.cihazEkle("aj-2", AJ2, IP2, "ajanda");
  await o.gw.baslat();
  await bosalt();
  return o;
}

/**
 * Telefonun PC defterinin modeli (`docs/GOZLEM.md` "İstemci akışı"): kayıt kimliğiyle tekilleştirir; günlük
 * kimliği değişince imleci sıfırlar, hiçbir kaydı atmaz.
 */
class TelefonDefteri {
  gunlukId: string | null = null;
  imlec = 0;
  readonly kayitlar = new Map<string, GozlemKaydi>();
  /** Bir oturum: `welcome`'dan sonra boş parçaya dek çeker. Kaç parça geldiğini döner. */
  async cek(o: Ortam, ist: Ist, azami?: number): Promise<number> {
    const welcome = ist.tur("welcome").at(-1) as Msg;
    if (welcome.gunluk_id !== this.gunlukId) {
      this.gunlukId = welcome.gunluk_id;
      this.imlec = 0;
    }
    let parca = 0;
    for (;;) {
      const p = await o.iste(ist, this.gunlukId, this.imlec, azami);
      if (p.gunluk_id !== this.gunlukId) {
        this.gunlukId = p.gunluk_id;
        this.imlec = 0;
      }
      for (const k of p.kayitlar as GozlemKaydi[]) this.kayitlar.set(gozlemKaydiAnahtari(k), k);
      this.imlec = p.son_sira;
      parca += 1;
      if (p.kayitlar.length === 0 && !p.devami) return parca;
    }
  }
}

// ---------------------------------------------------------------------------------------------

describe("gözlem: yol ve bağımlılık", () => {
  it("gozlem yoksa yol dinlenmez, sınırlar bugünkü gibi; gelen bağlantı kapanır", async () => {
    const o = await hazir({ gozlem: false });
    assert.deepEqual(o.ws.istek()?.azamiCerceve, { "/sohbet": AZAMI_CERCEVE.SOHBET, "/cihaz": AZAMI_CERCEVE.CIHAZ });
    const b = o.ws.baglan("/gozlem", IP1);
    assert.deepEqual(b.kapanis, { kod: 1008, neden: "kanal_desteklenmiyor" });
  });

  it("gozlem verilince yalnız /gozlem sınırı eklenir", async () => {
    const o = await hazir();
    assert.deepEqual(o.ws.istek()?.azamiCerceve, {
      "/sohbet": AZAMI_CERCEVE.SOHBET,
      "/cihaz": AZAMI_CERCEVE.CIHAZ,
      "/gozlem": GOZLEM_AZAMI_CERCEVE.YUKARI,
    });
    assert.equal(AJANDA_AZAMI_CERCEVE.KANAL > GOZLEM_AZAMI_CERCEVE.YUKARI, true);
  });

  it("Kulis'in günlük kimliği biçimi protokolünkiyle aynı", () => {
    assert.equal(KULIS_GUNLUK_KIMLIGI.source, GOZLEM_GUNLUK_KIMLIGI_DESENI.source);
  });
});

describe("gözlem: kimlik", () => {
  it("ajanda cihazı el sıkışır; sunucu imzası gözlem metnine; welcome saat ve kaynaklarla", async () => {
    const o = await hazir();
    const ist = await o.giris();
    const ch = ist.tur("auth_challenge")[0] as Msg;
    const metin = gozlemKimlikImzaMetni({ rol: "pc", device_id: "aj-1", client_nonce: NONCE, server_nonce: ch.server_nonce });
    const p = createPublicKey({ key: Buffer.from(o.anahtar.acik, "base64"), format: "der", type: "spki" });
    assert.equal(imzaDogrula("sha256", Buffer.from(metin, "utf8"), p, Buffer.from(ch.server_signature, "base64")), true);
    assert.equal(ist.b.kimlikDogrulandiMi, true);
    assert.deepEqual(ist.tur("welcome")[0], {
      v: 1,
      type: "welcome",
      gunluk_id: null,
      son_sira: 0,
      server_time_ms: T0,
      kaynaklar: [{ kaynak: "pc", acik: false, basliklar: true }],
    });
  });

  it("sohbet kapsamlı cihaz sunucu imzası almadan kanal_desteklenmiyor", async () => {
    const o = await hazir();
    const ist = new Ist(o.ws.baglan("/gozlem", IP1));
    ist.yolla({ v: 1, type: "hello", device_id: "tel-1", client_nonce: NONCE });
    assert.equal(ist.hataKodu, "kanal_desteklenmiyor");
    assert.equal(ist.b.kapanis?.kod, 1008);
    assert.deepEqual(o.anahtar.imzalananlar, []);
  });

  it("bilinmeyen cihaz, ajanda imzası, yanlış adres, kimliksiz istek, sürüm, eşleştirme ve zaman aşımı reddedilir", async () => {
    const o = await hazir();
    const durum: Record<string, string | undefined> = {};

    const a = new Ist(o.ws.baglan("/gozlem", IP1));
    a.yolla({ v: 1, type: "hello", device_id: "yok-1", client_nonce: NONCE });
    durum.bilinmeyen = a.hataKodu;

    // `/ajanda` imzası `/gozlem`'de geçmez.
    const b = new Ist(o.ws.baglan("/gozlem", IP1));
    b.yolla({ v: 1, type: "hello", device_id: "aj-1", client_nonce: NONCE });
    const ch = b.son() as Msg;
    b.yolla({
      v: 1,
      type: "auth_response",
      signature: imzala(AJ1.private, ajandaKimlikImzaMetni({ rol: "telefon", device_id: "aj-1", client_nonce: NONCE, server_nonce: ch.server_nonce })),
    });
    durum.ajandaImzasi = b.hataKodu;

    // aj-1'in kaydı IP1; IP2'den doğru imzayla gelse de adres tutmaz.
    const c = new Ist(o.ws.baglan("/gozlem", IP2));
    c.yolla({ v: 1, type: "hello", device_id: "aj-1", client_nonce: NONCE });
    const ch2 = c.son() as Msg;
    c.yolla({
      v: 1,
      type: "auth_response",
      signature: imzala(AJ1.private, gozlemKimlikImzaMetni({ rol: "telefon", device_id: "aj-1", client_nonce: NONCE, server_nonce: ch2.server_nonce })),
    });
    durum.adres = c.hataKodu;

    const d = new Ist(o.ws.baglan("/gozlem", IP1));
    d.yolla({ v: 1, type: "iste", gunluk_id: null, sonra_sira: 0 });
    durum.kimliksiz = d.hataKodu;

    const e = new Ist(o.ws.baglan("/gozlem", IP1));
    e.yolla({ v: 3, type: "hello", device_id: "aj-1", client_nonce: NONCE });
    durum.surum = e.hataKodu;

    const f = new Ist(o.ws.baglan("/gozlem", IP1));
    f.yolla({ v: 1, type: "pair_request", kod: "ABC123XYZ9", public_key: AJ1.acik, platform: "android" });
    durum.eslestirme = f.hataKodu;

    const z = new Ist(o.ws.baglan("/gozlem", IP1));
    o.zaman.ilerlet(10_000);
    durum.zaman = z.hataKodu;

    // Tailscale dışı adres sınama bile almaz.
    const y = new Ist(o.ws.baglan("/gozlem", "192.168.1.5"));
    y.yolla({ v: 1, type: "hello", device_id: "aj-1", client_nonce: NONCE });
    durum.disAdres = y.hataKodu;

    assert.deepEqual(durum, {
      bilinmeyen: "cihaz_bilinmiyor",
      ajandaImzasi: "imza_gecersiz",
      adres: "ip_uyusmuyor",
      kimliksiz: "yetkisiz",
      surum: "protokol_uyumsuz",
      eslestirme: "gecersiz_mesaj",
      zaman: "zaman_asimi",
      disAdres: "ip_uyusmuyor",
    });
    assert.equal(e.b.kapanis?.kod, 1002);
  });

  it("eşleşmesi kaldırılan cihazın açık bağlantısı sonraki çerçevede ve yoklamada kapanır", async () => {
    const o = await hazir();
    const ist = await o.giris();
    o.depo.cihazKaldir("aj-1");
    ist.yolla({ v: 1, type: "iste", gunluk_id: null, sonra_sira: 0 });
    assert.equal(ist.hataKodu, "cihaz_bilinmiyor");
    const ist2 = await o.giris("aj-2", AJ2, IP2);
    o.depo.cihazKaldir("aj-2");
    o.zaman.ilerlet(60_000);
    assert.equal(ist2.hataKodu, "cihaz_bilinmiyor");
  });
});

describe("gözlem: çekme, imleç ve teslim", () => {
  it("parça parça, bağlantılar arası; boşluk ve çift yok; son iste her şeyi onaylar", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(1_234, T0 - 2 * GUN));
    const tel = new TelefonDefteri();

    // İlk oturum bir parçada kopar.
    const ist1 = await o.giris();
    const w = ist1.tur("welcome")[0] as Msg;
    assert.equal(w.gunluk_id, "0123456789abcdef");
    assert.equal(w.son_sira, 1_234);
    tel.gunlukId = w.gunluk_id;
    const p1 = await o.iste(ist1, tel.gunlukId, 0);
    assert.equal(p1.kayitlar.length, GOZLEM_SINIRLARI.PARCA_ADET);
    assert.equal(p1.devami, true);
    for (const k of p1.kayitlar) tel.kayitlar.set(gozlemKaydiAnahtari(k), k);
    tel.imlec = p1.son_sira;
    ist1.b.istemciKopar();
    // Kopmadan önce ilk parça onaylanmadı (onay bir sonraki `iste`'dir).
    assert.equal(JSON.parse(o.disk.dosyalar.get("durum.json") as string).teslim.length, 0);

    const ist2 = await o.giris();
    const parca = await tel.cek(o, ist2);
    assert.equal(parca, 3, "500 + 234, sonra boş parça");
    const siralar = [...tel.kayitlar.values()].map((k) => k.sira).sort((a, b) => a - b);
    assert.deepEqual(siralar, Array.from({ length: 1_234 }, (_, i) => i + 1));
    assert.equal(tel.imlec, 1_234);
    const durum = JSON.parse(o.disk.dosyalar.get("durum.json") as string) as Msg;
    assert.equal(durum.teslim.at(-1).sira, 1_234);
    assert.equal(durum.teslim.at(-1).an_ms, T0);
  });

  it("azami ve bayt sınırı: parça PARCA_BAYT'ı aşmaz, devami doğru", async () => {
    const o = await hazir();
    // Her dilim ~ 950 bayt: 500 kayıt 256 KiB'ı aşar.
    await o.gunlugeYaz(kayitlarUret(600, T0 - GUN, { baslik: "ğ".repeat(200), sanatci: "ş".repeat(200) } as Partial<KulisKayit>));
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    const p = await o.iste(ist, id, 0);
    const bayt = Buffer.byteLength(JSON.stringify(p.kayitlar), "utf8");
    assert.ok(p.kayitlar.length < 500 && p.kayitlar.length > 100, String(p.kayitlar.length));
    assert.ok(bayt <= GOZLEM_SINIRLARI.PARCA_BAYT, String(bayt));
    assert.equal(p.devami, true);
    assert.equal(p.son_sira, p.kayitlar.at(-1).sira);
    const k = await o.iste(ist, id, p.son_sira, 7);
    assert.equal(k.kayitlar.length, 7);
    assert.equal(k.kayitlar[0].sira, p.son_sira + 1);
  });

  it("onaylanan kayıt 7 gün sonra silinir, onaylanmayan durur", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(50, T0 - 3 * GUN), T0 - 3 * GUN);
    await o.gunlugeYaz(kayitlarUret(50, T0 - GUN), T0 - GUN);
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    await o.iste(ist, id, 0, 60);
    await o.iste(ist, id, 60, 1);
    // 60'a kadar onaylandı (T0'da). 7 gün sonra günlüğün kendi temizliği.
    const g = kulisGunluguKur({ disk: o.disk, rastgeleKimlik: () => "ffffffffffffffff" });
    await g.yukle();
    assert.equal(await g.temizle(T0 + 7 * GUN - 1), 0);
    assert.equal(await g.temizle(T0 + 7 * GUN), 60);
    assert.deepEqual((await g.sonra(0, 1_000)).map((k) => k.sira)[0], 61);
  });

  it("telefonun imleci PC'nin sayacını aşarsa onay yok, baştan; sonra yazılan kayıtlar kaybolmaz", async () => {
    // Telefon hatası ya da geri yüklenmiş yedek/durum dosyası: imleç 99, PC'nin sayacı 5. İmleç onay sayılsaydı
    // 6-50 hiç gönderilmeden onaylanır, 7 gün sonra silinirdi.
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(5, T0 - GUN));
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    const p = await o.iste(ist, id, 99);
    assert.deepEqual([p.gunluk_id, p.kayitlar.map((k: GozlemKaydi) => k.sira), p.son_sira, p.devami], [id, [1, 2, 3, 4, 5], 5, false]);
    await o.gunlugeYaz(kayitlarUret(45, T0 - GUN / 2));
    const p2 = await o.iste(ist, id, 99);
    assert.equal(p2.kayitlar[0].sira, 1);
    assert.equal(p2.son_sira, 50);
    assert.deepEqual(JSON.parse(o.disk.dosyalar.get("durum.json") as string).teslim, []);
    assert.deepEqual(o.gunluk.bul("gozlem_parca").map((g) => g.alanlar?.bastan), [true, true]);
    // Telefonun tekilleştiren defteri baştan çekişte hiçbir şey kaybetmez.
    const tel = new TelefonDefteri();
    tel.gunlukId = id;
    tel.imlec = 99;
    await tel.cek(o, ist);
    assert.equal(tel.kayitlar.size, 50);
    assert.equal(tel.imlec, 50);
  });

  it("bozuk sıralı satır (kesirli, çift) kanalı tıkamaz: atlanır, ic_hata yok", async () => {
    const gunDosyasi = (o: Ortam): string => [...o.disk.dosyalar.keys()].find((a) => a.startsWith("gunluk/")) as string;
    const ekle = (o: Ortam, satirlar: readonly object[]): void => {
      const ad = gunDosyasi(o);
      o.disk.dosyalar.set(ad, (o.disk.dosyalar.get(ad) as string) + satirlar.map((s) => `${JSON.stringify(s)}\n`).join(""));
    };
    const dilim = (sira: number, uyg: string): object => ({ sira, tip: "pc_dilim", bas_ms: T0 - GUN + sira * 1_000, bit_ms: T0 - GUN + sira * 1_000 + 500, uyg, ad: "A", tur: "diger" });

    // Kesirli sıra en sonda: sayaç ona çıkarsa welcome bile şemadan geçmez.
    const a = await hazir();
    await a.gunlugeYaz(kayitlarUret(2, T0 - 2 * GUN), T0 - GUN);
    ekle(a, [dilim(2.5, "kesirli.exe")]);
    const ia = await a.giris();
    const wa = ia.tur("welcome")[0] as Msg;
    assert.equal(wa.son_sira, 2);
    const pa = await a.iste(ia, wa.gunluk_id, 0);
    assert.deepEqual([pa.kayitlar.map((k: GozlemKaydi) => k.sira), pa.son_sira], [[1, 2], 2]);

    // Aynı sıra iki kez (ikincisi başka kayıt) ve araya kesirli: parça yine kesin artan.
    const b = await hazir();
    await b.gunlugeYaz(kayitlarUret(2, T0 - 2 * GUN), T0 - GUN);
    ekle(b, [dilim(2, "cift.exe"), dilim(2.5, "kesirli.exe"), dilim(3, "uc.exe")]);
    const ib = await b.giris();
    const wb = ib.tur("welcome")[0] as Msg;
    const pb = await b.iste(ib, wb.gunluk_id, 0);
    assert.equal(ib.hataKodu, undefined);
    assert.deepEqual([pb.kayitlar.map((k: GozlemKaydi) => k.sira), pb.son_sira, pb.devami], [[1, 2, 3], 3, false]);
    const atlandi = b.gunluk.bul("gozlem_kayit_atlandi", "hata")[0];
    assert.deepEqual(atlandi?.alanlar, { kanal: "gozlem", adet: 1, neden: "sira", siralar: "2", yollar: "sira" });
    // Sonraki istek (onay 3) de tıkanmaz.
    const pb2 = await b.iste(ib, wb.gunluk_id, 3);
    assert.deepEqual([pb2.kayitlar.length, pb2.son_sira], [0, 3]);
  });

  it("iki ajanda cihazı: teslim onayı ve silme PC günlüğünde ortaktır (belgelenen sınır)", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(10, T0 - GUN), T0 - GUN);
    // Depo iki ajanda cihazını aynı anda eşleşmiş tutar (`hazir`: aj-1, aj-2).
    assert.equal(o.depo.eslesmeler().filter((e) => e.kapsam === "ajanda").length, 2);
    const t1 = new TelefonDefteri();
    await t1.cek(o, await o.giris());
    // aj-1'in onayı aj-2'yi beklemez; aj-2 PC'de duranı yine baştan alır.
    assert.equal(JSON.parse(o.disk.dosyalar.get("durum.json") as string).teslim.at(-1).sira, 10);
    const t2 = new TelefonDefteri();
    await t2.cek(o, await o.giris("aj-2", AJ2, IP2));
    assert.equal(t2.kayitlar.size, 10);
  });
});

describe("gözlem: günlük kimliği değişince (karar 2026-12-03)", () => {
  it("telefon baştan çeker, kimlikle birleştirir; PC'nin sildiği geçmiş telefonda kalır; eski imleç onaylamaz", async () => {
    const o = await hazir();
    // A grubu (sıra 1-40) T0'da çekilip onaylanır.
    await o.gunlugeYaz(kayitlarUret(40, T0 - 30 * GUN), T0 - 30 * GUN);
    const tel = new TelefonDefteri();
    const ist1 = await o.giris();
    await tel.cek(o, ist1);
    ist1.b.istemciKopar();
    // 8 gün sonra B grubu (41-80) yazılır ve çekilir (onay 80, bugün).
    o.zaman.ilerlet(8 * GUN);
    const simdi = o.zaman.simdi();
    await o.gunlugeYaz(kayitlarUret(40, simdi - GUN), simdi - GUN);
    const ist2 = await o.giris();
    await tel.cek(o, ist2);
    ist2.b.istemciKopar();
    assert.equal(tel.kayitlar.size, 80);
    const eskiId = tel.gunlukId;

    // PC A'yı teslimden 7 gün sonra siler (B duruyor); sonra durum dosyası kaybolur (elektrik kesintisi) ve
    // günlük gün dosyalarından yeni kimlikle yeniden kurulur.
    const g = kulisGunluguKur({ disk: o.disk, rastgeleKimlik: () => "ffffffffffffffff" });
    await g.yukle();
    assert.equal(await g.temizle(simdi), 40);
    o.disk.dosyalar.delete("durum.json");
    await o.gunlugeYaz(kayitlarUret(5, simdi + 60_000), simdi + 120_000, "0000000000000bbb");

    const ist = await o.giris();
    const w = ist.tur("welcome")[0] as Msg;
    assert.notEqual(w.gunluk_id, eskiId);
    // Eski kimlikle gelen istek: onay yok, baştan.
    const p = await o.iste(ist, eskiId, 80);
    assert.equal(p.gunluk_id, w.gunluk_id);
    assert.equal(p.kayitlar[0].sira, 41);
    const durum = JSON.parse(o.disk.dosyalar.get("durum.json") as string) as Msg;
    assert.deepEqual(durum.teslim, []);

    await tel.cek(o, ist);
    // 80 eski (40'ı PC'de yok) + 5 yeni; çift yok, kayıp yok.
    assert.equal(tel.kayitlar.size, 85);
    assert.equal(tel.gunlukId, w.gunluk_id);
    const eski = [...tel.kayitlar.values()].filter((k) => "bas_ms" in k && k.bas_ms < T0 - 29 * GUN);
    assert.equal(eski.length, 40);
  });

  it("elle bozulmuş günlük kimliği kanalda yenilenir, kayıt silinmez", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(3, T0 - GUN), T0 - GUN, "elle-yazildi");
    const ist = await o.giris();
    const w = ist.tur("welcome")[0] as Msg;
    assert.match(w.gunluk_id, /^[0-9a-f]{16}$/);
    assert.equal((await o.iste(ist, w.gunluk_id, 0)).kayitlar.length, 3);
    assert.equal(o.gunluk.bul("gunluk_kimligi_yenilendi").length, 1);
  });
});

describe("gözlem: ayar, sil, günlüksüz PC", () => {
  it("PC'de günlük yoksa welcome ve parca boş; hiçbir dosya oluşmaz", async () => {
    const o = await hazir();
    const ist = await o.giris();
    const p = await o.iste(ist, null, 0);
    assert.deepEqual([p.gunluk_id, p.kayitlar, p.son_sira, p.devami], [null, [], 0, false]);
    assert.deepEqual([...o.disk.dosyalar.keys()], []);
  });

  it("ayar PC kaynağını açar ve kapatır; başlık anahtarı verilmezse korunur", async () => {
    const o = await hazir();
    const ist = await o.giris();
    ist.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: true, basliklar: false });
    await bosalt();
    assert.deepEqual(ist.son(), { v: 1, type: "tamam", islem: "ayar", kaynaklar: [{ kaynak: "pc", acik: true, basliklar: false }] });
    assert.equal(o.yoklayici.calisanSayisi(), 1);
    assert.deepEqual(JSON.parse(o.disk.dosyalar.get("ayar.json") as string), { pc: { acik: true, basliklar: false } });

    ist.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: false });
    await bosalt();
    assert.deepEqual(ist.son()?.kaynaklar, [{ kaynak: "pc", acik: false, basliklar: false }]);
    assert.equal(o.yoklayici.calisanSayisi(), 0);
    // Yeni bağlantının welcome'ı da aynı anahtarları söyler.
    const ist2 = await o.giris();
    assert.deepEqual(ist2.tur("welcome")[0]?.kaynaklar, [{ kaynak: "pc", acik: false, basliklar: false }]);
  });

  it("sil PC'deki kopyayı siler; kimlik ve sayaç kalır, imleç geçerli", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(30, T0 - 2 * GUN), T0 - 2 * GUN);
    await o.gunlugeYaz(kayitlarUret(30, T0 - GUN), T0 - GUN);
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    await o.iste(ist, id, 0, 10);
    ist.yolla({ v: 1, type: "sil", kaynak: "pc" });
    await bosalt();
    assert.equal(ist.son()?.type, "tamam");
    assert.equal(ist.son()?.islem, "sil");
    const gunDosyalari = [...o.disk.dosyalar.keys()].filter((a) => a.startsWith("gunluk/"));
    assert.deepEqual(gunDosyalari, []);
    const p = await o.iste(ist, id, 10);
    assert.deepEqual([p.gunluk_id, p.kayitlar.length, p.devami], [id, 0, false]);
    const ist2 = await o.giris();
    assert.deepEqual([ist2.tur("welcome")[0]?.gunluk_id, ist2.tur("welcome")[0]?.son_sira], [id, 60]);
  });

  it("kaynak açıkken sil açık dilimi de atar: silmeden önceki zaman bir daha yazılmaz", async () => {
    const o = await hazir();
    o.disk.dosyalar.set("ayar.json", JSON.stringify({ pc: { acik: true, basliklar: true } }));
    await o.kulis.baslat();
    await bosalt();
    const s = o.yoklayici.surecler[0];
    assert.ok(s !== undefined);
    for (let i = 0; i < 12; i++) {
      o.zaman.ilerlet(5_000);
      s.satir(ornekSatiri({ exe: "firefox.exe", ad: "Firefox", baslik: `${GIZLI} - YouTube — Mozilla Firefox` }));
      await bosalt();
    }
    const ist = await o.giris();
    const silAni = o.zaman.simdi();
    ist.yolla({ v: 1, type: "sil" });
    await bosalt();
    assert.equal(ist.son()?.islem, "sil");
    for (let i = 0; i < 12; i++) {
      o.zaman.ilerlet(5_000);
      s.satir(ornekSatiri({ exe: "code.exe", ad: "Visual Studio Code", baslik: "x" }));
      await bosalt();
    }
    await o.kulis.kapat();
    await bosalt();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    const p = await o.iste(ist, id, 0);
    assert.ok(p.kayitlar.length > 0);
    for (const k of p.kayitlar) assert.ok(k.bas_ms >= silAni, JSON.stringify(k));
  });
});

describe("gözlem: sıra ve mahremiyet", () => {
  it("bağlantı başına sıra: yanıtlar istek sırasıyla; sınırı aşan bağlantı kapanır", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(20, T0 - GUN));
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    for (const s of [0, 5, 10]) ist.yolla({ v: 1, type: "iste", gunluk_id: id, sonra_sira: s, azami: 5 });
    await bosalt();
    assert.deepEqual(ist.tur("parca").map((p) => p.kayitlar[0].sira), [1, 6, 11]);
    for (let i = 0; i <= GOZLEM_BEKLEYEN_CERCEVE; i++) ist.yolla({ v: 1, type: "iste", gunluk_id: id, sonra_sira: 0 });
    assert.equal(ist.hataKodu, "gecersiz_mesaj");
  });

  it("okumayan istemci: gönderim tamponu sınırı aşılınca gecersiz_mesaj, günlük okunmaz", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(20, T0 - GUN));
    const ist = await o.giris();
    const id = (ist.tur("welcome")[0] as Msg).gunluk_id;
    let tampon = GOZLEM_TAMPON_SINIRI;
    (ist.b as unknown as { bekleyenBayt: () => number }).bekleyenBayt = () => tampon;
    // Sınırda (okunmamış tek parça kadar) iş sürer.
    assert.equal((await o.iste(ist, id, 0, 5)).kayitlar.length, 5);
    tampon = GOZLEM_TAMPON_SINIRI + 1;
    const okunan: string[] = [];
    const oku = o.disk.oku;
    o.disk.oku = async (ad) => {
      okunan.push(ad);
      return oku(ad);
    };
    ist.yolla({ v: 1, type: "iste", gunluk_id: null, sonra_sira: 0 });
    await bosalt();
    assert.equal(ist.hataKodu, "gecersiz_mesaj");
    assert.equal(ist.b.kapanis?.kod, 1008);
    assert.deepEqual(okunan, []);
    assert.deepEqual(o.gunluk.bul("tampon_doldu")[0]?.alanlar, { kanal: "gozlem", device_id: "aj-1" });
  });

  it("ayar sınırı: dakikada GOZLEM_AYAR_SINIRI'ndan fazlası gecersiz_mesaj; yoklayıcı o kadar başlar", async () => {
    const o = await hazir();
    const ist = await o.giris();
    for (let i = 0; i < GOZLEM_AYAR_SINIRI; i++) {
      ist.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: i % 2 === 0 });
      await bosalt();
      assert.equal(ist.son()?.type, "tamam", `ayar ${i}`);
    }
    const baslayan = o.yoklayici.surecler.length;
    // Sınır bağlantıya değil kanala bağlıdır: yeniden bağlanmak sayacı sıfırlamaz.
    const ist2 = await o.giris();
    ist2.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: true });
    await bosalt();
    assert.equal(ist2.hataKodu, "gecersiz_mesaj");
    assert.equal(o.yoklayici.surecler.length, baslayan);
    assert.equal(o.gunluk.bul("ayar_siniri").length, 1);
    o.zaman.ilerlet(60_000);
    const ist3 = await o.giris();
    ist3.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: true });
    await bosalt();
    assert.equal(ist3.son()?.type, "tamam");
  });

  it("parca, ayar ve sil olayları kanal alanını taşır", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(3, T0 - GUN));
    const ist = await o.giris();
    await o.iste(ist, null, 0);
    ist.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: false });
    await bosalt();
    ist.yolla({ v: 1, type: "sil" });
    await bosalt();
    for (const olay of ["gozlem_parca", "gozlem_ayar", "gozlem_sil"]) {
      assert.equal(o.gunluk.bul(olay)[0]?.alanlar?.kanal, "gozlem", olay);
    }
  });

  it("gözlem verisi servis günlüğüne ve hata metnine girmez; disk hatası ic_hata, ayrıntısız", async () => {
    const o = await hazir();
    await o.gunlugeYaz(kayitlarUret(30, T0 - GUN));
    const tel = new TelefonDefteri();
    await tel.cek(o, await o.giris());
    // Okuma sırasında disk, iletisinde veri taşıyan hatayla düşer.
    const ist = await o.giris();
    const oku = o.disk.oku;
    o.disk.oku = async () => {
      throw new Error(`okunamadi ${GIZLI} C:\\Users\\biri\\kulis`);
    };
    ist.yolla({ v: 1, type: "iste", gunluk_id: tel.gunlukId, sonra_sira: 0 });
    await bosalt();
    o.disk.oku = oku;
    assert.equal(ist.hataKodu, "ic_hata");
    assert.equal(ist.b.kapanis?.kod, 1011);
    const metin = JSON.stringify(o.gunluk.girdiler);
    assert.equal(metin.includes(GIZLI), false);
    assert.equal(metin.includes("YouTube"), false);
    assert.equal(metin.includes("Users"), false);
    const hata = o.gunluk.bul("gozlem_okuma_hatasi")[0];
    assert.deepEqual(hata?.alanlar, { kanal: "gozlem", hata_turu: "Error" });
    assert.ok(o.gunluk.bul("gozlem_parca").length > 0);
  });

  it("servis şemaya uymayan kayıt üretirse atlanır, imleç onu geçer", async () => {
    const kayit = (sira: number, uyg: string): GozlemKaydi =>
      ({ tip: "pc_dilim", sira, bas_ms: 1, bit_ms: 2, uyg, ad: "A", tur: "diger" }) as GozlemKaydi;
    const yuz: GozlemYuzu = {
      ozet: async () => ({ gunluk_id: "0123456789abcdef", son_sira: 3, kaynaklar: [] }),
      oku: async () => ({ gunluk_id: "0123456789abcdef", sonra_sira: 0, kayitlar: [kayit(1, "a"), kayit(2, "x".repeat(300)), kayit(3, "c")], devami: false }),
      ayarla: async () => [],
      sil: async () => [],
    };
    const o = kur({ gozlem: false });
    o.cihazEkle("aj-1", AJ1, IP1, "ajanda");
    // Kanal modülü sahte yüzle, kendi sahte sunucusunda.
    const kanal = gozlemKanaliKur({
      depo: o.depo,
      gozlem: yuz,
      anahtar: o.anahtar,
      rastgele: sahteRastgele(),
      saat: o.zaman.saat,
      zamanlayici: o.zaman.zamanlayici,
      gunluk: o.gunluk,
      elSikismaMs: 10_000,
      uzakIzinli: () => true,
    });
    const sunucu = sahteWs();
    await sunucu.dinle({
      host: SUNUCU_IP,
      port: 1,
      azamiCerceve: { "/sohbet": 1, "/cihaz": 1, "/gozlem": GOZLEM_AZAMI_CERCEVE.YUKARI },
      kimlikOncesiAzamiBayt: 16_384,
      ipBasinaAzamiBaglanti: 8,
      baglanti: (x) => kanal.baglantiAl(x),
    });
    const k = new Ist(sunucu.baglan("/gozlem", IP1));
    k.yolla({ v: 1, type: "hello", device_id: "aj-1", client_nonce: NONCE });
    const ch = k.son() as Msg;
    k.yolla({
      v: 1,
      type: "auth_response",
      signature: imzala(AJ1.private, gozlemKimlikImzaMetni({ rol: "telefon", device_id: "aj-1", client_nonce: NONCE, server_nonce: ch.server_nonce })),
    });
    await bosalt();
    k.yolla({ v: 1, type: "iste", gunluk_id: "0123456789abcdef", sonra_sira: 0 });
    await bosalt();
    const p = k.tur("parca")[0] as Msg;
    assert.deepEqual(p.kayitlar.map((x: GozlemKaydi) => x.sira), [1, 3]);
    assert.equal(p.son_sira, 3);
    // Atlanan kayıt sonradan silinir: hata düzeyinde, sırası ve tutmayan alan adıyla (değer değil) yazılır.
    assert.deepEqual(o.gunluk.bul("gozlem_kayit_atlandi", "hata")[0]?.alanlar, {
      kanal: "gozlem",
      adet: 1,
      neden: "sema",
      siralar: "2",
      yollar: "uyg",
    });
    assert.equal(JSON.stringify(o.gunluk.girdiler).includes("x".repeat(300)), false);
  });
});

// ---------------------------------------------------------------------------------------------
// Sürüm 2 (Z10): site ve arama kayıtları, `siteler` anahtarı; sürüm 1 istemcisi aynen çalışır.
// ---------------------------------------------------------------------------------------------

describe("gözlem kanalı: sürüm 2 ve eski istemci (Z10)", () => {
  const SITE: GunlukKaydi[] = [
    { tip: "pc_dilim", bas_ms: T0 - GUN, bit_ms: T0 - GUN + 60_000, uyg: "chrome.exe", ad: "Google Chrome", tur: "tarayici" },
    { tip: "pc_ziyaret", an_ms: T0 - GUN, son_ms: T0 - GUN + 5_000, alan: "ornek.com", adet: 2 },
    { tip: "pc_arama", an_ms: T0 - GUN + 1_000, motor: "google", sorgu: "{sorgu}" },
    { tip: "pc_hal", bas_ms: T0 - GUN, bit_ms: T0 - GUN + 60_000, hal: "izlendi" },
  ];

  it("sürüm 2 istemcisi yeni kayıtları ve siteler anahtarını alır; çerçeveler v:2", async () => {
    const o = await hazir();
    await o.gunlugeYaz(SITE);
    const ist = await o.giris("aj-1", AJ1, IP1, 2);
    const w = ist.tur("welcome").at(-1) as Msg;
    assert.equal(w.v, 2);
    assert.deepEqual(w.kaynaklar, [{ kaynak: "pc", acik: false, basliklar: true, siteler: false }]);
    const p = await o.iste(ist, null, 0, undefined, 2);
    assert.equal(p.v, 2);
    assert.deepEqual((p.kayitlar as { tip: string }[]).map((k) => k.tip), ["pc_dilim", "pc_ziyaret", "pc_arama", "pc_hal"]);
    assert.equal(p.son_sira, 4);
    ist.yolla({ v: 2, type: "ayar", kaynak: "pc", acik: true, siteler: true });
    await bosalt();
    assert.deepEqual(ist.son(), { v: 2, type: "tamam", islem: "ayar", kaynaklar: [{ kaynak: "pc", acik: true, basliklar: true, siteler: true }] });
    assert.equal(o.gunluk.bul("gozlem_ayar").at(-1)?.alanlar?.["siteler"], true);
  });

  it("sürüm 1 istemcisi: yeni kayıtlar yollanmaz (imleç geçer, hata yazılmaz), siteler alanı görünmez ve korunur", async () => {
    const o = await hazir();
    await o.gunlugeYaz(SITE);
    const ist = await o.giris();
    assert.deepEqual((ist.tur("welcome").at(-1) as Msg).kaynaklar, [{ kaynak: "pc", acik: false, basliklar: true }]);
    const p = await o.iste(ist, null, 0);
    assert.equal(p.v, 1);
    assert.deepEqual((p.kayitlar as { tip: string }[]).map((k) => k.tip), ["pc_dilim", "pc_hal"]);
    assert.equal(p.son_sira, 4);
    assert.equal(p.devami, false);
    assert.deepEqual(o.gunluk.bul("gozlem_kayit_atlandi"), []);
    assert.equal(o.gunluk.bul("gozlem_parca").at(-1)?.alanlar?.["surum_disi"], 2);
    // Sürüm 2'nin açtığı anahtar sürüm 1'in ayarıyla kapanmaz.
    const ist2 = await o.giris("aj-2", AJ2, IP2, 2);
    ist2.yolla({ v: 2, type: "ayar", kaynak: "pc", acik: true, siteler: true });
    await bosalt();
    ist.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: true, basliklar: false });
    await bosalt();
    assert.deepEqual(ist.son(), { v: 1, type: "tamam", islem: "ayar", kaynaklar: [{ kaynak: "pc", acik: true, basliklar: false }] });
    assert.match(o.disk.dosyalar.get("ayar.json") ?? "", /"siteler": true/);
  });

  it("sürüm 1'in onayı taşıyamadığı kaydı teslim almış saymaz; sürüm 2'ye geçen istemci onları baştan çekmeden alır", async () => {
    const o = await hazir();
    await o.gunlugeYaz(SITE); // 1 pc_dilim, 2 pc_ziyaret, 3 pc_arama, 4 pc_hal
    const sonTeslim = (): number | undefined =>
      (JSON.parse(o.disk.dosyalar.get("durum.json") ?? "{}") as { teslim?: { sira: number }[] }).teslim?.at(-1)?.sira;
    // Eski istemci: kendi kayıtlarını alır, imleci 4'e gider; onayı 2'nin önünde durur (7 gün kuralı 2-4'e işlemez).
    const eski = await o.giris();
    const p1 = await o.iste(eski, null, 0);
    assert.deepEqual([(p1.kayitlar as { tip: string }[]).map((k) => k.tip), p1.son_sira], [["pc_dilim", "pc_hal"], 4]);
    const p2 = await o.iste(eski, p1.gunluk_id as string, 4);
    assert.deepEqual([p2.kayitlar, p2.son_sira, p2.devami], [[], 4, false]);
    assert.equal(sonTeslim(), 1);
    // Eski istemcinin sonraki bağlantısı da aynı: geri sarılmaz, onay ilerlemez.
    const eski2 = await o.giris();
    const p3 = await o.iste(eski2, p1.gunluk_id as string, 4);
    assert.deepEqual([p3.kayitlar, p3.son_sira], [[], 4]);
    assert.equal(sonTeslim(), 1);
    // Yükseltilen istemci (sürüm 2) imleci 4 ile gelir: ilk istekte teslim noktasından (1) okunur.
    const yeni = await o.giris("aj-2", AJ2, IP2, 2);
    const q1 = await o.iste(yeni, p1.gunluk_id as string, 4, undefined, 2);
    assert.deepEqual((q1.kayitlar as { sira: number; tip: string }[]).map((k) => [k.sira, k.tip]), [
      [2, "pc_ziyaret"],
      [3, "pc_arama"],
      [4, "pc_hal"],
    ]);
    assert.equal(q1.son_sira, 4);
    assert.equal(sonTeslim(), 1); // geri sarma onay değildir
    // Aynı bağlantının sonraki isteği olağan onaydır: döngü yok.
    const q2 = await o.iste(yeni, p1.gunluk_id as string, 4, undefined, 2);
    assert.deepEqual([q2.kayitlar, q2.son_sira, q2.devami], [[], 4, false]);
    assert.equal(sonTeslim(), 4);
    // Sonraki oturum: imleç teslim noktasında, yeniden yollanan yok.
    const yeni2 = await o.giris("aj-2", AJ2, IP2, 2);
    assert.deepEqual((await o.iste(yeni2, p1.gunluk_id as string, 4, undefined, 2)).kayitlar, []);
  });

  it("geri sarma yalnız ilk istekte: bağlantı ortasında kesilen sürüm 2 istemcisi en çok yarım kalan parçayı yeniden alır", async () => {
    const o = await hazir();
    await o.gunlugeYaz(SITE);
    const a = await o.giris("aj-2", AJ2, IP2, 2);
    const p1 = await o.iste(a, null, 0, 2, 2);
    const p2 = await o.iste(a, p1.gunluk_id as string, p1.son_sira, 2, 2); // 1-2 onaylandı
    assert.deepEqual((p2.kayitlar as { sira: number }[]).map((k) => k.sira), [3, 4]);
    // Telefon p2'yi yazdı ve kesildi (son boş parçayı istemeden): yeni bağlantı 4 ile gelir, 3-4 yeniden gelir.
    const b = await o.giris("aj-2", AJ2, IP2, 2);
    const q = await o.iste(b, p1.gunluk_id as string, 4, undefined, 2);
    assert.deepEqual([(q.kayitlar as { sira: number }[]).map((k) => k.sira), q.son_sira], [[3, 4], 4]);
  });

  it("bağlantının sürümü sabittir: v:1 bağlantısında v:2 çerçeve, v:2'de v:1 çerçeve protokol_uyumsuz", async () => {
    const o = await hazir();
    const a = await o.giris();
    a.yolla({ v: 2, type: "iste", gunluk_id: null, sonra_sira: 0 });
    assert.equal(a.hataKodu, "protokol_uyumsuz");
    assert.equal((a.son() as Msg).v, 1);
    const b = await o.giris("aj-2", AJ2, IP2, 2);
    b.yolla({ v: 1, type: "iste", gunluk_id: null, sonra_sira: 0 });
    assert.equal(b.hataKodu, "protokol_uyumsuz");
    assert.equal((b.son() as Msg).v, 2);
  });

  it("v:1 ayar'ında siteler alanı geçersiz mesajdır (yukarı şema eski sürümde katı)", async () => {
    const o = await hazir();
    const a = await o.giris();
    a.yolla({ v: 1, type: "ayar", kaynak: "pc", acik: true, siteler: true });
    assert.equal(a.hataKodu, "gecersiz_mesaj");
  });
});
