# What the course expects

The project is graded at the oral exam of Ingegneria dei Dati (prof. Paolo Merialdo, Roma Tre).
This file summarises, in our own words, what the course teaches and asks that matters for this
homework. **The slides themselves are not in the repository** (they belong to the professor):
local copies go in `course/`, which is ignored by git.

Use it to keep the work aligned with the course: use the course's terms and methods, and when a
choice departs from them, write why in the log of `STATE.md`.

## 1. The assignment (slides "Homework 5", explanation in class on 4 Dec 2026)

1. Implement the **MergeList** algorithm for **joinable table search**, with **Apache Lucene**
   ("the one you used in the previous homework: build on the skills you already have").
2. Test its **correctness** on a small set of tables **built by us on purpose**.
3. Test its **effectiveness** and **efficiency** on the `tables` dataset of the Mentor project
   (https://gitlab.com/Rm3UofA/Mentor/Datasets): Wikipedia tables extracted from a DBpedia dump,
   cleaned and stored by Lorenzo Ariemma and the professor for a master thesis. "They have a
   somewhat peculiar format, but reality is made of peculiar formats": understanding it is part
   of the work.
4. A presentation of about **20 minutes**:
   1. the **characteristics of the dataset** (section 4 below), with suitable charts;
   2. the **technical and methodological challenges** we faced;
   3. the **experimental evaluation**, with a clear and precise description of the **goal and
      the metrics of each experiment**. In class he said this is the long part, **10-15
      minutes**, and that he is **not interested in seeing the algorithm** (we all know it),
      unless we did something different: he wants to see **how we verified that it is correct
      and that it is effective**;
   4. a **live demo** of the system.
5. Deadline: **Sunday 13 Dec 2026, 18:00**, form https://forms.office.com/e/EbqbR7dvK4;
   presentations in class on Monday 14 Dec. Our own deadline is earlier: everything, slides
   included, is finished on **Friday 11 Dec** (timeline in `PLAN.md`).
6. **The system will be reused in the final project** of the course: it is how we will find
   tables to integrate with other data. So it must be clean, documented and easy to run again.

## 2. Verifying correctness: the professor's main point

He insisted on this more than on anything else: "if you have it written by Claude, that is
perfectly fine, but it is fundamental that you know **how to verify that what was generated is
correct**: you must find solutions to verify it." First on a small dataset we build ourselves,
then everything must also work on the big one.

So a test that only checks "it runs and returns something" is worth nothing. Correctness is
shown by comparing the output with an answer obtained **independently** (computed by hand, or by
a different and obviously correct method), on cases chosen to be difficult (ties, values not in
the index, empty cells, duplicates, k larger than the number of candidates).

## 3. Joinable table search and MergeList (slides id-04-source-discovery, 7-27)

1. **Why**: given a table, enrich it with more attributes (join search) or more rows (union
   search). Join search: given a **query column** Q of my table, find columns X of other tables
   that I can join with Q (slides 7-11).
2. **Measuring joinability** (12-14): Jaccard |Q ∩ X| / |Q ∪ X| penalises large X even when it
   contains the whole query; the **overlap** |Q ∩ X| does not depend on the size of X, and is the
   measure used here (columns are treated as **sets** of distinct values).
3. **Top-k overlap set similarity search** (15-17): given a query set Q and a collection of sets
   Ω, find at most k sets ω such that every X in ω has |Q ∩ X| > 0, and the smallest overlap in
   ω is greater than or equal to the overlap of every set left out.
4. **MergeList** (19-23):
   1. offline, build an **inverted index**: for each value (token), the **posting list** of the
      sets that contain it;
   2. at query time, a hash map `set2count`; for every query value found in the dictionary,
      read its **whole** posting list and increment the count of each set in it;
   3. sort the candidates by count and return the k with the highest counts.
5. **Cost** (24): the time to read the posting lists of the query values present in the
   dictionary U, a function L of the length (the frequency f of each value): the sum over x in
   Q ∩ U of L(f_x). MergeList always reads every list entirely, so queries containing frequent
   values are expensive. Experiment E4 in `PLAN.md` checks this model on real data.
6. **Ties** (23): in the slide example the top-2 lists four sets (two with count 3 and two with
   count 2). The formal definition allows any choice among tied sets; **we return exactly k
   results with a deterministic tie-break** (column key ascending, see `docs/contracts.md`), so
   that two correct implementations give identical output and can be compared exactly. Say this
   at the presentation if asked.
7. **What comes after** (27-56): ProbeSet / JOSIE read only a **prefix** of the posting lists
   (prefix filter) and skip candidates with a position-based upper bound. Not required: it is a
   possible extension only if everything else is done (and then it is "something different"
   that deserves a slide).
8. **Overlap is not the whole story** (57): high overlap without a meaningful join (sex
   categories, small integer codes, years, ratings overlap by chance) and meaningful joins with
   no overlap (codes against names, "00123" against "123"). This is exactly what the
   effectiveness evaluation must look at: when are the top results of MergeList **useful**
   joins, and when are they accidental?
9. **Two-stage pipeline** (67): an index generates candidate tables, a more expensive method
   (an LLM, as in DesJoin, 58-66) verifies them: the same pattern as blocking and matching in
   record linkage. Useful as a "limits and future work" remark.

## 4. Statistics on the dataset (slide 4 of the homework, and in class)

Required at least: number of tables; mean number of rows; mean number of columns; mean number of
null values per table; distribution of the number of rows (how many tables have 1, 2, 3, ...
rows); distribution of the number of columns; distribution of the number of distinct values per
column; plus anything else useful. In class: some columns repeat the same value ("Italia,
Italia, Italia"), others have many distinct values. Statistics serve twice: to **describe** the
dataset, and to **explain the results** of the experiments (for example, frequent values make
long posting lists, and long posting lists make slow queries). Present them with **suitable
charts** (log scales for long-tailed distributions).

## 5. What the professor values in experiments (from the previous homeworks)

1. **The experimental evaluation comes first**: at the exam he starts from the delivered
   material and asks above all about the experiments, and before that whether we understood
   the problem.
2. **Statistical robustness**: no single runs; repeat timings and report the spread (median,
   95th percentile, confidence intervals); fixed seeds for every random choice, and repeat with
   different seeds when a result depends on the sample.
3. **Metric code tested on hand-computed examples**, and **trivial baselines** as a floor.
4. **Reproducibility**: one command per experiment, fixed seeds, data construction documented.
5. **Critical spirit**: state the limits of our own evaluation openly; it is appreciated.
6. For each experiment the slides state: **goal, dataset, metric, result, what it means**.
7. Explain **how every test dataset was built** (the hand-made tables, the query samples, the
   judged queries), and put the authors' **email addresses** in the delivered material.

## 6. Evaluation vocabulary we reuse (slides id-02, 173-189)

1. A benchmark has three elements: a collection, a suite of queries, relevance judgments.
2. Judging everything is impossible at scale: **pooling** (judge the union of the top results of
   the variants compared).
3. Relevance is judged against the **information need** ("can I join my table with this one
   to get useful new attributes?"), not against the raw overlap.
4. Ranked, binary judgments: P@k, MRR, MAP; graded: nDCG. Agreement between judges: Cohen's
   kappa on a doubly judged subset.

## 7. Presentations (experience of homeworks 1, 2 and 4)

1. Sober slides: a label and one line, figures and tables carry the content; no "AI style"
   decks; names only on the cover, in alphabetical order by surname.
2. No code on the slides.
3. Each speaker presents their own part; no transition sentences between speakers.
4. The discussion in class is not graded; the exam is (the material delivered 10 days before).

## 8. Relation to our previous homeworks

This project is **independent**: its own repository, build, data and documentation; nothing is
imported from other projects. It takes inspiration from homework 3 (Lucene from Java, timing
the indexing, documenting how the test data was built) and homework 4 (test strategy, pooled
judgments, team workflow), and it may say so in the presentation.
