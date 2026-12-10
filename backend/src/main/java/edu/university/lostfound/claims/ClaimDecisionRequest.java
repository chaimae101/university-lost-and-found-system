package edu.university.lostfound.claims;

import jakarta.validation.constraints.Size;

public record ClaimDecisionRequest(
        ClaimStatus status,
        @Size(max = 1000) String decisionReason) {
}
