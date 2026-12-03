import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";

// Ezber Z11 (EZBER.md §5.3 değişmez 3 ve 4; `docs/OZET.md` "Mahremiyet"): telefonun yolladığı özet yalnız özet
// deposunda durur. Yapısal karşılığı: özet deposunu (`ozet-depo.ts`) yalnız `ana.ts`, özet kanalını
// (`gateway-ozet.ts`) yalnız `gateway.ts` içe aktarır; ikisi de servisin öteki modüllerinden yalnız tip alır;
// konuşma, asistan araçları, köprü, işler ve Kulis modüllerinin içe aktarma kapanışında ikisi de yoktur. Z12 tek
// bir okuyucuyu (okuma işi) bilerek açacak; o gün bu test o tek dosyayı izinli listeye ekler.
const KAYNAK = join(dirname(fileURLToPath(import.meta.url)), "..", "src");
const dosyalar = readdirSync(KAYNAK, { recursive: true, encoding: "utf8" })
  .map((y) => y.replaceAll("\\", "/"))
  .filter((y) => y.endsWith(".ts"))
  .sort();
const oku = (yol: string): string => readFileSync(join(KAYNAK, yol), "utf8");
/** Yorumsuz kod: belgelerde modül adının geçmesi aktarma sayılmaz. */
const kodu = (yol: string): string => oku(yol).replace(/\/\*[\s\S]*?\*\//g, "").replace(/(^|[^:"'`])\/\/.*$/gm, "$1");

interface Aktarim {
  readonly hedef: string;
  readonly yalnizTip: boolean;
}

const aktarimlar = (yol: string): Aktarim[] => {
  const kod = oku(yol);
  const liste: Aktarim[] = [];
  for (const e of kod.matchAll(/\b(import|export)\s+(type\s+)?[^;]*?\bfrom\s*"([^"\n]+)"/g)) {
    liste.push({ hedef: e[3] as string, yalnizTip: e[2] !== undefined });
  }
  for (const e of kod.matchAll(/\bimport\s*\(\s*"([^"\n]+)"/g)) liste.push({ hedef: e[1] as string, yalnizTip: false });
  for (const e of kod.matchAll(/\bimport\s*"([^"\n]+)"/g)) liste.push({ hedef: e[1] as string, yalnizTip: false });
  return liste;
};

const OZET_MODULLERI = ["gateway-ozet.ts", "ozet-depo.ts"];
const kulisMi = (yol: string): boolean => /(?:^|\/)kulis(?:-[a-z]+)?\.ts$/.test(yol);

describe("özet bağımlılıkları (EZBER.md §5.3)", () => {
  it("özet modülleri bulunur", () => {
    for (const m of OZET_MODULLERI) assert.ok(dosyalar.includes(m), m);
  });

  it("değişmez 4: özet deposunu yalnız ana.ts, özet kanalını yalnız gateway.ts içe aktarır", () => {
    const ihlaller: string[] = [];
    for (const yol of dosyalar) {
      for (const a of aktarimlar(yol)) {
        if (a.hedef.endsWith("ozet-depo.ts") && yol !== "ana.ts") ihlaller.push(`${yol} -> ${a.hedef}`);
        if (a.hedef.endsWith("gateway-ozet.ts") && yol !== "gateway.ts") ihlaller.push(`${yol} -> ${a.hedef}`);
      }
      // Dosya adı dizge olarak kurulup dinamik aktarılmasın.
      if (!["ana.ts", "gateway.ts", ...OZET_MODULLERI].includes(yol) && /ozet-depo|gateway-ozet/.test(kodu(yol))) {
        ihlaller.push(`${yol}: özet modül adı geçiyor`);
      }
    }
    assert.deepEqual(ihlaller, []);
  });

  it("değişmez 4: özet modülleri yalnız protokolü ve sözleşmenin tiplerini alır (depo, eren.db, asistan yok)", () => {
    const ihlaller: string[] = [];
    for (const yol of OZET_MODULLERI) {
      for (const a of aktarimlar(yol)) {
        if (a.hedef === "@eren/protocol" || (a.hedef === "./sozlesme.ts" && a.yalnizTip)) continue;
        ihlaller.push(`${yol} -> ${a.hedef}${a.yalnizTip ? " (tip)" : ""}`);
      }
    }
    assert.deepEqual(ihlaller, []);
  });

  it("değişmez 4: özet deposunun tipleri yalnız sözleşmede ve onu bağlayan dosyalarda geçer", () => {
    const izinli = new Set(["sozlesme.ts", "ana.ts", "gateway.ts", "dis-dunya.ts", ...OZET_MODULLERI]);
    const ihlaller = dosyalar.filter((y) => !izinli.has(y) && /\b(?:OzetDeposu|OzetKanalYuzu|OzetDiski|ozetDeposuKur|ozetDiskiKur|ozetKanaliKur)\b/.test(oku(y)));
    assert.deepEqual(ihlaller, []);
  });

  it("değişmez 4: konuşmanın, asistan araçlarının, köprünün, işlerin ve depo modülünün içe aktarma kapanışında özet yok", () => {
    const kokler = dosyalar.filter((y) =>
      /^(?:konusma|konusma-metin|ajanda-araclar|ajanda-kopru-sunucu|kopru|kopru-sunucu|kanca|isler|isler-komut|isler-rapor|planlar|sohbetler|depo|ajanda|ajanda-pc|temizlik|bildirim)\.ts$/.test(y),
    );
    assert.ok(kokler.length >= 14, kokler.join(","));
    const gorulen = new Set<string>();
    const yuru = (yol: string): void => {
      if (gorulen.has(yol) || !dosyalar.includes(yol)) return;
      gorulen.add(yol);
      for (const a of aktarimlar(yol)) if (a.hedef.startsWith("./")) yuru(a.hedef.slice(2));
    };
    for (const k of kokler) yuru(k);
    const sizan = [...gorulen].filter((y) => OZET_MODULLERI.includes(y) || y === "gateway.ts" || y === "ana.ts" || y === "dis-dunya.ts");
    assert.deepEqual(sizan, []);
  });

  it("değişmez 3: Kulis modülleri özete dokunmaz (özeti PC değil telefon kurar)", () => {
    const ihlaller: string[] = [];
    for (const yol of dosyalar.filter(kulisMi)) {
      const kod = oku(yol);
      if (/ozet-depo|gateway-ozet|\/ozet\b|\bOzet[A-Z]\w*|\bOZET_|ozetDeposu|ozetKanali/.test(kod)) ihlaller.push(yol);
    }
    assert.deepEqual(ihlaller, []);
  });

  it("değişmez 3: `/gozlem` kanal modülü ve protokolü özeti bilmez", () => {
    assert.equal(/ozet-depo|OzetKanalYuzu|ozetYaz/.test(oku("gateway-gozlem.ts")), false);
    const gozlemProtokol = readFileSync(join(KAYNAK, "..", "..", "protocol", "src", "gozlem.ts"), "utf8");
    assert.equal(/from "\.\/ozet\.ts"/.test(gozlemProtokol), false);
  });
});
