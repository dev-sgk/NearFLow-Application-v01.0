# NearFlow Ktor + PostgreSQL Backend (`:backend`)

## Start PostgreSQL locally
```powershell
docker compose up -d
```

## Run the Ktor Server against PostgreSQL
```powershell
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/nearflow"
$env:DATABASE_USER = "nearflow"
$env:DATABASE_PASSWORD = "nearflow_dev_password"
.\gradlew.bat :backend:run --no-daemon
```
*(If `DATABASE_URL` is omitted, the server boots in H2 PostgreSQL-compatibility mode on port `8080` for instant local dev.)*

## API Endpoints
- `GET /health`
- `GET /api/v1/shops/{code}/snapshot?demo=false`
- `POST /api/v1/shops/{code}/orders`
- `PATCH /api/v1/orders/{orderId}/status`
- `POST /api/v1/orders/{orderId}/deliver`
- `POST /api/v1/orders/{orderId}/cancel`
- `POST /api/v1/orders/{orderId}/rate`
- `POST /api/v1/shops/{code}/recurring`
- `POST /api/v1/recurring/{planId}/skip` | `pause` | `DELETE /api/v1/recurring/{planId}`
- `POST /api/v1/shops/{code}/customers` | `PUT /api/v1/shops/{code}/customers/{customerId}` | `POST .../payments`
- `POST /api/v1/shops/{code}/products` | `batches` | `consumables/{id}/adjust` | `expenses` | `staff`
- `PUT /api/v1/shops/{code}` | `onboarding/signup` | `onboarding/wizard` | `subscription/upgrade` | `read-only`
