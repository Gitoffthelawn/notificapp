# Git workflow

How changes move from a working tree to `main`. `main` is squash-merged: each branch lands as one
Conventional Commit, so a branch's own commit history is for review, not for posterity.

## One concern per branch

- Branch from `main` as soon as a change has a name (`feat/...`, `fix/...`, `test/...`, `docs/...`, `build/...`).
- A branch holds one user-visible change plus the tests, specs and docs that belong to it.
- A second, unrelated change gets its own branch, even when it is small. Untangling a mixed
  working tree later means splitting hunks by hand and re-verifying every piece.
- Commit as you go (one commit per work unit). Long-lived uncommitted work is the expensive case.

## Stacked branches

Use a stack only when a change truly needs another unmerged one (for example a feature that needs a
test-fixture change). Keep the stack short.

```
main ── test/qa-fixture ── feat/alarm-silence ── feat/alarm-volume
```

- **Review** each branch against its parent, not against `main`:
  `git diff <parent>...<branch>` (the review command takes the base as an argument, see below).
- **Merge** bottom-up. After squash-merging a parent, its commits no longer exist on `main` under
  the same ids, so move the child onto `main` before merging it:

  ```bash
  git rebase --onto main <parent-branch> <child-branch>
  ```

  If the parent branch was already deleted, use its old tip id instead of its name
  (`git rev-parse <parent>` before deleting it, or find it in `git reflog`).
- After the whole stack is merged, check that nothing was lost: `main` should be identical to an
  octopus merge of the branch tips (`git diff <octopus> main` is empty).

## Before merging

Run the gates on the branch (see `CONTRIBUTING.md`): `spotlessApply`, `detekt`, `architectureCheck`,
`test`. Run the branch's affected E2E checks with `scripts/qa-e2e.sh --changed [base]`.
Use `--repeat 3` only for new or changed E2E checks. After merging, run the full suite once
on `main` per batch of merges. See [QA automation](../release/qa-automation.md).

## Validating a branch (agents)

The `validate-change` workflow (`.claude/workflows/validate-change.js`) runs the whole check in one go: gates, the
reason-first review sized to the change's risk, an adversarial pass that refutes each finding, and — when given an
emulator — the affected E2E checks once via `--changed`, with `--repeat 3` reserved for classes added or changed by the diff.
It returns a verdict, the verified findings, what was not checked,
and the next step. It never merges, pushes or opens a PR: squash-merging or `/ship` stays a human decision.
Ask Claude to "run the validate-change workflow" (optionally with `base` for a stacked branch and `emulator`).

## Reviewing a branch

`/review-pr [base]` reviews the current branch against `base` (default `origin/main`). For a stacked
branch, pass its parent: `/review-pr test/qa-fixture`.

## Recovering a mixed working tree

If unrelated changes did pile up uncommitted:

1. Back everything up first: `git stash push -u -m backup-<date>` then `git stash apply`.
2. List the concerns and assign every changed file (and, where a file mixes concerns, every hunk) to one.
3. Create the branches in dependency order, committing only their files/hunks (`git add -p`).
4. Verify: an octopus merge of the new branches must equal the backup, and each branch must pass
   the gates on its own (in a worktree; copy `local.properties` into it, it is not tracked).
