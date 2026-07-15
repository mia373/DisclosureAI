/**
 * Narrative ingestion path (Next Steps step 7): fetch filing HTML, extract
 * the canonical plain text into {@code filing_texts}, isolate Item 1A,
 * chunk it, embed each chunk (recording {@code embedding_model}), and
 * store in {@code filing_chunks}.
 */
package com.disclosureai.narrative;
