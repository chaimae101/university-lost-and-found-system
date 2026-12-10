package edu.university.lostfound.reports;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReportReferenceController {

    private final JdbcTemplate jdbc;

    public ReportReferenceController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/categories")
    public List<CategoryOption> categories() {
        return jdbc.query(
                """
                SELECT category_id, category_code, display_name
                FROM categories
                WHERE active = TRUE
                ORDER BY display_name
                """,
                (resultSet, rowNumber) -> new CategoryOption(
                        resultSet.getLong("category_id"),
                        resultSet.getString("category_code"),
                        resultSet.getString("display_name")));
    }

    @GetMapping("/locations")
    public List<LocationOption> locations() {
        return jdbc.query(
                """
                SELECT location_id, location_code, display_name
                FROM campus_locations
                WHERE active = TRUE
                ORDER BY display_name
                """,
                (resultSet, rowNumber) -> new LocationOption(
                        resultSet.getLong("location_id"),
                        resultSet.getString("location_code"),
                        resultSet.getString("display_name")));
    }

    public record CategoryOption(long categoryId, String code, String displayName) {
    }

    public record LocationOption(long locationId, String code, String displayName) {
    }
}
