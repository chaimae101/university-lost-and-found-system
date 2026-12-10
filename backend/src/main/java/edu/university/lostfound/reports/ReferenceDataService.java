package edu.university.lostfound.reports;

import java.util.List;
import java.util.Locale;

import edu.university.lostfound.auth.AuthApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReferenceDataService {

    private final ReferenceDataRepository referenceData;

    public ReferenceDataService(ReferenceDataRepository referenceData) {
        this.referenceData = referenceData;
    }

    public List<CategoryResponse> categories(boolean activeOnly) {
        return referenceData.findCategories(activeOnly);
    }

    public CategoryResponse category(long id) {
        return referenceData.findCategory(id).orElseThrow(() -> notFound("Category"));
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        long id = referenceData.createCategory(
                normalizeCode(request.code()),
                request.displayName().trim(),
                request.active() == null || request.active());
        return category(id);
    }

    @Transactional
    public CategoryResponse updateCategory(long id, CategoryRequest request) {
        category(id);
        referenceData.updateCategory(
                id,
                normalizeCode(request.code()),
                request.displayName().trim(),
                request.active() == null || request.active());
        return category(id);
    }

    @Transactional
    public void deleteCategory(long id) {
        category(id);
        referenceData.deactivateCategory(id);
    }

    public List<CampusLocationResponse> locations(boolean activeOnly) {
        return referenceData.findLocations(activeOnly);
    }

    public CampusLocationResponse location(long id) {
        return referenceData.findLocation(id).orElseThrow(() -> notFound("Campus location"));
    }

    @Transactional
    public CampusLocationResponse createLocation(LocationRequest request) {
        long id = referenceData.createLocation(
                normalizeCode(request.code()),
                request.displayName().trim(),
                normalizeOptional(request.buildingName()),
                request.active() == null || request.active());
        return location(id);
    }

    @Transactional
    public CampusLocationResponse updateLocation(long id, LocationRequest request) {
        location(id);
        referenceData.updateLocation(
                id,
                normalizeCode(request.code()),
                request.displayName().trim(),
                normalizeOptional(request.buildingName()),
                request.active() == null || request.active());
        return location(id);
    }

    @Transactional
    public void deleteLocation(long id) {
        location(id);
        referenceData.deactivateLocation(id);
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private AuthApiException notFound(String resource) {
        return new AuthApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", resource + " was not found.");
    }
}
