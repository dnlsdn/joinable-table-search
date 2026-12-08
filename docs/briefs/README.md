# Briefs and the one prompt

One brief per person: `daniel.md`, `fabio.md`, `gioia.md`. The plan is in `PLAN.md`, the
interfaces in `docs/contracts.md`, the rules for every session in `CLAUDE.md`.

## Once, by hand (two minutes)

1. Accept the GitHub invitation to `dnlsdn/joinable-table-search` (email from GitHub, or
   https://github.com/dnlsdn/joinable-table-search/invitations).
2. Check that GitHub CLI is still logged in: `gh auth status` (you set it up for homework 4; if
   not, `gh auth login`, GitHub.com, HTTPS, login with the browser).

Everything else (cloning the repository, Java, uv) is done by the session itself, asking you
when needed.

## Prompt 1: the first session only

```text
Primo avvio dell'homework 5 di Ingegneria dei Dati, che faccio in gruppo con Daniel, Gioia e Fabio. Il progetto è il repository GitHub dnlsdn/joinable-table-search (ho già accettato l'invito). Clonalo con gh repo clone dnlsdn/joinable-table-search, chiedendomi prima in quale cartella. Poi lavora dentro quella cartella: leggi il suo CLAUDE.md e seguilo, partendo dallo step 0 del mio brief.
```

The session clones the repository, reads `CLAUDE.md`, recognises who you are from your GitHub
login and does step 0 (environment: Java, uv, disk). At the end it tells you to open the next
conversations directly inside the `joinable-table-search` folder.

## Prompt 2: every following session

```text
Vai avanti con l'homework 5 di Ingegneria dei Dati (repository dnlsdn/joinable-table-search).
```

Best sent from a Claude Code conversation opened inside the `joinable-table-search` folder
(trusted): the briefing and the team inbox then run by themselves. From anywhere else it still
works: the session finds the folder and follows `CLAUDE.md`.

**One message = one step.** The session reads the state of the project and the issues for you,
tells you in Italian what changed, does your next step explaining before and after, saves
everything by itself (log, push, messages to the others) and stops. To continue, send prompt 2
again: in the same chat or in a new one, also right away. Nothing is lost between chats,
because everything is in the repository. When a chat gets long, a new one costs less.

If your step waits for someone else's step, the session sees it by itself (the briefing says
`WAITS FOR`) and prepares what it can meanwhile. When GitHub notifies you of an issue assigned
to you, send prompt 2.
