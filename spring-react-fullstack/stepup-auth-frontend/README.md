# stepup-auth-frontend

React 19.2 + TypeScript banking-style UI for Step-Up Auth Service (risk-based OTP), with Playwright e2e tests.

## Features
- Banking-style layout (header / sidebar / footer / content)
- Screens:
  - Register
  - Login (JWT)
  - Authorize action (risk-based step-up)
  - Verify step-up OTP
- Production-grade frontend practices:
  - Typed API client (Axios)
  - Auth token handling + automatic Authorization header
  - Form validation (react-hook-form + zod)
  - Central error handling + toasts
- E2E tests (Playwright) with API mocking for deterministic runs

## Backend API assumptions
This UI talks to these endpoints:
- `POST /api/public/register`
- `POST /api/public/login`
- `POST /api/transactions/authorize` with headers:
  - `Authorization: Bearer <token>`
  - `X-Device-Id: <device>`
  - `X-Country: <ISO-2>`
- `POST /api/stepup/{challengeId}/verify` with header `Authorization: Bearer <token>`

## Configure API base URL
Create `.env.local` (optional):
```bash
VITE_API_BASE_URL=http://localhost:8080
```
Default is `http://localhost:8080`.

## Run locally
```bash
npm i
npm run dev
```

## Build
```bash
npm run build
npm run preview
```

## E2E tests (mocked API)
```bash
npx playwright install
npm run test:e2e
```

## Suggested GitHub repo
- **Name:** `stepup-auth-frontend`
- **Description:** `React 19.2 + TypeScript banking-style UI for Step-Up Auth Service (risk-based OTP), with Playwright e2e tests.`
## IntelliJ clickable compile errors (no IDE settings)
Vite dev server does **not** run full TypeScript type-checking by default, so type errors may not appear in the console.
Use `dev:idea` which runs **Vite + `tsc --watch`**. `tsc` prints errors in a format IntelliJ hyperlinks.

Run:
```bash
npm run dev:idea
```

Important:
- Start it via the green ▶ next to `dev:idea` in `package.json` (Run tool window), not the Terminal tab.


## Clickable compile error links in console
If you run the app in IntelliJ **Terminal** (or any plain terminal) and TypeScript errors are not clickable,
use:

```bash
npm run dev:links
```

This runs `tsc --watch` through a tiny linkifier that prints additional `file:///...` URLs so errors are
clickable in most consoles (including IntelliJ Terminal).
