package edu.university.lostfound.reports;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReferenceDataRepository {

    private final JdbcTemplate jdbc;

    public ReferenceDataRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CategoryResponse> findCategories(boolean activeOnly) {
        String sql = """
                SELECT category_id, category_code, display_name, active
                FROM categories
                """ + (activeOnly ? "WHERE active = TRUE\n" : "") + "ORDER BY display_name, category_id";
        return jdbc.query(sql, (resultSet, rowNumber) -> new CategoryResponse(
                resultSet.getLong("category_id"),
                resultSet.getString("category_code"),
                resultSet.getString("display_name"),
                resultSet.getBoolean("active")));
    }

    public Optional<CategoryResponse> findCategory(long categoryId) {
        return jdbc.query(
                        """
                        SELECT category_id, category_code, display_name, active
                        FROM categories
                        WHERE category_id = ?
                        """,
                        (resultSet, rowNumber) -> new CategoryResponse(
                                resultSet.getLong("category_id"),
                                resultSet.getString("category_code"),
                                resultSet.getString("display_name"),
                                resultSet.getBoolean("active")),
                        categoryId)
                .stream()
                .findFirst();
    }

    public long createCategory(String code, String displayName, boolean active) {
        jdbc.update(
                "INSERT INTO categories (category_code, display_name, active) VALUES (?, ?, ?)",
                code,
                displayName,
                active);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public void updateCategory(long categoryId, String code, String displayName, boolean active) {
        jdbc.update(
                """
                UPDATE categories
                SET category_code = ?, display_name = ?, active = ?
                WHERE category_id = ?
                """,
                code,
                displayName,
                active,
                categoryId);
    }

    public void deactivateCategory(long categoryId) {
        jdbc.update("UPDATE categories SET active = FALSE WHERE category_id = ?", categoryId);
    }

    public List<CampusLocationResponse> findLocations(boolean activeOnly) {
        String sql = """
                SELECT location_id, location_code, display_name, building_name,
                       verification_status, notes, active
                FROM campus_locations
                """ + (activeOnly ? "WHERE active = TRUE\n" : "") + "ORDER BY display_name, location_id";
        return jdbc.query(sql, (resultSet, rowNumber) -> new CampusLocationResponse(
                resultSet.getLong("location_id"),
                resultSet.getString("location_code"),
                resultSet.getString("display_name"),
                resultSet.getString("building_name"),
                resultSet.getString("verification_status"),
                resultSet.getString("notes"),
                resultSet.getBoolean("active")));
    }

    public Optional<CampusLocationResponse> findLocation(long locationId) {
        return jdbc.query(
                        """
                        SELECT location_id, location_code, display_name, building_name,
                               verification_status, notes, active
                        FROM campus_locations
                        WHERE location_id = ?
                        """,
                        (resultSet, rowNumber) -> new CampusLocationResponse(
                                resultSet.getLong("location_id"),
                                resultSet.getString("location_code"),
                                resultSet.getString("display_name"),
                                resultSet.getString("building_name"),
                                resultSet.getString("verification_status"),
                                resultSet.getString("notes"),
                                resultSet.getBoolean("active")),
                        locationId)
                .stream()
                .findFirst();
    }

    public long createLocation(
            String code,
            String displayName,
            String buildingName,
            String verificationStatus,
            String notes,
            boolean active) {
        jdbc.update(
                """
                INSERT INTO campus_locations
                    (location_code, display_name, building_name, verification_status, notes, active)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                code,
                displayName,
                buildingName,
                verificationStatus,
                notes,
                active);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public void updateLocation(
            long locationId,
            String code,
            String displayName,
            String buildingName,
            String verificationStatus,
            String notes,
            boolean active) {
        jdbc.update(
                """
                UPDATE campus_locations
                SET location_code = ?, display_name = ?, building_name = ?,
                    verification_status = ?, notes = ?, active = ?
                WHERE location_id = ?
                """,
                code,
                displayName,
                buildingName,
                verificationStatus,
                notes,
                active,
                locationId);
    }

    public void deactivateLocation(long locationId) {
        jdbc.update("UPDATE campus_locations SET active = FALSE WHERE location_id = ?", locationId);
    }

    public List<StorageLocationResponse> findStorageLocations(boolean activeOnly) {
        String sql = """
                SELECT storage_location_id, location_code, display_name, campus_location_id, active
                FROM storage_locations
                """ + (activeOnly ? "WHERE active = TRUE\n" : "") + "ORDER BY display_name, storage_location_id";
        return jdbc.query(sql, (resultSet, rowNumber) -> new StorageLocationResponse(
                resultSet.getLong("storage_location_id"),
                resultSet.getString("location_code"),
                resultSet.getString("display_name"),
                nullableLong(resultSet, "campus_location_id"),
                resultSet.getBoolean("active")));
    }

    public Optional<StorageLocationResponse> findStorageLocation(long storageLocationId) {
        return jdbc.query(
                        """
                        SELECT storage_location_id, location_code, display_name, campus_location_id, active
                        FROM storage_locations
                        WHERE storage_location_id = ?
                        """,
                        (resultSet, rowNumber) -> new StorageLocationResponse(
                                resultSet.getLong("storage_location_id"),
                                resultSet.getString("location_code"),
                                resultSet.getString("display_name"),
                                nullableLong(resultSet, "campus_location_id"),
                                resultSet.getBoolean("active")),
                        storageLocationId)
                .stream()
                .findFirst();
    }

    public List<StorageArrangementOption> findStorageArrangements(boolean activeOnly) {
        String sql = """
                SELECT arrangement_id, arrangement_code, display_name, instructions,
                       requires_custodian, reporter_may_be_custodian, requires_storage_location
                FROM storage_arrangements
                """ + (activeOnly ? "WHERE active = TRUE\n" : "") + "ORDER BY display_name, arrangement_id";
        return jdbc.query(sql, (resultSet, rowNumber) -> new StorageArrangementOption(
                resultSet.getLong("arrangement_id"),
                resultSet.getString("arrangement_code"),
                resultSet.getString("display_name"),
                resultSet.getString("instructions"),
                resultSet.getBoolean("requires_custodian"),
                resultSet.getBoolean("reporter_may_be_custodian"),
                resultSet.getBoolean("requires_storage_location")));
    }

    public boolean campusLocationIsActive(long campusLocationId) {
        Integer matches = jdbc.queryForObject(
                "SELECT COUNT(*) FROM campus_locations WHERE location_id = ? AND active = TRUE",
                Integer.class,
                campusLocationId);
        return matches != null && matches > 0;
    }

    public long createStorageLocation(
            String code,
            String displayName,
            Long campusLocationId,
            boolean active) {
        jdbc.update(
                """
                INSERT INTO storage_locations (location_code, display_name, campus_location_id, active)
                VALUES (?, ?, ?, ?)
                """,
                code,
                displayName,
                campusLocationId,
                active);
        return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    public void updateStorageLocation(
            long storageLocationId,
            String code,
            String displayName,
            Long campusLocationId,
            boolean active) {
        jdbc.update(
                """
                UPDATE storage_locations
                SET location_code = ?, display_name = ?, campus_location_id = ?, active = ?
                WHERE storage_location_id = ?
                """,
                code,
                displayName,
                campusLocationId,
                active,
                storageLocationId);
    }

    public void deactivateStorageLocation(long storageLocationId) {
        jdbc.update(
                "UPDATE storage_locations SET active = FALSE WHERE storage_location_id = ?",
                storageLocationId);
    }

    public void audit(long actorId, String actionCode, String resourceType, long resourceId, String summary) {
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, resource_id, event_summary)
                VALUES (?, ?, ?, ?, ?)
                """,
                actorId,
                actionCode,
                resourceType,
                resourceId,
                summary);
    }

    private Long nullableLong(java.sql.ResultSet resultSet, String column) throws java.sql.SQLException {
        long value = resultSet.getLong(column);
        return resultSet.wasNull() ? null : value;
    }
}
