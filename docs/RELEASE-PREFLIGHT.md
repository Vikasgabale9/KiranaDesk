# Release preflight

Run from the repository root:

```bash
chmod +x scripts/release-preflight.sh
scripts/release-preflight.sh
```

The gate checks the installed Java 21, Maven, Node.js, npm and Docker tooling; required release configuration files; the production environment; and the production Compose model using Docker Compose's own parser (`docker compose ... config --quiet`). It also retains the existing browser-token storage release blocker.

## Flyway inventory rules

The script discovers regular files in `src/main/resources/db/migration/`; it does not compare against a hardcoded total. Every file must match `V<positive integer>__<Description>.sql`, with a capital `V`, no leading zero, and an alphanumeric/underscore description beginning with a letter. Versions must be unique and contiguous from V1 to the highest version. A missing version, duplicate version, or malformed filename blocks the release. The displayed count is informational and comes from the discovered inventory.

**Do not edit or rename migrations that have already been applied to any shared or production database.** Fixes to an applied schema must be delivered as a new, higher-numbered migration. This preflight change does not modify any migration SQL file.

## Required production environment

Provide these values through exported environment variables or the root `.env` file:

- `DB_USERNAME`
- `DB_PASSWORD`
- `JWT_SECRET` (at least 32 characters)

The script reads `.env` as data; it does not source/execute it. Replace sample/placeholder values before release. `DB_NAME`, `JWT_ISSUER`, `JWT_ACCESS_TOKEN_TTL_SECONDS`, pool settings and `APP_HTTP_PORT` retain the defaults defined by `compose.production.yaml` when omitted.

The Compose check requires Docker Compose. To see its detailed parser/interpolation output, run:

```bash
docker compose --env-file .env -f compose.production.yaml config
```

## Regression tests

The black-box tests create isolated temporary project fixtures and never connect to a database or modify the repository's Flyway SQL files:

```bash
python3 scripts/tests/test_release_preflight.py
```

Covered cases: valid 12-file sequential inventory, a missing version, duplicate version, invalid filename, and missing required production environment variable. The test harness stubs Docker Compose parsing; run the actual preflight on a host with Docker Compose to validate the real production Compose file.

Any failed check returns a non-zero exit status (2). Backup and restore operations remain separate and are not run by preflight.
