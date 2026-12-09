package com.disclosureai.financials;

import java.util.List;

/**
 * The financial-statement line items this slice ingests, each with an ordered
 * fallback list of US-GAAP concept names (Engineering Decision 11).
 *
 * <p>Filers tag the same economic quantity under different concept names, so a
 * single hardcoded name is brittle. The resolver tries each candidate in order
 * and takes the first one that actually has facts <em>for the pinned filing</em>
 * — not merely the first one present in the document. Alphabet's FY2025 10-K
 * demonstrates why that distinction matters: it reports revenue under
 * {@code Revenues}, while {@code RevenueFromContractWithCustomerExcludingAssessedTax}
 * also appears in the company's fact history but carries no entries for this
 * accession, and {@code SalesRevenueNet} is absent entirely.
 *
 * <p>This list is deliberately scoped to what the pinned company reports rather
 * than being a general concept-resolution solution — an acknowledged limitation
 * (Engineering Decision 11), revisited if multi-company support is undertaken.
 */
public enum XbrlConcept {

    REVENUE(List.of(
            "Revenues",
            "RevenueFromContractWithCustomerExcludingAssessedTax",
            "SalesRevenueNet")),

    NET_INCOME(List.of(
            "NetIncomeLoss",
            "ProfitLoss")),

    ASSETS(List.of(
            "Assets")),

    LIABILITIES(List.of(
            "Liabilities")),

    CASH(List.of(
            "CashAndCashEquivalentsAtCarryingValue",
            "CashCashEquivalentsRestrictedCashAndRestrictedCashEquivalents"));

    private final List<String> candidateNames;

    XbrlConcept(List<String> candidateNames) {
        this.candidateNames = candidateNames;
    }

    /** Concept names to try, in priority order. */
    public List<String> candidateNames() {
        return candidateNames;
    }
}
