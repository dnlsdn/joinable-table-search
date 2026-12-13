# Demo script (about 3 minutes, Gioia)

The live demo of the presentation: MergeList on the full index, from the web page of
`jts serve`. Every number below was measured on `index/full` (550,271 tables, 2,297,528
columns, built after the normalizer change of #12) on 11 Dec 2026, warm (after the first
query), on Daniel's laptop (the one used in class) and on Gioia's Mac, with the same postings,
candidates and rankings on both; the first query after starting the server is slower (JIT), so
run the warm-up of "Before the talk".

## Before the talk (5 minutes before)

1. The laptop used in class has `target/jts.jar` built from `main` and `index/full` built from
   the archive (`jts index data/raw/tables.tar.gz index/full`, about 1-2 minutes; see the
   "Commands" table of `CLAUDE.md`). No internet is needed.
2. Start the server and wait for "Open http://localhost:8080/" (5-8 s):
   `java -Xmx3g -jar target/jts.jar serve index/full`
   (Windows: same command; `--port 8081` if 8080 is taken).
3. Warm-up: open the four "backup links" below once each, then go back to the home page (both search forms are also at the top of every page).
4. Browser zoom about 125%, so the room can read the tables.

## Script

| Time | What to do | What to say |
|---|---|---|
| 0:00 | Home page. Type `martello tower`, Find tables. | "The page looks a table up by its Wikipedia page. Under each table, its columns: clicking one makes it the query." |
| 0:20 | Click **"Country"**. | "The query is the set of 16 distinct values of this column. Its own table is excluded, otherwise it would find itself." |
| 0:35 | Point at the dark line (time and work, above the results). | "MergeList read 16 posting lists, 74,422 postings, met 39,682 candidate columns, and kept the top 10 out of 2.3 million columns: about 2 ms." |
| 0:55 | Scroll the results. | "Good joins: countries by external debt (overlap 15 of 16), national capitals, postal codes, NATO country codes, currencies, airline codes (14 of 16). The orange column is the joining one; the bold cells are the shared values, shown first." |
| 1:20 | In the values box at the top, type `male\|female`, Search. | "A fast query: two short lists, 80 postings, under 0.1 ms. But the result is an accidental join: blood test reference ranges. Sharing 'male' and 'female' says nothing about the topic." |
| 1:45 | Values box at the top, `2001\|2002\|...\|2010` (backup link). | "Another accidental join: years. Overlap 10 of 10 with baseball championship series: perfect overlap, no relation. Overlap measures shared values, not meaning: this is what Fabio's E6-E7 measure." |
| 2:10 | Page box at the top, `lewisham deptford`, a table of election results, click **"Party"** (or the backup link). | "The slow query: values like Labour, Conservative, Turnout, Majority are in hundreds of thousands of election tables. MergeList reads every list completely: 793,545 postings, 359,277 candidates, about 9.5 ms, between four and five times the Country query with half as many values." |
| 2:40 | Point at the dark line, and recall the Country one (or say them). | "The cost grows with the total length of the posting lists read, not with the number of query values: this is the cost model Daniel measures in E4." |
| 3:00 | End. | |

## Backup links (if typing fails, or for the warm-up)

- Country of Martello tower:
  http://localhost:8080/query?column=5a708eefc868a712fd72f342%230&k=10
- male | female:
  http://localhost:8080/query?values=male%7Cfemale&k=10
- years 2001-2010:
  http://localhost:8080/query?values=2001%7C2002%7C2003%7C2004%7C2005%7C2006%7C2007%7C2008%7C2009%7C2010&k=10
- Party of Lewisham Deptford (one of the page's ten tables):
  http://localhost:8080/query?column=5a708befc868a712fd72bffd%231&k=10

The table ids are those of the archive, so the links work on any laptop whose `index/full` was
built from the same archive.

## Online demo (same page, no local server needed)

The same page runs online on Daniel's Azure machine (`deploy/README.md`, #15), on an index built
from the same archive: https://joinable-table-search.denmarkeast.cloudapp.azure.com/

The four backup links, online (checked on 12 Dec 2026: all answer, page in 0.3-0.5 s):

- Country of Martello tower:
  https://joinable-table-search.denmarkeast.cloudapp.azure.com/query?column=5a708eefc868a712fd72f342%230&k=10
- male | female:
  https://joinable-table-search.denmarkeast.cloudapp.azure.com/query?values=male%7Cfemale&k=10
- years 2001-2010:
  https://joinable-table-search.denmarkeast.cloudapp.azure.com/query?values=2001%7C2002%7C2003%7C2004%7C2005%7C2006%7C2007%7C2008%7C2009%7C2010&k=10
- Party of Lewisham Deptford:
  https://joinable-table-search.denmarkeast.cloudapp.azure.com/query?column=5a708befc868a712fd72bffd%231&k=10

If the room's network fails, use the local server of "Before the talk" and the links above.
If the online page is shown, say that the times in the script were measured on our laptops:
online, on a small cloud machine, they are higher (Country 3.5-5.5 ms instead of 2-3.3 ms,
Party 13-18 ms instead of 8.8-10 ms; Daniel's measurements in #15).

## Measured numbers (warm, k = 10)

| Query | Values | Lists read | Postings read | Candidates | Time (ms) | Top result |
|---|---|---|---|---|---|---|
| "Country", Martello tower | 16 | 16 | 74,422 | 39,682 | 1.95-3.3 | List of countries by external debt, overlap 15 |
| male \| female | 2 | 2 | 80 | 62 | 0.07-0.20 | Reference ranges for blood tests, overlap 2 |
| years 2001-2010 | 10 | 10 | 106,843 | 25,993 | 2.3-3.1 | National League Championship Series, overlap 10 |
| "Party", Lewisham Deptford | 8 | 8 | 793,545 | 359,277 | 8.8-10.0 | Leeds Central by-election 1999, overlap 8 |

Times: the range over Daniel's five runs and Gioia's five, after one warm-up run each (the
first run after the warm-up is often the slowest). The postings, candidates and top 10 are the
same on both laptops. Before #12 the Country query read only 14,415 postings: its values were
"23x15px spain" ..., which joined only other flag columns; now they are plain country names and
join every list of countries.

## Rehearsal

Laptop used in class: Daniel's (MacBook Air, 8 GB RAM, `-Xmx3g`), chosen in #7.

- 11 Dec 2026, 10:20, Daniel's laptop: steps 1-3 of "Before the talk" with `target/jts.jar`
  built from `main` (c82df8d) and `index/full` rebuilt after #12. Index opened in 8.0 s; the
  four backup links work, times in the table above; nothing failed.
- 11 Dec 2026, 10:30, Gioia's Mac (8 GB RAM, `-Xmx3g`): `index/full` rebuilt (66.8 s,
  691 MB), server opened the index in 4.9 s; same four queries, same numbers and rankings.

The ranking shown by the page is the one checked by `DemoServerTest` on the hand-made cases;
the overlaps on the full index are those Daniel's E3 recomputes from the raw archive.

## If something goes wrong

- Port in use: `--port 8081` and change the links.
- "No index": the path is wrong; `index/full` must contain `tables/`.
- Very slow first query: it is the warm-up; run it again.
- Plan B: `jts query index/full --column 5a708eefc868a712fd72f342#0` in the terminal prints the
  same ranking and numbers.
