package com.ps12.fractional.sale;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ProceedsLedgerWriter {

    private static final String INSERT_SQL = """
            INSERT INTO ledger_entries
                (txn_id, account, direction, amount, type, ref_type, ref_id, idempotency_key, created_at)
            VALUES
                (:txnId, :account, :direction, :amount, :type, :refType, :refId, :key, :createdAt)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    @Transactional(propagation = Propagation.MANDATORY)
    public void postSaleProceeds(Long propertyId, BigDecimal salePrice) {
        UUID txnId = UUID.randomUUID();
        String key = "sale-proceeds:" + propertyId;
        Timestamp now = Timestamp.from(Instant.now());
        insert(txnId, "EXTERNAL:SALE_PROCEEDS", "DEBIT", salePrice, propertyId, key, now);
        insert(txnId, "ESCROW:" + propertyId, "CREDIT", salePrice, propertyId, key, now);
    }

    private void insert(UUID txnId, String account, String direction, BigDecimal amount, Long propertyId,
                        String key, Timestamp createdAt) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("txnId", txnId)
                .addValue("account", account)
                .addValue("direction", direction)
                .addValue("amount", amount)
                .addValue("type", "DEPOSIT")
                .addValue("refType", "SALE")
                .addValue("refId", propertyId)
                .addValue("key", key)
                .addValue("createdAt", createdAt);
        jdbc.update(INSERT_SQL, params);
    }
}
