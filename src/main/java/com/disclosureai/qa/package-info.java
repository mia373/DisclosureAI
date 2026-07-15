/**
 * Q&amp;A endpoint (Next Steps step 8): embed the question, dense-search
 * pgvector filtered by {@code embedding_model} (Engineering Decision 8),
 * generate a structured-JSON answer (Engineering Decision 2), and validate
 * each citation's {@code claim_text} as an exact substring of its cited
 * chunk (Engineering Decision 1) — the guardrail protecting the
 * "verify it yourself" pitch.
 */
package com.disclosureai.qa;
