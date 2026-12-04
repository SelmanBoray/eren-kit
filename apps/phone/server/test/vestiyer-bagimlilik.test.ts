import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join, posix } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";

// Turne T2 (TURNE.md §7.4 g, h; `docs/VESTIYER.md` §13): PC zarfı açamaz ve yorumlayamaz. Yapısal karşılığı:
//  1. Vestiyer modülleri (`gateway-vestiyer.ts`, `vestiyer-depo.ts`, `vestiyer-imza.ts`) hiçbir `node:` modülü
//     (kripto dahil) almaz; servisin öteki modüllerinden yalnız sözleşmenin tiplerini ve birbirlerini alır.
//  2. Protokolden aldıkları adlar sabit bir izin listesidir: açık metin çerçevesi (`cerceveCoz`), içerik ve görünüm
//     şemaları, HPKE `info`'su ve takımı listede yoktur; ad alanı aktarması (`import *`) yasaktır.
//  3. Protokol paketinin kaynağı şifre çözemez: kripto kitaplığı ya da şifre çözme ilkeli içermez, yalnız `zod` alır.
//  4. Başvuru kriptosu (`protocol/test/turne`, HPKE açma) servis kaynağına girmez.
//  5. Vestiyer modüllerine yalnız `gateway.ts` ve `ana.ts` ulaşır: asistan araçları, köprü ve konuşma içe aktarma
//     kapanışından ulaşamaz; depo `eren.db`'ye girmez (depo modülünü almaz).
//  6. Günlük çağrıları zarfın alanlarını taşımaz.
const KAYNAK = join(dirname(fileURLToPath(import.meta.url)), "..", "src");
const PROTOKOL = join(KAYNAK, "..", "..", "protocol", "src");
const kaynaklar = (kok: string): Map<string, string> =>
  new Map(
    readdirSync(kok, { recursive: true, encoding: "utf8" })
      .map((y) => y.replaceAll("\\", "/"))
      .filter((y) => y.endsWith(".ts"))
      .sort()
      .map((y) => [y, readFileSync(join(kok, y), "utf8")]),
  );

/** Yorumsuz kod: belgelerde adın geçmesi aktarma ya da kullanım sayılmaz. */
const yorumsuz = (kod: string): string => kod.replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:"'`\\])\/\/.*$/gm, "$1");

const DIZGE = String.raw`(?:"([^"\n]+)"|'([^'\n]+)'|\x60([^\x60$\n]+)\x60)`;

interface Aktarim {
  readonly hedef: string;
  readonly yalnizTip: boolean;
  /** `{ a, type b, c as d }` içindeki özgün adlar; ad alanı ya da çıplak aktarmada `null`. */
  readonly adlar: readonly string[] | null;
}

const aktarimlari = (yol: string, kod: string): Aktarim[] => {
  const liste: Aktarim[] = [];
  const ekle = (ham: string | undefined, yalnizTip: boolean, adlar: readonly string[] | null): void => {
    if (ham === undefined) return;
    let hedef = ham;
    if (hedef.startsWith("./") || hedef.startsWith("../")) {
      hedef = posix.normalize(posix.join(posix.dirname(yol), hedef));
      if (!/\.[cm]?[jt]s$/.test(hedef)) hedef = `${hedef}.ts`;
    }
    liste.push({ hedef, yalnizTip, adlar });
  };
  for (const e of kod.matchAll(new RegExp(String.raw`\b(?:import|export)\s+(type\s+)?([^;]*?)\bfrom\s*${DIZGE}`, "g"))) {
    const govde = (e[2] ?? "").trim();
    const suslu = /^\{([\s\S]*)\}$/.exec(govde);
    const adlar = suslu === null ? null : (suslu[1] ?? "").split(",").map((a) => a.trim().replace(/^type\s+/, "").split(/\s+as\s+/)[0] as string).filter((a) => a !== "");
    ekle(e[3] ?? e[4] ?? e[5], e[1] !== undefined, adlar);
  }
  for (const e of kod.matchAll(new RegExp(String.raw`\b(?:import|require)\s*\(\s*${DIZGE}\s*[,)]`, "g"))) ekle(e[1] ?? e[2] ?? e[3], false, null);
  for (const e of kod.matchAll(new RegExp(String.raw`\bimport\s*${DIZGE}`, "g"))) ekle(e[1] ?? e[2] ?? e[3], false, null);
  return liste;
};

const VESTIYER_MODULLERI = ["gateway-vestiyer.ts", "vestiyer-depo.ts", "vestiyer-imza.ts"];
/** Vestiyer modüllerinin protokolden alabildiği adlar (tip dahil). Yeni ad bilinçli eklenir. */
const PROTOKOL_IZINLI = new Set([
  // Kanal: çerçeve çözücüsü, aşağı şema, kimlik ve bağ metinleri, sınırlar.
  "ESKI_CIHAZ_KAPSAMI",
  "CihazKapsami",
  "semaylaDenetle",
  "VESTIYER_AZAMI_CERCEVE",
  "VESTIYER_SINIRLARI",
  "VESTIYER_GONDEREN_SINIRLARI",
  "VESTIYER_SURUMU",
  "VESTIYER_KANAL_HATALARI",
  "VestiyerAsagi",
  "VestiyerYukari",
  "vestiyerBagImzaMetni",
  "vestiyerKimlikImzaMetni",
  "vestiyerYukariCoz",
  // Zarfın ve kartın DIŞ şeması ve imza metinleri (yalnız doğrulama).
  "TurneKart",
  "TurneZarf",
  "kartImzaMetni",
  "zarfImzaMetni",
  "BAG_ID_DESENI",
  "TURNE_SINIRLARI",
  "P256_SPKI_ONEKI_HEX",
  // Saf kodlama.
  "base64Coz",
  "hexCoz",
  "sha256Hex",
  "utf8Bayt",
]);
/** Açık metni ya da içeriği yorumlayan, ya da şifre çözmeye girdi olan adlar: listede asla olmamalı. */
const PROTOKOL_YASAK = /^(?:cerceveCoz|cerceveKur|cerceveBoyu|turneIcerikCoz|TURNE_ICERIK_SEMALARI|IcerikTabani|icerikYuvaAdi|zarfInfo|TURNE_HPKE|yuvaMetni|kanitMetni|guvenlikKodu\w*|\w*Icerigi|Gorunum\w*|\w*Gorunum\w*|Dizin\w*)$/;
const KRIPTO_ILKELI = /\b(?:createDecipheriv|createCipheriv|createECDH|diffieHellman|ECDH|hkdf|hkdfSync|subtle|privateDecrypt|publicDecrypt|decrypt|createSecretKey)\b/;

/** Korunan dosya → ona içe aktarma kapanışından ulaşabilen dosyaların izinli üst kümesi. */
const KORUNAN: Readonly<Record<string, readonly string[]>> = {
  "vestiyer-depo.ts": ["ana.ts"],
  "gateway-vestiyer.ts": ["gateway.ts", "ana.ts"],
  "vestiyer-imza.ts": ["gateway-vestiyer.ts", "gateway.ts", "ana.ts"],
};

const ihlaller = (servis: ReadonlyMap<string, string>, protokol: ReadonlyMap<string, string>): string[] => {
  const sonuc: string[] = [];
  const dosyalar = [...servis.keys()];
  const kod = new Map(dosyalar.map((y) => [y, yorumsuz(servis.get(y) ?? "")]));
  const aktarim = new Map(dosyalar.map((y) => [y, aktarimlari(y, servis.get(y) ?? "")]));

  // 1, 2, 4.
  for (const y of VESTIYER_MODULLERI) {
    for (const a of aktarim.get(y) ?? []) {
      if (a.hedef === "@eren/protocol") {
        if (a.adlar === null) sonuc.push(`${y}: protokolden ad alanı ya da çıplak aktarma`);
        for (const ad of a.adlar ?? []) if (!PROTOKOL_IZINLI.has(ad) || PROTOKOL_YASAK.test(ad)) sonuc.push(`${y}: protokolden izinsiz ad ${ad}`);
        continue;
      }
      if (a.hedef === "sozlesme.ts" && a.yalnizTip) continue;
      if (VESTIYER_MODULLERI.includes(a.hedef) && a.hedef !== y) continue;
      sonuc.push(`${y} -> ${a.hedef}${a.yalnizTip ? " (tip)" : ""}`);
    }
    const c = kod.get(y) ?? "";
    if (KRIPTO_ILKELI.test(c)) sonuc.push(`${y}: kripto ilkeli`);
    // Aktarmasız yollar da: `process.getBuiltinModule("node:crypto")`, küresel `crypto` (WebCrypto), `globalThis[...]`.
    if (/\b(?:require|createRequire|eval)\s*\(|\bnew\s+Function\b|\bFunction\s*\(|\bimport\s*\(|\bgetBuiltinModule\b|\bprocess\b|\bglobalThis\b|\bcrypto\b/.test(c)) {
      sonuc.push(`${y}: dinamik aktarma ya da küresel modül`);
    }
    if (/protocol\/test|referans/.test(c)) sonuc.push(`${y}: başvuru kriptosu`);
    // 6. Günlük yalnız doğrudan çağrılır (takma ad, köşeli erişim ya da argüman olarak geçirme denetimi atlatırdı) ve
    //    çağrının argümanlarında zarfın alanı ya da gövdesi yok (argümandaki `;` denetimi bitirmez).
    if (/=\s*gunluk\b|\bgunluk\s*\[|\bgunluk\.(?!(?:bilgi|uyari|hata)\()|[(,]\s*gunluk\s*[,)]/.test(c)) sonuc.push(`${y}: günlük dolaylı kullanılıyor`);
    for (const g of c.matchAll(/\bgunluk\.(?:bilgi|uyari|hata)\(([\s\S]*?)\);/g)) {
      if (/\b(?:m\.zarf|s\.mesaj|c\.zarf|zarf\.|metin|ham\b|sifreli|\.enc\b|\.imza\b|kart\b|yuva|bag_imza|signature)/.test(g[1] ?? "")) sonuc.push(`${y}: günlükte zarf alanı: ${(g[1] ?? "").slice(0, 80)}`);
    }
  }

  // 3. Protokol kaynağı: yalnız `zod` ve göreli aktarma; kripto ilkeli yok.
  for (const [y, k] of protokol) {
    for (const a of aktarimlari(y, k)) if (a.hedef !== "zod" && !a.hedef.endsWith(".ts")) sonuc.push(`protocol/${y} -> ${a.hedef}`);
    if (KRIPTO_ILKELI.test(yorumsuz(k))) sonuc.push(`protocol/${y}: kripto ilkeli`);
  }

  // 5. Kapanış: vestiyer modüllerine ulaşabilenler izinli kümenin içinde.
  const kapanis = (bas: string): Set<string> => {
    const gorulen = new Set<string>();
    const yigin = [bas];
    while (yigin.length > 0) {
      const y = yigin.pop() as string;
      for (const a of aktarim.get(y) ?? []) {
        if (!servis.has(a.hedef) || gorulen.has(a.hedef)) continue;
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
    const c = kod.get(y) ?? "";
    if (!["ana.ts", "gateway.ts", ...VESTIYER_MODULLERI].includes(y) && /gateway-vestiyer|vestiyer-depo|vestiyer-imza/.test(c)) sonuc.push(`${y}: vestiyer modül adı geçiyor`);
    if (!["ana.ts", "gateway.ts", "sozlesme.ts", ...VESTIYER_MODULLERI].includes(y) && /\b(?:VestiyerDeposu|VestiyerKanalYuzu|VestiyerDiski|vestiyerDeposuKur|vestiyerKanaliKur|VESTIYER_KLASORU)\b/.test(c)) {
      sonuc.push(`${y}: vestiyer deposunun tipleri`);
    }
    if (!["gateway.ts", "dis-dunya.ts", "sozlesme.ts", ...VESTIYER_MODULLERI].includes(y) && /["'`]\/vestiyer["'`]/.test(c)) sonuc.push(`${y}: "/vestiyer" yolu`);
    if (!VESTIYER_MODULLERI.includes(y) && /["'`][^"'`\n]*[\\/]vestiyer[\\/][^"'`\n]*["'`]|\b(?:join|resolve)\s*\([^)]*["'`]vestiyer["'`]/.test(c)) sonuc.push(`${y}: vestiyer klasörüne yol`);
  }
  return sonuc;
};

const gercekServis = kaynaklar(KAYNAK);
const gercekProtokol = kaynaklar(PROTOKOL);

describe("vestiyer bağımlılık denetimi kendini sınar", () => {
  const ile = (dosya: string, ek: string): Map<string, string> => {
    const m = new Map(gercekServis);
    m.set(dosya, `${m.get(dosya) ?? ""}\n${ek}\n`);
    return m;
  };
  const yakalanir = (servis: Map<string, string>, protokol = gercekProtokol): void => assert.notDeepEqual(ihlaller(servis, protokol), []);

  it("vestiyer modülüne kripto ya da düğüm modülü aktarması yakalanır", () => {
    yakalanir(ile("vestiyer-depo.ts", 'import { createDecipheriv } from "node:crypto";'));
    yakalanir(ile("vestiyer-imza.ts", "import { verify } from 'crypto';"));
    yakalanir(ile("gateway-vestiyer.ts", 'import { readFile } from "node:fs/promises";'));
  });
  it("protokolden açık metin ya da içerik adı, ad alanı aktarması yakalanır", () => {
    yakalanir(ile("vestiyer-depo.ts", 'import { cerceveCoz } from "@eren/protocol";'));
    yakalanir(ile("gateway-vestiyer.ts", 'import { turneIcerikCoz, zarfInfo } from "@eren/protocol";'));
    yakalanir(ile("vestiyer-imza.ts", 'import * as P from "@eren/protocol";'));
  });
  it("başvuru kriptosu, depo modülü ve dinamik aktarma yakalanır", () => {
    yakalanir(ile("vestiyer-depo.ts", 'import { hpkeAc } from "../../protocol/test/turne/referans.ts";'));
    yakalanir(ile("vestiyer-depo.ts", 'import { depoAc } from "./depo.ts";'));
    yakalanir(ile("gateway-vestiyer.ts", "const m = await import(`./${ad}.ts`);"));
  });
  it("konuşma, asistan aracı ya da köprü vestiyere ulaşırsa yakalanır", () => {
    yakalanir(ile("konusma.ts", 'import { vestiyerDeposuKur } from "./vestiyer-depo.ts";'));
    yakalanir(ile("ajanda-araclar.ts", "import type { Servis } from './ana.ts';"));
    yakalanir(ile("kopru.ts", 'import "./gateway.ts";'));
  });
  it("protokole eklenen kripto ilkeli ya da dış paket yakalanır", () => {
    const p1 = new Map(gercekProtokol);
    p1.set("turne.ts", `${p1.get("turne.ts")}\nimport { createDecipheriv } from "node:crypto";\n`);
    yakalanir(gercekServis, p1);
    const p2 = new Map(gercekProtokol);
    p2.set("vestiyer.ts", `${p2.get("vestiyer.ts")}\nconst k = crypto.subtle;\n`);
    yakalanir(gercekServis, p2);
  });
  it("günlüğe zarf alanı yazan çağrı yakalanır", () => {
    yakalanir(ile("gateway-vestiyer.ts", 'gunluk.bilgi("gateway", "x", { s: m.zarf.sifreli });'));
    // Argümandaki `;` eski desende denetimi atlatıyordu.
    yakalanir(ile("gateway-vestiyer.ts", 'gunluk.bilgi("gateway", "a;b", { s: m.zarf.sifreli });'));
  });
  it("günlüğün takma adla, köşeli erişimle ya da argüman olarak kullanılması yakalanır", () => {
    yakalanir(ile("gateway-vestiyer.ts", 'const g2 = gunluk; g2.bilgi("gateway", "x", { s: m.zarf });'));
    yakalanir(ile("vestiyer-depo.ts", 'gunluk["bilgi"](MODUL, "x", { z: s.mesaj });'));
    yakalanir(ile("vestiyer-depo.ts", "yaz(gunluk, s.mesaj);"));
  });
  it("aktarmasız kripto erişimi yakalanır (getBuiltinModule, küresel crypto, globalThis, Function)", () => {
    yakalanir(ile("vestiyer-depo.ts", 'const c = process.getBuiltinModule("node:crypto");'));
    yakalanir(ile("vestiyer-imza.ts", "const k = crypto.getRandomValues(new Uint8Array(8));"));
    yakalanir(ile("gateway-vestiyer.ts", 'const x = globalThis["cry" + "pto"];'));
    yakalanir(ile("gateway-vestiyer.ts", 'const f = Function("return this")();'));
  });
});

describe("vestiyer bağımlılıkları (TURNE.md §7.4 g, h)", () => {
  it("vestiyer modülleri bulunur ve protokol kaynağı okunur", () => {
    for (const m of VESTIYER_MODULLERI) assert.ok(gercekServis.has(m), m);
    assert.ok(gercekProtokol.has("vestiyer.ts") && gercekProtokol.has("turne.ts"));
  });
  it("gerçek ağaçta ihlal yok", () => {
    assert.deepEqual(ihlaller(gercekServis, gercekProtokol), []);
  });
  it("izin listesinde açık metin ya da içerik adı yok", () => {
    assert.deepEqual([...PROTOKOL_IZINLI].filter((a) => PROTOKOL_YASAK.test(a)), []);
  });
});
