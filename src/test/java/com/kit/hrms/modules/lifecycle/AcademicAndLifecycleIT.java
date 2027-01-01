package com.kit.hrms.modules.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.modules.lifecycle.service.LifecycleService;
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

class AcademicAndLifecycleIT extends IntegrationTest {

    private static final byte[] PDF_BYTES = "%PDF-1.7\n%%EOF\n".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private JsonMapper json;

    @Autowired
    private LifecycleService lifecycleService;

    @Test
    @DisplayName("ACAD-01 to ACAD-04 academic profile, rank history, degrees, subjects, certifications without bumping revision")
    void academicProfilesWorkflow() throws Exception {
        var hr = accounts.as(accounts.create("HR_OFFICER"));
        UUID deptId = accounts.createDepartment();
        var lecturerAcc = accounts.create("EMPLOYEE");
        jdbc.sql("update employees set department_id = :d where id = :id")
                .param("d", deptId).param("id", lecturerAcc.employeeId()).update();

        long revBefore = jdbc.sql("select revision from employees where id = :id")
                .param("id", lecturerAcc.employeeId()).query(Long.class).single();

        String tag = UUID.randomUUID().toString().substring(0, 6);

        // Create subject
        MvcResult subjRes = mvc.perform(post("/api/v1/subjects").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code": "CS-%s", "name": "Algorithms %s", "active": true}
                                """.formatted(tag, tag)))
                .andExpect(status().isCreated())
                .andReturn();
        String subjectId = json.readTree(subjRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // Add rank, degree, subject, and certification expiring in 30 days
        mvc.perform(post("/api/v1/employees/" + lecturerAcc.employeeId() + "/lecturer-ranks").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rank": "LECTURER", "employmentType": "FULL_TIME", "effectiveFrom": "2025-01-01"}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/employees/" + lecturerAcc.employeeId() + "/degrees").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"level": "MASTER", "title": "MSc Computer Science", "field": "CS", "institution": "KIT", "graduationYear": 2022, "highest": true}
                                """))
                .andExpect(status().isCreated());

        mvc.perform(put("/api/v1/employees/" + lecturerAcc.employeeId() + "/subjects").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subjectIds": ["%s"]}
                                """.formatted(subjectId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        LocalDate expiresIn30 = LocalDate.now(clock).plusDays(30);
        MockMultipartFile dataPart = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE,
                """
                {"name": "Teaching Certificate", "issuer": "MoEYS", "issuedOn": "2024-01-01", "expiresOn": "%s"}
                """.formatted(expiresIn30).getBytes(StandardCharsets.UTF_8));
        MockMultipartFile pdfPart = new MockMultipartFile("file", "cert.pdf", "application/pdf", PDF_BYTES);
        mvc.perform(multipart("/api/v1/employees/" + lecturerAcc.employeeId() + "/certifications")
                        .file(dataPart).file(pdfPart).with(hr))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.file.fileName").value("cert.pdf"));

        // Filter lecturers whose certification expires within 60 days (ACAD-04)
        mvc.perform(get("/api/v1/lecturer-qualifications").with(hr)
                        .param("departmentId", deptId.toString())
                        .param("certificationExpiresBefore", LocalDate.now(clock).plusDays(60).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].employee.id").value(lecturerAcc.employeeId().toString()));

        // Employee revision unchanged (Rule 3)
        long revAfter = jdbc.sql("select revision from employees where id = :id")
                .param("id", lecturerAcc.employeeId()).query(Long.class).single();
        assertThat(revAfter).isEqualTo(revBefore);
    }

    @Test
    @DisplayName("LIFE-01 to LIFE-05 onboarding checklist, equipment return gate on clearance, and departure deactivation")
    void lifecycleWorkflow() throws Exception {
        var hr = accounts.as(accounts.create("HR_OFFICER"));
        var empAcc = accounts.create("EMPLOYEE");
        var emp = accounts.as(empAcc);
        var otherEmp = accounts.as(accounts.create("EMPLOYEE"));

        // 1. Start onboarding using seeded default template (LIFE-02)
        LocalDate start = LocalDate.now(clock);
        MvcResult clRes = mvc.perform(post("/api/v1/checklists").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": "%s", "startDate": "%s"}
                                """.formatted(empAcc.employeeId(), start)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.tasks.length()").value(4))
                .andReturn();
        JsonNode cl = json.readTree(clRes.getResponse().getContentAsString()).get("data");
        String firstTaskId = cl.get("tasks").get(0).get("id").asString();

        // Non-assignee cannot complete task (LIFE-03)
        mvc.perform(post("/api/v1/checklist-tasks/" + firstTaskId + "/complete").with(otherEmp))
                .andExpect(status().isForbidden());

        // 2. Issue laptop to employee
        MvcResult eqRes = mvc.perform(post("/api/v1/equipment").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": "%s", "itemName": "Laptop", "serialNo": "KIT-LAP-01", "issuedOn": "%s"}
                                """.formatted(empAcc.employeeId(), start)))
                .andExpect(status().isCreated())
                .andReturn();
        String equipId = json.readTree(eqRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // 3. Record departure for today -> ends access immediately, account refused (LIFE-04)
        MvcResult depRes = mvc.perform(post("/api/v1/departures").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": "%s", "departureDate": "%s", "type": "RESIGNATION", "reason": "Moving abroad"}
                                """.formatted(empAcc.employeeId(), start)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.equipmentOutstanding").value(1))
                .andReturn();
        JsonNode dep = json.readTree(depRes.getResponse().getContentAsString()).get("data");
        String depId = dep.get("id").asString();

        // Employee account is deactivated -> /me refused with 401/403
        mvc.perform(get("/api/v1/me").with(emp))
                .andExpect(status().is4xxClientError());

        // Running due departures job again is idempotent (changes 0)
        assertThat(lifecycleService.processDueDepartures()).isEqualTo(0);

        // 4. Clearance blocked while tasks pending & laptop outstanding (LIFE-05)
        mvc.perform(post("/api/v1/departures/" + depId + "/clear").with(hr))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CLEARANCE_BLOCKED"));

        // Complete all offboarding checklist tasks
        for (JsonNode task : dep.get("checklist").get("tasks")) {
            mvc.perform(post("/api/v1/checklist-tasks/" + task.get("id").asString() + "/complete").with(hr))
                    .andExpect(status().isOk());
        }
        // Still blocked by unreturned laptop
        mvc.perform(post("/api/v1/departures/" + depId + "/clear").with(hr))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CLEARANCE_BLOCKED"));

        // Return laptop -> clearance succeeds!
        mvc.perform(post("/api/v1/equipment/" + equipId + "/return").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"returnedOn": "%s", "returnCondition": "Good"}
                                """.formatted(start)))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/departures/" + depId + "/clear").with(hr))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clearanceStatus").value("CLEARED"));
    }
}
