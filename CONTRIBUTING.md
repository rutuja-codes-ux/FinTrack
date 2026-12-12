# Contributing to FinTrack

Thank you for your interest in contributing to **FinTrack**! This guide covers local setup, code conventions, testing expectations, and the pull request workflow.

## Development Setup

### Prerequisites
- **Java 17+** (CI builds and tests on Java 21 Temurin)
- **Maven 3.9+**
- **Node.js 22+** and npm
- **Docker & Docker Compose** (optional for full-stack Postgres run; local H2 PostgreSQL-compatibility mode is built in)

### Running Locally

1. **Start the Backend API**
   - With PostgreSQL via Docker:
     ```bash
     docker compose up -d db
     cd backend
     mvn spring-boot:run
     ```
   - Zero-Docker local mode (H2 in PostgreSQL mode + Flyway `V1`–`V5`):
     ```bash
     cd backend
     mvn spring-boot:run -Dspring-boot.run.profiles=local
     ```
   - Swagger UI is available in non-`prod` profiles at `http://localhost:8080/swagger-ui.html`.

2. **Start the Frontend PWA**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   The Vite dev server runs on `http://localhost:5173` and proxies `/api` requests to `http://localhost:8080`.

## Quality Checks Before Opening a PR

### Backend
```bash
cd backend
mvn -B verify
```
- Every new service, controller, or Flyway migration (`V6__...sql`) must preserve Hibernate `ddl-auto: validate` compatibility and include JUnit 5 / MockMvc tests.
- All user-owned queries must scope explicitly by `SecurityUtils.currentUserId()`.

### Frontend
```bash
cd frontend
npm test
npm run build
```
- Ensure TypeScript strict checks (`tsc -b`), Vitest + React Testing Library suites, and the Vite PWA bundle pass cleanly.
- New UI controls must respect Liquid Glass `--glass-*` tokens, light/dark/AMOLED themes, `reduce-transparency` / `lite` mode fallbacks, and accessible `>= 44px` touch targets on mobile.

## Pull Request Process

1. Fork the repository and create a branch from `main` (`feat/<short-name>` or `fix/<short-name>`).
2. Keep commits focused and descriptive.
3. Update relevant documentation (`/docs/API.md`, `/docs/ARCHITECTURE.md`, `CHANGELOG.md`) if you change endpoints, schema, or behavior.
4. Fill out the pull request template and confirm CI passes (`backend-test`, `frontend-test`, `docker-compose-validate`).

## Code of Conduct

All contributors are expected to abide by our [Code of Conduct](CODE_OF_CONDUCT.md).
