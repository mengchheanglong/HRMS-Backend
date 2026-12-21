package com.kit.hrms.modules.administration.api;

import java.math.BigDecimal;

public interface AppSettings {

    String getString(String key);

    int getInt(String key);

    BigDecimal getDecimal(String key);
}
