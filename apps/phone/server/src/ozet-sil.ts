/**
 * `eren ozet sil [--hepsi]` (Ezber Z12; `docs/OZET.md` "Silme", EZBER.md §5.4, §5.7). Kurulu sürümden çalışır
 * (`kurulum/eren.ts` `eren eslestir` düzeniyle): servis çalışsa da çalışmasa da `<veri kökü>\ozet\` altındaki her
 * cihaz alanında kanalın `sil`'iyle aynı işi yapar: özetler, notlar, yarım yazımlar, okuma oturumlarının (varsa)
 * dökümleri; süren okuma notunu yazamaz. `--hepsi`: `durum.json` (anahtar, sayaçlar) dahil bütün alanlar gider;
 * telefon sonraki bağlantıda anahtarını yeniden yollar (rıza telefondan geri gelir) ve aylık sayaç sıfırlanır.
 *
 * Servis aynı anda çalışıyorsa iki süreç aynı dosyalara dokunur: silme işareti önce yazılır, servis her işte
 * durumu diskten taze okur. Yarışta kalan olursa diye silme bittikten sonra alanlar yeniden taranır ve en çok üç
 * kez tekrarlanır. Çıktıya yalnız sayılar yazılır.
 */
import win32 from "node:path/win32";
import { ozetDiskiKur, transkriptKur } from "./dis-dunya.ts";
import { OZET_KLASORU, ozetDeposuKur } from "./ozet-depo.ts";
import { veriKokuCoz } from "./veri-koku.ts";
import type { OzetDiski } from "./sozlesme.ts";

const KALINTI = /^(?:gelen|notlar\.jsonl)$/;

/** Bir alanda özet ya da not kaldı mı. */
const kalanVarMi = async (disk: OzetDiski): Promise<boolean> => {
  for (const alan of await disk.listele([])) {
    if (!/^c[0-9a-f]{32}$/.test(alan)) continue;
    for (const ad of await disk.listele([alan])) {
      if (!KALINTI.test(ad)) continue;
      if (ad === "notlar.jsonl" || (await disk.listele([alan, ad])).length > 0) return true;
    }
  }
  return false;
};

export const ozetSilCalistir = async (
  g: { disk: OzetDiski; transkript: Parameters<typeof ozetDeposuKur>[0]["transkript"]; hepsi: boolean; yaz: (s: string) => void },
): Promise<number> => {
  const sessiz = { bilgi: () => undefined, uyari: () => undefined, hata: () => undefined };
  const depo = ozetDeposuKur({
    disk: g.disk,
    saat: { simdiMs: () => Date.now() },
    zamanlayici: { herAralik: () => () => undefined },
    gunluk: sessiz as never,
    // Bakım çağrılmaz: eşleşme bilgisi gerekmez.
    eslesmisMi: () => true,
    saglayici: "-",
    ...(g.transkript !== undefined && { transkript: g.transkript }),
  });
  let alan = 0;
  for (let tur = 0; tur < 3; tur += 1) {
    alan = Math.max(alan, await depo.tumunuSil(g.hepsi));
    if (!(await kalanVarMi(g.disk))) {
      g.yaz(`PC'deki özet alanı temizlendi (${alan} cihaz alanı${g.hepsi ? ", durum dosyaları dahil" : ""}).`);
      g.yaz("Model sağlayıcısına okuma sırasında ulaşmış olanı bu komut geri alamaz.");
      return 0;
    }
  }
  g.yaz("Silme sonrası hâlâ özet ya da not var (servis aynı anda yazıyor olabilir); komutu yeniden çalıştırın.");
  return 1;
};

if (import.meta.main) {
  const args = process.argv.slice(2);
  const bilinmeyen = args.find((a) => a !== "--hepsi");
  if (bilinmeyen !== undefined) {
    console.error("Kullanım: eren ozet sil [--hepsi]");
    process.exitCode = 2;
  } else {
    const kok = veriKokuCoz(process.env);
    const profil = process.env.USERPROFILE;
    if (!kok.ok || profil === undefined || !win32.isAbsolute(profil)) {
      console.error("eren ozet sil: veri kökü ya da USERPROFILE çözülemedi.");
      process.exitCode = 1;
    } else {
      process.exitCode = await ozetSilCalistir({
        disk: ozetDiskiKur(win32.join(kok.kok, OZET_KLASORU)),
        transkript: transkriptKur(win32.join(profil, ".claude", "projects")),
        hepsi: args.includes("--hepsi"),
        yaz: (s) => console.log(s),
      });
    }
  }
}
