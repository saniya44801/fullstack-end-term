package com.ps12.fractional.property.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PropertyDecisionRequest(
        @NotBlank @Size(max = 1000) String reason
) {
}
