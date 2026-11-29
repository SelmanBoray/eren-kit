/**
 * Kulis PC gözlemi: nabız boşluğunu sistem olay günlüğünden sınıflama (KULIS-KAYNAKLAR.md §5.1 "Kilit, uyku,
 * kapanış"). Saf: `wevtutil` XML'i girer, kanıtlanabilen `uyku` ve `kapali` aralıkları çıkar. Olayların
 * kanıtlamadığı aralık kayıtsız kalır (telefonda bilinmiyor).
 *
 * Olaylar (System günlüğü; yönetici hakkı gerekmez):
 * - Kernel-Power 42 uykuya ya da hazırda bekletmeye giriş, 107 dönüş;
 * - Kernel-Power 506 modern bekleme (S0 düşük güç) girişi, 507 çıkışı;
 * - Power-Troubleshooter 1 düşük güç durumundan dönüş;
 * - Kernel-General 13 işletim sistemi kapanıyor, 12 açıldı;
 * - Kernel-General 1, neden 2 (saat donanım saatinden düzeltildi), ileri sıçrama: hazırda bekletmeden dönüşte
 *   107 olayı uyku ÖNCESİ saatle damgalanır (ölçüldü: 42'den 18 sn sonra görünür, gerçek dönüş 3 saat 25 dk
 *   sonradır); gerçek dönüş anı bu olayın yeni saatidir. Eski saat ile yeni saat arası sistem çalışmıyordu.
 */
import type { PcHalKaydi, ZamanAraligi } from "./kulis-tipler.ts";

export type GucOlayTuru = "uyku_bas" | "kapanis_bas" | "uyanis" | "acilis" | "saat_duzeltme";

export interface GucOlayi {
  /** Olayın anı; `saat_duzeltme`de düzeltilmiş (yeni) saat. */
  readonly anMs: number;
  readonly tur: GucOlayTuru;
  /** Yalnız `saat_duzeltme`: düzeltmeden önceki saat. */
  readonly eskiMs?: number;
}

const SAGLAYICI_GUC = "Microsoft-Windows-Kernel-Power";
const SAGLAYICI_GENEL = "Microsoft-Windows-Kernel-General";
const SAGLAYICI_SORUN = "Microsoft-Windows-Power-Troubleshooter";

const OLAYLAR: Readonly<Record<string, GucOlayTuru>> = {
  [`${SAGLAYICI_GUC}/42`]: "uyku_bas",
  [`${SAGLAYICI_GUC}/506`]: "uyku_bas",
  [`${SAGLAYICI_GUC}/107`]: "uyanis",
  [`${SAGLAYICI_GUC}/507`]: "uyanis",
  [`${SAGLAYICI_SORUN}/1`]: "uyanis",
  [`${SAGLAYICI_GENEL}/13`]: "kapanis_bas",
  [`${SAGLAYICI_GENEL}/12`]: "acilis",
};

/** Boşluğun başındaki durumu bilmek için sorgu bu kadar geriden başlar. */
export const GUC_GERIYE_BAKIS_MS = 12 * 3_600_000;
/** Bundan uzun boşluk sınıflanmaz (olay günlüğü de o kadar geriye gitmeyebilir). */
export const GUC_AZAMI_BOSLUK_MS = 30 * 86_400_000;

const iso = (ms: number): string => new Date(ms).toISOString();

/** `wevtutil qe System /q:<bu> /f:xml` sorgusu: yalnız yukarıdaki sağlayıcılar ve kimlikler, verilen aralıkta. */
export function gucSorgusu(aralik: ZamanAraligi): string {
  const saglayici = [SAGLAYICI_GUC, SAGLAYICI_GENEL, SAGLAYICI_SORUN].map((s) => `@Name='${s}'`).join(" or ");
  const kimlik = [1, 12, 13, 42, 107, 506, 507].map((k) => `EventID=${k}`).join(" or ");
  return `*[System[Provider[${saglayici}] and (${kimlik}) and TimeCreated[@SystemTime>='${iso(aralik.bas)}' and @SystemTime<='${iso(aralik.bit)}']]]`;
}

const OLAY = /<Event[\s>][\s\S]*?<\/Event>/g;
const SAGLAYICI = /<Provider\b[^>]*?\sName=[\x22\x27]([^\x22\x27]+)[\x22\x27]/;
const KIMLIK = /<EventID\b[^>]*>(\d+)<\/EventID>/;
const ZAMAN = /<TimeCreated\b[^>]*?\sSystemTime=[\x22\x27]([^\x22\x27]+)[\x22\x27]/;
const veri = (olay: string, ad: string): string | undefined =>
  new RegExp(`<Data\\b[^>]*?\\sName=[\\x22\\x27]${ad}[\\x22\\x27][^>]*>([^<]*)</Data>`).exec(olay)?.[1];

/** Saat düzeltmesi bu kadar ileri sıçramışsa aradaki süre sistemin çalışmadığı süredir. */
const ASGARI_SICRAMA_MS = 60_000;
/** Donanım saatinden eşitleme (Kernel-General 1 `Reason`). */
const NEDEN_DONANIM_SAATI = "2";
/** Bayat damgalı dönüş olayı ile saat düzeltmesinin eski saati arasındaki en çok fark. */
const BITISIKLIK_MS = 5_000;

// Olay günlüğü saniyenin yedi basamağını yazar; ilk üçü yeter.
const zamanCoz = (s: string): number => Date.parse(s.trim().replace(/(\.\d{3})\d+/, "$1"));

/** XML'den tanınan güç olaylarını zaman sırasıyla çıkarır; tanınmayan ve bozuk olay atlanır. */
export function gucOlaylariCoz(xml: string): GucOlayi[] {
  const liste: GucOlayi[] = [];
  for (const e of xml.matchAll(OLAY)) {
    const olay = e[0];
    const saglayici = SAGLAYICI.exec(olay)?.[1];
    const kimlik = KIMLIK.exec(olay)?.[1];
    const zaman = ZAMAN.exec(olay)?.[1];
    if (saglayici === undefined || kimlik === undefined || zaman === undefined) continue;
    if (saglayici === SAGLAYICI_GENEL && kimlik === "1") {
      if (veri(olay, "Reason") !== NEDEN_DONANIM_SAATI) continue;
      const eskiMs = zamanCoz(veri(olay, "OldTime") ?? "");
      const yeniMs = zamanCoz(veri(olay, "NewTime") ?? "");
      if (!Number.isFinite(eskiMs) || !Number.isFinite(yeniMs) || yeniMs - eskiMs < ASGARI_SICRAMA_MS) continue;
      liste.push({ anMs: yeniMs, tur: "saat_duzeltme", eskiMs });
      continue;
    }
    const tur = OLAYLAR[`${saglayici}/${kimlik}`];
    if (tur === undefined) continue;
    const anMs = zamanCoz(zaman);
    if (!Number.isFinite(anMs)) continue;
    liste.push({ anMs, tur });
  }
  return liste.sort((x, y) => x.anMs - y.anMs);
}

/**
 * Boşluğun olaylarla kanıtlanan kısımlarını `uyku` ve `kapali` kayıtlarına çevirir.
 * Giriş olayı olmadan gelen açılış (beklenmedik kapanma) hiçbir şey kanıtlamaz: o aralık kayıtsız kalır.
 * Çıkış olayı olmayan giriş, boşluğun sonuna dek sürmüş sayılır (boşluk bitince örnek alındı ama sistem hâlâ
 * beklemede olabilir: modern beklemede süreçler ara ara çalışır).
 */
export function boslukSinifla(bosluk: ZamanAraligi, olaylar: readonly GucOlayi[]): PcHalKaydi[] {
  const kayitlar: PcHalKaydi[] = [];
  const yaz = (hal: "uyku" | "kapali", bas: number, bit: number): void => {
    const b = Math.max(bas, bosluk.bas);
    const s = Math.min(bit, bosluk.bit);
    if (s > b) kayitlar.push({ tip: "pc_hal", bas_ms: b, bit_ms: s, hal });
  };
  let asagi: { hal: "uyku" | "kapali"; bas: number } | null = null;
  let sonKapanan: { hal: "uyku" | "kapali"; bit: number } | null = null;
  for (const o of [...olaylar].sort((x, y) => x.anMs - y.anMs)) {
    if (o.tur === "saat_duzeltme") {
      const eski = o.eskiMs ?? o.anMs;
      if (asagi !== null) {
        yaz(asagi.hal, asagi.bas, o.anMs);
        sonKapanan = { hal: asagi.hal, bit: o.anMs };
        asagi = null;
      } else {
        // Dönüş olayı bayat saatle kapattıysa aynı hâl sürer; yoksa sıçramanın kendisi uykuyu kanıtlar.
        const hal: "uyku" | "kapali" =
          sonKapanan !== null && Math.abs(eski - sonKapanan.bit) <= BITISIKLIK_MS ? sonKapanan.hal : "uyku";
        yaz(hal, eski, o.anMs);
        sonKapanan = { hal, bit: o.anMs };
      }
      continue;
    }
    if (o.anMs > bosluk.bit) break;
    if (o.tur === "uyku_bas") {
      if (asagi === null) asagi = { hal: "uyku", bas: o.anMs };
    } else if (o.tur === "kapanis_bas") {
      if (asagi !== null && asagi.hal === "uyku") yaz("uyku", asagi.bas, o.anMs);
      if (asagi === null || asagi.hal === "uyku") asagi = { hal: "kapali", bas: o.anMs };
    } else if (asagi !== null) {
      yaz(asagi.hal, asagi.bas, o.anMs);
      sonKapanan = { hal: asagi.hal, bit: o.anMs };
      asagi = null;
    }
  }
  if (asagi !== null) yaz(asagi.hal, asagi.bas, bosluk.bit);
  // Bitişik aynı hâller tek kayıt olur.
  const birlesik: PcHalKaydi[] = [];
  for (const k of kayitlar.sort((x, y) => x.bas_ms - y.bas_ms)) {
    const son = birlesik[birlesik.length - 1];
    if (son !== undefined && son.hal === k.hal && k.bas_ms - son.bit_ms <= BITISIKLIK_MS) {
      birlesik[birlesik.length - 1] = { ...son, bit_ms: Math.max(son.bit_ms, k.bit_ms) };
    } else birlesik.push(k);
  }
  return birlesik;
}
