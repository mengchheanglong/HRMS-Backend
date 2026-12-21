package com.kit.hrms.security;

/** Every permission code. The role matrix is in docs/security.md, section 4, and is seeded by migration. */
public final class Permissions {

    public static final String USER_MANAGE = "user:manage";
    public static final String ROLE_ASSIGN = "role:assign";
    public static final String EMPLOYEE_LOOKUP = "employee:lookup";
    public static final String EMPLOYEE_READ_ALL = "employee:read:all";
    public static final String EMPLOYEE_READ_DEPARTMENT = "employee:read:department";
    public static final String EMPLOYEE_WRITE = "employee:write";
    public static final String EMPLOYEE_DOCUMENT_MANAGE = "employee-document:manage";
    public static final String ORGANIZATION_WRITE = "organization:write";
    public static final String CONTRACT_READ_ALL = "contract:read:all";
    public static final String CONTRACT_WRITE = "contract:write";
    public static final String CALENDAR_MANAGE = "calendar:manage";
    public static final String SCHEDULE_MANAGE = "schedule:manage";
    public static final String ATTENDANCE_READ_ALL = "attendance:read:all";
    public static final String ATTENDANCE_READ_DEPARTMENT = "attendance:read:department";
    public static final String ATTENDANCE_CORRECT = "attendance:correct";
    public static final String OVERTIME_DECIDE_ALL = "overtime:decide:all";
    public static final String OVERTIME_DECIDE_DEPARTMENT = "overtime:decide:department";
    public static final String LEAVE_TYPE_MANAGE = "leave-type:manage";
    public static final String LEAVE_BALANCE_ADJUST = "leave-balance:adjust";
    public static final String LEAVE_READ_ALL = "leave:read:all";
    public static final String LEAVE_READ_DEPARTMENT = "leave:read:department";
    public static final String LEAVE_DECIDE_ALL = "leave:decide:all";
    public static final String LEAVE_DECIDE_DEPARTMENT = "leave:decide:department";
    public static final String LEAVE_CANCEL_APPROVED = "leave:cancel-approved";
    public static final String COMPENSATION_MANAGE = "compensation:manage";
    public static final String PAYROLL_MANAGE = "payroll:manage";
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
    public static final String DOCUMENT_REQUEST_MANAGE = "document-request:manage";
    public static final String ANNOUNCEMENT_MANAGE = "announcement:manage";
    public static final String REPORT_WORKFORCE = "report:workforce";
    public static final String REPORT_OPERATIONS_ALL = "report:operations:all";
    public static final String REPORT_OPERATIONS_DEPARTMENT = "report:operations:department";
    public static final String REPORT_OPERATIONS_AGGREGATE = "report:operations:aggregate";
    public static final String REPORT_PAYROLL = "report:payroll";
    public static final String SETTING_SYSTEM = "setting:system";
    public static final String SETTING_HR = "setting:hr";
    public static final String SETTING_PAYROLL = "setting:payroll";
    public static final String AUDIT_READ = "audit:read";

    private Permissions() {
    }
}
