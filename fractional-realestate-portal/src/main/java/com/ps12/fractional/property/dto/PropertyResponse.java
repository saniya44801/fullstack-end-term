package com.ps12.fractional.property.dto;

import com.ps12.fractional.property.Property;
import com.ps12.fractional.property.PropertyStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PropertyResponse(
        Long id,
        Long brokerId,
        String title,
        String description,
        String city,
        String propertyType,
        BigDecimal totalValue,
        int totalUnits,
        BigDecimal unitPrice,
        int unitsSold,
        int unitsAvailable,
        PropertyStatus status,
        String rejectionReason,
        BigDecimal salePrice,
        Instant soldAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static PropertyResponse from(Property property) {
        return new PropertyResponse(
                property.getId(), property.getBrokerId(), property.getTitle(), property.getDescription(),
                property.getCity(), property.getPropertyType(), property.getTotalValue(), property.getTotalUnits(),
                property.getUnitPrice(), property.getUnitsSold(),
                Math.max(0, property.getTotalUnits() - property.getUnitsSold()), property.getStatus(),
                property.getRejectionReason(), property.getSalePrice(), property.getSoldAt(),
                property.getCreatedAt(), property.getUpdatedAt()
        );
    }
}
