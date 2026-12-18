# Operator API

Operator accounts allow 48ID students to create multi-tenant application integrations. A student who creates or joins an operator account receives `ROLE_OPERATOR` and can access operator-scoped endpoints.

All endpoints require bearer token with `ROLE_OPERATOR` claim.

**Pagination.** Every list endpoint accepts `page` (0-based), `size` (default 20) and `sort` (e.g. `createdAt,desc`) and returns a page: `{ "content": [...], "totalElements", "totalPages", "number", "size", ... }`.

---

## Account management

These endpoints take a signed-in user's bearer token. Calls authenticated with an API key (`X-API-Key`) are refused with `403`.

### `GET /api/v1/operator/accounts`

List the operator accounts the caller is an active member of (as OWNER or COLLABORATOR), paginated.

**Response `200`:**
```json
{
  "content": [
    {
      "id": "account-uuid",
      "name": "48Hub Platform",
      "description": "Operator account for 48Hub",
      "memberRole": "OWNER",
      "memberStatus": "ACTIVE",
      "createdAt": "2026-03-12T14:46:39Z"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "number": 0,
  "size": 20
}
```

---

### `POST /api/v1/operator/accounts`

Create a new operator account. Caller becomes OWNER. Backend assigns `ROLE_OPERATOR` to caller's roles.

**Request body:**
```json
{ "name": "48Hub Platform", "description": "Optional description" }
```

**Response `201`:** Created account object.

---

### `DELETE /api/v1/operator/accounts/{id}`

Delete an operator account. OWNER only. Returns `204 No Content`.

---

## Member management

### `GET /api/v1/operator/accounts/{id}/members`

List the members of an account with enriched user data, paginated. The caller must be an active member of the account (`403 OPERATOR_OWNERSHIP_REQUIRED` otherwise).

**Response `200`:**
```json
{
  "content": [
    {
      "id": "membership-uuid",
      "userId": "user-uuid",
      "matricule": "K48-B1-42",
      "name": "Jean Doe",
      "memberRole": "OWNER",
      "status": "ACTIVE",
      "createdAt": "2026-03-12T14:46:39Z"
    }
  ],
  "totalElements": 1,
  "totalPages": 1,
  "number": 0,
  "size": 20
}
```

---

### `POST /api/v1/operator/accounts/{id}/invite`

Invite a student by matricule. OWNER only. Creates PENDING membership and sends invite email.

**Request body:**
```json
{ "matricule": "K48-B1-42" }
```

**Response `201`:** No body.

**Error responses:**
- `404` — No user found with that matricule
- `409 "already an active member"` — User is already active in this account
- `409 "yourself"` — Owner cannot invite themselves
- `409 (re-invite)` — PENDING membership exists; backend resends email (idempotent)
- `403` — Caller is not the OWNER

---

### `DELETE /api/v1/operator/accounts/{id}/members/{targetUserId}`

Remove a collaborator by their **userId** (not membership record ID). OWNER only. Cannot remove the OWNER.

**Response `204`:** No body.

**Error responses:**
- `409` — No membership found / cannot remove OWNER
- `403` — Caller is not the OWNER

---

## Operator invite acceptance

### `POST /api/v1/operator/accounts/accept-invite`

Accept an operator invite using a token from the invite email.

**Request body:**
```json
{ "token": "invite-token-from-email" }
```

**Response `200`:** Membership activated.

---

## API key management

### `GET /api/v1/operator/api-keys?accountId=`

Get API key metadata for the operator account. Key value is never returned after creation.

**Response `200`:**
```json
{
  "id": "key-uuid",
  "appName": "48Hub Production",
  "createdAt": "2026-03-12T14:46:39Z",
  "lastUsedAt": "2026-03-30T12:00:00Z"
}
```

---

### `POST /api/v1/operator/api-keys?accountId=`

Create a new API key for the operator account. OWNER only.

**Request body:**
```json
{ "applicationName": "48Hub Production", "description": "Optional" }
```

**Response `201`:**
```json
{ "id": "key-uuid", "appName": "48Hub Production", "key": "raw_key_shown_once", "createdAt": "..." }
```

⚠️ Raw key shown once only — save immediately.

---

### `PUT /api/v1/operator/api-keys/rotate?accountId=`

Rotate the API key. Previous key is immediately invalidated.

**Response `200`:** New key object (same shape as POST).

---

### `DELETE /api/v1/operator/api-keys?accountId=`

Revoke the API key. Returns `204 No Content`.

---

## Sign-in apps (OpenID Connect)

A team registers its own apps to sign people in with 48ID, without a redeploy of 48ID. Active members can list them; only the OWNER can change them. A team can have at most 5 apps.

Rules for redirect URIs: absolute `https` URLs, at most 5, no fragment and no user info. Plain `http` is accepted only for `localhost` and `127.0.0.1`, for local testing.

People see a consent screen the first time they sign in to an operator app. It names the app and the team, and lists what the app receives. Their answer is remembered.

### `GET /api/v1/operator/sign-in-apps?accountId=`

**Response `200`:**
```json
[
  {
    "id": "app-uuid",
    "name": "Robotics Club",
    "clientId": "op_9bdc576e84a0c54e6f227abe",
    "redirectUris": ["https://club.example/callback"],
    "postLogoutRedirectUris": [],
    "enabled": true,
    "createdAt": "...",
    "updatedAt": "...",
    "secretRotatedAt": null
  }
]
```

---

### `POST /api/v1/operator/sign-in-apps?accountId=`

OWNER only.

**Request body:**
```json
{
  "name": "Robotics Club",
  "redirectUris": ["https://club.example/callback"],
  "postLogoutRedirectUris": ["https://club.example/"]
}
```

**Response `201`:** `{ "app": { …same shape as GET… }, "clientSecret": "shown_once" }`

The client secret is shown once only. 48ID keeps a hash of it.

---

### `PUT /api/v1/operator/sign-in-apps/{appId}?accountId=`

OWNER only. Same body as POST. Removing a redirect URI cancels the sign-ins that are still in progress for that app.

### `POST /api/v1/operator/sign-in-apps/{appId}/rotate-secret?accountId=`

OWNER only. Returns `{ "clientId", "clientSecret", "rotatedAt" }`. The old secret stops working at once.

### `PUT /api/v1/operator/sign-in-apps/{appId}/enabled?accountId=`

OWNER only. Body `{ "enabled": false }`. A disabled app can no longer sign anyone in, and its refresh tokens stop working.

### `DELETE /api/v1/operator/sign-in-apps/{appId}?accountId=`

OWNER only. Deletes the app, its refresh tokens and the consents people gave it. Returns `204 No Content`.

Errors: `400 INVALID_SIGN_IN_APP` when a rule above is broken, `404 SIGN_IN_APP_NOT_FOUND` for an app that is not in this team, `403 OPERATOR_OWNERSHIP_REQUIRED` for a collaborator.

Audit events: `OPERATOR_SIGN_IN_APP_CREATED`, `_UPDATED`, `_SECRET_ROTATED`, `_ENABLED`, `_DISABLED`, `_DELETED`.

---

## Users (API Consumers)

### `GET /api/v1/operator/users?accountId=`

List 48ID users who authenticated externally via this operator account's API key. These are _consumers_ of the operator's platform — not account members.

Data is aggregated from audit log entries with action `API_KEY_USED`.

**Response `200` (paginated):**
```json
{
  "content": [
    {
      "userId": "user-uuid",
      "matricule": "K48-B1-5",
      "email": "user@k48.io",
      "name": "Kwame Mensah",
      "batch": "B1",
      "status": "ACTIVE",
      "totalCalls": 142,
      "firstSeen": "2026-03-15T10:00:00Z",
      "lastSeen": "2026-03-30T13:00:00Z"
    }
  ],
  "totalElements": 35,
  "totalPages": 2
}
```

---

## Dashboard

### `GET /api/v1/operator/dashboard/metrics?accountId=`

Figures for one operator account. The caller must be an active member. Nothing here counts users outside the account.

```json
{
  "totalMembers": 3,
  "activeMembers": 2,
  "pendingMembers": 1,
  "apiKeyCalls": 1840,
  "memberActions": 57
}
```

`apiKeyCalls` counts every call made with the account's API key; `memberActions` counts the account members' operator actions.

---

## Traffic

### `GET /api/v1/operator/traffic?accountId=`

Returns one page of traffic history for an operator account, newest first. `page`, `size` and `sort` apply to both lists. `totalInWindow` is the number of calls made with the key in the same UTC hour.

`memberActions` lists the changes members made to the account: `POST`, `PUT`, `PATCH` and `DELETE` calls on `/operator/` routes, including refused attempts. Reading a page is not recorded, and neither are sign-in, sign-out, password or profile changes, which have their own audit events.

**Response `200`:**
```json
{
  "apiKeyCalls": {
    "content": [
      { "timestamp": "...", "ip": "1.2.3.4", "endpoint": "/api/v1/auth/verify-token", "method": "POST", "totalInWindow": 5 }
    ],
    "totalElements": 120,
    "totalPages": 6,
    "number": 0,
    "size": 20
  },
  "memberActions": {
    "content": [
      { "userId": "uuid", "matricule": "K48-B1-3", "action": "OPERATOR_ACTION", "endpoint": "/api/v1/operator/api-keys/rotate", "method": "PUT", "timestamp": "..." }
    ],
    "totalElements": 35,
    "totalPages": 2,
    "number": 0,
    "size": 20
  },
  "generatedAt": "2026-03-30T14:00:00Z"
}
```

---

## Audit log

### `GET /api/v1/operator/audit-log?accountId=`

Returns the paginated audit log of the account's active members only.

Query params: `page`, `size`, `sort`, `from`, `to`, `action` (or `eventType`), `userId`, `matricule`, `status` (`SUCCESS`, `FAILURE`, `ERROR`). Same meaning as on `GET /api/v1/admin/audit-log`; a user or matricule outside the account returns an empty page. Each entry carries its `status` and the member's `userMatricule` and `userName`.
