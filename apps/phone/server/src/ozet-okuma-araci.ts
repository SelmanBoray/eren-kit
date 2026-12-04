/**
 * Ezber okumasının (Z12; `docs/OZET.md` "Okuma işi", EZBER.md §5.5) TEK aracı: stdio MCP sunucusu, tek araç
 * `ezber_notu_yaz`. Okuma işinin `claude -p` oturumu bunu `--mcp-config` dizgesinden başlatır.
 *
 * Bilerek hiçbir şey yazmaz, okumaz, ağa çıkmaz: yalnız `node:readline` ve stdin/stdout. Notu saklamak bu sürecin
 * işi değildir; servis notları oturumun `stream-json` çıktısındaki `tool_use` girdilerinden KENDİ denetimiyle alır
 * (`ozet-okuma.ts` `notlariAyikla`). Bu süreç yalnız modele geri bildirim verir: biçim hatası ya da 5 not sınırı.
 * Depodan, protokolden ya da servis modüllerinden hiçbir şey içe aktarmaz (`ozet-bagimlilik.test.ts`).
 */
import { createInterface } from "node:readline";

export const OKUMA_ARACI = "ezber_notu_yaz";
export const OKUMA_NOT_SINIRI = 5;

/** Modelin gördüğü şema; servis aynı kuralları `OzetNotGirdisi` ve ek eylemsizlik denetimiyle yeniden uygular. */
export const OKUMA_ARACI_SEMASI = {
  type: "object",
  additionalProperties: false,
  required: ["tur", "metin", "dayanak_gunler"],
  properties: {
    tur: { type: "string", enum: ["not", "oneri"] },
    metin: { type: "string", minLength: 1, maxLength: 600 },
    dayanak_gunler: { type: "array", maxItems: 31, items: { type: "string", pattern: "^\\d{4}-\\d{2}-\\d{2}$" } },
    oneri: {
      type: "object",
      additionalProperties: false,
      required: ["baslik", "tarih", "dk"],
      properties: {
        baslik: { type: "string", minLength: 1, maxLength: 80 },
        tarih: { type: ["string", "null"], pattern: "^\\d{4}-\\d{2}-\\d{2}$" },
        dk: { type: ["integer", "null"], minimum: 0, maximum: 1439 },
      },
    },
  },
} as const;

const ACIKLAMA =
  "Kullanıcıya kısa bir not ya da öneri yazar. En çok 5 kez çağrılır. Düz metin: bağlantı, komut, telefon numarası yok. " +
  "tur 'oneri' ise 'oneri' alanı zorunlu, 'not' ise yok.";

type Yanit = { jsonrpc: "2.0"; id: unknown; result?: unknown; error?: { code: number; message: string } };

/** Saf: bir JSON-RPC iletisine yanıt (bildirime `null`). `sayac` kabul edilen çağrı sayısını taşır. */
export const aracYaniti = (ileti: unknown, sayac: { kabul: number }): Yanit | null => {
  if (typeof ileti !== "object" || ileti === null) return null;
  const m = ileti as { id?: unknown; method?: unknown; params?: unknown };
  if (m.id === undefined || m.id === null) return null;
  const ok = (result: unknown): Yanit => ({ jsonrpc: "2.0", id: m.id, result });
  const metinSonuc = (text: string, isError: boolean): Yanit => ok({ content: [{ type: "text", text }], isError });
  switch (m.method) {
    case "initialize":
      return ok({ protocolVersion: "2025-06-18", capabilities: { tools: {} }, serverInfo: { name: "eren-ezber", version: "1" } });
    case "ping":
      return ok({});
    case "tools/list":
      return ok({ tools: [{ name: OKUMA_ARACI, description: ACIKLAMA, inputSchema: OKUMA_ARACI_SEMASI }] });
    case "tools/call": {
      const p = (m.params ?? {}) as { name?: unknown; arguments?: unknown };
      if (p.name !== OKUMA_ARACI) return metinSonuc("Bilinmeyen araç.", true);
      if (sayac.kabul >= OKUMA_NOT_SINIRI) return metinSonuc("Not sınırı doldu (5). Başka not yazma; bitir.", true);
      const a = (p.arguments ?? {}) as Record<string, unknown>;
      const metin = a.metin;
      if ((a.tur !== "not" && a.tur !== "oneri") || typeof metin !== "string" || metin.length < 1 || metin.length > 600) {
        return metinSonuc("Geçersiz not: tur 'not' ya da 'oneri', metin 1-600 karakter.", true);
      }
      if ((a.tur === "oneri") !== (typeof a.oneri === "object" && a.oneri !== null)) {
        return metinSonuc("Geçersiz not: 'oneri' alanı yalnız ve her zaman tur 'oneri' ise.", true);
      }
      sayac.kabul += 1;
      return metinSonuc(sayac.kabul >= OKUMA_NOT_SINIRI ? "Yazıldı. Sınır doldu; bitir." : "Yazıldı.", false);
    }
    default:
      return { jsonrpc: "2.0", id: m.id, error: { code: -32601, message: "yok" } };
  }
};

if (import.meta.main) {
  const sayac = { kabul: 0 };
  const rl = createInterface({ input: process.stdin, crlfDelay: Infinity });
  rl.on("line", (satir) => {
    // Aşırı uzun satır ayrıştırılmaz (oturum zaten sınırlı); bozuk JSON yanıtsız kalır.
    if (satir.length > 256 * 1024) return;
    let x: unknown;
    try {
      x = JSON.parse(satir);
    } catch {
      return;
    }
    const y = aracYaniti(x, sayac);
    if (y !== null) process.stdout.write(`${JSON.stringify(y)}\n`);
  });
  rl.on("close", () => process.exit(0));
}
