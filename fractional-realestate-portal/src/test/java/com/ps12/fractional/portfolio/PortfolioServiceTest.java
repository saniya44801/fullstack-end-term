package com.ps12.fractional.portfolio;

import com.ps12.fractional.payout.Payout;
import com.ps12.fractional.payout.PayoutRepository;
import com.ps12.fractional.portfolio.dto.PortfolioHolding;
import com.ps12.fractional.portfolio.dto.PortfolioResponse;
import com.ps12.fractional.sale.HolderView;
import com.ps12.fractional.sale.PortAdapters;
import com.ps12.fractional.sale.PropertyView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PortfolioServiceTest {

    private static final Long INVESTOR = 7L;

    private PortAdapters ports;
    private PayoutRepository payoutRepository;
    private PortfolioRepository portfolioRepository;
    private PortfolioService service;

    @BeforeEach
    void setUp() {
        ports = mock(PortAdapters.class);
        payoutRepository = mock(PayoutRepository.class);
        portfolioRepository = mock(PortfolioRepository.class);
        service = new PortfolioService(ports, payoutRepository, portfolioRepository);
        when(portfolioRepository.walletBalance(INVESTOR)).thenReturn(new BigDecimal("1000000.00"));
    }

    private PropertyView property(long id, String title, String status, int totalUnits, String unitPrice) {
        return new PropertyView(id, 1L, title, "Pune", status, totalUnits, totalUnits, new BigDecimal(unitPrice), null);
    }

    @Test
    void listedHoldingIsValuedAtCostAndSoldHoldingAtPayout() {
        when(ports.holdingsOfInvestor(INVESTOR)).thenReturn(List.of(
                new HolderView(INVESTOR, 3L, 34),
                new HolderView(INVESTOR, 2L, 5)));
        when(ports.property(3L)).thenReturn(Optional.of(property(3, "Harbour View", "SOLD", 100, "1000.00")));
        when(ports.property(2L)).thenReturn(Optional.of(property(2, "Garden Court", "LISTED", 10, "5000.00")));
        when(payoutRepository.findByInvestorIdOrderByPropertyIdAsc(INVESTOR)).thenReturn(List.of(
                Payout.builder().propertyId(3L).investorId(INVESTOR).units(34)
                        .ownershipPct(new BigDecimal("34.0000")).amount(new BigDecimal("34000.01"))
                        .idempotencyKey("k").build()));

        PortfolioResponse response = service.build(INVESTOR);

        assertThat(response.walletBalance()).isEqualByComparingTo("1000000.00");
        assertThat(response.holdings()).extracting(PortfolioHolding::propertyId).containsExactly(2L, 3L);

        PortfolioHolding listed = response.holdings().get(0);
        assertThat(listed.ownershipPct()).isEqualByComparingTo("50.0000");
        assertThat(listed.investedAmount()).isEqualByComparingTo("25000.00");
        assertThat(listed.currentValue()).isEqualByComparingTo("25000.00");
        assertThat(listed.payoutReceived()).isEqualByComparingTo("0.00");

        PortfolioHolding sold = response.holdings().get(1);
        assertThat(sold.ownershipPct()).isEqualByComparingTo("34.0000");
        assertThat(sold.investedAmount()).isEqualByComparingTo("34000.00");
        assertThat(sold.currentValue()).isEqualByComparingTo("34000.01");
        assertThat(sold.payoutReceived()).isEqualByComparingTo("34000.01");

        assertThat(response.totals().holdingsCount()).isEqualTo(2);
        assertThat(response.totals().totalUnits()).isEqualTo(39);
        assertThat(response.totals().totalInvested()).isEqualByComparingTo("59000.00");
        assertThat(response.totals().totalCurrentValue()).isEqualByComparingTo("59000.01");
        assertThat(response.totals().totalPayoutReceived()).isEqualByComparingTo("34000.01");
        assertThat(response.totals().profitLoss()).isEqualByComparingTo("0.01");
    }

    @Test
    void emptyPortfolioHasZeroTotals() {
        when(ports.holdingsOfInvestor(INVESTOR)).thenReturn(List.of());
        when(payoutRepository.findByInvestorIdOrderByPropertyIdAsc(INVESTOR)).thenReturn(List.of());

        PortfolioResponse response = service.build(INVESTOR);

        assertThat(response.holdings()).isEmpty();
        assertThat(response.totals().holdingsCount()).isZero();
        assertThat(response.totals().totalInvested()).isEqualByComparingTo("0.00");
        assertThat(response.totals().profitLoss()).isEqualByComparingTo("0.00");
    }

    @Test
    void holdingsWithZeroUnitsOrMissingPropertiesAreSkipped() {
        when(ports.holdingsOfInvestor(INVESTOR)).thenReturn(List.of(
                new HolderView(INVESTOR, 1L, 0),
                new HolderView(INVESTOR, 9L, 4)));
        when(ports.property(9L)).thenReturn(Optional.empty());
        when(payoutRepository.findByInvestorIdOrderByPropertyIdAsc(INVESTOR)).thenReturn(List.of());

        assertThat(service.build(INVESTOR).holdings()).isEmpty();
    }

    @Test
    void soldHoldingWithoutPayoutRowIsValuedAtZero() {
        when(ports.holdingsOfInvestor(INVESTOR)).thenReturn(List.of(new HolderView(INVESTOR, 3L, 10)));
        when(ports.property(3L)).thenReturn(Optional.of(property(3, "Harbour View", "SOLD", 100, "1000.00")));
        when(payoutRepository.findByInvestorIdOrderByPropertyIdAsc(INVESTOR)).thenReturn(List.of());

        PortfolioHolding holding = service.build(INVESTOR).holdings().get(0);

        assertThat(holding.currentValue()).isEqualByComparingTo("0.00");
    }
}
