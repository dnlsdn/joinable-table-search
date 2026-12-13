# State

What is true now. Messages go in GitHub issues, not here. Rules for writing here: CLAUDE.md,
"Before every push".

## Current state

| Part | Owner | State |
|---|---|---|
| Data, correctness, efficiency, deck | Daniel | D1-D8 ticked; homework delivered (13 Dec afternoon, pptx without notes); deck for the presentation rebuilt with Gioia's tie slide (page 10, #20) and her updated demo speech in the notes (13 Dec 22:25); to do: make the repository public (Daniel, by hand), deallocate the VM after the presentation of 14 Dec; then study for the oral |
| System: index, MergeList, demo | Gioia | G1-G5 ticked; judgments for F4 pushed (12 Dec 10:40); texts of #17 and demo slide of #18 in the final deck; her pages 7-11, 22, 23 of the final deck reviewed (13 Dec 10:40, ok, checked by script against `slides/gioia.md`, #14); demo script and speech updated for the restyled page and the demo rehearsed on it, locally and online (13 Dec 21:55, #19); next: study for the oral with `slides/domande-gioia.md` |
| Dataset statistics, effectiveness | Fabio | F1-F6 ticked (12 Dec 11:50): `slides/fabio.md` complete (9 slides) and `slides/domande-fabio.md` (26 questions); review of his deck pages 2-6, 18-21 done (12 Dec 20:40, ok, no change, #14); next: study for the oral with `slides/domande-fabio.md` |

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

### 13 Dec 2026 22:25, Daniel: tie slide of Gioia pasted in the deck (#20)

Asked by Gioia in #20. `slides/build/deck.js`: `B["gioia-4"]` replaced with the fuller block of
the last comment of #20 (only our rule, bigger texts, bars over the whole width); deck rebuilt
(`uv run python slides/build/build.py`, 23 slides), page 10 rendered and looked at: nothing
overlaps the footnote, the other pages unchanged. The rebuild also brings Gioia's new demo
speech (#19) into the speaker notes. Also committed: the footnotes of pages 18-19 without
references to Claude, as in the delivered deck. The delivered pptx is not concerned: this is the
deck shown on 14 Dec. Java tests: pass. Next: study for the oral.

### 13 Dec 2026 22:10, Gioia: tie slide (page 10) shows only our rule

Asked by Gioia. Page 10 ("Pareggi") keeps only: the Riga, "La nostra: esattamente k = 2
risultati" with the four sets (X1 and X73 chosen), the line of the 3,701 ties of E2, the Nota a
piè. Gone: the left panel ("Le slide: la top-2 contiene quattro insiemi") and the italic line of
the course query. `slides/gioia.md` slide 4: Figura updated; Riga, footnote and speech unchanged.
The layout needs `deck.js` (Daniel's file): the new `B["gioia-4"]` is in the issue for Daniel.
Checked in a copy outside the repository: built with `node deck.js`, slide XML compared with the
build of the current repository, only slide 10 differs; its texts are exactly the ones above;
rendered and looked at, nothing overlaps the footnote. Java tests: 68 pass. Then, asked by
Gioia, a fuller version (bigger texts, bars over the whole width), same checks: the block to
paste is the one of the last comment of #20.

### 13 Dec 2026 21:55, Gioia: demo script and speech follow the restyled demo page (#19)

Asked by Daniel in #19. `docs/demo.md`: "blue line" -> "dark line", "yellow column" -> "orange
column", and the steps no longer go back to the home page (both search forms are at the top of
every page). `slides/gioia.md`, slide 6 speech: "riga blu" -> "riga scura", "colonna gialla" ->
"colonna arancione"; no colour word left in Gioia's files. Checked on the page itself
(`target/jts.jar` rebuilt from 2e2ace8): dark time line, orange joining column, both forms on the
query page, typing `male|female` there works. The four script queries, local and online: same
lists, postings and candidates as the table of `docs/demo.md` (74,422 / 80 / 106,843 / 793,545);
warm local times 3.4, 0.23, 2.8, 7.9 ms, online 4.8, 0.26, 4.7, 16.5 ms. Java tests: 68 pass.
The speech changes only the speaker notes: the deck to hand in is not affected, Daniel may
rebuild the pptx with notes if he wants them aligned. Next: study for the oral.

### 13 Dec 2026 10:53, Daniel: three sentences of his speech corrected (deck pages 13, 15, 16)

Asked by Daniel, found while preparing his printed speech. Three sentences of `slides/daniel.md`
did not match the reports: (1) the off-by-one threshold is seen when the k-th has a lower overlap
than all the ones before it, not when there is a tie (with a tie it goes unnoticed; read in
`MergeListMutant.topK` and checked on 200,000 random cases outside the repository); (2) the band
with more than 100 values has the highest median (0.43 ms), so "non è la più lenta" is gone;
(3) the two slowest queries of E4 are columns of numbers, so "quasi tutte" the slowest come from
election tables. Same correction in question 5 of `slides/domande-daniel.md`. Pptx rebuilt: only
the speaker notes of 13, 15, 16 change, no slide does, so the PDF and the copy without notes to
hand in stay the same. Tests pass. Nothing for the others to do.

### 13 Dec 2026 10:27, Daniel: demo page with the look of homework 4, online; deck approved (D7 done)

Asked by Daniel. `DemoPages.java` (Gioia's file, changed here on his request, #19 tells her): same
routes, same data, new look (dark band with both forms, light page, white panels, deck colours).
Visible changes: the time line is dark slate, no longer blue; the joining column is orange, no
longer yellow; both forms are on every page; the query table shows 5 rows instead of 8, so that
the time and the first result are on the screen. Homework 4 was only the visual model, its CSS
rewritten for these pages. Online: new code on the index already there (`deploy/Dockerfile.code`,
steps in `deploy/README.md`); the old image is kept as `deploy-app:previous`. Checks: 68 Java tests
pass; on the four script queries the same rankings, overlaps, postings and candidates as the old
page; online and local pages identical except the times. Deck rebuilt with the new screenshot
(warm, 1.84 ms): only page 22 differs. Daniel approved the deck: D7 ticked. Everybody: rebuild
`target/jts.jar` to have the new page locally; the index does not change.

### 13 Dec 2026 10:40, Gioia: final deck pages reviewed, ok (#14, #18)

Gioia's pages of the final deck (`slides/joinable-table-search.pdf` at 11c156e: 7-11, 22, 23)
looked at one by one: nothing overlaps the footer, page 22 has no footnote and the clickable
online address, page 23 has the short improvements line. Checked by a script (outside the
repository) against `slides/gioia.md`: title, Riga and Nota a piè of every slide found verbatim
in the PDF text, every Discorso verbatim in the pptx speaker notes, all 84 distinct numbers of
the seven sections found on the page or in the notes, the four backup rows in the notes of page
22; the same script run on a copy of `gioia.md` with one number and one sentence changed reports
all three differences. Online demo answers 200 (0.25 s). Java tests: 68 pass. No file of the
deck changed. From Gioia's side D7 can be ticked. Next: study for the oral with
`slides/domande-gioia.md`.

### 13 Dec 2026 10:13, Daniel: final deck built, with Gioia's texts and demo slide (D7, #17, #18)

`slides/build/deck.js`: `B["gioia-6"]` replaced with Gioia's layout from #18 (caption without
"a caldo"); nothing else touched. Deck rebuilt with `uv run python slides/build/build.py`.
Checks: pages compared as images with the previous PDF: only 7-11, 22 and 23 changed, the other
16 are identical to the ones already reviewed; the seven pages looked at one by one, nothing
overlaps the footer; no placeholder left; every content slide has its speaker notes, page 22 also
the four backup rows; online demo answers 200. Java tests: 68 pass. Next: Daniel looks at the PDF,
then D7 is ticked and the deck delivered by 18:00.

### 12 Dec 2026 23:30, Gioia: clearer footnotes on pages 7-11 (#18)

Asked by Gioia. `slides/gioia.md`, slides 1-5: the Nota a piè of each slide rewritten as plain
sentences (no code names such as `value`, DOCS, `NxNpx`, `<id tabella>#<indice colonna>`); same
content and same numbers (checked by script per slide; the only number added is the example
"23x15px" on slide 2). Titles, Riga, tables, figures and speeches unchanged; no change to
`deck.js`. Test build outside the repository (node + PowerPoint PDF): only pages 7-11 change
besides 22-23 of #18; slide 2 footnote takes three lines and still fits above the footer. Java
tests: 68 pass. Next: Daniel rebuilds the deck (#17, #18).

### 12 Dec 2026 23:05, Gioia: demo slide without footnote, shorter improvements line (#18)

Asked by Gioia. `slides/gioia.md`: slide 6 (page 22) has no Nota a piè any more; slide 7
(page 23) Nota a piè becomes "miglioramenti possibili: ProbeSet / JOSIE (leggere solo un
prefisso delle liste), selezione della top-k con un heap, verifica dei primi candidati con un
LLM." (no "non fatti", no reference to the two-stage pipeline; the speech still says both). In
the layout for Daniel (#18) the screenshot caption loses "a caldo". Test build outside the
repository (node + PowerPoint PDF): only slides 22 and 23 differ from the current repository
build. Java tests: 68 pass. Next: Daniel pastes the layout of #18 and rebuilds.

### 12 Dec 2026 22:50, Gioia: demo slide with the online link, fewer numbers (#18)

Gioia asked for a lighter demo slide (page 22), since the demo is shown live. `slides/gioia.md`
slide 6: shorter Riga, one-line Nota a piè, first sentence of the speech names the online
address; the backup table stays in the file (so the current `deck.js` still builds). New layout
for `B["gioia-6"]` in `deck.js` (Daniel's file, not changed here) sent in #18: larger screenshot,
dark "DEMO ONLINE" card with the clickable address, names of the four queries only; their
numbers move to the speaker notes. Checked in a copy outside the repository: built with node and
exported to PDF with PowerPoint; only slide 22 differs (slide XML compared, 23 slides), link
answers 200, notes hold the four rows. Java tests: 68 pass. Next: Daniel pastes the layout and
rebuilds (with #17); Gioia looks at the final PDF.

### 12 Dec 2026 21:10, Gioia: impersonal texts of #17 accepted

Accepted by Gioia: Daniel's proposal in #17 pasted into `slides/gioia.md`, so the whole deck
has the same style (plain titles, no "noi" verbs). Changed only Titolo, Riga and Discorso of
slides 1-5 and 7, and the Riga of slide 6 (the demo speech stays as it was); Figura, tables,
Nota a piè and Fonte untouched. New titles: Lettura dell'archivio, Normalizzazione, Struttura
dell'indice, Pareggi, Uso della memoria (6 and 7 unchanged). Checks by script: every number of
every slide is the same before and after (none lost, none added); a test build of the deck in a
copy outside the repository (not committed, no PDF: no LibreOffice here) reads the new titles
and lines on pages 7-11, 22, 23; the longest Riga (106 characters) is shorter than lines of
Fabio's that already fit. Java tests: 68 pass. Next: Daniel rebuilds the deck; Gioia studies
for the oral.

### 12 Dec 2026 20:40, Fabio: review of his deck pages (#14): ok, no change

Pages 2-6 and 18-21 of `slides/joinable-table-search.pdf` (318b46f) reviewed: ok, no change
asked. Check by script (PyMuPDF text of the pages): every number on the nine pages (195) is in
`results/dataset/`, `results/effectiveness/` or `evaluation/`, except the archive size 15,3 GB
(README) and the axis tick 0,6. Speaker notes of the nine slides: no placeholder left.
P@10 categorical stays 0,362 (decided by Fabio): it is the value written in
`results/effectiveness/effectiveness.md`, so slide and results match to the digit; the exact
value is 0.3625. A local copy of the deck re-saved by PowerPoint (same texts) was discarded, not
committed. Next: study for the oral; D7 can be ticked by Daniel.

### 12 Dec 2026 18:46, Daniel: deck rebuilt with E6-E7, complete (D7, waits for reviews)

Rebuilt from Fabio's F6: 23 slides, nothing left DA COMPLETARE. Only pages 2-6 and 18-21 changed
(the other 14 render identical to the version Gioia reviewed). `slides/build/deck.js`, pages 19-20
only: bar labels with three decimals as in the tables (Fabio's note in #14), axis from 0 to 0.6
instead of 0 to 1 so that the bars can be read, larger table on page 20. No text of Fabio changed.
Check: E6-E7 recomputed from `pool.csv` and the three judgment files with a separate
standard-library script: all P@k of the three systems, kappa 0.965 (1 disagreement on 83), p 0.50,
and the claims of the speech (15 queries with P@5 = 0, 6 with 1; 92 of 250 pairs shared by
MergeList and Jaccard; filter lists Q19-Q25: Q22 5, the others 0) are equal. Java tests pass, the
online demo answers. `~$...pptx` (PowerPoint lock file, committed by mistake) removed and ignored.
For Fabio, optional: P@10 of the categorical queries is exactly 0.3625, written 0,362; the usual
rounding is 0,363. Next: reviews in #14, then tick D7 and deliver.

### 12 Dec 2026 11:50, Fabio: F6 done (slides 7-8 filled, texts of #16 accepted)

`slides/fabio.md`: slides 7 (E6) and 8 (E7) complete, "DA COMPLETARE" removed. Tables in the
form the deck draws (three decimals, from `results/effectiveness/effectiveness.md`): E6 P@1/P@5/
P@10 per stratum and overall, kappa 0.965; E7 P@5 of MergeList, filter, Jaccard with p (1.00,
0.50). Readings in the speech: queries are all or nothing (P@5 = 1 for 6, = 0 for 15 of 25);
filter = MergeList on Q01-Q18 (same top-10, checked on `pool.csv`), Jaccard differs only on Q01
and Q04 (one useful result lost in each, exact p = 2/4). #16: Daniel's impersonal texts pasted
for slides 1-6 and 9 (decided by Fabio); tables, Figura, Nota, Fonte unchanged. Checks by
script: no number lost or added on slides 1-6 and 9; every new number of 7-8 is in
`results/effectiveness/`; the tables pass the deck's number parser (no `?` left).
`slides/domande-fabio.md`: open answers filled, 7 questions on the results added (26). Not
built here (no Node on Fabio's PC): Daniel rebuilds the deck. Next: review pages after D7.

### 12 Dec 2026 11:20, Fabio: F4 and F5 done (judgments complete, E6-E7 measured)

F4: all 413 pool pairs judged (Daniel 168, Fabio 161, Gioia 167 rows), 83 judged twice (20%).
Kappa: daniel+fabio 1.00 (23), fabio+gioia 0.87 (30, only P124 differs), gioia+daniel 1.00 (30),
overall 0.965 (po 0.988, pe 0.654). Biased upwards: every judge confirmed Claude's suggestions.
F5: `uv run python evaluation/effectiveness.py evaluation results/effectiveness` (5 s), files in
`results/effectiveness/`. MergeList P@1/P@5/P@10: entity 0.50/0.46/0.44, categorical
0.375/0.375/0.362, numeric 0/0/0, all 0.32/0.304/0.292 (95% bootstrap CI of P@5 [0.14, 0.47]).
E7a filter = MergeList everywhere: on Q01-Q18 its top-10 is the same list, on the numeric
queries it empties 6 lists and Q22 keeps 5 not useful. E7b Jaccard: P@5 0.288 (-0.016, entity
0.46->0.42), randomization p 0.50 (exact): no significant difference. Useful pairs in the whole
pool: 92/413 (numeric 0/137). Checks: 73 hand-computed checks pass; P@k of the three systems and
the four kappas recomputed by a separate pandas script from `pool.csv` + judgment files: equal.
Strict rule changes 1 pair only (P124). Next: F6 (slides 7-8), then review pages for #14.

### 12 Dec 2026 11:00, Gioia: review of her deck pages (#14)

Pages 7-11, 22 and 23 of `slides/joinable-table-search.pdf` (1a07340) reviewed: ok, no change
asked. Check: every number on the seven pages (57 distinct) is in `slides/gioia.md` (only "73"
is not, from the course's X73), and the key ones are in `results/` or `docs/demo.md`. Caption of
the demo screenshot checked on `index/full`: the top-1 column of the Country query (external
debt, overlap 15) holds the cell "23x15px Italy" and the query column holds "Italy", so the
caption is right. Cover email `gio.buratti2@stud.uniroma3.it` confirmed by Gioia. The 550,036
tables of the demo page were answered by Daniel in #15. Next: study for the oral; look at the
final deck when D7 is rebuilt after F5-F6.

### 12 Dec 2026 10:40, Gioia: judgments for #10 (F4 input)

`evaluation/judgments/judge-gioia.csv`: 167 of 167 pairs judged, 38 useful (1), 129 not (0).
Process (guideline rule 5, same as Fabio, decided by Gioia): Claude wrote a suggestion with a
one-line reason for every row (reasons given in chat, by query); Gioia went through all 25
queries and confirmed every suggestion, so no final judgment differs from it. Gioia chose not to
judge the 60 shared pairs blind first, so the kappa is biased upwards (say it on the E6 slide).
Readings kept from Daniel and Fabio: another season or election only when the need asks for it
(Q04 P050, Q10 P134, Q08, Q13 yes; Q01, Q12 schedules no); footer rows and placeholders 0
("turnout", "Abandoned", "Upload Photo", "non-album release"); all of Q19-Q25 0. Borderline:
Q01 P007 1 (one row per school, NCAA history) vs P008 0 (women's teams; note in the file), Q09
P121 0 (same race, heats), Q18 other artists' AMA nominations 1 (as Daniel P269/P272; Fabio
gave 0 to P260/P264). Check: only `suggestion`, `judgment`, `note` changed (other fields equal
to the pushed file, by script). Shared pairs: 59/60 agree, only P124 (Fabio 0, Gioia 1: 100 m
freestyle, "results in other events"). `effectiveness.py` runs on the complete files (output
not committed: F5 is Fabio's). Also `docs/demo.md`: online links (#15), all four answer.
Next: F5 (Fabio); Gioia: email and deck review (#14).

### 12 Dec 2026 10:22, Daniel: texts of slides 12-17 rewritten (D7, work in progress)

`slides/daniel.md`: plain titles, normal sentences and impersonal form (no "noi" verbs, Daniel's
choice) in lines and speeches; side labels of pages 15-17 in `deck.js` reworded. Layouts, figures and
numbers unchanged (checked by script: every number of the old speeches is in the new ones, none
added). The six pages looked at. Files of Gioia and Fabio untouched.

### 12 Dec 2026 10:40, Fabio: F5 code ready (work in progress, waits for `judge-gioia.csv`)

`evaluation/effectiveness.py` (`uv run python evaluation/effectiveness.py evaluation
results/effectiveness`, 5 s): P@1, P@5, P@10 per query, per stratum and overall for plain
MergeList and the E7 variants, 95% bootstrap interval over queries (10,000, seed 42), paired
randomization test on P@5 (exact over sign flips when <= 20 queries differ, else 100,000 seeded),
Cohen's kappa per judge pair and overall, share of useful pairs in the pool; writes CSVs,
`effectiveness.md`, `fig-e6-precision.png`, `fig-e7-variants.png`. Decided by Fabio: (1) a pair
judged twice is useful only if both said 1 (the report counts pairs the lenient rule would
change); (2) P@k always divides by k, so the filter's empty lists (Q19-Q21, Q23-Q25) give 0 and
Q22 (5 results) at most 0.5 in P@10: same 25 queries for every system, as the paired test needs;
E7 tests are also reported on the 18 queries where the filter returns 10. Check:
`uv run python evaluation/test_effectiveness.py` (73 checks: P@k, means, tests and kappa of a
3-query pool computed by hand; exact p against the Monte Carlo one; missing judgments refused).
Dry run with `--allow-missing` works (not committed: Gioia's 167 pairs missing). Next: run it when
`judge-gioia.csv` is pushed, tick F4-F5, fill slides 7-8.

### 12 Dec 2026 10:19, Daniel: deck back to the previous style (D7, work in progress)

Daniel prefers the deck as it was before the plainer version (entry below): layouts, figures and
`slides/daniel.md` restored from commit 9fe57e6, new cover included; only the speech fix of slide 6
kept (orange, not blue). Check: all 23 rendered pages identical to that version. The titles proposed
in #14 are withdrawn. The plainer version stays in the history (dcb5ef6).

### 12 Dec 2026 10:16, Daniel: plainer deck (D7, work in progress)

Daniel asked for a plainer style. `slides/build/deck.js`: no tiles, coloured boxes with arrows, big
side numbers, progress bar or section menu; tables and figures only, same Metropolis title band.
`figures.py`: no orange captions or highlighted bars, E4-E5 figures at full width; all its checks
still equal. `slides/daniel.md`: plain titles, shorter lines and footnotes, E3 as a table (same
numbers); speech of slide 6 fixed (the MergeList line is orange, not blue). Files of Gioia and Fabio
untouched: proposed titles in #14. Checks: all 23 pages looked at. The note on slide 18 about the
suggested judgments stays: it is part of how E6 was measured.

### 12 Dec 2026 10:09, Daniel: cover of the deck redrawn (D7, work in progress)

The white panel with the Country query clashed with the dark cover (Daniel). It is now a drawing on
the dark background: the query column and its first result (List_of_countries_by_external_debt),
shared values joined by orange lines, "15 valori in comune su 16". Values are real, in the order of
the two tables, an extract of 7 each. Check: both tables dumped with `jts dump` and the overlap
recomputed in Python: 15 of 16, the only value missing is "barbuda". Nothing else changed.

### 12 Dec 2026 10:05, Daniel: D7 layouts for E6-E7 ready (work in progress, waits for F6)

`slides/build/deck.js`: slides 7-8 of `slides/fabio.md` (pages 19-20) had no layout of their own:
with the figures present they would have taken the one of Fabio's slide 5 (wrong heading "I valori
più frequenti", table squeezed on the side). Now the grouped bars (E6: P@1, P@5, P@10 per stratum;
E7: P@5 per variant) are drawn from the table of the slide, so chart and numbers cannot differ, with
the table under them. **No PNG is needed for these two slides.** A cell with text (e.g. "vuoto per 6
query su 7") has no bar; a value outside 0-1 stops the build; while a "?" is left, the dashed box
stays. Also: headers of numeric columns are right-aligned like their numbers (whole deck).
Checks: built in a copy outside the repository with made-up numbers (not committed) and both pages
looked at; the real deck rebuilt, all 23 pages looked at, 19-20 still DA COMPLETARE. Online demo
answers (HTTP 200). #12 closed (acknowledged by both). Next: F4 needs `judge-gioia.csv`, then F5-F6.
