# Phase 2 — Production API routing

## Changes

- `frontend/src/api.js`: API calls now default to relative `/api/...` URLs on the current origin. An explicit `VITE_API_BASE_URL` remains available for deliberate external-backend deployments. Requests retain same-origin credential behavior and the existing Bearer access-token header/sessionStorage behavior.
- `frontend/vite.config.js`: Vite proxies `/api` to `http://127.0.0.1:8080` by default. Override the target with `KIRANA_DEV_API_TARGET`. The `/api` prefix is not rewritten.
- `frontend/nginx.conf`: Nginx forwards `/api/...` to `backend:8080` without stripping or duplicating the `/api` prefix. Authorization and forwarded request headers are retained; same-origin browser cookies, if introduced by a future auth implementation, are not rewritten.
- `compose.production.yaml`: frontend and backend share the `app` network; backend and PostgreSQL share the isolated `data` network. PostgreSQL is not attached to the frontend-facing network and no backend/database ports are published to the host. The production Vite build receives an empty API base, enforcing same-origin routing.
- `frontend/.env.example`: documents the optional API override and development proxy target.

## Request flow

Development browser → Vite `localhost:5173/api/...` → Vite proxy → Spring Boot `127.0.0.1:8080/api/...`.

Production browser → Nginx same-origin `/api/...` → Compose service `backend:8080/api/...`.

## Authentication scope and limitation discovered during inspection

The current application implements registration and login returning a short-lived Bearer access token. The frontend stores that token in `sessionStorage` and sends it in the `Authorization` header. There is no refresh-token endpoint, refresh-token rotation, HttpOnly refresh cookie, server-side token revocation, or backend logout endpoint in this source archive. The current Sign out action only clears the browser's session token and local React auth state. The backend CORS configuration is intentionally credential-disabled because the current design is Bearer-token based.

This phase deliberately does not invent a refresh-cookie protocol or change authentication semantics while fixing transport routing. Therefore login/registration and all existing API calls use the same-origin routing, but refresh-token rotation and server-side logout cannot be verified or claimed as implemented. Treat the existing authentication limitation as a production security blocker until a separate, explicitly scoped authentication phase implements refresh rotation, CSRF defenses, revocation and logout together.

## Verification performed in this phase

- Static checks: confirm frontend API calls are rooted at `/api`, default API base is empty, Vite proxy target and prefix are configured, Nginx preserves `/api`, and Compose attaches services to the intended networks.
- Syntax checks: Node syntax validation for `frontend/src/api.js` and `frontend/vite.config.js`.
- Dependency installation/build: attempted `npm install --no-audit --no-fund`, but dependency installation timed out in this execution environment. Consequently `npm run build` was not run and no frontend production build is claimed.
- Docker Compose validation and live Nginx/backend routing tests were not run because Docker is unavailable in this execution environment.

## Local verification instructions

From the project root:

```powershell
# Terminal 1 — start PostgreSQL and Spring Boot as documented in README
# Ensure Spring Boot listens on port 8080.

# Terminal 2 — frontend
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`, then use browser DevTools → Network. Requests should be sent to `http://localhost:5173/api/...` and return responses proxied from Spring Boot. No browser CORS exception should be required for this same-origin flow.

To validate the production Compose configuration:

```powershell
# Create/configure the root .env using .env.example; do not commit secrets.
docker compose -f compose.production.yaml config
docker compose -f compose.production.yaml up --build -d
docker compose -f compose.production.yaml ps
curl.exe -i http://localhost:8088/healthz
curl.exe -i http://localhost:8088/api/v1/shops
```

The shops request should return `401` when no valid Bearer token is supplied; that is expected evidence that Nginx reached the protected Spring Boot API. Then test registration/login using the UI and inspect the Network requests. Verify protected API calls carry `Authorization: Bearer ...`.

Do not test refresh rotation as if it exists: the endpoint and cookie mechanism are not implemented in this version.
