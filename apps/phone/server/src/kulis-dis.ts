/**
 * Kulis PC gözlemi: gerçek portlar (dosya, yoklayıcı süreci, olay günlüğü, tarayıcı geçmişi). Mimari
 * taramasından muaftır (`test/mimari.test.ts` MUAF): `node:fs`, `node:child_process` ve `node:crypto` yalnız
 * burada kullanılır. Bu dosyayı yalnız `ana.ts` ve `kurulum/kulis.ts` içe aktarır.
 *
 * `node:sqlite` (Z10): servisin kalıcı durumu için tek kullanıcısı `depo.ts`'tir (MODULLER.md "depo"); burada
 * yalnız tarayıcının geçmiş dosyasının özel kopyası açılır, okunur ve silinir. Gözlem verisi depoya girmesin
 * diye depo portu kullanılmaz (§3.4 b); deneysel API'den yalnız `DatabaseSync`, `prepare`, `all`, `get`, `exec`.
 */
import { execFile, spawn } from "node:child_process";
import { randomBytes } from "node:crypto";
import { copyFile, lstat, mkdir, open, readdir, readFile, rename, unlink } from "node:fs/promises";
import win32 from "node:path/win32";
import { DatabaseSync } from "node:sqlite";
import type { StatementSync } from "node:sqlite";
import { fileURLToPath } from "node:url";
import { gucSorgusu } from "./kulis-guc.ts";
import { KULIS_KLASORU, KULIS_KOPYA_DIZINI } from "./kulis-tipler.ts";
import type {
  GecmisPortu,
  GecmisProfili,
  GecmisSatiri,
  KulisBagimliliklari,
  KulisDiski,
  OlayGunluguPortu,
  TarayiciAilesi,
  YoklayiciPortu,
} from "./kulis-tipler.ts";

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

// ---------------------------------------------------------------------------------------------
// Tarayıcı geçmişi (Z10)
// ---------------------------------------------------------------------------------------------

/** Chromium `visits.visit_time` dönemi (1601-01-01) ile Unix dönemi arası, milisaniye. */
const CR_DONEM_MS = 11_644_473_600_000n;
/** Okunan adresin en çok uzunluğu: yalnız alan ve arama parametresi gerekir; bellek sınırlı kalsın. */
const AZAMI_ADRES = 2048;

interface ProfilKonumu {
  readonly tarayici: string;
  readonly aile: TarayiciAilesi;
  /** `ortam` anahtarı ve altındaki göreli yol. */
  readonly kok: readonly [ortam: "LOCALAPPDATA" | "APPDATA", ...parcalar: string[]];
}

/**
 * Bilinen tarayıcıların profil kökleri (kapalı liste). Chromium ailesinde profil, kökün altında `History`
 * dosyası olan klasördür (Opera'nın eski düzeninde kökün kendisi); Firefox ailesinde `Profiles` altındaki
 * `places.sqlite`'lı klasör.
 */
const PROFIL_KOKLERI: readonly ProfilKonumu[] = [
  { tarayici: "chrome", aile: "chromium", kok: ["LOCALAPPDATA", "Google", "Chrome", "User Data"] },
  { tarayici: "edge", aile: "chromium", kok: ["LOCALAPPDATA", "Microsoft", "Edge", "User Data"] },
  { tarayici: "brave", aile: "chromium", kok: ["LOCALAPPDATA", "BraveSoftware", "Brave-Browser", "User Data"] },
  { tarayici: "vivaldi", aile: "chromium", kok: ["LOCALAPPDATA", "Vivaldi", "User Data"] },
  { tarayici: "chromium", aile: "chromium", kok: ["LOCALAPPDATA", "Chromium", "User Data"] },
  { tarayici: "opera", aile: "chromium", kok: ["APPDATA", "Opera Software", "Opera Stable"] },
  { tarayici: "operagx", aile: "chromium", kok: ["APPDATA", "Opera Software", "Opera GX Stable"] },
  { tarayici: "firefox", aile: "firefox", kok: ["APPDATA", "Mozilla", "Firefox", "Profiles"] },
  { tarayici: "zen", aile: "firefox", kok: ["APPDATA", "zen", "Profiles"] },
  { tarayici: "librewolf", aile: "firefox", kok: ["APPDATA", "librewolf", "Profiles"] },
  { tarayici: "waterfox", aile: "firefox", kok: ["APPDATA", "Waterfox", "Profiles"] },
];

/** Gizli geçmişi olmayan ya da kullanıcının olmayan Chromium profilleri: okunmaz. */
const ATLANAN_PROFILLER = new Set(["guest profile", "system profile"]);
const KOK_PROFIL = "(kok)";

const dosyaAdi = (aile: TarayiciAilesi): string => (aile === "chromium" ? "History" : "places.sqlite");

const hataTuru = (e: unknown): string => {
  const h = e as { code?: unknown; name?: unknown } | null;
  const t = typeof h?.code === "string" ? h.code : typeof h?.name === "string" ? h.name : "bilinmiyor";
  return t.slice(0, 40);
};

/**
 * Tablonun sütunları; gerçek tablo değilse (yok ya da görünüm: bozuk ya da düşmanca dosyada `visits` bir
 * görünüm olup okumayı uzatabilirdi) boş.
 */
const sutunlar = (db: DatabaseSync, tablo: string): Set<string> => {
  const t = db.prepare("SELECT type FROM sqlite_master WHERE name = ?").get(tablo) as { type?: unknown } | undefined;
  if (t?.type !== "table") return new Set();
  return new Set((db.prepare(`SELECT name FROM pragma_table_info(?)`).all(tablo) as { name: string }[]).map((r) => r.name));
};

/** Kopyalanacak geçmiş dosyasının (yan dosyalarıyla) en çok boyu: bundan büyüğü kopyalanmaz (disk dolmasın). */
const AZAMI_GECMIS_BAYT = 1024 * 1024 * 1024;

/**
 * Geçmiş sorgusu. Yalnız kimlik, an, adres (kırpılmış), geçiş türü ve "başka cihazdan" bayrağı okunur; sayfa
 * başlığı seçilmez. Eski şemada olmayan sütun yerine sabit kullanılır.
 */
function sorguKur(db: DatabaseSync, aile: TarayiciAilesi): { satir: StatementSync; enBuyuk: StatementSync } | null {
  if (aile === "chromium") {
    const v = sutunlar(db, "visits");
    if (!v.has("id") || !v.has("visit_time") || !v.has("transition") || !sutunlar(db, "urls").has("url")) return null;
    const disaridan = [
      sutunlar(db, "visit_source").has("source") ? "EXISTS (SELECT 1 FROM visit_source s WHERE s.id = v.id AND s.source <> 1)" : "0",
      v.has("originator_cache_guid") ? "COALESCE(v.originator_cache_guid, '') <> ''" : "0",
    ].join(" OR ");
    return {
      satir: db.prepare(
        `SELECT v.id AS id, CAST(v.visit_time / 1000 - ${CR_DONEM_MS} AS INTEGER) AS an_ms, substr(u.url, 1, ${AZAMI_ADRES}) AS url,
          v.transition AS gecis, (${disaridan}) AS disaridan
         FROM visits v JOIN urls u ON u.id = v.url
         WHERE v.id > ? AND v.visit_time >= ? ORDER BY v.id LIMIT ?`,
      ),
      enBuyuk: db.prepare("SELECT COALESCE(MAX(id), 0) AS n FROM visits"),
    };
  }
  const h = sutunlar(db, "moz_historyvisits");
  if (!h.has("id") || !h.has("visit_date") || !h.has("place_id") || !sutunlar(db, "moz_places").has("url")) return null;
  // `source` (`nsINavHistoryService.VISIT_SOURCE_*`): 4 başka cihazdan eşitlendi; 1 sponsorlu kısayol da sayılmaz
  // (canlı bir Firefox'la doğrulanmadı: numara yanlış hatırlandıysa eşitlenen ziyaret yine dışarıda kalsın diye
  // ikisi birden; sponsorlu bir tıklamanın düşmesi bilgi azaltır, artırmaz). Eski şemada sütun yok.
  const disaridan = h.has("source") ? "h.source IN (1, 4)" : "0";
  return {
    satir: db.prepare(
      `SELECT h.id AS id, CAST(h.visit_date / 1000 AS INTEGER) AS an_ms, substr(p.url, 1, ${AZAMI_ADRES}) AS url,
        COALESCE(h.visit_type, 0) AS gecis, (${disaridan}) AS disaridan
       FROM moz_historyvisits h JOIN moz_places p ON p.id = h.place_id
       WHERE h.id > ? AND h.visit_date >= ? ORDER BY h.id LIMIT ?`,
    ),
    enBuyuk: db.prepare("SELECT COALESCE(MAX(id), 0) AS n FROM moz_historyvisits"),
  };
}

/**
 * Tarayıcı geçmişi portu. Profil dosyası yalnız okunur ve `kopyaKoku` altına kopyalanır (yan dosyalarıyla:
 * `-journal`, `-wal`); SQLite yalnız kopyayı açar, kopya okumadan hemen sonra silinir. Tarayıcının dosyasına
 * yazılmaz, kilit alınmaz. Hata iletisi (yol taşır) dışarı çıkmaz: yalnız kod ya da sınıf adı.
 */
export function gecmisKur(g: {
  ortam: Readonly<Record<string, string | undefined>>;
  kopyaKoku: string;
  /** Test için; varsayılan `AZAMI_GECMIS_BAYT`. */
  azamiBayt?: number;
}): GecmisPortu {
  /** Son `profiller()`'in bulduğu dosyalar: `oku` yalnız bunları açar (anahtar dışarıdan yol olamaz). */
  let bilinen = new Map<string, { yol: string; aile: TarayiciAilesi }>();
  let sayac = 0;
  const azamiBayt = g.azamiBayt ?? AZAMI_GECMIS_BAYT;

  /** Düz dosyanın değişme anı ve boyu; yoksa, bağlantıysa (sembolik ya da yeniden ayrıştırma noktası) ya da düz dosya değilse `null`. */
  const duzDosya = async (yol: string): Promise<{ degisme_ms: number; boyut: number } | null> => {
    try {
      const s = await lstat(yol);
      return s.isFile() && !s.isSymbolicLink() ? { degisme_ms: Math.floor(s.mtimeMs), boyut: s.size } : null;
    } catch {
      return null;
    }
  };

  /**
   * Profilin geçmiş dosyası. Değişme anı ve boy WAL'ı da kapsar: Firefox yeni ziyaretleri önce `-wal`'a yazar,
   * ana dosya saatlerce değişmeyebilir (yalnız ana dosyaya bakılsaydı okuma ertelenirdi).
   */
  const profilDosyasi = async (klasor: string, aile: TarayiciAilesi) => {
    const yol = win32.join(klasor, dosyaAdi(aile));
    const ana = await duzDosya(yol);
    if (ana === null) return null;
    const wal = await duzDosya(`${yol}-wal`);
    return { yol, degisme_ms: Math.max(ana.degisme_ms, wal?.degisme_ms ?? 0), boyut: ana.boyut + (wal?.boyut ?? 0) };
  };

  return {
    async profiller() {
      const yeni = new Map<string, { yol: string; aile: TarayiciAilesi }>();
      const liste: GecmisProfili[] = [];
      for (const p of PROFIL_KOKLERI) {
        const [degisken, ...parcalar] = p.kok;
        const taban = g.ortam[degisken];
        if (taban === undefined || taban === "") continue;
        const kok = win32.join(taban, ...parcalar);
        let girdiler: string[];
        try {
          girdiler = (await readdir(kok, { withFileTypes: true })).filter((d) => d.isDirectory()).map((d) => d.name);
        } catch {
          continue; // tarayıcı kurulu değil ya da klasör okunamıyor
        }
        const adaylar: [string, string][] = girdiler
          .filter((ad) => !ATLANAN_PROFILLER.has(ad.toLowerCase()))
          .map((ad) => [ad, win32.join(kok, ad)]);
        if (p.aile === "chromium") adaylar.unshift([KOK_PROFIL, kok]);
        for (const [ad, klasor] of adaylar) {
          const d = await profilDosyasi(klasor, p.aile);
          if (d === null) continue;
          const anahtar = `${p.tarayici}/${ad}`;
          yeni.set(anahtar, { yol: d.yol, aile: p.aile });
          liste.push({ anahtar, aile: p.aile, degisme_ms: d.degisme_ms, boyut: d.boyut });
        }
      }
      bilinen = yeni;
      return liste;
    },

    async oku(anahtar, sonraId, enErkenMs, azami) {
      const p = bilinen.get(anahtar);
      if (p === undefined) return { durum: "yok" };
      const kopya = win32.join(g.kopyaKoku, `${process.pid}.${++sayac}.db`);
      const yanlar = ["-journal", "-wal"];
      let db: DatabaseSync | null = null;
      try {
        // Okuma anında yeniden: dosya bu arada bağlantıya dönmüş ya da sınırı aşmış olabilir.
        const ana = await duzDosya(p.yol);
        if (ana === null) return { durum: "yok" };
        let toplam = ana.boyut;
        /** Kopyalanacak yan dosyalar: yalnız düz dosya olanlar (bağlantı izlenmez). */
        const duzYanlar: string[] = [];
        for (const y of yanlar) {
          const d = await duzDosya(p.yol + y);
          if (d === null) continue;
          toplam += d.boyut;
          duzYanlar.push(y);
        }
        if (toplam > azamiBayt) return { durum: "okunamadi", neden: "boyut" };
        await mkdir(g.kopyaKoku, { recursive: true });
        try {
          await copyFile(p.yol, kopya);
        } catch (e) {
          return yokMu(e) ? { durum: "yok" } : { durum: "okunamadi", neden: hataTuru(e) };
        }
        for (const y of duzYanlar) {
          try {
            await copyFile(p.yol + y, kopya + y);
          } catch (e) {
            if (!yokMu(e)) return { durum: "okunamadi", neden: hataTuru(e) };
          }
        }
        // Kopya bizimdir: yarım kalmış işlem günlüğü (ya da WAL) varsa SQLite onu kopyada işleyebilsin diye salt
        // okunur bayrağıyla açılmaz; açılır açılmaz `query_only` (hiçbir deyim yazamaz), uzantı yüklenemez.
        db = new DatabaseSync(kopya, { allowExtension: false });
        db.exec("PRAGMA query_only = 1");
        const q = sorguKur(db, p.aile);
        if (q === null) return { durum: "okunamadi", neden: "sema" };
        const esik = p.aile === "chromium" ? (BigInt(Math.max(0, Math.floor(enErkenMs))) + CR_DONEM_MS) * 1000n : BigInt(Math.max(0, Math.floor(enErkenMs))) * 1000n;
        const satirlar: GecmisSatiri[] = [];
        for (const r of q.satir.all(sonraId, esik, azami) as Record<string, unknown>[]) {
          const { id, an_ms, url, gecis, disaridan } = r;
          if (typeof id !== "number" || typeof an_ms !== "number" || typeof url !== "string") continue;
          satirlar.push({ id, an_ms, url, gecis: typeof gecis === "number" ? gecis : 0, disaridan: disaridan === 1 });
        }
        const enBuyuk = (q.enBuyuk.get() as { n?: unknown } | undefined)?.n;
        return { durum: "tamam", satirlar, enBuyukId: typeof enBuyuk === "number" ? enBuyuk : 0 };
      } catch (e) {
        return { durum: "okunamadi", neden: hataTuru(e) };
      } finally {
        try {
          db?.close();
        } catch {
          // zaten kapalı
        }
        for (const y of ["", ...yanlar, "-shm"]) await unlink(kopya + y).catch(() => undefined);
      }
    },
  };
}

export type KulisDisPortlari = Pick<KulisBagimliliklari, "disk" | "yoklayici" | "olayGunlugu" | "rastgeleKimlik" | "gecmis">;

/** `ana.ts` için tek çağrı: veri kökünden bütün gerçek portlar. */
export function kulisDisKur(g: { veriKoku: string; ortam: Readonly<Record<string, string | undefined>> }): KulisDisPortlari {
  const kok = win32.join(g.veriKoku, KULIS_KLASORU);
  return {
    disk: kulisDiskiKur(kok),
    yoklayici: yoklayiciKur({ ortam: g.ortam }),
    olayGunlugu: olayGunluguKur({ ortam: g.ortam }),
    rastgeleKimlik: () => randomBytes(8).toString("hex"),
    gecmis: gecmisKur({ ortam: g.ortam, kopyaKoku: win32.join(kok, KULIS_KOPYA_DIZINI) }),
  };
}
