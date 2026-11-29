// Kulis PC gözleminin işletim komutları (KULIS-KAYNAKLAR.md §5.2 "İşletim"):
//   eren kulis durum             kaynak anahtarı, yoklayıcı, son kayıt, bekleyen kayıt sayısı (içerik göstermez)
//   eren kulis pc ac [--basliksiz] | eren kulis pc kapat
//                                PC kullanımı anahtarı; telefondaki anahtar kanalla (K4) gelene dek yerel karşılığı
// Deneme (yalnız doğrudan; canlı veri kökünde çalışmaz):
//   node kurulum/kulis.ts kos --veri-koku <mutlak klasör> [--sure <sn>]
import { isAbsolute, join } from "node:path";
import { kulisDisKur, kulisDiskiKur } from "../server/src/kulis-dis.ts";
import { bekleyenSayisi, durumCoz } from "../server/src/kulis-gunluk.ts";
import { KULIS_AYAR_DOSYASI, KULIS_DURUM_DOSYASI, KULIS_GUNLUK_DIZINI, KULIS_KLASORU } from "../server/src/kulis-tipler.ts";
import { kulisAyariCoz, kulisAyariYaz, kulisKur } from "../server/src/kulis.ts";
import type { KulisDurumu } from "../server/src/kulis-gunluk.ts";
import type { KulisAyari, KulisDiski } from "../server/src/kulis-tipler.ts";
import { ayniYolMu, veriKoku } from "./ortam.ts";
import type { Ortam } from "./ortam.ts";

export const KULIS_YARDIM = `Kullanım: eren kulis <komut>
  durum                 PC gözleminin durumu: anahtar, yoklayıcı, son kayıt, bekleyen kayıt (içerik göstermez)
  pc ac [--basliksiz]   PC kullanımını toplamayı açar (--basliksiz: video ve müzik adları saklanmaz)
  pc kapat              toplamayı kapatır (servis en geç 1 dakikada uygular)`;

/** Yoklayıcının son nabzı bundan eskiyse "durmuş görünüyor" denir (durum dakikada bir yazılır). */
const NABIZ_BAYAT_MS = 150_000;

const sure = (ms: number): string => {
  const sn = Math.max(0, Math.round(ms / 1000));
  if (sn < 90) return `${sn} sn`;
  const dk = Math.round(sn / 60);
  if (dk < 90) return `${dk} dk`;
  const sa = Math.floor(dk / 60);
  if (sa < 48) return `${sa} sa ${dk % 60} dk`;
  return `${Math.floor(sa / 24)} gün ${sa % 24} sa`;
};

/** Durum dökümü. Yalnız sayı, an ve anahtar durumu: uygulama adı, site, başlık ya da kayıt içeriği YOK. */
export function durumSatirlari(g: {
  kok: string;
  ayar: KulisAyari;
  durum: KulisDurumu | null;
  gunDosyasi: number;
  simdiMs: number;
}): string[] {
  const { ayar, durum: d, simdiMs } = g;
  const satirlar = [`Kulis PC gözlemi (${g.kok})`];
  satirlar.push(
    `  PC kullanımı : ${ayar.pc.acik ? `açık (video ve müzik adları ${ayar.pc.basliklar ? "saklanıyor" : "saklanmıyor"})` : "kapalı (hiçbir şey toplanmıyor)"}`,
  );
  if (d === null) {
    satirlar.push("  Günlük       : yok (henüz hiç kayıt yazılmadı)");
    return satirlar;
  }
  const nabiz = d.pc.son_ornek_ms;
  let yoklayici: string;
  if (!d.pc.calisiyor) yoklayici = "çalışmıyor";
  else if (nabiz === null) yoklayici = "başlatıldı, henüz nabız yok";
  else if (simdiMs - nabiz <= NABIZ_BAYAT_MS) yoklayici = `çalışıyor (son nabız ${sure(simdiMs - nabiz)} önce)`;
  else yoklayici = `durmuş görünüyor (son nabız ${sure(simdiMs - nabiz)} önce)`;
  satirlar.push(`  Yoklayıcı    : ${yoklayici}`);
  satirlar.push(
    `  Son kayıt    : ${d.son_kayit_ms === null ? "yok" : `${sure(simdiMs - d.son_kayit_ms)} önce (sıra ${d.sira})`}`,
  );
  const teslim = d.teslim[d.teslim.length - 1];
  satirlar.push(`  Bekleyen     : ${bekleyenSayisi(d)} kayıt (telefon henüz teslim almadı)`);
  satirlar.push(
    `  Teslim       : ${teslim === undefined ? "telefon hiç teslim almadı" : `sıra ${teslim.sira}, ${sure(simdiMs - teslim.an_ms)} önce`}`,
  );
  satirlar.push(`  Günlük       : kimlik ${d.gunluk_id.slice(0, 8)}, ${g.gunDosyasi} gün dosyası`);
  return satirlar;
}

export interface KulisKomutBaglari {
  disk: KulisDiski;
  kok: string;
  simdiMs: () => number;
  yaz: (satir: string) => void;
  hata: (satir: string) => void;
}

export async function kulisKomutu(args: readonly string[], b: KulisKomutBaglari): Promise<number> {
  const [komut, ...geri] = args;
  if (komut === "durum" && geri.length === 0) {
    const ayar = kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI));
    const durum = durumCoz(await b.disk.oku(KULIS_DURUM_DOSYASI));
    const gunDosyasi = (await b.disk.listele(KULIS_GUNLUK_DIZINI)).filter((ad) => ad.endsWith(".jsonl")).length;
    for (const s of durumSatirlari({ kok: b.kok, ayar, durum, gunDosyasi, simdiMs: b.simdiMs() })) b.yaz(s);
    return 0;
  }
  if (komut === "pc" && (geri[0] === "ac" || geri[0] === "kapat")) {
    const secenekler = geri.slice(1);
    const bilinmeyen = secenekler.find((s) => s !== "--basliksiz");
    if (bilinmeyen !== undefined || (geri[0] === "kapat" && secenekler.length > 0)) {
      b.hata(`Bilinmeyen seçenek: ${bilinmeyen ?? secenekler[0]}\n${KULIS_YARDIM}`);
      return 2;
    }
    const onceki = kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI));
    const yeni: KulisAyari =
      geri[0] === "ac"
        ? { pc: { acik: true, basliklar: !secenekler.includes("--basliksiz") } }
        : { pc: { acik: false, basliklar: onceki.pc.basliklar } };
    await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz(yeni));
    b.yaz(
      yeni.pc.acik
        ? `PC kullanımı açıldı (video ve müzik adları ${yeni.pc.basliklar ? "saklanır" : "saklanmaz"}). Servis en geç 1 dakika içinde yoklayıcıyı başlatır; ham pencere başlığı diske yazılmaz.`
        : "PC kullanımı kapatıldı. Servis en geç 1 dakika içinde yoklayıcıyı durdurur; yazılmış kayıtlar ömür kuralıyla silinir.",
    );
    return 0;
  }
  if (komut === undefined || komut === "yardim" || komut === "-h" || komut === "--help") {
    b.yaz(KULIS_YARDIM);
    return 0;
  }
  b.hata(`Bilinmeyen komut: kulis ${args.join(" ")}\n${KULIS_YARDIM}`);
  return 2;
}

/** `eren kulis ...`: veri kökü ortamdan (ortam.ts). */
export const kulisKomutuCalistir = (args: readonly string[], ortam: Ortam = process.env): Promise<number> => {
  const kok = join(veriKoku(ortam), KULIS_KLASORU);
  return kulisKomutu(args, {
    disk: kulisDiskiKur(kok),
    kok,
    simdiMs: () => Date.now(),
    yaz: (s) => console.log(s),
    hata: (s) => console.error(s),
  });
};

// Deneme koşusu: yoklayıcıyı ve günlüğü servis olmadan, verilen ayrı veri kökünde çalıştırır. Servisin kendi
// kökünde çalışmaz (orada servis toplar; iki yazar aynı günlüğü bozar).
const kos = async (args: readonly string[]): Promise<number> => {
  const deger = (ad: string): string | undefined => {
    const i = args.indexOf(ad);
    return i >= 0 ? args[i + 1] : undefined;
  };
  const kok = deger("--veri-koku");
  const sureSn = Number(deger("--sure") ?? "0");
  if (kok === undefined || !isAbsolute(kok) || !Number.isFinite(sureSn) || sureSn < 0) {
    console.error("Kullanım: node kurulum/kulis.ts kos --veri-koku <mutlak klasör> [--sure <sn>]");
    return 2;
  }
  let canli: string | null = null;
  try {
    canli = veriKoku(process.env);
  } catch {
    // ortam geçersizse canlı kök yoktur
  }
  if (canli !== null && ayniYolMu(canli, kok)) {
    console.error("kulis kos: bu, servisin veri kökü. Deneme ayrı bir klasörde yapılır.");
    return 2;
  }
  const yaz = (seviye: string) => (modul: string, olay: string, alanlar?: Record<string, unknown>) =>
    console.log(JSON.stringify({ ts_ms: Date.now(), seviye, modul, olay, ...alanlar }));
  const dis = kulisDisKur({ veriKoku: kok, ortam: process.env });
  await dis.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz({ pc: { acik: true, basliklar: !args.includes("--basliksiz") } }));
  const kulis = kulisKur({
    ...dis,
    saat: { simdiMs: () => Date.now() },
    zamanlayici: {
      herAralik: (ms, f) => {
        const z = setInterval(f, ms);
        return () => clearInterval(z);
      },
      sonra: (ms, f) => {
        const z = setTimeout(f, ms);
        return () => clearTimeout(z);
      },
    },
    gunluk: { bilgi: yaz("bilgi"), uyari: yaz("uyari"), hata: yaz("hata") },
  });
  await kulis.baslat();
  await new Promise<void>((coz) => {
    process.once("SIGINT", () => coz());
    if (sureSn > 0) setTimeout(coz, sureSn * 1000);
  });
  await kulis.kapat();
  return 0;
};

if (import.meta.main) {
  const [komut, ...geri] = process.argv.slice(2);
  try {
    process.exitCode = komut === "kos" ? await kos(geri) : await kulisKomutuCalistir(process.argv.slice(2));
  } catch (e) {
    console.error(`kulis: ${e instanceof Error ? e.message : String(e)}`);
    process.exitCode = 1;
  }
  // Yoklayıcı durdurulduktan sonra açık tutamak kalmasın.
  if (komut === "kos") process.exit(process.exitCode ?? 0);
}
