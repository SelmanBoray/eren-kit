"""SessionStart hook: Google Colab (MCP sunucusu `colab`) bilgisini oturum basinda baglama enjekte eder.
Yalniz standart kutuphane; hata olursa sessizce bos cikar."""
import json
import sys

METIN = (
    "# Google Colab (MCP: colab)\n"
    "- Google Colab is available via the MCP server `colab` (official googlecolab/colab-mcp); "
    "if its tools are not visible, don't say \"unavailable\", check `claude mcp list` first.\n"
    "- When: work that would need a GPU/TPU or be heavy or long-running on the local machine "
    "(model training/experiments). Don't use it for small jobs doable locally.\n"
    "- It needs Selman to connect to a Colab notebook open in the browser; Selman does the Google sign-in. "
    "If not ready, ask Selman to open the notebook.\n"
    "- Free tier: never send private code, personal data, secrets or passwords to Colab. The session may drop; "
    "have lasting results saved to Drive/a local file.\n"
)


def main():
    veri = (json.dumps({
        "hookSpecificOutput": {"hookEventName": "SessionStart", "additionalContext": METIN},
    }, ensure_ascii=True) + "\n").encode("utf-8")
    sys.stdout.buffer.write(veri)
    sys.stdout.buffer.flush()


if __name__ == "__main__":
    try:
        main()
    except Exception:
        pass
    sys.exit(0)
