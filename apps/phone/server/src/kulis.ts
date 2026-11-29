/**
 * Kulis PC gözlemi: yoklayıcıyı yöneten modül (KULIS-KAYNAKLAR.md §4.3, §5.1, §5.2).
 *
 * - `kulis\ayar.json` yoksa ya da PC anahtarı kapalıysa hiçbir şey toplanmaz, yoklayıcı başlamaz, dosya
 *   oluşmaz (§4.3 [K]). Ayar dakikada bir yeniden okunur: anahtar servis yeniden başlamadan açılıp kapanır.
 * - Yoklayıcının her satırı bellekte çözülür, kurallardan geçer; diske yalnız türetilmiş kayıt gider. Ham
 *   başlık bu modülden dışarı çıkmaz: günlüğe, durum dosyasına ve servis günlüğüne yazılmaz.
 * - Yoklayıcı ölürse artan beklemeyle yeniden başlatılır; iki dakika susarsa öldürülüp yeniden başlatılır.
 * - Dakikada bir denetim noktası yazılır: servis öldürülse de (Windows kapanışı) kayıp en çok bir dakikadır.
 * - Hiçbir yol atmaz: bu modülün hatası servisi düşürmez, yalnız `kulis` olayı olarak günlüğe düşer.
 */
import { dilimMakinesiKur, VARSAYILAN_DILIM_AYARI } from "./kulis-dilim.ts";
import { boslukSinifla, GUC_AZAMI_BOSLUK_MS, GUC_GERIYE_BAKIS_MS, gucOlaylariCoz } from "./kulis-guc.ts";
import { durumCoz, kulisGunluguKur } from "./kulis-gunluk.ts";
import { KULIS_AYAR_DOSYASI, KULIS_DURUM_DOSYASI, KULIS_GUNLUK_DIZINI, KULIS_SABITLERI } from "./kulis-tipler.ts";
import { ornekCoz } from "./kulis-tur.ts";
import type { DilimMakinesi } from "./kulis-dilim.ts";
import type {
  KulisAyari,
  KulisFabrikasi,
  KulisKayit,
  KulisKurallari,
  YoklayiciSureci,
  ZamanAraligi,
} from "./kulis-tipler.ts";
import type { GunlukAlanlari, IptalEt } from "./sozlesme.ts";

const MODUL = "kulis";
const DAKIKA_MS = 60_000;
/** Temizlik bu kadar dakikada bir koşar. */
const TEMIZLIK_DAKIKA = 60;
const YENIDEN_ILK_MS = 5_000;
const YENIDEN_AZAMI_MS = 5 * 60_000;
/** Bu kadar sorunsuz çalışan yoklayıcının yeniden başlatma sayacı sıfırlanır. */
const SAGLAM_MS = 60_000;
/** İşlenmeyi bekleyen en çok örnek (5 saniyede bir örnekle 40 dakikadan fazlası); aşan örnek atılır. */
const AZAMI_BEKLEYEN_ORNEK = 500;

export const KULIS_KAPALI: KulisAyari = { pc: { acik: false, basliklar: true } };

/** `ayar.json` içeriği; yoksa ya da bozuksa her şey kapalı. `basliklar` verilmezse açıktır (§9 soru 5). */
export function kulisAyariCoz(icerik: string | null): KulisAyari {
  if (icerik === null) return KULIS_KAPALI;
  try {
    const j: unknown = JSON.parse(icerik);
    if (typeof j !== "object" || j === null) return KULIS_KAPALI;
    const pc = (j as Record<string, unknown>)["pc"];
    if (typeof pc !== "object" || pc === null) return KULIS_KAPALI;
    const p = pc as Record<string, unknown>;
    return { pc: { acik: p["acik"] === true, basliklar: p["basliklar"] !== false } };
  } catch {
    return KULIS_KAPALI;
  }
}

export const kulisAyariYaz = (a: KulisAyari): string =>
  `${JSON.stringify({ pc: { acik: a.pc.acik, basliklar: a.pc.basliklar } }, null, 2)}\n`;

/** Denetim noktasındaki kayıtları, günlüğe zaten yazılmış kısımla çakışmayacak biçimde kırpar. */
export function denetimNoktasiniKirp(
  acik: readonly KulisKayit[],
  bitisler: { readonly dilim: number; readonly hal: number },
): KulisKayit[] {
  const liste: KulisKayit[] = [];
  for (const k of acik) {
    const bas = Math.max(k.bas_ms, k.tip === "pc_dilim" ? bitisler.dilim : bitisler.hal);
    if (k.bit_ms > bas) liste.push({ ...k, bas_ms: bas });
  }
  return liste;
}

export const kulisKur: KulisFabrikasi = (b) => {
  const gunlugu = kulisGunluguKur({ disk: b.disk, rastgeleKimlik: b.rastgeleKimlik });
  let ayar: KulisAyari = KULIS_KAPALI;
  /** Kapalıyken durum dosyasındaki PC izi bir kez denetlenir; her açılış bayrağı indirir. */
  let kapaliDenetlendi = false;
  /** PC kaynağı açıkken doludur. */
  let makine: DilimMakinesi | null = null;
  let surec: YoklayiciSureci | null = null;
  let yenidenIptal: IptalEt | null = null;
  let dakikaIptal: IptalEt | null = null;
  let yenidenSayisi = 0;
  let baslatmaMs = 0;
  let sonSatirMs = 0;
  let sessizDakika = 0;
  let bozukSatir = 0;
  let dakika = 0;
  let bekleyenOrnek = 0;
  let dusmeBildirildi = false;
  let kapandi = false;
  let kuyruk: Promise<void> = Promise.resolve();

  const hataAlanlari = (e: unknown): GunlukAlanlari => {
    // Hata iletisi yol ve dosya adı taşıyabilir: yalnız kapalı küme değeri (hata kodu ya da sınıf adı).
    const h = e as { code?: unknown; name?: unknown } | null;
    const tur = typeof h?.code === "string" ? h.code : typeof h?.name === "string" ? h.name : "bilinmiyor";
    return { hata_turu: tur.slice(0, 40) };
  };

  /** Bütün işler tek sırada koşar; hata sırayı koparmaz. */
  const sirala = (olay: string, f: () => Promise<void>): Promise<void> => {
    kuyruk = kuyruk.then(f).catch((e: unknown) => {
      try {
        b.gunluk.hata(MODUL, olay, hataAlanlari(e));
      } catch {
        // günlük de bozuksa sessiz
      }
    });
    return kuyruk;
  };

  const kurallar = (): KulisKurallari => ({ basliklar: ayar.pc.basliklar, projeler: [] });

  /**
   * Günlüğü diskten yeniden okur. Yalnız yoklayıcı çalışmıyorken çağrılır: kapalıyken bellekteki dizine
   * güvenilmez (kullanıcı günlüğü elle silmiş olabilir).
   */
  const gunluguYukle = async (): Promise<void> => {
    const sonuc = await gunlugu.yukle();
    if (sonuc === "yeniden_kuruldu") {
      const d = gunlugu.durum();
      b.gunluk.uyari(MODUL, "gunluk_yeniden_kuruldu", { gun_dosyasi: Object.keys(d.dosyalar).length, sira: d.sira });
    }
  };

  /**
   * Anahtar kapalıyken durum dosyasında PC izi kalmaz. Servis çökmüşken (ya da kapalıyken) anahtar kapatıldıysa
   * eski denetim noktası (uygulama adı, medya başlığı) orada durur: açıkken toplandığı için günlüğe geçer (ömür
   * kurallarına girer), durum boşaltılır; son nabız da silinir (kapalı kalınan aralık sonradan sınıflanmaz).
   */
  const kapaliArtigiKapat = async (simdiMs: number): Promise<void> => {
    if (kapaliDenetlendi) return;
    const diskteki = durumCoz(await b.disk.oku(KULIS_DURUM_DOSYASI));
    if (diskteki !== null && (diskteki.pc.calisiyor || diskteki.pc.son_ornek_ms !== null || diskteki.pc.acik.length > 0)) {
      await gunluguYukle();
      const kurtarilan = denetimNoktasiniKirp(gunlugu.durum().pc.acik, gunlugu.sonBitisler());
      if (kurtarilan.length > 0) await gunlugu.ekle(kurtarilan, simdiMs);
      await gunlugu.pcDurumuYaz({ calisiyor: false, son_ornek_ms: null, acik: [] });
      b.gunluk.bilgi(MODUL, "pc_artigi_kapandi", { kurtarilan: kurtarilan.length });
    }
    kapaliDenetlendi = true;
  };

  const boslukIsle = async (bosluk: ZamanAraligi, simdiMs: number): Promise<void> => {
    const sureSn = Math.round((bosluk.bit - bosluk.bas) / 1000);
    if (bosluk.bit - bosluk.bas > GUC_AZAMI_BOSLUK_MS) {
      b.gunluk.bilgi(MODUL, "bosluk", { sure_sn: sureSn, siniflandi: false, neden: "cok_uzun" });
      return;
    }
    const xml = await b.olayGunlugu.gucOlaylari({ bas: bosluk.bas - GUC_GERIYE_BAKIS_MS, bit: bosluk.bit + DAKIKA_MS });
    if (xml === null) {
      b.gunluk.uyari(MODUL, "bosluk", { sure_sn: sureSn, siniflandi: false, neden: "olay_gunlugu_okunamadi" });
      return;
    }
    const kayitlar = boslukSinifla(bosluk, gucOlaylariCoz(xml));
    let uyku = 0;
    let kapali = 0;
    for (const k of kayitlar) {
      if (k.hal === "uyku") uyku += k.bit_ms - k.bas_ms;
      else kapali += k.bit_ms - k.bas_ms;
    }
    await gunlugu.ekle(kayitlar, simdiMs);
    b.gunluk.bilgi(MODUL, "bosluk", {
      sure_sn: sureSn,
      siniflandi: kayitlar.length > 0,
      uyku_sn: Math.round(uyku / 1000),
      kapali_sn: Math.round(kapali / 1000),
    });
  };

  const satirGeldi = (satir: string, kaynak: YoklayiciSureci | null): void => {
    // Disk takılırsa bekleyen örnekler (her biri ham başlık taşır) servisin belleğinde birikmesin.
    if (bekleyenOrnek >= AZAMI_BEKLEYEN_ORNEK) {
      if (!dusmeBildirildi) b.gunluk.uyari(MODUL, "ornek_dustu", { bekleyen: bekleyenOrnek });
      dusmeBildirildi = true;
      return;
    }
    bekleyenOrnek += 1;
    const t = b.saat.simdiMs();
    void sirala("ornek_hatasi", async () => {
      bekleyenOrnek -= 1;
      if (bekleyenOrnek === 0) dusmeBildirildi = false;
      // Durdurulmuş yoklayıcının borudaki son satırları sayılmaz.
      if (makine === null || kaynak !== surec) return;
      const o = ornekCoz(satir);
      if (o === null) {
        bozukSatir += 1;
        return;
      }
      sonSatirMs = t;
      if (yenidenSayisi > 0 && t - baslatmaMs > SAGLAM_MS) yenidenSayisi = 0;
      const sonuc = makine.ornek(t, o, kurallar());
      if (sonuc.kayitlar.length > 0) await gunlugu.ekle(sonuc.kayitlar, t);
      if (sonuc.bosluk !== null) await boslukIsle(sonuc.bosluk, t);
    });
  };

  const yenidenPlanla = (): void => {
    if (kapandi || makine === null || yenidenIptal !== null) return;
    const bekle = Math.min(YENIDEN_ILK_MS * 2 ** Math.min(yenidenSayisi, 10), YENIDEN_AZAMI_MS);
    yenidenSayisi += 1;
    yenidenIptal = b.zamanlayici.sonra(bekle, () => {
      yenidenIptal = null;
      void sirala("yoklayici_baslatma_hatasi", async () => yoklayiciBaslat());
    });
  };

  const yoklayiciBaslat = (): void => {
    if (kapandi || makine === null || surec !== null) return;
    baslatmaMs = b.saat.simdiMs();
    sessizDakika = 0;
    // Geri çağrılar hangi sürece ait olduklarını bilir: eski sürecin geç gelen çıkışı yenisini etkilemez.
    const tutucu: { s: YoklayiciSureci | null } = { s: null };
    try {
      tutucu.s = b.yoklayici.baslat({
        aralikMs: KULIS_SABITLERI.ARALIK_MS,
        satir: (satir) => satirGeldi(satir, tutucu.s),
        cikis: () => {
          if (tutucu.s === null || surec !== tutucu.s) return;
          surec = null;
          if (kapandi || makine === null) return;
          b.gunluk.uyari(MODUL, "yoklayici_cikti", { yeniden: yenidenSayisi, bozuk_satir: bozukSatir });
          yenidenPlanla();
        },
      });
      surec = tutucu.s;
      b.gunluk.bilgi(MODUL, "yoklayici_basladi", { yeniden: yenidenSayisi });
    } catch (e) {
      b.gunluk.hata(MODUL, "yoklayici_baslatilamadi", hataAlanlari(e));
      yenidenPlanla();
    }
  };

  const pcBaslat = async (simdiMs: number): Promise<void> => {
    kapaliDenetlendi = false;
    await gunluguYukle();
    const pc = gunlugu.durum().pc;
    // Önceki çalışma kapanamadan bittiyse (çökme, Windows kapanışı) denetim noktası günlüğe geçer.
    const kurtarilan = denetimNoktasiniKirp(pc.acik, gunlugu.sonBitisler());
    if (kurtarilan.length > 0) await gunlugu.ekle(kurtarilan, simdiMs);
    makine = dilimMakinesiKur(VARSAYILAN_DILIM_AYARI, pc.son_ornek_ms);
    await gunlugu.pcDurumuYaz({ calisiyor: true, son_ornek_ms: pc.son_ornek_ms, acik: [] });
    b.gunluk.bilgi(MODUL, "pc_acildi", { kurtarilan: kurtarilan.length, basliklar: ayar.pc.basliklar });
    yoklayiciBaslat();
  };

  /** @param devreDisi kullanıcı kaynağı kapattı: o andan sonrası için hiçbir şey kaydedilmez, boşluk sınıflanmaz. */
  const pcDurdur = async (simdiMs: number, devreDisi: boolean): Promise<void> => {
    const m = makine;
    if (m === null) return;
    makine = null;
    yenidenIptal?.();
    yenidenIptal = null;
    const s = surec;
    surec = null;
    try {
      s?.durdur();
    } catch {
      // süreç zaten gitmiş olabilir
    }
    const sonOrnek = m.sonOrnekMs();
    await gunlugu.ekle(m.kapat(), simdiMs);
    await gunlugu.pcDurumuYaz({ calisiyor: false, son_ornek_ms: devreDisi ? null : sonOrnek, acik: [] });
    b.gunluk.bilgi(MODUL, "pc_kapandi", { devre_disi: devreDisi });
  };

  const uygula = async (yeni: KulisAyari): Promise<void> => {
    ayar = yeni;
    if (kapandi) return;
    const simdiMs = b.saat.simdiMs();
    if (yeni.pc.acik && makine === null) await pcBaslat(simdiMs);
    else if (!yeni.pc.acik && makine !== null) await pcDurdur(simdiMs, true);
    else if (!yeni.pc.acik) await kapaliArtigiKapat(simdiMs);
  };

  const dakikalik = async (): Promise<void> => {
    if (kapandi) return;
    dakika += 1;
    await uygula(kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI)));
    const simdiMs = b.saat.simdiMs();
    if (makine !== null) {
      await gunlugu.pcDurumuYaz({ calisiyor: true, son_ornek_ms: makine.sonOrnekMs(), acik: makine.acikKayitlar() });
      // Yoklayıcı yaşıyor ama susuyorsa (takıldı): iki dakika üst üste satır gelmediyse yeniden başlatılır.
      if (surec !== null) {
        sessizDakika = simdiMs - Math.max(sonSatirMs, baslatmaMs) > DAKIKA_MS ? sessizDakika + 1 : 0;
        if (sessizDakika >= 2) {
          b.gunluk.uyari(MODUL, "yoklayici_sustu", { yeniden: yenidenSayisi });
          const s = surec;
          surec = null;
          try {
            s.durdur();
          } catch {
            // süreç zaten gitmiş olabilir
          }
          yenidenPlanla();
        }
      } else if (yenidenIptal === null) {
        // Açılış yarıda kaldıysa (ör. durum yazılamadı) yoklayıcı burada başlar.
        yoklayiciBaslat();
      }
    }
    // Ömür kuralları kaynak kapalıyken de işler; diskte günlükten hiçbir şey yoksa dosya oluşturulmaz.
    if (dakika % TEMIZLIK_DAKIKA === 1) {
      const artik = await gunlugu.artikSupur();
      if (artik > 0) b.gunluk.bilgi(MODUL, "artik_supuruldu", { adet: artik });
      if (makine === null) {
        // Durum dosyası kaybolmuş olsa da gün dosyaları ömür kuralına girer (yükleme dizini onlardan kurar).
        const izYok =
          (await b.disk.oku(KULIS_DURUM_DOSYASI)) === null && (await b.disk.listele(KULIS_GUNLUK_DIZINI)).length === 0;
        if (izYok) return;
        await gunluguYukle();
      }
      const silinen = await gunlugu.temizle(simdiMs);
      if (silinen > 0) b.gunluk.bilgi(MODUL, "temizlendi", { silinen });
    }
  };

  return {
    baslat() {
      if (dakikaIptal === null && !kapandi) {
        dakikaIptal = b.zamanlayici.herAralik(DAKIKA_MS, () => {
          void sirala("dakikalik_hatasi", dakikalik);
        });
      }
      return sirala("baslatma_hatasi", async () => uygula(kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI))));
    },
    ayarla(yeni) {
      return sirala("ayar_hatasi", async () => {
        await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz(yeni));
        await uygula(yeni);
      });
    },
    kapat() {
      if (kapandi) return kuyruk;
      dakikaIptal?.();
      dakikaIptal = null;
      const son = sirala("kapanis_hatasi", async () => pcDurdur(b.saat.simdiMs(), false));
      kapandi = true;
      return son;
    },
  };
};
