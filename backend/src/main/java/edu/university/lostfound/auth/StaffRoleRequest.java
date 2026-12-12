package edu.university.lostfound.auth;

import jakarta.validation.constraints.NotNull;

public record StaffRoleRequest(@NotNull Boolean staff) {
}
