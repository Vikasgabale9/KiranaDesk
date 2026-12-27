# Phase 3 — Backend foundation completion record

## Included scope

1. Project initialization and modular package layout.
2. PostgreSQL and Flyway baseline.
3. Identity and shop table migration.
4. Local and production configuration separation.
5. Common response envelopes, exception handling and validation mapping.
6. Stateless JWT security foundation, BCrypt encoder, role authorities and shop-scope guard.
7. Request correlation, operational health endpoints and OpenAPI documentation.
8. Unit and integration test coverage.
9. Final source/configuration audit and operational documentation.

## Explicitly not included

- Registration, login, refresh-token and logout endpoints.
- User/shop CRUD operations.
- Business modules such as catalog, suppliers, inventory, billing and finance.
- Frontend application.
- Production deployment and real backup infrastructure.

These are intentionally assigned to later phases.

## Security boundary

A JWT is trusted only after signature, issuer and expiry validation. A token's roles and active shop ID are trusted because only server-side identity code is allowed to issue it after checking the user's status and shop membership. The future identity module must enforce this issuance precondition. Every shop-owned use case must invoke `ShopScopeGuard` and every query must include the active shop ID.

## Final acceptance checklist

- [ ] `mvn clean verify` completes successfully.
- [ ] Unit tests pass.
- [ ] PostgreSQL Testcontainers integration tests pass.
- [ ] Flyway V1 applies to a clean database.
- [ ] Hibernate schema validation succeeds.
- [ ] Missing/invalid bearer token returns 401 JSON.
- [ ] Authenticated request receives the expected role authorities.
- [ ] Shop-scope guard rejects missing or mismatched shop context.
- [ ] Request ID is returned and present in application logs.
- [ ] Health/readiness endpoints respond correctly.
- [ ] Swagger UI works locally and is disabled in production.
- [ ] Production configuration does not import local `.env`.
- [ ] No secrets are committed.
