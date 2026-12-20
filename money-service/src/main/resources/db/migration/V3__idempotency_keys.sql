-- V3: stored responses for idempotent requests (the internal transaction import).
-- Never edit this file once committed: Flyway stores its checksum. Add V4, V5, ... instead.

-- One row per (user, Idempotency-Key): the hash of the request that used the key and the
-- response we sent, so a retry gets the same response without running again.
-- No foreign key to users: the row is short-lived bookkeeping, deleted by a daily job.
CREATE TABLE idempotency_keys (
  user_id         UUID NOT NULL,
  idem_key        VARCHAR(100) NOT NULL,
  request_hash    CHAR(64) NOT NULL,               -- SHA-256 of the request body
  response_status SMALLINT NOT NULL,
  response_body   JSONB NOT NULL,
  created_at      TIMESTAMPTZ NOT NULL,
  expires_at      TIMESTAMPTZ NOT NULL,            -- created_at + 7 days
  PRIMARY KEY (user_id, idem_key)
);

-- The daily cleanup: DELETE FROM idempotency_keys WHERE expires_at < now().
CREATE INDEX ix_idem_expires ON idempotency_keys (expires_at);
