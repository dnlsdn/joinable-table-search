# State

What is true now. Messages go in GitHub issues, not here. Rules for writing here: CLAUDE.md,
"Before every push".

## Current state

| Part | Owner | State |
|---|---|---|
| Data, correctness, efficiency, deck | Daniel | D7 deck v2 (11 Dec 23:50, not ticked): `slides/joinable-table-search.pptx` + `.pdf`, 23 slides, figures redrawn in the deck style, demo screenshot, all three emails on the cover; slides 19-20 (Fabio's E6-E7) still DA COMPLETARE; next: reviews (#14), then rebuild after F6 (waits for F5, which waits for `judge-gioia.csv`) |
| System: index, MergeList, demo | Gioia | G5 done (11 Dec): `slides/gioia.md` (7 slides, about 7 min: 5 challenges, demo, limits) and `slides/domande-gioia.md` (17 questions); every step G1-G5 ticked; next: review of the slides with Gioia by 13:00, then the judgments (#10) when the new pool is pushed |
| Dataset statistics, effectiveness | Fabio | F6 drafted (11 Dec 19:00, not ticked): `slides/fabio.md` (9 slides, about 7 min; dataset 1-5 and slides 6, 9 complete; E6-E7 results on slides 7-8 marked DA COMPLETARE) and `slides/domande-fabio.md` (19 questions); F4 waits for `judge-daniel.csv` and `judge-gioia.csv` (#10, 0 judged); next: F5 code on a hand-computed example, then results into slides 7-8; late (deadline was 15:00) |

## Contract changes

- 10 Dec, Daniel (#6, #11, decided by Daniel): `Normalizer` removes image size markers of
  icons (`23x15px spain` -> `spain`, rule in `docs/dataset-format.md` section 4; contracts.md
  section 2 rule 3); `Table.keyColumn` renumbered like the kept columns. **Everyone rebuilds**
  `index/sample` and `index/full`; Fabio reruns `jts stats`, F2, F3, F4 and updates the Python
  normalizer of `analysis/verify_stats.py`. Sample regenerated (only 13 keyColumn changed).
- 9 Dec, Gioia (#3): `docs/contracts.md` section 4 completed. Table store =
  second Lucene index in `index/<name>/tables/` (`TableStore.get(tableId)` returns the `Table`);
  column index in one segment; values over 32,766 UTF-8 bytes left out (0 in the whole archive).
  No change to the column fields. `.gitignore`: `index/` became `/index/`.

## Log

### 12 Dec 2026 00:45, Daniel: D8 online demo (done, added to the plan by the group)

The group agreed (Daniel, 11 Dec) to have the demo also online, to open it from a link:
https://joinable-table-search.denmarkeast.cloudapp.azure.com. `deploy/` (Dockerfile, compose,
README): Azure VM of Daniel's student credit (B2als_v2, 4 GB, separate from homework 4); the image
builds the jar, downloads the archive (SHA-256 checked) and builds `index/full` (176 s: 550,036
tables with >= 1 column, 2,297,528 columns, 691.3 MB, as on our laptops); `jts serve` stays on
loopback, Caddy is the only entry (HTTPS, http redirects). No code changed. Checks: the 4 queries
of `docs/demo.md` online give the same postings and candidates as the demo table and the same
top-10 (column ids, in order) as `jts query` on Daniel's `index/full`. Warm online times are
higher than on a laptop (Country 3.5-5.5 ms, Party 13-18 ms; page 0.23 s). Local server stays the
backup. Cover of the deck: code and demo links. Answer for #14: the demo's 550,036 tables are
those with at least one column with values (21,656 columns have none).

### 11 Dec 2026 23:50, Daniel: D7 deck v2 (work in progress, waits for F6)

Deck redone for readability; content still only from the three `slides/<name>.md`.
1. `slides/build/figures.py` redraws the 10 figures (dataset and efficiency) in the deck style
   (Calibri, deck colours, Italian labels, exact size on the slide) into `slides/build/fig/`;
   the originals in `results/` are untouched. Same data and definitions: dataset histograms use
   Fabio's functions in `analysis/dataset_stats.py` on a fresh `jts stats` run (65 s, not
   committed), whose 4 distributions equal the committed `dist-*.csv`; 19 numbers stated on the
   slides are recomputed and compared with the .md (a mismatch stops the build): all equal.
2. Fixed in `slides/daniel.md`: E4 p95 is 9,15 ms (9,1497), not 9,2.
3. Drawn slides: tiles (Fabio 1), bars of the mutation check (Daniel 2), side panels with the
   key numbers (Daniel 4-6), the real example of course slide id-04/23 for ties (Gioia 4: X1,
   X73 with 3, X11, X45 with 2), demo screenshot (Gioia 6: Country query, warm, 3,16 ms) with
   the four queries of the table. Cover: the three institutional emails.
Rebuild: `uv run python slides/build/build.py` (add `--figures` to redraw the figures).

### 11 Dec 2026 23:00, Daniel: D7 deck v1 (work in progress, waits for F6)

`uv run python slides/build/build.py` (2 s) reads `slides/fabio.md`, `gioia.md`, `daniel.md` and
writes `slides/joinable-table-search.pptx` (speech + source in the speaker notes) and `.pdf`
(no notes; LibreOffice with the Calibri of PowerPoint, so the PDF matches the pptx). Generator
`slides/build/deck.js` (Node + pptxgenjs 3.12, `npm install` in `slides/build`; only the deck
uses it, no project code depends on it). Style of the group's HW2/HW4 decks (Metropolis, booktabs,
no code). Order as PLAN.md "Presentation": cover, Fabio 1-5, Gioia 1-5, Daniel 1-6, Fabio 6-9,
Gioia 6-7 (23 slides). Every slide comes from the .md: title, Riga, tables, PNG named in Figura,
Nota a piè; drawn figures (Gioia 1-4 and 7, Daniel 3, cover) restate numbers written in the .md.
Slides marked DA COMPLETARE keep a tag and a dashed box for the missing figure: nothing filled in.
Checks: every page looked at in the PDF; 23 notes slides present. Missing: emails on the cover
(Daniel); Fabio's slides 7-8 (F5). To change a slide: edit your `slides/<name>.md` and rerun.

### 11 Dec 2026 22:30, Daniel: judgments for #10 (F4 input)

`evaluation/judgments/judge-daniel.csv`: 168 of 168 pairs judged, 34 useful (1), 134 not (0).
Process (guideline rule 5, same as Fabio): Claude read every row and wrote a suggestion with a
one-line reason (column `suggestion`); Daniel went through them query by query, Q01 row by row
with the reasons explained from zero, Q02-Q25 in blocks (each pair listed with what the join would
bring), and confirmed them; no final judgment differs from the suggestion. Daniel's reading of
the guidelines: another season or another election is useful only when the need asks for it
(Q04 yes, Q01 no: another schedule brings another game, not the conference or record); same name
but different people is 0 (Q03 P035: the Agnes of Aquitaine and Bertha of Aragon married other
kings); placeholders and footer rows are 0 ("Abandoned", "Upload Photo", "turnout",
"non-album release"); numbers equal by chance are 0 (all of Q19-Q25). Borderline, noted for the
discussion: Q03 P032 (Leonese consorts, same queens and same columns: 0, nothing new) and Q09 P122
(same race, another round: 0). Check: only `judgment` and `suggestion` changed (other 15 fields
equal to the pushed file, by script). Agreement with Fabio on the 23 pairs judged by both: 23/23;
note for kappa: both files started from Claude's suggestions, so the agreement is likely higher
than two independent judges would reach (say it on the slide). F4 now waits only for
`judge-gioia.csv` (0/167). Next: D7 deck when F6 is complete.

### 11 Dec 2026 19:00, Fabio: F6 slides drafted (work in progress)

F4 still waits for Daniel's and Gioia's judgments (#10: `judge-daniel.csv` 0/168,
`judge-gioia.csv` 0/167), so F6 was done meanwhile (#13). `slides/fabio.md`, same layout as
`slides/daniel.md`, Italian, 9 slides, about 7 min: 1 dataset in numbers (slide-4 statistics),
2 rows and columns, 3 distinct values and uniqueness, 4 nulls and tables per page, 5 value
frequency = posting list length; 6 how effectiveness is measured (strata, pool 413 pairs, 83
double), 7 E6 and 8 E7 **DA COMPLETARE** (tables with "?" ready), 9 when overlap misleads
(real top-10 examples). `slides/domande-fabio.md`: 19 questions. Checks: every number of the
slides found in `results/dataset/summary.md`, `top-values.csv`, `evaluation/queries.md` or
recomputed from `evaluation/pool.csv` by script (only roundings differ: 59.9% -> 60%); the
examples of slide 9 read from the pool's shared values (Q23 "acres" and Q04 as a bad case
dropped: not supported). Found from the pool: the E7 filter leaves no result for 6 of the 7
numeric queries (Q22: 5); how an empty list counts in P@k is to decide in F5. Jaccard top-10
shares only 92 of 250 pairs with plain MergeList. Next: F5 code, then fill slides 7-8.

### 11 Dec 2026 13:30, Fabio: F4 own judgments pushed (work in progress)

`evaluation/judgments/judge-fabio.csv`: 161 of 161 pairs judged, 39 useful (1), 122 not (0).
Process (brief F4): Claude pre-filled a suggestion with a one-line reason (column `suggestion`);
Fabio checked every row and decided; 5 final judgments differ from the suggestion (P124, P154,
P156, P260, P264). Fabio's reading of guideline rule 2 (meaningless multiplication): a join that
multiplies rows counts as useful only when the need asks for "other X of the same entity"
(other matches of the same competition, other nominees of the same award category). Most 0s:
footer rows of election tables ("turnout", "majority"), numbers equal by chance (votes, years,
small integers), placeholders ("abandoned", "upload photo"), homonyms ("alberta"). Check: only
`judgment` and `suggestion` changed in the file (other 15 fields equal to the pool, by script).
Waits for Daniel's and Gioia's files (#10, 0 judged so far). Next: F6 slides, then F5.

### 11 Dec 2026 12:10, Fabio: F3 done, F4 pool rebuilt

F3: the 25 redrawn queries (entry below) and their needs confirmed by Fabio; procedure,
strata, filter and guidelines approved by Daniel and Gioia in #10 (their approval covers the
procedure; the changed queries are listed there). F4: `evaluation/build_pool.py` rerun on the
rebuilt index: 413 pairs (plain 250, filter 185, jaccard 250), 83 judged twice; files: Daniel
168, Fabio 161, Gioia 167 rows. Checks: overlap of every pair recomputed from the cells = `jts
query`; every judging row carries the confirmed need of its query; `test_build_pool.py` 26 checks.
Judgments start now (#10). Next: F6 slides (late), F5 when the files are filled.

### 11 Dec 2026 11:55, Fabio: rerun after #12, F2 updated, F3 redrawn (work in progress)

After the normalizer change (#12): `index/full` rebuilt here (206 s; 2,297,528 columns, 9,161,484
terms, 24,892,563 postings: same as Daniel and Gioia), `jts stats` on sample and archive (173 s).
`analysis/verify_stats.py` now strips icon size markers (`strip_sizes` copied from
`data/toy/verify_expected.py`, 3 new asserts): sample 0 mismatches. F2 rerun; archive totals of
`verify_dataset_stats.py` updated to the rebuilt index (null_cells dropped from that list: no
other code counted it after #12, checked on the sample only): 0 mismatches. F2 before -> after:
terms 9,297,442 -> 9,161,484 (-1.5%: "23x15px spain" variants merged into "spain"), null cells
12.9% -> 13.0% (icon-only cells), values in >= 1,000 columns 913 -> 920 (20.7% -> 21.2% of the
postings); rows, columns, top values unchanged. F3 rerun (same procedure, seed, filter): strata
moved by a few hundred columns, so 24 of 25 queries changed (Q16 stayed); 26 tried, 1 skipped;
`verify_queries.py` 0 mismatches. New needs in `evaluation/needs.csv`, to confirm by Fabio;
`evaluation/queries.md` rewritten. Next: confirm needs, push F4 pool (#10), F6 slides.

### 11 Dec 2026 11:02, Gioia: G5 slides (done)

`slides/gioia.md`, same layout as `slides/daniel.md` (title, line, figure or table, footnote,
source, speech), Italian: 1 from 15 GB of JSON to an index (stream, 42 s pass, format
peculiarities with archive counts), 2 normalization (same function for cells and query,
placeholders, the icon-size fix: Country query 14,415 -> 74,422 postings), 3 index design
(one doc per column, DOCS only, one segment, table store; 2,297,528 docs, 9,161,484 terms,
24,892,563 postings, 295 + 396 MB, 66.8 s), 4 ties and determinism (3,701 ties at the k-th
place in E2, 1,225 queries catch the no-tie-break mutant), 5 memory (256 MB buffer, peak about
1.5 GB, `set2count` int array about 9 MB, keys only for candidates >= k-th count), 6 live demo
(the four queries of `docs/demo.md` as backup table), 7 limits and reuse (frequent values,
accidental joins, ties at overlap 1; ProbeSet, heap top-k, LLM second stage not done).
`slides/domande-gioia.md`: 17 questions with short answers (posting list, `set2count`, whole
lists, cost model, overlap vs Jaccard, no BooleanQuery, index choices, normalization, flags,
ties, exclusion, how each part is checked, demo, improvements). Check: every number of both
files found in `docs/`, `results/` or this log by a script (only "256 MB" comes from
`ColumnIndexer`); index sizes are MiB, as in E5. Tests: 68 pass. Next: review by 13:00 (#13).

### 11 Dec 2026 10:35, Gioia: G4 demo interface (done)

Rehearsal recorded in `docs/demo.md`: Daniel's laptop (class laptop, #7, 10:20) and Gioia's
Mac, both with `index/full` rebuilt after #12 (here: 550,271 tables, 2,297,528 columns,
9,161,484 terms, 66.8 s, 295 MB + 396 MB, same counts as Daniel's E3 build). The four demo
queries give the same postings, candidates and top 10 on both laptops; warm times: Country of
Martello tower 74,422 postings 2-3 ms (was 14,415 before #12: the flag values "23x15px spain"
now join every list of countries, top = countries by external debt, overlap 15 of 16);
male|female 80 postings 0.07-0.2 ms; years 2001-2010 106,843 postings 2.3-3.1 ms; Party of
Lewisham Deptford 793,545 postings 8.8-10 ms. Script and table updated with these numbers.
Checks: `./mvnw -q test` 68 tests pass (`DemoServerTest` unchanged); numbers read from the
page by a script, five runs after a warm-up. Issues: approved F3 in #10 (Gioia's decision).
`index/sample` rebuilt too (20,807 columns). Next: G5 slides by 13:00 (#13).

### 11 Dec 2026 10:55, Daniel: D6 slides (done)

`slides/daniel.md`: 6 slides in Italian, each with title, one line, figure or table, footnote
(machine, dataset), source and speech (about 50 s each): 1 correctness overview (E1-E3 table),
2 mutation check, 3 E3 at full scale, 4 E4 latency by |Q| stratum (`fig-e4-latency-by-stratum`),
5 cost model (`fig-e4-time-vs-postings`), 6 E5 scaling (`fig-e5-latency`). Every number checked
against `results/` (two overstated claims corrected: BooleanQuery p95 is 8-12x MergeList, not
always 10x; the >100 stratum has the highest median, 0.43 ms, so the slide says the 1-5
stratum has the highest p95 instead). `slides/domande-daniel.md`: 16 questions with short
answers. Found while writing: the E4 points far above the line (one-value "turnout" queries,
15 ms) are slow because every candidate ties with the k-th (overlap 1), so `topK` builds and
sorts the keys of all 342k candidates; adding candidates to the fit gives R² 0.87 (from 0.85).
Correct, only slower; noted as a possible improvement (heap selection), not changed.
Demo rehearsal on Daniel's laptop done (#7): times and the numbers of `docs/demo.md` that
changed after #12 posted there for Gioia. Next: D7 deck, waits for G5 and F6.

Newest first. Older entries move to `docs/log-archive.md` when this file passes ~300 lines.

### 10 Dec 2026 22:55, Daniel: D5 efficiency experiments E4-E5 (done)

`jts bench e4|e5` (`bench.EfficiencyExperiments`), reports in `results/efficiency/`. Method: time of
one `search` call, one warm-up pass, 5 repetitions in random order, median per query, then median
and p95 (nearest rank) per group; Mac aarch64, 8 cores, 8 GB RAM, heap 3 GB. E4 (full index, 800 columns, 200
per |Q| stratum 1-5/6-20/21-100/>100, own table excluded, k 10): median 0.29 ms, p95 9.2 ms, max
16.5 ms; latency = 0.33 ms + 15 ns x postings read, R² 0.85 (against |Q|: R² 0.008); 920 values in
>= 1,000 columns hold 21.2% of the postings but 98% of those read; slowest = election columns with
"turnout" (342k columns). E5 (indices on 10/25/50/100%, nested, built and deleted one by one; 200
queries drawn from the 10%): MergeList median 0.19 -> 0.31 ms, p95 1.8 -> 8.7 ms; BooleanQuery p95
14 -> 98 ms; brute force (10% only) median 49 ms, p95 548 ms; same top-10 for all, 200/200 everywhere;
column index 37 -> 295 MB, indexing 6 -> 55 s (+ ~48 s reading the archive, every fraction; one
build each, no repetitions). Checks: `MeasuresTest` (median, p95, least squares by hand);
`WorkloadAndExperimentsTest` (strata and values = `TableReader`'s, fraction filter = index, both
experiments on the sample); postingsRead = sum of Lucene `docFreq` for every query;
`bench/efficiency_figures.py` recomputes 1,693 numbers with pandas/numpy/scipy: 0 mismatches (its
self-test caught a too-loose tolerance, fixed). Next: D6 slides.

### 10 Dec 2026 22:00, Daniel: D4 correctness experiments E1-E3 (done)

`jts verify e1|e2|e3` (`verify.CorrectnessExperiments`), reports in `results/correctness/`, exit 1
on any mismatch. E1: MergeList, brute force, BooleanQuery on the 18 D2 cases (twice, both orders):
18/18 lists, 12/12 hand-made counters. E2: sample (own index built in a temp dir), 1,000 columns
(seed 42) + 1,000 synthetic queries (sizes 1-500, values in no column, excluded tables), k in
{1,5,10,50}: 16,000 comparisons identical, MergeList counters too (brute force now derives
listsRead/postingsRead from their definition, checked on the D2 counters); 3,701 ties across the
k-th place. Mutation check (`MutationCheckTest`, copy of MergeList in test code with one bug
each): faithful copy passes, 6/6 broken copies caught (list early stop, no tie-break, no
exclusion, value counted twice, no reset, threshold off by one: 123-2,000 queries each). E3:
`index/full` rebuilt here (102 s, 2,297,528 columns, 9,161,484 terms after #12); 500 random
columns, reference = `ArchiveBruteForce`, one pass over the raw archive with no index (checked
against the in-memory brute force in `ArchiveBruteForceTest`): 1,500 lists + counters identical,
21,035 results checked; BooleanQuery identical too (53 s vs MergeList 4.8 s). Next: D5 (E4-E5).

### 10 Dec 2026 21:25, Daniel: D3 oracles (done) and normalizer fix (contract change)

Contract change (#6, #11, Daniel's decision; Fabio preferred the same): image size markers of
icons removed by `Normalizer` (`<d>x<d>px` anywhere, `x<d>px` and `<d>px` not glued to a
letter or digit; 7.9% of the sample cells had one); `keyColumn` renumbered after dropped copies
(-> the kept identical column if the key was a copy; -1 if outside the grid). Checks:
`NormalizerTest`, `TableReaderTest.keyColumnRenumberedAfterDroppedCopies`; Python normalizer of
`data/toy/verify_expected.py` rewritten as a character scan = Java on all 154,647 distinct
texts of the sample (it caught a first-version bug: `18px12px` -> `18p`); sample regenerated
(seed 42, same tables, 13 keyColumn changed, 0 out of range), `verify_sample.py` (key rule
added independently): 0 mismatches. D3: `verify.BruteForceSearcher` (columns in memory,
`HashSet.contains` per query value, full sort) and `verify.BooleanQuerySearcher`
(`ConstantScoreQuery(TermQuery)` SHOULD clauses worth 1 each, MUST_NOT on `table`, every hit
collected, keys read only for overlap >= k-th, same order); clause limit raised above 1,024.
`OraclesTest`: 18 D2 cases twice in both orders for both, candidates = D2 counters, empty
query/k=0/absent values, 1,500-value query, 54 toy columns x k {1,3,100} oracles agree.
Next: rebuild indices, D4 (E1-E3), then D5; judgments (#10) tonight if the pool is ready.

### 10 Dec 2026 18:15, Fabio: F4 judging pool prepared (work in progress, F3 not approved yet)

`uv run python evaluation/build_pool.py data/work/stats index/full evaluation` (~10 min): for
each of the 25 queries `jts query --k 100`, then three top-10s: plain MergeList (E6), filter
(E7a: drop candidates with numeric_share > 0.5 or < 3 distinct values; Fabio's reading of
"mostly numeric"), Jaccard re-ranking of the 100 (E7b, ties by MergeList rank). Pool = union:
415 pairs (plain 250, filter 198, jaccard 250; numeric stratum: only 18 filter pairs, the filter
empties numeric queries). Split: seeded round robin, 83 pairs (20%) judged twice by the next
person: Daniel 167, Fabio 167, Gioia 164 rows. Judges see the need, both headers, previews,
shared values and one pair of joined rows; not the system, the rank or the overlap (blind).
New `jts dump <indexDir> <idsFile> <out.jsonl>` (stats package) writes stored tables in the
sample format. Checks: `TableDumpTest` (dumped tables = `TableReader` on `data/toy`, field by
field); `evaluation/test_build_pool.py` (26 checks, rankings/pool/split worked out by hand; 2
injected bugs caught); the script recomputes the overlap of all 415 pairs from the cells with
the Python normalizer of `verify_stats.py`: all equal to `jts query`. If F3 changes or #6 changes
the normalizer, rerun the script. Next: approval in #10, then everyone fills their file.

### 10 Dec 2026 17:00, Fabio: F3 effectiveness queries (pushed, waits for approval)

`evaluation/select_queries.py data/work/stats index/full evaluation` (~6 min, one `jts query`
per column tried) draws 25 query columns: strata from `jts stats` (entity = key column, <= 20%
numeric, distinct/non-null >= 0.9: 317,759 columns; categorical = not key, <= 20% numeric,
ratio <= 0.5: 126,363; numeric = >= 80% numeric: 232,448; all >= 5 distinct), each sorted by
key and shuffled with `Random(42)`, walked in order: skip a page already used or a column with
fewer than 10 MergeList results (Fabio's choice: a full top-10 for every query). 10/8/7 queries,
32 tried, 7 entity columns skipped (41% of the entity ones tried had < 10 joinable columns).
Needs written by hand (`needs.csv`), guidelines in `evaluation/guidelines.md`, everything in
`evaluation/queries.md`. Checks: `test_select_queries.py` (33 checks on hand-built rows; 6
deliberate bugs caught); `verify_queries.py` (pandas, rules rewritten): strata sizes, quotas,
pages, shuffle order, result rows counted from the saved outputs, own table absent, distinct
values of the index = `jts stats`: 0 mismatches. `index/full` built on Windows: 192 s, same
terms/postings/size as G1. Found: 9 of 25 queries are elections; footer words (majority,
turnout, swing) inflate overlaps; 908 tables have `key_column` >= columns (issue for Daniel).
Next: approval (issue), then F4 judgments.

### 9 Dec 2026 16:40, Fabio: F2 dataset statistics and charts (done)

`analysis/dataset_stats.py <statsDir> <outDir> --label L` reads the `jts stats` CSVs and writes
`summary.md` (slide-4 numbers, extras, a one-line reading per figure, filled from the numbers),
`summary.json`, `dist-*.csv`, `top-values.csv`, 7 PNG figures (log scales). Archive in
`results/dataset/`, sample in `results/dataset/sample/`. Archive: 550,271 tables, 267,495 pages;
mean 17.16 data rows (median 9), 4.21 columns (median 4), 9.55 null cells per table (median 1),
10.74 distinct values per column (median 6); 12.9% of cells null. Value frequency on the whole
archive (Fabio chose `jts stats --values` on the archive, 135 s, instead of reading the index:
same count): 78.8% of the 9,297,442 values in 1 column; 913 values in >= 1,000 columns hold 20.7%
of the postings (turnout 341,967). For Daniel (E4): `results/dataset/dist-value-frequency.csv`.
Findings: spikes at 100 rows / 100 values = `List_of_minor_planets` tables (4,741 of 5,082);
election tables dominate (headers party, candidate, votes). Checks: `analysis/verify_dataset_stats.py`
recomputes all 60 sample numbers and 6 distributions from the sample JSONL in plain Python (no
pandas, no CSV): 0 mismatches; archive totals equal D1/G1 (tables, columns, terms, postings);
a changed number is caught. Rerun `--values` stats CSVs byte-identical to F1's. Next: F3.

### 9 Dec 2026 14:45, Fabio: F1 statistics exporter (done)

`jts stats <input> <outDir> [--values] [--limit N]` wired to `TableReader` + `Normalizer`
(`StatsExporter.main`). Sample: 1.1 s, 5,000 tables, 21,045 columns, 356,728 data cells, 42,396
null, 150,856 distinct values (`--values`). Archive: 164 s on Windows, 550,271 tables, 2,319,184
columns, 40,710,185 data cells, 4,269,937 empty, 5,253,412 null; files in `data/work/stats/`
(227 MB, regenerate them, not in git). Checks: (1) `StatsExporterTest` +1 test: the command on
`data/toy`, rows of nulls-a, nulls-c, num-b counted by hand; (2) `analysis/verify_stats.py`
recomputes every row of the 3 sample CSVs in plain Python (own normalizer and number parser):
0 mismatches (its first run found one rounding tie, 29/32: contract now says "4 decimals,
halves rounded up"); (3) archive totals equal numbers from independent code: tables and columns
of D1, 2,299,351 columns with values + 19,833 without and sum of `distinct_values` = 24,902,598
postings of G1. Fix in Gioia's `QueryCommandTest` (one line, issue for Gioia): it split the
output on "\n", Windows prints "\r\n", 3 tests failed on Windows only; now `split("\\R")`.
If #6 (strip "23x15px") is accepted, rerun `jts stats`. Next: F2.
