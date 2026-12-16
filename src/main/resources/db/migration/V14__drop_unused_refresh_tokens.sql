-- Refresh tokens are stored in Redis (RefreshTokenService). This table from the
-- baseline was never read or written, so it is dropped to avoid suggesting that
-- revoked sessions can be inspected in PostgreSQL.
DROP TABLE IF EXISTS refresh_tokens;
