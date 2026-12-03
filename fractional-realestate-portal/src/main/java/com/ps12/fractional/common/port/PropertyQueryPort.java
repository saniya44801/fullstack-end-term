package com.ps12.fractional.common.port;

import com.ps12.fractional.property.PropertyStatus;

import java.math.BigDecimal;

public interface PropertyQueryPort {

    PropertySummary findSummary(Long id);

    record PropertySummary(
            Long id,
            Long brokerId,
            String title,
            String city,
            PropertyStatus status,
            int totalUnits,
            int unitsSold,
            BigDecimal unitPrice,
            BigDecimal salePrice) {
    }
}
