package com.disclosureai.financials;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One tagged financial-statement value from a filing's XBRL data, mirroring a
 * row of the {@code financial_facts} table.
 *
 * <p>No LLM is involved anywhere in this path (Design Decision 2) — these values
 * come straight from the filer's own XBRL tagging.
 *
 * @param concept     the US-GAAP concept name that actually resolved, not the
 *                    {@link XbrlConcept} we were looking for. Recorded so the
 *                    UI can show which tag a figure came from, and so a fallback
 *                    hit is visible rather than silent.
 * @param periodStart start of the reporting period, or {@code null} for instant
 *                    (balance-sheet) concepts, which have a date but no duration
 * @param fiscalYear  the filer's fiscal year for this fact ({@code fy}), which is
 *                    the year of the <em>filing</em> — a comparative figure from
 *                    2023 inside the FY2025 10-K still carries {@code fy=2025}
 * @param fiscalPeriod the filer's fiscal period ({@code fp}), e.g. "FY" or "Q1"
 */
public record FinancialFact(
        String cik,
        String filingAccession,
        String concept,
        BigDecimal value,
        String unit,
        LocalDate periodStart,
        LocalDate periodEnd,
        int fiscalYear,
        String fiscalPeriod) {

    /** True for balance-sheet concepts, which are measured at a point in time. */
    public boolean isInstant() {
        return periodStart == null;
    }
}
