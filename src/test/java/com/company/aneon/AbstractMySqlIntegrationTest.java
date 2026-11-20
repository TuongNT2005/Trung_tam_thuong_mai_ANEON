package com.company.aneon;

/**
 * ==============================================================================
 * Người code: Khải
 * Ngày code: 01/11/2026
 * Chức năng: Lớp nền kiểm thử tích hợp kết nối MySQL 8.0 thật qua Testcontainers hoặc biến môi trường cục bộ
 * Phiên bản: Version 1
 * ==============================================================================
 */
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;

/**
 * Nen test tich hop MySQL that: khong dung H2/mock de ket luan transaction,
 * constraint hay khoa hang. Ho tro Testcontainers (Docker) hoac MySQL 8.0 local
 * qua bien moi truong ANEON_IT_MYSQL_URL.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class AbstractMySqlIntegrationTest {

    private static final String EXTERNAL_URL = System.getenv("ANEON_IT_MYSQL_URL");

    private static final MySQLContainer<?> MYSQL = EXTERNAL_URL == null
            ? new MySQLContainer<>("mysql:8.0")
                    .withDatabaseName("qldapm_aneon")
                    .withUsername("aneon")
                    .withPassword("aneon")
            : null;

    static {
        if (MYSQL != null) {
            MYSQL.start();
        }
    }

    /**
     * Người code: Khải
     * Ngày code: 01/11/2026
     * Chức năng: Cấu hình động thuộc tính nguồn dữ liệu Spring datasource cho bài kiểm thử tích hợp MySQL
     * Phiên bản: Version 1
     */
    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        if (EXTERNAL_URL != null) {
            var env = System.getenv();
            registry.add("spring.datasource.url", () -> EXTERNAL_URL);
            registry.add("spring.datasource.username",
                    () -> env.getOrDefault("ANEON_IT_MYSQL_USER", "aneon"));
            registry.add("spring.datasource.password",
                    () -> env.getOrDefault("ANEON_IT_MYSQL_PASSWORD", "aneon"));
        } else {
            registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
            registry.add("spring.datasource.username", MYSQL::getUsername);
            registry.add("spring.datasource.password", MYSQL::getPassword);
        }
    }
}
