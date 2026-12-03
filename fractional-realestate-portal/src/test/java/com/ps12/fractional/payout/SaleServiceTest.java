package com.ps12.fractional.payout;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.sale.PortAdapters;
import com.ps12.fractional.sale.SaleService;
import com.ps12.fractional.sale.SaleSettlementExecutor;
import com.ps12.fractional.sale.SettleCommand;
import com.ps12.fractional.sale.dto.SaleResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SaleServiceTest {

    private SaleSettlementExecutor executor;
    private SaleService service;

    @BeforeEach
    void setUp() {
        executor = mock(SaleSettlementExecutor.class);
        service = new SaleService(executor, mock(PortAdapters.class), mock(PayoutRepository.class));
    }

    private SettleCommand command(String price, String key) {
        return new SettleCommand(1L, price == null ? null : new BigDecimal(price), key, 2L, false);
    }

    private void assertCode(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BusinessException.class,
                e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(expected));
    }

    @Test
    void missingIdempotencyKeyIsRejected() {
        assertCode(() -> service.settle(command("10.00", null)), ErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        assertCode(() -> service.settle(command("10.00", "   ")), ErrorCode.IDEMPOTENCY_KEY_REQUIRED);
        verify(executor, never()).execute(any());
    }

    @Test
    void overlongIdempotencyKeyIsRejected() {
        assertCode(() -> service.settle(command("10.00", "k".repeat(65))), ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void invalidPricesAreRejected() {
        assertCode(() -> service.settle(command(null, "k")), ErrorCode.VALIDATION_ERROR);
        assertCode(() -> service.settle(command("0", "k")), ErrorCode.VALIDATION_ERROR);
        assertCode(() -> service.settle(command("-1.00", "k")), ErrorCode.VALIDATION_ERROR);
        assertCode(() -> service.settle(command("10.005", "k")), ErrorCode.VALIDATION_ERROR);
        assertCode(() -> service.settle(command("99999999999999.99", "k")), ErrorCode.VALIDATION_ERROR);
        verify(executor, never()).execute(any());
    }

    @Test
    void priceIsNormalisedToTwoDecimals() {
        SaleResponse ok = new SaleResponse(1L, "SOLD", new BigDecimal("5.00"), new BigDecimal("5.00"),
                Instant.now(), List.of());
        when(executor.execute(any())).thenReturn(ok);

        assertThat(service.settle(command("5", "k"))).isSameAs(ok);
        verify(executor).execute(new SettleCommand(1L, new BigDecimal("5.00"), "k", 2L, false));
    }

    @Test
    void concurrentDuplicateIsResolvedByReReadingTheStoredResult() {
        SaleResponse stored = new SaleResponse(1L, "SOLD", new BigDecimal("5.00"), new BigDecimal("5.00"),
                Instant.now(), List.of());
        when(executor.execute(any())).thenThrow(new DataIntegrityViolationException("duplicate"));
        when(executor.isSold(1L)).thenReturn(true);
        when(executor.replay(any())).thenReturn(stored);

        assertThat(service.settle(command("5.00", "k"))).isSameAs(stored);
    }

    @Test
    void integrityViolationOnAnUnsoldPropertyIsNotSwallowed() {
        when(executor.execute(any())).thenThrow(new DataIntegrityViolationException("boom"));
        when(executor.isSold(1L)).thenReturn(false);

        assertThatThrownBy(() -> service.settle(command("5.00", "k")))
                .isInstanceOf(DataIntegrityViolationException.class);
        verify(executor, never()).replay(any());
    }
}
