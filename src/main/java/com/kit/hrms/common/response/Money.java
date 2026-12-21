package com.kit.hrms.common.response;

import com.kit.hrms.common.utils.CurrencyCode;
import java.math.BigDecimal;

/** The amount is written as a JSON string. See JacksonConfig. */
public record Money(BigDecimal amount, CurrencyCode currency) {
}
