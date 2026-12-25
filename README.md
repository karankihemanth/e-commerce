# E-Commerce Application

**Bangle Store** is a full-stack e-commerce web application built exclusively for **handmade thread art bangles**. It pairs a React + Vite storefront and store-management portal with a Java 21 / Spring Boot 4.2.0 REST API and PostgreSQL 17, designed around strict input validation, concurrency-safe inventory reservations, idempotent payment processing, and server-verified payment confirmation.

---

## 1. How the Application Functions

### Public Storefront & Guest Shopping
- **Home (`/`)**: Editorial showcase for handmade silk, resham, and zari thread art bangles with GSAP scroll choreography, Lenis smooth scrolling, and selective Vanta.js backdrop (respecting `prefers-reduced-motion`).
- **Collection (`/products`) & Product Details (`/products/:id`)**: Browse active designs with live URL-synced search, collection filtering (`Thread Art`, `Bridal & Festive`, `Everyday Silk`), sorting, in-stock toggle, pagination, and multi-photo galleries.
- **Our Craft (`/craft`)**: Atelier story dedicated strictly to handmade thread art bangles.
- **Shopping Bag (`/cart`)**: Guests can add, update (1–20 units capped by stock), and remove items without signing in via an opaque `X-Cart-Token` header (only its SHA-256 hash is stored in PostgreSQL).

### Customer Accounts & Checkout
- **Registration (`/register`)**: Collects name, email, mobile number, strong password, and delivery address. Sends a 6-digit email verification code; the customer row is inserted into PostgreSQL **only after** successful code verification.
- **Sign In (`/login`) & Password Recovery (`/forgot-password`)**: Issues a short-lived `HS256` JWT (15 min default) stored **strictly in React memory** (never in `localStorage` or `sessionStorage`). Any active guest cart is merged into the customer's cart **before** setting the authenticated React state so the bag count updates cleanly without races.
- **Profile (`/profile`)**: Update contact details and primary delivery address.
- **Checkout (`/checkout`) & Payment Return (`/checkout/result`)**:
  - Snapshots delivery details, product names, unit prices, and backend-calculated totals into `orders` and `order_items`.
  - Free delivery threshold (`₹1,999.00`); standard delivery fee (`₹99.00`) computed strictly on the server.
  - External gateway redirect (`/checkout/result`) **never** marks an order as paid; it directs the customer to check server-verified status in **My Orders**.
- **My Orders (`/orders`)**: View order history, cancel unpaid orders (releasing held stock), retry payment (reusing a per-order `Idempotency-Key`), and trigger server-side payment status verification.

### Store Manager (Admin Portal)
- **No public admin registration.** Initial admin accounts are provisioned directly in `banglestore.admins` with a BCrypt (cost 12) password hash and `email_verified = true`.
- **Two-Step Sign In (`/admin/login`)**: Verifies email + password against PostgreSQL, then requires a 6-digit email verification code before issuing an `ADMIN` JWT.
- **Overview (`/admin`)**: Live product count, low-stock count (`≤ 5`), active customers, total orders, open orders, confirmed revenue, and recent orders.
- **Add Product (`/admin/products/add`)**: Requires **at least 1 valid JPG/JPEG/PNG photo** (up to 10) right on creation — enforced on **both** frontend and backend (`multipart/form-data`).
- **Modify & Delete Product (`/admin/products`)**: Edit details, price, stock, visibility (`Live`, `Draft`, `Removed`), manage product photos (cannot remove the last photo of a live product), and delete/restore products (soft-delete under the hood so historical orders remain intact).
- **Orders (`/admin/orders`), Customers (`/admin/customers`), Payments (`/admin/payments`)**: Manage valid order state transitions, flag refunds, trigger full gateway refunds, and review customer/payment records. *(PostgreSQL audit triggers run silently on every write; audit logs are intentionally kept out of the admin UI.)*

---

## 2. Technology Stack & Project Layout

| Layer | Technologies |
| --- | --- |
| **Frontend** | React, Vite (proxy `/api` → `http://localhost:8080`), React Router, Axios, GSAP (`@gsap/react` + `ScrollTrigger`), Lenis, Vanta.js / Three.js |
| **Backend** | Java 21, Spring Boot 4.2.0, Gradle 9.9.4, Spring WebMVC, Spring Security, Spring Data JPA, Hibernate 7, JJWT 0.13.0, Jakarta Validation, Spring Mail, Spring Actuator |
| **Database** | PostgreSQL 17 (`banglestore` schema, `ddl-auto: validate`, `TEXT[]`, `JSONB`, generated columns, metadata & audit triggers) |
| **Payments** | Cashfree Payment Gateway REST API adapter (`PaymentGateway` interface + `CashfreePaymentGateway`) |

```text
BangleStore/
├── README.md
├── backend/
│   ├── banglestore_schema.sql              # Authoritative PostgreSQL 17 schema + triggers
│   └── Bangle-store-backend/
│       ├── .env.example                    # Environment variable template (no secrets)
│       ├── build.gradle
│       ├── uploads/images/                 # Runtime product image storage (gitignored)
│       └── src/main/java/com/banglestore/banglestorebackend/
│           ├── config/                     # ApiRequestLoggingFilter, SecurityConfig, CorsConfig, FileStorageConfig, ApplicationConfig
│           ├── controller/                 # Auth, Product, Cart, Customer, Order, Payment, Admin
│           ├── dto/{request,response}/     # Validated request records & ApiResponse<T> envelope
│           ├── entity/                     # JPA entities mapped 1:1 to banglestore_schema.sql
│           ├── exception/                  # ApiException, GlobalExceptionHandler
│           ├── repository/                 # Spring Data JPA repos + PESSIMISTIC_WRITE / atomic SQL
│           ├── security/                   # JwtService, JwtAuthenticationFilter, RateLimitFilter, AuthenticatedPrincipal
│           ├── service/                    # Auth, Otp, Email, FileStorage, Product, Cart, Order, Idempotency, Payment, CashfreePaymentGateway, Admin, Customer
│           └── util/                       # InputSanitizer, InputValidator, FileValidator, IdGenerator, ActorContextHelper
└── frontend/
    ├── vite.config.js
    ├── public/images/                      # Studio editorial imagery
    └── src/
        ├── api/                            # client.js (in-memory JWT, X-Cart-Token, dev error log), endpoints.js
        ├── context/                        # AuthContext.jsx, CartContext.jsx
        ├── components/                     # Header, Footer, ProductCard, ProtectedRoute, SmoothScroll, VantaFogBackdrop
        ├── pages/                          # Home, Products, ProductDetail, Craft, Cart, Login, Register, ForgotPassword, Profile, Checkout, CheckoutResult, Orders
        ├── pages/admin/                    # AdminLogin, AdminLayout, AdminDashboard, AdminAddProduct, AdminProducts, AdminOrders, AdminCustomers, AdminPayments
        └── utils/                          # labels.js, validation.js
```

---

## 3. Architectural Flow — Backend Request & Processing Pipeline

Every request to `/api/**` passes through a strict layered pipeline with correlation-ID (`X-Request-Id` / SLF4J MDC `reqId`) logging that never prints passwords, JWTs, OTPs, cookies, webhook signatures, or request/response bodies.

```mermaid
flowchart TD
    A["React Client (Vite :5173)"] -->|"/api/v1/* (proxied to :8080)"| B["ApiRequestLoggingFilter (X-Request-Id + MDC reqId)"]
    B --> C["RateLimitFilter (fixed-window per remoteAddr + bucket)"]
    C --> D["JwtAuthenticationFilter (HS256 verify + DB ACTIVE check)"]
    D --> E["SecurityConfig RBAC (permitAll / ROLE_CUSTOMER / ROLE_ADMIN)"]
    E --> F["REST Controller (@Valid / @Pattern / strict JSON)"]
    F --> G["Service Layer (TransactionTemplate / @Transactional)"]
    G --> H["ActorContextHelper (SET LOCAL app.actor_type & app.actor_id)"]
    H --> I["Spring Data JPA Repositories (parameterized JPQL / FOR UPDATE)"]
    I --> J["PostgreSQL 17 (banglestore schema)"]
    J --> K["Triggers: set_row_metadata() + write_audit_log()"]
    G -.->|"External HTTP outside DB TX"| L["SMTP Mail Server / Cashfree PG API"]
    F -.->|"Validation / Auth / Conflict / Error"| M["GlobalExceptionHandler -> ApiResponse envelope"]
    M --> A
```

### Key Architectural Behaviors
- **Consistent API Envelope**: All JSON endpoints return `{ "success": boolean, "message": string, "data": ..., "errors": [...] }`.
- **Strict Deserialization**: `spring.jackson.deserialization.fail-on-unknown-properties: true` rejects unexpected fields (blocks mass-assignment attempts like passing `"role": "ADMIN"` or `"price": 1.00` with `400 Bad Request`).
- **Actor Attribution**: Before every DB write transaction, `ActorContextHelper` executes PostgreSQL `set_config('app.actor_type', ?, true)` and `set_config('app.actor_id', ?, true)` so `set_row_metadata()` and `write_audit_log()` automatically tag every row and `audit_logs` snapshot as `ADMIN`, `CUSTOMER`, or `SYSTEM` (while stripping `password_hash`, `otp_hash`, `guest_token_hash`, `idempotency_key_hash`, `qr_payload`, `provider_response`, and `response_snapshot`).
- **Rate Limiting**: `RateLimitFilter` uses `request.getRemoteAddr()` (resolved safely via Spring's `ForwardedHeaderFilter`, ignoring raw spoofed `X-Forwarded-For` headers), protects `/api/v1/auth/*`, `/api/v1/payments/initiate`, `/api/v1/payments/webhook`, and multipart product image uploads, and bounds memory with per-minute pruning plus a hard 10,000-window cap.
- **No Unauthenticated DB Row Spam**: `GET /api/v1/cart` returns an empty cart payload without inserting a row into `banglestore.carts` for guests with no existing active cart token. Only `POST /api/v1/cart/items` creates a guest cart row.
- **Single Active Pending Order per Cart**: `OrderService.createOrderFromCart()` prevents creating duplicate `PENDING_PAYMENT` orders from the same cart (`409 Conflict`). When an order is paid, `markCartConvertedForOrder()` subtracts/soft-deletes **only** the ordered items and quantities, preserving any extra items added after order creation.
- **PostgreSQL 17 Safe Search**: `ProductRepository` uses explicit boolean flags (`:hasStatus`, `:hasCategory`, `:hasQuery`) and non-null `String` parameters with `ESCAPE '!'` (avoiding PostgreSQL untyped `NULL` errors and wildcard `%`/`_` abuse).

---

## 4. Idempotency, Optimistic Versioning (`@Version`) & Stock Check

`products.stock_quantity` represents **available-to-sell** stock. Clicking "Pay" atomically reserves stock for **5 minutes** so two concurrent shoppers can never oversell the final handcrafted bangle.

### A. Idempotency (`idempotency_keys` Table)
- The React client generates one `Idempotency-Key` per order using `crypto.randomUUID()` and stores it in a `useRef` so retries reuse the same key.
- `IdempotencyService.begin(customer, "PAYMENT_INITIATE", rawKey, canonicalPayload)`:
  1. Validates key format (`8–128` safe chars).
  2. Stores only SHA-256 hashes: `idempotency_key_hash` and `request_hash` (`"INITIATE:<orderId>:<provider>"`), enforcing `UNIQUE (customer_id, operation_scope, idempotency_key_hash)`.
  3. **Same key + different payload** → rejected with `409 Conflict`.
  4. **Same key + `PROCESSING`** (not expired) → rejected with `409 Conflict` (prevents double charge during concurrent clicks).
  5. **Same key + `COMPLETED`** → returns the cached `response_snapshot` JSON without calling Cashfree or decrementing stock again.
  6. **New key** → commits `PROCESSING` in TX 1 (24-hour TTL). If Cashfree fails, TX 2a releases the stock reservation and marks the record `FAILED`. On success, TX 2b stores the serialized `PaymentResponse` and marks it `COMPLETED`.

### B. Optimistic Locking (`@Version`) & Atomic Stock Reservation
`Product` maps `version` with JPA `@Version`. `OrderService.reserveStockForOrder()` runs up to **3 attempts** per order item inside TX 1:
1. Reads the current `Product` (`status`, `stock_quantity`, `version`).
2. Verifies `status == 'ACTIVE'` and `stock_quantity >= requestedQty` (otherwise throws `409 Conflict`).
3. Executes a single atomic conditional update (`@Modifying(clearAutomatically = true, flushAutomatically = true)` so retries always reload fresh DB state rather than hitting Hibernate's L1 cache):
   ```sql
   UPDATE banglestore.products
   SET stock_quantity = stock_quantity - :qty,
       version = version + 1
   WHERE id = :productId
     AND status = 'ACTIVE'
     AND stock_quantity >= :qty
     AND version = :expectedVersion
   ```
4. If `updated == 1`, inserts/refreshes an `inventory_reservations` row with `status = 'ACTIVE'` and `expires_at = NOW() + 5 min`.
5. If `updated == 0` (another buyer changed `version` or took the last unit), retries up to 3 times; if still unreserved, throws `409 Conflict` and rolls back TX 1 (stock never goes negative).

### C. Concurrent Last-Stock Race Flow

```mermaid
sequenceDiagram
    participant C1 as Customer A
    participant C2 as Customer B
    participant API as PaymentService / OrderService
    participant DB as PostgreSQL 17 (stock=1, version=0)

    par Simultaneous Checkout for Last Piece
        C1->>API: POST /payments/initiate (Order A, Key A)
        C2->>API: POST /payments/initiate (Order B, Key B)
    end
    API->>DB: TX1(A): idempotency=PROCESSING, lock Order A
    API->>DB: TX1(A): UPDATE products SET stock=0, version=1 WHERE stock>=1 AND version=0
    DB-->>API: 1 row updated -> INSERT inventory_reservation (ACTIVE, +5m)
    API->>DB: TX1(B): idempotency=PROCESSING, lock Order B
    API->>DB: TX1(B): SELECT products -> stock=0
    DB-->>API: Insufficient stock -> 409 Conflict (TX1(B) rolled back)
    API-->>C2: HTTP 409 Conflict (nothing reserved or charged)
    API->>API: External Cashfree POST /orders (outside DB TX)
    API->>DB: TX2(A): INSERT payment (PENDING), idempotency=COMPLETED
    API-->>C1: HTTP 200 OK (payment session ready)
```

### D. Reservation Expiry Sweeper
- `@Scheduled(fixedDelay = 60_000)` runs `OrderService.expireStaleReservations()`.
- Deduplicates expired `order_id`s, locks each `Order` with `PESSIMISTIC_WRITE` (`FOR UPDATE`), re-checks that active reservations are still expired **and** the order is still `PENDING_PAYMENT` / `PAYMENT_FAILED`, restores `stock_quantity` (incrementing `version`), marks reservations `EXPIRED`, and transitions `PENDING_PAYMENT` → `EXPIRED`. This locking prevents racing with a concurrent payment confirmation webhook.

---

## 5. Payment Confirmation, Techniques & Gateway Integration

### How Cashfree Connects with Backend APIs
All gateway logic is isolated behind the `PaymentGateway` interface implemented by `CashfreePaymentGateway`:

| Operation | Direction | Endpoint / Headers |
| --- | --- | --- |
| **Create payment session** | Backend → Cashfree | `POST {CASHFREE_BASE_URL}/orders` with `x-client-id`, `x-client-secret`, `x-api-version`, `x-idempotency-key` (SHA-256 key hash), server-calculated `order_amount`, `order_currency: "INR"`, `return_url`, `notify_url` |
| **Server-side status check** | Backend → Cashfree | `GET {CASHFREE_BASE_URL}/orders/{providerOrderId}/payments` (invoked by `POST /api/v1/payments/{paymentId}/verify`) |
| **Async webhook event** | Cashfree → Backend | `POST /api/v1/payments/webhook` with `x-webhook-signature` & `x-webhook-timestamp` |
| **Initiate refund** | Backend → Cashfree | `POST {CASHFREE_BASE_URL}/orders/{providerOrderId}/refunds` (invoked by `POST /api/v1/admin/orders/{id}/refund`) |

When `CASHFREE_APP_ID` or `CASHFREE_SECRET_KEY` is missing, `CashfreePaymentGateway` **fails closed with HTTP `503 Service Unavailable`** (it never simulates fake payment success).

### End-to-End Payment & Confirmation Flow

```mermaid
sequenceDiagram
    participant UI as React Client
    participant API as PaymentController / PaymentService
    participant DB as PostgreSQL 17
    participant CF as Cashfree PG API

    UI->>API: POST /api/v1/payments/initiate (Idempotency-Key)
    API->>DB: TX1: Begin idempotency, lock Order, reserve stock (5m), COMMIT
    API->>CF: POST /orders (outside DB TX, 15s timeout)
    alt Cashfree fails / times out
        CF-->>API: Error / timeout
        API->>DB: TX2a: Release reservation, mark idempotency=FAILED
        API-->>UI: HTTP 502 Bad Gateway
    else Cashfree returns payment_session_id
        CF-->>API: payment_session_id
        API->>DB: TX2b: Save payment (PENDING), idempotency=COMPLETED
        API-->>UI: HTTP 200 OK (PaymentResponse)
    end

    Note over UI,CF: Browser return (/checkout/result) NEVER confirms an order.

    par Authoritative Confirmation Paths
        CF->>API: POST /api/v1/payments/webhook (x-webhook-signature, x-webhook-timestamp)
        API->>API: Verify HMAC-SHA256(timestamp + rawBody) via MessageDigest.isEqual
        API->>DB: TX: Lock Payment & Order FOR UPDATE -> applyVerifiedGatewayState()
    and Manual / Fallback Check
        UI->>API: POST /api/v1/payments/{paymentId}/verify
        API->>CF: GET /orders/{providerOrderId}/payments (outside DB TX)
        API->>DB: TX: Lock Payment & Order FOR UPDATE -> applyVerifiedGatewayState()
    end
```

### Payment Security & Reliability Techniques Used
1. **No DB Locks Across External HTTP Calls**: `PaymentService` uses `TransactionTemplate` so `initiatePayment()`, `verifyPayment()`, and `refundOrder()` never hold HikariCP connections or PostgreSQL `FOR UPDATE` row locks while waiting on Cashfree (15s timeout).
2. **Authoritative Server Amounts**: `order_amount` is always read from the server-persisted `orders.total_amount` (never from frontend payloads).
3. **Constant-Time Webhook Signature Verification**: Computes `Base64(HMAC-SHA256(timestamp + rawBody, webhookSecret))` and compares using `MessageDigest.isEqual(...)` to prevent timing attacks. Invalid or missing headers return `401 Unauthorized`.
4. **Amount & Currency Verification Without Rollback**: On a `SUCCESS` event where currency ≠ `INR` or `gatewayAmount != payment.amount`, `applyVerifiedGatewayState()` **commits** `payment.status = REVIEW_REQUIRED` and `order.status = REFUND_PENDING` (does **not** throw inside the transaction and roll back the flag!).
5. **Pessimistic Row Locking on State Mutations**: Both `processWebhook()` and `verifyPayment()` reload and lock `Payment` (`FOR UPDATE`) and `Order` (`FOR UPDATE`) before applying transitions, preventing concurrent webhook-vs-verify races.
6. **Terminal-State & Out-of-Order Protection**: Once a payment reaches `SUCCESS`, `REFUNDED`, `REVIEW_REQUIRED`, or `REFUND_PENDING`, late/replayed `FAILED` or `EXPIRED` events are ignored.
7. **Late Success After Expiry**: If a `SUCCESS` webhook arrives after a 5-minute reservation expired, the backend attempts to re-reserve stock; if stock is gone, it flags `payment = REVIEW_REQUIRED` and `order = REFUND_PENDING` for manual refund.
8. **Safe Refund State Machine**: Admin refunds (`/api/v1/admin/orders/{id}/refund`) lock both `Order` and `Payment`, commit `REFUND_PENDING` to prevent duplicate concurrent refunds, call Cashfree outside the transaction, then mark both `REFUNDED` (or restore previous statuses if Cashfree rejects the call). Direct `PATCH /status` transitions from `REFUND_PENDING` → `REFUNDED` are blocked (`400 Bad Request`).
9. **Zero Card Data Storage**: No card numbers, CVVs, or sensitive payment credentials touch the database or logs.

---

## 6. Security & Upload Controls

- **Authentication**: Separate `admins` and `customers` tables; `BCryptPasswordEncoder(12)`; stateless `HS256` JWT (15-min TTL, Base64/Base64URL secret ≥ 32 bytes, claims `sub`, `name`, `type`, `iat`, `exp`, `jti`, validated against DB `ACTIVE` status on every request).
- **Email OTP**: Single `OtpService` — `SecureRandom` 6-digit codes, BCrypt-hashed, 5-min expiry, max 5 attempts, 60-sec resend cooldown, max 3 resends, per-`(purpose:email)` synchronization, purpose-bound (`CUSTOMER_REGISTRATION`, `ADMIN_LOGIN`, `PASSWORD_RESET`), never logged or returned in API responses.
- **Brute-Force Lockout**: 5 failed logins lock `(accountType:email)` for 15 minutes (`429 Too Many Requests`).
- **Headers & CORS**: Explicit CORS allowlist (`CORS_ORIGIN`, exposes `X-Cart-Token` and `X-Request-Id`), `Content-Security-Policy`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: strict-origin-when-cross-origin`, `Permissions-Policy`, and conditional HSTS (`HSTS_ENABLED=true` in HTTPS production).
- **Secure Image Uploads (`FileValidator` + `FileStorageService`)**: Allows **only** `JPG`, `JPEG`, `PNG` (≤ 5 MB each, 1–10 files/request), blocks double extensions and path traversal, checks MIME + binary magic bytes, validates dimensions (`≤ 10,000 px`, `≤ 40 MP`) via `ImageReader` **before** decoding pixels (prevents decompression-bomb OOM), stores files outside PostgreSQL under `uploads/images/` as `image_name_timestamp.ext`, and serves them with `nosniff` + `Cross-Origin-Resource-Policy: cross-origin`.

---

## 7. REST API Inventory

Base prefix: `/api/v1` (plus `GET /actuator/health`)

- **Auth (`/auth`)**: `POST /register/request-otp`, `POST /register/verify-otp`, `POST /login`, `POST /otp/resend`, `POST /forgot-password`, `POST /reset-password`, `POST /admin/login`, `POST /admin/verify-otp`
- **Public Catalog (`/products`)**: `GET /products`, `GET /products/{id}`, `GET /products/images/{filename}`
- **Cart (`/cart`)**: `GET /cart`, `POST /cart/items`, `PUT /cart/items/{itemId}`, `DELETE /cart/items/{itemId}`, `POST /cart/merge` *(CUSTOMER)*
- **Customer (`/customer`, `/orders`)**: `GET /customer/me`, `PUT /customer/me`, `POST /orders`, `GET /orders`, `GET /orders/{orderId}`, `POST /orders/{orderId}/cancel`
- **Payments (`/payments`)**: `POST /payments/initiate` *(requires `Idempotency-Key`)*, `POST /payments/{paymentId}/verify`, `POST /payments/webhook` *(HMAC-signed)*
- **Admin (`/admin`, requires `ADMIN`)**: `GET /dashboard`, `GET /products`, `POST /products` *(multipart `product` + `images`)*, `PUT /products/{id}`, `PATCH /products/{id}/status`, `POST /products/{id}/images`, `DELETE /products/{id}/images/{filename}`, `GET /customers`, `GET /orders`, `PATCH /orders/{id}/status`, `GET /payments`, `POST /orders/{id}/refund`, `GET /audit-logs`

---

## 8. Database Schema (`backend/banglestore_schema.sql`)

12 tables inside the `banglestore` schema (all business PKs are `VARCHAR(50)`; `audit_logs` uses a PostgreSQL sequence):
`admins`, `customers`, `otp_verifications`, `products` (`TEXT[]` images + `version`), `carts`, `cart_items`, `orders`, `order_items` (generated `line_total`), `payments` (`JSONB` provider payload), `inventory_reservations`, `idempotency_keys` (`JSONB` response snapshot), `audit_logs` (append-only, populated by triggers).

---

## 9. Local Setup (Windows PowerShell)

### 1. Database
Create the `banglestore` database in PostgreSQL 17 and apply the schema:
```powershell
psql -h localhost -U postgres -d postgres -c "CREATE DATABASE banglestore;"
psql -h localhost -U postgres -d banglestore -v ON_ERROR_STOP=1 -f backend\banglestore_schema.sql
```

### 2. Backend Environment (`backend/Bangle-store-backend/.env`)
Copy [.env.example](backend/Bangle-store-backend/.env.example) to `.env` (never commit `.env`) and fill in:
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `JWT_SECRET` — generate a valid 32-byte Base64URL secret:
  ```powershell
  $rng = [byte[]]::new(32); [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($rng); [Convert]::ToBase64String($rng).Replace('+','-').Replace('/','_').TrimEnd('=')
  ```
- `MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, `MAIL_USERNAME`, `MAIL_PASSWORD` (**16-character Gmail App Password**, no spaces — regular Gmail passwords are rejected by Google SMTP), `MAIL_FROM` (matching `MAIL_USERNAME`)
- `CORS_ORIGIN=http://localhost:5173`
- `CASHFREE_BASE_URL`, `CASHFREE_API_VERSION`, `CASHFREE_APP_ID`, `CASHFREE_SECRET_KEY`, `CASHFREE_WEBHOOK_SECRET`, `CASHFREE_RETURN_URL`, `CASHFREE_NOTIFY_URL`

### 3. Run Backend & Frontend
```powershell
# Backend (http://localhost:8080)
Set-Location backend\Bangle-store-backend
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\gradlew.bat bootRun

# Frontend (http://localhost:5173, proxies /api -> :8080)
Set-Location frontend
npm install
npm run dev
```

### 4. Provision Initial Admin Account
There is no public admin signup endpoint. Insert your initial `ACTIVE` admin directly into `banglestore.admins` using a BCrypt (cost 12) hash and `email_verified = true`.

### 5. Build & Test
```powershell
# Backend tests (use a dedicated banglestore_test DB loaded from banglestore_schema.sql)
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:DB_URL = 'jdbc:postgresql://localhost:5432/banglestore_test?currentSchema=banglestore'
.\gradlew.bat --no-daemon test bootJar

# Frontend production build
Set-Location frontend
npm run build
```

---

## 10. Known Limitations & Production Readiness Notes
- **OTP, login-attempt, and rate-limit state** are currently process-local in memory (the existing `otp_verifications` table is phone-scoped and no unapproved table was added). For multi-instance deployments or restart durability, back them with Redis or an approved schema migration.
- **Stateless access JWTs (15-min TTL)** have no server-side revocation list or refresh-token rotation yet; a stolen token stays valid until expiry.
- **Live external integrations** require real credentials: Gmail 16-char App Password for SMTP OTP delivery, Cashfree sandbox/production keys + public HTTPS `CASHFREE_NOTIFY_URL` for live webhook delivery, and HTTPS termination with `HSTS_ENABLED=true`.
- **Vite bundle size**: `three.module` + main bundle trigger Vite's >500 kB chunk warning; lazy-loading admin routes can split it further if desired.
