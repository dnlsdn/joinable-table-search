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
   | entity | key column of its table (T2K heuristic of the dump), numeric share <= 0.2, ratio >= 0.9 (almost every value different) | 317,759 | 10 |
   | categorical | not the key column, numeric share <= 0.2, ratio <= 0.5 (each value twice on average) | 126,363 | 8 |
   | numeric | numeric share >= 0.8 (years, ranks, votes, scores) | 232,448 | 7 |

   Columns in none of them (fewer than 5 values, mixed text and numbers, text columns between
   the two ratios) are not drawn: 1,642,614 of 2,319,184.
2. **Order**: each stratum sorted by column key, then shuffled with `random.Random(42)` (one
   generator, strata in the order entity, categorical, numeric).
3. **Walk**: each stratum in that order; a column is skipped if its Wikipedia page already gave a
   query (25 different pages), or if MergeList (`jts query index/full --column <key> --k 10`,
   own table excluded) returns **fewer than 10 results**; otherwise it is accepted, until the
   quota is reached. The 10-results filter was chosen by Fabio so that every query has a full
   top-10 to judge and P@10 is always defined.

Result: 32 columns tried, 25 accepted, 7 skipped, all in the entity stratum and all for fewer
than 10 results (a cricket team of 1900: 3; the albums of a rap group: 2; regional dishes: 6;
the programmes of a TV channel: 4; hockey players: 3; two columns without header: 0 and 0): **7 of the first 17 entity columns (41%) cannot be joined with 10
other columns at all**; every categorical and numeric column tried had 10 results. No column was
skipped for its page.

## The queries

| Id | Stratum | Page | Header | Distinct | Information need |
|---|---|---|---|---|---|
| Q01 | entity | Devon County Council elections | Party | 6 | Add attributes of these political parties (ideology, leader, national results) to the Devon County Council election results. |
| Q02 | entity | Bristol North East (UK Parliament constituency) | Member | 6 | Add information about these MPs (party, years in office, other seats they held) to the list of members for Bristol North East. |
| Q03 | entity | List of filename extensions (S–Z) | Description | 359 | Add attributes of these file formats (the program that uses them, other extensions of the same format) to the list of filename extensions S-Z. |
| Q04 | entity | Essex East (electoral district) | Candidate | 5 | Add information about these candidates (party, other elections they contested, career) to this Essex East election result. |
| Q05 | entity | Results of the New South Wales state election, 1950 (A-K) | Candidate | 6 | Add information about these candidates (party, other elections they contested) to this New South Wales 1950 election result. |
| Q06 | entity | Labpur (Vidhan Sabha constituency) | Candidate | 5 | Add information about these candidates (party, other elections they contested) to this Labpur (West Bengal) election result. |
| Q07 | entity | Suicide legislation | Country/region | 42 | Add attributes of these countries (population, other laws, statistics) to the table of suicide legislation by country. |
| Q08 | entity | List of United Kingdom county name etymologies | County name | 6 | Add attributes of these Northern Ireland counties (population, area, towns, codes) to the table of county name etymologies. |
| Q09 | entity | Colchester Borough Council election, 2003 | Candidate | 6 | Add information about these candidates (results in other Colchester elections, party) to this 2003 Colchester ward result. |
| Q10 | entity | 1957 Texas A&M Aggies football team | Opponent | 11 | Add attributes of these college football teams (conference, results in other seasons) to the 1957 Texas A&M schedule. |
| Q11 | categorical | William Naranjo | Tournament | 6 | Add attributes of these athletics competitions (host city, year, other athletes' results) to William Naranjo's competition record. |
| Q12 | categorical | Louisiana Tech Lady Techsters basketball | Head coach | 7 | Add information about these basketball coaches (career, other teams coached, records) to the season table of Louisiana Tech. |
| Q13 | categorical | 2008 West Virginia Mountaineers football team | TV | 5 | Add information about these TV networks (owner, type of channel) to the 2008 West Virginia football schedule. |
| Q14 | categorical | 2013–14 Reading F.C. season | Position | 9 | Add a description of these playing positions (full name, role on the pitch) to the 2013-14 Reading squad table. |
| Q15 | categorical | John Robinson (American football coach) | Team | 5 | Add attributes of these college teams (USC, UNLV: conference, other coaches, records) to John Robinson's coaching record. |
| Q16 | categorical | Batman Returns | Awarding Body | 7 | Add attributes of these award organisations (who gives them, since when, categories) to the awards table of Batman Returns. |
| Q17 | categorical | Tennis performance timeline comparison (women) | 2009 | 13 | Add information that explains these Grand Slam results of 2009 (meaning of the round codes, the same players' results) to the women's timeline. |
| Q18 | categorical | Cyndi Lauper discography | Album | 21 | Add attributes of these albums (release year, label, chart positions, sales) to Cyndi Lauper's discography table. |
| Q19 | numeric | Electoral results for the district of Heysen | Votes | 6 | Add information about the same contest (candidates, parties, statewide results) to these vote counts of the Heysen district. |
| Q20 | numeric | Summer Olympic Games | Competitors / Total | 32 | Add attributes of the same Olympic Games (host city, nations, events) to the table of competitors per Games. |
| Q21 | numeric | Wigan Metropolitan Borough Council election, 1996 | Votes | 6 | Add information about the same contest (candidates, parties) to these vote counts of the 1996 Wigan council election. |
| Q22 | numeric | Julieta Venegas discography | Peak chart positions / US Latin | 6 | Add information about the same singles (title, year, other charts) to Julieta Venegas's US Latin chart positions. |
| Q23 | numeric | 2006–07 Coventry City F.C. season | Championship | 9 | Add information about the same league season or players (Coventry City 2006-07) to these Championship positions. |
| Q24 | numeric | 2012 Trophée Éric Bompard | FS | 8 | Add information about the same skaters (nationality, other results) to their free-skating placements at the 2012 Trophée Éric Bompard. |
| Q25 | numeric | Barnsley (UK Parliament constituency) | Votes | 5 | Add information about the same contest (candidates, parties) to these vote counts of the Barnsley constituency. |

## What the draw already shows (before judging)

1. **Elections dominate**, as in the dataset statistics (F2: election tables, headers party,
   candidate, votes): 9 of the 25 queries come from election results (Q01, Q02, Q04-Q06, Q09,
   Q19, Q21, Q25). This is what a uniform draw from this archive gives; we keep it and say so.
2. **Footer rows enter the sets**: the "Candidate" and "Party" columns of election tables contain
   "majority", "turnout", "swing", "labour hold" (rows under the candidates). Q01's top-5 have
   overlap 6 out of 6, of which 3 are such words; the vote columns Q19, Q21, Q25 share "swing".
   Expect accidental overlaps from them.
3. **Small integers join anything**: Q23 (positions 1-11) and Q24 (placements 1-8) have their top
   results in `ASCII`, `Chemical_element`, `Cheers` (episodes per season): course.md 3.8 exactly.
4. **Image-size prefixes**: Q07's countries are "23x15px afghanistan" ... (issue #6); they join
   other flag tables (overlap 42) but not flag-less country lists.

## Limits we state

- The strata come from simple rules, not from reading the columns: "entity" contains a "Party"
  column (Q01) and a "Description" column (Q03), whose values are entities in the wide sense
  (parties, file formats). We keep the rule's output rather than choosing by hand.
- The 10-results filter removes the columns with rare values (41% of the entity columns tried):
  our P@k describes queries that do have joinable columns, not every column of the archive.
- 25 queries, 3 strata: per-stratum numbers rest on 7-10 queries each; we report them with that
  caveat and use the paired test of E7 for the comparison of variants.
- `key_column` of 908 tables points past their last column, probably because the reader drops
  duplicate columns without renumbering the key (issue for Daniel); those tables cannot give an
  entity query, and in other tables the key may point to the wrong column.
