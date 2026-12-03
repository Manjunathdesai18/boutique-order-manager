# Deploying Airaa to production

This guide takes the project from a local H2 install to a public HTTPS site that customers can use.

## Recommended setup

For an Indian boutique, the simplest reliable option is:

- **One Linux VPS** in an Indian region (Mumbai/Bangalore), 2 vCPU / 2–4 GB RAM
- **Docker Compose** (already in this repo) running the Spring Boot app, MySQL 8, and Nginx
- **A domain** (for example `airaa.in`) with an A record pointing at the VPS
- **HTTPS** via Cloudflare Origin Certificate or Let's Encrypt
- **A persistent volume** for product images and another for MySQL
- **Nightly off-server backups**

The existing `docker-compose.yml` already wires the app, MySQL, Nginx, the uploads volume, and the database volume together. The production profile disables the H2 console and uses MySQL.

> Important: the Docker stack starts with a **fresh MySQL database**. Your current local H2 data (products, orders, settings, admin users) is not copied automatically. Either recreate the catalogue/settings in the new admin, or migrate the data before going live.

---

## 1. Server and domain

1. Buy a domain and a VPS. Choose an Indian region if most customers are in India.
2. Point these DNS records at the VPS public IPv4 address:
   - `A  @    <VPS_IP>`
   - `A  www  <VPS_IP>`
3. Install Docker Engine + Compose plugin on Ubuntu 22.04/24.04.
4. Open only ports 22, 80, and 443 in the firewall. Do **not** expose 3306 (MySQL) or 8080 (Spring Boot) publicly.

```bash
sudo apt update
sudo apt install -y ca-certificates curl git ufw
# install Docker using Docker's official instructions, then:
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
```

2 GB RAM is the minimum. Add a 2 GB swap file if the server has only 2 GB.

---

## 2. Put the project on the server

```bash
git clone <your-repository-url> boutique
cd boutique
```

If the project is not in Git yet, create a private GitHub repository first and push it. Do not commit `.env`, `data/`, `uploads/`, or TLS private keys; they are already in `.gitignore`.

---

## 3. Create the production `.env`

```bash
cp .env.example .env
nano .env
```

Use strong, unique values:

```dotenv
APP_IMAGE=boutique-order-manager:local
APP_PUBLIC_URL=https://your-domain.com

APP_ADMIN_USERNAME=admin
APP_ADMIN_PASSWORD=<a-long-unique-password>

DB_NAME=boutique_db
DB_USER=boutique_user
DB_PASSWORD=<a-long-unique-db-password>
MYSQL_ROOT_PASSWORD=<a-different-long-root-password>
```

Notes:

- `APP_PUBLIC_URL` is used in customer emails (order links and the studio admin link). Set it to the exact HTTPS origin, without a trailing slash.
- `APP_ADMIN_PASSWORD` is used only when the owner account is first created. Changing it later in `.env` does not change an existing password; use the admin UI for that.
- Nginx is configured to set secure session cookies. The site must be opened over **HTTPS**, not plain HTTP or a raw IP.
- The app publishes no host port directly; only Nginx is exposed.
- SMS and SMTP credentials are **not** environment variables. Enter them in **Admin → Settings** after the first login so they stay write-only in the database.

---

## 4. TLS certificates

Nginx expects:

```
nginx/certs/fullchain.pem
nginx/certs/privkey.pem
```

### Option A — Cloudflare Origin Certificate (easiest)

1. Add the domain to Cloudflare and enable the orange-cloud proxy.
2. In Cloudflare → SSL/TLS → Origin Server, create an Origin Certificate for your domain.
3. Save the certificate as `nginx/certs/fullchain.pem` and the private key as `nginx/certs/privkey.pem`.
4. Set Cloudflare SSL/TLS mode to **Full (strict)** and enable **Always Use HTTPS**.

### Option B — Let's Encrypt on the VPS

Run this before starting the Docker stack so port 80 is free:

```bash
sudo apt install -y certbot
sudo certbot certonly --standalone -d example.com -d www.example.com
sudo mkdir -p nginx/certs
sudo cp /etc/letsencrypt/live/example.com/fullchain.pem nginx/certs/
sudo cp /etc/letsencrypt/live/example.com/privkey.pem nginx/certs/
sudo chown -R "$USER":"$USER" nginx/certs
```

Renewal (add to `cron`):

```bash
cd /path/to/boutique
sudo certbot renew --quiet
sudo cp /etc/letsencrypt/live/example.com/fullchain.pem nginx/certs/
sudo cp /etc/letsencrypt/live/example.com/privkey.pem nginx/certs/
docker compose exec nginx nginx -s reload
```

Replace `example.com` with your real domain.

---

## 5. Start the site

```bash
docker compose up -d --build
docker compose ps
docker compose logs -f app
```

Open `https://your-domain.com`.

First checks:

1. Log in at `/admin.html` with `APP_ADMIN_USERNAME` / `APP_ADMIN_PASSWORD`.
2. Change the owner password.
3. Open **Settings** and save:
   - Shop name, phone, address, GST/GSTIN
   - Real **UPI ID** and payee name (required for UPI checkout)
   - Optional **Razorpay live Key ID / Key Secret** (required for online cards)
4. Add real products/categories/hero media from the admin.
5. Place a small test order and verify the complete UPI, card, and COD flow.
6. Remove test orders or mark them cancelled; confirm stock is correct.

The current H2 settings (including the UPI ID) must be entered again in the production MySQL database.

### Customer OTP and email notifications

These are optional at first, but recommended before you announce the site.

1. **Customer OTP** — in Settings, choose an SMS provider, save its credentials, then enable OTP:
   - **MSG91 (India):** auth key, DLT-registered sender ID, and DLT template ID.
   - **Twilio:** Account SID, Auth Token, and a verified From number.
   - **Console** prints codes to the server log. Use it only for local testing, never in production.
2. Ask a colleague or use a second phone to complete a registration and a forgot-password reset. The OTP is valid for 10 minutes, allows five attempts, and resends are limited to one per minute and five per hour per phone.
3. **Email notifications** — in Settings, enable email, then enter SMTP host, port, security, username, password, From address, and the studio alert inbox. Save and click **Send Test Email**.
4. Place another test order with an email address and confirm the customer and studio messages appear in **Email Delivery Log**. Failed messages can be retried after fixing SMTP.

If SMS or SMTP credentials are not ready, leave those features disabled. UPI checkout, COD, and the rest of the site continue to work without them. While OTP is disabled, the “Forgot password?” link is hidden and customers who forget a password must contact the studio.

---

## 6. GitHub Actions deployment (optional)

The repo includes `.github/workflows/ci-cd.yml`. Every push to `main` runs the tests and publishes a GHCR image. The SSH deployment job is skipped until you explicitly enable it.

Create a GitHub **production** environment and these repository secrets:

| Secret | Value |
| :--- | :--- |
| `VPS_HOST` | Server IP or hostname |
| `VPS_PORT` | SSH port, usually `22` |
| `VPS_USER` | SSH user |
| `VPS_SSH_KEY` | Private deploy key |
| `VPS_DEPLOY_PATH` | Absolute path on the server, e.g. `/home/ubuntu/boutique` |

Then add a repository **variable** (Settings → Secrets and variables → Actions → Variables) named `DEPLOY_ENABLED` with the value `true`. The deploy job only runs when this variable is exactly `true`, so leave it unset while preparing the server. Once it is `true`, open **Actions → CI/CD → Run workflow** (or push to `main`) to deploy.

On the server, create the deploy directory with a `.env` that includes an `APP_IMAGE` line. The workflow updates that line with the new GHCR image tag. Keep the real `.env` only on the server.

The Nginx config and `docker-compose.yml` are copied by the workflow; certificates, `.env`, MySQL data, and uploads stay on the server.

---

## 7. Backups (do this before launch)

Back up the database and the uploads volume every night.

```bash
mkdir -p backups
docker compose exec -T mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers "$MYSQL_DATABASE"' \
  > "backups/db-$(date +%F-%H%M).sql"

docker compose exec -T app tar czf - -C /app/uploads . \
  > "backups/uploads-$(date +%F-%H%M).tgz"
```

Then copy `backups/` to cloud storage (S3, Backblaze B2, Google Drive via rclone, or another server). Keep at least 7 daily and 4 weekly copies. Test a restore before you need it.

Never run `docker compose down -v` on production: `-v` deletes the MySQL and uploads volumes.

---

## 8. Updating the site

```bash
cd boutique
# take a backup first
git pull
docker compose up -d --build
docker compose logs -f app
```

Flyway applies new migrations automatically at startup. The H2/MySQL vendor-specific migration folders are configured in `application.properties` with `classpath:db/vendor/{vendor}`.

---

## 9. Managed platform alternative

If you do not want to manage a Linux server, use a Docker-friendly platform such as Railway or Render:

1. Push the project to GitHub.
2. Create a new service from the repository; it will use the `Dockerfile`.
3. Add a managed MySQL database.
4. Set environment variables:
   - `SPRING_PROFILES_ACTIVE=docker`
   - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`
   - `APP_ADMIN_USERNAME`, `APP_ADMIN_PASSWORD`
   - `APP_PUBLIC_URL=https://your-domain.com`
   - `COOKIE_SECURE=true`
5. Mount a persistent disk at `/app/uploads`.
6. Add your custom domain and enable the platform's HTTPS.
7. Confirm the service routes to the app's internal port. The Docker profile uses `APP_INTERNAL_PORT` (default `8080`).

PaaS is quicker to start, but usually costs more at this scale and gives you less control over MySQL backups. A small VPS is normally better value for a single boutique.

---

## 10. Production launch checklist

### Must fix before customers use it

- [ ] Domain + valid HTTPS certificate; HTTP redirects to HTTPS
- [ ] Strong owner/admin password; default `boutique123` is not in use
- [ ] Real UPI ID or Razorpay live keys configured and test order completed
- [ ] OTP enabled with a real SMS provider, or deliberately left disabled
- [ ] SMTP configured, test email received, and Email Delivery Log checked
- [ ] MySQL data and `/app/uploads` backed up off-server
- [ ] Privacy policy, terms, shipping policy, return/refund policy, and contact page published
- [ ] Customer order confirmations and status emails verified end to end
- [ ] Customer registration requires OTP before linking an existing customer account
- [ ] Analytics and Search Console installed
- [ ] Test checkout, stock decrement, cancel/restock, and admin payment verification

### Strongly recommended

- [ ] Shipping charges, delivery estimates, and tracking numbers (Shiprocket/Delhivery) if you deliver outside your city
- [ ] Razorpay webhook so card payments finalise even if the customer closes the browser
- [ ] WhatsApp or SMS order updates in addition to email
- [ ] Login/registration rate limiting and bot protection
- [ ] Nightly backup verification and uptime monitoring
- [ ] Real product photography, size charts, and fabric care details
- [ ] SEO: meta description, Open Graph tags, `robots.txt`, `sitemap.xml`, product-specific URLs
- [ ] Image compression/WebP + CDN (Cloudflare is enough to start)
- [ ] GST invoice PDF and sales/stock reports

### Useful growth features later

- Coupons, gift cards, free-shipping thresholds
- Reviews with photos and customer testimonials
- Abandoned-bag WhatsApp/email reminders
- Loyalty/referral programme
- Made-to-measure storefront products linked to tailoring orders
- Returns/exchanges workflow
- Multi-language storefront (English/Kannada/Hindi)
- Google Business Profile, Instagram lookbook, and in-store QR code linking to the site

---

## Current project caveats

- **H2 is for local development only.** The Docker profile uses MySQL 8; use it for the public site.
- **OTP and email need owner-supplied credentials.** The code is ready, but real SMS/SMTP delivery cannot be tested until you enter a provider account in Settings. Console OTP is for local development only.
- **No Razorpay webhook.** Card payments are confirmed in the browser callback. If the customer closes the tab after paying, verify the payment in Razorpay and mark it paid in **Online Orders**.
- **Email delivery is retried, not guaranteed.** The outbox retries five times; failed messages stay in **Email Delivery Log** for manual retry. There is no bounce/complaint handling.
- **CSRF is disabled.** This is acceptable for the current same-origin cookie app behind Nginx, but add CSRF protection if you expose the API to third-party clients.
- **Uploaded media is not optimised.** Large product photos/reels will slow the storefront; compress images and consider a CDN.
