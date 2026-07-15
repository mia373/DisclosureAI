package com.disclosureai.filinglookup;

/**
 * The single filing this MVP slice is built and tested against (Engineering
 * Decision 10 — pin an exact filing, not "latest 10-K", so the build target
 * can't silently move underneath us).
 */
public record PinnedFiling(
        String cik,
        String accessionNumber,
        String primaryDocument,
        String companyName,
        String formType,
        String fiscalPeriodEnd) {

    public static final PinnedFiling ALPHABET_FY2025_10K = new PinnedFiling(
            "0001652044",
            "0001652044-26-000018",
            "goog-20251231.htm",
            "Alphabet Inc.",
            "10-K",
            "2025-12-31");
}
