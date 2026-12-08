"""Independent check of data/toy/expected.json (step D2).

The expected answers were computed by hand (README.md). This script recomputes them in the most
direct way, without any of the Java code: it reads the CSV files with Python's csv module,
normalizes the cells with its own copy of the rules of docs/contracts.md section 2, and for every
query compares |Q ∩ X| over all columns of the collection (brute force). It catches arithmetic
slips in the hand computation; it is not one of the oracles of D3, which are in Java.

Run from the repository root: uv run python data/toy/verify_expected.py
"""

import csv
import json
import sys
import unicodedata
from pathlib import Path

TOY = Path(__file__).resolve().parent
PLACEHOLDERS = {"-", "--", "–", "—", "?", "n/a", "none", "unknown", "tba", "tbd"}


def normalize(text):
    s = unicodedata.normalize("NFKC", text).lower()
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Cf")
    s = " ".join(s.split())
    return None if s == "" or s in PLACEHOLDERS else s


def read_columns():
    """Map column key -> (table id, set of normalized values)."""
    columns = {}
    for f in sorted(TOY.glob("*.csv")):
        with f.open(encoding="utf-8", newline="") as fh:
            lines = list(csv.reader(fh))
        width = max(len(line) for line in lines)
        for k in range(width):
            cells = [line[k] if k < len(line) else "" for line in lines[1:]]
            values = {v for v in map(normalize, cells) if v is not None}
            columns[f"{f.stem}#{k}"] = (f.stem, values)
    return columns


def search(columns, query, k, exclude):
    hits = [(key, len(query & values)) for key, (table, values) in columns.items()
            if table != exclude and query & values]
    hits.sort(key=lambda h: (-h[1], h[0]))
    return hits[:k]


def main():
    columns = read_columns()
    doc = json.loads((TOY / "expected.json").read_text(encoding="utf-8"))
    errors = 0
    for q in doc["queries"]:
        query = set(q["values"])
        if "column" in q and columns[q["column"]][1] != query:
            print(f"{q['id']}: values of {q['column']} are {sorted(columns[q['column']][1])}")
            errors += 1
        got = search(columns, query, q["k"], q["exclude"])
        want = [(e["key"], e["overlap"]) for e in q["expected"]]
        if got != want:
            print(f"{q['id']}: expected {want}\n    brute force {got}")
            errors += 1
        if "stats" in q:
            present = [v for v in query if any(v in vals for _, vals in columns.values())]
            stats = {
                "queryValues": len(query),
                "listsRead": len(present),
                "postingsRead": sum(1 for v in present for _, vals in columns.values() if v in vals),
                "candidates": sum(1 for _, vals in columns.values() if query & vals),
            }
            if stats != q["stats"]:
                print(f"{q['id']}: stats {q['stats']} but recomputed {stats}")
                errors += 1
    print(f"{len(columns)} columns in {len({t for t, _ in columns.values()})} tables, "
          f"{len(doc['queries'])} queries, {errors} mismatches")
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
