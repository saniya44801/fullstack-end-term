package com.ps12.fractional.seed;

import com.ps12.fractional.user.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@Profile("demo")
@RequiredArgsConstructor
public class DemoDataSeeder implements ApplicationRunner {

    private static final String LEDGER_INSERT =
            "INSERT INTO ledger_entries (txn_id, account, direction, amount, type, ref_type, ref_id, idempotency_key) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.seed.initial-wallet-balance:1000000.00}")
    private BigDecimal initialWalletBalance;

    @Override
    public void run(ApplicationArguments args) {
        seed();
    }

    public void seed() {
        transactionTemplate.executeWithoutResult(status -> populate());
    }

    private void populate() {
        ensureUser("admin@demo.com", "Admin@123", "Demo Admin", Role.ADMIN);
        Long brokerId = ensureUser("broker@demo.com", "Broker@123", "Demo Broker", Role.BROKER);
        Long investor1 = ensureUser("investor1@demo.com", "Invest@123", "Investor One", Role.INVESTOR);
        Long investor2 = ensureUser("investor2@demo.com", "Invest@123", "Investor Two", Role.INVESTOR);
        Long investor3 = ensureUser("investor3@demo.com", "Invest@123", "Investor Three", Role.INVESTOR);

        List<Long> investors = List.of(investor1, investor2, investor3);
        investors.forEach(this::ensureWallet);

        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM properties", Integer.class);
        if (existing != null && existing > 0) {
            log.info("Demo data already present, seeding skipped");
            return;
        }

        investors.forEach(this::deposit);

        Long property1 = insertProperty(brokerId, "Skyline Commercial Tower",
                "Grade-A office tower in a prime business district.",
                "Mumbai", "COMMERCIAL", "100000.00", 1000, "100.00", 0, "LISTED");
        Long property2 = insertProperty(brokerId, "Lakeside Luxury Villas",
                "Gated lakeside villa community with shared amenities.",
                "Bengaluru", "RESIDENTIAL", "50000.00", 10, "5000.00", 8, "LISTED");
        Long property3 = insertProperty(brokerId, "Greenfield Logistics Park",
                "Fully leased logistics and warehousing campus.",
                "Pune", "INDUSTRIAL", "100000.00", 100, "1000.00", 100, "FUNDED");
        insertProperty(brokerId, "Harbor View Apartments",
                "Waterfront apartment complex awaiting approval.",
                "Chennai", "RESIDENTIAL", "100000.00", 500, "200.00", 0, "PENDING_APPROVAL");

        invest(property2, investor1, 5, new BigDecimal("5000.00"));
        invest(property2, investor2, 3, new BigDecimal("5000.00"));
        invest(property3, investor1, 33, new BigDecimal("1000.00"));
        invest(property3, investor2, 33, new BigDecimal("1000.00"));
        invest(property3, investor3, 34, new BigDecimal("1000.00"));

        log.info("Demo data seeded: properties {}, {}, {} and one pending property", property1, property2, property3);
    }

    private Long ensureUser(String email, String password, String name, Role role) {
        List<Long> existing = jdbc.queryForList("SELECT id FROM users WHERE email = ?", Long.class, email);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        return jdbc.queryForObject(
                "INSERT INTO users (email, password_hash, name, role) VALUES (?, ?, ?, ?) RETURNING id",
                Long.class, email, passwordEncoder.encode(password), name, role.name());
    }

    private void ensureWallet(Long userId) {
        jdbc.update("INSERT INTO wallets (user_id, balance) VALUES (?, 0) ON CONFLICT (user_id) DO NOTHING", userId);
    }

    private void deposit(Long investorId) {
        jdbc.update("UPDATE wallets SET balance = balance + ? WHERE user_id = ?", initialWalletBalance, investorId);
        postLedger("EXTERNAL:DEMO_FUNDS", "WALLET:" + investorId, initialWalletBalance,
                "DEPOSIT", "USER", investorId, "seed-deposit-" + investorId);
    }

    private Long insertProperty(Long brokerId, String title, String description, String city, String type,
                                String totalValue, int totalUnits, String unitPrice, int unitsSold, String status) {
        return jdbc.queryForObject(
                "INSERT INTO properties (broker_id, title, description, city, property_type, total_value, total_units, "
                        + "unit_price, units_sold, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, brokerId, title, description, city, type,
                new BigDecimal(totalValue), totalUnits, new BigDecimal(unitPrice), unitsSold, status);
    }

    private void invest(Long propertyId, Long investorId, int units, BigDecimal unitPrice) {
        BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(units));
        Long investmentId = jdbc.queryForObject(
                "INSERT INTO investments (property_id, investor_id, units, amount, idempotency_key, request_hash) "
                        + "VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class, propertyId, investorId, units, amount,
                "seed-" + propertyId + "-" + investorId, propertyId + ":" + units);
        jdbc.update("INSERT INTO holdings (property_id, investor_id, units) VALUES (?, ?, ?)",
                propertyId, investorId, units);
        postLedger("WALLET:" + investorId, "ESCROW:" + propertyId, amount,
                "INVESTMENT", "INVESTMENT", investmentId, "seed-invest-" + propertyId + "-" + investorId);
        int updated = jdbc.update("UPDATE wallets SET balance = balance - ? WHERE user_id = ? AND balance >= ?",
                amount, investorId, amount);
        if (updated != 1) {
            throw new IllegalStateException("Seed wallet debit failed for investor " + investorId);
        }
    }

    private void postLedger(String debitAccount, String creditAccount, BigDecimal amount, String type,
                            String refType, Long refId, String idempotencyKey) {
        UUID txnId = UUID.randomUUID();
        jdbc.update(LEDGER_INSERT, txnId, debitAccount, "DEBIT", amount, type, refType, refId, idempotencyKey);
        jdbc.update(LEDGER_INSERT, txnId, creditAccount, "CREDIT", amount, type, refType, refId, idempotencyKey);
    }
}
