import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join, posix } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";

// Ezber Z11 (EZBER.md §5.3 değişmez 3 ve 4; `docs/OZET.md` "Mahremiyet"): telefonun yolladığı özet yalnız özet
// deposunda durur. Yapısal karşılığı: özet deposuna (`ozet-depo.ts`), özet kanalına (`gateway-ozet.ts`) ve
// onları bağlayan iki dosyaya (`ana.ts`, `gateway.ts`) içe aktarma kapanışından ulaşabilen dosya kümesi sabittir;
// özet modülleri servisin öteki modüllerinden yalnız tip alır; adı dizgeyle kurulan aktarma ve özet klasörüne
// doğrudan dosya yolu yalnız izinli yerlerdedir. Z12 tek bir okuyucuyu (okuma işi) bilerek açacak; o gün bu test o
// tek dosyayı izinli kümelere ekler.
const KAYNAK = join(dirname(fileURLToPath(import.meta.url)), "..", "src");
const gercekKaynaklar = (): Map<string, string> =>
  new Map(
    readdirSync(KAYNAK, { recursive: true, encoding: "utf8" })
      .map((y) => y.replaceAll("\\", "/"))
      .filter((y) => y.endsWith(".ts"))
      .sort()
      .map((y) => [y, readFileSync(join(KAYNAK, y), "utf8")]),
  );

/** Yorumsuz kod: belgelerde modül adının geçmesi aktarma sayılmaz. */
const yorumsuz = (kod: string): string => kod.replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:"'`\\])\/\/.*$/gm, "$1");

interface Aktarim {
  readonly hedef: string;
  readonly yalnizTip: boolean;
}

// Z12: okuma işi (tek okuyucu) bilerek eklendi; o da yalnız protokolü ve sözleşmenin tiplerini alır.
const OZET_MODULLERI = ["gateway-ozet.ts", "ozet-depo.ts", "ozet-okuma.ts"];
/** Z12: `eren ozet sil`'in betiği: depoyu ve diski kurar (silen, okumaz); `ana` gibi bağlayıcıdır, kimse onu almaz. */
const OZET_BAGLAYICILARI = ["ana.ts", "gateway.ts", "ozet-sil.ts"];
const kulisMi = (yol: string): boolean => /(?:^|\/)kulis(?:-[a-z]+)?\.ts$/.test(yol);

/**
 * Korunan dosya → ona içe aktarma kapanışından (tip aktarması dahil: sonradan gerçeğe dönebilir) ulaşabilen
 * dosyaların izinli üst kümesi. Kök listesi yoktur: yeni bir asistan, araç ya da konuşma modülü de sayılır.
 * `dis-dunya.ts` özet diskini (`ozetDiskiKur`) kurabildiği için korunur; `eslestir.ts` eşleştirme komutudur.
 */
const KORUNAN: Readonly<Record<string, readonly string[]>> = {
  "ozet-depo.ts": ["ana.ts", "ozet-sil.ts"],
  "gateway-ozet.ts": ["gateway.ts", "ana.ts"],
  "gateway.ts": ["ana.ts"],
  "ana.ts": [],
  "dis-dunya.ts": ["ana.ts", "eslestir.ts", "ozet-sil.ts"],
  // Z12: okuma işini yalnız `ana` kurar; araç sunucusu ve silme betiği hiçbir yerden içe aktarılmaz.
  "ozet-okuma.ts": ["ana.ts"],
  "ozet-okuma-araci.ts": [],
  "ozet-sil.ts": [],
};
/** Adı dizgeyle kurulan aktarma (`import(ifade)`, `require`, `createRequire`, `eval`, `new Function`): dosya başına izinli sayı. */
const BELIRSIZ_IZINLI: Readonly<Record<string, number>> = {
  // `kurulum\harness\tur.ts`'i kurulum dizininden yükler (src dışı).
  "eslestir.ts": 1,
};
/** `"/ozet"` dizgesinin (WebSocket yolu) geçebildiği dosyalar. */
const OZET_YOLU_IZINLI = new Set(["gateway.ts", "dis-dunya.ts", "sozlesme.ts", ...OZET_MODULLERI]);

const DIZGE = String.raw`(?:"([^"\n]+)"|'([^'\n]+)'|\x60([^\x60$\n]+)\x60)`;

const aktarimlari = (yol: string, kod: string): Aktarim[] => {
  const liste: Aktarim[] = [];
  const ekle = (ham: string | undefined, yalnizTip: boolean): void => {
    if (ham === undefined) return;
    let hedef = ham;
    if (hedef.startsWith("./") || hedef.startsWith("../")) {
      hedef = posix.normalize(posix.join(posix.dirname(yol), hedef));
      if (!/\.[cm]?[jt]s$/.test(hedef)) hedef = `${hedef}.ts`;
    }
    liste.push({ hedef, yalnizTip });
  };
  for (const e of kod.matchAll(new RegExp(String.raw`\b(?:import|export)\s+(type\s+)?[^;]*?\bfrom\s*${DIZGE}`, "g"))) ekle(e[2] ?? e[3] ?? e[4], e[1] !== undefined);
  for (const e of kod.matchAll(new RegExp(String.raw`\b(?:import|require)\s*\(\s*${DIZGE}\s*[,)]`, "g"))) ekle(e[1] ?? e[2] ?? e[3], false);
  for (const e of kod.matchAll(new RegExp(String.raw`\bimport\s*${DIZGE}`, "g"))) ekle(e[1] ?? e[2] ?? e[3], false);
  return liste;
};

/** Değişmez 4'ün yapısal denetimi; ihlal metinleri (boşsa temiz). */
const ihlaller = (kaynaklar: ReadonlyMap<string, string>): string[] => {
  const dosyalar = [...kaynaklar.keys()];
  const kod = new Map(dosyalar.map((y) => [y, yorumsuz(kaynaklar.get(y) ?? "")]));
  // Aktarmalar yorumlu metinden de okunur (yorumdaki aktarma da sayılır: temkinli).
  const aktarim = new Map(dosyalar.map((y) => [y, aktarimlari(y, kaynaklar.get(y) ?? "")]));
  const sonuc: string[] = [];

  // 1. Kapanış: korunan dosyaya ulaşabilenler izinli kümenin içinde.
  const kapanis = (bas: string): Set<string> => {
    const gorulen = new Set<string>();
    const yigin = [bas];
    while (yigin.length > 0) {
      const y = yigin.pop() as string;
      for (const a of aktarim.get(y) ?? []) {
        if (!kaynaklar.has(a.hedef) || gorulen.has(a.hedef)) continue;
        gorulen.add(a.hedef);
        yigin.push(a.hedef);
      }
    }
    return gorulen;
  };
  for (const y of dosyalar) {
    const k = kapanis(y);
    for (const [korunan, izinli] of Object.entries(KORUNAN)) {
      if (y !== korunan && k.has(korunan) && !izinli.includes(y)) sonuc.push(`${y} ->* ${korunan}`);
    }
  }

  // 2. Özet modülleri yalnız protokolü ve sözleşmenin tiplerini alır (depo, eren.db, asistan yok).
  for (const y of OZET_MODULLERI) {
    for (const a of aktarim.get(y) ?? []) {
      if (a.hedef === "@eren/protocol" || (a.hedef === "sozlesme.ts" && a.yalnizTip)) continue;
      sonuc.push(`${y} -> ${a.hedef}${a.yalnizTip ? " (tip)" : ""}`);
    }
  }

  for (const y of dosyalar) {
    const c = kod.get(y) ?? "";
    // 3. Modül adı dizgede (dinamik aktarma için kurulmasın).
    if (![...OZET_BAGLAYICILARI, ...OZET_MODULLERI].includes(y) && /ozet-depo|gateway-ozet/.test(c)) sonuc.push(`${y}: özet modül adı geçiyor`);
    // 4. Adı dizgeyle kurulan aktarma yalnız izinli sayıda.
    const belirsiz =
      [...c.matchAll(/\b(?:import|require)\s*\(/g)].length -
      [...c.matchAll(new RegExp(String.raw`\b(?:import|require)\s*\(\s*${DIZGE}\s*[,)]`, "g"))].length +
      [...c.matchAll(/\bcreateRequire\b|\beval\s*\(|\bnew\s+Function\b/g)].length;
    if (belirsiz > (BELIRSIZ_IZINLI[y] ?? 0)) sonuc.push(`${y}: adı dizgeyle kurulan aktarma (${belirsiz})`);
    // 5. Özet klasörüne doğrudan yol: yalnız özet modülleri (ve kökü kuran `ana.ts`, sabitle).
    if (!OZET_MODULLERI.includes(y)) {
      if (/\b(?:join|resolve|normalize)\s*\([^)]*["'`]ozet["'`]/.test(c) || /["'`][^"'`\n]*[\\/]ozet[\\/][^"'`\n]*["'`]/.test(c)) sonuc.push(`${y}: özet klasörüne yol`);
      if (!OZET_YOLU_IZINLI.has(y) && /["'`]\/ozet["'`]/.test(c)) sonuc.push(`${y}: "/ozet" yolu`);
    }
  }
  return sonuc;
};

/** Gerçek ağaçtan küçük bir örnek ve üstüne eklenen kötü dosya. */
const ornek = (ek: Record<string, string>): Map<string, string> => {
  const m = new Map<string, string>([
    ["ana.ts", 'import { ozetDeposuKur } from "./ozet-depo.ts";\nimport { gatewayKur } from "./gateway.ts";\n'],
    ["gateway.ts", 'import { ozetKanaliKur } from "./gateway-ozet.ts";\n'],
    ["gateway-ozet.ts", 'import type { OzetKanalYuzu } from "./sozlesme.ts";\n'],
    ["ozet-depo.ts", 'import type { OzetDiski } from "./sozlesme.ts";\n'],
    ["dis-dunya.ts", 'import { readFile } from "node:fs/promises";\n'],
    ["sozlesme.ts", "export interface X {}\n"],
    ["konusma.ts", 'import { depoAc } from "./depo.ts";\n'],
    ["depo.ts", "export const depoAc = () => null;\n"],
  ]);
  for (const [k, v] of Object.entries(ek)) m.set(k, (m.get(k) ?? "") + v);
  return m;
};

describe("özet bağımlılık denetimi kendini sınar (yenilebilir yollar)", () => {
  it("temiz örnek ihlalsiz", () => assert.deepEqual(ihlaller(ornek({})), []));
  it("izinli bir modülden yeniden dışa aktarma (ana.ts) ve onu alan yeni asistan modülü yakalanır", () => {
    const k = ornek({ "ana.ts": 'export * from "./ozet-depo.ts";\n', "eren-arac.ts": "import { ozetDeposuKur } from './ana.ts';\n" });
    assert.notDeepEqual(ihlaller(k), []);
  });
  it("adı dizgeyle kurulan dinamik aktarma yakalanır", () => {
    const k = ornek({ "konusma.ts": 'const ad = ["ozet", "depo"].join("-");\nawait import(`./${ad}.ts`);\n' });
    assert.notDeepEqual(ihlaller(k), []);
  });
  it("createRequire ile aktarma yakalanır", () => {
    const k = ornek({ "konusma.ts": 'import { createRequire } from "node:module";\nconst r = createRequire(import.meta.url);\nr(yol);\n' });
    assert.notDeepEqual(ihlaller(k), []);
  });
  it("özet klasörüne doğrudan dosya yolu yakalanır", () => {
    const k = ornek({ "konusma.ts": 'readFileSync(join(kok, "ozet", alan, "gelen", `${gun}.json`));\n' });
    assert.notDeepEqual(ihlaller(k), []);
  });
  it("tek tırnaklı aktarmayla depo kapanışına giren bağlayıcı yakalanır", () => {
    const k = ornek({ "depo.ts": "import { gatewayKur } from './gateway.ts';\n" });
    assert.notDeepEqual(ihlaller(k), []);
  });
});

describe("özet bağımlılıkları (EZBER.md §5.3)", () => {
  const kaynaklar = gercekKaynaklar();
  const dosyalar = [...kaynaklar.keys()];
  const oku = (y: string): string => kaynaklar.get(y) ?? "";

  it("özet modülleri bulunur", () => {
    for (const m of OZET_MODULLERI) assert.ok(dosyalar.includes(m), m);
  });

  it("değişmez 4: gerçek ağaçta ihlal yok", () => {
    assert.deepEqual(ihlaller(kaynaklar), []);
  });

  it("denetim gerçek ağaçta da işler: konuşma modülüne eklenen tek aktarma yakalanır", () => {
    for (const ek of ['import "./dis-dunya.ts";', "const m = await import('./gateway.ts');", "import type { Servis } from './ana.ts';"]) {
      const k = new Map(kaynaklar);
      k.set("konusma.ts", `${oku("konusma.ts")}\n${ek}\n`);
      assert.notDeepEqual(ihlaller(k), [], ek);
    }
  });

  it("değişmez 4: özet deposunun tipleri yalnız sözleşmede ve onu bağlayan dosyalarda geçer", () => {
    const izinli = new Set(["sozlesme.ts", "dis-dunya.ts", ...OZET_BAGLAYICILARI, ...OZET_MODULLERI]);
    const sonuc = dosyalar.filter((y) => !izinli.has(y) && /\b(?:OzetDeposu|OzetKanalYuzu|OzetDiski|ozetDeposuKur|ozetDiskiKur|ozetKanaliKur|OZET_KLASORU)\b/.test(oku(y)));
    assert.deepEqual(sonuc, []);
  });

  it("değişmez 3: Kulis modülleri özete dokunmaz (özeti PC değil telefon kurar)", () => {
    const sonuc: string[] = [];
    for (const yol of dosyalar.filter(kulisMi)) {
      if (/ozet-depo|gateway-ozet|\/ozet\b|\bOzet[A-Z]\w*|\bOZET_|ozetDeposu|ozetKanali/.test(oku(yol))) sonuc.push(yol);
    }
    assert.deepEqual(sonuc, []);
  });

  /**
   * Araç sunucusunun kaynağı yalnız `node:readline`'ı alır; içe aktarmasız yollar da (yan etki aktarması, Node'un
   * `process.getBuiltinModule`/`binding`'i, `globalThis` üstünden erişim, `eval`/`Function`) yasaktır.
   */
  const aracKaynagiTemiz = (k: string): boolean => {
    const aktarmalar = [...k.matchAll(/\bfrom\s+["']([^"']+)["']|\bimport\s*["'`]([^"'`]+)|\bimport\s*\(|\brequire\s*\(/g)].map((m) => m[1] ?? m[2] ?? m[0]);
    if (aktarmalar.length !== 1 || aktarmalar[0] !== "node:readline") return false;
    const govde = k.replace(/process\.(?:stdin|stdout|exit)\b/g, "");
    return !/\b(?:fs|child_process|net|http|https|fetch|process|globalThis|global|eval|Function|Reflect|WebAssembly|Deno|Bun)\b/.test(govde);
  };

  it("Z12: okuma aracının sunucusu yalnız `node:readline`'ı içe aktarır (dosya, ağ, süreç, servis modülü yok)", () => {
    assert.equal(aracKaynagiTemiz(yorumsuz(oku("ozet-okuma-araci.ts"))), true);
  });

  it("Z12: araç sunucusu denetimi boşuna geçmez: içe aktarmasız kaçış yolları yakalanır", () => {
    const temel = 'import { createInterface } from "node:readline";\nprocess.stdout.write("x");\n';
    assert.equal(aracKaynagiTemiz(temel), true);
    for (const kacis of [
      'import "node:fs";',
      "const f = process.getBuiltinModule(`node:${'f' + 's'}`);",
      "process.binding('spawn_sync');",
      "globalThis['pro' + 'cess'];",
      "eval('1');",
      "new Function('return 1')();",
      "await import('node:net');",
      "const m = require('node:child_process');",
    ]) assert.equal(aracKaynagiTemiz(temel + kacis), false, kacis);
  });

  it("değişmez 3: `/gozlem` kanal modülü ve protokolü özeti bilmez", () => {
    assert.equal(/ozet-depo|OzetKanalYuzu|ozetYaz/.test(oku("gateway-gozlem.ts")), false);
    const gozlemProtokol = readFileSync(join(KAYNAK, "..", "..", "protocol", "src", "gozlem.ts"), "utf8");
    assert.equal(/from "\.\/ozet\.ts"/.test(gozlemProtokol), false);
  });
});


