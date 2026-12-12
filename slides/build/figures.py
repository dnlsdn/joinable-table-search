"""Figures of the deck, redrawn in its style (colours, Calibri, Italian labels, exact size on the slide).

Same data and same definitions as the team's figures, which stay as they are in results/:
- dataset (Fabio, F2): the committed distributions results/dataset/dist-*.csv; the two histograms
  (null cells, uniqueness) need the per-table and per-column CSVs of `jts stats` in data/work/stats
  and are computed with the functions of analysis/dataset_stats.py, not rewritten here;
- efficiency (Daniel, E4-E5): results/efficiency/e4-queries.csv, e4-fit.csv, e5-summary.csv.

Before drawing, every number that a slide states about these figures is recomputed and compared
with the value written in slides/<name>.md (a mismatch stops the build), and the distributions
recomputed from data/work/stats must equal the committed ones.

Writes slides/build/fig/<name of the original figure>.png; deck.js uses them in place of the
originals named in the slide files. Usage: uv run python slides/build/figures.py
"""

import sys
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import numpy as np  # noqa: E402
import pandas as pd  # noqa: E402
from matplotlib import font_manager  # noqa: E402
from matplotlib.ticker import FuncFormatter, LogLocator, NullFormatter  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "analysis"))
import dataset_stats as ds  # noqa: E402  (Fabio's computations, reused as they are)

OUT = Path(__file__).resolve().parent / "fig"
DATASET = ROOT / "results" / "dataset"
EFF = ROOT / "results" / "efficiency"
STATS = ROOT / "data" / "work" / "stats"

DK, OR, MUT, SOFT, BG, GRID = "#23373B", "#EB811B", "#6B7B7E", "#C9D3D5", "#FAFAFA", "#E2E6E7"
TEAL = "#4E7C8A"
FONTS = Path("/Applications/Microsoft PowerPoint.app/Contents/Resources/DFonts")
DPI = 220
# sizes in inches = the box the figure gets on the slide (deck.js)
HALF = (4.45, 3.3)
WIDE = (5.9, 3.3)


def style():
    family = "DejaVu Sans"
    for f in ("Calibri.ttf", "Calibrib.ttf"):
        if (FONTS / f).exists():
            font_manager.fontManager.addfont(str(FONTS / f))
            family = "Calibri"
    plt.rcParams.update({
        "font.family": family, "font.size": 11, "axes.titlesize": 12, "axes.titleweight": "bold",
        "axes.titlelocation": "left", "axes.titlecolor": DK, "axes.labelsize": 11,
        "axes.edgecolor": MUT, "axes.labelcolor": DK, "xtick.color": DK, "ytick.color": DK,
        "xtick.labelsize": 10, "ytick.labelsize": 10, "text.color": DK,
        "axes.spines.top": False, "axes.spines.right": False, "axes.grid": True,
        "grid.color": GRID, "grid.linewidth": 0.7, "axes.axisbelow": True,
        "figure.facecolor": BG, "axes.facecolor": BG, "savefig.facecolor": BG,
        "figure.dpi": DPI, "legend.frameon": False, "legend.fontsize": 10,
    })


def it(x, d=0):
    """Italian number format: 1.234,5."""
    s = f"{x:,.{d}f}"
    return s.replace(",", "§").replace(".", ",").replace("§", ".")


def log_ticks(ax, axis="y"):
    """Powers of ten written as 1, 10, 100, 1.000, ... (no 10^k, readable from the back row)."""
    fmt = FuncFormatter(lambda v, _: it(v) if v >= 1 else it(v, 2) if v >= 0.01 else it(v, 3))
    target = ax.yaxis if axis == "y" else ax.xaxis
    target.set_major_locator(LogLocator(base=10, numticks=12))
    target.set_major_formatter(fmt)
    target.set_minor_formatter(NullFormatter())


def save(fig, name):
    OUT.mkdir(exist_ok=True)
    fig.savefig(OUT / name, dpi=DPI)
    plt.close(fig)
    print("  fig/" + name)


def check(what, got, written):
    if got != written:
        sys.exit(f"MISMATCH {what}: computed {got}, slide says {written}")
    print(f"  ok  {what}: {got}")


# ---------------------------------------------------------------- dataset (fabio.md 2-5)

def loglog(dist, title, xlabel, ylabel, name, size=HALF, notes=()):
    d = dist[dist["x"] > 0]
    fig, ax = plt.subplots(figsize=size, layout="constrained")
    ax.scatter(d["x"], d["count"], s=9, color=DK, linewidths=0, alpha=0.85)
    ax.set_xscale("log")
    ax.set_yscale("log")
    log_ticks(ax, "x")
    log_ticks(ax, "y")
    ax.set(title=title, xlabel=xlabel, ylabel=ylabel)
    for x, y, text, dx, dy in notes:
        ax.scatter([x], [y], s=26, color=OR, zorder=3)
        ax.annotate(text, (x, y), xytext=(dx, dy), textcoords="offset points", color=OR,
                    fontsize=10, fontweight="bold", arrowprops={"arrowstyle": "-", "color": OR, "lw": 0.8})
    save(fig, name)


def hist(series, title, xlabel, ylabel, name, hi=None, note=None):
    bins = [i / 20 for i in range(21)]
    counts, edges = np.histogram(series, bins=bins)
    fig, ax = plt.subplots(figsize=HALF, layout="constrained")
    colors = [OR if hi and hi(left) else DK for left in edges[:-1]]
    ax.bar(edges[:-1], counts, width=0.05, align="edge", color=colors, edgecolor=BG, linewidth=0.8)
    ax.set_yscale("log")
    log_ticks(ax, "y")
    ax.set_xlim(0, 1)
    ax.xaxis.set_major_formatter(FuncFormatter(lambda v, _: it(v, 1) if v not in (0, 1) else it(v)))
    ax.set(title=title, xlabel=xlabel, ylabel=ylabel)
    if note:
        ax.text(*note[:2], note[2], transform=ax.transAxes, color=OR, fontsize=10, fontweight="bold",
                ha="right", va="top")
    save(fig, name)


def dataset():
    rows = pd.read_csv(DATASET / "dist-rows.csv")
    cols = pd.read_csv(DATASET / "dist-columns.csv")
    distinct = pd.read_csv(DATASET / "dist-distinct.csv")
    per_page = pd.read_csv(DATASET / "dist-tables-per-page.csv")
    freq = pd.read_csv(DATASET / "dist-value-frequency.csv")

    # numbers the slides state about these figures (fabio.md slides 2, 4, 5)
    spike = int(rows.loc[rows["x"] == 100, "count"].iloc[0])
    check("tables with 100 rows (slide 2 footnote: 5.082)", spike, 5082)
    check("tables with more than 40 columns (slide 2 footnote: 136)", int(cols.loc[cols["x"] > 40, "count"].sum()), 136)
    check("largest page (slide 4: 586 tables)", int(per_page["x"].max()), 586)
    one = per_page.loc[per_page["x"] == 1, "count"].iloc[0] / per_page["count"].sum()
    check("pages with one table (slide 4: 72,5%)", it(100 * one, 1), "72,5")
    in_one = freq.loc[freq["x"] == 1, "count"].iloc[0] / freq["count"].sum()
    check("values in one column (slide 5: 78,8%)", it(100 * in_one, 1), "78,8")
    check("values in >= 1.000 columns (slide 5: 920)", int(freq.loc[freq["x"] >= 1000, "count"].sum()), 920)
    big = freq[freq["x"] >= 1000]
    share = (big["x"] * big["count"]).sum() / (freq["x"] * freq["count"]).sum()
    check("their share of the postings (slide 5: 21,2%)", it(100 * share, 1), "21,2")

    loglog(rows, "Righe di dati per tabella", "righe di dati", "tabelle", "fig-rows.png",
           notes=[(100, spike, "100 righe: elenchi\ndi pianetini minori", 12, 18)])
    shown = cols[cols["x"] <= 40]
    fig, ax = plt.subplots(figsize=HALF, layout="constrained")
    ax.bar(shown["x"], shown["count"], width=0.8, color=[OR if x == 4 else DK for x in shown["x"]])
    ax.set_yscale("log")
    log_ticks(ax, "y")
    ax.set(title="Colonne per tabella (fino a 40)", xlabel="colonne", ylabel="tabelle")
    ax.annotate("mediana: 4", (4, shown.loc[shown["x"] == 4, "count"].iloc[0]), xytext=(14, -4),
                textcoords="offset points", color=OR, fontsize=10, fontweight="bold")
    save(fig, "fig-columns.png")
    loglog(distinct, "Valori distinti per colonna", "valori distinti", "colonne", "fig-distinct.png")
    loglog(per_page, "Tabelle per pagina di Wikipedia", "tabelle nella pagina", "pagine",
           "fig-tables-per-page.png", notes=[(586, 1, "586 tabelle:\nelezioni UK 1929", -60, 62)])
    turnout = int(freq["x"].max())
    check("longest posting list (slide 5: turnout 341.967)", turnout, 341967)
    loglog(freq, "In quante colonne compare ogni valore", "colonne che contengono il valore = lunghezza della posting list",
           "valori", "fig-value-frequency.png", size=WIDE,
           notes=[(turnout, 1, "\"turnout\": 341.967", -110, 30), (1, freq["count"].iloc[0], "78,8% in una sola colonna", 14, -4)])

    # the two histograms need the per-table and per-column CSVs of `jts stats`
    if not (STATS / "tables.csv").exists():
        sys.exit(f"missing {STATS}/tables.csv: run `jts stats data/raw/tables.tar.gz data/work/stats` first")
    tables, columns, _ = ds.load(STATS)
    for name, series in (("rows", tables["data_rows"]), ("columns", tables["columns"]),
                         ("distinct", columns["distinct_values"]), ("tables-per-page", tables.groupby("page").size())):
        same = ds.distribution(series).reset_index(drop=True).equals(pd.read_csv(DATASET / f"dist-{name}.csv"))
        check(f"data/work/stats gives the committed dist-{name}.csv", same, True)
    nz = tables[tables["cells"] > 0]
    nulls = nz["null_cells"] / nz["cells"]
    check("tables without null cells (slide 4 footnote: 45,8%)", it(100 * (nulls == 0).mean(), 1), "45,8")
    u = ds.uniqueness(columns)
    check("columns used for uniqueness (slide 3 footnote: 2.234.862)", it(len(u)), "2.234.862")
    check("columns with all values distinct (slide 3: 56,5%)", it(100 * (u == 1).mean(), 1), "56,5")
    check("repetitive columns, uniqueness <= 0,5 (slide 3: 17,5%)", it(100 * (u <= 0.5).mean(), 1), "17,5")
    hist(nulls, "Quota di celle nulle per tabella", "celle nulle / celle di dati", "tabelle", "fig-nulls.png",
         note=(0.97, 0.97, "45,8% delle tabelle:\nnessuna cella nulla"))
    hist(u, "Unicità delle colonne", "valori distinti / celle non nulle", "colonne", "fig-uniqueness.png",
         hi=lambda left: left < 0.5 - 1e-9, note=(0.62, 0.97, "17,5% ripetitive\n(unicità fino a 0,5)"))


# ---------------------------------------------------------------- efficiency (daniel.md 4-6)

def efficiency():
    q = pd.read_csv(EFF / "e4-queries.csv")
    fit = pd.read_csv(EFF / "e4-fit.csv").set_index("x")
    s5 = pd.read_csv(EFF / "e5-summary.csv")
    med = np.median(q["median_ms"])
    p95 = np.sort(q["median_ms"])[int(np.ceil(0.95 * len(q))) - 1]  # nearest rank, as e4.md
    check("E4 median over 800 queries (slide 4: 0,29 ms)", it(med, 2), "0,29")
    check("E4 p95 (slide 4: 9,15 ms)", it(p95, 2), "9,15")
    check("E4 fit vs postings (slide 5: R2 0,85)", it(fit.loc["postings_read", "r2"], 2), "0,85")
    check("E4 fit vs |Q| (slide 5: R2 0,008)", it(fit.loc["query_values", "r2"], 3), "0,008")
    check("E4 slope (slide 5: 15 ns per posting)", it(fit.loc["postings_read", "slope_ms_per_unit"] * 1e6), "15")

    strata = ["1-5", "6-20", "21-100", ">100"]
    data = [q.loc[q["stratum"] == s, "median_ms"] for s in strata]
    fig, ax = plt.subplots(figsize=WIDE, layout="constrained")
    ax.boxplot(data, tick_labels=["1-5", "6-20", "21-100", "oltre 100"], whis=(5, 95), widths=0.5,
               showfliers=True, flierprops={"marker": "o", "markersize": 2.5, "markerfacecolor": MUT, "markeredgecolor": MUT},
               boxprops={"color": DK}, whiskerprops={"color": DK}, capprops={"color": DK},
               medianprops={"color": OR, "linewidth": 2.2})
    for i, d in enumerate(data, start=1):
        ax.annotate(f"{it(np.median(d), 2)} ms", (i + 0.27, np.median(d)), va="center", fontsize=10, color=OR, fontweight="bold")
    ax.set_yscale("log")
    log_ticks(ax, "y")
    ax.set(title="Latenza per query, per numero di valori |Q|", xlabel="valori della query |Q| (200 query per fascia)",
           ylabel="ms (scala log)")
    ax.text(0.99, 0.02, "scatola 25-75%, baffi 5-95%", transform=ax.transAxes, ha="right", fontsize=9, color=MUT)
    save(fig, "fig-e4-latency-by-stratum.png")

    fig, ax = plt.subplots(figsize=WIDE, layout="constrained")
    x = q["postings_read"] / 1e3
    ax.scatter(x, q["median_ms"], s=9, color=DK, alpha=0.55, linewidths=0)
    xs = np.linspace(0, x.max() * 1.02, 50)
    row = fit.loc["postings_read"]
    ax.plot(xs, row["intercept_ms"] + row["slope_ms_per_unit"] * xs * 1e3, color=OR, linewidth=2)
    ax.set(title="Tempo contro posting letti (800 query)", xlabel="posting letti (migliaia)", ylabel="ms per query")
    ax.set_xlim(0, None)
    ax.set_ylim(0, None)
    ax.annotate("0,33 ms + 15 ns per posting", (xs[38], row["intercept_ms"] + row["slope_ms_per_unit"] * xs[38] * 1e3),
                xytext=(-150, 22), textcoords="offset points", color=OR, fontsize=10.5, fontweight="bold")
    save(fig, "fig-e4-time-vs-postings.png")

    def pick(name, col):
        g = s5[s5["searcher"] == name].sort_values("fraction")
        return g["fraction"] * 100, g[col]
    ratio = [b / m for (_, b), (_, m) in zip(pick("BooleanQuery", "p95_ms")[1].items(), pick("MergeList", "p95_ms")[1].items())]
    check("E5 p95 ratio BooleanQuery / MergeList (slide 6: da 8 a 12 volte)", (round(min(ratio)), round(max(ratio))), (8, 12))
    check("E5 MergeList median 10% -> 100% (slide 6: 0,19 -> 0,31 ms)",
          tuple(it(v, 2) for v in pick("MergeList", "median_ms")[1].iloc[[0, -1]]), ("0,19", "0,31"))
    fig, axes = plt.subplots(1, 2, figsize=WIDE, layout="constrained", sharex=True)
    series = [("MergeList", OR, "o"), ("BooleanQuery", DK, "s"), ("Brute force", MUT, "^")]
    labels = {"MergeList": "MergeList", "BooleanQuery": "BooleanQuery", "Brute force": "forza bruta (solo 10%)"}
    for ax, col, title in zip(axes, ["median_ms", "p95_ms"], ["Mediana", "95° percentile"]):
        for name, color, marker in series:
            fx, fy = pick(name, col)
            ax.plot(fx, fy, color=color, marker=marker, markersize=5, linewidth=2, label=labels[name])
            if name == "Brute force":
                ax.annotate(it(fy.iloc[0], 0), (fx.iloc[0], fy.iloc[0]), xytext=(7, -3), textcoords="offset points",
                            ha="left", va="center", fontsize=9.5, color=color, fontweight="bold")
            else:
                ax.annotate(it(fy.iloc[-1], 2), (fx.iloc[-1], fy.iloc[-1]), xytext=(0, 7), textcoords="offset points",
                            ha="center", fontsize=9.5, color=color, fontweight="bold")
        ax.set_yscale("log")
        log_ticks(ax, "y")
        ax.set_xticks([10, 25, 50, 100])
        ax.set_xlim(0, 112)
        ax.set(title=title, xlabel="% delle tabelle indicizzate")
    axes[0].set_ylabel("ms per query (scala log)")
    fig.legend(*axes[0].get_legend_handles_labels(), loc="outside lower center", ncol=3)
    save(fig, "fig-e5-latency.png")


def main():
    style()
    print("dataset figures")
    dataset()
    print("efficiency figures")
    efficiency()


if __name__ == "__main__":
    main()
