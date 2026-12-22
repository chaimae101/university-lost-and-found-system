package edu.university.lostfound.auth;

import java.util.List;

import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAccountService {

    private final UserRepository users;
    private final JdbcTemplate jdbc;

    public AdminAccountService(UserRepository users, JdbcTemplate jdbc) {
        this.users = users;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public ReportPage<AdminAccountResponse> list(
            String query,
            String role,
            String status,
            String affiliation,
            int page,
            int size) {
        validatePage(page, size);
        String normalizedRole = normalize(role);
        String normalizedStatus = normalize(status);
        String normalizedAffiliation = normalize(affiliation);
        String normalizedQuery = query == null || query.isBlank() ? null : query.trim();
        long total = users.countAccounts(normalizedQuery, normalizedRole, normalizedStatus, normalizedAffiliation);
        List<AdminAccountResponse> content = users
                .searchAccounts(normalizedQuery, normalizedRole, normalizedStatus, normalizedAffiliation,
                        size, (long) page * size)
                .stream()
                .map(this::withRoles)
                .toList();
        return new ReportPage<>(
                content, page, size, total, total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public AdminAccountResponse get(long userId) {
        return withRoles(find(userId));
    }

    @Transactional
    public AdminAccountResponse setStaff(long targetId, long actorId, boolean staff) {
        UserRepository.AccountRow target = find(targetId);
        if (staff) {
            users.assignRole(targetId, "STAFF", actorId);
            users.bumpAuthVersion(targetId);
            audit(actorId, "STAFF_PRIVILEGE_GRANTED", targetId, "Staff privilege granted");
        } else {
            boolean removed = users.removeRole(targetId, "STAFF");
            if (removed) {
                users.bumpAuthVersion(targetId);
            }
            audit(actorId, "STAFF_PRIVILEGE_REVOKED", targetId, "Staff privilege revoked");
        }
        return withRoles(users.findAccount(targetId).orElseThrow(() -> notFound()));
    }

    @Transactional
    public AdminAccountResponse setStatus(long targetId, long actorId, AccountStatusRequest request) {
        UserRepository.AccountRow target = find(targetId);
        String status = normalize(request.status());
        if (targetId == actorId && "SUSPENDED".equals(status)) {
            throw new AuthApiException(HttpStatus.CONFLICT, "CANNOT_SUSPEND_SELF",
                    "You cannot suspend your own account.");
        }
        if ("SUSPENDED".equals(status)
                && users.findRoleCodes(targetId).contains("ADMIN")
                && users.countAdministrators() <= 1) {
            throw new AuthApiException(HttpStatus.CONFLICT, "LAST_ADMIN",
                    "At least one active administrator must remain.");
        }
        users.updateAccountStatus(targetId, status);
        // Invalidate existing sessions on both suspension and reactivation, so a
        // token issued before a suspension can never become usable again.
        users.bumpAuthVersion(targetId);
        audit(actorId, "SUSPENDED".equals(status) ? "ACCOUNT_SUSPENDED" : "ACCOUNT_REACTIVATED",
                targetId, request.reason().trim());
        return withRoles(users.findAccount(targetId).orElseThrow(() -> notFound()));
    }

    @Transactional
    public AdminAccountResponse verify(
            long targetId,
            long actorId,
            AffiliationVerificationRequest request) {
        find(targetId);
        String status = normalize(request.status());
        users.updateVerification(targetId, status, blankToNull(request.note()), actorId);
        audit(actorId, "AFFILIATION_" + status, targetId,
                "Affiliation verification changed to " + status);
        return withRoles(users.findAccount(targetId).orElseThrow(() -> notFound()));
    }

    private UserRepository.AccountRow find(long userId) {
        return users.findAccount(userId).orElseThrow(this::notFound);
    }

    private AdminAccountResponse withRoles(UserRepository.AccountRow row) {
        return new AdminAccountResponse(
                row.userId(), row.email(), row.displayName(), row.universityId(),
                row.affiliationType(), row.department(), row.affiliationStatus(),
                row.verificationNote(), row.verifiedBy(), row.verifiedAt(),
                row.accountStatus(), users.findRoleCodes(row.userId()), row.createdAt());
    }

    private void audit(long actorId, String action, long targetId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, 'USER', ?, ?)
                """,
                actorId, action, targetId, summary);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_PAGE",
                    "Page must be zero or greater and page size between 1 and 50.");
        }
    }

    private AuthApiException notFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account was not found.");
    }
}
