/**
 * Shared CIK/accession-number resolution and EDGAR URL construction
 * (Engineering Decision 6). Used by both the {@code financials} (XBRL)
 * and {@code narrative} (RAG) ingestion paths so neither re-implements
 * accession normalization, CIK zero-padding, or archive-URL construction.
 */
package com.disclosureai.filinglookup;
