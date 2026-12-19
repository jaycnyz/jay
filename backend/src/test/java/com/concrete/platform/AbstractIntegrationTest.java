package com.concrete.platform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 集成测试基类：使用内嵌 PostgreSQL 启动完整 Spring 上下文（含 Flyway 迁移），不依赖外部数据库。
 */
@SpringBootTest(properties = {
        "app.jwt.secret=unit-test-jwt-secret-for-integration-tests-0123456789",
        "app.admin.initial-password=Admin@123456",
        "app.admin.force-password-change=false",
        "app.security.max-login-failures=5",
        "app.security.lock-minutes=15"
})
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    private static EmbeddedPostgres postgres;

    @DynamicPropertySource
    static void registerDatasource(DynamicPropertyRegistry registry) {
        if (postgres == null) {
            try {
                postgres = EmbeddedPostgres.builder().start();
            } catch (IOException ex) {
                throw new IllegalStateException("启动内嵌 PostgreSQL 失败", ex);
            }
        }
        EmbeddedPostgres pg = postgres;
        registry.add("spring.datasource.url", () -> pg.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    protected String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andReturn();
        JsonNode body = readBody(result);
        if (body.path("code").asInt() != 0) {
            throw new IllegalStateException("登录失败: " + body.path("message").asText());
        }
        return body.path("data").path("token").asText();
    }

    protected String loginAsAdmin() throws Exception {
        return login("admin", "Admin@123456");
    }

    protected JsonNode readBody(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected String bearer(String token) {
        return "Bearer " + token;
    }

    protected String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected String uniqueSuffix() {
        return Long.toString(System.nanoTime());
    }
}
