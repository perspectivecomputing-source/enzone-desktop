# AGent

Source of truth and diary for managing the agent and apps in this workspace.

## Layout

| Path | Purpose |
|------|---------|
| `architecture.md` | System design — modules, packages, plugin model |
| `Additions.md` | Dated features / changes added in this fork |
| `bugs.md` | Issues faced and fixes (especially “not working” reports) |
| `agent/` | Agent rules, context, decisions, and operating notes |
| `apps/` | App inventory, status, and ownership |
| `diary/` | Chronological log of work, decisions, and incidents |

## How to use

1. **Before work** — skim `architecture.md`, `apps/`, and the latest `diary/` entry.
2. **During work** — record decisions in `agent/` or the day’s diary entry.
3. **After adding a feature** — append a dated entry to `Additions.md`.
4. **After a failure / “not working”** — log symptom + fix in `bugs.md`.
5. **After work** — append a short diary note: what changed, why, and what’s next.

## Conventions

- Prefer short, dated diary entries (`YYYY-MM-DD.md`).
- Keep app status in `apps/` — one file per app or a single inventory if few apps.
- Put durable agent guidance in `agent/` so it survives chat context loss.
- Keep `Additions.md` and `bugs.md` current when features land or bugs are fixed.
- This folder is the canonical reference; chat is ephemeral.
