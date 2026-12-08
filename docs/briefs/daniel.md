# Brief: Daniel (data, correctness, efficiency, deck)

You lay the foundation the others need first (the reader and the sample, D1), then you own the
part the professor cares about most: **proving that MergeList is correct** (E1-E3) and
measuring **how efficient** it is (E4-E5). At the end you assemble the deck (D7).

Your code is in `src/main/java/it/uniroma3/jts/data/`, `.../verify/`, `.../bench/`, and in
`data/sample/`, `data/toy/`. Explain every step to Daniel before and after doing it, from zero,
as if he knew nothing of the topic (CLAUDE.md, "Working with your user"); he wants to
understand each piece, not receive it done.

Daniel often starts Claude Code from his usual environment, not from inside this folder: then
`CLAUDE.md` and the hooks are not loaded. In that case read `CLAUDE.md` first and run the
briefing and the inbox by hand (`uv run python scripts/briefing.py`, `scripts/inbox.py`).

## Step 0: environment

Done on 8 Dec: JDK 21, Maven wrapper, uv, `gh`; the archive is in `data/raw/tables.tar.gz`
(sha256 `50f467d2...0fd0`, same as Git LFS). Free disk was about 7 GB: never extract it.

## D1 Reader and sample (Tuesday evening, the others wait for it)

1. `it.uniroma3.jts.data.TableReader`: iterates over `Table`s from the archive (gzip + tar,
   with commons-compress, and Jackson's streaming parser line by line), from the sample
   (`.jsonl.gz` in our format) and from the toy tables (D2). Never more than one table in
   memory.
2. Rebuild the grid from `Coordinates`; header rows = leading rows whose cells are all headers;
   row-header cells inside data rows stay data; missing cells become ""; decide spans and
   duplicates after looking at real cases. `isHeader` may be a boolean or a string: accept both.
3. `it.uniroma3.jts.data.Normalizer` as in `docs/contracts.md` section 2; fix the list of
   null placeholders by counting the most frequent short cell texts on the sample.
4. `docs/dataset-format.md`: the original format with one real example, every peculiarity
   found (holes, header rows, row headers, `headersCleaned` sorted alphabetically, types of
   cells) and the choice made for each. This becomes part of Gioia's challenges slide.
5. Sample: command `jts sample <archive> data/sample/tables-sample.jsonl.gz --n 5000 --seed 42`
   with reservoir sampling over the whole archive (one full pass, run in the background).
   While it runs, write the tests.
6. Tests on tables written by hand in the test: grid, header rows, holes, normalization.
7. Push, then open an issue `for:gioia` and `for:fabio`: "D1 pushed: reader and sample ready,
   you can start G1 / F1".

## D2 Hand-made tables (Wednesday morning)

`data/toy/`: about 15 small tables in a simple CSV format read by `TableReader`, and
`expected.json` with, for each test query, the exact top-k **computed by hand**, and
`data/toy/README.md` with the reasoning. Include: the MergeList example of the slides (Roma,
La Spezia, Milano, Vienna); exercises 1 and 2 of the slides (55-56) as overlap queries; ties at
the k-th place (tie-break by key); a query value absent from the index; duplicates and case or
spacing variants that the normalizer must merge; empty cells; k larger than the number of
candidates; a query column whose own table must be excluded. Push and tell Gioia (G2 uses them).

## D3 Oracles (Wednesday)

1. `it.uniroma3.jts.verify.BruteForceSearcher implements JoinSearcher`: holds all columns of a
   small collection in memory and computes |Q ∩ X| for every X with `HashSet`s: slow but
   obviously correct.
2. `it.uniroma3.jts.verify.BooleanQuerySearcher implements JoinSearcher`: on Gioia's index, a
   `BooleanQuery` of `ConstantScoreQuery(TermQuery)` clauses with score 1 each, so the score of
   a column is the number of query values it contains; collect all hits, same ordering and
   tie-break. Independent of MergeList's code path, so a bug in one rarely appears in the other.
3. Both must pass the D2 tests. Before G2 exists, test them on D2 only.

## D4 Correctness experiments E1-E3 (Thursday)

1. **E1**: MergeList against `expected.json`: all queries identical.
2. **E2**: on the sample, 1,000 query columns (seed 42), k in {1, 5, 10, 50}: MergeList,
   BruteForce and BooleanQuery must return identical lists; plus 1,000 random synthetic queries
   (random subsets of values, also values not in the index). **Mutation check**: run the same
   harness on a few deliberately broken copies of MergeList (stops one list early, ignores the
   tie-break, forgets `excludeTableId`, counts a value twice) and show each is caught: this
   proves the tests can see bugs. Mutants live only in the test code.
3. **E3**: on the full index, 500 random query columns: (1) every returned overlap recomputed
   from the raw columns read again with `TableReader` (independent of the index), (2) top-k
   compared with `BooleanQuerySearcher`.
4. One command each; reports in `results/correctness/` (queries, mismatches = 0, time taken).

## D5 Efficiency experiments E4-E5 (Thursday)

1. **E4**: query workload drawn from the full index, stratified by |Q| (1-5, 6-20, 21-100,
   more); 5 repetitions after a warm-up; median and p95 latency per stratum; scatter of time
   against `postingsRead` with a linear fit and R² (cost model of slide 24); the slowest queries
   and why (which frequent values). Use Fabio's value-frequency distribution to explain it.
2. **E5**: indices on 10, 25, 50, 100% of the tables (Gioia's `--fraction`): indexing time,
   index size, median and p95 latency of the same queries; MergeList against
   `BooleanQuerySearcher`, and brute force on the 10% only.
3. CSVs and figures in `results/efficiency/`; write the machine (Mac, 8 GB, JVM heap) next to
   every number.

## D6 Slides (Thursday evening)

`slides/daniel.md` in Italian: correctness (about 3 minutes: E1-E3, mutation check) and
efficiency (about 3 minutes: E4-E5), for each experiment goal, dataset, metric, result,
meaning. Then `slides/domande-daniel.md` with 10-15 likely questions and short answers.

## D7 Deck (Friday 10:00-15:00)

Generate the pptx (and PDF) from the three `slides/<name>.md`: sober style, a label and one line
per slide, figures from `results/`, names on the cover in alphabetical order by surname with
emails, no code. Version 1 by 10:00, reviews by 13:00, final by 15:00.

## Beyond your part

Daniel follows the whole project: in every session look at the progress of the group against
the timeline, tell him early what the presentation is missing, keep the story of the slides
consistent with the results, and prepare him for the oral on his part (correctness and
efficiency) and on the overall picture.
