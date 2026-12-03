package com.ps12.fractional.portfolio;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class PortfolioRepository {

    private static final String BALANCE_SQL = "SELECT balance FROM wallets WHERE user_id = :userId";

    private final NamedParameterJdbcTemplate jdbc;

    public BigDecimal walletBalance(Long userId) {
        List<BigDecimal> rows = jdbc.query(BALANCE_SQL, new MapSqlParameterSource("userId", userId),
                (rs, i) -> rs.getBigDecimal(1));
        return rows.isEmpty() || rows.get(0) == null ? BigDecimal.ZERO.setScale(2) : rows.get(0);
    }
}
