package edu.university.lostfound.safekeeping;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SafekeepingSettingsService {

    private final JdbcTemplate jdbc;

    public SafekeepingSettingsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public SafekeepingSettingsResponse get() {
        return new SafekeepingSettingsResponse(
                setting("safekeeping.valuable_guidance"),
                setting("safekeeping.contact_instructions"));
    }

    @Transactional
    public SafekeepingSettingsResponse update(long actorId, SafekeepingSettingsRequest request) {
        updateSetting("safekeeping.valuable_guidance", request.valuableGuidance().trim(), actorId);
        updateSetting("safekeeping.contact_instructions", request.contactInstructions().trim(), actorId);
        jdbc.update(
                """
                INSERT INTO audit_logs (actor_id, action_code, resource_type, event_summary)
                VALUES (?, 'SAFEKEEPING_SETTINGS_UPDATED', 'SAFEKEEPING', 'Valuable-item guidance updated')
                """,
                actorId);
        return get();
    }

    private String setting(String key) {
        return jdbc.queryForObject(
                "SELECT setting_value FROM system_settings WHERE setting_key = ?",
                String.class,
                key);
    }

    private void updateSetting(String key, String value, long actorId) {
        jdbc.update(
                """
                INSERT INTO system_settings (setting_key, setting_value, updated_by)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_by = VALUES(updated_by)
                """,
                key, value, actorId);
    }
}
