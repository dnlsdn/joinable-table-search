# Plan

Homework 5 of Ingegneria dei Dati (team GFD: Gioia Buratti, Fabio Massimo di Marco, Daniel
Sadun). What the course asks is in `docs/course.md`; the interfaces between the parts in
`docs/contracts.md`; who is doing what right now in `STATE.md`.

**Goal.** Implement MergeList for joinable table search with Lucene, prove that it is correct,
measure how efficient and how effective it is on the ~550,000 Wikipedia tables of the Mentor
dataset, and present it in about 20 minutes with a live demo. The system is reused in the final
project of the course, so it must stay clean and documented.

**Our deadline: everything finished on Friday 11 Dec, 15:00**, slides included. Saturday and
Sunday are for studying the presentation. The official deadline is Sunday 13 Dec 18:00; Daniel
submits on Sunday by 12:00.

## Parts and owners

The roles rotate with respect to homework 4 (Daniel data, Fabio search and interface, Gioia
evaluation), so that each of us does something new.

| Part | Owner | Steps | Files owned | In the presentation |
|---|---|---|---|---|
| Data, correctness, efficiency, deck assembly | Daniel | D1-D7 | `it/uniroma3/jts/data/`, `.../verify/`, `.../bench/`, `data/sample/`, `data/toy/`, `docs/dataset-format.md`, `results/correctness/`, `results/efficiency/`, `slides/daniel.md`, the final deck | correctness (E1-E3), efficiency (E4-E5) |
| System: index, MergeList, interface, demo | Gioia | G1-G5 | `it/uniroma3/jts/index/`, `.../search/` (except the contract files), `.../web/`, `docs/demo.md`, `slides/gioia.md` | technical challenges, demo |
| Dataset statistics, effectiveness | Fabio | F1-F6 | `it/uniroma3/jts/stats/`, `analysis/`, `evaluation/`, `results/dataset/`, `results/effectiveness/`, `slides/fabio.md` | dataset, effectiveness (E6-E7) |

Shared, changed only through a contract change: `docs/contracts.md`, the files in
`it/uniroma3/jts/model/`, `JoinSearcher.java`, `JoinResult.java`, `SearchStats.java`,
`pom.xml`, `pyproject.toml`. Everyone adds their own command to `Main.java` (one line each).

## Timeline

| When | What | Who |
|---|---|---|
| Tue 8, 16:00 | repository, plan, briefs, invitations | Daniel |
| Tue 8, evening | first session: environment (step 0) and reading | Gioia, Fabio |
| Tue 8, 22:00 | **D1**: reader, sample of 5,000 tables, `docs/dataset-format.md` pushed | Daniel |
| Wed 9, 12:00 | **D2**: hand-made tables with expected answers | Daniel |
| Wed 9, 13:00 | **G1** index and **F1** statistics exporter working on the sample | Gioia, Fabio |
| Wed 9, 18:00 | **G2** MergeList passes the hand-made tests; **D3** oracles ready; **F2** charts on the sample | all |
| Wed 9, night | full index built (G1) and full statistics computed (F1), long jobs left running | Gioia, Daniel, Fabio |
| Thu 10, 10:00 | **F3** effectiveness queries approved by all three (issue) | Fabio |
| Thu 10, 12:00 | **code freeze** of the system: after this, only bug fixes announced in an issue | Gioia |
| Thu 10, 12:00-18:00 | official runs E1-E7; judgments 14:00-16:00 (all three) | all |
| Thu 10, 20:00 | results frozen in `results/`; demo working on the laptop used in class | all |
| Thu 10, 22:00 | `slides/<name>.md` drafted (content, figures, speech) | all |
| Fri 11, 10:00 | deck v1 assembled | Daniel |
| Fri 11, 13:00 | each person reviews their slides, speech and oral questions | all |
| **Fri 11, 15:00** | **final deck (pptx and PDF), speeches, questions; repository clean** | all |
| Sun 13, 12:00 | submission with the form (deck, repository link, email addresses) | Daniel |

If someone is late, stretch items are dropped first; then tell the others in an issue the same
day, never on Friday.

## Steps

Each step has a "done when". Tick it (`[x]`) only when that holds, in the same push as the log
entry. Detailed instructions are in each person's brief, `docs/briefs/<name>.md`.

### Daniel

- [x] **D1 Reader and sample** — done when `TableReader` and `Normalizer` read the archive as a
  stream and the sample, tests pass, `data/sample/tables-sample.jsonl.gz` and
  `docs/dataset-format.md` are pushed, and an issue tells Gioia and Fabio they can start.
- [x] **D2 Hand-made tables** — done when `data/toy/` holds about 15 small tables (the slide
  examples plus edge cases) and `data/toy/expected.json` the top-k computed **by hand** for
  each test query, with the reasoning written in `data/toy/README.md`.
- [x] **D3 Oracles** — done when `BruteForceSearcher` (in memory, obviously correct) and
  `BooleanQuerySearcher` (Lucene `BooleanQuery`, an independent second method) implement
  `JoinSearcher` and pass the D2 tests.
- [x] **D4 Correctness experiments E1-E3** — done when the three experiments run with one
  command each and `results/correctness/` holds their reports, mutation check included.
- [x] **D5 Efficiency experiments E4-E5** — done when `results/efficiency/` holds the CSVs and
  figures, with repetitions and spread.
- [x] **D6 Slides** — done when `slides/daniel.md` holds content, figures and speech of the
  correctness and efficiency slides, with the oral questions in `slides/domande-daniel.md`.
- [ ] **D7 Deck** — done when the final pptx and PDF are generated from the three
  `slides/<name>.md` and reviewed by all three.
- [x] **D8 Online demo** (added 11 Dec, decided by the group) — done when the demo page runs
  on the full index at a public HTTPS address (`deploy/`), with the same answers as on our laptops.

### Gioia

- [x] **G1 Column index** — done when `jts index` builds the Lucene index of `docs/contracts.md`
  section 4 from the sample and from the archive, printing time, number of columns and size,
  and the table store for display is documented in the contract.
- [x] **G2 MergeList** — done when `MergeListSearcher` implements `JoinSearcher` as in the slides
  (whole posting lists, `set2count`, sort, top-k with the tie-break of the contract), fills
  `SearchStats`, and passes Daniel's hand-made tests (D2).
- [x] **G3 Command line** — done when `jts query` answers a query given as a column key or as a
  list of values, printing the top-k with overlap, header, page and time.
- [x] **G4 Demo interface** — done when a minimal web page (JDK built-in HTTP server, no new
  dependency) lets you pick a table and a column and shows the joinable tables, and
  `docs/demo.md` holds the demo script, rehearsed on the laptop used in class.
- [x] **G5 Slides** — done when `slides/gioia.md` holds the challenges and demo slides with
  speech, and `slides/domande-gioia.md` the oral questions.

### Fabio

- [x] **F1 Statistics exporter** — done when `jts stats` writes the CSVs of `docs/contracts.md`
  section 5 for the sample and the archive.
- [x] **F2 Dataset statistics and charts** — done when `analysis/` produces the statistics of
  slide 4 of the homework and the extra ones (`docs/course.md` section 4) as tables and figures
  in `results/dataset/`, with a one-line reading of each.
- [x] **F3 Effectiveness queries** — done when 25 query columns, chosen with a documented
  stratified procedure, and the judging guidelines are pushed and approved in an issue.
- [x] **F4 Judgments** — done when the pooled candidates are judged (split among the three, 20%
  judged twice) and the agreement (Cohen's kappa) is computed.
- [x] **F5 Effectiveness experiments E6-E7** — done when `results/effectiveness/` holds the
  metrics per stratum and per variant, with significance tests.
- [x] **F6 Slides** — done when `slides/fabio.md` holds the dataset and effectiveness slides
  with speech, and `slides/domande-fabio.md` the oral questions.

### Stretch (only when every step of your part is ticked)

- ProbeSet with the prefix filter, compared with MergeList on E4 (Gioia + Daniel).
- Union search or LLM verification of the top results (anyone, after asking the group).

## Experiments

For each one the slides state goal, dataset, metric, result, meaning (`docs/course.md` 5.6).

| Id | Owner | Goal | Dataset | Metric |
|---|---|---|---|---|
| E1 | Daniel | MergeList gives the answers computed by hand | `data/toy/` (slide examples, ties, values not in the index, empty cells, k larger than the candidates) | queries with identical output / total |
| E2 | Daniel | MergeList agrees with two independent oracles | sample: 1,000 query columns drawn with seed 42, k in {1, 5, 10, 50}; plus random synthetic sets | identical lists / total; mismatches listed; **mutation check**: deliberately broken copies of MergeList must be caught |
| E3 | Daniel | correctness at full scale | full index, 500 random query columns | every returned overlap recomputed from the raw data (independent of the index); top-k compared with `BooleanQuerySearcher` |
| E4 | Daniel | where the time goes | full index, query columns stratified by size | latency median and p95 over 5 repetitions after warm-up; time against postings read (cost model of slide 24, R²) |
| E5 | Daniel | how it scales | indices on 10, 25, 50, 100% of the tables | indexing time, index size, query latency; MergeList against `BooleanQuerySearcher` and brute force (brute force on the small fractions only) |
| E6 | Fabio | are the top results useful joins? | 25 queries stratified (entity names, categories, numbers and dates), top-10 pooled with E7, human judgments | P@1, P@5, P@10 per stratum; Cohen's kappa |
| E7 | Fabio | can simple filters make it more useful? | same pool | P@k of plain MergeList against variants (drop candidates mostly numeric or with few distinct values; Jaccard re-ranking of the top-100); paired randomization test |

## Presentation (about 20 minutes)

| Slides | Speaker | Content | Minutes |
|---|---|---|---|
| cover | - | title, names in alphabetical order by surname (Buratti, di Marco, Sadun), emails | - |
| dataset | Fabio | format in brief, size, distributions of rows, columns, distinct values, value frequencies | 4 |
| challenges | Gioia | from 15 GB of JSON to an index; normalization; index design; ties | 3 |
| correctness | Daniel | E1-E3 and the mutation check | 3 |
| efficiency | Daniel | E4-E5 | 3 |
| effectiveness | Fabio | E6-E7 and the limits of overlap | 3 |
| demo and limits | Gioia | live demo; limits; reuse in the final project | 4 |

## Handoffs

| Who waits | For what | From |
|---|---|---|
| Gioia (G1), Fabio (F1) | the reader and the sample | D1 |
| Gioia (G2) | the hand-made tests | D2 |
| Daniel (D4-D5) | MergeList and the index | G1, G2 |
| Fabio (F3-F5) | `jts query` on the full index | G3 |
| Daniel (D7) | the three `slides/<name>.md` | D6, G5, F6 |

While waiting, each brief says what to do meanwhile. The full dependency table is in
`scripts/plan_deps.py` (change both together): the session briefing and the inbox use it to
tell each session whether its next step is unblocked.
