"""Independent check of analysis/dataset_stats.py (step F2).

1. Sample: every number of results/dataset/sample/summary.json and every dist-*.csv / top-values.csv
   is recomputed from the sample file itself (not from the CSVs of `jts stats`), in plain Python
   (json, statistics, Counter; no pandas), with the normalizer and number test re-implemented in
   analysis/verify_stats.py from contracts.md. Then compared, number by number.
2. Archive: the totals of results/dataset/summary.json are compared with the numbers that other,
   independent code obtained on the same archive (D1 reader counts, G1 index terms and postings).
3. Self-test: a summary with one number changed must be reported as a mismatch.

    uv run python analysis/verify_dataset_stats.py data/sample/tables-sample.jsonl.gz results/dataset/sample results/dataset

Exit code 0 and "0 mismatches" when everything agrees.
"""
import csv
import gzip
import json
import math
import statistics
import sys
from collections import Counter
from pathlib import Path

from verify_stats import is_number, normalize

NUMERIC_MIN, TEXT_MAX, REPETITIVE_MAX = 0.8, 0.2, 0.5

# Numbers of the full archive measured by other steps with other code (STATE.md log):
# D1 (reader: tables, columns), F1/D1 (cells), G1 (index: columns without values, terms,
# postings, longest list "turnout"). After issue #12 (icon size markers stripped) the index
# numbers are those of the rebuilt index (Daniel E3, Gioia G4, Fabio 11 Dec: same counts).
# null_cells is left out: no other code counted it on the archive after #12; on the sample it
# is checked against an independent Python normalizer (analysis/verify_stats.py).
ARCHIVE = {"tables": 550_271, "columns": 2_319_184, "data_cells": 40_710_185,
           "empty_cells": 4_269_937, "columns_0_values": 21_656,
           "distinct_values_total": 9_161_484, "postings": 24_892_563,
           "value_max_columns": 341_967, "most_frequent_value": "turnout"}


def top(counter, n):
    return [[k, v] for k, v in sorted(counter.items(), key=lambda kv: (-kv[1], kv[0]))[:n]]


def dist(counter):
    return [[x, counter[x]] for x in sorted(counter)]


def expected(sample):
    s, d = {}, {}
    rows, cols, nulls, empties, cells_t, pages = [], [], [], [], [], Counter()
    hdr, headers, rep_headers = Counter(), Counter(), Counter()
    distinct, uniq, values = [], [], Counter()
    types = Counter()
    numeric = non_null_total = blank = 0
    hundred_values = [0, 0]
    with gzip.open(sample, "rt", encoding="utf-8") as f:
        for line in f:
            t = json.loads(line)
            rows.append(t["rows"] - t["headerRows"])
            cols.append(len(t["columns"]))
            pages[t["page"]] += 1
            hdr[min(t["headerRows"], 2)] += 1
            n_cells = n_null = n_empty = 0
            for c in t["columns"]:
                h = c["header"].strip().lower()
                if h:
                    headers[h] += 1
                else:
                    blank += 1
                vals = [normalize(x) for x in c["cells"]]
                nn = [v for v in vals if v is not None]
                n_cells += len(vals)
                n_null += len(vals) - len(nn)
                n_empty += sum(1 for x in c["cells"] if x == "")
                x = set(nn)
                distinct.append(len(x))
                if len(x) == 100:
                    hundred_values[0] += 1
                    hundred_values[1] += t["page"].startswith("List_of_minor_planets")
                values.update(x)
                if len(nn) >= 2:
                    u = len(x) / len(nn)
                    uniq.append(u)
                    if u <= REPETITIVE_MAX and h:
                        rep_headers[h] += 1
                if nn:
                    k = sum(map(is_number, nn))
                    numeric += k
                    non_null_total += len(nn)
                    share = round(k / len(nn), 4)  # the CSV holds 4 decimals
                    types["numeric" if share >= NUMERIC_MIN else "text" if share <= TEXT_MAX else "mixed"] += 1
            nulls.append(n_null)
            empties.append(n_empty)
            cells_t.append(n_cells)
            if t["rows"] - t["headerRows"] == 100:
                s.setdefault("_hundred", []).append(t["page"])
    hundred = s.pop("_hundred", [])
    n_t = len(rows)
    s["tables"] = n_t
    s["pages"] = len(pages)
    s["columns"] = len(distinct)
    s["data_cells"] = sum(cells_t)
    s["empty_cells"] = sum(empties)
    s["null_cells"] = sum(nulls)
    s["placeholder_cells"] = s["null_cells"] - s["empty_cells"]
    s["empty_share"] = s["empty_cells"] / s["data_cells"]
    s["null_share"] = s["null_cells"] / s["data_cells"]
    s["rows_mean"], s["rows_median"], s["rows_max"] = statistics.mean(rows), statistics.median(rows), max(rows)
    s["tables_0_data_rows"] = rows.count(0)
    s["tables_le_10_data_rows"] = sum(1 for r in rows if r <= 10)
    s["tables_100_data_rows"] = len(hundred)
    s["tables_100_data_rows_minor_planets"] = sum(1 for p in hundred if p.startswith("List_of_minor_planets"))
    s["columns_mean"], s["columns_median"], s["columns_max"] = statistics.mean(cols), statistics.median(cols), max(cols)
    s["tables_1_column"] = cols.count(1)
    s["tables_over_40_columns"] = sum(1 for c in cols if c > 40)
    s["nulls_per_table_mean"], s["nulls_per_table_median"] = statistics.mean(nulls), statistics.median(nulls)
    s["empty_per_table_mean"] = statistics.mean(empties)
    s["tables_without_nulls"] = nulls.count(0)
    shares = [n / c for n, c in zip(nulls, cells_t) if c > 0]
    s["tables_null_share_le_0_3"] = sum(1 for x in shares if x <= 0.3)
    s["tables_null_share_gt_0_5"] = sum(1 for x in shares if x > 0.5)
    per_page = list(pages.values())
    s["tables_per_page_mean"] = statistics.mean(per_page)
    s["tables_per_page_max"] = max(per_page)
    s["page_most_tables"] = top(pages, 1)[0][0]
    s["pages_with_1_table"] = per_page.count(1)
    s["tables_header_0"], s["tables_header_1"], s["tables_header_2plus"] = hdr[0], hdr[1], hdr[2]
    s["columns_blank_header"] = blank
    s["top_headers"] = top(headers, 10)
    s["distinct_mean"], s["distinct_median"], s["distinct_max"] = (
        statistics.mean(distinct), statistics.median(distinct), max(distinct))
    s["columns_0_values"] = distinct.count(0)
    s["columns_1_value"] = distinct.count(1)
    s["columns_100_values"], s["columns_100_values_minor_planets"] = hundred_values
    s["uniqueness_columns"] = len(uniq)
    s["uniqueness_mean"] = statistics.mean(uniq)
    s["columns_all_distinct"] = sum(1 for u in uniq if u == 1)
    s["columns_repetitive"] = sum(1 for u in uniq if u <= REPETITIVE_MAX)
    s["top_headers_repetitive"] = top(rep_headers, 5)
    s["columns_numeric"], s["columns_mixed"], s["columns_text"] = types["numeric"], types["mixed"], types["text"]
    s["numeric_cell_share"] = numeric / non_null_total
    freq = list(values.values())
    s["distinct_values_total"] = len(values)
    s["postings"] = sum(freq)
    s["postings_per_value_mean"] = statistics.mean(freq)
    s["values_in_1_column"] = freq.count(1)
    s["values_in_1000plus_columns"] = sum(1 for f in freq if f >= 1000)
    s["postings_of_values_1000plus"] = sum(f for f in freq if f >= 1000)
    s["value_max_columns"] = max(freq)
    s["most_frequent_value"] = top(values, 1)[0][0]
    d["dist-rows.csv"] = dist(Counter(rows))
    d["dist-columns.csv"] = dist(Counter(cols))
    d["dist-distinct.csv"] = dist(Counter(distinct))
    d["dist-tables-per-page.csv"] = dist(Counter(per_page))
    d["dist-value-frequency.csv"] = dist(Counter(freq))
    d["top-values.csv"] = top(values, 30)
    return s, d


def same(a, b):
    if isinstance(a, float) or isinstance(b, float):
        return math.isclose(a, b, rel_tol=1e-9, abs_tol=1e-12)
    return a == b


def compare_summary(exp, got, label):
    bad = 0
    for k in sorted(set(exp) | set(got)):
        if k not in got or k not in exp or not same(exp[k], got[k]):
            bad += 1
            print(f"  MISMATCH {label} {k}: expected {exp.get(k)!r}, got {got.get(k)!r}")
    return bad


def read_rows(path):
    with open(path, encoding="utf-8", newline="") as f:
        r = list(csv.reader(f))[1:]
    return [[a, int(b)] if not a.lstrip("-").isdigit() else [int(a), int(b)] for a, b in r]


def main(sample, sample_out, full_out):
    exp, dists = expected(sample)
    got = json.loads((Path(sample_out) / "summary.json").read_text(encoding="utf-8"))
    bad = compare_summary(exp, got, "sample")
    print(f"sample: {len(exp)} summary numbers compared")
    for name, rows in dists.items():
        file_rows = read_rows(Path(sample_out) / name)
        if name == "top-values.csv":  # a value may look like a number ("1"): compare as text
            rows = [[str(a), b] for a, b in rows]
            file_rows = [[str(a), b] for a, b in file_rows]
        if rows != file_rows:
            bad += 1
            print(f"  MISMATCH sample {name}: {len(rows)} expected rows, {len(file_rows)} in the file")
        else:
            print(f"sample: {name} equal ({len(rows)} rows)")

    full = json.loads((Path(full_out) / "summary.json").read_text(encoding="utf-8"))
    bad += compare_summary(ARCHIVE, {k: full.get(k) for k in ARCHIVE}, "archive")
    print(f"archive: {len(ARCHIVE)} totals compared with D1/G1")

    broken = dict(got, rows_mean=got["rows_mean"] + 0.01)
    print("self-test (one number changed on purpose, one mismatch expected):")
    if compare_summary(exp, broken, "self-test") != 1:
        bad += 1
        print("  SELF-TEST FAILED: the changed number was not caught")
    print(f"{bad} mismatches")
    return 0 if bad == 0 else 1


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    sys.exit(main(*sys.argv[1:]))
