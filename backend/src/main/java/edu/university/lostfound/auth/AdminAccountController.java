package edu.university.lostfound.auth;

import edu.university.lostfound.reports.ReportPage;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AdminAccountController {

    private final AdminAccountService accounts;

    public AdminAccountController(AdminAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    public ReportPage<AdminAccountResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String affiliation,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return accounts.list(q, role, status, affiliation, page, size);
    }

    @GetMapping("/{userId}")
    public AdminAccountResponse get(@PathVariable long userId) {
        return accounts.get(userId);
    }

    @PatchMapping("/{userId}/staff")
    public AdminAccountResponse setStaff(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long userId,
            @Valid @RequestBody StaffRoleRequest request) {
        return accounts.setStaff(userId, userId(jwt), request.staff());
    }

    @PatchMapping("/{userId}/status")
    public AdminAccountResponse setStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long userId,
            @Valid @RequestBody AccountStatusRequest request) {
        return accounts.setStatus(userId, userId(jwt), request);
    }

    @PatchMapping("/{userId}/verification")
    public AdminAccountResponse verify(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long userId,
            @Valid @RequestBody AffiliationVerificationRequest request) {
        return accounts.verify(userId, userId(jwt), request);
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new AuthApiException(
                    org.springframework.http.HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN",
                    "Authentication is required.");
        }
    }
}
