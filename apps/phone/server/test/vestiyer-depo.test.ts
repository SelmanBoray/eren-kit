/**
 * Vestiyer deposu (Turne T2; `docs/VESTIYER.md` §10): bellekte disk, sahte zaman. Kotalar (alıcı 2 000 / 32 MiB,
 * gönderen 1 000 / 16 MiB), yuva yerine geçme, yeniden yollama, imleç (ileride, yanlış kutu, sayfalama), bozuk ve
 * okunamayan dosya, yeniden başlatma, 30 gün, eşleşme kaldırma ve bağ taşıma. Gerçek disk ve soket:
 * `vestiyer-uctan-uca.test.ts`.
 */
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import { describe, it } from "node:test";
import { VESTIYER_GONDEREN_SINIRLARI, VESTIYER_SINIRLARI } from "@eren/protocol";
import { vestiyerDeposuKur } from "../src/vestiyer-depo.ts";
import { sahteGunluk, sahteRastgele, sahteZaman } from "./sahte.ts";
import type { SahteZaman } from "./sahte.ts";
import { bellekDiski, hamZarf } from "./vestiyer-sahte.ts";

const T0 = Date.UTC(2026, 11, 4, 9, 0, 0);
const id = (): string => randomBytes(16).toString("hex");
const TEL = id();
const TEL2 = id();
const TEL3 = id();
const IPAD = id();
const IPAD2 = id();
let tohum = 1;

function kur(o: { d?: ReturnType<typeof bellekDiski>; eslesmis?: Set<string>; zaman?: SahteZaman } = {}) {
  const zaman = o.zaman ?? sahteZaman(T0);
  const d = o.d ?? bellekDiski();
  const eslesmis = o.eslesmis ?? new Set(["tel", "tel2", "tel3", "ipad", "ipad2"]);
  const gunluk = sahteGunluk();
  const depo = vestiyerDeposuKur({
    disk: d.disk,
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    rastgele: sahteRastgele((tohum += 7)),
    gunluk,
    eslesmisMi: (x) => eslesmis.has(x),
  });
  return { depo, d, zaman, gunluk, eslesmis };
}

async function hazirla(o: Parameters<typeof kur>[0] = {}) {
  const k = kur(o);
  const ipad = await k.depo.baglan("ipad", IPAD);
  await k.depo.baglan("tel", TEL);
  return { ...k, ipad };
}

const zarfDosyalari = (d: ReturnType<typeof bellekDiski>, bag: string): string[] =>
  [...d.dosyalar.keys()].filter((k) => k.startsWith(`k${bag}/z`)).sort();

describe("vestiyer deposu: koy, al, onay", () => {
  it("koy → al (onaysız) → onaylı al: sıra artar, onaylanan dosya silinir, kutu_id sabit", async () => {
    const { depo, d, ipad } = await hazirla();
    assert.deepEqual(ipad.kota, { azami_bayt: VESTIYER_SINIRLARI.BEKLEYEN_BAYT, kullanilan_bayt: 0, azami_zarf: VESTIYER_SINIRLARI.BEKLEYEN_ZARF });
    assert.match(ipad.kutu_id, /^[0-9a-f]{16}$/);
    const z = hamZarf(TEL, IPAD);
    const y = id();
    assert.deepEqual(await depo.koy(TEL, y, z), { ok: true, sira: 1, alici: IPAD, yeni: true });
    assert.equal(depo.sonSira(IPAD), 1);
    const a = await depo.al(IPAD, null, 0, 100);
    assert.equal(a.kutu_id, ipad.kutu_id);
    assert.equal(a.son_sira, 1);
    assert.equal(a.devami, false);
    assert.equal(a.zarflar.length, 1);
    assert.equal(a.zarflar[0]?.sira, 1);
    assert.equal(a.zarflar[0]?.yuva, y);
    assert.deepEqual(a.zarflar[0]?.zarf, z);
    assert.equal(zarfDosyalari(d, IPAD).length, 1, "kutu_id null: hiçbir şey onaylanmaz");
    const b = await depo.al(IPAD, a.kutu_id, a.son_sira, 100);
    assert.deepEqual(b, { kutu_id: ipad.kutu_id, zarflar: [], son_sira: 1, devami: false });
    assert.equal(zarfDosyalari(d, IPAD).length, 0);
  });

  it("aynı (gönderen, yuva) yerine geçer; aynı zarf yeniden yollanınca aynı sıra; aynı zarf_id başka içerikle zarf_gecersiz", async () => {
    const { depo, d } = await hazirla();
    const y = id();
    const z1 = hamZarf(TEL, IPAD);
    assert.equal((await depo.koy(TEL, y, z1)).ok, true);
    assert.deepEqual(await depo.koy(TEL, y, z1), { ok: true, sira: 1, alici: IPAD, yeni: false });
    assert.deepEqual(await depo.koy(TEL, y, { ...hamZarf(TEL, IPAD), zarf_id: z1.zarf_id }), { ok: false, code: "zarf_gecersiz" });
    assert.deepEqual(await depo.koy(TEL, id(), z1), { ok: false, code: "zarf_gecersiz" }, "aynı zarf başka yuvaya");
    const z2 = hamZarf(TEL, IPAD);
    assert.deepEqual(await depo.koy(TEL, y, z2), { ok: true, sira: 2, alici: IPAD, yeni: true });
    // Başka gönderenin aynı yuva kimliği ayrıdır.
    await depo.baglan("tel2", TEL2);
    assert.equal((await depo.koy(TEL2, y, hamZarf(TEL2, IPAD))).ok, true);
    const a = await depo.al(IPAD, null, 0, 100);
    assert.deepEqual(a.zarflar.map((x) => x.sira), [2, 3]);
    assert.deepEqual(a.zarflar[0]?.zarf, z2);
    assert.equal(zarfDosyalari(d, IPAD).length, 2);
  });

  it("gönderen alanı tutmayan, yuvası bozuk ya da şemaya uymayan zarf zarf_gecersiz; eşlemesiz alıcı alici_bilinmiyor", async () => {
    const { depo, eslesmis } = await hazirla();
    assert.deepEqual(await depo.koy(TEL2, id(), hamZarf(TEL, IPAD)), { ok: false, code: "zarf_gecersiz" });
    assert.deepEqual(await depo.koy(TEL, "XYZ", hamZarf(TEL, IPAD)), { ok: false, code: "zarf_gecersiz" });
    assert.deepEqual(await depo.koy(TEL, id(), { ...hamZarf(TEL, IPAD), sifreli: "AAAA" }), { ok: false, code: "zarf_gecersiz" });
    assert.deepEqual(await depo.koy(TEL, id(), hamZarf(TEL, IPAD2)), { ok: false, code: "alici_bilinmiyor" });
    eslesmis.delete("ipad");
    assert.deepEqual(await depo.koy(TEL, id(), hamZarf(TEL, IPAD)), { ok: false, code: "alici_bilinmiyor" });
  });

  it("geri_al yalnız gönderenin teslim edilmemişlerini siler, alıcı ve yuvayla daralır", async () => {
    const { depo } = await hazirla();
    await depo.baglan("ipad2", IPAD2);
    await depo.baglan("tel2", TEL2);
    const y1 = id();
    const y2 = id();
    await depo.koy(TEL, y1, hamZarf(TEL, IPAD));
    await depo.koy(TEL, y2, hamZarf(TEL, IPAD));
    await depo.koy(TEL, y1, hamZarf(TEL, IPAD2));
    await depo.koy(TEL2, y1, hamZarf(TEL2, IPAD));
    assert.equal(await depo.geriAl(TEL, IPAD, y1), 1);
    assert.equal(await depo.geriAl(TEL, IPAD, y1), 0);
    assert.equal(await depo.geriAl(TEL), 2);
    const a = await depo.al(IPAD, null, 0, 100);
    assert.equal(a.zarflar.length, 1, "öbür gönderenin zarfı kalır");
  });
});

describe("vestiyer deposu: kotalar", () => {
  it("adet: gönderen başına 1 000, alıcı başına 2 000; dolu kutuda kendi yuvasını güncellemek serbest", async () => {
    const { depo } = await hazirla();
    await depo.baglan("tel2", TEL2);
    await depo.baglan("tel3", TEL3);
    const ilkYuva = id();
    for (let i = 0; i < VESTIYER_GONDEREN_SINIRLARI.ZARF; i++) assert.equal((await depo.koy(TEL, i === 0 ? ilkYuva : id(), hamZarf(TEL, IPAD))).ok, true);
    assert.deepEqual(await depo.koy(TEL, id(), hamZarf(TEL, IPAD)), { ok: false, code: "kota_asildi" });
    for (let i = 0; i < VESTIYER_SINIRLARI.BEKLEYEN_ZARF - VESTIYER_GONDEREN_SINIRLARI.ZARF; i++) assert.equal((await depo.koy(TEL2, id(), hamZarf(TEL2, IPAD))).ok, true);
    assert.deepEqual(await depo.koy(TEL3, id(), hamZarf(TEL3, IPAD)), { ok: false, code: "kota_asildi" }, "alıcı kutusu dolu");
    assert.equal((await depo.koy(TEL, ilkYuva, hamZarf(TEL, IPAD))).ok, true, "yerine geçen adet artırmaz");
    const h = await depo.baglan("ipad", IPAD);
    assert.ok(h.kota.kullanilan_bayt > 0);
  });

  it("bayt: gönderen başına 16 MiB, alıcı başına 32 MiB (zarfın JSON baytı)", async () => {
    const { depo } = await hazirla();
    await depo.baglan("tel2", TEL2);
    await depo.baglan("tel3", TEL3);
    const ornek = hamZarf(TEL, IPAD, { blok: 256 });
    const bayt = Buffer.byteLength(JSON.stringify(ornek));
    const gonderenAdet = Math.floor(VESTIYER_GONDEREN_SINIRLARI.BAYT / bayt);
    for (let i = 0; i < gonderenAdet; i++) assert.equal((await depo.koy(TEL, id(), hamZarf(TEL, IPAD, { blok: 256 }))).ok, true, `tel ${i}`);
    assert.deepEqual(await depo.koy(TEL, id(), hamZarf(TEL, IPAD, { blok: 256 })), { ok: false, code: "kota_asildi" });
    for (let i = 0; i < gonderenAdet; i++) assert.equal((await depo.koy(TEL2, id(), hamZarf(TEL2, IPAD, { blok: 256 }))).ok, true, `tel2 ${i}`);
    const kalan = Math.floor((VESTIYER_SINIRLARI.BEKLEYEN_BAYT - 2 * gonderenAdet * bayt) / bayt);
    for (let i = 0; i < kalan; i++) assert.equal((await depo.koy(TEL3, id(), hamZarf(TEL3, IPAD, { blok: 256 }))).ok, true);
    assert.deepEqual(await depo.koy(TEL3, id(), hamZarf(TEL3, IPAD, { blok: 256 })), { ok: false, code: "kota_asildi" });
    // Küçük zarf hâlâ sığar mı: yalnız bayt sınırı kadar.
    const h = await depo.baglan("ipad", IPAD);
    assert.ok(h.kota.kullanilan_bayt <= VESTIYER_SINIRLARI.BEKLEYEN_BAYT);
  });
});

describe("vestiyer deposu: imleç", () => {
  it("sayfalama: azami ve 768 KiB; devami varken son_sira son verilen zarftır, hiçbir zarf atlanmaz", async () => {
    const { depo, ipad } = await hazirla();
    const gonderilen: string[] = [];
    for (let i = 0; i < 5; i++) {
      const z = hamZarf(TEL, IPAD, { blok: 256 });
      gonderilen.push(z.zarf_id);
      await depo.koy(TEL, id(), z);
    }
    const bir = await depo.al(IPAD, ipad.kutu_id, 0, 1);
    assert.deepEqual([bir.zarflar.length, bir.son_sira, bir.devami], [1, 1, true]);
    const alinan: string[] = [];
    let imlec = 0;
    for (let tur = 0; tur < 10; tur++) {
      const a = await depo.al(IPAD, ipad.kutu_id, imlec, 100);
      assert.ok(a.zarflar.reduce((t, x) => t + Buffer.byteLength(JSON.stringify(x.zarf)), 0) <= VESTIYER_SINIRLARI.KUTU_BAYT);
      alinan.push(...a.zarflar.map((x) => String(x.zarf.zarf_id)));
      imlec = a.son_sira;
      if (!a.devami && a.zarflar.length === 0) break;
    }
    assert.deepEqual(alinan, gonderilen);
  });

  it("imleç sayacı aşıyor ya da kutu_id başka: hiçbir şey onaylanmaz, baştan verilir", async () => {
    const { depo, d, ipad } = await hazirla();
    for (let i = 0; i < 3; i++) await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    const ileri = await depo.al(IPAD, ipad.kutu_id, 99, 100);
    assert.deepEqual(ileri.zarflar.map((x) => x.sira), [1, 2, 3]);
    const baska = await depo.al(IPAD, "0123456789abcdef", 3, 100);
    assert.deepEqual(baska.zarflar.map((x) => x.sira), [1, 2, 3]);
    assert.equal(zarfDosyalari(d, IPAD).length, 3);
    const kismi = await depo.al(IPAD, ipad.kutu_id, 2, 100);
    assert.deepEqual(kismi.zarflar.map((x) => x.sira), [3]);
    assert.equal(zarfDosyalari(d, IPAD).length, 1);
  });

  it("bozuk zarf dosyası atlanır ve silinir, imleci tıkamaz; okunamayan dosya üç denemeden sonra atlanır", async () => {
    const { depo, d, gunluk, ipad } = await hazirla();
    for (let i = 0; i < 4; i++) await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    const dosyalar = zarfDosyalari(d, IPAD);
    d.dosyalar.set(dosyalar[1] as string, "{bozuk");
    d.okuHatasi.add(dosyalar[2] as string);
    await assert.rejects(depo.al(IPAD, ipad.kutu_id, 0, 100));
    await assert.rejects(depo.al(IPAD, ipad.kutu_id, 0, 100));
    const a = await depo.al(IPAD, ipad.kutu_id, 0, 100);
    assert.deepEqual(a.zarflar.map((x) => x.sira), [1, 4]);
    assert.equal(a.son_sira, 4);
    assert.equal(d.dosyalar.has(dosyalar[1] as string), false);
    assert.ok(gunluk.bul("vestiyer_zarf_atlandi").length > 0);
    assert.equal(JSON.stringify(gunluk.girdiler).includes("bozuk"), false);
  });
});

describe("vestiyer deposu: kalıcılık ve bakım", () => {
  it("yeniden başlatma: kutu ve sıra diskten; bozuk kutu.json yeni kutu_id ile kurulur, zarf kaybolmaz; yarım koy artığı ayıklanır", async () => {
    const ilk = await hazirla();
    const y = id();
    await ilk.depo.koy(TEL, y, hamZarf(TEL, IPAD));
    await ilk.depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    await ilk.depo.kapat();
    const ikinci = kur({ d: ilk.d });
    const h = await ikinci.depo.baglan("ipad", IPAD);
    assert.deepEqual([h.kutu_id, h.son_sira], [ilk.ipad.kutu_id, 2]);
    assert.equal((await ikinci.depo.al(IPAD, null, 0, 100)).zarflar.length, 2);
    // Yarım kalmış yer değiştirme: aynı (gönderen, yuva) için daha yeni sıralı dosya, eskisi silinmemiş.
    const yeni = hamZarf(TEL, IPAD);
    ilk.d.dosyalar.set(`k${IPAD}/z${String(3).padStart(16, "0")}.json`, `${JSON.stringify({ surum: 1, sira: 3, yuva: y, gonderen: TEL, konma_ms: T0, zarf: yeni })}\n`);
    ilk.d.dosyalar.set(`k${IPAD}/kutu.json`, "bozuk");
    const ucuncu = kur({ d: ilk.d });
    const h3 = await ucuncu.depo.baglan("ipad", IPAD);
    assert.notEqual(h3.kutu_id, ilk.ipad.kutu_id, "sayaç okunamadı: yeni kutu kimliği (istemci imleci sıfırlar)");
    assert.equal(h3.son_sira, 3);
    const a = await ucuncu.depo.al(IPAD, ilk.ipad.kutu_id, 2, 100);
    assert.deepEqual(a.zarflar.map((x) => x.sira), [2, 3], "eski kutu_id ile onay yok; artık ayıklandı");
    assert.deepEqual(a.zarflar[1]?.zarf, yeni);
  });

  it("30 gün: teslim edilmeyen zarf bakımda silinir", async () => {
    const zaman = sahteZaman(T0);
    const { depo, d } = await hazirla({ zaman });
    await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    zaman.ilerlet(VESTIYER_SINIRLARI.SAKLAMA_MS - 1000);
    await depo.bakim();
    assert.equal(zarfDosyalari(d, IPAD).length, 1);
    zaman.ilerlet(1000);
    await depo.bakim();
    assert.equal(zarfDosyalari(d, IPAD).length, 0);
    assert.equal((await depo.baglan("ipad", IPAD)).kota.kullanilan_bayt, 0);
  });

  it("eşleşme kaldırılınca (eslestir --kaldir) eşleme ve kutu silinir", async () => {
    const { depo, d, eslesmis } = await hazirla();
    await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    eslesmis.delete("ipad");
    depo.eslesmeYokla();
    await depo.geriAl(TEL);
    assert.equal(depo.eslemeGecerliMi("ipad", IPAD), false);
    assert.deepEqual([...d.dosyalar.keys()].filter((k) => k.includes(IPAD)), []);
    assert.equal(d.dosyalar.get("eslesme.json")?.includes(IPAD), false);
    assert.deepEqual(await depo.koy(TEL, id(), hamZarf(TEL, IPAD)), { ok: false, code: "alici_bilinmiyor" });
    // Servis kapalıyken kaldırılan: açılıştaki bakım siler.
    const k2 = kur({ d, eslesmis: new Set(["ipad"]) });
    await k2.depo.baslat();
    await k2.depo.kapat();
    assert.equal(d.dosyalar.get("eslesme.json")?.includes(TEL), false);
  });

  it("bağ başka cihaza taşınır (kutu kalır); cihaz yeni bağla gelirse eski bağın kutusu silinir", async () => {
    const { depo, d } = await hazirla();
    await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    await depo.baglan("ipad2", IPAD);
    assert.equal(depo.eslemeGecerliMi("ipad", IPAD), false);
    assert.equal(depo.eslemeGecerliMi("ipad2", IPAD), true);
    assert.equal((await depo.al(IPAD, null, 0, 100)).zarflar.length, 1);
    await depo.baglan("ipad2", IPAD2);
    assert.equal(depo.eslemeGecerliMi("ipad2", IPAD), false);
    assert.deepEqual([...d.dosyalar.keys()].filter((k) => k.includes(IPAD)), []);
  });

  it("bozuk eslesme.json: eşleme boş sayılır, dolu kutu silinmez (süreyle boşalır), boş sahipsiz kutu bakımda gider", async () => {
    const { depo, d } = await hazirla();
    await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    await depo.kapat();
    d.dosyalar.set("eslesme.json", "{");
    const k2 = kur({ d });
    await k2.depo.bakim();
    assert.equal(zarfDosyalari(d, IPAD).length, 1);
    assert.equal([...d.dosyalar.keys()].some((k) => k.startsWith(`k${TEL}/`)), false, "boş sahipsiz kutu silindi");
    assert.ok(k2.gunluk.bul("vestiyer_eslesme_bozuk").length > 0);
  });
});
