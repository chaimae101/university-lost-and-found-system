package edu.university.lostfound.matches;

import java.math.BigDecimal;

public record MatchWeights(
        BigDecimal category,
        BigDecimal name,
        BigDecimal description,
        BigDecimal date,
        BigDecimal location) {

    public BigDecimal total() {
        return category.add(name).add(description).add(date).add(location);
    }

    public BigDecimal forFactor(String factorCode) {
        return switch (factorCode) {
            case "CATEGORY" -> category;
            case "NAME" -> name;
            case "DESCRIPTION" -> description;
            case "DATE" -> date;
            case "LOCATION" -> location;
            default -> throw new IllegalArgumentException("Unknown matching factor: " + factorCode);
        };
    }
}
