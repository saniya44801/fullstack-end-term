package com.ps12.fractional.sale;

import java.math.BigDecimal;

public record SettleCommand(
        Long propertyId,
        BigDecimal salePrice,
        String idempotencyKey,
        Long actorId,
        boolean admin) {
}
