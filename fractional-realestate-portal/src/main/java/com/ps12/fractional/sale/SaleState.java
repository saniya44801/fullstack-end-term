package com.ps12.fractional.sale;

import java.math.BigDecimal;
import java.time.Instant;

public record SaleState(String status, BigDecimal salePrice, Instant soldAt) {
}
