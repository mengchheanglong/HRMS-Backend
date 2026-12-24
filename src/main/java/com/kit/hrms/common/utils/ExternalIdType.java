package com.kit.hrms.common.utils;

public enum ExternalIdType {
    EMPLOYEE("emp_"),
    DEPARTMENT("org_"),
    AVAILABILITY("avl_"),
    LEAVE_REQUEST("lve_"),
    HR_REQUEST("hrr_"),
    USER("usr_");

    private final String prefix;

    ExternalIdType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }
}
