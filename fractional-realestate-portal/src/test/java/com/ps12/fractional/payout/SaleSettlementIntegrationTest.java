package com.ps12.fractional.payout;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("demo")
@EnabledIf("dockerAvailable")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SaleSettlementIntegrationTest {

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15");

    private static final long LISTED_PROPERTY = 1L;
    private static final long FUNDED_PROPERTY = 3L;
    private static final String SALE_PRICE = "100000.01";
    private static final String SALE_KEY = "s3-it-sale-key-0001";

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    private String login(String email, String password) {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                "/api/auth/login", Map.of("email", email, "password", password), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody().get("token").asText();
    }

    private String adminToken() {
        return login("admin@demo.com", "Admin@123");
    }

    private ResponseEntity<JsonNode> settle(String token, long propertyId, String price, String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (key != null) {
            headers.set("Idempotency-Key", key);
        }
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(Map.of("salePrice", new BigDecimal(price)), headers);
        return rest.exchange("/api/properties/" + propertyId + "/sale", HttpMethod.POST, entity, JsonNode.class);
    }

    private ResponseEntity<JsonNode> get(String token, String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    private BigDecimal investorWalletTotal() {
        return jdbc.queryForObject(
                "SELECT COALESCE(SUM(balance), 0) FROM wallets WHERE user_id IN "
                        + "(SELECT investor_id FROM holdings WHERE property_id = ?)",
                BigDecimal.class, FUNDED_PROPERTY);
    }

    private long ledgerRowCount() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Long.class);
        return count == null ? 0 : count;
    }

    @Test
    @Order(1)
    void listedPropertyCannotBeSold() {
        ResponseEntity<JsonNode> response = settle(adminToken(), LISTED_PROPERTY, "100.00", "s3-it-listed-key");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().get("code").asText()).isEqualTo("INVALID_STATE");
    }

    @Test
    @Order(2)
    void missingIdempotencyKeyIsRejected() {
        ResponseEntity<JsonNode> response = settle(adminToken(), FUNDED_PROPERTY, SALE_PRICE, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    @Order(3)
    void investorCannotSettleASale() {
        String token = login("investor1@demo.com", "Invest@123");

        ResponseEntity<JsonNode> response = settle(token, FUNDED_PROPERTY, SALE_PRICE, "s3-it-investor-key");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @Order(4)
    void reconciliationIsBalancedBeforeTheSale() {
        ResponseEntity<JsonNode> response = get(adminToken(), "/api/admin/properties/" + FUNDED_PROPERTY + "/reconciliation");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = response.getBody();
        assertThat(body.get("balanced").asBoolean()).isTrue();
        assertThat(body.get("totalInvested").decimalValue()).isEqualByComparingTo("100000.00");
        assertThat(body.get("escrowBalance").decimalValue()).isEqualByComparingTo("100000.00");
        assertThat(body.get("investorUnitsSum").asLong()).isEqualTo(100L);
    }

    @Test
    @Order(5)
    void fiveConcurrentIdenticalRequestsSettleExactlyOnce() throws Exception {
        String token = adminToken();
        BigDecimal walletsBefore = investorWalletTotal();
        int threads = 5;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<ResponseEntity<JsonNode>>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<ResponseEntity<JsonNode>> task = () -> {
                    ready.countDown();
                    go.await();
                    return settle(token, FUNDED_PROPERTY, SALE_PRICE, SALE_KEY);
                };
                futures.add(pool.submit(task));
            }
            ready.await();
            go.countDown();

            List<JsonNode> bodies = new ArrayList<>();
            for (Future<ResponseEntity<JsonNode>> future : futures) {
                ResponseEntity<JsonNode> response = future.get();
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
                bodies.add(response.getBody());
            }
            for (JsonNode body : bodies) {
                assertThat(body.get("status").asText()).isEqualTo("SOLD");
                assertThat(body.get("totalPaidOut").decimalValue()).isEqualByComparingTo(SALE_PRICE);
                assertThat(body.get("payouts")).hasSize(3);
                assertThat(body.get("payouts")).isEqualTo(bodies.get(0).get("payouts"));
            }
        } finally {
            pool.shutdownNow();
        }

        Long payoutRows = jdbc.queryForObject("SELECT COUNT(*) FROM payouts WHERE property_id = ?", Long.class, FUNDED_PROPERTY);
        BigDecimal payoutSum = jdbc.queryForObject(
                "SELECT SUM(amount) FROM payouts WHERE property_id = ?", BigDecimal.class, FUNDED_PROPERTY);
        assertThat(payoutRows).isEqualTo(3L);
        assertThat(payoutSum).isEqualByComparingTo(SALE_PRICE);
        assertThat(investorWalletTotal().subtract(walletsBefore)).isEqualByComparingTo(SALE_PRICE);

        Long proceedsRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ledger_entries WHERE idempotency_key = ?", Long.class, "sale-proceeds:" + FUNDED_PROPERTY);
        assertThat(proceedsRows).isEqualTo(2L);
    }

    @Test
    @Order(6)
    void payoutsMatchTheDeterministicRoundingRule() {
        ResponseEntity<JsonNode> response = get(adminToken(), "/api/properties/" + FUNDED_PROPERTY + "/payouts");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        for (JsonNode payout : response.getBody()) {
            int units = payout.get("units").asInt();
            BigDecimal expected = units == 34 ? new BigDecimal("34000.01") : new BigDecimal("33000.00");
            assertThat(payout.get("amount").decimalValue()).isEqualByComparingTo(expected);
        }
    }

    @Test
    @Order(7)
    void replayingTheSameKeyChangesNothing() {
        BigDecimal walletsBefore = investorWalletTotal();
        long ledgerBefore = ledgerRowCount();

        ResponseEntity<JsonNode> response = settle(adminToken(), FUNDED_PROPERTY, SALE_PRICE, SALE_KEY);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("totalPaidOut").decimalValue()).isEqualByComparingTo(SALE_PRICE);
        assertThat(investorWalletTotal()).isEqualByComparingTo(walletsBefore);
        assertThat(ledgerRowCount()).isEqualTo(ledgerBefore);
    }

    @Test
    @Order(8)
    void aDifferentKeyOnASoldPropertyIsAlreadySettled() {
        ResponseEntity<JsonNode> response = settle(adminToken(), FUNDED_PROPERTY, SALE_PRICE, "s3-it-other-key");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().get("code").asText()).isEqualTo("ALREADY_SETTLED");
    }

    @Test
    @Order(9)
    void theSameKeyWithADifferentPriceIsAnIdempotencyConflict() {
        ResponseEntity<JsonNode> response = settle(adminToken(), FUNDED_PROPERTY, "250000.00", SALE_KEY);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().get("code").asText()).isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    @Order(10)
    void reconciliationIsBalancedAfterTheSale() {
        ResponseEntity<JsonNode> response = get(adminToken(), "/api/admin/properties/" + FUNDED_PROPERTY + "/reconciliation");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = response.getBody();
        assertThat(body.get("balanced").asBoolean()).isTrue();
        assertThat(body.get("salePrice").decimalValue()).isEqualByComparingTo(SALE_PRICE);
        assertThat(body.get("totalPaidOut").decimalValue()).isEqualByComparingTo(SALE_PRICE);
        assertThat(body.get("escrowBalance").decimalValue()).isEqualByComparingTo("100000.00");
        assertThat(body.get("investorUnitsSum").asLong()).isEqualTo(100L);
    }

    @Test
    @Order(11)
    void everyLedgerTransactionStaysBalanced() {
        Long unbalanced = jdbc.queryForObject(
                "SELECT COUNT(*) FROM (SELECT txn_id FROM ledger_entries GROUP BY txn_id "
                        + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE 0 END) "
                        + "<> SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE 0 END)) t",
                Long.class);

        assertThat(unbalanced).isZero();
    }

    @Test
    @Order(12)
    void portfolioShowsThePayoutAfterTheSale() {
        String token = login("investor3@demo.com", "Invest@123");

        ResponseEntity<JsonNode> response = get(token, "/api/portfolio");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode holding = null;
        for (JsonNode candidate : response.getBody().get("holdings")) {
            if (candidate.get("propertyId").asLong() == FUNDED_PROPERTY) {
                holding = candidate;
            }
        }
        assertThat(holding).isNotNull();
        assertThat(holding.get("status").asText()).isEqualTo("SOLD");
        assertThat(holding.get("units").asInt()).isEqualTo(34);
        assertThat(holding.get("payoutReceived").decimalValue()).isEqualByComparingTo("34000.01");
        assertThat(holding.get("currentValue").decimalValue()).isEqualByComparingTo("34000.01");
    }

    @Test
    @Order(13)
    void anInvestorCannotReadAnotherRolesEndpoints() {
        String token = login("investor1@demo.com", "Invest@123");

        assertThat(get(token, "/api/properties/" + FUNDED_PROPERTY + "/payouts").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(get(token, "/api/admin/properties/" + FUNDED_PROPERTY + "/reconciliation").getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
