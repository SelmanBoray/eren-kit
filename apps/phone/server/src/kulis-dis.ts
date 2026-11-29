/**
 * Kulis PC gözlemi: gerçek portlar (dosya, yoklayıcı süreci, olay günlüğü). Mimari taramasından muaftır
 * (`test/mimari.test.ts` MUAF): `node:fs`, `node:child_process` ve `node:crypto` yalnız burada kullanılır.
 * Bu dosyayı yalnız `ana.ts` ve `kurulum/kulis.ts` içe aktarır.
 */
import { execFile, spawn } from "node:child_process";
import { randomBytes } from "node:crypto";
import { mkdir, open, readdir, readFile, rename, unlink } from "node:fs/promises";
import win32 from "node:path/win32";
import { fileURLToPath } from "node:url";
import { gucSorgusu } from "./kulis-guc.ts";
import { KULIS_KLASORU } from "./kulis-tipler.ts";
import type { KulisBagimliliklari, KulisDiski, OlayGunluguPortu, YoklayiciPortu } from "./kulis-tipler.ts";

/** Yoklayıcı satırı bundan uzunsa atılır (başlık en çok 1024 karakterdir; kaçışlarla birkaç katı olabilir). */
const AZAMI_SATIR = 64 * 1024;
const OLAY_ZAMAN_ASIMI_MS = 15_000;
const OLAY_AZAMI_BAYT = 8 * 1024 * 1024;
const OLAY_AZAMI_ADET = 2000;

const yokMu = (e: unknown): boolean => (e as { code?: unknown } | null)?.code === "ENOENT";

/** `kok` altına kapalı dosya portu: ad kökün dışına çıkamaz. */
export function kulisDiskiKur(kok: string): KulisDiski {
  const yol = (ad: string): string => {
    const tam = win32.resolve(kok, ad);
    const goreli = win32.relative(kok, tam);
    if (goreli === "" || goreli.startsWith("..") || win32.isAbsolute(goreli)) throw new Error("kulis: kök dışı yol");
    return tam;
  };
  let sayac = 0;
  return {
    async oku(ad) {
      try {
        return await readFile(yol(ad), "utf8");
      } catch (e) {
        if (yokMu(e)) return null;
        throw e;
      }
    },
    async atomikYaz(ad, icerik) {
      const hedef = yol(ad);
      await mkdir(win32.dirname(hedef), { recursive: true });
      const gecici = `${hedef}.${process.pid}.${++sayac}.tmp`;
      try {
        // Yeniden adlandırmadan önce içerik diske iner: elektrik kesilirse hedef boş ya da NUL dolu kalmaz.
        const f = await open(gecici, "w");
        try {
          await f.writeFile(icerik, "utf8");
          await f.sync();
        } finally {
          await f.close();
        }
        // Hedefi o an başka bir süreç okuyorsa (durum komutu, virüs taraması) Windows yeniden adlandırmayı reddeder.
        for (let deneme = 0; ; deneme++) {
          try {
            await rename(gecici, hedef);
            break;
          } catch (e) {
            const kod = (e as { code?: unknown } | null)?.code;
            if (deneme >= 4 || (kod !== "EPERM" && kod !== "EBUSY" && kod !== "EACCES")) throw e;
            await new Promise((coz) => setTimeout(coz, 40 * (deneme + 1)));
          }
        }
      } catch (e) {
        await unlink(gecici).catch(() => undefined);
        throw e;
      }
    },
    async ekle(ad, icerik) {
      const hedef = yol(ad);
      await mkdir(win32.dirname(hedef), { recursive: true });
      const f = await open(hedef, "a");
      try {
        await f.appendFile(icerik, "utf8");
        await f.sync();
      } finally {
        await f.close();
      }
    },
    async listele(dizin) {
      try {
        const girdiler = await readdir(dizin === "" ? kok : yol(dizin), { withFileTypes: true });
        return girdiler.filter((g) => g.isFile()).map((g) => g.name);
      } catch (e) {
        if (yokMu(e)) return [];
        throw e;
      }
    },
    async sil(ad) {
      try {
        await unlink(yol(ad));
      } catch (e) {
        if (!yokMu(e)) throw e;
      }
    },
  };
}

const sistemKoku = (ortam: Readonly<Record<string, string | undefined>>): string =>
  ortam["SystemRoot"] ?? ortam["windir"] ?? "C:\\Windows";

/** Yoklayıcı betiği bu dosyanın yanındadır (kurulumda `server\src` bütünüyle kopyalanır). */
export const YOKLAYICI_BETIGI = fileURLToPath(new URL("./kulis-yoklayici.ps1", import.meta.url));

/**
 * Windows'la gelen PowerShell'de `kulis-yoklayici.ps1`. Penceresiz, stdin kapalı, stderr atılır (hata metni
 * günlüğe girmez). `-ExecutionPolicy Bypass` yalnız bu sürece özeldir, makine ayarını değiştirmez.
 */
export function yoklayiciKur(g: { ortam: Readonly<Record<string, string | undefined>>; betik?: string }): YoklayiciPortu {
  const powershell = win32.join(sistemKoku(g.ortam), "System32", "WindowsPowerShell", "v1.0", "powershell.exe");
  const betik = g.betik ?? YOKLAYICI_BETIGI;
  return {
    baslat({ aralikMs, satir, cikis }) {
      const cocuk = spawn(
        powershell,
        ["-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", betik, "-AralikMs", String(aralikMs), "-EbeveynPid", String(process.pid)],
        { windowsHide: true, stdio: ["ignore", "pipe", "ignore"] },
      );
      let bitti = false;
      const bitir = (): void => {
        if (bitti) return;
        bitti = true;
        cikis();
      };
      let tampon = "";
      cocuk.stdout.setEncoding("utf8");
      cocuk.stdout.on("data", (parca: string) => {
        tampon += parca;
        for (;;) {
          const i = tampon.indexOf("\n");
          if (i < 0) break;
          const s = tampon.slice(0, i);
          tampon = tampon.slice(i + 1);
          if (s.length > 0 && s.length <= AZAMI_SATIR) satir(s.endsWith("\r") ? s.slice(0, -1) : s);
        }
        if (tampon.length > AZAMI_SATIR) tampon = "";
      });
      cocuk.stdout.on("error", () => undefined);
      cocuk.on("error", bitir);
      cocuk.on("exit", bitir);
      return {
        durdur() {
          try {
            cocuk.kill();
          } catch {
            // zaten çıkmış
          }
        },
      };
    },
  };
}

/** `wevtutil qe System`: yönetici hakkı gerekmez. Hata, zaman aşımı ya da taşma `null` döner. */
export function olayGunluguKur(g: { ortam: Readonly<Record<string, string | undefined>> }): OlayGunluguPortu {
  const wevtutil = win32.join(sistemKoku(g.ortam), "System32", "wevtutil.exe");
  return {
    gucOlaylari: (aralik) =>
      new Promise((coz) => {
        try {
          execFile(
            wevtutil,
            ["qe", "System", `/q:${gucSorgusu(aralik)}`, "/f:xml", "/rd:true", `/c:${OLAY_AZAMI_ADET}`],
            { windowsHide: true, timeout: OLAY_ZAMAN_ASIMI_MS, maxBuffer: OLAY_AZAMI_BAYT, encoding: "utf8" },
            (hata, stdout) => coz(hata === null ? stdout : null),
          );
        } catch {
          coz(null);
        }
      }),
  };
}

export type KulisDisPortlari = Pick<KulisBagimliliklari, "disk" | "yoklayici" | "olayGunlugu" | "rastgeleKimlik">;

/** `ana.ts` için tek çağrı: veri kökünden bütün gerçek portlar. */
export function kulisDisKur(g: { veriKoku: string; ortam: Readonly<Record<string, string | undefined>> }): KulisDisPortlari {
  return {
    disk: kulisDiskiKur(win32.join(g.veriKoku, KULIS_KLASORU)),
    yoklayici: yoklayiciKur({ ortam: g.ortam }),
    olayGunlugu: olayGunluguKur({ ortam: g.ortam }),
    rastgeleKimlik: () => randomBytes(8).toString("hex"),
  };
}
