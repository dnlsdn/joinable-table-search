# Demo script (about 3 minutes, Gioia)

The live demo of the presentation: MergeList on the full index, from the web page of
`jts serve`. Every number below was measured on `index/full` (550,130 tables, 2,299,351
columns) on Gioia's Mac, 9 Dec 2026, warm (after the first query); the first query after
starting the server is slower (JIT), so run the warm-up of "Before the talk".

## Before the talk (5 minutes before)

1. The laptop used in class has `target/jts.jar` built from `main` and `index/full` built from
   the archive (`jts index data/raw/tables.tar.gz index/full`, about 1 minute; see the
   "Commands" table of `CLAUDE.md`). No internet is needed.
2. Start the server and wait for "Open http://localhost:8080/" (about 5 s):
   `java -Xmx3g -jar target/jts.jar serve index/full`
   (Windows: same command; `--port 8081` if 8080 is taken).
3. Warm-up: open the four "backup links" below once each, then go back to the home page.
4. Browser zoom about 125%, so the room can read the tables.

## Script

| Time | What to do | What to say |
|---|---|---|
| 0:00 | Home page. Type `martello tower`, Find tables. | "The page looks a table up by its Wikipedia page. Under each table, its columns: clicking one makes it the query." |
| 0:20 | Click **"Country"**. | "The query is the set of 16 distinct values of this column. Its own table is excluded, otherwise it would find itself." |
| 0:35 | Point at the blue line. | "MergeList read 16 posting lists, 14,415 postings, met 7,529 candidate columns, and kept the top 10 out of 2.3 million columns: about 2 ms." |
| 0:55 | Scroll the results. | "Good joins: postal codes, NATO country codes, airline codes, ISO 3166-2. Overlap 14 of 16. The yellow column is the joining one; the bold cells are the shared values, shown first." |
| 1:20 | Home, type values `male\|female`, Search. | "A fast query: two short lists, 77 postings, 0.08 ms. But the result is an accidental join: blood test reference ranges. Sharing 'male' and 'female' says nothing about the topic." |
| 1:45 | Home, values `2001\|2002\|...\|2010` (backup link). | "Another accidental join: years. Overlap 10 of 10 with baseball championship series: perfect overlap, no relation. Overlap measures shared values, not meaning: this is what Fabio's E6-E7 measure." |
| 2:10 | Home, `lewisham deptford`, a table of election results, click **"Party"** (or the backup link). | "The slow query: values like Labour, Conservative, Turnout, Majority are in hundreds of thousands of election tables. MergeList reads every list completely: 793,545 postings, 359,277 candidates, about 9 ms, five times the Country query with the same number of values." |
| 2:40 | Point at the two blue lines (or say them). | "The cost grows with the total length of the posting lists read, not with the number of query values: this is the cost model Daniel measures in E4." |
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

## Measured numbers (warm, k = 10, four runs each)

| Query | Values | Lists read | Postings read | Candidates | Time (ms) | Top result |
|---|---|---|---|---|---|---|
| "Country", Martello tower | 16 | 16 | 14,415 | 7,529 | 1.6-2.3 | List of postal codes, overlap 14 |
| male \| female | 2 | 2 | 77 | 59 | 0.07-0.08 | Reference ranges for blood tests, overlap 2 |
| years 2001-2010 | 10 | 10 | 105,571 | 25,580 | 2.3-2.7 | National League Championship Series, overlap 10 |
| "Party", Lewisham Deptford | 8 | 8 | 793,545 | 359,277 | 8.9-9.4 | Leeds Central by-election 1999, overlap 8 |

## Rehearsal

To do on the laptop used in class, after it is chosen (issue for Daniel and Fabio). Write here
the date, the laptop, the times seen, and anything that did not work.

## If something goes wrong

- Port in use: `--port 8081` and change the links.
- "No index": the path is wrong; `index/full` must contain `tables/`.
- Very slow first query: it is the warm-up; run it again.
- Plan B: `jts query index/full --column 5a708eefc868a712fd72f342#0` in the terminal prints the
  same ranking and numbers.
