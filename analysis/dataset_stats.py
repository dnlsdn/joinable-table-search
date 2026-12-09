"""Dataset statistics and figures (step F2).

Reads the CSV files written by `jts stats` (docs/contracts.md section 5) and writes to <outDir>:

- summary.md   the numbers of slide 4 of the homework and the extra ones, with a one-line
               reading of each figure (the readings are templates filled with the numbers, so a
               rerun after a data change keeps them true);
- summary.json the same numbers, machine readable (checked by analysis/verify_dataset_stats.py);
- dist-*.csv   each plotted distribution as "x, count" (small, used by the slides and by E4);
- top-values.csv the most frequent values (only when values.csv exists);
- fig-*.png    the figures (log scales for the long tails).

    uv run python analysis/dataset_stats.py data/work/stats results/dataset --label "full archive"
    uv run python analysis/dataset_stats.py data/work/stats-sample results/dataset/sample --label sample

Definitions (all on data cells, header rows excluded, as in contracts.md section 5):
non-null cells of a column = data_cells - null_cells; uniqueness of a column = distinct_values /
non-null cells (1 = every value different, a key-like column; 1/3 = "Italia, Italia, Italia");
column type from numeric_share: numeric if >= 0.8, text if <= 0.2, mixed otherwise.
"""
import argparse
import json
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt  # noqa: E402
import pandas as pd  # noqa: E402

NUMERIC_MIN = 0.8   # numeric_share at or above: numeric column
TEXT_MAX = 0.2      # numeric_share at or below: text column
REPETITIVE_MAX = 0.5  # uniqueness at or below: repetitive column
TOP_VALUES = 30
TOP_HEADERS = 10
MAX_COLUMNS_SHOWN = 40

COLOR = "#257de0"   # one series per figure: one hue (dataviz reference palette, slot 1)
INK = "#222222"
GRID = "#e7e7e7"


# ---------------------------------------------------------------- loading

def read_csv(path, **kw):
    # keep_default_na=False: a header "NA" or a value "nan" stays text, as Java wrote it
    return pd.read_csv(path, encoding="utf-8", keep_default_na=False, na_filter=False, **kw)


def load(stats_dir):
    d = Path(stats_dir)
    tables = read_csv(d / "tables.csv", dtype={"table_id": str, "page": str})
    columns = read_csv(d / "columns.csv",
                       usecols=["table_id", "header", "data_cells", "null_cells",
                                "distinct_values", "numeric_share"],
                       dtype={"table_id": str, "header": str, "numeric_share": str})
    share = columns["numeric_share"]
    columns["numeric_share"] = pd.to_numeric(share.mask(share == ""))  # "" = no non-null cell
    values = None
    if (d / "values.csv").exists():
        values = read_csv(d / "values.csv", dtype={"value": str, "columns": "int64"})
    return tables, columns, values


# ---------------------------------------------------------------- pure computations

def distribution(series):
    """How many items have each value x: DataFrame (x, count), x ascending."""
    c = series.value_counts().sort_index()
    return pd.DataFrame({"x": c.index.astype("int64"), "count": c.values.astype("int64")})


def uniqueness(columns):
    """distinct_values / non-null cells, for the columns with at least 2 non-null cells."""
    non_null = columns["data_cells"] - columns["null_cells"]
    keep = non_null >= 2
    return columns.loc[keep, "distinct_values"] / non_null[keep]


def column_type(share):
    """numeric / text / mixed from numeric_share; columns with no non-null cell are dropped."""
    s = share.dropna()
    return pd.Series({"numeric": int((s >= NUMERIC_MIN).sum()),
                      "mixed": int(((s > TEXT_MAX) & (s < NUMERIC_MIN)).sum()),
                      "text": int((s <= TEXT_MAX).sum())})


def numeric_cells(columns):
    """Non-null cells whose value is a plain number. numeric_share has 4 decimals, so each
    column's count is rounded back to an integer (exact while a column has < 5,000 non-null
    cells; otherwise within a few cells)."""
    non_null = columns["data_cells"] - columns["null_cells"]
    return int((columns["numeric_share"].fillna(0) * non_null).round().sum())


def top_headers(headers, n):
    """The n most common column headers, lower case, blank ones left out: [[header, columns]]."""
    h = headers.str.strip().str.lower()
    c = h[h != ""].value_counts()
    c = pd.DataFrame({"h": c.index, "n": c.values}).sort_values(["n", "h"], ascending=[False, True])
    return [[str(a), int(b)] for a, b in c.head(n).itertuples(index=False)]


def summarize(tables, columns, values):
    s = {}
    n_t = len(tables)
    s["tables"] = n_t
    s["pages"] = int(tables["page"].nunique())
    s["columns"] = len(columns)
    s["data_cells"] = int(tables["cells"].sum())
    s["empty_cells"] = int(tables["empty_cells"].sum())
    s["null_cells"] = int(tables["null_cells"].sum())
    s["placeholder_cells"] = s["null_cells"] - s["empty_cells"]
    s["empty_share"] = s["empty_cells"] / s["data_cells"]
    s["null_share"] = s["null_cells"] / s["data_cells"]

    r = tables["data_rows"]
    s["rows_mean"], s["rows_median"], s["rows_max"] = float(r.mean()), float(r.median()), int(r.max())
    s["tables_0_data_rows"] = int((r == 0).sum())
    s["tables_le_10_data_rows"] = int((r <= 10).sum())
    hundred = tables.loc[r == 100, "page"]
    s["tables_100_data_rows"] = len(hundred)
    s["tables_100_data_rows_minor_planets"] = int(hundred.str.startswith("List_of_minor_planets").sum())
    c = tables["columns"]
    s["columns_mean"], s["columns_median"], s["columns_max"] = float(c.mean()), float(c.median()), int(c.max())
    s["tables_1_column"] = int((c == 1).sum())
    s["tables_over_40_columns"] = int((c > MAX_COLUMNS_SHOWN).sum())
    n = tables["null_cells"]
    s["nulls_per_table_mean"], s["nulls_per_table_median"] = float(n.mean()), float(n.median())
    s["empty_per_table_mean"] = float(tables["empty_cells"].mean())
    s["tables_without_nulls"] = int((n == 0).sum())
    filled = tables[tables["cells"] > 0]
    share = filled["null_cells"] / filled["cells"]
    s["tables_null_share_le_0_3"] = int((share <= 0.3).sum())
    s["tables_null_share_gt_0_5"] = int((share > 0.5).sum())

    per_page = tables.groupby("page").size()
    s["tables_per_page_mean"] = float(per_page.mean())
    s["tables_per_page_max"] = int(per_page.max())
    s["page_most_tables"] = str(per_page.idxmax())
    s["pages_with_1_table"] = int((per_page == 1).sum())

    h = tables["header_rows"]
    s["tables_header_0"] = int((h == 0).sum())
    s["tables_header_1"] = int((h == 1).sum())
    s["tables_header_2plus"] = int((h >= 2).sum())
    s["columns_blank_header"] = int((columns["header"].str.strip() == "").sum())
    s["top_headers"] = top_headers(columns["header"], TOP_HEADERS)

    dv = columns["distinct_values"]
    s["distinct_mean"], s["distinct_median"], s["distinct_max"] = float(dv.mean()), float(dv.median()), int(dv.max())
    s["columns_0_values"] = int((dv == 0).sum())
    s["columns_1_value"] = int((dv == 1).sum())
    planets = set(tables.loc[tables["page"].str.startswith("List_of_minor_planets"), "table_id"])
    s["columns_100_values"] = int((dv == 100).sum())
    s["columns_100_values_minor_planets"] = int(columns.loc[dv == 100, "table_id"].isin(planets).sum())

    u = uniqueness(columns)
    s["uniqueness_columns"] = len(u)
    s["uniqueness_mean"] = float(u.mean())
    s["columns_all_distinct"] = int((u == 1).sum())
    s["columns_repetitive"] = int((u <= REPETITIVE_MAX).sum())
    s["top_headers_repetitive"] = top_headers(columns.loc[u.index[u <= REPETITIVE_MAX], "header"], 5)

    types = column_type(columns["numeric_share"])
    s["columns_numeric"], s["columns_mixed"], s["columns_text"] = (int(types[k]) for k in ("numeric", "mixed", "text"))
    non_null_total = s["data_cells"] - s["null_cells"]
    s["numeric_cell_share"] = numeric_cells(columns) / non_null_total

    if values is not None:
        f = values["columns"]
        s["distinct_values_total"] = len(values)
        s["postings"] = int(f.sum())
        s["postings_per_value_mean"] = float(f.mean())
        s["values_in_1_column"] = int((f == 1).sum())
        s["values_in_1000plus_columns"] = int((f >= 1000).sum())
        s["postings_of_values_1000plus"] = int(f[f >= 1000].sum())
        s["value_max_columns"] = int(f.max())
        top = values.sort_values(["columns", "value"], ascending=[False, True]).head(1)
        s["most_frequent_value"] = str(top["value"].iloc[0])
    return s


# ---------------------------------------------------------------- figures

def style():
    plt.rcParams.update({
        "font.size": 13, "axes.titlesize": 14, "axes.labelsize": 13,
        "axes.edgecolor": INK, "axes.labelcolor": INK, "xtick.color": INK, "ytick.color": INK,
        "text.color": INK, "axes.spines.top": False, "axes.spines.right": False,
        "axes.grid": True, "grid.color": GRID, "grid.linewidth": 0.8, "axes.axisbelow": True,
        "figure.dpi": 150, "savefig.bbox": "tight",
    })


def loglog(dist, title, xlabel, ylabel, path):
    d = dist[dist["x"] > 0]
    fig, ax = plt.subplots(figsize=(7, 4.5))
    ax.scatter(d["x"], d["count"], s=12, color=COLOR, linewidths=0)
    ax.set_xscale("log")
    ax.set_yscale("log")
    ax.set(title=title, xlabel=xlabel, ylabel=ylabel)
    fig.savefig(path)
    plt.close(fig)


def bars(dist, title, xlabel, ylabel, path, max_x=None):
    d = dist if max_x is None else dist[dist["x"] <= max_x]
    fig, ax = plt.subplots(figsize=(7, 4.5))
    ax.bar(d["x"], d["count"], width=0.8, color=COLOR)
    ax.set_yscale("log")
    ax.set(title=title, xlabel=xlabel, ylabel=ylabel)
    fig.savefig(path)
    plt.close(fig)


def hist(series, bins, title, xlabel, ylabel, path):
    fig, ax = plt.subplots(figsize=(7, 4.5))
    ax.hist(series, bins=bins, color=COLOR, edgecolor="white", linewidth=1)
    ax.set_yscale("log")
    ax.set(title=title, xlabel=xlabel, ylabel=ylabel)
    fig.savefig(path)
    plt.close(fig)


# ---------------------------------------------------------------- report

def fmt(x, d=2):
    return f"{x:,}" if isinstance(x, int) else f"{x:,.{d}f}"


def pct(x):
    return f"{100 * x:.1f}%"


def headers(pairs):
    return ", ".join(f"{h} ({n:,})" for h, n in pairs)


def report(s, label, has_values):
    t = s["tables"]
    lines = [
        f"# Dataset statistics ({label})",
        "",
        "Generated by `analysis/dataset_stats.py` from the CSVs of `jts stats`; checked on the "
        "sample by `analysis/verify_dataset_stats.py`. Data cells exclude header rows; a null "
        "cell is empty or a placeholder (`-`, `n/a`, ...), as defined by the Normalizer.",
        "",
        "## Slide 4 of the homework",
        "",
        "| Statistic | Value |",
        "|---|---|",
        f"| tables | {fmt(t)} |",
        f"| Wikipedia pages | {fmt(s['pages'])} |",
        f"| columns | {fmt(s['columns'])} |",
        f"| data cells | {fmt(s['data_cells'])} |",
        f"| mean data rows per table (median, max) | {fmt(s['rows_mean'])} ({fmt(s['rows_median'], 0)}, {fmt(s['rows_max'])}) |",
        f"| mean columns per table (median, max) | {fmt(s['columns_mean'])} ({fmt(s['columns_median'], 0)}, {fmt(s['columns_max'])}) |",
        f"| mean null cells per table (median) | {fmt(s['nulls_per_table_mean'])} ({fmt(s['nulls_per_table_median'], 0)}) |",
        f"| mean distinct values per column (median, max) | {fmt(s['distinct_mean'])} ({fmt(s['distinct_median'], 0)}, {fmt(s['distinct_max'])}) |",
        "",
        "## Extra statistics",
        "",
        "| Statistic | Value |",
        "|---|---|",
        f"| empty cells / null cells (of data cells) | {fmt(s['empty_cells'])} ({pct(s['empty_share'])}) / {fmt(s['null_cells'])} ({pct(s['null_share'])}) |",
        f"| placeholder cells (null but not empty) | {fmt(s['placeholder_cells'])} |",
        f"| mean empty cells per table | {fmt(s['empty_per_table_mean'])} |",
        f"| tables without null cells | {fmt(s['tables_without_nulls'])} ({pct(s['tables_without_nulls'] / t)}) |",
        f"| tables with 0 data rows / with at most 10 | {fmt(s['tables_0_data_rows'])} / {fmt(s['tables_le_10_data_rows'])} ({pct(s['tables_le_10_data_rows'] / t)}) |",
        f"| tables with 1 column / with more than {MAX_COLUMNS_SHOWN} | {fmt(s['tables_1_column'])} / {fmt(s['tables_over_40_columns'])} |",
        f"| tables per page: mean, max | {fmt(s['tables_per_page_mean'])}, {fmt(s['tables_per_page_max'])} (`{s['page_most_tables']}`) |",
        f"| pages with a single table | {fmt(s['pages_with_1_table'])} ({pct(s['pages_with_1_table'] / s['pages'])}) |",
        f"| header rows 0 / 1 / 2 or more | {fmt(s['tables_header_0'])} / {fmt(s['tables_header_1'])} / {fmt(s['tables_header_2plus'])} |",
        f"| columns with a blank header | {fmt(s['columns_blank_header'])} ({pct(s['columns_blank_header'] / s['columns'])}) |",
        f"| most common headers (columns) | {headers(s['top_headers'])} |",
        f"| tables with exactly 100 data rows (from `List_of_minor_planets` pages) | {fmt(s['tables_100_data_rows'])} ({fmt(s['tables_100_data_rows_minor_planets'])}) |",
        f"| columns with 0 values (all null) / with 1 value | {fmt(s['columns_0_values'])} / {fmt(s['columns_1_value'])} ({pct(s['columns_1_value'] / s['columns'])}) |",
        f"| columns with exactly 100 values (in `List_of_minor_planets` tables) | {fmt(s['columns_100_values'])} ({fmt(s['columns_100_values_minor_planets'])}) |",
        f"| column type: numeric / mixed / text (numeric share >= {NUMERIC_MIN}, <= {TEXT_MAX}) | {fmt(s['columns_numeric'])} / {fmt(s['columns_mixed'])} / {fmt(s['columns_text'])} |",
        f"| non-null cells that are plain numbers | {pct(s['numeric_cell_share'])} |",
        f"| uniqueness (distinct / non-null cells), columns with >= 2 non-null cells | {fmt(s['uniqueness_columns'])} columns, mean {fmt(s['uniqueness_mean'], 3)} |",
        f"| all values distinct (uniqueness 1) / repetitive (<= {REPETITIVE_MAX}) | {fmt(s['columns_all_distinct'])} ({pct(s['columns_all_distinct'] / s['uniqueness_columns'])}) / {fmt(s['columns_repetitive'])} ({pct(s['columns_repetitive'] / s['uniqueness_columns'])}) |",
    ]
    if has_values:
        lines += [
            f"| distinct normalized values (index terms) | {fmt(s['distinct_values_total'])} |",
            f"| postings (sum over values of the columns containing it) | {fmt(s['postings'])}, mean {fmt(s['postings_per_value_mean'])} per value |",
            f"| values in exactly 1 column | {fmt(s['values_in_1_column'])} ({pct(s['values_in_1_column'] / s['distinct_values_total'])}) |",
            f"| values in >= 1,000 columns (their postings) | {fmt(s['values_in_1000plus_columns'])} ({fmt(s['postings_of_values_1000plus'])} postings, {pct(s['postings_of_values_1000plus'] / s['postings'])}) |",
            f"| most frequent value | `{s['most_frequent_value']}`, in {fmt(s['value_max_columns'])} columns ({pct(s['value_max_columns'] / s['columns'])} of the columns) |",
        ]
    lines += [
        "",
        "## Figures and their reading",
        "",
        f"- `fig-rows.png`: half of the tables have at most {fmt(s['rows_median'], 0)} data rows, "
        f"{pct(s['tables_le_10_data_rows'] / t)} at most 10, while the tail reaches {fmt(s['rows_max'])}: "
        "a long tail (a straight line on log-log axes), so the mean is pulled up by few large tables. The "
        f"isolated point at 100 rows: {fmt(s['tables_100_data_rows'])} tables, {fmt(s['tables_100_data_rows_minor_planets'])} "
        "of them from the `List_of_minor_planets` pages, which list asteroids 100 per table.",
        f"- `fig-columns.png`: tables are narrow (median {fmt(s['columns_median'], 0)} columns, mean "
        f"{fmt(s['columns_mean'])}); very wide tables are rare ({fmt(s['tables_over_40_columns'])} tables have more "
        f"than {MAX_COLUMNS_SHOWN} columns, not drawn; max {fmt(s['columns_max'])}).",
        f"- `fig-nulls.png`: {pct(s['tables_without_nulls'] / t)} of the tables have no null cell; the "
        f"share falls fast: {pct(s['tables_null_share_le_0_3'] / t)} of the tables have at most 30% null cells, "
        f"{pct(s['tables_null_share_gt_0_5'] / t)} more than half; overall {pct(s['null_share'])} of the data cells are null.",
        f"- `fig-distinct.png`: columns are short sets (median {fmt(s['distinct_median'], 0)} distinct values, "
        f"max {fmt(s['distinct_max'])}): most query sets X are small, which keeps MergeList's number of lists small. "
        f"The isolated point at 100: {fmt(s['columns_100_values'])} columns, {fmt(s['columns_100_values_minor_planets'])} "
        "from the minor-planet tables.",
        f"- `fig-uniqueness.png`: {pct(s['columns_all_distinct'] / s['uniqueness_columns'])} of the columns "
        f"have all values distinct (key-like), {pct(s['columns_repetitive'] / s['uniqueness_columns'])} repeat "
        "values a lot (\"Italia, Italia, Italia\"; most common headers of these: "
        f"{headers(s['top_headers_repetitive'])}): categories shared by many tables, a source of accidental overlaps.",
        f"- `fig-tables-per-page.png`: a page holds {fmt(s['tables_per_page_mean'])} tables on average and "
        f"{pct(s['pages_with_1_table'] / s['pages'])} hold one, but some pages hold hundreds (up to "
        f"{fmt(s['tables_per_page_max'])}, `{s['page_most_tables']}`): many small tables of the same shape, "
        f"that overlap each other on their repeated values (most common headers of the whole dataset: "
        f"{headers(s['top_headers'][:5])}).",
    ]
    if has_values:
        lines.append(
            f"- `fig-value-frequency.png`: {pct(s['values_in_1_column'] / s['distinct_values_total'])} of the "
            f"values occur in one column only, while {fmt(s['values_in_1000plus_columns'])} values occur in "
            f"1,000 columns or more and alone make {pct(s['postings_of_values_1000plus'] / s['postings'])} of the "
            f"postings (up to `{s['most_frequent_value']}`, {fmt(s['value_max_columns'])} columns): the length of a "
            "posting list is this frequency, so a query with a frequent value reads a long list (the cost of E4).")
    lines.append("")
    return "\n".join(lines)


def main():
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("stats_dir")
    p.add_argument("out_dir")
    p.add_argument("--label", default="dataset")
    a = p.parse_args()
    out = Path(a.out_dir)
    out.mkdir(parents=True, exist_ok=True)
    tables, columns, values = load(a.stats_dir)
    s = summarize(tables, columns, values)
    style()

    def save(dist, name):
        dist.to_csv(out / f"dist-{name}.csv", index=False, lineterminator="\n")
        return dist

    lab = f" ({a.label})"
    loglog(save(distribution(tables["data_rows"]), "rows"), "Data rows per table" + lab,
           "data rows (log)", "tables (log)", out / "fig-rows.png")
    bars(save(distribution(tables["columns"]), "columns"),
         f"Columns per table ({a.label}, up to {MAX_COLUMNS_SHOWN})",
         "columns", "tables (log)", out / "fig-columns.png", max_x=MAX_COLUMNS_SHOWN)
    nz = tables[tables["cells"] > 0]
    hist(nz["null_cells"] / nz["cells"], [i / 20 for i in range(21)], "Share of null cells per table" + lab,
         "null cells / data cells", "tables (log)", out / "fig-nulls.png")
    loglog(save(distribution(columns["distinct_values"]), "distinct"), "Distinct values per column" + lab,
           "distinct values (log)", "columns (log)", out / "fig-distinct.png")
    hist(uniqueness(columns), [i / 20 for i in range(21)], "Uniqueness of the columns" + lab,
         "distinct values / non-null cells", "columns (log)", out / "fig-uniqueness.png")
    loglog(save(distribution(tables.groupby("page").size()), "tables-per-page"), "Tables per Wikipedia page" + lab,
           "tables on the page (log)", "pages (log)", out / "fig-tables-per-page.png")
    if values is not None:
        loglog(save(distribution(values["columns"]), "value-frequency"),
               "How many columns contain each value" + lab,
               "columns containing the value = posting list length (log)", "values (log)",
               out / "fig-value-frequency.png")
        top = values.sort_values(["columns", "value"], ascending=[False, True]).head(TOP_VALUES)
        top.to_csv(out / "top-values.csv", index=False, lineterminator="\n")

    (out / "summary.json").write_text(json.dumps(s, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    (out / "summary.md").write_text(report(s, a.label, values is not None), encoding="utf-8", newline="\n")
    print(f"{s['tables']:,} tables, {s['columns']:,} columns -> {out}")


if __name__ == "__main__":
    main()
