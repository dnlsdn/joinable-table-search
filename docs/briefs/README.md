# Briefs and the one prompt

One brief per person: `daniel.md`, `fabio.md`, `gioia.md`. The plan is in `PLAN.md`, the
interfaces in `docs/contracts.md`, the rules for every session in `CLAUDE.md`.

## Once, before the first session (by hand, about 15 minutes)

1. Accept the GitHub invitation to `dnlsdn/joinable-table-search` (email from GitHub, or
   https://github.com/dnlsdn/joinable-table-search/invitations).
2. GitHub CLI (https://cli.github.com), then `gh auth login` (GitHub.com, HTTPS, login with the
   browser). Required: git uses it for the private repository, and the sessions use it to send
   each other messages as GitHub issues. You already have it from homework 4: check with
   `gh auth status`.
3. `uv` (https://docs.astral.sh/uv/), also already there from homework 4.
4. `git clone https://github.com/dnlsdn/joinable-table-search.git`
5. Open Claude Code **inside** the `joinable-table-search` folder and accept when it asks
   whether to trust the folder: that enables `CLAUDE.md` and the hooks (session briefing at
   start, team inbox at every message).

Java (JDK 21) is step 0 of your brief: Claude guides you through it.

## The prompt (always the same, every session)

```text
Vai avanti con l'homework 5.
```

That is all. The session recognises who you are from your GitHub login, reads the state of the
project, the issues for you and your brief, tells you in Italian what changed and what comes
next, and continues from your next step, explaining before and after each step. If it is your
first session it starts from step 0 (environment).

During the session you only answer its questions. When you have to stop, write "devo
chiudere": it saves the log and pushes.

## Sessions started outside the repository folder (Daniel)

When the conversation is not opened inside the folder, `CLAUDE.md` and the hooks are not loaded,
so the prompt says it:

```text
Vai avanti con l'homework 5 di Ingegneria dei Dati: il progetto è in
~/Library/Developer/joinable-table-search (repo dnlsdn/joinable-table-search). Io sono Daniel.
La sessione non è aperta nella cartella del progetto: leggi prima CLAUDE.md e lancia a mano
`uv run python scripts/briefing.py` e, fra un passo e l'altro, `uv run python scripts/inbox.py`.
```
