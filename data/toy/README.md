# Hand-made tables (step D2)

Small tables whose top-k answers were computed **by hand**, so that MergeList (G2), the two
oracles (D3) and experiment E1 can be compared with an answer that does not come from any of
our programs.

## Format

One table per file, `<table id>.csv`, UTF-8, RFC 4180 (fields with commas or quotes in double
quotes). The first line is the header row; every other line is a data row. A missing field at
the end of a short line is an empty cell. Column `k` of table `t` has key `t#k` (from 0).
`TableReader.open(Path.of("data", "toy"))` reads the whole directory as **one collection**: 35
tables, 54 columns. Duplicate columns are not dropped here (that rule is only for the archive).

## Expected answers

`expected.json` holds 18 queries. For each: `values` (the query set Q, already normalized),
`column` (for a query built from a column: its key; `values` is then its set X), `exclude` (the
table to skip, or null), `k`, `expected` (the exact list: key and overlap, in order) and, for
queries with no exclusion, `stats` (query values, lists read, postings read, candidates).
`it.uniroma3.jts.verify.ToyCases.load()` reads it in Java.

How to use it: build the searcher on `data/toy`, run `search(values, k, exclude)` for every
case and compare with `equals` (the order is part of the answer).

Rules used everywhere (docs/contracts.md): only columns with overlap > 0, at most k, overlap
descending, ties by column key ascending **as strings** (`String.compareTo`).

## How the answers were computed

Each group of tables uses its own words, so a query of one group can only meet tables of the
same group: every answer below is computed by looking at that group only.

### A. Slide example (id-04, slides 19-23), tables `slide-x01` ... `slide-x92`

One table per set of the slide, one column, header `X1`, `X2`, ... The posting lists of the
slide are copied exactly:

| value | sets |
|---|---|
| roma | X1 X2 X4 X11 X31 X45 X73 X74 |
| la spezia | X1 X22 X34 X35 X36 X73 X83 X92 |
| milano | X1 X5 X6 X9 X11 X40 X45 X73 |
| vienna | (none) |

X1 also holds Torino, X2 Napoli, X73 Bologna: sets have other values, which do not matter.
Query Q = {roma, la spezia, milano, vienna}. Counting per set: X1 and X73 are in all three
lists (3); X11 and X45 are in roma and milano (2); the other 14 sets are in one list (1); 18
candidates. Vienna is not in the dictionary: no list. Lists read 3, postings read 8+8+8 = 24.

1. A1, k=1: X1 and X73 tie at 3; "slide-x01#0" < "slide-x73#0", so X1.
2. A2, k=2: X1, X73 (the top-2 of the slide).
3. A3, k=3: the third place is a tie at 2 between X11 and X45: X11 by key.
4. A4, k=4: X1, X73, X11, X45: the four sets the slide shows as ω.
5. A5, k=50: more than the 18 candidates, so all 18: the four above, then the 14 sets with
   count 1 in key order (x02, x04, x05, x06, x09, x22, x31, x34, x35, x36, x40, x74, x83, x92).
6. A6, Q = {vienna}: nothing in the dictionary, empty answer, 0 lists, 0 postings.

The slide writes "X93" in the hash map of slides 22-23: it is a typo for X92 (X93 is in no list).

### B. Exercise 1 (slide 55), table `ex1`

Columns `ex1#0..3` = X1..X4 of the slide: X1 = {v3}, X2 = {v1,v2,v3,v5,v6,v8},
X3 = {v1,v2,v3,v6,v8}, X4 = {v1,v2,v4,v5,v6,v7,v8}. Q = {v2,v4,v5,v7}.

| set | Q ∩ X | overlap |
|---|---|---|
| X1 | - | 0 |
| X2 | v2, v5 | 2 |
| X3 | v2 | 1 |
| X4 | v2, v4, v5, v7 | 4 |

B1, k=4: X4 (4), X2 (2), X3 (1). Only 3 results: X1 has overlap 0 and must not appear.
Cost of MergeList (the question of the slide): lists v2 = {X2,X3,X4}, v4 = {X4},
v5 = {X2,X4}, v7 = {X4}: 4 lists, 3+1+2+1 = 7 postings, 3 candidates.

### C. Exercise 2 (slide 56), table `ex2`

Same structure; the values are renamed `w1..w8` so that the two exercises can live in the same
collection without touching each other (otherwise Q would also hit the sets of exercise 1).
X1 = {w3,w4,w5,w7,w8}, X2 = {w1,w4,w5,w6,w7}, X3 = {w2,w4,w7}, X4 = {w2,w4,w5,w7};
Q = {w2,w4,w5,w7}.

| set | Q ∩ X | overlap |
|---|---|---|
| X1 | w4, w5, w7 | 3 |
| X2 | w4, w5, w7 | 3 |
| X3 | w2, w4, w7 | 3 |
| X4 | w2, w4, w5, w7 | 4 |

1. C1, k=4: X4 (4), then the three-way tie at 3 in key order: X1, X2, X3.
2. C2, k=2: X4, X1: the cut falls inside the tie.

Cost: w2 = {X3,X4}, w4 = {X1..X4}, w5 = {X1,X2,X4}, w7 = {X1..X4}: 2+4+3+4 = 13 postings.

### D. Normalization and duplicates, tables `norm-a..d`

| table | cells as written | set X |
|---|---|---|
| norm-a (query) | Apple, Pear, Plum, black cherry | apple, pear, plum, black cherry |
| norm-b | APPLE, "  apple ", Apple, Pear, "Black   Cherry" | apple, pear, black cherry |
| norm-c | Ａｐｐｌｅ (full-width, U+FF21...), Pe + soft hyphen U+00AD + ar, "Plum" + no-break space U+00A0 | apple, pear, plum |
| norm-d (header "Apple") | Apples, Pineapple, Plum | apples, pineapple, plum |

Query = column norm-a#0, its own table excluded.

1. norm-b: five cells but three distinct values (case and spaces merged, duplicates counted
   once): overlap 3, not 5.
2. norm-c: NFKC turns full-width letters into plain ones, the soft hyphen is an invisible
   format character and is removed, the no-break space is trimmed: overlap 3.
3. norm-d: the header "Apple" is not a value; "apples" and "pineapple" are other strings
   (no stemming, no substrings): only plum, overlap 1.

D1, k=10: norm-b (3), norm-c (3) (tie, by key), norm-d (1). D2, k=1: norm-b.

### E. Empty cells and placeholders, tables `nulls-a..d`

| table | cells | set X |
|---|---|---|
| nulls-a col 0 (query) | Oslo, -, (empty), n/a, Bergen | oslo, bergen |
| nulls-a col 1 | Norway, —, ?, (empty), unknown | norway |
| nulls-b | -, n/a, (empty), ?, Oslo | oslo |
| nulls-c | -, —, n/a, (empty), none, TBD | (empty set) |
| nulls-d | Tromsø, BERGEN, Oslo, Stavanger | tromsø, bergen, oslo, stavanger |

1. E1, column nulls-a#0, k=5: nulls-d (oslo, bergen: 2), nulls-b (oslo: 1). nulls-b shares
   four placeholders with the query column: a searcher that indexed them would give it 5.
   nulls-c has no value, so it has no document in the index and never appears.
2. E2, column nulls-c#0: the query set is empty, so the answer is empty.

### F. Excluding the query's own table, tables `self-a..c`

self-a has two columns: Color = {red, green, blue, yellow}, Shade = {red, green, blue}.
self-b = {red, green}; self-c = {blue, white, red, yellow}.

1. F1, column self-a#0, exclude self-a, k=3: self-c (blue, red, yellow: 3), self-b (2).
   self-a#1 has overlap 3 but belongs to the excluded table: the exclusion is by **table**,
   not only the query column.
2. F2, the same four values with no exclusion, k=3: self-a#0 (4, the column finds itself),
   then the tie at 3 between self-a#1 and self-c#0 ("self-a#1" < "self-c#0"); self-b (2) is cut
   by k. Lists: red 4 columns, green 3, blue 3, yellow 2: 12 postings, 4 candidates.

### G. Ties decided by the key as a string, tables `tie-wide`, `tie-other`

tie-wide has 12 columns C0..C11; C2 = {alpha, beta}, C10 = {beta, alpha}, the others one
filler value each (z0, z1, ...). tie-other = {alpha, beta}. Q = {alpha, beta, gamma}; gamma is
in no table. All three columns have overlap 2.

As strings, "tie-other#0" < "tie-wide#10" < "tie-wide#2" (the character "1" comes before "2").

1. G1, k=2: tie-other#0, tie-wide#10. An implementation that compared table id and then the
   column index as a number would return tie-wide#2 here: this case catches it.
2. G2, k=3: tie-other#0, tie-wide#10, tie-wide#2. Lists: 2 (alpha, beta), 3+3 = 6 postings.

### H. Numbers are left as they are, tables `num-a`, `num-b`

num-a = {1990, 1991, 1992}; num-b = {1990, 1991.0, "1,992"}. The normalizer does not interpret
numbers (contract), so only 1990 matches. H1, column num-a#0, k=5: num-b (1). This documents a
limit of overlap (slide 57: same quantity, different strings) more than a bug.

## Checks

1. `uv run python data/toy/verify_expected.py`: recomputes every answer and every `stats` by
   brute force in Python, with its own copy of the normalization rules, independent of the
   Java code. Result: 18 queries, 0 mismatches.
2. `ToyCasesTest` (JUnit): the Java reader and normalizer give each query column exactly the
   set written by hand above, and every expected list obeys the contract (overlap > 0, at most
   k, ordering, exclusion).
3. Both were tried on a deliberately broken `expected.json` (plum removed from D1, A2 in the
   wrong order): both failed, as they should.
