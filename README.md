<div align="center">

<img src="docs/banner.svg" alt="FinTrack banner" width="100%"/>

<br/>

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

[Overview](#overview) ·
[Features](#features) ·
[Architecture](#architecture) ·
[Tech Stack](#tech-stack) ·
[Quick Start](#quick-start) ·
[API](#api-overview) ·
[Security](#security) ·
[Testing](#testing) ·
[Deployment](#deployment) ·
[Roadmap](#roadmap)

</div>

---

## Overview

FinTrack helps people see where their money goes and plan what to do next. It combines multi-wallet tracking, budgets with alerts, recurring bills, savings goals, bank CSV import and shared expense splitting in one responsive app that works on desktop and installs on a phone as a PWA.

The backend is a layered Spring Boot REST API (Controller, Service, Repository, PostgreSQL) with JWT authentication. The frontend is a React and TypeScript single-page app.

<table>
<tr>
<td align="center"><b>Multi-wallet</b><br/>Cash, bank, card, UPI</td>
<td align="center"><b>Smart budgets</b><br/>80% and 100% alerts</td>
<td align="center"><b>Secure auth</b><br/>JWT with refresh rotation</td>
<td align="center"><b>Installable</b><br/>PWA for desktop and mobile</td>
</tr>
</table>

---

## Features

### Core financial management

| Feature | What it does |
|---|---|
| **Authentication and security** | JWT access tokens with opaque refresh-token rotation and replay-theft detection, BCrypt hashing, forgot and reset password flow, per-IP sliding-window rate limiting on `/api/v1/auth/*`, CORS and security headers |
| **Multi-account wallets** | Track Cash, Bank, Credit/Debit Card and UPI accounts with multi-currency conversion and atomic transfers between accounts |
| **Transactions ledger** | Income, expense and transfer CRUD, full-text search, filters by date range, category, account and amount, sorting and pagination, soft delete with a 5-second Undo, bulk delete and restore, optional receipt upload (PNG, JPEG, WEBP, PDF) |
| **Custom categories** | Pre-seeded expense and income categories plus custom categories with your own colors and icons |
| **Budgets and alerts** | Overall monthly and per-category budgets with live progress bars, automatic 80% and 100% threshold alerts in the Notification Center and optional email notifications |

### Advanced and daily-use capabilities

| Feature | What it does |
|---|---|
| **Recurring transactions** | Rent, subscriptions and SIPs created automatically by a scheduler, with next-due reminders |
| **Savings goals** | Target amount and date, progress tracking and projected completion |
| **Spending analytics** | Month-over-month comparison, category trends and month-end spend forecast |
| **Bank CSV import** | Column mapping and automatic categorization rules |
| **Shared expenses** | Split costs with friends and see who owes whom |
| **Reports and export** | Monthly and category reports with export to CSV, Excel and PDF |
| **Notification Center** | Budget alerts, bill reminders and goal updates in one place |
| **Data control** | Export all your data and delete your account at any time |

### Experience

| Feature | What it does |
|---|---|
| **Responsive design** | Collapsible sidebar and command palette on desktop, bottom tab bar and quick-add button on mobile |
| **Light and dark mode** | System-aware theme with accent color options |
| **Installable PWA** | Add to the home screen and view recent data offline |
| **Accessibility** | Keyboard navigation, ARIA labels and WCAG AA contrast |

---

## Architecture

```mermaid
flowchart LR
    A[React PWA<br/>TypeScript and Tailwind] -->|HTTPS REST and JWT| B[Spring Boot API]
    B --> C[Controllers]
    C --> D[Services]
    D --> E[Repositories<br/>Spring Data JPA]
    E --> F[(PostgreSQL)]
    D --> G[Scheduler<br/>recurring and reminders]
    D --> H[Email and file storage]
```

**Backend design:** Controller, Service, Repository, Database layers. DTOs instead of exposing entities, a global exception handler with a consistent error format, Bean Validation on input, pagination and sorting on list endpoints, and Flyway migrations for the schema.

<details>
<summary><b>Database design (click to expand)</b></summary>

<br/>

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

## Tech Stack

| Layer | Technology |
|---|---|
| **Backend** | Java 17, Spring Boot 3, Spring Data JPA (Hibernate), Spring Security, JWT, Flyway, MapStruct, Lombok, springdoc-openapi |
| **Database** | PostgreSQL |
| **Frontend** | React, TypeScript, Vite, Tailwind CSS, React Query, Recharts, Framer Motion |
| **Testing** | JUnit 5, Mockito, Testcontainers, MockMvc, Vitest, React Testing Library |
| **DevOps** | Docker, Docker Compose, GitHub Actions |

---

## Quick Start

### Prerequisites

Docker and Docker Compose, or Java 17+, Node.js 18+ and PostgreSQL.

### Run with Docker (recommended)

```bash
git clone https://github.com/rutuja-codes-ux/FinTrack.git
cd FinTrack
cp .env.example .env
docker compose up --build
```

Open the app in your browser. API documentation is available at `http://localhost:8080/swagger-ui.html`.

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

### Environment variables

Copy `.env.example` to `.env` and fill in your own values. Never commit the `.env` file.

| Variable | Description |
|---|---|
| `DB_URL` | PostgreSQL connection URL |
| `DB_USERNAME` and `DB_PASSWORD` | Database credentials |
| `JWT_SECRET` | Secret used to sign access tokens |
| `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` | Email settings for password reset and alerts |

---

## API Overview

Interactive documentation is available in Swagger UI at `/swagger-ui.html` when the backend is running locally.

| Area | Example endpoints |
|---|---|
| **Auth** | `POST /api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/forgot-password`, `/reset-password` |
| **Accounts** | `GET` and `POST /api/v1/accounts`, `POST /api/v1/accounts/transfer` |
| **Transactions** | `GET` and `POST /api/v1/transactions`, `PUT` and `DELETE /api/v1/transactions/{id}` |
| **Categories** | `GET` and `POST /api/v1/categories` |
| **Budgets** | `GET` and `POST /api/v1/budgets` |
| **Analytics and reports** | `GET /api/v1/analytics/*`, `GET /api/v1/reports/*` |

---

## Security

- JWT access tokens with refresh-token rotation and replay-theft detection
- BCrypt password hashing
- Per-IP rate limiting on authentication endpoints
- Every query scoped to the authenticated user, so no cross-user data access
- Input validation, CORS configuration and security headers
- Secrets provided only through environment variables, none stored in the repository

---

## Testing

```bash
# Backend
cd backend
./mvnw test

# Frontend
cd frontend
npm test
```

Backend tests use JUnit 5, Mockito and Testcontainers. Frontend tests use Vitest and React Testing Library.

---

## Deployment

| Part | Platform |
|---|---|
| Frontend (React) | Vercel |
| Backend (Spring Boot, Docker) | Render |
| Database | Managed PostgreSQL (Neon or Render) |

The backend is configured through environment variables, and the frontend reads the API address from `VITE_API_URL`.

---

## Project Structure

```text
FinTrack/
├── backend/             Spring Boot API (controller, service, repository, dto, config)
├── frontend/            React and TypeScript PWA
├── docs/                Banner and documentation assets
├── docker-compose.yml   App, database and frontend services
└── .github/workflows/   CI pipeline
```

---

## Roadmap

- [x] Authentication, wallets, transactions and categories
- [x] Budgets with alerts
- [x] Recurring transactions, goals and analytics
- [x] CSV import and export
- [x] Shared expenses
- [ ] Bank SMS and UPI message parser
- [ ] Receipt scanning (OCR)
- [ ] Weekly email digest

---

## Contributing

Contributions and suggestions are welcome. Open an issue to discuss a change, then submit a pull request.

---

## Author

**Rutuja Jadhav**

[![GitHub](https://img.shields.io/badge/GitHub-rutuja--codes--ux-181717?style=for-the-badge&logo=github)](https://github.com/rutuja-codes-ux)

Licensed under the [MIT License](LICENSE).

<div align="center">

If you found this project useful, consider giving it a star.

</div>