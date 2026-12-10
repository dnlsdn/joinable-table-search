"""F4: the pool of (query, candidate) pairs to judge, and one file to fill per person.

    uv run python evaluation/build_pool.py data/work/stats index/full evaluation

For each query of evaluation/queries.csv it runs `jts query --column <key> --k 100` (raw outputs
in data/work/f4-queries/, reused if present) and ranks the 100 candidates in three ways:

  plain    MergeList as it is (E6): the first 10 by overlap;
  filter   E7a: candidates mostly numeric (numeric_share > 0.5 in jts stats) or with fewer than
           3 distinct values dropped, then the first 10 of the rest;
  jaccard  E7b: the 100 re-ranked by Jaccard = overlap / (|Q| + |X| - overlap), ties by the
           MergeList rank, then the first 10.

The pool is the union of the three top-10s. Every pair gets one judge (round robin over the
pairs shuffled with a fixed seed, so each person gets about a third of every query mix); 20% of
the pairs, drawn with the same seed, get a second judge (the next person), for Cohen's kappa.
The judges do not see which ranking found a pair, its rank or its overlap (blind judging).

The two tables of every pair are read from the table store with `jts dump`; the script
recomputes the overlap of every pair from the cells with its own normalizer
(analysis/verify_stats.py) and stops if one differs from the overlap printed by jts query.

Outputs: evaluation/pool.csv (every pair, its ranks, judges) and
evaluation/judgments/judge-<name>.csv (the pairs of that person, with the need, the two headers,
a preview of both columns, the shared values and one example of joined rows; columns
`suggestion`, `judgment` and `note` to fill).
"""
from __future__ import annotations

import csv
import importlib.util
import json
import random
import re
import subprocess
import sys
from dataclasses import dataclass, field
from pathlib import Path

K_FETCH = 100
K_TOP = 10
SEED = 42
DOUBLE_SHARE = 0.20
PEOPLE = ["daniel", "fabio", "gioia"]
MAX_NUMERIC = 0.5
MIN_DISTINCT = 3
SYSTEMS = ["plain", "filter", "jaccard"]
PREVIEW_VALUES = 8
PREVIEW_HEADERS = 10
CELL_CHARS = 40


def _load_normalize():
    path = Path(__file__).resolve().parent.parent / "analysis" / "verify_stats.py"
    spec = importlib.util.spec_from_file_location("verify_stats", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module.normalize


normalize = _load_normalize()


@dataclass(frozen=True)
class Cand:
    rank: int
    overlap: int
    size: int
    key: str
    header: str
    page: str


_VALUES = re.compile(r"^# values: (\d+) distinct")


def parse_output(text: str) -> tuple[int, list[Cand]]:
    """|Q| (the '# values: N distinct' line) and the result rows of a jts query output."""
    q_size = None
    cands = []
    header_seen = False
    for line in text.splitlines():
        if line.startswith("#"):
            m = _VALUES.match(line)
            if m:
                q_size = int(m.group(1))
            continue
        if not line.strip():
            continue
        if not header_seen:
            if line.split("\t")[0] != "rank":
                raise ValueError("expected the 'rank ...' header line, got: " + line)
            header_seen = True
            continue
        f = line.split("\t")
        cands.append(Cand(int(f[0]), int(f[1]), int(f[2]), f[3], f[4], f[5]))
    if q_size is None:
        raise ValueError("no '# values: N distinct' line in the jts query output")
    return q_size, cands


def jaccard(q_size: int, overlap: int, size: int) -> float:
    return overlap / (q_size + size - overlap)


def rank_plain(cands: list[Cand], k: int = K_TOP) -> list[Cand]:
    return sorted(cands, key=lambda c: c.rank)[:k]


def rank_filter(cands: list[Cand], info: dict[str, tuple[int, float]], k: int = K_TOP) -> list[Cand]:
    """info[key] = (distinct_values, numeric_share) from jts stats columns.csv."""
    kept = [c for c in sorted(cands, key=lambda c: c.rank)
            if info[c.key][1] <= MAX_NUMERIC and info[c.key][0] >= MIN_DISTINCT]
    return kept[:k]


def rank_jaccard(cands: list[Cand], q_size: int, k: int = K_TOP) -> list[Cand]:
    return sorted(cands, key=lambda c: (-jaccard(q_size, c.overlap, c.size), c.rank))[:k]


@dataclass
class Pair:
    pair_id: str
    query_id: str
    cand: Cand
    ranks: dict[str, int] = field(default_factory=dict)  # system -> rank in its top-10 (1-based)
    judges: list[str] = field(default_factory=list)


def pool_for_query(query_id: str, rankings: dict[str, list[Cand]]) -> list[Pair]:
    """Union of the rankings, in order of first appearance over the systems of SYSTEMS."""
    pairs: dict[str, Pair] = {}
    for system in SYSTEMS:
        for i, c in enumerate(rankings[system], start=1):
            if c.key not in pairs:
                pairs[c.key] = Pair("", query_id, c)
            pairs[c.key].ranks[system] = i
    return list(pairs.values())


def assign(pairs: list[Pair], seed: int = SEED, people: list[str] = PEOPLE,
           double_share: float = DOUBLE_SHARE) -> None:
    """One judge per pair, round robin over a seeded shuffle; a seeded 20% gets a second one."""
    rng = random.Random(seed)
    order = list(range(len(pairs)))
    rng.shuffle(order)
    for pos, i in enumerate(order):
        pairs[i].judges = [people[pos % len(people)]]
    n_double = round(double_share * len(pairs))
    doubles = list(range(len(pairs)))
    rng.shuffle(doubles)
    for i in doubles[:n_double]:
        first = people.index(pairs[i].judges[0])
        pairs[i].judges.append(people[(first + 1) % len(people)])


def values_of(cells: list[str]) -> list[str]:
    """Distinct normalized non-null values, in order of first appearance."""
    seen = {}
    for cell in cells:
        v = normalize(cell)
        if v is not None and v not in seen:
            seen[v] = None
    return list(seen)


def short(s: str) -> str:
    s = " ".join(s.split())
    return s if len(s) <= CELL_CHARS else s[:CELL_CHARS - 3] + "..."


def column(table: dict, index: int) -> dict:
    for c in table["columns"]:
        if c["index"] == index:
            return c
    raise KeyError(f"{table['id']} has no column {index}")


def other_headers(table: dict, index: int) -> str:
    hs = [short(c["header"]) or f"(col {c['index']})" for c in table["columns"] if c["index"] != index]
    more = len(hs) - PREVIEW_HEADERS
    return " | ".join(hs[:PREVIEW_HEADERS]) + (f" | ... (+{more})" if more > 0 else "")


def preview(cells: list[str]) -> str:
    distinct = []
    for cell in cells:
        s = short(cell)
        if s and s not in distinct:
            distinct.append(s)
    more = len(distinct) - PREVIEW_VALUES
    return " | ".join(distinct[:PREVIEW_VALUES]) + (f" | ... (+{more})" if more > 0 else "")


def row_text(table: dict, row: int) -> str:
    parts = []
    for c in table["columns"]:
        h = short(c["header"]) or f"col {c['index']}"
        parts.append(f"{h}={short(c['cells'][row])}")
    return "; ".join(parts)


def first_row_with(cells: list[str], value: str) -> int:
    for i, cell in enumerate(cells):
        if normalize(cell) == value:
            return i
    raise ValueError("value not in column: " + value)


JUDGE_FIELDS = ["pair_id", "query_id", "need", "q_page", "q_header", "q_values", "q_other_headers",
                "c_page", "c_header", "c_values", "c_other_headers", "shared_values",
                "example_q_row", "example_c_row", "suggestion", "judgment", "note"]
POOL_FIELDS = ["pair_id", "query_id", "stratum", "candidate", "c_page", "c_header", "overlap",
               "size", "jaccard", "rank_plain", "rank_filter", "rank_jaccard", "judges"]


def judge_row(p: Pair, need: str, qt: dict, q_index: int, ct: dict) -> dict:
    qc = column(qt, q_index)
    c_index = int(p.cand.key.split("#")[1])
    cc = column(ct, c_index)
    q_values = values_of(qc["cells"])
    c_set = set(values_of(cc["cells"]))
    shared = [v for v in q_values if v in c_set]
    if len(shared) != p.cand.overlap:
        raise AssertionError(f"{p.query_id} {p.cand.key}: overlap {len(shared)} recomputed, "
                             f"{p.cand.overlap} from jts query")
    more = len(shared) - PREVIEW_VALUES
    first = shared[0]
    return {
        "pair_id": p.pair_id, "query_id": p.query_id, "need": need,
        "q_page": qt["page"], "q_header": qc["header"], "q_values": preview(qc["cells"]),
        "q_other_headers": other_headers(qt, q_index),
        "c_page": ct["page"], "c_header": cc["header"], "c_values": preview(cc["cells"]),
        "c_other_headers": other_headers(ct, c_index),
        "shared_values": " | ".join(short(v) for v in shared[:PREVIEW_VALUES])
                         + (f" | ... (+{more})" if more > 0 else ""),
        "example_q_row": row_text(qt, first_row_with(qc["cells"], first)),
        "example_c_row": row_text(ct, first_row_with(cc["cells"], first)),
        "suggestion": "", "judgment": "", "note": "",
    }


def read_csv(path: Path) -> list[dict]:
    with open(path, encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def column_info(stats_dir: Path, keys: set[str]) -> dict[str, tuple[int, float]]:
    info = {}
    with open(stats_dir / "columns.csv", encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            if r["column_key"] in keys:
                info[r["column_key"]] = (int(r["distinct_values"]), float(r["numeric_share"] or 0))
    missing = keys - info.keys()
    if missing:
        raise KeyError(f"{len(missing)} candidates not in columns.csv, e.g. {sorted(missing)[:3]}")
    return info


def run_query(jar: Path, index_dir: Path, raw_dir: Path, key: str) -> str:
    out = raw_dir / (key.replace("#", "_") + ".txt")
    if not out.exists():
        p = subprocess.run(["java", "-Xmx3g", "-jar", str(jar), "query", str(index_dir),
                            "--column", key, "--k", str(K_FETCH)], capture_output=True, check=True)
        out.write_text(p.stdout.decode("utf-8"), encoding="utf-8")
        print(f"  queried {key}", file=sys.stderr, flush=True)
    return out.read_text(encoding="utf-8")


def main() -> None:
    if len(sys.argv) != 4:
        sys.exit("Usage: build_pool.py <statsDir> <indexDir> <evalDir>")
    stats_dir, index_dir, eval_dir = (Path(a) for a in sys.argv[1:])
    jar = Path("target") / "jts.jar"
    raw_dir = Path("data") / "work" / "f4-queries"
    raw_dir.mkdir(parents=True, exist_ok=True)

    queries = read_csv(eval_dir / "queries.csv")
    needs = {r["query_id"]: r["need"] for r in read_csv(eval_dir / "needs.csv")}
    parsed = {}
    for q in queries:
        q_size, cands = parse_output(run_query(jar, index_dir, raw_dir, q["column_key"]))
        if q_size != int(q["distinct_values"]):
            raise AssertionError(f"{q['query_id']}: |Q| {q_size} != {q['distinct_values']}")
        parsed[q["query_id"]] = (q_size, cands)

    info = column_info(stats_dir, {c.key for _, cands in parsed.values() for c in cands})
    pairs: list[Pair] = []
    for q in queries:
        q_size, cands = parsed[q["query_id"]]
        rankings = {"plain": rank_plain(cands), "filter": rank_filter(cands, info),
                    "jaccard": rank_jaccard(cands, q_size)}
        pairs += pool_for_query(q["query_id"], rankings)
    for n, p in enumerate(pairs, start=1):
        p.pair_id = f"P{n:03d}"
    assign(pairs)

    ids_file = raw_dir / "pool-tables.txt"
    tables_file = raw_dir / "pool-tables.jsonl"
    keys = [q["column_key"] for q in queries] + [p.cand.key for p in pairs]
    ids_file.write_text("\n".join(keys) + "\n", encoding="utf-8")
    subprocess.run(["java", "-Xmx3g", "-jar", str(jar), "dump", str(index_dir), str(ids_file),
                    str(tables_file)], check=True)
    tables = {}
    with open(tables_file, encoding="utf-8") as f:
        for line in f:
            t = json.loads(line)
            tables[t["id"]] = t

    by_id = {q["query_id"]: q for q in queries}
    with open(eval_dir / "pool.csv", "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, lineterminator="\n")
        w.writerow(POOL_FIELDS)
        for p in pairs:
            q_size = parsed[p.query_id][0]
            w.writerow([p.pair_id, p.query_id, by_id[p.query_id]["stratum"], p.cand.key,
                        p.cand.page, p.cand.header, p.cand.overlap, p.cand.size,
                        f"{jaccard(q_size, p.cand.overlap, p.cand.size):.4f}",
                        *(p.ranks.get(s, "") for s in SYSTEMS), "+".join(p.judges)])

    out_dir = eval_dir / "judgments"
    out_dir.mkdir(exist_ok=True)
    rows = {name: [] for name in PEOPLE}
    for p in pairs:
        q = by_id[p.query_id]
        qt_id, q_index = q["column_key"].split("#")
        row = judge_row(p, needs[p.query_id], tables[qt_id], int(q_index),
                        tables[p.cand.key.split("#")[0]])
        for name in p.judges:
            rows[name].append(row)
    for name in PEOPLE:
        with open(out_dir / f"judge-{name}.csv", "w", encoding="utf-8-sig", newline="") as f:
            w = csv.DictWriter(f, fieldnames=JUDGE_FIELDS, lineterminator="\n")
            w.writeheader()
            w.writerows(sorted(rows[name], key=lambda r: r["pair_id"]))

    doubles = sum(1 for p in pairs if len(p.judges) == 2)
    print(f"queries {len(queries)}, pairs {len(pairs)}, judged twice {doubles}, "
          + ", ".join(f"{n} {len(rows[n])}" for n in PEOPLE))
    for s in SYSTEMS:
        print(f"  {s}: {sum(1 for p in pairs if s in p.ranks)} pairs in its top-10s")
    print("overlap recomputed from the cells for every pair: equal to jts query")


if __name__ == "__main__":
    main()
