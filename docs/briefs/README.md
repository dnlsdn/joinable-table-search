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

## The prompt: the same for everyone, the first time and every time

```text
Vai avanti con l'homework 5 di Ingegneria dei Dati. Il progetto è il repository GitHub dnlsdn/joinable-table-search: se sul computer non c'è già, clonalo con gh repo clone dnlsdn/joinable-table-search (chiedimi in quale cartella). Poi lavora dentro quella cartella e segui il suo CLAUDE.md.
```

It works from any Claude Code conversation. If the conversation is not opened inside the
repository folder, the session finds the folder (or clones it, asking you where) and follows
`CLAUDE.md`. It recognises who you are from your GitHub login, reads the state of the project,
the issues for you and your brief, tells you in Italian what changed, and does your **next
step**, explaining before and after.

**One message = one step.** At the end of each step the session saves everything by itself
(log, push, messages to the others) and stops, telling you what it did and what comes next. To
continue, send the same message again: in the same chat or in a new one, also right away.
Nothing is lost between chats, because everything is in the repository. When a chat gets long,
a new one costs less.

The prompt is self-contained on purpose: the first time, the session has no `CLAUDE.md` yet
(it is inside the repository it has not cloned), so the prompt itself says how to get it. After
the first session, open Claude Code directly inside the `joinable-table-search` folder (and
trust it) when you can: the briefing and the team inbox then run by themselves at every
message. The prompt stays the same.
