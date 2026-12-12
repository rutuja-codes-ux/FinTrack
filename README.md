# FinTrack — Personal Finance & Expense Tracker

> A production-grade, mobile-first installable PWA and Spring Boot 3 REST API for multi-wallet expense tracking, smart budgets, spending forecasts, recurring bills, savings goals, bank CSV imports, and shared expense splitting.

---

## Key Features

### Core Financial Management
- **Authentication & Security**: JWT access tokens + opaque refresh token rotation with replay-theft detection, BCrypt hashing, forgot/reset password flow, per-IP sliding-window rate limiting on `/api/v1/auth/*`, CORS & security headers.
- **Multi-Account Wallets**: Track Cash, Bank, Credit/Debit Card, and UPI accounts with multi-currency conversion and atomic inter-account transfers.
- **Transactions Ledger**: Income, expense, and transfer CRUD; full-text search; date range, category, account, and amount filters; sorting & pagination; soft delete with **5-second Undo**; bulk delete/restore; optional receipt upload (PNG/JPEG/WEBP/PDF).
- **Custom Categories**: Pre-seeded expense/income categories plus custom categories with custom colors and icons.
- **Budgets & Alerts**: Overall monthly and per-category budgets with live progress bars, automatic **80%** and **100%** threshold alerts in the Notification Center and optional email notifications.

### Advanced & Daily-Use Capabilities
- **Safe-to-Spend Hero**: Real-time daily allowance `(income - fixed bills - goals - spent) / days left` with an animated progress ring.
- **Natural-Language, Voice & India-First SMS Quick Add**: Type or speak `"chai 40 upi"`, `"paid Rahul 500 for dinner"`, or paste bank/UPI SMS alerts to auto-extract amount, merchant, account, date, and person, plus persistent **merchant-to-category learning**.
- **Client-Side Receipt OCR (`tesseract.js`)**: Snap or upload receipts to pre-fill amount, merchant, and date locally in the browser and attach the image.
- **Bills Calendar & Subscription Detector**: Recurring due-date calendar with 3-day / 1-day reminders and 1-click mark-as-paid, plus automated recurring-charge detection with price-hike/duplicate flags and 1-tap cancellation.
- **Credit Cards & Loans/EMI Tracker**: Card utilization %, due alerts, payment recording, plus EMI amortization schedules and interactive prepayment interest-savings simulator.
- **Net Worth, Health Score & Emergency Planner**: Track assets (cash, bank, investments, gold, property) minus liabilities with a monthly timeline chart; 0–100 **Financial Health Score** across 5 pillars; 6x emergency fund calculator, income auto-allocation %, and What-If goal simulator.
- **Weekly & Monthly Digests**: Automated Monday digests and on-demand summaries highlighting savings wins, budget warnings, and upcoming 7-day bills.
- **Split Expenses 2.0**: Shared friend groups with `Equal`, `%`, and `Exact` splits, minimal-transfer settle-up suggestions with **UPI `upi://pay` deep links**, and full settlement history.
- **India Tax Helper**: Tag expenses as `80C`, `80D`, `HRA`, `80CCD(1B)`, or `24(b)` with live statutory limit bars and CSV tax-ready export.
- **Privacy, App Lock & Offline-First Sync**: App Lock PIN + WebAuthn biometrics, inactivity auto-lock, hide-balances blur toggle, active device/session manager, optional PBKDF2 + AES-GCM encrypted notes, and IndexedDB cache + offline transaction queue with automatic online sync.
- **Spending Analytics, CSV Import & Multi-Format Exports**: Month-over-month deltas, daily heatmap, month-end spend forecast, bank CSV import, and OpenCSV / Excel `.xlsx` / OpenPDF / JSON exports.
- **Unified Scenario Planner (`/scenarios`)**: Run real-history simulations across Budget Cuts, Income Boosts, and Loan Prepayments backed by your last 90 days of transactions, save scenarios for side-by-side comparison, inspect before-vs-after projections with explicit assumptions, and apply changes directly into a Monthly Budget or Savings Goal.
- **First-Run Onboarding & Empty States**: 3-step onboarding (currency, initial wallets, first budget) landing on a guided empty-state dashboard ready for real entries.
- **Guest Access & In-Place Upgrade (`/login`)**: Start an isolated, IP-rate-limited 24-hour guest workspace (`POST /api/v1/auth/guest`) pre-populated with realistic 3-month ledger entries, or upgrade in place (`POST /api/v1/auth/guest/upgrade`) to convert guest data into a permanent account without losing a record.
- **Professional Reports Center (`/reports`)**: 11 financial report modules (Monthly Statement, Annual Summary, Category Deep-Dive, Cash Flow & 90-Day Forecast, Budget Performance, Net Worth, Debt & Credit, Subscriptions & Bills, India Tax, Shared Expenses, Custom Builder), canonical JSON model matched identically across interactive charts + A4 **Paper View** toggle + vector-chart PDF (`OpenPDF`), multi-sheet formula Excel (`Apache POI`), CSV, and PNG chart exports, plus saved templates, recurring email schedules, and expiring read-only share links.

### Visual System, Product Pages & Installable PWA
- **Customizable Appearance (`Settings > Appearance`)**: Reusable frosted surfaces (`GlassCard`, `GlassButton`, `GlassNav`, `GlassSheet`, `GlassModal`, `GlassTabBar`) with live preview card, master toggle, 5 presets (`Subtle`, `Balanced`, `Crystal`, `Frosted`, `Custom`), root `--glass-*` controls, contrast scrims, per-device overrides, JSON theme export/import, and backend `user_preferences` sync.
- **Public Product Pages**: Responsive landing page (`/`), Login (`/login`), Register (`/register`), Privacy Policy (`/privacy`), Terms of Service (`/terms`), Help & FAQ (`/help`), Contact (`/contact`), `404`, and `500` error boundary, with per-route `<title>` and Open Graph metadata.
- **Dynamic Budget-Mood Backdrop**: Animated mesh gradients gently shift between calm teal/indigo (`SAFE`), warm amber (`WARNING`), and coral rose (`EXCEEDED`).
- **Responsive & Accessible**: Floating glass sidebar & `Cmd/Ctrl+K` Command Palette on desktop; detached floating pill `GlassTabBar`, `+` FAB, and snap-point bottom sheets on mobile; Light, Dark, and **AMOLED Black** themes, 6 accent colors, `Reduce Transparency`, and automatic `Lite Mode` for low-end devices.
- **Installable PWA**: `vite-plugin-pwa` service worker + IndexedDB offline queue & cache.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 17+, Spring Boot 3.4, Spring Data JPA (Hibernate), PostgreSQL 16, Flyway (`V1`–`V5`), Spring Security + JJWT, MapStruct, Lombok, Bean Validation, Spring Scheduler, OpenCSV, Apache POI, OpenPDF, springdoc-openapi (dev-only) |
| **Frontend** | React 18, TypeScript, Vite, Tailwind CSS, Framer Motion (`MotionConfig`), Recharts, TanStack React Query, React Hook Form + Zod, Zustand, `tesseract.js`, IndexedDB (`idb`), Lucide Icons, `vite-plugin-pwa` |
| **Testing** | JUnit 5, Mockito, MockMvc, Testcontainers (PostgreSQL), JaCoCo, Vitest, React Testing Library |
| **DevOps** | Multi-stage Dockerfiles, Docker Compose (DB + Backend + Nginx Frontend), GitHub Actions CI |

---

## Architecture Diagram

```mermaid
flowchart LR
  Client["React + Vite PWA<br/>(Desktop & Mobile)"] -->|JWT Bearer / REST JSON| Nginx["Nginx Reverse Proxy"]
  Nginx -->|/api/v1/*| Security["Spring Security<br/>Rate Limit + JWT Filter"]
  Security --> Controllers["REST Controllers<br/>(/api/v1/*)"]
  Controllers --> Services["Service Layer<br/>(Transactions, Budgets, Analytics, Scheduler)"]
  Services --> Repos["Spring Data JPA<br/>User-Scoped Repositories"]
  Repos --> PG[("PostgreSQL 16<br/>Flyway Migrations")]
  Services --> Files["Receipt Storage &<br/>CSV/Excel/PDF Generators"]
```

---

## Database ER Diagram

```mermaid
erDiagram
  users ||--o{ refresh_tokens : has
  users ||--o{ password_reset_tokens : has
  users ||--o{ accounts : owns
  users ||--o{ categories : owns
  users ||--o{ transactions : records
  users ||--o{ budgets : sets
  users ||--o{ recurring_rules : schedules
  users ||--o{ goals : tracks
  users ||--o{ notifications : receives
  users ||--o{ split_groups : creates
  users ||--o{ split_expenses : logs
  users ||--o{ categorization_rules : defines
  users ||--o{ merchant_category_mappings : learns
  users ||--o{ credit_cards : manages
  users ||--o{ loans : tracks
  users ||--o{ assets : owns
  users ||--o{ net_worth_snapshots : archives
  users ||--|| user_preferences : configures
  users ||--o{ report_templates : saves
  users ||--o{ report_schedules : schedules
  users ||--o{ report_shares : shares
  users ||--o{ saved_scenarios : simulates
  report_templates ||--o{ report_schedules : feeds
  accounts ||--o{ transactions : source_or_dest
  accounts ||--o{ credit_cards : linked_to
  categories ||--o{ transactions : classifies
  categories ||--o{ budgets : limits
  categories ||--o{ recurring_rules : classifies
  categories ||--o{ merchant_category_mappings : maps_to
  recurring_rules ||--o{ transactions : generates
  split_groups ||--o{ split_expenses : contains
```

---

## Quick Start (One-Command Docker Run)

```bash
cp .env.example .env
# Replace POSTGRES_PASSWORD and JWT_SECRET in .env before starting the services.
# Generate a JWT key with: openssl rand -hex 32
docker compose up --build -d
```

- **Frontend PWA**: `http://localhost`
- **Backend API**: `http://localhost:8080/api/v1`
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI JSON**: `http://localhost:8080/v3/api-docs`

---

## Local Development

### Backend
```bash
cd backend
mvn spring-boot:run
```
*(Ensure PostgreSQL is running on `localhost:5432`, or start just the DB via `docker compose up -d db`.)*

Run all backend tests & JaCoCo coverage report:
```bash
cd backend
mvn test
```

### Frontend
```bash
cd frontend
npm install
npm run dev
```
Run frontend tests & production PWA build:
```bash
cd frontend
npm test
npm run build
```

---

## API Docs & Postman Collection
- **Interactive Swagger UI (`dev` / `local` profile only; disabled in `prod`)**: `/swagger-ui.html`
- **Postman Collection**: [`docs/FinTrack.postman_collection.json`](docs/FinTrack.postman_collection.json)
- **Production Deployment Guide (Render/Railway + Vercel)**: [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md)

---

## Core Screens & Architecture Highlights
- **Landing & Guest Onboarding (`/`, `/login`, `/register`)**: Public product introduction, sign-in/registration, and 1-tap isolated 24h Guest Access with seamless in-place upgrade.
- **Desktop & Mobile Command Center (`/`)**: Safe-to-Spend daily allowance ring, wallet cards, cash flow trend charts, category distribution, and `Cmd/Ctrl+K` quick jump palette.
- **Scenario Planner (`/scenarios`)**: Real-history Budget Cut, Income Boost, and Loan Prepayment simulations with side-by-side saved comparisons and 1-click conversion into budgets or goals.
- **Professional Reports Center (`/reports`)**: Two-pane financial statements with interactive chart drill-down, A4 Paper View toggle, vector-chart PDF export, and multi-sheet formula Excel workbooks.
- **Bills, Cards, Loans, Wealth & Splits (`/bills`, `/wealth`, `/splits`)**: Calendar due-date tracking, subscription alerts, amortization tracking, financial health score (0–100), UPI settle-up links, and India tax section tracking (`80C` / `80D` / `HRA`).

---

## Future Roadmap
- Live Open Banking / Plaid & Account Aggregator (AA) bank feed sync
- Live FX rate synchronization via scheduled ECB/OpenExchangeRates feed
- Optional cloud LLM fallback service for multi-currency regional receipt parsing
- Shared family workspaces with role-based permissions
