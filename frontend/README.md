# Frontend — Next.js

Next.js (App Router) + React + TypeScript + Tailwind CSS.

## Requirements

- Node.js 24 LTS (see `.nvmrc`) and npm

## Setup

```bash
cd frontend
npm ci                      # installs exact versions from package-lock.json
cp .env.example .env.local  # Windows: Copy-Item .env.example .env.local
```

`NEXT_PUBLIC_API_URL` defaults to `http://localhost:8080/api/v1` if unset.
Variables prefixed with `NEXT_PUBLIC_` are embedded in the browser bundle —
never put secrets in them.

## Scripts

| Command             | Description                                      |
| ------------------- | ------------------------------------------------ |
| `npm run dev`       | Development server at http://localhost:3000      |
| `npm run build`     | Production build                                 |
| `npm start`         | Serve the production build                       |
| `npm run lint`      | ESLint                                           |
| `npm run typecheck` | Generate Next.js route types and run `tsc`       |
| `npm test`          | Unit tests (Vitest)                              |
| `npm run test:e2e`  | End-to-end tests (Playwright)                    |

## Structure

```text
e2e/              # End-to-end Playwright journeys & responsive layout checks
src/
├── app/          # Routes (App Router: /, /customers, /suppliers, /products, /sales, /receivables, /expenses, /payables, /payments)
├── components/   # Reusable UI components (AppNavigation, ConfirmDialog, ProtectedRoute, UserNav)
└── lib/          # API client and framework-agnostic helpers (+ *.test.ts)
```

The frontend calls protected backend APIs from the browser. The backend must
allow the frontend origin through `APP_CORS_ALLOWED_ORIGINS` (default
`http://localhost:3000`).

## Dashboard

After signing in, the shared navigation links the finance modules and the
home page shows the current reconciled receivable and payable balances, the
combined overdue balance, and an estimated cash position. The overdue figure
is split into receivables and payables. Cash position is the sum of cash
account opening balances plus all-time net posted cash movement.

The date filter applies to the cash-flow section only. That report uses the
backend's cash-basis `paymentDate` totals for inflows, outflows, and net
movement; it is not a profit calculation. Outstanding and overdue balances
are current snapshots and are not restricted to the selected date range.
