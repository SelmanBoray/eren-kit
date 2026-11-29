/**
 * Kulis PC gözlemi: tür ve başlık kuralları (KULIS-KAYNAKLAR.md §4.3). Saf: örnek girer, saklanacak kimlik çıkar.
 *
 * Kaynakta küçültme [K]: ham pencere başlığından yalnız üç şey çıkar (`site`, `baslik`/`sanatci`, `proje`);
 * her biri ya bu dosyadaki kapalı listeden ya da proje listesinden gelir, ya da bilinen bir medya kalıbının
 * içindeki addır. Listede olmayan her başlık atılır: bu dosyadan çıkan kimlikte başlığın başka parçası yoktur.
 */
import { KULIS_SABITLERI } from "./kulis-tipler.ts";
import type { DilimKimligi, KulisKurallari, KulisOrnek, KulisTur } from "./kulis-tipler.ts";

interface UygulamaSatiri {
  readonly ad?: string;
  readonly tur: KulisTur;
}

const satirlar = (tur: KulisTur, liste: Readonly<Record<string, string | null>>): Record<string, UygulamaSatiri> => {
  const s: Record<string, UygulamaSatiri> = {};
  for (const [exe, ad] of Object.entries(liste)) s[exe] = ad === null ? { tur } : { ad, tur };
  return s;
};

/** Tek tablo: yürütülebilir dosya adı (küçük harf) → tür ve varsa görünen ad. `null` ad: dosyanın kendi açıklaması. */
const UYGULAMALAR: Readonly<Record<string, UygulamaSatiri>> = {
  // editör, terminal, ofis → üretkenlik
  ...satirlar("uretkenlik", {
    "code.exe": "Visual Studio Code",
    "code - insiders.exe": "Visual Studio Code Insiders",
    "cursor.exe": "Cursor",
    "windsurf.exe": "Windsurf",
    "zed.exe": "Zed",
    "devenv.exe": "Visual Studio",
    "idea64.exe": "IntelliJ IDEA",
    "pycharm64.exe": "PyCharm",
    "webstorm64.exe": "WebStorm",
    "rider64.exe": "Rider",
    "clion64.exe": "CLion",
    "goland64.exe": "GoLand",
    "studio64.exe": "Android Studio",
    "sublime_text.exe": "Sublime Text",
    "notepad++.exe": "Notepad++",
    "notepad.exe": "Not Defteri",
    "windowsterminal.exe": "Windows Terminal",
    "powershell.exe": "PowerShell",
    "pwsh.exe": "PowerShell",
    "cmd.exe": "Komut İstemi",
    "conhost.exe": "Konsol",
    "openconsole.exe": "Konsol",
    "wezterm-gui.exe": "WezTerm",
    "alacritty.exe": "Alacritty",
    "mintty.exe": "Git Bash",
    "winword.exe": "Word",
    "excel.exe": "Excel",
    "powerpnt.exe": "PowerPoint",
    "onenote.exe": "OneNote",
    "outlook.exe": "Outlook",
    "olk.exe": "Outlook",
    "soffice.bin": "LibreOffice",
    "obsidian.exe": "Obsidian",
    "notion.exe": "Notion",
    "figma.exe": "Figma",
    "claude.exe": "Claude",
    "chatgpt.exe": "ChatGPT",
    "githubdesktop.exe": "GitHub Desktop",
    "docker desktop.exe": "Docker Desktop",
    "postman.exe": "Postman",
  }),
  ...satirlar("okuma", {
    "acrobat.exe": "Acrobat",
    "acrord32.exe": "Acrobat Reader",
    "sumatrapdf.exe": "SumatraPDF",
    "calibre.exe": "calibre",
    "kindle.exe": "Kindle",
  }),
  ...satirlar("mesaj", {
    "discord.exe": "Discord",
    "telegram.exe": "Telegram",
    "whatsapp.exe": "WhatsApp",
    "whatsapp.root.exe": "WhatsApp",
    "slack.exe": "Slack",
    "ms-teams.exe": "Teams",
    "teams.exe": "Teams",
    "signal.exe": "Signal",
    "zoom.exe": "Zoom",
    "thunderbird.exe": "Thunderbird",
  }),
  ...satirlar("video", {
    "vlc.exe": "VLC",
    "mpv.exe": "mpv",
    "mpc-hc64.exe": "MPC-HC",
    "mpc-hc.exe": "MPC-HC",
    "mpc-be64.exe": "MPC-BE",
    "potplayermini64.exe": "PotPlayer",
    "potplayer64.exe": "PotPlayer",
    "microsoft.media.player.exe": "Medya Oynatıcı",
    "video.ui.exe": "Filmler ve TV",
    "netflix.exe": "Netflix",
    "obs64.exe": "OBS",
  }),
  ...satirlar("muzik", {
    "spotify.exe": "Spotify",
    "applemusic.exe": "Apple Music",
    "itunes.exe": "iTunes",
    "foobar2000.exe": "foobar2000",
    "musicbee.exe": "MusicBee",
    "aimp.exe": "AIMP",
    "tidal.exe": "TIDAL",
  }),
  ...satirlar("oyun", {
    "steam.exe": "Steam",
    "steamwebhelper.exe": "Steam",
    "epicgameslauncher.exe": "Epic Games",
    "galaxyclient.exe": "GOG Galaxy",
    "riotclientux.exe": "Riot Client",
    "battle.net.exe": "Battle.net",
    "xboxpcapp.exe": "Xbox",
    "gamebar.exe": "Game Bar",
  }),
  ...satirlar("fotograf", {
    "photos.exe": "Fotoğraflar",
    "mspaint.exe": "Paint",
    "photoshop.exe": "Photoshop",
    "gimp-2.10.exe": "GIMP",
    "gimp-3.exe": "GIMP",
    "paintdotnet.exe": "Paint.NET",
  }),
  ...satirlar("sistem", {
    "explorer.exe": "Dosya Gezgini",
    "searchhost.exe": "Arama",
    "startmenuexperiencehost.exe": "Başlat",
    "shellexperiencehost.exe": "Windows kabuğu",
    "taskmgr.exe": "Görev Yöneticisi",
    "systemsettings.exe": "Ayarlar",
    "applicationframehost.exe": "Evrensel uygulama",
    "lockapp.exe": "Kilit ekranı",
    "logonui.exe": "Oturum açma",
    "dwm.exe": "Windows",
    "consent.exe": "Kullanıcı hesabı denetimi",
    "mmc.exe": "Yönetim konsolu",
    "control.exe": "Denetim Masası",
  }),
};

interface Tarayici {
  readonly ad: string;
  /** Başlığın sonundaki tarayıcı adı. */
  readonly son: RegExp;
  /** Tarayıcı adından önce profil bölümü olabilir (`Sayfa - Profil - Tarayıcı`). */
  readonly profilli?: boolean;
}

const TIRE = "\\s[-\\u2013\\u2014]\\s";

const TARAYICILAR: Readonly<Record<string, Tarayici>> = {
  "chrome.exe": { ad: "Google Chrome", son: new RegExp(`${TIRE}Google Chrome$`) },
  "msedge.exe": { ad: "Microsoft Edge", son: new RegExp(`${TIRE}Microsoft[\\u200b\\u00a0 ]*Edge$`), profilli: true },
  "firefox.exe": { ad: "Firefox", son: new RegExp(`${TIRE}Mozilla Firefox(?: Private Browsing| Gizli Gezinti)?$`) },
  "brave.exe": { ad: "Brave", son: new RegExp(`${TIRE}Brave$`) },
  "opera.exe": { ad: "Opera", son: new RegExp(`${TIRE}Opera$`) },
  "vivaldi.exe": { ad: "Vivaldi", son: new RegExp(`${TIRE}Vivaldi$`) },
  "chromium.exe": { ad: "Chromium", son: new RegExp(`${TIRE}Chromium$`) },
  "zen.exe": { ad: "Zen", son: new RegExp(`${TIRE}Zen(?: Browser)?$`) },
  "arc.exe": { ad: "Arc", son: new RegExp(`${TIRE}Arc$`) },
};

/**
 * Gizli pencere işaretleri (kapalı liste). Her tarayıcı başlığına işaret koymaz (ör. Chrome'un gizli
 * penceresi başlıktan tanınmayabilir: §4.3 [D?]); tanınanlarda `site` ve `baslik` yazılmaz.
 */
const GIZLI_PENCERE = /InPrivate|Private Browsing|Gizli Gezinti|\(Incognito\)|\(Gizli\)|Gizli pencere|Private Window/i;

interface SiteKurali {
  readonly ad: string;
  readonly tur: KulisTur;
  /** Sayfa başlığı bununla bitiyorsa. */
  readonly son?: readonly string[];
  /** Sayfa başlığı tam olarak buysa (ana sayfa). */
  readonly tam?: readonly string[];
  /** Sayfa başlığı bununla başlıyorsa. */
  readonly on?: readonly string[];
  /** Medya sitesi: ek dışında kalan kısım, "başlıkları sakla" açıksa `baslik` olur. */
  readonly medya?: boolean;
}

/** Kapalı liste: video, müzik, mesaj ve sosyal siteler (§4.3). Sıra önemlidir: ilk tutan kazanır. */
const SITELER: readonly SiteKurali[] = [
  { ad: "YouTube Music", tur: "muzik", son: [" - YouTube Music"], tam: ["YouTube Music"], medya: true },
  { ad: "YouTube", tur: "video", son: [" - YouTube"], tam: ["YouTube"], medya: true },
  { ad: "Netflix", tur: "video", son: [" | Netflix", " - Netflix"], tam: ["Netflix"], medya: true },
  { ad: "Twitch", tur: "video", son: [" - Twitch"], tam: ["Twitch"], medya: true },
  { ad: "Prime Video", tur: "video", son: [" | Prime Video"], tam: ["Prime Video"], medya: true },
  { ad: "Disney+", tur: "video", son: [" | Disney+"], tam: ["Disney+"], medya: true },
  { ad: "Kick", tur: "video", son: [" | Kick"], tam: ["Kick"], medya: true },
  { ad: "Spotify", tur: "muzik", son: [" | Spotify"], on: ["Spotify \u2013 ", "Spotify - "], tam: ["Spotify"], medya: true },
  { ad: "SoundCloud", tur: "muzik", son: [" | SoundCloud"], tam: ["SoundCloud"], medya: true },
  { ad: "WhatsApp", tur: "mesaj", tam: ["WhatsApp", "WhatsApp Web"] },
  { ad: "Telegram", tur: "mesaj", tam: ["Telegram", "Telegram Web"], son: [" \u2013 Telegram"] },
  { ad: "Discord", tur: "mesaj", on: ["Discord | "], son: [" | Discord", " - Discord"], tam: ["Discord"] },
  { ad: "Gmail", tur: "mesaj", son: [" - Gmail"], tam: ["Gmail"] },
  { ad: "Outlook", tur: "mesaj", son: [" - Outlook"] },
  { ad: "X", tur: "sosyal", son: [" / X", " / Twitter"], tam: ["X"] },
  {
    ad: "Instagram",
    tur: "sosyal",
    son: [" \u2022 Instagram", " | Instagram", " \u2022 Instagram photos and videos", " \u2022 Instagram foto\u011fraflar\u0131 ve videolar\u0131"],
    tam: ["Instagram"],
  },
  { ad: "Facebook", tur: "sosyal", son: [" | Facebook", " - Facebook"], tam: ["Facebook"] },
  { ad: "Reddit", tur: "sosyal", son: [" - Reddit", " : Reddit"], tam: ["Reddit", "Reddit - The heart of the internet"] },
  { ad: "LinkedIn", tur: "sosyal", son: [" | LinkedIn"], tam: ["LinkedIn"] },
  { ad: "TikTok", tur: "sosyal", son: [" | TikTok"], tam: ["TikTok"] },
  { ad: "Bluesky", tur: "sosyal", son: [" \u2014 Bluesky"], tam: ["Bluesky"] },
  { ad: "Ek\u015fi S\u00f6zl\u00fck", tur: "sosyal", son: [" - ek\u015fi s\u00f6zl\u00fck"], tam: ["ek\u015fi s\u00f6zl\u00fck"] },
];

/** Reddit'in gönderi başlığı `Başlık : r/topluluk` biçimindedir; kapalı listeye sığmayan tek kalıp. */
const REDDIT_GONDERI = /\s:\sr\/\w+$/;

/** Oynatıcılar: başlığın sonundaki uygulama adı atılır, kalan (dosya ya da parça adı) medya başlığıdır. */
const OYNATICI_SONEKLERI: Readonly<Record<string, RegExp>> = {
  "vlc.exe": new RegExp(`${TIRE}VLC media player$`),
  "mpv.exe": new RegExp(`${TIRE}mpv$`),
  "potplayermini64.exe": new RegExp(`${TIRE}PotPlayer$`),
  "potplayer64.exe": new RegExp(`${TIRE}PotPlayer$`),
};

/** Oyun mağazalarının kurulum klasörleri [Ö]: yolu buradan geçen süreç oyundur, klasör adı oyunun adıdır. */
const OYUN_KLASORLERI: readonly RegExp[] = [
  /\\steamapps\\common\\([^\\]+)\\/i,
  /\\Epic Games\\([^\\]+)\\/i,
  /\\GOG Galaxy\\Games\\([^\\]+)\\/i,
  /\\GOG Games\\([^\\]+)\\/i,
  /\\Riot Games\\([^\\]+)\\/i,
  /\\XboxGames\\([^\\]+)\\/i,
  /\\Ubisoft Game Launcher\\games\\([^\\]+)\\/i,
  /\\(?:EA Games|Origin Games)\\([^\\]+)\\/i,
  /\\Rockstar Games\\([^\\]+)\\/i,
];

/** Mağaza klasöründe durup oyun olmayanlar (başlatıcılar, ortak bileşenler). */
const OYUN_OLMAYAN: ReadonlySet<string> = new Set([
  "launcher",
  "riot client",
  "social club",
  "steamworks shared",
  "steam controller configs",
  "epic online services",
  "directxredist",
]);

const KILIT_SURECLERI: ReadonlySet<string> = new Set(["lockapp.exe", "logonui.exe"]);
const AZAMI_AD = 80;

/** Denetim karakterlerini atar, boşlukları sadeleştirir, kırpar. */
const temizle = (s: string, azami: number): string => {
  let t = "";
  for (const c of s) {
    const k = c.codePointAt(0) as number;
    t += k < 0x20 || k === 0x7f || k === 0x200b || k === 0x2028 || k === 0x2029 ? " " : c;
  }
  t = t.replace(/\s+/g, " ").trim();
  return t.length <= azami ? t : t.slice(0, azami).trimEnd();
};

export const kilitSureciMi = (exe: string): boolean => KILIT_SURECLERI.has(exe.toLowerCase());

/** Boşta kesmesi uygulanmayan türler (§4.3): izlerken ve oyun kumandasıyla oynarken klavye ve fare susar. */
export const bostaKesmesizMi = (tur: KulisTur): boolean => tur === "video" || tur === "muzik" || tur === "oyun";

const oyunAdi = (yol: string): string | null => {
  for (const desen of OYUN_KLASORLERI) {
    const e = desen.exec(yol);
    if (e === null) continue;
    const ad = temizle(e[1] as string, AZAMI_AD);
    if (ad !== "" && !OYUN_OLMAYAN.has(ad.toLowerCase())) return ad;
  }
  return null;
};

/** Baştaki okunmamış sayacı ve işaretleri atar: `(3) Sayfa`, `• Sayfa`. */
const sayfaBasligi = (s: string): string => s.replace(/^(?:\(\d+\+?\)\s*|[\u2022\u25cf*]\s*)+/, "").trim();

interface SiteEslesmesi {
  readonly kural: SiteKurali;
  /** Ekin dışında kalan kısım (medya başlığı adayı); ana sayfada boş. */
  readonly kalan: string;
}

const siteBul = (sayfa: string): SiteEslesmesi | null => {
  for (const kural of SITELER) {
    if (kural.tam?.includes(sayfa) === true) return { kural, kalan: "" };
    for (const son of kural.son ?? []) {
      if (sayfa.length > son.length && sayfa.endsWith(son)) return { kural, kalan: sayfa.slice(0, -son.length) };
    }
    for (const on of kural.on ?? []) {
      if (sayfa.length > on.length && sayfa.startsWith(on)) return { kural, kalan: sayfa.slice(on.length) };
    }
  }
  if (REDDIT_GONDERI.test(sayfa)) return { kural: SITELER.find((s) => s.ad === "Reddit") as SiteKurali, kalan: "" };
  return null;
};

const projeBul = (baslik: string, projeler: readonly string[]): string | null => {
  let bulunan: string | null = null;
  for (const ad of projeler) {
    const p = ad.trim();
    if (p.length < 2 || (bulunan !== null && p.length <= bulunan.length)) continue;
    const kacisli = p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    if (new RegExp(`(?<![\\p{L}\\p{N}])${kacisli}(?![\\p{L}\\p{N}])`, "iu").test(baslik)) bulunan = p;
  }
  return bulunan;
};

/**
 * Örnekten saklanacak kimliği çıkarır. Öndeki pencere yoksa `null`.
 * Dönen nesnedeki her metin: süreç adı, dosyanın kendi açıklaması, bu dosyadaki tablo değeri, proje
 * listesindeki ad, oyun klasörünün adı ya da (yalnız medyada ve `basliklar` açıkken) medya başlığıdır.
 */
export function dilimKimligi(o: KulisOrnek, kurallar: KulisKurallari): DilimKimligi | null {
  if (!o.pencere) return null;
  const exe = temizle(o.exe, 100);
  if (exe === "") return { uyg: "bilinmiyor", ad: "Bilinmeyen uygulama", tur: "diger" };
  const anahtar = exe.toLowerCase();
  // Çözülemeyen evrensel uygulama: çerçevenin başlığı ham başlıktır, ad olarak kullanılmaz (tasarımdan ayrılır).
  if (o.cerceve && !o.cozuldu) return { uyg: exe, ad: "Evrensel uygulama", tur: "diger" };

  const oyun = oyunAdi(o.yol);
  if (oyun !== null) return { uyg: exe, ad: oyun, tur: "oyun" };

  const dosyaAdi = temizle(o.ad, AZAMI_AD);
  const yalinAd = exe.replace(/\.(?:exe|bin)$/i, "");

  const tarayici = TARAYICILAR[anahtar];
  if (tarayici !== undefined) {
    const duz: DilimKimligi = { uyg: exe, ad: tarayici.ad, tur: "tarayici" };
    if (GIZLI_PENCERE.test(o.baslik)) return duz;
    const e = tarayici.son.exec(o.baslik);
    if (e === null) return duz;
    let sayfa = sayfaBasligi(o.baslik.slice(0, e.index));
    let site = siteBul(sayfa);
    if (site === null && tarayici.profilli === true) {
      // `Sayfa - Profil - Tarayıcı`: son bölüm profil adı olabilir.
      const p = new RegExp(`${TIRE}[^-\\u2013\\u2014]+$`).exec(sayfa);
      if (p !== null) {
        sayfa = sayfa.slice(0, p.index).trim();
        site = siteBul(sayfa);
      }
    }
    if (site === null) return duz;
    const k: { -readonly [A in keyof DilimKimligi]: DilimKimligi[A] } = { uyg: exe, ad: tarayici.ad, tur: site.kural.tur, site: site.kural.ad };
    if (kurallar.basliklar && site.kural.medya === true) {
      const baslik = temizle(sayfaBasligi(site.kalan), KULIS_SABITLERI.AZAMI_BASLIK);
      if (baslik !== "") k.baslik = baslik;
    }
    return k;
  }

  const satir = UYGULAMALAR[anahtar];
  const ad = satir?.ad ?? (dosyaAdi !== "" ? dosyaAdi : yalinAd);
  if (satir === undefined) return { uyg: exe, ad, tur: "diger" };
  const k: { -readonly [A in keyof DilimKimligi]: DilimKimligi[A] } = { uyg: exe, ad, tur: satir.tur };

  if (kurallar.basliklar) {
    if (anahtar === "spotify.exe") {
      // Çalarken `Sanatçı - Parça`; dururken uygulamanın kendi adı.
      const i = o.baslik.indexOf(" - ");
      if (i > 0 && !/^Spotify\b/.test(o.baslik)) {
        const sanatci = temizle(o.baslik.slice(0, i), KULIS_SABITLERI.AZAMI_BASLIK);
        const baslik = temizle(o.baslik.slice(i + 3), KULIS_SABITLERI.AZAMI_BASLIK);
        if (sanatci !== "" && baslik !== "") {
          k.sanatci = sanatci;
          k.baslik = baslik;
        }
      }
    } else {
      const son = OYNATICI_SONEKLERI[anahtar];
      const e = son?.exec(o.baslik) ?? null;
      if (e !== null) {
        const baslik = temizle(o.baslik.slice(0, e.index), KULIS_SABITLERI.AZAMI_BASLIK);
        if (baslik !== "") k.baslik = baslik;
      }
    }
  }
  if (satir.tur === "uretkenlik" && kurallar.projeler.length > 0) {
    const proje = projeBul(o.baslik, kurallar.projeler);
    if (proje !== null) k.proje = proje;
  }
  return k;
}

/** Aynı kimliğe sahip ardışık örnekler tek dilimdir. */
export const kimlikAnahtari = (k: DilimKimligi): string =>
  JSON.stringify([k.uyg, k.ad, k.tur, k.site ?? null, k.proje ?? null, k.baslik ?? null, k.sanatci ?? null]);

/** Yoklayıcı satırını çözer; biçim tutmuyorsa ya da yoklayıcı hata bildirdiyse `null`. */
export function ornekCoz(satir: string): KulisOrnek | null {
  let j: unknown;
  try {
    j = JSON.parse(satir);
  } catch {
    return null;
  }
  if (typeof j !== "object" || j === null) return null;
  const o = j as Record<string, unknown>;
  if (o["v"] !== 1 || o["hata"] === true || typeof o["pencere"] !== "boolean") return null;
  const metin = (v: unknown): string => (typeof v === "string" ? v : "");
  const bosta = o["bosta_ms"];
  const kilit = o["kilit"];
  return {
    pencere: o["pencere"],
    exe: metin(o["exe"]),
    yol: metin(o["yol"]),
    ad: metin(o["ad"]),
    baslik: metin(o["baslik"]),
    bostaMs: typeof bosta === "number" && Number.isFinite(bosta) && bosta >= 0 ? bosta : null,
    kilit: typeof kilit === "boolean" ? kilit : null,
    cerceve: o["cerceve"] === true,
    cozuldu: o["cozuldu"] === true,
  };
}
