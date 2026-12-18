# Admin operations API

All endpoints on this page require a bearer token for a user with the `ADMIN` role.

## User administration

### `GET /api/v1/admin/users`

Retrieve paginated list of users with optional filtering.

**Query parameters:**
- `page` — zero-indexed page number (default: 0)
- `size` — page size (default: 20)
- `sort` — sort criteria, e.g., `createdAt,desc`
- `status` — filter by status (`ACTIVE`, `PENDING_ACTIVATION`, `SUSPENDED`)
- `role` — filter by role (`ADMIN`, `STUDENT`)
- `batch` — filter by batch, exact value
- `search` — part of the matricule, name or email, case-insensitive (up to 100 characters; `%` and `_` are matched literally)

**Response `200`:**
```json
{
  "content": [
    {
      "id": "bca4f2f6-3fef-4bc4-8d32-9ee6bd3728e3",
      "matricule": "K48-B1-1",
      "email": "student@k48.io",
      "name": "Ama Owusu",
      "phone": "+237600000000",
      "batch": "B1",
      "specialization": "Software Engineering",
      "status": "ACTIVE",
      "roles": ["ROLE_STUDENT"],
      "createdAt": "2026-03-12T14:46:39Z",
      "updatedAt": "2026-03-12T14:46:39Z"
    }
  ],
  "totalElements": 150,
  "totalPages": 8,
  "number": 0,
  "size": 20
}
```

---

### `POST /api/v1/admin/users`

Adds one person without a CSV file, as a student or an admin. The rules are those of a CSV row: a valid email address (any domain), a batch such as `B3` and a matricule that matches it (`K48-B3-…`). The account starts in `PENDING_ACTIVATION` and the person receives the welcome email with a temporary password.

**Request:**
```json
{
  "matricule": "K48-B3-1",
  "email": "vincent.youmssi@k48.io",
  "name": "Vincent Youmssi",
  "phone": "+237600000000",
  "batch": "B3",
  "specialization": "Software Engineering",
  "role": "ADMIN",
  "sendEmail": true
}
```

`phone` is optional. `role` is `STUDENT` (default) or `ADMIN`; `OPERATOR` is earned through an operator account.

`sendEmail` is optional and `true` by default. With `false`, no welcome email is sent and the response carries `temporaryPassword` once, for the admin to hand over. The person must change it at first sign-in.

**Response `201`:** the created account (`id`, `matricule`, `email`, `name`, `batch`, `specialization`, `status`, `roles`), plus `temporaryPassword` when `sendEmail` was `false`. The response is sent with `Cache-Control: no-store`.

**Errors:** `400` with `code` `INVALID_EMAIL_FORMAT`, `INVALID_BATCH_FORMAT`, `INVALID_MATRICULE_FORMAT` or `VALIDATION_ERROR`; `409` with `MATRICULE_ALREADY_EXISTS` or `EMAIL_ALREADY_IN_USE`.

Audit event: `USER_CREATED`, with `welcomeEmail` set to `true` or `false`.

---

### `PUT /api/v1/admin/users/{id}/status`

Change user account status. Suspending an account ends its sessions at once: its refresh tokens are deleted and its current access tokens are refused from the next request.

**Request body:**
```json
{ "status": "SUSPENDED" }
```

Account statuses and their meaning:

| Status | Meaning |
|---|---|
| `PENDING_ACTIVATION` | Provisioned, never logged in. The first successful login activates the account. |
| `ACTIVE` | Can log in and use the K48 applications. |
| `SUSPENDED` | Blocked by an administrator. Tokens are revoked and login is refused. |

Allowed transitions:

| From | To |
|---|---|
| `PENDING_ACTIVATION` | `ACTIVE`, `SUSPENDED` |
| `ACTIVE` | `SUSPENDED` |
| `SUSPENDED` | `ACTIVE` |

Any other change, including setting the current status again, returns `409 Conflict` with code `INVALID_STATUS_TRANSITION`:

```json
{
  "status": 409,
  "title": "Invalid Status Transition",
  "detail": "Cannot change account status from ACTIVE to PENDING_ACTIVATION",
  "code": "INVALID_STATUS_TRANSITION"
}
```

---

### `PUT /api/v1/admin/users/{id}/role`

Switch a user between `ADMIN` and `STUDENT`.

```json
{ "role": "ADMIN" }
```

The new role replaces the user's previous `ADMIN` or `STUDENT` role. `OPERATOR` is kept: it comes from owning an operator account and cannot be set or removed here. A role change is written to the audit log as `ROLE_CHANGED`; the user's current access token keeps the old role until it expires.

| Status | Code | When |
|---|---|---|
| 400 | `CANNOT_CHANGE_OWN_ROLE` | The admin targets their own account |
| 400 | `CANNOT_PROMOTE_SUSPENDED_USER` | Promoting a suspended user to `ADMIN` |
| 400 | `INVALID_ROLE` | Unknown role, or `OPERATOR` |
| 404 | `USER_NOT_FOUND` | No user with this id |

---

### `POST /api/v1/admin/users/{id}/reset-password`

Force a password reset by sending reset email to user.

---

### `DELETE /api/v1/admin/users/{id}`

Delete a user account permanently. Returns `204 No Content`.

---

## CSV provisioning

### `GET /api/v1/admin/users/import/template`

Download CSV template for bulk user import.

**Response `200`:** CSV with headers: `matricule,email,name,phone,batch,specialization`

---

### `POST /api/v1/admin/users/import`

Import users from CSV file. Multipart form with `file` parameter.

Optional query parameter `sendEmail` (`true` by default). With `sendEmail=false`, nobody receives the welcome email and the response lists each new account's temporary password once in `credentials`. 48ID does not keep these passwords in clear, so save them right away. The response is sent with `Cache-Control: no-store`.

**Validation rules:**
- `matricule` — required, unique, format `K48-B{batch}-{seq}`
- `email` — required, valid email format (any domain), unique
- `name` — required
- `phone` — optional, no strict format validation at import time
- `batch` — required, format `B\d+` (e.g., B1, B2)
- `specialization` — required

**Response `200`:**
```json
{
  "imported": 45,
  "failed": 2,
  "errors": [
    { "row": 10, "matricule": "K48-B1-55", "error": "MATRICULE_ALREADY_EXISTS" },
    { "row": 25, "matricule": "K48-B1-70", "error": "INVALID_EMAIL_FORMAT" }
  ]
}
```

With `sendEmail=false`, the response also has:
```json
"credentials": [
  { "rowNumber": 2, "matricule": "K48-B1-1", "name": "Ama Owusu", "email": "ama@example.com", "temporaryPassword": "…" }
]
```

---

## Audit log

### `GET /api/v1/admin/audit-log`

Retrieve paginated audit log, newest first.

**Query parameters** (all optional):

| Parameter | Description |
|---|---|
| `page`, `size`, `sort` | Pagination (default size 20, sorted by `createdAt` descending) |
| `from`, `to` | ISO-8601 instants bounding the event time |
| `action` | Exact action, e.g. `OPERATOR_ACTION`, `LOGIN_FAILED` (`eventType` is still accepted) |
| `userId` | UUID of the user who performed the action |
| `matricule` | Matricule of that user; unknown or not matching `userId` returns an empty page |
| `status` | `SUCCESS`, `FAILURE` (expected refusal, e.g. wrong password) or `ERROR` (unexpected server error) |

**Response `200`:**
```json
{
  "content": [
    {
      "id": "abc123",
      "action": "OPERATOR_ACTION",
      "userId": "bca4f2f6-...",
      "userMatricule": "K48-B1-3",
      "userName": "Ada Lovelace",
      "details": {
        "endpoint": "/api/v1/operator/api-keys/rotate",
        "httpMethod": "PUT",
        "userId": "bca4f2f6-...",
        "matricule": "K48-B1-3",
        "timestamp": "2026-03-12T14:46:39Z"
      },
      "status": "SUCCESS",
      "ipAddress": "192.168.1.1",
      "userAgent": "Mozilla/5.0...",
      "timestamp": "2026-03-12T14:46:39Z"
    }
  ],
  "totalElements": 500,
  "totalPages": 25
}
```

`userMatricule` and `userName` are resolved for the whole page in one query; both are `null` for system events or deleted users.

---

## Traffic statistics (Admin only)

### `GET /api/v1/admin/traffic/stats`

Chart-ready traffic aggregated by the database from the audit log.

**Query parameters** (all optional):

| Parameter | Description |
|---|---|
| `granularity` | `HOUR`, `DAY` (default), `WEEK` or `MONTH`; buckets are in UTC |
| `from`, `to` | ISO-8601 instants. Default: a window ending now of 24 hours (`HOUR`), 30 days (`DAY`), 12 weeks (`WEEK`) or 365 days (`MONTH`) |

**Response `200`:**
```json
{
  "granularity": "DAY",
  "from": "2026-11-16T12:00:00Z",
  "to": "2026-12-16T12:00:00Z",
  "callsOverTime": [
    { "bucket": "2026-12-15T00:00:00Z", "count": 42 },
    { "bucket": "2026-12-16T00:00:00Z", "count": 17 }
  ],
  "activityByOperator": [
    { "userId": "bca4f2f6-...", "matricule": "K48-B1-3", "count": 25 }
  ]
}
```

- `callsOverTime`: API calls made with an API key (`API_KEY_USED`) per bucket; buckets with no call are omitted.
- `activityByOperator`: operator actions (`OPERATOR_ACTION`) per operator, busiest first.

**Errors:** `400 INVALID_DATE_RANGE` when `from` is not before `to`; `400 INVALID_PARAMETER` for an unknown `granularity`.

---

## Operator accounts (Admin only)

| Endpoint | Description |
|---|---|
| `GET /api/v1/admin/operator-accounts` | All operator accounts, paginated (`page`, `size`, `sort`) |
| `GET /api/v1/admin/operator-accounts/{id}` | One operator account |
| `GET /api/v1/admin/operator-accounts/{id}/members` | Members of the account, paginated |
| `GET /api/v1/admin/operator-accounts/{id}/traffic` | API key calls and member actions of the account, paginated (default size 50) |

Paginated responses use the same page format as `GET /api/v1/admin/users`.

---

## Dashboard metrics (Admin only)

### `GET /api/v1/admin/dashboard/metrics`

Returns snapshot metrics: total users, active users, active sessions, pending activations.

### `GET /api/v1/admin/dashboard/login-activity`

Returns 7-day login activity data for charting.

### `GET /api/v1/admin/dashboard/recent-activity`

Returns most recent audit events.

### `GET /api/v1/admin/dashboard/traffic`

Returns `AggregatedTrafficView` — aggregated API key call and member action stats across **all operator accounts**.

**Response `200`:**
```json
{
  "accounts": [
    {
      "accountId": "uuid",
      "accountName": "48Hub Platform",
      "apiKeyTraffic": {
        "totalCalls": 1240,
        "last24h": 45,
        "lastCalledAt": "2026-03-30T13:00:00Z"
      },
      "memberActivity": {
        "totalActions": 230,
        "last24h": 12,
        "lastActionAt": "2026-03-30T12:00:00Z"
      }
    }
  ],
  "generatedAt": "2026-03-30T14:00:00Z"
}
```

---

## API key administration

### `GET /api/v1/admin/api-keys`

List all system API keys with metadata (key value never returned after creation).

### `POST /api/v1/admin/api-keys`

Create a new admin-managed API key.

**Request body:**
```json
{ "applicationName": "48Hub Integration", "description": "For 48Hub backend" }
```

**Response `201`:**
```json
{
  "id": "key-uuid",
  "applicationName": "48Hub Integration",
  "key": "48id_sk_xxx...",
  "createdAt": "2026-03-12T14:46:39Z"
}
```

⚠️ The raw key is only shown once — save immediately.

### `DELETE /api/v1/admin/api-keys/{id}`

Revoke an API key. Returns `204 No Content`.
