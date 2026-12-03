package com.ps12.fractional.sale;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SaleRepository {

    private static final String CLAIM_SQL = """
            UPDATE properties
               SET status = 'SOLD',
                   sale_price = :price,
                   sold_at = now(),
                   updated_at = now(),
                   version = version + 1
             WHERE id = :id AND status = 'FUNDED'
            RETURNING sold_at
            """;

    private static final String STATE_SQL = """
            SELECT status, sale_price, sold_at
              FROM properties
             WHERE id = :id
            """;

    private static final String INVESTED_SQL = """
            SELECT COALESCE(SUM(amount), 0)
              FROM ledger_entries
             WHERE account = :account
               AND direction = 'CREDIT'
               AND type = 'INVESTMENT'
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public Optional<Instant> claimSale(Long propertyId, BigDecimal salePrice) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", propertyId)
                .addValue("price", salePrice);
        List<Instant> rows = jdbc.query(CLAIM_SQL, params, (rs, i) -> toInstant(rs.getTimestamp(1)));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public Optional<SaleState> state(Long propertyId) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("id", propertyId);
        List<SaleState> rows = jdbc.query(STATE_SQL, params, (rs, i) -> new SaleState(
                rs.getString("status"),
                rs.getBigDecimal("sale_price"),
                toInstant(rs.getTimestamp("sold_at"))));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public BigDecimal totalInvested(Long propertyId) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("account", "ESCROW:" + propertyId);
        BigDecimal value = jdbc.queryForObject(INVESTED_SQL, params, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    private static Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
