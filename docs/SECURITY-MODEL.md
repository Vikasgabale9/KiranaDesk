# Security model — Phase 4

## Request authentication

Business API requests use `Authorization: Bearer <access-token>`. Access tokens are signed with an HMAC key loaded from `JWT_SECRET`, include an issuer, subject, active shop identifier when selected, token version, issued-at time and expiry. Tokens are short-lived. Password changes increment the user's token version, immediately invalidating previously issued access tokens. After upgrading from the earlier foundation, users must log in again because older access tokens do not contain the token-version claim.

## Current authorization state

The role embedded in a token is not treated as authoritative. For every request with an active shop context, the authentication filter reloads the user and active shop membership from the database and derives the current role from that membership. Disabled memberships, disabled accounts, inactive shops and stale token versions are rejected. This makes employee disablement and role changes effective on the next request instead of waiting for token expiry.

Method security protects role-sensitive controller operations. The application service layer independently checks the actor's active membership, selected shop context and role for sensitive operations. A shop identifier supplied in a URL is never sufficient to authorize access.

## Roles

- `OWNER`: shop profile, employee roles, employee status, shop deactivation and audit history.
- `MANAGER`: shop profile, employee onboarding for `STAFF`, staff status and audit history.
- `STAFF`: ordinary membership and shop information access; cannot add employees, change roles, deactivate the shop or view audit history.

Owner transfer and creation of additional owner memberships are intentionally not supported in this phase.

## Shop isolation

A selected shop ID is carried in the signed token. Every shop-specific use case compares the requested shop ID with the active shop context and reloads the current membership. Multi-shop users receive a context-neutral token at login and must call `/api/v1/auth/switch-shop` before accessing one shop's details. Never trust a shop ID supplied only by a request body or query parameter.

## Passwords and employee invitations

Passwords are stored as BCrypt hashes. Passwords and access tokens are never returned in user profile responses. New employees receive a one-time invitation token and choose their own password when accepting it. Invitation tokens are generated from cryptographically secure random bytes, stored only as SHA-256 hashes, expire after 48 hours and can be accepted only once. Password change increments `token_version`, invalidating all previously issued tokens for that account. The `must_change_password` guard remains available for accounts provisioned by future trusted administrative flows.

No email/SMS provider is connected in this phase. The one-time invitation token must be communicated through a secure out-of-band channel and is returned only once at creation. Email/phone verification, password reset, MFA and automated email/SMS delivery are not implemented.

## Audit trail

Shop creation, profile changes, membership changes, deactivation/reactivation, login, shop switching and password changes are written to `audit_events`. The application exposes read-only, paginated shop audit history to owners and managers. There is no API for updating or deleting audit events.

## Browser access

CORS uses an exact origin allow-list. Credentials are disabled because authentication uses bearer headers, not cookies. CSRF is disabled for the stateless bearer-token API. If cookie-based authentication is introduced later, revisit CSRF protection.

## Production hardening still required

Before real customer accounts are onboarded, configure HTTPS, secret management, database backup/restore, login and registration rate limiting, monitoring/alerting, and a tested incident response procedure. This phase does not include refresh-token rotation, password recovery, MFA, email/phone verification or external identity providers.
