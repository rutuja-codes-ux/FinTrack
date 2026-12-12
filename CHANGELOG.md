# Changelog

All notable changes to **FinTrack** are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2026-12-11

### Added
- **Core Personal Finance Engine**: Multi-wallet accounts (`CASH`, `BANK`, `CARD`, `UPI`), atomic inter-account transfers, multi-currency conversion, custom categories, soft-delete transactions with 5-second undo and bulk restore, receipt uploads, and monthly/category budgets with 80% and 100% alert thresholds.
- **Safe-to-Spend & Smart Entry**: Real-time daily spendable engine (`(income - fixed bills - goals - spent) / days remaining`), natural-language & Web Speech voice quick add, India-first bank/UPI SMS parser, persistent merchant-to-category learning, and client-side receipt OCR via `tesseract.js`.
- **Scenario Planner (`/scenarios`)**: Real-history simulations for Budget Cuts, Income Boosts, and Loan Prepayments backed by 90-day transaction history, side-by-side saved scenario comparison, and 1-click conversion into budgets or savings goals.
- **Professional Reports Center (`/reports`)**: 11 financial statement and analytics modules sharing a canonical `ReportResponse` JSON model across interactive Recharts views, A4 Paper View, vector-chart PDF (`OpenPDF`), multi-sheet formula Excel (`Apache POI`), CSV, recurring email schedules, saved templates, and expiring read-only share links.
- **Planning, Wealth & Collaboration**: Bills calendar with 3-day/1-day alerts, recurring charge & subscription price-hike/duplicate detector, credit card utilization & EMI amortization simulator, net worth timeline, 0–100 Financial Health Score, weekly/monthly digests, Split Expenses 2.0 with `upi://pay` settle-up links, and India Tax Helper (`80C`, `80D`, `HRA`, `80CCD(1B)`, `24(b)`).
- **Privacy, Security & Offline PWA**: Stateless JWT + SHA-256 refresh token rotation with replay-theft detection, BCrypt-12 password & PIN hashing, per-IP auth rate limiting, WebAuthn biometrics, active device session manager, client-side `PBKDF2` + `AES-GCM-256` encrypted notes, 24-hour auto-expiring Guest workspaces with in-place account upgrade, and IndexedDB offline cache + mutation sync queue.
- **Liquid Glass Design System**: Customizable glass surfaces (`GlassCard`, `GlassButton`, `GlassNav`, `GlassSheet`, `GlassModal`, `GlassTabBar`), SVG displacement refraction (`feTurbulence` + `feDisplacementMap`), budget-mood ambient mesh backdrop, Light/Dark/AMOLED themes, 6 accent colors, `Lite Mode`, and `Reduce Transparency` accessibility fallbacks.
- **Infrastructure & CI**: Flyway migrations `V1`–`V5` (23 PostgreSQL tables), multi-stage Dockerfiles, `docker-compose.yml`, Postman collection, deployment guide, and GitHub Actions CI (`backend-test`, `frontend-test`, `docker-compose-validate`).
