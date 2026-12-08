# Brief: Gioia (system: index, MergeList, interface, demo)

You build the system itself: the Lucene index of the columns, MergeList on top of it, the
command line and the small web page for the demo. In the presentation you explain the technical
challenges and run the live demo. Read `docs/course.md` section 3 (MergeList) before G1.

Your code is in `src/main/java/it/uniroma3/jts/index/`, `.../search/` (not the three contract
files) and `.../web/`. Explain every step to Gioia before and after doing it (CLAUDE.md,
"Working with your user").

## Step 0: environment (first session)

1. JDK 21: `java -version` must say 21 or more. If missing, install Temurin 21
   (https://adoptium.net, the macOS .pkg installer).
2. `./mvnw -q -DskipTests package` must create `target/jts.jar` (the wrapper downloads Maven
   by itself the first time).
3. `uv sync` (uv: https://docs.astral.sh/uv/) for the session scripts.
4. Disk: `df -h .` and tell Gioia how much is free. G1 on the full archive needs the archive
   (1 GB) plus the index (expected 1-3 GB; measure it on the sample and extrapolate before
   building). If there is less than 6 GB free, tell her and plan with her what to clean.
5. Download the archive only when G1 is ready to run on it (see "Data" in `README.md`), after
   asking her.

## G1 Column index (after D1: you need `TableReader`)

While D1 is not pushed: read the contracts, the MergeList slides summary, and write G1 against
the `Table`/`Column` records; test it on a few tables built in the test itself.

1. `it.uniroma3.jts.index.ColumnIndexer`: reads tables with `TableReader`, writes one Lucene
   document per column with at least one value, with the fields of `docs/contracts.md` section
   4. `value` must be a `StringField` with index options DOCS only (no frequencies, no
   positions: MergeList needs only "which columns contain this value").
2. Command `jts index <input> <indexDir> [--limit N] [--fraction F --seed S]`: input is the
   archive or the sample; `--fraction` keeps a random fraction of the tables (Daniel needs 10%,
   25%, 50%, 100% for E5). Print at the end: tables read, columns indexed, columns skipped
   (no values), distinct values (terms), time, index size on disk. Commit once at the end; use
   a large RAM buffer (e.g. 256 MB) and `-Xmx3g` at most.
3. Table store for display: the demo must show the candidate table. Decide with Gioia the
   simplest option (for example a second small Lucene index or stored field with the table as
   compact JSON) and document it in `docs/contracts.md` section 4 (contract change issue).
4. Tests: index the tables built in the test, then check with Lucene's own API that each value
   has exactly the expected posting list (computed by hand in the test).
5. Run it on the sample and write in the log: time, columns, terms, size. Extrapolate to the
   full archive and tell Gioia whether her disk is enough.

Done when: as in `PLAN.md`.

## G2 MergeList (after D2 for the final check)

1. `it.uniroma3.jts.search.MergeListSearcher implements JoinSearcher`, exactly as in the slides
   (course.md 3.4): for each query value, look it up in the term dictionary of the field
   `value` (`TermsEnum.seekExact` on each segment); if present, read the **whole** posting list
   (`PostingsEnum`) and increment `set2count` for each column (skipping `excludeTableId`); then
   sort by count and keep the top k with the tie-break of the contract (column key ascending).
2. Count the work in `SearchStats`: lists read, postings read, candidates, time.
3. Do not use Lucene scoring or `BooleanQuery` for MergeList: the point is to implement the
   algorithm. (Daniel uses a `BooleanQuery` as an independent oracle, so the two must stay
   different.)
4. Tests: the slide example (Roma, La Spezia, Milano, Vienna) written as a JUnit test, then
   Daniel's hand-made tests in `data/toy/` (D2) must all pass. If one fails, find out with
   Gioia whether the bug is in MergeList or in the expected answer, and tell Daniel in an issue
   if it is the latter.

## G3 Command line

`jts query <indexDir> --column <tableId#index> [--k 10]` (query = the values of that column,
excluding its table) and `jts query <indexDir> --values "a|b|c" [--k 10]` (values normalized
with `Normalizer` first). Print rank, overlap, column key, header, page, and the time and
`SearchStats`. This is what Fabio uses for the effectiveness queries: tell him in an issue when
it works on the full index.

## G4 Demo interface

A minimal web page served by the JDK's built-in `com.sun.net.httpserver.HttpServer` (no new
dependency), command `jts serve <indexDir> [--port 8080]`:

1. search a table by page name; pick one of its columns as the query;
2. show the top-k joinable columns with overlap, header, page, a preview of the candidate table
   with the joining column highlighted, and the search time;
3. sober look, no decorations; it must work offline.

Then `docs/demo.md`: a 3-minute script (which queries to show and why: a good join, an
accidental join like years or sex categories, a fast and a slow query), rehearsed on the laptop
used in class (to be decided with Daniel and Fabio in an issue; by default Daniel's).

## G5 Slides (Thursday evening)

`slides/gioia.md` in Italian: for each slide a title, one line, the figure or table, and the
speech (about 3 minutes for the challenges, 4 for demo and limits). Challenges to tell, each
with the choice made and why: reading 15 GB without extracting it, the peculiar format and the
normalization, index design (one document per column, DOCS only), ties and determinism,
memory and disk limits. Then `slides/domande-gioia.md`: the 10-15 questions the professor is
likely to ask on your part, with short answers.

## Prepare Gioia for the oral

After G2, make sure she can explain without notes: what a posting list is, why MergeList reads
every list completely, what `set2count` holds, why the cost grows with the length of the lists,
why overlap and not Jaccard, how we know MergeList is correct (Daniel's E1-E3).
