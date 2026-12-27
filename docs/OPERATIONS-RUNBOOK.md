# Operations runbook

## Local environment

- Keep `.env` local and untracked.
- Use unique local database and JWT secrets.
- Keep the PostgreSQL named volume if local data must be preserved.
- Use the local profile only for development.

## Production environment

Required secrets/configuration: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`. Configure `CORS_ALLOWED_ORIGINS` with exact trusted origins. Do not expose Swagger UI or detailed actuator data in production.

## Health interpretation

- `/actuator/health`: aggregate health status.
- `/actuator/health/liveness`: process liveness; should not depend on external systems.
- `/actuator/health/readiness`: readiness includes database health.

## Logs

Every HTTP request receives an `X-Request-ID`. Include this value when reporting an issue. The same value appears in the application log pattern. Never attach credentials, tokens or personal customer data to issue reports.

## Database changes

Create a new forward-only Flyway migration for each schema change. Do not edit a migration that has already been applied to a shared environment. Back up production before applying schema changes and test restore procedures.

## Incident response

1. Record timestamp and request ID.
2. Check application logs for the request ID.
3. Check readiness and database connectivity.
4. Do not expose stack traces or secret values to end users.
5. Preserve database state before attempting data repair.
