package com.ps12.fractional.portfolio.dto;

import java.math.BigDecimal;

public record PortfolioTotals(
        int holdingsCount,
        long totalUnits,
        BigDecimal totalInvested,
        BigDecimal totalCurrentValue,
        BigDecimal totalPayoutReceived,
        BigDecimal profitLoss) {
}
