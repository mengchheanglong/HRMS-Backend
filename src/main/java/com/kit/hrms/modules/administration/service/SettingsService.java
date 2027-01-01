package com.kit.hrms.modules.administration.service;

import com.kit.hrms.common.audit.AuditCategory;
import com.kit.hrms.common.audit.AuditEntry;
import com.kit.hrms.common.audit.AuditOutcome;
import com.kit.hrms.common.audit.AuditRecorder;
import com.kit.hrms.common.audit.FieldChange;
import com.kit.hrms.common.exception.AppException;
import com.kit.hrms.common.exception.CommonErrorCode;
import com.kit.hrms.common.exception.ResourceNotFoundException;
import com.kit.hrms.modules.administration.dto.SettingResponse;
import com.kit.hrms.modules.administration.dto.UpdateSettingRequest;
import com.kit.hrms.modules.administration.entity.AdministrationErrorCode;
import com.kit.hrms.security.CurrentUser;
import com.kit.hrms.security.Permissions;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Policy settings management (XR-HRMS-09). */
@Service
public class SettingsService {

    private static final Pattern POLICY_ID = Pattern.compile("(POL-HRMS-\\d+)");

    private final JdbcClient jdbc;
    private final AuditRecorder audit;
    private final CurrentUser currentUser;
    private final Clock clock;

    public SettingsService(JdbcClient jdbc, AuditRecorder audit, CurrentUser currentUser, Clock clock) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<SettingResponse> list() {
        List<String> categories = permittedCategories();
        if (categories.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                select key, category, value_type, value, description, updated_at, version
                from app_settings
                where category in (:categories)
                order by category asc, key asc
                """)
                .param("categories", categories)
                .query((rs, i) -> toResponse(
                        rs.getString("key"),
                        rs.getString("category"),
                        rs.getString("value_type"),
                        rs.getString("value"),
                        rs.getString("description"),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("version")))
                .list();
    }

    @Transactional
    public SettingResponse update(String key, UpdateSettingRequest req) {
        SettingRow existing = jdbc.sql("""
                select id, key, category, value_type, value, description, updated_at, version
                from app_settings where key = :key
                """)
                .param("key", key)
                .query((rs, i) -> new SettingRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("key"),
                        rs.getString("category"),
                        rs.getString("value_type"),
                        rs.getString("value"),
                        rs.getString("description"),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                        rs.getLong("version")))
                .optional()
                .orElseThrow(ResourceNotFoundException::new);

        if (!permittedCategories().contains(existing.category())) {
            throw new AppException(CommonErrorCode.ACCESS_DENIED);
        }
        if (existing.version() != req.version()) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }

        String normalized = validateValue(existing.key(), existing.valueType(), req.value().trim());
        OffsetDateTime now = clock.instant().atOffset(ZoneOffset.UTC);
        int updated = jdbc.sql("""
                update app_settings
                set value = :value, updated_at = :now, updated_by = :actor, version = version + 1
                where key = :key and version = :version
                """)
                .param("value", normalized)
                .param("now", now)
                .param("actor", currentUser.userId())
                .param("key", key)
                .param("version", req.version())
                .update();
        if (updated == 0) {
            throw new AppException(CommonErrorCode.STALE_VERSION);
        }

        AuditCategory auditCategory = "SYSTEM".equals(existing.category())
                ? AuditCategory.TECHNICAL : AuditCategory.BUSINESS;
        audit.record(new AuditEntry(
                auditCategory,
                "administration.setting_updated",
                "APP_SETTING",
                existing.id(),
                null,
                null,
                AuditOutcome.SUCCESS,
                List.of(new FieldChange(key, existing.value(), normalized)),
                null));

        return toResponse(existing.key(), existing.category(), existing.valueType(), normalized,
                existing.description(), now.toInstant(), existing.version() + 1);
    }

    private List<String> permittedCategories() {
        List<String> categories = new ArrayList<>();
        if (currentUser.has(Permissions.SETTING_SYSTEM)) {
            categories.add("SYSTEM");
        }
        if (currentUser.has(Permissions.SETTING_HR)) {
            categories.add("HR");
        }
        if (currentUser.has(Permissions.SETTING_PAYROLL)) {
            categories.add("PAYROLL");
        }
        return categories;
    }

    private static String validateValue(String key, String valueType, String value) {
        switch (valueType) {
            case "INTEGER" -> {
                int n;
                try {
                    n = Integer.parseInt(value);
                } catch (NumberFormatException ex) {
                    throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID,
                            "Value must be an integer.");
                }
                if (n < 0 || (key.equals("report.small-group-minimum") && n < 1)
                        || (key.equals("report.export-max-rows") && (n < 1 || n > 50000))
                        || (key.equals("session.inactivity-minutes") && (n < 5 || n > 480))
                        || (key.equals("file.max-size-mb") && (n < 1 || n > 25))) {
                    throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID,
                            "Value is out of the allowed range for " + key + ".");
                }
                return Integer.toString(n);
            }
            case "DECIMAL" -> {
                try {
                    BigDecimal d = new BigDecimal(value);
                    if (d.signum() < 0) {
                        throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID);
                    }
                    return d.toPlainString();
                } catch (NumberFormatException ex) {
                    throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID);
                }
            }
            case "BOOLEAN" -> {
                if (!"true".equals(value) && !"false".equals(value)) {
                    throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID,
                            "Value must be true or false.");
                }
                return value;
            }
            default -> {
                if (value.isBlank() || value.length() > 500) {
                    throw new AppException(AdministrationErrorCode.SETTING_VALUE_INVALID);
                }
                return value;
            }
        }
    }

    private static SettingResponse toResponse(String key, String category, String valueType, String value,
            String description, java.time.Instant updatedAt, long version) {
        Matcher m = description == null ? null : POLICY_ID.matcher(description);
        String policyId = (m != null && m.find()) ? m.group(1) : null;
        return new SettingResponse(key, category, valueType, value, description, policyId, updatedAt, version);
    }

    private record SettingRow(UUID id, String key, String category, String valueType, String value,
            String description, java.time.Instant updatedAt, long version) {
    }
}
