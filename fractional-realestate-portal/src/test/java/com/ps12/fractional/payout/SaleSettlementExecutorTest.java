package com.ps12.fractional.payout;

import com.ps12.fractional.common.error.BusinessException;
import com.ps12.fractional.common.error.ErrorCode;
import com.ps12.fractional.payout.dto.PayoutResponse;
import com.ps12.fractional.sale.HolderView;
import com.ps12.fractional.sale.PortAdapters;
import com.ps12.fractional.sale.ProceedsLedgerWriter;
import com.ps12.fractional.sale.PropertyView;
import com.ps12.fractional.sale.SaleRepository;
import com.ps12.fractional.sale.SaleSettlementExecutor;
import com.ps12.fractional.sale.SaleState;
import com.ps12.fractional.sale.SettleCommand;
import com.ps12.fractional.sale.dto.SaleResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SaleSettlementExecutorTest {

    private static final Long PROPERTY_ID = 5L;
    private static final Long BROKER_ID = 10L;

    private PortAdapters ports;
    private SaleRepository saleRepository;
    private ProceedsLedgerWriter proceedsLedgerWriter;
    private PayoutRepository payoutRepository;
    private SaleSettlementExecutor executor;

    @BeforeEach
    void setUp() {
        ports = mock(PortAdapters.class);
        saleRepository = mock(SaleRepository.class);
        proceedsLedgerWriter = mock(ProceedsLedgerWriter.class);
        payoutRepository = mock(PayoutRepository.class);
        executor = new SaleSettlementExecutor(ports, saleRepository, proceedsLedgerWriter, payoutRepository);

        AtomicLong ids = new AtomicLong(100);
        when(payoutRepository.save(any(Payout.class))).thenAnswer(invocation -> {
            Payout payout = invocation.getArgument(0);
            payout.setId(ids.incrementAndGet());
            payout.setCreatedAt(Instant.parse("2026-12-03T10:15:30Z"));
            return payout;
        });
    }

    private PropertyView property(String status, int totalUnits) {
        return new PropertyView(PROPERTY_ID, BROKER_ID, "Skyline Tower", "Pune", status, totalUnits, totalUnits,
                new BigDecimal("1000.00"), null);
    }

    private SettleCommand command(String price, String key, Long actor, boolean admin) {
        return new SettleCommand(PROPERTY_ID, new BigDecimal(price), key, actor, admin);
    }

    private void threeHolders() {
        when(ports.holdersOfProperty(PROPERTY_ID)).thenReturn(List.of(
                new HolderView(1L, PROPERTY_ID, 33),
                new HolderView(2L, PROPERTY_ID, 33),
                new HolderView(3L, PROPERTY_ID, 34)));
    }

    private Payout stored(long id, long investor, int units, String amount, String key) {
        return Payout.builder()
                .id(id)
                .propertyId(PROPERTY_ID)
                .investorId(investor)
                .units(units)
                .ownershipPct(new BigDecimal("33.0000"))
                .amount(new BigDecimal(amount))
                .idempotencyKey(key)
                .createdAt(Instant.parse("2026-12-03T10:15:30Z"))
                .build();
    }

    @Test
    void settlesFundedPropertyAndCreditsEveryHolder() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(PROPERTY_ID, new BigDecimal("100000.01")))
                .thenReturn(Optional.of(Instant.parse("2026-12-03T10:15:30Z")));
        threeHolders();

        SaleResponse response = executor.execute(command("100000.01", "key-1", BROKER_ID, false));

        assertThat(response.status()).isEqualTo("SOLD");
        assertThat(response.totalPaidOut()).isEqualByComparingTo("100000.01");
        assertThat(response.payouts()).extracting(PayoutResponse::amount).containsExactly(
                new BigDecimal("33000.00"), new BigDecimal("33000.00"), new BigDecimal("34000.01"));

        verify(proceedsLedgerWriter).postSaleProceeds(PROPERTY_ID, new BigDecimal("100000.01"));
        verify(ports).creditInvestorFromEscrow(1L, PROPERTY_ID, new BigDecimal("33000.00"), "payout:5:1", 101L);
        verify(ports).creditInvestorFromEscrow(2L, PROPERTY_ID, new BigDecimal("33000.00"), "payout:5:2", 102L);
        verify(ports).creditInvestorFromEscrow(3L, PROPERTY_ID, new BigDecimal("34000.01"), "payout:5:3", 103L);
    }

    @Test
    void adminCanSettleAPropertyOwnedByAnotherBroker() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.of(Instant.now()));
        threeHolders();

        SaleResponse response = executor.execute(command("100000.00", "key-admin", 999L, true));

        assertThat(response.payouts()).hasSize(3);
    }

    @Test
    void listedPropertyCannotBeSold() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("LISTED", 100)));

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.INVALID_STATE));

        verify(saleRepository, never()).claimSale(any(), any());
        verify(ports, never()).creditInvestorFromEscrow(anyLong(), anyLong(), any(), any(), anyLong());
    }

    @Test
    void pendingApprovalPropertyCannotBeSold() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("PENDING_APPROVAL", 100)));

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.INVALID_STATE));
    }

    @Test
    void brokerWhoDoesNotOwnThePropertyIsForbidden() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", 77L, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.FORBIDDEN));

        verify(saleRepository, never()).claimSale(any(), any());
    }

    @Test
    void unknownPropertyIsNotFound() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void replayWithSameKeyAndPriceReturnsStoredResultWithoutNewWork() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("SOLD", 100)));
        when(saleRepository.state(PROPERTY_ID)).thenReturn(Optional.of(
                new SaleState("SOLD", new BigDecimal("100000.01"), Instant.parse("2026-12-03T10:15:30Z"))));
        when(payoutRepository.findByPropertyIdOrderByInvestorIdAsc(PROPERTY_ID)).thenReturn(List.of(
                stored(1, 1, 33, "33000.00", "key-1"),
                stored(2, 2, 33, "33000.00", "key-1"),
                stored(3, 3, 34, "34000.01", "key-1")));

        SaleResponse response = executor.execute(command("100000.01", "key-1", BROKER_ID, false));

        assertThat(response.totalPaidOut()).isEqualByComparingTo("100000.01");
        assertThat(response.payouts()).hasSize(3);
        verify(saleRepository, never()).claimSale(any(), any());
        verify(payoutRepository, never()).save(any());
        verify(proceedsLedgerWriter, never()).postSaleProceeds(any(), any());
        verify(ports, never()).creditInvestorFromEscrow(anyLong(), anyLong(), any(), any(), anyLong());
    }

    @Test
    void differentKeyOnSoldPropertyIsAlreadySettled() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("SOLD", 100)));
        when(saleRepository.state(PROPERTY_ID)).thenReturn(Optional.of(
                new SaleState("SOLD", new BigDecimal("100000.01"), Instant.now())));
        when(payoutRepository.findByPropertyIdOrderByInvestorIdAsc(PROPERTY_ID)).thenReturn(List.of(
                stored(1, 1, 100, "100000.01", "key-1")));

        assertThatThrownBy(() -> executor.execute(command("100000.01", "key-2", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.ALREADY_SETTLED));
    }

    @Test
    void sameKeyWithDifferentPriceIsAnIdempotencyConflict() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("SOLD", 100)));
        when(saleRepository.state(PROPERTY_ID)).thenReturn(Optional.of(
                new SaleState("SOLD", new BigDecimal("100000.01"), Instant.now())));
        when(payoutRepository.findByPropertyIdOrderByInvestorIdAsc(PROPERTY_ID)).thenReturn(List.of(
                stored(1, 1, 100, "100000.01", "key-1")));

        assertThatThrownBy(() -> executor.execute(command("200000.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.IDEMPOTENCY_CONFLICT));
    }

    @Test
    void losingTheClaimRaceReturnsTheWinnersStoredResult() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.empty());
        when(saleRepository.state(PROPERTY_ID)).thenReturn(Optional.of(
                new SaleState("SOLD", new BigDecimal("100000.01"), Instant.parse("2026-12-03T10:15:30Z"))));
        when(payoutRepository.findByPropertyIdOrderByInvestorIdAsc(PROPERTY_ID)).thenReturn(List.of(
                stored(1, 1, 100, "100000.01", "key-1")));

        SaleResponse response = executor.execute(command("100000.01", "key-1", BROKER_ID, false));

        assertThat(response.status()).isEqualTo("SOLD");
        verify(payoutRepository, never()).save(any());
        verify(proceedsLedgerWriter, never()).postSaleProceeds(any(), any());
    }

    @Test
    void losingTheClaimRaceWithDifferentKeyIsAlreadySettled() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.empty());
        when(saleRepository.state(PROPERTY_ID)).thenReturn(Optional.of(
                new SaleState("SOLD", new BigDecimal("100000.01"), Instant.now())));
        when(payoutRepository.findByPropertyIdOrderByInvestorIdAsc(PROPERTY_ID)).thenReturn(List.of(
                stored(1, 1, 100, "100000.01", "key-1")));

        assertThatThrownBy(() -> executor.execute(command("100000.01", "key-other", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.ALREADY_SETTLED));
    }

    @Test
    void zeroCentShareIsRecordedButNeverCreditedToTheLedger() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 2)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.of(Instant.now()));
        when(ports.holdersOfProperty(PROPERTY_ID)).thenReturn(List.of(
                new HolderView(9L, PROPERTY_ID, 1),
                new HolderView(4L, PROPERTY_ID, 1)));

        SaleResponse response = executor.execute(command("0.01", "key-1", BROKER_ID, false));

        assertThat(response.payouts()).hasSize(2);
        assertThat(response.totalPaidOut()).isEqualByComparingTo("0.01");
        verify(ports, times(1)).creditInvestorFromEscrow(anyLong(), anyLong(), any(), any(), anyLong());
        verify(ports).creditInvestorFromEscrow(4L, PROPERTY_ID, new BigDecimal("0.01"), "payout:5:4", 101L);
    }

    @Test
    void holdingsThatDoNotMatchTotalUnitsAbortTheSettlement() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.of(Instant.now()));
        when(ports.holdersOfProperty(PROPERTY_ID)).thenReturn(List.of(
                new HolderView(1L, PROPERTY_ID, 40),
                new HolderView(2L, PROPERTY_ID, 40)));

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.INVALID_STATE));

        verify(proceedsLedgerWriter, never()).postSaleProceeds(any(), any());
        verify(payoutRepository, never()).save(any());
    }

    @Test
    void emptyHoldersAbortTheSettlement() {
        when(ports.property(PROPERTY_ID)).thenReturn(Optional.of(property("FUNDED", 100)));
        when(saleRepository.claimSale(any(), any())).thenReturn(Optional.of(Instant.now()));
        when(ports.holdersOfProperty(PROPERTY_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> executor.execute(command("100.00", "key-1", BROKER_ID, false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(ErrorAssertions.codeOf(e)).isEqualTo(ErrorCode.INVALID_STATE));
    }
}
