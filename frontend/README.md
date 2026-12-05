# Frontend — Next.js

Next.js `16.4.3` (App Router) · React `19.3.0` · TypeScript `5` · Tailwind CSS `4` · `react-toastify`.

## Requirements

- Node.js 24 LTS (see `.nvmrc`) and npm

## Setup

```bash
cd frontend
npm ci                      # installs exact versions from package-lock.json
cp .env.example .env.local  # Windows: Copy-Item .env.example .env.local
```

`NEXT_PUBLIC_API_URL` defaults to `http://localhost:8080/api/v1` if unset. Variables prefixed with `NEXT_PUBLIC_` are embedded in the browser bundle — never put secrets in them.

## Scripts

| Command | Description |
| --- | --- |
| `npm run dev` | Development server at `http://localhost:3000` |
| `npm run build` | Production build |
| `npm start` | Serve the production build |
| `npm run lint` | ESLint (`eslint-config-next`) |
| `npm run typecheck` | Generate Next.js route types (`next typegen`) and run `tsc --noEmit` |
| `npm test` | Unit tests (Vitest 5) |
| `npm run test:watch` | Unit tests in watch mode |
| `npm run test:e2e` | End-to-end tests (Playwright, serves production build on port `3100`) |

## Structure

```text
e2e/                              # Playwright E2E specs and mock API fixture
src/
├── app/                          # App Router pages (16 routes + root layout)
│   ├── page.tsx                  # / — Company financial dashboard (Visão geral)
│   ├── login/page.tsx            # /login — Company account sign-in
│   ├── admin/
│   │   ├── login/page.tsx        # /admin/login — System administrator sign-in
│   │   └── companies/page.tsx    # /admin/companies — Company provisioning & lifecycle
│   ├── customers/page.tsx        # /customers — Customer CRM & reminder history
│   ├── products/page.tsx         # /products — Simplified product CRUD (Nome, Quantidade, Preço)
│   ├── sales/
│   │   ├── page.tsx              # /sales — Sales, installments, payments & WhatsApp actions
│   │   └── [id]/documento/page.tsx # /sales/[id]/documento — Non-fiscal sale receipt & PDF download
│   ├── receivables/page.tsx      # /receivables — Accounts receivable, payments, cancel & write-off
│   ├── reminders/page.tsx        # /reminders — WhatsApp payment reminders & attachments
│   ├── expenses/page.tsx         # /expenses — Expenses, categories, recurring items & attachments
│   ├── payables/page.tsx         # /payables — Accounts payable & settlements
│   ├── payments/page.tsx         # /payments — Cash accounts, payment ledger, reversals & refunds
│   ├── reports/page.tsx          # /reports — PDF, XLSX & CSV report exports
│   ├── settings/page.tsx         # /settings — Company profile & integrations link
│   └── dashboard/settings/integrations/whatsapp/page.tsx  # Meta Embedded Signup, templates & history
├── components/                   # AppNavigation, ProtectedRoute, AuthProvider, ConfirmDialog, form controls, WhatsApp modals/cards
└── lib/                          # Native fetch API clients, auth session rotation, permissions, validation & unit tests (*.test.ts)
```

### Navigation & account isolation

- **`COMPANY` sidebar (11 links):** `Visão geral` (`/`), `Clientes` (`/customers`), `Produtos` (`/products`), `Vendas` (`/sales`), `Recebíveis` (`/receivables`), `Lembretes` (`/reminders`), `Despesas` (`/expenses`), `Pagáveis` (`/payables`), `Pagamentos` (`/payments`), `Relatórios` (`/reports`), `Configurações` (`/settings`).
- **`SYSTEM_ADMINISTRATOR` sidebar (1 link):** `Empresas` (`/admin/companies`).
- `/suppliers`, `/negotiations`, and `/payroll` pages have been removed.

The frontend calls protected backend APIs from the browser using Bearer JWTs with automatic single-flight refresh rotation (`src/lib/api.ts`). The backend must allow the frontend origin through `APP_CORS_ALLOWED_ORIGINS` (default `http://localhost:3000,http://127.0.0.1:3000`).

## Dashboard (`/`)

There is no `/dashboard` index page; the company financial overview lives at `/`. After signing in as a `COMPANY` account, `/` displays the current reconciled receivable and payable balances, the combined overdue balance (split into receivables and payables), and an estimated cash position (`opening balances + all-time net posted cash movement`).

The date filter applies to the cash-flow section only (`Entradas`, `Saídas`, `Movimentação líquida`, and breakdowns by method and cash account) using the backend's cash-basis `paymentDate` totals rather than an accrual profit calculation. Outstanding and overdue balances are current snapshots and are not restricted to the selected date range.

See [Architecture](../docs/architecture.md), [Development Setup](../docs/development.md), and [WhatsApp Integration](../docs/whatsapp-integration.md).
