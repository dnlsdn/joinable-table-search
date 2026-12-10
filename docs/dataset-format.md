# The Mentor `tables` dataset: format and reading choices

Step D1 (Daniel). What the original archive looks like, every peculiarity found, and what
`it.uniroma3.jts.data.TableReader` does with each one. The numbers come from one full pass over
the whole archive (`jts sample`, 8 Dec 2026, 42 s on the Mac) unless marked "sample".

## 1. The archive

`data/raw/tables.tar.gz` (1 GB, from gitlab.com/Rm3UofA/Mentor/Datasets) holds a single file,
`tables.json`, of **15.3 GB**: one JSON table per line, a MongoDB export of WikiTEF. It is never
extracted: the reader decompresses gzip, walks the tar entries and parses the JSON with
Jackson's streaming parser, one table at a time (fields not needed, such as `innerHTML`, are
skipped without being built).

| | Whole archive |
|---|---|
| tables | 550,271 |
| cells | 43,452,478 |
| columns (after dropping the duplicate copies, section 3.6) | 2,319,184 |
| largest table | 6,102 rows; 28,999 columns (a broken colspan, section 3.6) |

## 2. One real table

Page `Afroasiatic_languages`, table `5a708a6ec868a712fd72a664`. Top-level fields (cells cut):

```json
{"_id": {"$oid": "5a708a6ec868a712fd72a664"},
 "className": "it.uniroma3.WikiTEF.model.Table.Table",
 "id": "http://dbpedia.org/resource/Afroasiatic_languages?dbpv=2016-10&nif=table&ref=7_2",
 "cells": [ ... ],
 "beginIndex": "14440", "endIndex": "14440",
 "referenceContext": "Afroasiatic_languages",
 "type": "http://persistence.uni-leipzig.org/nlp2rdf/ontologies/nif-core#OffsetBasedString",
 "classe": "wikitable",
 "maxDimensions": {"row": 15, "column": 6},
 "headersCleaned": ["Arabic", "Beja", "Coptic", "Hausa", "Kabyle", "Somali", "↓ number"],
 "keyColumn": 1}
```

One cell (the first one):

```json
{"className": "it.uniroma3.WikiTEF.model.Table.TableCellHeader",
 "innerHTML": "↓ <a href=\"/mediawiki/index.php?title=Number_(grammar)\" ...>Number</a>",
 "isHeader": true, "type": "HEADER",
 "Coordinates": {"row": 0, "column": 0},
 "cleanedText": "↓ Number",
 "Rows": [{"LinkBlue": true, "Title": "Number", "Href": "Number_(grammar)"}]}
```

The grid rebuilt from the coordinates (`*` = header cell, `##` = no cell at that position):

```
0  *↓ Number | *Arabic    | *Coptic | *Kabyle   | *Somali  | *Beja     | *Hausa
1  *↓ Number | katab      | mou     | afeg      | (empty)  | (empty)   | (empty)
2  *↓ Number | write      | die     | fly       | come     | eat       | drink
3  singular  | ʼaktubu    | timou   | ttafgeɣ   | imaadaa  | tamáni    | ina shan
...
9  dual      | taktubāni  | ##      | ##        | ##       | ##        | (empty)
```

Fields used: `_id.$oid` (table id), `referenceContext` (page), `maxDimensions`, `keyColumn`, and
for each cell `Coordinates`, `isHeader`, `cleanedText`. Not used: `innerHTML`, `Rows` (links),
the cell `type`, `headersCleaned`, `classe`, offsets.

## 3. Peculiarities and choices

| # | What we found (whole archive) | Choice in the reader |
|---|---|---|
| 1 | The table is a list of cells with coordinates, not a grid. Size: `maxDimensions` + 1. No cell lies outside `maxDimensions` (0 cells) and no two cells share coordinates (0) | grid of `maxDimensions + 1`; for safety a cell beyond it enlarges the grid and a duplicate keeps the first cell (both counted, both 0 today) |
| 2 | **Holes**: 2,815,443 grid positions have no cell at all, in 27,721 tables (5.0%); typically below a cell spanning several rows (the `dual` rows above) | a hole becomes the empty string "", like an empty cell |
| 3 | **Header rows**: 44,879 tables (8.2%) have no row made only of header cells; others have one or more | header rows = the leading rows whose positions all hold a header cell; their texts, joined with " / ", are `Column.header` (a header copied over two rows by a rowspan is written once) |
| 4 | **Row headers**: 514,520 header cells sit inside data rows (the first column `↓ Number`, `singular`, ...) | they stay data: they are values of their column |
| 5 | **Header rows after the data**: 56,042 rows made only of header cells come after a data row (totals such as `Win–Loss`, `Titles`) | they stay data rows: only the leading rows are header rows |
| 6 | **Spans**: the dump already copies the text of a merged cell into every position it covers. A wrong colspan can copy whole columns: `Ryan_Malcolm` has each of its 4 columns 130 times, `Vinnie_Jones` has a header cell copied over 28,988 columns | nothing to do for spans. A column identical to an earlier column of the same table (same header and same cells) is **dropped**: 150,203 columns (6.1%). A copy adds nothing to the join search (same set X, same table) and would fill the top-k with copies. The kept columns are numbered again from 0 |
| 7 | `isHeader` is a boolean in the whole archive (0 strings) | a string "true"/"false" is accepted too (counted) |
| 8 | `headersCleaned` is missing in 44,853 tables and is **sorted alphabetically**, not in column order (see the example) | not used: headers are rebuilt from the header cells of each column |
| 9 | `keyColumn` (T2K heuristic) is present in every table. It counts the original columns, so it must follow the renumbering of row 6 (issue #11: before the fix 908 tables of the archive had a key past their last column, 10 in the sample) | renumbered like the kept columns: the new index of the key column, or of the earlier identical column kept in its place when the key column itself was a dropped copy; -1 if missing or outside the grid |
| 10 | Cell `type`: WIKILINK, TEXT, EMPTY, NUMERIC, HEADER, DATE, LIST; every cell has a `cleanedText` (0 missing) | the type is not used; `cleanedText` is the text of the cell, unchanged in `Column.cells` |

All the counts above are printed at the end of `jts sample` (class `ReadStats`).

## 4. Null values and the normalizer

`Normalizer.normalize` (docs/contracts.md section 2): NFKC, lower case (`Locale.ROOT`),
invisible format characters removed (zero-width space, soft hyphen, direction marks), runs of
whitespace (also non-breaking) collapsed to one space, trimmed; image size markers of icons removed (below); then null for "" and for the
placeholders below.

**Image size markers** (issue #6, 10 Dec). Wikipedia icons (flags above all) leave their size in
the text: `23x15px Spain`, `23x15px United Kingdom 23x15px United States`, `Southampton23x15px`,
`SH 75 x20px →`, `Tetrahedral 40px`. On the sample 7.9% of the non-empty cells hold one (about
26,000 with `<W>x<H>px`, 1,213 with a width only), in 910 of the 5,000 tables. With the marker,
`23x15px spain` and `spain` are different values and a column of nations with flags cannot join
one without. Removed, anywhere in the cell: `<digits>x<digits>px`; `x<digits>px` and
`<digits>px` only when not glued to a letter or digit (so `18px12px` and `a12px` stay). A cell
holding only the icon becomes null. Checked twice: `NormalizerTest` (cases written by hand) and
the Python normalizer of `data/toy/verify_expected.py`, written as a character scan instead of
a regex, gives the same result as Java on all 154,647 distinct texts of the sample (headers
and cells): 0 differences. The comparison caught a bug of the first Java version (`18px12px`
became `18p`: the "x" of "px" was taken for the separator).

How the placeholders were chosen (sample, 5,000 tables, 356,728 data cells):
`java -jar target/jts.jar shortcells data/sample/tables-sample.jsonl.gz --top 2000 --max-length 7`
lists the most frequent short texts after the normalization steps, with the number of cells
and of tables. A text is a placeholder if it means "missing, unknown or not yet known" **and**
appears so in at least 5 different tables:

| Text | Cells | Tables | |
|---|---|---|---|
| "" (empty or hole) | 33,748 | 2,326 | null (9.5% of the data cells) |
| `—` (em dash) | 3,719 | 166 | placeholder |
| `-` | 2,756 | 92 | placeholder |
| `–` (en dash) | 880 | 90 | placeholder |
| `n/a` | 683 | 107 | placeholder |
| `none` | 219 | 33 | placeholder |
| `?` | 196 | 31 | placeholder |
| `unknown` | 39 | 19 | placeholder |
| `tba` | 37 | 14 | placeholder |
| `tbd` | 24 | 6 | placeholder |
| `--` | 95 | 5 | placeholder |
| `x`, `✔`, `•`, `●` | 286, 49, 216, 108 | 5, 3, 3, 2 | **values**: marks of presence in matrix tables |
| `vacant` | 82 | 24 | **value**: an office without holder has a meaning |
| `??`, `nil`, `null` | 109, 7, 7 | 1 each | values: fewer than 5 tables (`nil` also means zero) |
| `0`, `no`, `yes` | | | values |

Scores such as `1–0` and years such as `2013–14` are frequent but are values.

## 5. Our formats

1. **Sample** `data/sample/tables-sample.jsonl.gz`: 5,000 tables drawn uniformly at random from
   the whole archive by reservoir sampling (seed 42), in archive order; one JSON table per line
   (`id`, `page`, `rows`, `headerRows`, `keyColumn`, `columns`: `index`, `header`, `cells`).
   The sets X are not stored: the reader recomputes them with the normalizer.
   Built with `java -Xmx3g -jar target/jts.jar sample data/raw/tables.tar.gz
   data/sample/tables-sample.jsonl.gz --n 5000 --seed 42` (one pass, about 45 s).
2. **Hand-made tables** `data/toy/`: one `<id>.csv` per table (UTF-8, RFC 4180, comma
   separated); the first line is the header row; a short line is padded with "". The id and the
   page are the file name without `.csv`; `keyColumn` is -1.

## 6. How the reader is checked

1. `TableReaderTest`: a small `.tar.gz` built in the test with hand-written tables in the
   original format (holes, row headers, a totals row, two header rows, `isHeader` as strings,
   a duplicate column, duplicate coordinates, a cell outside `maxDimensions`, a macOS `._`
   entry): every field and every counter compared with values worked out by hand. Also the
   sample format (write and read back gives the same tables) and the CSV format.
2. `NormalizerTest`: each rule on inputs with the output written by hand.
3. `SamplerTest`: sizes, archive order, same seed same sample, and uniformity (over 20,000
   seeds every one of 10 tables is kept with frequency 3/10 within 0.015).
4. `data/sample/verify_sample.py`: an independent Python reimplementation of the rules of
   section 3 (tarfile + json, no shared code) rebuilds the 5,000 sample tables from the archive
   and compares them field by field with the sample: 0 mismatches. Its first run found 1
   mismatch out of 5,000: a header written `"\u2007Season\u2007"` (figure spaces) kept its
   spaces in Java, because `String.strip()` does not treat U+2007 and U+00A0 as spaces. Fixed
   (headers are trimmed with the normalizer's notion of space), a case added to the test, and
   the sample rebuilt.
5. The counts of the first 20,000 tables (tables with holes 1,164, without header row 3,787,
   without `headersCleaned` 3,764) were first obtained with a separate Python script and then
   matched exactly by `ReadStats`.
