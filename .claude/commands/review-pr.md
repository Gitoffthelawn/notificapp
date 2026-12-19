---
description: Reason-first code review of the current branch (optional base ref for stacked branches)
---

Review the current branch as a senior Android engineer whose job is to find what will break, not to tick boxes. Base ref: `$ARGUMENTS` if given (for a stacked branch, its parent), otherwise `origin/main`. Call it `BASE`.

A finding needs a concrete failure scenario (inputs/state/timing → wrong result). Style opinions without one are at most Nitpicks.

## 1. Run the gates (in parallel with the steps below)

```bash
./gradlew spotlessCheck detekt architectureCheck test
```

A failure is a blocker. An `architectureCheck` failure names the rule and `file:line`; fix it rather than baselining it unless the change explicitly accepts the debt.

## 2. Understand the intent

```bash
git log --oneline BASE..HEAD
git diff --stat BASE...HEAD
git diff BASE...HEAD
```

Read the commit messages, the spec/doc diff (`docs/specs/`, `docs/capabilities.md`) and the tests first. Write down in a few sentences **what should be true after this change** that was not true before. If you cannot, or the code does more or less than that, that is finding #1.

## 3. Map the blast radius

For each changed symbol, find (codegraph first, then `rg`):
- its callers and consumers, including other features, workers, services and backups/exports;
- persisted state or wire formats it reads or writes (Room, DataStore, rule export, backup) — ADR 015 compatibility applies;
- the tests that cover it, and the behavior that has none.

Read every changed file in full, plus the callers that matter. Do not review from the diff alone.

## 4. Hypothesize failures, then prove or drop each one

For each changed behavior, ask how it goes wrong. Use the lenses that fit the change:

| Lens | Ask |
|---|---|
| Lifecycle | Rotation, process death, backgrounding, re-entry: does anything run twice, never, or too late? |
| Concurrency & retries | Two callers at once, a retry after partial success, cancellation mid-way? |
| Failure paths | What does the user see and what is persisted when each call fails? |
| Data over time | Rows/preferences/exports written by v1; empty, huge, malformed or unicode input? |
| Platform | Permission denied, OS version differences, Doze/background limits, OEM behavior? |
| User path | Back, cancel, double tap, accessibility, dark theme, Spanish strings? |
| Tests | Would the tests fail if the behavior broke? Do they assert outcomes, not calls? |

Prove each hypothesis by reading the code path end to end or running a targeted test. Keep it as **Confirmed** (you traced or reproduced it) or **Plausible** (depends on device/timing — say on what); drop the rest.

## 5. Sweep the checklist

Only now open `docs/guides/review-checklist.md` and go through the sections the diff touches, looking for anything steps 2–4 missed. Also check the per-area rules in `.claude/rules/` for the touched paths.

## 6. Report

1. **Gates** — pass, or each failure.
2. **Intent** — your one-paragraph statement from step 2, and whether the change achieves it.
3. **Findings** — by severity, each with `file:line`, the failure scenario, Confirmed/Plausible, and the fix:
   - **Critical**: crash, data loss or corruption, compatibility break, security/privacy leak
   - **Major**: wrong behavior on a realistic path, missing test for changed logic, missing spec/capabilities update
   - **Minor**: edge case with low impact, maintainability issue with a clear cost
   - **Nitpick**: optional
4. **Not checked** — what you did not verify (device-only behavior, E2E, paths you did not trace).
5. **Verdict** — Approved · Approved with minor comments · Changes requested (Major) · Blocked (Critical or failing gates).

## Reviewing several branches

When asked to review a set of branches (for example a stack before squash-merging, see `docs/guides/git-workflow.md`):

1. **Map the stack** — each branch's parent; review each against its parent so a child does not re-report its parent's changes.
2. **Size to risk** — read small mechanical branches yourself; give a reviewer subagent each branch with real logic, and the most capable model to branches touching concurrency, lifecycle, persistence or migrations.
3. **Brief reviewers with code, not conclusions** — branch, parent, this command; never your own suspicions, or they come back confirmed.
4. **Verify every finding yourself** before reporting it (step 4 rules).
5. **One table** — branch, verdict, confirmed findings by severity — then per-branch details. Fix findings on the branch that introduced them and rebase its children.

For the full automated pipeline (gates, parallel review, verification, optional E2E), use the `validate-change` workflow.
