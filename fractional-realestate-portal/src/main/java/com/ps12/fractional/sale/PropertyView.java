package com.ps12.fractional.sale;

import java.math.BigDecimal;

public record PropertyView(
        Long id,
        Long brokerId,
        String title,
        String city,
        String status,
        int totalUnits,
        int unitsSold,
        BigDecimal unitPrice,
        BigDecimal salePrice) {
}
