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
        String universityId = blankToNull(request.universityId());
        if (universityId != null && users.universityIdExists(universityId)) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "UNIVERSITY_ID_ALREADY_REGISTERED",
                    "That university ID is already linked to another account.");
        }

        try {
            long userId = users.create(
                    normalizedEmail,
                    passwordEncoder.encode(request.password()),
                    request.displayName().trim(),
                    universityId,
                    normalizeAffiliationType(request.affiliationType()),
                    blankToNull(request.department()));
            users.assignRole(userId, "USER", null);
            return users.findById(userId)
                    .map(AuthUserResponse::from)
                    .orElseThrow(() -> new IllegalStateException("New user could not be reloaded."));
        } catch (DuplicateKeyException duplicate) {
            // The unique database constraint also covers two simultaneous registrations.
            if (duplicate.getMessage() != null
                    && duplicate.getMessage().contains("uq_users_university_id")) {
                throw new AuthApiException(
                        HttpStatus.CONFLICT,
                        "UNIVERSITY_ID_ALREADY_REGISTERED",
                        "That university ID is already linked to another account.");
            }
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
        String universityId = blankToNull(request.universityId());
        String affiliationType = normalizeAffiliationType(request.affiliationType());
        String department = blankToNull(request.department());
        boolean identityChanged =
                !java.util.Objects.equals(current.universityId(), universityId)
                        || !java.util.Objects.equals(current.affiliationType(), affiliationType);
        try {
            if (!users.updateProfile(
                    userId,
                    displayName,
                    universityId,
                    affiliationType,
                    department,
                    identityChanged)) {
                throw new AuthApiException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_TOKEN",
                        "Authentication is required.");
            }
        } catch (DuplicateKeyException duplicate) {
            throw new AuthApiException(
                    HttpStatus.CONFLICT,
                    "UNIVERSITY_ID_ALREADY_REGISTERED",
                    "That university ID is already linked to another account.");
        }
        return AuthUserResponse.from(getActiveUser(userId));
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    static String normalizeAffiliationType(String affiliationType) {
        if (affiliationType == null || affiliationType.isBlank()) {
            return "STUDENT";
        }
        String normalized = affiliationType.trim().toUpperCase(Locale.ROOT);
        if (!java.util.Set.of("STUDENT", "TEACHER", "STAFF", "OTHER").contains(normalized)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AFFILIATION_TYPE",
                    "Affiliation type must be STUDENT, TEACHER, STAFF, or OTHER.");
        }
        return normalized;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
