package com.ps12.fractional.portfolio.dto;

import java.math.BigDecimal;
import java.util.List;

public record PortfolioResponse(
        BigDecimal walletBalance,
        List<PortfolioHolding> holdings,
        PortfolioTotals totals) {
}
