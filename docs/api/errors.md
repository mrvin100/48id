# Error model

## Standard API error format

Most endpoints return RFC 7807-style Problem Details for error cases.

Example:

```json
{
  "type": "https://48id.k48.io/errors/account-disabled",
  "title": "Account Disabled",
  "status": 401,
  "detail": "Your account has been suspended. Contact K48 administration.",
  "timestamp": "2026-03-12T14:46:39Z",
  "code": "ACCOUNT_SUSPENDED"
}
```

## Common error codes

| Code | Meaning | Typical status |
|---|---|---:|
| `INVALID_CREDENTIALS` | Matricule or password is invalid | 401 |
| `ACCOUNT_SUSPENDED` | User is suspended | 401 |
| `ACCOUNT_LOCKED` | Too many failed attempts or lock condition | 401 |
| `TOKEN_EXPIRED` | Access token expired | 401 |
| `TOKEN_INVALID` | JWT signature or structure invalid | 401 |
| `REFRESH_TOKEN_INVALID` | Refresh token invalid or expired | 401 |
| `PASSWORD_POLICY_VIOLATION` | Password does not meet policy | 400 |
| `NEW_PASSWORD_SAME_AS_CURRENT` | New password equals current password | 400 |
| `RESET_TOKEN_INVALID` | Reset or activation token invalid | 400 |
| `RESET_TOKEN_EXPIRED` | Reset or activation token expired | 400 |
| `ACCESS_DENIED` | Authenticated user lacks permission | 403 |
| `INVALID_ROLE` | Role does not exist or cannot be assigned directly (OPERATOR) | 400 |
| `INVALID_STATUS_TRANSITION` | Requested account status change is not an allowed transition | 409 |
| `INVALID_DATE_RANGE` | `from` is not before `to` | 400 |
| `INVALID_PARAMETER` | A query parameter has a value that cannot be read, e.g. an unknown enum value | 400 |
| `VALIDATION_ERROR` | Request body fails validation; see `violations` | 400 |
| `USER_NOT_FOUND` | No user with the given id | 404 |
| `MATRICULE_ALREADY_EXISTS` | Another account already uses this matricule | 409 |
| `EMAIL_ALREADY_IN_USE` | Another account already uses this email | 409 |

## Validation errors

Validation failures return `400` and include `violations`.

```json
{
  "type": "https://48id.k48.io/errors/validation",
  "title": "Validation Error",
  "status": 400,
  "detail": "Validation failed",
  "violations": [
    {
      "field": "email",
      "message": "Invalid email format"
    }
  ]
}
```

## API-key-protected endpoint errors

Trusted application endpoints may return a simpler JSON error when the `X-API-Key` header is missing or invalid.

```json
{
  "error": "Missing X-API-Key header",
  "message": "Requires X-API-Key header. Contact K48 admin to obtain an API key."
}
```

## CSV import error model

`POST /api/v1/admin/users/import` returns a domain-specific payload instead of Problem Details so row-level validation results stay explicit.

```json
{
  "imported": 0,
  "failed": 1,
  "errors": [
    {
      "row": 3,
      "matricule": "K48-B1-1",
      "error": "INVALID_EMAIL_FORMAT"
    }
  ]
}
```
