# loans-analytics-ui

Admin UI for the **Loans Analytics Delta Pipeline** backend.

- React **19.2** + TypeScript
- Vite
- Professional layout: header / footer / sidebar / main area
- Forms mapped to backend endpoints:
  - ingest runs
  - runs list + run details
  - feed list
  - delta export
- Playwright E2E smoke tests (API is mocked, so tests run without backend)

## Suggested GitHub repository

**Name:** `loans-analytics-ui`  
**Description:** `React 19.2 + TypeScript admin UI for loans-analytics delta pipeline: ingest runs, per-feed status, delta CSV export`

## Setup

### 1) Configure API base URL

Copy and edit:

```bash
cp .env.example .env
```

Example:

```env
VITE_API_BASE_URL=http://localhost:8080
```

### 2) Run

```bash
npm install
npm run dev
```

Open: `http://localhost:5173`

## Build

```bash
npm run build
npm run preview
```

## E2E tests

Install browsers:

```bash
npm run test:e2e:install
```

Run:

```bash
npm run test:e2e
```

## Backend endpoints used

- `POST /api/admin/ingest?asOf=YYYY-MM-DD&feeds=...`
- `GET /api/admin/feeds`
- `GET /api/admin/runs?limit=&from=&to=`
- `GET /api/admin/runs/{runId}`
- `GET /api/admin/runs/{runId}/feeds`
- `GET /api/delta?asOf=YYYY-MM-DD&feed=FEED`

## Notes

If your backend is protected (Spring Security), add auth headers in `src/lib/api.ts` (Axios interceptor).


---

## 📜 License

MIT

---

## Contact

**Dimitry Ivaniuta** — [dzmitry.ivaniuta.services@gmail.com](mailto:dzmitry.ivaniuta.services@gmail.com) — [GitHub](https://github.com/xrs)

