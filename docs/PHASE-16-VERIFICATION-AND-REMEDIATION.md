# Phase 16 — Final verification and remediation report

## Scope

This phase audits the cumulative Phase 15 archive, corrects stale verification documentation, and adds a repeatable preflight gate. It does not claim production certification.

## Remediations completed

- Updated the cumulative manifest to identify Phase 16 as the archive endpoint.
- Corrected the final test checklist: the project contains 11 migrations, not the original two-migration foundation baseline.
- Documented the current 50-table assertion and current test-source baseline.
- Added `scripts/release-preflight.sh` to check required tool availability, migration count, frontend lockfile, environment-file presence and the known browser-token storage blocker.

## Checks actually executed in the build environment

| Check | Result | Evidence |
|---|---|---|
| Phase 15 input archive | Passed | ZIP test reported no errors |
| Java runtime | Passed | Java 21.0.12 detected |
| Node runtime | Passed | Node 22.16.0 detected |
| npm runtime | Passed | npm 10.9.2 detected |
| Migration inventory | Passed | 11 migration files found |
| Backend test inventory | Inspected | 16 test source files present |
| Backend source inventory | Inspected | 157 Java source files present |
| Frontend dependency installation | Blocked | Network install timed out; offline cache lacks Vite plugin package |
| Maven build/tests | Blocked | Maven executable is not installed |
| Docker/PostgreSQL tests | Blocked | Docker executable is not installed |
| Browser production build | Blocked | Dependencies could not be installed |
| Backup/restore rehearsal | Not run | Requires running PostgreSQL container |

## Release blockers that remain

1. Browser access tokens are held in `sessionStorage`. This is exposed to same-origin JavaScript and is not an acceptable final design for an internet-facing application with customer and financial records. Implement and independently test short-lived access tokens, HttpOnly Secure refresh-cookie rotation, CSRF defenses, logout/revocation and token theft handling before public release.
2. `frontend/package-lock.json` is absent. Generate and commit it in a network-enabled environment, then change CI installation to `npm ci`.
3. Backend compile and database-backed tests must pass on Java 21 with Maven and Docker available.
4. Frontend production build must pass from a clean install.
5. Production container startup, health checks, TLS termination, secret injection, encrypted off-site backup and a real restore rehearsal remain unverified.
6. Reconcile sales, returns, stock quantities, FIFO cost layers, customer balances, supplier balances, cashbook and profit/loss against controlled test transactions before real shop data is entered.

## Running the preflight

Run `scripts/release-preflight.sh` from the project root. A blocked result is expected in environments missing Maven, Docker or the frontend lockfile, or while sessionStorage token storage remains. The script is a gate, not a substitute for the actual test suites.

## Honest release status

**Not production-ready.** The cumulative archive is structurally intact and the documented static checks passed, but full builds, database integration tests, browser build, deployment rehearsal and restore tests have not been executed. Do not expose the application publicly or use it as the authoritative record for live shop finances until the listed blockers are resolved.
