-- Engineering Decisions 5, 7, 8: Flyway-managed schema from the start.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE filings (
    id                  BIGSERIAL PRIMARY KEY,
    cik                 VARCHAR(10) NOT NULL,
    accession_number    VARCHAR(20) NOT NULL,
    primary_document    VARCHAR(255) NOT NULL,
    form_type           VARCHAR(10) NOT NULL,
    company_name        VARCHAR(255) NOT NULL,
    fiscal_period_end   DATE NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (cik, accession_number)
);

-- XBRL structured facts. No LLM involved in this path (Design Decision 2).
CREATE TABLE financial_facts (
    id                  BIGSERIAL PRIMARY KEY,
    cik                 VARCHAR(10) NOT NULL,
    filing_accession    VARCHAR(20) NOT NULL,
    concept             VARCHAR(255) NOT NULL,
    value                NUMERIC NOT NULL,
    unit                VARCHAR(50) NOT NULL,
    period_start        DATE,
    period_end          DATE NOT NULL,
    fiscal_year         INTEGER NOT NULL,
    fiscal_period       VARCHAR(10) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_financial_facts_lookup
    ON financial_facts (cik, filing_accession, concept);

-- Canonical plain-text blob per filing section (Engineering Decision 7).
-- Both the chunker (source of truth for offsets) and the viewer (what
-- gets rendered) read from this table.
CREATE TABLE filing_texts (
    id                  BIGSERIAL PRIMARY KEY,
    cik                 VARCHAR(10) NOT NULL,
    filing_accession    VARCHAR(20) NOT NULL,
    section             VARCHAR(50) NOT NULL,
    full_text           TEXT NOT NULL,
    checksum            VARCHAR(64) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (cik, filing_accession, section)
);

-- RAG chunks + embeddings. embedding_model (Engineering Decision 8) is
-- filtered on at retrieval time, not just recorded decoratively.
CREATE TABLE filing_chunks (
    id                  BIGSERIAL PRIMARY KEY,
    cik                 VARCHAR(10) NOT NULL,
    filing_accession    VARCHAR(20) NOT NULL,
    section             VARCHAR(50) NOT NULL,
    chunk_text          TEXT NOT NULL,
    start_char          INTEGER NOT NULL,
    end_char            INTEGER NOT NULL,
    embedding_model     VARCHAR(100) NOT NULL,
    embedding           vector(1536) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_filing_chunks_lookup
    ON filing_chunks (cik, filing_accession, section, embedding_model);
