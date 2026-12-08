# State

What is true now. Messages go in GitHub issues, not here. Rules for writing here: CLAUDE.md,
"Before every push".

## Current state

| Part | Owner | State |
|---|---|---|
| Data, correctness, efficiency, deck | Daniel | kit pushed (8 Dec); next: D1 |
| System: index, MergeList, demo | Gioia | not started; next: step 0, then G1 after D1 |
| Dataset statistics, effectiveness | Fabio | not started; next: step 0, then F1 after D1 |

## Contract changes

None yet.

## Log

Newest first. Older entries move to `docs/log-archive.md` when this file passes ~300 lines.

### 8 Dec 2026, Daniel: repository and team kit

Repository created with the plan (`PLAN.md`), the course summary (`docs/course.md`), the
contracts (`docs/contracts.md`), the three briefs (`docs/briefs/`), the session scripts and
hooks, and the Java skeleton (Maven wrapper, Java 21, Lucene 10.6.1, Jackson, commons-compress,
JUnit 5) with the contract classes in `it.uniroma3.jts.model` and `.search`. Python (uv) is
only for analysis and figures. Roles rotate with respect to homework 4: Gioia builds the system,
Fabio does the dataset and effectiveness, Daniel correctness and efficiency.

Facts about the data found while planning: the archive is one file, `tables.json`, 15.3 GB
uncompressed (never extract it); one JSON table per line; cells carry `Coordinates`,
`isHeader`, `type` (WIKILINK, TEXT, EMPTY, NUMERIC, HEADER, DATE, LIST) and `cleanedText`; about
4% of the first 3,000 tables have grid holes (fewer cells than rows x columns);
`headersCleaned` is sorted alphabetically, not in column order, and is missing in some tables.
D1 documents all of it in `docs/dataset-format.md`.

Next: D1 (reader and sample), then an issue for Gioia and Fabio.
