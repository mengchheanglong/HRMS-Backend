package com.kit.hrms.modules.selfservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SelfServiceIT extends IntegrationTest {

    private static final byte[] PDF_BYTES = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private JsonMapper json;

    @Test
    @DisplayName("FR-HRMS-12 FR-HRMS-13 FR-HRMS-14 profile, team scope, decisions inbox, and HR request lifecycle")
    void selfServiceFullWorkflow() throws Exception {
        var hr1Acc = accounts.create("HR_OFFICER");
        var hr1 = accounts.as(hr1Acc);
        var hr2Acc = accounts.create("HR_OFFICER");
        var hr2 = accounts.as(hr2Acc);

        var supAcc = accounts.create("SUPERVISOR");
        var sup = accounts.as(supAcc);
        var empAcc = accounts.create("EMPLOYEE");
        var otherEmpAcc = accounts.create("EMPLOYEE");
        accounts.reportsTo(empAcc.employeeId(), supAcc.employeeId());
        var emp = accounts.as(empAcc);

        // 1. /me exposes profile without internalNote or contract fields (FR-HRMS-12-01)
        MvcResult meRes = mvc.perform(get("/api/v1/me").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(empAcc.employeeId().toString()))
                .andReturn();
        assertThat(meRes.getResponse().getContentAsString()).doesNotContain("internalNote");

        // 2. /team shows only direct reports, never other employees in same unit (FR-HRMS-13-01)
        MvcResult teamRes = mvc.perform(get("/api/v1/team").with(sup))
                .andExpect(status().isOk())
                .andReturn();
        String teamBody = teamRes.getResponse().getContentAsString();
        assertThat(teamBody).contains(empAcc.employeeId().toString());
        assertThat(teamBody).doesNotContain(otherEmpAcc.employeeId().toString());

        // 3. Submit attendance correction -> shows up in supervisor /decisions
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        mvc.perform(post("/api/v1/me/attendance/corrections").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"workDate": "%s", "checkIn": "08:00", "checkOut": "17:00", "reason": "Missed punch"}
                                """.formatted(yesterday)))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/decisions").with(sup))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].type").value("ATTENDANCE_CORRECTION"));

        // 4. Submit HR request (idempotent by requestKey)
        UUID reqKey = UUID.randomUUID();
        String body = """
                {
                  "requestKey": "%s",
                  "category": "PROFILE_CORRECTION",
                  "subject": "Update phone number",
                  "details": "Please update my contact phone."
                }
                """.formatted(reqKey);
        MvcResult created1 = mvc.perform(post("/api/v1/me/hr-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.assignedTo").isEmpty())
                .andReturn();
        String reqId = json.readTree(created1.getResponse().getContentAsString()).get("data").get("id").asString();

        // Repeat with same key returns same ID
        mvc.perform(post("/api/v1/me/hr-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.id").value(reqId));

        // 5. HR1 takes it; HR2 without takeover reason gets 409 REQUEST_ALREADY_TAKEN; HR2 with reason takes over
        mvc.perform(post("/api/v1/hr-requests/" + reqId + "/take").with(hr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("IN_REVIEW"));

        mvc.perform(post("/api/v1/hr-requests/" + reqId + "/take").with(hr2))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("REQUEST_ALREADY_TAKEN"));

        mvc.perform(post("/api/v1/hr-requests/" + reqId + "/take").with(hr2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Covering while colleague is away"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedTo.id").value(hr2Acc.userId().toString()));

        // 6. HR1 (no longer assigned) cannot complete -> 409 NOT_ASSIGNED
        MockMultipartFile dataPart = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE,
                """
                {"responseText": "Synthetic demonstration, not an official letter. Noted."}
                """.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile pdfPart = new MockMultipartFile("file", "confirmation.pdf", "application/pdf", PDF_BYTES);

        mvc.perform(multipart("/api/v1/hr-requests/" + reqId + "/complete").file(dataPart).file(pdfPart).with(hr1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("NOT_ASSIGNED"));

        // HR2 completes with text + file; employee downloads response file (FR-HRMS-14-03)
        mvc.perform(multipart("/api/v1/hr-requests/" + reqId + "/complete").file(dataPart).file(pdfPart).with(hr2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("COMPLETED"))
                .andExpect(jsonPath("$.data.file.fileName").value("confirmation.pdf"));

        mvc.perform(get("/api/v1/me/hr-requests/" + reqId + "/file").with(emp))
                .andExpect(status().isOk());

        // Officer cannot take their own request (FR-HRMS-14-02)
        MvcResult hrSelfReq = mvc.perform(post("/api/v1/me/hr-requests").with(hr1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestKey": "%s", "category": "OTHER_HR", "subject": "My own", "details": "Test"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andReturn();
        String hrSelfId = json.readTree(hrSelfReq.getResponse().getContentAsString()).get("data").get("id").asString();
        mvc.perform(post("/api/v1/hr-requests/" + hrSelfId + "/take").with(hr1))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELF_ACTION_FORBIDDEN"));
    }
}
