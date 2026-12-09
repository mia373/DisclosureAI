-- Re-ingesting the same filing must update in place rather than duplicate rows
-- (Test Plan: "Re-ingesting the same filing (upsert vs. duplicate rows)").
-- V1 defined no unique constraint, so there was nothing for ON CONFLICT to target.
--
-- period_end is part of the key because one filing reports the same concept for
-- several periods (a 10-K carries prior-year comparatives under the same accession).
ALTER TABLE financial_facts
    ADD CONSTRAINT uq_financial_facts_concept_period
    UNIQUE (cik, filing_accession, concept, period_end);
