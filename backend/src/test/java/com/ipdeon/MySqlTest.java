package com.ipdeon;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;

public abstract class MySqlTest {
    private static final String TEST_DB = System.getenv("IPDEON_TEST_DB_URL");

    protected static boolean databaseAvailable() {
        return TEST_DB != null || DockerClientFactory.instance().isDockerAvailable();
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        // 테스트 DB의 작업이 개발용 사진 디렉터리를 처리하지 않도록 분리한다.
        registry.add("ipdeon.images.scheduling", () -> false);
        if (TEST_DB == null) {
            registry.add("spring.datasource.url", () -> "jdbc:tc:mysql:8.4:///ipdeon_test");
            registry.add("spring.datasource.driver-class-name", () -> "org.testcontainers.jdbc.ContainerDatabaseDriver");
            registry.add("spring.datasource.username", () -> "test");
            registry.add("spring.datasource.password", () -> "test");
        } else {
            registry.add("spring.datasource.url", () -> TEST_DB);
            registry.add("spring.datasource.username", () -> System.getenv("IPDEON_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("IPDEON_TEST_DB_PASSWORD"));
        }
    }
}
