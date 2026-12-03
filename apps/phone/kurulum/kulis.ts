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
  pc ac [--basliksiz]   PC kullanımını toplamayı açar (--basliksiz: medya başlıkları saklanmaz)
  pc kapat              toplamayı kapatır (servis çoğunlukla 1 dakikada uygular); yazılmış kayıtları silmez
  pc siteler ac|kapat   tarayıcı geçmişinden site adlarını ve aramaları toplamayı açar ya da kapatır (varsayılan kapalı;
                        yalnız PC kullanımı açıkken çalışır)
Saklanan: öndeki uygulamanın adı (exe adıyla), başlangıç ve bitiş anı, tanınan sitenin adı; ayrıca PC'nin
açık (izlenen), kilitli, uykuda ve kapalı olduğu aralıklar (uyku ve kapanış Windows olay günlüğünden okunur).
Medya başlıkları açıksa video ve müzik sitelerinde ve oynatıcılarda pencere başlığının tamamı da yazılır:
video ve parça adının yanında o sitedeki arama sorgusu, hesap sayfası başlığı ve oynatıcıda açılan dosya adı;
Spotify uygulamasında parça adıyla birlikte sanatçı adı.
Gizli pencere yalnız Edge ve Firefox'ta tanınır; Chrome, Brave, Opera ve Vivaldi'de tanınmaz.
Kayıtlar telefon teslim alana dek PC'de en çok 60 gün durur (teslimden 7 gün sonra silinir). Silme komutu
henüz yok; elle silmek için: eren kulis pc kapat, sonra eren kulis durum çıktısında Yoklayıcı satırı
"çalışmıyor" olana dek bekle (çoğunlukla 1 dakika; daha erken silersen servis son açık kaydı yeniden yazar),
sonra kulis klasöründeki gunluk klasörünü ve durum.json dosyasını sil (klasörün yolu: eren kulis durum).
Siteler ve aramalar açıksa ayrıca: Chrome, Edge, Brave, Vivaldi, Opera ve Firefox (Zen, LibreWolf, Waterfox)
geçmişinden ziyaret edilen sitelerin alan adı (ör. ornek.com), ilk ve son ziyaret anı ve ziyaret sayısı;
Google, Bing, DuckDuckGo, Yandex, Yahoo, Ecosia, Brave Search, Startpage ve YouTube'da yazdığın arama metni.
Sayfa adresi, sayfa başlığı ve başka cihazlardan eşitlenen geçmiş yazılmaz; açıldığı andan önceki geçmiş okunmaz.`;

/**
 * Kullanıcıya gösterilen metinler toplananı olduğundan dar anlatmaz (`test/kulis.test.ts` sabitler). Toplama
 * kuralı değişirse (`kulis-tur.ts`: medya başlığı, sanatçı, gizli pencere işaretleri; `kulis-gunluk.ts`: saklanan
 * alanlar, hâl kayıtları, ömür) bunlar da değişir.
 *
 * Elle silme yönergesi süre değil koşul söyler: servis kapatmayı uygularken (`kulis.ts` `pcDurdur`) önce son açık
 * dilimi günlüğe, SONRA `durum.json`'a `calisiyor: false` yazar; ondan sonra kapalıyken günlüğe hiçbir şey yazmaz.
 * "Yoklayıcı: çalışmıyor" görülmeden silinen günlüğe o son yazma geri gelir (servisin sırası doluyken kapatma
 * bir dakikadan uzun sürebilir).
 */
const SAKLANAN =
  "  Saklanan: öndeki uygulamanın adı (exe adıyla), başlangıç ve bitiş anı, tanınan sitenin adı; ayrıca PC'nin açık (izlenen), kilitli, uykuda ve kapalı olduğu aralıklar (uyku ve kapanış Windows olay günlüğünden okunur).";
const BASLIK_ACIK =
  "  Medya başlıkları saklanır: video ve müzik sitelerinde (YouTube, Netflix, Spotify gibi) ve oynatıcılarda (VLC, mpv, PotPlayer) pencere başlığının tamamı yazılır. Bu yalnız video ve parça adı değildir: o sitedeki arama sorgusu, hesap sayfası başlığı ve oynatıcıda açılan dosyanın adı da yazılır; Spotify uygulamasında parça adıyla birlikte sanatçı adı yazılır. İstemiyorsan: eren kulis pc ac --basliksiz";
const BASLIK_KAPALI = "  Medya başlıkları saklanmaz: video, parça, sanatçı ve dosya adı yazılmaz.";
const gizliPencere = (basliklar: boolean): string =>
  `  Gizli pencere yalnız Edge ve Firefox'ta tanınır. Chrome, Brave, Opera ve Vivaldi'nin gizli penceresinde site adı${basliklar ? " ve medya başlığı" : ""} normal penceredeki gibi yazılır.`;
/** Z10: "siteler ve aramalar" açılınca söylenenler. Arama metni hassas olabilir: açıkça yazılır. */
const SITELER_SAKLANAN = [
  "  Saklanan: Chrome, Edge, Brave, Vivaldi, Opera ve Firefox (Zen, LibreWolf, Waterfox) geçmişinden ziyaret edilen sitelerin alan adı (ör. ornek.com; alt alan adı da atılır), ilk ve son ziyaret anı ve ziyaret sayısı; Google, Bing, DuckDuckGo, Yandex, Yahoo, Ecosia, Brave Search, Startpage ve YouTube'da arama kutusuna yazdığın metnin tamamı.",
  "  Saklanmayan: sayfa adresi (yol ve parametreler), sayfa başlığı, başka cihazlardan (telefon) eşitlenen geçmiş, açıldığı andan önceki geçmiş. Gizli pencere ve misafir profili tarayıcı geçmişine yazılmadığı için dışarıda kalır.",
  "  Nasıl: servis 15 dakikada bir tarayıcının geçmiş dosyasının kopyasını okur ve kopyayı hemen siler; tarayıcının dosyasına yazmaz. Arama metni yalnız Kulis günlüğünde durur (servis günlüğüne ve ajanda deposuna girmez).",
];
const SAKLAMA_SURESI =
  "telefon teslim alana dek PC'de en çok 60 gün durur, teslimden 7 gün sonra silinir. Telefona teslim henüz yok: şimdilik her kayıt 60 güne kadar durur.";
const elleSilme = (kok: string, kapatildi: boolean): string =>
  `  Elle silmek için (silme komutu henüz yok): ${kapatildi ? "" : "eren kulis pc kapat, sonra "}eren kulis durum çıktısında Yoklayıcı satırı "çalışmıyor" olana dek bekle (çoğunlukla 1 dakika; daha erken silersen servis son açık kaydı yeniden yazar), sonra ${kok}\\${KULIS_GUNLUK_DIZINI} klasörünü ve ${kok}\\${KULIS_DURUM_DOSYASI} dosyasını sil.`;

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
  /** `durum.json` var ama okunamıyor (bozuk). */
  durumBozuk?: boolean;
  gunDosyasi: number;
  simdiMs: number;
}): string[] {
  const { ayar, durum: d, simdiMs } = g;
  const satirlar = [`Kulis PC gözlemi (${g.kok})`];
  const basliklar = ayar.pc.basliklar
    ? "medya başlıkları saklanıyor: video ve parça adı, sanatçı adı, arama sorgusu, hesap sayfası başlığı ve oynatıcıdaki dosya adı dahil"
    : "medya başlıkları saklanmıyor";
  satirlar.push(`  PC kullanımı : ${ayar.pc.acik ? `açık (${basliklar})` : "kapalı (hiçbir şey toplanmıyor)"}`);
  const siteler = ayar.pc.siteler === true;
  const tarayici = ayar.pc.acik
    ? [
        "  Toplanan     : uygulama adı (exe adıyla), başlangıç ve bitiş anı, tanınan site adı; PC'nin açık (izlenen), kilitli, uykuda ve kapalı olduğu aralıklar",
        `  Tarayıcı     : gizli pencere yalnız Edge ve Firefox'ta tanınır; Chrome, Brave, Opera ve Vivaldi'de site adı${ayar.pc.basliklar ? " ve medya başlığı" : ""} yazılır`,
        siteler
          ? "  Siteler      : açık (tarayıcı geçmişinden alan adı, ziyaret anı ve sayısı, arama metni; adres ve başlık yazılmaz)"
          : "  Siteler      : kapalı (tarayıcı geçmişi okunmuyor; açmak için: eren kulis pc siteler ac)",
      ]
    : siteler
      ? ["  Siteler      : açık yazılı, ama PC kullanımı kapalı olduğu için tarayıcı geçmişi okunmuyor"]
      : [];
  const saklama = [
    "  Saklama      : teslim alınmayan kayıt PC'de 60 güne kadar durur; teslim alınan 7 gün sonra silinir",
    '  Elle silme   : eren kulis pc kapat; Yoklayıcı satırı "çalışmıyor" olana dek bekle (erken silinirse servis son açık kaydı yeniden yazar); sonra gunluk klasörünü ve durum.json dosyasını sil',
  ];
  if (d === null) {
    if (g.durumBozuk !== true && g.gunDosyasi === 0) {
      satirlar.push("  Günlük       : yok (henüz hiç kayıt yazılmadı)", ...tarayici);
      return satirlar;
    }
    satirlar.push(
      `  Günlük       : durum dosyası okunamadı; ${g.gunDosyasi} gün dosyası duruyor (servis dizini bunlardan yeniden kurar)`,
    );
    satirlar.push("  Yoklayıcı    : bilinmiyor (durum dosyası okunamadı)", ...tarayici, ...saklama);
    return satirlar;
  }
  const nabiz = d.pc.son_ornek_ms;
  let yoklayici: string;
  if (!d.pc.calisiyor) yoklayici = "çalışmıyor";
  // "çalışmıyor" sözü yalnız servis durdurduğunda geçer: elle silme yönergesi o sözü bekletir.
  else if (!ayar.pc.acik) yoklayici = "durmayı bekliyor (servis kapatmayı henüz uygulamadı; ajanda servisi kapalıysa beklemek gerekmez)";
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
  satirlar.push(...tarayici, ...saklama);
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
    const ham = await b.disk.oku(KULIS_DURUM_DOSYASI);
    const durum = durumCoz(ham);
    const gunDosyasi = (await b.disk.listele(KULIS_GUNLUK_DIZINI)).filter((ad) => ad.endsWith(".jsonl")).length;
    const durumBozuk = ham !== null && durum === null;
    for (const s of durumSatirlari({ kok: b.kok, ayar, durum, durumBozuk, gunDosyasi, simdiMs: b.simdiMs() })) b.yaz(s);
    return 0;
  }
  if (komut === "pc" && geri[0] === "siteler" && (geri[1] === "ac" || geri[1] === "kapat")) {
    if (geri.length > 2) {
      b.hata(`Bilinmeyen seçenek: ${geri[2]}\n${KULIS_YARDIM}`);
      return 2;
    }
    const onceki = kulisAyariCoz(await b.disk.oku(KULIS_AYAR_DOSYASI));
    const ac = geri[1] === "ac";
    await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz({ pc: { acik: onceki.pc.acik, basliklar: onceki.pc.basliklar, ...(ac && { siteler: true }) } }));
    if (ac) {
      b.yaz(
        onceki.pc.acik
          ? "Siteler ve aramalar açıldı. Servis çoğunlukla 1 dakika içinde uygular; geçmiş o andan sonrası için 15 dakikada bir okunur."
          : "Siteler ve aramalar açık yazıldı, ama PC kullanımı kapalı: ikisi birlikte açıkken toplanır (eren kulis pc ac).",
      );
      for (const s of SITELER_SAKLANAN) b.yaz(s);
      b.yaz(`  Kayıtlar ${SAKLAMA_SURESI}`);
    } else {
      b.yaz("Siteler ve aramalar kapatıldı. Servis tarayıcı geçmişini okumayı çoğunlukla 1 dakika içinde bırakır; yeniden açarsan o andan sonrası okunur.");
      b.yaz(`  Yazılmış site ve arama kayıtları kapatınca silinmez: ${SAKLAMA_SURESI}`);
      b.yaz(elleSilme(b.kok, false));
    }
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
    // "Siteler ve aramalar" tercihi PC anahtarıyla değişmez (ayrı anahtar).
    const siteler = onceki.pc.siteler === true ? { siteler: true } : {};
    const yeni: KulisAyari =
      geri[0] === "ac"
        ? { pc: { acik: true, basliklar: !secenekler.includes("--basliksiz"), ...siteler } }
        : { pc: { acik: false, basliklar: onceki.pc.basliklar, ...siteler } };
    await b.disk.atomikYaz(KULIS_AYAR_DOSYASI, kulisAyariYaz(yeni));
    if (yeni.pc.acik) {
      b.yaz(
        `PC kullanımı açıldı (medya başlıkları ${yeni.pc.basliklar ? "saklanır" : "saklanmaz"}). Servis çoğunlukla 1 dakika içinde yoklayıcıyı başlatır.`,
      );
      b.yaz(SAKLANAN);
      b.yaz(yeni.pc.basliklar ? BASLIK_ACIK : BASLIK_KAPALI);
      b.yaz(gizliPencere(yeni.pc.basliklar));
      if (yeni.pc.siteler === true) for (const s of SITELER_SAKLANAN) b.yaz(s);
      else b.yaz("  Tarayıcı geçmişi (site adları ve aramalar) okunmuyor; açmak için: eren kulis pc siteler ac");
      b.yaz(`  Kayıtlar ${SAKLAMA_SURESI}`);
      b.yaz(elleSilme(b.kok, false));
    } else {
      b.yaz("PC kullanımı kapatıldı. Servis yoklayıcıyı çoğunlukla 1 dakika içinde durdurur; durduğunu eren kulis durum gösterir.");
      b.yaz(`  Yazılmış kayıtlar kapatınca silinmez: ${SAKLAMA_SURESI}`);
      b.yaz(elleSilme(b.kok, true));
    }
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
    console.error("Kullanım: node kurulum/kulis.ts kos --veri-koku <mutlak klasör> [--sure <sn>] [--basliksiz] [--siteler]");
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
  await dis.disk.atomikYaz(
    KULIS_AYAR_DOSYASI,
    kulisAyariYaz({ pc: { acik: true, basliklar: !args.includes("--basliksiz"), ...(args.includes("--siteler") && { siteler: true }) } }),
  );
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
