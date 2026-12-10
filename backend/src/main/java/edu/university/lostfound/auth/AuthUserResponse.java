package edu.university.lostfound.auth;

import java.util.List;

public record AuthUserResponse(
        long userId,
        String email,
        String displayName,
        String affiliationStatus,
        List<String> roles) {

    static AuthUserResponse from(AuthUser user) {
        return new AuthUserResponse(
                user.userId(),
                user.email(),
                user.displayName(),
                user.affiliationStatus(),
                user.roles());
    }
}
