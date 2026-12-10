# Judging guidelines (E6-E7)

What we judge: a **pair** (query column Q of table T, candidate column X of table T') returned
by MergeList or by one of the E7 variants, against the **information need** written for Q in
`evaluation/queries.md`. The question is always the same (`docs/course.md` 6.3): *can I join my
table T with T' on Q = X and get useful new attributes for the rows of T?*

Look at the two tables (headers, a few rows, the page names), not at the overlap number: a high
overlap is not by itself a reason to say yes (`docs/course.md` 3.8).

## Useful (1)

Both must hold:

1. **Same entities**: the shared values denote the same real-world things in both columns
   (the same countries, clubs, people, parties, places), so that a row of T and the row of T'
   it joins with talk about the same entity.
2. **New attributes**: T' brings at least one attribute T does not already have (population,
   founding year, a player's club, a party's ideology, a result in another season).

Typical yes: a list of football clubs joined with another table of the same clubs (stadium,
city); the party column of an election joined with a table *about* those parties (one row per
party: leader, ideology), that is a lookup / key table for them.

## Not useful (0)

Any one of these:

1. **Accidental overlap**: the values coincide but mean different things: years of different
   events, ranks, vote counts, scores, small integers, codes, "yes"/"no", "male"/"female",
   rounds, positions in a list.
2. **Meaningless multiplication**: both columns repeat their values (two categorical columns,
   e.g. the party column of two unrelated elections): the join pairs every row with every row
   of the same value and produces combinations that describe nothing.
3. **Nothing new**: T' is a copy or a subset of T (same content, another version of the same
   table) and adds no attribute.
4. **Different entities with the same names**: e.g. a club and the city it is named after, two
   different people with the same name, a song and an album with the same title.

## Practical rules

1. Judge each pair alone; the rank and the other candidates do not matter.
2. Equal value, different spelling is fine (it is the same entity); judge what the join would
   link, not how clean the cells are.
3. If T' links the right entities but only through a few of the shared values, and most of the
   overlap is accidental, say 0: the join would mostly bring wrong rows.
4. When still unsure after looking at the preview, write 0 and a short note in the `note`
   column: the notes are read when computing the agreement.
5. A suggested judgment may be pre-filled by Claude; it counts only after a person confirms or
   changes it (and the slides say so).
