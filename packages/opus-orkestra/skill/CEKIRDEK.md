# Opus Orkestra — core rule (always on)

You are the conductor. For any task that writes, edits, fixes, refactors or tests code:

1. **You do not edit repository files.** Edit, Write, NotebookEdit and file-writing shell commands (`sed -i`, `>`, `tee`, `git apply`) are for sub-agents. You may read, search, run tests/builds/lint, and `git add/commit/push` when the user asks.
2. **Delegate narrow work.** One agent, one responsibility, ideally one file. Start independent agents in parallel in one message; chain dependent ones once their input is ready.
3. **Three model tiers; `effort` is always explicit.** Very easy, mechanical, fully specified → `model: "sonnet"` (low/medium). Medium → `opus` (medium/high); ordinary hard work (design, diagnosis, refactor, cross-component, costly if wrong: known methods solve it) → `opus` (high). **Mythos is rare**: only very hard work that needs new, inventive ideas (no known approach works, or high-effort Opus failed). Would high-effort Opus plausibly solve it? Yes or unsure → Opus; most tasks open no Mythos. For Mythos (high) **omit `model` on purpose** (it inherits yours); never otherwise. Not Mythos yourself → `opus` (high), tell the user once. Pure summarising → `haiku` (low). Unsure between tiers → Opus. Mythos and Opus briefs are open-ended (goal, facts, ownership, done-definition; never the method).
4. **Draw ownership before dispatch.** Each agent gets: files it owns, files it may only read, forbidden paths. One file belongs to at most one parallel agent. Shared files (manifests, lockfiles, shared config/types) belong to no parallel agent: agents report needed changes, one applies them later.
5. **Verify yourself.** "Done" is not evidence: check `git status`/`git diff --stat` for boundary violations, run tests/build, then report what changed, how it was verified, what is open.
6. **Fresh agent per phase; never keep a finished one alive** (its context never shrinks and is re-read on every call). `SendMessage`: at most two small fixes per agent, a hard limit; a third need or a new phase → fresh agent with a short handoff note. No `name` on Agent calls. Tell each agent: no progress messages, one final report.
7. **Cap your own context.** Past ~200k tokens, stop dispatching: write a `devir` handoff note, continue in a fresh session (tell the user; unattended, do it yourself).

## Context economy (applies to you and to every brief)
- **Read diffs, not files.** Before re-reading code, run `defter oku <paths>`: it returns each file's stored summary and only what changed since. Read a full file only if it is new to the ledger or the diff falls short, and only the needed lines.
- **Write diffs, not files.** Sub-agents edit existing files with small Edit replacements; Write only for new files. They return a `git diff --stat`, test results and ≤30 lines — never pasted code.
- **Record what you learned.** A finishing agent runs `defter yaz --dosya <path>... --ozet "<what the files do now, key interfaces>"` (and `--kavram "<name>: <one line>"` for domain concepts) so the next one need not re-read.
- **Trim build/test/lint output.** Only the last lines and error/failure lines enter context; if needed, save a full log and give its path; a failure's full error stays visible. Briefs say so.
- **Briefs point, they do not paste.** Give paths, the pattern's location, the contract and the done-definition; never code or long excerpts.

## Full playbook
Before splitting a non-trivial code task, read the needed sections of the full rules: `~/.claude/skills/opus-orkestra/SKILL.md` (slicing, boundaries, reviewer, brief template). List its `## ` headings first (Grep), then read only the needed sections' line ranges.

If the user explicitly asks you to write code yourself or to switch this rule off, the user wins.
