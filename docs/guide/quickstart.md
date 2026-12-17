# Quick Start

Get 48ID running locally in under 5 minutes.

## Prerequisites

- **Java 21+** ([Download](https://adoptium.net/))
- **Docker & Docker Compose** ([Download](https://www.docker.com/))
- **SMTP server** (or use [Mailpit](https://mailpit.axllent.org/) for local testing)

## Step 1: Clone the repository

```bash
git clone https://github.com/mrvin100/48id.git
cd 48id
```

## Step 2: Configure environment

Copy the example environment file:

```bash
cp .env.example .env
```

This creates your local configuration with sensible defaults for development.

Edit `.env` for your local environment. Minimum configuration:

```env
# Database (docker-compose maps PostgreSQL to 5433)
DATABASE_URL=jdbc:postgresql://localhost:5433/fortyeightid
DATABASE_USERNAME=fortyeightid
DATABASE_PASSWORD=fortyeightid

# Redis
REDIS_HOST=localhost
REDIS_PORT=6379

# JWT
JWT_ISSUER=http://localhost:8080
JWT_RSA_PUBLIC_KEY=file:dev-keys/public.pem
JWT_RSA_PRIVATE_KEY=file:dev-keys/private.pem

# Mail (use Mailpit for local dev)
MAIL_HOST=localhost
MAIL_PORT=1025
MAIL_FROM=no-reply@48id.local
MAIL_LOGIN_URL=http://localhost:3000/login
MAIL_RESET_PASSWORD_URL=http://localhost:3000/reset-password
```

## Step 3: Start infrastructure

```bash
docker compose up -d db redis mailpit
```

This starts:
- PostgreSQL on `localhost:5433` (mapped to avoid conflicts with local installs)
- Redis on `localhost:6379`
- Mailpit (email testing) on `localhost:1025` (SMTP) and `localhost:8025` (Web UI)

> **Note:** Docker Compose automatically loads environment variables from your `.env` file. The services use the same configuration as your local development setup. The `docker-compose.yml` also defines an `app` service that builds and runs 48ID in a container. Use `docker compose up -d` (without specifying services) to start everything including the app container.

## Step 4: Run the application

Linux/macOS:
```bash
./gradlew bootRun
```

Windows:
```powershell
.\gradlew.bat bootRun
```

The application will:
1. Connect to PostgreSQL on port `5433`
2. Run Flyway database migrations
3. Start the Spring Boot application on port `8080`

## Step 5: Verify it's working

Open these URLs in your browser:

- **Health check:** http://localhost:8080/actuator/health
- **API reference:** http://localhost:8080/api/v1/docs
- **OpenAPI JSON:** http://localhost:8080/api-docs/integration
- **JWKS:** http://localhost:8080/.well-known/jwks.json

You should see:

```json
// http://localhost:8080/actuator/health
{
  "status": "UP"
}
```

### Email Testing with Mailpit

Mailpit captures all outgoing emails for local testing:

- **SMTP Server:** `localhost:1025` (configured in `.env`)
- **Web UI:** http://localhost:8025

All activation emails, password reset emails, and other notifications will appear in the Mailpit web interface instead of being sent to real email addresses.

## Step 6: Test the API

### Create the first admin (one-time setup)

48ID creates its first admin through a public bootstrap endpoint. It works only while no admin exists, then turns itself off.

Check that it is available:

```bash
curl http://localhost:8080/api/v1/auth/bootstrap/available
# {"available":true}
```

Create the admin. You can also send this request from the API reference at http://localhost:8080/api/v1/docs (Authentication, then `POST /auth/bootstrap`).

```bash
curl -X POST http://localhost:8080/api/v1/auth/bootstrap \
  -H "Content-Type: application/json" \
  -d '{
    "matricule": "K48-B0-1",
    "email": "admin@k48.io",
    "name": "System Administrator",
    "password": "Admin1234"
  }'
```

Rules the request must follow:

- `matricule` uses the format `K48-B{n}-{seq}`.
- `password` has 8 to 128 characters, with at least one lowercase letter, one uppercase letter and one digit.
- `email` must not belong to another user.

A `409` response means an admin already exists, so bootstrap is closed. Sign in with that admin, or reset its password as shown below.

### Reset a local admin password (development only)

If an admin exists but nobody knows its password, set a new BCrypt hash directly in the local database. The hash below is `admin123`.

```bash
docker exec -it 48id-db psql -U fortyeightid -d fortyeightid
```

```sql
UPDATE users
SET password_hash = '$2a$10$g11lEWw9WznOl4F6PlciBOFNwIsE81ei87nwiC99yDcDfa0Qrtdjm', -- admin123
    status = 'ACTIVE',
    requires_password_change = false
WHERE matricule = 'K48-B0-1';
```

To use another password, generate its hash with any BCrypt tool (cost 10 or 12) and paste it in place of the one above. Never do this on a shared or production database: use the admin portal's password reset there.

### Login with the admin user

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "matricule": "K48-B0-1",
    "password": "Admin1234"
  }'
```

Response:
```json
{
  "access_token": "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9...",
  "refresh_token": "...",
  "token_type": "Bearer",
  "expires_in": 900,
  "requires_password_change": false,
  "user": {
    "id": "...",
    "matricule": "K48-B0-1",
    "name": "System Administrator",
    "role": "ADMIN",
    "batch": "2024",
    "specialization": "Administration"
  }
}
```

### Get your profile

```bash
curl -X GET http://localhost:8080/api/v1/me \
  -H "Authorization: Bearer YOUR_ACCESS_TOKEN"
```

## Step 7: Optional — Email Testing with Mailpit

Mailpit is already included in the docker-compose setup and provides a modern email testing interface:

- **Web UI:** http://localhost:8025
- **SMTP Server:** `localhost:1025` (already configured)

All emails (activation, password reset, etc.) will appear in the Mailpit web interface instead of being sent to real addresses.

- **SMTP server:** `localhost:1025`
- **Web UI:** http://localhost:8025

Update `.env`:
```env
MAIL_HOST=localhost
MAIL_PORT=1025
```

## Troubleshooting

### Port already in use

If port 8080 is already in use, change it in `.env`:
```env
SERVER_PORT=8081
```

### Database connection error

Make sure PostgreSQL is running:
```bash
docker ps | grep 48id-postgres
```

If not running:
```bash
docker compose up -d db
```

### Redis connection error

Make sure Redis is running:
```bash
docker ps | grep redis
```

If not running:
```bash
docker compose up -d redis
```

## Next Steps

- **[API Overview](../api/overview.md)** — Explore all available endpoints
- **[Authentication Guide](authentication.md)** — Understanding auth flows
- **[Integration Guide](integration.md)** — Integrate your application
- **[Contributing](../../CONTRIBUTING.md)** — Set up development environment
