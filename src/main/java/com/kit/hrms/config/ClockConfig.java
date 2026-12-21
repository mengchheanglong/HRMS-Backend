package com.kit.hrms.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClockConfig {

    /** HR dates are calendar dates in this zone. */
    public static final ZoneId HR_ZONE = ZoneId.of("Asia/Phnom_Penh");

    @Bean
    Clock clock() {
        return Clock.system(HR_ZONE);
    }
}
