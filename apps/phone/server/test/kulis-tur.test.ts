import assert from "node:assert/strict";
import { describe, it } from "node:test";
import { bostaKesmesizMi, dilimKimligi, kilitSureciMi, kimlikAnahtari, ornekCoz } from "../src/kulis-tur.ts";
import type { KulisKurallari } from "../src/kulis-tipler.ts";
import { ornek, ornekSatiri } from "./kulis-sahte.ts";

const ACIK: KulisKurallari = { basliklar: true, projeler: [] };
const KAPALI: KulisKurallari = { basliklar: false, projeler: [] };
const EDGE = "Microsoft\u200b Edge";

describe("kulis-tur: tür eşlemesi (§4.3)", () => {
  it("editör, terminal ve ofis üretkenliktir; görünen ad tablodan gelir", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "Code.exe", ad: "Visual Studio Code", baslik: "dosya.ts - depo - Visual Studio Code" }), ACIK), {
      uyg: "Code.exe",
      ad: "Visual Studio Code",
      tur: "uretkenlik",
    });
    assert.equal(dilimKimligi(ornek({ exe: "WindowsTerminal.exe" }), ACIK)?.tur, "uretkenlik");
    assert.equal(dilimKimligi(ornek({ exe: "WINWORD.EXE" }), ACIK)?.ad, "Word");
  });

  it("tabloda olmayan uygulama diğerdir; ad dosyanın açıklaması, o da yoksa dosya adıdır", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "Bilinmez.exe", ad: "Bilinmez Araç", baslik: "Belge 7" }), ACIK), {
      uyg: "Bilinmez.exe",
      ad: "Bilinmez Araç",
      tur: "diger",
    });
    assert.equal(dilimKimligi(ornek({ exe: "Bilinmez.exe", ad: "" }), ACIK)?.ad, "Bilinmez");
  });

  it("süreç adı okunamadıysa bilinmeyen uygulama", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "", yol: "", ad: "" }), ACIK), { uyg: "bilinmiyor", ad: "Bilinmeyen uygulama", tur: "diger" });
  });

  it("öndeki pencere yoksa kimlik yok", () => {
    assert.equal(dilimKimligi(ornek({ pencere: false }), ACIK), null);
  });

  it("oyun mağazasının kurulum klasöründen geçen süreç oyundur; klasör adı oyunun adıdır", () => {
    const k = dilimKimligi(ornek({ exe: "oyun-win64.exe", yol: "D:\\Kitaplik\\steamapps\\common\\Ornek Oyun\\bin\\oyun-win64.exe", ad: "" }), ACIK);
    assert.deepEqual(k, { uyg: "oyun-win64.exe", ad: "Ornek Oyun", tur: "oyun" });
    assert.equal(dilimKimligi(ornek({ exe: "x.exe", yol: "C:\\Program Files\\Epic Games\\BaskaOyun\\x.exe" }), ACIK)?.ad, "BaskaOyun");
  });

  it("mağaza klasöründeki başlatıcı oyun adı olmaz; tablodaki adını alır", () => {
    const k = dilimKimligi(
      ornek({ exe: "EpicGamesLauncher.exe", yol: "C:\\Program Files (x86)\\Epic Games\\Launcher\\Portal\\Binaries\\Win64\\EpicGamesLauncher.exe" }),
      ACIK,
    );
    assert.deepEqual(k, { uyg: "EpicGamesLauncher.exe", ad: "Epic Games", tur: "oyun" });
  });

  it("çözülemeyen evrensel uygulama: ad çerçevenin başlığından ALINMAZ", () => {
    const k = dilimKimligi(ornek({ exe: "ApplicationFrameHost.exe", cerceve: true, cozuldu: false, baslik: "Gizli Belge - Uygulama" }), ACIK);
    assert.deepEqual(k, { uyg: "ApplicationFrameHost.exe", ad: "Evrensel uygulama", tur: "diger" });
  });

  it("çözülen evrensel uygulama gerçek süreciyle görünür", () => {
    const k = dilimKimligi(ornek({ exe: "CalculatorApp.exe", ad: "", cerceve: true, cozuldu: true, baslik: "Hesap Makinesi" }), ACIK);
    assert.deepEqual(k, { uyg: "CalculatorApp.exe", ad: "CalculatorApp", tur: "diger" });
  });

  it("kilit süreçleri ve boşta kesmesiz türler", () => {
    assert.equal(kilitSureciMi("LockApp.exe"), true);
    assert.equal(kilitSureciMi("LogonUI.exe"), true);
    assert.equal(kilitSureciMi("Code.exe"), false);
    assert.deepEqual(
      (["video", "muzik", "oyun", "uretkenlik", "tarayici", "mesaj", "diger"] as const).map(bostaKesmesizMi),
      [true, true, true, false, false, false, false],
    );
  });
});

describe("kulis-tur: tarayıcı ve site kuralı (§4.3)", () => {
  it("site kuralı tutmayan başlık bütünüyle atılır", () => {
    const k = dilimKimligi(ornek({ exe: "chrome.exe", baslik: "Hesap özeti 4471 - Örnek Banka - Google Chrome" }), ACIK);
    assert.deepEqual(k, { uyg: "chrome.exe", ad: "Google Chrome", tur: "tarayici" });
  });

  it("medya sitesi: site ve tür; başlık yalnız 'başlıkları sakla' açıkken", () => {
    const o = ornek({ exe: "chrome.exe", baslik: "(3) Bir Belgesel - YouTube - Google Chrome" });
    assert.deepEqual(dilimKimligi(o, ACIK), { uyg: "chrome.exe", ad: "Google Chrome", tur: "video", site: "YouTube", baslik: "Bir Belgesel" });
    assert.deepEqual(dilimKimligi(o, KAPALI), { uyg: "chrome.exe", ad: "Google Chrome", tur: "video", site: "YouTube" });
  });

  it("sitenin ana sayfası: site var, başlık yok", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "chrome.exe", baslik: "YouTube - Google Chrome" }), ACIK), {
      uyg: "chrome.exe",
      ad: "Google Chrome",
      tur: "video",
      site: "YouTube",
    });
  });

  it("YouTube Music müziktir, YouTube ile karışmaz", () => {
    const k = dilimKimligi(ornek({ exe: "msedge.exe", baslik: `Bir Şarkı - YouTube Music - ${EDGE}` }), ACIK);
    assert.deepEqual(k, { uyg: "msedge.exe", ad: "Microsoft Edge", tur: "muzik", site: "YouTube Music", baslik: "Bir Şarkı" });
  });

  it("Edge'in profil bölümü siteyi gizlemez", () => {
    const k = dilimKimligi(ornek({ exe: "msedge.exe", baslik: `Bir Yayın - Twitch - Kişisel - ${EDGE}` }), KAPALI);
    assert.deepEqual(k, { uyg: "msedge.exe", ad: "Microsoft Edge", tur: "video", site: "Twitch" });
  });

  it("mesaj ve sosyal sitede yalnız site adı saklanır (başlıklar açık olsa da)", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "firefox.exe", baslik: "Gelen Kutusu (4) - biri@ornek.test - Gmail \u2014 Mozilla Firefox" }), ACIK), {
      uyg: "firefox.exe",
      ad: "Firefox",
      tur: "mesaj",
      site: "Gmail",
    });
    assert.deepEqual(dilimKimligi(ornek({ exe: "chrome.exe", baslik: "(2) WhatsApp - Google Chrome" }), ACIK), {
      uyg: "chrome.exe",
      ad: "Google Chrome",
      tur: "mesaj",
      site: "WhatsApp",
    });
    assert.deepEqual(dilimKimligi(ornek({ exe: "chrome.exe", baslik: "Bir gönderi başlığı : r/ornek - Google Chrome" }), ACIK), {
      uyg: "chrome.exe",
      ad: "Google Chrome",
      tur: "sosyal",
      site: "Reddit",
    });
    assert.equal(dilimKimligi(ornek({ exe: "brave.exe", baslik: "Biri (@biri) / X - Brave" }), ACIK)?.site, "X");
  });

  it("gizli pencere tanınıyorsa site ve başlık yazılmaz", () => {
    const duz = { uyg: "msedge.exe", ad: "Microsoft Edge", tur: "tarayici" };
    assert.deepEqual(dilimKimligi(ornek({ exe: "msedge.exe", baslik: `Bir Belgesel - YouTube - [InPrivate] - ${EDGE}` }), ACIK), duz);
    assert.deepEqual(dilimKimligi(ornek({ exe: "firefox.exe", baslik: "Bir Belgesel - YouTube \u2014 Mozilla Firefox Private Browsing" }), ACIK), {
      uyg: "firefox.exe",
      ad: "Firefox",
      tur: "tarayici",
    });
  });

  it("tarayıcı adıyla bitmeyen başlık (ör. iletişim kutusu) düz tarayıcıdır", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "chrome.exe", baslik: "Farklı kaydet" }), ACIK), { uyg: "chrome.exe", ad: "Google Chrome", tur: "tarayici" });
  });
});

describe("kulis-tur: oynatıcı ve proje", () => {
  it("Spotify çalarken sanatçı ve parça; dururken hiçbiri", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "Spotify.exe", baslik: "Bir Sanatçı - Bir Parça" }), ACIK), {
      uyg: "Spotify.exe",
      ad: "Spotify",
      tur: "muzik",
      sanatci: "Bir Sanatçı",
      baslik: "Bir Parça",
    });
    assert.deepEqual(dilimKimligi(ornek({ exe: "Spotify.exe", baslik: "Bir Sanatçı - Bir Parça" }), KAPALI), { uyg: "Spotify.exe", ad: "Spotify", tur: "muzik" });
    assert.deepEqual(dilimKimligi(ornek({ exe: "Spotify.exe", baslik: "Spotify Premium" }), ACIK), { uyg: "Spotify.exe", ad: "Spotify", tur: "muzik" });
  });

  it("video oynatıcıda dosya adı başlıktır; uygulama adı atılır", () => {
    assert.deepEqual(dilimKimligi(ornek({ exe: "vlc.exe", baslik: "ornek-film.mkv - VLC media player" }), ACIK), {
      uyg: "vlc.exe",
      ad: "VLC",
      tur: "video",
      baslik: "ornek-film.mkv",
    });
    assert.deepEqual(dilimKimligi(ornek({ exe: "vlc.exe", baslik: "VLC media player" }), ACIK), { uyg: "vlc.exe", ad: "VLC", tur: "video" });
  });

  it("medya başlığı 200 karakterde kırpılır, denetim karakteri taşımaz", () => {
    const k = dilimKimligi(ornek({ exe: "chrome.exe", baslik: `${"a".repeat(300)}\u0007 - YouTube - Google Chrome` }), ACIK);
    assert.equal(k?.baslik?.length, 200);
    const kisa = dilimKimligi(ornek({ exe: "chrome.exe", baslik: "Bir\u0007 Video  Adı - YouTube - Google Chrome" }), ACIK);
    assert.equal(kisa?.baslik, "Bir Video Adı");
  });

  it("proje: üretkenlik başlığı listedeki adı tam sözcük olarak içeriyorsa; en uzun ad kazanır", () => {
    const o = ornek({ exe: "Code.exe", baslik: "kulis.ts - ornek-proje - Visual Studio Code" });
    assert.equal(dilimKimligi(o, { basliklar: true, projeler: ["ornek", "ornek-proje"] })?.proje, "ornek-proje");
    assert.equal(dilimKimligi(o, { basliklar: true, projeler: ["ORNEK-PROJE"] })?.proje, "ORNEK-PROJE");
    assert.equal(dilimKimligi(o, { basliklar: true, projeler: ["rnek-proj", "kuli"] })?.proje, undefined);
    assert.equal(dilimKimligi(o, ACIK)?.proje, undefined);
  });

  it("proje yalnız üretkenlik türünde aranır", () => {
    const k = dilimKimligi(ornek({ exe: "chrome.exe", baslik: "ornek-proje belgeleri - Google Chrome" }), { basliklar: true, projeler: ["ornek-proje"] });
    assert.equal(k?.proje, undefined);
  });
});

describe("kulis-tur: kaynakta küçültme [K]", () => {
  // Her başlıkta aynı işaret; kimlikte yalnız medya başlığına izin verilen durumda görünebilir.
  const ISARET = "GIZLI-ISARET-9731";
  const basliklar: readonly [string, string][] = [
    ["Code.exe", `${ISARET}.md - depo - Visual Studio Code`],
    ["WindowsTerminal.exe", `${ISARET} komutu`],
    ["WINWORD.EXE", `${ISARET}.docx - Word`],
    ["Bilinmez.exe", `${ISARET} penceresi`],
    ["explorer.exe", `C:\\Belgeler\\${ISARET}`],
    ["Discord.exe", `#${ISARET} | Sunucu - Discord`],
    ["chrome.exe", `${ISARET} - Örnek Site - Google Chrome`],
    ["chrome.exe", `${ISARET} - Gmail - Google Chrome`],
    ["chrome.exe", `${ISARET} / X - Google Chrome`],
    ["msedge.exe", `${ISARET} - YouTube - [InPrivate] - ${EDGE}`],
    ["firefox.exe", `${ISARET} \u2014 Mozilla Firefox`],
    ["AcroRd32.exe", `${ISARET}.pdf - Adobe Acrobat Reader`],
    ["ApplicationFrameHost.exe", `${ISARET} - Ayarlar`],
  ];

  it("medya dışındaki hiçbir başlığın parçası kimliğe girmez (başlıklar açıkken de)", () => {
    for (const [exe, baslik] of basliklar) {
      const k = dilimKimligi(ornek({ exe, baslik, ad: "Uygulama", cerceve: exe === "ApplicationFrameHost.exe" }), ACIK);
      assert.notEqual(k, null);
      assert.equal(JSON.stringify(k).includes(ISARET), false, `${exe}: ${JSON.stringify(k)}`);
      assert.equal(kimlikAnahtari(k as NonNullable<typeof k>).includes(ISARET), false);
    }
  });

  it("başlıklar kapalıyken medya başlığı da girmez", () => {
    for (const [exe, baslik] of [
      ["chrome.exe", `${ISARET} - YouTube - Google Chrome`],
      ["Spotify.exe", `${ISARET} - ${ISARET}`],
      ["vlc.exe", `${ISARET}.mp4 - VLC media player`],
    ] as const) {
      assert.equal(JSON.stringify(dilimKimligi(ornek({ exe, baslik }), KAPALI)).includes(ISARET), false, exe);
    }
  });

  it("süreç yolu (kullanıcı klasörü) kimliğe girmez", () => {
    const k = dilimKimligi(ornek({ exe: "Code.exe", yol: `C:\\Kullanicilar\\${ISARET}\\AppData\\Local\\Programs\\Code.exe` }), ACIK);
    assert.equal(JSON.stringify(k).includes(ISARET), false);
  });
});

describe("kulis-tur: yoklayıcı satırı", () => {
  it("geçerli satır çözülür", () => {
    const o = ornekCoz(ornekSatiri({ exe: "Code.exe", baslik: "bir - iki", bostaMs: 1234, kilit: false }));
    assert.deepEqual(o, ornek({ exe: "Code.exe", baslik: "bir - iki", bostaMs: 1234, kilit: false }));
  });

  it("kilit ve boşta süre okunamadıysa null olur", () => {
    const o = ornekCoz('{"v":1,"pencere":false,"pid":0,"exe":"","yol":"","ad":"","baslik":"","bosta_ms":-1,"kilit":null,"cerceve":false,"cozuldu":false}');
    assert.equal(o?.bostaMs, null);
    assert.equal(o?.kilit, null);
    assert.equal(o?.pencere, false);
  });

  it("bozuk satır, yabancı sürüm ve hata satırı atılır", () => {
    assert.equal(ornekCoz("bozuk"), null);
    assert.equal(ornekCoz("[1,2]"), null);
    assert.equal(ornekCoz('{"v":2,"pencere":true}'), null);
    assert.equal(ornekCoz('{"v":1,"hata":true}'), null);
    assert.equal(ornekCoz('{"v":1,"pencere":"evet"}'), null);
  });
});
