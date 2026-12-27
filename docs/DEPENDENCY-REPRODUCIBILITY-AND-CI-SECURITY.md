# Dependency Reproducibility and CI Security Report

## Inspected baseline
- Frontend package: `kirana-management-web` 0.14.0
- React / React DOM: declared as `^18.3.1`
- Vite: `6.4.6`
- `@vitejs/plugin-react`: `4.7.0`
- `lucide-react`: `^0.468.0`
- CI previously used `npm install --no-audit --no-fund`; it did not run npm audit,
  Maven dependency scanning, or secret scanning.

## Changes in this update
- Pinned React and React DOM to exact `18.3.1` versions (removed floating caret ranges).
- Reworked `.github/workflows/ci.yml` to use `npm ci`, require a committed lockfile,
  run `npm audit --audit-level=high`, and build the frontend for production.
- Added OWASP Dependency-Check Maven scanning with CVSS 7.0 as the build-failure threshold.
- Added Gitleaks secret scanning.
- Added GitHub Dependency Review on pull requests, failing on high/critical severity.
- Backend `mvn -B verify` remains in CI.

## Lockfile and verification status
A complete `frontend/package-lock.json` could not be generated in this execution environment:
npm registry requests to `https://registry.npmjs.org/` failed with `EAI_AGAIN`.
No fabricated or incomplete lockfile is included. The workflow intentionally checks for
the lockfile and will fail until a valid lockfile is generated and committed.

The following were not run successfully in this environment:
- `npm ci`
- `npm run build`
- `npm audit`
- `mvn -B verify`
- OWASP Dependency-Check scan
- Gitleaks scan
- GitHub Actions workflow execution

Node.js 22.16.0 and npm 10.9.2 were available. Maven was not installed.
No dependency vulnerabilities can be declared present or absent without the scans.

## Required completion on a network-enabled machine
From `frontend/` run:
```bash
npm install --package-lock-only --ignore-scripts
npm ci
npm run build
npm audit --audit-level=high
```
Commit both `frontend/package.json` and `frontend/package-lock.json`.
Then run:
```bash
mvn -B verify
mvn -B org.owasp:dependency-check-maven:12.1.0:check -DfailBuildOnCVSS=7.0 -DfailOnError=true
```
Finally validate the workflow with `actionlint` and run the GitHub Actions workflow.
