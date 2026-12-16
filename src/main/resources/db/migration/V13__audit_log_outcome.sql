-- Sprint 5 (US-04): outcome of each audited event, filterable as status=SUCCESS|FAILURE|ERROR.
ALTER TABLE audit_log
    ADD COLUMN outcome VARCHAR(10) NOT NULL DEFAULT 'SUCCESS'
    CONSTRAINT chk_audit_log_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE', 'ERROR'));

CREATE INDEX idx_audit_log_outcome_created_at ON audit_log (outcome, created_at DESC);
