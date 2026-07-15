/**
 * XBRL ingestion path (Next Steps step 6): fetch Company Facts, apply
 * concept-resolution fallback + fiscal-period filtering scoped to the
 * pinned filing (Engineering Decision 11), write into {@code financial_facts}.
 * No LLM in this path (Design Decision 2).
 */
package com.disclosureai.financials;
