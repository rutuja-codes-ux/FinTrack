# FinTrack REST API Reference

Base URL (local / Docker): `http://localhost:8080/api/v1`

- **Interactive Swagger UI** (`dev` / `local` profiles; disabled in `prod`): [`http://localhost:8080/swagger-ui.html`](http://localhost:8080/swagger-ui.html)
- **OpenAPI 3 JSON Spec**: [`http://localhost:8080/v3/api-docs`](http://localhost:8080/v3/api-docs)
- **Postman Collection**: [`FinTrack.postman_collection.json`](FinTrack.postman_collection.json)

---

## Authentication & Rate Limiting

All endpoints under `/api/v1/*` require `Authorization: Bearer <accessToken>` **except**:
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/guest`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/forgot-password`
- `POST /api/v1/auth/reset-password`
- `GET /api/v1/reports/shared/{token}`
- `GET /actuator/health`

All `/api/v1/auth/*` endpoints are protected by `AuthRateLimitFilter`, enforcing a sliding-window limit of **20 requests/minute per client IP** (`AUTH_RATE_LIMIT_RPM`).

---

## Standard Error Format (`ApiError`)

Every validation failure, auth error, or domain exception returns a consistent JSON payload:

```json
{
  "timestamp": "2026-12-11T07:12:48.011Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/v1/transactions",
  "fieldErrors": {
    "amount": "must be greater than 0"
  }
}
```

---

## Endpoint Groups (22 Controllers · 127 Endpoints)

| Group | Base Path | Endpoints | Auth | Purpose |
| --- | --- | :---: | :---: | --- |
| **Auth** | `/api/v1/auth` | 9 | Public / Bearer | Register, login, 24h guest session, guest upgrade, refresh rotation, logout, password change/reset |
| **Users & Preferences** | `/api/v1/users` | 5 | Bearer | Profile read/update, Liquid Glass preferences sync (`GET/PUT /me/preferences`), account deletion |
| **Accounts** | `/api/v1/accounts` | 5 | Bearer | Cash/Bank/Card/UPI wallets CRUD and atomic inter-account transfers |
| **Categories** | `/api/v1/categories` | 4 | Bearer | Income & expense categories CRUD with custom icons/colors |
| **Transactions** | `/api/v1/transactions` | 9 | Bearer | Search/filter/paginate ledger, CRUD, soft-delete + restore, bulk actions, receipt upload/download |
| **Budgets** | `/api/v1/budgets` | 4 | Bearer | Monthly overall and per-category budgets with 80%/100% alert state |
| **Analytics** | `/api/v1/analytics` | 3 | Bearer | Dashboard summary, spending heatmap/forecast analytics, Safe-to-Spend engine |
| **Smart Parsers** | `/api/v1/smart` | 4 | Bearer | Natural-language/voice text parser, India bank/UPI SMS parser, merchant learning |
| **Goals** | `/api/v1/goals` | 6 | Bearer | Savings goals CRUD, contributions, auto-allocation, and What-If simulator |
| **Recurring Rules** | `/api/v1/recurring` | 6 | Bearer | Recurring income/expense schedules CRUD, upcoming preview, manual due execution |
| **Bills** | `/api/v1/bills` | 4 | Bearer | Bills calendar list, bill creation, 1-click mark-paid, reminder trigger |
| **Subscriptions** | `/api/v1/subscriptions` | 2 | Bearer | Recurring charge & price-hike/duplicate detection, 1-tap cancel |
| **Cards & Loans** | `/api/v1/cards-loans` | 8 | Bearer | Credit card utilization & payments; loan EMI schedules & prepayment simulation |
| **Wealth & Digests** | `/api/v1/wealth` | 6 | Bearer | Assets CRUD, net worth timeline, 0–100 Health Score, weekly/monthly digests |
| **Scenario Planner** | `/api/v1/scenarios` | 6 | Bearer | 90-day history simulation, saved scenario comparison, apply to budget/goal |
| **Reports Center** | `/api/v1/reports` | 16 | Bearer / Public share | 11 report types, custom builder, PDF/XLSX/CSV sync & async exports, email, templates, schedules, share links |
| **Splits** | `/api/v1/splits` | 8 | Bearer | Shared groups, Equal/%/Exact splits, settle-up transfers, settlement history |
| **Tax Helper** | `/api/v1/tax` | 2 | Bearer | India tax deduction summary (`80C`, `80D`, `HRA`, `80CCD(1B)`, `24(b)`) and CSV export |
| **Import / Export** | `/api/v1/import-export` | 9 | Bearer | Categorization rules, CSV preview/confirm import, CSV/Excel/PDF/JSON backup exports |
| **Privacy & Security** | `/api/v1/security` | 6 | Bearer | PIN lock setup/verify, WebAuthn biometric enrollment, active device sessions list/revoke |
| **Notifications** | `/api/v1/notifications` | 4 | Bearer | Alert inbox, mark read, mark all read, dismiss |
| **Currencies** | `/api/v1/currencies` | 1 | Bearer | Supported ISO currency codes and conversion rates |

---

## Example Requests & Responses

### 1. Start an Isolated 24h Guest Workspace
```http
POST /api/v1/auth/guest?currency=INR
```
**Response (`201 Created`)**:
```json
{
  "accessToken": "eyJhbGciOiJIUzUxMiJ9...",
  "refreshToken": "xNew6TrLWw389cI_hr8nWhF2PJHVA9...",
  "tokenType": "Bearer",
  "expiresInSeconds": 900,
  "user": {
    "id": "8dc8e950-06f8-49ed-9ef4-9065f51041eb",
    "email": null,
    "fullName": "Guest User",
    "defaultCurrency": "INR",
    "onboardingCompleted": true,
    "isGuest": true,
    "guestExpiresAt": "2026-12-12T07:12:47.973079Z"
  }
}
```

### 2. Parse Natural-Language Transaction Input
```http
POST /api/v1/smart/parse-text
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "text": "coffee 180 upi"
}
```
**Response (`200 OK`)**:
```json
{
  "type": "EXPENSE",
  "amount": 180.00,
  "merchant": "Coffee",
  "paymentMethod": "UPI",
  "transactionDate": "2026-12-11",
  "categoryId": "c3a9f1d2-...",
  "categoryName": "Food & Dining",
  "confidence": 0.92
}
```
