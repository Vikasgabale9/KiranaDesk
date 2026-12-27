# Final testing and debugging checklist — cumulative project

This checklist is for the full local verification pass after implementation work is complete. Never paste real secrets, passwords, bearer tokens, database URLs containing credentials or customer data into screenshots or support messages.

## A. Prepare the local environment

1. Install the JDK and Maven versions required by the project.
2. Ensure Docker Desktop is running.
3. Copy `.env.example` to `.env`.
4. Replace the sample database password and JWT secret. Use a random JWT secret of at least 64 characters.
5. Keep `.env` untracked and never upload it.

## B. Start the database and apply migrations

1. Start the PostgreSQL service using the supplied Compose file.
2. Wait until the database health check passes.
3. Start the application and confirm Flyway applies all 11 migrations (V1 through V11) in order.
4. Confirm Hibernate validates the resulting schema without creating or changing tables.
5. Confirm the expected identity, catalog, procurement, inventory, customer, sales, expense, cashbook and reorder-setting tables exist. The current integration test asserts 50 named tables.

Do not delete the named database volume unless you intend to erase local data.

## C. Run the automated suite

Run the complete Maven verification lifecycle from the project root. Expected coverage includes:

- Application context and both database migrations.
- Tables, indexes and database constraints.
- Successful and failed API response structures.
- Input validation and malformed request handling.
- Password hashing and password verification.
- Registration creates a user, first shop, owner membership and audit event transactionally.
- Login works with email and phone identifiers.
- Invalid credentials return a generic unauthorized response.
- Multi-shop login requires explicit shop switching.
- Current membership role is reloaded from the database.
- Employee invitation tokens are single-use, hashed at rest, expire and can be revoked.
- Employee acceptance creates an account with a password chosen by the employee.
- Password changes invalidate previously issued access tokens.
- Disabling an employee membership immediately invalidates shop access.
- Managers can add staff but cannot grant manager or owner roles.
- Staff cannot manage employees, change shop details or view audit history.
- Owners can manage shop details and employee roles.
- Owner membership cannot be disabled or changed through employee management.
- Audit history is paginated and restricted to owners/managers.
- Request ID generation, CORS, health and API documentation.

If Docker is unavailable, PostgreSQL integration tests may be skipped. A skipped integration suite is not a successful database verification; rerun it with Docker available.

## D. Verify registration and login manually

1. Register an owner with an email address, phone number, password and shop name.
2. Confirm the response contains an access token and the first shop with `OWNER` role.
3. Confirm the password is not stored as plaintext.
4. Log out by discarding the access token, then log in with the email.
5. Repeat login using the phone number.
6. Try an incorrect password and confirm the response does not reveal whether the account exists.

## E. Verify shop management

1. Retrieve the user's shop list.
2. Update the active shop's details.
3. Create a second shop as an owner.
4. Confirm the old shop token cannot access the second shop's details.
5. Switch to the second shop and confirm access works with the newly issued token.
6. Confirm a manager or staff member cannot create another shop.

## F. Verify employee management

1. Create an employee invitation and confirm the raw token is returned only once.
2. Confirm the invitation token is not stored in plaintext and expires after 48 hours.
3. Accept the invitation and confirm the employee chooses their own password.
4. Attempt to reuse or accept a revoked invitation and confirm it is rejected.
5. Change the employee password and confirm the old access token is rejected.
6. Confirm a manager can invite STAFF but cannot invite MANAGER.
7. Confirm staff cannot add employees or change employee roles.
8. Disable an employee membership and confirm their next request is rejected immediately.
9. Confirm the owner membership cannot be disabled through employee management.

## G. Verify profile and audit history

1. Update a user's display name and confirm login email/phone identifiers remain unchanged until a verified change flow exists.
2. Change the password and confirm token invalidation.
3. Review the shop audit history as owner and manager.
4. Confirm staff cannot view audit history.
5. Confirm audit records do not contain passwords or bearer tokens.

## H. Verify production configuration

In a disposable environment, start with the production profile and supply database and JWT secrets through the deployment secret manager. Confirm:

- `.env` is not imported.
- Missing or short JWT secret prevents startup.
- Swagger UI and OpenAPI endpoints are disabled.
- Detailed health information and internal error details are hidden.
- CORS only allows configured exact origins.
- HTTPS terminates correctly in the deployment environment.

Do not test production configuration against real customer data until backup and restore procedures exist.

## I. Report failures

For each failure, capture the exact failing test or endpoint, status or build error, relevant sanitized log lines, request ID, and expected versus actual behavior. Remove passwords, tokens, credentials, customer details and other secrets before sharing logs.


## Phase 6 — Supplier and procurement

See `PHASE-6-TESTING-CHECKLIST.md`. In addition, verify that accepted goods are not posted to stock until Phase 7, supplier returns create supplier credits without directly changing stock, and supplier financial data remains hidden from staff.


## Phase 15 release rehearsal

See `PHASE-15-RELEASE-READINESS.md` and `RELEASE-CHECKLIST.md`. Verify the backend container, browser container, private database network, health checks, same-origin API proxy, CI workflow, backup checksum and a restore against a disposable database. Do not treat the container topology as TLS termination or the sessionStorage bearer-token model as suitable for untrusted public users.


## Current cumulative baseline
- Database migrations: V1 through V11 (11 total).
- Backend source files: 157 at Phase 15 baseline.
- Automated test source files: 16 at Phase 15 baseline.
- Named-table assertion in the root integration test: 50.
- The frontend does not currently include a committed `package-lock.json`; dependency installation is therefore not reproducible to an exact resolved tree.
- Browser access tokens remain in `sessionStorage`; this is a known production security blocker until an independently tested HttpOnly refresh-cookie and CSRF design replaces it.
