package com.disclosureai.financials;

import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Turns an XBRL Company Facts JSON document into the facts belonging to one
 * specific filing and reporting period (Engineering Decision 11).
 *
 * <p>The Company Facts API is company-level normalized history, not filing-scoped
 * — a single concept's array spans every filing the company has ever made. Two
 * filters, in order, narrow it to what we want:
 *
 * <ol>
 *   <li><b>Accession.</b> Every fact entry carries an {@code accn} field naming
 *       the filing that reported it, so scoping to the pinned filing is exact
 *       rather than inferred.
 *   <li><b>Period.</b> Accession alone is not enough: a 10-K restates prior years
 *       as comparatives under the same accession (Alphabet's FY2025 10-K reports
 *       three years of revenue and two balance-sheet dates). Selecting on
 *       {@code end} picks out the period the filing is actually <em>for</em>.
 * </ol>
 *
 * <p>Filtering on "latest" instead would be wrong in a way that fails quietly:
 * in the pinned fixture the last {@code NetIncomeLoss} entry belongs to a
 * subsequent 10-Q, so "latest" yields a quarterly figure labelled as annual.
 *
 * <p>Parsing is deliberately {@link JsonNode}-based rather than mapped to typed
 * records: concept names are JSON <em>keys</em>, and a filer may use any of
 * hundreds of them, so a fixed class shape does not fit the document.
 */
@Component
public class CompanyFactsExtractor {

    private static final String TAXONOMY = "us-gaap";
    private static final String UNIT_USD = "USD";

    /**
     * Extracts one fact per {@link XbrlConcept} for the given filing and period.
     *
     * <p>Concepts that cannot be resolved are omitted rather than throwing: a
     * filer legitimately may not tag every line item, and a partial financials
     * panel is more useful than a failed ingest. Callers that require a specific
     * concept should check the result.
     *
     * @param companyFacts   parsed root of the Company Facts JSON document
     * @param accessionNumber dashed accession of the pinned filing, e.g. "0001652044-26-000018"
     * @param periodEnd      the period the filing reports on, e.g. 2025-12-31
     */
    public List<FinancialFact> extract(JsonNode companyFacts, String accessionNumber, LocalDate periodEnd) {
        String cik = paddedCik(companyFacts);
        List<FinancialFact> facts = new ArrayList<>();

        for (XbrlConcept concept : XbrlConcept.values()) {
            resolve(companyFacts, concept, accessionNumber, periodEnd)
                    .map(resolved -> toFact(cik, accessionNumber, resolved))
                    .ifPresent(facts::add);
        }
        return facts;
    }

    /**
     * Walks the concept's fallback list and returns the first candidate that has
     * an entry for this accession <em>and</em> period.
     *
     * <p>The two conditions are checked together on purpose. A candidate name can
     * be present in the document with facts from entirely different filings — in
     * the pinned fixture {@code RevenueFromContractWithCustomerExcludingAssessedTax}
     * is exactly that case. Treating mere presence as a match would resolve to a
     * concept carrying no data for this filing and silently drop revenue.
     */
    private Optional<ResolvedEntry> resolve(
            JsonNode companyFacts, XbrlConcept concept, String accessionNumber, LocalDate periodEnd) {

        for (String candidateName : concept.candidateNames()) {
            JsonNode entries = companyFacts
                    .path("facts").path(TAXONOMY).path(candidateName)
                    .path("units").path(UNIT_USD);

            if (!entries.isArray()) {
                continue;
            }
            Optional<JsonNode> match = selectEntry(entries, accessionNumber, periodEnd);
            if (match.isPresent()) {
                return match.map(entry -> new ResolvedEntry(candidateName, entry));
            }
        }
        return Optional.empty();
    }

    /**
     * Picks the single entry matching both accession and period end.
     *
     * <p>Where several entries share an end date — a filing can report both a
     * full-year and a fourth-quarter figure ending on the same day — the longest
     * duration wins, since a 10-K's headline figures are annual. Instant concepts
     * have no duration and are unaffected.
     */
    private Optional<JsonNode> selectEntry(JsonNode entries, String accessionNumber, LocalDate periodEnd) {
        List<JsonNode> matches = new ArrayList<>();
        for (JsonNode entry : entries) {
            boolean sameFiling = accessionNumber.equals(entry.path("accn").asString(null));
            boolean samePeriod = periodEnd.equals(parseDate(entry, "end"));
            if (sameFiling && samePeriod) {
                matches.add(entry);
            }
        }
        return matches.stream().max(Comparator.comparingLong(this::durationDays));
    }

    private long durationDays(JsonNode entry) {
        LocalDate start = parseDate(entry, "start");
        LocalDate end = parseDate(entry, "end");
        return start == null || end == null ? 0L : ChronoUnit.DAYS.between(start, end);
    }

    private FinancialFact toFact(String cik, String accessionNumber, ResolvedEntry resolved) {
        JsonNode entry = resolved.entry();
        return new FinancialFact(
                cik,
                accessionNumber,
                resolved.conceptName(),
                new BigDecimal(entry.path("val").asString()),
                UNIT_USD,
                parseDate(entry, "start"),
                parseDate(entry, "end"),
                entry.path("fy").asInt(),
                entry.path("fp").asString());
    }

    /**
     * The document's {@code cik} is a bare number; the schema and every EDGAR URL
     * use the zero-padded 10-digit form.
     */
    private String paddedCik(JsonNode companyFacts) {
        return "%010d".formatted(companyFacts.path("cik").asLong());
    }

    /** Returns null for absent or empty fields — instant concepts have no {@code start}. */
    private LocalDate parseDate(JsonNode entry, String field) {
        String raw = entry.path(field).asString(null);
        return raw == null || raw.isBlank() ? null : LocalDate.parse(raw);
    }

    /** A concept name that resolved, paired with the fact entry it resolved to. */
    private record ResolvedEntry(String conceptName, JsonNode entry) {}
}
