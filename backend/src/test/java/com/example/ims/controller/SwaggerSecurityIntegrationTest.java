package com.example.ims.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("ci")
class SwaggerSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("비로그인 사용자는 /v3/api-docs 및 /swagger-ui/index.html 접근 시 401 차단")
    void unauthenticatedAccessBlocked() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs/swagger-config"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("일반 사용자 및 제조사 계정은 /v3/api-docs 접근 시 403 차단")
    void nonAdminAccessForbidden() throws Exception {
        mockMvc.perform(get("/v3/api-docs").with(user("user1").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/v3/api-docs").with(user("ko").roles("MANUFACTURER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ROLE_ADMIN 인증 시 /v3/api-docs 전체/도메인 그룹 JSON 및 /swagger-ui/index.html 정상 200 반환")
    void adminCanFetchOpenApiJson() throws Exception {
        mockMvc.perform(get("/v3/api-docs/00-전체-API").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi", notNullValue()))
                .andExpect(jsonPath("$.info.title").value("QMS/IMS 통합 품질관리시스템 API 명세서"))
                .andExpect(jsonPath("$.paths", notNullValue()))
                .andExpect(jsonPath("$.tags", notNullValue()));

        String[] domainGroups = {
                "01-인증·관리자",
                "02-품목·포장사양",
                "03-입고품질·생산감리",
                "04-클레임·NCR·CAPA·감사",
                "05-전자결재·동적화면·공통"
        };
        for (String group : domainGroups) {
            mockMvc.perform(get("/v3/api-docs/" + group).with(user("admin").roles("ADMIN")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.openapi", notNullValue()))
                    .andExpect(jsonPath("$.paths", notNullValue()));
        }

        mockMvc.perform(get("/v3/api-docs/swagger-config").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.urls", notNullValue()));

        mockMvc.perform(get("/swagger-ui/index.html").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("ROLE_ADMIN OpenAPI 문서 응답에 ETag 및 private max-age=300 캐시 헤더와 경량 스키마 유지")
    void openApiCacheAndPayloadMetrics() throws Exception {
        MvcResult groupRes = mockMvc.perform(get("/v3/api-docs/01-인증·관리자").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(header().string("Cache-Control", containsString("max-age=300")))
                .andExpect(header().exists("ETag"))
                .andReturn();

        String etag = groupRes.getResponse().getHeader("ETag");
        mockMvc.perform(get("/v3/api-docs/01-인증·관리자")
                        .header("If-None-Match", etag)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotModified());

        MvcResult allRes = mockMvc.perform(get("/v3/api-docs/00-전체-API").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn();

        String allJson = allRes.getResponse().getContentAsString();
        String grpJson = groupRes.getResponse().getContentAsString();
        assertTrue(!grpJson.isEmpty() && grpJson.length() < allJson.length(),
                "도메인 그룹 OpenAPI JSON은 전체 스펙보다 경량이어야 합니다.");
    }
}
