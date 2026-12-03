package com.ps12.fractional.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LedgerService {
    private final JdbcTemplate jdbc;
    public LedgerService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID writeBalanced(String debitAccount, String creditAccount,
            BigDecimal debitAmount, BigDecimal creditAmount, String type,
            String refType, Long refId, String debitKey, String creditKey) {
        if (debitAmount == null || creditAmount == null || debitAmount.signum() <= 0
                || debitAmount.compareTo(creditAmount) != 0 || debitAccount.equals(creditAccount))
            throw new IllegalArgumentException("A ledger transaction requires equal positive debit and credit amounts");
        UUID txn = UUID.randomUUID();
        Instant now = Instant.now();
        insert(txn, debitAccount, "DEBIT", debitAmount, type, refType, refId, debitKey, now);
        insert(txn, creditAccount, "CREDIT", creditAmount, type, refType, refId, creditKey, now);
        return txn;
    }

    private void insert(UUID txn, String account, String direction, BigDecimal amount,
            String type, String refType, Long refId, String key, Instant now) {
        jdbc.update("""
            INSERT INTO ledger_entries(txn_id,account,direction,amount,type,ref_type,ref_id,idempotency_key,created_at)
            VALUES (?,?,?,?,?,?,?,?,?)
            """, txn, account, direction, amount, type, refType, refId, key, now);
    }
}
