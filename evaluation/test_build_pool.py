"""Checks of build_pool.py on inputs built here, with answers worked out by hand.

Run: uv run python evaluation/test_build_pool.py   (prints "all N checks passed")
"""

from __future__ import annotations

import sys
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import build_pool as bp  # noqa: E402

CHECKS = 0


def check(cond: bool, what: str) -> None:
    global CHECKS
    CHECKS += 1
    if not cond:
        raise AssertionError(what)


OUTPUT = (
    "# query: column t0#1, header \"Club\", page \"P0\" (its table is excluded)\n"
    "# values: 4 distinct normalized: a | b | c | d\n"
    "# index: index\\full, 9 columns, opened in 1.0 s\n"
    "# search: 1.00 ms, k=100, 5 results\n"
    "# stats: queryValues=4 listsRead=4 postingsRead=20 candidates=9\n"
    "rank\toverlap\tsize\tcolumn\theader\tpage\n"
    "1\t4\t100\ta#0\tTeam\tPage A\n"
    "2\t3\t3\tb#0\tYear\tPage B\n"
    "3\t3\t10\tc#0\tClub, name\tPage C\n"
    "4\t2\t2\td#0\tX\tPage D\n"
    "5\t2\t2\te#0\tY\tPage E\n"
)
# distinct_values, numeric_share, as in jts stats columns.csv
INFO = {"a#0": (100, 0.0), "b#0": (3, 0.9), "c#0": (10, 0.5), "d#0": (2, 0.0), "e#0": (3, 0.51)}


def keys(cands) -> list[str]:
    return [c.key for c in cands]


def test_parse_output() -> None:
    q_size, cands = bp.parse_output(OUTPUT)
    check(q_size == 4, f"|Q| {q_size}")
    check(len(cands) == 5, "5 rows")
    check(cands[2] == bp.Cand(3, 3, 10, "c#0", "Club, name", "Page C"), f"row 3 {cands[2]}")
    try:
        bp.parse_output("rank\toverlap\tsize\tcolumn\theader\tpage\n")
        check(False, "missing '# values' line must fail")
    except ValueError:
        check(True, "")


def test_rankings() -> None:
    q_size, cands = bp.parse_output(OUTPUT)
    # Jaccard by hand: a 4/100, b 3/4, c 3/11, d 2/4, e 2/4
    check(abs(bp.jaccard(4, 3, 10) - 3 / 11) < 1e-12, "jaccard c")
    check(abs(bp.jaccard(4, 4, 100) - 0.04) < 1e-12, "jaccard a")
    check(keys(bp.rank_plain(cands, 3)) == ["a#0", "b#0", "c#0"], "plain top 3")
    # b numeric 0.9 dropped, c 0.5 kept (bound included), d 2 distinct dropped, e 0.51 dropped
    check(keys(bp.rank_filter(cands, INFO, 3)) == ["a#0", "c#0"], "filter top 3")
    # b 0.75 first, then d and e tie at 0.5: d first (better MergeList rank)
    check(keys(bp.rank_jaccard(cands, q_size, 3)) == ["b#0", "d#0", "e#0"], "jaccard top 3")
    check(keys(bp.rank_jaccard(list(reversed(cands)), q_size, 3)) == ["b#0", "d#0", "e#0"],
          "jaccard ties do not depend on the input order")

    pool = bp.pool_for_query("Q01", {"plain": bp.rank_plain(cands, 3),
                                     "filter": bp.rank_filter(cands, INFO, 3),
                                     "jaccard": bp.rank_jaccard(cands, q_size, 3)})
    check([p.cand.key for p in pool] == ["a#0", "b#0", "c#0", "d#0", "e#0"], "pool = union")
    ranks = {p.cand.key: p.ranks for p in pool}
    check(ranks == {"a#0": {"plain": 1, "filter": 1}, "b#0": {"plain": 2, "jaccard": 1},
                    "c#0": {"plain": 3, "filter": 2}, "d#0": {"jaccard": 2},
                    "e#0": {"jaccard": 3}}, f"ranks {ranks}")


def test_assign() -> None:
    pairs = [bp.Pair(f"P{i}", "Q01", bp.Cand(i, 1, 1, f"x{i}#0", "", "")) for i in range(10)]
    bp.assign(pairs, seed=7)
    first = Counter(p.judges[0] for p in pairs)
    check(sorted(first.values()) == [3, 3, 4], f"first judges balanced {first}")
    doubles = [p for p in pairs if len(p.judges) == 2]
    check(len(doubles) == 2, "20% of 10 pairs judged twice")
    people = bp.PEOPLE
    check(all(people[(people.index(p.judges[0]) + 1) % 3] == p.judges[1] for p in doubles),
          "second judge = next person, never the same")
    again = [bp.Pair(p.pair_id, "Q01", p.cand) for p in pairs]
    bp.assign(again, seed=7)
    check([p.judges for p in again] == [p.judges for p in pairs], "same seed, same split")
    five = [bp.Pair(f"P{i}", "Q01", bp.Cand(i, 1, 1, f"y{i}#0", "", "")) for i in range(5)]
    bp.assign(five)
    check(sum(len(p.judges) == 2 for p in five) == 1, "20% of 5 = 1")


T1 = {"id": "t1", "page": "Serie_A", "columns": [
    {"index": 0, "header": "Club", "cells": ["Roma", "Lazio", "Inter", "-"]},
    {"index": 1, "header": "Points", "cells": ["70", "65", "80", "1"]}]}
T2 = {"id": "t2", "page": "Stadiums", "columns": [
    {"index": 0, "header": "City", "cells": ["Rome", "Milan", "Rome"]},
    {"index": 1, "header": "Team", "cells": ["lazio", "AC  Milan", "ROMA"]}]}


def test_judge_row() -> None:
    check(bp.values_of(["Italy", " italy ", "", "-", "France"]) == ["italy", "france"],
          "normalized distinct values")
    pair = bp.Pair("P007", "Q03", bp.Cand(1, 2, 3, "t2#1", "Team", "Stadiums"))
    row = bp.judge_row(pair, "Add stadiums.", T1, 0, T2)
    check(row["shared_values"] == "roma | lazio", f"shared in the query order {row['shared_values']}")
    check(row["example_q_row"] == "Club=Roma; Points=70", row["example_q_row"])
    check(row["example_c_row"] == "City=Rome; Team=ROMA", row["example_c_row"])
    check(row["c_values"] == "lazio | AC Milan | ROMA", row["c_values"])
    check(row["q_other_headers"] == "Points" and row["c_other_headers"] == "City", "headers")
    check(row["judgment"] == "" and row["need"] == "Add stadiums.", "fields to fill")
    wrong = bp.Pair("P008", "Q03", bp.Cand(1, 3, 3, "t2#1", "Team", "Stadiums"))
    stopped = False
    try:
        bp.judge_row(wrong, "", T1, 0, T2)
    except AssertionError:
        stopped = True
    check(stopped, "an overlap different from the cells must stop the script")
    many = [str(i) for i in range(12)]
    check(bp.preview(many) == "0 | 1 | 2 | 3 | 4 | 5 | 6 | 7 | ... (+4)", bp.preview(many))


if __name__ == "__main__":
    for name, fn in list(globals().items()):
        if name.startswith("test_"):
            fn()
    print(f"all {CHECKS} checks passed")
