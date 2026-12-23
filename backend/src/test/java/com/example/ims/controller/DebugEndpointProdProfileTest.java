package com.example.ims.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * [보안 격리 검증] 운영(prod) 설정에서는 관리자도 디버그 API 를 호출할 수 없다(404).
 * 운영 접속 정보 없이 테스트용 값(메모리 H2)으로 띄운다.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:proddebugtestdb;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.hikari.data-source-properties.ApplicationName=",
        "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=true",
        "spring.jpa.properties.jakarta.persistence.database-product-name=H2",
        "spring.jpa.properties.jakarta.persistence.database-major-version=2",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.session.jdbc.initialize-schema=always",
        "com.example.ims.util.SystemStartupRunner.enabled=false",
        "ADMIN_INITIAL_PASSWORD=Prod-Profile-Test-Only-1!",
        "app.encryption.secret-key=prod-profile-test-only-key",
        "APP_AUDIT_HMAC_KEY=prod-profile-test-only-hmac-key"
})
@AutoConfigureMockMvc
@ActiveProfiles("prod")
class DebugEndpointProdProfileTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @ParameterizedTest
    @ValueSource(strings = {"/api/debug/test-dashboard", "/api/debug/anything"})
    @WithMockUser(username = "admin", roles = "ADMIN")
    @DisplayName("운영 설정에서 관리자의 /api/debug/** 호출은 404")
    void debugEndpointsAreNotFoundInProd(String path) throws Exception {
        assertThat(applicationContext.getBeansOfType(DebugController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(InternalDebugController.class)).isEmpty();

        mockMvc.perform(get(path)).andExpect(status().isNotFound());
    }
}
