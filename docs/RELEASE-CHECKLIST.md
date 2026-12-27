# Release and production-readiness checklist

Do not mark a release ready until every required item has evidence from the target environment.

## Build and migration

- [ ] CI backend verification passes with the PostgreSQL-backed integration suite enabled.
- [ ] Browser application production build passes.
- [ ] Production containers build and start successfully.
- [ ] All database migrations apply to a fresh database.
- [ ] Upgrade from a copy of the previous release database succeeds.
- [ ] Hibernate validates the migrated schema without modifying it.

## Identity, authorization and isolation

- [ ] Owner registration, login, password change and token invalidation work.
- [ ] Employee invitation, acceptance, revocation and role restrictions work.
- [ ] Disabled memberships lose access immediately.
- [ ] Multi-shop switching issues the correct active-shop context.
- [ ] Cross-shop reads and writes are rejected for every module.
- [ ] Staff cannot access owner/manager finance, audit or reporting operations.
- [ ] Rate limiting, password recovery, MFA and verified contact flows have an approved design before public launch.
- [ ] Replace sessionStorage bearer authentication with secure HttpOnly cookie/refresh-token handling and CSRF protection before public launch.

## Financial and inventory reconciliation

- [ ] Stock movement ledger reconciles to physical SKU/batch balances.
- [ ] FIFO cost layers reconcile to inventory quantities and valuation.
- [ ] Sale invoice totals, discounts, tax snapshots, payments and outstanding balances reconcile.
- [ ] Customer payment allocations and return credits reconcile to customer ledgers.
- [ ] Supplier invoices, supplier payments, advances and return credits reconcile.
- [ ] Expense obligations and partial payments reconcile.
- [ ] Cashbook receipts, payments and transfers reconcile without double posting.
- [ ] Profit and loss totals are independently checked by a qualified accountant before statutory reliance.
- [ ] GST treatment and invoice wording are reviewed for the actual business and jurisdiction.

## Backup, restore and operations

- [ ] Automated backup schedule is configured outside this repository.
- [ ] Backups are encrypted and copied to off-host storage.
- [ ] Restore is rehearsed against an isolated database and application reconciliation passes.
- [ ] Recovery point and recovery time objectives are documented.
- [ ] Logs and monitoring are configured without recording credentials, tokens or unnecessary customer data.
- [ ] Alerts exist for service failure, database capacity, backup failure and unusual authentication activity.
- [ ] Incident contacts and rollback procedure are documented.

## Network and deployment

- [ ] TLS is enabled at a trusted reverse proxy/load balancer.
- [ ] Only the intended public web entry point is exposed.
- [ ] Database and backend are private and not directly internet-accessible.
- [ ] Secrets are stored in a managed secret store and rotated.
- [ ] CORS allow-list contains only exact trusted origins where cross-origin access is needed.
- [ ] Production API documentation and detailed health data remain disabled.
- [ ] Container images are scanned and pinned to approved patch levels.
- [ ] Load, security and vulnerability testing is completed for the expected deployment scale.

## User acceptance

- [ ] Owner completes product setup, opening stock, purchase receiving and a sale.
- [ ] Owner completes a customer credit sale and partial repayment.
- [ ] Owner records supplier payment and operating expense.
- [ ] Owner checks cashbook, profit/loss and inventory alerts.
- [ ] Staff permissions and narrow-screen usability are tested on actual devices.
- [ ] Receipt printing, barcode workflows and offline needs are explicitly accepted as out of scope or separately delivered.
