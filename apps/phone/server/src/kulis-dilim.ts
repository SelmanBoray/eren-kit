/**
 * Kulis PC gözlemi: dilim üretimi (KULIS-KAYNAKLAR.md §4.3, §5.1, §5.2). Saf durum makinesi: yoklayıcının
 * örnekleri zamanıyla girer, yazılacak kayıtlar (`pc_dilim`, `pc_hal`) çıkar. Saat ve dosya yoktur.
 *
 * Kurallar:
 * - Aynı kimlikli ardışık örnekler tek dilimdir; kimlik değişince dilim o an biter.
 * - Girdi `bostaEsikMs` kadar yoksa dilim son girdi anında biter. Video, müzik ve oyunda bu kesme yoktur;
 *   dilim kilit, boşluk ya da `medyaSinirMs` girdisizlikle biter.
 * - Kilitliyken ve öndeki pencere yokken dilim üretilmez.
 * - İki örnek arası `nabizKopmaMs`'ten uzunsa açık olan her şey son örnek anında kapanır ve aralık `bosluk`
 *   olarak döner (çağıran olay günlüğünden sınıflar; sınıflanamayan aralık kayıtsız kalır).
 * - Açık dilim ve hâl en çok `kesmeMs` aralıkla kesilip verilir; telefon bitişik parçaları birleştirir.
 */
import { KULIS_SABITLERI } from "./kulis-tipler.ts";
import { bostaKesmesizMi, dilimKimligi, kilitSureciMi, kimlikAnahtari } from "./kulis-tur.ts";
import type { DilimKimligi, KulisKayit, KulisKurallari, KulisOrnek, ZamanAraligi } from "./kulis-tipler.ts";

export interface DilimAyari {
  readonly bostaEsikMs: number;
  readonly medyaSinirMs: number;
  readonly kesmeMs: number;
  readonly nabizKopmaMs: number;
  readonly penceresizKilitMs: number;
}

export const VARSAYILAN_DILIM_AYARI: DilimAyari = {
  bostaEsikMs: KULIS_SABITLERI.BOSTA_ESIK_MS,
  medyaSinirMs: KULIS_SABITLERI.MEDYA_SINIR_MS,
  kesmeMs: KULIS_SABITLERI.KESME_MS,
  nabizKopmaMs: KULIS_SABITLERI.NABIZ_KOPMA_MS,
  penceresizKilitMs: KULIS_SABITLERI.PENCERESIZ_KILIT_MS,
};

export interface OrnekSonucu {
  readonly kayitlar: readonly KulisKayit[];
  /** Bu örnekten önceki nabız boşluğu; yoksa `null`. */
  readonly bosluk: ZamanAraligi | null;
}

export interface DilimMakinesi {
  ornek(t: number, o: KulisOrnek, kurallar: KulisKurallari): OrnekSonucu;
  /** Açık dilimi ve hâli son doğrulanan anda kapatır (durma ve kapanış). */
  kapat(): readonly KulisKayit[];
  /** Şimdi kapatılsaydı yazılacak kayıtlar; durumu değiştirmez (çökmeye karşı denetim noktası). */
  acikKayitlar(): readonly KulisKayit[];
  sonOrnekMs(): number | null;
}

interface AcikDilim {
  readonly kimlik: DilimKimligi;
  readonly anahtar: string;
  bas: number;
  /** Dilimin doğrulandığı son an. */
  bit: number;
}

interface AcikHal {
  readonly hal: "izlendi" | "kilitli";
  bas: number;
}

/**
 * @param sonOrnekMs önceki çalışmanın son örnek anı; verilirse ilk örnek onunla arasındaki boşluğu bildirir.
 */
export function dilimMakinesiKur(a: DilimAyari = VARSAYILAN_DILIM_AYARI, sonOrnekMs: number | null = null): DilimMakinesi {
  let sonT: number | null = sonOrnekMs;
  let hal: AcikHal | null = null;
  let dilim: AcikDilim | null = null;
  let penceresizBas: number | null = null;
  let bostaydi = false;

  const dilimKaydi = (d: AcikDilim): KulisKayit | null =>
    d.bit > d.bas ? { tip: "pc_dilim", bas_ms: d.bas, bit_ms: d.bit, ...d.kimlik } : null;
  const halKaydi = (h: AcikHal, bit: number): KulisKayit | null =>
    bit > h.bas ? { tip: "pc_hal", bas_ms: h.bas, bit_ms: bit, hal: h.hal } : null;

  const acikKayitlar = (): KulisKayit[] => {
    const liste: KulisKayit[] = [];
    const d = dilim === null ? null : dilimKaydi(dilim);
    if (d !== null) liste.push(d);
    const h = hal === null || sonT === null ? null : halKaydi(hal, sonT);
    if (h !== null) liste.push(h);
    return liste;
  };

  const kapat = (): KulisKayit[] => {
    const liste = acikKayitlar();
    dilim = null;
    hal = null;
    penceresizBas = null;
    bostaydi = false;
    return liste;
  };

  return {
    ornek(an, o, kurallar) {
      // Saatin küçük geri adımı (eşitleme, uykuya girerken düzeltme) akışı bölmez.
      const t = sonT !== null && an < sonT && sonT - an <= a.nabizKopmaMs ? sonT : an;
      const kayitlar: KulisKayit[] = [];
      const ekle = (k: KulisKayit | null): void => {
        if (k !== null) kayitlar.push(k);
      };
      let bosluk: ZamanAraligi | null = null;
      // Nabız koptu (uyku, kapanış, donma) ya da saat geri gitti: eldeki her şey son örnek anında kapanır.
      if (sonT !== null && (t - sonT > a.nabizKopmaMs || t < sonT)) {
        kayitlar.push(...kapat());
        if (t > sonT) bosluk = { bas: sonT, bit: t };
      }
      const oncekiT = sonT;
      sonT = t;

      if (o.pencere) penceresizBas = null;
      else if (penceresizBas === null) penceresizBas = t;
      const kilitli =
        o.kilit === true ||
        (o.pencere && kilitSureciMi(o.exe)) ||
        (o.kilit === null && penceresizBas !== null && t - penceresizBas >= a.penceresizKilitMs);
      const yeniHal = kilitli ? "kilitli" : "izlendi";
      if (hal === null) {
        hal = { hal: yeniHal, bas: t };
      } else if (hal.hal !== yeniHal) {
        ekle(halKaydi(hal, t));
        hal = { hal: yeniHal, bas: t };
      } else if (t - hal.bas >= a.kesmeMs) {
        ekle(halKaydi(hal, t));
        hal.bas = t;
      }

      const kimlik = kilitli ? null : dilimKimligi(o, kurallar);
      const anahtar = kimlik === null ? null : kimlikAnahtari(kimlik);
      if (dilim !== null && anahtar !== dilim.anahtar) {
        dilim.bit = t;
        ekle(dilimKaydi(dilim));
        dilim = null;
      }
      if (kimlik === null || anahtar === null) {
        bostaydi = false;
        return { kayitlar, bosluk };
      }

      const muaf = bostaKesmesizMi(kimlik.tur);
      const esik = muaf ? a.medyaSinirMs : a.bostaEsikMs;
      const sonGirdi = o.bostaMs === null ? t : t - o.bostaMs;
      if (o.bostaMs !== null && o.bostaMs >= esik) {
        if (dilim !== null) {
          // Olağan dilim son girdi anında, kesmesiz dilim sınırın dolduğu anda biter.
          dilim.bit = Math.min(t, Math.max(dilim.bas, muaf ? sonGirdi + esik : sonGirdi));
          ekle(dilimKaydi(dilim));
          dilim = null;
        }
        bostaydi = true;
        return { kayitlar, bosluk };
      }

      if (dilim === null) {
        // Boştan dönüş: kullanıcı iki örnek arasında döndü, dilim dönüş anında başlar.
        const bas = bostaydi ? Math.min(t, Math.max(sonGirdi, oncekiT ?? t)) : t;
        dilim = { kimlik, anahtar, bas, bit: t };
      } else {
        dilim.bit = t;
      }
      bostaydi = false;
      if (t - dilim.bas >= a.kesmeMs) {
        // Kesme: olağan dilimde son girdiden sonrası henüz kesin değil (boşta kesmesi geri alabilir), açık kalır.
        const bit = muaf ? t : Math.min(t, Math.max(sonGirdi, dilim.bas));
        if (bit > dilim.bas) {
          kayitlar.push({ tip: "pc_dilim", bas_ms: dilim.bas, bit_ms: bit, ...dilim.kimlik });
          dilim.bas = bit;
        }
      }
      return { kayitlar, bosluk };
    },
    kapat() {
      const liste = kapat();
      return liste;
    },
    acikKayitlar,
    sonOrnekMs: () => sonT,
  };
}
