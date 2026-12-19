---
paths:
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/data/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/core/rulesharing/**"
  - "app/src/main/kotlin/dev/gaferneira/notificapp/domain/**"
  - "app/schemas/**"
---

# Data layer

- Repository interface in `domain/repository`, `internal` impl in `core/data/repository` (ADR 005). Return `Result<T>` and map failures to `core/common/Failure.kt` (ADR 006); never throw to ViewModels. Reactive via Flow (`.catch {}` and `.flowOn(io)` before crossing the boundary); Paging3 for large lists. Log with Timber; handle malformed notifications and invalid rules gracefully.
- Compatibility (ADR 015), details:
  - **Room**: a change to `core/data/local/entity/` bumps the schema version and ships an `@AutoMigration` or a hand-written `Migration` tested in `DatabaseMigrationTest`. Prefer additive changes. `fallbackToDestructiveMigration` only in debug (`DatabaseModule` gates it on `BuildConfig.DEBUG`). Commit the exported schema under `app/schemas/`.
  - **DAOs**: `@Upsert`, never `OnConflictStrategy.REPLACE` on parent tables (it cascades deletes into child rows).
  - **Rule wire format** (`core/rulesharing/RuleJsonCodec`, `docs/rule-format.md`): evolve `RuleExportDto` additively; a breaking change needs a schema version bump plus an importer for the old version. `app/src/test/resources/rule-export-v1.json` must keep passing.
  - **Backups**: backup v1 (`app/src/test/resources/frozen/backup-v1/`, `FrozenBackupRestoreTest`) must keep restoring. New preferences are included in backups and overwritten on restore — confirm that is intended.
  - **Condition payload**: rewrites of `Rule`, `RuleCondition` are fine internally, but `rule_conditions.payload` must keep decoding rows from earlier versions (`FrozenStoragePayloadTest`). New condition families need no Room migration.
- Privacy: the database is SQLCipher-encrypted (passphrase generated once, held by an Android KeyStore AES-GCM key).
