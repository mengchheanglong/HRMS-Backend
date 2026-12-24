package com.kit.hrms.common.utils;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** Public IDs for other products. They are random, encode nothing and are never reused. */
@Component
public class ExternalIds {

    public String next(ExternalIdType type) {
        return type.prefix() + UUID.randomUUID().toString().replace("-", "");
    }
}
