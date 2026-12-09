package com.disclosureai.financials;

import java.sql.Date;
import java.sql.Types;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Writes extracted XBRL facts to {@code financial_facts} using native SQL
 * (Approach A: Spring Data JDBC plus hand-written SQL rather than an ORM).
 */
@Repository
public class FinancialFactRepository {

    /**
     * Upsert rather than plain insert so re-ingesting a filing corrects existing
     * rows instead of duplicating them — EDGAR does restate facts, and an ingest
     * that has to be run twice should converge. Targets the unique constraint
     * added in {@code V2__financial_facts_unique.sql}.
     */
    private static final String UPSERT_SQL = """
            INSERT INTO financial_facts
                (cik, filing_accession, concept, value, unit,
                 period_start, period_end, fiscal_year, fiscal_period)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (cik, filing_accession, concept, period_end)
            DO UPDATE SET
                value         = EXCLUDED.value,
                unit          = EXCLUDED.unit,
                period_start  = EXCLUDED.period_start,
                fiscal_year   = EXCLUDED.fiscal_year,
                fiscal_period = EXCLUDED.fiscal_period
            """;

    private final JdbcTemplate jdbcTemplate;

    public FinancialFactRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Inserts or updates every fact in one batch. */
    public void upsertAll(List<FinancialFact> facts) {
        jdbcTemplate.batchUpdate(UPSERT_SQL, facts, facts.size(), (ps, fact) -> {
            ps.setString(1, fact.cik());
            ps.setString(2, fact.filingAccession());
            ps.setString(3, fact.concept());
            ps.setBigDecimal(4, fact.value());
            ps.setString(5, fact.unit());
            // Instant concepts have no start date; setNull is required because
            // setDate(null) is ambiguous to the driver.
            if (fact.periodStart() == null) {
                ps.setNull(6, Types.DATE);
            } else {
                ps.setDate(6, Date.valueOf(fact.periodStart()));
            }
            ps.setDate(7, Date.valueOf(fact.periodEnd()));
            ps.setInt(8, fact.fiscalYear());
            ps.setString(9, fact.fiscalPeriod());
        });
    }

    /** Facts recorded for one filing, for the financials panel and for verification. */
    public List<FinancialFact> findByFiling(String cik, String accessionNumber) {
        return jdbcTemplate.query(
                """
                SELECT cik, filing_accession, concept, value, unit,
                       period_start, period_end, fiscal_year, fiscal_period
                  FROM financial_facts
                 WHERE cik = ? AND filing_accession = ?
                 ORDER BY concept
                """,
                (rs, rowNum) -> new FinancialFact(
                        rs.getString("cik"),
                        rs.getString("filing_accession"),
                        rs.getString("concept"),
                        rs.getBigDecimal("value"),
                        rs.getString("unit"),
                        rs.getDate("period_start") == null ? null : rs.getDate("period_start").toLocalDate(),
                        rs.getDate("period_end").toLocalDate(),
                        rs.getInt("fiscal_year"),
                        rs.getString("fiscal_period")),
                cik, accessionNumber);
    }
}
