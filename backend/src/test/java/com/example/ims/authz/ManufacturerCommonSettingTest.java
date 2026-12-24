package com.example.ims.authz;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** 전사 공통 기준 저장과 검사 이력은 역할 권한을 더 받아도 제조사 계정에 열지 않는다. */
class ManufacturerCommonSettingTest extends AuthzTestBase {

    private static final String ALL_EDIT = "{\"quality\":[\"VIEW\",\"EDIT\"],\"spaceRatioCalculator\":[\"VIEW\",\"EDIT\"]}";

    @BeforeEach
    void setUp() {
        seedRoles();
        saveRole("ROLE_CS_MANUFACTURER_PLUS", ALL_EDIT, "[\"MENU_QUALITY_EDIT\",\"MENU_PACKAGING_EDIT\"]");
        saveRole("ROLE_CS_INTERNAL", ALL_EDIT, "[]");
        saveUser("cs_maker", "ROLE_MANUFACTURER", "ZQCOS");
        saveUser("cs_maker_plus", "ROLE_CS_MANUFACTURER_PLUS", "ZQCOS");
        saveUser("cs_department", "ROLE_CS_INTERNAL", "ZQCOS");
        var user = users.findByUsername("cs_department").orElseThrow();
        user.setDepartment("제조사");
        users.save(user);
        saveUser("cs_internal", "ROLE_CS_INTERNAL", "더파운더즈");
    }

    private static List<MockHttpServletRequestBuilder> saves() {
        return List.of(
                put("/api/quality-reports/inspection-grade-criteria").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lookbackDays\":90,\"tightenedDefectCount\":2,\"releaseConsecutivePass\":2,\"reducedConsecutivePass\":4}"),
                put("/api/space-ratio/rules/{id}", 999999999L).contentType(MediaType.APPLICATION_JSON).content("{}"),
                get("/api/space-ratio/logs"));
    }

    private int status(String username, MockHttpServletRequestBuilder builder) throws Exception {
        var request = as(username, builder);
        return rolledBack(() -> mockMvc.perform(request).andReturn()).getResponse().getStatus();
    }

    @Test
    @DisplayName("제조사 계정은 거부한다")
    void manufacturerAccounts() throws Exception {
        for (String username : List.of("cs_maker", "cs_maker_plus", "cs_department")) {
            for (var builder : saves()) {
                assertEquals(403, status(username, builder), username);
            }
        }
    }

    @Test
    @DisplayName("사내 계정은 권한대로 허용한다")
    void internalAccounts() throws Exception {
        for (var builder : saves()) {
            assertNotEquals(403, status("cs_internal", builder));
        }
    }
}
