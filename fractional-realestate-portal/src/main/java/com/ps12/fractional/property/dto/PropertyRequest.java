package com.ps12.fractional.property.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PropertyRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 4000) String description,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 50) String propertyType,
        @NotNull @DecimalMin(value = "0.01") BigDecimal totalValue,
        @Positive int totalUnits,
        @NotNull @DecimalMin(value = "0.01") BigDecimal unitPrice
) {
}
