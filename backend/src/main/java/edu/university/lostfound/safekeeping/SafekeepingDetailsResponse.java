package edu.university.lostfound.safekeeping;

import java.util.List;

public record SafekeepingDetailsResponse(
        long foundReportId,
        String reportTitle,
        String publicationStatus,
        String foundItemStatus,
        CustodyEventResponse currentCustody,
        List<CustodyEventResponse> custodyHistory,
        List<ItemStateHistoryResponse> availabilityHistory,
        boolean activeClaimExists) {
}
