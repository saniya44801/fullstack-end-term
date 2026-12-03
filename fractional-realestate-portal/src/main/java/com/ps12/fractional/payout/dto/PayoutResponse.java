package com.ps12.fractional.payout.dto;

import com.ps12.fractional.payout.Payout;

import java.math.BigDecimal;
import java.time.Instant;

public record PayoutResponse(
        Long payoutId,
        Long propertyId,
        Long investorId,
        int units,
        BigDecimal ownershipPct,
        BigDecimal amount,
        Instant createdAt) {

    public static PayoutResponse from(Payout payout) {
        return new PayoutResponse(
                payout.getId(),
                payout.getPropertyId(),
                payout.getInvestorId(),
                payout.getUnits(),
                payout.getOwnershipPct(),
                payout.getAmount(),
                payout.getCreatedAt());
    }
}
