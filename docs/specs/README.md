# Behavior Specs

`docs/specs/<area>/spec.md` describes **what the app does today**, one file per feature area. These are living documents: they always match `main`, and they are the source of truth for intended behavior when code and spec disagree.

They are plain markdown, not tied to any tool. Humans, AI agents, and reviewers read the same files.

## How specs and changes relate

| Concern | Where it lives | Lifetime |
|---------|----------------|----------|
| Current, intended behavior | `docs/specs/<area>/spec.md` | Permanent, edited in place |
| How one change gets built (plan, tasks, log) | `odd/tasks/YYYYMMDD-<feature>.md` (gitignored, local) | Ends with the change |
| Why an architectural choice was made | `docs/adr/` | Permanent, append-only |
| User-facing feature map | `docs/capabilities.md` | Permanent, edited in place |

There are no delta specs and no archive step. **A PR that changes behavior updates the affected `spec.md` in the same PR.** Reviewers check that the spec diff matches the code diff. Git history is the change log.

Maintainers plan larger changes with Organic Driven Development (ODD): a local task document in `odd/tasks/` that lists the specs touched. Contributors don't have to use it. A clear issue is enough, and a maintainer will update the spec.

## Format

```markdown
# <area> Specification

## Purpose

One paragraph: what this area covers and what it deliberately does not.

## Requirements

### Requirement: <name>
The system SHALL ... (one testable rule; use WHEN/IF for conditions).

#### Scenario: <name>
- **GIVEN** <initial state>
- **WHEN** <user action or system event>
- **THEN** <observable outcome>
- **AND** <additional outcome>
```

Guidelines:

- **Specify behavior that isn't obvious from the code**: edge cases, invariants, and things that must stay true. Leave implementation detail out unless it is the contract (for example, live match and backtest must agree).
- **Every requirement gets at least one scenario**, and every scenario should map to a test.
- **Add a new area** for a separate user journey or capability. Split an area into numbered files (`001-*.md`) once it gets hard to scan.
- **Delete requirements** when the behavior goes away. Don't leave "removed" notes; git keeps the history.
