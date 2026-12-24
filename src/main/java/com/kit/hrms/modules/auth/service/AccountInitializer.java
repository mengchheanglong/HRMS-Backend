package com.kit.hrms.modules.auth.service;

import com.kit.hrms.common.utils.ExternalIdType;
import com.kit.hrms.common.utils.ExternalIds;
import com.kit.hrms.config.HrmsProperties;
import com.kit.hrms.modules.auth.entity.UserAccount;
import com.kit.hrms.modules.auth.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Gives the demo accounts a password, or creates the first administrator of an empty installation. */
@Component
class AccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AccountInitializer.class);

    private final UserAccountRepository users;
    private final JdbcClient jdbc;
    private final PasswordEncoder passwordEncoder;
    private final ExternalIds externalIds;
    private final HrmsProperties properties;
    private final boolean demo;

    AccountInitializer(UserAccountRepository users, JdbcClient jdbc, PasswordEncoder passwordEncoder,
            ExternalIds externalIds, HrmsProperties properties, Environment environment) {
        this.users = users;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.externalIds = externalIds;
        this.properties = properties;
        this.demo = environment.acceptsProfiles(Profiles.of("dev | staging"));
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (demo) {
            setDemoPassword();
        } else if (users.count() == 0) {
            createFirstAdministrator();
        }
    }

    /** The demo migration stores the text DEMO, which no password can match. */
    private void setDemoPassword() {
        String password = properties.demoPassword();
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Set DEMO_PASSWORD for the demo accounts");
        }
        PasswordPolicy.check(password, "", "");
        int updated = jdbc.sql("update users set password_hash = :hash where password_hash = 'DEMO'")
                .param("hash", passwordEncoder.encode(password)).update();
        if (updated > 0) {
            log.info("Set the demo password for {} accounts", updated);
        }
    }

    private void createFirstAdministrator() {
        HrmsProperties.BootstrapAdmin admin = properties.bootstrapAdmin();
        if (admin.username().isBlank() || admin.email().isBlank() || admin.password().isBlank()) {
            log.warn("No accounts exist. Set BOOTSTRAP_ADMIN_USERNAME, _EMAIL and _PASSWORD to create the first one");
            return;
        }
        PasswordPolicy.check(admin.password(), admin.username(), admin.email());
        UserAccount user = users.saveAndFlush(new UserAccount(externalIds.next(ExternalIdType.USER), admin.username(), admin.email(),
                passwordEncoder.encode(admin.password()), null));
        jdbc.sql("insert into user_roles (user_id, role_id) select :userId, id from roles where code = 'TECH_OPERATOR'")
                .param("userId", user.getId()).update();
        log.info("Created the first administrator. The password must be changed at first sign-in");
    }
}
