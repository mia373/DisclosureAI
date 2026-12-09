package com.disclosureai.financials;

import static org.assertj.core.api.Assertions.assertThat;

import com.disclosureai.filinglookup.PinnedFiling;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ingestion against a real Postgres — proves the Flyway schema, the upsert, and
 * the instant/duration null handling actually work, which the pure extractor
 * tests cannot.
 *
 * <p>Requires the local database to be up ({@code docker compose up -d}).
 * {@code @Transactional} rolls each test back, so this leaves no rows behind;
 * ON CONFLICT behaviour is still exercised because both writes happen inside the
 * one transaction.
 *
 * <p>Testcontainers would remove the need for a running database and is the
 * natural follow-up — deliberately not added yet to keep this step's dependency
 * surface unchanged.
 */
@SpringBootTest
@Transactional
class XbrlIngestionServiceTest {

    private static final PinnedFiling FILING = PinnedFiling.ALPHABET_FY2025_10K;

    @Autowired private XbrlIngestionService service;
    @Autowired private FinancialFactRepository repository;

    private JsonNode companyFacts;

    @BeforeEach
    void loadFixture() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/goog_companyfacts.json")) {
            companyFacts = service.parse(in);
        }
    }

    @Test
    @DisplayName("persists the pinned filing's facts and reads them back")
    void persistsFacts() {
        List<FinancialFact> ingested = service.ingest(companyFacts, FILING);
        assertThat(ingested).hasSize(XbrlConcept.values().length);

        List<FinancialFact> stored = repository.findByFiling(FILING.cik(), FILING.accessionNumber());
        assertThat(stored).hasSameSizeAs(ingested);
        assertThat(stored).extracting(FinancialFact::concept)
                .contains("Revenues", "NetIncomeLoss", "Assets", "Liabilities");
    }

    @Test
    @DisplayName("round-trips values and the nullable period_start without loss")
    void roundTripsValuesAndNullPeriodStart() {
        service.ingest(companyFacts, FILING);
        List<FinancialFact> stored = repository.findByFiling(FILING.cik(), FILING.accessionNumber());

        FinancialFact revenue = stored.stream()
                .filter(f -> f.concept().equals("Revenues")).findFirst().orElseThrow();
        assertThat(revenue.value()).isEqualByComparingTo(new BigDecimal("402836000000"));
        assertThat(revenue.periodStart()).isNotNull();

        FinancialFact assets = stored.stream()
                .filter(f -> f.concept().equals("Assets")).findFirst().orElseThrow();
        assertThat(assets.isInstant())
                .as("balance-sheet concepts must survive the round trip with a null period_start")
                .isTrue();
    }

    @Test
    @DisplayName("re-ingesting the same filing updates in place instead of duplicating")
    void reIngestIsIdempotent() {
        service.ingest(companyFacts, FILING);
        int afterFirst = repository.findByFiling(FILING.cik(), FILING.accessionNumber()).size();

        service.ingest(companyFacts, FILING);
        List<FinancialFact> afterSecond = repository.findByFiling(FILING.cik(), FILING.accessionNumber());

        assertThat(afterSecond).hasSize(afterFirst);
        assertThat(afterSecond).extracting(FinancialFact::concept).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("writes nothing when no concept resolves")
    void writesNothingWhenNothingResolves() {
        List<FinancialFact> ingested = service.ingest(companyFacts, "0000000000-00-000000",
                java.time.LocalDate.parse(FILING.fiscalPeriodEnd()));

        assertThat(ingested).isEmpty();
        assertThat(repository.findByFiling(FILING.cik(), "0000000000-00-000000")).isEmpty();
    }
}
