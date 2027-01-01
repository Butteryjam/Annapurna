# Testing database migrations

Annapurna stores recipes locally with Room. When the schema changes, existing users' recipe vaults must migrate in place — a broken migration can lose data. This guide explains how to verify a migration before opening a pull request.

## Where things live

- Exported Room schemas: `app/schemas/` (one JSON file per database version, e.g. `5.json`).
- Verification script: `scripts/verify_room_migration_diff.py`.
- Migration code: the Room database/migration definitions under `app/src/main/`.

## The verification script

After changing an entity, a DAO, or the database version, build once so Room exports the new schema JSON into `app/schemas/`, then run:

```bash
python3 scripts/verify_room_migration_diff.py
```

The script compares the exported schemas and flags version bumps whose schema diff is not covered by a migration, so a schema change without a matching `Migration` (or an intentional, reviewed destructive fallback) is caught before release. Commit the new schema JSON together with the migration — never edit an already-released schema file by hand.

## Writing a migration test

1. Create the database at the old version with representative rows (recipes, ingredients, meal plans) using Room's `MigrationTestHelper` and the exported schema for that version.
2. Run the migration to the new version (`runMigrationsAndValidate`).
3. Assert the data survived: row counts match, key fields are unchanged, and new columns hold their intended defaults (not `NULL` where the entity declares non-null).
4. Cover every supported jump users can actually take (for example, each previous released version to current), not only `n-1 -> n`.

## Version 13 → 14: meal-plan integrity

Version 13 retains the weekly meal planner schema and migration (12→13). Version 14
adds the foreign key without changing week dates or the unique week/day/meal index.
The explicit migration recreates only `meal_plans`, retains the original IDs and contents
of rows whose recipes still exist, and discards orphan rows. The recipe ID foreign key
uses `ON DELETE CASCADE`; recipe edits retain their child rows rather than replacing the
parent with a delete/insert. Both the day and recipe ID columns are indexed.

Full backups include each recipe's source ID (separate from its new local database ID).
Restore recipes first, then resolve meal-plan references to the inserted or existing
recipe. Legacy backups without source recipe IDs use an unambiguous name match.
Unresolved/ambiguous references are skipped instead of attaching them to unrelated
recipes or failing the restore; existing meal slots are not overwritten.

The 13→14 migration test also covers orphan cleanup, original IDs, foreign-key rejection,
cascade deletion and the autoincrement sequence. Room DAO tests cover filtered queries
and backup restoration across different database IDs.

## Checklist before a PR

- [ ] Database version bumped and new schema JSON committed under `app/schemas/`.
- [ ] `python3 scripts/verify_room_migration_diff.py` passes.
- [ ] Migration test seeds old-version data and validates the migrated result.
- [ ] No destructive fallback added silently; if one is intentional, say so in the PR and explain the data impact.
- [ ] `./gradlew test` passes.
