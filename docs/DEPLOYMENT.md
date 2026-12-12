# FinTrack Deployment Guide

This guide covers deploying **FinTrack** to production with **Railway** or **Render** (PostgreSQL + Spring Boot API) and **Vercel** (React + Vite PWA frontend).

---

## 1. Database & Backend Deployment (Render or Railway)

### Option A: Railway (Recommended for Monorepo Dockerfiles)
1. Create a new Railway Project and add a **PostgreSQL** service.
2. Add a new service from your GitHub repo and set **Root Directory** to `backend` (Railway automatically detects `backend/Dockerfile`).
3. Configure environment variables on the Backend service:
   - `DB_URL`: `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}`
   - `DB_USERNAME`: `${{Postgres.PGUSER}}`
   - `DB_PASSWORD`: `${{Postgres.PGPASSWORD}}`
   - `JWT_SECRET`: Generate a strong random 64+ character hex/base64 secret (`openssl rand -hex 32`)
   - `CORS_ALLOWED_ORIGINS`: `https://your-fintrack-app.vercel.app`
   - `MAIL_ENABLED`: `true` (if using SMTP for password reset & budget alerts) + `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`
4. Railway exposes port `8080` and monitors `/actuator/health`. Flyway automatically runs `V1__init_schema.sql` on startup.

### Option B: Render
1. Provision a **Render PostgreSQL** instance and copy the Internal Database URL.
2. Create a **Web Service** -> **Docker** -> Root Directory: `backend`, Dockerfile Path: `./Dockerfile`.
3. Set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`, and Health Check Path `/actuator/health`.

---

## 2. Frontend PWA Deployment (Vercel)

1. Import the repository into **Vercel** and set **Root Directory** to `frontend`.
2. Framework Preset: **Vite**.
   - Build Command: `npm run build`
   - Output Directory: `dist`
3. Add Environment Variable:
   - `VITE_API_BASE_URL`: `https://your-backend-service.up.railway.app/api/v1`
4. Add `frontend/vercel.json` if deploying with SPA client-side routing rewrites:
   ```json
   {
     "rewrites": [{ "source": "/(.*)", "destination": "/index.html" }]
   }
   ```
5. Deploy! Vercel serves HTTPS automatically, enabling browser PWA installation ("Install FinTrack") on Android, iOS Safari, and Desktop Chrome/Edge.

---

## 3. Production Security Checklist
- Set `JWT_SECRET` to a cryptographically random 256-bit+ secret; no default signing key is provided.
- Restrict `CORS_ALLOWED_ORIGINS` strictly to your frontend origin(s).
- Enable HTTPS on both API and Frontend origins.
- Configure PostgreSQL automated daily backups.
