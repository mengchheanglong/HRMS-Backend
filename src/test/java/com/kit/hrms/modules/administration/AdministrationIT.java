package com.kit.hrms.modules.administration;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AdministrationIT extends IntegrationTest {

    @Autowired
    private JsonMapper json;

    @Test
    @DisplayName("XR-HRMS-09 HR_SETUP sees and updates HR settings only; TECH_OPERATOR sees SYSTEM settings only")
    void settingsScopedByCategoryAndValidated() throws Exception {
        var hrSetup = accounts.create("HR_OFFICER");
        accounts.addRole(hrSetup.userId(), "HR_SETUP");
        var hr = accounts.as(hrSetup);

        var op = accounts.asRole("TECH_OPERATOR");

        // HR_SETUP sees only HR category settings
        MvcResult hrRes = mvc.perform(get("/api/v1/settings").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].category", everyItem(is("HR"))))
                .andReturn();

        // TECH_OPERATOR sees only SYSTEM category settings
        mvc.perform(get("/api/v1/settings").with(op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].category", everyItem(is("SYSTEM"))));

        // HR_SETUP cannot update a SYSTEM setting -> 403
        mvc.perform(put("/api/v1/settings/session.inactivity-minutes").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"value":"25","version":0}
                                """))
                .andExpect(status().isForbidden());

        // Find attendance.late-grace-minutes current value and version
        JsonNode hrSettings = json.readTree(hrRes.getResponse().getContentAsString()).get("data");
        long version = -1;
        String originalValue = "10";
        for (JsonNode s : hrSettings) {
            if ("attendance.late-grace-minutes".equals(s.get("key").asString())) {
                version = s.get("version").asLong();
                originalValue = s.get("value").asString();
            }
        }

        // Invalid value -> 422 SETTING_VALUE_INVALID
        mvc.perform(put("/api/v1/settings/attendance.late-grace-minutes").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"value":"not-a-number","version":%d}
                                """.formatted(version)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("SETTING_VALUE_INVALID"));

        // Valid update -> 200 and increments version
        mvc.perform(put("/api/v1/settings/attendance.late-grace-minutes").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"value":"5","version":%d}
                                """.formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.value").value("5"))
                .andExpect(jsonPath("$.data.version").value(version + 1));

        // Restore original value so other tests are unaffected
        mvc.perform(put("/api/v1/settings/attendance.late-grace-minutes").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"value":"%s","version":%d}
                                """.formatted(originalValue, version + 1)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("XR-HRMS-07 HR sees BUSINESS audit events only; TECH_OPERATOR sees TECHNICAL events only")
    void auditLogCategoryIsolation() throws Exception {
        var hr = accounts.asRole("HR_OFFICER");
        var op = accounts.asRole("TECH_OPERATOR");

        mvc.perform(get("/api/v1/audit-events").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].category", everyItem(is("BUSINESS"))));

        mvc.perform(get("/api/v1/audit-events").with(op))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[*].category", everyItem(is("TECHNICAL"))));
    }
}
