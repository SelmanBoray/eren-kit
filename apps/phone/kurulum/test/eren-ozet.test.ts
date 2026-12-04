/**
 * `eren ozet sil` (Ezber Z12): güncel sürümün `ozet-sil.ts`'ine gider. Süreç başlatmaz, diske dokunmaz:
 * çalıştırma, yol yoklaması ve kalıcı ortam sahtedir.
 */
import { test } from "node:test";
import assert from "node:assert/strict";
import { ozetKomutu, ozetSilBetigi } from "../eren.ts";
import type { EslestirBag } from "../eren.ts";
import type { KaliciOrtam, Ortam } from "../ortam.ts";

const ORTAM: Ortam = { LOCALAPPDATA: "C:\\ornek\\Yerel", EREN_KIT_DATA_DIR: "C:\\ornek\\Veri" };
const BETIK = "C:\\ornek\\Veri\\uygulama\\guncel\\server\\src\\ozet-sil.ts";

const sahte = (o: { var?: boolean; kod?: number; kalici?: KaliciOrtam } = {}) => {
  const cagrilar: Array<{ dosya: string; args: string[] }> = [];
  const bag: EslestirBag = {
    varMi: () => o.var ?? true,
    calistir: (dosya, args) => {
      cagrilar.push({ dosya, args: [...args] });
      return o.kod ?? 0;
    },
    kaliciOrtam: () => (o.kalici === undefined ? { EREN_KIT_DATA_DIR: "C:\\ornek\\Veri" } : o.kalici),
  };
  return { bag, cagrilar };
};

const sessiz = <T>(is: () => T): { sonuc: T; hata: string } => {
  const { log, error } = console;
  let hata = "";
  console.log = () => {};
  console.error = (...a: unknown[]) => {
    hata += `${a.join(" ")}\n`;
  };
  try {
    return { sonuc: is(), hata };
  } finally {
    console.log = log;
    console.error = error;
  }
};

test("ozet sil: betik güncel sürümün server\\src\\ozet-sil.ts'i; seçenek aynen gider, kod aynen döner", () => {
  assert.equal(ozetSilBetigi(ORTAM), BETIK);
  for (const [args, kod] of [
    [["sil"], 0],
    [["sil", "--hepsi"], 1],
  ] as const) {
    const s = sahte({ kod });
    const { sonuc } = sessiz(() => ozetKomutu(args, s.bag, ORTAM));
    assert.equal(sonuc, kod);
    assert.deepEqual(s.cagrilar, [{ dosya: process.execPath, args: ["--disable-warning=ExperimentalWarning", BETIK, ...args.slice(1)] }]);
  }
});

test("ozet sil: bilinmeyen alt komut ya da seçenek 2, hiçbir şey çalışmaz", () => {
  for (const args of [[], ["listele"], ["sil", "--zorla"]]) {
    const s = sahte();
    const { sonuc, hata } = sessiz(() => ozetKomutu(args, s.bag, ORTAM));
    assert.equal(sonuc, 2);
    assert.equal(s.cagrilar.length, 0);
    assert.match(hata, /eren ozet sil/);
  }
});

test("ozet sil: kurulu sürüm betiği tanımıyorsa ya da veri kökü kalıcı ortamla çelişiyorsa çalışmaz", () => {
  const eski = sahte({ var: false });
  assert.equal(sessiz(() => ozetKomutu(["sil"], eski.bag, ORTAM)).sonuc, 1);
  assert.equal(eski.cagrilar.length, 0);
  const baska = sahte({ kalici: { EREN_KIT_DATA_DIR: "C:\\ornek\\Baska" } });
  assert.equal(sessiz(() => ozetKomutu(["sil"], baska.bag, ORTAM)).sonuc, 1);
  assert.equal(baska.cagrilar.length, 0);
});
