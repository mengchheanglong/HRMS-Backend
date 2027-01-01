package com.kit.hrms.modules.leave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.kit.hrms.support.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AttendanceAndLeaveIT extends IntegrationTest {

    @Autowired
    private JsonMapper json;

    @Test
    @DisplayName("FR-HRMS-08 FR-HRMS-09 ATT-06 schedules, attendance check-in/out, gap deduction, corrections, and overtime")
    void attendanceAndOvertimeWorkflow() throws Exception {
        var hrAcc = accounts.create("HR_OFFICER");
        accounts.addRole(hrAcc.userId(), "HR_SETUP");
        var hr = accounts.as(hrAcc);

        var supAcc = accounts.create("SUPERVISOR");
        var sup = accounts.as(supAcc);
        var empAcc = accounts.create("EMPLOYEE");
        accounts.reportsTo(empAcc.employeeId(), supAcc.employeeId());
        var emp = accounts.as(empAcc);

        String tag = UUID.randomUUID().toString().substring(0, 6);

        // 1. Overnight interval refused (FR-HRMS-08-01)
        mvc.perform(post("/api/v1/work-patterns").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Overnight %s",
                                  "days": [{"dayOfWeek": 1, "intervals": [{"start": "22:00", "end": "06:00"}]}]
                                }
                                """.formatted(tag)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("INTERVALS_INVALID"));

        // 2. Standard Mon-Fri 08:00-12:00 & 13:00-17:00 = 2400 minutes
        MvcResult patRes = mvc.perform(post("/api/v1/work-patterns").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Standard 40h %s",
                                  "days": [
                                    {"dayOfWeek": 1, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 2, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 3, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 4, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 5, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]}
                                  ]
                                }
                                """.formatted(tag)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.weeklyMinutes").value(2400))
                .andReturn();
        String patternId = json.readTree(patRes.getResponse().getContentAsString()).get("data").get("id").asString();

        // Assign pattern to employee starting 2026-01-01
        mvc.perform(post("/api/v1/schedule-assignments").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": "%s", "workPatternId": "%s", "validFrom": "2026-01-01"}
                                """.formatted(empAcc.employeeId(), patternId)))
                .andExpect(status().isCreated());

        // 3. Holiday + employee exception wins for that employee only (FR-HRMS-08-04)
        LocalDate holidayDate = LocalDate.now(clock).plusDays(5);
        mvc.perform(post("/api/v1/calendar-entries").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"date": "%s", "name": "Demo Holiday %s"}
                                """.formatted(holidayDate, tag)))
                .andExpect(status().isCreated());

        mvc.perform(put("/api/v1/schedule-exceptions").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeId": "%s",
                                  "date": "%s",
                                  "intervals": [{"start": "09:00", "end": "12:00"}],
                                  "reason": "Special campus duty"
                                }
                                """.formatted(empAcc.employeeId(), holidayDate)))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/me/work-schedule").with(emp)
                        .param("from", holidayDate.toString())
                        .param("to", holidayDate.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].kind").value("WORKDAY"))
                .andExpect(jsonPath("$.data[0].source").value("EXCEPTION"));

        // 4. Check-in idempotency + check-out (FR-HRMS-09-01)
        mvc.perform(post("/api/v1/me/attendance/check-in").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canCheckIn").value(false))
                .andExpect(jsonPath("$.data.canCheckOut").value(true));
        mvc.perform(post("/api/v1/me/attendance/check-in").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canCheckOut").value(true));

        mvc.perform(post("/api/v1/me/attendance/check-out").with(emp))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.canCheckOut").value(false))
                .andExpect(jsonPath("$.data.day.status").value("COMPLETE"));

        // 5. Correction request for yesterday 08:05-17:02 -> supervisor approves -> 537 elapsed, 477 work (Rule 7)
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        MvcResult corrRes = mvc.perform(post("/api/v1/me/attendance/corrections").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workDate": "%s",
                                  "checkIn": "08:05",
                                  "checkOut": "17:02",
                                  "reason": "Forgot to punch in"
                                }
                                """.formatted(yesterday)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.state").value("PENDING"))
                .andReturn();
        String corrId = json.readTree(corrRes.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/attendance-corrections/" + corrId + "/approve").with(sup)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("APPROVED"));

        mvc.perform(get("/api/v1/attendance/" + empAcc.employeeId() + "/" + yesterday).with(sup))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETE"))
                .andExpect(jsonPath("$.data.elapsedMinutes").value(537))
                .andExpect(jsonPath("$.data.deductedMinutes").value(60))
                .andExpect(jsonPath("$.data.workMinutes").value(477));

        // 6. Overtime outside schedule (18:00-20:00), approve once OK, second approve -> 409 INVALID_STATE
        LocalDate otDate = LocalDate.now(clock);
        MvcResult otRes = mvc.perform(post("/api/v1/me/overtime-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "workDate": "%s",
                                  "startTime": "18:00",
                                  "endTime": "20:00",
                                  "reason": "Evening system maintenance"
                                }
                                """.formatted(otDate)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.hours").value(2.0))
                .andReturn();
        String otId = json.readTree(otRes.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/overtime-requests/" + otId + "/approve").with(sup))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        mvc.perform(post("/api/v1/overtime-requests/" + otId + "/approve").with(sup))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("INVALID_STATE"));
    }

    @Test
    @DisplayName("FR-HRMS-10 IR-HRMS-09 LV-07 leave ledger, quantity, approval, availability window UTC bounds, cancellation, and calendar")
    void leaveWorkflowAndAvailabilityBounds() throws Exception {
        var hrAcc = accounts.create("HR_OFFICER");
        accounts.addRole(hrAcc.userId(), "HR_SETUP");
        var hr = accounts.as(hrAcc);

        var supAcc = accounts.create("SUPERVISOR");
        var sup = accounts.as(supAcc);
        var empAcc = accounts.create("EMPLOYEE");
        accounts.reportsTo(empAcc.employeeId(), supAcc.employeeId());
        jdbc.sql("update employees set academic_scheduling = true where id = :id")
                .param("id", empAcc.employeeId()).update();
        var emp = accounts.as(empAcc);

        String tag = UUID.randomUUID().toString().substring(0, 6);

        // Create and assign Mon-Fri pattern
        MvcResult patRes = mvc.perform(post("/api/v1/work-patterns").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Leave Test Pattern %s",
                                  "days": [
                                    {"dayOfWeek": 1, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 2, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 3, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 4, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]},
                                    {"dayOfWeek": 5, "intervals": [{"start": "08:00", "end": "12:00"}, {"start": "13:00", "end": "17:00"}]}
                                  ]
                                }
                                """.formatted(tag)))
                .andExpect(status().isCreated())
                .andReturn();
        String patternId = json.readTree(patRes.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/schedule-assignments").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId": "%s", "workPatternId": "%s", "validFrom": "2026-01-01"}
                                """.formatted(empAcc.employeeId(), patternId)))
                .andExpect(status().isCreated());

        // Get DEMO-ANNUAL leave type id
        UUID annualTypeId = jdbc.sql("select id from leave_types where code = 'DEMO-ANNUAL'")
                .query(UUID.class).single();

        // Bulk openings for 2027 run twice -> idempotent!
        mvc.perform(post("/api/v1/leave-ledger/openings/bulk").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"leaveTypeId": "%s", "year": 2027, "quantity": "10.00", "reason": "Annual 2027 grant"}
                                """.formatted(annualTypeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.created").isNumber());

        mvc.perform(post("/api/v1/leave-ledger/openings/bulk").with(hr)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"leaveTypeId": "%s", "year": 2027, "quantity": "10.00", "reason": "Annual 2027 grant repeat"}
                                """.formatted(annualTypeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.created").value(0));

        // IR-HRMS-09: 4 to 5 January 2027 (Mon-Tue) -> quantity 2.00, window 2027-01-03T17:00:00Z to 2027-01-05T17:00:00Z
        MvcResult submitRes = mvc.perform(post("/api/v1/me/leave-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestKey": "%s",
                                  "leaveTypeId": "%s",
                                  "startDate": "2027-01-04",
                                  "endDate": "2027-01-05",
                                  "dayPart": "FULL",
                                  "approverNote": "Family trip"
                                }
                                """.formatted(UUID.randomUUID(), annualTypeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.quantity").value("2.00"))
                .andReturn();
        JsonNode reqNode = json.readTree(submitRes.getResponse().getContentAsString()).get("data");
        String leaveId = reqNode.get("id").asString();

        // Overlapping request on 2027-01-05 refused with 409 LEAVE_OVERLAP
        mvc.perform(post("/api/v1/me/leave-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestKey": "%s",
                                  "leaveTypeId": "%s",
                                  "startDate": "2027-01-05",
                                  "endDate": "2027-01-05",
                                  "dayPart": "FIRST_HALF"
                                }
                                """.formatted(UUID.randomUUID(), annualTypeId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LEAVE_OVERLAP"));

        // Weekend-only request (Sat 2027-01-09 to Sun 2027-01-10) refused with 422 NO_WORKING_DAYS
        mvc.perform(post("/api/v1/me/leave-requests").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requestKey": "%s",
                                  "leaveTypeId": "%s",
                                  "startDate": "2027-01-09",
                                  "endDate": "2027-01-10",
                                  "dayPart": "FULL"
                                }
                                """.formatted(UUID.randomUUID(), annualTypeId)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error.code").value("NO_WORKING_DAYS"));

        // Approve by supervisor
        mvc.perform(post("/api/v1/leave-requests/" + leaveId + "/approve").with(sup)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"version": %d, "expectedQuantity": "2.00"}
                                """.formatted(reqNode.get("version").asLong())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("APPROVED"));

        // Verify availability window UTC bounds (IR-HRMS-09)
        var win = jdbc.sql("select start_at, end_at, status, revision, shared from availability_windows where leave_request_id = :id")
                .param("id", UUID.fromString(leaveId))
                .query((rs, i) -> new Object[] {
                        rs.getTimestamp("start_at").toInstant(),
                        rs.getTimestamp("end_at").toInstant(),
                        rs.getString("status"),
                        rs.getLong("revision"),
                        rs.getBoolean("shared")
                }).single();
        assertThat((Instant) win[0]).isEqualTo(Instant.parse("2027-01-03T17:00:00Z"));
        assertThat((Instant) win[1]).isEqualTo(Instant.parse("2027-01-05T17:00:00Z"));
        assertThat((String) win[2]).isEqualTo("UNAVAILABLE");
        assertThat((Long) win[3]).isEqualTo(1L);
        assertThat((Boolean) win[4]).isTrue();

        // Balance is now 8.00
        mvc.perform(get("/api/v1/me/leave-balances").with(emp).param("year", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].availableDays").value("8.00"));

        // Leave calendar for supervisor shows the leave without type/reason
        MvcResult calRes = mvc.perform(get("/api/v1/leave-calendar").with(sup)
                        .param("from", "2027-01-01").param("to", "2027-01-31"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(calRes.getResponse().getContentAsString()).contains(leaveId);
        assertThat(calRes.getResponse().getContentAsString()).doesNotContain("Family trip");

        // Request cancellation + idempotent double accept -> 1 reversal, balance back to 10.00, window revision 2 CANCELLED
        MvcResult cancelReq = mvc.perform(post("/api/v1/me/leave-requests/" + leaveId + "/cancellation").with(emp)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason": "Plans changed"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String cancelId = json.readTree(cancelReq.getResponse().getContentAsString()).get("data").get("id").asString();

        mvc.perform(post("/api/v1/leave-cancellations/" + cancelId + "/accept").with(sup)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("ACCEPTED"));
        // Repeat accept by same actor -> idempotent!
        mvc.perform(post("/api/v1/leave-cancellations/" + cancelId + "/accept").with(sup)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("ACCEPTED"));

        long winRev = jdbc.sql("select revision from availability_windows where leave_request_id = :id")
                .param("id", UUID.fromString(leaveId)).query(Long.class).single();
        assertThat(winRev).isEqualTo(2L);
        String winStatus = jdbc.sql("select status from availability_windows where leave_request_id = :id")
                .param("id", UUID.fromString(leaveId)).query(String.class).single();
        assertThat(winStatus).isEqualTo("CANCELLED");

        // Balance restored to 10.00
        mvc.perform(get("/api/v1/me/leave-balances").with(emp).param("year", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].availableDays").value("10.00"));
    }
}
