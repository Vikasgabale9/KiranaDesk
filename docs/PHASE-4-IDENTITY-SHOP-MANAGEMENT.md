# Phase 4 — Identity and Shop Management

## Delivered capabilities
- Owner registration creates a user, first shop and OWNER membership in one transaction.
- Login supports normalized email or phone plus password.
- Passwords are BCrypt hashes; plaintext passwords are never stored or returned.
- Access tokens expire and carry a selected shop context.
- Accounts with multiple shops receive a context-neutral token and must select a shop.
- Shop switching verifies active membership and issues a new token. Owners can recover an inactive shop using a neutral login token, list inactive owned shops and reactivate one before switching into it.
- User display-name updates and password changes are supported. Login email/phone identifiers remain immutable until a verified email/phone change flow is implemented.
- Owners can create additional shops, update shop details and deactivate shops.
- Existing accounts can be linked to a shop by matching their registered email/phone.
- Owners and managers can create expiring employee invitations; managers can invite STAFF only.
- Invitation tokens are cryptographically random, stored only as SHA-256 hashes, expire after 48 hours, can be revoked and can be accepted only once.
- Employees set their own password when accepting an invitation; no temporary password is exposed by employee creation.
- Employee roles and membership status can be managed with owner/manager restrictions.
- The owner membership cannot be disabled or changed through employee management.
- Membership status and role are reloaded from the database on every request using an active-shop token, so disabling a member takes effect immediately.
- Sensitive changes are written to an append-only audit history.

## API routes
- POST `/api/v1/auth/register`
- POST `/api/v1/auth/login`
- POST `/api/v1/auth/accept-invitation`
- POST `/api/v1/auth/switch-shop`
- GET/PUT `/api/v1/me/profile`
- POST `/api/v1/me/change-password`
- GET/POST `/api/v1/shops`
- GET `/api/v1/shops/inactive` (owner recovery list)
- POST `/api/v1/shops/{shopId}/reactivate`
- GET/PUT/DELETE `/api/v1/shops/{shopId}`
- GET/POST `/api/v1/shops/{shopId}/members`
- GET/POST `/api/v1/shops/{shopId}/invitations`
- DELETE `/api/v1/shops/{shopId}/invitations/{invitationId}`
- PATCH `/api/v1/shops/{shopId}/members/{membershipId}/role`
- PATCH `/api/v1/shops/{shopId}/members/{membershipId}/status`
- GET `/api/v1/shops/{shopId}/audit`

## Employee invitation delivery limitation
There is no email/SMS delivery provider in this phase. The owner or manager creates an invitation and receives a one-time invitation token. They must share that token through a secure out-of-band channel. The token expires after 48 hours and is stored only as a SHA-256 hash. The employee accepts it by choosing their own password. The raw invitation token is returned only at creation and is never shown again. Do not share invitation tokens through public channels.

## Security notes
- Email and phone verification, password reset, refresh tokens, MFA and owner transfer are not included in this phase.
- Login returns a generic invalid-credentials message to avoid account enumeration.
- Shop role claims are not trusted as current authority: active membership is reloaded for each selected-shop request.
- Shop-specific operations verify membership in the requested shop in the service layer.
- Production deployment must provide a unique JWT signing secret and a secure database credential.

## Database changes
Migration `V2__complete_identity_and_shop_management.sql` adds password-change state, token versioning, last login, shop/membership update timestamps, membership disable timestamps, membership creator, invitation storage and append-only audit events.
