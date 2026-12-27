-- The knowledge base: what we read (sources, documents), what we search (chunks) and what we
-- measure (ingest_runs, eval_runs). See docs/lld-assistant.md, Section 4.
CREATE EXTENSION IF NOT EXISTS vector;

-- One row per file in corpus/sources.yaml.
CREATE TABLE sources (
  id            text PRIMARY KEY,          -- 'ita-2025'
  publisher     text NOT NULL,
  title         text NOT NULL,
  base_url      text NOT NULL,
  licence_note  text NOT NULL,             -- what the publisher's reuse policy says, with its URL
  reuse_allowed boolean NOT NULL           -- the ingest refuses a source where this is false
);

-- One row per entry in corpus/sources.yaml: a section, a schedule or a set of FAQs.
CREATE TABLE documents (
  id            uuid PRIMARY KEY,
  source_id     text NOT NULL REFERENCES sources(id),
  entry_key     text NOT NULL,             -- the entry's id in sources.yaml: 'ITA2025-S202'
  url           text NOT NULL,             -- citation link; not unique, many entries share one PDF
  title         text NOT NULL,
  law           text NOT NULL CHECK (law IN ('ITA_2025','ITA_1961','NONE')),  -- default for its chunks
  tax_year      text,                      -- default for its chunks; NULL if not about one year
  content_hash  text NOT NULL,             -- SHA-256 of everything stored in its chunks
  downloaded_at date NOT NULL,
  status        text NOT NULL CHECK (status IN ('ACTIVE','SUPERSEDED')),
  UNIQUE (source_id, entry_key)
);

CREATE TABLE chunks (
  id              uuid PRIMARY KEY,
  document_id     uuid NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
  ordinal         int  NOT NULL,
  section_ref     text,                    -- 'Section 202(1)'
  heading_path    text NOT NULL,
  body            text NOT NULL,
  law             text NOT NULL CHECK (law IN ('ITA_2025','ITA_1961','NONE')),  -- search filters on these
  tax_year        text,                                                         -- two, not the document's
  token_count     int  NOT NULL,           -- our estimate (TokenEstimator)
  tsv             tsvector GENERATED ALWAYS AS
                    (to_tsvector('english', heading_path || ' ' || body)) STORED,
  embedding       vector(1024) NOT NULL,
  embedding_model text NOT NULL,           -- vectors of different models must never be compared
  UNIQUE (document_id, ordinal)
);
CREATE INDEX chunks_embedding_hnsw ON chunks USING hnsw (embedding vector_cosine_ops);
CREATE INDEX chunks_tsv_gin        ON chunks USING gin (tsv);

CREATE TABLE ingest_runs (
  id              uuid PRIMARY KEY,
  source_id       text NOT NULL REFERENCES sources(id),
  status          text NOT NULL CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED')),
  requested_at    timestamptz NOT NULL,
  started_at      timestamptz,             -- NULL while QUEUED
  finished_at     timestamptz,
  docs_total      int,                     -- NULL until the source file has been read
  docs_new        int NOT NULL DEFAULT 0,
  docs_changed    int NOT NULL DEFAULT 0,
  docs_unchanged  int NOT NULL DEFAULT 0,
  docs_superseded int NOT NULL DEFAULT 0,
  chunks_written  int NOT NULL DEFAULT 0,
  error           text
);
-- At most one waiting or running ingest per source, even if two requests arrive together.
CREATE UNIQUE INDEX ingest_runs_one_active ON ingest_runs (source_id) WHERE status IN ('QUEUED','RUNNING');

CREATE TABLE eval_runs (
  id           uuid PRIMARY KEY,
  created_at   timestamptz NOT NULL,
  git_sha      text NOT NULL,
  config       jsonb NOT NULL,             -- models, k values, gate thresholds
  metrics      jsonb NOT NULL,
  per_question jsonb NOT NULL
);
