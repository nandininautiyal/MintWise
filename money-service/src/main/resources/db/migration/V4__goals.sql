-- Savings goals. Money in paise, rates in basis points (650 = 6.50% a year), so no
-- floating-point rounding in the database. See docs/lld-money.md, Section 3.
CREATE TABLE goals (
  id                         UUID PRIMARY KEY,
  user_id                    UUID NOT NULL REFERENCES users(id),
  name                       VARCHAR(80) NOT NULL,
  target_paise               BIGINT NOT NULL CHECK (target_paise > 0),
  target_date                DATE NOT NULL,
  saved_paise                BIGINT NOT NULL DEFAULT 0 CHECK (saved_paise >= 0),
  assumed_annual_return_bps  INTEGER NOT NULL,     -- 650 = 6.50% a year
  return_set_by_user         BOOLEAN NOT NULL DEFAULT false,  -- false: default for the horizon, from config
  status                     VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE','ACHIEVED','ARCHIVED')),
  created_at                 TIMESTAMPTZ NOT NULL,
  updated_at                 TIMESTAMPTZ NOT NULL,
  version                    INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX ix_goals_user ON goals (user_id, status);
