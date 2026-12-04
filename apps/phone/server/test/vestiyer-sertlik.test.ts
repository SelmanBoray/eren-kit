/**
 * Vestiyer deposunun sertleştirme sınamaları (Turne T2 bağımsız inceleme): her biri incelemede gösterilen bir kusurun
 * gerilemesidir.
 *
 * - Bağ kimliğini yenileyen cihaz, gönderen alt kotasını (1 000 zarf) yeni bağla bir daha kullanıp alıcının kutusunu
 *   tek başına dolduramaz: eski bağın bıraktığı teslim edilmemiş zarflar yenilemede silinir.
 * - Okunamayan (kilitli) tek bir zarf dosyası, okunamayan bir `kutu.json` ya da silinemeyen bir `silinecek-` dizini
 *   bütün vestiyeri durdurmaz: yalnız o dosya ya da o kutu bekler; okunamayan dosyanın sırası yeniden kullanılmaz.
 */
import assert from "node:assert/strict";
import { randomBytes } from "node:crypto";
import { describe, it } from "node:test";
import { VESTIYER_GONDEREN_SINIRLARI, VESTIYER_SINIRLARI } from "@eren/protocol";
import { vestiyerDeposuKur } from "../src/vestiyer-depo.ts";
import { sahteGunluk, sahteRastgele, sahteZaman } from "./sahte.ts";
import { bellekDiski, hamZarf } from "./vestiyer-sahte.ts";
import type { VestiyerDiski } from "../src/sozlesme.ts";

const T0 = Date.UTC(2026, 11, 4, 9, 0, 0);
const id = (): string => randomBytes(16).toString("hex");
const z = (n: number): string => `z${String(n).padStart(16, "0")}.json`;

function kur(d = bellekDiski(), disk: VestiyerDiski = d.disk) {
  const zaman = sahteZaman(T0);
  const gunluk = sahteGunluk();
  const depo = vestiyerDeposuKur({
    disk,
    saat: zaman.saat,
    zamanlayici: zaman.zamanlayici,
    rastgele: sahteRastgele(11),
    gunluk,
    eslesmisMi: () => true,
  });
  return { depo, d, gunluk };
}

describe("vestiyer sertlik: gönderen alt kotası", () => {
  it("bağını yenileyen cihaz eski bağın zarflarını kutuda bırakıp alt kotayı ikinci kez kullanamaz", async () => {
    const IPAD = id();
    const ESKI = id();
    const YENI = id();
    const TEL3 = id();
    const { depo } = kur();
    await depo.baglan("ipad", IPAD);
    await depo.baglan("tel", ESKI);
    for (let i = 0; i < VESTIYER_GONDEREN_SINIRLARI.ZARF; i++) assert.equal((await depo.koy(ESKI, id(), hamZarf(ESKI, IPAD))).ok, true);
    assert.deepEqual(await depo.koy(ESKI, id(), hamZarf(ESKI, IPAD)), { ok: false, code: "kota_asildi" });
    // Aynı cihaz yeni bir bağ kartıyla gelir (kimlik yenileme): eski bağın kutusu ve bıraktıkları gider.
    await depo.baglan("tel", YENI);
    for (let i = 0; i < VESTIYER_GONDEREN_SINIRLARI.ZARF; i++) assert.equal((await depo.koy(YENI, id(), hamZarf(YENI, IPAD))).ok, true);
    const r = await depo.koy(TEL3, id(), hamZarf(TEL3, IPAD));
    assert.equal(r.ok, true, "öteki göndericinin payı kalmalı (tek cihaz kutuyu dolduramaz)");
    const kutu = await depo.baglan("ipad", IPAD);
    assert.ok(kutu.kota.kullanilan_bayt > 0);
    assert.equal(VESTIYER_SINIRLARI.BEKLEYEN_ZARF, 2 * VESTIYER_GONDEREN_SINIRLARI.ZARF);
  });
});

describe("vestiyer sertlik: tek bozuk dosya bütün depoyu durdurmaz", () => {
  it("yüklemede kilitli zarf dosyası: öteki kutular ve o kutu çalışır, kilitli dosyanın sırası yeniden verilmez", async () => {
    const IPAD = id();
    const TEL = id();
    const d = bellekDiski();
    const ilk = kur(d);
    await ilk.depo.baglan("ipad", IPAD);
    await ilk.depo.baglan("tel", TEL);
    assert.equal((await ilk.depo.koy(TEL, id(), hamZarf(TEL, IPAD))).ok, true);
    assert.equal((await ilk.depo.koy(TEL, id(), hamZarf(TEL, IPAD))).ok, true);
    await ilk.depo.kapat();
    const kilitli = `k${IPAD}/${z(2)}`;
    const icerik = d.dosyalar.get(kilitli);
    // kutu.json da kaybolsa sayaç kilitli dosyanın sırasını geçmeli (üzerine yazılmaz).
    d.dosyalar.delete(`k${IPAD}/kutu.json`);
    d.okuHatasi.add(kilitli);
    const { depo, gunluk } = kur(d);
    await depo.baglan("tel", TEL);
    await depo.baglan("ipad", IPAD);
    const k = await depo.koy(TEL, id(), hamZarf(TEL, IPAD));
    assert.equal(k.ok && k.sira, 3);
    assert.equal(d.dosyalar.get(kilitli), icerik, "kilitli dosya silinmez ve üzerine yazılmaz");
    const a = await depo.al(IPAD, null, 0, 100);
    assert.deepEqual(a.zarflar.map((x) => x.sira), [1, 3]);
    assert.ok(gunluk.girdiler.some((g) => JSON.stringify(g).includes("vestiyer_okuma_hatasi")));
  });

  it("yüklemede okunamayan kutu.json yalnız o kutuyu bekletir; o kutunun dosyalarına yazılmaz", async () => {
    const IPAD = id();
    const TEL = id();
    const d = bellekDiski();
    const ilk = kur(d);
    await ilk.depo.baglan("ipad", IPAD);
    await ilk.depo.baglan("tel", TEL);
    assert.equal((await ilk.depo.koy(IPAD, id(), hamZarf(IPAD, TEL))).ok, true);
    assert.equal((await ilk.depo.koy(TEL, id(), hamZarf(TEL, IPAD))).ok, true);
    await ilk.depo.kapat();
    const once = new Map([...d.dosyalar].filter(([k]) => k.startsWith(`k${IPAD}/`)));
    d.okuHatasi.add(`k${IPAD}/kutu.json`);
    const { depo } = kur(d);
    const tel = await depo.baglan("tel", TEL);
    assert.equal(tel.son_sira, 1);
    assert.equal((await depo.al(TEL, tel.kutu_id, 0, 100)).zarflar.length, 1);
    await assert.rejects(depo.koy(TEL, id(), hamZarf(TEL, IPAD)));
    assert.deepEqual(new Map([...d.dosyalar].filter(([k]) => k.startsWith(`k${IPAD}/`))), once, "yüklenemeyen kutuya yazılmaz");
    // Kilit kalkınca kutu yeniden yüklenir; hiçbir zarf kaybolmaz.
    d.okuHatasi.delete(`k${IPAD}/kutu.json`);
    const ipad = await depo.baglan("ipad", IPAD);
    assert.equal(ipad.son_sira, 1);
    assert.equal((await depo.al(IPAD, ipad.kutu_id, 0, 100)).zarflar.length, 1);
  });

  it("silinemeyen silinecek- dizini yüklemeyi durdurmaz", async () => {
    const d = bellekDiski();
    d.dosyalar.set(`silinecek-k${id()}/${z(1)}`, "{}");
    const disk: VestiyerDiski = {
      ...d.disk,
      dizinSil: async (y) => {
        if ((y[0] ?? "").startsWith("silinecek-")) throw Object.assign(new Error("EBUSY"), { name: "KilitHatasi" });
        return d.disk.dizinSil(y);
      },
    };
    const { depo } = kur(d, disk);
    const TEL = id();
    const h = await depo.baglan("tel", TEL);
    assert.equal(h.son_sira, 0);
  });

  it("bağ yenilemede eski kutu silinemezse bağlantı yine kurulur", async () => {
    const d = bellekDiski();
    const disk: VestiyerDiski = {
      ...d.disk,
      tasi: async () => {
        throw Object.assign(new Error("EBUSY"), { name: "KilitHatasi" });
      },
    };
    const { depo } = kur(d, disk);
    const ESKI = id();
    const YENI = id();
    await depo.baglan("tel", ESKI);
    const h = await depo.baglan("tel", YENI);
    assert.equal(h.son_sira, 0);
    assert.equal(depo.eslemeGecerliMi("tel", YENI), true);
  });
});
