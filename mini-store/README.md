# Mini Store – practice app for UI automation testing

Zero dependencies. Needs Node.js 22.13+ (uses the built-in `node:sqlite` module).

```bash
npm start            # http://localhost:3000   (PORT=4000 npm start to change)
```

## Accounts & Per-User API Credentials
Users live in a SQLite file (`store.db`, created on first run). Passwords are hashed (scrypt) and all queries are parameterized, so SQL injection attempts such as `' OR '1'='1` simply fail to log in.

Each user account has its own `client_id` and `client_secret`, and can generate/rotate fresh credentials anytime on the **Profile** page (`#/profile`) under the **API token** section by clicking **Create token** (`POST /api/profile/api-token`).
- **Newly registered accounts** (`POST /api/register` or `#/register`) receive initial `client_id` and `client_secret` credentials and have full access to **Profile** (`#/profile`) -> **API token** -> **Create token** (`POST /api/profile/api-token`) to generate or rotate credentials anytime.

**Register** (`#/register`): email must be `@gmail.com`, phone exactly 10 digits, password at least 8 characters with a letter and a number, plus matching confirm password. Validation runs live in the browser and again on the server (`POST /api/register`).
**Forgot password** (`#/forgot`): step 1 verifies email + phone (`POST /api/forgot-password`), step 2 sets the new password with `PUT /api/password` (reset token valid 10 minutes). Seeded phones: `9876543210` (standard_user), `...11` (locked_user), `...12` (slow_user); emails are `<username>@gmail.com`.
Login accepts email or username.

## Seeded test accounts (password for all: `Secret@123`)
| Username | Behaviour | Credentials |
|---|---|---|
| `standard_user` | normal login | Dynamically generated per account; inspect or click **Create token** in Profile (`#/profile`) |
| `locked_user` | login rejected: account locked | Dynamically generated per account |
| `slow_user` | login takes 3 seconds | Dynamically generated per account |

## Authentication & Token Endpoint (`http://localhost:3000/tokens`)
- Exchange a user's `client_id` and `client_secret` for a freshly generated access token via:
  - `POST http://localhost:3000/tokens`
  - `POST http://localhost:3000/api/tokens`
- Body format: `{"client_id": "...", "client_secret": "..."}`
- Response returns `{"access_token": "...", "token": "...", "token_type": "Bearer", "expires_in": 3600, "username": "...", "client_id": "..."}`.
- Every token issued by `/tokens` is uniquely generated and bound to the owning user account so any API call made with that token (cart, wishlist, orders, checkout, profile) runs under that specific user's data.
- All protected `GET`, `POST`, `PUT`, and `DELETE` endpoints require a valid session token or Bearer/raw access token in the `Authorization` header; unauthorized requests receive `401` (`{"error": "Unauthorized: valid authentication token required"}`).

## Profile & API Token UI (`#/profile`)
- Navigate to **Profile** (`data-testid="nav-profile"`).
- Inside the **API token** section (`data-testid="api-token-section"`), click **Create token** (`data-testid="create-token-button"`) to generate a new `client_id` (`data-testid="client-id-value"`) and `client_secret` (`data-testid="client-secret-value"`) for the signed-in user.

## Products API (`GET /products` & `GET /api/products`)
- Supports filtering by `category` (`electronics`, `fashion`, `home`, `sports`, `books`), search query `q`, and sorting via `sort` (`price-asc`, `price-desc`, `rating`, `name-asc`, `name-desc`).
- Also returns available `categories` and `sortOptions` alongside `products`.

## Cart API & Stock Limits (`#/cart`)
- `GET /api/cart` returns the signed-in user's cart as `items`, `count` (total quantity), and `subtotal`. Each item includes its product details and current `qty`.
- Product cards show remaining stock after subtracting that product's quantity in the cart. The **Add to cart** button becomes **Unavailable** when no stock remains; the stock label shows `Out of stock`.
- `POST /api/cart` with `{"id": <product_id>}` adds one unit. The server checks the resulting cart quantity against product stock before updating the cart.
- `PATCH /api/cart/:id` with `{"qty": <quantity>}` changes an item's quantity. Quantities below 1 return `400`; adding or setting a quantity above stock returns `409` with `{"error": "Only <stock> left in stock"}`.
- A rejected add-to-cart request does not change the cart, and the UI displays the server's stock-limit message in an error toast.
- `DELETE /api/cart/:id` removes an item from the cart.

## Wishlist API (`GET`, `POST`, `PUT`, `DELETE`) & UI (`#/wishlist`)
- `GET /wishlist` and `GET /api/wishlist`: retrieve the authenticated user's wishlist items and count.
- `POST /wishlist` and `POST /api/wishlist`: add a product to the wishlist (`{"id": <product_id>}`).
- `PUT /wishlist/:id` and `PUT /api/wishlist/:id`: add/upsert product `:id` in the wishlist.
- `DELETE /wishlist/:id` and `DELETE /api/wishlist/:id`: remove product `:id` from the wishlist.

## API-Only Delete Endpoint for Registered Users (Not in UI)
- `DELETE /users` or `DELETE /api/users` (also aliased at `DELETE /users/delete` / `DELETE /api/users/delete`).
- Intentionally **not exposed in the UI**.
- Accepts `email` and `phone` (in the JSON request body or query string) and deletes the matching registered user along with their active sessions, tokens, cart, wishlist, and orders.

## Reset data between tests
`POST http://localhost:3000/api/reset` clears sessions, carts, wishlists, orders, tokens, and registered users, and restores the three seeded accounts.

## Built-in "awkward" behaviours (practice explicit waits)
- Product list loads after a random 0.6–1.2s delay with a spinner (`loading-spinner`); search is debounced 300ms.
- Cart removal opens a confirm modal; add/remove/error messages show as auto-dismissing toasts (3s).
- Checkout "Place order" shows "Processing..." for ~1.2s. Product 3 is out of stock; stock limits trigger errors.
- Checkout validation: name ≥3 chars, valid email, address, city, ZIP 5–6 digits, card 16 digits, expiry MM/YY, CVV 3 digits, terms checked. Coupon `SAVE10` = 10% off; any other coupon is rejected. Free shipping over $100, else $5.99.

## Locators
Everything has a `data-testid` (e.g. `username-input`, `login-button`, `nav-profile`, `profile-panel`, `api-token-section`, `create-token-button`, `client-id-value`, `client-secret-value`, `search-input`, `category-select`, `product-card`, `add-to-cart-<id>`, `add-to-wishlist-<id>`, `nav-wishlist`, `wishlist-count`, `wishlist-table`, `wishlist-row`, `wishlist-remove-<id>`, `cart-count`, `qty-plus-<id>`, `remove-<id>`, `modal-confirm`, `checkout-button`, `fullName-input`, `error-<field>`, `place-order-button`, `order-id`, `order-row`, `toast`). Auth pages: `email-input`, `phone-input`, `password-input`, `confirmPassword-input`, `password-toggle`, `password-strength`, `register-button`, `verify-button`, `newPassword-input`, `reset-button`, `forgot-link`, `flash-message`, `error-<field>`.
With Playwright use `getByTestId`; with Selenium use `By.css('[data-testid="..."]')`.

## Test ideas
Login (valid / invalid / locked / empty), generate per-user `client_id` & `client_secret` via Profile -> API token -> Create token, exchange credentials for a unique token via `POST /tokens`, verify API mutations (wishlist/cart/orders) attach to that specific user, unauthorized request rejection (`401`), search + filter + sort (`category`, `sort`, `q`), wishlist add/list/update/remove, API-only user deletion by email & phone (`DELETE /users`), add out-of-stock item, cart quantity limits, remove with modal cancel/confirm, each checkout validation message, coupon, full purchase then verify order history, session persistence after refresh, logout.

## Selenium Java automation
The test project based on `FEAT-101_Manual_Test_Cases.xlsx` is in [`selenium-java/`](./selenium-java/README.md). Start this app with `npm start`, then run `cd selenium-java && mvn test`.
