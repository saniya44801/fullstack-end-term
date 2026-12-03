package com.ps12.fractional.portfolio.dto;

import java.math.BigDecimal;

public record PortfolioHolding(
        Long propertyId,
        String title,
        String city,
        String status,
        int units,
        BigDecimal ownershipPct,
        BigDecimal investedAmount,
        BigDecimal currentValue,
        BigDecimal payoutReceived) {
}
