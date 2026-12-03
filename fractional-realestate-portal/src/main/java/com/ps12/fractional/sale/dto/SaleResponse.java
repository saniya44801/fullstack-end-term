package com.ps12.fractional.sale.dto;

import com.ps12.fractional.payout.dto.PayoutResponse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long propertyId,
        String status,
        BigDecimal salePrice,
        BigDecimal totalPaidOut,
        Instant soldAt,
        List<PayoutResponse> payouts) {
}
