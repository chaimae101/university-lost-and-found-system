package edu.university.lostfound.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;

@Service
public class UserAccountService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String timingDummyHash;

    public UserAccountService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.timingDummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthUserResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        validatePasswordByteLength(request.password());
        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_REGISTERED",
                    "An account with this email already exists.");
        }

        try {
            long userId = users.create(
                    normalizedEmail,
                    passwordEncoder.encode(request.password()),
                    request.displayName().trim());
            users.assignRole(userId, "USER", null);
            return users.findById(userId)
                    .map(AuthUserResponse::from)
                    .orElseThrow(() -> new IllegalStateException("New user could not be reloaded."));
        } catch (DuplicateKeyException duplicate) {
            // The unique database constraint also covers two simultaneous registrations.
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "EMAIL_ALREADY_REGISTERED",
                    "An account with this email already exists.");
        }
    }

    public AuthUser authenticate(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        AuthUser user = users.findByEmail(normalizedEmail).orElse(null);
        String hashToCheck = user == null ? timingDummyHash : user.passwordHash();
        boolean withinBcryptLimit = request.password().getBytes(StandardCharsets.UTF_8).length <= 72;
        boolean passwordMatches = passwordEncoder.matches(
                withinBcryptLimit ? request.password() : "",
                hashToCheck);

        if (user == null || !passwordMatches || !"ACTIVE".equals(user.accountStatus())) {
            throw invalidCredentials();
        }
        return user;
    }

    public AuthUser getActiveUser(long userId) {
        return users.findById(userId)
                .filter(user -> "ACTIVE".equals(user.accountStatus()))
                .orElseThrow(() -> new AuthApiException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_TOKEN",
                        "Authentication is required."));
    }

    @Transactional
    public AuthUserResponse updateProfile(long userId, UpdateProfileRequest request) {
        AuthUser current = getActiveUser(userId);
        String displayName = request.displayName().trim();
        if (!current.displayName().equals(displayName) && !users.updateDisplayName(userId, displayName)) {
            throw new AuthApiException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
        return AuthUserResponse.from(getActiveUser(userId));
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static void validatePasswordByteLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "PASSWORD_TOO_LONG",
                    "Password must not exceed 72 UTF-8 bytes.");
        }
    }

    private AuthApiException invalidCredentials() {
        return new AuthApiException(
                HttpStatus.UNAUTHORIZED,
                "INVALID_CREDENTIALS",
                "Email or password is incorrect.");
    }
}
