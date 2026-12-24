package com.kit.hrms.common.audit;

public record FieldChange(String field, Object before, Object after) {

    /** For restricted, contract and pay fields: that they changed is recorded, their values are not. */
    public static FieldChange nameOnly(String field) {
        return new FieldChange(field, null, null);
    }
}
