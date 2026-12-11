# joinable-table-search

Joinable table search over about 550,000 Wikipedia tables with the **MergeList** algorithm,
implemented on **Apache Lucene**. Given a column of a table (the query), it finds the k columns
of other tables that share the most distinct values with it (top-k overlap set similarity
search), that is, the tables we can join with ours to get new attributes.

Homework 5 of the course Ingegneria dei Dati (Roma Tre, prof. Paolo Merialdo), team GFD:
Gioia Buratti, Fabio Massimo di Marco, Daniel Sadun.

Online demo: https://joinable-table-search.denmarkeast.cloudapp.azure.com (how it is deployed:
`deploy/README.md`).

## Requirements

- JDK 21 or later (the Maven wrapper downloads Maven by itself)
- for the analysis and figures only: Python 3.12 with [uv](https://docs.astral.sh/uv/)

## Data

The `tables` dataset of the Mentor project (https://gitlab.com/Rm3UofA/Mentor/Datasets): one
`tar.gz` archive of 1 GB (Git LFS) containing one file, `tables.json`, of 15.3 GB with one JSON
table per line. **Do not extract it**: the reader streams it.

```bash
curl -L -o data/raw/tables.tar.gz https://gitlab.com/Rm3UofA/Mentor/Datasets/-/raw/master/tables.tar.gz
```

On Windows (PowerShell): `curl.exe -L -o data\raw\tables.tar.gz <same URL>`.
SHA-256: `50f467d250a303df9e331828ffc10ddd97807277a5b6db99b5f6c20eaf5f0fd0`.

A sample of 5,000 tables drawn uniformly at random is committed in `data/sample/`, and the
hand-made tables used for the correctness tests in `data/toy/`.

## Build and test

```bash
./mvnw -q -DskipTests package     # target/jts.jar
./mvnw -q test
```

On Windows use `.\mvnw.cmd`.

## Usage

The commands (`index`, `query`, `serve`, `stats`, experiments) are added as the project grows;
see `CLAUDE.md`, section "Commands".

## Repository layout

| Path | Content |
|---|---|
| `src/main/java/it/uniroma3/jts/` | the system: data reading, index, MergeList, interface, statistics, verification and benchmarks |
| `data/` | sample and hand-made tables (the archive stays local in `data/raw/`) |
| `analysis/`, `evaluation/` | Python: dataset statistics, effectiveness metrics, figures |
| `results/` | metrics, figures and reports of the experiments |
| `docs/` | course summary, contracts between the parts, dataset format, demo |
| `slides/` | content of the presentation (Italian) |
