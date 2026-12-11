package edu.university.lostfound.audit;

import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9_]+");
    private static final int MAXIMUM_ACTION_CODE_LENGTH = 64;
    private static final int MAXIMUM_RESOURCE_TYPE_LENGTH = 48;

    private final AuditLogRepository auditLogs;

    public AuditLogService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    @Transactional(readOnly = true)
    public ReportPage<AuditLogResponse> list(
            String actionCode,
            String resourceType,
            Long resourceId,
            Long actorId,
            LocalDate from,
            LocalDate to,
            int page,
            int size) {
        validatePage(page, size);
        String normalizedAction = normalizeCode(
                actionCode,
                MAXIMUM_ACTION_CODE_LENGTH,
                "INVALID_AUDIT_ACTION",
                "Audit action code is invalid.");
        String normalizedResource = normalizeCode(
                resourceType,
                MAXIMUM_RESOURCE_TYPE_LENGTH,
                "INVALID_AUDIT_RESOURCE_TYPE",
                "Audit resource type is invalid.");
        validatePositive(resourceId, "INVALID_AUDIT_RESOURCE_ID", "Audit resource identifier is invalid.");
        validatePositive(actorId, "INVALID_AUDIT_ACTOR_ID", "Audit actor identifier is invalid.");
        if (from != null && to != null && from.isAfter(to)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_AUDIT_DATE_RANGE",
                    "The audit start date must not be after the end date.");
        }

        long total = auditLogs.count(
                normalizedAction,
                normalizedResource,
                resourceId,
                actorId,
                from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay());
        return new ReportPage<>(
                auditLogs.list(
                        normalizedAction,
                        normalizedResource,
                        resourceId,
                        actorId,
                        from == null ? null : from.atStartOfDay(),
                        to == null ? null : to.plusDays(1).atStartOfDay(),
                        size,
                        (long) page * size),
                page,
                size,
                total,
                total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    private String normalizeCode(
            String value,
            int maximumLength,
            String code,
            String message) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > maximumLength || !CODE_PATTERN.matcher(normalized).matches()) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, code, message);
        }
        return normalized;
    }

    private void validatePositive(Long value, String code, String message) {
        if (value != null && value <= 0) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, code, message);
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }
}
