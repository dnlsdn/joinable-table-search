"""Independent check of the Java reader on real data (step D1).

Reads the original archive again with Python's tarfile + json (no code shared with the Java
reader), rebuilds every table of the sample from the rules of docs/dataset-format.md, and
compares id, page, rows, headerRows, keyColumn, headers and cells with the sample file.

    uv run python data/sample/verify_sample.py data/raw/tables.tar.gz data/sample/tables-sample.jsonl.gz
"""
import gzip
import json
import sys
import tarfile


def rebuild(t):
    md = t["maxDimensions"]
    rows, cols = md["row"] + 1, md["column"] + 1
    grid = {}
    for c in t["cells"]:
        co = c["Coordinates"]
        rows, cols = max(rows, co["row"] + 1), max(cols, co["column"] + 1)
        grid.setdefault((co["row"], co["column"]), (c["isHeader"] in (True, "true"), c["cleanedText"] or ""))
    header_rows = 0
    while header_rows < rows and cols > 0 and all(
            (header_rows, k) in grid and grid[(header_rows, k)][0] for k in range(cols)):
        header_rows += 1
    columns, seen, whole = [], set(), []
    for k in range(cols):
        parts = []
        for r in range(header_rows):
            s = grid[(r, k)][1].strip()
            if s and (not parts or parts[-1] != s):
                parts.append(s)
        header = " / ".join(parts)
        cells = [grid[(r, k)][1] if (r, k) in grid else "" for r in range(header_rows, rows)]
        whole.append((header, cells))
        if (header, tuple(cells)) in seen:
            continue
        seen.add((header, tuple(cells)))
        columns.append({"index": len(columns), "header": header, "cells": cells})
    # issue #11: the key is the first kept column equal to the original key column, else -1
    key = t.get("keyColumn", -1)
    key = next((c["index"] for c in columns if 0 <= key < cols
                and (c["header"], c["cells"]) == whole[key]), -1)
    return {"id": t["_id"]["$oid"], "page": t["referenceContext"], "rows": rows,
            "headerRows": header_rows, "keyColumn": key, "columns": columns}


def main(archive, sample):
    with gzip.open(sample, "rt", encoding="utf-8") as f:
        expected = [json.loads(line) for line in f]
    by_id = {t["id"]: t for t in expected}
    assert len(by_id) == len(expected), "duplicate ids in the sample"
    order, mismatches = [], 0
    with tarfile.open(archive, "r|gz") as tf:
        for member in tf:
            if not member.isfile() or not member.name.endswith(".json") or "/._" in "/" + member.name:
                continue
            for line in tf.extractfile(member):
                oid = line[16:40].decode()
                if oid in by_id:
                    order.append(oid)
                    if rebuild(json.loads(line)) != by_id[oid]:
                        mismatches += 1
                        print("MISMATCH", oid)
    assert order == [t["id"] for t in expected], "sample not in archive order or tables missing"
    print(f"{len(order)} sample tables rebuilt independently from the archive, {mismatches} mismatches")
    assert mismatches == 0


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
