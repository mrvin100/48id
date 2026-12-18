-- Sign-in apps that operator teams register to sign their users in with 48ID
-- (OpenID Connect). Apps of the 48ID team itself, such as 48hub, stay in
-- configuration. The secret is stored as a hash and shown once.
CREATE TABLE operator_sign_in_apps (
    id UUID PRIMARY KEY,
    operator_account_id UUID NOT NULL REFERENCES operator_accounts (id) ON DELETE CASCADE,
    client_id VARCHAR(100) NOT NULL UNIQUE,
    client_secret_hash VARCHAR(255) NOT NULL,
    name VARCHAR(60) NOT NULL,
    redirect_uris TEXT NOT NULL,
    post_logout_redirect_uris TEXT NOT NULL DEFAULT '',
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    secret_rotated_at TIMESTAMPTZ
);

CREATE INDEX idx_operator_sign_in_apps_account ON operator_sign_in_apps (operator_account_id);

-- What each person agreed to share with an operator app (consent screen).
-- Schema shipped with Spring Authorization Server.
CREATE TABLE oauth2_authorization_consent (
    registered_client_id varchar(100) NOT NULL,
    principal_name varchar(200) NOT NULL,
    authorities varchar(1000) NOT NULL,
    PRIMARY KEY (registered_client_id, principal_name)
);
