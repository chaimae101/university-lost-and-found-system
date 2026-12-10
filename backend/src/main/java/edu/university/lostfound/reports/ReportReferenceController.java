package edu.university.lostfound.reports;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReportReferenceController {

    private final ReferenceDataService referenceData;

    public ReportReferenceController(ReferenceDataService referenceData) {
        this.referenceData = referenceData;
    }

    @GetMapping("/categories")
    public List<CategoryOption> categories() {
        return referenceData.categories(true).stream()
                .map(category -> new CategoryOption(
                        category.categoryId(),
                        category.code(),
                        category.displayName()))
                .toList();
    }

    @GetMapping("/locations")
    public List<LocationOption> locations() {
        return referenceData.locations(true).stream()
                .map(location -> new LocationOption(
                        location.locationId(),
                        location.code(),
                        location.displayName()))
                .toList();
    }

    @GetMapping("/storage-arrangements")
    public List<StorageArrangementOption> storageArrangements() {
        return referenceData.storageArrangements();
    }

    @GetMapping("/storage-locations")
    public List<StorageLocationOption> storageLocations() {
        return referenceData.storageLocations(true).stream()
                .map(location -> new StorageLocationOption(
                        location.storageLocationId(),
                        location.code(),
                        location.displayName(),
                        location.campusLocationId()))
                .toList();
    }

    public record CategoryOption(long categoryId, String code, String displayName) {
    }

    public record LocationOption(long locationId, String code, String displayName) {
    }

    public record StorageLocationOption(
            long storageLocationId,
            String code,
            String displayName,
            Long campusLocationId) {
    }
}
