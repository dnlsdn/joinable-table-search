# Brief: Fabio (dataset statistics, effectiveness)

You describe the dataset (the first part of the presentation the professor asked for) and you
measure whether MergeList finds **useful** joins (effectiveness). Read `docs/course.md` sections
3.8, 4 and 6 before starting.

Your code is in `src/main/java/it/uniroma3/jts/stats/` (Java, the exporter), `analysis/` and
`evaluation/` (Python, statistics, figures, metrics). Fabio uses **Windows**: give PowerShell
commands (`.\mvnw.cmd`, `uv run ...`). Explain every step to Fabio before and after doing it
(CLAUDE.md, "Working with your user").

## Step 0: environment (first session)

1. JDK 21: `java -version` must say 21 or more. If missing, install Temurin 21
   (https://adoptium.net, the Windows .msi installer, with "Set JAVA_HOME" ticked).
2. `.\mvnw.cmd -q -DskipTests package` must create `target\jts.jar`.
3. `uv sync` (uv: https://docs.astral.sh/uv/).
4. Disk: tell Fabio how much is free; F1 on the archive needs the archive (1 GB) plus the
   statistics files (a few hundred MB); the full index for F3-F5 needs 1-3 GB more.
5. Download the archive only when F1 is ready to run on it (see "Data" in `README.md`), after
   asking him.

## F1 Statistics exporter (after D1: you need `TableReader`)

While D1 is not pushed: read the contracts and course.md section 4, and plan with Fabio which
statistics and charts tell the best story (below).

1. `it.uniroma3.jts.stats.StatsExporter`, command `jts stats <input> <outdir>`: one pass over
   the tables with `TableReader`, writing `tables.csv` and `columns.csv` as in
   `docs/contracts.md` section 5 (fix the exact columns and update the contract). Add a
   `values.csv` with the **number of columns containing each value** only if it fits in memory
   on the sample; on the full archive the same distribution is read from the index instead
   (the document frequency of each term of the field `value`: ask Gioia in an issue for a
   `jts terms <indexDir>` dump or write it yourself after agreeing).
2. Tests: on 3 tables written in the test, every number of the CSVs checked against values
   computed by hand.
3. Run on the sample (minutes) and on the archive (one long pass, in the background).

## F2 Dataset statistics and charts

`analysis/dataset_stats.py` reads the CSVs and writes to `results/dataset/` a summary table
(`summary.md`) and the figures. Required (slide 4 of the homework): number of tables; mean rows;
mean columns; mean null values per table; distributions of rows, of columns, of distinct values
per column. Useful extras, each with a one-line reading: tables per Wikipedia page; share of
empty cells; cell types (link, text, number, date); header presence; ratio distinct/cells per
column (the "Italia, Italia, Italia" columns); **distribution of value frequencies** (how many
columns contain each value: it is the length of the posting lists, which explains MergeList's
cost, so Daniel needs it for E4) and the most frequent values. Use log scales for long tails;
sober matplotlib style, readable at a distance. Check every number of the summary on the sample
against a quick independent count (pandas one-liner) and say so in the log.

## F3 Effectiveness queries (Thursday 10:00, needs `jts query` from G3)

1. 25 query columns from the full collection, stratified: about 10 with entity names (key
   columns: countries, people, clubs, cities), 8 categorical with few distinct values, 7
   numeric or dates (years, ranks). Procedure documented and reproducible (random draw with a
   fixed seed inside each stratum, plus a minimum of 5 distinct values).
2. For each query, a one-sentence information need ("enrich this table of football clubs with
   more attributes of the same clubs").
3. Judging guidelines, short: a candidate is **useful** (1) if joining on those columns links
   the same real-world entities and brings new attributes; **not useful** (0) if the overlap is
   accidental (shared years, codes, categories) or the join would multiply rows meaninglessly.
4. Push them and open an issue for Daniel and Gioia to approve them.

## F4 Judgments (Thursday 14:00-16:00, all three)

Pool: the union of the top-10 of plain MergeList and of the E7 variants for each query. Split
the pool in three, with 20% of the pairs judged by two people (Cohen's kappa). Give each
person a simple file to fill (CSV with the query need, the two headers and a preview of the
two columns). Claude may pre-fill a suggestion, but each judgment is confirmed by a human, and
the slides say so.

## F5 Effectiveness experiments E6-E7

`evaluation/effectiveness.py`: P@1, P@5, P@10 per stratum and overall for plain MergeList (E6)
and for the variants (E7: drop candidates that are mostly numeric or have fewer than 3 distinct
values; Jaccard re-ranking of the top-100), paired randomization test on P@5, kappa. Metric
code tested on a hand-computed example. Results and figures in `results/effectiveness/`, with
an honest reading: where overlap works, where it fails (course.md 3.8).

## F6 Slides (Thursday evening)

`slides/fabio.md` in Italian: for each slide a title, one line, the figure or table, and the
speech (about 4 minutes for the dataset, 3 for effectiveness: goal, dataset, metric, result,
meaning for each experiment). Then `slides/domande-fabio.md`: 10-15 likely questions on your
part with short answers.

## Prepare Fabio for the oral

He must explain without notes: what is in the dataset and how we read it; why the distributions
are long-tailed and what that means for MergeList; how the queries were chosen; what "useful
join" means; P@k and kappa; why high overlap is not always a good join.
