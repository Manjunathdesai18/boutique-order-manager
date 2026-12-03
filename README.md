# Airaa — Boutique, Tailoring & E-Commerce Platform

A production-ready Spring Boot platform for the **Airaa** boutique. It replaces paper measurement books and handwritten order slips with reusable measurement cards, multi-garment order slips, a payment ledger, tailor workload tracking, inventory movements, printable receipts with UPI QR codes, and role-based staff access.

---

## Screenshots

_Seeded demo catalog, captured from the local application._

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/storefront-home.png" alt="Airaa storefront homepage with hero and categories"></td>
    <td width="50%"><img src="docs/screenshots/admin-dashboard.png" alt="Admin dashboard with order KPIs and revenue chart"></td>
  </tr>
  <tr>
    <td colspan="2"><img src="docs/screenshots/storefront-collection.png" alt="Storefront product collection with category filters"></td>
  </tr>
  <tr>
    <td width="68%"><img src="docs/screenshots/storefront-product.png" alt="Product detail modal with size, quantity and add to bag"></td>
    <td width="32%"><img src="docs/screenshots/storefront-mobile.png" alt="Responsive mobile storefront"></td>
  </tr>
</table>

---

## Feature Overview

### 1. Multi-item order slips
- An order can contain any number of garment line items (blouse, kurti, lehenga, saree fall, alteration, ...).
- Each item has its own quantity, unit price, fabric notes, tailor, piece-rate wage, and stitching status.
- The order-level status is **derived** from its items, so the slip always shows the earliest unfinished workshop stage. Changing the order status cascades to every item.

### 2. Customer measurements and history
- Reusable measurement cards covering upper body, blouse fit (front/back neck, apex, blouse waist), and lower body (waist-to-knee, salwar, palazzo, lehenga, bottom round).
- A measurement snapshot is frozen onto the order at booking time, so later edits never rewrite history.
- Updating a customer's measurements archives the previous values as an immutable `MeasurementHistory` entry.

### 3. Billing, payment ledger, and UPI QR
- Line-item totals, subtotal, GST (from boutique settings, default `0%`), total, paid amount, and balance are calculated server-side.
- Every payment is stored as a `PaymentTransaction` (mode, reference/UTR, note, timestamp). The order's `advancePaid` is a denormalized sum of that ledger.
- Overpayment is rejected; partial payments are fully supported.
- A UPI QR code is generated offline with ZXing and embedded in the order detail and printable receipt.
- Receipts are print-optimized and include line items, GST, payment history, and the balance QR.

### 4. Tailors and workload
- Maintain karigar/tailor profiles with specialty, phone, daily capacity, default piece rate, and active status.
- Assign a tailor per garment line item and override the wage for that piece.
- Live workload cards show active pieces vs. daily capacity, pieces due today, completed pieces, earned wages, and pending wages.

### 5. Trial dates and reference photos
- Every order can carry a trial/fitting date alongside the delivery date.
- The dashboard exposes a **Fittings · Next 3 Days** KPI and a `trial_due` order filter.
- Design reference photos can be uploaded per order (JPEG/PNG, up to 5 MB each) and are served only through an authenticated endpoint.

### 6. Inventory
- Fabric, lining, trim/lace, ready-made, and accessory stock items with SKU, unit, supplier, cost, and selling price.
- Stock movements (`IN`, `OUT`, `ADJUSTMENT`) with reason and running quantity.
- Low-stock filtering and reorder levels.

### 7. Boutique settings
- Shop name, tagline, phone, address, WhatsApp country code, GST %, GSTIN, UPI ID, and UPI payee name are stored in the database and editable from the UI.
- The login screen reads public branding from `GET /api/public/branding`, so the real shop name is shown before authentication.
- The frontend no longer hard-codes shop details; receipts, reminders, and headings all use saved settings.

### 8. Public storefront, online orders, and notifications
- Mobile-first storefront at `/` with categories, hero media, search, product detail, wishlist, bag, and checkout.
- UPI QR, optional Razorpay card payments, and pay-at-store/COD; stock is validated and deducted atomically per product.
- Optional OTP phone verification for customer registration and self-service password reset (MSG91, Twilio, or a console sender for local development).
- Transactional email outbox with scheduled delivery, retry log, and automatic customer/studio updates when an order is placed, paid, or changes status.

### 9. Users and roles
- Database-backed authentication with four roles: `OWNER`, `STAFF`, `TAILOR`, and `CUSTOMER`.
- Owners can create/disable users and change roles. All users can change their own password.
- Owner-only actions: user management, settings updates, deleting tailors, and deleting inventory.

### 10. Collision-safe order numbers
- Order numbers use the human-readable `ORD-<year>-<sequence>` format.
- Sequences live in an `order_sequences` table and are incremented under a `PESSIMISTIC_WRITE` lock in a dedicated `REQUIRES_NEW` transaction, so concurrent bookings cannot duplicate a number.

### 11. Search, filtering, pagination, and export
- Server-side pagination for orders and customers via a stable `PagedResponse<T>` shape.
- Search by order number, customer name/phone, garment, SKU, or supplier.
- Status tabs plus quick filters for urgent, overdue, due today, and fittings due.
- CSV export includes line items, trial dates, and payment columns.

### Additional polish
- Dashboard KPIs, monthly revenue/order chart (Chart.js), and an urgent deliveries table.
- One-click WhatsApp reminders that use the saved country code and shop name.
- Idempotent demo data loader: users, settings, tailors, inventory, three customers, and six sample orders.
- Flyway versioned migrations, strict JPA schema validation, and database indexes for the common dashboard and listing queries.
- Write-only payment/SMS/SMTP secrets in the admin API; the public storefront settings endpoint never exposes them.

---

## Tech Stack

| Layer | Technology |
| :--- | :--- |
| **Backend** | Java 17+, Spring Boot 3.3.5 (Web, Data JPA, Validation, Security) |
| **Database** | H2 file persistence by default; MySQL 8+ profile for Docker |
| **Migrations** | Flyway (`V1`–`V5`; `V4` has H2/MySQL vendor variants) |
| **QR Codes** | ZXing (`core` + `javase`) |
| **Frontend** | HTML5, CSS3, vanilla JavaScript (Fetch API), Chart.js 4 |
| **Testing** | JUnit 5, Mockito, Spring Boot MockMvc, H2 in-memory |
| **Deployment** | Docker, Docker Compose, Nginx TLS reverse proxy, GitHub Actions |

---

## Project Structure

```
boutique-order-manager/
├── src/main/java/com/boutique/manager/
│   ├── config/          # DataLoader seed data
│   ├── controller/      # REST controllers (auth, orders, customers, ...)
│   ├── dto/             # Records for requests and responses
│   ├── exception/       # API exception handling
│   ├── model/           # JPA entities and enums
│   ├── repository/      # Spring Data repositories
│   ├── security/        # Security configuration and user details
│   └── service/         # Business logic (orders, billing, photos, ...)
├── src/main/resources/
│   ├── db/migration/    # Common Flyway migrations (V1–V3, V5)
│   ├── db/vendor/       # H2/MySQL-specific migrations (V4)
│   ├── static/          # storefront, admin, customer/tailor portals
│   └── application*.properties
├── src/test/java/       # Unit and integration tests
├── docker-compose.yml
├── Dockerfile
└── run-app.bat / run-tests.bat
```

---

## Getting Started

### Prerequisites
- **Java 17** or newer (`java -version`)
- **Apache Maven 3.8+** (`mvn -version`)

### Run locally (H2, zero setup)
```bash
cd boutique-order-manager
mvn spring-boot:run
```

Open **http://localhost:8080**.

On Windows you can also double-click `run-app.bat` (it pins the JDK/Maven paths used on this machine).

### Default credentials
Configured in `src/main/resources/application.properties`:

| Username | Password | Role |
| :--- | :--- | :--- |
| `admin` | `boutique123` | `OWNER` |

> **Security note:** Change `app.admin.username` / `app.admin.password` (or provide environment variables) before exposing the app on a shared network. The password is only used to seed the first owner account.

### Build a standalone JAR
```bash
mvn clean package -DskipTests
java -jar target/boutique-order-manager-1.0.0.jar
```

### Inspect the local H2 database
While the app is running, open **http://localhost:8080/h2-console**:

- **JDBC URL:** `jdbc:h2:file:./data/boutique_db;AUTO_SERVER=TRUE`
- **User Name:** `sa`
- **Password:** *(leave blank)*

### Docker Compose (MySQL + Nginx HTTPS)
```bash
cp .env.example .env
# Edit .env with strong passwords and place TLS certs in nginx/certs/
docker compose up -d --build
```

---

## Configuration

| Property | Default | Purpose |
| :--- | :--- | :--- |
| `server.port` | `8080` | HTTP port |
| `spring.datasource.url` | `jdbc:h2:file:./data/boutique_db` | H2 persistence location |
| `spring.jpa.hibernate.ddl-auto` | `validate` | Schema is owned by Flyway |
| `spring.flyway.enabled` | `true` | Run versioned migrations on startup |
| `spring.servlet.multipart.max-file-size` | `25MB` | Multipart ceiling; media service enforces 5MB images/25MB reels |
| `app.upload.dir` | `./uploads` | Directory for order photos and storefront media |
| `app.public-url` | `http://localhost:8080` | Base URL used in order emails |
| `app.otp.expose-code` | `true` locally, `false` in Docker | Return the OTP in the API response for local testing only |
| `app.notifications.enabled` | `true` | Run the queued-email dispatcher |
| `app.admin.username` | `admin` | Seeded owner username |
| `app.admin.password` | `boutique123` | Seeded owner password |
| `app.settings.*` | see `DataLoader` | Initial shop branding/GST/UPI values |

SMS, SMTP, Razorpay, UPI, and store-contact details are stored in the database and edited in **Admin → Settings**. Secret fields (`razorpayKeySecret`, `smsApiKey`, `smsApiSecret`, `smtpPassword`) are write-only in the API; the public `/api/store/settings` response omits them entirely.

The Docker profile (`application-docker.properties`) switches to MySQL and reads database/admin credentials from environment variables (`DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD`, `COOKIE_SECURE`).

---

## API Reference

All endpoints are JSON unless noted. Most require an authenticated session cookie.

### Authentication
| Method | Path | Notes |
| :--- | :--- | :--- |
| `POST` | `/api/auth/login` | Body: `{ "username", "password" }` |
| `POST` | `/api/auth/logout` | Invalidate session |
| `GET` | `/api/auth/me` | Current user, role, and full name |
| `POST` | `/api/auth/change-password` | Current + new password |
| `POST` | `/api/auth/register-customer` | Customer registration; requires `otp` when OTP is enabled |
| `POST` | `/api/auth/otp/request` | Body: `{ "phone", "purpose": "REGISTER" \\| "RESET_PASSWORD" }` |
| `POST` | `/api/auth/password-reset/confirm` | Body: `{ "phone", "otp", "newPassword" }` |

### Public
| Method | Path | Notes |
| :--- | :--- | :--- |
| `GET` | `/api/public/branding` | Shop name/tagline for the login screen |

### Orders
| Method | Path | Notes |
| :--- | :--- | :--- |
| `GET` | `/api/orders?page=&size=&search=&status=&filter=` | Paged order list |
| `GET` | `/api/orders/export?search=&status=&filter=` | CSV download |
| `GET` | `/api/orders/{id}` | Full slip with items, payments, photos, snapshot, QR |
| `POST` | `/api/orders` | Create a multi-item order |
| `PATCH` | `/api/orders/{id}` | Update trial/delivery dates and notes |
| `PATCH` | `/api/orders/{id}/status` | Set order status (cascades to items) |
| `PATCH` | `/api/orders/{id}/items/{itemId}/status` | Per-garment status |
| `PATCH` | `/api/orders/{id}/items/{itemId}/tailor` | Assign tailor + wage |
| `PATCH` | `/api/orders/{id}/payment` | Record a ledger payment |
| `POST` | `/api/orders/{id}/photos` | Multipart design photo |
| `GET` | `/api/orders/{id}/photos/{photoId}` | Authenticated image stream |
| `DELETE` | `/api/orders/{id}/photos/{photoId}` | Remove a photo |
| `DELETE` | `/api/orders/{id}` | Delete an order |

### Customers, tailors, inventory, users, settings
| Method | Path | Notes |
| :--- | :--- | :--- |
| `GET/POST` | `/api/customers` | Paged list / create |
| `GET/PUT/DELETE` | `/api/customers/{id}` | Profile, measurements, history |
| `GET/POST` | `/api/tailors` | List / create |
| `PUT/DELETE` | `/api/tailors/{id}` | Update / delete (owner for delete) |
| `GET/POST` | `/api/inventory` | List with filters / create |
| `PUT/DELETE` | `/api/inventory/{id}` | Update / delete (owner for delete) |
| `POST` | `/api/inventory/{id}/adjust` | `IN`, `OUT`, or `ADJUSTMENT` movement |
| `GET` | `/api/inventory/{id}/movements` | Stock movement history |
| `GET/POST` | `/api/users` | Owner-only user list / create |
| `PATCH` | `/api/users/{id}` | Update role or active flag |
| `GET/PUT` | `/api/settings` | Read / update boutique settings |
| `GET` | `/api/dashboard/summary` | KPI totals |
| `GET` | `/api/dashboard/monthly?months=` | Revenue/order series |

---

## Database and Migrations

Flyway owns the schema. Hibernate runs with `ddl-auto=validate`, so an outdated database fails fast instead of silently drifting.

- `V1__init_schema.sql` creates users, settings, customers, measurements, measurement history, tailors, inventory, stock movements, orders, order items, payments, photos, sequences, and order sequences.
- `V2__performance_indexes.sql` adds indexes for order status/dates, customer phone, item status, payment lookups, and inventory low-stock queries.
- `V3__storefront_and_portals.sql` adds categories, products/images, hero banners, shop orders, wishlist, portal links, and the `CUSTOMER` role.
- `V4__payments_and_gateway.sql` adds online payment fields and Razorpay settings. It has separate H2 and MySQL variants under `db/vendor/`; keep each file byte-identical after it has been applied.
- `V5__customer_verification_and_notifications.sql` adds OTP challenges, SMS settings, SMTP settings, the email outbox, and `shop_orders.customer_email`.

If you start from a database created before Flyway was introduced and validation fails, stop the app and either delete or rename the local `data/` directory. The demo loader recreates sample data on the next start. To keep old data, back up `data/` first and add the missing columns manually.

---

## Running Tests

Tests use an isolated in-memory H2 database (`application-test.properties`), so your local `./data/` files are untouched.

```bash
mvn test
```

The suite covers:

- Authentication and role-protected endpoints (`AuthControllerIntegrationTest`)
- Customer OTP registration, replay rejection, password reset, and account-enumeration protection (`CustomerOtpIntegrationTest`)
- Checkout, stock, payments, public-settings secret filtering, and role isolation (`StorefrontIntegrationTest`)
- Order email outbox rows for customer and studio alerts (`NotificationIntegrationTest`)
- Dashboard summary and monthly analytics (`DashboardAnalyticsIntegrationTest`)
- Order creation, GST, ledger payments, status derivation, tailor assignment (`OrderServiceTest`)
- Customer measurement mapping, history archiving, pagination (`CustomerServiceTest`)

Expected result: **42 tests, 0 failures, 0 errors**.

---

## Operational Notes

- **Photos and product media** are written under `app.upload.dir`; the directory must be writable. Back it up together with the database.
- **Uploads are not public.** Order reference photos are streamed only through authenticated endpoints; storefront product/category/banner media is public.
- **Sessions** are cookie-based. Set `COOKIE_SECURE=true` when serving over HTTPS.
- **OTP codes** are stored only as BCrypt hashes. Attempts, expiry, resend cooldown, and per-phone hourly limits are enforced server-side; expired challenges are pruned by the scheduler.
- **Email is queued, not sent inline.** Order changes write to `notification_outbox`; a scheduled dispatcher sends up to 20 messages per run and retries failures five times. If SMTP is not configured, messages are marked `SKIPPED` and remain visible in **Email Delivery Log**.
- **Secrets are write-only.** Re-saving Settings without typing a saved Razorpay/SMS/SMTP secret keeps the existing value; changing the Razorpay key ID or SMTP host clears the stale secret unless a new one is supplied.
- **CSRF is disabled** because the API is session+JSON and is intended to sit behind the same-origin Nginx proxy. If you expose the API to third-party browsers, add CSRF protection.
- **Sample data** is seeded only when the relevant tables are empty, so restarting the app will not duplicate users, tailors, inventory, or orders.

---

## License

Internal boutique management project. Add a license before distributing publicly.

---

# Airaa Multi-Role Storefront & Portals

`/` is now a **publicly accessible, mobile-first e-commerce storefront** for **Airaa** (no login to browse). The existing boutique/tailoring admin dashboard is preserved at **`/admin.html`**.

## Pages

| Route | Audience | Notes |
| :--- | :--- | :--- |
| `/` | Guest | **Airaa** storefront: sticky header (hamburger drawer, serif wordmark + subtitle, wishlist/cart badges), full-width search (`What are you looking for?`, live `/api/store/products?search=`), circular category strip (Sarees/Lehengas/Blouses/Bangles/Kids Wear + owner-added), full-bleed hero reel/banner with play/pause + caption, Track-Tailoring bar, category pills + sort, 2?4 col product grid, product detail modal, slide-out bag, checkout, login/register |
| `/customer.html` | `ROLE_CUSTOMER` | Customer portal: visual stepper `RECEIVED?CUTTING?STITCHING?READY?DELIVERED`, per-item statuses, trial/delivery, payment ledger, UPI QR balance, frozen measurement card, online shop orders, wishlist |
| `/tailor.html` | `ROLE_TAILOR` | Tailor portal: only my assigned pieces sorted by urgency, measurement snapshot + reference photos, one-click `CUTTING?STITCHING?READY`, daily capacity + piece-rate earnings (today/week/month/total/pending); **no** shop revenue, no other queues, no customer billing |
| `/admin.html` | `ROLE_OWNER`/`ROLE_STAFF` | Full boutique dashboard **+ Storefront Manager**: Products Catalog (multi-image drag-drop, set-primary, MRP/price/sizes/stock/active), Homepage Manager (circular categories + hero image/MP4 reel, toggle/order), Online Shop Orders (status + UPI-verified payment + WhatsApp), User Management (create tailor login linked to tailor, reset password) |

## Roles

`OWNER`, `STAFF`, `TAILOR`, `CUSTOMER`. Single login routes each role to its portal. Customer self-registration links an existing `customers` row by 10-digit phone only after the phone is verified with an OTP when OTP is enabled (`POST /api/auth/register-customer`). Password reset uses the same OTP channel. Tailor logins are created by Owner/Staff linked to a `tailors` record. Role isolation is enforced in `SecurityConfig` + scoped services (`CurrentUserService`).

## Storefront schema (Flyway `V3__storefront_and_portals.sql`)

`store_categories`, `products`, `product_images`, `hero_banners`, `shop_orders`, `shop_order_items`, `wishlist_items`, `shop_order_sequences`; `app_users` + `customer_id`/`tailor_id` + `CUSTOMER`; `order_items.completed_at`. Seeds: 5 Airaa categories, 1 hero banner, 6 sample products.

## Shop order numbering

`SHOP-<year>-NNNN` via `ShopOrderNumberGenerator` (`shop_order_sequences` + `SELECT FOR UPDATE` in `REQUIRES_NEW`) — collision-free under concurrency; cancelled orders restock.

## Checkout (atomic stock)

`@Transactional` + `PESSIMISTIC_WRITE` row lock per product; quantities aggregated per product; stock validated then decremented atomically; GST applied when enabled in Boutique Settings; `COD`/`UPI`/`CARD`; UPI `upi://pay` QR returned; optional customer email for automatic order updates; home-delivery address; totals = subtotal + GST. Stock badges: `Sold Out` / `Only N left`.

## Media storage

`MediaStorageService` (`app.upload.dir=./uploads`): `uploads/products`, `uploads/categories`, `uploads/banners`. Images `.jpg/.jpeg/.png/.webp` =5MB; hero reels `.mp4/.webm` =25MB. UUID-prefixed sanitized names; path-traversal blocked. Public `/uploads/**`; **order reference photos under `uploads/orders/**` are NOT public** (authenticated order/tailor endpoints only). Spring multipart raised to 25MB.

## REST API (additions)

**Public storefront (`/api/store/**`, permitAll)**
- `GET /api/store/home` — branding (`Airaa`, subtitle, GST, UPI, WhatsApp), categories, hero banners, featured, latest
- `GET /api/store/products` — `Pageable`, `?category=`, `?search=`, `?minPrice=`, `?maxPrice=`, `?sort=newest|price_asc|price_desc`
- `GET /api/store/products/{id}` — full product + images + stock status
- `POST /api/store/checkout` — atomic stock; returns order summary + UPI QR; accepts optional `customerEmail`
- `GET /api/store/track-tailoring?orderNumber=&phone=` — masked read-only tailoring status (no address/notes/payments)
- `GET /api/store/upi-qr?amount=&note=`, `GET /api/store/settings` (public-safe fields only), `GET /api/store/categories`

**Customer auth and account recovery (public)**
- `POST /api/auth/otp/request` — `{ phone, purpose }`; rate-limited 6-digit code, 10-minute expiry
- `POST /api/auth/password-reset/confirm` — `{ phone, otp, newPassword }`
- `POST /api/auth/register-customer` — name + 10-digit phone + password + OTP when enabled

**Customer (`/api/customer/**`, `ROLE_CUSTOMER`)**
- `GET /api/customer/tailoring-orders`, `/tailoring-orders/{id}` (own only, paginated), `/shop-orders`, `/measurements`, `/wishlist`, `POST/DELETE /wishlist/{productId}`

**Tailor (`/api/tailor/**`, `ROLE_TAILOR`)**
- `GET /api/tailor/assignments?filter=active|ready|all` (own only, urgency-sorted, measurement snapshot + scoped photos; no billing)
- `PATCH /api/tailor/items/{itemId}/status` — `CUTTING|STITCHING|READY`, only if assigned to me
- `GET /api/tailor/orders/{orderId}/photos/{photoId}` (own order), `GET /api/tailor/earnings`

**Owner CMS (`/api/admin/store/**`, `OWNER`/`STAFF`)**
- products CRUD + `POST /products/{id}/images` (multipart multi) + `/images/{imageId}/primary` + `DELETE /images/{imageId}`
- categories CRUD + `/categories/{id}/image`; banners `POST/PUT/PATCH /banners/{id}/toggle/DELETE` + `/banners/{id}/media`
- `GET /orders`, `PATCH /orders/{id}/status`, `PATCH /orders/{id}/payment-status`
- `GET /notifications`, `POST /notifications/{id}/retry`, `POST /notifications/test` — email delivery log

## Tailor piece-rate wages

Per-item `tailorWage`; `OrderItem.completedAt` set on READY/DELIVERED; earned = completed × wage; today/week(month-start?Monday)/month totals + pending on active; capacity `dailyCapacity` vs used-today. Tailors never see money totals/billing.

## User management additions

`CUSTOMER` role; nullable `app_users.customer_id` / `tailor_id`; `POST /api/users` accepts `tailorId`/`customerId`; `POST /api/users/{id}/reset-password` (OWNER).

## Docker

`./uploads` persisted as a Docker volume; `uploads/`, `data/`, `target/` gitignored.
