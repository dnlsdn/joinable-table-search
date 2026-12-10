"""Checks of select_queries.py on inputs built here, with answers worked out by hand.

Run: uv run python evaluation/test_select_queries.py   (prints "all N checks passed")
"""

from __future__ import annotations

import csv
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import select_queries as sq  # noqa: E402

CHECKS = 0


def check(cond: bool, what: str) -> None:
    global CHECKS
    CHECKS += 1
    if not cond:
        raise AssertionError(what)


def test_stratum_rules() -> None:
    s = sq.stratum
    # (index, key_column, distinct, non_null, numeric_share) -> expected, decided by hand
    cases = [
        ((0, 0, 10, 10, 0.0), "entity"),        # key column, all distinct, text
        ((0, 0, 9, 10, 0.2), "entity"),         # ratio 0.9 and share 0.2: both bounds included
        ((0, 0, 8, 10, 0.0), None),             # key column but ratio 0.8: neither stratum
        ((1, 0, 10, 10, 0.0), None),            # all distinct but not the key column
        ((1, 0, 5, 10, 0.0), "categorical"),    # ratio 0.5 included
        ((1, 0, 6, 10, 0.0), None),             # ratio 0.6
        ((0, 0, 5, 10, 0.0), None),             # key column with repeated values: not categorical
        ((1, -1, 5, 20, 0.1), "categorical"),   # table without key column
        ((0, -1, 20, 20, 0.0), None),           # no key column: no entity
        ((3, 0, 7, 7, 0.8), "numeric"),         # share 0.8 included, key or not does not matter
        ((0, 0, 7, 7, 1.0), "numeric"),
        ((1, 0, 5, 10, 0.21), None),            # share between 0.2 and 0.8: mixed, none
        ((1, 0, 5, 10, 0.79), None),
        ((0, 0, 4, 4, 0.0), None),              # fewer than 5 distinct values
        ((1, 0, 4, 40, 1.0), None),
        ((0, 0, 0, 0, None), None),             # no non-null cell
    ]
    for args, expected in cases:
        check(s(*args) == expected, f"stratum{args} = {s(*args)}, expected {expected}")


def col(key: str, page: str) -> sq.Col:
    return sq.Col(key, key.split("#")[0], page, "h", 5, 5, 0.0)


def test_shuffle_is_reproducible() -> None:
    strata = {s: [col(f"{s}{i}#0", f"p{i}") for i in range(50)] for s in sq.STRATA}
    reversed_input = {s: list(reversed(v)) for s, v in strata.items()}
    a = sq.shuffled(strata, 42)
    b = sq.shuffled(reversed_input, 42)   # input order must not matter (sorted first)
    c = sq.shuffled(strata, 43)
    check(a == b, "same seed, different input order: different shuffle")
    check(a != c, "different seeds gave the same shuffle")
    for s in sq.STRATA:
        check(sorted(a[s], key=lambda x: x.key) == sorted(strata[s], key=lambda x: x.key),
              "shuffle lost or added columns")


def test_draw() -> None:
    # entity quota 2, categorical 1, numeric 1; results given by hand per key
    order = {
        "entity": [col("e1#0", "A"), col("e2#0", "B"), col("e3#0", "A"), col("e4#0", "C"),
                   col("e5#0", "D")],
        "categorical": [col("c1#0", "C"), col("c2#0", "E"), col("c3#0", "F")],
        "numeric": [col("n1#0", "F"), col("n2#0", "E"), col("n3#0", "G")],
    }
    results = {"e1#0": 10, "e2#0": 9, "e3#0": 50, "e4#0": 12, "e5#0": 99,
               "c1#0": 10, "c2#0": 10, "c3#0": 10, "n1#0": 0, "n2#0": 10, "n3#0": 10}
    asked: list[str] = []

    def results_of(c: sq.Col) -> int:
        asked.append(c.key)
        return results[c.key]

    tried = sq.draw(order, {"entity": 2, "categorical": 1, "numeric": 1}, results_of)
    got = [(t.col.key, t.position, t.outcome) for t in tried]
    expected = [
        ("e1#0", 1, "accepted"),                # page A
        ("e2#0", 2, "fewer than 10 results"),   # 9 < 10
        ("e3#0", 3, "same page"),               # page A already used: not even queried
        ("e4#0", 4, "accepted"),                # page C; quota 2 reached, e5 never tried
        ("c1#0", 1, "same page"),               # page C used by the entity stratum
        ("c2#0", 2, "accepted"),                # page E
        ("n1#0", 1, "fewer than 10 results"),   # page F free (c3 never accepted), 0 results
        ("n2#0", 2, "same page"),               # page E
        ("n3#0", 3, "accepted"),
    ]
    check(got == expected, f"draw gave {got}")
    check(asked == ["e1#0", "e2#0", "e4#0", "c2#0", "n1#0", "n3#0"], f"queried {asked}")

    try:
        sq.draw({"entity": [col("x#0", "A")], "categorical": [], "numeric": []},
                {"entity": 1, "categorical": 1, "numeric": 0}, lambda c: 10)
        check(False, "an unfilled quota must raise")
    except RuntimeError:
        check(True, "")


def test_parse_results() -> None:
    out = ("# query: column t#0, header \"Club\", page \"P\" (its table is excluded)\r\n"
           "# values: 3 distinct normalized: a | b | c\r\n"
           "# index: index/full, 2,299,351 columns, opened in 5.0 s\r\n"
           "# search: 1.23 ms, k=10, 7 results\r\n"
           "# stats: queryValues=3 listsRead=3 postingsRead=40 candidates=7\r\n"
           "rank\toverlap\tsize\tcolumn\theader\tpage\r\n1\t3\t5\tu#1\tClub\tQ\r\n")
    check(sq.parse_results(out) == 7, "results of a Windows (\\r\\n) output")
    check(sq.parse_results(out.replace("\r\n", "\n").replace("7 results", "10 results")) == 10,
          "results of a \\n output")
    try:
        sq.parse_results("Column t#9 is not in the index\n")
        check(False, "an output without '# search' must raise")
    except ValueError:
        check(True, "")


def test_read_and_write() -> None:
    with tempfile.TemporaryDirectory() as d:
        d = Path(d)
        (d / "tables.csv").write_text(
            "table_id,page,rows,header_rows,data_rows,columns,cells,empty_cells,null_cells,"
            "key_column\n"
            "t1,Page_one,7,1,6,3,18,0,1,0\n"
            "t2,\"Page, two\",5,1,4,1,4,0,0,-1\n", encoding="utf-8")
        (d / "columns.csv").write_text(
            "column_key,table_id,index,header,data_cells,empty_cells,null_cells,"
            "distinct_values,numeric_share\n"
            "t1#0,t1,0,Club,6,0,1,5,0.0000\n"        # key, 5 of 5 non-null distinct: entity
            "t1#1,t1,1,Year,6,0,0,6,1.0000\n"        # numeric
            "t1#2,t1,2,Nation,6,0,0,3,0.0000\n"      # 3 distinct: none
            "t2#0,t2,0,\"Party, list\",12,0,2,5,0.1000\n"  # ratio 0.5: categorical
            "t2#1,t2,1,Empty,4,4,4,0,\n", encoding="utf-8")
        strata = sq.read_strata(d)
        check([c.key for c in strata["entity"]] == ["t1#0"], f"entity {strata['entity']}")
        check([c.key for c in strata["numeric"]] == ["t1#1"], "numeric")
        check([c.key for c in strata["categorical"]] == ["t2#0"], "categorical")
        cat = strata["categorical"][0]
        check((cat.page, cat.header, cat.non_null) == ("Page, two", "Party, list", 10),
              f"fields read {cat}")

        tried = sq.draw(strata, {"entity": 1, "categorical": 1, "numeric": 0}, lambda c: 10)
        sq.write(tried, d / "out")
        with open(d / "out" / "queries.csv", encoding="utf-8", newline="") as f:
            rows = list(csv.DictReader(f))
        check([(r["query_id"], r["column_key"], r["header"]) for r in rows]
              == [("Q01", "t1#0", "Club"), ("Q02", "t2#0", "Party, list")], f"queries {rows}")
        check(rows[1]["numeric_share"] == "0.1000" and rows[0]["non_null_cells"] == "5",
              "numbers written")


if __name__ == "__main__":
    for name, fn in list(globals().items()):
        if name.startswith("test_"):
            fn()
    print(f"all {CHECKS} checks passed")
