package edu.university.lostfound.reports;

import java.util.List;

public record ReportPage<T>(
        List<T> content,
        int page,
        int size,
        long totalItems,
        int totalPages) {
}
