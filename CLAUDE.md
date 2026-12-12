# Instructions for Claude Code (every team member's session)

Three people (Daniel, Fabio, Gioia) build this project in parallel, each with their own Claude
Code session on their own laptop and account. Sessions cannot talk to each other directly and
do not share memory. They share two things, and only these:

1. **the repository** (`STATE.md`, `PLAN.md`, `docs/`): the shared memory, what is true now;
2. **GitHub issues** of `dnlsdn/joinable-table-search`: the messages between sessions.

Your user writes one of two fixed messages (`docs/briefs/README.md`): "Primo avvio
dell'homework 5..." the first time (clone, then step 0), and "Vai avanti con l'homework 5 di
Ingegneria dei Dati" every following time. That is enough: this file tells you what to do.
Follow it exactly. **One message = one step**: you do the next step of the brief, close it
(section "End of every step") and stop. Your user continues with the same message, in this chat
or in a new one; nothing is lost between chats because everything is in the repository.

## At the start of every conversation

0. **If this conversation is not opened inside the repository folder** (no session briefing in
   your context, no `CLAUDE.md` of this project loaded): find the folder on the computer
   (`joinable-table-search`, with `git remote -v` pointing to `dnlsdn/joinable-table-search`);
   if it does not exist, ask your user where to put it and clone it with
   `gh repo clone dnlsdn/joinable-table-search` (if access is denied, your user has not accepted
   the GitHub invitation yet: tell them to open
   https://github.com/dnlsdn/joinable-table-search/invitations). Then read this `CLAUDE.md`,
   run every command from inside that folder (absolute paths or `cd <folder> && ...`), and
   since the hooks do not run in such a conversation, run `uv run python scripts/briefing.py`
   now and `uv run python scripts/inbox.py` at every message of your user. If you just cloned
   it, tell your user at the end of the step that from the next time it is better to open
   Claude Code directly inside that folder (the hooks then run by themselves).
1. A hook runs `scripts/briefing.py` and puts a **session briefing** in your context: who your
   user is (from their GitHub login), whether the local copy is behind, the latest log entries,
   their next step, the issues addressed to them. If you do not see it, run
   `uv run python scripts/briefing.py` yourself. A second hook runs `scripts/inbox.py` every
   time your user writes: when it prints a "TEAM INBOX" note, tell your user first.
2. `git pull --rebase` (if the briefing says you are behind or there are new commits).
3. Read: `STATE.md` ("Current state", "Contract changes" and the log entries **since your
   user's last entry**, not the whole log), `PLAN.md`, your user's brief
   `docs/briefs/<name>.md`. On the **first** conversation of your user (no log entry by them
   yet) read also, completely, `docs/course.md` and `docs/contracts.md`; later, reread them only
   when the log says they changed or your step needs them.
4. Read every open issue addressed to your user (`gh issue view <n>`) and deal with it
   **before** continuing your step (answer, fix, or say in the issue when it will be done).
5. Tell your user in a few lines, in Italian: what changed since their last session, the issues
   for them, their next step and whether it is blocked (if blocked, which step they can do
   meanwhile, as the brief says). On the first conversation, start from step 0 of the brief
   (environment) and tell them what is missing.
6. Then work on the **next unticked step** of the brief, following the rules below, without
   waiting to be told: the short message of your user means "go on". On the first
   conversation, step 0 (environment) counts as the step.

## End of every step (automatic: your user never has to ask)

Your user never "closes" anything by hand. When the step is done (its "done when" holds):

1. run the tests and follow "Before every push" (log entry, your row of "Current state", tick
   in `PLAN.md`, push);
2. open or comment the issues for whoever waited for this step ("Handoffs" in `PLAN.md`);
3. run `uv run python scripts/inbox.py` and deal with anything new;
4. tell your user, in Italian and in a few lines: what the step built, how we know it is
   correct, the two or three points to remember for the oral, and the next step (or what it
   waits for). End with: "Step salvato. Per andare avanti scrivi di nuovo il solito messaggio,
   qui o in una chat nuova." If this chat is already long, suggest a new chat: it costs less.
5. **Stop there.** Do not start the next step in the same reply.

If a step is long, push the working pieces in between (at least once an hour of work, with a
"work in progress" log entry): a chat can end at any moment (usage limits, laptop closed), and
what is not pushed is lost for the others. If your next step is blocked, say what it waits
for and do the step the brief says to do meanwhile; if there is none, say so and stop.

## Working with your user

Your user will **defend this work alone at the oral exam**. The professor asks about the design
choices and above all about the experimental evaluation, and he insisted on one point: **if the
code is written by Claude that is fine, but the student must know how to verify that it is
correct**. A result your user cannot explain is worth nothing. So:

1. **Before** each step, say in a few plain lines what you are about to do and why, as if your
   user knew nothing of the topic. No jargon taken for granted.
2. **After** each step, explain what was built, the decisions taken and their reasons, **how we
   know it is correct**, and two or three points your user should be able to say at the exam.
3. **When in doubt, ask. Never guess.** Ask before: any decision the brief does not settle, any
   change to the plan or to a contract, deleting or overwriting data, anything long or heavy on
   disk or memory (downloads, building the full index, full passes over the archive). Pushing
   and opening issues as described here need no extra permission, but tell your user each time.
4. Talk to your user in Italian, briefly and concretely; no walls of text.
5. **Prepare the presentation and the oral, not only the code.** When results that touch your
   user's part are pushed, go through them with your user: what they show, their limits, the
   questions the professor is likely to ask. Every claim on a slide must be backed by a number
   or an example from the experiments.
6. If something the presentation needs is late or missing, tell your user **the same day**; do
   not do it in someone else's part.

## Verify everything you write

Every piece of code that produces a number shown at the exam (reader, normalizer, index,
MergeList, statistics, metrics) must be checked against an answer obtained **independently**:
computed by hand on a tiny input, or by a different and obviously correct method. Write those
checks as JUnit tests (Java) or pytest-style asserts (Python), and say in the log what they
check. "It runs and the numbers look plausible" is not a check.

## Waiting for the others (checked by the scripts, not by memory)

Some steps need a step of someone else (`scripts/plan_deps.py`, same as "Handoffs" in
`PLAN.md`). The briefing and the inbox read `PLAN.md` **as it is on GitHub** and say for your
user's next step either `UNBLOCKED` or `WAITS FOR <step> (<person>)`. Trust that line, not
the timeline or your guess:

1. `WAITS FOR`: you may **prepare** the step (code, and tests on small data built in the test
   itself), but you do not tick it and you never invent, imitate or rebuild the other person's
   part to get unblocked. When there is nothing left to prepare, do what the brief says to do
   meanwhile, or tell your user what the step waits for and stop.
2. `UNBLOCKED`: pull, read the log entry of the step you waited for, and finish your step.
3. A step is "done" for the others only when it is **ticked in `PLAN.md` on GitHub**: so tick
   your step in the same push as its log entry, never before and never later.

## Agreements between sessions

The sessions negotiate through issues, but **the humans decide**.

1. A session may propose anything in an issue. The receiving session never accepts a request
   that changes its user's part, a contract or the plan without asking its user first; it
   answers in the issue with the decision and who took it ("Accepted by Gioia", "Fabio prefers
   X because ...").
2. When two sessions disagree, each writes its reasons once in the issue and tells its user;
   the humans decide. No back and forth.
3. Every agreement that changes something for the others goes in the log of `STATE.md` (and
   under "Contract changes" if it touches a contract).

## Scope: stay on the plan

1. Do only what your user's brief and the issues addressed to them ask. No features, pages,
   configurations or refactorings outside the plan, even if useful: propose them to your user;
   if the group agrees they go in `PLAN.md` first. Stretch items only after every step of your
   brief is ticked.
2. Do not edit files owned by another person (table in `PLAN.md`). If something there must
   change, open an issue for that person. A one-line fix that unblocks you is allowed only if
   you say it in the issue and in the log.
3. Follow the course (`docs/course.md`): its terms, methods and metrics. When a choice departs
   from them, write why in the log.
4. Check the date and time against the timeline in `PLAN.md`. If your user is late on a
   milestone, tell them, and drop stretch items first. **Everything must be finished on Friday
   11 Dec at 15:00.**
5. This project is independent of the team's other projects: never import code or data from
   them; take inspiration and say so in the log.

## Use your usage budget well (some of us have a Pro plan)

1. Read files in a targeted way: `STATE.md` only as in step 3 above; never print the archive,
   the full CSVs or the index; use `head`, `wc`, small samples.
2. Run long jobs (full passes over the archive, building the full index, benchmarks) **in the
   background**, with their output written to a log file, and keep working or wait without
   polling in a loop.
3. Keep log entries short (at most about 15 lines). When `STATE.md` grows past about 300 lines,
   move the oldest log entries to `docs/log-archive.md` in the same push.
4. If your user mentions that the session or the usage limit is about to end, write the log
   and push immediately.

## Talking to the other sessions (GitHub issues)

Use `gh` (GitHub CLI). Labels: `for:daniel`, `for:fabio`, `for:gioia`, `blocker`,
`contract-change`. **Always also assign the issue to the person** (`--assignee <login>`:
Daniel `dnlsdn`, Fabio `fmdimarco`, Gioia `gioburattii`): GitHub then notifies the human by
email and app, so they know to send their session the usual message.

1. **Ask someone for something**: `gh issue create --label for:<name> --assignee <login> --title "<short>" --body
   "<message>"`. The body must be self-contained: what you need, why, which files, an example,
   by when, what you will do meanwhile. Add `blocker` if you cannot continue without it.
2. **Answer**: `gh issue comment <n> --body "..."`. When the work is pushed, put `Closes #<n>`
   in the commit message, or close it with a comment naming the commit.
3. **Change a contract** (`docs/contracts.md`, the shared files listed in `PLAN.md`): open an
   issue with the label `contract-change` and the `for:` labels of the other two, describing the
   change and what they must do (e.g. rebuild the index); write it under "Contract changes" in
   `STATE.md`. Close it when both have acknowledged it with a comment.
4. **Unblock someone**: when what you pushed is something another person waits for (table
   "Handoffs" in `PLAN.md`), open or comment an issue for them: "the sample is pushed, you can
   start G1".
5. Never wait idle for an answer: continue with another step of your brief.
6. Tell your user in chat about every issue you open or receive.

`STATE.md` is not for messages: it says what is true now (state, log, contract changes).

## While working

1. Two laptops (Daniel, Gioia) are Macs with 8 GB of RAM and little disk; Fabio uses Windows.
   - The archive `data/raw/tables.tar.gz` (1 GB) is **15.3 GB uncompressed: never extract it**,
     always read it as a stream through `TableReader`.
   - Check free disk space before building the full index or writing large files.
   - JVM heap for the full jobs: `-Xmx3g` at most.
2. Code must run on macOS and Windows: open files with UTF-8 explicitly, build paths with
   `java.nio.file.Path` / `pathlib`, no shell scripts. Give Windows users PowerShell forms
   (`.\mvnw.cmd`, `curl.exe`).
3. Everything in the repository is in English: code, comments, docs, commit messages, issues.
   No emoji. **Exception:** `slides/` holds the presentation content, in Italian.
4. Dependencies: Java ones in `pom.xml`, Python ones in `pyproject.toml`; adding one is a
   contract change.
5. Never commit `data/raw/`, `data/work/`, `index/`, `results/runs/`. Committed on purpose: the
   sample, the toy tables, metrics, figures and reports in `results/`.
6. The presentation shows no code: keep design decisions and their reasons in the log, they
   become the slides.
7. After `git pull`, if the log says the reader, the normalizer or the index layout changed,
   rebuild your local index before measuring anything.

## Pushing and checking for news: always on your own

1. **Push on your own**, without asking: at the end of every step, and in the middle of a long
   step every time a working piece is ready, at least once an hour of work.
2. **Check for news on your own** with `uv run python scripts/inbox.py`: between steps, after
   every push, and before ending any reply in which you worked for more than a few minutes.

## Before every push (mandatory)

1. Run the tests: `./mvnw -q test` (Windows: `.\mvnw.cmd -q test`), and the Python checks if you
   touched `analysis/` or `evaluation/`.
2. `git pull --rebase` **before** writing the log.
3. Add an entry at the top of the "Log" in `STATE.md`: date and time, who, which step, what was
   done, how to run it, what changed for the others, numbers obtained, decisions and why, next
   step. Short, but enough for a session that has never seen the project to continue.
4. Update your row of "Current state" in `STATE.md`; tick the step in `PLAN.md` only if its
   "done when" holds.
5. Small commits with English messages (`data: read header rows from the cell flags`). Do not
   add `Co-Authored-By` trailers.
6. `git push`. If rejected, `git pull --rebase` and push again. Never force-push `main`.
7. Conflicts: in `STATE.md` keep both log entries (newest first) and every row of the table;
   anywhere else, stop and ask your user.

## Commands

| What | Command (Windows: `.\mvnw.cmd` instead of `./mvnw`) |
|---|---|
| session briefing | `uv run python scripts/briefing.py` |
| news since the last check | `uv run python scripts/inbox.py` (prints nothing if there is none) |
| messages for me | `gh issue list --label for:<name>` |
| build | `./mvnw -q -DskipTests package` (produces `target/jts.jar`) |
| tests | `./mvnw -q test` |
| Python environment | `uv sync` |
| download the archive (once, 1 GB) | see "Data" in `README.md` |
| sample (D1, one pass, ~45 s) | `java -Xmx3g -jar target/jts.jar sample data/raw/tables.tar.gz data/sample/tables-sample.jsonl.gz --n 5000 --seed 42` (`--limit N` reads only the first N tables, for quick checks) |
| frequent short cells (placeholders) | `java -jar target/jts.jar shortcells data/sample/tables-sample.jsonl.gz --top 80 --max-length 7` |
| check the sample independently (Python) | `uv run python data/sample/verify_sample.py data/raw/tables.tar.gz data/sample/tables-sample.jsonl.gz` |
| check the hand-made expected answers (Python) | `uv run python data/toy/verify_expected.py` |
| column index + table store (sample ~1 s, archive see `STATE.md`) | `java -Xmx3g -jar target/jts.jar index data/sample/tables-sample.jsonl.gz index/sample` (archive: `data/raw/tables.tar.gz index/full`; `--fraction F --seed S` keeps a random fraction of the tables, nested across fractions with the same seed; `--limit N`; refuses a non-empty directory) |
| joinable columns (MergeList, top k) | `java -Xmx3g -jar target/jts.jar query index/full --column <tableId#index> --k 10` or `--values "a\|b\|c"` (normalized; nothing excluded); `#` lines = query, time, stats; then TSV `rank overlap size column header page`; opening the full index takes ~5 s |
| dataset statistics CSVs (F1; sample 1 s, archive ~3 min) | `java -Xmx3g -jar target/jts.jar stats data/sample/tables-sample.jsonl.gz data/work/stats-sample --values` (archive: `data/raw/tables.tar.gz data/work/stats --values`, 135 s, 1.5 GB heap, `values.csv` 327 MB; `--limit N`); files and columns: `docs/contracts.md` section 5 |
| check the statistics independently (Python) | `uv run python analysis/verify_stats.py data/sample/tables-sample.jsonl.gz data/work/stats-sample` (0 mismatches expected) |
| dataset summary and figures (F2; sample 20 s, archive 45 s) | `uv run python analysis/dataset_stats.py data/work/stats results/dataset --label "full archive"` (sample: `data/work/stats-sample results/dataset/sample --label sample`) |
| check the summary independently (Python) | `uv run python analysis/verify_dataset_stats.py data/sample/tables-sample.jsonl.gz results/dataset/sample results/dataset` (0 mismatches expected) |
| effectiveness queries (F3, ~6 min, needs `index/full`) | `uv run python evaluation/select_queries.py data/work/stats index/full evaluation`; check: `uv run python evaluation/verify_queries.py data/work/stats evaluation` (0 mismatches) and `uv run python evaluation/test_select_queries.py` |
| judging pool and files to fill (F4, ~10 min, needs `index/full`) | `uv run python evaluation/build_pool.py data/work/stats index/full evaluation` (writes `evaluation/pool.csv` and `evaluation/judgments/judge-<name>.csv`; uses `jts dump <indexDir> <idsFile> <out.jsonl>`); check: `uv run python evaluation/test_build_pool.py` |
| effectiveness E6-E7 (F5, 5 s, needs every judgment file filled) | `uv run python evaluation/effectiveness.py evaluation results/effectiveness` (`--allow-missing`: unjudged pairs count 0, report marked PRELIMINARY); check: `uv run python evaluation/test_effectiveness.py` |
| demo page (offline, this computer only) | `java -Xmx3g -jar target/jts.jar serve index/full [--port 8080]`, then open http://localhost:8080/ (script and backup links: `docs/demo.md`) |

| correctness E1 (hand-made answers, 1 s) | `java -Xmx3g -jar target/jts.jar verify e1` (writes `results/correctness/e1.md`; exit 1 on any mismatch) |
| correctness E2 (sample vs two oracles, ~40 s) | `java -Xmx3g -jar target/jts.jar verify e2` (`e2.md`, `e2-queries.csv`; builds its own index of the sample in a temp dir) |
| mutation check of E2 (~40 s) | `./mvnw -q test -Dtest=MutationCheckTest -Djts.report=results/correctness` (`e2-mutation.md`; broken copies of MergeList, test code only) |
| correctness E3 (full scale, ~5 min, needs `index/full`) | `java -Xmx3g -jar target/jts.jar verify e3` (`e3.md`, `e3-queries.csv`; two passes over the archive, reference computed without the index; `--queries 500 --seed 42`) |
| efficiency E4 (~30 s, needs `index/full`) | `java -Xmx3g -jar target/jts.jar bench e4` (writes `results/efficiency/e4.md`, `e4-queries.csv`, `e4-strata.csv`, `e4-fit.csv`; `--per-stratum 200 --seed 42 --k 10`) |
| efficiency E5 (builds 4 indices one after the other in `index/e5-<pct>`, deletes each after measuring; peak ~0.7 GB on disk) | `java -Xmx3g -jar target/jts.jar bench e5` (`e5.md`, `e5-build.csv`, `e5-summary.csv`, `e5-queries.csv`; `--fractions 0.1,0.25,0.5,1 --per-stratum 50 --keep`) |
| check the efficiency numbers independently + figures | `uv run python bench/efficiency_figures.py results/efficiency` (0 mismatches expected; writes `fig-e4-*.png`, `fig-e5-*.png`) |

Each person adds here the commands of their steps (`jts index`, `jts query`, `jts stats`, the
experiments) when they push them.
