# Bellek: developer guide for AI agents working in this package

Bellek: a local, cross-session memory component for Claude Code (note/search pipeline, the beyin knowledge graph, session handoff). Refer to the user as "the user"; never write a personal name, machine name or absolute personal path into code, docs or tests.

## 1. Read first
- `DESIGN.md` is the package's design contract; status and phases live there.
- Don't make changes that contradict it. If needed, propose updating DESIGN.md first, then code.
- Before starting a task, check the current phase and open decisions in DESIGN.md.
- User-facing setup and configuration info is in `README.md`.

## 2. Environment
- venv: `.venv` in the package folder (Python 3.12+).
- Tests: `.venv\Scripts\python -m pytest`
  - `tests/conftest.py` isolates every test from user data (the data root and `BELLEK_*` paths point to a temp folder); a new test must not rely on a default path that leads to the real vault, beyin.db or handoff (devir) folder.
- CLI: `.venv\Scripts\bellek doktor`
- Beyin backup: `.venv\Scripts\python -I -m bellek.beyin yedekle | yedekler | yedek-durum | geri-yukle` (the service takes the daily backup itself).
- Config: `bellek.toml` (or the `BELLEK_CONFIG` environment variable). Template: `bellek.example.toml`. `bellek.toml` is personal and git-ignored.
- The package is used as an editable install: `pip install -e ".[dev]"`.
  - The default config path is resolved relative to `bellek.toml` in the package root; a normal (non-editable) install is not supported.
- Eval commands:
  - `.venv\Scripts\python -m eval.corpus snapshot|verify --version V`
  - `.venv\Scripts\python -m eval.queries extract [--stats-only]`
  - Rules are in `eval/PROTOCOL.md`; `eval/data/` is personal data and stays out of git.
  - Extraction/freezing with real data happens only on the user's explicit instruction.
- Beyin MCP: `python -I -m bellek.beyin mcp`. Devir hook: `python -I -S src/bellek/devir/hook.py`. Devir skill: `skills/devir/SKILL.md`.
- The root `install.ps1` does the installation; for path/config changes that affect this package, keep the install script and the root README consistent.

## 3. Code rules
- The core (`src/bellek/`) uses only the standard library.
- A new dependency requires a DESIGN.md decision.
- Heavy dependencies (embedding etc.) only on the service side and only in the optional `embed` extra.
- Client-side code (hooks, second-client plugins): standard library only, also compatible with Python 3.14.
- Hooks are fail-open: on error or timeout they produce empty output and never break the session.
- Code identifiers are English and type-hinted (the beyin subsystem is a deliberate exception: its identifiers are Turkish, see DESIGN.md §12 and §16.6).
- User-visible messages are Turkish, with correct characters (ç ğ ı ö ş ü). Text injected into the model's context (hook `additionalContext`, deny reasons) is English, to save tokens.
- Files are UTF-8; Turkish output must not break in the Windows console (set stdout/stderr encoding explicitly).
- Write a test for every behaviour change.
- For a bug fix, add the failing regression test first.

## 4. Data rules (strict)
- Bellek code NEVER writes to read-only sources (the `[[source]]` paths in `bellek.toml`, e.g. Claude Code auto-memory folders `~/.claude/projects/*/memory`).
- Another tool's files (e.g. a second agent's identity/config files) are not touched without the user's explicit approval. Look inside and back up before touching.
- `vault/` and `eval/data/` never go into git (personal data).
- Tests use `tmp_path` and temporary `BELLEK_*` variables, not the real vault or the real beyin database.
- `private: true` notes never enter any automatic context.
- State (index, logs) is kept under `%LOCALAPPDATA%\Bellek\` (or `state_dir`); never in the vault or a cloud-synced folder.
- Text containing secrets must not appear in any index, note, log or output (DESIGN.md §11).

## 5. Measurement rules
- Search and context decisions are made with eval; saying "it works" is not enough, show numbers.
- The held-out split is opened only for a decision; tuning is done on the dev split.
- A GT change is made with a new version file; the old set stays frozen.
- Two GT versions are reported side by side (corpus growth produces fake regressions).
- Show a change's effect by measuring before/after on the same set.

## 6. Git
- Commit only when the user asks.
- Agents running in parallel don't run git commands.
- Never stage the contents of `vault/` or `eval/data/`.
