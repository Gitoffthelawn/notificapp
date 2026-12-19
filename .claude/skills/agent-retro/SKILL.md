---
name: agent-retro
description: "Trigger: retro, end of iteration, lessons learned, update agent tooling. Turn session learnings into CLAUDE.md, rules, skills, docs or checks."
license: GPL-3.0
metadata:
  author: "gaferneira"
  version: "1.0"
---

## Activation Contract

Use after a long iteration — multi-branch work, a compaction, repeated corrections, or a debugging detour — or when the user asks for a retro. Offer it; do not start edits unasked.

## Hard Rules

- Propose first, edit after approval; implement on one docs branch (`docs/agent-tooling-<date>`), never on `main`.
- A learning qualifies only if it cost real time or would recur; one-off facts stay out.
- Prefer enforcement over prose: if a check can catch it, propose the check, not a sentence.
- Never grow `CLAUDE.md` with area-specific detail; it holds only always-true, short rules.
- Update or delete stale guidance you find on the way; verify every claim against the code before writing it.

## Decision Gates

| Learning is… | Home |
|---|---|
| Mechanically detectable | `architectureCheck` rule / detekt / script |
| Always true, one line, every session | `CLAUDE.md` |
| True only in one area of the code | `.claude/rules/<area>.md` (`paths:` frontmatter) |
| A multi-step procedure needed occasionally | project skill `.claude/skills/<name>/` |
| A review question from an escaped bug | `docs/guides/review-checklist.md` |
| Needed by humans too (workflow, QA, design) | `docs/` guide, linked from `CLAUDE.md` |
| The user's personal preference | auto-memory |
| Orchestration of several agents | `.claude/workflows/` |

## Execution Steps

1. Collect learnings: this session (corrections, retries, wrong assumptions, slow detours), Engram for the feature, `odd/tasks/` docs, `git log` of the iteration.
2. For each: what happened, what it cost, what would have prevented it.
3. Read the current target (`CLAUDE.md`, `.claude/rules/`, skills, `review-pr.md`, docs) to avoid duplicates and spot stale entries.
4. Place each learning with the decision table; drop the ones that do not qualify, saying why.
5. Present the plan; write it to `odd/tasks/YYYYMMDD-agent-tooling.md` once approved.
6. Implement, verify (seeded violation for a new check, gates, links resolve), commit per item.

## Output Contract

A table — learning · cost · destination · change — then dropped learnings with reasons, then one question: which items to implement.

## References

- `docs/guides/git-workflow.md` — branch and commit conventions.
- `.claude/commands/review-pr.md` — where review learnings feed.
