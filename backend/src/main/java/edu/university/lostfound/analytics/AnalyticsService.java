package edu.university.lostfound.analytics;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import edu.university.lostfound.auth.AuthApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final int MINIMUM_ACTIVITY_DAYS = 7;
    private static final int MAXIMUM_ACTIVITY_DAYS = 90;

    private final AnalyticsRepository analytics;

    public AnalyticsService(AnalyticsRepository analytics) {
        this.analytics = analytics;
    }

    @Transactional(readOnly = true)
    public AnalyticsOverviewResponse overview() {
        return analytics.overview();
    }

    @Transactional(readOnly = true)
    public List<CategoryReportCountResponse> reportsByCategory() {
        return analytics.reportsByCategory();
    }

    @Transactional(readOnly = true)
    public List<LocationReportCountResponse> reportsByLocation() {
        return analytics.reportsByLocation();
    }

    @Transactional(readOnly = true)
    public List<ReportStatusCountResponse> reportsByStatus() {
        return analytics.reportsByStatus();
    }

    @Transactional(readOnly = true)
    public List<ClaimStatusCountResponse> claimsByStatus() {
        return analytics.claimsByStatus();
    }

    @Transactional(readOnly = true)
    public List<HandoverOutcomeCountResponse> handoversByOutcome() {
        return analytics.handoversByOutcome();
    }

    @Transactional(readOnly = true)
    public List<AnalyticsActivityResponse> activity(int days) {
        if (days < MINIMUM_ACTIVITY_DAYS || days > MAXIMUM_ACTIVITY_DAYS) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ACTIVITY_RANGE",
                    "Activity days must be between 7 and 90.");
        }
        LocalDate firstDate = LocalDate.now(ZoneOffset.UTC).minusDays(days - 1L);
        Map<LocalDate, AnalyticsRepository.ActivityRow> rowsByDate = analytics
                .activity(firstDate.atStartOfDay())
                .stream()
                .collect(Collectors.toMap(AnalyticsRepository.ActivityRow::date, Function.identity()));
        List<AnalyticsActivityResponse> result = new ArrayList<>(days);
        for (int index = 0; index < days; index++) {
            LocalDate date = firstDate.plusDays(index);
            AnalyticsRepository.ActivityRow row = rowsByDate.get(date);
            result.add(row == null
                    ? new AnalyticsActivityResponse(date, 0, 0, 0, 0)
                    : new AnalyticsActivityResponse(
                            date,
                            row.reportsCreated(),
                            row.claimsSubmitted(),
                            row.handoversCompleted(),
                            row.matchesCreated()));
        }
        return result;
    }
}
