package edu.university.lostfound.matches;

import java.math.BigDecimal;

public record MatchFactorResponse(
        String factorCode,
        String displayName,
        BigDecimal contributionPoints,
        String explanationCode,
        String explanation) {
}
