"""Independent check of `jts stats` (step F1) on the sample.

Recomputes tables.csv, columns.csv and values.csv from the sample file with plain Python (json,
unicodedata, csv): no code shared with the Java exporter, the Java reader or the Java normalizer.
The rules are re-implemented from their written definitions (docs/contracts.md sections 2 and 5),
then every row is compared with the files written by Java.

    uv run python analysis/verify_stats.py data/sample/tables-sample.jsonl.gz data/work/stats-sample

Exit code 0 and "0 mismatches" when everything agrees.
"""
import csv
import gzip
import json
import sys
import unicodedata
from collections import Counter
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path

PLACEHOLDERS = {"-", "--", "–", "—", "?", "n/a", "none", "unknown", "tba", "tbd"}


def strip_sizes(s):
    """Copied from data/toy/verify_expected.py (issue #12). Image size markers of icons (issue
    #6), scanned by hand (the Java side uses a regex):
    <digits>x<digits>px anywhere; x<digits>px and <digits>px only when the character before is
    not a letter or digit; <digits>px also only when the character after is not one."""
    digits = "0123456789"

    def run(i):  # end of the run of ASCII digits starting at i
        while i < len(s) and s[i] in digits:
            i += 1
        return i

    def free(i):  # position i is outside s or not a letter/digit
        return i < 0 or i >= len(s) or not s[i].isalnum()

    out, i = [], 0
    while i < len(s):
        end = None
        if s[i] in digits:
            j = run(i)
            if j < len(s) and s[j] in "x\u00d7" and run(j + 1) > j + 1 and s.startswith("px", run(j + 1)):
                end = run(j + 1) + 2
            elif free(i - 1) and s.startswith("px", j) and free(j + 2):
                end = j + 2
        elif s[i] in "x\u00d7" and free(i - 1) and run(i + 1) > i + 1 and s.startswith("px", run(i + 1)):
            end = run(i + 1) + 2
        if end is None:
            out.append(s[i])
            i += 1
        else:
            i = end
    return "".join(out)


def normalize(text):
    """contracts.md section 2: NFKC, lower case, drop format chars, collapse spaces,
    strip icon size markers (rule 3, issue #12), nulls."""
    s = unicodedata.normalize("NFKC", text).lower()
    s = "".join(ch for ch in s if unicodedata.category(ch) != "Cf")
    s = " ".join(s.split())
    if "px" in s:
        s = " ".join(strip_sizes(s).split())
    return None if s == "" or s in PLACEHOLDERS else s


def digits(s):
    return s.isascii() and s.isdigit()


def is_number(v):
    """contracts.md section 5, written as a hand parser (the Java side uses a regex):
    optional sign, digits (plain, or groups of 3 split by ',' or ' ' after 1-3 digits),
    optional '.digits', optional '%'; at least one digit."""
    if v and v[0] in "+-−":
        v = v[1:]
    if v.endswith("%"):
        v = v[:-1]
    whole, dot, frac = v.partition(".")
    if dot and not digits(frac):
        return False
    if not whole:
        return bool(frac)
    if digits(whole):
        return True
    for sep in ", ":
        groups = whole.split(sep)
        if len(groups) > 1 and 1 <= len(groups[0]) <= 3 and all(
                digits(g) for g in groups) and all(len(g) == 3 for g in groups[1:]):
            return True
    return False


def share4(num, den):
    """num/den with 4 decimals, halves rounded up (contracts.md section 5), computed exactly."""
    return str((Decimal(num) / Decimal(den)).quantize(Decimal("0.0001"), rounding=ROUND_HALF_UP))


def expected(sample):
    tables, columns, values = [], [], Counter()
    with gzip.open(sample, "rt", encoding="utf-8") as f:
        for line in f:
            t = json.loads(line)
            cells = empty = nulls = 0
            for c in t["columns"]:
                vals = [normalize(x) for x in c["cells"]]
                non_null = [v for v in vals if v is not None]
                e = sum(1 for x in c["cells"] if x == "")
                n = len(vals) - len(non_null)
                share = "" if not non_null else share4(sum(map(is_number, non_null)), len(non_null))
                distinct = set(non_null)
                values.update(distinct)
                columns.append([f"{t['id']}#{c['index']}", t["id"], str(c["index"]), c["header"],
                                str(len(vals)), str(e), str(n), str(len(distinct)), share])
                cells, empty, nulls = cells + len(vals), empty + e, nulls + n
            data_rows = t["rows"] - t["headerRows"]
            tables.append([t["id"], t["page"], str(t["rows"]), str(t["headerRows"]), str(data_rows),
                           str(len(t["columns"])), str(cells), str(empty), str(nulls),
                           str(t["keyColumn"])])
    vrows = [[v, str(n)] for v, n in sorted(values.items(), key=lambda kv: (-kv[1], kv[0]))]
    return tables, columns, vrows


def read(path):
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.reader(f))[1:]


def compare(name, exp, got):
    bad = 0
    if len(exp) != len(got):
        print(f"{name}: {len(exp)} rows expected, {len(got)} written")
        bad += 1
    for i, (e, g) in enumerate(zip(exp, got)):
        if e != g:
            bad += 1
            if bad <= 5:
                print(f"{name} row {i + 1}:\n  expected {e}\n  written  {g}")
    print(f"{name}: {len(got)} rows, {bad} mismatches")
    return bad


def main(sample, outdir):
    tables, columns, vrows = expected(sample)
    out = Path(outdir)
    bad = compare("tables.csv", tables, read(out / "tables.csv"))
    bad += compare("columns.csv", columns, read(out / "columns.csv"))
    if (out / "values.csv").exists():
        # Python's sort compares code points, Java's String.compareTo UTF-16 units: ties of
        # equal count may differ in order only for characters above U+FFFF, so compare as sets
        # inside each count, and the sequence of counts exactly.
        got = read(out / "values.csv")
        bad += compare("values.csv (counts)", [r[1] for r in vrows], [r[1] for r in got])
        bad += 0 if sorted(map(tuple, vrows)) == sorted(map(tuple, got)) else 1
    print(f"total: {bad} mismatches")
    return 1 if bad else 0


def self_test():
    assert normalize("  ROMA  ") == "roma"
    assert normalize("La​ Spezia") == "la spezia"
    assert normalize("23x15px Spain") == "spain"
    assert normalize("23x15px United Kingdom 23x15px United States") == "united kingdom united states"
    assert normalize("20px") is None and normalize("100px wide") == "wide"
    assert normalize("N/A") is None and normalize("") is None and normalize(" — ") is None
    for v in ["0", "1990", "-3", "+3", "−3", "3.14", ".5", "1,000", "12,345,678", "1 000",
              "45%", "2.5%"]:
        assert is_number(v), v
    for v in ["", "-", "%", ".", "a12", "12 may 1990", "1990-1991", "1,00", "3.", "1.2.3",
              "no. 5", "12th", "1234,567"]:
        assert not is_number(v), v
    assert share4(29, 32) == "0.9063" and share4(1, 3) == "0.3333" and share4(0, 5) == "0.0000"


if __name__ == "__main__":
    self_test()
    sys.exit(main(sys.argv[1], sys.argv[2]))
