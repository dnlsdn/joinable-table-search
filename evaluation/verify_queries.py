"""Independent check of the F3 query draw (evaluation/queries.csv, queries-draw.csv).

Usage:
    uv run python evaluation/verify_queries.py data/work/stats evaluation [--raw data/work/f3-queries]

Recomputes, without the code of select_queries.py:
1. the strata of all columns with pandas (vectorized rules written again here), and the stratum
   of each drawn column;
2. quotas, one query per page, ids Q01..Q25 in draw order;
3. for each stratum, that the positions tried are 1..n without gaps and in the order of a
   random.Random(seed) shuffle of the key-sorted stratum;
4. from the saved `jts query` outputs: the number of result rows (counting the TSV lines, not
   reading the '# search' line), that the query's own table is never among the results, and
   that the number of distinct values of the query read from the index equals the
   distinct_values of `jts stats` (two independent pieces of code);
5. that every "same page" skip really repeats the page of an earlier accepted query.
Prints the mismatches and "0 mismatches" when everything holds.
"""

from __future__ import annotations

import argparse
import random
import re
from pathlib import Path

import pandas as pd

QUOTA = {"entity": 10, "categorical": 8, "numeric": 7}
ORDER = ["entity", "categorical", "numeric"]


def strata(stats_dir: Path) -> pd.DataFrame:
    c = pd.read_csv(stats_dir / "columns.csv", keep_default_na=False,
                    dtype={"header": str, "numeric_share": str})
    t = pd.read_csv(stats_dir / "tables.csv", keep_default_na=False, dtype={"page": str},
                    usecols=["table_id", "page", "key_column"])
    c = c.merge(t, on="table_id", how="left", validate="many_to_one")
    non_null = c.data_cells - c.null_cells
    share = pd.to_numeric(c.numeric_share.replace("", None))
    ratio = c.distinct_values / non_null.where(non_null > 0)
    ok = (c.distinct_values >= 5) & (non_null > 0) & share.notna()
    is_key = c["index"] == c.key_column
    c["stratum"] = None
    c.loc[ok & (share >= 0.8), "stratum"] = "numeric"
    text = ok & (share <= 0.2)
    c.loc[text & is_key & (ratio >= 0.9), "stratum"] = "entity"
    c.loc[text & ~is_key & (ratio <= 0.5), "stratum"] = "categorical"
    c["non_null"] = non_null
    return c


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("stats_dir", type=Path)
    ap.add_argument("eval_dir", type=Path)
    ap.add_argument("--raw", type=Path, default=Path("data") / "work" / "f3-queries")
    ap.add_argument("--seed", type=int, default=42)
    a = ap.parse_args()
    bad: list[str] = []

    cols = strata(a.stats_dir)
    print("stratum sizes:", cols.stratum.value_counts().to_dict())
    q = pd.read_csv(a.eval_dir / "queries.csv", keep_default_na=False, dtype=str)
    d = pd.read_csv(a.eval_dir / "queries-draw.csv", keep_default_na=False, dtype=str)
    by_key = cols.set_index("column_key")

    # 1. stratum of every drawn column
    for _, r in d.iterrows():
        s = by_key.at[r.column_key, "stratum"]
        if s != r.stratum:
            bad.append(f"{r.column_key}: stratum {s}, draw says {r.stratum}")

    # 2. quotas, pages, ids
    acc = d[d.outcome == "accepted"]
    if acc.column_key.tolist() != q.column_key.tolist():
        bad.append("queries.csv differs from the accepted rows of queries-draw.csv")
    if q.query_id.tolist() != [f"Q{i:02d}" for i in range(1, len(q) + 1)]:
        bad.append("query ids not Q01..Qn in order")
    if q.stratum.value_counts().to_dict() != QUOTA:
        bad.append(f"quotas {q.stratum.value_counts().to_dict()}")
    if q.page.nunique() != len(q):
        bad.append("two queries from the same page")
    for _, r in q.iterrows():
        row = by_key.loc[r.column_key]
        if (str(row.distinct_values), str(row.non_null), row.page) != (
                r.distinct_values, r.non_null_cells, r.page):
            bad.append(f"{r.query_id}: fields differ from columns.csv")

    # 3. positions follow the shuffle
    rng = random.Random(a.seed)
    for s in ORDER:
        keys = sorted(cols.loc[cols.stratum == s, "column_key"].tolist())
        rng.shuffle(keys)
        tried = d[d.stratum == s]
        pos = tried.position_in_stratum.astype(int).tolist()
        if pos != list(range(1, len(pos) + 1)):
            bad.append(f"{s}: positions {pos[:5]}... not 1..n")
        if tried.column_key.tolist() != keys[:len(pos)]:
            bad.append(f"{s}: columns tried are not the first {len(pos)} of the shuffle")

    # 4. the saved jts query outputs
    used: set[str] = set()
    for _, r in d.iterrows():
        if r.outcome == "same page":
            if r.page not in used:
                bad.append(f"{r.column_key}: skipped as same page, but {r.page} was not used")
            continue
        text = (a.raw / (r.column_key.replace("#", "_") + ".txt")).read_text(encoding="utf-8")
        lines = text.splitlines()
        start = lines.index("rank\toverlap\tsize\tcolumn\theader\tpage") + 1
        rows = [ln.split("\t") for ln in lines[start:] if ln]
        if len(rows) != int(r.results):
            bad.append(f"{r.column_key}: {len(rows)} result rows, draw says {r.results}")
        table = r.column_key.split("#")[0]
        if any(x[3].split("#")[0] == table for x in rows):
            bad.append(f"{r.column_key}: its own table is among the results")
        m = re.search(r"^# values: (\d+) distinct", text, re.M)
        if int(m.group(1)) != int(by_key.at[r.column_key, "distinct_values"]):
            bad.append(f"{r.column_key}: index has {m.group(1)} values, stats "
                       f"{by_key.at[r.column_key, 'distinct_values']}")
        accepted = r.outcome == "accepted"
        if accepted != (len(rows) >= 10):
            bad.append(f"{r.column_key}: outcome {r.outcome} with {len(rows)} results")
        if accepted:
            used.add(r.page)

    for b in bad:
        print("MISMATCH", b)
    print(f"{len(d)} columns tried, {len(q)} queries, {len(bad)} mismatches")


if __name__ == "__main__":
    main()
