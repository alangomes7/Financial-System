# Local Development & Developer Login

> Source of truth: [README.md](../README.md)

## 1. Prerequisites

- **Docker & Docker Compose** (for local PostgreSQL 17)
- **Java 25** (or Maven Wrapper `backend/mvnw` / `backend/mvnw.cmd`)
- **Node.js 20+** and **npm** (for the Next.js frontend)

---

## 2. Local Environment Setup

### 2.1 Configure Environment Variables

Copy the example environment file at the repository root:

```powershell
Copy-Item .env.example .env
```

```bash
cp .env.example .env
```

For the frontend, ensure `frontend/.env.local` exists (copy `frontend/.env.example` if needed):

```text
NEXT_PUBLIC_API_BASE_URL=http://localhost:8080
```

### 2.2 Start PostgreSQL

```bash
docker compose up -d postgres
docker compose ps
```

Wait until the `postgres` container reports `(healthy)`.

### 2.3 Start the Backend

From `backend/`, run Spring Boot (reads the root `.env` automatically when not in the `test` profile; you can also activate the `dev` profile explicitly):

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run
```

Or with the `dev` profile explicitly enabled:

```powershell
Set-Location backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```

### 2.4 Start the Frontend

From `frontend/`:

```powershell
Set-Location frontend
npm install
npm run dev
```

Open [http://localhost:3000](http://localhost:3000) (which redirects to `/login`).

---

## 3. Developer Login (System Administrator)

When local bootstrap is enabled (via `.env` or the `dev` profile in `application-dev.yml`), the backend automatically creates an initial `SYSTEM_ADMIN` account on startup if it does not already exist:

| Field | Default Local Value |
|---|---|
| **Email** | `dev@financial.com` |
| **Password** | `DevAdmin123!` |
| **Account Type** | `SYSTEM_ADMIN` |
| **Landing Route** | `/admin/companies` |

> **Security Warning:** The admin bootstrap configuration is intended **only** for local development and initial environment setup. `app.admin.bootstrap.enabled` defaults to `false` in `application.yml`; never enable default developer credentials in production.

### Bootstrap Environment Variables

You can customize or disable the bootstrapped administrator account using these environment variables in `.env`:

| Variable | Description | Default in `.env.example` / `dev` profile |
|---|---|---|
| `APP_ADMIN_BOOTSTRAP_ENABLED` | Enable or disable startup admin seeding | `true` (`false` in base `application.yml`) |
| `APP_ADMIN_BOOTSTRAP_NAME` | Display name for the seeded admin | `Developer Admin` |
| `APP_ADMIN_BOOTSTRAP_EMAIL` | Login email for the seeded admin | `dev@financial.com` |
| `APP_ADMIN_BOOTSTRAP_PASSWORD` | Raw password encoded with BCrypt on first seed | `DevAdmin123!` |

Notes:
- Bootstrap is idempotent: if an admin with `APP_ADMIN_BOOTSTRAP_EMAIL` already exists, startup skips creation.
- If `APP_ADMIN_BOOTSTRAP_EMAIL` collides with an existing `company_accounts` email, bootstrap logs a warning and skips creation.

---

## 4. Unified Login Flow & Role Redirection

The application uses a **single login form** at `/login` backed by `POST /api/auth/login`. There is no separate tab or toggle for administrator vs. company users.

1. Submit your **Email** and **Password** on `/login`.
2. The backend resolves the account across `system_admins` and `company_accounts` and returns an `AuthTokenResponse` containing `accountType`:
   - **`SYSTEM_ADMIN`** -> Frontend redirects to `/admin/companies` (Developer / Platform Administration console).
   - **`COMPANY_ACCOUNT`** -> Frontend loads the company profile and redirects to `/dashboard` (Company workspace).

### Testing the Company User Flow

1. Sign in at [http://localhost:3000/login](http://localhost:3000/login) using the developer login (`dev@financial.com` / `DevAdmin123!`).
2. On `/admin/companies`, click **Register Company** to create a test company along with its company login account (email + password).
3. Sign out and sign back in on `/login` using the newly created company account credentials.
4. You will automatically be redirected to `/dashboard` inside that company's isolated tenant workspace.

---

## Related Documentation

- [Project Overview & Architecture (README.md)](../README.md)
- [REST API Specification & Backend Scope](./API.md)
- [Database Architecture](./DATABASE.md)
- [Business Rules](./BUSINESS_RULES.md)
- [Development Roadmap](./ROADMAP.md)
