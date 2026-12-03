package com.ps12.fractional.auth;

import com.ps12.fractional.seed.DemoDataSeeder;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class AuthFlowTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15");

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DemoDataSeeder seeder;

    private ResponseEntity<Map<String, Object>> call(HttpMethod method, String path, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(path, method, new HttpEntity<>(body, headers), new ParameterizedTypeReference<>() {
        });
    }

    private String login(String email, String password) {
        ResponseEntity<Map<String, Object>> response =
                call(HttpMethod.POST, "/api/auth/login", Map.of("email", email, "password", password), null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (String) response.getBody().get("token");
    }

    @Test
    void seededUsersCanLogin() {
        Map<String, String> users = Map.of(
                "admin@demo.com", "Admin@123",
                "broker@demo.com", "Broker@123",
                "investor1@demo.com", "Invest@123",
                "investor2@demo.com", "Invest@123",
                "investor3@demo.com", "Invest@123");
        users.forEach((email, password) -> assertThat(login(email, password)).isNotBlank());
    }

    @Test
    void meRequiresValidToken() {
        ResponseEntity<Map<String, Object>> anonymous = call(HttpMethod.GET, "/api/auth/me", null, null);
        assertThat(anonymous.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous.getBody()).containsEntry("code", "UNAUTHORIZED");

        String token = login("broker@demo.com", "Broker@123");
        ResponseEntity<Map<String, Object>> me = call(HttpMethod.GET, "/api/auth/me", null, token);
        assertThat(me.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(me.getBody()).containsEntry("email", "broker@demo.com").containsEntry("role", "BROKER");
    }

    @Test
    void wrongPasswordIsRejected() {
        ResponseEntity<Map<String, Object>> response = call(HttpMethod.POST, "/api/auth/login",
                Map.of("email", "admin@demo.com", "password", "wrong-password"), null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).containsEntry("code", "UNAUTHORIZED");
    }

    @Test
    void investorRegistrationCreatesWallet() {
        String email = "new-" + UUID.randomUUID() + "@demo.com";
        Map<String, Object> body = Map.of("email", email, "password", "Password@1", "name", "New Investor", "role", "INVESTOR");

        ResponseEntity<Map<String, Object>> created = call(HttpMethod.POST, "/api/auth/register", body, null);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Number id = (Number) created.getBody().get("id");

        Integer wallets = jdbc.queryForObject("SELECT COUNT(*) FROM wallets WHERE user_id = ?", Integer.class, id.longValue());
        assertThat(wallets).isEqualTo(1);
        assertThat(login(email, "Password@1")).isNotBlank();

        ResponseEntity<Map<String, Object>> duplicate = call(HttpMethod.POST, "/api/auth/register", body, null);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(duplicate.getBody()).containsEntry("code", "VALIDATION_ERROR");
    }

    @Test
    void adminSelfRegistrationIsRejected() {
        ResponseEntity<Map<String, Object>> response = call(HttpMethod.POST, "/api/auth/register",
                Map.of("email", "evil-" + UUID.randomUUID() + "@demo.com", "password", "Password@1", "name", "Evil", "role", "ADMIN"), null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).containsEntry("code", "VALIDATION_ERROR");
    }

    @Test
    void seededDataIsConsistent() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM properties", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT units_sold FROM properties WHERE id = 2", Integer.class)).isEqualTo(8);
        assertThat(jdbc.queryForObject("SELECT status FROM properties WHERE id = 3", String.class)).isEqualTo("FUNDED");
        assertThat(jdbc.queryForObject("SELECT status FROM properties WHERE id = 4", String.class)).isEqualTo("PENDING_APPROVAL");
        assertThat(jdbc.queryForObject("SELECT SUM(units) FROM holdings WHERE property_id = 3", Integer.class)).isEqualTo(100);
        assertThat(jdbc.queryForObject("SELECT SUM(units) FROM holdings WHERE property_id = 2", Integer.class)).isEqualTo(8);

        Integer unbalanced = jdbc.queryForObject(
                "SELECT COUNT(*) FROM (SELECT txn_id FROM ledger_entries GROUP BY txn_id "
                        + "HAVING SUM(CASE WHEN direction = 'DEBIT' THEN amount ELSE -amount END) <> 0) t", Integer.class);
        assertThat(unbalanced).isZero();

        BigDecimal escrow = jdbc.queryForObject(
                "SELECT COALESCE(SUM(CASE WHEN direction = 'CREDIT' THEN amount ELSE -amount END), 0) "
                        + "FROM ledger_entries WHERE account = 'ESCROW:3'", BigDecimal.class);
        assertThat(escrow).isEqualByComparingTo("100000.00");

        BigDecimal invested = jdbc.queryForObject(
                "SELECT COALESCE(SUM(amount), 0) FROM investments WHERE investor_id = "
                        + "(SELECT id FROM users WHERE email = 'investor1@demo.com')", BigDecimal.class);
        BigDecimal balance = jdbc.queryForObject(
                "SELECT balance FROM wallets WHERE user_id = (SELECT id FROM users WHERE email = 'investor1@demo.com')",
                BigDecimal.class);
        assertThat(balance).isEqualByComparingTo(new BigDecimal("1000000.00").subtract(invested));
    }

    @Test
    void seederIsIdempotent() {
        Integer propertiesBefore = jdbc.queryForObject("SELECT COUNT(*) FROM properties", Integer.class);
        Integer ledgerBefore = jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class);
        Integer usersBefore = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);

        seeder.seed();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM properties", Integer.class)).isEqualTo(propertiesBefore);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entries", Integer.class)).isEqualTo(ledgerBefore);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isEqualTo(usersBefore);
    }
}
