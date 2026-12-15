package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.util.Map;

public record MatchingSettingsResponse(
        BigDecimal minimumScore,
        BigDecimal strongScore,
        Map<String, BigDecimal> weights,
        String algorithmVersion) {
}
