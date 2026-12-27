# Phase 10 API examples

Create a category:
```json
{"name":"Electricity","description":"Monthly electricity bill"}
```

Create an expense:
```json
{"categoryId":"CATEGORY_UUID","expenseDate":"2026-12-25","description":"December electricity bill","payee":"Local electricity provider","amount":1850.00,"dueDate":"2026-12-31","notes":"Shop meter"}
```

Record a partial payment:
```json
{"paymentDate":"2026-12-25","paymentMethod":"UPI","amount":1000.00,"referenceNumber":"UPI-REFERENCE","notes":"Part payment"}
```

Transfer cash to bank:
```json
{"fromAccountId":"CASH_ACCOUNT_UUID","toAccountId":"BANK_ACCOUNT_UUID","entryDate":"2026-12-25","amount":5000.00,"description":"Daily cash deposit"}
```

Manual adjustment (owner/manager only; reason required):
```json
{"accountId":"CASH_ACCOUNT_UUID","entryDate":"2026-12-25","direction":"OUT","amount":50.00,"description":"Cash count correction","reason":"Physical cash was lower by 50 after recount"}
```
