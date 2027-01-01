package com.ipdeon;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.DockerClientFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MeasurementMigrationTest {
    private static final String URL = System.getenv("IPDEON_MIGRATION_TEST_DB_URL");

    static boolean available() {
        return URL != null || DockerClientFactory.instance().isDockerAvailable();
    }

    @Test
    @EnabledIf("available")
    void migratesLegacyRowsAndRetiresColumnsOnlyAfterVerification(@TempDir Path legacy) throws Exception {
        // A dedicated empty database keeps the V2 fixtures isolated from application tests.
        var source = URL == null
                ? new DriverManagerDataSource("jdbc:tc:mysql:8.4:///ipdeon_migration", "test", "test")
                : new DriverManagerDataSource(URL, System.getenv("IPDEON_TEST_DB_USERNAME"),
                        System.getenv("IPDEON_TEST_DB_PASSWORD"));
        try (var keepAlive = source.getConnection()) {
            var jdbc = new JdbcTemplate(source);
            assertThat(jdbc.queryForList("SHOW TABLES")).as("Use a fresh migration test database").isEmpty();
            Flyway.configure().dataSource(source).target("2").load().migrate();
            seed(jdbc);
            Flyway.configure().dataSource(source).target("3").load().migrate();
            assertThat(legacyColumns(jdbc)).isEqualTo(20);
            verifyRows(jdbc);
            verifyConstraints(jdbc, "clothing_measurements", "clothing_id");
            verifyConstraints(jdbc, "product_size_measurements", "product_size_id");
            // V3.1 배포 전에 V4까지 적용한 환경을 재현한다.
            for (String name : List.of("V1__create_ipdeon_tables.sql", "V2__create_pending_image_deletions.sql",
                    "V3__normalize_measurements.sql", "V4__drop_legacy_measurement_columns.sql")) {
                try (var sql = getClass().getResourceAsStream("/db/migration/" + name)) {
                    Files.copy(sql, legacy.resolve(name));
                }
            }
            Flyway.configure().locations("filesystem:" + legacy).dataSource(source).target("4").load().migrate();
            assertThat(jdbc.queryForList("SHOW TABLES LIKE 'image_operations'")).isEmpty();
            Flyway.configure().dataSource(source).target("4").outOfOrder(true).load().migrate();
            assertThat(jdbc.queryForList("SHOW TABLES LIKE 'image_operations'")).hasSize(1);
            Flyway.configure().dataSource(source).target("4").load().validate();
            assertThat(legacyColumns(jdbc)).isZero();
            verifyRows(jdbc);
        }
    }

    private int legacyColumns(JdbcTemplate jdbc) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema=DATABASE() AND table_name IN ('clothes','product_sizes')
                    AND RIGHT(column_name,3)='_cm'
                """, Integer.class);
    }

    private void seed(JdbcTemplate jdbc) {
        jdbc.update("INSERT INTO members VALUES (1,'GOOGLE','migration',NOW(),NOW())");
        jdbc.update("""
                INSERT INTO clothes(id,member_id,name,category,created_at,updated_at,deleted_at)
                VALUES (1,1,'top','TOP',NOW(),NOW(),NULL), (2,1,'bottom','BOTTOM',NOW(),NOW(),NULL),
                       (3,1,'empty','TOP',NOW(),NOW(),NULL), (4,1,'partial','TOP',NOW(),NOW(),NULL),
                       (5,1,'deleted','TOP',NOW(),NOW(),'2025-01-01')
                """);
        jdbc.update("""
                INSERT INTO saved_products(id,member_id,name,category,created_at,updated_at,deleted_at)
                VALUES (1,1,'top','TOP',NOW(),NOW(),'2025-01-01'),(2,1,'bottom','BOTTOM',NOW(),NOW(),NULL)
                """);
        jdbc.update("""
                INSERT INTO product_sizes(id,saved_product_id,size_label,created_at,updated_at)
                VALUES (1,1,'S',NOW(),NOW()),(2,2,'M',NOW(),NOW()),(3,2,'XL',NOW(),NOW()),(4,2,'L',NOW(),NOW())
                """);
        for (String table : List.of("clothes", "product_sizes")) {
            jdbc.update("UPDATE " + table + """
                     SET length_cm=70,hem_width_cm=50,shoulder_width_cm=45,chest_width_cm=54.5,
                         sleeve_length_cm=60,armhole_cm=22 WHERE id=1
                    """);
            jdbc.update("UPDATE " + table + """
                     SET length_cm=100,hem_width_cm=20,waist_width_cm=39,hip_width_cm=52,
                         thigh_width_cm=31,rise_cm=28 WHERE id=2
                    """);
        }
        jdbc.update("UPDATE clothes SET length_cm=0.1,hem_width_cm=300 WHERE id=4");
        jdbc.update("UPDATE clothes SET chest_width_cm=42 WHERE id=5");
        jdbc.update("UPDATE product_sizes SET waist_width_cm=41 WHERE id=4");
    }

    private void verifyRows(JdbcTemplate jdbc) {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM clothes", Integer.class)).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM product_sizes", Integer.class)).isEqualTo(4);
        for (String table : List.of("clothes", "saved_products")) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + table +
                    " WHERE deleted_at='2025-01-01'", Integer.class)).isOne();
        }
        for (String parent : List.of("clothing", "product_size")) {
            var rows = jdbc.queryForList("SELECT CONCAT(" + parent + "_id,':',part,':',method,':',value_cm) FROM "
                    + parent + "_measurements WHERE measurement_condition='DEFAULT' AND min_cm IS NULL AND max_cm IS NULL",
                    String.class);
            assertThat(rows).contains("1:LENGTH:LENGTH:70.0", "1:HEM:FLAT:50.0", "1:SHOULDER:WIDTH:45.0",
                    "1:CHEST:FLAT:54.5", "1:SLEEVE:LENGTH:60.0", "1:ARMHOLE:LENGTH:22.0",
                    "2:LENGTH:LENGTH:100.0", "2:HEM:FLAT:20.0", "2:WAIST:FLAT:39.0",
                    "2:HIP:FLAT:52.0", "2:THIGH:FLAT:31.0", "2:RISE:LENGTH:28.0");
            if (parent.equals("clothing")) {
                assertThat(rows).hasSize(15).contains("4:LENGTH:LENGTH:0.1", "4:HEM:FLAT:300.0", "5:CHEST:FLAT:42.0");
            } else {
                assertThat(rows).hasSize(13).contains("4:WAIST:FLAT:41.0");
            }
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM " + parent + "_measurements", Integer.class))
                    .isEqualTo(rows.size());
        }
    }

    private void verifyConstraints(JdbcTemplate jdbc, String table, String fk) {
        String insert = "INSERT INTO " + table + "(" + fk +
                ", part, method, measurement_condition, value_cm, min_cm, max_cm) VALUES (?, 'WAIST', 'FLAT', ?, ?, ?, ?)";
        assertThatThrownBy(() -> jdbc.update(insert, 2, "DEFAULT", 32, null, null))
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
        assertThatThrownBy(() -> jdbc.update(insert, 99, "DEFAULT", 32, null, null))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        for (Object[] values : List.of(new Object[]{32,32,45}, new Object[]{null,45,32},
                new Object[]{null,32,null}, new Object[]{null,null,45}, new Object[]{null,null,null},
                new Object[]{0,null,null}, new Object[]{300.1,null,null}, new Object[]{null,0,45},
                new Object[]{null,32,300.1})) {
            assertThatThrownBy(() -> jdbc.update(insert, 2, "ELASTIC", values[0], values[1], values[2]))
                    .hasRootCauseInstanceOf(java.sql.SQLException.class)
                    .hasStackTraceContaining("ck_");
        }
        assertThat(jdbc.update(insert, 2, "ELASTIC", null, 32, 45)).isOne();
        jdbc.update("DELETE FROM " + table + " WHERE " + fk + "=2 AND measurement_condition='ELASTIC'");
    }
}
