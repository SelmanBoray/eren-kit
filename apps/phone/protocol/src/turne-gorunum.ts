import { z } from "zod";
import { TurneKod, TurneMs, turneMetni, TurneSaat, TurneTarih } from "./turne.ts";

/**
 * Turne görünüm şemaları (`docs/VESTIYER.md` "Görünüm şemaları"; tasarım TURNE.md §9.7). Görünüm, telefonun
 * hesapladığı salt okunur sayfadır; iPad hesap yapmaz, çizer.
 *
 * İki kip: **alıcı** (hoşgörülü) bilinmeyen alanı yok sayar ve sayfayı bölüm bölüm denetler (bozuk bölüm "Bu bölüm
 * okunamadı" olur, gerisi çizilir); **üretici** (katı) bilinmeyen alanı reddeder: telefon her gövdeyi yollamadan önce
 * katı şemadan geçirir, böylece şemada olmayan bir alan (paket adı, koordinat, medya başlığı...) kabloya çıkamaz
 * (TURNE.md §7.4 f; `test/turne.test.ts` alan adlarını yapıdan tarar).
 */

export const TURNE_GORUNUM_SEMALARI = ["kulis-gun-1", "kulis-hafta-1", "kulis-genel-1", "ezber-1"] as const;
export type TurneGorunumSemasi = (typeof TURNE_GORUNUM_SEMALARI)[number];

/** Halka ekseninde dakika: gün başlangıcından (`halka.bas_ms`) 0-1 560. */
const Dk = z.number().int().min(0).max(1560);
const Sayi = z.number().int().min(0).max(Number.MAX_SAFE_INTEGER);
const M = (boy: number) => turneMetni(0, boy);
const IANA = z.string().regex(/^[A-Za-z0-9_+\-/]{1,64}$/);
const aralik = z.tuple([Dk, Dk]).refine(([a, b]) => a < b, { message: "bas_dk bit_dk'dan önce olmalı" });

/** Kaynak hâlleri (`kulis-genel-1.kaynaklar[].hal`): açık küme; bilinmeyen "durumu bilinmiyor" okunur. */
export const TURNE_KAYNAK_HALLERI = [
  "calisiyor",
  "kapali",
  "izin_yok",
  "eslesmedi",
  "ulasilamiyor",
  "saat_uyusmuyor",
  "giris_gerekli",
  "sunmuyor",
] as const;

type Bolum = { sema: z.ZodType; zorunlu: boolean };
export type GorunumTanimi = {
  /** Çekirdek alanlar: biri bozuksa sayfa okunamaz. */
  bas: Record<string, z.ZodType>;
  /** Bağımsız bölümler (üst düzey anahtar): bozuksa yalnız o bölüm gösterilmez. */
  bolumler: Record<string, Bolum>;
};

const zorunlu = (sema: z.ZodType): Bolum => ({ sema, zorunlu: true });
const istege = (sema: z.ZodType): Bolum => ({ sema, zorunlu: false });

/** Şema tanımları; `kati` iç nesnelerin bilinmeyen alanı reddedip reddetmediğini seçer. */
export function gorunumTanimlari(kati: boolean): Record<TurneGorunumSemasi, GorunumTanimi> {
  const n = <S extends z.ZodRawShape>(s: S) => (kati ? z.strictObject(s) : z.object(s));

  const halka = n({
    bas_ms: TurneMs,
    bit_ms: TurneMs,
    simdi_ms: TurneMs.nullable(),
    izler: z
      .array(n({ cihaz: z.enum(["telefon", "pc", "konsol"]), dilimler: z.array(z.tuple([Dk, Dk, TurneKod])).max(720) }))
      .max(3),
    el_almalar: z.array(Dk).max(600),
    isler: z.array(n({ dk: Dk, baslik: M(120), kesin: z.boolean() })).max(100),
    uykular: z.array(n({ bas_dk: Dk, bit_dk: Dk, guven: z.enum(["dusuk", "orta", "yuksek"]) })).max(3),
    odaklar: z.array(aralik).max(48),
    sarj: z.array(aralik).max(48),
    adim_saatleri: z.array(z.tuple([z.number().int().min(0).max(25), Sayi])).max(26),
    kapsam: z.array(n({ kaynak: TurneKod, araliklar: z.array(aralik).max(48) })).max(12),
  }).refine((h) => h.bit_ms > h.bas_ms && h.bit_ms - h.bas_ms <= 26 * 3_600_000, { message: "halka aralığı" });

  const plan = n({
    satirlar: z
      .array(
        n({
          baslik: M(120),
          tur: TurneKod,
          durum: z.enum(["bitti", "kaldi", "iptal", "ertelendi"]),
          plan_saat: TurneSaat.optional(),
          bitis_saat: TurneSaat.optional(),
          fark_dk: z.number().int().min(-1560).max(1560).optional(),
          erteleme: Sayi,
        }),
      )
      .max(80),
    ozet: M(200),
  }).nullable();

  const ogreniyor = n({ eldeki_gun: Sayi, gereken_gun: Sayi });

  const madde = n({
    anahtar: turneMetni(1, 128),
    tur: z.string().regex(/^[a-z_.]{1,32}$/),
    grup: TurneKod,
    cumle: M(240),
    dayanak_metni: M(160),
    alt_satir: M(160).optional(),
    hal: z.enum(["taze", "soluyor", "eski"]),
    isaret: z.enum(["yok", "dogru", "duzeltildi"]),
    ilk_gun: TurneTarih,
    son_gecis_gun: TurneTarih,
    cetele: z.array(z.boolean()).max(12),
  });

  return {
    "kulis-gun-1": {
      bas: { tarih: TurneTarih, dilim: IANA, tamamlandi: z.boolean(), bos: z.boolean(), baslik: M(160) },
      bolumler: {
        paragraflar: zorunlu(z.array(M(1200)).max(6)),
        kenar_notu: istege(M(120)),
        halka: zorunlu(halka),
        kocanlar: zorunlu(
          z
            .array(
              n({
                anahtar: TurneKod,
                etiket: M(24),
                deger: M(16),
                birim: M(12).optional(),
                alt: M(80).optional(),
                yaklasik: z.boolean(),
              }),
            )
            .max(6),
        ),
        plan: istege(plan),
        kadro: zorunlu(
          z.array(n({ ad: M(64), cihaz: z.enum(["telefon", "pc", "konsol"]), kategori: TurneKod, dk: Sayi })).max(20),
        ),
        repertuvar: zorunlu(z.array(n({ ad: M(64), kategori: TurneKod, dk: Sayi })).max(10)),
      },
    },
    "kulis-hafta-1": {
      bas: { baslangic: TurneTarih, bitis: TurneTarih },
      bolumler: {
        ad: zorunlu(n({ baslik: M(80), alt: M(160).optional() })),
        gunler: zorunlu(
          z
            .array(
              n({
                tarih: TurneTarih,
                bos: z.boolean(),
                ekran_dk: Sayi.optional(),
                biten_is: Sayi.optional(),
                adim: Sayi.optional(),
                uyku_dk: Sayi.optional(),
              }),
            )
            .length(7),
        ),
        sayilar: zorunlu(
          z
            .array(n({ anahtar: TurneKod, etiket: M(24), deger: M(16), onceki: M(16).optional(), alt: M(80).optional() }))
            .max(8),
        ),
        en_verimli_gun: istege(TurneTarih.nullable()),
        en_hareketli_gun: istege(TurneTarih.nullable()),
      },
    },
    "kulis-genel-1": {
      bas: {},
      bolumler: {
        kategoriler: zorunlu(z.array(n({ kod: TurneKod, ad: M(24) })).max(16)),
        rekorlar: zorunlu(z.array(n({ metin: M(200), tarih: TurneTarih, yeni: z.boolean() })).max(12)),
        seriler: zorunlu(z.array(n({ etiket: M(40), guncel: Sayi, en_uzun: Sayi, bugun: z.boolean() })).max(8)),
        notlar: zorunlu(
          n({
            ogreniyor: ogreniyor.optional(),
            metin: M(400),
            liste: z.array(n({ baslik: M(80), metin: M(400), dayanak: M(160) })).max(8),
          }),
        ),
        kaynaklar: zorunlu(
          z
            .array(
              n({
                kaynak: TurneKod,
                ad: M(40),
                grup: z.enum(["telefon", "pc", "hesap"]),
                hal: TurneKod,
                son_veri_ms: TurneMs.optional(),
              }),
            )
            .max(16),
        ),
      },
    },
    "ezber-1": {
      bas: {},
      bolumler: {
        hesap_ms: istege(TurneMs.nullable()),
        ogreniyor: istege(ogreniyor),
        gruplar: zorunlu(z.array(n({ kod: TurneKod, ad: M(24) })).max(12)),
        maddeler: zorunlu(z.array(madde).max(200)),
        eskiler: zorunlu(z.array(madde).max(200)),
        eren_notlari: zorunlu(z.array(n({ metin: M(600), tarih: TurneTarih, tur: z.enum(["not", "oneri"]) })).max(50)),
      },
    },
  };
}

const HOSGORULU = gorunumTanimlari(false);
const KATI = gorunumTanimlari(true);

export type BolumSonucu = "gecerli" | "bozuk" | "yok";
export type GorunumDenetimi =
  | { bilinen: false }
  | { bilinen: true; okunur: boolean; bolumler: Record<string, BolumSonucu> };

/**
 * Alıcının denetimi (hoşgörülü). `bilinen: false`: şema adı tanınmıyor ("Bu bölümü göstermek için uygulamayı
 * güncelle"). `okunur: false`: çekirdek alanlardan biri bozuk, sayfa çizilmez. Bölümler: `yok` (isteğe bağlı ve
 * gelmedi), `gecerli`, `bozuk` (zorunlu ve gelmedi ya da şemaya uymuyor).
 */
export function gorunumDenetle(sema: string, govde: Record<string, unknown>): GorunumDenetimi {
  const t = (HOSGORULU as Record<string, GorunumTanimi>)[sema];
  if (t === undefined) return { bilinen: false };
  const okunur = z.object(t.bas).safeParse(govde).success;
  const bolumler: Record<string, BolumSonucu> = {};
  for (const [ad, b] of Object.entries(t.bolumler)) {
    if (!Object.hasOwn(govde, ad)) bolumler[ad] = b.zorunlu ? "bozuk" : "yok";
    else bolumler[ad] = b.sema.safeParse(govde[ad]).success ? "gecerli" : "bozuk";
  }
  return { bilinen: true, okunur, bolumler };
}

/** Üreticinin (telefon) katı şeması: bütün alanlar, bilinmeyen alan hata. Yollanan her gövde bundan geçmelidir. */
export function gorunumKatiSemasi(sema: TurneGorunumSemasi) {
  const t = KATI[sema];
  const alanlar: Record<string, z.ZodType> = { ...t.bas };
  for (const [ad, b] of Object.entries(t.bolumler)) alanlar[ad] = b.zorunlu ? b.sema : b.sema.optional();
  return z.strictObject(alanlar);
}
