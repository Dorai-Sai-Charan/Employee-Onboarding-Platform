# Employee Onboarding Platform — client

React 19 + Vite frontend. **One unified app — no login screen, no per-role
pages.** Design is ported from the original `web/` prototype (see git history,
commit `fd5aa52`): cherry-red/ink palette, Poppins, sticky top nav, stat
cards, panels, task-list rail, pills, modals.

Under the hood, the backend (`server-java`) still enforces real role-based
authorization per [`../docs/SERVICE_ARCHITECTURE.md`](../docs/SERVICE_ARCHITECTURE.md) —
the app just signs in silently with the seed HR/Manager/IT accounts once at
startup (`src/api/SessionContext.jsx`) and picks the right token per action
(e.g. the "manager" client for approve/reject, "it" for granting access), so
there's nothing to log into visibly.

## Prerequisites
Node.js 20.19+ or 22.12+ (Vite 7 requirement).

## Configuration
Copy `.env.example` to `.env` (optional — these are also the defaults):
```
VITE_API_BASE_URL=http://localhost:8080/api
VITE_AUDIT_API_BASE_URL=http://localhost:5001/api
```

## Run
```
npm install
npm run dev
```
Starts on `http://localhost:5173`. Requires `server-java` (port 8080, with
its seed accounts enabled) and `server-node` (port 5001) already running.

## Structure
```
src/
├── api/SessionContext.jsx     silent HR/Manager/IT login at startup, exposes per-role axios clients
├── styles/theme.css           the whole design system (ported from web/ prototype)
├── components/
│   ├── TopNav.jsx             Dashboard / Employees / Approvals / Access Requests
│   ├── Icon.jsx, StatCard.jsx, Modal.jsx, ToastContext.jsx
├── pages/
│   ├── DashboardPage.jsx      stat cards, progress table, activity feed, access summary
│   ├── EmployeesPage.jsx      list + create
│   ├── EmployeeDetailPage.jsx profile stats + task checklist
│   ├── ApprovalsPage.jsx      request / pending / decision history (all employees)
│   └── AccessRequestsPage.jsx log / pending / grant (all employees)
└── App.jsx
```
