"""Checks of effectiveness.py on inputs built here, with the answers worked out by hand.

Run: uv run python evaluation/test_effectiveness.py   (prints "all N checks passed")

The whole-run check uses three queries (A entity, B categorical, C numeric) whose labels are
chosen so that every P@k, mean, test and kappa can be computed on paper; the hand computation
is written next to each expected value.
"""
from __future__ import annotations

import csv
import math
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import effectiveness as ef  # noqa: E402

CHECKS = 0


def check(cond: bool, what: str) -> None:
    global CHECKS
    CHECKS += 1
    if not cond:
        raise AssertionError(what)


def close(x: float, y: float, what: str, tol: float = 1e-9) -> None:
    check(abs(x - y) <= tol, f"{what}: got {x}, expected {y}")


# ---------------------------------------------------------------- single functions

def test_functions() -> None:
    close(ef.precision_at([1, 0, 1], 1), 1.0, "P@1 of [1,0,1]")
    close(ef.precision_at([1, 0, 1], 5), 0.4, "P@5 of a list of 3 with 2 useful = 2/5")
    close(ef.precision_at([], 10), 0.0, "P@10 of an empty list")
    close(ef.precision_at([0, 1, 1, 1, 1, 1], 5), 0.8, "only the first 5 count")

    check(ef.final_label({"x": 1, "y": 0}, "strict") == 0, "strict: 1 and 0 -> 0")
    check(ef.final_label({"x": 1, "y": 0}, "lenient") == 1, "lenient: 1 and 0 -> 1")
    check(ef.final_label({"x": 1, "y": 1}, "strict") == 1, "strict: 1 and 1 -> 1")
    check(ef.final_label({}, "strict") == 0, "no judgment -> 0")

    # d = [0.4, 0, 0.2], observed mean 0.6/3 = 0.2; nonzero 0.4, 0.2 -> 4 sign patterns with
    # means 0.2, 0.0667, -0.0667, -0.2: two have |mean| >= 0.2 -> p = 2/4 = 0.5
    diff, p, method = ef.randomization_test([0.6, 0.4, 0.2], [0.2, 0.4, 0.0])
    close(diff, 0.2, "observed difference")
    close(p, 0.5, "exact p of the 3-query example")
    check(method == "exact", "small example is exact")
    # d = [1,1,1,1]: 16 patterns, only all-plus and all-minus reach |mean| = 1 -> p = 2/16
    close(ef.randomization_test([1, 1, 1, 1], [0, 0, 0, 0])[1], 0.125, "p of four equal wins")
    close(ef.randomization_test([0.3, 0.2], [0.3, 0.2])[1], 1.0, "no difference -> p = 1")
    # the random version must agree with the exact one (different method, same question)
    _, p_mc, m = ef.randomization_test([0.6, 0.4, 0.2], [0.2, 0.4, 0.0], n_perm=20_000,
                                       exact_limit=0)
    check(m.startswith("monte carlo") and abs(p_mc - 0.5) < 0.015, f"monte carlo p {p_mc}")

    # two judges on 5 pairs: (1,1) (1,0) (0,0) (0,0) (1,1)
    # po = 4/5 = 0.8; A says 1 on 3/5, B on 2/5; pe = 0.6*0.4 + 0.4*0.6 = 0.48;
    # kappa = (0.8 - 0.48) / (1 - 0.48) = 0.32 / 0.52 = 0.615385
    n, po, pe, kappa = ef.cohen_kappa([(1, 1), (1, 0), (0, 0), (0, 0), (1, 1)])
    check(n == 5, "kappa n")
    close(po, 0.8, "po")
    close(pe, 0.48, "pe")
    close(kappa, 0.32 / 0.52, "kappa")
    close(ef.cohen_kappa([(1, 1), (0, 0)])[3], 1.0, "perfect agreement -> kappa 1")
    check(math.isnan(ef.cohen_kappa([(1, 1), (1, 1)])[3]), "one label only -> kappa undefined")

    lo, hi = ef.bootstrap_ci([0.4] * 6)
    close(lo, 0.4, "constant values -> low end 0.4")
    close(hi, 0.4, "constant values -> high end 0.4")
    lo, hi = ef.bootstrap_ci([0.0, 0.2, 0.4, 1.0])
    check(0.0 <= lo <= 0.4 <= hi <= 1.0, f"interval [{lo}, {hi}] contains the mean 0.4")
    check(ef.bootstrap_ci([0.0, 0.2, 0.4, 1.0]) == (lo, hi), "seeded: same interval twice")

    bad = [{"pair_id": "P1", "query_id": "Q", "rank_plain": "1", "rank_filter": "",
            "rank_jaccard": "1", "judges": "x"},
           {"pair_id": "P2", "query_id": "Q", "rank_plain": "3", "rank_filter": "",
            "rank_jaccard": "2", "judges": "x"}]
    try:
        ef.rankings(bad)
        check(False, "ranks 1, 3 must be refused")
    except ValueError:
        check(True, "")


# ---------------------------------------------------------------- whole run

def write(path: Path, header: list[str], rows: list[list]) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(header)
        w.writerows(rows)


# labels (strict) of every pair; B02 is judged 1 by x and 0 by y, so strict 0, lenient 1
USEFUL = {"A01", "A03", "A04", "A10", "A11", "B05"}
DOUBLES = {"A01": (1, 1), "A03": (1, 1), "B02": (1, 0), "C01": (0, 0), "C02": (0, 0)}
A = [f"A{i:02d}" for i in range(1, 11)]
B = [f"B{i:02d}" for i in range(1, 11)]
C = [f"C{i:02d}" for i in range(1, 11)]
LISTS = {
    "QA": {"plain": A, "filter": ["A01", "A03", "A04", "A10", "A11"], "jaccard": A[::-1]},
    "QB": {"plain": B, "filter": ["B05", "B02", "B01", "B03", "B04"] + B[5:], "jaccard": B},
    "QC": {"plain": C, "filter": [], "jaccard": C},
}


def build(root: Path, drop: str | None = None) -> None:
    write(root / "queries.csv", ["query_id", "stratum"],
          [["QA", "entity"], ["QB", "categorical"], ["QC", "numeric"]])
    pool, judged = {}, {"x": [], "y": []}
    for q, by_sys in LISTS.items():
        for s, ids in by_sys.items():
            for r, pid in enumerate(ids, start=1):
                pool.setdefault(pid, {"query_id": q})[s] = r
    rows = []
    for i, pid in enumerate(sorted(pool)):
        p = pool[pid]
        if pid in DOUBLES:
            judges = "x+y"
            judged["x"].append([pid, DOUBLES[pid][0]])
            judged["y"].append([pid, DOUBLES[pid][1]])
        else:
            judges = "x" if i % 2 == 0 else "y"
            judged[judges].append([pid, int(pid in USEFUL)])
        rows.append([pid, p["query_id"], p.get("plain", ""), p.get("filter", ""),
                     p.get("jaccard", ""), judges])
    write(root / "pool.csv",
          ["pair_id", "query_id", "rank_plain", "rank_filter", "rank_jaccard", "judges"], rows)
    for j, jrows in judged.items():
        jrows = [r if r[0] != drop else [r[0], ""] for r in jrows]
        write(root / "judgments" / f"judge-{j}.csv", ["pair_id", "judgment"], jrows)


def test_whole_run() -> None:
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        build(root)
        res = ef.evaluate(root)
        s = {(r["system"], r["stratum"]): r for r in res["summary"]}
        expected = {
            # QA plain labels 1 0 1 1 0 0 0 0 0 1: P@1 1, P@5 3/5, P@10 4/10
            ("plain", "entity"): (1.0, 0.6, 0.4),
            # QB plain: only B05 (rank 5) useful (B02 is 0 by the strict rule): 0, 1/5, 1/10
            ("plain", "categorical"): (0.0, 0.2, 0.1),
            ("plain", "numeric"): (0.0, 0.0, 0.0),
            # means over the 3 queries: (1+0+0)/3, (0.6+0.2+0)/3, (0.4+0.1+0)/3
            ("plain", "all"): (1 / 3, 0.8 / 3, 0.5 / 3),
            # QA filter: 5 results all useful: 1, 5/5, 5/10 (short list: missing places = 0)
            ("filter", "entity"): (1.0, 1.0, 0.5),
            # QB filter: B05 first, then nine useless: 1, 1/5, 1/10
            ("filter", "categorical"): (1.0, 0.2, 0.1),
            # QC filter: empty list -> 0
            ("filter", "numeric"): (0.0, 0.0, 0.0),
            ("filter", "all"): (2 / 3, 1.2 / 3, 0.6 / 3),
            # QA jaccard = plain reversed: 1 0 0 0 0 0 1 1 0 1 -> 1, 1/5, 4/10
            ("jaccard", "entity"): (1.0, 0.2, 0.4),
            ("jaccard", "all"): (1 / 3, 0.4 / 3, 0.5 / 3),
        }
        for key, ps in expected.items():
            for k, want in zip(ef.KS, ps):
                close(s[key][f"p_at_{k}"], want, f"{key} P@{k}")
        check(s[("plain", "all")]["n_queries"] == 3, "3 queries")

        lengths = res["list_lengths"]
        check(lengths["QA"]["filter"] == 5 and lengths["QC"]["filter"] == 0, "list lengths")
        check(res["full_filter"] == ["QB"], "only QB has a full filter top-10")

        t = {(x["variant"], x["queries"]): x for x in res["tests"]}
        # filter vs plain on P@5, all queries: d = [0.4, 0, 0]; one nonzero difference, both
        # signs reach |mean| = 0.4/3 -> p = 1; difference 0.4/3
        ft = t[("filter", "all queries")]
        close(ft["difference"], 0.4 / 3, "filter - plain")
        close(ft["p_value"], 1.0, "filter p")
        # jaccard vs plain: d = [-0.4, 0, 0] -> difference -0.4/3, p = 1
        close(t[("jaccard", "all queries")]["difference"], -0.4 / 3, "jaccard - plain")
        # only QB has a full filter list: P@5 0.2 against 0.2 -> difference 0, p = 1
        sub = t[("filter", "queries where the filter returns 10")]
        check(sub["n_queries"] == 1, "subset of 1 query")
        close(sub["difference"], 0.0, "subset difference")
        close(sub["p_value"], 1.0, "subset p")

        # kappa on the five double pairs: same hand example as above, kappa = 0.32 / 0.52
        a = {x["judges"]: x for x in res["agreement"]}
        check(a["all"]["n_pairs"] == 5 and a["all"]["agree"] == 4, "kappa counts")
        close(a["all"]["kappa"], 0.32 / 0.52, "kappa of the run")
        check(res["changed_by_lenient"] == 1, "only B02 changes with the lenient rule")
        # pool: 11 entity pairs (A01-A11) with 5 useful, 10 categorical with 1, 10 numeric with 0
        check(res["pool_share"] == {"entity": (5, 11), "categorical": (1, 10),
                                    "numeric": (0, 10), "all": (6, 31)}, "pool shares")
        check(ef.report(res, False).startswith("# Effectiveness"), "report is written")

    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        build(root, drop="A01")  # x and y both leave A01 blank
        try:
            ef.evaluate(root)
            check(False, "a missing judgment must stop the run")
        except SystemExit:
            check(True, "")
        res = ef.evaluate(root, allow_missing=True)
        check(sorted(res["missing"]) == ["A01:x", "A01:y"], "missing judgments listed")
        s = {(r["system"], r["stratum"]): r for r in res["summary"]}
        # A01 now counts 0: QA plain 0 0 1 1 0 ... -> P@1 0, P@5 2/5
        close(s[("plain", "entity")]["p_at_1"], 0.0, "missing counted as 0 (P@1)")
        close(s[("plain", "entity")]["p_at_5"], 0.4, "missing counted as 0 (P@5)")


if __name__ == "__main__":
    test_functions()
    test_whole_run()
    print(f"all {CHECKS} checks passed")
