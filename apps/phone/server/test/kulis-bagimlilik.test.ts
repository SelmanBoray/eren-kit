import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";

// KULIS-KAYNAKLAR.md §3.3 ve §3.4 (b): gözlem günlüğünü hiçbir asistan aracı, istem ya da özet taşımaz; ajanda
// deposuna girmez. Bunun yapısal karşılığı: Kulis modüllerini yalnız `ana.ts` içe aktarır, Kulis modülleri de
// servisin öteki modüllerinden yalnız tip alır.
const KAYNAK = join(dirname(fileURLToPath(import.meta.url)), "..", "src");
const dosyalar = readdirSync(KAYNAK, { recursive: true, encoding: "utf8" })
  .map((y) => y.replaceAll("\\", "/"))
  .filter((y) => y.endsWith(".ts"))
  .sort();
const kulisMi = (yol: string): boolean => /(?:^|\/)kulis(?:-[a-z]+)?\.ts$/.test(yol);

interface Aktarim {
  readonly hedef: string;
  readonly yalnizTip: boolean;
}

const aktarimlar = (yol: string): Aktarim[] => {
  const kod = readFileSync(join(KAYNAK, yol), "utf8");
  const liste: Aktarim[] = [];
  for (const e of kod.matchAll(/\b(import|export)\s+(type\s+)?[^;]*?\bfrom\s*"([^"\n]+)"/g)) {
    liste.push({ hedef: e[3] as string, yalnizTip: e[2] !== undefined });
  }
  for (const e of kod.matchAll(/\bimport\s*\(\s*"([^"\n]+)"/g)) liste.push({ hedef: e[1] as string, yalnizTip: false });
  for (const e of kod.matchAll(/\bimport\s*"([^"\n]+)"/g)) liste.push({ hedef: e[1] as string, yalnizTip: false });
  return liste;
};

describe("kulis bağımlılıkları (§3.4 b)", () => {
  const kulis = dosyalar.filter(kulisMi);

  it("Kulis modülleri bulunur", () => {
    assert.deepEqual(kulis, ["kulis-dilim.ts", "kulis-dis.ts", "kulis-guc.ts", "kulis-gunluk.ts", "kulis-site.ts", "kulis-tipler.ts", "kulis-tur.ts", "kulis.ts"]);
  });

  it("Kulis modüllerini yalnız ana.ts içe aktarır (konuşma, asistan araçları, köprü, ağ geçidi, depo aktarmaz)", () => {
    const ihlaller: string[] = [];
    for (const yol of dosyalar) {
      if (kulisMi(yol) || yol === "ana.ts") continue;
      for (const a of aktarimlar(yol)) {
        if (/(?:^|\/)kulis(?:-[a-z]+)?\.ts$/.test(a.hedef)) ihlaller.push(`${yol} -> ${a.hedef}`);
      }
      // Dosya adı dizge olarak kurulup dinamik aktarılmasın.
      const kod = readFileSync(join(KAYNAK, yol), "utf8");
      if (/kulis-(?:gunluk|dis|dilim|tur|guc|tipler|site)/.test(kod)) ihlaller.push(`${yol}: Kulis modül adı geçiyor`);
    }
    assert.deepEqual(ihlaller, []);
  });

  it("Kulis modülleri servisin öteki modüllerinden yalnız tip alır; depo ve protokol yok", () => {
    const izinliDis: Readonly<Record<string, readonly string[]>> = {
      // Z10: `node:sqlite` yalnız tarayıcı geçmişinin özel kopyasını okumak için (depo değil; kulis-dis.ts başı).
      "kulis-dis.ts": ["node:child_process", "node:crypto", "node:fs/promises", "node:path/win32", "node:sqlite", "node:url"],
    };
    const ihlaller: string[] = [];
    for (const yol of kulis) {
      for (const a of aktarimlar(yol)) {
        if (a.hedef.startsWith("./kulis")) continue;
        if (a.hedef === "./sozlesme.ts" && a.yalnizTip) continue;
        if ((izinliDis[yol] ?? []).includes(a.hedef)) continue;
        ihlaller.push(`${yol} -> ${a.hedef}${a.yalnizTip ? " (tip)" : ""}`);
      }
    }
    assert.deepEqual(ihlaller, []);
  });

  // K4: gözlem verisi Kulis'ten yalnız `/gozlem` kanal modülüne (`gateway-gozlem.ts`) akar; `ana.ts` yüzü bağlar.
  it("gateway-gozlem.ts'i yalnız gateway.ts aktarır; o da yalnız protokolü ve sözleşmenin tiplerini alır", () => {
    const ihlaller: string[] = [];
    for (const yol of dosyalar) {
      if (yol === "gateway.ts" || yol === "gateway-gozlem.ts") continue;
      for (const a of aktarimlar(yol)) if (a.hedef.endsWith("gateway-gozlem.ts")) ihlaller.push(`${yol} -> ${a.hedef}`);
    }
    for (const a of aktarimlar("gateway-gozlem.ts")) {
      if (a.hedef === "@eren/protocol" || (a.hedef === "./sozlesme.ts" && a.yalnizTip)) continue;
      ihlaller.push(`gateway-gozlem.ts -> ${a.hedef}`);
    }
    assert.deepEqual(ihlaller, []);
  });

  it("asistan araçlarının, köprünün ve konuşmanın içe aktarma kapanışında Kulis ve gözlem kanalı yok (§3.4 b)", () => {
    const kokler = dosyalar.filter((y) => /^(?:konusma|ajanda-araclar|ajanda-kopru-sunucu|kopru|kopru-sunucu|kanca|isler|planlar|sohbetler|depo|ajanda|ajanda-pc)\.ts$/.test(y));
    assert.ok(kokler.length >= 10, kokler.join(","));
    const gorulen = new Set<string>();
    const yuru = (yol: string): void => {
      if (gorulen.has(yol) || !dosyalar.includes(yol)) return;
      gorulen.add(yol);
      for (const a of aktarimlar(yol)) if (a.hedef.startsWith("./")) yuru(a.hedef.slice(2));
    };
    for (const k of kokler) yuru(k);
    const sizan = [...gorulen].filter((y) => kulisMi(y) || y === "gateway-gozlem.ts" || y === "gateway.ts" || y === "ana.ts");
    assert.deepEqual(sizan, []);
  });

  it("yoklayıcı betiği diske yazmaz ve ağa çıkmaz", () => {
    const betik = readFileSync(join(KAYNAK, "kulis-yoklayici.ps1"), "utf8");
    // BOM'suz dosyayı Windows PowerShell 5.1 ANSI okur: yalnız ASCII.
    assert.equal(/[^\x00-\x7f]/.test(betik), false, "betik ASCII olmalı");
    for (const yasak of [
      "Out-File",
      "Set-Content",
      "Add-Content",
      "Export-",
      "Start-Transcript",
      "File.Write",
      "File.Append",
      "StreamWriter",
      "FileStream",
      "WebClient",
      "HttpClient",
      "Invoke-WebRequest",
      "Invoke-RestMethod",
      "Net.Sockets",
      "Clipboard",
      "GetAsyncKeyState",
      "SetWindowsHookEx",
    ]) {
      assert.equal(betik.includes(yasak), false, yasak);
    }
  });
});
