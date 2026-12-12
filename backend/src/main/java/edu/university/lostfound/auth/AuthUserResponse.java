package edu.university.lostfound.auth;

import java.time.LocalDateTime;
import java.util.List;

public record AuthUserResponse(
        long userId,
        String email,
        String displayName,
        String universityId,
        String affiliationType,
        String department,
        String affiliationStatus,
        String verificationNote,
        Long verifiedBy,
        LocalDateTime verifiedAt,
        String accountStatus,
        List<String> roles) {

    static AuthUserResponse from(AuthUser user) {
        return new AuthUserResponse(
                user.userId(),
                user.email(),
                user.displayName(),
                user.universityId(),
                user.affiliationType(),
                user.department(),
                user.affiliationStatus(),
                user.verificationNote(),
                user.verifiedBy(),
                user.verifiedAt(),
                user.accountStatus(),
                user.roles());
    }
}
