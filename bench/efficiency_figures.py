"""Step D5: check the efficiency numbers independently, then draw the figures.

    uv run python bench/efficiency_figures.py results/efficiency

The Java command (`jts bench e4|e5`) writes per-query CSVs (every repetition) and summaries.
This script recomputes every summary number from the per-query rows with a different method
(pandas, numpy's nearest-rank percentile, scipy's linregress) and prints the mismatches; it
exits with 1 if there is any. A self-test first checks that a changed number is caught. Then it
writes the figures next to the CSVs.
"""

import math
import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
import pandas as pd  # noqa: E402
from scipy import stats  # noqa: E402

STRATA = ["1-5", "6-20", "21-100", ">100"]
LOWER = [1, 6, 21, 101]
# dataviz reference palette, categorical slots 1-3 in fixed order (validated, light mode)
SERIES = {"MergeList": "#257de0", "BooleanQuery": "#f47230", "Brute force": "#00b894"}
MARKER = {"MergeList": "o", "BooleanQuery": "s", "Brute force": "^"}
INK = "#222222"
MUTED = "#6b6b6b"
GRID = "#e7e7e7"


def rep_columns(df):
    return [c for c in df.columns if c.startswith("rep") and c.endswith("_ms")]


def p95(xs):
    # nearest rank: the smallest value with at least 95% of the values <= it
    return float(np.percentile(np.asarray(xs, dtype=float), 95, method="inverted_cdf"))


def stratum_of(n):
    s = 0
    while s + 1 < len(LOWER) and n >= LOWER[s + 1]:
        s += 1
    return STRATA[s]


class Checker:
    def __init__(self):
        self.mismatches = []
        self.checked = 0

    def close(self, what, expected, got, tol, relative=False):
        """Absolute tolerance by default (times: the CSV keeps 1e-4 ms); relative for fits."""
        self.checked += 1
        rel, abs_ = (tol, 0.0) if relative else (0.0, tol)
        if not math.isclose(float(expected), float(got), rel_tol=rel, abs_tol=abs_):
            self.mismatches.append(f"{what}: recomputed {expected}, file says {got}")

    def equal(self, what, expected, got):
        self.checked += 1
        if expected != got:
            self.mismatches.append(f"{what}: recomputed {expected}, file says {got}")


def check_e4(q, strata, fit, ck):
    reps = rep_columns(q)
    for _, r in q.iterrows():
        ck.close(f"e4 {r['query']} median", float(np.median(r[reps].astype(float))), r["median_ms"], 1e-9)
        ck.equal(f"e4 {r['query']} stratum", stratum_of(int(r["query_values"])), r["stratum"])
    for _, s in strata.iterrows():
        g = q[q["stratum"] == s["stratum"]]
        ck.equal(f"e4 {s['stratum']} queries", len(g), int(s["queries"]))
        ck.equal(f"e4 {s['stratum']} min values", int(g["query_values"].min()), int(s["min_values"]))
        ck.equal(f"e4 {s['stratum']} max values", int(g["query_values"].max()), int(s["max_values"]))
        ck.close(f"e4 {s['stratum']} median postings", float(g["postings_read"].median()), s["median_postings"], 1e-6)
        # the Java numbers come from unrounded times, the CSV keeps 4 decimals of a ms
        ck.close(f"e4 {s['stratum']} median ms", float(g["median_ms"].median()), s["median_ms"], 1e-3)
        ck.close(f"e4 {s['stratum']} p95 ms", p95(g["median_ms"]), s["p95_ms"], 1e-3)
        ck.close(f"e4 {s['stratum']} max ms", float(g["median_ms"].max()), s["max_ms"], 1e-3)
        spread = ((g[reps].max(axis=1) - g[reps].min(axis=1)) / g["median_ms"]).median()
        ck.close(f"e4 {s['stratum']} spread", float(spread), s["median_spread"], 1e-2, relative=True)
    for _, f in fit.iterrows():
        lr = stats.linregress(q[f["x"]].astype(float), q["median_ms"].astype(float))
        ck.close(f"e4 fit {f['x']} slope", lr.slope, f["slope_ms_per_unit"], 1e-3, relative=True)
        ck.close(f"e4 fit {f['x']} intercept", lr.intercept, f["intercept_ms"], 1e-3, relative=True)
        ck.close(f"e4 fit {f['x']} r2", lr.rvalue ** 2, f["r2"], 1e-3, relative=True)


def check_e5(q, summary, build, ck):
    reps = rep_columns(q)
    ck.close("e5 per-query medians", 0.0,
             float((q[reps].median(axis=1) - q["median_ms"]).abs().max()), 1e-9)
    for _, s in summary.iterrows():
        g = q[(q["fraction"] == s["fraction"]) & (q["searcher"] == s["searcher"])]
        name = f"e5 {s['fraction']} {s['searcher']}"
        ck.equal(f"{name} queries", len(g), int(s["queries"]))
        ck.close(f"{name} median", float(g["median_ms"].median()), s["median_ms"], 1e-3)
        ck.close(f"{name} p95", p95(g["median_ms"]), s["p95_ms"], 1e-3)
        ck.close(f"{name} max", float(g["median_ms"].max()), s["max_ms"], 1e-3)
        ck.close(f"{name} mean postings", float(g["postings_read"].mean()), s["mean_postings"], 0.06)
    # the same queries in every fraction and for every searcher
    keys = {f: set(g["query"]) for f, g in q.groupby(["fraction", "searcher"])}
    first = next(iter(keys.values()))
    ck.equal("e5 same queries everywhere", True, all(v == first for v in keys.values()))
    for _, b in build.iterrows():
        ck.close(f"e5 {b['fraction']} total", b["read_s"] + b["index_s"] + b["merge_s"], b["total_s"], 2e-2, relative=True)
    # nested fractions: every count grows with the fraction
    for col in ["tables_kept", "columns", "terms", "postings"]:
        ck.equal(f"e5 {col} increasing", True, bool(build.sort_values("fraction")[col].is_monotonic_increasing))


def run_checks(d):
    ck = Checker()
    e4q = pd.read_csv(d / "e4-queries.csv", keep_default_na=False)
    check_e4(e4q, pd.read_csv(d / "e4-strata.csv", keep_default_na=False),
             pd.read_csv(d / "e4-fit.csv"), ck)
    if (d / "e5-summary.csv").exists():
        check_e5(pd.read_csv(d / "e5-queries.csv", keep_default_na=False),
                 pd.read_csv(d / "e5-summary.csv"), pd.read_csv(d / "e5-build.csv"), ck)
    return ck


def self_test(d):
    """A changed number in a summary must be caught (otherwise the check proves nothing)."""
    e4q = pd.read_csv(d / "e4-queries.csv", keep_default_na=False)
    strata = pd.read_csv(d / "e4-strata.csv", keep_default_na=False)
    fit = pd.read_csv(d / "e4-fit.csv")
    for col, delta in [("p95_ms", 0.01), ("median_ms", 0.01), ("queries", 1)]:
        broken = strata.copy()
        broken.loc[0, col] = broken.loc[0, col] + delta
        ck = Checker()
        check_e4(e4q, broken, fit, ck)
        assert ck.mismatches, f"self-test: a changed {col} was not caught"
    broken = fit.copy()
    broken.loc[0, "r2"] = broken.loc[0, "r2"] - 0.01
    ck = Checker()
    check_e4(e4q, strata, broken, ck)
    assert ck.mismatches, "self-test: a changed R² was not caught"


# ---------------------------------------------------------------- figures

def style():
    plt.rcParams.update({
        "font.size": 13, "axes.titlesize": 14, "axes.labelsize": 13,
        "axes.edgecolor": INK, "axes.labelcolor": INK, "xtick.color": INK, "ytick.color": INK,
        "text.color": INK, "axes.spines.top": False, "axes.spines.right": False,
        "axes.grid": True, "grid.color": GRID, "grid.linewidth": 0.8, "axes.axisbelow": True,
        "figure.dpi": 150, "savefig.bbox": "tight",
    })


def fig_e4_strata(q, strata, out):
    fig, ax = plt.subplots(figsize=(7, 4.5))
    data = [q[q["stratum"] == s]["median_ms"] for s in STRATA]
    ax.boxplot(data, tick_labels=STRATA, whis=(5, 95), showfliers=True, widths=0.5,
               medianprops={"color": "#257de0", "linewidth": 2},
               boxprops={"color": INK}, whiskerprops={"color": INK}, capprops={"color": INK},
               flierprops={"marker": "o", "markersize": 3, "markerfacecolor": MUTED,
                           "markeredgecolor": "none"})
    ax.set_yscale("log")
    for i, s in enumerate(STRATA, start=1):
        row = strata[strata["stratum"] == s].iloc[0]
        ax.annotate(f"{row['median_ms']:.2f} ms", (i, row["median_ms"]), xytext=(36, 0),
                    textcoords="offset points", va="center", fontsize=11, color=INK,
                    bbox={"facecolor": "white", "edgecolor": "none", "pad": 1})
    ax.set_xlabel("query values |Q|")
    ax.set_ylabel("latency per query (ms, log)")
    ax.set_title("MergeList latency by query size (box 25-75%, whiskers 5-95%)")
    fig.savefig(out)
    plt.close(fig)


def fig_e4_cost(q, fit, out):
    row = fit[fit["x"] == "postings_read"].iloc[0]
    fig, ax = plt.subplots(figsize=(7, 4.5))
    x = q["postings_read"] / 1e3
    ax.scatter(x, q["median_ms"], s=12, color="#257de0", alpha=0.6, linewidths=0)
    xs = np.linspace(0, x.max(), 100)
    ax.plot(xs, row["intercept_ms"] + row["slope_ms_per_unit"] * xs * 1e3, color=INK,
            linewidth=1.5, linestyle="--")
    ax.set_xlabel("postings read (thousands)")
    ax.set_ylabel("latency per query (ms)")
    ax.set_title(f"Time follows the postings read (R² = {row['r2']:.3f})")
    ax.text(0.02, 0.95, f"{row['slope_ms_per_unit'] * 1e6:.1f} ns per posting",
            transform=ax.transAxes, va="top", fontsize=11, color=INK)
    fig.savefig(out)
    plt.close(fig)


def fig_e5_latency(summary, out):
    fig, axes = plt.subplots(1, 2, figsize=(11, 4.5), sharey=True)
    for ax, col, title in [(axes[0], "median_ms", "Median latency"), (axes[1], "p95_ms", "p95 latency")]:
        for name, g in summary.groupby("searcher", sort=False):
            g = g.sort_values("fraction")
            ax.plot(g["fraction"] * 100, g[col], color=SERIES[name], marker=MARKER[name],
                    markersize=8, linewidth=2, label=name)
            last = g.iloc[-1]
            ax.annotate(f"{last[col]:.2f} ms" if last[col] < 100 else f"{last[col]:.0f} ms",
                        (last["fraction"] * 100, last[col]), xytext=(9, 0),
                        textcoords="offset points", va="center", fontsize=11, color=INK)
        ax.set_yscale("log")
        ax.set_xticks([10, 25, 50, 100])
        ax.set_xlim(0, 128)
        ax.set_xlabel("tables indexed (% of 550,271)")
        ax.set_title(title)
    axes[0].set_ylabel("ms per query (log)")
    handles, labels = axes[0].get_legend_handles_labels()
    fig.legend(handles, labels, loc="lower center", ncol=3, frameon=False, bbox_to_anchor=(0.5, -0.14))
    fig.suptitle("Same 200 queries on growing indices (brute force on 10% only)", y=1.02)
    fig.savefig(out)
    plt.close(fig)


def fig_e5_index(build, out):
    b = build.sort_values("fraction")
    x = b["fraction"] * 100
    fig, (a1, a2) = plt.subplots(1, 2, figsize=(10, 4.2))
    a1.plot(x, b["column_index_mb"], color="#257de0", marker="o", markersize=8, linewidth=2)
    a1.set_title("Column index size (MB)")
    a2.plot(x, b["index_s"] + b["merge_s"], color="#257de0", marker="o", markersize=8, linewidth=2)
    a2.set_title("Indexing time (s, without reading)")
    for a in (a1, a2):
        a.set_xticks([10, 25, 50, 100])
        a.set_xlabel("tables indexed (%)")
        a.set_ylim(bottom=0)
    fig.savefig(out)
    plt.close(fig)


def main():
    d = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("results/efficiency")
    self_test(d)
    ck = run_checks(d)
    for m in ck.mismatches:
        print("MISMATCH", m)
    print(f"{ck.checked} numbers checked, {len(ck.mismatches)} mismatches")
    style()
    e4q = pd.read_csv(d / "e4-queries.csv", keep_default_na=False)
    fig_e4_strata(e4q, pd.read_csv(d / "e4-strata.csv", keep_default_na=False), d / "fig-e4-latency-by-stratum.png")
    fig_e4_cost(e4q, pd.read_csv(d / "e4-fit.csv"), d / "fig-e4-time-vs-postings.png")
    if (d / "e5-summary.csv").exists():
        fig_e5_latency(pd.read_csv(d / "e5-summary.csv"), d / "fig-e5-latency.png")
        fig_e5_index(pd.read_csv(d / "e5-build.csv"), d / "fig-e5-index.png")
    print("figures written to", d)
    sys.exit(1 if ck.mismatches else 0)


if __name__ == "__main__":
    main()
