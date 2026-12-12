"""F5: effectiveness of MergeList (E6) and of the two E7 variants, from the pooled judgments.

    uv run python evaluation/effectiveness.py evaluation results/effectiveness

Inputs (all in the evaluation directory, written by F3 and F4):
  queries.csv              the 25 queries and their stratum (entity, categorical, numeric);
  pool.csv                 every judged pair and its rank in the top-10 of each system
                           (plain = MergeList, filter = E7a, jaccard = E7b; empty = not in it);
  judgments/judge-*.csv    the judgment (1 useful, 0 not) of each person for their pairs.

Decisions (taken with Fabio, 12 Dec):
  1. A pair judged by two people counts as useful only if both said 1 (strict rule); the report
     also says how many pairs would change with the lenient rule (one 1 is enough).
  2. P@k = useful results among the first k, divided by k, always (as trec_eval). A list shorter
     than k counts the missing places as not useful: an empty list has P@k = 0. This keeps the
     same 25 queries for every system, which the paired test needs. The E7 tests are also run on
     the queries where the filter returns a full top-10, to show its effect where it works.

Metrics: P@1, P@5, P@10 per query, averaged per stratum and over all queries, with a 95%
bootstrap interval of the mean over queries (seeded). Paired randomization test on P@5 between
MergeList and each variant (exact over all sign flips when at most 20 queries differ, otherwise
100,000 seeded random flips). Cohen's kappa on the pairs judged twice.

Outputs in the output directory: per-query.csv, summary.csv, tests.csv, agreement.csv,
effectiveness.md, fig-e6-precision.png, fig-e7-variants.png.
With --allow-missing (only to try the script before every file is filled) an unjudged pair
counts as 0 and the report is marked PRELIMINARY.

Checks: evaluation/test_effectiveness.py (every function and a whole run on a pool written in the
test, with the answers computed by hand).
"""
from __future__ import annotations

import argparse
import csv
import itertools
import random
import sys
from pathlib import Path

SYSTEMS = ["plain", "filter", "jaccard"]
SYSTEM_NAMES = {"plain": "MergeList", "filter": "E7a filter", "jaccard": "E7b Jaccard"}
STRATA = ["entity", "categorical", "numeric"]
KS = [1, 5, 10]
TEST_K = 5
SEED = 42
N_BOOT = 10_000
N_PERM = 100_000
EXACT_LIMIT = 20


# ---------------------------------------------------------------- reading

def read_csv(path: Path) -> list[dict]:
    with path.open(encoding="utf-8-sig", newline="") as f:
        return list(csv.DictReader(f))


def read_judgments(judg_dir: Path) -> dict[str, dict[str, int]]:
    """pair_id -> {judge name: 0 or 1}; blank judgments are left out."""
    out: dict[str, dict[str, int]] = {}
    for path in sorted(judg_dir.glob("judge-*.csv")):
        judge = path.stem.removeprefix("judge-")
        for row in read_csv(path):
            value = row["judgment"].strip()
            if value == "":
                continue
            if value not in ("0", "1"):
                raise ValueError(f"{path.name} {row['pair_id']}: judgment {value!r} is not 0 or 1")
            out.setdefault(row["pair_id"], {})[judge] = int(value)
    return out


def expected_judges(pool: list[dict]) -> dict[str, list[str]]:
    return {p["pair_id"]: p["judges"].split("+") for p in pool}


def missing_judgments(pool: list[dict], judgments: dict[str, dict[str, int]]) -> list[str]:
    """'P001:gioia' for every judge assigned in pool.csv who has not judged the pair."""
    out = []
    for pair_id, judges in expected_judges(pool).items():
        for j in judges:
            if j not in judgments.get(pair_id, {}):
                out.append(f"{pair_id}:{j}")
    return out


def final_label(labels: dict[str, int], rule: str = "strict") -> int:
    """strict: useful only if every judge said 1; lenient: one 1 is enough. No judgment -> 0."""
    if not labels:
        return 0
    return int(all(labels.values())) if rule == "strict" else int(any(labels.values()))


def rankings(pool: list[dict]) -> dict[str, dict[str, list[str]]]:
    """query_id -> system -> pair ids in rank order (only the ranks the pool records)."""
    out: dict[str, dict[str, list[tuple[int, str]]]] = {}
    for p in pool:
        for s in SYSTEMS:
            r = p[f"rank_{s}"].strip()
            if r:
                out.setdefault(p["query_id"], {}).setdefault(s, []).append((int(r), p["pair_id"]))
    result: dict[str, dict[str, list[str]]] = {}
    for q, by_sys in out.items():
        result[q] = {}
        for s in SYSTEMS:
            ranked = sorted(by_sys.get(s, []))
            if [r for r, _ in ranked] != list(range(1, len(ranked) + 1)):
                raise ValueError(f"{q} {s}: ranks {[r for r, _ in ranked]} are not 1..n")
            result[q][s] = [pid for _, pid in ranked]
    return result


# ---------------------------------------------------------------- metrics

def precision_at(labels: list[int], k: int) -> float:
    """Useful among the first k of a ranked list of 0/1, divided by k (short list: missing = 0)."""
    return sum(labels[:k]) / k


def mean(xs: list[float]) -> float:
    return sum(xs) / len(xs) if xs else float("nan")


def bootstrap_ci(xs: list[float], n_boot: int = N_BOOT, seed: int = SEED,
                 level: float = 0.95) -> tuple[float, float]:
    """Percentile bootstrap interval of the mean, resampling the queries with replacement."""
    if not xs:
        return float("nan"), float("nan")
    rng = random.Random(seed)
    n = len(xs)
    means = sorted(sum(rng.choice(xs) for _ in range(n)) / n for _ in range(n_boot))
    lo = means[int((1 - level) / 2 * n_boot)]
    hi = means[min(n_boot - 1, int((1 + level) / 2 * n_boot))]
    return lo, hi


def randomization_test(a: list[float], b: list[float], n_perm: int = N_PERM, seed: int = SEED,
                       exact_limit: int = EXACT_LIMIT) -> tuple[float, float, str]:
    """Two-sided paired randomization (sign-flip) test of mean(a - b) = 0.

    Under the null hypothesis the two systems are exchangeable on each query, so each
    difference keeps or flips its sign with probability 1/2. p = share of sign assignments whose
    |mean difference| is at least the observed one. Exact over the 2^m assignments of the m
    nonzero differences when m <= exact_limit; otherwise n_perm seeded random assignments, with
    p = (hits + 1) / (n_perm + 1). Returns (observed mean difference, p, method).
    """
    if len(a) != len(b) or not a:
        raise ValueError("paired test needs two lists of the same nonzero length")
    n = len(a)
    d = [x - y for x, y in zip(a, b)]
    obs = sum(d) / n
    nz = [x for x in d if x != 0]
    eps = 1e-12
    if not nz:
        return obs, 1.0, "exact"
    if len(nz) <= exact_limit:
        hits = total = 0
        for signs in itertools.product((1, -1), repeat=len(nz)):
            total += 1
            if abs(sum(s * x for s, x in zip(signs, nz)) / n) >= abs(obs) - eps:
                hits += 1
        return obs, hits / total, "exact"
    rng = random.Random(seed)
    hits = 0
    for _ in range(n_perm):
        if abs(sum(x if rng.random() < 0.5 else -x for x in nz) / n) >= abs(obs) - eps:
            hits += 1
    return obs, (hits + 1) / (n_perm + 1), f"monte carlo {n_perm}"


def cohen_kappa(pairs: list[tuple[int, int]]) -> tuple[int, float, float, float]:
    """(n, observed agreement po, chance agreement pe, kappa) for two binary raters.

    pe = p1(A) p1(B) + p0(A) p0(B); kappa = (po - pe) / (1 - pe), nan when pe = 1.
    """
    n = len(pairs)
    if n == 0:
        return 0, float("nan"), float("nan"), float("nan")
    po = sum(1 for x, y in pairs if x == y) / n
    a1 = sum(x for x, _ in pairs) / n
    b1 = sum(y for _, y in pairs) / n
    pe = a1 * b1 + (1 - a1) * (1 - b1)
    kappa = float("nan") if pe == 1 else (po - pe) / (1 - pe)
    return n, po, pe, kappa


# ---------------------------------------------------------------- one run

def evaluate(eval_dir: Path, allow_missing: bool = False) -> dict:
    queries = read_csv(eval_dir / "queries.csv")
    pool = read_csv(eval_dir / "pool.csv")
    judgments = read_judgments(eval_dir / "judgments")
    missing = missing_judgments(pool, judgments)
    if missing and not allow_missing:
        raise SystemExit(f"{len(missing)} judgments missing (first: {missing[:5]}); "
                         "fill the files or use --allow-missing for a preliminary run")
    stratum = {q["query_id"]: q["stratum"] for q in queries}
    label = {pid: final_label(judgments.get(pid, {}), "strict") for pid in expected_judges(pool)}
    lenient = {pid: final_label(judgments.get(pid, {}), "lenient") for pid in expected_judges(pool)}
    ranks = rankings(pool)
    if set(ranks) != set(stratum):
        raise ValueError(f"queries in pool.csv {sorted(ranks)} differ from queries.csv")

    per_query = []
    for q in sorted(ranks):
        for s in SYSTEMS:
            labels = [label[pid] for pid in ranks[q][s]]
            row = {"query_id": q, "stratum": stratum[q], "system": s, "n_results": len(labels)}
            for k in KS:
                row[f"p_at_{k}"] = precision_at(labels, k)
            per_query.append(row)

    def values(system: str, strat: str | None, k: int, only: set[str] | None = None) -> list[float]:
        return [r[f"p_at_{k}"] for r in per_query
                if r["system"] == system and (strat is None or r["stratum"] == strat)
                and (only is None or r["query_id"] in only)]

    summary = []
    for s in SYSTEMS:
        for strat in STRATA + [None]:
            row = {"system": s, "stratum": strat or "all",
                   "n_queries": len(values(s, strat, KS[0]))}
            for k in KS:
                xs = values(s, strat, k)
                lo, hi = bootstrap_ci(xs)
                row[f"p_at_{k}"] = mean(xs)
                row[f"p_at_{k}_ci_low"] = lo
                row[f"p_at_{k}_ci_high"] = hi
            summary.append(row)

    full_filter = {q for q in ranks if len(ranks[q]["filter"]) >= max(KS)}
    subsets = {"all queries": None, "queries where the filter returns 10": full_filter}
    tests = []
    for variant in ("filter", "jaccard"):
        for name, only in subsets.items():
            a = values(variant, None, TEST_K, only)
            b = values("plain", None, TEST_K, only)
            if not a:
                continue
            diff, p, method = randomization_test(a, b)
            tests.append({"metric": f"P@{TEST_K}", "variant": variant, "baseline": "plain",
                          "queries": name, "n_queries": len(a), "variant_mean": mean(a),
                          "baseline_mean": mean(b), "difference": diff, "p_value": p,
                          "method": method})

    agreement = []
    doubles = [(pid, js) for pid, js in expected_judges(pool).items() if len(js) == 2]
    groups: dict[str, list[tuple[int, int]]] = {}
    for pid, (j1, j2) in doubles:
        got = judgments.get(pid, {})
        if j1 in got and j2 in got:
            groups.setdefault(f"{j1}+{j2}", []).append((got[j1], got[j2]))
            groups.setdefault("all", []).append((got[j1], got[j2]))
    for name in sorted(k for k in groups if k != "all") + ["all"]:
        if name not in groups:
            continue
        n, po, pe, kappa = cohen_kappa(groups[name])
        agreement.append({"judges": name, "n_pairs": n,
                          "agree": sum(1 for x, y in groups[name] if x == y),
                          "po": po, "pe": pe, "kappa": kappa})

    pool_share = {}
    for strat in STRATA + [None]:
        pids = [p["pair_id"] for p in pool if strat is None or stratum[p["query_id"]] == strat]
        pool_share[strat or "all"] = (sum(label[p] for p in pids), len(pids))

    return {"per_query": per_query, "summary": summary, "tests": tests, "agreement": agreement,
            "missing": missing, "n_pairs": len(pool), "n_doubles": len(doubles),
            "changed_by_lenient": sum(1 for p in label if label[p] != lenient[p]),
            "pool_share": pool_share, "full_filter": sorted(full_filter),
            "list_lengths": {q: {s: len(ranks[q][s]) for s in SYSTEMS} for q in sorted(ranks)}}


# ---------------------------------------------------------------- writing

def fmt(x) -> str:
    if isinstance(x, float):
        return "nan" if x != x else f"{x:.4f}"
    return str(x)


def write_csv(path: Path, rows: list[dict]) -> None:
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0]))
        w.writeheader()
        for r in rows:
            w.writerow({k: fmt(v) for k, v in r.items()})


def report(res: dict, preliminary: bool) -> str:
    s = {(r["system"], r["stratum"]): r for r in res["summary"]}
    n_q = {st: s[("plain", st)]["n_queries"] for st in STRATA + ["all"]}
    head = "| | " + " | ".join(f"{st} ({n_q[st]})" for st in STRATA + ["all"]) + " |"
    sep = "|---" * (len(STRATA) + 2) + "|"
    out = ["# Effectiveness: E6 (MergeList) and E7 (variants)", ""]
    if preliminary:
        out += [f"**PRELIMINARY: {len(res['missing'])} judgments missing, counted as 0.**", ""]
    out += ["Generated by `uv run python evaluation/effectiveness.py evaluation "
            "results/effectiveness`.",
            f"Pool: {res['n_pairs']} pairs, {res['n_doubles']} judged twice. A pair judged twice "
            "is useful only if both judges said 1 (strict); with the lenient rule (one 1 is "
            f"enough) {res['changed_by_lenient']} pairs would change.",
            "P@k = useful among the first k / k, mean over the queries; a list shorter than k "
            "counts the missing places as not useful (empty list: 0). 95% bootstrap interval of "
            f"the mean over queries ({N_BOOT} resamples, seed {SEED}).", ""]
    for system in SYSTEMS:
        out += [f"## {SYSTEM_NAMES[system]}", "", head, sep]
        for k in KS:
            cells = [f"{s[(system, st)][f'p_at_{k}']:.3f} "
                     f"[{s[(system, st)][f'p_at_{k}_ci_low']:.2f}, "
                     f"{s[(system, st)][f'p_at_{k}_ci_high']:.2f}]" for st in STRATA + ["all"]]
            out.append(f"| P@{k} | " + " | ".join(cells) + " |")
        out.append("")
    out += [f"## Paired randomization test on P@{TEST_K} (two-sided)", "",
            "| variant | queries | n | variant | MergeList | difference | p | method |",
            "|---|---|---|---|---|---|---|---|"]
    for t in res["tests"]:
        out.append(f"| {SYSTEM_NAMES[t['variant']]} | {t['queries']} | {t['n_queries']} | "
                   f"{t['variant_mean']:.3f} | {t['baseline_mean']:.3f} | "
                   f"{t['difference']:+.3f} | {t['p_value']:.4f} | {t['method']} |")
    out += ["", f"Queries where the filter returns a full top-10: {len(res['full_filter'])} of "
            f"{len(res['list_lengths'])}. Lists shorter than 10: "
            + (", ".join(f"{q} {s} {n}" for q, d in res["list_lengths"].items()
                         for s, n in d.items() if n < max(KS)) or "none") + ".", "",
            "## Agreement between judges (Cohen's kappa, pairs judged twice)", "",
            "| judges | pairs | agree | po | pe | kappa |", "|---|---|---|---|---|---|"]
    for a in res["agreement"]:
        out.append(f"| {a['judges']} | {a['n_pairs']} | {a['agree']} | {fmt(a['po'])} | "
                   f"{fmt(a['pe'])} | {fmt(a['kappa'])} |")
    out += ["", "## Share of useful pairs in the whole pool (reference)", "",
            "| stratum | useful | pairs | share |", "|---|---|---|---|"]
    for st, (u, n) in res["pool_share"].items():
        out.append(f"| {st} | {u} | {n} | {u / n:.3f} |")
    return "\n".join(out) + "\n"


INK = "#222222"
GRID = "#e7e7e7"
K_COLORS = {1: "#6aabf1", 5: "#257de0", 10: "#0f4a96"}       # one blue ramp: k is ordered
SYSTEM_COLORS = {"plain": "#257de0", "filter": "#f47230", "jaccard": "#00b894"}  # slots 1-3


def figures(res: dict, out_dir: Path) -> None:
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    plt.rcParams.update({
        "font.size": 13, "axes.titlesize": 14, "axes.labelsize": 13,
        "axes.edgecolor": INK, "axes.labelcolor": INK, "xtick.color": INK, "ytick.color": INK,
        "text.color": INK, "axes.spines.top": False, "axes.spines.right": False,
        "axes.grid": True, "axes.grid.axis": "y", "grid.color": GRID, "grid.linewidth": 0.8,
        "axes.axisbelow": True, "figure.dpi": 150, "savefig.bbox": "tight",
    })
    s = {(r["system"], r["stratum"]): r for r in res["summary"]}
    groups = STRATA + ["all"]
    labels = [f"{g}\n({s[('plain', g)]['n_queries']} queries)" for g in groups]
    xs = range(len(groups))

    def grouped(series: list, value, color, legend, title, path):
        fig, ax = plt.subplots(figsize=(7.5, 4.5))
        w = 0.8 / len(series)
        for i, key in enumerate(series):
            pos = [x + (i - (len(series) - 1) / 2) * w for x in xs]
            heights = [value(key, g) for g in groups]
            ax.bar(pos, heights, width=w * 0.92, color=color[key], label=legend(key))
            for x, h in zip(pos, heights):
                if h == 0:  # a zero bar is invisible: say it is a measured 0, not a gap
                    ax.text(x, 0.01, "0", ha="center", va="bottom", fontsize=11)
        ax.set_xticks(list(xs), labels)
        ax.set_ylim(0, 1)
        ax.set(title=title, ylabel="precision (mean over queries)")
        ax.legend(frameon=False, ncol=len(series), loc="upper left")
        fig.savefig(path)
        plt.close(fig)

    grouped(KS, lambda k, g: s[("plain", g)][f"p_at_{k}"], K_COLORS, lambda k: f"P@{k}",
            "E6: useful joins among MergeList's first k results", out_dir / "fig-e6-precision.png")
    grouped(SYSTEMS, lambda sy, g: s[(sy, g)][f"p_at_{TEST_K}"], SYSTEM_COLORS,
            lambda sy: SYSTEM_NAMES[sy], f"E7: P@{TEST_K} of MergeList and the two variants",
            out_dir / "fig-e7-variants.png")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("eval_dir", type=Path)
    ap.add_argument("out_dir", type=Path)
    ap.add_argument("--allow-missing", action="store_true",
                    help="count unjudged pairs as 0 and mark the report PRELIMINARY")
    args = ap.parse_args()
    res = evaluate(args.eval_dir, args.allow_missing)
    args.out_dir.mkdir(parents=True, exist_ok=True)
    write_csv(args.out_dir / "per-query.csv", res["per_query"])
    write_csv(args.out_dir / "summary.csv", res["summary"])
    write_csv(args.out_dir / "tests.csv", res["tests"])
    if res["agreement"]:
        write_csv(args.out_dir / "agreement.csv", res["agreement"])
    text = report(res, bool(res["missing"]))
    (args.out_dir / "effectiveness.md").write_text(text, encoding="utf-8")
    figures(res, args.out_dir)
    sys.stdout.write(text)


if __name__ == "__main__":
    main()
