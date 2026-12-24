package com.kit.hrms.security;

/** Every permission code. The role matrix is in docs/security.md, section 4, and is seeded by migration. */
public final class Permissions {

    public static final String USER_MANAGE = "user:manage";
    public static final String ROLE_ASSIGN = "role:assign";
    public static final String EMPLOYEE_LOOKUP = "employee:lookup";
    public static final String EMPLOYEE_READ_ALL = "employee:read:all";
    public static final String EMPLOYEE_WRITE = "employee:write";
    public static final String EMPLOYEE_RESTRICTED = "employee:restricted";
    public static final String ORGANIZATION_WRITE = "organization:write";
    public static final String EMPLOYMENT_WRITE = "employment:write";
    public static final String CONTRACT_MANAGE = "contract:manage";
    public static final String DOCUMENT_MANAGE = "document:manage";
    public static final String DOCUMENT_RESTRICTED = "document:restricted";
    public static final String SCHEDULE_MANAGE = "schedule:manage";
    public static final String CALENDAR_MANAGE = "calendar:manage";
    public static final String ATTENDANCE_READ_ALL = "attendance:read:all";
    public static final String ATTENDANCE_READ_TEAM = "attendance:read:team";
    public static final String ATTENDANCE_DECIDE_TEAM = "attendance:decide:team";
    public static final String ATTENDANCE_CORRECT = "attendance:correct";
    public static final String LEAVE_TYPE_MANAGE = "leave-type:manage";
    public static final String LEAVE_BALANCE_ADJUST = "leave-balance:adjust";
    public static final String LEAVE_READ_ALL = "leave:read:all";
    public static final String LEAVE_READ_TEAM = "leave:read:team";
    public static final String LEAVE_DECIDE_ALL = "leave:decide:all";
    public static final String LEAVE_DECIDE_TEAM = "leave:decide:team";
    public static final String LEAVE_CANCEL_APPROVED = "leave:cancel-approved";
    public static final String LEAVE_CONFIDENTIAL = "leave:confidential";
    public static final String TEAM_READ = "team:read";
    public static final String HR_REQUEST_MANAGE = "hr-request:manage";
    public static final String REMINDER_READ = "reminder:read";
    public static final String REPORT_HR = "report:hr";
    public static final String REPORT_AGGREGATE = "report:aggregate";
    public static final String INTEGRATION_READ = "integration:read";
    public static final String INTEGRATION_READ_LOG = "integration:read:log";
    public static final String SETTING_HR = "setting:hr";
    public static final String SETTING_SYSTEM = "setting:system";
    public static final String AUDIT_READ_BUSINESS = "audit:read:business";
    public static final String AUDIT_READ_TECHNICAL = "audit:read:technical";

    // Extras
    public static final String ANNOUNCEMENT_MANAGE = "announcement:manage";
    public static final String OVERTIME_DECIDE_ALL = "overtime:decide:all";
    public static final String OVERTIME_DECIDE_DEPARTMENT = "overtime:decide:department";
    public static final String RECRUITMENT_MANAGE = "recruitment:manage";
    public static final String LIFECYCLE_MANAGE = "lifecycle:manage";
    public static final String PERFORMANCE_MANAGE = "performance:manage";
    public static final String PERFORMANCE_REVIEW_DEPARTMENT = "performance:review:department";
    public static final String TRAINING_MANAGE = "training:manage";
    public static final String PROMOTION_REQUEST_ALL = "promotion:request:all";
    public static final String PROMOTION_REQUEST_DEPARTMENT = "promotion:request:department";
    public static final String PROMOTION_DECIDE = "promotion:decide";
    public static final String PROMOTION_SALARY_REVIEW = "promotion:salary-review";
    public static final String BENEFIT_MANAGE = "benefit:manage";
    public static final String BENEFIT_READ = "benefit:read";
    public static final String COMPENSATION_MANAGE = "compensation:manage";
    public static final String PAYROLL_MANAGE = "payroll:manage";
    public static final String REPORT_PAYROLL = "report:payroll";
    public static final String SETTING_PAYROLL = "setting:payroll";

    private Permissions() {
    }
}
