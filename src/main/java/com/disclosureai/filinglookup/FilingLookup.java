package com.disclosureai.filinglookup;

import org.springframework.stereotype.Component;

/**
 * CIK/accession-number normalization and EDGAR URL construction, shared by
 * the XBRL and narrative ingestion paths (Engineering Decision 6).
 *
 * <pre>
 * accession "0001652044-26-000018"  --strip dashes-->  "000165204426000018"
 * cik "1652044"                     --zero-pad(10)-->  "0001652044"
 * </pre>
 */
@Component
public class FilingLookup {

    /** Strips dashes: "0001652044-26-000018" -> "000165204426000018". */
    public String accessionWithoutDashes(String accessionNumber) {
        return accessionNumber.replace("-", "");
    }

    /** Zero-pads a CIK to EDGAR's 10-digit form: "1652044" -> "0001652044". */
    public String padCik(String cik) {
        return cik.length() >= 10 ? cik : "0".repeat(10 - cik.length()) + cik;
    }

    /** CIK with leading zeros stripped, as used in Archives URLs: "0001652044" -> "1652044". */
    public String cikWithoutPadding(String cik) {
        String stripped = cik.replaceFirst("^0+", "");
        return stripped.isEmpty() ? "0" : stripped;
    }

    /**
     * Builds the URL for a filing's primary document under
     * https://www.sec.gov/Archives/edgar/data/{cik}/{accession-no-dashes}/{primaryDocument}
     */
    public String archiveDocumentUrl(String cik, String accessionNumber, String primaryDocument) {
        return "https://www.sec.gov/Archives/edgar/data/%s/%s/%s".formatted(
                cikWithoutPadding(cik), accessionWithoutDashes(accessionNumber), primaryDocument);
    }

    /** Builds the EDGAR Submissions API URL for a company's filing history. */
    public String submissionsUrl(String cik) {
        return "https://data.sec.gov/submissions/CIK%s.json".formatted(padCik(cik));
    }

    /** Builds the XBRL Company Facts API URL for a company. */
    public String companyFactsUrl(String cik) {
        return "https://data.sec.gov/api/xbrl/companyfacts/CIK%s.json".formatted(padCik(cik));
    }
}
