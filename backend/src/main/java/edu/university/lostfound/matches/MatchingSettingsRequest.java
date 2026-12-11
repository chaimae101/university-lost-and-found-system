package edu.university.lostfound.matches;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record MatchingSettingsRequest(
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal minimumScore,
        @NotNull @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal strongScore) {
}
