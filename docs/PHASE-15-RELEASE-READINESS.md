# Phase 15 — Integration, security baseline and deployment preparation

Phase 15 packages the cumulative application for repeatable verification and a container-based deployment rehearsal. It does not certify the system for production accounting or public internet exposure.

## Included

- Backend multi-stage container build using a Java 21 runtime and a non-root runtime account.
- Browser application container served by Nginx, with same-origin `/api/` proxying to the backend.
- Production Compose stack with PostgreSQL on a private container network; the database and backend do not publish host ports.
- Required production database and signing secrets; no working production secret is committed.
- Backend and frontend health checks.
- HTTP security headers in the backend and browser-serving proxy.
- CI workflow that runs backend verification and builds the browser application on pushes and pull requests.
- PostgreSQL custom-format backup and explicitly confirmed restore scripts.
- Release checklist covering data isolation, financial reconciliation, backups, secrets, TLS and operational testing.

## Local production-stack rehearsal

1. Create a private `.env` from `.env.example`.
2. Set a unique database password and a cryptographically random JWT secret of at least 32 bytes; use 64 or more random characters where practical.
3. Set `APP_HTTP_PORT` to a local port that is not already in use.
4. Build and start the stack with `docker compose -f compose.production.yaml up --build -d`.
5. Open `http://localhost:<APP_HTTP_PORT>` and register a disposable test shop.
6. Confirm the dashboard and selected operational screens load through the same site origin.
7. Confirm PostgreSQL and backend have no published host ports: only the browser-facing service should be reachable from the host.
8. Run `scripts/backup-postgres.sh`, verify the generated checksum, and rehearse restore only against a disposable database using `CONFIRM_RESTORE=YES`.
9. Run the release checklist before considering any live deployment.

The production Compose file is a deployment rehearsal baseline, not a complete internet-facing deployment. Put a managed TLS reverse proxy or load balancer in front of the browser service, restrict inbound traffic, configure off-host encrypted backups, and use a secret manager before public deployment.

## Authentication boundary — unresolved production blocker

The browser currently holds short-lived bearer access tokens in `sessionStorage`. This is accessible to same-origin JavaScript and therefore exposed if an XSS flaw occurs. The backend uses stateless bearer authentication and disables CSRF accordingly. Secure HttpOnly refresh-cookie rotation and CSRF protection are not implemented. Do not expose this application to untrusted public users until authentication is redesigned and independently tested.

## Verification status

The archive can be inspected and static configuration checks can be run without Docker. The CI workflow is the intended authoritative build/test path. A successful archive check does not prove that Java compilation, all migrations, integration tests, the frontend build, container startup, backup or restore succeeded. Those checks must run in an environment with Maven, Java, Node/npm and Docker available.
