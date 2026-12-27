package com.github.yakupovdev.aituawards.integration;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;

import java.util.Objects;
import java.util.UUID;

final class PostgresTestSchema {

    private final String name;

    PostgresTestSchema(String prefix) {
        name = prefix + "_it_" + UUID.randomUUID().toString().replace("-", "");
    }

    String name() {
        return name;
    }

    void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", this::scopedUrl);
        registry.add("spring.datasource.username", PostgresTestSchema::username);
        registry.add("spring.datasource.password", PostgresTestSchema::password);
        registry.add("spring.flyway.default-schema", this::name);
        registry.add("spring.jpa.properties.hibernate.default_schema", this::name);
    }

    void drop() {
        if (System.getenv("AITU_AWARDS_TEST_DB_URL") != null) {
            JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(databaseUrl(), username(), password()));
            db.execute("drop schema if exists " + name + " cascade");
        }
    }

    private String scopedUrl() {
        String url = databaseUrl();
        return url + (url.contains("?") ? "&" : "?") + "currentSchema=" + name;
    }

    private static String databaseUrl() {
        return Objects.requireNonNull(System.getenv("AITU_AWARDS_TEST_DB_URL"),
                "Set AITU_AWARDS_TEST_DB_URL to a dedicated PostgreSQL test database");
    }

    private static String username() {
        return Objects.requireNonNull(System.getenv("AITU_AWARDS_TEST_DB_USER"), "Set AITU_AWARDS_TEST_DB_USER");
    }

    private static String password() {
        return Objects.requireNonNullElse(System.getenv("AITU_AWARDS_TEST_DB_PASSWORD"), "");
    }
}
