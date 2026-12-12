<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:0f172a,100:14b8a6&height=220&section=header&text=FinTrack&fontSize=64&fontColor=ffffff&fontAlignY=38&desc=Personal%20Finance%20%26%20Expense%20Tracker&descSize=20&descAlignY=60" alt="FinTrack banner" width="100%"/>

**A mobile-first, installable PWA and Spring Boot 3 REST API for tracking money, planning budgets and understanding spending.**

<br/>

![Java](https://img.shields.io/badge/Java_17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-316192?style=for-the-badge&logo=postgresql&logoColor=white)
![React](https://img.shields.io/badge/React-20232A?style=for-the-badge&logo=react&logoColor=61DAFB)
![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=for-the-badge&logo=typescript&logoColor=white)
![Tailwind CSS](https://img.shields.io/badge/Tailwind_CSS-06B6D4?style=for-the-badge&logo=tailwindcss&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![PWA](https://img.shields.io/badge/PWA-5A0FC8?style=for-the-badge&logo=pwa&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-green?style=for-the-badge)

<br/>

[Features](#-features) ·
[Screenshots](#-screenshots) ·
[Architecture](#-architecture) ·
[Quick Start](#-quick-start) ·
[API](#-api-overview) ·
[Security](#-security) ·
[Testing](#-testing) ·
[Roadmap](#-roadmap)

</div>

---

## 📖 Overview

FinTrack helps people see where their money goes and plan what to do next. It combines multi-wallet tracking, budgets with alerts, recurring bills, savings goals, bank CSV import and shared expense splitting in one responsive app that works on desktop and installs on a phone as a PWA.

The backend is a layered Spring Boot REST API (Controller → Service → Repository → PostgreSQL) with JWT authentication, and the frontend is a React + TypeScript single-page app.

<table>
<tr>
<td align="center"><b>Multi-wallet</b><br/>Cash, bank, card, UPI</td>
<td align="center"><b>Smart budgets</b><br/>80% and 100% alerts</td>
<td align="center"><b>Secure auth</b><br/>JWT with refresh rotation</td>
<td align="center"><b>Installable</b><br/>PWA for desktop and mobile</td>
</tr>
</table>

---

## ✨ Features

### Core financial management

| Feature | What it does |
|---|---|
| **Authentication** | JWT access tokens with opaque refresh-token rotation and replay-theft detection, BCrypt hashing, forgot/reset password flow, per-IP sliding-window rate limiting on `/api/v1/auth/*` |
| **Multi-account wallets** | Track Cash, Bank, Credit/Debit Card and UPI accounts with multi-currency conversion and atomic transfers between accounts |
| **Transactions ledger** | Income, expense and transfer CRUD, full-text search, filters (date range, category, account, amount), sorting, pagination, soft delete with a 5-second Undo, bulk delete/restore, optional receipt upload (PNG/JPEG/WEBP/PDF) |
| **Custom categories** | Pre-seeded income and expense categories plus your own, with custom colors and icons |
| **Budgets and alerts** | Overall monthly and per-category budgets with live progress bars, automatic 80% and 100% alerts in the Notification Center and optional email |

### Advanced and daily-use capabilities

| Feature | What it does |
|---|---|
| **Recurring transactions** | Rent, subscriptions and SIPs created automatically by a scheduler, with next-due reminders |
| **Savings goals** | Target amount and date, progress tracking and projected completion |
| **Spending analytics** | Month-over-month comparison, category trends, month-end spend forecast |
| **Bank CSV import** | Column mapping and automatic categorization rules |
| **Shared expenses** | Split with friends and see who owes whom |
| **Reports and export** | Monthly and category reports, export to CSV, Excel and PDF |
| **Notification Center** | Budget alerts, bill reminders and goal updates in one place |
| **Data control** | Export all your data and delete your account at any time |

### Experience

| Feature | What it does |
|---|---|
| **Responsive design** | Collapsible sidebar and command palette on desktop, bottom tab bar and quick-add button on mobile |
| **Light and dark mode** | System-aware theme with accent color options |
| **Installable PWA** | Add to home screen and view recent data offline |
| **Accessibility** | Keyboard navigation, ARIA labels and WCAG AA contrast |

> **Note:** delete any row above that is not in your final build, so the README only lists what the app really does.

---

## 📸 Screenshots

<div align="center">

| Dashboard | Transactions |
|:---:|:---:|
| <img src="docs/screenshots/dashboard.png" alt="Dashboard" width="420"/> | <img src="docs/screenshots/transactions.png" alt="Transactions" width="420"/> |

| Budgets | Analytics |
|:---:|:---:|
| <img src="docs/screenshots/budgets.png" alt="Budgets" width="420"/> | <img src="docs/screenshots/analytics.png" alt="Analytics" width="420"/> |

| Mobile view |
|:---:|
| <img src="docs/screenshots/mobile.png" alt="Mobile view" width="240"/> |

</div>

> Put your real screenshots in `docs/screenshots/` with these file names. Remove this section until the images are added, so there are no broken image icons.

---

## 🏗 Architecture

```mermaid
flowchart LR
    A[React PWA<br/>TypeScript, Tailwind] -->|HTTPS REST + JWT| B[Spring Boot API]
    B --> C[Controllers]
    C --> D[Services]
    D --> E[Repositories<br/>Spring Data JPA]
    E --> F[(PostgreSQL)]
    D --> G[Scheduler<br/>recurring and reminders]
    D --> H[Email and file storage]
```

**Backend design:** Controller → Service → Repository → Database, DTOs instead of exposing entities, a global exception handler with a consistent error format, Bean Validation on input, pagination and sorting on list endpoints, and Flyway migrations for the schema.

<details>
<summary><b>Database design (click to expand)</b></summary>

```mermaid
erDiagram
    USER ||--o{ ACCOUNT : owns
    USER ||--o{ CATEGORY : creates
    USER ||--o{ BUDGET : sets
    USER ||--o{ GOAL : tracks
    USER ||--o{ RECURRING_RULE : schedules
    USER ||--o{ NOTIFICATION : receives
    ACCOUNT ||--o{ TRANSACTION : holds
    CATEGORY ||--o{ TRANSACTION : classifies
    CATEGORY ||--o{ BUDGET : limits
    SPLIT_GROUP ||--o{ SPLIT_EXPENSE : contains
    USER ||--o{ SPLIT_GROUP : joins
```

All queries are scoped to the authenticated user, with indexes on `user_id`, `date` and `category`.

</details>

---

## 🧰 Tech Stack

| Layer | Technology |
|---|---|
| **Backend** | Java 17, Spring Boot 3, Spring Data JPA (Hibernate), Spring Security, JWT, Flyway, MapStruct, Lombok, springdoc-openapi |
| **Database** | PostgreSQL |
| **Frontend** | React, TypeScript, Vite, Tailwind CSS, React Query, Recharts, Framer Motion |
| **Testing** | JUnit 5, Mockito, Testcontainers, MockMvc, Vitest, React Testing Library |
| **DevOps** | Docker, Docker Compose, GitHub Actions |

---

## 🚀 Quick Start

### Prerequisites

- Docker and Docker Compose, **or** Java 17+, Node.js 18+ and PostgreSQL

### Run with Docker (recommended)

```bash
git clone https://github.com/rutuja-codes-ux/FinTrack.git
cd FinTrack
cp .env.example .env
docker compose up --build
```

Then open the app in your browser and the API docs at `http://localhost:8080/swagger-ui.html`.

### Run without Docker

```bash
# Backend
cd backend
./mvnw spring-boot:run

# Frontend (in a new terminal)
cd frontend
npm install
npm run dev
```

<details>
<summary><b>Environment variables</b></summary>

| Variable | Description |
|---|---|
| `DB_URL` | PostgreSQL connection URL |
| `DB_USERNAME` / `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | Secret used to sign access tokens |
| `MAIL_HOST` / `MAIL_USERNAME` / `MAIL_PASSWORD` | Email settings for password reset and alerts |

Copy `.env.example` to `.env` and fill in your own values. Never commit `.env`.

</details>

> Check the ports and variable names above against your `docker-compose.yml` and `.env.example`, and correct them if they differ.

---

## 🔌 API Overview

Interactive documentation is available in Swagger UI at `/swagger-ui.html` when the backend is running.

| Area | Example endpoints |
|---|---|
| **Auth** | `POST /api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/forgot-password`, `/reset-password` |
| **Accounts** | `GET/POST /api/v1/accounts`, `POST /api/v1/accounts/transfer` |
| **Transactions** | `GET/POST /api/v1/transactions`, `PUT/DELETE /api/v1/transactions/{id}` |
| **Categories** | `GET/POST /api/v1/categories` |
| **Budgets** | `GET/POST /api/v1/budgets` |
| **Analytics and reports** | `GET /api/v1/analytics/*`, `GET /api/v1/reports/*` |

---

## 🔒 Security

- JWT access tokens with refresh-token rotation and replay-theft detection
- BCrypt password hashing
- Per-IP rate limiting on authentication endpoints
- Every query scoped to the authenticated user (no cross-user data access)
- Input validation, CORS configuration and security headers
- Secrets only through environment variables, none in the repository

---

## 🧪 Testing

```bash
# Backend
cd backend && ./mvnw test

# Frontend
cd frontend && npm test
```

Backend tests use JUnit 5, Mockito and Testcontainers. Add your real test count and coverage here after running them.

---

## 📁 Project Structure

```text
FinTrack/
├── backend/            Spring Boot API (controller, service, repository, dto, config)
├── frontend/           React + TypeScript PWA
├── docs/               Screenshots and extra documentation
├── docker-compose.yml  App, database and frontend services
└── .github/workflows/  CI pipeline
```

---

## 🗺 Roadmap

- [x] Authentication, wallets, transactions, categories
- [x] Budgets with alerts
- [x] Recurring transactions, goals, analytics
- [x] CSV import and export
- [x] Shared expenses
- [ ] Bank SMS / UPI message parser
- [ ] Receipt scanning (OCR)
- [ ] Weekly email digest

> Tick or remove items so the list matches what is really built.

---

## 🤝 Contributing

Contributions and suggestions are welcome. Open an issue to discuss a change, then submit a pull request.

---

## 👩‍💻 Author

**Rutuja Jadhav**

[![GitHub](https://img.shields.io/badge/GitHub-rutuja--codes--ux-181717?style=for-the-badge&logo=github)](https://github.com/rutuja-codes-ux)

Licensed under the [MIT License](LICENSE).

<div align="center">

If you found this project useful, consider giving it a ⭐

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:14b8a6,100:0f172a&height=100&section=footer" width="100%" alt=""/>

</div>