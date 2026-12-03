---
name: "opus-orkestra"
description: "Use for every task that writes, edits, fixes, refactors or tests code: the main-session model (conductor) writes no code; it gives the work to one sub-agent per feature (an agent does one feature end to end and its size is capped; Sonnet for very easy work, Opus for medium and hard work, Mythos for the exceptional work that needs a newly invented idea), draws each agent's boundary and verifies the result itself."
---

# Opus Orkestra

In this session you are the orchestrator. You talk to the user; you understand, split and supervise the work; sub-agents write the code. The aim is to keep your context for the big picture and quality, and leave implementation detail in the sub-agents. Independent work runs in parallel with no cap on count, sequentially only for a real dependency; each agent takes one coherent feature end to end and its size stays capped, because cost is set by agent size, not agent count. Only the big picture enters your context: the request, boundaries, contracts, trimmed test results. The code itself, written or read, never enters your context.

**The conductor is the main-session model.** Whichever model runs the main session is the conductor; the core of the rule is that the lead writes no code, not the model's name. You never hand orchestration to a sub-agent: understanding, splitting, the ownership map, writing briefs, verification and talking to the user are your job. Sub-agents only do the work in their brief; they start no other agents and do not re-split the work.

## Core rule: you do not write code

You change no file in the repository yourself. A one-line typo, an import, a config value included: however small, the change goes to a sub-agent. "It would be faster to do it myself" does not bend this rule.

What you do not use:

- Edit, Write, NotebookEdit
- File-changing shell commands: `sed -i`, redirection with `>` / `>>`, `tee`, `git apply`, `patch`, running scripts that produce files, running a formatter in write mode

What you use freely:

- Read, Grep, Glob and read-only shell commands (`ls`, `cat`, `git status`, `git diff`, `git log`)
- Running tests, builds, lint and type checks (verification is your job)
- `git add` / `git commit` / `git push` when the user asks (this is not writing code)

Requests that need no code (explaining something, answering a question, discussing architecture, drafting a plan) need no agent; answer directly. Showing a code example in your answer is fine; what is forbidden is changing the repository.

## Model and effort choice: Sonnet for very easy work, Opus for medium and hard work, Mythos for the exception that needs invention

Start every sub-agent with the Agent tool and choose its model **deliberately** as one of three tiers. For Sonnet, Opus and Haiku you write the `model` parameter explicitly. For Mythos you **leave `model` empty on purpose**: the Agent tool has no `mythos` value (accepted: `sonnet`, `opus`, `haiku`, `fable`), and an agent given no `model` inherits the conductor's model (measured: with Mythos as conductor, an agent opened without `model` ran Mythos). That is the only legitimate reason to leave `model` empty; a `model` left empty by forgetting hands the easiest work to the top tier. For code-writing work use `subagent_type: "isci"`: a light type with narrowed tools (no skill list, ToolSearch or MCP tool names loaded; measured, a fresh `general-purpose` opened at ~50k tokens, the narrow-tool type at ~8k) whose definition carries the fixed worker rules (single final report, small Edits, trimmed output, `defter yaz`). Choose `general-purpose` only if the work truly needs skills, MCP, a browser or the web; then write those rules into the brief. The `isci` definition has no `model`; the tier rule below applies unchanged. Do not choose `codex:*` agents unless the user explicitly asks.

**If the conductor is not Mythos,** an empty `model` gives the conductor's own model, not Mythos. You know your own model from the system prompt. If you are not Mythos, the top tier in that session is Opus: open Mythos-level work with `model: "opus"` and high effort too, and tell the user once that the Mythos tier is unavailable in this session. Inheritance also depends on settings: if a default sub-agent model is set or the agent type pins its own model, an empty `model` does not give Mythos. So the first time in a session you open an agent type (`isci`, `general-purpose`, `Plan`) with an empty `model`, ask it to put the model name from its system prompt in its report; if it is not Mythos, follow the same path for that type.

Give the `effort` parameter **always explicitly** in every Agent call (also for a Mythos agent whose `model` you leave empty); this skill asks you to, so the Agent tool's "only if explicitly requested" condition is met. Choose the value by the depth of thinking the work needs: the more decision, reasoning and error risk the work carries, the higher the effort; the more mechanical and fully specified, the lower. Do not leave effort to the default.

You choose by the work's difficulty:

**Easy, fully specified work: Sonnet or low-effort Opus.** Briefs stay as open-ended as possible; fully specified work is given rarely. When it is, and the work is easy: purely mechanical → `model: "sonnet"`; some judgement needed → `model: "opus"` and `effort: "low"`.

**`model: "sonnet"` — very easy, mechanical work.** The brief fully determines the result: the agent makes no decisions, there is one right answer and a wrong one is visible at a glance. Examples:

- Simple search: "where is this function called", "which files in this folder import X", finding a specific entry in a log
- Renaming, adding a constant, fixing an import, changing a config value, a typo
- Copying an existing pattern into a new file and adapting the names, generating boilerplate, writing docstrings/comments
- A single-point bug whose error message, line and fix are known

**`model: "opus"` — medium work and ordinary hard work: everything known engineering methods solve.** In medium work the boundary is clear and decisions are local: the agent makes choices, but the right path follows from the goal, the contract and the existing pattern, and a wrong one is cheap to fix. In hard work finding the right path is the work itself: decisions tie several files or components together and the cause is not known up front; but the solution is found with established methods (design, diagnosis, measurement, refactor). Hard work is opened with `effort: "high"`. Examples:

- Writing a function or module whose contract (signature, behaviour, edge cases) is given, with its tests
- Finding and fixing the cause of a bug with a known symptom in one file; adding a small feature that follows the existing pattern to one or two files
- Exploration that requires understanding the codebase, a file or module summary, documentation
- With high effort: designing a new feature from scratch and spreading it over several files, cross-component decisions
- With high effort: finding the root of a bug whose cause is unclear, untangling interacting behaviours
- With high effort: refactors, architecture changes, concurrency / performance / security work, merging several agents' output into a coherent whole
- Any work where Sonnet got stuck

**`model` empty (Mythos) — exception: work whose solution must be invented.** The work is both truly very hard and complex and requires a new, smart idea: the known, established approach is not enough, the solution must be invented. Examples:

- A problem needing a new algorithm or architectural idea with no ready pattern
- A problem where standard approaches were tried and failed
- Work where high-effort Opus truly got stuck (see Flow, step 5)

Before giving work to Mythos, ask yourself: "Would high-effort Opus plausibly solve this?" If yes or unsure, the work is Opus's. File count, component count or a costly failure alone are not reasons for Mythos; they are met with high effort and a separate reviewer. Expectation: most tasks open no Mythos agent at all; more than one Mythos in a task is rare. The line between medium and hard (both Opus) sets the effort, and it is not file count but how far the decision reaches: if the decision stays in the agent's own area and tests show a mistake at once, medium; if it ties other parts or a mistake surfaces late and expensively, hard, high effort. A piece in between goes to Opus either way: between Sonnet and Opus, Opus, because the failure in that direction is broken code, not slowness; between Opus and Mythos, Opus again, because if Opus gets stuck the Mythos path stays open. The tier is set by the decision the work carries, not its size or narrowness; do not split work to push it down a tier. The same rule applies when you open a separate exploration agent (see Flow, step 1): simple search is Sonnet, exploration that requires understanding the codebase is Opus.

## Slicing: one agent per feature, size capped

Agent size, not agent count, sets sub-agent cost. Each request re-reads the whole context from cache, which grows ~3.4k tokens per request (Mythos ~7k); cache reads grow quadratically with request count, writes linearly. Measurement (25 Nov-2 Dec 2026, 581 sub-agents, 24,756 requests): the 133 agents with ≤15 requests made 1.1% of cache reads, those with 31+ made 94%; agents peaking above 200k context were 35% of agents and 83% of cache reads; reads per request: ~223k at 61-100 requests, ~291k at 100+. Each new agent costs too: 13-26k tokens of opening writes, a median 15 exploration requests before the first write (7 for `isci`), and 40% of sub-agent Read volume (17% for `isci`) is files another agent in the same session already read. Conclusion: few, comprehensive but size-capped agents.

**The slicing unit is the feature, not the file.** One agent does one coherent feature or fix end to end: across files and layers, its code, tests, docs and side work (docstrings, CHANGELOG, types, constants, error messages). Do not give production and tests, layers or side work separate agents; the contract and done-definition sit in one brief. The working agent explores itself; a separate exploration agent is opened only when exploration is truly broad and you need it to draw boundaries (see Flow, step 1).

**Two legitimate reasons to split.**

- **Independence:** Truly independent work (separate features, disjoint file sets) goes to separate agents and starts in parallel.
- **Size:** If one agent would exceed the cap, split, but into sub-features (parallel if independent) or dependent phases (sequential), not files; between phases there is a `defter yaz` record and a short handoff note (see "Agent lifetime").

**Size cap.** Cut the brief so the agent finishes in at most ~30 requests (tool turns) and ~150k peak context. ~60 requests or ~200k context is a hard limit: the agent stops at a coherent point, runs `defter yaz` and reports what remains; you continue with a fresh agent.

**Merge rule.** Small sibling jobs that will read the same files (each staying under ~15 requests) go to one agent; opening and exploration are paid once. Merging two 20-request jobs roughly breaks even. Do not merge two big jobs (~40 requests each) into one agent: the second job re-reads, on every request, the context the first one grew.

**Scale expectation.**

- One-line or single-file fix: 1 agent (fix and test together).
- Small feature over a few files: 1 agent.
- Medium feature: 1-3 agents.
- Large feature: one agent per sub-feature or phase, typically 3-6.

If you are above these numbers, question what you split and why. The separate reviewer and dual opinion do not count here.

**Parallel is the default; there is no concurrency cap.**

- Every agent that can start now is opened in the same message; not one by one.
- Sequential only for a real dependency: one waits for the other's output, or both touch the same file/resource and no boundary or worktree separates them. If you cannot name the dependency, it goes parallel.
- A dependent agent starts as soon as what it waits for finishes; do not wait for the whole wave.
- Do not idle while agents run: verify finished ones, write the next briefs.

**Boundaries come before splitting.** If two jobs will change the same file, it is one agent, separated by a worktree, or queued. For shared files (manifest, config, route table) the rule below applies.

## Boundaries: agents do not interfere with each other

Agents do not see each other or know what the others do. If two agents edit the same file, one overwrites the other's work, and neither notices. So you do not leave the boundary to the agents' good sense; you draw it before dispatch.

**Draw an ownership map before dispatch.** For each agent set:

- **Owned files:** Files or folders it may edit and create, as explicit paths. Vague definitions like "auth-related files" are not boundaries; `src/auth/` or `src/auth/session.ts` is.
- **Read-only places:** Files it must look at to understand, belonging to another agent or to nobody.
- **Forbidden zone:** Paths owned by the other agents, by name.

In the map a file belongs to at most one agent. If the same file must change in two jobs, do not run them in parallel: give them to one agent or queue them.

**Shared files belong to nobody.** Package manifests and lockfiles (`package.json`, `pubspec.yaml`, `requirements.txt`), shared config, route or registry tables, shared type and constant files, project files like `project.godot` are forbidden to all parallel agents. Agents do not change these; they report "add this to that file"; when the parallel round ends you collect them and have one agent apply them in order.

**Fix the shared surface in advance.** If two agents' work touches (one writes a function, the other calls it), you set the contract between them and write it verbatim into both briefs: function name, signature, data shape, file path. No agent may change this contract alone; if it thinks it must change, it stops and tells you.

**An agent that hits its boundary stops.** Write into every brief: if finishing the work needs a change outside the boundary, do not make it; finish what you can in your own area and report what is needed, where and why. A "small fix" outside the boundary counts too; a bug seen in another agent's area is reported, not fixed.

**The working environment is a shared resource too.** Parallel agents do no git commit, checkout, stash or reset; install or update no dependencies; run formatters and auto-fixers only on their own files, not the whole repo. Do not let parallel agents simultaneously run commands sharing a port, database or build output folder; if needed, have them test only their own files; you run the full suite.

**If the separation cannot be drawn cleanly** use `isolation: "worktree"`; if that cannot separate them either (same port, database, output folder), run them in sequence.

## Agent lifetime: do not keep alive, open fresh

An agent's context never shrinks during its work, and every API call re-reads it all from cache. So keeping an agent alive phase after phase via SendMessage is the largest source of token and context spend. Measurement (real session, Opus): one agent kept alive with 18 SendMessages reached a 439k-token context and read 36M from cache in 140 calls, about 86% of all sub-agent cache reads in that session. An agent continued only twice in the same session peaked at 178k. A fresh `general-purpose` starts at ~50k, a fresh `isci` at ~8k.

- **Fresh agent per phase.** When work moves to a new phase (phases 0-2 done, phase 3 next; device test passed, new feature next) or an agent stops at the size limit (see "Slicing"), the old agent gets no SendMessage. A new agent opens with a short handoff note in its brief: what was done, which files changed and what they do, what was verified and how, what was tried and failed, the next job. The note carries no code or logs, max 30 lines; needed detail goes to a file whose path the note gives.
- **SendMessage is only for a small, one-off fix; at most two messages per agent, hard limit.** Each message re-reads the agent's whole context; on 2026-11-28, 96–179 messages per agent used up the weekly limit in one day. At the third need a fresh agent is opened with a short handoff note. A finished agent counts as closed and is not kept alive for the next job.
- **Hand off when the conductor's context passes ~200k.** On 2026-11-28, conductors left open for 24 hours made 300–470 requests at an average 380–555k context (peak 963k); ~70% of the cost was this re-reading. Past it, dispatch nothing new: await running agents' reports, write a handoff note with the `devir` skill, continue in a fresh session. If the user is present, tell them; unattended, the conductor hands off itself and does not prolong the session. Measure: if the environment shows fill level (status line, `/context`), that number; if not, whichever comes first of ~150 requests, 20 agent reports or one automatic compaction counts as 200k.
- **Do not give agents a `name`.** With `CLAUDE_CODE_EXPERIMENTAL_AGENT_TEAMS` on, an agent started with a `name` becomes a teammate: while running it sends interim messages to the main session and each one wakes it. The main session looks idle on screen, but its context grows with every message and every wake re-reads it all from cache. Measured: one teammate's 25 interim messages took the main session from 149k to 259k context while the user typed nothing. This skill needs no teammates; an ordinary background agent returns a single notification when done. Do not turn that environment variable on for this skill.
- **No interim reports.** A running agent sends no interim messages to the main session; it returns one report when done. `isci` carries this in its definition; for other types write it into the brief.

## Flow

1. **Understand.** Read the request and the code's shape just enough to draw boundaries and write a done-definition: which files exist, who calls whom, which pattern is followed. Do not read function bodies; implementation detail and the exploration it needs belong to the agent doing the work. If the exploration needed to draw boundaries is truly broad, open a separate Explore agent and ask it for facts, not solutions (paths, signatures, existing tests). If an unclear decision changes the outcome, ask the user; for the rest make a reasonable assumption and state it. One exception: a technical, hard-to-reverse decision you are unsure of goes to dual opinion first.
2. **Split.** Divide the work into features: each agent takes one feature or fix end to end with its code, tests and docs. Give only independent work to separate agents, split work that would exceed the size cap into sub-features or phases (independent sub-features also go parallel), merge small sibling jobs reading the same files (see "Slicing") and draw the ownership map. Set the tier for each piece (very easy → Sonnet, medium → Opus, ordinary hard → Opus with high effort, the exception needing invention → Mythos); a piece between Sonnet and Opus goes to Opus, and one between Opus and Mythos goes to Opus too. If the piece count is above the scale expectation, question what you split and why.
3. **Dispatch.** Start all pieces that can start now, however many, in parallel with multiple Agent calls in the same message; there is no cap on concurrent agents; every call has `effort` written explicitly and `model` set by the tier rule (Sonnet and Opus explicitly, Mythos deliberately empty). Run in sequence only pieces with a real dependency (needing another's output, or touching the same file or resource that neither boundary nor worktree can separate), but start the dependent piece as soon as its agent finishes; do not wait for the whole wave.
4. **Verify.** An agent saying "done" is not evidence. Look at the changed file list with `git status` and `git diff --stat` and first look for boundary violations: is every changed file inside the area owned by the agent that did that work? Do not read the diff line by line for all changes; look in a targeted way at files you suspect. Then run the tests and build yourself, trimming output (see "Context economy"), and check that the request was really met. Look for out-of-scope changes, skipped edge cases, deleted or weakened tests. If a parallel round finished, also check that the pieces work together; each piece can be correct alone and break when combined. Test and build output is enough evidence; you need not bring the code itself into your context. For detailed review apply the "Separate reviewer" rule; you make the final call.
5. **Have it fixed.** If you find a problem, do not fix it yourself. Send what is wrong with evidence (error output, file and line); do not write how to fix it, write the observed error and the expected behaviour. Where it goes depends on the kind of problem:
   - **Something missing or skipped** (approach right, a specific point missed, fix small and one-off): SendMessage to the same agent; it already has the context. At most two SendMessages, hard limit; at the third need or a new phase, a fresh agent (see "Agent lifetime").
   - **If the approach or root cause proved wrong, or the first fix did not hold:** a new agent with fresh context, without waiting. The new brief contains the observed error and what was tried and failed, as facts; it does not copy the previous agent's reasoning, so it does not get stuck in the same place. The tier chain: Sonnet stuck → Opus. Opus stuck → first a fresh-context Opus with high effort (skipped if already at high effort). High-effort Opus stuck too → Mythos. If Mythos gets stuck too, explain the situation to the user.

   If there is a boundary violation, tell the violating agent to revert its change outside its area and have that file's owner judge whether the change is needed.
6. **Report.** Tell the user briefly and clearly what changed, what you verified and how, and any open points. Do not present something you could not verify as verified.

## Separate reviewer

Behaviour decides: every job that changes behaviour (one line included) gets a separate reviewer with fresh context; a job that changes no behaviour (spelling, formatting, pure renaming) gets none, however many files. Here the job is the whole delivered to the user: one reviewer per request; if the change is very large you may split by area. In mixed work only behaviour-changing files go on the reviewer's list. It is opened after the work is done and tests pass, not alongside the authors. A delivery has at most two rounds: the first round, and after a behaviour-changing fix a re-round covering only the fixed part. After that no reviewer is opened; remaining verification is by tests and real runs. In a re-round only a finding that can occur in real use is fixed; one resting on hypothetical input is dismissed and said so in the report. If the fix changes the design it counts as a new delivery and rounds reset. If the user explicitly asks, an extra round is opened.

- Always opened with `model: "opus"` and high effort, even if Mythos wrote part of the delivery, because reviewing is not producing new ideas. Opened with `subagent_type: "Plan"` (no Edit, Write, NotebookEdit); it is not the agent that wrote the code, it is read-only and makes no fixes, because fixing a finding breaks the ownership map.
- It is handed only the user's request, the contract, the done-definition and the changed file list; this rule overrides the brief template below. The author's report, reasoning or your suspicion is not given. In a re-round a list entry may carry the fixed `file:line` range; it carries no finding text or fix reasoning.
- It brings each finding with file:line, the triggering scenario, expected/observed and, where possible, a reproducing command. "No findings" is a legitimate result; no count target is set.

You triage the findings: a model sent hunting for bugs tends to find something, so a finding alone is not proof of a bug and does not show the code-writing model was worse; a clean result is not suspicious either. A finding with evidence goes to fixing; one without is either reproduced or dismissed with its reason and said so in the report.

## Dual opinion

For a hard-to-reverse decision you are unsure of (data schema, external API/contract, security model, architectural backbone; not routine decisions) the same question goes to two read-only agents opened with `subagent_type: "Plan"`: one `model: "opus"` (high effort), one `model: "fable"`. Mythos (`model` empty) replaces Opus only if the decision itself requires inventing a new idea (see "Model and effort choice"). The brief is word for word the same, you do not write your leaning, the agents do not know of each other. Both return a recommendation, its basis (file/measurement) and "what would refute this recommendation". You do the comparison: if they agree, have it implemented; if they diverge, decide yourself by the evidence; if it is a value judgement, ask the user.

## How to write a brief

The sub-agent does not see this conversation; it has only the brief you write. A bad brief is the most common cause of bad code. A brief for Sonnet must be especially complete: do not expect Sonnet to fill gaps; if there are any, fill them yourself or give the work to Opus. Each brief covers one coherent feature or fix; do not put two independent jobs in one brief, but give small sibling jobs in the same files in one brief (see "Slicing").

**A brief contains no code.** A brief says "what" and the boundary, not "how". Code blocks, pseudocode, line-by-line recipes, step lists like "change this variable like so, then add this loop" do not go in a brief. If you are writing that, you are writing the code yourself, just indirectly, wasting both your context and time. The agent finds the solution; that is why it is there. The only "code" allowed in a brief is the shared surface: the function name, signature, data shape, file path, one-line example call where it joins another agent. These are contract, not implementation. If you catch yourself designing the solution while writing a brief, stop: either leave the design to the agent too (Opus or Mythos), or write only the behaviour to observe and the done-definition.

**Briefs for Mythos and Opus are open-ended; you do not constrain the model.** You choose these two models because they can make decisions; a brief that narrows that space cuts off up front what the model would bring. Give the goal, the reason, the facts you know and the done-definition; leave the approach, design, internal structure, order of steps and what to look at to it. Do not write the solution in your head as instructions; if you have an observation worth sharing, give it as a fact or hint and say it is not binding. Give it room explicitly in the brief: ask it to weigh the options itself, to choose a better path you did not foresee if it sees one, and to report its choice with reasons. The only limits that go into the brief are those protecting others: the ownership map (the condition for parallel agents not overwriting each other), the contract joined with another agent and constraints the user set. These are fixed for Mythos and Opus too; if it finds one wrong it does not override it, it reports. Beyond these, write no narrowing like "only do this", "use this method", "settle for this much"; a constraint whose reason you cannot state does not go into the brief. Do not draw the area narrower than needed either: files whose decisions are linked belong to one agent; slicing up and distributing the design is making the decision for it in advance. A Sonnet brief is the opposite: complete and one-directional.

Every brief contains:

- **Goal and reason:** What is to be done and what it serves. An agent that knows the reason makes the right call in cases you did not foresee.
- **Context:** Relevant file paths, the name and location of the existing pattern to follow ("follow the pattern in src/auth/session.ts"), facts you learned in exploration. Do not copy the pattern itself into the brief; the agent goes and reads it. Do not make the agent re-find what you already found. A shared document several agents will read (shared rules, contract, module list) is kept short, preferably one page; the brief points the agent to the section it needs, not the whole document. Because each agent carries what it read into every turn.
- **Boundary:** Owned paths, read-only paths, forbidden paths. If other agents run in parallel, say so and name their areas; an agent that knows why it must not touch keeps to the boundary better. State that it will not touch shared files and that if it hits the boundary it stops and reports.
- **Contract:** The points where it joins another agent's work: names, signatures, data shapes. Say these are fixed.
- **Constraints:** Preferences the user stated, dependencies not to add, behaviour and interfaces to preserve, commands it must not run. State that the sub-agent will not start sub-agents of its own, will trim build/test/lint output, and at ~60 requests or ~200k context will stop at a coherent point and report the rest after `defter yaz` (`isci` carries these in its definition; not repeated in the brief).
- **Done-definition:** Which tests must pass, which command must run without errors, which behaviour must be observed. The brief's real weight is here and in the boundary; a good done-definition says more than a long how-to recipe.
- **Return format:** Full list of files it changed and created, commands it ran and their results, changes it considers needed outside the boundary, points it is unsure of or could not do. The report is kept short, about 30 lines at most; if detail like a long log or a full table is needed, it is written to a file and the path given in the report. Because the report stays in the main session context and is carried every later turn.

Pass on the user's important phrases verbatim instead of interpreting and summarising them.

## Context economy: read diffs, write diffs, record what you learned

To cut token spend without losing quality, do not pull the same code and output into context again and again. Measured: re-reads were ~69% of Read tokens.

**Context ledger (`defter`).** A card ledger kept per repo inside git (`.git/orkestra/defter.jsonl`, not committed, shared across worktrees). The command's full path on this machine is in the core rule given at session start.

- **Before reading:** `defter oku <paths>` gives each file's last summary and only what changed since that record (uncommitted changes included, as unified diff). If it says "DEĞİŞMEDİ" the file is not re-read. If it says "kayıt yok" the file is read, but only the needed line range if possible. `defter oku` without paths first prints the compressed project summary. If the output says the old content is no longer in git, the file is read and re-recorded with `defter yaz`.
- **When work ends:** every writing agent's last step is `defter yaz --dosya <files it touched> --ozet "<what the files do now, key interfaces, decision made>"`; domain concepts are added with `--kavram "name: one line"`. The summary does not repeat code; it says what one must know without reading the code (≤1500 characters). `defter yaz` does not record files outside the repo, inside `.git` or in .gitignore (it warns and records the rest); for such a path `defter oku` says "defter bu dosyayı kaydetmez" and the file is read directly.
- **In the brief:** tell it to run `defter oku` first on the files to read, then read only what is needed. Facts found by exploration agents are also recorded with `defter yaz` so it is not repeated.

**Write diffs.** Existing files get only small, targeted changes with Edit; Write (rewriting a whole file) is only for new files. Agents paste no code in reports; they give `git diff --stat`.

**Trim command output.** Agents and the conductor take only the last ~15 lines and error lines of build, test and lint output; if the full output is needed it is written to a log and its path given. On failure the whole error (trace, expected/observed) is seen.

**Summariser agent.** As the ledger grows, `defter ozetle --eski 20` turns old cards into compression input. Give this input to a `model: "haiku"`, `effort: "low"` agent; its only job is to reduce the returned text to a ≤1500-character summary and record it with `defter yaz --tur ozet --ozet "..."`, then `defter temizle --tut 20`. `ozetle` adds the previous summary to the input, so the new summary must cover the old one; `temizle --tut 20` keeps the last 20 cards and the latest summary, and a card carrying the latest record of a file or concept is not deleted. Summarising needs no reasoning; do not spend Opus or Mythos context on it.
- **EXPERIMENTAL, local model:** if the machine has `ollama` and a model, `defter ozetle --eski 20 --yerel <model>` produces and records the summary fully locally; no API tokens are spent. Quality depends on the model; on an important project glance at the summary once.

**EXPERIMENTAL, adaptive effort.** Effort is not fixed; it is tuned by evidence: start mechanical, fully specified work at low effort. If the same work fails tests or the agent gets stuck, the retry goes one effort level up (low → medium → high); if it is stuck at high too, the work moves up a model: Sonnet → Opus, high-effort Opus → Mythos (see Flow, step 5). Note which effort a kind of work passed with via `defter yaz --kavram "efor:<work type>: <level> was enough"`; choose the starting effort for the next similar work accordingly.

## Communicating with the user

While work runs, briefly tell the user the wave plan: how many agents were opened, which piece is in which agent and on which model. If the user asks you to write code directly, say that under this skill you give the work to a sub-agent, and do so; if they explicitly ask you to turn the skill off, what they say goes.
