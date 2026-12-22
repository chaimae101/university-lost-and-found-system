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
    public CategoryResponse createCategory(CategoryRequest request, long actorId) {
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        long id = referenceData.createCategory(code, displayName, request.active() == null || request.active());
        referenceData.audit(actorId, "CATEGORY_CREATED", "CATEGORY", id,
                "Category created: " + code + " (" + displayName + ")");
        return category(id);
    }

    @Transactional
    public CategoryResponse updateCategory(long id, CategoryRequest request, long actorId) {
        category(id);
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        referenceData.updateCategory(id, code, displayName, request.active() == null || request.active());
        referenceData.audit(actorId, "CATEGORY_UPDATED", "CATEGORY", id,
                "Category updated: " + code + " (" + displayName + ")");
        return category(id);
    }

    @Transactional
    public void deleteCategory(long id, long actorId) {
        CategoryResponse existing = category(id);
        referenceData.deactivateCategory(id);
        referenceData.audit(actorId, "CATEGORY_DEACTIVATED", "CATEGORY", id,
                "Category deactivated: " + existing.code() + " (" + existing.displayName() + ")");
    }

    public List<CampusLocationResponse> locations(boolean activeOnly) {
        return referenceData.findLocations(activeOnly);
    }

    public CampusLocationResponse location(long id) {
        return referenceData.findLocation(id).orElseThrow(() -> notFound("Campus location"));
    }

    public List<StorageLocationResponse> storageLocations(boolean activeOnly) {
        return referenceData.findStorageLocations(activeOnly);
    }

    public StorageLocationResponse storageLocation(long id) {
        return referenceData.findStorageLocation(id).orElseThrow(() -> notFound("Storage location"));
    }

    public List<StorageArrangementOption> storageArrangements() {
        return referenceData.findStorageArrangements(true);
    }

    @Transactional
    public StorageLocationResponse createStorageLocation(StorageLocationRequest request, long actorId) {
        validateCampusLocation(request.campusLocationId());
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        long id = referenceData.createStorageLocation(
                code,
                displayName,
                request.campusLocationId(),
                request.active() == null || request.active());
        referenceData.audit(actorId, "STORAGE_LOCATION_CREATED", "STORAGE_LOCATION", id,
                "Storage location created: " + code + " (" + displayName + ")");
        return storageLocation(id);
    }

    @Transactional
    public StorageLocationResponse updateStorageLocation(long id, StorageLocationRequest request, long actorId) {
        storageLocation(id);
        validateCampusLocation(request.campusLocationId());
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        referenceData.updateStorageLocation(
                id,
                code,
                displayName,
                request.campusLocationId(),
                request.active() == null || request.active());
        referenceData.audit(actorId, "STORAGE_LOCATION_UPDATED", "STORAGE_LOCATION", id,
                "Storage location updated: " + code + " (" + displayName + ")");
        return storageLocation(id);
    }

    @Transactional
    public void deleteStorageLocation(long id, long actorId) {
        StorageLocationResponse existing = storageLocation(id);
        referenceData.deactivateStorageLocation(id);
        referenceData.audit(actorId, "STORAGE_LOCATION_DEACTIVATED", "STORAGE_LOCATION", id,
                "Storage location deactivated: " + existing.code() + " (" + existing.displayName() + ")");
    }

    @Transactional
    public CampusLocationResponse createLocation(LocationRequest request, long actorId) {
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        long id = referenceData.createLocation(
                code,
                displayName,
                normalizeOptional(request.buildingName()),
                normalizeVerification(request.verificationStatus()),
                normalizeOptional(request.notes()),
                request.active() == null || request.active());
        referenceData.audit(actorId, "CAMPUS_LOCATION_CREATED", "CAMPUS_LOCATION", id,
                "Campus location created: " + code + " (" + displayName + ")");
        return location(id);
    }

    @Transactional
    public CampusLocationResponse updateLocation(long id, LocationRequest request, long actorId) {
        location(id);
        String code = normalizeCode(request.code());
        String displayName = request.displayName().trim();
        referenceData.updateLocation(
                id,
                code,
                displayName,
                normalizeOptional(request.buildingName()),
                normalizeVerification(request.verificationStatus()),
                normalizeOptional(request.notes()),
                request.active() == null || request.active());
        referenceData.audit(actorId, "CAMPUS_LOCATION_UPDATED", "CAMPUS_LOCATION", id,
                "Campus location updated: " + code + " (" + displayName + ")");
        return location(id);
    }

    @Transactional
    public void deleteLocation(long id, long actorId) {
        CampusLocationResponse existing = location(id);
        referenceData.deactivateLocation(id);
        referenceData.audit(actorId, "CAMPUS_LOCATION_DEACTIVATED", "CAMPUS_LOCATION", id,
                "Campus location deactivated: " + existing.code() + " (" + existing.displayName() + ")");
    }

    private String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeVerification(String value) {
        return value == null || value.isBlank() ? "UNVERIFIED" : value.trim().toUpperCase(Locale.ROOT);
    }

    private void validateCampusLocation(Long campusLocationId) {
        if (campusLocationId != null && !referenceData.campusLocationIsActive(campusLocationId)) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CAMPUS_LOCATION",
                    "Select an active campus location.");
        }
    }

    private AuthApiException notFound(String resource) {
        return new AuthApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", resource + " was not found.");
    }
}
