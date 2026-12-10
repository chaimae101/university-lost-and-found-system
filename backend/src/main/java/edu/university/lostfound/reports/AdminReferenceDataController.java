package edu.university.lostfound.reports;

import java.net.URI;
import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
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
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CategoryRequest request) {
        CategoryResponse created = referenceData.createCategory(request);
        return ResponseEntity.created(URI.create("/api/v1/admin/categories/" + created.categoryId()))
                .body(created);
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(
            @PathVariable long id,
            @Valid @RequestBody CategoryRequest request) {
        return referenceData.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable long id) {
        referenceData.deleteCategory(id);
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
    public ResponseEntity<CampusLocationResponse> createLocation(@Valid @RequestBody LocationRequest request) {
        CampusLocationResponse created = referenceData.createLocation(request);
        return ResponseEntity.created(URI.create("/api/v1/admin/locations/" + created.locationId()))
                .body(created);
    }

    @PutMapping("/locations/{id}")
    public CampusLocationResponse updateLocation(
            @PathVariable long id,
            @Valid @RequestBody LocationRequest request) {
        return referenceData.updateLocation(id, request);
    }

    @DeleteMapping("/locations/{id}")
    public ResponseEntity<Void> deleteLocation(@PathVariable long id) {
        referenceData.deleteLocation(id);
        return ResponseEntity.noContent().build();
    }
}
