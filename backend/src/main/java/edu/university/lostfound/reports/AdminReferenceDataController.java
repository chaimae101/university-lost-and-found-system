package edu.university.lostfound.reports;

import java.net.URI;
import java.util.List;

import edu.university.lostfound.auth.AuthApiException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminReferenceDataController {

    private final ReferenceDataService referenceData;

    public AdminReferenceDataController(ReferenceDataService referenceData) {
        this.referenceData = referenceData;
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return referenceData.categories(false);
    }

    @GetMapping("/categories/{id}")
    public CategoryResponse category(@PathVariable long id) {
        return referenceData.category(id);
    }

    @PostMapping("/categories")
    public ResponseEntity<CategoryResponse> createCategory(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CategoryRequest request) {
        CategoryResponse created = referenceData.createCategory(request, userId(jwt));
        return ResponseEntity.created(URI.create("/api/v1/admin/categories/" + created.categoryId()))
                .body(created);
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody CategoryRequest request) {
        return referenceData.updateCategory(id, request, userId(jwt));
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {
        referenceData.deleteCategory(id, userId(jwt));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/locations")
    public List<CampusLocationResponse> locations() {
        return referenceData.locations(false);
    }

    @GetMapping("/locations/{id}")
    public CampusLocationResponse location(@PathVariable long id) {
        return referenceData.location(id);
    }

    @PostMapping("/locations")
    public ResponseEntity<CampusLocationResponse> createLocation(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody LocationRequest request) {
        CampusLocationResponse created = referenceData.createLocation(request, userId(jwt));
        return ResponseEntity.created(URI.create("/api/v1/admin/locations/" + created.locationId()))
                .body(created);
    }

    @PutMapping("/locations/{id}")
    public CampusLocationResponse updateLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody LocationRequest request) {
        return referenceData.updateLocation(id, request, userId(jwt));
    }

    @DeleteMapping("/locations/{id}")
    public ResponseEntity<Void> deleteLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {
        referenceData.deleteLocation(id, userId(jwt));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/storage-locations")
    public List<StorageLocationResponse> storageLocations() {
        return referenceData.storageLocations(false);
    }

    @GetMapping("/storage-locations/{id}")
    public StorageLocationResponse storageLocation(@PathVariable long id) {
        return referenceData.storageLocation(id);
    }

    @PostMapping("/storage-locations")
    public ResponseEntity<StorageLocationResponse> createStorageLocation(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StorageLocationRequest request) {
        StorageLocationResponse created = referenceData.createStorageLocation(request, userId(jwt));
        return ResponseEntity.created(URI.create("/api/v1/admin/storage-locations/" + created.storageLocationId()))
                .body(created);
    }

    @PutMapping("/storage-locations/{id}")
    public StorageLocationResponse updateStorageLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @Valid @RequestBody StorageLocationRequest request) {
        return referenceData.updateStorageLocation(id, request, userId(jwt));
    }

    @DeleteMapping("/storage-locations/{id}")
    public ResponseEntity<Void> deleteStorageLocation(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {
        referenceData.deleteStorageLocation(id, userId(jwt));
        return ResponseEntity.noContent().build();
    }

    private long userId(Jwt jwt) {
        try {
            return Long.parseLong(jwt.getSubject());
        } catch (RuntimeException exception) {
            throw new AuthApiException(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "Authentication is required.");
        }
    }
}
