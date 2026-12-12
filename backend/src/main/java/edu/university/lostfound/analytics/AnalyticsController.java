package edu.university.lostfound.analytics;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/analytics")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @GetMapping("/overview")
    public AnalyticsOverviewResponse overview() {
        return analytics.overview();
    }

    @GetMapping("/reports-by-category")
    public List<CategoryReportCountResponse> reportsByCategory() {
        return analytics.reportsByCategory();
    }

    @GetMapping("/reports-by-location")
    public List<LocationReportCountResponse> reportsByLocation() {
        return analytics.reportsByLocation();
    }

    @GetMapping("/reports-by-status")
    public List<ReportStatusCountResponse> reportsByStatus() {
        return analytics.reportsByStatus();
    }

    @GetMapping("/claims-by-status")
    public List<ClaimStatusCountResponse> claimsByStatus() {
        return analytics.claimsByStatus();
    }

    @GetMapping("/handovers-by-outcome")
    public List<HandoverOutcomeCountResponse> handoversByOutcome() {
        return analytics.handoversByOutcome();
    }

    @GetMapping("/activity")
    public List<AnalyticsActivityResponse> activity(
            @RequestParam(defaultValue = "30") int days) {
        return analytics.activity(days);
    }
}
