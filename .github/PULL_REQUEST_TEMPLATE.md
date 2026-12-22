## What does this PR do?

<!-- Short description. Link any related issues: Fixes #123, Closes #456 -->

## Type of change

- [ ] Bug fix
- [ ] New feature
- [ ] Refactor / tech debt
- [ ] Documentation
- [ ] New extraction method or condition operator

## Testing

- [ ] Unit tests added or updated for new logic
- [ ] Tested manually in the app (if UI or behavior change)
- [ ] Ran the affected E2E checks on an emulator with `scripts/qa-e2e.sh --changed [base]`, using `--repeat 3` only for new or changed checks (see `docs/release/qa-automation.md`)
- [ ] After merging, run the full E2E suite once on `main` for this batch of merges

## Compatibility

v1 is public, so installed users have real data and exported rules (ADR 015, `docs/adr/015-database-evolution-policy.md`).

- [ ] No Room entity change, or the schema version is bumped and a tested migration ships with it
- [ ] Rule exports, backups and stored condition payloads written by v1 still import, restore and decode (frozen fixtures under `app/src/test/resources/`)

## Docs

- [ ] Updated the affected `docs/specs/<area>/spec.md` if this changes behavior
- [ ] Updated `docs/capabilities.md` if this changes what the app can do (new actions, extraction methods, conditions, or screens)
- [ ] Updated `docs/ARCHITECTURE.md` or added an ADR if this changes how things work under the hood

---

**Before submitting:** run `./gradlew spotlessApply detekt architectureCheck test` (CI runs the same checks). If you changed `androidTest`, also run `./gradlew compileDebugAndroidTestKotlin`. Thanks for contributing! 🚀
