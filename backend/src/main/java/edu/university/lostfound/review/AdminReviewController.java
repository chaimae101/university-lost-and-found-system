package edu.university.lostfound.review;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Combined context endpoints used by the administrative moderation, claim and
 * handover screens. Access is restricted to STAFF and ADMIN by SecurityConfiguration.
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminReviewController {

    private final AdminReviewService review;

    public AdminReviewController(AdminReviewService review) {
        this.review = review;
    }

    @GetMapping("/reports/{reportId}/review-context")
    public ReportReviewContextResponse reportContext(@PathVariable long reportId) {
        return review.reportContext(reportId);
    }

    @GetMapping("/claims/{claimId}/context")
    public ClaimReviewContextResponse claimContext(@PathVariable long claimId) {
        return review.claimContext(claimId);
    }
}
