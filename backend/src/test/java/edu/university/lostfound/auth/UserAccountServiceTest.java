package edu.university.lostfound.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class UserAccountServiceTest {

    private UserRepository users;
    private BCryptPasswordEncoder passwordEncoder;
    private UserAccountService service;

    @BeforeEach
    void setUp() {
        users = org.mockito.Mockito.mock(UserRepository.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        service = new UserAccountService(users, passwordEncoder);
    }

    @Test
    void registrationNormalizesEmailHashesPasswordAndAssignsOnlyUserRole() {
        String rawPassword = "Correct Horse Battery 59!";
        AuthUser storedUser = new AuthUser(
                17L,
                "student@example.test",
                "stored-hash",
                "Student",
                null,
                "STUDENT",
                null,
                "UNVERIFIED",
                null,
                null,
                null,
                "ACTIVE",
                0,
                List.of("USER"));
        when(users.findByEmail("student@example.test")).thenReturn(Optional.empty());
        when(users.create(anyString(), anyString(), anyString(), any(), any(), any())).thenReturn(17L);
        when(users.findById(17L)).thenReturn(Optional.of(storedUser));

        AuthUserResponse response = service.register(
                new RegisterRequest("  Student@Example.Test ", " Student ", rawPassword));

        assertEquals("student@example.test", response.email());
        assertEquals("Student", response.displayName());
        assertEquals(List.of("USER"), response.roles());

        ArgumentCaptor<String> passwordHash = ArgumentCaptor.forClass(String.class);
        verify(users).create(
                org.mockito.ArgumentMatchers.eq("student@example.test"),
                passwordHash.capture(),
                org.mockito.ArgumentMatchers.eq("Student"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.eq("STUDENT"),
                org.mockito.ArgumentMatchers.isNull());
        assertNotEquals(rawPassword, passwordHash.getValue());
        assertTrue(passwordEncoder.matches(rawPassword, passwordHash.getValue()));
        verify(users).assignRole(17L, "USER", null);
    }

    @Test
    void registrationRejectsPasswordsOverBcryptByteLimit() {
        AuthApiException error = assertThrows(
                AuthApiException.class,
                () -> service.register(new RegisterRequest(
                        "student@example.test",
                        "Student",
                        "é".repeat(40))));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        assertEquals("PASSWORD_TOO_LONG", error.code());
        verify(users, never()).create(anyString(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void duplicateEmailReturnsConflictWithoutCreatingAnotherAccount() {
        AuthUser existing = account("student@example.test", "existing-password", "ACTIVE");
        when(users.findByEmail("student@example.test")).thenReturn(Optional.of(existing));

        AuthApiException error = assertThrows(
                AuthApiException.class,
                () -> service.register(new RegisterRequest(
                        "student@example.test",
                        "Student",
                        "Correct Horse Battery 59!")));

        assertEquals(HttpStatus.CONFLICT, error.status());
        assertEquals("EMAIL_ALREADY_REGISTERED", error.code());
        verify(users, never()).create(anyString(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void invalidPasswordReturnsGenericAuthenticationFailure() {
        String correctPassword = "Correct Horse Battery 59!";
        String hash = passwordEncoder.encode(correctPassword);
        when(users.findByEmail("student@example.test"))
                .thenReturn(Optional.of(account("student@example.test", hash, "ACTIVE")));

        AuthApiException error = assertThrows(
                AuthApiException.class,
                () -> service.authenticate(new LoginRequest(
                        "student@example.test",
                        "Wrong Password 123!")));

        assertEquals(HttpStatus.UNAUTHORIZED, error.status());
        assertEquals("INVALID_CREDENTIALS", error.code());
        assertEquals("Email or password is incorrect.", error.getMessage());
    }

    @Test
    void unknownEmailUsesTheSameGenericAuthenticationFailure() {
        when(users.findByEmail("missing@example.test")).thenReturn(Optional.empty());

        AuthApiException error = assertThrows(
                AuthApiException.class,
                () -> service.authenticate(new LoginRequest(
                        "missing@example.test",
                        "Wrong Password 123!")));

        assertEquals(HttpStatus.UNAUTHORIZED, error.status());
        assertEquals("INVALID_CREDENTIALS", error.code());
        assertEquals("Email or password is incorrect.", error.getMessage());
    }

    @Test
    void suspendedAccountCannotAuthenticateEvenWithCorrectPassword() {
        String password = "Correct Horse Battery 59!";
        when(users.findByEmail("suspended@example.test"))
                .thenReturn(Optional.of(account(
                        "suspended@example.test",
                        passwordEncoder.encode(password),
                        "SUSPENDED")));

        AuthApiException error = assertThrows(
                AuthApiException.class,
                () -> service.authenticate(new LoginRequest("suspended@example.test", password)));

        assertEquals("INVALID_CREDENTIALS", error.code());
    }

    private AuthUser account(String email, String passwordHash, String status) {
        return new AuthUser(
                25L, email, passwordHash, "Student", null, "STUDENT", null,
                "UNVERIFIED", null, null, null, status, 0, List.of("USER"));
    }
}
