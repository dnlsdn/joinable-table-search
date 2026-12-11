# Effectiveness queries (F3, for E6-E7)

25 query columns from the full archive, stratified, each with a one-sentence information need.
Judging guidelines: `evaluation/guidelines.md`. Machine-readable: `evaluation/queries.csv` (the
queries), `evaluation/queries-draw.csv` (every column tried, with the reason it was skipped),
`evaluation/needs.csv` (the needs, written by hand after looking at each column).

## How they were chosen (reproducible)

```powershell
uv run python evaluation/select_queries.py data/work/stats index/full evaluation   # ~6 min
uv run python evaluation/verify_queries.py data/work/stats evaluation             # 0 mismatches
uv run python evaluation/test_select_queries.py                                   # 33 checks
```

Inputs: `columns.csv` and `tables.csv` of `jts stats` on the archive (F1), and `index/full`
(G1). Steps:

1. **Strata**, from the statistics of each column (non-null = data cells minus null cells,
   ratio = distinct values / non-null cells, numeric share as in `docs/contracts.md` 5):

   | Stratum | Rule (all need >= 5 distinct values) | Columns in the archive | Queries |
   |---|---|---|---|
   | entity | key column of its table (T2K heuristic of the dump), numeric share <= 0.2, ratio >= 0.9 (almost every value different) | 317,905 | 10 |
   | categorical | not the key column, numeric share <= 0.2, ratio <= 0.5 (each value twice on average) | 126,213 | 8 |
   | numeric | numeric share >= 0.8 (years, ranks, votes, scores) | 233,230 | 7 |

   Columns in none of them (fewer than 5 values, mixed text and numbers, text columns between
   the two ratios) are not drawn: 1,641,836 of 2,319,184 (statistics after issue #12, icon size markers stripped).
2. **Order**: each stratum sorted by column key, then shuffled with `random.Random(42)` (one
   generator, strata in the order entity, categorical, numeric).
3. **Walk**: each stratum in that order; a column is skipped if its Wikipedia page already gave a
   query (25 different pages), or if MergeList (`jts query index/full --column <key> --k 10`,
   own table excluded) returns **fewer than 10 results**; otherwise it is accepted, until the
   quota is reached. The 10-results filter was chosen by Fabio so that every query has a full
   top-10 to judge and P@10 is always defined.

Result: 26 columns tried, 25 accepted, 1 skipped for fewer than 10 results (a numeric column of
asteroid designations, `List_of_minor_planets`: 1 result); every entity and categorical column
tried had 10 results. No column was skipped for its page.

**Redrawn on 11 Dec after issue #12** (normalizer strips icon size markers). The procedure,
seed and filter are unchanged, but the strata changed by a few hundred columns (entity 317,759
-> 317,905, categorical 126,363 -> 126,213, numeric 232,448 -> 233,230), so the shuffle of each
stratum is a different permutation and 24 of the 25 queries changed (only Q16, Batman Returns,
stayed). The first draw (10 Dec, before #12) had skipped 7 of its first 17 entity columns; this
one skipped none: across both draws 8 of 58 columns tried (14%) had fewer than 10 joinable
columns, so the 41% of the first draw was a small-sample effect.

## The queries

| Id | Stratum | Page | Header | Distinct | Information need |
|---|---|---|---|---|---|
| Q01 | entity | 2009–10 Texas Longhorns men's basketball team | Opponent | 34 | Add attributes of these college basketball opponents (conference, record in the same season) to the 2009-10 Texas Longhorns schedule. |
| Q02 | entity | List of songs recorded by f(x) | Album / EP / Single | 10 | Add attributes of these f(x) albums, EPs and soundtracks (release date, label, chart positions) to the list of songs recorded by f(x). |
| Q03 | entity | List of Castilian consorts | Name | 7 | Add information about these queens consort (husband, dates, house) to the list of Castilian consorts. |
| Q04 | entity | Wychavon District Council election, 2011 | Candidate | 11 | Add information about these candidates (party, other Wychavon elections they contested) to this 2011 Wychavon District Council result. |
| Q05 | entity | Jimi Manuwa | Event | 18 | Add attributes of these MMA events (date, venue, other fights on the card) to Jimi Manuwa's fight record. |
| Q06 | entity | F-1 Tag Team Championship | Team | 6 | Add information about these tag teams and wrestlers (reign dates, other titles they held) to the F-1 Tag Team Championship history. |
| Q07 | entity | List of members of the Løgting, 2002–04 | Name | 32 | Add information about these Faroese politicians (party, other terms in the Løgting) to the list of members 2002-04. |
| Q08 | entity | 2008–09 Montenegrin First League |  | 13 | Add attributes of these Montenegrin football clubs (city, stadium, results in other seasons) to the 2008-09 First League results grid. |
| Q09 | entity | Swimming at the 2014 Commonwealth Games – Women's 50 metre freestyle | Name | 8 | Add information about these swimmers (nation, results in other events) to the women's 50 m freestyle at the 2014 Commonwealth Games. |
| Q10 | entity | Birmingham Yardley (UK Parliament constituency) | Candidate | 7 | Add information about these candidates (party, other elections they contested) to this Birmingham Yardley election result. |
| Q11 | categorical | 2013 International Rugby Union matches | Tournament/Trophy | 17 | Add attributes of these rugby competitions (teams, organiser, other matches of the same competition) to the 2013 international rugby union matches. |
| Q12 | categorical | 2013–14 Portland Pilots men's basketball team | Site City, State | 17 | Add attributes of these basketball venues (city, capacity, home team) to the 2013-14 Portland Pilots schedule. |
| Q13 | categorical | Stargate SG-1 (season 8) | Directed by | 6 | Add information about these directors (other Stargate SG-1 episodes they directed) to the season 8 episode list. |
| Q14 | categorical | Historic Sites and Monuments in Antarctica | Image | 40 | Add information about the monuments these images show (name, location, designation) to the table of Historic Sites and Monuments in Antarctica. |
| Q15 | categorical | Karl Bermingham | League | 7 | Add attributes of these football leagues (country, level, clubs) to Karl Bermingham's career statistics. |
| Q16 | categorical | Batman Returns | Awarding Body | 7 | Add attributes of these award organisations (who gives them, since when, categories) to the awards table of Batman Returns. |
| Q17 | categorical | Zé Roberto | League / Division | 5 | Add attributes of these football leagues (country, level, clubs) to Ze Roberto's career statistics. |
| Q18 | categorical | List of awards and nominations received by Usher | Award | 7 | Add information about these American Music Awards categories (winners and nominees in other years) to Usher's awards and nominations. |
| Q19 | numeric | Bethnal Green (UK Parliament constituency) | Votes | 8 | Add information about the same contest (candidates, parties) to these vote counts of the Bethnal Green constituency. |
| Q20 | numeric | 1968 Golden Helmet (Poland) | BYD | 9 | Add information about the same speedway riders and meeting (rider, club, other rounds) to these points scored at Bydgoszcz in the 1968 Golden Helmet. |
| Q21 | numeric | Adrien Théaux | Season | 6 | Add information about the same ski races (location, discipline, World Cup standings) to the seasons of Adrien Theaux's podiums. |
| Q22 | numeric | Yoshikazu Nonomura | Cup / Apps / Emperor's Cup | 5 | Add information about the same seasons of the player (club, league, other competitions) to Yoshikazu Nonomura's Emperor's Cup appearances. |
| Q23 | numeric | Boston Borough Council elections | Votes | 6 | Add information about the same contest (candidates, parties) to these vote counts of a Boston Borough Council election. |
| Q24 | numeric | Football records in Romania | Cup | 7 | Add information about the same Romanian clubs (city, league titles, stadium) to these numbers of Romanian Cup wins. |
| Q25 | numeric | Wakefield Metropolitan District Council election, 2011 | Votes | 7 | Add information about the same contest (candidates, parties) to these vote counts of the 2011 Wakefield council election. |

## What the draw already shows (before judging)

1. **Elections are frequent**, as in the dataset statistics (F2: election tables, headers party,
   candidate, votes): 5 of the 25 queries come from election results (Q04, Q10, Q19, Q23, Q25;
   9 of 25 in the first draw). This is what a uniform draw from this archive gives; we keep it.
2. **Footer rows enter the sets**: the "Candidate" columns of election tables contain
   "majority", "turnout", "labour gain from conservative" (rows under the candidates, Q04, Q10);
   the vote columns Q19, Q23, Q25 contain "swing". Expect accidental overlaps from them.
3. **Small integers join anything**: Q20 (points 0-12), Q22 (appearances 0-8) and Q24 (cup wins
   1-22) have their top results in `ASCII`, `Hebrew_numerals`, `Chemical_element`; the small vote
   counts of Q23 join lake areas in acres; Q21's years 2011-2016 join baseball series: course.md
   3.8 exactly.
4. **Same page, other tables**: Q02, Q08, Q09, Q10, Q11, Q13 have top results from other tables
   of the same Wikipedia page (only the query's own table is excluded): often true joins.
5. **Homonyms and junk values**: Q03 (Castilian consorts) gets the Leonese consorts first
   (overlap 7, the same queens) but then `List_of_mountains_of_Alberta` (the value "alberta");
   Q06 and Q14 reach 10 results only through one shared value ("abandoned", "upload photo").

## Limits we state

- The strata come from simple rules, not from reading the columns: "categorical" contains a
  column of image file names (Q14, "Image") and "entity" an "Album / EP / Single" column (Q02)
  and an opponents column with tournament names glued to the team (Q01). We keep the rule's
  output rather than choosing by hand.
- The 10-results filter removes the columns with rare values (8 of 58 columns tried in two draws):
  our P@k describes queries that do have joinable columns, not every column of the archive.
- 25 queries, 3 strata: per-stratum numbers rest on 7-10 queries each; we report them with that
  caveat and use the paired test of E7 for the comparison of variants.
- The key column is the T2K heuristic of the dump; since issue #12 it is renumbered after
  dropped duplicate columns (before, 908 tables pointed past their last column).
- Some values carry markup of the dump: sort keys glued to the name (Q08 "kom !kom", Q09
  "halsall, francescafrancesca halsall"); they still join tables of the same source.
