package com.ps12.fractional.sale.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record SaleRequest(
        @NotNull
        @DecimalMin(value = "0.01")
        @DecimalMax(value = "9999999999999.99")
        BigDecimal salePrice) {
}
