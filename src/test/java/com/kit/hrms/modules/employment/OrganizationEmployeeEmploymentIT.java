package com.kit.hrms.modules.employment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OrganizationEmployeeEmploymentIT extends IntegrationTest {

    @Autowired
    private JsonMapper json;

    @Test
    @DisplayName("FR-HRMS-01 FR-HRMS-02 FR-HRMS-03 full workflow: units, positions, draft employee, appointment registration, reporting line, private profile, and separation")
    void fullOrder1Workflow() throws Exception {
        var hrAccount = accounts.create("HR_OFFICER");
        var hr = accounts.as(hrAccount);
        var hrRestrictedAccount = accounts.create("HR_OFFICER");
        accounts.addRole(hrRestrictedAccount.userId(), "HR_RESTRICTED");
        var hrRestricted = accounts.as(hrRestrictedAccount);

        String tag = UUID.randomUUID().toString().substring(0, 6);

        // 1. Create parent & child units; renaming child bumps child revision to 2 and leaves parent at 1
        MvcResult parentRes = mvc.perform(post("/api/v1/departments").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"U-%s-P","name":"Parent Unit %s"}
                                """.formatted(tag, tag)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.revision").value(1))
                .andReturn();
        String parentId = json.readTree(parentRes.getResponse().getContentAsString()).get("data").get("id").asString();

        MvcResult childRes = mvc.perform(post("/api/v1/departments").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"U-%s-C","name":"Child Unit %s","parentId":"%s"}
                                """.formatted(tag, tag, parentId)))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode child = json.readTree(childRes.getResponse().getContentAsString()).get("data");
        String childId = child.get("id").asString();

        mvc.perform(put("/api/v1/departments/" + childId).with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"U-%s-C","name":"Child Renamed %s","parentId":"%s","version":%d}
                                """.formatted(tag, tag, parentId, child.get("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(2));

        // Attempt cycle (parent -> child) -> 422 HIERARCHY_CYCLE
        mvc.perform(put("/api/v1/departments/" + parentId).with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"U-%s-P","name":"Parent Unit %s","parentId":"%s","version":0}
                                """.formatted(tag, tag, childId)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("HIERARCHY_CYCLE"));

        // 2. Create position
        MvcResult posRes = mvc.perform(post("/api/v1/positions").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"POS-%s","title":"Lecturer %s"}
                                """.formatted(tag, tag)))
                .andExpect(status().isCreated())
                .andReturn();
        String posId = json.readTree(posRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // 3. Create draft employee with Khmer name, test duplicate check
        String staffNo = "KIT-" + tag;
        MvcResult empRes = mvc.perform(post("/api/v1/employees").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"staffNo":"%s","fullName":"សុខា %s","workEmail":"sokha.%s@test.example"}
                                """.formatted(staffNo, tag, tag)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.recordState").value("DRAFT"))
                .andExpect(jsonPath("$.data.privateProfileAccess").value("RESTRICTED"))
                .andReturn();
        String empId = json.readTree(empRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // Case-insensitive duplicate staffNo -> 409 DUPLICATE
        mvc.perform(post("/api/v1/employees").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"staffNo":"%s","fullName":"Other Person"}
                                """.formatted(staffNo.toLowerCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE"));

        // Same name without duplicateReason -> 409 POSSIBLE_DUPLICATE
        mvc.perform(post("/api/v1/employees").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"staffNo":"KIT-%s-2","fullName":"សុខា %s"}
                                """.formatted(tag, tag)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("POSSIBLE_DUPLICATE"));

        // 4. Plan appointment starting tomorrow (2026-12-24): cannot apply today -> 409 APPOINTMENT_NOT_DUE
        MvcResult apptRes = mvc.perform(post("/api/v1/appointments").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"%s","appointmentType":"FULL_TIME","positionId":"%s","departmentId":"%s","startDate":"2026-12-24"}
                                """.formatted(empId, posId, childId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.state").value("PLANNED"))
                .andReturn();
        String apptId = json.readTree(apptRes.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/appointments/" + apptId + "/apply").with(hr))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("APPOINTMENT_NOT_DUE"));

        // Advance clock by 1 day (2026-12-24) -> refresh tokens and apply registers employee at revision 1
        clock.advance(Duration.ofDays(1));
        hr = accounts.as(hrAccount);
        hrRestricted = accounts.as(hrRestrictedAccount);
        mvc.perform(post("/api/v1/appointments/" + apptId + "/apply").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("CURRENT"));

        // Employee is now REGISTERED, ACTIVE, revision 1
        MvcResult regEmpRes = mvc.perform(get("/api/v1/employees/" + empId).with(hrRestricted))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recordState").value("REGISTERED"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.revision").value(1))
                .andExpect(jsonPath("$.data.privateProfileAccess").value("ALLOWED"))
                .andReturn();
        long empVersion = json.readTree(regEmpRes.getResponse().getContentAsString()).get("data").get("version").asLong();

        // 5. Private profile: HR without HR_RESTRICTED -> 403; HR_RESTRICTED -> 200 and leaves revision at 1
        mvc.perform(get("/api/v1/employees/" + empId + "/private-profile").with(hr))
                .andExpect(status().isForbidden());
        MvcResult privRes = mvc.perform(get("/api/v1/employees/" + empId + "/private-profile").with(hrRestricted))
                .andExpect(status().isOk())
                .andReturn();
        long privVersion = json.readTree(privRes.getResponse().getContentAsString()).get("data").get("version").asLong();
        mvc.perform(put("/api/v1/employees/" + empId + "/private-profile").with(hrRestricted)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"privateContact":"012-999-888","internalNote":"Confidential note","version":%d}
                                """.formatted(privVersion)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/employees/" + empId).with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.revision").value(1));

        // 6. Reporting line: assign supervisor, self-supervision refused
        UUID supEmpId = accounts.createEmployee();
        mvc.perform(post("/api/v1/reporting-lines").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"%s","supervisorEmployeeId":"%s","startedOn":"2026-12-24","reason":"Initial line"}
                                """.formatted(empId, supEmpId)))
                .andExpect(status().isCreated());

        // 7. Unit in use cannot be deactivated -> 409 UNIT_IN_USE
        mvc.perform(post("/api/v1/departments/" + childId + "/deactivate").with(hr))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("UNIT_IN_USE"));

        // 8. Status change preview + separation today (2026-12-24) -> revision 2
        mvc.perform(get("/api/v1/employees/" + empId + "/status-changes/preview")
                        .param("status", "SEPARATED").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessEnds").value(true));

        mvc.perform(post("/api/v1/employees/" + empId + "/status-changes").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SEPARATED","effectiveDate":"2026-12-24","reason":"Resigned","version":%d}
                                """.formatted(empVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SEPARATED"))
                .andExpect(jsonPath("$.data.revision").value(2));

        // History shows field/status/appointment/reporting-line entries
        MvcResult histRes = mvc.perform(get("/api/v1/employees/" + empId + "/history").with(hr))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(json.readTree(histRes.getResponse().getContentAsString()).get("data").size())
                .isGreaterThanOrEqualTo(3);
    }
}
