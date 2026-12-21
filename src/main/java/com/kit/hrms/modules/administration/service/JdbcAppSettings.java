package com.kit.hrms.modules.administration.service;

import com.kit.hrms.modules.administration.api.AppSettings;
import java.math.BigDecimal;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class JdbcAppSettings implements AppSettings {

    private final JdbcClient jdbc;

    JdbcAppSettings(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public String getString(String key) {
        return jdbc.sql("select value from app_settings where key = :key").param("key", key).query(String.class)
                .optional().orElseThrow(() -> new IllegalArgumentException("Unknown setting: " + key));
    }

    @Override
    public int getInt(String key) {
        return Integer.parseInt(getString(key));
    }

    @Override
    public BigDecimal getDecimal(String key) {
        return new BigDecimal(getString(key));
    }
}
