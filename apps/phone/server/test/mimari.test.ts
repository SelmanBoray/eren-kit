import assert from "node:assert/strict";
import { readdirSync, readFileSync } from "node:fs";
import { stripTypeScriptTypes } from "node:module";
import { dirname, join } from "node:path";
import { describe, it } from "node:test";
import { fileURLToPath } from "node:url";

// MODULLER.md genel kural 3 ve 7, "ana" bölümü: mimari taraması.
const KAYNAK_DIZINI = join(dirname(fileURLToPath(import.meta.url)), "..", "src");

// [karar] Bu dosyalar yasak içe aktarma ve API'lerden muaftır. `kanca.ts`: Claude Code kancasının süreç
// girişi (kopru.ts gibi bir süreç kabuğu: boru, stdin, ortam, saat); ayrıca aşağıdaki "hafif kanca" kuralına
// bağlıdır (yalnız izinli modüller). `kulis-dis.ts`: Kulis PC gözleminin gerçek portları (dosya, yoklayıcı
// süreci, olay günlüğü); `dis-dunya.ts`'in Kulis'e ayrılmış eşidir, gözlem verisi öteki modüllerin
// portlarına karışmasın diye ayrı durur (`kulis-bagimlilik.test.ts`).
// `ozet-sil.ts` (Ezber Z12) `eslestir.ts` gibi komut satırı giriş noktasıdır (`eren ozet sil`): ortamdan veri kökünü
// okur, sonucu konsola yazar.
const MUAF = new Set(["dis-dunya.ts", "ana.ts", "kopru.ts", "eslestir.ts", "bekci-ana.ts", "kanca.ts", "kulis-dis.ts", "ozet-sil.ts"]);
const SOZLESME = "sozlesme.ts";

const dosyalar = (): string[] =>
  readdirSync(KAYNAK_DIZINI, { recursive: true, encoding: "utf8" })
    .map((y) => y.replaceAll("\\", "/"))
    .filter((y) => y.endsWith(".ts"))
    .sort();

const oku = (yol: string): string => readFileSync(join(KAYNAK_DIZINI, yol), "utf8");
const ad = (yol: string): string => yol.slice(yol.lastIndexOf("/") + 1);

// Yorumları boşlukla değiştirir, satırlar korunur. Dizge içeriği isteğe bağlı boşaltılır.
// Düzenli ifade değişmezleri ele alınmaz.
const ayikla = (kod: string, dizgeBosalt: boolean): string => {
  let s = "";
  let i = 0;
  const yigin: number[] = []; // açık `${` başına küme parantezi derinliği
  const bos = (c: string): string => (c === "\n" ? "\n" : " ");
  const dizge = (kapan: string): void => {
    s += kapan;
    i++;
    while (i < kod.length && kod[i] !== kapan) {
      if (kod[i] === "\\") {
        s += dizgeBosalt ? "  " : kod.slice(i, i + 2);
        i += 2;
        continue;
      }
      if (kod[i] === "\n") break;
      s += dizgeBosalt ? " " : (kod[i] as string);
      i++;
    }
    if (i < kod.length) {
      s += kod[i];
      i++;
    }
  };
  const sablon = (): void => {
    while (i < kod.length) {
      const c = kod[i] as string;
      if (c === "\\") {
        s += dizgeBosalt ? "  " : kod.slice(i, i + 2);
        i += 2;
      } else if (c === "`") {
        s += c;
        i++;
        return;
      } else if (c === "$" && kod[i + 1] === "{") {
        s += "${";
        i += 2;
        yigin.push(0);
        return;
      } else {
        s += dizgeBosalt ? bos(c) : c;
        i++;
      }
    }
  };
  while (i < kod.length) {
    const c = kod[i] as string;
    const sonraki = kod[i + 1];
    if (c === "/" && sonraki === "/") {
      while (i < kod.length && kod[i] !== "\n") {
        s += " ";
        i++;
      }
    } else if (c === "/" && sonraki === "*") {
      while (i < kod.length && !(kod[i] === "*" && kod[i + 1] === "/")) {
        s += bos(kod[i] as string);
        i++;
      }
      s += "  ";
      i += 2;
    } else if (c === '"' || c === "'") {
      dizge(c);
    } else if (c === "`") {
      s += c;
      i++;
      sablon();
    } else {
      if (yigin.length > 0) {
        const son = yigin.length - 1;
        if (c === "{") yigin[son] = (yigin[son] as number) + 1;
        else if (c === "}") {
          if (yigin[son] === 0) {
            yigin.pop();
            s += c;
            i++;
            sablon();
            continue;
          }
          yigin[son] = (yigin[son] as number) - 1;
        }
      }
      s += c;
      i++;
    }
  }
  return s;
};

const satir = (kod: string, indeks: number): number => {
  let n = 1;
  for (let i = 0; i < indeks; i++) if (kod[i] === "\n") n++;
  return n;
};

const bildir = (ihlaller: string[], aciklama: string): void => {
  assert.equal(ihlaller.length, 0, `${aciklama}:\n${ihlaller.join("\n")}`);
};

const YASAK_MODULLER = ["child_process", "fs", "net", "os", "crypto", "ws"];
const modulAdi = (m: string): string => (m.startsWith("node:") ? m.slice(5) : m);

// `from "x"`, çıplak `import "x"`, `import("x")`, `require("x")` belirteçleri.
const BELIRTEC = /\b(?:from|import|require)\s*\(?\s*(["'])([^"'\n]+)\1/g;

const YASAK_API: ReadonlyArray<readonly [string, RegExp]> = [
  ["fetch", /(?<![\w$.])(?:globalThis\.)?fetch\b/g],
  ["Date.now", /(?<![\w$.])(?:globalThis\.)?Date\s*\.\s*now\b/g],
  ["Math.random", /(?<![\w$.])(?:globalThis\.)?Math\s*\.\s*random\b/g],
  ["setTimeout", /(?<![\w$.])(?:globalThis\.)?setTimeout\b/g],
  ["setInterval", /(?<![\w$.])(?:globalThis\.)?setInterval\b/g],
  ["console.*", /(?<![\w$.])(?:globalThis\.)?console\s*\./g],
  ["process.env", /(?<![\w$.])(?:globalThis\.)?process\s*\.\s*env\b/g],
];

describe("mimari tarama (genel kural 3, 7)", () => {
  const liste = dosyalar();

  it("kaynak dizini dinamik listelenir ve sözleşme vardır", () => {
    assert.ok(liste.includes(SOZLESME), "sozlesme.ts bulunamadı");
    assert.ok(liste.length > 1);
  });

  it("yasak modülleri içe aktaran yok (istisnalar dışında)", () => {
    const ihlaller: string[] = [];
    for (const yol of liste) {
      if (MUAF.has(ad(yol))) continue;
      const kod = ayikla(oku(yol), false);
      for (const e of kod.matchAll(BELIRTEC)) {
        const b = e[2] as string;
        const m = modulAdi(b);
        if (YASAK_MODULLER.includes(m) || m.startsWith("fs/")) {
          ihlaller.push(`${yol}:${satir(kod, e.index)}: yasak içe aktarma "${b}"`);
        }
      }
    }
    bildir(ihlaller, "Yasak içe aktarma");
  });

  it("node:sqlite yalnız depo.ts'te (ve dar istisna kulis-dis.ts); depo.ts'te yalnız node:sqlite ve saf node:path", () => {
    const ihlaller: string[] = [];
    // MUAF dosyalar da taranır: istisna dosya düzeyinde değil, yalnız aşağıdaki iki dosyadır.
    for (const yol of liste) {
      const dosyaAdi = ad(yol);
      const kod = ayikla(oku(yol), false);
      if (dosyaAdi !== "depo.ts" && dosyaAdi !== "kulis-dis.ts" && kod.includes("node:sqlite")) {
        ihlaller.push(`${yol}:${satir(kod, kod.indexOf("node:sqlite"))}: node:sqlite yalnız depo.ts'te`);
      }
      if (dosyaAdi !== "depo.ts") continue;
      for (const e of kod.matchAll(BELIRTEC)) {
        const b = e[2] as string;
        if (b.startsWith("node:") && b !== "node:sqlite" && !b.startsWith("node:path")) {
          ihlaller.push(`${yol}:${satir(kod, e.index)}: depo.ts'te "${b}" (yalnız node:sqlite)`);
        }
      }
    }
    bildir(ihlaller, "node:sqlite kuralı");
  });

  // [karar] Z10 (MODULLER.md "depo", "node:sqlite istisnası"): kulis-dis.ts tarayıcı geçmişinin kendi kopyasını
  // okur. İstisna şuna sabitlenir: yalnız `DatabaseSync` (ve tip olarak `StatementSync`) alınır; tek bağlantı
  // açılır ve yolu kopyanın değişkenidir (`kopya`); uzantı yükleme yoktur; bağlantı açılır açılmaz `query_only`.
  it("kulis-dis.ts'in node:sqlite istisnası dar: yalnız kopya, tek bağlantı, yalnız sorgu", () => {
    const kod = ayikla(oku("kulis-dis.ts"), false);
    const aktarmalar = [...kod.matchAll(/import\s+(type\s+)?\{([^}]*)\}\s+from\s+"node:sqlite"/g)].map((e) => `${e[1] ?? ""}${(e[2] as string).trim()}`);
    assert.deepEqual(aktarmalar.sort(), ["DatabaseSync", "type StatementSync"]);
    assert.equal([...kod.matchAll(/\bnode:sqlite\b/g)].length, 2, "node:sqlite yalnız iki aktarma satırında");
    const acilislar = [...kod.matchAll(/new\s+DatabaseSync\s*\(([^)]*)\)/g)].map((e) => (e[1] as string).replace(/\s+/g, " ").trim());
    assert.deepEqual(acilislar, ["kopya, { allowExtension: false }"]);
    assert.match(kod, /new\s+DatabaseSync\([^)]*\);\s*db\.exec\("PRAGMA query_only = 1"\)/);
    assert.equal(/loadExtension|enableLoadExtension|backup\s*\(|\.function\s*\(|\.aggregate\s*\(/.test(kod), false);
    // Kopyanın yolu yalnız kopya kökünden kurulur.
    assert.match(kod, /const kopya = win32\.join\(g\.kopyaKoku, `\$\{process\.pid\}\.\$\{\+\+sayac\}\.db`\);/);
  });

  it("yasak API'ler kullanılmaz (istisnalar dışında)", () => {
    const ihlaller: string[] = [];
    for (const yol of liste) {
      if (MUAF.has(ad(yol))) continue;
      const kod = ayikla(oku(yol), true);
      for (const [etiket, desen] of YASAK_API) {
        for (const e of kod.matchAll(desen)) {
          ihlaller.push(`${yol}:${satir(kod, e.index)}: yasak API ${etiket}`);
        }
      }
    }
    bildir(ihlaller, "Yasak API");
  });

  it("sozlesme.ts dışındaki dosyalar sözleşmeyi yalnız `import type` ile alır", () => {
    const ihlaller: string[] = [];
    // `import X from`, `import { type X } from`, çıplak `import "..."`, `export ... from`
    const degerImport = /\bimport\s+(?!type\s)[^;"'`]*?\bfrom\s*["'][^"'\n]*sozlesme[^"'\n]*["']/g;
    const cuplakImport = /\bimport\s*["'][^"'\n]*sozlesme[^"'\n]*["']/g;
    const disaAktar = /\bexport\s+(?!type\s)[^;"'`]*?\bfrom\s*["'][^"'\n]*sozlesme[^"'\n]*["']/g;
    const dinamik = /\bimport\s*\(\s*["'][^"'\n]*sozlesme/g;
    for (const yol of liste) {
      if (ad(yol) === SOZLESME) continue;
      const kod = ayikla(oku(yol), false);
      for (const [desen, etiket] of [
        [degerImport, "değer olarak içe aktarılmış"],
        [cuplakImport, "çıplak içe aktarma"],
        [disaAktar, "yeniden dışa aktarılmış (export type olmalı)"],
        [dinamik, "dinamik içe aktarma"],
      ] as const) {
        for (const e of kod.matchAll(desen)) {
          ihlaller.push(`${yol}:${satir(kod, e.index)}: sözleşme ${etiket}`);
        }
      }
      for (const e of kod.matchAll(/\bimport\s+type\b[^;"'`]*?\bfrom\s*["']([^"'\n]*sozlesme[^"'\n]*)["']/g)) {
        if (e[1] !== "./sozlesme.ts") {
          ihlaller.push(`${yol}:${satir(kod, e.index)}: sözleşme yolu "./sozlesme.ts" olmalı, "${e[1]}" bulundu`);
        }
      }
    }
    bildir(ihlaller, "Sözleşme içe aktarması");
  });

  it("sozlesme.ts'te gövdeli işlev ve çalışma anı değeri yok", () => {
    const soyulmus = stripTypeScriptTypes(oku(SOZLESME), { mode: "strip" });
    let kalan = ayikla(soyulmus, false);
    kalan = kalan.replace(/\bimport\s[^;]*?\bfrom\s*["'][^"'\n]*["']\s*;?/g, "");
    kalan = kalan.replace(/\bimport\s*["'][^"'\n]*["']\s*;?/g, "");
    kalan = kalan.replace(/\bexport\s*\{\s*\}\s*;?/g, "");
    const kirpilmis = kalan.replace(/\s+/g, " ").trim();
    assert.equal(kirpilmis, "", `sozlesme.ts'te çalışma anı kodu kalıyor: ${kirpilmis.slice(0, 200)}`);
  });

  it("hafif kanca: kanca.ts'nin çalışma anı içe aktarma kapanışı yalnız izinli modüller (MCP, zod, protokol kökü yok)", () => {
    // Kanca her Claude Code mesajında ayrı süreçtir: kapanışa giren her modül her mesajı geciktirir.
    const IZINLI_YERLESIK = new Set(["node:fs", "node:net", "node:path/win32"]);
    const PROTOKOL_SRC = join(KAYNAK_DIZINI, "..", "..", "protocol", "src");
    const KANCA_GIRISI = "@eren/protocol/kanca";
    const gorulen = new Set<string>();
    const ihlaller: string[] = [];
    const yuru = (yol: string): void => {
      if (gorulen.has(yol)) return;
      gorulen.add(yol);
      const kod = ayikla(readFileSync(yol, "utf8"), false);
      // `import type` ve `export type` silinir (tip ayıklamada kalkar); geri kalan statik ve dinamik aktarımlar.
      const degerli = kod.replace(/\b(?:import|export)\s+type\b[^;]*?\bfrom\s*["'][^"'\n]+["']/g, "");
      for (const e of degerli.matchAll(BELIRTEC)) {
        const b = e[2] as string;
        if (b.startsWith("./")) yuru(join(dirname(yol), b));
        else if (b === KANCA_GIRISI) yuru(join(PROTOKOL_SRC, "ajanda-pc-kanca.ts"));
        else if (!IZINLI_YERLESIK.has(b)) ihlaller.push(`${yol}: "${b}"`);
      }
    };
    yuru(join(KAYNAK_DIZINI, "kanca.ts"));
    bildir(ihlaller, "kanca.ts kapanışında izinsiz modül");
    const adlar = [...gorulen].map((y) => ad(y.replaceAll("\\", "/"))).sort();
    assert.deepEqual(adlar, ["ajanda-pc-kanca.ts", "kanca.ts", "sinirlar.ts", "veri-koku.ts"]);
    // Paketin `./kanca` girişi bu dosyayı gösterir.
    const paket = JSON.parse(readFileSync(join(PROTOKOL_SRC, "..", "package.json"), "utf8")) as { exports: Record<string, string> };
    assert.equal(paket.exports["./kanca"], "./src/ajanda-pc-kanca.ts");
  });

  it("kaynakta kişisel yol kalıbı yok", () => {
    const desenler: ReadonlyArray<readonly [string, RegExp]> = [
      ["Windows kullanıcı yolu", /[A-Za-z]:[\\/]+Users[\\/]/gi],
      ["Git Bash/WSL kullanıcı yolu", /(?:^|[^\w])\/(?:mnt\/)?[a-z]\/Users\//gi],
      ["POSIX/mac kullanıcı yolu", /(?:^|[\s"'`(=])\/(?:home|Users)\/[^\s"'`/]+/g],
    ];
    const ihlaller: string[] = [];
    for (const yol of liste) {
      const kod = oku(yol);
      for (const [etiket, desen] of desenler) {
        for (const e of kod.matchAll(desen)) ihlaller.push(`${yol}:${satir(kod, e.index)}: ${etiket}`);
      }
    }
    bildir(ihlaller, "Kişisel yol");
  });
});
