package com.ps12.fractional.sale.dto;

import java.math.BigDecimal;

public record ReconciliationResponse(
        Long propertyId,
        String status,
        BigDecimal totalInvested,
        BigDecimal salePrice,
        BigDecimal totalPaidOut,
        BigDecimal escrowBalance,
        long investorUnitsSum,
        int totalUnits,
        boolean balanced) {
}
