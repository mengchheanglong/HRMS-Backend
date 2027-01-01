package com.kit.hrms.modules.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class DocumentContractNotificationIT extends IntegrationTest {

    private static final byte[] PDF_BYTES = "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n%%EOF\n".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private JsonMapper json;

    @Autowired
    private JdbcClient jdbc;

    @Test
    @DisplayName("FR-HRMS-05 documents: validation, restricted hiding, versioning, withdrawal, and self download")
    void documentLifecycleAndAccess() throws Exception {
        var hrBasic = accounts.as(accounts.create("HR_OFFICER"));
        var hrFullAcc = accounts.create("HR_OFFICER");
        accounts.addRole(hrFullAcc.userId(), "HR_RESTRICTED");
        var hrFull = accounts.as(hrFullAcc);

        var empAcc = accounts.create("EMPLOYEE");
        var emp = accounts.as(empAcc);
        var otherEmp = accounts.as(accounts.create("EMPLOYEE"));
        var supervisorAcc = accounts.create("SUPERVISOR");
        accounts.reportsTo(empAcc.employeeId(), supervisorAcc.employeeId());
        var supervisor = accounts.as(supervisorAcc);

        // 1. Fake PDF (EXE magic bytes) refused with 415
        MockMultipartFile dataPart = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE,
                """
                {"title":"Diploma","category":"QUALIFICATION","classification":"STANDARD","employeeVisible":true}
                """.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile fakePdf = new MockMultipartFile("file", "diploma.pdf", "application/pdf",
                new byte[] {'M', 'Z', 0x50, 0x00, 0x02});
        mvc.perform(multipart("/api/v1/employees/" + empAcc.employeeId() + "/documents")
                        .file(dataPart).file(fakePdf).with(hrBasic))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("FILE_TYPE_NOT_ALLOWED"));

        // 2. Empty file refused with 422 FILE_EMPTY
        MockMultipartFile emptyPdf = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        mvc.perform(multipart("/api/v1/employees/" + empAcc.employeeId() + "/documents")
                        .file(dataPart).file(emptyPdf).with(hrBasic))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("FILE_EMPTY"));

        // 3. Valid standard visible PDF with path traversal filename gets cleaned
        MockMultipartFile validPdf = new MockMultipartFile("file", "../../cert.pdf", "application/pdf", PDF_BYTES);
        MvcResult stdRes = mvc.perform(multipart("/api/v1/employees/" + empAcc.employeeId() + "/documents")
                        .file(dataPart).file(validPdf).with(hrBasic))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.current.fileName").value("cert.pdf"))
                .andReturn();
        String stdId = json.readTree(stdRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // 4. Restricted upload refused for basic HR, allowed for HR_RESTRICTED
        MockMultipartFile restrictedData = new MockMultipartFile("data", "", MediaType.APPLICATION_JSON_VALUE,
                """
                {"title":"Private Note","category":"EMPLOYMENT","classification":"RESTRICTED","employeeVisible":false}
                """.getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/employees/" + empAcc.employeeId() + "/documents")
                        .file(restrictedData).file(validPdf).with(hrBasic))
                .andExpect(status().isForbidden());

        MvcResult resRes = mvc.perform(multipart("/api/v1/employees/" + empAcc.employeeId() + "/documents")
                        .file(restrictedData).file(validPdf).with(hrFull))
                .andExpect(status().isCreated())
                .andReturn();
        String resId = json.readTree(resRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // 5. Basic HR sees only standard document + restrictedNotShown=true; direct GET on restricted -> 404
        mvc.perform(get("/api/v1/employees/" + empAcc.employeeId() + "/documents").with(hrBasic))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.restrictedNotShown").value(true))
                .andExpect(jsonPath("$.data.documents.length()").value(1));
        mvc.perform(get("/api/v1/documents/" + resId).with(hrBasic))
                .andExpect(status().isNotFound());

        // 6. Owner downloads visible document with nosniff & no-store; other employee & supervisor refused
        mvc.perform(get("/api/v1/me/documents").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/v1/me/documents/" + stdId + "/file").with(emp))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/v1/me/documents/" + stdId + "/file").with(otherEmp))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + stdId).with(supervisor))
                .andExpect(status().isForbidden());

        // 7. Add version 2 and withdraw -> employee gets 404, HR can open both versions
        MockMultipartFile v2 = new MockMultipartFile("file", "cert-v2.pdf", "application/pdf", PDF_BYTES);
        mvc.perform(multipart("/api/v1/documents/" + stdId + "/versions").file(v2).with(hrBasic))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.versions.length()").value(2));

        mvc.perform(post("/api/v1/documents/" + stdId + "/withdraw").with(hrBasic)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Replaced by official copy"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("WITHDRAWN"));

        mvc.perform(get("/api/v1/me/documents/" + stdId + "/file").with(emp))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/documents/" + stdId + "/versions/1/file").with(hrBasic))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/documents/" + stdId + "/versions/2/file").with(hrBasic))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("FR-HRMS-04 contracts & FR-HRMS-23 reminders and announcements")
    void contractAndNotificationWorkflow() throws Exception {
        var hrBasicAcc = accounts.create("HR_OFFICER");
        var hrBasic = accounts.as(hrBasicAcc);

        var hrContractOnlyAcc = accounts.create("HR_OFFICER");
        accounts.addRole(hrContractOnlyAcc.userId(), "HR_CONTRACT");
        var hrContractOnly = accounts.as(hrContractOnlyAcc);

        var hrFullAcc = accounts.create("HR_OFFICER");
        accounts.addRole(hrFullAcc.userId(), "HR_CONTRACT");
        accounts.addRole(hrFullAcc.userId(), "HR_RESTRICTED");
        var hrFull = accounts.as(hrFullAcc);

        // Create department, position, and active employee with appointment
        UUID deptId = accounts.createDepartment();
        UUID posId = UUID.randomUUID();
        jdbc.sql("insert into positions (id, code, title, status, created_at, updated_at, version) values (:id, :code, 'Lecturer', 'ACTIVE', now(), now(), 0)")
                .param("id", posId)
                .param("code", "POS-" + UUID.randomUUID().toString().substring(0, 6))
                .update();

        var empAcc = accounts.create("EMPLOYEE");
        jdbc.sql("update employees set department_id = :deptId, position_id = :posId where id = :id")
                .param("deptId", deptId).param("posId", posId).param("id", empAcc.employeeId()).update();
        UUID apptId = UUID.randomUUID();
        jdbc.sql("""
                insert into appointments (id, employee_id, department_id, position_id, appointment_type,
                    start_date, probation_end_date, state, created_at, updated_at, version)
                values (:id, :empId, :deptId, :posId, 'FULL_TIME', date '2026-01-05', :probEnd, 'CURRENT', now(), now(), 0)
                """)
                .param("id", apptId)
                .param("empId", empAcc.employeeId())
                .param("deptId", deptId)
                .param("posId", posId)
                .param("probEnd", LocalDate.now(clock).plusDays(15))
                .update();

        // 1. HR without contract:manage gets 403
        LocalDate today = LocalDate.now(clock);
        LocalDate endIn45 = today.plusDays(45);
        String createBody = """
                {
                  "employeeId": "%s",
                  "appointmentId": "%s",
                  "contractType": "Fixed-term 1 year",
                  "startDate": "%s",
                  "endDate": "%s"
                }
                """.formatted(empAcc.employeeId(), apptId, today.minusDays(30), endIn45);

        mvc.perform(post("/api/v1/contracts").with(hrBasic)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(status().isForbidden());

        // 2. Create, confirm, attach file with HR_CONTRACT + HR_RESTRICTED
        MvcResult created = mvc.perform(post("/api/v1/contracts").with(hrFull)
                        .contentType(MediaType.APPLICATION_JSON).content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.state").value("DRAFT"))
                .andReturn();
        String contractId = json.readTree(created.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/contracts/" + contractId + "/confirm").with(hrFull))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("CURRENT"))
                .andExpect(jsonPath("$.data.daysLeft").value(45))
                .andExpect(jsonPath("$.data.expired").value(false));

        MockMultipartFile pdf = new MockMultipartFile("file", "contract.pdf", "application/pdf", PDF_BYTES);
        mvc.perform(multipart("/api/v1/contracts/" + contractId + "/file").file(pdf).with(hrFull))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.filePresent").value(true))
                .andExpect(jsonPath("$.data.file.fileName").value("contract.pdf"));

        // 3. HR with contract:manage only sees filePresent=true, file=null, and file download is 403 + audited
        mvc.perform(get("/api/v1/contracts/" + contractId).with(hrContractOnly))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.filePresent").value(true))
                .andExpect(jsonPath("$.data.file").isEmpty());

        mvc.perform(get("/api/v1/contracts/" + contractId + "/file").with(hrContractOnly))
                .andExpect(status().isForbidden());

        long deniedAudits = jdbc.sql("select count(*) from audit_events where action = 'contract.file.open' and outcome = 'DENIED' and record_id = :id")
                .param("id", UUID.fromString(contractId))
                .query(Long.class).single();
        assertThat(deniedAudits).isGreaterThanOrEqualTo(1L);

        // 4. Reminders: HR basic sees probation reminder only; HR_CONTRACT sees both probation and contract expiry
        MvcResult basicReminders = mvc.perform(get("/api/v1/reminders").with(hrBasic))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(basicReminders.getResponse().getContentAsString()).doesNotContain("CONTRACT_EXPIRY");

        MvcResult fullReminders = mvc.perform(get("/api/v1/reminders").with(hrFull))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(fullReminders.getResponse().getContentAsString()).contains("CONTRACT_EXPIRY");

        // 5. Announcements (NOT-04): department-targeted announcement reaches only employees in that department
        var outsideEmpAcc = accounts.create("EMPLOYEE");
        MvcResult annRes = mvc.perform(post("/api/v1/announcements").with(hrBasic)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Department Briefing",
                                  "body": "Please attend the briefing on Friday.",
                                  "audience": "DEPARTMENTS",
                                  "departmentIds": ["%s"],
                                  "employeeIds": []
                                }
                                """.formatted(deptId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String annId = json.readTree(annRes.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/announcements/" + annId + "/publish").with(hrBasic))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.recipientCount").value(1));

        var emp = accounts.as(empAcc);
        var outsideEmp = accounts.as(outsideEmpAcc);

        mvc.perform(get("/api/v1/me/announcements").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Department Briefing"));

        mvc.perform(get("/api/v1/me/announcements").with(outsideEmp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // Employee received notification, unread count = 1, mark all read -> unread count = 0
        mvc.perform(get("/api/v1/me/notifications/unread-count").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(1));

        mvc.perform(post("/api/v1/me/notifications/read-all").with(emp))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/me/notifications/unread-count").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.count").value(0));

        // 6. Advance clock 50 days -> contract is expired in /contracts/expiring and employee is still ACTIVE
        clock.advance(Duration.ofDays(50));
        hrFull = accounts.as(hrFullAcc);
        MvcResult expiringRes = mvc.perform(get("/api/v1/contracts/expiring").with(hrFull))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode expiringList = json.readTree(expiringRes.getResponse().getContentAsString()).get("data");
        boolean foundExpired = false;
        for (JsonNode c : expiringList) {
            if (contractId.equals(c.get("id").asString())) {
                assertThat(c.get("expired").asBoolean()).isTrue();
                assertThat(c.get("daysLeft").asInt()).isEqualTo(-5);
                foundExpired = true;
            }
        }
        assertThat(foundExpired).isTrue();
        String empStatus = jdbc.sql("select status from employees where id = :id")
                .param("id", empAcc.employeeId()).query(String.class).single();
        assertThat(empStatus).isEqualTo("ACTIVE");
    }
}
