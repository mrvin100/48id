-- Sprint 5 (US-06): users.status only holds the three documented lifecycle statuses.
ALTER TABLE users
    ADD CONSTRAINT chk_users_status
    CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'SUSPENDED'));
