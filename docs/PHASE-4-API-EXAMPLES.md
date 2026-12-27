# Phase 4 — API examples

## Register owner and first shop
`POST /api/v1/auth/register`
```json
{
  "fullName": "Shop Owner",
  "email": "owner@example.com",
  "phone": "+919876543210",
  "password": "ChangeThisPassword123!",
  "shopName": "My Kirana Store",
  "shopPhone": "+919876543210",
  "shopAddress": "Hyderabad, Telangana"
}
```

## Login
`POST /api/v1/auth/login`
```json
{ "identifier": "owner@example.com", "password": "ChangeThisPassword123!" }
```

## Invite a new employee
`POST /api/v1/shops/{shopId}/invitations` with an owner/manager bearer token
```json
{
  "email": "staff@example.com",
  "phone": "+919876543211",
  "role": "STAFF"
}
```
The response contains a one-time invitation token and a 48-hour expiry. Share the token securely. The database stores only its SHA-256 hash.

## Accept an employee invitation
`POST /api/v1/auth/accept-invitation`
```json
{
  "token": "one-time-token-from-the-invitation-response",
  "fullName": "Store Staff",
  "password": "ChooseYourOwnPassword123!"
}
```
Acceptance creates the employee account and shop membership, then returns an access token. The invitation cannot be reused.

## Add an existing account
`POST /api/v1/shops/{shopId}/members` with an owner/manager bearer token
```json
{ "email": "existing-user@example.com", "role": "STAFF" }
```
The supplied email or phone must match the existing account.

## Change employee status
`PATCH /api/v1/shops/{shopId}/members/{membershipId}/status`
```json
{ "status": "DISABLED" }
```

## Change password
`POST /api/v1/me/change-password`
```json
{ "currentPassword": "InitialEmployeePassword123!", "newPassword": "NewSecurePassword123!" }
```

All authenticated requests use `Authorization: Bearer <access-token>`.


## Switch to another shop
`POST /api/v1/auth/switch-shop`
```json
{ "shopId": "00000000-0000-0000-0000-000000000001" }
```

## Recover an inactive shop
1. Log in; when all of the user's shops are inactive, the response contains a context-neutral access token.
2. `GET /api/v1/shops/inactive` lists inactive shops owned by that account.
3. `POST /api/v1/shops/{shopId}/reactivate` reactivates an owned shop.
4. Call `/api/v1/auth/switch-shop` to receive a token scoped to the reactivated shop.
