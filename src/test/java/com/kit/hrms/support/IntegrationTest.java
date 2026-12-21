package com.kit.hrms.support;

import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Base for tests that need the whole application. All of them share one context and one set of containers. Tests are
 * not rolled back, so each one creates its own data and never counts rows it did not create.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({IntegrationTest.ClockOverride.class, TestAccounts.class, ProbeController.class})
public abstract class IntegrationTest {

    private static final String APP_USER = "hrms_app";
    private static final String APP_PASSWORD = "hrms_app_test";

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine")
            .withDatabaseName("hrms").withUsername("hrms_owner").withPassword("hrms_owner_test")
            .withEnv("APP_DB_USERNAME", APP_USER).withEnv("APP_DB_PASSWORD", APP_PASSWORD)
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of("docker/postgres/01-app-user.sh"), 0755),
                    "/docker-entrypoint-initdb.d/01-app-user.sh");

    private static final GenericContainer<?> STORAGE =
            new GenericContainer<>("pgsty/minio:RELEASE.2026-08-04T00-00-00Z")
                    .withEnv("MINIO_ROOT_USER", "hrms_test").withEnv("MINIO_ROOT_PASSWORD", "hrms_test_secret")
                    .withCommand("server", "/data").withExposedPorts(9000)
                    .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    static {
        org.testcontainers.lifecycle.Startables.deepStart(POSTGRES, STORAGE).join();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected TestAccounts accounts;

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("DB_URL", POSTGRES::getJdbcUrl);
        registry.add("DB_USERNAME", () -> APP_USER);
        registry.add("DB_PASSWORD", () -> APP_PASSWORD);
        registry.add("DB_MIGRATION_USERNAME", POSTGRES::getUsername);
        registry.add("DB_MIGRATION_PASSWORD", POSTGRES::getPassword);
        registry.add("STORAGE_ENDPOINT", () -> "http://" + STORAGE.getHost() + ":" + STORAGE.getMappedPort(9000));
        registry.add("STORAGE_ACCESS_KEY", () -> "hrms_test");
        registry.add("STORAGE_SECRET_KEY", () -> "hrms_test_secret");
    }

    @BeforeEach
    void resetClock() {
        clock.reset();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockOverride {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }
}
