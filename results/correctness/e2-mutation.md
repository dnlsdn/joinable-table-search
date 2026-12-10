# E2 - mutation check: can the comparison see bugs?

Command: `./mvnw -q test -Dtest=MutationCheckTest -Djts.report=results/correctness`  
Run: 2026-12-10 21:39, Mac OS X aarch64, 8 cores, 8 GB RAM, JVM heap max 2.0 GB, Java 21.0.10  
Duration: 40 s (whole command)

**Goal.** show that E2's "all identical" is meaningful: the same comparison (same 2,000 queries, k in {1, 5, 10, 50}, 8,000 comparisons per searcher, reference = brute force) is run on copies of MergeList, each with one deliberate bug. The faithful copy must pass, every broken copy must fail.

**Copies.** `src/test/java/.../verify/MergeListMutant.java`: a copy of `MergeListSearcher` (commit 1d01fed) with one switch per bug; test code only, never in the jar.

| Copy | Outcome | Comparisons with a wrong list | With wrong counters | Queries caught (of 2,000) | First wrong list |
|---|---|---|---|---|---|
| faithful copy (control) | passes (as it must) | 0 | 0 | 0 | - |
| stops each posting list one posting early | **caught** | 2,228 | 6,280 | 1,570 | 5a70cb3bc868a712fd788758#2, k = 10: expected rank 8: 5a70eb5bc868a712fd7b6bfa#0 overlap 1 (8 results); got rank 8: nothing (7 results) |
| ignores the tie-break by column key | **caught** | 3,770 | 0 | 1,225 | 5a70d8ccc868a712fd79c24f#3, k = 50: expected rank 18: 5a709827c868a712fd73fa5b#10 overlap 8 (50 results); got rank 18: 5a709bd3c868a712fd7458fa#2 overlap 8 (50 results) |
| forgets excludeTableId | **caught** | 3,878 | 4,436 | 1,109 | 5a70cb3bc868a712fd788758#2, k = 10: expected rank 6: 5a70cf97c868a712fd78fe00#2 overlap 1 (8 results); got rank 6: 5a70cb3bc868a712fd788758#2 overlap 1 (10 results) |
| counts one query value twice | **caught** | 2,814 | 0 | 779 | 5a70cb3bc868a712fd788758#2, k = 1: expected rank 1: 5a70a89ec868a712fd758fae#1 overlap 1 (1 results); got rank 1: 5a70a89ec868a712fd758fae#1 overlap 2 (1 results) |
| does not reset set2count between queries | **caught** | 7,998 | 7,996 | 2,000 | 5a70cb3bc868a712fd788758#2, k = 5: expected rank 1: 5a70a89ec868a712fd758fae#1 overlap 1 (5 results); got rank 1: 5a70a89ec868a712fd758fae#1 overlap 2 (5 results) |
| top-k threshold off by one | **caught** | 130 | 0 | 123 | 5a70e08dc868a712fd7a614e#1, k = 5: expected rank 5: 5a70b759c868a712fd76dc07#0 overlap 2 (5 results); got rank 5: nothing (4 results) |

Reading: the bugs that change the answer often (stopping a list early, counting a value twice, forgetting the exclusion) are caught on many queries; the subtle ones only on the queries that reach them (a tie at the k-th place, a k-th count shared with a lower group), which is why E2 mixes four values of k and synthetic queries built to produce ties.
