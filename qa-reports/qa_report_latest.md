# QMS/IMS 자동 E2E QA 리포트

## 1. 실행 요약표

| 항목 | 값 |
| :--- | :--- |
| **실행 일시** | 2026-12-14T14:24:51.189Z |
| **대상 URL** | http://localhost:4173 |
| **커밋 해시** | `2d04443` |
| **총 테스트 수** | 7건 |
| **PASS / FAIL / SKIP** | 7 PASS / 0 FAIL / 0 SKIP |
| **총 소요 시간** | 72.79s |

---

## 2. 발견된 오류 상세 (FAIL 항목 전용)

**모든 자동 QA 항목 통과 (오류 0건)**

---

## 3. 정상 통과(PASS) 항목 목록

- [x] `01-auth-and-security.spec.js` — 01-auth-and-security.spec.js › 01. Auth, Session Persistence, Signup & Security Isolation › unauthenticated /uploads and /api/manufacturers are blocked with 401 (1.05s)
- [x] `01-auth-and-security.spec.js` — 01-auth-and-security.spec.js › 01. Auth, Session Persistence, Signup & Security Isolation › signup modal opens on login page, loads HQ depts, and verifies manufacturer code without leaking list (4.86s)
- [x] `01-auth-and-security.spec.js` — 01-auth-and-security.spec.js › 01. Auth, Session Persistence, Signup & Security Isolation › incognito login persists across F5 reload and seeds manufacturer isolation check (5.72s)
- [x] `02-all-menus-health.spec.js` — 02-all-menus-health.spec.js › 02. All Sidebar Menus Health & Responsive Layout › all visible sidebar menus load with 0 pageerror, 0 HTTP 400/500, 0 CORS errors (26.51s)
- [x] `03-mdi-tab-persistence.spec.js` — 03-mdi-tab-persistence.spec.js › 03. MDI Tab Switching Data Persistence › switching across 4 tabs preserves period preset, filters, and rows without No Rows To Show (16.18s)
- [x] `04-quality-and-modals.spec.js` — 04-quality-and-modals.spec.js › 04. Quality Dropdown Alignment, COA Staging, Role Modal & Packaging 409 › role modal renders inside viewport via Portal at 1366x768 and 1024x768 (4.05s)
- [x] `04-quality-and-modals.spec.js` — 04-quality-and-modals.spec.js › 04. Quality Dropdown Alignment, COA Staging, Role Modal & Packaging 409 › inbound dropdown aligns within 20px, height delta <= 10px, COA upload stages yellow & clears on save (11.26s)
