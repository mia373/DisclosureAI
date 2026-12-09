package com.disclosureai.financials;

import com.disclosureai.filinglookup.PinnedFiling;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ingests one filing's XBRL financial facts: parse, resolve concepts, scope to
 * the filing and period, persist.
 *
 * <p>The source of the JSON is intentionally the caller's concern. This slice is
 * built against a downloaded fixture first (Engineering Decision 9) so the
 * extraction and persistence logic is proven before live EDGAR fetching — with
 * its rate limits, User-Agent policy, and transient failures — is wired in. The
 * live path (Next Steps 5/11) supplies the same {@link JsonNode} from
 * {@code WebClient} and nothing here changes.
 */
@Service
public class XbrlIngestionService {

    private static final Logger log = LoggerFactory.getLogger(XbrlIngestionService.class);

    private final CompanyFactsExtractor extractor;
    private final FinancialFactRepository repository;
    private final ObjectMapper objectMapper;

    public XbrlIngestionService(
            CompanyFactsExtractor extractor,
            FinancialFactRepository repository,
            ObjectMapper objectMapper) {
        this.extractor = extractor;
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    /**
     * Ingests facts for a filing from an already-parsed Company Facts document.
     *
     * <p>Transactional so a filing's facts land all-or-nothing (Design Decision 7
     * — one relational database means partial-ingest consistency is the
     * database's job, not hand-rolled compensation logic).
     *
     * @return the facts persisted, for logging and verification
     */
    @Transactional
    public List<FinancialFact> ingest(JsonNode companyFacts, String accessionNumber, LocalDate periodEnd) {
        List<FinancialFact> facts = extractor.extract(companyFacts, accessionNumber, periodEnd);

        if (facts.isEmpty()) {
            log.warn("No XBRL facts resolved for accession {} period {} — check the concept "
                    + "fallback lists in XbrlConcept against this filer's tagging",
                    accessionNumber, periodEnd);
        } else {
            repository.upsertAll(facts);
            log.info("Ingested {} XBRL facts for accession {} period {}",
                    facts.size(), accessionNumber, periodEnd);
        }
        return facts;
    }

    /** Convenience overload for the pinned filing (Engineering Decision 10). */
    @Transactional
    public List<FinancialFact> ingest(JsonNode companyFacts, PinnedFiling filing) {
        return ingest(companyFacts, filing.accessionNumber(), LocalDate.parse(filing.fiscalPeriodEnd()));
    }

    /** Parses a Company Facts JSON document from a stream (fixture or live response body). */
    public JsonNode parse(InputStream companyFactsJson) throws IOException {
        return objectMapper.readTree(companyFactsJson);
    }
}
