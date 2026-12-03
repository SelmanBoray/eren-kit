---
name: "devir"
description: "Session handoff: when the user says \"/devir\", \"devir notu yaz\", \"oturumu devret\", \"yeni oturuma geçeceğim\" or \"kaldığımız yeri kaydet\", writes a rich handoff note; in a new session, also reads the note when continuing earlier work."
---

# Devir

## Note folder
The root of handoff notes comes from the `BELLEK_DEVIR_DIR` env var; if unset, it is the `devir` folder under the `vault` folder in `bellek.toml`. To find it (Git Bash): `echo "$BELLEK_DEVIR_DIR"`; if empty, `vault` from `bellek yollar` output + `/devir`. The handoff index in a new session's context lists notes from the same folder; follow the paths there. Automatic notes live in the `oto/` subfolder, rich notes directly in the root.

## Writing a note
Don't guess the time; get it by command first (Git Bash): `date +%Y-%m-%dT%H:%M:%S%:z` (tarih field) and `date +%Y-%m-%d-%H%M` (file name).
Path: `<devir folder>/YYYY-MM-DD-HHMM-<slug>.md` (slug lowercase ASCII, hyphens). If a rich note already exists for the same session, update it instead of opening a new one.

Format (contract, parsed by the index reader; no line breaks in values). Write the note content in English, including `konu` (the title shown in every new session's index); keep quoted user text, file paths and commands verbatim. Frontmatter keys and enum values stay exactly as below.

```
---
tur: devir
oturum: <"Session ID" value from context, else ->
konu: <short English title>
proje: <main working folder or ->
tarih: <ISO 8601, time zone REQUIRED, e.g. 2026-11-08T19:30:00+03:00>
durum: devam | bitti | beklemede
---
## Where we are
## Next steps
## Open questions and decisions
## Relevant files and commands
```

Older notes may have Turkish content and headings (`## Neredeyiz` ...); read them as they are, and when updating one, rewrite it in English.

Rules:
- For personal/private work, `private: true` may be added to the frontmatter (the note won't appear in new sessions' index).
- At most ~2500 characters total. Not a conversation summary but the state a context-free session can continue from: file paths, commands, last test result, pending decisions.
- Never write secrets, passwords, API keys or personal data.

After writing, tell the user only these two lines, in Turkish as written (`<konu>` is the English title):
`Not: <yol>`
`Artık bu oturumu kapatabilirsin; yeni oturumda '<konu>'ya devam de, dizin otomatik gelir.`

## Continuing
In a new session, if the user wants to continue earlier work, read the relevant note from the handoff index in context. When the work is done, set the note's `durum` to `bitti`.
