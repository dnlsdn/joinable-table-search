# Contracts between the parts

These are the interfaces the three parts rely on. Changing anything here is a **contract
change**: open an issue with the label `contract-change` for the other two (CLAUDE.md, "Talking
to the other sessions") and write it under "Contract changes" in `STATE.md`. The Java side of the
contract is in `src/main/java/it/uniroma3/jts/model/` and `.../search/`.

Owners: section 1-2 Daniel (data), 3-4 Gioia (system), 5 Fabio (dataset statistics), 6 everyone.

## 1. Data model (Daniel)

`Table` and `Column` (Java records in `it.uniroma3.jts.model`):

| Field | Meaning |
|---|---|
| `Table.id` | the MongoDB `_id.$oid` of the dump (24 hex characters), unique |
| `Table.page` | Wikipedia page (`referenceContext`) |
| `Table.rows` | rows of the grid, header rows included (`maxDimensions.row + 1`) |
| `Table.headerRows` | leading rows made only of header cells |
| `Table.keyColumn` | key column by the T2K heuristic of the dump, numbered like the kept columns (issue #11), -1 if absent |
| `Column.index` | position in the table, from 0 |
| `Column.header` | text of the header cells of the column, joined by " / "; "" if none |
| `Column.cells` | cleaned text of the data cells in row order, "" for empty or missing cells |
| `Column.values` | distinct normalized non-null values of `cells` (section 2): the set X |
| `Column.key()` | `<tableId>#<index>`, unique in the collection |

The reader, `it.uniroma3.jts.data.TableReader` (step D1), streams tables one at a time and never
holds the collection in memory. It reads three formats with the same API:

1. the original archive `data/raw/tables.tar.gz` (1 GB compressed, **15.3 GB uncompressed**:
   it is **never extracted** to disk, it is read as a stream);
2. the sample `data/sample/tables-sample.jsonl.gz` (committed, section 6);
3. the hand-made tables in `data/toy/` (step D2).

The peculiarities of the original format and the reading choices (header rows, row headers,
missing cells, spans) are documented in `docs/dataset-format.md` (step D1).

## 2. Normalization of values (Daniel)

A cell becomes a value of the set X through `it.uniroma3.jts.data.Normalizer.normalize(String)`,
which returns the normalized value or `null` (a null value, not part of the set):

1. Unicode NFKC, then lower case (`Locale.ROOT`);
2. whitespace (also non-breaking) collapsed to one space, then trimmed;
3. image size markers of icons removed (`23x15px spain` becomes `spain`; exact rule in
   `docs/dataset-format.md` section 4; added on 10 Dec, issue #6);
4. null values: the empty string and the placeholders listed in `docs/dataset-format.md`
   (for example "-", "–", "—", "?", "n/a").

The same function is applied to the cells when indexing **and** to the query values: that is
what makes the overlap meaningful. The exact rules are fixed by D1 after looking at the sample;
any later change is a contract change (the index must be rebuilt by everyone).

## 3. Search API (Gioia; Daniel's oracles implement it too)

`it.uniroma3.jts.search.JoinSearcher`:

```java
List<JoinResult> search(Set<String> query, int k, String excludeTableId)
SearchStats lastStats()
```

1. `query` is a set of **normalized** values. The searcher does not normalize again.
2. Results: only columns with overlap > 0; at most k; **ordered by overlap descending, ties
   broken by column key ascending** (`String.compareTo`). Two correct implementations therefore
   return identical lists: this is what makes the correctness tests exact.
3. `excludeTableId`: columns of that table are skipped (null: none). A query built from a column
   of the collection passes its own table id, so it does not find itself.
4. `JoinResult(columnKey, overlap)`; `SearchStats(queryValues, listsRead, postingsRead,
   candidates, nanos)` for the efficiency experiments: `postingsRead` is the sum of the lengths
   of the posting lists read (the cost model of slide 24).
5. Implementations: `MergeListSearcher` (Gioia, on the Lucene index), `BruteForceSearcher` and
   `BooleanQuerySearcher` (Daniel, oracles for the correctness tests).

## 4. Lucene index layout (Gioia)

One Lucene document **per column** with at least one non-null value. Index directory:
`index/<name>/` (ignored by git), built by `java -jar target/jts.jar index ...` (CLAUDE.md,
"Commands"). Fields:

| Field | Type | Content |
|---|---|---|
| `value` | `StringField`, not stored, index options DOCS | one term per distinct normalized value |
| `key` | `StringField`, stored | `<tableId>#<index>` |
| `table` | `StringField`, stored | table id (used to exclude the query's table) |
| `col` | `StoredField` (int) | column index |
| `size` | `StoredField` (int) | number of distinct values |
| `page`, `header` | `StoredField` | for display |

Built by `it.uniroma3.jts.index.ColumnIndexer`: committed once and merged into **one segment**
(the index is never updated, so every query value is looked up in one term dictionary).
Values longer than Lucene's term limit (32,766 bytes in UTF-8) cannot be terms: they are left
out and counted by `jts index`; a column with no other value is skipped. An oracle that works on
`Column.values()` must leave out the same values to agree with the index. `size` is |X| with
them included.

**Table store** (for display, and to turn a column key back into its query set): a second
Lucene index in `index/<name>/tables/`, one document per table with at least one indexed
column, read with `it.uniroma3.jts.index.TableStore.open(indexDir).get(tableId)`, which returns
the `Table` (its sets X recomputed with the normalizer, equal to what `TableReader` gives).

| Field | Type | Content |
|---|---|---|
| `id` | `StringField`, stored | table id |
| `page` | `StoredField` | Wikipedia page |
| `pageText` | `TextField`, not stored | page name with "_" as spaces, to look a table up by words |
| `json` | `StoredField` | the whole table in the compact JSON of the sample format (section 6) |

If a field is added, removed or renamed, it is a contract change.

## 5. Dataset statistics files (Fabio)

`java -jar target/jts.jar stats <input> <outdir>` (step F1) writes, with one row per table and
per column, CSV files in UTF-8 with a header line:

1. `tables.csv`: `table_id, page, rows, header_rows, data_rows, columns, cells, empty_cells,
   null_cells, key_column`;
2. `columns.csv`: `column_key, table_id, index, header, data_cells, empty_cells, null_cells,
   distinct_values, numeric_share`;
3. `values.csv` (only with `--values`; on the archive too: 9,297,442 rows, 327 MB, 1.5 GB heap):
   `value, columns`, the number of columns whose set X contains the value (= the length of its
   posting list in the column index), most frequent first.

Definitions (implemented in `it.uniroma3.jts.stats.StatsExporter`): data cells are the cells
of `Column.cells` (header rows excluded), so `cells` = `data_rows` x `columns`; `empty_cells`
counts cells whose text is "" (empty or missing in the grid); `null_cells` counts cells that
`Normalizer.normalize` turns into null (the empty ones plus the placeholders), so it is always
>= `empty_cells`; `distinct_values` = |`Column.values`|; `numeric_share` is the share of
non-null cells whose normalized value is a plain number (sign, digits with optional thousands
separators, decimals, percent: "1990", "1,000", "45%"; not "12 may 1990"), written with 4 decimals
(halves rounded up: 29/32 = 0.9063), empty if the column has no non-null cell. Quoting follows RFC 4180; lines end with "\n".

The full-dataset files go to `data/work/stats/` (too large for git); the aggregated tables and
figures that the slides use go to `results/dataset/` (committed).

## 6. Shared files in the repository

| Path | Owner | Content |
|---|---|---|
| `data/sample/tables-sample.jsonl.gz` | Daniel (D1) | 5,000 tables drawn uniformly at random (seed 42) from the whole archive, in our cleaned format: one JSON table per line (`id`, `page`, `rows`, `headerRows`, `keyColumn`, `columns`: `index`, `header`, `cells`) |
| `data/toy/` | Daniel (D2) | the hand-made tables and the expected answers computed by hand |
| `results/` | each owner | metrics (CSV), figures (PNG/SVG) and short reports that the slides use |
| `slides/<name>.md` | each person | content and speech of their slides, in Italian |

Never commit `data/raw/`, `data/work/`, `index/`, `results/runs/` (see `.gitignore`).
