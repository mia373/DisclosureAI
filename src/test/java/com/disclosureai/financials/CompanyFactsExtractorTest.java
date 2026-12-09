package com.disclosureai.financials;

import static org.assertj.core.api.Assertions.assertThat;

import com.disclosureai.filinglookup.PinnedFiling;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Extraction logic exercised against the real downloaded fixture (Engineering
 * Decision 9 — prove the mechanics on a fixed input before adding live EDGAR
 * fetching to the list of things that can fail).
 *
 * <p>No Spring context and no database: this is the pure filtering and
 * concept-resolution logic, which is where the subtle bugs live.
 */
class CompanyFactsExtractorTest {

    private static final PinnedFiling FILING = PinnedFiling.ALPHABET_FY2025_10K;
    private static final LocalDate PERIOD_END = LocalDate.parse(FILING.fiscalPeriodEnd());

    private static JsonNode companyFacts;

    private final CompanyFactsExtractor extractor = new CompanyFactsExtractor();

    @BeforeAll
    static void loadFixture() throws Exception {
        try (InputStream in = CompanyFactsExtractorTest.class
                .getResourceAsStream("/fixtures/goog_companyfacts.json")) {
            assertThat(in).as("company facts fixture must be on the test classpath").isNotNull();
            companyFacts = new ObjectMapper().readTree(in);
        }
    }

    private Map<String, FinancialFact> extractByConcept() {
        return extractor.extract(companyFacts, FILING.accessionNumber(), PERIOD_END).stream()
                .collect(Collectors.toMap(FinancialFact::concept, Function.identity()));
    }

    @Test
    @DisplayName("resolves every configured concept for the pinned filing")
    void resolvesAllConcepts() {
        List<FinancialFact> facts =
                extractor.extract(companyFacts, FILING.accessionNumber(), PERIOD_END);

        assertThat(facts).hasSize(XbrlConcept.values().length);
        assertThat(facts).allSatisfy(fact -> {
            assertThat(fact.cik()).isEqualTo(FILING.cik());
            assertThat(fact.filingAccession()).isEqualTo(FILING.accessionNumber());
            assertThat(fact.periodEnd()).isEqualTo(PERIOD_END);
            assertThat(fact.unit()).isEqualTo("USD");
            assertThat(fact.fiscalYear()).isEqualTo(2025);
            assertThat(fact.fiscalPeriod()).isEqualTo("FY");
        });
    }

    @Test
    @DisplayName("extracts the FY2025 figures the filing actually reports")
    void extractsCorrectValues() {
        Map<String, FinancialFact> byConcept = extractByConcept();

        assertThat(byConcept.get("Revenues").value())
                .isEqualByComparingTo(new BigDecimal("402836000000"));
        assertThat(byConcept.get("NetIncomeLoss").value())
                .isEqualByComparingTo(new BigDecimal("132170000000"));
        assertThat(byConcept.get("Assets").value())
                .isEqualByComparingTo(new BigDecimal("595281000000"));
        assertThat(byConcept.get("Liabilities").value())
                .isEqualByComparingTo(new BigDecimal("180016000000"));
        assertThat(byConcept.get("CashAndCashEquivalentsAtCarryingValue").value())
                .isEqualByComparingTo(new BigDecimal("30708000000"));
    }

    @Test
    @DisplayName("skips a fallback candidate that exists in the document but has no facts for this filing")
    void skipsCandidateWithNoFactsForThisFiling() {
        // Alphabet tags revenue as "Revenues" in this filing. The next candidate,
        // RevenueFromContractWithCustomerExcludingAssessedTax, is present in the
        // company's fact history but reports nothing under this accession — so
        // "is the concept present?" is the wrong resolution test, and this asserts
        // the resolver uses "does it have facts for THIS filing?" instead.
        JsonNode passedOver = companyFacts
                .path("facts").path("us-gaap")
                .path("RevenueFromContractWithCustomerExcludingAssessedTax");

        assertThat(passedOver.isMissingNode())
                .as("precondition: the passed-over candidate really is in the document")
                .isFalse();

        long entriesForThisFiling = 0;
        for (JsonNode entry : passedOver.path("units").path("USD")) {
            if (FILING.accessionNumber().equals(entry.path("accn").asText())) {
                entriesForThisFiling++;
            }
        }
        assertThat(entriesForThisFiling)
                .as("precondition: but it reports nothing under this accession")
                .isZero();

        assertThat(extractByConcept()).containsKey("Revenues");
    }

    @Test
    @DisplayName("scopes to the pinned period rather than the most recent entry")
    void ignoresLaterPeriodsFromSubsequentFilings() {
        // The fixture's NetIncomeLoss array ends with a 2026 Q1 10-Q entry, so an
        // implementation that took the last element — or the highest end date —
        // would report a quarterly figure as the annual one. This is exactly the
        // silent-wrongness Engineering Decision 10 pins the filing to avoid.
        JsonNode netIncomeEntries =
                companyFacts.path("facts").path("us-gaap").path("NetIncomeLoss").path("units").path("USD");
        JsonNode lastEntry = netIncomeEntries.get(netIncomeEntries.size() - 1);

        assertThat(lastEntry.path("form").asText())
                .as("precondition: fixture's last entry is from a later filing")
                .isEqualTo("10-Q");

        FinancialFact netIncome = extractByConcept().get("NetIncomeLoss");
        assertThat(netIncome.periodEnd()).isEqualTo(PERIOD_END);
        assertThat(netIncome.value()).isNotEqualByComparingTo(new BigDecimal(lastEntry.path("val").asText()));
    }

    @Test
    @DisplayName("excludes prior-year comparatives reported under the same accession")
    void excludesComparativePeriods() {
        // The 10-K reports three years of revenue under one accession. Only the
        // period the filing is for should be ingested.
        long revenueEntriesForFiling = 0;
        for (JsonNode entry : companyFacts
                .path("facts").path("us-gaap").path("Revenues").path("units").path("USD")) {
            if (FILING.accessionNumber().equals(entry.path("accn").asText())) {
                revenueEntriesForFiling++;
            }
        }
        assertThat(revenueEntriesForFiling)
                .as("precondition: the filing reports multiple revenue periods")
                .isGreaterThan(1);

        List<FinancialFact> facts =
                extractor.extract(companyFacts, FILING.accessionNumber(), PERIOD_END);
        assertThat(facts).filteredOn(fact -> fact.concept().equals("Revenues")).hasSize(1);
    }

    @Test
    @DisplayName("distinguishes instant balance-sheet concepts from flow concepts")
    void modelsInstantAndDurationConceptsDifferently() {
        Map<String, FinancialFact> byConcept = extractByConcept();

        FinancialFact assets = byConcept.get("Assets");
        assertThat(assets.isInstant()).isTrue();
        assertThat(assets.periodStart()).isNull();

        FinancialFact revenue = byConcept.get("Revenues");
        assertThat(revenue.isInstant()).isFalse();
        assertThat(revenue.periodStart()).isEqualTo(LocalDate.of(2025, 1, 1));
    }

    @Test
    @DisplayName("returns nothing for an accession the company never filed")
    void returnsEmptyForUnknownAccession() {
        assertThat(extractor.extract(companyFacts, "0000000000-00-000000", PERIOD_END)).isEmpty();
    }

    @Test
    @DisplayName("returns nothing when the filing exists but the period does not")
    void returnsEmptyForUnreportedPeriod() {
        assertThat(extractor.extract(companyFacts, FILING.accessionNumber(), LocalDate.of(1999, 12, 31)))
                .isEmpty();
    }

    @Test
    @DisplayName("pads the CIK to EDGAR's 10-digit form")
    void padsCik() {
        Optional<FinancialFact> any =
                extractor.extract(companyFacts, FILING.accessionNumber(), PERIOD_END).stream().findFirst();
        assertThat(any).isPresent();
        // The document carries cik as the bare number 1652044; the schema and
        // every EDGAR URL use the padded form.
        assertThat(any.get().cik()).isEqualTo("0001652044").hasSize(10);
    }
}
