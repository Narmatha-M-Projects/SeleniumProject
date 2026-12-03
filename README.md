# SeleniumProject — Mini Store

> **Zero-dependency Node.js & SQLite testbed for end-to-end UI and API automation**—featuring dynamic auth tokens, category/sort product queries, wishlists, cart/checkout/order flows, and API-only user teardown.

**Mini Store** is a lightweight, zero-dependency practice application built with Node.js (`node:sqlite`) and vanilla frontend scripts for authoring deterministic UI and API test suites across frameworks such as Selenium and Playwright.

---

## Key Capabilities

### 1. Auth, Token & Teardown Flows
- **Account Lifecycle:** User registration (`#/register`), login by email or username, and password recovery (`#/forgot`).
- **Dynamic Client Credentials:** Per-user `client_id` and `client_secret` generation via **Profile (`#/profile`) -> API token -> Create token**, followed by token exchange via `/tokens`.
- **Security & Access Control:** `401 Unauthorized` validation across `GET`, `POST`, `PUT`, and `DELETE` endpoints.
- **Teardown & State Management:** UI-hidden user deletion (`DELETE /users` and `DELETE /api/users` by email and phone) and full test state resets (`POST /api/reset`).

### 2. Catalog, Wishlist & Order Workflows
- **Catalog Discovery:** Debounced search, category filtering, and sorting (`GET /products` and `GET /api/products`).
- **Wishlist Management:** Full CRUD operations via API (`GET`, `POST`, `PUT`, `DELETE`) paired with the `#/wishlist` UI view.
- **Inventory & Cart Controls:** Stock-limit enforcement, out-of-stock states, and cart quantity adjustments.
- **Checkout & Orders:** Checkout validation supporting promo code `SAVE10` and shipping rules, plus order history inspection (`#/orders`).

### 3. Built-In Timing & Locator Hooks
- **Deterministic Async Delays:**
  - Loading spinners during view/data transitions
  - `300ms` search input debounce
  - `3s` auto-dismissing toast notifications
  - `~1.2s` checkout processing delay
  - Simulated latency for `slow_user` login scenarios
- **Test Locators:** Consistent `data-testid` attributes across UI components for reliable Selenium and Playwright selectors.

---

## Routes & API Surface Overview

| Area | Routes / Endpoints | Purpose |
| :--- | :--- | :--- |
| **Auth & Account** | `#/register`, `#/forgot`, `#/profile`, `/tokens` | Registration, recovery, client credentials, token exchange |
| **Catalog** | `GET /products`, `GET /api/products` | Search, category filtering, sorting, stock state |
| **Wishlist** | `#/wishlist`, `GET/POST/PUT/DELETE` wishlist endpoints | Saving, updating, and removing wishlist items |
| **Cart & Orders** | `#/orders`, checkout flow (`SAVE10`) | Cart quantity rules, promo/shipping validation, order history |
| **Teardown & Reset** | `DELETE /users`, `DELETE /api/users`, `POST /api/reset` | User cleanup (by email/phone) and environment reset |

---

## Suggested Automation Test Scenarios

1. **Auth & Token Exchange:** Register a new user, navigate to `#/profile` -> `API token` -> `Create token`, exchange credentials at `/tokens`, and verify `401` responses on unauthenticated `GET`/`POST`/`PUT`/`DELETE` calls.
2. **Search, Filter & Sort:** Type into the search input (accounting for the `300ms` debounce), apply a category filter and sort order against `/products` or `/api/products`, and assert rendered results.
3. **Stock Limits & Wishlist:** Add items up to stock limits, handle out-of-stock states, and test wishlist `POST`/`PUT`/`DELETE` flows via API and `#/wishlist`.
4. **Checkout & Order History:** Adjust cart quantities, apply `SAVE10` and shipping options, wait for the `~1.2s` checkout processing state, and verify the order appears in `#/orders`.
5. **Teardown & Reset:** Clean up test users via `DELETE /users` or `DELETE /api/users` (by email and phone) and call `POST /api/reset` between test runs.
