package edu.university.lostfound.reports;

import jakarta.validation.constraints.Size;

public record RecoveryRequest(@Size(max = 500) String reason) {
}
